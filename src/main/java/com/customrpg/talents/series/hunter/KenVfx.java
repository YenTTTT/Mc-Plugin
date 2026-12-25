package com.customrpg.talents.series.hunter;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.hunter.HunterVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Aura that has left the body and stands around it as a shell. */
final class KenVfx {
    private KenVfx() {}
    private static final int SIDES = 6;
    private static final Look WEAK = Look.block("lime_stained_glass"), STRONG = Look.block("yellow_stained_glass");

    /**
     * A shell that hugs the body: a solid belt around the legs, and above it tall tongues of light that close over the
     * head without a flicker. The upper part can only be seen from outside, so whoever wears it sees no more than the rim
     * at their feet and the light in their hands. The value of the anchor is the aura that is left, its phase counts the blows it took.
     */
    static final class Shell extends TrackedEffect {
        private static final double FOOT = .56, WAIST = .74, BELT = .62, TOP = 2.25;
        private int blows, struck = -100;
        Shell(Anchor body, int ticks) { super(body, ticks, 4); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != blows) { blows = anchor.phase; struck = age; c.sound(Layer.IMPACT, "block.conduit.attack.target", .6f, 1.1f); c.sound(Layer.IMPACT, "item.shield.block", .4f, 1.5f); }
            double left = Math.clamp(anchor.value, 0, 1), hit = Math.max(0, 1 - (age - struck) / 6.0), squeeze = 1 - .35 * in(closing), breath = 1 + .025 * Math.sin(age * .22) + .12 * hit;
            // Full it is as thick as a wall, empty it is a skin.
            double thick = .03 + .15 * left, size = squeeze * breath, tilt = Math.tan(Math.PI / SIDES) * 2;
            int temper = left > .85 || hit > .5 ? HARD : left > .4 ? WILD : CALM, sheet = (int) (40 + 70 * left + 110 * hit) << 24 | (left > .4 ? 0xFFE27A : 0xA8F060);
            for (int i = 0; i < SIDES; i++) {
                double up = pop(span(age, i * .7, 5 + i * .7)), a = i * Math.PI * 2 / SIDES + Math.PI / 6, between = a + Math.PI / SIDES;
                if (up < .03) continue;
                V out = VfxMath.polar(1, a, 0), seam = VfxMath.polar(1, between, 0);
                V foot = out.mul((FOOT + thick / 2) * size).add(new V(0, .04, 0)), waist = out.mul((WAIST + thick / 2) * size).add(new V(0, BELT * up, 0));
                c.model(i, left > .4 && i % 2 == 0 ? STRONG : WEAK, foot.lerp(waist, .5), new V((FOOT + WAIST + thick) * .5 * size * tilt * .96, waist.sub(foot).length(), thick), orient(waist.sub(foot), out));
                // Between belt and shoulders a veil, over its seams the tongues.
                V shoulder = out.mul(WAIST * .98 * size).add(new V(0, 1.45 * up, 0)), rise = shoulder.sub(waist);
                c.model(6 + i, Look.sheet(sheet), waist.lerp(shoulder, .5), new V(WAIST * size * tilt * .97, rise.length() * .98, 1), orient(rise, out));
                V root = seam.mul((WAIST + .1 + thick) * size).add(new V(0, .1, 0)), tip = seam.mul(.1 * size).add(new V(0, TOP + .3 * left + .05 * Math.sin(age * .17 + i * 2), 0));
                lick(c, 12 + i * 2, temper, root, tip.sub(root).add(seam.mul(.35)), seam, (2.2 + .5 * left) * up * squeeze, (1.25 + .45 * left) * breath);
            }
            ring(c, 24, left > .4 ? SUN : GLOW, new V(0, BELT, 0), V.UP, (WAIST + thick) * size * 1.1, SIDES, (.045 + .05 * left) * pop(span(age, 3, 8)), 0);
            // Light in his own hands: what he sees of it without looking down.
            for (int side = -1; side <= 1; side += 2) c.model(side < 0 ? 30 : 31, left > .4 ? SUN : GLOW, new V(side * .62, 1.1 + .02 * Math.sin(age * .2 + side), .82), (.07 + .07 * left + .08 * hit) * squeeze, Quat.axis(new V(1, side, .4), age * .09));
            if (age == 0) { c.sound(Layer.IMPACT, "block.beacon.activate", .5f, 1.7f); c.sound(Layer.IMPACT, "block.heavy_core.place", .9f, .8f); wave(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, .1, 0), 10, .25); }
            if (age > 0 && age % 30 == 0) c.sound(Layer.BODY, "block.conduit.ambient.short", .4f, .8f + .5f * (float) left);
        }
    }

    /** The shell is thrown off: its plates run outward as far as the blow reaches, and topple there. */
    static final class Burst implements Effect {
        static final int OUT = 3;
        private static final int PLATES = 10;
        private final double radius, share;
        Burst(double radius, double share) { this.radius = radius; this.share = share; }
        @Override public int duration() { return 20; }
        @Override public void frame(int age, Canvas c) {
            double run = out(span(age, 0, OUT + 3)), topple = .16 + .84 * in(span(age, 4, 12)), gone = 1 - in(span(age, 7, 18)), strong = .55 + .45 * share;
            for (int i = 0; i < PLATES; i++) {
                double a = i * Math.PI * 2 / PLATES + .12 * jitter(c.seed(), i), far = .7 + (radius - .85) * run, tall = (.75 + .65 * strong) * (i % 2 == 0 ? 1.15 : .75) * (.85 + .3 * noise(c.seed(), i + 20)) * gone, broad = (.4 + .95 * run) * strong * gone;
                if (tall < .03) continue;
                V out = VfxMath.polar(1, a, 0), up = V.UP.lerp(out, topple * .95).unit(), foot = out.mul(far).add(new V(0, .04, 0));
                c.model(i, share > .5 && i % 2 == 0 ? STRONG : WEAK, foot.add(up.mul(tall / 2)), new V(broad, tall, .1 + .1 * share), orient(up, out));
                c.beam(PLATES + i, share > .5 ? SUN : GLOW, foot.add(up.mul(tall)).sub(VfxMath.polar(broad / 2, a + Math.PI / 2, 0)), foot.add(up.mul(tall)).add(VfxMath.polar(broad / 2, a + Math.PI / 2, 0)), (.05 + .06 * share) * gone);
            }
            ring(c, 20, share > .5 ? SUN : AMBER, new V(0, .06, 0), V.UP, .5 + (radius - .5) * out(span(age, 0, OUT + 1)), 14, (.08 + .1 * share) * (1 - in(span(age, 3, 13))) + .004, 0);
            if (age < 14) debris(c, 34, share > .5 ? GOLD : EMERALD, 4 + (int) (6 * share), new V(0, .5, 0), .26, .26, age, .17 * gone + .01);
            if (age == 0) { c.sound(Layer.WARNING, "entity.breeze.inhale", .5f, 1.6f); }
            if (age == OUT) {
                wave(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, .3, 0), 16, .5);
                c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .8f, 1.2f - .4f * (float) share); c.sound(Layer.IMPACT, "block.glass.break", .5f, .8f);
                if (share > .3) c.sound(Layer.IMPACT, "item.mace.smash_ground", .3f + .6f * (float) share, .9f);
            }
        }
    }
}
