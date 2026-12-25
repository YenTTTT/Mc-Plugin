package com.customrpg.vfx;

import com.customrpg.vfx.VfxMath.V;

/** What the combat clock tells a running effect. The combat side writes, the effect only reads. */
public final class Anchor {
    private final V start;
    private V at, direction;
    private boolean ended;
    /** Free channels, such as a charge from 0 to 1 and a stage number. */
    public double value;
    public int phase;

    public Anchor(V start) { this.start = start; at = start; }
    public V start() { return start; }
    public V at() { return at; }
    /** How far the anchor has moved since the effect began. */
    public V offset() { return at.sub(start); }
    /** World direction, or null to keep the one the effect began with. */
    public V direction() { return direction; }
    public Anchor move(V world) { at = world; return this; }
    public Anchor turn(V worldDirection) { if (worldDirection.length() > 1e-6) direction = worldDirection.unit(); return this; }
    /** The thing this anchor follows is gone or spent. Effects play their closing frames. */
    public void end() { ended = true; }
    public boolean ended() { return ended; }
}
