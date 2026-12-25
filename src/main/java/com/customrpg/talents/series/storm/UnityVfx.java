package com.customrpg.talents.series.storm;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Every charge on the field runs into one enemy. Then it is dark and quiet, and then there is one stroke. */
final class UnityVfx {
    private UnityVfx() {}
    /** Ticks from the cast to the stroke, and the quiet ones at the end of them. */
    static final int GATHER = 24, QUIET = 7;
    /** How high the thread before the stroke and the stroke itself begin. */
    static final double THREAD = 15, SKY = 21;
    /** Charge that leaves an enemy for the one that is meant. */
    record Runner(V from, Pole pole, int count) {
        int arrives(V to) { return 7 + (int) Math.round(8 * span(to.sub(from).length(), 3, 26)); }
    }

    /**
     * Currents race along the ground, climb the target as signs and melt into one white point over its head.
     * The anchor stands at the target's feet; its value is the target's height, its phase the ticks left until the stroke.
     */
    static final class Gathering implements Effect {
        private static final int RUNNERS = 8, STEPS = 14, SIGNS = 9, SIGN = RUNNERS * STEPS, CRAWL = SIGN + SIGNS * 2, POINT = CRAWL + 8, LEADER = POINT + 1;
        private record Token(Pole pole, int born) {}
        private final Anchor target; private final List<Runner> runners; private final List<Token> tokens = new ArrayList<>(); private final double high; private final boolean staged;
        /** Own is the sign and strength of what the target carried itself. */
        Gathering(Anchor target, Pole own, int count, List<Runner> runners, double high, boolean staged) {
            this.target = target; this.runners = List.copyOf(runners); this.high = Math.min(high, THREAD); this.staged = staged;
            for (int i = 0; i < count; i++) tokens.add(new Token(own, 0));
            for (Runner runner : runners) for (int i = 0; i < runner.count && tokens.size() < SIGNS; i++) tokens.add(new Token(runner.pole, runner.arrives(target.at()) + i));
        }
        @Override public int duration() { return 400; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 48; }
        @Override public boolean done(int age) { return target.ended(); }
        private V place(Canvas c, V at) { return staged ? at : c.local(at); }
        @Override public void frame(int age, Canvas c) {
            V feet = place(c, target.at());
            if (feet.length() > 30) return;
            for (int i = 0; i < runners.size(); i++) run(c, i, feet, age);
            climb(c, feet, age);
            quiet(c, feet, age);
            if (age == 0) { c.sound(Layer.WARNING, "block.beacon.deactivate", .8f, .6f); c.sound(Layer.WARNING, "entity.breeze.inhale", .8f, .5f); }
            if (age == 2 && !runners.isEmpty()) c.sound(Layer.BODY, "item.trident.return", .6f, .7f);
        }
        /** A piece of current whose corners lie still while it passes over them, like a spark on a fuse. */
        private void run(Canvas c, int i, V feet, int age) {
            Runner runner = runners.get(i);
            V from = place(c, runner.from);
            int arrives = runner.arrives(target.at());
            if (from.length() > 30 || age > arrives + 4) return;
            double head = in(span(age + 1, 0, arrives)) * .5 + .5 * span(age + 1, 0, arrives);
            if (age == arrives && i < 6) c.soundAt(Layer.BODY, feet, "block.copper_bulb.turn_on", .7f, Math.min(2, .7f + .2f * i));
            c.point(Layer.OUTLINE, Paint.of(ParticleKind.ELECTRIC), from.lerp(feet, head).add(new V(0, .15, 0)));
            if (i >= RUNNERS) return;
            int steps = Math.clamp(Math.round(feet.sub(from).length() * .7), 4, STEPS), show = Math.clamp(24 / Math.min(RUNNERS, runners.size()), 3, 5), first = (int) Math.ceil(head * steps) - 1;
            List<V> way = Volt.path(from, feet, steps, .95, 0, c.seed() + i * 53L);
            for (int k = Math.max(0, first - show + 1 + Math.max(0, age - arrives)); k <= first; k++) {
                V a = flat(from, feet, way.get(k), k / (double) steps), b = flat(from, feet, way.get(k + 1), (k + 1) / (double) steps);
                int behind = first - k;
                c.beam(i * STEPS + k, behind == 0 ? Volt.WHITE : behind < 3 ? runner.pole.bright : runner.pole.dim, a, b, (.13 + .04 * runner.count) * (1 - behind * .18));
            }
        }
        private static V flat(V from, V to, V corner, double way) { return new V(corner.x(), from.y() + (to.y() - from.y()) * way + .1, corner.z()); }
        /** Signs wind up round the body, closer and closer, until they are one. */
        private void climb(Canvas c, V feet, int age) {
            double tall = target.value, wide = .55 + tall * .2;
            Quat face = Quat.axis(V.UP, Math.atan2(-feet.x(), -feet.z()));
            for (int i = 0; i < tokens.size(); i++) {
                Token token = tokens.get(i);
                if (age < token.born || age >= GATHER - QUIET) continue;
                double up = smooth(span(age, token.born, GATHER - QUIET)), narrow = in(span(age, GATHER - QUIET - 7, GATHER - QUIET));
                V at = feet.add(VfxMath.polar(wide * (1 - narrow), i * Math.PI * 2 / tokens.size() + age * (.16 + .2 * narrow), .2 + (tall + .7) * up));
                Volt.sign(c, SIGN + i * 2, at, token.pole, .52 * pop(span(age, token.born - 1, token.born + 4)) * (1 - .6 * narrow), face, token.pole.bright);
            }
            int step = age / 2;
            if (age >= 4 && age < GATHER - QUIET) Volt.crawl(c, CRAWL + step % 2 * 4, feet, tall, .2 + tall * .16, .25, (step % 2 == 0 ? Pole.PLUS : Pole.MINUS).bright, c.seed() + step);
        }
        /** One white point over the head shrinks, and a hair of light finds the way up. */
        private void quiet(Canvas c, V feet, int age) {
            double near = span(age, GATHER - QUIET - 8, GATHER - QUIET), size = .5 * pop(near) * (1 - .7 * span(QUIET - target.phase, 0, QUIET));
            V point = feet.add(new V(0, target.value + .9, 0));
            if (size > .03) c.model(POINT, Volt.WHITE, point, size, Quat.axis(new V(1, 1, 0).unit(), age * .5));
            if (target.phase > QUIET || high < target.value + 2) return;
            List<V> way = Volt.path(point, feet.add(new V(0, high, 0)), 6, .35, 0, c.seed());
            int reach = (int) Math.ceil(6 * span(QUIET + 2 - target.phase, 0, QUIET));
            for (int i = 0; i < reach; i++) c.beam(LEADER + i, Volt.WHITE, way.get(i), way.get(i + 1), .035);
        }
    }

    /**
     * The stroke: a white core as thick as a body, and round it both signs at last in one rope. Force is 1 for a full
     * charge. Slots and models are shared with Scorch, which shows what it does to the ground.
     */
    static final class Stroke implements Effect {
        private static final int LIFE = 22;
        private final double high, force;
        Stroke(double high, double force) { this.high = Math.min(high, SKY); this.force = force; }
        @Override public int duration() { return LIFE; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 52; }
        @Override public void frame(int t, Canvas c) {
            Volt.Beat beat = Volt.beat(t, LIFE);
            int own = beat.shape() * 60, steps = Math.clamp(Math.round(high * .45), 3, 9);
            List<V> way = Volt.path(new V(2.2 * jitter(c.seed(), 1), high, 1.8 * jitter(c.seed(), 2)), new V(0, .02, 0), steps, beat.shape() == 0 ? .42 : .55, 0, c.seed() + 7L * beat.shape());
            Volt.bolt(c, own, way, 1, .95 * force, 0, Pole.PLUS, Pole.MINUS, t < 4 ? new Volt.Beat(0, true, t < 2 ? 1 : .55, 0) : beat, false, c.seed());
            // Two strands of the rope: always on opposite sides of the core, so they cross at every corner.
            double loose = (t < 2 ? .75 : t < 6 ? .95 : 1 + .8 * out(span(t, 6, LIFE))) * force, thick = (t < 2 ? .34 : t < 6 ? .24 : .2 * (1 - span(t, 6, LIFE))) * force;
            for (int side = 0; side < 2 && thick > .01; side++) for (int i = 0; i < steps; i++) {
                if (noise(c.seed() + side, i + 40) < beat.gone()) continue;
                Pole pole = side == 0 ? Pole.PLUS : Pole.MINUS;
                c.beam(own + 10 + side * 10 + i, beat.gone() > .5 ? pole.dim : pole.bright, wound(way, i, side, loose, steps), wound(way, i + 1, side, loose, steps), thick);
            }
            if (t < 6) for (int i = 0; i < 4; i++) Volt.fork(c, own + 32 + i * 3, way, 1 + i * (steps - 1) / 4, 5.2 - .5 * i, (t < 2 ? .8 : .42) * force, (i % 2 == 0 ? Pole.MINUS : Pole.PLUS).bright, c.seed() + beat.shape() * 5L + i);
            if (t == 12) c.sound(Layer.BODY, "entity.lightning_bolt.thunder", .5f, .5f);
            if (t > 0) return;
            c.shake(14);
            c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xFFFFFF), new V(0, 1.5, 0));
            c.sound(Layer.IMPACT, "entity.lightning_bolt.thunder", 1f, .8f); c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", 1f, .5f); c.sound(Layer.IMPACT, "item.trident.thunder", 1f, .6f);
        }
        private static V wound(List<V> way, int i, int side, double loose, int steps) {
            return way.get(i).add(VfxMath.polar(i == steps ? .1 : loose, i * 1.9 + side * Math.PI, i == steps ? .05 : 0));
        }
    }
    /** What is left where the stroke went in: glowing cracks of both colours that turn to soot, and drops of the ground itself. */
    static final class Scorch implements Effect {
        private static final int LIFE = 46;
        private final double force; private final boolean struck;
        Scorch(double force, boolean struck) { this.force = force; this.struck = struck; }
        @Override public int duration() { return LIFE; }
        @Override public int modelBudget() { return 36; }
        @Override public void frame(int t, Canvas c) {
            Volt.scar(c, 0, V.ZERO, 2.6 * force, 4, .24 * force, t, LIFE, Pole.PLUS, c.seed());
            Volt.scar(c, 12, new V(0, .01, 0), 2.1 * force, 3, .2 * force, t, LIFE, Pole.MINUS, c.seed() + 5);
            if (struck) Volt.star(c, 21, new V(0, 1.1, 0), 1.7 * force, 8, t / 9.0, Volt.WHITE, c.seed());
            if (t >= 1 && t < 24) debris(c, 29, t < 5 ? Volt.WHITE : t < 12 ? Pole.PLUS.bright : Volt.SOOT, 6, new V(0, .1, 0), .13, .62, t, .28 * force * (1 - in(span(t, 10, 24))));
            if (t >= 6 && t < 34 && t % 2 == 0) c.point(Layer.DECORATION, Paint.moving(ParticleKind.CLOUD, V.UP, .12), new V(.3 * jitter(t, 1), .2, .3 * jitter(t, 2)));
            if (t > 0) return;
            burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, new V(0, 1, 0), 26, .9);
            wave(c, Layer.BODY, ParticleKind.CLOUD, new V(0, .1, 0), 14, .16);
        }
    }
}
