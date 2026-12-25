package com.customrpg.talents.series.weapon;

import com.customrpg.talents.runtime.TalentRuntime.*;
import com.customrpg.talents.series.weapon.Arms.Pose;
import com.customrpg.talents.series.weapon.ArtsVfx.*;
import com.customrpg.talents.series.weapon.HostVfx.*;
import com.customrpg.talents.series.weapon.WeaponVfx.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;

import java.util.*;
import java.util.function.IntConsumer;

import static com.customrpg.talents.series.weapon.Arms.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Every skill acted out against a straw figure, with the pictures and motions of the real cast. */
final class WeaponDemo {
    private WeaponDemo() {}
    /** A demonstration has an armoury of its own, in local space. */
    private static final class Demo {
        final Anchor body = new Anchor(V.ZERO).turn(V.FORWARD); final List<Arm> arms = new ArrayList<>(); final Strikes cuts = new Strikes(false);
        private final Timeline line;
        Demo(int ticks) {
            line = Timeline.of(ticks).add(0, new Arsenal(arms, ticks));
            at(ticks - FADE - 1, t -> arms.forEach(arm -> arm.play(fade(arm.pose(t)), t)));
        }
        Arm arm(int tick, Kind kind, Motion motion) { Arm arm = new Arm(kind, null, arms.size(), motion, tick); arms.add(arm); return arm; }
        Demo at(int tick, IntConsumer run) { line.each(t -> { if (t == tick) run.accept(t); }); return this; }
        Demo cut(int tick, V at, V way) { return at(tick, t -> cuts.add(at, way)); }
        Demo play(int tick, VfxRuntime.Effect effect) { line.add(tick, effect); return this; }
        Demo each(int from, int until, IntConsumer run) { line.each(t -> { if (t >= from && t < until) run.accept(t); }); return this; }
        Demo dummy(int ticks, V at, int... blows) { line.add(0, new Dummy(ticks, blows), at); return this; }
        Preview end() { return new Preview(line, Stand.FEET); }
    }
    static Preview of(String skill) {
        int steel = WeaponVfx.tint(0);
        return switch (skill) {
            case "weapon_spear" -> {
                V aim = new V(0, -.1, 1).unit(), point = new V(0, 0, 9);
                int flight = Spear.flight(10);
                Motion motion = Spear.motion(aim, rest(Kind.SPEAR, point, aim, 1), flight);
                Demo demo = new Demo(46);
                demo.arm(0, Kind.SPEAR, motion);
                yield demo.dummy(46, new V(0, 0, 5), Spear.DRAW + 3).cut(Spear.DRAW + 3, new V(0, 1.1, 5), aim).play(0, new Spear(motion, flight, point, true, demo.cuts, steel)).end();
            }
            case "weapon_axe" -> {
                List<V> crack = new ArrayList<>();
                for (int i = 1; i <= 7; i++) crack.add(Cleave.BITE.add(new V(0, 0, i)));
                Motion motion = Cleave.motion(Cleave.BITE, rest(Kind.AXE, Cleave.BITE, Cleave.way(Cleave.BITE), 1));
                Demo demo = new Demo(58);
                demo.arm(0, Kind.AXE, motion);
                yield demo.dummy(58, new V(.1, 0, 6.6), Cleave.FALL + 4).cut(Cleave.FALL + 4, new V(.1, 1.1, 6.6), V.UP).play(0, new Cleave(motion, Cleave.BITE, crack, demo.cuts, steel)).end();
            }
            case "weapon_recall" -> recallDemo();
            case "weapon_twin" -> {
                int ticks = 60;
                Demo demo = new Demo(ticks + 34);
                List<Motion> blades = List.of(Whirl.motion(demo.body, Math.PI / 2, new Reel(3)), Whirl.motion(demo.body, -Math.PI / 2, new Reel(3)));
                List<Arm> pair = List.of(demo.arm(0, Kind.SILVER, blades.getFirst()), demo.arm(0, Kind.SHADOW, blades.getLast()));
                for (int i = 0; i < 2; i++) {
                    Arm arm = pair.get(i);
                    V way = VfxMath.polar(1, i == 0 ? .87 : -.87, 0), land = way.mul(4.6);
                    demo.at(ticks, t -> arm.play(toss(arm.kind, arm.pose(t), rest(arm.kind, land, way, 1), 8, 1.1, V.UP, 1), t));
                    demo.line.add(ticks + 9, new Landing(1, new Strikes(false)), land, way);
                }
                yield demo.play(0, new Whirl(null, demo.body, blades, ticks, demo.cuts, steel)).end();
            }
            case "weapon_bolts" -> boltsDemo();
            case "weapon_shield" -> {
                int kick = 34;
                V place = new V(0, 0, Bulwark.AHEAD);
                Pose rest = rest(Kind.SHIELD, place, V.FORWARD, Bulwark.SIZE);
                List<V> path = new ArrayList<>();
                for (int i = 0; i <= 7; i++) path.add(place.add(new V(0, 0, i)));
                Motion bash = Bash.motion(rest, path, rest(Kind.SHIELD, path.getLast(), V.FORWARD, .9));
                Anchor signal = new Anchor(V.ZERO);
                Demo demo = new Demo(kick + 44);
                Arm arm = demo.arm(0, Kind.SHIELD, Bulwark.motion(rest));
                demo.at(kick, t -> { signal.end(); arm.play(bash, t); });
                yield demo.play(0, new Bulwark(signal, place, List.of(V.ZERO), kick + 20)).play(kick, new Bash(bash, path, demo.cuts, steel)).end();
            }
            case "weapon_hammer" -> {
                V target = new V(0, 0, 8), landing = new V(0, 0, 6.3);
                Motion motion = Smash.motion(landing, target, rest(Kind.HAMMER, target.add(Smash.ROLLED), Smash.TIPPED, 1));
                Demo demo = new Demo(Smash.LEAP + 46);
                demo.arm(0, Kind.HAMMER, motion);
                yield demo.dummy(Smash.LEAP + 46, new V(-1.7, 0, 8.9), Smash.LEAP + 1).cut(Smash.LEAP + 1, new V(-1.7, 1.1, 8.9), V.UP).play(0, new Smash(motion, target, 2.9, List.of(), demo.cuts, steel)).end();
            }
            case "weapon_host" -> hostDemo();
            case "weapon_chain" -> chainDemo();
            case "weapon_borrow" -> borrowDemo();
            case "weapon_ride" -> rideDemo();
            case "weapon_spear_leap" -> leapDemo();
            case "weapon_shield_bounce" -> bounceDemo();
            case "weapon_twin_reach" -> reachDemo();
            case "weapon_rack" -> {
                Demo demo = new Demo(90);
                List<Kind> kinds = HostVfx.WHEEL;
                for (int i = 0; i < kinds.size(); i++) {
                    Kind kind = kinds.get(i);
                    V out = VfxMath.polar(1, (i - 3) * .42, 0);
                    demo.at(i * 4, t -> demo.arm(t, kind, toss(kind, new Pose(new V(0, 1.6, 0), along(out.add(V.UP)), .2), rest(kind, out.mul(4.5), out, 1), 10, 2.6, V.UP.cross(out), 1)));
                }
                yield demo.end();
            }
            case "weapon_rhythm" -> {
                // Three weapons strike one after the other, each trail more golden than the last.
                Demo demo = new Demo(76);
                V foe = new V(0, 0, 4.5);
                Kind[] kinds = {Kind.SILVER, Kind.AXE, Kind.HAMMER};
                for (int i = 0; i < kinds.length; i++) {
                    Kind kind = kinds[i];
                    V side = VfxMath.polar(1, (i - 1) * 1.1, 0), from = new V((1 - i) * 2.2, 0, 2.6), to = foe.add(side.mul(1.6));
                    Motion leap = hop(kind, rest(kind, from, V.FORWARD, 1), foe.add(new V(0, 1, 0)), rest(kind, to, side, 1), side, false);
                    Arm arm = demo.arm(0, kind, stand(kind, rest(kind, from, V.FORWARD, 1), 0));
                    int go = 10 + i * 14;
                    demo.at(go, t -> arm.play(leap, t)).cut(go + CHOP + 1, foe.add(new V(0, 1.1, 0)), side).play(go, new Chop(null, kind, leap, from, to, i == 0 ? demo.cuts : new Strikes(false), WeaponVfx.tint((i + 1) / 3.0)));
                }
                yield demo.dummy(76, foe, 10 + CHOP, 24 + CHOP, 38 + CHOP).end();
            }
            case "weapon_guard" -> {
                Demo demo = new Demo(86);
                Kind[] kinds = {Kind.SILVER, Kind.SHIELD, Kind.AXE, Kind.SPEAR};
                for (int i = 0; i < kinds.length; i++) demo.arm(0, kinds[i], orbit(demo.body, i, kinds.length, 0));
                V foe = new V(0, 1, 3.2), meet = new V(0, 1.05, 1.1);
                Arm arm = demo.arms.getFirst();
                int blow = 40;
                Motion motion = t -> Parry.motion(arms(arm, blow), meet, foe, .62).at(t);
                demo.at(blow, t -> arm.play(motion, t));
                yield demo.dummy(86, new V(0, 0, 3.2), blow + Parry.HIT).cut(blow + Parry.HIT + 1, foe, V.FORWARD).play(blow, new Parry(null, arm.kind, motion, meet, demo.cuts, steel)).end();
            }
            default -> null;
        };
    }
    /** Where a circling weapon of a demonstration is when the blow falls. */
    private static Pose arms(Arm arm, int tick) { return orbit(new Anchor(V.ZERO).turn(V.FORWARD), 0, 4, 0).at(tick); }

    private static Preview recallDemo() {
        int call = 10;
        V foe = new V(0, 0, 4);
        Demo demo = new Demo(66);
        Kind[] kinds = {Kind.SPEAR, Kind.AXE, Kind.SILVER, Kind.HAMMER};
        List<Flight> flights = new ArrayList<>();
        int[] blows = new int[kinds.length];
        for (int i = 0; i < kinds.length; i++) {
            Kind kind = kinds[i];
            int index = i, start = Return.RATTLE + i * Return.GAP, go = call + start;
            V way = VfxMath.polar(1, (i - 1.5) * .5, 0), foot = way.mul(i % 2 == 0 ? 8.5 : 6.8);
            Arm arm = demo.arm(0, kind, stand(kind, rest(kind, foot, way, 1), 0));
            Flight flight = new Flight(start, foot);
            flights.add(flight);
            V[] speed = {V.ZERO}; boolean[] through = {false};
            blows[i] = go + 5;
            demo.at(call, t -> arm.play(rattle(kind, arm.pose(t), start), t));
            demo.at(go, t -> {
                Pose torn = arm.pose(t);
                speed[0] = foe.add(V.UP).sub(torn.at()).unit().mul(.75);
                flight.path.move(torn.at()).turn(speed[0]);
                arm.play(fly(kind, flight.path, index % 2 == 0 ? 1 : -1).from(torn, 3), t);
            });
            demo.line.each(t -> {
                if (t <= go || flight.home) return;
                V at = flight.path.at().add(speed[0]), goal = Return.hand(demo.body, index);
                if (!through[0] && at.sub(foe.add(V.UP)).length() < 1.1) { through[0] = true; demo.cuts.add(foe.add(V.UP), speed[0]); }
                V wish = (through[0] ? goal : foe.add(V.UP)).sub(at).unit();
                speed[0] = speed[0].unit().mul(.55).add(wish.mul(.45)).unit().mul(Math.min(1.7, speed[0].length() + .15));
                flight.path.move(at).turn(speed[0]);
                if (at.sub(goal).length() < 1.7) { flight.home = true; arm.play(fan(demo.body, index, kinds.length).from(arm.pose(t), 5), t); }
            });
        }
        return demo.dummy(66, foe, blows).play(call, new Return(null, demo.body, flights, demo.cuts, WeaponVfx.tint(0))).end();
    }
    /** One whole round: they rise, strike one by one, strike together, and stand behind the enemy. */
    private static Preview hostDemo() {
        int first = 22, pace = 14, together = first + pace * HostVfx.SLOTS, plant = together + HostVfx.BREAK + 2;
        V foe = new V(0, 0, 5.5), chest = foe.add(new V(0, 1.05, 0)), way = V.FORWARD;
        Demo demo = new Demo(plant + 56);
        Dial dial = new Dial(); Halo halo = new Halo(null, demo.body, dial, plant + 40);
        dial.next = -1;
        Anchor mark = new Anchor(chest);
        Map<Kind, Arm> arms = new EnumMap<>(Kind.class);
        demo.line.each(t -> { dial.step(); if (t < plant) arms.values().forEach(arm -> arm.detail = arm.busy <= t ? Detail.WAITING : Detail.TRAVELLING); });
        for (Kind kind : HostVfx.WHEEL) {
            Arm arm = demo.arm(0, kind, HostVfx.rise(demo.body, HostVfx.ORDER.indexOf(kind.family()), dial.place(demo.body, kind)));
            arm.busy = Muster.RISE + 4; arms.put(kind, arm);
        }
        List<V> spots = new ArrayList<>(), stands = new ArrayList<>();
        for (int i = 0; i < HostVfx.SLOTS; i++) { spots.add(VfxMath.polar(Muster.WIDE, Muster.angle(i, true), 0)); stands.add(foe.add(VfxMath.polar(Muster.PLANT, Muster.angle(i, false), 0))); }
        demo.play(0, new Muster(null, V.ZERO, spots, false)).play(0, halo).at(Muster.GATHER, t -> dial.next = 0);
        int[] blows = new int[HostVfx.SLOTS + 1];
        V shoulder = HostVfx.shoulder(demo.body);
        for (int i = 0; i < HostVfx.SLOTS; i++) {
            Kind kind = HostVfx.ORDER.get(i); int go = first + i * pace, slot = i;
            blows[i] = go + HostVfx.hits(kind);
            List<Kind> parts = kind == Kind.SILVER ? List.of(Kind.SILVER, Kind.SHADOW) : List.of(kind);
            List<Motion> motions = new ArrayList<>();
            demo.at(go, t -> {
                for (Kind part : parts) { Arm arm = arms.get(part); Motion motion = HostVfx.sortie(part, arm.pose(t), shoulder, mark, way, demo.body, dial.place(demo.body, part)); motions.add(motion); arm.play(motion, t); arm.busy = t + HostVfx.turns(part) + HostVfx.HOME; }
                dial.struck++; dial.next = slot + 1 < HostVfx.SLOTS ? slot + 1 : -1;
            });
            demo.play(go, new Sortie(null, kind, motions, shoulder, List.of(mark), way, 1.05, 9, demo.cuts, WeaponVfx.tint(0), i)).cut(blows[i] + 1, chest, kind == Kind.AXE || kind == Kind.HAMMER ? V.UP : way);
        }
        blows[HostVfx.SLOTS] = together + HostVfx.UNION;
        demo.at(together, t -> { dial.rewind(); arms.forEach((kind, arm) -> { arm.play(HostVfx.union(kind, arm.pose(t), mark, way, demo.body, dial.place(demo.body, kind)), t); arm.busy = t; }); });
        demo.play(together, new Union(null, mark, way, 1.05, true));
        demo.at(plant, t -> {
            halo.over = true;
            for (int i = 0; i < HostVfx.SLOTS; i++) {
                Arm arm = arms.get(HostVfx.ORDER.get(i)); V out = stands.get(i).sub(foe).unit();
                arm.play(toss(arm.kind, arm.pose(t), rest(arm.kind, stands.get(i), out, arm.kind == Kind.SHIELD ? .9 : 1), Muster.FALL + i, 2.2, V.UP.cross(out), 1), t);
            }
            Arm shadow = arms.get(Kind.SHADOW); shadow.play(fade(shadow.pose(t)), t);
        });
        for (int i = 0; i < HostVfx.SLOTS; i++) { Kind kind = HostVfx.ORDER.get(i); demo.at(plant + Muster.FALL + i, t -> arms.get(kind).detail = Detail.STANDING); }
        return demo.play(plant, new Muster(null, foe, stands, true)).dummy(plant + 40, foe, blows).end();
    }
    private static Preview boltsDemo() {
        V foe = new V(0, 0, 10);
        Demo demo = new Demo(Volley.THROW + 44);
        Anchor sight = new Anchor(new V(0, 1.6, 0)).turn(new V(0, -.06, 1));
        List<Bolt> bolts = new ArrayList<>();
        Arm arm = demo.arm(0, Kind.CROSSBOW, Volley.hover(demo.body, sight, 0));
        int[] blows = new int[Volley.SHOTS];
        for (int i = 0; i < Volley.SHOTS; i++) {
            int bow = i % 3, shot = i, at = Volley.FIRST + i * Volley.GAP;
            blows[i] = at + 4;
            demo.at(at, t -> bolts.add(new Bolt(new Anchor(Volley.muzzle(demo.body, sight, bow)))));
            demo.line.each(t -> {
                if (t < at || t > at + 4) return;
                Anchor path = bolts.get(shot).path;
                V way = foe.add(new V(0, 1.1, 0)).sub(path.start());
                path.move(path.start().add(way.mul(Math.min(1, (t - at + .6) / 4)))).turn(way);
                if (t == at + 4) { path.end(); if (shot % 2 == 0) demo.cuts.add(foe.add(new V(0, 1.1, 0)), way); }
            });
        }
        V land = new V(.6, 0, 8.6);
        demo.at(Volley.THROW, t -> arm.play(toss(arm.kind, arm.pose(t), rest(arm.kind, land, V.FORWARD, 1), 6, 1.4, new V(1, 0, 0), 1), t));
        demo.line.add(Volley.THROW + 7, new Landing(1, new Strikes(false)), land);
        return demo.dummy(Volley.THROW + 40, foe, blows).play(0, new Volley(null, demo.body, sight, bolts, demo.cuts)).end();
    }

    private static Preview chainDemo() {
        int fly = 4, caught = Chained.WIND + fly, met = caught + 6;
        V start = new V(0, 0, 8.5), chest = new V(0, 1.05, 0), way = V.FORWARD, last = new V(0, 0, 1.9), foot = last.add(new V(0, 0, 1.3));
        Demo demo = new Demo(met + 46);
        Anchor foe = new Anchor(start), head = new Anchor(ArtsVfx.hand(demo.body)).turn(way), heart = new Anchor(start.add(chest));
        Arm arm = demo.arm(0, Kind.SICKLE, Chained.flight(demo.body, head));
        demo.at(Chained.WIND, t -> head.phase = Chained.OUT).each(Chained.WIND + 1, caught + 1, t -> head.move(ArtsVfx.hand(demo.body).lerp(start.add(chest), (t - Chained.WIND) / (double) fly)));
        demo.at(caught, t -> { head.phase = Chained.TAUT; arm.play(Chained.hooked(demo.body, heart).from(arm.pose(t), 2), t); });
        demo.each(caught, met + 1, t -> { foe.move(start.lerp(last, (t - caught) / 6.0)); heart.move(foe.at().add(chest)); head.move(heart.at()); });
        Motion slash = Chained.slash(new Pose(last.add(chest), Quat.IDENTITY, 1), last.add(chest), way);
        demo.at(met, t -> {
            head.phase = Chained.LOOSE;
            Motion cut = Chained.slash(arm.pose(t), last.add(chest), way);
            arm.play(cut.then(Chained.SWEEP, toss(arm.kind, cut.at(Chained.SWEEP), rest(arm.kind, foot, way, 1), 7, 1.1, way, 1)), t);
        });
        demo.line.add(met + Chained.SWEEP + 8, new Landing(1, new Strikes(false)), foot);
        demo.line.add(0, new Dummy(met + 40, foe, caught, met + Chained.CUT));
        return demo.play(0, new Chained(null, demo.body, head, demo.cuts, WeaponVfx.tint(0))).play(met, new Reap(null, slash, WeaponVfx.tint(0))).cut(caught + 1, start.add(chest), way).cut(met + Chained.CUT + 1, last.add(chest), new V(-1, 0, 0)).end();
    }
    /** The spear lends its hits first, then the hammer. */
    private static Preview borrowDemo() {
        V near = new V(-.2, 0, 2.7), far = new V(-.2, 0, 5.3), way = V.FORWARD;
        int swap = 50, last = 92;
        Demo demo = new Demo(last + 44);
        Lease lease = new Lease(null, demo.body, last + 20, 6);
        Anchor heart = new Anchor(near.add(new V(0, 1.05, 0)));
        Arm[] arm = {demo.arm(0, Kind.SPEAR, Trick.offered(demo.body, Kind.SPEAR))};
        arm[0].detail = Detail.WAITING;
        demo.at(0, t -> lease.changed()).at(swap, t -> { arm[0].play(fade(arm[0].pose(t)), t); arm[0] = demo.arm(t, Kind.HAMMER, Trick.offered(demo.body, Kind.HAMMER)); arm[0].detail = Detail.WAITING; lease.changed(); });
        int[] hits = {12, 24, 36, 62, 76, last};
        for (int i = 0; i < hits.length; i++) {
            int at = hits[i], step = i + 1; Kind kind = at < swap ? Kind.SPEAR : Kind.HAMMER; boolean stun = step % 2 == 0;
            Motion[] blow = {null}; Strikes cuts = new Strikes(false);
            demo.at(at, t -> { blow[0] = Trick.blow(kind, arm[0].pose(t), demo.body, heart, way, Trick.hold(demo.body, kind)); arm[0].play(blow[0], t); lease.left--; lease.blow(new Trick(null, demo.body, kind, blow[0], heart, way, 1.05, stun, step, cuts, WeaponVfx.tint(0))); });
            demo.at(at + Trick.HIT + 1, t -> { cuts.add(heart.at(), kind == Kind.SPEAR ? way : V.UP); if (kind == Kind.SPEAR) cuts.add(far.add(new V(0, 1.05, 0)), way); });
        }
        V land = near.add(new V(0, 0, 1.4));
        demo.at(last + Trick.BACK, t -> { lease.over = true; arm[0].detail = Detail.TRAVELLING; arm[0].play(toss(Kind.HAMMER, arm[0].pose(t), rest(Kind.HAMMER, land, way, 1), 8, 1.8, V.UP.cross(way), 1), t); });
        demo.line.add(last + Trick.BACK + 9, new Landing(1, new Strikes(false)), land);
        return demo.play(0, lease).dummy(last + 38, near, 12 + Trick.HIT, 24 + Trick.HIT, 36 + Trick.HIT, 62 + Trick.HIT, 76 + Trick.HIT, last + Trick.HIT).dummy(swap + 6, far, 12 + Trick.HIT, 24 + Trick.HIT, 36 + Trick.HIT).end();
    }
    /** Where the ride of the demonstration leads: up, round in front of the onlooker and past an enemy. */
    private static V course(double t) {
        double u = Math.max(0, t - Soar.MOUNT) / 50, a = -.5 + 4.1 * u;
        return new V(5.2 * Math.cos(a), .1 + 1.4 * smooth(Math.min(1, t / 12)) + 1.3 * swell(u), 8 + 4.2 * Math.sin(a));
    }
    private static Preview rideDemo() {
        int off = Soar.MOUNT + 46, hit = off + 6;
        V foe = course(24).sub(new V(0, course(24).y(), 0)), planted = course(14).sub(new V(0, course(14).y(), 0)), way = course(off).sub(course(off - 1)).unit(), goal = new V(course(off).x(), 0, course(off).z()).add(new V(way.x(), 0, way.z()).unit().mul(7));
        Demo demo = new Demo(off + 46);
        Anchor board = new Anchor(course(0)).turn(course(1).sub(course(0))), rider = new Anchor(course(0)).turn(new V(1, 0, 0));
        Arm sword = demo.arm(0, Kind.GREAT, Soar.mount(rider, board)), spear = demo.arm(0, Kind.SPEAR, stand(Kind.SPEAR, rest(Kind.SPEAR, planted, V.FORWARD, 1), 0));
        spear.detail = Detail.STANDING; rider.value = 1;
        demo.each(1, off, t -> {
            V before = board.direction(), dir = course(t + 1).sub(course(t)).unit();
            board.value += (Math.clamp(before.cross(dir).y() * 5, -.7, .7) - board.value) * .4;
            board.move(course(t).add(new V(0, Soar.UNDER, 0))).turn(dir); rider.move(course(t)).turn(V.UP.cross(dir));
        });
        demo.at(14, t -> { spear.detail = Detail.TRAVELLING; spear.play(Soar.follow(board, 0).from(spear.pose(t), 9), t); });
        V jumped = course(off - 1);
        demo.at(off, t -> { board.phase = Soar.LOOSE; board.value = 0; sword.play(Soar.loose(board).from(sword.pose(t), 3), t); });
        demo.each(off, off + 16, t -> { double u = (t - off) / 15.0; rider.move(jumped.add(way.mul(1.2 * u)).add(new V(0, 1.4 * 4 * u * (1 - u) - jumped.y() * u * u, 0))); rider.value = 1 - .7 * u; });
        demo.each(off, hit + 1, t -> board.move(jumped.lerp(goal.add(new V(0, 1.1, 0)), (t - off) / 6.0)).turn(goal.add(new V(0, 1.1, 0)).sub(jumped)));
        V beyond = goal.add(new V(way.x(), 0, way.z()).unit().mul(1.1)), home = jumped.sub(new V(0, jumped.y(), 0)).add(V.UP.cross(way).unit().mul(1.6));
        demo.at(hit + 1, t -> { board.end(); sword.play(stand(Kind.GREAT, rest(Kind.GREAT, beyond, way, 1), .2).from(sword.pose(t), 5), t); });
        demo.at(off + 1, t -> spear.play(toss(Kind.SPEAR, spear.pose(t), rest(Kind.SPEAR, home, way, 1), 10, 1.6, V.UP.cross(way), 1), t));
        demo.line.add(0, new Fencer(off + 40, rider)); demo.line.add(hit + 7, new Landing(1.2, new Strikes(false)), beyond);
        return demo.play(0, new Soar(null, rider, board, demo.cuts, WeaponVfx.tint(0))).dummy(off + 40, foe, 24).cut(25, foe.add(new V(0, 1.2, 0)), way).dummy(off + 40, goal, hit).cut(hit + 1, goal.add(new V(0, 1.1, 0)), way).end();
    }
    private static Preview leapDemo() {
        V aim = new V(0, -.1, 1).unit(), point = new V(0, 0, 9), foe = new V(1.2, 0, 7.6), other = new V(-1.4, 0, 9.2), landing = new V(0, 0, 8.1);
        int flight = Spear.flight(10), press = 26, ticks = 6, whirl = press + ticks + 1;
        Demo demo = new Demo(whirl + 44);
        Motion thrown = Spear.motion(aim, rest(Kind.SPEAR, point, aim, 1), flight);
        Arm spear = demo.arm(0, Kind.SPEAR, thrown);
        demo.body.value = .3;
        demo.each(press, whirl, t -> demo.body.move(Vault.arc(landing, (t - press + 1.0) / ticks)));
        Motion round = Twirl.motion(demo.body, 0, 2.5);
        demo.at(whirl, t -> spear.play(Twirl.whole(round, rest(Kind.SPEAR, landing.add(new V(-1.1, 0, 1.9)), new V(1.1, 0, -1.9).unit(), 1)).from(spear.pose(t), 2), t));
        demo.each(whirl, whirl + Twirl.TICKS, t -> demo.body.value = 1);
        demo.line.add(press, new Fencer(whirl + 38 - press, demo.body));
        return demo.play(0, new Spear(thrown, flight, point, true, new Strikes(false), WeaponVfx.tint(0))).play(press, new Vault(landing, ticks)).play(whirl, new Twirl(null, round, demo.cuts, WeaponVfx.tint(0)))
                .dummy(whirl + 38, foe, whirl + 4).dummy(whirl + 38, other, whirl + 7).cut(whirl + 5, foe.add(new V(0, 1, 0)), new V(-1, 0, 0)).cut(whirl + 8, other.add(new V(0, 1, 0)), new V(1, 0, 0)).end();
    }
    private static Preview bounceDemo() {
        int kick = 16;
        V place = new V(0, 0, Bulwark.AHEAD); V[] foes = {new V(2.6, 0, 9), new V(-2.4, 0, 8), new V(.6, 0, 11.5)};
        List<V> path = new ArrayList<>();
        for (int i = 0; i <= 4; i++) path.add(place.add(new V(0, 0, i)));
        Motion bash = Bash.motion(rest(Kind.SHIELD, place, V.FORWARD, Bulwark.SIZE), path, rest(Kind.SHIELD, path.getLast(), V.FORWARD, .9));
        Anchor signal = new Anchor(V.ZERO);
        int first = kick + Bash.TILT + path.size();
        Demo demo = new Demo(first + 3 * (Rebound.TICKS + 1) + 44);
        Arm arm = demo.arm(0, Kind.SHIELD, Bulwark.motion(rest(Kind.SHIELD, place, V.FORWARD, Bulwark.SIZE)));
        demo.at(kick, t -> { signal.end(); arm.play(bash, t); }).play(0, new Bulwark(signal, place, List.of(), kick + 20)).play(kick, new Bash(bash, path, new Strikes(false), WeaponVfx.tint(0)));
        for (int i = 0; i < 3; i++) {
            int at = first + i * (Rebound.TICKS + 1), count = i + 1; Anchor mark = new Anchor(foes[i].add(new V(0, 1, 0)));
            Motion[] leg = {null}; Strikes cuts = new Strikes(false);
            demo.at(at, t -> { leg[0] = Rebound.motion(arm.pose(t), mark, count); arm.play(leg[0], t); });
            demo.play(at, new Rebound(null, t -> leg[0].at(t), mark, count, cuts, WeaponVfx.tint(0))).at(at + Rebound.TICKS + 1, t -> cuts.add(mark.at(), foes[count - 1].sub(count == 1 ? path.getLast() : foes[count - 2]))).dummy(first + 58, foes[i], at + Rebound.TICKS);
        }
        int end = first + 3 * (Rebound.TICKS + 1); V land = foes[2].add(new V(-1.2, 0, .3));
        demo.at(end, t -> arm.play(toss(arm.kind, arm.pose(t), rest(arm.kind, land, V.FORWARD, .9), 8, 1.6, new V(1, 0, 0), 1), t));
        demo.line.add(end + 9, new Landing(1.2, new Strikes(false)), land);
        return demo.end();
    }
    /** Wide first, then tight. */
    private static Preview reachDemo() {
        int ticks = 76, turn = 40;
        Demo demo = new Demo(ticks + 30);
        Reel reel = new Reel(3.2);
        List<Motion> blades = List.of(Whirl.motion(demo.body, Math.PI / 2, reel), Whirl.motion(demo.body, -Math.PI / 2, reel));
        List<Arm> pair = List.of(demo.arm(0, Kind.SILVER, blades.getFirst()), demo.arm(0, Kind.SHADOW, blades.getLast()));
        demo.each(1, ticks, t -> reel.step(Whirl.TURN * (t < turn ? .9 : 1.25), t < turn ? 4.8 : 2.6));
        for (int i = 0; i < 2; i++) {
            Arm arm = pair.get(i); V way = VfxMath.polar(1, i == 0 ? .87 : -.87, 0), land = way.mul(4.6);
            demo.at(ticks, t -> arm.play(toss(arm.kind, arm.pose(t), rest(arm.kind, land, way, 1), 8, 1.1, V.UP, 1), t));
            demo.line.add(ticks + 9, new Landing(1, new Strikes(false)), land, way);
        }
        V far = new V(2.6, 0, 3.1), near = new V(-1, 0, 2);
        return demo.dummy(turn + 4, far, 14, 22, 30, 38).dummy(ticks + 24, near, 47, 53, 59, 65, 71).cut(15, far.add(V.UP), V.FORWARD).cut(31, far.add(V.UP), V.FORWARD).cut(54, near.add(V.UP), V.FORWARD).cut(66, near.add(V.UP), V.FORWARD).play(0, new Whirl(null, demo.body, blades, ticks, demo.cuts, WeaponVfx.tint(0))).end();
    }
}
