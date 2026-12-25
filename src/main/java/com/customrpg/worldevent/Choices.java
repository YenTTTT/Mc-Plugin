package com.customrpg.worldevent;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.IntConsumer;

/** Asks a player something. */
public interface Choices {
    /** @param picked gets the number of the answer on the main thread; perhaps never, perhaps too late, perhaps twice */
    void ask(Player player, Component who, String question, List<String> answers, IntConsumer picked);
}
