package dev.qixils.fahare.paper;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;

/** Lets everyone know, quite loudly, that a player has died. */
public final class DeathEffects {

    private static final Sound THUNDER =
            Sound.sound(Key.key("minecraft", "entity.lightning_bolt.thunder"), Sound.Source.MASTER, 1, 1);

    private final PluginConfig config;

    public DeathEffects(PluginConfig config) {
        this.config = config;
    }

    public void play(String playerName, Location location, boolean endedRun) {
        // Only the looks of a lightning bolt: it does not burn or hurt anything
        if (config.lightning() && location.isWorldLoaded()) {
            location.getWorld().strikeLightningEffect(location);
        }

        Component automaticTitle = translatable("fhr.title.death", NamedTextColor.RED, text(playerName));
        Component automaticSubtitle = translatable("fhr.title.resetting", NamedTextColor.GRAY);
        Component title = format(config.title(), automaticTitle, playerName);
        Component subtitle = endedRun ? format(config.resetSubtitle(), automaticSubtitle, playerName) : Component.empty();
        boolean hasTitle = !title.equals(Component.empty()) || !subtitle.equals(Component.empty());
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (config.sound()) player.playSound(THUNDER, Sound.Emitter.self());
            if (hasTitle) player.showTitle(Title.title(title, subtitle));
        }
    }

    /** @param automatic text used when the owner did not write their own; the server translates it for each player */
    private static Component format(String template, Component automatic, String playerName) {
        if (template.isBlank()) return Component.empty();
        if (template.trim().equalsIgnoreCase(PluginConfig.AUTOMATIC)) return automatic;
        // The name is inserted as plain text, so it can never be mistaken for formatting
        return MiniMessage.miniMessage().deserialize(
                template.replace("{player}", "<player>"),
                Placeholder.unparsed("player", playerName)
        );
    }
}
