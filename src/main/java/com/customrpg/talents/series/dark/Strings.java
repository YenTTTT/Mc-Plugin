package com.customrpg.talents.series.dark;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.dark.DarkVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** A marionette: a shadow hand high above an enemy holds a wooden cross, and four taut threads lead down to its head, its back and two black mittens. */
final class Strings extends TrackedEffect {
    /** Ticks until the threads hold, from the lifting of a mitten to its blow, and of the throw: the jerk and the flight. */
    static final int BIND = 8, SWING = 6, PULL = 4, FLY = 8;
    /** Phases of the anchor beyond the numbers of the blows. */
    static final int THROW = 100, LAND = 101;
    private static final int PACE = 16, SLOW = 24, TAIL = 14;
    private static final Look WOOD = Look.block("stripped_dark_oak_log[axis=z]"), BAR = Look.block("stripped_dark_oak_log[axis=x]");
    static int blows(int ticks) { return ticks / PACE; }
    static int tick(int blow, boolean heavy) { return BIND + (heavy ? 14 + (blow - 1) * SLOW : 6 + (blow - 1) * PACE); }
    /** The number of the blow that lands on this tick, or 0. */
    static int blow(int tick, int blows, boolean heavy) { for (int i = 1; i <= blows; i++) if (tick(i, heavy) == tick) return i; return 0; }

    private final Anchor aim, goal; private final double wide; private final boolean heavy;
    private int seen, lifted = -100, thrown = -1, landed = -1, hand = 1;
    private V before; private double gait;
    /** The anchor stays on the puppet, looks where it looks, and holds its height. Aim is what it strikes, with phase 0 for itself; goal is where it walks, with phase 1 while it does. */
    Strings(Anchor anchor, Anchor aim, Anchor goal, int ticks, double wide, boolean heavy) { super(anchor, BIND + ticks + PULL + FLY + TAIL + 4, TAIL); this.aim = aim; this.goal = goal; this.wide = wide; this.heavy = heavy; }
    @Override public double extent() { return 30; }
    @Override public int modelBudget() { return 56; }

    @Override protected void draw(int age, double closing, Canvas c) {
        if (anchor.phase != seen) {
            seen = anchor.phase;
            if (seen == THROW) thrown = age; else if (seen == LAND) landed = age; else { lifted = age; hand = seen % 2 == 0 ? -1 : 1; }
        }
        double h = Math.max(.8, anchor.value), size = Math.clamp(h / 1.9, .85, 1.9), w = Math.max(.3, wide / 2);
        double moved = before == null ? 0 : Math.min(1, anchor.at().sub(before).length() / .12); before = anchor.at();
        gait += (moved - gait) * .3;
        Frame frame = Frame.facing(anchor.at(), anchor.direction() == null ? V.FORWARD : anchor.direction(), 0);
        int u = age - lifted, jerk = thrown < 0 ? -1 : age - thrown;
        double raise = u < SWING + 5 ? smooth(span(u, 0, 4)) * (1 - in(span(u, SWING - 2, SWING))) : 0, down = u < SWING + 7 ? in(span(u, SWING - 2, SWING)) * (1 - smooth(span(u, SWING + 2, SWING + 7))) : 0;
        double pull = jerk < 0 ? 0 : out(span(jerk, 0, PULL)) * (1 - in(span(jerk, PULL, PULL + 3))), cast = jerk < PULL ? 0 : swell(span(jerk, PULL, PULL + FLY + 2));

        // The cross comes down from above, sways, dips with the arm it moves, and leads the throw.
        double drop = 1 - out(span(age, 0, BIND - 2)), gone = in(closing);
        V heart = new V(.12 * Math.sin(age * .17), h + 1.75 * size + 6 * drop + .1 * gait * Math.abs(Math.sin(age * .5)) + .9 * pull + (landed < 0 ? 3.5 * gone : -.2 * gone), .1 * Math.sin(age * .13) - .7 * pull + 1.5 * cast);
        double roll = .1 * Math.sin(age * .21) + hand * (-.5 * raise + .55 * down) + (landed >= 0 ? 1.7 * gone : 0), pitch = .16 + .12 * gait * Math.sin(age * .5) - .7 * pull + .8 * cast;
        Quat turn = Quat.axis(V.FORWARD, roll).mul(Quat.axis(new V(1, 0, 0), pitch));
        double shown = landed < 0 ? 1 - gone : 1 - in(span(closing, .55, 1));
        V left = heart.add(turn.rotate(new V(.82 * size, 0, 0))), right = heart.add(turn.rotate(new V(-.82 * size, 0, 0))), front = heart.add(turn.rotate(new V(0, 0, .85 * size))), back = heart.add(turn.rotate(new V(0, 0, -.8 * size)));
        if (shown > .03) {
            c.model(0, WOOD, heart.add(turn.rotate(new V(0, 0, .02))), new V(.17, .13, 1.9).mul(size * shown), turn);
            c.model(1, BAR, heart.add(turn.rotate(new V(0, .1 * size, 0))), new V(1.86, .13, .17).mul(size * shown), turn);
            c.model(2, BAR, heart.add(turn.rotate(new V(0, .1 * size, .6 * size))), new V(.8, .11, .14).mul(size * shown), turn);
            c.model(3, THREAD, heart.add(turn.rotate(new V(0, .06 * size, 0))), new V(.25, .28, .25).mul(size * shown), turn);
        }
        fingers(c, heart, turn, size, drop, gone, age);

        // Mittens of shadow over its hands.
        V[] wrists = new V[2];
        for (int s = -1; s <= 1; s += 2) {
            boolean mine = s == hand;
            double r = mine ? raise : 0, d = mine ? down : 0, step = Math.sin(age * .5 + (s < 0 ? Math.PI : 0)) * .3 * gait;
            V rest = new V(s * (w + .32), h * .55 + .04 * Math.sin(age * .2 + s), .1 + step), high = new V(s * (w + .5), h + .55 * size, -.35);
            V target = aim.phase == 0 ? new V(s * (w + .14), h * .86, .12) : frame.local(aim.at());
            if (aim.phase == 0) high = new V(s * (w + 1.25), h * .8, .3);
            V at = rest.lerp(high, r).lerp(target.sub(target.sub(high).unit().mul(.3)), d), point = new V(0, -1, .15).lerp(new V(s * .2, 1, -.1), r).lerp(target.sub(high).unit(), d);
            // In flight the arms trail behind.
            if (jerk >= 0) { double fly = span(jerk, 1, PULL + 2); at = at.lerp(new V(s * (w + .7), h * .95, -.45), fly); point = point.lerp(new V(s * .8, .4, -.7), fly); }
            double on = pop(span(age, BIND - 4, BIND + 1)) * (1 - in(span(closing, 0, .6))), big = Math.sqrt(size) * (1 + .3 * r + .25 * d);
            wrists[s < 0 ? 0 : 1] = at.sub(point.unit().mul(.2 * big));
            mitten(c, s < 0 ? 16 : 24, at, point, s, big * on, u >= SWING - 1 && u < SWING + 3 && mine);
            if (d > .1 && mine) for (int i = 0; i < 3; i++) c.beam(32 + i, HOT, high.lerp(at, Math.max(0, d - .6)).add(new V(.1 * (i - 1), .1 * (1 - i), 0)), high.lerp(at, d * .92).add(new V(.1 * (i - 1), .1 * (1 - i), 0)), .045 * d);
        }
        strings(c, age, closing, jerk, size, new V[]{left, right, front, back}, new V[]{wrists[1], wrists[0], new V(0, h, 0), new V(0, h * .72, -w)});

        // A cross-stitch where it is sent.
        if (goal.phase == 1 && closing == 0) for (int s = -1; s <= 1; s += 2) dash(c, s < 0 ? 40 : 41, age % 10 < 5 ? HOT : THREAD, frame.local(goal.at()).add(new V(0, .06, 0)), new V(s, 0, 1), .62 + .1 * Math.sin(age * .6), .1);
        if (landed >= 0) crash(c, age - landed);
        sounds(c, age, u, jerk, closing);
    }
    /** 9 slots. A hand without anybody behind it holds the cross from above. */
    private static void fingers(Canvas c, V heart, Quat turn, double size, double drop, double gone, int age) {
        double on = (1 - gone) * size; if (on < .05) return;
        V up = V.UP, palm = heart.add(new V(0, .3 * size + 1.4 * gone, -.02));
        Quat steady = turn.slerp(Quat.IDENTITY, .5);
        c.model(8, INK, palm.add(steady.rotate(new V(0, .06 * size, -.05 * size))), new V(.5, .2, .52).mul(on), steady); c.model(9, SEAM, palm.add(steady.rotate(new V(0, .08 * size, -.05 * size))), new V(.56, .1, .58).mul(on), steady);
        for (int i = 0; i < 4; i++) {
            double x = (i - 1.5) * .145, grip = .1 * Math.sin(age * .5 + i);
            c.model(10 + i, INK, palm.add(steady.rotate(new V(x, -.1, .27).mul(size))), new V(.11, .4, .12).mul(on), steady.mul(Quat.axis(new V(1, 0, 0), .35 + grip + 1.1 * gone)));
        }
        c.model(14, INK, palm.add(steady.rotate(new V(.32, -.06, -.05).mul(size))), new V(.12, .36, .13).mul(on), steady.mul(Quat.axis(V.FORWARD, .45)));
        // The sleeve loses itself in the air.
        c.model(15, INK, palm.add(up.mul((.36 + .3 * drop) * size)), new V(.34, .5, .34).mul(on), Quat.axis(V.UP, .785)); c.model(39, NIGHT, palm.add(up.mul((1 + .6 * drop) * size)), new V(.5, .9, .5).mul(on), Quat.axis(V.UP, .785));
    }
    /** 7 slots. Palm, cuff, three fingers and a thumb, cut out of black cloth. */
    private static void mitten(Canvas c, int slot, V at, V point, int side, double size, boolean hot) {
        if (size < .05) return;
        V way = point.unit(); Quat turn = orient(way, Math.abs(way.z()) > .9 ? V.UP : V.FORWARD);
        c.model(slot, INK, at, new V(.34, .36, .2).mul(size), turn); c.model(slot + 1, hot ? HOT : SEAM, at, new V(.4, .42, .11).mul(size), turn);
        c.model(slot + 2, hot ? HOT : THREAD, at.sub(way.mul(.2 * size)), new V(.38, .09, .28).mul(size), turn);
        for (int i = 0; i < 3; i++) c.model(slot + 3 + i, INK, at.add(turn.rotate(new V((i - 1) * .115, .27, .03).mul(size))), new V(.095, .26, .13).mul(size), turn.mul(Quat.axis(new V(1, 0, 0), .35)));
        c.model(slot + 6, INK, at.add(turn.rotate(new V(-side * .22, .06, .04).mul(size))), new V(.1, .24, .12).mul(size), turn.mul(Quat.axis(V.FORWARD, side * .7)));
    }
    /** 8 slots. Straight as long as they hold; when they are cut they curl up. */
    private void strings(Canvas c, int age, double closing, int jerk, double size, V[] from, V[] to) {
        double down = out(span(age, 2, BIND - 1)), cut = out(closing), thin = (jerk >= 0 ? .045 : .034) * Math.sqrt(size) * (1 - in(closing));
        if (thin < .005) return;
        for (int i = 0; i < 4; i++) {
            V end = from[i].lerp(to[i], down * (1 - .75 * cut)), mid = from[i].lerp(end, .5).add(new V(.35 * cut * Math.sin(age * .9 + i * 2), .2 * cut, .35 * cut * Math.cos(age * .8 + i)));
            if (jerk < 0 && age > BIND) mid = mid.add(new V(.03 * Math.sin(age * 2.3 + i), 0, .03 * Math.cos(age * 2.1 + i)));
            Look look = jerk >= 0 || age < BIND + 2 || age - lifted < SWING + 2 && i == (hand > 0 ? 0 : 1) ? HOT : THREAD;
            thread(c, 32 + 11 + i, look, from[i], mid, thin); thread(c, 32 + 15 + i, look, mid, end, thin);
        }
    }
    /** 8 slots. Its shadow bursts under it like a dropped sack. */
    private void crash(Canvas c, int t) {
        double open = out(span(t, 0, 4)), gone = in(span(t, 6, TAIL - 1));
        for (int i = 0; i < 7; i++) {
            double a = i * Math.PI * 2 / 7 + .3 * jitter(c.seed(), i), long_ = (1 + .7 * noise(c.seed(), i + 9)) * open * (1 - gone), steep = .9 * swell(span(t, 0, 9)) + .08;
            V o = VfxMath.polar(1, a, 0), way = o.mul(Math.cos(steep)).add(new V(0, Math.sin(steep), 0));
            if (long_ > .05) c.model(51 + i, i % 2 == 0 ? INK : SEAM, o.mul(.3).add(way.mul(long_ / 2)).add(new V(0, .05, 0)), new V(.5 * (1 - gone), long_, .04), orient(way, V.UP.add(o.mul(-.2))));
        }
        if (t == 0) { for (int i = 0; i < 16; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed(), i).add(new V(0, .4, 0))), new V(0, .4, 0)); burst(c, Layer.BODY, ParticleKind.WITCH, new V(0, .6, 0), 8, 0); }
    }
    private void sounds(Canvas c, int age, int u, int jerk, double closing) {
        if (age == 0) { c.sound(Layer.WARNING, "item.crossbow.loading_middle", .7f, .7f); c.sound(Layer.BODY, "block.cherry_wood_hanging_sign.place", .9f, .7f); }
        if (age == BIND - 1) { c.sound(Layer.IMPACT, "item.lead.tied", 1f, .8f); c.sound(Layer.IMPACT, "block.tripwire.attach", .8f, .8f); }
        if (u == 0) c.sound(Layer.BODY, "block.cherry_wood_hanging_sign.step", .8f, .9f + .1f * (seen % 3));
        if (u == SWING) c.sound(Layer.IMPACT, aim.phase == 0 ? "entity.player.attack.weak" : "entity.player.attack.strong", .9f, .7f + .05f * (seen % 4));
        if (u == SWING) for (int i = 0; i < 6; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed() + age, i)), aim.phase == 0 ? new V(hand * .3, anchor.value * .86, .2) : Frame.facing(anchor.at(), anchor.direction() == null ? V.FORWARD : anchor.direction(), 0).local(aim.at()));
        if (jerk < 0 && gait > .5 && age % 9 == 0) c.sound(Layer.BODY, "block.cherry_wood.step", .5f, 1.4f);
        if (jerk == 0) { c.sound(Layer.IMPACT, "item.crossbow.loading_end", 1f, .5f); c.sound(Layer.BODY, "block.cherry_wood_hanging_sign.break", .8f, .8f); }
        if (jerk == PULL) c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1f, .6f);
        if (landed == age) { c.sound(Layer.IMPACT, "entity.armor_stand.break", 1f, .6f); c.sound(Layer.IMPACT, "block.wool.fall", 1f, .5f); c.sound(Layer.BODY, "item.lead.break", 1f, .7f); }
        else if (closing > 0 && closing < .08) c.sound(Layer.IMPACT, "item.lead.break", .9f, 1f);
    }
}
