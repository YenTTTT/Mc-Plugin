package com.customrpg.talents.series.storm;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** The skills in which magnets do the work, built of the two blocks of the stele: green copper and yellow tile. */
final class MagnetVfx {
    private MagnetVfx() {}

    /** A horseshoe magnet kicks forward, and a jagged wave rolls down the cone as if a needle were writing it. */
    static final class Gust implements Effect {
        static final int KICK = 4, ROLL = 10;
        private final Pole pole; private final double range, angle;
        Gust(Pole pole, double range, double angle) { this.pole = pole; this.range = range; this.angle = angle; }
        /** How far the front has come, as a share of the range. */
        static double front(int sinceKick) { return .15 + .85 * out(span(sinceKick, 0, ROLL)); }
        @Override public int duration() { return 26; }
        @Override public int modelBudget() { return 52; }
        @Override public void frame(int age, Canvas c) {
            int t = age - KICK;
            double size = 1.05 * pop(span(age, 0, 4)) * (1 - in(span(age, 15, 22)));
            double z = 1.7 - .5 * smooth(span(age, 0, KICK)) + .85 * out(span(t, 0, 3)) - .4 * smooth(span(t, 4, 12));
            horseshoe(c, 0, new V(age < KICK ? .04 * jitter(c.seed(), age) : 0, .78, z), Quat.axis(new V(1, 0, 0), -.25 * swell(span(t, 0, 8))), size, Pole.MINUS.metal, t >= 0 && t < 4 ? Volt.WHITE : pole.bright);
            // The front: white-hot in its sleeve while it runs, then a thread that breaks up.
            double out = range * front(t), jag = .42 * span(out, 0, 3.5);
            if (t >= 0) Volt.bow(c, 10, out, angle, 12, .95, jag, .17 * (1 - .6 * span(t, 6, 16)), t < 8 ? Volt.WHITE : pole.bright, 1.01 * span(t, 8, 18), c.seed());
            if (t >= 0 && t < 8) Volt.bow(c, 24, out, angle, 12, .95, jag, .16 + .5 * jag, pole.glow, 0, c.seed());
            // Two weaker echoes follow, one low and one high, and stop on the way.
            if (t >= 2) Volt.bow(c, 40, .74 * range * front(t - 2), angle * .8, 8, .35, .22, .1, t < 11 ? pole.bright : pole.dim, 1.01 * span(t, 9, 17), c.seed() + 5);
            if (t >= 4) Volt.bow(c, 50, .5 * range * front(t - 4), angle * .62, 6, 1.5, .2, .08, t < 12 ? pole.bright : pole.dim, 1.01 * span(t, 10, 18), c.seed() + 9);
            if (age == 0) c.sound(Layer.WARNING, "block.copper.place", .8f, .6f);
            if (t != 0) return;
            for (int i = 0; i < 18; i++) c.point(Layer.OUTLINE, Paint.moving(i % 3 == 0 ? ParticleKind.SMALL_GUST : i % 3 == 1 ? ParticleKind.ELECTRIC : ParticleKind.POOF, VfxMath.polar(1, Math.toRadians(angle) * (i / 17.0 - .5), .03), .55), new V(0, i % 3 == 2 ? .15 : .8, 2));
            c.sound(Layer.IMPACT, "entity.breeze.shoot", .7f, .7f); c.sound(Layer.IMPACT, "block.anvil.land", .25f, 1.7f); c.sound(Layer.BODY, "entity.lightning_bolt.impact", .3f, 1.1f);
        }
    }
    /** 9 slots. A horseshoe lying flat, open toward local +z of the rotation. */
    private static void horseshoe(Canvas c, int slot, V at, Quat turn, double size, Look body, Look tips) {
        if (size < .03) return;
        double r = .46 * size, w = .27 * size;
        V before = new V(r, 0, 0);
        for (int i = 1; i <= 5; i++) {
            double a = Math.PI * i / 5;
            V next = new V(Math.cos(a) * r, 0, -Math.sin(a) * r);
            part(c, slot + i - 1, body, at, turn, before, next, w);
            before = next;
        }
        for (int side = -1; side <= 1; side += 2) {
            int own = slot + (side < 0 ? 5 : 7);
            part(c, own, body, at, turn, new V(side * r, 0, 0), new V(side * r, 0, .5 * size), w);
            part(c, own + 1, tips, at, turn, new V(side * r, 0, .5 * size), new V(side * r, 0, .78 * size), w * 1.12);
        }
    }
    private static void part(Canvas c, int slot, Look look, V at, Quat turn, V from, V to, double width) {
        V a = at.add(turn.rotate(from)), b = at.add(turn.rotate(to)), along = b.sub(a);
        c.model(slot, look, a.lerp(b, .5), new V(width, width, along.length() + width * .35), Quat.look(along, turn.rotate(V.UP)));
    }

    /**
     * Two magnetic poles, and filings that lie along the lines between them: yellow near plus, cyan near minus. With every
     * beat a current jumps the gap and pushes each filing one place further; at the end the poles slam together.
     */
    static final class Field implements Effect {
        static final int RISE = 10, SLAM = 8, BEAT = 20;
        /** Lines from pole to pole, like meridians: how far each bulges, as a share of the radius, and how many filings lie on it. */
        private static final double[] BULGE = {-1, -.5, 0, .5, 1};
        private static final int[] COUNT = {6, 4, 4, 4, 6};
        private final double radius; private final int life;
        Field(double radius, int life) { this.radius = radius; this.life = life; }
        @Override public int duration() { return RISE + life + 20; }
        @Override public int modelBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            int t = age - RISE - life, beat = age < RISE ? 99 : (age - RISE) % BEAT;
            double apart = radius * (1 - in(span(t, -SLAM, 0)));
            poles(c, age, t, beat, apart);
            if (t < 0) filings(c, age, beat, apart);
            if (t < 0 && beat < 10) spark(c, beat, apart, c.seed() + age - beat);
            if (t >= 0) {
                Volt.scar(c, 50, V.ZERO, radius * .8, 6, .13, t, 20, Pole.PLUS, c.seed());
                Volt.star(c, 70, new V(0, 1.2, 0), 1.3, 6, t / 8.0, Pole.MINUS.bright, c.seed());
            }
            if (age == 0) { c.sound(Layer.WARNING, "block.copper.place", .9f, .5f); c.sound(Layer.WARNING, "block.beacon.activate", .4f, 1.5f); }
            if (t < 0 && beat == 0) { c.sound(Layer.BODY, "block.copper_bulb.turn_on", .6f, .6f); c.sound(Layer.BODY, "entity.lightning_bolt.impact", .25f, 1.8f); }
            if (t != 0) return;
            burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, new V(0, .8, 0), 30, .6); wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 18, .28);
            c.sound(Layer.IMPACT, "block.anvil.land", .6f, .7f); c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", .7f, .8f);
        }
        private void poles(Canvas c, int age, int t, int beat, double apart) {
            double up = pop(span(age, 0, RISE)), gone = in(span(t, 6, 20)), kick = beat < 6 ? .16 * (1 - beat / 6.0) : 0;
            for (int side = -1; side <= 1; side += 2) {
                Pole pole = side > 0 ? Pole.PLUS : Pole.MINUS;
                V at = new V(side * (apart + .42), -1 + 1.55 * up - 1.8 * gone, 0);
                Quat lean = t < 0 ? Quat.axis(V.FORWARD, side * (.1 + .04 * Math.sin(age * .7))) : Quat.IDENTITY;
                int own = side > 0 ? 0 : 4;
                c.model(own, pole.metal, at, new V(.72, 1.3, .72), lean);
                // Colours change on even ticks only: a part that changes on an odd one would slide a step behind the rest.
                c.model(own + 1, beat < 4 ? Volt.WHITE : pole.bright, at.add(lean.rotate(new V(0, .74 + kick, 0))), new V(.94, .2, .94), lean);
                Volt.plate(c, own + 2, at.add(new V(0, 1.42 + kick * 1.6, 0)), pole, .55 * up * (1 - gone), Quat.axis(V.UP, age * .06), pole.bright);
            }
        }
        /** The spark between the poles keeps the colours of its two ends. */
        private static void spark(Canvas c, int t, double apart, long seed) {
            Volt.Beat beat = Volt.beat(t, 10);
            List<V> gap = Volt.path(new V(apart, 1.1, 0), new V(-apart, 1.1, 0), 8, .65, .5, seed + beat.shape());
            Volt.bolt(c, 80 + beat.shape() * 18, gap, 1, .14, 0, Pole.PLUS, Pole.MINUS, beat, true, seed);
        }
        private void filings(Canvas c, int age, int beat, double apart) {
            int slot = 10, beats = Math.max(0, (age - RISE) / BEAT);
            for (int line = 0; line < BULGE.length; line++) for (int i = 0; i < COUNT[line]; i++, slot++) {
                int all = COUNT[line], place = (i + beats) % all;
                // The current needs six ticks from plus to minus. What it touches hops one place on; what has reached the end starts again.
                double wait = 6.0 * place / all, hop = beat > 20 ? 0 : span(beat, wait, wait + 3), s = (place + .5 + smooth(hop)) / all;
                if (s >= 1) { if (beat < 14) continue; s -= 1; }
                double a = Math.PI * s, wide = BULGE[line] * radius, lift = swell(hop);
                V at = new V(Math.cos(a) * apart, .07 + .5 * lift, Math.sin(a) * wide * (.35 + .65 * apart / radius)), along = new V(-Math.sin(a) * apart, 0, Math.cos(a) * wide).unit();
                // Freshly scattered they lie in any direction, then they snap into line.
                double born = pop(span(age, 1 + 6 * s, 6 + 6 * s)), stray = 1 - smooth(span(age, RISE - 3, RISE + 1));
                V way = along.lerp(scatter(c.seed(), slot).scale(new V(1, 0, 1)), stray * .9).add(new V(0, lift * .8, 0)).unit();
                Pole pole = s < .5 ? Pole.PLUS : Pole.MINUS;
                c.model(slot, age < RISE ? Volt.IRON : lift > .15 ? pole.bright : pole.calm, at, new V(.1, .1, .62 * born * (1 + .35 * lift)), Quat.look(way));
            }
        }
    }
}
