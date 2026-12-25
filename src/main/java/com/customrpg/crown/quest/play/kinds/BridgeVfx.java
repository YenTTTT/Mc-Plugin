package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.Scope.Draw;
import com.customrpg.crown.quest.play.kinds.Bridge.Soldier;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.crown.CrownVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Visors and breath, a wall of shields, arrows, and banners of two colours. */
final class BridgeVfx {
    private static final Look STEEL = Look.block("iron_block").light(12), SLIT = Look.block("black_concrete"), BLUE = Look.block("blue_wool").light(13), PURPLE = Look.block("purple_wool").light(13), WOOD = Look.block("stripped_spruce_wood").shaded(), GOLD = Look.block("gold_block"), PUFF = Look.block("white_stained_glass");
    private static final int BREATH = 46, STRIPS = 6;
    private BridgeVfx() {}
    private static Look cloth(boolean blue) { return blue ? BLUE : PURPLE; }

    /** 8 slots each: the visor, the crest, a breath when there is somebody to breathe, and an arrow. */
    static Draw visors(List<Soldier> soldiers, V middle) {
        return (age, canvas) -> {
            for (int i = 0; i < soldiers.size(); i++) {
                Soldier soldier = soldiers.get(i);
                if (soldier.body == null) continue;
                V head = soldier.at.sub(middle).add(new V(0, 1.66, 0));
                boolean open = soldier.lifted >= 0;
                double up = open ? 1.95 * pop(span(age - soldier.lifted, 0, 9)) : .04 * Math.max(0, Math.sin(age * .24 + i));
                helmet(canvas, i * 8, soldier, head, up);
                if (soldier.person) breath(canvas, i * 8 + 4, head, soldier.facing(), (age + i * 17) % BREATH);
                if (!open) PlayVfx.arrow(canvas, i * 8 + 5, head.add(new V(0, .75, 0)), .7, age);
            }
        };
    }
    /** 4 slots. @param up how far the visor is lifted, in radians */
    private static void helmet(Canvas canvas, int slot, Soldier soldier, V head, double up) {
        V ahead = soldier.facing(), way = ahead.mul(Math.cos(up)).add(V.UP.mul(Math.sin(up))), top = V.UP.mul(Math.cos(up)).sub(ahead.mul(Math.sin(up)));
        Quat turn = Quat.look(way, top);
        canvas.model(slot, STEEL, head.add(way.mul(.34)), new V(.54, .36, .07), turn);
        canvas.model(slot + 1, SLIT, head.add(way.mul(.38)).add(top.mul(.06)), new V(.44, .06, .03), turn);
        Quat crest = Quat.look(ahead, V.UP);
        canvas.model(slot + 2, cloth(soldier.blue), head.add(new V(0, .42, 0)), new V(.12, .34, .62), crest);
        canvas.model(slot + 3, cloth(soldier.blue), head.add(ahead.mul(-.36)).add(new V(0, .16, 0)), new V(.12, .52, .18), crest);
    }
    /** 1 slot. White breath in cold air. */
    private static void breath(Canvas canvas, int slot, V head, V ahead, int age) {
        if (age > 20) return;
        double t = span(age, 0, 20);
        canvas.model(slot, PUFF, head.add(ahead.mul(.45 + .55 * out(t))).add(new V(0, -.1 + .22 * t, 0)), .14 + .34 * swell(Math.min(1, t * .9 + .1)), Quat.axis(new V(.3, 1, .2), age * .1));
        if (age % 4 == 0 && age < 12) canvas.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, ahead, .05), head.add(ahead.mul(.5)));
    }

    /** From 0, shields at the side, to 1, a roof. @param since ticks since the arrows were announced */
    static double guard(double since, int hit) { return since < 0 ? 0 : pop(span(since, 4, 16)) * (1 - smooth(span(since, hit + 18, hit + 32))); }
    /** 9 slots each. */
    static void wall(Canvas canvas, List<Soldier> line, V middle, double guard) {
        for (int i = 0; i < line.size(); i++) {
            Soldier soldier = line.get(i);
            int slot = i * 9;
            V foot = soldier.at.sub(middle), ahead = soldier.facing(), side = new V(ahead.z(), 0, -ahead.x());
            helmet(canvas, slot, soldier, foot.add(new V(0, 1.66, 0)), 1.95);
            // One shield in front of the body, and a second one over the heads of those behind.
            double low = 1 - Math.clamp(guard, 0, 1);
            shield(canvas, slot + 4, soldier.blue, foot.add(ahead.mul(.62)).add(side.mul(.35 * low)).add(new V(0, 1.02 - .1 * low, 0)), ahead, V.UP, 1 + .1 * Math.max(0, guard), 2.6 - 1.4 * low);
            if (guard < .05) continue;
            V over = ahead.mul(.5).add(V.UP).unit();
            canvas.model(slot + 7, STEEL, foot.add(ahead.mul(-.35)).add(new V(0, 1.6 + .95 * guard, 0)), new V(3 * guard, 2.3 * guard, .1), Quat.look(over, ahead.mul(-1)));
            canvas.model(slot + 8, cloth(soldier.blue), foot.add(ahead.mul(-.35)).add(new V(0, 1.6 + .95 * guard, 0)), new V(2.6 * guard, 1.9 * guard, .14), Quat.look(over, ahead.mul(-1)));
        }
    }
    /** 3 slots. */
    private static void shield(Canvas canvas, int slot, boolean blue, V at, V ahead, V up, double tall, double wide) {
        Quat turn = Quat.look(ahead, up);
        canvas.model(slot, STEEL, at, new V(wide, 1.7 * tall, .09), turn);
        canvas.model(slot + 1, cloth(blue), at, new V(wide - .28, 1.42 * tall, .13), turn);
        canvas.model(slot + 2, GOLD, at.add(ahead.mul(.08)), new V(.36, .36, .1), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }

    /** Arrows that come down together and stay where they hit for a while. @param side from which end they come; 0 for those that hit the shields */
    record Volley(int hit, double length, double wide, int arrows, int side) implements Effect {
        private static final int STAY = 26;
        private static final double SHIELDS = 2.75;
        @Override public int duration() { return hit + STAY + 12; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas canvas) {
            for (int i = 0; i < arrows; i++) {
                double late = hit - 1 + 5 * noise(41, i) - (i == 0 ? 1 : 0), fall = span(age, late - 9, late), gone = in(span(age, hit + STAY, hit + STAY + 10));
                if (fall <= 0 || gone >= 1) continue;
                double x = length * jitter(42, i) * .48, z = wide * jitter(43, i) * .48;
                V way = new V(side == 0 ? jitter(44, i) * .5 : -side * .55, -1, .12 * jitter(45, i)).unit(), foot = new V(x, side == 0 ? SHIELDS : Bridge.deck(canvas.origin().x() + x) - Bridge.CROWN.y(), z);
                tool(canvas, i, "arrow", foot.sub(way.mul(.4 + 13 * (1 - fall))).add(new V(0, -.7 * gone, 0)), way, V.FORWARD, 1.05);
                if (fall >= 1 && age - late < 1 && i % 4 == 0) { canvas.soundAt(Layer.BODY, foot, "entity.arrow.hit", .6f, .8f + .4f * (float) noise(46, i)); canvas.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), foot.add(new V(0, .2, 0))); }
            }
        }
    }

    /** 13 slots. A flag that is blue on one side and purple on the other, on the back of whoever carries it. */
    static void standard(Canvas canvas, V foot, boolean south, int since, int age) {
        double flip = pop(span(since, 0, 16)), wind = (south ? Math.PI / 2 : -Math.PI / 2) + Math.PI * (flip - 1);
        V pole = foot.add(new V(0, .3, 0));
        column(canvas, 0, WOOD, pole, new V(.04, 1, 0), 4.6, .14, 0);
        star(canvas, 1, pole.add(new V(.18, 4.8, 0)), .7, age * .04, GOLD);
        cloth(canvas, 3, pole.add(new V(.14, 3.75, 0)), wind, 1.6, 2.6, age, BLUE, PURPLE);
    }
    /** 2 slots per strip, or 1 when both sides are the same. */
    private static void cloth(Canvas canvas, int slot, V top, double wind, double tall, double length, int age, Look front, Look back) {
        double each = length / STRIPS;
        V at = top;
        for (int i = 0; i < STRIPS; i++) {
            double a = wind + .1 * (i + 1) * Math.sin(age * .22 - i * .8);
            V along = new V(Math.cos(a), 0, Math.sin(a)), side = new V(-Math.sin(a), 0, Math.cos(a)), mid = at.add(along.mul(each / 2)).add(new V(0, -.05 * i, 0));
            Quat turn = Quat.look(side, V.UP);
            if (front == back) canvas.model(slot + i, front, mid, new V(each * 1.06, tall, .07), turn);
            else for (int k = 0; k < 2; k++) canvas.model(slot + i * 2 + k, k == 0 ? front : back, mid.add(side.mul(k == 0 ? .03 : -.03)), new V(each * 1.06, tall, .055), turn);
            at = at.add(along.mul(each));
        }
    }
    /** The wind in one stroke along the deck. */
    record Gust(int hit, double length) implements Effect {
        private static final int LINES = 9;
        @Override public int duration() { return hit + 18; }
        @Override public double extent() { return 18; }
        @Override public void frame(int age, Canvas canvas) {
            if (age < hit - 4) return;
            for (int i = 0; i < LINES; i++) {
                double run = span(age, hit - 4 + i % 3 * 2, hit + 9 + i % 3 * 2), size = swell(run), z = length * out(run), x = 1.4 * jitter(51, i), y = .3 + 1.7 * noise(52, i);
                if (size > .03) canvas.model(i, PUFF, new V(x + .3 * Math.sin(z + i), y, z), new V(.09, .09, 2.8 * size), Quat.axis(V.UP, .3 * Math.cos(z + i)));
            }
            if (age == hit) { canvas.sound(Layer.IMPACT, "entity.breeze.wind_burst", 1, .8f); for (int i = 0; i < 8; i++) canvas.point(Layer.IMPACT, Paint.moving(ParticleKind.CLOUD, V.FORWARD, .5), new V(1.4 * jitter(53, i), 1, 1 + i)); }
        }
    }
    /** Two flags planted side by side, one of each colour, and the wind takes both the same way. */
    record Planted() implements Effect {
        private static final int LAND = 14, LAST = 98;
        @Override public int duration() { return LAST; }
        @Override public void frame(int age, Canvas canvas) {
            double fall = 5 * (1 - in(span(age, 0, LAND))), shake = age < LAND ? 0 : .12 * Math.exp(-(age - LAND) * .12) * Math.sin((age - LAND) * .9), end = 1 - in(span(age, LAST - 12, LAST));
            for (int i = 0; i < 2; i++) {
                double side = i == 0 ? .9 : -.9;
                V foot = new V(side, fall, .5), up = new V(.07 * side + shake, 1, 0);
                int slot = i * 10;
                column(canvas, slot, WOOD, foot, up, 5.6 * end, .18, 0);
                star(canvas, slot + 1, foot.add(up.unit().mul(5.8 * end)), .8 * end, age * .04, GOLD);
                // One hangs a little higher, so that both can be seen.
                if (end > .3) cloth(canvas, slot + 3, foot.add(up.unit().mul(i == 0 ? 4.7 : 2.75)), 1.1 - .5 * out(span(age, LAND, LAND + 24)), 1.7, 3 * end * (.35 + .65 * out(span(age, LAND - 4, LAND + 12))), age, i == 0 ? BLUE : PURPLE, i == 0 ? BLUE : PURPLE);
            }
            if (age == LAND) { canvas.sound(Layer.IMPACT, "block.anvil.land", .7f, .6f); canvas.sound(Layer.IMPACT, "block.wood.place", 1, .5f); burst(canvas, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .2, .5), 14, .25); }
            debris(canvas, 20, Look.block("stone_bricks").shaded(), 8, new V(0, .1, .5), .14, .26, age - LAND, .22);
        }
    }
}
