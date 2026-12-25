package com.customrpg.talents.series.hunter;

import com.customrpg.talents.runtime.Cast;
import com.customrpg.vfx.Anchor;
import org.bukkit.entity.LivingEntity;

/** Aura lent to an enemy. What he owes is a share of the power of the skill and never more than all of it. */
final class Debt {
    /** Aura lent, and the most that comes on top of it; how far the lender may go, and how far an heir may stand; ticks before the key collects. */
    static final double LENT = 20, REACH = 32, HEIR = 10;
    static final int GUARD = 10;
    private static final double LEAST = .1;
    final Cast cast;
    final Anchor lender;
    final long until;
    LivingEntity debtor;
    Anchor ledger;
    private double share;
    Debt(Cast cast, Anchor lender, LivingEntity debtor, long until) { this.cast = cast; this.lender = lender; this.debtor = debtor; this.until = until; share = cast.value("start"); }
    double share() { return share; }
    /** Aura that comes home: what was lent, and as much again when the debt is full. */
    double aura() { return LENT * (1 + share); }
    void grow(double by) { share = Math.clamp(share + by, LEAST, 1); ledger.value = share; }
}
