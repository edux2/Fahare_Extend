package dev.qixils.fahare.core.port;

import dev.qixils.fahare.core.PlayerArchive;

import java.util.Set;
import java.util.UUID;

/** The players of the server, as seen by a run. */
public interface RunPlayers {

    Set<UUID> online();

    /**
     * Takes the progress of the previous run from everyone online, saving it in the {@link PlayerArchive} if there is
     * somewhere to, and parks them outside the worlds of the run.
     * Called repeatedly during a reset, so players already parked must be left as they are.
     */
    void park();

    /**
     * Puts everyone online into the worlds of the run, ready to play. Those who have progress waiting for them in the
     * {@link PlayerArchive} get it back.
     */
    void release();

    /**
     * Brings back to the game those online who were out of the run and no longer are, as {@link #release()} does.
     * Nobody else is touched.
     */
    void revive();
}
