package com.customrpg.talents.series.tech;

import com.customrpg.talents.series.tech.Rig.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Hard edges, copper and iron, lamps that mean something, straight beams. Machines arrive in a crate and unfold. */
final class TechVfx {
    private TechVfx() {}
    static final Look COPPER = Look.block("waxed_cut_copper"), PLATE = Look.block("waxed_copper_block"), IRON = Look.block("smooth_stone"), DARK = Look.block("polished_blackstone"),
            LAMP = Look.block("redstone_lamp[lit=true]"), OFF = Look.block("redstone_lamp[lit=false]"), HOT = Look.block("redstone_block"), CORE = Look.block("ochre_froglight"),
            WHITE = Look.block("smooth_quartz"), ORANGE = Look.block("orange_stained_glass"), RED = Look.block("red_stained_glass"), SOOT = Look.block("black_concrete"), FUME = Look.block("gray_stained_glass"),
            CELL = Look.block("lapis_block"), SOIL = Look.block("coarse_dirt");
    private static final int AMBER = 0xFFB347, SIGNAL = 0xFF4B2E;
    private static final V LEFT = new V(1, 0, 0);
    /** Ticks an overloaded machine shakes before it goes, and how much later the next one along the cable follows. */
    static final int FUSE = 12, HOP = 5;

    private static Look lamp(boolean lit) { return lit ? LAMP : OFF; }
    /** A bolt that runs like a trace on a circuit board: level, across, level again. */
    private static List<V> trace(V from, V to, long seed) {
        V way = to.sub(from), side = new V(way.z(), 0, -way.x()).unit().mul(.45 * jitter(seed, 1));
        double first = .22 + .14 * noise(seed, 2), second = first + .2 + .12 * noise(seed, 3), rise = way.y() * (.35 + .3 * noise(seed, 4));
        V a = from.add(new V(way.x() * first, 0, way.z() * first)).add(side), b = from.add(new V(way.x() * second, rise, way.z() * second)).add(side),
                d = from.add(new V(way.x() * .86, rise, way.z() * .86)).sub(side.mul(.5));
        return List.of(from, a, b, d, to);
    }
    /** Four beams that race outward as a square: the shock wave of this branch. */
    private static void square(Canvas c, int slot, Look look, V center, double half, double width, double angle) {
        if (width < .01 || half < .02) return;
        for (int i = 0; i < 4; i++) c.beam(slot + i, look, center.add(VfxMath.polar(half * 1.414, angle + Math.PI / 4 + i * Math.PI / 2, 0)), center.add(VfxMath.polar(half * 1.414, angle + Math.PI / 4 + (i + 1) * Math.PI / 2, 0)), width);
    }
    /** Eight slots. The four corners of a square on the ground. */
    private static void brackets(Canvas c, int slot, Look look, V center, double half, double arm, double width, double angle) {
        for (int i = 0; i < 4; i++) {
            V corner = center.add(VfxMath.polar(half * 1.414, angle + Math.PI / 4 + i * Math.PI / 2, 0)), a = VfxMath.polar(1, angle + (i + 2) * Math.PI / 2, 0), b = VfxMath.polar(1, angle + (i + 3) * Math.PI / 2, 0);
            c.beam(slot + i * 2, look, corner, corner.add(a.mul(arm)), width);
            c.beam(slot + i * 2 + 1, look, corner, corner.add(b.mul(arm)), width);
        }
    }

    /** One slot per ray. Straight rays that shoot out over the upper half of a ball and are drawn after their tips. */
    private static void rays(Canvas c, int slot, int count, V at, double reach, int t) {
        double fade = 1 - in(span(t, 2, 10));
        for (int i = 0; i < count && fade > .03; i++) {
            V way = VfxMath.polar(1, i * Math.PI * 2 / count + .4 * jitter(c.seed(), i), .1 + 1.1 * noise(c.seed(), i + 30)).unit();
            double far = reach * (.7 + .3 * noise(c.seed(), i + 60)), tip = far * out(span(t, -1, 5)), tail = far * .9 * out(span(t, 1, 9));
            if (tip > tail + .04) c.beam(slot + i, t < 2 ? WHITE : i % 3 == 0 ? HOT : CORE, at.add(way.mul(tail)), at.add(way.mul(tip)), .13 * fade);
        }
    }

    static Effect machine(Rig rig, int duration) {
        return switch (rig.kind) {
            case TURRET -> new Turret(rig, duration);
            case TESLA -> new Tesla(rig, duration);
            case MINE -> new Mine(rig, duration);
            case SHIELD -> new Projector(rig, duration);
            case DRONE -> new Drone(rig, duration);
        };
    }

    /** What all machines share: the crate that flies in, the overload, and the two ways to end. */
    abstract static class Machine implements Effect {
        private static final int FLIGHT = 7, FOLD = 10, TAIL = 18;
        final Rig rig;
        private final int duration;
        private int gone = -1, seen, criticalAt = -1;
        int shotAt = -99, shots;
        Machine(Rig rig, int duration) { this.rig = rig; this.duration = duration; }
        @Override public final int duration() { return duration; }
        @Override public final boolean done(int age) { return gone >= 0 && age - gone >= TAIL; }
        @Override public V offset() { return rig.anchor.offset(); }
        @Override public V direction() { return rig.anchor.direction(); }
        @Override public int modelBudget() { return 40; }
        final V local(V world) { return Frame.facing(rig.anchor.at(), rig.anchor.direction(), 0).local(world); }
        double size() { return 1.9; }
        boolean crate() { return true; }
        V heart() { return new V(0, .6, 0); }

        @Override public final void frame(int age, Canvas c) {
            if (gone < 0 && (rig.anchor.ended() || age >= duration - TAIL)) gone = age;
            if (rig.fired != seen) { seen = rig.fired; shots++; shotAt = age; }
            if (rig.critical && criticalAt < 0) criticalAt = age;
            if (gone >= 0 && rig.blown) { burst(age - gone, c); return; }
            double fold = gone < 0 ? 0 : smooth(span(age - gone, 0, FOLD)), shrink = gone < 0 ? 1 : 1 - in(span(age - gone, FOLD, TAIL - 2));
            if (gone >= 0) {
                if (age == gone) { c.sound(Layer.BODY, "block.piston.contract", .4f, 1.5f); c.sound(Layer.DECORATION, "block.copper_trapdoor.close", .5f, 1.1f); }
                if (age - gone == FOLD && rig.refund != null) {
                    V way = local(rig.refund).sub(heart());
                    for (int i = 0; i < 6; i++) c.point(Layer.BODY, Paint.trail(i % 2 == 0 ? AMBER : 0xC7794F, way.add(scatter(c.seed(), i).mul(.2)), 10 + i), heart().add(scatter(c.seed(), i + 20).mul(.3)));
                    c.sound(Layer.DECORATION, "entity.item.pickup", .3f, .8f);
                }
            }
            double heat = criticalAt < 0 ? 0 : span(age, criticalAt, criticalAt + Math.max(FUSE, rig.anchor.value));
            // Overloaded machines rattle; everything is drawn on a canvas that shakes with them.
            Canvas body = c.child(0, criticalAt < 0 ? V.ZERO : scatter(c.seed(), age).mul(.02 + .07 * heat), null);
            if (criticalAt >= 0) {
                if (age == criticalAt) c.sound(Layer.WARNING, "block.respawn_anchor.charge", .5f, 1.5f);
                if ((age - criticalAt) % 3 == 0) {
                    c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, scatter(c.seed(), age).add(V.UP), .12), heart());
                    c.point(Layer.BODY, Paint.of(ParticleKind.ELECTRIC), heart().add(scatter(c.seed(), age + 7).mul(.5)));
                    c.sound(Layer.WARNING, "block.note_block.bit", .35f, (float) Math.min(2, .9 + heat));
                }
            }
            if (crate() && age < FLIGHT) {
                double t = age / (double) FLIGHT;
                V at = local(rig.thrown).lerp(new V(0, .25, 0), t).add(new V(0, 1.1 * swell(t), 0));
                Quat turn = Quat.axis(LEFT, (1 - t) * 7);
                body.model(0, COPPER, at, .26 + .22 * t, turn);
                body.model(1, IRON, at, new V(.29 + .23 * t, .08, .29 + .23 * t), turn);
                if (age == 0) c.sound(Layer.BODY, "block.dispenser.launch", .6f, .9f);
                return;
            }
            if (crate() && age == FLIGHT) {
                for (int i = 0; i < 10; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, VfxMath.polar(1, i * .63, .1), .06), new V(0, .05, 0));
                c.sound(Layer.IMPACT, "block.copper.place", .8f, .7f);
            }
            if (age == FLIGHT + 3) c.sound(Layer.BODY, "block.piston.extend", .45f, 1.5f);
            draw(age, age - FLIGHT, fold, shrink, heat, body);
        }
        /** Since is the number of ticks since it landed; fold runs to 1 while it packs up, then shrink from 1 to 0. */
        abstract void draw(int age, int since, double fold, double shrink, double heat, Canvas c);

        void burst(int t, Canvas c) {
            V at = heart(); double size = size(), open = out(span(t, 0, 7)), fade = 1 - in(span(t, 5, 13));
            blast(c, 100, 6, at, size * .62, t / 15.0, WHITE, CORE, ORANGE, RED, FUME);
            rays(c, 140, 6, at, size * 1.5, t);
            square(c, 110, t < 4 ? CORE : PLATE, new V(0, .1, 0), size * (.35 + 1.35 * open), .13 * fade, 0);
            debris(c, 116, COPPER, 2, at, .24, .34, t, .34 * (1 - span(t, 12, 18)) + .01);
            debris(c, 122, IRON, 2, at, .3, .4, t, .24 * (1 - span(t, 12, 18)) + .01);
            if (t < 7 && !rig.struck.isEmpty()) {
                path(c, 130, t < 3 ? WHITE : CORE, trace(at, local(rig.struck.getFirst()), c.seed() + t / 2), .17 * (1 - t / 7.0));
                if (t == 0) VfxShapes.burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, local(rig.struck.getFirst()), 12, .3);
            }
            if (t == 0) {
                VfxShapes.burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, at, 18, .45);
                VfxShapes.burst(c, Layer.BODY, ParticleKind.LARGE_SMOKE, at, 7, .08);
                c.sound(Layer.IMPACT, "entity.generic.explode", .75f, 1.15f); c.sound(Layer.BODY, "block.copper_bulb.break", .9f, .6f); c.sound(Layer.DECORATION, "entity.firework_rocket.blast", .6f, .7f);
            }
        }
        /** A streak that leaves the muzzle and is drawn into the target. */
        final void tracer(Canvas c, int slot, int s, V muzzle, double width) {
            if (s < 0 || s > 4 || rig.struck.isEmpty()) return;
            V goal = local(rig.struck.getFirst());
            c.beam(slot, s < 2 ? WHITE : CORE, muzzle.lerp(goal, s / 5.0), goal, width * (1 - s * .17));
            if (s < 3) c.model(slot + 1, CORE, muzzle, .24 - s * .07, Quat.axis(goal.sub(muzzle), s * .8));
            if (s == 0) for (int i = 0; i < 5; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed() + shots, i).sub(goal.unit().mul(.6))), goal);
        }
    }

    /** A tripod, a head that follows its target, two barrels that recoil in turn. */
    static final class Turret extends Machine {
        private V heading = V.FORWARD;
        Turret(Rig rig, int duration) { super(rig, duration); }
        @Override void draw(int age, int since, double fold, double shrink, double heat, Canvas c) {
            double legs = pop(span(since, 1, 6)) * (1 - fold), up = pop(span(since, 3, 8)) * (1 - fold), head = pop(span(since, 5, 10)) * (1 - fold);
            double squash = since < 3 ? 1 - .25 * swell(since / 3.0) : 1;
            V hub = new V(0, .25 + .27 * up, 0), neck = hub.add(new V(0, .68 * up, 0));
            c.model(0, COPPER, hub, new V(.48 - .06 * legs, (.48 - .2 * legs) * squash, .48 - .06 * legs).mul(shrink), Quat.IDENTITY);
            c.model(1, IRON, hub.lerp(neck, .5 * up), new V(.52 - .35 * up, .08 + .58 * up, .52 - .35 * up).mul(shrink), Quat.IDENTITY);
            if (legs > .05) for (int i = 0; i < 3; i++) c.beam(2 + i, IRON, hub, VfxMath.polar(.84 * legs, Math.PI / 3 + i * Math.PI * 2 / 3, .03), .11);
            if (head < .05) return;
            V goal = rig.look != null ? local(rig.look).sub(neck).unit() : new V(Math.sin(age * .045) * .9, -.05, 1).unit();
            heading = heading.lerp(goal, .38).unit();
            if (heat > 0) heading = new V(heading.x(), heading.y() + .5 * heat, heading.z()).unit();
            Quat turn = Quat.look(heading);
            int s = age - shotAt;
            double kick = s < 8 ? .16 * (1 - out(s / 8.0)) : 0;
            V at = neck.add(turn.rotate(new V(0, .06, -kick * .25)));
            c.model(5, DARK, at, new V(.4, .35, .58).mul(head), turn);
            c.model(6, COPPER, at.add(turn.rotate(new V(0, 0, -.08))), new V(.56, .21, .38).mul(head), turn);
            for (int i = 0; i < 2; i++) {
                double back = shots % 2 == i ? kick : 0, x = i == 0 ? -.125 : .125;
                c.model(7 + i, IRON, at.add(turn.rotate(new V(x, .01, .54 * head - back))), new V(.105, .105, .64).mul(head), turn);
                c.model(9 + i, DARK, at.add(turn.rotate(new V(x, .01, .84 * head - back))), new V(.155, .155, .13).mul(head), turn);
            }
            boolean lit = heat > 0 ? age % 4 < 2 : rig.hot || s < 4 || age % 24 < 3;
            c.model(11, heat > 0 && lit ? HOT : lamp(lit), at.add(turn.rotate(new V(0, .25, -.12))), .17 * head, turn);
            if (fold == 0) tracer(c, 12, s, at.add(turn.rotate(new V(shots % 2 == 0 ? -.125 : .125, .01, .95))), .085);
            if (s == 0) { c.sound(Layer.IMPACT, "item.crossbow.shoot", .35f, 1.8f); c.sound(Layer.BODY, "block.piston.extend", .22f, 2f); }
            if (age == 18) c.sound(Layer.BODY, "block.note_block.pling", .35f, 1.6f);
        }
    }

    /** A coil tower: the rings light up from below, then the ball on top lets go. */
    static final class Tesla extends Machine {
        Tesla(Rig rig, int duration) { super(rig, duration); }
        @Override V heart() { return new V(0, .95, 0); }
        @Override void draw(int age, int since, double fold, double shrink, double heat, Canvas c) {
            double base = out(span(since, 0, 4)) * (1 - fold), tall = pop(span(since, 2, 9)) * (1 - fold);
            c.model(0, COPPER, new V(0, .24 - .16 * base, 0), new V(.48 + .24 * base, .48 - .34 * base, .48 + .24 * base).mul(shrink), Quat.IDENTITY);
            c.model(1, DARK, new V(0, .25 - .19 * base, 0), new V(.5 + .2 * base, .08 + .02 * base, .5 + .2 * base).mul(shrink), Quat.axis(V.UP, Math.PI / 4 * base));
            if (tall < .05) return;
            column(c, 2, DARK, new V(0, .1, 0), V.UP, 1.45 * tall, .17, Math.PI / 4);
            int s = age - shotAt;
            double load = heat > 0 ? 1 : s < 5 ? 0 : Math.min(1, rig.charge);
            for (int i = 0; i < 4; i++) {
                double late = pop(span(since, 4 + i * 1.4, 9 + i * 1.4)) * (1 - fold), w = .68 - i * .1;
                boolean lit = load > (i + 1) / 5.0 && (heat == 0 || (age / 2 + i) % 2 == 0);
                if (late > .05) c.model(3 + i, lit ? LAMP : PLATE, new V(0, (.36 + i * .3) * tall, 0), new V(w * late, .12, w * late), Quat.axis(V.UP, i * Math.PI / 8 + age * .02));
            }
            V ball = new V(0, 1.72 * tall, 0);
            double swollen = .33 + .08 * load + (s < 4 ? .1 * (1 - s / 4.0) : 0);
            c.model(7, heat > 0 ? HOT : PLATE, ball, swollen * tall, Quat.axis(V.UP, age * .05));
            c.model(8, load > .75 || s < 4 ? CORE : PLATE, ball, swollen * .86 * tall, Quat.axis(new V(1, 0, 1), Math.PI / 4).mul(Quat.axis(V.UP, age * .05)));
            column(c, 9, IRON, ball, V.UP, .42 * tall, .05, 0);
            if (load > .5 && age % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.ELECTRIC), ball.add(scatter(c.seed(), age).mul(.35)));
            if (s < 6 && fold == 0) for (int i = 0; i < Math.min(3, rig.struck.size()); i++) {
                V goal = local(rig.struck.get(i));
                path(c, 20 + i * 4, s < 2 ? WHITE : CORE, trace(ball, goal, c.seed() + shots * 9L + i * 3L + s / 2), .12 * (1 - s / 7.0));
                if (s == 0) for (int n = 0; n < 5; n++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.ELECTRIC, scatter(c.seed() + i, n), .25), goal);
            }
            if (s == 0) { c.sound(Layer.IMPACT, "entity.firework_rocket.blast", .4f, 1.7f); c.sound(Layer.BODY, "block.copper_bulb.turn_on", .9f, .7f); }
            if (age == 18) c.sound(Layer.BODY, "block.beacon.activate", .3f, 1.9f);
        }
    }

    /** The mine in the air. */
    static final class Toss extends TrackedEffect {
        Toss(Anchor anchor) { super(anchor, 44, 1); }
        @Override protected void draw(int age, double closing, Canvas c) {
            Quat turn = Quat.axis(LEFT, .35).mul(Quat.axis(V.UP, age * .8));
            c.model(0, DARK, V.ZERO, new V(.4, .1, .4), turn);
            c.model(1, COPPER, V.ZERO, new V(.38, .12, .38), turn.mul(Quat.axis(V.UP, Math.PI / 4)));
            c.model(2, lamp(age % 6 < 3), turn.rotate(new V(0, .1, 0)), .13, turn);
            if (age == 0) c.sound(Layer.BODY, "entity.snowball.throw", .5f, .7f);
        }
    }
    /** An armoured disc with four claws and one lamp. It jumps to the height of a chest and throws shrapnel. */
    static final class Mine extends Machine {
        static final int JUMP = 8;
        private int armedAt = -1, nextBeep;
        Mine(Rig rig, int duration) { super(rig, duration); }
        @Override boolean crate() { return false; }
        @Override V heart() { return new V(0, rig.armed ? 1.25 : .2, 0); }
        @Override double size() { return rig.radius * .55; }
        @Override void draw(int age, int since, double fold, double shrink, double heat, Canvas c) {
            if (rig.armed && armedAt < 0) { armedAt = age; c.sound(Layer.WARNING, "block.piston.extend", .8f, 1.9f); c.sound(Layer.WARNING, "block.note_block.pling", .6f, 2f); }
            V start = local(rig.thrown);
            double slide = out(span(age, 0, 8)), bounce = age < 5 ? .45 * swell(age / 5.0) : age < 9 ? .14 * swell((age - 5) / 4.0) : 0;
            double jump = armedAt < 0 ? 0 : out(span(age, armedAt, armedAt + JUMP - 1)), open = pop(span(age, 7, 13)) * (1 - fold);
            V at = start.lerp(V.ZERO, slide).add(new V(0, .08 + bounce + 1.17 * jump, 0));
            Quat turn = Quat.axis(V.UP, age < 9 ? age * .5 : 4.5 + (armedAt < 0 ? 0 : (age - armedAt) * 1.1));
            double size = 1.3 * shrink * (heat > 0 ? 1 + .3 * heat : 1);
            c.model(0, DARK, at, new V(.5, .1, .5).mul(size), turn);
            c.model(1, COPPER, at.add(new V(0, .015, 0)), new V(.46, .11, .46).mul(size), turn.mul(Quat.axis(V.UP, Math.PI / 4)));
            c.model(2, IRON, at.add(new V(0, .11, 0)), new V(.25, .09, .25).mul(size), turn);
            // The nearer an enemy, the faster it blinks.
            int period = heat > 0 || armedAt >= 0 ? 4 : (int) Math.round(24 - 20 * rig.near);
            boolean lit = age % period < Math.max(2, period / 4);
            c.model(3, lit && (armedAt >= 0 || rig.near > .55) ? HOT : lamp(lit), at.add(new V(0, .22, 0)), .14 * size, turn);
            if (open > .05 && jump == 0) for (int i = 0; i < 4; i++) {
                V out = VfxMath.polar(1, Math.PI / 4 + i * Math.PI / 2 + 4.5, 0);
                c.beam(4 + i, IRON, out.mul(.3).add(new V(0, .12, 0)), out.mul(.3 + .26 * open).add(new V(0, .12 - .09 * open, 0)), .08);
            }
            if (rig.near > 0 && armedAt < 0 && age >= nextBeep) { nextBeep = age + period; c.sound(Layer.WARNING, "block.note_block.bit", .25f + .25f * (float) rig.near, (float) (1 + .8 * rig.near)); }
            // Where it will tear: four corners that close in when somebody stepped on it.
            double wide = rig.radius * .8;
            if (armedAt >= 0) brackets(c, 10, (age - armedAt) % 4 < 2 ? HOT : CORE, new V(0, .08, 0), wide * (1.35 - .35 * out(span(age, armedAt, armedAt + 5))), .9, .1, Math.PI / 4 * jump);
            else if (rig.near > .1 && fold == 0) brackets(c, 10, lamp(lit), new V(0, .05, 0), wide, .25 + .4 * rig.near, .05, 0);
            if (age == 5) c.sound(Layer.BODY, "block.copper.place", .6f, 1.2f);
            if (age == 9) c.sound(Layer.BODY, "block.tripwire.click_on", .7f, .8f);
        }
        @Override void burst(int t, Canvas c) {
            if (!rig.armed) { super.burst(t, c); return; }
            V at = heart(); double open = out(span(t, 0, 6)), fade = 1 - in(span(t, 3, 11));
            // A flat disc of shrapnel: long splinters in every direction, level with the chest.
            if (fade > .02) for (int i = 0; i < 12; i++) {
                V way = VfxMath.polar(1, i * Math.PI / 6 + .2 * jitter(c.seed(), i), .22 * jitter(c.seed(), i + 20));
                double tip = rig.radius * open * (.8 + .2 * noise(c.seed(), i + 40)), tail = rig.radius * out(span(t, 1, 10)) * .75;
                if (tip > tail + .05) c.beam(100 + i, i % 3 == 0 ? IRON : i % 3 == 1 ? CORE : PLATE, at.add(way.mul(tail)), at.add(way.mul(tip)), .12 * fade);
            }
            blast(c, 114, 7, at, size() * .62, t / 12.0, WHITE, CORE, ORANGE, FUME);
            square(c, 122, CORE, new V(0, .08, 0), rig.radius * .95 * open, .09 * fade, Math.PI / 4 * open);
            debris(c, 127, COPPER, 4, at, .2, .3, t, .2 * (1 - span(t, 10, 18)) + .01);
            if (t == 0) {
                VfxShapes.burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 22, .7); VfxShapes.burst(c, Layer.BODY, ParticleKind.SMOKE, at, 10, .12);
                c.sound(Layer.IMPACT, "entity.generic.explode", .6f, 1.5f); c.sound(Layer.BODY, "block.anvil.land", .35f, 1.7f);
            }
        }
    }

    /** Three arms hold a lens; its light stands around it as a six-sided dome. */
    static final class Projector extends Machine {
        private int raisedAt = -1;
        Projector(Rig rig, int duration) { super(rig, duration); }
        @Override void draw(int age, int since, double fold, double shrink, double heat, Canvas c) {
            double base = out(span(since, 0, 3)) * (1 - fold), arms = pop(span(since, 1, 5)) * (1 - fold);
            c.model(0, COPPER, new V(0, .24 - .13 * base, 0), new V(.48 + .06 * base, .48 - .28 * base, .48 + .06 * base).mul(shrink), Quat.IDENTITY);
            c.model(1, DARK, new V(0, .25 - .17 * base, 0), new V(.5 + .1 * base, .08, .5 + .1 * base).mul(shrink), Quat.axis(V.UP, Math.PI / 4));
            if (arms < .05) return;
            for (int i = 0; i < 3; i++) c.beam(2 + i, IRON, VfxMath.polar(.2, i * Math.PI * 2 / 3, .18), VfxMath.polar(.34 * arms, i * Math.PI * 2 / 3, .18 + .42 * arms), .07);
            if (raisedAt < 0 && rig.fired > 0) { raisedAt = age; c.sound(Layer.IMPACT, "block.beacon.activate", .6f, 1.7f); c.sound(Layer.BODY, "entity.breeze.deflect", .5f, .8f); }
            int s = age - shotAt;
            V lens = new V(0, .68 + .03 * Math.sin(age * .2), 0);
            c.model(5, heat > 0 && age % 4 < 2 ? HOT : s < 6 ? WHITE : CORE, lens, (.2 + (s < 6 ? .1 * (1 - s / 6.0) : 0)) * arms, Quat.axis(new V(1, 1, 0), age * .16));
            if (raisedAt < 0) return;
            double rise = pop(span(age, raisedAt, raisedAt + 8)) * (1 - fold), r = rig.radius;
            if (rise < .05) return;
            double pulse = s < 10 ? 1 - s / 10.0 : 0, width = (.05 + .05 * pulse) * (heat > 0 ? 1 - .6 * noise(c.seed(), age) : 1);
            V[] low = new V[7], high = new V[7];
            for (int i = 0; i < 7; i++) { double a = i * Math.PI / 3; low[i] = VfxMath.polar(r * rise, a, .06); high[i] = VfxMath.polar(r * .58 * rise, a, r * .78 * rise); }
            for (int i = 0; i < 6; i++) {
                c.beam(10 + i, CORE, low[i], low[i + 1], width);
                c.beam(16 + i, PLATE, high[i], high[i + 1], width);
                c.beam(22 + i, pulse > 0 ? CORE : PLATE, low[i], high[i], width);
                // The panes light up when it rises and whenever it feeds the shields.
                if (pulse > .05) {
                    V mid = low[i].add(low[i + 1]).add(high[i]).add(high[i + 1]).mul(.25), across = low[i + 1].sub(low[i]), slope = high[i].add(high[i + 1]).sub(low[i]).sub(low[i + 1]).mul(.5);
                    c.model(28 + i, Look.sheet((int) (110 * pulse) << 24 | AMBER), mid, new V(across.length() * .78, slope.length(), 1), Quat.look(across.cross(slope), slope));
                }
            }
            if (age == raisedAt) VfxShapes.wave(c, Layer.BODY, ParticleKind.CLOUD, new V(0, .2, 0), 18, .35);
            if (s == 0 && age != raisedAt) c.sound(Layer.BODY, "block.beacon.power_select", .35f, 1.8f);
        }
    }

    /** Four rotors, one eye, one small barrel. It banks when it moves and clamps a sight around what it has locked. */
    static final class Drone extends Machine {
        private V last, lean = V.ZERO, aim = V.FORWARD, sight; private int lockedAt = -1;
        Drone(Rig rig, int duration) { super(rig, duration); }
        @Override boolean crate() { return false; }
        @Override double size() { return 1.6; }
        @Override V heart() { return V.ZERO; }
        @Override void draw(int age, int since, double fold, double shrink, double heat, Canvas c) {
            V here = rig.anchor.at();
            if (last != null) lean = lean.lerp(local(here.add(here.sub(last))), .25);
            last = here;
            double open = pop(span(age, 2, 8)) * (1 - .9 * fold) * shrink, size = out(span(age, 0, 5)) * shrink, dive = heat > .6 ? in(span(heat, .6, 1)) * .7 : 0;
            if (open < .03) return;
            Quat tilt = Quat.axis(LEFT, Math.clamp(lean.z() * 1.2, -.35, .35) + dive).mul(Quat.axis(V.FORWARD, Math.clamp(-lean.x() * 1.2, -.35, .35)));
            V at = new V(0, .05 * Math.sin(age * .23) + fold * .8, 0);
            int s = age - shotAt;
            V goal = rig.look == null ? V.FORWARD : local(rig.look).sub(at).unit();
            aim = aim.lerp(goal, .4).unit();
            c.model(0, DARK, at, new V(.24, .15, .36).mul(size), tilt);
            c.model(1, COPPER, at.add(tilt.rotate(new V(0, .07, -.03))), new V(.28, .07, .24).mul(size), tilt);
            for (int i = 0; i < 2; i++) c.model(2 + i, IRON, at.add(tilt.rotate(new V(0, .04, 0))), new V(.045, .035, .72 * open), tilt.mul(Quat.axis(V.UP, Math.PI / 4 + i * Math.PI / 2)));
            for (int i = 0; i < 4; i++) c.model(4 + i, WHITE, at.add(tilt.rotate(VfxMath.polar(.36 * open, Math.PI / 4 + i * Math.PI / 2, .09))), new V(.34 * open, .015, .05), tilt.mul(Quat.axis(V.UP, age * (i % 2 == 0 ? 1.25 : -1.25) + i)));
            c.model(8, heat > 0 ? HOT : lamp(rig.look != null || age % 20 < 4), at.add(tilt.rotate(new V(0, 0, .18))), .1 * size, tilt);
            V muzzle = at.add(new V(0, -.1, 0)).add(aim.mul(.22));
            c.beam(9, IRON, at.add(new V(0, -.1, 0)).sub(aim.mul(.06 + (s < 5 ? .08 : 0))), muzzle, .06 * size);
            if (fold == 0) tracer(c, 10, s, muzzle, .055);
            if (s == 0) c.sound(Layer.IMPACT, "block.dispenser.launch", .35f, 1.9f);
            if (age == 2) { c.sound(Layer.BODY, "block.copper_trapdoor.open", .7f, 1.5f); c.sound(Layer.BODY, "block.beacon.ambient", .3f, 2f); }
            if (rig.locked == null || fold > 0 || heat > 0) { lockedAt = -1; sight = null; return; }
            // The sight: four bars that snap in around the enemy and keep turning.
            V mark = rig.locked.add(new V(0, rig.lockedHeight * .5, 0));
            if (lockedAt < 0 || sight != null && sight.sub(mark).length() > 3) { lockedAt = age; c.soundAt(Layer.WARNING, local(mark), "block.note_block.pling", .35f, 2f); }
            sight = mark;
            double far = 1.5 - .65 * pop(span(age, lockedAt, lockedAt + 7));
            for (int i = 0; i < 4; i++) {
                V way = VfxMath.polar(1, i * Math.PI / 2 + age * .05, 0), from = local(mark.add(way.mul(far))), to = local(mark.add(way.mul(far + .42)));
                c.beam(12 + i, s < 3 ? CORE : HOT, from, to, .085);
            }
        }
    }

    /** All cables of one player, with the pulses running through them. */
    static final class Cables extends TrackedEffect {
        static final int LIFE = 5900;
        private static final int PARTS = 4;
        private final Wires wires; private final V facing;
        Cables(Wires wires) { super(wires.anchor, LIFE, 4); this.wires = wires; facing = wires.anchor.direction(); }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            Frame frame = Frame.facing(anchor.at(), facing, 0);
            for (Wire wire : wires.list) {
                V a = frame.local(wire.a.plug()), b = frame.local(wire.b.plug());
                int t = wire.age, slot = wire.slot * 10;
                double length = b.sub(a).length(), grown = out(span(t, 0, Wires.GROW)), cut = wire.cut < 0 ? 0 : span(t - wire.cut, 0, Wires.FADE);
                boolean critical = wire.a.critical || wire.b.critical, hot = wire.a.hot;
                // A new cable shoots across, snaps taut and swings out.
                double swing = t < Wires.GROW ? 1 - grown : .55 * Math.exp(-(t - Wires.GROW) / 5.0) * Math.cos((t - Wires.GROW) * .9);
                double sag = Math.min(.1 + length * .045, .42) * (1 + swing) + cut * .5, width = (critical ? .1 : .065) * (1 - cut) * (1 - closing);
                if (width < .008 || length < .1) continue;
                int sparked = t - wire.sparkedAt;
                Look look = critical && t % 4 < 2 ? HOT : sparked < 4 ? CORE : PLATE;
                for (int i = 0; i < PARTS; i++) c.beam(slot + i, look, hang(a, b, sag, grown * i / PARTS), hang(a, b, sag, grown * (i + 1) / PARTS), width);
                if (t == Wires.GROW) {
                    c.soundAt(Layer.BODY, b, "block.chain.place", .5f, 1.4f); c.soundAt(Layer.BODY, b, "block.copper_bulb.turn_on", .6f, 1.5f);
                    for (int i = 0; i < 5; i++) c.point(Layer.BODY, Paint.of(ParticleKind.ELECTRIC), b.add(scatter(c.seed(), i).mul(.2)));
                }
                if (wire.cut == t) c.soundAt(Layer.DECORATION, a.lerp(b, .5), "block.tripwire.detach", .4f, 1.2f);
                if (t < Wires.GROW || cut > 0) continue;
                double speed = (critical ? .55 : hot ? .42 : .22) / Math.max(1.5, length);
                for (int i = 0; i < 2; i++) {
                    double u = t * speed + i * .5;
                    // A pulse that starts over must not be seen flying back.
                    if ((int) Math.floor(u) != (int) Math.floor(u - speed * 2)) continue;
                    c.model(slot + 4 + i, critical ? HOT : hot ? CORE : LAMP, hang(a, b, sag, i == 0 ? u % 1 : 1 - u % 1), hot || critical ? .2 : .15, Quat.look(b.sub(a)).mul(Quat.axis(V.FORWARD, t * .2)));
                }
                if (sparked < 5 && wire.spark != null) {
                    V goal = frame.local(wire.spark), from = hang(a, b, sag, Math.clamp(goal.sub(a).dot(b.sub(a)) / (length * length), .05, .95));
                    V corner = new V(goal.x(), from.y(), goal.z()).lerp(from, .4);
                    c.beam(slot + 6, WHITE, from, corner, .1 * (1 - sparked / 6.0)); c.beam(slot + 7, WHITE, corner, goal, .1 * (1 - sparked / 6.0));
                    if (sparked == 0) { for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.ELECTRIC, scatter(c.seed() + t, i), .3), goal); c.soundAt(Layer.IMPACT, goal, "entity.firework_rocket.twinkle", .3f, 1.9f); }
                }
            }
        }
        private static V hang(V a, V b, double sag, double t) { return a.lerp(b, t).sub(new V(0, Math.sin(Math.PI * t) * sag, 0)); }
    }

    /** A rail gun on the right shoulder: coils light up one after another, one straight beam, a hard recoil. */
    static final class Gun implements Effect {
        static final int FIRE = 3;
        private final V end;
        Gun(V end) { this.end = end; }
        @Override public int duration() { return 17; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            V grip = new V(-.46, 1.3, .1), way = end.sub(grip).unit();
            int t = age - FIRE;
            double size = Math.min(out(span(age, 0, 2)) + .4, 1) * (1 - in(span(age, 12, 17))), kick = t < 0 ? -.08 * age / FIRE : .34 * (1 - out(span(t, 0, 9)));
            Quat turn = Quat.look(way).mul(Quat.axis(LEFT, t < 0 ? 0 : -.35 * (1 - out(span(t, 0, 8)))));
            V at = grip.sub(way.mul(kick));
            if (size > .02) {
                c.model(0, COPPER, at, new V(.17, .22, .46).mul(size), turn);
                c.model(1, DARK, at.add(turn.rotate(new V(0, -.04, -.3 * size))), new V(.12, .26, .2).mul(size), turn);
                for (int i = 0; i < 2; i++) c.model(2 + i, IRON, at.add(turn.rotate(new V(0, i == 0 ? .075 : -.075, .68 * size))), new V(.06, .055, 1.0).mul(size), turn);
                for (int i = 0; i < 3; i++) c.model(4 + i, t < 0 && age > i || t >= 0 && t < 5 ? LAMP : DARK, at.add(turn.rotate(new V(0, 0, (.42 + i * .27) * size))), new V(.2, .22, .09).mul(size), turn);
            }
            if (age == 0) { c.sound(Layer.BODY, "item.crossbow.loading_end", .7f, 1.7f); c.sound(Layer.BODY, "block.copper_bulb.turn_on", .8f, 1.2f); }
            if (t < 0) return;
            V muzzle = grip.add(way.mul(1.25));
            double length = end.sub(muzzle).length(), thin = 1 - in(span(t, 0, 8));
            if (length < .2) return;
            if (thin > .03) {
                c.beam(10, WHITE, muzzle, end, .09 * thin + .01);
                if (t < 6) c.beam(11, ORANGE, muzzle.lerp(end, t * .1), end, .26 * thin);
            }
            // Three plates ride down the beam.
            for (int i = 0; i < 3; i++) {
                double u = out(span(t, i * .8, 5 + i * .8));
                if (u <= 0 || u >= .985) continue;
                c.model(12 + i, CORE, muzzle.lerp(end, u), new V(.44 - i * .08, .44 - i * .08, .04), Quat.look(way).mul(Quat.axis(V.FORWARD, i * .5 + t * .3)));
            }
            // It strikes as a cross.
            if (t < 8) for (int i = 0; i < 4; i++) {
                V out = Quat.look(way).rotate(VfxMath.rotate(new V(1, 0, 0), V.FORWARD, Math.PI / 4 + i * Math.PI / 2)).sub(way.mul(.35));
                double tip = .95 * out(span(t, 0, 5)), tail = .95 * out(span(t, 2, 8));
                if (tip > tail + .03) c.beam(16 + i, t < 2 ? WHITE : CORE, end.add(out.mul(tail)), end.add(out.mul(tip)), .1);
            }
            if (t == 0) {
                for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed(), i).sub(way.mul(.8))), end);
                for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.SMOKE, V.UP, .04), muzzle);
                c.sound(Layer.IMPACT, "item.trident.throw", .7f, 1.8f); c.sound(Layer.IMPACT, "entity.firework_rocket.blast", .5f, 1.4f);
                c.soundAt(Layer.BODY, end, "block.copper.hit", .9f, 1.6f);
            }
        }
    }

    /** The detonator box: the handle goes down, and then everybody waits. */
    static final class Plunger implements Effect {
        @Override public int duration() { return 26; }
        @Override public void frame(int age, Canvas c) {
            double up = pop(span(age, 0, 4)) * (1 - in(span(age, 19, 26))), push = in(span(age, 4, 8));
            if (up < .04) return;
            V at = new V(.15, 0, 1.15);
            c.model(0, COPPER, at.add(new V(0, .2 * up, 0)), new V(.46, .4, .34).mul(up), Quat.IDENTITY);
            c.model(1, DARK, at.add(new V(0, .41 * up, 0)), new V(.5, .06, .38).mul(up), Quat.IDENTITY);
            double tall = (.48 - .36 * push) * up;
            column(c, 2, IRON, at.add(new V(0, .42 * up, 0)), V.UP, tall, .06, 0);
            c.model(3, HOT, at.add(new V(0, .42 * up + tall, 0)), new V(.46, .08, .09).mul(up), Quat.IDENTITY);
            c.model(4, lamp(age >= 8 && age % 4 < 2), at.add(new V(0, .22 * up, .18)), .13 * up, Quat.IDENTITY);
            if (age == 0) c.sound(Layer.BODY, "block.copper.place", .7f, 1f);
            if (age == 8) {
                for (int i = 0; i < 8; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.ELECTRIC, scatter(c.seed(), i), .3), at.add(new V(0, .3, 0)));
                c.sound(Layer.IMPACT, "block.piston.contract", .8f, .8f); c.sound(Layer.IMPACT, "block.lever.click", 1f, .7f); c.sound(Layer.WARNING, "block.beacon.power_select", .5f, 1.4f);
            }
        }
    }

    /** A gun platform slides in overhead, three guide beams close on the target, then the column comes down and walks. */
    static final class Orbital implements Effect {
        static final int STRIKE = 36;
        private static final int SCORCH = 8;
        private static final double HIGH = 21.5;
        private final Anchor beam; private final double radius; private final int burn;
        private final V[] sides = new V[5], burnt = new V[SCORCH]; private final int[] sideAt = new int[5]; private int marks;
        Orbital(Anchor beam, double radius, int burn) { this.beam = beam; this.radius = radius; this.burn = burn; Arrays.fill(sideAt, -1); }
        /** One more beam, guided by a machine. */
        void side(int index, V world) { sides[index] = world; sideAt[index] = -1; }
        @Override public int duration() { return STRIKE + burn + 26; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            Frame stage = Frame.facing(beam.start(), beam.direction(), 0);
            V at = stage.local(beam.at());
            int t = age - STRIKE, after = t - burn;
            platform(age, after, at, c);
            if (t < 0) { designate(age, c); return; }
            double on = after < 0 ? 1 : 1 - in(span(after, 0, 9));
            // The column falls in two ticks, is widest in the third, then settles to a thin core inside glass.
            double foot = HIGH * (1 - span(t + 1, 0, 2)) + (after < 0 ? 0 : HIGH * in(span(after, 2, 10))), blow = t < 3 ? 1 : 1 - out(span(t, 3, 12)), hum = 1 + .08 * Math.sin(age * 1.3);
            if (on > .02 && HIGH - foot > .1) {
                V low = at.add(new V(0, foot, 0));
                column(c, 30, WHITE, low, V.UP, HIGH - foot, (.34 + 1.0 * blow) * on * hum, age * .2);
                column(c, 31, CORE, low, V.UP, HIGH - foot, (.2 + 2.4 * blow) * on, -age * .13);
                column(c, 32, ORANGE, low, V.UP, HIGH - foot, (radius * .78 + 2.2 * blow) * on * hum, age * .07);
                // Square collars run down the outside, wider and wider.
                for (int i = 0; i < 3 && after < 0; i++) {
                    double u = t * .045 + i / 3.0, down = u % 1;
                    if (t < 4 || (int) Math.floor(u) != (int) Math.floor(u - .09)) continue;
                    square(c, 70 + i * 4, i == 0 ? WHITE : CORE, at.add(new V(0, (HIGH - 2) * (1 - down * down) + .3, 0)), radius * (.42 + .3 * down), .13, -age * .09);
                }
                int spit = t % 8;
                if (t > 12 && after < 0) debris(c, 90 + (t / 8 % 2) * 4, t / 8 % 2 == 0 ? HOT : SOIL, 4, at.add(new V(0, .1, 0)), .3, .42, spit, .3 * (1 - span(spit, 5, 8)) + .01);
            }
            double edge = t < 10 ? radius * (.3 + .7 * out(t / 6.0 > 1 ? 1 : t / 6.0)) : radius;
            if (on > .05) square(c, 38, t % 8 < 4 ? CORE : LAMP, at.add(new V(0, .09, 0)), edge * .8, (.1 + .12 * blow) * on, age * .06);
            if (t < 12) {
                square(c, 42, WHITE, new V(0, .12, 0), 1 + radius * 1.9 * out(span(t, 0, 9)), .2 * (1 - in(span(t, 3, 12))), Math.PI / 4);
                debris(c, 46, SOIL, 6, V.ZERO, .42, .62, t, .55 * (1 - span(t, 8, 12)) + .01);
            }
            // What it passes over stays black.
            if (after < 0 && t % 10 == 2 && marks < SCORCH) burnt[marks++] = at;
            double gone = 1 - in(span(after, 10, 26));
            for (int i = 0; i < marks; i++) c.model(52 + i, i == marks - 1 && after < 4 ? HOT : SOOT, burnt[i].add(new V(0, .02 + i * .003, 0)), new V((1.5 + .5 * noise(c.seed(), i)) * gone + .01, .03, (1.2 + .6 * noise(c.seed(), i + 9)) * gone + .01), Quat.axis(V.UP, i * .7));
            for (int i = 0; i < sides.length; i++) {
                if (sides[i] == null) continue;
                if (sideAt[i] < 0) sideAt[i] = age;
                int s = age - sideAt[i];
                if (s > 8) { sides[i] = null; continue; }
                V struck = stage.local(sides[i]);
                column(c, 62 + i, s < 2 ? WHITE : CORE, struck, V.UP, HIGH - 1, .34 * (1 - in(s / 8.0)) + .01, age);
                if (s == 0) { VfxShapes.burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, struck.add(new V(0, .6, 0)), 14, .5); c.soundAt(Layer.IMPACT, struck, "item.trident.hit_ground", .8f, .8f); c.soundAt(Layer.IMPACT, struck, "entity.firework_rocket.blast", .6f, .9f); }
            }
            if (t == 0) {
                c.shake(14);
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xFFF1D0), new V(0, 1.5, 0));
                VfxShapes.wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .3, 0), 34, .75);
                VfxShapes.burst(c, Layer.BODY, ParticleKind.LAVA, new V(0, .5, 0), 12, .2);
                VfxShapes.burst(c, Layer.BODY, ParticleKind.LARGE_SMOKE, new V(0, .5, 0), 16, .14);
                c.sound(Layer.IMPACT, "entity.generic.explode", 1f, .55f); c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", 1f, .6f); c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1f, .6f);
            }
            if (after < 0) {
                for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.SMOKE, VfxMath.polar(1, age * .7 + i * 1.57, .35), .09), at.add(new V(0, .2, 0)));
                if (t % 2 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.LAVA), at.add(new V(0, .2, 0)));
                if (t % 8 == 7) { c.soundAt(Layer.BODY, at, "block.respawn_anchor.deplete", .5f, 1.1f); VfxShapes.burst(c, Layer.BODY, ParticleKind.ELECTRIC, at.add(new V(0, .5, 0)), 8, .4); }
                if (t % 20 == 4) c.soundAt(Layer.BODY, at, "block.beacon.ambient", .9f, .6f);
            }
            if (after == 1) c.soundAt(Layer.BODY, at, "block.beacon.deactivate", .9f, .7f);
            if (after > 4 && after % 4 == 0) for (int i = 0; i < marks; i++) c.point(Layer.DECORATION, Paint.moving(ParticleKind.SMOKE, V.UP, .05), burnt[i].add(new V(0, .1, 0)));
        }
        private void designate(int age, Canvas c) {
            V low = new V(0, .07, 0);
            double close = out(span(age, 0, 14)), lock = span(age, 24, STRIKE), half = radius * (2.4 - 1.5 * close);
            Look look = age > 24 && age % 4 < 2 ? WHITE : HOT;
            brackets(c, 0, look, low, half, radius * .45, .1, (1 - close) * .8);
            for (int i = 0; i < 4; i++) {
                V way = VfxMath.polar(1, i * Math.PI / 2, 0);
                c.beam(8 + i, look, low.add(way.mul(radius * (.95 - .65 * close))), low.add(way.mul(radius * (.95 - .25 * close) + .05)), .07);
            }
            // A scan line sweeps the field once.
            if (age > 3 && age < 20) { double z = radius * .9 * (1 - 2 * smooth(span(age, 3, 20))); c.beam(12, LAMP, new V(-radius * .9, .1, z), new V(radius * .9, .1, z), .06); }
            double shut = in(span(age, 6, STRIKE - 2));
            if (age >= 6) for (int i = 0; i < 3; i++) {
                double a = i * Math.PI * 2 / 3 + shut * 2.6, r = radius * 2.1 * (1 - shut);
                c.beam(13 + i, lock > 0 ? WHITE : CORE, VfxMath.polar(r, a, .05), VfxMath.polar(.5 + r * .25, a, HIGH), .07 + .06 * lock);
                if (age % 2 == 0) c.point(Layer.WARNING, Paint.moving(ParticleKind.ELECTRIC, V.UP, .15), VfxMath.polar(r, a, .1));
            }
            if (lock > 0) for (int i = 0; i < 8; i++) c.point(Layer.BODY, Paint.trail(AMBER, new V(0, 4, 0), 8), VfxMath.polar(radius * .8 * (1 - lock), i * .785 + age, .1));
            if (age == 0) { c.sound(Layer.WARNING, "item.spyglass.use", 1f, .8f); c.sound(Layer.WARNING, "block.beacon.activate", .8f, .7f); }
            int beat = age < 14 ? 7 : age < 26 ? 4 : 2;
            if (age % beat == 0) c.sound(Layer.WARNING, "block.note_block.pling", .6f, (float) Math.min(2, .8 + age * .035));
            if (age == 26) c.sound(Layer.WARNING, "entity.warden.sonic_charge", .6f, 1.6f);
        }
        /** The satellite: a dark hull, a copper collar, a lens and two wings of solar cells that swing open. */
        private void platform(int age, int after, V over, Canvas c) {
            double come = out(span(age, 0, 16)), leave = in(span(after, 10, 26)), wings = pop(span(age, 8, 20)) * (1 - span(after, 6, 14));
            V at = over.add(new V(0, HIGH + 1.6 + 5 * (1 - come) + 4 * leave, -8 * (1 - come)));
            double size = come * (1 - leave);
            if (size < .05) return;
            Quat turn = Quat.axis(V.UP, .5 + age * .006);
            c.model(20, DARK, at, new V(1.7, 1.5, 1.7).mul(size), turn);
            c.model(21, COPPER, at.add(new V(0, -.75 * size, 0)), new V(2.1, .4, 2.1).mul(size), turn.mul(Quat.axis(V.UP, Math.PI / 4)));
            c.model(22, age > 24 && after < 2 ? CORE : LAMP, at.add(new V(0, -1.1 * size, 0)), new V(1, .5, 1).mul(size), turn);
            if (wings > .05) for (int i = 0; i < 2; i++) {
                double side = i == 0 ? 1 : -1, reach = 3.6 * wings * size;
                c.model(23 + i, CELL, at.add(turn.rotate(new V(side * (.95 + reach / 2), 0, 0))), new V(reach, .12, 1.7 * size), turn.mul(Quat.axis(LEFT, .35)));
                c.model(25 + i, IRON, at.add(turn.rotate(new V(side * (.95 + reach / 2), -.02, 0))), new V(reach * 1.04, .2, .14), turn);
            }
        }
    }
}
