package com.customrpg.talents.series.storm;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * Current in somebody's body: coils run up from the feet, then two crooked wings of lightning stand behind the
 * shoulders. Three copper lamps at the hip count the hits; the third lights them all and they go off together.
 * The anchor's phase is the number of hits so far.
 */
final class SurgeVfx extends TrackedEffect {
    static final int LAMPS = 3, MODELS = 15;
    private static final int RISE = 12, COILS = 3, SIDES = 7, TAIL = 8;
    private static final Look LIT = Look.block("waxed_copper_bulb[lit=true,powered=false]"), OUT = Look.block("waxed_oxidized_copper_bulb[lit=false,powered=false]");
    private final boolean half;
    private int seen, change = -100;
    /** Half is what stays with somebody who gave it away: one wing pair of half the size. */
    SurgeVfx(Anchor anchor, int life, boolean half) { super(anchor, life + TAIL, TAIL); this.half = half; }
    @Override protected void draw(int age, double closing, Canvas c) {
        if (anchor.phase != seen) { seen = anchor.phase; change = age; }
        int t = age - change; double part = half ? .62 : 1, fade = 1 - in(closing);
        boolean off = seen > 0 && seen % LAMPS == 0 && t < 8;
        if (age < RISE + 4) coils(c, age);
        lamps(c, age, t, off, part * fade);
        if (age >= RISE - 2) wings(c, age, off ? t : 100, part * fade * pop(span(age, RISE - 2, RISE + 6)));
        if (age % 6 == 0 && age > RISE) c.point(Layer.DECORATION, Paint.of(ParticleKind.ELECTRIC), new V(.4 * jitter(age, 1), .1, -.3));
        if (age == 0) { c.sound(Layer.WARNING, "block.copper_bulb.turn_on", .9f, .7f); c.sound(Layer.BODY, "entity.breeze.charge", .6f, 1.1f); }
        if (age == RISE) { c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", .5f, 1.6f); c.sound(Layer.IMPACT, "item.trident.riptide_1", .4f, 1.8f); wave(c, Layer.BODY, ParticleKind.ELECTRIC, new V(0, .1, 0), 10, .2); }
        if (t == 0 && !off) c.sound(Layer.BODY, "block.copper_bulb.turn_on", .4f, 1.1f + .25f * (seen % LAMPS));
        if (closing > 0 && closing <= 1.01 / TAIL) c.sound(Layer.BODY, "block.copper_bulb.turn_off", .8f, .6f);
    }
    /** They stay below the eyes and far enough out to look over them. */
    private void coils(Canvas c, int age) {
        for (int i = 0; i < COILS; i++) {
            int t = age - i * 3;
            if (t < 0 || t >= RISE - 2) continue;
            double up = out(t / (double) (RISE - 2));
            Volt.bow(c, 40 + i * SIDES, 1.45 - .35 * up, 360, SIDES, .1 + 1.05 * up, .18, .11 * (1 - .6 * up), t < 2 ? Volt.WHITE : (i % 2 == 0 ? Pole.PLUS : Pole.MINUS).bright, 0, c.seed() + i * 9L + t / 4);
        }
    }
    private void lamps(Canvas c, int age, int t, boolean off, double size) {
        int lit = off ? LAMPS : seen % LAMPS;
        for (int i = 0; i < LAMPS; i++) {
            double born = pop(span(age, 4 + i * 2, 11 + i * 2)), kick = off ? .5 * swell(t / 8.0) : i == lit - 1 && t < 6 ? .16 * swell(t / 6.0) : 0;
            double a = i * Math.PI * 2 / LAMPS + .06 * age, wide = .21 * size * born * (1 + kick);
            if (wide > .02) c.model(i, off && t < 3 ? Volt.WHITE : i < lit ? LIT : OUT, VfxMath.polar(1.15 + kick * .5, a, .72 + .05 * Math.sin(age * .14 + i * 2)), wide, Quat.axis(V.UP, a));
        }
    }
    /** Six slots a side, of two shapes. A wing is two crooked bolts that change their way every four ticks. */
    private void wings(Canvas c, int age, int flash, double size) {
        if (size < .05) return;
        int shape = age / 4; double beat = 1 + .35 * (flash < 8 ? swell(flash / 8.0) : 0) + .06 * Math.sin(age * .3);
        for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 2; i++) {
            double reach = (1.35 - .4 * i) * size * beat, rise = (.95 - .75 * i) * size;
            Pole pole = side < 0 ? Pole.PLUS : Pole.MINUS;
            V before = new V(side * .14, 1.24 - .2 * i, -.3);
            for (int k = 1; k <= 3; k++) {
                // First up, then down, then up again: a bolt and not a feather.
                double t = k / 3.0, kink = (k == 1 ? .17 : k == 2 ? -.12 : .04) * size * (.7 + .6 * noise(shape, i * 3 + k));
                V next = new V(side * (.14 + reach * (t + (k == 2 ? -.06 : 0))), 1.24 - .2 * i + rise * t * t + kink, -.3 - .25 * t);
                c.beam(4 + shape % 2 * 12 + (side + 1) / 2 * 6 + i * 3 + k - 1, flash < 3 ? Volt.WHITE : pole.bright, before, next, (.13 - .035 * k) * size);
                before = next;
            }
        }
    }
}
