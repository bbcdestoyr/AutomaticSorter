package dev.sorter;

import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public final class Items {
    private static final NamespacedKey KEY = new NamespacedKey("automaticsorter", "type");

    private Items() {}

    public static ItemStack create(Type type, int amount) {
        ItemStack item = new ItemStack(type.base, amount);
        ItemMeta meta = item.getItemMeta();
        meta.itemName(Component.text(type.title));
        meta.setItemModel(new NamespacedKey("automaticsorter", type.id));
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, type.name());
        item.setItemMeta(meta);
        return item;
    }

    public static Type typeOf(ItemStack item) {
        if (item == null || item.isEmpty() || !item.hasItemMeta()) return null;
        String name = item.getItemMeta().getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
        return name == null ? null : Type.valueOf(name);
    }
}
