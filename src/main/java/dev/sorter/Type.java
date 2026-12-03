package dev.sorter;

import org.bukkit.Material;

/** The mod's four things. Block types are placed as invisible barriers with a model on top. */
public enum Type {
    PIPE("pipe", "Pipe", Material.GLASS),
    FILTER("filter", "Filter", Material.GLASS),
    CONTROLLER("sorter_controller", "Sorter Controller", Material.GLASS),
    AMPLIFIER("sorter_amplifier", "Sorter Amplifier", Material.PAPER);

    public final String id;
    public final String title;
    public final Material base;

    Type(String id, String title, Material base) {
        this.id = id;
        this.title = title;
        this.base = base;
    }
}
