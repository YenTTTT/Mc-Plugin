package com.customrpg.talents.series.assassin;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** A straw man in black clothes with a wide hat. It rises at its owner's back, stands in for them, and falls in two. */
final class StrawVfx extends TrackedEffect {
    /** Stages of the anchor; its value is how hard the dummy is being shaken. */
    static final int CARRIED = 0, PLANTED = 1, CLEFT = 2, FALLEN = 24;
    private static final Look STRAW = Look.block("hay_block[axis=y]"), HAT = Look.block("stripped_bamboo_block[axis=x]"), POLE = Look.block("stripped_spruce_log[axis=y]"), COAT = Look.block("black_wool"), SASH = Figure.SCARF, INK = Figure.SKIN;
    private static final V WAIST = new V(0, .98, 0), DOWN = new V(.80, -.60, 0);
    private int stage, since;

    StrawVfx(Anchor anchor, int ticks) { super(anchor, ticks + 12, 10); }

    /** Where the pieces of one half are: moved, and turned around the waist. */
    private record Half(V shift, Quat turn, double size) {
        V at(V p) { return WAIST.add(turn.rotate(p.sub(WAIST)).mul(size)).add(shift); }
    }
    private static void box(Canvas c, int slot, Look look, Half half, V at, V size, Quat own) { if (half.size > .03) c.model(slot, look, half.at(at), size.mul(half.size), half.turn.mul(own)); }
    private static void beam(Canvas c, int slot, Look look, Half half, V a, V b, double width) { if (half.size > .03) c.beam(slot, look, half.at(a), half.at(b), width * half.size); }

    @Override protected void draw(int age, double closing, Canvas c) {
        if (stage != anchor.phase) { stage = anchor.phase; since = age; }
        int t = age - since;
        double rise = stage == CARRIED ? pop(span(age, 0, 7)) : 1, sway = .05 * Math.sin(age * .21) + .22 * anchor.value * Math.sin(age * 1.7), wobble = .35 * (1 - out(span(age, 3, 14))) * Math.sin(age * .9);
        if (stage == CLEFT) { cleft(c, t); return; }
        // At the end the pole gives way and the coat sinks in a heap.
        double sink = in(closing);
        Quat turn = Quat.axis(V.FORWARD, sway + wobble).mul(Quat.axis(new V(1, 0, 0), .9 * sink));
        Half upper = new Half(new V(0, -1.4 * (1 - rise) - .75 * sink, 0), turn, 1 - .75 * sink), lower = new Half(new V(0, -1.4 * (1 - rise) - .6 * sink, 0), Quat.axis(V.FORWARD, .4 * (sway + wobble)), 1 - .8 * sink);
        lower(c, lower); upper(c, upper, age);
        if (age == 0) { c.sound(Layer.IMPACT, "block.grass.break", .8f, .8f); c.sound(Layer.BODY, "item.armor.equip_leather", .8f, .9f); }
        if (stage == CARRIED && age % 3 == 0) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "hay_block"), VfxMath.polar(1.0, age * 1.9, .35).add(new V(0, 0, Straw.BEHIND)));
        if (stage == PLANTED && t == 0) { debris(c, 40, STRAW, 5, new V(0, .1, 0), .12, .2, 0, .1); c.sound(Layer.IMPACT, "block.wood.place", .7f, .7f); }
        if (anchor.value > .95) { c.sound(Layer.BODY, "block.grass.hit", .7f, .8f); for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "hay_block"), new V(.3 * jitter(c.seed() + age, i), 1.2, .25)); }
    }
    private static void lower(Canvas c, Half half) {
        box(c, 0, POLE, half, new V(0, .5, 0), new V(.10, 1.0, .10), Quat.IDENTITY);
        for (int i = 0; i < 4; i++) { V out = VfxMath.polar(1, i * Math.PI / 2 + .6, 0); beam(c, 1 + i, STRAW, half, out.mul(.10).add(new V(0, 1.0, 0)), out.mul(.34).add(new V(0, .34 + .07 * (i % 2), 0)), .20); }
        box(c, 5, SASH, half, new V(0, .95, 0), new V(.50, .10, .36), Quat.IDENTITY);
    }
    private static void upper(Canvas c, Half half, int age) {
        box(c, 6, COAT, half, new V(0, 1.24, 0), new V(.48, .50, .30), Quat.IDENTITY);
        for (int i = 0; i < 2; i++) {
            int side = i * 2 - 1;
            beam(c, 7 + i, COAT, half, new V(side * .20, 1.40, 0), new V(side * .56, 1.36, 0), .22);
            beam(c, 9 + i, STRAW, half, new V(side * .54, 1.37, 0), new V(side * .80, 1.24, .02), .14);
            box(c, 11 + i, INK, half, new V(side * .085, 1.70, .19), new V(.10, .035, .02), Quat.axis(V.FORWARD, side * .5));
        }
        box(c, 13, STRAW, half, new V(0, 1.68, 0), new V(.36, .38, .36), Quat.IDENTITY);
        box(c, 14, HAT, half, new V(0, 1.88, 0), new V(.94, .06, .94), Quat.axis(V.UP, .785));
        box(c, 15, HAT, half, new V(0, 1.885, 0), new V(.94, .06, .94), Quat.IDENTITY);
        box(c, 16, HAT, half, new V(0, 1.98, 0), new V(.44, .16, .44), Quat.axis(V.UP, .4));
        beam(c, 17, SASH, half, new V(.10, 1.52, -.17), new V(.22 + .08 * Math.sin(age * .23), 1.10, -.44), .11);
    }
    /** One clean cut. For two ticks nothing happens, then the upper half slides off. */
    private void cleft(Canvas c, int t) {
        double slide = smooth(span(t, 2, 8)), fall = in(span(t, 4, 14)), gone = in(span(t, 16, FALLEN)), lean = out(span(t, 3, 12));
        lower(c, new Half(new V(0, -.35 * fall, -.10 * lean), Quat.axis(V.FORWARD, .35 * lean), 1 - gone));
        upper(c, new Half(DOWN.mul(.75 * slide).add(new V(.45 * fall, -.38 * fall, .1 * fall)), Quat.axis(V.FORWARD, -1.45 * fall), 1 - gone), t);
        double thin = 1 - in(span(t, 1, 8));
        if (thin > .02) c.beam(20, Figure.STEEL, WAIST.sub(DOWN.mul(1.5 * out(span(t, -1, 2)))).add(new V(0, .1, .2)), WAIST.add(DOWN.mul(1.5)).add(new V(0, .1, .2)), .07 * thin);
        debris(c, 24, STRAW, 9, WAIST.add(new V(0, .3, 0)), .15, .27, t, .15 * (1 - span(t, 12, 20)) + .004);
        if (t == 0) {
            for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "hay_block"), WAIST.add(scatter(c.seed(), i).mul(.45)));
            c.sound(Layer.IMPACT, "entity.player.attack.sweep", .8f, .9f); c.sound(Layer.IMPACT, "block.grass.break", 1, .6f); c.sound(Layer.BODY, "block.bamboo.break", .8f, .8f);
        }
    }
}
