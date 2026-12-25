package com.customrpg.talents.series.assassin;

import com.customrpg.vfx.VfxMath.V;

/**
 * One shadow double, shared between the combat clock, which moves it and gives it orders, and {@link Troupe},
 * which acts them out. Places are in the space of the stage: the world in combat, the local space of a demonstration.
 */
final class Shade {
    enum Act { STAND, LUNGE, THROW, THROUGH, STAB }
    /** Ticks from an order until the blade arrives. */
    static final int LUNGE = 4, THROUGH = 4, STAB = 3;

    V at, facing;
    /** 1 when fresh, 0 when its time is up. */
    double left = 1;
    Act act = Act.STAND;
    /** Where the order leads. */
    V goal;
    boolean gone;
    /** Let off the leash: it runs, and looks where it runs. */
    boolean hunting;
    /** Clocks of the drawing side; -1 means it has not seen the event yet. */
    int born = -1, began = -1, ended = -1;
    /** How fast it was seen moving, and how far it has run. */
    V seen; double pace, stride;
    final long seed;

    Shade(V at, V facing, long seed) { this.at = at; this.facing = facing; this.seed = seed; }
    private void order(Act act, V goal) { this.act = act; this.goal = goal; began = -1; }
    /** Jumps at a point, strikes and returns to its place. */
    Shade lunge(V point) { order(Act.LUNGE, point); return this; }
    Shade toss(V point) { order(Act.THROW, point); return this; }
    /** Leaves its place for good, through one point and beyond. */
    Shade through(V point) { order(Act.THROUGH, point); gone = true; return this; }
    /** Strikes at something it stands next to. */
    Shade stab(V point) { order(Act.STAB, point); return this; }
    boolean busy() { return act != Act.STAND; }
    void move(V place, V look) { at = place; facing = look; act = Act.STAND; born = -1; }
}
