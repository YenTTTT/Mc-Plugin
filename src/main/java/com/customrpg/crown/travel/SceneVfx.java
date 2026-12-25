package com.customrpg.crown.travel;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** The first and the last picture of the story. */
final class SceneVfx {
    private static final int STARLIGHT = 0xFFE9A8;
    private SceneVfx() {}

    /** Seen from the edge of the star spring: a splinter of the crown falls onto the rock in its middle, and the water jumps. */
    static Effect awakening() {
        return new TravelVfx.Scene(140) {
            private static final V ROCK = new V(0, 5.2, 0), SKY = new V(-11, 25, -11);
            @Override public void frame(int age, Canvas canvas) {
                if (age < 30) {
                    for (int i = 0; i < 9; i++) {
                        V at = SKY.lerp(ROCK, in(span(age - i * .9, 0, 30)));
                        canvas.model(i, Look.block(i == 0 ? "gold_block" : i < 4 ? "shroomlight" : "sea_lantern"), at, .75 - i * .07, Quat.axis(new V(1, .4, .3), age * .45 + i));
                    }
                    if (age == 0) canvas.sound(Layer.BODY, "entity.firework_rocket.launch", .8f, .5f);
                    if (age == 14) canvas.sound(Layer.BODY, "item.trident.riptide_3", .4f, .7f);
                    return;
                }
                double glow = 1 - in(span(age, 112, 140));
                if (age == 30) {
                    canvas.soundAt(Layer.IMPACT, ROCK, "block.amethyst_block.break", 1, .5f);
                    canvas.soundAt(Layer.IMPACT, ROCK, "block.bell.use", .8f, .7f);
                    canvas.soundAt(Layer.IMPACT, V.ZERO, "entity.generic.splash", 1, .7f);
                    burst(canvas, Layer.IMPACT, ParticleKind.END_ROD, ROCK, 22, .26);
                }
                // The splinter keeps hovering: a piece of a crown, one spike of thirteen.
                V at = ROCK.add(new V(0, 1.1 + .12 * Math.sin(age * .12), 0));
                Quat spin = Quat.axis(V.UP, age * .06);
                double size = 2.1 * pop(span(age, 30, 40)) * glow + .01;
                canvas.model(0, Look.block("gold_block"), at, new V(.9 * size, .22 * size, .22 * size), spin);
                canvas.model(1, Look.block("gold_block"), at.add(new V(0, .4 * size, 0)), new V(.24 * size, .8 * size, .2 * size), spin);
                canvas.model(2, Look.block("shroomlight"), at.add(new V(0, .9 * size, 0)), .26 * size, spin.mul(Quat.axis(new V(1, 0, 1), .8)));
                debris(canvas, 3, Look.block("gold_block"), 7, ROCK, .2, .3, age - 30, .2 * (1 - span(age, 48, 62)) + .01);
                // Twelve jets of water, one for each child of the pit.
                for (int i = 0; i < 12; i++) {
                    double up = swell(span(age, 32 + i, 60 + i));
                    if (up > .02) column(canvas, 12 + i, Look.block("light_blue_stained_glass"), VfxMath.polar(5.4, i * Math.PI / 6, -.2), V.UP, 5 * up, .7 * (1.2 - up * .5), i);
                }
                for (int i = 0; i < 2; i++) {
                    double wave = out(span(age, 30 + i * 12, 62 + i * 12));
                    if (wave > 0 && wave < 1) ring(canvas, 25 + i * 11, Look.block("white_stained_glass"), new V(0, 0, 0), V.UP, 1.5 + 5 * wave, 11, .28 * (1 - wave) + .01, i * .3);
                }
                if (age > 40 && age < 112 && age % 5 == 0) canvas.point(Layer.BODY, Paint.trail(STARLIGHT, at, 26), VfxMath.polar(3.5, age * .7, .3));
                if (age == 70 || age == 92) canvas.soundAt(Layer.BODY, at, "block.amethyst_block.chime", .9f, age == 70 ? .8f : 1.2f);
            }
        };
    }

    /**
     * Seen from the middle of the hall: from every pedestal a light comes over to the thirteenth stone. Each brings a splinter, the
     * last one is its own, and for the first time in three hundred years the crown is whole. Then it lets go and becomes stars.
     */
    static Effect crown(int stones, double radius) {
        return new TravelVfx.Scene(330) {
            @Override public void frame(int age, Canvas canvas) {
                V heart = HallVfx.place(12, stones, radius, 5.4);
                double leave = span(age, 270, 330);
                Quat spin = Quat.axis(V.UP, age * .025);
                for (int i = 0; i < 13; i++) {
                    int born = i * 12 + (i == 12 ? 14 : 0);
                    if (age < born) continue;
                    V seat = spin.rotate(VfxMath.polar(1.5, i * Math.PI * 2 / 13, 0));
                    V from = HallVfx.place(i, stones, radius, 3.6);
                    double fly = smooth(span(age, born + 8, born + 44));
                    if (age == born) canvas.soundAt(Layer.BODY, from, i == 12 ? "particle.soul_escape" : "block.amethyst_block.chime", .8f, (float) Math.min(1.9, .6 + i * .09));
                    if (fly < 1) {
                        V at = from.lerp(heart.add(seat), fly).add(new V(0, 1.4 * swell(fly), 0));
                        canvas.model(i, Look.block(i == 12 ? "soul_lantern" : "shroomlight"), at, .34 * pop(span(age, born, born + 8)) + .01, Quat.axis(new V(.4, 1, .2), age * .14 + i));
                        if (age % 4 == 0 && fly > 0) canvas.point(Layer.BODY, Paint.dust(STARLIGHT, .8f), at);
                        continue;
                    }
                    if (age == born + 44) {
                        canvas.soundAt(Layer.IMPACT, heart, i == 12 ? "block.bell.use" : "block.anvil.land", i == 12 ? 1 : .25f, i == 12 ? .7f : 1.6f);
                        if (i == 12) { canvas.soundAt(Layer.IMPACT, heart, "ui.toast.challenge_complete", .8f, 1); burst(canvas, Layer.IMPACT, ParticleKind.END_ROD, heart, 24, .22); }
                    }
                    double set = pop(span(age, born + 44, born + 52)), away = in(leave), shrink = 1 - in(span(age, 300, 330));
                    V at = heart.add(seat.mul(1 + 3.2 * away)).add(new V(0, 7 * away * (1 + .4 * noise(9, i)), 0));
                    Quat face = spin.mul(Quat.axis(V.UP, i * Math.PI * 2 / 13));
                    double size = Math.max(.01, set * shrink);
                    canvas.model(i, Look.block("gold_block"), at, new V(.76 * size, .3 * size, .18 * size), face);
                    canvas.model(13 + i, Look.block(i == 12 ? "diamond_block" : "gold_block"), at.add(new V(0, .5 * size, 0)), new V(.2 * size, .8 * size, .16 * size), face);
                    canvas.model(26 + i, Look.block(i == 12 ? "soul_lantern" : "shroomlight"), at.add(new V(0, (i == 12 ? 1.15 : 1) * size, 0)), (i == 12 ? .5 : .2) * size, face);
                }
                if (age == 272) { canvas.soundAt(Layer.IMPACT, heart, "block.beacon.deactivate", .6f, 1.3f); canvas.soundAt(Layer.IMPACT, heart, "entity.firework_rocket.twinkle_far", 1, 1); }
                if (leave > 0 && age % 6 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.END_ROD, V.UP, .05), heart.add(VfxMath.polar(1.5 + 3 * leave, age, 5 * leave)));
            }
        };
    }
}
