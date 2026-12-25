package com.customrpg.talents.series.hunter;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.hunter.HunterVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The techniques a hand of aura does by itself: rock, scissors, paper, and the one punch that holds nothing back. */
final class HandVfx {
    private HandVfx() {}

    // ---- rock, scissors, paper

    /** A fist of aura that closes while it draws back, and turns over while it strikes. */
    static final class Rock implements Effect {
        static final int HIT = 7;
        private static final double[] SIZE = {1.1, 1.9, 3.1};
        private final Anchor goal; private final boolean staged; private final int form;
        private V end;
        Rock(Anchor goal, boolean staged, int form) { this.goal = goal; this.staged = staged; this.form = form; }
        @Override public int duration() { return 30; }
        @Override public int modelBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            double size = SIZE[form];
            V mark = seen(c, staged, goal.at()), way = mark.sub(new V(0, 1.1, 0)).unit();
            if (end != null) { mark = end; way = end.sub(new V(0, 1.1, 0)).unit(); }
            V ready = new V(-.42 - .3 * size, 1.12 + .06 * size, -.15 - .3 * size * out(span(age, 0, 4))), touch = mark.sub(way.mul(size * .36));
            if (age == HIT) end = mark;
            V at = age < 4 ? ready : age < HIT ? ready.lerp(touch, in(span(age, 3, HIT))) : touch.add(way.mul(.3 * size * swell(span(age, HIT, HIT + 5)) + .1 * size));
            double spent = span(age, 15, 25), grown = pop(span(age, 0, 4)) * (1 - in(spent)), twist = -2.5 * (1 - out(span(age, 3, HIT)));
            Hand.draw(c, 0, SKIN[form], at, way, VfxMath.rotate(DOWN, way, twist), size * grown * (1 + .18 * swell(span(age, HIT - 1, HIT + 5))), out(span(age, 0, 4)) - .5 * spent, .2, 1);
            if (age >= 4 && age < 12) for (int i = 0; i < 4; i++) {
                V off = around(V.ZERO, way, size * .36, i * Math.PI / 2 + .6), tail = at.add(off).sub(way.mul(size * .2));
                double long_ = size * (1.1 + .5 * noise(c.seed(), i)) * swell(span(age, 3, 12));
                lick(c, 12 + i * 2, form, tail, way.mul(-1), i % 2 == 0 ? off.unit() : off.unit().cross(way), long_, .34 * size);
            }
            if (age == 0) c.sound(Layer.WARNING, "item.mace.smash_air", .4f, 1.5f - .3f * form);
            if (age < HIT) return;
            int t = age - HIT;
            V struck = touch.add(way.mul(size * .42));
            if (t < 10) { flare(c, 20, form, HEART[form], struck, way, 7, size * 1.05, t); if (form > 0) gust(c, 41, TRIM[form], struck.sub(way.mul(size * .3)), way, size * .85, 4, .4, t); }
            else evaporate(c, 20, form, at, size, 5, t - 10);
            if (form == 2) for (int i = 0; i < 7; i++) {
                double a = i * .9 + .3 * jitter(c.seed(), i), up = pop(span(t, 1, 6)) * (1 - in(span(t, 13, 22)));
                if (up > .02) column(c, 50 + i, i % 2 == 0 ? DARK : EMERALD, new V(mark.x(), -.15, mark.z()).add(VfxMath.polar(1.55 + .3 * noise(c.seed(), i + 9), a, 0)), VfxMath.polar(.75, a, 1), (.7 + .6 * noise(c.seed(), i)) * up, .42, i);
            }
            if (t == 0) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, touch, 12 + 8 * form, .3 + .1 * form);
                if (form == 2) { wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(mark.x(), .1, mark.z()), 22, .32); c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", .8f, .85f); }
                c.sound(Layer.IMPACT, "entity.iron_golem.attack", .7f, 1.15f - .25f * form);
                c.sound(Layer.IMPACT, "item.mace.smash_ground", .35f + .2f * form, 1.4f - .25f * form);
            }
        }
    }
    /** Two fingers grow into blades as long as the reach, open wide, and shut. Whatever stood between them is marked by a nick. */
    static final class Scissors implements Effect {
        static final int SNIP = 6;
        private static final double[] GIRTH = {.75, 1, 1.45};
        private final double reach, half; private final int form; private final boolean staged;
        /** Chests of those who were cut, in world space; filled by the series at the moment of the snip. */
        final List<V> cut = new ArrayList<>();
        Scissors(double reach, double degrees, int form, boolean staged) { this.reach = reach; half = Math.toRadians(degrees / 2); this.form = form; this.staged = staged; }
        @Override public int duration() { return 20; }
        @Override public double extent() { return reach + 6; }
        @Override public void frame(int age, Canvas c) {
            double girth = GIRTH[form], open = age <= 3 ? half * pop(span(age, 0, 3)) : half * (1 - in(span(age, 3, SNIP))), grow = out(span(age, 0, 3)), gone = in(span(age, 9, 17));
            V pivot = new V(-.32, 1.08, .62);
            double bite = age >= SNIP ? .1 * swell(span(age, SNIP, SNIP + 4)) : 0;
            Hand.draw(c, 0, SKIN[form], pivot.add(new V(0, 0, -.18 * girth + bite)), V.FORWARD, DOWN, .62 * girth * pop(span(age, 0, 3)) * (1 - gone), new double[]{1, 0, 0, 1, 1}, .25 + .5 * open, 1);
            for (int side = -1; side <= 1; side += 2) {
                V way = VfxMath.polar(1, side * open, 0), across = VfxMath.polar(1, side * (open + Math.PI / 2), 0), root = pivot.add(way.mul(.3 * girth)).add(new V(0, side * .03, 0));
                double long_ = (reach - 1) * grow, wide = .3 * girth * (1 - gone);
                int slot = side < 0 ? 12 : 16;
                if (wide < .02) continue;
                // The back of the blade tapers, the cutting edge stays one straight line of light.
                blade(c, slot, BODY[form], root, way, across, 0, long_ * .6, wide, .05 * girth);
                blade(c, slot + 1, form == 0 ? LIME : BODY[form], root, way, across, long_ * .5, long_ * .84, wide * .68, .045 * girth);
                blade(c, slot + 2, BODY[form], root, way, across, long_ * .76, long_, wide * .36, .04 * girth);
                c.beam(slot + 3, form == 0 ? GLOW : TRIM[form], root, root.add(way.mul(long_ * 1.02)), .055 * girth * (1 - gone) + .004);
                // What the blades sweep through stays visible for a moment.
                if (age >= 4 && age < 12) {
                    double from = side * half, to = side * open, wash = 1 - span(age, 6, 12);
                    for (int i = 0; i < 4; i++) {
                        double a = from + (to - from) * i / 4, b = from + (to - from) * (i + 1) / 4, r = reach * .88;
                        V p = pivot.add(VfxMath.polar(r, a, 0)), q = pivot.add(VfxMath.polar(r, b, 0));
                        if (q.sub(p).length() > .02) c.model((side < 0 ? 20 : 24) + i, VEIL[form], p.lerp(q, .5), new V(.55 * girth * wash * (.4 + .2 * i) + .01, .02, q.sub(p).length() * 1.06), Quat.look(q.sub(p)));
                    }
                }
            }
            if (age == 0) c.sound(Layer.WARNING, "item.trident.return", .35f, 1.8f);
            if (age == SNIP) {
                c.sound(Layer.IMPACT, "entity.sheep.shear", .9f, .75f); c.sound(Layer.IMPACT, "item.shears.snip", .8f, .7f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .6f, .7f - .08f * form);
                c.line(Layer.IMPACT, Paint.of(ParticleKind.CRIT), pivot.add(new V(0, 0, 1)), pivot.add(new V(0, 0, reach)), 10 + 4 * form);
            }
            int t = age - SNIP;
            if (t >= 0) for (int i = 0; i < Math.min(8, cut.size()); i++) nick(c, 28 + i * 2, seen(c, staged, cut.get(i)), .9 * girth, t, HEART[form]);
        }
        private static void blade(Canvas c, int slot, Look look, V root, V way, V across, double from, double to, double wide, double thick) {
            if (to - from < .03) return;
            c.model(slot, look, root.add(way.mul((from + to) / 2)).add(across.mul(wide / 2)), new V(wide, thick, to - from), Quat.look(way, V.UP));
        }
    }
    /** An open hand flying palm first. Its fingers give way to the wind. */
    static final class Paper extends TrackedEffect {
        static final double[] SIZE = {1.1, 1.9, 3.3};
        private final int form;
        Paper(Anchor anchor, int form) { super(anchor, 44, 5); this.form = form; }
        @Override public int sampleBudget() { return 90; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = SIZE[form] * pop(span(age, 0, 5)) * (1 - in(closing)), sway = .1 + .07 * Math.sin(age * .7);
            V fingers = new V(Math.sin(age * .25) * .1, 1, -.22).unit();
            Hand.draw(c, 0, SKIN[form], V.ZERO, fingers, V.FORWARD.add(new V(0, .22, 0)), size, new double[]{.1, -sway, -sway * .8, -sway, -sway * 1.3}, .16 + .1 * closing, 1);
            for (int i = 0; i < 6; i++) {
                // The wind pulls the aura off its back: half of the licks lie flat, half stand.
                V from = new V((i % 3 - 1) * .2, i < 3 ? .34 : -.16, -.1).mul(size), face = i % 2 == 0 ? new V(i < 3 ? 1 : -1, .25, 0) : new V(0, i < 3 ? 1 : -1, .2);
                double long_ = Math.min(.2 + age * .5, 1.5 + .7 * noise(c.seed(), i) + .25 * Math.sin(age * .9 + i * 2)) * size * (1 - closing);
                lick(c, 12 + i * 2, form, from, new V(.12 * Math.sin(age * .5 + i), .1 * Math.cos(age * .4 + i * 2), -1), face, long_, .42 * size);
            }
            c.point(Layer.BODY, Paint.dust(form == 2 ? PALE : GREEN, 1), new V(jitter(age, 1) * .3 * size, jitter(age, 2) * .4 * size, -.5 * size));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.breeze.shoot", .45f, 1.25f - .25f * form); c.sound(Layer.BODY, "item.mace.smash_air", .4f, 1.1f - .2f * form); }
        }
    }
    /** Where an open hand lands: it spreads, leaves its print in the air and is gone. */
    static final class Slap implements Effect {
        private final int form;
        Slap(int form) { this.form = form; }
        @Override public int duration() { return 13; }
        @Override public void frame(int age, Canvas c) {
            double size = Paper.SIZE[form], spread = out(span(age, 0, 4)), gone = 1 - in(span(age, 4, 12));
            Hand.draw(c, 0, form == 0 ? SKIN[0] : new Hand.Skin(VEIL[form], VEIL[form], TRIM[form], VEIL[form]), new V(0, 0, .12 * size * spread), V.UP, V.FORWARD, size * (1 + .28 * spread) * gone, -.1, .14 + .25 * spread, 1);
            flare(c, 12, form, HEART[form], new V(0, 0, .1), V.FORWARD, 5, size * 1.1, age);
            if (form > 0) gust(c, 33, TRIM[form], new V(0, 0, -.2 * size), V.FORWARD, size * .75, 4, .9, age);
            if (age == 0) {
                burst(c, Layer.IMPACT, ParticleKind.CLOUD, V.ZERO, 6 + 4 * form, .14 + .05 * form);
                c.sound(Layer.IMPACT, "entity.player.attack.knockback", .8f, 1.1f - .2f * form); c.sound(Layer.IMPACT, "entity.iron_golem.attack", .4f + .15f * form, 1.4f - .3f * form);
            }
        }
    }

    /**
     * All aura goes into one fist. It hangs beside the caster, swells and trembles while the lane it will cross is drawn
     * on the ground; then it passes through everything on that lane. The anchor turns with the caster until the punch.
     */
    static final class Ko extends TrackedEffect {
        static final int HIT = 2;
        private static final double[] SIZE = {1.25, 2, 3};
        private final double reach, width; private final int form, wind;
        Ko(Anchor body, double reach, double width, int form, int wind) { super(body, wind + 28, 5); this.reach = reach; this.width = width; this.form = form; this.wind = wind; }
        @Override public int modelBudget() { return 64; }
        @Override public double extent() { return reach + 10; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = SIZE[form], load = span(age, 0, wind), alive = 1 - in(closing);
            V side = new V(-.8 - .42 * size, .9 + .16 * size, -.1 - .34 * size * out(span(age, wind - 9, wind - 2)));
            if (age < wind) charge(c, age, load, size, side, alive); else strike(c, age - wind, size, side, alive);
        }
        private void charge(Canvas c, int age, double load, double size, V side, double alive) {
            double grown = size * (.24 + .76 * smooth(load)) * alive, shiver = .035 * size * load * (age < wind - 3 ? 1 : 0);
            V at = side.add(new V(jitter(age, 1), jitter(age, 2), jitter(age, 3)).mul(shiver));
            Hand.draw(c, 0, SKIN[form], at, V.FORWARD, VfxMath.rotate(DOWN, V.FORWARD, -1.5), grown, .55 + .45 * smooth(span(age, 2, 14)), .2, 1);
            // Aura streaks in from all sides, head first, faster and faster.
            for (int i = 0; i < 8; i++) {
                double time = age * (.05 + .05 * load) + i * .618, q = time % 1, far = .35 * size + (.5 + .45 * size) * Math.pow(1 - q, 1.4);
                V from = scatter((long) time * 17 + i, i), away = new V(from.x(), from.y() * .7 + .15, from.z()).unit();
                lick(c, 12 + i * 2, form, at.add(away.mul(far)), away, i % 2 == 0 ? new V(-1, .3, .3) : new V(.3, .2, i % 4 == 1 ? 1 : -1), size * (.2 + .5 * swell(q)) * alive, size * .2 * swell(q));
            }
            // The fist itself burns.
            for (int i = 0; i < 5; i++) {
                double q = (age * .09 + i * .4) % 1, a = i * 1.257 + .5;
                lick(c, 28 + i * 2, form, at.add(VfxMath.polar(.3 * grown, a, grown * (.5 * q - .05))), new V(0, 1, -.35), VfxMath.polar(1, a, 0), grown * (.4 + .5 * load) * swell(q), grown * .26 * swell(q));
            }
            // The weight of it lifts stones.
            for (int i = 0; i < 5; i++) {
                double up = smooth(span(age, 3 + i * 2, wind)) * (.35 + .6 * noise(c.seed(), i));
                if (up > 0) c.model(38 + i, i % 2 == 0 ? DARK : EMERALD, VfxMath.polar(1.5 + .5 * noise(c.seed(), i + 9), i * 1.256 + .7, up + .03 * Math.sin(age + i)), (.12 + .05 * form) * alive, Quat.axis(scatter(c.seed(), i), age * .09 + i));
            }
            lane(c, 43, age, span(age, 0, 8) * alive);
            int beat = age % 8;
            if (beat == 0) { c.sound(Layer.WARNING, "block.beacon.power_select", .45f, .6f + .35f * age / 8); c.sound(Layer.BODY, "block.conduit.attack.target", .5f, .6f + .2f * age / 8); }
            if (age == wind - 5) c.sound(Layer.WARNING, "item.mace.smash_air", .8f, .55f);
        }
        /** 9 slots. Two edges, the far end, and arrows running to it. */
        private void lane(Canvas c, int slot, int age, double shown) {
            if (shown < .02) return;
            double w = width / 2, end = .9 + (reach - .9) * out(shown);
            c.beam(slot, HEART[form], new V(w, .05, .9), new V(w, .05, end), .06 * shown);
            c.beam(slot + 1, HEART[form], new V(-w, .05, .9), new V(-w, .05, end), .06 * shown);
            c.beam(slot + 2, TRIM[form], new V(w, .06, end), new V(-w, .06, end), .1 * shown);
            for (int i = 0; i < 3; i++) {
                double q = (age * .045 + i / 3.0) % 1, z = 1 + (end - 1.5) * q, thick = .07 * swell(q) * shown + .003;
                for (int s = -1; s <= 1; s += 2) c.beam(slot + 3 + i * 2 + (s + 1) / 2, TRIM[form], new V(s * w * .55, .05, z), new V(0, .05, z + .5), thick);
            }
        }
        private void strike(Canvas c, int t, double size, V side, double alive) {
            V far = new V(0, .7 + .22 * size, reach - .4 * size);
            double go = out(span(t, 0, 3)), gone = in(span(t, 13, 24)), big = size * (1 + .25 * out(span(t, 0, 3)) + .3 * swell(span(t, 0, 8))) * (1 - gone) * alive;
            V at = VfxMath.bezier(side, side.add(new V(0, 0, reach * .35)), new V(0, far.y(), reach * .45), far, go).sub(new V(0, 0, .3 * size * swell(span(t, 3, 10))));
            Hand.draw(c, 0, SKIN[form], at, V.FORWARD, VfxMath.rotate(DOWN, V.FORWARD, -1.5 * (1 - go)), big, 1 - .5 * gone, .25, 1);
            // The way it came still burns behind it.
            double streak = 1 - in(span(t, 3, 12));
            if (streak > 0) for (int i = 0; i < 5; i++) {
                V off = around(V.ZERO, V.FORWARD, size * .4, i * 1.257 + .3);
                lick(c, 12 + i * 2, form, at.add(off).sub(new V(0, 0, size * .25)), V.FORWARD.mul(-1).add(off.mul(-.05)), i % 2 == 0 ? off : off.cross(V.FORWARD), (reach * .6 + size * .5 * noise(c.seed(), i)) * (.2 + .8 * go) * streak, size * .42 * streak);
            }
            for (int k = 0; k < 2; k++) gust(c, 22 + k * 8, k == 0 ? TRIM[form] : HEART[form], new V(0, far.y(), reach * (.42 + .4 * k)), V.FORWARD, size * (.95 + .2 * k), 4, .5 + k * 1.2, t - 1 - k);
            // The ground along the lane breaks open to both sides.
            for (int i = 0; i < 8; i++) {
                int s = i % 2 == 0 ? 1 : -1;
                double z = 1.2 + (i / 2) * (reach - 1.4) / 3.4, up = pop(span(t, 1 + i / 2 * .5, 6 + i / 2 * .5)) * (1 - in(span(t, 15, 25))) * alive;
                if (up > .02) column(c, 38 + i, i % 3 == 0 ? EMERALD : DARK, new V(s * (width / 2 + .05), -.12, z), new V(s * (.75 + .3 * jitter(c.seed(), i)), 1, .35 * jitter(c.seed(), i + 20)), (.55 + .5 * noise(c.seed(), i) + .25 * form) * up, .38 + .06 * form, i);
            }
            if (t >= 2 && t < 13) flare(c, 46, form, HEART[form], far.add(new V(0, 0, size * .35)), V.FORWARD, 6, size * 1.1, t - 2);
            else if (t >= 13) evaporate(c, 12, form, at, size, 5, t - 13);
            if (t == 0) {
                c.sound(Layer.IMPACT, "entity.iron_golem.attack", 1, .6f); c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", .6f + .2f * form, 1.15f - .2f * form);
                c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .7f, .8f - .1f * form);
            }
            if (t == 2) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, far, 16 + 8 * form, .5);
                for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.CLOUD, new V(i % 2 == 0 ? 1 : -1, .25, .2), .2 + .02 * i), new V((i % 2 == 0 ? 1 : -1) * width * .4, .15, 1 + i * (reach - 1) / 12));
            }
        }
    }
}
