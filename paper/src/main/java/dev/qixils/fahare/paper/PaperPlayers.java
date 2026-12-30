package dev.qixils.fahare.paper;

import dev.qixils.fahare.core.port.RunPlayers;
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

import java.util.Iterator;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;

/** The players of a Paper server. */
public final class PaperPlayers implements RunPlayers {

    private final PaperWorlds worlds;
    private final IntSupplier currentRun;
    private final NamespacedKey lastRunKey;

    public PaperPlayers(Plugin plugin, PaperWorlds worlds, IntSupplier currentRun) {
        this.worlds = worlds;
        this.currentRun = currentRun;
        // Same name as in older versions, so players keep their mark after updating
        this.lastRunKey = new NamespacedKey(plugin, "last_reset_id");
    }

    @Override
    public Set<UUID> online() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getUniqueId).collect(Collectors.toSet());
    }

    @Override
    public void park() {
        for (Player player : Bukkit.getOnlinePlayers()) park(player);
    }

    public void park(Player player) {
        // Someone looking at the death screen cannot be teleported
        if (player.isDead()) player.spigot().respawn();
        if (missedReset(player)) wipe(player);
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

    public void release(Player player) {
        Location spawn = worlds.spawn();
        // Already reported. Limbo is safer than an overworld that will never be reset
        if (spawn == null) return;
        if (player.isDead()) player.spigot().respawn();
        detach(player);
        player.setGameMode(GameMode.SURVIVAL);
        player.teleport(spawn);
    }

    /** Whether the player still carries the progress of a previous run. */
    public boolean missedReset(Player player) {
        return player.getPersistentDataContainer().getOrDefault(lastRunKey, PersistentDataType.INTEGER, 0) < currentRun.getAsInt();
    }

    /** Players cannot be moved to another world while riding, being ridden, sleeping or watching through someone. */
    private static void detach(Player player) {
        if (player.isSleeping()) player.wakeup(false);
        if (player.getSpectatorTarget() != null) player.setSpectatorTarget(null);
        player.leaveVehicle();
        player.eject();
    }

    /** Leaves the player as if they had just joined for the first time. */
    public void wipe(Player player) {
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

        player.getPersistentDataContainer().set(lastRunKey, PersistentDataType.INTEGER, currentRun.getAsInt());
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
