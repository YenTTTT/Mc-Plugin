package com.customrpg.vfx;

import com.customrpg.vfx.VfxMath.V;

/** An effect that follows an anchor, and closes properly whether it runs out or is ended early. */
public abstract class TrackedEffect implements VfxRuntime.Effect {
    protected final Anchor anchor;
    private final int duration, tail;
    private int closedAt = -1;

    /** Duration includes the closing frames. */
    protected TrackedEffect(Anchor anchor, int duration, int tail) {
        if (tail < 1 || duration <= tail) throw new IllegalArgumentException("The closing frames must fit into the duration");
        this.anchor = anchor; this.duration = duration; this.tail = tail;
    }
    @Override public final int duration() { return duration; }
    @Override public V offset() { return anchor.offset(); }
    @Override public V direction() { return anchor.direction(); }
    @Override public final boolean done(int age) { return closedAt >= 0 && age - closedAt >= tail; }
    @Override public final void frame(int age, VfxRuntime.Canvas canvas) {
        if (closedAt < 0 && (anchor.ended() || age >= duration - tail)) closedAt = age;
        draw(age, closedAt < 0 ? 0 : (age - closedAt + 1) / (double) tail, canvas);
    }
    /** Closing is 0 while the effect runs, then rises to 1 over its closing frames. */
    protected abstract void draw(int age, double closing, VfxRuntime.Canvas canvas);
}
