package com.customrpg.players;

import com.customrpg.CustomRPG;
import org.bukkit.entity.Player;

import java.util.function.ToDoubleFunction;

/**
 * What skills are worth to one player at this moment, for everything that tells about them. The numbers come from where the
 * fights take them, so a text cannot promise what a skill does not keep.
 * @param whole what 100% deals, depending on the attributes a skill grows with
 */
public record SkillSheet(PlayerStats stats, ToDoubleFunction<Scaling> whole) {
    public static SkillSheet of(CustomRPG plugin, Player player) {
        return new SkillSheet(plugin.getPlayerStatsManager().getStats(player), scaling -> plugin.getCombatBalance().skillSecond(player, scaling));
    }
    /** What a skill with this power deals to one enemy when everything hits. */
    public double damage(double power, Scaling scaling) { return power * whole.applyAsDouble(scaling); }
    /** Which attributes count for it and what this player has of them. */
    public String feeds(Scaling scaling) {
        Stat best = Scaling.best(stats);
        String highest = best.label + " " + best.total(stats) + " 點";
        if (scaling.mixed().isEmpty()) return "看最高的屬性，你是" + highest;
        if (scaling.adds(stats)) return "看" + scaling.label() + "，你有 " + number(scaling.points(stats)) + " 點";
        return "看" + scaling.label() + "，你的" + highest + "比較高，用它";
    }
    private static String number(double points) { return points == Math.rint(points) ? String.valueOf((long) points) : String.valueOf(points); }
}
