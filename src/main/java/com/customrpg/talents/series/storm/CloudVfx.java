package com.customrpg.talents.series.storm;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * A small thundercloud in a bad temper. It hurries after its enemy leaning forward, swells and growls before every
 * bolt, and is a little thinner after it. The combat clock moves the anchor, which is the middle of its flat bottom.
 */
final class CloudVfx extends TrackedEffect {
    /** Ticks between the first growl and the bolt. */
    static final int GROWL = 8;
    static final int MODELS = 18;
    private static final int LUMPS = 7, RAIN = 5, FLASH = 14, TAIL = 14;
    private static final Look DARK = Look.block("gray_wool"), MIDDLE = Look.block("light_gray_wool"), PALE = Look.block("white_wool"), DROP = Look.block("light_blue_stained_glass");
    /** Where the lumps sit and how large they are: x, y, z, size. */
    private static final double[][] BODY = {{.04, .6, -.1, .9}, {.74, .36, .04, .58}, {-.74, .4, 0, .66}, {.32, .36, -.42, .6}, {0, .43, .32, .7}, {.4, .98, -.12, .5}, {-.24, 1.02, -.08, .62}};
    private final Anchor watcher; private final int most;
    private Anchor struck; private Pole pole = Pole.PLUS, coming = Pole.PLUS;
    private int growl = -100, flash = -100, wanted, bolts;
    private boolean growls; private V last, lean = V.ZERO; private double full = 1;
    /** It scowls at the watcher. Most is how many bolts are in it. */
    CloudVfx(Anchor anchor, Anchor watcher, int life, int most) { super(anchor, life + TAIL, TAIL); this.watcher = watcher; this.most = most; }
    /** The slits glow in the sign of the bolt that is coming. */
    void growl(Pole pole) { growls = true; coming = pole; }
    /** The bolt leaves now. */
    void strike(Anchor target, Pole pole) { struck = target; this.pole = pole; wanted++; }
    /** Always parallel to the space its anchors live in, so their differences are places here. */
    @Override public V direction() { return V.FORWARD; }
    @Override protected void draw(int age, double closing, Canvas c) {
        if (growls) { growls = false; growl = age; c.sound(Layer.WARNING, "entity.lightning_bolt.thunder", .22f, 1.9f); c.sound(Layer.WARNING, "entity.polar_bear.warning", .35f, 1.5f); }
        if (wanted > bolts) { bolts = wanted; flash = age; growl = -100; }
        int g = age - growl, t = age - flash;
        V moved = last == null ? V.ZERO : anchor.at().sub(last);
        last = anchor.at();
        lean = lean.lerp(moved.scale(new V(1, 0, 1)), .25);
        full += (1 - .42 * bolts / most - full) * .2;
        boolean angry = g < GROWL + 4, lit = t < 4;
        double born = pop(span(age, 0, 10)), fade = 1 - in(closing);
        double puff = angry ? 1 + .2 * span(g, 0, GROWL) : t < 8 ? 1 - .16 * swell(t / 8.0) : 1 + .025 * Math.sin(age * .16);
        double size = born * fade * full * puff;
        if (size < .04) return;
        double shake = angry ? .05 : 0;
        V heart = new V(shake * jitter(age, 1), .05 * Math.sin(age * .1), shake * jitter(age, 2));
        // Hurrying it leans over, and the top trails behind.
        Quat tilt = lean.length() < .004 ? Quat.IDENTITY : Quat.axis(V.UP.cross(lean), Math.min(.4, lean.length() * 2.2));
        V to = watcher.at().sub(anchor.at());
        Quat face = Quat.axis(V.UP, Math.atan2(to.x(), to.z()));
        c.model(0, lit ? pole.bright : DARK, heart.add(new V(0, .1 * size, 0)), new V(1.72, .2, 1.12).mul(size), tilt.mul(face));
        for (int i = 0; i < LUMPS; i++) {
            double[] b = BODY[i];
            double grow = pop(span(age, i, 8 + i)), wobble = 1 + .05 * Math.sin(age * .13 + i * 1.9);
            V at = heart.add(tilt.rotate(face.rotate(new V(b[0], b[1], b[2]).mul(size)))).sub(lean.mul(b[1] * 1.5));
            // Tipped over, so the edges never line up and it reads as a heap and not as a stack of boxes.
            Look look = lit && i < 3 ? Volt.WHITE : angry && i < 5 ? DARK : i >= 5 ? PALE : MIDDLE;
            c.model(1 + i, look, at, b[3] * size * grow * wobble, tilt.mul(face).mul(Quat.axis(V.UP, .5 * jitter(i, 4))).mul(Quat.axis(V.FORWARD, .22 * jitter(i, 3))));
        }
        // Two slanted slits glow when it is about to strike, otherwise it only sulks.
        for (int side = -1; side <= 1; side += 2) {
            double open = angry ? .17 : .08;
            V at = heart.add(tilt.rotate(face.rotate(new V(side * .19, .5, .69).mul(size))));
            c.model(8 + (side + 1) / 2, t < 6 ? pole.bright : angry ? coming.bright : SOOT, at, new V(.34, open, .08).mul(size), tilt.mul(face).mul(Quat.axis(V.FORWARD, side * .42)));
        }
        rain(c, age, size, closing);
        if (t < FLASH && struck != null) bolt(c, t, struck.at().sub(anchor.at()));
        if (age == 0) { c.sound(Layer.WARNING, "entity.breeze.idle_air", .6f, .6f); burst(c, Layer.BODY, ParticleKind.WHITE_SMOKE, new V(0, .4, 0), 8, .06); }
        if (age % 26 == 10 && closing == 0) c.sound(Layer.DECORATION, "weather.rain", .12f, 1.6f);
        if (closing > 0 && closing <= 1.01 / TAIL) { burst(c, Layer.BODY, ParticleKind.CLOUD, new V(0, .4, 0), 10, .08); c.sound(Layer.BODY, "entity.breeze.idle_air", .5f, 1.4f); }
    }
    private static final Look SOOT = Look.block("black_concrete");
    /** Threads of water. Each falls, is gone at the ground, and begins again somewhere else under the cloud. */
    private void rain(Canvas c, int age, double size, double closing) {
        if (age < 10 || closing > 0) return;
        for (int i = 0; i < RAIN; i++) {
            int clock = age + i * 5, turn = clock / 12, step = clock % 12;
            if (step > 9) continue;
            double x = 1.2 * size * jitter(turn * 7L + i, 1) * .6, z = .9 * size * jitter(turn * 7L + i, 2) * .6, top = -.15 - step * .34;
            // A new thread takes another slot, or the client would pull the old one back up.
            V from = new V(x, top, z), end = new V(x, top - .6, z).sub(lean.mul(1.5));
            c.beam(12 + i * 2 + turn % 2, DROP, from, end, .05);
        }
        if (age % 3 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.SPLASH), new V(.5 * jitter(age, 5), -2.8, .4 * jitter(age, 6)));
    }
    private void bolt(Canvas c, int t, V to) {
        Volt.Beat beat = Volt.beat(t, FLASH);
        int own = 30 + beat.shape() * 20, steps = Math.clamp(Math.round(to.length() * 1.5), 3, 6);
        List<V> way = Volt.path(new V(.25 * jitter(c.seed(), bolts), 0, 0), to, steps, .8, 0, c.seed() + bolts * 31L + beat.shape());
        Volt.bolt(c, own, way, 1, .17, .15, pole, pole, beat, beat.gone() == 0, c.seed() + bolts);
        if (t < 6) { Volt.fork(c, own + 13, way, 1 + beat.shape(), 1.1, beat.hot() ? .16 : .09, pole.bright, c.seed() + bolts + beat.shape()); Volt.star(c, 75, to, .6, 5, t / 6.0, pole.bright, c.seed() + bolts); }
        if (t > 0) return;
        burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, to, 6, .4);
        c.soundAt(Layer.IMPACT, to, "entity.lightning_bolt.impact", .6f, 1.35f); c.sound(Layer.BODY, "entity.lightning_bolt.thunder", .25f, 1.7f);
    }
}
