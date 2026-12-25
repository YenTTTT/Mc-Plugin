package com.customrpg.talents.series.beast;

import com.customrpg.talents.series.beast.BeastSeries.Shape;
import com.customrpg.talents.series.beast.Beasts.*;
import com.customrpg.talents.series.beast.Beasts.Pose;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.beast.Beasts.*;
import static com.customrpg.talents.series.beast.BeastVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * 獸王降臨: the king itself is a real wolf, and stays one to look at. These effects give it what a wolf of that size
 * lacks: ground that trembles before it comes, a mane that shows whose form it fights with, blows, a voice, and a way out.
 * Sizes are those of a wolf in the game, so size 1 stands for an ordinary one.
 */
final class KingVfx {
    private KingVfx() {}
    /** Ticks until the king breaks out of the thicket, and until its paws come down after that. */
    static final int BURST = 24, LANDS = 11;
    /** How long it howls before the thicket takes it back. */
    static final int HOWL = 34;
    private static final Look TALL = Look.block("large_fern[half=upper]"), SHADE = Look.block("black_concrete");

    // ---- the way in and out

    /** 14 slots. Ferns as high as a house around leafy hearts. Shut is 1 while it hides somebody and 0 when it lies flat; nervous shakes it. */
    private static void thicket(Canvas c, int slot, double size, double grown, double shut, double nervous, double sunk, double time) {
        for (int k = 0; k < 9; k++) {
            boolean inner = k >= 6;
            double a = k * Math.PI * 2 / 6 + (inner ? .5 : 0) + .4 * jitter(c.seed(), k), high = (inner ? 1.3 : .85 + .3 * noise(c.seed(), k + 20)) * size * grown * (1 - sunk);
            if (high < .05) continue;
            Quat turn = Quat.axis(VfxMath.polar(1, a + Math.PI / 2, 0), .1 + 1.15 * (1 - shut) + nervous * Math.sin(time * 2.3 + k * 1.7)).mul(Quat.axis(V.UP, k * 1.1));
            V foot = VfxMath.polar((inner ? .16 : .36 + .1 * (1 - shut)) * size, a, -.6 * sunk);
            c.model(slot + k, k % 3 == 0 ? BUSH : k % 3 == 1 ? FERN : TALL, foot.add(turn.rotate(new V(0, high / 2, 0))), high, turn);
        }
        for (int k = 0; k < 5; k++) {
            double a = k * Math.PI * 2 / 5 + .7, open = 1 - shut, big = (.34 + .08 * noise(c.seed(), k + 30)) * size * grown * (1 - .55 * open) * (1 - sunk);
            if (big > .05) c.model(slot + 9 + k, k % 2 == 0 ? LEAVES : MOSS, VfxMath.polar((.2 + .42 * open) * size, a, (.12 + (1 - open) * .16 * (k % 3)) * size - sunk).add(scatter(c.seed() + (long) time, k).mul(nervous * .5)), big, Quat.axis(scatter(c.seed(), k), k + nervous * Math.sin(time * 2 + k)));
        }
    }
    private static void leaves(Canvas c, V at, int count, double wide) {
        for (int k = 0; k < count; k++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, k % 3 == 0 ? "azalea_leaves" : "jungle_leaves"), at.add(scatter(c.seed() + count, k).mul(wide)));
    }

    /** Something heavy walks up from far behind the grass. The grass grows, trembles, opens two eyes, and is thrown apart. */
    static final class Coming implements Effect {
        private static final int PRINTS = 4;
        private final double size;
        Coming(double size) { this.size = size; }
        @Override public int duration() { return BURST + 26; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < PRINTS; i++) {
                double t = age - i * 5, z = -9.5 + i * 2.4;
                if (t < 0) continue;
                V at = new V((i % 2 == 0 ? 1 : -1) * .3 * size, .05, z);
                step(c, i * 4, at, 0, .62 * size, i % 2 == 0 ? IVORY : SPIRIT, pop(span(t, 0, 3)) * (1 - in(span(t, 9, 15))));
                if (t < 1) {
                    c.soundAt(Layer.WARNING, at, "entity.ravager.step", Math.min(1, .55f + .15f * i), .5f + .04f * i); c.soundAt(Layer.BODY, new V(0, 0, 0), "block.azalea_leaves.hit", .5f, .6f);
                    for (int k = 0; k < 6; k++) c.point(Layer.BODY, dirt(), at.add(VfxMath.polar(.5, k, .1)));
                }
            }
            // The whole ground hops with every step.
            double beat = age % 5, hop = age < BURST ? swell(beat / 5) * span(age, 0, BURST) : 0;
            for (int i = 0; i < 6; i++) {
                double small = (.16 + .14 * noise(c.seed(), i + 50)) * out(span(age, 0, 3)) * (1 - span(age, BURST, BURST + 3));
                if (small > .02) c.model(32 + i, i % 2 == 0 ? DIRT : DARK, VfxMath.polar(1.9 + 1.2 * noise(c.seed(), i + 60), i * 1.05, small / 2 + .55 * hop * (.6 + .4 * noise(c.seed(), i))), small, Quat.axis(scatter(c.seed(), i), hop * 1.4 + i));
            }
            double u = age - BURST;
            thicket(c, 16, size, pop(span(age, 2, 12)), 1 - out(span(u, 0, 5)), u < 0 ? .015 + .11 * in(span(age, 8, BURST)) + .05 * hop : .05 * (1 - span(u, 3, 10)), in(span(u, 14, 25)), age);
            double lid = out(span(age, 11, 14)) * (1 - swell(span(age, 16, 19))) * (1 - span(u, -1, 0));
            for (int k = -1; k <= 1 && lid > .05; k += 2) c.model(30 + (k + 1) / 2, GLOW, new V(k * .13 * size, .6 * size, .56 * size), new V(.15 * size, .075 * size * lid, .06), Quat.axis(V.FORWARD, k * .35));
            if (age == 0) { c.sound(Layer.IMPACT, "item.goat_horn.sound.5", .9f, .7f); c.sound(Layer.BODY, "entity.wolf_big.whine", .8f, .5f); }
            if (age == 12) c.sound(Layer.WARNING, "entity.wolf_big.growl", 1f, .5f);
            if (age > 5 && age < BURST && age % 3 == 0) { c.sound(Layer.DECORATION, "block.azalea_leaves.hit", .5f, .7f); leaves(c, new V(0, .5 * size, 0), 3, .3 * size); }
            if (u == 0) {
                c.sound(Layer.IMPACT, "block.azalea_leaves.break", 1f, .5f); c.sound(Layer.IMPACT, "entity.wolf_angry.growl", 1f, .55f); c.sound(Layer.IMPACT, "entity.ravager.attack", .7f, .7f);
                leaves(c, new V(0, .5 * size, 0), 26, .5 * size);
            }
        }
    }

    /** Its work is done: it howls once more, the grass grows up around it, and falls together over nothing but a print. */
    static final class Leaving implements Effect {
        private static final int GROWS = 16;
        private final double size;
        Leaving(double size) { this.size = size; }
        @Override public int duration() { return HOWL + 30; }
        @Override public void frame(int age, Canvas c) {
            int u = age - HOWL;
            howl(c, 14, new V(0, .75 * size, .55 * size), new V(0, .8, .6), age - 3, 1.35);
            double grown = pop(span(age, GROWS, HOWL - 3));
            if (grown > .02) thicket(c, 0, size, grown, 1 - out(span(u, 1, 8)), .05 * span(age, GROWS, HOWL), in(span(u, 8, 18)), age);
            if (u >= 1) track(c, 30, new V(0, .04, 0), 0, .8 * size, u < 5 ? IVORY : SPIRIT, pop(span(u, 1, 6)) * (1 - in(span(u, 19, 29))));
            if (age == 2) { c.sound(Layer.IMPACT, "entity.wolf_big.whine", 1f, .5f); c.sound(Layer.BODY, "entity.wolf.whine", .8f, .55f); }
            if (age == GROWS) c.sound(Layer.BODY, "block.azalea_leaves.place", .9f, .55f);
            if (u == 0) { c.sound(Layer.IMPACT, "block.azalea_leaves.break", .9f, .6f); leaves(c, new V(0, .5 * size, 0), 18, .4 * size); }
            if (u > 0 && u < 18 && u % 3 == 0) c.point(Layer.BODY, Paint.dust(PALE, 1.3f), VfxMath.polar(.5 * size, u, .1 * u));
        }
    }
    /** 12 slots. Three arcs of a cry, one after another. */
    private static void howl(Canvas c, int slot, V mouth, V way, double age, double size) {
        for (int r = 0; r < 3; r++) {
            double t = age - r * 6, q = span(t, 0, 13);
            if (t >= 0 && q < 1) crescent(c, slot + r * 4, r == 1 ? IVORY : SPIRIT, mouth, new V(1, 0, 0), way, (.4 + 1.8 * out(q)) * size, 100, 4, .3 * size * (1 - in(q)));
        }
    }

    /** It fell before its time. Its spirit stands up over the body and calls the pack; eyes open all around. */
    static final class Fallen implements Effect {
        static final int CRY = 9;
        private final double size;
        Fallen(double size) { this.size = size; }
        @Override public int duration() { return 40; }
        @Override public int modelBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            double rise = pop(span(age, 0, CRY)), gone = in(span(age, 27, 38)), open = smooth(span(age, 5, CRY + 1)) * (1 - smooth(span(age, 24, 30)));
            double big = 1.5 * size * (.25 + .75 * rise) * (1 - gone);
            Joint head = new Joint(c, 0, new V(0, (.35 + .75 * rise + .45 * gone) * size, -.25 * size), Quat.axis(LEFT, .3 - 1.1 * open + .03 * open * Math.sin(age * 2.4)), big);
            if (big > .1) FormVfx.greatWolf(head, 0, open);
            howl(c, 30, head.point(0, .1, .6), new V(0, .85, .5), age - CRY, 1.4);
            double lid = Math.min(out(span(age, CRY + 3, CRY + 7)), 1 - in(span(age, 28, 34)));
            for (int i = 0; i < 6 && lid > .05; i++) {
                double a = i * Math.PI / 3 + .3;
                V side = VfxMath.polar(.2, a + Math.PI / 2, 0), face = VfxMath.polar(2.1 * size, a, .7 + .4 * noise(c.seed(), i));
                for (int k = -1; k <= 1; k += 2) c.model(42 + i * 2 + (k + 1) / 2, RED, face.add(side.mul(k)), new V(.24, .11 * lid, .05), Quat.axis(V.UP, a).mul(Quat.axis(V.FORWARD, -k * .35)));
            }
            if (age % 2 == 0 && age > 24) for (int k = 0; k < 4; k++) c.point(Layer.BODY, Paint.dust(PALE, 1.5f), head.at().add(scatter(c.seed() + age, k).mul(.5 * size)));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.wolf_big.death", 1f, .5f); c.sound(Layer.IMPACT, "entity.ravager.stunned", .8f, .7f); }
            if (age == CRY) { c.sound(Layer.WARNING, "entity.wolf_big.whine", 1f, .45f); c.sound(Layer.BODY, "entity.wolf_angry.growl", 1f, .7f); }
        }
    }

    // ---- what it wears

    /**
     * Quills along the neck, never over its face or its flanks. They change with the form of the player: bone for none, long
     * and swept for the wolf, shaggy slabs for the bear, flames and three tails for the fox. They bristle with every blow.
     */
    static final class Mane extends TrackedEffect {
        private static final int QUILLS = 7, STEPS = 2, STEP = 16;
        private record Step(V at, double angle, int born) {}
        private final double size;
        private final Deque<Step> steps = new ArrayDeque<>();
        private final V[] trail = new V[7];
        private Shape shape; private boolean struck, hurt, turned, flying;
        private int blow = -20, changed, cried = -20; private double walked, stride; private V last;
        Mane(Anchor king, double size, int ticks) { super(king, ticks, 8); this.size = size; }
        @Override public int sampleBudget() { return 60; }
        /** Null for a player in no form. */
        void wear(Shape shape) { if (this.shape != shape) { this.shape = shape; turned = true; } }
        void strike() { struck = true; }
        void hurt() { hurt = true; }
        void fly(boolean on) { flying = on; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (struck) { struck = false; blow = age; }
            if (turned) { turned = false; changed = age; voice(c); }
            if (hurt) { hurt = false; if (age - cried > 12) { cried = age; c.sound(Layer.BODY, "entity.wolf_big.hurt", .7f, .55f); } }
            walk(c, age);
            double grown = pop(span(age, changed, changed + 8)) * (1 - in(closing)), flare = Math.max(swell(span(age, blow - 1, blow + 9)), flying ? .15 : 0);
            Joint neck = new Joint(c, 0, V.ZERO, Quat.IDENTITY, size);
            if (grown > .03) {
                quills(neck, age, grown, flare);
                if (shape == Shape.FOX) foxTails(neck.to(0, .74, -.6), 11, age * .25 + stride, .62 * grown, .6 + .3 * flare);
                if (shape == Shape.BEAR) for (int side = -1; side <= 1; side += 2) neck.box(11 + (side + 1) / 2, FUR, side * .235, .74, .1, .2 * grown, .24 * grown, .44 * grown, Quat.axis(V.FORWARD, -side * .5));
            }
            trail(c, age, closing);
            int i = 0;
            for (Step step : steps) {
                double t = age - step.born;
                step(c, 24 + i++ * 4, here(step.at).add(new V(0, .04, 0)), step.angle - heading(), .4 * size, shape == Shape.FOX ? GLOW : shape == null ? IVORY : SPIRIT, pop(span(t, 0, 3)) * (1 - in(span(t, 8, STEP))) * (1 - closing));
            }
            if (closing > 0) return;
            V mouth = neck.point(0, .56, .8);
            if (age % 34 < 3) for (int k = 0; k < 2; k++) c.point(Layer.BODY, Paint.moving(shape == Shape.FOX ? ParticleKind.COPPER_FLAME : ParticleKind.WHITE_SMOKE, new V(.25 * jitter(age, k), -.12, 1), .07), mouth);
            if (age % 34 == 0) c.sound(Layer.BODY, "entity.wolf_big.pant", .5f, .55f);
            if (age % 70 == 50) c.sound(Layer.BODY, "entity.wolf_big.growl", .5f, .5f);
        }
        private void voice(Canvas c) {
            if (shape == null) return;
            c.sound(Layer.BODY, shape == Shape.WOLF ? "entity.wolf_angry.growl" : shape == Shape.BEAR ? "entity.polar_bear.warning" : "entity.fox.screech", .7f, .6f);
        }
        private void quills(Joint neck, int age, double grown, double flare) {
            for (int i = 0; i < QUILLS; i++) {
                double u = (i - (QUILLS - 1) / 2.0) / ((QUILLS - 1) / 2.0), a = u * 1.75, sway = .06 * Math.sin(age * .17 + i * 1.3);
                V root = new V(Math.sin(a) * .23, .6 + .19 * Math.cos(a), .18 + .07 * (i % 2)), way = new V(Math.sin(a) + sway, .9 * Math.cos(a) + .1, -1.05 + .95 * flare).unit();
                double long_ = (1 - .25 * Math.abs(u)) * grown;
                if (shape == null) neck.limb(i, i % 2 == 0 ? IVORY : HIDE, root, way, .3 * long_, .062, .062, Math.PI / 4);
                else if (shape == Shape.WOLF) neck.limb(i, i % 2 == 0 ? SPIRIT : IVORY, root, way, .46 * long_, .05, .05, Math.PI / 4);
                else if (shape == Shape.BEAR) neck.limb(i, i % 2 == 0 ? MANE : FUR, root, way, .3 * long_, .19, .11);
                else neck.limb(i, i % 2 == 0 ? RUST : GLOW, root, way, (.32 + .07 * Math.sin(age * .8 + i * 2)) * long_, .09, .09, Math.PI / 4);
            }
            // A ridge of fangs down its back.
            for (int i = 0; i < 4; i++) neck.limb(QUILLS + i, i % 2 == 0 ? IVORY : shape == Shape.FOX ? GLOW : SPIRIT, new V(0, .79, .0 - .16 * i), new V(0, 1, -.75 + .5 * flare), (.17 - .02 * i) * grown, .055, .055, Math.PI / 4);
        }
        private double heading() { V way = anchor.direction(); return way == null ? 0 : Math.atan2(way.x(), way.z()); }
        /** A place the king passed, seen from where it is now. */
        private V here(V passed) { return VfxMath.rotate(passed.sub(anchor.at()), V.UP, -heading()); }
        private void walk(Canvas c, int age) {
            V at = anchor.at(), moved = last == null ? V.ZERO : at.sub(last);
            last = at;
            System.arraycopy(trail, 0, trail, 1, trail.length - 1); trail[0] = at;
            double way = Math.hypot(moved.x(), moved.z());
            walked += way; stride += way;
            steps.removeIf(step -> age - step.born > STEP);
            if (flying || walked < 1.7 || way < .04 || Math.abs(moved.y()) > .12) return;
            walked = 0;
            if (steps.size() >= STEPS) steps.removeFirst();
            double angle = Math.atan2(moved.x(), moved.z());
            steps.add(new Step(at.add(VfxMath.polar((age & 1) == 0 ? .4 : -.4, angle + Math.PI / 2, 0)), angle, age));
            c.sound(Layer.DECORATION, "entity.ravager.step", .35f, .75f);
            for (int k = 0; k < 3; k++) c.point(Layer.DECORATION, dirt(), VfxMath.polar(.4, k * 2, .1));
        }
        /** Three streaks of its coat hang in the air behind a leap. */
        private void trail(Canvas c, int age, double closing) {
            if (!flying || closing > 0) return;
            for (int k = 0; k < 3; k++) {
                V side = new V((k - 1) * .24 * size, (k == 1 ? .85 : .5) * size, -.3 * size);
                for (int s = 0; s < 2; s++) if (trail[(s + 1) * 3] != null) {
                    V a = here(trail[s * 3]).add(side), b = here(trail[(s + 1) * 3]).add(side);
                    if (a.sub(b).length() > .15) c.beam(32 + k * 2 + s, k == 1 ? IVORY : SPIRIT, a, b, (.17 - .07 * s) * (k == 1 ? 1.2 : 1));
                }
            }
        }
    }

    // ---- its blows

    /** No form: two rows of teeth as long as an arm close on the prey, hold on and shake it. */
    static final class Crunch implements Effect {
        static final int SHUT = 4;
        private final double size;
        /** Size is about the width of the mouth in blocks. */
        Crunch(double size) { this.size = size; }
        @Override public int duration() { return SHUT + 13; }
        @Override public int sampleBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            int t = age - SHUT;
            double grown = out(span(age, -1, 3)) * (1 - in(span(t, 6, 12))), gape = t < 0 ? .3 + .75 * smooth(span(age, -1, 2)) * (1 - in(span(age, 2, SHUT))) : .06, worry = t < 0 ? 0 : .28 * Math.sin(t * 1.5) * (1 - span(t, 0, 9));
            if (grown > .03) for (int jaw = 0; jaw < 2; jaw++) {
                double up = jaw == 0 ? 1 : -1;
                Quat turn = Quat.axis(V.UP, worry).mul(Quat.axis(LEFT, -up * gape));
                V hinge = new V(0, up * .08 * size, -.75 * size);
                for (int i = 0; i < 4; i++) {
                    // Along a bow, the longest teeth in front.
                    double u = (i - 1.5) / 1.5, z = (1.05 - .5 * u * u) * size, x = u * .44 * size;
                    fang(c, jaw * 10 + i * 2, IVORY, hinge.add(turn.rotate(new V(x, up * .1 * size, z))), turn.rotate(new V(-u * .15, -up, .1)), (Math.abs(u) < .5 ? .52 : .38) * size * grown, .15 * size * grown);
                }
                c.model(jaw * 10 + 8, BONE, hinge.add(turn.rotate(new V(0, up * .16 * size, .55 * size))), new V(.62, .14, .95).mul(size * grown), turn);
            }
            if (t >= 0) debris(c, 20, RED, 5, V.ZERO, .13, .24, t, .2 * (1 - span(t, 6, 12)) + .01);
            if (age == 0) c.sound(Layer.WARNING, "entity.wolf_big.growl", .7f, .6f);
            if (t == 0) {
                c.sound(Layer.IMPACT, "entity.evoker_fangs.attack", .8f, .6f); c.sound(Layer.IMPACT, "entity.ravager.attack", .6f, .9f);
                for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.dust(BLOOD, 1.4f), scatter(c.seed(), i).mul(.4 * size));
            }
        }
    }
    /** The bear: a paw swings through everybody in front of the king and leaves its furrows in the air. */
    static final class Swipe implements Effect {
        static final int STRIKE = 7;
        static final double REACH = 4.4, ANGLE = 150;
        private static final int CLAWS = 3, PARTS = 4;
        private final double size;
        Swipe(double size) { this.size = size; }
        @Override public int duration() { return STRIKE + 13; }
        @Override public void frame(int age, Canvas c) {
            double side = c.seed() % 2 == 0 ? 1 : -1, t = age - STRIKE, swing = smooth(span(age, 4, STRIKE + 3)), gone = in(span(t, 5, 10)), rise = out(span(age, -1, 4));
            double a = side * (1.5 - 2.7 * swing), grown = .74 * size * rise * (1 - gone);
            V at = VfxMath.polar(1.12 * size, a, size * (.55 + .4 * rise * (1 - swing) - .12 * swell(swing)));
            // The paw looks along its swing, with its claws ahead.
            Quat turn = Quat.look(new V(-side * Math.cos(a) + .6 * Math.sin(a), -.15, side * Math.sin(a) + .6 * Math.cos(a))).mul(Quat.axis(V.FORWARD, side * (1.2 - .5 * (1 - swing))));
            if (grown > .05) FormVfx.greatPaw(new Joint(c, 0, at, turn, grown), 0, .1 - .5 * (1 - swing), false);
            // An arm of fur ties the paw to the shoulder of the king.
            V shoulder = new V(side * .2 * size, .62 * size, .2 * size), arm = at.sub(shoulder);
            if (grown > .05) for (int i = 0; i < 2; i++) column(c, i == 0 ? 23 : 36, i == 0 ? MANE : FUR, shoulder.add(arm.mul(i * .42)), arm, arm.length() * .56, (.24 + .05 * i) * size * rise * (1 - gone), a);
            double from = span(t, 1, 9), to = span(age, 4, STRIKE + 3);
            for (int k = 0; k < CLAWS && to - from > .04; k++) for (int i = 0; i < PARTS; i++) {
                double u = from + (to - from) * i / PARTS, w = from + (to - from) * (i + 1) / PARTS, r = (1.35 + .06 * k) * size, high = (.36 + .15 * k) * size;
                c.beam(24 + k * PARTS + i, t < 1 ? IVORY : SPIRIT, VfxMath.polar(r, side * (1.5 - 2.7 * u), high + .12 * size * (1 - u)), VfxMath.polar(r, side * (1.5 - 2.7 * w), high + .12 * size * (1 - w)), .16 * Math.sin(Math.PI * (i + .7) / (PARTS + .4)) * (1 - span(t, 3, 10)));
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.polar_bear.warning", .9f, .6f);
            if (age == 5) c.sound(Layer.BODY, "entity.player.attack.sweep", 1f, .5f);
            if (t == 0) {
                c.sound(Layer.IMPACT, "entity.ravager.attack", 1f, .6f); c.sound(Layer.IMPACT, "entity.generic.big_fall", 1f, .6f);
                for (int i = 0; i < 16; i++) c.point(Layer.IMPACT, i % 3 == 0 ? Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, side * (1.2 - i * .16), .2), .2) : dirt(), VfxMath.polar(1.2 * size, side * (1.2 - i * .16), .2));
            }
        }
    }

    /** Where it will come down: the shadow of a paw as wide as the blow grows on the ground, and four fangs close in on it. The shadow follows whom it is after until it can turn no more. */
    static final class Shadow extends TrackedEffect {
        private final double radius; private final int ticks;
        Shadow(Anchor spot, double radius, int ticks) { super(spot, ticks + 5, 4); this.radius = radius; this.ticks = ticks; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double near = span(age, 0, ticks), wide = radius * (.35 + .65 * smooth(near)) * out(span(age, -1, 3)) * (1 - closing);
            if (wide < .05) return;
            track(c, 12, new V(0, .03, 0), 0, 2.1 * wide, SHADE, 1);
            for (int k = 0; k < 4; k++) {
                double a = Math.PI / 4 + k * Math.PI / 2, far = radius * (1.75 - .75 * smooth(near));
                fang(c, k * 2, IVORY, VfxMath.polar(far, a, .07), VfxMath.polar(-1, a, 0), .75 * (1 - closing), .2 * (1 - closing));
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.wolf_angry.growl", .8f, .6f);
        }
    }
    /** All its weight on two paws: two prints break into the ground, and slabs stand up around them. */
    static final class Landing implements Effect {
        private static final int SLABS = 8;
        private final double size, radius; private final boolean first;
        /** The first landing shakes the ground and is followed by a roar. */
        Landing(double size, double radius, boolean first) { this.size = size; this.radius = radius; this.first = first; }
        @Override public int duration() { return first ? 34 : 26; }
        @Override public void frame(int age, Canvas c) {
            double end = duration(), sunk = in(span(age, end - 12, end - 1));
            for (int i = 0; i < SLABS; i++) {
                double a = (i + .3 * jitter(c.seed(), i)) * Math.PI * 2 / SLABS, grown = pop(span(age, -1, 3)) * (1 - sunk), high = (.42 + .3 * noise(c.seed(), i + 10)) * radius * .8;
                V out = VfxMath.polar(1, a, 0), up = out.mul(.9).add(V.UP);
                if (grown > .03) column(c, i, i % 3 == 0 ? DARK : DIRT, out.mul(radius * (.62 + .22 * out(span(age, 0, 4)))).sub(up.unit().mul(.3)), up, high * grown, .3 + .16 * radius * noise(c.seed(), i + 40), a);
            }
            for (int side = 0; side < 2; side++) step(c, 8 + side * 4, new V((side * 2 - 1) * .2 * size, .05, 0), 0, .5 * size, age < 4 ? IVORY : DARK, out(span(age, -1, 2)) * (1 - sunk));
            debris(c, 16, DIRT, first ? 5 : 4, V.ZERO, .1 + .06 * radius, .4, age, .32 * (1 - span(age, 9, 18)) + .01);
            if (first) howl(c, 24, new V(0, .7 * size, .1), new V(0, .35, 1), age - 5, 1.2);
            if (age == 0) {
                if (first) c.shake(14);
                c.sound(Layer.IMPACT, "entity.ravager.step", 1f, .5f); c.sound(Layer.IMPACT, "entity.generic.big_fall", 1f, .5f); c.sound(Layer.IMPACT, "entity.warden.attack_impact", first ? 1f : .7f, .8f); c.sound(Layer.BODY, "block.rooted_dirt.break", 1f, .55f);
                wave(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .15, 0), first ? 22 : 14, .1 * radius);
                for (int i = 0; i < 18; i++) c.point(Layer.IMPACT, dirt(), VfxMath.polar(radius * noise(c.seed(), i), i * .9, .2));
            }
            if (first && age == 5) { c.sound(Layer.WARNING, "entity.ravager.roar", 1f, .7f); c.sound(Layer.WARNING, "entity.wolf_angry.growl", 1f, .5f); }
        }
    }

    /** In a demonstration there is no real animal, so a carved one plays its part. The value of the anchor opens its jaws. */
    static final class Likeness extends TrackedEffect {
        private final double size; private double stride; private V last; private boolean flying;
        Likeness(Anchor anchor, double size, int ticks) { super(anchor, ticks, 2); this.size = size * .81; }
        void fly(boolean on) { flying = on; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V moved = last == null ? V.ZERO : anchor.at().sub(last);
            last = anchor.at();
            double way = Math.hypot(moved.x(), moved.z());
            stride += way * 1.3;
            Pose pose = flying ? Pose.leap(Math.clamp(moved.y() * 1.2, -.5, .5), anchor.value) : new Pose(stride, way > .03 ? .6 : 0, 0, .7 * Math.max(0, anchor.value - .5), anchor.value, 0);
            wolf(c, 0, V.ZERO, Quat.IDENTITY, size * (1 - closing), pose, WOLF_LEAPING, null);
        }
    }
}
