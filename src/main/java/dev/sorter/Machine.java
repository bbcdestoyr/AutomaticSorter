package dev.sorter;

import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;

import java.util.Arrays;

/** One placed pipe, filter or controller. */
public final class Machine {
    public enum Mode { WHITELIST, IN_INVENTORY, REJECTS }

    public final Block block;
    public final Type type;
    public final BlockFace facing;
    public Mode mode = Mode.IN_INVENTORY;
    /** Filter: 24 whitelist slots. Controller: 1 amplifier slot. Pipe: none. */
    public final ItemStack[] items;
    public ItemDisplay display;
    public Menu menu;
    public double overflow;

    public Machine(Block block, Type type, BlockFace facing) {
        this.block = block;
        this.type = type;
        this.facing = facing;
        this.items = new ItemStack[type == Type.FILTER ? 24 : type == Type.CONTROLLER ? 1 : 0];
        Arrays.fill(items, ItemStack.empty());
    }
}
