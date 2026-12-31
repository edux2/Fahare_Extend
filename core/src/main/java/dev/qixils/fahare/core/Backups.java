package dev.qixils.fahare.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Dated folders holding past runs: the folder of each dimension, the state of the run and, in {@link PlayerArchive},
 * its players.
 */
public final class Backups {

    private static final Pattern NAME = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})-(\\d{1,9})");

    private final Path root;
    private final Clock clock;

    public Backups(Path root, Clock clock) {
        this.root = root;
        this.clock = clock;
    }

    /** Creates the folder for a new backup, named after today's date and a counter. */
    public Path create() throws IOException {
        Files.createDirectories(root);
        String today = LocalDate.now(clock).toString();
        // Continue after the newest one: reusing the number of a pruned backup would make it look older than it is
        int next = list().stream()
                .filter(backup -> backup.date().equals(today))
                .mapToInt(Backup::number)
                .max().orElse(0) + 1;
        return Files.createDirectory(root.resolve(today + '-' + next));
    }

    /** The names of all the backups, newest first. */
    public List<String> names() throws IOException {
        return list().reversed().stream().map(backup -> backup.path().getFileName().toString()).toList();
    }

    /** Where the backup with the given name is, if it exists. Safe to use with names written by players. */
    public Optional<Path> find(String name) throws IOException {
        return list().stream().map(Backup::path).filter(path -> path.getFileName().toString().equals(name)).findAny();
    }

    /** Deletes the oldest backups until only {@code keep} remain. Other files in the folder are left alone. */
    public void prune(int keep) throws IOException {
        if (keep <= 0) return;
        List<Backup> backups = list();
        for (Backup backup : backups.subList(0, Math.max(0, backups.size() - keep))) {
            FileTrees.delete(backup.path());
        }
    }

    /** Oldest first. */
    private List<Backup> list() throws IOException {
        if (Files.notExists(root)) return List.of();
        try (Stream<Path> children = Files.list(root)) {
            return children
                    .filter(Files::isDirectory)
                    .map(Backup::of)
                    .flatMap(Stream::ofNullable)
                    .sorted(Comparator.comparing(Backup::date).thenComparingInt(Backup::number))
                    .toList();
        }
    }

    private record Backup(Path path, String date, int number) {
        private static Backup of(Path path) {
            Matcher matcher = NAME.matcher(path.getFileName().toString());
            return matcher.matches() ? new Backup(path, matcher.group(1), Integer.parseInt(matcher.group(2))) : null;
        }
    }
}
