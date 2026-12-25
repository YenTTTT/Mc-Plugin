package com.customrpg.crown.boss.arena;

import com.customrpg.crown.boss.Motion;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.crown.boss.Motion.pose;
import static com.customrpg.vfx.VfxShapes.*;

/** What the arena is made of: the great axe, what the crowd throws, and the champion himself when he finally sits down. */
final class ArenaParts {
    static final int EMBER = 0xE8742C;
    static final Look SHAFT = Look.block("stripped_spruce_log[axis=y]"), WRAP = Look.block("red_wool"), HEAD = Look.block("netherite_block"), EDGE = Look.block("iron_block"), GOLD = Look.block("gold_block"),
            BONE = Look.block("bone_block[axis=y]"), SKIN = Look.block("pink_terracotta"), DARK_SKIN = Look.block("terracotta"), BLACK = Look.block("black_concrete"), WHITE = Look.block("quartz_block"),
            LEATHER = Look.block("orange_terracotta"), SAND = Look.block("red_sand"), ROCK = Look.block("smooth_red_sandstone"), TOMATO = Look.block("red_concrete"), LEAF = Look.block("lime_concrete"),
            MELON = Look.block("melon"), HAM = Look.block("brown_terracotta"), DULL = Look.block("red_nether_bricks");
    static final V X = new V(1, 0, 0);

    // Local to his feet: his right hand is at negative x. The face of a pose is where one edge of the blade looks.
    static final Motion.Pose IDLE = pose(new V(-.95, 1.75, .5), new V(.08, .62, -.75), new V(0, .75, .62)),
            RAISED = pose(new V(-.55, 3.5, .1), new V(.1, .85, -.5), new V(0, .5, .85)), OVER = pose(new V(-.4, 3.1, .8), new V(.05, 1, .5), new V(0, -.5, 1)),
            DOWN = pose(new V(-.35, 1.1, 1.3), new V(.05, -.3, 1), new V(0, -1, -.3)), STUCK = pose(new V(-.9, 1.75, 1.2), new V(0, -1, .12), new V(0, .12, 1)),
            DRAG = pose(new V(-1.05, 1.3, -.2), new V(-.2, -.32, -.95), new V(0, .95, -.32)), LEANING = pose(new V(-.7, 1.6, .85), new V(.05, -1, .1), new V(1, 0, 0)),
            SCOLD = pose(new V(-.9, 2.9, .7), new V(0, .75, .65), new V(0, -.65, .75)), POINT = pose(new V(-.7, 2, 1), new V(.05, .12, 1), new V(0, 1, -.12)),
            THROWN = pose(new V(-.9, 2, 1), new V(-.1, .1, 1), new V(0, 1, 0)), ASIDE = pose(new V(-1.15, 1.2, .2), new V(-.75, -.45, .1), new V(0, .1, 1));

    private ArenaParts() {}

    /** The same for his left hand. */
    static Motion.Pose left(Motion.Pose of) { return new Motion.Pose(flip(of.at()), flip(of.way()), flip(of.face())); }
    private static V flip(V v) { return new V(-v.x(), v.y(), v.z()); }
    /** Held level at the end of his arm. 0 degrees is in front of him, -90 at his right. */
    static Motion.Pose swung(double degrees) {
        double a = Math.toRadians(degrees);
        V way = new V(Math.sin(a), 0, Math.cos(a));
        return pose(way.mul(.95).add(new V(0, 1.6, 0)), way, new V(Math.cos(a), 0, -Math.sin(a)));
    }
    /** 8 slots. Taller than the people it is meant for. */
    static void axe(Canvas c, int slot, Motion.Pose pose, double size) {
        if (size < .05) return;
        V way = pose.way(), edge = pose.face().sub(way.mul(pose.face().dot(way))).unit(), hand = pose.at(), top = hand.add(way.mul(1.75 * size));
        Quat turn = Quat.look(edge, way);
        column(c, slot, SHAFT, hand.sub(way.mul(.75 * size)), way, 2.9 * size, .13 * size, 0);
        column(c, slot + 1, WRAP, hand.sub(way.mul(.3 * size)), way, .6 * size, .17 * size, 0);
        c.model(slot + 2, HEAD, top, new V(.2, .5, .5).mul(size), turn);
        column(c, slot + 3, EDGE, top.add(way.mul(.2 * size)), way, .5 * size, .13 * size, Math.PI / 4);
        for (int i = 0; i < 2; i++) {
            double side = i * 2 - 1;
            c.model(slot + 4 + i, HEAD, top.add(edge.mul(side * .42 * size)), new V(.1, .72, .56).mul(size), turn);
            c.model(slot + 6 + i, EDGE, top.add(edge.mul(side * .74 * size)), new V(.07, 1.5, .2).mul(size), turn);
        }
    }
    /** 4 slots: a ham with a bone in it. */
    static void ham(Canvas c, int slot, V at, Quat turn, double size) {
        part(c, slot, HAM, at, turn, size, new V(0, .12, 0), new V(.72, .8, .62));
        part(c, slot + 1, SKIN, at, turn, size, new V(0, .5, 0), new V(.56, .22, .5));
        part(c, slot + 2, BONE, at, turn, size, new V(0, -.55, 0), new V(.15, .62, .15));
        part(c, slot + 3, BONE, at, turn, size, new V(0, -.88, 0), new V(.34, .15, .17));
    }
    private static void part(Canvas c, int slot, Look look, V at, Quat turn, double size, V place, V scale) { c.model(slot, look, at.add(turn.rotate(place.mul(size))), scale.mul(size), turn); }
    /** 4 slots: a heavy throwing spear. The way is where its point looks. */
    static void spear(Canvas c, int slot, V point, V way, double size) {
        V back = way.unit().mul(-1);
        column(c, slot, EDGE, point, back, .5 * size, .12 * size, Math.PI / 4);
        column(c, slot + 1, EDGE, point.add(back.mul(.22 * size)), back, .4 * size, .22 * size, Math.PI / 4);
        column(c, slot + 2, SHAFT, point.add(back.mul(.5 * size)), back, 2.1 * size, .1 * size, 0);
        column(c, slot + 3, WRAP, point.add(back.mul(1.35 * size)), back, .4 * size, .15 * size, 0);
    }

    /** How the champion holds himself. Angles in degrees: a thigh of 0 stands, 90 sits; an arm of 0 hangs, 180 reaches up. */
    record Stance(double hip, double lean, double nod, double thigh, double shin, double right, double left, double spread) {
        static final Stance STANDING = new Stance(1.42, 4, 0, 0, 0, 12, 12, 8), SITTING = new Stance(.3, -14, 4, 84, 80, -38, -38, 24), LAUGHING = new Stance(.3, -26, -24, 84, 80, 34, -38, 18),
                PROUD = new Stance(.3, -8, -10, 84, 80, 172, -38, 10), CROUCHED = new Stance(.95, 30, -20, 58, -52, -40, -40, 14), JUMPING = new Stance(1.5, 6, -18, 14, -30, 168, 168, 22),
                FALLING = new Stance(1.42, 8, -12, 24, -24, 150, 60, 40);
        Stance blend(Stance to, double t) {
            return new Stance(mix(hip, to.hip, t), mix(lean, to.lean, t), mix(nod, to.nod, t), mix(thigh, to.thigh, t), mix(shin, to.shin, t), mix(right, to.right, t), mix(left, to.left, t), mix(spread, to.spread, t));
        }
        private static double mix(double a, double b, double t) { return a + (b - a) * t; }
    }
    /** 24 slots. The champion built from blocks, without his armour. */
    static void champion(Canvas c, int slot, V at, Quat turn, Stance s) {
        V hip = at.add(new V(0, s.hip, 0));
        Quat trunk = turn.mul(Quat.axis(X, Math.toRadians(s.lean))), skull = trunk.mul(Quat.axis(X, Math.toRadians(s.nod)));
        c.model(slot, LEATHER, hip, new V(.92, .4, .56), turn);
        c.model(slot + 1, GOLD, hip.add(trunk.rotate(new V(0, .2, .02))), new V(1, .16, .64), trunk);
        c.model(slot + 2, DARK_SKIN, hip.add(trunk.rotate(new V(0, .52, 0))), new V(.94, .6, .56), trunk);
        c.model(slot + 3, SKIN, hip.add(trunk.rotate(new V(0, 1.02, .02))), new V(1.18, .62, .68), trunk);
        V neck = hip.add(trunk.rotate(new V(0, 1.32, .06)));
        c.model(slot + 4, SKIN, neck.add(skull.rotate(new V(0, .4, .04))), new V(.96, .78, .78), skull);
        c.model(slot + 5, DARK_SKIN, neck.add(skull.rotate(new V(0, .26, .48))), new V(.46, .3, .18), skull);
        for (int i = 0; i < 2; i++) {
            // The second one is his left side.
            double side = i * 2 - 1;
            int n = slot + 6 + i;
            c.model(n, WHITE, neck.add(skull.rotate(new V(side * .3, .24, .5))), new V(.12, .3, .12), skull);
            c.model(n + 2, DARK_SKIN, neck.add(skull.rotate(new V(side * .58, .42, 0))), new V(.14, .46, .36), skull.mul(Quat.axis(V.FORWARD, side * .35)));
            c.model(n + 4, BLACK, neck.add(skull.rotate(new V(side * .26, .52, .42))), new V(.17, s.nod < -20 ? .05 : .13, .04), skull);
            Quat arm = trunk.mul(Quat.axis(V.FORWARD, Math.toRadians(s.spread) * side)).mul(Quat.axis(X, -Math.toRadians(i == 0 ? s.right : s.left)));
            V shoulder = hip.add(trunk.rotate(new V(side * .76, 1.16, 0)));
            c.model(n + 6, SKIN, shoulder.add(arm.rotate(new V(0, -.3, 0))), new V(.42, .74, .44), arm);
            c.model(n + 8, GOLD, shoulder.add(arm.rotate(new V(0, -.72, 0))), new V(.43, .14, .45), arm);
            c.model(n + 10, DARK_SKIN, shoulder.add(arm.rotate(new V(0, -1.02, 0))), new V(.38, .72, .4), arm);
            Quat leg = turn.mul(Quat.axis(V.UP, side * .22)), thigh = leg.mul(Quat.axis(X, -Math.toRadians(s.thigh))), shin = leg.mul(Quat.axis(X, -Math.toRadians(s.shin)));
            V joint = hip.add(turn.rotate(new V(side * .28, -.08, 0))), knee = joint.add(thigh.rotate(new V(0, -.68, 0)));
            c.model(n + 12, GOLD, joint.lerp(knee, .5), new V(.44, .74, .46), thigh);
            c.model(n + 14, LEATHER, knee.add(shin.rotate(new V(0, -.34, 0))), new V(.4, .72, .42), shin);
            c.model(n + 16, DARK_SKIN, knee.add(shin.rotate(new V(0, -.62, .12))), new V(.4, .2, .58), shin);
        }
    }

    /** One translucent board on the floor, deep along its angle. */
    static void sheet(Canvas c, int slot, double alpha, int rgb, V at, double angle, double wide, double deep) {
        c.model(slot, Look.sheet((int) (Math.clamp(alpha, 0, 1) * 255) << 24 | rgb), at, new V(wide, deep, 1), Quat.axis(V.UP, angle).mul(Quat.axis(X, -Math.PI / 2)));
    }
    static void dust(Canvas c, V at, int count, double speed) {
        for (int i = 0; i < count; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, Math.PI * 2 * i / count, .25), speed), at);
    }
}
