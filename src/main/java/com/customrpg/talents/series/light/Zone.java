package com.customrpg.talents.series.light;

import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.*;

/** The ground between three or four sigils. Corners go round in order, seen from above; heights may differ. */
record Zone(World world, List<V> corners) {
    static final double REACH = 20, LOW = 3, HIGH = 5;
    private static final double THINNEST = .8;

    /** Null when the points are too few, too far apart, or all on one line. A bad fourth point is left out instead. */
    static Zone of(List<Location> points) {
        if (points.size() < 3) return null;
        World world = points.getFirst().getWorld();
        for (Location point : points) if (!world.equals(point.getWorld())) return null;
        List<V> all = points.stream().map(p -> new V(p.getX(), p.getY(), p.getZ())).toList();
        Zone best = span(world, all);
        // The oldest point is given up first.
        for (int out = 0; best == null && points.size() > 3 && out < points.size(); out++) {
            List<V> rest = new ArrayList<>(all); rest.remove(out);
            best = span(world, rest);
        }
        return best;
    }
    private static Zone span(World world, List<V> points) {
        for (V a : points) for (V b : points) if (Math.hypot(a.x() - b.x(), a.z() - b.z()) > REACH || Math.abs(a.y() - b.y()) > 8) return null;
        List<V> hull = hull(points);
        if (hull.size() < 3) return null;
        Zone made = new Zone(world, hull);
        return 2 * made.area() / made.longest() < THINNEST ? null : made;
    }
    private static double turn(V a, V b, V c) { return (b.x() - a.x()) * (c.z() - a.z()) - (b.z() - a.z()) * (c.x() - a.x()); }
    private static List<V> hull(List<V> points) {
        List<V> sorted = new ArrayList<>(points), hull = new ArrayList<>();
        sorted.sort(Comparator.comparingDouble(V::x).thenComparingDouble(V::z));
        for (int pass = 0; pass < 2; pass++) {
            int start = hull.size();
            for (V p : sorted) {
                while (hull.size() >= start + 2 && turn(hull.get(hull.size() - 2), hull.getLast(), p) <= 1e-6) hull.removeLast();
                hull.add(p);
            }
            hull.removeLast();
            Collections.reverse(sorted);
        }
        return List.copyOf(hull);
    }
    double area() {
        double sum = 0;
        for (int i = 1; i + 1 < corners.size(); i++) sum += turn(corners.getFirst(), corners.get(i), corners.get(i + 1)) / 2;
        return sum;
    }
    double longest() {
        double far = 0;
        for (V a : corners) for (V b : corners) far = Math.max(far, Math.hypot(a.x() - b.x(), a.z() - b.z()));
        return far;
    }
    V next(int corner) { return corners.get((corner + 1) % corners.size()); }
    Location centre() {
        V sum = V.ZERO;
        for (V corner : corners) sum = sum.add(corner.mul(1.0 / corners.size()));
        return new Location(world, sum.x(), sum.y(), sum.z());
    }
    /** Seen from above, with a margin for the width of a body, and not far above or below the corners. */
    boolean holds(Location at, double margin) {
        if (!world.equals(at.getWorld())) return false;
        double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
        for (V corner : corners) { low = Math.min(low, corner.y()); high = Math.max(high, corner.y()); }
        if (at.getY() < low - LOW || at.getY() > high + HIGH) return false;
        V p = new V(at.getX(), at.getY(), at.getZ());
        for (int i = 0; i < corners.size(); i++) {
            V a = corners.get(i), b = next(i);
            if (turn(a, b, p) / Math.hypot(b.x() - a.x(), b.z() - a.z()) < -margin) return false;
        }
        return true;
    }
}
