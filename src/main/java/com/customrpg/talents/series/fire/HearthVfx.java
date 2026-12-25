package com.customrpg.talents.series.fire;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Dinner around the stove: bricks, coals, a black pot with soup in it, stools for four. */
final class HearthVfx {
    private HearthVfx() {}
    /** The coals need this long for their way. */
    static final int SWEEP = 14;
    private static final Look BRICK = Look.block("bricks"), POT = Look.block("cauldron"), SOUP = Look.block("orange_terracotta"), TOFU = Look.block("smooth_quartz"), GREENS = Look.block("lime_terracotta"), STOOL = Look.block("spruce_slab"),
            CLOTH = Look.block("red_wool"), LANTERN = Look.block("lantern"), COAL = Look.block("magma_block"), HOT = Look.block("shroomlight"), CRUST = Look.block("blackstone"), FLAME = Look.block("fire");
    /** How far the coals have rolled, as a share of their way. */
    static double rolled(double age) { double q = 1 - span(age, 0, SWEEP); return 1 - q * q; }
    /** Half the width of the sweep there. */
    static double width(double share) { return 1.2 + .9 * share; }

    /** Whom the warmth reached, as places in the world. The combat clock writes, the steam goes there. */
    static final class Company { final List<V> guests = new ArrayList<>(); int served; }

    /** The hearth itself. Phase 1 means it was kicked over: pot and coals are gone at once, the rest falls apart. */
    static final class Hearth extends TrackedEffect {
        private final double radius; private final Company company;
        private int served;
        Hearth(Anchor anchor, double radius, Company company, int ticks) { super(anchor, ticks + 10, 10); this.radius = radius; this.company = company; }
        @Override protected void draw(int age, double closing, Canvas c) {
            boolean kicked = anchor.phase == 1;
            double left = 1 - in(closing);
            for (int i = 0; i < 5; i++) {
                double a = i * Math.PI * 2 / 5 + .3, up = pop(span(age, i, i + 6)), out = kicked ? .5 * out(closing) : 0;
                c.model(i, BRICK, VfxMath.polar(.5 + out, a, .15 * up), new V(.46, .3 * up + .01, .22).mul(left + .01), Quat.axis(V.UP, a + out));
            }
            if (!kicked) {
                double lit = out(span(age, 4, 12)) * left;
                for (int i = 0; i < 3; i++) c.model(5 + i, (age / 9 + i) % 3 == 0 ? HOT : COAL, VfxMath.polar(.2, i * 2.09, .13), (.24 + .02 * Math.sin(age * .2 + i)) * lit + .01, Quat.axis(new V(.4, 1, .2), i));
                for (int i = 0; i < 3; i++) { double tall = (.42 + .1 * Math.sin(age * .5 + i * 2)) * lit; if (tall > .04) c.model(8 + i, FLAME, VfxMath.polar(.47, i * 2.09 + 1, .1 + tall / 2), tall, Quat.axis(V.UP, i + age * .05)); }
                // The pot comes down on the stove and settles; the soup simmers.
                double fall = in(span(age, 2, 8)), y = .24 + .45 * (1 - fall) + .05 * swell(span(age, 8, 13)), wobble = .1 * (1 - span(age, 8, 20)) * Math.sin(age * 1.3) + .012 * Math.sin(age * .9);
                Quat tilt = Quat.axis(V.FORWARD, wobble);
                V pot = new V(0, y + .36, 0);
                double made = pop(span(age, 0, 5)) * left;
                c.model(11, POT, pot, .72 * made + .01, tilt);
                c.model(12, SOUP, pot.add(tilt.rotate(new V(0, .24, 0))), new V(.6, .05, .6).mul(made + .01), tilt);
                for (int i = 0; i < 3; i++) c.model(13 + i, i == 1 ? GREENS : TOFU, pot.add(VfxMath.polar(.17, i * 2.1 + age * .02, .28 + .025 * Math.sin(age * .35 + i * 2))), .11 * made + .01, Quat.axis(new V(.2, 1, 0), i + age * .03));
                if (age % 3 == 0 && closing == 0 && age > 10) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, new V(.1 * jitter(c.seed(), age), 1, .1 * jitter(c.seed(), age + 1)), .05), pot.add(VfxMath.polar(.2, age, .4)));
            }
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + Math.PI / 4, up = pop(span(age, 3 + i * 2, 10 + i * 2)) * left;
                if (up < .03) continue;
                c.model(16 + i, STOOL, VfxMath.polar(2.1, a, .24), new V(.5, .48, .5).mul(up), Quat.axis(V.UP, a));
                c.model(20 + i, CLOTH, VfxMath.polar(2.1, a, .27), new V(.44, .07, .44).mul(up), Quat.axis(V.UP, a));
            }
            // Little lanterns stand where the warmth ends.
            for (int i = 0; i < 8; i++) {
                double up = pop(span(age, 6 + i, 13 + i)) * left;
                if (up > .03) c.model(24 + i, LANTERN, VfxMath.polar(radius, i * Math.PI / 4, .25 * up), .5 * up, Quat.axis(V.UP, i));
            }
            if (age % 10 == 0 && closing == 0) circle(c, Layer.WARNING, Paint.dust(0xFFB04A, .9f), new V(0, .08, 0), V.UP, radius, 28, age * .01);
            if (served != company.served) {
                served = company.served;
                Frame here = Frame.facing(anchor.at(), anchor.direction(), 0);
                for (V guest : company.guests) for (int i = 0; i < 3; i++) {
                    V from = new V(0, 1.05, 0), to = here.local(guest).add(scatter(c.seed() + age, i).mul(.25));
                    c.point(Layer.BODY, Paint.trail(0xFFD9A0, to.sub(from), 14), from);
                }
            }
            if (age == 0) c.sound(Layer.IMPACT, "block.stone.place", .8f, .8f);
            if (age == 8) { c.sound(Layer.IMPACT, "block.heavy_core.place", .7f, .8f); c.sound(Layer.IMPACT, "item.flintandsteel.use", .6f, .9f); }
            if (age % 24 == 12 && closing == 0) c.sound(Layer.DECORATION, "block.campfire.crackle", .8f, 1f);
            if (age % 40 == 30 && closing == 0) c.sound(Layer.DECORATION, "block.bubble_column.upwards_ambient", .35f, 1.3f);
            if (!kicked && closing > 0 && closing < .15) c.sound(Layer.BODY, "block.fire.extinguish", .4f, .9f);
        }
    }

    /** The pot goes over: it tumbles ahead, the coals roll past it, each in its own lane, and leave burning tracks. */
    static final class Spill implements Effect {
        private static final int COALS = 9;
        private final double length;
        Spill(double length) { this.length = length; }
        @Override public int duration() { return SWEEP + 16; }
        @Override public void frame(int age, Canvas c) {
            double left = 1 - in(span(age, SWEEP + 5, SWEEP + 15)), t = rolled(age);
            for (int i = 0; i < COALS; i++) {
                double lane = (i - (COALS - 1) / 2.0) / ((COALS - 1) / 2.0), own = t * (.8 + .2 * noise(c.seed(), i)), size = (.4 + .2 * noise(c.seed(), i + 20)) * left;
                double hop = .55 * Math.abs(Math.sin(own * Math.PI * (2 + i % 2))) * (1 - own) + size * .4;
                V at = new V(lane * width(own) * out(span(age, 0, 5)), hop, length * own);
                if (size > .03) c.model(i, i % 2 == 0 ? HOT : COAL, at, size, Quat.axis(new V(1, .15 * lane, 0), own * length / .3));
                if (i % 2 == 0) for (int k = 0; k < 2; k++) {
                    double where = .25 + .45 * k + .2 * noise(c.seed(), i * 5 + k), lit = out(span(t, where, where + .15)) * (1 - in(span(age, SWEEP, SWEEP + 14))), tall = (.4 + .3 * noise(c.seed(), i * 3 + k)) * lit;
                    if (tall > .04) c.model(20 + i + k, FLAME, new V(lane * width(where), tall / 2, length * where), tall, Quat.axis(V.UP, i + age * .07));
                }
                if (age < SWEEP && (age + i) % 3 == 0) c.point(Layer.OUTLINE, Paint.of(ParticleKind.FLAME), at);
            }
            // The pot falls on its side and rolls until it lies still.
            double tip = out(span(age, 0, 5)), way = length * .62 * out(span(age, 1, SWEEP + 3));
            V pot = new V(-.35 * span(age, 3, 14), .66 - .3 * tip + .5 * swell(span(age, 0, 7)) + .16 * swell(span(age, 8, 13)), way);
            if (left > .03) c.model(32, POT, pot, .74 * left, Quat.axis(V.UP, .5 * span(age, 4, 16)).mul(Quat.axis(new V(1, 0, 0), Math.PI / 2 * tip + way * 1.7 * (1 - .2 * tip))));
            if (age < 12) for (int i = 0; i < 4; i++) {
                double s = span(age, i, 12), far = length * .55 * s;
                c.model(33 + i, i == 2 ? TOFU : SOUP, new V(.6 * jitter(c.seed(), i + 50) * s, .9 + 1.5 * s - 2.3 * s * s, .4 + far), .22 * (1 - .7 * s), Quat.axis(scatter(c.seed(), i), age * .5));
            }
            if (age == 0) {
                burst(c, Layer.IMPACT, ParticleKind.LAVA, new V(0, .4, .4), 6, .1);
                for (int i = 0; i < 14; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.FLAME, new V(.8 * jitter(c.seed(), i), .15, 1), .25 + .1 * noise(c.seed(), i + 5)), new V(0, .3, .4));
                c.sound(Layer.IMPACT, "entity.player.attack.knockback", .9f, .7f); c.sound(Layer.IMPACT, "block.anvil.land", .4f, .8f); c.sound(Layer.IMPACT, "item.bucket.empty", .7f, .8f);
            }
            if (age == 2) c.sound(Layer.IMPACT, "entity.blaze.shoot", .5f, .6f);
            if (age == 8) c.sound(Layer.BODY, "block.heavy_core.break", .5f, .8f);
            if (age < 8 && age % 2 == 0) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, new V(jitter(c.seed(), age + i), 1.4, 1), .08), new V(0, .5, .5 + way * .5));
        }
    }
}
