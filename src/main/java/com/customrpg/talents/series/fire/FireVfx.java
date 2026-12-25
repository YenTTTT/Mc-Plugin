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

    /** A slender flame that leans along a direction. */
    private static void tongue(Canvas canvas, int slot, V root, V way, double tall, double wide, double turn) {
        if (tall > .05 && wide > .02) canvas.model(slot, FLAME, root.add(way.unit().mul(tall / 2)), new V(wide, tall, wide), Quat.stand(way.unit()).mul(Quat.axis(V.UP, turn)));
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
        private final double scale;
        Spark(Anchor anchor) { this(anchor, 1); }
        Spark(Anchor anchor, double scale) { super(anchor, 44, 3); this.scale = scale; }
        @Override public int sampleBudget() { return 120; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = scale * out(span(age, 0, 4)) * (1 - closing);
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
            if (age == 0) c.sound(Layer.IMPACT, "item.firecharge.use", .5f, scale < 1 ? 1.8f : 1.35f);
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
        /** When a wall that comes back turns, and when it is home. */
        static final int TURN = 13, HOME = 25;
        private final double range, half; private final Anchor home;
        /** @param home the place it returns to, or null when it burns out at its end */
        Wave(double range, double degrees, Anchor home) { this.range = range; half = Math.toRadians(degrees / 2); this.home = home; }
        /** How far from its owner the returning crest is. */
        static double front(int age, double range) { return range + (1.7 - range) * smooth(span(age, TURN, HOME)); }
        @Override public V offset() { return home == null ? V.ZERO : home.offset(); }
        @Override public int duration() { return home == null ? 20 : HOME + 7; }
        @Override public double extent() { return range + 4; }
        @Override public void frame(int age, Canvas c) {
            boolean back = home != null && age > TURN;
            double head = back ? front(age, range) : .8 + (range - .8) * out(span(age, 0, 12)), life = home == null ? 1 - in(span(age, 10, 20)) : 1 - in(span(age, HOME - 1, HOME + 7));
            // While it turns the wall draws itself up and falls over to the other side.
            double lean = home == null ? .55 : .55 - 1.35 * smooth(span(age, TURN - 3, TURN + 3)), rear = home == null ? 1 : (1 + .45 * swell(span(age, TURN - 3, TURN + 5))) * (1 - .72 * span(age, HOME - 7, HOME - 1));
            for (int i = 0; i < COLUMNS; i++) {
                double a = -half + half * 2 * i / (COLUMNS - 1), uneven = noise(c.seed(), i);
                double tall = (1.1 + .9 * uneven + .35 * Math.sin(age * .8 + i * 1.7)) * life * rear * out(span(age, 0, 3));
                V crest = VfxMath.polar(head - .5 * uneven, a, 0);
                // The crest: a leaning slab of molten rock with flames standing on it.
                c.model(i, i % 3 == 1 ? CORE : MAGMA, crest.add(new V(0, tall * .16, 0)), new V(head * half * 1.5 / COLUMNS + .12, tall * .42, .3), Quat.axis(V.UP, a).mul(Quat.axis(LEFT, lean)));
                flame(c, 20 + i, crest.add(new V(0, tall * .18, 0)), tall, a + age * .12);
                // What it leaves behind burns lower.
                if (i % 2 == 0) flame(c, 40 + i / 2, VfxMath.polar(back ? head + (range - head) * .4 : head * .62, a, 0), tall * .5, -a);
                if (age < 12 || back && age < HOME) {
                    c.point(Layer.OUTLINE, Paint.moving(ParticleKind.FLAME, VfxMath.polar(back ? -1 : 1, a, .25), .16), crest.add(new V(0, .3, 0)));
                    if ((age + i) % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.LAVA), crest);
                }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.blaze.shoot", .7f, .65f); c.sound(Layer.BODY, "item.firecharge.use", .6f, .7f); }
            if (age == 5) c.sound(Layer.BODY, "block.fire.ambient", .9f, .8f);
            if (home != null && age == TURN) { c.sound(Layer.IMPACT, "entity.breeze.inhale", .7f, .7f); c.sound(Layer.IMPACT, "entity.blaze.shoot", .6f, 1.1f); }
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

    /**
     * A small star that falls from the sky in front of the caster. The anchor is the place where it will land right now;
     * its phase becomes 1 at the impact.
     */
    static final class Star extends TrackedEffect {
        static final int FALL = 24, AFTER = 26;
        private static final V SKY = new V(4.5, 13, 8);
        private final double radius, size;
        private int landed = -1;
        Star(Anchor mark, double radius, double size) { super(mark, FALL + AFTER, 6); this.radius = radius; this.size = size; }
        @Override public double extent() { return 28; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (landed < 0 && anchor.phase == 1) landed = age;
            if (landed < 0) falling(age, closing, c); else crater(age - landed, closing, c);
        }
        private void falling(int age, double closing, Canvas c) {
            V low = new V(0, .05, 0);
            double open = out(span(age, 0, 6)) * (1 - closing), near = span(age, 0, FALL), t = in(near);
            // The outer ring is where it hurts; the inner one closes in and arrives together with the star.
            ring(c, 0, MAGMA, low, V.UP, radius * open + .02, 10, .1 * open, 0);
            ring(c, 10, CORE, low, V.UP, radius * (1 - near) * open + .15, 5, .09 * open, -age * .12);
            if (age % 3 == 0) circle(c, Layer.WARNING, Paint.dust(GLOW, 1.2f), low, V.UP, radius, 18, age * .1);
            V at = SKY.lerp(new V(0, .6 * size, 0), t), back = SKY.unit();
            double lump = 1.5 * size * (.55 + .45 * near) * open;
            Quat tumble = Quat.axis(new V(1, .3, .5), age * .28);
            c.model(20, CRUST, at, lump, tumble);
            c.model(21, MAGMA, at, lump * .98, tumble.mul(Quat.axis(new V(1, 1, 0), .8)));
            c.model(22, ASH, at.add(tumble.rotate(new V(.32, .2, 0).mul(lump))), lump * .6, tumble.mul(Quat.axis(new V(0, 1, 1), .6)));
            c.model(23, CORE, at.add(tumble.rotate(new V(-.3, -.22, .2).mul(lump))), lump * .55, tumble.mul(Quat.axis(new V(1, 0, 1), .9)));
            for (int i = 0; i < 4; i++) flame(c, 24 + i, at.add(back.mul(lump * (.5 + i * .55))).sub(new V(0, lump * .4, 0)), lump * (1.35 - i * .24), age * .5 + i);
            c.point(Layer.OUTLINE, Paint.of(ParticleKind.FLAME), at.add(back.mul(1.4 * size)).add(scatter(c.seed(), age).mul(.4)));
            c.point(Layer.BODY, Paint.of(ParticleKind.LARGE_SMOKE), at.add(back.mul(2.6 * size)));
            if (age == 0) { c.sound(Layer.WARNING, "entity.blaze.shoot", .5f, .5f); c.sound(Layer.WARNING, "block.respawn_anchor.charge", .4f, .7f); }
            if (age == 8) c.sound(Layer.WARNING, "item.firecharge.use", .6f, .55f);
        }
        private void crater(int t, double closing, Canvas c) {
            double gone = Math.max(closing, in(span(t, 14, AFTER - 1)));
            V low = new V(0, .04, 0);
            blast(c, 0, 9, new V(0, .7, 0), radius * .55 * size, t / 15.0, CORE, ORANGE, RED, CRUST);
            // Broken ground: slabs thrown up around a glowing floor, leaning away from the blow.
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + .3 * jitter(c.seed(), i);
                column(c, 10 + i, i % 2 == 0 ? CRUST : ASH, VfxMath.polar(radius * .45, a, -.15), VfxMath.polar(1, a, .9), (.8 + .7 * noise(c.seed(), i)) * size * pop(span(t, 0, 5)) * (1 - gone), .45, i);
            }
            if (gone < .97) c.model(16, MAGMA, low, new V(radius * .8, .05, radius * .8).mul(1 - gone), Quat.axis(V.UP, .5));
            for (int i = 0; i < 3; i++) tongue(c, 17 + i, VfxMath.polar(radius * .16, i * 2.1, 0), VfxMath.polar(.35, i * 2.1, 1), 2.6 * size * out(span(t, 0, 5)) * (1 - span(t, 6, 22)), .9 * size * (1 - gone), i);
            if (t < 9) ring(c, 20, CORE, new V(0, .15, 0), V.UP, radius * (.35 + .75 * out(span(t, 0, 8))), 8, .2 * (1 - span(t, 2, 9)) + .01, .2);
            debris(c, 30, CRUST, 5, low, .22, .45, t, .28 * (1 - span(t, 12, 20)) + .01);
            if (t == 0) {
                burst(c, Layer.IMPACT, ParticleKind.FLAME, new V(0, .5, 0), 26, .3); burst(c, Layer.BODY, ParticleKind.LAVA, low, 6, .2);
                wave(c, Layer.OUTLINE, ParticleKind.CLOUD, low, 14, .22);
                c.sound(Layer.IMPACT, "entity.generic.explode", .75f, .8f); c.sound(Layer.IMPACT, "block.deepslate.break", .8f, .5f);
            }
        }
    }

    /** Footprints of fire along a path, lighting up one after the other. */
    static final class Trail implements Effect {
        /** Between two prints that go off, and how long each of them shows it. */
        static final int GAP = 2;
        private static final int BLAST = 10;
        private final List<V> steps; private final int life; private final Anchor prints;
        private int lit = -1;
        /** @param prints phase 1 sets them off, the first one first */
        Trail(List<V> steps, int life, Anchor prints) { this.steps = List.copyOf(steps); this.life = life; this.prints = prints; }
        @Override public int duration() { return life + GAP * steps.size() + BLAST; }
        @Override public boolean done(int age) { return lit < 0 ? age >= life : age - lit > GAP * steps.size() + BLAST; }
        @Override public void frame(int age, Canvas c) {
            if (lit < 0 && prints.phase == 1) lit = age;
            for (int i = 0; i < steps.size(); i++) {
                if (lit >= 0 && age - lit >= i * GAP) { goOff(c, i, age - lit - i * GAP); continue; }
                double lit = out(span(age, i, i + 4)) * (1 - in(span(age, life - 14 + i, life)));
                // Broad and no higher than a knee: whoever has run past looks back over them.
                double wide = .95 * lit, tall = (.56 + .14 * Math.sin(age * .5 + i)) * lit;
                if (lit > .04) c.model(i, FLAME, steps.get(i).add(new V(0, tall / 2, 0)), new V(wide, tall, wide), Quat.axis(V.UP, i * 1.3 + age * .04));
                if (lit > .05 && i % 2 == 0) c.model(30 + i, MAGMA, steps.get(i).add(new V(0, .02, 0)), new V(.6 * lit, .05, .6 * lit), Quat.axis(V.UP, i));
                if (age == i) c.point(Layer.OUTLINE, Paint.of(ParticleKind.LAVA), steps.get(i));
            }
        }
        /** The ground under a print bursts: two slabs fold up and a jet of fire stands between them. */
        private void goOff(Canvas c, int i, int t) {
            if (t >= BLAST) return;
            V at = steps.get(i);
            // The runner mostly stands at the last print still, so the fire stays below their eyes there.
            int before = steps.size() - 1 - i;
            double up = out(span(t, 0, 4)), left = 1 - in(span(t, 3, BLAST)), high = before == 0 ? .42 : before == 1 ? .7 : 1;
            column(c, 60 + i * 5, CORE, at, V.UP, 1.5 * high * up * left, .26 * left, t * .4 + i);
            tongue(c, 61 + i * 5, at, V.UP, 2.7 * high * up * left, .95 * left, i + t * .15);
            for (int side = -1; side <= 1; side += 2) {
                double open = 1.15 * up;
                V hinge = at.add(new V(side * .3, 0, 0)), slab = new V(side * Math.sin(open), Math.cos(open), 0);
                c.model((side < 0 ? 62 : 63) + i * 5, CRUST, hinge.add(slab.mul(.4)), new V(.18, .8, .9).mul(left), Quat.stand(slab));
            }
            c.model(64 + i * 5, MAGMA, at.add(new V(0, .03, 0)), new V(1.5 * up * left + .01, .05, 1.1 * left), Quat.axis(V.UP, i));
            if (t == 0) {
                burst(c, Layer.IMPACT, ParticleKind.FLAME, at.add(new V(0, .3, 0)), 9, .15); c.point(Layer.BODY, Paint.of(ParticleKind.LAVA), at);
                c.soundAt(Layer.IMPACT, at, "entity.generic.explode", .4f, 1.1f + .09f * i); c.soundAt(Layer.BODY, at, "item.firecharge.use", .35f, .9f + .08f * i);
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

    /** Burning plates circling the caster below the chest, so the flames stay under their owner's crosshair. The anchor's value is the number still there; phase counts blows taken. */
    static final class Armor extends TrackedEffect {
        private int seen, flare = -100;
        Armor(Anchor anchor, int ticks) { super(anchor, ticks + 6, 6); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; flare = age; }
            double hit = Math.max(0, 1 - (age - flare) / 7.0), reach = 1.15 + .35 * hit + 1.2 * closing;
            int plates = (int) Math.round(anchor.value);
            for (int i = 0; i < plates; i++) {
                double a = age * .16 + i * Math.PI * 2 / plates, up = .62 + Math.sin(age * .12 + i * 1.6) * .12, grow = pop(span(age, i * 2, i * 2 + 7)) * (1 - closing);
                if (grow <= .02) continue;
                V at = VfxMath.polar(reach, a, up), out = VfxMath.polar(1, a, 0);
                Quat face = Quat.look(out, V.UP);
                c.model(i * 3, CRUST, at, new V(.52 * grow, .72 * grow, .1), face);
                c.model(i * 3 + 1, hit > .3 ? CORE : MAGMA, at.sub(out.mul(.05)), new V(.38 * grow, .54 * grow, .1), face);
                flame(c, i * 3 + 2, at.add(new V(0, .32 * grow, 0)), .26 * grow, a);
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

    // ---- the burning heart

    /** What a burning heart leaves behind: glowing footprints, and enemies going off. The combat clock writes, two effects read. */
    static final class Blaze {
        static final class Flare {
            V at; final double height; final int time; final List<V> leaps = new ArrayList<>();
            private int born = -1;
            Flare(V at, double height, int time) { this.at = at; this.height = height; this.time = time; }
        }
        private static final class Step { final V at, way; final int side; int born = -1; Step(V at, V way, int side) { this.at = at; this.way = way; this.side = side; } }
        private static final int STEPS = 8;
        private final Deque<Step> steps = new ArrayDeque<>();
        private final List<Flare> flares = new ArrayList<>();
        private V last;
        private int count;
        /** Tells where the feet are; every stride leaves a print. */
        void walk(V feet) {
            if (last == null) { last = feet; return; }
            V way = feet.sub(last);
            if (way.length() < .75) return;
            if (steps.size() == STEPS) steps.removeFirst();
            steps.addLast(new Step(feet, new V(way.x(), 0, way.z()), count++));
            last = feet;
        }
        /** @param time how often this enemy has gone off, 1 for the first */
        Flare flare(V at, double height, int time) { Flare made = new Flare(at, height, time); flares.add(made); return made; }
    }
    /** Two lobes and a point, beating. 3 slots. */
    private static void heart(Canvas c, int slot, V at, double size, double turn, Quat face) {
        if (size < .03) return;
        Quat tilt = face.mul(Quat.axis(V.UP, turn)), corner = tilt.mul(Quat.axis(V.FORWARD, Math.PI / 4));
        c.model(slot, CORE, at, new V(size, size, size * .62), corner);
        for (int side = -1; side <= 1; side += 2) c.model(slot + (side < 0 ? 1 : 2), MAGMA, at.add(tilt.rotate(new V(side * size * .38, size * .38, 0))), new V(size * .74, size * .74, size * .58), corner);
    }
    /** Embers rush into the chest, then the fire breaks out of the back. */
    static final class Awake extends TrackedEffect {
        private static final int SNAP = FireSeries.WAKE;
        private static final V CHEST = new V(0, 1.1, 0);
        Awake(Anchor body) { super(body, 32, 2); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (age < SNAP) {
                double pull = in(age / (double) SNAP);
                for (int i = 0; i < 10; i++) {
                    V from = VfxMath.polar(2.6, i * Math.PI / 5 + pull * 2.2, .1 + 1.9 * noise(c.seed(), i));
                    c.model(i, i % 2 == 0 ? MAGMA : CORE, from.lerp(CHEST, pull), .24 * (1 - .4 * pull), Quat.axis(new V(1, 1, 0), age * .5 + i));
                }
                circle(c, Layer.WARNING, Paint.fade(GLOW, DEEP, 1.2f), new V(0, .1, 0), V.UP, 2.6 * (1 - pull) + .3, 16, age * .3);
                if (age == 0) { c.sound(Layer.WARNING, "entity.warden.heartbeat", 1f, 1f); c.sound(Layer.WARNING, "block.respawn_anchor.charge", .6f, .8f); }
                if (age == 6) c.sound(Layer.WARNING, "entity.warden.heartbeat", 1f, 1.4f);
                return;
            }
            int t = age - SNAP;
            double grow = out(span(t, 0, 7)), fade = (1 - in(span(t, 5, 20))) * (1 - closing);
            // Behind the caster a fan of flame as high as a house; around the feet a low ring that runs away.
            for (int i = 0; i < 9; i++) {
                double a = (i - 4) * .33, tall = (3.6 - Math.abs(i - 4) * .3) * grow * fade;
                V root = new V(Math.sin(a) * .5, 1.1, -.55), way = new V(Math.sin(a), Math.cos(a), -.25);
                column(c, i, i % 2 == 0 ? CORE : ORANGE, root, way, tall * .55, .16 * fade, i);
                tongue(c, 10 + i, root, way, tall * 1.1, .62 * fade, i + age * .1);
            }
            if (t < 12) ring(c, 20, MAGMA, new V(0, .1, 0), V.UP, .8 + 3.4 * grow, 12, .22 * (1 - span(t, 3, 12)) + .01, .1);
            debris(c, 34, CRUST, 8, new V(0, .5, 0), .26, .26, t, .24 * (1 - span(t, 12, 20)) + .01);
            if (t == 0) {
                c.shake(8);
                burst(c, Layer.IMPACT, ParticleKind.FLAME, new V(0, 1.1, -.4), 40, .32); wave(c, Layer.IMPACT, ParticleKind.FLAME, new V(0, .15, 0), 26, .3);
                c.sound(Layer.IMPACT, "entity.blaze.shoot", 1f, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .6f, .7f); c.sound(Layer.IMPACT, "item.firecharge.use", .8f, .5f);
            }
        }
    }
    /**
     * The state itself: a beating core in the chest, a fan of tongues behind the back, burning hands, prints on the ground.
     * Everything is behind or below the eyes of the caster, who sees only two small flames at the edges. Phase 1 means the heart was thrown;
     * the value, 0 to 1, hides the core while its owner looks down at it.
     */
    static final class Heart extends TrackedEffect {
        private static final int TONGUES = 7, TAIL = 18, GLOWS = 40;
        private final Blaze blaze;
        Heart(Anchor body, Blaze blaze, int ticks) { super(body, ticks + TAIL, TAIL); this.blaze = blaze; }
        @Override public double extent() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double wake = pop(span(age, FireSeries.WAKE - 2, FireSeries.WAKE + 8)), pulse = Math.max(0, 1 - age % 14 / 5.0);
            boolean thrown = anchor.phase == 1;
            if (!thrown) heart(c, 0, new V(0, 1.1, .18), (.3 + .07 * pulse) * wake * (1 - in(closing)) * (1 - anchor.value), 0, Quat.IDENTITY);
            for (int i = 0; i < TONGUES; i++) {
                // One tongue after the other goes out, the outer ones first.
                int rank = Math.abs(i - TONGUES / 2);
                double left = 1 - span(closing, (3 - rank) * .18, .4 + (3 - rank) * .18), a = (i - TONGUES / 2) * .42 + .05 * Math.sin(age * .23 + i);
                double tall = (1.25 - rank * .17 + .16 * Math.sin(age * .37 + i * 1.9) + .18 * pulse) * wake * left;
                if (tall < .05) continue;
                V root = new V(Math.sin(a) * .34, 1.12 + Math.cos(a) * .2, -.42), way = new V(Math.sin(a), Math.cos(a), -.35).unit();
                column(c, 5 + i, i % 2 == 0 ? CORE : ORANGE, root, way, tall * .42, .09, age * .05 + i);
                tongue(c, 14 + i, root, way, tall, .3, i + age * .06);
            }
            for (int side = -1; side <= 1; side += 2) flame(c, side < 0 ? 22 : 23, new V(side * .46, .62, .18), (.28 + .05 * Math.sin(age * .6 + side)) * wake * (1 - closing), age * .15);
            Frame here = Frame.facing(anchor.at(), anchor.direction(), 0);
            int slot = 24;
            for (Blaze.Step step : blaze.steps) {
                if (step.born < 0) step.born = age;
                int old = age - step.born, own = slot + step.side % Blaze.STEPS * 2;
                double glow = out(span(old, 0, 3)) * (1 - in(span(old, 12, GLOWS))) * (1 - closing);
                if (glow < .04) continue;
                V way = here.local(anchor.at().add(step.way)).unit(), at = here.local(step.at).add(new V(way.z(), 0, -way.x()).mul(step.side % 2 == 0 ? .16 : -.16));
                c.model(own, MAGMA, at.add(new V(0, .02, 0)), new V(.24 * glow, .04, .46 * glow), Quat.look(way));
                if (old < 16) flame(c, own + 1, at, .42 * (1 - old / 16.0), step.side);
            }
            if (closing == 0) {
                if (age > FireSeries.WAKE) for (int side = -1; side <= 1; side += 2) if ((age + side) % 4 == 0) c.point(Layer.OUTLINE, Paint.of(ParticleKind.SMALL_FLAME), new V(side * 1.05, 1.25 + .3 * noise(c.seed(), age), .8));
                if (age % 14 == 0 && age > FireSeries.WAKE) c.sound(Layer.DECORATION, "entity.warden.heartbeat", .45f, 1.5f);
                if (age % 40 == 20) c.sound(Layer.DECORATION, "block.fire.ambient", .6f, .9f);
            } else {
                // One breath of smoke.
                if (closing < .5) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.LARGE_SMOKE, new V(.15 * jitter(c.seed(), age * 3 + i), .35, 1), .09), new V(0, 1.45, .55));
                if (closing < .1) c.sound(Layer.IMPACT, "block.fire.extinguish", .7f, .7f);
            }
        }
    }
    /** Enemies that go off by themselves: their embers sink in, then fire stands out of them and throws sparks to the next. */
    static final class Flares extends TrackedEffect {
        static final int FUSE = 6, BLOOM = 14;
        private static final int EACH = 8, PLACES = 8;
        private final Blaze blaze;
        private final Blaze.Flare[] places = new Blaze.Flare[PLACES];
        Flares(Anchor field, Blaze blaze, int ticks) { super(field, ticks + FUSE + BLOOM + 4, 3); this.blaze = blaze; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return EACH * PLACES; }
        @Override protected void draw(int age, double closing, Canvas c) {
            Frame here = Frame.facing(anchor.at(), anchor.direction(), 0);
            blaze.flares.removeIf(flare -> flare.born >= 0 && age - flare.born >= FUSE + BLOOM);
            for (int i = 0; i < PLACES; i++) if (places[i] != null && !blaze.flares.contains(places[i])) places[i] = null;
            for (Blaze.Flare flare : blaze.flares) {
                if (flare.born < 0) { flare.born = age; for (int i = 0; i < PLACES; i++) if (places[i] == null) { places[i] = flare; break; } }
                V feet = here.local(flare.at);
                if (feet.length() > 26) continue;
                int place = Arrays.asList(places).indexOf(flare);
                if (place >= 0) flare(c, place * EACH, flare, feet, here, age - flare.born, 1 - closing);
                sparks(c, flare, feet, age - flare.born);
            }
        }
        private static void flare(Canvas c, int slot, Blaze.Flare flare, V feet, Frame here, int age, double left) {
            V chest = feet.add(new V(0, flare.height * .5, 0));
            if (age < FUSE) {
                double pull = in(age / (double) FUSE);
                for (int i = 0; i < 5; i++) c.model(slot + i, i % 2 == 0 ? CORE : MAGMA, feet.add(VfxMath.polar(.95, i * Math.PI * .4 + age * .5, flare.height * (.15 + .17 * i))).lerp(chest, pull), (.2 + .12 * pull) * left, Quat.axis(new V(1, 1, 0), age));
                return;
            }
            int t = age - FUSE;
            double grow = out(span(t, 0, 4)), fade = (1 - in(span(t, 3, BLOOM))) * left, tall = flare.height * (1.25 + .14 * flare.time) * grow;
            // A tongue straight up and three petals that lean out: a flower of fire, higher every time.
            column(c, slot, CORE, feet, V.UP, tall * .8 * fade, .22 * fade, t * .3);
            tongue(c, slot + 1, feet, V.UP, tall * 1.3 * fade, .75 * fade, t * .15);
            for (int i = 0; i < 3; i++) {
                V way = VfxMath.polar(1, i * Math.PI * 2 / 3 + flare.time, 0);
                tongue(c, slot + 2 + i, feet.add(way.mul(.2)).add(new V(0, flare.height * .3, 0)), way.add(new V(0, 1.7 - .9 * grow, 0)), tall * .85 * fade, .55 * fade, i + t * .1);
            }
            for (int i = 0; i < Math.min(3, flare.leaps.size()); i++) {
                double way = (t + 1) / (double) (FireSeries.LEAP + 1);
                if (way > 1) break;
                V at = chest.lerp(here.local(flare.leaps.get(i)), way).add(new V(0, .9 * Math.sin(Math.PI * way), 0));
                c.model(slot + 5 + i, i % 2 == 0 ? CORE : MAGMA, at, .24, Quat.axis(new V(1, 1, 0), age * .7));
                c.point(Layer.OUTLINE, Paint.of(ParticleKind.FLAME), at);
            }
        }
        private static void sparks(Canvas c, Blaze.Flare flare, V feet, int age) {
            if (age == 0) c.soundAt(Layer.WARNING, feet, "block.respawn_anchor.charge", .35f, 1.7f);
            if (age != FUSE) return;
            V chest = feet.add(new V(0, flare.height * .5, 0));
            burst(c, Layer.IMPACT, ParticleKind.FLAME, chest, 16, .2); burst(c, Layer.BODY, ParticleKind.LAVA, chest, 3, .1);
            c.soundAt(Layer.IMPACT, chest, "entity.generic.explode", .5f, .9f + .12f * flare.time); c.soundAt(Layer.IMPACT, chest, "entity.blaze.shoot", .45f, .8f + .1f * flare.time);
        }
    }
    /** The heart on its way, trailing what is left of its fire. */
    static final class Thrown extends TrackedEffect {
        Thrown(Anchor anchor) { super(anchor, 26, 2); }
        @Override public int sampleBudget() { return 120; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = (.55 + .12 * Math.sin(age * 1.6)) * (1 - closing);
            heart(c, 0, V.ZERO, size, age * .5, Quat.IDENTITY);
            for (int i = 0; i < 4; i++) if (age > i) flame(c, 4 + i, new V(0, -.35, -.35 - i * .42), (1 - i * .2) * (1 - closing), age * .4 + i);
            c.point(Layer.OUTLINE, Paint.of(ParticleKind.FLAME), new V(0, 0, -.6)); c.point(Layer.BODY, Paint.of(ParticleKind.LARGE_SMOKE), new V(0, 0, -1.6));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.blaze.shoot", .9f, .7f); c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1f, 2f); }
        }
    }
    /** The heart breaks: two halves fly apart while everything it held goes up at once. */
    static final class Shatter implements Effect {
        private final double radius;
        Shatter(double radius) { this.radius = radius; }
        @Override public int duration() { return 34; }
        @Override public void frame(int age, Canvas c) {
            V middle = new V(0, 1, 0);
            double grow = out(span(age, 0, 8)), fade = 1 - in(span(age, 10, 32));
            blast(c, 0, 13, middle, radius * .75, age / 24.0, CORE, CORE, ORANGE, RED, CRUST);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4 + .25 * jitter(c.seed(), i), tall = (2.6 + 1.6 * noise(c.seed(), i + 5)) * grow * (1 - in(span(age, 6, 22)));
                column(c, 14 + i, i % 2 == 0 ? CORE : ORANGE, VfxMath.polar(.4, a, .4), VfxMath.polar(1, a, .75 + .6 * noise(c.seed(), i)), tall, .3 * fade, i);
            }
            if (age < 12) ring(c, 24, MAGMA, new V(0, .12, 0), V.UP, .5 + (radius - .5) * grow, 12, .3 * (1 - span(age, 3, 12)) + .01, .1);
            for (int i = 0; i < 5; i++) flame(c, 38 + i, VfxMath.polar(radius * .55, i * 1.26 + .4, 0), 1.1 * out(span(age, 3, 9)) * fade, i + age * .06);
            debris(c, 44, MAGMA, 4, middle, .28, .42, age, .34 * (1 - span(age, 14, 24)) + .01);
            if (age == 0) {
                c.shake(12);
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, GLOW), middle);
                burst(c, Layer.IMPACT, ParticleKind.FLAME, middle, 46, .4); wave(c, Layer.OUTLINE, ParticleKind.FLAME, new V(0, .15, 0), 24, .28); burst(c, Layer.BODY, ParticleKind.LARGE_SMOKE, middle, 10, .12);
                c.sound(Layer.IMPACT, "entity.generic.explode", 1f, .6f); c.sound(Layer.IMPACT, "entity.blaze.death", .7f, .6f); c.sound(Layer.IMPACT, "block.glass.break", .6f, .6f);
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
