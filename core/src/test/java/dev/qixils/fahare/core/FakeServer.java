package dev.qixils.fahare.core;

import dev.qixils.fahare.core.port.RunObserver;
import dev.qixils.fahare.core.port.RunPlayers;
import dev.qixils.fahare.core.port.RunWorlds;
import dev.qixils.fahare.core.port.TaskScheduler;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** A server in memory, with real folders on disk, whose time only advances when told to. */
final class FakeServer implements TaskScheduler, RunWorlds, RunPlayers, RunObserver {

    final Path root;
    final Set<UUID> online = new LinkedHashSet<>();
    final Map<Dimension, Long> loaded = new EnumMap<>(Dimension.class);
    final Set<Dimension> dimensions = EnumSet.allOf(Dimension.class);
    final Set<Dimension> stuck = EnumSet.noneOf(Dimension.class);
    final Set<Dimension> broken = EnumSet.noneOf(Dimension.class);
    final List<String> log = new ArrayList<>();
    boolean ticking;
    boolean parked;
    private final List<Entry> tasks = new ArrayList<>();
    private int now;

    FakeServer(Path root) {
        this.root = root;
        for (Dimension dimension : Dimension.values()) create(dimension, 1);
        log.clear();
    }

    void tick(int ticks) {
        for (int i = 0; i < ticks; i++) {
            now++;
            for (Entry entry : List.copyOf(tasks)) {
                if (entry.time > now || !tasks.remove(entry)) continue;
                entry.action.run();
            }
        }
    }

    @Override
    public Task runLater(int ticks, Runnable action) {
        Entry entry = new Entry(now + ticks, action);
        tasks.add(entry);
        return () -> tasks.remove(entry);
    }

    @Override
    public Set<Dimension> dimensions() {
        return dimensions;
    }

    @Override
    public boolean isTicking() {
        return ticking;
    }

    @Override
    public Path folder(Dimension dimension) {
        return root.resolve("world").resolve(dimension.name());
    }

    @Override
    public boolean unload(Dimension dimension, boolean save) {
        if (stuck.contains(dimension) || (!parked && !online.isEmpty())) return false;
        loaded.remove(dimension);
        log.add("unload " + dimension);
        return true;
    }

    @Override
    public void create(Dimension dimension, long seed) {
        if (broken.contains(dimension)) throw new IllegalStateException("broken");
        try {
            Files.createDirectories(folder(dimension));
            Path level = folder(dimension).resolve("level");
            // Like the real thing: a world that is already on disk keeps its own seed
            if (Files.exists(level)) seed = Long.parseLong(Files.readString(level));
            else Files.writeString(level, Long.toString(seed));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        loaded.put(dimension, seed);
        log.add("create " + dimension);
    }

    @Override
    public Set<UUID> online() {
        return online;
    }

    @Override
    public void park() {
        parked = true;
    }

    @Override
    public void release() {
        parked = false;
        log.add("release");
    }

    @Override
    public void revive() {
        log.add("revive");
    }

    @Override
    public void resetStarted(int runId, long seed) {
        log.add("started " + runId);
    }

    @Override
    public void restoreStarted(int runId, String backup) {
        log.add("restoring " + runId);
    }

    @Override
    public void folderDiscarded(Path folder, Path backup) {
        log.add((backup == null ? "delete " : "backup ") + folder.getFileName());
    }

    @Override
    public void dimensionCreated(Dimension dimension) {
    }

    @Override
    public void dimensionFailed(Dimension dimension, Exception cause) {
        log.add("failed " + dimension);
    }

    @Override
    public void backupFailed(Exception cause) {
        log.add("backup failed");
    }

    @Override
    public void stateNotSaved(Exception cause) {
        log.add("state not saved");
    }

    @Override
    public void resetCancelled() {
        log.add("cancelled");
    }

    @Override
    public void resetFinished() {
        log.add("finished");
    }

    private record Entry(int time, Runnable action) {
    }
}
