package com.customrpg.items.weapon.art;

import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.util.Arrays;
import java.util.stream.Stream;

/** Draws the skills for the eye. -Dvfx.sheets=weapon, -Dweapon.arts=id:0,5,10;id:... picks them. */
@EnabledIfSystemProperty(named = "vfx.sheets", matches = "weapon")
class ArtSheetTest {
    static Stream<String> wanted() { return Arrays.stream(System.getProperty("weapon.arts", "hollow_sword:2,6,12,16").split(";")); }
    @ParameterizedTest @MethodSource("wanted") void draw(String order) {
        String[] parts = order.split(":");
        int[] ticks = Arrays.stream(parts[1].split(",")).mapToInt(Integer::parseInt).toArray();
        ArtStage stage = new ArtStage();
        var foe = stage.arena.foe(0, 5); stage.arena.foe(1.8, 6.5); stage.arena.foe(-2, 4.5); stage.arena.friend(-1.5, -1);
        stage.arena.lookAt(foe); stage.arena.keepFrames = true;
        stage.perform(parts[0]); stage.arena.tick(ticks[ticks.length - 1] + 1);
        stage.arena.picture("weapon", parts[0], parts.length > 2 ? parts[2] : "", ticks);
    }
}
