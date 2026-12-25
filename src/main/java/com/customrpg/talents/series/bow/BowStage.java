package com.customrpg.talents.series.bow;

import com.customrpg.talents.runtime.TalentRuntime;
import com.customrpg.talents.runtime.TalentRuntime.Preview;
import com.customrpg.talents.series.bow.BowVfx.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Acts out the skills without a world. Arrows and gates follow the same geometry as in a fight. */
final class BowStage {
    private BowStage() {}
    private static final V FOE = new V(0, 1, 9.5), HAND = new V(0, 1.5, .5);

    /** Where a demonstration arrow is, what it wants and what it went through. */
    private static final class Flyer {
        final Dart dart; V at, speed; final V goal; double turning; int life; Runnable met = () -> {}; final Set<Stand> crossed = new HashSet<>(); final boolean splits;
        Flyer(Dart.Kind kind, V at, V speed, V goal, double turning, int life) { dart = new Dart(kind, new Anchor(at).turn(speed), speed.length()); this.at = at; this.speed = speed; this.goal = goal; this.turning = turning; this.life = life; splits = kind != Dart.Kind.SIDE; }
    }
    /** A gate on the stage, and where it was a tick ago. */
    private static final class Stand {
        Ring ring, before; final Anchor anchor;
        Stand(V at, V normal, double radius) { ring = before = new Ring(at, normal.unit(), radius); anchor = new Anchor(at).turn(normal); }
        void move(V at, V normal) { before = ring; ring = new Ring(at, normal.unit(), ring.radius()); anchor.move(at).turn(normal); }
    }
    /** Somebody to look at in demonstrations that leave the ground. */
    private static final class Rider extends TrackedEffect {
        Rider(Anchor body, int ticks) { super(body, ticks, 6); }
        @Override protected void draw(int age, double closing, VfxRuntime.Canvas c) {
            double size = 1 - closing;
            if (size < .05) return;
            c.model(0, BowVfx.CLAY, new V(0, 1.6 * size, 0), .46 * size, VfxMath.Quat.IDENTITY);
            c.model(1, BowVfx.RED, new V(0, 1.03 * size, 0), new V(.48, .68, .26).mul(size), VfxMath.Quat.IDENTITY);
            c.model(2, BowVfx.WOOD, new V(0, .35 * size, 0), new V(.4, .7, .22).mul(size), VfxMath.Quat.IDENTITY);
        }
    }
    private static final class Play {
        final Flock flock = new Flock(new Anchor(V.ZERO), 0, 60);
        final List<Stand> gates = new ArrayList<>();
        final List<Flyer> flyers = new ArrayList<>();
        final Map<Integer, Runnable> cues = new HashMap<>();
        V others; double gust;
        Timeline timeline(int ticks) { return Timeline.of(ticks).each(this::tick).add(0, flock); }
        Stand stand(V at, V normal, double radius) { Stand made = new Stand(at, normal, radius); gates.add(made); return made; }
        Anchor gate(V at, V normal) { return stand(at, normal, BowVfx.RADIUS).anchor; }
        Flyer shoot(Dart.Kind kind, V at, V speed, V goal, double turning, int life) { Flyer made = new Flyer(kind, at, speed, goal, turning, life); flyers.add(made); flock.add(made.dart); return made; }
        void split(Flyer flyer, V at) {
            for (int s = -1; s <= 1; s += 2) {
                Flyer side = shoot(Dart.Kind.SIDE, at, VfxMath.rotate(flyer.speed.unit(), V.UP, s * .42).mul(Math.clamp(flyer.speed.length(), 1.2, 1.7)), others == null ? flyer.goal : new V(others.x() * s, others.y(), others.z()), .2, 20);
                side.dart.level = 1; side.crossed.addAll(flyer.crossed);
            }
        }
        void tick(int t) {
            if (cues.containsKey(t)) cues.get(t).run();
            for (Flyer flyer : List.copyOf(flyers)) {
                if (flyer.dart.anchor.ended()) continue;
                double speed = flyer.speed.length();
                V left = flyer.goal.sub(flyer.at);
                flyer.speed = flyer.speed.unit().mul(1 - flyer.turning).add(left.unit().mul(flyer.turning)).unit().mul(speed);
                flyer.turning = Math.min(.85, flyer.turning + .035);
                boolean met = left.length() <= speed && flyer.dart.kind != Dart.Kind.HEAVY;
                V next = met ? flyer.goal : flyer.at.add(flyer.speed);
                for (Stand gate : gates) {
                    V at = flyer.crossed.contains(gate) ? null : gate.ring.cross(gate.before, flyer.at, next);
                    if (at == null) continue;
                    flyer.crossed.add(gate);
                    gate.anchor.value = 1; gate.anchor.phase++;
                    if (++flyer.dart.level == 1 && flyer.splits) split(flyer, at);
                    if (flyer.dart.level == 2) { flyer.speed = flyer.speed.mul(1.5); flyer.dart.speed *= 1.5; }
                }
                flyer.at = next;
                flyer.dart.anchor.move(next).turn(flyer.speed);
                if (met) { flyer.met.run(); flyer.dart.struck = true; flyer.dart.gust = flyer.dart.level >= 3 ? gust : 0; }
                if (met || --flyer.life <= 0) flyer.dart.anchor.end();
            }
        }
    }
    private static BowVfx.Gate ring(Anchor anchor, int ticks, double gust) { return new BowVfx.Gate(anchor, ticks, gust); }
    private static BowVfx.Draw draw(double rise, int hold, int shots, int gap) { return new BowVfx.Draw(new Anchor(V.ZERO), rise, hold, shots, gap); }
    private static Anchor still() { return new Anchor(V.ZERO).turn(V.FORWARD); }
    private static V toward(double yaw, double lift, double speed) { return new V(Math.sin(yaw), lift, Math.cos(yaw)).unit().mul(speed); }

    static Preview preview(String skill) {
        Play play = new Play();
        return switch (skill) {
            case "bow_fan" -> {
                for (int i = 0; i < 5; i++) { double yaw = new double[]{.3, -.3, .17, -.17, 0}[i], lift = new double[]{.06, .1, .2, .02, .12}[i]; play.cues.put(1 + i * 2, () -> play.shoot(Dart.Kind.MAIN, HAND, toward(yaw, lift, 1.5), FOE, .1, 16)); }
                yield new Preview(play.timeline(34).add(0, draw(0, 1, 5, 2)), TalentRuntime.Stand.FEET);
            }
            case "bow_gate" -> {
                V at = new V(0, 1.62, 3.5);
                Anchor gate = play.gate(at, V.FORWARD);
                play.others = new V(2.5, 1, 10);
                play.cues.put(26, () -> play.shoot(Dart.Kind.MAIN, HAND, toward(0, 0, 1.5), FOE, .12, 16));
                yield new Preview(play.timeline(80).add(0, ring(gate, 72, 4.5), at).add(26, draw(0, 1, 1, 1)), TalentRuntime.Stand.FEET);
            }
            case "bow_pierce" -> {
                V at = new V(0, 1.6, 6.5);
                Anchor gate = new Anchor(at).turn(V.FORWARD);
                play.cues.put(BowVfx.HOLD, () -> play.shoot(Dart.Kind.HEAVY, HAND, toward(0, 0, 3.2), new V(0, 1.5, 40), 0, 7));
                yield new Preview(play.timeline(60).add(0, draw(0, BowVfx.HOLD, 1, 1)).add(BowVfx.HOLD + 3, ring(gate, 44, 0), at), TalentRuntime.Stand.FEET);
            }
            case "bow_rain" -> {
                V home = new V(-3.4, 1.62, -1), above = new V(0, BowVfx.Rain.LENS, 0);
                Anchor gate = new Anchor(home).turn(V.FORWARD);
                int stay = BowVfx.Rain.FIRST + BowVfx.Rain.BEAT * BowVfx.Rain.WAVES;
                yield new Preview(Timeline.of(84).each(t -> {
                    double q = VfxShapes.smooth(VfxShapes.span(t, 0, 11)) * (1 - VfxShapes.smooth(VfxShapes.span(t, stay, stay + 11)));
                    gate.move(home.lerp(above, q).add(new V(0, Math.sin(Math.PI * q) * .8, 0))).turn(new V(0, q, 1.03 - q));
                }).add(0, ring(gate, 82, 0), home).add(0, new BowVfx.Rain(3.3, true, BowVfx.Rain.LENS)), TalentRuntime.Stand.AHEAD);
            }
            case "bow_step" -> {
                V eye = new V(0, 1.62, 6);
                Anchor gate = play.gate(eye, V.FORWARD), body = new Anchor(eye.sub(new V(0, 1.62, 0)));
                play.others = new V(2, 1, 13);
                play.cues.put(BowVfx.Leap.FLIGHT + 4, () -> play.shoot(Dart.Kind.MAIN, HAND, toward(0, 0, 2.1), new V(0, 1, 13), .12, 14));
                yield new Preview(play.timeline(56).each(t -> { if (t <= BowVfx.Leap.FLIGHT) body.move(new V(0, 0, 6 - t)); else body.end(); })
                        .add(0, ring(gate, 52, 0), eye).add(0, new BowVfx.Leap(body), new V(0, 0, 6)).add(BowVfx.Leap.FLIGHT, draw(0, 4, 1, 1)), TalentRuntime.Stand.FEET);
            }
            case "bow_mark" -> {
                Anchor prey = still();
                play.cues.put(34, () -> play.shoot(Dart.Kind.MAIN, new V(3.5, 1.5, -6), toward(.35, .1, 1.5), new V(0, 1, 0), .16, 16));
                play.cues.put(41, () -> prey.phase++);
                yield new Preview(play.timeline(90).each(t -> { if (t == BowVfx.Hawk.ARRIVE) prey.phase++; }).add(0, new BowVfx.Hawk(prey, 88, new V(0, 1.5, -6), 1.8, .6)), TalentRuntime.Stand.AHEAD);
            }
            case "bow_cyclone" -> {
                V from = new V(0, 1.15, .6);
                Anchor head = new Anchor(from).turn(V.FORWARD), gate = new Anchor(new V(0, 1.62, 4)).turn(V.FORWARD);
                head.value = 2.2;
                yield new Preview(Timeline.of(58).each(t -> {
                    if (t < 16) head.move(from.add(new V(0, 0, t * BowVfx.Cyclone.SPEED))); else head.end();
                    if (t == 5) { head.value = 3; gate.value = 1; gate.phase++; }
                }).add(0, ring(gate, 40, 0), new V(0, 1.62, 4)).add(0, new BowVfx.Cyclone(head, 54), from), TalentRuntime.Stand.FEET);
            }
            case "bow_ascend" -> {
                int dive = 76, down = dive + BowVfx.Vanes.TUCK + 6;
                V foe = new V(0, 1, 11), land = new V(0, 0, 7.5);
                Anchor body = still();
                Stand[] gates = new Stand[2];
                for (int i = 0; i < 2; i++) gates[i] = play.stand(new V(0, 1.62, BowVfx.Escort.AHEAD[i]), V.FORWARD, BowVfx.Escort.WIDE[i]);
                play.others = new V(2.6, 1, 11.5);
                Timeline line = play.timeline(down + 40).each(t -> {
                    double rise = 3.6 * VfxShapes.out(VfxShapes.span(t, BowVfx.Vanes.LIFT, 20)), side = Math.sin(Math.max(0, t - 14) * .07) * 1.5;
                    V at = new V(side, rise, 0);
                    if (t >= dive) at = at.lerp(land, VfxShapes.span(t, dive + BowVfx.Vanes.TUCK, down));
                    body.move(at);
                    if (t == dive) body.phase = 1;
                    if (t == down) { body.phase = 2; body.end(); for (Stand gate : gates) gate.anchor.end(); }
                    V eye = at.add(new V(0, 1.62, 0)), sight = (t >= dive ? land.sub(new V(side, rise, 0)) : foe.sub(eye)).unit();
                    if (t < down) for (int i = 0; i < 2; i++) gates[i].move(eye.add(sight.mul(BowVfx.Escort.AHEAD[i])), sight);
                }).add(0, new BowVfx.Takeoff()).add(0, new BowVfx.Vanes(body)).add(0, new Rider(body, down + 34)).add(down, new BowVfx.Landing(4), land);
                for (int i = 0; i < 2; i++) line.add(0, new BowVfx.Escort(gates[i].anchor, i), gates[i].anchor.start());
                for (int t = 18; t < dive - 6; t += 12) play.cues.put(t, () -> { V eye = body.at().add(new V(0, 1.5, 0)), way = foe.sub(eye).unit(); play.shoot(Dart.Kind.GALE, eye.add(way.mul(.5)), way.mul(BowSeries.GALE), foe, .15, 16); });
                yield new Preview(line, TalentRuntime.Stand.FEET);
            }
            case "bow_gates" -> {
                Timeline line = play.timeline(70);
                play.gust = 2.5;
                for (int i = 0; i < 3; i++) { V at = new V(0, 1.62, 2 + i * 2.2); line.add(i * 3, new BowVfx.Gate(play.gate(at, V.FORWARD), 60, 0, true), at); }
                play.cues.put(20, () -> play.shoot(Dart.Kind.MAIN, HAND, toward(0, 0, 1.5), FOE, .12, 16));
                yield new Preview(line.add(20, draw(0, 1, 1, 1)), TalentRuntime.Stand.FEET);
            }
            case "bow_wake" -> {
                Anchor gate = play.gate(new V(0, 1.62, 3.5), V.FORWARD);
                play.cues.put(12, () -> play.shoot(Dart.Kind.MAIN, HAND, toward(0, 0, 1.5), FOE, .12, 16));
                yield new Preview(play.timeline(52).add(0, ring(gate, 46, 0), new V(0, 1.62, 3.5)).add(12, draw(0, 1, 1, 1)), TalentRuntime.Stand.FEET);
            }
            case "bow_calm" -> {
                Anchor body = still();
                play.others = new V(2.5, 1, 10);
                play.cues.put(40, () -> { body.end(); play.split(play.shoot(Dart.Kind.MAIN, HAND, toward(0, 0, 1.5), FOE, .12, 16), HAND); });
                yield new Preview(play.timeline(70).add(0, new BowVfx.Breath(body, 60)).add(40, draw(0, 1, 1, 1)), TalentRuntime.Stand.FEET);
            }
            case "bow_kick" -> {
                V gate = new V(0, 1.62, 5.2);
                Anchor foe = new Anchor(new V(0, 0, 1.9)), chest = new Anchor(new V(0, 1, 1.9)).turn(V.FORWARD);
                Anchor ring = play.gate(gate, V.FORWARD);
                int strike = WindVfx.Kick.LAND;
                play.cues.put(strike + 9, () -> play.shoot(Dart.Kind.MAIN, HAND, toward(0, 0, 2.1), new V(0, 1, 13.6), .25, 14));
                yield new Preview(play.timeline(64).each(t -> {
                    double q = t - strike, z = 1.9 + (q < 4 ? 3.3 * out(span(q, 0, 5)) / out(.8) : 3.3 + 8 * out(span(q, 4, 14))), y = 1.1 * swell(span(q, 0, 14));
                    if (q < 0) return;
                    foe.move(new V(0, y, z)); chest.move(new V(0, 1 + y, z));
                    if (q == 4) { chest.phase++; ring.phase++; ring.value = 1; }
                    if (q == 14) chest.end();
                }).add(0, new BowVfx.Gate(ring, 52, 0, true), gate).add(0, new WindVfx.Kick()).add(0, new Rider(foe, 60), new V(0, 0, 1.9)).add(strike, new WindVfx.Thrown(chest, 1.8), new V(0, 1, 1.9)), TalentRuntime.Stand.FEET);
            }
            case "bow_vortex" -> {
                V at = new V(0, 1.7, 6.5);
                Whirl whirl = new Whirl(at);
                Anchor[] foes = {new Anchor(new V(3.6, 0, 7.5)), new Anchor(new V(-3, 0, 9)), new Anchor(new V(-1.2, 0, 3.6))};
                for (int i = 0; i < 3; i++) play.cues.put(16 + i * 13, () -> { Flyer shot = play.shoot(Dart.Kind.MAIN, HAND, toward(0, .03, 1.5), at, .2, 16); shot.met = () -> { shot.dart.taken = true; whirl.hold(shot.dart.kind); }; });
                int let = 58, burst = let + Whirl.PULL;
                play.cues.put(burst, () -> { for (int i = 0; i < 3; i++) { V from = whirl.seat(i), goal = foes[i].at().add(new V(0, 1.6, 0)); play.shoot(Dart.Kind.MAIN, from, goal.sub(from).unit().mul(1.5), goal, .4, 8); } });
                Timeline line = play.timeline(104).each(t -> {
                    whirl.tick();
                    if (t == let) whirl.letting = true;
                    if (t == burst) whirl.anchor.end();
                    for (Anchor foe : foes) foe.move(foe.start().lerp(new V(at.x(), 0, at.z()), .72 * smooth(span(t, let, burst))).add(new V(0, 1.9 * swell(span(t, burst, burst + 20)), 0)));
                }).add(0, new WindVfx.Ball(whirl, 100, 5), at);
                for (Anchor foe : foes) line.add(0, new Rider(foe, 100), foe.start());
                yield new Preview(line, TalentRuntime.Stand.FEET);
            }
            case "bow_spirits" -> {
                V center = new V(0, 1.62, 3.6);
                Anchor body = still(), gate = play.gate(new V(0, -50, 0), V.FORWARD);
                Ring ring = new Ring(center, V.FORWARD, BowVfx.RADIUS);
                Anchor[] bows = {new Anchor(Spirits.shoulder(V.ZERO, V.FORWARD, 0, false)).turn(V.FORWARD), new Anchor(Spirits.shoulder(V.ZERO, V.FORWARD, 1, false)).turn(V.FORWARD)};
                int opened = 44; int[] rounds = {16, 30, 62, 78};
                play.others = new V(2.5, 1, 10);
                play.cues.put(opened, () -> { play.gates.clear(); play.gates.add(new Stand(center, V.FORWARD, BowVfx.RADIUS)); });
                for (int round : rounds) {
                    play.cues.put(round - 1, () -> play.shoot(Dart.Kind.MAIN, HAND, toward(0, 0, 1.5), FOE, .12, 16));
                    for (int i = 0; i < 2; i++) { int bow = i; play.cues.put(round + Spirits.LOOSE[i], () -> play.shoot(Dart.Kind.SPIRIT, bows[bow].at(), bows[bow].direction().mul(Spirits.SPEED), FOE, round > opened ? .03 : .25, 16)); }
                }
                yield new Preview(play.timeline(112).each(t -> {
                    boolean drawing = false;
                    for (int round : rounds) { if (t == round) for (Anchor bow : bows) bow.phase++; drawing |= t >= round && t <= round + Spirits.LOOSE[1]; }
                    for (int i = 0; i < 2; i++) {
                        V at = bows[i].at().lerp(t > opened ? Spirits.beside(ring, 1, i) : Spirits.shoulder(V.ZERO, V.FORWARD, i, drawing), .45);
                        bows[i].move(at).turn(!drawing ? V.FORWARD : t > opened ? center.add(new V(0, 0, .4)).sub(at) : FOE.sub(at));
                    }
                }).add(0, new WindVfx.Guardians(body, bows, 106)).add(opened, ring(gate, 60, 0), center), TalentRuntime.Stand.FEET);
            }
            case "bow_gate_turn" -> {
                V at = new V(0, 1.62, 3.5);
                Anchor gate = new Anchor(at).turn(V.FORWARD);
                int[] left = {3};
                for (int i = 0; i < 3; i++) {
                    V from = new V((i - 1) * 2.4, 1.5, 11), way = at.add(new V((i - 1) * .5, 0, 0)).sub(from);
                    int start = 14 + i * 16, turned = start + (int) (way.length() / 1.1);
                    play.cues.put(start, () -> play.shoot(Dart.Kind.MAIN, from, way.unit().mul(1.1), from.add(way), 0, 20));
                    play.cues.put(turned + 1, () -> { left[0]--; gate.phase++; gate.value = 1; play.shoot(Dart.Kind.MAIN, from.add(way), way.unit().mul(-1.6), from, .1, 10); });
                }
                yield new Preview(play.timeline(86).add(0, ring(gate, 80, 4.5).barbs(() -> left[0]), at), TalentRuntime.Stand.FEET);
            }
            case "bow_fan_spread" -> {
                play.cues.put(3, () -> { for (int i = 0; i < 5; i++) { V way = toward(Math.toRadians(60) * (i / 4.0 - .5), 0, 1.5); play.shoot(Dart.Kind.MAIN, HAND, way, way.unit().mul(8 + i % 2 * 2).add(new V(0, 1, 0)), .1, 16); } });
                yield new Preview(play.timeline(30).add(0, draw(0, 3, 1, 1)), TalentRuntime.Stand.FEET);
            }
            case "bow_rain_pole" -> {
                int waves = 3, land = BowVfx.Rain.FIRST + BowVfx.Rain.BEAT * waves;
                V at = new V(0, 1.62, 0);
                Anchor gate = new Anchor(at).turn(V.FORWARD);
                WindVfx.Pole pole = new WindVfx.Pole(1.8, 14);
                pole.gate = gate;
                yield new Preview(Timeline.of(130).each(t -> { if (t == 118) gate.end(); }).add(0, new BowVfx.Rain(3.6, false, BowVfx.Rain.LENS, waves)).add(land - WindVfx.Pole.FALL, pole).add(land, ring(gate, 200, 0), at), TalentRuntime.Stand.AHEAD);
            }
            default -> null;
        };
    }
}
