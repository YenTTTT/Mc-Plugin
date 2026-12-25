package com.customrpg.crown.travel;

import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Pictures of journeys, seals and the two scenes: target/vfx-sheets/travel. */
@EnabledIfSystemProperty(named = "vfx.sheets", matches = "crown-core")
class TravelSheets {
    private static Effect prop(int ticks, String block, V size, V at) {
        return new Effect() {
            @Override public int duration() { return ticks; }
            @Override public double extent() { return 30; }
            @Override public void frame(int age, Canvas canvas) { canvas.model(0, Look.block(block).shaded(), at, size, Quat.IDENTITY); }
        };
    }
    @Test void pictures() throws Exception {
        Effect person = prop(30, "white_wool", new V(.5, 1.8, .3), new V(0, .9, 0));
        HallSheets.sheet("travel", "depart", "front", TravelVfx.depart(), person, 6, 16, 26, 34, 38, 43);
        HallSheets.sheet("travel", "arrive", "front", TravelVfx.arrive(), person, 3, 8, 13, 30);
        HallSheets.sheet("travel", "boat", "side", TravelVfx.boat(false), person, 4, 14, 26, 44);
        HallSheets.sheet("travel", "lamps", "", TravelVfx.lamps(), person, 6, 18, 32, 42);
        HallSheets.sheet("travel", "sealed", "front", TravelVfx.sealed(), null, 5, 13, 18, 30);
        HallSheets.sheet("travel", "opened", "front", TravelVfx.opened(), null, 12, 30, 46, 56);
        HallSheets.sheet("travel", "awakening", "front", SceneVfx.awakening(), prop(140, "cobbled_deepslate", new V(3, 5, 3), new V(0, 2.5, 0)), 12, 24, 31, 42, 56, 90);
        HallSheets.sheet("travel", "crown", "", SceneVfx.crown(16, 10.4), prop(330, "chiseled_stone_bricks", new V(1, 3, 1), new V(-10.4, 1.5, 0)), 20, 90, 160, 215, 260, 290, 310);
    }
}
