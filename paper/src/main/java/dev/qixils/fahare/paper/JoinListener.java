package dev.qixils.fahare.paper;

import dev.qixils.fahare.core.RunManager;
import dev.qixils.fahare.core.RunManager.Phase;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Brings players who missed a reset up to date and keeps track of who is online. */
public final class JoinListener implements Listener {

    private final RunManager manager;
    private final PaperScheduler scheduler;
    private final PaperWorlds worlds;
    private final PaperPlayers players;
    private final Set<UUID> forbiddenToMount = new HashSet<>();

    public JoinListener(RunManager manager, PaperScheduler scheduler, PaperWorlds worlds, PaperPlayers players) {
        this.manager = manager;
        this.scheduler = scheduler;
        this.worlds = worlds;
        this.players = players;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        boolean isNew = players.joinRun(player, false);
        if (isNew) {
            // The server is about to put them back on the vehicle they were riding in the previous run
            forbiddenToMount.add(id);
            scheduler.runLater(1, () -> forbiddenToMount.remove(id));
        }

        // Those in limbo connected during a reset, or left in the middle of one
        boolean inLimbo = worlds.isLimbo(player.getWorld());
        if (manager.phase() == Phase.REGENERATING || (manager.phase() == Phase.ENDING && inLimbo)) {
            players.park(player);
        } else if (isNew || inLimbo || wasRevived(player)) {
            players.release(player);
        }
        scheduler.runLater(1, manager::onlinePlayersChanged);
    }

    /** Whether the run went on without them, after they had died and left. */
    private boolean wasRevived(Player player) {
        return manager.phase() == Phase.PLAYING && players.isOut(player) && !manager.isEliminated(player.getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        // The player still counts as online during the event
        scheduler.runLater(1, manager::onlinePlayersChanged);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAdvancement(PlayerAdvancementDoneEvent event) {
        // Everybody was already told when it happened
        if (players.isRestoring()) event.message(null);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMount(EntityMountEvent event) {
        if (!forbiddenToMount.contains(event.getEntity().getUniqueId())) return;
        // Vanilla logs "Couldn't reattach entity to player", which is harmless
        event.setCancelled(true);
        event.getMount().remove();
    }
}
