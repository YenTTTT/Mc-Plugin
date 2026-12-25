package com.customrpg.crown.road;

import com.customrpg.crown.travel.HallSheets;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.List;

/** Pictures of what happens beside the road: target/vfx-sheets/road. */
@EnabledIfSystemProperty(named = "vfx.sheets", matches = "crown-road")
class RoadSheets {
    private static final V YOU = new V(0, 0, 4);
    private record Block(String look, V at, V size) {}
    private interface Props { Effect during(int ticks); }
    private static Block person(V at) { return new Block("white_wool", at.add(new V(0, .9, 0)), new V(.5, 1.8, .3)); }
    /** What stands there anyway, for as long as the effect beside it lasts. */
    private static Props props(Block... blocks) {
        return ticks -> new Effect() {
            @Override public int duration() { return ticks; }
            @Override public double extent() { return 30; }
            @Override public void frame(int age, Canvas canvas) { for (int i = 0; i < blocks.length; i++) canvas.model(i, Look.block(blocks[i].look).shaded(), blocks[i].at, blocks[i].size, Quat.IDENTITY); }
        };
    }
    private static Effect live(int ticks, Encounter.Draw draw) { return RoadVfx.live(ticks, () -> false, 0, draw); }
    private static void sheet(String name, String view, Effect effect, Props props, int... wanted) throws Exception { HallSheets.sheet("road", name, view, effect, props == null ? null : props.during(effect.duration()), wanted); }

    @Test void pictures() throws Exception {
        Props fire = props(new Block("campfire", new V(0, .5, 0), new V(1, 1, 1)), person(new V(-1.9, 0, .6)));
        sheet("tale_crown", "front", RoadVfx.figure("crown"), fire, 26, 60, 110, 156);
        sheet("tale_hen", "front", RoadVfx.figure("hen"), fire, 60, 110);
        sheet("tale_boat", "front", RoadVfx.figure("boat"), fire, 60, 110);
        sheet("pot", "front", RoadVfx.pot("carrot", "orange"), fire, 5, 18, 34, 60);
        Props shrine = props(new Block("mossy_stone_bricks", new V(0, .5, 0), new V(3, 1, 3)), new Block("chiseled_stone_bricks", new V(0, 1.5, 0), new V(1, 1, 1)), new Block("stone_bricks", new V(0, 3.7, 0), new V(4, .5, 4)), person(new V(0, 0, 3.4)));
        sheet("offering", "", RoadVfx.offering(new V(0, 0, 3.4)), shrine, 8, 24, 34, 48, 58, 66);
        sheet("bows", "", live(60, RoadVfx.bows(() -> 2)), shrine, 20);
        Props cart = props(new Block("spruce_planks", new V(-.5, 1.5, .5), new V(4, .6, 2)), new Block("hay_block", new V(-1, 2.2, 0), new V(1, 1, 1)), person(new V(1, 0, 4.4)));
        sheet("lift", "front", live(60, (age, canvas) -> PlaceVfx.lifting(canvas, new V(-.4, 0, 2.9), age, age / 55.0)), cart, 2, 22, 36, 54);
        sheet("wheel", "front", PlaceVfx.wheelHome(new V(-.4, 0, 2.9)), cart, 4, 12, 22, 30);
        sheet("ambush", "", PlaceVfx.ambush(List.of(new V(-3, 0, 2), new V(0, 0, 4), new V(3, 0, 2.5))), props(person(new V(0, 0, 6))), 10, 28, 36, 42);
        sheet("gift", "", RoadVfx.gift(V.ZERO, new V(0, 0, 1.8), "bread"), props(person(new V(0, 0, 1.8))), 5, 16, 24, 32);
        Props tower = props(new Block("cauldron", new V(0, 5.6, 0), new V(.95, .6, .95)), new Block("spruce_planks", new V(0, 4.6, 0), new V(5, .8, 5)), person(new V(0, 5, 1.8)));
        sheet("beacon", "", live(60, (age, canvas) -> { RoadVfx.beacon(canvas, age, age < 20 ? .2 : age < 40 ? .6 : 1.1, age >= 20 && age < 40); RoadVfx.answer(canvas, 40, new V(-4, 10, -4), Math.max(0, Math.sin(age * .2)), age); }), tower, 10, 30, 52);
        double[] lift = {0, 1, 0};
        sheet("pots", "front", live(40, (age, canvas) -> { lift[1] = age < 20 ? age / 20.0 : 0; PlaceVfx.pots(canvas, List.of(new V(-1.35, 0, 0), new V(0, 0, 0), new V(1.35, 0, 0)), lift, 1, "emerald", age); }), null, 4, 18, 30);
        Block[] seven = new Block[8];
        for (int i = 0; i < 7; i++) seven[i] = new Block("mossy_cobblestone", Place.stone(i).add(new V(0, 1.5, 0)), new V(1, 3, 1));
        seven[7] = person(new V(0, 0, 2));
        sheet("singing", "", live(40, (age, canvas) -> { for (int i = 0; i < 7; i++) PlaceVfx.singing(canvas, i * 10, i, i == age / 10 ? 1 : i == age / 10 - 1 ? .3 : 0, 0xC79BFF); }), props(seven), 4, 34);
        sheet("chorus", "", PlaceVfx.chorus(), props(seven), 14, 30, 42, 56);
        sheet("kite", "", live(60, (age, canvas) -> PlaceVfx.kite(canvas, new V(0, 1.4, 1), new V(-2, 6, 8), .3 + age * .01, age)), props(person(new V(0, 0, .5))), 10, 40);
        Props graves = props(new Block("stone_bricks", new V(-1.5, .6, 0), new V(1, 1.2, .5)), new Block("stone_bricks", new V(1.5, .6, 0), new V(1, 1.2, .5)), new Block("light_gray_wool", new V(1.8, .9, 2), new V(.5, 1.8, .3)));
        sheet("remembered", "front", PlaceVfx.remembered(new V(-1.5, .6, 0), new V(1.8, 0, 2), "阿豆"), graves, 14, 34, 56, 78);
        Props well = props(new Block("stone_bricks", new V(0, .5, 1.2), new V(3, 1, .5)), new Block("stone_bricks", new V(0, .5, -1.2), new V(3, 1, .5)), new Block("stone_bricks", new V(1.2, .5, 0), new V(.5, 1, 2)), new Block("stone_bricks", new V(-1.2, .5, 0), new V(.5, 1, 2)));
        sheet("coin", "", PlaceVfx.coin(true), well, 8, 22, 30, 42);
        sheet("bucket", "", live(40, (age, canvas) -> PlaceVfx.bucket(canvas, age / 36.0, age % 20 < 10 ? 1 : 0, age)), well, 14, 34);
        Props statue = props(new Block("stone_bricks", new V(0, .5, 0), new V(5, 1, 5)), new Block("andesite", new V(0, 5, 0), new V(3, 8, 2)), new Block("stone", new V(0, 9.4, 0), new V(3, 2, 3.1)), person(YOU));
        int[] left = {4, 2, 0};
        sheet("moss", "front", live(20, (age, canvas) -> PlaceVfx.moss(canvas, left)), statue, 10);
        sheet("plate", "front", PlaceVfx.plate(), statue, 12, 36);
        sheet("eyes", "front", live(40, (age, canvas) -> PlaceVfx.eyes(canvas, age < 15 ? 0 : 1, age)), statue, 10, 30);
        sheet("eggs", "", live(50, (age, canvas) -> { for (int i = 0; i < 3; i++) PlaceVfx.egg(canvas, i * 2, new V(i * 2 - 2, 0, 1), Math.max(0, 1 - age / (30.0 + i * 10)), age); }), props(person(V.ZERO)), 14, 30);
        sheet("golden", "", PlaceVfx.golden(V.ZERO, new V(1.5, 0, 2.5)), props(person(new V(1.5, 0, 2.5))), 10, 44, 60, 76, 96);
        sheet("page", "front", LoreVfx.found(), props(person(new V(1, 0, 0))), 10, 30, 50, 70);
        sheet("carved", "front", LoreVfx.carved("掌燈人"), props(new Block("chiseled_stone_bricks", new V(0, 1, 0), new V(1, 2, 1))), 30, 90, 124, 158);
    }
}
