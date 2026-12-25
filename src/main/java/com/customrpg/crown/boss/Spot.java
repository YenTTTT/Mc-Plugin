package com.customrpg.crown.boss;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/**
 * A part that players can strike: a floating helmet, a rotten heart, a banner. Swords, arrows and skills all work on it.
 * It has no looks of its own; draw it with an effect at the same place.
 */
public final class Spot {
    public interface Hit { void by(Player player, double share); }
    final LivingEntity body;
    private double left = Double.POSITIVE_INFINITY;
    private boolean closed, gone;
    private Hit hit = (player, share) -> {}, broken = (player, share) -> {};

    Spot(LivingEntity body) { this.body = body; }
    /** What it can take, as a share of the health of the boss. Larger groups need the same time for it. */
    public Spot tough(double share) { left = share; return this; }
    public Spot onHit(Hit action) { hit = action; return this; }
    /** Told once, when it has taken everything. The spot is gone by then. */
    public Spot onBreak(Hit action) { broken = action; return this; }
    /** A closed spot is no target: blows glance off, and skills that look for an enemy pass it by. */
    public Spot open(boolean open) {
        if (closed == open) { closed = !open; body.setInvulnerable(closed); }
        return this;
    }
    public boolean open() { return !closed && !gone; }
    public double left() { return left; }
    public Location at() { return body.getLocation(); }
    public void move(Location to) { if (!gone) body.teleport(to); }
    public void remove() { if (!gone) { gone = true; body.remove(); } }
    public boolean gone() { return gone; }

    void struck(Player by, double share) {
        if (!open()) return;
        left -= share;
        if (left > 0) { hit.by(by, share); return; }
        remove();
        broken.by(by, share);
    }
}
