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

/** The three forms: what clings to the back of the player, and the blow each of them opens with. */
final class FormVfx {
    private FormVfx() {}
    private static final Look TONGUE = Look.block("red_terracotta"), FLAME = Look.block("lime_stained_glass"), HEART = Look.block("yellow_stained_glass");

    /** 30 slots, 26 of them used. The head of a wolf as large as a man; it hangs on its neck and is about .6 long at size 1. */
    static void greatWolf(Joint head, int i, double open) {
        head.box(i, HIDE, 0, .04, .1, .34, .3, .32);
        head.edge(i + 1, BARK, 0, .16, .08, .2, .34, -.12);
        head.box(i + 4, BONE, 0, .045, .38, .17, .13, .34);
        head.box(i + 5, HIDE, 0, .115, .34, .1, .05, .3);
        head.box(i + 6, DARK, 0, .09, .55, .1, .07, .05);
        Joint chin = head.to(0, -.05, .16).lift(-.85 * open);
        chin.box(i + 11, BONE, 0, -.04, .2, .14, .06, .36);
        chin.box(i + 12, TONGUE, 0, .0, .19, .08, .025, .28);
        for (int side = -1; side <= 1; side += 2) {
            int k = (side + 1) / 2;
            head.box(i + 2 + k, BARK, side * .17, -.05, .05, .11, .27, .24, Quat.axis(V.UP, -side * .3).mul(Quat.axis(V.FORWARD, side * .2)));
            head.box(i + 7 + k, GLOW, side * .135, .1, .262, .1, .045, .03, Quat.axis(V.FORWARD, side * .4));
            head.ear(i + 9 + k, BARK, side * .12, .24, .0, .22, side * .25);
            head.limb(i + 13 + k * 2, IVORY, new V(side * .06, .0, .5), DOWN, .1, .05, .05, .8);
            head.limb(i + 14 + k * 2, IVORY, new V(side * .06, .0, .5), DOWN, .17, .026, .026);
            chin.limb(i + 19 + k * 2, IVORY, new V(side * .048, -.02, .35), V.UP, .09, .042, .042, .8);
            chin.limb(i + 20 + k * 2, IVORY, new V(side * .048, -.02, .35), V.UP, .145, .022, .022);
            head.limb(i + 25 + k, BARK, new V(side * .1, .08, .04), new V(side * .2, .16, -1), .56, .15, .17, .78);
            head.limb(i + 27 + k, HIDE, new V(side * .11, -.1, .06), new V(side * .16, -.12, -1), .44, .12, .14, .78);
        }
        head.limb(i + 29, SPIRIT, new V(0, .2, .02), new V(0, .12, -1), .62, .08, .08, .78);
    }

    // ---- what a form looks like while it lasts

    /**
     * The animal clings to the back: its head looks over the player's, its paws hang over the shoulders, and it
     * leaves prints. Nothing of it is in front of the camera. The phase of the anchor counts its blows, the value
     * is 1 while the fox still has its trick.
     */
    static final class Cloak extends TrackedEffect {
        private static final int PRINTS = 2, PRINT = 18;
        private record Step(V at, double angle, int born) {}
        private final Shape shape; private final int wait;
        private final Deque<Step> steps = new ArrayDeque<>();
        private V last; private double walked, stride, pace; private int seen, struck = -20, roared = -30; private boolean roaring;
        Cloak(Anchor anchor, Shape shape, int ticks) { this(anchor, shape, ticks, 0); }
        /** It may come a little later, when the animal arrives in its own way first. */
        Cloak(Anchor anchor, Shape shape, int ticks, int wait) { super(anchor, ticks + 6, 6); this.shape = shape; this.wait = wait; seen = anchor.phase; }
        @Override public int sampleBudget() { return 60; }
        /** The head over the player rears up and roars. */
        void roar() { roaring = true; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; struck = age; }
            if (roaring) { roaring = false; roared = age; }
            walk(age);
            double grown = pop(span(age, wait, wait + 9)) * (1 - in(closing)), cry = smooth(span(age, roared + 1, roared + Roar.OPEN)) * (1 - smooth(span(age, roared + 20, roared + 27))), blow = Math.max(swell(span(age, struck - 1, struck + 7)), cry), bob = .035 * Math.sin(age * .16) + .05 * Math.abs(Math.sin(stride)) * pace;
            if (grown > .02) switch (shape) {
                case WOLF -> wolf(c, age, grown, blow, bob, cry);
                case BEAR -> bear(c, age, grown, blow, bob, cry);
                case FOX -> fox(c, age, grown, blow, bob, cry);
            }
            int i = 0;
            for (Step step : steps) {
                double t = age - step.born;
                step(c, 40 + i++ * 4, c.local(step.at), step.angle + turned(c), shape == Shape.BEAR ? .7 : shape == Shape.WOLF ? .46 : .34, SPIRIT, pop(span(t, 0, 4)) * (1 - in(span(t, 9, PRINT))) * (1 - closing));
            }
            if (age == 0) switch (shape) {
                case WOLF -> { c.sound(Layer.IMPACT, "entity.wolf_angry.growl", .8f, .8f); c.sound(Layer.BODY, "entity.wolf.shake", .6f, .8f); }
                case BEAR -> { c.sound(Layer.IMPACT, "entity.polar_bear.warning", .9f, .7f); c.sound(Layer.BODY, "entity.polar_bear.step", .8f, .6f); }
                case FOX -> { c.sound(Layer.IMPACT, "entity.fox.screech", .6f, 1.2f); c.sound(Layer.BODY, "entity.fox.teleport", .6f, 1.3f); }
            }
            if (age == struck) c.sound(Layer.BODY, shape == Shape.WOLF ? "entity.wolf_big.growl" : shape == Shape.BEAR ? "entity.polar_bear.ambient" : "entity.fox.aggro", .45f, shape == Shape.BEAR ? .8f : 1.1f);
        }
        /** Steps are laid where the player really walked, so a standing player leaves none. */
        private void walk(int age) {
            V at = anchor.at(), moved = last == null ? V.ZERO : at.sub(last);
            last = at;
            double way = Math.hypot(moved.x(), moved.z());
            pace += (Math.min(1, way * 4) - pace) * .3; stride += way * 2.4; walked += way;
            steps.removeIf(step -> age - step.born > PRINT);
            if (walked < (shape == Shape.BEAR ? 1.1 : .8) || way < .04 || Math.abs(moved.y()) > .1) return;
            walked = 0;
            if (steps.size() >= PRINTS) steps.removeFirst();
            double angle = Math.atan2(moved.x(), moved.z());
            steps.add(new Step(at.add(VfxMath.polar((age & 1) == 0 ? .2 : -.2, angle + Math.PI / 2, .035)), angle, age));
        }
        /** Step angles are world angles; the canvas turns with the player. */
        private double turned(Canvas c) { V north = c.local(c.origin().add(V.FORWARD)); return Math.atan2(north.x(), north.z()); }

        private void wolf(Canvas c, int age, double grown, double blow, double bob, double cry) {
            Joint neck = new Joint(c, 0, new V(0, 2.2 + bob + .04 * cry, -.62 + .25 * blow - .75 * cry), Quat.axis(LEFT, .12 - .35 * blow), 1.55 * grown * (1 + .6 * cry)).yaw(.12 * Math.sin(age * .07));
            wolfHead(neck, 0, .25 + .75 * Math.max(cry, swell(Math.min(1, blow * 1.2))));
            Joint back = new Joint(c, 0, new V(0, 1.3 + bob, -.46), Quat.IDENTITY, grown);
            back.limb(6, HIDE, new V(0, -.34, .02), new V(0, 1, -.1), .8, .3, .2);
            back.box(7, BARK, 0, .5, -.06, .56, .46, .34, Quat.axis(LEFT, .12));
            back.limb(19, SPIRIT, new V(0, -.28, -.12), new V(0, 1, -.12), .98, .1, .1, Math.PI / 4);
            for (int side = -1; side <= 1; side += 2) {
                int k = (side + 1) / 2; double reach = side < 0 ? blow : 0;
                V shoulder = new V(side * .26, .5, .02), way = new V(side * .22, -.62 + .9 * reach, .5 + .4 * reach).unit();
                back.limb(8 + k * 4, HIDE, shoulder, way, .56, .14, .15);
                V paw = shoulder.add(way.mul(.55));
                back.limb(9 + k * 4, IVORY, paw, new V(0, -.5 + .5 * reach, .7), .13, .13, .04);
            }
            V tail = new V(.35 * Math.sin(age * .2 + stride), -.35 + .5 * pace, -1).unit();
            back.limb(16, BARK, new V(0, -.32, -.05), tail, .62, .15, .15, Math.PI / 4);
        }
        private void bear(Canvas c, int age, double grown, double blow, double bob, double cry) {
            bearHead(new Joint(c, 0, new V(0, 2.28 + bob + .1 * cry, -.95 + .2 * blow - .7 * cry), Quat.axis(LEFT, .16 - .3 * blow), 1.15 * grown * (1 + .6 * cry)).yaw(.1 * Math.sin(age * .05)), 0, .15 + .85 * Math.max(cry, swell(Math.min(1, blow * 1.2))));
            Joint back = new Joint(c, 0, new V(0, 1.3 + bob, -.5), Quat.IDENTITY, grown);
            back.box(10, MANE, 0, .38, -.06, 1.02, .5, .46, Quat.axis(LEFT, .25));
            back.edge(11, FUR, 0, .05, -.1, .62, .5, 1.2);
            for (int side = -1; side <= 1; side += 2) {
                int k = (side + 1) / 2; double reach = side < 0 ? blow : 0, sway = .12 * Math.sin(stride + k * Math.PI);
                V shoulder = new V(side * .56, .42, .04), way = new V(side * .1, -1 + 1.2 * reach, .22 + sway + .7 * reach).unit(), paw = shoulder.add(way.mul(.8));
                back.limb(12 + k * 5, MANE, shoulder, way, .8, .27, .29);
                back.box(13 + k * 5, DARK, paw.x(), paw.y(), paw.z() + .05, .33, .2, .38);
                for (int claw = -1; claw <= 1; claw += 2) back.limb(15 + k * 5 + claw, IVORY, paw.add(new V(claw * .08, -.03, .22)), new V(0, -.5 + .6 * reach, .8), .24, .08, .06);
            }
        }
        private void fox(Canvas c, int age, double grown, double blow, double bob, double cry) {
            foxHead(new Joint(c, 0, new V(0, 2.12 + bob + .02 * cry, -.58 + .2 * blow - .7 * cry), Quat.axis(LEFT, .1 - .3 * blow), 1.5 * grown * (1 + .6 * cry)).yaw(.16 * Math.sin(age * .09)), 0, .1 + .9 * Math.max(cry, swell(Math.min(1, blow * 1.2))));
            Joint back = new Joint(c, 0, new V(0, 1.2 + bob, -.4), Quat.IDENTITY, grown);
            back.limb(7, RUST, new V(0, -.2, 0), new V(0, 1, -.14), 1.0, .26, .2);
            back.limb(8, SNOW, new V(0, .5, .06), new V(0, 1, -.1), .3, .2, .16);
            foxTails(new Joint(c, 0, new V(0, 1.02 + bob, -.46), Quat.axis(LEFT, .25 * pace), 1.75 * grown), 10, age * .22 + stride, .66, .62);
            for (int i = 0; i < 2 && anchor.value > .5; i++) {
                double a = age * .12 + i * Math.PI;
                wisp(c, 17 + i * 3, VfxMath.polar(1.0, a, .85 + .12 * Math.sin(age * .2 + i)), V.UP, .62 * grown, age + i * 7);
            }
        }
    }

    // ---- 狼化身

    /**
     * A great wolf's head shoots past the shoulder of its hunter, swings wide and bites from the side: whoever cast it
     * sees the jaws in profile when they close.
     */
    static final class Maw implements Effect {
        static final int SNAP = 9;
        private static final double SIZE = 3.4, MOUTH = .46 * SIZE;
        private final Frame space; private final Anchor prey;
        /** Space is where the effect stands among the things its anchor follows: the world, or the stage of a demonstration. */
        Maw(Frame space, Anchor prey) { this.space = space; this.prey = prey; }
        @Override public int duration() { return SNAP + 12; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            V goal = space.local(prey.at());
            double side = c.seed() % 2 == 0 ? 1 : -1, far = Math.max(2, goal.length());
            V bite = new V(-side, -.08, -.12).unit();
            V end = goal.sub(bite.mul(MOUTH)), from = new V(side * 2.1, .1, 1.1), a = new V(side * 3, .7, far * .6), b = end.sub(bite.mul(2.2)).add(new V(0, .45, .3));
            double q = in(span(age, -1, SNAP)) * .6 + .4 * span(age, -1, SNAP);
            V at = VfxMath.bezier(from, a, b, end, q), way = q >= 1 ? bite : VfxMath.bezier(from, a, b, end, Math.min(1, q + .06)).sub(at);
            // It turns its face to the prey before it arrives, so the last moments show the open jaws.
            way = way.unit().lerp(bite, smooth(span(age, SNAP - 5, SNAP - 1)));
            double t = age - SNAP, worry = t < 0 ? 0 : Math.sin(t * 1.4) * .22 * (1 - span(t, 0, 9)), grown = out(span(age, -1, 4)) * (1 - in(span(t, 6, 11)));
            double open = t < 0 ? .2 + .8 * smooth(span(age, 1, 6)) : 1 - .92 * span(t, -.5, .5);
            Quat turn = Quat.look(way).mul(Quat.axis(LEFT, t < 0 ? -.28 * open : .12 * swell(span(t, 0, 6)))).mul(Quat.axis(V.FORWARD, worry));
            if (grown > .02) greatWolf(new Joint(c, 0, t < 0 ? at : end.add(bite.mul(.25 * swell(span(t, 0, 4)))), turn, SIZE * grown), 0, open);
            if (t < 0) for (int i = 0; i < 2; i++) c.point(Layer.BODY, Paint.dust(PALE, 1.1f), at.add(scatter(c.seed() + age, i).mul(.5)));
            if (t >= 0) debris(c, 30, RED, 5, goal, .13, .22, t, .19 * (1 - span(t, 6, 11)) + .01);
            if (age == 0) c.sound(Layer.WARNING, "entity.wolf_big.growl", .9f, .55f);
            if (age == 4) c.sound(Layer.BODY, "entity.wolf_angry.growl", .8f, .6f);
            if (t == 0) {
                c.soundAt(Layer.IMPACT, goal, "entity.evoker_fangs.attack", 1f, .6f); c.soundAt(Layer.IMPACT, goal, "block.bone_block.break", .9f, .7f);
                for (int i = 0; i < 14; i++) c.point(Layer.IMPACT, Paint.dust(BLOOD, 1.4f), goal.add(scatter(c.seed(), i).mul(.5)));
            }
            if (t == 4) c.soundAt(Layer.BODY, goal, "entity.wolf.shake", .7f, .7f);
        }
    }

    // ---- 熊化身

    /** 23 slots. A paw of five claws, its wrist on the joint and its fingers forward; the pads show when it is raised, and only then they exist. */
    private static void greatPaw(Joint paw, int i, double curl, boolean raised) {
        paw.box(i, FUR, 0, .12, .02, .86, .34, .7);
        paw.edge(i + 1, FUR, 0, .2, -.1, .42, .8, .12);
        if (raised) paw.box(i + 2, DARK, 0, -.06, .02, .56, .06, .44);
        for (int k = 0; k < 5; k++) {
            double row = k - 2, x = row * .185, z = .42 - .035 * row * row;
            Joint toe = paw.to(x, .1, z).yaw(row * .12).lift(-curl);
            toe.box(i + 3 + k, FUR, 0, 0, .1, .18, .27, .3);
            if (raised) toe.box(i + 8 + k, DARK, 0, -.13, .1, .12, .04, .16);
            toe.limb(i + 13 + k, IVORY, new V(0, .0, .22), new V(0, -.22, 1), .24, .085, .1);
            toe.limb(i + 18 + k, IVORY, new V(0, -.045, .44), new V(0, -.75, 1), .24, .055, .065);
        }
    }
    /**
     * The arm of a bear too large to be seen swings in from the right, across the view of its caster: the paw hangs in
     * the air with its claws spread, crushes the ground and rakes back the way it came.
     */
    static final class Paw implements Effect {
        static final int SLAM = 11;
        private static final V RAISED = new V(-1.9, 1.9, .6);
        private static final Quat ACROSS = Quat.axis(V.UP, 1.2);
        private final double radius;
        Paw(double radius) { this.radius = radius; }
        @Override public int duration() { return SLAM + 31; }
        @Override public void frame(int age, Canvas c) {
            double size = radius, t = age - SLAM, rise = out(span(age, -1, 6)), fall = in(span(age, 7, SLAM)), leave = in(span(t, 6, 12));
            V low = ACROSS.rotate(new V(0, .16 * size, -.1)), back = ACROSS.rotate(new V(0, 0, -1));
            V at = t < 0 ? RAISED.add(new V(-1.4, -1.2, 0).mul(1 - rise)).lerp(low, fall).add(new V(0, .7 * swell(fall), 0))
                    : low.add(new V(0, -.1 * swell(span(t, 0, 4)), 0)).add(back.mul(1.0 * smooth(span(t, 2, 7)))).add(new V(-1.8, 1.6, .5).mul(leave));
            double tilt = t < 0 ? .8 * rise * (1 - fall) - .06 * fall : -.06 + .6 * leave, roll = t < 0 ? .35 * (1 - fall) : 0, grown = size * (.3 + .42 * rise + .28 * fall) * (1 - .8 * leave);
            Quat turn = ACROSS.mul(Quat.axis(V.FORWARD, roll)).mul(Quat.axis(LEFT, -tilt));
            if (leave < 1) {
                greatPaw(new Joint(c, 0, at, turn, grown), 0, t < 0 ? -.35 * rise * (1 - fall) : .1 + .35 * span(t, 2, 7), t < 0);
                V joint = at.add(turn.rotate(new V(0, .13, -.22).mul(grown))), way = new V(-1, .62 - .5 * rise * (1 - fall), .12).unit();
                for (int i = 0; i < 3; i++) column(c, 23 + i, i < 2 ? MANE : FUR, joint.add(way.mul((i * .42 - .12) * grown)), way, .5 * grown, (.47 - .13 * i) * grown, i * .5);
            }
            // What stays in the ground when the paw has gone.
            if (t >= 1) {
                double stay = 1 - in(span(t, 20, 30));
                if (t >= 5) track(c, 30, new V(0, .03, 0), 1.2, size * 1.25, DIRT, stay);
                for (int k = 0; k < 4; k++) {
                    double long_ = 1.5 * smooth(span(t, 2, 8)) * stay, x = (k - 1.5) * .34 * size;
                    if (long_ > .05) c.model(36 + k, DARK, ACROSS.rotate(new V(x, .035, size * .9 - long_ / 2)), new V(.1 * stay, .04, long_), ACROSS.mul(Quat.axis(V.UP, x * .06)));
                }
            } else if (age > 2) for (int i = 0; i < 4; i++) c.point(Layer.WARNING, Paint.dust(EARTH, 1.2f), VfxMath.polar(radius, age * .6 + i * Math.PI / 2, .1));
            if (t >= 0 && t < 16) debris(c, 40, DIRT, 6, V.ZERO, .17 + .03 * radius, .42, t, .34 * (1 - span(t, 9, 16)) + .01);
            if (age == 0) c.sound(Layer.WARNING, "entity.polar_bear.warning", 1f, .6f);
            if (age == 8) c.sound(Layer.BODY, "entity.player.attack.sweep", .8f, .5f);
            if (t == 0) {
                c.sound(Layer.IMPACT, "entity.ravager.step", 1f, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .5f, .8f); c.sound(Layer.BODY, "block.rooted_dirt.break", 1f, .6f);
                wave(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .1, 0), 18, .22);
                for (int i = 0; i < 16; i++) c.point(Layer.IMPACT, dirt(), VfxMath.polar(radius * noise(c.seed(), i), i * .8, .2));
            }
            if (t == 3) c.sound(Layer.BODY, "block.gravel.hit", .8f, .6f);
        }
    }

    // ---- 靈狐化身

    /** 3 slots. A fox fire: a pale heart in two tongues of flame that stream away from its course. */
    static void wisp(Canvas c, int slot, V at, V up, double size, double time) {
        if (size < .03) return;
        c.model(slot, SPIRIT, at, .17 * size, Quat.axis(new V(1, 1, 1), time * .2));
        for (int i = 0; i < 2; i++) {
            double flick = .85 + .2 * Math.sin(time * .9 + i * 2);
            V foot = at.add(up.unit().mul((.03 + i * .2) * size * flick)).add(new V(Math.sin(time * .5 + i) * .03 * i, 0, Math.cos(time * .43 + i) * .03 * i).mul(size));
            c.model(slot + 1 + i, i == 0 ? HEART : FLAME, foot, new V(.3 - .11 * i, .38 + .02 * i, .3 - .11 * i).mul(size * flick), Quat.stand(up).mul(Quat.axis(V.UP, Math.PI / 4 + time * .07 * (i + 1))));
        }
    }
    /** All fires of one cast. Anchors in phase 0 hang, in phase 1 fly; an ended one bursts where it is. */
    static final class Foxfires implements Effect {
        private final Frame space; private final List<Anchor> flames; private final int duration; private final int[] ended;
        Foxfires(Frame space, List<Anchor> flames, int duration) { this.space = space; this.flames = flames; this.duration = duration; ended = new int[flames.size()]; }
        @Override public int duration() { return duration; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public int sampleBudget() { return 120; }
        @Override public boolean done(int age) { for (int at : ended) if (at == 0 || age - at < 10) return false; return true; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < flames.size(); i++) {
                Anchor flame = flames.get(i);
                V at = space.local(flame.at());
                if (flame.ended() && ended[i] == 0) {
                    ended[i] = Math.max(1, age);
                    for (int k = 0; k < 7; k++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.COPPER_FLAME, scatter(c.seed() + i, k), .12), at);
                    c.soundAt(Layer.BODY, at, "block.candle.extinguish", .6f, 1.4f);
                }
                if (ended[i] > 0) {
                    double t = age - ended[i];
                    for (int k = 0; k < 3 && t < 8; k++) c.model(i * 3 + k, k == 0 ? SPIRIT : FLAME, at.add(scatter(c.seed() + i, k).mul(.09 * t)), .18 * (1 - t / 8) + .01, Quat.axis(V.UP, t * .5 + k));
                    continue;
                }
                double grown = pop(span(age, i * 1.2, i * 1.2 + 5));
                V up = V.UP;
                if (flame.phase == 1 && flame.direction() != null) up = space.local(space.origin().sub(flame.direction())).add(new V(0, .35, 0));
                if (age >= i * 1.2) wisp(c, i * 3, at.add(new V(0, flame.phase == 0 ? .06 * Math.sin(age * .25 + i) : 0, 0)), up, grown, age + i * 5);
                if (flame.phase == 1) c.point(Layer.BODY, Paint.of(ParticleKind.COPPER_FLAME), at);
            }
            if (age == 1) c.sound(Layer.BODY, "entity.breeze.wind_burst", .25f, 1.8f);
        }
    }
    /** A spirit fox runs the curve two steps ahead of the player and is gone at its end. */
    static final class Dash implements Effect {
        private static final int AHEAD = 3;
        private final List<V> way;
        Dash(List<V> way) { this.way = way; }
        private V on(double t) {
            if (t <= 0) return way.getFirst().mul(Math.max(0, 1 + t));
            int i = Math.min(way.size() - 1, (int) t);
            return i + 1 >= way.size() ? way.getLast() : way.get(i).lerp(way.get(i + 1), t - i);
        }
        @Override public int duration() { return way.size() + 12; }
        @Override public void frame(int age, Canvas c) {
            double t = Math.min(age + AHEAD - 1, way.size() - 1), over = Math.max(0, age + AHEAD - 1 - (way.size() - 1));
            V at = on(t), heading = on(t).sub(on(t - 1));
            if (heading.length() < .01) heading = V.FORWARD;
            double grown = 1.5 * out(span(age, 0, 3)) * (1 - in(span(over, 2, 10)));
            V leap = heading.unit().mul(over * .3).add(new V(0, swell(span(over, 0, 10)) * 1.1, 0));
            if (grown > .03) Beasts.fox(c, 0, at.add(leap), Quat.look(new V(heading.x(), 0, heading.z())), grown, over > 0 ? Pose.leap(.45 - .09 * over, .3) : Pose.gallop(age * 1.15), FOX_STREAKING);
            // Three bright streaks follow its tails along the curve.
            for (int k = 0; k < 3; k++) for (int s = 0; s < 3; s++) {
                double a = t - 1.2 - s * 1.9, b = a - 2.1, high = .75 + (k == 1 ? .3 : 0) + .1 * Math.sin(age * .6 + k), fade = (1 - s / 3.5) * (1 - span(over, 0, 5));
                if (a < -1 || fade <= .02) continue;
                V p = on(a).add(new V(0, high, 0)), q = on(b).add(new V(0, high - .06, 0));
                V across = new V(q.z() - p.z(), 0, p.x() - q.x()).unit().mul((k - 1) * .3);
                if (p.sub(q).length() > .05) c.beam(20 + k * 4 + s, s == 0 ? SPIRIT : k == 1 ? HEART : FLAME, p.add(across), q.add(across), .12 * fade);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.fox.teleport", .7f, 1f); c.sound(Layer.IMPACT, "entity.breeze.slide", .5f, 1.4f); }
        }
    }
    /** The blow meets only a fox that is already leaping away. */
    static final class Dodge implements Effect {
        private final double side;
        Dodge(double side) { this.side = side; }
        @Override public int duration() { return 16; }
        @Override public void frame(int age, Canvas c) {
            double q = out(span(age, 0, 12)), grown = 1.7 * (1 - in(span(age, 6, 15)));
            V at = new V(side * 2.6 * q, 1.1 * Math.sin(Math.PI * Math.min(1, age / 12.0)), -1.2 * q);
            if (grown > .03) Beasts.fox(c, 0, at, Quat.look(new V(side, 0, -.45)), grown, Pose.leap(.5 - q, .6), 0);
            for (int i = 0; i < 3; i++) {
                double t = span(age, i, 12 + i);
                if (t < 1) wisp(c, 20 + i * 3, VfxMath.polar(.5 + .9 * out(t), i * Math.PI * 2 / 3 + .5, .5 + .9 * t), V.UP, .8 * (1 - in(t)), age + i * 4);
            }
            if (age == 0) {
                c.sound(Layer.IMPACT, "entity.fox.screech", .8f, 1.5f); c.sound(Layer.IMPACT, "entity.fox.teleport", .8f, 1.6f);
                for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.COPPER_FLAME, VfxMath.polar(1, i * Math.PI / 6, .3), .12), new V(0, .9, 0));
            }
        }
    }

    // ---- 原始怒吼

    /** Toothed waves of sound roll out across the ground. Who wears a form roars with its head; everybody else has that of a bear for a moment. */
    static final class Roar implements Effect {
        static final int OPEN = 6, RUN = 11;
        static final double ANGLE = 85;
        private static final int WAVES = 3, SEGMENTS = 8;
        private final Shape form; private final double range;
        /** Without a form the shape is null. */
        Roar(Shape form, double range) { this.form = form; this.range = range; }
        /** How far the first wave has come after so many ticks, as a share of the range. */
        static double front(double t) { return out(span(t, -1, RUN)) * .6 + .4 * span(t, -1, RUN); }
        @Override public int duration() { return OPEN + RUN + 12; }
        @Override public void frame(int age, Canvas c) {
            Shape shape = form == null ? Shape.BEAR : form;
            double rise = pop(span(age, 0, 6)), gone = in(span(age, 21, 28)), open = smooth(span(age, 3, OPEN + 1)) * (1 - smooth(span(age, 18, 23))), shiver = open * .05 * Math.sin(age * 2.7);
            Joint head = new Joint(c, 0, new V(shiver, 2.3 + .2 * rise, -1.1 + .25 * open), Quat.axis(LEFT, .5 * span(age, 0, 3) * (1 - open) - .28 * open), 1.9 * rise * (1 - gone));
            if (form == null && head.size() > .05) bearHead(head, 0, open);
            double half = Math.toRadians(ANGLE / 2);
            for (int w = 0; w < WAVES; w++) {
                double t = age - OPEN - w * 3, q = front(t), far = .9 + (range - .9) * q, fade = 1 - in(span(t, RUN - 3, RUN + 3));
                if (t < 0 || fade <= 0) continue;
                double high = Math.min(2.6, .7 + far * .28), wide = (.2 - .03 * w) * fade;
                V previous = null;
                for (int s = 0; s <= SEGMENTS; s++) {
                    double u = s / (double) SEGMENTS, a = -half + 2 * half * u, tooth = (s % 2 == 0 ? -.09 : .09) * Math.min(1, far / 3);
                    V p = VfxMath.polar(far * (1 + tooth), a, .12 + high * Math.pow(Math.sin(Math.PI * Math.clamp(u, .02, .98)), .7) * (1 + tooth * 2));
                    if (previous != null) c.beam(12 + w * SEGMENTS + s - 1, w % 2 == 0 ? IVORY : SPIRIT, previous, p, wide * (.4 + .95 * Math.sin(Math.PI * (u - .5 / SEGMENTS))));
                    previous = p;
                }
                if (t < RUN) for (int k = 0; k < 5; k++) {
                    double a = half * jitter(c.seed() + age * 7L + w, k);
                    c.point(Layer.BODY, k % 2 == 0 ? dirt() : Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, a, .15), .12), VfxMath.polar(far, a, .15));
                }
            }
            if (age == 0) c.sound(Layer.WARNING, shape == Shape.WOLF ? "entity.wolf_big.growl" : shape == Shape.FOX ? "entity.fox.aggro" : "entity.polar_bear.warning", .9f, .6f);
            if (age == OPEN) {
                c.sound(Layer.IMPACT, "entity.ravager.roar", 1f, shape == Shape.BEAR ? .7f : shape == Shape.WOLF ? .95f : 1.3f);
                c.sound(Layer.IMPACT, shape == Shape.FOX ? "entity.fox.screech" : "entity.polar_bear.warning", .9f, .55f);
            }
        }
    }
}
