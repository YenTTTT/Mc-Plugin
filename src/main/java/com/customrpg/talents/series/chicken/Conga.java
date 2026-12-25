package com.customrpg.talents.series.chicken;

import com.customrpg.vfx.VfxMath.V;

import java.util.*;
import java.util.function.UnaryOperator;

/**
 * The way somebody ran, and the chicks that follow exactly along it, each behind the tail of the one before.
 * It knows when the runner comes back to an older part of it, and who is inside that ring.
 */
final class Conga {
    /** Distance between two points of the way, from the runner to the first chick, and from one chick to the next. */
    static final double STEP = .3, LEAD = 1.15, SPACING = .95;
    /** From the runner to the last lost feather behind the chicks: with five of them, and more for each one above. A ring around somebody large needs that much. */
    private static final double REACH = 15.5, MORE = .5;
    /** So close to an older part the ring is closed; a shorter way or a smaller area is only a turn on the spot. */
    private static final double CLOSE = 1.25, SHORTEST = 4.4, SMALLEST = 1.4;
    /** Whoever stands so far outside of the ring still counts, besides half of his width. */
    private static final double NEAR = .6;
    /** Ticks from the jump of the chicks to their landing, until when they stay there, and until they are back in line. */
    static final int LAND = 7, STAY = 18, BACK = 27;

    final int chicks;
    /** Newest first. Only the first ones were really run; the others are the queue they started in. */
    private final List<V> way = new ArrayList<>();
    private int run;
    private V head;
    /** Whom they jump at, and since when; read by the effect. */
    List<V> prey = List.of();
    int pounced = 1000;

    Conga(int chicks, V start, V forward, UnaryOperator<V> ground) {
        this.chicks = chicks; head = start;
        // At first they queue in a snake behind the runner.
        V side = new V(forward.z(), 0, -forward.x());
        int points = (int) (length() / STEP) + 12;
        for (int i = 0; i < points; i++) {
            double far = i * STEP, turn = far * 1.35;
            way.add(ground.apply(start.sub(forward.mul(.8 + far * .42)).add(side.mul(Math.sin(turn) * .95 * Math.min(1, far)))));
        }
    }
    /** From the runner to the last feather. */
    double length() { return REACH + (chicks - 5) * MORE; }
    V head() { return head; }

    void run(V to) {
        double gap = to.sub(head).length();
        head = to; pounced++;
        // Somebody who was moved elsewhere takes his chicks along.
        if (gap > 5) { V by = to.sub(way.getFirst()); way.replaceAll(point -> point.add(by)); run = 0; return; }
        for (int i = 0; i < 40; i++) {
            V last = way.getFirst(), delta = head.sub(last);
            if (delta.length() < STEP) break;
            way.addFirst(last.add(delta.unit().mul(STEP))); run++;
            way.removeLast();
        }
        run = Math.min(run, way.size());
    }
    /** The place so far behind the runner, measured along the way. */
    V behind(double distance) {
        double first = head.sub(way.getFirst()).length();
        if (distance <= first) return first < 1e-6 ? head : head.lerp(way.getFirst(), distance / first);
        double at = (distance - first) / STEP;
        int i = (int) at;
        return i + 1 >= way.size() ? way.getLast() : way.get(i).lerp(way.get(i + 1), at - i);
    }
    static double distance(int chick) { return LEAD + chick * SPACING; }
    V chick(int index) { return behind(distance(index)); }

    /** How far the runner is from closing a ring, or a large number. */
    double opening() {
        double nearest = 99, first = head.sub(way.getFirst()).length();
        for (int i = (int) (SHORTEST / STEP); i < run && first + i * STEP <= length(); i++) nearest = Math.min(nearest, Math.hypot(way.get(i).x() - head.x(), way.get(i).z() - head.z()));
        return nearest;
    }
    /** The ring that is closed now, or an empty list. */
    List<V> ring() {
        double first = head.sub(way.getFirst()).length();
        for (int i = Math.min(run, way.size()) - 1; i >= 0; i--) {
            double far = first + i * STEP;
            if (far > length()) continue;
            if (far < SHORTEST) break;
            V old = way.get(i);
            if (Math.hypot(old.x() - head.x(), old.z() - head.z()) > CLOSE || Math.abs(old.y() - head.y()) > 1.8) continue;
            List<V> ring = new ArrayList<>(way.subList(0, i + 1));
            ring.addFirst(head);
            if (area(ring) >= SMALLEST) return ring;
        }
        return List.of();
    }
    /** They have caught somebody. The next ring has to be run anew. */
    void pounce(List<V> victims) { prey = List.copyOf(victims); pounced = 0; run = 0; }
    boolean busy() { return pounced < BACK && !prey.isEmpty(); }

    static double area(List<V> ring) {
        double sum = 0;
        for (int i = 0; i < ring.size(); i++) { V a = ring.get(i), b = ring.get((i + 1) % ring.size()); sum += a.x() * b.z() - b.x() * a.z(); }
        return Math.abs(sum) / 2;
    }
    static V middle(List<V> ring) { V sum = V.ZERO; for (V point : ring) sum = sum.add(point); return sum.mul(1.0 / ring.size()); }
    /** Inside, or near enough that nobody would argue. */
    static boolean holds(List<V> ring, V at, double width) {
        boolean inside = false;
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < ring.size(); i++) {
            V a = ring.get(i), b = ring.get((i + 1) % ring.size());
            if (a.z() > at.z() != b.z() > at.z() && at.x() < (b.x() - a.x()) * (at.z() - a.z()) / (b.z() - a.z()) + a.x()) inside = !inside;
            double dx = b.x() - a.x(), dz = b.z() - a.z(), t = Math.clamp(((at.x() - a.x()) * dx + (at.z() - a.z()) * dz) / Math.max(1e-9, dx * dx + dz * dz), 0, 1);
            nearest = Math.min(nearest, Math.hypot(at.x() - a.x() - dx * t, at.z() - a.z() - dz * t));
        }
        return inside || nearest < NEAR + width / 2;
    }
}
