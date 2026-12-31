package dev.qixils.fahare;

import dev.qixils.fahare.core.Backups;
import dev.qixils.fahare.core.PlayerArchive;
import dev.qixils.fahare.core.RunManager;
import dev.qixils.fahare.core.RunState;
import dev.qixils.fahare.core.RunStateStore;
import dev.qixils.fahare.core.SeedSource;
import dev.qixils.fahare.core.Settings;
import dev.qixils.fahare.paper.DeathEffects;
import dev.qixils.fahare.paper.DeathListener;
import dev.qixils.fahare.paper.FahareCommand;
import dev.qixils.fahare.paper.JoinListener;
import dev.qixils.fahare.paper.LoginListener;
import dev.qixils.fahare.paper.PaperObserver;
import dev.qixils.fahare.paper.PaperPlayers;
import dev.qixils.fahare.paper.PaperScheduler;
import dev.qixils.fahare.paper.PaperWorlds;
import dev.qixils.fahare.paper.PendingLogins;
import dev.qixils.fahare.paper.PluginConfig;
import dev.qixils.fahare.paper.RedirectListener;
import dev.qixils.fahare.paper.ServerProperties;
import dev.qixils.fahare.paper.Translations;
import org.bukkit.Bukkit;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Random;
import java.util.UUID;

import static net.kyori.adventure.text.Component.translatable;

/** Connects the rules in {@code dev.qixils.fahare.core} to a Paper server. */
public final class Fahare extends JavaPlugin {

    private RunManager manager;

    @Override
    public void onEnable() {
        Translations.register(this);

        PluginConfig config = PluginConfig.load(this);
        Settings settings = config.settings();
        ServerProperties properties = ServerProperties.load(Path.of("server.properties"), getComponentLogger());
        SeedSource seeds = new SeedSource(properties.seed(), new Random()::nextLong);

        RunStateStore store = new RunStateStore(getDataPath());
        RunState state = loadState(store);

        Backups backups = new Backups(Bukkit.getWorldContainer().toPath().resolve("fahare-backups"), Clock.systemDefaultZone());
        PlayerArchive archive = new PlayerArchive(getDataPath(), backups);

        PaperScheduler scheduler = new PaperScheduler(this);
        PaperWorlds worlds = new PaperWorlds(this, settings,
                config.difficulty() != null ? config.difficulty() : properties.difficulty());
        PendingLogins logins = new PendingLogins();
        PaperPlayers players = new PaperPlayers(this, worlds, archive, logins, () -> manager.state());
        manager = new RunManager(
                settings, state, store, seeds, backups, archive,
                scheduler, worlds, players, new PaperObserver(this, worlds),
                task -> Bukkit.getScheduler().runTaskAsynchronously(this, task)
        );
        manager.adoptSeed(worlds.loadOverworld(state.seed()));

        PluginManager events = Bukkit.getPluginManager();
        events.registerEvents(new DeathListener(manager, scheduler, worlds, players, new DeathEffects(config)), this);
        events.registerEvents(new LoginListener(manager, worlds, logins), this);
        events.registerEvents(new JoinListener(manager, scheduler, worlds, players), this);
        RedirectListener redirects = new RedirectListener(manager, worlds);
        events.registerEvents(redirects, this);
        scheduler.runEveryTick(redirects::leaveRealOverworld);
        FahareCommand.register(this, manager, backups);

        manager.resume();
    }

    private RunState loadState(RunStateStore store) {
        try {
            return store.load();
        } catch (IOException e) {
            getComponentLogger().error(translatable("fhr.log.error.load-state"), e);
            return RunState.INITIAL;
        }
    }

    // API for other plugins

    /** Starts a new run. Does nothing if a reset is already on its way. */
    public void reset() {
        manager.requestReset();
    }

    public int getDeathsFor(UUID player) {
        return manager.state().deathsOf(player);
    }

    public boolean isDead(UUID player) {
        return manager.isEliminated(player);
    }

    public boolean isAlive(UUID player) {
        return !isDead(player);
    }
}
