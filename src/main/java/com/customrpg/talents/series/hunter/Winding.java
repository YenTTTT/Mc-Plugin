package com.customrpg.talents.series.hunter;

import com.customrpg.talents.runtime.Cast;
import com.customrpg.vfx.Anchor;

/**
 * An arm being wound up. A press is one turn, a press after a short rest is two: whoever hammers the key and whoever
 * presses calmly both come to the full number in time.
 */
final class Winding {
    /** Ticks: how long it can be wound at most, the pause that lets go, the rest that is worth two turns, and the last look at a full arm. */
    static final int WINDOW = 50, PAUSE = 10, FULL = 5;
    private static final int REST = 7;
    final Cast cast;
    final Anchor arm;
    private final long began;
    private final int most;
    private long last;
    private int turns;
    Winding(Cast cast, Anchor arm, int free, int most, long now) { this.cast = cast; this.arm = arm; this.most = most; began = last = now; wind(1 + free); }
    void press(long now) { if (turns < most) { wind(now - last >= REST ? 2 : 1); last = now; } }
    private void wind(int more) { turns = Math.min(most, turns + more); arm.value = turns; }
    int turns() { return turns; }
    boolean ready(long now) { return now - last >= (turns >= most ? FULL : PAUSE) || now - began >= WINDOW; }
}
