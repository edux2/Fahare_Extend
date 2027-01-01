package dev.qixils.fahare.paper;

import dev.qixils.fahare.core.PlayerArchive;
import dev.qixils.fahare.core.RunState;
import dev.qixils.fahare.core.port.RunPlayers;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.advancement.Advancement;
import org.bukkit.advancement.AdvancementProgress;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;

/** The players of a Paper server. */
public final class PaperPlayers implements RunPlayers {

    private final ComponentLogger logger;
    private final PaperWorlds worlds;
    private final PlayerArchive archive;
    private final PendingLogins logins;
    private final Supplier<RunState> run;
    private final NamespacedKey lastRunKey;
    private final NamespacedKey outKey;
    private boolean restoring;

    /** @param run the current state of the run */
    public PaperPlayers(Plugin plugin, PaperWorlds worlds, PlayerArchive archive, PendingLogins logins,
                        Supplier<RunState> run) {
        this.logger = plugin.getComponentLogger();
        this.worlds = worlds;
        this.archive = archive;
        this.logins = logins;
        this.run = run;
        // Same name as in older versions, so players keep their mark after updating
        this.lastRunKey = new NamespacedKey(plugin, "last_reset_id");
        this.outKey = new NamespacedKey(plugin, "out");
    }

    @Override
    public Set<UUID> online() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getUniqueId).collect(Collectors.toSet());
    }

    @Override
    public void park() {
        logins.turnAway();
        for (Player player : Bukkit.getOnlinePlayers()) park(player);
    }

    public void park(Player player) {
        // Someone looking at the death screen cannot be teleported
        if (player.isDead()) player.spigot().respawn();
        joinRun(player, true);
        if (player.getGameMode() != GameMode.SPECTATOR) player.setGameMode(GameMode.SPECTATOR);
        if (!worlds.isLimbo(player.getWorld())) {
            detach(player);
            player.teleport(worlds.limbo());
        }
    }

    @Override
    public void release() {
        for (Player player : Bukkit.getOnlinePlayers()) release(player);
    }

    @Override
    public void revive() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isOut(player)) release(player);
        }
    }

    public void release(Player player) {
        Location destination = worlds.spawn();
        // Already reported. Limbo is safer than an overworld that will never be reset
        if (destination == null) return;
        player.getPersistentDataContainer().remove(outKey);
        if (player.isDead()) player.spigot().respawn();
        detach(player);
        player.setGameMode(GameMode.SURVIVAL);
        PlayerSnapshot restored = giveBack(player);
        if (restored != null) {
            Location location = restored.location();
            if (location == null) location = player.getRespawnLocation(true);
            if (location != null) destination = location;
        }
        player.teleport(destination);
    }

    /**
     * Makes a player part of the current run. If the last one they were in is over, they lose the progress they made
     * in it, which is saved in its backup. They keep it if it cannot be saved.
     *
     * @param inLastRun whether they are still in the worlds of that last run. When they missed a reset while offline,
     *                  the server has already put them somewhere in the new ones
     * @return whether they are new to the current run, so they have to be moved
     */
    public boolean joinRun(Player player, boolean inLastRun) {
        RunState current = run.get();
        int last = player.getPersistentDataContainer().getOrDefault(lastRunKey, PersistentDataType.INTEGER, 0);
        if (last >= current.runId()) return false;
        boolean over = !current.includes(last);
        if (over && saveProgress(player, last, inLastRun)) wipe(player);
        player.getPersistentDataContainer().set(lastRunKey, PersistentDataType.INTEGER, current.runId());
        return over;
    }

    /** @return whether the progress is safe, or does not have to be because the run has no backup */
    private boolean saveProgress(Player player, int runId, boolean inRun) {
        try {
            Optional<Path> slot = archive.slot(runId, player.getUniqueId());
            if (slot.isPresent()) PlayerSnapshot.of(player, inRun).save(slot.get());
            return true;
        } catch (IOException | RuntimeException e) {
            logger.error(translatable("fhr.log.error.save-player", text(player.getName())), e);
            return false;
        }
    }

    /** Marks someone who has died and has no lives left, until they play again. They may leave in the meantime. */
    public void markOut(Player player) {
        player.getPersistentDataContainer().set(outKey, PersistentDataType.BOOLEAN, true);
    }

    public boolean isOut(Player player) {
        return player.getPersistentDataContainer().has(outKey);
    }

    /**
     * Saves someone who is dying as they were before losing their things.
     *
     * @return whether they are safe
     */
    public boolean saveFallen(Player player) {
        try {
            PlayerSnapshot.of(player, true).save(archive.fallen(player.getUniqueId()));
            return true;
        } catch (IOException | RuntimeException e) {
            logger.error(translatable("fhr.log.error.save-player", text(player.getName())), e);
            return false;
        }
    }

    private @Nullable PlayerSnapshot giveBack(Player player) {
        Optional<Path> file = archive.restored(player.getUniqueId());
        if (file.isEmpty()) return null;
        restoring = true;
        try {
            PlayerSnapshot snapshot = PlayerSnapshot.load(file.get());
            wipe(player);
            snapshot.giveTo(player);
            // If anything fails before this, the file stays there and can be recovered
            Files.delete(file.get());
            return snapshot;
        } catch (IOException | RuntimeException e) {
            logger.error(translatable("fhr.log.error.load-player", text(player.getName())), e);
            return null;
        } finally {
            restoring = false;
        }
    }

    /** Whether the advancements being completed right now are old ones. */
    public boolean isRestoring() {
        return restoring;
    }

    /** Players cannot be moved to another world while riding, being ridden, sleeping or watching through someone. */
    private static void detach(Player player) {
        if (player.isSleeping()) player.wakeup(false);
        if (player.getSpectatorTarget() != null) player.setSpectatorTarget(null);
        player.leaveVehicle();
        player.eject();
    }

    /** Leaves the player as if they had just joined for the first time. */
    private static void wipe(Player player) {
        player.closeInventory();
        player.clearActiveItem();
        player.setItemOnCursor(ItemStack.empty());
        player.getInventory().clear();
        player.getEnderChest().clear();
        player.setLevel(0);
        player.setExp(0);
        player.setTotalExperience(0);

        player.clearActivePotionEffects();
        player.setAbsorptionAmount(0);
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        player.setHealth(maxHealth == null ? 20 : maxHealth.getValue());
        player.setFoodLevel(20);
        player.setSaturation(5);
        player.setExhaustion(0);
        player.setRemainingAir(player.getMaximumAir());
        player.setFireTicks(0);
        player.setFreezeTicks(0);
        player.setArrowsInBody(0);
        player.setFallDistance(0);

        player.setRespawnLocation(null, true);
        player.setLastDeathLocation(null);
        revokeAdvancements(player);
    }

    private static void revokeAdvancements(Player player) {
        Iterator<Advancement> advancements = Bukkit.advancementIterator();
        while (advancements.hasNext()) {
            AdvancementProgress progress = player.getAdvancementProgress(advancements.next());
            // This is a copy, so it is safe to change the progress meanwhile
            for (String criteria : progress.getAwardedCriteria()) progress.revokeCriteria(criteria);
        }
    }
}
