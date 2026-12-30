package dev.qixils.fahare.paper;

import net.kyori.adventure.translation.GlobalTranslator;
import net.kyori.adventure.translation.TranslationStore;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

/** Makes the messages in the Fahare_*.properties files available to players and to the console. */
public final class Translations {

    private static final List<Locale> LOCALES = List.of(Locale.US, Locale.of("es"), Locale.of("ar", "SA"));

    private Translations() {
    }

    public static void register(Plugin plugin) {
        TranslationStore.StringBased<MessageFormat> store =
                TranslationStore.messageFormat(new NamespacedKey(plugin, "translations"));
        store.defaultLocale(Locale.US);
        for (Locale locale : LOCALES) {
            store.registerAll(locale, ResourceBundle.getBundle("Fahare", locale), false);
        }
        GlobalTranslator.translator().addSource(store);
    }
}
