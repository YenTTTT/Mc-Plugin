package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.Scope.Draw;
import com.customrpg.crown.quest.play.kinds.Lamps.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.Location;

import java.util.List;

import static com.customrpg.crown.CrownVfx.star;
import static com.customrpg.crown.quest.play.kinds.Lamps.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Night that hangs across a street in sheets, lamps that take it away, and people who get their colours back. */
final class LampsVfx {
    private static final int BLACK = 0x05070B, WARM = 0xFFD98A;
    private static final double SOUTH = 6.5, MIDDLE = .5;
    /** Where the sheets of darkness hang. */
    private static final double FIRST = 22.5, EVERY = 4;
    private static final int SHEETS = 11, WAITING = 8, VEILS = 12;
    private static final Look SHADOW = Look.block("black_concrete").shaded(), COAL = Look.block("coal_block").shaded(), FIRE = Look.block("ochre_froglight"), LANTERN = Look.block("lantern"), PALE = Look.block("sea_lantern").light(7), SKIN = Look.block("stripped_birch_wood"), EYE = Look.block("black_concrete");
    private static final String[] COATS = {"red_wool", "lime_wool", "light_blue_wool", "orange_wool", "magenta_wool", "yellow_wool", "cyan_wool", "pink_wool"}, HATS = {"brown_wool", "hay_block", "gray_wool", "black_wool", "white_wool", "brown_terracotta", "orange_terracotta", "brown_wool"};
    /** Everybody who stands along the avenue, on both sides: how far from its middle, and where. They are blocks of the map. */
    private static final int[][] PEOPLE = {{7, -20}, {8, -18}, {7, -15}, {10, -14}, {8, -13}, {7, -10}, {10, -9}, {8, -8}, {7, -5}, {10, -4}, {8, -3}, {7, 0}, {10, 1}, {8, 2}, {7, 5}, {10, 6}, {8, 7}, {7, 10}, {10, 11}, {8, 12}, {7, 15}, {10, 16}, {8, 17}, {7, 20}, {10, 21}, {8, 22}, {10, 26}, {8, 27}};
    private LampsVfx() {}

    private static V local(Location at) { return new V(at.getX() - MIDDLE, at.getY() - FLOOR, at.getZ() - SOUTH); }
    private static V local(double x, double y, double z) { return new V(x, y, z - SOUTH); }
    /** In the end the light runs from the gate to the stairs. Ticks until it reaches a place. */
    static int spreads(double z) { return 10 + (int) ((z + 20) * 1.25); }

    /** Sheets across the avenue that thin out where there is light, and two along its sides. */
    static Draw night(Lamps scene) {
        return (age, canvas) -> {
            int burning = 0;
            for (Post post : scene.posts) if (post.lit >= 0) burning++;
            for (int i = 0; i < SHEETS; i++) {
                double z = FIRST - i * EVERY, dark = 1;
                if (scene.lamp != null) dark *= span(Math.abs(scene.lamp.getZ() - z), 3.5, 9);
                for (Post post : scene.posts) if (post.lit >= 0) dark *= 1 - .6 * (1 - span(Math.abs(post.at.getZ() - z), 4, 9)) * out(span(age - post.lit, 0, 30));
                if (scene.whole >= 0) dark *= 1 - span(age - scene.whole, spreads(z) - 8, spreads(z) + 10);
                int alpha = (int) (158 * dark);
                if (alpha > 5) canvas.model(i, Look.panel(alpha << 24 | BLACK), local(0, 7, z + .3 * Math.sin(age * .03 + i)), new V(24, 16, 1), Quat.IDENTITY);
            }
            double beside = (1 - burning / 8.0 * .75) * (scene.whole < 0 ? 1 : 1 - span(age - scene.whole, 20, 80));
            for (int side = -1; side <= 1; side += 2) for (int half = 0; half < 2; half++) if (beside > .03)
                canvas.model(24 + side + half, Look.sheet((int) (185 * beside) << 24 | BLACK), local(side * 12, 7, 14 - half * 24), new V(24, 16, 1), Quat.look(new V(-side, 0, 0)));
        };
    }

    /** 16 slots for each post: the lamp and who stands beside it, or the ring in which the light has to be held. */
    static Draw street(Lamps scene, List<Post> posts) {
        return (age, canvas) -> {
            for (int i = 0; i < posts.size(); i++) {
                Post post = posts.get(i);
                int slot = i * 16;
                V lamp = local(post.at).add(new V(0, 3.45, 0));
                if (post.lit < 0 && post.near) post.hold.draw(canvas, slot, local(post.hold.at()).add(new V(0, .03, 0)), age);
                else if (post.lit < 0) canvas.model(slot, COAL, lamp, new V(.56, .72, .56), Quat.IDENTITY);
                else burning(canvas, slot, lamp, age - post.lit, post.number, age);
                // The ring needs all sixteen, so whoever has a name already waits until the lamp burns again.
                if (post.called >= 0 && (post.lit >= 0 || !post.near)) named(canvas, slot + 9, post, age - post.called, age);
            }
        };
    }
    /** 6 slots. Light on the ground, brighter towards its middle. */
    private static void pool(Canvas canvas, int slot, V at, double size, int alpha) {
        for (int i = 0; i < 6; i++) canvas.model(slot + i, Look.sheet(alpha << 24 | WARM), at.add(new V(0, i * .006, 0)), size * (1 - .29 * (i / 2)), flat(i * Math.PI / 4 + i / 2 * Math.PI / 8));
    }
    /** 9 slots. A flame that jumps up in the lamp, and its light on the ground. */
    private static void burning(Canvas canvas, int slot, V lamp, int since, int number, int age) {
        double up = pop(span(since, 0, 10)), flicker = 1 + .05 * Math.sin(age * .23 + number * 2);
        canvas.model(slot, LANTERN, lamp.add(new V(0, .26, 0)), 1.25 * up, Quat.axis(V.UP, .1 * Math.sin(age * .04 + number)));
        star(canvas, slot + 1, lamp, (1.7 + 1.6 * swell(span(since, 0, 16))) * flicker, age * .02 + number, Look.sheet(0x70FFD98A));
        pool(canvas, slot + 3, new V(lamp.x() * .84, .06, lamp.z()), 1.55 * LIGHT * out(span(since, 2, 26)) * flicker, 0x15);
        if (since == 0) burst(canvas, Layer.IMPACT, ParticleKind.FLAME, lamp, 12, .1);
    }
    /** 7 slots. A coat, hair, a face with two eyes, and the name above. */
    private static void named(Canvas canvas, int slot, Post post, int since, int age) {
        double in = out(span(since, 16, 34));
        if (in < .02) return;
        V at = local(MIDDLE + post.side * PERSON - MIDDLE, 0, post.named);
        Quat turn = Quat.look(new V(-post.side, 0, 0));
        canvas.model(slot, Look.block(COATS[post.number]).light(13), at.add(new V(0, .5 * in, 0)), new V(.78, in, .6), turn);
        canvas.model(slot + 1, Look.block(HATS[post.number]).light(13), at.add(new V(0, 2.02 + .5 * (1 - in), 0)), new V(1.1, .34 * in, 1.1), turn);
        canvas.model(slot + 2, SKIN, at.add(turn.rotate(new V(0, 1.46, .5))), new V(.94 * in, .8, .06), turn);
        boolean blink = (age + post.number * 31) % 90 < 5;
        for (int eye = 0; eye < 2; eye++) canvas.model(slot + 3 + eye, EYE, at.add(turn.rotate(new V(eye == 0 ? -.2 : .2, 1.5, .54))), new V(.13, blink ? .03 : .2 * in, .05), turn);
        Look name = Look.glyph(post.name, (int) (255 * in) << 24 | WARM);
        // One towards those who come, one towards those who look back.
        V over = at.add(new V(-post.side * .3, 2.75 + .05 * Math.sin(age * .06 + post.number), 0));
        canvas.model(slot + 5, name, over, .8, Quat.look(new V(-post.side * .8, 0, 1)));
        canvas.model(slot + 6, name, over, .8, Quat.look(new V(-post.side * .8, 0, -1)));
    }

    /** The light that is carried, or lies there and waits. */
    static Draw light(Lamps scene) {
        return (age, canvas) -> {
            if (scene.lamp == null) return;
            V at = local(scene.lamp);
            double breath = 1 + .025 * Math.sin(age * .17) + .015 * Math.sin(age * .41);
            pool(canvas, 26, at.add(new V(0, .1, 0)), LIGHT * 1.7 * breath, 0x18);
            // Its edge: beyond it a blow meets nothing.
            for (int i = 0; i < 18; i++) {
                double a = i * Math.PI / 9 + age * .004;
                canvas.model(i, PlayVfx.DIM, at.add(new V(Math.sin(a) * LIGHT * breath, .1, Math.cos(a) * LIGHT * breath)), new V(1.15, .16, 1), flat(a));
            }
            if (age % 5 == 0) canvas.point(Layer.DECORATION, Paint.moving(ParticleKind.SMALL_FLAME, V.UP, .02), at.add(new V(jitter(1, age) * 2.5, .4 + noise(2, age) * 1.6, jitter(3, age) * 2.5)));
            if (scene.carrier != null) return;
            canvas.model(20, LANTERN, at.add(new V(0, .62, 0)), 1.2, Quat.axis(V.UP, .3));
            star(canvas, 21, at.add(new V(0, .3, 0)), 1.5 * breath, age * .03, Look.sheet(0x80FFD98A));
            PlayVfx.arrow(canvas, 23, at.add(new V(0, 1.5, 0)), .9, age);
        };
    }

    /** 5 slots for everyone who waits, 2 for everyone who walks about in the dark. */
    static Draw shades(Lamps scene) {
        return (age, canvas) -> {
            for (int i = 0; i < Math.min(WAITING, scene.shades.size()); i++) shade(canvas, i * 5, scene.shades.get(i), age + i * 17);
            int slot = WAITING * 5;
            for (var foe : scene.veiled) {
                if (slot >= WAITING * 5 + VEILS * 2) break;
                if (foe.equals(scene.keeper)) continue;
                V at = local(foe.getLocation());
                for (int i = 0; i < 2; i++) canvas.model(slot++, Look.block("black_stained_glass").shaded(), at.add(new V(0, 1 + .06 * Math.sin(age * .1 + i), 0)), new V(.95 + .2 * i, 2.1 - .3 * i, .95 + .2 * i), Quat.axis(V.UP, age * (i == 0 ? .05 : -.07)));
            }
        };
    }
    private static void shade(Canvas canvas, int slot, Shade shade, int age) {
        V at = local(shade.at());
        Quat turn = Quat.axis(V.UP, shade.turn());
        double breath = .02 * Math.sin(age * .06);
        canvas.model(slot, SHADOW, at.add(new V(0, .42, 0)), new V(.46, .84, .28), turn);
        canvas.model(slot + 1, SHADOW, at.add(new V(0, 1.14 + breath, 0)), new V(.86, .66, .38), turn);
        canvas.model(slot + 2, SHADOW, at.add(new V(0, 1.7 + breath, 0)), new V(.46, .46, .46), turn);
        canvas.model(slot + 3, PALE, at.add(turn.rotate(new V(0, 1.72 + breath, .235))), new V(.3, .05, .02), turn);
        canvas.beam(slot + 4, SHADOW, at.add(turn.rotate(new V(.5, .95, .1))), at.add(turn.rotate(new V(.56, 0, .5))), .1);
    }
    /** Darkness comes off somebody in pieces. */
    record Tear() implements Effect {
        @Override public int duration() { return 22; }
        @Override public void frame(int age, Canvas canvas) {
            debris(canvas, 0, SHADOW, 9, new V(0, 1.2, 0), .15, .2, age, .34 * (1 - span(age, 8, 22)) + .01);
            if (age == 0) { canvas.sound(Layer.IMPACT, "block.candle.break", .7f, .6f); burst(canvas, Layer.IMPACT, ParticleKind.SMOKE, new V(0, 1.1, 0), 12, .08); }
        }
    }

    /** The one before the gate, and the light of the street that is turned on him. 4 slots for each beam. */
    static Draw beams(Lamps scene) {
        return (age, canvas) -> {
            if (!scene.gate) return;
            boolean gone = scene.keeper == null || !scene.keeper.isValid() || scene.whole >= 0;
            V him = gone ? local(0, 1.8, -15) : local(scene.keeper.getLocation()).add(new V(0, 1.8, 0));
            for (Post post : scene.posts) {
                int slot = post.number * 4, since = age - post.turned;
                V lamp = local(post.at).add(new V(0, 3.45, 0));
                if (scene.whole >= 0) continue;
                if (!post.shines(age)) { if (!post.rests(age)) PlayVfx.arrow(canvas, slot, lamp.add(new V(0, .9, 0)), .7, age + post.number * 9); continue; }
                double run = out(span(since, 0, 8)), thin = (1 - in(span(since, BEAM - 24, BEAM))) * (1 + .08 * Math.sin(age * .5 + post.number));
                V end = lamp.lerp(him, run), half = lamp.lerp(end, .5);
                Look shine = Look.block("yellow_stained_glass");
                canvas.beam(slot, shine, lamp, half, .2 * thin);
                canvas.beam(slot + 1, shine, half, end, .38 * thin);
                canvas.beam(slot + 2, FIRE, lamp, half, .07 * thin);
                canvas.beam(slot + 3, FIRE, half, end, .1 * thin);
                if (since == 8) burst(canvas, Layer.IMPACT, ParticleKind.END_ROD, him, 10, .15);
            }
            if (gone || !scene.veiled.contains(scene.keeper)) return;
            // Taller than he is, and it never holds still.
            for (int i = 0; i < 9; i++) {
                double a = i * 2.4 + age * .03 * (i % 2 == 0 ? 1 : -1), high = .4 + i * .38, wide = 2 - .14 * i + .06 * Math.sin(age * .13 + i);
                canvas.model(40 + i, i % 3 == 2 ? Look.block("black_stained_glass").shaded() : SHADOW, him.add(new V(Math.sin(a) * .16, high - 1.8, Math.cos(a) * .16)), new V(wide, .82, wide), Quat.axis(new V(.1, 1, .05 * i), a));
            }
            for (int eye = -1; eye <= 1; eye += 2) canvas.model(50 + eye, Look.block("verdant_froglight"), him.add(new V(.2 * eye, 1.35, .66)), new V(.24, .09, .05), Quat.IDENTITY);
        };
    }
    /** When the whole street burns, everybody in it holds a light. */
    static Draw people(Lamps scene) {
        return (age, canvas) -> {
            if (scene.whole < 0) return;
            // One long glow over the pavement on both sides.
            for (int i = 0; i < 4; i++) {
                double lit = out(span(age - scene.whole, spreads(i < 2 ? -8 : 16) - 14, spreads(i < 2 ? -8 : 16) + 24));
                canvas.model(56 + i, Look.sheet((int) (84 * lit) << 24 | WARM), local(i % 2 == 0 ? -9 : 9, .045, i < 2 ? -8 : 16), new V(6.5, 24, 1), flat(0));
            }
            for (int i = 0; i < PEOPLE.length * 2; i++) {
                int[] who = PEOPLE[i / 2];
                int side = i % 2 == 0 ? -1 : 1, since = age - scene.whole - spreads(who[1]) - i % 3 * 2;
                double lit = pop(span(since, 0, 8));
                if (since < 0) continue;
                V hands = local(side * (who[0] - .66), .62 + .03 * Math.sin(age * .11 + i), who[1] + .5);
                canvas.model(i, FIRE, hands, new V(.15, .4 + .06 * Math.sin(age * .3 + i * 1.7), .15).mul(lit + .01), Quat.axis(V.UP, age * .05 + i));
                if (since == 0) canvas.point(Layer.IMPACT, Paint.of(ParticleKind.FLAME), hands);
            }
        };
    }
}
