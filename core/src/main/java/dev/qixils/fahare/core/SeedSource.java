package dev.qixils.fahare.core;

import java.util.OptionalLong;
import java.util.function.LongSupplier;

/** Decides the seed of each run: the one fixed by the server owner, or a random one. */
public final class SeedSource {

    private final OptionalLong fixed;
    private final LongSupplier random;

    public SeedSource(OptionalLong fixed, LongSupplier random) {
        this.fixed = fixed;
        this.random = random;
    }

    public OptionalLong fixed() {
        return fixed;
    }

    public long next() {
        return fixed.isPresent() ? fixed.getAsLong() : random.getAsLong();
    }

    /** Reads a seed the way the game does: numbers are used as they are and any other text is hashed. */
    public static OptionalLong parse(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) return OptionalLong.empty();
        try {
            return OptionalLong.of(Long.parseLong(trimmed));
        } catch (NumberFormatException e) {
            return OptionalLong.of(trimmed.hashCode());
        }
    }
}
