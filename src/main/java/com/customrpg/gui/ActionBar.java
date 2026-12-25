package com.customrpg.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * The line above the hotbar. Health, mana and the skill of the weapon in hand live there and are written again and again;
 * whoever has something else to say borrows the line, or nobody could read it.
 */
public final class ActionBar {
    /** Long enough for one short sentence. */
    private static final long HOLD = 2000;
    private static final Map<UUID, Long> BORROWED = new HashMap<>();
    private ActionBar() {}

    public static void say(Player player, Component text) { say(player, text, HOLD); }
    public static void say(Player player, Component text, long millis) {
        BORROWED.put(player.getUniqueId(), System.currentTimeMillis() + millis);
        player.sendActionBar(text);
    }
    /** Whether somebody's words still stand there. */
    public static boolean busy(Player player) { return BORROWED.getOrDefault(player.getUniqueId(), 0L) > System.currentTimeMillis(); }
    public static void forget(Player player) { BORROWED.remove(player.getUniqueId()); }
}
