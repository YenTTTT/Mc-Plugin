package com.customrpg.mobs.ability;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Something on the ground that hurts: plates of the element creep outward, and pieces of it rise while it is active. */
final class Puddle extends TrackedEffect {
    private static final int TAIL = 10;
    private final Palette palette;
    private final Touch touch;
    private final double radius;
    private final int early, plates, risers, stones;

    /** @param early ticks until it hurts, in which it spreads; @param small 4 models instead of 12 */
    Puddle(Anchor spot, Palette palette, Touch touch, double radius, int ticks, int early, boolean small) {
        super(spot, ticks + TAIL, TAIL);
        this.palette = palette; this.touch = touch; this.radius = radius; this.early = early;
        plates = small ? 3 : 5; risers = small ? 1 : 4; stones = small ? 0 : 3;
    }
    @Override protected void draw(int age, double closing, Canvas c) {
        double spread = out(span(age, 0, early)) * (1 - in(closing));
        if (spread < .04) return;
        Look skin = touch.matter(palette);
        for (int i = 0; i < plates; i++) {
            V at = (i == 0 ? V.ZERO : VfxMath.polar(radius * .44 * spread, i * Math.PI * 2 / (plates - 1) + .5 * jitter(c.seed(), i), 0)).add(new V(0, .03 + .013 * i, 0));
            double wide = radius * (i == 0 ? 1.25 : .9) * spread * (1 + .035 * Math.sin(age * .17 + i * 2));
            c.model(i, skin, at, new V(wide, .05, wide * (.78 + .2 * noise(c.seed(), i + 9))), Quat.axis(V.UP, i * .9 + noise(c.seed(), i + 4)));
        }
        double active = span(age, early - 3, early + 3) * (1 - closing);
        for (int i = 0; i < risers; i++) {
            double turn = (age + i * 9) % 26 / 26.0, a = i * 2.1 + (age + i * 9) / 26 * 1.3;
            V at = VfxMath.polar(radius * (risers == 1 ? .1 : .2 + .5 * noise(c.seed(), i + 20 + (age + i * 9) / 26)), a, .04 + (touch == Touch.FIRE ? 0 : .55 * turn));
            double big = (.45 + .16 * radius) * swell(turn) * active;
            touch.rise(c, 6 + i, palette, at, big, age * .09 + i);
        }
        for (int i = 0; i < stones; i++) {
            double a = i * 2.2 + noise(c.seed(), i + 40);
            c.model(10 + i, palette.stone(), VfxMath.polar(radius * .86, a, .06), new V(.34, .22, .28).mul(spread * (.8 + .4 * noise(c.seed(), i + 44))), Quat.axis(scatter(c.seed(), i + 48), i + 1));
        }
        if (age % 5 == 0 && active > 0) touch.mote(c, VfxMath.polar(radius * .6 * noise(c.seed(), age), age * 1.7, .15), V.UP, .05);
        if (age == early) touch.sound(c, stones == 0 ? .2f : .5f, .9f);
        if (stones > 0 && age % 24 == 12 && closing == 0) c.sound(Layer.DECORATION, touch == Touch.FIRE ? "block.fire.ambient" : "block.lava.pop", .4f, .8f);
    }
}
