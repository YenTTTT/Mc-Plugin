package com.customrpg.equipment;

import com.customrpg.items.weapon.Fields;
import com.customrpg.items.weapon.Pieces;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.configuration.ConfigurationSection;

import java.util.*;

/** What a set or an accessory does: the kind and its numbers. */
public record GearEffect(GearKind kind, Map<String, Double> values) {
    public GearEffect { values = Map.copyOf(values); }

    public static GearEffect parse(ConfigurationSection root, String field) {
        ConfigurationSection section = root.getConfigurationSection(field);
        if (section == null) throw Fields.bad(field, "要寫成 {type: …} 的樣子");
        GearKind kind = Fields.choice(section, field + ".", "type", GearKind.class, List.of(GearKind.values()));
        List<String> known = new ArrayList<>(List.of("type"));
        kind.keys.forEach(key -> known.add(key.name()));
        Fields.only(section, field, known);
        Map<String, Double> values = new LinkedHashMap<>();
        for (var key : kind.keys) if (!key.optional() || section.contains(key.name()))
            values.put(key.name(), Fields.number(section, field + ".", key.name(), key.min(), key.max()));
        return new GearEffect(kind, values);
    }

    public double value(String key) { return values.getOrDefault(key, 0.0); }
    public boolean has(String key) { return values.containsKey(key); }
    public int count(String key) { return (int) Math.round(value(key)); }
    /** A value given in seconds. */
    public int ticks(String key) { return (int) Math.round(value(key) * 20); }
    public String text() { return Pieces.plain(kind.text, this::value); }
    public List<Component> lines(TextColor body, TextColor number) { return Pieces.lines(kind.text, this::value, body, number); }
}
