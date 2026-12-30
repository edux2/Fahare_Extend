package dev.qixils.fahare.core;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Properties;
import java.util.UUID;

/** Keeps the {@link RunState} in a small properties file. */
public final class RunStateStore {

    private static final String RUN_ID = "run-id";
    private static final String SEED = "seed";
    private static final String RESET_PENDING = "reset-pending";
    private static final String DEATHS_PREFIX = "deaths.";

    private final Path file;
    private final Path legacyFile;

    public RunStateStore(Path directory) {
        this.file = directory.resolve("state.properties");
        // Written by Fahare 1.4 and earlier: just the number of the last reset
        this.legacyFile = directory.resolve("current-reset-id.txt");
    }

    /**
     * @throws IOException if there is a saved state but it cannot be understood
     */
    public RunState load() throws IOException {
        try {
            if (Files.exists(file)) return read();
            if (Files.exists(legacyFile)) {
                int runId = Integer.parseInt(Files.readString(legacyFile).trim());
                return new RunState(runId, OptionalLong.empty(), false, Map.of());
            }
            return RunState.INITIAL;
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid saved state", e);
        }
    }

    private RunState read() throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file)) {
            properties.load(reader);
        }
        String seed = properties.getProperty(SEED);
        Map<UUID, Integer> deaths = new HashMap<>();
        for (String name : properties.stringPropertyNames()) {
            if (!name.startsWith(DEATHS_PREFIX)) continue;
            deaths.put(
                    UUID.fromString(name.substring(DEATHS_PREFIX.length())),
                    Integer.parseInt(properties.getProperty(name))
            );
        }
        return new RunState(
                Integer.parseInt(properties.getProperty(RUN_ID, "0")),
                seed == null ? OptionalLong.empty() : OptionalLong.of(Long.parseLong(seed)),
                Boolean.parseBoolean(properties.getProperty(RESET_PENDING)),
                deaths
        );
    }

    /** Replaces the file in one step, so a crash never leaves half a state behind. */
    public void save(RunState state) throws IOException {
        Properties properties = new Properties();
        properties.setProperty(RUN_ID, Integer.toString(state.runId()));
        state.seed().ifPresent(seed -> properties.setProperty(SEED, Long.toString(seed)));
        properties.setProperty(RESET_PENDING, Boolean.toString(state.resetPending()));
        state.deaths().forEach((player, deaths) ->
                properties.setProperty(DEATHS_PREFIX + player, Integer.toString(deaths)));

        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try (Writer writer = Files.newBufferedWriter(temporary)) {
            properties.store(writer, "Managed by Fahare, do not edit while the server is running");
        }
        try {
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
