package dev.qixils.fahare.core;

import dev.qixils.fahare.core.port.RunObserver;
import dev.qixils.fahare.core.port.RunPlayers;
import dev.qixils.fahare.core.port.RunWorlds;
import dev.qixils.fahare.core.port.TaskScheduler;

import java.io.IOException;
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
    private final Executor background;
    private final WorldRegenerator regenerator;

    private RunState state;
    private Phase phase = Phase.PLAYING;
    private TaskScheduler.Task abandonedCheck;

    /**
     * @param state      the state to continue from
     * @param background runs slow disk work away from the main thread
     */
    public RunManager(Settings settings, RunState state, RunStateStore store, SeedSource seeds, Backups backups,
                      TaskScheduler scheduler, RunWorlds worlds, RunPlayers players, RunObserver observer,
                      Executor background) {
        this.settings = settings;
        this.state = state;
        this.store = store;
        this.seeds = seeds;
        this.backups = backups;
        this.scheduler = scheduler;
        this.players = players;
        this.observer = observer;
        this.background = background;
        this.regenerator = new WorldRegenerator(scheduler, worlds, players, observer, backups, settings.backup());
    }

    public Phase phase() {
        return phase;
    }

    public RunState state() {
        return state;
    }

    /** Remembers the seed of a world that was not created by a reset. */
    public void adoptSeed(long seed) {
        if (state.seed().isPresent() && state.seed().getAsLong() == seed) return;
        update(state.withSeed(seed));
    }

    /** Finishes the reset that was interrupted by the last shutdown, if there was one. */
    public void resume() {
        if (state.resetPending()) endRun(1);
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

    private boolean onlyEliminatedOnline() {
        Set<UUID> online = players.online();
        return !online.isEmpty() && online.stream().allMatch(this::isEliminated);
    }

    private void endRun(int delay) {
        phase = Phase.ENDING;
        cancelAbandonedCheck();
        update(state.withResetPending(true));
        scheduler.runLater(delay, this::reset);
    }

    private void reset() {
        phase = Phase.REGENERATING;
        long seed = seeds.next();
        update(state.nextRun(seed));
        observer.resetStarted(state.runId(), seed);
        regenerator.regenerate(seed, this::finish);
    }

    private void finish() {
        phase = Phase.PLAYING;
        update(state.withResetPending(false));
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
