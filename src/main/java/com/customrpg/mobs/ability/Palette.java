package com.customrpg.mobs.ability;

import com.customrpg.mobs.combat.Theme;
import com.customrpg.vfx.VfxRuntime.Look;
import com.customrpg.vfx.VfxShapes.Blade;

import java.util.Map;

/**
 * The colours of one monster as materials. Display models cannot be dyed, so a colour becomes the stained glass and the
 * bright block that come closest to it.
 *
 * @param stone  the block of the monster: whatever is heavy
 * @param glass  its colour, translucent: whatever moves fast or glows
 * @param bright its accent, solid: edges, cores and eyes
 * @param cloth  its colour as wool
 */
record Palette(Theme theme, Look stone, Look glass, Look bright, Look cloth) {
    static final Look DARK = Look.block("polished_blackstone"), WOOD = Look.block("stripped_dark_oak_log[axis=y]");
    private static final Map<String, Integer> GLASS = Map.ofEntries(Map.entry("white", 0xFFFFFF), Map.entry("orange", 0xD87F33), Map.entry("magenta", 0xB24CD8),
            Map.entry("light_blue", 0x6699D8), Map.entry("yellow", 0xE5E533), Map.entry("lime", 0x7FCC19), Map.entry("pink", 0xF27FA5), Map.entry("gray", 0x4C4C4C),
            Map.entry("light_gray", 0x999999), Map.entry("cyan", 0x4C7F99), Map.entry("purple", 0x7F3FB2), Map.entry("blue", 0x334CB2), Map.entry("brown", 0x664C33),
            Map.entry("green", 0x667F33), Map.entry("red", 0x993333), Map.entry("black", 0x191919));
    private static final Map<String, Integer> BRIGHT = Map.ofEntries(Map.entry("snow_block", 0xF9FEFE), Map.entry("quartz_block", 0xEBE5DE), Map.entry("iron_block", 0xDCDCDC),
            Map.entry("ochre_froglight", 0xF5E9B5), Map.entry("shroomlight", 0xF0924A), Map.entry("gold_block", 0xF6D03D), Map.entry("glowstone", 0xC79A5E), Map.entry("orange_concrete", 0xE06101),
            Map.entry("redstone_block", 0xAF1805), Map.entry("pink_concrete", 0xD6658F), Map.entry("magenta_concrete", 0xA9309F), Map.entry("amethyst_block", 0x8561BF), Map.entry("purple_concrete", 0x64209C),
            Map.entry("blue_concrete", 0x2D2F8F), Map.entry("light_blue_concrete", 0x2489C7), Map.entry("blue_ice", 0x74A7FD), Map.entry("packed_ice", 0x8DB4FA), Map.entry("diamond_block", 0x62EDE4),
            Map.entry("sea_lantern", 0xACC7BE), Map.entry("cyan_concrete", 0x157788), Map.entry("emerald_block", 0x2ACB57), Map.entry("lime_concrete", 0x5EA918), Map.entry("slime_block", 0x6FC05B),
            Map.entry("light_gray_concrete", 0x7D7D73), Map.entry("gray_concrete", 0x373A3E), Map.entry("black_concrete", 0x080A0F));

    static Palette of(Theme theme) {
        String dye = nearest(GLASS, theme.color());
        return new Palette(theme, theme.look(), Look.block(dye + "_stained_glass"), Look.block(nearest(BRIGHT, theme.accent())), Look.block(dye + "_wool"));
    }
    private static String nearest(Map<String, Integer> known, int rgb) {
        String best = null;
        double least = Double.MAX_VALUE;
        for (var entry : known.entrySet()) {
            double off = distance(entry.getValue(), rgb);
            if (off < least || off == least && entry.getKey().compareTo(best) < 0) { least = off; best = entry.getKey(); }
        }
        return best;
    }
    private static double distance(int a, int b) {
        double r = (a >> 16 & 255) - (b >> 16 & 255), g = (a >> 8 & 255) - (b >> 8 & 255), l = (a & 255) - (b & 255);
        return r * r + g * g + l * l;
    }
    Blade blade() { return new Blade(stone, bright, DARK, WOOD); }
    /** The block for particles, which need a full name. */
    String dust() { return theme.block(); }
}
