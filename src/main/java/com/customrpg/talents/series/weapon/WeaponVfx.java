package com.customrpg.talents.series.weapon;

import com.customrpg.talents.series.weapon.Arms.*;
import com.customrpg.talents.series.weapon.Arms.Pose;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;
import java.util.function.UnaryOperator;

import static com.customrpg.talents.series.weapon.Arms.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * What the weapons do to the air and the ground: pale ribbons where an edge has passed, hot splinters where it
 * bites, broken stone where it lands. The weapons themselves are drawn by the armoury.
 *
 * Models reach their place two ticks after they are sent. Contact poses therefore sit on even ages, and
 * everything that answers to the contact happens one tick later.
 */
final class WeaponVfx {
    private WeaponVfx() {}
    private static final int EDGE = 0xE9F2FF, GLOW = 0xFFC94D;
    private static final V LEFT = new V(1, 0, 0);
    private static final Look RUBBLE = Look.block("andesite"), CRACK = Look.block("black_concrete");
    private static final UnaryOperator<V> SAME = at -> at;

    // ---- a common language

    /** Steel turns to gold the longer the rhythm holds. */
    static int tint(double rhythm) {
        int rgb = 0; double t = Math.clamp(rhythm, 0, 1);
        for (int shift = 0; shift < 24; shift += 8) rgb |= (int) ((EDGE >> shift & 255) * (1 - t) + (GLOW >> shift & 255) * t) << shift;
        return rgb;
    }
    /** One slot per part. The air an edge has just cut: flat strips between two points of the weapon, narrower the older they are. */
    private static void ribbon(Canvas c, int slot, int parts, Motion motion, double t, double step, V inner, V outer, int rgb, double strength, UnaryOperator<V> here) {
        if (strength < .03) return;
        for (int i = 0; i < parts; i++) {
            double young = t - i * step, left = 1 - i / (double) parts;
            if (young <= 0) return;
            Pose a = motion.at(young), b = motion.at(Math.max(0, young - step));
            V from = inner.lerp(outer, (1 - left) * .75);
            V a0 = here.apply(a.point(from)), a1 = here.apply(a.point(outer)), b0 = here.apply(b.point(from)), b1 = here.apply(b.point(outer));
            V along = a0.add(a1).sub(b0).sub(b1).mul(.5), across = a1.sub(a0).add(b1).sub(b0).mul(.5);
            if (along.length() < .05 || across.length() < .02) continue;
            c.model(slot + i, Look.panel((int) (205 * strength * left) << 24 | rgb), a0.add(a1).add(b0).add(b1).mul(.25), new V(across.length(), along.length() * 1.16, 1), Quat.look(across.cross(along), along));
        }
    }
    /** 2 slots. Light running over a polished edge. */
    private static void glint(Canvas c, int slot, V at, double size, double t) {
        double s = size * swell(t / 7);
        if (t < 0 || s < .05) return;
        Look light = Look.panel(0xF0FFFFFF);
        c.model(slot, light, at, new V(.06 * s + .02, 1.9 * s, 1), Quat.axis(V.FORWARD, .35 + t * .05));
        c.model(slot + 1, light, at, new V(.06 * s + .02, 1.1 * s, 1), Quat.axis(V.FORWARD, .35 + Math.PI / 2 + t * .05));
    }
    /** Dust rolling away from a place where something heavy came down, with chips of stone in it. */
    private static void crash(Canvas c, V at, int dust, double speed) {
        wave(c, Layer.IMPACT, ParticleKind.POOF, at.add(new V(0, .12, 0)), dust, speed);
        burst(c, Layer.BODY, ParticleKind.CRIT, at.add(new V(0, .3, 0)), dust / 2, speed * 1.8);
        for (int i = 0; i < dust / 2; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "polished_andesite"), at.add(VfxMath.polar(.5 + noise(c.seed(), i) * .6, i * 2.4, .2)));
    }

    /** Where blades have just met bodies. The combat side adds them; the effect that owns the list shows them. */
    static final class Strikes {
        private static final int SHOWN = 4, RAYS = 4, LIFE = 7;
        /** Model slots the list needs. */
        static final int SLOTS = SHOWN * RAYS;
        private record Strike(V at, V way) {}
        private final List<Strike> all = new ArrayList<>(); private final List<Integer> born = new ArrayList<>(); private final boolean world;
        /** In a demonstration the places are local already. */
        Strikes(boolean world) { this.world = world; }
        void add(V at, V way) { all.add(new Strike(at, way.length() < 1e-6 ? V.UP : way.unit())); }
        private void draw(Canvas c, int slot, int age) {
            UnaryOperator<V> here = world ? c::local : SAME;
            while (born.size() < all.size()) born.add(age);
            for (int i = Math.max(0, all.size() - SHOWN); i < all.size(); i++) {
                int t = age - born.get(i);
                if (t >= LIFE) continue;
                V at = here.apply(all.get(i).at), way = here.apply(all.get(i).at.add(all.get(i).way)).sub(at);
                // A spray of hot splinters that goes on in the direction of the cut.
                double far = 1.5 * out((t + 1) / (double) LIFE), tail = .75 * (1 - t / (double) LIFE);
                for (int k = 0; k < RAYS; k++) {
                    V out = way.add(scatter(c.seed() + i * 31L, k).mul(.75)).unit();
                    c.beam(slot + i % SHOWN * RAYS + k, k % 2 == 0 ? GOLD : WHITE, at.add(out.mul(far)), at.add(out.mul(far + tail)), .07 * (1 - t / (double) LIFE) + .015);
                }
                if (t == 0) for (int k = 0; k < 7; k++) c.point(Layer.IMPACT, Paint.spark(way.add(scatter(c.seed() + i, k + 9).mul(.8))), at);
            }
        }
    }

    /** A straw figure that takes the blows in a demonstration. */
    static final class Dummy implements Effect {
        private static final Look STRAW = Look.block("hay_block[axis=y]");
        private final int ticks; private final int[] blows;
        Dummy(int ticks, int... blows) { this.ticks = ticks; this.blows = blows; }
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, Canvas c) {
            double lean = 0, size = pop(span(age, 0, 8)) * (1 - in(span(age, ticks - 7, ticks)));
            for (int blow : blows) {
                double t = age - blow;
                if (t < 0) continue;
                lean += .38 * Math.sin(1 + t * .8) * Math.exp(-t * .2);
                if (t == 0) for (int i = 0; i < 6; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "hay_block"), new V(.3 * jitter(c.seed() + blow, i), 1.2, 0));
            }
            if (size < .05) return;
            Quat turn = Quat.axis(LEFT, Math.clamp(lean, -.6, .6));
            c.model(0, HAFT, turn.rotate(new V(0, .5 * size, 0)), new V(.13, 1, .13).mul(size), turn);
            c.model(1, STRAW, turn.rotate(new V(0, 1.08 * size, 0)), new V(.5, .72, .34).mul(size), turn);
            c.model(2, WOOD, turn.rotate(new V(0, 1.26 * size, 0)), new V(1.2, .12, .12).mul(size), turn);
            c.model(3, STRAW, turn.rotate(new V(0, 1.65 * size, 0)), new V(.36, .36, .36).mul(size), turn);
        }
    }

    // ---- a weapon that jumps by itself

    static final class Chop extends Stage {
        private final Kind kind; private final Motion motion; private final V from, to; private final Strikes strikes; private final int tint;
        Chop(Anchor body, Kind kind, Motion motion, V from, V to, Strikes strikes, int tint) { super(body, HOP + 8); this.kind = kind; this.motion = motion; this.from = from; this.to = to; this.strikes = strikes; this.tint = tint; }
        @Override public void frame(int age, Canvas c) {
            UnaryOperator<V> here = at -> here(c, at);
            strikes.draw(c, 10, age);
            ribbon(c, 0, 8, motion, Math.min(age, HOP), .6, kind.heel(), kind.tip(), tint, 1 - span(age, CHOP + 1, HOP + 3), here);
            if (age == 0) { crash(c, here(c, from), 6, .06); c.soundAt(Layer.BODY, here(c, from), "item.trident.return", .5f, 1.5f); }
            if (age == 5) c.soundAt(Layer.BODY, here(c, to), "entity.player.attack.sweep", .5f, kind == Kind.AXE || kind == Kind.HAMMER ? .7f : 1.3f);
            if (age == CHOP + 1) c.soundAt(Layer.IMPACT, here(c, to), "item.trident.hit", .6f, 1.1f);
            if (age == HOP + 1) { crash(c, here(c, to), 8, .09); c.soundAt(Layer.BODY, here(c, to), "item.trident.hit_ground", .5f, 1.2f); }
        }
    }

    // ---- spear

    static final class Spear implements Effect {
        static final int DRAW = 4;
        private static final V HAND = new V(-.85, 1.42, -.2);
        private final Motion motion; private final int flight; private final V point; private final boolean stands; private final Strikes strikes; private final int tint;
        /** Point is where the tip ends, in the caster's frame. */
        Spear(Motion motion, int flight, V point, boolean stands, Strikes strikes, int tint) { this.motion = motion; this.flight = flight; this.point = point; this.stands = stands; this.strikes = strikes; this.tint = tint; }
        static int flight(double distance) { return Math.max(2, 2 * (int) Math.round(distance / 5.5)); }
        static Motion motion(V aim, Pose rest, int flight) {
            V pulled = HAND.sub(aim.mul(1.2)), knee = pulled.add(aim.mul(rest.at().sub(pulled).length() * .7));
            Quat level = along(aim);
            return t -> {
                if (t <= DRAW) return new Pose(HAND.lerp(pulled, out(t / DRAW)), level, .4 + .6 * pop(span(t, 0, 3)));
                double u = span(t, DRAW, DRAW + flight);
                if (u >= 1) return stand(Kind.SPEAR, rest, .2).at(t - DRAW - flight);
                return new Pose(pulled.lerp(knee, u).lerp(knee.lerp(rest.at(), u), u), level.slerp(rest.turn(), in(span(u, .45, 1))), 1);
            };
        }
        @Override public int duration() { return DRAW + flight + 14; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            strikes.draw(c, 20, age);
            if (age < 7) glint(c, 0, motion.at(age).point(new V(0, 1.9, 0)), .55, age);
            if (age == 0) c.sound(Layer.WARNING, "item.armor.equip_chain", .6f, 1.5f);
            if (age == DRAW) { c.sound(Layer.IMPACT, "item.trident.throw", .8f, 1.15f); c.sound(Layer.BODY, "item.spear.attack", .7f, .8f); }
            double t = age - DRAW;
            if (t < 0) return;
            // Torn air along the way: long splinters that run after the spear.
            V from = motion.at(DRAW).at(), to = motion.at(DRAW + flight).at(), way = to.sub(from);
            for (int i = 0; i < 10; i++) {
                double begin = .04 + .07 * i, passed = t - flight * begin;
                if (passed < 0) continue;
                double keep = 1 - in(span(passed, 1, 8)), long_ = .2 + .16 * noise(c.seed(), i);
                if (keep < .04) continue;
                V side = around(V.ZERO, way, .16 + .24 * noise(c.seed(), i + 20), i * 2.4);
                V end = from.lerp(to, begin + long_).add(side.mul(.5)), start = from.lerp(to, begin).add(side);
                c.beam(2 + i, i % 4 == 1 ? GOLD : WHITE, start.lerp(end, 1 - keep), end, .02 + .035 * keep);
            }
            if (t == flight + 1 && stands) {
                crash(c, point, 12, .12);
                c.soundAt(Layer.IMPACT, point, "item.trident.hit_ground", .9f, .9f);
            }
            if (t > flight && stands) debris(c, 12, RUBBLE, 5, point, .1, .3, t - flight - 1, .18 * (1 - span(t - flight, 7, 13)) + .01);
        }
    }

    // ---- axe

    static final class Cleave implements Effect {
        static final int RAISE = 5, FALL = 12;
        /** Where the edge bites, seen from the caster. */
        static final V BITE = new V(-.2, 0, 3.1);
        private static final V SHOULDER = new V(-.85, 0, .3);
        private static final double UP = Math.toRadians(-80), DOWN = Math.toRadians(104), SIZE = 1.35;
        private final Motion motion; private final V bite; private final List<V> crack; private final Strikes strikes; private final int tint;
        /** The crack starts at the bite and runs from point to point, one each tick. */
        Cleave(Motion motion, V bite, List<V> crack, Strikes strikes, int tint) { this.motion = motion; this.bite = bite; this.crack = List.copyOf(crack); this.strikes = strikes; this.tint = tint; }
        static V way(V bite) { return bite.sub(SHOULDER); }
        /** Over the shoulder, over the head and down. The hand is placed so that the edge meets the ground exactly at the bite. */
        static Motion motion(V bite, Pose rest) {
            V grip = new V(0, 1.25, 0), way = way(bite);
            Quat last = swing(way, DOWN);
            V hand = bite.sub(last.rotate(new V(1, 2.35, 0)).mul(SIZE));
            Pose struck = new Pose(hand.add(last.rotate(grip).mul(SIZE)), last, SIZE);
            return t -> {
                if (t >= FALL) return t < FALL + 3 ? struck : stand(Kind.AXE, rest, .1).from(struck, 7).at(t - FALL - 3);
                double a = t < RAISE ? Math.toRadians(-30) + (UP - Math.toRadians(-30)) * out(t / RAISE) : UP + (DOWN - UP) * Math.pow(span(t, RAISE, FALL), 1.7), size = SIZE * (.3 + .7 * pop(span(t, 0, 5)));
                Quat turn = swing(way, a);
                return new Pose(hand.add(turn.rotate(grip).mul(size)), turn, size);
            };
        }
        @Override public int duration() { return FALL + crack.size() + 24; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            strikes.draw(c, 44, age);
            if (age > RAISE) ribbon(c, 0, 8, motion, Math.min(age, FALL), .75, new V(.5, .4, 0), new V(1.05, 1.65, 0), tint, 1 - span(age, FALL + 1, FALL + 5), SAME);
            if (age == 0) c.sound(Layer.WARNING, "item.armor.equip_netherite", .7f, .6f);
            if (age == RAISE + 2) { c.sound(Layer.BODY, "entity.player.attack.sweep", .9f, .5f); c.sound(Layer.BODY, "item.trident.throw", .6f, .5f); }
            int t = age - FALL - 1;
            if (t < 0) return;
            double gone = in(span(age, duration() - 10, duration()));
            for (int i = 0; i < crack.size(); i++) {
                double open = out(span(t + 1, i, i + 3));
                if (open <= 0) break;
                V a = i == 0 ? bite : crack.get(i - 1), b = crack.get(i), run = b.sub(a), side = V.UP.cross(run).unit();
                double deep = 1 - i / (crack.size() + 3.0);
                c.beam(8 + i, CRACK, a.add(new V(0, .03, 0)), a.lerp(b, open).add(new V(0, .03, 0)), (.1 + .22 * deep) * (1 - gone) + .005);
                // The ground opens like a row of teeth.
                for (int s = -1; s <= 1; s += 2) {
                    double up = pop(span(t, i + (s + 1) * .5, i + 5)) * (1 - gone), tall = (.5 + .55 * noise(c.seed(), i * 2 + s)) * (.6 + .5 * deep) * up;
                    if (tall > .05) column(c, 16 + i * 2 + (s + 1) / 2, (i + s) % 3 == 0 ? PLATE : RUBBLE, b.add(side.mul(s * (.22 + .12 * deep))).add(new V(0, -.15, 0)), side.mul(s * .75).add(V.UP).add(run.unit().mul(.45)), tall, .38 * (.6 + .4 * deep), i + s);
                }
                if (t == i) {
                    c.soundAt(Layer.BODY, b, "block.deepslate.break", .8f, 1.1f - .06f * i);
                    for (int k = 0; k < 4; k++) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, V.UP.add(side.mul(k - 1.5)), .12), b);
                }
            }
            debris(c, 34, PLATE, 8, bite, .17, .42, t, .26 * (1 - span(t, 12, 20)) + .01);
            if (t == 0) {
                crash(c, bite, 22, .2);
                c.soundAt(Layer.IMPACT, bite, "item.mace.smash_ground", 1f, .7f); c.soundAt(Layer.IMPACT, bite, "block.anvil.land", .4f, .55f);
            }
        }
    }

    // ---- twin blades

    static final class Whirl extends Stage {
        static final double TURN = .42, GRIP = .85;
        static final int OPEN = 6;
        private final Anchor body; private final List<Motion> blades; private final int ticks; private final Strikes strikes; private final int tint;
        Whirl(Anchor stage, Anchor body, List<Motion> blades, int ticks, Strikes strikes, int tint) { super(stage, ticks + 6); this.body = body; this.blades = blades; this.ticks = ticks; this.strikes = strikes; this.tint = tint; }
        static Motion motion(Anchor body, double phase, double radius) {
            return t -> {
                double grow = pop(span(t, 0, OPEN)), a = phase + TURN * t;
                V out = VfxMath.polar(1, a, 0), axis = out.add(V.UP.mul(.17 * Math.sin(t * .23 + phase)));
                return new Pose(body.at().add(out.mul(GRIP * grow)).add(V.UP.mul(.98 + .1 * Math.sin(t * .31 + phase))), orient(axis, V.UP.mul(-1)), (radius - GRIP) / 1.95 * Math.max(.1, grow));
            };
        }
        @Override public void frame(int age, Canvas c) {
            UnaryOperator<V> here = at -> here(c, at);
            strikes.draw(c, 24, age);
            V middle = here(c, body.at());
            double closing = span(age, ticks, ticks + 6);
            for (int i = 0; i < blades.size(); i++) ribbon(c, i * 8, 7, blades.get(i), Math.min(age, ticks), .75, new V(.1, .5, 0), new V(.1, 1.9, 0), i == 0 ? tint : 0x5B6675, 1 - closing, here);
            if (age == 0) { c.sound(Layer.IMPACT, "item.armor.equip_diamond", .8f, .8f); c.sound(Layer.BODY, "item.trident.riptide_1", .35f, 1.5f); }
            if (age % 8 == 4 && age < ticks) c.sound(Layer.BODY, "entity.player.attack.sweep", .4f, 1.25f + .25f * (age / 8 % 2));
            if (age % 3 == 0 && age < ticks) c.point(Layer.DECORATION, Paint.moving(ParticleKind.POOF, VfxMath.polar(1, age, .1), .08), middle.add(VfxMath.polar(1.9, age * 1.3, .1)));
            if (age == ticks) c.sound(Layer.IMPACT, "item.trident.throw", .8f, 1.3f);
        }
    }
    /** Something came down and stands. */
    static final class Landing implements Effect {
        private final double size; private final Strikes strikes;
        Landing(double size, Strikes strikes) { this.size = size; this.strikes = strikes; }
        @Override public int duration() { return 14; }
        @Override public void frame(int age, Canvas c) {
            strikes.draw(c, 10, age);
            if (age == 0) {
                crash(c, V.ZERO, (int) (10 * size), .1 * size);
                c.sound(Layer.IMPACT, "item.trident.hit_ground", .8f, 1.05f);
            }
            debris(c, 0, RUBBLE, 5, V.ZERO, .1 * size, .3, age, .18 * size * (1 - span(age, 6, 13)) + .01);
        }
    }

    // ---- hammer

    static final class Smash implements Effect {
        static final int LEAP = 14;
        private static final V SHOULDER = new V(-.75, 1.75, .1);
        private static final double UP = Math.toRadians(-100), DOWN = Math.toRadians(106), SIZE = 1.3;
        private final Motion motion; private final V target; private final double radius; private final List<V> called; private final Strikes strikes; private final int tint;
        /** Called are the places of the weapons the blow wakes up. */
        Smash(Motion motion, V target, double radius, List<V> called, Strikes strikes, int tint) { this.motion = motion; this.target = target; this.radius = radius; this.called = called; this.strikes = strikes; this.tint = tint; }
        /** Where the caster is after a share of the jump, seen from the place they left. */
        static V leap(V to, double u) { return to.mul(u).add(V.UP.mul(Math.min(2.8, 1.2 + .14 * to.length()) * 4 * u * (1 - u))); }
        static Motion motion(V landing, V target, Pose rest) {
            V grip = new V(0, 1.15, 0), way = target.sub(landing);
            Quat last = swing(way, DOWN);
            V hand = target.sub(last.rotate(new V(.8, 2.3, 0)).mul(SIZE));
            Pose struck = new Pose(hand.add(last.rotate(grip).mul(SIZE)), last, SIZE);
            return t -> {
                if (t >= LEAP) return t < LEAP + 4 ? struck : stand(Kind.HAMMER, rest, .05).from(struck, 8).at(t - LEAP - 4);
                double a = t < 8 ? UP * out(t / 8) : UP + (DOWN - UP) * Math.pow(span(t, 8, LEAP), 1.4), size = SIZE * (.3 + .7 * pop(span(t, 0, 5)));
                Quat turn = swing(way, a);
                return new Pose(leap(landing, t / LEAP).add(SHOULDER).lerp(hand, in(span(t, 5, LEAP))).add(turn.rotate(grip).mul(size)), turn, size);
            };
        }
        @Override public int duration() { return LEAP + 34; }
        @Override public double extent() { return 26; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            strikes.draw(c, 30, age);
            V low = target.add(new V(0, .05, 0));
            if (age <= LEAP) {
                if (age > 7) ribbon(c, 0, 7, motion, age, .75, new V(.3, .75, 0), new V(.8, 1.6, 0), tint, 1, SAME);
                // The place where it will land.
                ring(c, 8, STEEL, low, V.UP, radius * (1.25 - .25 * out(span(age, 0, 6))), 14, .07 * out(span(age, 0, 4)) + .005, age * .03);
                if (age == 0) { c.sound(Layer.WARNING, "entity.breeze.jump", .8f, .8f); c.sound(Layer.WARNING, "item.armor.equip_netherite", .8f, .5f); }
                if (age == 8) c.sound(Layer.BODY, "item.mace.smash_air", .7f, .6f);
                return;
            }
            int t = age - LEAP - 1;
            double gone = in(span(t, 22, 33));
            if (t < 9) ring(c, 8, t < 3 ? WHITE : STEEL, low.add(new V(0, .1, 0)), V.UP, radius * (.35 + .85 * out(span(t, 0, 8))), 14, .24 * (1 - span(t, 1, 9)) + .01, t * .05);
            // The floor tilts up around the dent.
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4 + .25 * jitter(c.seed(), i), up = pop(span(t, 0, 6)) * (1 - gone);
                if (up > .03) column(c, 22 + i, i % 3 == 0 ? PLATE : RUBBLE, low.add(VfxMath.polar(radius * .46, a, -.25)), VfxMath.polar(.95, a, 1), (.75 + .5 * noise(c.seed(), i)) * up, .62, i);
            }
            // Cracks run to every weapon the blow wakes.
            for (int i = 0; i < Math.min(8, called.size()); i++) {
                double run = out(span(t + 1, 0, 5)), fade = 1 - span(t, 7, 15);
                if (fade > 0) c.beam(50 + i, GOLD, low.lerp(called.get(i), Math.max(0, run - .55)), low.lerp(called.get(i), run), .09 * fade + .005);
            }
            if (t == 0) {
                crash(c, low, 30, .3);
                c.soundAt(Layer.IMPACT, low, "item.mace.smash_ground_heavy", 1f, .75f); c.soundAt(Layer.IMPACT, low, "block.anvil.land", .6f, .5f); c.soundAt(Layer.BODY, low, "block.bell.use", .6f, .5f);
            }
        }
    }

    // ---- crossbows

    /** One bolt in the air or in the ground. */
    static final class Bolt {
        final Anchor path; boolean stuck; private final V from; private int ended = -1;
        Bolt(Anchor path) { this.path = path; from = path.at(); }
    }
    static final class Volley extends Stage {
        static final int FIRST = 8, GAP = 2, SHOTS = 9, THROW = FIRST + SHOTS * GAP + 6;
        private static final V[] PLACES = {new V(-1.1, 1.74, .1), new V(1.1, 1.74, .1), new V(0, 2.6, -.45)};
        private final Anchor sight; private final List<Motion> bows; private final List<Bolt> bolts; private final Strikes strikes;
        /** The sight follows the crosshair. The first crossbow belongs to the armoury, the others are drawn here. */
        Volley(Anchor stage, Anchor body, Anchor sight, List<Bolt> bolts, Strikes strikes) {
            super(stage, THROW + 30); this.sight = sight; this.bolts = bolts; this.strikes = strikes;
            bows = List.of(hover(body, sight, 0), hover(body, sight, 1), hover(body, sight, 2));
        }
        static V aim(Anchor sight) { return sight.direction() == null ? V.FORWARD : sight.direction(); }
        static V muzzle(Anchor body, Anchor sight, int bow) { return hover(body, sight, bow).at(FIRST).point(new V(0, 1, 0)); }
        static Motion hover(Anchor body, Anchor sight, int bow) {
            return t -> {
                V aim = aim(sight), flat = new V(aim.x(), 0, aim.z());
                Frame frame = Frame.facing(body.at(), flat.length() < .01 ? V.FORWARD : flat, 0);
                double open = pop(span(t, bow * 1.5, bow * 1.5 + 5)), shots = (t - FIRST) / GAP, kick = 0;
                if (shots >= bow && shots < SHOTS + 2) kick = Math.max(0, 1 - (shots - bow) % 3 * GAP / 4);
                V place = PLACES[bow].scale(new V(.3 + .7 * open, .6 + .4 * open, 1)).add(new V(0, .05 * Math.sin(t * .4 + bow * 2), 0));
                return new Pose(frame.point(place).sub(aim.mul(.28 * kick)), along(aim).mul(Quat.axis(V.UP, (1 - open) * (bow == 0 ? -1.6 : 1.6))).mul(Quat.axis(LEFT, .1 * kick)), .92 * Math.max(.05, open));
            };
        }
        @Override public void frame(int age, Canvas c) {
            UnaryOperator<V> here = at -> here(c, at);
            strikes.draw(c, 30, age);
            // At the end the other two fold into the one that is thrown.
            double fold = in(span(age, THROW - 6, THROW));
            if (fold < 1) for (int bow = 1; bow < 3; bow++) {
                Pose p = bows.get(bow).at(age).mix(bows.getFirst().at(age), fold);
                draw(c, (bow - 1) * 7, Kind.CROSSBOW.parts, new Pose(here(c, p.at()), p.turn(), p.size() * (1 - .5 * fold)), Detail.WHOLE);
            }
            for (int i = 0; i < bolts.size(); i++) {
                Bolt bolt = bolts.get(i);
                if (bolt.path.ended() && bolt.ended < 0) bolt.ended = age;
                int over = bolt.ended < 0 ? 0 : age - bolt.ended;
                if (over > 0 && (!bolt.stuck || over > 16)) continue;
                V tip = here(c, bolt.path.at()), way = bolt.path.direction().unit();
                double flown = Math.min(1.6, bolt.path.at().sub(bolt.from).length());
                c.beam(46 + i % 12, i % 3 == 2 ? GOLD : STEEL, tip.sub(way.mul(.8)), tip, .08);
                if (over == 0 && flown > .5) c.line(Layer.BODY, Paint.of(ParticleKind.CRIT), tip.sub(way.mul(flown)), tip.sub(way.mul(.8)), 2);
            }
            if (age % 2 == 0 && age < 6) c.sound(Layer.WARNING, "item.crossbow.loading_end", .6f, 1f + age * .1f);
            int shot = (age - FIRST) / GAP;
            if (age >= FIRST && (age - FIRST) % GAP == 0 && shot < SHOTS) c.sound(Layer.IMPACT, "item.crossbow.shoot", .5f, 1.15f + .12f * (shot % 3));
            if (age == THROW) c.sound(Layer.IMPACT, "item.trident.throw", .7f, .8f);
        }
    }

    // ---- shield

    /** The wall in front of the caster: one tower shield with two more plates folding out from behind it. */
    static final class Bulwark extends TrackedEffect {
        static final int DROP = 6;
        static final double SIZE = .7, AHEAD = 2.1;
        private final V place; private final List<V> kept; private int folded = -1;
        /** Ends with its signal. Kept are the feet of everybody behind it. */
        Bulwark(Anchor signal, V place, List<V> kept, int ticks) { super(signal, ticks + 8, 5); this.place = place; this.kept = List.copyOf(kept); }
        static Motion motion(Pose rest) {
            V arm = new V(1, 1.2, .5), top = rest.at().add(new V(.1, 1.5, -.2));
            Quat side = orient(V.UP, LEFT);
            return t -> {
                if (t >= DROP) return stand(Kind.SHIELD, rest, .09).at(t - DROP);
                double size = SIZE * (.25 + .75 * pop(span(t, 0, 4)));
                if (t < 4) return new Pose(arm.lerp(top, out(t / 4)), side.slerp(rest.turn(), smooth(t / 4)), size);
                return new Pose(top.lerp(rest.at(), in(span(t, 4, DROP))), rest.turn(), SIZE);
            };
        }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (age == 0) c.sound(Layer.WARNING, "item.armor.equip_iron", .8f, .6f);
            int t = age - DROP - 1;
            if (t < 0) return;
            double open = pop(span(t, 0, 6)) * (1 - closing);
            for (int s = -1; s <= 1; s += 2) if (open > .03) {
                int slot = s < 0 ? 0 : 3;
                Quat turn = Quat.axis(V.UP, s * (.35 + .25 * (1 - open)));
                V hinge = place.add(new V(s * .62, 0, -.06)), middle = hinge.add(turn.rotate(new V(s * .62 * open, .48, 0)));
                c.model(slot, PLATE, middle, new V(1.22 * open, 1.15, .1), turn);
                c.model(slot + 1, STEEL, middle.add(new V(0, .6, 0)), new V(1.26 * open, .1, .17), turn);
                c.model(slot + 2, GOLD, middle.add(turn.rotate(new V(0, .1, .07))), new V(.26 * open, .26, .08), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            }
            // Three small plates rise around everybody it covers.
            double up = span(t, 1, 12);
            if (up > 0 && up < 1) for (int i = 0; i < Math.min(5, kept.size()); i++) for (int k = 0; k < 3; k++) {
                double a = k * Math.PI * 2 / 3 + t * .16, size = swell(up);
                V out = VfxMath.polar(1, a, 0);
                c.model(6 + i * 6 + k * 2, STEEL, kept.get(i).add(out.mul(.85)).add(V.UP.mul(.35 + .85 * out(up))), new V(.42, .6, .05).mul(size), Quat.look(out));
                c.model(7 + i * 6 + k * 2, GOLD, kept.get(i).add(out.mul(.88)).add(V.UP.mul(.35 + .85 * out(up))), new V(.1, .42, .05).mul(size), Quat.look(out));
            }
            if (t == 0) {
                crash(c, place, 18, .16);
                c.soundAt(Layer.IMPACT, place, "block.anvil.land", .7f, .6f); c.soundAt(Layer.IMPACT, place, "item.shield.block", .9f, .6f);
            }
            if (t == 4) c.sound(Layer.BODY, "item.armor.equip_chain", .7f, .9f);
            if (t % 16 == 8 && closing == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.WAX_OFF), place.add(new V(.5 * jitter(c.seed(), t), .9, .2)));
        }
    }
    /** The kick: the shield ploughs through the ground and takes everything with it. */
    static final class Bash implements Effect {
        static final int TILT = 4;
        private final Motion motion; private final List<V> path; private final Strikes strikes; private final int tint;
        Bash(Motion motion, List<V> path, Strikes strikes, int tint) { this.motion = motion; this.path = List.copyOf(path); this.strikes = strikes; this.tint = tint; }
        /** The shield reaches point n of the path after TILT + n ticks. */
        static Motion motion(Pose from, List<V> path, Pose rest) {
            int end = TILT + path.size() - 1;
            return t -> {
                if (t >= end) return stand(Kind.SHIELD, rest, .16).at(t - end);
                double lean = t < TILT ? -.3 * swell(t / TILT * .5) : .34 * (1 - span(t, end - 2, end));
                double s = Math.max(0, t - TILT); int i = (int) s;
                V at = path.get(i).lerp(path.get(Math.min(path.size() - 1, i + 1)), s - i).add(V.UP.mul(.1 * Math.abs(Math.sin(t * 1.2))));
                Quat turn = orient(V.UP, V.FORWARD).mul(Quat.axis(LEFT, lean));
                Pose moving = new Pose(at.sub(turn.rotate(Kind.SHIELD.bite.mul(from.size()))), turn, from.size());
                return t < TILT ? from.mix(moving, t / TILT) : moving;
            };
        }
        @Override public int duration() { return TILT + path.size() + 14; }
        @Override public void frame(int age, Canvas c) {
            strikes.draw(c, 30, age);
            int end = TILT + path.size() - 1;
            if (age == 0) c.sound(Layer.WARNING, "item.armor.equip_netherite", .7f, .7f);
            if (age == TILT) {
                c.point(Layer.IMPACT, Paint.of(ParticleKind.GUST), path.getFirst().add(new V(0, .7, -.5)));
                c.sound(Layer.IMPACT, "entity.zombie.attack_iron_door", .8f, .7f); c.sound(Layer.IMPACT, "item.mace.smash_air", .7f, .9f);
            }
            if (age < TILT) return;
            Pose now = motion.at(age);
            double speed = 1 - span(age, end, end + 5);
            // Bow waves: the air folds away to both sides.
            if (speed > .05) for (int s = -1; s <= 1; s += 2) for (int k = 0; k < 2; k++) {
                V edge = now.at().add(new V(s * (.7 + .45 * k), .05 - .12 * k, .25 - .85 * k));
                c.model(k * 2 + (s + 1) / 2, Look.panel((int) (190 * speed * (1 - .4 * k)) << 24 | tint), edge, new V(1.15, .95 - .3 * k, 1), Quat.axis(V.UP, s * 1.05));
            }
            // Two furrows stay behind.
            double gone = in(span(age, duration() - 9, duration()));
            V far = path.get(Math.min(path.size() - 1, Math.max(0, age - TILT)));
            if (age > TILT && gone < 1) for (int s = -1; s <= 1; s += 2) c.beam(5 + (s + 1) / 2, CRACK, path.getFirst().add(new V(s * .45, .02, 0)), far.add(new V(s * .45, .02, 0)), .12 * (1 - gone) + .005);
            if (age <= end) {
                for (int k = 0; k < 4; k++) c.point(Layer.IMPACT, Paint.spark(new V((k - 1.5) * .9, .5, -.6)), far.add(new V((k - 1.5) * .35, .08, .1)));
                for (int s = -1; s <= 1; s += 2) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, new V(s, .4, -.2), .13), far.add(new V(s * .6, .1, 0)));
                if ((age - TILT) % 2 == 0) c.soundAt(Layer.BODY, far, "block.grindstone.use", .3f, 1.5f);
            }
            for (int i = 0; i < 8; i++) {
                // Chips thrown to the side as the shield goes by.
                int at = TILT + 1 + i * Math.max(1, path.size() / 8); double t = age - at;
                if (t < 0 || t > 12 || at - TILT >= path.size()) continue;
                double s = i % 2 == 0 ? 1 : -1;
                c.model(10 + i, i % 3 == 0 ? PLATE : RUBBLE, path.get(at - TILT).add(new V(s * (.5 + .12 * t), .1 + .26 * t - .027 * t * t, .06 * t)), .24 * (1 - span(t, 7, 12)) + .01, Quat.axis(scatter(c.seed(), i), t * .5));
            }
            if (age == end + 1) { crash(c, path.getLast(), 16, .17); c.soundAt(Layer.IMPACT, path.getLast(), "block.anvil.land", .7f, .7f); }
        }
    }

    // ---- the way home

    /** One weapon on its way back. The combat side moves the path and says how it ended. */
    static final class Flight {
        final int start; final V from; final Anchor path; boolean home, lost;
        private final List<V> wake = new ArrayList<>(); private int ended = -1;
        Flight(int start, V from) { this.start = start; this.from = from; path = new Anchor(from); }
    }
    static final class Return extends Stage {
        static final int RATTLE = 5, GAP = 2;
        private static final int MOST = 110, LAST = 12;
        private final Anchor body; private final List<Flight> flights; private final Strikes strikes; private final int tint;
        private int arrived, finished = -1;
        Return(Anchor stage, Anchor body, List<Flight> flights, Strikes strikes, int tint) { super(stage, MOST); this.body = body; this.flights = flights; this.strikes = strikes; this.tint = tint; }
        /** Where a weapon passes its owner: beside the shoulder, never through the face. */
        static V hand(Anchor body, int index) { return stance(body).point(new V(index % 2 == 0 ? 1.1 : -1.1, 1.2, -.3)); }
        @Override public boolean done(int age) { return super.done(age) || finished >= 0 && age - finished > LAST; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            strikes.draw(c, 0, age);
            V feet = here(c, body.at());
            if (age == 0) {
                wave(c, Layer.WARNING, ParticleKind.CRIT, feet.add(new V(0, .2, 0)), 16, .35);
                c.sound(Layer.WARNING, "item.trident.return", .9f, .7f); c.sound(Layer.WARNING, "block.chain.place", .8f, .6f);
            }
            boolean all = true;
            for (int i = 0; i < flights.size(); i++) {
                Flight f = flights.get(i);
                V foot = here(c, f.from);
                if (age < f.start) {
                    all = false;
                    if ((age + i) % 2 == 0) for (int k = 0; k < 3; k++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "polished_andesite"), foot.add(VfxMath.polar(.3, k * 2.1 + age, .1)));
                    continue;
                }
                if (age == f.start) { crash(c, foot, 10, .12); c.soundAt(Layer.BODY, foot, "item.spear.lunge_1", .6f, .9f + .08f * i); }
                if (f.ended < 0) {
                    f.wake.addFirst(f.path.at());
                    if (f.wake.size() > 8) f.wake.removeLast();
                    if (f.home || f.lost) {
                        f.ended = age;
                        if (f.home) {
                            // Every weapon that snaps into place sounds one step higher.
                            float step = (float) Math.pow(2, Math.min(12, arrived++ * 2) / 12.0);
                            c.sound(Layer.IMPACT, "item.armor.equip_iron", .8f, .8f * step); c.sound(Layer.IMPACT, "block.note_block.iron_xylophone", .5f, .8f * step);
                        }
                    } else all = false;
                }
                int late = f.ended < 0 ? 0 : age - f.ended;
                for (int k = 0; k < 3; k++) {
                    int a = k * 2 + late, b = a + 2;
                    if (b >= f.wake.size()) break;
                    c.beam(Strikes.SLOTS + i * 3 + k, k == 0 ? GOLD : WHITE, here(c, f.wake.get(a)), here(c, f.wake.get(b)), .13 * (1 - (a + 1) / 9.0));
                }
            }
            if (all && finished < 0) {
                finished = age;
                if (arrived > 0) { c.sound(Layer.IMPACT, "block.anvil.land", .45f, 1.1f); c.sound(Layer.IMPACT, "block.bell.use", .5f, 1.3f); }
            }
            if (finished < 0 || arrived == 0) return;
            int t = age - finished;
            // All home: a ring of steel breaks away from the wheel on the back.
            Frame stance = body == null ? null : stance(body);
            V back = here(c, stance.point(new V(0, 1.35, -.6))), axis = here(c, stance.point(new V(0, 1.35, .4))).sub(back);
            if (t < 10) ring(c, 40, t < 2 ? WHITE : STEEL, back, axis, .5 + 1.5 * out(span(t, 0, 9)), 14, .09 * (1 - span(t, 2, 10)) + .005, t * .08);
            if (t < 8) glint(c, 56, back.add(new V(0, 1.1, 0)), .9, t);
            if (t == 0) burst(c, Layer.IMPACT, ParticleKind.CRIT, back, 18, .3);
        }
    }

    // ---- guard

    /** A weapon steps between its owner and a blow, then answers it. */
    static final class Parry extends Stage {
        static final int MEET = 2, LUNGE = 6, HIT = 10;
        private final Motion motion; private final Kind kind; private final V meet; private final Strikes strikes; private final int tint;
        Parry(Anchor body, Kind kind, Motion motion, V meet, Strikes strikes, int tint) { super(body, HIT + 8); this.kind = kind; this.motion = motion; this.meet = meet; this.strikes = strikes; this.tint = tint; }
        /** Held crosswise at the meeting point, then thrust into the attacker. */
        static Motion motion(Pose from, V meet, V attacker, double size) {
            V way = attacker.sub(meet), side = V.UP.cross(way).unit();
            Pose held = new Pose(meet, orient(V.UP.add(side.mul(.8)), way), size), stab = new Pose(attacker.sub(way.unit().mul(.9 * size)), along(way), size);
            return t -> {
                if (t < MEET) return from.mix(held, out(t / MEET));
                if (t < LUNGE) return new Pose(held.at().sub(way.unit().mul(.12 * Math.sin(t * 2.6) + .2 * span(t, 4, LUNGE))), held.turn().slerp(along(way), smooth(span(t, 3, LUNGE))), size);
                if (t < HIT) return new Pose(held.at().lerp(stab.at(), in(span(t, LUNGE, HIT))), stab.turn(), size);
                return fade(stab).at(t - HIT);
            };
        }
        @Override public void frame(int age, Canvas c) {
            UnaryOperator<V> here = at -> here(c, at);
            strikes.draw(c, 10, age);
            V at = here(c, meet);
            if (age >= MEET) glint(c, 0, at, 1.1, age - MEET);
            if (age == MEET) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 14, .35);
                for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed(), i)), at);
                c.sound(Layer.IMPACT, "item.shield.block", .9f, 1.3f); c.sound(Layer.IMPACT, "block.anvil.land", .35f, 1.7f);
            }
            if (age > LUNGE) ribbon(c, 2, 5, motion, Math.min(age, HIT), .7, kind.heel().mul(-.6), kind.tip(), tint, 1 - span(age, HIT, HIT + 4), here);
            if (age == LUNGE) c.sound(Layer.BODY, "item.spear.attack", .6f, 1.3f);
        }
    }

    // ---- the rain

    /**
     * The sky opens like an armoury: rings of blades slide out, turn their points down and fall ring by ring.
     * The last one is a sword as tall as a house, and the blades that stuck in the ground are flung away by it.
     */
    static final class Rain implements Effect {
        static final int AIM = 20, DROP = 8, GIANT = 78, STRIKE = 94, SOW = STRIKE + 12;
        private static final int END = STRIKE + 64;
        private static final int[] COUNT = {12, 10, 8, 6}, WAVE = {34, 44, 54, 64};
        static final int WAVES = WAVE.length;
        private static final double[] REACH = {4.7, 3.6, 2.5, 1.35};
        private static final String[] METAL = {"iron_sword", "golden_sword", "diamond_sword", "netherite_sword"};
        private static final V SKY = new V(0, 10.5, 6), DOWN = SKY.mul(-1).unit();
        private final double radius;
        Rain(double radius) { this.radius = radius; }
        /** The age at which a wave is in the ground. */
        static int lands(int wave) { return WAVE[wave] + DROP; }
        @Override public int duration() { return END; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        private V spot(int wave, int i) {
            int n = COUNT[wave] * WAVES, k = i * WAVES + wave;
            return VfxMath.polar(radius * .96 * Math.sqrt((k + 1.5) / (n + 1)), k * 2.39996, 0);
        }
        @Override public void frame(int age, Canvas c) {
            int slot = 0;
            for (int w = 0; w < WAVES; w++) for (int i = 0; i < COUNT[w]; i++) blade(c, slot++, w, i, age);
            rack(c, age);
            V low = new V(0, .05, 0);
            if (age < STRIKE) {
                double grow = out(span(age, 0, 14));
                ring(c, 47, age % 10 < 5 || age < GIANT ? STEEL : GOLD, low, V.UP, radius * grow, 14, .09, age * .012);
                if (age % 3 == 0) circle(c, Layer.WARNING, Paint.dust(0xDDE6F2, 1.1f), low, V.UP, radius, 22, age * .03);
                // The shadow of the sword grows where it is going to stand.
                double dark = span(age, GIANT, STRIKE);
                if (dark > 0) {
                    int argb = (int) (40 + 150 * dark) << 24;
                    c.model(61, Look.sheet(argb), low.add(new V(0, .02, 0)), new V(1.1 + 1.4 * dark, 2.5 + 4.5 * dark, 1), flat(0));
                    c.model(62, Look.sheet(argb), low.add(new V(0, .03, 0)), new V(2.5 + 3 * dark, .7 + .3 * dark, 1), flat(0));
                }
            }
            if (age == 0) { c.sound(Layer.WARNING, "block.vault.open_shutter", 1f, .5f); c.sound(Layer.WARNING, "block.bell.resonate", .8f, .6f); }
            if (age < AIM && age % 4 == 2) c.sound(Layer.WARNING, "item.armor.equip_chain", .8f, .7f + .05f * age);
            if (age == AIM) { c.sound(Layer.WARNING, "item.crossbow.loading_end", 1f, .5f); c.sound(Layer.WARNING, "block.iron_door.close", .6f, .6f); }
            for (int w = 0; w < WAVES; w++) {
                if (age == WAVE[w]) c.sound(Layer.BODY, "item.trident.throw", .9f, .7f + .12f * w);
                if (age == lands(w) + 1) {
                    c.sound(Layer.IMPACT, "item.trident.hit_ground", 1f, .7f + .1f * w); c.sound(Layer.IMPACT, "block.anvil.land", .3f, 1.2f + .15f * w);
                    for (int i = 0; i < COUNT[w]; i++) { c.point(Layer.IMPACT, Paint.moving(ParticleKind.POOF, V.UP, .08), spot(w, i)); for (int k = 0; k < 3; k++) c.point(Layer.BODY, Paint.spark(V.UP.add(scatter(c.seed() + i, k).mul(.8))), spot(w, i).add(new V(0, .2, 0))); }
                }
            }
            giant(c, age, low);
        }
        /** Slots 36 to 46, until the great sword needs them: the wheel in the sky all blades hang from. It opens, turns, and snaps shut behind the last blade. */
        private void rack(Canvas c, int age) {
            double shut = in(span(age, GIANT - 9, GIANT)), open = pop(span(age, 0, 12)) * (1 - shut);
            if (age >= GIANT || open < .03) return;
            double turn = .018 * age + 2.2 * shut, rim = REACH[0] * open;
            V hub = SKY.sub(DOWN.mul(1.1));
            V[] post = new V[8];
            for (int i = 0; i < 8; i++) post[i] = around(hub, DOWN, rim, turn + i * Math.PI / 4);
            for (int i = 0; i < 8; i++) c.beam(36 + i, i % 2 == 0 ? PLATE : BLACK, post[i], post[i].lerp(post[(i + 1) % 8], 1.04), .34 * open + .02);
            for (int i = 0; i < 2; i++) c.beam(44 + i, STEEL, post[i * 2], post[i * 2 + 4], .2 * open + .02);
            c.model(46, GOLD, hub, new V(1, 1, .7).mul(open), Quat.look(DOWN).mul(Quat.axis(V.FORWARD, Math.PI / 4 - turn)));
            if (age == GIANT - 2) { c.sound(Layer.WARNING, "block.vault.close_shutter", 1f, .5f); burst(c, Layer.BODY, ParticleKind.CRIT, hub, 24, .4); }
        }
        private void blade(Canvas c, int slot, int w, int i, int age) {
            V spot = spot(w, i);
            double born = w * 3 + i * .7, size = 1.95 * pop(span(age, born, born + 6)), go = WAVE[w] + i * 2.0 / COUNT[w], a = i * Math.PI * 2 / COUNT[w] + (w % 2 == 0 ? 1 : -1) * (.5 + .018 * Math.min(age, WAVE[w]));
            if (size < .05 || age >= STRIKE + 18) return;
            V rack = around(SKY.sub(DOWN.mul(w * .5)), DOWN, REACH[w] * (.25 + .75 * out(span(age, born, born + 9))), a), out = rack.sub(SKY.sub(DOWN.mul(w * .5))).unit();
            V lean = DOWN.add(scatter(c.seed(), slot).mul(.22)).unit(), stuck = spot.sub(lean.mul(1.35 * .5 * 1.95 - .42));
            V at, point, face = out;
            double fall = span(age, go, go + DROP);
            if (fall <= 0) {
                // Points outward like the spokes of a wheel, then every blade nods down; just before it falls it draws back.
                double nod = smooth(span(age, AIM + w, AIM + w + 8));
                point = out.lerp(DOWN, nod).unit(); face = DOWN.lerp(out, nod);
                at = rack.add(point.mul(.6)).sub(DOWN.mul(.9 * swell(span(age, go - 5, go + 1) * .5)));
            } else if (age < STRIKE + 1) {
                at = rack.add(DOWN.mul(.6)).lerp(stuck, Math.pow(fall, 1.5)); point = DOWN.lerp(lean, fall).unit();
                if (fall >= 1) { double s = age - go - DROP; at = at.add(scatter(c.seed(), slot + 50).mul(.05 * Math.cos(s * 1.6) * Math.exp(-s * .3))); }
            } else {
                // The great sword lands: everything that stood there flies.
                double t = age - STRIKE; V away = spot.length() < .3 ? out : spot.unit();
                at = stuck.add(away.mul(.34 * t)).add(V.UP.mul((.5 + .2 * noise(c.seed(), slot)) * t - .035 * t * t));
                point = VfxMath.rotate(lean, V.UP.cross(away), t * (.45 + .2 * noise(c.seed(), slot + 9)));
                size *= 1 - in(span(t, 7, 18));
            }
            if (size > .05) tool(c, slot, METAL[w], at, point, face, size);
        }
        private void giant(Canvas c, int age, V low) {
            if (age < GIANT) return;
            double sink = in(span(age, END - 14, END)), size = pop(span(age, GIANT, GIANT + 7)), fall = span(age, GIANT + 6, STRIKE);
            V point = new V(.05, -1, -.07).unit();
            V tip = low.sub(new V(0, 1.5 + 9.5 * sink, 0)).add(point.mul(-13.5 * (1 - Math.pow(fall, 2.2))));
            Quat turn = orient(point, new V(0, 0, -1)).mul(Quat.axis(V.UP, 1.2 * (1 - out(span(age, GIANT, STRIKE - 2)))));
            draw(c, 36, GIANT_SWORD, new Pose(tip.sub(turn.rotate(new V(0, 8.2 * size, 0))), turn, size), Detail.WHOLE);
            if (age == GIANT) c.sound(Layer.WARNING, "block.trial_spawner.ominous_activate", .9f, .6f);
            if (age == GIANT + 6) c.sound(Layer.WARNING, "item.elytra.flying", .5f, 1.7f);
            int t = age - STRIKE - 1;
            if (t < 0) return;
            if (t == 0) {
                c.shake(12);
                crash(c, low, 40, .42); wave(c, Layer.IMPACT, ParticleKind.CLOUD, low.add(new V(0, .3, 0)), 24, .28);
                c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1f, .5f); c.sound(Layer.IMPACT, "block.anvil.land", 1f, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .7f, .6f); c.sound(Layer.BODY, "block.bell.use", .9f, .5f);
            }
            // The floor breaks into slabs that lean away from the blade.
            for (int i = 0; i < 9; i++) {
                double a = i * Math.PI * 2 / 9 + .2 * jitter(c.seed(), i), up = pop(span(t, 0, 7)) * (1 - sink);
                if (up > .03) column(c, 47 + i, i % 3 == 0 ? PLATE : RUBBLE, VfxMath.polar(1.5 + .35 * noise(c.seed(), i + 5), a, -.35), VfxMath.polar(.9, a, 1), (1.5 + .9 * noise(c.seed(), i)) * up, 1, i);
            }
            if (t < 8) glint(c, 56, low.add(new V(0, 6.5, -.5)), 2.6, t);
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + .4, run = out(span(t, 0, 7));
                if (t > 16) c.beam(i, CRACK, VfxMath.polar(1.7, a, .03), VfxMath.polar(radius * (.7 + .3 * noise(c.seed(), i)), a + .12 * jitter(c.seed(), i), .03), .2 * (1 - sink) + .005);
            }
        }
    }
}
