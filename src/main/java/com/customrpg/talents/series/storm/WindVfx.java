package com.customrpg.talents.series.storm;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * A whirlwind built like the friction machines of old: a ring of alternating metal plates runs round the calm eye,
 * wind is dragged along low over the ground and high over the heads, and nothing at all at the height of the eyes.
 */
final class WindVfx extends TrackedEffect {
    /** Ticks of half a turn: then the wind rubs, and everybody in it is charged once more. */
    static final int HALF = 20;
    static final double SPEED = Math.PI / HALF, EYE = 2;
    static final int MODELS = 41;
    private static final int PLATES = 8, LOW = 3, HIGH = 2, PIECES = 5, SCRAPS = 8, TAIL = 10;
    private static final Look WIND = Look.block("white_stained_glass"), PALE = Look.block("light_gray_stained_glass");
    private static final Look[] SCRAP = {Look.block("oxidized_copper"), Look.block("oak_leaves"), Look.block("dirt"), Look.block("raw_gold_block")};
    private final int life, spin; private final double radius;
    /** Spin is 1 or -1. */
    WindVfx(Anchor anchor, int life, int spin, double radius) { super(anchor, life + TAIL, TAIL); this.life = life; this.spin = spin; this.radius = radius; }
    @Override public int modelBudget() { return 56; }
    @Override protected void draw(int age, double closing, Canvas c) {
        // It gathers speed, and when it lets go everything flies apart.
        double turn = spin * SPEED * (age - 6 * (1 - Math.exp(-age / 6.0))), free = out(closing);
        int rub = age % HALF; boolean hot = age >= HALF && rub < 3 && closing == 0;
        for (int i = 0; i < PLATES; i++) {
            double size = pop(span(age, i % 5, 6 + i % 5)) * (1 - in(closing));
            if (size < .03) continue;
            double a = turn + i * Math.PI * 2 / PLATES;
            Pole pole = i % 2 == 0 ? Pole.PLUS : Pole.MINUS;
            c.model(i, hot ? pole.bright : pole.metal, VfxMath.polar(EYE + free * 1.4, a, .09 + (hot ? .06 : 0)), new V(.34, .13, .84).mul(size), Quat.axis(V.UP, a + Math.PI / 2));
        }
        for (int i = 0; i < LOW; i++) ribbon(c, 10 + i * PIECES, i % 2 == 0 ? WIND : PALE, turn * 1.15 + i * Math.PI * 2 / LOW, EYE + .9, radius + free * 2, .2, 1.05, .34, age - i * 2, closing);
        for (int i = 0; i < HIGH; i++) ribbon(c, 30 + i * PIECES, i == 0 ? WIND : PALE, turn * .9 + 1 + i * Math.PI, radius * .92, 2.6 + free * 2, 3.15, 3.7, .24, age - 6 - i * 3, closing);
        // Rubbing: the current runs once round outside, where the enemies hang.
        if (hot) Volt.bow(c, 60, 3.6 + rub * .35, 360, 12, .75, .55, .1, rub == 0 ? Volt.WHITE : (age / HALF % 2 == 0 ? Pole.MINUS : Pole.PLUS).bright, rub * .25, c.seed() + age / HALF);
        // What lay about flies along, tumbling, each at its own height, and is flung away at the end.
        for (int i = 0; i < SCRAPS; i++) {
            double size = (.14 + .12 * noise(c.seed(), i)) * out(span(age, 3 + i, 12 + i)) * (1 - in(closing));
            if (size < .02) continue;
            double a = turn * (.8 + .5 * noise(c.seed(), i + 20)) + i * 2.4, r = 2.9 + (radius - 3.2) * noise(c.seed(), i + 40) + free * 3;
            c.model(50 + i, SCRAP[i % SCRAP.length], VfxMath.polar(r, a, .35 + 2.1 * span(age, 3 + i, 40 + i) * noise(c.seed(), i + 60) + .15 * Math.sin(age * .2 + i)), new V(size, size * .5, size * 1.3), Quat.axis(scatter(c.seed(), i), age * .35));
        }
        if (closing == 0) for (int i = 0; i < 3; i++) {
            double a = turn + noise(c.seed() + age, i) * Math.PI * 2, r = EYE + .6 + (radius - EYE - .6) * noise(c.seed() + age, i + 9);
            c.point(Layer.DECORATION, Paint.moving(i == 0 ? ParticleKind.SMALL_GUST : i == 1 ? ParticleKind.POOF : ParticleKind.ELECTRIC, VfxMath.polar(1, a + spin * Math.PI / 2, .08), .25), VfxMath.polar(r, a, .2));
        }
        if (age == 0) { c.sound(Layer.WARNING, "entity.breeze.inhale", .7f, .8f); c.sound(Layer.BODY, "block.copper.place", .8f, .6f); }
        if (age % HALF == 8 && closing == 0) c.sound(Layer.BODY, "entity.breeze.whirl", .7f, .8f + .15f * (age / HALF));
        if (hot && rub == 0) { c.sound(Layer.IMPACT, "item.axe.scrape", .8f, 1.1f + .2f * (age / HALF)); c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", .3f, 1.7f); }
        if (closing > 0 && closing <= 1.01 / TAIL) { c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .8f, .9f); wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .15, 0), 16, .32); }
    }
    /** One slot per piece. A band of wind that winds from one radius and height to another, thin at both ends. */
    private void ribbon(Canvas c, int slot, Look look, double head, double near, double far, double low, double high, double width, int age, double closing) {
        double grown = out(span(age, 0, 9));
        if (grown <= 0) return;
        V before = null;
        for (int i = 0; i <= PIECES; i++) {
            double t = i / (double) PIECES;
            V next = VfxMath.polar(near + (far - near) * t, head - spin * 1.9 * t * grown, low + (high - low) * t * t);
            if (i > 0) {
                V along = next.sub(before);
                double w = width * swell((i - .5) / PIECES * .8 + .1) * grown * (1 - closing);
                if (w > .01) c.model(slot + i - 1, look, before.lerp(next, .5), new V(w * .25, w, along.length()), Quat.look(along));
            }
            before = next;
        }
    }
}
