package dev.qixils.fahare.paper;

import dev.qixils.fahare.core.RunManager;
import dev.qixils.fahare.core.RunManager.Phase;
import io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.UUID;

/**
 * Chooses the first world of the players who are connecting. The server prepares it outside the main thread, and would
 * wait forever for a world that is unloaded in the meantime.
 */
public final class LoginListener implements Listener {

    private final RunManager manager;
    private final PaperWorlds worlds;
    private final PendingLogins logins;

    public LoginListener(RunManager manager, PaperWorlds worlds, PendingLogins logins) {
        this.manager = manager;
        this.worlds = worlds;
        this.logins = logins;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpawn(AsyncPlayerSpawnLocationEvent event) {
        UUID player = event.getConnection().getProfile().getId();
        // In this order: either we see that the run is over, or whoever ends it sees that someone is connecting
        if (player != null) logins.add(player, event.getConnection());
        if (manager.phase() != Phase.PLAYING) {
            // Limbo is always there. They are moved once they join
            if (player != null) logins.remove(player);
            event.setSpawnLocation(worlds.limbo());
            return;
        }
        // Whether new players see hardcore hearts depends on their first world, and being moved later does not change it
        Location spawn = worlds.spawnForLogin();
        if (spawn != null && worlds.isRealOverworld(event.getSpawnLocation().getWorld())) event.setSpawnLocation(spawn);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        logins.remove(event.getPlayer().getUniqueId());
    }
}
