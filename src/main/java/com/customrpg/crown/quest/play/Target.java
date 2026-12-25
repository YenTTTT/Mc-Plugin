package com.customrpg.crown.quest.play;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.function.Consumer;

/** A thing that can be broken with weapons and skills. */
public final class Target {
    final LivingEntity body;
    private final double whole;
    private double left;
    private Consumer<Player> hit = by -> {}, broken = by -> {};
    Target(LivingEntity body, double whole) { this.body = body; this.whole = left = whole; }

    /** Told with every blow that does not break it. */
    public Target onHit(Consumer<Player> action) { hit = action; return this; }
    /** Told once, when it breaks. */
    public Target onBreak(Consumer<Player> action) { broken = action; return this; }
    /** What is left of it, 1 to 0. */
    public double left() { return Math.max(0, left / whole); }
    public Location at() { return body.getLocation(); }
    /** A closed one is no target: skills that look for an enemy pass it by. */
    public void open(boolean open) { body.setInvulnerable(!open); }

    /** @return true when this blow broke it */
    boolean struck(Player by, double damage) {
        if (left <= 0) return false;
        left -= damage;
        if (left > 0) { hit.accept(by); return false; }
        body.remove();
        broken.accept(by);
        return true;
    }
}
