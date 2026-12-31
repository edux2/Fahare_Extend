package dev.qixils.fahare.paper;

import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.bukkit.Difficulty;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;

/** Reads difficulties from configuration files. */
final class Difficulties {

    private Difficulties() {
    }

    /**
     * @param value a name or a number from 0 to 3, like in server.properties
     * @param file  where it comes from, to mention it in the console
     * @return null if there is no difficulty, or if it is not valid
     */
    static @Nullable Difficulty read(String value, String file, ComponentLogger logger) {
        Difficulty difficulty = switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "" -> null;
            case "peaceful", "0" -> Difficulty.PEACEFUL;
            case "easy", "1" -> Difficulty.EASY;
            case "normal", "2" -> Difficulty.NORMAL;
            case "hard", "3" -> Difficulty.HARD;
            default -> {
                logger.warn(translatable("fhr.log.error.difficulty", text(value), text(file)));
                yield null;
            }
        };
        if (difficulty != null) logger.info(translatable("fhr.log.info.difficulty", text(difficulty.name()), text(file)));
        return difficulty;
    }
}
