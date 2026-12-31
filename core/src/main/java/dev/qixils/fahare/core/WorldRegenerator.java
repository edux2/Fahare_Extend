package dev.qixils.fahare.core;

import dev.qixils.fahare.core.port.RunObserver;
import dev.qixils.fahare.core.port.RunPlayers;
import dev.qixils.fahare.core.port.RunWorlds;
import dev.qixils.fahare.core.port.TaskScheduler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Replaces the worlds of a run, spreading the work over several ticks: first everything is unloaded,
 * then the old folders are discarded, and finally each dimension is created with the same seed,
 * or loaded if it comes from a backup.
 */
final class WorldRegenerator {

    /** Ten seconds. Something, usually another plugin, is holding a world if it takes longer. */
    static final int MAX_UNLOAD_ATTEMPTS = 200;

    private final TaskScheduler scheduler;
    private final RunWorlds worlds;
    private final RunPlayers players;
    private final RunObserver observer;

    WorldRegenerator(TaskScheduler scheduler, RunWorlds worlds, RunPlayers players, RunObserver observer) {
        this.scheduler = scheduler;
        this.worlds = worlds;
        this.players = players;
        this.observer = observer;
    }

    /**
     * @param target       backup to move the current worlds to, empty to delete them
     * @param source       backup to take the new worlds from, empty to generate them
     * @param whenDone     called once the new worlds are ready
     * @param whenNotDone  called if the worlds could not be replaced and are still the old ones
     */
    record Job(long seed, Optional<Path> target, Optional<Path> source, Runnable whenDone, Runnable whenNotDone) {
    }

    void run(Job job) {
        Set<Dimension> remaining = EnumSet.noneOf(Dimension.class);
        remaining.addAll(worlds.dimensions());
        unload(job, remaining, 1);
    }

    /** Whether a backup has all the worlds that this server needs. */
    boolean isComplete(Path backup) {
        return folders().values().stream().allMatch(folder -> Files.isDirectory(inside(backup, folder)));
    }

    /** Whether a backup has any world left. */
    boolean hasWorlds(Path backup) {
        return folders().values().stream().anyMatch(folder -> Files.exists(inside(backup, folder)));
    }

    private Map<Dimension, Path> folders() {
        Map<Dimension, Path> folders = new EnumMap<>(Dimension.class);
        for (Dimension dimension : worlds.dimensions()) folders.put(dimension, worlds.folder(dimension));
        return folders;
    }

    private static Path inside(Path backup, Path folder) {
        return backup.resolve(folder.getFileName().toString());
    }

    private void unload(Job job, Set<Dimension> remaining, int attempt) {
        if (!worlds.isTicking()) {
            // Again on every attempt: someone may have joined in the meantime
            players.park();
            remaining.removeIf(dimension -> worlds.unload(dimension, job.target().isPresent()));
        }
        if (remaining.isEmpty()) {
            replaceFolders(job);
            nextTick(() -> create(job, List.copyOf(worlds.dimensions()).iterator()));
        } else if (attempt < MAX_UNLOAD_ATTEMPTS) {
            nextTick(() -> unload(job, remaining, attempt + 1));
        } else {
            // Nothing has been moved or deleted yet, so bring back what was unloaded
            for (Dimension dimension : remaining) {
                observer.dimensionFailed(dimension, new IllegalStateException("The world could not be unloaded"));
            }
            for (Dimension dimension : worlds.dimensions()) {
                if (!remaining.contains(dimension)) tryCreate(dimension, job.seed());
            }
            job.whenNotDone().run();
        }
    }

    private void replaceFolders(Job job) {
        folders().forEach((dimension, folder) -> {
            Optional<Path> origin = job.source().map(source -> inside(source, folder));
            // Already in place: this is being repeated after a shutdown
            if (origin.isPresent() && Files.notExists(origin.get())) return;
            // Likewise, what is there now is only what the server generated when it started
            Path destination = job.target().map(target -> inside(target, folder)).filter(Files::notExists).orElse(null);
            observer.folderDiscarded(folder, destination);
            try {
                if (destination == null) FileTrees.delete(folder);
                else FileTrees.move(folder, destination);
                if (origin.isPresent()) FileTrees.move(origin.get(), folder);
            } catch (IOException e) {
                observer.dimensionFailed(dimension, e);
            }
        });
    }

    private void create(Job job, Iterator<Dimension> pending) {
        if (!pending.hasNext()) {
            job.whenDone().run();
            return;
        }
        if (!worlds.isTicking()) {
            Dimension dimension = pending.next();
            if (tryCreate(dimension, job.seed())) observer.dimensionCreated(dimension);
        }
        nextTick(() -> create(job, pending));
    }

    private boolean tryCreate(Dimension dimension, long seed) {
        try {
            worlds.create(dimension, seed);
            return true;
        } catch (Exception e) {
            observer.dimensionFailed(dimension, e);
            return false;
        }
    }

    private void nextTick(Runnable action) {
        scheduler.runLater(1, action);
    }
}
