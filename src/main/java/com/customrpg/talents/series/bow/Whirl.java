package com.customrpg.talents.series.bow;

import com.customrpg.talents.series.bow.BowVfx.Dart;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;

import java.util.*;

/** A ball of wind that hangs in the air, and the arrows that circle in it. Shared by combat, its picture and the demonstration. */
final class Whirl {
    static final double RADIUS = 1.5;
    static final int ROOM = 3;
    /** Ticks between letting go and the throw. */
    static final int PULL = 9;
    final V center;
    /** Its picture ends with this one; phase counts the arrows. */
    Anchor anchor;
    final List<Dart.Kind> held = new ArrayList<>();
    boolean letting;
    private int age;

    Whirl(V center) { this.center = center; anchor = new Anchor(center); }
    /** Whether a straight step from one place to another touches the ball while there is room in it. */
    boolean takes(V from, V to) {
        if (letting || held.size() >= ROOM) return false;
        V step = to.sub(from);
        double length = step.dot(step), t = length < 1e-9 ? 0 : Math.clamp(center.sub(from).dot(step) / length, 0, 1);
        return from.lerp(to, t).sub(center).length() <= RADIUS;
    }
    void hold(Dart.Kind kind) { held.add(kind); anchor.phase++; }
    void tick() { age++; }
    V seat(int index) { return center.add(seat(index, age)); }
    /** Where an arrow circles, seen from the middle. */
    static V seat(int index, double age) { double a = age * .3 + index * Math.PI * 2 / ROOM; return VfxMath.polar(1, a, .28 * Math.sin(a * 2 + index)); }
}
