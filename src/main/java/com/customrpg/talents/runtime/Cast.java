package com.customrpg.talents.runtime;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.Talent;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** One use of one skill: who, what, where and when. Everything it started stops together with it. */
public final class Cast {
    public final Player source;
    /** The talent id, or the branch name for a signature mechanic that belongs to no single talent. */
    public final String skill;
    /** Null for a signature mechanic. */
    public final Talent talent;
    public final int rank;
    public final DamagePool pool;
    /** Where the caster stood. */
    public final Location origin;
    public final long seed;
    /** What k = 1 of this cast is worth in damage. It stays what it was when the cast began, whatever its caster takes into the hand since. */
    public final double unit;
    private final boolean rides;
    final int epoch;
    /** The skill whose key a further press belongs to: its own, unless this is a part of another skill. */
    final String key;
    private boolean stopped;

    Cast(Player source, String skill, Talent talent, int rank, DamagePool pool, double unit, boolean rides, long seed, int epoch, String key) {
        this.source = source; this.skill = skill; this.talent = talent; this.rank = rank; this.pool = pool; this.unit = unit; this.rides = rides; this.seed = seed; this.epoch = epoch; this.key = key;
        origin = source.getLocation().clone();
    }
    /** What the whole cast is worth against one target, as a multiple of {@link #unit}. */
    public double power() { return talent.power(rank); }
    /** The unit its allowance counts in; 0 stands for basic attacks, which this only adds to. */
    double counted() { return rides ? 0 : unit; }
    /** Damage that was seen, as the k that deals the same with this cast. */
    public double worth(double damage) { return damage / Math.max(1e-6, unit); }
    public double value(String key) { return talent.value(key, rank); }
    /** A value written in seconds, as ticks. */
    public int ticks(String key) { return (int) Math.round(value(key) * 20); }
    public int count(String key) { return (int) Math.round(value(key)); }
    public boolean ultimate() { return talent != null && talent.ultimate(); }
    /** Ends every job, projectile and follower of this cast. Visuals end through their anchors. */
    public void stop() { stopped = true; }
    public boolean stopped() { return stopped; }
}
