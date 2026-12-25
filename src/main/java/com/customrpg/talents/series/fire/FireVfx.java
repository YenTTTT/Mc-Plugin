package com.customrpg.talents.series.fire;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Fire is heavy and uneven: molten cores, real licking flames, black crust that breaks off. */
final class FireVfx {
    private FireVfx() {}
    static final Look CORE = Look.block("shroomlight"), MAGMA = Look.block("magma_block"), FLAME = Look.block("fire"),
            ORANGE = Look.block("orange_stained_glass"), RED = Look.block("red_stained_glass"), CRUST = Look.block("blackstone"), ASH = Look.block("basalt[axis=y]");
    private static final int GLOW = 0xFF9A2E, DEEP = 0xD8330B, PALE = 0xFFE08A;
    private static final V LEFT = new V(1, 0, 0);

    /** A flame standing on a point. Flames are flat sheets, so they turn slowly to show every side. */
    private static void flame(Canvas canvas, int slot, V at, double size, double turn) {
        if (size > .04) canvas.model(slot, FLAME, at.add(new V(0, size / 2, 0)), size, Quat.axis(V.UP, turn));
    }

    /** Embers circling a target, one glowing cube each. They close in while the mark is about to go out. */
    static void embers(Canvas canvas, MarkField.Spot spot, int age) {
        double reach = spot.width * .5 + .28 + .15 * spot.left;
        for (int i = 0; i < spot.count; i++) {
            double a = age * .13 + i * Math.PI * 2 / spot.count, y = spot.height * (.3 + .45 * noise(spot.seed, i)) + Math.sin(age * .17 + i * 2) * .08;
            double fresh = i == spot.count - 1 ? Math.max(0, 1 - spot.since / 6.0) : 0;
            V at = VfxMath.polar(reach, a, y);
            canvas.model(i, i % 2 == 0 ? MAGMA : CORE, at, .13 + .12 * fresh + .02 * Math.sin(age * .5 + i), Quat.axis(new V(1, 1, 0), age * .2 + i));
            if ((age + i * 3) % 10 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.SMALL_FLAME), at);
        }
    }

    /** A spinning molten lump with a burning tail. */
    static final class Spark extends TrackedEffect {
        Spark(Anchor anchor) { super(anchor, 44, 3); }
        @Override public int sampleBudget() { return 120; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = out(span(age, 0, 4)) * (1 - closing);
            c.model(0, MAGMA, V.ZERO, .42 * size, Quat.axis(new V(1, .4, 0), age * .7));
            c.model(1, CORE, V.ZERO, .34 * size, Quat.axis(new V(.3, 1, .5), -age * .9));
            for (int i = 0; i < 4; i++) {
                double back = .28 + i * .34;
                if (age * .6 < back) continue;
                flame(c, 2 + i, new V(Math.sin(age * .9 + i) * .06, -.28 + i * .02, -back), (.62 - i * .12) * size, age * .4 + i);
            }
            c.point(Layer.OUTLINE, Paint.of(ParticleKind.FLAME), new V(0, 0, -.5));
            c.point(Layer.BODY, Paint.moving(ParticleKind.SMOKE, new V(0, 1, -.5), .03), new V(0, 0, -1.1));
            if (age % 4 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.LAVA), V.ZERO);
            if (age == 0) c.sound(Layer.IMPACT, "item.firecharge.use", .5f, 1.35f);
        }
    }

    /** Where something burning breaks apart: a hot flash, flying crust and one low ring. */
    static final class Burst implements Effect {
        private final double size;
        Burst(double size) { this.size = size; }
        @Override public int duration() { return 14; }
        @Override public void frame(int age, Canvas c) {
            blast(c, 0, 8, V.ZERO, size * .8, age / 11.0, CORE, ORANGE, RED, CRUST);
            debris(c, 10, MAGMA, 5, V.ZERO, .16 * size, .24, age, .2 * size * (1 - span(age, 8, 14)) + .01);
            if (age == 0) {
                burst(c, Layer.IMPACT, ParticleKind.FLAME, V.ZERO, 22, .17 * size);
                burst(c, Layer.BODY, ParticleKind.LAVA, V.ZERO, 4, .1);
                c.sound(Layer.IMPACT, "entity.generic.explode", .35f, 1.55f);
                c.sound(Layer.BODY, "block.fire.extinguish", .25f, .8f);
            }
            if (age < 5) circle(c, Layer.OUTLINE, Paint.fade(PALE, DEEP, 1.1f), new V(0, -.3, 0), V.UP, size * (.4 + age * .32), 18, age * .2);
        }
    }

    /** A wall of fire that rolls away from the caster across a whole arc. */
    static final class Wave implements Effect {
        private static final int COLUMNS = 11;
        private final double range, half;
        Wave(double range, double degrees) { this.range = range; half = Math.toRadians(degrees / 2); }
        @Override public int duration() { return 20; }
        @Override public double extent() { return range + 4; }
        @Override public void frame(int age, Canvas c) {
            double head = .8 + (range - .8) * out(span(age, 0, 12)), life = 1 - in(span(age, 10, 20));
            for (int i = 0; i < COLUMNS; i++) {
                double a = -half + half * 2 * i / (COLUMNS - 1), uneven = noise(c.seed(), i);
                double tall = (1.1 + .9 * uneven + .35 * Math.sin(age * .8 + i * 1.7)) * life * out(span(age, 0, 3));
                V crest = VfxMath.polar(head - .5 * uneven, a, 0);
                // The crest: a leaning slab of molten rock with flames standing on it.
                c.model(i, i % 3 == 1 ? CORE : MAGMA, crest.add(new V(0, tall * .16, 0)), new V(head * half * 1.5 / COLUMNS + .12, tall * .42, .3), Quat.axis(V.UP, a).mul(Quat.axis(LEFT, .55)));
                flame(c, 20 + i, crest.add(new V(0, tall * .18, 0)), tall, a + age * .12);
                // What it leaves behind burns lower.
                if (i % 2 == 0) flame(c, 40 + i / 2, VfxMath.polar(head * .62, a, 0), tall * .5, -a);
                if (age < 12) {
                    c.point(Layer.OUTLINE, Paint.moving(ParticleKind.FLAME, VfxMath.polar(1, a, .25), .16), crest.add(new V(0, .3, 0)));
                    if ((age + i) % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.LAVA), crest);
                }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.blaze.shoot", .7f, .65f); c.sound(Layer.BODY, "item.firecharge.use", .6f, .7f); }
            if (age == 5) c.sound(Layer.BODY, "block.fire.ambient", .9f, .8f);
        }
    }

    /** Embers are sucked into the body, hold for an instant, then blow outward. Bigger with every ember. */
    static final class Detonation implements Effect {
        static final int FUSE = 6;
        private final int count; private final double height;
        Detonation(int count, double height) { this.count = count; this.height = height; }
        @Override public int duration() { return FUSE + 18; }
        @Override public void frame(int age, Canvas c) {
            V heart = new V(0, height * .5, 0);
            double size = .9 + .28 * count;
            if (age < FUSE) {
                double pull = in(age / (double) FUSE);
                for (int i = 0; i < count; i++) {
                    V from = VfxMath.polar(1.1, i * Math.PI * 2 / count + age * .5, height * (.2 + .7 * noise(c.seed(), i)));
                    c.model(i, i % 2 == 0 ? CORE : MAGMA, from.lerp(heart, pull), .2 + .1 * pull, Quat.axis(new V(1, 1, 0), age));
                }
                circle(c, Layer.WARNING, Paint.dust(GLOW, 1f), heart, V.UP, 1.5 * (1 - pull) + .2, 12, age * .4);
                if (age == 0) c.sound(Layer.WARNING, "block.respawn_anchor.charge", .45f, 1.9f);
                return;
            }
            int t = age - FUSE;
            double grow = out(span(t, 0, 6)), fade = 1 - in(span(t, 4, 12));
            blast(c, 0, 6 + count, heart, size * .95, t / 15.0, CORE, ORANGE, RED, CRUST);
            if (fade > 0) {
                ring(c, 20, MAGMA, new V(0, .12, 0), V.UP, size * (.4 + 1.5 * grow), 8, .13 * fade, t * .05);
            }
            debris(c, 40, CRUST, 2 + count / 2, heart, .2, .3, t, .24 * (1 - span(t, 10, 18)) + .01);
            if (t == 0) {
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, GLOW), heart);
                burst(c, Layer.IMPACT, ParticleKind.FLAME, heart, 18 + count * 4, .2 + .02 * count);
                burst(c, Layer.BODY, ParticleKind.LARGE_SMOKE, heart, 6, .07);
                c.sound(Layer.IMPACT, "entity.generic.explode", Math.min(1, .4f + .08f * count), 1.35f - .07f * count);
            }
        }
    }

    /** The ground cracks open, then a column of fire tears upward and leaves a burning patch. */
    static final class Geyser implements Effect {
        static final int WARN = 14;
        private final double radius; private final int burn;
        Geyser(double radius, int burn) { this.radius = radius; this.burn = burn; }
        @Override public int duration() { return WARN + 16 + burn; }
        @Override public boolean done(int age) { return age >= duration() - 1; }
        @Override public void frame(int age, Canvas c) {
            double open = out(span(age, 0, WARN)), gone = in(span(age, duration() - 12, duration()));
            V low = new V(0, .03, 0);
            // Glowing cracks: crooked beams running out from the middle, lying just above the ground.
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + .4 * jitter(c.seed(), i), reach = radius * open * (.75 + .25 * noise(c.seed(), i + 9));
                V bend = VfxMath.polar(reach * .5, a + .35 * jitter(c.seed(), i + 20), .03), tip = VfxMath.polar(reach, a, .03);
                double width = .13 * (1 - gone);
                if (width < .01) continue;
                c.beam(i * 2, age < WARN && (age / 2 + i) % 3 == 0 ? CORE : MAGMA, low, bend, width);
                c.beam(i * 2 + 1, MAGMA, bend, tip, width * .7);
            }
            if (age < WARN) {
                circle(c, Layer.WARNING, Paint.dust(age % 6 < 3 ? GLOW : DEEP, 1.2f), low, V.UP, radius, 28, age * .05);
                if (age % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.LAVA), low);
                if (age == 0) c.sound(Layer.WARNING, "block.lava.pop", 1f, .6f);
                if (age == 8) c.sound(Layer.WARNING, "block.respawn_anchor.deplete", .4f, 1.6f);
                return;
            }
            int t = age - WARN;
            double tall = 6.5 * out(span(t, 0, 5)), thin = 1 - in(span(t, 7, 16));
            if (thin > 0) {
                column(c, 20, CORE, V.ZERO, V.UP, tall * .92, radius * .34 * thin, t * .3);
                column(c, 21, ORANGE, V.ZERO, V.UP, tall, radius * .66 * thin, -t * .22);
                column(c, 22, RED, V.ZERO, V.UP, tall * .8, radius * .95 * thin, t * .16);
                for (int i = 0; i < 6; i++) {
                    double climb = (t * .09 + i / 6.0) % 1;
                    flame(c, 24 + i, VfxMath.polar(radius * (.55 + .2 * climb), i * 2.1 + t * .35, climb * tall * .8), (1.5 - climb) * thin, t * .3 + i);
                }
            }
            debris(c, 34, CRUST, 7, low, .17, .42, t, .3 * (1 - span(t, 14, 22)) + .01);
            if (t >= 5) for (int i = 0; i < 6; i++) {
                double flicker = .62 + .3 * Math.sin(age * .45 + i * 2.2);
                flame(c, 44 + i, VfxMath.polar(radius * (.3 + .55 * noise(c.seed(), i + 40)), i * 1.05 + .3, 0), flicker * out(span(t, 5, 12)) * (1 - gone), i + age * .03);
            }
            if (t == 0) {
                burst(c, Layer.IMPACT, ParticleKind.FLAME, new V(0, .5, 0), 26, .24);
                wave(c, Layer.OUTLINE, ParticleKind.FLAME, low, 20, .19);
                c.sound(Layer.IMPACT, "entity.generic.explode", .7f, .75f); c.sound(Layer.IMPACT, "entity.blaze.shoot", .8f, .5f);
            }
            if (t < 12) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, V.UP, .3), VfxMath.polar(radius * .5 * noise(c.seed(), age * 3 + i), age + i * 2, .2));
            if (age % 7 == 0) c.point(Layer.DECORATION, Paint.moving(ParticleKind.SMOKE, V.UP, .05), VfxMath.polar(radius * .5, age, .6));
            if (t > 10 && t % 30 == 0) c.sound(Layer.DECORATION, "block.fire.ambient", .7f, 1f);
        }
    }

    /** Footprints of fire along a path, lighting up one after the other. */
    static final class Trail implements Effect {
        private final List<V> steps; private final int life;
        Trail(List<V> steps, int life) { this.steps = List.copyOf(steps); this.life = life; }
        @Override public int duration() { return life; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < steps.size(); i++) {
                double lit = out(span(age, i, i + 4)) * (1 - in(span(age, life - 14 + i, life)));
                flame(c, i, steps.get(i), (.95 + .25 * Math.sin(age * .5 + i)) * lit, i * 1.3 + age * .04);
                if (lit > .05 && i % 2 == 0) c.model(30 + i, MAGMA, steps.get(i).add(new V(0, .02, 0)), new V(.6 * lit, .05, .6 * lit), Quat.axis(V.UP, i));
                if (age == i) c.point(Layer.OUTLINE, Paint.of(ParticleKind.LAVA), steps.get(i));
            }
        }
    }
    /** The dash itself: the caster's outline torn into streaks. */
    static final class Rush extends TrackedEffect {
        Rush(Anchor anchor) { super(anchor, 12, 5); }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + age * .3, long_ = (1.1 + noise(c.seed(), i)) * (1 - closing);
                V at = new V(Math.cos(a) * .42, 1 + Math.sin(a) * .7, 0);
                if (long_ > .05) c.beam(i, i % 2 == 0 ? ORANGE : CORE, at, at.add(new V(0, 0, -long_)), .09);
            }
            c.point(Layer.OUTLINE, Paint.of(ParticleKind.FLAME), new V(.25, .8, -.4)); c.point(Layer.OUTLINE, Paint.of(ParticleKind.FLAME), new V(-.25, 1.2, -.4));
            if (age == 0) c.sound(Layer.IMPACT, "entity.blaze.shoot", .55f, 1.5f);
        }
    }

    /** Burning plates circling the caster. The anchor's value is the number still there; phase counts blows taken. */
    static final class Armor extends TrackedEffect {
        private int seen, flare = -100;
        Armor(Anchor anchor, int ticks) { super(anchor, ticks + 6, 6); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; flare = age; }
            double hit = Math.max(0, 1 - (age - flare) / 7.0), reach = 1.15 + .35 * hit + 1.2 * closing;
            int plates = (int) Math.round(anchor.value);
            for (int i = 0; i < plates; i++) {
                double a = age * .16 + i * Math.PI * 2 / plates, up = 1 + Math.sin(age * .12 + i * 1.6) * .22, grow = pop(span(age, i * 2, i * 2 + 7)) * (1 - closing);
                if (grow <= .02) continue;
                V at = VfxMath.polar(reach, a, up), out = VfxMath.polar(1, a, 0);
                Quat face = Quat.look(out, V.UP);
                c.model(i * 3, CRUST, at, new V(.5 * grow, .8 * grow, .1), face);
                c.model(i * 3 + 1, hit > .3 ? CORE : MAGMA, at.sub(out.mul(.05)), new V(.36 * grow, .62 * grow, .1), face);
                flame(c, i * 3 + 2, at.add(new V(0, .36 * grow, 0)), .32 * grow, a);
            }
            if (hit == 1) { burst(c, Layer.IMPACT, ParticleKind.FLAME, new V(0, 1, 0), 14, .16); c.sound(Layer.IMPACT, "entity.blaze.hurt", .5f, 1.4f); }
            if (age % 4 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SMALL_FLAME), VfxMath.polar(reach, age * .16, .7));
            if (age == 0) c.sound(Layer.IMPACT, "item.armor.equip_netherite", .9f, .8f);
        }
    }
    /** One plate thrown like a disc. */
    static final class Plate extends TrackedEffect {
        Plate(Anchor anchor) { super(anchor, 44, 2); }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            Quat spin = Quat.axis(V.UP, age * 1.1);
            c.model(0, CRUST, V.ZERO, new V(.62, .1, .62).mul(1 - closing * .8), spin);
            c.model(1, MAGMA, V.ZERO, new V(.44, .14, .44).mul(1 - closing * .8), spin.mul(Quat.axis(V.UP, .78)));
            c.point(Layer.OUTLINE, Paint.of(ParticleKind.FLAME), new V(0, 0, -.3));
        }
    }

    /** A serpent of molten links. It remembers where its head was, so the body really follows the path. */
    static final class Serpent extends TrackedEffect {
        private static final int LINKS = 13;
        private static final double GAP = .46;
        private final List<V> path = new ArrayList<>();
        Serpent(Anchor anchor, int ticks) { super(anchor, ticks, 12); }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V head = anchor.at();
            if (path.isEmpty() || path.getFirst().sub(head).length() > .02) path.addFirst(head);
            if (path.size() > 80) path.removeLast();
            // Seen from the head, wherever that is: in the world, or on the small stage of a demonstration.
            VfxMath.Frame frame = VfxMath.Frame.facing(head, anchor.direction() == null ? V.FORWARD : anchor.direction(), 0);
            V before = null;
            for (int i = 0; i < LINKS; i++) {
                V world = along(i * GAP);
                if (world == null) break;
                // The swimming motion grows toward the tail; the head stays on target.
                V at = frame.local(world).add(new V(Math.sin(age * .55 - i * .75) * .05 * i, Math.cos(age * .4 - i * .6) * .035 * i, 0));
                V toward = before == null ? V.FORWARD : before.sub(at);
                before = at;
                double left = Math.max(0, 1 - Math.max(0, closing * LINKS - (LINKS - 1 - i)) * .5), w = (.52 - i * .026) * left;
                if (w < .03) continue;
                Quat turn = Quat.look(toward);
                if (i == 0) {
                    double jaw = .22 + .18 * Math.abs(Math.sin(age * .35));
                    c.model(0, CRUST, at.add(turn.rotate(new V(0, .1, 0))), new V(.58, .26, .78).mul(left), turn.mul(Quat.axis(LEFT, -jaw * .6)));
                    c.model(1, MAGMA, at.add(turn.rotate(new V(0, -.14, .02))), new V(.5, .16, .68).mul(left), turn.mul(Quat.axis(LEFT, jaw)));
                    for (int eye = -1; eye <= 1; eye += 2) c.model(eye == -1 ? 2 : 3, CORE, at.add(turn.rotate(new V(eye * .24, .2, .16))), .13 * left, turn);
                    for (int horn = -1; horn <= 1; horn += 2) column(c, horn == -1 ? 4 : 5, ASH, at.add(turn.rotate(new V(horn * .2, .2, -.2))), turn.rotate(new V(horn * .35, .55, -1)), .55 * left, .1, 0);
                    continue;
                }
                c.model(10 + i, i % 2 == 0 ? CRUST : MAGMA, at, new V(w, w * .9, GAP * 1.15), turn.mul(Quat.axis(V.FORWARD, i * .4)));
                if (i % 3 == 1) flame(c, 30 + i, at.add(new V(0, w * .35, 0)), (.44 - i * .014) * left, i + age * .1);
                if ((age + i) % 5 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SMALL_FLAME), at);
            }
            c.point(Layer.OUTLINE, Paint.of(ParticleKind.FLAME), V.ZERO);
            if (age == 0) c.sound(Layer.IMPACT, "entity.ravager.roar", .5f, 1.5f);
            if (age % 12 == 6) c.sound(Layer.BODY, "entity.blaze.ambient", .5f, .6f);
        }
        /** The point a given distance behind the head, measured along the way it came. */
        private V along(double distance) {
            for (int i = 1; i < path.size(); i++) {
                double step = path.get(i).sub(path.get(i - 1)).length();
                if (distance <= step) return path.get(i - 1).lerp(path.get(i), step < 1e-6 ? 0 : distance / step);
                distance -= step;
            }
            return distance < .05 && !path.isEmpty() ? path.getLast() : null;
        }
    }

    /** The sky falls: a warning sign, a rock the size of a house, and the crater it leaves. */
    static final class Meteor implements Effect {
        static final int FALL = 44;
        private static final V SKY = new V(-6.5, 19, -9.5);
        private final double radius;
        Meteor(double radius) { this.radius = radius; }
        @Override public int duration() { return FALL + 46; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            V low = new V(0, .05, 0);
            if (age < FALL) {
                double grow = out(span(age, 0, 12));
                ring(c, 0, MAGMA, low, V.UP, radius * grow, 16, .12, age * .02);
                ring(c, 16, CORE, low, V.UP, radius * (1 - span(age, 8, FALL)) * grow + .05, 8, .09, -age * .05);
                runes(c, 24, "fallingstar", 0xFFFF8A2E, low, radius * .78 * grow, age * .03, .8 * grow + .01);
                if (age % 2 == 0) circle(c, Layer.WARNING, Paint.dust(GLOW, 1.4f), low, V.UP, radius, 30, age * .02);
                if (age == 0) c.sound(Layer.WARNING, "block.bell.resonate", .8f, .5f);
                if (age == 14) c.sound(Layer.WARNING, "entity.ender_dragon.growl", .5f, .5f);
                if (age == 26) c.sound(Layer.WARNING, "item.elytra.flying", .5f, 1.4f);
            }
            if (age >= 10 && age < FALL) {
                double t = in((age - 10) / (double) (FALL - 10));
                V at = SKY.lerp(new V(0, 1, 0), t), back = SKY.unit();
                rock(c, 36, at, 2.6 + 1.2 * t, age);
                for (int i = 0; i < 7; i++) flame(c, 48 + i, at.add(back.mul(1.4 + i * .95)).add(VfxMath.polar(.7, i * 2.3 + age * .4, -.6)), 2.9 - i * .32, age * .3 + i);
                for (int i = 0; i < 6; i++) {
                    V tail = at.add(back.mul(1 + i * 1.2)).add(scatter(c.seed() + age, i).mul(.9));
                    c.point(Layer.OUTLINE, Paint.of(i % 2 == 0 ? ParticleKind.FLAME : ParticleKind.LAVA), tail);
                    c.point(Layer.BODY, Paint.of(ParticleKind.LARGE_SMOKE), tail.add(back));
                }
            }
            if (age < FALL) return;
            int t = age - FALL;
            double blast = out(span(t, 0, 10)), gone = in(span(t, 30, 46));
            if (t < 12) {
                double fade = 1 - span(t, 2, 12);
                ring(c, 0, MAGMA, new V(0, .3, 0), V.UP, radius * (.3 + 1.1 * blast), 16, .6 * fade + .02, t * .03);
            }
            blast(c, 60, 15, new V(0, 1.2, 0), radius * .85, t / 22.0, CORE, CORE, ORANGE, RED, CRUST);
            // The crater: broken slabs standing at an angle around a glowing floor.
            for (int i = 0; i < 9; i++) {
                double a = i * Math.PI * 2 / 9 + .2 * jitter(c.seed(), i), up = pop(span(t, 1, 8)) * (1 - gone);
                if (up <= .02) continue;
                column(c, 40 + i, i % 2 == 0 ? CRUST : ASH, VfxMath.polar(radius * .62, a, -.2), VfxMath.polar(.8, a, 1), (1.3 + noise(c.seed(), i) * 1.2) * up, .75, i);
            }
            c.model(39, MAGMA, low, new V(radius * 1.05 * (1 - gone), .06, radius * 1.05 * (1 - gone)), Quat.axis(V.UP, .4));
            for (int i = 0; i < 5; i++) flame(c, 50 + i, VfxMath.polar(radius * .38, i * 1.26, 0), (1.5 + .5 * Math.sin(age * .4 + i)) * (1 - gone) * blast, i + age * .05);
            debris(c, 20, CRUST, 11, low, .3, .62, t, .55 * (1 - span(t, 24, 34)) + .01);
            if (t == 0) {
                c.shake(16);
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, PALE), new V(0, 2, 0));
                burst(c, Layer.IMPACT, ParticleKind.FLAME, new V(0, .6, 0), 60, .5);
                wave(c, Layer.IMPACT, ParticleKind.CLOUD, low, 36, .5);
                burst(c, Layer.BODY, ParticleKind.LAVA, new V(0, .5, 0), 14, .3);
                c.sound(Layer.IMPACT, "entity.generic.explode", 1f, .5f); c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", .8f, .5f); c.sound(Layer.IMPACT, "entity.warden.sonic_boom", .5f, .6f);
            }
            if (t < 30 && t % 2 == 0) c.point(Layer.DECORATION, Paint.moving(ParticleKind.LARGE_SMOKE, V.UP, .12), VfxMath.polar(radius * .4, t, 1));
        }
        /** Twelve slots. Overlapping blocks at odd angles read as one rough boulder with hot seams. */
        private static void rock(Canvas c, int slot, V at, double size, int age) {
            Quat tumble = Quat.axis(new V(1, .3, .5), age * .14);
            for (int i = 0; i < 12; i++) {
                V off = scatter(99, i).mul(size * (i < 4 ? .12 : .34));
                double s = size * (i < 4 ? .72 : .3 + .18 * noise(7, i));
                c.model(slot + i, i % 4 == 0 ? MAGMA : i % 5 == 1 ? ASH : i == 2 ? CORE : CRUST, at.add(tumble.rotate(off)), s, tumble.mul(Quat.axis(scatter(31, i), i * 1.1)));
            }
        }
    }

    /** Wings of fire close around a fallen caster and open again. */
    static final class Rebirth implements Effect {
        @Override public int duration() { return 34; }
        @Override public void frame(int age, Canvas c) {
            double open = -.2 + 1.5 * pop(span(age, 8, 20)), size = envelope(age, 8, 34, 10);
            for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 6; i++) {
                double a = side * (open * (.35 + i * .12)) , long_ = (1.5 + i * .32) * size;
                V root = new V(side * .25, 1.25, -.2), way = new V(Math.sin(a) * 1.1, .95 - i * .24, -.25);
                int slot = (side < 0 ? 0 : 20) + i;
                column(c, slot, i % 2 == 0 ? ORANGE : CORE, root, way, long_, .3 - i * .02, i * .4);
                flame(c, slot + 8, root.add(way.unit().mul(long_ * .85)), .8 * size, i + age * .1);
            }
            ring(c, 40, MAGMA, new V(0, .08, 0), V.UP, 3.2 * out(span(age, 8, 20)) + .1, 12, .12 * size, age * .04);
            if (age == 8) {
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, GLOW), new V(0, 1, 0));
                burst(c, Layer.IMPACT, ParticleKind.FLAME, new V(0, 1, 0), 40, .34); wave(c, Layer.IMPACT, ParticleKind.FLAME, new V(0, .2, 0), 28, .3);
                c.sound(Layer.IMPACT, "entity.blaze.death", .8f, 1.3f); c.sound(Layer.IMPACT, "item.totem.use", .5f, 1.2f);
            }
            if (age < 8) gather(c, Layer.WARNING, GLOW, new V(0, 1, 0), 2.4, 8, age, 7);
        }
    }
    /** Embers jumping from a corpse to the next targets. Ends are local positions. */
    static final class Spread implements Effect {
        private final List<V> ends;
        Spread(List<V> ends) { this.ends = List.copyOf(ends); }
        @Override public int duration() { return 12; }
        @Override public void frame(int age, Canvas c) {
            double t = out(span(age, 0, 10));
            for (int i = 0; i < ends.size(); i++) {
                V at = V.ZERO.lerp(ends.get(i), t).add(new V(0, Math.sin(Math.PI * t) * 1.3, 0));
                c.model(i, i % 2 == 0 ? MAGMA : CORE, at, .22, Quat.axis(new V(1, 1, 0), age * .6));
                c.point(Layer.OUTLINE, Paint.of(ParticleKind.FLAME), at);
            }
            if (age == 0) c.sound(Layer.BODY, "item.firecharge.use", .4f, 1.7f);
        }
    }
}
