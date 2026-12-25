package com.customrpg.mobs;

import com.customrpg.utils.Explain;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import java.util.*;

/**
 * One ability as a monster's data file writes it down:
 * <pre>{type: slam, every: 9, range: [0, 4], windup: 18, damage: 1.4, radius: 3.5}</pre>
 *
 * @param type   which ability, a name the ability registry knows
 * @param every  seconds between two uses
 * @param near   the target must be at least this far away
 * @param far    and at most this far
 * @param windup ticks of warning before it strikes
 * @param damage k of the whole ability against one player, in ordinary hits
 * @param below  only once health has fallen under this share, 1 for always
 * @param values everything else, checked by the ability itself
 */
public record AbilitySpec(String type, double every, double near, double far, int windup, double damage, double below, Map<String, Object> values) {
    private static final Set<String> COMMON = Set.of("type", "every", "range", "windup", "damage", "below");
    public AbilitySpec {
        if (type == null || !type.matches("[a-z][a-z_]*")) throw new IllegalArgumentException(type == null ? "abilities 有一筆少了 type" : "abilities：type 只能用小寫英文和底線，現在是「" + type + "」");
        Explain.within(type + " 的 every", every, 1, 120);
        Explain.within(type + " 的 range", near, 0, 48);
        Explain.within(type + " 的 range", far, Math.max(.5, near), 48);
        Explain.within(type + " 的 windup", windup, 0, 100);
        Explain.within(type + " 的 damage", damage, 0, 6);
        Explain.within(type + " 的 below", below, .01, 1);
        values = Map.copyOf(values);
    }
    public static AbilitySpec parse(Map<?, ?> row) {
        ConfigurationSection section = new MemoryConfiguration().createSection("ability", row);
        List<Double> range = section.getDoubleList("range");
        if (range.size() != 2) throw new IllegalArgumentException((row.get("type") == null ? "abilities 有一筆沒有 type，也" : row.get("type") + " ") + "少了 range，要寫成 [最近, 最遠]");
        Map<String, Object> rest = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) if (!COMMON.contains(key)) rest.put(key, section.get(key));
        return new AbilitySpec(section.getString("type"), section.getDouble("every", 8), range.get(0), range.get(1), section.getInt("windup", 16),
                section.getDouble("damage", 0), section.getDouble("below", 1), rest);
    }

    /** A number of its own, within limits. A missing one is the fallback. */
    public double number(String key, double fallback, double min, double max) {
        Object value = values.get(key);
        if (value == null) return fallback;
        if (!(value instanceof Number number)) throw new IllegalArgumentException(type + " 的 " + key + " 要寫數字，現在是「" + value + "」");
        Explain.within(type + " 的 " + key, number.doubleValue(), min, max);
        return number.doubleValue();
    }
    public int whole(String key, int fallback, int min, int max) { return (int) Math.round(number(key, fallback, min, max)); }
    public String text(String key, String fallback) { return values.containsKey(key) ? String.valueOf(values.get(key)) : fallback; }
    public boolean flag(String key) { return Boolean.TRUE.equals(values.get(key)); }
    /** Complains about anything written that the ability does not know. */
    public void only(String... known) {
        for (String key : values.keySet()) if (!List.of(known).contains(key))
            throw new IllegalArgumentException(type + " 沒有 " + key + " 這個欄位，可以寫的是 " + String.join("、", new TreeSet<>(COMMON)) + (known.length == 0 ? "" : "、" + String.join("、", known)));
    }
}
