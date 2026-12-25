package com.customrpg.talents.series.earth;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Earth is weight: it lifts slowly, strikes at once, stops hard and takes long to settle. One warm seam shows where pressure sits. */
final class EarthVfx {
    private EarthVfx() {}
    static final Look TUFF = Look.block("tuff_bricks"), CARVED = Look.block("chiseled_tuff_bricks"), BRICK = Look.block("mud_bricks"), PACKED = Look.block("packed_mud"),
            MUD = Look.block("mud"), DRIP = Look.block("dripstone_block"), RAW = Look.block("tuff"), DEEP = Look.block("cobbled_deepslate"), SEAM = Look.block("ochre_froglight[axis=y]");
    private static final Look[] ROCKS = {TUFF, BRICK, RAW, PACKED, DRIP};
    private static final V LEFT = new V(1, 0, 0);

    // ---- a common language

    /** A block standing on a point: width across, height along the axis, depth toward the face. */
    private static void stand(Canvas c, int slot, Look look, V base, V axis, V face, double w, double h, double d) {
        if (w < .02 || h < .02 || d < .02) return;
        V up = axis.unit();
        c.model(slot, look, base.add(up.mul(h / 2)), new V(w, h, d), orient(up, face));
    }
    /** An axis leaning from upright toward a direction on the ground. */
    private static V lean(V toward, double angle) { return new V(0, Math.cos(angle), 0).add(toward.mul(Math.sin(angle))); }
    private static void dust(Canvas c, V at, String material, int count, double radius) {
        for (int i = 0; i < count; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, material), at.add(VfxMath.polar(radius * noise(c.seed(), i + 300), i * 2.4, .1 + .3 * noise(c.seed(), i + 330))));
    }
    /** Ground that rears up in a ring: every slab is torn loose, stands for a moment and falls back. One slot per slab. */
    private static void upheaval(Canvas c, int slot, int slabs, double radius, double height, double turn, double t) {
        if (t < 0 || t >= 18) return;
        double up = out(span(t, 0, 3)), down = in(span(t, 6, 13)), gone = in(span(t, 13, 18));
        for (int i = 0; i < slabs; i++) {
            double a = turn + i * Math.PI * 2 / slabs, uneven = noise(c.seed(), slot + i), tall = height * (.7 + .5 * uneven);
            V outward = VfxMath.polar(1, a, 0);
            double angle = 1.5 - 1.15 * up + 1.1 * down;
            stand(c, slot + i, ROCKS[(i * 2 + slabs) % 5], VfxMath.polar(radius - .25, a + .06 * jitter(c.seed(), i), .1 * up - .35 * gone), lean(outward, angle), outward,
                    Math.PI * 2 * radius / slabs * (.78 + .2 * uneven), tall * (.35 + .65 * up), .3);
        }
    }

    // ---- pressure

    static final class Shell {
        final Anchor anchor; final boolean own; boolean struck;
        Shell(Anchor anchor, boolean own) { this.anchor = anchor; this.own = own; }
    }
    /** What everybody can see on a player of this branch. The combat side changes it, the effect reads it. */
    static final class Body { final List<Shell> shells = new ArrayList<>(); boolean firm; }

    /** Loose stones that lift off the ground and grow with the pressure. When it is full the ground breaks under every step. */
    static final class Pressure extends TrackedEffect {
        private record Print(V at, double turn, int born) {}
        private static final int STONES = 6, PRINTS = 6;
        private final Body body;
        private final double[] lifted = new double[STONES];
        private final Map<Shell, int[]> seen = new IdentityHashMap<>();
        private final Deque<Print> prints = new ArrayDeque<>();
        private double firm, full; private V step; private int made;
        Pressure(Anchor anchor, Body body) { super(anchor, MAX, 8); this.body = body; }
        private static final int MAX = 6000;
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double share = anchor.value, left = 1 - in(closing);
            Frame frame = Frame.facing(anchor.at(), V.FORWARD, 0);
            full += ((share >= .995 ? 1 : 0) - full) * .25;
            for (int i = 0; i < STONES; i++) {
                double wanted = Math.clamp(share * STONES - i, 0, 1);
                if (wanted > 0 && lifted[i] < .02 && age > 1) c.sound(Layer.DECORATION, "block.tuff.step", .4f, .6f + .05f * i);
                lifted[i] += (wanted - lifted[i]) * .22;
                double size = (.2 + .13 * share) * Math.sqrt(lifted[i]) * left;
                if (size < .05) continue;
                double a = age * (.018 + .02 * full) + i * Math.PI * 2 / STONES, tremble = share * share * .045 * Math.sin(age * 2.3 + i * 2);
                V at = VfxMath.polar(1.28 - .1 * share, a, .12 + (.25 + .45 * share) * lifted[i] + .06 * Math.sin(age * .09 + i * 1.9) + tremble);
                c.model(i, ROCKS[i % 4], at, new V(size * 1.25, size * .85, size), Quat.axis(V.UP, a).mul(Quat.axis(new V(1, .3, .2), .5 + i + tremble * 4)));
                // At full pressure light breaks out of the stones.
                if (full > .1 && i % 2 == 0) c.model(8 + i / 2, SEAM, at, new V(size * 1.32, size * .16, size * 1.06), Quat.axis(V.UP, a).mul(Quat.axis(new V(1, .3, .2), .5 + i + tremble * 4)));
            }
            tread(age, frame, left, c);
            firm += ((body.firm ? 1 : 0) - firm) * (body.firm ? .35 : .5);
            if (firm > .05) for (int i = 0; i < 4; i++) {
                V outward = VfxMath.polar(1, Math.PI / 4 + i * Math.PI / 2, 0);
                stand(c, 30 + i, i % 2 == 0 ? Roots.LOOK : PACKED, outward.mul(.62 + .3 * (1 - firm)), lean(outward, -.35), outward, .62, .42 * firm * left, .16);
            }
            plates(age, frame, left, c);
        }
        private void tread(int age, Frame frame, double left, Canvas c) {
            if (full > .6 && (step == null || step.sub(anchor.at()).length() > .85)) {
                if (step != null) { c.sound(Layer.DECORATION, "entity.ravager.step", .35f, .7f); c.point(Layer.DECORATION, Paint.textured(ParticleKind.BLOCK, "packed_mud"), new V(0, .1, 0)); }
                step = anchor.at();
                prints.addFirst(new Print(step, made++ * 2.1, age));
                if (prints.size() > PRINTS) prints.removeLast();
            }
            if (full < .3) step = null;
            prints.removeIf(print -> age - print.born > 36);
            int i = 0;
            for (Print print : prints) {
                double t = age - print.born, size = out(span(t, 0, 3)) * (1 - in(span(t, 18, 36))) * left;
                V at = frame.local(print.at), one = VfxMath.polar(.55 * size, print.turn, .03), two = VfxMath.polar(.5 * size, print.turn + 2.3, .03);
                if (size > .05) {
                    c.beam(12 + i * 2, SEAM, at.add(one), at.sub(one), .08 * size);
                    c.model(13 + i * 2, i % 2 == 0 ? PACKED : RAW, at.add(two.mul(.25)), new V(.62, .1, .44).mul(size), Quat.axis(V.UP, print.turn + .8).mul(Quat.axis(LEFT, .16)));
                }
                i++;
            }
        }
        /** Shields: three slabs walk around whoever carries one. */
        private void plates(int age, Frame frame, double left, Canvas c) {
            int n = 0;
            for (var iterator = body.shells.iterator(); iterator.hasNext(); ) {
                Shell shell = iterator.next();
                int[] state = seen.computeIfAbsent(shell, s -> new int[]{age, -100, -1});
                if (shell.struck) { shell.struck = false; state[1] = age; c.soundAt(Layer.BODY, frame.local(shell.anchor.at()), "block.tuff_bricks.hit", .8f, .6f); }
                if (shell.anchor.ended() && state[2] < 0) state[2] = age;
                double gone = state[2] < 0 ? 0 : span(age, state[2], state[2] + 7);
                if (gone >= 1) { seen.remove(shell); iterator.remove(); continue; }
                if (n >= 4) continue;
                V middle = frame.local(shell.anchor.at());
                double grow = pop(span(age, state[0], state[0] + 8)) * (1 - gone) * left, hit = Math.max(0, 1 - (age - state[1]) / 7.0), reach = (shell.own ? 1.12 : .95) + .25 * hit + gone * .5;
                for (int i = 0; i < 3 && middle.length() < 18; i++) {
                    double a = age * .07 + i * Math.PI * 2 / 3;
                    V outward = VfxMath.polar(1, a, 0);
                    stand(c, 40 + n * 3 + i, hit > .5 ? SEAM : i == 0 ? CARVED : TUFF, middle.add(outward.mul(reach)).add(new V(0, .42 - .4 * gone, 0)), lean(outward, .12 - .3 * hit), outward, .5 * grow, .78 * grow, .12);
                }
                n++;
            }
        }
    }
    private static final class Roots { static final Look LOOK = Look.block("muddy_mangrove_roots[axis=y]"); }

    // ---- standing stones

    enum Kind { PILLAR, STUMP, HAND, OATH, PEAK }
    /** One standing stone. Its frame turns places in the world into places on it. */
    static final class Stone {
        final Kind kind; final Frame frame; private List<V> throwAt;
        Stone(Kind kind, Frame frame) { this.kind = kind; this.frame = frame; }
        /** It flies apart instead of crumbling, and these places are hit. */
        void burst(List<V> targets) { throwAt = List.copyOf(targets); }
    }
    static final class Standing extends TrackedEffect {
        static final int FLIGHT = 7;
        private static final int TAIL = 18;
        private final Stone stone; private int seen, jolt = -100;
        Standing(Anchor anchor, Stone stone, int ticks) { super(anchor, ticks + TAIL, TAIL); this.stone = stone; }
        @Override public int sampleBudget() { return 90; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; jolt = age; c.sound(Layer.BODY, "block.tuff_bricks.hit", .9f, .5f); dust(c, new V(0, 1, 0), "tuff", 6, .5); }
            double tall = height(stone.kind);
            if (closing > 0 && stone.throwAt != null) { apart(closing * TAIL - 1, tall, c); return; }
            double hit = Math.max(0, 1 - (age - jolt) / 8.0), shake = .07 * hit * Math.sin(age * 2.6);
            double rise = stone.kind == Kind.HAND ? 1 : pop(span(age, -1, 4)), sink = in(closing);
            // Crumbling: it tilts, grinds and goes back where it came from.
            V axis = lean(new V(.6, 0, .8), shake + .22 * sink);
            solid(c, stone.kind, c.seed(), new V(0, -(1 - rise) * tall - sink * (tall + .2), 0), axis, 1, hit);
            if (age == 0 && stone.kind != Kind.HAND) { dust(c, V.ZERO, "tuff", 10, .8); c.sound(Layer.BODY, "block.deepslate.place", .8f, .5f); }
            if (closing > 0 && sink < .9) { dust(c, V.ZERO, "tuff", 2, .7); if (closing * TAIL <= 1.01) c.sound(Layer.BODY, "block.tuff.break", .5f, .5f); }
        }
        private void apart(double t, double tall, Canvas c) {
            V heart = new V(0, tall * .5, 0);
            for (int i = 0; i < 3 && i < stone.throwAt.size(); i++) {
                V to = stone.throwAt.get(i);
                double go = span(t, 0, FLIGHT), after = t - FLIGHT, size = .46 * (1 - in(span(after, 0, 5)));
                V at = heart.lerp(to, go).add(new V(0, Math.sin(Math.PI * go) * (.7 + .16 * to.length()), 0));
                if (size > .03) c.model(i, i == 0 ? BRICK : TUFF, at, size, Quat.axis(new V(1, .4, .2), t * .8 + i));
                if (t == FLIGHT) { c.sound(Layer.IMPACT, "block.dripstone_block.break", .9f, .6f); for (int p = 0; p < 6; p++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "mud_bricks"), to.add(scatter(c.seed(), p).mul(.4))); }
            }
            // What was one stone is a cloud of pieces at once.
            for (int i = 0; i < 4; i++) {
                V way = scatter(c.seed(), i + 10); way = new V(way.x(), Math.abs(way.y()) * .5 + .2, way.z());
                V at = heart.add(new V(0, tall * .2 * (i - 1.5), 0)).add(way.mul(1.7 * out(span(t, 0, 9)))).sub(new V(0, .012 * t * t, 0));
                double size = (.62 - .08 * i) * (1 - in(span(t, 3, 16)));
                if (size > .04 && at.y() > -.4) c.model(10 + i, ROCKS[i], at, new V(size, size * 1.3, size), Quat.axis(scatter(c.seed(), i + 30), t * .28 + i));
            }
            if (t < 4) c.model(20, SEAM, heart, .7 * (1 - t / 4), Quat.axis(new V(1, 1, 0), t));
            if (t <= 0) { dust(c, heart, "tuff", 18, 1); burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, heart, 8, .1); c.sound(Layer.IMPACT, "block.deepslate.break", 1f, .5f); c.sound(Layer.IMPACT, "item.mace.smash_ground", .5f, .8f); }
        }
        static double height(Kind kind) { return switch (kind) { case PILLAR -> 2.1; case STUMP -> 1.2; case HAND -> 1.7; case OATH -> 2.0; case PEAK -> 5; }; }
    }
    /** Draws one whole stone: at most 11 slots from 0. */
    private static void solid(Canvas c, Kind kind, long seed, V base, V axis, double size, double hot) {
        Look seam = hot > .4 ? SEAM : CARVED;
        V z = V.FORWARD;
        switch (kind) {
            case PILLAR -> {
                V side = VfxMath.polar(1, 1 + noise(seed, 1) * 2, 0), up = axis.add(side.mul(.07));
                stand(c, 0, RAW, base, axis, VfxMath.polar(1, .3, 0), 1.1 * size, .5 * size, 1.0 * size);
                stand(c, 1, TUFF, base, up, VfxMath.polar(1, .9, 0), .76 * size, 1.5 * size, .76 * size);
                stand(c, 2, RAW, base, up, VfxMath.polar(1, .9 + Math.PI / 4, 0), .68 * size, 1.8 * size, .68 * size);
                stand(c, 3, BRICK, base, axis.add(side.mul(.11)), VfxMath.polar(1, .4, 0), .42 * size, 2.2 * size, .46 * size);
                stand(c, 4, seam, base.add(up.mul(.82 * size)), up, VfxMath.polar(1, .9, 0), .86 * size, .22 * size, .86 * size);
                stand(c, 5, DRIP, base.add(side.mul(-.42)), axis.add(side.mul(-.4)), side, .36 * size, 1.0 * size, .36 * size);
            }
            case STUMP -> {
                for (int i = 0; i < 4; i++) {
                    double tall = new double[]{.95, 1.2, .6, .85}[i] * size, x = (i - 1.5) * .5;
                    V lean = axis.add(new V(.1 * jitter(seed, i), 0, .16 * jitter(seed, i + 8)));
                    stand(c, i, i % 2 == 0 ? TUFF : BRICK, base.add(new V(x, 0, .08 * jitter(seed, i + 4))), lean, z, .48, tall, .36);
                }
                stand(c, 4, seam, base.add(new V(0, 0, .22)), axis.add(new V(0, 0, .5)), z, .7, .4, .2);
            }
            case HAND -> hand(c, 0, base.sub(new V(0, .35, 0)), axis, 1, 1.5, hot);
            case OATH -> {
                stand(c, 0, RAW, base, axis, z, 1.15 * size, .32 * size, .8 * size);
                stand(c, 1, TUFF, base, axis, z, .8 * size, 1.55 * size, .36 * size);
                stand(c, 2, CARVED, base.add(axis.mul(.8 * size)), axis, z, .62 * size, .62 * size, .46 * size);
                stand(c, 3, BRICK, base.add(axis.mul(1.55 * size)), axis, z, .96 * size, .26 * size, .5 * size);
                stand(c, 4, SEAM, base.add(axis.mul(.36 * size)), axis, z, (.1 + .1 * hot) * size, 1.12 * size, .42 * size);
                stand(c, 5, TUFF, base.add(axis.mul(1.8 * size)), axis, z, .5 * size, .2 * size, .4 * size);
            }
            case PEAK -> mountain(c, 0, seed, base, axis, 1.35 * size, hot > .4 ? SEAM : DRIP);
        }
    }
    /** 5 slots. A crooked mountain about three and a half blocks high. */
    private static void mountain(Canvas c, int slot, long seed, V base, V axis, double size, Look vein) {
        double turn = noise(seed, 3) * 3;
        V side = VfxMath.polar(1, turn, 0), other = VfxMath.polar(1, turn + 2.2, 0);
        stand(c, slot, RAW, base, axis, side, 2.2 * size, .95 * size, 2.0 * size);
        stand(c, slot + 1, TUFF, base, axis.add(side.mul(.05)), other, 1.65 * size, 1.9 * size, 1.55 * size);
        stand(c, slot + 2, vein, base, axis.add(side.mul(.09)), side, 1.05 * size, 2.8 * size, 1.1 * size);
        stand(c, slot + 3, BRICK, base, axis.add(side.mul(.12)), other, .6 * size, 3.6 * size, .58 * size);
        stand(c, slot + 4, RAW, base.add(other.mul(.8 * size)), axis.add(other.mul(.4)), other, .7 * size, 1.6 * size, .66 * size);
    }

    // ---- skills

    /** A stone hammer swings over the shoulder; where it lands the ground erupts in a row that runs away. */
    static final class Hammer implements Effect {
        static final int HIT = 10, EVERY = 2;
        static final double FIRST = 2.2, GAP = 1.4;
        private final List<V> steps; private final double width, surge;
        /** The last step is left out here: there the stone that stays comes up by itself. */
        Hammer(List<V> steps, double width, double surge) { this.steps = List.copyOf(steps); this.width = width; this.surge = surge; }
        @Override public int duration() { return HIT + steps.size() * EVERY + 24; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            hammer(age, c);
            for (int i = 0; i < steps.size(); i++) {
                int t = age - HIT - i * EVERY;
                if (t < 0) continue;
                V at = steps.get(i);
                if (t == 0) {
                    dust(c, at, i % 2 == 0 ? "tuff" : "packed_mud", 7, width * .7);
                    c.soundAt(Layer.BODY, at, "block.deepslate.break", .9f, .5f + .04f * i);
                }
                if (i == steps.size() - 1) continue;
                double up = pop(span(t, -1, 3)), down = in(span(t, 11, 21)), tall = (i == 0 ? .55 : .8 + .11 * i + .35 * surge) * (.85 + .3 * noise(c.seed(), i));
                V axis = lean(V.FORWARD, .34 - .1 * noise(c.seed(), i + 5)), low = at.add(new V(.18 * jitter(c.seed(), i), -down * (tall + .6), -.15));
                double turn = jitter(c.seed(), i + 9) * .7;
                V tip = axis.add(new V(.08 * jitter(c.seed(), i + 3), 0, .05));
                stand(c, 10 + i, RAW, low, axis, VfxMath.polar(1, turn, 0), 1.0, tall * .5 * up, .95);
                stand(c, 20 + i, TUFF, low, axis, VfxMath.polar(1, turn + .75, 0), .72, tall * .95 * up, .7);
                stand(c, 30 + i, BRICK, low, tip, VfxMath.polar(1, turn + .3, 0), .38, tall * 1.45 * up, .38);
                // Pressure widens the row: splinters on both sides lean outward.
                if (surge > .34) for (int side = -1; side <= 1; side += 2) {
                    double small = tall * (.35 + .45 * noise(c.seed(), i * 2 + side)) * (.6 + .5 * surge) * pop(span(t, 0, 5));
                    stand(c, (side < 0 ? 40 : 50) + i, (i + side) % 2 == 0 ? DRIP : RAW, low.add(new V(side * width * .6, 0, .3 * jitter(c.seed(), i + 20 + side))), lean(new V(side * .95, 0, .3), .6), V.FORWARD, .4, small, .4);
                }
            }
        }
        private void hammer(int age, Canvas c) {
            double gone = in(span(age, HIT + 5, HIT + 13)), size = out(span(age, -1, 5)) * (1 - gone) * (1 + .35 * surge);
            if (size < .03) return;
            double angle = age < 7 ? 1.0 + 1.5 * smooth(span(age, 0, 7)) : 2.5 - 3.02 * in(span(age, 7, HIT));
            if (age > HIT) angle += .09 * Math.sin((age - HIT) * 2.2) * (1 - span(age, HIT, HIT + 6));
            double reach = 2.05;
            V grip = new V(-.62, 1.25, .15), way = new V(.1 * span(age, 6, HIT), Math.sin(angle), Math.cos(angle)).unit(), tangent = new V(0, -Math.cos(angle), Math.sin(angle));
            V head = grip.add(way.mul(reach)).sub(new V(0, gone * .8, 0));
            Quat turn = orient(way, tangent);
            stand(c, 0, DRIP, grip.sub(way.mul(.35)), way, tangent, .2 * size, reach * .62, .2 * size);
            stand(c, 1, RAW, grip.add(way.mul(reach * .42)), way, tangent, .27 * size, reach * .5, .27 * size);
            c.model(2, BRICK, head, new V(.78, .8, 1.15).mul(size), turn);
            c.model(3, CARVED, head.add(tangent.mul(.6 * size)), new V(.96, .98, .3).mul(size), turn);
            c.model(4, CARVED, head.sub(tangent.mul(.6 * size)), new V(.96, .98, .3).mul(size), turn);
            c.model(5, surge > .5 ? SEAM : TUFF, head, new V(.86, .24, 1.3).mul(size), turn);
            c.model(6, TUFF, head.add(way.mul(.48 * size)), new V(.5, .22, .6).mul(size), turn);
            if (age == 0) { c.sound(Layer.WARNING, "block.grindstone.use", .5f, .5f); c.sound(Layer.WARNING, "block.tuff_bricks.place", .8f, .5f); }
            if (age == 7) c.sound(Layer.WARNING, "item.mace.smash_air", .5f, .5f);
            if (age == HIT) {
                V at = steps.getFirst();
                burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, at, 14, .16);
                c.sound(Layer.IMPACT, surge > .5 ? "item.mace.smash_ground_heavy" : "item.mace.smash_ground", .9f, .6f);
                c.sound(Layer.IMPACT, "block.anvil.land", .35f, .5f);
            }
        }
    }

    /** Slabs fold up out of the ground into a wall whose outline is a mountain range, low in the middle so its owner can see. It falls forward when it ends. */
    static final class Rampart extends TrackedEffect {
        static final int FALL = 8;
        static final double AHEAD = 2, HALF = 2, DEPTH = 2.6;
        private static final int TAIL = FALL + 16;
        private final double half; private int seen, jolt = -100;
        Rampart(Anchor anchor, double half, int ticks) { super(anchor, ticks + TAIL, TAIL); this.half = half; }
        @Override public int sampleBudget() { return 140; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; jolt = age; c.sound(Layer.IMPACT, "block.anvil.land", .3f, .5f); c.sound(Layer.BODY, "block.tuff_bricks.break", .8f, .6f); }
            int slabs = half > 2.45 ? 7 : 5; double w = half * 2 / slabs, t = closing * TAIL - 1, hit = Math.max(0, 1 - (age - jolt) / 9.0);
            for (int i = 0; i < slabs; i++) {
                double x = -half + w * (i + .5), far = Math.abs(x) / half, wait = Math.abs(i - slabs / 2) * 2, tall = 1.08 + .95 * Math.pow(far, 1.4) + (i % 2 == 0 ? .12 : 0);
                // It stands up like a drawbridge pulled too hard, and stops dead.
                double open = span(age, wait, wait + 6), angle = 1.5 * (1 - in(open)) - .12 * swell(span(age, wait + 6, wait + 11)) - .16 * hit * (1 - far * .5), slide = 0, sink = 0;
                if (closing > 0) {
                    angle = t < 2 ? -.16 * (t + 1) / 2 : -.16 + 1.72 * in(span(t, 2, FALL));
                    slide = .95 * in(span(t, 1, FALL)); sink = in(span(t, FALL + 4, TAIL - 1));
                    if (t > FALL) angle -= .12 * swell(span(t, FALL, FALL + 4)) * (i % 2 == 0 ? 1 : .4);
                }
                double grow = out(span(age, wait, wait + 4));
                V base = new V(x, .04 - sink * .6 + (closing > 0 && t >= FALL - 1 ? .12 : 0), slide - .25 * far * far), axis = lean(V.FORWARD, angle), face = axis.cross(LEFT).mul(-1).unit();
                stand(c, i * 3, i % 2 == 0 ? TUFF : RAW, base, axis, face, w * .97, tall * grow, .34);
                stand(c, i * 3 + 1, hit > .45 ? SEAM : i % 2 == 0 ? BRICK : PACKED, base.add(axis.mul(tall * .12)), axis, face, w * .62, tall * .64 * grow, .48);
                stand(c, i * 3 + 2, CARVED, base.add(axis.mul(tall * grow - .1)), axis, face, w * .84, .26 * grow, .56);
                if (age == wait + 6) { dust(c, new V(x, 0, 0), "tuff", 4, .5); c.soundAt(Layer.BODY, base, "block.deepslate.place", .9f, .5f + .05f * i); }
                if (Math.abs(t - FALL) < .01) dust(c, new V(x, 0, 1.2), i % 2 == 0 ? "tuff" : "mud_bricks", 7, 1.1);
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.warden.dig", .5f, .7f);
            if (hit == 1) dust(c, new V(0, .9, .3), "tuff", 8, 1);
            if (closing > 0 && Math.abs(t) < .01) c.sound(Layer.WARNING, "block.grindstone.use", .6f, .5f);
            if (Math.abs(t - FALL) < .01) {
                burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .1, 1.6), 16, .18);
                c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", .8f, .7f); c.sound(Layer.IMPACT, "block.deepslate.break", 1f, .5f);
            }
        }
    }

    /**
     * 11 slots. A hand standing on its wrist with the palm toward +z. Grip 0 is open, 1 holds somebody, 1.5 is a fist.
     */
    private static void hand(Canvas c, int slot, V base, V axis, double size, double grip, double hot) {
        double hold = Math.min(1, grip), fist = Math.clamp((grip - 1) * 2, 0, 1);
        V back = new V(0, 0, -.62 * size * (1 - fist * .55));
        stand(c, slot, DEEP, base.add(back), axis, V.FORWARD, .85 * size, .95 * size, .6 * size);
        V palm = base.add(back).add(axis.mul(.8 * size));
        stand(c, slot + 1, TUFF, palm, axis, V.FORWARD, 1.4 * size, 1.05 * size, .46 * size);
        V root = palm.add(axis.mul(1.0 * size));
        for (int i = 0; i < 4; i++) {
            double x = (i - 1.5) * .36, reach = (i == 0 || i == 3 ? .58 : .7) * size, spread = x * .55 * (1 - hold);
            double first = -.3 + hold * 1.35 + fist * .65, second = first + .25 + hold * .95 + fist * .55;
            V from = root.add(new V(x * size, 0, 0)), one = new V(spread, Math.cos(first), Math.sin(first)), two = new V(spread, Math.cos(second), Math.sin(second)), knuckle = from.add(one.unit().mul(reach));
            stand(c, slot + 2 + i * 2, i % 2 == 0 ? BRICK : RAW, from, one, new V(0, -one.z(), one.y()), .33 * size, reach * 1.1, .36 * size);
            stand(c, slot + 3 + i * 2, hot > .4 ? SEAM : i % 2 == 0 ? RAW : BRICK, knuckle, two, new V(0, -two.z(), two.y()), .28 * size, reach * .95, .3 * size);
        }
        V thumb = new V(.75 - 1.1 * hold, .75 - .35 * hold, .25 + .9 * hold);
        stand(c, slot + 10, BRICK, palm.add(new V(.68 * size, .28 * size, .12 * size)), thumb, V.FORWARD.sub(thumb.unit().mul(thumb.unit().z())), .34 * size, .85 * size, .34 * size);
    }
    /** Knuckles push the ground up, the hand tears out of it, closes and ploughs its way to the caster. */
    static final class Hand extends TrackedEffect {
        static final int GRAB = 10, SQUEEZE = 3, DRAG = 14;
        /** At the end the fist sets down this far behind the victim, so it hides nobody. */
        static final double REST = .95;
        private final double radius;
        Hand(Anchor anchor, double radius) { super(anchor, GRAB + SQUEEZE + DRAG + 10, 3); this.radius = radius; }
        @Override public int sampleBudget() { return 120; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V start = Frame.facing(anchor.at(), anchor.direction() == null ? V.FORWARD : anchor.direction(), 0).local(anchor.start());
            double size = 1.12 + .3 * anchor.value, warn = out(span(age, 0, 7)), settle = in(span(age, GRAB + 2, GRAB + 12));
            // Where it will reach: clods in a ring, bulging before the hand comes.
            for (int i = 0; i < 9 && settle < 1; i++) {
                double a = i * Math.PI * 2 / 9, lump = (.34 + .16 * noise(c.seed(), i)) * warn * (1 + .6 * swell(span(age, GRAB - 2, GRAB + 6)));
                V out = VfxMath.polar(1, a, 0);
                stand(c, 20 + i, i % 2 == 0 ? PACKED : MUD, start.add(VfxMath.polar(radius - .1, a, -.12 - settle * .5)), lean(out, .5 + .12 * Math.sin(age * 1.9 + i)), out, lump * 1.7, lump * 1.3, lump);
            }
            if (age == 0) { c.sound(Layer.WARNING, "block.mud.break", 1f, .5f); c.sound(Layer.WARNING, "entity.warden.dig", .4f, .8f); }
            if (age < GRAB - 3) { if (age % 2 == 0) dust(c, V.ZERO, "packed_mud", 3, radius); return; }
            double rise = pop(span(age, GRAB - 4, GRAB + 1)), grip = age <= GRAB ? 0 : pop(span(age, GRAB, GRAB + SQUEEZE)) + .5 * smooth(span(age, GRAB + SQUEEZE + DRAG - 4, GRAB + SQUEEZE + DRAG));
            double late = span(age, GRAB + SQUEEZE + DRAG - 4, GRAB + SQUEEZE + DRAG), pull = age > GRAB + SQUEEZE ? .2 * (1 - late) : 0, tremor = pull > 0 ? .03 * Math.sin(age * 2.7) : 0;
            double scale = size + (1 - size) * late;
            if (closing < 1) hand(c, 0, new V(tremor, -(1 - rise) * 3 * size - .35 * late, -REST * late), lean(V.FORWARD, pull), scale, grip, 0);
            // The furrow it leaves, thrown up on both sides.
            double gone = start.length();
            for (int i = 0; i < 8 && gone > .8; i++) {
                double along = (i / 2 + .5) * 1.1;
                if (along > gone) continue;
                V side = start.unit().cross(V.UP), at = start.sub(start.unit().mul(along)).add(side.mul(i % 2 == 0 ? .62 : -.62));
                stand(c, 30 + i, i % 3 == 0 ? MUD : PACKED, at.sub(new V(0, .08 + .4 * closing, 0)), lean(side.mul(i % 2 == 0 ? 1 : -1), .55), start.unit(), .75, .42, .3);
            }
            if (age > GRAB + SQUEEZE && age % 2 == 0) dust(c, new V(0, 0, .3), "packed_mud", 5, .7);
            if (age == GRAB) { dust(c, V.ZERO, "packed_mud", 18, radius); burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, V.ZERO, 10, .14); c.sound(Layer.IMPACT, "entity.iron_golem.attack", .9f, .5f); c.sound(Layer.IMPACT, "block.deepslate.break", 1f, .5f); }
            if (age == GRAB + SQUEEZE) { c.sound(Layer.IMPACT, "block.heavy_core.place", 1f, .5f); c.sound(Layer.BODY, "block.grindstone.use", .5f, .5f); }
        }
    }

    /** Ground turned to slowly sinking mud inside a ring of teeth that rise, wait and snap shut. */
    static final class Jaw implements Effect {
        static final int OPEN = 8;
        private static final int TEETH = 9, FLOW = 7, HOLD = 20;
        private final double radius; private final int bite;
        Jaw(double radius, int bite) { this.radius = radius; this.bite = bite; }
        @Override public int duration() { return bite + HOLD + 14; }
        @Override public int sampleBudget() { return 120; }
        @Override public void frame(int age, Canvas c) {
            double open = out(span(age, 0, OPEN)), gone = in(span(age, bite + HOLD, duration() - 1)), wide = radius * 1.46 * open * (1 - gone * .6);
            if (gone < 1) { c.model(0, MUD, new V(0, .015 - gone * .05, 0), new V(wide, .05, wide), Quat.axis(V.UP, age * .006)); c.model(1, MUD, new V(0, .02 - gone * .05, 0), new V(wide, .05, wide), Quat.axis(V.UP, Math.PI / 4 + age * .006)); }
            // Crusts drift inward and go under.
            for (int i = 0; i < FLOW; i++) {
                double p = (age * .011 + i / (double) FLOW) % 1, size = radius * (.5 - .3 * p) * Math.min(1, p * 8) * Math.min(1, (1 - p) * 5) * open * (1 - gone);
                if (size < .06) continue;
                double a = i * 2.4 + p * 1.1;
                V outward = VfxMath.polar(1, a, 0);
                c.model(2 + i, i % 3 == 0 ? PACKED : i % 3 == 1 ? BRICK : PACKED, outward.mul(radius * (.86 - .72 * p)).add(new V(0, .1 - .08 * p, 0)), new V(size, .12, size * .8), Quat.axis(V.UP, a).mul(Quat.axis(LEFT, -.16 - .2 * p)));
            }
            double shiver = age > bite - 12 && age < bite ? .035 * Math.sin(age * 2.8) : 0, snap = in(span(age, bite - 3, bite)), rise = out(span(age, 2, bite * .8));
            for (int i = 0; i < TEETH; i++) {
                boolean big = i % 2 == 0;
                double a = i * Math.PI * 2 / TEETH, length = radius * (big ? .98 : .74), pushed = Math.clamp(rise * 1.15 - .15 * noise(c.seed(), i), 0, 1);
                V outward = VfxMath.polar(1, a, 0);
                // First they lie open like a trap, at the bite they swing in, and spring back a little.
                double angle = .75 - .25 * rise + shiver * (i % 3) - 1.42 * snap + (age > bite ? .16 * swell(span(age, bite, bite + 5)) : 0);
                V base = outward.mul(radius + .12).add(new V(0, -length * (1 - Math.max(.22 * open, pushed * .72)) * (1 - snap) - .05 - gone * length * 1.1, 0)), axis = lean(outward, angle);
                stand(c, 12 + i * 2, big ? TUFF : DEEP, base, axis, outward, radius * .3, length * .62, radius * .24);
                stand(c, 13 + i * 2, big ? DRIP : RAW, base, axis.add(outward.mul(-.07)), outward, radius * .16, length * 1.04, radius * .14);
            }
            if (age == 0) { c.sound(Layer.WARNING, "block.mud.fall", 1f, .5f); c.sound(Layer.WARNING, "entity.warden.dig", .4f, .6f); }
            if (age < bite) {
                if (age % 14 == 5) c.sound(Layer.DECORATION, "block.mud.step", .9f, .5f);
                if (age % 4 == 0) c.point(Layer.DECORATION, Paint.textured(ParticleKind.BLOCK, "mud"), VfxMath.polar(radius * noise(c.seed(), age), age, .1));
                if (age == bite - 12) c.sound(Layer.WARNING, "block.grindstone.use", .7f, .5f);
            }
            if (age == bite) {
                for (int i = 0; i < 24; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "dripstone_block" : "mud"), VfxMath.polar(radius * (.2 + .6 * noise(c.seed(), i)), i, .5));
                burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .4, 0), 12, .16);
                c.sound(Layer.IMPACT, "block.anvil.land", .6f, .5f); c.sound(Layer.IMPACT, "entity.ravager.attack", .8f, .5f); c.sound(Layer.IMPACT, "block.dripstone_block.break", 1f, .5f);
            }
            if (age == bite + HOLD) c.sound(Layer.BODY, "block.tuff.break", .7f, .5f);
        }
    }

    /** Two halves of one tablet, one beside each of the two, and a row of stones between them that passes every blow on. */
    static final class Bond extends TrackedEffect {
        private static final int LINKS = 6;
        private final Anchor friend; private int seen, blow = -100;
        Bond(Anchor mine, Anchor friend, int ticks) { super(mine, ticks + 8, 8); this.friend = friend; }
        @Override public double extent() { return 24; }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; blow = age; }
            V there = Frame.facing(anchor.at(), V.FORWARD, 0).local(friend.at());
            if (there.length() > 20) return;
            V flat = new V(there.x(), 0, there.z()), way = flat.length() < .1 ? V.FORWARD : flat.unit();
            double left = 1 - in(closing);
            half(c, 0, V.ZERO, way, 1, age, blow + 8, left);
            half(c, 5, there, way.mul(-1), -1, age, blow, left);
            for (int i = 0; i < LINKS; i++) {
                double part = (i + 1.0) / (LINKS + 1), grow = pop(span(age, 6 + i, 11 + i)) * left, hop = swell(span(age, blow + (LINKS - i) * 1.3, blow + (LINKS - i) * 1.3 + 5));
                if (there.length() < 2.4 && i % 2 == 1 || grow < .05) continue;
                V at = there.mul(part).add(new V(0, .1 + .5 * hop, 0));
                c.model(12 + i, hop > .35 ? SEAM : i % 2 == 0 ? TUFF : BRICK, at, new V(.34, .2, .34).mul(grow), Quat.axis(V.UP, i * 1.3).mul(Quat.axis(LEFT, hop)));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.heavy_core.place", 1f, .6f); c.soundAt(Layer.IMPACT, there, "block.tuff_bricks.place", 1f, .5f); }
            if (age == 8) c.sound(Layer.BODY, "block.bell.resonate", .35f, .5f);
            if (blow == age) c.soundAt(Layer.BODY, there, "block.tuff_bricks.hit", .9f, .6f);
            if (age == blow + 8) { c.sound(Layer.BODY, "block.deepslate.place", .9f, .5f); dust(c, new V(0, .5, 0), "tuff", 5, .9); }
        }
        /** 4 slots: a slab with a broken edge and a lit groove. The two would fit together. */
        private static void half(Canvas c, int slot, V feet, V way, int side, int age, int struck, double left) {
            double grow = pop(span(age, 1, 9)) * left, hit = Math.max(0, age < struck ? 0 : 1 - (age - struck) / 8.0);
            V across = way.cross(V.UP).mul(side), at = feet.add(across.mul(1.12 + .1 * hit)).add(new V(0, .55 * grow + .05 * Math.sin(age * .08 + side), 0)), axis = lean(across, .1 + .3 * hit);
            stand(c, slot, TUFF, at, axis, way, .56 * grow, .84 * grow, .18);
            stand(c, slot + 1, CARVED, at.add(new V(0, .14 * grow, 0)), axis, way, .38 * grow, .42 * grow, .25);
            stand(c, slot + 2, BRICK, at.add(axis.mul(.8 * grow)).add(across.mul(.1)), axis, way, .34 * grow, .22 * grow, .2);
            stand(c, slot + 3, SEAM, at.add(axis.mul(.08)).sub(across.mul(.24 * grow)), axis, way, (.05 + .1 * hit) * grow, .66 * grow, .22);
        }
    }

    /** A boulder pushed at shoulder height. It stays below the eyes of whoever pushes it. The anchor's value is its size. */
    static final class Boulder extends TrackedEffect {
        static final int ROLL = 10;
        static final double AHEAD = 1.45;
        private static final int TAIL = 14, LUMPS = 10;
        private double size;
        Boulder(Anchor anchor) { super(anchor, ROLL + 8 + TAIL, TAIL); }
        @Override public int sampleBudget() { return 120; }
        @Override protected void draw(int age, double closing, Canvas c) {
            size = age == 0 ? anchor.value * .6 : size + (anchor.value - size) * .4;
            double gone = anchor.offset().length(), r = .78 * size, t = closing * TAIL - 1;
            V heart = new V(0, r * .92, AHEAD);
            Quat roll = Quat.axis(LEFT, (gone + age * .12) / r);
            for (int i = 0; i < LUMPS; i++) {
                V off = i == 0 ? V.ZERO : scatter(99, i * 3).mul(r * .5);
                double lump = r * (i == 0 ? 1.3 : .78 + .3 * noise(7, i));
                V at = heart.add(roll.rotate(off));
                Quat turn = roll.mul(Quat.axis(scatter(31, i), i * 1.3));
                if (closing > 0) {
                    // It stops dead and breaks open forward.
                    V way = scatter(c.seed(), i); way = new V(way.x() * 1.1, Math.abs(way.y()) * .6 + .15, way.z() * .7 + .35);
                    at = at.add(way.mul(1.9 * out(span(t, 0, 9)))).sub(new V(0, .011 * t * t, 0));
                    lump *= (1 - in(span(t, 2, TAIL - 1))) * (i == 0 ? .7 : 1);
                    turn = turn.mul(Quat.axis(scatter(c.seed(), i + 20), t * .2));
                }
                if (lump > .05 && at.y() > -.5) c.model(i, ROCKS[i % 5], at, lump, turn);
            }
            V back = Frame.facing(anchor.at(), anchor.direction() == null ? V.FORWARD : anchor.direction(), 0).local(anchor.start());
            for (int i = 0; i < 6; i++) {
                double along = .9 + i * 1.5;
                if (along > gone + AHEAD - .5) break;
                double in = out(span(gone + AHEAD - along, 0, 1)), settle = in(closing);
                c.model(20 + i, i % 2 == 0 ? PACKED : MUD, new V(0, .02 - settle * .08, back.z() + along), new V(.9 * in * (1 - settle * .5), .1, 1.2), Quat.axis(V.UP, jitter(c.seed(), i) * .3).mul(Quat.axis(LEFT, .05)));
            }
            if (closing == 0) { dust(c, new V(0, 0, AHEAD - r), "packed_mud", 4, .6); if (age % 3 == 0) c.sound(Layer.BODY, "entity.ravager.step", .8f, .5f); }
            if (age == 0) { c.sound(Layer.IMPACT, "block.deepslate.break", .9f, .5f); c.sound(Layer.IMPACT, "entity.ravager.roar", .25f, .6f); }
            if (Math.abs(t) < .01) { dust(c, heart, "tuff", 14, .8); c.sound(Layer.IMPACT, "item.mace.smash_ground", .9f, .5f); }
        }
    }
    /** A ring of shields drives out of the ground around everybody it protects. */
    static final class Bulwark implements Effect {
        static final double RADIUS = 4;
        private static final int SLABS = 12;
        @Override public int duration() { return 30; }
        @Override public int sampleBudget() { return 100; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < SLABS; i++) {
                double a = i * Math.PI * 2 / SLABS, wait = 1 + (i % 2) * 2, up = pop(span(age, wait, wait + 5)), down = in(span(age, 16 + (i * 5) % 6, 29)), tall = i % 2 == 0 ? 1.35 : .95;
                V outward = VfxMath.polar(1, a, 0), base = outward.mul(RADIUS * (.55 + .45 * out(span(age, 0, 5)))).sub(new V(0, (1 - up) * tall + down * (tall + .3), 0)), axis = lean(outward, .2);
                stand(c, i * 2, i % 2 == 0 ? TUFF : RAW, base, axis, outward, 1.45, tall, .28);
                stand(c, i * 2 + 1, i % 2 == 0 ? CARVED : BRICK, base.add(axis.mul(tall * .3)).add(outward.mul(.08)), axis, outward, .75, tall * .55, .3);
            }
            if (age == 1) {
                for (int i = 0; i < 24; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "tuff"), VfxMath.polar(RADIUS, i * Math.PI / 12, .15));
                c.sound(Layer.IMPACT, "block.heavy_core.place", 1f, .5f); c.sound(Layer.IMPACT, "block.tuff_bricks.place", 1f, .5f);
            }
            if (age == 17) c.sound(Layer.DECORATION, "block.tuff.break", .5f, .5f);
        }
    }

    /** Everything stored is pressed into the body, then the ground rears up in three rings, one behind the other. */
    static final class Reprisal extends TrackedEffect {
        static final int BURST = 8, WAVES = 3, EVERY = 3;
        private final double radius, share;
        Reprisal(Anchor anchor, double radius, double share) { super(anchor, BURST + WAVES * EVERY + 22, 2); this.radius = radius; this.share = share; }
        @Override public int sampleBudget() { return 160; }
        @Override protected void draw(int age, double closing, Canvas c) {
            int lumps = 5 + (int) Math.round(5 * share);
            if (age <= BURST) {
                double lift = out(span(age, 0, 4)), press = in(span(age, 4, BURST));
                for (int i = 0; i < lumps; i++) {
                    double a = i * Math.PI * 2 / lumps + age * .05, size = (.3 + .25 * share) * lift * (1 - .35 * press);
                    c.model(i, ROCKS[i % 4], VfxMath.polar(2.1 - 1.35 * press, a, -.2 + (.75 + .35 * noise(c.seed(), i)) * lift), new V(size, size * 1.2, size), Quat.axis(new V(1, .5, 0), i + age * .12));
                }
                // The ground under the caster gives way.
                for (int i = 0; i < 5; i++) { V tip = VfxMath.polar((.6 + 1.4 * share) * lift, i * Math.PI * .4 + .3, .04); c.beam(12 + i, SEAM, new V(0, .04, 0).add(tip.mul(.2)), tip, .05 + .06 * press); }
            }
            if (age == 0) { c.sound(Layer.WARNING, "block.grindstone.use", .8f, .5f); c.sound(Layer.WARNING, "entity.warden.dig", .5f, .5f); }
            double t = age - BURST - 1;
            if (t < -1) return;
            if (age > BURST) {
                int[] slabs = {6, 9, 12};
                for (int ring = 0, slot = 20; ring < WAVES; slot += slabs[ring++]) {
                    double reach = Math.max(1.3, radius * (ring + 1) / WAVES - .25);
                    upheaval(c, slot, slabs[ring], reach, .6 + .35 * ring + (.35 + .25 * ring) * share, ring * .5 + .26, t - ring * EVERY);
                    if (t == ring * EVERY) {
                        for (int i = 0; i < 14; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "tuff" : "packed_mud"), VfxMath.polar(reach, i * .45, .2));
                        if (ring > 0) c.sound(Layer.IMPACT, "item.mace.smash_ground", .7f, .75f - .1f * ring);
                    }
                }
                // Cracks stay lit for a moment, longer when much was stored.
                double lit = 1 - in(span(t, 4, 8 + 10 * share));
                for (int i = 0; i < 5; i++) if (lit > .05) {
                    double a = i * Math.PI * .4 + .3;
                    V middle = VfxMath.polar(radius * .45, a + .12 * jitter(c.seed(), i), .05);
                    c.beam(i, SEAM, VfxMath.polar(.5, a, .05), middle, .12 * lit); c.beam(6 + i, SEAM, middle, VfxMath.polar(radius * .9 * out(span(t, 0, 6)), a - .1 * jitter(c.seed(), i + 4), .05), .08 * lit);
                }
            }
            if (age == BURST + 1) {
                wave(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .1, 0), 18, .22 + .2 * share);
                c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1f, .5f); c.sound(Layer.IMPACT, "block.deepslate.break", 1f, .5f);
                if (share > .6) c.sound(Layer.IMPACT, "entity.generic.explode", .45f, .5f);
            }
        }
    }

    /**
     * A giant without a face climbs out of the ground behind the caster. The origin is the place it strikes, the
     * caster stands the given distance behind it. Right fist, left fist, both.
     */
    static final class Titan implements Effect {
        static final double AHEAD = 4.5;
        static final int[] BLOWS = {46, 70, 98};
        private static final int FALL = 112, END = 182;
        private static final double UPPER = 4.1, LOWER = 4.7;
        private final double radius, last, ahead;
        Titan(double radius, double last, double ahead) { this.radius = radius; this.last = last; this.ahead = ahead; }
        /** Where the mountains of the last blow stand; the odd ones stay. */
        static V peak(int i, double radius) { return VfxMath.polar(radius * .94, Math.PI / 8 + i * Math.PI / 4, 0); }
        @Override public int duration() { return END; }
        @Override public double extent() { return 26; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            ground(age, c);
            if (age < FALL + 24) body(age, c);
        }
        private static double beat(double age, double from, double to) { return smooth(span(age, from, to)); }
        private void body(int age, Canvas c) {
            double rise = smooth(span(age, 2, 26)), sink = in(span(age, FALL, FALL + 23));
            // Leans back while it lifts a fist and throws its weight behind every blow.
            double tilt = .12;
            for (int i = 0; i < 3; i++) {
                int at = BLOWS[i]; double weight = i == 2 ? 1.25 : 1;
                tilt += weight * (-.2 * beat(age, at - 18, at - 6) + .62 * in(span(age, at - 5, at)) - .42 * beat(age, at + (i == 2 ? 10 : 5), at + (i == 2 ? 26 : 13)));
            }
            double twist = .16 * (swell(span(age, 30, 60)) - swell(span(age, 56, 84)));
            V waist = new V(0, -8.5 * (1 - rise) - 8.5 * sink, -ahead - 2.9);
            Quat turn = Quat.axis(V.UP, twist).mul(Quat.axis(LEFT, tilt)), tremble = Quat.axis(V.FORWARD, rise < 1 ? .02 * Math.sin(age * 1.7) : .06 * sink * Math.sin(age * .9));
            turn = turn.mul(tremble);
            // Waist, chest and shoulders, with one crooked crack of light across the chest.
            part(c, 0, DEEP, waist, turn, new V(0, 1.0, 0), new V(3.0, 2.4, 2.0), 0);
            part(c, 1, RAW, waist, turn, new V(0, .2, 0), new V(4.2, 1.2, 2.8), .1);
            part(c, 2, TUFF, waist, turn, new V(0, 3.5, 0), new V(4.6, 2.9, 2.4), 0);
            part(c, 3, BRICK, waist, turn, new V(1.2, 3.9, 1.0), new V(2.0, 1.7, .9), -.06);
            part(c, 4, BRICK, waist, turn, new V(-1.2, 3.9, 1.0), new V(2.0, 1.7, .9), .06);
            double hot = .5 + .5 * span(age, 24, BLOWS[2]);
            part(c, 5, SEAM, waist, turn, new V(.22, 4.0, 1.12), new V(.3 * hot, 1.7, .9), -.5);
            part(c, 6, SEAM, waist, turn, new V(.1, 2.75, 1.1), new V(.26 * hot, 1.5, .86), .55);
            // The head has no face: a blank carved slab between two heavy cheeks.
            part(c, 7, TUFF, waist, turn, new V(0, 6.5, .75), new V(1.75, 1.9, 1.7), 0);
            part(c, 8, CARVED, waist, turn, new V(0, 6.4, 1.45), new V(1.3, 1.5, .6), 0);
            part(c, 9, RAW, waist, turn, new V(0, 7.5, .85), new V(2.2, .5, 2.1), 0);
            part(c, 10, DEEP, waist, turn, new V(0, 5.3, .3), new V(1.3, 1.1, 1.2), 0);
            // A ridge of rock on its back.
            for (int i = 0; i < 4; i++) {
                V root = waist.add(turn.rotate(new V((i - 1.5) * 1.15, 4.4, -.8)));
                stand(c, 11 + i, i % 2 == 0 ? DRIP : RAW, root, turn.rotate(new V((i - 1.5) * .22, 1, -.55)), turn.rotate(V.FORWARD), .7, i == 1 || i == 2 ? 2.3 : 1.6, .65);
            }
            for (int side = -1; side <= 1; side += 2) arm(age, c, side, waist, turn, sink);
            if (age == 0) { c.sound(Layer.WARNING, "entity.warden.emerge", .9f, .5f); c.sound(Layer.WARNING, "block.bell.resonate", .5f, .5f); }
            if (age < 26 && age % 3 == 0) { dust(c, new V(0, 0, waist.z()), age % 2 == 0 ? "tuff" : "packed_mud", 12, 2.6); if (age % 6 == 0) c.sound(Layer.BODY, "entity.ravager.step", 1f, .5f); }
            if (age == 28) c.sound(Layer.WARNING, "entity.ravager.roar", .7f, .5f);
            if (age == FALL) c.sound(Layer.BODY, "entity.warden.dig", .9f, .5f);
            if (age > FALL && age % 3 == 0) dust(c, new V(0, 1, waist.z()), "tuff", 10, 3);
        }
        private static void part(Canvas c, int slot, Look look, V waist, Quat turn, V at, V size, double roll) { c.model(slot, look, waist.add(turn.rotate(at)), size, turn.mul(Quat.axis(V.FORWARD, roll))); }

        /** 10 slots an arm: shoulder, two bones with their stones, and a fist with knuckles. */
        private void arm(int age, Canvas c, int side, V waist, Quat turn, double sink) {
            int slot = side < 0 ? 20 : 32;
            V shoulder = waist.add(turn.rotate(new V(side * 2.95, 4.75, .1))), fist = fist(age, side, waist);
            V line = fist.sub(shoulder); double far = Math.clamp(line.length(), 1.5, UPPER + LOWER - .05);
            fist = shoulder.add(line.unit().mul(far));
            double along = (UPPER * UPPER - LOWER * LOWER + far * far) / (2 * far), off = Math.sqrt(Math.max(0, UPPER * UPPER - along * along));
            V pole = new V(side * .9, .55, -.3), axis = line.unit(), bend = pole.sub(axis.mul(pole.dot(axis))).unit(), elbow = shoulder.add(axis.mul(along)).add(bend.mul(off));
            V one = elbow.sub(shoulder), two = fist.sub(elbow), face = bend.mul(-1);
            c.model(slot, RAW, shoulder, new V(2.0, 1.9, 2.1), turn.mul(Quat.axis(V.FORWARD, side * -.25)));
            c.model(slot + 1, CARVED, shoulder.add(turn.rotate(new V(side * .35, .75, 0))), new V(1.7, .7, 1.8), turn.mul(Quat.axis(V.FORWARD, side * -.25)));
            stand(c, slot + 2, DEEP, shoulder, one, face, 1.15, one.length(), 1.15);
            stand(c, slot + 3, BRICK, shoulder.add(one.mul(.28)), one, face, 1.4, one.length() * .48, 1.35);
            stand(c, slot + 4, TUFF, elbow.sub(two.unit().mul(.5)), two, face, 1.35, two.length() * .62, 1.35);
            stand(c, slot + 5, RAW, elbow, two, face, 1.05, two.length(), 1.05);
            V down = two.unit(), across = down.cross(face).unit();
            stand(c, slot + 6, TUFF, fist.sub(down.mul(.7)), down, face, 1.85, 1.65, 1.8);
            for (int i = 0; i < 3; i++) stand(c, slot + 7 + i, i == 1 ? BRICK : CARVED, fist.add(across.mul((i - 1) * .62)).add(down.mul(.35)), down, face, .56, .85, 2.0);
            if (sink == 0) for (int at = side < 0 ? 0 : 1; at < 3; at += 2) if (age == BLOWS[at] - 5 || at == 0 && age == BLOWS[2] - 5 && side < 0) c.sound(Layer.WARNING, "item.mace.smash_air", .8f, .5f);
        }
        /** The way of one fist: planted to push the body up, raised, thrown down, and again for the last blow. */
        private V fist(int age, int side, V waist) {
            int mine = BLOWS[side < 0 ? 0 : 1], both = BLOWS[2];
            V rest = new V(side * 4.4, .75 - 7 * (1 - out(span(age, 6, 16))), -ahead + .9), high = new V(side * 2.2, 10.4, -ahead - 3.4), hit = new V(side * 1.1, .8, 0);
            V joined = new V(side * .95, 11, -ahead - 3.2), end = new V(side * .95, .85, 0);
            if (age < mine - 5) return rest.lerp(high, beat(age, mine - 20, mine - 6)).add(new V(side * 1.2 * swell(span(age, mine - 20, mine - 6)), 0, 0));
            if (age <= mine) return strike(high, hit, in(span(age, mine - 5, mine)));
            if (age < both - 5) return hit.lerp(joined, beat(age, side < 0 ? mine + 18 : mine + 6, both - 7)).add(new V(side * 1.6 * swell(span(age, mine + 6, both - 7)), 0, 0));
            if (age <= both) return strike(joined, end, in(span(age, both - 5, both)));
            V limp = new V(side * 3.4, .6, -ahead + .4);
            return end.lerp(limp, beat(age, both + 14, FALL + 10)).add(new V(0, waist.y() * span(age, FALL, FALL + 8), 0));
        }
        private static V strike(V from, V to, double t) { V top = new V(to.x(), from.y() + .6, to.z() - 1.5); return from.lerp(top, t).lerp(top.lerp(to, t), t); }

        private void ground(int age, Canvas c) {
            // Where the fists will land, from the moment the giant stands.
            double sign = out(span(age, 10, 24)) * (1 - span(age, BLOWS[2], BLOWS[2] + 4));
            for (int i = 0; i < 10 && sign > .02; i++) {
                double a = i * Math.PI / 5, reach = age > BLOWS[1] + 8 ? last + (radius - last) * (1 - smooth(span(age, BLOWS[1] + 8, BLOWS[1] + 18))) : radius;
                V outward = VfxMath.polar(1, a, 0);
                stand(c, 54 + i, i % 2 == 0 ? PACKED : SEAM, outward.mul(reach).sub(new V(0, .1, 0)), lean(outward, .9), outward, 1.1 * sign, .34 * sign, .16);
            }
            for (int blow = 0; blow < 3; blow++) {
                int t = age - BLOWS[blow];
                if (t < 0 || t > 40) continue;
                boolean end = blow == 2; double reach = end ? last : radius;
                V at = new V(end ? 0 : blow == 0 ? -1.1 : 1.1, 0, 0);
                upheaval(c, 44, end ? 10 : 9, reach * .62, end ? 2.1 : 1.45, blow, t - 1);
                if (t == 0) {
                    if (end) c.shake(16);
                    burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, at.add(new V(0, .3, 0)), end ? 34 : 18, end ? .34 : .22);
                    wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), end ? 34 : 18, end ? .5 : .32);
                    for (int i = 0; i < (end ? 48 : 26); i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "tuff" : "mud_bricks"), VfxMath.polar(reach * noise(c.seed(), i + blow * 50), i * 2.4, .3));
                    c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1f, end ? .5f : .65f); c.sound(Layer.IMPACT, "block.anvil.land", end ? .6f : .35f, .5f);
                    if (end) { c.sound(Layer.IMPACT, "entity.generic.explode", .9f, .5f); c.sound(Layer.IMPACT, "entity.warden.sonic_boom", .35f, .5f); }
                }
            }
            // The range: half of it is drawn here and goes with the spell, the other half stays as stones.
            int t = age - BLOWS[2];
            if (t < 0) return;
            double up = pop(span(t, -1, 6)), down = in(span(t, 66, END - BLOWS[2] - 1));
            for (int i = 0; i < 8; i += 2) {
                V at = peak(i, last), outward = at.unit();
                mountain(c, 64 + i * 3, c.seed() + i, at.sub(new V(0, 4.9 * (1 - up) + 5.1 * down, 0)), lean(outward, .12), 1.35, DRIP);
                if (t == 2) c.soundAt(Layer.BODY, at, "block.deepslate.break", 1f, .5f);
            }
            if (t == 66) c.sound(Layer.BODY, "block.tuff.break", .8f, .5f);
        }
    }
}
