package dev.qixils.fahare.core;

import dev.qixils.fahare.core.RunManager.Phase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RestoreTest {

    private static final UUID ANA = new UUID(0, 1);
    private static final UUID LUIS = new UUID(0, 2);

    @TempDir
    Path directory;
    private FakeServer server;
    private Backups backups;
    private PlayerArchive archive;
    private RunManager manager;
    private long nextSeed = 1000;

    @BeforeEach
    void start() throws IOException {
        server = new FakeServer(directory);
        backups = new Backups(directory.resolve("backups"), Clock.systemUTC());
        archive = new PlayerArchive(directory.resolve("data"), backups);
        restart(true, 1);
    }

    private void restart(boolean backup, int lives) throws IOException {
        RunStateStore store = new RunStateStore(directory.resolve("data"));
        manager = new RunManager(new Settings(backup, 0, true, true, lives, 2, 60), store.load(), store,
                new SeedSource(OptionalLong.empty(), () -> nextSeed++), backups, archive,
                server, server, server, server, Runnable::run);
    }

    private String newestBackup() throws IOException {
        return backups.names().getFirst();
    }

    private void reset() {
        assertTrue(manager.requestReset());
        server.tick(20);
        assertEquals(Phase.PLAYING, manager.phase());
    }

    private void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    @Test
    void theWorldsAndTheStateComeBack() throws IOException {
        reset();
        assertEquals(DeathOutcome.ENDED_RUN, manager.recordDeath(ANA));
        server.tick(20);
        assertEquals(List.of(1001L, 1001L, 1001L), List.copyOf(server.loaded.values()));

        String backup = newestBackup();
        assertEquals(RestoreOutcome.STARTED, manager.requestRestore(backup));
        assertEquals(RestoreOutcome.BUSY, manager.requestRestore(backup));
        assertFalse(manager.requestReset());
        server.tick(20);

        assertEquals(List.of(1000L, 1000L, 1000L), List.copyOf(server.loaded.values()));
        assertEquals(OptionalLong.of(1000), manager.state().seed());
        assertEquals(3, manager.state().runId());
        assertTrue(manager.state().includes(1));
        assertFalse(manager.state().includes(2));
        assertFalse(manager.isEliminated(ANA));
        // The restored backup is gone and the run that was being played has its own
        assertFalse(backups.find(backup).isPresent());
        assertEquals(2, new RunStateStore(backups.find(newestBackup()).orElseThrow()).load().runId());
        assertEquals(List.of(), server.log.stream().filter(line -> line.contains("failed")).toList());
    }

    @Test
    void anEliminatedPlayerGetsOneLifeBack() throws IOException {
        restart(true, 3);
        manager.recordDeath(LUIS);
        for (int i = 0; i < 3; i++) manager.recordDeath(ANA);
        server.tick(20);
        manager.requestRestore(newestBackup());
        server.tick(20);
        assertEquals(Map.of(ANA, 2, LUIS, 1), manager.state().deaths());
        assertEquals(DeathOutcome.ENDED_RUN, manager.recordDeath(ANA));
    }

    @Test
    void playersTravelWithTheirRun() throws IOException {
        write(archive.fallen(ANA), "ana");
        reset();
        // Ana was saved when she died, and Luis is saved when his progress is taken
        assertEquals(Optional.empty(), archive.slot(0, ANA));
        write(archive.slot(0, LUIS).orElseThrow(), "luis");
        assertEquals(Optional.empty(), archive.slot(0, LUIS));
        // The current run has no backup yet
        assertEquals(Optional.empty(), archive.slot(1, LUIS));

        manager.requestRestore(newestBackup());
        server.tick(20);
        assertEquals("ana", Files.readString(archive.restored(ANA).orElseThrow()));
        assertEquals("luis", Files.readString(archive.restored(LUIS).orElseThrow()));

        // Luis never came back to get his things, so they follow the run to its next backup
        Files.delete(archive.restored(ANA).orElseThrow());
        reset();
        assertEquals(Optional.empty(), archive.restored(LUIS));
        assertEquals(Optional.empty(), archive.slot(manager.state().runId() - 1, LUIS));
        assertTrue(archive.slot(manager.state().runId() - 1, ANA).isPresent());
        // It is still the same run for someone who has been offline since the beginning
        assertTrue(archive.slot(0, ANA).isPresent());
    }

    @Test
    void unknownAndIncompleteBackupsAreRejected() throws IOException {
        reset();
        for (String name : List.of("2020-01-01-1", "../world", "", ".")) {
            assertEquals(RestoreOutcome.NOT_FOUND, manager.requestRestore(name));
        }
        FileTrees.delete(backups.find(newestBackup()).orElseThrow().resolve("NETHER"));
        assertEquals(RestoreOutcome.INCOMPLETE, manager.requestRestore(newestBackup()));
        assertEquals(Phase.PLAYING, manager.phase());
    }

    @Test
    void backupsOfOlderVersionsOnlyBringTheWorlds() throws IOException {
        reset();
        Files.delete(backups.find(newestBackup()).orElseThrow().resolve("state.properties"));
        manager.requestRestore(newestBackup());
        server.tick(20);
        assertEquals(List.of(1L, 1L, 1L), List.copyOf(server.loaded.values()));
        assertFalse(manager.state().includes(0));
    }

    @Test
    void itWorksWithoutBackupsOfTheCurrentRun() throws IOException {
        write(archive.fallen(ANA), "ana");
        reset();
        restart(false, 1);
        manager.requestRestore(newestBackup());
        server.tick(20);
        assertEquals(List.of(1L, 1L, 1L), List.copyOf(server.loaded.values()));
        assertTrue(archive.restored(ANA).isPresent());
        assertEquals(List.of(), backups.names());
    }

    @Test
    void ifTheWorldsCannotBeReplacedThePlayersKeepTheirProgress() throws IOException {
        reset();
        write(archive.fallen(ANA), "ana");
        server.stuck.add(Dimension.END);
        manager.recordDeath(ANA);
        server.tick(WorldRegenerator.MAX_UNLOAD_ATTEMPTS + 20);
        assertEquals(Phase.PLAYING, manager.phase());
        assertEquals(List.of(1000L, 1000L, 1000L), List.copyOf(server.loaded.values()));
        assertEquals(OptionalLong.of(1000), manager.state().seed());
        assertTrue(manager.state().includes(1));
        assertFalse(manager.isEliminated(ANA));
        assertTrue(archive.restored(ANA).isPresent());
        assertEquals(1, backups.names().size());
    }

    /** Stops the server after every possible number of ticks, and expects the same result as without stopping it. */
    @Test
    void aRestoreCanBeInterruptedAtAnyMoment() throws IOException {
        for (int ticks = 1; ticks <= 8; ticks++) {
            FileTrees.delete(directory.resolve("world"));
            FileTrees.delete(directory.resolve("data"));
            FileTrees.delete(directory.resolve("backups"));
            nextSeed = 1000;
            start();
            write(archive.fallen(ANA), "ana");
            reset();
            manager.requestRestore(newestBackup());
            server.tick(ticks);
            // The server generates on its own whatever is missing when it starts
            server = new FakeServer(directory);
            restart(true, 1);
            manager.resume();
            server.tick(20);
            String when = "after " + ticks + " ticks";
            assertEquals(Phase.PLAYING, manager.phase(), when);
            assertEquals(List.of(1L, 1L, 1L), List.copyOf(server.loaded.values()), when);
            assertTrue(archive.restored(ANA).isPresent(), when);
            assertFalse(manager.state().resetPending(), when);
            assertEquals(1, backups.names().size(), when);
            Path backup = backups.find(newestBackup()).orElseThrow();
            for (Dimension dimension : Dimension.values()) {
                assertEquals("1000", Files.readString(backup.resolve(dimension.name()).resolve("level")), when);
            }
        }
    }

    @Test
    void anInterruptedResetKeepsTheBackupOfTheRunThatEnded() throws IOException {
        for (int ticks = 1; ticks <= 8; ticks++) {
            reset();
            long seed = manager.state().seed().orElseThrow();
            manager.requestReset();
            server.tick(ticks);
            server = new FakeServer(directory);
            restart(true, 1);
            manager.resume();
            server.tick(20);
            String when = "after " + ticks + " ticks";
            assertEquals(1, server.loaded.values().stream().distinct().count(), when);
            assertEquals(manager.state().seed(), OptionalLong.of(server.loaded.get(Dimension.END)), when);
            Path backup = backups.find(newestBackup()).orElseThrow();
            for (Dimension dimension : Dimension.values()) {
                assertEquals(Long.toString(seed), Files.readString(backup.resolve(dimension.name()).resolve("level")), when);
            }
        }
    }

    @Test
    void theDeadGetTheirThingsBackIfTheirRunGoesOn() throws IOException {
        write(directory.resolve("backups"), "not a directory");
        manager.recordDeath(ANA);
        write(archive.fallen(ANA), "ana");
        server.tick(20);
        assertEquals("ana", Files.readString(archive.restored(ANA).orElseThrow()));
        assertFalse(Files.exists(archive.fallen(ANA)));
    }

    @Test
    void halfABackupIsUndone() throws IOException {
        // Luis still has to collect his things from the last restore
        reset();
        write(archive.slot(0, LUIS).orElseThrow(), "luis");
        manager.requestRestore(newestBackup());
        server.tick(20);
        int before = backups.names().size();
        assertTrue(archive.restored(LUIS).isPresent());

        // His are moved to the new backup first, and then this fails
        write(archive.fallen(ANA).getParent(), "not a directory");
        assertTrue(manager.requestReset());
        server.tick(20);

        assertTrue(server.log.contains("cancelled"));
        assertEquals(before, backups.names().size());
        assertEquals("luis", Files.readString(archive.restored(LUIS).orElseThrow()));
    }
}
