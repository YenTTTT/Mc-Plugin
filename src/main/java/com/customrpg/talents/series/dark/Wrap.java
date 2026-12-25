package com.customrpg.talents.series.dark;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.dark.DarkVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The hanging night is rolled up like a bale of cloth, with everybody inside, tied with thread, and falls open again. */
final class Wrap implements Effect {
    /** Ticks until it is closed, and how far beside the cloth it still catches somebody. */
    static final int ROLL = 8;
    static final double NEAR = 2.2;
    private static final int FOLDS = 8, TIE = 6;
    /** Where it is tied, as a share of its height. */
    private static final double NECK = .84;
    private static final double GIRTH = 1.2, TALL = 2.55;
    private final double half, middle; private final int hold;
    /** The cloth hangs along local x; middle is where on it the bale is made. */
    Wrap(double half, double middle, int hold) { this.half = half; this.middle = middle; this.hold = hold; }
    @Override public int duration() { return ROLL + hold + 16; }
    /** An edge between two folds, at a share of the height. First a line of cloth, then a sack that is narrow where it is tied. */
    private V edge(int i, double up, int age) {
        double u = i * 2.0 / FOLDS - 1, roll = smooth(span(age, 0, ROLL)), open = out(span(age, ROLL + hold, ROLL + hold + 7));
        double kick = age > ROLL && open == 0 ? .1 * Math.sin(age * 1.3 + i * 2.1) * (1 - span(age, ROLL, ROLL + hold)) : 0;
        double neck = up > NECK ? .3 + .5 * span(up, NECK, 1) : 1 - .7 * in(span(up, .45, NECK)), girth = GIRTH * (1 + .12 * (1 - up)) * (1 + (neck - 1) * roll) + kick;
        V line = new V(u * half - middle, up * Veil.TALL, i % 2 == 0 ? .27 : -.27), sack = VfxMath.polar(girth, u * Math.PI + (1 - roll) * 1.4, up * TALL);
        // Along an arc: both ends swing round, the middle hardly moves.
        V at = line.lerp(sack, roll).add(new V(0, 0, -Math.abs(u) * half * .55 * swell(roll) * (u > 0 ? 1 : -1)));
        if (open == 0) return at;
        V flat = VfxMath.polar(GIRTH * .8 + up * TALL * .95, u * Math.PI, .05 + .03 * (i % 2));
        return at.lerp(flat, open);
    }
    @Override public void frame(int age, Canvas c) {
        double gone = in(span(age, ROLL + hold + 7, duration() - 1)), tied = pop(span(age, ROLL, ROLL + 3)) * (1 - out(span(age, ROLL + hold, ROLL + hold + 3)));
        for (int i = 0; i < FOLDS; i++) for (int part = 0; part < 2; part++) {
            double low = part == 0 ? 0 : NECK, high = part == 0 ? NECK : 1;
            V a = edge(i, low, age), b = edge(i + 1, low, age), a2 = edge(i, high, age), b2 = edge(i + 1, high, age);
            V bottom = a.lerp(b, .5), top = a2.lerp(b2, .5), along = top.sub(bottom), across = b.sub(a).add(b2.sub(a2)).mul(.5);
            if (along.length() > .02 && across.length() > .02 && gone < .97) c.model(i * 2 + part, i % 2 == 0 ? Veil.LIT : Veil.DIM, bottom.lerp(top, .5), new V(Math.max(b.sub(a).length(), b2.sub(a2).length()), along.length(), 1).mul(1 - gone), orient(along, across.cross(along)));
        }
        for (int i = 0; i < 2; i++) {
            // One thread around the neck, one around the belly.
            double y = i == 0 ? TALL * NECK : TALL * .36, girth = i == 0 ? GIRTH * .36 : GIRTH * 1.06, wide = .075 * tied;
            if (tied > .05) ring(c, 20 + i * TIE, age < ROLL + 5 ? HOT : THREAD, new V(0, y, 0), new V(.06 - .12 * i, 1, .05), girth * (1 + .5 * (1 - tied)), TIE, wide, .3);
        }
        // A bow on top, so that it is a proper parcel.
        if (tied > .05) for (int s = -1; s <= 1; s += 2) {
            V knot = new V(0, TALL * NECK, GIRTH * .4);
            c.model(s < 0 ? 32 : 33, HOT, knot.add(new V(s * .2 * tied, .08, .03)), new V(.34 * tied, .16 * tied, .07), Quat.axis(V.FORWARD, s * .5));
            c.model(s < 0 ? 34 : 35, THREAD, knot.add(new V(s * .13 * tied, -.17, .04)), new V(.07, .36 * tied, .05), Quat.axis(V.FORWARD, s * .35));
        }
        if (age >= ROLL + hold) for (int i = 0; i < 5; i++) scrap(c, 36 + i, scatter(c.seed(), i).scale(new V(1.1, .3, 1.1)).add(new V(0, 1.6, 0)), age - ROLL - hold - i % 3, i);
        if (age == 0) { c.sound(Layer.WARNING, "item.armor.equip_elytra", 1f, .7f); c.sound(Layer.BODY, "entity.phantom.flap", .8f, .6f); }
        if (age == ROLL) {
            c.sound(Layer.IMPACT, "item.lead.tied", 1f, .7f); c.sound(Layer.IMPACT, "block.wool.fall", 1f, .5f); c.sound(Layer.BODY, "item.crossbow.loading_end", .7f, .6f);
            for (int i = 0; i < 14; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.SMOKE, VfxMath.polar(1, i * .45, .1), .14), VfxMath.polar(GIRTH, i * .45, .15));
        }
        if (age == ROLL + hold) { c.sound(Layer.BODY, "item.armor.equip_elytra", .8f, 1f); c.sound(Layer.IMPACT, "item.lead.untied", .7f, .9f); }
    }
}
