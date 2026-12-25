package com.customrpg.talents.series.assassin;

import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * A jointed body of nine blocks: the afterimage of a player. Everything it does is a blend between a few poses.
 * A pose lists: crouch, lean, twist, right arm (forward, outward), left arm (forward, outward), right foot, left foot
 * (forward), head down, and the angle of the dagger against the arm.
 */
final class Figure {
    private Figure() {}
    static final int PARTS = 9;
    static final Look SKIN = Look.block("black_concrete"), CLOTH = Look.block("black_stained_glass"), SLEEVE = Look.block("gray_concrete"), LEGS = Look.block("gray_concrete_powder"), PLATE = Look.block("gray_glazed_terracotta"),
            EYES = Look.block("redstone_block"), STEEL = Look.block("white_concrete"), SCARF = Look.block("light_gray_concrete");
    static final double[]
            READY = {.16, .30, .35, .95, .35, -.45, .30, .34, -.30, .05, -1.9},
            STRIKE = {.34, .78, -.75, 1.75, -.25, -1.15, .45, .62, -.70, -.35, .15},
            COCK = {.22, .12, .95, -.80, .55, 1.25, .20, -.35, .42, 0, .9},
            TOSS = {.20, .55, -.80, 1.45, -.10, -.9, .35, .50, -.45, -.2, .2},
            DASH = {.24, 1.12, .0, -1.0, .30, -1.0, .30, .55, -.85, -.85, .1},
            BOWED = {.06, .34, .0, .12, .10, .12, .10, .05, -.05, .75, .0},
            PROUD = {.02, -.06, .0, .10, .28, .10, .28, .10, -.10, .10, .0};
    private static final V LEFT = new V(1, 0, 0);

    /** Low, arms trailing, the legs far apart: one moment of a run. */
    static double[] run(double stride) { double leg = .62 * Math.sin(stride); return new double[]{.20, .85, .22 * Math.sin(stride), -.95, .35, -.95, .35, leg, -leg, -.62, .1}; }
    static double[] mix(double[] a, double[] b, double t) {
        double[] out = new double[a.length];
        for (int i = 0; i < out.length; i++) out[i] = a[i] + (b[i] - a[i]) * t;
        return out;
    }
    /**
     * Open runs from 0, a vertical line, to 1, the whole body: shadows unfold like paper. Speed blows the scarf back.
     * Uses {@link #PARTS} slots.
     */
    static void draw(Canvas c, int slot, V feet, V facing, double[] p, double open, double tall, double speed, boolean eyes, int age) { draw(c, slot, feet, facing, p, open, tall, speed, eyes, false, age); }
    /** A worn body is only glass any more. */
    static void draw(Canvas c, int slot, V feet, V facing, double[] p, double open, double tall, double speed, boolean eyes, boolean worn, int age) { draw(c, slot, feet, facing, p, open, tall, speed, eyes, worn, STEEL, age); }
    static void draw(Canvas c, int slot, V feet, V facing, double[] p, double open, double tall, double speed, boolean eyes, boolean worn, Look steel, int age) {
        if (open < .04) return;
        Quat turn = Quat.look(new V(facing.x(), 0, facing.z()).length() < 1e-6 ? V.FORWARD : new V(facing.x(), 0, facing.z()), V.UP);
        double breath = Math.sin(age * .16) * .012;
        V hip = new V(0, (.76 - p[0]), -.12 * p[1]);
        Quat lean = Quat.axis(LEFT, p[1]), chest = lean.mul(Quat.axis(V.UP, p[2]));
        V spine = lean.rotate(V.UP), neck = hip.add(spine.mul(.70 + breath));
        // Legs reach from the hip to wherever the feet stand.
        limb(c, slot, worn ? CLOTH : LEGS, feet, turn, hip.add(new V(-.13, .02, 0)), new V(-.16, 0, p[7]), .21, open, tall);
        limb(c, slot + 1, worn ? CLOTH : LEGS, feet, turn, hip.add(new V(.13, .02, 0)), new V(.16, 0, p[8]), .21, open, tall);
        box(c, slot + 2, worn ? CLOTH : SKIN, feet, turn, hip.add(spine.mul(.36)), new V(.46, .74, .25), chest, open, tall);
        // Arms hang from the turned shoulders.
        V right = neck.sub(spine.mul(.07)).add(chest.rotate(new V(-.31, 0, 0))), left = neck.sub(spine.mul(.07)).add(chest.rotate(new V(.31, 0, 0)));
        V reach = chest.rotate(arm(p[3], -p[4])), other = chest.rotate(arm(p[5], p[6]));
        V hand = right.add(reach.mul(.66));
        limb(c, slot + 3, worn ? CLOTH : SLEEVE, feet, turn, right, hand, .17, open, tall);
        limb(c, slot + 4, worn ? CLOTH : SLEEVE, feet, turn, left, left.add(other.mul(.66)), .17, open, tall);
        Quat look = chest.mul(Quat.axis(V.UP, -p[2] * .8)).mul(Quat.axis(LEFT, p[9] - p[1] * .55));
        V head = neck.add(look.rotate(new V(0, .25, .03)));
        box(c, slot + 5, SKIN, feet, turn, head, new V(.44, .44, .44), look, open, tall);
        if (eyes) box(c, slot + 6, EYES, feet, turn, head.add(look.rotate(new V(0, .03, .222))), new V(.32, .055, .02), look, open, tall);
        // The scarf: one loose end that lags behind.
        V tail = new V(.16 * Math.sin(age * .23) + .1, -.42 + .5 * Math.min(1, speed) + .05 * Math.sin(age * .31), -.34 - .65 * speed);
        limb(c, slot + 7, SCARF, feet, turn, neck.add(look.rotate(new V(.08, .02, -.16))), neck.add(look.rotate(new V(.08, .02, -.16))).add(tail), .10, open, tall);
        V edge = Quat.axis(chest.rotate(LEFT), p[10]).rotate(reach);
        limb(c, slot + 8, steel, feet, turn, hand.sub(edge.mul(.08)), hand.add(edge.mul(.62)), .05, open, tall);
    }
    private static V arm(double forward, double out) { return new V(Math.sin(out), -Math.cos(forward) * Math.cos(out), Math.sin(forward) * Math.cos(out)); }
    private static V fold(V at, double open, double tall) { return new V(at.x() * open, at.y() * tall, at.z() * (.3 + .7 * open)); }
    private static void limb(Canvas c, int slot, Look look, V feet, Quat turn, V from, V to, double width, double open, double tall) {
        V a = turn.rotate(fold(from, open, tall)), b = turn.rotate(fold(to, open, tall)), along = b.sub(a);
        if (along.length() < .02) return;
        c.model(slot, look, feet.add(a.lerp(b, .5)), new V(width * (.25 + .75 * open), along.length() + width * .35, width * (.25 + .75 * open)), orient(along, turn.rotate(V.FORWARD)));
    }
    private static void box(Canvas c, int slot, Look look, V feet, Quat turn, V at, V size, Quat own, double open, double tall) {
        c.model(slot, look, feet.add(turn.rotate(fold(at, open, tall))), new V(size.x() * open + .02, size.y() * tall, size.z() * (.25 + .75 * open)), turn.mul(own));
    }
}
