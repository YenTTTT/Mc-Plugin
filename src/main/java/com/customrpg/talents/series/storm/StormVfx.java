package com.customrpg.talents.series.storm;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** The skills in which lightning itself does the work: a rod that calls it, a caster who becomes it, and the bolt from the sky. */
final class StormVfx {
    private StormVfx() {}

    /** A copper rod on a grounded plate. The anchor's value is how far it is loaded, its phase how often it has drawn lightning. */
    static final class Stake extends TrackedEffect {
        static final double TIP = 2.3;
        /** What a rod shows while it waits. */
        static final int MODELS = 14;
        private static final Look ROD = Look.block("waxed_oxidized_lightning_rod[facing=up,powered=false]"), HOT_ROD = Look.block("waxed_oxidized_lightning_rod[facing=up,powered=true]");
        private final Pole first; private final double radius, high;
        private final boolean grounds;
        /** Written by the combat clock: it is ready to take a blow, and it still holds the last one. */
        boolean waits, loaded;
        private int seen, flash = -100, full; private boolean strong;
        Stake(Anchor anchor, Pole first, double radius, double high, int life, boolean grounds) { super(anchor, life + 12, 12); this.grounds = grounds; this.first = first; this.radius = radius; this.high = high; }
        @Override public int modelBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; flash = age; strong = loaded; }
            Pole next = seen % 2 == 0 ? first : first.other(), drawn = next.other();
            int t = age - flash, lit = (int) (anchor.value * 3 + .01);
            double fall = 5 * (1 - in(span(age, 0, 4))), sink = 2.8 * in(closing), sway = age < 4 ? 0 : .2 * Math.exp((4 - age) * .22) * Math.sin((age - 4) * .9);
            Quat lean = Quat.axis(new V(.6, 0, 1), sway + (t < 8 ? .08 * Math.sin(t * 2) * (1 - t / 8.0) : 0));
            V foot = new V(0, fall - sink, 0);
            boolean hot = t < 4, full = lit == 3 && !hot;
            c.model(0, Volt.GREEN, foot.add(new V(0, .07, 0)), new V(.95, .14, .95), lean);
            c.model(1, Volt.GREEN, foot.add(new V(0, .14, 0)), new V(.7, .2, .7), lean.mul(Quat.axis(V.UP, Math.PI / 4)));
            c.model(2, hot ? Volt.WHITE : Volt.COPPER, foot.add(lean.rotate(new V(0, 1.05, 0))), new V(.15, 1.9, .15), lean);
            // Three insulators light up one after the other while it loads.
            for (int i = 0; i < 3; i++) {
                double wide = .66 - i * .1 + (i == lit - 1 && !hot ? .14 * Math.max(0, 1 - (anchor.value * 3 - lit) * 4) : 0) + (full ? .03 * Math.sin(age * .9 + i * 2) : 0);
                c.model(3 + i, hot ? Volt.WHITE : i < lit ? next.bright : Volt.DARK, foot.add(lean.rotate(new V(0, .6 + i * .42, 0))), new V(wide, .15, wide), lean.mul(Quat.axis(V.UP, i * .5)));
            }
            c.model(6, hot ? HOT_ROD : ROD, foot.add(lean.rotate(new V(0, 2.05, 0))), new V(1.35, 1.1, 1.35), lean);
            if (closing == 0 && t >= 4) Volt.plate(c, 7, new V(0, 2.98 + .05 * Math.sin(age * .1), 0), next, (loaded ? .8 : .5) * pop(span(Math.min(age - 4, t - 4), 0, 6)), Quat.axis(V.UP, age * .04), next.bright);
            // Ground wires mark how far it reaches.
            double run = out(span(age, 4, 14)) * (1 - closing);
            for (int i = 0; i < 5 && run > .05; i++) {
                double a = i * Math.PI * 2 / 5 + .3;
                V near = VfxMath.polar(.45, a, .04), far = VfxMath.polar(.45 + (radius - .45) * run, a, .04);
                c.beam(10 + i, t < 6 ? drawn.bright : Volt.GREEN, near, far, t < 6 ? .1 : .065);
            }
            if (grounds && closing == 0) grounding(c, age, next);
            if (t >= 0 && t < 14) {
                Volt.Beat beat = Volt.beat(t, 14);
                int own = 100 + beat.shape() * 30, steps = Math.clamp(Math.round(high * .7), 3, 7);
                List<V> way = Volt.path(new V(1.2 * jitter(c.seed(), seen), high, .9 * jitter(c.seed(), seen + 9)), new V(0, TIP, 0), steps, .75, 0, c.seed() + seen * 31L + beat.shape());
                Volt.bolt(c, own, way, 1, strong ? .34 : .22, .2, drawn, drawn, beat, beat.gone() == 0, c.seed() + seen);
                if (t < 8) Volt.fork(c, own + 20, way, 1 + beat.shape() * steps / 2, 1.9, beat.hot() ? .28 : .16, drawn.bright, c.seed() + beat.shape());
            } else if (full && age % 12 < 4) Volt.star(c, 60, new V(0, TIP, 0), .4, 4, age % 12 / 4.0, next.bright, c.seed() + age / 12);
            if (t == 0) { c.soundAt(Layer.IMPACT, new V(0, TIP, 0), "entity.lightning_bolt.impact", .55f, 1.05f); c.soundAt(Layer.BODY, new V(0, 1, 0), "block.copper_bulb.turn_on", .9f, .8f); burst(c, Layer.BODY, ParticleKind.ELECTRIC, new V(0, TIP, 0), 8, .35); }
            if (age == 0) c.sound(Layer.WARNING, "item.trident.throw", .5f, .7f);
            if (age == 4) { c.sound(Layer.IMPACT, "block.copper.place", 1f, .5f); c.sound(Layer.IMPACT, "item.trident.hit_ground", .7f, .7f); wave(c, Layer.BODY, ParticleKind.POOF, new V(0, .1, 0), 10, .1); }
            if (age % 40 == 30 && closing == 0) c.sound(Layer.DECORATION, "block.beacon.ambient", .35f, 1.8f);
        }
        /** The sign for earth, three bars on the ground, waits at its foot. A blow it has taken crawls round the pole until the next bolt. */
        private void grounding(Canvas c, int age, Pole next) {
            for (int i = 0; i < 3; i++) {
                double wide = (1.15 - .36 * i) * pop(span(age, 8 + i * 2, 14 + i * 2));
                if (wide > .03) c.model(90 + i, waits ? Volt.WHITE : Volt.DARK, new V(0, .07, -.95 - i * .3), new V(wide, .07, .13), Quat.IDENTITY);
            }
            full = loaded ? full + 1 : 0;
            if (loaded) Volt.crawl(c, 200 + age / 3 % 2 * 4, new V(0, .1, 0), 2.6, .42, .15, next.bright, c.seed() + age / 3);
            if (full == 1) c.sound(Layer.IMPACT, "block.copper_bulb.turn_on", .9f, .5f);
        }
    }

    /** The caster turns into one huge bolt lying along the way; it strikes twice, breaks up, and burns the ground where it ends. */
    static final class Dash implements Effect {
        /** How far the bolt swings to the side of its way. */
        static final double SWING = 1.1;
        private final double length; private final int ticks; private final Pole pole;
        Dash(double length, int ticks, Pole pole) { this.length = length; this.ticks = ticks; this.pole = pole; }
        @Override public int duration() { return ticks + 20; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 56; }
        @Override public void frame(int age, Canvas c) {
            int t = age - ticks, steps = Math.clamp(Math.round(length * .8), 3, 10);
            Volt.Beat beat = Volt.beat(Math.max(0, t), 15);
            List<V> way = way(c, steps, beat.shape());
            // Models can only move every second tick, so the bolt gains whole pieces instead of stretching one.
            double head = span(age + 1, 0, ticks);
            if (t < 15) Volt.bolt(c, beat.shape() * 30, way, head, .24, 0, pole, pole, beat, true, c.seed());
            if (t < 6) for (int i = 0; i < 3; i++) {
                int corner = 1 + i * (steps - 1) / 3;
                if (corner <= steps * head && corner < steps) Volt.fork(c, beat.shape() * 30 + 20 + i * 3, way, corner, 1.6, beat.hot() ? .24 : .14, pole.bright, c.seed() + i + beat.shape());
            }
            // Behind stays, for a moment, the outline of a body stretched upward.
            double gone = span(age, 0, 9);
            if (gone < 1) {
                double thin = 1 - .9 * out(gone), tall = 1 + .7 * out(gone);
                c.model(60, pole.glow, new V(0, .38 * tall, -.45), new V(.46 * thin, .74 * tall, .24 * thin), Quat.IDENTITY);
                c.model(61, pole.glow, new V(0, 1.1 * tall, -.45), new V(.62 * thin, .68 * tall, .3 * thin), Quat.IDENTITY);
                c.model(62, pole.bright, new V(0, .9 * tall, -.45), new V(.1 * thin, 1.7 * tall, .1 * thin), Quat.IDENTITY);
            }
            V end = new V(0, 0, length);
            if (t >= 0) {
                Volt.scar(c, 70, end, 1.7, 5, .13, t, 20, pole, c.seed());
                Volt.star(c, 90, end.add(new V(0, .6, 0)), .8, 6, t / 7.0, pole.bright, c.seed());
            }
            if (age == 0) { c.sound(Layer.IMPACT, "item.trident.riptide_1", .6f, 1.6f); c.sound(Layer.BODY, "entity.lightning_bolt.impact", .4f, 1.7f); burst(c, Layer.BODY, ParticleKind.ELECTRIC, new V(0, .9, -.4), 12, .4); }
            if (t == 0) { c.soundAt(Layer.IMPACT, end, "entity.lightning_bolt.impact", .35f, 1.2f); c.soundAt(Layer.BODY, end, "block.copper.step", 1f, .6f); wave(c, Layer.BODY, ParticleKind.POOF, end.add(new V(0, .1, 0)), 10, .12); }
        }
        private List<V> way(Canvas c, int steps, int shape) {
            List<V> raw = Volt.path(new V(0, .9, 0), new V(0, .9, length), steps, SWING * steps / length / 1.3, 0, c.seed() + shape);
            // Corners stay out of the ground and below the eyes of the one who runs along inside.
            return raw.stream().map(p -> new V(p.x(), Math.clamp(p.y(), .2, 1.45), p.z())).toList();
        }
    }

    /** The opposite sign opens above the target and feels its way down, something answers from below, and then the sky comes through. */
    static final class Thunderbolt implements Effect {
        static final int FALL = 13;
        private static final int LIFE = 20;
        private final Anchor anchor; private final Pole sky; private final double high;
        /** The anchor's value is how much charge the target carries: 0 to 3. */
        Thunderbolt(Anchor anchor, Pole sky, double high) { this.anchor = anchor; this.sky = sky; this.high = high; }
        @Override public int duration() { return FALL + 32; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public V offset() { return anchor.offset(); }
        @Override public void frame(int age, Canvas c) {
            V sign = new V(0, Math.min(4, high - .5), 0);
            if (age < FALL) wait(age, c, sign); else strike(age - FALL, c, sign);
        }
        private void wait(int age, Canvas c, V sign) {
            double near = age / (double) FALL;
            int step = age / 2;
            V at = sign.add(new V(.07 * near * jitter(c.seed(), age), .5 * (1 - out(near)), 0));
            Volt.sign(c, 0, at, sky, 1.45 * pop(span(age, 0, 6)), Quat.axis(V.FORWARD, .12 * Math.sin(age * .5) * (1 - near)), sky.bright);
            if (age >= 2) {
                // The thread takes the way of the first stroke.
                List<V> leader = Volt.path(at.sub(new V(0, .3, 0)), new V(0, 1.7, 0), 6, .7, 0, c.seed());
                double down = Math.ceil(6 * .9 * span(age, 0, FALL)) / 6;
                Volt.bolt(c, 2, leader, down, .11, .3, sky, sky, new Volt.Beat(0, step % 2 == 0, 1, 0), false, c.seed());
                V tip = leader.get((int) Math.round(down * 6));
                for (int i = 0; i < 3; i++) c.beam(16 + step % 2 * 3 + i, sky.bright, tip, tip.add(scatter(c.seed() + step, i).add(new V(0, -.7, 0)).unit().mul(.5)), .045);
            }
            if (age >= 6) Volt.bolt(c, 22 + step % 2 * 5, Volt.path(new V(0, 1.4, 0), new V(.35 * jitter(c.seed(), step), 1.7 + 1.3 * span(age, 5, FALL), .2 * jitter(c.seed(), step + 9)), 4, .8, 0, c.seed() + step), 1, .09, .5, sky.other(), sky.other(), new Volt.Beat(0, false, 1, 0), false, step);
            // The ground under it closes in by jerks.
            double r = 2.2 - 1.2 * out(step * 2 / (double) FALL);
            for (int i = 0; i < 6; i++) { double a = i * Math.PI / 3 + step * .22; c.beam(34 + i, sky.other().bright, VfxMath.polar(r, a - .24, .06), VfxMath.polar(r, a + .24, .06), .11); }
            if (age == 0) c.sound(Layer.WARNING, "block.beacon.power_select", .45f, 1.7f);
            if (age % 4 == 2) c.soundAt(Layer.WARNING, sign, "item.axe.scrape", .5f, 1.3f + .05f * age);
        }
        private void strike(int t, Canvas c, V sign) {
            Pole ground = sky.other();
            double force = .5 + .5 * anchor.value / 3;
            Volt.Beat beat = Volt.beat(t, LIFE);
            int own = 40 + beat.shape() * 30, steps = Math.clamp(Math.round(high * .7), 4, 9), forks = 1 + (int) Math.round(anchor.value * .67);
            List<V> way = Volt.path(new V(1.6 * jitter(c.seed(), beat.shape()), high, 1.2 * jitter(c.seed(), beat.shape() + 5)), new V(0, .05, 0), steps, .75, 0, c.seed() + 7L * beat.shape());
            if (t < LIFE) Volt.bolt(c, own, way, 1, .42 * force, .15, sky, sky, beat, beat.gone() == 0, c.seed());
            if (t < 9) for (int i = 0; i < forks; i++) Volt.fork(c, own + 20 + i * 3, way, 1 + i * (steps - 1) / forks, 2.8 - .4 * i, (beat.hot() ? .5 : .28) * force, sky.bright, c.seed() + beat.shape() * 3L + i);
            // The sign breaks into its arms.
            double fly = span(t, 0, 12);
            if (fly < 1) for (int i = 0; i < 4; i++) {
                V arm = sky == Pole.PLUS ? new V(i == 0 ? 1 : i == 1 ? -1 : 0, i == 2 ? 1 : i == 3 ? -1 : 0, 0) : new V(i < 2 ? 1 : -1, 0, 0).mul(i % 2 == 0 ? 1 : .4);
                V at = sign.add(arm.mul(.45 + 1.7 * out(fly))).add(new V(0, .5 * fly - 2.4 * fly * fly, .5 * jitter(c.seed(), i) * fly));
                c.model(i, t < 2 ? Volt.WHITE : sky.bright, at, new V(.6, .34, .34).mul(1 - in(fly)), Quat.axis(scatter(c.seed(), i), fly * 5).mul(Quat.look(arm)).mul(Quat.axis(V.UP, Math.PI / 2)));
            }
            Volt.scar(c, 120, V.ZERO, 1.5 + 1.3 * force, 5, .18, t, 32, ground, c.seed());
            Volt.star(c, 140, new V(0, 1, 0), 1.3 * force, 6, t / 8.0, ground.bright, c.seed());
            // Drops of hot metal jump out of the ground and cool.
            int drops = 2 + (int) Math.round(anchor.value);
            if (t >= 1 && t < 20) debris(c, 110, t < 6 ? Volt.WHITE : t < 12 ? ground.bright : ground.dim, drops, new V(0, .1, 0), .17, .52, t, .2 * (1 - in(span(t, 8, 20))));
            if (t > 0) return;
            if (anchor.value >= 3) c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xFFFFFF), new V(0, 1, 0));
            burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, new V(0, 1, 0), 10 + (int) (anchor.value * 5), .6);
            wave(c, Layer.BODY, ParticleKind.CLOUD, new V(0, .1, 0), 14, .1 + .05 * anchor.value);
            c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", .9f, 1.1f - .1f * (float) anchor.value); c.sound(Layer.IMPACT, "item.trident.thunder", .6f, 1.2f); c.sound(Layer.BODY, "entity.lightning_bolt.thunder", .3f, 1.4f);
        }
    }
}
