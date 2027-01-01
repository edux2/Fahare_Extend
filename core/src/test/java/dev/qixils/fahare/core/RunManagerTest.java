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
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunManagerTest {

    private static final UUID ANA = new UUID(0, 1);
    private static final UUID LUIS = new UUID(0, 2);
    private static final int DELAY = 100;
    private static final int GRACE = 1200;

    @TempDir
    Path directory;
    private FakeServer server;
    private long nextSeed = 1000;

    @BeforeEach
    void start() {
        server = new FakeServer(directory);
        server.online.addAll(List.of(ANA, LUIS));
    }

    private static Settings settings(boolean autoReset, boolean anyDeath, int lives) {
        return new Settings(true, 0, autoReset, anyDeath, lives, DELAY, GRACE);
    }

    private RunManager manager(Settings settings) {
        try {
            RunStateStore store = new RunStateStore(directory.resolve("data"));
            Backups backups = new Backups(directory.resolve("backups"), Clock.systemUTC());
            SeedSource seeds = new SeedSource(OptionalLong.empty(), () -> nextSeed++);
            return new RunManager(settings, store.load(), store, seeds, backups,
                    new PlayerArchive(directory.resolve("data"), backups), server, server, server, server, Runnable::run);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private long resets() {
        return server.log.stream().filter("finished"::equals).count();
    }

    @Test
    void anyDeathEndsTheRunForEverybody() {
        RunManager manager = manager(settings(true, true, 1));
        assertEquals(DeathOutcome.ENDED_RUN, manager.recordDeath(ANA));
        assertEquals(Phase.ENDING, manager.phase());
        server.tick(DELAY - 1);
        assertEquals(Phase.ENDING, manager.phase());
        server.tick(20);
        assertEquals(Phase.PLAYING, manager.phase());
        assertEquals(1, resets());
        assertEquals(1, manager.state().runId());
        assertFalse(manager.state().resetPending());
        assertFalse(manager.isEliminated(ANA));
    }

    @Test
    void everyDimensionSharesOneNewSeedPerReset() {
        RunManager manager = manager(settings(true, true, 1));
        manager.recordDeath(ANA);
        server.tick(DELAY + 20);
        assertEquals(List.of(1000L, 1000L, 1000L), List.copyOf(server.loaded.values()));
        assertEquals(OptionalLong.of(1000), manager.state().seed());
        manager.recordDeath(LUIS);
        server.tick(DELAY + 20);
        assertEquals(List.of(1001L, 1001L, 1001L), List.copyOf(server.loaded.values()));
    }

    @Test
    void everythingIsUnloadedBeforeDiscardingAndCreating() {
        manager(settings(true, true, 1)).requestReset();
        server.tick(20);
        assertEquals(List.of(
                "started 1",
                "unload OVERWORLD", "unload NETHER", "unload END",
                "backup OVERWORLD", "backup NETHER", "backup END",
                "create OVERWORLD", "create NETHER", "create END",
                "release", "finished"
        ), server.log);
    }

    @Test
    void withoutAnyDeathTheRunEndsWhenEverybodyIsOut() {
        RunManager manager = manager(settings(true, false, 1));
        assertEquals(DeathOutcome.ELIMINATED, manager.recordDeath(ANA));
        server.tick(DELAY * 2);
        assertEquals(0, resets());
        assertEquals(DeathOutcome.ENDED_RUN, manager.recordDeath(LUIS));
        server.tick(DELAY + 20);
        assertEquals(1, resets());
    }

    @Test
    void simultaneousDeathsResetOnlyOnce() {
        for (boolean anyDeath : new boolean[]{true, false}) {
            RunManager manager = manager(settings(true, anyDeath, 1));
            long before = resets();
            assertTrue(manager.recordDeath(ANA).isEliminated());
            assertTrue(manager.recordDeath(LUIS).isEliminated());
            server.tick(DELAY * 3);
            assertEquals(before + 1, resets());
        }
    }

    @Test
    void livesAreSpentBeforeBeingEliminated() {
        RunManager manager = manager(settings(true, true, 3));
        assertEquals(DeathOutcome.SURVIVED, manager.recordDeath(ANA));
        assertEquals(DeathOutcome.SURVIVED, manager.recordDeath(ANA));
        assertEquals(DeathOutcome.SURVIVED, manager.recordDeath(LUIS));
        assertEquals(DeathOutcome.ENDED_RUN, manager.recordDeath(ANA));
    }

    @Test
    void livesSurviveARestart() {
        manager(settings(true, true, 2)).recordDeath(ANA);
        assertEquals(DeathOutcome.ENDED_RUN, manager(settings(true, true, 2)).recordDeath(ANA));
    }

    @Test
    void deathsDuringTheResetDoNotCount() {
        RunManager manager = manager(settings(true, true, 1));
        manager.requestReset();
        server.ticking = true;
        server.tick(2);
        assertEquals(Phase.REGENERATING, manager.phase());
        assertEquals(DeathOutcome.IGNORED, manager.recordDeath(ANA));
        server.ticking = false;
        server.tick(20);
        assertFalse(manager.isEliminated(ANA));
        assertEquals(1, resets());
    }

    @Test
    void withoutAutoResetOnlyTheCommandResets() {
        RunManager manager = manager(settings(false, true, 1));
        assertEquals(DeathOutcome.ELIMINATED, manager.recordDeath(ANA));
        assertEquals(DeathOutcome.ELIMINATED, manager.recordDeath(LUIS));
        manager.onlinePlayersChanged();
        server.tick(GRACE * 2);
        assertEquals(0, resets());
        assertTrue(manager.requestReset());
        assertFalse(manager.requestReset());
        server.tick(20);
        assertEquals(1, resets());
    }

    @Test
    void aRunAbandonedByTheLastSurvivorIsResetAfterAWhile() {
        RunManager manager = manager(settings(true, false, 1));
        manager.recordDeath(ANA);
        server.online.remove(LUIS);
        manager.onlinePlayersChanged();
        server.tick(GRACE - 1);
        assertEquals(0, resets());
        server.tick(20);
        assertEquals(1, resets());
    }

    @Test
    void theSurvivorCanReconnectInTime() {
        RunManager manager = manager(settings(true, false, 1));
        manager.recordDeath(ANA);
        server.online.remove(LUIS);
        manager.onlinePlayersChanged();
        server.tick(GRACE / 2);
        server.online.add(LUIS);
        manager.onlinePlayersChanged();
        server.tick(GRACE * 2);
        assertEquals(0, resets());
    }

    @Test
    void anEmptyServerIsNotReset() {
        RunManager manager = manager(settings(true, false, 1));
        manager.recordDeath(ANA);
        server.online.clear();
        manager.onlinePlayersChanged();
        server.tick(GRACE * 2);
        assertEquals(0, resets());
    }

    @Test
    void aResetInterruptedByAShutdownIsFinishedOnTheNextStart() {
        manager(settings(true, true, 1)).recordDeath(ANA);
        server = new FakeServer(directory);
        RunManager manager = manager(settings(true, true, 1));
        assertTrue(manager.state().resetPending());
        manager.resume();
        server.tick(20);
        assertEquals(1, resets());
        assertFalse(manager.state().resetPending());
    }

    @Test
    void nothingIsDeletedIfAWorldCannotBeUnloaded() {
        server.stuck.add(Dimension.NETHER);
        RunManager manager = manager(settings(true, true, 1));
        manager.requestReset();
        server.tick(WorldRegenerator.MAX_UNLOAD_ATTEMPTS + 20);
        assertEquals(Phase.PLAYING, manager.phase());
        assertTrue(server.log.stream().noneMatch(line -> line.startsWith("backup") || line.startsWith("delete")));
        assertTrue(server.log.contains("failed NETHER"));
        assertEquals(List.of(1L, 1L, 1L), List.copyOf(server.loaded.values()));
        assertFalse(server.parked);
    }

    @Test
    void aResetIsCancelledIfItsBackupCannotBeCreated() throws IOException {
        Files.writeString(directory.resolve("backups"), "not a directory");
        RunManager manager = manager(settings(true, true, 1));

        assertTrue(manager.requestReset());
        server.tick(20);

        assertEquals(Phase.PLAYING, manager.phase());
        assertEquals(0, manager.state().runId());
        assertFalse(manager.state().resetPending());
        assertTrue(server.log.contains("backup failed"));
        assertTrue(server.log.stream().noneMatch(line -> line.startsWith("unload") || line.startsWith("delete")));
        assertEquals(List.of(1L, 1L, 1L), List.copyOf(server.loaded.values()));
    }

    @Test
    void whoEndedTheRunPlaysAgainIfItGoesOn() throws IOException {
        Files.writeString(directory.resolve("backups"), "not a directory");
        RunManager manager = manager(settings(true, true, 2));
        manager.recordDeath(ANA);
        assertEquals(DeathOutcome.ENDED_RUN, manager.recordDeath(ANA));
        server.tick(DELAY + 20);
        assertEquals(List.of("backup failed", "revive", "cancelled"), server.log);
        assertEquals(1, manager.state().deathsOf(ANA));
        // And the next death counts as usual
        Files.delete(directory.resolve("backups"));
        assertEquals(DeathOutcome.ENDED_RUN, manager.recordDeath(ANA));
        server.tick(DELAY + 20);
        assertEquals(1, resets());
    }

    @Test
    void aResetPendingFromTheLastShutdownCanBeCancelledToo() throws IOException {
        manager(settings(true, true, 1)).recordDeath(ANA);
        Files.writeString(directory.resolve("backups"), "not a directory");
        server = new FakeServer(directory);
        RunManager restarted = manager(settings(true, true, 1));
        restarted.resume();
        server.tick(20);
        assertEquals(Phase.PLAYING, restarted.phase());
        assertFalse(restarted.isEliminated(ANA));
        assertFalse(manager(settings(true, true, 1)).state().resetPending());
    }

    @Test
    void aWorldThatFailsIsReportedAndRetriedOnTheNextReset() {
        server.broken.add(Dimension.OVERWORLD);
        RunManager manager = manager(settings(true, true, 1));
        manager.requestReset();
        server.tick(20);
        assertTrue(server.log.contains("failed OVERWORLD"));
        assertEquals(Phase.PLAYING, manager.phase());
        server.broken.clear();
        manager.requestReset();
        server.tick(20);
        assertEquals(List.of(1001L, 1001L, 1001L), List.copyOf(server.loaded.values()));
    }

    @Test
    void disabledDimensionsAreNotCreated() {
        server.dimensions.remove(Dimension.END);
        manager(settings(true, true, 1)).requestReset();
        server.tick(20);
        assertFalse(server.log.contains("create END"));
        assertFalse(server.log.contains("backup END"));
    }

    @Test
    void backupsAreKeptUpToTheLimit() throws IOException {
        RunManager manager = manager(new Settings(true, 2, true, true, 1, DELAY, GRACE));
        for (int i = 0; i < 4; i++) {
            manager.requestReset();
            server.tick(20);
        }
        try (Stream<Path> backups = Files.list(directory.resolve("backups"))) {
            assertEquals(Set.of("3", "4"), Set.copyOf(backups
                    .map(path -> path.getFileName().toString())
                    .map(name -> name.substring(name.lastIndexOf('-') + 1))
                    .toList()));
        }
    }

    @Test
    void withoutBackupsTheOldWorldIsDeleted() {
        manager(new Settings(false, 0, true, true, 1, DELAY, GRACE)).requestReset();
        server.tick(20);
        assertTrue(server.log.contains("delete NETHER"));
        assertFalse(Files.exists(directory.resolve("backups")));
    }
}
