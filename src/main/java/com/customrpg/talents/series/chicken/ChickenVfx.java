package com.customrpg.talents.series.chicken;

import com.customrpg.talents.series.chicken.Poultry.Pose;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.chicken.Poultry.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Serious martial arts, performed by poultry. Weight, pauses and panic come from the poses; particles only season it. */
final class ChickenVfx {
    private ChickenVfx() {}
    static final double TAU = Math.PI * 2;
    static final Look FEATHER = Look.item("feather"), FOAM = Look.block("white_concrete"), CRACKED = Look.block("brown_concrete");

    // ---- tools

    static Quat face(double yaw) { return Quat.axis(V.UP, yaw); }
    /** A value that passes through pairs of tick and value and eases between them. */
    static double key(double t, double... k) {
        if (t <= k[0]) return k[1];
        for (int i = 2; i < k.length; i += 2) if (t <= k[i]) return k[i - 1] + (k[i + 1] - k[i - 1]) * smooth(span(t, k[i - 2], k[i]));
        return k[k.length - 1];
    }
    /** The height of a jump between two ticks, 0 outside of it. */
    static double jump(double t, double from, double to, double height) { double u = span(t, from, to); return 4 * height * u * (1 - u); }
    /** Where a body must stand to turn around its own middle. */
    static V about(V middle, Quat turn, double half) { return middle.sub(turn.rotate(new V(0, half, 0))); }

    /** One slot each. Feathers thrown from a point swing down, lie on the floor for a moment and are gone after 34 ticks. */
    static void feathers(Canvas c, int slot, int count, V from, double spread, double lift, double t, double size, double floor) {
        if (t < 0 || t >= 34) return;
        long seed = c.seed() ^ slot * 53L;
        double left = out(span(t, -1, 2)) * (1 - in(span(t, 24, 34)));
        for (int i = 0; i < count; i++) {
            double a = noise(seed, i * 4) * TAU, far = spread * (.3 + .7 * noise(seed, i * 4 + 1)) * out(span(t, 0, 13)), phase = noise(seed, i * 4 + 2) * 6;
            double y = from.y() + lift * (.35 + .65 * noise(seed, i * 4 + 3)) * out(span(t, 0, 7)) - .05 * Math.max(0, t - 5);
            boolean lying = y <= floor;
            double sway = lying ? 0 : Math.sin(t * .3 + phase) * span(t, 3, 9);
            V at = new V(from.x(), Math.max(floor, y) + .02, from.z()).add(VfxMath.polar(far, a, 0)).add(VfxMath.polar(sway * .25, a + 1.57, 0));
            c.model(slot + i, FEATHER, at, size * left, face(a + phase).mul(Quat.axis(SIDE, lying ? -1.5 : -.35)).mul(Quat.axis(V.FORWARD, sway * .9 + phase)));
        }
    }
    /** 4 slots. The star of a comic-book blow, seen from the caster: it snaps open and is gone after 6 ticks. */
    static void pow(Canvas c, int slot, V at, double size, double t) {
        if (t < 0 || t >= 6) return;
        double s = size * (t < 2 ? .75 + .25 * t : 1 - in(span(t, 2, 6)));
        for (int i = 0; i < 3; i++) c.model(slot + i, YOLK, at.add(new V(0, 0, i * .02)), new V(s * (2.1 - i % 2 * .5), s * .15, .06), Quat.axis(V.FORWARD, .3 + i * Math.PI / 3 + t * .06));
        c.model(slot + 3, FOAM, at.add(new V(0, 0, -.05)), new V(s * .58, s * .58, .06), Quat.axis(V.FORWARD, .55 - t * .08));
    }
    /** Dust kicked up along the ground. */
    static void dust(Canvas c, V at, int count, double speed) {
        for (int i = 0; i < count; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, VfxMath.polar(1, TAU * (i + noise(c.seed(), i)) / count, .12), speed), at.add(new V(0, .12, 0)));
    }
    /** Cheap feathers: pale leaves that sail down by themselves. */
    static void fluff(Canvas c, V at, int count, double speed) { for (int i = 0; i < count; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.PALE_LEAF, scatter(c.seed() + count, i), speed), at); }

    /** 6 slots. A fried egg: a ragged white whose edges hang, and a yolk that trembles. The hang is how far the edges sink. */
    private static void fried(Canvas c, int slot, V at, double size, double wobble, double turn, double hang) {
        for (int i = 0; i < 3; i++) {
            double a = turn + i * 1.15;
            c.model(slot + i, FOAM, at.add(VfxMath.polar(.08 * size, a * 2, -i * .012)), new V(size * (1 - i * .1), .07, size * (.58 + i * .08)), face(a).mul(Quat.axis(V.FORWARD, (i - 1) * hang)).mul(Quat.axis(SIDE, (i % 2 == 0 ? .6 : -.6) * hang)));
        }
        double wide = size * .4 * (1 + wobble), tall = size * .2 * (1 - wobble);
        c.model(slot + 3, YOLK, at.add(new V(0, tall * .4, 0)), new V(wide, tall, wide), face(turn));
        c.model(slot + 4, YOLK, at.add(new V(0, tall * .42, 0)), new V(wide, tall * .98, wide), face(turn + Math.PI / 4));
        c.model(slot + 5, YOLK, at.add(new V(0, tall * .75, 0)), new V(wide * .7, tall, wide * .7), face(turn + .4));
    }
    private static double wobble(double t) { return t < 0 ? 0 : Math.sin(t * .95) * .3 * Math.exp(-t * .13); }

    // ---- signs on targets

    /** A fried egg on the head. It slaps down, trembles, and shrivels when its time is up. */
    static void hat(Canvas c, MarkField.Spot spot, int age) {
        double s = Math.clamp(spot.width * 1.5, .7, 2.6) * pop(span(spot.since, -2, 4)) * (.2 + .8 * smooth(span(spot.left, 0, .1))), turn = noise(spot.seed, 0) * TAU;
        V top = new V(0, spot.height + .05, 0);
        fried(c, 0, top, s, wobble(spot.since), turn, .2);
        // Two tongues of it run down the sides, a little longer every second.
        double run = .5 + .5 * (1 - spot.left);
        for (int i = 0; i < 2; i++) c.model(6 + i, FOAM, top.add(VfxMath.polar(s * .42, turn + i * 2.3, -.2 * s * run)), new V(.22 * s, .42 * s * run, .07), face(turn + i * 2.3));
    }
    /** Three little chicks chase each other around a dazed head. */
    static void dizzy(Canvas c, MarkField.Spot spot, int age) {
        double s = .27 * Math.min(out(span(spot.since, -1, 4)), smooth(span(spot.left, 0, .2))), far = spot.width * .5 + .26;
        for (int i = 0; i < 3; i++) {
            double a = age * .3 + i * TAU / 3;
            Quat turn = face(a + Math.PI / 2);
            V at = VfxMath.polar(far, a, spot.height + .3 + Math.abs(Math.sin(age * .45 + i)) * .12);
            c.model(i * 2, DOWN, at, s, turn);
            c.model(i * 2 + 1, BEAK, at.add(turn.rotate(new V(0, 0, s * .6))), new V(s * .4, s * .25, s * .35), turn);
        }
    }
    /** Feathers fly where the flock is pecking. */
    static void ruffle(Canvas c, MarkField.Spot spot, int age) {
        for (int i = 0; i < 3; i++) {
            int clock = age + i * 7 + (int) (spot.seed & 15), t = clock % 21;
            long seed = spot.seed + clock / 21;
            // Not drawn for one tick, so that the next feather does not slide back from where the last one fell.
            if (t == 0) continue;
            double a = noise(seed, i) * TAU;
            V at = VfxMath.polar(spot.width * .5 + .1 + .45 * out(t / 21.0), a, spot.height * (.25 + .4 * noise(seed, i + 5)) + .4 * out(span(t, 0, 7)) - .04 * Math.max(0, t - 6));
            c.model(i, FEATHER, at, .36 * (1 - in(span(t, 14, 21))), face(a + t * .12).mul(Quat.axis(V.FORWARD, Math.sin(t * .4 + i) * .9)));
        }
        if (age % 10 == 0) c.sound(Layer.DECORATION, "entity.chicken.step", .25f, 1.5f);
    }

    // ---- birds joining

    /** An egg drops out of a pocket, trembles and opens; the real chick stands in it. */
    static final class Hatch implements Effect {
        private static final int CRACK = 6;
        @Override public int duration() { return 24; }
        @Override public void frame(int age, Canvas c) {
            double size = .52;
            if (age < CRACK) {
                double shake = Math.sin(age * 2.2) * .22 * span(age, 1, 4);
                egg(c, 0, SHELL, new V(0, jump(age, -3, 2, .7), 0), Quat.axis(V.FORWARD, shake), size * out(span(age, -1, 2)), age == 2 ? .25 : 0);
            } else {
                double t = age - CRACK, left = 1 - in(span(age, 15, 24));
                shell(c, 10, SHELL, V.ZERO, face(.4), size * left, false);
                Quat spin = face(.4).mul(Quat.axis(SIDE, -t * .5));
                shell(c, 14, SHELL, about(new V(t * .05, .42 + .2 * t - .022 * t * t, -t * .06), spin, .2), spin, size * left, true);
                feathers(c, 20, 3, new V(0, .4, 0), .7, .6, t, .34, .03);
            }
            if (age == 0) c.sound(Layer.BODY, "entity.chicken.egg", .4f, 1.4f);
            if (age == CRACK) { c.sound(Layer.IMPACT, "entity.turtle.egg_hatch", .45f, 1.5f); c.sound(Layer.BODY, "entity.chicken.ambient", .4f, 1.9f); }
        }
    }
    /** A well-fed chick turns into a hen. */
    static final class Grow implements Effect {
        @Override public int duration() { return 24; }
        @Override public void frame(int age, Canvas c) {
            // Low, for it often happens right before the farmer's feet.
            feathers(c, 0, 6, new V(0, .4, 0), .9, .3, age, .36, .03);
            if (age == 0) {
                for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.POOF, VfxMath.polar(1, TAU * i / 10, .3), .09), new V(0, .35, 0));
                c.sound(Layer.IMPACT, "block.wool.place", .5f, 1.3f); c.sound(Layer.BODY, "entity.chicken.ambient", .5f, .85f);
            }
            if (age < 12 && age % 4 == 0) c.point(Layer.OUTLINE, Paint.of(ParticleKind.NOTE), new V(0, 1 + age * .04, 0));
        }
    }

    /** What is left of a crowd of birds: feathers that take their time. */
    static final class Plumes implements Effect {
        private final int count; private final double spread, lift;
        Plumes(int count, double spread, double lift) { this.count = count; this.spread = spread; this.lift = lift; }
        @Override public int duration() { return 34; }
        @Override public void frame(int age, Canvas c) { feathers(c, 0, count, new V(0, .6, 0), spread, lift, age, .75, .03); }
    }

    // ---- throwing an egg

    /** A raw egg tumbles through the air. Every third one is already alive and does not like flying. */
    static final class Toss extends TrackedEffect {
        static final double SPEED = .95, GRAVITY = .05;
        private final boolean lively, rotten;
        Toss(Anchor anchor, boolean lively, boolean rotten) { super(anchor, 54, 2); this.lively = lively; this.rotten = rotten; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = (lively ? .66 : .5) * out(span(age, -1, 3)), wobble = Math.sin(age * 1.25) * .16;
            if (lively) {
                Quat sway = Quat.axis(V.FORWARD, Math.sin(age * .8) * .3);
                V foot = about(V.ZERO, sway, .47 * size);
                Joint body = new Joint(foot, sway, new V(size, size, size));
                egg(c, 0, SHELL, foot, sway, size, wobble * .5);
                body.part(c, 5, DOWN, 0, 1.08, 0, .52, .46, .48); body.part(c, 6, BLACK, 0, 1.14, .1, .55, .1, .1); body.part(c, 7, BEAK, 0, 1.02, .3, .2, .12 + .08 * Math.abs(wobble) * 6, .18);
                for (int side = -1; side <= 1; side += 2) {
                    Joint leg = body.bend(new V(side * .16, .1, 0), Quat.axis(SIDE, Math.sin(age * 1.5 + side) * 1.1));
                    leg.part(c, 9 + side, BEAK, 0, -.16, .04, .1, .34, .12);
                    body.bend(new V(side * .4, .75, 0), Quat.axis(V.FORWARD, side * (1.2 + Math.sin(age * 2) * .7))).part(c, 12 + side, HONEY, 0, -.16, 0, .1, .34, .26);
                }
            } else {
                Quat tumble = Quat.axis(SIDE, age * .6).mul(Quat.axis(V.FORWARD, .4));
                egg(c, 0, rotten ? GamesVfx.Stench.ROT : SHELL, about(V.ZERO, tumble, .47 * size), tumble, size, wobble);
                // It has flies already.
                if (rotten) for (int i = 0; i < 2; i++) { c.model(5 + i, BLACK, VfxMath.polar(.42, age * .9 + i * 3, .2 * Math.sin(age + i * 2)), .07, Quat.IDENTITY); c.point(Layer.BODY, Paint.dust(0x9DB53C, 1.4f), new V(0, .05, -.3 * i)); }
            }
            if (age % 2 == 1) c.point(Layer.BODY, Paint.of(ParticleKind.WHITE_ASH), new V(0, 0, -.5));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.egg.throw", .6f, 1.1f); if (lively) c.sound(Layer.BODY, "entity.chicken.hurt", .5f, 1.9f); }
        }
    }
    /** The egg bursts: on somebody's head, or flat on the floor where it starts to fry. */
    static final class Splat implements Effect {
        private final boolean floor, lively;
        Splat(boolean floor, boolean lively) { this.floor = floor; this.lively = lively; }
        @Override public int duration() { return floor ? 36 : 16; }
        @Override public void frame(int age, Canvas c) {
            double gone = 1 - in(span(age, 8, 15));
            if (age < 15) {
                debris(c, 0, FOAM, 6, V.ZERO, .15, .24, age, .2 * gone + .01);
                debris(c, 6, YOLK, 4, V.ZERO, .11, .3, age, .18 * gone + .01);
                debris(c, 10, SHELL, 5, V.ZERO, .19, .2, age, .16 * gone + .01);
            }
            if (!floor) pow(c, 16, new V(0, .1, -.45), .62, age);
            else {
                fried(c, 20, new V(0, .05, 0), 1.2 * pop(span(age, -1, 4)) * (1 - in(span(age, 26, 36))), wobble(age), .4, 0);
                if (age % 6 == 2 && age < 26) c.point(Layer.DECORATION, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .03), new V(jitter(c.seed(), age) * .4, .15, jitter(c.seed(), age + 1) * .4));
            }
            if (age == 0) {
                c.sound(Layer.IMPACT, "entity.turtle.egg_break", .6f, 1.4f); c.sound(Layer.IMPACT, "block.slime_block.place", .6f, 1.3f);
                if (lively) c.sound(Layer.BODY, "entity.chicken.ambient", .5f, 1.9f);
            }
        }
    }

    // ---- feeding

    /** A fistful of grain, and everybody who heard it. The grain lies on the edge of the true circle and is eaten up as time runs out. */
    static final class Feast implements Effect {
        static final int WARN = 12;
        private static final int GRAINS = 18;
        private static final double[] DOORS = {.9, -.9, 1.9, -1.9};
        private final double radius; private final int length; private final V hand;
        Feast(double radius, int length, V hand) { this.radius = radius; this.length = length; this.hand = hand; }
        @Override public int duration() { return length + 10; }
        @Override public double extent() { return Math.clamp(hand.length() + 3, 20, 32); }
        @Override public int modelBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            double eaten = span(age, WARN, length);
            for (int i = 0; i < GRAINS; i++) {
                // Ten fat grains of rice mark the edge, the others lie inside.
                boolean edge = i < 10;
                double a = edge ? i * TAU / 10 : i * 2.4, far = radius * (edge ? .95 : .3 + .05 * (i - 10)), late = i * .25, t = span(age, late, 8 + late), turn = (i * 7) % GRAINS / (double) GRAINS;
                double left = 1 - span(eaten, .08 + .88 * turn, .14 + .88 * turn);
                if (t <= 0 || left <= 0) continue;
                V spot = VfxMath.polar(far, a, .08), at = hand.lerp(spot, t).add(new V(0, Math.sin(Math.PI * t) * (1.2 + noise(c.seed(), i)) + jump(age, 8 + late, 12 + late, .3), 0));
                c.model(i, i % 3 == 2 ? YOLK : FOAM, at, new V(.42, .15, .17).mul(left), face(a * 3 + i).mul(Quat.axis(SIDE, t < 1 ? age * .8 : 0)));
            }
            double heap = out(span(age, 8, 13)) * (1 - .8 * eaten) * (1 - span(age, length, length + 5));
            if (heap > .02) for (int i = 0; i < 4; i++) c.model(18 + i, i == 0 ? HAY : FOAM, new V(0, (i == 0 ? .1 : .16 + i * .11) * heap, 0), (i == 0 ? new V(1.5, .24, 1.4) : new V(1.35 - i * .32, .22, 1.2 - i * .26)).mul(heap), face(.3 + i * .9));
            for (int i = 0; i < 4; i++) diner(c, 22 + i * 10, i, age);
            if (age == 0) { c.sound(Layer.IMPACT, "block.composter.fill", .7f, 1.3f); c.sound(Layer.BODY, "entity.chicken.ambient", .6f, 1.1f); }
            if (age == 9) c.sound(Layer.IMPACT, "block.grass.break", .6f, 1.5f);
            if (age >= WARN && age < length && (age - WARN) % 10 == 0) {
                c.sound(Layer.IMPACT, "entity.generic.eat", .3f, 1.6f); c.sound(Layer.BODY, "entity.chicken.step", .5f, 1.2f);
                for (int i = 0; i < 10; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "white_concrete" : "hay_block"), VfxMath.polar(radius * (.25 + .6 * noise(c.seed() + age, i)), noise(c.seed() + age, i + 20) * TAU, .15));
                for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.PALE_LEAF, new V(jitter(age, i), 1.5, jitter(age, i + 9)), .1), VfxMath.polar(radius * .5, i * 1.57 + age, .7));
            }
            if (age == 10) circle(c, Layer.WARNING, Paint.dust(0xE8C33A, 1.2f), new V(0, .12, 0), V.UP, radius, 36, 0);
        }
        /** Comes running, pecks on the beat of the damage, changes its place now and then, and leaves when the food is gone. */
        private void diner(Canvas c, int slot, int i, int age) {
            double t = age - i * 1.5, beat = (age - WARN) % 10, second = (age - WARN + 5 + i) % 10;
            int moves = (int) Math.max(0, (t + i * 5) / 26);
            double settle = span((t + i * 5) % 26, 0, 7), a = i * TAU / 4 + (moves - 1 + smooth(settle)) * 1.9, far = radius * (.42 + .16 * (i % 2));
            double arrive = span(t, 1, 10), leave = span(age, length - 1, length + 9);
            double size = (i % 2 == 0 ? .78 : .95) * (1 - in(span(leave, .6, 1))) * out(span(t, 0, 4));
            if (size < .03) return;
            boolean running = arrive < 1 || leave > 0 || settle < 1 && moves > 0;
            double down = running ? 0 : Math.max(peck(beat), .8 * peck(second)), hop = running ? Math.abs(Math.sin(age * .8 + i)) * .3 : 0;
            // They come from both sides, never through the caster.
            V place = VfxMath.polar(far + 3.5 * in(leave), a, 0), door = VfxMath.polar(far + 5, DOORS[i], 0), at = door.lerp(place, smooth(arrive)).add(new V(0, hop, 0)), way = place.sub(door);
            // Whoever eats right before the caster ducks, or he would look at nothing but tail feathers.
            size *= Math.clamp(Math.hypot(at.x() - hand.x(), at.z() - hand.z()) / 2.4, .4, 1);
            // Looks at the food while eating, and the way it runs while running.
            double yaw = arrive < 1 ? Math.atan2(way.x(), way.z()) : leave > 0 ? a : running ? a + Math.PI / 2 : a + Math.PI + (i - 1.5) * .3;
            Pose pose = new Pose().lean(down * .55).nod(down * .9).wings(running ? 1.1 + Math.sin(age * 1.6) * .7 : down * .4).gape(running ? .6 : 0).squash(running ? Math.sin(age * 1.6) * .08 : down * .12);
            if (i % 2 == 0) runner(c, slot, at, face(yaw), size, pose, running ? age * 1.1 : 0); else chick(c, slot, at, face(yaw), size, pose);
        }
        /** Down in two ticks, up again in four. */
        private static double peck(double t) { return t < 0 ? 0 : t < 2 ? 1 - t * .1 : 1 - smooth(span(t, 2, 6)); }
    }

    // ---- the charge

    /** The rooster and up to three ranks behind him, or the ranks that follow. Combat asks this class where everybody is. */
    static final class Charge implements Effect {
        static final int GATHER = 12;
        static final double SPEED = .72, WIDTH = 2.2;
        /** Beside the caster at first, so that nobody runs through the camera, and closing up to a wedge in front. */
        private static final double[] START = {1.15, 1.2, -1.2, 2.1, -2.1, 1.35, -1.35}, LANES = {0, .85, -.85, 1.5, -1.5, .45, -.45};
        private final List<Double> heights; private final int first, last; private final double length;
        Charge(List<Double> heights, int first, int last) { this.heights = heights; this.first = first; this.last = last; length = (heights.size() - 1) * Flock.ROAD; }
        /** How far a rank runs behind the starting line. */
        static double gap(int rank) { return rank == 0 ? -1.1 : .95 * rank - .5; }
        /** Distance from the starting line at a tick; below zero the rank is still behind it. */
        static double place(int rank, double tick) { double t = Math.max(0, tick - GATHER); return (t < 3 ? t * t / 6 : t - 1.5) * SPEED - gap(rank); }
        static int arrival(int rank, double length) { return GATHER + (int) Math.ceil((length + gap(rank)) / SPEED + 1.5); }
        @Override public int duration() { return arrival(last, length) + (first == 0 ? 20 : 34); }
        @Override public double extent() { return Math.clamp(length + 6, 20, 32); }
        @Override public int modelBudget() { return 64; }
        private static double lane(int rank, double z) { return START[rank] + (LANES[rank] - START[rank]) * smooth(span(z, 1, 4.5)); }
        private double ground(double z) { return heights.get((int) Math.clamp(Math.round(z / Flock.ROAD), 0, heights.size() - 1)); }
        @Override public void frame(int age, Canvas c) {
            for (int rank = first; rank <= last; rank++) if (rank == 0) lead(c, age); else follower(c, 32 + (rank - Math.max(1, first)) * 10, rank, age);
            if (first != 0) { feathers(c, 100, 14, new V(0, ground(length) + .6, length), 2.8, 2, age - arrival(first, length), .75, ground(length) + .03); return; }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.chicken.ambient", .8f, .6f); c.sound(Layer.BODY, "block.grass.break", .4f, 1.4f); }
            if (age == 5) c.sound(Layer.IMPACT, "item.goat_horn.sound.2", .35f, 1.5f);
            if (age > GATHER && age < arrival(0, length) && age % 3 == 0) c.soundAt(Layer.BODY, new V(0, 0, place(0, age)), "entity.horse.gallop", .45f, 1.7f);
            if (age == arrival(0, length)) { V at = new V(0, 0, length); c.soundAt(Layer.IMPACT, at, "block.wool.fall", .9f, .7f); c.soundAt(Layer.IMPACT, at, "entity.chicken.hurt", .7f, 1.3f); }
        }
        private void lead(Canvas c, int age) {
            int stop = arrival(0, length);
            double z = Math.min(length, place(0, age)), done = age - stop, scrape = span(age, 3, 10), run = span(age, GATHER - 1, GATHER + 2);
            Pose pose = new Pose();
            V at = new V(lane(0, z), ground(z), z);
            double bob = Math.sin(age * 1.5);
            if (age < GATHER) {
                // He looks back at his troops, scrapes the ground and crouches.
                double swing = scrape > 0 && scrape < 1 ? Math.sin(scrape * Math.PI * 6) : 0;
                pose.turn(key(age, 0, 0, 2, 2.2, 5, 2.2, 7, 0)).gape(swell(span(age, 1, 6))).legs(0, -.5 * Math.max(0, -swing) + .5 * Math.max(0, swing)).lean(.15 + .3 * scrape)
                        .wings(.5 + .9 * scrape).squash(key(age, 0, -.2, 3, 0, 9, 0, 11, .28)).neck(.1 * (1 - scrape));
                if (swing < -.7) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, new V(0, .3, -1), .12), at.add(new V(-.2, .1, -.3)));
            } else if (done < 0) {
                pose.lean(.42).wings(1.9 + bob * .25).legs(Math.sin(age * 1.4) * 1.2, -Math.sin(age * 1.4) * 1.2).squash(-.12 * run + bob * .05).gape(.8).nod(-.15);
                at = at.add(new V(0, Math.abs(bob) * .2, 0));
                c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, new V(0, .5, -1), .1), at.add(new V(0, .1, -.6)));
                if (age % 3 == 0) fluff(c, at.add(new V(0, 1, -.5)), 1, .05);
            } else {
                // Skids, rocks back and shakes himself.
                double brake = 1 - smooth(span(done, 0, 8));
                at = at.add(new V(0, 0, .5 * out(span(done, 0, 5))));
                pose.lean(-.55 * brake).wings(2.4 * brake + .2).legs(.9 * brake, .9 * brake).turn(Math.sin(done * .9) * .5 * span(done, 8, 10)).squash(.15 * brake);
                if (done < 5) dust(c, at.add(new V(0, 0, .3)), 3, .1);
            }
            double size = 1.15 * out(span(age, -1, 4)) * (1 - in(span(done, 13, 18)));
            if (size > .03) rooster(c, 0, at, Quat.IDENTITY, size, pose, age * .7);
            if (done == 13) dust(c, at.add(new V(0, .6, 0)), 8, .1);
        }
        private void follower(Canvas c, int slot, int rank, int age) {
            int stop = arrival(rank, length);
            double z = Math.min(length - .4, place(rank, age)), lane = lane(rank, z), done = age - stop, bob = Math.sin(age * 1.5 + rank * 1.3);
            double size = .92 * out(span(age, rank * .8 - 1, rank * .8 + 3)) * (1 - in(span(done, 10, 15)));
            if (size < .03) return;
            Pose pose = new Pose();
            if (age < GATHER) {
                double hop = Math.abs(Math.sin((age + rank * 2) * .55));
                runner(c, slot, new V(lane, hop * .25, z), face(Math.sin(age * .6 + rank) * .25), size, pose.wings(hop * 1.2).squash(.15 - hop * .25).neck(hop * .06).nod(-.1), 0);
            } else if (done < 0) {
                runner(c, slot, new V(lane + Math.sin(age * .7 + rank * 2) * .12, ground(z) + Math.abs(bob) * .28, z), Quat.axis(V.FORWARD, bob * .14), size, pose.lean(.35).wings(1.2 + bob * .6).gape(1).squash(bob * .1), age * 1.15 + rank);
                if ((age + rank) % 3 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, new V(0, .4, -1), .08), new V(lane, ground(z) + .1, z - .5));
            } else {
                // Everybody runs into the one in front and flies up.
                double spin = done * (.38 + .05 * rank) * (rank % 2 == 0 ? 1 : -1), side = LANES[rank] * (1 + done * .06);
                Quat turn = Quat.axis(new V(1, 0, .4 * (rank % 3 - 1)), spin);
                V middle = new V(side, ground(length) + .6 + done * .34 - .027 * done * done, length - .4 + done * .06);
                runner(c, slot, about(middle, turn, .6 * size), turn, size, pose.wings(1.4 + Math.sin(age * 2.4) * .9).gape(1), age);
                if (done < 2) fluff(c, middle, 4, .12);
                if (done < 1) c.soundAt(Layer.BODY, middle, "entity.chicken.hurt", .3f, 1.2f + rank * .12f);
            }
        }
    }
    /** Something round and feathered hits something hard. */
    static final class Bump implements Effect {
        private final double size;
        Bump(double size) { this.size = size; }
        @Override public int duration() { return 10; }
        @Override public void frame(int age, Canvas c) {
            pow(c, 0, new V(0, 0, -.35), size, age);
            if (age == 0) { fluff(c, V.ZERO, 5, .12); c.sound(Layer.IMPACT, "entity.player.attack.knockback", .4f, 1.3f); c.sound(Layer.BODY, "block.wool.hit", .7f, .8f); }
        }
    }

    // ---- the duel

    /** A fighting cock takes on one target, who stands in the middle: entrance, stance, kick, spinning kick, and a dive with the beak. */
    static final class Duel extends TrackedEffect {
        static final int KICK = 22, SPIN = 30, DIVE = 47, END = 68;
        /** Walks away, stops, and kicks backwards without looking. */
        static final int HEEL = 69, ENCORE = 82;
        private final double width, height, from; private final boolean encore;
        Duel(Anchor anchor, double width, double height, double from, boolean encore) { super(anchor, encore ? ENCORE : END, 6); this.encore = encore; this.width = width; this.height = height; this.from = from; }
        @Override public int modelBudget() { return 60; }
        @Override protected void draw(int t, double closing, Canvas c) {
            double near = width / 2 + .72, apex = height + 1.75, hang = near + 1;
            // The path of his middle: x away from the target, y above the ground. He comes from beside the caster.
            double x = key(t, 0, 2.8, 8, 2.3, 17, 2.3, 20, 2.7, KICK - 1, near + .25, 23, near + .25, 26, near + 1.2, 27, near + 1.2, SPIN - 1, near + .1, 34, near + 1, 36, near + 1, 41, hang, 44, hang, DIVE - 1, .98, 50, .98, 57, 2.2);
            double y = t < 35 ? .82 + jump(t, 0, 8, 2) + jump(t, 19, 25, .7) + jump(t, 27, 34, .8) : key(t, 35, .82, 40, apex, 44, apex + .15, DIVE - 1, height + .5, 50, height + .5, 52, height + 1.1, 57, .82);
            double z = -from * .75 * (1 - smooth(span(t, 0, 8)));
            double flip = t < 8 ? TAU * smooth(span(t, 1, 7)) : t < 35 ? 0 : key(t, 35, 0, 37, -.4, 40, -.5, 43, -.2, DIVE - 1, 1.25, 50, 1.25, 53, .2, 57, 0);
            double yaw = -Math.PI / 2 + (t < 8 ? Math.PI / 2 * (1 - span(t, 3, 8)) : 0) + TAU * smooth(span(t, SPIN - 6, SPIN)) + key(t, 58, 0, 61, -1.3);
            Pose pose = new Pose();
            if (t < 8) pose.wings(1.2).legs(1.1, 1.1).squash(-.1);
            else if (t < 19) pose.squash(key(t, 8, .42, 11, -.08, 13, 0)).legs(0, 1.45 * span(t, 10, 13)).wings(2.1 * smooth(span(t, 10, 13))).neck(.1).nod(t > 12 && t < 18 ? -.3 * Math.abs(Math.sin((t - 12) * Math.PI / 3)) : 0);
            // The leg shoots out and stays there for a moment.
            else if (t < 26) pose.lean(key(t, 19, .25, KICK - 1, -.6, 23, -.6, 26, 0)).legs(-.6 * swell(span(t, 19, 26)), key(t, 19, .9, KICK - 1, 1.75, 23, 1.75, 26, 0)).reach(key(t, 20, 0, KICK - 1, .55, 23, .55, 25, 0)).wings(key(t, 19, .4, KICK - 1, 1.9, 26, .6)).squash(-.15 * swell(span(t, 20, 24))).gape(.9).eyes(.5);
            else if (t < 35) pose.lean(-.25 * swell(span(t, 26, 34))).legs(-.2, 1.65 * swell(span(t, 26, 34))).reach(.5 * swell(span(t, 27, 33))).wings(1.6).gape(.6).squash(key(t, 33, 0, 35, .35));
            else if (t < 44) pose.wings(key(t, 35, .4, 38, 2.7)).legs(-.4, -.8).neck(.12 * span(t, 37, 41)).gape(span(t, 38, 42)).eyes(t > 41 ? .35 : 1).squash(key(t, 35, .35, 37, -.2, 41, 0));
            else if (t < 51) pose.wings(t < DIVE ? .1 : 1 + Math.sin(t * 2.5)).legs(-.9 + (t < DIVE ? 0 : Math.sin(t * 1.9) * .5), -.9 - (t < DIVE ? 0 : Math.sin(t * 1.9) * .5)).squash(key(t, 44, 0, DIVE - 1, -.3, DIVE + 1, .3, 49, 0)).eyes(t < DIVE ? 1 : 0);
            else pose.wings(t < 57 ? 2.2 + Math.sin(t * 2) * .4 : key(t, 57, 1, 60, 0)).squash(t < 57 ? 0 : key(t, 57, .35, 59, 0)).lean(.75 * swell(span(t, 60, 66))).nod(.5 * swell(span(t, 60, 66)));
            if (encore && t >= 57) {
                // Back turned, two proud steps, the head turned right around like that of an owl, and both feet at once.
                double heel = t < HEEL - 2 ? 0 : t <= HEEL ? in(span(t, HEEL - 3, HEEL)) : 1 - smooth(span(t, HEEL + 2, HEEL + 7)), stride = Math.sin(t * 1.5) * swell(span(t, 59, 65));
                x = key(t, 57, 2.2, 60, 2.2, 65, 2, HEEL - 2, 1.75, HEEL, near + .1, HEEL + 2, near + .1, HEEL + 8, 2.3); y = .82 + jump(t, HEEL - 3, HEEL + 5, .5);
                yaw = -Math.PI / 2 + Math.PI * smooth(span(t, 58, 62)); flip = .75 * heel;
                pose = new Pose().legs(stride * .6 - 1.35 * heel, -stride * .6 - 1.35 * heel).reach(.5 * heel).neck(.14 * span(t, 60, 63) * (1 - heel)).turn(key(t, 61, 0, 63, 2.8, 67, 2.8, 69, 0)).eyes(t > HEEL + 6 ? 0 : 1)
                        .wings(t < HEEL - 2 ? .1 : 1.5 * heel).squash(key(t, HEEL - 6, 0, HEEL - 3, .3, HEEL, -.15, HEEL + 5, 0)).gape(heel);
            }
            Quat turn = face(yaw).mul(Quat.axis(SIDE, flip));
            double size = 1.12 * out(span(t, -1, 3)) * (1 - in(closing));
            if (size > .03) rooster(c, 0, about(new V(x, y, z), turn, .82 * size), turn, size, pose, t * .8);
            pow(c, 32, new V(width * .5, height * .5, -.3), .62, t - KICK);
            pow(c, 36, new V(width * .4, height * .68, -.3), .72, t - SPIN);
            // Behind the head, so that everybody sees where the beak is stuck.
            pow(c, 40, new V(-.1, height * .95, .5), 1.5, t - DIVE);
            if (encore) pow(c, 54, new V(width * .5, height * .5, -.3), 1, t - HEEL);
            // The kick drags a white streak around.
            if (t >= SPIN - 4 && t < SPIN + 3) crescent(c, 48, FOAM, new V(x, y - .1, 0), new V(.15, 1, 0), face(yaw - 1.1).rotate(V.FORWARD), 1.3, 150 * swell(span(t, SPIN - 6, SPIN + 4)), 6, .34);
            if (t >= DIVE) feathers(c, 44, 4, new V(.3, height + .2, 0), 1.3, .9, t - DIVE, .44, .03);
            if (t == 8 || t == 57) dust(c, new V(x, 0, z), 8, .12);
            if (t >= 20 && t < KICK) c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, new V(1, .3, 0), .1), new V(x + .4, .1, 0));
            if (t == KICK || t == SPIN) fluff(c, new V(width * .4, height * .6, 0), 4, .13);
            switch (t) {
                case 0 -> { c.sound(Layer.IMPACT, "entity.chicken.hurt", .6f, .8f); c.sound(Layer.BODY, "entity.player.attack.sweep", .4f, 1.4f); }
                case 8 -> c.sound(Layer.IMPACT, "block.wool.fall", .7f, .8f);
                case 11 -> c.sound(Layer.BODY, "block.bell.use", .4f, 1.4f);
                case 13, 16 -> c.sound(Layer.BODY, "block.note_block.basedrum", .5f, 1.1f);
                case KICK -> { c.sound(Layer.IMPACT, "entity.player.attack.strong", .7f, 1.1f); c.sound(Layer.BODY, "entity.chicken.ambient", .6f, 1.5f); }
                case SPIN -> { c.sound(Layer.IMPACT, "entity.player.attack.knockback", .7f, 1.2f); c.sound(Layer.BODY, "entity.chicken.ambient", .6f, 1.7f); }
                case HEEL -> { c.sound(Layer.IMPACT, "entity.horse.land", .6f, 1.5f); c.sound(Layer.IMPACT, "entity.player.attack.knockback", .8f, 1f); c.sound(Layer.BODY, "entity.chicken.ambient", .8f, 1.3f); }
                case 39 -> c.sound(Layer.BODY, "entity.chicken.hurt", .7f, .6f);
                case DIVE -> { c.sound(Layer.IMPACT, "entity.player.attack.crit", .9f, .8f); c.sound(Layer.IMPACT, "block.bamboo.hit", .9f, .6f); }
                default -> {}
            }
        }
    }

    // ---- the double yolk

    /** A golden egg rolls in, trembles more and more, and opens. */
    static final class GoldenEgg implements Effect {
        static final int CRACK = 20;
        @Override public int duration() { return 42; }
        @Override public void frame(int age, Canvas c) {
            double size = 1.3;
            if (age < CRACK) {
                double roll = 1 - smooth(span(age, 0, 8)), shake = Math.sin(age * 1.15) * .26 * span(age, 8, 18);
                // It comes from ahead, not across the view.
                Quat turn = Quat.axis(V.FORWARD, shake).mul(Quat.axis(SIDE, roll * 5)).mul(face(.5));
                egg(c, 0, GOLD, about(new V(0, .47 * size + jump(age, 0, 5, .35) + Math.abs(shake) * .12, roll * 2.6), turn, .47 * size), turn, size * out(span(age, -1, 3)), key(age, 16, 0, 18, .18, 20, -.2));
                // Cracks run around the waist, a piece at a time.
                for (int i = 0; i < (int) (span(age, 10, 18) * 6); i++) {
                    double a = i * TAU / 6 + 2.2, b = a + TAU / 6, r = .44 * size;
                    c.beam(6 + i, CRACKED, new V(0, 0, 0).add(turn.rotate(VfxMath.polar(r, a, i % 2 == 0 ? .05 : -.1))).add(new V(0, .5 * size, 0)), turn.rotate(VfxMath.polar(r, b, i % 2 == 0 ? -.1 : .05)).add(new V(0, .5 * size, 0)), .09);
                }
            } else {
                double t = age - CRACK, left = 1 - in(span(age, 33, 42));
                shell(c, 12, GOLD, V.ZERO, face(.5).mul(Quat.axis(SIDE, Math.sin(t * .9) * .18 * Math.exp(-t * .15))), size * left, false);
                Quat spin = face(.5).mul(Quat.axis(SIDE, -t * .42));
                shell(c, 16, GOLD, about(new V(0, Math.max(.2, .8 + .36 * t - .03 * t * t), t * .1), spin, .3), spin, size * left, true);
                debris(c, 20, GOLD, 7, new V(0, .7, 0), .14, .34, t, .2 * left + .01);
            }
            if (age == CRACK) { burst(c, Layer.IMPACT, ParticleKind.WAX_ON, new V(0, .8, 0), 26, .22); c.sound(Layer.IMPACT, "entity.turtle.egg_break", .8f, .9f); c.sound(Layer.IMPACT, "block.note_block.chime", .6f, 1.2f); c.sound(Layer.BODY, "entity.chicken.ambient", .6f, 1.3f); }
            if (age == 0) c.sound(Layer.IMPACT, "entity.chicken.egg", .9f, .7f);
            if (age == 10 || age == 14 || age == 17) c.sound(Layer.BODY, "entity.turtle.egg_crack", .7f, 1f + age * .02f);
            if (age < CRACK && age % 3 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.WAX_ON), VfxMath.polar(.8, age * 1.7, .4 + noise(c.seed(), age)));
        }
    }
    /** A fat yolk wobbles through the air toward somebody hungry. */
    static final class Yolk extends TrackedEffect {
        static final int FLIGHT = 12;
        private final int which;
        Yolk(Anchor anchor, int which) { super(anchor, 40, 5); this.which = which; }
        @Override public V direction() { return null; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double s = .62 * out(span(age, -1, 3)) * (1 - in(closing)), w = Math.sin(age * 1.1 + which) * .2;
            Quat turn = face(age * .2);
            double wide = s * (1 + w), tall = s * (1 - w);
            c.model(0, YOLK, V.ZERO, new V(wide, tall * .5, wide * .62), turn);
            c.model(1, YOLK, V.ZERO, new V(wide * .62, tall * .5, wide), turn);
            c.model(2, YOLK, V.ZERO, new V(wide * .8, tall * .76, wide * .8), turn);
            c.model(3, YOLK, V.ZERO, new V(wide * .52, tall, wide * .52), turn);
            c.model(4, FOAM, turn.rotate(new V(wide * .2, tall * .34, wide * .32)), new V(s * .2, s * .14, s * .2), turn);
            if (closing == 0) c.point(Layer.OUTLINE, Paint.fade(0xFFD23C, 0xFFF3B0, 1.5f), new V(0, -.1, 0));
            else if (age % 2 == 0) for (int i = 0; i < 5; i++) c.point(Layer.BODY, Paint.of(ParticleKind.HEART), scatter(c.seed() + age, i).mul(.6));
            if (age == 0) c.sound(Layer.BODY, "block.honey_block.slide", .5f, 1.5f);
            if (closing > 0 && closing < .3) { c.sound(Layer.IMPACT, "entity.player.burp", .35f, 1.5f); c.sound(Layer.IMPACT, "block.honey_block.place", .7f, 1.3f); }
        }
    }
    /** Sitting in the lower half of a golden egg, for as long as the shield lasts. Low enough to see over. */
    static final class Shell extends TrackedEffect {
        private static final int PLATES = 8;
        Shell(Anchor anchor, int ticks) { super(anchor, ticks + 10, 10); }
        @Override public V direction() { return null; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < PLATES; i++) {
                double a = i * TAU / PLATES, in = pop(span(age, i * .7, i * .7 + 6)), fall = in(closing), far = .62 + fall * .9;
                double tall = i % 2 == 0 ? .74 : .5, y = -.5 * (1 - in) - fall * .3;
                Quat turn = face(a).mul(Quat.axis(SIDE, -.16 + fall * 1.3));
                c.model(i, GOLD, VfxMath.polar(far, a, y + tall / 2), new V(.5, tall, .08).mul(1 - fall * .6), turn);
                // The broken edge: every other plate ends in a point.
                if (i % 2 == 0) c.model(8 + i / 2, GOLD, VfxMath.polar(far, a, y).add(turn.rotate(new V(0, tall, 0))), new V(.34, .34, .075).mul(1 - fall * .6), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            }
            if (closing > 0 && closing <= .11) { c.sound(Layer.IMPACT, "entity.turtle.egg_break", .6f, .8f); burst(c, Layer.BODY, ParticleKind.WAX_ON, new V(0, .4, 0), 10, .12); }
            if (age == 0) c.sound(Layer.BODY, "item.armor.equip_turtle", .6f, 1.2f);
        }
    }

    // ---- the crow

    /** The rooster announces the morning from a bale of hay, with the sun right behind him. */
    static final class Dawn implements Effect {
        static final int CROW = 14;
        private static final int TRAVEL = 10, RAYS = 9;
        private final double radius;
        Dawn(double radius) { this.radius = radius; }
        /** Ticks after the crow at which it reaches this distance. */
        static int delay(double distance, double radius) { return 1 + (int) (Math.clamp(distance / radius, 0, 1) * (TRAVEL - 1)); }
        @Override public int duration() { return 50; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            double t = age - CROW, end = in(span(age, 38, 50)), rise = key(age, 1, -1.4, CROW, 1.3, 20, 2, 38, 2.1, 50, -1.8), glow = out(span(age, 1, 8));
            // The sun: a disc of turned slabs, with rays that shoot out when he crows.
            V sun = new V(0, rise, 1.5);
            for (int i = 0; i < 3; i++) c.model(i, i == 2 ? HONEY : YOLK, sun.add(new V(0, 0, i * .04)), new V(2.5, 2.5, .12).mul(glow), Quat.axis(V.FORWARD, i * Math.PI / 6 + age * .01));
            for (int i = 0; i < RAYS; i++) {
                double a = i * TAU / RAYS + age * .02, reach = (.5 + .9 * (i % 2 == 0 ? 1 : .55)) * pop(span(t, 0, 5)) * (1 - end), start = 1.5;
                if (reach < .05) continue;
                V way = new V(Math.sin(a), Math.cos(a), 0);
                c.model(3 + i, i % 2 == 0 ? YOLK : HONEY, sun.add(way.mul(start + reach / 2)), new V(.3, reach, .1), Quat.axis(V.FORWARD, -a));
            }
            double stage = .85 * out(span(age, 0, 5)) * (1 - end);
            c.model(12, HAY, new V(0, stage / 2, 0), new V(1.25, .95, .95).mul(stage / .85), face(.25));
            // Breathes in, swells, waits; then everything comes out at once.
            double breath = smooth(span(age, 6, 11)), cry = t < 0 ? 0 : 1 - smooth(span(t, 14, 20)), shiver = cry * Math.sin(age * 2.6) * .05;
            Pose pose = new Pose().squash(t < 0 ? .16 * breath : -.16 * cry + shiver).neck(t < 0 ? -.06 * breath : .34 * cry + shiver).nod(t < 0 ? .45 * breath : -.85 * cry).gape(cry)
                    .wings(t < 0 ? .3 * breath : 1.5 * cry + shiver * 6).lean(t < 0 ? .12 * breath : -.2 * cry).eyes(cry > .2 ? 0 : 1).turn(t > 20 ? Math.sin((t - 20) * .5) * .7 : 0);
            double size = 1.15 * (1 - end);
            if (size > .03) rooster(c, 13, new V(0, stage + jump(age, 0, 6, .8), 0), face(-1.95), size, pose, age * .6);
            if (t >= 0 && t < TRAVEL + 4) waves(c, t);
            if (t >= 0 && t < 12 && age % 2 == 0) c.point(Layer.OUTLINE, Paint.of(ParticleKind.NOTE), new V(-.9 - t * .12, 2.9 + t * .05, -.3));
            if (age == 0) c.sound(Layer.BODY, "block.grass.break", .6f, 1.1f);
            if (age == 6) c.sound(Layer.BODY, "entity.chicken.ambient", .5f, .6f);
            if (age == CROW) { c.sound(Layer.IMPACT, "entity.chicken.death", 1f, .55f); c.sound(Layer.IMPACT, "item.goat_horn.sound.0", .5f, 1.5f); c.sound(Layer.BODY, "block.bell.resonate", .5f, 1.2f); }
            if (age == CROW + 5) c.sound(Layer.IMPACT, "entity.chicken.hurt", 1f, .5f);
        }
        /** Two rings of sound, the first one exactly where the crow has got to. */
        private void waves(Canvas c, double t) {
            for (int ring = 0; ring < 2; ring++) {
                double s = span(t - ring * 4, 0, TRAVEL), far = radius * s;
                if (s <= 0 || s >= 1) continue;
                int sides = 9;
                for (int i = 0; i < sides; i++) {
                    double a = (i + .5 * ring) * TAU / sides, wide = far * TAU / sides * .5;
                    c.model(45 + ring * 9 + i, ring == 0 ? FOAM : YOLK, VfxMath.polar(far, a, 1.1), new V(wide, .5 * (1 - s * .5), .07), face(a));
                }
                if (ring == 0) circle(c, Layer.IMPACT, Paint.dust(0xFFE9A0, 1.3f), new V(0, .15, 0), V.UP, far, 24, t * .1);
            }
        }
    }

    // ---- under her wings

    /** An enormous hen drops onto a ring of hay and broods whoever is inside. Her belly stays above their heads. */
    static final class Brood extends TrackedEffect {
        static final int LAND = 9, PECK = 4;
        private static final int BALES = 11;
        private static final double SIZE = 3.5, SEAT = 1;
        private final double radius; private final int ticks;
        private double yaw = Math.PI, want = Math.PI; private int seen, pecked = -99;
        Brood(Anchor anchor, double radius, int ticks) { super(anchor, LAND + ticks + 14, 14); this.radius = radius; this.ticks = ticks; }
        @Override public V direction() { return null; }
        @Override public double extent() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) {
                seen = anchor.phase; pecked = age;
                V way = c.local(c.origin().add(anchor.direction()));
                want = Math.atan2(way.x(), way.z());
            }
            // Birds turn in jerks, never smoothly.
            if (age % 6 == 0 && age - pecked > 8) want = Math.PI + jitter(c.seed(), age / 18) * .9;
            double turn = Math.IEEEremainder(want - yaw, TAU);
            yaw += Math.clamp(turn, -.75, .75) * (age - pecked < 8 ? 1 : .5);
            double landed = age - LAND, t = age - pecked, strike = t < 0 || t > 12 ? 0 : t < PECK ? in(t / PECK) : 1 - smooth(span(t, PECK + 1, 12));
            double y = landed < 0 ? 13 * (1 - in(span(age, 0, LAND))) : closing > 0 ? 14 * in(closing) : 0;
            double flat = landed < 0 ? -.25 : .5 * Math.exp(-landed * .22) * Math.cos(landed * .62) + (closing > 0 ? key(closing, 0, .3, .35, -.3) : Math.sin(age * .12) * .025);
            Pose pose = new Pose().sitting().squash(flat).lean(.5 * strike).neck(.5 * strike).nod(.75 * strike + (strike == 0 && landed > 10 ? Math.sin(age * .35) * .06 : 0)).gape(strike > .8 ? 0 : strike)
                    .wings(landed < 0 || closing > 0 ? 1.9 + Math.sin(age * 1.9) * .8 : .35 + .5 * Math.exp(-landed * .2)).eyes(age % 47 < 3 ? 0 : 1).turn(strike > 0 || landed < 0 ? 0 : jitter(c.seed() + 5, age / 14) * .6);
            double far = landed < 0 ? out(span(age, -2, 4)) : 1 - .85 * in(span(closing, .4, 1));
            hen(c, 0, new V(0, SEAT + y, 0), face(yaw), SIZE * far, pose);
            double hay = pop(span(age, LAND - 4, LAND + 5)) * (1 - in(closing));
            for (int i = 0; i < BALES; i++) {
                double a = i * TAU / BALES + jitter(c.seed(), i) * .08, shock = landed < 0 ? 0 : Math.exp(-landed * .3) * Math.abs(Math.sin(landed * .8 + i)) * .3;
                if (hay > .03) c.model(24 + i, HAY, VfxMath.polar(radius - .1, a, .4 * hay + shock), new V(1.75, .78 + .22 * noise(c.seed(), i + 40), .62).mul(hay), face(a).mul(Quat.axis(V.FORWARD, jitter(c.seed(), i + 20) * .16)).mul(Quat.axis(SIDE, jitter(c.seed(), i + 60) * .2)));
            }
            // Two chicks look over the edge.
            for (int i = 0; i < 2; i++) {
                double up = pop(span(landed, 12 + i * 9, 17 + i * 9)) * (1 - span(closing, 0, .4)), a = i == 0 ? 2.5 : -2.1;
                if (up > .05) chick(c, 36 + i * 6, VfxMath.polar(radius - .35, a, .55 * up - .25 + Math.abs(Math.sin(age * .3 + i)) * .08), face(a + Math.sin(age * .2 + i) * .4), .62, new Pose().wings(.3).turn(jitter(c.seed() + i, age / 16) * .9));
            }
            if (landed >= 0) feathers(c, 48, 8, new V(0, 1.8, 0), radius + 1.2, 1.3, landed, .6, .03);
            if (landed == 0) { for (int i = 0; i < 3; i++) dust(c, VfxMath.polar(radius * .6, i * 2.1, 0), 8, .2); circle(c, Layer.IMPACT, Paint.dust(0xE8C33A, 1.5f), new V(0, .15, 0), V.UP, radius, 40, 0); }
            if (age == 0) c.soundAt(Layer.IMPACT, new V(0, 4, 0), "entity.chicken.hurt", .9f, .5f);
            if (landed == 0) { c.sound(Layer.IMPACT, "block.wool.fall", 1f, .5f); c.sound(Layer.IMPACT, "entity.player.big_fall", .6f, .7f); c.sound(Layer.BODY, "block.grass.break", .8f, .8f); }
            if (landed > 10 && landed < ticks && age % 34 == 0) c.sound(Layer.BODY, "entity.chicken.ambient", .5f, .6f);
            if (t == 0) c.sound(Layer.BODY, "entity.chicken.ambient", .6f, .75f);
            if (t == PECK) c.soundAt(Layer.IMPACT, VfxMath.polar(radius, yaw, 1), "block.bamboo.hit", .7f, .7f);
            if (closing > 0 && closing < .08) c.sound(Layer.BODY, "entity.chicken.hurt", .7f, .6f);
        }
        @Override public int modelBudget() { return 64; }
    }

    // ---- the divine hen

    /** A shadow in the shape of a chicken grows on the ground. Then comes the chicken. */
    static final class Descent implements Effect {
        static final int LAND = 48, LAY = 68, BURST = 90;
        /** How far she steps away from her egg. */
        private static final double SIZE = 5, ASIDE = 4.3;
        private static final Look SHADE = Look.sheet(0xB0101018);
        /** So far from the caster she sits at least, or he would see nothing but feathers. */
        static final double ROOM = 5;
        private final double radius; private final V seat;
        /** Farther says how much deeper into the circle she comes down than its middle. */
        Descent(double radius, double farther) { this.radius = radius; seat = new V(0, 0, farther); }
        @Override public int duration() { return 132; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            if (age < LAND) shadow(c, age);
            if (age >= 14) hen(c, age);
            if (age >= LAY && age < BURST) treasure(c, age - LAY);
            double hit = age - LAND, boom = age - BURST;
            if (hit >= 0 && hit < 12) {
                ring(c, 40, FOAM, new V(0, .25, 0), V.UP, radius * out(span(hit, 0, 9)) + .3, 14, .3 * (1 - span(hit, 2, 12)) + .01, 0);
                if (hit < 4) for (int i = 0; i < 4; i++) dust(c, VfxMath.polar(radius * .35 * hit, i * 1.57 + hit, 0), 9, .28);
            }
            if (hit >= 0 && hit < 34) feathers(c, 54, 9, new V(0, 1.5, 0), radius + 1, 4.5, hit, .85, .03);
            if (boom >= 0) burst(c, boom);
            sounds(c, age);
            if (hit == 0) c.shake(16);
        }
        /** Lies on the ground the right way up for the caster: body, tail, neck, head, comb, beak and two legs. */
        private void shadow(Canvas c, int age) {
            double s = radius / 3.1 * (.12 + .88 * in(span(age, 0, LAND - 3))) * out(span(age, 0, 4)), flap = age > 14 ? Math.sin(age * 1.7) * .12 : 0;
            double[][] parts = {{0, 0, 3.2, 2.5, 0}, {0, -.1, 2.5, 3.1, 0}, {.1, 0, 2.6, 2.6, .78}, {1.75, .75, 1.5, .85, .9}, {-1.15, 1.35, 1.1, 1.9, .25}, {-1.45, 2.35, 1.2, 1.15, 0}, {-2.2, 2.25, .6, .4, 0}, {-1.4, 3.05, .75, .45, 0}, {-.4, -1.9, .22, 1, .1}, {.45, -1.9, .22, 1, -.1}};
            for (int i = 0; i < parts.length; i++) {
                double[] p = parts[i];
                double wide = p[2] * (i < 3 ? 1 + flap : 1);
                c.model(i, SHADE, seat.add(new V(p[0] * s, .03 + i * .004, p[1] * s)), new V(wide * s, p[3] * s, 1), flat(0).mul(Quat.axis(V.FORWARD, p[4])));
            }
            if (age % 4 == 0) circle(c, Layer.WARNING, Paint.dust(0xF2C230, 1.5f), new V(0, .12, 0), V.UP, radius, 44, age * .05);
        }
        /** Panics, gives up, falls, gets up as if nothing had happened, and is startled by her own egg. */
        private void hen(Canvas c, int age) {
            double hit = age - LAND, y = key(age, 14, 20, 32, 11.5, 40, 11), size = SIZE * out(span(age, 13, 21));
            if (age >= 40) y = 11 * (1 - in(span(age, 40, LAND - 1)));
            Pose pose = new Pose();
            double yaw = -1.75, x = 0;
            if (age < 32) pose.wings(1.5 + Math.sin(age * 2.1) * 1.1).legs(Math.sin(age * 1.8) * .9, -Math.sin(age * 1.8) * .9).gape(1).lean(-.15).turn(Math.sin(age * .8) * .4);
            else if (age < 40) pose.wings(key(age, 32, 2, 35, 2.6)).legs(.2, -.2).gape(0).turn(key(age, 33, 0, 35, .9, 38, .9)).eyes(age == 36 || age == 37 ? 0 : 1).lean(.1);
            else if (hit < 0) pose.wings(2.9).legs(-1, -1).lean(.5).squash(-.3 * span(age, 40, 44)).gape(1);
            else if (age < LAY) pose.squash(key(hit, 0, .82, 5, .78, 9, .1, 11, -.12, 13, 0)).wings(key(hit, 0, 1.5, 6, 1.5, 10, .3, 14, 0)).legs(key(hit, 0, -1.4, 7, -1.2, 10, 0), key(hit, 0, -1.4, 7, -1.2, 10, 0)).lean(key(hit, 0, .35, 7, .3, 10, 0))
                    .eyes(hit < 8 ? 0 : 1).turn(hit > 12 ? Math.sin(hit * 1.4) * .5 : 0).nod(hit > 12 ? -.1 : 0);
            else if (age < BURST) {
                // Steps aside and stares at what she has done.
                double step = smooth(span(age, LAY + 3, LAY + 11));
                x = ASIDE * step; yaw = -1.75 + .15 * step;
                pose.squash(key(age, LAY, .3, LAY + 3, -.2, LAY + 6, 0)).legs(Math.sin(age * 1.3) * .6 * swell(step), -Math.sin(age * 1.3) * .6 * swell(step)).lean(.3 * span(age, LAY + 10, LAY + 14)).nod(.35 * span(age, LAY + 10, LAY + 14)).turn(Math.sin(age * .55) * .25).wings(key(age, LAY, 1.2, LAY + 5, 0));
            } else {
                double t = age - BURST, up = in(span(t, 12, 32));
                x = ASIDE; y = 19 * up; yaw = -1.6; size = SIZE * (1 - .97 * in(span(t, 18, 33)));
                pose.wings(t < 10 ? 2.5 : 1.6 + Math.sin(t * 1.9) * 1.1).legs(0, 0).gape(t < 10 ? 1 : .3).squash(key(t, 0, -.25, 5, 0, 10, .35, 13, -.25)).lean(-.2);
            }
            if (size > .2) Poultry.hen(c, 16, seat.add(new V(x, y + (hit >= 0 && hit < 9 ? -SIZE * .12 : 0), 0)), face(yaw), size, pose);
        }
        /** The egg glows through more and more cracks. */
        private void treasure(Canvas c, int t) {
            double size = 2.7, heat = span(t, 8, 21), shake = Math.sin(t * 1.5) * .16 * heat;
            Quat turn = Quat.axis(V.FORWARD, shake);
            egg(c, 10, GOLD, about(seat.add(new V(0, .47 * size + jump(t, 0, 5, .5), 0)), turn, .47 * size), turn, size * out(span(t, -1, 3)) * (1 + heat * .12), t == 5 ? .2 : Math.sin(t * 1.5) * .05 * heat);
            for (int i = 0; i < 7; i++) {
                double out = pop(span(t, 9 + i * 1.6, 13 + i * 1.6)) * (1.6 + heat);
                if (out < .05) continue;
                V way = scatter(c.seed(), i); way = new V(way.x(), Math.abs(way.y()) + .15, way.z()).unit();
                column(c, 40 + i, i % 2 == 0 ? FOAM : YOLK, seat.add(new V(0, .5 * size, 0)), way, .8 + out, .13, 0);
            }
            if (t > 8) gather(c, Layer.OUTLINE, 0xFFE27A, seat.add(new V(0, 1, 0)), 2.6, 6, t, 8);
        }
        /** Light through every crack at once, the shell in all directions, and chicks that had other plans for today. */
        private void burst(Canvas c, double t) {
            V heart = seat.add(new V(0, 1.3, 0));
            for (int i = 0; i < 8 && t < 13; i++) {
                double a = i * TAU / 8 + .25, reach = radius * (i % 2 == 0 ? 1 : .7) * out(span(t, -1, 4)), gone = in(span(t, 4, 13)), from = reach * gone;
                V way = new V(Math.sin(a), i % 2 == 0 ? .16 : .95, Math.cos(a)).unit();
                if (reach - from > .1) c.beam(i, i % 2 == 0 ? FOAM : YOLK, heart.add(way.mul(from)), heart.add(way.mul(reach)), .5 * (1 - gone));
            }
            double core = 2.4 * out(span(t, -2, 2)) * (1 - in(span(t, 2, 8)));
            if (core > .05) c.model(8, FOAM, heart, core, Quat.axis(new V(.4, 1, .2), t * .35));
            if (t < 22) debris(c, 10, GOLD, 6, heart, .42, .5, t, .62 * (1 - in(span(t, 12, 22))) + .01);
            if (t < 10 && t % 2 == 0) circle(c, Layer.IMPACT, Paint.dust(0xFFE27A, 1.8f), new V(0, .15, 0), V.UP, radius * out(span(t, -1, 9)), 44, 0);
            for (int i = 0; i < 4; i++) {
                // Thrown up, hanging there for a moment, down on the belly, and off.
                double a = i * TAU / 4 + .75, fly = t - i, air = span(fly, 0, 20), run = span(fly, 23, 32), size = 1.1 * out(span(fly, -1, 2)) * (1 - in(span(fly, 27, 32)));
                if (size < .03) continue;
                boolean flying = air < 1;
                double far = .5 + 2.2 * out(air) + 1.6 * run, y = flying ? Math.max(0, 1.2 * (1 - air) + 4 * 4.2 * air * (1 - air)) : run > 0 ? Math.abs(Math.sin(fly * 1.3)) * .25 : 0;
                Pose pose = new Pose().wings(flying ? 2 + Math.sin(t * 2.6 + i) * 3 : .4).gape(flying ? 1 : 0).squash(flying ? -.12 : .5 * Math.exp(-(fly - 20) * .5)).eyes(fly >= 20 && fly < 22 ? 0 : 1);
                chick(c, 40 + i * CHICK, seat.add(VfxMath.polar(far, a, y)), face(a).mul(Quat.axis(SIDE, flying ? Math.sin(air * 9 + i) * .5 : 0)), size, pose);
            }
            if (t == 0) { VfxShapes.burst(c, Layer.IMPACT, ParticleKind.WAX_ON, heart, 46, .42); VfxShapes.burst(c, Layer.BODY, ParticleKind.FIREWORK, heart, 24, .3); c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xFFF0B0), heart); }
        }
        private static void sounds(Canvas c, int age) {
            V high = new V(0, 9, 0);
            if (age == 0) { c.sound(Layer.IMPACT, "item.goat_horn.sound.0", .7f, .6f); c.sound(Layer.IMPACT, "block.bell.resonate", .6f, .6f); }
            if (age >= 14 && age < 32 && age % 6 == 2) { c.soundAt(Layer.IMPACT, high, "entity.chicken.hurt", .9f, .5f); c.soundAt(Layer.BODY, high, "entity.parrot.fly", .8f, .6f); }
            if (age == 36) c.soundAt(Layer.BODY, high, "entity.chicken.ambient", .8f, .5f);
            if (age == 41) c.soundAt(Layer.IMPACT, high, "entity.chicken.death", 1f, .5f);
            if (age == LAND) { c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1f, .6f); c.sound(Layer.IMPACT, "block.wool.fall", 1f, .5f); c.sound(Layer.BODY, "entity.generic.explode", .6f, .6f); }
            if (age == LAND + 12) c.sound(Layer.BODY, "entity.chicken.ambient", .9f, .55f);
            if (age == LAY) { c.sound(Layer.IMPACT, "entity.chicken.egg", 1f, .5f); c.sound(Layer.BODY, "block.note_block.chime", .6f, .9f); }
            if (age == LAY + 9 || age == LAY + 14 || age == LAY + 18) c.sound(Layer.BODY, "entity.turtle.egg_crack", .9f, .6f + (age - LAY) * .03f);
            if (age == BURST) { c.sound(Layer.IMPACT, "entity.firework_rocket.large_blast", .9f, .8f); c.sound(Layer.IMPACT, "entity.turtle.egg_break", 1f, .6f); c.sound(Layer.BODY, "ui.toast.challenge_complete", .4f, 1.4f); }
            if (age == BURST + 4) c.sound(Layer.BODY, "entity.chicken.ambient", .7f, 1.9f);
        }
    }

    // ---- carried by birds

    /** Two chicks hold somebody by the shoulders and flap for their lives. They stay out of the view. */
    static final class Glide extends TrackedEffect {
        Glide(Anchor anchor, int ticks) { super(anchor, ticks + 8, 8); }
        @Override public V direction() { return null; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < 2; i++) {
                int side = i == 0 ? 1 : -1;
                double flap = Math.sin(age * 2.3 + i * .9), up = 2.2 + .06 * flap + (1 - out(span(age, 0, 5))) * 1.6 + in(closing) * 2.4;
                V at = new V(side * (.92 + closing * .8), up, -.3);
                chick(c, i * 8, at, face(-side * .25), .85 * (1 - in(closing)), new Pose().wings(2 + 3 * flap).lean(.15).gape(Math.max(0, flap)).squash(-flap * .12));
                if (closing == 0) c.beam(i * 8 + 6, BEAK, at.add(new V(0, .05, 0)), new V(side * .34, 1.48, -.1), .05);
            }
            if (age % 4 == 0 && closing == 0) { fluff(c, new V(age % 8 == 0 ? .9 : -.9, 2.2, -.3), 1, .04); c.sound(Layer.BODY, "entity.parrot.fly", .35f, 1.5f); }
            if (age == 0) c.sound(Layer.IMPACT, "entity.chicken.hurt", .6f, 1.7f);
        }
    }
    /** A sedan chair of hay on the shoulders of four hens in a hurry. */
    static final class Litter extends TrackedEffect {
        static final int TICKS = 14;
        private static final Look POLE = Look.block("stripped_oak_log[axis=z]");
        Litter(Anchor anchor) { super(anchor, TICKS + 14, 10); }
        @Override public V direction() { return null; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grow = out(span(age, -1, 3)) * (1 - in(closing)), bounce = Math.abs(Math.sin(age * 1.3)) * .08;
            if (grow < .03) return;
            for (int i = 0; i < 2; i++) c.model(i, POLE, new V((i - .5) * 1.1, .62 + bounce, 0), new V(.12, .12, 2.5).mul(grow), Quat.axis(SIDE, Math.sin(age * 1.3) * .05));
            c.model(2, HAY, new V(0, .5 + bounce, 0), new V(.95, .26, 1).mul(grow), Quat.IDENTITY);
            c.model(3, HAY, new V(0, .95 + bounce, -.48), new V(.95, .75, .18).mul(grow), Quat.axis(SIDE, -.18));
            for (int i = 0; i < 4; i++) {
                double x = i % 2 == 0 ? .55 : -.55, z = i < 2 ? .95 : -.95, step = Math.sin(age * 1.5 + i * 1.6);
                runner(c, 4 + i * 10, new V(x, Math.abs(step) * .1, z), face(closing > 0 ? x * closing * 3 : 0), .6 * grow, new Pose().lean(.3).wings(.8 + step * .6).gape(1).eyes(1), age * 1.3 + i);
            }
            if (closing == 0) { for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, new V(0, .4, -1), .1), new V((i - 1) * .5, .1, -1.2)); if (age % 2 == 0) fluff(c, new V(0, .8, -.8), 1, .06); }
            if (age == 0) { dust(c, V.ZERO, 12, .2); fluff(c, new V(0, 1, 0), 14, .2); c.sound(Layer.IMPACT, "item.totem.use", .35f, 1.6f); c.sound(Layer.IMPACT, "entity.chicken.hurt", .9f, 1.1f); }
            if (age < TICKS && age % 3 == 0) c.sound(Layer.BODY, "entity.horse.gallop", .4f, 1.9f);
        }
    }

    // ---- only for demonstrations

    /** Somebody to practise on. 5 slots. */
    static final class Scarecrow implements Effect {
        private final int duration; private final Anchor anchor;
        Scarecrow(int duration) { this(duration, new Anchor(V.ZERO)); }
        /** One that can be thrown about. */
        Scarecrow(int duration, Anchor anchor) { this.duration = duration; this.anchor = anchor; }
        @Override public V offset() { return anchor.offset(); }
        @Override public int duration() { return duration; }
        @Override public void frame(int age, Canvas c) {
            c.model(0, Look.block("stripped_oak_log[axis=y]").shaded(), new V(0, .8, 0), new V(.14, 1.6, .14), Quat.IDENTITY);
            c.model(1, HAY.shaded(), new V(0, 1.05, 0), new V(.62, .72, .4), Quat.IDENTITY);
            c.model(2, Look.block("stripped_oak_log[axis=x]").shaded(), new V(0, 1.22, 0), new V(1.5, .11, .11), Quat.IDENTITY);
            c.model(3, Look.block("carved_pumpkin[facing=south]").shaded(), new V(0, 1.6, 0), .46, Quat.axis(V.UP, Math.PI));
        }
    }
    /** The family on a walk: hens in front, chicks behind, all out of step. Coming from one side and leaving on the other. */
    static final class Parade implements Effect {
        private final int hens, chicks;
        Parade(int hens, int chicks) { this.hens = hens; this.chicks = chicks; }
        @Override public int duration() { return 150; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < hens + chicks; i++) {
                boolean hen = i < hens;
                double way = age * .075 - i * .78 - (i >= hens ? .25 : 0), x = 4.2 - way, size = (hen ? .8 : .72) * smooth(span(x, -4.4, -3.6)) * smooth(span(-x, -4.4, -3.6));
                if (size < .03) continue;
                double step = age * .8 + i * 1.9, z = Math.sin(way * .9) * .5, wobble = Math.sin(step) * .14;
                V at = new V(x, Math.abs(Math.sin(step)) * .07, z);
                Pose pose = new Pose().nod(Math.sin(step * 2) * .12).wings(.1 + .25 * Math.max(0, Math.sin(age * .1 + i))).turn(Math.sin(age * .07 + i * 2) * .5);
                Quat turn = face(-Math.PI / 2 + Math.cos(way * .9) * .35).mul(Quat.axis(V.FORWARD, wobble));
                if (hen) hen(c, i * HEN, at, turn, size, pose.legs(Math.sin(step) * .6, -Math.sin(step) * .6)); else chick(c, hens * HEN + (i - hens) * CHICK, at, turn, size, pose);
            }
            if (age % 24 == 0) c.sound(Layer.BODY, "entity.chicken.ambient", .4f, age % 48 == 0 ? 1f : 1.8f);
        }
    }
}
