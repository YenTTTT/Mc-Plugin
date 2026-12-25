package com.customrpg.talents.series.beast;

import com.customrpg.talents.series.beast.Beasts.Pose;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.beast.Beasts.*;
import static com.customrpg.talents.series.beast.BeastVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * 萬獸奔騰: the whole forest runs down one lane, past the player, and the biggest animal comes down on the prey.
 * The parts together never show more than 64 models, so the form and the mark of the player keep theirs.
 */
final class KingVfx {
    private KingVfx() {}
    /** When each wave sets off, and its share of the damage: wolves, boars with stags, the bear. */
    static final int[] START = {18, 42, 66};
    static final double[] SHARE = {.25, .3, .45};
    /** Ticks a herd needs for the lane; ticks until the paws of the bear come down, and the ground needs to tear open after that. */
    static final int RUN = 22, SLAM = 22, TEAR = 9;
    /** A herd runs as a wedge: so many blocks behind its head for every block farther out. */
    static final double WEDGE = 1.3;
    /** How far from its middle the blow of the bear is felt at once. */
    static final double CRATER = 3.5;
    private static final double BEHIND = 5;

    /** The ground the animals run on: its length and width, and how much higher or lower it is after each block. */
    record Lane(double length, double width, double[] floor) {
        static Lane flat(double length, double width) { return new Lane(length, width, new double[]{0}); }
        double rise(double z) {
            if (z <= 0 || floor.length == 0) return 0;
            int i = Math.min(floor.length - 1, (int) z);
            return i + 1 >= floor.length ? floor[floor.length - 1] : floor[i] + (floor[i + 1] - floor[i]) * (z - i);
        }
        V ground(double x, double z, double above) { return new V(x, rise(z) + above, z); }
    }
    /** How long a wave has to be followed until its last animal has left the lane. */
    static int lasts(int wave) { return wave < 2 ? RUN + 6 : SLAM + TEAR; }
    /** How far the head of a wave has come. The bear touches nothing before its paws come down on the given place. */
    static double front(int wave, double t, double length, double slam) {
        if (wave < 2) return -BEHIND + (length + BEHIND) * t / RUN;
        return t < SLAM ? -BEHIND : Math.min(length, slam + CRATER) + Math.max(0, length - slam - CRATER) * Math.clamp((t - SLAM) / TEAR, 0, 1);
    }

    /** Something heavy and invisible walks down the lane, pebbles begin to hop, and eyes open behind the player. */
    static final class Herald implements Effect {
        private static final int PRINTS = 7, PEBBLES = 5;
        private final Lane lane;
        Herald(Lane lane) { this.lane = lane; }
        @Override public int duration() { return START[2] + 4; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < PRINTS; i++) {
                double z = lane.length * (i + .75) / PRINTS, t = age - 1 - i * 1.7, grown = pop(span(t, 0, 3.5)) * (1 - in(span(t, 5.5, 8)));
                if (t < 0 || grown < .02) continue;
                track(c, i * 6, lane.ground((i % 2 == 0 ? 1 : -1) * lane.width * .2, z, .05), 0, 2.3, i % 2 == 0 ? IVORY : SPIRIT, grown);
                if (t < 1) {
                    c.soundAt(Layer.WARNING, new V(0, 0, z), "entity.ravager.step", .8f, .6f);
                    for (int k = 0; k < 5; k++) c.point(Layer.BODY, dirt(), lane.ground((i % 2 == 0 ? 1 : -1) * lane.width * .2 + jitter(c.seed() + i, k), z + jitter(c.seed() + i, k + 9), .15));
                }
            }
            for (int i = 0; i < PEBBLES && age < START[0] + 3; i++) {
                double beat = age * 1.15 + i * 2.1, strong = span(age, 2, START[0]), size = (.15 + .13 * noise(c.seed(), i)) * out(span(age, 0, 3)) * (1 - span(age, START[0], START[0] + 3));
                V at = lane.ground(lane.width * .42 * jitter(c.seed(), i + 20), 2.4 + i * 1.7, size / 2 + .5 * strong * Math.max(0, Math.sin(beat)));
                if (size > .02) c.model(42 + i, i % 2 == 0 ? DIRT : DARK, at, size, Quat.axis(scatter(c.seed(), i), strong * beat * .6));
            }
            // The edges of the lane, so nobody has to guess.
            if (age > 3 && age < START[2]) for (int side = -1; side <= 1; side += 2) for (int k = 0; k < 8; k++) {
                double z = lane.length * ((k + age * .07) % 8) / 8;
                c.point(Layer.WARNING, Paint.dust(GOLD, 1.3f), lane.ground(side * lane.width / 2, z, .1));
            }
            double lid = Math.min(out(span(age, 4, 8)), 1 - in(span(age, START[0] - 2, START[0] + 1)));
            for (int i = 1; i < 4; i++) {
                double x = (i - 2) * 2.1, high = i == 2 ? 2.9 : .8 + .5 * noise(c.seed(), i), wide = i == 2 ? 2.1 : 1, blink = age == 9 + i ? .15 : 1;
                for (int k = -1; k <= 1 && lid * blink > .05; k += 2) c.model(50 + i * 2 + (k + 1) / 2, GLOW, new V(x + k * .16 * wide, high, -3.4 - .6 * noise(c.seed(), i + 9)), new V(.17 * wide, .1 * wide * lid * blink, .05), Quat.axis(V.FORWARD, k * .3));
            }
            if (age == 0) c.sound(Layer.IMPACT, "item.goat_horn.sound.5", 1f, .7f);
            if (age == 2) c.sound(Layer.BODY, "entity.wolf_big.whine", .8f, .5f);
            if (age % 4 == 0 && age < START[0] + 4) c.soundAt(Layer.BODY, new V(0, 0, -3), "entity.horse.gallop", Math.min(1, .25f + age * .045f), .6f);
        }
    }

    /** One wave of animals. The wedge parts around the player and closes again in front of them. */
    static final class Herd implements Effect {
        /** Out is the place across the lane as a share of its width. */
        private record Runner(int slot, double out, double size) {}
        private static final Runner[][] HERDS = {
                {new Runner(0, 0, 1.9), new Runner(15, .2, 1.5), new Runner(30, -.2, 1.6), new Runner(45, .4, 1.5), new Runner(60, -.4, 1.45)},
                {new Runner(0, .15, 1.8), new Runner(17, -.15, 1.65), new Runner(34, .37, 1.35), new Runner(54, -.37, 1.45)}};
        private static final double FAR = 11;
        private final int wave; private final Lane lane;
        Herd(int wave, Lane lane) { this.wave = wave; this.lane = lane; }
        @Override public int duration() { return RUN + 9; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public int sampleBudget() { return 200; }
        @Override public void frame(int age, Canvas c) {
            double head = front(wave, age, lane.length, 0);
            for (int i = 0; i < HERDS[wave].length; i++) {
                Runner runner = HERDS[wave][i];
                double z = head - WEDGE * Math.abs(runner.out) * lane.width, grown = runner.size * out(span(z, -BEHIND - 1.2, -BEHIND + 1.5)) * (1 - in(span(z, lane.length - 2.5, lane.length + .8)));
                if (grown < .05) continue;
                double phase = age * .85 + i * 1.9, bound = Math.max(0, Math.sin(phase));
                V at = lane.ground(across(c, runner, z), z, bound * (wave == 0 ? .5 : .35)), next = new V(across(c, runner, z + 1), 0, z + 1);
                Quat way = Quat.look(new V(next.x() - at.x(), 0, 1));
                Pose pose = new Pose(phase, .95, .2 * Math.cos(phase), -.12 * Math.cos(phase), .6, 0);
                if (wave == 0) wolf(c, runner.slot, at, way, grown, pose, z > FAR ? WOLF_FAR : WOLF_OF_MANY, null);
                else if (i < 2) boar(c, runner.slot, at, way, grown, pose.head(-.15), z > FAR ? BOAR_FAR : BOAR_OF_MANY);
                else stag(c, runner.slot, at, way, grown, pose.head(-.35 + .2 * Math.cos(phase)), STAG_OF_MANY);
                if (z < lane.length) {
                    c.point(Layer.BODY, dirt(), at.add(new V(.3 * jitter(c.seed() + age, i), .1 - bound * .3, -.6)));
                    c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, new V(0, .4, -1), .08), at.add(new V(0, .1 - bound * .3, -.8)));
                }
                if (bound < .2 && age % 3 == i % 3) c.soundAt(Layer.IMPACT, at, wave == 0 ? "entity.wolf.step" : "entity.horse.gallop", .9f, wave == 0 ? .7f : .65f);
            }
            // One rolling cloud ties the animals together and hangs behind them.
            for (int k = 0; k < 9; k++) {
                double x = lane.width * .5 * jitter(c.seed() + age, k + 30), z = head - WEDGE * Math.abs(x) - 1 - 3 * noise(c.seed() + age, k + 60);
                if (z > 1 && z < lane.length) c.point(Layer.BODY, Paint.dust(k % 3 == 0 ? 0xC9B48F : 0x8E7355, 1.7f), lane.ground(x, z, .2 + .7 * noise(c.seed() + age, k + 90)));
            }
            if (age == 0) {
                c.sound(Layer.IMPACT, wave == 0 ? "entity.wolf_angry.growl" : "entity.hoglin.angry", .9f, .7f);
                if (wave == 1) c.sound(Layer.IMPACT, "entity.goat.prepare_ram", .9f, .7f);
            }
        }
        private double across(Canvas c, Runner runner, double z) {
            double side = runner.out == 0 ? c.seed() % 2 == 0 ? 1 : -1 : Math.signum(runner.out), wide = Math.abs(runner.out) * lane.width, part = 1 - smooth(span(z, 1, 6));
            return side * (Math.max(wide, 1.7) * part + wide * (1 - part)) + .22 * Math.sin(z * .45 + runner.slot);
        }
    }

    /**
     * The bear jumps over the player, turns in the air and lands sideways, so one sees what it does: it rears up, roars,
     * and brings both paws down. Its claws go on under the ground to the end of the lane.
     */
    static final class Bear implements Effect {
        private static final int LANDS = 10, RISEN = 17, DROPS = 19, LEAVES = SLAM + 13, SHARDS = 9, CLAWS = 4, CLODS = 4;
        private static final double SIZE = 2.2, TURN = 1.15, REACH = 2.5, UP = .8;
        /** The order in which its parts fall off when it leaves: from the tail to the eyes. */
        private static final int[] FALLING = {1, 16, 17, 20, 21, 0, 3, 14, 18, 22, 23, 24, 15, 19, 25, 26, 27, 2, 8, 9, 5, 13, 7, 6, 12, 11, 4, 10};
        private final Lane lane; private final double slam;
        Bear(Lane lane, double slam) { this.lane = lane; this.slam = slam; }
        @Override public int duration() { return SLAM + 30; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            double side = c.seed() % 2 == 0 ? 1 : -1; int t = age - SLAM;
            V heart = lane.ground(0, slam, 0), stand = heart.sub(VfxMath.polar(REACH, side * TURN, 0)); stand = lane.ground(stand.x(), stand.z(), 0);
            if (age < LEAVES + 10) body(c, age, side, stand);
            if (t >= 0) { crater(c, t, heart); tear(c, t); }
            if (age == 0) c.soundAt(Layer.IMPACT, new V(0, 1, -2), "entity.polar_bear.warning", 1f, .5f);
            if (age == LANDS) {
                c.soundAt(Layer.IMPACT, stand, "entity.ravager.step", 1f, .5f); c.soundAt(Layer.IMPACT, stand, "entity.generic.big_fall", 1f, .6f);
                for (int i = 0; i < 22; i++) c.point(Layer.IMPACT, i % 3 == 0 ? Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, i, .2), .2) : dirt(), stand.add(VfxMath.polar(.6 + 1.4 * noise(c.seed(), i), i * .9, .2)));
            }
            if (age == RISEN - 2) { c.soundAt(Layer.WARNING, heart, "entity.ravager.roar", 1f, .55f); c.soundAt(Layer.WARNING, heart, "entity.polar_bear.warning", 1f, .6f); }
        }
        private void body(Canvas c, int age, double side, V stand) {
            V ahead = VfxMath.polar(1, side * TURN * smooth(span(age, 2, LANDS + 3)), 0), at; Pose pose;
            if (age < LANDS) {
                double q = age / (double) LANDS;
                at = new V(stand.x() * 1.1, 0, -6.5).lerp(stand, q).add(new V(0, 5.2 * Math.sin(Math.PI * Math.pow(q, .9)), 0)); pose = new Pose(0, 0, .6 - 1.1 * q, .1, .9, 1 - .3 * q);
            } else {
                double up = UP * smooth(span(age, LANDS + 2, RISEN)) * (1 - in(span(age, DROPS, SLAM))), lunge = in(span(age, DROPS, SLAM)), squash = swell(span(age, LANDS - 1, LANDS + 4)) + .6 * swell(span(age, SLAM, SLAM + 6));
                double shiver = up > .7 ? .04 * Math.sin(age * 2.6) : 0;
                // The hind feet stay where they are while the body turns around them.
                at = stand.add(ahead.mul(1.0 * lunge - .72 * SIZE * (1 - Math.cos(up)))).add(new V(0, .72 * SIZE * Math.sin(up) - .22 * squash, 0));
                pose = new Pose(0, 0, up / .7 - .12 * lunge, .45 * up + shiver - .25 * lunge, Math.max(.3, span(age, RISEN - 3, RISEN)) * (1 - .6 * span(age, SLAM + 4, SLAM + 10)), up + .16 * lunge);
            }
            long lost = 0;
            for (int i = 0; i < FALLING.length && i < (age - LEAVES) * 3; i++) {
                lost |= 1L << FALLING[i];
                if (i >= (age - LEAVES - 1) * 3) for (int k = 0; k < 4; k++) {
                    V from = at.add(new V(0, 2.4, 0)).add(ahead.mul(3.4 * i / FALLING.length - 1.6)).add(scatter(c.seed() + i, k).mul(1.1));
                    c.point(Layer.BODY, k == 0 ? Paint.dust(PALE, 1.4f) : Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "brown_wool" : "spruce_wood"), from);
                }
            }
            bear(c, 0, at, Quat.look(ahead), SIZE * out(span(age, 0, 4)), pose, lost);
            if (age == LEAVES) c.soundAt(Layer.BODY, at, "entity.breeze.death", .4f, .6f);
        }
        /** Slabs of earth stand up around the paws and lean away from them. */
        private void crater(Canvas c, int t, V heart) {
            double sunk = in(span(t, 16, 28));
            for (int i = 0; i < SHARDS; i++) {
                double a = (i + .35 * jitter(c.seed(), i)) * Math.PI * 2 / SHARDS, high = 1.1 + 1.0 * noise(c.seed(), i + 10), grown = pop(span(t, 0, 4)) * (1 - sunk), far = 1.1 + (.9 + .7 * noise(c.seed(), i + 20)) * out(span(t, 0, 5));
                if (grown < .03) continue;
                V out = VfxMath.polar(1, a, 0), up = out.mul(.6 + .35 * noise(c.seed(), i + 30)).add(V.UP);
                column(c, 28 + i, i % 3 == 0 ? DARK : DIRT, heart.add(out.mul(far)).sub(up.unit().mul(.35)), up, high * grown, .5 + .3 * noise(c.seed(), i + 40), a);
            }
            debris(c, 59, DIRT, 4, heart, .34, .66, t, .66 * (1 - span(t, 14, 26)) + .01);
            if (t > 0) return;
            c.shake(16);
            c.soundAt(Layer.IMPACT, heart, "entity.generic.explode", 1f, .55f); c.soundAt(Layer.IMPACT, heart, "entity.warden.attack_impact", 1f, .6f); c.soundAt(Layer.BODY, heart, "block.rooted_dirt.break", 1f, .5f);
            wave(c, Layer.IMPACT, ParticleKind.DUST_PLUME, heart.add(new V(0, .2, 0)), 24, .35);
            for (int i = 0; i < 50; i++) c.point(Layer.IMPACT, dirt(), heart.add(VfxMath.polar(CRATER * noise(c.seed(), i), i * .7, .3 + noise(c.seed(), i + 50))));
        }
        /** Four claws run on under the ground and throw up clods, one after another, to the end of the lane. */
        private void tear(Canvas c, int t) {
            double begin = slam + 2.9, room = lane.length - begin, front = front(2, SLAM + t, lane.length, slam), sunk = in(span(t, 17, 29));
            if (room < 1) return;
            for (int k = 0; k < CLAWS; k++) for (int i = 0; i < CLODS; i++) {
                double z = begin + room * (i + .3 + .16 * k % .5) / CLODS, size = (.7 + .42 * noise(c.seed(), k * 9 + i)) * (1 - sunk);
                if (front < z || size < .03) continue;
                // When the claws were here: the clod jumps up and settles half in the ground.
                double since = t - TEAR * Math.clamp((z - slam - CRATER) / Math.max(1, lane.length - slam - CRATER), 0, 1), x = (k - 1.5) / 1.5 * Math.min(lane.width * .38, 1.2 + (z - begin) * .2), hop = swell(span(since, 0, 7));
                c.model(39 + k * CLODS + i, (i + k) % 3 == 0 ? DARK : DIRT, lane.ground(x, z, .12 * size + .7 * hop), size * pop(span(since, -1, 4)), Quat.axis(scatter(c.seed(), k * 9 + i), 1 + k + .5 * hop));
                if (since < 1.5) for (int n = 0; n < 3; n++) c.point(Layer.IMPACT, dirt(), lane.ground(x + .4 * jitter(c.seed() + t, n + k * 3), z, .4 + .5 * n));
                if (since < 1 && k == 1) c.soundAt(Layer.BODY, lane.ground(x, z, 0), "block.rooted_dirt.break", .8f, .6f + .05f * i);
            }
        }
    }
}
