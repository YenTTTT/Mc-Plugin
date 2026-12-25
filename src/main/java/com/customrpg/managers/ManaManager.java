package com.customrpg.managers;

import com.customrpg.CustomRPG;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/** Spends mana and gives it back, once a second and on request. How much there is belongs to the player's stats. */
public class ManaManager {
    private static final int SECOND = 20;
    private final PlayerStatsManager stats;
    private final BukkitTask task;
    /** Administrators who are trying something out. */
    private final Set<UUID> endless = new HashSet<>();

    public ManaManager(CustomRPG plugin, PlayerStatsManager stats) {
        this.stats = stats;
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : plugin.getServer().getOnlinePlayers()) restoreMana(player, stats.getStats(player).getManaRegen());
        }, SECOND, SECOND);
    }
    public void stopRegenTask() { task.cancel(); }
    /** @return true when mana no longer runs out */
    public boolean toggleEndless(Player player) { return !endless.remove(player.getUniqueId()) && endless.add(player.getUniqueId()); }
    public boolean hasMana(Player player, double cost) { return endless.contains(player.getUniqueId()) || stats.getStats(player).getCurrentMana() >= cost; }
    public boolean consumeMana(Player player, double cost) { return endless.contains(player.getUniqueId()) || stats.getStats(player).consumeMana(cost); }
    public void restoreMana(Player player, double amount) { stats.getStats(player).restoreMana(amount); }
}
