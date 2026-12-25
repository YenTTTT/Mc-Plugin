package com.customrpg.talents.series.blood;

import com.customrpg.talents.runtime.TalentRuntime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** The same effects as in a real fight, with invented enemies and pools. */
final class BloodDemo {
    private BloodDemo() {}
    private static final List<V> PUDDLES = List.of(new V(1.6, 0, 5.2), new V(-1.5, 0, 4.4), new V(.4, 0, 6.9), new V(-2.6, 0, 6.3));

    /** Pools that lie there until they are taken. Places may be moved by the script of the demonstration. */
    private static final class Puddles {
        final Set<MarkField.Spot> spots = Collections.newSetFromMap(new IdentityHashMap<>());
        final List<MarkField.Spot> all = new ArrayList<>();
        /** Drawn from the stage itself, because a field of marks takes its places for places in the world. */
        final VfxRuntime.Effect effect = new VfxRuntime.Effect() {
            public int duration() { return 400; }
            public void frame(int age, VfxRuntime.Canvas canvas) { for (int i = 0; i < all.size(); i++) if (spots.contains(all.get(i))) BloodVfx.pool(canvas.child(i, all.get(i).at, null), all.get(i), age); }
        };
        MarkField.Spot add(V at) { MarkField.Spot spot = new MarkField.Spot(at, 71 + all.size() * 13L); spot.count = 1; spots.add(spot); all.add(spot); return spot; }
        void age() { spots.forEach(spot -> spot.since++); }
    }
    private static Anchor body() { return new Anchor(V.ZERO).turn(V.FORWARD); }

    static Preview of(String skill) {
        return switch (skill) {
            case "blood_pierce" -> pierce();
            case "blood_dive" -> {
                Puddles pools = new Puddles();
                pools.add(new V(.9, 0, -.6)).since = 20;
                V out = new V(0, 0, 8.6);
                MarkField.Spot door = pools.add(out); door.since = 20; door.count = 2;
                List<V> way = new ArrayList<>();
                for (int i = 0; i <= 6; i++) way.add(V.ZERO.lerp(out, i / 6.0));
                yield new Preview(Timeline.of(54).each(t -> { pools.age(); if (t == 14) door.count = 1; }).add(0, pools.effect)
                        .add(14, new BloodVfx.Sink(way, pools.all.getFirst().at, V.FORWARD)).add(14 + BloodVfx.Sink.UNDER, new BloodVfx.Spikes(2.5), out), Stand.FEET);
            }
            case "blood_orbs" -> {
                Anchor body = body(); body.value = 5;
                List<Anchor> shots = new ArrayList<>();
                for (int i = 0; i < 4; i++) shots.add(new Anchor(BloodVfx.Orbit.place(i, 5, 54)).turn(V.FORWARD));
                Anchor one = new Anchor(BloodVfx.Orbit.place(4, 5, 32)).turn(V.FORWARD);
                V goal = new V(0, 1, 8);
                yield new Preview(Timeline.of(84).each(t -> {
                    if (t == 32) body.value = 4;
                    if (t == 54) { body.value = 0; body.end(); }
                    fly(one, one.start(), goal, 0, (t - 32) / 7.0);
                    for (int i = 0; i < 4; i++) fly(shots.get(i), shots.get(i).start(), goal.add(new V((i - 1.5) * 1.3, 0, 0)), 1.2, (t - 54) / 8.0);
                }).add(0, new BloodVfx.Orbit(body, 5, 70)).add(32, new BloodVfx.Volley(List.of(one), V.FORWARD), one.start()).add(54, new BloodVfx.Volley(shots, V.FORWARD), shots.getFirst().start()), Stand.FEET);
            }
            case "blood_bind" -> {
                Puddles pools = new Puddles();
                PUDDLES.forEach(pools::add); pools.all.forEach(spot -> spot.since = 20);
                Anchor foe = new Anchor(new V(0, 0, 5.4)).turn(V.FORWARD);
                yield new Preview(Timeline.of(76).each(t -> pools.age()).add(0, pools.effect).add(8, new BloodVfx.Threads(foe, PUDDLES, 40, .6, 1.8, true, false), foe.start()), Stand.FEET);
            }
            case "blood_scale" -> {
                Anchor body = body(); body.value = 8;
                Puddles pools = new Puddles();
                yield new Preview(Timeline.of(96).each(t -> {
                    pools.age();
                    if (t > 24 && t < 80 && t % 16 == 10) { body.value--; body.phase++; pools.add(PUDDLES.get((t / 16) % 4).sub(new V(0, 0, 3))); }
                }).add(0, new BloodVfx.Plates(body, 8, 88, false)).add(0, pools.effect).add(26, new BloodVfx.Shatter(), new V(0, 1, 2.4)).add(42, new BloodVfx.Shatter(), new V(0, 1.1, 2.4)).add(58, new BloodVfx.Shatter(), new V(0, 1, 2.4)), Stand.FEET);
            }
            case "blood_blade" -> {
                Anchor disc = new Anchor(new V(0, 1.15, .95)).turn(V.FORWARD);
                Puddles pools = new Puddles();
                pools.add(new V(-1.4, 0, 5.5)).since = 20;
                yield new Preview(Timeline.of(40).each(t -> {
                    pools.age();
                    double u = t <= 12 ? t / 12.0 : Math.min(1, (t - 12) / 12.0), bow = BloodVfx.Saw.bow(u, t > 12);
                    V at = t <= 12 ? new V(bow, 1.15, .95 + 9 * (out(u) * .35 + u * .65)) : new V(bow, 1.1, 9.95 * (1 - u));
                    if (t >= 24) { disc.end(); return; }
                    if (t == 7 || t == 17) disc.phase++;
                    if (t == 7) pools.add(new V(.8, 0, 6.4));
                    if (t == 18) { disc.value = 2; pools.spots.clear(); }
                    V way = at.sub(disc.at()); if (way.length() > .01) disc.turn(way); disc.move(at);
                }).add(0, pools.effect).add(0, new BloodVfx.Saw(disc), disc.start()), Stand.FEET);
            }
            case "blood_return" -> {
                Puddles pools = new Puddles();
                List<V> all = List.of(new V(1.6, 0, 4.2), new V(-1.5, 0, 4.4), new V(.4, 0, 6.9), new V(-3.6, 0, 5.8), new V(3.4, 0, 6.4), new V(-.8, 0, 8.4));
                all.forEach(pools::add); pools.all.forEach(spot -> spot.since = 20);
                yield new Preview(Timeline.of(50).each(t -> { pools.age(); if (t == 10) pools.spots.clear(); }).add(0, pools.effect).add(10, new BloodVfx.Homeward(body(), all, false)), Stand.FEET);
            }
            case "blood_debt" -> {
                Anchor body = body();
                BloodVfx.Bond bond = new BloodVfx.Bond();
                bond.foe = new V(0, 0, 6); bond.left = .35;
                Puddles pools = new Puddles();
                int rope = 30, last = rope + BloodVfx.Rope.throb(3);
                yield new Preview(Timeline.of(last + 24).each(t -> {
                    pools.age();
                    if (t == 14) { bond.pours++; bond.left = .2; }
                    if (t == rope) bond.turned = true;
                    if (t == rope + BloodVfx.Rope.FILL) bond.left = .45;
                    if (t == last) for (int i = 0; i < 4; i++) pools.add(VfxMath.polar(1.6, .5 + i * 1.55, 0).add(bond.foe));
                }).add(0, pools.effect).add(0, new BloodVfx.Rope(body, bond, rope)), Stand.FEET);
            }
            case "blood_whip" -> {
                Anchor body = body();
                BloodArtsVfx.Swing swing = new BloodArtsVfx.Swing();
                Puddles pools = new Puddles();
                V[] foes = {new V(1.4, 1, 5.9), new V(-1.6, 1, 5.8), new V(0, .9, 6.4)};
                yield new Preview(Timeline.of(74).each(t -> {
                    pools.age();
                    for (int i = 0; i < 3; i++) {
                        int since = t - i * 16;
                        if (since == 0) swing.lash = i + 1;
                        if (since == (i < 2 ? 7 : 9)) { swing.splashes.add(new BloodArtsVfx.Splash(foes[i], true)); pools.add(new V(foes[i].x() * 1.3, 0, foes[i].z() + .5)); }
                        if (since == 6 && i < 2) swing.splashes.add(new BloodArtsVfx.Splash(new V(.2, 1, 2.8), false));
                    }
                    if (t == 58) body.end();
                }).add(0, new BloodArtsVfx.Whip(body, swing)).add(0, pools.effect), Stand.FEET);
            }
            // First to a friend, then out of an enemy.
            case "blood_feed" -> {
                BloodArtsVfx.Vein give = new BloodArtsVfx.Vein(true, .6, 1.8), take = new BloodArtsVfx.Vein(false, .6, 1.8);
                Anchor one = body(), two = body(), friend = new Anchor(new V(-1.8, 0, 5)).turn(V.FORWARD), foe = new Anchor(new V(1.8, 0, 6)).turn(V.FORWARD);
                Puddles pools = new Puddles();
                yield new Preview(Timeline.of(120).each(t -> {
                    pools.age();
                    beat(give, one, t); beat(take, two, t - 62);
                    if (t == 102) pools.add(new V(2.3, 0, 5.4));
                }).add(0, new BloodArtsVfx.Thread(one, friend, give)).add(62, new BloodArtsVfx.Thread(two, foe, take)).add(0, pools.effect), Stand.FEET);
            }
            case "blood_boil" -> {
                Anchor body = body();
                Puddles pools = new Puddles();
                Timeline play = Timeline.of(100).each(t -> { pools.age(); if (t >= 26 && t < 86 && t % 12 == 2) body.phase++; if (t == 50) pools.add(new V(.9, 0, 3)); if (t == 90) body.end(); })
                        .add(0, new BloodArtsVfx.Steam(body, 200)).add(0, pools.effect);
                for (int i = 0; i < 5; i++) play.add(26 + i * 12, new BloodArtsVfx.Scald(i % 3 == 2), new V(0, 1, 2.5));
                yield new Preview(play, Stand.FEET);
            }
            case "blood_blade_hang" -> {
                Anchor disc = new Anchor(new V(0, 1.15, .95)).turn(V.FORWARD);
                BloodVfx.Saw saw = new BloodVfx.Saw(disc);
                Puddles pools = new Puddles();
                yield new Preview(Timeline.of(66).each(t -> {
                    pools.age();
                    if (t >= 52) { disc.end(); return; }
                    saw.hung = t >= 9 && t < 39;
                    if (t == 8) pools.add(new V(.9, 0, 6.6));
                    if (t == 44) { disc.value = 1; pools.spots.clear(); }
                    if (t == 8 || saw.hung && t % 5 == 4) disc.phase++;
                    if (saw.hung) return;
                    double u = t < 9 ? t / 12.0 : (t - 39) / 13.0;
                    V at = t < 9 ? new V(BloodVfx.Saw.bow(u, false), 1.15, .95 + 9 * (out(u) * .35 + u * .65)) : new V(.9 * (1 - u) + BloodVfx.Saw.bow(u, true), 1.1, 7.4 * (1 - u));
                    V way = at.sub(disc.at()); if (way.length() > .01) disc.turn(way); disc.move(at);
                }).add(0, pools.effect).add(0, saw, disc.start()), Stand.FEET);
            }
            case "blood_orbs_guard" -> {
                Anchor body = body(); body.value = 5;
                Timeline play = Timeline.of(86).each(t -> { if (t == 30 || t == 42 || t == 54) body.value--; if (t == 78) body.end(); }).add(0, new BloodVfx.Orbit(body, 5, 160));
                for (int i = 0; i < 3; i++) {
                    V at = VfxMath.polar(2.4, .7 - i * .7, 1.15), way = VfxMath.polar(-1, .7 - i * .7, -.05);
                    play.add(20 + i * 12, new Bolt(), at.sub(way.mul(9)), way).add(30 + i * 12, new BloodArtsVfx.Gulp(body(), BloodVfx.Orbit.place(4 - i, 5, 30 + i * 12), at, way));
                }
                yield new Preview(play, Stand.FEET);
            }
            case "blood_scale_clot" -> {
                Anchor body = body(), debt = body(); body.value = 8;
                Puddles pools = new Puddles();
                pools.add(new V(.5, 0, .8)).since = 20;
                yield new Preview(Timeline.of(100).each(t -> {
                    pools.age();
                    if (t >= 24 && t < 60 && t % 12 == 0) { debt.phase++; debt.value += .08; }
                    if (t == 76) { debt.value = -1; debt.end(); pools.spots.clear(); }
                    if (t == 90) body.end();
                }).add(0, new BloodVfx.Plates(body, 8, 160, true)).add(0, pools.effect).add(24, new BloodArtsVfx.Scab(debt)), Stand.FEET);
            }
            case "blood_share" -> {
                Puddles pools = new Puddles();
                V at = new V(1.7, 0, 3.2); pools.add(at).since = 20;
                Anchor friend = new Anchor(new V(1.6, 0, 3)).turn(V.FORWARD);
                yield new Preview(Timeline.of(44).each(t -> { pools.age(); if (t == 12) pools.spots.clear(); }).add(0, pools.effect)
                        .add(12, new BloodVfx.Homeward(friend, List.of(at), true), friend.start()).add(12, new BloodVfx.Homeward(body(), List.of(at), true)), Stand.FEET);
            }
            case "blood_brink" -> new Preview(new BloodVfx.Heartbeat(body()), Stand.FEET);
            case "blood_brim" -> new Preview(new BloodVfx.Shell(body()), Stand.FEET);
            default -> null;
        };
    }
    private static void beat(BloodArtsVfx.Vein vein, Anchor body, int t) {
        if (t <= 0 || t > BloodArts.BEATS * BloodArts.BEAT || t % BloodArts.BEAT != 0) return;
        if (++vein.beats == BloodArts.BEATS) body.end();
    }
    /** An arrow that comes flying in, for ten ticks. */
    private static final class Bolt implements VfxRuntime.Effect {
        public int duration() { return 10; }
        public void frame(int age, VfxRuntime.Canvas c) {
            V at = new V(0, 0, 9 * age / 10.0);
            c.beam(0, BloodVfx.DEEP, at.sub(new V(0, 0, .45)), at.add(new V(0, 0, .45)), .06);
            c.beam(1, BloodVfx.HOT, at.add(new V(0, 0, .4)), at.add(new V(0, 0, .58)), .12);
        }
    }
    private static void fly(Anchor shot, V from, V to, double bow, double u) {
        if (u < 0 || shot.ended()) return;
        V at = from.lerp(to, Math.min(1, u)).add(new V(Math.signum(from.x()) * bow, bow * .4, 0).mul(Math.sin(Math.PI * Math.min(1, u))));
        if (at.sub(shot.at()).length() > .01) shot.turn(at.sub(shot.at()));
        shot.move(at);
        if (u >= 1) shot.end();
    }
    /** The jet of the demonstration sweeps once from left to right. */
    private static Preview pierce() {
        Anchor hand = new Anchor(new V(0, 1.15, .95)).turn(V.FORWARD);
        BloodVfx.Stream stream = new BloodVfx.Stream();
        List<V[]> parcels = new ArrayList<>();
        Puddles pools = new Puddles();
        return new Preview(Timeline.of(60).each(t -> {
            pools.age();
            int i = t - BloodVfx.Jet.CHARGE;
            if (i < 0) return;
            if (i >= BloodVfx.Jet.HOLD) { hand.end(); return; }
            V way = VfxMath.polar(1, .62 * Math.sin((i - 4) * .26), 0);
            hand.turn(way);
            parcels.addFirst(new V[]{hand.at(), way});
            if (parcels.size() > 5) parcels.removeLast();
            List<V> line = new ArrayList<>(List.of(hand.at()));
            for (V[] parcel : parcels) line.add(parcel[0] = parcel[0].add(parcel[1].mul(BloodVfx.Jet.SPEED)));
            stream.points = List.copyOf(line);
            if (i % 4 == 2) { stream.pulse++; stream.struck = i % 8 == 2 ? List.of(line.get(Math.min(2, line.size() - 1))) : List.of(); if (i % 8 == 2 && line.size() > 2) pools.add(new V(line.get(2).x(), 0, line.get(2).z() + .4)); }
        }).add(0, new BloodVfx.Jet(hand, stream), hand.start()).add(0, pools.effect), Stand.FEET);
    }
}
