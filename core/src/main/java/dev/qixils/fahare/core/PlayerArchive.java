package dev.qixils.fahare.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Decides where the progress of each player is saved. What goes inside the files is up to the platform.
 */
public final class PlayerArchive {

    private static final String PLAYERS = "players";

    private final Backups backups;
    private final Path fallen;
    private final Path restored;

    public PlayerArchive(Path directory, Backups backups) {
        this.backups = backups;
        this.fallen = directory.resolve(PLAYERS).resolve("fallen");
        this.restored = directory.resolve(PLAYERS).resolve("restored");
    }

    private static Path file(Path directory, UUID player) {
        return directory.resolve(player + ".yml");
    }

    /** Where to save someone who has died in the run that is about to end. It joins the backup of that run later. */
    public Path fallen(UUID player) {
        return file(fallen, player);
    }

    /**
     * Where to save someone before taking the progress they made in the given run.
     *
     * @return empty if that run has no backup, or if the player is already in it
     */
    public Optional<Path> slot(int runId, UUID player) throws IOException {
        for (String name : backups.names()) {
            Path backup = backups.find(name).orElse(null);
            if (backup == null) continue;
            RunStateStore store = new RunStateStore(backup);
            if (!store.exists() || !store.load().includes(runId)) continue;
            Path file = file(backup.resolve(PLAYERS), player);
            return Files.exists(file) ? Optional.empty() : Optional.of(file);
        }
        return Optional.empty();
    }

    /** The progress waiting for someone since their run was restored. To be deleted once they have it. */
    public Optional<Path> restored(UUID player) {
        return Optional.of(file(restored, player)).filter(Files::exists);
    }

    /** Moves everything known about the run that has ended to its backup, or deletes it if there is none. */
    void store(Optional<Path> backup) throws IOException {
        for (Path directory : List.of(restored, fallen)) {
            if (backup.isPresent()) moveFiles(directory, backup.get().resolve(PLAYERS));
            FileTrees.delete(directory);
        }
    }

    /** Makes the players of a backup available again. */
    void restore(Path backup) throws IOException {
        moveFiles(backup.resolve(PLAYERS), restored);
    }

    /** Makes those who have died available again, because their run goes on after all. */
    void recoverFallen() throws IOException {
        moveFiles(fallen, restored);
    }

    private static void moveFiles(Path source, Path target) throws IOException {
        if (Files.notExists(source)) return;
        Files.createDirectories(target);
        try (Stream<Path> files = Files.list(source)) {
            for (Path file : files.toList()) {
                Files.move(file, target.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }
}
