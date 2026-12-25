package com.customrpg.talents.series.storm;

import com.customrpg.vfx.VfxRuntime.Look;

/** The two signs of electricity. Yellow always means plus and cyan always means minus, in every effect and text. */
enum Pole {
    PLUS("＋", "§e", "gold_block", "yellow_stained_glass", "yellow_glazed_terracotta", "raw_gold_block"),
    MINUS("－", "§b", "diamond_block", "light_blue_stained_glass", "waxed_oxidized_copper", "warped_wart_block");

    final String text;
    /** Bright carries current, glow surrounds it, metal is what magnets and rods are made of, dim has just burnt out. */
    final Look bright, glow, metal, dim;
    Pole(String text, String tint, String bright, String glow, String metal, String dim) {
        this.text = tint + text;
        this.bright = Look.block(bright); this.glow = Look.block(glow); this.metal = Look.block(metal); this.dim = Look.block(dim);
    }
    Pole other() { return this == PLUS ? MINUS : PLUS; }
}
