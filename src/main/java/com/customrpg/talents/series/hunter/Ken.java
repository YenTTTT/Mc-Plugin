package com.customrpg.talents.series.hunter;

import com.customrpg.talents.runtime.Cast;
import com.customrpg.vfx.Anchor;

/** All aura of one hunter worn outside. It remembers what it kept from them, as a share of their health. */
final class Ken {
    /** Ticks in which the key cannot switch it off again, so that a double press does not waste it. */
    static final int GUARD = 8;
    /** The share of health it has to keep away before its burst is as strong as it gets. */
    private static final double FULL = .15;
    final Cast cast;
    final Anchor body;
    final long until;
    private double kept;
    Ken(Cast cast, Anchor body, long until) { this.cast = cast; this.body = body; this.until = until; }
    void keep(double share) { kept += share; body.phase++; }
    /** 0 when nobody struck, 1 when it took all it can give back. */
    double share() { return Math.min(1, kept / FULL); }
}
