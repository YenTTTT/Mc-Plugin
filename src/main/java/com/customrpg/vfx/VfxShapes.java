package com.customrpg.vfx;

import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

/**
 * Ready-made motion curves and solid shapes. Every shape occupies a run of model slots starting at the one it
 * is given; its comment says how many. Positions are local: +x the caster's left, +y up, +z forward.
 */
public final class VfxShapes {
    private VfxShapes() {}

    // ---- timing: all take and return 0..1

    /** Progress of age between two ticks. */
    public static double span(double age, double from, double to) { return to <= from ? age >= to ? 1 : 0 : Math.clamp((age - from) / (to - from), 0, 1); }
    /** Starts slowly, ends fast: wind-ups, falling things. */
    public static double in(double t) { return t * t; }
    /** Starts fast, settles: launches, shockwaves, blades that stop dead. */
    public static double out(double t) { double q = 1 - t; return 1 - q * q * q; }
    public static double smooth(double t) { return t * t * (3 - 2 * t); }
    /** Overshoots by a tenth and settles: things that snap into being. */
    public static double pop(double t) { double q = t - 1; return 1 + 2.70158 * q * q * q + 1.70158 * q * q; }
    /** Up and down again. */
    public static double swell(double t) { return Math.sin(Math.PI * Math.clamp(t, 0, 1)); }
    /** Grows over the first ticks, holds, and shrinks to nothing at the end. */
    public static double envelope(double age, double grow, double end, double shrink) { return Math.min(out(span(age, 0, grow)), 1 - in(span(age, end - shrink, end))); }

    // ---- stable randomness: the same seed and index always give the same number, so shapes do not flicker

    /** 0..1 */
    public static double noise(long seed, int index) {
        long z = seed + 0x9E3779B97F4A7C15L * (index + 1);
        z = (z ^ z >>> 30) * 0xBF58476D1CE4E5B9L; z = (z ^ z >>> 27) * 0x94D049BB133111EBL;
        return ((z ^ z >>> 31) >>> 11) * 0x1.0p-53;
    }
    /** -1..1 */
    public static double jitter(long seed, int index) { return noise(seed, index) * 2 - 1; }
    /** An even direction on the sphere. */
    public static V scatter(long seed, int index) {
        double y = jitter(seed, index * 2), a = noise(seed, index * 2 + 1) * Math.PI * 2, r = Math.sqrt(1 - y * y);
        return new V(Math.cos(a) * r, y, Math.sin(a) * r);
    }

    // ---- orientation

    /** Local +Y along the axis and local +Z as close to the face direction as possible. */
    public static Quat orient(V axis, V face) {
        V up = axis.unit(), flat = face.sub(up.mul(face.dot(up)));
        if (flat.length() < 1e-5) { V other = Math.abs(up.y()) > .9 ? V.FORWARD : V.UP; flat = other.sub(up.mul(other.dot(up))); }
        return Quat.look(flat, up);
    }
    /** Lies on the ground, seen from above, turned by an angle. */
    public static Quat flat(double angle) { return Quat.axis(V.UP, angle).mul(Quat.look(V.UP, V.FORWARD)); }
    /** Two directions that span the plane across an axis. */
    private static V[] plane(V normal) { Quat q = Quat.stand(normal); return new V[]{q.rotate(V.FORWARD), q.rotate(new V(1, 0, 0))}; }
    public static V around(V center, V normal, double radius, double angle) {
        V[] axes = plane(normal);
        return center.add(axes[0].mul(Math.cos(angle) * radius)).add(axes[1].mul(Math.sin(angle) * radius));
    }

    // ---- solids

    /** 1 slot. A box standing on a point. */
    public static void column(Canvas canvas, int slot, Look look, V base, V direction, double length, double width, double spin) {
        if (length < .01 || width < .005) return;
        V axis = direction.unit();
        canvas.model(slot, look, base.add(axis.mul(length / 2)), new V(width, length, width), Quat.stand(axis).mul(Quat.axis(V.UP, spin)));
    }
    /** 2 slots. Two crossed prisms, the inner one longer: reads as a faceted crystal. */
    public static void crystal(Canvas canvas, int slot, Look look, V base, V direction, double length, double width, double spin) {
        column(canvas, slot, look, base, direction, length * .8, width, spin);
        column(canvas, slot + 1, look, base, direction, length, width * .62, spin + Math.PI / 4);
    }
    /** 3 slots. Tapers to a point: thorns, fangs, stone spears. */
    public static void spike(Canvas canvas, int slot, Look look, V base, V direction, double length, double width) {
        column(canvas, slot, look, base, direction, length * .5, width, 0);
        column(canvas, slot + 1, look, base, direction, length * .8, width * .62, .5);
        column(canvas, slot + 2, look, base, direction, length, width * .3, 1);
    }
    /** One slot per side. A closed ring of beams around an axis. */
    public static void ring(Canvas canvas, int slot, Look look, V center, V normal, double radius, int sides, double width, double angle) {
        V previous = around(center, normal, radius, angle);
        for (int i = 0; i < sides; i++) {
            V next = around(center, normal, radius, angle + Math.PI * 2 * (i + 1) / sides);
            canvas.beam(slot + i, look, previous, next, width);
            previous = next;
        }
    }
    /** One slot per segment. A blade-like arc around the normal, centred on a direction, thickest in its middle. */
    public static void crescent(Canvas canvas, int slot, Look look, V center, V normal, V toward, double radius, double degrees, int segments, double width) {
        V axis = normal.unit(), first = toward.sub(axis.mul(toward.dot(axis))).unit();
        double half = Math.toRadians(degrees) / 2;
        for (int i = 0; i < segments; i++) {
            double a = -half + half * 2 * i / segments, b = -half + half * 2 * (i + 1) / segments, across = Math.sin(Math.PI * (i + .5) / segments);
            V from = center.add(VfxMath.rotate(first, axis, a).mul(radius)), to = center.add(VfxMath.rotate(first, axis, b).mul(radius)), along = to.sub(from);
            if (along.length() < 1e-4) continue;
            // Wide across the cut, thin along its normal.
            canvas.model(slot + i, look, from.lerp(to, .5), new V(width * across + .02, .04, along.length() * 1.08), Quat.look(along, axis));
        }
    }
    /** One slot per step between points. Lightning, threads and cracks; get the points from VfxMath.jagged. */
    public static void path(Canvas canvas, int slot, Look look, List<V> points, double width) {
        for (int i = 1; i < points.size(); i++) canvas.beam(slot + i - 1, look, points.get(i - 1), points.get(i), width);
    }
    /** One slot per link. A hanging chain. */
    public static void chain(Canvas canvas, int slot, V from, V to, int links, double sag, double size) {
        Look look = Look.block("iron_chain[axis=y]");
        for (int i = 0; i < links; i++) {
            V a = hang(from, to, sag, i / (double) links), b = hang(from, to, sag, (i + 1) / (double) links), along = b.sub(a);
            if (along.length() < 1e-4) continue;
            canvas.model(slot + i, look, a.lerp(b, .5), new V(size, along.length() * 1.05, size), Quat.stand(along).mul(Quat.axis(V.UP, i % 2 * Math.PI / 2)));
        }
    }
    private static V hang(V from, V to, double sag, double t) { return from.lerp(to, t).sub(new V(0, Math.sin(Math.PI * t) * sag, 0)); }

    /** The materials of a sword made of blocks. */
    public record Blade(Look blade, Look edge, Look guard, Look grip) {
        public static Blade of(String blade, String edge, String guard, String grip) { return new Blade(Look.block(blade), Look.block(edge), Look.block(guard), Look.block(grip)); }
    }
    /** 5 slots. A real blade with tip, guard, grip and pommel. Grip is where a hand would hold it; face is the flat side's normal. */
    public static void sword(Canvas canvas, int slot, Blade blade, V grip, V direction, V face, double length) {
        if (length < .05) return;
        Quat turn = orient(direction, face);
        double w = length * .11, thin = length * .03, handle = length * .24;
        V axis = direction.unit();
        canvas.model(slot, blade.blade, grip.add(axis.mul(handle / 2 + (length - handle) / 2)), new V(w, length - handle, thin), turn);
        canvas.model(slot + 1, blade.edge, grip.add(axis.mul(length - handle / 2)), new V(w * .7071, w * .7071, thin * .98), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
        canvas.model(slot + 2, blade.guard, grip.add(axis.mul(handle / 2)), new V(w * 3.2, w * .55, thin * 2.2), turn);
        canvas.model(slot + 3, blade.grip, grip, new V(w * .42, handle, w * .42), turn);
        canvas.model(slot + 4, blade.guard, grip.sub(axis.mul(handle / 2)), new V(w * .7, w * .7, w * .7), turn.mul(Quat.axis(V.UP, Math.PI / 4)));
    }
    /** 1 slot. A tool or weapon item whose blade points along the direction, with its flat side toward the face direction. */
    public static void tool(Canvas canvas, int slot, String item, V center, V direction, V face, double size) {
        canvas.model(slot, Look.item(item), center, size, orient(direction, face).mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }
    /** One slot per letter. Enchanting-table letters on the ground in a circle, their tops pointing outward. */
    public static void runes(Canvas canvas, int slot, String letters, int argb, V center, double radius, double angle, double height) {
        for (int i = 0; i < letters.length(); i++) {
            V out = VfxMath.polar(1, angle + Math.PI * 2 * i / letters.length(), 0);
            canvas.model(slot + i, Look.rune(letters.substring(i, i + 1), argb), center.add(out.mul(radius)), height, Quat.look(V.UP, out));
        }
    }
    /** 1 slot. A translucent square on the ground; two of them at 45 degrees read as an eight-pointed mark. */
    public static void mark(Canvas canvas, int slot, int argb, V center, double size, double angle) {
        canvas.model(slot, Look.sheet(argb), center, size, flat(angle));
    }
    /**
     * One slot per lump. An explosion as tumbling lumps that fly out of the middle, cool from the first look to
     * the last and shrink to nothing. Progress runs from 0 to 1; size is about the radius it reaches.
     */
    public static void blast(Canvas canvas, int slot, int lumps, V center, double size, double progress, Look... cooling) {
        if (progress < 0 || progress >= 1) return;
        long seed = canvas.seed() ^ slot * 77L;
        for (int i = 0; i < lumps; i++) {
            // The first lump is the heart of it; the others start a little later and reach further.
            double late = i == 0 ? 0 : .12 * noise(seed, i + 40), t = span(progress, late, .75 + .25 * noise(seed, i + 80));
            double lump = size * (i == 0 ? .95 : .4 + .38 * noise(seed, i)) * (.35 + .65 * out(span(t, 0, .3))) * (1 - in(span(t, .3, 1)));
            if (lump < .02) continue;
            V way = scatter(seed, i);
            if (way.y() < -.35) way = new V(way.x(), -way.y() * .6, way.z());
            V at = center.add(way.mul(i == 0 ? 0 : size * (.35 + .6 * noise(seed, i + 120)) * out(t))).add(new V(0, size * .35 * t * t, 0));
            int heat = Math.min(cooling.length - 1, (int) (cooling.length * Math.clamp(t * 1.15 + .18 * jitter(seed, i + 160), 0, .999)));
            canvas.model(slot + i, cooling[heat], at, lump, Quat.axis(scatter(seed, i + 200), 1 + i + progress * 2.2));
        }
    }
    /** One slot per piece. Pieces thrown outward that fall back under gravity; t counts ticks since the throw. */
    public static void debris(Canvas canvas, int slot, Look look, int count, V from, double speed, double lift, double t, double size) {
        long seed = canvas.seed() ^ slot * 31L;
        for (int i = 0; i < count; i++) {
            double a = noise(seed, i * 3) * Math.PI * 2, s = speed * (.5 + .5 * noise(seed, i * 3 + 1)), up = lift * (.6 + .4 * noise(seed, i * 3 + 2));
            V at = from.add(new V(Math.cos(a) * s * t, up * t - .04 * t * t, Math.sin(a) * s * t));
            if (at.y() < from.y() - .6) continue;
            canvas.model(slot + i, look, at, size * (.6 + .4 * noise(seed, i + 500)), Quat.axis(scatter(seed, i), t * .35 * (1 + noise(seed, i + 900))));
        }
    }

    // ---- particles

    public static void circle(Canvas canvas, Layer layer, Paint paint, V center, V normal, double radius, int samples, double angle) {
        V[] axes = plane(normal);
        for (int i = 0; i < samples; i++) {
            double a = angle + Math.PI * 2 * i / samples;
            canvas.point(layer, paint, center.add(axes[0].mul(Math.cos(a) * radius)).add(axes[1].mul(Math.sin(a) * radius)));
        }
    }
    /** Particles thrown away from a point in every direction. */
    public static void burst(Canvas canvas, Layer layer, ParticleKind kind, V center, int count, double speed) {
        for (int i = 0; i < count; i++) canvas.point(layer, Paint.moving(kind, scatter(canvas.seed() ^ kind.ordinal(), i), speed * (.5 + .5 * noise(canvas.seed(), i + 70))), center);
    }
    /** Particles racing outward along the ground. */
    public static void wave(Canvas canvas, Layer layer, ParticleKind kind, V center, int count, double speed) {
        for (int i = 0; i < count; i++) canvas.point(layer, Paint.moving(kind, VfxMath.polar(1, Math.PI * 2 * i / count, .05), speed), center);
    }
    /** Coloured motes that start on a sphere and fly into its centre. */
    public static void gather(Canvas canvas, Layer layer, int color, V center, double radius, int count, int age, int ticks) {
        for (int i = 0; i < count; i++) {
            V out = scatter(canvas.seed() + age, i).mul(radius);
            canvas.point(layer, Paint.trail(color, out.mul(-1), ticks), center.add(out));
        }
    }
}
