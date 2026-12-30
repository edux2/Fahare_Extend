package dev.qixils.fahare.core;

/** What a death means for the current run. */
public enum DeathOutcome {
    /** The player has lives left and respawns normally. */
    SURVIVED,
    /** The player is out, but the run goes on. */
    ELIMINATED,
    /** The player is out and the run is over: a reset has been scheduled. */
    ENDED_RUN,
    /** The death happened while worlds were being regenerated and does not count. */
    IGNORED;

    public boolean isEliminated() {
        return this == ELIMINATED || this == ENDED_RUN;
    }
}
