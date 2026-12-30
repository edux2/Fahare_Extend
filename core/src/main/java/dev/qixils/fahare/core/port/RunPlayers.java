package dev.qixils.fahare.core.port;

import java.util.Set;
import java.util.UUID;

/** The players of the server, as seen by a run. */
public interface RunPlayers {

    Set<UUID> online();

    /**
     * Wipes the progress of everyone online and parks them outside the worlds of the run.
     * Called repeatedly during a reset, so players already parked must be left as they are.
     */
    void park();

    /** Puts everyone online into the new overworld, ready to play. */
    void release();
}
