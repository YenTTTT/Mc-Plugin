package com.customrpg.talents.series.chicken;

import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * Chickens made of blocks. Every effect poses the same few bodies, so all birds of this branch are one family.
 * A body stands on its feet at the given point and looks along the turn's local +z.
 */
final class Poultry {
    private Poultry() {}
    static final Look WHITE = Look.block("white_wool"), WING = Look.block("white_concrete_powder"), RED = Look.block("red_wool"), BEAK = Look.block("orange_concrete"),
            SHIN = Look.block("orange_terracotta"), BLACK = Look.block("black_concrete"), DOWN = Look.block("yellow_wool"), HONEY = Look.block("orange_wool"),
            PLUME = Look.block("black_wool"), SHELL = Look.block("bone_block"), YOLK = Look.block("yellow_concrete"), GOLD = Look.block("gold_block"), HAY = Look.block("hay_block");
    static final V SIDE = new V(1, 0, 0);
    static final int HEN = 23, ROOSTER = 32, RUNNER = 10, CHICK = 6, DUCKLING = 5, EGG = 5;

    /** How a bird holds itself. Angles are radians; a new pose stands calmly with folded wings and closed beak. */
    static final class Pose {
        /** Above zero flat and wide, below zero tall and thin. */
        double squash;
        /** Nose down, and to the side. */
        double lean, roll;
        /** Wings: 0 folded, 1.5 level, 2.6 high. */
        double wings;
        /** Length added to the neck; head down, head to the left, beak open 0..1. */
        double neck, nod, turn, gape;
        /** Swing of each leg, forward above zero; the left one first. Reach makes the right leg longer, for kicks. */
        double left, right, reach;
        /** 1 open, 0 closed. */
        double eyes = 1;
        /** On a nest: the legs are under the body and not drawn. */
        boolean sitting;
        /** Two black brows that meet above the beak. Only {@link #hen} has them, in two more slots. */
        boolean cross;
        Pose squash(double v) { squash = v; return this; }
        Pose lean(double v) { lean = v; return this; }
        Pose roll(double v) { roll = v; return this; }
        Pose wings(double v) { wings = v; return this; }
        Pose neck(double v) { neck = v; return this; }
        Pose nod(double v) { nod = v; return this; }
        Pose turn(double v) { turn = v; return this; }
        Pose gape(double v) { gape = v; return this; }
        Pose legs(double left, double right) { this.left = left; this.right = right; return this; }
        Pose reach(double v) { reach = v; return this; }
        Pose eyes(double v) { eyes = v; return this; }
        Pose sitting() { sitting = true; return this; }
        Pose cross() { cross = true; return this; }
    }

    /** A place on a body. Parts are given in its own space and follow every turn above it. */
    record Joint(V at, Quat turn, V stretch) {
        static Joint of(V at, Quat turn, double size, Pose pose) {
            double s = pose.squash;
            Joint root = new Joint(at, turn, new V(size * (1 + s * .6), size * (1 - s), size * (1 + s * .6)));
            return pose.roll == 0 ? root : root.bend(V.ZERO, Quat.axis(V.FORWARD, pose.roll));
        }
        Joint bend(V pivot, Quat by) { return new Joint(point(pivot), turn.mul(by), stretch); }
        V point(V local) { return at.add(turn.rotate(local.scale(stretch))); }
        void part(Canvas c, int slot, Look look, double x, double y, double z, double w, double h, double d) { c.model(slot, look, point(new V(x, y, z)), new V(w, h, d).scale(stretch), turn); }
    }

    /** 23 slots, 25 when she is cross. A big round hen, about 1.7 blocks tall and 1.1 wide at size 1. */
    static void hen(Canvas c, int slot, V at, Quat turn, double size, Pose p) {
        Joint root = Joint.of(at, turn, size, p), body = root.bend(new V(0, .74, 0), Quat.axis(SIDE, p.lean));
        // A cube with one slab through it along every axis reads as a ball.
        body.part(c, slot, WHITE, 0, 0, 0, .78, .72, .82);
        body.part(c, slot + 1, WHITE, 0, -.04, .02, 1.02, .46, .58);
        body.part(c, slot + 2, WHITE, 0, 0, -.02, .56, .96, .58);
        body.part(c, slot + 3, WHITE, 0, .02, .04, .58, .48, 1.12);
        for (int i = 0; i < 3; i++) body.bend(new V((i - 1) * .1, .16, -.46), Quat.axis(V.FORWARD, (1 - i) * .42).mul(Quat.axis(SIDE, -.75 - p.squash * .6))).part(c, slot + 4 + i, i == 1 ? WHITE : WING, 0, .24, 0, .2, .5, .12);
        Joint neck = body.bend(new V(0, .2, .32), Quat.axis(SIDE, -p.lean * .7));
        neck.part(c, slot + 7, WHITE, 0, .14 + p.neck / 2, .02, .4, .5 + p.neck, .38);
        Joint head = neck.bend(new V(0, .48 + p.neck, .06), Quat.axis(V.UP, p.turn).mul(Quat.axis(SIDE, p.nod)));
        head(c, slot + 8, head, p);
        if (p.cross) for (int side = -1; side <= 1; side += 2) head.bend(new V(side * .14, .2, .23), Quat.axis(V.FORWARD, side * .5)).part(c, slot + (side < 0 ? 23 : 24), BLACK, 0, 0, 0, .28, .09, .07);
        for (int side = -1; side <= 1; side += 2) {
            int s = slot + (side < 0 ? 15 : 17);
            Joint wing = body.bend(new V(side * .47, .2, .02), Quat.axis(V.FORWARD, side * p.wings));
            wing.part(c, s, WING, side * .05, -.2, 0, .12, .44, .6); wing.part(c, s + 1, WING, side * .05, -.36, -.14, .1, .3, .46);
            if (p.sitting) continue;
            Joint leg = root.bend(new V(side * .2, .34, 0), Quat.axis(SIDE, -(side < 0 ? p.right : p.left)));
            int l = slot + (side < 0 ? 19 : 21);
            leg.part(c, l, SHIN, 0, -.15, 0, .1, .34, .1); leg.part(c, l + 1, BEAK, 0, -.31, .07, .26, .06, .32);
        }
    }
    /** 7 slots, shared by hens of every size. One dark bar through the head gives both eyes. */
    private static void head(Canvas c, int slot, Joint head, Pose p) {
        head.part(c, slot, WHITE, 0, .02, 0, .44, .42, .42);
        head.part(c, slot + 1, BEAK, 0, .0, .28, .18, .1, .24);
        head.bend(new V(0, -.04, .18), Quat.axis(SIDE, .1 + p.gape * .75)).part(c, slot + 2, BEAK, 0, -.03, .08, .15, .07, .2);
        head.part(c, slot + 3, RED, 0, .28, .02, .11, .16, .4); head.part(c, slot + 4, RED, 0, .39, .08, .1, .12, .16);
        head.part(c, slot + 5, RED, 0, -.2, .22, .14, .2, .1);
        head.part(c, slot + 6, BLACK, 0, .08, .1, .47, .02 + .1 * p.eyes, .11);
    }

    /** 10 slots. A hen for crowds: the same outline with the detail left out. The wheel turns its running feet. */
    static void runner(Canvas c, int slot, V at, Quat turn, double size, Pose p, double wheel) {
        Joint root = Joint.of(at, turn, size, p), body = root.bend(new V(0, .62, 0), Quat.axis(SIDE, p.lean));
        body.part(c, slot, WHITE, 0, 0, 0, .7, .78, .8); body.part(c, slot + 1, WHITE, 0, 0, .02, .56, .5, 1.06);
        body.bend(new V(0, .14, -.46), Quat.axis(SIDE, -.7)).part(c, slot + 2, WING, 0, .2, 0, .34, .46, .14);
        Joint head = body.bend(new V(0, .46 + p.neck, .36), Quat.axis(V.UP, p.turn).mul(Quat.axis(SIDE, p.nod - p.lean * .7)));
        head.part(c, slot + 3, WHITE, 0, 0, 0, .4, .6, .38); head.part(c, slot + 4, BEAK, 0, .06, .28, .18, .12 + .1 * p.gape, .24);
        head.part(c, slot + 5, RED, 0, .36, .02, .11, .2, .34);
        head.part(c, slot + 6, BLACK, 0, .16, .08, .43, .02 + .1 * p.eyes, .1);
        // Both wings are one plank through the body, and both feet one cross that rolls like a wheel.
        body.part(c, slot + 7, WING, 0, p.wings * .14, -.04, .9 + p.wings * .3, .4 - .16 * Math.min(1.6, p.wings), .52);
        Joint feet = root.bend(new V(0, .16, 0), Quat.axis(SIDE, wheel));
        feet.part(c, slot + 8, BEAK, 0, 0, 0, .46, .09, .46); feet.part(c, slot + 9, BEAK, 0, 0, 0, .46, .46, .09);
    }
    /** 6 slots. A ball of yellow down, about .9 blocks tall at size 1. */
    static void chick(Canvas c, int slot, V at, Quat turn, double size, Pose p) {
        Joint root = Joint.of(at, turn, size, p), body = root.bend(new V(0, .34, 0), Quat.axis(SIDE, p.lean));
        body.part(c, slot, DOWN, 0, 0, 0, .56, .5, .58);
        Joint head = body.bend(new V(0, .32 + p.neck, .12), Quat.axis(V.UP, p.turn).mul(Quat.axis(SIDE, p.nod)));
        head.part(c, slot + 1, DOWN, 0, .08, 0, .46, .44, .44);
        head.part(c, slot + 2, BEAK, 0, .03, .26, .18, .1 + .1 * p.gape, .16);
        head.part(c, slot + 3, BLACK, 0, .13, .1, .49, .02 + .1 * p.eyes, .1);
        body.part(c, slot + 4, HONEY, 0, .02 + p.wings * .1, -.04, .68 + p.wings * .16, .16, .3);
        root.part(c, slot + 5, BEAK, 0, .05, .05, .36, .1, .3);
    }
    /** 5 slots. A chick for long queues: the wings are only a thickening of the body. */
    static void duckling(Canvas c, int slot, V at, Quat turn, double size, Pose p) {
        Joint root = Joint.of(at, turn, size, p), body = root.bend(new V(0, .34, 0), Quat.axis(SIDE, p.lean));
        body.part(c, slot, DOWN, 0, 0, 0, .56 + p.wings * .07, .5, .58);
        Joint head = body.bend(new V(0, .32 + p.neck, .12), Quat.axis(V.UP, p.turn).mul(Quat.axis(SIDE, p.nod)));
        head.part(c, slot + 1, DOWN, 0, .08, 0, .46, .44, .44);
        head.part(c, slot + 2, BEAK, 0, .03, .26, .18, .1 + .1 * p.gape, .16);
        head.part(c, slot + 3, BLACK, 0, .13, .1, .49, .02 + .1 * p.eyes, .1);
        root.part(c, slot + 4, BEAK, 0, .05, .05, .36, .1, .3);
    }
    /** 32 slots. A fighting cock: upright, golden hackle, black sickle feathers, a red headband with loose ends. */
    static void rooster(Canvas c, int slot, V at, Quat turn, double size, Pose p, double wind) {
        Joint root = Joint.of(at, turn, size, p), body = root.bend(new V(0, .82, 0), Quat.axis(SIDE, p.lean - .34));
        body.part(c, slot, WHITE, 0, 0, 0, .64, .62, .8); body.part(c, slot + 1, WHITE, 0, .02, .12, .5, .78, .6);
        body.part(c, slot + 2, HONEY, 0, .22, -.24, .5, .24, .42);
        Joint neck = body.bend(new V(0, .24, .3), Quat.axis(SIDE, .42 - p.lean * .75));
        neck.part(c, slot + 3, DOWN, 0, .1, 0, .52, .36, .46); neck.part(c, slot + 4, DOWN, 0, .32 + p.neck / 2, .03, .4, .34 + p.neck, .36);
        Joint head = neck.bend(new V(0, .6 + p.neck, .06), Quat.axis(V.UP, p.turn).mul(Quat.axis(SIDE, p.nod)));
        head.part(c, slot + 5, WHITE, 0, 0, 0, .34, .34, .38);
        head.part(c, slot + 6, BEAK, 0, -.01, .28, .14, .1, .24);
        head.bend(new V(0, -.05, .18), Quat.axis(SIDE, .08 + p.gape * .8)).part(c, slot + 7, BEAK, 0, -.02, .07, .12, .06, .18);
        head.part(c, slot + 8, RED, 0, .24, .15, .09, .2, .13); head.part(c, slot + 9, RED, 0, .3, 0, .1, .32, .14); head.part(c, slot + 10, RED, 0, .25, -.15, .09, .26, .13);
        head.part(c, slot + 11, RED, 0, -.2, .2, .16, .22, .08);
        head.part(c, slot + 12, BLACK, 0, .0, .11, .37, .02 + .07 * p.eyes, .09);
        head.part(c, slot + 13, RED, 0, .1, 0, .38, .08, .42);
        for (int i = 0; i < 2; i++)
            head.bend(new V((i - .5) * .1, .1, -.2), Quat.axis(V.UP, (i - .5) * .5 + Math.sin(wind + i) * .25).mul(Quat.axis(SIDE, -.35 + Math.sin(wind * 1.3 + i * 2) * .3))).part(c, slot + 14 + i, RED, 0, 0, -.24, .09, .03, .5);
        // Sickle feathers: they rise, arch over and fall behind, the middle one highest.
        for (int i = 0; i < 3; i++) {
            boolean top = i == 1;
            double tall = top ? .74 : .56;
            Joint plume = body.bend(new V((i - 1) * .12, .2, -.34), Quat.axis(V.UP, (i - 1) * -.35).mul(Quat.axis(SIDE, top ? .2 : -.22)));
            plume.part(c, slot + 16 + i * 2, PLUME, 0, tall / 2, 0, .13, tall, .19);
            plume.bend(new V(0, tall - .08, 0), Quat.axis(SIDE, top ? -1.05 : -1.2)).part(c, slot + 17 + i * 2, PLUME, 0, .26, -.02, .11, .56, .16);
        }
        for (int side = -1; side <= 1; side += 2) {
            int s = slot + (side < 0 ? 22 : 24);
            Joint wing = body.bend(new V(side * .32, .2, .04), Quat.axis(V.FORWARD, side * p.wings));
            wing.part(c, s, WING, side * .05, -.2, -.02, .1, .46, .54); wing.part(c, s + 1, HONEY, side * .05, -.48, -.1, .09, .24, .36);
            Joint leg = root.bend(new V(side * .17, .54, 0), Quat.axis(SIDE, -(side < 0 ? p.right : p.left)));
            int l = slot + (side < 0 ? 26 : 29);
            double more = side < 0 ? p.reach : 0;
            leg.part(c, l, WHITE, 0, -.08, 0, .2, .26, .24); leg.part(c, l + 1, SHIN, 0, -.33 - more / 2, 0, .09 + more * .06, .34 + more, .09 + more * .06);
            leg.part(c, l + 2, BEAK, 0, -.51 - more, .07, .24 * (1 + more * .4), .06 + more * .06, .34 * (1 + more * .4));
        }
    }

    /** 5 slots. An egg standing on a point, one block high at size 1, with its thin end up. */
    static void egg(Canvas c, int slot, Look look, V at, Quat turn, double size, double squash) {
        Joint egg = Joint.of(at, turn, size, new Pose().squash(squash));
        egg.part(c, slot, look, 0, .36, 0, .8, .34, .52); egg.part(c, slot + 1, look, 0, .36, 0, .52, .34, .8);
        egg.part(c, slot + 2, look, 0, .4, 0, .71, .63, .71); egg.part(c, slot + 3, look, 0, .46, 0, .57, .86, .57); egg.part(c, slot + 4, look, 0, .5, 0, .38, 1, .38);
    }
    /** 4 slots. Half an egg shell with a broken edge: the lower half like a cup, or the cap that was on it, upside down at the same place. */
    static void shell(Canvas c, int slot, Look look, V at, Quat turn, double size, boolean cap) {
        Joint half = Joint.of(at, turn, size, new Pose());
        double wide = cap ? .7 : .82;
        if (cap) { half.part(c, slot, look, 0, .3, 0, .42, .24, .42); half.part(c, slot + 1, look, 0, .18, 0, wide, .24, wide); }
        else { half.part(c, slot, look, 0, .12, 0, .56, .22, .56); half.part(c, slot + 1, look, 0, .28, 0, wide, .3, wide); }
        // Two prisms on edge, one along each axis, give every side a tooth.
        double edge = cap ? .08 : .42, tooth = wide * .52;
        half.bend(new V(0, edge, 0), Quat.axis(V.FORWARD, Math.PI / 4)).part(c, slot + 2, look, 0, 0, 0, tooth, tooth, wide * .98);
        half.bend(new V(0, edge, 0), Quat.axis(SIDE, Math.PI / 4)).part(c, slot + 3, look, 0, 0, 0, wide * .98, tooth, tooth);
    }
}
