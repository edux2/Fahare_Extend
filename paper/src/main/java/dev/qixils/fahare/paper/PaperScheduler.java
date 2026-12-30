package dev.qixils.fahare.paper;

import dev.qixils.fahare.core.port.TaskScheduler;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** Runs tasks at the start of a tick, before the server goes through its worlds. */
public final class PaperScheduler implements TaskScheduler {

    private final Plugin plugin;

    public PaperScheduler(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Task runLater(int ticks, Runnable action) {
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, action, ticks);
        return task::cancel;
    }

    public void runEveryTick(Runnable action) {
        Bukkit.getScheduler().runTaskTimer(plugin, action, 1, 1);
    }
}
