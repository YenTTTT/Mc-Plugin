package com.customrpg.crown.keep;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** What comes out of a chest. Places are relative to the middle of the block. */
final class TreasureVfx {
    private static final int COINS = 8;
    private TreasureVfx() {}

    private abstract static class Scene implements Effect {
        private final int ticks;
        Scene(int ticks) { this.ticks = ticks; }
        @Override public int duration() { return ticks; }
        @Override public double extent() { return 4; }
    }
    /** Light fans out under the lid, then coins hop over the rim to whoever opened it. @param front where the chest looks */
    static Effect shine(V front, long seed) {
        V side = new V(-front.z(), 0, front.x());
        return new Scene(46) {
            @Override public void frame(int age, Canvas canvas) {
                if (age == 2) canvas.sound(Layer.BODY, "block.amethyst_block.chime", .9f, 1.3f);
                if (age == 8) canvas.sound(Layer.IMPACT, "block.amethyst_block.resonate", .8f, 1.6f);
                if (age == 8) burst(canvas, Layer.IMPACT, ParticleKind.END_ROD, new V(0, .6, 0), 8, .07);
                double open = pop(span(age, 2, 11)), fade = 1 - in(span(age, 26, 40));
                for (int i = 0; i < 5 && fade > 0; i++) {
                    double lean = (i - 2) * .34 * open;
                    V up = new V(side.x() * lean + front.x() * .12, 1, side.z() * lean + front.z() * .12).unit();
                    crystal(canvas, i * 2, Look.block(i == 2 ? "shroomlight" : "yellow_stained_glass"), new V(0, .25, 0), up, (i == 2 ? 1.5 : 1.25 - Math.abs(i - 2) * .18) * open * fade + .01, (i == 2 ? .1 : .2) * fade + .01, .4 * i);
                }
                for (int i = 0; i < COINS; i++) {
                    double t = span(age, 8 + i * 1.5, 24 + i * 1.5);
                    if (t <= 0 || age >= 44) continue;
                    double far = .75 + .5 * noise(seed, i), wide = jitter(seed, i + 20) * .7, bounce = t < 1 ? 0 : swell(span(age, 24 + i * 1.5, 30 + i * 1.5)) * .16;
                    V at = new V(front.x() * far * t + side.x() * wide * t, .35 - .75 * t + Math.sin(Math.PI * t) * .95 + bounce, front.z() * far * t + side.z() * wide * t);
                    double size = .15 * (1 - in(span(age, 37, 44))) + .005;
                    canvas.model(12 + i, Look.block(i % 3 == 0 ? "emerald_block" : "gold_block"), at, new V(size, size * .35, size), t < 1 ? Quat.axis(side, age * .7 + i) : Quat.axis(V.UP, i));
                    if (t >= 1 && span(age - 1, 8 + i * 1.5, 24 + i * 1.5) < 1) canvas.sound(Layer.DECORATION, "block.chain.place", .5f, 1.5f + i * .06f);
                }
            }
        };
    }
    /** Nothing but a moth, which leaves offended. */
    static Effect moth(V front, long seed) {
        return new Scene(52) {
            @Override public void frame(int age, Canvas canvas) {
                if (age == 0) burst(canvas, Layer.DECORATION, ParticleKind.POOF, new V(0, .35, 0), 4, .02);
                if (age < 4 || age > 48) return;
                double t = span(age, 4, 48), angle = t * 7 + noise(seed, 1) * 6, size = .2 * (1 - in(span(age, 40, 48))) + .004;
                V at = VfxMath.polar(.2 + .8 * t, angle, .3 + 2.2 * t + .12 * Math.sin(age * .9)).add(front.mul(.5 * t));
                V ahead = new V(Math.cos(angle), .35, -Math.sin(angle)).unit();
                double flap = Math.sin(age * 1.9) * .9;
                canvas.model(0, Look.block("brown_wool"), at, new V(size * .25, size * .25, size * .9), Quat.look(ahead, V.UP));
                for (int wing = -1; wing <= 1; wing += 2) {
                    Quat turn = Quat.look(ahead, V.UP).mul(Quat.axis(V.FORWARD, wing * flap));
                    canvas.model(2 + wing, Look.block("white_wool"), at.add(turn.rotate(new V(wing * size * .55, 0, 0))), new V(size, size * .06, size * .8), turn);
                }
                if (age % 6 == 4) canvas.sound(Layer.DECORATION, "block.azalea_leaves.step", .35f, 1.9f);
            }
        };
    }
}
