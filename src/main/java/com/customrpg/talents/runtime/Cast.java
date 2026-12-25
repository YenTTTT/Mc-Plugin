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
    final int epoch;
    /** The skill whose key a further press belongs to: its own, unless this is a part of another skill. */
    final String key;
    private boolean stopped;

    Cast(Player source, String skill, Talent talent, int rank, DamagePool pool, long seed, int epoch, String key) {
        this.source = source; this.skill = skill; this.talent = talent; this.rank = rank; this.pool = pool; this.seed = seed; this.epoch = epoch; this.key = key;
        origin = source.getLocation().clone();
    }
    /** What the whole cast is worth against one target, in seconds of reference DPS. */
    public double power() { return talent.power(rank); }
    public double value(String key) { return talent.value(key, rank); }
    /** A value written in seconds, as ticks. */
    public int ticks(String key) { return (int) Math.round(value(key) * 20); }
    public int count(String key) { return (int) Math.round(value(key)); }
    public boolean ultimate() { return talent != null && talent.ultimate(); }
    /** Ends every job, projectile and follower of this cast. Visuals end through their anchors. */
    public void stop() { stopped = true; }
    public boolean stopped() { return stopped; }
}
