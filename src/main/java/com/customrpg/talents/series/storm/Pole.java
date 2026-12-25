package com.customrpg.talents.series.storm;

import com.customrpg.vfx.VfxRuntime.Look;

/** The two signs of electricity. Yellow always means plus and cyan always means minus, in every effect and text. */
enum Pole {
    PLUS("＋", "§e", "gold_block", "yellow_stained_glass", "yellow_glazed_terracotta", "raw_gold_block", "raw_gold_block", "ochre_froglight"),
    MINUS("－", "§b", "diamond_block", "light_blue_stained_glass", "waxed_oxidized_copper", "warped_wart_block", "waxed_oxidized_copper", "sea_lantern");

    final String text;
    /** Bright carries current, glow surrounds it, metal is what magnets and rods are made of, dim has just burnt out, calm waits for current, pale is a cloud lit from within. */
    final Look bright, glow, metal, dim, calm, pale;
    Pole(String text, String tint, String bright, String glow, String metal, String dim, String calm, String pale) {
        this.text = tint + text;
        this.bright = Look.block(bright); this.glow = Look.block(glow); this.metal = Look.block(metal); this.dim = Look.block(dim); this.calm = Look.block(calm); this.pale = Look.block(pale);
    }
    Pole other() { return this == PLUS ? MINUS : PLUS; }
}
