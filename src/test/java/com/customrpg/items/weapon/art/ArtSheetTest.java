package com.customrpg.items.weapon.art;

import com.customrpg.talents.runtime.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.util.*;
import java.util.stream.Stream;

/**
 * Draws the skills for the eye. Not part of a normal build:
 * -Dtest=ArtSheetTest#draw -Dvfx.sheets=weapon -Dweapon.arts=id:0,5,10;id:0,5,10:side   (id, the ticks to draw, and the view: side|top|front|back|eye)
 * -Dweapon.again=12,30 presses again at these ticks after the cast. -Dweapon.fight=true: the holder keeps striking. -Dvfx.close=true: the enemy stands within reach of a sword.
 * -Dtest=ArtSheetTest#eyes -Dvfx.sheets=weapon [-Dweapons=id,id] says how much of the holder's view each skill hides.
 */
@EnabledIfSystemProperty(named = "vfx.sheets", matches = "weapon")
class ArtSheetTest {
    static Stream<String> wanted() { return Arrays.stream(System.getProperty("weapon.arts", "hollow_sword:2,6,12,16").split(";")); }
    @ParameterizedTest @MethodSource("wanted") void draw(String order) {
        String[] parts = order.split(":");
        int[] ticks = Arrays.stream(parts[1].split(",")).mapToInt(Integer::parseInt).toArray();
        List<Integer> again = Arrays.stream(System.getProperty("weapon.again", "").split(",")).filter(s -> !s.isBlank()).map(s -> Integer.parseInt(s.trim())).toList();
        ArtStage stage = new ArtStage(); Arena arena = stage.arena; boolean close = Boolean.getBoolean("vfx.close"), fight = Boolean.getBoolean("weapon.fight");
        var foe = close ? arena.foe(0, 2.8) : arena.foe(0, 5); arena.foe(close ? 1.6 : 1.8, close ? 4 : 6.5); arena.foe(close ? -1.6 : -2, 4.5); arena.friend(-1.5, -1);
        arena.lookAt(foe); arena.keepFrames = true;
        stage.perform(parts[0]);
        for (int i = 0; i <= ticks[ticks.length - 1]; i++) {
            if (again.contains(i)) { arena.lookAt(foe); System.out.println(parts[0] + " again at " + i + ": " + stage.again(parts[0])); }
            if (fight && i % 10 == 5) arena.strike(foe);
            arena.tick(1);
        }
        arena.picture("weapon", parts[0] + (again.isEmpty() ? "" : "_again"), parts.length > 2 ? parts[2] : "", ticks);
    }
    /** One enemy within reach of a sword and two behind it; the second press comes after 24 ticks and every 30 from then on. */
    @Test void eyes() {
        record Line(String id, String name, Eyes seen) {}
        List<Line> lines = new ArrayList<>();
        for (String id : ArtStage.armed()) {
            ArtStage stage = new ArtStage(); Arena arena = stage.arena; var foe = arena.foe(0, 2.8); arena.foe(1.6, 4); arena.foe(-1.6, 4.5); arena.lookAt(foe);
            if (!stage.perform(id)) { System.out.println(id + " does not start"); continue; }
            lines.add(new Line(id, stage.weapon(id).art().skill().name(), Eyes.watch(arena, 140, i -> {
                arena.lookAt(foe); if (i % 10 == 5) arena.strike(foe);
                if (i % 30 == 24) stage.again(id);
            })));
        }
        lines.sort(Comparator.comparingInt((Line line) -> -line.seen.blind()).thenComparingDouble(line -> -line.seen.middle()));
        for (Line line : lines) System.out.println(line.seen.line(line.id, line.name));
    }
}
