package com.customrpg.crown.boss.marshal;

import com.customrpg.crown.boss.BossVfx;
import com.customrpg.crown.boss.Motion;
import com.customrpg.crown.boss.Puppet;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.crown.boss.Motion.pose;
import static com.customrpg.vfx.VfxShapes.*;

/** What the marshal wears, carries and plants. Underneath there is only a grey suit of armour with nobody in it. */
final class MarshalParts {
    /** The three uniforms, in the order in which he puts them on, and all of them at once. */
    static final int DAWN = 0, DEEP = 1, EMBER = 2, ALL = 3;
    static final double SCALE = .66;
    static final int[] RGB = {0x5E86E8, 0xA47FE0, 0xF0653A};
    static final Look[] CLOTH = {Look.block("blue_concrete"), Look.block("purple_concrete"), Look.block("red_concrete")}, WOOL = {Look.block("blue_wool"), Look.block("purple_wool"), Look.block("red_wool")},
            TRIM = {Look.block("gold_block"), Look.block("waxed_copper_block"), Look.block("orange_concrete")};
    static final Look IRON = Look.block("iron_block"), GREY = Look.block("light_gray_concrete"), DARK = Look.block("polished_deepslate"), SHADE = Look.block("gray_concrete"), BLACK = Look.block("black_concrete"),
            WOOD = Look.block("stripped_dark_oak_log[axis=y]"), EYE = Look.block("sea_lantern");
    private static final Blade SWORD = Blade.of("iron_block", "iron_block", "netherite_block", "red_concrete");
    private static final V X = new V(1, 0, 0);

    // ---- poses, on a figure of five blocks

    static final Motion.Pose STANDING = pose(new V(0, 2.05, 0), V.UP, V.FORWARD), BACKWARD = pose(new V(0, 1.98, -.25), new V(0, 1, -.22), V.FORWARD), LEANING = pose(new V(0, 1.8, .3), new V(0, 1, .6), V.FORWARD),
            KNEELING = pose(new V(0, 1.12, -.1), new V(0, 1, .34), V.FORWARD), SUNKEN = pose(new V(0, .88, -.25), new V(0, 1, .22), V.FORWARD);
    static final Motion.Pose SPEAR = pose(new V(-1.05, 2.1, .6), new V(0, 1, .05), V.FORWARD), SPEAR_BACK = pose(new V(-.95, 2.6, -.5), new V(0, -.04, 1), V.UP), SPEAR_OUT = pose(new V(-.45, 2.45, 1.55), new V(0, -.08, 1), V.UP);
    static final Motion.Pose HAMMER = pose(new V(-.95, 2.3, .55), new V(-.2, .8, -.75), X), HAMMER_UP = pose(new V(-.25, 4.4, .1), new V(0, .6, -.85), X), HAMMER_OVER = pose(new V(-.2, 4.1, .9), new V(0, 1, .4), X),
            HAMMER_DOWN = pose(new V(-.1, 1.75, 1.35), new V(0, -.32, 1), X);
    static final Motion.Pose CUTTER = pose(new V(-1.1, 1.9, .5), new V(-.35, -.3, .9), V.UP);
    static final Motion.Pose SHIELD = hand(.8, 2.35, 1), SHIELD_WIDE = hand(1.3, 2.4, .5), LOW = hand(1, 1.75, .2), UP_HIGH = hand(.8, 4.6, .5), DROPPED = pose(new V(-1, 1.2, .9), new V(-.3, -.5, 1), X);

    private MarshalParts() {}
    private static Motion.Pose hand(double x, double y, double z) { return pose(new V(x, y, z), V.UP, V.FORWARD); }
    static Motion.Pose mirrored(Motion.Pose pose) {
        return new Motion.Pose(new V(-pose.at().x(), pose.at().y(), pose.at().z()), new V(-pose.way().x(), pose.way().y(), pose.way().z()), new V(-pose.face().x(), pose.face().y(), pose.face().z()));
    }
    /** A blade held level and swung around him; 0 is in front, positive is his left. */
    static Motion.Pose swung(double degrees) {
        double a = Math.toRadians(degrees);
        return pose(new V(Math.sin(a) * 1.1, 2.4, Math.cos(a)), new V(Math.sin(a), -.1, Math.cos(a)), V.UP);
    }
    static Motion.Pose restOf(int weapon) { return weapon == DAWN ? SPEAR : weapon == DEEP ? HAMMER : CUTTER; }
    static Motion.Pose leftOf(int weapon) { return weapon == DAWN ? SHIELD : weapon == DEEP ? LOW : mirrored(CUTTER); }

    /** Everything about him that changes. The fight writes, the picture reads. */
    static final class Kit {
        final Motion spine, right, left;
        int uniform = DAWN, weapon = DAWN;
        /** The uniform has fallen off him. */
        boolean bare = true, armed;
        double nod, dissolve = 1, walked;
        private double hanging;
        Kit(java.util.function.LongSupplier clock) {
            spine = new Motion(clock, STANDING);
            right = new Motion(clock, SPEAR);
            left = new Motion(clock, LOW);
        }
        /** Which uniform a part of him wears: one, or a patchwork of all three. */
        int cloth(int part) { return uniform == ALL ? part % 3 : uniform; }
    }

    /** Slots 0 to 25. With a helmet he looks like somebody, without one everybody sees what he is. */
    static void body(Canvas c, Puppet.Stance stance, Kit kit, boolean helmet, double nod) {
        var p = new Puppet(c, SCALE, stance);
        boolean bare = kit.bare;
        Look coat = bare ? GREY : CLOTH[kit.cloth(0)], sleeve = bare ? SHADE : CLOTH[kit.cloth(1)], trousers = bare ? SHADE : CLOTH[kit.cloth(2)];
        p.body(0, new Puppet.Suit(trousers, DARK, BLACK, bare ? DARK : TRIM[kit.cloth(0)], bare ? BLACK : coat, coat, IRON, sleeve, IRON));
        if (!bare) {
            p.part(15, TRIM[kit.cloth(1)], p.spine(1.14).add(p.front.mul(.4)), new V(.16, .8, .16), p.turn);
            for (int i = 0; i < 2; i++) {
                double hand = i == 0 ? 1 : -1;
                p.part(16 + i, TRIM[kit.cloth(i + 1)], p.shoulder(hand).add(p.side.mul(.3 * hand)).add(p.up.mul(.02)), new V(.2, .3, .95), p.tilt(hand));
                p.part(18 + i, CLOTH[kit.cloth(i * 2)], p.hips.sub(p.up.mul(.4)).add(p.front.mul(i == 0 ? .38 : -.4)), new V(.95, .95, .08), p.turn.mul(Quat.axis(X, (i == 0 ? -.12 : .16) + .1 * Math.sin(stance.stride()))));
            }
        } else {
            // Ribs, and daylight between them.
            for (int i = 0; i < 2; i++) p.part(15 + i, BLACK, p.spine(1 + i * .28).add(p.front.mul(.42)), new V(.9, .12, .06), p.turn);
        }
        V neck = p.spine(1.62);
        p.part(20, BLACK, neck, new V(.62, .16, .6), p.turn);
        if (helmet) helm(p, 21, p.spine(2.1 + stance.breath()), p.turn.mul(Quat.axis(X, .06 + nod * .7)), bare ? GREY : CLOTH[kit.cloth(1)]);
    }
    /** 5 slots. */
    static void helm(Puppet p, int slot, V at, Quat turn, Look plume) {
        p.part(slot, IRON, at, new V(.82, .84, .84), turn);
        p.part(slot + 1, BLACK, at.add(turn.rotate(new V(0, .06, .4))), new V(.66, .14, .08), turn);
        p.part(slot + 2, DARK, at.add(turn.rotate(new V(0, -.2, .42))), new V(.12, .5, .08), turn);
        p.part(slot + 3, DARK, at.add(turn.rotate(new V(0, -.4, 0))), new V(.94, .14, .94), turn);
        p.part(slot + 4, plume, at.add(turn.rotate(new V(0, .62, -.16))), new V(.16, .56, 1.15), turn);
    }
    /** 10 slots at most. What he holds, in his own size. */
    static void weapon(Canvas c, int slot, int weapon, int shield, Motion.Pose right, Motion.Pose left, double size) {
        double s = SCALE * size;
        if (s < .05) return;
        V hand = right.at().mul(SCALE), way = right.way();
        switch (weapon) {
            case DAWN -> {
                column(c, slot, WOOD, hand.sub(way.mul(2.2 * s)), way, 5.6 * s, .13 * s, 0);
                c.model(slot + 1, IRON, hand.add(way.mul(3.7 * s)), new V(.34, .95, .09).mul(s), orient(way, right.face()));
                c.model(slot + 2, TRIM[DAWN], hand.add(way.mul(3.15 * s)), new V(.3, .16, .3).mul(s), orient(way, right.face()));
                V at = left.at().mul(SCALE).add(left.face().mul(.25 * s));
                Quat turn = orient(left.way(), left.face());
                c.model(slot + 3, CLOTH[shield], at, new V(1.5, 2.3, .16).mul(s), turn);
                c.model(slot + 4, IRON, at.add(left.face().mul(.02)), new V(1.66, .18, .2).mul(s), turn);
                c.model(slot + 5, TRIM[shield], at.add(left.face().mul(.12 * s)), new V(.42, .42, .16).mul(s), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            }
            case DEEP -> {
                column(c, slot, WOOD, hand.sub(way.mul(1.1 * s)), way, 4 * s, .18 * s, 0);
                Quat turn = orient(way, right.face().cross(way));
                c.model(slot + 1, DARK, hand.add(way.mul(2.9 * s)), new V(.95, .9, 1.7).mul(s), turn);
                for (int i = -1; i < 2; i += 2) c.model(slot + 2 + (i + 1) / 2, TRIM[DEEP], hand.add(way.mul(2.9 * s)).add(turn.rotate(V.FORWARD).mul(i * .9 * s)), new V(1.1, 1.05, .22).mul(s), turn);
                c.model(slot + 4, CLOTH[DEEP], hand.add(way.mul(2.9 * s)), new V(1, .22, 1.2).mul(s), turn);
            }
            default -> {
                sword(c, slot, SWORD, hand, way, right.face(), 3.4 * s);
                sword(c, slot + 5, SWORD, left.at().mul(SCALE), left.way(), left.face(), 3.4 * s);
            }
        }
    }

    /** The marshal, as long as he fights. */
    static final class Figure extends TrackedEffect {
        private final Kit kit;
        Figure(Anchor anchor, Kit kit) { super(anchor, VfxRuntime.MAX_DURATION, 2); this.kit = kit; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            kit.hanging += (kit.nod - kit.hanging) * .15;
            var right = kit.right.pose();
            var left = kit.left.pose();
            // A hammer is held with both hands.
            V hand = kit.weapon == DEEP && kit.armed ? right.at().sub(right.way().mul(.5)).add(new V(.16, 0, 0)) : left.at();
            body(c, new Puppet.Stance(kit.spine.pose(), right.at(), hand, kit.walked * 2.6, Math.sin(age * .1) * .02, kit.dissolve), kit, true, kit.hanging);
            if (kit.armed) weapon(c, 26, kit.weapon, kit.uniform == ALL ? DAWN : kit.uniform, right, left, 1);
            if (kit.bare && age % 4 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .03), new V(0, 2.2, 0));
        }
    }

    /** A banner that gives orders. Break it. In the second half of the war somebody runs around with it. */
    static final class Banner extends TrackedEffect {
        private final int army;
        private final boolean carried;
        Banner(Anchor anchor, int army, boolean carried) { super(anchor, VfxRuntime.MAX_DURATION, 12); this.army = army; this.carried = carried; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double down = out(span(age, 0, 5)), tip = in(closing) * 1.45, size = 1 - in(span(closing, .7, 1));
            if (size < .05) return;
            V foot = new V(0, carried ? .55 : 2.6 * (1 - down), 0), way = new V(Math.sin(tip), Math.cos(tip), carried ? .12 : 0).unit(), top = foot.add(way.mul(4.1));
            column(c, 0, WOOD, foot, way, 4.3 * size, .14, 0);
            c.model(1, TRIM[army], top, new V(1.5, .12, .14).mul(size), Quat.axis(V.FORWARD, -tip));
            for (int i = 0; i < 3; i++) {
                double wave = Math.sin(age * .22 - i * .8) * (.08 + i * .1);
                c.model(2 + i, i == 1 ? CLOTH[army] : WOOL[army], top.sub(way.mul(.42 + i * .72)).add(new V(0, 0, .1 + wave)), new V(1.36 - (i == 2 ? .3 : 0), .74, .06).mul(size), Quat.axis(V.FORWARD, -tip).mul(Quat.axis(X, Math.cos(age * .22 - i * .8) * .25)));
            }
            c.model(5, IRON, top.add(way.mul(.35)), new V(.2, .5, .08).mul(size), Quat.axis(V.FORWARD, -tip));
            if (closing == 0) BossVfx.beckon(c, 6, foot.add(new V(0, 1, 0)), .95, out(span(age, 8, 18)), age);
            if (carried && closing == 0) soldier(c, 12, new V(0, 0, -.35), age, army);
            if (age == 4) {
                c.sound(Layer.IMPACT, "block.anvil.land", .5f, .7f);
                c.sound(Layer.IMPACT, "item.goat_horn.sound.0", .5f, army == DAWN ? 1.1f : army == DEEP ? .75f : .95f);
                for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, i * .52, .2), .2), new V(0, .1, 0));
            }
            if (closing == 0 && age % 60 == 40) c.sound(Layer.BODY, "entity.ender_dragon.flap", .3f, 1.5f);
        }
    }
    /** 6 slots. Somebody in an empty uniform who runs. */
    static void soldier(Canvas c, int slot, V at, int age, int army) {
        double step = Math.sin(age * .7);
        for (int i = 0; i < 2; i++) c.model(slot + i, DARK, at.add(new V(i == 0 ? .14 : -.14, .38, step * (i == 0 ? .18 : -.18))), new V(.22, .78, .24), Quat.axis(X, step * (i == 0 ? -.5 : .5)));
        c.model(slot + 2, CLOTH[army], at.add(new V(0, 1.1 + Math.abs(step) * .05, 0)), new V(.56, .7, .34), Quat.IDENTITY);
        c.model(slot + 3, IRON, at.add(new V(0, 1.68 + Math.abs(step) * .05, 0)), .46);
        c.model(slot + 4, BLACK, at.add(new V(0, 1.7 + Math.abs(step) * .05, .22)), new V(.36, .1, .06), Quat.IDENTITY);
        c.model(slot + 5, IRON, at.add(new V(0, 1.25, .28)), new V(.5, .16, .5), Quat.IDENTITY);
    }
}
