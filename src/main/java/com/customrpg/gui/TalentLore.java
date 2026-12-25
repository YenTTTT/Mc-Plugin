package com.customrpg.gui;

import com.customrpg.talents.Talent;
import com.customrpg.talents.TalentType;

import java.util.*;
import java.util.regex.*;

/**
 * What a player reads about a talent. Texts come from the talent file; {key} shows a value of the current rank,
 * {key%} shows it as a percentage, and {power} shows the damage as a multiple of one second of attacks.
 */
public final class TalentLore {
    private static final Pattern SLOT = Pattern.compile("\\{([a-z][a-z0-9-]*)(%?)}");
    private TalentLore() {}

    public static List<String> describe(Talent talent, int learned) {
        return describe(talent, learned, talent.type() == TalentType.ULTIMATE ? "§8按 Shift＋F 施放" : "§8按 1～4 或 F 施放");
    }
    /** For skills on other keys, such as those of races. */
    public static List<String> describe(Talent talent, int learned, String key) {
        int rank = Math.clamp(learned, 1, talent.maxRank());
        List<String> lines = new ArrayList<>();
        lines.add(switch (talent.type()) { case ACTIVE -> "§b主動技能"; case ULTIMATE -> "§d§l大絕"; case PASSIVE -> "§a被動，學會就有效"; } + (talent.kind().isEmpty() ? "" : "§8・§f" + talent.kind()));
        for (String line : talent.text()) lines.add("§7" + fill(talent, line, rank, learned));
        if (talent.type().castable()) {
            lines.add("");
            if (talent.power(rank) > 0) lines.add("§7威力 §c" + grow(talent, learned, r -> percent(talent.power(r))) + " §8（每秒普攻傷害為 100%）");
            lines.add("§7冷卻 §f" + number(talent.cooldown()) + " 秒　§7魔力 §b" + number(talent.mana()));
            lines.add(key);
        }
        return lines;
    }
    private interface PerRank { String at(int rank); }
    /** "80% → 95%" while a next rank exists, so the player sees what a point buys. */
    private static String grow(Talent talent, int learned, PerRank text) {
        String current = text.at(Math.clamp(learned, 1, talent.maxRank()));
        if (learned < 1 || learned >= talent.maxRank()) return current;
        String next = text.at(learned + 1);
        return next.equals(current) ? current : current + " §8→ §a" + next;
    }
    private static String fill(Talent talent, String line, int rank, int learned) {
        Matcher matcher = SLOT.matcher(line);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            boolean percent = !matcher.group(2).isEmpty();
            String text = "§f" + (key.equals("power") ? grow(talent, learned, r -> percent(talent.power(r)))
                    : grow(talent, learned, r -> percent ? percent(talent.value(key, r)) : number(talent.value(key, r)))) + "§7";
            matcher.appendReplacement(result, Matcher.quoteReplacement(text));
        }
        return matcher.appendTail(result).toString();
    }
    static String percent(double value) { return number(value * 100) + "%"; }
    static String number(double value) {
        return java.math.BigDecimal.valueOf(value).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
