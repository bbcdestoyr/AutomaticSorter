package dev.sorter;

import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Crafter;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;

import java.util.*;

public final class Listeners implements Listener {
    private static final Set<Material> PICKAXES = EnumSet.of(Material.STONE_PICKAXE, Material.COPPER_PICKAXE,
            Material.IRON_PICKAXE, Material.DIAMOND_PICKAXE, Material.NETHERITE_PICKAXE);

    private final SorterPlugin plugin;
    private final Map<UUID, Long> lastBreak = new HashMap<>();

    public Listeners(SorterPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        plugin.machines().load(e.getChunk());
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent e) {
        plugin.machines().unload(e.getChunk());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        e.getPlayer().discoverRecipes(plugin.recipes());
        plugin.sendPack(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastBreak.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Type type = Items.typeOf(e.getItemInHand());
        if (type == null || type == Type.AMPLIFIER || !e.canBuild()) return;
        Block block = e.getBlockPlaced();
        // The block points at whatever was clicked.
        var facing = block.getFace(e.getBlockAgainst());
        if (facing == null) facing = org.bukkit.block.BlockFace.DOWN;
        block.setType(Material.BARRIER);
        plugin.machines().add(block, type, facing);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Block block = e.getClickedBlock();
        if (block == null) return;
        Machine m = plugin.machines().get(block);
        if (m == null || e.useInteractedBlock() == Event.Result.DENY) return;
        Player player = e.getPlayer();

        if (e.getAction() == Action.LEFT_CLICK_BLOCK) {
            // Survival players can't mine barriers, so a punch with a pickaxe breaks it.
            if (player.getGameMode() != GameMode.SURVIVAL) return;
            e.setCancelled(true);
            if (!PICKAXES.contains(player.getInventory().getItemInMainHand().getType())) {
                player.sendActionBar(Component.text("Use a stone or better pickaxe"));
                return;
            }
            long now = System.currentTimeMillis();
            if (now - lastBreak.getOrDefault(player.getUniqueId(), 0L) < 300) return;
            lastBreak.put(player.getUniqueId(), now);
            player.breakBlock(block);
        } else if (e.getAction() == Action.RIGHT_CLICK_BLOCK && m.type != Type.PIPE) {
            if (player.isSneaking() && e.getItem() != null) return;
            e.setCancelled(true);
            if (e.getHand() != EquipmentSlot.HAND || player.getGameMode() == GameMode.SPECTATOR) return;
            if (m.menu == null) m.menu = new Menu(plugin, m);
            player.openInventory(m.menu.getInventory());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Machine m = plugin.machines().get(e.getBlock());
        if (m == null) return;
        e.setDropItems(false);
        plugin.machines().destroy(m, e.getPlayer().getGameMode() != GameMode.CREATIVE);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu menu) menu.click(e);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu
                && e.getRawSlots().stream().anyMatch(s -> s < 27)) {
            e.setCancelled(true);
        }
    }

    // Our items are renamed glass and paper, so keep them out of vanilla recipes.
    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent e) {
        Recipe recipe = e.getRecipe();
        if (recipe instanceof org.bukkit.Keyed k && plugin.recipes().contains(k.getKey())) return;
        if (Arrays.stream(e.getInventory().getMatrix()).anyMatch(i -> Items.typeOf(i) != null)) {
            e.getInventory().setResult(null);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent e) {
        if (plugin.recipes().contains(e.getRecipe().getKey())) return;
        if (e.getBlock().getState(false) instanceof Crafter crafter) {
            for (ItemStack item : crafter.getInventory().getContents()) {
                if (Items.typeOf(item) != null) {
                    e.setCancelled(true);
                    return;
                }
            }
        }
    }
}
