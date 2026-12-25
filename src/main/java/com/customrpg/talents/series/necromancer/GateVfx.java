package com.customrpg.talents.series.necromancer;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.talents.series.necromancer.Bones.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The ultimate: a gate grows out of the ground, opens, lets five rows of the dead out, and slams shut. */
final class GateVfx {
    private GateVfx() {}
    static final int OPEN = 38, ROWS = 5, STEP = 11, SHUT = 108, AFTER = 28, JOIN = 4;
    private static final double SPEED = .7;
    /** How far the front of a row has come along the road, or -1 while it waits behind the gate. */
    static double front(int row, int age) { int t = age - OPEN - row * STEP; return t < 0 ? -1 : t * SPEED; }

    /** Stands at the origin and opens toward +z. */
    static final class Gate implements Effect {
        @Override public int duration() { return SHUT + AFTER; }
        @Override public double extent() { return 30; }
        @Override public void frame(int age, Canvas c) {
            double up = .35 * out(span(age, 2, 12)) + .65 * out(span(age, 13, 27)), gone = in(span(age, SHUT + 10, SHUT + AFTER));
            double sunk = -7.6 * (1 - up) - 7.6 * gone, tremble = age < 27 || gone > 0 ? Math.sin(age * 2.1) * .05 : age >= SHUT && age < SHUT + 6 ? Math.sin(age * 3) * .09 : 0;
            V base = new V(tremble, sunk, 0);
            for (int side = -1; side <= 1; side += 2) {
                int slot = side < 0 ? 0 : 5;
                c.model(slot, DARK, base.add(new V(side * 2.65, 2.7, 0)), new V(1.05, 5.4, 1.15), Quat.IDENTITY);
                c.model(slot + 1, SLATE, base.add(new V(side * 2.65, .3, 0)), new V(1.5, .65, 1.6), Quat.IDENTITY);
                c.model(slot + 2, SLATE, base.add(new V(side * 2.65, 5.5, 0)), new V(1.45, .5, 1.5), Quat.IDENTITY);
                // Two long ribs grip the pillar and bend over the road.
                bone(c, slot + 3, BONE, base.add(new V(side * 3.5, .2, .5)), base.add(new V(side * 3.9, 3.6, .75)), .42);
                bone(c, slot + 4, BONE, base.add(new V(side * 3.9, 3.5, .75)), base.add(new V(side * 2.5, 6.9, .9)), .34);
            }
            c.model(10, DARK, base.add(new V(0, 5.95, 0)), new V(6.4, .8, 1.1), Quat.IDENTITY);
            for (int side = -1; side <= 1; side += 2) c.model(side < 0 ? 11 : 12, SLATE, base.add(new V(side * 1.5, 6.85, 0)), new V(3.5, .5, 1), Quat.axis(V.FORWARD, -side * .42));
            double wide = out(span(age, OPEN - 8, OPEN + 4)) * (1 - in(span(age, SHUT - 7, SHUT))), jaw = .1 + .65 * wide, glow = span(age, 24, 34);
            skull(c, 60, BONE, base.add(new V(0, 6.5, .75)), Quat.axis(LEFT, .18), 1.9, jaw, glow * (age % 9 == 0 ? .7 : 1) * (1 - gone));
            // The door leaves turn on the inner edges of the pillars.
            for (int side = -1; side <= 1; side += 2) {
                int slot = side < 0 ? 22 : 26;
                Quat turn = Quat.axis(V.UP, side * 1.8 * wide);
                V hinge = base.add(new V(side * 2.15, 2.75, .25));
                V in = turn.rotate(new V(-side * 1.06, 0, 0));
                c.model(slot, SLATE, hinge.add(in), new V(2.1, 5.3, .22), turn);
                V skin = turn.rotate(new V(0, 0, .16));
                for (int bar = 0; bar < 2; bar++) c.model(slot + 1 + bar, BONE, hinge.add(in).add(skin).add(new V(0, bar == 0 ? 1.5 : -1.5, 0)), new V(.3, 2, .22), turn.mul(Quat.axis(V.FORWARD, Math.PI / 2)));
                c.model(slot + 3, VOID, hinge.add(turn.rotate(new V(-side * 1.9, 0, .2))), new V(.22, .7, .16), turn);
            }
            if (wide > .04) {
                // Behind the leaves there is nothing but the dark and a wall of soul fire.
                c.model(30, VOID, base.add(new V(0, 2.75, -.5)), new V(4.3, 5.4, .1), Quat.IDENTITY);
                for (int i = 0; i < 3; i++) {
                    double tall = (3.6 + .7 * Math.sin(age * .35 + i * 2.1) + (i == 1 ? .9 : 0)) * wide;
                    c.model(13 + i, SOUL, base.add(new V((i - 1) * 1.36, .05 + tall / 2, -.3 + .05 * i)), new V(1.5, tall, .34), Quat.IDENTITY);
                }
            }
            for (int side = -1; side <= 1; side += 2) if (glow > 0 && gone < .6) c.model(side < 0 ? 32 : 33, SOUL, base.add(new V(side * 3.0, 6.3, .2)), new V(.7, 1.5, .7).mul(glow), Quat.axis(V.UP, age * .1));
            if (age < 27) {
                for (int i = 0; i < 7; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "deepslate" : "soul_soil"), new V(-3.4 + i * 1.13, .15, .9));
                debris(c, 36, EARTH, 8, new V(0, .1, .6), .26, .4, age < 13 ? age - 2 : age - 13, .45 * (1 - span(age < 13 ? age : age - 11, 8, 14)) + .01);
            }
            if (age == 0) { c.sound(Layer.WARNING, "entity.warden.dig", .8f, .5f); c.sound(Layer.WARNING, "block.bell.resonate", .9f, .5f); }
            if (age == 13) c.sound(Layer.WARNING, "entity.warden.emerge", .5f, .6f);
            if (age == OPEN - 8) { c.sound(Layer.WARNING, "block.iron_door.open", 1f, .5f); c.sound(Layer.WARNING, "entity.wither.ambient", .35f, .5f); }
            if (wide > .5 && age % 2 == 0) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL_FLAME, new V(0, .1, 1), .22), new V(jitter(c.seed(), age + i * 40) * 1.8, noise(c.seed(), age + i * 70) * 4, .3));
            if (age == SHUT) {
                c.shake(14);
                for (int i = 0; i < 22; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.SOUL_FLAME, new V(jitter(3, i), jitter(4, i) * .5, 1.6), .4), new V(jitter(5, i) * .3, .4 + i * .23, .4));
                wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .2, .6), 26, .4);
                c.sound(Layer.IMPACT, "block.iron_door.close", 1f, .5f); c.sound(Layer.IMPACT, "block.bell.use", 1f, .5f); c.sound(Layer.IMPACT, "entity.warden.attack_impact", .9f, .5f);
            }
            if (age == SHUT + 10) c.sound(Layer.BODY, "entity.warden.dig", .6f, .6f);
        }
    }

    /** Those who march, those who join on the way, and the bones that spring from the road when the gate shuts. */
    static final class Procession implements Effect {
        private final double length, width; private final List<V> joined;
        private final int[] since = new int[JOIN];
        Procession(double length, double width, List<V> joined) { this.length = length; this.width = width; this.joined = joined; }
        @Override public int duration() { return SHUT + 22; }
        @Override public double extent() { return 30; }
        @Override public void frame(int age, Canvas c) {
            for (int row = 0; row < ROWS; row++) {
                double front = front(row, age);
                if (front < 0 || front > length + 1) continue;
                double fade = Math.min(span(front, 0, 1.2), 1 - span(front, length - 1, length + 1));
                for (int i = 0; i < 3; i++) {
                    // They come through the door side by side and fan out to the width of the road.
                    double wide = .45 + .55 * smooth(span(front, 0, 4)), lane = (i - 1) * (width - .7) * wide + .35 * jitter(c.seed(), row * 3 + i), z = front - Math.abs(i - 1) * .55;
                    spirit(c, row * 12 + i * 4, new V(lane, 0, Math.max(.2, z)), age + row * 5 + i * 3, (1.3 + .25 * noise(c.seed(), row * 3 + i + 50)) * fade, V.FORWARD);
                }
                if (age % 2 == 0) for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .04), new V(jitter(c.seed(), age * 4 + i) * width, .2, Math.max(0, front - 1)));
                if (front == 0 || age % 10 == 0 && row % 2 == 0) c.soundAt(Layer.BODY, new V(0, 1, front), "entity.skeleton.step", .9f, .5f);
                if (front == 0) c.sound(Layer.BODY, row % 2 == 0 ? "entity.vex.ambient" : "entity.allay.ambient_without_item", .45f, .5f);
            }
            for (int i = 0; i < Math.min(JOIN, joined.size()); i++) {
                if (since[i] == 0) { since[i] = age; c.soundAt(Layer.BODY, joined.get(i), "particle.soul_escape", 1f, .6f); }
                double t = age - since[i], rise = out(span(t, 0, 10)), left = 1 - in(span(age, SHUT, SHUT + 8));
                spirit(c, 90 + i * 4, joined.get(i).add(new V(0, -1.8 * (1 - rise), Math.sin(t * .08) * .3)), age + i * 4, 1.35 * left, new V(Math.sin(t * .05 + i), 0, 1));
            }
            // The last blow: ribs spring out of the whole road.
            int t = age - SHUT;
            if (t < 0) return;
            double up = pop(span(t, 0, 5)), down = in(span(t, 9, 21));
            for (int i = 0; i < 14; i++) {
                double side = i % 2 == 0 ? 1 : -1, z = 1 + (length - 1.5) * (i / 2) / 6.0, tall = (2.5 + .8 * noise(c.seed(), i)) * up * (1 - down);
                V root = new V(side * (width - .35), -.3, z), lean = new V(-side * .62, 1, .25);
                column(c, 60 + i * 2, BONE, root, lean, tall * .62, .42, i);
                column(c, 61 + i * 2, PALE, root.add(lean.unit().mul(tall * .55)), new V(-side * 1.7, .8, .3), tall * .55, .26, i);
            }
            if (t == 0) for (int i = 0; i < 30; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "bone_block"), new V(jitter(8, i) * width, .3, length * i / 30));
        }
    }
    /** 4 slots. Skull and shoulders of somebody whose body is nothing but soul fire, about two blocks tall. */
    private static void spirit(Canvas c, int slot, V at, double age, double size, V toward) {
        if (size < .05) return;
        Quat turn = Quat.look(toward), sway = turn.mul(Quat.axis(V.FORWARD, Math.sin(age * .28) * .1)).mul(Quat.axis(LEFT, .22));
        double step = Math.abs(Math.sin(age * .28)) * .12;
        V neck = at.add(new V(0, 1.18 * size + step, 0)), head = neck.add(sway.rotate(new V(0, .34, .1).mul(size)));
        c.model(slot, BONE, head, new V(.42, .46, .42).mul(size), sway);
        c.model(slot + 1, VOID, head.add(sway.rotate(new V(0, -.02, .2).mul(size))), new V(.33, .13, .06).mul(size), sway);
        c.model(slot + 2, PALE, neck, new V(.98, .17, .24).mul(size), sway);
        c.model(slot + 3, SOUL, at.add(turn.rotate(new V(0, .62, -.12).mul(size))), new V(.64, 1.24, .42).mul(size), turn.mul(Quat.axis(LEFT, .3)));
    }
}
