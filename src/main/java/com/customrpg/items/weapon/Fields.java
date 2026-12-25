package com.customrpg.items.weapon;

import org.bukkit.configuration.ConfigurationSection;

import java.util.*;

/** Reads fields of a weapon file. Whatever is wrong is said in the owner's language, with the path that caused it. */
public final class Fields {
    private Fields() {}

    public static IllegalArgumentException bad(String path, String reason) { return new IllegalArgumentException(path + "：" + reason); }
    public static void only(ConfigurationSection section, String path, String... known) { only(section, path, List.of(known)); }
    public static void only(ConfigurationSection section, String path, Collection<String> known) {
        for (String key : section.getKeys(false)) if (!known.contains(key))
            throw bad(path.isEmpty() ? key : path + "." + key, "沒有這個欄位。可以寫的是 " + String.join("、", known));
    }
    public static String text(ConfigurationSection section, String key, int longest) {
        String value = section.getString(key);
        if (value == null || value.isBlank()) throw bad(key, "沒有寫");
        if (value.length() > longest) throw bad(key, "太長了，最多 " + longest + " 個字");
        return value.strip();
    }
    public static double number(ConfigurationSection section, String path, String key, double min, double max) {
        if (!(section.get(key) instanceof Number n)) throw bad(path + key, section.contains(key) ? "要寫數字" : "沒有寫");
        double value = n.doubleValue();
        if (!Double.isFinite(value) || value < min || value > max)
            throw bad(path + key, Pieces.number(value) + " 超出範圍，要在 " + Pieces.number(min) + " 到 " + Pieces.number(max) + " 之間");
        return value;
    }
    public static <T extends Enum<T>> T choice(ConfigurationSection section, String path, String key, Class<T> type, Collection<T> allowed) {
        String word = section.getString(key, "");
        for (T value : allowed) if (value.name().equalsIgnoreCase(word)) return value;
        throw bad(path + key, (word.isEmpty() ? "沒有寫" : "不認識「" + word + "」") + "。可以寫的是 "
                + String.join("、", allowed.stream().map(value -> value.name().toLowerCase(Locale.ROOT)).toList()));
    }
}
