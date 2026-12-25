package com.customrpg.crown.boss;

import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxShapes;

import java.util.function.LongSupplier;

/**
 * Moves something a boss holds from pose to pose: an axe, a flail, an arm. Give it a resting pose and play keys on it;
 * it always starts where the thing is right now and swings back to rest by itself, so attacks never jump.
 * <pre>
 * axe.play(to(windup - 4, RAISED), snap(windup, DOWN), to(windup + 10, DOWN));
 * </pre>
 * In the effect: {@code var pose = axe.pose();} and draw the thing there.
 */
public final class Motion {
    /** Local to the feet of the boss. The way is where the thing points, the face is its edge or its front. */
    public record Pose(V at, V way, V face) {
        public Pose blend(Pose to, double t) { return new Pose(at.lerp(to.at, t), way.lerp(to.way, t).unit(), face.lerp(to.face, t).unit()); }
    }
    /** A pose and the tick since the beginning of the movement at which it is reached. */
    public record Key(int tick, Pose pose, boolean hard) {}
    public static Pose pose(V at, V way, V face) { return new Pose(at, way.unit(), face.unit()); }
    /** Gets there softly. */
    public static Key to(int tick, Pose pose) { return new Key(tick, pose, false); }
    /** Gets there faster and faster, like a blow. */
    public static Key snap(int tick, Pose pose) { return new Key(tick, pose, true); }

    private static final int BACK = 14;
    private final LongSupplier clock;
    private Pose rest, from;
    private Key[] keys = {};
    private long start;

    public Motion(LongSupplier clock, Pose rest) { this.clock = clock; this.rest = rest; from = rest; start = clock.getAsLong() - BACK; }
    /** The tick it lives in. */
    public long clock() { return clock.getAsLong(); }
    /** The pose it returns to from now on. */
    public void rest(Pose pose) { play(); rest = pose; }
    public void play(Key... keys) { from = pose(); start = clock.getAsLong(); this.keys = keys; }
    public Pose pose() {
        double t = clock.getAsLong() - start;
        Pose before = from;
        int since = 0;
        for (Key key : keys) {
            if (t < key.tick) { double q = VfxShapes.span(t, since, key.tick); return before.blend(key.pose, key.hard ? VfxShapes.in(q) : VfxShapes.smooth(q)); }
            before = key.pose;
            since = key.tick;
        }
        return before.blend(rest, VfxShapes.smooth(VfxShapes.span(t, since, since + BACK)));
    }
}
