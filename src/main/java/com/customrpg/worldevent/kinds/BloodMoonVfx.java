package com.customrpg.worldevent.kinds;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Pictures of the red night. */
final class BloodMoonVfx {
    static final int RISE = 26, COUNT = 60;
    private static final Look RED = Look.block("redstone_block"), DARK = Look.block("crimson_hyphae"), BLACK = Look.block("black_concrete"), WET = Look.block("red_concrete");
    private BloodMoonVfx() {}

    /** A red puddle, a hand out of it, and then whoever the hand belongs to. */
    static final class Rise implements Effect {
        @Override public int duration() { return RISE + 12; }
        @Override public void frame(int age, Canvas c) {
            double wide = out(span(age, 0, 12)) * (1 - in(span(age, RISE, RISE + 12)));
            if (wide > .03) for (int i = 0; i < 4; i++) c.model(i == 3 ? 17 : i, Look.sheet(i > 1 ? 0xE0D02030 : 0xE0500812), new V(0, .04 + i * .012, 0), (i > 1 ? 1.2 : 2.2) * wide, flat(i * .785 + (i > 1 ? .3 : 0) + age * .01));
            double up = pop(span(age, 5, 15)), drop = in(span(age, RISE - 5, RISE));
            if (up > .02 && drop < 1) {
                V palm = new V(.1, 1.15 * up - 1.3 * drop, 0);
                column(c, 3, DARK, new V(.1, -.2, 0), V.UP, Math.max(.05, palm.y() + .2), .24, .2);
                c.model(4, DARK, palm, new V(.42, .4, .2), Quat.axis(V.FORWARD, .1 * Math.sin(age * .8)));
                double grip = span(age, 14, 20);
                for (int i = 0; i < 4; i++) {
                    V dir = new V((i - 1.5) * .28, 1 - .5 * grip, .9 * grip);
                    spike(c, 5 + i * 3, i % 2 == 0 ? RED : DARK, palm.add(new V((i - 1.5) * .12, .18, 0)), dir, .5, .11);
                }
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.warden.dig", .4f, 1.3f);
            if (age == 8) c.sound(Layer.WARNING, "block.sculk.break", .8f, .6f);
            if (age == RISE) { c.sound(Layer.IMPACT, "entity.zombie_villager.ambient", .7f, .5f); burst(c, Layer.IMPACT, ParticleKind.CRIMSON_SPORE, new V(0, .8, 0), 14, .2); }
        }
    }
    /** Bats made of night gather into one cloak, the cloak opens, and the count is there. */
    static final class Entrance implements Effect {
        @Override public int duration() { return COUNT + 14; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            double in = smooth(span(age, 4, 38)), gone = span(age, COUNT, COUNT + 14);
            for (int i = 0; i < 12; i++) {
                double far = 7 * (1 - in) + .5, a = i * .524 + age * .09 * (1 + .4 * noise(1, i)), flap = Math.sin(age * 1.1 + i) * .8, size = .55 * Math.min(1, age / 5.0) * (1 - span(age, 34, 42));
                if (size < .04) continue;
                V at = VfxMath.polar(far, a, 1.4 + 2.6 * (1 - in) * noise(2, i) + .3 * Math.sin(age * .3 + i));
                Quat fly = Props.turn(a + Math.PI / 2);
                c.model(i * 3, BLACK, at, new V(.22, .2, .4).mul(size * 1.6), fly);
                for (int side = -1; side <= 1; side += 2)
                    c.model(i * 3 + (side < 0 ? 1 : 2), BLACK, at.add(fly.rotate(new V(side * .5 * size, .16 * flap * size, 0))), new V(.9, .05, .5).mul(size), fly.mul(Quat.axis(V.FORWARD, side * flap)));
            }
            // The cloak: eight tall panels, closed like a bud, that swing outward.
            double wrap = pop(span(age, 30, 42)), open = out(span(age, COUNT - 10, COUNT)), fade = 1 - in(gone);
            if (wrap > .03 && fade > .03) for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4, lean = -.12 + .78 * open;
                V foot = VfxMath.polar(.62, a, .05);
                Quat turn = Props.turn(a).mul(Quat.axis(Props.X, lean));
                c.model(40 + i, i % 2 == 0 ? BLACK : Look.block("black_wool"), foot.add(turn.rotate(new V(0, 1.35 * wrap, 0))), new V(.62, 2.7 * wrap, .07).mul(fade), turn);
                c.model(48 + i, WET, foot.add(turn.rotate(new V(0, 1.35 * wrap, -.06))), new V(.5, 2.5 * wrap, .04).mul(fade), turn);
            }
            if (age == 0) c.sound(Layer.WARNING, "ambient.cave", 1, .7f);
            if (age % 9 == 0 && age < 36) c.sound(Layer.WARNING, "entity.bat.takeoff", .6f, .7f);
            if (age == COUNT - 10) { c.sound(Layer.IMPACT, "entity.evoker.prepare_summon", 1, .5f); c.sound(Layer.IMPACT, "item.trident.return", 1, .5f); }
            if (age == COUNT - 2) wave(c, Layer.IMPACT, ParticleKind.SMOKE, new V(0, .2, 0), 18, .3);
        }
    }
    /** The first light finds somebody who should not be out any more. */
    static final class Ashes implements Effect {
        @Override public int duration() { return 34; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 9; i++) {
                double t = span(age, i * 1.5, 22 + i * 1.3), size = .5 * (1 - in(t));
                if (size < .04) continue;
                V at = new V(.3 * jitter(c.seed(), i) + t * .9, .2 + i * .2 + 1.6 * t * noise(c.seed(), i), .3 * jitter(c.seed(), i + 9) + t * .5);
                c.model(i, t < .25 ? Look.block("shroomlight") : t < .5 ? Look.block("magma_block") : Look.block("gray_concrete_powder"), at, size, Quat.axis(scatter(c.seed(), i), t * 4));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.generic.burn", .6f, 1.2f); burst(c, Layer.IMPACT, ParticleKind.SMALL_FLAME, new V(0, 1, 0), 12, .08); }
        }
    }
}
