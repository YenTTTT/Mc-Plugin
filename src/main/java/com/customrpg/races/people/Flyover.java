package com.customrpg.races.people;

import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.V;

import java.util.*;

/** The way of the dragon, one step a tick: from behind over the head of whoever called it, along his look, and up again. Fight and picture both read it. */
final class Flyover {
    /** Blocks a tick, blocks behind the caller where it begins, and how far ahead of the head its fire meets the ground. */
    static final double SPEED = .9, BEFORE = 14, LEAD = 2;
    /** The fire begins so far ahead of the caller and is laid in pieces of this length. */
    static final double FIRST = 2, PIECE = 2.4;
    private static final double AWAY = 11, SHARPEST = Math.toRadians(60), TURN = Math.toRadians(6);
    /** A piece of burning ground: its middle, the way it runs, and when it caught fire. */
    record Fire(V at, V way, int born) {}

    /** The head; it looks along the flight. */
    final Anchor head;
    final List<Fire> fires = new ArrayList<>();
    private final List<V> trail = new ArrayList<>();
    private final V start, heading; private final double floor, high, length;
    private V at, way, wanted; private double gone = -BEFORE, leaving; private int age;

    Flyover(V feet, V look, double high, double length) {
        heading = way = wanted = look.unit(); floor = feet.y(); this.high = high; this.length = leaving = length;
        at = feet.sub(way.mul(BEFORE)); start = lifted(); trail.add(start); head = new Anchor(start).turn(way);
    }
    static int ticks(double length) { return (int) Math.ceil((BEFORE + length + AWAY) / SPEED); }
    /** The tick in which the fire has gone so far from the caller. */
    static int reaches(double distance) { return (int) Math.ceil((BEFORE + distance - LEAD) / SPEED); }
    int age() { return age; }
    double floor() { return floor; }
    /** Bends the rest of the way, up to 60 degrees and not before it is over the caller. */
    void turn(V look) {
        V flat = new V(look.x(), 0, look.z()).unit(); double side = Math.signum(way.cross(flat).y()), angle = Math.acos(Math.clamp(way.dot(flat), -1, 1));
        wanted = angle <= SHARPEST ? flat : VfxMath.rotate(way, V.UP, SHARPEST * (side == 0 ? 1 : side));
    }
    /** Something is in the way of the fire: it climbs from here. */
    void leave() { leaving = Math.min(leaving, gone + LEAD); }
    /** One tick further. Returns the piece of ground that the fire reaches now, or null. */
    Fire step() {
        age++; gone += SPEED;
        if (gone > 0) { double angle = Math.acos(Math.clamp(way.dot(wanted), -1, 1)); if (angle > 1e-4) way = VfxMath.rotate(way, V.UP, Math.min(TURN, angle) * Math.signum(way.cross(wanted).y())).unit(); }
        at = at.add(way.mul(SPEED)); trail.add(lifted()); head.move(trail.getLast()).turn(way);
        double front = gone + LEAD, next = FIRST + PIECE * fires.size();
        if (front < next || next + PIECE / 2 > FIRST + length || gone + LEAD > leaving + FIRST) return null;
        V middle = at.add(way.mul(LEAD - (front - next) + PIECE / 2)); return new Fire(new V(middle.x(), floor, middle.z()), way, age);
    }
    boolean breathes() { return gone + LEAD > FIRST && gone + LEAD < leaving + FIRST; }
    /** It swoops in, holds its height over the fire and climbs away behind it. */
    private V lifted() {
        double in = Math.clamp((-3 - gone) / 9, 0, 1), out = Math.clamp((gone - leaving + LEAD) / AWAY, 0, 1.4);
        return new V(at.x(), floor + high + 3.4 * in * in + 6 * out * out, at.z());
    }
    /** Where the body is so many blocks behind the head. */
    V back(double blocks) {
        double index = trail.size() - 1 - blocks / SPEED;
        if (index <= 0) return start.add(heading.mul(index * SPEED)).add(new V(0, -index * .12, 0));
        int i = (int) index; return i + 1 >= trail.size() ? trail.getLast() : trail.get(i).lerp(trail.get(i + 1), index - i);
    }
}
