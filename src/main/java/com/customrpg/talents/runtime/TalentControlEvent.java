package com.customrpg.talents.runtime;

import org.bukkit.entity.*;
import org.bukkit.event.*;

/** Fired before a talent slows, roots, stuns or debuffs somebody. Cancel it to make the target immune. */
public final class TalentControlEvent extends Event implements Cancellable {
    public enum Kind { SLOW, ROOT, STUN, WEAKEN, EXPOSE, ANTIHEAL }
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player source; private final LivingEntity target; private final Kind kind; private final double strength; private final int ticks;
    private boolean cancelled;
    public TalentControlEvent(Player source, LivingEntity target, Kind kind, double strength, int ticks) {
        this.source = source; this.target = target; this.kind = kind; this.strength = strength; this.ticks = ticks;
    }
    public Player getSource() { return source; }
    public LivingEntity getTarget() { return target; }
    public Kind getKind() { return kind; }
    public double getStrength() { return strength; }
    public int getTicks() { return ticks; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { cancelled = cancel; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
