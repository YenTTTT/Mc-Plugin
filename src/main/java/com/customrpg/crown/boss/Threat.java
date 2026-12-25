package com.customrpg.crown.boss;

import java.util.function.LongFunction;

/**
 * Something that is going to hurt, known from the moment players can see it. A fight keeps the list, so that a test
 * can walk around everything that was announced and complain about everything that was not.
 */
final class Threat {
    /** Players need this many ticks to notice something and take a step. */
    static final int FAIR = 12;
    final long shown, from, to;
    private final LongFunction<Fight.Zone> where;
    private boolean over;

    /** @param where the dangerous floor at a tick between from and to */
    Threat(long shown, long from, long to, LongFunction<Fight.Zone> where) { this.shown = shown; this.from = from; this.to = to; this.where = where; }

    boolean covers(double x, double z, long tick) { return !over && tick >= from && tick <= to && where.apply(tick).covers(x, z); }
    boolean past(long now) { return over || now > to; }
    /** It was broken off. */
    void cancel() { over = true; }
}
