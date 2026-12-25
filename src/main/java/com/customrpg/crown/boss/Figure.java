package com.customrpg.crown.boss;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

/**
 * A jointed body of blocks for a boss of scale 2, without its head: neck at 2.85. The hands go where they are told and
 * the rest follows: the chest turns and leans with the blow, the legs walk as far as the body really moves.
 */
public final class Figure {
    public record Suit(Look chest, Look plate, Look belt, Look shoulder, Look arm, Look hand, Look thigh, Look shin, Look boot) {}
    public static final int SLOTS = 17;
    private static final V X = new V(1, 0, 0);
    private static final double HIP = 1.36, THIGH = .72, SHIN = .7, ARM = .74, STRIDE = 1.5;

    private final Suit suit;
    /** 0 stands, 1 is on one knee, 2 on both. It gets there softly. */
    public double kneel;
    /** Leans this much further forward than the blow asks for, in radians. */
    public double bow;
    private double knees, bent, lean, twist, way, pace, jolt;
    private V hip = new V(0, HIP, 0);
    private Quat torso = Quat.IDENTITY;

    public Figure(Suit suit) { this.suit = suit; }
    /** It starts in this posture instead of getting there. */
    public Figure start(double kneel, double bow) { this.kneel = knees = kneel; this.bow = bent = bow; return this; }
    /** Somebody has struck it. */
    public void jolt() { jolt = 1; }
    public V neck() { return hip.add(torso.rotate(new V(0, 1.49, .04))); }
    public Quat torso() { return torso; }
    /** A place on its chest, seen from the hips. */
    public V chest(V local) { return hip.add(torso.rotate(local)); }

    /**
     * Once every tick.
     * @param moved blocks it has gone since the last tick
     * @param air   height over the floor
     * @param right where the right hand is, local to the feet; right is -x
     */
    public void draw(Canvas c, int slot, int age, double moved, double air, V right, V left) {
        knees += Math.clamp(kneel - knees, -.14, .14);
        bent += (bow - bent) * .16;
        pace += (Math.min(1, moved / .07) - pace) * .3;
        way += moved / STRIDE * Math.PI;
        jolt *= .7;
        double low = Math.min(knees, 1), both = Math.max(0, knees - 1), breath = Math.sin(age * .11) * .02;
        double wishLean = Math.clamp((1.75 - right.y()) * .14 + (right.z() - .45) * .24, -.28, .6), wishTwist = Math.clamp((right.x() + .95) * .4 + (right.z() - .45) * .35, -.75, .75);
        lean += (wishLean - lean) * .4;
        twist += (wishTwist - twist) * .4;
        hip = new V(0, HIP - .66 * low - .04 * both + breath + Math.abs(Math.cos(way)) * .07 * pace - .12 * Math.max(0, lean), -.1 * lean);
        torso = Quat.axis(V.UP, twist).mul(Quat.axis(X, lean + bent - jolt * .16));

        body(c, slot, suit.belt, new V(0, .02, 0), new V(.8, .36, .52), Quat.axis(V.UP, twist * .4));
        body(c, slot + 1, suit.chest, new V(0, .8, 0), new V(1.06, 1.34, .6), torso);
        body(c, slot + 2, suit.plate, new V(0, .92, .05), new V(.8, .84, .62), torso);
        for (int i = 0; i < 2; i++) {
            double side = i == 0 ? -1 : 1;
            V shoulder = chest(new V(side * .68, 1.24, 0)), hand = reach(shoulder, i == 0 ? right : left), elbow = joint(shoulder, hand, ARM, torso.rotate(new V(side * .7, -1, -.5)));
            c.model(slot + 3 + i, suit.shoulder, shoulder.add(torso.rotate(new V(side * .02, .06, 0))), new V(.5, .42, .58), torso.mul(Quat.axis(V.FORWARD, side * -.2)));
            limb(c, slot + 5 + i, suit.arm, shoulder, elbow, .32);
            limb(c, slot + 7 + i, suit.arm, elbow, hand, .28);
            c.model(slot + 9 + i, suit.hand, hand, .34, Quat.look(hand.sub(elbow)));
            // The feet: a step, a knee on the floor, or drawn up in the air.
            double step = way + (i == 0 ? 0 : Math.PI), down = i == 0 ? low : both, up = Math.clamp(air, 0, 1);
            V leg = new V(side * .25, hip.y(), hip.z()), foot = new V(side * (.28 + .06 * low), .14 + Math.max(0, Math.cos(step)) * .3 * pace + .3 * up + .05 * down,
                    Math.sin(step) * .55 * pace - .85 * down - .25 * up + (i == 1 ? .42 * (low - both) : 0));
            V knee = joint(leg, foot, THIGH, new V(side * .1, -.35 * down, 1));
            limb(c, slot + 11 + i, suit.thigh, leg, knee, .36);
            limb(c, slot + 13 + i, suit.shin, knee, foot, .32);
            c.model(slot + 15 + i, suit.boot, foot.add(new V(0, -.02, down > .5 ? -.05 : .1)), new V(.38, .28, .6), Quat.axis(X, down * 1.2 + .5 * up));
        }
    }
    private void body(Canvas c, int slot, Look look, V at, V size, Quat turn) { c.model(slot, look, chest(at), size, turn); }
    private static void limb(Canvas c, int slot, Look look, V from, V to, double width) {
        V more = to.sub(from).unit().mul(.06);
        c.beam(slot, look, from.sub(more), to.add(more), width);
    }
    private static V reach(V shoulder, V hand) {
        V d = hand.sub(shoulder);
        double most = ARM * 2 - .02;
        return d.length() <= most ? hand : shoulder.add(d.unit().mul(most));
    }
    /** Where a limb of two equal halves bends on its way, toward a side. */
    private static V joint(V from, V to, double half, V side) {
        V d = to.sub(from);
        double length = Math.clamp(d.length(), .05, half * 2 - .01);
        V way = d.unit(), out = side.sub(way.mul(side.dot(way))).unit();
        return from.add(way.mul(length / 2)).add(out.mul(Math.sqrt(half * half - length * length / 4)));
    }
}
