package com.customrpg.vfx;

import com.customrpg.vfx.VfxMath.V;

import java.util.*;
import java.util.function.IntConsumer;

/**
 * Several effects on one clock. Demonstrations use it to act out a whole skill without a target: anchors inside
 * a timeline move in its own local space, where +z is forward.
 */
public final class Timeline implements VfxRuntime.Effect {
    private record Part(int at, VfxRuntime.Effect effect, V offset, V direction) {}
    private final int duration;
    private final List<Part> parts = new ArrayList<>();
    private final List<IntConsumer> scripts = new ArrayList<>();
    private final Set<Part> finished = new HashSet<>();
    private double extent = 20;

    private Timeline(int duration) { this.duration = duration; }
    public static Timeline of(int duration) { return new Timeline(duration); }
    /** Runs before every frame; use it to move and end anchors. */
    public Timeline each(IntConsumer script) { scripts.add(script); return this; }
    public Timeline add(int at, VfxRuntime.Effect effect) { return add(at, effect, V.ZERO, null); }
    public Timeline add(int at, VfxRuntime.Effect effect, V offset) { return add(at, effect, offset, null); }
    public Timeline add(int at, VfxRuntime.Effect effect, V offset, V direction) {
        if (parts.size() >= 64) throw new IllegalArgumentException("Too many parts");
        parts.add(new Part(at, effect, offset, direction));
        extent = Math.clamp(Math.max(extent, offset.length() + effect.extent()), 1, 32);
        return this;
    }
    @Override public int duration() { return duration; }
    @Override public double extent() { return extent; }
    @Override public int modelBudget() { return 64; }
    @Override public void frame(int age, VfxRuntime.Canvas canvas) {
        scripts.forEach(script -> script.accept(age));
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            int t = age - part.at;
            if (t < 0 || t >= part.effect.duration() || finished.contains(part)) continue;
            if (t > 0 && part.effect.done(t)) { finished.add(part); continue; }
            V direction = part.effect.direction() == null ? part.direction : part.effect.direction();
            part.effect.frame(t, canvas.child(i, part.offset.add(part.effect.offset()), direction));
        }
    }
}
