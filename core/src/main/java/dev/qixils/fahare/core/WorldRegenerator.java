package dev.qixils.fahare.core;

import dev.qixils.fahare.core.port.RunObserver;
import dev.qixils.fahare.core.port.RunPlayers;
import dev.qixils.fahare.core.port.RunWorlds;
import dev.qixils.fahare.core.port.TaskScheduler;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Replaces the worlds of a run, spreading the work over several ticks: first everything is unloaded,
 * then the old folders are discarded, and finally each dimension is created with the same seed.
 */
final class WorldRegenerator {

    /** Ten seconds. Something, usually another plugin, is holding a world if it takes longer. */
    static final int MAX_UNLOAD_ATTEMPTS = 200;

    private final TaskScheduler scheduler;
    private final RunWorlds worlds;
    private final RunPlayers players;
    private final RunObserver observer;
    private final Backups backups;
    private final boolean backup;

    WorldRegenerator(TaskScheduler scheduler, RunWorlds worlds, RunPlayers players, RunObserver observer,
                     Backups backups, boolean backup) {
        this.scheduler = scheduler;
        this.worlds = worlds;
        this.players = players;
        this.observer = observer;
        this.backups = backups;
        this.backup = backup;
    }

    void regenerate(long seed, Runnable whenDone) {
        Map<Dimension, Path> folders = new EnumMap<>(Dimension.class);
        for (Dimension dimension : worlds.dimensions()) {
            folders.put(dimension, worlds.folder(dimension));
        }
        Set<Dimension> remaining = EnumSet.noneOf(Dimension.class);
        remaining.addAll(folders.keySet());
        unload(new Job(seed, folders, whenDone), remaining, 1);
    }

    private void unload(Job job, Set<Dimension> remaining, int attempt) {
        if (!worlds.isTicking()) {
            // Again on every attempt: someone may have joined in the meantime
            players.park();
            remaining.removeIf(dimension -> worlds.unload(dimension, backup));
        }
        if (remaining.isEmpty()) {
            discardFolders(job);
            nextTick(() -> create(job, List.copyOf(job.folders().keySet()).iterator()));
        } else if (attempt < MAX_UNLOAD_ATTEMPTS) {
            nextTick(() -> unload(job, remaining, attempt + 1));
        } else {
            // Nothing has been deleted yet, so bring back what was unloaded and keep playing in the old worlds
            for (Dimension dimension : remaining) {
                observer.dimensionFailed(dimension, new IllegalStateException("The world could not be unloaded"));
            }
            for (Dimension dimension : job.folders().keySet()) {
                if (!remaining.contains(dimension)) tryCreate(dimension, job.seed());
            }
            job.whenDone().run();
        }
    }

    private void discardFolders(Job job) {
        Path target = null;
        if (backup) {
            try {
                target = backups.create();
            } catch (IOException e) {
                observer.backupFailed(e);
            }
        }
        for (Map.Entry<Dimension, Path> entry : job.folders().entrySet()) {
            Path folder = entry.getValue();
            Path destination = target == null ? null : target.resolve(folder.getFileName().toString());
            observer.folderDiscarded(folder, destination);
            try {
                if (destination == null) FileTrees.delete(folder);
                else FileTrees.move(folder, destination);
            } catch (IOException e) {
                observer.dimensionFailed(entry.getKey(), e);
            }
        }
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

    private record Job(long seed, Map<Dimension, Path> folders, Runnable whenDone) {
    }
}
