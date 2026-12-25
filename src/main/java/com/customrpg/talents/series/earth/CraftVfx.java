package com.customrpg.talents.series.earth;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.earth.EarthVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills with several presses look like: a stone on the way over a shoulder, a rammer and its ring, the ox under the ground. */
final class CraftVfx {
    private CraftVfx() {}
    private static final Look POLE = Look.block("stripped_spruce_wood"), DARK = Look.block("polished_deepslate");

    // ---- the thrown stone

    /**
     * A stone comes out of the ground, swings past its owner's side and hangs behind the shoulder, where he does not see it.
     * The anchor's value is the size of his body. The aim says where the stone would land; its phase 0 hides that.
     */
    static final class Haul extends TrackedEffect {
        static final int READY = 8;
        private static final double SMALL = .74;
        private final Anchor aim; private final Kind kind; private final V pit; private final double radius;
        Haul(Anchor body, Anchor aim, Kind kind, V pit, double radius, int ticks) { super(body, ticks + 1, 1); this.aim = aim; this.kind = kind; this.pit = pit; this.radius = radius; }
        @Override public double extent() { return 30; }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            Frame frame = Frame.facing(anchor.at(), anchor.direction() == null ? V.FORWARD : anchor.direction(), 0);
            double body = anchor.value, go = smooth(span(age, 0, READY)), size = 1 + (SMALL - 1) * go, tall = Standing.height(kind) * size;
            V start = frame.local(pit).add(new V(0, tall / 2, 0)), hold = new V(1.0, 1.35 + .05 * Math.sin(age * .16), -1.25).mul(body), side = new V(2.7, 1.9, start.z() * .4);
            V heart = VfxMath.bezier(start, start.add(new V(0, 1.6, 0)), side, hold, go), axis = lean(new V(-.5, 0, .85), 1.15 * go + .05 * Math.sin(age * .11));
            solid(c, Quat.IDENTITY, heart, kind, 7, heart.sub(axis.mul(tall / 2)), axis, size, age < 3 ? 1 : 0);
            // Its shadow, and crumbs that keep falling off.
            if (go >= 1) c.model(12, DARK, new V(hold.x(), .02, hold.z()), new V(1.1, .03, .8), Quat.axis(V.UP, .4));
            for (int i = 0; i < 2; i++) {
                double fall = (age * .09 + i * .5) % 1;
                c.model(13 + i, ROCKS[i], heart.add(new V(.25 - .5 * i, -.3 - 1 * in(fall), .1)), .15 * (1 - fall * .5), Quat.axis(scatter(3, i), age * .3));
            }
            if (age == 0) { c.soundAt(Layer.IMPACT, start, "block.deepslate.break", 1f, .5f); c.soundAt(Layer.WARNING, start, "entity.warden.dig", .5f, .8f); dust(c, frame.local(pit), "packed_mud", 14, .7); }
            if (age == READY) { c.sound(Layer.BODY, "block.heavy_core.place", 1f, .6f); c.sound(Layer.BODY, "entity.player.attack.strong", .3f, .5f); }
            if (aim.phase > 0 && age > 1) goal(age, frame, c);
        }
        /** A broken ring of low clods. It turns with the world, not with whoever aims. */
        private void goal(int age, Frame frame, Canvas c) {
            double grow = pop(span(age, 2, 9));
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4 + age * .03;
                V at = frame.local(aim.at().add(VfxMath.polar(radius, a, 0))), out = at.sub(frame.local(aim.at())).unit();
                stand(c, 20 + i, i % 2 == 0 ? SEAM : TUFF, at, lean(out, -.6), out, .62 * grow, .34 * grow, .16);
            }
        }
    }
    /** The stone in the air, turning over heavily. It starts where it hung and joins its true way within a few ticks. */
    static final class Thrown extends TrackedEffect {
        static final double PULL = .075;
        private static final int JOIN = 4;
        private final Kind kind; private final int time;
        Thrown(Anchor shot, Kind kind, int time) { super(shot, time + 42, 1); this.kind = kind; this.time = time; }
        @Override public double extent() { return 26; }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            double tall = Standing.height(kind) * .85, join = 1 - out(span(age, 0, JOIN));
            V heart = new V(.1, -.9, -1.6).mul(join);
            solid(c, Quat.axis(LEFT, 1.1 + age * Math.PI * 2 / Math.max(12, time)), heart, kind, 7, heart.sub(new V(0, tall / 2, 0)), V.UP, .85, 0);
            for (int i = 0; i < 4; i++) {
                double back = .7 + .55 * i, size = .3 - .055 * i;
                if (age > i + 1) c.model(12 + i, ROCKS[i], heart.add(new V(.35 * jitter(c.seed(), i), .3 * jitter(c.seed(), i + 5), -back)), size, Quat.axis(scatter(c.seed(), i), age * .35));
            }
            dust(c, heart.add(new V(0, 0, -.8)), "tuff", 2, .4);
            if (age == 0) { c.sound(Layer.WARNING, "item.mace.smash_air", 1f, .5f); c.sound(Layer.BODY, "entity.iron_golem.attack", .7f, .6f); }
        }
    }
    /** The ground jumps up in a ring where a stone comes down. A raw lump breaks; a real stone stays, and that is another effect. */
    static final class Crash implements Effect {
        private final double radius; private final boolean breaks;
        Crash(double radius, boolean breaks) { this.radius = radius; this.breaks = breaks; }
        @Override public int duration() { return 26; }
        @Override public int sampleBudget() { return 100; }
        @Override public void frame(int age, Canvas c) {
            upheaval(c, 0, 10, radius, .85, .2, age);
            double lit = 1 - in(span(age, 6, 22)), reach = out(span(age, -1, 4));
            for (int i = 0; i < 5; i++) if (lit > .05) {
                double a = i * Math.PI * .4 + .5 + .2 * jitter(c.seed(), i);
                V knee = VfxMath.polar(radius * .5 * reach, a + .2, .04);
                c.beam(12 + i * 2, SEAM, VfxMath.polar(.25, a, .04), knee, .13 * lit); c.beam(13 + i * 2, SEAM, knee, VfxMath.polar(radius * .95 * reach, a, .04), .07 * lit);
            }
            if (breaks) for (int i = 0; i < 7; i++) {
                V way = scatter(c.seed(), i + 40); way = new V(way.x(), Math.abs(way.y()) * .7 + .35, way.z());
                V at = new V(0, .5, 0).add(way.mul(2 * out(span(age, -1, 9)))).sub(new V(0, .012 * age * age, 0));
                double size = (.72 - .06 * i) * (1 - in(span(age, 6, 20)));
                if (size > .04 && at.y() > -.4) c.model(24 + i, ROCKS[i % 5], at, new V(size, size * 1.2, size), Quat.axis(scatter(c.seed(), i + 60), age * .25 + i));
            }
            if (age == 0) {
                dust(c, V.ZERO, "tuff", 20, radius * .7); burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .2, 0), 14, .17);
                c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", .9f, .6f); c.sound(Layer.IMPACT, "block.deepslate.break", 1f, .5f);
                if (breaks) c.sound(Layer.IMPACT, "block.dripstone_block.break", .8f, .6f);
            }
        }
    }
    /** A body that was thrown hits the ground or another one: a dent and a few clods. */
    static final class Thud implements Effect {
        @Override public int duration() { return 18; }
        @Override public void frame(int age, Canvas c) {
            upheaval(c, 0, 6, .95, .55, .3, age);
            if (age == 0) { dust(c, new V(0, .3, 0), "packed_mud", 12, .7); c.sound(Layer.IMPACT, "item.mace.smash_ground", .8f, .7f); c.sound(Layer.IMPACT, "block.mud_bricks.break", .9f, .5f); }
        }
    }

    // ---- the rammer

    /** What the combat clock tells the rammer: another ring begins, a blow falls, on the beat or beside it. */
    static final class Beat {
        final double[] radii; int stage, rings, blows; boolean met;
        Beat(double[] radii) { this.radii = radii.clone(); }
        void ring(int stage) { this.stage = stage; rings++; }
        void strike(boolean met) { this.met = met; blows++; }
    }
    /**
     * A stone rammer with four handles, as it was used for walls of earth. It rises while a ring of slabs closes, and falls
     * when its owner says so. The ring is the formwork: eight boards that close on eight posts, far enough from his feet to be seen past an enemy.
     */
    static final class Rammer extends TrackedEffect {
        static final int RING = 18, DROP = 2;
        private static final int TAIL = 14, POSTS = 8;
        private static final double POST = 2.5, FAR = 6;
        private final Beat beat; private int rings, blows, began, struck = -100, stage; private boolean met; private double height;
        Rammer(Anchor body, Beat beat) { super(body, 3 * (RING + 14) + TAIL, TAIL); this.beat = beat; }
        @Override public int sampleBudget() { return 140; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (beat.rings != rings) { rings = beat.rings; began = age; }
            if (beat.blows != blows) { blows = beat.blows; struck = age; met = beat.met; stage = beat.stage; }
            int t = age - began; double blow = age - struck; boolean falling = struck >= began;
            // Two ticks early: that long the client needs to move everything where it belongs.
            double close = span(t, 0, RING - 2), left = 1 - in(closing);
            if (!falling && closing == 0) {
                if (t == 6 || t == 12) c.sound(Layer.WARNING, "block.note_block.basedrum", .45f, .8f);
                if (t == RING - 1) c.sound(Layer.WARNING, "block.note_block.hat", .6f, .9f);
            }
            ring(t, close, falling, blow, left, c);
            weight(falling ? Math.max(0, height * (1 - in(span(blow, 0, DROP)))) : (height = .12 + 1.05 * smooth(close)), close >= 1 && !falling, blow, closing, age, c);
            if (blow == DROP) land(c);
            if (met) upheaval(c, 30, 8 + stage * 2, beat.radii[stage], .55 + .4 * stage, stage * .4, blow - DROP);
        }
        private void ring(int t, double close, boolean falling, double blow, double left, Canvas c) {
            boolean now = close >= 1 && !falling; double hop = met ? swell(span(blow, DROP, DROP + 6)) : 0, sink = falling && !met ? in(span(blow, 0, 8)) : 0, up = Math.min(1, out(span(t + (rings > 1 ? 9 : 0), 0, 6))) * left * (1 - sink);
            for (int i = 0; i < POSTS; i++) {
                double a = Math.PI / 8 + i * Math.PI / 4; V out = VfxMath.polar(1, a, 0);
                stand(c, i, now || hop > .3 ? SEAM : CARVED, out.mul(POST).add(new V(0, .5 * hop, 0)), V.UP, out, .3 * up, .55 * up, .3 * up);
                double far = FAR + (POST + .3 - FAR) * close, size = Math.min(1, out(span(t, -1, 4))) * left * (falling ? 1 - out(span(blow, 0, 4)) : 1);
                stand(c, POSTS + i, now ? SEAM : POLE, out.mul(far), lean(out, -.12), out, 1.05 * size, .6 * size, .14);
            }
        }
        /** Trunk, foot, collar and two crossed pairs of handles; off the beat it topples. */
        private void weight(double high, boolean ready, double blow, double closing, int age, Canvas c) {
            double size = .9 * pop(span(age, -1, 5)) * (1 - in(span(closing, .4, 1))), tip = met || blow > 50 ? 0 : 1.2 * in(span(blow, DROP, DROP + 8)), shiver = ready ? .02 * Math.sin(age * 2.6) : 0;
            if (size < .03) return;
            V foot = new V(-1.55 + shiver, high, 1.75), axis = lean(new V(-1, 0, .2), tip);
            stand(c, 20, DARK, foot, axis, V.FORWARD, .82 * size, .24 * size, .82 * size);
            stand(c, 21, TUFF, foot.add(axis.mul(.2 * size)), axis, V.FORWARD, .66 * size, .62 * size, .66 * size);
            stand(c, 22, ready ? SEAM : CARVED, foot.add(axis.mul(.74 * size)), axis, V.FORWARD, .76 * size, .16 * size, .76 * size);
            stand(c, 23, POLE, foot.add(axis.mul(.85 * size)), axis, V.FORWARD, .16 * size, .62 * size, .16 * size);
            V left = axis.cross(V.FORWARD).unit();
            c.beam(24, POLE, foot.add(axis.mul(1.3 * size)).sub(left.mul(.55 * size)), foot.add(axis.mul(1.3 * size)).add(left.mul(.55 * size)), .11 * size);
            c.beam(25, POLE, foot.add(axis.mul(1.16 * size)).sub(V.FORWARD.mul(.55 * size)), foot.add(axis.mul(1.16 * size)).add(V.FORWARD.mul(.55 * size)), .11 * size);
        }
        private void land(Canvas c) {
            V foot = new V(-1.55, 0, 1.75);
            if (!met) { dust(c, foot, "packed_mud", 8, .6); c.sound(Layer.IMPACT, "block.decorated_pot.fall", 1f, .5f); c.sound(Layer.IMPACT, "block.mud.break", 1f, .5f); return; }
            dust(c, V.ZERO, stage == 2 ? "mud_bricks" : "packed_mud", 12 + stage * 8, beat.radii[stage]); burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, foot, 8 + stage * 5, .14 + .05 * stage);
            float pitch = new float[]{.7f, .94f, 1.4f}[stage];
            c.sound(Layer.IMPACT, "block.note_block.bass", 1f, pitch); c.sound(Layer.IMPACT, "block.note_block.basedrum", 1f, pitch);
            c.sound(Layer.IMPACT, stage == 2 ? "item.mace.smash_ground_heavy" : "item.mace.smash_ground", .8f, .6f + .1f * stage);
        }
    }

    // ---- the ox

    /** Under the ground sleeps an ox of earth. Only its back shows, it breathes. Then it turns over, kicks, shakes its head at whoever woke it and goes home. */
    static final class Ox extends TrackedEffect {
        /** Counted from the call: when it comes down, when its head shows, when it is gone. */
        static final int HIT = 8, GONE = 42;
        /** How far from its middle the head comes up. */
        static final double FRONT = 2.35;
        private static final int TAIL = 50, HEAD = 15;
        private final double radius; private final int sleep; private double ripe;
        Ox(Anchor anchor, double radius, int sleep, int ticks) { super(anchor, ticks + TAIL, TAIL); this.radius = radius; this.sleep = sleep; }
        @Override public int sampleBudget() { return 140; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing == 0) { asleep(age, c); return; }
            double t = closing * TAIL - 1;
            double roll = Math.PI * smooth(span(t, 2, HIT)) + Math.PI * smooth(span(t, HEAD - 2, HEAD + 8)), up = -.2 + 1.5 * swell(span(t, 0, HIT + 1)) - 2 * in(span(t, HEAD - 1, HEAD + 10));
            Quat turn = Quat.axis(V.FORWARD, roll);
            torso(c, turn, new V(0, up, 0), 1, t < HIT ? 1 : 0, 0, up > -1.9);
            double shown = swell(span(roll, .5, Math.PI * 2 - .5));
            if (shown > .1) for (int i = 0; i < 4; i++) {
                // They kick at the sky.
                double kick = .5 * Math.sin(t * 1.1 + i * 2.2); V hip = new V(i % 2 == 0 ? .5 : -.5, -.45, i < 2 ? .85 : -.85), leg = new V(.12 * (i % 2 == 0 ? 1 : -1), -1, kick);
                V from = new V(0, up, 0).add(turn.rotate(hip)), way = turn.rotate(leg.unit());
                stand(c, 10 + i, PACKED, from, way, V.FORWARD, .38, .85, .38); stand(c, 14 + i, DARK, from.add(way.mul(.8)), way, V.FORWARD, .42, .26, .42);
            }
            upheaval(c, 40, 13, radius, 1.5, .1, t - HIT);
            if (t < 10) rim(1, 0, span(t, 0, 10), c);
            if (t >= HEAD && t < GONE + 2) head(t - HEAD, c);
            if (t == 0) { c.sound(Layer.WARNING, "entity.warden.dig", .8f, .5f); c.sound(Layer.WARNING, "entity.cow.hurt", .7f, .5f); }
            if (t < HIT && t % 2 == 0) dust(c, V.ZERO, "packed_mud", 6, 1.8);
            if (t == HIT) {
                dust(c, V.ZERO, "mud_bricks", 36, radius); burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .2, 0), 22, .24);
                c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1f, .5f); c.sound(Layer.IMPACT, "block.deepslate.break", 1f, .5f); c.sound(Layer.IMPACT, "entity.ravager.step", 1f, .5f);
            }
        }
        /** The ground breathes. When the ox has slept enough its spine glows. */
        private void asleep(int age, Canvas c) {
            double come = out(span(age, 0, 12)), breath = Math.sin(age * .13), slept = span(age, 0, sleep);
            ripe += ((slept >= 1 ? 1 : 0) - ripe) * .2;
            torso(c, Quat.IDENTITY, new V(0, -1.75 + come * (1.25 + .3 * slept) + .07 * breath, 0), 1 + .035 * breath, ripe, .35 * Math.max(0, Math.sin(age * .09)) * Math.sin(age * .8), true);
            rim(come, breath, 0, c);
            if (age == 0) { dust(c, V.ZERO, "packed_mud", 16, 1.6); c.sound(Layer.WARNING, "block.mud.break", 1f, .5f); c.sound(Layer.BODY, "entity.cow.ambient", .8f, .5f); }
            if (age == sleep) { c.sound(Layer.WARNING, "block.bell.resonate", .4f, .7f); c.sound(Layer.WARNING, "entity.cow.ambient", .7f, .6f); }
            if (age > 0 && age % 48 == 24) { c.sound(Layer.DECORATION, "entity.sniffer.idle", .6f, .5f); c.point(Layer.DECORATION, Paint.of(ParticleKind.POOF), new V(0, .3, 1.7)); }
        }
        /** 9 slots from 20: the clods around the hole. They fly when it gets up. */
        private static void rim(double come, double breath, double flown, Canvas c) {
            for (int i = 0; i < 9; i++) {
                double a = i * Math.PI * 2 / 9, small = come * (1 - in(flown)); V out = VfxMath.polar(1, a, 0), at = new V(out.x() * 1.35, -.14 + .05 * breath, out.z() * 1.95).add(out.mul(2.2 * flown)).add(new V(0, 3.4 * flown * (1 - flown), 0));
                stand(c, 20 + i, i % 2 == 0 ? MUD : PACKED, at, lean(out, .75 - .1 * breath + 4 * flown), out, .8 * small, .42 * small, .3);
            }
        }
        /** 9 slots: barrel, shoulders, rump, a spine of plates and a tail with a mind of its own. */
        private static void torso(Canvas c, Quat turn, V heart, double wide, double hot, double tail, boolean shown) {
            if (!shown) return;
            piece(c, turn, heart, 0, PACKED, new V(0, 0, 0), new V(1.75 * wide, 1.35, 2.5));
            piece(c, turn, heart, 1, BRICK, new V(0, .22, .8), new V(1.5 * wide, 1.35, 1.0));
            piece(c, turn, heart, 2, RAW, new V(0, .1, -.95), new V(1.55 * wide, 1.25, .8));
            for (int i = 0; i < 4; i++) piece(c, turn, heart, 3 + i, hot > .5 ? SEAM : i % 2 == 0 ? CARVED : DRIP, new V(0, (i == 0 ? .95 : .78 - .04 * i) + .04 * hot, .95 - i * .62), new V(.36, .34, .44));
            V root = new V(0, .45, -1.35), end = root.add(new V(.8 * tail, .2 + .5 * Math.abs(tail), -.6));
            V a = heart.add(turn.rotate(root)), b = heart.add(turn.rotate(end));
            c.beam(7, PACKED, a, b, .16); c.model(8, Look.block("muddy_mangrove_roots[axis=y]"), b, .3, turn.mul(Quat.axis(V.UP, .7)));
        }
        private static void piece(Canvas c, Quat turn, V heart, int slot, Look look, V at, V size) { c.model(slot, look, heart.add(turn.rotate(at)), size, turn); }
        /** 14 slots from 21. It rises at the front end, looks round, shakes the dirt off, snorts and sinks. */
        private static void head(double t, Canvas c) {
            double up = pop(span(t, 0, 6)), down = in(span(t, 20, GONE - HEAD)), shake = .5 * Math.sin(t * 1.35) * swell(span(t, 6, 17)), nod = -.15 + .35 * swell(span(t, 16, 22));
            Quat turn = Quat.axis(V.UP, -1.15 * smooth(span(t, 2, 7)) + shake).mul(Quat.axis(V.FORWARD, shake * .5)).mul(Quat.axis(LEFT, nod));
            V heart = new V(0, -1.3 + 2.35 * up - 2.9 * down, FRONT);
            stand(c, 21, BRICK, new V(0, heart.y() - 1.7, FRONT - .25), lean(V.FORWARD, .15), V.FORWARD, .85, 1.7, .75);
            piece(c, turn, heart, 22, BRICK, V.ZERO, new V(.86, .8, .95));
            piece(c, turn, heart, 23, PACKED, new V(0, -.17, .65), new V(.62, .5, .5));
            piece(c, turn, heart, 24, RAW, new V(0, .36, -.02), new V(.5, .24, .7));
            for (int side = -1; side <= 1; side += 2) {
                int s = side < 0 ? 0 : 1;
                piece(c, turn, heart, 25 + s, DARK, new V(side * .15, -.14, .9), new V(.13, .13, .06));
                piece(c, turn, heart, 27 + s, SEAM, new V(side * .42, .12, .3), new V(.08, .17, .2));
                piece(c, turn.mul(Quat.axis(V.FORWARD, side * -.35)), heart, 29 + s, PACKED, new V(side * .62, .06, -.2), new V(.42, .12, .26));
                V at = new V(side * .34, .34, -.12); V[] ways = {new V(side * 1, .25, 0), new V(side * .55, .85, .1), new V(side * -.25, 1, .2)};
                for (int i = 0; i < 3; i++) {
                    V next = at.add(ways[i].unit().mul(.42 - .04 * i));
                    c.beam(31 + s * 3 + i, i == 2 ? TIP : DRIP, heart.add(turn.rotate(at)), heart.add(turn.rotate(next.add(ways[i].unit().mul(.06)))), .28 - .07 * i);
                    at = next;
                }
            }
            if (t == 0) { c.soundAt(Layer.BODY, heart, "block.mud_bricks.break", 1f, .5f); dust(c, new V(0, 0, FRONT), "packed_mud", 14, .8); }
            if (t == 7) c.soundAt(Layer.BODY, heart, "entity.cow.ambient", 1f, .5f);
            if (t >= 6 && t < 17 && t % 2 == 0) dust(c, heart, "packed_mud", 4, .8);
            if (t == 17) { c.soundAt(Layer.BODY, heart, "entity.horse.breathe", 1f, .5f); for (int i = 0; i < 6; i++) c.point(Layer.BODY, Paint.of(ParticleKind.POOF), heart.add(turn.rotate(new V((i % 2 == 0 ? .2 : -.2), -.15, 1.05 + i * .1)))); }
        }
    }
}
