package dev.qixils.fahare.paper;

import dev.qixils.fahare.core.SeedSource;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.bukkit.Difficulty;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.Properties;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;

/** The few options of server.properties that also apply to the worlds of a run. */
public record ServerProperties(OptionalLong seed, @Nullable Difficulty difficulty) {

    public static ServerProperties load(Path file, ComponentLogger logger) {
        Properties properties = new Properties();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file)) {
                properties.load(reader);
            } catch (IOException | IllegalArgumentException e) {
                logger.warn(translatable("fhr.log.error.properties"), e);
            }
        }

        OptionalLong seed = SeedSource.parse(properties.getProperty("level-seed"));
        if (seed.isPresent()) logger.info(translatable("fhr.log.info.found-seed", text(seed.getAsLong())));
        else logger.info(translatable("fhr.log.info.missing-seed"));

        return new ServerProperties(seed, difficulty(properties.getProperty("difficulty", ""), logger));
    }

    private static @Nullable Difficulty difficulty(String name, ComponentLogger logger) {
        if (name.isBlank()) return null;
        try {
            Difficulty difficulty = Difficulty.valueOf(name.trim().toUpperCase(Locale.ROOT));
            logger.info(translatable("fhr.log.info.difficulty", text(difficulty.name())));
            return difficulty;
        } catch (IllegalArgumentException e) {
            logger.warn(translatable("fhr.log.error.difficulty", text(name)));
            return null;
        }
    }
}
