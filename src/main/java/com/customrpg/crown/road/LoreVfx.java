package com.customrpg.crown.road;

import com.customrpg.crown.road.RoadVfx.Scene;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Paper, and what is left of the writing on it. */
final class LoreVfx {
    private static final String WORDS = "wewerehere";
    private LoreVfx() {}

    /** 3 slots. A sheet folded along its middle. @param open 0 closed, 1 flat */
    private static void sheet(Canvas canvas, int slot, V at, Quat turn, double size, double open) {
        if (size < .02) return;
        Look paper = Look.block("white_concrete").light(12), old = Look.block("birch_planks").light(10);
        double angle = (1 - open) * 1.35;
        for (int side = -1; side <= 1; side += 2) {
            Quat half = turn.mul(Quat.axis(V.UP, side * angle));
            canvas.model(slot + (side + 1) / 2, paper, at.add(half.rotate(new V(side * size * .25, 0, 0))), new V(size * .5, size * .68, .015), half);
        }
        canvas.model(slot + 2, old, at, new V(size * .03, size * .68, .03), turn);
    }
    /** The sheet rises and opens; its words come off one by one and go out. */
    static Effect found() {
        return new Scene(86) {
            @Override public void frame(int age, Canvas canvas) {
                double up = out(span(age, 0, 18)), open = smooth(span(age, 10, 26)), gone = in(span(age, 70, 86));
                V at = new V(0, .1 + 1.15 * up + .04 * Math.sin(age * .12), 0);
                Quat turn = Quat.axis(V.UP, .12 * Math.sin(age * .07)).mul(Quat.axis(new V(1, 0, 0), -.35 * (1 - up)));
                sheet(canvas, 0, at, turn, .85 * (.4 + .6 * up) * (1 - gone), open);
                for (int i = 0; i < WORDS.length(); i++) {
                    double t = span(age, 26 + i * 4, 58 + i * 3);
                    if (t <= 0 || t >= 1) continue;
                    V from = at.add(new V(-.3 + .15 * (i % 5), .16 - .2 * (i / 5), .06));
                    canvas.model(4 + i, Look.rune(WORDS.substring(i, i + 1), (int) (230 * swell(t)) << 24 | RoadVfx.SOUL), from.add(new V(jitter(3, i) * .5 * t, .9 * t, .15 * t)), .34, Quat.axis(V.UP, jitter(5, i) * t));
                    if (age == 26 + i * 4) canvas.sound(Layer.DECORATION, "block.amethyst_block.hit", .25f, .6f + .05f * i);
                }
            }
        };
    }
    /** Thirteen sheets walk around the stone, and each becomes one stroke of the name. */
    static Effect carved(String name) {
        return new Scene(190) {
            @Override public int modelBudget() { return 60; }
            @Override public void frame(int age, Canvas canvas) {
                V stone = new V(0, 2.1, .62);
                for (int i = 0; i < 13; i++) {
                    double come = out(span(age, i * 2, 24 + i * 2)), go = in(span(age, 70 + i * 5, 84 + i * 5));
                    if (come <= 0 || go >= 1) continue;
                    double angle = i * Math.PI * 2 / 13 + age * .022;
                    V at = VfxMath.polar(2.3 * (1 - .4 * go), angle, .4 + 1.3 * come + .16 * Math.sin(age * .08 + i)).lerp(stone, go);
                    sheet(canvas, i * 3, at, Quat.axis(V.UP, angle), .62 * come * (1 - go * .8), 1 - go);
                    if (age == 70 + i * 5) canvas.sound(Layer.BODY, "item.book.page_turn", .8f, .7f + i * .04f);
                    if (age == 84 + i * 5) {
                        canvas.sound(Layer.IMPACT, "block.stone.hit", 1, .7f + i * .03f);
                        burst(canvas, Layer.IMPACT, ParticleKind.SCULK_SOUL, stone, 2, .03);
                    }
                }
                for (int i = 0; i < name.length(); i++) {
                    int from = 84 + 65 * i / name.length();
                    double lit = out(span(age, from, from + 20)), gone = in(span(age, 170, 190));
                    if (lit <= 0) continue;
                    canvas.model(40 + i, Look.glyph(name.substring(i, i + 1), (int) (255 * lit * (1 - gone)) << 24 | (age > 150 ? 0xD9FFFF : RoadVfx.SOUL)), stone.add(new V((i - (name.length() - 1) / 2.0) * .52, .1, .06)), .5, Quat.look(V.FORWARD));
                }
                if (age == 0) canvas.sound(Layer.BODY, "block.amethyst_block.resonate", .7f, .5f);
                if (age == 152) { canvas.sound(Layer.IMPACT, "block.bell.resonate", .7f, .7f); canvas.sound(Layer.IMPACT, "block.bell.use", .5f, .5f); }
                double wave = span(age, 152, 180);
                if (wave > 0 && wave < 1) ring(canvas, 44, Look.block("sea_lantern"), new V(0, .1, 0), V.UP, .8 + 3.5 * out(wave), 14, .09 * (1 - wave) + .005, 0);
            }
        };
    }
}
