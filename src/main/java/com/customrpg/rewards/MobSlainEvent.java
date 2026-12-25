package com.customrpg.rewards;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.List;

/**
 * One of the plugin's monsters was slain by players. Quests, side quests, events and achievements listen to this instead
 * of the raw death, so that everybody who fought and every party member nearby is credited, not only who struck last.
 */
public final class MobSlainEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final LivingEntity mob;
    private final String id, tier;
    private final int level;
    private final Player killer;
    private final List<Player> fighters, credited;

    /** @param fighters players who dealt a share of the damage; @param credited the same and their party members nearby */
    public MobSlainEvent(LivingEntity mob, String id, String tier, int level, Player killer, List<Player> fighters, List<Player> credited) {
        this.mob = mob; this.id = id; this.tier = tier; this.level = level; this.killer = killer;
        this.fighters = List.copyOf(fighters); this.credited = List.copyOf(credited);
    }
    public LivingEntity mob() { return mob; }
    public String id() { return id; }
    /** NORMAL, ELITE or BOSS. */
    public String tier() { return tier; }
    public int level() { return level; }
    public Player killer() { return killer; }
    public List<Player> fighters() { return fighters; }
    public List<Player> credited() { return credited; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
