package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.kinds.Trial.*;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.crown.CrownVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Golden scales under a dome, a feather, and five things that prove something. */
final class TrialVfx {
    private static final Look GOLD = Look.block("gold_block"), DEEP = Look.block("raw_gold_block").light(13), WHITE = Look.block("quartz_block"), SHINE = Look.block("ochre_froglight[axis=y]"), DARK = Look.block("gray_concrete"), CREAM = Look.block("smooth_sandstone"), INK = Look.block("brown_terracotta"), WAX = Look.block("red_concrete");
    private static final V EAST = new V(1, 0, 0);
    private static final double PAN = .95, DOME = 14;
    private static final int LINKS = 4, RIM = 6;
    private TrialVfx() {}

    /** How far above its place it still is. It comes down a little too far first. */
    static double lowered(int age, int ticks) { return (1 - pop(span(age, 0, ticks))) * DOME; }
    /** 62 slots. */
    static void scales(Canvas canvas, Scales scales, double up, int age) {
        V hub = new V(0, up, 0);
        chain(canvas, 0, hub.add(new V(0, .5, 0)), new V(0, Math.max(up + .9, DOME), 0), 7, 0, .8);
        Quat turn = Quat.axis(V.FORWARD, scales.tilt);
        canvas.model(7, GOLD, hub, new V(.84, .84, .6), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
        canvas.model(8, DEEP, hub, new V(.8, .8, .5), turn);
        canvas.model(9, SHINE, hub, new V(.4, .4, .74), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
        // A needle that shows how far it is from the truth.
        column(canvas, 10, WHITE, hub, turn.rotate(new V(0, -1, 0)), 1.35, .13, 0);
        for (int side = -1; side <= 1; side += 2) {
            int slot = 11 + (side + 1) / 2 * 25;
            V along = turn.rotate(EAST.mul(side)), end = hub.add(scales.end(side)), pan = hub.add(scales.pan(side)), above = turn.rotate(V.UP);
            canvas.beam(slot, GOLD, hub.add(along.mul(.2)), hub.add(along.mul(1.9)), .44);
            canvas.beam(slot + 1, GOLD, hub.add(along.mul(1.8)), end, .3);
            canvas.model(slot + 2, DEEP, end, new V(.46, .46, .46), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            // Wings grow out of the hub.
            for (int i = 0; i < 3; i++) {
                V feather = along.mul(1).add(above.mul(.55 + .5 * i)).unit();
                double beat = .05 * Math.sin(age * .08 + i * .6);
                canvas.model(slot + 3 + i, WHITE, hub.add(above.mul(.3)).add(feather.add(above.mul(beat)).mul(.95 - .12 * i)), new V(.32, 1.6 - .25 * i, .1), orient(feather, V.FORWARD));
            }
            for (int i = 0; i < 3; i++) chain(canvas, slot + 6 + i * LINKS, end, pan.add(VfxMath.polar(PAN * .92, Math.PI * 2 * i / 3 + Math.PI / 6, .1)), LINKS, 0, .55);
            Quat lean = Quat.axis(V.FORWARD, -.5 * scales.sway);
            canvas.model(slot + 18, DEEP, pan, new V(PAN * 1.55, .08, PAN * 1.55), lean);
            for (int i = 0; i < RIM; i++) {
                double a = Math.PI * 2 * i / RIM;
                canvas.model(slot + 19 + i, GOLD, pan.add(lean.rotate(VfxMath.polar(PAN * .9, a, .1))), new V(PAN * 1.12, .22, .14), lean.mul(Quat.axis(V.UP, a)));
            }
        }
    }

    /** What lies on the pans, the light from the dome and a star for every answer. */
    static void weights(Canvas canvas, Trial trial, double up, int age) {
        V lift = new V(0, up, 0), feather = lift.add(trial.scales.pan(-1)).add(new V(0, .75 + .04 * Math.sin(age * .1), 0));
        if (trial.burning < 0) canvas.model(0, Look.item("feather"), feather, 1.25, Quat.axis(V.UP, .35 * Math.sin(age * .04)).mul(Quat.axis(V.FORWARD, .5)));
        else burning(canvas, feather, age - trial.burning);
        for (Proof proof : Proof.values()) if (trial.places.get(proof) == Place.PAN) {
            double since = trial.believed.isEmpty() ? -1 : age - trial.believed.getLast(), gone = in(span(since, 34, 58)), hop = Math.max(0, trial.scales.tilt - .3) * 3;
            if (since < 58) thing(canvas, 14, proof, lift.add(trial.scales.pan(1)).add(new V(0, .62 + 2.2 * gone + hop, 0)), 1.15 * (1 - gone), 0);
        }
        for (int i = 0; i < trial.believed.size(); i++) {
            int since = age - trial.believed.get(i);
            // Every answer that was believed stays above the beam.
            star(canvas, 32 + i * 2, lift.add(new V((i - 1) * 1.1, 1.75 + .25 * (i % 2) + .06 * Math.sin(age * .1 + i), 0)), .75 * pop(span(since, 30, 44)), age * .05, SHINE);
            if (since > 64) continue;
            double light = envelope(since, 6, 64, 22);
            V foot = trial.scales.pan(1).sub(new V(0, .2, 0));
            for (int k = 0; k < 3; k++) canvas.model(40 + k, Look.panel((int) (74 * light) << 24 | 0xFFE9B0), foot.add(new V(0, 9, 0)), new V((1.5 + .5 * k) * light + .01, 18, 1), Quat.axis(V.UP, Math.PI / 3 * k + .2));
            if (since == 0) burst(canvas, Layer.IMPACT, ParticleKind.WAX_ON, foot.add(new V(0, .8, 0)), 14, .5);
            if (since % 6 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.END_ROD, new V(0, -1, 0), .12), foot.add(new V(jitter(1, since) * .7, 5, jitter(2, since) * .7)));
        }
    }
    /** It rises, burns from the tip and leaves nothing behind, not even ash. */
    private static void burning(Canvas canvas, V at, int age) {
        double up = .9 * smooth(span(age, 0, 40)), left = 1 - in(span(age, 14, 58));
        V high = at.add(new V(0, up, 0));
        if (left > .03) canvas.model(0, Look.item("feather"), high.sub(new V(0, .3 * (1 - left), 0)), 1.25 * left, Quat.axis(V.UP, age * .06).mul(Quat.axis(V.FORWARD, .5 - .5 * span(age, 0, 30))));
        flame(canvas, 1, high.add(new V(0, .1, 0)), 1.5 * swell(span(age, 8, 66)), age, false);
        star(canvas, 7, high.add(new V(0, .4, 0)), 3.2 * swell(span(age, 48, 74)), age * .08, SHINE);
        if (age == 58) { canvas.sound(Layer.IMPACT, "block.amethyst_block.resonate", 1, 1.4f); wave(canvas, Layer.IMPACT, ParticleKind.END_ROD, high.add(new V(0, .4, 0)), 20, .22); }
    }

    /** Five stands beside the aisle, and on them whatever nobody has taken. */
    static void proofs(Canvas canvas, Trial trial, V middle, int age) {
        for (Proof proof : Proof.values()) {
            Place place = trial.places.get(proof);
            int number = proof.ordinal();
            double here = place == Place.SPENT ? 0 : pop(span(age, 10 + number * 5, 24 + number * 5));
            if (here <= .02) continue;
            V at = proof.home.sub(middle);
            column(canvas, number * 2, WHITE, at, V.UP, .9 * here, .5, 0);
            canvas.model(number * 2 + 1, GOLD, at.add(new V(0, .94 * here, 0)), new V(.8, .1, .8), Quat.IDENTITY);
            if (place != Place.HOME) continue;
            thing(canvas, slots(proof), proof, at.add(new V(0, 1.42 * here + .04 * Math.sin(age * .08 + number), 0)), .85 * here, 0);
            if (trial.asking()) star(canvas, 48 + number * 2, at.add(new V(0, 2.15, 0)), .32 + .06 * Math.sin(age * .15 + number), age * .06, PlayVfx.SHINE);
        }
    }
    private static int slots(Proof proof) { return switch (proof) { case HELMET -> 10; case ORDERS -> 12; case COIN -> 16; case RUBBING -> 20; case PANCAKE -> 36; }; }
    /** At most 15 slots. One of the five things, facing the entrance. */
    static void thing(Canvas canvas, int slot, Proof proof, V at, double size, double turn) {
        if (size < .03) return;
        Quat face = Quat.axis(V.UP, turn);
        switch (proof) {
            case HELMET -> {
                canvas.model(slot, Look.item("iron_helmet"), at, size * 1.05, face);
                // Nobody inside.
                canvas.model(slot + 1, DARK, at.add(new V(0, -.1 * size, -.03)), new V(.34 * size, .3 * size, .02), face);
            }
            case ORDERS -> {
                for (int i = 0; i < 2; i++) canvas.model(slot + i, Look.item("paper"), at.add(face.rotate(new V((i - .5) * .5 * size, .06 * i, .08 * i))), size * .95, face.mul(Quat.axis(V.FORWARD, .22 - .44 * i)));
                for (int i = 0; i < 2; i++) canvas.model(slot + 2 + i, WAX, at.add(face.rotate(new V((i - .5) * .5 * size + .1, -.24 * size, .08 * i + .05))), new V(.13 * size, .13 * size, .05), face.mul(Quat.axis(V.FORWARD, .6)));
            }
            case COIN -> { for (int i = 0; i < 4; i++) canvas.model(slot + i, i == 3 ? DEEP : GOLD, at, new V(size * (i == 3 ? .42 : .78), size * (i == 3 ? .42 : .78), i == 3 ? .16 : .1), face.mul(Quat.axis(V.FORWARD, Math.PI / 6 * i))); }
            case RUBBING -> {
                canvas.model(slot, CREAM, at, new V(1.05 * size, .85 * size, .03), face);
                for (int i = 0; i < 13; i++) {
                    V hand = i == 12 ? new V(0, -.02, .02) : new V(Math.sin(Math.PI / 6 * i) * .4, Math.cos(Math.PI / 6 * i) * .3, .02);
                    canvas.model(slot + 1 + i, i == 12 ? WAX : INK, at.add(face.rotate(hand.mul(size))), new V((i == 12 ? .17 : .09) * size, (i == 12 ? .17 : .12) * size, .03), face.mul(Quat.axis(V.FORWARD, -Math.PI / 6 * i)));
                }
            }
            case PANCAKE -> {
                String[] layers = {"smooth_red_sandstone", "orange_terracotta", "smooth_red_sandstone"};
                for (int i = 0; i < 3; i++) for (int k = 0; k < 2; k++) canvas.model(slot + i * 2 + k, Look.block(layers[i]).light(13), at.add(new V(.03 * jitter(4, i), (-.3 + .16 * i) * size, .03 * jitter(5, i))), new V(.68 * size, .13 * size, .68 * size), Quat.axis(V.UP, Math.PI / 4 * k + i * .3));
                canvas.model(slot + 6, Look.block("yellow_wool"), at.add(new V(.04, .15 * size, .02)), new V(.2 * size, .12 * size, .2 * size), Quat.axis(V.UP, .5));
            }
        }
    }

    /** What the scales do not accept flies back in a high arc. @param from in relation to its stand */
    record Back(Proof proof, V from) implements Effect {
        @Override public int duration() { return Trial.BACK; }
        @Override public double extent() { return 18; }
        @Override public void frame(int age, Canvas canvas) {
            V home = new V(0, 1.42, 0), high = new V(0, 3.2, 0);
            thing(canvas, 0, proof, VfxMath.bezier(from, from.add(high), home.add(high), home, smooth(span(age, 0, Trial.BACK - 1))), 1, age * .7);
        }
    }
    /** Level and empty, the scales go back to where they came from. */
    record Rise() implements Effect {
        private static final int LAST = 80;
        @Override public int duration() { return LAST; }
        @Override public int modelBudget() { return 64; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas canvas) {
            double up = DOME * in(span(age, 20, LAST - 2));
            var level = new Scales();
            level.sway = .03 * Math.sin(age * .15);
            if (up < DOME - 1) scales(canvas, level, up, age);
        }
    }
}
