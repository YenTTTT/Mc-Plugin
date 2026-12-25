package com.customrpg.listeners;

import com.customrpg.managers.PlayerStatsManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Brings the character in with its player and puts it away again. */
public class StatsListener implements Listener {
    private final PlayerStatsManager stats;
    public StatsListener(PlayerStatsManager stats) { this.stats = stats; }

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (stats.isDataAvailable(player)) stats.updateMaxHealth(player);
        else turnAway(player, "角色");
    }
    /** Nothing a player does may be written over a file that can still be repaired. */
    public static void turnAway(Player player, String which) {
        player.kick(Component.text("你的" + which + "存檔讀不出來，所以先不讓你進去，免得弄丟。\n", NamedTextColor.RED)
                .append(Component.text("檔案原封不動，請找管理員。", NamedTextColor.GRAY)));
    }
    /** Last, because others still pay what they owe when somebody leaves. */
    @EventHandler(priority = EventPriority.MONITOR) public void onQuit(PlayerQuitEvent event) {
        stats.saveStats(event.getPlayer());
        stats.unloadStats(event.getPlayer().getUniqueId());
    }
}
