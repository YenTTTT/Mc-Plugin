package com.customrpg.talents;

import com.customrpg.players.Scaling;

import java.util.*;

/**
 * One node of a talent tree, as written in config/talents/&lt;branch&gt;.yml.
 *
 * Power is what one cast deals to a single target when everything connects; 1 is what CombatBalance.skillSecond says
 * for this caster and the attributes in scaling. The runtime decides how the cast splits it. Values are named numbers the runtime asked for.
 * Kind says in one word how it is played; empty for passives and for skills that belong to no tree.
 * Changes names the skill a passive gives another way of being played; empty for everything else.
 */
public record Talent(String id, String name, List<String> text, TalentType type, String kind, TalentBranch branch, int maxRank,
                     int slot, String icon, int needPoints, List<Prerequisite> after, double cooldown, double mana,
                     double[] power, Map<String, double[]> values, String changes, Scaling scaling) {
    public record Prerequisite(String talent, int rank) {}

    public Talent(String id, String name, List<String> text, TalentType type, String kind, TalentBranch branch, int maxRank, int slot, String icon, int needPoints,
                  List<Prerequisite> after, double cooldown, double mana, double[] power, Map<String, double[]> values) {
        this(id, name, text, type, kind, branch, maxRank, slot, icon, needPoints, after, cooldown, mana, power, values, "", Scaling.BEST);
    }

    public Talent {
        text = List.copyOf(text); after = List.copyOf(after); values = Map.copyOf(values);
    }
    private static double ranked(double[] numbers, int rank) {
        return numbers.length == 0 ? 0 : numbers[Math.clamp(rank, 1, numbers.length) - 1];
    }
    public double power(int rank) { return ranked(power, rank); }
    public double value(String key, int rank) {
        double[] numbers = values.get(key);
        if (numbers == null) throw new IllegalArgumentException(id + " 的 values 少了 " + key);
        return ranked(numbers, rank);
    }
    public boolean ultimate() { return type == TalentType.ULTIMATE; }
    /** Once learned, another skill is played differently. */
    public boolean variant() { return !changes.isEmpty(); }

    /** Why the next rank is out of reach, or null when it can be learned. Points in hand are checked elsewhere. */
    public String locked(Map<String, Integer> ranks, int pointsInBranch, Map<String, Talent> tree) {
        if (ranks.getOrDefault(id, 0) >= maxRank) return "已達最高等級";
        if (pointsInBranch < needPoints) return "需要先在此系投入 " + needPoints + " 點（目前 " + pointsInBranch + "）";
        for (Prerequisite pre : after)
            if (ranks.getOrDefault(pre.talent, 0) < pre.rank)
                return "需要先學會 " + (tree.containsKey(pre.talent) ? tree.get(pre.talent).name : pre.talent)
                        + (pre.rank > 1 ? " Lv" + pre.rank : "");
        return null;
    }
}
