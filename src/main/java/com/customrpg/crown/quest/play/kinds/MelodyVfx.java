package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.kinds.Melody.*;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.vfx.VfxShapes.*;

/** Twelve stones that hold light, some worn grass, and the one that is missing. */
final class MelodyVfx {
    /** Ticks after the last answer: the first stone joins in, all of them sound together, it breaks. */
    static final int RISE = 26, CHORD = 58, BREAK = 100;
    /** What the stone of a people is made of: its glass, the light inside, and the colour of that light. */
    private record Kind(String glass, String core, int color) {}
    private static final List<Kind> KINDS = List.of(new Kind("blue", "lapis_block", 0x6F9BFF), new Kind("lime", "verdant_froglight[axis=y]", 0xA8F07A), new Kind("orange", "shroomlight", 0xFFA04A), new Kind("light_gray", "raw_copper_block", 0xE09A6A),
            new Kind("green", "emerald_block", 0x5FD890), new Kind("red", "redstone_block", 0xFF5A4A), new Kind("white", "sea_lantern", 0xF4F8FF), new Kind("black", "magma_block", 0xFF7A3A),
            new Kind("brown", "honeycomb_block", 0xE8A24A), new Kind("purple", "amethyst_block", 0xC08AFF), new Kind("yellow", "ochre_froglight[axis=y]", 0xFFE68A), new Kind("gray", "prismarine_bricks", 0x9FD8D0));
    private static final Look FOOT = Look.block("mossy_cobblestone").shaded(), PALE = Look.block("sea_lantern"), CLEAR = Look.block("white_stained_glass"), CUT = Look.block("gray_concrete");
    private static final V EAST = new V(1, 0, 0);
    private MelodyVfx() {}

    private static double high(int people) { return 1.85 + .6 * noise(61, people); }
    /** 5 slots per stone, and 3 for the arrow. */
    static void stones(Canvas canvas, Circle circle, int age) {
        for (int i = 0; i < circle.stones.size(); i++) {
            Stone stone = circle.stones.get(i);
            Kind kind = KINDS.get(i);
            int since = age - stone.sung, off = age - circle.wrong;
            double out = circle.over < 0 ? 0 : span(age - circle.over, i, i + 26), come = pop(span(age, 4 + i * 3, 20 + i * 3)) * (1 - in(out));
            if (come < .02) continue;
            double song = since < 0 ? 0 : out(span(since, 0, 3)) * Math.exp(-Math.max(0, since - 3) * .075), glow = Math.max(song, stone.known && out == 0 ? .42 + .05 * Math.sin(age * .07 + i) : .1);
            double shiver = off < 30 ? .07 * Math.sin(off * 1.9 + i) * (1 - off / 30.0) : 0, high = high(i) * come, wide = 1 + .12 * song;
            V in = stone.at.mul(-1).unit(), at = stone.at.add(new V(0, .24 + .05 * Math.sin(age * .06 + i * 1.7) + .12 * song, 0));
            Quat face = Quat.look(in), lean = face.mul(Quat.axis(V.FORWARD, .09 * jitter(62, i) + shiver));
            canvas.model(i * 5, FOOT, stone.at.add(new V(0, .04, 0)), new V(1.1, .26, .8).mul(come), face.mul(Quat.axis(V.UP, .3 * jitter(63, i))));
            canvas.model(i * 5 + 1, Look.block(kind.glass + "_stained_glass"), at.add(lean.rotate(new V(0, high * .5, 0))), new V(wide, high, .52), lean);
            canvas.model(i * 5 + 2, Look.block(kind.glass + "_stained_glass"), at.add(lean.rotate(new V(.06, high * 1.04, 0))), new V(wide * .62, high * .3, .38), lean.mul(Quat.axis(V.FORWARD, .16)));
            // Asleep it is a vein in the glass, awake it fills it.
            Look core = Look.block(kind.core);
            canvas.model(i * 5 + 3, glow > .2 ? core : core.shaded(), at.add(lean.rotate(new V(0, high * .5, 0))), new V(.3 + .45 * glow, high * (.55 + .36 * glow), .16 + .14 * glow), lean);
            if (song > .12 && i < circle.names.size()) canvas.model(i * 5 + 4, Look.glyph(circle.names.get(i), (int) (255 * Math.min(1, song * 1.6)) << 24 | kind.color), at.add(new V(0, high * 1.2 + .42 + .25 * (1 - song), 0)).add(in.mul(.3)), .5, face);
            if (stone.known && (age + i * 9) % 46 == 0) canvas.point(Layer.DECORATION, Paint.dust(kind.color, .8f), at.add(new V(jitter(i, age) * .5, high * noise(i, age), 0)).add(in.mul(.4)));
        }
        if (circle.help >= 0 && circle.help < circle.stones.size()) PlayVfx.arrow(canvas, 60, circle.stones.get(circle.help).at.add(new V(0, high(circle.help) * 1.2 + .75, 0)), .6, age);
    }

    /** The place without a stone. Nothing grows where so many have stood and waited. */
    static void grass(Canvas canvas, Circle circle, int age) {
        int since = age - circle.called;
        double call = since < 0 || since > 60 ? 0 : swell(Math.sqrt(span(since, 0, 44)));
        canvas.model(0, Look.block("dirt_path").shaded(), new V(0, -.42, 0), new V(1.5, 1, 1.05), Quat.axis(V.UP, .12));
        canvas.model(1, Look.block("coarse_dirt").shaded(), new V(.12, -.445, .1), new V(1.9, 1, 1.4), Quat.axis(V.UP, -.2));
        for (int i = 0; i < 7; i++) {
            double a = i * Math.PI * 2 / 7 + .3 * jitter(64, i), r = 1.05 + .25 * noise(65, i);
            V away = VfxMath.polar(1, a, 0);
            // The blades bend away from something that is not there.
            canvas.model(2 + i, Look.block(i % 3 == 0 ? "fern" : "short_grass").shaded(), away.mul(r).add(new V(0, .28, 0)), .55 + .2 * noise(66, i), Quat.axis(new V(away.z(), 0, -away.x()), .12 + .5 * call));
        }
        if (call > .02) {
            for (int i = 0; i < 2; i++) canvas.model(9 + i, Look.sheet((int) (110 * call) << 24 | 0xF4F8FF), new V(0, .11 + .02 * i, 0), new V(1 + .9 * i + call, .5 + .7 * i + call, 1), flat(.12));
            if (age % 3 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_ASH, V.UP, .1), new V(jitter(age, 1) * .6, .2 + noise(age, 3) * 1.6, jitter(age, 2) * .4));
        }
        if (circle.help == Melody.PEOPLES) PlayVfx.arrow(canvas, 11, new V(0, 1.6, 0), .7, age);
    }

    /** A stone sings: bands of its colour run up along it and a thin line of light leaves its tip. */
    record Song(int people) implements Effect {
        private static final int SIDES = 6;
        @Override public int duration() { return 24; }
        @Override public void frame(int age, Canvas canvas) {
            Kind kind = KINDS.get(people);
            for (int band = 0; band < 2; band++) {
                double t = span(age, band * 5, 15 + band * 5);
                if (age >= band * 5 && t < 1) ring(canvas, band * SIDES, Look.block(kind.core), new V(0, .15 + (high(people) + .7) * out(t), 0), V.UP, .72 + .35 * t, SIDES, .09 * (1 - in(t)) + .01, age * .08 + band);
            }
            double up = out(span(age, 0, 10)), gone = in(span(age, 8, 24));
            if (gone < 1) canvas.beam(SIDES * 2, Look.block(kind.core), new V(0, high(people) + .5 + 4 * gone, 0), new V(0, high(people) + .6 + 4.5 * up, 0), .07 * (1 - gone) + .01);
            if (age == 0) for (int i = 0; i < 5; i++) canvas.point(Layer.IMPACT, Paint.trail(kind.color, scatter(67, i).mul(1.1).add(new V(0, .8, 0)), 18), new V(0, 1.2, 0));
        }
    }

    /** It rises, taller than the others and without a name: somebody has scraped it off. Threads of light reach it from all twelve. Then it breaks. @param toward the middle of the ring */
    record Thirteenth(V toward, List<V> others) implements Effect {
        private static final double HIGH = 3.8;
        private static final int SHARDS = 18, CUTS = 4;
        @Override public int duration() { return BREAK + 60; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 56; }
        @Override public void frame(int age, Canvas canvas) {
            if (age == 0) { canvas.sound(Layer.BODY, "block.note_block.flute", .9f, .5f); canvas.sound(Layer.BODY, "block.amethyst_block.resonate", 1, .5f); }
            if (age < BREAK) whole(canvas, age); else broken(canvas, age - BREAK);
        }
        private void whole(Canvas canvas, int age) {
            double up = smooth(span(age, 0, RISE)), full = out(span(age, CHORD, CHORD + 8)), last = span(age, BREAK - 10, BREAK), tremble = .02 * last * Math.sin(age * 2.7), high = HIGH * up;
            Quat face = Quat.look(toward);
            V foot = new V(tremble, .15, 0), middle = foot.add(new V(0, high / 2, 0));
            canvas.model(0, CLEAR, middle, new V(1.45, high, .66), face);
            canvas.model(1, CLEAR, foot.add(face.rotate(new V(.08, high * 1.02, 0))), new V(.95, high * .2, .44), face.mul(Quat.axis(V.FORWARD, .12)));
            canvas.model(2, PALE, middle, new V(.35 + .5 * full, high * .86, .2 + .16 * full), face);
            // Where the name was.
            for (int i = 0; i < CUTS; i++) canvas.beam(3 + i, CUT, foot.add(face.rotate(new V(-.5 + .06 * i, high * (.52 + .06 * i), .36))), foot.add(face.rotate(new V(.46 - .06 * (i % 2), high * (.59 + .06 * i), .36))), .06);
            canvas.model(7, Look.sheet((int) (90 * up) << 24 | 0xF4F8FF), new V(0, .13, 0), new V(3.2 + 2 * full, 2.6 + 2 * full, 1), flat(age * .01));
            canvas.model(8, Look.sheet((int) (60 * up) << 24 | 0xF4F8FF), new V(0, .15, 0), new V(3.2 + 3 * full, 2.6 + 3 * full, 1), flat(Math.PI / 4 - age * .01));
            for (int i = 0; i < others.size(); i++) {
                double t = out(span(age, RISE + i * 2, RISE + i * 2 + 12));
                if (t <= 0) continue;
                V from = others.get(i).add(new V(0, high(i), 0)), to = middle.add(new V(0, .4, 0));
                canvas.beam(9 + i, Look.block(KINDS.get(i).core), from, from.lerp(to, t), .025 + .025 * full * (1 - .6 * last));
                if ((age + i) % 6 == 0) canvas.point(Layer.BODY, Paint.trail(KINDS.get(i).color, to.sub(from), 24), from);
            }
            if (age < RISE) gather(canvas, Layer.BODY, 0xF4F8FF, foot.add(new V(0, 1.2, 0)), 2.6, 2, age, 14);
            if (age == CHORD) {
                canvas.sound(Layer.IMPACT, "block.bell.resonate", .8f, 1);
                wave(canvas, Layer.IMPACT, ParticleKind.END_ROD, new V(0, .4, 0), 18, .22);
            }
        }
        /** Upwards, like something that has been let go. */
        private void broken(Canvas canvas, int age) {
            if (age == 0) {
                canvas.sound(Layer.IMPACT, "block.amethyst_cluster.break", 1, .5f); canvas.sound(Layer.IMPACT, "block.glass.break", .6f, .6f);
                burst(canvas, Layer.IMPACT, ParticleKind.END_ROD, new V(0, 1.8, 0), 14, .12);
            }
            for (int i = 0; i < SHARDS; i++) {
                double life = 30 + 28 * noise(71, i), t = age / life, size = (.3 + .4 * noise(72, i)) * (1 - in(Math.min(1, t)));
                if (size < .02) continue;
                V way = VfxMath.polar(1, i * 2.4, 0), at = new V(jitter(73, i) * .5, .3 + HIGH * noise(74, i), jitter(75, i) * .2).add(way.mul((.4 + noise(76, i)) * out(Math.min(1, t)))).add(new V(0, 2.4 * t * t, 0));
                canvas.model(i, i % 3 == 0 ? PALE : CLEAR, at, new V(size * .5, size, size * .25), Quat.axis(scatter(77, i), .5 + age * .05 * (1 + noise(78, i))));
            }
        }
    }

    /** The big stones around the ring are older than all of this. For one chord they shine as well. */
    record Elders() implements Effect {
        private static final int STONES = 14;
        @Override public int duration() { return BREAK + 20; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas canvas) {
            double lit = out(span(age, CHORD, CHORD + 10)) * (1 - span(age, BREAK, BREAK + 14));
            if (lit < .02) return;
            for (int i = 0; i < STONES; i++) {
                double a = Math.PI * 2 * i / STONES, high = 9 * out(span(age, CHORD + i % 5, CHORD + 14 + i % 5));
                V at = VfxMath.polar(17, a, high / 2);
                canvas.model(i, Look.sheet((int) (70 * lit) << 24 | 0xDDF4FF), at, new V(1.5, Math.max(.05, high), 1), Quat.look(at.scale(new V(-1, 0, -1)).unit()));
                canvas.model(STONES + i, PALE, at.scale(new V(1.01, 1, 1.01)), new V(.08, Math.max(.05, high), .08), Quat.IDENTITY);
            }
        }
    }
}
