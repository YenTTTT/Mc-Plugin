package com.customrpg.talents.series.chicken;

import com.customrpg.vfx.VfxRuntime.Look;

import java.util.*;

/** What the capsule machine of the holy hen can give. The machine shows its eggs in this order. */
enum Prize {
    DIVE("神雞天墜", "§f", 0xFFFFFFFF, "white_concrete", 1.2f, 25, true), CHILI("辣椒雞", "§c", 0xFFFF5A48, "red_concrete", .9f, 25, true), GOLD("金蛋", "§6", 0xFFFFC93C, "gold_block", 1.5f, 25, false),
    RAMPAGE("雞群暴走", "§d", 0xFFF07CF0, "magenta_concrete", 1.05f, 15, true), DUD("空蛋", "§7", 0xFFB0B0B0, "gray_concrete", .6f, 10, false);

    final String title, code; final int argb; final Look shell;
    /** Every egg has its own note, so the reel can be played by ear. */
    final float note;
    private final int chance;
    private final boolean hurts;
    Prize(String title, String code, int argb, String shell, float note, int chance, boolean hurts) {
        this.title = title; this.code = code; this.argb = argb; this.shell = Look.block(shell); this.note = note; this.chance = chance; this.hurts = hurts;
    }

    /** What may come after the last one: never the same again, and after a peaceful one something that hurts. */
    static List<Prize> reel(Prize last) { return Arrays.stream(values()).filter(prize -> prize != last && (last == null || last.hurts || prize.hurts)).toList(); }
    /** The luck goes from 0 to 1. */
    static Prize draw(List<Prize> reel, double luck) {
        double left = luck * reel.stream().mapToInt(prize -> prize.chance).sum();
        for (Prize prize : reel) if ((left -= prize.chance) < 0) return prize;
        return reel.getLast();
    }
}
