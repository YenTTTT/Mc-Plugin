package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.Scope.Draw;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.Location;

import java.util.*;

import static com.customrpg.crown.CrownVfx.star;
import static com.customrpg.vfx.VfxShapes.*;

/** Three characters cut into a stone stroke by stroke, and lamps that go on until the end of what one can see. */
final class CarvingVfx {
    /** The colour the name has at home as well, on the thirteenth stone in the hall of fate. */
    static final int COLD = 0x5FD3D3;
    private static final int HOT = 0xFFE2A0, WARM = 0xFFD98A;
    static final int LETTERS = 3, ROWS = 10;
    private static final double CELL = .98, FOOT = .3, WIDE = 1.75, LOW = .34, UNITS = 24;
    /**
     * Every stroke in the order in which it is written, as points on a square of 24 by 24 seen from the front, x to the right
     * and y up. The number at the end is how broad it is.
     */
    private static final double[][][] STROKES = {
            // 掌
            {{12, 24, 12, 20, 1.7}, {6.5, 23.4, 8.8, 20.6, 1.6}, {17.5, 23.4, 15.2, 20.6, 1.6}, {3.6, 19.4, 2.4, 15.8, 1.6}, {3.2, 19.2, 21.6, 19.2, 20, 16, 1.6}, {8, 16.8, 8, 12.6, 1.6}, {7.6, 16.6, 16, 16.6, 16, 12.6, 1.6}, {8, 13, 16, 13, 1.5},
                    {17.6, 10.9, 6.4, 9.4, 1.6}, {5.6, 6.9, 18.4, 6.9, 1.6}, {2, 3.8, 22, 3.8, 1.7}, {12, 10.2, 12, .6, 9, 1.8, 1.8}},
            // 燈
            {{1.4, 16, 2.4, 11.8, 1.5}, {7.6, 16.4, 6.2, 12.8, 1.5}, {4.5, 21.6, 4.5, 11, .4, 1.6, 1.6}, {4.7, 9.6, 8, 4.4, 1.6}, {10.4, 21.8, 14.8, 21.8, 9, 13.6, 1.5}, {10.2, 18.8, 12.2, 16.8, 1.5}, {19.4, 23.2, 17.4, 20.6, 1.4}, {22.4, 20.8, 19.8, 18, 1.4}, {16, 22.8, 23.8, 13.8, 1.7},
                    {12.8, 14.4, 20, 14.4, 1.5}, {12.6, 11.6, 12.6, 7, 1.5}, {12.2, 11.5, 20, 11.5, 20, 7, 1.5}, {12.6, 7.4, 20, 7.4, 1.5}, {13.6, 5.8, 14.6, 3, 1.5}, {19.2, 5.8, 18, 3, 1.5}, {9.2, 1.4, 23.8, 1.4, 1.7}},
            // 人
            {{12.4, 22.4, 11.2, 13, 1.8, 1.4, 1.9}, {11.6, 14.4, 16, 7, 22.6, 1.4, 2.1}}};
    private static final Look SLAB = Look.block("polished_blackstone").light(12), FRAME = Look.block("calcite").light(13), LANTERN = Look.block("lantern"), STEEL = Look.block("iron_block"), CHIP = Look.block("polished_blackstone").light(13);
    private CarvingVfx() {}

    static int strokes() { return Arrays.stream(STROKES).mapToInt(letter -> letter.length).sum(); }
    /** How many characters are complete. */
    static int finished(double cut) {
        int whole = 0, done = 0;
        for (double[][] letter : STROKES) { whole += letter.length; if (cut < whole - 1e-6) break; done++; }
        return done;
    }
    /** A point of a character on the stone. The first one stands on top. */
    private static V place(int letter, double x, double y) { return new V((x / UNITS - .5) * CELL * 1.12, LOW + (LETTERS - 1 - letter + y / UNITS * .92) * CELL * 1.08, 0); }
    /** Where the chisel stands: at the beginning of the next stroke. */
    private static V tip(double cut) {
        int next = (int) (cut + 1e-6);
        for (int letter = 0; letter < STROKES.length; letter++) {
            if (next < STROKES[letter].length) return place(letter, STROKES[letter][next][0], STROKES[letter][next][1]);
            next -= STROKES[letter].length;
        }
        return place(LETTERS - 1, 22, 2);
    }
    static Location tip(Location stone, double cut) { V at = tip(cut); return stone.clone().add(at.x(), at.y(), .1); }

    static Draw stone(Carving scene) {
        return (age, canvas) -> {
            double high = LETTERS * CELL * 1.08 + LOW + FOOT;
            canvas.model(0, SLAB, new V(0, high / 2, -.17), new V(WIDE, high, .3), Quat.IDENTITY);
            for (int side = -1; side <= 1; side += 2) canvas.model(2 + side, FRAME, new V(side * (WIDE / 2 + .09), high / 2, -.17), new V(.2, high + .1, .42), Quat.IDENTITY);
            canvas.model(2, FRAME, new V(0, high + .1, -.17), new V(WIDE + .56, .24, .5), Quat.IDENTITY);
            // He holds the lamp up from the right.
            for (int i = 0; i < 2; i++) canvas.model(4 + i, Look.sheet((i == 0 ? 0x16 : 0x1C) << 24 | WARM), new V(.12 * i, high / 2, .003 + .003 * i), new V(WIDE * (1 - .3 * i), high * (1 - .22 * i) * (1 + .01 * Math.sin(age * .2)), 1), Quat.IDENTITY);
            letters(canvas, 6, scene, age);
            if (scene.read < 0 && finished(scene.cut) < LETTERS) chisel(canvas, 48, scene, age);
            if (scene.read >= 0) spoken(canvas, 48, age - scene.read, high, age);
        };
    }
    /** 39 slots. Freshly cut it is still hot; then it takes the colour it had. */
    private static void letters(Canvas canvas, int slot, Carving scene, int age) {
        int number = 0, all = (int) (scene.cut + 1e-6), fresh = Math.max(1, all - scene.last);
        for (int letter = 0; letter < STROKES.length; letter++) for (double[] stroke : STROKES[letter]) {
            int behind = number - scene.last;
            double run = number >= all ? 0 : behind < 0 ? 1 : out(span(age - scene.struck, behind * 12.0 / fresh, (behind + 1) * 12.0 / fresh)), cool = behind < 0 ? 1 : span(age - scene.struck, 14, 40);
            double pulse = scene.read < 0 ? 0 : .5 + .5 * Math.sin((age - scene.read) * .12);
            int points = stroke.length / 2, parts = points - 1;
            Look look = Look.sheet(0xFF << 24 | mix(HOT, mix(COLD, 0xC8FFFF, pulse * .6), cool));
            for (int part = 0; part < parts; part++) {
                double mine = span(run, part / (double) parts, (part + 1.0) / parts), broad = stroke[stroke.length - 1] / UNITS * CELL * 1.12;
                V from = place(letter, stroke[part * 2], stroke[part * 2 + 1]), to = from.lerp(place(letter, stroke[part * 2 + 2], stroke[part * 2 + 3]), mine), along = to.sub(from);
                if (mine > .01) canvas.model(slot, look, from.lerp(to, .5).add(new V(0, 0, .012 + .0004 * (number % 5))), new V(along.length() + broad * .7, broad, 1), Quat.axis(V.FORWARD, Math.atan2(along.y(), along.x())));
                slot++;
            }
            number++;
        }
    }
    private static int mix(int a, int b, double t) {
        int mixed = 0;
        for (int shift = 0; shift <= 16; shift += 8) mixed |= (int) Math.round((a >> shift & 255) * (1 - t) + (b >> shift & 255) * t) << shift;
        return mixed;
    }
    /** 16 slots at most. A chisel of light, a hammer that follows the hand, and the ring that says when. */
    private static void chisel(Canvas canvas, int slot, Carving scene, int age) {
        int t = age - scene.round;
        if (t < -20) return;
        V tip = tip(scene.cut), way = new V(.34, .42, 1).unit();
        double shown = out(span(t, -20, -8)), hit = Math.exp(-(age - scene.struck) * .35), bad = Math.exp(-(age - scene.missed) * .3) * Math.sin(age * 2.4);
        V at = tip.add(way.mul(.03 + .05 * (1 - hit))).add(new V(.05 * bad, 0, 0));
        column(canvas, slot, Look.block("sea_lantern"), at, way, .16 * shown, .05, 0);
        column(canvas, slot + 1, STEEL, at.add(way.mul(.12)), way, .42 * shown, .085, .4);
        column(canvas, slot + 2, PlayVfx.GOLD, at.add(way.mul(.5)), way, .09 * shown, .13, .4);
        // Drawn back while the ring closes.
        double back = .12 + .5 * swell(span(t, 0, Carving.CLOSE * 1.25)) * (1 - hit);
        V head = at.add(way.mul(.6 + back));
        column(canvas, slot + 3, STEEL, head, way, .2 * shown, .17, .4);
        column(canvas, slot + 4, Look.block("stripped_oak_log"), head.add(way.mul(.1)), new V(.5, -.85, .2), .62 * shown, .055, 0);
        double close = span(t, 0, Carving.CLOSE), radius = .2 + .85 * (1 - close), gone = 1 - span(t, Carving.CLOSE + 6, Carving.CLOSE + 12);
        if (t < 0 || gone <= 0 || age - scene.struck < 10) return;
        boolean now = Math.abs(t - Carving.CLOSE) <= 6;
        ring(canvas, slot + 5, now ? PlayVfx.SHINE : PlayVfx.GOLD, tip.add(new V(0, 0, .06)), V.FORWARD, radius, 10, (now ? .055 : .035) * gone, Math.PI / 10 + age * .02);
        if (now) canvas.model(slot + 15, Look.sheet(0x66FFF2C0), tip.add(new V(0, 0, .02)), .44, Quat.IDENTITY);
    }
    /** 9 slots. The name leaves the stone as light and stays above it, large enough for the whole hall. */
    private static void spoken(Canvas canvas, int slot, int since, double high, int age) {
        for (int i = 0; i < LETTERS; i++) {
            double out = smooth(span(since, 4 + i * 8, 34 + i * 8));
            if (out <= 0) continue;
            V from = place(i, 12, 12), to = new V((i - 1) * 1.7, high + 1.5 + .06 * Math.sin(age * .07 + i), .2);
            V at = VfxMath.bezier(from, from.add(new V(0, 0, 1.4)), to.add(new V(0, -.6, 1.2)), to, out);
            canvas.model(slot + i, Look.glyph("掌燈人".substring(i, i + 1), (int) (255 * Math.min(1, out * 2)) << 24 | mix(COLD, 0xE8FFFF, .4)), at, .9 + .75 * out, Quat.IDENTITY);
            star(canvas, slot + 3 + i * 2, at.add(new V(0, 0, -.12)), 2.3 * out * (1 + .05 * Math.sin(age * .11 + i)), .4, Look.sheet(0x30 << 24 | COLD));
        }
    }

    /** Lamps hang in rows from the throne to the end of the avenue. World z of a row. */
    static double row(int number) { return -64 + number * 8.4; }
    /** Ticks after the name was read. */
    static int reaches(double z) { return 26 + (int) ((z + 64) * 1.15); }

    /** Seven rows of six lamps under the vault. */
    static Draw hall(Carving scene) {
        return (age, canvas) -> {
            int since = age;
            for (int row = 0; row < 7; row++) for (int i = 0; i < 6; i++) {
                double z = -64 + row * 6.2, side = i % 2 == 0 ? -1 : 1, out = 4.2 + i / 2 * 5.4 + jitter(3, row * 6 + i) * .8;
                if (Math.hypot(out, z + 50) > 23) continue;
                double lit = pop(span(since - reaches(z) - i / 2 * 5, 0, 12));
                if (since < reaches(z) + i / 2 * 5) continue;
                double rise = 2.6 + i / 2 * 1.9 + noise(5, row * 6 + i) * 1.6 + .12 * Math.sin(age * .05 + row + i * 2);
                V at = new V(side * out, rise, z + 46);
                canvas.model(row * 6 + i, LANTERN, at, 1.5 * lit, Quat.axis(V.UP, age * .012 + i));
                if (since == reaches(z) + i / 2 * 5) canvas.point(Layer.IMPACT, Paint.of(ParticleKind.FLAME), at);
            }
            // The light lies on the floor of the hall as if it had never been gone.
            for (int i = 0; i < 4; i++) {
                double lit = out(span(since, reaches(-60 + i * 10), reaches(-60 + i * 10) + 30));
                canvas.model(42 + i, Look.sheet((int) (40 * lit) << 24 | WARM), new V(0, -2.94 + i * .004, -13 + i * 9), new V(i == 0 || i == 3 ? 26 : 32, 13, 1), flat(0));
            }
        };
    }
    /** What one sees of the city through the open gate. */
    static Draw city(Carving scene) {
        return (age, canvas) -> {
            int since = age;
            for (int row = 0; row < 8; row++) for (int i = 0; i < 4; i++) {
                double z = -18 + row * 6.4, side = i % 2 == 0 ? -1 : 1;
                if (since < reaches(z)) continue;
                V at = new V(side * (6 + i / 2 * 4.6), .8 + i / 2 * 2.6 + .1 * Math.sin(age * .05 + row * 2 + i), z);
                canvas.model(row * 4 + i, LANTERN, at, 1.6 * pop(span(since - reaches(z), 0, 12)), Quat.axis(V.UP, age * .012 + i));
            }
            for (int i = 0; i < 2; i++) {
                double lit = out(span(since, reaches(-8 + i * 24), reaches(-8 + i * 24) + 30));
                canvas.model(32 + i, Look.sheet((int) (44 * lit) << 24 | WARM), new V(0, -2.94, -8 + i * 24), new V(22, 24, 1), flat(0));
            }
        };
    }

    /** A clean piece of stone jumps off. */
    record Chip() implements Effect {
        @Override public int duration() { return 26; }
        @Override public void frame(int age, Canvas canvas) {
            for (int i = 0; i < 6; i++) {
                V way = new V(jitter(4, i) * .07, .05 + noise(5, i) * .08, .06 + noise(6, i) * .08);
                canvas.model(i, CHIP, way.mul(age).add(new V(0, -.012 * age * age, 0)), (i == 0 ? .17 : .08) * (1 - in(span(age, 14, 26))), Quat.axis(scatter(7, i), age * .5));
            }
            if (age < 8) star(canvas, 6, new V(0, 0, .05), .9 * (1 - span(age, 0, 8)), .5, Look.sheet(0xCCFFF2C0));
            if (age == 0) for (int i = 0; i < 5; i++) canvas.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "polished_blackstone"), new V(jitter(1, i) * .1, jitter(2, i) * .1, .05));
        }
    }
    /** Nothing broke. */
    record Spark() implements Effect {
        @Override public int duration() { return 10; }
        @Override public void frame(int age, Canvas canvas) {
            for (int i = 0; i < 4; i++) { V way = new V(jitter(8, i), noise(9, i) * .8, .5).unit(); canvas.beam(i, PlayVfx.SHINE, way.mul(.05 + age * .05), way.mul(.14 + age * .07), .025 * (1 - age / 10.0)); }
        }
    }
}
