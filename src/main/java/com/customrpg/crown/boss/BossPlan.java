package com.customrpg.crown.boss;

import com.customrpg.mobs.combat.Theme;
import com.customrpg.utils.Explain;
import org.bukkit.configuration.ConfigurationSection;

import java.util.*;
import java.util.random.RandomGenerator;

/**
 * What crown/bosses.yml says about one boss: its place, its numbers, its words and its spoils.
 *
 * @param center null when the fight is centred where the map puts the boss
 * @param wake   who comes this close to the middle wakes it
 * @param phases shares of health at which a new phase begins, from high to low
 * @param enrage ticks until it loses its patience
 * @param damage factor on all its damage
 * @param pace   factor on its pauses; below 1 it hurries
 * @param adds   helpers at once
 * @param bonus  extra damage it takes while it is open
 */
public record BossPlan(String id, double[] center, double radius, double wake, List<Double> phases, int enrage, double damage, double pace, int adds, double bonus,
                       Theme theme, Map<String, Attack.Numbers> attacks, Map<String, Double> numbers, Map<String, List<String>> lines, Loot loot) {
    /** Words every fight needs. Phases have their own, {@code phase2} and so on, when they want any. */
    static final List<String> WORDS = List.of("hint", "opening", "enrage", "reset", "end");

    /** @return the plans by boss; whatever is broken goes to the list and the rest still works */
    static Map<String, BossPlan> read(ConfigurationSection file, List<String> errors) {
        Map<String, BossPlan> plans = new LinkedHashMap<>();
        var bosses = file.getConfigurationSection("bosses");
        if (bosses == null) { errors.add("crown/bosses.yml 少了 bosses，沒有首領會出現"); return plans; }
        for (String id : bosses.getKeys(false)) {
            try { plans.put(id, parse(id, Objects.requireNonNull(bosses.getConfigurationSection(id), "底下沒有內容"), file.getConfigurationSection("chances"))); }
            catch (RuntimeException broken) { errors.add("crown/bosses.yml 的 bosses." + id + "：" + Explain.why(broken)); }
        }
        return plans;
    }
    private static BossPlan parse(String id, ConfigurationSection yaml, ConfigurationSection chances) {
        var middle = yaml.getDoubleList("arena.center");
        if (!middle.isEmpty() && middle.size() != 2) throw new IllegalArgumentException("arena.center 要寫成 [x, z]");
        var phases = yaml.getDoubleList("phases");
        double last = 1;
        for (double share : phases) { if (!(share > 0 && share < last)) throw new IllegalArgumentException("phases 要一個比一個小，都在 0 和 1 之間，現在是 " + phases); last = share; }
        Map<String, Attack.Numbers> attacks = new LinkedHashMap<>();
        for (String name : keys(yaml, "attacks")) {
            try { attacks.put(name, attack(yaml.getConfigurationSection("attacks." + name))); }
            catch (RuntimeException broken) { throw new IllegalArgumentException("attacks." + name + "：" + Explain.why(broken)); }
        }
        Map<String, Double> numbers = new LinkedHashMap<>();
        for (String name : keys(yaml, "numbers")) numbers.put(name, yaml.getDouble("numbers." + name));
        Map<String, List<String>> lines = new LinkedHashMap<>();
        for (String name : keys(yaml, "lines")) {
            var words = yaml.isList("lines." + name) ? yaml.getStringList("lines." + name) : List.of(yaml.getString("lines." + name, ""));
            lines.put(name, List.copyOf(words));
        }
        for (String name : WORDS) if (lines.getOrDefault(name, List.of()).isEmpty()) throw Explain.missing("lines." + name);
        return new BossPlan(id, middle.isEmpty() ? null : new double[]{middle.get(0), middle.get(1)}, range(yaml, "arena.radius", 0, 0, 30), range(yaml, "wake", 14, 4, 30),
                List.copyOf(phases), seconds(yaml, "enrage", 360), range(yaml, "damage", 1, .1, 5), range(yaml, "pace", 1, .3, 3), (int) range(yaml, "adds", 4, 0, 12),
                range(yaml, "bonus", .25, 0, 1), Theme.parse(yaml.getConfigurationSection("theme")),
                Collections.unmodifiableMap(attacks), Collections.unmodifiableMap(numbers), Collections.unmodifiableMap(lines), Loot.parse(yaml.getConfigurationSection("loot"), chances));
    }
    private static Attack.Numbers attack(ConfigurationSection yaml) {
        if (yaml == null) throw new IllegalArgumentException("底下沒有內容");
        return new Attack.Numbers(yaml.getDouble("k", 1), seconds(yaml, "windup", 1.2), seconds(yaml, "cooldown", 0), seconds(yaml, "rest", .8), yaml.getInt("weight", 1),
                yaml.getDouble("near"), yaml.getDouble("far", 60), yaml.getInt("from", 1), yaml.getInt("until", 9));
    }
    private static Set<String> keys(ConfigurationSection yaml, String path) {
        var section = yaml.getConfigurationSection(path);
        return section == null ? Set.of() : section.getKeys(false);
    }
    private static int seconds(ConfigurationSection yaml, String path, double fallback) { return (int) Math.round(yaml.getDouble(path, fallback) * 20); }
    private static double range(ConfigurationSection yaml, String path, double fallback, double least, double most) {
        double value = yaml.getDouble(path, fallback);
        Attack.Numbers.between(path, value, least, most);
        return value;
    }

    Attack.Numbers attack(String name) {
        var found = attacks.get(name);
        if (found == null) throw new IllegalArgumentException("crown/bosses.yml 少了 bosses." + id + ".attacks." + name);
        return found;
    }
    double number(String name) {
        var found = numbers.get(name);
        if (found == null) throw new IllegalArgumentException("crown/bosses.yml 少了 bosses." + id + ".numbers." + name);
        return found;
    }
    /** One of the lines under that name, or null when there is none left. Nobody repeats what they have said in this fight; what the storyteller explains may be told again. */
    String line(String name, Set<String> heard, RandomGenerator random) {
        var words = lines.getOrDefault(name, List.of()).stream().filter(line -> !line.startsWith("「") || !heard.contains(line)).toList();
        return words.isEmpty() ? null : words.get(random.nextInt(words.size()));
    }
}
