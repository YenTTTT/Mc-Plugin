package com.customrpg.talents.series.fire;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Powder kegs on the bodies of enemies, each with a cord that tells the time. */
final class FuseVfx {
    private FuseVfx() {}
    /** A thrown keg needs this long to its enemy. */
    static final int FLIGHT = 5;
    private static final Look BARREL = Look.block("barrel[facing=up]"), HOOP = Look.block("iron_block"), STAVE = Look.block("spruce_planks"), ROPE = Look.block("bone_block[axis=y]"), CHAR = Look.block("coal_block"),
            CORE = Look.block("shroomlight"), MAGMA = Look.block("magma_block"), ORANGE = Look.block("orange_stained_glass"), RED = Look.block("red_stained_glass"), CRUST = Look.block("blackstone"), FLAME = Look.block("fire");

    /** One keg. The combat clock writes, the effect reads. All places are places in the world. */
    static final class Keg {
        final boolean small; final V from, side;
        V at; double height, width;
        /** What is left of the cord, from 1 to 0, and how many embers have eaten at it. */
        double cord = 1; int fed;
        /** Gone off, or gone out. */
        boolean burst, gone;
        private int born = -1, ended = -1, seen, flare = -100, nextTick;
        Keg(boolean small, V from, V at, V side, double width, double height) { this.small = small; this.from = from; this.at = at; this.side = side; this.width = width; this.height = height; }
    }

    /** All kegs of one cast. The anchor stays near them; it ends when the last one is gone. */
    static final class Kegs extends TrackedEffect {
        static final int AFTER = 12;
        private static final int EACH = 20, CORD = 9;
        private final List<Keg> kegs;
        Kegs(Anchor anchor, List<Keg> kegs, int ticks) { super(anchor, ticks + AFTER, AFTER); this.kegs = kegs; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 56; }
        @Override protected void draw(int age, double closing, Canvas c) {
            Frame here = Frame.facing(anchor.at(), anchor.direction(), 0);
            for (int i = 0; i < kegs.size(); i++) {
                Keg keg = kegs.get(i);
                if (keg.born < 0) { keg.born = age; keg.nextTick = age + 4; }
                if (keg.ended < 0 && (keg.burst || keg.gone)) keg.ended = age;
                V feet = here.local(keg.at), side = here.local(anchor.at().add(keg.side));
                if (feet.length() > 27) continue;
                V seat = feet.add(side.mul(keg.width * .5 + (keg.small ? .1 : .2))).add(new V(0, keg.height * (keg.small ? .62 : .56), 0));
                if (keg.ended >= 0) { if (keg.burst && keg.small) crack(c, i * EACH, seat, age - keg.ended); continue; }
                draw(c, i * EACH, keg, seat, side, here, age);
            }
        }
        private static void draw(Canvas c, int slot, Keg keg, V seat, V side, Frame here, int age) {
            int old = age - keg.born;
            if (keg.fed != keg.seen) { keg.seen = keg.fed; keg.flare = age; }
            double fed = Math.max(0, 1 - (age - keg.flare) / 6.0), hurry = in(1 - keg.cord), thrown = keg.small ? 1 : span(old + 1, 0, FLIGHT + 1), size = (keg.small ? .5 : 1) * (1 + .16 * hurry + .14 * fed);
            Quat lean = Quat.axis(side.cross(V.UP), -.22 + .07 * hurry * Math.sin(age * 1.9)).mul(Quat.axis(V.UP, .5));
            if (keg.small) size *= pop(span(old, 0, 6));
            else if (old < FLIGHT) {
                double t = (old + 1) / (double) (FLIGHT + 1);
                seat = here.local(keg.from).lerp(seat, t).add(new V(0, Math.sin(Math.PI * t) * .7, 0));
                size *= .3 + .7 * t;
                lean = Quat.axis(side.cross(V.UP), -t * Math.PI * 2);
            }
            c.model(slot, BARREL, seat, new V(.46, .58, .46).mul(size), lean);
            for (int i = 0; i < (keg.small ? 1 : 2); i++) c.model(slot + 1 + i, HOOP, seat.add(lean.rotate(new V(0, (keg.small ? 0 : i * .3 - .15) * size, 0))), new V(.5, .06, .5).mul(size), lean);
            // The cord rises out of the lid and stands in a loop above the shoulder. It burns from its free end.
            V root = seat.add(lean.rotate(new V(0, .29 * size, 0))), away = side.mul(.35).add(side.cross(V.UP).mul(.5));
            int links = keg.small ? 4 : CORD;
            double left = Math.max(.04, keg.cord), length = keg.small ? .5 : thrown;
            V before = root;
            for (int i = 0; i < links; i++) {
                double from = i / (double) links, to = Math.min(left, (i + 1) / (double) links);
                if (to <= from) break;
                V next = cord(root, away, to, length, age);
                double thick = keg.small ? .05 : .075;
                if (next.sub(before).length() > .01) c.beam(slot + 4 + i, to == left ? CHAR : ROPE, before, next, thick);
                before = next;
            }
            double glow = (keg.small ? .09 : .13) * (1 + .5 * fed + .3 * Math.sin(age * 1.7));
            c.model(slot + 14, CORE, before, glow, Quat.axis(new V(1, 1, 0), age * .8));
            c.model(slot + 15, FLAME, before.add(new V(0, glow * 1.1, 0)), glow * 2.3, Quat.axis(V.UP, age * .3));
            for (int i = 0; i < (keg.small ? 1 : hurry > .4 ? 3 : 2); i++) c.point(Layer.OUTLINE, Paint.spark(scatter(c.seed() + age, i).add(new V(0, .6, 0))), before);
            if (fed == 1) { burst(c, Layer.IMPACT, ParticleKind.FLAME, before, keg.small ? 4 : 10, .1); c.soundAt(Layer.BODY, seat, "block.lava.pop", .8f, 1.3f); }
            if (!keg.small && old == FLIGHT) { c.soundAt(Layer.IMPACT, seat, "block.wood.place", 1f, .7f); c.soundAt(Layer.IMPACT, seat, "entity.tnt.primed", .5f, 1.3f); }
            if (age >= keg.nextTick) {
                keg.nextTick = age + 2 + (int) Math.round(9 * keg.cord);
                c.soundAt(Layer.WARNING, seat, "block.note_block.hat", keg.small ? .35f : .75f, (float) Math.clamp((keg.small ? 1.1 : .7) + 1.1 * (1 - keg.cord), .5, 2));
            }
        }
        private static V cord(V root, V away, double s, double length, int age) {
            double a = s * 5.2, sway = .05 * Math.sin(age * .23 + s * 3) * s;
            return root.add(new V(0, length * (.95 * Math.sin(s * 1.75) + .1 * s), 0)).add(away.mul(length * (.9 * s + .28 * Math.sin(a)))).add(new V(sway, 0, sway));
        }
        /** A small one: a bang one hears more than sees. */
        private static void crack(Canvas c, int slot, V seat, int t) {
            blast(c, slot, 5, seat, .8, t / 12.0, CORE, ORANGE, RED, CRUST);
            debris(c, slot + 6, STAVE, 2, seat, .16, .22, t, .16 * (1 - span(t, 7, 12)) + .01);
            if (t != 0) return;
            burst(c, Layer.IMPACT, ParticleKind.FLAME, seat, 10, .13); burst(c, Layer.BODY, ParticleKind.SMOKE, seat, 5, .06);
            c.soundAt(Layer.IMPACT, seat, "entity.generic.explode", .45f, 1.7f);
        }
    }

    /** The large keg: staves fly like the petals of a flower, a hoop rolls off, and fire stands where it hung. */
    static final class Bang implements Effect {
        private static final int STAVES = 9;
        private final double radius, force;
        /** @param force 1 for a bare cord, more with every ember that shortened it */
        Bang(double radius, double force) { this.radius = radius; this.force = force; }
        @Override public int duration() { return 30; }
        @Override public void frame(int age, Canvas c) {
            V heart = new V(0, 1, 0);
            double grow = out(span(age, 0, 7)), fade = 1 - in(span(age, 5, 16));
            // Whoever threw it stands at arm's length: the fire goes up and not into their face.
            blast(c, 0, 5, heart, radius * .24 * force, age / 11.0, CORE, CORE, ORANGE, RED);
            blast(c, 5, 6, new V(0, 2.5 + .5 * grow, 0), radius * .38 * force, (age - 1) / 17.0, CORE, ORANGE, ORANGE, RED, CRUST);
            for (int i = 0; i < STAVES; i++) {
                double a = i * Math.PI * 2 / STAVES + .2 * jitter(c.seed(), i), far = radius * .9 * (.75 + .25 * noise(c.seed(), i)) * out(span(age, 0, 13)), y = 1 + 1.8 * span(age, 0, 13) * (1 - span(age, 0, 13)) - .95 * span(age, 0, 13);
                double left = 1 - in(span(age, 20, 29));
                if (left > .03) c.model(12 + i, i % 3 == 0 ? CHAR : STAVE, VfxMath.polar(far, a, Math.max(.06, y)), new V(.2, .06, .72).mul(left), Quat.axis(V.UP, a).mul(Quat.axis(new V(1, 0, 0), age < 13 ? age * .75 : 0)).mul(Quat.axis(V.UP, age < 13 ? 0 : .6 * jitter(c.seed(), i + 30))));
            }
            if (age < 12) ring(c, 22, MAGMA, new V(0, .1, 0), V.UP, .6 + (radius - .6) * grow, 14, .24 * (1 - span(age, 3, 12)) + .01, .1);
            for (int i = 0; i < 5 && fade > .03; i++) {
                double a = i * 1.257, tall = (i == 0 ? 3.1 : 1.45) * grow * fade * force;
                V way = i == 0 ? V.UP : VfxMath.polar(.45, a, 1);
                double wide = (i == 0 ? .9 : .5) * fade;
                c.model(37 + i, FLAME, new V(0, .2, 0).add(way.unit().mul(tall / 2)), new V(wide, tall, wide), Quat.stand(way).mul(Quat.axis(V.UP, i + age * .1)));
            }
            double roll = span(age, 1, 26), gone = 1 - in(span(age, 20, 29));
            V hoop = VfxMath.polar(.4 + radius * .85 * out(roll), 2.2, .3 + .5 * Math.abs(Math.sin(roll * 9)) * (1 - roll));
            if (gone > .03) ring(c, 43, HOOP, hoop, VfxMath.polar(1, 2.2 + Math.PI / 2, 0), .27 * gone, 5, .06, age * .6);
            if (age == 0) {
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xFF9A2E), heart);
                burst(c, Layer.IMPACT, ParticleKind.FLAME, heart, 34, .3); burst(c, Layer.BODY, ParticleKind.LARGE_SMOKE, heart, 10, .1); burst(c, Layer.BODY, ParticleKind.LAVA, heart, 5, .1);
                wave(c, Layer.OUTLINE, ParticleKind.CLOUD, new V(0, .15, 0), 16, .2);
                c.sound(Layer.IMPACT, "entity.generic.explode", .85f, .85f); c.sound(Layer.IMPACT, "block.barrel.close", .8f, .5f); c.sound(Layer.IMPACT, "entity.zombie.break_wooden_door", .3f, 1.5f);
            }
            if (age == 13) c.sound(Layer.BODY, "block.iron.fall", .5f, 1.5f);
        }
    }
}
