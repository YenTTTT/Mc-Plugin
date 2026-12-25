package com.customrpg.worldevent.kinds;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.vfx.VfxShapes.*;

/** Pictures of the fallen star. */
final class MeteorVfx {
    /** Ticks of the last thirty blocks, drawn close up. */
    static final int FALL = 26;
    private static final Look HOT = Look.block("magma_block"), GLOW = Look.block("shroomlight"), ROCK = Look.block("crying_obsidian"), STAR = Look.block("amethyst_block"), WHITE = Look.block("pearlescent_froglight");
    private MeteorVfx() {}

    /** The star itself: a lump of rock and crystal that tumbles. 11 slots. */
    private static void star(Canvas c, int slot, V at, double size, double turn, double heat) {
        Quat roll = Quat.axis(new V(.6, .5, .62).unit(), turn);
        c.model(slot, ROCK, at, size, roll);
        c.model(slot + 1, heat > .5 ? HOT : Look.block("obsidian"), at, size * .92, roll.mul(Quat.axis(V.UP, .785)));
        c.model(slot + 2, heat > .25 ? HOT : ROCK, at, size * .9, roll.mul(Quat.axis(Props.X, .785)));
        for (int i = 0; i < 4; i++) {
            V out = roll.rotate(scatter(77, i));
            crystal(c, slot + 3 + i * 2, i % 2 == 0 ? STAR : WHITE, at.add(out.mul(size * .34)), out, size * (.55 + .2 * noise(5, i)), size * .24, i);
        }
    }
    /** Comes down out of the sky along +z, dragging its own fire. */
    static final class Fall implements Effect {
        @Override public int duration() { return FALL + 2; }
        @Override public double extent() { return 32; }
        private static V at(double age) { double t = Math.clamp(1 - age / FALL, 0, 1.1); return new V(0, 1 + 26 * t, -15 * t); }
        @Override public void frame(int age, Canvas c) {
            if (age > FALL) return;
            star(c, 0, at(age), 4.2, age * .35, 1);
            V back = at(-1).sub(at(0)).unit();
            for (int i = 0; i < 12; i++) {
                // Overlapping lumps that stretch along the way: one tail, not a string of beads.
                V at = at(age).add(back.mul(1.2 + i * 1.35)).add(scatter(i, age / 2).mul(.09 * i));
                if (at.length() > 30) break;
                double thick = 3.1 - i * .23;
                c.model(11 + i, i < 3 ? GLOW : i < 7 ? HOT : i < 10 ? Look.block("netherrack") : Look.block("gray_concrete_powder"), at, new V(thick, thick, 2.6), Quat.look(back).mul(Quat.axis(V.FORWARD, age * .3 + i * .7)));
            }
            double near = span(age, 0, FALL);
            for (int i = 0; i < 3; i++) c.model(23 + i, Look.sheet((int) (80 * near) << 24 | 0x120A18), new V(0, .05 + i * .01, 0), 2 + 5.5 * near, flat(i * .5236));
            if (age % 4 == 0) c.sound(Layer.WARNING, "entity.ghast.shoot", (float) (.5 + .5 * near), .5f);
            for (int i = 0; i < 6; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, scatter(age, i), .06), at(age).add(back.mul(2 + i)));
        }
    }
    /** The moment everything in reach jumps. */
    static final class Impact implements Effect {
        @Override public int duration() { return 64; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            if (age == 0) {
                c.sound(Layer.IMPACT, "entity.generic.explode", 1, .5f);
                c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, .5f);
                c.sound(Layer.IMPACT, "block.amethyst_cluster.break", 1, .5f);
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xFFE8C0), new V(0, 2, 0));
                wave(c, Layer.IMPACT, ParticleKind.LARGE_SMOKE, new V(0, .4, 0), 40, .55);
            }
            if (age == 0 || age == 4) c.shake(16);
            blast(c, 0, 15, new V(0, 1, 0), 6.4, age / 26.0, WHITE, GLOW, GLOW, HOT, HOT, Look.block("netherrack"), Look.block("blackstone"));
            // A wall of earth runs outward and falls back.
            double run = out(span(age, 0, 24)), high = swell(span(age, 0, 26));
            if (age < 26) for (int i = 0; i < 18; i++) {
                double a = Math.PI * 2 * i / 18 + .1 * jitter(4, i);
                V at = VfxMath.polar(3 + 13 * run, a, high * (1.2 + noise(4, i)) - .3);
                c.model(16 + i, Look.block(i % 3 == 0 ? "coarse_dirt" : i % 3 == 1 ? "dirt" : "tuff"), at, new V(1.9, 1.5 + noise(6, i), 1).mul(1 - .6 * run), Props.turn(a).mul(Quat.axis(Props.X, .5 + run)));
            }
            debris(c, 36, HOT, 10, new V(0, 1, 0), .62, 1.15, age, .85);
            debris(c, 47, Look.block("basalt"), 8, new V(0, 1, 0), .85, .95, age, 1);
            double ring = span(age, 2, 22);
            if (ring > 0 && ring < 1) ring(c, 55, Look.sheet((int) (150 * (1 - ring)) << 24 | 0xFFD9A0), new V(0, .25, 0), V.UP, 4 + 12 * out(ring), 8, .5, .4);
            if (age > 4 && age < 50 && age % 2 == 0) for (int i = 0; i < 5; i++) c.point(Layer.DECORATION, Paint.moving(ParticleKind.WHITE_SMOKE, new V(jitter(age, i) * .4, 1, jitter(age, i + 9) * .4), .12), VfxMath.polar(4 * noise(age, i + 20), age + i, .3));
        }
    }

    /**
     * The crater: a scorched floor, a rim of tilted earth, and the star in the middle. Nothing was dug.
     * The anchor's value is how hot it still is, its phase how many waves it has let out; from 4 on the star is open.
     */
    static final class Crater extends TrackedEffect {
        static final double RIM = 6.2;
        private final boolean fresh;
        Crater(Anchor anchor, boolean fresh) { super(anchor, VfxRuntime.MAX_DURATION, 40); this.fresh = fresh; }
        @Override public int modelBudget() { return 64; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double here = (fresh ? out(span(age, 0, 10)) : 1), sink = in(closing), heat = anchor.value;
            for (int i = 0; i < 5; i++) c.model(i, i < 3 ? Look.block("blackstone").shaded() : Look.block("basalt").shaded(), new V(jitter(8, i) * .6, .02 - .08 * sink + i * .004, jitter(9, i) * .6),
                    new V(9.4 - i * .7, .07, 8.6 - i * .6).mul(here * (1 - .7 * sink)).add(new V(.01, .02, .01)), Props.turn(i * .63));
            for (int i = 0; i < 17; i++) {
                double a = Math.PI * 2 * i / 17 + .12 * jitter(2, i), up = pop(span(age, 2 + i % 4, fresh ? 13 + i % 4 : 1)), big = 1.5 + .8 * noise(3, i);
                V at = VfxMath.polar(RIM + .5 * jitter(5, i), a, -.15 + .42 * big * Math.max(0, up) - 2.2 * sink);
                c.model(6 + i, Look.block(i % 4 == 0 ? "blackstone" : i % 4 == 1 ? "coarse_dirt" : i % 4 == 2 ? "tuff" : "dirt").shaded(), at, new V(2.3, big, .95).mul(Math.max(.05, up)), Props.turn(a).mul(Quat.axis(Props.X, .55 + .25 * jitter(7, i))).mul(Quat.axis(V.FORWARD, .35 * jitter(11, i))));
            }
            // Cracks that glow from the middle to the rim and cool down with the star.
            double pulse = .75 + .25 * Math.sin(age * .12);
            for (int i = 0; i < 6; i++) {
                double a = i * 1.047 + .3 * jitter(12, i), width = (.08 + .2 * heat * pulse) * here * (1 - closing);
                V from = VfxMath.polar(1.2, a, .1), mid = VfxMath.polar(3.1, a + .22 * jitter(13, i), .1), to = VfxMath.polar(4.9 + .5 * noise(14, i), a - .1, .1);
                if (width < .03) continue;
                c.beam(24 + i * 2, heat > .4 ? GLOW : HOT, from, mid, width);
                c.beam(25 + i * 2, HOT, mid, to, width * .7);
            }
            int waves = anchor.phase;
            double knock = waves < 4 ? Math.pow(Math.max(0, Math.sin(age * .13)), 24) : 0;
            if (waves < 4) star(c, 38, new V(0, .9 - 2.4 * sink + .08 * knock, 0), (3 + .25 * knock) * (1 - sink), .5 + .06 * knock, heat);
            else for (int i = 0; i < 6; i++) {
                double a = i * 1.047;
                c.model(38 + i, i % 2 == 0 ? ROCK : STAR, VfxMath.polar(1.7 + .3 * noise(21, i), a, .45 - 1.6 * sink), new V(.5, 2.1, 1.3).mul(1 - closing), Props.turn(a).mul(Quat.axis(Props.X, .95)));
            }
            if (knock > .9 && closing == 0) { c.sound(Layer.BODY, "block.heavy_core.hit", .9f, .5f); circle(c, Layer.BODY, Paint.dust(0xC9B6FF, 1.2f), new V(0, .3, 0), V.UP, 2.4, 10, age); }
            if (closing == 0 && age % 6 == 0) c.point(Layer.DECORATION, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .05), VfxMath.polar(3 * noise(age, 1), age, .3));
        }
    }

    /** A crystal that feeds the guardian. The anchor's value is how far it has been pushed back into the ground, 0 to 1. */
    static final class Feeder extends TrackedEffect {
        private final Anchor guardian;
        Feeder(Anchor anchor, Anchor guardian, int ticks) { super(anchor, ticks, 8); this.guardian = guardian; }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double up = pop(span(age, 0, 12)) * (1 - .78 * anchor.value) * (1 - closing);
            if (up < .04) return;
            double hum = Math.sin(age * .2) * .05;
            crystal(c, 0, WHITE, V.ZERO, new V(.08, 1, .04), 3 * up, .8, age * .02);
            for (int i = 0; i < 4; i++) crystal(c, 2 + i * 2, STAR, VfxMath.polar(.45, i * 1.6, 0), VfxMath.polar(.45, i * 1.6, 1), (1.3 + .5 * noise(1, i)) * up, .4, i);
            V to = guardian.at().sub(anchor.at()).add(new V(0, 2, 0));
            V from = new V(0, 2.6 * up + .3, 0);
            if (closing == 0 && to.length() < 30) {
                List<V> way = VfxMath.jagged(from, to, 5, .35, c.seed() + age / 4);
                path(c, 10, Look.block("purple_stained_glass"), way, .2 + hum);
            }
            if (age % 5 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.END_ROD), from);
        }
    }
    /** Light gathers where somebody is about to climb out of the rim. */
    static final class Crawl implements Effect {
        static final int WIND = 18;
        @Override public int duration() { return WIND + 8; }
        @Override public void frame(int age, Canvas c) {
            double up = out(span(age, 0, WIND)), gone = 1 - in(span(age, WIND, WIND + 8));
            for (int i = 0; i < 7; i++) {
                double a = i * .9;
                V lean = VfxMath.polar(.5, a, 1);
                crystal(c, i * 2, i % 3 == 0 ? WHITE : i % 3 == 1 ? STAR : ROCK, VfxMath.polar(.65, a, -.1), lean, (.6 + .9 * noise(c.seed(), i)) * up * gone + .01, .26 * gone + .01, i);
            }
            if (age == 0) c.sound(Layer.WARNING, "block.amethyst_block.resonate", .8f, .6f);
            if (age == WIND) { c.sound(Layer.IMPACT, "block.amethyst_cluster.break", .9f, .7f); burst(c, Layer.IMPACT, ParticleKind.END_ROD, new V(0, .8, 0), 10, .14); }
        }
    }
}
