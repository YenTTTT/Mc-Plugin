package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

/**
 * What the pictures of the peoples share. Every people brings the blocks of its pedestal in the first village. What lasts for seconds is small and
 * stays out of the view of the one who wears it: behind the back, above the head or below the waist.
 */
final class PeopleShapes {
    private PeopleShapes() {}
    static final V LEFT = new V(1, 0, 0);
    static final Look GOLD = Look.block("gold_block"), BONE = Look.block("bone_block"), MAGMA = Look.block("magma_block"), GLOW = Look.block("shroomlight");
    static V side(int side, double x, double y, double z) { return new V(side * x, y, z); }

    // ---- the actors of a demonstration

    /** A stone figure in place of the hero, as on the pedestals of the first village. */
    static final class Statue extends TrackedEffect {
        private static final Look STONE = Look.block("stone");
        Statue(Anchor anchor, int ticks) { super(anchor, ticks, 3); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > .5) return;
            c.model(0, STONE, new V(0, 1.58, 0), .46, Quat.IDENTITY); c.model(1, STONE, new V(0, 1.03, 0), new V(.48, .64, .24), Quat.IDENTITY);
            for (int s = -1; s <= 1; s += 2) { c.model(s < 0 ? 2 : 4, STONE, side(s, .13, .36, 0), new V(.22, .72, .22), Quat.IDENTITY); c.model(s < 0 ? 3 : 5, STONE, side(s, .35, 1.02, 0), new V(.2, .66, .2), Quat.IDENTITY); }
        }
    }
    /** One of the straw dummies from the training ground. */
    static final class Dummy implements Effect {
        private final int ticks;
        Dummy(int ticks) { this.ticks = ticks; }
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, Canvas c) {
            c.model(0, Look.block("stripped_oak_log"), new V(0, .4, 0), new V(.16, .8, .16), Quat.IDENTITY); c.model(1, Look.block("hay_block"), new V(0, 1.05, 0), new V(.52, .62, .34), Quat.IDENTITY);
            c.model(2, Look.block("stripped_oak_log"), new V(0, 1.2, 0), new V(1.15, .13, .13), Quat.IDENTITY); c.model(3, Look.block("carved_pumpkin[facing=south]"), new V(0, 1.62, 0), .5, Quat.axis(V.UP, Math.PI));
        }
    }
}
