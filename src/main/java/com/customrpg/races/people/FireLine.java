package com.customrpg.races.people;

import com.customrpg.vfx.VfxMath.V;

import java.util.*;

/** The line of fire a running demon leaves on the ground, and the question whether it closes to a ring. Heights only matter where the ends meet. */
final class FireLine {
    /** Points are at least STEP apart. Whoever is suddenly farther away than TORN was not running. */
    static final double STEP = .45, TORN = 3;
    /** The ends meet when they are this near. A ring needs this much way and area, or turning on the spot would be one. */
    private static final double NEAR = 1, LEAST_WAY = 6, LEAST_AREA = 4, LEVEL = 2;
    private final List<V> points = new ArrayList<>();
    /** How many points have been taken away since the beginning. */
    private int gone;

    List<V> points() { return Collections.unmodifiableList(points); }
    int gone() { return gone; }
    /** True when the runner has moved on by a step. */
    boolean add(V at) {
        if (!points.isEmpty()) { double way = flat(points.getLast(), at); if (way < STEP) return false; if (way > TORN) clear(); }
        points.add(at); return true;
    }
    void clear() { gone += points.size(); points.clear(); }

    /** The largest ring the last step has closed, or null. */
    List<V> ring() {
        int last = points.size() - 1; List<V> best = null; double most = LEAST_AREA, way = 0;
        for (int i = last - 1; i >= 0; i--) {
            way += flat(points.get(i), points.get(i + 1));
            if (way < LEAST_WAY || Math.abs(points.get(i).y() - points.get(last).y()) > LEVEL) continue;
            if (flat(points.get(i), points.get(last)) > NEAR && !cross(points.get(i), points.get(i + 1), points.get(last - 1), points.get(last))) continue;
            List<V> ring = points.subList(i, last + 1); double area = area(ring);
            if (area >= most) { most = area; best = ring; }
        }
        return best == null ? null : List.copyOf(best);
    }
    static double area(List<V> ring) {
        double twice = 0;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) twice += ring.get(j).x() * ring.get(i).z() - ring.get(i).x() * ring.get(j).z();
        return Math.abs(twice) / 2;
    }
    static V middle(List<V> ring) { V sum = V.ZERO; for (V point : ring) sum = sum.add(point); return sum.mul(1.0 / ring.size()); }
    /** Whether a place lies inside the ring, or not farther outside than the margin. */
    static boolean inside(List<V> ring, V at, double margin) {
        boolean in = false;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            V a = ring.get(i), b = ring.get(j);
            if (a.z() > at.z() != b.z() > at.z() && at.x() < (b.x() - a.x()) * (at.z() - a.z()) / (b.z() - a.z()) + a.x()) in = !in;
            if (distance(at, a, b) <= margin) return true;
        }
        return in;
    }
    /** How far a place is from the nearest part of a line, along the ground. */
    static double distance(List<V> line, V at) {
        double least = line.isEmpty() ? Double.MAX_VALUE : flat(line.getFirst(), at);
        for (int i = 1; i < line.size(); i++) least = Math.min(least, distance(at, line.get(i - 1), line.get(i)));
        return least;
    }
    private static double distance(V at, V a, V b) {
        double x = b.x() - a.x(), z = b.z() - a.z(), length = x * x + z * z, t = length < 1e-9 ? 0 : Math.clamp(((at.x() - a.x()) * x + (at.z() - a.z()) * z) / length, 0, 1);
        return Math.hypot(a.x() + x * t - at.x(), a.z() + z * t - at.z());
    }
    static double flat(V a, V b) { return Math.hypot(a.x() - b.x(), a.z() - b.z()); }
    private static boolean cross(V a, V b, V c, V d) { return side(a, b, c) * side(a, b, d) < 0 && side(c, d, a) * side(c, d, b) < 0; }
    private static double side(V a, V b, V c) { return (b.x() - a.x()) * (c.z() - a.z()) - (b.z() - a.z()) * (c.x() - a.x()); }
}
