package com.customrpg.talents.series.nature;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.nature.NatureVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * A dandelion clock large enough to carry somebody: a thin stem in one hand, an airy globe of parachutes high above.
 * The phase of its anchor counts the parachutes it has let go, its value is the speed from 0 to 1.
 */
final class Dandelion extends TrackedEffect {
    /** Ticks it needs to unfold in the hand, and until it has carried its rider up. */
    static final int PLUCK = 4, UP = 16;
    private static final int TAIL = 18, TUFTS = 30, SHED = 4;
    private static final double RADIUS = 1.25, HIGH = 4.3;
    private static final Look STALK = Look.block("lime_concrete_powder"), HEAD = Look.block("brown_terracotta"), DOWN = Look.block("cobweb"), THREAD = Look.block("white_concrete");

    Dandelion(Anchor anchor, int duration) { super(anchor, duration, TAIL); }
    @Override public int modelBudget() { return 48; }

    /** Evenly spread on the sphere, the lowest first: those are the first to fly. */
    private static V spread(int i) {
        double y = -.97 + 1.94 * (i + .5) / TUFTS, a = i * 2.39996, r = Math.sqrt(1 - y * y);
        return new V(Math.cos(a) * r, y, Math.sin(a) * r);
    }
    @Override protected void draw(int age, double closing, Canvas c) {
        double grow = pop(span(age, 0, 9)), sway = Math.sin(age * .11);
        // The globe hangs back behind the hand while it is pulled along.
        V hand = new V(-.55, 1.02, .22), heart = new V(.1 * sway, 2.2 + (HIGH - 2.2) * grow + .06 * Math.sin(age * .17), -.7 * anchor.value + .08 * Math.cos(age * .09)).add(new V(0, 1.2 * closing, 0));
        V bend = new V(-.5, 2.4, .25).lerp(heart, .12), last = hand;
        double stem = .075 * (1 - in(closing));
        if (stem > .01) for (int i = 1; i <= 4; i++) {
            double u = i / 4.0;
            V next = hand.mul((1 - u) * (1 - u)).add(bend.mul(2 * u * (1 - u))).add(heart.mul(u * u));
            c.beam(i, STALK, last, next, stem);
            last = next;
        }
        double head = .36 * grow * (1 - in(closing));
        if (head > .02) c.model(5, HEAD, heart, new V(head, head * .8, head), Quat.axis(V.UP, .5));
        int gone = anchor.phase * SHED;
        for (int i = gone; i < TUFTS; i++) {
            V out = VfxMath.rotate(spread(i), V.UP, age * .012);
            double open = pop(span(age, i * .12, 6 + i * .12)), loose = closing * (1 + noise(c.seed(), i));
            V at = heart.add(out.mul(RADIUS * open + 1.7 * loose)).add(new V(.5 * loose * sway, .9 * loose, 0));
            double size = .62 * open * (1 - in(closing));
            if (size > .03) c.model(10 + i, DOWN, at, new V(size, size * .8, size), Quat.stand(out));
        }
        if (age == 0) { c.sound(Layer.WARNING, "block.azalea.break", 1f, 1.5f); c.sound(Layer.WARNING, "block.big_dripleaf.tilt_up", .8f, 1.6f); }
        if (age == PLUCK) {
            wave(c, Layer.IMPACT, ParticleKind.POOF, new V(0, .1, 0), 14, .16);
            for (int i = 0; i < 10; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "moss_block"), VfxMath.polar(.5, i * .63, .1));
            c.sound(Layer.IMPACT, "entity.breeze.jump", .8f, 1.3f); c.sound(Layer.BODY, "item.elytra.flying", .15f, 1.7f);
        }
        if (closing == 0) {
            if (age > PLUCK && age < UP) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, new V(0, -1, 0), .08), VfxMath.polar(.5, age + i * 2.1, -.2));
            if (age % 5 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.WHITE_ASH), heart.add(scatter(c.seed() + age, 1).mul(RADIUS)));
            if (age % 22 == 18) c.sound(Layer.BODY, "entity.breeze.idle_air", .3f, 1.5f);
        } else if (closing < .1) { c.sound(Layer.IMPACT, "block.cobweb.break", 1f, 1.5f); burst(c, Layer.IMPACT, ParticleKind.POOF, heart, 10, .1); }
    }

    /** One seed under its little umbrella swings down to a spot it has announced. */
    static final class Parachute implements Effect {
        private final V from; private final int ticks; private final double reach;
        Parachute(V from, int ticks, double reach) { this.from = from; this.ticks = ticks; this.reach = reach; }
        @Override public int duration() { return ticks + 12; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            double u = span(age, 0, ticks), after = span(age, ticks, ticks + 12), swing = .45 * Math.sin(age * .42) * (1 - u * .5);
            // It passes its rider at arm's length and only then swings in.
            V seed = new V(from.x() * (1 - smooth(u)), from.y() * (1 - .55 * u - .45 * in(u)), from.z() * (1 - out(u))), up = new V(Math.sin(swing), Math.cos(swing), 0);
            if (age >= ticks) { seed = new V(0, .05, 0).add(new V(.5 * after, 1.1 * out(after), 0)); up = new V(.5 * after, 1, 0).unit(); }
            double size = out(span(age, 0, 4)) * (1 - in(after));
            if (size > .03) {
                V crown = seed.add(up.mul(.72 * size));
                if (age < ticks) { column(c, 0, Look.block("stripped_dark_oak_log[axis=y]"), seed.sub(up.mul(.16)), up, .34 * size, .13 * size, .6); }
                column(c, 1, THREAD, seed.add(up.mul(.1)), up, .62 * size, .035, 0);
                Quat turn = Quat.stand(up);
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3 + age * .06;
                    V out = turn.rotate(VfxMath.polar(1, a, 0)), way = out.mul(Math.sin(1.05)).add(up.mul(Math.cos(1.05)));
                    blade(c, 2 + i * 2, WHITE, crown, way, up.mul(Math.sin(1.05)).sub(out.mul(Math.cos(1.05))), .78 * size, .2 * size);
                }
            }
            if (age < ticks && age % 4 == 0) circle(c, Layer.WARNING, Paint.dust(FRESH, .8f), new V(0, .1, 0), V.UP, reach * (1 - .75 * u), 10, age * .1);
            if (age < ticks && age % 3 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.WHITE_ASH), seed);
            if (age == 0) c.sound(Layer.BODY, "block.cobweb.place", .6f, 1.8f);
            if (age == ticks) {
                for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "rooted_dirt"), VfxMath.polar(.25, i * .8, .1));
                burst(c, Layer.IMPACT, ParticleKind.POOF, new V(0, .3, 0), 6, .07);
                c.sound(Layer.IMPACT, "block.composter.fill_success", .7f, 1.4f);
            }
        }
    }
}
