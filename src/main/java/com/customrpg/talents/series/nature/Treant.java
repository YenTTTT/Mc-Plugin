package com.customrpg.talents.series.nature;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.nature.NatureVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * A plant that has got up: a stooping trunk with a face, arms down to the ground, roots for feet. Its stage gives it size
 * and head: two leaves, a green mop with yellow buds, a crown in blossom.
 */
final class Treant extends TrackedEffect {
    /** Ticks to climb out of the ground, from one blow to the next, until the fists land, and until it stands straight again. */
    static final int RISE = 14, EVERY = 40, BLOW = 12, SWING = 28;
    static final double[] SIZE = {0, .62, .9, 1.25};
    /** How far in front of it the fists land, at size 1. */
    static final double FIST = 1.35;
    private static final int TAIL = 14;
    private static final double STRIDE = .8;
    private static final Look BARK = Look.block("oak_log[axis=y]"), PALE = Look.block("stripped_oak_log[axis=y]"), ROOT = Look.block("spruce_log[axis=y]"), EYE = Look.block("ochre_froglight"), DARK = Look.block("black_concrete"), PALE_ROSE = Look.block("pink_concrete_powder");
    private static final Look[] GREEN = {Look.block("azalea_leaves"), Look.block("oak_leaves"), Look.block("moss_block")}, ROSE = {Look.block("cherry_leaves"), Look.block("flowering_azalea_leaves"), Look.block("pink_concrete_powder")};

    /** What the series tells about it. */
    static final class Body {
        final Anchor anchor; final int stage; double walked; boolean felled; private int blows;
        Body(Anchor anchor, int stage) { this.anchor = anchor; this.stage = stage; }
        void slam() { blows++; }
    }
    private final Body body;
    private int seen, slammed = -99, steps;
    Treant(Body body, int duration) { super(body.anchor, duration, TAIL); this.body = body; }

    @Override protected void draw(int age, double closing, Canvas c) {
        if (body.blows != seen) { seen = body.blows; slammed = age; c.sound(Layer.WARNING, "entity.creaking.sway", 1f, .6f); }
        int s = body.stage, t = age - slammed;
        double S = SIZE[s], up = pop(span(age, 1, RISE)), sink = in(closing);
        // Raised, thrown down, held, straight again.
        double raise = t > SWING ? 0 : smooth(span(t, 0, BLOW - 3)) * (1 - in(span(t, BLOW - 3, BLOW))), down = t > SWING ? 0 : in(span(t, BLOW - 3, BLOW)) * (1 - smooth(span(t, BLOW + 5, SWING)));
        double p = body.walked / (STRIDE * S) * Math.PI, bob = .05 * Math.abs(Math.sin(p)) + .015 * Math.sin(age * .1), roll = .09 * Math.sin(p) + .02 * Math.sin(age * .07);
        double low = ((up - 1) * 2.2 - 2.4 * sink) * S, crouch = -.22 * down, lean = .22 - .5 * raise + .55 * down + .1 * Math.sin(age * .06) * .3;
        double shake = age < RISE ? .05 * Math.sin(age * 2.3) : 0, keep = 1 - in(span(closing, .55, 1));
        if (keep < .05) return;
        V hip = new V(shake, .78 + bob + crouch, -.05), axis = new V(roll, Math.cos(lean), Math.sin(lean)).unit(), side = new V(Math.cos(roll), -Math.sin(roll) * .6, 0).unit(), front = side.cross(axis).unit();
        V waist = hip.add(axis.mul(.42)), chest = hip.add(axis.mul(1.02)), top = hip.add(axis.mul(1.42));
        Painter a = new Painter(c, S * keep, low);
        for (int i = 0; i < 2; i++) leg(a, i, i == 0 ? 1 : -1, p + i * Math.PI, hip, bob);
        a.box(0, PALE, hip.lerp(waist, .5), new V(.5, .62, .46), axis, front);
        a.box(1, BARK, waist.lerp(top, .5), new V(.72, .98, .6), axis, front);
        // A crooked shoulder makes it a tree and not a robot.
        a.box(2, BARK, chest.add(side.mul(.3)).add(axis.mul(.26)), new V(.42, .56, .46), axis.add(side.mul(.5)), front);
        a.box(3, MOSS, chest.sub(side.mul(.36)).add(axis.mul(.34)), new V(.4, .26, .5), axis.sub(side.mul(.3)), front);
        face(a, chest, axis, side, front, raise, age);
        for (int i = 0; i < 2; i++) arm(a, i, i == 0 ? 1 : -1, p + i * Math.PI, chest, side, axis, front, raise, down, age);
        head(a, s, top, axis, side, front, age, t);
        sounds(c, s, S, age, closing, p);
    }
    /** Boxes in the measures of size 1, shrunk and sunk as the moment asks. */
    private record Painter(Canvas c, double size, double low) {
        V place(V at) { return at.mul(size).add(new V(0, low, 0)); }
        void box(int slot, Look look, V at, V scale, V axis, V face) { c.model(slot, look, place(at), scale.mul(size), orient(axis, face)); }
        void limb(int slot, Look look, V from, V to, double width) {
            V way = to.sub(from);
            if (way.length() > .02) c.model(slot, look, place(from.lerp(to, .5)), new V(width, way.length() + width * .5, width).mul(size), orient(way, V.FORWARD));
        }
        void leaf(int slot, Look look, V base, double angle, double tilt, double length) { petal(c, slot, look, place(base), angle, tilt, length * size); }
    }
    /** 4 slots. A short stout root and three toes that spread on the ground. */
    private static void leg(Painter a, int i, double side, double p, V hip, double bob) {
        double lift = .2 * Math.max(0, Math.cos(p)) * (bob > .016 ? 1 : 0), reach = .3 * Math.sin(p);
        V foot = new V(side * .3, .1 + lift, reach);
        a.limb(4 + i * 4, BARK, hip.add(new V(side * .17, .05, 0)), foot, .27);
        for (int k = 0; k < 3; k++) { double way = side * (.15 + .75 * k) + (k == 2 ? side * 1.1 : 0); a.limb(5 + i * 4 + k, ROOT, foot, foot.add(VfxMath.polar(.36, way, -.06)), .13); }
    }
    /** 6 slots. Deep eyes under a heavy brow, and a beard. */
    private static void face(Painter a, V chest, V axis, V side, V front, double raise, int age) {
        V middle = chest.add(axis.mul(-.02)).add(front.mul(.31));
        boolean blink = age % 70 < 3;
        for (int i = 0; i < 2; i++) {
            double way = i == 0 ? 1 : -1;
            V eye = middle.add(side.mul(.17 * way));
            a.box(12 + i, DARK, eye, new V(.24, .22, .05), axis, front);
            a.box(14 + i, EYE, eye.add(front.mul(.025)), new V(.15, blink ? .02 : .13 + .06 * raise, .05), axis, front);
        }
        a.box(16, PALE, middle.add(axis.mul(.18 + .04 * raise)).add(front.mul(.06)), new V(.76, .13, .2), axis, front);
        a.box(17, MOSS, middle.sub(axis.mul(.34)).add(front.mul(.02)), new V(.4, .36, .12), axis.sub(front.mul(.15)), front);
    }
    /** 5 slots. Long arms: knuckles almost on the ground, over the head before a blow, both down at once. */
    private static void arm(Painter a, int i, double way, double p, V chest, V side, V axis, V front, double raise, double down, int age) {
        int slot = 18 + i * 5;
        V shoulder = chest.add(side.mul(.42 * way)).add(axis.mul(.2));
        double swing = .28 * Math.sin(p + Math.PI);
        V elbow = shoulder.add(new V(way * .34, -.5, .08 + swing * .5)), fist = elbow.add(new V(way * -.02, -.58, .2 + swing));
        elbow = elbow.lerp(shoulder.add(new V(way * .42, .42, -.1)), raise); fist = fist.lerp(shoulder.add(new V(way * -.08, 1.12, -.12)), raise);
        elbow = elbow.lerp(shoulder.add(new V(way * .22, -.38, .42)), down); fist = fist.lerp(new V(way * .27, .2, FIST), down);
        a.limb(slot, BARK, shoulder, elbow, .22); a.limb(slot + 1, PALE, elbow, fist, .25);
        a.box(slot + 2, BARK, fist, new V(.4, .36, .4), fist.sub(elbow), V.FORWARD);
        V hang = fist.sub(elbow).unit();
        for (int k = 0; k < 2; k++) a.limb(slot + 3 + k, ROOT, fist, fist.add(hang.mul(.26)).add(new V(way * (k == 0 ? .16 : -.12), .02, .1)), .12);
    }
    /** Up to 12 slots. What grows on its head tells the stage from afar. */
    private void head(Painter a, int s, V top, V axis, V side, V front, int age, int t) {
        double jolt = t >= BLOW && t < BLOW + 10 ? .14 * Math.sin((t - BLOW) * 1.3) * (1 - (t - BLOW) / 10.0) : 0;
        if (s == 1) {
            a.limb(28, STEM, top, top.add(axis.mul(.34)), .1);
            for (int i = 0; i < 2; i++) a.leaf(29 + i, i == 0 ? LEAF : FROG, top.add(axis.mul(.34)), Math.PI / 2 + i * Math.PI + .3, 1 + .12 * Math.sin(age * .13 + i) + jolt * 3, .95);
            return;
        }
        int tufts = s == 2 ? 4 : 7;
        for (int i = 0; i < tufts; i++) {
            boolean middle = i == 0;
            double angle = i * Math.PI * 2 / (tufts - 1) + .4, far = middle ? 0 : s == 2 ? .36 : .6, big = (middle ? s == 2 ? .78 : .95 : s == 2 ? .52 : .62) + .1 * jitter(5, i);
            V at = top.add(axis.mul((middle ? .42 : .22 + .1 * jitter(7, i)) + jolt)).add(side.mul(Math.sin(angle) * far)).add(front.mul(Math.cos(angle) * far * .75 - .16));
            Look look = s == 2 ? GREEN[i % 3] : ROSE[i % 3];
            a.box(28 + i, look, at, new V(big, big * .62, big), axis.add(side.mul(.2 * jitter(9, i))), front.add(side.mul(jitter(11, i))));
        }
        // Buds around the brow, or open blossoms on top.
        for (int i = 0; i < 4; i++) {
            double angle = -.9 + .6 * i;
            if (s == 2) a.box(35 + i, BLOOM[2], top.add(axis.mul(.2)).add(side.mul(Math.sin(angle) * .5)).add(front.mul(Math.cos(angle) * .34)), new V(.15, .2, .15), axis.add(side.mul(.4 * i - .6)), front);
            else a.leaf(35 + i, i % 2 == 0 ? BLOOM[3] : PALE_ROSE, top.add(axis.mul(.76 + jolt)).sub(front.mul(.16)), i * Math.PI / 2 + .4, 1.2 + .06 * Math.sin(age * .1 + i), .66);
        }
    }
    private void sounds(Canvas c, int s, double S, int age, double closing, double p) {
        float deep = s == 1 ? 1.1f : s == 2 ? .8f : .6f;
        if (age < RISE && age % 3 == 0) for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "rooted_dirt" : "moss_block"), VfxMath.polar(.55 * S, i * .8 + age, .1));
        if (age < RISE + 8) debris(c, 40, DIRT, 6, V.ZERO, .07 * S, .24, age, .24 * S * (1 - span(age, 6, RISE + 8)) + .01);
        if (age == 0) { c.sound(Layer.WARNING, "block.roots.break", 1f, deep * .8f); c.sound(Layer.WARNING, "block.rooted_dirt.break", 1f, .6f); }
        if (age == RISE - 2) c.sound(Layer.IMPACT, "entity.creaking.activate", 1f, deep);
        if ((int) (p / Math.PI) != steps) {
            steps = (int) (p / Math.PI);
            c.sound(Layer.BODY, s == 1 ? "block.wood.step" : "entity.creaking.step", .8f, deep);
            for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "rooted_dirt"), new V((steps % 2 == 0 ? .3 : -.3) * S, .08, 0).add(VfxMath.polar(.2, i * 1.6, 0)));
        }
        if (s == 3 && age % 6 == 0 && closing == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.CHERRY), new V(jitter(c.seed() + age, 1), 2.2, jitter(c.seed() + age, 2)).mul(S));
        if (closing > 0 && closing < .1) { c.sound(Layer.IMPACT, body.felled ? "entity.creaking.death" : "block.roots.place", 1f, deep); c.sound(Layer.BODY, "block.azalea_leaves.break", 1f, .8f); }
        if (closing > 0) for (int i = 0; i < 6; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "oak_leaves" : "rooted_dirt"), VfxMath.polar(.5 * S, i * 1.05 + age, .1 + (i % 2 == 0 ? 1.4 * S * (1 - closing) : 0)));
    }

    /** Where the fists land the ground breaks open in a star, and roots shoot up at its rim: that is how far the blow reaches. */
    static final class Quake implements Effect {
        private static final int CRACKS = 7;
        private final double radius; private final int stage;
        Quake(double radius, int stage) { this.radius = radius; this.stage = stage; }
        @Override public int duration() { return 20; }
        @Override public void frame(int age, Canvas c) {
            double run = out(span(age, 0, 4)), left = 1 - in(span(age, 9, 20)), thick = .7 + .15 * stage;
            for (int i = 0; i < CRACKS; i++) {
                double a = i * Math.PI * 2 / CRACKS + .3 * jitter(c.seed(), i), far = radius * run;
                V bend = VfxMath.polar(far * .5, a + .18 * jitter(c.seed(), i + 20), .04), end = VfxMath.polar(far * .92, a, .04);
                c.model(i * 3, DIRT, bend.mul(.5), new V(.26 * thick * left, .09, bend.length()), Quat.look(bend));
                c.beam(i * 3 + 1, DIRT, bend, end, .16 * thick * left);
                double tall = (.75 + .35 * noise(c.seed(), i + 40)) * thick * pop(span(age, 2, 7)) * left;
                if (tall > .04) column(c, i * 3 + 2, i % 2 == 0 ? ROOT : MOSS, end.sub(new V(0, .1, 0)), new V(-Math.sin(a) * .5, 1, -Math.cos(a) * .5), tall, .15 * thick, a);
            }
            debris(c, 30, MOSS, 5 + stage, V.ZERO, .13, .3, age, .2 * thick * (1 - span(age, 8, 16)) + .01);
            if (age == 0) {
                wave(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .1, 0), 14, .12);
                for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "rooted_dirt"), VfxMath.polar(.6, i * .52, .1));
                c.sound(Layer.IMPACT, "entity.iron_golem.attack", .9f, .9f - .15f * stage); c.sound(Layer.IMPACT, "block.rooted_dirt.break", 1f, .5f); c.sound(Layer.BODY, "block.mangrove_roots.break", .9f, .7f);
            }
            if (age < 4) circle(c, Layer.OUTLINE, Paint.dust(0x8A6B4A, 1.2f), new V(0, .1, 0), V.UP, radius * run, 20, 0);
        }
    }
}
