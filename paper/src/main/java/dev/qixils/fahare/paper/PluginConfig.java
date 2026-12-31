package dev.qixils.fahare.paper;

import dev.qixils.fahare.core.Settings;
import org.bukkit.Difficulty;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

/**
 * The contents of config.yml.
 *
 * @param settings      rules of the run
 * @param difficulty    difficulty of the worlds of the run, null to use the one of the server
 * @param lightning     whether a harmless lightning bolt strikes where a player dies
 * @param sound         whether everyone hears thunder when a player dies
 * @param title         text shown to everyone when a player dies, {@value #AUTOMATIC}, or blank for none
 * @param resetSubtitle text shown under the title if that death ended the run, {@value #AUTOMATIC}, or blank for none
 */
public record PluginConfig(Settings settings, @Nullable Difficulty difficulty, boolean lightning, boolean sound, String title,
                           String resetSubtitle) {

    /** Shows a text in the language of each player. */
    static final String AUTOMATIC = "auto";

    private static final int TICKS_PER_SECOND = 20;

    public static PluginConfig load(JavaPlugin plugin) {
        plugin.saveDefaultConfig();
        // Options missing from files created by older versions take the value in the bundled config.yml...
        FileConfiguration config = plugin.getConfig();
        return new PluginConfig(
                new Settings(
                        config.getBoolean("backup"),
                        // ...except this one: nobody should lose backups just by updating
                        config.getInt("max-backups", 0),
                        config.getBoolean("auto-reset"),
                        config.getBoolean("any-death"),
                        config.getInt("lives"),
                        seconds(config, "death-effects.reset-delay-seconds"),
                        seconds(config, "abandoned-run-seconds")
                ),
                Difficulties.read(config.getString("difficulty", ""), "config.yml", plugin.getComponentLogger()),
                config.getBoolean("death-effects.lightning"),
                config.getBoolean("death-effects.sound"),
                config.getString("death-effects.title", ""),
                config.getString("death-effects.subtitle", "")
        );
    }

    private static int seconds(FileConfiguration config, String path) {
        return Math.clamp(Math.round(config.getDouble(path) * TICKS_PER_SECOND), -1, Integer.MAX_VALUE);
    }
}
