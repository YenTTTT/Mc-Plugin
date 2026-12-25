package com.customrpg.talents;

import com.customrpg.players.*;
import com.customrpg.utils.Explain;
import org.bukkit.Material;
import org.bukkit.configuration.*;

import java.util.*;

/**
 * Reads one branch file. Every mistake is reported with the path that caused it, and nothing is guessed:
 * a file either describes a complete, playable tree or it is refused as a whole.
 */
public final class TalentCatalog {
    private static final Set<String> KEYS = Set.of("name", "type", "kind", "icon", "slot", "max-rank", "points", "after", "cooldown", "mana",
            "power", "text", "values", "changes", "stats");
    private static final Set<String> SKILL_KEYS = Set.of("name", "kind", "icon", "cooldown", "mana", "power", "text", "values", "stats"), PART_KEYS = Set.of("name", "kind", "power", "text", "values", "stats"),
            TRAIT_KEYS = Set.of("name", "icon", "text", "values");
    /** The tree view keeps these for navigation, the signature card, the word about variants and the player card. */
    public static final int SIGNATURE_SLOT = 4, VARIANT_SLOT = 9, BACK_SLOT = 45, PLAYER_SLOT = 53;

    private TalentCatalog() {}

    public static TalentTree parse(TalentBranch branch, ConfigurationSection root) {
        if (!branch.name().equalsIgnoreCase(root.getString("branch", ""))) throw bad("branch", "要寫 " + branch.name().toLowerCase(Locale.ROOT) + "，現在是「" + root.getString("branch", "") + "」");
        int version = (int) number(root, "version", 1, 1_000_000);
        String focus = item(root, "focus");
        var card = root.getConfigurationSection("signature");
        if (card == null) throw bad("signature", "沒有寫");
        var signature = new TalentTree.Signature(text(card, "name"), item(card, "icon"), lines(card, "lines"));
        var list = root.getConfigurationSection("talents");
        if (list == null || list.getKeys(false).isEmpty()) throw bad("talents", "沒有寫");
        Map<String, Talent> talents = new LinkedHashMap<>();
        Set<Integer> slots = new HashSet<>(Set.of(SIGNATURE_SLOT, VARIANT_SLOT, BACK_SLOT, PLAYER_SLOT));
        for (String id : list.getKeys(false)) {
            if (!id.matches("[a-z][a-z0-9_]{2,40}")) throw bad("talents." + id, "代號只能用小寫英文、數字和底線，3 到 41 個字");
            var section = list.getConfigurationSection(id);
            if (section == null) throw bad("talents." + id, "底下沒有內容");
            Talent talent = talent(branch, id, section);
            if (!slots.add(talent.slot())) throw bad("talents." + id + ".slot", talent.slot() + " 這一格已經有東西了");
            talents.put(id, talent);
        }
        for (Talent talent : talents.values()) for (var pre : talent.after()) {
            Talent needed = talents.get(pre.talent());
            if (needed == null || pre.rank() < 1 || pre.rank() > needed.maxRank()) throw bad("talents." + talent.id() + ".after", "沒有「" + pre.talent() + "」這個天賦，或它沒有 " + pre.rank() + " 級");
        }
        for (Talent talent : talents.values()) if (talent.variant()) {
            Talent changed = talents.get(talent.changes());
            if (changed == null || !changed.type().castable()) throw bad("talents." + talent.id() + ".changes", "沒有「" + talent.changes() + "」這個可以施放的技能");
            if (talent.after().stream().noneMatch(pre -> pre.talent().equals(changed.id()))) throw bad("talents." + talent.id() + ".after", "變招要先學會它改變的技能，加上 " + changed.id());
        }
        for (String id : talents.keySet()) acyclic(talents, id, new HashSet<>());
        return new TalentTree(branch, version, focus, signature, talents);
    }

    public static Talent skill(String id, ConfigurationSection s) { return skill(id, s, Scaling.BEST); }
    /**
     * A skill that belongs to no tree, such as that of a race or a weapon: one rank, no place in a menu, no conditions.
     * @param usual the attributes it grows with unless it names others
     */
    public static Talent skill(String id, ConfigurationSection s, Scaling usual) {
        for (String key : s.getKeys(false)) if (!SKILL_KEYS.contains(key)) throw bad(id + "." + key, stranger(SKILL_KEYS));
        return new Talent(id, text(s, "name"), lines(s, "text"), TalentType.ACTIVE, s.contains("kind") ? kind(s) : "", null, 1, 0, item(s, "icon"), 0, List.of(),
                number(s, "cooldown", .5, 300), number(s, "mana", 0, 200), ranked(s, "power", 1), values(s, 1), "", scaling(s, usual));
    }
    public static Talent part(String id, String icon, ConfigurationSection s) { return part(id, icon, s, Scaling.BEST); }
    /** What a second press of such a skill does. It has numbers of its own, but no price and no cooldown. */
    public static Talent part(String id, String icon, ConfigurationSection s, Scaling usual) {
        for (String key : s.getKeys(false)) if (!PART_KEYS.contains(key)) throw bad(id + "." + key, stranger(PART_KEYS));
        return new Talent(id, text(s, "name"), lines(s, "text"), TalentType.ACTIVE, s.contains("kind") ? kind(s) : "", null, 1, 0, icon, 0, List.of(), 0, 0, ranked(s, "power", 1), values(s, 1), "", scaling(s, usual));
    }
    /** What is always on, such as the nature of a race. */
    public static Talent trait(String id, ConfigurationSection s) {
        for (String key : s.getKeys(false)) if (!TRAIT_KEYS.contains(key)) throw bad(id + "." + key, stranger(TRAIT_KEYS));
        return new Talent(id, text(s, "name"), lines(s, "text"), TalentType.PASSIVE, "", null, 1, 0, item(s, "icon"), 0, List.of(), 0, 0, new double[0], values(s, 1));
    }
    /** A section under a name of its own, for messages, without the keys that somebody else reads. */
    public static ConfigurationSection copy(ConfigurationSection from, String name, String... without) {
        ConfigurationSection copy = new MemoryConfiguration().createSection(name);
        for (String key : from.getKeys(false)) if (!List.of(without).contains(key)) copy.set(key, from.get(key));
        return copy;
    }
    private static Map<String, double[]> values(ConfigurationSection s, int ranks) {
        Map<String, double[]> values = new LinkedHashMap<>();
        var numbers = s.getConfigurationSection("values");
        if (numbers != null) for (String key : numbers.getKeys(false)) values.put(key, ranked(numbers, key, ranks));
        return values;
    }
    private static Talent talent(TalentBranch branch, String id, ConfigurationSection s) {
        for (String key : s.getKeys(false)) if (!KEYS.contains(key)) throw bad(id + "." + key, stranger(KEYS));
        TalentType type;
        try { type = TalentType.valueOf(s.getString("type", "").toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException error) { throw bad(id + ".type", "要寫 active、ultimate 或 passive，現在是「" + s.getString("type", "") + "」"); }
        int ranks = (int) number(s, "max-rank", 1, 5);
        List<Talent.Prerequisite> after = new ArrayList<>();
        for (String entry : s.getStringList("after")) {
            String[] parts = entry.split(":");
            try { after.add(new Talent.Prerequisite(parts[0].trim(), parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 1)); }
            catch (NumberFormatException error) { throw bad(id + ".after", "要寫成 代號 或 代號:等級，現在是「" + entry + "」"); }
        }
        boolean active = type.castable();
        if (!active) for (String key : List.of("kind", "cooldown", "mana", "power", "stats")) if (s.contains(key)) throw bad(id + "." + key, "被動天賦用不到，拿掉");
        if (active && s.contains("changes")) throw bad(id + ".changes", "只有被動天賦能改變別的技能");
        return new Talent(id, text(s, "name"), lines(s, "text"), type, active ? kind(s) : "", branch, ranks, (int) number(s, "slot", 0, 53), item(s, "icon"),
                s.contains("points") ? (int) number(s, "points", 0, 59) : 0, after,
                active ? number(s, "cooldown", .5, 300) : 0, active ? number(s, "mana", 0, 200) : 0,
                active ? ranked(s, "power", ranks) : new double[0], values(s, ranks), s.contains("changes") ? text(s, "changes") : "", scaling(s, Scaling.BEST));
    }
    /** The two attributes of a mixed skill, or the usual ones when it names none. */
    private static Scaling scaling(ConfigurationSection s, Scaling usual) { return s.contains("stats") ? scaling(s, "stats") : usual; }
    /** Two attributes by name, such as [magic, spirit]. */
    public static Scaling scaling(ConfigurationSection s, String key) {
        List<Stat> stats = new ArrayList<>();
        for (String word : s.getStringList(key)) {
            Stat stat = Stat.find(word);
            if (stat == null) throw bad(at(s, key), "沒有「" + word + "」這種屬性。可以寫的是 " + Stat.names());
            stats.add(stat);
        }
        if (stats.isEmpty()) throw bad(at(s, key), "要寫成 [屬性, 屬性] 的樣子。可以寫的是 " + Stat.names());
        try { return new Scaling(stats); }
        catch (IllegalArgumentException error) { throw bad(at(s, key), error.getMessage()); }
    }
    private static void acyclic(Map<String, Talent> talents, String id, Set<String> path) {
        if (!path.add(id)) throw bad("talents." + id + ".after", "前置天賦繞成一圈，永遠學不到");
        for (var pre : talents.get(id).after()) acyclic(talents, pre.talent(), path);
        path.remove(id);
    }
    /** One number for every rank, or a single number shared by all of them. */
    private static double[] ranked(ConfigurationSection s, String key, int ranks) {
        Object raw = s.get(key);
        List<?> list = raw instanceof List<?> many ? many : raw == null ? List.of() : List.of(raw);
        if (list.size() != 1 && list.size() != ranks) throw bad(at(s, key), ranks == 1 ? "要寫一個數字" : "要寫一個數字，或一級一個共 " + ranks + " 個");
        double[] result = new double[list.size()];
        for (int i = 0; i < result.length; i++) {
            if (!(list.get(i) instanceof Number n) || !Double.isFinite(n.doubleValue())) throw bad(at(s, key), "要寫數字，現在是「" + list.get(i) + "」");
            result[i] = n.doubleValue();
        }
        return result;
    }
    private static double number(ConfigurationSection s, String key, double min, double max) {
        if (!(s.get(key) instanceof Number n)) throw bad(at(s, key), s.contains(key) ? "要寫數字，現在是「" + s.get(key) + "」" : "沒有寫");
        double value = n.doubleValue();
        if (!Double.isFinite(value) || value < min || value > max) throw bad(at(s, key), "要在 " + Explain.plain(min) + " 到 " + Explain.plain(max) + " 之間，現在是 " + Explain.plain(value));
        return value;
    }
    private static String text(ConfigurationSection s, String key) {
        String value = s.getString(key);
        if (value == null || value.isBlank()) throw bad(at(s, key), "沒有寫");
        return value;
    }
    private static String kind(ConfigurationSection s) {
        String kind = text(s, "kind");
        if (kind.length() > 4) throw bad(at(s, "kind"), "最多 4 個字，現在是「" + kind + "」");
        return kind;
    }
    private static List<String> lines(ConfigurationSection s, String key) {
        List<String> lines = s.getStringList(key);
        if (lines.isEmpty() || lines.size() > 8) throw bad(at(s, key), "要寫 1 到 8 行，現在有 " + lines.size() + " 行");
        return lines;
    }
    private static String item(ConfigurationSection s, String key) {
        Material material = Material.matchMaterial(s.getString(key, ""));
        if (material == null || material.isAir()) throw bad(at(s, key), s.contains(key) ? "沒有「" + s.getString(key) + "」這種物品" : "沒有寫");
        return material.name();
    }
    private static String stranger(Set<String> known) { return "沒有這個欄位。可以寫的是 " + String.join("、", new TreeSet<>(known)); }
    private static String at(ConfigurationSection s, String key) { return s.getCurrentPath() == null || s.getCurrentPath().isEmpty() ? key : s.getCurrentPath() + "." + key; }
    static IllegalArgumentException bad(String path, String reason) { return new IllegalArgumentException(path + "：" + reason); }
}
