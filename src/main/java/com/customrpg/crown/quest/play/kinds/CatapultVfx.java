package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.Scope.Draw;
import com.customrpg.crown.quest.play.kinds.Catapult.Machine;
import com.customrpg.crown.quest.play.kinds.Catapult.Marcher;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.crown.CrownVfx.flame;
import static com.customrpg.vfx.VfxShapes.*;

/** The big machine, its stones, the roofs on the bridge and the wall of shields. */
final class CatapultVfx {
    /** Where one winds and where one lets go. Local: +z is the way it throws, +x its left. */
    static final V WINCH = new V(1.9, 0, -2.3), LEVER = new V(1.9, 0, 1);
    /** Ticks after its last throw until the lost wheel lies in the river. */
    static final int SPLASH = 78;
    private static final Look BEAM = Look.block("stripped_dark_oak_log").shaded(), DARK = Look.block("dark_oak_log").shaded(), IRON = Look.block("iron_block").shaded(), ROPE = Look.block("hay_block").shaded(), PAD = Look.block("brown_wool").shaded(),
            BOARD = Look.block("spruce_planks").shaded(), STONE = Look.block("blackstone").shaded(), HOT = Look.block("magma_block"), RED = Look.block("red_concrete").shaded(), PURPLE = Look.block("purple_concrete").shaded();
    private static final V SIDE = new V(1, 0, 0), PIVOT = new V(0, 1.15, -.3);
    private static final double ARM = 3.4, REST = .2, WOUND = -1.42;
    private CatapultVfx() {}

    /** What a stone falls on. */
    enum Ground { PLANKS, EARTH, ROOF }

    // ---- the machine

    static Draw machine(Machine machine) {
        return (age, canvas) -> {
            Body body = new Body(canvas, Quat.axis(V.UP, machine.turn), machine.broken < 0 ? 0 : in(span(age - machine.broken, 6, 18)));
            boolean whole = machine.broken < 0;
            for (int side = -1; side <= 1; side += 2) {
                int slot = side < 0 ? 0 : 3;
                body.box(slot, BEAM, new V(side * 1.15, .85, 0), new V(.36, .46, 5.4), Quat.IDENTITY);
                body.box(slot + 1, BEAM, new V(side * 1.15, 2, .75), new V(.34, 2.3, .4), Quat.IDENTITY);
                body.beam(slot + 2, DARK, new V(side * 1.15, 1, 2.3), new V(side * 1.15, 2.9, .85), .24);
            }
            body.box(6, DARK, new V(0, .85, 2.4), new V(2.5, .36, .36), Quat.IDENTITY);
            body.box(7, DARK, new V(0, .85, -2.5), new V(2.5, .3, .3), Quat.IDENTITY);
            body.box(8, PAD, new V(0, 3.1, .72), new V(2.8, .5, .5), Quat.IDENTITY);
            body.box(9, ROPE, PIVOT, new V(2.5, .56, .56), Quat.axis(SIDE, .4));
            for (int i = 0; i < 4; i++) {
                // One wheel leaves on its own when it is all over.
                if (i == 0 && !whole) { runaway(canvas, 10, body, age - machine.broken); continue; }
                wheel(canvas, 10 + i * 3, body.at(new V(i % 2 == 0 ? 1.5 : -1.5, .62, i < 2 ? 1.7 : -1.6)), body.turn, machine.turn * 2.4 * (i % 2 == 0 ? 1 : -1));
            }
            arm(body, machine, age);
            for (int i = 0; i < 3; i++) body.box(33 + i, STONE, new V(-2.6 + (i == 2 ? .1 : 0), i == 2 ? .85 : .32, i == 2 ? -1.6 : -2 + i * .8), new V(.66, .62, .66), Quat.axis(new V(.3, 1, .2), i * 1.3));
            // Its flag is red on one side and purple on the other.
            double wave = .16 * Math.sin(age * .13);
            body.box(36, DARK, new V(-1.15, 3.9, .75), new V(.1, 1.7, .1), Quat.IDENTITY);
            body.box(37, RED, new V(-1.12, 4.35, .2), new V(.05, .62, 1), Quat.axis(V.UP, wave));
            body.box(38, PURPLE, new V(-1.18, 4.35, .2), new V(.05, .62, 1), Quat.axis(V.UP, wave));
        };
    }
    private static void arm(Body body, Machine machine, int age) {
        int since = age - machine.loosed;
        double up = since < 6 ? in(span(since, 0, 4)) : 1, tremble = since < 30 && since >= 4 ? .16 * Math.exp(-(since - 4) * .16) * Math.cos((since - 4) * 1.1) : 0;
        double down = since < 4 ? 1 - up : machine.down, lean = REST + (WOUND - REST) * down - tremble;
        V along = new V(0, Math.cos(lean), Math.sin(lean)), tip = PIVOT.add(along.mul(ARM)), over = new V(0, -Math.sin(lean), Math.cos(lean));
        if (machine.broken >= 0) { tip = PIVOT.add(new V(0, .3, -ARM + 1.2)); over = V.UP; along = tip.sub(PIVOT).unit(); }
        body.beam(22, BEAM, PIVOT.sub(along.mul(.35)), tip, .34);
        Quat bowl = Quat.look(along, over);
        body.box(23, DARK, tip, new V(.95, .16, .95), bowl);
        body.box(24, IRON, tip.add(along.mul(.45)), new V(.95, .42, .12), bowl);
        body.box(25, IRON, tip.sub(along.mul(1.2)), new V(.44, .44, .12), bowl);
        V drum = new V(0, 1.2, -2.3);
        body.beam(26, ROPE, drum, tip.sub(along.mul(.3)), .09);
        // Drum and crank turn with the rope.
        Quat spin = Quat.axis(SIDE, down * 14);
        body.box(27, BEAM, drum, new V(2.7, .34, .34), spin);
        body.box(28, IRON, drum.add(new V(1.5, 0, 0)), new V(.1, 1.3, .14), spin);
        body.box(29, IRON, drum.add(new V(1.5, 0, 0)), new V(.1, .14, 1.3), spin);
        double pull = since < 14 ? swell(span(since, 0, 14)) : 0;
        body.beam(30, IRON, new V(1.45, .8, 1), new V(1.45, 2, 1 + .45 - pull * 1.1), .13);
        if (down > .25) {
            V stone = tip.add(over.mul(.42));
            double size = .74 * out(span(down, .25, .5));
            body.box(31, machine.lit ? HOT : STONE, stone, new V(size, size, size), Quat.axis(new V(1, .4, 0), .5));
            body.box(32, machine.lit ? HOT : STONE, stone, new V(size, size, size), Quat.axis(new V(.2, .3, 1), .9));
            if (machine.lit) flame(body.canvas, 39, body.at(stone).add(new V(0, .1, 0)), 1.1, age, false);
        }
    }
    /** Everything in the frame of the machine, and how far it has sunk to its knees. */
    private record Body(Canvas canvas, Quat turn, double fallen) {
        V at(V local) { return turn.rotate(new V(local.x(), Math.max(.12, local.y() * (1 - .42 * fallen)), local.z())); }
        void box(int slot, Look look, V at, V size, Quat own) { canvas.model(slot, look, at(at), size, turn.mul(own).mul(Quat.axis(V.FORWARD, fallen * jitter(5, slot) * .5))); }
        void beam(int slot, Look look, V from, V to, double width) { canvas.beam(slot, look, at(from), at(to), width); }
    }
    /** 3 slots. */
    private static void wheel(Canvas canvas, int slot, V at, Quat turn, double roll) {
        Quat spin = turn.mul(Quat.axis(SIDE, roll));
        canvas.model(slot, BEAM, at, new V(.2, .92, .92), spin);
        canvas.model(slot + 1, BEAM, at, new V(.19, .92, .92), spin.mul(Quat.axis(SIDE, Math.PI / 4)));
        canvas.model(slot + 2, IRON, at, new V(.3, .28, .28), spin);
    }
    /** Down the slope, along the bridge, over the rail. World directions: the river lies in the north. */
    private static void runaway(Canvas canvas, int slot, Body body, int age) {
        V start = body.at(new V(1.5, .62, 1.7)), river = new V(-7.8, -6, -23);
        double t = span(age, 10, SPLASH);
        if (t >= 1) {
            if (age == SPLASH || age == SPLASH + 1) { burst(canvas, Layer.IMPACT, ParticleKind.SPLASH, river, 40, .6); burst(canvas, Layer.IMPACT, ParticleKind.CLOUD, river, 10, .2); }
            column(canvas, slot, Look.block("light_blue_stained_glass"), river, V.UP, 6.5 * swell(span(age, SPLASH, SPLASH + 26)), 1.5 * (1 - .5 * span(age, SPLASH, SPLASH + 26)), .4);
            debris(canvas, slot + 1, Look.block("light_blue_stained_glass"), 2, river, .16, .7, age - SPLASH, .6);
            return;
        }
        double z = start.z() + (river.z() - start.z()) * (t * (.35 + .65 * t)), slope = span(-z, 2.8, 8.6), side = in(span(t, .78, 1));
        double y = .62 - 5 * slope + .5 * Math.abs(Math.sin(t * 11)) * (1 - side) + 2.4 * swell(span(t, .78, 1)) - 1.6 * side;
        V at = new V(start.x() + (-3.4 - start.x()) * smooth(span(t, .1, .6)) + (river.x() + 3.4) * side, y, z);
        wheel(canvas, slot, at, Quat.axis(V.UP, Math.PI + side * .8 + .1 * Math.sin(age * .5)), z / .46);
        if (age % 6 == 0) canvas.soundAt(Layer.BODY, at, "block.wood.step", 1, .6f);
    }

    // ---- what one does with it

    static void controls(Canvas canvas, double wound, int age) {
        V winch = new V(-WINCH.x(), 0, -WINCH.z()), lever = new V(-LEVER.x(), 0, -LEVER.z());
        PlayVfx.arrow(canvas, 0, (wound < 1 ? winch : lever).add(new V(0, 2.3, 0)), .8, age);
        // Notches on the frame, one lights up with every turn.
        for (int i = 0; i < 6; i++) canvas.model(3 + i, wound * 6 > i + .5 ? PlayVfx.SHINE : IRON, new V(-1.4, .88, 1.9 - i * .28), new V(.16, .2, .2), Quat.IDENTITY);
    }
    /** Golden while there is a stone in the bowl, pale before. It flares up when somebody walks into it. */
    static void ring(Canvas canvas, V at, double radius, boolean ready, boolean caught, int age) {
        double part = ready ? 1 : 0;
        PlayVfx.dial(canvas, 0, at.add(new V(0, .1, 0)), 2.4, part, age);
        PlayVfx.arrow(canvas, 16, at.add(new V(0, 3.4, 0)), ready ? caught ? 3.4 : 2.4 : 1.6, age);
        if (ready && caught) for (int i = 0; i < 2; i++) canvas.model(22 + i, Look.sheet(0x66FFD27A), at.add(new V(i == 0 ? -2.45 : 2.45, 1.2, 0)), new V(radius * 2, 2.4, 1), Quat.look(new V(i == 0 ? 1 : -1, 0, 0)));
        // Two bars across the planks show how far it reaches.
        for (int i = -1; i <= 1; i += 2) canvas.model(20 + i, part > 0 ? PlayVfx.GOLD : PlayVfx.DIM, at.add(new V(0, .1, i * radius)), part > 0 ? new V(5, .1, .2) : new V(5, .3, 1), part > 0 ? Quat.IDENTITY : flat(0));
    }

    // ---- stones

    /** It climbs, hangs for a moment and comes down with a tail of fire. */
    record Stone(V from, V to, double height, int ticks, Ground ground) implements Effect {
        private static final int TAIL = 6;
        @Override public int duration() { return ticks + 30; }
        @Override public double extent() { return 32; }
        private V at(double t) { return VfxMath.bezier(from, from.lerp(to, .25).add(new V(0, height, 0)), from.lerp(to, .75).add(new V(0, height, 0)), to, t); }
        @Override public void frame(int age, Canvas canvas) {
            if (age < ticks) {
                double t = age / (double) ticks;
                Quat spin = Quat.axis(new V(1, .3, .2), age * .45);
                canvas.model(0, HOT, at(t), new V(.95, .95, .95), spin);
                canvas.model(1, HOT, at(t), new V(.95, .95, .95), spin.mul(Quat.axis(new V(.4, 1, .5), .8)));
                for (int i = 1; i <= TAIL; i++) {
                    double behind = t - i * 1.3 / ticks;
                    if (behind > 0) canvas.model(1 + i, Look.block(i < 3 ? "shroomlight" : "orange_stained_glass"), at(behind), .95 - i * .12, Quat.axis(new V(.3, 1, .1), i + age * .3));
                }
                if (age % 4 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.LARGE_SMOKE), at(Math.max(0, t - 8.0 / ticks)));
                if (age == ticks - 14) canvas.soundAt(Layer.BODY, to, "entity.phantom.flap", 1.4f, .5f);
                return;
            }
            int since = age - ticks;
            if (since == 0) {
                canvas.soundAt(Layer.IMPACT, to, "entity.generic.explode", .8f, ground == Ground.ROOF ? 1.4f : .8f);
                canvas.soundAt(Layer.IMPACT, to, ground == Ground.EARTH ? "block.rooted_dirt.break" : "entity.zombie.break_wooden_door", .8f, .7f);
                burst(canvas, Layer.IMPACT, ParticleKind.LAVA, to.add(new V(0, .4, 0)), 6, 0);
                burst(canvas, Layer.IMPACT, ParticleKind.LARGE_SMOKE, to.add(new V(0, .5, 0)), 8, .12);
            }
            Look broken = ground == Ground.EARTH ? Look.block("coarse_dirt").shaded() : BOARD;
            blast(canvas, 0, ground == Ground.ROOF ? 5 : 9, to.add(new V(0, .3, 0)), ground == Ground.ROOF ? 1 : 1.9, since / 20.0, Look.block("ochre_froglight"), Look.block("shroomlight"), HOT, Look.block("gray_concrete"));
            debris(canvas, 10, broken, 7, to.add(new V(0, .2, 0)), .17, .5, since, .42);
            debris(canvas, 18, STONE, 4, to.add(new V(0, .2, 0)), .24, .38, since, .34);
            if (ground != Ground.PLANKS) return;
            // The planks jump, and the river beside them.
            for (int i = 0; i < 5; i++) {
                double hop = swell(span(since, Math.abs(i - 2) * 2, 10 + Math.abs(i - 2) * 2)) * (.55 - .12 * Math.abs(i - 2));
                if (hop > .02) canvas.model(23 + i, BOARD, to.add(new V(0, hop, (i - 2) * .95)), new V(4.6, .14, .85), Quat.axis(V.FORWARD, hop * .3 * (i % 2 == 0 ? 1 : -1)));
            }
            if (since < 18) for (int side = -1; side <= 1; side += 2) {
                double rise = swell(since / 18.0);
                column(canvas, 29 + side, Look.block("light_blue_stained_glass"), to.add(new V(side * 3.9, -2, 0)), new V(side * .12, 1, 0), 3.4 * rise + .1, .7 * (1 - since / 26.0), .4);
                if (since % 4 == 0) burst(canvas, Layer.BODY, ParticleKind.SPLASH, to.add(new V(side * 3.9, -1 + 2.6 * rise, 0)), 5, .3);
            }
        }
    }

    // ---- the bridge

    /** Boards leaning on the lamp posts, with old shields nailed to them. */
    static Draw roofs(V middle) {
        return (age, canvas) -> {
            for (int i = 0; i < Catapult.ROOFS.length; i++) {
                double side = Catapult.ROOFS[i][1];
                V at = new V(0, 0, Catapult.ROOFS[i][0] - middle.z());
                Quat tilt = Quat.axis(V.FORWARD, -side * .3);
                for (int k = 0; k < 3; k++) canvas.model(i * 8 + k, k == 1 ? BEAM : BOARD, at.add(new V(side * 1.35, 2.62 + .04 * k, (k - 1) * 1.05)), new V(3, .16, 1.02), tilt.mul(Quat.axis(V.UP, (k - 1) * .04)));
                for (int k = 0; k < 2; k++) canvas.model(i * 8 + 3 + k, DARK, at.add(new V(side * .1, 1.45, k == 0 ? -1.35 : 1.35)), new V(.2, 2.9, .2), Quat.IDENTITY);
                canvas.model(i * 8 + 5, i % 2 == 0 ? RED : PURPLE, at.add(new V(side * 1.3, 2.78, -.5)), new V(.8, .1, .8), tilt.mul(Quat.axis(V.UP, .5)));
                canvas.model(i * 8 + 6, IRON, at.add(new V(side * 1.3, 2.83, -.5)), new V(.26, .12, .26), tilt.mul(Quat.axis(V.UP, .5)));
            }
        };
    }

    // ---- shields

    private static final int WALL = 14;
    /** 4 slots each: tall boards with an iron rim, in front of whoever carries them. Above them a flag in both colours. */
    static void shields(Canvas canvas, List<Marcher> wall, V middle, int age) {
        if (!wall.isEmpty()) {
            V pole = wall.get(wall.size() / 2).at().sub(middle).add(new V(.45, 0, -.5));
            Quat sway = Quat.axis(V.FORWARD, .06 * Math.sin(age * .22));
            canvas.model(57, DARK, pole.add(new V(0, 2.3, 0)), new V(.12, 4.2, .12), sway);
            canvas.model(58, DARK, pole.add(sway.rotate(new V(0, 4.3, 0))), new V(1.5, .12, .12), sway);
            for (int i = -1; i <= 1; i += 2) canvas.model(60 + i, i < 0 ? RED : PURPLE, pole.add(sway.rotate(new V(i * .34, 3.55, .06))), new V(.68, 1.4, .06), sway.mul(Quat.axis(SIDE, .1 * Math.sin(age * .15))));
        }
        for (int i = 0; i < Math.min(WALL, wall.size()); i++) {
            Marcher marcher = wall.get(i);
            boolean big = marcher.kind.equals("faceless_siege");
            double size = big ? 1.5 : 1, step = .07 * Math.abs(Math.sin(age * .22));
            shield(canvas, i * 4, marcher.at().sub(middle).add(new V(0, .92 * size + step, .62 * size)), size, marcher.kind.endsWith("red"), Quat.axis(SIDE, .1).mul(Quat.axis(V.FORWARD, .03 * Math.sin(age * .22 + i))));
        }
    }
    private static void shield(Canvas canvas, int slot, V at, double size, boolean red, Quat turn) {
        canvas.model(slot, IRON, at, new V(1.24 * size, 1.66 * size, .1), turn);
        canvas.model(slot + 1, red ? RED : PURPLE, at.add(turn.rotate(new V(0, 0, .03))), new V(1.08 * size, 1.5 * size, .12), turn);
        canvas.model(slot + 2, IRON, at.add(turn.rotate(new V(0, 0, .08))), new V(.34 * size, .34 * size, .16), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
        canvas.model(slot + 3, IRON, at.add(turn.rotate(new V(0, 0, .05))), new V(.12 * size, 1.5 * size, .1), turn);
    }
    /** A shield spins away over the rail, and for some of them the owner as well. */
    record Flung(int side, boolean red, boolean owner) implements Effect {
        private static final int FALL = 34;
        @Override public int duration() { return FALL + 14; }
        @Override public void frame(int age, Canvas canvas) {
            V goal = new V(side * 6.5, -1.6, jitter(canvas.seed(), 1) * 3);
            if (age >= FALL) {
                if (age == FALL) { burst(canvas, Layer.IMPACT, ParticleKind.SPLASH, goal, 26, .5); canvas.soundAt(Layer.IMPACT, goal, "entity.generic.splash", .8f, .8f); }
                debris(canvas, 0, Look.block("light_blue_stained_glass"), 5, goal, .1, .4, age - FALL, .3);
                return;
            }
            double t = age / (double) FALL;
            V at = VfxMath.bezier(new V(0, 1, 0), new V(side * 1.5, 7, 0), goal.add(new V(0, 9, 0)), goal, t);
            shield(canvas, 0, at, .9, red, Quat.axis(new V(1, .4, side * .6), age * .5));
            if (!owner) return;
            // The armour stays together all the way down, out of habit.
            V body = VfxMath.bezier(new V(0, .9, 0), new V(side, 9.5, .6), goal.add(new V(0, 11, .8)), goal.add(new V(side, 0, .8)), t);
            Quat tumble = Quat.axis(new V(.8, .2, 1), age * .33);
            canvas.model(4, IRON, body, new V(.62, .7, .36), tumble);
            canvas.model(5, IRON, body.add(tumble.rotate(new V(0, .62, 0))), new V(.44, .44, .44), tumble);
            canvas.model(6, STONE, body.add(tumble.rotate(new V(0, .6, .2))), new V(.32, .14, .1), tumble);
            for (int i = -1; i <= 1; i += 2) {
                canvas.model(8 + i, IRON, body.add(tumble.rotate(new V(i * .18, -.7, 0))), new V(.22, .66, .24), tumble);
                canvas.model(11 + i, red ? RED : PURPLE, body.add(tumble.rotate(new V(i * .48, .1, .2 * Math.sin(age * .9 + i)))), new V(.2, .2, .66), tumble);
            }
        }
    }
}
