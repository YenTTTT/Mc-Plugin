package com.customrpg.talents.series.beast;

import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

/**
 * The animals of the pack, carved from jungle wood with masks of bone. Every animal is a handful of boxes on
 * joints: it stands on its point, looks along its facing, and is posed anew each frame.
 */
final class Beasts {
    private Beasts() {}
    static final Look HIDE = Look.block("stripped_jungle_wood"), BARK = Look.block("jungle_wood"),
            BONE = Look.block("bone_block[axis=z]"), IVORY = Look.block("bone_block"), FUR = Look.block("brown_wool"), DARK = Look.block("brown_terracotta"),
            MANE = Look.block("spruce_wood"), RUST = Look.block("stripped_acacia_wood"), SNOW = Look.block("white_wool"), GLOW = Look.block("ochre_froglight"), SPIRIT = Look.block("verdant_froglight"), SNOUT = Look.block("pink_terracotta");
    static final V LEFT = new V(1, 0, 0), DOWN = new V(0, -1, 0);
    private static final Quat DIAMOND = Quat.axis(V.FORWARD, Math.PI / 4);

    /**
     * How an animal holds itself. Phase is the stride in radians, swing how far the legs reach; the pitch lifts the
     * front of the body, head lifts the head alone, jaw opens from 0 to 1, stretch pulls the legs apart in a leap.
     */
    record Pose(double phase, double swing, double pitch, double head, double jaw, double stretch) {
        /** A gallop: the body rocks with the stride. */
        static Pose gallop(double phase) { return new Pose(phase, .8, .13 * Math.cos(phase), -.1 * Math.cos(phase), .25, 0); }
        static Pose leap(double pitch, double jaw) { return new Pose(0, 0, pitch, 0, jaw, 1); }
        Pose jaw(double open) { return new Pose(phase, swing, pitch, head, open, stretch); }
        Pose head(double lift) { return new Pose(phase, swing, pitch, lift, jaw, stretch); }
        double bob() { return Math.sin(phase + .7) * swing; }
    }

    /** A body part: boxes drawn through a joint follow its place, its turn and its size. Boxes whose bit is set in without are left out; a tint replaces every look. */
    record Joint(Canvas c, int slot, V at, Quat turn, double size, long without, Look tint) {
        Joint(Canvas c, int slot, V at, Quat turn, double size) { this(c, slot, at, turn, size, 0, null); }
        V point(double x, double y, double z) { return at.add(turn.rotate(new V(x, y, z).mul(size))); }
        Joint to(double x, double y, double z) { return new Joint(c, slot, point(x, y, z), turn, size, without, tint); }
        private Joint turned(Quat by) { return new Joint(c, slot, at, turn.mul(by), size, without, tint); }
        /** Positive lifts whatever lies in front of the joint. */
        Joint lift(double angle) { return turned(Quat.axis(LEFT, -angle)); }
        Joint yaw(double angle) { return turned(Quat.axis(V.UP, angle)); }
        Joint roll(double angle) { return turned(Quat.axis(V.FORWARD, angle)); }
        private boolean omits(int i) { return (without >> i & 1) != 0; }
        void box(int i, Look look, double x, double y, double z, double w, double h, double d) { box(i, look, x, y, z, w, h, d, Quat.IDENTITY); }
        void box(int i, Look look, double x, double y, double z, double w, double h, double d, Quat own) {
            if (!omits(i) && Math.min(w, Math.min(h, d)) * size > .004) c.model(slot + i, tint == null ? look : tint, point(x, y, z), new V(w, h, d).mul(size), turn.mul(own));
        }
        /** A bar turned onto its edge, for backs, necks and tails that should not look like planks. */
        void edge(int i, Look look, double x, double y, double z, double width, double depth, double lift) {
            box(i, look, x, y, z, width, width, depth, Quat.axis(LEFT, -lift).mul(DIAMOND));
        }
        /** A thin square on its corner, half sunk into the skull: the half that shows is a triangle. */
        void ear(int i, Look look, double x, double y, double z, double size, double lean) {
            box(i, look, x, y, z, size, size, size * .34, Quat.axis(V.FORWARD, -lean).mul(Quat.axis(LEFT, -.2)).mul(DIAMOND));
        }
        /** A box that starts at a point and runs along a direction. */
        void limb(int i, Look look, V from, V way, double length, double width, double depth) { limb(i, look, from, way, length, width, depth, 0); }
        void limb(int i, Look look, V from, V way, double length, double width, double depth, double spin) {
            if (omits(i) || length * size < .01 || width * size < .004) return;
            V unit = way.unit(), middle = from.add(unit.mul(length / 2));
            c.model(slot + i, tint == null ? look : tint, point(middle.x(), middle.y(), middle.z()), new V(width, length, depth).mul(size), turn.mul(Quat.stand(unit)).mul(Quat.axis(V.UP, spin)));
        }
    }
    private static V swing(double angle) { return new V(0, -Math.cos(angle), Math.sin(angle)); }

    /** Four single-box legs: left and right front, then left and right hind. */
    private static void legs(Joint body, int i, Look look, double x, double y, double front, double back, double length, double width, Pose p) {
        for (int k = 0; k < 4; k++) {
            boolean fore = k < 2; double side = k % 2 == 0 ? 1 : -1, beat = p.phase + (fore ? 0 : 2.3) + (side > 0 ? 0 : .7);
            double reach = p.swing * Math.sin(beat) + p.stretch * (fore ? .95 : -1.05) * (side > 0 ? 1 : .8);
            // While a foot comes forward it is off the ground.
            double lift = Math.max(0, Math.cos(beat)) * .3 * Math.min(1, p.swing);
            body.limb(i + k, look, new V(x * side, y, fore ? front : back), swing(reach), length * (1 - lift), width, width * 1.2);
        }
    }
    private static long mask(int... boxes) { long bits = 0; for (int i : boxes) bits |= 1L << i; return bits; }
    /** What nobody misses on an animal that leaps, runs past or is far away. */
    static final long WOLF_LEAPING = mask(1, 3), WOLF_OUTLINE = mask(1, 3, 9), FOX_STREAKING = mask(14, 16, 18), WOLF_FAR = mask(1, 3, 6, 7, 8, 9);

    static final int WOLF = 15;
    /** 15 slots. About one block high at the shoulder at size 1. */
    static void wolf(Canvas c, int slot, V at, Quat facing, double size, Pose p) { wolf(c, slot, at, facing, size, p, 0, null); }
    static void wolf(Canvas c, int slot, V at, Quat facing, double size, Pose p, long without, Look tint) {
        Joint body = new Joint(c, slot, at, facing, size, without, tint).to(0, .72 + .07 * p.bob(), 0).lift(p.pitch);
        body.box(0, HIDE, 0, 0, -.12, .27, .3, .76);
        body.box(1, HIDE, 0, -.04, -.42, .37, .38, .3, Quat.axis(LEFT, .18));
        body.box(2, BARK, 0, .05, .22, .42, .48, .42, Quat.axis(LEFT, -.25));
        body.edge(3, SPIRIT, 0, .2, -.14, .085, .92, -.04);
        wolfHead(body.to(0, .27, .46).lift(p.head - p.pitch * .6), 4, p.jaw);
        legs(body, 10, HIDE, .13, -.06, .24, -.46, .64, .1, p);
        body.limb(14, BARK, new V(0, .1, -.52), new V(0, .15 - .5 * p.pitch + .16 * Math.sin(p.phase * 2), -1), .56, .15, .15, Math.PI / 4);
    }
    /** 6 slots: skull, muzzle, jaw, two ears, eyes. The muzzle is higher than the eyes, so the one bar reads as two. */
    static void wolfHead(Joint head, int i, double jaw) {
        head.box(i, HIDE, 0, .03, .12, .31, .28, .32);
        head.box(i + 1, BONE, 0, .025, .38, .15, .15, .34);
        Joint chin = head.to(0, -.06, .2).lift(-.75 * jaw);
        chin.box(i + 2, BONE, 0, -.025, .15, .12, .05, .3);
        for (int side = -1; side <= 1; side += 2) head.ear(i + 3 + (side + 1) / 2, BARK, side * .105, .2, .03, .19, side * .22);
        head.box(i + 5, GLOW, 0, .055, .27, .325, .055, .035);
    }

    /** 10 slots: skull, muzzle, nose, jaw, two ears, eyes, two fangs, brow. */
    static void bearHead(Joint head, int i, double jaw) {
        head.box(i, FUR, 0, .04, .18, .6, .54, .48);
        head.box(i + 1, BONE, 0, -.06, .54, .3, .25, .36);
        head.box(i + 2, DARK, 0, .05, .7, .18, .1, .09);
        Joint chin = head.to(0, -.2, .3).lift(-.8 * jaw);
        chin.box(i + 3, BONE, 0, -.05, .18, .28, .1, .4);
        for (int side = -1; side <= 1; side += 2) {
            int k = (side + 1) / 2;
            head.box(i + 4 + k, MANE, side * .26, .34, .1, .24, .24, .12, Quat.axis(V.FORWARD, -side * .4));
            head.limb(i + 7 + k, IVORY, new V(side * .11, -.15, .66), DOWN, .17, .06, .06);
        }
        head.box(i + 6, GLOW, 0, .06, .415, .56, .07, .04);
        head.box(i + 9, MANE, 0, .24, .33, .3, .16, .3, Quat.axis(LEFT, .5));
    }

    /** 19 slots. High in the shoulders, heavy, on flat feet. */
    static void bear(Canvas c, int slot, V at, Quat facing, double size, Pose p, Look tint) {
        Joint body = new Joint(c, slot, at, facing, size, 0, tint).to(0, .95 + .06 * p.bob(), 0).lift(p.pitch);
        body.box(0, FUR, 0, .06, -.42, .78, .74, .62);
        body.box(1, FUR, 0, .02, 0, .7, .68, .6);
        body.box(2, MANE, 0, .16, .34, .74, .8, .56, Quat.axis(LEFT, -.2));
        body.limb(3, MANE, new V(0, .08, .4), new V(0, .12, 1), .4, .46, .5);
        bearHead(body.to(0, .2, .74).lift(p.head - p.pitch * .6), 4, p.jaw);
        legs(body, 14, FUR, .26, -.2, .34, -.5, .74, .25, p);
        body.box(18, MANE, 0, .16, -.76, .16, .16, .12);
    }
    /** 20 slots. All of it is shoulder: a ridge of bristles, a small rump, and a wedge of a head that ends in a snout between four tusks. */
    static void boar(Canvas c, int slot, V at, Quat facing, double size, Pose p) {
        Joint body = new Joint(c, slot, at, facing, size).to(0, .84 + .06 * p.bob(), 0).lift(p.pitch);
        body.box(0, FUR, 0, -.02, -.42, .58, .58, .66, Quat.axis(LEFT, .14));
        body.box(1, FUR, 0, .08, .12, .72, .8, .7);
        body.edge(2, MANE, 0, .47, .08, .3, .86, .16);
        body.edge(3, MANE, 0, .3, -.44, .2, .62, .42);
        Joint head = body.to(0, .1, .46).lift(p.head - p.pitch * .6);
        head.box(4, FUR, 0, .0, .16, .54, .56, .44);
        head.box(5, DARK, 0, -.1, .5, .34, .34, .46, Quat.axis(LEFT, .16));
        head.box(6, SNOUT, 0, -.13, .74, .32, .28, .08);
        head.box(7, MANE, 0, .27, .1, .2, .16, .5, Quat.axis(LEFT, .25));
        for (int side = -1; side <= 1; side += 2) {
            int k = (side + 1) / 2;
            head.ear(8 + k, MANE, side * .27, .26, .02, .24, side * .7);
            V root = new V(side * .17, -.2, .56), bend = new V(side * .33, -.12, .72);
            head.limb(10 + k * 2, IVORY, root, bend.sub(root), .24, .11, .11, .78);
            head.limb(11 + k * 2, IVORY, bend, new V(side * .1, 1, .35), .3, .08, .08, .78);
            head.box(18 + k, GLOW, side * .275, .08, .24, .03, .07, .1);
        }
        legs(body, 14, DARK, .22, -.2, .3, -.48, .64, .17, p);
    }

    /** 19 slots. Small, quick, with three burning tails. */
    static void fox(Canvas c, int slot, V at, Quat facing, double size, Pose p, long without) {
        Joint body = new Joint(c, slot, at, facing, size, without, null).to(0, .47 + .06 * p.bob(), 0).lift(p.pitch);
        body.box(0, RUST, 0, 0, -.1, .21, .23, .68);
        body.box(1, SNOW, 0, -.03, .24, .19, .24, .14, Quat.axis(LEFT, -.3));
        foxHead(body.to(0, .15, .3).lift(p.head - p.pitch * .6), 2, p.jaw);
        legs(body, 9, DARK, .075, -.05, .18, -.36, .43, .06, p);
        foxTails(body.to(0, .06, -.4), 13, p.phase, .62, .55);
    }
    /** 7 slots: skull, snout, jaw, two ears, eyes, and the dark nose. */
    static void foxHead(Joint head, int i, double jaw) {
        head.box(i, RUST, 0, .02, .1, .29, .22, .24);
        head.box(i + 1, SNOW, 0, .0, .3, .12, .12, .26);
        Joint chin = head.to(0, -.06, .17).lift(-.6 * jaw);
        chin.box(i + 2, SNOW, 0, -.015, .1, .1, .035, .2);
        for (int side = -1; side <= 1; side += 2) head.ear(i + 3 + (side + 1) / 2, RUST, side * .1, .17, .04, .21, side * .2);
        head.box(i + 5, SPIRIT, 0, .03, .215, .3, .045, .03);
        head.box(i + 6, DARK, 0, .035, .435, .06, .05, .03);
    }
    /** 6 slots: three tails fanned out, each with a bright tip. */
    static void foxTails(Joint root, int i, double phase, double length, double fan) {
        for (int k = 0; k < 3; k++) {
            double side = (k - 1) * fan + .16 * Math.sin(phase * .9 + k * 1.3), rise = .45 + .3 * (k == 1 ? 1 : 0) + .12 * Math.sin(phase * .7 + k);
            V way = new V(Math.sin(side), rise, -Math.cos(side)).unit();
            root.limb(i + k * 2, RUST, V.ZERO, way, length, .15, .15, Math.PI / 4);
            root.limb(i + k * 2 + 1, SPIRIT, way.mul(length * .9), way.add(new V(0, .35, 0)), length * .42, .1, .1, Math.PI / 4);
        }
    }
}
