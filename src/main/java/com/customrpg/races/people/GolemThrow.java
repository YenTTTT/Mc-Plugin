package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Whatever stands in the way goes over the head first, and then somewhere else. */
final class GolemThrow {
    private GolemThrow() {}
    /** Ticks until it is over the head, and the longest it can be in the air. */
    static final int UP = 9, FLIGHT = 18;
    private static final Look IRON = Look.block("iron_block"), STONE = Look.block("stone"), COBBLE = Look.block("cobblestone"), DIRT = Look.block("dirt"), FLAGSTONE = Look.block("polished_andesite");

    /** 6 slots. A lump out of the ground, with some of the ground still on it. Its middle is given. */
    private static void rock(Canvas c, int slot, V at, Quat turn, double size) {
        if (size < .03) return;
        c.model(slot, STONE, at, new V(1.1, .85, 1).mul(size), turn);
        c.model(slot + 1, COBBLE, at.add(turn.rotate(new V(.3, .18, .15).mul(size))), new V(.75, .8, .8).mul(size), turn.mul(Quat.axis(V.UP, .7)));
        c.model(slot + 2, STONE, at.add(turn.rotate(new V(-.38, -.1, -.12).mul(size))), new V(.7, .7, .85).mul(size), turn.mul(Quat.axis(V.FORWARD, .6)));
        c.model(slot + 3, FLAGSTONE, at.add(turn.rotate(new V(-.1, .3, -.3).mul(size))), new V(.6, .55, .55).mul(size), turn.mul(Quat.axis(LEFT, .7)));
        c.model(slot + 4, DIRT, at.add(turn.rotate(new V(.05, -.42, .1).mul(size))), new V(.7, .35, .62).mul(size), turn.mul(Quat.axis(V.UP, .4)));
        c.model(slot + 5, Look.block("moss_block"), at.add(turn.rotate(new V(.12, .5, .1).mul(size))), new V(.66, .16, .6).mul(size), turn.mul(Quat.axis(V.UP, .5)));
    }

    /** Two iron arms hold it up from below. The anchor is the foot of the load; in phase 1 it flies. */
    static final class Grip extends TrackedEffect {
        private final Anchor golem; private final V facing; private final boolean rock; private int thrown = -1;
        Grip(Anchor load, Anchor golem, V facing, boolean rock, int ticks) { super(load, ticks, 1); this.golem = golem; this.facing = facing; this.rock = rock; }
        @Override public double extent() { return 28; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            if (anchor.phase == 1 && thrown < 0) { thrown = age; c.sound(Layer.IMPACT, "entity.iron_golem.attack", 1f, .55f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .8f, .5f); }
            boolean flies = thrown >= 0; int t = age - Math.max(0, thrown);
            if (rock) rock(c, 0, new V(0, .5, 0), flies ? Quat.axis(new V(1, .15, .2), t * .55) : Quat.axis(V.UP, .06 * Math.sin(age * .4)), pop(span(age, 0, 5)));
            if (!flies || t < 5) {
                Frame here = Frame.facing(anchor.at(), facing, 0), body = Frame.facing(golem.at(), golem.direction() == null ? facing : golem.direction(), 0);
                // Under the arm he is held around the waist, over the head by his feet.
                boolean low = age > UP / 2 && anchor.at().y() - golem.at().y() < 1;
                double reach = out(span(age, 1, UP)), gone = 1 - (flies ? in(span(t, 1, 5)) : 0);
                for (int s = -1; s <= 1; s += 2) {
                    int k = s < 0 ? 8 : 12;
                    V elbow = here.local(body.point(side(s, .52, 1.42, -.12))), palm = flies ? here.local(body.point(side(s, .5, 2.15 - .3 * t / 5.0, .3 + .3 * t))) : here.local(anchor.at().add(body.vector(side(s, .42, low ? .8 : -.12, -.05))));
                    V hand = elbow.lerp(palm, reach), up = hand.sub(elbow);
                    if (gone < .05 || up.length() < .05) continue;
                    c.beam(k, FLAGSTONE, elbow, hand, .24 * gone); c.model(k + 1, IRON, hand, new V(.4, .22, .46).mul(gone), Quat.IDENTITY);
                    for (int f = 0; f < 2; f++) c.model(k + 2 + f, IRON, hand.add(new V(s * .2, .14, -.12 + .24 * f)), new V(.1, .3, .16).mul(gone), Quat.axis(V.FORWARD, s * .15));
                }
            }
            if (age < UP) debris(c, 16, DIRT, 6, new V(0, -anchor.offset().y() + .1, 0), .1, .3, age, .2 * (1 - span(age, 5, UP)) + .01);
            if (age == 0) { c.sound(Layer.WARNING, "entity.iron_golem.repair", .7f, .5f); c.sound(Layer.IMPACT, rock ? "block.stone.break" : "entity.iron_golem.step", 1f, .5f); }
            if (age == UP && !flies) c.sound(Layer.BODY, "block.anvil.land", .25f, .5f);
        }
    }
    /** It comes down. The ground opens like a flower; a rock breaks into pieces besides. */
    static final class Crash implements Effect {
        private final double radius; private final boolean rock;
        Crash(double radius, boolean rock) { this.radius = radius; this.rock = rock; }
        @Override public int duration() { return 24; }
        @Override public void frame(int age, Canvas c) {
            double lift = out(span(age, 0, 3)), gone = 1 - in(span(age, 14, 24));
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4 + .15 * jitter(c.seed(), i), long_ = radius * (.42 + .16 * noise(c.seed(), i + 9));
                Quat open = Quat.look(VfxMath.polar(1, a, 0)).mul(Quat.axis(LEFT, -.62 * lift + .3 * span(age, 6, 18)));
                c.model(i, i % 3 == 0 ? COBBLE : FLAGSTONE, VfxMath.polar(radius * .62, a, .05 + .22 * lift * gone), new V(.72 * gone, .15, long_ * gone + .02), open);
            }
            debris(c, 8, rock ? STONE : DIRT, rock ? 9 : 6, new V(0, .3, 0), .26, .42, age, (rock ? .42 : .24) * (1 - span(age, 12, 22)) + .005);
            if (age != 0) return;
            circle(c, Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "stone"), new V(0, .15, 0), V.UP, radius, 30, 0); wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 18, .22);
            c.sound(Layer.IMPACT, "entity.generic.explode", .5f, .7f); c.sound(Layer.IMPACT, rock ? "block.stone.break" : "entity.generic.big_fall", 1f, .6f); c.sound(Layer.BODY, "block.anvil.land", .4f, .5f);
        }
    }
}
