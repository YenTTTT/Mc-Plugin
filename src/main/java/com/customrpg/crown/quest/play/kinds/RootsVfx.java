package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.Scope.Draw;
import com.customrpg.crown.quest.play.kinds.Roots.*;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Knots that beat, roots that grab, the rings of a tree and what grows out of them. */
final class RootsVfx {
    /** Ticks a hedge needs to come out of the ground, and the radius at which it withers. */
    static final int SPROUT = 18;
    static final double RIM = 10.8;
    private static final int LOBES = 6, ARMS = 6, SIDES = 14, THORNS = 26;
    private static final Look BARK = Look.block("oak_wood").shaded(), ROOT = Look.block("mangrove_roots").shaded(), WOOD = Look.block("stripped_spruce_wood").shaded(), ASHEN = Look.block("pale_oak_wood").shaded(),
            SAP = Look.block("ochre_froglight"), EMBER = Look.block("shroomlight"), AMBER = Look.block("orange_stained_glass"), MOSS = Look.block("moss_block").shaded(), INK = Look.block("black_concrete"), FLESH = Look.block("nether_wart_block").light(11), RIND = Look.block("crimson_hyphae").light(12), THORN = Look.block("pointed_dripstone").light(12), GRAIN = Look.block("stripped_oak_wood").light(9), LIT = Look.block("gold_block");
    private RootsVfx() {}

    /** A heart of wood: six lobes of bark around burning sap, held by roots that come out of the wall. */
    static Draw knot(Knot knot) {
        return (age, canvas) -> {
            boolean dead = knot.burst >= 0;
            double turned = age - knot.since, open = dead ? 1 : knot.open ? pop(span(turned, 0, 9)) : 1 - pop(span(turned, 0, 7)), fade = dead ? out(span(age - knot.burst, 0, 40)) : 0;
            double pulse = dead ? 0 : beat(turned, knot.open ? 14 : 24), size = 1.35 * (1 + .1 * pulse + .14 * open);
            arms(canvas, knot, age, fade, pulse);
            if (dead) return;
            for (int i = 0; i < LOBES; i++) {
                V side = around(V.ZERO, knot.out, 1, Math.PI * 2 * i / LOBES);
                double tilt = -.32 + 1.05 * open;
                V axis = knot.out.mul(Math.cos(tilt)).add(side.mul(Math.sin(tilt)));
                V foot = side.mul(.52 * size).sub(knot.out.mul(.62 * size));
                canvas.model(i, i % 2 == 0 ? RIND : FLESH, foot.add(axis.mul(.74 * size)), new V((i % 2 == 0 ? .84 : .74) * size, (i % 2 == 0 ? 1.5 : 1.34) * size, .3), orient(axis, side));
            }
            double heart = (.8 + .55 * open) * (1 + .16 * pulse);
            canvas.model(6, open > .3 ? SAP : EMBER, V.ZERO, heart * .72, Quat.axis(new V(.3, 1, .2), age * .03));
            canvas.model(7, AMBER, V.ZERO, heart, Quat.axis(new V(1, .4, .1), -age * .02));
            if (knot.open) {
                PlayVfx.arrow(canvas, 40, new V(0, 2.1, 0), 1.1, age);
                if (age % 8 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.FIREFLY), knot.out.mul(1.1).add(new V(jitter(1, age), jitter(2, age), jitter(3, age)).mul(.6)));
            }
        };
    }
    /** Two strokes, the second one weaker. */
    private static double beat(double age, int length) { double t = ((age % length) + length) % length; return Math.exp(-t * .45) + (t >= 5 ? .6 * Math.exp(-(t - 5) * .45) : 0); }
    private static void arms(Canvas canvas, Knot knot, int age, double fade, double pulse) {
        for (int i = 0; i < ARMS; i++) {
            V side = around(V.ZERO, knot.out, 1, Math.PI * 2 * (i + .5) / ARMS + .25 * jitter(5, i));
            double far = 1.7 + .9 * noise(6, i), thick = (.42 + .14 * noise(8, i)) * (1 - .45 * fade);
            V from = side.mul(.35).sub(knot.out.mul(.3)), elbow = side.mul(far * .62).sub(knot.out.mul(knot.reach * .4 - .28 * (1 - fade))), end = side.mul(far).sub(knot.out.mul(knot.reach));
            Look look = fade > .5 ? ASHEN : i % 2 == 0 ? RIND : BARK;
            canvas.beam(10 + i * 3, look, from, elbow, thick * (1 + .12 * pulse));
            canvas.beam(11 + i * 3, look, elbow, end, thick * .72);
            // What the heart pumps runs along the wood.
            double run = (age * .035 + i / (double) ARMS) % 1;
            if (fade == 0) canvas.model(12 + i * 3, EMBER, run < .5 ? from.lerp(elbow, run * 2) : elbow.lerp(end, run * 2 - 1), thick * 1.12 * (1 - .4 * run), Quat.axis(side, run * 3));
        }
    }

    /** Roots that break through the floor along a lane, hold on and sink again. */
    record Grab(int hit, double length) implements Effect {
        private static final int SPIKES = 11, HOLD = 26;
        @Override public int duration() { return hit + HOLD + 14; }
        @Override public double extent() { return 14; }
        @Override public void frame(int age, Canvas canvas) {
            // Something moves below the floor first.
            if (age < hit) {
                double run = length * out(span(age, 0, hit));
                for (int i = 0; i < 4; i++) canvas.model(40 + i, MOSS, new V(.3 * Math.sin(age * .5 + i), -.02 - .05 * i, Math.max(.3, run - i * .7)), new V(.7 - .1 * i, .3, .8), Quat.axis(V.UP, .5 * Math.sin(age * .3 + i)));
                if (age % 4 == 0) canvas.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "rooted_dirt"), new V(0, .3, run));
                return;
            }
            double gone = in(span(age, hit + HOLD, hit + HOLD + 12));
            for (int i = 0; i < SPIKES; i++) {
                double up = pop(span(age, hit - 1 + i * .3, hit + 4 + i * .3)) * (1 - gone), z = length * (i + .6) / SPIKES, side = (i % 2 == 0 ? -1 : 1) * (.32 + .3 * noise(3, i)), tall = 1.1 + .7 * noise(4, i);
                if (up < .03) continue;
                V foot = new V(side, -.15, z), knee = foot.add(new V(side * .5, tall * .62 * up, .12)), tip = knee.add(new V(-side * 1.35, tall * .5 * up, .3));
                canvas.beam(i * 2, i % 3 == 0 ? BARK : RIND, foot, knee, .3 * up);
                canvas.beam(i * 2 + 1, WOOD, knee, tip, .17 * up);
            }
            if (age == hit) { canvas.soundAt(Layer.IMPACT, new V(0, 0, length / 2), "block.mangrove_roots.break", 1, .6f); burst(canvas, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .2, length / 2), 10, .2); }
        }
    }
    /** Sap from a cut, or everything at once. */
    record Sap(boolean whole) implements Effect {
        @Override public int duration() { return whole ? 46 : 18; }
        @Override public void frame(int age, Canvas canvas) {
            debris(canvas, 0, SAP, whole ? 12 : 4, V.ZERO, whole ? .22 : .14, .3, age, whole ? .3 : .14);
            if (!whole) return;
            debris(canvas, 14, BARK, 10, V.ZERO, .26, .36, age, .55);
            blast(canvas, 26, 9, V.ZERO, 1.9, span(age, 0, 22), SAP, EMBER, AMBER);
            if (age == 0) { burst(canvas, Layer.IMPACT, ParticleKind.FIREFLY, V.ZERO, 14, .3); burst(canvas, Layer.IMPACT, ParticleKind.POOF, V.ZERO, 8, .12); }
        }
    }

    /** Rings of a tree on the floor. A year that has been counted turns to gold, starting where somebody stands. The last one is black. */
    static Draw years(int[] read, int from, int to) {
        return (age, canvas) -> {
            for (int ring = from; ring < to; ring++) {
                boolean black = ring == read.length - 1;
                double radius = Roots.YEARS[ring], since = read[ring] < 0 ? -1 : age - read[ring];
                year(canvas, (ring - from) * SIDES, radius, black, since, age);
            }
            if (to == read.length) pool(canvas, 2 * SIDES, age);
        };
    }
    private static void year(Canvas canvas, int slot, double radius, boolean black, double since, int age) {
        for (int i = 0; i < SIDES; i++) {
            double late = Math.min(i, SIDES - i) * 2.5, lit = since < 0 ? 0 : pop(span(since, late, late + 8)), breath = black ? .05 * Math.sin(age * .12 + i * .9) : 0;
            V from = grown(radius, i), along = grown(radius, i + 1).sub(from);
            canvas.model(slot + i, black ? INK : lit > .1 ? LIT : GRAIN, from.add(along.mul(.5)).add(new V(0, .04 + .05 * lit + breath, 0)), new V(black ? .55 : .2 + .08 * lit, black ? .16 : .06 + .05 * lit, along.length() + .06), Quat.look(along));
        }
    }
    /** All years bulge at the same places, as they do in a real trunk. */
    private static V grown(double radius, int corner) { return VfxMath.polar(radius * (1 + .045 * jitter(17, corner % SIDES)), Math.PI * 2 * corner / SIDES, 0); }
    /** The water in the middle has turned black, and something in it breathes. */
    static void pool(int age, Canvas canvas) { pool(canvas, 0, age); }
    private static void pool(Canvas canvas, int slot, int age) {
        for (int i = 0; i < 3; i++) {
            double t = (age * .008 + i / 3.0) % 1;
            for (int side = 0; side < 8; side++) canvas.model(slot + 2 + i * 8 + side, Look.sheet((int) (150 * swell(t)) << 24 | 0x6E5A2A), VfxMath.polar(.5 + 3.3 * t, Math.PI / 4 * side, .05 + i * .004), new V((.5 + 3.3 * t) * .84, .09, 1), flat(Math.PI / 4 * side));
        }
        for (int i = 0; i < 2; i++) canvas.model(slot + i, Look.sheet(0xE8060508), new V(0, .02 + .01 * i, 0), 7.2, flat(Math.PI / 4 * i));
    }

    /** A hedge that crawls outwards. Every piece is a root along the ground and a thorn that leans away from the middle. */
    record Thorns(Hedge hedge) implements Effect {
        @Override public int duration() { return SPROUT + (int) ((RIM - Roots.YEARS[Roots.YEARS.length - 1]) / hedge.pace()) + 8; }
        @Override public double extent() { return 14; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas canvas) {
            double radius = hedge.radius(age), up = pop(span(age, 2, SPROUT)) * (1 - in(span(radius, RIM - .5, RIM))), part = Math.PI * 2 / THORNS, wide = radius * part;
            if (up < .02) return;
            for (int i = 0; i < THORNS; i++) {
                double angle = part * i;
                if (hedge.gap(angle, radius)) continue;
                double wave = Math.sin(age * .25 + i * 1.9);
                V out = VfxMath.polar(1, angle, 0), at = out.mul(radius);
                canvas.model(i * 2, i % 2 == 0 ? RIND : ROOT, at.add(new V(0, .16 * up + .05 * wave, 0)), new V(wide * 1.12, .42 * up, .42), Quat.axis(V.UP, angle).mul(Quat.axis(V.FORWARD, .12 * wave)));
                double tall = (1.7 + .6 * noise(21, i)) * up;
                column(canvas, i * 2 + 1, THORN, at, new V(out.x() * .45 + .3 * jitter(22, i) * out.z(), 1, out.z() * .45 - .3 * jitter(22, i) * out.x()), tall, 1.5 * up, i);
            }
            if (age % 10 == 0) canvas.soundAt(Layer.BODY, V.ZERO, "block.roots.step", .8f, .6f);
        }
    }

    /** The black ring tears: slabs of wood stand up around the hole and light comes from below. */
    record Tear(int open) implements Effect {
        private static final int SLABS = 14;
        @Override public int duration() { return open + 60; }
        @Override public void frame(int age, Canvas canvas) {
            double shut = 1 - in(span(age, open + 34, open + 58)), shake = age < open ? .08 * Math.sin(age * 2.1) * span(age, 0, open) : 0;
            for (int i = 0; i < SLABS; i++) {
                double up = pop(span(age, open - 16 + i % 5 * 3, open + i % 5 * 3)) * shut, tall = 2.2 + 1.8 * noise(31, i);
                V out = VfxMath.polar(1, Math.PI * 2 * i / SLABS, 0), axis = out.mul(.55).add(V.UP);
                if (up > .02) canvas.model(i, i % 3 == 0 ? INK : i % 3 == 1 ? RIND : BARK, out.mul(3.9 + shake).sub(new V(0, .5, 0)).add(axis.unit().mul(tall * up / 2)), new V(1.05 + .3 * noise(32, i), tall * up, .3), orient(axis, out));
            }
            double glow = swell(span(age, open - 10, open + 40));
            for (int i = 0; i < 6; i++) column(canvas, SLABS + i, Look.sheet((int) (120 * glow) << 24 | 0xF0A03C), VfxMath.polar(1.2 + .3 * i % 2, i * Math.PI / 3, 0), V.UP, 3.4 * glow, 1.6, i * Math.PI / 3);
            if (age == open) { canvas.shake(14); burst(canvas, Layer.IMPACT, ParticleKind.POOF, new V(0, .4, 0), 16, .25); }
            debris(canvas, 22, BARK, 12, new V(0, .5, 0), .24, .5, age - open, .5);
        }
    }
    /** All rings rise, whole again but for the innermost, and sink into the dark one after the other. */
    record Whole() implements Effect {
        private static final int LAST = 96;
        @Override public int duration() { return LAST; }
        @Override public int modelBudget() { return 64; }
        @Override public double extent() { return 14; }
        @Override public void frame(int age, Canvas canvas) {
            for (int i = 0; i < 2; i++) canvas.model(4 * SIDES + i, Look.sheet(0xE8060508), new V(0, .02 + .01 * i, 0), 7.2 * (1 - in(span(age, 76, LAST - 2))) + .01, flat(Math.PI / 4 * i));
            for (int ring = 0; ring < 4; ring++) {
                double up = pop(span(age, ring * 7, 22 + ring * 7)), down = in(span(age, 56 + ring * 6, 76 + ring * 6)), radius = Roots.YEARS[ring] * (1 - .55 * down), height = up * (.6 + .55 * ring) - 2.6 * down;
                if (up <= 0 || down >= 1) continue;
                ring(canvas, ring * SIDES, LIT, new V(0, height, 0), new V(.08 * Math.sin(age * .06 + ring), 1, .08 * Math.cos(age * .05 + ring)), radius, SIDES, .2 * (1 - .6 * down), age * .012 * (ring % 2 == 0 ? 1 : -1));
            }
        }
    }
}
