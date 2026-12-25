package com.customrpg.talents.series.beast;

import com.customrpg.talents.runtime.TalentRuntime.*;
import com.customrpg.talents.series.beast.BeastSeries.Shape;
import com.customrpg.talents.series.beast.Beasts.Pose;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.talents.series.beast.Beasts.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Demonstrations of the helpers and the variants, with animals and a coward of blocks where a fight has real ones. */
final class BeastShow {
    private BeastShow() {}

    static Preview of(String skill) {
        return switch (skill) {
            case "beast_bait" -> bait();
            case "beast_python" -> python();
            case "beast_boar" -> boar();
            case "beast_call_kin" -> kin();
            case "beast_bees_honey" -> honey();
            case "beast_roar_fear" -> fear();
            default -> null;
        };
    }
    private static Preview bait() {
        V goal = new V(0, 0, 6); Anchor meat = new Anchor(goal), eater = new Anchor(goal.add(new V(1.5, 0, .3)));
        return new Preview(Timeline.of(130).each(t -> {
            if (t > 24 && t % 9 == 0) meat.phase++;
            if (t == 46) meat.value = 1;
            if (t == 92) meat.end();
        }).add(0, new WildVfx.Feast(meat, new V(-.3, 1.3, -5.3), 100), goal)
                .add(12, new Fearful(new V(5.5, 0, 4), new V(1.35, 0, .4), 14, 96, V.ZERO), goal).add(14, new Fearful(new V(-6, 0, 2), new V(-1.45, 0, .2), 18, 94, V.ZERO), goal)
                .add(46, new BeastVfx.Leap(eater, 3, 1.8, .6), eater.start()), Stand.FEET);
    }
    private static Preview python() {
        V victim = new V(0, 0, 6), from = new V(1.3, 0, .9); int way = WildVfx.Python.way(from.sub(victim).length()), hold = 44;
        Anchor held = new Anchor(victim);
        return new Preview(Timeline.of(way + hold + 20).each(t -> { if (t > way && t < way + hold && (t - way) % 11 == 0) held.phase++; })
                .add(0, new WildVfx.Python(Frame.facing(victim, victim.sub(from), 0), held, from, way, hold, 1.8, .6), victim, victim.sub(from))
                .add(0, new Fearful(V.ZERO, V.ZERO, 1, way + hold, V.ZERO), victim), Stand.FEET);
    }
    /** It comes from behind, carries its rider in a bend through somebody, and goes on alone. */
    private static Preview boar() {
        V bush = new V(-2.4, 0, 1.2); int up = 16, off = 58, gone = 70;
        Anchor boar = new Anchor(bush).turn(new V(-.2, 0, 1)); boar.value = 0;
        return new Preview(Timeline.of(gone + 30).each(t -> {
            V last = boar.at();
            if (t >= WildVfx.Whistle.BURST && t < gone) {
                double speed = t < up ? .22 : t < off ? .34 : .5, angle = t < up ? -.2 : t < off ? -.2 + (t - up) * .098 : Math.atan2(boar.direction().x(), boar.direction().z());
                V heading = VfxMath.polar(1, angle, 0);
                boar.move(last.add(heading.mul(speed))).turn(heading);
            }
            boar.value = t < up ? 0 : t < off ? 1 : 2;
            if (t == 40 || t == off + 5) boar.phase++;
            if (t == gone) boar.end();
        }).add(0, new WildVfx.Whistle(1.1), bush).add(WildVfx.Whistle.BURST, new WildVfx.Mount(boar, 1.1, 110), bush).add(WildVfx.Whistle.BURST, new WildVfx.Gallop(boar, 1.1, 100), bush), Stand.FEET);
    }
    private static Preview kin() {
        V bush = BeastSeries.BUSHES.getFirst(); int burst = BeastVfx.Call.BURST;
        return new Preview(Timeline.of(96).add(0, new BeastVfx.Call(List.of(bush), Shape.BEAR)).add(burst, new Kin(Shape.BEAR, 1.6, 76), bush).add(burst + 18, new Kin(Shape.FOX, 3.6, 58), bush, new V(-bush.x() * .35, 0, 1)), Stand.FEET);
    }
    private static Preview honey() {
        V host = new V(0, 1.1, 5); Anchor swarm = new Anchor(host), comb = new Anchor(host.sub(new V(0, 1.1, 0)));
        return new Preview(Timeline.of(100).each(t -> {
            swarm.phase = t / 9;
            if (t == 34) swarm.end();
            if (t == 88) { comb.value = 1; comb.end(); }
        }).add(0, new BeastVfx.Swarm(V.FORWARD, swarm, 60), host).add(34, new WildVfx.Comb(comb, 60), comb.start()), Stand.FEET);
    }
    private static Preview fear() {
        V beside = new V(2.4, 0, .6);
        return new Preview(Timeline.of(64).add(0, new FormVfx.Roar(null, 9)).add(0, new Kin(Shape.WOLF, 1.6, 60), beside).add(22, new WildVfx.Choir(List.of(beside.add(new V(0, 1.5, 2.3)))))
                .add(0, new Fearful(new V(1, 0, 4.5), new V(2.4, 0, 14), 40, 60, new V(0, 0, 10))).add(0, new Fearful(new V(-1.4, 0, 5), new V(-3.4, 0, 14), 40, 60, new V(0, 0, 12))), Stand.FEET);
    }

    /** One animal of the pack: it leaps out of its bush, looks around, and lifts its head to howl. */
    private static final class Kin implements Effect {
        private final Shape shape; private final double far; private final int ticks;
        Kin(Shape shape, double far, int ticks) { this.shape = shape; this.far = far; this.ticks = ticks; }
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, Canvas c) {
            double leap = span(age, 0, 9), size = pop(span(age, 0, 4)) * (1 - in(span(age, ticks - 8, ticks))), cry = swell(span(age, 14, 40));
            if (size < .03) return;
            V at = new V(0, 1.1 * 4 * leap * (1 - leap), far * leap);
            Pose pose = leap < 1 ? Pose.leap(.35 - .6 * leap, .4) : new Pose(age * .1, .06, .06 * cry, .9 * cry, .8 * cry, 0);
            Quat facing = Quat.axis(V.UP, .15 * Math.sin(age * .06));
            switch (shape) {
                case WOLF -> wolf(c, 0, at, facing, 1.1 * size, pose);
                case BEAR -> bear(c, 0, at, facing, 1.15 * size, pose, null);
                case FOX -> fox(c, 0, at, facing, 1.35 * size, pose, 0);
            }
        }
    }
    /** Somebody small in green who walks from one place to another. If it is afraid of what is behind it, its arms are in the air. */
    private static final class Fearful implements Effect {
        private static final Look SKIN = Look.block("green_terracotta"), SHIRT = Look.block("cyan_terracotta"), TROUSERS = Look.block("blue_terracotta");
        private final V from, to; private final int walk, ticks; private final boolean afraid;
        Fearful(V from, V to, int walk, int ticks, V fear) { this.from = from; this.to = to; this.walk = walk; this.ticks = ticks; afraid = fear.length() > 0; }
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, Canvas c) {
            double q = span(age, afraid ? 14 : 0, walk), size = 1 - in(span(age, ticks - 6, ticks)), stride = q > 0 && q < 1 ? .7 * Math.sin(age * (afraid ? 1.5 : .9)) : 0;
            if (size < .03) return;
            V way = to.sub(from), face = way.length() < .1 || afraid && q <= 0 ? new V(0, 0, -1) : q < 1 || afraid ? way : to.mul(-1);
            Joint body = new Joint(c, 0, from.lerp(to, q), Quat.look(new V(face.x(), 0, face.z())), size);
            for (int side = -1; side <= 1; side += 2) {
                int k = (side + 1) / 2; double reach = side * stride;
                body.limb(k, TROUSERS, new V(side * .12, .75, 0), new V(0, -Math.cos(reach), Math.sin(reach)), .75, .22, .22);
                body.limb(2 + k, SKIN, new V(side * .34, 1.35, 0), afraid && age > 8 ? new V(side * .35, 1, .1 + .3 * stride) : new V(0, -.25, 1), .68, .2, .2);
            }
            body.box(4, SHIRT, 0, 1.1, 0, .48, .7, .25);
            body.box(5, SKIN, 0, 1.68, 0, .46, .46, .46);
        }
    }
}
