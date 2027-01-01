package dev.qixils.fahare.paper;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import dev.qixils.fahare.core.DeathOutcome;
import dev.qixils.fahare.core.RunManager;
import dev.qixils.fahare.core.RunManager.Phase;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Counts deaths and turns eliminated players into spectators. */
public final class DeathListener implements Listener {

    /** Respawning reloads the client's world, and whatever happens before that is not seen by the dead player. */
    private static final int EFFECTS_DELAY_TICKS = 10;
    /** Where to look from when the player fell out of the world. */
    private static final int HEIGHT_ABOVE_VOID = 80;

    private final RunManager manager;
    private final PaperScheduler scheduler;
    private final PaperWorlds worlds;
    private final PaperPlayers players;
    private final DeathEffects effects;
    private final Map<UUID, Location> deathLocations = new HashMap<>();

    public DeathListener(RunManager manager, PaperScheduler scheduler, PaperWorlds worlds, PaperPlayers players,
                         DeathEffects effects) {
        this.manager = manager;
        this.scheduler = scheduler;
        this.worlds = worlds;
        this.players = players;
        this.effects = effects;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        DeathOutcome outcome = manager.recordDeath(player.getUniqueId());
        if (outcome == DeathOutcome.IGNORED) return;
        if (manager.phase() == Phase.ENDING && manager.keepsBackups() && players.saveFallen(player)) {
            // Their things are in the backup now. If they were also on the ground, restoring it would duplicate them
            event.getDrops().clear();
            event.setDroppedExp(0);
        }

        Location location = visible(player.getLocation());
        boolean endedRun = outcome == DeathOutcome.ENDED_RUN;
        if (!outcome.isEliminated()) {
            effects.play(player.getName(), location, endedRun);
            return;
        }
        players.markOut(player);
        deathLocations.put(player.getUniqueId(), location);
        scheduler.runLater(1, () -> {
            if (player.isOnline() && player.isDead()) player.spigot().respawn();
        });
        scheduler.runLater(EFFECTS_DELAY_TICKS, () -> effects.play(player.getName(), location, endedRun));
    }

    private static Location visible(Location location) {
        int bottom = location.getWorld().getMinHeight();
        if (location.getY() < bottom) location.setY(bottom + HEIGHT_ABOVE_VOID);
        return location;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onRespawn(PlayerRespawnEvent event) {
        Location deathLocation = deathLocations.remove(event.getPlayer().getUniqueId());
        if (manager.phase() == Phase.REGENERATING) {
            event.setRespawnLocation(worlds.limbo());
        } else if (deathLocation != null && deathLocation.isWorldLoaded()) {
            event.setRespawnLocation(deathLocation);
        }
    }

    @EventHandler
    public void onRespawned(PlayerPostRespawnEvent event) {
        Player player = event.getPlayer();
        if (manager.phase() != Phase.PLAYING || manager.isEliminated(player.getUniqueId())) {
            player.setGameMode(GameMode.SPECTATOR);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        deathLocations.remove(event.getPlayer().getUniqueId());
    }
}
