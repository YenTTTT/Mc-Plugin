package com.customrpg.testing;

import com.customrpg.vfx.VfxRuntime.Look;
import org.bukkit.*;
import org.bukkit.block.data.*;
import org.bukkit.block.data.type.*;

import java.lang.reflect.Modifier;
import java.util.*;

/** Names an effect uses that the game does not know. They would fail silently on a server. */
public final class VanillaNames {
    private VanillaNames() {}
    private static Set<String> sounds;
    public static synchronized Set<String> sounds() {
        if (sounds != null) return sounds;
        Set<String> found = new TreeSet<>();
        for (var field : Sound.class.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !Keyed.class.isAssignableFrom(field.getType())) continue;
            try { found.add(((Keyed) field.get(null)).getKey().getKey()); }
            catch (IllegalAccessException impossible) { throw new AssertionError(impossible); }
        }
        return sounds = found;
    }
    private static final Map<Look, Optional<String>> SEEN = new java.util.concurrent.ConcurrentHashMap<>();
    /** Null when the look can exist. */
    public static String unknown(Look look) { return look.kind() == Look.Kind.ACTOR ? com.customrpg.vfx.Costume.of(look.id()) == null ? "ACTOR " + look.id() : null : look.kind() != Look.Kind.BLOCK && look.kind() != Look.Kind.ITEM ? null : SEEN.computeIfAbsent(look, any -> Optional.ofNullable(judge(any))).orElse(null); }
    private static String judge(Look look) {
        String[] parts = look.id().split("\\[", 2); Material material = Material.matchMaterial(parts[0]);
        boolean fits = material != null && (look.kind() == Look.Kind.ITEM ? parts.length == 1 : material.isBlock() && (parts.length == 1 || parts[1].endsWith("]") && states(material, parts[1].substring(0, parts[1].length() - 1))));
        return fits ? null : look.kind() + " " + look.id();
    }
    /** Which kinds of blocks have a property. A property that is missing here counts as wrong until somebody adds it. */
    private static final Map<String, List<Class<?>>> OWNERS = new HashMap<>();
    private static final Map<String, String> VALUES = Map.of("axis", "[xyz]", "facing", "north|south|east|west|up|down", "type", "top|bottom|double|single|left|right|normal|sticky", "half", "upper|lower|top|bottom", "attachment", "floor|ceiling|single_wall|double_wall");
    static {
        List<Class<?>> sides = List.of(MultipleFacing.class, Wall.class, RedstoneWire.class);
        for (String side : List.of("north", "south", "east", "west", "up", "down")) OWNERS.put(side, sides);
        OWNERS.putAll(Map.ofEntries(Map.entry("axis", List.of(Orientable.class)), Map.entry("facing", List.of(Directional.class)), Map.entry("lit", List.of(Lightable.class)), Map.entry("hanging", List.of(Hangable.class)), Map.entry("powered", List.of(Powerable.class)),
                Map.entry("candles", List.of(Candle.class)), Map.entry("type", List.of(Slab.class, Chest.class, TechnicalPiston.class)), Map.entry("persistent", List.of(Leaves.class)), Map.entry("honey_level", List.of(Beehive.class)), Map.entry("half", List.of(Bisected.class)),
                Map.entry("bites", List.of(Cake.class)), Map.entry("attachment", List.of(Bell.class)), Map.entry("age", List.of(Ageable.class)), Map.entry("open", List.of(Openable.class)), Map.entry("rotation", List.of(Rotatable.class)), Map.entry("layers", List.of(Snow.class)), Map.entry("level", List.of(Levelled.class))));
    }
    private static boolean states(Material block, String states) {
        for (String state : states.split(",")) {
            String[] pair = state.split("=", 2);
            if (pair.length < 2 || !pair[1].matches(VALUES.getOrDefault(pair[0], "true|false|\\d+")) || OWNERS.getOrDefault(pair[0], List.of()).stream().noneMatch(owner -> owner.isAssignableFrom(block.data))) return false;
        }
        return true;
    }
}
