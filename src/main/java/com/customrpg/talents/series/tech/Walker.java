package com.customrpg.talents.series.tech;

import com.customrpg.vfx.VfxMath.V;

import java.util.*;

/** The copper walker around a player: what its four keys are doing and what it has dealt. The combat clock writes it, its effect reads it. */
final class Walker {
    /** Ticks until all parts have locked, and how long the empty shell shakes before it goes. */
    static final int SHUT = 20, EXIT = 14;
    static final int SALVO = 0, DRILL = 1, FIELD = 2, FLAME = 3;
    static final List<String> NAMES = List.of("飛彈", "鑽頭", "力場", "噴火");
    /** Ticks before a key works again, and how long its work takes. */
    static final int[] WAIT = {60, 80, 140, 100}, WORK = {12, 8, 40, 30};
    static final double FULL = 1.3, FLAME_REACH = 7, STOMP = 3.5, BLAST = 4;

    /** How many times as large as usual the pilot is. */
    final double size;
    /** Ticks each key still has to wait, and still works. */
    final int[] wait = new int[4], work = new int[4];
    /** Share of the ultimate's power each enemy has taken so far. */
    final Map<UUID, Double> dealt = new HashMap<>();
    /** Where the pilot looks, and what is left of the shield from 0 to 1. */
    V aim = V.FORWARD; double shield = 1;
    /** Hits thrown back by the field so far, and who got the last one. */
    int sparks; V spark;

    Walker(double size) { this.size = size; }
    boolean working(int key) { return work[key] > 0; }
    void start(int key) { wait[key] = WAIT[key]; work[key] = WORK[key]; if (key == FIELD) sparks = 0; }
    void tick() { for (int i = 0; i < 4; i++) { if (wait[i] > 0) wait[i]--; if (work[i] > 0) work[i]--; } }
}
