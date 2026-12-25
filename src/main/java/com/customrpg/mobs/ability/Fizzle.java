package com.customrpg.mobs.ability;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** An attack that came to nothing: what was gathered goes grey, drops and rolls away. */
final class Fizzle implements Effect {
    private final Palette palette;
    private final double size;
    Fizzle(Palette palette, double size) { this.palette = palette; this.size = size; }
    @Override public int duration() { return 22; }
    @Override public void frame(int age, Canvas c) {
        double left = 1 - in(span(age, 12, 22));
        for (int i = 0; i < 7; i++) {
            double a = i * Math.PI * 2 / 7 + jitter(c.seed(), i) * .4, drop = Math.max(.09, (1.5 + .5 * noise(c.seed(), i + 9)) * size - .016 * age * age);
            V at = VfxMath.polar((.45 + .035 * age) * size, a, drop);
            c.model(i, i % 3 == 0 ? Palette.DARK : palette.stone(), at, .2 * size * left, Quat.axis(scatter(c.seed(), i), drop > .1 ? age * .3 : i));
        }
        if (age == 0) {
            burst(c, Layer.IMPACT, ParticleKind.WHITE_SMOKE, new V(0, 1.5 * size, 0), 8, .05);
            c.sound(Layer.IMPACT, "block.fire.extinguish", .45f, 1.3f);
            c.sound(Layer.BODY, "item.shield.break", .3f, .7f);
        }
    }
}
