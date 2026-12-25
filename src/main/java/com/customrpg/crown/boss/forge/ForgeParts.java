package com.customrpg.crown.boss.forge;

import com.customrpg.crown.boss.BossVfx;
import com.customrpg.crown.boss.Motion;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.crown.boss.Motion.pose;
import static com.customrpg.vfx.VfxShapes.*;

/** What the forge is made of: the colossus with its joints, its mace, the troughs, and the faces in the gold. */
final class ForgeParts {
    static final int FIRE = 0xE0661A, SAFE = 0x7BD66A, STEAM = 0xE8F4F8;
    static final Look GOLD = Look.block("gold_block"), RAW = Look.block("raw_gold_block"), MAGMA = Look.block("magma_block"), GLOW = Look.block("shroomlight"), WHITE_HOT = Look.block("ochre_froglight[axis=y]"),
            CRUST = Look.block("blackstone"), PLATE = Look.block("polished_blackstone"), CRACKED = Look.block("cracked_polished_blackstone_bricks"), GILDED = Look.block("gilded_blackstone"),
            BRICK = Look.block("polished_blackstone_bricks"), CORE = Look.block("netherite_block"), BLACK = Look.block("black_concrete"), WATER = Look.block("blue_ice"), HAFT = Look.block("polished_basalt[axis=y]"),
            GREEN = Look.block("verdant_froglight[axis=y]");
    static final V X = new V(1, 0, 0);

    // Local to its feet; the right hand is at negative x. For the mace: where its head is, and the face of the head.
    static final Motion.Pose IDLE = pose(new V(-1.75, 1.75, .75), new V(-.12, -.62, .75), new V(0, .75, .62)), RAISED = pose(new V(-.75, 4.9, -.15), new V(.12, .72, -.68), new V(0, .68, .72)),
            OVER = pose(new V(-.6, 4.5, 1.3), new V(0, .9, .5), new V(0, -.5, .9)), DOWN = pose(new V(-.45, 2, 1.9), new V(.02, -.55, 1), new V(0, -1, -.55)),
            PLANTED = pose(new V(-1.1, 2.5, 1.2), new V(.05, -1, .1), new V(0, .1, 1)), SAGGING = pose(new V(-1.5, 1.2, 1.1), new V(-.7, -.5, .5), new V(0, .5, .8)), LIFTED = pose(new V(-1.2, 5.2, .3), new V(-.15, 1, 0), new V(0, 0, 1));
    static final Motion.Pose HANGING = pose(new V(1.7, 1.75, .5), V.FORWARD, V.UP), UP = pose(new V(1.2, 5.5, .3), V.UP, V.FORWARD), FACE = pose(new V(.45, 4.3, 1.1), V.UP, V.FORWARD),
            HELD = pose(new V(-.3, 2.6, 1.7), V.FORWARD, V.UP), LIMP = pose(new V(1.5, .9, 1), V.FORWARD, V.UP), APART = pose(new V(2.4, 3.4, .7), V.FORWARD, V.UP), CURLED = pose(new V(.5, 2.6, 1.3), V.FORWARD, V.UP),
            CURLED_MACE = pose(new V(-.6, 2.5, 1.3), new V(-.3, -1, .1), new V(0, .1, 1));

    private ForgeParts() {}

    /** Held level at the end of its arm. 0 degrees is in front, -90 at its right. */
    static Motion.Pose swung(double degrees) {
        double a = Math.toRadians(degrees);
        V way = new V(Math.sin(a), -.08, Math.cos(a));
        return pose(way.mul(1.75).add(new V(0, 1.9, 0)), way, new V(Math.cos(a), 0, -Math.sin(a)));
    }

    /**
     * Everything that decides how the colossus stands.
     *
     * @param heat   1 glows, 0 is a black crust; the feet cool first
     * @param white  0 to 1, so hot that the gold turns white
     * @param sink   how far it has gone down on its knees
     * @param lean   degrees it bends forward
     * @param stride the leg that is in front, as an angle
     * @param step   how long its steps are
     * @param left   whether it still has its left arm
     * @param eyes   how far the faces in the metal have their eyes open
     */
    record Rig(double heat, double white, double sink, double lean, double stride, double step, Motion.Pose mace, Motion.Pose hand, boolean left, double eyes) {}

    /** 37 slots. Bones are boxes between joints, so the arms follow whatever the hands do. */
    static void colossus(Canvas c, int slot, V at, double size, Rig rig, int age) {
        if (size < .03) return;
        var draw = new Painter(c, slot, at, size, rig, age);
        double hip = 1.85 - rig.sink * .75;
        V waist = new V(0, hip, 0);
        Quat trunk = Quat.axis(X, Math.toRadians(rig.lean));
        for (int i = 0; i < 2; i++) {
            double side = i * 2 - 1, swing = Math.sin(rig.stride + i * Math.PI) * rig.step, lift = Math.max(0, Math.cos(rig.stride + i * Math.PI)) * rig.step * .5;
            V joint = waist.add(new V(side * .48, -.05, 0)), foot = new V(side * (.6 + rig.sink * .2), .18 + lift, swing * .95 + (i == 0 ? rig.sink * .5 : -rig.sink * .6));
            V knee = joint.lerp(foot, .5).add(new V(side * .06, 0, .22 + rig.sink * .5));
            draw.bone(i, MAGMA, CRUST, joint, knee, .74);
            draw.bone(2 + i, RAW, CRACKED, knee, foot.add(new V(0, .1, -.1)), .64);
            draw.box(4 + i, GOLD, GILDED, foot.add(new V(0, 0, .12)), new V(.8, .36, 1.1), Quat.IDENTITY);
        }
        draw.box(6, MAGMA, CRUST, waist, new V(1.3, .55, .85), Quat.IDENTITY);
        draw.box(7, RAW, CRACKED, waist.add(trunk.rotate(new V(0, .6, 0))), new V(1.25, .8, .9), trunk);
        V chest = waist.add(trunk.rotate(new V(0, 1.45, .04)));
        draw.box(8, MAGMA, PLATE, chest, new V(2.05, 1.15, 1.2), trunk);
        draw.box(9, GOLD, GILDED, chest.add(trunk.rotate(new V(0, .12, .1))), new V(1.75, .8, 1.12), trunk);
        V neck = chest.add(trunk.rotate(new V(0, .72, .18)));
        Quat skull = trunk.mul(Quat.axis(X, Math.toRadians(rig.lean * -.4)));
        draw.box(10, MAGMA, PLATE, neck.add(skull.rotate(new V(0, .4, 0))), new V(.92, .88, .9), skull);
        draw.box(11, GOLD, GILDED, neck.add(skull.rotate(new V(0, .84, .02))), new V(1.06, .18, 1.04), skull);
        for (int i = 0; i < 2; i++) {
            double side = i * 2 - 1;
            draw.plain(12 + i, rig.heat > .15 ? WHITE_HOT : MAGMA, neck.add(skull.rotate(new V(side * .23, .44, .45))), new V(.2, .06 + .12 * Math.max(.1, rig.eyes), .05), skull);
            // Molten gold runs out of its eyes and never reaches the floor.
            double run = .25 + .5 * (age * .02 + i * .4 - Math.floor(age * .02 + i * .4));
            draw.box(14 + i, GLOW, GILDED, neck.add(skull.rotate(new V(side * .23, .36 - run / 2, .47))), new V(.09, run, .05), skull);
        }
        draw.plain(16, BLACK, neck.add(skull.rotate(new V(0, .12, .45))), new V(.4, .07 + .16 * rig.sink + .12 * rig.white, .05), skull);
        for (int i = 0; i < 2; i++) {
            if (i == 1 && !rig.left) { draw.box(17 + i, GLOW, CRACKED, chest.add(trunk.rotate(new V(1.1, .3, 0))), new V(.4, .6, .6), trunk); continue; }
            double side = i * 2 - 1;
            V shoulder = chest.add(trunk.rotate(new V(side * 1.3, .34, 0))), hand = i == 0 ? rig.mace.at() : rig.hand.at();
            double far = hand.sub(shoulder).length(), bend = Math.max(0, 1 - far / 3.1);
            if (far > 3.1) hand = shoulder.lerp(hand, 3.1 / far);
            V elbow = shoulder.lerp(hand, .5).add(new V(side * 1.1, -.35, -.75).mul(bend));
            draw.box(17 + i, GOLD, GILDED, shoulder.add(new V(0, .12, 0)), new V(.98, .86, 1.06), trunk.mul(Quat.axis(V.FORWARD, side * -.2)));
            draw.bone(19 + i, MAGMA, CRUST, shoulder, elbow, .58);
            draw.bone(21 + i, RAW, CRACKED, elbow, hand, .68);
            draw.box(23 + i, GOLD, PLATE, hand, new V(.66, .62, .66), Quat.stand(hand.sub(elbow)));
        }
        mace(draw, 25, rig.mace);
        // Somebody on its chest, and somebody on its belly.
        face(draw, 31, chest.add(trunk.rotate(new V(.3, .06, .67))), trunk.mul(Quat.axis(V.FORWARD, .16)), .8, age);
        face(draw, 34, waist.add(trunk.rotate(new V(-.2, .62, .46))), trunk.mul(Quat.axis(V.FORWARD, -.12)), .62, age + 31);
    }
    /** Keeps the place of the figure and decides, box by box, whether it still glows. */
    private record Painter(Canvas c, int slot, V at, double size, Rig rig, int age) {
        void box(int part, Look hot, Look cold, V place, V scale, Quat turn) {
            double limit = Math.clamp(.88 - place.y() * .16, .08, .9) + jitter(11, part) * .07;
            Look look = rig.heat <= limit ? cold : rig.white > .2 + .7 * noise(12, part) ? part % 2 == 0 ? WHITE_HOT : GLOW : hot;
            plain(part, look, place, scale, turn);
        }
        void plain(int part, Look look, V place, V scale, Quat turn) { c.model(slot + part, look, at.add(place.mul(size)), scale.mul(size), turn); }
        void bone(int part, Look hot, Look cold, V from, V to, double wide) {
            V way = to.sub(from);
            box(part, hot, cold, from.lerp(to, .5), new V(wide, way.length() + wide * .3, wide), Quat.stand(way));
        }
    }
    /** 6 slots. A block of iron on a pole. Nobody else could lift it. */
    private static void mace(Painter draw, int part, Motion.Pose pose) {
        V way = pose.way(), side = pose.face().sub(way.mul(pose.face().dot(way))).unit(), head = pose.at().add(way.mul(2.3));
        Quat turn = Quat.look(side, way);
        draw.plain(part, HAFT, pose.at().add(way.mul(.75)), new V(.22, 3.1, .22), turn);
        draw.box(part + 1, MAGMA, CORE, head, new V(1.02, 1.1, 1.02), turn);
        draw.plain(part + 2, CORE, head.add(way.mul(.52)), new V(1.2, .2, 1.2), turn);
        draw.plain(part + 3, CORE, head.sub(way.mul(.52)), new V(1.2, .2, 1.2), turn);
        draw.plain(part + 4, CORE, head, new V(.3, 1, 1.34), turn);
        draw.plain(part + 5, CORE, head, new V(1.34, 1, .3), turn);
    }
    /** 3 slots. Two eyes and an open mouth; now and then they blink, each in its own time. */
    private static void face(Painter draw, int part, V at, Quat turn, double size, int age) {
        double open = age % 97 < 5 ? .1 : draw.rig.eyes, cry = draw.rig.eyes * (.5 + .3 * Math.sin(age * .05));
        for (int i = 0; i < 2; i++) draw.plain(part + i, BLACK, at.add(turn.rotate(new V((i * 2 - 1) * .24 * size, .14 * size, 0))), new V(.24 * size, (.05 + .2 * open) * size, .05), turn.mul(Quat.axis(V.FORWARD, (i * 2 - 1) * -.25)));
        draw.plain(part + 2, BLACK, at.add(turn.rotate(new V(0, -.26 * size, 0))), new V(.24 * size, (.06 + .4 * cry) * size, .05), turn);
    }
    /** 4 slots. The same face, lying in a puddle and looking up. */
    static void lying(Canvas c, int slot, V at, double angle, double size, double open) {
        Quat turn = Quat.axis(V.UP, angle);
        for (int i = 0; i < 2; i++) c.model(slot + i, BLACK, at.add(turn.rotate(new V((i * 2 - 1) * .34 * size, 0, .22 * size))), new V(.34 * size, .04, (.06 + .24 * open) * size), turn.mul(Quat.axis(V.UP, (i * 2 - 1) * .25)));
        c.model(slot + 2, BLACK, at.sub(turn.rotate(new V(0, 0, .34 * size))), new V(.36 * size, .04, (.1 + .42 * open) * size), turn);
    }

    /** 6 slots. The basin, its water, and a golden arrow when it is full. The long side looks at the middle of the arena. */
    static void trough(Canvas c, int slot, double fill, double ready, int age) {
        c.model(slot, BRICK, new V(0, .45, 0), new V(2.9, .9, 1.5), Quat.IDENTITY);
        c.model(slot + 1, WATER, new V(0, .18 + .78 * fill, 0), new V(2.5, .1, 1.1), Quat.IDENTITY);
        c.model(slot + 2, GILDED, new V(0, .16, 0), new V(3.3, .32, 1.8), Quat.IDENTITY);
        if (ready < .05) return;
        double bob = 2.1 + Math.sin(age * .16) * .14;
        column(c, slot + 3, BossVfx.LIGHT, new V(0, bob, 0), V.UP, .62 * ready, .16 * ready, age * .08);
        for (int i = 0; i < 2; i++) c.beam(slot + 4 + i, BossVfx.GOLD, new V(0, bob - .22, 0), new V((i * 2 - 1) * .34 * ready, bob + .16, 0), .13 * ready);
    }
    /** 7 slots. An arm without an owner. Local +z is where its fingers go. */
    static void arm(Canvas c, int slot, V at, double crawl, double size) {
        double hump = .35 + .3 * Math.abs(Math.sin(crawl));
        V hand = at.add(new V(0, .3, 1 + .25 * Math.cos(crawl * 2)).mul(size)), elbow = at.add(new V(0, .3 + hump * 1.4, 0).mul(size)), end = at.add(new V(0, .3, -1).mul(size));
        c.beam(slot, RAW, hand, elbow, .66 * size);
        c.beam(slot + 1, MAGMA, elbow, end, .58 * size);
        c.model(slot + 2, GOLD, end, new V(.9, .8, .7).mul(size), Quat.axis(X, .3));
        c.model(slot + 3, GOLD, hand.add(new V(0, -.02, .1).mul(size)), new V(.74, .46, .6).mul(size), Quat.IDENTITY);
        for (int i = -1; i < 2; i++) c.beam(slot + 5 + i, GLOW, hand.add(new V(i * .25, .05, .35).mul(size)), hand.add(new V(i * .36, -.24, .85).mul(size)), .18 * size);
    }

    /** One translucent board on the floor, deep along its angle. */
    static void sheet(Canvas c, int slot, double alpha, int rgb, V at, double angle, double wide, double deep) {
        c.model(slot, Look.sheet((int) (Math.clamp(alpha, 0, 1) * 255) << 24 | rgb), at, new V(wide, deep, 1), Quat.axis(V.UP, angle).mul(Quat.axis(X, -Math.PI / 2)));
    }
    /** A flat round plate of three turned boxes. */
    static void plate(Canvas c, int slot, Look look, V at, double radius, double thick, double angle) {
        for (int i = 0; i < 3; i++) c.model(slot + i, look, at.add(new V(0, i * .006, 0)), new V(radius * 1.7, thick, radius * 1.06), Quat.axis(V.UP, angle + i * Math.PI / 3));
    }
    static void steam(Canvas c, V at, int count, double speed) {
        for (int i = 0; i < count; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.CLOUD, new V(jitter(c.seed(), i) * .5, 1, jitter(c.seed(), i + 40) * .5), speed * (.5 + noise(c.seed(), i + 80))), at.add(VfxMath.polar(.9 * noise(c.seed(), i + 120), i * 2.4, 0)));
    }
    static void sparks(Canvas c, V at, int count, double speed) {
        for (int i = 0; i < count; i++) c.point(Layer.IMPACT, i % 3 == 0 ? Paint.of(ParticleKind.LAVA) : Paint.moving(ParticleKind.FLAME, scatter(c.seed(), i).add(new V(0, .6, 0)), speed * (.4 + .6 * noise(c.seed(), i))), at);
    }
}
