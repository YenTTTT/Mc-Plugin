package com.customrpg.talents.series.hunter;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.hunter.HunterVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** A second arm of light, wound up at the right side like a sling, and the blow it lets go. */
final class WindVfx {
    private WindVfx() {}
    /** From this many turns on the blow throws far. */
    static final int FAR = 8;
    /** The hub it turns around, far enough ahead to be seen in the lower right corner by whoever winds it, and below the eyes. */
    private static final V SHOULDER = new V(-.36, 1.28, .05), HUB = new V(-1, .86, 1.05);
    private static final double REACH = .52;
    /** Its circle leans outward a little, so that both the player and the enemy see it. */
    private static final V AXLE = new V(1, .12, .28).unit();

    /** The value of the anchor counts the turns. Every one leaves a bead on the rim. */
    static final class Arm extends TrackedEffect {
        private static final int BLUR = 10;
        private final int most;
        private double angle, speed = .25; private int turns, pressed = -100;
        Arm(Anchor body, int most, int ticks) { super(body, ticks, 2); this.most = most; }
        private static V rim(double radius, double a) { return around(HUB, AXLE, radius, a); }
        @Override protected void draw(int age, double closing, Canvas c) {
            int now = (int) Math.round(anchor.value);
            if (now != turns) {
                turns = now; pressed = age;
                c.sound(Layer.IMPACT, "entity.breeze.whirl", .35f, .55f + .13f * turns); c.sound(Layer.IMPACT, "block.note_block.hat", .5f, .7f + .12f * turns);
                if (turns >= most) c.sound(Layer.IMPACT, "block.beacon.power_select", .6f, 1.9f);
            }
            double share = turns / (double) most, kick = Math.max(0, 1 - (age - pressed) / 5.0), grown = pop(span(age, 0, 4)) * (1 - closing);
            // The hand never turns more than a third of a circle between two frames, or it would seem to jump across. The faster arm is told by its blur.
            speed += (.3 + .4 * share + .2 * kick - speed) * .5; angle -= speed;
            boolean strong = turns >= FAR;
            Look heart = strong ? SUN : GLOW, skin = strong ? AMBER : LIME;
            V hand = rim(REACH, angle), way = hand.sub(HUB).unit(), along = rim(1, angle - .2).sub(rim(1, angle)).unit();
            c.beam(35, skin, SHOULDER, HUB, .13 * grown);
            c.beam(0, skin, HUB, hand, (.17 + .06 * share) * grown); c.beam(1, heart, HUB, hand, (.09 + .04 * share) * grown);
            Hand.draw(c, 2, SKIN[strong ? 2 : 1], hand, along, way.mul(-1), (.46 + .2 * share) * grown, 1, 0, 1);
            c.model(14, heart, HUB, (.13 + .05 * share + .05 * kick) * grown, Quat.axis(AXLE, angle));
            // Blur behind the fist: a short tail at first, nearly the whole circle at the end.
            double sweep = .7 + 4.6 * share;
            for (int i = 0; i < BLUR; i++) {
                double a = angle + sweep * (i + .3) / BLUR, b = angle + sweep * (i + 1.3) / BLUR, thin = 1 - i / (double) BLUR;
                V from = rim(REACH + .04, a), to = rim(REACH + .04, b), step = to.sub(from);
                c.model(15 + i, i < 3 ? heart : i % 2 == 0 ? skin : CLEAR, from.lerp(to, .5), new V(.03, (.1 + .26 * share) * thin * grown + .008, step.length() * 1.1), Quat.look(step, from.lerp(to, .5).sub(HUB)));
            }
            for (int i = 0; i < turns; i++) {
                double fresh = i == turns - 1 ? 1 + .8 * kick : 1;
                c.model(25 + i, i >= FAR - 1 ? GOLD : EMERALD, rim(REACH + .17, -i * Math.PI * 2 / most), (i >= FAR - 1 ? .12 : .085) * fresh * grown, Quat.axis(AXLE, i * Math.PI * 2 / most));
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.breeze.charge", .4f, .8f);
        }
    }

    /** The arm lets go: it shoots out as a drill of light with the fist at its point. */
    static final class Blow implements Effect {
        static final int HIT = 3;
        private static final int WINDS = 7;
        private final double reach, share; private final boolean far;
        Blow(double reach, double share, boolean far) { this.reach = reach; this.share = share; this.far = far; }
        @Override public int duration() { return 18; }
        @Override public void frame(int age, Canvas c) {
            double go = age == 0 ? .12 : out(span(age, 0, HIT)), gone = 1 - in(span(age, 6, 16)), size = .7 + 1.15 * share;
            V from = new V(-.6, .85, .8), fist = from.lerp(new V(0, 1.05, reach - .35 * size), go), way = fist.sub(from);
            Look heart = far ? SUN : GLOW, skin = far ? AMBER : LIME;
            Hand.draw(c, 0, SKIN[far ? 2 : 1], fist, V.UP.add(new V(.25, 0, 0)), new V(0, 0, -1), size * (age < 1 ? .4 : age < 2 ? .7 : 1) * gone, 1, 0, 1);
            // The arm thins out from behind while the fist still stands.
            V root = from.lerp(fist, .15 + .8 * smooth(span(age, 3, 12)));
            if (way.length() > .3) { c.beam(12, skin, root, fist, .26 * size * gone); c.beam(13, heart, root, fist, .14 * size * gone); }
            // Two ribbons still carry the turning of the arm around it, wider toward the fist.
            double open = out(span(age, 1, 8)), thin = (1 - in(span(age, 4, 14)));
            if (age >= 1 && thin > .03) for (int ribbon = 0; ribbon < 2; ribbon++) {
                V before = null;
                for (int k = 0; k <= WINDS; k++) {
                    double t = k / (double) WINDS, r = (.16 + .5 * t * size) * (.6 + .6 * open), a = ribbon * Math.PI + t * (3 + 4 * share) - age * .55;
                    V next = from.lerp(fist, t).add(new V(Math.cos(a) * r, Math.sin(a) * r * .85, 0));
                    if (k > 0) { V step = next.sub(before); c.model(14 + ribbon * WINDS + k - 1, ribbon == 0 ? heart : skin, before.lerp(next, .5), new V((.09 + .13 * t) * size * thin, .03, step.length() * 1.06), Quat.look(step, before.lerp(next, .5).sub(from.lerp(fist, t - .5 / WINDS)))); }
                    before = next;
                }
            }
            int t = age - HIT;
            if (t >= 0) {
                V front = new V(0, 1.05, reach);
                flare(c, 28, far ? HARD : WILD, heart, front, V.FORWARD, far ? 7 : 4, .7 + 1.1 * share, t);
                if (far) { ring(c, 49, SUN, front, V.FORWARD, .5 + 1.5 * out(span(t, 0, 7)), 12, .13 * (1 - in(span(t, 1, 10))) + .004, 0); }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.breeze.shoot", .7f, 1.5f - .5f * (float) share); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .7f, .7f); }
            if (t == 0) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, 1.05, reach), (int) (6 + 12 * share), .45);
                c.sound(Layer.IMPACT, "entity.player.attack.knockback", 1, 1.1f - .4f * (float) share);
                if (far) { c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", .8f, 1.2f); c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .7f, .8f); }
            }
        }
        @Override public int modelBudget() { return 64; }
    }
}
