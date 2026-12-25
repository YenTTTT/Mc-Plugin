package com.customrpg.talents.series.nature;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Nature never appears, it grows: stems push up, leaves follow, petals open one after the other and drop in the end. */
final class NatureVfx {
    private NatureVfx() {}
    private static final Look MOSS = Look.block("moss_block"), FROG = Look.block("verdant_froglight"), STEM = Look.block("green_concrete_powder"), LEAF = Look.block("lime_concrete_powder"),
            DEEP = Look.block("green_concrete"), POLLEN = Look.block("ochre_froglight"), DIRT = Look.block("rooted_dirt"), WHITE = Look.block("white_concrete"), BARK = Look.block("oak_log[axis=y]");
    /** Every stage has its own blossom: white, yellow, pink. The colour tells how much a plant is worth. */
    private static final Look[] BLOOM = {WHITE, WHITE, Look.block("yellow_concrete"), Look.block("pink_concrete")}, 
            PALE = {WHITE, Look.block("white_concrete_powder"), Look.block("yellow_concrete_powder"), Look.block("pink_concrete_powder")}, HEART = {WHITE, LEAF, Look.block("orange_concrete"), WHITE};
    private static final int[] TINT = {0xFFFFFF, 0xF4FFE8, 0xFFD94A, 0xFF8FC0};
    private static final int FRESH = 0x8CE35A;
    private static final V LEFT = new V(1, 0, 0);

    // ---- leaves and petals

    /** 1 slot. A pointed petal. Tilt 0 stands upright, a quarter turn lies flat and points away from the middle. */
    private static void petal(Canvas c, int slot, Look look, V base, double angle, double tilt, double length) {
        if (length < .03) return;
        V out = VfxMath.polar(1, angle, 0), axis = out.mul(Math.sin(tilt)).add(V.UP.mul(Math.cos(tilt))), face = V.UP.mul(Math.sin(tilt)).sub(out.mul(Math.cos(tilt)));
        leaf(c, slot, look, base.add(axis.mul(length / 2)), axis, face, length);
    }
    /** 1 slot. A flat pointed leaf around its centre. */
    private static void leaf(Canvas c, int slot, Look look, V center, V axis, V face, double length) {
        if (length < .03) return;
        double side = length * .7071;
        c.model(slot, look, center, new V(side, side, .03 + length * .03), orient(axis, face).mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }
    /** 2 slots. A long slim petal with a point. */
    private static void blade(Canvas c, int slot, Look look, V base, V axis, V face, double length, double width) {
        if (length < .05) return;
        V way = axis.unit();
        Quat turn = orient(way, face);
        double body = length - width / 2;
        c.model(slot, look, base.add(way.mul(body / 2)), new V(width, body, .06), turn);
        c.model(slot + 1, look, base.add(way.mul(body)), new V(width * .7071, width * .7071, .058), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }

    // ---- growing plants

    private static final double[] TALL = {0, .42, .95, 1.4};

    /** Up to 9 slots. A plant in the ground at its stage. */
    static void plant(Canvas c, MarkField.Spot spot, int age) { grown(c, spot, age, 1); }
    /** The same plant on the head of an enemy, smaller and without a stem. */
    static void rider(Canvas c, MarkField.Spot spot, int age) {
        int s = spot.count;
        double grow = pop(span(spot.since, 0, 8)), size = Math.clamp(spot.width / .6, .8, 2), nod = Math.sin(age * .13 + spot.seed % 7) * .1;
        V top = new V(0, spot.height + .02, 0);
        for (int i = 0; i < 2; i++) petal(c, i, LEAF, top, i * Math.PI + .6, 1.15 + nod, (s == 1 ? .34 * grow : .34 + .05 * s) * size);
        V crown = top.add(new V(nod * .3, (.1 + .08 * s) * size, 0));
        if (s == 1) column(c, 2, FROG, top, new V(nod, 1, 0), .22 * grow * size, .07 * size, 0);
        else flower(c, 2, s, crown, spot, .42 * size, spot.seed % 5);
        sparkle(c, spot, crown);
    }
    private static void grown(Canvas c, MarkField.Spot spot, int age, double size) {
        int s = spot.count;
        double grow = pop(span(spot.since, 0, 9)), tall = (TALL[s - 1] + (TALL[s] - TALL[s - 1]) * grow) * size, turn = spot.seed % 7;
        V lean = new V(Math.sin(age * .08 + turn) * .07, 1, Math.cos(age * .06 + turn) * .07).unit();
        column(c, 0, STEM, V.ZERO, lean, tall, (.08 + .03 * s) * size, turn);
        // Leaves come a moment after the stem.
        double fresh = pop(span(spot.since, 3, 11));
        for (int i = 0; i < 2; i++) petal(c, 1 + i, i == 0 ? LEAF : DEEP, lean.mul(tall * (s == 1 ? .95 : .3 + .2 * i)), turn + i * 2.7, s == 1 ? .75 : 1.1, (s == 1 ? .5 * grow : .5 + .14 * (s - 2 + fresh)) * size);
        if (s > 1) flower(c, 3, s, lean.mul(tall), spot, .78 * size, turn);
        sparkle(c, spot, lean.mul(tall));
        if (spot.since == 0) {
            if (s == 1) for (int i = 0; i < 8; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "moss_block"), VfxMath.polar(.2, i * .8, .05));
            c.sound(Layer.BODY, s == 1 ? "block.azalea.place" : s == 2 ? "block.big_dripleaf.tilt_up" : "block.flowering_azalea.place", .5f, .8f + .25f * s);
        }
    }
    /** 2 slots as a bud, 6 as a flower that opens petal by petal. */
    private static void flower(Canvas c, int slot, int stage, V at, MarkField.Spot spot, double length, double turn) {
        if (stage == 2) {
            double swell = pop(span(spot.since, 2, 10));
            c.model(slot, BLOOM[2], at.add(new V(0, length * .3, 0)), new V(.4 * length, .62 * length, .4 * length).mul(swell + .02), Quat.axis(V.UP, turn));
            c.model(slot + 1, LEAF, at.add(new V(0, length * .12, 0)), new V(.46 * length, .3 * length, .46 * length).mul(swell + .02), Quat.axis(V.UP, turn + .78));
            return;
        }
        for (int i = 0; i < 5; i++) petal(c, slot + i, i % 2 == 0 ? BLOOM[3] : PALE[3], at, turn + i * Math.PI * .4, .15 + 1.05 * pop(span(spot.since, 2 + i * 2, 8 + i * 2)), length);
        double core = length * .34 * out(span(spot.since, 2, 8)) + .01;
        c.model(slot + 5, POLLEN, at.add(new V(0, length * .1, 0)), new V(core, core * .6, core), Quat.axis(V.UP, turn));
    }
    private static void sparkle(Canvas c, MarkField.Spot spot, V at) {
        if (spot.since > 2) { if (spot.count == 3 && spot.since % 14 == 5) c.point(Layer.DECORATION, Paint.dust(TINT[3], .7f), at.add(new V(0, .3, 0))); return; }
        for (int i = 0; i < 4; i++) c.point(Layer.OUTLINE, Paint.dust(spot.count == 1 ? FRESH : TINT[spot.count], .9f), at.add(scatter(spot.seed + spot.since, i).mul(.35)));
    }

    /** Plants of a demonstration. The three times say when they sprout, bud and open. */
    static final class Bed implements Effect {
        private final List<MarkField.Spot> spots; private final int life; private final int[] at;
        Bed(List<V> places, int life, int... at) { this.life = life; this.at = at; spots = new ArrayList<>(); for (V place : places) spots.add(new MarkField.Spot(place, 11 + spots.size() * 5L)); }
        @Override public int duration() { return life; }
        @Override public int modelBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < spots.size(); i++) {
                MarkField.Spot spot = spots.get(i);
                int t = age - i * 3, s = t >= at[2] ? 3 : t >= at[1] ? 2 : t >= at[0] ? 1 : 0;
                if (s == 0) continue;
                spot.count = s; spot.since = t - at[s - 1];
                grown(c.child(i, spot.at, null), spot, age, 1);
            }
        }
    }

    // ---- the bloom

    /** Where a plant opens, how far it has grown, and the height of the enemy that carries it, 0 for the ground. */
    record Bud(V at, int stage, double height) {}
    /** Buds swell, snap open one after the other and drop their petals. In a harvest a garland runs from each to the next. */
    static final class Blossoms implements Effect {
        static final int GAP = 3, OPEN = 5;
        private static final int LIFE = 24, SHORT = 18;
        private final int life; private final List<Bud> buds; private final V[] places; private final double reach; private final boolean chained, crowd;
        Blossoms(List<Bud> buds, double reach, boolean chained) { this.buds = buds; this.reach = reach; this.chained = chained; crowd = buds.size() > 3; life = crowd ? SHORT : LIFE; places = buds.stream().map(Bud::at).toArray(V[]::new); }
        /** Carriers move, so the clock corrects the place in the tick a flower opens. */
        void place(int index, V local) { places[index] = local; }
        @Override public int duration() { return OPEN + (buds.size() - 1) * GAP + life; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < buds.size(); i++) {
                int t = age - i * GAP - OPEN;
                if (chained && i > 0) garland(c, 800 + i * 2, places[i - 1], places[i], t);
                if (t < -OPEN) waiting(c, i * 16, buds.get(i), places[i]);
                else if (t < life) single(c, i * 16, buds.get(i), places[i], t);
            }
        }
        /** 2 slots. Those whose turn has not come keep standing as they were. */
        private void waiting(Canvas c, int slot, Bud bud, V at) {
            double tall = bud.height > 0 ? bud.height + .1 : TALL[bud.stage];
            c.model(slot, BLOOM[bud.stage], at.add(new V(0, tall + .12, 0)), bud.height > 0 ? new V(.24, .3, .24) : new V(.34, .44, .34), Quat.axis(V.UP, slot));
            if (bud.height == 0) column(c, slot + 1, STEM, at, V.UP, tall, .14, slot);
        }
        private void single(Canvas c, int slot, Bud bud, V at, int t) {
            int s = bud.stage, petals = 6;
            double turn = slot * .37, swell = span(t, -OPEN, 0);
            V low = at.add(new V(0, .1, 0));
            if (t < 0) {
                // Closed and pressing outward: the last moment before it bursts.
                double tall = .55 + .75 * in(swell), squeeze = .28 - .2 * swell;
                for (int i = 0; i < petals; i++) petal(c, slot + i, i % 2 == 0 ? BLOOM[s] : PALE[s], low.add(VfxMath.polar(.16 + .3 * in(swell), turn + i * Math.PI * 2 / petals, 0)), turn + i * Math.PI * 2 / petals, squeeze, tall);
                if (t == -OPEN) c.soundAt(Layer.WARNING, at, "block.big_dripleaf.tilt_down", .5f, 1.5f);
                return;
            }
            double open = pop(span(t, -1, 4)), wilt = in(span(t, life * .4, life)), length = reach * (1 - .85 * wilt);
            for (int i = 0; i < petals; i++) {
                double a = turn + i * Math.PI * 2 / petals;
                // The petals lie just above each other so their faces never fight.
                // Every second petal is paler, shorter and lies on top, so the flower keeps its shape from afar.
                boolean upper = i % 2 == 1;
                petal(c, slot + i, upper ? PALE[s] : BLOOM[s], low.add(VfxMath.polar(.1 + 1.1 * wilt, a, (upper ? .1 : 0) + .012 * i + .25 * swell(wilt))), a + wilt * .8, .2 + (upper ? 1.1 : 1.24) * open - .5 * swell(wilt), length * (upper ? .84 : 1));
            }
            if (!crowd) {
                if (s > 1) for (int i = 0; i < 5; i++) {
                    double a = turn + .5 + i * Math.PI * .4;
                    petal(c, slot + 6 + i, s == 3 ? HEART[3] : HEART[2], low.add(new V(0, .1 + .01 * i, 0)), a, .1 + (1.02 - .12 * Math.sin(t * .5)) * pop(span(t, 1, 7)), reach * .52 * out(span(t, 0, 4)) * (1 - in(span(t, 10, 20))));
                }
                // Loose petals are thrown up and sail down.
                for (int i = 0; i < (s == 3 ? 3 : 1); i++) {
                    double a = turn + i * 2.1 + .4, u = t / (double) life;
                    V fly = at.add(VfxMath.polar(.6 + reach * .95 * out(u), a + u, .5 + 5.2 * u - 5.4 * u * u));
                    leaf(c, slot + 12 + i, BLOOM[s], fly, scatter(c.seed(), i + slot), VfxMath.rotate(V.UP, LEFT, t * .5 + i), .5 * (1 - in(u)));
                }
            }
            double core = (.42 + .12 * s) * pop(span(t, 0, 5)) * (1 - in(span(t, life * .5, life - 1)));
            if (core > .03) c.model(slot + 11, POLLEN, at.add(new V(0, .22 + .25 * core, 0)), new V(core, core * .5, core), Quat.axis(V.UP, t * .1 + slot));
            if (t == 0) {
                V heart = at.add(new V(0, .5, 0));
                burst(c, Layer.IMPACT, s == 3 ? ParticleKind.CHERRY : ParticleKind.GROWTH, heart, crowd ? 8 : 16, .1);
                for (int i = 0; i < 6 + 4 * s; i++) c.point(Layer.BODY, Paint.trail(TINT[s], scatter(c.seed() + slot, i).scale(new V(reach, 1.2, reach)).add(new V(0, 1, 0)), 10), heart);
                c.soundAt(Layer.IMPACT, at, "block.flowering_azalea.break", Math.min(1, .6f + .13f * s), 1.35f - .2f * s);
                c.soundAt(Layer.BODY, at, "block.beehive.enter", .4f, 1.7f);
                if (s == 3) c.soundAt(Layer.BODY, at, "block.amethyst_block.chime", .6f, .9f + .07f * (slot / 16 % 6));
            }
            if (t < 4) circle(c, Layer.OUTLINE, Paint.dust(TINT[s], 1.1f), low, V.UP, reach * out(span(t, -1, 4)), crowd ? 12 : 22, t * .2);
        }
        /** 2 slots. A vine that shoots from one flower to the next and arrives as that one opens. */
        private void garland(Canvas c, int slot, V from, V to, int t) {
            double run = out(span(t, -OPEN - 1, 0)), width = .24 * (1 - in(span(t, 2, 10)));
            V a = from.add(new V(0, .5, 0)), b = to.add(new V(0, .5, 0)), middle = a.lerp(b, .5).add(new V(0, .75, 0));
            if (t < -OPEN || width < .01 || b.sub(a).length() < .3) return;
            V first = a.lerp(middle, Math.min(1, run * 2)), second = middle.lerp(b, Math.max(0, run * 2 - 1));
            c.beam(slot, DEEP, a, first, width);
            if (run > .5) c.beam(slot + 1, LEAF, middle, second, width * .85);
            if (t >= -1 && t <= 1) for (int i = 1; i < 8; i++) { double u = i / 8.0; c.point(Layer.OUTLINE, Paint.of(ParticleKind.CHERRY), (u < .5 ? a.lerp(middle, u * 2) : middle.lerp(b, u * 2 - 1)).add(scatter(c.seed() + i, slot).mul(.2))); }
        }
    }

    // ---- skills

    /** Three winged seeds spin through the air like maple keys and dig in one after the other. */
    static final class Throw implements Effect {
        private static final int FLIGHT = 12;
        static int landing(int index) { return FLIGHT + index * 2; }
        private final List<V> holes;
        Throw(List<V> holes) { this.holes = holes; }
        @Override public int duration() { return landing(holes.size() - 1) + 10; }
        @Override public double extent() { return 28; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < holes.size(); i++) {
                V hand = new V(-.45, 1.1, .5), hole = holes.get(i);
                int start = i * 2, t = age - start;
                if (t < 0) continue;
                if (t <= FLIGHT) {
                    double u = t / (double) FLIGHT, rise = 1.6 + hole.sub(hand).length() * .13;
                    V at = hand.lerp(hole, u).add(new V((i - 1) * 1.2 * swell(u), rise * 4 * u * (1 - u) * .8, 0));
                    double spin = age * 1.1 + i * 2, size = .5 + .5 * out(span(t, 0, 4));
                    c.model(i * 4, DIRT, at, .26 * size, Quat.axis(new V(.4, 1, .2), spin));
                    for (int w = 0; w < 2; w++) petal(c, i * 4 + 1 + w, w == 0 ? LEAF : FROG, at.add(new V(0, .08, 0)), spin + w * Math.PI, 1.15, .62 * size);
                    c.point(Layer.BODY, Paint.dust(FRESH, .9f), at);
                    if (t == 0) c.sound(Layer.BODY, "item.bone_meal.use", .7f, 1.1f + i * .15f);
                    continue;
                }
                int k = t - FLIGHT;
                debris(c, 20 + i * 5, MOSS, 5, hole, .09, .22, k, .2 * (1 - span(k, 4, 10)) + .01);
                if (k == 1) {
                    for (int p = 0; p < 10; p++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "rooted_dirt"), hole.add(VfxMath.polar(.25, p * .63, .1)));
                    c.soundAt(Layer.IMPACT, hole, "block.composter.fill_success", .7f, .9f + i * .12f);
                    c.soundAt(Layer.BODY, hole, "block.rooted_dirt.place", .6f, 1.1f);
                }
            }
        }
    }

    /** A swing of the arm sends five long petals out; they open like a fan and flutter down at the end. */
    static final class Petals implements Effect {
        static final int FLIGHT = 9;
        private static final int COUNT = 5;
        /** Share of the range that is covered at a tick. */
        static double way(double t) { return out(span(t, 0, FLIGHT + 2)); }
        private final double range, half;
        Petals(double range, double degrees) { this.range = range; half = Math.toRadians(degrees / 2); }
        @Override public int duration() { return FLIGHT + 15; }
        @Override public void frame(int age, Canvas c) {
            // The arc of the arm, below the eyes.
            double cut = 1 - in(span(age, 1, 7));
            if (cut > 0) crescent(c, 40, BLOOM[3], new V(0, -.62, 0), new V(.18, 1, 0), V.FORWARD, 1.25 + .9 * out(span(age, 0, 6)), 50 + 80 * out(span(age, 0, 4)), 6, .3 * cut);
            double fall = span(age, FLIGHT + 1, FLIGHT + 15);
            for (int i = 0; i < COUNT; i++) {
                double side = (i - (COUNT - 1) / 2.0) / ((COUNT - 1) / 2.0), a = side * (half - .07) * (.35 + .65 * out(span(age, 0, 7)));
                double far = .9 + (range - 1.1 - .5 * Math.abs(side)) * way(age), sway = Math.sin(fall * 9 + i * 1.7);
                V out = VfxMath.polar(1, a, 0), flat = VfxMath.polar(far, a, -.5 + .22 * swell(far / range) + .05 * i);
                V at = flat.add(new V(sway * .35 * fall, -1.0 * fall * fall, 0));
                // In flight the petal is a blade that rolls around its way; afterwards it is only a petal again.
                double roll = age * .75 + i * 1.2, size = (1 - in(span(fall, .4, 1))) * out(span(age, -2, 3));
                V face = fall == 0 ? VfxMath.rotate(V.UP, out, roll) : new V(sway * .6, 1, .3);
                V axis = fall == 0 ? out : VfxMath.rotate(out, V.UP, sway * .9);
                blade(c, i * 4, BLOOM[3], at.sub(axis.mul(.55)), axis, face, 1.25 * size, .46 * size);
                blade(c, i * 4 + 2, WHITE, at.sub(axis.mul(.62)).add(face.unit().mul(.02)), axis, face, .75 * size, .2 * size);
                if (age > 0 && age <= FLIGHT) {
                    c.point(Layer.OUTLINE, Paint.dust(TINT[3], .9f), at.sub(out.mul(.9)));
                    if ((age + i) % 2 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.CHERRY), at.sub(out.mul(.5)));
                }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", .5f, 1.5f); c.sound(Layer.BODY, "block.cherry_leaves.break", 1f, 1.2f); }
            if (age == FLIGHT) c.soundAt(Layer.BODY, new V(0, 0, range), "block.pink_petals.break", .7f, 1.3f);
        }
    }

    /** A thorny vine that swims through the ground like a worm, jaws of petals in front. */
    static final class Vine implements Effect {
        static final double STEP = .6;
        static final int WINDUP = 5;
        private static final int JOINTS = 12;
        private static final double LINK = .52, WAVE = .9;
        private record Coil(V at, double height, int from, int ticks) {}
        private final List<V> track; private final double length; private final List<Coil> coils = new ArrayList<>(); private int age;
        Vine(List<V> track) { this.track = track; length = (track.size() - 1) * STEP; }
        /** Winds thorns around somebody who is held, for at most three. */
        void hold(V local, double height, int ticks) { if (coils.size() < 3) coils.add(new Coil(local, Math.min(height, 2.6), age, ticks)); }
        @Override public int duration() { return WINDUP + track.size() + (int) (JOINTS * LINK / STEP) + 24; }
        @Override public double extent() { return 24; }
        @Override public int modelBudget() { return 60; }
        private V at(double s) {
            double p = Math.clamp(s / STEP, 0, track.size() - 1.0); int i = Math.min((int) p, track.size() - 2);
            // It leaves the ground at once, dives every few blocks, and goes under for good at the end.
            double wave = Math.abs(Math.sin((s + .2) * WAVE)) * 1.45 - .35, side = Math.sin(s * .8) * .22;
            return track.get(i).lerp(track.get(i + 1), p - i).add(new V(side, s > length - .3 ? -.5 : wave, 0));
        }
        @Override public void frame(int age, Canvas c) {
            V hole = track.getFirst();
            this.age = age;
            for (int k = 0; k < coils.size(); k++) {
                Coil coil = coils.get(k);
                double t = age - coil.from, grip = out(span(t, 0, 5)) * (1 - in(span(t, Math.min(coil.ticks, duration() - coil.from) - 5, Math.min(coil.ticks, duration() - coil.from))));
                if (grip < .03) continue;
                V previous = coil.at.add(VfxMath.polar(.75, k, 0));
                for (int i = 1; i <= 6; i++) {
                    V next = coil.at.add(VfxMath.polar(.75 - .05 * i, k + i * 1.15 * grip, coil.height * .68 * i / 6 * grip));
                    c.beam(60 + k * 8 + i, i % 2 == 0 ? MOSS : DEEP, previous, next, .16 * grip);
                    previous = next;
                }
            }
            if (age < WINDUP) {
                double push = age / (double) WINDUP;
                for (int i = 0; i < 4; i++) c.model(50 + i, i % 2 == 0 ? MOSS : DIRT, hole.add(VfxMath.polar(.32, i * 1.57 + .4, .05 + .2 * push)), .3 + .2 * push, Quat.axis(new V(1, .3, i), push * .7 + i));
                if (age == 0) { c.sound(Layer.WARNING, "block.roots.break", .9f, .6f); c.sound(Layer.WARNING, "block.moss.break", .8f, .6f); }
                return;
            }
            double head = (age - WINDUP) * STEP, fade = 1 - in(span(age, duration() - 10, duration()));
            debris(c, 50, MOSS, 6, hole, .1, .25, age - WINDUP, .24 * (1 - span(age, WINDUP + 6, WINDUP + 13)) + .01);
            for (int i = 0; i < JOINTS; i++) {
                double front = head - i * LINK, back = front - LINK * 1.12;
                if (front <= 0 || back >= length) continue;
                V a = at(Math.max(0, back)), b = at(Math.min(length, front));
                if (a.y() < -.25 && b.y() < -.25 || b.sub(a).length() < .05) continue;
                double thick = (.6 - .033 * i) * fade;
                c.beam(i, MOSS, a, b, thick);
                // Thorns lean back, left and right in turn.
                V way = b.sub(a).unit(), out = VfxMath.rotate(V.UP, way, i % 2 == 0 ? .75 : -.75);
                if (i > 0 && i % 4 != 3) column(c, 14 + i, LEAF, a.lerp(b, .5).add(out.mul(thick * .4)), out.sub(way.mul(.6)), .5 * fade, .14, .78);
                else if (i > 0) leaf(c, 14 + i, LEAF, a.lerp(b, .5).add(out.mul(.45)), out.sub(way.mul(.4)), way, .62 * fade);
            }
            if (head < length + .5) {
                V nose = at(Math.min(length, head)), way = nose.sub(at(head - .35)).unit();
                double bite = .42 + .38 * Math.abs(Math.sin(age * .9));
                Quat turn = Quat.stand(way);
                for (int i = 0; i < 4; i++) {
                    V out = turn.rotate(VfxMath.polar(1, i * Math.PI / 2 + .78, 0)), axis = way.mul(Math.cos(bite)).add(out.mul(Math.sin(bite)));
                    blade(c, 30 + i * 2, BLOOM[3], nose.add(out.mul(.1)), axis, out.mul(-1), 1.05, .5);
                }
                c.model(40, POLLEN, nose.add(way.mul(.18)), .26, turn);
                V floor = new V(nose.x(), track.get(Math.clamp((int) (head / STEP), 0, track.size() - 1)).y() + .1, nose.z());
                // Earth flies where it breaks in or out.
                if (Math.abs(nose.y() - floor.y()) < .45) {
                    for (int i = 0; i < 7; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "moss_block" : "rooted_dirt"), floor.add(VfxMath.polar(.35, i, 0)));
                    if (age % 2 == 0) c.soundAt(Layer.BODY, floor, "block.rooted_dirt.break", .8f, .8f);
                }
                c.point(Layer.BODY, Paint.of(ParticleKind.GROWTH), nose);
                if (age % 4 == 0) c.soundAt(Layer.BODY, nose, "block.vine.step", .9f, .7f);
            }
            // Ferns stay where the vine has passed.
            for (int i = 0; i < 5; i++) {
                double s = 1.6 + i * Math.PI / WAVE * .72, since = age - WINDUP - s / STEP - 2;
                if (s > length || since < 0) continue;
                double tall = .7 * pop(span(since, 0, 6)) * fade;
                V place = track.get(Math.min(track.size() - 1, (int) Math.round(s / STEP))).add(new V(i % 2 == 0 ? .45 : -.45, 0, 0));
                if (tall > .03) c.model(42 + i, Look.block("fern"), place.add(new V(0, tall / 2, 0)), tall, Quat.axis(V.UP, i));
            }
        }
    }

    /** A small cloud that gathers, rains on a round patch and thins out. */
    static final class Rain extends TrackedEffect {
        static final int TAIL = 10;
        private static final Look CLOUD = Look.block("white_wool"), BELLY = Look.block("light_gray_wool"), WATER = Look.block("light_blue_stained_glass");
        private final double radius;
        Rain(Anchor anchor, double radius, int duration) { super(anchor, duration, TAIL); this.radius = radius; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < 10; i++) {
                // Small puffs around a flat belly, the middle ones piled up.
                boolean belly = i < 3;
                double a = i * 2.4 + .5, far = belly ? radius * .26 : i == 9 ? 0 : radius * (.24 + .07 * (i - 3)), gather = out(span(age, i * .7, 8 + i * .7)), size = (belly ? 1.5 : i == 9 ? 1.5 : 1.45 - .12 * (i - 3)) * radius / 4 * gather * (1 - in(closing));
                V at = VfxMath.polar(far * (1 + 1.2 * (1 - gather)), a + age * .004, (belly ? 4.1 : i == 9 ? 5 : 4.75 - .09 * (i - 3)) + .07 * Math.sin(age * .07 + i) + closing);
                if (size > .03) c.model(i, belly ? BELLY : CLOUD, at, new V(size * 1.3, size * (belly ? .5 : .8), size * 1.1), Quat.axis(V.UP, a).mul(Quat.axis(V.FORWARD, .12 * jitter(7, i))));
            }
            // Long drops fall in turn, each on its own beat.
            if (closing == 0 && age > 8) for (int i = 0; i < 9; i++) {
                double u = ((age + i * 5) % 11) / 10.0, spread = radius * Math.sqrt(noise(c.seed() + (age + i * 5) / 11, i)), a = noise(c.seed() + (age + i * 5) / 11, i + 30) * Math.PI * 2;
                V low = VfxMath.polar(spread * .9, a, 0);
                if (u < 1) column(c, 10 + i, WATER, low.add(new V(0, 3.4 * (1 - u) + .05, 0)), V.UP, .85, .1, i);
                else for (int p = 0; p < 3; p++) c.point(Layer.BODY, Paint.of(ParticleKind.SPLASH), low.add(new V(0, .1, 0)));
            }
            // Grass shoots up around the edge: that is how far the rain reaches.
            for (int i = 0; i < 6; i++) {
                double tall = .62 * pop(span(age, 6 + i * 2, 14 + i * 2)) * (1 - in(closing));
                if (tall > .03) c.model(20 + i, i % 2 == 0 ? Look.block("fern") : Look.block("flowering_azalea"), VfxMath.polar(radius, i * Math.PI / 3 + .4, tall * .45), tall, Quat.axis(V.UP, i * 1.3));
            }
            if (age % 3 == 0) for (int i = 0; i < 4; i++) { V at = VfxMath.polar(radius * noise(c.seed() + age, i), noise(c.seed() + age, i + 9) * 6.3, 3.6); c.point(Layer.DECORATION, Paint.moving(ParticleKind.SPLASH, new V(0, -1, 0), .3), at.sub(new V(0, 3.4, 0))); }
            if (age % 20 == 19 && closing == 0) circle(c, Layer.OUTLINE, Paint.of(ParticleKind.GROWTH), new V(0, .3, 0), V.UP, radius * .6, 10, age);
            if (age == 0) { c.sound(Layer.IMPACT, "block.big_dripleaf.tilt_up", .8f, .7f); c.sound(Layer.BODY, "entity.breeze.idle_air", .4f, .8f); }
            if (age % 18 == 6 && closing == 0) c.sound(Layer.BODY, "weather.rain", .28f, 1.5f);
        }
    }

    /** The ground bulges, a huge cap shoots out, and everything on it bounces like on a drum. */
    static final class Mushroom extends TrackedEffect {
        static final int POP = 10, BEAT = 26, LIFE = 92;
        private static final int TAIL = 12;
        private static final Look RED = Look.block("red_mushroom_block[down=true,east=true,north=true,south=true,up=true,west=true]"), FLESH = Look.block("mushroom_stem[down=true,east=true,north=true,south=true,up=true,west=true]"), DOT = Look.block("white_wool");
        private final double radius; private int presses, pressed = -99;
        Mushroom(Anchor anchor, double radius) { super(anchor, LIFE + TAIL, TAIL); this.radius = radius; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != presses) { presses = anchor.phase; pressed = age; c.sound(Layer.IMPACT, "entity.slime.jump", .7f, 1.1f); }
            if (age < POP) {
                double push = in(age / (double) POP), shake = Math.sin(age * 2.4) * .06;
                for (int i = 0; i < 6; i++) c.model(30 + i, i % 2 == 0 ? MOSS : DIRT, VfxMath.polar(radius * .5, i * 1.047, -.15 + .4 * push + shake * (i % 2 == 0 ? 1 : -1)), radius * .42 * (.6 + .5 * push), Quat.axis(new V(Math.cos(i), .2, Math.sin(i)), .35 * push + i));
                circle(c, Layer.WARNING, Paint.dust(0xE0483A, 1f), new V(0, .12, 0), V.UP, radius, 20, age * .1);
                if (age == 0) c.sound(Layer.WARNING, "block.rooted_dirt.break", 1f, .6f);
                if (age == 5) c.sound(Layer.WARNING, "block.fungus.place", 1f, .6f);
                return;
            }
            int t = age - POP, beat = t < BEAT * 3 ? t % BEAT : 99, next = t < BEAT * 2 + 1 ? BEAT - beat : 99;
            // Pressed flat before each beat, then stretched, then it trembles out.
            double wobble = beat > 60 ? 0 : Math.cos(beat * .75) * Math.exp(-beat * .17) * (t < BEAT ? .55 : .42);
            if (next <= 5) wobble = -.38 * Math.sin((6 - next) / 6.0 * Math.PI / 2);
            int since = age - pressed;
            if (since < 18) wobble = -Math.cos(since * .8) * Math.exp(-since * .2) * .45;
            double up = pop(span(t, -1, 5)) * (1 - in(closing)), tall = .72 * up * (1 + wobble), wide = (1 - wobble * .28) * (.5 + .5 * Math.min(1, up)) * (1 - .5 * closing);
            if (up < .04) return;
            double r = radius * wide;
            column(c, 0, FLESH, new V(0, -.1, 0), V.UP, 1.0 * tall, r * .75, 0);
            for (int i = 0; i < 2; i++) c.model(1 + i, FLESH, new V(0, .76 * tall, 0), new V(r * 1.25, .12, r * 1.25), Quat.axis(V.UP, i * Math.PI / 4 + .2));
            octagon(c, 3, r * .98, .92 * tall, .26 * tall);
            octagon(c, 7, r * .78, 1.16 * tall, .26 * tall);
            c.model(11, RED, new V(0, 1.38 * tall, 0), new V(r * .84, .22 * tall, r * .84), Quat.axis(V.UP, .6));
            c.model(12, DOT, new V(0, 1.49 * tall, 0), new V(r * .36, .08, r * .36), Quat.axis(V.UP, .2));
            for (int i = 0; i < 6; i++) c.model(13 + i, DOT, VfxMath.polar(r * (i % 2 == 0 ? .62 : .88), i * 1.047 + .3, (i % 2 == 0 ? 1.3 : 1.06) * tall), new V(r * .24, .08, r * .2), Quat.axis(V.UP, i * 1.047 + .3));
            debris(c, 40, MOSS, 8, V.ZERO, .16, .34, t, .34 * (1 - span(t, 8, 16)) + .01);
            if (beat == 0 && t < BEAT * 3) {
                wave(c, Layer.IMPACT, ParticleKind.POOF, new V(0, .8, 0), 14, .16);
                for (int i = 0; i < 14; i++) c.point(Layer.BODY, Paint.trail(0xFFE9D2, VfxMath.polar(radius * .7, i * .45, 1.6 + noise(c.seed() + t, i)), 14), VfxMath.polar(radius * .6, i * .45, 1));
                c.sound(Layer.IMPACT, t == 0 ? "entity.slime.squish" : "entity.slime.jump", 1f, t == 0 ? .6f : .75f);
                c.sound(Layer.BODY, "block.fungus.break", .8f, .7f);
            }
            if (age % 8 == 0 && closing == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.WHITE_ASH), VfxMath.polar(radius * .7, age, 1.5));
        }
        /** 4 slots. Four crossed bars with one outline: a true octagon instead of a star. */
        private static void octagon(Canvas c, int slot, double reach, double y, double height) {
            for (int i = 0; i < 4; i++) c.model(slot + i, RED, new V(0, y + .004 * i, 0), new V(reach * 1.85, height, reach * 1.85 * .4142), Quat.axis(V.UP, i * Math.PI / 4));
        }
    }

    /** A wandering funnel of leaves. Its blossoms show the stage of the largest plant it has met. */
    static final class Whirl extends TrackedEffect {
        static final double WIDTH = 2;
        private static final int LEAVES = 12, TURNS = 9;
        private static final Look RIBBON = Look.block("lime_stained_glass"), WIND = Look.block("white_stained_glass");
        private static final Look[] GREENS = {LEAF, DEEP, Look.block("lime_concrete"), Look.block("azalea_leaves")};
        Whirl(Anchor anchor, int duration) { super(anchor, duration, 14); }
        private static double wide(double y) { return .35 + (WIDTH - .45) * Math.pow(y / 3.3, 1.3); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double open = out(span(age, 0, 10)), loose = in(closing);
            for (int i = 0; i < LEAVES; i++) {
                // Leaves climb in spirals and start again at the foot; near the ground they run faster.
                double climb = (i * .618 + age * .016) % 1, y = .15 + 3.1 * climb * open, speed = age * (.42 - .16 * climb) + i * 2.4;
                V at = VfxMath.polar((wide(y) + .2) * (.4 + .6 * open) + loose * 1.8, speed, y - loose * (y - .1) * .8);
                boolean blossom = i % 2 == 0;
                double size = (blossom ? .95 : .75) * open * swell(.15 + .75 * climb) * (1 - in(span(closing, .5, 1)));
                leaf(c, i, blossom ? BLOOM[Math.clamp(anchor.phase, 1, 3)] : GREENS[i / 2 % 4], at, VfxMath.polar(1, speed + Math.PI / 2, .25), VfxMath.polar(1, speed + Math.sin(age * .4 + i) * .6, .4), size);
            }
            // Two ribbons wind up from the ground and widen: the shape of the funnel.
            double width = (1 - closing) * open;
            if (width > .03) for (int k = 0; k < 2; k++) {
                V previous = null;
                for (int i = 0; i <= TURNS; i++) {
                    double u = i / (double) TURNS, y = .08 + 3 * u * open, angle = age * .36 + k * Math.PI + u * 6.4;
                    V at = VfxMath.polar(wide(y), angle, y);
                    if (previous != null) {
                        V along = at.sub(previous);
                        c.model(20 + k * 10 + i, k == 0 ? RIBBON : WIND, previous.lerp(at, .5), new V(.05, (.15 + .75 * u * (1.15 - .5 * u)) * width, along.length() * 1.06), Quat.look(along, V.UP));
                    }
                    previous = at;
                }
            }
            if (age % 2 == 0 && closing == 0) {
                c.point(Layer.OUTLINE, Paint.dust(TINT[Math.clamp(anchor.phase, 1, 3)], .9f), VfxMath.polar(WIDTH, -age * .5, .15));
                c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "moss_block"), VfxMath.polar(.6, age, .1));
            }
            if (age % 10 == 0 && closing == 0) circle(c, Layer.OUTLINE, Paint.dust(FRESH, .8f), new V(0, .1, 0), V.UP, WIDTH, 14, age);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.breeze.whirl", .7f, .9f); c.sound(Layer.BODY, "block.azalea_leaves.break", 1f, .8f); }
            if (age % 14 == 10 && closing == 0) c.sound(Layer.BODY, "block.cherry_leaves.hit", .9f, .9f + .1f * anchor.phase);
        }
    }

    /** Roots break the ground, a trunk follows, branches, a crown in blossom; in the end autumn takes it apart. */
    static final class Tree implements Effect {
        static final int ROOTS = 8, TRUNK = 22, CROWN = 52, LASH = 66, BEAT = 18, LASHES = 6, FALL = 188;
        private static final int AUTUMN = 160, END = 222, ARMS = 6, LUMPS = 12;
        private static final double HEIGHT = 6.6;
        private static final Look[] SPRING = {Look.block("cherry_leaves"), Look.block("flowering_azalea_leaves"), Look.block("azalea_leaves")},
                GOLD = {Look.block("orange_concrete_powder"), Look.block("yellow_concrete_powder"), Look.block("red_concrete_powder")};
        private final double radius;
        Tree(double radius) { this.radius = radius; }
        @Override public int duration() { return END; }
        @Override public double extent() { return 26; }
        @Override public int modelBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            double sink = in(span(age, FALL + 8, END)), wither = 1 - sink;
            roots(c, age, wither);
            if (age >= TRUNK - 2) trunk(c, age, wither);
            if (age >= CROWN - 14) crown(c, age);
            if (age < TRUNK) {
                circle(c, Layer.WARNING, Paint.dust(FRESH, 1.3f), new V(0, .1, 0), V.UP, radius * out(span(age, 0, ROOTS)), 30, age * .05);
                if (age == 0) { c.sound(Layer.WARNING, "entity.warden.heartbeat", 1f, .5f); c.sound(Layer.WARNING, "block.rooted_dirt.break", 1f, .5f); }
                if (age == ROOTS) { c.sound(Layer.IMPACT, "block.roots.break", 1f, .5f); c.sound(Layer.IMPACT, "block.wood.break", 1f, .6f); }
                if (age > ROOTS) for (int i = 0; i < 5; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "rooted_dirt"), VfxMath.polar(1.2 * noise(c.seed() + age, i), i * 1.3, .2));
            }
            if (age == TRUNK) {
                c.shake(12);
                wave(c, Layer.IMPACT, ParticleKind.POOF, new V(0, .3, 0), 26, .35);
                c.sound(Layer.IMPACT, "entity.generic.explode", .7f, .6f); c.sound(Layer.IMPACT, "entity.creaking.spawn", 1f, .7f);
            }
            if (age > TRUNK && age < CROWN && age % 6 == 0) c.sound(Layer.BODY, "block.wood.step", 1f, .6f + age * .006f);
            if (age == CROWN) {
                for (int i = 0; i < 40; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.CHERRY, scatter(c.seed(), i), .3), new V(0, HEIGHT, 0).add(scatter(c.seed(), i).mul(2.5)));
                c.sound(Layer.IMPACT, "block.azalea_leaves.place", 1f, .6f); c.sound(Layer.IMPACT, "block.amethyst_block.resonate", .9f, .8f); c.sound(Layer.BODY, "block.cherry_leaves.break", 1f, .7f);
            }
        }
        /** 24 slots. Arched roots; from beat to beat every second one rears up and slams down. */
        private void roots(Canvas c, int age, double wither) {
            int beat = Math.floorDiv(age - LASH + BEAT - 1, BEAT);
            double until = LASH + beat * BEAT - age;
            boolean lashing = beat >= 0 && beat < LASHES;
            for (int i = 0; i < ARMS; i++) {
                double a = i * Math.PI * 2 / ARMS + .3 + .25 * jitter(c.seed(), i), grow = out(span(age, i * .7, ROOTS + 2 + i * .7)) * wither;
                if (grow < .05) continue;
                double rear = lashing && (i + beat) % 2 == 0 ? until > 3 ? smooth(span(BEAT - until, 4, BEAT - 4)) : in(until / 3.0) : 0;
                double far = radius * (.92 + .08 * noise(c.seed(), i + 9)) * grow, thick = (.62 - .1 * noise(c.seed(), i + 20)) * (.4 + .6 * grow);
                V from = new V(0, .35, 0), previous = from;
                for (int k = 1; k <= 4; k++) {
                    double u = k / 4.0, bend = a + .35 * Math.sin(u * 3 + i);
                    double hump = (k == 2 ? 1.05 : k == 1 ? .75 : k == 3 ? .35 : -.15) * grow + rear * (k == 4 ? 4.2 : k == 3 ? 3.6 : k == 2 ? 1.5 : .1);
                    V joint = VfxMath.polar(far * u * (1 - .3 * rear * u), bend, hump);
                    c.beam(i * 4 + k - 1, k % 2 == 0 ? MOSS : BARK, previous, joint.add(joint.sub(previous).unit().mul(.08)), thick * (1.1 - u * .75));
                    previous = joint;
                }
                if (lashing && until == 0 && (i + beat) % 2 == 0) {
                    V tip = VfxMath.polar(far * .85, a, .2);
                    for (int p = 0; p < 8; p++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "moss_block"), tip.add(VfxMath.polar(.5, p, 0)));
                    wave(c, Layer.OUTLINE, ParticleKind.POOF, tip, 6, .12);
                }
            }
            if (lashing && until == 0) {
                circle(c, Layer.OUTLINE, Paint.dust(FRESH, 1.3f), new V(0, .15, 0), V.UP, radius, 30, 0);
                c.sound(Layer.IMPACT, "entity.player.attack.knockback", .9f, .6f); c.sound(Layer.IMPACT, "block.roots.break", 1f, .7f);
            }
        }
        /** 11 slots. Three tapering drums, each of two crossed prisms, then the branches. */
        private void trunk(Canvas c, int age, double wither) {
            double top = HEIGHT * pop(span(age, TRUNK - 2, TRUNK + 14)) * wither, twist = .5 * out(span(age, TRUNK, CROWN));
            if (top < .1) return;
            double[] cut = {0, .3, .64, 1}, wide = {1.75, 1.35, 1.05};
            for (int i = 0; i < 3; i++) for (int k = 0; k < 2; k++)
                c.model(30 + i * 2 + k, BARK, new V(Math.sin(i * 1.4) * .12, top * (cut[i] + cut[i + 1]) / 2 - (k == 0 ? 0 : .04), 0), new V(wide[i], top * (cut[i + 1] - cut[i]) + .1, wide[i]), Quat.axis(V.UP, i * .35 + twist + k * Math.PI / 4));
            double reach = out(span(age, TRUNK + 10, CROWN - 4)) * wither;
            if (reach > .05) for (int i = 0; i < 4; i++) {
                V from = new V(0, top * (.72 + .05 * i), 0);
                c.beam(38 + i, BARK, from, from.add(VfxMath.polar(2.5 * reach, i * Math.PI / 2 + .5, 1.5 * reach)), .5 - .04 * i);
            }
            debris(c, 80, DIRT, 8, V.ZERO, .24, .5, age - TRUNK, age < TRUNK ? .01 : .5 * (1 - span(age, TRUNK + 8, TRUNK + 22)) + .01);
        }
        /** 17 slots. The crown pops open lump by lump, sheds blossoms, turns and comes down. */
        private void crown(Canvas c, int age) {
            double drop = in(span(age, FALL - 9, FALL));
            for (int i = 0; i < LUMPS; i++) {
                // A wide ring of seven, four above it and one on top, each tilted its own way.
                boolean ring = i > 4;
                double a = ring ? (i - 5) * Math.PI * 2 / 7 : i * Math.PI / 2 + .6, far = i == 0 ? 0 : ring ? 3.1 : 1.5, size = i == 0 ? 2.8 : ring ? 2.5 + .6 * noise(c.seed(), i) : 2.9;
                double y = HEIGHT + (i == 0 ? 2.7 : ring ? -.1 + .5 * jitter(c.seed(), i + 5) : 1.4), grow = pop(span(age, CROWN - 14 + i * .8, CROWN - 4 + i * .4));
                boolean turned = age >= AUTUMN + i;
                Look look = turned ? GOLD[i % 3] : SPRING[i % 3];
                V at = VfxMath.polar(far * (.5 + .5 * grow) + 2.2 * drop, a, (HEIGHT * .8 + (y - HEIGHT * .8) * grow) * (1 - drop) + .6 * drop + .07 * Math.sin(age * .07 + i));
                size *= grow * (age >= FALL ? 0 : turned ? .86 : 1);
                if (size > .05) c.model(44 + i, look, at, new V(size, size * .8, size), Quat.axis(V.UP, i * 2.1 + .02 * Math.sin(age * .05)).mul(Quat.axis(new V(1, 0, .6), .45 * jitter(c.seed(), i + 30) + drop * 1.5)));
                // What the lumps become when they hit the ground: leaves that blow outward.
                if (age >= FALL) {
                    double t = span(age, FALL, END - 4);
                    for (int k = 0; k < (i < 5 ? 1 : 2); k++) {
                        double way = a + k * .5 + t * .8;
                        leaf(c, 100 + i * 2 + k, GOLD[(i + k) % 3], VfxMath.polar(2 + (radius - 1.6) * out(t) * (.6 + .4 * noise(c.seed(), i * 2 + k)), way, .35 + 2.4 * swell(t) * noise(c.seed(), i + k * 9)), scatter(c.seed(), i + k * 20), VfxMath.rotate(V.UP, LEFT, age * .3 + i), 1.7 * (1 - in(t)));
                    }
                }
            }
            if (age < CROWN) return;
            if (age < AUTUMN + 8) for (int i = 0; i < 5; i++) {
                // Blossoms sail down in turn.
                double u = ((age + i * 9) % 44) / 44.0, a = i * 1.26 + (age + i * 9) / 44 * 2.1;
                leaf(c, 70 + i, i % 2 == 0 ? BLOOM[3] : PALE[3], VfxMath.polar(2.2 + 2.2 * noise(c.seed(), i) + .5 * Math.sin(u * 9), a + u * .6, (HEIGHT - .6) * (1 - u) + .1), new V(Math.sin(u * 9), .3, 1), new V(Math.sin(u * 12) * .7, 1, .2), .45 * swell(.1 + .9 * u));
                if (age % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.CHERRY), VfxMath.polar(radius * .8 * noise(c.seed() + age, i), noise(c.seed() + age, i + 5) * 6.3, HEIGHT - .8));
            }
            if (age == AUTUMN) c.sound(Layer.BODY, "block.azalea_leaves.hit", 1f, .5f);
            if (age == FALL) {
                wave(c, Layer.IMPACT, ParticleKind.POOF, new V(0, .4, 0), 24, .4);
                for (int i = 0; i < 40; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.LEAF, i % 2 == 0 ? 0xE07A22 : 0xE8B52E), VfxMath.polar(radius * noise(c.seed(), i), i * 2.4, 1 + 1.5 * noise(c.seed(), i + 60)));
                c.sound(Layer.IMPACT, "block.azalea_leaves.break", 1f, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .5f, .8f);
            }
        }
    }
}
