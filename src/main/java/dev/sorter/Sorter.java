package dev.sorter;

import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/** Port of SorterControllerBlockEntity.tick from the mod. */
public final class Sorter implements Runnable {
    /** The mod counts down 5 ticks and then runs, so it acts every 6th tick. */
    public static final int PERIOD = 6;

    private final SorterPlugin plugin;

    public Sorter(SorterPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        for (Machine m : plugin.machines().all()) {
            if (plugin.machines().get(m.block) != m) continue;
            if (m.block.getType() != Material.BARRIER) {
                // Removed by a command or world editor.
                plugin.machines().destroy(m, true);
            } else if (m.type == Type.CONTROLLER) {
                sort(m);
            }
        }
    }

    private static boolean chunkLoaded(Block b) {
        return b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4);
    }

    private static Inventory inventoryAt(Block from, BlockFace face) {
        Block block = from.getRelative(face);
        if (!chunkLoaded(block)) return null;
        // For a double chest this is the combined inventory.
        return block.getState(false) instanceof Container c ? c.getInventory() : null;
    }

    private void sort(Machine controller) {
        // The mod uses a 5 tick factor here even though it runs every 6 ticks.
        double speed = plugin.speedPerSecond(controller) / 20.0 * 5;
        int budget = (int) Math.floor(speed + controller.overflow);
        controller.overflow = plugin.instantSort() ? 0 : speed + controller.overflow - budget;

        Block first = controller.block.getRelative(controller.facing.getOppositeFace());
        if (!isPipe(first)) return;
        Inventory root = inventoryAt(controller.block, controller.facing);
        if (root == null || root.isEmpty()) return;

        Queue<Block> queue = new ArrayDeque<>();
        Set<Block> visited = new HashSet<>();
        List<Machine> rejects = new ArrayList<>();
        queue.add(first);

        while (!queue.isEmpty() && budget > 0) {
            Block pipe = queue.poll();
            if (!visited.add(pipe)) continue;
            for (BlockFace face : Machines.FACES) {
                Machine n = plugin.machines().get(pipe.getRelative(face));
                if (n == null) continue;
                if (n.type == Type.PIPE) {
                    queue.add(n.block);
                } else if (n.type == Type.FILTER && n.facing == face) {
                    if (n.mode == Machine.Mode.REJECTS) {
                        rejects.add(n);
                    } else {
                        budget = transfer(n, root, budget);
                        if (budget <= 0) break;
                    }
                }
            }
        }

        // As in the mod, only the first Rejects filter found is used.
        if (budget > 0 && !rejects.isEmpty()) transfer(rejects.get(0), root, budget);
    }

    private boolean isPipe(Block block) {
        Machine m = plugin.machines().get(block);
        return m != null && m.type == Type.PIPE;
    }

    private int transfer(Machine filter, Inventory root, int budget) {
        Inventory target = inventoryAt(filter.block, filter.facing);
        if (target == null || Objects.equals(target.getLocation(), root.getLocation())) return budget;

        for (int slot = 0; slot < root.getSize() && budget > 0; slot++) {
            ItemStack item = root.getItem(slot);
            if (item == null || item.isEmpty()) continue;
            boolean wanted = switch (filter.mode) {
                case WHITELIST -> contains(Arrays.asList(filter.items), item);
                case IN_INVENTORY -> contains(Arrays.asList(target.getContents()), item);
                case REJECTS -> true;
            };
            if (!wanted) continue;
            // Never nest shulker boxes.
            if (Tag.SHULKER_BOXES.isTagged(item.getType())
                    && target.getType() == org.bukkit.event.inventory.InventoryType.SHULKER_BOX) continue;

            ItemStack moving = item.clone();
            int moved = add(target, moving, Math.min(budget, moving.getAmount()));
            if (moved > 0) {
                ItemStack now = root.getItem(slot);
                int left = now.getAmount() - moved;
                root.setItem(slot, left <= 0 ? null : now.asQuantity(left));
                budget -= moved;
            }
        }
        return budget;
    }

    /** Unused enchantable gear matches by item type; everything else must match exactly. */
    private static boolean contains(List<ItemStack> list, ItemStack item) {
        for (ItemStack other : list) {
            if (other == null || other.isEmpty()) continue;
            boolean byType = other.hasData(DataComponentTypes.ENCHANTABLE) && other.getEnchantments().isEmpty();
            if (byType ? other.getType() == item.getType() : other.isSimilar(item)) return true;
        }
        return false;
    }

    private static int add(Inventory target, ItemStack item, int amount) {
        int moved = 0;
        ItemStack[] slots = target.getStorageContents();
        for (int i = 0; i < slots.length && moved < amount; i++) {
            ItemStack there = target.getItem(i);
            if (there == null || there.isEmpty()) {
                int put = Math.min(amount - moved, item.getMaxStackSize());
                target.setItem(i, item.asQuantity(put));
                moved += put;
            } else if (there.isSimilar(item) && there.getAmount() < there.getMaxStackSize()) {
                int put = Math.min(amount - moved, there.getMaxStackSize() - there.getAmount());
                target.setItem(i, there.asQuantity(there.getAmount() + put));
                moved += put;
            }
        }
        return moved;
    }
}
