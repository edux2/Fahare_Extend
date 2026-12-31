package dev.qixils.fahare.core;

/** What happened when asking to restore a backup. */
public enum RestoreOutcome {
    STARTED,
    /** The worlds are already being replaced. */
    BUSY,
    NOT_FOUND,
    /** Some world is missing, maybe because the backup comes from a version that stores them differently. */
    INCOMPLETE
}
