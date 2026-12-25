package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.Scope.Draw;
import com.customrpg.crown.quest.play.kinds.Furnace.Door;
import com.customrpg.crown.quest.play.kinds.Furnace.Gold;
import com.customrpg.crown.quest.play.kinds.Furnace.Mould;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;
import java.util.function.IntSupplier;

import static com.customrpg.crown.CrownVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Iron doors with the glare behind them, fire on the floor, and faces in gold. */
final class FurnaceVfx {
    private static final Look STONE = Look.block("polished_blackstone").shaded(), PLATE = Look.block("netherite_block").shaded(), IRON = Look.block("iron_block").shaded(), HOT = Look.block("magma_block"), GLARE = Look.block("shroomlight"), WHITE = Look.block("ochre_froglight"),
            COAL = Look.block("coal_block").shaded(), GOLD = Look.block("gold_block"), DULL = Look.block("yellow_terracotta").shaded(), DARK = Look.block("black_concrete").shaded(), WATER = Look.block("light_blue_stained_glass"), MOULD = Look.block("polished_deepslate").shaded();
    private static final V SIDE = new V(1, 0, 0);
    private FurnaceVfx() {}

    // ---- the doors

    /** 49 slots, seen along the way its heat blows. */
    static void door(Canvas canvas, Door door, double heat, int age, boolean dead) {
        Quat turn = Quat.look(door.out);
        int since = age - door.since;
        double shut = smooth(door.shut), rattle = door.closed && door.pulling > 0 ? .03 * Math.sin(age * 1.7) : 0;
        for (int side = -1; side <= 1; side += 2) canvas.model(side < 0 ? 0 : 1, STONE, turn.rotate(new V(side * 2.25, 1.95, 0)), new V(.6, 3.9, .8), turn);
        canvas.model(2, STONE, turn.rotate(new V(0, 3.85, .04)), new V(5.4, .75, .9), turn);
        // The fire behind, brighter with the heat of the room.
        double breath = 1 + .04 * Math.sin(age * .23) + .05 * heat;
        canvas.model(3, dead ? COAL : HOT, turn.rotate(new V(0, 1.75, -.42)), new V(3.95, 3.5, .1), turn);
        if (!dead) {
            canvas.model(4, GLARE, turn.rotate(new V(0, 1.55, -.36)), new V(3 * breath, 2.7 * breath, .12), turn);
            canvas.model(5, WHITE, turn.rotate(new V(0, 1.3, -.3)), new V((1.5 + heat) * breath, (1.4 + heat) * breath, .14), turn);
        }
        for (int side = -1; side <= 1; side += 2) {
            int slot = side < 0 ? 6 : 10;
            // It falls into its lock with a bump and springs back a little.
            double open = (1 - shut) * 1.75 + (door.closed && since < 10 ? .07 * Math.exp(-since * .4) * Math.abs(Math.cos(since)) : 0) + rattle;
            Quat leaf = turn.mul(Quat.axis(V.UP, side * open));
            V hinge = turn.rotate(new V(side * 1.95, 0, .12));
            canvas.model(slot, PLATE, hinge.add(leaf.rotate(new V(-side * .97, 1.75, 0))), new V(1.94, 3.42, .2), leaf);
            for (int k = 0; k < 2; k++) canvas.model(slot + 1 + k, IRON, hinge.add(leaf.rotate(new V(-side * .95, .75 + k * 1.95, .05))), new V(1.86, .24, .24), leaf);
            canvas.model(slot + 3, IRON, hinge.add(leaf.rotate(new V(-side * 1.68, 1.75, .2))), new V(.14, .8, .16), leaf);
        }
        if (shut < .97 && !dead) {
            double strong = (1 - shut) * (1.5 + heat);
            flame(canvas, 14, turn.rotate(new V(-.8, .1, .1)), strong, age, false);
            flame(canvas, 20, turn.rotate(new V(.85, .1, .05)), strong * .85, age + 23, false);
            // Its light falls out over the floor.
            for (int k = 0; k < 2; k++) canvas.model(46 + k, Look.sheet(k == 0 ? 0x50FF8A2C : 0x46FFD27A), turn.rotate(new V(0, .04 + k * .01, 2.3 - k * .7)), new V((3.8 - k) * (1 - shut), 4.4 - k * 1.8, 1), turn.mul(flat(0)));
            if (age % 8 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.LAVA), turn.rotate(new V(jitter(1, age), .8, .4)));
        }
        if (door.closed) {
            // The bar drops into place.
            double fall = 1 - in(span(since, 4, 10));
            canvas.model(26, IRON, turn.rotate(new V(0, 1.75 + 1.6 * fall, .36)), new V(3.5, .3, .2), turn.mul(Quat.axis(V.FORWARD, .25 * fall + rattle * 2)));
            if (since == 10) burst(canvas, Layer.IMPACT, ParticleKind.CRIT, turn.rotate(new V(0, 1.75, .5)), 10, .3);
            if (since < 30 && since % 4 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.LARGE_SMOKE, V.UP, .1), turn.rotate(new V(jitter(2, age) * 1.6, 3.6, .3)));
        } else door.lean.draw(canvas, 27, door.out.mul(1.7), age);
        if (door.closed && door.pulling > 0) PlayVfx.arrow(canvas, 43, door.out.mul(1.7).add(new V(0, 2.4, 0)), .8, age);
    }

    // ---- fire on the floor

    /** @param boiling ticks since the warning, or -1; it comes over the banks after so many ticks */
    static void rivers(Canvas canvas, double heat, int boiling, int warning, int age) {
        for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 9; i++) {
            int slot = (side < 0 ? 0 : 9) + i;
            double z = -8 + i * 2, bank = side * 9.4;
            if (boiling >= warning) {
                // One wave in, one wave out.
                double t = span(boiling, warning + i % 3, warning + 26 + i % 3), reach = swell(t);
                if (reach < .02) continue;
                canvas.model(slot, i % 2 == 0 ? HOT : GLARE, new V(bank - side * 5.6 * reach / 2 - side * .6, .16 + .3 * reach, z), new V(5.6 * reach + .4, .3 + .55 * reach, 2.15), Quat.axis(V.FORWARD, side * .1 * reach));
                if (boiling % 6 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.LAVA), new V(bank - side * 5.6 * reach, .8, z));
            } else {
                // The hotter the room, the higher they swell.
                double full = boiling < 0 ? Math.max(0, heat - .45) * .9 : .5 + .9 * span(boiling, 0, warning), up = full * (.6 + .4 * Math.sin(age * .13 + i * 1.9));
                if (up > .03) canvas.model(slot, HOT, new V(bank, -.1 + up * .4, z), new V(1.5, up, 1.7), Quat.axis(new V(.2, 1, .1), age * .02 + i));
            }
        }
    }
    /** A tongue of fire along its lane. */
    record Flare(int start, double speed, double length) implements Effect {
        @Override public int duration() { return start + (int) (length / speed) + 16; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas canvas) {
            if (age < start) {
                double up = span(age, 0, start);
                for (int i = 0; i < 3; i++) canvas.model(i, HOT, new V((i - 1) * .75, .1 + .3 * up, -.3), new V(.8, .2 + .8 * up * (.7 + .3 * Math.sin(age * .5 + i)), .8), Quat.axis(V.UP, i + age * .05));
                return;
            }
            double way = Math.min(length, (age - start) * speed), end = 1 - span(age, start + length / speed, start + length / speed + 14);
            for (int i = 0; i < 7; i++) {
                double at = way - i * .9;
                if (at < 0) continue;
                double tall = (i == 0 ? 1.3 : 1.7 - i * .2) * end;
                for (int k = 0; k < 2; k++) if (tall > .05) canvas.model(3 + i * 2 + k, i == 0 ? WHITE : i < 4 ? GLARE : HOT, new V((k - .5) * 1.05 + .15 * Math.sin(age * .7 + i), tall * .42, at), new V(.95, tall * (.8 + .25 * noise(age / 2, i * 2 + k)), .7), Quat.axis(SIDE, .35).mul(Quat.axis(V.UP, .3 * jitter(i, k))));
            }
            if (age % 4 == 0) { canvas.soundAt(Layer.BODY, new V(0, .5, way), "entity.blaze.shoot", .5f, .6f); canvas.point(Layer.BODY, Paint.of(ParticleKind.LAVA), new V(0, .6, way)); }
        }
    }

    // ---- faces in gold

    private static final int SLOTS = 10;
    static Draw moulds(List<Mould> moulds, V middle, IntSupplier clock) {
        return (age, canvas) -> { for (int i = 0; i < moulds.size(); i++) mould(canvas, i * SLOTS, moulds.get(i), moulds.get(i).at.sub(middle), clock.getAsInt() - moulds.get(i).since, age + i * 37); };
    }
    private static void mould(Canvas canvas, int slot, Mould mould, V at, int since, int age) {
        Quat turn = Quat.axis(V.UP, mould.face > 0 ? 0 : Math.PI).mul(Quat.axis(SIDE, -.22));
        V foot = at.add(new V(0, .06, 0));
        canvas.model(slot, MOULD, foot.add(turn.rotate(new V(0, .72, -.12))), new V(1.22, 1.5, .3), turn);
        if (mould.gold == Gold.GONE) {
            // Empty, and its rim is torn.
            canvas.model(slot + 1, DARK, foot.add(turn.rotate(new V(0, .72, .02))), new V(.86, 1.12, .06), turn);
            for (int i = 0; i < 3; i++) canvas.model(slot + 2 + i, DULL, foot.add(turn.rotate(new V((i - 1) * .34, .16 + .1 * (i % 2), .1))), new V(.24, .2, .12), turn.mul(Quat.axis(V.FORWARD, i * .7)));
            if (since < 12) burst(canvas, Layer.IMPACT, ParticleKind.WAX_ON, foot.add(new V(0, .8, .4 * mould.face)), 3, .2);
            return;
        }
        boolean soft = mould.gold == Gold.SOFT;
        double cool = soft ? 0 : span(since, 2, 14), out = mould.out(), push = .05 + .42 * in(out) * (1 - cool) + (soft ? .03 * Math.sin(age * (.12 + .25 * out)) : 0);
        Quat face = soft ? turn.mul(Quat.axis(V.FORWARD, .1 * out * Math.sin(age * .31))) : turn;
        Look skin = cool > .5 ? DULL : GOLD;
        V middle = foot.add(turn.rotate(new V(0, .74, push)));
        canvas.model(slot + 1, skin, middle, new V(.84, 1.1, .16 + push * .7), face);
        canvas.model(slot + 2, skin, middle.add(face.rotate(new V(0, -.02, .14 + push * .35))), new V(.15, .36, .16), face);
        canvas.model(slot + 3, skin, middle.add(face.rotate(new V(0, .24, .12 + push * .35))), new V(.74, .11, .12 - .05 * cool), face);
        double lid = soft ? .17 * (1 - .8 * Math.pow(Math.max(0, Math.sin(age * .05)), 24)) : .17 - .13 * cool;
        double cry = soft ? .1 + .16 * Math.abs(Math.sin(age * .08)) * (.5 + out) : .1 - .06 * cool;
        double front = .1 + push * .35;
        for (int i = -1; i <= 1; i += 2) canvas.model(slot + (i < 0 ? 4 : 5), DARK, middle.add(face.rotate(new V(i * .21, .09, front))), new V(.2, lid, .04), face.mul(Quat.axis(V.FORWARD, i * (soft ? -.2 : .08))));
        canvas.model(slot + 6, DARK, middle.add(face.rotate(new V(0, -.33, front))), new V(.3 - .06 * cool, cry, .04), face);
        if (soft) {
            // Tears of gold run down, over the rim and off the table.
            for (int i = 0; i < 2; i++) {
                double t = (age * .024 + i * .5) % 1;
                canvas.model(slot + 7 + i, GLARE, middle.add(face.rotate(new V(i == 0 ? -.24 : .24, -.05 - .85 * in(t), front + .03 + .12 * t))), new V(.08, .1 + .18 * t, .06), face);
            }
            if (out > .6 && age % 10 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.SMALL_FLAME), middle.add(new V(jitter(3, age) * .4, .5, .3 * mould.face)));
            return;
        }
        if (since < 3) burst(canvas, Layer.IMPACT, ParticleKind.SPLASH, middle.add(new V(0, .5, 0)), 14, .4);
        if (since < 34 && since % 2 == 0) for (int i = 0; i < 2; i++) canvas.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .09), middle.add(new V(jitter(since, i) * .6, .3, .2 * mould.face)));
        // Water that runs off, and one small light that stays.
        if (since < 20) for (int i = 0; i < 2; i++) canvas.model(slot + 7 + i, WATER, middle.add(new V((i - .5) * .5, .5 - .055 * since, .25 * mould.face)), new V(.34, .5 * (1 - since / 24.0), .12), turn);
    }

    /** A stone trough with buckets on its rim. */
    static void trough(Canvas canvas, boolean call, int age) {
        canvas.model(0, STONE, new V(0, .3, 0), new V(2.4, .6, 1.1), Quat.IDENTITY);
        for (int i = -1; i <= 1; i += 2) { canvas.model(2 + i, STONE, new V(i * 1.12, .7, 0), new V(.2, .3, 1.1), Quat.IDENTITY); canvas.model(5 + i, STONE, new V(0, .7, i * .47), new V(2.4, .3, .18), Quat.IDENTITY); }
        canvas.model(5, WATER, new V(0, .68 + .02 * Math.sin(age * .1), 0), new V(2.1, .16, .8), Quat.IDENTITY);
        for (int i = 0; i < 2; i++) canvas.model(7 + i, Look.item("water_bucket").shaded(), new V(i * 1.1 - .55, 1.14, .47), .62, Quat.axis(V.UP, i * .5 - .2));
        if (call) PlayVfx.arrow(canvas, 9, new V(0, 1.8, 0), .9, age);
    }

    // ---- moments

    /** Fire under a mould that had gone cold. */
    record Relit() implements Effect {
        @Override public int duration() { return 40; }
        @Override public void frame(int age, Canvas canvas) {
            double strong = envelope(age, 8, 40, 16);
            for (int i = -1; i <= 1; i++) flame(canvas, (i + 1) * 6, new V(i * .5, -.1, 0), 1.5 * strong, age + i * 13, false);
            if (age == 0) burst(canvas, Layer.IMPACT, ParticleKind.LAVA, new V(0, .5, 0), 8, 0);
        }
    }
    /** Cold water on hot iron: a white column that opens at the top. */
    record Steam() implements Effect {
        @Override public int duration() { return 46; }
        @Override public void frame(int age, Canvas canvas) {
            if (age == 0) { burst(canvas, Layer.IMPACT, ParticleKind.SPLASH, new V(0, 2, 0), 30, .6); canvas.shake(6); }
            for (int i = 0; i < 12; i++) {
                double t = span(age, i, 24 + i), wide = (.5 + 1.1 * out(t)) * (1 - in(t));
                if (t > 0 && wide > .04) canvas.model(i, Look.block("white_stained_glass"), VfxMath.polar(.4 + 1.1 * t, i * 2.4, .6 + 3.6 * out(t)), wide, Quat.axis(scatter(4, i), t * 2 + i));
            }
            if (age < 26 && age % 2 == 0) for (int i = 0; i < 4; i++) canvas.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, VfxMath.polar(.4, i * 1.57 + age, 1), .18), new V(jitter(age, i) * .5, 1.2, jitter(age, i + 9) * .5));
            debris(canvas, 12, WATER, 8, new V(0, 1.8, 0), .2, .3, age, .28);
        }
    }
    /** One light out of every mould. High in the hall they stand in a ring, and for a moment that is a crown. */
    record Crown() implements Effect {
        static final int CLOSED = 64, LAST = 132;
        private static final V TOP = new V(0, 4.6, 0);
        @Override public int duration() { return LAST; }
        @Override public double extent() { return 16; }
        @Override public void frame(int age, Canvas canvas) {
            int count = Furnace.MOULDS.length;
            double turn = age * .018, joined = out(span(age, CLOSED - 6, CLOSED + 6)) * (1 - in(span(age, LAST - 34, LAST - 18)));
            V[] lights = new V[count];
            for (int i = 0; i < count; i++) {
                V from = new V(Furnace.MOULDS[i][0] - Furnace.HALL[0], 1.3, Furnace.MOULDS[i][1] - Furnace.HALL[2]), place = TOP.add(VfxMath.polar(1.9, turn + i * Math.PI * 2 / count, 0));
                double t = smooth(span(age, i * 5, CLOSED - 24 + i * 5)), gone = in(span(age, LAST - 30 + i * 2, LAST));
                lights[i] = VfxMath.bezier(from, from.add(new V(0, 3, 0)), place.add(new V(0, -2, 0)), place, t).add(new V(0, 4 * gone, 0));
                star(canvas, i * 2, lights[i], (.55 + .1 * Math.sin(age * .3 + i)) * out(span(age, i * 5, i * 5 + 8)) * (1 - gone), age * .06 + i, WHITE);
                if (t < 1 && t > 0 && age % 2 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), lights[i]);
            }
            if (joined < .02) return;
            for (int i = 0; i < count; i++) {
                V a = lights[i], b = lights[(i + 1) % count];
                canvas.beam(12 + i, GOLD, a, a.lerp(b, joined), .16);
                column(canvas, 18 + i, GOLD, a, V.UP, .95 * joined, .15, turn);
                column(canvas, 24 + i, GOLD, a.lerp(b, .5), V.UP, .5 * joined, .11, turn);
            }
            if (age == CLOSED) for (V light : lights) burst(canvas, Layer.IMPACT, ParticleKind.WAX_ON, light, 5, .2);
        }
    }
}
