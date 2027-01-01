package dev.qixils.fahare.core.port;

import dev.qixils.fahare.core.Dimension;

import java.nio.file.Path;

/** Gets told what happens during a reset, to show it to players and administrators. */
public interface RunObserver {

    void resetStarted(int runId, long seed);

    void restoreStarted(int runId, String backup);

    /** @param backup where the folder is going, or null if it is being deleted */
    void folderDiscarded(Path folder, Path backup);

    void dimensionCreated(Dimension dimension);

    void dimensionFailed(Dimension dimension, Exception cause);

    void backupFailed(Exception cause);

    void stateNotSaved(Exception cause);

    /** The run goes on because it could not be backed up. Those who had died are already playing again. */
    void resetCancelled();

    /** Players are already in the new world when this is called. */
    void resetFinished();
}
