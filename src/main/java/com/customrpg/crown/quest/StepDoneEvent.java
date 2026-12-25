package com.customrpg.crown.quest;

import com.customrpg.crown.CrownData.Step;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** A player has finished a step of the main quest. The progress already stands on the next one, and the reward is paid. */
public final class StepDoneEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Step step;
    public StepDoneEvent(Player player, Step step) { super(player); this.step = step; }
    public Step step() { return step; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
