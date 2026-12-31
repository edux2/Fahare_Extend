package dev.qixils.fahare.paper;

import com.destroystokyo.paper.ClientOption;
import io.papermc.paper.connection.PlayerConfigurationConnection;
import net.kyori.adventure.translation.GlobalTranslator;
import net.kyori.adventure.translation.Translator;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static net.kyori.adventure.text.Component.translatable;

/** Players who are going to appear in a world of the run, but have not joined yet. Can be used from any thread. */
public final class PendingLogins {

    private final Map<UUID, PlayerConfigurationConnection> connections = new ConcurrentHashMap<>();

    void add(UUID player, PlayerConfigurationConnection connection) {
        connections.put(player, connection);
    }

    void remove(UUID player) {
        connections.remove(player);
    }

    /** Asks them to try again, because the world they were waiting for is going to be unloaded. */
    void turnAway() {
        connections.values().removeIf(connection -> {
            // Not every version translates messages for players who have not joined yet
            Locale locale = Translator.parseLocale(connection.getClientOption(ClientOption.LOCALE));
            connection.disconnect(GlobalTranslator.render(
                    translatable("fhr.kick.resetting"), locale == null ? Locale.US : locale));
            return true;
        });
    }
}
