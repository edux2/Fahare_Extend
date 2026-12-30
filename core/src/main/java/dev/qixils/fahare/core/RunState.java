package dev.qixils.fahare.core;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * Everything that has to survive a server restart.
 *
 * @param runId        increases with every reset; tells which players missed one while offline
 * @param seed         seed shared by all the dimensions of the run, empty before the first world is created
 * @param resetPending whether a reset was announced but has not finished
 * @param deaths       deaths of each player during this run
 */
public record RunState(int runId, OptionalLong seed, boolean resetPending, Map<UUID, Integer> deaths) {

    public static final RunState INITIAL = new RunState(0, OptionalLong.empty(), false, Map.of());

    public RunState {
        deaths = Map.copyOf(deaths);
    }

    public int deathsOf(UUID player) {
        return deaths.getOrDefault(player, 0);
    }

    public RunState withDeath(UUID player) {
        Map<UUID, Integer> updated = new HashMap<>(deaths);
        updated.merge(player, 1, Integer::sum);
        return new RunState(runId, seed, resetPending, updated);
    }

    public RunState withSeed(long newSeed) {
        return new RunState(runId, OptionalLong.of(newSeed), resetPending, deaths);
    }

    public RunState withResetPending(boolean pending) {
        return new RunState(runId, seed, pending, deaths);
    }

    /** A clean run with a new seed. It stays pending until its worlds exist. */
    public RunState nextRun(long newSeed) {
        return new RunState(runId + 1, OptionalLong.of(newSeed), true, Map.of());
    }
}
