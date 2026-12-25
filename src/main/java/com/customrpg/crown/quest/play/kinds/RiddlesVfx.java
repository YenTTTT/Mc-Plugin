package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.kinds.Riddles.*;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.vfx.VfxShapes.*;

/** Crowns that speak, small flames, bony hands, and a tomb in which nobody has ever been. */
final class RiddlesVfx {
    /** Pictures over which the rows of candles are spread. */
    static final int PARTS = 4;
    private static final int SIDES = 6, CANDLES = 10;
    private static final String[] WAX = {"blue_candle", "lime_candle", "orange_candle", "cyan_candle", "green_candle", "red_candle", "white_candle", "black_candle", "brown_candle", "purple_candle", "yellow_candle", "gray_candle"};
    private static final Look GOLD = Look.block("gold_block"), HOT = Look.block("ochre_froglight[axis=y]"), SOUL = Look.block("sea_lantern"), GEM = Look.block("light_blue_stained_glass"),
            BONE = Look.block("bone_block").shaded(), DARK = Look.block("black_concrete"), PLATE = Look.block("smooth_stone").shaded(), CLOTH = Look.block("white_wool").shaded(), RIM = Look.block("polished_deepslate").shaded();
    private RiddlesVfx() {}

    /** 14 slots. An old crown: a band, points, and a cold light in it. */
    private static void crown(Canvas canvas, int slot, V at, double size, double spin, Quat tilt, double glow) {
        if (size < .03) return;
        for (int i = 0; i < SIDES; i++) {
            double a = i * Math.PI * 2 / SIDES, b = a + Math.PI * 2 / SIDES;
            canvas.beam(slot + i, GOLD, at.add(tilt.rotate(VfxMath.polar(size, a + spin, 0))), at.add(tilt.rotate(VfxMath.polar(size, b + spin, 0))), size * .24);
            double high = size * (i % 2 == 0 ? .95 : .6);
            canvas.model(slot + SIDES + i, i % 2 == 0 ? GOLD : HOT, at.add(tilt.rotate(VfxMath.polar(size * 1.03, a + spin, high * .5))), new V(size * .2, high, size * .14), tilt.mul(Quat.axis(V.UP, a + spin)));
        }
        if (glow > .03) for (int i = 0; i < 2; i++) canvas.model(slot + SIDES * 2 + i, i == 0 ? SOUL : GEM, at.add(tilt.rotate(new V(0, size * .3, 0))), size * (i == 0 ? .3 : .55) * (.6 + glow), Quat.axis(new V(1, 1, 0).unit(), spin * (2 + i)));
    }
    /** 14 slots. Whoever is boasting right now, seen only by his crown. */
    static void speaker(Canvas canvas, Hall hall, int age) {
        int since = age - hall.spoke;
        if (!hall.asking || since < 0) return;
        double talk = since < 70 ? Math.abs(Math.sin(since * .32)) * (1 - since / 70.0) : 0, come = pop(span(since, 0, 14));
        V at = new V(0, 3.5 + .12 * Math.sin(age * .07) + .1 * talk, 0);
        crown(canvas, 0, at, .62 * come + .06 * talk, age * .03, Quat.axis(new V(1, 0, 0), .16 * talk), .35 + talk);
        if (age % 5 == 0) canvas.point(Layer.DECORATION, Paint.moving(ParticleKind.SOUL_FLAME, V.UP, .02), at.add(new V(jitter(age, 1) * .4, -.3, jitter(age, 2) * .4)));
        if (since < 60 && since % 10 == 0) circle(canvas, Layer.BODY, Paint.of(ParticleKind.ENCHANT), at, V.UP, 1.5, 6, age);
    }

    /** 24 slots, and 3 for an arrow. A worn place before every tomb where people have bowed for three hundred years. */
    static void marks(Canvas canvas, Hall hall, List<Tomb> tombs, int age) {
        if (!hall.asking || hall.opened >= 0) return;
        for (int i = 0; i < tombs.size(); i++) {
            Tomb tomb = tombs.get(i);
            boolean near = hall.visited.contains(tomb);
            if (tomb.lit >= 0) continue;
            V at = tomb.before().sub(Riddles.MIDDLE);
            canvas.model(i * 2, Look.sheet(near ? 0xAAFFE2A0 : 0x3CFFE2A0), at.add(new V(0, .06, 0)), new V(1.1, 1.1, 1), flat(0));
            if (near) canvas.model(i * 2 + 1, Look.sheet(0x55FFD97A), at.add(new V(0, .08, 0)), new V(1.5, 1.5, 1), flat(Math.PI / 4 + .1 * Math.sin(age * .1)));
        }
        if (hall.shown != null) PlayVfx.arrow(canvas, 24, hall.shown.before().sub(Riddles.MIDDLE).add(new V(0, 2.6, 0)), .8, age);
    }

    /** 2 slots. @param lit 0 to 1 @param gone ticks since it went out, below zero while it burns */
    private static void candle(Canvas canvas, int slot, String wax, V at, double size, double lit, int gone, int age, Look fire) {
        canvas.model(slot, Look.block(wax + "[candles=1,lit=false]").shaded(), at.add(new V(0, size / 2, 0)), size, Quat.axis(V.UP, slot));
        double flick = 1 + .18 * Math.sin(age * .5 + slot * 1.9) + .1 * Math.sin(age * .83 + slot), burn = lit * (gone < 0 ? 1 : 0);
        V tip = at.add(new V(0, size * .46, 0));
        if (burn > .03) canvas.model(slot + 1, fire, tip.add(new V(0, .13 * flick * burn, 0)), new V(.12, .34 * flick * burn, .12), Quat.axis(new V(1, 0, .4).unit(), .12 * Math.sin(age * .31 + slot)));
        else if (gone >= 0 && gone < 40 && (gone + slot) % 6 == 0) canvas.point(Layer.DECORATION, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .04), tip);
    }
    /** 20 slots for candles, 14 for the crown, 3 for the light on the lid. @param since ticks since the king has been recognised */
    static void tomb(Canvas canvas, Hall hall, Tomb tomb, int since, int age) {
        int gone = hall.out < 0 ? -1 : age - hall.out;
        for (int i = 0; i < CANDLES; i++) {
            double come = span(since, Riddles.FLIGHT + i * 3, Riddles.FLIGHT + 8 + i * 3);
            if (come <= 0) continue;
            V at = i < 8 ? new V(-1.5 + i / 2 + .12 * jitter(tomb.people, i), 1, (i % 2 * 2 - 1) * (1 + .15 * jitter(tomb.people, i + 9))) : new V(tomb.front.x() * 2.5, 0, (i % 2 * 2 - 1) * 1.15);
            candle(canvas, i * 2, WAX[tomb.people], at, (1.25 + .8 * noise(tomb.people, i)) * pop(come), come, gone, age, HOT);
        }
        double fly = smooth(span(since, 0, Riddles.FLIGHT));
        V home = new V(0, 2.08, 0), from = Riddles.MIDDLE.sub(tomb.at).add(new V(0, 3.5, 0)), at = VfxMath.bezier(from, from.add(new V(0, 2, 0)), home.add(new V(0, 2.4, 0)), home, fly);
        // When the light goes, the crown falls off the tomb as well.
        double drop = gone < 0 ? 0 : in(span(gone, 4, 20)), left = 1 - span(gone, 44, 60);
        if (left > 0) crown(canvas, CANDLES * 2, at.add(tomb.front.mul(2.6 * drop)).add(new V(0, -1.85 * drop, 0)), .62 * left, fly < 1 ? since * .25 : tomb.people, Quat.axis(new V(0, 0, 1), -tomb.front.x() * 1.9 * drop), gone < 0 ? .3 : 0);
        double shine = span(since, Riddles.FLIGHT, Riddles.FLIGHT + 12) * (gone < 0 ? 1 : 0);
        if (shine > 0) for (int i = 0; i < 2; i++) canvas.model(CANDLES * 2 + 14 + i, Look.sheet((int) (70 * shine) << 24 | 0xFFE2A0), new V(0, 1.55, (i * 2 - 1) * .52), new V(4 * shine, 1, 1), Quat.look(new V(0, 0, i * 2 - 1)));
        if (fly > 0 && fly < 1 && since % 2 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), at);
        if (since == Riddles.FLIGHT) burst(canvas, Layer.IMPACT, ParticleKind.WAX_ON, home, 12, .3);
        if (gone == 20) canvas.soundAt(Layer.IMPACT, tomb.front.mul(2.6), "block.chain.fall", .8f, 1.4f);
    }

    /** Two hands come out of the tomb, find its edge and pull; forward is the side of the sign. */
    record Rise() implements Effect {
        @Override public int duration() { return 40; }
        @Override public void frame(int age, Canvas canvas) {
            double up = pop(span(age, 0, 9)), pull = in(span(age, 14, 24)), gone = 1 - span(age, 28, 38);
            if (gone > .03) for (int side = 0; side < 2; side++) {
                int s = side * 2 - 1;
                V wrist = new V(s * .95, .9 + .75 * up - .25 * pull, 1.5 + .35 * up), palm = wrist.add(new V(0, .3 * gone, .22 + .25 * pull));
                canvas.beam(side * 6, BONE, new V(s * .75, .5, 1.1), wrist, .17 * gone);
                canvas.model(side * 6 + 1, BONE, palm, new V(.36, .3, .14).mul(gone), Quat.axis(new V(1, 0, 0), .5 + pull));
                for (int f = 0; f < 4; f++) {
                    V knuckle = palm.add(new V((f - 1.5) * .11, .14, .04));
                    canvas.beam(side * 6 + 2 + f, BONE, knuckle, knuckle.add(new V((f - 1.5) * .05, (.3 - .42 * pull) * gone, (.08 + .3 * pull) * gone)), .07);
                }
            }
            if (age < 20) debris(canvas, 12, RIM, 6, new V(0, 1.1, 1.3), .09, .2, age, .2);
            for (int i = 0; i < 2; i++) canvas.model(18 + i, Look.sheet((int) (110 * swell(span(age, 0, 40))) << 24 | 0x7FE3DA), new V(0, 1.02 + .02 * i, 1.1), new V(2.6 - i, 1.2 - .4 * i, 1), flat(0));
            if (age < 24 && age % 3 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .06), new V(jitter(age, 1), 1.1, 1.2));
            if (age == 0) canvas.sound(Layer.BODY, "entity.skeleton.ambient", .8f, .6f);
            if (age == 12) canvas.sound(Layer.BODY, "block.bone_block.break", .7f, .7f);
        }
    }

    /** Twelve voices at once: a word above every tomb, for everybody who ever signed. */
    record Whispers(List<Tomb> tombs, List<String> words) implements Effect {
        private static final int EACH = 5, STAY = 52;
        @Override public int duration() { return 12 * EACH + STAY; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas canvas) {
            for (int i = 0; i < tombs.size(); i++) {
                Tomb tomb = tombs.get(i);
                int t = age - i * EACH;
                double seen = swell(Math.sqrt(span(t, 0, STAY)));
                if (t <= 0 || seen < .05) continue;
                V at = tomb.at.sub(Riddles.MIDDLE).add(tomb.front.mul(1.6 + .012 * t)).add(new V(.04 * jitter(i, t), 3.1 + .006 * t, .04 * jitter(i + 20, t)));
                canvas.model(i, Look.glyph(words.get(i % words.size()), (int) (235 * seen) << 24 | 0xBFEFF0), at, .62, Quat.look(tomb.front));
            }
        }
    }

    /** 12 slots. The front of the tomb without a name comes down. Behind it: a clean cloth, a pillow, nobody. */
    static void last(Canvas canvas, Hall hall, int age) {
        int since = age - hall.opened;
        if (hall.opened < 0 || hall.back >= 0 && age - hall.back > 40) return;
        double shake = since < 10 ? .04 * Math.sin(since * 2.4) : 0, fall = in(span(since, 10, 22)), bounce = .06 * swell(span(since, 22, 30));
        // The plate stands on the edge of the tomb and tips over it.
        V foot = new V(shake, 1.04 - .9 * in(span(since, 16, 22)), -.62 - 1.35 * span(since, 14, 22));
        Quat tip = Quat.axis(new V(1, 0, 0), -Math.PI / 2 * fall + bounce);
        canvas.model(0, PLATE, foot.add(tip.rotate(new V(0, .5, 0))), new V(5, .98, .14), tip);
        canvas.model(1, DARK, new V(0, 1.5, -.46), new V(4.7, .84, .1), Quat.IDENTITY);
        for (int i = 0; i < 2; i++) {
            canvas.model(2 + i, RIM, new V((i * 2 - 1) * 2.42, 1.5, -.5), new V(.18, 1, .16), Quat.IDENTITY);
            canvas.model(4 + i, RIM, new V(0, 1.05 + i * .9, -.5), new V(5, .12, .16), Quat.IDENTITY);
        }
        double seen = span(since, 16, 34);
        canvas.model(6, CLOTH, new V(0, 1.16, -.58), new V(4.2, .1, .2), Quat.IDENTITY);
        canvas.model(7, CLOTH, new V(-1.7, 1.28, -.57), new V(.7, .2, .2), Quat.axis(V.FORWARD, .05));
        if (seen > 0) canvas.model(8, Look.sheet((int) (60 * seen) << 24 | 0x9FF5E6), new V(0, 1.45, -.7), new V(4.4, .7, 1), Quat.look(V.FORWARD.mul(-1)));
        if (since == 22) { wave(canvas, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .2, -2.4), 14, .14); burst(canvas, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .3, -2.4), 8, .1); }
        if (since > 22 && since < 120 && age % 7 == 0) canvas.point(Layer.DECORATION, Paint.of(ParticleKind.WHITE_ASH), new V(jitter(age, 1) * 2, 1.6, -.9));
    }

    /** Middle of a row of candles. The first is near the door, the thirteenth before the tomb without a name. */
    static V row(int row) { return new V(Riddles.MIDDLE.x(), Riddles.FLOOR, -26.4 + 2.35 * row); }
    /** Ticks after which a row is lit. The last one takes a moment longer. */
    static int lit(int row) { return row * 6 + (row >= Riddles.ROWS - 1 ? 22 : 0); }
    /** At most 60 slots: up to four rows in one picture, and the light each of them throws on the floor. */
    static void rows(Canvas canvas, Hall hall, int part, int age) {
        V origin = row(part * 4 + 1);
        for (int i = part * 4; i < Math.min(Riddles.ROWS, part * 4 + 4); i++) {
            double warm = span(age - hall.back - lit(i), 2, 20);
            if (warm > 0) canvas.model(4 * Riddles.ROW * 2 + i - part * 4, Look.sheet((int) (58 * warm + 6 * Math.sin(age * .2 + i)) << 24 | (i == Riddles.ROWS - 1 ? 0xBFEFF0 : 0xFFC870)), row(i).sub(origin).add(new V(0, .04, 0)), new V(8.4 * warm, 1.9, 1), flat(0));
            row(canvas, hall, part, i, origin, age);
        }
    }
    private static void row(Canvas canvas, Hall hall, int part, int i, V origin, int age) {
        boolean last = i == Riddles.ROWS - 1;
        for (int k = 0; k < Riddles.ROW; k++) {
            int side = Math.abs(k - Riddles.ROW / 2), since = age - hall.back - lit(i) - side * 2;
            if (since < 0) continue;
            V at = row(i).sub(origin).add(new V((k - Riddles.ROW / 2) * 1.12, 0, .12 * jitter(i, k) + .1 * side));
            candle(canvas, ((i - part * 4) * Riddles.ROW + k) * 2, last ? "light_blue_candle" : "white_candle", at, (1.2 + .6 * noise(i, k) + (last ? .7 : 0)) * pop(span(since, 0, 8)), span(since, 4, 12), -1, age, last ? SOUL : HOT);
            if (last && since == 6) canvas.point(Layer.IMPACT, Paint.of(ParticleKind.SOUL_FLAME), at.add(new V(0, 1, 0)));
        }
    }
}
