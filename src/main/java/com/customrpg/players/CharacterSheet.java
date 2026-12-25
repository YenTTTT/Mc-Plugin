package com.customrpg.players;

import com.customrpg.CustomRPG;
import com.customrpg.balance.*;
import org.bukkit.entity.Player;

/**
 * What the attributes of a player come to at this moment, with the weapon in hand, from the same formulas the fights use.
 * @param health what is earned; above the limit of the server it counts as smaller blows
 * @param hit an average hit with the weapon in hand, critical ones included
 * @param perSecond the same for a second in which every hit lands
 * @param skill what 100% of a skill deals that grows with the highest attribute
 */
public record CharacterSheet(double health, double reduction, double crit, double hit, double perSecond, double skill, double mana, double regen) {
    public static CharacterSheet of(CustomRPG plugin, Player player) {
        var manager = plugin.getPlayerStatsManager();
        PlayerStats stats = manager.getStats(player);
        var attack = plugin.getCombatBalance().calculate(player, player.getInventory().getItemInMainHand(), 1, 1);
        return new CharacterSheet(BalancePlayerRules.maxHealth(stats) * BalancePlayerRules.beyondLimit(stats), InitialBalanceModel.reduction(stats.getLevel(), stats.getTotalDefense() + stats.getBonusDefenseValue()),
                attack.critChance(), attack.expectedHit(), attack.expectedHit() * attack.weapon().attacksPerSecond, plugin.getCombatBalance().skillSecond(player, Scaling.BEST),
                manager.maxMana(player), manager.manaRegen(player));
    }
    /** The same player with more points in one attribute. Nothing about the player changes. */
    public static CharacterSheet with(CustomRPG plugin, Player player, Stat stat, int more) {
        PlayerStats stats = plugin.getPlayerStatsManager().getStats(player);
        int before = stat.own(stats);
        try { stat.set(stats, before + more); return of(plugin, player); }
        finally { stat.set(stats, before); }
    }
}
