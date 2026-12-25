package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.kinds.Tracks.Net;
import com.customrpg.crown.quest.play.kinds.Tracks.Trail;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.util.Vector;

import static com.customrpg.crown.CrownVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Molten hoof prints, what lies along them, the net with its bushes, and the end of the leader. */
final class TracksVfx {
    /** Ticks the net needs to come down. */
    static final int FALL = 10;
    private static final Look HOT = Look.block("magma_block"), LIGHT = Look.block("shroomlight"), COAL = Look.block("black_concrete").shaded(), COLD = Look.block("gray_concrete").shaded(), ASH = Look.block("light_gray_concrete_powder").shaded(), SCORCHED = Look.block("mud").shaded(), BONE = Look.block("bone_block").shaded(),
            WOOD = Look.block("stripped_jungle_wood").shaded(), ROPE = Look.block("stripped_birch_wood").shaded(), WEIGHT = Look.block("mossy_cobblestone").shaded(), LEAVES = Look.block("azalea_leaves").shaded(), RED = Look.block("red_wool").shaded(),
            MEAT = Look.block("nether_wart_block").shaded(), FAT = Look.block("pink_terracotta").shaded(), HIDE = Look.block("brown_terracotta").shaded(), DARK = Look.block("black_concrete").shaded();
    private static final V SIDE = new V(1, 0, 0);
    private TracksVfx() {}

    // ---- the trail

    /** @param read ticks since its sign was looked at, or -1 */
    static void trail(Canvas canvas, Trail trail, V middle, int age, int read) {
        for (int i = 0; i < trail.prints.size(); i++) {
            V at = trail.prints.get(i).sub(middle), next = i + 1 < trail.prints.size() ? trail.prints.get(i + 1).sub(middle) : trail.sign.sub(middle);
            print(canvas, i * 3, at, next.sub(at), pop(span(age, i * 4, i * 4 + 7)), read < 0 ? 0 : span(read, i * 3, i * 3 + 60), age + i * 9, i);
        }
        boolean white = trail.number > 2;
        if (read < 0) for (int i = 0; i < trail.astray.size(); i++) {
            V at = trail.astray.get(i).sub(middle), way = trail.wrong.sub(trail.astray.get(i));
            Quat turn = Quat.look(new V(way.x(), 0, way.z()));
            double size = out(span(age, i * 2, i * 2 + 8));
            if (size < .02) continue;
            // Cold ones: yesterday's, or paws of something that is hollow.
            for (int k = 0; k < 2; k++) canvas.model(27 + i * 2 + k, white ? BONE : ASH, at.add(turn.rotate(white ? new V(0, 0, k * .26 - .08) : new V(k * .28 - .14, 0, 0))).add(new V(0, .03, 0)), white ? new V(k == 0 ? .3 : .42, .05, k == 0 ? .3 : .16).mul(size) : new V(.24, .05, .6).mul(size), turn);
        }
        if (read < 0 && trail.wrong != null) astray(canvas, 41, trail.wrong.sub(middle), white, age);
        V sign = trail.sign.sub(middle);
        if (read < 0 || read < 100) sign(canvas, 46, sign, trail.number, age, read < 0 ? 1 : 1 - span(read, 40, 100));
        if (read < 0 && trail.near) PlayVfx.arrow(canvas, 57, sign.add(new V(0, 2.3, 0)), .75, age);
    }
    /** 3 slots. Two halves of a hoof in scorched earth. @param cold 0 to 1 */
    private static void print(Canvas canvas, int slot, V at, V way, double size, double cold, int age, int number) {
        size *= 1 - in(span(cold, .6, 1));
        if (size < .03) return;
        Quat turn = Quat.look(new V(way.x(), 0, way.z()));
        double glow = cold > .3 ? 0 : .02 * Math.sin(age * .15);
        canvas.model(slot, SCORCHED, at.add(new V(0, .02, 0)), new V(.74 * size, .04, .92 * size), turn.mul(Quat.axis(V.UP, .3)));
        for (int i = -1; i <= 1; i += 2) canvas.model(slot + (i < 0 ? 1 : 2), cold > .3 ? COLD : HOT, at.add(turn.rotate(new V(i * .18 * size, .05 + glow, .02))), new V(.25 * size, .08, .66 * size), turn.mul(Quat.axis(V.UP, i * -.14)));
        // It still drips: that is how one tells it from yesterday's.
        if (cold < .3 && (age + number * 7) % 44 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.LAVA), at.add(new V(0, .2, 0)));
        if (cold < .3 && (age + number * 5) % 26 == 0) canvas.point(Layer.DECORATION, Paint.of(ParticleKind.SMALL_FLAME), at.add(new V(jitter(3, age) * .2, .15, jitter(4, age) * .3)));
    }
    /** 11 slots. What lies there tells something about them. */
    private static void sign(Canvas canvas, int slot, V at, int number, int age, double size) {
        if (size < .03) return;
        switch (number) {
            case 1 -> {
                // A tuft of mane on a thorn.
                canvas.beam(slot, WOOD, at, at.add(new V(.1, 1.25 * size, 0)), .12);
                canvas.beam(slot + 1, WOOD, at.add(new V(.06, .75 * size, 0)), at.add(new V(.5, 1.15 * size, .1)), .08);
                for (int i = 0; i < 3; i++) canvas.model(slot + 2 + i, i == 1 ? LIGHT : HOT, at.add(new V(.32 + i * .1, (1.1 - i * .13) * size, .06)), new V(.3 - i * .06, .3, .12).mul(size), Quat.axis(V.FORWARD, .5 + i * .4));
                flame(canvas, slot + 5, at.add(new V(.42, 1.1 * size, .06)), .7 * size, age, false);
            }
            case 2 -> {
                // Four furrows in the bark, higher than a man.
                for (int i = 0; i < 4; i++) {
                    V top = at.add(new V(1.34, 2.5 - i * .05, -.65 + i * .3)), foot = top.add(new V(0, -1.25 - .2 * (i % 2), .28));
                    canvas.beam(slot + i * 2, DARK, top, foot, .17);
                    canvas.beam(slot + i * 2 + 1, HOT, top.add(new V(-.05, -.08, 0)), foot.add(new V(-.05, .1, 0)), .08 * size);
                }
                if (age % 16 == 0) canvas.point(Layer.DECORATION, Paint.of(ParticleKind.SMOKE), at.add(new V(1.2, 1.8, 0)));
            }
            case 3 -> {
                // Mud that boils.
                for (int i = 0; i < 3; i++) canvas.model(slot + i, i == 2 ? LIGHT : HOT, at.add(new V(0, .04 + i * .015, 0)), new V(1.5 - i * .35, .07, 1.5 - i * .35).mul(size), Quat.axis(V.UP, i * .52));
                for (int i = 0; i < 4; i++) {
                    double t = (age * .03 + i * .25) % 1, wide = .42 * Math.sin(t * Math.PI * .5) * (t < .92 ? 1 : 0) * size;
                    if (wide > .03) canvas.model(slot + 3 + i, HOT, at.add(VfxMath.polar(.4, i * 1.7, .04 + wide * .4)), new V(wide, wide, wide), Quat.axis(new V(.3, 1, .2), i));
                }
                if (age % 20 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.LAVA), at.add(new V(0, .3, 0)));
            }
            case 4 -> {
                // Bones, all in a row. Nothing that is hungry does that.
                for (int i = 0; i < 6; i++) canvas.model(slot + i, BONE, at.add(new V((i - 2.5) * .3, .08, .03 * jitter(4, i))), new V(.11, .11, .95 - .08 * Math.abs(i - 2.5)).mul(size), Quat.axis(V.UP, .06 * jitter(6, i)));
                canvas.model(slot + 6, Look.item("skeleton_skull").shaded(), at.add(new V(0, .3 * size, .85)), .7 * size, Quat.IDENTITY);
            }
            case 5 -> {
                // One print, trodden into deeply by four.
                for (int i = 0; i < 4; i++) canvas.model(slot + i, i % 2 == 0 ? COAL : HOT, at.add(new V(0, .03 + i * .02, 0)), new V(1.5 - i * .28, .05, 1.8 - i * .32).mul(size), Quat.axis(V.UP, .5 + i * .22));
                for (int i = 0; i < 5; i++) canvas.beam(slot + 4 + i, HOT, at.add(VfxMath.polar(.8, i * 1.26, .04)), at.add(VfxMath.polar(1.35 + .4 * noise(2, i), i * 1.26 + .2, .03)), .07 * size);
            }
            default -> {
                // The beast people leave a cloth where a hunt begins.
                canvas.beam(slot, WOOD, at, at.add(new V(0, 1.8 * size, 0)), .14);
                for (int i = 0; i < 3; i++) canvas.model(slot + 1 + i, RED, at.add(new V(.12 + i * .22, (1.6 - i * .06) * size, .06 * Math.sin(age * .16 - i))), new V(.24, .42 - i * .08, .05).mul(size), Quat.axis(V.UP, .3 * Math.sin(age * .16 - i)));
                for (int i = 0; i < 3; i++) canvas.beam(slot + 4 + i, BONE, at.add(new V(-.12 + i * .12, 1.2 * size, .08)), at.add(new V(-.08 + i * .12, .75 * size, .08)), .05);
            }
        }
    }
    /** 5 slots. */
    private static void astray(Canvas canvas, int slot, V at, boolean white, int age) {
        if (!white) {
            for (int i = 0; i < 2; i++) canvas.model(slot + i, Look.item("leather_boots").shaded(), at.add(new V(i * .45 - .2, .34, i * .1)), .72, Quat.axis(V.UP, .4 + i * .3));
            return;
        }
        for (int i = 0; i < 4; i++) canvas.model(slot + i, BONE, at.add(VfxMath.polar(.35, i * 1.7, .1 + i * .05)), new V(.13, .13, .9), Quat.axis(new V(.15, 1, 0), i * 1.1));
        // Eyes between them that open and close.
        double open = Math.max(0, Math.sin(age * .07));
        if (open > .1) canvas.model(slot + 4, Look.block("light_blue_concrete"), at.add(new V(0, .5, 0)), new V(.34, .07 * open, .06), Quat.axis(V.UP, .8));
    }

    // ---- the net

    /** From rock and poles down to the ground. u and v run from -1 to 1. */
    private static V knot(double u, double v, Net net, int age) {
        double belly = (1 - u * u) * (1 - v * v);
        V high = new V(u * (2.75 + .2 * v), 3.8 + .7 * v - belly * .9 + .03 * Math.sin(age * .07 + u * 3), v * 2.7);
        if (net.fell < 0) return high;
        // The weights at its rim are down first.
        double t = in(span(age - net.fell, (belly > .5 ? 2 : 0), FALL + (belly > .5 ? 2 : 0))), wriggle = belly * .16 * Math.sin((age - net.fell) * .7 + u * 4 + v * 2);
        return high.lerp(new V(u * 3.1, .12 + belly * 1.25 + (t >= 1 ? wriggle : 0), v * 3.1), t);
    }
    /** @param bushes the ropes run to the bushes, otherwise to a peg beside it */
    static void net(Canvas canvas, Net net, int age, boolean under, boolean bushes) {
        double wound = net.fell < 0 ? out(span(age, net.hung - 30, net.hung)) : 1;
        int slot = 0;
        for (int i = -2; i <= 2; i++) for (int half = 0; half < 2; half++) {
            double a = i / 2.0, b = half - 1;
            if (wound > .02) {
                canvas.beam(slot, ROPE, knot(a, b * wound, net, age), knot(a, (b + 1) * wound, net, age), .08);
                canvas.beam(slot + 1, ROPE, knot(b * wound, a, net, age), knot((b + 1) * wound, a, net, age), .08);
            }
            slot += 2;
        }
        for (int i = 0; i < 4; i++) {
            V corner = knot(i % 2 * 2 - 1, i / 2 * 2 - 1, net, age);
            canvas.model(slot++, WEIGHT, corner.sub(new V(0, net.fell < 0 ? .35 : 0, 0)), new V(.46, .46, .46), Quat.axis(new V(.2, 1, .3), i));
        }
        V tip = new V(2.95, 4.9, 2.8), other = new V(-2.95, 4.9, 2.8);
        canvas.beam(slot++, WOOD, new V(3.3, 0, 3), tip, .22);
        canvas.beam(slot++, WOOD, new V(-3.3, 0, 3), other, .22);
        for (int i = 0; i < (bushes ? Tracks.BUSHES.length : 1); i++) {
            V end = bushes ? handle(i) : new V(-3.6, 1, 1.6);
            canvas.beam(slot++, ROPE, end.x() < 0 ? other : tip, end, .05);
            canvas.beam(slot++, WOOD, end.sub(new V(0, .8, 0)), end.add(new V(0, .1, 0)), .13);
            if (under && net.fell < 0) PlayVfx.arrow(canvas, slot, end.add(new V(0, .2, 0)), .38, age);
            slot += 3;
        }
        if (age == net.fell + FALL) burst(canvas, Layer.IMPACT, ParticleKind.POOF, new V(0, .3, 0), 14, .22);
    }
    private static V handle(int bush) {
        V at = new V(Tracks.BUSHES[bush][0] + 429.5, Tracks.BUSHES[bush][1] - 77, Tracks.BUSHES[bush][2] - 300.8), way = new V(-at.x(), 0, -at.z()).unit();
        return at.add(way.mul(1.3)).add(new V(0, .8, 0));
    }

    /** A haunch on its rack, and later under the net. */
    static void meat(Canvas canvas, Vector rack, boolean hangs, boolean carried, boolean laid, int age) {
        V at = new V(rack.getX(), rack.getY(), rack.getZ());
        for (int i = -1; i <= 1; i += 2) canvas.beam(1 + i, WOOD, at.add(new V(i * .85, 0, 0)), at.add(new V(i * .7, 2.3, 0)), .15);
        canvas.beam(1, WOOD, at.add(new V(-1, 2.2, 0)), at.add(new V(1, 2.2, 0)), .15);
        if (hangs) {
            Quat swing = Quat.axis(V.FORWARD, .1 * Math.sin(age * .08));
            canvas.beam(3, ROPE, at.add(new V(0, 2.2, 0)), at.add(new V(0, 1.75, 0)), .05);
            haunch(canvas, 4, at.add(new V(0, 1.2, 0)), swing);
            PlayVfx.arrow(canvas, 8, at.add(new V(0, 2.55, 0)), .75, age);
        }
        if (carried) { PlayVfx.dial(canvas, 12, V.ZERO, 1.6, 1, age); PlayVfx.arrow(canvas, 28, new V(0, 1.2, 0), 1, age); }
        if (laid) haunch(canvas, 4, new V(0, .3, 0), Quat.axis(V.FORWARD, 1.45));
    }
    /** 4 slots. */
    private static void haunch(Canvas canvas, int slot, V at, Quat turn) {
        canvas.model(slot, MEAT, at.add(turn.rotate(new V(0, -.16, 0))), new V(.62, .7, .5), turn);
        canvas.model(slot + 1, FAT, at.add(turn.rotate(new V(0, .1, 0))), new V(.5, .5, .52), turn.mul(Quat.axis(V.UP, .3)));
        canvas.model(slot + 2, BONE, at.add(turn.rotate(new V(0, .48, 0))), new V(.13, .5, .13), turn);
        canvas.model(slot + 3, BONE, at.add(turn.rotate(new V(0, .72, 0))), new V(.24, .13, .15), turn);
    }

    /** Walls of leaves one can crouch behind. @param call golden arrows over them */
    static void bushes(Canvas canvas, V middle, boolean call, boolean burning, int age) {
        for (int i = 0; i < Tracks.BUSHES.length; i++) {
            V at = new V(Tracks.BUSHES[i][0], Tracks.BUSHES[i][1], Tracks.BUSHES[i][2]).sub(middle);
            for (int k = 0; k < 7; k++) {
                double turn = k * Math.PI * 2 / 7 + i, size = 1 + .25 * noise(i, k), sway = .03 * Math.sin(age * .08 + k);
                canvas.model(i * 7 + k, burning && k % 2 == 0 ? COAL : LEAVES, at.add(VfxMath.polar(1.75, turn, .42 * size)), new V(1.15 * size, .95 * size, .8 * size), Quat.axis(V.UP, turn).mul(Quat.axis(V.FORWARD, sway + .12 * jitter(i, k))));
            }
            if (burning) flame(canvas, 21 + i * 6, at.add(VfxMath.polar(1.5, i * 2.1, .6)), 1.7, age + i * 17, false);
            else if (call) PlayVfx.arrow(canvas, 21 + i * 3, at.add(new V(0, 1.5, 0)), .9, age);
        }
    }

    // ---- the leader

    /** Embers thrown up from the roof of the den. */
    record Roar() implements Effect {
        @Override public int duration() { return 50; }
        @Override public void frame(int age, Canvas canvas) {
            for (int ring = 0; ring < 2; ring++) {
                double t = span(age, 6 + ring * 12, 30 + ring * 12);
                if (t > 0 && t < 1) ring(canvas, ring * 12, ring == 0 ? LIGHT : HOT, new V(0, 1.6, 0), new V(0, .35, 1), .8 + 4.2 * out(t), 12, .22 * (1 - t), t);
            }
            if (age > 4 && age % 4 == 0) burst(canvas, Layer.BODY, ParticleKind.LAVA, new V(0, 1.8, 0), 3, 0);
        }
    }
    /** The ground breaks up under it. */
    record Landing() implements Effect {
        @Override public int duration() { return 44; }
        @Override public void frame(int age, Canvas canvas) {
            for (int i = 0; i < 10; i++) {
                double up = pop(span(age, i % 3, 6 + i % 3)) * (1 - in(span(age, 26, 44)));
                V way = VfxMath.polar(1, i * .63, 0);
                if (up > .02) canvas.model(i, i % 3 == 0 ? HOT : WEIGHT, way.mul(2.1 + (i % 2) * .9).add(new V(0, .32 * up, 0)), new V(.9, .95 * up, .5), Quat.look(way).mul(Quat.axis(SIDE, -.6)));
            }
            blast(canvas, 10, 8, new V(0, .3, 0), 2.6, age / 22.0, Look.block("ochre_froglight"), LIGHT, HOT, COAL);
            debris(canvas, 20, HOT, 8, new V(0, .3, 0), .3, .5, age, .32);
            if (age == 0) { canvas.shake(12); burst(canvas, Layer.IMPACT, ParticleKind.LARGE_SMOKE, new V(0, .4, 0), 12, .25); }
        }
    }
    /** Its mane goes out from tail to head. What is left is a hide with nothing in it, and a piece of armour. */
    record Empty() implements Effect {
        static final int PLATE = 84;
        private static final int LAST = 160;
        @Override public int duration() { return LAST; }
        @Override public void frame(int age, Canvas canvas) {
            // It sinks in like a tent whose poles are pulled out.
            double full = 1 - .72 * smooth(span(age, 46, PLATE)), down = 1 - in(span(age, LAST - 14, LAST));
            if (down < .03) return;
            Quat lies = Quat.axis(V.FORWARD, .12);
            canvas.model(0, HIDE, new V(0, .62 * full, 0), new V(1.5, 1.2 * full, 2.7).mul(down), lies);
            canvas.model(1, HIDE, new V(.05, .55 * full, 1.65), new V(1.05, 1 * full, 1).mul(down), lies);
            canvas.model(2, Look.block("terracotta").shaded(), new V(.05, .36 * full, 2.25), new V(.75, .6 * full, .6).mul(down), lies);
            for (int i = -1; i <= 1; i += 2) {
                canvas.beam(4 + i, BONE, new V(i * .45, .35 * full, 2.2), new V(i * .62, .35 * full + .62 * full, 2.5), .13 * down);
                // Nothing behind the eyes, not even dark.
                canvas.model(7 + i, DARK, new V(.05 + i * .36, .78 * full, 2.13), new V(.2, .2 * full, .1).mul(down), lies);
                for (int k = 0; k < 2; k++) canvas.model(9 + (i + 1) + k, HIDE, new V(i * .95, .16, k == 0 ? .95 : -.95), new V(.9, .3 * full + .06, .36).mul(down), Quat.axis(V.UP, i * .2));
            }
            for (int i = 0; i < 6; i++) {
                double burns = 1 - span(age, 6 + i * 8, 14 + i * 8);
                V at = new V(0, 1.24 * full, -1.2 + i * .55);
                if (burns > .03) flame(canvas, 14 + i * 6, at, 1.35 * burns, age + i * 11, false);
                else canvas.model(14 + i * 6, COAL, at, new V(.34, .22 * full + .05, .5).mul(down), Quat.axis(V.UP, jitter(3, i) * .4));
                if (age == 14 + i * 8) { canvas.soundAt(Layer.IMPACT, at, "block.candle.extinguish", 1, .6f); canvas.point(Layer.BODY, Paint.moving(ParticleKind.LARGE_SMOKE, V.UP, .1), at); }
            }
            double up = out(span(age, PLATE - 22, PLATE));
            if (up <= 0) return;
            V plate = new V(0, .5 + 1.5 * up + .05 * Math.sin(age * .1), .2);
            canvas.model(52, Look.item("iron_chestplate"), plate, 1.25 * up * down, Quat.axis(V.UP, Math.PI / 2 + age * .05));
            star(canvas, 53, plate, 1.9 * up * down * (.85 + .15 * Math.sin(age * .18)), age * .03, Look.sheet(0x55FFD97A));
        }
    }
}
