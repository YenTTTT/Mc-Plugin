package com.customrpg.crown.boss.arena;

import com.customrpg.crown.boss.BossVfx;
import com.customrpg.crown.boss.Motion;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.crown.boss.arena.ArenaParts.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Everything one sees and hears of the champion and his crowd. Local +z is where he looks. */
final class ArenaVfx {
    private ArenaVfx() {}
    private static final Look BLADE = Look.block("orange_stained_glass"), PALE = Look.block("white_stained_glass"), BEAM = Look.block("yellow_stained_glass");
    private static final int GOLDEN = 0xFFD75A;

    /** What he holds and what the crowd thinks at the moment. The fight changes it, the pictures follow. */
    static final class Kit {
        boolean rightAxe, leftAxe;
        final Motion right, left;
        /** The gauge, the noise of the moment, how many ticks they still boo, and how far his dare has been answered. */
        double favour, roar, nerve;
        int booing;
        Kit(Motion right, Motion left) { this.right = right; this.left = left; }
    }
    static final class Gear extends TrackedEffect {
        private final Kit kit;
        Gear(Anchor anchor, Kit kit) { super(anchor, VfxRuntime.MAX_DURATION, 2); this.kit = kit; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            double breath = Math.sin(age * .11) * .035;
            if (kit.rightAxe) axe(c, 0, breathe(kit.right.pose(), breath), 1);
            if (kit.leftAxe) axe(c, 8, breathe(kit.left.pose(), -breath), 1);
        }
        private static Motion.Pose breathe(Motion.Pose pose, double by) { return new Motion.Pose(pose.at().add(new V(0, by, 0)), pose.way(), pose.face()); }
    }

    // ---- the crowd

    /** Ten people on the cheap seats and ten shields over the sand: every shield that shines is a tenth of their favour. */
    static final class Crowd extends TrackedEffect {
        static final double ROW = 17.6, HIGH = 6.9;
        private static final int PEOPLE = 10, SHIELDS = 10;
        private static final Look[] COATS = {Look.block("orange_wool"), Look.block("brown_wool"), Look.block("red_wool"), Look.block("black_wool"), Look.block("yellow_wool")},
                FACES = {Look.block("green_terracotta"), SKIN, DARK_SKIN, Look.block("yellow_terracotta"), Look.block("lime_terracotta")};
        private final Kit kit;
        private final double[] lit = new double[SHIELDS];
        Crowd(Anchor anchor, Kit kit) { super(anchor, VfxRuntime.MAX_DURATION, 2); this.kit = kit; }
        @Override public double extent() { return 30; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            kit.roar *= .975;
            kit.booing = Math.max(0, kit.booing - 1);
            double joy = kit.booing > 0 ? 0 : Math.min(1.5, kit.favour * .35 + kit.roar);
            for (int i = 0; i < PEOPLE; i++) {
                // The gate is in the north; nobody sits on it.
                double a = -Math.PI + (i + 1) * Math.PI * 2 / (PEOPLE + 1) + jitter(5, i) * .16, hop = Math.abs(Math.sin(age * .31 + i * .4)) * joy * .85, sway = kit.booing > 0 ? Math.sin(age * .8 + i) * .22 : Math.sin(age * .07 + i) * .05;
                V at = VfxMath.polar(ROW + noise(6, i) * .9, a, HIGH + hop);
                Quat turn = Quat.axis(V.UP, a + Math.PI).mul(Quat.axis(V.FORWARD, sway));
                c.model(i * 2, COATS[i % COATS.length], at.add(turn.rotate(new V(0, .55, 0))), new V(1.15, 1.3, .7), turn);
                c.model(i * 2 + 1, FACES[(i * 3 + 1) % FACES.length], at.add(turn.rotate(new V(0, 1.62, .06))), new V(.85, .8, .8), turn);
            }
            double beat = kit.favour > .8 ? .5 + .5 * Math.sin(age * .5) : 0;
            for (int i = 0; i < SHIELDS; i++) {
                boolean shines = kit.favour * SHIELDS >= i + .999;
                if (shines && lit[i] < .05) c.soundAt(Layer.BODY, new V(0, 4, 0), "block.note_block.bell", .7f, .7f + i * .09f);
                lit[i] += ((shines ? 1 : 0) - lit[i]) * .2;
                double a = i * Math.PI * 2 / SHIELDS + age * .004, grow = 1 + .35 * swell(lit[i]) * (shines ? 1 : 0) + lit[i] * .16 + beat * .12;
                Quat turn = Quat.axis(V.UP, a).mul(Quat.axis(X, .3 + Math.sin(age * .06 + i) * .05));
                c.model(PEOPLE * 2 + i, lit[i] > .4 ? i % 2 == 0 ? BossVfx.GOLD : BossVfx.LIGHT : DULL, VfxMath.polar(2.7, a, 6.4 + Math.sin(age * .05 + i) * .06), new V(.78, .95, .12).mul(grow), turn);
            }
            // They stamp. The fuller the gauge, the faster.
            int pace = kit.favour > .8 ? 8 : kit.favour > .4 ? 12 : 18;
            if (joy > .3 && age % pace == 0) { c.sound(Layer.DECORATION, "block.note_block.basedrum", (float) Math.min(1, joy), .5f); c.sound(Layer.DECORATION, "block.wood.hit", (float) Math.min(1, joy), .5f); }
            if (kit.roar > .8 && age % 14 == 0) c.sound(Layer.BODY, age % 28 == 0 ? "entity.pillager.celebrate" : "entity.piglin.celebrate", .8f, .9f + (age % 5) * .05f);
            if (kit.booing > 0 && kit.booing % 9 == 0) c.sound(Layer.BODY, kit.booing % 2 == 0 ? "entity.villager.no" : "entity.piglin.retreat", .8f, .6f);
        }
    }
    /** Tomatoes and half a melon. Where they come down it is slippery. */
    record Fruit(V from, double radius) implements Effect {
        static final int FLIGHT = 24;
        @Override public int duration() { return FLIGHT + 26; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 4; i++) {
                double q = span(age, i, FLIGHT);
                V goal = VfxMath.polar(i == 0 ? 0 : radius * .6, i * 2.1, .1);
                if (q < 1) {
                    V at = from.lerp(goal, q).add(new V(0, swell(q) * 3.2, 0));
                    Quat turn = Quat.axis(scatter(3, i), age * .5);
                    c.model(i * 2, i == 0 ? MELON : TOMATO, at, i == 0 ? .7 : .42, turn);
                    if (i > 0) c.model(i * 2 + 1, LEAF, at.add(turn.rotate(new V(0, .23, 0))), new V(.2, .08, .2), turn);
                } else {
                    double wide = out(span(age, FLIGHT, FLIGHT + 4)) * (1 - in(span(age, FLIGHT + 12, FLIGHT + 26)));
                    if (wide > .04) c.model(8 + i, TOMATO, goal.sub(new V(0, .06, 0)), new V(wide * (.9 + .5 * noise(4, i)), .05, wide * (.9 + .5 * noise(9, i))), Quat.axis(V.UP, i * .8));
                }
            }
            if (age >= FLIGHT) debris(c, 14, TOMATO, 6, new V(0, .2, 0), .14, .3, age - FLIGHT, .2 * (1 - span(age, FLIGHT + 8, FLIGHT + 18)) + .01);
            if (age == 1) c.sound(Layer.BODY, "entity.snowball.throw", .8f, .6f);
            if (age == FLIGHT) { c.sound(Layer.IMPACT, "entity.slime.squish", 1, .8f); c.sound(Layer.IMPACT, "entity.piglin.celebrate", .5f, 1.5f); }
        }
    }
    /** He left at the last moment, and everybody saw it. */
    record Late() implements Effect {
        @Override public int duration() { return 14; }
        @Override public void frame(int age, Canvas c) {
            double q = out(span(age, 0, 12)), thin = .1 * (1 - span(age, 5, 14));
            if (thin > .01) ring(c, 0, BossVfx.GOLD, new V(0, .12 + q * .3, 0), V.UP, .5 + q * .7, 7, thin, age * .08);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.player.levelup", .35f, 1.8f); burst(c, Layer.IMPACT, ParticleKind.WAX_ON, new V(0, 1, 0), 10, .4); }
        }
    }
    /** It falls out of the stands and waits for somebody who has both hands free. */
    static final class Present extends TrackedEffect {
        static final int FALL = 16;
        private final boolean spear;
        Present(Anchor anchor, boolean spear, int ticks) { super(anchor, FALL + ticks + 8, 6); this.spear = spear; }
        @Override public double extent() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double q = span(age, 0, FALL), size = 1 - in(Math.clamp(closing, 0, 1)), high = (1 - q * q) * 11, bob = age > FALL ? Math.sin(age * .15) * .06 : 0;
            if (size < .05) return;
            if (spear) spear(c, 0, new V(0, high - .25 * q, 0), new V(.12, -1, .08 + (1 - q) * .3), size);
            else ham(c, 0, new V(0, .85 + high + bob, 0), Quat.axis(V.UP, age * .06).mul(Quat.axis(V.FORWARD, (1 - q) * 6 + .35)), .85 * size);
            if (age < FALL) { sheet(c, 6, .35 * q, 0x000000, new V(0, .04, 0), 0, .5 + q, .5 + q); return; }
            BossVfx.beckon(c, 8, new V(0, .25, 0), 1.15, out(span(age, FALL, FALL + 8)) * size, age);
            column(c, 13, BEAM, new V(0, 2.4, 0), V.UP, 5 * size, .16 * size, age * .05);
            if (age == FALL) { dust(c, new V(0, .1, 0), 12, .16); c.sound(Layer.IMPACT, spear ? "item.trident.hit_ground" : "block.wool.fall", 1, .6f); c.sound(Layer.IMPACT, "entity.item.pickup", .8f, .6f); }
        }
    }
    /** From a hand into the back of somebody who was looking elsewhere. */
    record Thrown(double far) implements Effect {
        static final int FLIGHT = 8;
        @Override public int duration() { return FLIGHT; }
        @Override public void frame(int age, Canvas c) {
            double q = span(age, 0, FLIGHT);
            V at = new V(0, 1.5, .6).lerp(new V(0, 1.9, far), q);
            spear(c, 0, at, new V(0, .1 - q * .2, 1), 1);
            c.point(Layer.BODY, Paint.of(ParticleKind.CRIT), at.sub(new V(0, 0, 1)));
            if (age == 0) c.sound(Layer.IMPACT, "item.trident.throw", 1, .7f);
        }
    }
    record Pierced(int ticks) implements Effect {
        @Override public int duration() { return ticks + 14; }
        @Override public void frame(int age, Canvas c) {
            double drop = in(span(age, ticks, ticks + 10)), shake = Math.sin(age * 1.9) * .16 * (1 - span(age, 0, 14));
            spear(c, 0, new V(.2, 1.45 - drop * 1.3, -.25 - drop * .8), new V(shake, -.22 - drop * .3, 1), 1 - span(age, ticks + 9, ticks + 14));
            if (age > 0) return;
            burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, 1.6, -.4), 24, .6);
            c.sound(Layer.IMPACT, "item.trident.hit", 1, .6f);
            c.sound(Layer.IMPACT, "entity.pillager.celebrate", 1, .7f);
        }
    }
    record Feast() implements Effect {
        @Override public int duration() { return 24; }
        @Override public void frame(int age, Canvas c) {
            double q = span(age, 0, 16);
            ham(c, 0, new V(0, 2.5, 0), Quat.axis(V.UP, age * .25), .8 * (1 - in(q)));
            if (age % 5 == 0 && age < 18) { c.sound(Layer.BODY, "entity.generic.eat", .9f, .8f); for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.of(ParticleKind.HEART), VfxMath.polar(.7, i * 2.1 + age, 1.2 + i * .4)); }
            if (age == 20) c.sound(Layer.IMPACT, "entity.player.burp", .9f, .7f);
        }
    }

    // ---- scenes

    /** First the axe comes down, then the man it belongs to. */
    record Arrival() implements Effect {
        static final int AXE = 10, LAND = 26, GRAB = 38, TICKS = 64;
        @Override public int duration() { return TICKS; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            if (age < AXE) {
                double high = 13 * (1 - span(age, 2, AXE));
                axe(c, 0, new Motion.Pose(STUCK.at().add(new V(0, high, 0)), VfxMath.rotate(STUCK.way(), X, -high * .5), VfxMath.rotate(STUCK.face(), X, -high * .5)), 1);
            }
            if (age > AXE && age < LAND) {
                double near = span(age, AXE, LAND);
                sheet(c, 10, .5 * near, 0x101010, new V(0, .05, 0), .4, 1 + near * 1.6, 1 + near * 1.6);
                sheet(c, 11, .5 * near, 0x101010, new V(0, .06, 0), .4 + Math.PI / 4, 1 + near * 1.6, 1 + near * 1.6);
                if (age >= LAND - 8) champion(c, 12, new V(0, 14 * (1 - span(age, LAND - 8, LAND)), 0), Quat.IDENTITY, Stance.FALLING);
            }
            if (age == AXE) { c.sound(Layer.IMPACT, "block.anvil.land", .8f, .6f); c.sound(Layer.IMPACT, "block.sand.break", 1, .5f); dust(c, new V(-.9, .1, 1.4), 14, .18); }
            if (age >= AXE && age < LAND) debris(c, 0, SAND, 7, new V(-.9, .2, 1.4), .1, .3, age - AXE, .18 * (1 - span(age, AXE + 8, LAND)) + .01);
            if (age == LAND) {
                dust(c, new V(0, .1, 0), 40, .42);
                wave(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 22, .6);
                c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, .6f);
                c.sound(Layer.IMPACT, "entity.generic.explode", .5f, .6f);
            }
            if (age >= LAND) plates(c, 12, 2.4, age - LAND, 22);
            if (age == GRAB) c.sound(Layer.IMPACT, "item.armor.equip_leather", 1, .6f);
            if (age == GRAB + 10) { c.sound(Layer.IMPACT, "entity.piglin_brute.angry", 1, .6f); c.sound(Layer.IMPACT, "item.goat_horn.sound.0", .5f, 1); }
        }
    }
    /** Slabs of sand stand up in a circle and sink again. 16 slots. */
    private static void plates(Canvas c, int slot, double radius, int t, int ticks) {
        double up = out(span(t, -1, 4)), gone = in(span(t, ticks * .5, ticks));
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * 2 * i / 10 + jitter(7, i) * .16, size = (.9 + .35 * noise(7, i)) * (1 - gone) * radius / 2.6;
            if (size > .04) c.model(slot + i, i % 3 == 0 ? SAND : ROCK, VfxMath.polar(radius * (i % 2 == 0 ? .88 : .56) * up, a, .1 - gone * .3), new V(size, .32 * size, size * .8), Quat.axis(V.UP, a).mul(Quat.axis(X, -.75 * up)));
        }
        debris(c, slot + 10, ROCK, 6, new V(0, .2, 0), .22, .42, t, .24 * (1 - gone) + .01);
    }
    /** His right arm is tired, so he asks for the other axe. It comes from the third row. */
    record SecondAxe() implements Effect {
        static final int CATCH = 28, TICKS = 46;
        private static final V SEAT = new V(8, 8, 9);
        @Override public int duration() { return TICKS; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            V hand = left(SCOLD).at();
            if (age >= 10 && age < CATCH) {
                double q = span(age, 10, CATCH), spin = (1 - q) * 13;
                V way = VfxMath.rotate(left(SCOLD).way(), X, -spin), face = VfxMath.rotate(left(SCOLD).face(), X, -spin);
                axe(c, 0, new Motion.Pose(SEAT.lerp(hand, q).add(new V(0, swell(q) * 2.4, 0)), way, face), 1);
                if (age % 4 == 0) c.sound(Layer.BODY, "entity.player.attack.sweep", .6f, .6f);
            }
            if (age == 4) c.sound(Layer.IMPACT, "entity.piglin_brute.ambient", 1, .7f);
            if (age == CATCH) { c.sound(Layer.IMPACT, "item.shield.block", 1, .6f); c.sound(Layer.IMPACT, "item.trident.return", 1, .5f); burst(c, Layer.IMPACT, ParticleKind.CRIT, hand, 18, .4); }
            if (age >= TICKS - 6 && age < TICKS) { c.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), new V(0, 4.6, 0)); if (age == TICKS - 4) c.sound(Layer.IMPACT, "block.anvil.land", .6f, 1.3f); }
        }
    }
    /** It is hot, and the buckle was always too tight. */
    record Undress() implements Effect {
        static final int RIP = 16, TICKS = 40;
        @Override public int duration() { return TICKS; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            if (age < RIP && age % 5 == 0) c.sound(Layer.BODY, "item.armor.equip_leather", .9f, .5f + age * .02f);
            if (age < RIP) return;
            double q = span(age, RIP, TICKS);
            V at = new V(0, 2.1, .3).lerp(new V(-7, 8, 10), q).add(new V(0, swell(q) * 2.6, 0));
            Quat turn = Quat.axis(new V(1, .4, .2), q * 14);
            if (q < 1) {
                c.model(0, LEATHER, at, new V(1.25, 1.1, .2), turn);
                for (int i = -1; i < 2; i += 2) c.model(2 + i, GOLD, at.add(turn.rotate(new V(i * .72, .5, 0))), new V(.4, .26, .5), turn);
            }
            debris(c, 5, LEATHER, 8, new V(0, 2, .2), .16, .22, age - RIP, .2 * (1 - span(age, RIP + 8, RIP + 20)) + .01);
            if (age == RIP) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, 2, .3), 24, .5);
                c.sound(Layer.IMPACT, "entity.zombie.break_wooden_door", .6f, 1.2f);
                c.sound(Layer.IMPACT, "entity.ravager.roar", .8f, 1.2f);
                c.sound(Layer.IMPACT, "item.goat_horn.sound.1", .5f, 1);
            }
        }
    }

    // ---- what he does

    /** One axe through half a circle. The second cut runs the other way round. */
    record Cleave(int windup, double range, double degrees, boolean mirrored) implements Effect {
        @Override public int duration() { return windup + 14; }
        @Override public void frame(int age, Canvas c) {
            if (age == 2) c.sound(Layer.BODY, "entity.piglin_brute.ambient", .8f, .6f);
            if (age == windup - 3) c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .4f);
            if (age == windup) { c.sound(Layer.IMPACT, "item.trident.riptide_1", .6f, .5f); c.sound(Layer.IMPACT, "block.sand.break", 1, .5f); }
            double cut = out(span(age, windup - 3, windup + 2)), fade = 1 - span(age, windup + 3, windup + 12), side = mirrored ? -1 : 1;
            if (cut <= 0 || fade <= 0) return;
            double wide = degrees * cut, middle = side * Math.toRadians(-degrees / 2 + wide / 2);
            for (int i = 0; i < 3; i++)
                crescent(c, i * 8, i == 0 ? PALE : BLADE, new V(0, 1.5 - i * .3, 0), new V(0, 1, .06 * i), VfxMath.polar(1, middle - side * i * .12, 0), range * (.92 - i * .2), wide * (1 - i * .16), 8, (1.05 - i * .22) * fade);
            debris(c, 24, SAND, 8, VfxMath.polar(range * .6, middle, .2), .14, .24, age - windup + 3, .2 * fade + .01);
            if (age < windup + 3) for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .08), VfxMath.polar(range * .8, side * (Math.toRadians(-degrees / 2) + Math.toRadians(wide) * i / 7), .2));
        }
    }
    /** He scrapes the sand like a bull, and then there is only dust. */
    record Rush(int windup, int run, double speed) implements Effect {
        @Override public int duration() { return windup + run; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            if (age < windup) {
                int kick = age % 9;
                debris(c, 0, SAND, 6, new V(age / 9 % 2 == 0 ? .4 : -.4, .1, -.6), .13, .2, kick, .2 * span(age, 0, 8));
                if (kick == 0) { c.sound(Layer.BODY, "block.sand.break", 1, .5f); c.sound(Layer.BODY, "entity.ravager.step", .7f, .7f); }
                for (int i = -1; i < 2; i += 2) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, new V(i * .5, -.2, 1), .12), new V(i * .2, 2.9, .7));
                return;
            }
            double z = (age - windup) * speed;
            if (age == windup) c.sound(Layer.IMPACT, "entity.ravager.roar", 1, 1);
            if (age % 4 == 0) c.soundAt(Layer.BODY, new V(0, 0, z), "entity.ravager.step", 1, .5f);
            for (int i = -1; i < 2; i += 2) c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, new V(i, .5, -.4), .16), new V(i * .6, .2, z));
            // Slabs fly up behind his heels.
            for (int i = 0; i < 8; i++) {
                double born = i * run / 8.0, t = age - windup - born;
                if (t < 0 || t > 10) continue;
                c.model(8 + i, i % 2 == 0 ? ROCK : SAND, new V((i % 2 == 0 ? 1 : -1) * (.7 + t * .06), .1 + .3 * t - .035 * t * t, born * speed), .5 * (1 - t / 11), Quat.axis(scatter(4, i), t * .4));
            }
        }
    }
    /** The wall was there first. */
    record Wall(boolean met) implements Effect {
        @Override public int duration() { return 26; }
        @Override public void frame(int age, Canvas c) {
            debris(c, 0, ROCK, met ? 5 : 12, new V(0, 1.7, 1.3), .14, .24, age, .36 * (1 - span(age, 14, 26)) + .01);
            if (age > 0) return;
            for (int i = 0; i < 16; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, scatter(9, i), .22), new V(0, 1.6, 1.2));
            c.sound(Layer.IMPACT, met ? "entity.ravager.attack" : "entity.generic.explode", .7f, .7f);
            if (!met) { c.sound(Layer.IMPACT, "entity.ravager.stunned", 1, .8f); c.sound(Layer.IMPACT, "block.stone.break", 1, .5f); }
        }
    }
    /** Golden stars go round his head. */
    record Stars(int ticks, double force) implements Effect {
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, Canvas c) {
            double size = envelope(age, 6, ticks, 6) * (.24 + .1 * force);
            for (int i = 0; i < 4; i++) {
                double a = age * .2 + i * Math.PI / 2;
                V at = VfxMath.polar(.95, a, 3.95 + Math.sin(age * .25 + i * 1.6) * .14);
                for (int j = 0; j < 2 && size > .03; j++) c.model(i * 2 + j, BossVfx.GOLD, at, new V(size, size, size * .35), Quat.axis(V.UP, a).mul(Quat.axis(V.FORWARD, age * .1 + j * Math.PI / 4)));
            }
            if (age % 14 == 0) c.sound(Layer.BODY, "block.amethyst_block.chime", .7f, 1.5f);
        }
    }
    /** The way of a thrown axe, for the picture and for the blow: out on one side, back on the other. */
    record Loop(double far, int side, double turn) {
        static final int TICKS = 46;
        static final double RADIUS = 1.3;
        static V shape(double t, double far, int side) {
            double a = Math.PI * 2 * t / TICKS;
            return new V(side * Math.sin(a) * far * .3, 0, far * (1 - Math.cos(a)) / 2);
        }
        /** Turned so that the axe comes by at this distance in this direction on its way out. */
        static Loop through(double distance, int side, double angle) {
            double far = Math.clamp(distance + 2.5, 6, 12), off = 0, best = 99;
            for (int i = 1; i < TICKS / 2; i++) {
                V p = shape(i, far, side);
                double miss = Math.abs(p.length() - distance);
                if (miss < best) { best = miss; off = Math.atan2(p.x(), p.z()); }
            }
            return new Loop(far, side, angle - off);
        }
        V at(double t) { return VfxMath.rotate(shape(t, far, side), V.UP, turn); }
        boolean covers(double x, double z) {
            for (int i = 0; i < TICKS; i++) { V p = at(i); if (Math.hypot(x - p.x(), z - p.z()) <= RADIUS) return true; }
            return false;
        }
    }
    record Hurl(List<Loop> loops, int windup) implements Effect {
        private static final int BOARDS = 15;
        @Override public int duration() { return windup + Loop.TICKS; }
        @Override public void frame(int age, Canvas c) {
            for (int n = 0; n < loops.size(); n++) {
                Loop loop = loops.get(n);
                double t = age - windup, seen = span(age, 0, 10) * (BOARDS + 3), pulse = .24 + .3 * span(age, windup - 14, windup);
                for (int i = 0; i < BOARDS; i++) {
                    double mid = (i + .5) * Loop.TICKS / BOARDS, left = Math.clamp((mid + 3 - t) / 4, 0, 1) * Math.clamp(seen - i, 0, 1);
                    if (left < .05) continue;
                    V a = loop.at(i * (double) Loop.TICKS / BOARDS), b = loop.at((i + 1.0) * Loop.TICKS / BOARDS), way = b.sub(a);
                    sheet(c, n * 24 + i, pulse * left, EMBER, a.lerp(b, .5).add(new V(0, .05 + n * .02, 0)), Math.atan2(way.x(), way.z()), Loop.RADIUS * 2, way.length() + .25);
                }
                if (t < 0) continue;
                V at = loop.at(t).add(new V(0, 1.25, 0));
                double spin = t * 1.15 * loop.side();
                V way = new V(Math.sin(spin), .06, Math.cos(spin));
                axe(c, n * 24 + 15, new Motion.Pose(at.sub(way.mul(.8)), way, new V(Math.cos(spin), 0, -Math.sin(spin))), 1);
                if (age % 2 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .05), at.sub(new V(0, 1.1, 0)));
                if ((int) t % 6 == 0) c.soundAt(Layer.BODY, at, "entity.player.attack.sweep", .9f, .5f);
            }
            if (age == 2) c.sound(Layer.BODY, "entity.piglin_brute.angry", .8f, .8f);
            if (age == windup) c.sound(Layer.IMPACT, "item.trident.throw", 1, .5f);
        }
    }
    /** He turns, both axes out, and the sand turns with him. */
    record Whirl(int windup, int ticks, double far, double radius, boolean two) implements Effect {
        static final double TURN = 11;
        @Override public int duration() { return windup + ticks + 6; }
        @Override public void frame(int age, Canvas c) {
            if (age == 3) c.sound(Layer.BODY, "block.grindstone.use", .7f, .5f);
            double t = age - windup;
            if (t < 0) return;
            double fade = 1 - span(t, ticks, ticks + 6), turned = Math.min(t, ticks) * Math.PI * 2 / TURN;
            V at = new V(0, 0, far * Math.min(t, ticks) / ticks);
            for (int i = 0; i < (two ? 2 : 1); i++) {
                V toward = VfxMath.polar(1, turned - Math.PI / 2 + i * Math.PI - 1.2, 0);
                crescent(c, i * 15, PALE, at.add(new V(0, 1.6, 0)), V.UP, toward, radius * .95, 135, 8, 1.05 * fade);
                crescent(c, i * 15 + 8, BLADE, at.add(new V(0, 1.15, 0)), V.UP, toward, radius * .72, 110, 7, .85 * fade);
            }
            for (int i = 0; i < 8; i++) {
                double a = turned * .7 + i * Math.PI / 4;
                c.model(30 + i, i % 2 == 0 ? SAND : ROCK, at.add(VfxMath.polar(radius * (.75 + .2 * noise(5, i)), a, .25 + .9 * noise(6, i) + .2 * Math.sin(t * .3 + i))), .26 * fade * span(t, 0, 8) + .01, Quat.axis(scatter(5, i), t * .5));
            }
            if (age % 2 == 0) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .1), at.add(VfxMath.polar(radius * .9, turned + i * 2.1, .15)));
            if (t < ticks && (int) t % 5 == 0) c.soundAt(Layer.BODY, at, "entity.player.attack.sweep", 1, .5f + .2f * (float) (t / ticks));
        }
    }
    /** He lands on both feet and both blades. */
    record Stomp(int land, double radius) implements Effect {
        @Override public int duration() { return land + 22; }
        @Override public void frame(int age, Canvas c) {
            if (age == 3) c.sound(Layer.BODY, "entity.piglin_brute.angry", .9f, .7f);
            if (age == land - 14) c.sound(Layer.BODY, "entity.ravager.step", 1, .5f);
            if (age < land) return;
            plates(c, 0, radius, age - land, 22);
            if (age > land) return;
            dust(c, new V(0, .1, 0), 28, .34);
            wave(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 18, .5);
            c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, .7f);
            c.sound(Layer.IMPACT, "entity.generic.explode", .5f, .7f);
        }
    }
    /** Six lines from the middle of the blow, for the picture and for the hurt. */
    record Cracks(double turned) {
        static final int LINES = 6, RUN = 9;
        static final double NEAR = 2, FAR = 10.5, HALF = .8;
        static double reach(double t) { return NEAR + (FAR - NEAR) * Math.clamp((t + 1) / RUN, 0, 1); }
        boolean covers(double x, double z, double reach) {
            double r = Math.hypot(x, z), off = Math.IEEEremainder(Math.atan2(x, z) - turned, Math.PI * 2 / LINES);
            return r >= NEAR && r <= reach && Math.abs(Math.sin(off)) * r <= HALF;
        }
    }
    record Split(Cracks cracks, int windup) implements Effect {
        @Override public int duration() { return windup + Cracks.RUN + 14; }
        @Override public void frame(int age, Canvas c) {
            double t = age - windup, length = Cracks.FAR - Cracks.NEAR, grow = out(span(age, 0, 7)), fill = span(age, 0, windup), gone = span(t, Cracks.RUN, Cracks.RUN + 8);
            for (int i = 0; i < Cracks.LINES; i++) {
                double a = cracks.turned + i * Math.PI * 2 / Cracks.LINES;
                if (gone < 1) {
                    double edge = length * grow, line = length * fill;
                    sheet(c, i, (.24 + .2 * fill) * (1 - gone), EMBER, VfxMath.polar(Cracks.NEAR + edge / 2, a, .05), a, Cracks.HALF * 2, edge);
                    if (line > .1) sheet(c, 6 + i, .75 * (1 - gone), 0x3A1206, VfxMath.polar(Cracks.NEAR + line / 2, a, .07), a, .34, line);
                }
                for (int j = 0; j < 4 && t >= 0; j++) {
                    double at = Cracks.NEAR + length * (j + .6) / 4, since = t - (j + .6) * Cracks.RUN / 4, up = out(span(since, 0, 3)) * (1 - in(span(since, 6, 13)));
                    if (up > .04) column(c, 12 + i * 4 + j, j % 2 == 0 ? ROCK : SAND, VfxMath.polar(at, a, -.2), new V(Math.sin(a) * .5, 1, Math.cos(a) * .5), (1.7 - j * .18) * up, .62, a + j);
                }
            }
            if (age % 7 == 0 && t < 0) c.sound(Layer.BODY, "block.deepslate.break", .8f, .5f + .5f * (float) fill);
            if (t == 0) { c.sound(Layer.IMPACT, "entity.generic.explode", .6f, .9f); c.sound(Layer.IMPACT, "block.stone.break", 1, .5f); }
            if (t >= 0 && t < Cracks.RUN) for (int i = 0; i < Cracks.LINES; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .2), VfxMath.polar(Cracks.reach(t), cracks.turned + i * Math.PI / 3, .2));
        }
    }
    /** A golden circle: come in. Its pieces fill while somebody takes him at his word. */
    record Dare(Kit kit, int ticks, double radius) implements Effect {
        private static final int PIECES = 12;
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, Canvas c) {
            double in = out(span(age, 0, 8)), left = 1 - span(age, 8, ticks);
            for (int i = 0; i < PIECES; i++) {
                double a = Math.PI * 2 * i / PIECES;
                boolean answered = kit.nerve * PIECES > i;
                c.model(i, answered ? BossVfx.LIGHT : BossVfx.GOLD, VfxMath.polar(radius, a, .1 + (answered ? .22 : 0)), new V(radius * .4 * in, answered ? .5 : .08, answered ? .24 : .05 + .14 * left), Quat.axis(V.UP, a));
            }
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + Math.PI / 4, r = radius - .4 - (age * .07 + i * .0) % 2;
                V tip = VfxMath.polar(r - .5, a, .1);
                for (int j = 0; j < 2; j++) c.beam(PIECES + i * 2 + j, BossVfx.GOLD, tip, VfxMath.polar(r, a + (j == 0 ? .13 : -.13), .1), .1 * in);
            }
            if (age == 4 || age == 18) c.sound(Layer.IMPACT, "entity.piglin_brute.ambient", 1, .6f + age * .01f);
            if (age % 10 == 0) c.sound(Layer.BODY, "block.note_block.snare", .7f, .6f);
        }
    }
    record Answer() implements Effect {
        @Override public int duration() { return 16; }
        @Override public void frame(int age, Canvas c) {
            debris(c, 0, BossVfx.GOLD, 10, new V(0, 2.4, .4), .2, .3, age, .18 * (1 - span(age, 6, 16)) + .01);
            if (age > 0) return;
            c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, GOLDEN), new V(0, 2, .4));
            c.sound(Layer.IMPACT, "entity.piglin_brute.hurt", 1, .7f);
            c.sound(Layer.IMPACT, "entity.pillager.celebrate", 1, 1);
            c.sound(Layer.IMPACT, "item.shield.break", .8f, .7f);
        }
    }

    // ---- the end

    /** He drops the axe, sits down in the sand, laughs, puts up his arm for the winner, and climbs back over the wall to his supper. */
    record Bow() implements Effect {
        static final int SIT = 14, PROUD = 42, RISE = 74, JUMP = 82, TICKS = 96;
        @Override public int duration() { return TICKS; }
        @Override public double extent() { return 26; }
        @Override public void frame(int age, Canvas c) {
            Stance pose = Stance.STANDING.blend(Stance.SITTING, in(span(age, 4, SIT)));
            if (age >= SIT) pose = Stance.SITTING.blend(Stance.LAUGHING, smooth(span(age, SIT + 4, SIT + 10)) * (1 - smooth(span(age, PROUD - 5, PROUD))));
            if (age >= PROUD) pose = Stance.SITTING.blend(Stance.PROUD, smooth(span(age, PROUD, PROUD + 7)));
            if (age >= RISE) pose = Stance.PROUD.blend(Stance.CROUCHED, smooth(span(age, RISE, RISE + 5))).blend(Stance.JUMPING, out(span(age, JUMP - 2, JUMP + 2)));
            boolean laughs = age > SIT + 6 && age < PROUD - 4;
            double away = span(age, JUMP, TICKS), shake = laughs ? Math.abs(Math.sin(age * .75)) * .09 : 0;
            V at = new V(0, shake + swell(span(age, 4, SIT)) * .25 + away * 8.5 + swell(away) * 2.5, -away * 12);
            champion(c, 0, at, Quat.axis(V.UP, out(span(age, RISE, JUMP)) * Math.PI), pose);
            // The axe stands for a moment longer than he does.
            double tip = in(span(age, 8, 20)), gone = 1 - in(span(age, TICKS - 10, TICKS));
            axe(c, 26, LEANING.blend(Motion.pose(new V(-2.2, .12, .9), new V(-1, 0, .25), new V(.25, 0, 1)), tip), gone);
            if (age == SIT) { dust(c, new V(0, .1, 0), 24, .22); c.sound(Layer.IMPACT, "item.mace.smash_ground", 1, .5f); }
            if (age == 20) c.sound(Layer.IMPACT, "block.anvil.land", .5f, 1.2f);
            if (laughs && age % 5 == 0) c.sound(Layer.BODY, "entity.piglin_brute.ambient", 1, .9f + (age % 3) * .12f);
            if (age == PROUD + 5) { c.sound(Layer.IMPACT, "item.goat_horn.sound.0", .6f, 1); c.sound(Layer.IMPACT, "entity.pillager.celebrate", 1, .8f); }
            if (age == JUMP) { dust(c, new V(0, .1, 0), 20, .3); c.sound(Layer.IMPACT, "entity.ravager.step", 1, .6f); }
        }
    }
    /** Gold paper, light, and for once everybody looks at him. */
    record Winner() implements Effect {
        private static final int[] COLOURS = {0xE8B84B, 0xE8742C, 0xB8322A};
        @Override public int duration() { return 50; }
        @Override public void frame(int age, Canvas c) {
            double light = envelope(age, 8, 50, 12);
            ring(c, 20, BossVfx.GOLD, new V(0, .08, 0), V.UP, 1.1 * light, 8, .1 * light, age * .03);
            for (int i = 0; i < 18; i++) {
                double t = (age + i * 3) % 34, a = i * 2.4 + t * .05;
                c.model(i, i % 3 == 0 ? TOMATO : i % 3 == 1 ? BossVfx.GOLD : LEATHER, VfxMath.polar(.8 + 1.5 * noise(3, i), a, 5 - t * .15), new V(.16, .02, .22).mul(light + .01), Quat.axis(scatter(8, i), t * .3));
            }
            if (age % 12 == 4) {
                V at = VfxMath.polar(3, age * 1.3, 5);
                for (int i = 0; i < 18; i++) c.point(Layer.IMPACT, Paint.trail(COLOURS[age / 12 % 3], scatter(age, i).mul(2.2), 14), at);
                c.soundAt(Layer.IMPACT, at, "entity.firework_rocket.large_blast", .8f, .9f + age * .005f);
            }
        }
    }
}
