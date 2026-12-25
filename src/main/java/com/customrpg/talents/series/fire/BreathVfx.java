package com.customrpg.talents.series.fire;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** A furnace opens in the belly, then it is emptied. */
final class BreathVfx {
    private BreathVfx() {}
    /** Of the stream: how long it pours, how far its tip gets in a tick, and how much of its length curls up. */
    static final int POUR = 16;
    static final double SPEED = 2.6;
    private static final Look WHITE = Look.block("ochre_froglight"), HOT = Look.block("shroomlight"), ORANGE = Look.block("orange_stained_glass"), RED = Look.block("red_stained_glass"),
            MAGMA = Look.block("magma_block"), CRUST = Look.block("blackstone"), SOOT = Look.block("gray_stained_glass"), FLAME = Look.block("fire");
    private static final V BELLY = new V(0, .82, .5);

    /** Glow is drawn out of the ground, climbs the legs and collects low in front of the body. The anchor's value is how full the breath is. */
    static final class Drawing extends TrackedEffect {
        private static final int VEINS = 6;
        private boolean full;
        Drawing(Anchor body, int ticks) { super(body, ticks + 8, 3); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double breath = anchor.value, open = out(span(age, 0, 6)) * (1 - closing);
            for (int i = 0; i < VEINS; i++) {
                // The ground gives its glow away from the outside in.
                double a = i * Math.PI * 2 / VEINS + .35 * jitter(c.seed(), i), bend = .55 * (i % 2 == 0 ? 1 : -1) * (.6 + .4 * noise(c.seed(), i + 9)), far = .75 + (1.75 + .5 * noise(c.seed(), i + 20)) * (1 - .9 * breath) * open;
                V near = VfxMath.polar(.42, a, .03), knee = VfxMath.polar((far + .42) / 2, a + bend, .03), end = VfxMath.polar(far, a - bend * .4, .03);
                c.model(i * 2, i % 2 == 0 ? HOT : MAGMA, near.lerp(knee, .5), new V(.11 * open + .01, .05, knee.sub(near).length() + .06), Quat.look(knee.sub(near)));
                c.model(i * 2 + 1, MAGMA, knee.lerp(end, .5), new V(.07 * open + .01, .05, end.sub(knee).length() + .04), Quat.look(end.sub(knee)));
            }
            for (int i = 0; i < 5; i++) {
                double way = ((age + i * 2.4) % 12) / 12, a = i * 2.51 + .4;
                V ground = VfxMath.polar(1.9 - .5 * breath, a, .08), ankle = VfxMath.polar(.4, a, .12);
                V at = way < .5 ? ground.lerp(ankle, way * 2) : VfxMath.bezier(ankle, ankle.add(new V(0, .5, .1)), BELLY.add(new V(ankle.x() * 1.4, -.1, .05)), BELLY, way * 2 - 1);
                c.model(14 + i, i % 2 == 0 ? HOT : MAGMA, at, (.09 + .07 * way) * open, Quat.axis(new V(1, 1, 0), age * .5 + i));
            }
            // Black ribs around a core: they are pushed apart by what is inside.
            double beat = .03 * Math.sin(age * (.5 + breath * .8)), core = (.1 + .24 * breath + beat) * open;
            c.model(20, breath > .75 ? WHITE : HOT, BELLY, core, Quat.axis(new V(1, .6, 0), age * .3));
            c.model(21, MAGMA, BELLY, core * .92, Quat.axis(new V(0, .5, 1), -age * .24));
            for (int i = 0; i < 5; i++) {
                double a = i * Math.PI * 2 / 5 + age * .05, spread = .17 + .17 * breath;
                V side = new V(Math.sin(a), Math.cos(a), 0);
                column(c, 22 + i, CRUST, BELLY.add(side.mul(spread)).add(new V(0, 0, -.16)), side.mul(.35 * breath).add(V.FORWARD), .3 * open, .1, a);
            }
            if (age % 2 == 0) for (int side = -1; side <= 1; side += 2) {
                V from = new V(side * (1.1 + .4 * noise(c.seed(), age)), .5 + .5 * noise(c.seed(), age + 1), 1.7);
                c.point(Layer.OUTLINE, Paint.trail(0xFFB347, BELLY.sub(from), 8), from);
            }
            if (breath >= 1 && !full) {
                full = true;
                burst(c, Layer.IMPACT, ParticleKind.FLAME, BELLY, 12, .09);
                c.sound(Layer.IMPACT, "item.flintandsteel.use", .8f, 1.2f);
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.breeze.inhale", .8f, .6f);
            if (age % 10 == 5 && closing == 0) c.sound(Layer.BODY, "block.respawn_anchor.charge", .3f, .8f + (float) breath * .9f);
        }
    }

    /**
     * The stream: five thick tongues that wind around each other, roll outward and curl up at their end. The anchor is the mouth,
     * its direction the way the flames take now, its value how far they get. What left the mouth earlier still flies the older way.
     */
    static final class Stream extends TrackedEffect {
        private static final int TONGUES = 5, PARTS = 8, STRAIGHT = 5, LAST = 9;
        private final List<V> ways = new ArrayList<>();
        Stream(Anchor mouth) { super(mouth, POUR + LAST, LAST); }
        @Override public int modelBudget() { return 50; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V now = anchor.direction();
            ways.add(now);
            Frame here = Frame.facing(anchor.at(), now, 0);
            V up = here.local(anchor.at().add(V.UP));
            double length = Math.max(1, anchor.value), tip = Math.min(length, SPEED * (age + 1)), root = (length - .8) * in(closing);
            for (int i = 0; i < TONGUES; i++) {
                V before = spine(i, root, length, age, here, up);
                for (int k = 0; k < PARTS; k++) {
                    double own = bend(i, length), d = Math.clamp(k < STRAIGHT ? own * Math.pow((k + 1) / (double) STRAIGHT, 1.2) : own + (length - own) * (k + 1 - STRAIGHT) / (PARTS - STRAIGHT), root, tip), u = d / length;
                    V next = spine(i, d, length, age, here, up), along = next.sub(before);
                    double roll = .82 + .3 * Math.sin(d * 1.7 - age * 1.5 + i * 1.3), wide = (.07 + (i % 2 == 0 ? .5 : .74) * Math.pow(u, .9)) * roll * (k == PARTS - 1 ? .5 : k == PARTS - 2 ? .85 : 1) * (1 - .75 * in(closing));
                    if (along.length() > .03 && wide > .03)
                        c.model(i * PARTS + k, heat(i, u + .07 * jitter(c.seed(), i * 9 + k)), before.lerp(next, .5), new V(wide, wide * .8, along.length() + wide * .55), Quat.look(along).mul(Quat.axis(V.FORWARD, i + age * .35 + k * .5)));
                    before = next;
                }
                if (age % 2 == i % 2) c.point(Layer.BODY, Paint.moving(ParticleKind.LARGE_SMOKE, up.add(new V(0, 0, .5)), .07), before);
                c.point(Layer.OUTLINE, Paint.moving(ParticleKind.FLAME, V.FORWARD.add(scatter(c.seed(), age * 5 + i).mul(.25)), .3), spine(i, root + (tip - root) * noise(c.seed(), age * 5 + i), length, age, here, up));
            }
            // Loose licks that stand upright on the back of the stream.
            for (int i = 0; i < 8; i++) {
                double d = root + (tip - root) * ((i + .5) / 8 + age * .09) % (length + .01);
                if (d < 1.8 || d > Math.min(tip, length * .82)) continue;
                double tall = (.3 + .5 * d / length) * (1 - closing);
                c.model(40 + i, FLAME, spine(i % TONGUES, d, length, age, here, up).add(up.mul(tall * .55)), new V(tall * .8, tall, tall * .8), Quat.stand(up.add(V.FORWARD.mul(.7))).mul(Quat.axis(V.UP, i)));
            }
            if (age == 0) {
                burst(c, Layer.IMPACT, ParticleKind.FLAME, V.ZERO.add(V.FORWARD.mul(.6)), 8, .08);
                c.sound(Layer.IMPACT, "entity.ender_dragon.shoot", .5f, 1.1f); c.sound(Layer.IMPACT, "entity.blaze.shoot", .7f, .55f);
            }
            if (age % 5 == 2 && closing == 0) c.sound(Layer.BODY, "item.firecharge.use", .45f, .6f + .05f * (age / 5));
            if (age == POUR) c.sound(Layer.BODY, "block.fire.extinguish", .3f, .6f);
        }
        /** Where a tongue runs at some distance from the mouth. */
        private V spine(int i, double d, double length, int age, Frame here, V up) {
            V then = ways.get(Math.clamp(age - (int) (d / SPEED), 0, ways.size() - 1));
            V way = V.FORWARD.lerp(here.local(anchor.at().add(then)), .45).unit();
            double own = bend(i, length), straight = Math.min(d, own), wide = .03 + .95 * Math.pow(straight / length, 1.1), a = i * Math.PI * 2 / TONGUES + straight * .3 - age * .3;
            V out = new V(Math.cos(a), Math.sin(a) * .85, 0), at = way.mul(straight).add(out.mul(wide));
            // The end rolls back over itself like a wave: outward, up and home again. The middle stays open.
            double turn = Math.max(0, d - own) / (length - own) * 4, hook = .1 * length;
            return at.add(V.FORWARD.mul(hook * Math.sin(turn))).add(out.add(up.mul(.9)).unit().mul(hook * (1 - Math.cos(turn))));
        }
        /** Where a tongue begins to curl. */
        private static double bend(int i, double length) { return length * (.86 - .07 * (i % 3)); }
        /** Three tongues glow like something molten, the two between them are clear, so one still sees whom they burn. */
        private static Look heat(int i, double u) {
            return i % 2 == 0 ? u < .16 ? WHITE : u < .8 ? HOT : u < .94 ? MAGMA : RED : u < .11 ? WHITE : u < .8 ? ORANGE : RED;
        }
    }

    /** Swallowed the wrong way: three black puffs and an insulted noise. */
    static final class Cough implements Effect {
        @Override public int duration() { return 22; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 6; i++) {
                double t = span(age, i * 2, i * 2 + 14);
                if (t <= 0 || t >= 1) continue;
                V at = new V(.25 * jitter(c.seed(), i), .95 + .9 * t, .55 + .8 * out(t));
                c.model(i, i % 2 == 0 ? CRUST : SOOT, at, (.14 + .26 * out(t)) * (1 - in(t)), Quat.axis(scatter(c.seed(), i), 2 * t));
            }
            if (age % 5 == 0 && age < 15) { for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.LARGE_SMOKE, new V(.3 * jitter(c.seed(), age + i), .5, 1), .08), new V(0, 1, .7)); c.sound(Layer.IMPACT, "block.fire.extinguish", .5f, .5f + age * .02f); }
            if (age == 3) c.sound(Layer.IMPACT, "entity.panda.sneeze", .9f, .7f);
        }
    }
}
