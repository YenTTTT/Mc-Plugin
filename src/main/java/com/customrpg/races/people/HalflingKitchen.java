package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Six meals a day, wherever that is. */
final class HalflingKitchen {
    private HalflingKitchen() {}
    /** What goes into the soup, in this order. */
    private static final String[] PARTS = {"carrot", "red_mushroom", "potato", "beetroot", "brown_mushroom", "cooked_chicken"};
    static final int MOST = PARTS.length;
    private static final Look WOOD = Look.block("stripped_spruce_log"), SOUP = Look.block("orange_terracotta");
    /** How high the soup stands, and how large the pot is. */
    private static final double LEVEL = .98, POT = .86;

    /** A kettle over a small fire. What was thrown in sticks out of the soup, and somebody has to stir. */
    static final class Kitchen extends TrackedEffect {
        private final int[] since = new int[MOST];
        Kitchen(Anchor anchor, int ticks) { super(anchor, ticks, 8); }
        @Override public int sampleBudget() { return 30; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 0, 7)) * (1 - in(closing)), drop = 1 - out(span(age, 0, 5));
            if (size < .03) return;
            c.model(0, Look.block("campfire[lit=true]"), new V(0, .36 * size, 0), .72 * size, Quat.axis(V.UP, .4));
            c.model(1, Look.block("cauldron"), new V(0, .24 + POT / 2 * size + 1.1 * drop, 0), POT * size, Quat.IDENTITY);
            int parts = Math.min(MOST, anchor.phase);
            double boil = .012 * Math.sin(age * .5), level = LEVEL - .2 + .03 * parts + boil + 1.1 * drop;
            c.model(2, parts == 0 ? Look.block("light_blue_stained_glass") : SOUP, new V(0, level * size, 0), new V(.7, .05, .7).mul(size), Quat.IDENTITY);
            double turn = age * .16; V dip = VfxMath.polar(.2, turn, level - .1);
            column(c, 3, WOOD, dip.mul(size), new V(Math.sin(turn + .5) * .35, 1, Math.cos(turn + .5) * .35), .75 * size, .07, 0);
            for (int i = 0; i < parts; i++) {
                if (since[i] == 0) since[i] = Math.max(1, age);
                double a = i * Math.PI * 2 / MOST + age * .02, rise = out(span(age - since[i], 0, 6));
                V at = VfxMath.polar(.23, a, level + .14 * rise + .03 * Math.sin(age * .22 + i * 2));
                c.model(4 + i, Look.item(PARTS[i]), at.mul(size), .42 * size, Quat.axis(V.UP, a + .6).mul(Quat.axis(V.FORWARD, .35 * Math.sin(age * .13 + i))));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.anvil.place", .35f, 1.6f); c.sound(Layer.BODY, "item.bucket.empty", .7f, 1.1f); c.sound(Layer.BODY, "item.flintandsteel.use", .7f, 1f); }
            if (age % 16 == 3 && closing == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .04), new V(.3 * jitter(c.seed(), age), 1.5, .2 * jitter(c.seed(), age + 1)));
            if (age % 40 == 20 && closing == 0) c.sound(Layer.BODY, "block.lava.pop", .3f, 1.2f);
        }
    }
    /** One thing flies out of the fight and into the pot. Its origin is the enemy it was knocked out of. */
    static final class Toss implements Effect {
        static final int FLY = 8;
        private final int part; private final V way;
        /** Local +z leads to the pot, so only how far and how deep matters. */
        Toss(int part, V from, V pot) { this.part = Math.min(part, MOST - 1); V gap = pot.sub(from); way = new V(0, gap.y() + LEVEL, Math.hypot(gap.x(), gap.z())); }
        @Override public int duration() { return FLY + 6; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            double t = span(age, 0, FLY);
            if (age < FLY) c.model(0, Look.item(PARTS[part]), way.mul(t).add(new V(0, 1.5 * swell(t), 0)), .6, Quat.axis(V.UP, age * .3).mul(Quat.axis(V.FORWARD, age * .9)));
            if (age == 0) c.sound(Layer.IMPACT, "entity.item.pickup", .4f, .9f + .1f * part);
            if (age != FLY) return;
            for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.SPLASH, V.UP, .08), way.add(VfxMath.polar(.25, i * Math.PI / 4, .05)));
            c.sound(Layer.IMPACT, "entity.generic.splash", .35f, 1.5f + .08f * part);
        }
    }
    /** The soup jumps out of the pot and into a bowl for everybody. A full pot leaves a golden ring. */
    static final class Dinner implements Effect {
        static final int EAT = 9;
        private static final int BOWLS = 8;
        private final V pot, facing; private final List<Anchor> guests; private final boolean full; private final double radius;
        Dinner(V pot, V facing, List<Anchor> guests, boolean full, double radius) { this.pot = pot; this.facing = facing; this.guests = guests; this.full = full; this.radius = radius; }
        @Override public int duration() { return EAT + 16; }
        @Override public void frame(int age, Canvas c) {
            Frame kitchen = Frame.facing(pot, facing, 0); double t = span(age, 1, EAT);
            for (int i = 0; i < Math.min(BOWLS, guests.size()); i++) {
                V seat = kitchen.local(guests.get(i).at()), ahead = seat.length() < .05 ? V.FORWARD : seat.mul(-1).unit();
                V goal = seat.add(new V(ahead.x() * .55, .95, ahead.z() * .55)), at = new V(0, LEVEL + .2, 0).lerp(goal, smooth(t)).add(new V(0, .8 * swell(t), 0));
                double size = .5 * pop(span(age, 0, 5)) * (1 - in(span(age, EAT + 2, EAT + 9)));
                if (size > .03) c.model(i, Look.item("rabbit_stew"), at, size, Quat.axis(V.UP, age * .22 * (1 - t) + i));
                if (age == EAT) { for (int k = 0; k < 3; k++) c.point(Layer.IMPACT, Paint.of(ParticleKind.HEART), seat.add(VfxMath.polar(.55, k * 2.1 + i, 1.1))); }
            }
            if (age < 9) for (int i = 0; i < 5; i++) {
                double a = i * Math.PI * 2 / 5, up = span(age, 0, 9);
                c.model(BOWLS + i, SOUP, VfxMath.polar(.12 + .5 * up, a, LEVEL + .9 * swell(up * .9)), .17 * (1 - in(up)) + .02, Quat.axis(scatter(c.seed(), i), age * .5));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.bell.use", .7f, 1.5f); c.sound(Layer.BODY, "item.bucket.fill", .7f, 1.2f); circle(c, Layer.OUTLINE, Paint.dust(0xE08A3C, 1.2f), new V(0, .1, 0), V.UP, radius, 48, 0); }
            if (age == EAT) { c.sound(Layer.IMPACT, "entity.generic.eat", .9f, 1f); if (full) { circle(c, Layer.IMPACT, Paint.of(ParticleKind.WAX_ON), new V(0, .5, 0), V.UP, 1, 20, 0); c.sound(Layer.IMPACT, "entity.player.levelup", .4f, 1.6f); } }
            if (age == EAT + 8 && full) c.sound(Layer.BODY, "entity.player.burp", .6f, 1.1f);
        }
    }
}
