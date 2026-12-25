package com.customrpg.items.weapon;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

/** The two colours and the block that everything a weapon shows is made of. */
public record WeaponTheme(int color, int accent, String block) {
    public static final WeaponTheme PLAIN = new WeaponTheme(0xC9D2DC, 0xFFFFFF, "iron_block");

    static WeaponTheme parse(ConfigurationSection section) {
        Fields.only(section, "theme", "color", "accent", "block");
        String block = section.getString("block", "");
        Material material = Material.matchMaterial(block);
        if (material == null || !material.isBlock()) throw Fields.bad("theme.block", "沒有「" + block + "」這種方塊");
        return new WeaponTheme(color(section, "color"), color(section, "accent"), material.name().toLowerCase(java.util.Locale.ROOT));
    }
    private static int color(ConfigurationSection section, String key) {
        String text = section.getString(key, "");
        if (!text.matches("#[0-9A-Fa-f]{6}")) throw Fields.bad("theme." + key, "顏色要寫成 '#RRGGBB'（要加引號），現在是「" + text + "」");
        return Integer.parseInt(text.substring(1), 16);
    }
    /** The main colour with an opacity, for translucent panels. */
    public int color(int alpha) { return alpha << 24 | color; }
    public int accent(int alpha) { return alpha << 24 | accent; }
}
