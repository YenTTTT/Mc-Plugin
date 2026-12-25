package com.customrpg.worldevent.kinds;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Pictures of the light that is carried along the road. */
final class LampVfx {
    static final int GUST = 34, BLOW = 26;
    private LampVfx() {}

    /** A flame with a bright heart. 4 slots. */
    private static void flame(Canvas c, int slot, V at, double size, int age, double bend) {
        if (size < .03) return;
        for (int i = 0; i < 3; i++) {
            double lick = 1 + .16 * Math.sin(age * .6 + i * 2), thin = 1 - i * .28;
            c.model(slot + i, Look.block(i == 0 ? "magma_block" : i == 1 ? "shroomlight" : "pearlescent_froglight"), at.add(new V(-bend * i * .2, size * (.16 + .34 * i), 0)), new V(.62 * thin, .72 * lick, .62 * thin).mul(size),
                    Props.turn(age * .13 + i).mul(Quat.axis(new V(1, 0, 1).unit(), .6 + .1 * i)));
        }
    }
    /** A lamp by the road. The anchor's value is how well it burns, its phase 1 once it stays lit, 2 when its lantern may fly. */
    static final class Post extends TrackedEffect {
        private final boolean last;
        private int lit = -1, free = -1;
        Post(Anchor anchor, boolean last) { super(anchor, VfxRuntime.MAX_DURATION, 16); this.last = last; }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase > 0 && lit < 0) lit = age;
            if (anchor.phase > 1 && free < 0) free = age;
            double here = pop(span(age, 0, 12)) * (1 - in(closing)), size = last ? 1.45 : 1, burn = anchor.value;
            if (here < .03) return;
            Props.box(c, 0, Props.wood("stone_bricks"), V.ZERO, .8 * size * here, .34 * size * here, .8 * size * here, 0);
            Props.box(c, 1, Props.wood("mossy_stone_bricks"), new V(0, .34 * size, 0).mul(here), .55 * size * here, .25 * size * here, .55 * size * here, .785);
            Props.box(c, 2, Props.wood("stripped_dark_oak_log"), new V(0, .5 * size, 0).mul(here), .18 * size * here, 1.7 * size * here, .18 * size * here, 0);
            double top = 2.2 * size * here;
            Props.box(c, 3, Props.wood("dark_oak_planks"), new V(0, top, 0), .66 * size * here, .08, .66 * size * here, 0);
            for (int i = 0; i < 4; i++) Props.box(c, 4 + i, Props.wood("dark_oak_planks"), VfxMath.polar(.38 * size, .785 + i * 1.571, 0).mul(here).add(new V(0, top, 0)), .07, .72 * size * here, .07, 0);
            Props.box(c, 8, Props.wood("dark_oak_slab[type=bottom]"), new V(0, top + .72 * size * here, 0), .95 * size * here, .16, .95 * size * here, 0);
            double pulse = lit < 0 ? 0 : swell(span(age, lit, lit + 16));
            flame(c, 9, new V(0, top + .06, 0), (.16 + .42 * burn + .3 * pulse) * size * (burn > .02 ? 1 : 0) * here, age, 0);
            if (anchor.phase > 0) {
                double glow = .85 + .15 * Math.sin(age * .1);
                for (int i = 0; i < 3; i++) c.model(13 + i, Look.sheet(0x20FFC870), new V(0, .06 + i * .01, 0), 3.6 * size * glow * here * out(span(age, lit, lit + 12)), flat(i * .5236 + .2));
            } else if (burn == 0 && age % 40 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.SMOKE), new V(0, top + .5, 0));
            if (age == lit) { c.sound(Layer.IMPACT, "item.firecharge.use", .6f, 1.4f); c.sound(Layer.IMPACT, "block.note_block.bell", 1, last ? .8f : 1.2f); burst(c, Layer.IMPACT, ParticleKind.SMALL_FLAME, new V(0, top + .4, 0), 14, .12); }
            // A paper lantern leaves for the sky.
            if (free >= 0) {
                double t = span(age, free, free + 150), big = (last ? 1.5 : .9) * pop(span(age, free, free + 12)) * (1 - span(age, free + 125, free + 150));
                if (t < 1 && big > .03) {
                    V at = new V(1.4 * Math.sin(t * 5 + c.seed() % 7), top + 1.2 + 24 * Math.pow(t, 1.3), 2.6 * t);
                    Quat turn = Props.turn(age * .03).mul(Quat.axis(V.FORWARD, .12 * Math.sin(age * .09)));
                    c.model(16, Look.block("ochre_froglight"), at, new V(.8, .95, .8).mul(big), turn);
                    c.model(17, Look.block("orange_stained_glass"), at, new V(.96, 1.02, .96).mul(big), turn);
                    c.model(18, Look.block("stripped_birch_wood"), at.add(new V(0, -.54 * big, 0)), new V(.6, .07, .6).mul(big), turn);
                }
            }
        }
    }
    /** The light in somebody's hands. The anchor follows the carrier; its value is how much is left. */
    static final class Carried extends TrackedEffect {
        Carried(Anchor anchor) { super(anchor, VfxRuntime.MAX_DURATION, 8); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double left = Math.clamp(anchor.value, 0, 1), size = (.26 + .5 * left) * (1 - closing) * Math.min(1, .2 + age / 6.0);
            V at = new V(-.62, 1.02 + .05 * Math.sin(age * .2), .72);
            c.model(0, Props.wood("polished_blackstone"), at, new V(.4, .1, .4).mul(1 - closing), Props.turn(.3));
            flame(c, 1, at.add(new V(0, .04, 0)), size, age, anchor.phase);
            // Seen from behind and from afar: a small sun above the head, as bright as the flame.
            c.model(5, Look.block(left > .4 ? "ochre_froglight" : "magma_block"), new V(0, 2.7 + .06 * Math.sin(age * .13), 0), (.12 + .22 * left) * (1 - closing), Quat.axis(new V(1, 1, 0).unit(), age * .1));
            if (age % 5 == 0) c.point(Layer.BODY, Paint.of(left < .3 ? ParticleKind.SMOKE : ParticleKind.SMALL_FLAME), at.add(new V(0, .5, 0)));
        }
    }
    /** Wind one can see: first leaves start to tremble, then long streaks sweep over the road along +z. */
    static final class Wind implements Effect {
        @Override public int duration() { return GUST + BLOW; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            double blow = span(age, GUST - 4, GUST + BLOW);
            for (int i = 0; i < 9; i++) {
                double lane = (i - 4) * 1.7 + jitter(c.seed(), i), high = .5 + 2 * noise(c.seed(), i + 20), run = span(age, GUST - 6 + i % 4 * 2, GUST + 13 + i % 4 * 2);
                if (age < GUST) {
                    double lift = span(age, i, GUST);
                    c.model(i, Look.block(i % 2 == 0 ? "oak_leaves" : "azalea_leaves").shaded(), new V(lane * .8, .12 + .7 * lift * noise(c.seed(), i), -5 - i % 3 + .2 * Math.sin(age * 1.4 + i)), .22 * Math.min(1, age / 5.0), Quat.axis(scatter(2, i), age * .3 * lift));
                } else c.model(i, Look.block(i % 2 == 0 ? "oak_leaves" : "azalea_leaves").shaded(), new V(lane * .8, .5 + high + .6 * Math.sin(age * .5 + i), -5 - i % 3 + 26 * blow), .22 * (1 - in(blow)), Quat.axis(scatter(2, i), age * .9));
                if (run > 0 && run < 1) {
                    double length = 6 * swell(run);
                    c.model(12 + i * 2, Look.panel((int) (150 * swell(run)) << 24 | 0xEAF4F6), new V(lane, high + .25 * Math.sin(run * 6 + i), -11 + 24 * run), new V(.07, length, 1), orient(V.FORWARD, V.UP));
                }
            }
            if (age == 2) c.sound(Layer.WARNING, "block.azalea_leaves.step", 1, .6f);
            if (age == 6) c.sound(Layer.WARNING, "entity.breeze.inhale", .8f, .7f);
            if (age == GUST - 4) c.sound(Layer.IMPACT, "entity.breeze.wind_burst", 1, .6f);
        }
    }
}
