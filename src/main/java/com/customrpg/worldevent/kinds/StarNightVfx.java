package com.customrpg.worldevent.kinds;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Pictures of the night of falling stars. */
final class StarNightVfx {
    static final int FLY = 46, GLOW = 64;
    static final double CATCH = 1.8;
    private StarNightVfx() {}

    /**
     * One little star: a circle says where, it falls in on a slant, lies there humming and goes out. The anchor's phase
     * is 1 when somebody caught it, 2 when a bad one went off.
     */
    static final class Star extends TrackedEffect {
        private final boolean bad;
        private final Look heart, shell;
        private int caught = -1;
        Star(Anchor anchor, boolean bad) {
            super(anchor, FLY + GLOW + 14, 14);
            this.bad = bad;
            heart = Look.block(bad ? "crying_obsidian" : "pearlescent_froglight");
            shell = Look.block(bad ? "magenta_stained_glass" : "yellow_stained_glass");
        }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase > 0 && caught < 0) caught = age;
            double t = span(age, 0, FLY), left = 1 - span(age, FLY, FLY + GLOW);
            int ring = bad ? 0xB050C8 : 0x58D68D;
            if (anchor.phase == 0) {
                double wide = CATCH * out(span(age, 0, 8)) * (1 - closing);
                if (wide > .1) {
                    ring(c, 0, Look.sheet(0xC0000000 | ring), new V(0, .07, 0), V.UP, wide, 8, .12, .39);
                    ring(c, 8, Look.sheet(0x90FFFFFF), new V(0, .08, 0), V.UP, Math.max(.15, age < FLY ? CATCH * (1 - t) + .15 : wide * left), 6, .07, age * .04);
                }
            }
            double rise = caught < 0 ? 0 : out(span(age, caught, caught + 13));
            V at = age < FLY ? new V(-9 * (1 - t), .55 + 24 * (1 - t), -7 * (1 - t)) : new V(0, .55 + .1 * Math.sin(age * .2) + 2.1 * rise, 0);
            double size = (age < FLY ? .62 : .3 + .42 * left + (age - FLY < 5 ? .25 : 0)) * (1 - closing) + (anchor.phase == 1 ? .25 * swell(closing) : 0);
            if (size > .03) {
                Quat turn = Quat.axis(new V(.4, 1, .2).unit(), age * .22);
                c.model(16, heart, at, size * .62, turn);
                c.model(17, shell, at, size, turn.mul(Quat.axis(new V(1, 0, 1).unit(), .785)));
                for (int i = 0; i < 4; i++) crystal(c, 18 + i * 2, heart, at, turn.rotate(VfxMath.polar(1, i * Math.PI / 2, 0)), size * 1.05, size * .24, 0);
            }
            if (age < FLY + 4) for (int i = 0; i < 7; i++) {
                double back = t - .035 * (i + 1);
                if (back <= 0 || age > FLY && i < (age - FLY) * 2) continue;
                double before = Math.max(0, back - .035);
                c.beam(26 + i, i < 2 ? heart : shell, new V(-9 * (1 - back), .55 + 24 * (1 - back), -7 * (1 - back)), new V(-9 * (1 - before), .55 + 24 * (1 - before), -7 * (1 - before)), .4 - .052 * i);
            }
            if (age == 0) c.sound(Layer.WARNING, bad ? "block.respawn_anchor.deplete" : "block.amethyst_block.resonate", .6f, bad ? .6f : 1.6f);
            if (age == FLY) { c.sound(Layer.IMPACT, "block.amethyst_block.chime", .9f, bad ? .5f : 1.3f); burst(c, Layer.IMPACT, bad ? ParticleKind.WITCH : ParticleKind.END_ROD, new V(0, .4, 0), 10, .12); }
            if (age > FLY && caught < 0 && age % 7 == 0) c.point(Layer.BODY, Paint.of(bad ? ParticleKind.WITCH : ParticleKind.WAX_OFF), new V(jitter(age, 1) * .5, .7, jitter(age, 2) * .5));
            if (caught >= 0 && age == caught) {
                if (anchor.phase == 1) burst(c, Layer.IMPACT, ParticleKind.WAX_ON, new V(0, 1, 0), 14, .2);
                else { c.sound(Layer.IMPACT, "entity.generic.extinguish_fire", .9f, .7f); burst(c, Layer.IMPACT, ParticleKind.LARGE_SMOKE, new V(0, .6, 0), 14, .16); }
            }
        }
    }
    /** Three stars circle whoever may make a wish, and go home. */
    static final class Wish implements Effect {
        @Override public int duration() { return 70; }
        @Override public void frame(int age, Canvas c) {
            double up = in(span(age, 40, 70)), size = .42 * pop(span(age, 0, 10)) * (1 - span(age, 62, 70));
            for (int i = 0; i < 3 && size > .03; i++) {
                double a = i * 2.094 + age * .13;
                V at = VfxMath.polar(1.5 - .6 * up, a, .7 + .25 * Math.sin(age * .2 + i) + 9 * up);
                c.model(i * 2, Look.block("pearlescent_froglight"), at, size * .7, Quat.axis(scatter(1, i), age * .2));
                c.model(i * 2 + 1, Look.block(i == 0 ? "light_blue_stained_glass" : i == 1 ? "lime_stained_glass" : "yellow_stained_glass"), at, size, Quat.axis(scatter(1, i), age * .2 + .785));
                c.point(Layer.BODY, Paint.of(ParticleKind.END_ROD), at);
            }
            if (age == 0) c.sound(Layer.IMPACT, "block.beacon.power_select", .6f, 1.6f);
            if (age == 42) c.sound(Layer.IMPACT, "entity.firework_rocket.launch", .5f, 1.3f);
        }
    }
}
