package com.customrpg.balance;

/**
 * Separate damage allowances per caster and target. Capacity is the burst that fits at once, refill is what keeps coming every
 * second. Both are written in the unit of the blow that asks: skills count in {@link CombatBalance#skillSecond}, whatever rides
 * on basic attacks in {@link CombatBalance#swingSecond}.
 */
public enum DamagePool {
    /** Ordinary talent and racial skills. Two of them in a row always fit, and so does whoever keeps using them in turns. */
    TALENT(3.0, .90),
    /** One big cast every minute or two. Whoever is ready again also finds the allowance full again. */
    ULTIMATE(6.0, .08),
    /** Burning, bleeding and other periodic damage. */
    DOT(.75, .12),
    /** Extra damage riding on a basic attack: weapon procs, passives, gear, spare arrows. A full outfit asks for about this much. */
    PROC(1.0, .25);

    /** An empty pool still pays this share, so marks, control and hit feedback keep working. */
    public static final double FLOOR = .05;
    public final double capacity, refill;

    DamagePool(double capacity, double refill) { this.capacity = capacity; this.refill = refill; }
}
