package com.customrpg.talents.series;

import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.vfx.VfxSheet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.*;

/**
 * What a caster still sees of a fight at arm's length. Not part of a normal build:
 * mvn -o -q test -Dtest=EyeReport -Deyes=all -Dvfx.textures=&lt;unpacked minecraft-assets folder&gt;   (-Deyes=fire,dark for some branches)
 * One line for every skill: how much of the picture and of its middle is hidden by effects closer than two blocks, and for how many ticks.
 */
@EnabledIfSystemProperty(named = "eyes", matches = ".+")
class EyeReport {
    private static final double NEAR = 2;
    private record Line(String id, String name, double whole, double middle, int blind, int narrow, int ticks) {}

    @Test void report() {
        String wanted = System.getProperty("eyes");
        List<Line> lines = new ArrayList<>();
        for (TalentBranch branch : TalentBranch.values()) {
            if (!wanted.equals("all") && !List.of(wanted.toUpperCase(Locale.ROOT).split(",")).contains(branch.name())) continue;
            for (Talent talent : Arena.bundled(branch).talents().values()) if (talent.type().castable()) lines.add(watch(branch, talent));
        }
        lines.sort(Comparator.comparingInt((Line line) -> -line.blind).thenComparingDouble(line -> -line.middle));
        for (Line line : lines) System.out.printf(Locale.ROOT, "EYES %-22s %-7s middle hidden %3.0f%% at most, more than a third for %2d ticks | picture %3.0f%%, more than half for %2d ticks | of %d%n",
                line.id, line.name, line.middle * 100, line.blind, line.whole * 100, line.narrow, line.ticks);
    }
    /** One enemy within reach of a sword, two behind it. */
    static Arena close(TalentBranch branch) {
        Arena arena = Arena.of(branch);
        arena.lookAt(arena.foe(0, 2.8)); arena.foe(1.6, 4); arena.foe(-1.6, 4.5);
        return arena;
    }
    private static Line watch(TalentBranch branch, Talent talent) {
        Arena arena = close(branch);
        Arena.Fighter foe = arena.fighters.stream().filter(f -> !(f.body instanceof org.bukkit.entity.Player)).findFirst().orElseThrow();
        if (!SeriesContractTest.prepared(arena, talent.id())) return new Line(talent.id(), talent.name(), -1, -1, 0, 0, 0);
        arena.keepFrames = true;
        double whole = 0, middle = 0; int blind = 0, narrow = 0, ticks = talent.ultimate() ? 260 : 100;
        for (int i = 0; i < ticks; i++) {
            arena.lookAt(foe);
            if (i % 10 == 5) arena.strike(foe);
            if (talent.ultimate() && i % 30 == 20) arena.press(i / 30 % 4);
            // Whatever a second press does stands before the same eyes.
            if (!talent.ultimate() && i % 30 == 24 && arena.open(talent.id())) arena.again(talent.id());
            arena.tick(1);
            double[] hidden = VfxSheet.hidden(arena.frames.getLast(), Arena.FLOOR, NEAR);
            whole = Math.max(whole, hidden[0]); middle = Math.max(middle, hidden[1]);
            if (hidden[0] > .5) narrow++;
            if (hidden[1] > 1 / 3.0) blind++;
        }
        return new Line(talent.id(), talent.name(), whole, middle, blind, narrow, ticks);
    }
}
