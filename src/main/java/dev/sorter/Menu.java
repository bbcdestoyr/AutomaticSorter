package dev.sorter;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;

/**
 * Filter and controller screens. Every click is cancelled and applied by hand,
 * so the menu can't be used to duplicate or steal button items.
 */
public final class Menu implements InventoryHolder {
    private final SorterPlugin plugin;
    private final Machine machine;
    private final Inventory inventory;

    public Menu(SorterPlugin plugin, Machine machine) {
        this.plugin = plugin;
        this.machine = machine;
        this.inventory = Bukkit.createInventory(this, 27, Component.text(machine.type.title));
        render();
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void close() {
        new ArrayList<>(inventory.getViewers()).forEach(HumanEntity::closeInventory);
    }

    /** Menu slot to storage index, or -1 for decoration. */
    private int index(int slot) {
        if (machine.type == Type.CONTROLLER) return slot == 13 ? 0 : -1;
        if (slot % 9 == 0) return -1;
        return (slot / 9) * 8 + slot % 9 - 1;
    }

    private static ItemStack icon(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.itemName(Component.text(name));
        item.setItemMeta(meta);
        return item;
    }

    private void render() {
        for (int slot = 0; slot < 27; slot++) {
            int i = index(slot);
            inventory.setItem(slot, i >= 0 ? machine.items[i].clone() : icon(Material.GRAY_STAINED_GLASS_PANE, " "));
        }
        if (machine.type == Type.FILTER) {
            inventory.setItem(0, switch (machine.mode) {
                case WHITELIST -> {
                    ItemStack item = Items.create(Type.FILTER, 1);
                    ItemMeta meta = item.getItemMeta();
                    meta.itemName(Component.text("Whitelist"));
                    item.setItemMeta(meta);
                    yield item;
                }
                case IN_INVENTORY -> icon(Material.CHEST, "In Inventory");
                case REJECTS -> icon(Material.BARRIER, "Rejects");
            });
        } else {
            double speed = plugin.speedPerSecond(machine);
            String text = speed == Double.MAX_VALUE ? "∞" : String.format("%.2f", speed);
            inventory.setItem(4, icon(Material.CLOCK, "Sorting speed: " + text));
        }
    }

    private void changed() {
        plugin.machines().save(machine);
        render();
    }

    private int limit() {
        return machine.type == Type.FILTER ? 1 : 64;
    }

    private boolean accepts(ItemStack item) {
        return machine.type == Type.FILTER || Items.typeOf(item) == Type.AMPLIFIER;
    }

    /** Puts up to {@code amount} of source into storage slot i and returns how many moved. */
    private int insert(int i, ItemStack source, int amount) {
        ItemStack current = machine.items[i];
        if (!current.isEmpty() && !current.isSimilar(source)) return 0;
        int have = current.isEmpty() ? 0 : current.getAmount();
        int moved = Math.min(Math.min(amount, source.getAmount()), Math.min(limit(), source.getMaxStackSize()) - have);
        if (moved <= 0) return 0;
        machine.items[i] = source.asQuantity(have + moved);
        return moved;
    }

    private static ItemStack minus(ItemStack item, int amount) {
        return item.getAmount() <= amount ? ItemStack.empty() : item.asQuantity(item.getAmount() - amount);
    }

    public void click(InventoryClickEvent event) {
        boolean top = event.getRawSlot() >= 0 && event.getRawSlot() < 27;
        if (!top) {
            if (event.isShiftClick()) {
                event.setCancelled(true);
                ItemStack source = event.getCurrentItem();
                if (source == null || source.isEmpty() || !accepts(source)) return;
                for (int i = 0; i < machine.items.length; i++) {
                    // Filters take one item per shift click, like the mod.
                    if (machine.type == Type.FILTER && !machine.items[i].isEmpty()) continue;
                    int moved = insert(i, source, source.getAmount());
                    if (moved > 0) {
                        event.setCurrentItem(minus(source, moved));
                        changed();
                        return;
                    }
                }
            } else if (event.getClick() == org.bukkit.event.inventory.ClickType.DOUBLE_CLICK) {
                event.setCancelled(true);
            }
            return;
        }

        event.setCancelled(true);
        if (event.getClick() == org.bukkit.event.inventory.ClickType.DOUBLE_CLICK) return;
        ItemStack cursor = event.getCursor();
        if (machine.type == Type.FILTER && event.getRawSlot() == 0) {
            if (event.isLeftClick() || event.isRightClick()) {
                Machine.Mode[] modes = Machine.Mode.values();
                machine.mode = modes[(machine.mode.ordinal() + 1) % modes.length];
                changed();
            }
            return;
        }
        int i = index(event.getRawSlot());
        if (i < 0) return;
        ItemStack stored = machine.items[i];

        if (event.isShiftClick()) {
            if (stored.isEmpty()) return;
            var left = event.getWhoClicked().getInventory().addItem(stored.clone());
            machine.items[i] = left.isEmpty() ? ItemStack.empty() : left.values().iterator().next();
            changed();
        } else if (event.isLeftClick() || event.isRightClick()) {
            if (!cursor.isEmpty()) {
                if (!accepts(cursor)) return;
                int moved = insert(i, cursor, event.isRightClick() ? 1 : cursor.getAmount());
                if (moved > 0) {
                    event.getView().setCursor(minus(cursor, moved));
                    changed();
                }
            } else if (!stored.isEmpty()) {
                event.getView().setCursor(stored.clone());
                machine.items[i] = ItemStack.empty();
                changed();
            }
        }
    }
}
