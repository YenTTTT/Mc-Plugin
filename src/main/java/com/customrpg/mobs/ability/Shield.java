package com.customrpg.mobs.ability;

import com.customrpg.vfx.VfxMath.V;

import java.util.function.Supplier;

/**
 * Something held in front of a monster.
 *
 * @param facing  where it points, along the ground
 * @param degrees how wide it covers
 * @param blocks  the share of damage it takes away
 */
record Shield(Supplier<V> facing, double degrees, double blocks) {
    /** The share of damage that gets through from a point, given relative to the monster. */
    double lets(V from) {
        double far = Math.hypot(from.x(), from.z());
        V front = facing.get();
        boolean covered = far > 1e-6 && (from.x() * front.x() + from.z() * front.z()) / far >= Math.cos(Math.toRadians(degrees / 2));
        return covered ? 1 - blocks : 1;
    }
}
