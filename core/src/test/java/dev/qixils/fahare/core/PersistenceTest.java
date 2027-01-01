package dev.qixils.fahare.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PersistenceTest {

    @TempDir
    Path directory;

    @Test
    void stateIsReadBackAsItWasSaved() throws IOException {
        RunStateStore store = new RunStateStore(directory.resolve("new/folder"));
        assertEquals(RunState.INITIAL, store.load());
        RunState state = new RunState(7, OptionalLong.of(Long.MIN_VALUE), true, Map.of(UUID.randomUUID(), 2));
        store.save(state);
        store.save(state);
        assertEquals(state, store.load());
    }

    @Test
    void theResetNumberOfOlderVersionsIsKept() throws IOException {
        Files.writeString(directory.resolve("current-reset-id.txt"), "12\n");
        assertEquals(12, new RunStateStore(directory).load().runId());
    }

    @Test
    void damagedStateIsReportedInsteadOfGuessed() throws IOException {
        Files.writeString(directory.resolve("state.properties"), "run-id=abc");
        assertThrows(IOException.class, () -> new RunStateStore(directory).load());
    }

    @Test
    void seedsAreReadLikeTheGameDoes() {
        assertEquals(OptionalLong.empty(), SeedSource.parse("  "));
        assertEquals(OptionalLong.empty(), SeedSource.parse(null));
        assertEquals(OptionalLong.of(-42), SeedSource.parse(" -42 "));
        assertEquals(OptionalLong.of(0), SeedSource.parse("0"));
        assertEquals(OptionalLong.of("hola".hashCode()), SeedSource.parse("hola"));
    }

    @Test
    void onlyTheOldestBackupsArePruned() throws IOException {
        for (String name : new String[]{"2026-12-29-1", "2026-12-30-2", "2026-12-30-10", "mis-cosas", "2026-12-30-1.zip"}) {
            Files.createDirectories(directory.resolve(name).resolve("region"));
            Files.writeString(directory.resolve(name).resolve("region/file"), "x");
        }
        Backups backups = new Backups(directory, Clock.fixed(Instant.parse("2026-12-30T12:00:00Z"), ZoneOffset.UTC));
        assertEquals("2026-12-30-11", backups.create().getFileName().toString());
        backups.prune(2);
        assertFalse(Files.exists(directory.resolve("2026-12-29-1")));
        assertFalse(Files.exists(directory.resolve("2026-12-30-2")));
        assertTrue(Files.exists(directory.resolve("2026-12-30-10")));
        assertTrue(Files.exists(directory.resolve("mis-cosas")));
        assertTrue(Files.exists(directory.resolve("2026-12-30-1.zip")));
        backups.prune(0);
        assertTrue(Files.exists(directory.resolve("2026-12-30-10")));
    }

    @Test
    void deletingAFolderDoesNotFollowLinks() throws IOException {
        Path outside = Files.createDirectories(directory.resolve("outside"));
        Files.writeString(outside.resolve("precious"), "x");
        Path tree = Files.createDirectories(directory.resolve("tree"));
        try {
            Files.createSymbolicLink(tree.resolve("link"), outside);
        } catch (IOException | UnsupportedOperationException exception) {
            assumeTrue(false, "This system cannot create symbolic links: " + exception.getMessage());
        }
        FileTrees.delete(tree);
        assertFalse(Files.exists(tree));
        assertTrue(Files.exists(outside.resolve("precious")));
        FileTrees.delete(tree);
    }

    @Test
    void foldersAreMovedWhole() throws IOException {
        Files.createDirectories(directory.resolve("from/a/b"));
        Files.writeString(directory.resolve("from/a/b/c"), "x");
        FileTrees.move(directory.resolve("from"), directory.resolve("to"));
        assertEquals("x", Files.readString(directory.resolve("to/a/b/c")));
        assertFalse(Files.exists(directory.resolve("from")));
    }
}
