package com.customrpg.gui;

import com.customrpg.listeners.DamageNumbers;
import com.customrpg.players.*;
import com.customrpg.talents.Talent;
import com.customrpg.talents.TalentTree;
import com.customrpg.talents.TalentType;

import java.util.*;
import java.util.regex.*;

/**
 * What a player reads about a talent. Texts come from the talent file; {key} shows a value of the current rank and
 * {key%} shows it as a percentage. {power} is the damage it does for the one who reads it; without a reader, as in the lists
 * of the documents, it is a percentage as well.
 */
public final class TalentLore {
    private static final Pattern SLOT = Pattern.compile("\\{([a-z][a-z0-9-]*)(%?)}");
    private TalentLore() {}

    public static List<String> describe(Talent talent, int learned, SkillSheet reader) {
        return describe(talent, learned, talent.type() == TalentType.ULTIMATE ? "§8按 Shift＋F 施放" : "§8按 1～4 或 F 施放", reader);
    }
    /** With what the rest of the tree has to say: the skill a variant changes, and below a skill the variants there are of it. */
    public static List<String> describe(Talent talent, TalentTree tree, PlayerTalents own, SkillSheet reader) {
        List<String> lines = describe(talent, own.getTalentLevel(talent.id()), reader);
        if (talent.variant()) lines.set(0, "§d變招§8・§f" + tree.talent(talent.changes()).name() + "　§7學會就有效");
        int below = 1 + talent.text().size();
        for (Talent other : tree.talents().values()) if (other.changes().equals(talent.id())) {
            int learned = own.getTalentLevel(other.id());
            lines.add(below++, learned > 0 ? "§d變招・" + other.name() : "§8變招・" + other.name() + "　還沒學");
            if (learned > 0) for (String line : other.text()) lines.add(below++, "§7" + fill(other, line, learned, reader));
        }
        return lines;
    }
    /** For skills on other keys, such as those of races. */
    public static List<String> describe(Talent talent, int learned, String key, SkillSheet reader) {
        int rank = Math.clamp(learned, 1, talent.maxRank());
        List<String> lines = new ArrayList<>();
        lines.add(switch (talent.type()) { case ACTIVE -> "§b主動技能"; case ULTIMATE -> "§d§l大絕"; case PASSIVE -> talent.variant() ? "§d變招，學會就有效" : "§a被動，學會就有效"; } + (talent.kind().isEmpty() ? "" : "§8・§f" + talent.kind()));
        for (String line : talent.text()) lines.add("§7" + fill(talent, line, learned, reader));
        if (talent.type().castable()) {
            lines.add("");
            if (talent.power(rank) > 0) {
                String power = grow(talent, learned, r -> percent(talent.power(r)));
                if (reader == null) lines.add("§7威力 §c" + power);
                else {
                    lines.add("§7全部打中 §c" + grow(talent, learned, r -> damage(talent, r, reader)) + " §7傷害　§8威力 " + power.replaceAll("§.", ""));
                    lines.add("§7" + reader.feeds(talent.scaling()));
                }
            }
            lines.add("§7冷卻 §f" + number(talent.cooldown()) + " 秒　§7魔力 §b" + number(talent.mana()));
            lines.add(key);
        }
        return lines;
    }
    /** Only the sentences, with the numbers of the first rank. */
    public static List<String> text(Talent talent) { return talent.text().stream().map(line -> "§7" + fill(talent, line, talent.maxRank(), null)).toList(); }
    private interface PerRank { String at(int rank); }
    /** "80% → 95%" while a next rank exists, so the player sees what a point buys. */
    private static String grow(Talent talent, int learned, PerRank text) {
        String current = text.at(Math.clamp(learned, 1, talent.maxRank()));
        if (learned < 1 || learned >= talent.maxRank()) return current;
        String next = text.at(learned + 1);
        return next.equals(current) ? current : current + " §8→ §a" + next;
    }
    /** As it floats above whoever is hit. */
    private static String damage(Talent talent, int rank, SkillSheet reader) { return DamageNumbers.format(reader.damage(talent.power(rank), talent.scaling())); }
    private static String fill(Talent talent, String line, int learned, SkillSheet reader) {
        Matcher matcher = SLOT.matcher(line);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            boolean percent = !matcher.group(2).isEmpty();
            String text = "§f" + (key.equals("power") ? grow(talent, learned, r -> percent || reader == null ? percent(talent.power(r)) : damage(talent, r, reader))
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
