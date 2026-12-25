package com.customrpg.talents.series.necromancer;

import com.customrpg.talents.runtime.Summons;
import com.customrpg.vfx.VfxMath.V;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * How the giant skeleton moves, stuck in the ground up to its waist: one script for the real one in a fight and for the one of the
 * demonstration. Whoever owns it asks once a tick and puts the body where this says.
 */
final class Titan {
    static final int RISE = 24, GAP = 36, BLOW = 12, BLOWS = 4, FALL = 18;
    static final double SIZE = 3.3;
    /** What one servant adds, how much of a body of size 1 is under the ground, and how much of it there is at all. */
    private static final double EACH = .3, WAIST = .72, TALL = 2.05;
    /** The arm needs this long from the order to swing until it comes down. */
    private static final int SWING = 4;
    private final double most;
    private int blow = -1000, fall = -1000, fed;
    double size, sunk, pitch = 8; V way; boolean aims, swings;

    /** @param room how high the space above its place is */
    Titan(V way, double room) { this.way = way; most = Math.max(1, (room - .1) / (TALL - WAIST)); size = Math.min(SIZE, most); sunk = TALL * size; }
    void strike(int age) { blow = age; }
    void sink(int age) { fall = age; }
    void eat() { fed++; }
    /** One sees how much it has eaten. */
    String costume() { return "skeleton:mace" + (fed == 0 ? "" : Math.min(4, fed)); }
    /** @param victim where its enemy is, seen from its feet, or null */
    void tick(int age, V victim) {
        size += (Math.min(most, SIZE + EACH * fed) - size) * .2;
        V to = victim == null ? V.ZERO : new V(victim.x(), 0, victim.z());
        if (to.length() > .4) { V next = way.lerp(to.unit(), .3); way = next.length() < .1 ? new V(way.z(), 0, -way.x()) : next.unit(); }
        int t = age - blow;
        boolean busy = t >= 0 && t < BLOW + 12;
        // It heaves itself up for the blow and falls back into its hole with it.
        double lift = busy ? .13 * out(span(t, 0, 8)) * (1 - in(span(t, 8, BLOW))) : 0;
        double hidden = fall > -1000 ? in(span(age, fall, fall + FALL - 2)) : 1 - Summons.heave((age - 1) / (RISE - 3.0));
        sunk = size * (WAIST - lift + (TALL - WAIST) * hidden);
        pitch = !busy ? 8 : t < 8 ? 8 - 38 * out(span(t, 0, 7)) : -30 + 62 * in(span(t, 8, BLOW)) - 24 * smooth(span(t, BLOW + 3, BLOW + 12));
        aims = t >= 0 && t < BLOW + 2;
        swings = t == BLOW - SWING;
    }
}
