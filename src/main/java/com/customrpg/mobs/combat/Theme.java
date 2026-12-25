package com.customrpg.mobs.combat;

import com.customrpg.vfx.VfxRuntime.Look;
import org.bukkit.configuration.ConfigurationSection;

/** The colours and the block that belong to one monster. Its warnings, hits and death all use them. */
public record Theme(int color, int accent, String block) {
    public static final Theme PLAIN = new Theme(0xC8453A, 0xFFE2B8, "deepslate");
    public Theme {
        if (block == null || block.isBlank()) throw new IllegalArgumentException("少了 theme.block");
        color &= 0xFFFFFF;
        accent &= 0xFFFFFF;
    }
    public Look look() { return Look.block(block); }
    /** The main colour with the given opacity, 0 to 255. */
    public int color(int alpha) { return Math.clamp(alpha, 0, 255) << 24 | color; }
    public int accent(int alpha) { return Math.clamp(alpha, 0, 255) << 24 | accent; }

    public static Theme parse(ConfigurationSection section) {
        if (section == null) return PLAIN;
        return new Theme(rgb("theme.color", section.getString("color", "#C8453A")), rgb("theme.accent", section.getString("accent", "#FFE2B8")), section.getString("block", "deepslate"));
    }
    /** @param key where the colour is written, for the complaint */
    public static int rgb(String key, String text) {
        if (text == null || !text.matches("#[0-9A-Fa-f]{6}")) throw new IllegalArgumentException(key + " 要寫成 '#RRGGBB'（要加引號），現在是「" + text + "」");
        return Integer.parseInt(text.substring(1), 16);
    }
}
