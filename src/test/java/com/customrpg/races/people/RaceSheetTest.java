package com.customrpg.races.people;

import com.customrpg.races.RaceStage;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

/**
 * Draws the racial skills for the eye. Not part of a normal build:
 * -Dtest=RaceSheetTest#draw -Dvfx.sheets=race -Drace.skills=id:0,5,10;id:0,5,10:side   (id, the ticks to draw, and the view: side|top|front|back|eye)
 * -Drace.again=12,30 presses again at these ticks after the cast. -Drace.fight=true: the player keeps striking. -Dvfx.close=true: the enemy stands within reach of a sword.
 * -Dtest=RaceSheetTest#scenes -Dvfx.sheets=race -Drace=human [-Dvfx.view=side] draws the demonstrations of the menu.
 * -Dtest=RaceSheetTest#eyes -Dvfx.sheets=race [-Drace=human,elf] says how much of the player's view each skill hides.
 */
@EnabledIfSystemProperty(named = "vfx.sheets", matches = "race")
class RaceSheetTest {
    static Stream<String> wanted() { return Arrays.stream(System.getProperty("race.skills", "orc_roar:2,6,12,16").split(";")); }
    static List<String> skills() { return RaceStage.skills(); }

    @ParameterizedTest @MethodSource("wanted") void draw(String order) {
        String[] parts = order.split(":"); int[] ticks = Arrays.stream(parts[1].split(",")).mapToInt(Integer::parseInt).toArray();
        List<Integer> again = Arrays.stream(System.getProperty("race.again", "").split(",")).filter(s -> !s.isBlank()).map(s -> Integer.parseInt(s.trim())).toList();
        RaceStage stage = new RaceStage(RaceStage.raceOf(parts[0])); Arena arena = stage.arena; boolean close = Boolean.getBoolean("vfx.close"), fight = Boolean.getBoolean("race.fight");
        var foe = close ? arena.foe(0, 2.8) : arena.foe(0, 5); arena.foe(close ? 1.6 : 1.8, close ? 4 : 6.5); arena.foe(close ? -1.6 : -2, 4.5); arena.friend(-1.5, -1);
        arena.lookAt(foe); arena.keepFrames = true;
        if (!stage.cast(parts[0])) System.out.println(parts[0] + " does not start: " + arena.messages);
        for (int i = 0; i <= ticks[ticks.length - 1]; i++) {
            if (again.contains(i)) { arena.lookAt(foe); System.out.println(parts[0] + " again at " + i + ": " + stage.again(parts[0])); }
            if (fight && i % 10 == 5) arena.strike(foe);
            arena.tick(1);
        }
        arena.picture("race", parts[0] + (again.isEmpty() ? "" : "_again"), parts.length > 2 ? parts[2] : "", ticks);
    }
    @ParameterizedTest @MethodSource("skills") void scenes(String id) throws Exception {
        String view = System.getProperty("vfx.view", ""); var preview = new RaceStage(RaceStage.raceOf(id)).skills.preview(RaceStage.skill(id));
        var recorder = new VfxSheet.Recorder(); var runtime = new VfxRuntime(recorder, VfxRuntime.Limits.defaults(), () -> 0);
        runtime.play(id, new VfxRuntime.Pose(UUID.randomUUID(), UUID.randomUUID(), V.ZERO, V.FORWARD, 0, null), VfxRuntime.Mode.PREVIEW, preview.effect(), 42, false, 0, 2);
        List<VfxSheet.Frame> drawn = new ArrayList<>();
        for (int i = 0; i < preview.effect().duration(); i++) { runtime.tick(); drawn.add(recorder.capture(List.of())); }
        VfxSheet.write(Path.of("target/vfx-sheets/race", id + "_scene" + (view.isBlank() ? "" : "_" + view) + ".png"), id + " " + RaceStage.skill(id).name(), drawn, null, view, 0);
        if (!VfxSheet.unknownShapes().isEmpty()) System.out.println("no model for " + VfxSheet.unknownShapes());
    }
    /** One enemy within reach of a sword and two behind it; the second press comes after 24 ticks and every 30 from then on. */
    @Test void eyes() {
        record Line(String id, String name, Eyes seen) {}
        List<Line> lines = new ArrayList<>();
        for (String id : skills()) {
            RaceStage stage = new RaceStage(RaceStage.raceOf(id)); Arena arena = stage.arena; var foe = arena.foe(0, 2.8); arena.foe(1.6, 4); arena.foe(-1.6, 4.5); arena.lookAt(foe);
            if (!stage.cast(id)) { System.out.println(id + " does not start: " + arena.messages); continue; }
            lines.add(new Line(id, RaceStage.skill(id).name(), Eyes.watch(arena, 140, i -> { arena.lookAt(foe); if (i % 10 == 5) arena.strike(foe); if (i % 30 == 24) stage.again(id); })));
        }
        lines.sort(Comparator.comparingInt((Line line) -> -line.seen.blind()).thenComparingDouble(line -> -line.seen.middle()));
        for (Line line : lines) System.out.println(line.seen.line(line.id, line.name));
    }
}
