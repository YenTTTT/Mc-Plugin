package com.customrpg.talents.series.chicken;

import com.customrpg.talents.series.chicken.Poultry.Joint;
import com.customrpg.talents.series.chicken.Poultry.Pose;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.chicken.ChickenVfx.*;
import static com.customrpg.talents.series.chicken.Poultry.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The capsule machine of the holy hen, and what comes out of it. The belly landing is {@link ChickenVfx.Descent}. */
final class GachaVfx {
    private GachaVfx() {}
    private static final Look GLASS = Look.block("glass"), LEAF = Look.block("lime_concrete"), EMBER = Look.block("shroomlight"), SOOT = Look.block("gray_concrete");

    /**
     * She drops it beside the caster, turns the crank, and an egg rolls out toward him. The anchor says how far things are:
     * its phase is the egg on display, its value RUNNING, OUT or OPEN.
     */
    static final class Machine extends TrackedEffect {
        /** It stands; every egg is shown for so long; so many are shown; from the stop until the egg opens; how long she is ashamed. */
        static final int LAND = 8, SLOT = 4, SLOTS = 8, HATCH = 16, SHAME = 36;
        static final int RUNNING = 0, OUT = 1, OPEN = 2;
        /** Where the egg comes to rest, seen from the machine: toward the caster. */
        static final double ROLL = 1.25;
        private static final int TAIL = 14;
        private int out = -1, open = -1;
        Machine(Anchor anchor) { super(anchor, LAND + SLOT * SLOTS + HATCH + SHAME + TAIL + 6, TAIL); }
        @Override public int modelBudget() { return 64; }
        @Override public V direction() { return null; }
        @Override protected void draw(int age, double closing, Canvas c) {
            Prize prize = Prize.values()[anchor.phase];
            if (out < 0 && anchor.value >= OUT) out = age;
            if (open < 0 && anchor.value >= OPEN) open = age;
            boolean running = age >= LAND && out < 0;
            double left = 1 - in(span(closing, .25, 1)), since = age - LAND;
            body(c, age, running, left);
            if (open < 0 && age >= LAND - 1) display(c, age, prize, running);
            if (out >= 0) egg(c, prize, age - out, open < 0 ? -1 : age - open);
            hen(c, age, running, prize, closing);
            if (closing > 0 && closing < .1) dust(c, new V(0, .4, 0), 8, .1);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.chicken.ambient", .8f, .6f); c.sound(Layer.BODY, "entity.parrot.fly", .6f, .7f); }
            if (age == LAND) {
                dust(c, V.ZERO, 14, .16); fluff(c, new V(0, .6, 0), 6, .12);
                c.sound(Layer.IMPACT, "block.wood.fall", 1f, .6f); c.sound(Layer.IMPACT, "block.glass.place", .7f, .7f); c.sound(Layer.BODY, "block.bell.use", .4f, 1.7f);
            }
            if (running && since % SLOT == 0) { c.sound(Layer.IMPACT, "block.note_block.xylophone", .7f, prize.note); c.sound(Layer.BODY, "block.wooden_button.click_on", .5f, 1.5f); }
            if (running && since % 6 == 3) c.sound(Layer.BODY, "entity.chicken.egg", .4f, 1.4f);
        }
        /** 17 slots. Built like a hen that swallowed a fish bowl: straw, a beak for the eggs to come out, glass, a comb on top. */
        private void body(Canvas c, int age, boolean running, double left) {
            double y = 5 * (1 - in(span(age, -1, LAND - 1))), flat = age < LAND ? -.12 : key(age, LAND, .32, LAND + 3, -.1, LAND + 6, 0), sway = running ? Math.sin(age * 2.1) * .055 : 0;
            if (out >= 0) flat += .16 * swell(span(age - out, -1, 5));
            if (left < .03) return;
            double beat = running ? .035 * Math.sin(age * Math.PI / 2) : 0;
            Joint root = new Joint(new V(0, y, 0), Quat.axis(V.FORWARD, sway), new V(1 + flat * .5, 1 - flat + beat, 1 + flat * .5).mul(left));
            root.part(c, 0, HAY, 0, .3, 0, 1, .6, 1);
            root.part(c, 1, RED, 0, .65, 0, 1.12, .12, 1.12);
            root.part(c, 2, BLACK, 0, .3, -.5, .44, .3, .06);
            double gape = out < 0 ? 0 : swell(span(age - out, -1, 8));
            root.bend(new V(0, .47, -.48), Quat.axis(SIDE, gape * .6)).part(c, 3, BEAK, 0, 0, -.16, .54, .1, .34);
            root.bend(new V(0, .13, -.48), Quat.axis(SIDE, -gape * .3)).part(c, 4, BEAK, 0, 0, -.12, .46, .08, .28);
            for (int i = 0; i < 2; i++) root.part(c, 5 + i, BLACK, (i - .5) * .72, .46, -.5, .13, .15, .05);
            root.part(c, 7, GLASS, 0, 1.13, 0, .94, .86, .94);
            root.part(c, 8, RED, 0, 1.6, 0, .74, .1, .74);
            for (int i = 0; i < 3; i++) root.part(c, 9 + i, RED, 0, 1.72 + (i == 1 ? .05 : 0), (i - 1) * .2, .13, i == 1 ? .3 : .2, .19);
            Joint crank = root.bend(new V(-.56, .95, -.1), Quat.axis(SIDE, crank(age)));
            crank.part(c, 12, GOLD, -.05, .13, 0, .07, .34, .08); crank.part(c, 13, RED, -.14, .27, 0, .2, .11, .11);
            // The rest of the stock jumps around at the bottom of the bowl.
            for (int i = 0; i < 3; i++) {
                double a = i * TAU / 3 + (running ? age * .5 : 0) + .5, hop = running ? Math.abs(Math.sin(age * .9 + i * 1.3)) * .16 : 0;
                V at = VfxMath.polar(.31, a, .82 + hop);
                root.part(c, 14 + i, Prize.values()[i == 0 ? 1 : i == 1 ? 2 : 3].shell, at.x(), at.y(), at.z(), .2, .24, .2);
            }
        }
        private double crank(int age) { double end = out < 0 ? age : out; return -Math.max(0, end - LAND) * .55; }
        /** 6 slots. The egg that would come now, and its name for the caster. */
        private void display(Canvas c, int age, Prize prize, boolean running) {
            double fresh = Math.floorMod(age - LAND, SLOT), size = running ? .8 * (fresh < 1 ? .8 : 1.02 - .02 * fresh) : .8 * (1 - in(span(age - out, 0, 3)));
            if (size > .03) Poultry.egg(c, 17, prize.shell, new V(0, .78, 0), face(age * .25), size, fresh == 0 ? .15 : 0);
            double word = running ? .42 + (fresh < 1 ? .1 : 0) : age < LAND ? 0 : key(age - out, 0, .56, 3, .66, 8, .56);
            if (word > .1) c.model(22, Look.glyph(prize.title, prize.argb), new V(0, 1.98, -.1), word, face(Math.PI));
        }
        /** 9 slots. It rolls out, cannot sit still, and opens. */
        private void egg(Canvas c, Prize prize, int t, int opened) {
            double size = .8, far = .55 + (ROLL - .55) * out(span(t, 0, 9)), shake = Math.sin(t * 1.5) * .3 * span(t, 8, HATCH);
            V at = new V(0, 0, -far);
            if (opened < 0) {
                Quat turn = Quat.axis(SIDE, -(1 - out(span(t, 0, 9))) * 5).mul(Quat.axis(V.FORWARD, shake));
                Poultry.egg(c, 23, prize.shell, about(at.add(new V(0, .47 * size + jump(t, 0, 5, .35) + jump(t, 5, 9, .14), 0)), turn, .47 * size), turn, size * out(span(t, -1, 3)) * (1 + .12 * span(t, 11, HATCH)), t == 5 ? .22 : 0);
                if (t == 0) { c.sound(Layer.IMPACT, "entity.chicken.egg", 1f, .8f); c.sound(Layer.IMPACT, "block.note_block.bell", .8f, prize.note); }
                if (t == 5) c.sound(Layer.BODY, "block.wood.hit", .5f, 1.4f);
                if (t == 10 || t == 13) c.sound(Layer.BODY, "entity.turtle.egg_crack", .8f, t * .1f);
                if (t > 6 && prize != Prize.DUD) gather(c, Layer.OUTLINE, prize.argb & 0xFFFFFF, at.add(new V(0, .4, 0)), 1.1, 4, t, 6);
                return;
            }
            boolean dud = prize == Prize.DUD;
            double left = 1 - in(dud ? span(opened, SHAME, SHAME + TAIL) : span(opened, 6, 13));
            Quat spin = Quat.axis(SIDE, -opened * .5);
            if (left > .03) shell(c, 23, prize.shell, at, Quat.axis(V.FORWARD, Math.sin(opened * .8) * .2 * Math.exp(-opened * .12)), size * left, false);
            double high = .45 + .3 * opened - .034 * opened * opened;
            if (left > .03) shell(c, 27, prize.shell, high > .1 ? about(at.add(new V(0, high, opened * -.03)), spin, .2) : at.add(new V(.1, .3, -.45)), high > .1 ? spin : Quat.axis(SIDE, -2.9), size * left, true);
            if (dud) {
                // One feather. That is all.
                if (opened < 34) feathers(c, 31, 1, at.add(new V(0, .5, 0)), .3, .9, opened, .4, .03);
                if (opened == 0) { c.point(Layer.IMPACT, Paint.moving(ParticleKind.POOF, V.UP, .04), at.add(new V(0, .4, 0))); c.sound(Layer.IMPACT, "entity.turtle.egg_break", .8f, .8f); }
                if (opened == 9 || opened == 14 || opened == 19 || opened == 25) c.sound(Layer.IMPACT, "block.note_block.didgeridoo", .8f, opened == 9 ? 1.19f : opened == 14 ? 1.12f : opened == 19 ? 1.06f : .94f);
                return;
            }
            if (opened == 0) {
                VfxShapes.burst(c, Layer.IMPACT, prize == Prize.CHILI ? ParticleKind.FLAME : prize == Prize.DIVE ? ParticleKind.CLOUD : ParticleKind.WAX_ON, at.add(new V(0, .5, 0)), 26, .2);
                c.sound(Layer.IMPACT, "entity.turtle.egg_break", 1f, .8f); c.sound(Layer.IMPACT, "entity.firework_rocket.blast", .5f, prize.note);
            }
        }
        /** 23 slots. She does the work, and lives with the result. */
        private void hen(Canvas c, int age, boolean running, Prize prize, double closing) {
            double size = 1.05, x = -1.35, y, z = .15, yaw = Math.PI / 2 + .25;
            Pose pose = new Pose();
            if (age < LAND + 6) {
                // She stands on the machine while it falls, and hops down beside it.
                double hop = span(age, LAND, LAND + 6);
                y = 1.75 * (1 - in(hop)) + 5 * (1 - in(span(age, -1, LAND - 1))) + jump(age, LAND, LAND + 6, .7); x *= smooth(hop); z *= hop;
                yaw *= smooth(hop);
                pose.wings(1.6 + Math.sin(age * 2.2) * .9).legs(.3, -.3).squash(age == LAND ? .25 : 0).gape(age < LAND ? .8 : 0);
            } else if (running) {
                // Up and down with the crank.
                double turn = crank(age);
                y = 0;
                pose.lean(.22 + .16 * Math.sin(turn)).nod(-.1 + .16 * Math.cos(turn)).wings(.9 + .3 * Math.sin(turn)).squash(.07 * Math.cos(turn)).turn(-.2);
            } else if (open < 0) {
                double t = age - out;
                y = 0; yaw = Math.PI / 2 + .25 + 1.1 * smooth(span(t, 1, 6));
                pose.neck(.22 * smooth(span(t, 2, 8))).nod(.35 * span(t, 2, 8)).squash(-.06).wings(.3 + (t > 9 ? Math.sin(t * 2) * .2 : 0));
            } else {
                double t = age - open;
                y = 0; yaw = Math.PI / 2 + 1.35;
                switch (prize) {
                    // Her turn: she goes up, to come down somewhere else.
                    case DIVE -> { y = 9 * in(span(t, 2, 13)); pose.squash(key(t, 0, .3, 2, .3, 4, -.3)).wings(2 + Math.sin(t * 2.4) * .8).gape(1); size *= 1 - in(span(t, 9, 14)); }
                    case CHILI -> { x -= 1.4 * out(span(t, 0, 8)); y = jump(t, 0, 7, .9); pose.wings(2.4).gape(1).lean(-.35).legs(.6, -.6); size *= left(closing); }
                    case GOLD -> { pose.nod(.7 * swell(span(t, 1, 12))).wings(.2).squash(-.1); size *= left(closing); }
                    case RAMPAGE -> { y = Math.abs(Math.sin(t * .9)) * .5; pose.wings(1.8 + Math.sin(t * 2.4)).gape(1).eyes(.4); size *= left(closing); }
                    default -> {
                        // Back to everybody, head under the wing. In the end she leaves on tiptoe.
                        double go = in(closing);
                        yaw = Math.PI / 2 + 1.35 - 2.9 * smooth(span(t, 8, 16)); x -= go * 1.6; z += go * 1.2; y = 0;
                        pose.nod(key(t, 0, .4, 7, .4, 14, .95)).neck(key(t, 0, .2, 7, .2, 14, -.12)).eyes(t > 10 ? 0 : 1).wings(key(t, 10, 0, 18, .7)).squash(key(t, 8, 0, 18, .16)).turn(t < 8 ? Math.sin(t * .9) * .5 : 0)
                                .legs(go > 0 ? Math.sin(t * .9) * .7 : 0, go > 0 ? -Math.sin(t * .9) * .7 : 0);
                        size *= 1 - in(span(closing, .6, 1));
                        if (t == 22) c.point(Layer.BODY, Paint.moving(ParticleKind.SPLASH, V.UP, .05), new V(x + .3, 1.7, z));
                    }
                }
            }
            if (size > .05) Poultry.hen(c, 40, new V(x, y, z), face(yaw), size, pose);
        }
        private static double left(double closing) { return 1 - in(span(closing, .4, 1)); }
    }

    /**
     * It ate something it should not have, and sits on your head. The anchor is the caster's eye and his line of sight,
     * its value how far the fire gets. Everything stays above the line of sight until it is a few steps away.
     */
    static final class Chili extends TrackedEffect {
        /** Until the chili works. */
        static final int BITE = 10;
        static final double RANGE = 9, DEGREES = 50;
        private static final V SEAT = new V(0, .24, -.16), BEAKED = new V(0, .74, .34);
        private static final int BLOBS = 9, FLIGHT = 12;
        Chili(Anchor anchor, int ticks) { super(anchor, BITE + ticks + 8, 8); }
        @Override protected void draw(int age, double closing, Canvas c) {
            boolean fire = age >= BITE && closing == 0;
            double size = .8 * pop(span(age, -1, 4)) * (1 - in(closing)), heat = span(age, 4, BITE), shake = fire ? Math.sin(age * 2.6) * .05 : 0;
            Look skin = heat > .5 ? RED : DOWN;
            Joint root = Joint.of(SEAT.add(new V(shake * .5, 0, 0)), Quat.axis(V.FORWARD, shake), size, new Pose().squash(age < BITE ? key(age, 0, .3, 3, 0, 7, .22, BITE, -.25) : .06 * Math.sin(age * 1.3))), body = root.bend(new V(0, .3, 0), Quat.IDENTITY);
            body.part(c, 0, skin, 0, 0, 0, .56, .5, .58);
            Joint head = body.bend(new V(0, .34, .12), Quat.axis(SIDE, age < BITE ? -.5 * swell(span(age, 0, 7)) : 0));
            head.part(c, 1, skin, 0, .08, 0, .46, .44, .44);
            head.bend(new V(0, .06, .2), Quat.axis(SIDE, fire ? -.5 : -.1)).part(c, 2, BEAK, 0, .02, .08, .2, .07, .2);
            head.bend(new V(0, -.02, .2), Quat.axis(SIDE, fire ? .6 : .1)).part(c, 3, BEAK, 0, -.02, .07, .18, .06, .18);
            head.part(c, 4, fire ? EMBER : BLACK, 0, .16, .1, .49, .1, .1);
            body.part(c, 5, HONEY, 0, .02 + (fire ? .1 + .08 * Math.sin(age * 2.2) : 0), -.04, .74, .16, .3);
            // The stalk of a chili instead of a comb.
            head.bend(new V(0, .28, 0), Quat.axis(V.FORWARD, .25)).part(c, 6, LEAF, 0, .02, 0, .34, .08, .34);
            head.bend(new V(0, .3, 0), Quat.axis(V.FORWARD, .45)).part(c, 7, LEAF, 0, .14, 0, .1, .26, .1);
            if (age < 7) c.beam(8, RED, new V(0, .7 + .3 * (1 - span(age, 0, 6)), .75 - .3 * span(age, 0, 6)), new V(0, 1.1 + .3 * (1 - span(age, 0, 6)), .8 - .3 * span(age, 0, 6)), .12);
            if (age >= 5 && age < BITE) for (int side = -1; side <= 1; side += 2) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, new V(side, .5, 0), .12), SEAT.add(new V(side * .25, .65, 0)));
            if (fire) {
                double reach = Math.max(1.5, anchor.value);
                V to = new V(0, -.1, reach);
                for (int i = 0; i < BLOBS; i++) {
                    int clock = age - BITE + FLIGHT - i * FLIGHT / BLOBS - (i % 2), step = Math.floorMod(clock, FLIGHT);
                    // Not drawn for one tick, or it would fly back.
                    if (step == 0 || clock < FLIGHT) continue;
                    double u = step / (double) FLIGHT, wide = Math.tan(Math.toRadians(DEGREES / 2)) * reach * u * .7;
                    long seed = c.seed() + clock / FLIGHT * 31L;
                    double a = noise(seed, i) * TAU, s = (.1 + .07 * u * reach) * (1 - in(span(u, .7, 1.02)));
                    V at = BEAKED.lerp(to, u).add(new V(Math.cos(a) * wide, Math.sin(a) * wide * .7, 0));
                    c.model(10 + i, u < .4 ? YOLK : u < .75 ? HONEY : u < .9 ? RED : SOOT, at, s, Quat.axis(new V(.5, 1, .3), age * .4 + i));
                }
                for (int i = 0; i < 9; i++) {
                    V way = to.sub(BEAKED).unit().add(scatter(c.seed() + age * 7L, i).mul(.24));
                    c.point(Layer.BODY, Paint.moving(i % 4 == 3 ? ParticleKind.SMALL_FLAME : ParticleKind.FLAME, way, Math.min(.6, .09 * reach)), BEAKED.add(way.mul(.4 + .2 * i)));
                }
                if (age % 3 == 0) c.point(Layer.DECORATION, Paint.moving(ParticleKind.SMOKE, V.UP, .05), BEAKED.lerp(to, .85).add(scatter(c.seed(), age).mul(.8)));
            }
            if (age == 0) c.sound(Layer.IMPACT, "entity.chicken.ambient", .7f, 1.5f);
            if (age == 3) c.sound(Layer.IMPACT, "entity.generic.eat", .7f, 1.4f);
            if (age == 7) c.sound(Layer.IMPACT, "entity.chicken.hurt", .8f, 1.8f);
            if (age == BITE) { c.sound(Layer.IMPACT, "entity.blaze.shoot", .8f, .8f); c.sound(Layer.IMPACT, "item.firecharge.use", .8f, .7f); }
            if (fire && age % 8 == 4) c.sound(Layer.BODY, "item.firecharge.use", .3f, .6f + .1f * (age % 3));
            if (fire && age % 26 == 0) c.sound(Layer.BODY, "entity.chicken.hurt", .4f, 1.9f);
        }
    }
    /** The last of the fire comes up all at once. */
    static final class Burp implements Effect {
        private final double reach;
        Burp(double reach) { this.reach = Math.max(1.5, reach); }
        @Override public int duration() { return 20; }
        @Override public void frame(int age, Canvas c) {
            double far = 1.6 + (reach - 1.6) * out(span(age, -1, 9));
            V at = new V(0, .1, far);
            if (age < 16) blast(c, 0, 9, at, .8 + .14 * reach, age / 16.0, YOLK, HONEY, RED, SOOT);
            if (age < 11) ring(c, 20, FOAM, new V(0, .2, 1.4 + far * .5), V.FORWARD, .5 + far * .22, 10, .16 * (1 - span(age, 3, 11)) + .01, age * .1);
            if (age < 4) VfxShapes.burst(c, Layer.IMPACT, ParticleKind.FLAME, at, 22, .24);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.player.burp", 1f, .6f); c.sound(Layer.IMPACT, "entity.generic.explode", .6f, 1.3f); c.sound(Layer.BODY, "entity.blaze.shoot", .7f, .6f); c.shake(4); }
            if (age == 12) c.sound(Layer.BODY, "entity.chicken.ambient", .7f, 1.4f);
        }
    }
    /** Small flames on whoever stands in it. */
    static void singed(Canvas c, MarkField.Spot spot, int age) {
        for (int i = 0; i < 3; i++) {
            double a = i * TAU / 3 + spot.seed, y = spot.height * (.3 + .25 * i), s = (.16 + .08 * Math.sin(age * 1.4 + i * 2)) * Math.min(1, spot.left * 3);
            c.model(i, i == 1 ? YOLK : HONEY, VfxMath.polar(spot.width * .5 + .08, a, y), new V(s, s * 1.9, s), face(a + age * .3).mul(Quat.axis(SIDE, .3)));
        }
        if (age % 3 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SMOKE, V.UP, .04), new V(0, spot.height, 0));
    }

    /** The golden egg goes up and comes down on everybody. */
    static final class Rain implements Effect {
        static final int BURST = 14;
        private static final int DROPS = 12;
        private final double radius;
        Rain(double radius) { this.radius = radius; }
        @Override public int duration() { return 46; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            V top = new V(0, 3.4, 0);
            if (age < BURST) {
                double up = out(span(age, -1, BURST - 1)), size = .8 + .7 * up;
                Quat turn = face(age * .9);
                Poultry.egg(c, 0, GOLD, about(new V(0, .4 + 3 * up, 0), turn, .47 * size), turn, size, key(age, 0, .2, 3, -.18, 8, 0, BURST - 1, .3));
                c.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), new V(0, .3 + 2.6 * up, 0));
            } else {
                double t = age - BURST, core = .95 * out(span(t, -2, 1)) * (1 - in(span(t, 1, 7)));
                if (core > .05) c.model(5, EMBER, top, core, Quat.axis(new V(.4, 1, .2), t * .4));
                for (int i = 0; i < 8 && t < 10; i++) {
                    V way = VfxMath.polar(1, i * TAU / 8, i % 2 == 0 ? .1 : .7).unit();
                    double far = (i % 2 == 0 ? 4.4 : 3) * out(span(t, -1, 4)), from = far * in(span(t, 3, 10));
                    if (far - from > .1) c.beam(6 + i, i % 2 == 0 ? YOLK : FOAM, top.add(way.mul(from)), top.add(way.mul(far)), .26 * (1 - span(t, 3, 11)));
                }
                // Yolks, shells and luck. They bounce once.
                for (int i = 0; i < DROPS; i++) {
                    double a = i * TAU / DROPS * 5 + noise(c.seed(), i), far = (1.5 + 5 * noise(c.seed(), i + 40)), fall = 13 + noise(c.seed(), i + 80) * 5, u = span(t, 0, fall), v = span(t, fall, fall + 7);
                    double y = u < 1 ? 3.4 + 4 * 1.2 * u * (1 - u) - 3.3 * u * u : .1 + 4 * .5 * v * (1 - v), s = .24 * (1 - in(span(t, fall + 6, fall + 15)));
                    if (s < .02) continue;
                    c.model(14 + i, i % 3 == 0 ? FOAM : i % 3 == 1 ? YOLK : GOLD, VfxMath.polar(far * (.85 * out(u) + .15 * v), a, y), s, Quat.axis(new V(1, .4, .3), (u + v * .4) * 7 + i));
                }
                if (t < 14 && t % 2 == 0) circle(c, Layer.IMPACT, Paint.dust(0xFFD65A, 1.6f), new V(0, .15, 0), V.UP, radius * out(span(t, -1, 14)), 56, 0);
                if (t == 0) { VfxShapes.burst(c, Layer.IMPACT, ParticleKind.WAX_ON, top, 40, .4); VfxShapes.burst(c, Layer.BODY, ParticleKind.FIREWORK, top, 18, .22); }
            }
            if (age == 0) c.sound(Layer.IMPACT, "entity.firework_rocket.launch", .6f, .8f);
            if (age == BURST) { c.sound(Layer.IMPACT, "entity.turtle.egg_break", 1f, .7f); c.sound(Layer.IMPACT, "ui.toast.challenge_complete", .4f, 1.5f); c.sound(Layer.IMPACT, "block.note_block.chime", .8f, 1.5f); }
        }
    }

    /**
     * A cloud of dust with a fight in it, around whoever the flock is after. The anchor is the feet of the victim, its value
     * his width, or 0 while nobody is being beaten up. It stays below the chest, so that everybody sees who it is.
     */
    static final class Brawl extends TrackedEffect {
        private static final int LUMPS = 7, TURN = 14;
        private static final Look[] DIRT = {FOAM, WHITE, Look.block("light_gray_wool")};
        private double open, width = .6;
        Brawl(Anchor anchor, int ticks) { super(anchor, ticks + 22, 22); }
        @Override public V direction() { return null; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) { end(c, closing); return; }
            if (anchor.value > 0) width = anchor.value;
            open = Math.clamp(open + (anchor.value > 0 ? .2 : -.2), 0, 1);
            if (age == 0) { c.sound(Layer.IMPACT, "item.goat_horn.sound.2", .5f, 1.6f); c.sound(Layer.IMPACT, "entity.chicken.hurt", 1f, .8f); }
            if (open < .1) return;
            double far = width / 2 + .5;
            for (int i = 0; i < LUMPS; i++) {
                double a = i * TAU / LUMPS + age * .22, s = (.55 + .2 * Math.sin(age * .8 + i * 2.1)) * open;
                c.model(i, DIRT[i % 3], VfxMath.polar(far + .12 * Math.sin(age * .6 + i), a, .24 + .16 * Math.abs(Math.sin(age * .5 + i * 1.7))), s, Quat.axis(new V(.4, 1, .3), age * .3 + i));
            }
            // Now and then somebody is thrown out and goes straight back in.
            for (int i = 0; i < 2; i++) {
                int clock = age + i * TURN / 2, t = clock % TURN;
                if (t == 0) continue;
                double a = noise(c.seed() + clock / TURN, i) * TAU, u = t / (double) TURN;
                V at = VfxMath.polar(far + .9 * swell(u), a, .2 + 4 * 1.1 * u * (1 - u));
                Quat turn = face(a + Math.PI).mul(Quat.axis(SIDE, -u * TAU));
                chick(c, 10 + i * CHICK, about(at, turn, .3), turn, .7 * open * Math.min(1, 4 * swell(u)), new Pose().wings(2 + 3 * Math.sin(age * 2.4)).gape(1));
            }
            int beat = age / 12, t = age % 12;
            double side = noise(c.seed() + beat, 9) < .5 ? -1 : 1;
            pow(c, 24, new V(side * far * .8, .7 + .5 * noise(c.seed() + beat, 10), -far * .8), .55 * open, t);
            if (t < 10) c.model(28, Look.glyph(beat % 3 == 0 ? "咕！" : beat % 3 == 1 ? "啄！" : "咯！", 0xFFFFE36A), new V(-side * (far + .3), 1 + t * .07, -far * .5), .85 * open * pop(span(t, -1, 3)) * (1 - in(span(t, 6, 10))), face(Math.PI).mul(Quat.axis(V.FORWARD, side * .25)));
            if (age % 2 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, VfxMath.polar(1, age * 1.9, .4), .08), VfxMath.polar(far, age * 1.9, .3));
            if (age % 5 == 0) fluff(c, new V(0, .8, 0), 2, .12);
            if (age % 10 == 0) { c.sound(Layer.BODY, "entity.chicken.hurt", .35f, 1.2f + .5f * (float) noise(c.seed(), age)); c.sound(Layer.IMPACT, "entity.player.attack.weak", .4f, 1.4f); }
        }
        /** Everybody lets go at the same moment. */
        private void end(Canvas c, double closing) {
            double t = closing * 22 - 1;
            if (open < .1) return;
            for (int i = 0; i < LUMPS; i++) {
                double a = i * TAU / LUMPS;
                c.model(i, DIRT[i % 3], VfxMath.polar(width / 2 + .5 + 2.1 * out(span(t, 0, 10)), a, .3 + .5 * span(t, 0, 12)), .75 * (1 - in(span(t, 1, 13))) + .01, Quat.axis(new V(.4, 1, .3), t * .3 + i));
            }
            pow(c, 24, new V(0, 1.2, -width / 2 - .5), 1.5, t);
            feathers(c, 30, 10, new V(0, 1, 0), 2.6, 2, t, .6, .03);
            if (t < 1) { dust(c, V.ZERO, 14, .2); fluff(c, new V(0, 1, 0), 12, .2); c.sound(Layer.IMPACT, "entity.player.attack.crit", .9f, .8f); c.sound(Layer.IMPACT, "block.wool.break", 1f, .6f); c.sound(Layer.BODY, "entity.chicken.ambient", .7f, 1f); }
        }
    }
}
