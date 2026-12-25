package com.customrpg.crown.travel;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** What the hall of fate and the star garden answer with. */
final class HallVfx {
    private static final int STARLIGHT = 0xFFE9A8, COLD = 0x5FD3D3;
    private HallVfx() {}

    private abstract static class Scene implements Effect {
        private final int ticks;
        Scene(int ticks) { this.ticks = ticks; }
        @Override public int duration() { return ticks; }
        @Override public double extent() { return 30; }
    }
    /** A breath of light around a stone while somebody stands before it. */
    static Effect glimmer(int rgb) {
        return new Scene(40) {
            @Override public void frame(int age, Canvas canvas) {
                double shown = swell(age / 40.0);
                canvas.model(0, Look.glyph("✦", (int) (40 + 160 * shown) << 24 | rgb), new V(0, 4.1, 0), .5, Quat.axis(V.UP, age * .09));
                canvas.model(1, Look.glyph("✦", (int) (40 + 160 * shown) << 24 | rgb), new V(0, 4.1, 0), .5, Quat.axis(V.UP, age * .09 + Math.PI));
                if (age % 8 == 0) canvas.point(Layer.BODY, Paint.trail(rgb, new V(0, 1.4, 0), 22), VfxMath.polar(.95, age * .9, .4));
                if (age == 0) canvas.sound(Layer.BODY, "block.amethyst_block.chime", .25f, .9f);
            }
        };
    }
    /**
     * Seen from the middle of the hall: the twelve lights rise one after the other, gather over the middle and go to the chosen
     * pedestal. On the thirteenth something tries to burn, and goes out.
     * @param chosen number of the pedestal, from 0; @param stones how many places the circle has
     */
    static Effect chosen(int chosen, int stones, double radius) {
        return new Scene(150) {
            @Override public void frame(int age, Canvas canvas) {
                V heart = new V(0, 4.2, 0);
                for (int i = 0; i < 12; i++) {
                    int place = (chosen + i) % 12, born = i * 4;
                    if (age < born) continue;
                    V top = place(place, stones, radius, 3.4);
                    double rise = out(span(age, born, born + 12)), home = smooth(span(age, 56, 76));
                    if (home >= 1) continue;
                    V at = top.add(new V(0, rise * .9, 0)).lerp(heart, home);
                    canvas.model(i, Look.block(place == chosen ? "shroomlight" : "sea_lantern"), at, (.3 + (place == chosen ? .12 : 0)) * pop(span(age, born, born + 8)) * (1 - .4 * home), Quat.axis(new V(.4, 1, .2), age * .12 + i));
                    if (age == born) canvas.soundAt(Layer.BODY, top, "block.amethyst_block.chime", .5f, (float) (.7 + i * .09));
                    if (home > 0 && age % 3 == 0) canvas.point(Layer.BODY, Paint.dust(STARLIGHT, .7f), at);
                }
                V crown = place(chosen, stones, radius, 4.6);
                double star = pop(span(age, 72, 84)) * (1 - in(span(age, 138, 150)));
                if (age >= 72 && star > .02) {
                    V at = heart.lerp(crown, smooth(span(age, 88, 104)));
                    for (int i = 0; i < 2; i++) canvas.model(20 + i, Look.block(i == 0 ? "shroomlight" : "gold_block"), at, (i == 0 ? .5 : .36) * star, Quat.axis(new V(1, 1 + i, .3), age * .1 + i));
                    if (age >= 104) {
                        double beam = swell(span(age, 104, 148));
                        canvas.model(22, Look.block("yellow_stained_glass"), crown.add(new V(0, 1.6, 0)), new V(.5 * beam + .02, 5, .5 * beam + .02), Quat.axis(V.UP, age * .05));
                        if (age % 2 == 0) canvas.point(Layer.BODY, Paint.trail(STARLIGHT, new V(0, 2.2, 0), 24), crown.add(VfxMath.polar(.8, age * .7, -2.5)));
                    }
                    if (age == 74) canvas.soundAt(Layer.IMPACT, heart, "block.beacon.activate", .6f, 1.4f);
                    if (age == 104) { canvas.soundAt(Layer.IMPACT, crown, "block.bell.use", .7f, 1.2f); burst(canvas, Layer.IMPACT, ParticleKind.END_ROD, crown, 14, .16); }
                }
                // The thirteenth place. It burns for as long as somebody needs to doubt it.
                if (age >= 114 && age < 142) {
                    double flicker = (age / 3 % 3 == 0 ? .35 : 1) * swell(span(age, 114, 142));
                    V cold = place(12, stones, radius, 3);
                    canvas.model(30, Look.block("soul_lantern"), cold.add(new V(0, .2, 0)), .55 * flicker + .02, Quat.axis(V.UP, age * .04));
                    if (age == 114) canvas.soundAt(Layer.BODY, cold, "particle.soul_escape", .8f, .7f);
                    if (age == 141) { canvas.soundAt(Layer.BODY, cold, "block.candle.extinguish", .8f, .6f); canvas.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .05), cold); }
                }
            }
        };
    }
    static V place(int number, int stones, double radius, double height) { return VfxMath.polar(radius, Math.PI - Math.PI * 2 * number / stones, height); }

    /** A star comes down to the stele that was answered. */
    static Effect starfall() {
        return new Scene(80) {
            @Override public void frame(int age, Canvas canvas) {
                V top = new V(0, 3.8, 0), sky = new V(-7, 18, 5);
                double fall = in(span(age, 0, 20));
                if (age < 20) {
                    V at = sky.lerp(top, fall);
                    canvas.model(0, Look.block("shroomlight"), at, .45, Quat.axis(new V(1, .4, .2), age * .5));
                    for (int i = 1; i < 6; i++) canvas.model(i, Look.block(i < 3 ? "shroomlight" : "sea_lantern"), sky.lerp(top, Math.max(0, in(span(age - i, 0, 20)))), .34 - i * .05, Quat.axis(V.UP, age * .3 + i));
                    if (age == 0) canvas.soundAt(Layer.IMPACT, top, "entity.firework_rocket.launch", .7f, .7f);
                    return;
                }
                double glow = 1 - in(span(age, 56, 80)), wave = out(span(age, 20, 34));
                if (age == 20) {
                    canvas.soundAt(Layer.IMPACT, top, "block.amethyst_block.resonate", 1, 1.2f);
                    canvas.soundAt(Layer.IMPACT, top, "block.beacon.power_select", .5f, 1.6f);
                    burst(canvas, Layer.IMPACT, ParticleKind.END_ROD, top, 16, .2);
                }
                canvas.model(0, Look.block("shroomlight"), top.add(new V(0, .35 + .06 * Math.sin(age * .15), 0)), .4 * glow + .02, Quat.axis(new V(.3, 1, .2), age * .12));
                if (wave < 1) ring(canvas, 10, Look.block("sea_lantern"), new V(0, .12, 0), V.UP, .6 + 2.6 * wave, 14, .1 * (1 - wave) + .01, 0);
                // Letters climb around the stone.
                for (int i = 0; i < 8; i++) {
                    double up = ((age - 20) / 40.0 + i / 8.0) % 1;
                    V at = VfxMath.polar(.95, i * .785 + age * .06, .3 + up * 3.2);
                    canvas.model(30 + i, Look.rune(String.valueOf((char) ('a' + i * 3)), (int) (220 * swell(up) * glow) << 24 | STARLIGHT), at, .34, Quat.look(new V(at.x(), 0, at.z())));
                }
            }
        };
    }
    /** The name appears on the thirteenth stone, stroke by stroke, and for once the light stays on. */
    static Effect carved(String name) {
        return new Scene(160) {
            @Override public void frame(int age, Canvas canvas) {
                V face = new V(0, 2.2, .62);
                int letters = name.length();
                for (int i = 0; i < letters; i++) {
                    int born = 14 + i * 24;
                    if (age < born) continue;
                    double cut = span(age, born, born + 16);
                    canvas.model(i, Look.glyph(name.substring(i, i + 1), (int) (255 * cut) << 24 | COLD), face.add(new V(0, (letters - 1) * .24 - i * .48, 0)), .42, Quat.IDENTITY);
                    if (cut < 1 && age % 4 == 0) {
                        canvas.soundAt(Layer.BODY, face, "block.stone.hit", .5f, 1.3f);
                        canvas.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "stone_bricks"), face.add(new V(jitter(age, i) * .2, (letters - 1) * .24 - i * .48, .05)));
                    }
                }
                int done = 14 + letters * 24;
                if (age < done) return;
                double lit = out(span(age, done, done + 20)) * (1 - in(span(age, 140, 160)));
                canvas.model(20, Look.block("soul_lantern"), new V(0, 3.5, 0), .7 * lit + .02, Quat.IDENTITY);
                if (age == done) {
                    canvas.soundAt(Layer.IMPACT, face, "block.bell.use", 1, .8f);
                    canvas.soundAt(Layer.IMPACT, face, "block.bell.resonate", .8f, .8f);
                    burst(canvas, Layer.IMPACT, ParticleKind.SOUL_FLAME, new V(0, 3.4, 0), 12, .08);
                }
                for (int i = 0; i < 6; i++) canvas.model(21 + i, Look.block("sea_lantern"), VfxMath.polar(1.1 + .5 * lit, i * 1.047 + age * .03, 1 + i * .35), .12 * lit + .01, Quat.axis(V.UP, age * .1 + i));
            }
        };
    }
}
