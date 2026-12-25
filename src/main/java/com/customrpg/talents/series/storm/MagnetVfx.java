package com.customrpg.talents.series.storm;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** The skill in which a magnet does the work, and how it takes back what it threw, built of the two blocks of the stele: green copper and yellow tile. */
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
            // Two weaker echoes follow, one low and one high, and stop on the way. The high one begins clear of the caster's eyes.
            if (t >= 2) Volt.bow(c, 40, .74 * range * front(t - 2), angle * .8, 8, .35, .22, .1, t < 11 ? pole.bright : pole.dim, 1.01 * span(t, 9, 17), c.seed() + 5);
            if (t >= 4) Volt.bow(c, 50, Math.max(2.2, .5 * range * front(t - 4)), angle * .62, 6, 1.5, .2, .08, t < 12 ? pole.bright : pole.dim, 1.01 * span(t, 10, 18), c.seed() + 9);
            if (age == 0) c.sound(Layer.WARNING, "block.copper.place", .8f, .6f);
            if (t != 0) return;
            for (int i = 0; i < 18; i++) c.point(Layer.OUTLINE, Paint.moving(i % 3 == 0 ? ParticleKind.SMALL_GUST : i % 3 == 1 ? ParticleKind.ELECTRIC : ParticleKind.POOF, VfxMath.polar(1, Math.toRadians(angle) * (i / 17.0 - .5), .03), .55), new V(0, i % 3 == 2 ? .15 : .8, 2));
            c.sound(Layer.IMPACT, "entity.breeze.shoot", .7f, .7f); c.sound(Layer.IMPACT, "block.anvil.land", .25f, 1.7f); c.sound(Layer.BODY, "entity.lightning_bolt.impact", .3f, 1.1f);
        }
    }
    /** The same magnet with its poles changed is jerked back, and the wave it sent out comes home. */
    static final class Pull implements Effect {
        static final int GRIP = 4, LIFE = 22, MODELS = 34;
        private final Pole pole; private final double far, angle;
        Pull(Pole pole, double far, double angle) { this.pole = pole; this.far = far; this.angle = angle * Math.min(1, 7 / far); }
        @Override public int duration() { return LIFE; }
        @Override public void frame(int age, Canvas c) {
            int t = age - GRIP;
            // It turns over like a coin, stretches out and pulls.
            double size = 1.05 * pop(span(age, 0, 3)) * (1 - in(span(age, 15, LIFE))), z = 1.55 + .75 * out(span(age, 0, GRIP)) - .95 * out(span(t, 0, 5));
            horseshoe(c, 0, new V(0, .74, z), Quat.axis(V.FORWARD, Math.PI * smooth(span(age, 0, GRIP))), size, pole.metal, t >= 0 && t < 4 ? Volt.WHITE : pole.bright);
            // Three claws of current close in from outside, each a little narrower.
            for (int i = 0; i < 3; i++) {
                int own = t - i * 3;
                if (own < 0 || own >= 11) continue;
                double r = 1.7 + (far - 1.7) * (1 - smooth(own / 11.0)) * (1 - .12 * i);
                Volt.bow(c, 10 + i * 9, r, angle * (.9 - .16 * i), 8, .45 + .45 * i, .3 * span(r, 1, 4), .15 - .03 * i, own < 2 ? Volt.WHITE : i % 2 == 0 ? pole.bright : pole.other().bright, .9 * span(own, 7, 11), c.seed() + i);
            }
            if (age == 0) c.sound(Layer.WARNING, "item.trident.return", .7f, .8f);
            if (t != 0) return;
            for (int i = 0; i < 12; i++) { V from = VfxMath.polar(far * .8, Math.toRadians(angle) * (i / 11.0 - .5), .6); c.point(Layer.OUTLINE, Paint.trail(pole == Pole.PLUS ? 0xFFE14A : 0x5FE7F0, new V(0, .7, 1.6).sub(from), 10), from); }
            c.sound(Layer.IMPACT, "entity.breeze.inhale", .8f, 1.3f); c.sound(Layer.IMPACT, "block.anvil.land", .25f, 1.3f); c.sound(Layer.BODY, "entity.lightning_bolt.impact", .3f, 1.5f);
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
}
