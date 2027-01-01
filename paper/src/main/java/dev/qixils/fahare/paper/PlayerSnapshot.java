package dev.qixils.fahare.paper;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.advancement.Advancement;
import org.bukkit.advancement.AdvancementProgress;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;

/** The progress of a player at some point of a run, which can be saved to a file and given back later. */
final class PlayerSnapshot {

    private final YamlConfiguration data;

    private PlayerSnapshot(YamlConfiguration data) {
        this.data = data;
    }

    // Files

    static PlayerSnapshot load(Path file) throws IOException {
        YamlConfiguration data = new YamlConfiguration();
        try {
            data.loadFromString(Files.readString(file));
        } catch (InvalidConfigurationException e) {
            throw new IOException("Invalid player file " + file, e);
        }
        return new PlayerSnapshot(data);
    }

    void save(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        // In two steps: half a file, because the disk is full, would be taken for everything the player had
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.writeString(temporary, data.saveToString());
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    // Players

    /**
     * Must be called before a dead player loses their things, that is, during the death event at the latest.
     *
     * @param inRun whether the player is still in the worlds of the run the progress belongs to, or else their location
     *              means nothing
     */
    static PlayerSnapshot of(Player player, boolean inRun) {
        YamlConfiguration data = new YamlConfiguration();
        data.set("name", player.getName());
        data.set("inventory", encode(player.getInventory().getContents()));
        data.set("ender-chest", encode(player.getEnderChest().getContents()));
        data.set("cursor", encode(player.getItemOnCursor()));
        data.set("level", player.getLevel());
        data.set("experience", (double) player.getExp());
        data.set("total-experience", player.getTotalExperience());
        data.set("advancements", advancements(player));
        saveLocation(data, "respawn", player.getRespawnLocation(false));

        // Neither the dead nor the spectators are in a good place to continue from
        if (!player.isDead() && player.getGameMode() != GameMode.SPECTATOR) {
            if (inRun) saveLocation(data, "location", player.getLocation());
            data.set("health", player.getHealth());
            data.set("absorption", player.getAbsorptionAmount());
            data.set("food", player.getFoodLevel());
            data.set("saturation", (double) player.getSaturation());
            data.set("exhaustion", (double) player.getExhaustion());
            data.set("effects", new ArrayList<>(player.getActivePotionEffects()));
        }
        return new PlayerSnapshot(data);
    }

    /** Gives everything back to a player who has nothing, except their location. */
    void giveTo(Player player) {
        // First of all, because completing advancements may give experience
        awardAdvancements(player);

        player.getInventory().setContents(decode("inventory"));
        player.getEnderChest().setContents(decode("ender-chest"));
        for (ItemStack item : decode("cursor")) {
            if (!item.isEmpty()) player.give(item);
        }
        player.setLevel(data.getInt("level"));
        player.setExp((float) data.getDouble("experience"));
        player.setTotalExperience(data.getInt("total-experience"));
        player.setRespawnLocation(readLocation("respawn"), true);

        if (!data.contains("health")) return;
        for (Object effect : data.getList("effects", List.of())) {
            if (effect instanceof PotionEffect potionEffect) player.addPotionEffect(potionEffect);
        }
        player.setHealth(Math.clamp(data.getDouble("health"), 1, player.getHealth()));
        player.setAbsorptionAmount(Math.max(0, data.getDouble("absorption")));
        player.setFoodLevel(data.getInt("food"));
        player.setSaturation((float) data.getDouble("saturation"));
        player.setExhaustion((float) data.getDouble("exhaustion"));
    }

    /** Where the player was, or null if they should start from their bed or the spawn point. */
    @Nullable Location location() {
        return readLocation("location");
    }

    // Items

    private static String encode(ItemStack... items) {
        return Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(items));
    }

    private ItemStack[] decode(String path) {
        String items = data.getString(path, "");
        return items.isEmpty() ? new ItemStack[0] : ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(items));
    }

    // Locations. They are saved by hand to identify worlds by their key, because each run has a new one

    private static void saveLocation(ConfigurationSection data, String path, @Nullable Location location) {
        if (location == null || !location.isWorldLoaded()) return;
        data.set(path + ".world", location.getWorld().getKey().asString());
        data.set(path + ".x", location.getX());
        data.set(path + ".y", location.getY());
        data.set(path + ".z", location.getZ());
        data.set(path + ".yaw", (double) location.getYaw());
        data.set(path + ".pitch", (double) location.getPitch());
    }

    private @Nullable Location readLocation(String path) {
        NamespacedKey key = NamespacedKey.fromString(data.getString(path + ".world", ""));
        World world = key == null ? null : Bukkit.getWorld(key);
        if (world == null) return null;
        return new Location(world,
                data.getDouble(path + ".x"), data.getDouble(path + ".y"), data.getDouble(path + ".z"),
                (float) data.getDouble(path + ".yaw"), (float) data.getDouble(path + ".pitch"));
    }

    // Advancements

    private static List<String> advancements(Player player) {
        List<String> result = new ArrayList<>();
        Iterator<Advancement> advancements = Bukkit.advancementIterator();
        while (advancements.hasNext()) {
            Advancement advancement = advancements.next();
            for (String criteria : player.getAdvancementProgress(advancement).getAwardedCriteria()) {
                // Keys never contain spaces, but criteria may
                result.add(advancement.getKey() + " " + criteria);
            }
        }
        return result;
    }

    private void awardAdvancements(Player player) {
        for (String entry : data.getStringList("advancements")) {
            String[] parts = entry.split(" ", 2);
            NamespacedKey key = NamespacedKey.fromString(parts[0]);
            Advancement advancement = key == null ? null : Bukkit.getAdvancement(key);
            if (advancement == null || parts.length < 2) continue;
            AdvancementProgress progress = player.getAdvancementProgress(advancement);
            progress.awardCriteria(parts[1]);
        }
    }
}
