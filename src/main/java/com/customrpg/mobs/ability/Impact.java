package com.customrpg.mobs.ability;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Heavy things arriving on the ground, shared by every ability that ends there. */
final class Impact {
    private static final V LEFT = new V(1, 0, 0);
    private Impact() {}

    /** The ground breaks: slabs tilt up around the middle, cracks run to the border, crumbs fly. 18 models. */
    static final class Crater implements Effect {
        private final Palette palette;
        private final Touch touch;
        private final double radius;
        Crater(Palette palette, Touch touch, double radius) { this.palette = palette; this.touch = touch; this.radius = radius; }
        @Override public int duration() { return 26; }
        @Override public void frame(int age, Canvas c) {
            double sink = in(span(age, 14, 26)), thick = .16 + .05 * radius;
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4 + .22 * jitter(c.seed(), i), up = pop(span(age, 0, 4 + i % 3)), tilt = (.38 + .3 * noise(c.seed(), i + 20)) * up;
                double deep = radius * (.4 + .08 * noise(c.seed(), i + 30));
                V at = VfxMath.polar(radius * (.6 + .12 * noise(c.seed(), i + 9)), a, deep * .34 * up - sink * (deep * .4 + thick));
                c.model(i, i % 4 == 3 ? Palette.DARK : palette.stone(), at, new V(radius * (.4 + .12 * noise(c.seed(), i + 40)), thick, deep), Quat.axis(V.UP, a).mul(Quat.axis(LEFT, -tilt)));
            }
            cracks(c, 8, 5, radius * .98, age, sink);
            debris(c, 13, palette.stone(), 5, new V(0, .2, 0), .09 * Math.sqrt(radius) + .04, .36, age, .3 * (1 - span(age, 16, 24)) + .01);
            for (int i = 0; i < 3; i++) touch.adorn(c, 18 + i, VfxMath.polar(radius * .5, i * 2.1 + .5, 0), .9 * envelope(age, 3, 24, 9), age * .2 + i);
            if (age > 0) return;
            for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, palette.dust()), VfxMath.polar(radius * .6, i * Math.PI / 6, .3));
            wave(c, Layer.BODY, ParticleKind.DUST_PLUME, new V(0, .2, 0), 8, .18);
            c.sound(Layer.IMPACT, radius > 3 ? "item.mace.smash_ground_heavy" : "item.mace.smash_ground", .8f, .8f);
            c.sound(Layer.BODY, "entity.generic.explode", .25f, .7f);
            touch.sound(c, .4f, .8f);
        }
        /** One slot per crack: light from below that closes again. */
        private void cracks(Canvas c, int slot, int count, double reach, int age, double gone) {
            for (int i = 0; i < count; i++) {
                double a = (i + .5) * Math.PI * 2 / count + .3 * jitter(c.seed(), i + 60), far = reach * (.7 + .3 * noise(c.seed(), i + 70)) * out(span(age, 0, 4));
                if (far > .3) c.beam(slot + i, palette.bright(), VfxMath.polar(.2, a, .05), VfxMath.polar(far, a + .12 * jitter(c.seed(), i + 80), .05), .13 * (1 - gone) + .005);
            }
        }
    }

    /** Shards burst out of the ground and lean away from the middle, like water around a stone. 17 models. */
    static final class Crown implements Effect {
        private final Palette palette;
        private final Touch touch;
        private final double radius;
        private final String sound;
        Crown(Palette palette, Touch touch, double radius, String sound) { this.palette = palette; this.touch = touch; this.radius = radius; this.sound = sound; }
        @Override public int duration() { return 22; }
        @Override public void frame(int age, Canvas c) {
            double sink = in(span(age, 10, 22));
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + .3 * jitter(c.seed(), i), late = age - i % 3, up = pop(span(late, 0, 4)) * (1 - sink);
                double tall = radius * (.75 + .35 * noise(c.seed(), i + 9)) * up;
                if (tall < .03) continue;
                crystal(c, i * 2, i % 2 == 0 ? palette.stone() : palette.glass(), VfxMath.polar(radius * .62, a, -.05), VfxMath.polar(.75, a, 1), tall, .18 * radius * (.5 + .5 * up), a);
            }
            debris(c, 12, palette.bright(), 4, new V(0, .2, 0), .12 * Math.sqrt(radius), .3, age, .17 * (1 - span(age, 12, 20)) + .01);
            for (int i = 0; i < 3; i++) touch.adorn(c, 16 + i, VfxMath.polar(radius * .35, i * 2.1, 0), .8 * envelope(age, 3, 20, 8), age * .2 + i);
            if (age > 0) return;
            for (int i = 0; i < 9; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, palette.dust()), VfxMath.polar(radius * .5, i * Math.PI * 2 / 9, .3));
            c.sound(Layer.IMPACT, sound, .8f, .8f);
            touch.sound(c, .4f, .9f);
        }
    }
}
