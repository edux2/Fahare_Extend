package dev.qixils.fahare.paper;

import dev.qixils.fahare.core.Dimension;
import dev.qixils.fahare.core.Settings;
import dev.qixils.fahare.core.port.RunWorlds;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.Set;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;

/**
 * The worlds of the run on a Paper server.
 * <p>
 * The server never lets its main overworld be unloaded, so the run is played in an overworld of our own while the real
 * one stays empty. The Nether and the End are the ones of the server.
 */
public final class PaperWorlds implements RunWorlds {

    private static final NamespacedKey REAL_OVERWORLD = NamespacedKey.minecraft("overworld");

    private final Plugin plugin;
    private final Settings settings;
    private final @Nullable Difficulty forcedDifficulty;
    private final NamespacedKey limboKey;
    private final NamespacedKey preparedKey;
    private final Map<Dimension, NamespacedKey> keys = new EnumMap<>(Dimension.class);
    private final Map<Dimension, Path> folders = new EnumMap<>(Dimension.class);
    private final Map<Dimension, Template> templates = new EnumMap<>(Dimension.class);
    private volatile @Nullable Location spawnForLogin;

    public PaperWorlds(Plugin plugin, Settings settings, @Nullable Difficulty forcedDifficulty) {
        this.plugin = plugin;
        this.settings = settings;
        this.forcedDifficulty = forcedDifficulty;
        this.limboKey = new NamespacedKey(plugin, "limbo");
        this.preparedKey = new NamespacedKey(plugin, "prepared");
        keys.put(Dimension.OVERWORLD, new NamespacedKey(plugin, "overworld"));
        keys.put(Dimension.NETHER, NamespacedKey.minecraft("the_nether"));
        keys.put(Dimension.END, NamespacedKey.minecraft("the_end"));
    }

    /**
     * Loads the overworld of the run and the limbo, creating them the first time.
     *
     * @param seed seed of the current run, if known
     * @return the seed the overworld actually has
     */
    public long loadOverworld(OptionalLong seed) {
        World real = realOverworld();

        World limbo = new WorldCreator(limboKey)
                .type(WorldType.FLAT)
                .generateStructures(false)
                .generatorSettings("{\"biome\":\"minecraft:the_end\",\"layers\":[{\"block\":\"minecraft:air\",\"height\":1}]}")
                .createWorld();
        // It is the first world of whoever connects during a reset, which decides if they see hardcore hearts
        if (limbo != null) applyRules(limbo);

        // The first run uses the seed the server gave to its own Nether and End
        templates.put(Dimension.OVERWORLD, Template.of(new WorldCreator(keys.get(Dimension.OVERWORLD)), real));
        create(Dimension.OVERWORLD, seed.orElse(real.getSeed()));

        for (Dimension dimension : Dimension.values()) {
            World world = world(dimension);
            if (world == null) continue;
            applyRules(world);
            Path folder = world.getWorldPath().toAbsolutePath().normalize();
            if (real.getWorldPath().toAbsolutePath().normalize().startsWith(folder)) {
                // Never expected, but deleting this folder would take the whole server with it
                plugin.getComponentLogger().error(translatable("fhr.log.error.shared-folder", text(world.getName())));
            } else {
                folders.put(dimension, folder);
            }
        }
        return overworld().getSeed();
    }

    // Queries

    private static World realOverworld() {
        return Objects.requireNonNull(Bukkit.getWorld(REAL_OVERWORLD), "The server has no overworld");
    }

    public boolean isRealOverworld(World world) {
        return world.getKey().equals(REAL_OVERWORLD);
    }

    public boolean isLimbo(World world) {
        return world.getKey().equals(limboKey);
    }

    public Location limbo() {
        return new Location(Objects.requireNonNull(Bukkit.getWorld(limboKey), "Limbo is not loaded"), 0, 100, 0);
    }

    private @Nullable World world(Dimension dimension) {
        return Bukkit.getWorld(keys.get(dimension));
    }

    /** The overworld of the run. Ask for it every time: it is a different object after each reset. */
    public @Nullable World overworld() {
        return world(Dimension.OVERWORLD);
    }

    /** Where players start the run, or null if there is no overworld at the moment. */
    public @Nullable Location spawn() {
        World overworld = overworld();
        // In the middle of the block: at the corner, players would also touch the ones next to it
        return overworld == null ? null : overworld.getSpawnLocation().add(0.5, 0, 0.5);
    }

    /** The same as {@link #spawn()}, but safe to use while players are still connecting, outside the main thread. */
    public @Nullable Location spawnForLogin() {
        Location spawn = spawnForLogin;
        return spawn == null ? null : spawn.clone();
    }

    public String name(Dimension dimension) {
        return keys.get(dimension).asString();
    }

    // Regeneration

    @Override
    public Set<Dimension> dimensions() {
        return Collections.unmodifiableSet(folders.keySet());
    }

    @Override
    public boolean isTicking() {
        return Bukkit.isTickingWorlds();
    }

    @Override
    public Path folder(Dimension dimension) {
        return folders.get(dimension);
    }

    @Override
    public boolean unload(Dimension dimension, boolean save) {
        World world = world(dimension);
        if (world == null) return true;
        templates.put(dimension, Template.of(creatorFor(world), world));
        if (dimension == Dimension.OVERWORLD) spawnForLogin = null;
        return Bukkit.unloadWorld(world, save);
    }

    @Override
    public void create(Dimension dimension, long seed) {
        if (world(dimension) != null) return;
        Template template = Objects.requireNonNull(templates.get(dimension), "This dimension was never loaded");
        World world = template.creator().seed(seed).hardcore(isHardcore()).createWorld();
        if (world == null) throw new IllegalStateException("The server refused to create the world");
        applyRules(world);
        // A world that was already on disk keeps its own game rules and spawn point
        PersistentDataContainer data = world.getPersistentDataContainer();
        if (!data.has(preparedKey) && world.getSeed() == seed) {
            template.copyGameRulesTo(world);
            if (dimension == Dimension.OVERWORLD) SafeSpawn.apply(world);
        }
        data.set(preparedKey, PersistentDataType.BOOLEAN, true);
        if (dimension == Dimension.OVERWORLD) {
            Bukkit.getServer().setRespawnWorld(world);
            spawnForLogin = spawn();
        }
    }

    /**
     * A creator that gives a world the same key <i>and</i> name it has now. Until 1.21.11 the folder depends on the
     * name, so a Nether created just from its key would end up in a folder the server does not look at when it starts.
     */
    private static WorldCreator creatorFor(World world) {
        WorldCreator byName = new WorldCreator(world.getName());
        return byName.key().equals(world.getKey()) ? byName : new WorldCreator(world.getKey());
    }

    private void applyRules(World world) {
        world.setDifficulty(difficulty());
        world.setHardcore(isHardcore());
    }

    private Difficulty difficulty() {
        return forcedDifficulty != null ? forcedDifficulty : realOverworld().getDifficulty();
    }

    /** Whether to show hardcore hearts: only if the experience is the real one. */
    private boolean isHardcore() {
        return settings.autoReset() && settings.lives() == 1 && difficulty() == Difficulty.HARD;
    }

    /** What is needed to create a world like another one, which may be gone by then. */
    private record Template(WorldCreator creator, Map<GameRule<?>, Object> gameRules) {

        static Template of(WorldCreator creator, World world) {
            Map<GameRule<?>, Object> gameRules = new HashMap<>();
            for (GameRule<?> rule : Registry.GAME_RULE) {
                try {
                    Object value = world.getGameRuleValue(rule);
                    if (value != null) gameRules.put(rule, value);
                } catch (IllegalArgumentException e) {
                    // Belongs to an experimental feature that is not enabled on this server
                }
            }
            return new Template(creator.copy(world), gameRules);
        }

        void copyGameRulesTo(World world) {
            gameRules.forEach((rule, value) -> set(world, rule, value));
        }

        @SuppressWarnings("unchecked") // The value was read from the same rule
        private static <T> void set(World world, GameRule<T> rule, Object value) {
            world.setGameRule(rule, (T) value);
        }
    }
}
