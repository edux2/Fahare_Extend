package dev.qixils.fahare.paper;

import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

import java.util.EnumSet;
import java.util.Set;

/**
 * Finds a place where players can stand without getting hurt.
 * <p>
 * The spawn point of a world is only approximate and may well be inside a tree or a mountain. The game corrects it when
 * it is the one placing the player, but not when a plugin teleports them there.
 */
final class SafeSpawn {

    /** Distance between the columns that are checked, and how far from the original point to go. */
    private static final int STEP = 4;
    private static final int MAX_DISTANCE = 64;

    private static final Set<Material> HARMFUL = EnumSet.of(
            Material.CACTUS, Material.MAGMA_BLOCK, Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.POWDER_SNOW,
            Material.FIRE, Material.SOUL_FIRE, Material.SWEET_BERRY_BUSH, Material.WITHER_ROSE
    );

    private SafeSpawn() {
    }

    /** Moves the spawn point of a world to the closest safe place, or at least to the surface if there is none. */
    static void apply(World world) {
        Location original = world.getSpawnLocation();
        int x = original.getBlockX();
        int z = original.getBlockZ();
        for (int distance = 0; distance <= MAX_DISTANCE; distance += STEP) {
            for (int dx = -distance; dx <= distance; dx += STEP) {
                for (int dz = -distance; dz <= distance; dz += STEP) {
                    // Only the edge of the square, the inside was checked before
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != distance) continue;
                    Block ground = surface(world, x + dx, z + dz);
                    if (isSafe(ground)) {
                        world.setSpawnLocation(ground.getRelative(BlockFace.UP).getLocation());
                        return;
                    }
                }
            }
        }
        world.setSpawnLocation(world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING).getRelative(BlockFace.UP).getLocation());
    }

    private static Block surface(World world, int x, int z) {
        return world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
    }

    private static boolean isSafe(Block ground) {
        Block feet = ground.getRelative(BlockFace.UP);
        return ground.isSolid() && !HARMFUL.contains(ground.getType()) && !Tag.LEAVES.isTagged(ground.getType())
                && isFree(feet) && isFree(feet.getRelative(BlockFace.UP));
    }

    private static boolean isFree(Block block) {
        return block.isPassable() && !block.isLiquid() && !HARMFUL.contains(block.getType());
    }
}
