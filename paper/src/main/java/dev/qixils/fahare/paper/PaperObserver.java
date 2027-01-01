package dev.qixils.fahare.paper;

import dev.qixils.fahare.core.Dimension;
import dev.qixils.fahare.core.port.RunObserver;
import dev.qixils.fahare.events.FahareResetEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

import java.nio.file.Path;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;

/** Reports resets in the chat, in the console and to other plugins. */
public final class PaperObserver implements RunObserver {

    private final ComponentLogger logger;
    private final PaperWorlds worlds;

    public PaperObserver(Plugin plugin, PaperWorlds worlds) {
        this.logger = plugin.getComponentLogger();
        this.worlds = worlds;
    }

    @Override
    public void resetStarted(int runId, long seed) {
        logger.info(translatable("fhr.log.seed", text(String.valueOf(runId)), text(String.valueOf(seed))));
        Bukkit.getServer().sendMessage(translatable("fhr.chat.resetting"));
    }

    @Override
    public void restoreStarted(int runId, String backup) {
        logger.info(translatable("fhr.log.restore", text(String.valueOf(runId)), text(backup)));
        Bukkit.getServer().sendMessage(translatable("fhr.chat.restoring", text(backup)));
    }

    @Override
    public void folderDiscarded(Path folder, Path backup) {
        String key = backup == null ? "fhr.log.info.delete" : "fhr.log.info.backup";
        logger.info(translatable(key, text(folder.toString())));
    }

    @Override
    public void dimensionCreated(Dimension dimension) {
        Bukkit.getServer().sendMessage(translatable("fhr.chat.success", text(worlds.name(dimension))));
    }

    @Override
    public void dimensionFailed(Dimension dimension, Exception cause) {
        Component error = translatable("fhr.chat.error", NamedTextColor.RED, text(worlds.name(dimension)));
        Bukkit.getOnlinePlayers().forEach(player -> player.sendMessage(error));
        logger.error(error, cause);
    }

    @Override
    public void backupFailed(Exception cause) {
        logger.error(translatable("fhr.log.error.backup-folder"), cause);
    }

    @Override
    public void stateNotSaved(Exception cause) {
        logger.error(translatable("fhr.log.error.save-state"), cause);
    }

    @Override
    public void resetCancelled() {
        Bukkit.getServer().sendMessage(translatable("fhr.chat.reset-cancelled", NamedTextColor.RED));
    }

    @Override
    public void resetFinished() {
        World overworld = worlds.overworld();
        if (overworld == null) return;
        try {
            new FahareResetEvent(overworld).callEvent();
        } catch (Exception e) {
            logger.error(translatable("fhr.log.error.reset-event"), e);
        }
    }
}
