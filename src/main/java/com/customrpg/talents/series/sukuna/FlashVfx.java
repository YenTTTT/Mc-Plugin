package com.customrpg.talents.series.sukuna;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;
import static com.customrpg.talents.series.sukuna.SukunaVfx.*;

/** A blow on the beat: the sign that shows the moment, the light that breaks when it is met, and the thud when it is not. */
final class FlashVfx {
    private FlashVfx() {}
    /** The fourth beat is the moment. */
    static final int BEAT = 12, PACE = BEAT / 3;
    /** The client needs two ticks to move a part to where it was sent, so the picture is sent ahead by that. */
    private static final int AHEAD = 2;

    /** 2 slots. Lightning turned inside out: a black core in a red rim. */
    private static void bolt(Canvas c, int slot, V from, V to, V face, double width) {
        V way = to.sub(from);
        if (way.length() < .03 || width < .004) return;
        Quat turn = Quat.look(way, face);
        c.model(slot, SLIT, from.lerp(to, .5), new V(width, width * .8, way.length() * 1.04), turn);
        c.model(slot + 1, RED, from.lerp(to, .5), new V(width * 1.9, width * .4, way.length()), turn);
    }

    /** Sparks close in on a small diamond on the enemy. The anchor is at his chest and looks at the one who strikes; its value is the distance between them. */
    static final class Sign extends TrackedEffect {
        private static final int SPARKS = 5, KINKS = 3;
        private final double front;
        Sign(Anchor goal, double width, int ticks) { super(goal, ticks + 4, 3); front = width * .5 + .22; }
        @Override protected void draw(int age, double closing, Canvas c) {
            // As large on the screen from two blocks away as from four.
            double wide = Math.clamp(anchor.value * .4, .75, 1.6), left = 1 - in(closing), sent = age + AHEAD, near = span(sent, AHEAD, BEAT);
            double beat = sent >= BEAT ? 1 - span(sent, BEAT + 1, BEAT + 7) : .55 * (1 - sent % PACE / (double) PACE);
            double goal = wide * .17, rim = goal + (wide - goal) * (1 - near);
            for (int i = 0; i < 4; i++) {
                V a = spot(i * Math.PI / 2, goal * (1 + .5 * (sent >= BEAT ? beat : 0))), b = spot((i + 1) * Math.PI / 2, goal * (1 + .5 * (sent >= BEAT ? beat : 0)));
                c.beam(i, WHITE, a, b, wide * (.013 + .03 * beat) * left);
            }
            // From here on they belong to the blow, whichever it is.
            if (closing > 0) return;
            for (int i = 0; i < SPARKS; i++) {
                double a = (i + .5) * Math.PI * 2 / SPARKS + .5 * near, length = wide * (.5 - .22 * near);
                V before = spot(a, rim);
                // They crawl like something alive: every beat of the picture bends them another way.
                for (int k = 1; k <= KINKS; k++) {
                    double bend = k == KINKS ? 0 : wide * .1 * ((sent / 2 + k + i) % 2 == 0 ? 1 : -1) * (.6 + .6 * noise(c.seed(), i * 7 + k));
                    V next = spot(a, rim + length * k / KINKS).add(new V(Math.cos(a) * bend, -Math.sin(a) * bend, 0));
                    bolt(c, 4 + (i * KINKS + k - 1) * 2, before, next, V.FORWARD, wide * (.012 + .012 * k));
                    before = next;
                }
            }
            // The fist goes back at the right side of whoever strikes, and what gathers around it is black.
            V fist = new V(.5, -.05, anchor.value - .2 + .35 * smooth(near));
            for (int i = 0; i < 3; i++) {
                V out = VfxMath.polar(.12 + .16 * (1 - near), i * 2.1 + age * .9, 0), from = fist.add(new V(out.x(), out.z(), 0));
                bolt(c, 34 + i * 2, from, from.add(new V(-out.z(), out.x(), .5).mul(.9)), V.UP, .03 + .02 * near);
            }
            for (int i = 0; i < 3; i++) if (age == i * PACE) {
                c.sound(Layer.WARNING, "block.note_block.hat", 1f, (float) (.8 * Math.pow(1.26, i))); c.sound(Layer.WARNING, "entity.warden.heartbeat", 1f, .8f + .25f * i);
            }
            if (age == BEAT) c.sound(Layer.WARNING, "block.note_block.hat", 1f, 1.9f);
        }
        private V spot(double angle, double radius) { return new V(Math.sin(angle) * radius, Math.cos(angle) * radius, front); }
    }

    /** For three ticks the enemy stands in front of a black sheet with a red rim, and cracks run out of its frame. Then everything is gone except for a few splinters. */
    static final class Struck implements Effect {
        /** Ticks for which the picture stands still before he flies. */
        static final int LINGER = 3;
        private static final int CRACKS = 6, STEPS = 3;
        private final double width, height;
        /** It stands at the chest and looks away from the one who struck. */
        Struck(double width, double height) { this.width = width; this.height = height; }
        @Override public int duration() { return 16; }
        @Override public int modelBudget() { return 50; }
        @Override public void frame(int age, Canvas c) {
            double behind = width * .5 + .5, wide = width + 1.5, high = height + .7, shut = age < LINGER ? 1 : age == LINGER ? .12 : 0;
            if (shut > 0) {
                // It does not fade; it shuts like an eye.
                c.model(0, Look.panel(0xB0D01028), new V(0, 0, behind + .06), new V(wide * 1.12, high * 1.12 * shut + .02, 1), Quat.IDENTITY);
                c.model(1, Look.panel(0xF0080004), new V(0, 0, behind), new V(wide, high * shut, 1), Quat.IDENTITY);
            }
            for (int i = 0; i < CRACKS && age < 10; i++) {
                double a = (i + .35 * jitter(c.seed(), i)) * Math.PI * 2 / CRACKS, far = 1.3 + 1.2 * noise(c.seed(), i + 10), gone = in(span(age, 2, 8 + i % 3));
                if (gone >= 1) continue;
                V before = null;
                for (int k = 0; k <= STEPS; k++) {
                    double way = Math.max(gone, k / (double) STEPS), bend = a + .3 * (1 - gone) * jitter(c.seed(), i * 5 + k + 20) + (age < 4 ? .05 * jitter(c.seed(), i * 5 + k + age / 2 * 40) : 0);
                    V at = new V(Math.sin(bend) * (wide * .42 + far * way), Math.cos(bend) * (high * .42 + far * .7 * way), behind - .1 - .5 * way * noise(c.seed(), i + 50));
                    if (before != null) bolt(c, 2 + (i * STEPS + k - 1) * 2, before, at, V.FORWARD, .13 * (1 - .28 * k) * (1 - .7 * gone));
                    before = at;
                }
            }
            // Through him, the way he flies.
            for (int k = 0; k < 2 && age < 9; k++) {
                double gone = in(span(age, 1, 9)), s = k == 0 ? 1 : -1;
                V from = new V(s * .14, .1 * s, -.4 + 4.5 * gone), to = new V(s * .5, .35 * s, 4.4);
                bolt(c, 38 + k * 2, from, to, V.UP, .12 * (1 - .7 * gone));
            }
            for (int i = 0; i < 8 && age > 1; i++) {
                double t = age - 1, size = .13 * (1 - in(span(t, 3, 15)));
                V out = scatter(c.seed(), i + 70).add(new V(0, .5, .6));
                if (size > .01) c.model(42 + i, i % 3 == 0 ? RED : SLIT, out.mul(.35 + .17 * t).add(new V(0, -.012 * t * t, 0)), new V(size * .5, size * .5, size * 1.8), Quat.look(out).mul(Quat.axis(V.UP, t * .4)));
            }
            if (age == 0) {
                c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", 1f, .55f); c.sound(Layer.IMPACT, "item.mace.smash_ground", 1f, .8f); c.sound(Layer.BODY, "item.trident.hit", .9f, .6f);
            }
            if (age == 4) c.sound(Layer.BODY, "item.trident.return", .5f, .5f);
        }
    }

    /** Only a fist: the sparks fall down like broken pencils. */
    static final class Missed implements Effect {
        @Override public int duration() { return 13; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + .3, out = .22 + .35 * out(span(age, 0, 8)), size = 1 - in(span(age, 5, 13));
                V at = new V(Math.sin(a) * out, Math.cos(a) * out * .7 + .03 * age - .02 * age * age, -.4);
                if (size > .05) c.model(i, i % 2 == 0 ? SLIT : STEEL, at, new V(.035, .035, .24 * size), Quat.look(new V(Math.sin(a), Math.cos(a), .2)).mul(Quat.axis(LEFT, .3 * age)));
            }
            if (age == 0) {
                for (int i = 0; i < 4; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.POOF), new V(.2 * jitter(c.seed(), i), .2 * jitter(c.seed(), i + 4), -.4));
                c.sound(Layer.IMPACT, "entity.player.attack.strong", .8f, .7f); c.sound(Layer.BODY, "block.note_block.hat", .6f, .5f);
            }
        }
    }
}
