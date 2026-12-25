package com.customrpg.items.weapon;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.configuration.ConfigurationSection;

import java.util.*;

/** What one weapon does by itself: the kind and its numbers. Crafted gear may carry one as well. */
public record WeaponEffect(EffectKind kind, Map<String, Double> values, Prey prey) {
    public WeaponEffect { values = Map.copyOf(values); }

    public static WeaponEffect of(EffectKind kind, Map<String, Double> values) {
        var section = new org.bukkit.configuration.MemoryConfiguration();
        section.set("type", kind.name());
        values.forEach(section::set);
        return parse(section);
    }
    public static WeaponEffect parse(ConfigurationSection section) {
        EffectKind kind = Fields.choice(section, "effect.", "type", EffectKind.class, List.of(EffectKind.values()));
        List<String> known = new ArrayList<>(List.of("type"));
        kind.keys.forEach(key -> known.add(key.name()));
        if (kind == EffectKind.HUNTER) known.add("prey");
        Fields.only(section, "effect", known);
        Map<String, Double> values = new LinkedHashMap<>();
        for (var key : kind.keys) if (!key.optional() || section.contains(key.name()))
            values.put(key.name(), Fields.number(section, "effect.", key.name(), key.min(), key.max()));
        if (kind == EffectKind.BURN && values.containsKey("burst") && !values.keySet().containsAll(Set.of("burst-power", "burst-radius")))
            throw Fields.bad("effect.burst", "還要寫 burst-power 和 burst-radius");
        return new WeaponEffect(kind, values, kind == EffectKind.HUNTER ? Fields.choice(section, "effect.", "prey", Prey.class, List.of(Prey.values())) : null);
    }

    public double value(String key) { return values.getOrDefault(key, 0.0); }
    public boolean has(String key) { return values.containsKey(key); }
    public int count(String key) { return (int) Math.round(value(key)); }
    /** A value given in seconds. */
    public int ticks(String key) { return (int) Math.round(value(key) * 20); }

    /** The sentence on the item, with the numbers of this weapon. */
    public String text() { return Pieces.plain(template(), this::value); }
    List<Component> lines(TextColor body, TextColor number) { return Pieces.lines(template(), this::value, body, number); }
    private String template() { return prey == null ? kind.text : kind.text.replace("{prey}", prey.label); }
    /** Whether the item has to explain what 100% means. */
    boolean deals() { return kind.text.contains("傷害"); }
}
