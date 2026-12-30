package dev.qixils.fahare.paper;

import dev.qixils.fahare.core.RunManager;
import dev.qixils.fahare.core.RunManager.Phase;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.PortalType;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.jspecify.annotations.Nullable;

/** Sends everything that is heading to the real overworld to the overworld of the run. */
public final class RedirectListener implements Listener {

    private final RunManager manager;
    private final PaperWorlds worlds;

    public RedirectListener(RunManager manager, PaperWorlds worlds) {
        this.manager = manager;
        this.worlds = worlds;
    }

    /** Catches whatever the events below cannot, such as commands. */
    public void leaveRealOverworld() {
        if (manager.phase() == Phase.REGENERATING) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!worlds.isRealOverworld(player.getWorld())) continue;
            Location spawn = worlds.spawn();
            if (spawn != null) player.teleport(spawn);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityPortal(EntityPortalEvent event) {
        Location redirected = redirect(event.getTo(), event.getPortalType() == PortalType.ENDER);
        if (redirected != null) event.setTo(redirected);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerPortal(PlayerPortalEvent event) {
        Location redirected = redirect(event.getTo(), event.getCause() == TeleportCause.END_PORTAL);
        if (redirected != null) event.setTo(redirected);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onRespawn(PlayerRespawnEvent event) {
        Location redirected = redirect(event.getRespawnLocation(), true);
        if (redirected != null) event.setRespawnLocation(redirected);
    }

    /** @return the new destination, or null to leave it as it is */
    private @Nullable Location redirect(@Nullable Location destination, boolean toSpawn) {
        World overworld = worlds.overworld();
        if (destination == null || overworld == null) return null;
        World world = destination.getWorld();
        if (world == null || !worlds.isRealOverworld(world)) return null;
        if (toSpawn) return worlds.spawn();
        // Nether portals lead to matching coordinates
        Location redirected = destination.clone();
        redirected.setWorld(overworld);
        return redirected;
    }
}
