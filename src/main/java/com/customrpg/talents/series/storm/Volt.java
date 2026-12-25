package com.customrpg.talents.series.storm;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * How this branch draws: lightning, the two signs and burnt ground.
 *
 * A bolt is a crooked channel with side branches. It strikes twice: a white-hot core with fins of its colour, then two
 * thin strands, white-hot once more on a different way, and at last a thread that breaks into pieces and dies.
 *
 * The client slides a model from one pose to the next, which would turn lightning into a rubber band. A new shape
 * therefore always goes into other slots than the one before it: it appears at once and the old one is gone.
 */
final class Volt {
    private Volt() {}
    static final Look WHITE = Look.block("snow_block"), COPPER = Look.block("waxed_copper_block"), GREEN = Look.block("waxed_oxidized_copper"), DARK = Look.block("polished_deepslate"), IRON = Look.block("iron_block"), SOOT = Look.block("black_concrete_powder");

    /** What a bolt looks like some ticks after it struck. Gone is the share of it that has already broken off. */
    record Beat(int shape, boolean hot, double width, double gone) {}
    static Beat beat(int t, int life) {
        return t < 2 ? new Beat(0, true, 1, 0) : t < 4 ? new Beat(0, false, .62, 0) : t < 6 ? new Beat(1, true, .8, 0)
                : new Beat(1, false, .6 * (1 - .7 * span(t, 6, life)), .9 * span(t, 7, life));
    }

    /**
     * Corners of a bolt: uneven steps that swing from side to side, now and then twice to the same one, over one slow
     * bend. Swing is how far a corner leaves the line, as a share of a step; lift raises the middle.
     */
    static List<V> path(V from, V to, int steps, double swing, double lift, long seed) {
        V way = to.sub(from), along = way.unit();
        double far = way.length(), step = far / steps, hand = noise(seed, 90) < .5 ? 1 : -1;
        V side = Math.abs(along.y()) > .9 ? new V(1, 0, 0) : V.UP.cross(along).unit(), other = along.cross(side);
        // Slanted, so the corners show from the side, from behind and from above.
        double lean = (noise(seed, 91) < .5 ? 1 : 3) * Math.PI / 4 + .4 * jitter(seed, 92), bend = .07 * far * jitter(seed, 93), sway = .07 * far * jitter(seed, 94);
        List<V> points = new ArrayList<>(List.of(from));
        for (int i = 1; i < steps; i++) {
            double t = (i + .3 * jitter(seed, i)) / steps, slow = Math.sin(Math.PI * t);
            if (i == 1 || noise(seed, i + 20) > .2) hand = -hand;
            double r = hand * swing * step * (.4 + .9 * noise(seed, i + 40)), a = lean + .7 * jitter(seed, i + 60);
            points.add(from.add(way.mul(t)).add(side.mul(Math.cos(a) * r + bend * slow)).add(other.mul(Math.sin(a) * r + sway * slow)).add(new V(0, lift * 4 * t * (1 - t), 0)));
        }
        points.add(to);
        return points;
    }
    /**
     * Slots: twice the steps. The first half of the way has the colour of one sign and the second half that of the other.
     * Reach is how much of the way exists yet. A rich bolt has fins while it is hot and a second strand while it is not.
     */
    static void bolt(Canvas c, int slot, List<V> way, double reach, double width, double taper, Pole start, Pole end, Beat beat, boolean rich, long seed) {
        int steps = way.size() - 1;
        for (int i = 0; i < steps * reach - 1e-6; i++) {
            if (noise(seed, i + 300) < beat.gone) continue;
            Pole pole = i * 2 < steps ? start : end;
            V a = way.get(i), b = way.get(i + 1), middle = a.lerp(b, .5), run = b.sub(a);
            double w = width * beat.width * (1 - taper * i / steps) * (.8 + .4 * noise(seed, i + 320));
            if (w < .008 || run.length() < .02) continue;
            Quat turn = Quat.look(run);
            c.model(slot + i, beat.hot ? WHITE : beat.gone > .4 ? pole.dim : pole.bright, middle, new V(w, w, run.length() + w * .7), turn);
            // The fin stands on its edge, so white and colour show from every side.
            if (rich && beat.hot) c.model(slot + steps + i, pole.bright, middle, new V(w * 2.1, w * .6, run.length() + w), turn.mul(Quat.axis(V.FORWARD, i % 2 == 0 ? .8 : -.8)));
            else if (rich && beat.gone == 0) c.beam(slot + steps + i, pole.bright, astray(a, i, step(way), seed), astray(b, i + 1, i + 1 == steps ? 0 : step(way), seed), w * .55);
        }
    }
    private static double step(List<V> way) { return way.getLast().sub(way.getFirst()).length() / (way.size() - 1); }
    /** A corner of the second strand: the same way, but every bend goes a little wrong. */
    private static V astray(V corner, int i, double step, long seed) { return i == 0 || step == 0 ? corner : corner.add(scatter(seed, i + 340).mul(step * .5)); }
    /** 3 slots. A side branch: where the bolt turns away, part of it runs on and thins out. Corner is at least 1. */
    static void fork(Canvas c, int slot, List<V> way, int corner, double length, double width, Look look, long seed) {
        V at = way.get(corner), run = at.sub(way.get(corner - 1)).unit();
        for (int i = 0; i < 3; i++) {
            V next = at.add(run.add(scatter(seed, corner * 7 + i).mul(.75)).unit().mul(length * (.45 - .12 * i)));
            c.beam(slot + i, look, at, next, width * (.62 - .2 * i));
            at = next;
        }
    }
    /** One slot per piece. A bolt bent round the origin: a wave front, or a closed ring with 360 degrees. */
    static void bow(Canvas c, int slot, double radius, double degrees, int pieces, double y, double swing, double width, Look look, double gone, long seed) {
        double half = Math.toRadians(degrees) / 2, step = half * 2 / pieces;
        V before = bowed(radius, -half, 0, 0, y, swing, seed, degrees >= 360);
        for (int i = 1; i <= pieces; i++) {
            boolean last = i == pieces;
            V next = bowed(radius, -half + step * (i + (last ? 0 : .3 * jitter(seed, i))), i, last ? pieces : 0, y, swing, seed, degrees >= 360);
            double across = degrees >= 360 ? 1 : .45 + .55 * Math.sin(Math.PI * (i - .5) / pieces);
            if (noise(seed, i + 300) >= gone) c.beam(slot + i - 1, look, before, next.add(next.sub(before).mul(.04)), width * across);
            before = next;
        }
    }
    private static V bowed(double radius, double angle, int i, int end, double y, double swing, long seed, boolean closed) {
        int corner = end > 0 && closed ? 0 : i;
        double hand = corner % 2 == 0 ? 1 : -1;
        return VfxMath.polar(radius + .5 * swing * jitter(seed, corner + 50), angle, Math.max(.06, y + hand * swing * (.35 + .65 * noise(seed, corner + 70))));
    }
    /** Slots: rays. Where a current enters a body: spikes fly out and thin away. Progress runs from 0 to 1. */
    static void star(Canvas c, int slot, V at, double size, int rays, double progress, Look ray, long seed) {
        if (progress >= 1) return;
        double turn = noise(seed, 1) * Math.PI;
        for (int i = 0; i < rays; i++) {
            // Opposite rays share a line, so the first frames read as a star and not as loose sticks.
            V way = scatter(seed + i / 2, 4).lerp(VfxMath.polar(1, turn + i / 2 * 2.1, .6), .4).unit().mul(i % 2 == 0 ? 1 : -1);
            double near = size * out(span(progress, .15, 1)), far = size * (i / 2 % 2 == 0 ? 1.45 : 1) * (.45 + .55 * out(span(progress, 0, .35)));
            if (far > near) c.beam(slot + i, progress < .3 ? WHITE : ray, at.add(way.mul(near)), at.add(way.mul(far)), size * .15 * (1 - progress));
        }
    }
    /** 4 slots. A small current that climbs a body. Progress runs from 0 to 1. */
    static void crawl(Canvas c, int slot, V feet, double height, double width, double progress, Look look, long seed) {
        if (progress >= 1) return;
        double a = noise(seed, 1) * Math.PI * 2, low = height * (.05 + .35 * noise(seed, 2)), step = height * .17;
        V before = feet.add(flat(width, a)).add(new V(0, low, 0));
        for (int i = 0; i < 4; i++) {
            a += (i % 2 == 0 ? 1 : -.35) * (.6 + .6 * noise(seed, i + 5));
            V next = feet.add(flat(width, a)).add(new V(0, low + step * (i + 1), 0));
            c.beam(slot + i, look, before, next, .07 * (1 - progress) + .01);
            before = next;
        }
    }
    /** Slots: arms * 3. The branching mark lightning burns into the ground: white, then in its colour, then soot that thins away. */
    static void scar(Canvas c, int slot, V at, double radius, int arms, double width, int t, int life, Pole pole, long seed) {
        double size = radius * out(span(t, 0, 3)), thin = width * (1 - in(span(t, life * .6, life)));
        if (thin < .008 || size < .05 || t >= life) return;
        Look look = t < 2 ? WHITE : t < life * .35 ? pole.bright : t < life * .6 ? pole.dim : SOOT;
        for (int i = 0; i < arms; i++) {
            double a = (i + .35 * jitter(seed, i) + noise(seed, 60)) * Math.PI * 2 / arms, reach = size * (.65 + .35 * noise(seed, i + 10)), bend = .55 * jitter(seed, i + 20);
            V base = new V(at.x(), at.y() + .03, at.z()), knee = base.add(flat(reach * .5, a)), tip = knee.add(flat(reach * .55, a + bend)), twig = knee.add(flat(reach * .4, a - bend - .5 * Math.signum(bend)));
            c.beam(slot + i * 3, look, base, knee, thin);
            c.beam(slot + i * 3 + 1, look, knee, tip, thin * .65);
            c.beam(slot + i * 3 + 2, look, knee, twig, thin * .45);
        }
    }
    private static V flat(double radius, double angle) { return VfxMath.polar(radius, angle, 0); }

    /** 2 slots, a minus needs only the first. A sign of bars in the plane that the rotation turns to local +z. */
    static void sign(Canvas c, int slot, V at, Pole pole, double size, Quat turn, Look look) {
        if (size < .02) return;
        double bar = size * .28;
        c.model(slot, look, at, new V(size, bar, bar), turn);
        if (pole == Pole.PLUS) c.model(slot + 1, look, at, new V(bar * 1.02, size, bar * 1.02), turn);
    }
    /** 2 slots. The same sign for every side: seen from the edge a plate is a minus, and a rod through it makes a plus. */
    static void plate(Canvas c, int slot, V at, Pole pole, double size, Quat turn, Look look) {
        if (size < .02) return;
        c.model(slot, look, at, new V(size, size * .24, size), turn);
        if (pole == Pole.PLUS) c.model(slot + 1, look, at, new V(size * .25, size * 1.02, size * .25), turn);
    }
}
