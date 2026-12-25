package com.customrpg.items.weapon;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxRuntime.*;

/** An effect written as one function of its age. Everything weapons show is made of these. */
public final class Clip implements Effect {
    public interface Draw { void frame(int age, Canvas canvas); }
    /** Closing is 0 while the effect runs and rises to 1 in its last frames. */
    public interface Tracked { void frame(int age, double closing, Canvas canvas); }
    private static final double REACH = 31;
    private final int duration, models;
    private final Draw draw;
    private Clip(int duration, int models, Draw draw) { this.duration = duration; this.models = models; this.draw = draw; }

    public static Clip of(int duration, Draw draw) { return new Clip(duration, 48, draw); }
    /** The same with room for up to 64 models. */
    public static Clip large(int duration, Draw draw) { return new Clip(duration, 64, draw); }
    /** Follows an anchor and closes over the last ticks when it ends. */
    public static Effect on(Anchor anchor, int duration, int tail, Tracked draw) {
        return new TrackedEffect(anchor, duration, tail) {
            @Override public double extent() { return REACH; }
            @Override protected void draw(int age, double closing, Canvas canvas) { draw.frame(age, closing, canvas); }
        };
    }
    @Override public int duration() { return duration; }
    @Override public int modelBudget() { return models; }
    @Override public double extent() { return REACH; }
    @Override public void frame(int age, Canvas canvas) { draw.frame(age, canvas); }
}
