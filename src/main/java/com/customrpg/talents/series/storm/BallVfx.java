package com.customrpg.talents.series.storm;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Ball lightning: how it floats, and how it goes off when its owner arrives. */
final class BallVfx {
    private BallVfx() {}
    private static final int[] ODD = {1, 1, -1};

    /**
     * A white core in which three crooked hoops of current turn, and one plus and one minus that circle it.
     * With every stroke, which the anchor counts in its phase, the two change places.
     */
    static final class Plasma extends TrackedEffect {
        /** What it shows while it floats. */
        static final int MODELS = 23;
        private static final int SIDES = 6;
        private int seen, flash = -100;
        Plasma(Anchor anchor, int life) { super(anchor, life + 8, 8); }
        @Override public V direction() { return V.FORWARD; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; flash = age; }
            int t = age - flash;
            double size = pop(span(age, 0, 7)) * (1 - in(closing)), beat = t < 6 ? .35 * (1 - t / 6.0) : 0, bob = .06 * Math.sin(age * .17);
            if (size < .04) return;
            V heart = new V(0, bob, 0);
            c.model(0, Volt.WHITE, heart, (.36 + beat * .5) * size, Quat.axis(new V(1, 2, .5).unit(), age * .23));
            c.model(1, Volt.WHITE, heart, (.32 + beat * .4) * size, Quat.axis(new V(-1, .6, 1).unit(), age * -.19 + .8));
            // Hoops go out first. They hold their shape while they turn, and jump to another one every four ticks.
            int step = age / 4;
            if (closing == 0) for (int hoop = 0; hoop < 3; hoop++) {
                Quat turn = Quat.axis(V.UP, age * .11 * ODD[hoop] + hoop * 2.1).mul(Quat.axis(new V(1, 0, 0), .5 + hoop * .95));
                for (int i = 0; i < SIDES; i++) c.beam(2 + (step % 2 * 3 + hoop) * SIDES + i, t < 2 ? Volt.WHITE : hoop == 1 ? Pole.PLUS.bright : Pole.MINUS.bright,
                        corner(turn, hoop, i, step, size * (1 + beat), c.seed()).add(heart), corner(turn, hoop, (i + 1) % SIDES, step, size * (1 + beat), c.seed()).add(heart), .055 * size);
            }
            double round = age * .1 + seen * Math.PI - Math.PI * (1 - smooth(span(t, 0, 6))) * (seen > 0 ? 1 : 0);
            for (int side = 0; side < 2; side++) Volt.plate(c, 40 + side * 2, heart.add(VfxMath.polar(.95 * size, round + side * Math.PI, .1 * Math.sin(age * .13 + side))), side == 0 ? Pole.PLUS : Pole.MINUS, .3 * size, Quat.axis(V.UP, age * .05), (side == 0 ? Pole.PLUS : Pole.MINUS).bright);
            if (age % 4 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.ELECTRIC), heart.add(scatter(age, 1).mul(.6)));
            if (age == 0) { c.sound(Layer.WARNING, "block.beacon.activate", .5f, 1.8f); c.sound(Layer.BODY, "entity.breeze.charge", .6f, 1.3f); }
            if (age % 30 == 12 && closing == 0) c.sound(Layer.DECORATION, "block.beacon.ambient", .5f, 2f);
            if (closing > 0 && closing <= .125) c.sound(Layer.BODY, "block.copper_bulb.turn_off", .7f, .6f);
        }
        private static V corner(Quat turn, int hoop, int i, int step, double size, long seed) {
            return turn.rotate(VfxMath.polar(.52 * size * (.82 + .4 * noise(seed + step, hoop * 9 + i)), i * Math.PI * 2 / SIDES, .16 * size * jitter(seed + step, hoop * 9 + i + 30)));
        }
    }

    /** The owner arrives as a bolt out of the direction they came from, and the ball tears open around them, low, so it does not blind them. */
    static final class Burst implements Effect {
        private static final int ARMS = 7;
        private final double far, radius;
        /** Far is how long the way here was; it lies behind the effect. */
        Burst(double far, double radius) { this.far = far; this.radius = radius; }
        @Override public int duration() { return 24; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 62; }
        @Override public void frame(int t, Canvas c) {
            Volt.Beat beat = Volt.beat(t, 15);
            int own = beat.shape() * 50, steps = Math.clamp(Math.round(far * .7), 3, 8);
            if (far > 1.5 && t < 12) Volt.bolt(c, own, Volt.path(new V(0, .8, -far), new V(0, .8, -.9), steps, .6, 0, c.seed() + beat.shape()), 1, .2, 0, Pole.PLUS, Pole.MINUS, beat, false, c.seed());
            // Arms run out over the ground in turn plus and minus, three corners each, and end where the reach ends.
            if (t < 15) for (int i = 0; i < ARMS; i++) {
                double a = (i + .3 * jitter(c.seed(), i)) * Math.PI * 2 / ARMS;
                Pole pole = i % 2 == 0 ? Pole.PLUS : Pole.MINUS;
                List<V> way = Volt.path(VfxMath.polar(.6, a, .75), VfxMath.polar(radius, a, .12), 3, .7, 0, c.seed() + i * 17L + beat.shape());
                Volt.bolt(c, own + 10 + i * 3, way, 1, .24, .5, pole, pole, beat, false, c.seed() + i);
            }
            Volt.bow(c, 110, radius * out(span(t + 1, 0, 6)), 360, 14, .25, .28, .13 * (1 - span(t, 6, 14)), t < 3 ? Volt.WHITE : Pole.MINUS.bright, 1.01 * span(t, 7, 14), c.seed());
            // Shards of the shell.
            if (t < 16) debris(c, 130, t < 4 ? Volt.WHITE : Pole.PLUS.bright, 6, new V(0, .7, 0), .2, .34, t + 1, .2 * (1 - span(t, 6, 16)));
            Volt.scar(c, 140, V.ZERO, 1.3, 3, .12, t, 24, Pole.MINUS, c.seed());
            if (t > 0) return;
            burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, new V(0, .7, 0), 20, .6); wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 14, .22);
            c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", .9f, .9f); c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .7f, 1.1f); c.sound(Layer.BODY, "item.trident.riptide_1", .5f, 1.7f);
        }
    }
}
