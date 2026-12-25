package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.Scope.Draw;
import com.customrpg.crown.quest.play.kinds.Powder.*;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.ArrayList;
import java.util.List;

import static com.customrpg.crown.CrownVfx.star;
import static com.customrpg.vfx.VfxShapes.*;

/** Kegs, a mine cart, lamps that swing when a bell tolls, a heap of beams and rock, and the end of all of it. */
final class PowderVfx {
    private static final Look WOOD = Look.block("barrel[facing=up]").shaded(), BAND = Look.block("red_concrete").shaded(), CORD = Look.block("white_wool").shaded(),
            IRON = Look.block("polished_deepslate").shaded(), RIM = Look.block("iron_block").shaded(), BED = Look.block("spruce_planks").shaded(), WHEEL = Look.block("gray_concrete").shaded(),
            BEAM = Look.block("spruce_log[axis=z]").shaded(), POST = Look.block("spruce_log[axis=y]").shaded(), PLANK = Look.block("spruce_planks").shaded(), ROCK = Look.block("cobbled_deepslate").shaded(), STONE = Look.block("stone").shaded(), SLATE = Look.block("deepslate").shaded();
    private static final Look HOT = Look.block("ochre_froglight"), FIRE = Look.block("shroomlight"), FLAME = Look.block("orange_stained_glass"), EMBER = Look.block("magma_block"), SOOT = Look.block("gray_wool").shaded(), HAZE = Look.block("light_gray_wool").shaded(), ASHES = Look.block("black_wool").shaded();
    private static final Look WAVE = Look.sheet(0x99FFD97A);
    private static final V EAST = new V(1, 0, 0);
    private PowderVfx() {}

    // ---- lamps

    /** Middle of all the lamps, and per lamp where its chain is fixed and how long that is. */
    static final V LAMPS = new V(-178, 69, -358);
    private static final double[][] HOOKS = {{-197, 75, -361, 3.4}, {-200, 73, -356, 1.8}, {-193.5, 74, -364.5, 2.4}, {-181.5, 71, -360.5, .5}, {-171.5, 71, -360.5, .5}, {-164.5, 72, -356.5, 1.2}, {-156.5, 72, -352.5, 1.1}};

    /** 14 slots. They hang still until something stirs below; the lamps nearest to it swing first. */
    static Draw lamps(Bell bell) {
        return (age, canvas) -> {
            for (int i = 0; i < HOOKS.length; i++) {
                double[] at = HOOKS[i];
                double late = (-150 - at[0]) * .2, stirred = age - bell.warned - late, struck = age - bell.struck - late;
                double wide = .04 + .24 * span(stirred, 0, 50) * (bell.struck > bell.warned ? 0 : 1) + (struck < 0 ? .28 * (bell.struck > bell.warned ? 1 : 0) : .62 * Math.exp(-struck * .03));
                Quat swing = Quat.axis(new V(.35, 0, 1).unit(), wide * Math.sin(age * (.13 + .02 * (i % 3)) + i));
                V hook = new V(at[0], at[1], at[2]).sub(LAMPS), down = swing.rotate(new V(0, -1, 0));
                canvas.model(i * 2, Look.block("iron_chain[axis=y]").shaded(), hook.add(down.mul(at[3] / 2)), new V(.9, at[3], .9), swing);
                canvas.model(i * 2 + 1, Look.block("lantern[hanging=true]"), hook.add(down.mul(at[3] + .42)), 1.15, swing);
            }
        };
    }

    // ---- the bell

    /** Before it tolls: dust and pebbles from the ceiling, right where somebody stands. */
    record Dust() implements Effect {
        private static final int PEBBLES = 7;
        private static final double HIGH = 3.7;
        @Override public int duration() { return Powder.WARN + 10; }
        @Override public void frame(int age, Canvas canvas) {
            for (int i = 0; i < PEBBLES; i++) {
                double t = age - i * 7, fall = .035 * t * t, size = .1 + .1 * noise(5, i);
                if (t < 0 || t > 34) continue;
                V at = VfxMath.polar(.9 + 1.6 * noise(3, i), i * 2.4, 0);
                double land = Math.sqrt(HIGH / .035), y = t < land ? HIGH - fall : .32 * swell(span(t, land, land + 8));
                canvas.model(i, i % 2 == 0 ? ROCK : STONE, at.mul(1 + (t < land ? 0 : .03 * (t - land))).add(new V(0, y + size / 2, 0)), size * (1 - span(t, 28, 34)), Quat.axis(scatter(4, i), t * .3));
                if (t == Math.ceil(land)) canvas.soundAt(Layer.DECORATION, at, "block.gravel.hit", .5f, 1.3f);
            }
            if (age % 4 == 0 && age < Powder.WARN) for (int i = 0; i < 2; i++) canvas.point(Layer.WARNING, Paint.textured(ParticleKind.FALLING, "gravel"), new V(jitter(age, i) * 2.6, HIGH, jitter(age, i + 5) * 2.6));
        }
    }
    /** The toll itself: a ring of sound at the height of a head, and the floor jumps. Whoever ducks has it pass above. */
    record Toll() implements Effect {
        private static final int SIDES = 16, SLABS = 12;
        private static final double HEAD = 1.55;
        @Override public int duration() { return 30; }
        @Override public void frame(int age, Canvas canvas) {
            for (int wave = 0; wave < 2; wave++) {
                double t = span(age, wave * 5, 16 + wave * 5), radius = .8 + 7.5 * out(t);
                if (age >= wave * 5 && t < 1) ring(canvas, wave * SIDES, wave == 0 ? HOT : WAVE, new V(0, HEAD + .1 * wave, 0), V.UP, radius, SIDES, (wave == 0 ? .14 : .5) * (1 - in(t)), age * .02);
            }
            for (int i = 0; i < SLABS; i++) {
                double radius = 1.3 + 2.6 * noise(9, i), t = span(age, radius * 1.6, radius * 1.6 + 11);
                if (t <= 0 || t >= 1) continue;
                double size = .35 + .25 * noise(8, i);
                canvas.model(SIDES * 2 + i, i % 3 == 0 ? SLATE : ROCK, VfxMath.polar(radius, i * Math.PI * 2 / SLABS + .3 * jitter(7, i), .04 + .5 * swell(t)), new V(size, .16, size), Quat.axis(scatter(6, i), .5 * swell(t)));
            }
            if (age == 1) wave(canvas, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .1, 0), 12, .22);
        }
    }

    /** A piece of wall bulges, cracks and comes down in blocks; forward is into the room. */
    record Breach() implements Effect {
        private static final int WIDE = 3, HIGH = 3, OUT = 8;
        @Override public int duration() { return 46; }
        @Override public void frame(int age, Canvas canvas) {
            for (int i = 0; i < WIDE * HIGH; i++) {
                double x = (i % WIDE - 1) * .72, y = .4 + i / WIDE * .75, size = .74 - .1 * noise(41, i), t = age - OUT - (HIGH - 1 - i / WIDE) - 2 * noise(42, i);
                V at = new V(x, y, -.75 + .3 * in(span(age, 0, OUT)) + .03 * Math.sin(age * 2 + i));
                if (t > 0) {
                    double fast = .12 + .16 * noise(43, i), up = .1 + .16 * noise(44, i), high = y + up * t - .035 * t * t, slide = Math.min(t, 16);
                    at = new V(x * (1 + .06 * slide), Math.max(size * .4, high), -.45 + fast * slide);
                }
                canvas.model(i, i % 3 == 0 ? STONE : i % 3 == 1 ? ROCK : SLATE, at, size * (1 - in(span(age, 32, 46))), Quat.axis(scatter(45, i), (t > 0 ? .16 * Math.min(t, 14) : 0) + .15 * jitter(46, i)));
            }
            if (age == OUT) { burst(canvas, Layer.IMPACT, ParticleKind.CLOUD, new V(0, 1.2, 0), 10, .16); canvas.sound(Layer.IMPACT, "block.stone.break", .9f, .6f); }
        }
    }

    // ---- kegs

    /** 8 slots each, and 3 for the arrow above the cart while somebody carries one. */
    static void kegs(Canvas canvas, List<Keg> kegs, V middle, int age, V cart) {
        for (int i = 0; i < kegs.size(); i++) {
            Keg keg = kegs.get(i);
            if (keg.by != null || keg.loaded) continue;
            double t = span(age - keg.rolled, 0, Powder.ROLL);
            V way = keg.at.sub(keg.from), at = keg.from.lerp(keg.at, out(t)).sub(middle);
            if (t < 1) {
                double lie = 1 - span(t, .8, 1), hop = .7 * swell(span(t, 0, .4)) + .2 * swell(span(t, .4, .7));
                Quat roll = Quat.axis(new V(way.z(), 0, -way.x()).unit(), -way.length() * out(t) / .4), side = Quat.look(way.length() < .1 ? V.FORWARD : new V(way.x(), 0, way.z())).mul(Quat.axis(V.FORWARD, Math.PI / 2 * lie));
                keg(canvas, i * 8, at.add(new V(0, .42 + hop, 0)), roll.mul(side), .84);
                if (age % 4 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.DUST_PLUME), at.add(new V(0, .1, 0)));
            } else {
                keg(canvas, i * 8, at.add(new V(0, .5, 0)), Quat.axis(V.UP, i * .8), .9);
                PlayVfx.arrow(canvas, i * 8 + 4, at.add(new V(0, 1.75, 0)), .6, age);
            }
        }
        if (cart != null) PlayVfx.arrow(canvas, kegs.size() * 8, cart.add(new V(0, 2.5, 0)), .9, age);
    }
    /** 4 slots. */
    private static void keg(Canvas canvas, int slot, V at, Quat turn, double size) {
        canvas.model(slot, WOOD, at, new V(size * .8, size, size * .8), turn);
        for (int i = 0; i < 2; i++) canvas.model(slot + 1 + i, i == 0 ? BAND : RIM, at.add(turn.rotate(new V(0, i == 0 ? 0 : size * .36, 0))), new V(size * .86, size * (i == 0 ? .3 : .07), size * .86), turn);
        canvas.model(slot + 3, CORD, at.add(turn.rotate(new V(0, size * .62, 0))), new V(.05, size * .28, .05), turn.mul(Quat.axis(V.FORWARD, .35)));
    }

    // ---- the cart

    /** 40 slots. */
    static void cart(Canvas canvas, Cart cart, int age) {
        V at = Powder.rail(cart.way).sub(Powder.MIDDLE), ahead = Powder.heading(cart.way);
        double fast = Math.abs(cart.speed), bend = Math.min(Math.abs(ahead.x()), Math.abs(ahead.z())), crash = age - cart.crashed;
        // It rattles over every gap, strains when somebody holds it, and stands on its nose when it hits the barricade.
        double hop = fast > .01 ? .05 * Math.abs(Math.sin(cart.way * Math.PI / 1.5)) : 0, strain = cart.held ? .05 * Math.sin(age * 2.4) : 0;
        double nose = crash < 26 ? .42 * swell(span(crash, 0, 14)) - .08 * swell(span(crash, 14, 24)) : 0;
        Quat turn = Quat.look(ahead).mul(Quat.axis(new V(1, 0, 0), nose)).mul(Quat.axis(V.FORWARD, .1 * bend * Math.sin(age * .9) + .03 * Math.sin(cart.way * 1.7) * Math.min(1, fast * 9)));
        V base = at.add(new V(0, .12 + hop + .5 * nose, 0)).add(ahead.mul(strain));
        part(canvas, 0, IRON, base, turn, 0, .38, 0, 1.0, .12, 1.7);
        for (int i = 0; i < 2; i++) {
            int side = i * 2 - 1;
            Quat lean = turn.mul(Quat.axis(V.FORWARD, -side * .2)), tip = turn.mul(Quat.axis(new V(1, 0, 0), side * .2));
            canvas.model(1 + i, IRON, base.add(turn.rotate(new V(side * .62, .72, 0))), new V(.1, .72, 1.86), lean);
            canvas.model(3 + i, IRON, base.add(turn.rotate(new V(0, .72, side * .94))), new V(1.2, .72, .1), tip);
            canvas.model(5 + i, RIM, base.add(turn.rotate(new V(side * .7, 1.08, 0))), new V(.14, .1, 2.16), turn);
            canvas.model(7 + i, RIM, base.add(turn.rotate(new V(0, 1.08, side * 1.02))), new V(1.5, .1, .14), turn);
        }
        for (int i = 0; i < 4; i++) {
            V hub = base.add(turn.rotate(new V((i % 2 * 2 - 1) * .56, .22 - hop, (i / 2 * 2 - 1) * .6)));
            wheel(canvas, 9 + i * 2, hub, turn.mul(Quat.axis(new V(1, 0, 0), cart.way / .24)), .46);
        }
        for (int i = 0; i < cart.kegs; i++) {
            // The kegs jump a little later than the cart does.
            double jump = (fast > .01 ? .07 * Math.abs(Math.sin(cart.way * Math.PI / 1.5 - .8 - i * .5)) : 0) + (crash < 40 ? .9 * swell(span(crash, 1 + i, 13 + i)) + .2 * swell(span(crash, 13 + i, 19 + i)) : 0);
            V in = i == 2 ? new V(0, 1.42, 0) : new V(0, .84, i == 0 ? -.44 : .44);
            keg(canvas, 17 + i * 4, base.add(turn.rotate(in)).add(new V(0, jump, 0)), turn.mul(i == 2 ? Quat.axis(V.FORWARD, Math.PI / 2) : Quat.axis(V.UP, .5 + i)), .82);
        }
        // Where to push.
        if (cart.kegs == 3 && cart.way < Powder.END) {
            canvas.model(29, PlayVfx.GOLD, base.add(turn.rotate(new V(0, 1.02, -1.42))), new V(1.3, .13, .13), turn);
            for (int i = 0; i < 2; i++) canvas.beam(30 + i, RIM, base.add(turn.rotate(new V((i * 2 - 1) * .5, 1.02, -1.02))), base.add(turn.rotate(new V((i * 2 - 1) * .5, 1.02, -1.42))), .08);
            if (!cart.manned && cart.speed < .1) PlayVfx.arrow(canvas, 32, at.sub(ahead.mul(1.6)).add(new V(0, 2.1, 0)), .8, age);
        }
        V spark = at.sub(ahead.mul(.6)).add(new V(0, .14, 0));
        if (cart.held && age % 4 == 0 || bend > .15 && fast > .02 || cart.speed < -.1 || fast > .3 && age % 2 == 0)
            for (int i = 0; i < 3; i++) canvas.point(Layer.BODY, Paint.spark(ahead.mul(cart.speed < 0 ? 1 : -1).add(new V(jitter(age, i) * .6, .3 + noise(age, i) * .5, jitter(age, i + 4) * .6))), spark.add(turn.rotate(new V(i % 2 == 0 ? .6 : -.6, 0, 0))));
    }
    private static void part(Canvas canvas, int slot, Look look, V base, Quat turn, double x, double y, double z, double wide, double high, double deep) { canvas.model(slot, look, base.add(turn.rotate(new V(x, y, z))), new V(wide, high, deep), turn); }
    /** 2 slots. Eight corners out of two squares; it turns around its local x. */
    private static void wheel(Canvas canvas, int slot, V at, Quat turn, double size) {
        for (int i = 0; i < 2; i++) canvas.model(slot + i, i == 0 ? WHEEL : RIM, at, new V(i == 0 ? .14 : .11, size * .76, size * .76), turn.mul(Quat.axis(EAST, i * Math.PI / 4)));
    }

    // ---- the barricade

    /** One beam or rock, seen from the middle of the heap on the floor. */
    private record Piece(Look look, V at, V size, Quat turn) {}
    private static final List<Piece> HEAP = heap();
    private static List<Piece> heap() {
        List<Piece> made = new ArrayList<>();
        // Rocks at the bottom, smaller ones on top.
        double[][] rocks = {{.1, .55, -1.7, 1.5}, {-.2, .6, -.2, 1.45}, {.1, .55, 1.4, 1.6}, {.6, 1.5, -1, 1.3}, {.3, 1.55, .7, 1.35}, {.5, .5, .7, 1.2}, {.4, 2.4, 0, 1.2}, {.7, 2.3, -1.7, 1.1}, {.6, 2.5, 1.6, 1.2}, {.6, 3.3, -.8, 1.1}, {.7, 3.4, .9, 1.1}};
        for (int i = 0; i < rocks.length; i++) made.add(new Piece(i % 3 == 0 ? STONE : i % 3 == 1 ? ROCK : SLATE, new V(rocks[i][0], rocks[i][1], rocks[i][2]), new V(rocks[i][3], rocks[i][3] * .85, rocks[i][3] * 1.05), Quat.axis(scatter(21, i), .5 + i)));
        for (int i = 0; i < 2; i++) {
            made.add(new Piece(POST, new V(-.75, 2, i == 0 ? -2.1 : 2.1), new V(.5, 4, .5), Quat.axis(V.FORWARD, (i * 2 - 1) * .05)));
            made.add(new Piece(BEAM, new V(-.95 - i * .15, 1.95, 0), new V(.46, .46, 5.4), Quat.axis(EAST, (i * 2 - 1) * .62)));
        }
        made.add(new Piece(BEAM, new V(-.8, 3.6, 0), new V(.5, .5, 5), Quat.axis(EAST, .05)));
        double[][] planks = {{1.2, .16, 3.4}, {2.9, -.1, 3.9}, {.45, -.22, 3}};
        for (int i = 0; i < planks.length; i++) made.add(new Piece(PLANK, new V(-1.18 - .05 * i, planks[i][0], (i - 1) * .3), new V(.1, .42, planks[i][2]), Quat.axis(EAST, planks[i][1])));
        return List.copyOf(made);
    }
    /** @param hit ticks since the cart ran into it */
    static void heap(Canvas canvas, int age, int hit) {
        double shock = hit < 30 ? Math.exp(-hit * .16) * Math.sin(hit * 1.4) : 0;
        for (int i = 0; i < HEAP.size(); i++) {
            Piece piece = HEAP.get(i);
            canvas.model(i, piece.look, piece.at.add(new V(.16 * shock * noise(2, i), .05 * shock, 0)), piece.size, Quat.axis(V.FORWARD, .05 * shock * jitter(3, i)).mul(piece.turn));
        }
    }
    /** A cart full of powder runs into it, and everybody holds their breath. */
    record Crash() implements Effect {
        @Override public int duration() { return 40; }
        @Override public void frame(int age, Canvas canvas) {
            debris(canvas, 0, ROCK, 6, new V(-1.2, 2.4, 0), .1, .14, age, .28);
            debris(canvas, 6, PLANK, 4, new V(-1.4, 1.2, 0), .14, .22, age, .2);
            if (age == 0) { burst(canvas, Layer.IMPACT, ParticleKind.CLOUD, new V(-1.4, .8, 0), 14, .18); canvas.shake(8); }
            if (age < 30 && age % 3 == 0) canvas.point(Layer.BODY, Paint.textured(ParticleKind.FALLING, "gravel"), new V(-1 + jitter(1, age), 4, jitter(2, age) * 2.2));
        }
    }

    // ---- fire

    private static final int CORDS = 12;
    /** 14 slots. A cord on the floor that burns down. @param to the cart @param burning ticks since it was lit, below zero before */
    static void fuse(Canvas canvas, int slot, V to, int burning) {
        double part = Math.clamp(burning / (double) Powder.FUSE, 0, 1), length = to.length() - .9;
        for (int i = 0; i < CORDS; i++) if ((i + 1) / (double) CORDS > part) canvas.beam(slot + i, CORD, cord(to, length, Math.max(part, i / (double) CORDS)), cord(to, length, (i + 1) / (double) CORDS), .09);
        if (burning < 0) return;
        V spark = cord(to, length, part);
        star(canvas, slot + CORDS, spark, .75 + .35 * Math.sin(burning * 2.1), burning * .7, HOT);
        for (int i = 0; i < 2; i++) canvas.point(Layer.IMPACT, Paint.spark(new V(jitter(burning, i), .5 + noise(burning, i), jitter(burning, i + 5))), spark);
        if (burning % 4 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.SMOKE, V.UP, .05), spark);
        // The closer it gets, the higher it hisses.
        if (burning % 6 == 0) canvas.soundAt(Layer.BODY, spark, "block.fire.extinguish", .25f, (float) (1.2 + .8 * part));
    }
    private static V cord(V to, double length, double t) { return to.unit().mul(length * t).add(new V(0, .06 + .5 * in(span(t, .85, 1)), .38 * Math.sin(t * 9) * (1 - t))); }

    /** The fire: white rays, a heart, tongues along the tunnel in both directions, two walls of pressed air, and smoke that stays. */
    record Boom() implements Effect {
        private static final int LUMPS = 22, TONGUES = 14, SIDES = 8, CLOUDS = 11, RAYS = 8;
        @Override public int duration() { return 90; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas canvas) {
            V heart = new V(0, 1.5, 0);
            if (age == 0) {
                canvas.sound(Layer.IMPACT, "entity.generic.explode", 1, .5f); canvas.sound(Layer.IMPACT, "entity.lightning_bolt.thunder", 1, .6f); canvas.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, .5f);
                canvas.shake(16);
                canvas.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xFFE2A0), heart);
                burst(canvas, Layer.IMPACT, ParticleKind.LAVA, heart, 16, .5);
                wave(canvas, Layer.IMPACT, ParticleKind.LARGE_SMOKE, new V(0, .3, 0), 20, .5);
            }
            if (age == 8) canvas.sound(Layer.IMPACT, "block.stone.break", 1, .5f);
            if (age == 14) canvas.sound(Layer.BODY, "entity.generic.explode", .6f, .5f);
            blast(canvas, 0, LUMPS, heart, 2.3, span(age, 0, 40), HOT, HOT, FIRE, FIRE, FLAME, EMBER, ASHES);
            for (int i = 0; i < RAYS && age < 9; i++) {
                V way = scatter(23, i).scale(new V(1.6, 1, .6)).unit();
                double from = 5 * in(span(age, 1, 9)), to = 1 + 6 * out(span(age, 0, 5));
                if (to > from + .1) canvas.beam(LUMPS + TONGUES + 2 * SIDES + CLOUDS + i, HOT, heart.add(way.mul(from)), heart.add(way.mul(to)), .22 * (1 - span(age, 2, 9)) + .02);
            }
            for (int i = 0; i < TONGUES; i++) {
                int side = i % 2 == 0 ? 1 : -1;
                double late = i / 2 * 1.5, t = span(age, late, late + 20), size = .72 * swell(Math.sqrt(t)) * (.7 + .5 * noise(11, i)), a = i * 2.4;
                if (age < late || size < .03) continue;
                V at = new V(side * (1 + (side > 0 ? 12 : 8) * out(t) * (.4 + .6 * noise(12, i))), 2 + 1.6 * Math.sin(a), 1.8 * Math.cos(a));
                canvas.model(LUMPS + i, t < .3 ? HOT : t < .6 ? FIRE : t < .8 ? FLAME : SOOT, at, new V(size * (4 - 2.6 * t), size, size), Quat.axis(EAST, i + t * 5).mul(Quat.axis(V.UP, .3 * jitter(15, i))));
            }
            for (int i = 0; i < 2; i++) {
                double t = span(age, 1, 15);
                if (age >= 1 && t < 1) ring(canvas, LUMPS + TONGUES + i * SIDES, Look.sheet((int) (0xB0 * (1 - t)) << 24 | 0xFFF0D0), new V((i * 2 - 1) * (1 + 15 * out(t)), 2, 0), EAST, 1.9 + .9 * t, SIDES, .7 * (1 - .6 * t), .2);
            }
            for (int i = 0; i < CLOUDS; i++) {
                int born = 10 + i * 2;
                double t = span(age, born, 88), size = 1.15 * envelope(age - born, 12, 78 - i * 2, 50) * (.55 + .6 * noise(16, i));
                if (age > born && size > .03) canvas.model(LUMPS + TONGUES + 2 * SIDES + i, i % 3 == 0 ? HAZE : i % 3 == 1 ? SOOT : ASHES, new V(jitter(17, i) * 4.5 + 3 * t, 1 + 2.2 * noise(18, i) + 1.4 * t, jitter(19, i) * 1.6), size, Quat.axis(scatter(20, i), i + age * .02));
            }
            if (age > 6 && age < 74 && age % 3 == 0) canvas.point(Layer.DECORATION, Paint.moving(ParticleKind.LARGE_SMOKE, new V(.4, 1, 0), .07), new V(jitter(age, 1) * 4, .4, jitter(age, 2) * 1.8));
            if (age > 10 && age < 80 && age % 4 == 0) canvas.point(Layer.DECORATION, Paint.of(ParticleKind.ASH), new V(jitter(age, 3) * 7, 3.4, jitter(age, 4) * 2));
        }
    }
    /** What the barricade was made of. Most of it goes down into the chasm, some lands on this side, and one wheel takes its time. */
    record Rubble() implements Effect {
        private static final int LAST = 130, GONE = 22, WEST = 5;
        /** Where the landing ends, and how deep it is behind that. */
        private static final double EDGE = 6, DEEP = -5;
        @Override public int duration() { return LAST; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas canvas) {
            double left = 1 - in(span(age, LAST - GONE, LAST));
            for (int i = 0; i < HEAP.size() * 2; i++) {
                Piece piece = HEAP.get(i % HEAP.size());
                // Every piece breaks in two.
                V size = i < HEAP.size() ? piece.size : piece.size.mul(.62), off = i < HEAP.size() ? V.ZERO : piece.turn.rotate(piece.size.mul(.3));
                if (size.length() * left < .05) continue;
                fly(canvas, i, piece.look, piece.at.add(off), size.scale(i < HEAP.size() ? new V(.72, .72, piece.size.z() > 3 ? .5 : .72) : new V(1, 1, piece.size.z() > 3 ? .6 : 1)).mul(left), piece.turn, age, i % WEST == 3);
            }
            lostWheel(canvas, HEAP.size() * 2, age, left);
        }
        private void fly(Canvas canvas, int slot, Look look, V from, V size, Quat turn, int age, boolean west) {
            double heavy = size.length(), x = from.x(), y = from.y(), z = from.z(), low = Math.min(size.y(), size.z()) * .45;
            double vx = west ? -.16 - .28 * noise(31, slot) : .34 + .42 * noise(31, slot), vy = .12 + .42 * noise(32, slot) + .05 * from.y(), vz = .09 * from.z() + .07 * jitter(33, slot), spin = 0, fast = .3 + .25 * noise(34, slot);
            for (int t = 0; t < age; t++) {
                x += vx; y += vy; z += vz; vy -= .055; spin += fast;
                double ground = (x > EDGE ? DEEP : 0) + low;
                if (x < 3 && Math.abs(z) > 2.1) { z = Math.signum(z) * 2.1; vz *= -.3; }
                if (y > ground || vy > 0) continue;
                if (vy < -.12 && t == age - 1) land(canvas, new V(x, ground - low + .1, z), heavy);
                y = ground; vy = vy < -.12 ? -vy * .34 : 0; vx *= .55; vz *= .55; fast *= .4;
            }
            canvas.model(slot, look, new V(x, y, z), size, Quat.axis(scatter(35, slot), spin).mul(turn));
        }
        private static void land(Canvas canvas, V at, double heavy) {
            canvas.point(Layer.IMPACT, Paint.of(ParticleKind.DUST_PLUME), at);
            if (heavy > 1.4) canvas.soundAt(Layer.BODY, at, "block.stone.fall", .8f, .6f);
        }
        /** It comes back out of the smoke, all alone, rolls past everybody and falls over. */
        private void lostWheel(Canvas canvas, int slot, int age, double left) {
            double t = span(age, 18, 74), way = 13 * smooth(t) * (2 - smooth(t)) / 1.0, tip = in(span(age, 70, 92)), wobble = t < 1 ? .12 * Math.sin(age * .35) : .5 * (1 - tip) * Math.sin(age * .9);
            if (age < 18 || left < .05) return;
            V at = new V(-1.5 - way, .42 * (1 - tip) + .08, .9 + .25 * Math.sin(way * .4));
            wheel(canvas, slot, at, Quat.axis(V.UP, Math.PI / 2 + .1 * wobble).mul(Quat.axis(V.FORWARD, Math.PI / 2 * tip + wobble * .4)).mul(Quat.axis(EAST, way / .42)), .84 * left);
            if (age % 6 == 0 && t < 1) canvas.soundAt(Layer.BODY, at, "block.chain.step", .6f, 1.5f);
            if (age == 92) canvas.soundAt(Layer.IMPACT, at, "block.anvil.land", .35f, 1.8f);
        }
    }
    /** He comes out of the smoke, and some of it comes along. */
    static void singed(Canvas canvas, V at, int age) {
        if (age > 260) return;
        if (age % 6 == 0) canvas.point(Layer.DECORATION, Paint.moving(ParticleKind.LARGE_SMOKE, V.UP, .06), at.add(new V(jitter(1, age) * .4, 2.4, jitter(2, age) * .4)));
        if (age % 14 == 0) canvas.point(Layer.DECORATION, Paint.of(ParticleKind.SMALL_FLAME), at.add(new V(.35, 1.9, .1)));
    }
}
