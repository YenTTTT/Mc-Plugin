package com.customrpg.worldevent;

import org.bukkit.*;
import org.bukkit.block.Block;

/** Where somebody can stand. Looks at blocks, never changes them. */
public final class Ground {
    private Ground() {}
    /** The dry floor nearest to a height, or null when there is none within reach or the chunk is not loaded. */
    public static Location near(World world, double x, double y, double z, int reach) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z), start = (int) Math.floor(y + .01);
        if (!world.isChunkLoaded(bx >> 4, bz >> 4)) return null;
        for (int i = 0; i <= reach * 2; i++) {
            double top = top(world, bx, start + (i % 2 == 0 ? -i / 2 : (i + 1) / 2), bz);
            if (!Double.isNaN(top)) return new Location(world, x, top, z);
        }
        return null;
    }
    public static Location near(Location at, int reach) { return near(at.getWorld(), at.getX(), at.getY(), at.getZ(), reach); }
    /** Under the open sky, trees do not count. */
    public static Location surface(World world, double x, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        if (!world.isChunkLoaded(bx >> 4, bz >> 4)) return null;
        return near(world, x, world.getHighestBlockYAt(new Location(world, bx, 0, bz), HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1, z, 2);
    }
    /** Height of the floor when one can stand with the feet in this block. */
    private static double top(World world, int x, int y, int z) {
        Block feet = world.getBlockAt(x, y, z), floor = world.getBlockAt(x, y - 1, z);
        if (!feet.isPassable() || feet.isLiquid() || floor.isPassable() || !world.getBlockAt(x, y + 1, z).isPassable()) return Double.NaN;
        double top = floor.getBoundingBox().getMaxY();
        return top > y + .01 || top < y - 1 ? Double.NaN : top;
    }
}
