package dev.qixils.fahare.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

/**
 * Everything that has to survive a server restart.
 *
 * @param runId        increases every time the worlds are replaced; tells which players missed it while offline
 * @param seed         seed shared by all the dimensions of the run, empty before the first world is created
 * @param resetPending whether a reset was announced but has not finished
 * @param deaths       deaths of each player during this run
 * @param continues    previous numbers of this same run, if it was restored from a backup
 * @param transition   what is being done with the folders of the worlds, while the worlds are being replaced
 */
public record RunState(int runId, OptionalLong seed, boolean resetPending, Map<UUID, Integer> deaths,
                       Set<Integer> continues, Optional<Transition> transition) {

    public static final RunState INITIAL = new RunState(0, OptionalLong.empty(), false, Map.of());

    /**
     * Names of the backups involved in replacing the worlds.
     *
     * @param target where the worlds of the run that ended go, empty if they are deleted
     * @param source where the new worlds come from, empty if they are generated
     */
    public record Transition(Optional<String> target, Optional<String> source) {
    }

    public RunState {
        deaths = Map.copyOf(deaths);
        continues = Set.copyOf(continues);
    }

    public RunState(int runId, OptionalLong seed, boolean resetPending, Map<UUID, Integer> deaths) {
        this(runId, seed, resetPending, deaths, Set.of(), Optional.empty());
    }

    public int deathsOf(UUID player) {
        return deaths.getOrDefault(player, 0);
    }

    /** Whether a player who was last seen in the given run still belongs to this one. */
    public boolean includes(int otherRunId) {
        return otherRunId == runId || continues.contains(otherRunId);
    }

    public RunState withDeath(UUID player) {
        Map<UUID, Integer> updated = new HashMap<>(deaths);
        updated.merge(player, 1, Integer::sum);
        return new RunState(runId, seed, resetPending, updated, continues, transition);
    }

    public RunState withSeed(long newSeed) {
        return new RunState(runId, OptionalLong.of(newSeed), resetPending, deaths, continues, transition);
    }

    /** The run is over and its worlds are going to be replaced. */
    public RunState ending() {
        return new RunState(runId, seed, true, deaths, continues, transition);
    }

    /** The worlds are in place and the run can be played. */
    public RunState ready() {
        return new RunState(runId, seed, false, deaths, continues, Optional.empty());
    }

    /** A clean run with a new seed. */
    public RunState nextRun(long newSeed, Transition newTransition) {
        return new RunState(runId + 1, OptionalLong.of(newSeed), true, Map.of(), Set.of(), Optional.of(newTransition));
    }

    /** Eliminated players get one life back, or else a run that goes on after ending would be over before it starts. */
    public RunState revived(int lives) {
        Map<UUID, Integer> revived = new HashMap<>();
        deaths.forEach((player, count) -> {
            int remaining = Math.min(count, lives - 1);
            if (remaining > 0) revived.put(player, remaining);
        });
        return new RunState(runId, seed, resetPending, revived, continues, transition);
    }

    /** This same run, played again under a new number. */
    public RunState resumedAs(int newRunId, int lives, Optional<Transition> newTransition) {
        Set<Integer> numbers = new HashSet<>(continues);
        numbers.add(runId);
        return new RunState(newRunId, seed, true, revived(lives).deaths(), numbers, newTransition);
    }
}
