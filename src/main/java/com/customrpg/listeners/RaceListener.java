package com.customrpg.listeners;

import com.customrpg.CustomRPG;
import com.customrpg.races.RaceManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;

/**
 * RaceListener - 種族系統事件監聽器
 *
 * 處理：
 * - 玩家加入 → 載入種族資料 & 套用種族屬性
 * - 玩家離開 → 儲存種族資料
 */
public class RaceListener implements Listener {

    private final CustomRPG plugin;
    private final RaceManager raceManager;

    public RaceListener(CustomRPG plugin, RaceManager raceManager) {
        this.plugin = plugin;
        this.raceManager = raceManager;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // 載入種族資料
        raceManager.loadPlayerRace(player.getUniqueId());
        raceManager.markCombat(player); // Rejoining must not bypass the recovery combat delay.

        // Equipment and base stats load first; also clear obsolete bonuses for players without a valid definition.
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) raceManager.applyRaceStats(player);
        }, 5L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        raceManager.detach(event.getPlayer());
    }
    @EventHandler public void onRespawn(PlayerRespawnEvent event) {
        Player player=event.getPlayer();
        plugin.getServer().getScheduler().runTaskLater(plugin,()->{ if(player.isOnline()) raceManager.applyRaceStats(player); },1L);
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void onCombat(EntityDamageEvent event) {
        if(event.isCancelled()&&!(event.getEntity() instanceof org.bukkit.entity.LivingEntity living
                &&com.customrpg.managers.MobManager.hasVirtualHP(living))) return;
        if(event.getEntity() instanceof Player player) raceManager.markCombat(player);
        if(event.getDamageSource().getCausingEntity() instanceof Player player) raceManager.markCombat(player);
    }
}
