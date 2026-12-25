package com.customrpg.crown;

import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Small pictures that several parts of the story world share. */
public final class CrownVfx {
    private CrownVfx() {}

    /** 6 slots. A flame of tilted lumps that lick upwards one after the other. */
    public static void flame(Canvas canvas, int slot, V at, double size, int age, boolean soul) {
        if (size < .03) return;
        String[] looks = soul ? new String[]{"sea_lantern", "light_blue_stained_glass", "cyan_stained_glass"} : new String[]{"ochre_froglight", "shroomlight", "orange_stained_glass"};
        for (int i = 0; i < 6; i++) {
            double life = (age * .055 + i / 6.0 + noise(7, i) * .1) % 1, wide = size * (.44 - .1 * (i % 3)) * (1 - life * .7);
            V spot = at.add(new V(Math.sin(age * .21 + i * 2.1) * .13 * size * (1 + life), size * (.15 + 1.15 * life), Math.cos(age * .17 + i * 1.7) * .13 * size * (1 + life)));
            canvas.model(slot + i, Look.block(looks[life < .3 ? 0 : life < .65 ? 1 : 2]), spot, new V(wide, wide * 2.3, wide), Quat.axis(new V(.12, 1, .08), age * .09 + i));
        }
    }
    /** 2 slots. A four-pointed star. */
    public static void star(Canvas canvas, int slot, V at, double size, double turn, Look look) {
        if (size < .02) return;
        canvas.model(slot, look, at, new V(size * .15, size, size * .15), Quat.axis(V.UP, turn));
        canvas.model(slot + 1, look, at, new V(size * .15, size, size * .15), Quat.axis(V.UP, turn).mul(Quat.axis(V.FORWARD, Math.PI / 2)));
    }
}
