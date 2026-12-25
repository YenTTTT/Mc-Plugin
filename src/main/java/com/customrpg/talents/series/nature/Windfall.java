package com.customrpg.talents.series.nature;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.nature.NatureVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What two of the old skills leave behind for those who learn more: fruit in the rain, and a vine that comes back. */
final class Windfall {
    private Windfall() {}

    /** The cherries of one rain. Each has an anchor of its own; its phase is 1 when somebody ate them. */
    static final class Cherries implements Effect {
        static final int FALL = 9;
        private static final int TAIL = 7;
        private static final Look SKIN = Look.block("red_concrete"), SHINE = Look.block("red_concrete_powder");
        private static final class Pair { final V from, at; final Anchor anchor; int born = -1, shut = -1; Pair(V from, V at, Anchor anchor) { this.from = from; this.at = at; this.anchor = anchor; } }
        private final List<Pair> pairs = new ArrayList<>(); private final int duration;
        Cherries(int duration) { this.duration = duration; }
        /** From the flower that bore them to where they will lie, both local. */
        void add(V from, V at, Anchor anchor) { pairs.add(new Pair(from, at, anchor)); }
        @Override public int duration() { return duration; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < pairs.size(); i++) {
                Pair pair = pairs.get(i);
                if (pair.born < 0) pair.born = age;
                if (pair.shut < 0 && (pair.anchor.ended() || age >= duration - TAIL)) pair.shut = age;
                double closing = pair.shut < 0 ? 0 : (age - pair.shut + 1) / (double) TAIL;
                if (closing <= 1) draw(c.child(i, pair.at, null), pair.from.sub(pair.at), pair.anchor.phase == 1, age - pair.born, closing);
            }
        }
        /** 5 slots. */
        private static void draw(Canvas c, V from, boolean eaten, int age, double closing) {
            double u = span(age, 0, FALL), size = .3 * pop(span(age, 0, 5)) * (1 - in(closing)), hop = .3 * swell(span(age, FALL, FALL + 6)) + (eaten ? 1.1 * closing : 0);
            if (size < .02) return;
            V at = from.mul(1 - u).add(new V(0, .9 * u * (1 - u) + size * .55 + hop, 0)), knot = at.add(new V(0, size * 1.9, 0));
            double turn = age * .06;
            for (int i = 0; i < 2; i++) {
                V ball = at.add(VfxMath.polar(size * .66, turn + i * Math.PI, i * size * .2));
                c.model(i * 2, i == 0 ? SKIN : SHINE, ball, size, Quat.axis(new V(1, 1, 0), .9 + turn));
                c.beam(i * 2 + 1, STEM, ball.add(new V(0, size * .4, 0)), knot, .05);
            }
            petal(c, 4, LEAF, knot, turn + 1, 1.15, size * 1.7);
            if (age == 0) c.sound(Layer.BODY, "block.cave_vines.pick_berries", .8f, .8f);
            if (age == FALL) c.soundAt(Layer.IMPACT, V.ZERO, "block.spore_blossom.fall", .7f, 1.2f);
            if (age > FALL && age % 16 == 0 && closing == 0) circle(c, Layer.OUTLINE, Paint.dust(0xFF6A6A, .8f), new V(0, .1, 0), V.UP, .6, 8, age);
            if (eaten && closing < .2) { burst(c, Layer.IMPACT, ParticleKind.HEART, at, 3, .1); c.soundAt(Layer.IMPACT, V.ZERO, "block.sweet_berry_bush.pick_berries", 1f, 1.3f); c.soundAt(Layer.BODY, V.ZERO, "entity.generic.eat", .6f, 1.2f); }
        }
    }

    /** Petals of a flower that was cut open sail down to one spot and sink in: there the next one comes up. */
    static final class Petalfall implements Effect {
        static final int SINK = 16;
        private static final int PETALS = 7;
        @Override public int duration() { return SINK + 8; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < PETALS; i++) {
                double u = span(age, i * .7, SINK - 3 + i * .5), a = i * 2.4 + age * .16, sway = Math.sin(age * .5 + i * 1.9), left = 1 - in(span(age, SINK, SINK + 8));
                V at = VfxMath.polar((1.7 - .3 * noise(c.seed(), i)) * swell(.25 + .75 * u) * (1 - .4 * u) + .12, a, .1 + .02 * i + 2.1 * (1 - smooth(u)));
                leaf(c, i, i % 3 == 0 ? WHITE : BLOOM[3], at, VfxMath.polar(1, a + 1.5, .3 * sway * (1 - u)), new V(sway * .7 * (1 - u), 1, .3 * (1 - u)), .5 * left);
                if (age % 3 == i % 3 && u < 1) c.point(Layer.DECORATION, Paint.of(ParticleKind.CHERRY), at);
            }
            if (age == 0) c.sound(Layer.BODY, "block.cherry_leaves.fall", 1f, 1.1f);
            if (age == SINK) { c.sound(Layer.IMPACT, "block.pink_petals.place", 1f, .8f); circle(c, Layer.OUTLINE, Paint.dust(FRESH, 1f), new V(0, .1, 0), V.UP, .5, 8, 0); }
        }
    }

    /** The thorny vine goes taut and winds back into the ground before its gardener, with everybody still hanging in it. */
    static final class Reel implements Effect {
        static final int PULL = 9;
        private static final int LINKS = 5;
        private final List<V> caught; private final double height;
        Reel(List<V> caught, double height) { this.caught = new ArrayList<>(caught); this.height = Math.min(2.4, height); }
        void place(int index, V local) { caught.set(index, local); }
        @Override public int duration() { return PULL + 13; }
        @Override public double extent() { return 24; }
        @Override public int modelBudget() { return 54; }
        @Override public void frame(int age, Canvas c) {
            double left = 1 - in(span(age, PULL + 2, PULL + 13)), tight = out(span(age, 0, 3));
            V root = new V(0, .05, 1.1);
            for (int i = 0; i < 4; i++) c.model(i, i % 2 == 0 ? MOSS : DIRT, root.add(VfxMath.polar(.34, i * 1.57 + .4, .05)), (.36 + .05 * Math.sin(age * 1.7 + i)) * left + .01, Quat.axis(new V(1, .3, i), age * .35 + i));
            for (int k = 0; k < caught.size(); k++) {
                V end = caught.get(k).add(new V(0, height * .42, 0)), last = root;
                int slot = 4 + k * 16;
                for (int i = 1; i <= LINKS; i++) {
                    double u = i / (double) LINKS, hum = .12 * Math.sin(age * 2.1 + i * 2) * (1 - tight * .4);
                    V next = root.lerp(end, u).add(new V(hum, -.5 * (1 - tight) * swell(u) + .25 * swell(u), 0));
                    c.beam(slot + i, MOSS, last, next, (.3 - .02 * i) * left + .005);
                    V way = next.sub(last).unit(), out = VfxMath.rotate(V.UP, way, i % 2 == 0 ? .8 : -.8);
                    if (left > .1) column(c, slot + LINKS + i, LEAF, last.lerp(next, .5).add(out.mul(.1)), out.add(way.mul(.6)), .42 * left, .12, .78);
                    last = next;
                }
                V feet = caught.get(k), from = feet.add(VfxMath.polar(.62, k + age * .5, height * .2));
                for (int i = 1; i <= 5; i++) {
                    V next = feet.add(VfxMath.polar(.62, k + age * .5 + i * 1.3, height * (.2 + .1 * i)));
                    c.beam(slot + LINKS * 2 + i, i % 2 == 0 ? MOSS : DEEP, from, next, .16 * left + .005);
                    from = next;
                }
                if (age < PULL) for (int i = 0; i < 4; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "rooted_dirt" : "moss_block"), feet.add(VfxMath.polar(.4, i * 1.6 + age, .1)));
                if (age == PULL) { for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), end.add(scatter(c.seed(), i).mul(.5))); c.soundAt(Layer.IMPACT, end, "block.sweet_berry_bush.break", 1f, .7f); }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "item.lead.tied", 1f, .7f); c.sound(Layer.IMPACT, "block.vine.break", 1f, .6f); }
            if (age % 3 == 1 && age < PULL) c.sound(Layer.BODY, "block.vine.step", 1f, .7f + age * .06f);
        }
    }
}
