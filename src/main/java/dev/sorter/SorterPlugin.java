package dev.sorter;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public final class SorterPlugin extends JavaPlugin {
    private Machines machines;
    private final List<NamespacedKey> recipes = new ArrayList<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        machines = new Machines(this);
        registerRecipes();
        getServer().getPluginManager().registerEvents(new Listeners(this), this);
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) machines.load(chunk);
        }
        getServer().getScheduler().runTaskTimer(this, new Sorter(this), Sorter.PERIOD, Sorter.PERIOD);
    }

    @Override
    public void onDisable() {
        if (machines != null) machines.all().forEach(machines::forget);
    }

    public Machines machines() {
        return machines;
    }

    public List<NamespacedKey> recipes() {
        return recipes;
    }

    public boolean instantSort() {
        return getConfig().getBoolean("instant-sort");
    }

    public double speedPerSecond(Machine controller) {
        if (instantSort()) return Double.MAX_VALUE;
        var item = controller.items[0];
        int amplifiers = Items.typeOf(item) == Type.AMPLIFIER ? item.getAmount() : 0;
        return getConfig().getDouble("base-speed") + amplifiers * getConfig().getDouble("speed-boost-per-upgrade");
    }

    private ShapedRecipe recipe(Type type, int amount, String... shape) {
        NamespacedKey key = new NamespacedKey(this, type.id);
        recipes.add(key);
        ShapedRecipe recipe = new ShapedRecipe(key, Items.create(type, amount));
        recipe.shape(shape);
        return recipe;
    }

    private void registerRecipes() {
        var pipe = new RecipeChoice.ExactChoice(Items.create(Type.PIPE, 1));

        ShapedRecipe r = recipe(Type.PIPE, 2, "CCC", " C ", "CCC");
        r.setIngredient('C', Material.COPPER_INGOT);
        Bukkit.addRecipe(r);

        r = recipe(Type.FILTER, 1, " I ", "IDI", " P ");
        r.setIngredient('I', Material.IRON_INGOT);
        r.setIngredient('D', Material.DROPPER);
        r.setIngredient('P', pipe);
        Bukkit.addRecipe(r);

        r = recipe(Type.CONTROLLER, 1, "ICI", "IHI", " P ");
        r.setIngredient('I', Material.IRON_INGOT);
        r.setIngredient('C', Material.COMPARATOR);
        r.setIngredient('H', Material.HOPPER);
        r.setIngredient('P', pipe);
        Bukkit.addRecipe(r);

        r = recipe(Type.AMPLIFIER, 1, "Q", "R", "G");
        r.setIngredient('Q', Material.QUARTZ);
        r.setIngredient('R', Material.REDSTONE);
        r.setIngredient('G', Material.GOLD_NUGGET);
        Bukkit.addRecipe(r);
    }

    public void sendPack(Player player) {
        String url = getConfig().getString("resource-pack-url", "");
        if (url.isBlank()) return;
        String sha1 = getConfig().getString("resource-pack-sha1", "");
        byte[] hash = sha1.length() == 40 ? HexFormat.of().parseHex(sha1) : null;
        player.addResourcePack(UUID.nameUUIDFromBytes("automaticsorter".getBytes()), url, hash,
                "Needed to see the Automatic Sorter blocks", getConfig().getBoolean("resource-pack-required"));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1) return false;
        String key = switch (command.getName()) {
            case "as_basespeed" -> "base-speed";
            case "as_basespeedboostperupgrade" -> "speed-boost-per-upgrade";
            default -> "instant-sort";
        };
        if (key.equals("instant-sort")) {
            if (!args[0].equalsIgnoreCase("true") && !args[0].equalsIgnoreCase("false")) return false;
            getConfig().set(key, Boolean.parseBoolean(args[0]));
        } else {
            double value;
            try {
                value = Double.parseDouble(args[0]);
            } catch (NumberFormatException e) {
                return false;
            }
            if (!Double.isFinite(value) || value < 0) return false;
            getConfig().set(key, value);
        }
        saveConfig();
        sender.sendMessage(Component.text(key + " set to " + args[0]));
        return true;
    }
}
