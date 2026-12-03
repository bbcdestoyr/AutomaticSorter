package dev.sorter;

import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/**
 * All loaded machines. Data lives in each chunk's persistent data, so it saves together
 * with the chests around it. Display entities are temporary and rebuilt on chunk load.
 */
public final class Machines {
    /** Same order as the mod's search: down, up, north, south, west, east. */
    public static final BlockFace[] FACES = {
            BlockFace.DOWN, BlockFace.UP, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.WEST, BlockFace.EAST};

    private final SorterPlugin plugin;
    private final Map<Block, Machine> loaded = new HashMap<>();

    public Machines(SorterPlugin plugin) {
        this.plugin = plugin;
    }

    public Machine get(Block block) {
        return loaded.get(block);
    }

    public List<Machine> all() {
        return new ArrayList<>(loaded.values());
    }

    private NamespacedKey key(Block b) {
        return new NamespacedKey(plugin, "m_" + (b.getX() & 15) + "_" + b.getY() + "_" + (b.getZ() & 15));
    }

    private NamespacedKey field(String name) {
        return new NamespacedKey(plugin, name);
    }

    public void save(Machine m) {
        PersistentDataContainer chunk = m.block.getChunk().getPersistentDataContainer();
        PersistentDataContainer data = chunk.getAdapterContext().newPersistentDataContainer();
        data.set(field("type"), PersistentDataType.STRING, m.type.name());
        data.set(field("facing"), PersistentDataType.STRING, m.facing.name());
        data.set(field("mode"), PersistentDataType.STRING, m.mode.name());
        data.set(field("x"), PersistentDataType.INTEGER, m.block.getX());
        data.set(field("y"), PersistentDataType.INTEGER, m.block.getY());
        data.set(field("z"), PersistentDataType.INTEGER, m.block.getZ());
        if (m.items.length > 0) {
            data.set(field("items"), PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(m.items));
        }
        chunk.set(key(m.block), PersistentDataType.TAG_CONTAINER, data);
    }

    public void load(Chunk chunk) {
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        boolean found = false;
        for (NamespacedKey key : new ArrayList<>(pdc.getKeys())) {
            if (!key.getNamespace().equals(field("x").getNamespace()) || !key.getKey().startsWith("m_")) continue;
            PersistentDataContainer data = pdc.get(key, PersistentDataType.TAG_CONTAINER);
            if (data == null) continue;
            Block block = chunk.getWorld().getBlockAt(
                    data.get(field("x"), PersistentDataType.INTEGER),
                    data.get(field("y"), PersistentDataType.INTEGER),
                    data.get(field("z"), PersistentDataType.INTEGER));
            if (loaded.containsKey(block)) continue;
            Machine m = new Machine(block,
                    Type.valueOf(data.get(field("type"), PersistentDataType.STRING)),
                    BlockFace.valueOf(data.get(field("facing"), PersistentDataType.STRING)));
            m.mode = Machine.Mode.valueOf(data.get(field("mode"), PersistentDataType.STRING));
            byte[] bytes = data.get(field("items"), PersistentDataType.BYTE_ARRAY);
            if (bytes != null) {
                ItemStack[] stored = ItemStack.deserializeItemsFromBytes(bytes);
                for (int i = 0; i < Math.min(stored.length, m.items.length); i++) {
                    m.items[i] = stored[i] == null ? ItemStack.empty() : stored[i];
                }
            }
            loaded.put(block, m);
            spawnDisplay(m);
            found = true;
        }
        // Pipes on the border may now connect to this chunk.
        if (found) for (Machine m : all()) if (m.type == Type.PIPE) refresh(m);
    }

    public void unload(Chunk chunk) {
        for (Machine m : all()) {
            Block b = m.block;
            if (b.getWorld().equals(chunk.getWorld()) && b.getX() >> 4 == chunk.getX() && b.getZ() >> 4 == chunk.getZ()) {
                forget(m);
            }
        }
    }

    public void forget(Machine m) {
        if (m.menu != null) m.menu.close();
        if (m.display != null) m.display.remove();
        loaded.remove(m.block);
    }

    public void add(Block block, Type type, BlockFace facing) {
        Machine m = new Machine(block, type, facing);
        loaded.put(block, m);
        save(m);
        spawnDisplay(m);
        refreshAround(block);
    }

    /** Removes a machine, dropping its contents and, if asked, the block itself. */
    public void destroy(Machine m, boolean dropSelf) {
        forget(m);
        m.block.getChunk().getPersistentDataContainer().remove(key(m.block));
        if (m.block.getType() == Material.BARRIER) m.block.setType(Material.AIR);
        var at = m.block.getLocation().add(0.5, 0.5, 0.5);
        for (ItemStack item : m.items) {
            if (!item.isEmpty()) m.block.getWorld().dropItemNaturally(at, item);
        }
        if (dropSelf) m.block.getWorld().dropItemNaturally(at, Items.create(m.type, 1));
        refreshAround(m.block);
    }

    public void refreshAround(Block block) {
        for (BlockFace face : FACES) {
            Machine n = loaded.get(block.getRelative(face));
            if (n != null && n.type == Type.PIPE) refresh(n);
        }
        Machine self = loaded.get(block);
        if (self != null && self.type == Type.PIPE) refresh(self);
    }

    /** Pipes join other pipes, and only the back of a filter or controller. */
    private int connections(Machine pipe) {
        BlockFace[] order = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.WEST, BlockFace.EAST, BlockFace.UP, BlockFace.DOWN};
        int mask = 0;
        for (int i = 0; i < order.length; i++) {
            Machine n = loaded.get(pipe.block.getRelative(order[i]));
            if (n != null && (n.type == Type.PIPE || n.facing == order[i])) mask |= 1 << i;
        }
        return mask;
    }

    private ItemStack model(Machine m) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        String id = m.type == Type.PIPE ? "pipe_" + connections(m) : m.type.id;
        meta.setItemModel(new NamespacedKey("automaticsorter", id));
        item.setItemMeta(meta);
        return item;
    }

    private void refresh(Machine m) {
        if (m.display != null) m.display.setItemStack(model(m));
    }

    private void spawnDisplay(Machine m) {
        m.display = m.block.getWorld().spawn(m.block.getLocation().add(0.5, 0.5, 0.5), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(model(m));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new Transformation(new Vector3f(), rotation(m),
                    new Vector3f(1, 1, 1), new Quaternionf().rotationY((float) Math.PI)));
        });
    }

    /** The mod's blockstate rotations. Models point up by default. */
    private Quaternionf rotation(Machine m) {
        if (m.type == Type.PIPE) return new Quaternionf();
        float x = 0, y = 0;
        switch (m.facing) {
            case NORTH -> x = 90;
            case SOUTH -> { x = 90; y = 180; }
            case WEST -> { x = 90; y = 270; }
            case EAST -> { x = 90; y = 90; }
            case DOWN -> x = 180;
            default -> {}
        }
        return new Quaternionf().rotationY((float) Math.toRadians(-y)).rotateX((float) Math.toRadians(-x));
    }
}
