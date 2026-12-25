package com.customrpg.races;

import com.customrpg.talents.runtime.TalentRuntime;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * Every people brings the blocks of its pedestal in the first village. What lasts for seconds is small and stays out of
 * the view of the one who wears it: behind the back, above the head or below the waist.
 */
final class RaceVfx {
    private RaceVfx() {}
    private static final V LEFT = new V(1, 0, 0);
    private static final Look GOLD = Look.block("gold_block"), BONE = Look.block("bone_block"), MAGMA = Look.block("magma_block"), GLOW = Look.block("shroomlight");
    private static V side(int side, double x, double y, double z) { return new V(side * x, y, z); }

    // ---- human: a banner that goes where its bearer goes

    private static final Look CLOTH = Look.block("blue_wool"), PATTERN = Look.block("blue_glazed_terracotta"), STAFF = Look.block("stripped_dark_oak_log"), STEEL = Look.block("polished_andesite");

    /** 14 slots. The cloth hangs from a crossbar in three strips and waves from the top down. */
    private static void banner(Canvas c, int slot, V foot, Quat lean, double size, double open, double age) {
        if (size < .03) return;
        column(c, slot, STAFF, foot, lean.rotate(V.UP), 3.05 * size, .1 * size, 0);
        c.model(slot + 1, GOLD, foot.add(lean.rotate(new V(0, 3.14 * size, 0))), .19 * size, lean.mul(Quat.axis(new V(1, 0, 1), .9)));
        c.model(slot + 2, STEEL, foot.add(lean.rotate(new V(0, 2.84 * size, -.04 * size))), new V(1.3, .09, .09).mul(size), lean);
        c.model(slot + 3, Look.block("lantern[hanging=true]"), foot.add(lean.rotate(new V(.74 * size, 2.56 * size, -.04 * size))), .42 * size, lean);
        double tall = .5 * open;
        for (int i = 0; i < 3; i++) {
            V top = new V((i - 1) * .37, 2.81, -.07);
            for (int j = 0; j < 3; j++) {
                double blown = .1 + (.1 + .13 * j) * (1 + Math.sin(age * .24 - j * 1.1 + i * .4)) * open, long_ = j == 2 && i == 1 ? tall * .5 : tall;
                V down = new V(0, -Math.cos(blown), -Math.sin(blown)), middle = top.add(down.mul(long_ / 2));
                if (long_ > .02) c.model(slot + 4 + i * 3 + j, i == 1 ? PATTERN : CLOTH, foot.add(lean.rotate(middle.mul(size))), new V(.37, long_ * 1.02, .05).mul(size), lean.mul(Quat.axis(LEFT, blown)));
                top = top.add(down.mul(long_));
            }
        }
        if (open > .5) c.model(slot + 13, GOLD, foot.add(lean.rotate(new V(0, 2.2, -.2).mul(size))), new V(.24, .24, .12).mul(size), lean.mul(Quat.axis(LEFT, .2)).mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }
    /** The banner comes down out of the sky and stands in the ground behind its bearer. */
    static final class Planted implements Effect {
        static final int HIT = 6, TAKEN = 20;
        @Override public int duration() { return TAKEN + 5; }
        @Override public void frame(int age, Canvas c) {
            double drop = 6 * (1 - in(span(age, 0, HIT))), shiver = age < HIT ? 0 : Math.sin((age - HIT) * 1.9) * .09 * Math.max(0, 1 - (age - HIT) / 9.0), up = in(span(age, TAKEN, TAKEN + 5));
            V foot = new V(0, drop + up * .8, -1.35);
            banner(c, 0, foot, Quat.axis(V.FORWARD, shiver), 1.12 * (1 - up), pop(span(age, HIT, HIT + 7)), age);
            debris(c, 20, STEEL, 6, new V(0, .05, -1.35), .11, .26, age - HIT, age < HIT ? .001 : .2 * (1 - span(age, 14, 22)) + .01);
            if (age == 0) c.sound(Layer.WARNING, "item.trident.throw", .6f, .6f);
            if (age == HIT) {
                wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, -1.35), 18, .16);
                circle(c, Layer.OUTLINE, Paint.dust(0x3F66C9, 1.6f), new V(0, .08, -1.35), V.UP, 1.1, 26, 0);
                c.sound(Layer.IMPACT, "item.trident.hit_ground", 1f, .7f); c.sound(Layer.IMPACT, "block.anvil.land", .25f, .8f); c.sound(Layer.BODY, "block.wool.place", 1f, .7f);
            }
            if (age == HIT + 2) c.sound(Layer.BODY, "block.bell.use", .5f, .8f);
        }
    }
    static final class Banner extends TrackedEffect {
        private static final int LATE = Planted.TAKEN + 3;
        Banner(Anchor anchor, int ticks) { super(anchor, ticks, 9); }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (age < LATE) return;
            double size = .82 * pop(span(age, LATE, LATE + 7)) * (1 - in(closing));
            banner(c, 0, new V(0, .62 + closing * .7, -.36), Quat.axis(LEFT, -.13 + .025 * Math.sin(age * .13)), size, 1, age * 1.25);
            if (age == LATE) c.sound(Layer.BODY, "item.armor.equip_leather", .8f, .8f);
            if (age % 9 == 0) c.point(Layer.DECORATION, Paint.dust(0xE8B84B, .7f), new V(.5 * jitter(c.seed(), age), 2.4, -.7));
        }
    }
    /** Six plates with a golden crest snap shut around somebody in trouble. */
    static final class Crest extends TrackedEffect {
        private static final int SHUT = 4;
        Crest(Anchor anchor) { super(anchor, 24, 7); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double reach = 2.4 - 1.3 * in(span(age, 0, SHUT)) + .9 * closing, ring = Math.max(0, 1 - Math.abs(age - SHUT) / 5.0), size = (1 - in(closing)) * out(span(age, 0, 3));
            if (size < .03) return;
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + Math.PI / 6;
                Quat face = Quat.look(VfxMath.polar(1, a, 0));
                c.model(i * 2, STEEL, VfxMath.polar(reach, a, .82), new V(1.08, 1.2, .1).mul(size), face);
                c.model(i * 2 + 1, ring > .4 ? GLOW : GOLD, VfxMath.polar(reach + .03, a, .86), new V(.36, .36, .14).mul(size), face.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            }
            if (age == SHUT) {
                circle(c, Layer.IMPACT, Paint.dust(0xE8B84B, 1.5f), new V(0, .1, 0), V.UP, 1.5, 30, 0);
                c.sound(Layer.IMPACT, "item.shield.block", 1f, .7f); c.sound(Layer.IMPACT, "block.bell.use", .7f, 1.1f);
            }
        }
    }

    // ---- elf: wind one can see

    private static final Look WIND = Look.block("white_stained_glass"), GREEN_WIND = Look.block("lime_stained_glass"), LEAVES = Look.block("azalea_leaves"), BLOSSOM = Look.block("flowering_azalea_leaves");
    private static final int LEAF = 0x8DBF4D;

    /** One slot per step. A flat band of air that stands upright along its way. */
    private static void ribbon(Canvas c, int slot, Look look, List<V> points, double tall) {
        for (int i = 1; i < points.size(); i++) {
            V from = points.get(i - 1), to = points.get(i), way = to.sub(from);
            double thick = tall * Math.sin(Math.PI * (i - .5) / (points.size() - 1));
            if (way.length() > .01 && thick > .01) c.model(slot + i - 1, look, from.lerp(to, .5), new V(.025, thick, way.length() * 1.06), Quat.look(way));
        }
    }
    /** Two bands of wind wound around the legs, with leaves drifting against them. */
    static final class Breeze extends TrackedEffect {
        Breeze(Anchor anchor, int ticks) { super(anchor, ticks, 8); }
        @Override public int sampleBudget() { return 80; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double wide = 1 + 2.6 * (1 - out(span(age, 0, 10))) + 2 * closing, thick = .36 * out(span(age, 0, 4)) * (1 - closing);
            for (int band = 0; band < 2; band++) {
                double turn = age * .38 + band * Math.PI;
                ribbon(c, band * 5, band == 0 ? WIND : GREEN_WIND, VfxMath.curve(t -> VfxMath.polar((.66 + .26 * t) * wide, turn - t * 3.2, .12 + t * 1.05), 6), thick);
            }
            for (int i = 0; i < 6; i++) {
                double a = -age * (.17 + .02 * i) + i * 1.7, size = (.17 + .06 * noise(c.seed(), i)) * (1 - closing) * out(span(age, 3, 9));
                if (size > .01) c.model(10 + i, i % 2 == 0 ? LEAVES : BLOSSOM, VfxMath.polar(1.02 * wide, a, .2 + .19 * i + .1 * Math.sin(age * .2 + i)), size, Quat.axis(new V(1, .6, .3), age * .25 + i));
            }
            if (age < 10) gather(c, Layer.OUTLINE, 0xDFF5D0, new V(0, .6, 0), 2.6, 5, age, 8);
            if (age % 4 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.LEAF, LEAF), VfxMath.polar(.8, age * .5, .9));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.breeze.inhale", .9f, 1.2f); c.sound(Layer.BODY, "block.azalea_leaves.place", 1f, .8f); }
            if (age == 9) c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .5f, 1.5f);
        }
    }
    /** Leaves that turn around an arrow like a thread around a screw. */
    static final class LeafTrail extends TrackedEffect {
        LeafTrail(Anchor anchor) { super(anchor, 44, 4); }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = (1 - closing) * out(span(age, 0, 3));
            ribbon(c, 0, GREEN_WIND, VfxMath.curve(t -> VfxMath.polar(1, 0, 0).mul(-.1 - 2.3 * t).add(new V(Math.cos(age * 1.1 - t * 7) * (.1 + .24 * t), Math.sin(age * 1.1 - t * 7) * (.1 + .24 * t), 0)), 7), .34 * size);
            for (int i = 0; i < 4; i++) {
                double a = age * 1.1 - i * 1.5 + 1.6, r = .16 + .07 * i;
                if (size > .05) c.model(10 + i, i == 1 ? BLOSSOM : LEAVES, new V(Math.cos(a) * r, Math.sin(a) * r, -.25 - i * .5), (.3 - .04 * i) * size, Quat.axis(new V(1, .3, .6), age * .7 + i));
            }
            c.point(Layer.OUTLINE, Paint.of(ParticleKind.LEAF, LEAF), new V(0, 0, -.6));
            if (age == 0) c.sound(Layer.BODY, "entity.breeze.shoot", .35f, 1.7f);
        }
    }

    // ---- orc: a mouth larger than its owner

    private static final Look HIDE = Look.block("red_sandstone"), HIDE_DARK = Look.block("smooth_red_sandstone");

    /** A skull of sandstone and bone rises behind the head, tears its jaws apart and roars. */
    static final class Roar extends TrackedEffect {
        static final int ROAR = 9;
        Roar(Anchor anchor) { super(anchor, 32, 7); }
        @Override public double extent() { return 14; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = 1.2 * pop(span(age, 0, 6)) * (1 - in(closing));
            if (size < .03) return;
            double gape = age < ROAR - 4 ? .12 : age < ROAR ? .12 * (1 - span(age, ROAR - 4, ROAR)) : (out(span(age, ROAR, ROAR + 3)) + .07 * Math.sin(age * 2.3)) * (1 - span(age, 22, 26));
            double rear = age < ROAR ? .28 * smooth(span(age, 3, ROAR - 1)) : .28 * (1 - out(span(age, ROAR, ROAR + 3))) - .1;
            V hinge = new V(0, 3.15 - .5 * (1 - span(age, 0, 5)), -1 - rear * .8);
            Quat head = Quat.axis(LEFT, -rear), upper = head.mul(Quat.axis(LEFT, -gape * .5)), lower = head.mul(Quat.axis(LEFT, gape * .62));
            part(c, 0, HIDE, hinge, upper, size, new V(0, .46, .42), new V(1.3, .72, 1.0));
            part(c, 1, HIDE_DARK, hinge, upper, size, new V(0, .3, 1.16), new V(1.02, .44, .78));
            for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 2 : 8;
                // A heavy brow, drawn down over a small hot eye, makes it angry.
                piece(c, k, BONE, hinge, upper, size, side(s, .36, .8, .86), new V(.66, .18, .3), Quat.axis(V.FORWARD, s * .42));
                part(c, k + 1, GLOW, hinge, upper, size, side(s, .36, .6, .94), new V(.2, .15, .1));
                piece(c, k + 2, BONE, hinge, upper, size, side(s, .86, .86, .12), new V(.2, .72, .2), Quat.axis(V.FORWARD, -s * .9));
                part(c, k + 3, BONE, hinge, upper, size, side(s, .36, .0, 1.4), new V(.13, .3, .13));
                part(c, k + 4, BONE, hinge, upper, size, side(s, .42, .04, .95), new V(.11, .2, .11));
                piece(c, k + 5, BONE, hinge, lower, size, side(s, .5, .3, 1.46), new V(.22, .78, .22), Quat.axis(V.FORWARD, -s * .2).mul(Quat.axis(LEFT, .18)));
            }
            part(c, 14, HIDE, hinge, lower, size, new V(0, -.14, .72), new V(1.12, .28, 1.35));
            part(c, 15, HIDE_DARK, hinge, lower, size, new V(0, -.18, 1.38), new V(.86, .34, .3));
            for (int i = 0; i < 2; i++) part(c, 16 + i, BONE, hinge, lower, size, new V(i == 0 ? -.18 : .18, .06, 1.44), new V(.12, .18, .12));
            if (age == 0) c.sound(Layer.WARNING, "entity.polar_bear.warning", .7f, .55f);
            if (age == ROAR) {
                c.sound(Layer.IMPACT, "entity.ravager.roar", 1f, .65f); c.sound(Layer.IMPACT, "entity.polar_bear.warning", 1f, .5f); c.sound(Layer.BODY, "item.goat_horn.sound.7", .35f, .8f);
            }
            // The roar itself: rings that leave the mouth and widen.
            if (age >= ROAR && age < ROAR + 12) for (int wave = 0; wave < 3; wave++) {
                double t = span(age, ROAR + wave * 3, ROAR + 5 + wave * 3);
                if (t > 0 && t < 1) circle(c, Layer.OUTLINE, Paint.dust(0xE8742C, 1.5f), new V(0, 3, .9 + 3.4 * t), V.FORWARD, .5 + 1.5 * t, 16, wave);
            }
        }
        private static void part(Canvas c, int slot, Look look, V hinge, Quat turn, double size, V at, V scale) { piece(c, slot, look, hinge, turn, size, at, scale, Quat.IDENTITY); }
        private static void piece(Canvas c, int slot, Look look, V hinge, Quat turn, double size, V at, V scale, Quat own) {
            c.model(slot, look, hinge.add(turn.rotate(at.mul(size))), scale.mul(size), turn.mul(own));
        }
    }
    /** Where the roar passes, tusks break out of the ground and sink again. The outer ring is the reach of it. */
    static final class Tusks implements Effect {
        private final double radius;
        Tusks(double radius) { this.radius = radius; }
        @Override public int duration() { return 24; }
        @Override public void frame(int age, Canvas c) {
            int slot = 0;
            for (int ring = 0; ring < 2; ring++) {
                int count = ring == 0 ? 6 : 10, start = ring * 4;
                double reach = radius * (ring == 0 ? .5 : .96), grow = pop(span(age, start, start + 4)) * (1 - in(span(age, start + 9, start + 16)));
                for (int i = 0; i < count; i++, slot += 2) {
                    double a = (i + ring * .5) * Math.PI * 2 / count + .12 * jitter(c.seed(), i + ring * 20), long_ = (.95 + .45 * noise(c.seed(), i + ring * 30)) * (ring == 0 ? .8 : 1.1) * grow;
                    if (long_ < .03) continue;
                    V foot = VfxMath.polar(reach, a, -.06), way = VfxMath.polar(.45, a, 1).unit(), elbow = foot.add(way.mul(long_ * .6));
                    column(c, slot, BONE, foot, way, long_ * .65, .27, i);
                    column(c, slot + 1, BONE, elbow, VfxMath.polar(-.25, a, 1), long_ * .55, .15, i);
                }
                if (age == start) circle(c, Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "red_sandstone"), new V(0, .15, 0), V.UP, reach, ring == 0 ? 18 : 34, 0);
            }
            if (age == 0) { wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 26, .38); c.sound(Layer.BODY, "block.bone_block.break", 1f, .6f); }
            if (age == 4) c.sound(Layer.BODY, "entity.evoker_fangs.attack", .5f, .6f);
        }
    }
    /** Hot shoulders while the rage lasts. */
    static final class Embers extends TrackedEffect {
        Embers(Anchor anchor, int ticks) { super(anchor, ticks, 8); }
        @Override public int sampleBudget() { return 40; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = out(span(age, Roar.ROAR, Roar.ROAR + 5)) * (1 - closing);
            if (size < .03) return;
            for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 0 : 3;
                c.model(k, MAGMA, side(s, .4, 1.45, -.06), (.22 + .03 * Math.sin(age * .5 + s)) * size, Quat.axis(new V(1, 0, 1), .5));
                column(c, k + 1, BONE, side(s, .42, 1.5, -.06), side(s, .8, 1, -.15), .42 * size, .1, 0);
                column(c, k + 2, BONE, side(s, .36, 1.5, -.16), side(s, .25, 1, -.4), .34 * size, .08, 0);
                if ((age + s) % 5 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SMALL_FLAME, V.UP, .02), side(s, .42, 1.62, -.1));
            }
        }
    }

    // ---- dwarf: walls that walk along

    private static final Look SLATE = Look.block("polished_deepslate"), COPPER = Look.block("waxed_cut_copper"), BOSS = Look.block("waxed_chiseled_copper");

    /** Four slabs out of the mountain. Directions are those of the world, so they do not swing with the bearer's head. */
    static final class Slabs extends TrackedEffect {
        private double blow = Double.NaN;
        private int struck = -1, at = -100;
        Slabs(Anchor anchor, int ticks) { super(anchor, ticks, 10); }
        /** Something hit from this angle: the slab that faces it takes the blow. */
        void strike(double angle) { blow = angle; }
        @Override public int sampleBudget() { return 90; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double turn = age * .03;
            if (!Double.isNaN(blow)) { struck = Math.floorMod((int) Math.round((blow - turn) / (Math.PI / 2)), 4); at = age; blow = Double.NaN; }
            for (int i = 0; i < 4; i++) {
                double rise = pop(span(age, i * 2, i * 2 + 7)), a = turn + i * Math.PI / 2, hit = i == struck ? Math.max(0, 1 - (age - at) / 9.0) : 0;
                double up = -1.4 + 2.06 * rise - 1.9 * in(closing);
                if (up < -1) continue;
                V middle = VfxMath.polar(1.34 - .22 * hit * Math.cos((age - at) * 1.3), a, up);
                Quat face = Quat.look(VfxMath.polar(1, a, 0)).mul(Quat.axis(LEFT, .16 * hit * Math.sin((age - at) * 1.6)));
                c.model(i * 4, SLATE, middle, new V(1.0, 1.2, .17), face);
                for (int edge = -1; edge <= 1; edge += 2) c.model(i * 4 + (edge < 0 ? 1 : 2), COPPER, middle.add(face.rotate(new V(0, edge * .56, 0))), new V(1.1, .12, .23), face);
                c.model(i * 4 + 3, hit > .55 ? GLOW : BOSS, middle.add(face.rotate(new V(0, 0, .04))), new V(.38, .38, .2), face.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
                if (age == i * 2 + 1) { for (int k = 0; k < 8; k++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "deepslate"), VfxMath.polar(1.2 + .3 * noise(c.seed(), k), a + .4 * jitter(c.seed(), k + 9), .15)); c.sound(Layer.IMPACT, "block.deepslate.break", .9f, .6f + .08f * i); }
                if (hit == 1) { for (int k = 0; k < 10; k++) c.point(Layer.IMPACT, Paint.spark(VfxMath.polar(1, a, .2).add(scatter(c.seed() + age, k).mul(.8))), middle.add(VfxMath.polar(.2, a, 0))); c.sound(Layer.IMPACT, "block.anvil.place", .45f, 1.35f); c.sound(Layer.BODY, "block.copper.hit", .9f, .7f); }
            }
            if (age == 8) c.sound(Layer.IMPACT, "block.anvil.land", .3f, .6f);
            if (closing > 0 && closing < .15) c.sound(Layer.BODY, "block.deepslate.place", .9f, .6f);
        }
    }

    // ---- undead: hands that will not let go

    private static final Look GRAVE = Look.block("mud_bricks"), SOUL = Look.block("verdant_froglight"), MIST = Look.block("lime_stained_glass"), DARK = Look.block("black_concrete");

    /** Four arms of bone come out of the ground and hold on. */
    static final class Hands extends TrackedEffect {
        static final int GRIP = 8;
        private final double wide, tall;
        Hands(Anchor anchor, double width, double height, int ticks) { super(anchor, GRIP + ticks + 14, 9); wide = width / 2; tall = Math.clamp(height, .8, 4); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grip = smooth(span(age, 4, GRIP)), sink = in(closing);
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + .6, up = pop(span(age, i, i + 6)) * (1 - sink), shake = grip * Math.sin(age * 1.4 + i * 2) * .05;
                if (up < .03) continue;
                V foot = VfxMath.polar(wide + .75, a, -.05 - sink * .6), wrist = VfxMath.polar(wide + .85 - .55 * grip, a + shake, tall * (.5 + .12 * (i % 2)) * up);
                c.model(i * 6, GRAVE, foot.add(new V(0, .08, 0)), new V(.46, .24, .46).mul(1 - sink), Quat.axis(V.UP, a + .4));
                c.beam(i * 6 + 1, BONE, foot, wrist, .15);
                c.model(i * 6 + 2, BONE, wrist, new V(.27, .22, .27), Quat.axis(V.UP, a));
                for (int f = -1; f <= 1; f++) {
                    V knuckle = wrist.add(VfxMath.polar(.12, a + f * 1.3 + Math.PI, .08)), open = VfxMath.polar(.12, a + f * .9, .34), shut = VfxMath.polar(-.36, a + f * .35, .1);
                    c.beam(i * 6 + 4 + f, BONE, knuckle, knuckle.add(open.lerp(shut, grip)), .075);
                }
                if (age == i) { for (int k = 0; k < 5; k++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "mud"), foot.add(scatter(c.seed(), k + i * 9).mul(.25))); c.sound(Layer.IMPACT, "block.bone_block.break", .7f, .6f + .1f * i); }
            }
            if (age == GRIP) { c.sound(Layer.IMPACT, "entity.skeleton.hurt", .8f, .5f); c.sound(Layer.IMPACT, "entity.wither_skeleton.ambient", .6f, .7f); }
        }
    }
    /** Small grinning souls fly from the victim to the one who called them. Both anchors share one space. */
    static final class Souls extends TrackedEffect {
        private static final int FLIGHT = 11;
        private final Anchor victim; private final double tall; private final int step, count;
        Souls(Anchor self, Anchor victim, double height, int step, int count) {
            super(self, Hands.GRIP + step * count + FLIGHT + 4, 3);
            this.victim = victim; tall = height; this.step = step; this.count = count;
        }
        @Override public double extent() { return 30; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V from = victim.at().sub(anchor.at()).add(new V(0, tall * .6, 0)), to = new V(0, 1.05, 0), away = from.sub(to), across = V.UP.cross(away).unit();
            for (int i = 0; i < count; i++) {
                int t = age - Hands.GRIP - i * step;
                if (t < 0 || t > FLIGHT) continue;
                if (t == 0) c.soundAt(Layer.IMPACT, from, "particle.soul_escape", 1f, .7f + .08f * i);
                double bend = (i % 2 == 0 ? 1 : -1) * (.7 + .5 * noise(c.seed(), i));
                V one = from.add(new V(0, 1.5, 0)).add(across.mul(bend)), two = to.add(away.mul(.35)).add(new V(0, 1.1, 0)).sub(across.mul(bend));
                for (int k = 0; k < 4; k++) {
                    double s = smooth(Math.clamp((t - k * .9) / FLIGHT, 0, 1));
                    V at = VfxMath.bezier(from, one, two, to, s), ahead = VfxMath.bezier(from, one, two, to, Math.min(1, s + .04));
                    int slot = i % 3 * 7 + k;
                    Quat face = Quat.look(ahead.sub(at).length() < 1e-6 ? away.mul(-1) : ahead.sub(at));
                    double size = (k == 0 ? .34 : .24 - .05 * k) * (1 - .5 * span(t, FLIGHT - 2, FLIGHT));
                    c.model(slot, k == 0 ? SOUL : MIST, at, size, face);
                    if (k == 0) for (int eye = -1; eye <= 1; eye++) c.model(i % 3 * 7 + 5 + eye, DARK, at.add(face.rotate(new V(eye * .09, eye == 0 ? -.07 : .05, .16))), eye == 0 ? new V(.13, .06, .04) : new V(.08, .09, .04), face);
                }
                if (t % 2 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SCULK_SOUL), VfxMath.bezier(from, one, two, to, smooth(t / (double) FLIGHT)));
                if (t == FLIGHT) { circle(c, Layer.OUTLINE, Paint.dust(0x9FE07A, 1.2f), to, away, .5, 14, i); c.sound(Layer.BODY, "entity.vex.charge", .25f, 1.5f); }
            }
        }
    }

    // ---- demon: the ground grows horns

    private static final Look NETHER = Look.block("nether_bricks"), HORN = Look.block("red_nether_bricks"), FIRE = Look.block("fire");

    /** Three rings of horns, one after the other from the inside out. */
    static final class Horns implements Effect {
        static final int FIRST = 5, NEXT = 4, RINGS = 3;
        private static final int[] COUNT = {4, 6, 8};
        private static final double[] LEAN = {.62, .16, -.55}, SHARE = {.42, .34, .3}, WIDE = {1, .66, .34};
        private final double radius;
        Horns(double radius) { this.radius = radius; }
        @Override public int duration() { return 42; }
        @Override public int modelBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            if (age < FIRST) {
                circle(c, Layer.WARNING, Paint.dust(age % 2 == 0 ? 0xFF7A1E : 0xB8322A, 1.5f), new V(0, .06, 0), V.UP, radius * (1 - age / (double) FIRST) + .4, 30, age);
                if (age == 0) { c.sound(Layer.WARNING, "block.respawn_anchor.charge", .7f, .6f); c.sound(Layer.WARNING, "entity.blaze.burn", .8f, .6f); }
            }
            int slot = 0;
            for (int ring = 0; ring < RINGS; ring++) {
                int start = FIRST + ring * NEXT;
                double reach = radius * (ring + .78) / RINGS, up = pop(span(age, start, start + 4)), gone = in(span(age, start + 15, start + 25));
                for (int i = 0; i < COUNT[ring]; i++, slot += 3) {
                    double a = (i + ring * .37) * Math.PI * 2 / COUNT[ring] + .1 * jitter(c.seed(), slot), long_ = (1.5 + .5 * ring) * (.85 + .3 * noise(c.seed(), slot)) * up, thick = (.46 + .08 * ring) * Math.min(1, up);
                    if (age < start || long_ < .03 || gone > .97) continue;
                    V at = VfxMath.polar(reach, a, -.12 - gone * long_ * 1.1), face = VfxMath.polar(1, a, 0);
                    // Thick and leaning outward at the root, thin and turned back inward at the tip, as horns are.
                    for (int k = 0; k < 3; k++) {
                        V way = VfxMath.polar(LEAN[k], a, 1).unit(); double part = long_ * SHARE[k];
                        c.model(slot + k, k == 0 ? NETHER : k == 2 && age < start + 11 ? MAGMA : HORN, at.add(way.mul(part * .5)), new V(thick * WIDE[k], part * 1.16, thick * WIDE[k]), orient(way, face));
                        at = at.add(way.mul(part));
                    }
                }
                if (age == start) {
                    circle(c, Layer.IMPACT, Paint.moving(ParticleKind.FLAME, V.UP, .16), new V(0, .2, 0), V.UP, reach, 14 + 10 * ring, 0);
                    circle(c, Layer.BODY, Paint.of(ParticleKind.LAVA), new V(0, .3, 0), V.UP, reach, 4 + 2 * ring, 1);
                    c.sound(Layer.IMPACT, "entity.evoker_fangs.attack", .8f, .9f - .15f * ring); c.sound(Layer.IMPACT, "block.nether_bricks.break", 1f, .7f - .08f * ring);
                }
            }
            for (int i = 0; i < 4; i++) {
                int lit = FIRST + 2 + NEXT * (i % 3);
                double size = pop(span(age, lit, lit + 4)) * (1 - in(span(age, lit + 12, lit + 22))) * (.85 + .2 * Math.sin(age * .5 + i));
                if (size > .05) c.model(56 + i, FIRE, VfxMath.polar(radius * (.3 + .28 * (i % 3)), i * 2.2, size / 2), size, Quat.axis(V.UP, i + age * .05));
            }
            if (age == FIRST + 2 * NEXT) c.sound(Layer.IMPACT, "entity.blaze.shoot", .8f, .5f);
        }
    }

    // ---- angel: wings wide enough for everybody

    private static final Look FEATHER = Look.block("smooth_quartz"), DOWN = Look.block("white_wool");
    private static final int LIGHT = 0xFFE9A8;

    /** Two wings unfold behind the angel, close around the whole group and open again. */
    static final class Shelter extends TrackedEffect {
        static final int CLOSE = 15;
        private static final int FEATHERS = 7;
        private final double radius;
        Shelter(Anchor anchor, double radius) { super(anchor, 42, 10); this.radius = radius; }
        @Override public double extent() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double open = pop(span(age, 0, 9)), shut = smooth(span(age, 9, CLOSE)) * (1 - smooth(span(age, 22, 32))), left = 1 - in(closing);
            for (int s = -1; s <= 1; s += 2) for (int i = 0; i < FEATHERS; i++) {
                double late = pop(span(age, i * .6, i * .6 + 7));
                // Open: hanging from the arch of a wing. Shut: standing in a half circle around the group.
                V bone = side(s, (.2 + .37 * i) * open, 1.45 + .95 * Math.sin(Math.min(i, 5) / 5.0 * 2.2) * open, -.42 - .05 * i), hang = side(s, .12 + .17 * i, -1 + .13 * i, -.12);
                double a = s * (Math.PI - (i + .5) / FEATHERS * Math.PI);
                V stand = VfxMath.polar(radius * .86, a, 3.5), lean = VfxMath.polar(.32, a, -1);
                V root = bone.lerp(stand, shut), way = hang.unit().lerp(lean.unit(), shut).unit();
                double long_ = (1.25 + .12 * i + (3.6 - 1.25 - .12 * i) * shut) * late * left, wide = (.36 + .75 * shut) * left;
                if (long_ < .05 || wide < .02) continue;
                Quat turn = orient(way, shut > .5 ? VfxMath.polar(1, a, 0) : new V(0, .1, -1));
                int slot = (s < 0 ? 0 : 20) + i * 2;
                c.model(slot, i % 2 == 0 ? FEATHER : DOWN, root.add(way.mul(long_ / 2)), new V(wide, long_, .06), turn);
                c.model(slot + 1, GOLD, root.add(way.mul(long_ * .46)), new V(.05 + .05 * shut, long_ * .94, .1), turn);
                if (age == CLOSE) c.point(Layer.IMPACT, Paint.moving(ParticleKind.END_ROD, V.UP, .12), root.add(way.mul(long_)));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.phantom.flap", .9f, .8f); c.sound(Layer.BODY, "block.beacon.activate", .5f, 1.6f); }
            if (age == 9) c.sound(Layer.IMPACT, "entity.ender_dragon.flap", .6f, 1.3f);
            if (age == CLOSE) {
                wave(c, Layer.IMPACT, ParticleKind.END_ROD, new V(0, .3, 0), 24, .22);
                circle(c, Layer.OUTLINE, Paint.dust(LIGHT, 1.8f), new V(0, .1, 0), V.UP, radius, 46, 0);
                c.sound(Layer.IMPACT, "block.beacon.power_select", .8f, 1.5f); c.sound(Layer.BODY, "block.amethyst_block.chime", 1f, 1f);
            }
            if (age > CLOSE && age < 26 && age % 2 == 0) for (int k = 0; k < 4; k++) c.point(Layer.BODY, Paint.dust(LIGHT, 1.1f), VfxMath.polar(radius * .75 * noise(c.seed(), age + k), k * 1.6 + age, .2 + (age - CLOSE) * .2));
        }
    }
    /** A halo and two slow feathers, as long as the protection lasts. */
    static final class Halo extends TrackedEffect {
        Halo(Anchor anchor, int ticks) { super(anchor, ticks, 8); }
        @Override public int sampleBudget() { return 40; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 6, 14)) * (1 - closing);
            if (size < .03) return;
            V center = new V(0, 2.2 + .04 * Math.sin(age * .15) + .5 * closing, -.06);
            ring(c, 0, GOLD, center, new V(0, 1, -.22), .36 * size, 10, .06 * size, age * .04);
            for (int i = 0; i < 2; i++) {
                double t = (age * .02 + i * .5) % 1, a = i * Math.PI + 1.3 + Math.sin(age * .1 + i) * .3;
                double s = swell(t) * size;
                if (s > .05) c.model(12 + i, DOWN, VfxMath.polar(.72, a, 1.5 - 1.3 * t), new V(.1 * s, .3 * s, .02), Quat.axis(new V(.4, 1, .3), Math.sin(age * .16 + i * 2) * 1.2));
            }
        }
    }
    /** On everybody the wings covered. */
    static final class Blessing extends TrackedEffect {
        Blessing(Anchor anchor) { super(anchor, 24, 8); }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = out(span(age, 0, 4)) * (1 - closing);
            if (size > .03) ring(c, 0, GOLD, new V(0, .15 + 1.9 * smooth(span(age, 0, 18)), 0), V.UP, .55 * size, 8, .05, age * .1);
            if (age % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.HEART), VfxMath.polar(.5, age * 1.3, 1 + age * .04));
            if (age < 14) c.point(Layer.OUTLINE, Paint.moving(ParticleKind.END_ROD, V.UP, .05), VfxMath.polar(.5, age * .9, .1 + age * .1));
        }
    }

    // ---- dragonkin: wings with bones in them

    private static final Look WING_BONE = Look.block("polished_blackstone"), SKIN = Look.block("red_nether_bricks"), SKIN_EDGE = Look.block("nether_wart_block");

    /** Arm, forearm, three fingers and the skin between them, on both sides. They beat harder when climbing. */
    static final class Wings extends TrackedEffect {
        static final int BEAT = 7;
        private V before;
        private double climb, stroke;
        Wings(Anchor anchor, int ticks) { super(anchor, ticks, 13); }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (before != null) climb = climb * .8 + .2 * Math.clamp((anchor.at().y() - before.y()) * 4, -.6, 1);
            before = anchor.at();
            double earlier = stroke; stroke += .2 + .16 * Math.max(0, climb);
            double flap = age < BEAT ? 1.05 * out(span(age, 0, BEAT)) : age < BEAT + 4 ? 1.05 - 2 * out(span(age, BEAT, BEAT + 4)) : Math.sin(stroke) * (.34 + .34 * Math.max(0, climb)) - .95 * (1 - span(age, BEAT + 4, BEAT + 9));
            double open = pop(span(age, 0, BEAT)) * (1 - smooth(Math.min(1, closing * 1.6))), size = 1.12 * out(span(age, 0, 3)) * (1 - in(span(closing, .5, 1)));
            if (size < .05) return;
            for (int s = -1; s <= 1; s += 2) {
                int slot = s < 0 ? 0 : 8;
                V shoulder = side(s, .16, 1.34, -.26);
                V arm = way(s, 1.35, .95 + flap * .3, open), fore = way(s, -1.1, .22 + flap * .72, open);
                V elbow = shoulder.add(arm.mul(.82 * size)), wrist = elbow.add(fore.mul(1.0 * size));
                V[] finger = {way(s, -1.35, -.12 + flap * .95, open), way(s, -1.42, -.66 + flap * .8, open), way(s, -1.5, -1.18 + flap * .55, open)};
                double[] long_ = {1.65 * size, 1.5 * size, 1.2 * size};
                c.beam(slot, WING_BONE, shoulder, elbow, .17); c.beam(slot + 1, WING_BONE, elbow, wrist, .13);
                for (int f = 0; f < 3; f++) c.beam(slot + 2 + f, WING_BONE, wrist, wrist.add(finger[f].mul(long_[f])), .085);
                skin(c, slot + 5, SKIN_EDGE, wrist, finger[0].mul(long_[0]), finger[1].mul(long_[1]));
                skin(c, slot + 6, SKIN, wrist, finger[1].mul(long_[1]), finger[2].mul(long_[2]));
                // The last piece reaches from the innermost finger to the body.
                V inner = shoulder.add(new V(0, -.75 * size, -.05)), middle = elbow.lerp(wrist, .4).lerp(inner.lerp(wrist.add(finger[2].mul(long_[2])), .5), .5), across = wrist.sub(shoulder), down = inner.lerp(wrist.add(finger[2].mul(long_[2])), .5).sub(elbow.lerp(wrist, .2));
                if (across.length() > .1 && down.length() > .1) c.model(slot + 7, SKIN, middle, new V(across.length() * .86, down.length() * .95, .05), orient(down.mul(-1), across.cross(down)));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "item.armor.equip_leather", 1f, .5f); c.sound(Layer.BODY, "entity.ender_dragon.growl", .3f, 1.7f); }
            if (age == BEAT) { wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 24, .34); c.sound(Layer.IMPACT, "entity.ender_dragon.flap", 1f, .8f); }
            // The sound belongs to the downstroke.
            if (age > BEAT + 9 && Math.cos(earlier) > 0 != Math.cos(stroke) > 0 && Math.sin(stroke) > 0) c.sound(Layer.BODY, "entity.ender_dragon.flap", .45f, 1.1f);
            if (age % 5 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SMALL_FLAME), side(age % 2 == 0 ? 1 : -1, 1.6, 1.4 + flap, -.6));
        }
        /** A direction in the plane of the wing; folded wings lie along the back. */
        private static V way(int side, double folded, double spread, double open) {
            double a = folded + (spread - folded) * open;
            return new V(side * Math.cos(a), Math.sin(a), -.28 + .1 * open).unit();
        }
        private static void skin(Canvas c, int slot, Look look, V wrist, V one, V two) {
            V middle = one.add(two).mul(.5), across = one.unit().sub(two.unit());
            double wide = across.length() * middle.length() * .62;
            if (wide > .03) c.model(slot, look, wrist.add(middle.mul(.56)), new V(wide, middle.length() * .98, .045), orient(middle, one.cross(two)));
        }
    }
    /** Every blow of a dragonkin in flight leaves a lick of fire. */
    static final class Scorch implements Effect {
        @Override public int duration() { return 10; }
        @Override public int sampleBudget() { return 40; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 3; i++) {
                double size = (.95 - .18 * i) * swell(span(age, i * .7, 10));
                if (size > .05) c.model(i, FIRE, VfxMath.polar(.34, i * 2.1 + noise(c.seed(), i) * 2, .35 + .3 * i + size / 2 + age * .03), size, Quat.axis(V.UP, i * 1.3 + age * .2));
            }
            if (age == 0) { burst(c, Layer.OUTLINE, ParticleKind.FLAME, new V(0, 1, 0), 7, .1); c.sound(Layer.BODY, "entity.blaze.hurt", .25f, 1.6f); }
        }
    }

    // ---- beastkin: for one leap the beast is there

    private static final Look FUR = Look.block("stripped_jungle_log"), MANE = Look.block("hay_block"), MUZZLE = Look.block("stripped_birch_wood");

    static final class Pounce extends TrackedEffect {
        Pounce(Anchor anchor) { super(anchor, 20, 6); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = 1.1 * pop(span(age, 0, 4)) * (1 - in(closing)), reach = out(span(age, 2, 8)) - 1.3 * in(span(age, 9, 14)), bite = age < 8 ? .5 * out(span(age, 2, 6)) : .5 * (1 - in(span(age, 8, 12)));
            if (size < .03) return;
            V skull = new V(0, 2.5, .1);
            Quat nod = Quat.axis(LEFT, -.2 + .45 * span(age, 4, 14));
            put(c, 0, FUR, skull, nod, size, new V(0, 0, 0), new V(.74, .62, .62));
            put(c, 1, MUZZLE, skull, nod, size, new V(0, -.1, .46), new V(.42, .26, .4));
            put(c, 2, DARK, skull, nod, size, new V(0, .02, .67), new V(.18, .12, .06));
            put(c, 3, MUZZLE, skull, nod.mul(Quat.axis(LEFT, bite)), size, new V(0, -.31, .36), new V(.34, .1, .44));
            for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 4 : 11;
                put(c, k, GLOW, skull, nod, size, side(s, .21, .11, .31), new V(.14, .1, .05));
                put(c, k + 1, FUR, skull, nod, size, side(s, .27, .4, -.02), new V(.2, .22, .12));
                put(c, k + 2, BONE, skull, nod, size, side(s, .13, -.3, .58), new V(.07, .2, .07));
                // Fore paws left and right of the jumper, claws out.
                V paw = side(s, .72, 1.02 + .18 * reach, .3 + .75 * reach);
                Quat push = Quat.axis(LEFT, .35 - .7 * reach);
                put(c, k + 3, FUR, paw, push, size, V.ZERO, new V(.3, .3, .62));
                for (int i = -1; i <= 1; i++) put(c, k + 5 + i, BONE, paw, push.mul(Quat.axis(LEFT, .5)), size, new V(i * .1, .03, .46), new V(.06, .06, .3));
            }
            put(c, 18, MANE, skull, nod, size, new V(0, .02, -.36), new V(.94, .94, .3));
            put(c, 19, MANE, skull, nod.mul(Quat.axis(V.FORWARD, Math.PI / 4)), size, new V(0, .02, -.5), new V(.62, .62, .2));
            for (int i = 0; i < 9; i++) {
                double a = i * Math.PI * 2 / 9;
                put(c, 20 + i, MANE, skull, nod.mul(Quat.axis(V.FORWARD, a)), size, new V(0, .5 + .05 * Math.sin(age + i), -.14), new V(.36, .36, .34));
            }
            if (age < 12) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "hay_block"), new V(.5 * jitter(c.seed(), age * 3 + i), .6 + noise(c.seed(), age + i), -.6));
            if (age == 0) { wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 14, .2); c.sound(Layer.IMPACT, "entity.ravager.attack", .7f, 1.3f); c.sound(Layer.BODY, "entity.goat.long_jump", 1f, .7f); }
            if (age == 3) c.sound(Layer.IMPACT, "entity.polar_bear.warning", .8f, 1.2f);
        }
        private static void put(Canvas c, int slot, Look look, V center, Quat turn, double size, V at, V scale) { c.model(slot, look, center.add(turn.rotate(at.mul(size))), scale.mul(size), turn); }
    }
    /** Claws on both hands until the first hit. */
    static final class Claws extends TrackedEffect {
        Claws(Anchor anchor, int ticks) { super(anchor, ticks, 5); }
        @Override public int sampleBudget() { return 20; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 12, 17)) * (1 - closing);
            if (size < .03) return;
            for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 3; i++)
                column(c, (s < 0 ? 0 : 3) + i, BONE, side(s, .38 + .06 * i, .78, .12), side(s, .1 * (i - 1), -.45, 1), .36 * size, .055, 0);
        }
    }
    /** Three furrows through the body. Shown at the victim's feet, facing away from the attacker. */
    static final class Rend implements Effect {
        private static final Look WOUND = Look.block("red_stained_glass");
        @Override public int duration() { return 16; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 3; i++) {
                double run = out(span(age, i, i + 4)), thin = 1 - in(span(age, 6 + i, 15));
                if (run <= 0 || thin < .03) continue;
                List<V> cut = new ArrayList<>();
                for (int k = 0; k <= 4; k++) {
                    double t = run * k / 4;
                    cut.add(new V(.95 - 1.75 * t + (i - 1) * .34, 2.05 - 1.75 * t + (i - 1) * .2, -.55 - .34 * Math.sin(Math.PI * t)));
                }
                for (int k = 0; k < 4; k++) {
                    double w = Math.sin(Math.PI * (k + .7) / 4.6) * thin;
                    c.beam(i * 8 + k, BONE, cut.get(k), cut.get(k + 1), .09 * w + .005); c.beam(i * 8 + 4 + k, WOUND, cut.get(k), cut.get(k + 1), .22 * w + .005);
                }
                if (age == i) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", .7f, .7f + .12f * i); for (int k = 0; k < 4; k++) c.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), cut.get(k)); }
            }
            if (age == 2) { burst(c, Layer.IMPACT, ParticleKind.DAMAGE, new V(0, 1.1, -.4), 9, .2); c.sound(Layer.IMPACT, "entity.player.attack.crit", 1f, .7f); c.sound(Layer.BODY, "entity.wolf.growl", .7f, .8f); }
        }
    }

    // ---- dark elf: a curtain falls, and the stage is empty

    private static final Look VIOLET = Look.block("purpur_block"), AMETHYST = Look.block("amethyst_block"), VEIL = Look.block("purple_stained_glass");

    static final class Curtain implements Effect {
        static final int GONE = 8;
        private static final int STRIPS = 14;
        @Override public int duration() { return 30; }
        @Override public void frame(int age, Canvas c) {
            double lift = in(span(age, GONE + 4, GONE + 14));
            for (int i = 0; i < STRIPS; i++) {
                double fall = in(span(age, i % 3, 5 + i % 3)), a = i * Math.PI * 2 / STRIPS + .05 * jitter(c.seed(), i), sway = .04 * Math.sin(age * .5 + i);
                double bottom = 4.6 * (1 - fall) + 3.1 * lift, long_ = (2.75 + .35 * noise(c.seed(), i)) * out(span(age, 0, 3)) * (1 - lift);
                if (long_ < .05) continue;
                // Pointed strips: the shard below hangs out of the cloth above.
                V foot = VfxMath.polar(1.12 + sway, a, bottom + .25), face = VfxMath.polar(1, a, 0);
                c.model(i * 2, i % 3 == 0 ? VIOLET : VEIL, foot.add(new V(0, long_ / 2, 0)), new V(.5, long_, .07), Quat.look(face));
                c.model(i * 2 + 1, AMETHYST, foot, new V(.26, .26, .09), Quat.look(face).mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            }
            if (age == GONE) {
                burst(c, Layer.IMPACT, ParticleKind.WITCH, new V(0, 1, 0), 16, .12); wave(c, Layer.BODY, ParticleKind.ASH, new V(0, .1, 0), 16, .1);
                c.sound(Layer.IMPACT, "entity.illusioner.mirror_move", .9f, .7f); c.sound(Layer.BODY, "block.amethyst_block.break", 1f, .6f);
            }
            debris(c, 40, AMETHYST, 7, new V(0, 1.4, 0), .12, .16, age - GONE, age < GONE ? .001 : .17 * (1 - span(age, 18, 29)) + .005);
            c.model(50, Look.sheet(0x88200A33), new V(0, .03, 0), 2.6 * out(span(age, 2, 8)) * (1 - in(span(age, 18, 29))) + .01, flat(.4));
            if (age == 0) c.sound(Layer.WARNING, "block.amethyst_cluster.place", 1f, .5f);
        }
    }
    /** Three shards at knee height: seen again, but still hard to hit. */
    static final class Shards extends TrackedEffect {
        Shards(Anchor anchor, int ticks) { super(anchor, ticks, 6); }
        @Override public int sampleBudget() { return 30; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 0, 6)) * (1 - closing);
            if (size > .03) for (int i = 0; i < 3; i++) {
                double a = age * .11 + i * Math.PI * 2 / 3;
                crystal(c, i * 2, i == 0 ? VIOLET : AMETHYST, VfxMath.polar(.82 + .6 * closing, a, .28 + .1 * Math.sin(age * .17 + i)), VfxMath.polar(.25, a + 1.2, 1), .5 * size, .15 * size, age * .1);
            }
            if (age % 6 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.WITCH), VfxMath.polar(.8, age * .11, .5));
        }
    }
    /** Two long blades cross in the victim's chest and break. Facing away from the attacker. */
    static final class Ambush implements Effect {
        private static final Blade BLADE = Blade.of("amethyst_block", "purple_stained_glass", "purpur_block", "obsidian");
        private static final int MEET = 4;
        @Override public int duration() { return 20; }
        @Override public void frame(int age, Canvas c) {
            double in = in(span(age, 0, MEET)), gone = in(span(age, 9, 15));
            for (int s = -1; s <= 1; s += 2) {
                V way = side(s, -.62, -.78, .25).unit(), grip = side(s, 1.05, 2.5, -.9).sub(way.mul(2.4 * (1 - in)));
                sword(c, s < 0 ? 0 : 5, BLADE, grip, way, new V(0, .3, -1), 2.5 * (1 - gone) * out(span(age, 0, 2)));
            }
            if (age >= MEET) debris(c, 12, AMETHYST, 9, new V(0, 1.2, -.3), .17, .24, age - MEET, .2 * (1 - span(age, 13, 20)) + .005);
            if (age == 0) c.sound(Layer.WARNING, "item.trident.throw", .6f, 1.6f);
            if (age == MEET) {
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xB477FF), new V(0, 1.2, -.3)); burst(c, Layer.IMPACT, ParticleKind.WITCH, new V(0, 1.2, -.2), 20, .2);
                c.sound(Layer.IMPACT, "entity.player.attack.crit", 1f, .6f); c.sound(Layer.IMPACT, "block.amethyst_block.break", 1f, .8f); c.sound(Layer.BODY, "item.trident.hit", .8f, .8f);
            }
        }
    }

    // ---- halfling: heads, and it did not hurt

    private static final Look RAW_GOLD = Look.block("raw_gold_block");

    /** 4 slots. A round coin with a raised star; the flat side faces local +z of the turn. */
    private static void coin(Canvas c, int slot, V at, Quat turn, double size) {
        if (size < .03) return;
        for (int i = 0; i < 2; i++) c.model(slot + i, GOLD, at, new V(.56, .23, .09).mul(size).scale(new V(1, 1, 1 - .04 * i)), turn.mul(Quat.axis(V.FORWARD, i * Math.PI / 2)));
        c.model(slot + 2, GOLD, at, new V(.43, .43, .085).mul(size), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
        c.model(slot + 3, RAW_GOLD, at, new V(.22, .22, .13).mul(size), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }
    static final class Coin extends TrackedEffect {
        private static final int UP = 13;
        Coin(Anchor anchor, int ticks) { super(anchor, ticks, 3); }
        @Override public int sampleBudget() { return 40; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double t = span(age, 0, UP), size = .95 * out(span(age, 0, 3)) * (1 - closing);
            V at = age < UP ? new V(.3 * (1 - t), 1.1 + 1.6 * out(t) + .55 * swell(t), .45 * (1 - t)) : new V(0, 2.7 + .06 * Math.sin(age * .16), 0);
            Quat turn = age < UP ? Quat.axis(LEFT, age * 1.25) : Quat.axis(V.UP, (age - UP) * .19).mul(Quat.axis(LEFT, (1 - out(span(age, UP, UP + 10))) * 3));
            coin(c, 0, at, turn, size);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.experience_orb.pickup", .8f, 1.7f); c.sound(Layer.IMPACT, "block.amethyst_block.chime", 1f, 1.6f); burst(c, Layer.BODY, ParticleKind.POOF, new V(0, .2, 0), 5, .06); }
            if (age < UP || age % 8 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), at.add(scatter(c.seed() + age, 1).mul(.3)));
        }
    }
    /** The blow lands on a cake. Somebody unseen finishes it. */
    static final class Lucky implements Effect {
        private static final int LAND = 8, FIRST_BITE = 14, BITE = 4;
        @Override public int duration() { return FIRST_BITE + 7 * BITE + 4; }
        @Override public void frame(int age, Canvas c) {
            double fall = span(age, 0, LAND), roll = span(age, LAND, LAND + 14);
            V at = new V(.55 + .25 * out(roll), 2.7 * (1 - in(fall)) + .05 + .45 * swell(span(age, LAND, LAND + 6)), .5);
            Quat turn = age < LAND ? Quat.axis(LEFT, age * 1.4) : Quat.axis(V.UP, age * .9 * (1 - roll)).mul(Quat.look(V.UP, V.FORWARD)).mul(Quat.axis(LEFT, .5 * (1 - roll) * Math.sin(age * 1.2)));
            coin(c, 0, at, turn, 1.05 * (1 - in(span(age, 30, 38))));
            int eaten = Math.max(0, (age - FIRST_BITE) / BITE + 1);
            if (age < FIRST_BITE) eaten = 0;
            double hop = age < FIRST_BITE ? pop(span(age, 0, 6)) : 1 + .12 * swell(span((age - FIRST_BITE) % BITE, 0, BITE));
            if (eaten < 7) c.model(5, Look.block(eaten == 0 ? "cake" : "cake[bites=" + eaten + "]"), new V(0, .48 * hop, 0), new V(1 + .1 * (1 - hop), hop, 1 + .1 * (1 - hop)).mul(.96), Quat.axis(V.UP, .3));
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.POOF, new V(0, .8, 0), 14, .1); c.sound(Layer.IMPACT, "entity.chicken.egg", 1f, .8f); c.sound(Layer.BODY, "entity.player.attack.nodamage", 1f, 1.2f); }
            if (age == LAND) { circle(c, Layer.IMPACT, Paint.dust(0xF2C230, 1.2f), new V(.55, .1, .5), V.UP, .55, 16, 0); c.sound(Layer.IMPACT, "block.bell.use", .6f, 1.8f); }
            if (age >= FIRST_BITE && (age - FIRST_BITE) % BITE == 0 && eaten <= 7) {
                c.sound(Layer.BODY, eaten == 7 ? "entity.player.burp" : "entity.generic.eat", .6f, 1.2f);
                for (int k = 0; k < 5; k++) c.point(Layer.BODY, Paint.textured(ParticleKind.ITEM, "cake"), new V(.3 * jitter(c.seed(), age + k), .6, .3 * jitter(c.seed(), age + k + 7)));
            }
        }
    }

    // ---- golem: two fists, no finesse

    private static final Look IRON = Look.block("iron_block"), FLAGSTONE = Look.block("polished_andesite");

    /** Fists as large as a man come down left and right. The floor answers in two rings. */
    static final class Fists implements Effect {
        static final int SLAM = 10;
        private final double radius;
        Fists(double radius) { this.radius = radius; }
        @Override public int duration() { return SLAM + 30; }
        @Override public void frame(int age, Canvas c) {
            double size = pop(span(age, 0, 5)) * (1 - in(span(age, SLAM + 14, SLAM + 22)));
            double y = age < 6 ? 2.6 + 1.2 * smooth(span(age, 1, 6)) : 3.8 * (1 - in(span(age, 6, SLAM))) + (age < SLAM ? 0 : .1 * Math.max(0, 1 - (age - SLAM) / 5.0) * Math.cos(age * 2)) + 1.6 * in(span(age, SLAM + 12, SLAM + 22));
            if (size > .03) for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 0 : 10;
                V fist = side(s, 1.62, y, .45);
                Quat tilt = Quat.axis(V.FORWARD, s * .1 * (1 - span(age, 6, SLAM)));
                set(c, k, IRON, fist, tilt, size, new V(0, .5, 0), new V(1.12, .92, 1.0));
                for (int f = 0; f < 4; f++) set(c, k + 1 + f, IRON, fist, tilt, size, new V(-.42 + .28 * f, .42, .56), new V(.25, .66, .26));
                set(c, k + 5, IRON, fist, tilt.mul(Quat.axis(V.UP, s * .3)), size, side(s, -.64, .42, .3), new V(.28, .34, .66));
                set(c, k + 6, FLAGSTONE, fist, tilt, size, new V(0, 1.06, -.04), new V(.9, .24, .86));
                set(c, k + 7, IRON, fist, tilt, size, new V(0, 1.85, -.08), new V(.78, 1.4, .74));
                set(c, k + 8, Look.block("vine[south=true]"), fist, tilt, size, new V(0, 1.75, .32), new V(.8, 1.1, .8));
            }
            if (age >= SLAM) {
                int t = age - SLAM;
                for (int ring = 0; ring < 2; ring++) {
                    int count = ring == 0 ? 6 : 10;
                    double reach = radius * (ring == 0 ? .5 : .93), lift = out(span(t, ring * 3, ring * 3 + 3)) * (1 - smooth(span(t, ring * 3 + 6, 24))), gone = 1 - in(span(t, 20, 30));
                    for (int i = 0; i < count; i++) {
                        double a = (i + ring * .5) * Math.PI * 2 / count + .08 * jitter(c.seed(), i + ring * 12);
                        if (t < ring * 3 || gone < .03) continue;
                        V out = VfxMath.polar(1, a, 0);
                        Quat flat = Quat.look(out).mul(Quat.axis(LEFT, -(.15 + .75 * lift)));
                        c.model(24 + ring * 6 + i, i % 3 == 0 ? Look.block("cracked_stone_bricks") : FLAGSTONE, VfxMath.polar(reach, a, .02 + .42 * lift), new V((.95 + .3 * noise(c.seed(), i)) * gone, .17, .8 * gone), flat);
                    }
                    if (t == ring * 3) { circle(c, Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "stone"), new V(0, .2, 0), V.UP, reach, 18 + 16 * ring, 0); c.sound(Layer.BODY, "block.stone.break", 1f, .6f); }
                }
                debris(c, 42, FLAGSTONE, 6, new V(0, .1, .5), .22, .4, t, .24 * (1 - span(t, 14, 22)) + .005);
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.iron_golem.repair", .8f, .5f);
            if (age == SLAM) {
                wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 30, .36);
                c.sound(Layer.IMPACT, "entity.iron_golem.attack", 1f, .5f); c.sound(Layer.IMPACT, "block.anvil.land", .5f, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .55f, .6f);
            }
        }
        private static void set(Canvas c, int slot, Look look, V center, Quat turn, double size, V at, V scale) { c.model(slot, look, center.add(turn.rotate(at.mul(size))), scale.mul(size), turn); }
    }
    /** Stone around the waist while it lasts. */
    static final class Plates extends TrackedEffect {
        Plates(Anchor anchor, int ticks) { super(anchor, ticks, 7); }
        @Override public int sampleBudget() { return 20; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < 4; i++) {
                double a = Math.PI / 4 + i * Math.PI / 2, size = pop(span(age, Fists.SLAM + i * 2, Fists.SLAM + 6 + i * 2)) * (1 - in(closing));
                if (size < .03) continue;
                Quat face = Quat.look(VfxMath.polar(1, a, 0));
                V at = VfxMath.polar(.5 + .5 * closing, a, .92 - .5 * closing);
                c.model(i * 2, FLAGSTONE, at, new V(.52, .5, .1).mul(size), face); c.model(i * 2 + 1, IRON, at.add(VfxMath.polar(.04, a, 0)), new V(.2, .2, .08).mul(size), face.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
                if (age == Fists.SLAM + i * 2) c.sound(Layer.BODY, "block.stone.place", .7f, .7f + .1f * i);
            }
        }
    }

    // ---- demonstrations

    /** A stone figure in place of the hero, as on the pedestals of the first village. */
    private static final class Statue extends TrackedEffect {
        private static final Look STONE = Look.block("stone");
        Statue(Anchor anchor, int ticks) { super(anchor, ticks, 3); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > .5) return;
            c.model(0, STONE, new V(0, 1.58, 0), .46, Quat.IDENTITY); c.model(1, STONE, new V(0, 1.03, 0), new V(.48, .64, .24), Quat.IDENTITY);
            for (int s = -1; s <= 1; s += 2) { c.model(s < 0 ? 2 : 4, STONE, side(s, .13, .36, 0), new V(.22, .72, .22), Quat.IDENTITY); c.model(s < 0 ? 3 : 5, STONE, side(s, .35, 1.02, 0), new V(.2, .66, .2), Quat.IDENTITY); }
        }
    }
    /** One of the straw dummies from the training ground. */
    private static final class Dummy implements Effect {
        private final int ticks;
        Dummy(int ticks) { this.ticks = ticks; }
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, Canvas c) {
            c.model(0, Look.block("stripped_oak_log"), new V(0, .4, 0), new V(.16, .8, .16), Quat.IDENTITY); c.model(1, MANE, new V(0, 1.05, 0), new V(.52, .62, .34), Quat.IDENTITY);
            c.model(2, Look.block("stripped_oak_log"), new V(0, 1.2, 0), new V(1.15, .13, .13), Quat.IDENTITY); c.model(3, Look.block("carved_pumpkin[facing=south]"), new V(0, 1.62, 0), .5, Quat.axis(V.UP, Math.PI));
        }
    }
    /** Plays a racial skill with a stone hero and a straw enemy. */
    static TalentRuntime.Preview preview(String race) {
        Anchor hero = new Anchor(V.ZERO), other = new Anchor(new V(0, 0, 5));
        Timeline scene = switch (race) {
            case "human" -> Timeline.of(120).add(0, new Statue(hero, 120)).add(0, new Planted()).add(0, new Banner(hero, 116)).add(70, new Crest(hero));
            case "elf" -> {
                Anchor one = new Anchor(new V(0, 1.5, .6)), two = new Anchor(new V(0, 1.5, .6));
                yield Timeline.of(90).each(age -> { if (age >= 30) one.move(new V(0, 1.5, .6 + (age - 30) * .9)); if (age >= 52) two.move(new V(0, 1.5, .6 + (age - 52) * .9)); if (age == 46) one.end(); if (age == 68) two.end(); })
                        .add(0, new Statue(hero, 90)).add(0, new Breeze(hero, 86)).add(30, new LeafTrail(one), new V(0, 1.5, .6)).add(52, new LeafTrail(two), new V(0, 1.5, .6));
            }
            case "orc" -> Timeline.of(80).add(0, new Statue(hero, 80)).add(0, new Roar(hero)).add(Roar.ROAR, new Tusks(6)).add(0, new Embers(hero, 78));
            case "dwarf" -> {
                Slabs slabs = new Slabs(hero, 96);
                yield Timeline.of(100).each(age -> { if (age == 34) slabs.strike(0); if (age == 56) slabs.strike(2.2); }).add(0, new Statue(hero, 100)).add(0, slabs);
            }
            case "undead" -> Timeline.of(60).add(0, new Statue(hero, 60)).add(0, new Dummy(60), new V(0, 0, 5)).add(0, new Hands(other, .6, 1.8, 30), new V(0, 0, 5)).add(0, new Souls(hero, other, 1.8, 5, 6));
            case "demon" -> Timeline.of(46).add(0, new Statue(hero, 46)).add(0, new Horns(5));
            case "angel" -> Timeline.of(80).add(0, new Statue(hero, 80)).add(0, new Statue(new Anchor(V.ZERO), 80), new V(2, 0, 1.4)).add(0, new Shelter(hero, 6)).add(Shelter.CLOSE, new Blessing(new Anchor(V.ZERO)), new V(2, 0, 1.4)).add(0, new Halo(hero, 78));
            case "dragonkin" -> Timeline.of(110).each(age -> hero.move(new V(0, 2.6 * smooth(span(age, Wings.BEAT, 36)) + .25 * Math.sin(age * .15) * span(age, 36, 46) * (1 - span(age, 80, 92)) - 2.6 * smooth(span(age, 80, 100)), 1.5 * smooth(span(age, 30, 60)))))
                    .add(0, new Statue(hero, 110)).add(0, new Wings(hero, 108));
            case "beastkin" -> Timeline.of(54).each(age -> { double t = span(age, 2, 13); hero.move(new V(0, 1.5 * swell(t), 3.6 * t)); })
                    .add(0, new Statue(hero, 54)).add(0, new Pounce(hero)).add(0, new Claws(hero, 24)).add(0, new Dummy(54), new V(0, 0, 5)).add(19, new Rend(), new V(0, 0, 5));
            case "dark_elf" -> {
                Anchor seen = new Anchor(V.ZERO);
                yield Timeline.of(74).each(age -> { if (age == Curtain.GONE) seen.end(); }).add(0, new Statue(seen, 70)).add(0, new Curtain()).add(0, new Dummy(74), new V(0, 0, 4))
                        .add(38, new Ambush(), new V(0, 0, 4)).add(38, new Statue(new Anchor(V.ZERO), 36), new V(0, 0, 2.4)).add(40, new Shards(new Anchor(V.ZERO), 34), new V(0, 0, 2.4));
            }
            case "halfling" -> {
                Anchor lucky = new Anchor(V.ZERO);
                yield Timeline.of(100).each(age -> { if (age == 44) lucky.end(); if (age >= 44) hero.move(new V(1.5 * out(span(age, 44, 52)), .5 * swell(span(age, 44, 52)), 0)); })
                        .add(0, new Statue(hero, 100)).add(0, new Coin(lucky, 90)).add(44, new Lucky());
            }
            case "golem" -> Timeline.of(80).add(0, new Statue(hero, 80)).add(0, new Fists(4.5)).add(0, new Plates(hero, 76));
            default -> null;
        };
        return scene == null ? null : new TalentRuntime.Preview(scene, TalentRuntime.Stand.AHEAD);
    }
}
