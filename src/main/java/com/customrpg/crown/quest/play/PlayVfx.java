package com.customrpg.crown.quest.play;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Signs that mean the same in every scene of the main quest: gold is for you, red is against you. */
public final class PlayVfx {
    public static final Look GOLD = Look.block("gold_block"), SHINE = Look.block("ochre_froglight[axis=y]"), DIM = Look.sheet(0x8CFFE2A0);
    private static final int DIAL = 16;
    private PlayVfx() {}

    /** 16 slots. A ring on the floor that fills while somebody stays inside. @param part 0 to 1 */
    public static void dial(Canvas canvas, int slot, V at, double radius, double part, int age) {
        for (int i = 0; i < DIAL; i++) {
            double a = -Math.PI * 2 * i / DIAL, mine = Math.clamp(part * DIAL - i, 0, 1), wide = radius * .34;
            if (mine <= 0) canvas.model(slot + i, DIM, at.add(VfxMath.polar(radius, a, .05)), new V(wide, .2, 1), flat(a));
            else canvas.model(slot + i, i % 4 == 0 ? SHINE : GOLD, at.add(VfxMath.polar(radius, a, .06 + .05 * Math.sin(age * .2 + i))), new V(wide, .06 + .08 * mine, .16 + .06 * mine), Quat.axis(V.UP, a));
        }
    }
    /** 3 slots. A golden arrow that points down at what can be used. @param at its tip */
    public static void arrow(Canvas canvas, int slot, V at, double size, int age) {
        double bob = .12 * Math.sin(age * .2);
        column(canvas, slot, SHINE, at.add(new V(0, size * .35 + bob, 0)), V.UP, size * .75, size * .18, age * .1);
        for (int i = 0; i < 2; i++) {
            V wing = VfxMath.polar(size * .4, i * Math.PI + age * .1, size * .45 + bob);
            canvas.beam(slot + 1 + i, GOLD, at.add(new V(0, bob, 0)), at.add(wing), size * .15);
        }
    }
}
