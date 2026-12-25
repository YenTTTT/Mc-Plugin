package com.customrpg.mobs.combat;

import com.customrpg.vfx.VfxMath.V;

import java.util.*;

/**
 * The ground an attack covers, seen from above, in world coordinates. What is drawn is what hits: combat asks
 * {@link #covers}, the warning draws {@link #borders}.
 */
public sealed interface Shape {
    V at();
    boolean covers(double x, double z);
    /** The farthest any part of it lies from {@link #at()}. */
    double reach();
    /** Local +z of the drawing. */
    default V direction() { return V.FORWARD; }
    /** Lines around the area, in local coordinates: +x left of the direction, +z along it. */
    List<List<V>> borders();
    /** The line that travels through the area while the warning runs, and arrives at the border when it strikes. */
    List<V> front(double progress);

    private static V flat(V direction) {
        V flat = new V(direction.x(), 0, direction.z());
        if (flat.length() < 1e-6) throw new IllegalArgumentException("A direction along the ground is needed");
        return flat.unit();
    }
    private static void positive(double... values) {
        for (double value : values) if (!(value > 0) || value > 64) throw new IllegalArgumentException("招式的範圍要大於 0，最多 64，現在是 " + value);
    }
    private static List<V> arc(double radius, double from, double to) {
        int parts = (int) Math.clamp(Math.ceil(radius * Math.abs(to - from) / 1.3), 3, 20);
        List<V> points = new ArrayList<>();
        for (int i = 0; i <= parts; i++) {
            double a = from + (to - from) * i / parts;
            points.add(new V(Math.sin(a) * radius, 0, Math.cos(a) * radius));
        }
        return points;
    }
    private static List<V> circle(double radius) {
        int sides = (int) Math.clamp(Math.ceil(radius * Math.PI * 2 / 1.3), 8, 20);
        List<V> points = new ArrayList<>();
        for (int i = 0; i <= sides; i++) {
            double a = Math.PI * 2 * i / sides;
            points.add(new V(Math.sin(a) * radius, 0, Math.cos(a) * radius));
        }
        return points;
    }

    record Circle(V at, double radius) implements Shape {
        public Circle { positive(radius); }
        @Override public boolean covers(double x, double z) { return Math.hypot(x - at.x(), z - at.z()) <= radius; }
        @Override public double reach() { return radius; }
        @Override public List<List<V>> borders() { return List.of(circle(radius)); }
        @Override public List<V> front(double progress) { return circle(Math.max(.2, radius * progress)); }
    }

    /** Everything between two circles. Standing close to the middle is safe. */
    record Ring(V at, double inner, double outer) implements Shape {
        public Ring {
            positive(inner, outer);
            if (inner >= outer) throw new IllegalArgumentException("招式的內圈要比外圈小，現在是 " + inner + " 和 " + outer);
        }
        @Override public boolean covers(double x, double z) {
            double distance = Math.hypot(x - at.x(), z - at.z());
            return distance <= outer && distance >= inner;
        }
        @Override public double reach() { return outer; }
        @Override public List<List<V>> borders() { return List.of(circle(inner), circle(outer)); }
        @Override public List<V> front(double progress) { return circle(inner + (outer - inner) * progress); }
    }

    record Cone(V at, V direction, double range, double degrees) implements Shape {
        public Cone {
            direction = flat(direction);
            positive(range);
            if (!(degrees > 5) || degrees > 350) throw new IllegalArgumentException("扇形的角度要大於 5，最多 350，現在是 " + degrees);
        }
        @Override public boolean covers(double x, double z) {
            double dx = x - at.x(), dz = z - at.z(), distance = Math.hypot(dx, dz);
            // Nobody escapes by standing inside the monster.
            return distance <= range && (distance < .9
                    || (dx * direction.x() + dz * direction.z()) / distance >= Math.cos(Math.toRadians(degrees / 2)));
        }
        @Override public double reach() { return range; }
        @Override public List<List<V>> borders() {
            double half = Math.toRadians(degrees / 2);
            List<V> line = new ArrayList<>();
            line.add(V.ZERO);
            line.addAll(arc(range, -half, half));
            line.add(V.ZERO);
            return List.of(line);
        }
        @Override public List<V> front(double progress) {
            double half = Math.toRadians(degrees / 2);
            return arc(Math.max(.2, range * progress), -half, half);
        }
    }

    /** A straight strip that begins at a point. */
    record Lane(V at, V direction, double length, double width) implements Shape {
        public Lane { direction = flat(direction); positive(length, width); }
        @Override public boolean covers(double x, double z) {
            double dx = x - at.x(), dz = z - at.z();
            double along = dx * direction.x() + dz * direction.z(), across = dx * direction.z() - dz * direction.x();
            return along >= -.4 && along <= length && Math.abs(across) <= width / 2;
        }
        @Override public double reach() { return Math.hypot(length, width / 2); }
        @Override public List<List<V>> borders() {
            double w = width / 2;
            return List.of(List.of(new V(-w, 0, 0), new V(-w, 0, length / 2), new V(-w, 0, length), new V(w, 0, length),
                    new V(w, 0, length / 2), new V(w, 0, 0), new V(-w, 0, 0)));
        }
        @Override public List<V> front(double progress) {
            double z = length * progress;
            return List.of(new V(-width / 2, 0, z), new V(0, 0, z), new V(width / 2, 0, z));
        }
    }
}
