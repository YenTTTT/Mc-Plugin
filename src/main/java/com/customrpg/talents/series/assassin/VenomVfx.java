package com.customrpg.talents.series.assassin;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Poison is the one colour this branch does not wear itself: it runs along the blades and shows under the skin of others. */
final class VenomVfx {
    private VenomVfx() {}
    static final Look FRESH = Look.block("lime_concrete"), DARK = Look.block("green_concrete"), GLASS = Look.block("lime_stained_glass");
    private static final int DROP = 0x7BE02A;
    private static final VfxShapes.Blade DAGGER = VfxShapes.Blade.of("light_gray_concrete", "white_concrete", "gray_glazed_terracotta", "black_concrete");

    /** A vial is emptied over two crossed daggers, then they hang at the back of the belt and drip. */
    static final class Coat extends TrackedEffect {
        static final int POUR = 13, STOW = 9;
        Coat(Anchor anchor, int ticks) { super(anchor, ticks + 10, 9); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double rise = pop(span(age, 0, 5)), stow = smooth(span(age, POUR, POUR + STOW)), wet = smooth(span(age, 4, POUR)), size = (.95 - .15 * stow) * Math.min(1, rise) * (1 - closing);
            if (size < .06) return;
            for (int i = 0; i < 2; i++) {
                int hand = i * 2 - 1;
                // From before the belly round the hip to the back.
                double turn = hand * (.62 + (Math.PI - 1.25) * stow), far = .82 - .46 * stow;
                V grip = new V(Math.sin(turn) * far, .98 - .02 * stow - .2 * (1 - Math.min(1, rise)), Math.cos(turn) * far);
                V way = new V(-hand * .85, .30 - 1.02 * stow, .30 - .42 * stow).unit(), face = stow < .5 ? V.FORWARD : V.FORWARD.mul(-1), tip = grip.add(way.mul(size * .88));
                sword(c, i * 5, DAGGER, grip, way, face, size);
                if (wet > .02) c.beam(10 + i, age < POUR + 4 ? FRESH : i == 0 ? FRESH : DARK, grip.add(way.mul(size * .2)), grip.add(way.mul(size * (.2 + .7 * wet))), .075 * (1 - closing));
                int beat = (age + i * 9) % 18, fall = beat - 9;
                if (age > POUR - 4 && beat < 9) c.model(12 + i, FRESH, tip, new V(.05, .06 + .010 * beat, .05), Quat.IDENTITY);
                else if (age > POUR - 4 && tip.y() - .045 * fall * fall > .05) c.model(12 + i, FRESH, tip.sub(new V(0, .045 * fall * fall, 0)), new V(.05, .14, .05), Quat.IDENTITY);
                else if (age > POUR && beat % 9 == 6) c.point(Layer.BODY, Paint.dust(DROP, .7f), new V(tip.x(), .06, tip.z()));
            }
            if (age < POUR + 5) {
                // The vial tips over, runs dry and is thrown away.
                double tilt = 2.3 * smooth(span(age, 1, 6)), toss = span(age, POUR - 3, POUR + 5);
                V at = new V(.10 + 1.1 * toss, 1.36 + .5 * swell(toss) - 1.0 * toss * toss, .86 + .3 * toss);
                Quat turn = Quat.axis(V.FORWARD, tilt + 5 * toss);
                double tall = Math.min(1, rise) * (1 - .6 * in(toss));
                c.model(14, toss > 0 ? Look.block("glass") : GLASS, at, new V(.15, .20, .15).mul(tall), turn);
                c.model(15, Figure.SKIN, at.add(turn.rotate(new V(0, .15 * tall, 0))), new V(.07, .09, .07).mul(tall), turn);
                double pour = span(age, 5, 7) * (1 - span(age, POUR - 4, POUR - 2));
                if (pour > .05) c.beam(16, FRESH, at.add(turn.rotate(new V(0, .2, 0))), new V(0, 1.08, .8), .05 * pour);
            }
            if (age == 2) c.sound(Layer.IMPACT, "item.bottle.empty", .8f, 1.3f);
            if (age == 5) c.sound(Layer.BODY, "block.honey_block.slide", .7f, 1.5f);
            if (age == POUR) c.sound(Layer.IMPACT, "item.armor.equip_chain", .6f, 1.5f);
        }
    }

    /** One vein for every dose, creeping up the body. When all are there they glow: now is the moment. */
    static void veins(Canvas c, MarkField.Spot spot, int age) {
        boolean ripe = spot.count >= Venom.MOST;
        double skin = spot.width / 2 + .03, turn = noise(spot.seed, 0) * 6;
        for (int i = 0; i < spot.count; i++) {
            boolean young = i == spot.count - 1 && spot.since < 6;
            double grow = young ? out(span(spot.since, -1, 6)) : 1, a = turn + i * Math.PI * 2 / Venom.MOST, lean = .75 * (i % 2 == 0 ? 1 : -1), high = .62 + .22 * noise(spot.seed, i + 3);
            double beat = ripe ? .75 + .25 * Math.sin(age * .7 + i) : 1, thick = (.055 + .03 * spot.width) * (spot.left < .25 ? .4 + 2.4 * spot.left : 1);
            V foot = VfxMath.polar(skin, a - lean, spot.height * .05), knee = VfxMath.polar(skin + .03, a + lean * .35, spot.height * (.05 + high * .5 * grow)), top = VfxMath.polar(skin - .03, a - lean * .6, spot.height * (.05 + high * grow));
            c.beam(i * 2, young ? FRESH : DARK, foot, knee, thick);
            c.beam(i * 2 + 1, ripe || young ? FRESH : DARK, knee, top, thick * .75 * beat);
        }
        if (spot.since == 0) c.sound(Layer.BODY, ripe ? "block.brewing_stand.brew" : "entity.puffer_fish.sting", ripe ? .7f : .3f, ripe ? 1.6f : 1 + spot.count * .15f);
    }

    /** All veins tear open at once, and a drop flies to everybody who stands too close. */
    static final class Burst implements Effect {
        static final int FLIGHT = 7, DROPS = 8;
        private final double height, width; private final List<V> others;
        /** The others are the hearts of whoever gets a drop, measured from the feet of the victim. */
        Burst(double height, double width, List<V> others) { this.height = height; this.width = width; this.others = others; }
        @Override public int duration() { return FLIGHT + 14; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            V heart = new V(0, height * .55, 0);
            double open = out(span(age, -1, 5)), tail = in(span(age, 3, 13));
            for (int i = 0; i < Venom.MOST; i++) {
                // Whips of poison: out of the body, up and over.
                double a = i * Math.PI * 2 / Venom.MOST + noise(c.seed(), 1) * 6, reach = width / 2 + 1.15 + .5 * noise(c.seed(), i + 2);
                V low = heart.add(VfxMath.polar(width * .4, a, 0)), knee = heart.add(VfxMath.polar(reach * .8, a + .2, height * .42)), end = heart.add(VfxMath.polar(reach * 1.25, a + .45, -height * .30));
                for (int s = 0; s < 3; s++) {
                    double from = Math.max(tail, s / 3.0), to = Math.min(open, (s + 1) / 3.0);
                    if (to - from > .02) c.beam(i * 3 + s, (i + s) % 2 == 0 ? FRESH : DARK, bend(low, knee, end, from), bend(low, knee, end, to), (.19 - .045 * s) * (1 - .5 * tail));
                }
            }
            for (int i = 0; i < others.size(); i++) {
                double t = span(age, 0, FLIGHT), before = Math.max(0, t - .22);
                if (age > FLIGHT) break;
                V at = fly(heart, others.get(i), t);
                c.model(20 + i * 2, FRESH, at, .24, Quat.axis(new V(1, 1, 0).unit(), age * .6));
                if (t > .05) c.beam(21 + i * 2, DARK, fly(heart, others.get(i), before), at, .12);
            }
            debris(c, 40, FRESH, 7, heart, .17, .26, age, .17 * (1 - span(age, 9, 17)) + .004);
            if (age == 0) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, heart, 10, .35);
                c.sound(Layer.IMPACT, "block.slime_block.break", .9f, .7f); c.sound(Layer.IMPACT, "entity.puffer_fish.blow_out", .7f, .8f); c.sound(Layer.BODY, "entity.player.attack.crit", .6f, .7f);
            }
        }
        private static V bend(V a, V b, V c, double t) { return a.lerp(b, t).lerp(b.lerp(c, t), t); }
        private static V fly(V from, V to, double t) { return from.lerp(to, t).add(new V(0, 1.1 * swell(t), 0)); }
    }
}
