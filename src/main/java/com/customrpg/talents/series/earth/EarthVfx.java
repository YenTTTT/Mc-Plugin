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
            MUD = Look.block("mud"), DRIP = Look.block("dripstone_block"), RAW = Look.block("tuff"), DEEP = Look.block("cobbled_deepslate"), SEAM = Look.block("ochre_froglight[axis=y]"), TIP = Look.block("calcite");
    static final Look[] ROCKS = {TUFF, BRICK, RAW, PACKED, DRIP};
    static final V LEFT = new V(1, 0, 0);

    // ---- a common language

    /** A block standing on a point: width across, height along the axis, depth toward the face. */
    static void stand(Canvas c, int slot, Look look, V base, V axis, V face, double w, double h, double d) {
        if (w < .02 || h < .02 || d < .02) return;
        V up = axis.unit();
        c.model(slot, look, base.add(up.mul(h / 2)), new V(w, h, d), orient(up, face));
    }
    /** The same on something that is turned as a whole around a point. */
    private static void stand(Canvas c, Quat turn, V pivot, int slot, Look look, V base, V axis, V face, double w, double h, double d) {
        if (w < .02 || h < .02 || d < .02) return;
        V up = axis.unit();
        c.model(slot, look, pivot.add(turn.rotate(base.add(up.mul(h / 2)).sub(pivot))), new V(w, h, d), turn.mul(orient(up, face)));
    }
    /** An axis leaning from upright toward a direction on the ground. */
    static V lean(V toward, double angle) { return new V(0, Math.cos(angle), 0).add(toward.mul(Math.sin(angle))); }
    static void dust(Canvas c, V at, String material, int count, double radius) {
        for (int i = 0; i < count; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, material), at.add(VfxMath.polar(radius * noise(c.seed(), i + 300), i * 2.4, .1 + .3 * noise(c.seed(), i + 330))));
    }
    /** Ground that rears up in a ring: every slab is torn loose, stands for a moment and falls back. One slot per slab. */
    static void upheaval(Canvas c, int slot, int slabs, double radius, double height, double turn, double t) {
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

    enum Kind { PILLAR, STUMP, HAND, OATH, SHELL, HORN }
    /** One standing stone. Its frame turns places in the world into places on it. */
    static final class Stone {
        final Kind kind; final Frame frame; final long seed; private final boolean dropped; private List<V> throwAt; private boolean torn;
        Stone(Kind kind, Frame frame) { this(kind, frame, false); }
        Stone(Kind kind, Frame frame, boolean dropped) { this.kind = kind; this.frame = frame; this.dropped = dropped; seed = Double.hashCode(Math.floor(frame.origin().x() * 4) + 512 * Math.floor(frame.origin().z() * 4)); }
        /** It flies apart instead of crumbling, and these places are hit. */
        void burst(List<V> targets) { throwAt = List.copyOf(targets); }
        /** Somebody carries it away; only the hole is left. */
        void tear() { torn = true; }
    }
    static final class Standing extends TrackedEffect {
        static final int FLIGHT = 7;
        private static final int TAIL = 18;
        private final Stone stone; private int seen, jolt = -100;
        Standing(Anchor anchor, Stone stone, int ticks) { super(anchor, ticks + TAIL, TAIL); this.stone = stone; }
        @Override public int sampleBudget() { return 90; }
        V place() { return anchor.at(); }
        boolean over() { return anchor.ended(); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; jolt = age; c.sound(Layer.BODY, "block.tuff_bricks.hit", .9f, .5f); dust(c, new V(0, 1, 0), "tuff", 6, .5); }
            double tall = height(stone.kind);
            if (closing > 0 && stone.throwAt != null) { apart(closing * TAIL - 1, tall, c); return; }
            if (closing > 0 && stone.torn) { hole(closing * TAIL - 1, c); return; }
            double hit = Math.max(0, 1 - (age - jolt) / 8.0), shake = .07 * hit * Math.sin(age * 2.6);
            boolean above = stone.dropped || stone.kind == Kind.HAND || stone.kind == Kind.SHELL;
            double rise = above ? 1 : pop(span(age, -1, 4)), sink = in(closing);
            // Crumbling: it tilts, grinds and goes back where it came from.
            V axis = lean(new V(.6, 0, .8), shake + .22 * sink);
            solid(c, stone.kind, stone.seed, new V(0, -(1 - rise) * tall - sink * (tall + .2), 0), axis, 1, hit);
            if (age == 0 && !above) { dust(c, V.ZERO, "tuff", 10, .8); c.sound(Layer.BODY, "block.deepslate.place", .8f, .5f); }
            if (closing > 0 && sink < .9) { dust(c, V.ZERO, "tuff", 2, .7); if (closing * TAIL <= 1.01) c.sound(Layer.BODY, "block.tuff.break", .5f, .5f); }
        }
        private void apart(double t, double tall, Canvas c) {
            V heart = new V(0, tall * .5, 0);
            for (int i = 0; i < 3 && i < stone.throwAt.size(); i++) {
                V to = stone.throwAt.get(i);
                double go = span(t, 0, FLIGHT), after = t - FLIGHT, size = .46 * (1 - in(span(after, 0, 5)));
                V at = heart.lerp(to, go).add(new V(0, Math.sin(Math.PI * go) * (.7 + .16 * to.length()), 0));
                if (size > .03) c.model(i, i == 0 ? BRICK : TUFF, at, size, Quat.axis(new V(1, .4, .2), t * .8 + i));
                if (t == FLIGHT) { c.sound(Layer.IMPACT, "block.dripstone_block.break", .9f, .6f); for (int p = 0; p < 6; p++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "mud_bricks"), to.add(scatter(stone.seed, p).mul(.4))); }
            }
            // What was one stone is a cloud of pieces at once.
            for (int i = 0; i < 4; i++) {
                V way = scatter(stone.seed, i + 10); way = new V(way.x(), Math.abs(way.y()) * .5 + .2, way.z());
                V at = heart.add(new V(0, tall * .2 * (i - 1.5), 0)).add(way.mul(1.7 * out(span(t, 0, 9)))).sub(new V(0, .012 * t * t, 0));
                double size = (.62 - .08 * i) * (1 - in(span(t, 3, 16)));
                if (size > .04 && at.y() > -.4) c.model(10 + i, ROCKS[i], at, new V(size, size * 1.3, size), Quat.axis(scatter(stone.seed, i + 30), t * .28 + i));
            }
            if (t < 4) c.model(20, SEAM, heart, .7 * (1 - t / 4), Quat.axis(new V(1, 1, 0), t));
            if (t <= 0) { dust(c, heart, "tuff", 18, 1); burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, heart, 8, .1); c.sound(Layer.IMPACT, "block.deepslate.break", 1f, .5f); c.sound(Layer.IMPACT, "item.mace.smash_ground", .5f, .8f); }
        }
        private void hole(double t, Canvas c) {
            double wide = out(span(t, -1, 3)), gone = in(span(t, 9, TAIL - 1));
            for (int i = 0; i < 5; i++) {
                double a = i * Math.PI * .4 + noise(stone.seed, i); V out = VfxMath.polar(1, a, 0);
                stand(c, i, i % 2 == 0 ? MUD : PACKED, VfxMath.polar(.3 + .3 * wide, a, -.1 - .4 * gone), lean(out, .5 + .4 * wide), out, .5, .45, .3);
            }
        }
        /** How many models it needs this moment. */
        int cost() { return anchor.ended() && stone.throwAt != null ? 8 : anchor.ended() && stone.torn ? 5 : stone.kind == Kind.HAND ? 11 : 6; }
        static double height(Kind kind) { return switch (kind) { case PILLAR -> 2.1; case STUMP -> 1.2; case HAND -> 1.7; case OATH -> 2.0; case SHELL -> 1.9; case HORN -> 2.1; }; }
    }
    /** All stones of one player. Each is drawn in its own place, so the effect only has to stay near its owner. */
    static final class Field extends TrackedEffect {
        private static final int MOST = 62;
        private static final double SIGHT = 28;
        private static final class Part { final Standing standing; final V facing; final int slot; int age; Part(Standing standing, V facing, int slot) { this.standing = standing; this.facing = facing; this.slot = slot; } }
        private final List<Part> parts;
        private int made; int frames;
        /** What the one before it still showed goes on here. */
        Field(Anchor anchor, Field before) {
            super(anchor, 6000, 1);
            parts = before == null ? new ArrayList<>() : before.parts; made = before == null ? 0 : before.made;
        }
        void add(Anchor at, Stone stone) { parts.add(new Part(new Standing(at, stone, 6000 - Standing.TAIL), stone.frame.forward(), made++ % 60)); }
        boolean empty() { return parts.isEmpty(); }
        @Override public int modelBudget() { return 64; }
        @Override public int sampleBudget() { return 220; }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            frames++;
            if (closing > 0) return;
            Frame frame = Frame.facing(anchor.at(), V.FORWARD, 0);
            int left = MOST;
            // The newest first: when there is no room it is an old one, already sinking, that goes.
            for (int i = parts.size() - 1; i >= 0; i--) {
                Part part = parts.get(i);
                if (part.age > 0 && part.standing.done(part.age)) { parts.remove(i); continue; }
                V at = frame.local(part.standing.place());
                int cost = part.standing.cost();
                if (cost <= left && at.length() < SIGHT) { left -= cost; part.standing.frame(part.age, c.child(part.slot, at, part.facing)); }
                else if (part.standing.over()) { parts.remove(i); continue; }
                part.age++;
            }
        }
    }
    /** Draws one whole stone: at most 11 slots from 0. */
    static void solid(Canvas c, Kind kind, long seed, V base, V axis, double size, double hot) { solid(c, Quat.IDENTITY, base, kind, seed, base, axis, size, hot); }
    static void solid(Canvas c, Quat turn, V pivot, Kind kind, long seed, V base, V axis, double size, double hot) {
        Look seam = hot > .4 ? SEAM : CARVED;
        V z = V.FORWARD;
        switch (kind) {
            case PILLAR -> {
                V side = VfxMath.polar(1, 1 + noise(seed, 1) * 2, 0), up = axis.add(side.mul(.07));
                stand(c, turn, pivot, 0, RAW, base, axis, VfxMath.polar(1, .3, 0), 1.1 * size, .5 * size, 1.0 * size);
                stand(c, turn, pivot, 1, TUFF, base, up, VfxMath.polar(1, .9, 0), .76 * size, 1.5 * size, .76 * size);
                stand(c, turn, pivot, 2, RAW, base, up, VfxMath.polar(1, .9 + Math.PI / 4, 0), .68 * size, 1.8 * size, .68 * size);
                stand(c, turn, pivot, 3, BRICK, base, axis.add(side.mul(.11)), VfxMath.polar(1, .4, 0), .42 * size, 2.2 * size, .46 * size);
                stand(c, turn, pivot, 4, seam, base.add(up.mul(.82 * size)), up, VfxMath.polar(1, .9, 0), .86 * size, .22 * size, .86 * size);
                stand(c, turn, pivot, 5, DRIP, base.add(side.mul(-.42)), axis.add(side.mul(-.4)), side, .36 * size, 1.0 * size, .36 * size);
            }
            case STUMP -> {
                for (int i = 0; i < 4; i++) {
                    double tall = new double[]{.95, 1.2, .6, .85}[i] * size, x = (i - 1.5) * .5 * size;
                    V lean = axis.add(new V(.1 * jitter(seed, i), 0, .16 * jitter(seed, i + 8)));
                    stand(c, turn, pivot, i, i % 2 == 0 ? TUFF : BRICK, base.add(new V(x, 0, .08 * size * jitter(seed, i + 4))), lean, z, .48 * size, tall, .36 * size);
                }
                stand(c, turn, pivot, 4, seam, base.add(new V(0, 0, .22 * size)), axis.add(new V(0, 0, .5)), z, .7 * size, .4 * size, .2 * size);
            }
            case HAND -> hand(c, turn, pivot, 0, base.sub(new V(0, .35 * size, 0)), axis, size, 1.5, hot);
            case OATH -> {
                stand(c, turn, pivot, 0, RAW, base, axis, z, 1.15 * size, .32 * size, .8 * size);
                stand(c, turn, pivot, 1, TUFF, base, axis, z, .8 * size, 1.55 * size, .36 * size);
                stand(c, turn, pivot, 2, CARVED, base.add(axis.mul(.8 * size)), axis, z, .62 * size, .62 * size, .46 * size);
                stand(c, turn, pivot, 3, BRICK, base.add(axis.mul(1.55 * size)), axis, z, .96 * size, .26 * size, .5 * size);
                stand(c, turn, pivot, 4, SEAM, base.add(axis.mul(.36 * size)), axis, z, (.1 + .1 * hot) * size, 1.12 * size, .42 * size);
                stand(c, turn, pivot, 5, TUFF, base.add(axis.mul(1.8 * size)), axis, z, .5 * size, .2 * size, .4 * size);
            }
            // One horn of the ox, still sticking out of the ground.
            case HORN -> {
                stand(c, turn, pivot, 0, PACKED, base, axis, z, 1.05 * size, .3 * size, .9 * size);
                stand(c, turn, pivot, 1, BRICK, base, axis, VfxMath.polar(1, .6, 0), .78 * size, .52 * size, .78 * size);
                V at = base.add(axis.mul(.4 * size));
                for (int i = 0; i < 4; i++) {
                    V way = axis.add(new V(.75 - .5 * i, 0, 0)).unit();
                    double wide = (.5 - .1 * i) * size, tall = (.55 - .04 * i) * size;
                    stand(c, turn, pivot, 2 + i, hot > .4 && i == 0 ? SEAM : i == 3 ? TIP : DRIP, at, way, z, wide, tall * 1.15, wide);
                    at = at.add(way.mul(tall));
                }
            }
            // A plate of the titan, set upright with the hollow side inward.
            case SHELL -> {
                V in = z.mul(-1);
                stand(c, turn, pivot, 0, TUFF, base, axis, z, 1.0 * size, 1.7 * size, .34 * size);
                for (int side = -1; side <= 1; side += 2) stand(c, turn, pivot, side < 0 ? 1 : 2, RAW, base.add(new V(side * .56, 0, -.16).mul(size)), axis.add(new V(side * .1, 0, 0)), new V(side * .8, 0, 1), .5 * size, 1.25 * size, .32 * size);
                stand(c, turn, pivot, 3, CARVED, base.add(axis.mul(1.62 * size)), axis, z, 1.12 * size, .26 * size, .5 * size);
                stand(c, turn, pivot, 4, SEAM, base.add(axis.mul(.3 * size)).add(in.mul(.15 * size)), axis.add(new V(.16, 0, 0)), z, (.1 + .08 * hot) * size, 1.1 * size, .12 * size);
                stand(c, turn, pivot, 5, DRIP, base.add(axis.mul(1.7 * size)), axis.add(new V(.25, 0, .3)), z, .26 * size, .5 * size, .26 * size);
            }
        }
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
        private final double half; private int seen, jolt = -100, steps; private double walked, pace; private V last;
        Rampart(Anchor anchor, double half, int ticks) { super(anchor, ticks + TAIL, TAIL); this.half = half; }
        @Override public int sampleBudget() { return 140; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; jolt = age; c.sound(Layer.IMPACT, "block.anvil.land", .3f, .5f); c.sound(Layer.BODY, "block.tuff_bricks.break", .8f, .6f); }
            // It walks like furniture that is pushed: one end after the other.
            if (last != null) { double gone = anchor.at().sub(last).length(); walked += gone; pace += (Math.min(1, gone / .12) - pace) * .4; }
            last = anchor.at();
            if (closing == 0 && (int) (walked / 1.1) > steps) { steps = (int) (walked / 1.1); c.sound(Layer.BODY, "block.deepslate.step", .8f, .5f); c.sound(Layer.DECORATION, "entity.ravager.step", .3f, .5f); dust(c, new V(steps % 2 == 0 ? half * .6 : -half * .6, 0, 0), "packed_mud", 5, .6); }
            int slabs = half > 2.45 ? 7 : 5; double w = half * 2 / slabs, t = closing * TAIL - 1, hit = Math.max(0, 1 - (age - jolt) / 9.0);
            for (int i = 0; i < slabs; i++) {
                double x = -half + w * (i + .5), far = Math.abs(x) / half, wait = Math.abs(i - slabs / 2) * 2;
                // Low in the middle, so that its owner looks and strikes over it, with a tower at each end. Falling it grows to its full reach.
                double low = .66, tall = low + (2.5 - low) * Math.pow(far, 2.1) + (closing > 0 ? Math.max(0, 1.6 - low) * (1 - far) * in(span(t, 2, FALL)) : 0);
                // It stands up like a drawbridge pulled too hard, and stops dead.
                double open = span(age, wait, wait + 6), angle = 1.5 * (1 - in(open)) - .12 * swell(span(age, wait + 6, wait + 11)) - .16 * hit * (1 - far * .5), slide = 0, sink = 0;
                if (closing > 0) {
                    angle = t < 2 ? -.16 * (t + 1) / 2 : -.16 + 1.72 * in(span(t, 2, FALL));
                    slide = .95 * in(span(t, 1, FALL)); sink = in(span(t, FALL + 4, TAIL - 1));
                    if (t > FALL) angle -= .12 * swell(span(t, FALL, FALL + 4)) * (i % 2 == 0 ? 1 : .4);
                }
                double grow = out(span(age, wait, wait + 4));
                V base = new V(x, .04 + .2 * pace * Math.max(0, Math.sin(walked * Math.PI / 1.1 + (x > .1 ? Math.PI : 0))) * far - sink * .6 + (closing > 0 && t >= FALL - 1 ? .12 : 0), slide - .25 * far * far), axis = lean(V.FORWARD, angle), face = axis.cross(LEFT).mul(-1).unit();
                stand(c, i * 3, i % 2 == 0 ? TUFF : RAW, base, axis, face, w * .97, tall * grow, .34);
                stand(c, i * 3 + 1, hit > .45 ? SEAM : i % 2 == 0 ? BRICK : PACKED, base.add(axis.mul(tall * .12)), axis, face, w * .62, tall * .64 * grow, .48);
                stand(c, i * 3 + 2, CARVED, base.add(axis.mul(tall * grow - .1)), axis, face, w * .84, .26 * grow, .56);
                if (age == wait + 6) { dust(c, new V(x, 0, 0), "tuff", 4, .5); c.soundAt(Layer.BODY, base, "block.deepslate.place", .9f, .5f + .05f * i); }
                if (Math.abs(t - FALL) < .01) dust(c, new V(x, 0, 1.2), i % 2 == 0 ? "tuff" : "mud_bricks", 7, 1.1);
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.warden.dig", .5f, .7f);
            if (hit == 1) dust(c, new V(0, .6, .3), "tuff", 8, 1);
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
    private static void hand(Canvas c, int slot, V base, V axis, double size, double grip, double hot) { hand(c, Quat.IDENTITY, base, slot, base, axis, size, grip, hot); }
    private static void hand(Canvas c, Quat turn, V pivot, int slot, V base, V axis, double size, double grip, double hot) {
        double hold = Math.min(1, grip), fist = Math.clamp((grip - 1) * 2, 0, 1);
        V back = new V(0, 0, -.62 * size * (1 - fist * .55));
        stand(c, turn, pivot, slot, DEEP, base.add(back), axis, V.FORWARD, .85 * size, .95 * size, .6 * size);
        V palm = base.add(back).add(axis.mul(.8 * size));
        stand(c, turn, pivot, slot + 1, TUFF, palm, axis, V.FORWARD, 1.4 * size, 1.05 * size, .46 * size);
        V root = palm.add(axis.mul(1.0 * size));
        for (int i = 0; i < 4; i++) {
            double x = (i - 1.5) * .36, reach = (i == 0 || i == 3 ? .58 : .7) * size, spread = x * .55 * (1 - hold);
            double first = -.3 + hold * 1.35 + fist * .65, second = first + .25 + hold * .95 + fist * .55;
            V from = root.add(new V(x * size, 0, 0)), one = new V(spread, Math.cos(first), Math.sin(first)), two = new V(spread, Math.cos(second), Math.sin(second)), knuckle = from.add(one.unit().mul(reach));
            stand(c, turn, pivot, slot + 2 + i * 2, i % 2 == 0 ? BRICK : RAW, from, one, new V(0, -one.z(), one.y()), .33 * size, reach * 1.1, .36 * size);
            stand(c, turn, pivot, slot + 3 + i * 2, hot > .4 ? SEAM : i % 2 == 0 ? RAW : BRICK, knuckle, two, new V(0, -two.z(), two.y()), .28 * size, reach * .95, .3 * size);
        }
        V thumb = new V(.75 - 1.1 * hold, .75 - .35 * hold, .25 + .9 * hold);
        stand(c, turn, pivot, slot + 10, BRICK, palm.add(new V(.68 * size, .28 * size, .12 * size)), thumb, V.FORWARD.sub(thumb.unit().mul(thumb.unit().z())), .34 * size, .85 * size, .34 * size);
    }
    /** Knuckles push the ground up, the hand tears out of it, closes and ploughs its way to the caster. */
    static final class Hand extends TrackedEffect {
        static final int GRAB = 10, SQUEEZE = 3, DRAG = 14, WHIP = 4;
        /** At the end the fist sets down this far behind the victim, so it hides nobody. */
        static final double REST = .95;
        private final double radius; private final int hold; private int thrown = -1; private V before, facing;
        Hand(Anchor anchor, double radius) { this(anchor, radius, 0); }
        /** After the drag it keeps its catch for so many ticks. When the anchor's phase rises it throws where the anchor points then. */
        Hand(Anchor anchor, double radius, int hold) { super(anchor, GRAB + SQUEEZE + DRAG + 10 + (hold == 0 ? 0 : hold + WHIP + 8), 3); this.radius = radius; this.hold = hold; }
        /** The hand itself turns to throw, not everything around it. */
        @Override public V direction() { if (before == null || anchor.phase == 0) before = anchor.direction(); return before; }
        @Override public int sampleBudget() { return 120; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V start = Frame.facing(anchor.at(), before == null ? V.FORWARD : before, 0).local(anchor.start());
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
            if (hold > 0) grip = age <= GRAB ? 0 : pop(span(age, GRAB, GRAB + SQUEEZE));
            double late = hold > 0 ? 0 : span(age, GRAB + SQUEEZE + DRAG - 4, GRAB + SQUEEZE + DRAG), pull = age > GRAB + SQUEEZE ? .2 * (1 - late) : 0, tremor = pull > 0 ? .03 * Math.sin(age * 2.7) : 0;
            double scale = size + (1 - size) * late;
            if (anchor.phase > 0) { fling(age, size, c); return; }
            if (hold > 0 && age > GRAB + SQUEEZE + DRAG) { pull = -.12 + .05 * Math.sin(age * .5); if (age % 10 == 0) c.sound(Layer.BODY, "block.grindstone.use", .25f, .5f); }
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
        /** The arm turns, snaps forward like that of a catapult, opens and sinks. */
        private void fling(int age, double size, Canvas c) {
            if (thrown < 0) { thrown = age; facing = Frame.facing(V.ZERO, before == null ? V.FORWARD : before, 0).local(anchor.direction()); c.sound(Layer.WARNING, "item.mace.smash_air", .8f, .5f); }
            int t = age - thrown;
            double turn = smooth(span(t, 0, WHIP - 1.0)), snap = in(span(t, WHIP - 1.0, WHIP + 1)), bend = -.15 * turn + 1.35 * snap, low = in(span(t, WHIP + 1, WHIP + 6));
            // It steps away from whoever stands behind it, or its back would fill his view.
            hand(c, Quat.axis(V.UP, Math.atan2(facing.x(), facing.z()) * turn), V.ZERO, 0, new V(0, -.35 * turn - 2.2 * low, 1.15 * turn), lean(V.FORWARD, bend), size + (.9 - size) * turn, 1 - snap, 0);
            if (t == WHIP) { dust(c, V.ZERO, "packed_mud", 12, .9); c.sound(Layer.IMPACT, "entity.iron_golem.attack", .9f, .6f); c.sound(Layer.IMPACT, "block.deepslate.break", .8f, .5f); }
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
        private final double ahead; private final List<V> ruts = new ArrayList<>();
        private double size; private int met; private V first, last, way = V.FORWARD; private Quat turned = Quat.IDENTITY;
        /** In front of whoever pushes it. Phase 1 when the anchor ends: another one takes over from here. */
        Boulder(Anchor anchor) { super(anchor, ROLL + 8 + TAIL, TAIL); ahead = AHEAD; }
        /** On its own, exactly at its anchor. Phase 2: it has met a wall. */
        Boulder(Anchor anchor, int ticks) { super(anchor, ticks + 4 + TAIL, TAIL); ahead = 0; }
        @Override public int sampleBudget() { return 120; }
        /** On its own it may be thrown back by a wall; what it left on the ground does not turn with it. */
        @Override public V direction() { if (ahead > 0) return anchor.direction(); if (first == null) first = anchor.direction(); return first; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0 && anchor.phase == 1) return;
            size = age == 0 ? anchor.value * (ahead > 0 ? .6 : 1) : size + (anchor.value - size) * .4;
            double gone = anchor.offset().length(), r = .78 * size, t = closing * TAIL - 1;
            V heart = new V(0, r * .92, ahead);
            Quat roll = ahead > 0 ? Quat.axis(LEFT, (gone + age * .12) / r) : alone(closing, r, c);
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
            for (int i = 0; i < 6 && ahead > 0; i++) {
                double along = .9 + i * 1.5;
                if (along > gone + AHEAD - .5) break;
                double in = out(span(gone + AHEAD - along, 0, 1)), settle = in(closing);
                c.model(20 + i, i % 2 == 0 ? PACKED : MUD, new V(0, .02 - settle * .08, back.z() + along), new V(.9 * in * (1 - settle * .5), .1, 1.2), Quat.axis(V.UP, jitter(c.seed(), i) * .3).mul(Quat.axis(LEFT, .05)));
            }
            if (closing == 0) { dust(c, new V(0, 0, ahead - r), "packed_mud", 4, .6); if (age % 3 == 0) c.sound(Layer.BODY, "entity.ravager.step", .8f, .5f); }
            if (age == 0 && ahead > 0) { c.sound(Layer.IMPACT, "block.deepslate.break", .9f, .5f); c.sound(Layer.IMPACT, "entity.ravager.roar", .25f, .6f); }
            if (Math.abs(t) < .01) { dust(c, heart, "tuff", 14, .8); c.sound(Layer.IMPACT, "item.mace.smash_ground", .9f, .5f); }
        }
        /** It turns about the axis across its way, whichever way that is, and leaves clods behind. */
        private Quat alone(double closing, double r, Canvas c) {
            Frame frame = Frame.facing(anchor.at(), first == null ? V.FORWARD : first, 0);
            V step = last == null ? V.ZERO : anchor.at().sub(last);
            if (step.length() > .01) { way = frame.local(frame.origin().add(step)).unit(); turned = Quat.axis(V.UP.cross(way).unit(), step.length() / r).mul(turned).unit(); }
            last = anchor.at();
            if (ruts.isEmpty() || ruts.getLast().sub(last).length() > 1.4) ruts.add(last);
            for (int i = Math.max(0, ruts.size() - 6); i < ruts.size(); i++) {
                double old = (ruts.size() - 1 - i) / 6.0, wide = (1 - old * .5) * (1 - in(closing));
                if (wide > .05) c.model(20 + i % 8, i % 2 == 0 ? PACKED : MUD, frame.local(ruts.get(i)).add(new V(0, .02, 0)), new V(.85, .1, .85).mul(wide), Quat.axis(V.UP, i * 1.1).mul(Quat.axis(LEFT, .08)));
            }
            if (anchor.phase == 2 && met == 0) { met = 1; dust(c, new V(0, .8, 0), "tuff", 14, .9); c.sound(Layer.IMPACT, "block.deepslate.break", 1f, .5f); c.sound(Layer.IMPACT, "item.mace.smash_ground", .7f, .8f); }
            return turned;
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

    /** What the stomp made a monster feel: two heavy brows of stone over its head for as long as it is angry with the caster. */
    static void called(Canvas c, MarkField.Spot spot, int age) {
        double grow = pop(span(spot.since, 0, 6)) * out(Math.min(1, spot.left * 6)), turn = age * .05, beat = .04 * Math.sin(age * .5 + spot.seed % 7);
        for (int side = -1; side <= 1; side += 2) {
            V along = VfxMath.polar(1, turn, 0).mul(side), at = new V(0, spot.height + .42 + beat, 0).add(along.mul(.25 * grow));
            stand(c, side < 0 ? 0 : 1, SEAM, at, along.add(new V(0, .75, 0)), along.cross(V.UP), .2 * grow, .5 * grow, .2 * grow);
        }
    }

    /** A stone foot comes down beside the caster, and the ground passes the blow on in three rings of teeth. */
    static final class Stomp implements Effect {
        static final int HIT = 6, SPREAD = 9;
        private final double range, body;
        /** The foot is as large as the body it belongs to. */
        Stomp(double range, double body) { this.range = range; this.body = body; }
        /** When the rings reach something so far away, counted from the blow. */
        static int delay(double distance, double range) { return 1 + (int) Math.round(SPREAD * Math.clamp(distance / range, 0, 1)); }
        @Override public int duration() { return HIT + SPREAD + 20; }
        @Override public int sampleBudget() { return 160; }
        @Override public void frame(int age, Canvas c) {
            foot(age, c);
            for (int ring = 0; ring < 3; ring++) {
                int teeth = 7 + ring * 4; double far = (ring + .75) / 2.75, reach = range * far, t = age - HIT - delay(reach, range);
                if (t < 0 || t >= 15) continue;
                double up = out(span(t, -1, 3)), down = in(span(t, 6, 15));
                for (int i = 0; i < teeth; i++) {
                    double a = ring * .4 + i * Math.PI * 2 / teeth, tall = (1.25 - .2 * ring) * (.75 + .5 * noise(c.seed(), ring * 20 + i));
                    V outward = VfxMath.polar(1, a, 0), base = outward.mul(reach).sub(new V(0, (tall + .2) * (1 - up + down), 0));
                    // All of them bend toward the caster: come here.
                    stand(c, 10 + ring * 20 + i, ROCKS[(i + ring) % 5], base, lean(outward, -.5), outward, 1.05, tall, .42);
                }
                if (t == 0) { dust(c, V.ZERO, "tuff", 14, reach); c.sound(Layer.BODY, "block.deepslate.break", .8f, .5f + .12f * ring); }
            }
            if (age == 0) c.sound(Layer.WARNING, "block.grindstone.use", .5f, .5f);
            if (age == HIT) {
                burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .2, 0), 16, .2);
                wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .15, 0), 26, .6);
                c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", .9f, .6f); c.sound(Layer.IMPACT, "entity.ravager.roar", .9f, .6f); c.sound(Layer.IMPACT, "block.bell.resonate", .4f, .5f);
            }
        }
        private void foot(int age, Canvas c) {
            double size = 1.25 * body * pop(span(age, -1, 3)) * (1 - in(span(age, HIT + 8, HIT + 15)));
            if (size < .04) return;
            double high = age < HIT ? 1.5 * smooth(span(age, -1, HIT - 2)) * (1 - in(span(age, HIT - 2, HIT))) : -.06, tip = .35 * span(high, 0, 1.5);
            V sole = new V(-1.45 * body, high * body, .5), up = lean(V.FORWARD, tip), front = up.cross(LEFT).mul(-1).unit();
            stand(c, 0, DEEP, sole.add(up.mul(.3 * size)).sub(front.mul(.3 * size)), up, front, .72 * size, 1.45 * size, .74 * size);
            stand(c, 1, BRICK, sole.add(up.mul(.62 * size)).sub(front.mul(.3 * size)), up, front, .95 * size, .75 * size, .95 * size);
            stand(c, 2, CARVED, sole.add(up.mul(1.45 * size)).sub(front.mul(.3 * size)), up, front, 1.05 * size, .26 * size, 1.05 * size);
            stand(c, 3, TUFF, sole, up, front, .98 * size, .55 * size, 1.45 * size);
            for (int i = 0; i < 3; i++) stand(c, 4 + i, i == 1 ? RAW : BRICK, sole.add(front.mul(.82 * size)).add(new V((i - 1) * .33 * size, 0, 0)), up, front, .3 * size, .38 * size, .44 * size);
            if (age == HIT) dust(c, new V(sole.x(), 0, sole.z()), "tuff", 16, 1.2 * body);
        }
    }

    /**
     * The shell of the titan: heavy plates on shoulders, arms, back and chest of a body that really grows. They tear out of the
     * ground one after the other when it begins. The anchor's value is the size of the body, its phase counts the blows.
     */
    static final class Titan extends TrackedEffect {
        private static final int WAY = 9, APART = 2, PRINTS = 3;
        /** Where a plate sits on a body of ordinary size, how large it is and how far it tilts. The side is 0 for the middle. */
        private record Plate(Look look, V at, V size, double roll, double pitch, boolean arm) {}
        private static final List<Plate> PLATES = new ArrayList<>();
        static {
            for (int side = 1; side >= -1; side -= 2) {
                PLATES.add(new Plate(RAW, new V(side * .49, .92, .02), new V(.32, .46, .36), side * .1, 0, true));
                PLATES.add(new Plate(CARVED, new V(side * .5, .72, .02), new V(.38, .13, .42), side * .1, 0, true));
            }
            PLATES.add(new Plate(BRICK, new V(0, 1.14, -.27), new V(.72, .74, .2), 0, .06, false));
            PLATES.add(new Plate(TUFF, new V(0, 1.1, .2), new V(.6, .5, .13), 0, .05, false));
            for (int side = 1; side >= -1; side -= 2) {
                PLATES.add(new Plate(TUFF, new V(side * .46, 1.4, -.04), new V(.46, .3, .52), side * -.3, 0, false));
                PLATES.add(new Plate(CARVED, new V(side * .52, 1.55, -.04), new V(.36, .12, .58), side * -.3, 0, false));
                PLATES.add(new Plate(DRIP, new V(side * .68, 1.58, -.12), new V(.16, .42, .18), side * -.75, 0, false));
            }
            for (int i = -1; i <= 1; i++) PLATES.add(new Plate(i == 0 ? DRIP : RAW, new V(i * .22, 1.46 - Math.abs(i) * .1, -.46), new V(.19, i == 0 ? .66 : .48, .2), i * -.25, -.75, false));
            PLATES.add(new Plate(SEAM, new V(.05, 1.1, .235), new V(.07, .38, .08), -.4, .05, false));
        }
        /** A piece of ground a step has broken. */
        private record Print(V at, double turn, int born) {}
        private final Deque<Print> prints = new ArrayDeque<>();
        private double size = 1; private int blows, blown = -100, steps; private V step;
        Titan(Anchor anchor, int ticks) { super(anchor, ticks + 1, 1); }
        @Override public int sampleBudget() { return 90; }
        @Override protected void draw(int age, double closing, Canvas c) {
            // The pieces that fly off belong to another effect.
            if (closing > 0) return;
            size += (anchor.value - size) * .55;
            if (anchor.phase != blows) { blows = anchor.phase; blown = age; }
            double t = age - blown, lift = t > Slam.HIT + 7 ? 0 : -2.3 * smooth(span(t, 0, Slam.HIT - 2)) * (1 - in(span(t, Slam.HIT - 2, Slam.HIT))) - .7 * span(t, Slam.HIT - 1, Slam.HIT) * (1 - smooth(span(t, Slam.HIT, Slam.HIT + 7)));
            for (int i = 0; i < PLATES.size(); i++) {
                Plate plate = PLATES.get(i); int left = i * APART; double go = span(age, left, left + WAY);
                if (go <= 0) continue;
                V at = plate.at; Quat turn = Quat.axis(V.FORWARD, plate.roll).mul(Quat.axis(LEFT, plate.pitch));
                // The arms take turns in striking.
                if (plate.arm && lift != 0 && plate.at.x() > 0 == (blows % 2 == 0)) {
                    Quat swing = Quat.axis(LEFT, lift); V joint = new V(plate.at.x(), 1.36, 0);
                    at = joint.add(swing.rotate(at.sub(joint))); turn = swing.mul(turn);
                }
                at = at.mul(size);
                double grow = size;
                if (go < 1) {
                    V from = VfxMath.polar(2.1, i * 2.4, -.2); double way = in(go);
                    at = from.lerp(at, way).add(new V(0, .5 * swell(go), 0));
                    turn = turn.mul(Quat.axis(scatter(c.seed(), i), 3 * (1 - way))); grow *= .5 + .5 * out(go);
                }
                c.model(i, plate.look, at, plate.size.mul(grow * (age - left - WAY < 3 && go >= 1 ? 1.14 : 1)), turn);
                if (age == left + WAY) { c.soundAt(Layer.BODY, at, i % 2 == 0 ? "block.heavy_core.place" : "block.tuff_bricks.place", .6f, .5f + .02f * i); dust(c, at, "tuff", 3, .3); }
            }
            tread(age, c);
        }
        private void tread(int age, Canvas c) {
            Frame frame = Frame.facing(anchor.at(), anchor.direction() == null ? V.FORWARD : anchor.direction(), 0);
            V gone = step == null ? null : anchor.at().sub(step);
            if (gone == null || Math.hypot(gone.x(), gone.z()) > 1.5 && size > 1.1) {
                step = anchor.at();
                if (gone != null && Math.abs(gone.y()) < .3) {
                    prints.addFirst(new Print(step.add(frame.vector(new V(++steps % 2 == 0 ? .35 : -.35, 0, 0))), steps * 2.1, age));
                    if (prints.size() > PRINTS) prints.removeLast();
                    c.sound(Layer.DECORATION, "entity.ravager.step", .7f, .5f); dust(c, V.ZERO, "packed_mud", 4, .5);
                }
            }
            prints.removeIf(print -> age - print.born > 24);
            for (Print print : prints) {
                double t = age - print.born, wide = out(span(t, 0, 3)) * (1 - in(span(t, 12, 24))) * size;
                if (wide > .05) c.model(40 + (int) Math.round(print.turn / 2.1) % 6, PACKED, frame.local(print.at).add(new V(0, .02, 0)), new V(.5, .1, .7).mul(wide), Quat.axis(V.UP, print.turn).mul(Quat.axis(LEFT, .12)));
            }
        }
    }

    /** The ground breaks open around whoever becomes the titan: a first ring close by, then a larger one. */
    static final class Rise implements Effect {
        private static final int SECOND = 13;
        @Override public int duration() { return SECOND + 26; }
        @Override public int sampleBudget() { return 160; }
        @Override public void frame(int age, Canvas c) {
            upheaval(c, 0, 8, 1.9, 1.25, .3, age);
            upheaval(c, 10, 11, 3.4, 1.7, 1, age - SECOND);
            for (int i = 0; i < 5; i++) {
                double a = .5 + i * Math.PI * 2 / 5, far = out(span(age, 1 + i, 9 + i)) * (1 - in(span(age, SECOND + 10, SECOND + 24)));
                if (far < .05) continue;
                V knee = VfxMath.polar(1.6 * far, a + .2, .03), end = VfxMath.polar(3.6 * far, a, .03);
                c.beam(30 + i * 2, SEAM, VfxMath.polar(.7, a, .03), knee, .16 * far); c.beam(31 + i * 2, SEAM, knee, end, .1 * far);
            }
            if (age == 0) { dust(c, V.ZERO, "tuff", 20, 2); c.sound(Layer.WARNING, "entity.warden.emerge", .8f, .6f); c.sound(Layer.IMPACT, "item.mace.smash_ground", .9f, .5f); }
            if (age == SECOND) {
                burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .2, 0), 24, .26); dust(c, V.ZERO, "mud_bricks", 30, 3.4);
                c.sound(Layer.IMPACT, "entity.ravager.roar", 1f, .5f); c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", .8f, .6f);
            }
        }
    }

    /** A blow of the titan: a stone fist drops from above its shoulder, and a ring of ground jumps up around the spot. Forward is away from the titan. */
    static final class Slam implements Effect {
        static final int HIT = 4;
        private final double radius, hot, size; private final int side;
        Slam(double radius, double hot, double size, int side) { this.radius = radius; this.hot = hot; this.size = size; this.side = side; }
        /** One comes every half second, so each is quickly over: the caster has to see the enemy and what it is up to. */
        @Override public int duration() { return HIT + 11; }
        @Override public int sampleBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            double fall = in(span(age, 0, HIT)), gone = in(span(age, HIT + 1, HIT + 5)), big = .56 * size * out(span(age, -1, 2)) * (1 - gone);
            V top = new V(side * 1.1, 2 + 1.5 * size, -1.6), rest = new V(0, .3 - gone * .8, 0), fist = top.lerp(rest, fall);
            V back = top.sub(rest).add(new V(0, .8, 0)).unit(), face = back.cross(LEFT).unit();
            if (big > .04) {
                stand(c, 0, DEEP, fist, back, face, .72 * big, 1.9 * big, .72 * big);
                stand(c, 1, BRICK, fist.add(back.mul(.75 * big)), back, face, .95 * big, .8 * big, .95 * big);
                stand(c, 2, TUFF, fist.sub(back.mul(.45 * big)), back, face, 1.25 * big, .95 * big, 1.2 * big);
                for (int i = 0; i < 3; i++) stand(c, 3 + i, hot > .5 ? SEAM : i == 1 ? RAW : CARVED, fist.sub(back.mul(.62 * big)).add(LEFT.mul((i - 1) * .42 * big)), back, face, .36 * big, .5 * big, 1.4 * big);
            }
            upheaval(c, 10, 8, radius * .85, .42 + .25 * hot, .4 * side, (age - HIT) * 1.8);
            double open = out(span(age, HIT - 1, HIT + 2)) * (1 - in(span(age, HIT + 5, HIT + 11)));
            for (int i = 0; i < 4 && open > .05 && hot > .2; i++) c.beam(20 + i, SEAM, VfxMath.polar(.4, .5 + i * 1.6, .04), VfxMath.polar(radius * (.6 + .35 * noise(c.seed(), i)) * open, .7 + i * 1.6, .04), .13 * open);
            if (age == HIT) {
                dust(c, V.ZERO, "tuff", 14, radius * .8); burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .1, 0), 7, .13);
                c.sound(Layer.IMPACT, hot > .5 ? "item.mace.smash_ground_heavy" : "item.mace.smash_ground", .7f, .6f); c.sound(Layer.IMPACT, "block.deepslate.break", .8f, .5f);
            }
        }
    }

    /** The titan lands: two rings of ground run away from its feet. */
    static final class Quake implements Effect {
        private final double radius;
        Quake(double radius) { this.radius = radius; }
        @Override public int duration() { return 24; }
        @Override public int sampleBudget() { return 120; }
        @Override public void frame(int age, Canvas c) {
            upheaval(c, 0, 7, radius * .42, .7, 0, age + 1);
            upheaval(c, 10, 11, radius * .92, 1.05, .5, age - 3);
            if (age != 0) return;
            dust(c, V.ZERO, "packed_mud", 24, radius); burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .15, 0), 14, .2); wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 18, .4);
            c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1f, .5f); c.sound(Layer.IMPACT, "block.anvil.land", .3f, .5f);
        }
    }

    /** The shell bursts off the body. Its four largest pieces fly out, turn over and stand; there the combat raises the stones that stay. */
    static final class Shed implements Effect {
        static final int LAND = 8;
        static final double AWAY = 2.9;
        private final List<V> spots; private final double radius, size, share;
        /** The spots are places on this effect's own ground. */
        Shed(List<V> spots, double radius, double size, double share) { this.spots = List.copyOf(spots); this.radius = radius; this.size = size; this.share = share; }
        static V spot(int i) { return VfxMath.polar(AWAY, Math.PI / 4 + i * Math.PI / 2, 0); }
        @Override public int duration() { return LAND + 24; }
        @Override public int sampleBudget() { return 220; }
        @Override public int modelBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < spots.size() && age < LAND; i++) {
                V to = spots.get(i), out = new V(to.x(), 0, to.z()).unit(); double go = age / (double) LAND;
                V at = out.mul(.55 * size).add(new V(0, .55 * size, 0)).lerp(to, go).add(new V(0, 1.1 * swell(go), 0));
                solid(c.child(i, at, out), Kind.SHELL, c.seed() + i, V.ZERO, lean(V.FORWARD, -Math.PI * 2 * (1 - out(go))), .45 + .55 * go, 1);
            }
            for (int i = 0; i < 8; i++) {
                V way = VfxMath.polar(.16 + .1 * noise(c.seed(), i), i * 2.4, .2 + .1 * noise(c.seed(), i + 20)), at = VfxMath.polar(.6 * size, i * 2.4, size * (.5 + .9 * noise(c.seed(), i + 40))).add(way.mul(age)).sub(new V(0, .017 * age * age, 0));
                double lump = (.22 + .2 * noise(c.seed(), i + 60)) * (1 - in(span(age, 8, 20)));
                if (lump > .04 && at.y() > -.3) c.model(10 + i, ROCKS[i % 5], at, new V(lump, lump * .7, lump * 1.2), Quat.axis(scatter(c.seed(), i + 80), age * .35));
            }
            upheaval(c, 24, 9, radius * .5, 1.1 + .5 * share, .2, age - LAND + 1);
            upheaval(c, 34, 13, radius * .95, 1.5 + .9 * share, .6, age - LAND - 1);
            if (age == 0) { dust(c, new V(0, size, 0), "tuff", 30, size); burst(c, Layer.WARNING, ParticleKind.DUST_PLUME, new V(0, size, 0), 14, .18); c.sound(Layer.WARNING, "block.deepslate.break", 1f, .5f); c.sound(Layer.WARNING, "entity.iron_golem.damage", .9f, .5f); }
            if (age != LAND) return;
            c.shake(12);
            burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .2, 0), 26, .32); wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 28, .5); dust(c, V.ZERO, "mud_bricks", 36, radius);
            c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1f, .5f); c.sound(Layer.IMPACT, "block.anvil.land", .5f, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", (float) (.4 + .5 * share), .5f);
        }
    }
}
