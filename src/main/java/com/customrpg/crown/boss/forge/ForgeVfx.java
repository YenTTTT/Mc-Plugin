package com.customrpg.crown.boss.forge;

import com.customrpg.crown.boss.BossVfx;
import com.customrpg.crown.boss.Motion;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;
import java.util.function.LongSupplier;

import static com.customrpg.crown.boss.forge.ForgeParts.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Everything one sees and hears of the colossus. Local +z is where it looks. The real crucible hangs ten blocks over the middle of the room. */
final class ForgeVfx {
    private ForgeVfx() {}
    private static final double CRUCIBLE = 10;
    private static final Look EMBER = Look.block("orange_stained_glass"), PALE = Look.block("yellow_stained_glass"), CLOUD = Look.block("white_stained_glass");

    /** How the colossus feels. The fight sets the goals, the picture moves toward them. */
    static final class Kit {
        final Motion right, left;
        /** The heat it has, the heat it is going to have, and whether it is about to boil over. */
        double heat, warmth, white;
        /** Extra degrees it bends forward. */
        double bowed;
        boolean sagging, hasArm = true;
        final Deque<Print> prints = new ArrayDeque<>();
        private double pale, lean, sink, stride, step;
        Kit(Motion right, Motion left) { this.right = right; this.left = left; }
        Rig rig() { return new Rig(heat, pale, sink, lean, stride, step, right.pose(), left.pose(), hasArm, 1); }
        private void move(double far) {
            stride += far * Math.PI / 1.7;
            step += ((far > .015 ? Math.min(1.1, .45 + far * 4) : 0) - step) * .18;
            sink += ((sagging ? 1 : 0) - sink) * .16;
            lean += (4 + Math.min(16, far * 60) + bowed + (sagging ? 24 : 0) - lean) * .25;
            pale += (white - pale) * .07;
        }
    }
    static final class Colossus extends TrackedEffect {
        private final Kit kit;
        private V before;
        Colossus(Anchor anchor, Kit kit) { super(anchor, VfxRuntime.MAX_DURATION, 2); this.kit = kit; before = anchor.at(); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            V way = anchor.at().sub(before);
            before = anchor.at();
            kit.move(Math.min(1, Math.hypot(way.x(), way.z())));
            colossus(c, 0, new V(0, Math.sin(age * .07) * .03, 0), 1, kit.rig(), age);
            V high = new V(0, 3.4, 0);
            if (kit.heat > .5 && age % 4 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, V.UP, .05), high.add(new V(jitter(3, age) * 1.1, jitter(5, age), .5)));
            if (kit.heat < .5 && age % 3 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .08), high.add(new V(jitter(3, age), jitter(5, age) * 1.4, jitter(7, age) * .6)));
            if (kit.white > 0 && age % 2 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.LAVA), high.add(new V(jitter(3, age), .4, jitter(4, age))));
            if (age % 50 == 0) c.sound(Layer.DECORATION, "block.lava.ambient", .7f, .6f);
            if (age % 130 == 60) c.sound(Layer.DECORATION, "entity.happy_ghast.ambient", .5f, .5f);
        }
    }

    // ---- scenes

    /** A line of gold from above, a puddle, and out of the puddle two hands, a mace and everything else. */
    record Casting() implements Effect {
        @Override public int modelBudget() { return 64; }
        static final int STANDS = 54, TICKS = 74;
        @Override public int duration() { return TICKS; }
        @Override public void frame(int age, Canvas c) {
            pool(c, 48, 3.1 * out(span(age, 6, 34)) * (1 - in(span(age, STANDS, TICKS))), age);
            double tail = span(age, 36, 46), reach = span(age, 0, 6);
            if (tail < 1) stream(c, 52, new V(0, 0, 0), CRUCIBLE * (1 - tail), CRUCIBLE * (1 - reach), .8, age);
            if (age >= 18 && age < STANDS) {
                double up = smooth(span(age, 18, STANDS));
                colossus(c, 0, new V(jitter(3, age) * .04, -6.6 * (1 - up), 0), 1, new Rig(1, 1, .5 * (1 - up), 4, 0, 0, LIFTED, UP, true, span(age, 46, STANDS)), age);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.chain.break", 1, .5f); c.sound(Layer.IMPACT, "item.bucket.empty_lava", 1, .5f); }
            if (age == 6) c.sound(Layer.IMPACT, "block.lava.extinguish", .7f, .5f);
            if (age > 6 && age < 46 && age % 8 == 0) c.sound(Layer.BODY, "block.lava.pop", 1, .5f + age * .01f);
            if (age > 5 && age < STANDS && age % 2 == 0) sparks(c, VfxMath.polar(1.2, age, .2), 3, .16);
            if (age == 20) c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1, .5f);
            if (age == 38) c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1, .6f);
            if (age == STANDS) { sparks(c, new V(0, 2, 0), 30, .4); c.sound(Layer.IMPACT, "entity.iron_golem.death", 1, .5f); c.sound(Layer.IMPACT, "entity.ghast.hurt", .5f, .5f); }
            if (age == STANDS + 14) { c.sound(Layer.IMPACT, "entity.warden.step", 1, .5f); c.sound(Layer.IMPACT, "block.anvil.land", .6f, .5f); }
        }
    }
    /** 4 slots: molten gold on the floor. */
    private static void pool(Canvas c, int slot, double radius, int age) {
        if (radius < .1) return;
        plate(c, slot, RAW, new V(0, .03, 0), radius, .08, .2);
        c.model(slot + 3, GLOW, new V(0, .06, 0), new V(radius, .07, radius), Quat.axis(V.UP, age * .01));
    }
    /** 2 slots: molten gold in the air. */
    private static void stream(Canvas c, int slot, V foot, double top, double bottom, double wide, int age) {
        if (top - bottom < .1) return;
        column(c, slot, GOLD, foot.add(new V(0, bottom, 0)), V.UP, top - bottom, wide * (1 + .08 * Math.sin(age * .9)), age * .05);
        column(c, slot + 1, GLOW, foot.add(new V(0, bottom, 0)), V.UP, top - bottom, wide * .86, age * -.07 + .6);
    }
    /** The crucible has had enough as well. */
    record CrucibleCracks() implements Effect {
        static final int TICKS = 46;
        @Override public int duration() { return TICKS + 10; }
        @Override public void frame(int age, Canvas c) {
            double shut = span(age, TICKS - 4, TICKS + 10);
            for (int i = 0; i < 4; i++) {
                double begin = 10 + i * 6, fall = span(age, begin, begin + 7);
                if (fall > 0 && shut < 1) stream(c, i * 2, VfxMath.polar(i == 0 ? 0 : 2.4, i * 2.1, 0), CRUCIBLE * (1 - shut), CRUCIBLE * (1 - in(fall)), .34, age);
                if (age == begin + 7) { c.soundAt(Layer.IMPACT, VfxMath.polar(2.4, i * 2.1, 0), "block.lava.extinguish", .6f, .8f); sparks(c, VfxMath.polar(2.4, i * 2.1, .1), 8, .2); }
            }
            debris(c, 8, BRICK, 10, new V(0, CRUCIBLE, 0), .2, .05, age - 8, .4 * (1 - span(age, 22, 34)) + .01);
            if (age == 8) { c.sound(Layer.IMPACT, "block.netherite_block.break", 1, .5f); c.sound(Layer.IMPACT, "block.bell.resonate", .8f, .5f); }
        }
    }
    /** The mould was never made for something that moves. */
    record ArmOff() implements Effect {
        static final int LOOSE = 26, TICKS = 52;
        static final V REST = new V(3.2, 0, 1.6);
        private static final V SHOULDER = new V(1.5, 3.5, .2);
        @Override public int duration() { return TICKS; }
        @Override public void frame(int age, Canvas c) {
            if (age < LOOSE) {
                if (age % 6 == 2) { c.sound(Layer.BODY, "block.netherite_block.hit", 1, .5f + age * .01f); debris(c, 0, CRACKED, 3, SHOULDER, .1, .1, age % 6, .2); }
                return;
            }
            double q = span(age, LOOSE, LOOSE + 12), settle = span(age, LOOSE + 12, TICKS);
            V at = SHOULDER.lerp(REST, q).add(new V(0, swell(q) * 1.1 + swell(settle) * .25, 0));
            arm(c, 0, at.add(new V(0, (1 - q) * .4, 0)), settle * 5, 1);
            debris(c, 8, BRICK, 12, SHOULDER, .2, .32, age - LOOSE, .42 * (1 - span(age, LOOSE + 10, TICKS)) + .01);
            if (age == LOOSE) { sparks(c, SHOULDER, 26, .4); c.sound(Layer.IMPACT, "block.anvil.destroy", .9f, .5f); c.sound(Layer.IMPACT, "entity.iron_golem.damage", 1, .5f); c.sound(Layer.IMPACT, "entity.ghast.scream", .4f, .5f); }
            if (age == LOOSE + 12) { c.soundAt(Layer.IMPACT, REST, "block.netherite_block.fall", 1, .5f); sparks(c, REST, 12, .2); }
            if (age == LOOSE + 20) c.soundAt(Layer.IMPACT, REST, "entity.strider.step_lava", 1, .5f);
        }
    }
    /** It stops in the middle of a step. The black climbs up from its feet, and the faces go to sleep one after the other. */
    record Cooling(Rig last, boolean arm) implements Effect {
        @Override public int modelBudget() { return 64; }
        static final int TICKS = 100;
        @Override public int duration() { return TICKS; }
        @Override public void frame(int age, Canvas c) {
            double cold = span(age, 12, 52), settle = smooth(span(age, 0, 18)), stop = out(span(age, 0, 16)), down = in(span(age, 84, TICKS));
            Motion.Pose mace = last.mace().blend(IDLE, settle), hand = last.hand().blend(Motion.pose(new V(1.2, 2.9, 2), V.FORWARD, V.UP), settle);
            // One foot is already on its way to somebody.
            var rig = new Rig(1 - cold, 0, last.sink() * (1 - settle), 9 * settle + last.lean() * (1 - settle), .9 * stop, .95 * stop, mace, hand, arm, 1 - smooth(span(age, 56, 78)));
            colossus(c, 0, new V(jitter(3, age) * .03 * (1 - cold), -6.2 * down, 0), 1, rig, down > 0 ? 50 : age);
            debris(c, 48, CRUST, 9, new V(0, .4, 0), .16, .3, age - 84, .4 * (1 - span(age, 92, TICKS)) + .01);
            if (age > 12 && age < 56 && age % 2 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .1), new V(jitter(3, age), cold * 5, jitter(5, age) * .7));
            if (age == 2) { c.sound(Layer.IMPACT, "entity.iron_golem.damage", 1, .5f); c.sound(Layer.IMPACT, "entity.warden.step", 1, .5f); }
            if (age > 10 && age < 54 && age % 14 == 12) c.sound(Layer.IMPACT, "entity.generic.extinguish_fire", .7f, .5f);
            if (age == 24 || age == 42 || age == 62) c.sound(Layer.BODY, "entity.warden.heartbeat", 1 - age * .008f, .5f);
            if (age == 60 || age == 68 || age == 76) c.sound(Layer.BODY, "block.amethyst_block.resonate", .8f, 1 - (age - 60) * .02f);
            if (age == 84) { c.sound(Layer.IMPACT, "block.deepslate.break", .8f, .5f); c.sound(Layer.IMPACT, "block.gravel.fall", 1, .5f); }
        }
    }

    // ---- the troughs and the heat

    /** The anchor knows how full it is, and whether the colossus would come if somebody struck it. */
    static final class TroughView extends TrackedEffect {
        private double ready;
        TroughView(Anchor anchor) { super(anchor, VfxRuntime.MAX_DURATION, 2); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            ready += (anchor.phase - ready) * .15;
            trough(c, 0, anchor.value, ready, age);
            if (anchor.value < 1 && age % 4 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SPLASH), new V(jitter(2, age), .4 + anchor.value * .6, 0));
            if (anchor.value < 1 && age % 24 == 0) c.sound(Layer.DECORATION, "block.water.ambient", .4f, .8f + (float) anchor.value * .5f);
            if (ready > .5 && age % 12 == 0) c.point(Layer.OUTLINE, Paint.of(ParticleKind.WAX_ON), new V(jitter(2, age) * 1.3, 1.2, 0));
        }
    }
    /** Struck iron rings through the whole room. */
    record Clang() implements Effect {
        @Override public int duration() { return 18; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 2; i++) {
                double q = out(span(age, i * 5, i * 5 + 12)), thin = .12 * (1 - q);
                if (q > 0 && thin > .01) ring(c, i * 10, BossVfx.GOLD, new V(0, 1, 0), V.UP, 1.4 + q * 2.4, 10, thin, 0);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.bell.use", 1, .6f); c.sound(Layer.IMPACT, "block.anvil.place", .8f, 1.5f); for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.SPLASH), VfxMath.polar(.8, i, 1.1)); }
        }
    }
    /** The whole trough goes up as steam. */
    record Quench() implements Effect {
        @Override public int duration() { return 44; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 7; i++) {
                double t = span(age, i % 3 * 2, 26 + i * 2), size = (1.2 + noise(4, i)) * out(span(t, 0, .35)) * (1 - in(span(t, .45, 1)));
                if (size > .04) c.model(i, i % 2 == 0 ? CLOUD : Look.block("light_gray_stained_glass"), VfxMath.polar(.4 + 1.6 * t * noise(5, i), i * 2.4, .6 + t * (3 + 2.4 * noise(6, i))), size, Quat.axis(scatter(4, i), 1 + t));
            }
            debris(c, 10, WATER, 6, new V(0, 1, 0), .2, .5, age, .26 * (1 - span(age, 12, 26)) + .01);
            if (age < 14) steam(c, new V(0, .9, 0), 8, .4);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.generic.extinguish_fire", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.splash", 1, .6f); c.sound(Layer.IMPACT, "block.lava.extinguish", 1, .6f); }
            if (age == 10) c.sound(Layer.IMPACT, "entity.generic.extinguish_fire", .8f, .7f);
        }
    }
    /** Black runs up the gold, and what was hard a moment ago cracks. */
    record Hiss() implements Effect {
        @Override public int duration() { return 30; }
        @Override public void frame(int age, Canvas c) {
            double up = age * .28;
            for (int i = 0; i < 6 && age < 20; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.CLOUD, V.UP, .12), VfxMath.polar(1.1, i * 1.05 + age, Math.min(5, up)));
            debris(c, 0, CRUST, 9, new V(0, 3, .4), .14, .16, age - 8, .24 * (1 - span(age, 18, 30)) + .01);
            if (age == 8 || age == 14 || age == 22) c.sound(Layer.IMPACT, "block.deepslate.break", 1, .5f + age * .01f);
            if (age == 2) c.sound(Layer.IMPACT, "entity.iron_golem.hurt", 1, .5f);
        }
    }
    /** Where it stepped. The place is seen from the middle of the arena. */
    static final class Print {
        static final int GLOWS = 14;
        final V at, way;
        final long born;
        long until;
        Print(V at, V way, long born, long until) { this.at = at; this.way = way; this.born = born; this.until = until; }
    }
    static final class Footprints extends TrackedEffect {
        private final Deque<Print> prints;
        private final LongSupplier clock;
        private final Map<Print, Integer> shown = new LinkedHashMap<>();
        Footprints(Anchor anchor, Deque<Print> prints, LongSupplier clock) { super(anchor, VfxRuntime.MAX_DURATION, 2); this.prints = prints; this.clock = clock; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            long now = clock.getAsLong();
            shown.keySet().removeIf(print -> now > print.until + 10);
            for (Print print : prints) if (now <= print.until) shown.computeIfAbsent(print, next -> { int slot = 0; while (shown.containsValue(slot)) slot += 2; return slot; });
            shown.forEach((print, slot) -> {
                boolean cold = now >= print.until;
                double size = out(span(now, print.born, print.born + Print.GLOWS)) * (1 - in(span(now, print.until, print.until + 10)));
                if (size < .05 || slot > 14) return;
                Quat turn = Quat.look(print.way);
                c.model(slot, cold ? CRUST : MAGMA, print.at.add(new V(0, .02, 0)), new V(1.15 * size, .07, 1.6 * size), turn);
                c.model(slot + 1, cold ? CRUST : GLOW, print.at.add(new V(0, .03, 0)), new V(.6 * size, .08, size), turn.mul(Quat.axis(V.UP, .1)));
                if (!cold && (age + slot) % 8 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, V.UP, .04), print.at.add(new V(jitter(2, age) * .5, .1, jitter(3, age) * .5)));
            });
        }
    }

    // ---- what it does

    record Hammer(int strike, double radius, boolean heard) implements Effect {
        @Override public int duration() { return strike + 30; }
        @Override public void frame(int age, Canvas c) {
            if (age == 1) { c.sound(Layer.BODY, "entity.iron_golem.hurt", .9f, .5f); if (heard) c.sound(Layer.BODY, "entity.ghast.ambient", .5f, .5f); }
            if (age == strike - 9) c.sound(Layer.BODY, "item.mace.smash_air", 1, .5f);
            int t = age - strike;
            if (t < 0) return;
            double up = out(span(t, -1, 4)), gone = in(span(t, 16, 30));
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12 + jitter(7, i) * .16, size = (1.05 + .35 * noise(7, i)) * (1 - gone);
                if (size > .04) c.model(i, i % 3 == 0 ? CRACKED : PLATE, VfxMath.polar(radius * (i % 2 == 0 ? .88 : .52) * up, a, .12 - gone * .4), new V(size, .4 * size, size * .8), Quat.axis(V.UP, a).mul(Quat.axis(X, -.8 * up + jitter(3, i) * .15)));
            }
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + .4, glow = (1 - span(t, 8, 26)) * up;
                if (glow > .05) c.beam(12 + i, t < 12 ? GLOW : MAGMA, VfxMath.polar(.4, a, .06), VfxMath.polar(radius * .95 * up, a + jitter(5, i) * .3, .06), .2 * glow);
            }
            debris(c, 20, RAW, 9, new V(0, .3, 0), .2, .45, t, .26 * (1 - gone) + .01);
            if (t > 0) return;
            sparks(c, new V(0, .2, 0), 30, .42);
            wave(c, Layer.IMPACT, ParticleKind.LARGE_SMOKE, V.ZERO, 22, .4);
            c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, .5f);
            c.sound(Layer.IMPACT, "block.anvil.land", .9f, .5f);
            c.sound(Layer.IMPACT, "entity.generic.explode", .6f, .5f);
        }
    }
    record Sweep(Kit kit, int windup, double range, double degrees) implements Effect {
        @Override public int duration() { return windup + 14; }
        @Override public void frame(int age, Canvas c) {
            if (age == 2) c.sound(Layer.BODY, "block.netherite_block.step", 1, .5f);
            if (age == windup - 3) { c.sound(Layer.IMPACT, "item.mace.smash_air", 1, .5f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .4f); }
            double cut = out(span(age, windup - 3, windup + 3)), fade = 1 - span(age, windup + 4, windup + 14);
            if (cut <= 0 || fade <= 0) return;
            boolean hot = kit.heat > .6;
            double wide = degrees * cut, middle = Math.toRadians(-degrees / 2 + wide / 2);
            for (int i = 0; i < 3; i++)
                crescent(c, i * 10, hot ? i == 0 ? PALE : EMBER : CLOUD, new V(0, 1.8 - i * .4, 0), new V(0, 1, .05 * i), VfxMath.polar(1, middle - i * .1, 0), range * (.93 - i * .18), wide * (1 - i * .14), 10, (1.25 - i * .25) * fade);
            debris(c, 30, hot ? RAW : CRUST, 8, VfxMath.polar(range * .7, middle, .5), .18, .26, age - windup + 3, .24 * fade + .01);
            if (hot && age < windup + 4) for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.FLAME, V.UP, .1), VfxMath.polar(range * .86, Math.toRadians(-degrees / 2) + Math.toRadians(wide) * i / 9, .5));
        }
    }
    /** Drops of gold from a face that cannot hold them any longer. Goals are local. */
    record Tears(List<V> goals, int strike, double radius) implements Effect {
        private static final V EYES = new V(0, 4.7, .9);
        @Override public int modelBudget() { return 64; }
        @Override public int duration() { return strike + 22; }
        @Override public double extent() { return 30; }
        @Override public void frame(int age, Canvas c) {
            double fill = span(age, 0, strike), grow = out(span(age, 0, 6));
            for (int i = 0; i < goals.size() && i < 8; i++) {
                V goal = goals.get(i);
                int n = i * 8;
                if (age < strike) {
                    for (int j = 0; j < 5; j++) { double a = j * Math.PI * 2 / 5, b = a + Math.PI * 2 / 5; c.beam(n + j, EMBER, goal.add(VfxMath.polar(radius * grow, a, .08)), goal.add(VfxMath.polar(radius * grow, b, .08)), .13); }
                    sheet(c, n + 5, .3 + .3 * fill, FIRE, goal.add(new V(0, .05, 0)), i, radius * 1.5 * fill + .05, radius * 1.5 * fill + .05);
                    double q = span(age, strike - 20 + i % 3, strike);
                    if (q > 0) {
                        V at = VfxMath.bezier(EYES, EYES.add(new V(0, 4, 0)), goal.add(new V(0, 7, 0)), goal, q);
                        c.model(n + 6, RAW, at, new V(.55, .85, .55), Quat.axis(V.UP, age * .3));
                        c.model(n + 7, GLOW, at.add(new V(0, .5, 0)), new V(.3, .6, .3), Quat.axis(V.UP, age * .3));
                    }
                } else {
                    int t = age - strike;
                    double size = out(span(t, -1, 3)) * (1 - in(span(t, 8, 22)));
                    if (size > .04) plate(c, n, t < 10 ? RAW : MAGMA, goal.add(new V(0, .03, 0)), radius * size, .08, i);
                    for (int j = 0; j < 4 && t < 12; j++) { double a = j * 1.6 + i; c.model(n + 3 + j, GLOW, goal.add(VfxMath.polar(.3 + t * .13, a, .3 + t * .3 - t * t * .03)), .26 * (1 - t / 13.0), Quat.axis(X, t)); }
                    if (t == 0) { sparks(c, goal.add(new V(0, .2, 0)), 8, .26); c.soundAt(Layer.IMPACT, goal, "block.lava.extinguish", .6f, .9f); }
                }
            }
            if (age == 3) c.sound(Layer.BODY, "entity.happy_ghast.hurt", 1, .5f);
            if (age == strike - 18) c.sound(Layer.IMPACT, "entity.blaze.shoot", .8f, .5f);
            if (age == strike) c.sound(Layer.IMPACT, "entity.generic.explode", .5f, .8f);
        }
    }
    /** Around the middle of the arena. Plates rise out of the floor, then gold runs over everything else. Places are local. */
    record Pour(List<V> islands, int windup, double island, double radius) implements Effect {
        static final int STAYS = 46;
        private static final int BOARDS = 10;
        @Override public int modelBudget() { return 64; }
        /** How far from the middle the gold has come. */
        static double reach(double t, double radius) { return radius * Math.clamp((t + 1) / 10, 0, 1); }
        @Override public int duration() { return windup + STAYS + 14; }
        @Override public void frame(int age, Canvas c) {
            int t = age - windup;
            double dry = in(span(t, STAYS, STAYS + 14)), rise = out(span(age, 2, 14)) * (1 - span(t, STAYS + 4, STAYS + 14)), full = reach(t, radius);
            for (int i = 0; i < BOARDS; i++) {
                double a = i * Math.PI * 2 / BOARDS;
                if (t < 0) { double far = radius * out(span(age, 0, 12)); sheet(c, i, .07 + .16 * span(age, 0, windup) + (windup - age < 12 ? .06 * Math.sin(age) : 0), FIRE, VfxMath.polar(far / 2, a, .04 + i * .002), a, far * .64, far); }
                else if (dry < 1) c.model(i, (i + t / 12) % 2 == 0 ? RAW : GOLD, VfxMath.polar(full / 2, a, .03 + i * .004 - dry * .12), new V(full * .66, .12, full), Quat.axis(V.UP, a));
            }
            for (int i = 0; i < islands.size() && i < 4; i++) {
                V at = islands.get(i);
                int n = BOARDS + i * 9;
                if (rise < .05) continue;
                plate(c, n, BRICK, at.add(new V(0, .12 * rise - .02, 0)), island * .97, .22 * rise, i);
                for (int j = 0; j < 6; j++) {
                    double a = j * Math.PI / 3 + i, b = a + Math.PI / 3;
                    c.beam(n + 3 + j, GREEN, at.add(VfxMath.polar(island, a, .2 * rise)), at.add(VfxMath.polar(island, b, .2 * rise)), .14);
                }
            }
            // The crucible starts with a thread and ends with everything it has.
            double thread = span(age, windup * .4, windup * .4 + 8), end = span(t, STAYS - 14, STAYS);
            if (thread > 0 && end < 1) stream(c, 46, V.ZERO, CRUCIBLE * (1 - end), CRUCIBLE * (1 - in(thread)), t < -4 ? .3 : 1.3, age);
            if (t >= 8 && t < STAYS) for (int i = 0; i < 4; i++) {
                double open = envelope(t - 8, 8, STAYS - 8, 8);
                if (open > .1) lying(c, 48 + i * 3, VfxMath.polar(5 + i % 2 * 4, i * 1.57 + .5, .16), i * 1.57 + .5 + Math.sin(t * .05 + i) * .3, 1.5, open);
            }
            if (age == 3) { c.sound(Layer.IMPACT, "block.piston.extend", 1, .5f); c.sound(Layer.IMPACT, "block.bell.resonate", .7f, .6f); }
            if (age == (int) (windup * .4)) c.sound(Layer.IMPACT, "block.chain.break", 1, .5f);
            if (t < 0 && age % 12 == 0) c.sound(Layer.BODY, "block.lava.pop", 1, .5f);
            if (t == 0) { c.sound(Layer.IMPACT, "item.bucket.empty_lava", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .6f, .5f); sparks(c, new V(0, .4, 0), 30, .5); }
            if (t > 0 && t < STAYS && t % 9 == 0) c.sound(Layer.BODY, "entity.strider.step_lava", 1, .5f);
            if (t >= 0 && t < STAYS) for (int i = 0; i < 4; i++) c.point(Layer.BODY, i % 2 == 0 ? Paint.of(ParticleKind.LAVA) : Paint.moving(ParticleKind.FLAME, V.UP, .1), VfxMath.polar(full * Math.sqrt(noise(age, i)), noise(age, i + 9) * 6.3, .2));
            if (t == 16) c.sound(Layer.BODY, "entity.ghast.ambient", .6f, .5f);
        }
    }
    /** What is left of the gold, with a face in it. The splinters say: stand here. */
    static final class Spill extends TrackedEffect {
        private final double radius;
        private final int ticks;
        Spill(Anchor anchor, double radius, int ticks) { super(anchor, ticks + 10, 10); this.radius = radius; this.ticks = ticks; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = out(span(age, 0, 10)) * (1 - in(Math.clamp(closing, 0, 1))), late = span(age, ticks * .5, ticks);
            if (size < .05) return;
            plate(c, 0, age % 16 < 8 || late < .4 ? RAW : GOLD, new V(0, .04 + late * .08, 0), radius * size, .1 + late * .25, .3);
            lying(c, 3, new V(0, .14 + late * .3, 0), 0, radius * size * .95, .3 + .7 * Math.abs(Math.sin(age * .12)));
            if (closing > 0) return;
            BossVfx.beckon(c, 7, new V(0, .35 + late * .3, 0), radius * .8, 1, age);
            if (age % 25 == 0) c.sound(Layer.BODY, "entity.ghast.ambient", .5f, 1 + (float) late * .6f);
        }
    }
    /** Somebody stood on it until it was only gold. */
    record Kept() implements Effect {
        @Override public int duration() { return 18; }
        @Override public void frame(int age, Canvas c) {
            debris(c, 0, GOLD, 9, new V(0, .2, 0), .14, .26, age, .2 * (1 - span(age, 8, 18)) + .01);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.generic.extinguish_fire", .7f, .9f); c.sound(Layer.IMPACT, "block.amethyst_block.chime", 1, .7f); }
        }
    }
    record Weeper() implements Effect {
        @Override public int duration() { return 20; }
        @Override public void frame(int age, Canvas c) {
            double up = out(span(age, 0, 8)), gone = in(span(age, 8, 20));
            for (int i = 0; i < 5; i++) column(c, i, i % 2 == 0 ? RAW : GLOW, VfxMath.polar(.45, i * 1.26, 0), new V(0, 1, 0), 2.2 * up * (1 - gone) * (.7 + .3 * noise(3, i)), .4, i);
            if (age == 0) { sparks(c, new V(0, .5, 0), 14, .3); c.sound(Layer.IMPACT, "entity.ghast.scream", .5f, .8f); c.sound(Layer.IMPACT, "block.lava.pop", 1, .5f); }
        }
    }
    /** Around the middle of the arena: the whole floor glows, and only the wet stones do not. Places are local. */
    record Boil(List<V> wet, V body, int strike, double radius, double arena) implements Effect {
        private static final int BOARDS = 10;
        @Override public int modelBudget() { return 64; }
        @Override public int duration() { return strike + 26; }
        @Override public void frame(int age, Canvas c) {
            int t = age - strike;
            double fill = span(age, 0, strike), grow = out(span(age, 0, 10));
            for (int i = 0; i < BOARDS && t < 0; i++) {
                double a = i * Math.PI * 2 / BOARDS, far = arena * grow;
                sheet(c, i, .08 + .3 * in(fill) + .05 * Math.sin(age * (.3 + fill)), FIRE, VfxMath.polar(far / 2, a, .04 + i * .002), a, far * .64, far);
            }
            for (int i = 0; i < BOARDS && t >= 0 && t < 12; i++) {
                double a = i * Math.PI * 2 / BOARDS;
                sheet(c, i, .55 * (1 - t / 12.0), 0xFFD27A, VfxMath.polar(arena / 2, a, .04 + i * .002), a, arena * .64, arena);
            }
            for (int i = 0; i < wet.size(); i++) {
                double wide = radius * out(span(age, 4, 14)) * (1 - in(span(t, 10, 22)));
                if (wide < .1) continue;
                for (int j = 0; j < 8; j++) {
                    double a = j * Math.PI / 4, b = a + Math.PI / 4;
                    c.beam(12 + i * 9 + j, GREEN, wet.get(i).add(VfxMath.polar(wide, a, .12)), wet.get(i).add(VfxMath.polar(wide, b, .12)), .17);
                }
                sheet(c, 12 + i * 9 + 8, .4, SAFE, wet.get(i).add(new V(0, .08, 0)), i, wide * 1.42, wide * 1.42);
                if (age % 3 == i) c.point(Layer.BODY, Paint.moving(ParticleKind.CLOUD, V.UP, .06), wet.get(i).add(VfxMath.polar(wide * noise(age, i), age, .2)));
            }
            if (t >= 0) for (int i = 0; i < 16; i++) {
                // A wall of fire runs outward.
                double a = i * Math.PI / 8, far = 1 + (arena + 1) * out(span(t, 0, 14)), high = 2.6 * (1 - span(t, 6, 22)) * (.7 + .5 * noise(age, i));
                V at = body.add(VfxMath.polar(far, a, 0));
                if (high > .1 && Math.hypot(at.x(), at.z()) < arena + 1 && wet.stream().noneMatch(spot -> spot.sub(at).length() < radius + .5)) column(c, 40 + i, i % 2 == 0 ? GLOW : MAGMA, at, new V(Math.sin(a) * .3, 1, Math.cos(a) * .3), high, .8, age + i);
            }
            if (t < 0 && age % Math.max(4, 20 - age / 5) == 0) { c.sound(Layer.BODY, "entity.warden.heartbeat", 1, .6f + (float) fill * .9f); c.sound(Layer.BODY, "block.lava.pop", 1, .5f); }
            if (age == 4) c.sound(Layer.IMPACT, "block.beacon.activate", .9f, .5f);
            if (age == 8) for (V at : wet) c.soundAt(Layer.IMPACT, at, "entity.generic.extinguish_fire", .7f, 1);
            if (t == 0) { c.sound(Layer.IMPACT, "entity.generic.explode", 1, .5f); c.sound(Layer.IMPACT, "entity.blaze.shoot", 1, .5f); c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xFFE08A), body.add(new V(0, 3, 0))); sparks(c, body.add(new V(0, 2, 0)), 40, .7); }
        }
    }

    // ---- the arm

    static final class CrawlingArm extends TrackedEffect {
        private V before;
        private double crawl;
        CrawlingArm(Anchor anchor) { super(anchor, VfxRuntime.MAX_DURATION, 12); before = anchor.at(); }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V way = anchor.at().sub(before);
            before = anchor.at();
            crawl += Math.hypot(way.x(), way.z()) * 2.4;
            arm(c, 0, V.ZERO, crawl, 1 - in(Math.clamp(closing, 0, 1)));
            if (age % 5 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, V.UP, .04), new V(0, .6, 0));
            if (age % 16 == 0 && way.length() > .01) c.sound(Layer.BODY, "entity.strider.step_lava", .8f, .6f);
        }
    }
    record Grab(double radius) implements Effect {
        @Override public int duration() { return 22; }
        @Override public void frame(int age, Canvas c) {
            double up = out(span(age, -1, 4)), gone = in(span(age, 10, 22));
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4, size = .8 * (1 - gone);
                if (size > .04) c.model(i, i % 2 == 0 ? CRACKED : PLATE, VfxMath.polar(radius * .85 * up, a, .1), new V(size, .3 * size, size * .7), Quat.axis(V.UP, a).mul(Quat.axis(X, -.8 * up)));
            }
            if (age == 0) { sparks(c, new V(0, .2, 0), 14, .3); c.sound(Layer.IMPACT, "block.netherite_block.fall", 1, .5f); c.sound(Layer.IMPACT, "entity.iron_golem.attack", 1, .5f); }
        }
    }
}
