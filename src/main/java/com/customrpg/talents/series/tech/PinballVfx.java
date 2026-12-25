package com.customrpg.talents.series.tech;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.tech.TechVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** A steel ball with a tail of light. What it strikes lights up like a table: stars on enemies, caps on machines, points above both, two flippers before the player. */
final class PinballVfx implements Effect {
    private static final Look STEEL = Look.block("light_gray_concrete"), SHEEN = Look.block("iron_block"), CAP = Look.block("red_concrete"), RIM = Look.block("white_concrete"), YELLOW = Look.block("yellow_concrete");
    private static final int TAIL = 5, SHOWN = 4, PARTS = 13, ROLL = 24;
    /** A scale that climbs with every hit, in halftones. */
    private static final int[] SCALE = {0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24};
    private final Ball ball; private final Frame stage;
    private final Deque<V> past = new ArrayDeque<>(); private final Map<Integer, Integer> since = new HashMap<>();
    private int seen, overAt = -1, notes, battedAt = -99; private double flippers, spin;
    PinballVfx(Ball ball, V origin, V facing) { this.ball = ball; stage = Frame.facing(origin, facing, 0); }
    @Override public int duration() { return 260; }
    @Override public boolean done(int age) { return overAt >= 0 && age - overAt >= ROLL; }
    @Override public double extent() { return 32; }
    @Override public int modelBudget() { return 64; }
    /** What is written here can be read by the player. */
    private Quat readable(V at) { V way = stage.local(ball.home).add(new V(0, .75, 0)).sub(at); return Quat.look(way.length() < .1 ? V.FORWARD : way); }
    private static float pitch(int step) { return (float) Math.min(2, .5 * Math.pow(2, SCALE[Math.min(step, SCALE.length - 1)] / 12.0)); }

    @Override public void frame(int age, Canvas c) {
        V at = stage.local(ball.anchor.at());
        if (ball.over() && overAt < 0) overAt = age;
        if (age == 0) { c.sound(Layer.BODY, "block.piston.contract", .7f, 1.6f); c.sound(Layer.IMPACT, "item.crossbow.shoot", .8f, 1.3f); c.sound(Layer.BODY, "block.heavy_core.hit", .8f, 1.6f); }
        while (seen < ball.bumps.size()) { since.put(seen, age); sound(ball.bumps.get(seen), c); seen++; }
        for (int i = Math.max(0, seen - SHOWN); i < seen; i++) bump(ball.bumps.get(i), i, age - since.get(i), c);
        flip(age, c);
        if (overAt >= 0) { drain(age - overAt, at, c); return; }
        boolean waits = ball.homeward && ball.wait > 0;
        // It dances on the flippers until somebody strikes it.
        V shown = waits ? at.add(new V(0, .3 * swell((ball.wait % 4) / 4.0), 0)) : at;
        V before = past.isEmpty() ? shown : past.getLast(), way = shown.sub(before);
        if (way.length() > .05) spin += .8;
        double hot = span(ball.strength, 1, Ball.STRONGEST);
        solid(c, shown, .34 + .1 * hot, before.sub(shown));
        past.addLast(shown);
        while (past.size() > TAIL + 1) past.removeFirst();
        List<V> tail = new ArrayList<>(past);
        for (int i = 1; i < tail.size(); i++) {
            double u = i / (double) (tail.size() - 1);
            c.beam(4 + i, i > tail.size() - 3 ? WHITE : hot > .5 ? HOT : i > 2 ? CORE : ORANGE, tail.get(i - 1), tail.get(i), (.02 + .1 * u * u) * (1 + .6 * hot));
        }
        if (way.length() > .3 && age % 2 == 0) c.point(Layer.BODY, Paint.spark(way.mul(-1)), shown);
        // A ring closes in on it: strike now.
        if (waits && ball.bats < Ball.BATS) {
            V toward = stage.local(ball.home.add(ball.facing)).sub(stage.local(ball.home));
            ring(c, 10, YELLOW, shown, toward, .36 + .34 * ball.wait / (double) Ball.DANCE, 6, .04, 0);
        }
    }
    /** Four slots. Cubes turned against each other are as round as cubes get. */
    private void solid(Canvas c, V at, double size, V roll) {
        Quat turn = Quat.axis(new V(1, .3, 0), spin);
        c.model(0, STEEL, at, size, turn);
        c.model(1, SHEEN, at, size * .96, turn.mul(Quat.axis(new V(1, 1, 0), Math.PI / 4)));
        c.model(2, STEEL, at, size * .96, turn.mul(Quat.axis(new V(0, 1, 1), Math.PI / 4)));
        // The light on it stays where it is while the ball turns.
        c.model(3, WHITE, at.add(new V(.12, .46, -.32).mul(size)), size * .42, Quat.axis(new V(1, 1, 0), .7));
    }
    private void sound(Ball.Bump bump, Canvas c) {
        V at = stage.local(bump.at());
        switch (bump.what()) {
            case ENEMY -> { c.soundAt(Layer.IMPACT, at, "block.note_block.bell", .9f, pitch(notes++)); c.soundAt(Layer.IMPACT, at, "block.heavy_core.hit", 1f, 1.3f); }
            case BUMPER -> { c.soundAt(Layer.IMPACT, at, "block.note_block.pling", .8f, pitch(notes)); c.soundAt(Layer.IMPACT, at, "block.slime_block.hit", .8f, 1.5f); c.soundAt(Layer.BODY, at, "block.copper_bulb.turn_on", 1f, 1.3f); }
            case WALL -> c.soundAt(Layer.BODY, at, "block.heavy_core.hit", .8f, 1.8f);
            case BAT -> { c.sound(Layer.IMPACT, "entity.player.attack.strong", .9f, 1.4f); c.sound(Layer.IMPACT, "block.heavy_core.place", 1f, 1.7f); c.sound(Layer.BODY, "block.piston.extend", .6f, 1.9f); }
        }
    }
    /** Thirteen slots for each of the last bumps. */
    private void bump(Ball.Bump bump, int number, int t, Canvas c) {
        int slot = 20 + number % SHOWN * PARTS; V at = stage.local(bump.at());
        if (bump.what() == Ball.What.BAT) { battedAt = Math.max(battedAt, since.get(number)); return; }
        if (bump.what() == Ball.What.BUMPER) {
            // The machine gets the cap of a bumper, which jumps under the ball and stays lit as long as it is overclocked.
            double up = pop(span(t, 0, 5)) * (1 - in(span(t, 34, 40))), squash = t < 7 ? 1 - .5 * swell(t / 7.0) : 1;
            if (up > .03) {
                V cap = at.sub(new V(0, .36, 0));
                for (int i = 0; i < 2; i++) c.model(slot + i, i == 0 ? CAP : RIM, cap.add(new V(0, .01 * i, 0)), new V(.86 * up, .2 * squash * up, .86 * up), Quat.axis(V.UP, i * Math.PI / 4 + t * .03));
                c.model(slot + 2, t % 6 < 3 ? CORE : LAMP, cap.add(new V(0, .14 * squash, 0)), new V(.42, .16 * squash, .42).mul(up), Quat.axis(V.UP, t * .03));
            }
            if (t < 9) square(c, slot + 3, t < 3 ? WHITE : CORE, at.sub(new V(0, .3, 0)), .5 + 1.0 * out(t / 9.0), .1 * (1 - t / 9.0), Math.PI / 4);
        } else if (t < 11) {
            // The ring of a bumper flashes around it, with a star inside, both flat toward the player.
            Quat face = readable(at); double fade = 1 - in(span(t, 3, 11)); boolean soft = bump.what() == Ball.What.WALL;
            if (!soft) ring(c, slot, t < 2 ? WHITE : t < 5 ? CAP : HOT, at, face.rotate(V.FORWARD), .32 + .5 * out(span(t, 0, 6)), 8, .15 * fade + .005, number);
            for (int i = 0; i < 4; i++) {
                V out = face.rotate(VfxMath.rotate(new V(1, 0, 0), V.FORWARD, i * Math.PI / 2 + Math.PI / 4 + .3 * jitter(c.seed(), number)));
                double tip = (soft ? .45 : 1.15) * out(span(t, -1, 4)), tail = tip * span(t, 1, 8);
                if (tip > tail + .03) c.beam(slot + 8 + i, t < 3 ? WHITE : YELLOW, at.add(out.mul(tail)), at.add(out.mul(tip)), .1 * fade + .005);
            }
            if (t == 0) for (int i = 0; i < 9; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed() + number, i)), at);
        }
        if (bump.points() > 0 && t < 18) {
            V over = at.add(new V(0, .75 + .75 * out(t / 18.0), 0));
            double size = (bump.what() == Ball.What.BUMPER ? .62 : .5) * pop(span(t, 0, 4)) * (1 - in(span(t, 12, 18)));
            if (size > .03) c.model(slot + 12, Look.glyph(String.valueOf(bump.points()), bump.what() == Ball.What.BUMPER ? 0xFFFF9A3C : 0xFFFFF07A), over, size, readable(over));
        }
    }
    /** Two flippers at the height of the hip: they come up when the ball is on its way home and snap when it is struck. */
    private void flip(int age, Canvas c) {
        boolean wanted = ball.homeward && !ball.over() || age - battedAt < 8;
        flippers = Math.clamp(flippers + (wanted ? .25 : -.2), 0, 1);
        if (flippers < .05) return;
        V middle = stage.local(ball.home).sub(new V(0, .32, 0)), ahead = stage.local(ball.home.add(ball.facing)).sub(stage.local(ball.home)), left = V.UP.cross(ahead).unit();
        int t = age - battedAt; double kick = t < 8 ? 1 - in(t / 8.0) : ball.wait > 0 ? .35 * swell(1 - (ball.wait % 4) / 4.0) : 0, size = pop(flippers);
        for (int i = 0; i < 2; i++) {
            V side = left.mul(i == 0 ? 1 : -1), pivot = middle.add(side.mul(.72)), tip = pivot.sub(side.mul(.6 * size)).add(new V(0, (-.22 + .62 * kick) * size, 0)), up = tip.sub(pivot).cross(ahead).unit();
            if (up.y() < 0) up = up.mul(-1);
            c.beam(80 + i * 3, CAP, pivot, tip, .13 * size); c.beam(81 + i * 3, RIM, pivot.add(up.mul(.07)), tip.add(up.mul(.07)), .08 * size);
            c.model(82 + i * 3, CORE, pivot, .17 * size, Quat.axis(ahead, .78));
        }
    }
    /** It misses the flippers, drops, rolls away and leaves the score behind. */
    private void drain(int t, V at, Canvas c) {
        double floor = -1.1, fall = Math.max(floor, .12 * t - .06 * t * t), gone = 1 - in(span(t, 14, ROLL - 2));
        if (t == 0) { past.clear(); c.soundAt(Layer.BODY, at, "block.note_block.bass", .7f, .9f); }
        if (t == 5) { c.soundAt(Layer.BODY, at, "block.heavy_core.fall", .9f, 1.5f); c.soundAt(Layer.BODY, at, "block.note_block.bass", .7f, .6f); }
        spin += .35;
        if (gone > .04) solid(c, at.add(new V(.05 * t, fall, .03 * t)), .34 * gone, V.UP);
        double size = .85 * pop(span(t, 0, 5)) * (1 - in(span(t, 17, ROLL)));
        V over = at.add(new V(0, .9 + .03 * t, 0));
        if (ball.score > 0 && size > .03) c.model(16, Look.glyph(String.valueOf(ball.score), 0xFFFFD040), over, size, readable(over));
    }
}
