package com.customrpg.crown.quest;

import com.customrpg.crown.travel.HallSheets;
import com.customrpg.vfx.VfxMath.V;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;

/** Pictures of the star compass at work: target/vfx-sheets/guide. */
@EnabledIfSystemProperty(named = "vfx.sheets", matches = "crown-core")
class GuideSheets {
    @Test void trail() throws Exception {
        List<V> way = new ArrayList<>();
        for (int i = 0; i < 20; i++) way.add(new V(i < 8 ? 0 : Math.min(i - 7, 5), i > 14 ? Math.min(i - 14, 3) : 0, i));
        HallSheets.sheet("guide", "trail", "back", GuideVfx.trail(way, true), null, 3, 12, 24, 39, 60, 85);
        HallSheets.sheet("guide", "trail_above", "top", GuideVfx.trail(way, true), null, 12, 24, 39, 60);
    }
}
