package dev.qixils.fahare.core;

/**
 * Rules of a run. Free of any server type, so every platform shares the same behaviour.
 *
 * @param backup               whether old worlds are kept in a backup folder instead of being deleted
 * @param maxBackups           how many backups to keep; zero or less keeps them all
 * @param autoReset            whether deaths can end the run at all
 * @param anyDeath             whether a single eliminated player ends the run for everybody
 * @param lives                deaths a player can take before being eliminated, at least one
 * @param resetDelayTicks      ticks between the death that ends the run and the reset
 * @param abandonedGraceTicks  ticks to wait before resetting when only eliminated players remain online
 *                             because someone left; negative disables this check
 */
public record Settings(
        boolean backup,
        int maxBackups,
        boolean autoReset,
        boolean anyDeath,
        int lives,
        int resetDelayTicks,
        int abandonedGraceTicks
) {
    /** The eliminated player respawns one tick after dying, so a reset can never start earlier than the next one. */
    public static final int MIN_RESET_DELAY_TICKS = 2;

    public Settings {
        lives = Math.max(1, lives);
        resetDelayTicks = Math.max(MIN_RESET_DELAY_TICKS, resetDelayTicks);
    }
}
