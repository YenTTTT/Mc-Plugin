package com.customrpg.crown.field;

import com.customrpg.crown.CrownData.MobArea;
import com.customrpg.managers.MobManager;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

/**
 * Finds places for the monsters of an area. The map names only a few, often close together, so a place is found by
 * walking from one of them. That keeps monsters out of walls, off roofs and out of caves nobody can reach.
 */
final class Spots {
    private static final int TRIES = 8, STEPS = 16;
    private static final int[] RISES = {0, 1, -1};
    /** Blocks to the nearest player: never closer than that, never farther, and best in between. */
    private static final double NEAR = 6, FAR = 40, BEST_FROM = 10, BEST_TO = 24;
    /** Being seen is as bad as being this many blocks too close. */
    private static final double SEEN = 3;
    private final MobManager mobs;
    private final RandomGenerator dice;
    Spots(MobManager mobs, RandomGenerator dice) { this.mobs = mobs; this.dice = dice; }

    /** @return null when nothing suits; it is worth another try a moment later */
    Location find(World world, MobArea area, boolean swims, List<Player> people, Predicate<Location> allowed) {
        Location best = null;
        double least = Double.MAX_VALUE;
        for (int i = 0; i < TRIES && least > 0; i++) {
            Location spot = stroll(world, area, swims);
            if (spot == null || !allowed.test(spot)) continue;
            double distance = people.stream().mapToDouble(player -> player.getLocation().distance(spot)).min().orElse(FAR);
            if (distance < NEAR || distance > FAR) continue;
            double flaw = Math.max(0, BEST_FROM - distance) + Math.max(0, distance - BEST_TO) + (seen(spot, people) ? SEEN : 0);
            if (flaw < least) { least = flaw; best = spot; }
        }
        return best;
    }
    private static boolean seen(Location spot, List<Player> people) {
        Location eyes = spot.clone().add(0, 1.5, 0);
        return people.stream().anyMatch(player -> player.getLocation().distanceSquared(spot) <= FAR * FAR && player.hasLineOfSight(eyes));
    }
    /** From a place of the map straight into some direction, as far as the ground and the area allow. */
    private Location stroll(World world, MobArea area, boolean swims) {
        Location at = stand(area.points().get(dice.nextInt(area.points().size())).in(world), swims);
        if (at == null) return null;
        double x = at.getX(), z = at.getZ(), angle = dice.nextDouble(2 * Math.PI);
        for (int left = dice.nextInt(STEPS + 1); left > 0; left--) {
            x += Math.cos(angle);
            z += Math.sin(angle);
            Location next = area.area().contains(x, at.getY(), z) ? stand(new Location(world, x, at.getY(), z), swims) : null;
            if (next == null) break;
            at = next;
        }
        at.setYaw((float) dice.nextDouble(-180, 180));
        return at;
    }
    /** One step up or down is still a step. */
    private Location stand(Location at, boolean swims) {
        for (int rise : RISES) {
            Location spot = mobs.findSafeSpawnLocationExact(at.clone().add(0, rise, 0), swims);
            if (spot != null) return spot;
        }
        return null;
    }
}
