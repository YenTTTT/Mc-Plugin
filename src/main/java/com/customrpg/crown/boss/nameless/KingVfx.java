package com.customrpg.crown.boss.nameless;

import com.customrpg.crown.boss.BossVfx;
import com.customrpg.crown.boss.Motion;
import com.customrpg.crown.boss.Puppet;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;
import java.util.function.LongSupplier;

import static com.customrpg.crown.boss.nameless.KingParts.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What one sees and hears of the king himself, of the thirteen lamps and of the end. His lessons are in {@link Lessons}. */
final class KingVfx {
    private KingVfx() {}
    static final int LAMPS = 13;
    private static final V X = new V(1, 0, 0);
    /** A slow tune of thirteen notes. The lamps play it when they are lit, and all of it is heard once at the end. */
    private static final float[] TUNE = {.71f, .79f, .94f, 1.06f, .94f, .79f, 1.06f, 1.19f, 1.41f, 1.19f, 1.06f, .94f, 1.41f};
    private static final Look PALE = Look.block("light_gray_stained_glass"), STONE = Look.block("polished_deepslate"), CRACK = Look.block("cobbled_deepslate"), POST = Look.block("polished_blackstone_bricks"),
            COLD = Look.block("soul_lantern[hanging=false]"), LIT = Look.block("lantern[hanging=false]"), INK = Look.block("black_concrete");
    private static Look glow(double alpha, int rgb) { return Look.sheet((int) (255 * Math.clamp(alpha, 0, 1)) << 24 | rgb); }
    private static void dust(Canvas c, V at, int count, double speed) {
        for (int i = 0; i < count; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, Math.PI * 2 * i / count, .2), speed), at);
    }

    // ---- he wakes

    /** Twelve pieces lie around a kneeling king. They rise one after the other, and then he does. */
    record Awakening() implements Effect {
        static final int EYES = 8, PIECES_FROM = 14, STAND = 48, PULL = 66, TICKS = 78;
        @Override public int duration() { return TICKS + 8; }
        @Override public void frame(int age, Canvas c) {
            if (age == 0) c.sound(Layer.IMPACT, "block.respawn_anchor.ambient", .8f, .5f);
            if (age == EYES) c.sound(Layer.IMPACT, "block.beacon.activate", .8f, .5f);
            for (int i = 0; i < 12; i++) if (age == PIECES_FROM + i * 5 / 2) c.sound(Layer.BODY, "block.amethyst_block.chime", .8f, TUNE[i]);
            if (age == STAND) { c.sound(Layer.IMPACT, "item.armor.equip_netherite", 1, .5f); c.sound(Layer.IMPACT, "block.deepslate.break", .6f, .5f); }
            if (age > STAND && age < STAND + 14 && age % 2 == 0) for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.of(ParticleKind.ASH), new V(jitter(age, i), 3 - i * .5, jitter(age, i + 9)));
            if (age == PULL) {
                c.sound(Layer.IMPACT, "item.trident.return", 1, .5f);
                c.sound(Layer.IMPACT, "block.anvil.land", .4f, .5f);
                dust(c, new V(0, .1, 1.2), 24, .3);
                wave(c, Layer.IMPACT, ParticleKind.SOUL, new V(0, .2, 1.2), 20, .25);
            }
            // The stone around the sword gives way.
            double up = out(span(age, PULL - 2, PULL + 4)), gone = in(span(age, TICKS - 4, TICKS + 8));
            if (age >= PULL - 2) for (int i = 0; i < 7; i++) c.model(i, CRACK, VfxMath.polar(.55 + .2 * noise(4, i), i * .9, .12 - gone * .3).add(new V(-.15, 0, 1.15)), new V(.5, .22, .36).mul(1 - gone), Quat.axis(V.UP, i * .9).mul(Quat.axis(X, -.7 * up)));
        }
    }

    // ---- his sword

    /** A slow cut from his right to his left that takes the whole room in front of him. */
    record Cleave(int windup, double range, double degrees) implements Effect {
        @Override public int duration() { return windup + 13; }
        @Override public void frame(int age, Canvas c) {
            if (age == 2) c.sound(Layer.BODY, "block.grindstone.use", .6f, .5f);
            if (age == windup - 3) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .5f); c.sound(Layer.IMPACT, "entity.ender_dragon.flap", .7f, .6f); }
            double cut = out(span(age, windup - 3, windup + 3)), fade = 1 - span(age, windup + 4, windup + 13);
            if (cut <= 0 || fade <= 0) return;
            double wide = degrees * cut, middle = Math.toRadians(-degrees / 2 + wide / 2);
            for (int i = 0; i < 2; i++) crescent(c, i * 9, i == 0 ? EYE : PALE, new V(0, 1.6 - i * .25, 0), new V(0, 1, .05), VfxMath.polar(1, middle - i * .16, 0), range * (.95 - i * .24), wide * (1 - i * .2), 9, (i == 0 ? .5 : 1.1) * fade);
            if (age < windup + 4) for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .08), VfxMath.polar(range * .9, Math.toRadians(-degrees / 2) + Math.toRadians(wide) * i / 9, .2));
        }
    }
    /** The sword comes down like a verdict, and the floor splits along a line. */
    record Verdict(int windup, double length, double width) implements Effect {
        @Override public int duration() { return windup + 26; }
        @Override public void frame(int age, Canvas c) {
            if (age == 3) c.sound(Layer.BODY, "item.armor.equip_netherite", .9f, .5f);
            if (age == windup - 4) c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .5f);
            if (age < windup) return;
            int t = age - windup;
            double gone = in(span(t, 14, 26));
            for (int i = 0; i < 9; i++) {
                double z = 1.8 + (length - 2) * i / 8.0, up = out(span(t, i * .5, i * .5 + 3)) * (1 - gone), hand = i % 2 == 0 ? 1 : -1;
                if (up < .04) continue;
                c.model(i * 2, i % 3 == 0 ? STONE : CRACK, new V(hand * width * .27, .2 * up, z), new V(width * .42, .4, 1.5).mul(up), Quat.axis(V.FORWARD, hand * .5 * up).mul(Quat.axis(V.UP, jitter(6, i) * .3)));
                c.model(i * 2 + 1, EYE, new V(jitter(9, i) * .15, .08, z), new V(.26 * up, .1, 1.7), Quat.axis(V.UP, jitter(2, i) * .25));
            }
            if (t < 6) for (int i = -1; i < 2; i += 2) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, new V(i, .4, 0), .2), new V(0, .2, 2 + length * t / 6.0));
            if (t > 0) return;
            dust(c, new V(0, .1, 3), 18, .3);
            c.shake(8);
            c.soundAt(Layer.IMPACT, new V(0, 0, 3), "block.anvil.land", .7f, .5f);
            c.soundAt(Layer.IMPACT, new V(0, 0, 3), "entity.generic.explode", .6f, .6f);
            c.soundAt(Layer.IMPACT, new V(0, 0, 5), "block.deepslate.break", 1, .5f);
        }
    }

    // ---- the crown

    /** Pieces fly out of the crown, stand in the floor for a moment and fly home. The middle one does not come home. Local +z is where he looks. */
    record Fan(int windup, double[] ways, double length, int[] pieces) implements Effect {
        static final int OUT = 16, HOLD = 18, BACK = 16, FLIGHT = OUT + HOLD + BACK;
        static final double WIDTH = 1.35, NEAR = 1.2;
        /** Where the one that falters lies down. */
        static final double FALL = 6.5;
        private int middle() { return ways.length / 2; }
        double along(int piece, double t) {
            double far = t < OUT ? NEAR + (length - NEAR) * out(span(t, 0, OUT)) : length - (length - NEAR) * in(span(t, OUT + HOLD, FLIGHT));
            return piece == middle() && t > OUT ? Math.max(FALL, far) : far;
        }
        boolean covers(int t, double x, double z) {
            if (t < 0 || t >= FLIGHT || t > OUT && t < OUT + HOLD) return false;
            for (int i = 0; i < ways.length; i++) {
                double far = along(i, t), before = along(i, t - 1), along = x * Math.sin(ways[i]) + z * Math.cos(ways[i]), off = x * Math.cos(ways[i]) - z * Math.sin(ways[i]);
                if (Math.abs(far - before) > .02 && Math.abs(off) < WIDTH / 2 && along > Math.min(far, before) - .7 && along < Math.max(far, before) + .7) return true;
            }
            return false;
        }
        @Override public int duration() { return windup + FLIGHT + 3; }
        @Override public double extent() { return 30; }
        @Override public void frame(int age, Canvas c) {
            int t = age - windup;
            double shown = out(span(age, 0, 6)) * (1 - span(t, FLIGHT - 2, FLIGHT + 3)), near = t < 0 ? span(age, 0, windup) : t < OUT ? 1 : span(t, OUT, OUT + HOLD);
            for (int i = 0; i < ways.length; i++) {
                double a = ways[i], middle = (NEAR + length) / 2;
                V side = new V(Math.cos(a), 0, -Math.sin(a));
                for (int j = -1; j < 2; j += 2) c.model(i * 4 + (j + 1) / 2, glow(.35 + .45 * near * shown, SOUL), VfxMath.polar(middle, a, .06).add(side.mul(j * WIDTH / 2)), new V(.1 * shown, length - NEAR, 1), flat(a));
                if (t < 0) c.model(i * 4 + 2, glow(.7, WARM), VfxMath.polar(NEAR + (length - NEAR) * near, a, .08), new V(WIDTH * shown, .22, 1), flat(a));
                if (t >= FLIGHT) continue;
                double q = smooth(span(age, 2 + i, windup - 6));
                V orbit = VfxMath.polar(1.1, a * 2, 5.1), from = orbit.lerp(VfxMath.polar(NEAR, a, 1.5), q).add(new V(0, swell(q) * .8, 0));
                boolean flying = t >= 0 && t < OUT || t > OUT + HOLD;
                V at = t < 0 ? from : VfxMath.polar(along(i, t), a, t < OUT ? 1.1 - .5 * span(t, OUT - 4, OUT) : t < OUT + HOLD ? .55 + .05 * jitter(i, age) * near : .9);
                Quat turn = Quat.axis(V.UP, a).mul(flying ? Quat.axis(V.UP, age * 1.1).mul(Quat.axis(X, Math.PI / 2)) : Quat.axis(X, t < 0 ? q * Math.PI / 2 : 2.6));
                piece(c, i * 4 + 3, pieces[i], at, turn, 1.2 + .9 * (t < 0 ? q : 1), false, false);
                if (flying) c.point(Layer.BODY, Paint.of(ParticleKind.END_ROD), at);
                if (t == OUT) { c.soundAt(Layer.IMPACT, at, "block.netherite_block.hit", .8f, 1.2f); c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .2), at); }
            }
            if (age == 1) c.sound(Layer.BODY, "block.amethyst_block.resonate", 1, .6f);
            if (t == 0) { c.sound(Layer.IMPACT, "item.trident.throw", 1, .7f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .8f, 1.2f); }
            if (t == OUT + HOLD) c.sound(Layer.IMPACT, "item.trident.return", 1, .8f);
        }
    }
    /** A piece has fallen out of the crown. It lies in the floor and can be broken. */
    static final class Fallen extends TrackedEffect {
        private final int people;
        private final V from;
        private final boolean lit;
        Fallen(Anchor anchor, int people, V from, boolean lit, int ticks) { super(anchor, ticks, 6); this.people = people; this.from = from; this.lit = lit; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double q = span(age, 0, 10), size = 1.9 * (1 - closing);
            V rest = new V(0, .75, 0), at = from.lerp(rest, q).add(new V(0, swell(q) * 1.2, 0));
            Quat turn = Quat.axis(new V(.4, 0, 1), .35 + (1 - q) * 8);
            piece(c, 0, people, at.add(new V(0, q < 1 ? 0 : Math.sin(age * .2) * .02, 0)), turn, size, false, lit && age % 24 > 3);
            if (q >= 1 && closing == 0) BossVfx.beckon(c, 2, rest, .95, out(span(age, 10, 18)), age);
            if (age == 10) { c.sound(Layer.IMPACT, "block.netherite_block.hit", 1, .9f); c.sound(Layer.IMPACT, "block.note_block.bell", .7f, .8f); dust(c, V.ZERO, 12, .15); }
        }
    }
    /** A piece breaks. The colour goes out of it. */
    record Broken(int people) implements Effect {
        @Override public int duration() { return 22; }
        @Override public void frame(int age, Canvas c) {
            debris(c, 0, PEOPLE[people], 6, new V(0, .7, 0), .14, .34, age, .26 * (1 - span(age, 10, 22)) + .01);
            debris(c, 8, GOLD, 6, new V(0, .7, 0), .2, .28, age, .2 * (1 - span(age, 10, 22)) + .01);
            if (age > 0) return;
            burst(c, Layer.IMPACT, ParticleKind.WAX_ON, new V(0, .7, 0), 18, .5);
            c.sound(Layer.IMPACT, "block.amethyst_cluster.break", 1, .6f);
            c.sound(Layer.IMPACT, "item.shield.break", .6f, .8f);
        }
    }

    // ---- he has forgotten who he is

    /** He lifts the sword before his face, and everything close to him is pushed off. */
    record Ward(int windup, double radius) implements Effect {
        @Override public int duration() { return windup + 12; }
        @Override public void frame(int age, Canvas c) {
            int t = age - windup;
            double near = span(age, 0, windup), out = out(span(t, 0, 8)), gone = span(t, 2, 12);
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6 + age * .02, r = t < 0 ? 1.3 + .25 * near : 1.5 + (radius - 1.5) * out, tall = (t < 0 ? .8 * near : 1.5 * (1 - gone));
                if (tall > .04) c.model(i, i % 2 == 0 ? PALE : EYE, VfxMath.polar(r, a, .2 + tall / 2), new V(i % 2 == 0 ? r * .42 : .1, tall, .08), Quat.axis(V.UP, a));
            }
            if (age == 2) c.sound(Layer.BODY, "block.beacon.ambient", .9f, .7f);
            if (t == 0) { c.sound(Layer.IMPACT, "block.beacon.deactivate", 1, .8f); c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .6f, .5f); wave(c, Layer.IMPACT, ParticleKind.SOUL, new V(0, .3, 0), 18, .35); }
        }
    }
    /** The crown cannot hold its pieces any longer. Places are local to the effect. */
    record Rain(List<V> places, double radius, int windup) implements Effect {
        @Override public int duration() { return windup + 16; }
        @Override public double extent() { return 30; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            int t = age - windup;
            for (int i = 0; i < places.size(); i++) {
                V at = places.get(i);
                double q = in(span(age, windup - 13, windup)), hang = pop(span(age, 2 + i * 2, 12 + i * 2)), gone = in(span(t, 6, 16));
                double near = span(age, 0, windup), seen = out(span(age, 0, 5)) * (1 - span(t, 0, 5));
                // Two squares across each other: the place, and how soon.
                if (seen > .03) for (int j = 0; j < 2; j++) {
                    c.model(200 + i * 4 + j, glow((.2 + .2 * near) * seen, SOUL), at.add(new V(0, .05 + j * .01, 0)), new V(radius * 1.72, radius * 1.72, 1), flat(j * Math.PI / 4));
                    c.model(202 + i * 4 + j, glow(.45 * seen, WARM), at.add(new V(0, .07 + j * .01, 0)), new V(radius * 1.72 * near, radius * 1.72 * near, 1), flat(j * Math.PI / 4));
                }
                if (t < 6) c.model(i * 2, t > 4 ? DULL : GOLD, at.add(new V(0, .7 + 6.3 * (1 - q), 0)), new V(.8, 1.5, .24).mul(hang), Quat.axis(V.UP, i + age * .03 * (1 - q)).mul(Quat.axis(X, Math.PI)));
                if (t >= 0) debris(c, 100 + i * 8, i % 2 == 0 ? DULL : CRACK, 5, at.add(new V(0, .3, 0)), .16, .3, t, .34 * (1 - gone) + .01);
                if (t == 0) { c.soundAt(Layer.IMPACT, at, "block.amethyst_cluster.break", .9f, .5f); c.soundAt(Layer.IMPACT, at, "block.deepslate.break", .8f, .7f); dust(c, at, 8, .18); }
            }
            if (age == 2) c.sound(Layer.BODY, "block.amethyst_block.resonate", .8f, .5f);
        }
    }
    /** One of the last pieces goes out. */
    record Snap() implements Effect {
        @Override public int duration() { return 18; }
        @Override public void frame(int age, Canvas c) {
            debris(c, 0, DULL, 5, V.ZERO, .12, .16, age, .22 * (1 - span(age, 8, 18)) + .01);
            if (age == 0) { c.sound(Layer.IMPACT, "block.amethyst_cluster.break", .8f, .7f); c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, WARM), V.ZERO); }
        }
    }

    // ---- the lamps

    enum Flame { OUT, LIT, EMBER }
    /** The thirteen lamps along the wall: who is lit, whose name has been read, and whether the dark is on its way. */
    static final class Hall {
        final Flame[] flames = new Flame[LAMPS];
        final long[] since = new long[LAMPS];
        /** Which one it was and what was read, in the order in which they were lit. */
        final int[] order = new int[LAMPS];
        final String[] names = new String[LAMPS];
        final double radius;
        boolean dark;
        Hall(double radius, long now) {
            this.radius = radius;
            for (int i = 0; i < LAMPS; i++) { flames[i] = Flame.OUT; since[i] = now; }
        }
        V at(int lamp) { return VfxMath.polar(radius, lamp * Math.PI * 2 / LAMPS, 0); }
    }
    static final class Lamps extends TrackedEffect {
        static final int RISE = 26;
        private final Hall hall;
        private final double reach;
        private final LongSupplier clock;
        private double green;
        Lamps(Anchor anchor, Hall hall, double reach, LongSupplier clock) { super(anchor, VfxRuntime.MAX_DURATION, 12); this.hall = hall; this.reach = reach; this.clock = clock; }
        @Override public int modelBudget() { return 56; }
        @Override protected void draw(int age, double closing, Canvas c) {
            green += ((hall.dark ? 1 : 0) - green) * .2;
            for (int i = 0; i < LAMPS; i++) {
                double up = pop(span(age, i * 1.5, i * 1.5 + 10)) * (1 - closing), a = i * Math.PI * 2 / LAMPS;
                if (up < .05) continue;
                V at = hall.at(i);
                long lit = clock.getAsLong() - hall.since[i];
                Flame flame = hall.flames[i];
                double big = flame == Flame.LIT ? 1.35 + .5 * swell(span(lit, 0, 12)) + .04 * Math.sin(age * .4 + i) : .95;
                column(c, i * 4, POST, at, V.UP, 1.25 * up, .26, a);
                c.model(i * 4 + 1, flame == Flame.LIT ? LIT : flame == Flame.OUT ? COLD.light(6) : LIT.light(3), at.add(new V(0, 1.25 * up + .5 * big * up, 0)), big * up, Quat.axis(V.UP, a));
                // Green is where the dark will not reach.
                if (green > .05 && flame != Flame.EMBER) c.model(i * 4 + 2, glow(.4 * green, 0x58D68D), at.add(new V(0, .05, 0)), new V(reach * 1.45, reach * 1.45, 1), flat(a));
                if (flame == Flame.LIT && lit < 70 && hall.names[i] != null) {
                    double q = span(lit, 4, 18), gone = span(lit, 54, 70);
                    if (q > 0 && gone < 1) c.model(i * 4 + 3, Look.glyph(hall.names[i], (int) (250 * q * (1 - gone)) << 24 | 0xFFF0CE), at.add(new V(0, 2.6 + .5 * out(q) + .3 * gone, 0)), .62, Quat.look(VfxMath.polar(-1, a, 0)));
                }
                if (flame == Flame.LIT && (age + i * 3) % 12 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SMALL_FLAME, V.UP, .02), at.add(new V(0, 2.3, 0)));
                if (age == (int) (i * 1.5) + 1) c.soundAt(Layer.BODY, at, "block.chain.place", .7f, .6f);
                if (flame == Flame.LIT && lit == 1) {
                    c.soundAt(Layer.IMPACT, at, "item.flintandsteel.use", .8f, .8f);
                    c.soundAt(Layer.IMPACT, at, "block.note_block.harp", 1, TUNE[hall.order[i]]);
                    c.soundAt(Layer.IMPACT, at, "block.amethyst_block.chime", .8f, TUNE[hall.order[i]]);
                    burst(c, Layer.IMPACT, ParticleKind.FLAME, at.add(new V(0, 1.8, 0)), 8, .08);
                }
                if (flame == Flame.EMBER && lit == 1) { c.soundAt(Layer.IMPACT, at, "block.candle.extinguish", .8f, .7f); c.point(Layer.IMPACT, Paint.moving(ParticleKind.SMOKE, V.UP, .06), at.add(new V(0, 2, 0))); }
            }
        }
    }
    /** The light goes out: a black tide runs to the walls, and something gold gets up out of the floor. */
    record Nightfall(double room) implements Effect {
        static final int TICKS = 56;
        @Override public int duration() { return TICKS; }
        @Override public double extent() { return 30; }
        @Override public void frame(int age, Canvas c) {
            double out = smooth(span(age, 8, 34)) * (room + 2), gone = 1 - smooth(span(age, 36, TICKS));
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                if (out > .3 && gone > .02) c.model(i, glow(.7 * gone, 0x05070C), VfxMath.polar(out / 2, a, .04 + i % 2 * .015), new V(Math.max(.4, out * .4), out, 1), flat(a));
                if (out > .3 && gone > .02) c.model(16 + i, INK, VfxMath.polar(out, a + .2, .35 * gone), new V(out * .36, .9 * gone * swell(span(age, 6, 40)) + .02, .3), Quat.axis(V.UP, a + .2));
            }
            if (age == 2) c.sound(Layer.IMPACT, "block.candle.extinguish", 1, .5f);
            if (age == 8) { c.sound(Layer.IMPACT, "block.beacon.deactivate", 1, .5f); c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1, .5f); }
            if (age == 28) c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1, .5f);
        }
    }
    /** The dark comes from the walls and closes over the hall. Only the lamps stay. */
    record Dark(int windup, double room) implements Effect {
        private static final int PARTS = 14;
        @Override public int duration() { return windup + 22; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            int t = age - windup;
            double near = span(age, 4, windup), deep = (room + 2) * (.18 * smooth(span(age, 0, 14)) + .82 * Math.pow(near, 1.7)), gone = smooth(span(t, 3, 22)), outer = room + 2, inner = Math.max(0, outer - deep);
            for (int i = 0; i < PARTS; i++) {
                double a = i * Math.PI * 2 / PARTS, wide = outer * .46 * (inner + outer) / (2 * outer) + .3, waver = jitter(5, i) * .5 * Math.sin(age * .2 + i);
                if (deep > .2 && gone < .98) c.model(i, glow(.78 * (1 - gone), 0x05070C), VfxMath.polar((inner + outer) / 2, a, .035 + i % 2 * .012), new V(wide, deep, 1), flat(a));
                double tall = (1.2 + 2.6 * near + waver) * (1 - gone);
                if (t < 3 && inner > 1) c.model(20 + i, Look.panel((int) (190 * Math.min(1, age / 10.0)) << 24 | 0x05070C), VfxMath.polar(inner + waver * .4, a + .1, tall / 2), new V(inner * .47, tall, 1), Quat.axis(V.UP, a + .1));
            }
            if (age % Math.max(6, 18 - age / 6) == 0 && t < 0) c.sound(Layer.BODY, "entity.warden.heartbeat", 1, .6f + .3f * (float) near);
            if (age == 2) c.sound(Layer.IMPACT, "ambient.cave", 1, .5f);
            if (t < 0 && age % 2 == 0) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.of(ParticleKind.SMOKE), VfxMath.polar(inner, noise(age, i) * 6.3, .4));
            if (t == 0) { c.sound(Layer.IMPACT, "entity.warden.sonic_boom", .6f, .5f); c.sound(Layer.IMPACT, "block.beacon.deactivate", 1, .5f); }
        }
    }

    // ---- the end

    /**
     * The last piece has broken. The sword slips out of his hand, he sinks down, the crown runs out and stands still. The
     * lights of the lamps come to him one after the other, each with its name, and he asks. The last light is the lamp of
     * his brother: it lands in his open hand. Then the armour is not needed any longer.
     */
    record Homecoming(V king, V way, double turn) implements Effect {
        static final int STILL = 44, ASKS = 48, TICKS = 100;
        @Override public int duration() { return TICKS; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        static V palm(int age) { return HANGING.at().lerp(OPEN.at(), smooth(span(age, 52, 64))); }
        @Override public void frame(int age, Canvas canvas) {
            Canvas c = canvas.child(0, king, way);
            var spine = STANDING.blend(BOWED, smooth(span(age, 2, 12))).blend(KNEELING, smooth(span(age, 12, 30))).blend(SUNKEN, smooth(span(age, 32, 46)));
            var lowered = GUARDED.blend(LOWERED, smooth(span(age, 2, 12)));
            var blade = lowered.blend(LYING, in(span(age, 12, 22)));
            double dissolve = span(age, 72, 95), raised = smooth(span(age, ASKS, ASKS + 10)), left = 1 - in(span(age, 88, 99));
            V right = lowered.at().lerp(new V(-.75, 1.05, .75), smooth(span(age, 14, 32)));
            body(c, new Puppet.Stance(spine, right, palm(age), 0, Math.sin(age * .09) * .03, dissolve),
                    new Looks(.2 + .8 * smooth(span(age, 6, 30)) - 1.15 * raised, 0, 1 - .75 * swell(span(age, 22, 50)), span(age, Lights.LAST, Lights.LAST + 2)));
            if (left > .05) blade(c, 30, blade, left);
            V middle = KingParts.crown(spine);
            for (int i = 0; i < PIECES; i++) {
                double spin = turn + 2.4 * out(span(age, 0, STILL)) + i * Math.PI * 2 / PIECES, down = smooth(span(age, 54 + i * .7, 66 + i * .7));
                V orbit = middle.add(VfxMath.polar(.92, spin, .05 * Math.sin(age * .1 + i) * (1 - span(age, 30, STILL)))), rest = VfxMath.polar(3, spin, .09);
                Quat standing = Quat.axis(V.UP, spin).mul(Quat.axis(X, -.16)), lying = Quat.axis(V.UP, spin + .5 * jitter(3, i)).mul(Quat.axis(X, Math.PI / 2));
                // A piece gets its gold back when a light comes home.
                piece(c, 36 + i, i, orbit.lerp(rest, down).add(new V(0, swell(down) * .4, 0)), standing.slerp(lying, down), left, age < Lights.arrives(i), false);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.amethyst_cluster.break", 1, .5f); c.sound(Layer.IMPACT, "block.beacon.deactivate", .7f, .5f); }
            if (age == 22) c.sound(Layer.IMPACT, "block.anvil.place", .5f, .6f);
            if (age == 30 || age == 46) { c.sound(Layer.IMPACT, "item.armor.equip_netherite", .7f, .5f); dust(c, new V(0, .1, 0), 8, .08); }
            if (age == 72) c.sound(Layer.IMPACT, "block.beacon.power_select", .5f, 1.4f);
            if (age > 70 && age < 98) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.END_ROD, V.UP, .05), VfxMath.polar(.8 * noise(age, i), age * 1.3 + i * 2, .2 + dissolve * 3));
        }
    }
    /** The thirteen lights of the end. */
    record Lights(V king, V way, List<V> lamps, List<String> names) implements Effect {
        static final int LAST = 66;
        private static final int TRAVEL = 20;
        @Override public int duration() { return Homecoming.TICKS; }
        @Override public double extent() { return 32; }
        static int arrives(int light) { return light == LAMPS - 1 ? LAST : 32 + light * 5 / 2; }
        @Override public void frame(int age, Canvas c) {
            var frame = VfxMath.Frame.facing(king, way, 0);
            for (int i = 0; i < LAMPS; i++) {
                int there = arrives(i);
                boolean last = i == LAMPS - 1;
                double q = smooth(span(age, there - TRAVEL, there)), rise = in(span(age, 78 + i * .5, Homecoming.TICKS)), small = 1 - span(age, 92, Homecoming.TICKS);
                V home = last ? Homecoming.palm(age).add(new V(0, .32, 0)) : VfxMath.polar(2, i * Math.PI * 2 / (LAMPS - 1) + age * .006, .75 + .12 * Math.sin(age * .1 + i));
                V goal = frame.point(home), from = lamps.get(i).add(new V(0, 1.75, 0)), at = VfxMath.bezier(from, from.add(new V(0, 1.8, 0)), goal.add(new V(0, 2.4, 0)), goal, q).add(new V(0, rise * 3.4, 0));
                c.model(i * 2, LAMP, at, (last ? .3 : .19) * (.7 + .3 * q) * small, Quat.axis(new V(.3, 1, .2), age * .05 + i));
                double shown = i < names.size() ? span(age, there, there + 8) * (1 - span(age, 84, 96)) : 0;
                if (shown > .03) c.model(i * 2 + 1, Look.glyph(called(names.get(i)), (int) (245 * shown) << 24 | 0xFFF0CE), at.add(new V(0, last ? .75 : .5, 0)), last ? .5 : .34, Quat.look(last ? way : goal.sub(king)));
                if (age == there) { c.soundAt(Layer.IMPACT, at, "block.note_block.harp", 1, TUNE[i]); c.soundAt(Layer.IMPACT, at, "block.amethyst_block.chime", .7f, TUNE[i]); }
                if (q > 0 && age % 3 == i % 3) c.point(Layer.BODY, Paint.of(ParticleKind.END_ROD), at);
            }
        }
        /** Only the name, without what is remembered of it. */
        private static String called(String line) { int end = line.indexOf('，'); return end < 0 ? line : line.substring(0, end); }
    }
}
