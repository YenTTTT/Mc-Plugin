package com.customrpg.testing;

import com.customrpg.vfx.VfxRuntime.Look;
import org.bukkit.*;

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
    /** Null when the look can exist. Block states are only checked by name; the picture sheets check the rest. */
    public static String unknown(Look look) {
        if (look.kind() != Look.Kind.BLOCK && look.kind() != Look.Kind.ITEM) return null;
        Material material = Material.matchMaterial(look.id().replaceAll("\\[.*", ""));
        boolean fits = material != null && (look.kind() == Look.Kind.ITEM || material.isBlock());
        return fits ? null : look.kind() + " " + look.id();
    }
}
