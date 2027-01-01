package dev.qixils.fahare.core;

import dev.qixils.fahare.core.RunState.Transition;
import dev.qixils.fahare.core.port.RunObserver;
import dev.qixils.fahare.core.port.RunPlayers;
import dev.qixils.fahare.core.port.RunWorlds;
import dev.qixils.fahare.core.port.TaskScheduler;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * Decides when a run ends and drives the reset. Must only be used from the main thread of the server.
 */
public final class RunManager {

    public enum Phase {
        /** A run is being played. */
        PLAYING,
        /** The run is over and the reset is about to start. */
        ENDING,
        /** Worlds are being replaced. Some of them may not exist right now. */
        REGENERATING
    }

    private final Settings settings;
    private final RunStateStore store;
    private final SeedSource seeds;
    private final TaskScheduler scheduler;
    private final RunPlayers players;
    private final RunObserver observer;
    private final Backups backups;
    private final PlayerArchive archive;
    private final Executor background;
    private final WorldRegenerator regenerator;

    private RunState state;
    /** The only thing here that other threads may read, to know what to do with players who are connecting. */
    private volatile Phase phase = Phase.PLAYING;
    private TaskScheduler.Task abandonedCheck;

    /**
     * @param state      the state to continue from
     * @param background runs slow disk work away from the main thread
     */
    public RunManager(Settings settings, RunState state, RunStateStore store, SeedSource seeds, Backups backups,
                      PlayerArchive archive, TaskScheduler scheduler, RunWorlds worlds, RunPlayers players, RunObserver observer,
                      Executor background) {
        this.settings = settings;
        this.state = state;
        this.store = store;
        this.seeds = seeds;
        this.backups = backups;
        this.archive = archive;
        this.scheduler = scheduler;
        this.players = players;
        this.observer = observer;
        this.background = background;
        this.regenerator = new WorldRegenerator(scheduler, worlds, players, observer);
    }

    public Phase phase() {
        return phase;
    }

    public RunState state() {
        return state;
    }

    /** Remembers the seed of a world that was not created by a reset. */
    public void adoptSeed(long seed) {
        // The world that is loaded now may be the one that was about to be replaced
        if (state.transition().isPresent()) return;
        if (state.seed().isPresent() && state.seed().getAsLong() == seed) return;
        update(state.withSeed(seed));
    }

    /** Finishes what was interrupted by the last shutdown, if there was anything. */
    public void resume() {
        if (state.transition().isPresent()) {
            phase = Phase.REGENERATING;
            scheduler.runLater(1, this::replaceWorlds);
        } else if (state.resetPending()) {
            endRun(1);
        }
    }

    /** Whether the progress of players is worth saving, because the worlds of this run are going to be kept too. */
    public boolean keepsBackups() {
        return settings.backup();
    }

    public boolean isEliminated(UUID player) {
        return state.deathsOf(player) >= settings.lives();
    }

    public DeathOutcome recordDeath(UUID player) {
        if (phase == Phase.REGENERATING) return DeathOutcome.IGNORED;
        // There is nothing left to survive, whatever lives the player had
        if (phase == Phase.ENDING) return DeathOutcome.ELIMINATED;

        update(state.withDeath(player));
        if (!isEliminated(player)) return DeathOutcome.SURVIVED;
        if (!settings.autoReset() || !(settings.anyDeath() || onlyEliminatedOnline())) return DeathOutcome.ELIMINATED;

        endRun(settings.resetDelayTicks());
        return DeathOutcome.ENDED_RUN;
    }

    /**
     * Call after someone joins or leaves. If only eliminated players are left, nobody can end the run by dying,
     * so it is reset once the others have had some time to come back.
     */
    public void onlinePlayersChanged() {
        if (phase != Phase.PLAYING || !settings.autoReset() || settings.abandonedGraceTicks() < 0) return;
        if (!onlyEliminatedOnline()) {
            cancelAbandonedCheck();
        } else if (abandonedCheck == null) {
            abandonedCheck = scheduler.runLater(Math.max(1, settings.abandonedGraceTicks()), () -> {
                abandonedCheck = null;
                if (phase == Phase.PLAYING && onlyEliminatedOnline()) endRun(1);
            });
        }
    }

    /**
     * Resets the worlds regardless of the rules.
     *
     * @return false if a reset is already on its way
     */
    public boolean requestReset() {
        if (phase != Phase.PLAYING) return false;
        endRun(1);
        return true;
    }

    /**
     * Goes back to a run from a backup, with its players. The current run ends as in any other reset, which includes
     * getting its own backup. The restored backup is used up.
     */
    public RestoreOutcome requestRestore(String name) throws IOException {
        if (phase != Phase.PLAYING) return RestoreOutcome.BUSY;
        Optional<Path> backup = backups.find(name);
        if (backup.isEmpty()) return RestoreOutcome.NOT_FOUND;
        if (!regenerator.isComplete(backup.get())) return RestoreOutcome.INCOMPLETE;
        // Unlike a reset, it is not saved as pending: if the server stops right now, the current run just goes on
        phase = Phase.ENDING;
        cancelAbandonedCheck();
        scheduler.runLater(1, () -> restore(name, backup.get()));
        return RestoreOutcome.STARTED;
    }

    private boolean onlyEliminatedOnline() {
        Set<UUID> online = players.online();
        return !online.isEmpty() && online.stream().allMatch(this::isEliminated);
    }

    private void endRun(int delay) {
        phase = Phase.ENDING;
        cancelAbandonedCheck();
        update(state.ending());
        scheduler.runLater(delay, this::reset);
    }

    private void reset() {
        Optional<String> target;
        try {
            target = backUpState();
        } catch (IOException | SecurityException e) {
            cancel(e);
            return;
        }
        Transition transition = new Transition(target, Optional.empty());
        update(state.nextRun(seeds.next(), transition));
        replaceWorlds();
    }

    private void restore(String name, Path backup) {
        RunState saved = null;
        try {
            RunStateStore savedState = new RunStateStore(backup);
            // Backups made by older versions only have the worlds
            if (savedState.exists()) saved = savedState.load();
        } catch (IOException e) {
            observer.backupFailed(e);
        }
        Optional<String> target;
        try {
            target = backUpState();
        } catch (IOException | SecurityException e) {
            cancel(e);
            return;
        }
        Transition transition = new Transition(target, Optional.of(name));
        update(saved == null
                ? state.nextRun(seeds.next(), transition)
                : saved.resumedAs(state.runId() + 1, settings.lives(), Optional.of(transition)));
        replaceWorlds();
    }

    /**
     * Creates the backup of the current run. The worlds are moved there later, once they are unloaded.
     *
     * @return its name, or empty if backups are disabled
     * @throws IOException if it could not be created. Nothing is left of it, and the run can go on
     */
    private Optional<String> backUpState() throws IOException {
        Optional<Path> backup = settings.backup() ? Optional.of(backups.create()) : Optional.empty();
        try {
            if (backup.isPresent()) new RunStateStore(backup.get()).save(state);
            archive.store(backup);
        } catch (IOException | SecurityException e) {
            // There are no worlds in it yet, only players
            backup.ifPresent(this::releaseBackup);
            throw e;
        }
        return backup.map(path -> path.getFileName().toString());
    }

    /** Goes on with the current run, because its worlds would be lost if they were replaced now. */
    private void cancel(Exception cause) {
        observer.backupFailed(cause);
        try {
            archive.recoverFallen();
        } catch (IOException e) {
            observer.backupFailed(e);
        }
        phase = Phase.PLAYING;
        update(state.revived(settings.lives()).ready());
        players.revive();
        observer.resetCancelled();
        onlinePlayersChanged();
    }

    private void replaceWorlds() {
        phase = Phase.REGENERATING;
        Transition transition = state.transition().orElseThrow();
        long seed = state.seed().orElseGet(seeds::next);
        transition.source().ifPresentOrElse(
                name -> observer.restoreStarted(state.runId(), name),
                () -> observer.resetStarted(state.runId(), seed)
        );
        Optional<Path> target = transition.target().flatMap(this::findBackup);
        Optional<Path> source = transition.source().flatMap(this::findBackup);
        regenerator.run(new WorldRegenerator.Job(seed, target, source,
                () -> {
                    source.ifPresent(this::releaseBackup);
                    play(state.ready());
                },
                () -> {
                    // The worlds are the same as before, so the players must be too
                    RunState continued = target.map(this::continueFrom).orElse(state);
                    target.ifPresent(this::releaseBackup);
                    play(continued.ready());
                }));
    }

    private RunState continueFrom(Path backup) {
        try {
            return new RunStateStore(backup).load().resumedAs(state.runId(), settings.lives(), Optional.empty());
        } catch (IOException e) {
            observer.backupFailed(e);
            return state;
        }
    }

    private Optional<Path> findBackup(String name) {
        try {
            return backups.find(name);
        } catch (IOException e) {
            observer.backupFailed(e);
            return Optional.empty();
        }
    }

    /** Hands over the players of a backup whose worlds are the current ones, and deletes what is left of it. */
    private void releaseBackup(Path backup) {
        try {
            archive.restore(backup);
            // If a world could not be moved, this is the only place where it still is
            if (!regenerator.hasWorlds(backup)) FileTrees.delete(backup);
        } catch (IOException e) {
            observer.backupFailed(e);
        }
    }

    private void play(RunState newState) {
        phase = Phase.PLAYING;
        update(newState);
        players.release();
        observer.resetFinished();
        background.execute(() -> {
            try {
                backups.prune(settings.maxBackups());
            } catch (IOException e) {
                observer.backupFailed(e);
            }
        });
        onlinePlayersChanged();
    }

    private void cancelAbandonedCheck() {
        if (abandonedCheck == null) return;
        abandonedCheck.cancel();
        abandonedCheck = null;
    }

    private void update(RunState newState) {
        state = newState;
        try {
            store.save(newState);
        } catch (IOException e) {
            observer.stateNotSaved(e);
        }
    }
}
