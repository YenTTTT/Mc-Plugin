package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the beastkin leave in the ground: bones, prints and furrows. */
final class BeastkinHunt {
    private BeastkinHunt() {}
    static final Look FUR = Look.block("stripped_jungle_log"), MANE = Look.block("hay_block"), MUZZLE = Look.block("stripped_birch_wood"), EARTH = Look.block("coarse_dirt"), ROOTS = Look.block("rooted_dirt");
    private static final int PRINT = 0xB0301F12;

    /** 5 slots. A bone as a dog would draw it: a shaft with two knobs at each end. */
    private static void bone(Canvas c, int slot, V center, V along, V across, double length, double width) {
        V way = along.unit(), side = across.sub(way.mul(across.dot(way))).unit();
        column(c, slot, BONE, center.sub(way.mul(length / 2)), way, length, width, 0);
        for (int i = 0; i < 4; i++) c.model(slot + 1 + i, BONE, center.add(way.mul((i < 2 ? -1 : 1) * length * .5)).add(side.mul((i % 2 == 0 ? -1 : 1) * width * .62)), width * 1.25, Quat.stand(way).mul(Quat.axis(V.UP, .4 + i)));
    }

    // ---- the bone in the ground

    /** Earth flies backward, a bone drops into the hole, and a small mound stays with one end looking out. */
    static final class Mound extends TrackedEffect {
        static final int CLOSED = 14;
        private static final int DROP = 5;
        Mound(Anchor anchor, int ticks) { super(anchor, ticks, 6); }
        @Override public int sampleBudget() { return 40; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double heap = pop(span(age, DROP + 3, CLOSED)) * (1 - in(closing)), fall = in(span(age, 0, DROP + 4));
            if (heap > .03) for (int i = 0; i < 4; i++) {
                double a = i * 1.7 + .4, r = i == 0 ? 0 : .27;
                c.model(i, i % 2 == 0 ? EARTH : ROOTS, VfxMath.polar(r, a, .05 * heap), new V(.36 - .04 * i, .2 * heap, .32), Quat.axis(V.UP, a).mul(Quat.axis(LEFT, .2)));
            }
            double lean = .5 + .9 * (1 - fall), sink = 1.25 * (1 - fall) - .4 * in(closing);
            if (closing < .8) bone(c, 4, new V(0, .16 + sink, .02), new V(.25, Math.sin(lean), .6 * Math.cos(lean) + .001), LEFT, .5, .1);
            debris(c, 10, EARTH, 8, new V(0, .1, -.1), .1, .34, age, .2 * (1 - span(age, 11, 17)) + .004);
            if (age == 0 || age == 4) c.sound(Layer.BODY, "block.rooted_dirt.break", .8f, .8f + age * .05f);
            if (age == DROP + 4) { c.sound(Layer.IMPACT, "block.bone_block.place", .8f, 1.2f); circle(c, Layer.BODY, Paint.textured(ParticleKind.BLOCK, "coarse_dirt"), new V(0, .15, 0), V.UP, .4, 10, 0); }
        }
    }
    /** The ground bites. Two jaws of bone lie open for a moment, clap together around the legs and hold on, wherever these go. */
    static final class Jaws extends TrackedEffect {
        static final int SNAP = 3;
        private static final int GONE = 9;
        private final double wide; private final V[] arc = new V[5];
        /** @param width of the body that is bitten */
        Jaws(Anchor anchor, int hold, double width) {
            super(anchor, SNAP + hold + GONE, GONE); wide = .34 + Math.min(1.2, width / 2);
            for (int i = 0; i < 5; i++) arc[i] = at(Math.PI * i / 4);
        }
        private V at(double a) { return new V(Math.cos(a) * wide, Math.sin(a) * wide * 1.15, 0); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grown = out(span(age, 0, 2)) * (1 - in(closing));
            if (grown < .04) return;
            double chew = age > SNAP ? .1 * Math.max(0, Math.sin((age - SNAP) * .8)) : 0, open = 1.4 - 1.85 * in(span(age, 0, SNAP)) + chew;
            for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 0 : 9; Quat jaw = Quat.axis(LEFT, s * open); V hinge = new V(0, -.05, s * wide * .72);
                for (int i = 0; i < 4; i++) c.beam(k + i, i == 1 || i == 2 ? MUZZLE : BONE, hinge.add(jaw.rotate(arc[i].mul(grown))), hinge.add(jaw.rotate(arc[i + 1].mul(grown))), .17 * grown);
                for (int i = 0; i < 5; i++) {
                    double a = Math.PI * (i + .5) / 5; V tooth = new V(-Math.cos(a) * .3, -.25, -s).unit();
                    column(c, k + 4 + i, BONE, hinge.add(jaw.rotate(at(a).mul(grown))), jaw.rotate(tooth), (i == 1 || i == 3 ? .46 : .27) * grown, .11, .78);
                }
            }
            debris(c, 20, EARTH, 8, new V(0, .1, 0), .15, .3, age - SNAP, age < SNAP ? .001 : .24 * (1 - span(age, 10, 18)) + .004);
            if (age == 0) c.sound(Layer.WARNING, "block.rooted_dirt.break", 1f, .6f);
            if (age == SNAP) {
                circle(c, Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "bone_block"), new V(0, .5, 0), V.UP, wide * .8, 14, 0); burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, .7, 0), 14, .35);
                c.sound(Layer.IMPACT, "entity.evoker_fangs.attack", 1f, 1.1f); c.sound(Layer.IMPACT, "block.bone_block.break", 1f, .6f); c.sound(Layer.BODY, "entity.wolf.growl", .7f, .7f);
            }
        }
    }
    /** Found again: it jumps out of the ground, turns over once and is gone with a crunch. */
    static final class Treat implements Effect {
        private static final int CRUNCH = 13;
        @Override public int duration() { return 22; }
        @Override public void frame(int age, Canvas c) {
            double t = span(age, 0, CRUNCH), size = pop(span(age, 0, 4)) * (age < CRUNCH ? 1 : 0);
            if (size > .03) bone(c, 0, new V(0, .1 + 1.05 * swell(t * .62), 0), VfxMath.rotate(LEFT, V.FORWARD, age * .55), V.FORWARD, .62 * size, .13 * size);
            debris(c, 6, EARTH, 6, new V(0, .1, 0), .1, .2, age, .15 * (1 - span(age, 8, 14)) + .004);
            debris(c, 14, BONE, 5, new V(0, 1, 0), .1, .12, age - CRUNCH, age < CRUNCH ? .001 : .1 * (1 - span(age, 17, 22)) + .004);
            if (age == 0) c.sound(Layer.BODY, "block.rooted_dirt.break", .9f, 1.1f);
            if (age == CRUNCH) { for (int i = 0; i < 4; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.HEART), new V(.5 * jitter(c.seed(), i), 1.1 + .4 * noise(c.seed(), i + 9), .3 * jitter(c.seed(), i + 20))); c.sound(Layer.IMPACT, "entity.wolf.ambient", .6f, 1.2f); c.sound(Layer.IMPACT, "block.bone_block.break", .8f, 1.4f); }
        }
    }

    // ---- on all fours

    /** Four legs gallop below the belt, the mane streams behind the neck, and every bound leaves a print in the ground. */
    static final class Gallop extends TrackedEffect {
        private static final int BOUND = 4;
        private record Print(V at, V way, int born, int slot) {}
        private final int most; private final Deque<Print> prints = new ArrayDeque<>(); private V last; private int made;
        /** @param most prints that stay behind the runner at once */
        Gallop(Anchor anchor, int ticks, int most) { super(anchor, ticks, 6); this.most = most; }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V at = anchor.at(), way = anchor.direction() == null ? V.FORWARD : anchor.direction(), step = last == null ? V.ZERO : at.sub(last); last = at;
            double size = pop(span(age, 0, 6)) * (1 - in(closing)), pace = Math.min(1, new V(step.x(), 0, step.z()).length() / .28);
            if (age % BOUND == 0 && pace > .4 && Math.abs(step.y()) < .06) { prints.add(new Print(at.add(VfxMath.rotate(way, V.UP, Math.PI / 2).mul(made % 2 == 0 ? .3 : -.3)), way, age, made % most)); made++; }
            while (!prints.isEmpty() && (prints.size() > most || age - prints.peek().born > BOUND * most - 1)) prints.poll();
            Frame frame = Frame.facing(at, way, 0);
            for (Print print : prints) {
                double fresh = (1 - in(span(age - print.born, 10, BOUND * most))) * (1 - closing);
                if (fresh > .05) paw(c, 30 + print.slot * 4, frame.local(print.at).add(new V(0, .04, 0)), frame.local(print.at.add(print.way)).sub(frame.local(print.at)), .34 * fresh);
            }
            if (size < .03) return;
            for (int leg = 0; leg < 4; leg++) {
                boolean fore = leg < 2; int side = leg % 2 == 0 ? 1 : -1; double beat = age * Math.PI * 2 / 8 + (fore ? 0 : Math.PI) + side * .35, reach = Math.sin(beat) * pace, lift = Math.max(0, Math.cos(beat)) * pace;
                V hip = side(side, .34, .78, fore ? .32 : -.42), foot = side(side, .36, .1 + .28 * lift, (fore ? .42 : -.5) + .5 * reach);
                c.beam(leg * 2, FUR, hip, hip.add(foot.sub(hip).mul(size)), .19 * size); c.model(leg * 2 + 1, BONE, foot.add(new V(0, -.02, .1)), new V(.21, .11, .26).mul(size), Quat.IDENTITY);
            }
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * (i / 7.0) * 1.3 - Math.PI * .15, wave = .09 * Math.sin(age * .7 + i * 1.3);
                V root = new V(Math.cos(a) * .3, 1.32 + Math.sin(a) * .22, -.3); column(c, 8 + i, i % 2 == 0 ? MANE : FUR, root, new V(Math.cos(a) * .55, Math.sin(a) * .5 + .1 + wave, -.55 - .7 * pace), (.52 + .1 * (i % 3)) * size, .2 * size, i);
            }
            V tail = new V(0, .92, -.32); double wag = Math.sin(age * .5) * .35;
            for (int i = 0; i < 3; i++) { V next = tail.add(new V(wag * .3 * (i + 1), .16 - .02 * i + .05 * Math.cos(age * .5), -.3).mul(size)); c.beam(16 + i, i == 2 ? MANE : FUR, tail, next, (i == 2 ? .22 : .13) * size); tail = next; }
            if (age % 2 == 0 && pace > .3) for (int i = 0; i < 2; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "coarse_dirt"), new V(.35 * jitter(c.seed(), age + i), .1, -.6));
            if (age % 8 == 0 && pace > .3) wave(c, Layer.DECORATION, ParticleKind.DUST_PLUME, new V(0, .1, -.5), 3, .05);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.wolf.growl", 1f, .6f); c.sound(Layer.BODY, "entity.goat.long_jump", .8f, .8f); }
            else if (age % 8 == 0 && pace > .3) c.sound(Layer.DECORATION, "entity.horse.gallop", .3f, 1.5f);
        }
    }
    /** 4 slots. A pad and three toes, pressed into the ground. */
    private static void paw(Canvas c, int slot, V at, V way, double size) {
        double turn = Math.atan2(way.x(), way.z());
        mark(c, slot, PRINT, at, size, turn);
        for (int i = 0; i < 3; i++) mark(c, slot + 1 + i, PRINT, at.add(VfxMath.polar(size * .95, turn + (i - 1) * .62, 0)), size * .42, turn + (i - 1) * .62);
    }
    /** Three furrows along the flank of somebody who was in the way. Shown at his feet, facing where the runner goes. */
    static final class Rake implements Effect {
        private static final Look WOUND = Look.block("red_stained_glass");
        private final int side;
        /** @param left whether he was on the left of the runner, who then tears at his right */
        Rake(boolean left) { side = left ? -1 : 1; }
        @Override public int duration() { return 13; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 3; i++) {
                double run = out(span(age, 0, 3 + i)), thin = 1 - in(span(age, 5 + i, 12)); V from = side(side, .46, .75 + i * .24, -.85), way = new V(side * .1, .22, 1.7);
                if (run < .05 || thin < .04) continue;
                for (int k = 0; k < 3; k++) {
                    double a = run * k / 3, b = run * (k + 1) / 3, w = (k == 1 ? .1 : .06) * thin; V bow = side(side, .22, 0, 0);
                    V p = from.add(way.mul(a)).add(bow.mul(Math.sin(Math.PI * a))), q = from.add(way.mul(b)).add(bow.mul(Math.sin(Math.PI * b)));
                    c.beam(i * 6 + k, BONE, p, q, w); c.beam(i * 6 + 3 + k, WOUND, p, q, w * 2.4);
                }
            }
            debris(c, 20, MANE, 4, side(side, .4, 1.1, 0), .1, .12, age, .12 * (1 - span(age, 6, 12)) + .004);
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.CRIT, side(side, .4, 1.1, 0), 9, .3); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .9f, 1.3f); c.sound(Layer.IMPACT, "entity.cat.hiss", .35f, .7f); }
        }
    }
    /** Both fore paws up beside the leaper, then down with all claws. */
    static final class Dive extends TrackedEffect {
        Dive(Anchor anchor, int ticks) { super(anchor, ticks, 4); }
        @Override public int sampleBudget() { return 30; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 0, 3)) * (1 - closing), raise = out(span(age, 0, 5)), strike = in(span(age, 7, 12));
            if (size < .03) return;
            for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 0 : 4; Quat turn = Quat.axis(LEFT, -.7 * raise + 1.5 * strike); V paw = side(s, .86, .7 + .62 * raise - .75 * strike, .25 + .5 * strike + .2 * raise);
                c.model(k, FUR, paw, new V(.32, .32, .66).mul(size), turn);
                for (int i = 0; i < 3; i++) column(c, k + 1 + i, BONE, paw.add(turn.rotate(new V((i - 1) * .11, .02, .3))), turn.rotate(new V((i - 1) * .1, -.35, 1)), .4 * size, .07, 0);
            }
            for (int i = 0; i < 6; i++) { double a = Math.PI * i / 5; column(c, 8 + i, i % 2 == 0 ? MANE : FUR, new V(Math.cos(a) * .3, 1.3 + Math.sin(a) * .22, -.32), new V(Math.cos(a) * .5, Math.sin(a) * .5 + .15, -1.1), .62 * size, .2 * size, i); }
            if (age == 0) { wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 12, .16); c.sound(Layer.IMPACT, "entity.ravager.attack", .7f, 1.4f); c.sound(Layer.BODY, "entity.goat.long_jump", 1f, .8f); }
        }
    }
    /** All four feet braced: furrows in the ground, a bank of earth before them, dust. Local +z is where the runner was going. */
    static final class Skid implements Effect {
        @Override public int duration() { return 30; }
        @Override public void frame(int age, Canvas c) {
            double run = out(span(age, 0, 7)), gone = in(span(age, 20, 30));
            for (int i = 0; i < 4; i++) {
                double x = (i < 2 ? -1 : 1) * (i % 2 == 0 ? .3 : .44), long_ = (1.9 - .35 * (i % 2)) * run;
                c.model(i, Look.sheet(0xC0301F12), new V(x, .035 + .004 * i, -.7 + long_ / 2), new V(.11 * (1 - gone) + .01, long_ + .02, 1), Quat.look(V.UP, V.FORWARD));
                double heap = pop(span(age, 2, 8)) * (1 - gone);
                if (heap > .03) c.model(4 + i, i % 2 == 0 ? EARTH : ROOTS, new V(x * 1.05, .06, -.62 + long_), new V(.26, .22, .22).mul(heap), Quat.axis(V.UP, i).mul(Quat.axis(LEFT, .6)));
            }
            debris(c, 10, EARTH, 6, new V(0, .1, .9), .11, .18, age, .14 * (1 - span(age, 8, 15)) + .004);
            if (age < 6) for (int i = 0; i < 5; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, new V(jitter(c.seed(), age * 5 + i), .5, 1), .08), new V(.5 * jitter(c.seed(), age + i), .1, -.4 + run));
            if (age == 0) { c.sound(Layer.IMPACT, "block.gravel.break", 1f, .6f); c.sound(Layer.BODY, "entity.horse.land", .8f, .9f); }
        }
    }
}
