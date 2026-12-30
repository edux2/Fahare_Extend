package dev.qixils.fahare.core.port;

import dev.qixils.fahare.core.Dimension;

import java.nio.file.Path;
import java.util.Set;

/** The worlds of a run. */
public interface RunWorlds {

    /** The dimensions this server uses, loaded or not. It may have the Nether or the End disabled. */
    Set<Dimension> dimensions();

    /** Whether the server is iterating over its worlds, which makes adding or removing one unsafe. */
    boolean isTicking();

    /** Where a dimension is stored, even while it is not loaded. The folder must not contain anything else. */
    Path folder(Dimension dimension);

    /**
     * Unloads a dimension, remembering whatever is needed to create it again.
     *
     * @param save whether to write pending changes to disk first
     * @return whether it is unloaded now, which includes not having been loaded before
     */
    boolean unload(Dimension dimension, boolean save);

    /** Creates a dimension that is not loaded, with the same settings it had when it was unloaded. */
    void create(Dimension dimension, long seed);
}
