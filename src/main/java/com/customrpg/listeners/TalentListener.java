package com.customrpg.listeners;

import com.customrpg.managers.TalentManager;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;

/** Loads a player's talents after login and writes them when they leave. */
public class TalentListener implements Listener {
    private final TalentManager talents;
    public TalentListener(TalentManager talents) { this.talents = talents; }

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // Two seconds later, so the message is not lost among the login messages.
        talents.getPlugin().getServer().getScheduler().runTaskLater(talents.getPlugin(), () -> { if (player.isOnline()) talents.announceRefund(player); }, 40L);
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) { talents.unloadPlayer(event.getPlayer().getUniqueId()); }
}
