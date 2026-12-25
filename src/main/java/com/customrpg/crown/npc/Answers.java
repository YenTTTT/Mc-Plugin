package com.customrpg.crown.npc;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.IntConsumer;

/** How a player picks one of several answers. */
public interface Answers {
    /**
     * @param speaker who waits for the answer; @param said the last thing they said, may be empty
     * @param picked gets the number of the answer. It may come twice or much too late; the caller checks that.
     */
    void show(Player player, Component speaker, Component said, List<NpcService.Choice> choices, IntConsumer picked);
}
