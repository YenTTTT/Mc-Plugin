package com.customrpg.talents.series.dark;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Dark is cut, not poured: flat black cloth and paper, bright violet thread, and the tools of a tailor. */
final class DarkVfx {
    private DarkVfx() {}
    static final Look INK = Look.block("black_concrete"), STONE = Look.block("obsidian"), WEEP = Look.block("crying_obsidian"), SEAM = Look.block("purple_concrete"),
            THREAD = Look.block("amethyst_block"), HOT = Look.block("pearlescent_froglight"), NIGHT = Look.block("black_stained_glass");
    static final int VIOLET = 0xFF8F4BEA, PALE = 0xFFE9DBFF;
    private static final V LEFT = new V(1, 0, 0);

    /** 1 slot. One stitch: a short bright bar lying along a direction. */
    static void dash(Canvas c, int slot, Look look, V at, V along, double length, double width) {
        if (length > .02 && width > .004) c.model(slot, look, at, new V(width, width * .55, length), Quat.look(along));
    }
    /** No model may be longer than 24 blocks. A thread across half the map is drawn without its ends. */
    private static final double LONGEST = 23;
    /** 1 slot. A flat piece of cloth between two points, its broad side up. */
    static void strip(Canvas c, int slot, Look look, V from, V to, double width, double thick) {
        V along = to.sub(from); double length = along.length();
        if (length > .02 && width > .01) c.model(slot, look, from.lerp(to, .5), new V(width, thick, Math.min(LONGEST, length)), Quat.look(along));
    }
    /** 1 slot. A thread between two points, however far apart they are. */
    static void thread(Canvas c, int slot, Look look, V from, V to, double width) { strip(c, slot, look, from, to, width, width); }
    /** 1 slot. A slab that reaches from a to b along one direction and from in to out along the other. */
    private static void plate(Canvas c, int slot, Look look, V origin, V along, V across, double a, double b, double in, double out, double thick) {
        if (b - a > .01 && Math.abs(out - in) > .005) c.model(slot, look, origin.add(along.mul((a + b) / 2)).add(across.mul((in + out) / 2)), new V(Math.abs(out - in), b - a, thick), Quat.look(along.cross(across), along));
    }

    // ---- shears

    /** 25 slots. Two rigid halves that turn around one screw. They cut ahead; side spans the plane they open in. */
    private static void shears(Canvas c, int slot, V screw, V ahead, V side, double open, double size, boolean faint) {
        V face = ahead.cross(side).unit();
        for (int s = -1; s <= 1; s += 2) {
            int own = slot + (s < 0 ? 0 : 12);
            V along = VfxMath.rotate(ahead, face, s * open), out = VfxMath.rotate(side, face, s * open).mul(s), at = screw.add(face.mul(s * .045 * size));
            // The cutting edge is straight, the back of the blade tapers.
            plate(c, own, INK, at, along, out, -.1 * size, 1.4 * size, -.04 * size, .4 * size, .08 * size);
            plate(c, own + 1, INK, at, along, out, 1.35 * size, 2.6 * size, -.04 * size, .2 * size, .065 * size);
            plate(c, own + 2, HOT, at, along, out, .15 * size, 2.64 * size, -.09 * size, -.02 * size, .1 * size);
            if (!faint) plate(c, own + 3, SEAM, at, along, out, -.14 * size, 1.44 * size, .3 * size, .45 * size, .04 * size);
            V back = along.mul(-1), bow = at.add(back.mul(1.25 * size)).sub(out.mul(.2 * size));
            plate(c, own + 4, STONE, at, back, out, 0, .95 * size, -.14 * size, .06 * size, .1 * size);
            ring(c, own + 5, WEEP, bow, face, .4 * size, faint ? 4 : 5, .13 * size, 0);
        }
        c.model(slot + 24, HOT, screw, new V(.16, .16, .3).mul(size), Quat.look(face));
    }

    /** Shears as long as a man run along the ground and cut it open. The cut gapes, then it is sewn up again. */
    static final class Rend implements Effect {
        static final int WIND = 4;
        private static final double SPEED = 1.5;
        /** The steps of the way that are cut before a tick, and the ticks a way takes. */
        static int reach(int tick) { return (int) (tick * SPEED); }
        static int ticks(int steps) { return (int) Math.ceil(steps / SPEED); }
        private final List<V> way; private final int run; private final boolean faint;
        /** A faint one is cut by an echo. */
        Rend(List<V> way, boolean faint) { this.way = List.copyOf(way); run = ticks(way.size()); this.faint = faint; }
        @Override public int duration() { return WIND + run + 22; }
        @Override public double extent() { return way.size() + 6; }
        @Override public int modelBudget() { return 60; }
        private V at(double d) {
            if (d <= 0) return new V(0, 0, d);
            int i = Math.min((int) d, way.size() - 1);
            return (i == 0 ? V.ZERO : way.get(i - 1)).lerp(way.get(i), Math.min(1, d - i));
        }
        @Override public void frame(int age, Canvas c) {
            double cut = Math.clamp((age - WIND) * SPEED, 0, way.size());
            int end = WIND + run, half = WIND + run / 2;
            if (age < end + 8) {
                // Wide open at first; it snaps shut halfway and once more at the end.
                double gone = in(span(age, end + 3, end + 8)), up = out(span(age, 0, WIND)), gap = pop(span(age, 0, WIND));
                for (int snip : new int[]{half, end}) gap = Math.min(gap, age <= snip ? span(snip - age, 0, 2.2) : snip == end ? 0 : span(age - snip, 1, 4));
                // Steep enough to show both rings to whoever stands behind it.
                double size = (.3 + .22 * up + .5 * smooth(span(cut, 0, 5))) * (1 - gone);
                V ahead = VfxMath.rotate(new V(0, -.68, .73), V.FORWARD, .45), side = VfxMath.rotate(LEFT, V.FORWARD, .45), screw = at(Math.max(2.4, cut + .6)).add(new V(0, 1.5 * size - .5 * gone, -.6 * size));
                shears(c, 0, screw, ahead, side, .04 + .5 * gap, size, faint);
            }
            // The ground is cloth: a black gap whose two edges lift, until the needlework draws them together.
            int pieces = (way.size() + 2) / 3;
            for (int i = 0; i < pieces; i++) {
                double a = i * 3, b = Math.min(way.size(), a + 3), t = age - WIND - a / SPEED;
                if (t <= 0) continue;
                double gape = pop(span(t, 0, 5)) * (1 - smooth(span(t, 9 + i, 15 + i))), lift = (.35 + .75 * swell(span(t, 0, 12))) * Math.min(1, gape);
                if (gape < .03) continue;
                V from = at(a).add(new V((i % 2 == 0 ? 1 : -1) * .15, .04, 0)), to = at(Math.min(b, a + t * SPEED)).add(new V((i % 2 == 0 ? -1 : 1) * .15, .04, 0)), along = to.sub(from);
                if (along.length() < .1) continue;
                strip(c, 25 + i, INK, from, to, .84 * gape, .03);
                for (int s = -1; s <= 1; s += 2) if (!faint || s == (i % 2 == 0 ? 1 : -1)) {
                    V out = V.UP.cross(along).unit().mul(s), wing = out.mul(Math.cos(lift)).add(new V(0, Math.sin(lift), 0));
                    c.model((s < 0 ? 33 : 41) + i, SEAM, from.lerp(to, .5).add(out.mul(.4 * gape)).add(wing.mul(.15)), new V(.3 * Math.min(1, gape), .035, along.length() * 1.02), Quat.look(along, along.cross(wing).mul(-s)));
                }
            }
            for (int i = 0; i * 1.4 + .6 < way.size(); i += faint ? 2 : 1) {
                double at = i * 1.4 + .6, t = age - WIND - at / SPEED - 8, sewn = pop(span(t, 0, 3)) * (1 - in(span(age, duration() - 6, duration() - 1)));
                if (t <= 0 || sewn < .05) continue;
                dash(c, 48 + i, t < 3 ? HOT : THREAD, at(at).add(new V(0, .09, 0)), new V(1, 0, i % 2 == 0 ? .35 : -.35), (1.1 - .5 * span(t, 2, 8)) * sewn, .1);
            }
            if (age >= WIND && age <= end) {
                for (int s = -1; s <= 1; s += 2) c.point(Layer.OUTLINE, Paint.spark(new V(s * .6, 1, .2)), at(cut));
                c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "black_wool"), at(cut));
            }
            if (age == 0) { c.sound(Layer.WARNING, "item.trident.return", .5f, .7f); c.sound(Layer.BODY, "item.armor.equip_iron", .6f, .6f); }
            if (age == half - 1 || age == end - 1) c.soundAt(Layer.IMPACT, at(cut), "entity.sheep.shear", 1f, age == end - 1 ? .55f : .8f);
            if (age == end) { c.soundAt(Layer.IMPACT, at(cut), "block.wool.break", .9f, .5f); for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed(), i)), at(cut).add(new V(0, .5, .6))); }
            if (age == end + 6) c.soundAt(Layer.BODY, at(cut / 2), "ui.loom.select_pattern", .9f, .9f);
        }
    }

    // ---- needle and thread

    /** 7 slots. A needle whose tip is at a point: a slim point, a round shaft, and an eye with the thread through it. */
    static void needle(Canvas c, int slot, V tip, V direction, double length) {
        if (length < .05) return;
        V d = direction.unit(); Quat turn = Quat.look(d, Math.abs(d.y()) > .9 ? LEFT : V.UP), round = turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)); V side = turn.rotate(LEFT);
        double w = length * .052;
        c.model(slot, HOT, tip.sub(d.mul(length * .1)), new V(w * .42, w * .42, length * .2), round);
        c.model(slot + 1, HOT, tip.sub(d.mul(length * .27)), new V(w * .75, w * .75, length * .2), round);
        c.model(slot + 2, HOT, tip.sub(d.mul(length * .53)), new V(w, w, length * .36), round);
        for (int s = -1; s <= 1; s += 2) c.model(slot + (s < 0 ? 3 : 4), HOT, tip.sub(d.mul(length * .83)).add(side.mul(s * w * .95)), new V(w * .6, w * .8, length * .27), turn.mul(Quat.axis(V.UP, s * .07)));
        c.model(slot + 5, HOT, tip.sub(d.mul(length * .975)), new V(w * 2.1, w * .8, w * .8), turn);
        c.model(slot + 6, WEEP, tip.sub(d.mul(length * .86)), new V(w * 1.3, w * 1.7, w * 1.7), turn);
    }

    /** The needle flies from one enemy to the next. Its thread keeps the way it took, then is drawn tight. */
    static final class Needle extends TrackedEffect {
        /** The most ticks from one enemy to the next. */
        static final int LEG = 12;
        private static final int PARTS = 4;
        /** It leaves in a wide bow, to the left and to the right by turns, so that the thread lies in loops. */
        static V swing(V way, int turn, boolean first) {
            V side = new V(way.z(), 0, -way.x()).unit().mul(turn % 2 == 0 ? 1 : -1);
            return first ? side.mul(2.6).add(way.mul(.25)).add(new V(0, 1.3, 0)) : side.mul(1.5).add(new V(0, 2.9, 0));
        }
        private record Leg(List<V> points, int tied) {}
        private final List<Leg> legs = new ArrayList<>(); private List<V> path = new ArrayList<>(); private int seen; private V hole; private int pierced = -100;
        Needle(Anchor needle, int ticks) { super(needle, ticks, 6); }
        @Override public V direction() { return V.FORWARD; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 56; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V at = anchor.at();
            if (path.isEmpty() || path.getLast().sub(at).length() > .02) path.add(at);
            if (anchor.phase != seen) {
                seen = anchor.phase; pierced = age; hole = at;
                legs.add(new Leg(path, age)); path = new ArrayList<>(List.of(at));
                c.sound(Layer.IMPACT, "item.trident.hit", .45f, 1.7f); c.sound(Layer.BODY, "block.wool.hit", .9f, .7f);
            }
            V way = anchor.direction() == null ? V.FORWARD : anchor.direction();
            needle(c, 0, way.mul(.7), way, 2.3 * (.4 + .6 * out(span(age, 0, 4))) * (1 - closing));
            // Finished legs shrink from a wide loop to a tight line, sink to the ground and go.
            for (int i = 0; i < legs.size(); i++) {
                Leg leg = legs.get(i); int t = age - leg.tied;
                double tight = smooth(span(t, 2, 9)), thin = .075 * (1 - in(span(t, 12, 20)));
                if (thin < .006) continue;
                V before = null; V a = leg.points.getFirst(), b = leg.points.getLast();
                for (int j = 0; j <= PARTS; j++) {
                    double u = j / (double) PARTS;
                    V loop = sample(leg.points, u), line = a.lerp(b, u).sub(new V(0, Math.sin(Math.PI * u) * .25 + span(t, 8, 18) * Math.max(0, a.lerp(b, u).y() - Math.min(a.y(), b.y()) + .6), 0)), point = loop.lerp(line, tight).sub(at);
                    if (before != null) c.beam(10 + i * 8 + j, t < 4 ? HOT : THREAD, before, point, thin);
                    before = point;
                }
            }
            // The leg it is on.
            if (path.size() > 1 && closing == 0) {
                V before = null; V eye = way.mul(-1.28);
                for (int j = 0; j <= 6; j++) {
                    V point = sample(path, j / 6.0).sub(at).lerp(eye, j == 6 ? 1 : 0);
                    if (before != null) c.beam(46 + j, THREAD, before, point, .075);
                    before = point;
                }
            }
            // Where it went through, a stitch crosses another one.
            int t = age - pierced;
            if (hole != null && t < 9) for (int s = -1; s <= 1; s += 2)
                dash(c, s < 0 ? 7 : 8, HOT, hole.sub(at).add(new V(0, .1, 0)), new V(s * .7, 1, s * .2), 1.1 * pop(span(t, 0, 3)) * (1 - in(span(t, 4, 9))), .09);
            if (t == 0) for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed() + age, i)), V.ZERO);
            if (age > 3) c.point(Layer.BODY, Paint.dust(0xB07CFF, .7f), way.mul(-1.1));
            if (age == 0) { c.sound(Layer.IMPACT, "item.crossbow.shoot", .5f, 1.7f); c.sound(Layer.BODY, "ui.loom.select_pattern", .8f, .8f); }
        }
        private static V sample(List<V> points, double t) {
            double at = t * (points.size() - 1); int i = Math.min((int) at, Math.max(0, points.size() - 2));
            return points.size() == 1 ? points.getFirst() : points.get(i).lerp(points.get(i + 1), at - i);
        }
    }

    /** The thread goes tight, drags shadows and owners into one knot, and tears everything out of the ground. */
    static final class Tear implements Effect {
        static final int TIGHT = 3, RIP = 11;
        private static final int PETALS = 8;
        private final V base; private final List<Anchor> ends;
        Tear(V base, List<Anchor> ends) { this.base = base; this.ends = List.copyOf(ends.subList(0, Math.min(ends.size(), 10))); }
        @Override public int duration() { return RIP + 26; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            V knot = new V(0, .75, 0);
            double tight = out(span(age, 0, TIGHT)), gone = 1 - in(span(age, RIP, RIP + 7));
            for (int i = 0; i < ends.size(); i++) {
                V foot = ends.get(i).at().sub(base), chest = foot.add(new V(0, .9, 0));
                if (age < RIP) {
                    // Every shadow is pulled out long, like cloth held by one corner.
                    V low = foot.lerp(new V(0, foot.y(), 0), tight), mid = foot.lerp(low, .5);
                    strip(c, i * 3, INK, foot.add(new V(0, .05, 0)), mid.add(new V(0, .05, 0)), .75, .03); strip(c, i * 3 + 1, INK, mid.add(new V(0, .055, 0)), low.add(new V(0, .055, 0)), .38, .03);
                    double shiver = age >= TIGHT ? .05 * Math.sin(age * 2.5 + i) : .3 * (1 - tight);
                    thread(c, i * 3 + 2, age % 4 < 2 || age < TIGHT ? HOT : THREAD, chest, knot.add(new V(0, shiver, 0)), .06 + .03 * tight);
                } else if (gone > 0) {
                    // The loose ends whip back.
                    V end = chest.lerp(knot, gone * .9).add(new V(0, 1.2 * (1 - gone), 0)), bend = chest.lerp(end, .5).add(new V(0, .5 * Math.sin(age * 1.4), 0));
                    if (i < 6) { thread(c, i * 3, THREAD, chest, bend, .06 * gone); thread(c, i * 3 + 1, THREAD, bend, end, .045 * gone); }
                }
            }
            if (age < RIP) {
                double grow = in(span(age, TIGHT, RIP));
                c.model(30, WEEP, knot, .2 + .5 * grow, Quat.axis(new V(1, 1, .3), age * .5)); c.model(31, INK, knot, .24 + .52 * grow, Quat.axis(new V(.3, 1, 1), -age * .6));
                if (age == 0) { c.sound(Layer.IMPACT, "item.crossbow.loading_middle", 1f, .6f); c.sound(Layer.WARNING, "block.tripwire.click_on", .7f, .5f); }
                if (age % 3 == 0) c.sound(Layer.BODY, "item.crossbow.loading_start", .5f, .7f + age * .08f);
                return;
            }
            int t = age - RIP;
            // The ground tears like paper and peels back.
            double open = pop(span(t, 0, 5)), shut = smooth(span(t, 11, 23)), reach = (1.25 + .13 * Math.min(6, ends.size())) * (1 - .9 * shut);
            for (int i = 0; i < PETALS; i++) {
                double a = i * Math.PI * 2 / PETALS + .22 * jitter(c.seed(), i), size = reach * (.7 + .5 * noise(c.seed(), i + 20)) * open, late = span(t, i % 3, 5 + i % 3);
                if (size < .05) continue;
                // Up with the jerk, then they flop open and lie down, so that nobody stays hidden behind them.
                double flop = smooth(span(t, 5 + i % 3, 12 + i % 3)), steep = 1.3 * pop(late) - 1.12 * flop, tip = steep - .9 * smooth(span(t, 2, 8)) * (1 - flop) + .25 * flop;
                V out = VfxMath.polar(1, a, 0), root = out.mul(.5 * reach).add(new V(0, .04, 0));
                V elbow = root.add(out.mul(Math.cos(steep) * size)).add(new V(0, Math.sin(steep) * size, 0)), end = elbow.add(out.mul(Math.cos(tip) * size * .9)).add(new V(0, Math.sin(tip) * size * .9, 0));
                petal(c, 32 + i * 3, INK, root, elbow, out, .6 * size, .04); petal(c, 33 + i * 3, SEAM, root, elbow, out, .7 * size, .02);
                petal(c, 34 + i * 3, i % 2 == 0 ? INK : SEAM, elbow, end, out, .34 * size, .04);
            }
            for (int i = 0; i < 2; i++) c.model(30 + i, INK, new V(0, .04 + i * .006, 0), new V(reach * 1.15 * open, .03, reach * 1.15 * open), Quat.axis(V.UP, .4 + i * .78));
            // The knot bursts: thread ends fly out, scraps of cloth drift down.
            double far = out(span(t, 0, 5)), thin = .1 * (1 - in(span(t, 1, 7)));
            if (thin > .006) for (int i = 0; i < 7; i++) { V way = scatter(c.seed() + 5, i); way = new V(way.x(), Math.abs(way.y()) * .7 + .1, way.z()).unit(); c.beam(20 + i, HOT, knot.add(way.mul(.4 + 2.2 * far * far)), knot.add(way.mul(.6 + 2.9 * far)), thin); }
            else for (int i = 0; i < 7; i++) scrap(c, 20 + i, knot.add(scatter(c.seed() + 5, i).scale(new V(1.5, .5, 1.5))).add(new V(0, 1.2, 0)), t - 6 + i % 3, i);
            if (t == 0) {
                for (int i = 0; i < 24; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed(), i).add(new V(0, .5, 0))), knot);
                burst(c, Layer.BODY, ParticleKind.WITCH, knot, 12, 0);
                c.sound(Layer.IMPACT, "entity.sheep.shear", 1f, .5f); c.sound(Layer.IMPACT, "block.wool.break", 1f, .5f); c.sound(Layer.IMPACT, "entity.warden.sonic_boom", .3f, 1.7f);
            }
        }
        /** 1 slot. A piece of paper between two points that shows its broad side outward and up. */
        private static void petal(Canvas c, int slot, Look look, V from, V to, V out, double width, double thick) {
            V along = to.sub(from); double length = along.length();
            if (length > .02) c.model(slot, look, from.lerp(to, .5), new V(width, length, thick), orient(along, out.add(new V(0, .3, 0))));
        }
    }
    /** 1 slot. A scrap of cloth that sways down like a leaf and lies still before it is gone. */
    static void scrap(Canvas c, int slot, V from, double t, int seed) {
        if (t < 0) return;
        double y = Math.max(.06, from.y() - t * .11), still = y > .07 ? 1 : 0, size = .26 * (.7 + .6 * noise(seed, 3)) * (1 - in(span(t, 14, 20)));
        if (size < .02) return;
        double swing = Math.sin(t * .55 + seed * 1.9) * still;
        c.model(slot, seed % 3 == 0 ? SEAM : INK, new V(from.x() + swing * .22, y, from.z() + Math.cos(t * .4 + seed) * .15 * still), new V(size, .025, size * 1.3), Quat.axis(new V(.4, 0, 1), swing * .8).mul(Quat.axis(V.UP, seed + t * .1 * still)));
    }

    /** A patch is sewn over the place where the caster just stood, and it is full of pins. */
    static final class Pins implements Effect {
        static final int SPRING = 4;
        private static final int COUNT = 8;
        private final double radius;
        Pins(double radius) { this.radius = radius; }
        @Override public int duration() { return SPRING + 30; }
        private V spot(long seed, int i) { return i < 3 ? VfxMath.polar(radius * .34, i * 2.1 + .5 * noise(seed, i), 0) : VfxMath.polar(radius * (.78 + .14 * noise(seed, i)), i * Math.PI * .4 + .3 * jitter(seed, i), 0); }
        @Override public void frame(int age, Canvas c) {
            double sink = in(span(age, SPRING + 18, SPRING + 29)), laid = pop(span(age, 0, SPRING + 1)) * (1 - sink);
            for (int i = 0; i < COUNT; i++) {
                V spot = spot(c.seed(), i);
                double t = age - SPRING - noise(c.seed(), i + 30) * 2, up = pop(span(t, 0, 4)) * (1 - sink), tall = (1 + .6 * noise(c.seed(), i + 9)) * up, wobble = .12 * Math.sin(t * 1.6) * Math.max(0, 1 - t / 9);
                if (age < SPRING) { if (i % 2 == age % 2) c.point(Layer.WARNING, Paint.dust(0xB07CFF, 1f), spot.add(new V(0, .1, 0))); continue; }
                if (tall < .05) continue;
                V lean = new V(.6 * jitter(c.seed(), i + 50) + wobble, 1, .6 * jitter(c.seed(), i + 70)).unit();
                column(c, i * 2, HOT, spot, lean, tall, .05, .4);
                if (i > 2) c.model(i * 2 + 1, i % 3 == 0 ? HOT : WEEP, spot.add(lean.mul(tall)), .17, Quat.stand(lean).mul(Quat.axis(new V(1, 1, .4), .8)));
            }
            // Thread runs round the outer ones.
            for (int i = 0; i < 5 && age >= SPRING; i++) {
                double drawn = out(span(age, SPRING + 1 + i * .8, SPRING + 5 + i * .8)) * (1 - sink);
                V a = spot(c.seed(), 3 + i).add(new V(0, .45, 0)), b = spot(c.seed(), 3 + (i + 1) % 5).add(new V(0, .45, 0));
                if (drawn > .05) c.beam(24 + i, THREAD, a, a.lerp(b, drawn), .05 * (1 - sink));
            }
            if (laid > .03) {
                Quat turn = Quat.axis(V.UP, .5);
                c.model(32, INK, new V(0, .045, 0), new V(radius * 1.36 * laid, .03, radius * 1.36 * laid), turn); c.model(33, SEAM, new V(0, .03, 0), new V(radius * 1.5 * laid, .02, radius * 1.5 * laid), turn);
                for (int i = 0; i < 4; i++) {
                    V corner = turn.rotate(VfxMath.polar(1, i * Math.PI / 2 + Math.PI / 4, 0));
                    dash(c, 34 + i, age < SPRING + 4 ? HOT : THREAD, corner.mul(radius * .93 * laid).add(new V(0, .08, 0)), corner, .9 * pop(span(age, 2 + i * .5, 5 + i * .5)) * (1 - sink), .11);
                }
            }
            if (age == 0) c.sound(Layer.IMPACT, "entity.enderman.teleport", .5f, .6f);
            if (age == SPRING) { c.sound(Layer.IMPACT, "item.trident.hit_ground", .8f, 1.5f); c.sound(Layer.IMPACT, "entity.evoker_fangs.attack", .5f, 1.6f); }
        }
    }

    /** The caster steps out of the shadow: what covered them falls to the ground in strips. */
    static final class Shed implements Effect {
        @Override public int duration() { return 15; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 9; i++) {
                double a = i * Math.PI * 2 / 9, t = age - i % 3, fall = in(span(t, 1, 8)), gone = in(span(t, 8, 13));
                V out = VfxMath.polar(1, a, 0), foot = out.mul(1.15 + .5 * fall).add(new V(0, .04, 0)), top = foot.add(new V(0, 1.15 * (1 - fall), 0)).add(out.mul(.85 * fall));
                if (gone < 1) c.model(i, i % 3 == 0 ? SEAM : INK, foot.lerp(top, .5), new V(.42 * (1 - gone), Math.max(.05, top.sub(foot).length()), .03), orient(top.sub(foot), out));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.illusioner.mirror_move", .8f, .8f); c.sound(Layer.BODY, "item.armor.equip_leather", .8f, 1.2f); }
        }
    }

    // ---- cloth

    /** A piece of the night sky hung across the field: folds of dark cloth with a moon and stars sewn on. It gives way where somebody runs into it, and is drawn aside in the end. */
    static final class Veil extends TrackedEffect {
        static final int FALL = 8;
        /** Its height, and how far from it enemies are caught when it falls. */
        static final double TALL = 3.6, NEAR = 1.2;
        static final Look LIT = Look.panel(0x962B1866), DIM = Look.panel(0xB20A0520);
        private static final Look SHADE = Look.sheet(0x9006030F);
        private static final int MOON = 3;
        /** The middle is drawn up like the curtain of a stage as soon as it has struck, so that nobody loses sight of whom they fight: how wide, as a share of the cloth, and how far up. */
        private static final double STAGE = .34, DRAWN = .7;
        private final double half; private final int folds; private final boolean faint; private final List<Double> touches; private final List<Integer> touched = new ArrayList<>();
        /** Touches are places along the cloth, added by the combat side whenever somebody runs into it. A faint one, hung by an echo, has no moon. */
        Veil(Anchor anchor, double half, int ticks, List<Double> touches, boolean faint) { super(anchor, FALL + ticks + 1, 14); this.half = half; this.touches = touches; this.faint = faint; folds = half < 3 ? 4 : 6; }
        @Override public int modelBudget() { return 48; }
        private double bulge(double x, int age) {
            double sum = 0;
            for (int i = Math.max(0, touches.size() - 4); i < touches.size(); i++) { double t = age - touched.get(i); sum += Math.exp(-Math.pow(x - touches.get(i), 2) * .8) * Math.exp(-t * .16) * Math.cos(t * .45) * .9; }
            return sum;
        }
        /** How much of the cloth has come down at a place, measured from the middle; it falls there first. */
        private static double fallen(double u, int age) { double late = 2 + Math.abs(u) * 3; return Math.max(.03, in(span(age, late, late + FALL - 4))); }
        /** A crease of the cloth, at the rod or at the hem. Both halves are drawn to their own side. */
        private V crease(int i, int side, double aside, boolean hem, int age) {
            double u = i * 2.0 / folds - 1, x = side * (Math.abs(u) * half + (half - Math.abs(u) * half) * .84 * aside), deep = (i % 2 == 0 ? .27 : -.27) * (1 + .5 * aside);
            if (!hem) return new V(x, TALL, deep * .8);
            double fall = fallen(u, age), t = age - 3 - Math.abs(u) * 3 - FALL + 4, bounce = t > 0 ? Math.exp(-t * .2) * Math.cos(t * .7) : 0;
            // The top hangs still; the lower the cloth, the more it moves.
            return new V(x, TALL - (TALL - .06) * fall * (1 - .07 * Math.max(0, bounce)), deep * 1.25 + .13 * Math.sin(age * .12 + x * .9) + .55 * bounce * fall + bulge(x, age));
        }
        @Override protected void draw(int age, double closing, Canvas c) {
            // Rolled up: {@link Wrap} goes on with the same cloth.
            if (anchor.phase > 0) return;
            while (touched.size() < touches.size()) { touched.add(age); c.sound(Layer.BODY, "entity.phantom.flap", .6f, .7f); }
            double aside = smooth(closing), drawn = DRAWN * smooth(span(age, FALL, FALL + 5)), rod = out(span(age, 0, 3)) * (1 - in(span(closing, .6, 1)));
            int star = 20 + MOON;
            for (int i = 0; i < folds; i++) {
                int side = i * 2 < folds ? -1 : 1;
                V a = crease(i, side, aside, false, age), b = crease(i + 1, side, aside, false, age), lowA = crease(i, side, aside, true, age), lowB = crease(i + 1, side, aside, true, age);
                V top = a.lerp(b, .5), hem = lowA.lerp(lowB, .5), low = Math.abs((i + .5) * 2 / folds - 1) < STAGE ? hem.lerp(top, drawn) : hem, along = top.sub(low), across = b.sub(a).add(lowB.sub(lowA)).mul(.5);
                Quat turn = orient(along, across.cross(along));
                c.model(i, i % 2 == 0 ? LIT : DIM, top.lerp(low, .5), new V(across.length() * 1.05, along.length(), 1), turn);
                // Everything sewn on is there from the start, however small, so that it moves in step with its cloth.
                double down = fallen((i + .5) * 2 / folds - 1, age), shown = pop(span(down, .45, 1)) * (1 - in(span(aside, 0, .3))) + .04;
                if (i % 2 == 0) dash(c, 12 + i / 2, age < FALL + 6 ? HOT : THREAD, hem.add(new V(0, .16, 0)), across, across.length() * .6 * Math.min(1, .05 + down), .07);
                if (faint) continue;
                if (i == folds / 4) for (int j = 0; j < MOON; j++) {
                    // A thin moon, thickest in its middle.
                    double from = 1.7 + j * 1.05, to = from + 1.05;
                    V heart = top.lerp(low, .27), p = heart.add(turn.rotate(new V(Math.cos(from) * .36, Math.sin(from) * .36, 0))), q = heart.add(turn.rotate(new V(Math.cos(to) * .36, Math.sin(to) * .36, 0)));
                    c.model(20 + j, HOT, p.lerp(q, .5), new V((.03 + .15 * Math.sin(Math.PI * (j + .5) / MOON)) * shown, .38 * shown, .05), orient(q.sub(p), across.cross(along)));
                } else if (i % 2 == 1 || i > folds / 2) {
                    double twinkle = (.055 + .05 * Math.max(0, Math.sin(age * .21 + i * 2.4))) * (1 + .6 * (i % 3 == 0 ? 1 : 0)) * shown;
                    c.model(star++, HOT, top.lerp(low, .12 + .62 * noise(c.seed(), i)).add(across.mul(.3 * jitter(c.seed(), i + 9))), new V(twinkle, twinkle, .05), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
                }
            }
            c.model(34, STONE, new V(0, TALL + .08, 0), new V(half * 2 * rod + .3, .13, .13), Quat.IDENTITY);
            for (int s = -1; s <= 1; s += 2) {
                V end = new V(s * (half * rod + .25), TALL + .08, 0);
                c.model(s < 0 ? 35 : 36, WEEP, end, .34 * rod + .01, Quat.axis(new V(1, 0, 1), .78 + age * .02));
                c.beam(s < 0 ? 37 : 38, THREAD, end, end.add(new V(0, 4.5, 0)), .035 * rod);
            }
            // The ground grows dark first: this is where it will hit.
            double dark = out(span(age, 0, 5)) * (1 - in(span(closing, .3, 1)));
            if (dark > .02) c.model(39, SHADE, new V(0, .03, 0), new V(half * 2 * dark, NEAR * (age < FALL ? 2 : 2 - .8 * span(age, FALL, FALL + 6)), 1), flat(0));
            if (age == 0) c.sound(Layer.WARNING, "item.armor.equip_elytra", .9f, .5f);
            if (age == FALL) { c.sound(Layer.IMPACT, "block.wool.fall", 1f, .5f); c.sound(Layer.IMPACT, "entity.phantom.swoop", .5f, .6f); for (int i = 0; i < 16; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.SMOKE, new V(0, .1, i % 2 == 0 ? 1 : -1), .12), new V((i / 15.0 * 2 - 1) * half, .1, 0)); }
            if (closing > 0 && closing < .1) c.sound(Layer.BODY, "item.armor.equip_elytra", .7f, .9f);
        }
    }

    /** A folding screen of shadow that turns with the caster: high in the back, low in front, so that it hides nothing. It unfolds from behind, rings when it is struck, and breaks. */
    static final class Fold extends TrackedEffect {
        static final int PANELS = 8;
        static final double REACH = 1.45, TOP = 1.3;
        private int seen, struck = -100;
        Fold(Anchor anchor, int ticks) { super(anchor, ticks + 3, 3); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; struck = age; }
            double hit = Math.max(0, 1 - (age - struck) / 6.0);
            for (int i = 0; i < PANELS; i++) {
                // From the back to the front on both sides, one fold after the other.
                int rank = i < PANELS / 2 ? i : PANELS - 1 - i;
                double open = pop(span(age, rank * 1.2, rank * 1.2 + 5)), a = Math.PI + (i + .5) * Math.PI * 2 / PANELS, spin = age * .012;
                if (open < .03) continue;
                double in = REACH + (i % 2 == 0 ? -.13 : .13), out = REACH + (i % 2 == 0 ? .13 : -.13), half = Math.PI / PANELS;
                V from = VfxMath.polar(in + .25 * hit, a - half + spin, .12), to = VfxMath.polar(out + .25 * hit, a + half + spin, .12), mid = from.lerp(to, .5), along = to.sub(from);
                double tall = TOP * (.72 - .28 * Math.cos(a + spin)) * open * (1 - closing);
                Quat turn = Quat.look(along.cross(V.UP), V.UP);
                c.model(i, INK, mid.add(new V(0, tall / 2, 0)), new V(along.length(), tall, .05), turn);
                c.model(10 + i, hit > .3 ? HOT : SEAM, from.add(new V(0, tall / 2, 0)), new V(.055, tall + .08, .055), turn);
                if (i == 3 || i == 4) c.model(20 + i, hit > .3 ? HOT : THREAD, mid.add(new V(0, tall * .78, 0)), new V(along.length() * .62, .05, .07), turn.mul(Quat.axis(V.FORWARD, .5 * (i == 4 ? 1 : -1))));
            }
            if (hit == 1) { c.sound(Layer.IMPACT, "block.deepslate.break", .6f, 1.5f); c.sound(Layer.BODY, "block.tripwire.attach", .6f, 1.1f); }
            if (age == 0) { c.sound(Layer.IMPACT, "item.armor.equip_leather", 1f, .5f); c.sound(Layer.BODY, "item.book.page_turn", .9f, .6f); }
        }
    }
    /** The broken screen: its pieces rush along the thread from one enemy to the next. */
    static final class Shards implements Effect {
        static final int BREAK = 2;
        private static final int COUNT = 7;
        private final V base; private final List<Anchor> stops; private final int[] arrive;
        Shards(V base, List<Anchor> stops, int[] arrive) { this.base = base; this.stops = List.copyOf(stops); this.arrive = arrive.clone(); }
        @Override public int duration() { return arrive[arrive.length - 1] + 14; }
        @Override public double extent() { return 32; }
        private V stop(int i) { return i < 0 ? V.ZERO : stops.get(i).at().sub(base); }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < COUNT; i++) {
                double t = age - i * .45; int leg = 0;
                while (leg < arrive.length && t > arrive[leg]) leg++;
                double fly; V at, way;
                V off = VfxMath.polar(1, i * Math.PI * 2 / COUNT + age * .22, 0);
                if (leg >= arrive.length) {
                    // Past the last one they scatter and fall.
                    double late = t - arrive[arrive.length - 1]; way = stop(arrive.length - 1).sub(stop(arrive.length - 2)).unit().add(scatter(c.seed(), i).mul(.7)).unit();
                    at = stop(arrive.length - 1).add(way.mul(late * .35)).sub(new V(0, .02 * late * late, 0)); fly = 1 - in(span(late, 2, 11));
                } else {
                    double from = leg == 0 ? BREAK : arrive[leg - 1], u = span(t, from, arrive[leg]);
                    V a = stop(leg - 1), b = stop(leg); way = b.sub(a);
                    V start = leg == 0 ? VfxMath.polar(Fold.REACH, i * Math.PI * 2 / COUNT, -.4) : a;
                    at = start.lerp(b, u).add(off.mul(.35 * swell(u))).add(new V(0, .35 * swell(u), 0)); fly = 1;
                    if (leg == 0 && u == 0) at = start.mul(1 + .12 * age);
                }
                if (fly < .03) continue;
                Quat turn = Quat.look(way, off).mul(Quat.axis(V.FORWARD, age * .7 + i));
                // A long kite with a bright edge.
                c.model(i * 2, INK, at, new V(.3, .05, .62).mul(fly), turn.mul(Quat.axis(V.UP, Math.PI / 4 * (i % 2 == 0 ? 1 : .6)))); c.model(i * 2 + 1, i % 3 == 0 ? HOT : THREAD, at, new V(.36, .025, .7).mul(fly), turn.mul(Quat.axis(V.UP, Math.PI / 4 * (i % 2 == 0 ? 1 : .6))));
            }
            for (int i = 0; i < stops.size() && i < 9; i++) {
                int t = age - arrive[i];
                double drawn = span(age, i == 0 ? BREAK : arrive[i - 1], arrive[i]), thin = .05 * (1 - in(span(t, 2, 8)));
                if (drawn > 0 && thin > .005) thread(c, 20 + i, THREAD, stop(i - 1), stop(i - 1).lerp(stop(i), drawn), thin);
                if (t < 0 || t > 6) continue;
                double open = 1.3 * out(span(t, 0, 2)) * (1 - in(span(t, 2, 6)));
                if (i < 8) for (int s = -1; s <= 1; s += 2) dash(c, 30 + i * 2 + (s < 0 ? 0 : 1), HOT, stop(i), new V(1, s * .8, .2), open * (s < 0 ? 1 : .7), .06);
                if (t == 0) { c.soundAt(Layer.IMPACT, stop(i), "block.amethyst_block.break", .7f, .7f + .08f * i); for (int j = 0; j < 8; j++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed() + i, j)), stop(i)); }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.glass.break", .8f, .5f); c.sound(Layer.IMPACT, "block.deepslate.break", .8f, .7f); }
        }
    }
}
