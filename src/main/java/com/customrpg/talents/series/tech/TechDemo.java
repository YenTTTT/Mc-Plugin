package com.customrpg.talents.series.tech;

import com.customrpg.talents.runtime.TalentRuntime.*;
import com.customrpg.talents.series.tech.Rig.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;

import java.util.*;
import java.util.function.IntConsumer;

/** Acts out every skill with the effects of the real cast. Machines are driven by a script instead of by enemies. */
final class TechDemo {
    private static final V FROM = new V(0, 1.1, -3.5);
    final Timeline line; private final int length;
    private final List<Rig> rigs = new ArrayList<>(); private final Map<Rig, Integer> started = new IdentityHashMap<>(); final Wires wires = new Wires();
    TechDemo(int length) { this.length = length; line = Timeline.of(length); }

    static Preview of(String skill) {
        return switch (skill) {
            case "tech_turret" -> {
                TechDemo demo = new TechDemo(120); Rig turret = demo.put(0, Kind.TURRET, V.ZERO, 0, 110);
                yield demo.run(t -> {
                    V at = t < 60 ? new V(3, 1, 4) : new V(-3.5, 1.2, 3);
                    turret.look = t < 22 ? null : at;
                    if (t > 25 && t < 88 && t % 12 == 0) turret.fire(List.of(at));
                });
            }
            case "tech_hook" -> {
                TechDemo demo = new TechDemo(130); V from = new V(0, 0, -5), floor = new V(0, .5, -5);
                Rig turret = demo.put(0, Kind.TURRET, new V(0, 0, 4), 0, 122), end = new Rig(Kind.TURRET, V.ZERO, 0, new Anchor(turret.anchor.at()).turn(V.FORWARD));
                Anchor hand = new Anchor(from), tip = new Anchor(turret.plug());
                TechVfx.Line line = new TechVfx.Line(hand, tip);
                demo.line.add(22, new TechVfx.Hook(line, from, V.FORWARD, 5), from, V.FORWARD);
                demo.wires.anchor = new Anchor(V.ZERO).turn(V.FORWARD); demo.line.add(0, new TechVfx.Cables(demo.wires), V.ZERO);
                yield new Preview(demo.line.each(t -> {
                    demo.wires.tick();
                    if (t == 27) line.caught = true;
                    // The one who hangs on the cable is only an anchor here.
                    if (t > 27 && t <= 34) hand.move(from.lerp(new V(0, 0, 2.6), (t - 27) / 7.0));
                    if (t == 35) { line.over = true; line.landed = hand.at(); demo.wires.stretch(Wires.LOOSE, Rig.peg(new Anchor(floor)), end, 100); }
                    if (t > 44 && t < 104 && t % 20 == 4) for (Wire wire : demo.wires.list) { wire.spark = new V(.35, 1, -2 + t * .02); wire.sparkedAt = wire.age + 1; }
                    if (t == 112) for (Wire wire : demo.wires.list) wire.cut = wire.age;
                }), Stand.AHEAD);
            }
            case "tech_drone" -> {
                TechDemo demo = new TechDemo(130); Rig drone = demo.put(0, Kind.DRONE, new V(-.4, 1.2, .4), 0, 124); V foe = new V(1.5, 0, 6);
                yield demo.run(t -> {
                    V goal = new V(-1.35, 2.05, .9 + 1.5 * Math.sin(t * .05));
                    drone.anchor.move(drone.anchor.at().lerp(goal, .28));
                    if (t == 30) drone.locked = foe;
                    if (t > 30) drone.look = foe.add(new V(0, 1, 0));
                    if (t > 34 && t < 104 && t % 16 == 0) drone.fire(List.of(foe.add(new V(0, 1, 0))));
                });
            }
            case "tech_mine" -> {
                TechDemo demo = new TechDemo(80); Anchor fly = new Anchor(new V(0, 1.4, -4)).turn(V.FORWARD);
                demo.line.add(0, new TechVfx.Toss(fly), fly.start());
                Rig mine = new Rig(Kind.MINE, new V(0, .1, -.9), 3, new Anchor(V.ZERO).turn(V.FORWARD));
                demo.line.add(8, TechVfx.machine(mine, 72), V.ZERO);
                yield demo.run(t -> {
                    if (t < 8) fly.move(new V(0, 1.4 + t * .2 - t * t * .045, -4 + t * .39)); else fly.end();
                    mine.near = VfxShapes.span(t, 20, 46);
                    if (t == 48) mine.armed = true;
                    if (t == 56) { mine.blown = true; mine.anchor.end(); }
                });
            }
            case "tech_shield" -> {
                TechDemo demo = new TechDemo(120); Rig dome = demo.put(0, Kind.SHIELD, V.ZERO, 4, 112);
                yield demo.run(t -> { if (t == 10 || t == 64) dome.fire(List.of()); });
            }
            case "tech_gun" -> new Preview(Timeline.of(40).add(6, new TechVfx.Gun(new V(0, 1.1, 10))), Stand.FEET);
            case "tech_overload" -> {
                TechDemo demo = new TechDemo(96); demo.base(96);
                demo.line.add(40, new TechVfx.Plunger(), new V(0, 0, -5.5));
                yield demo.run(t -> {
                    demo.work(t, 40);
                    for (int i = 0; i < 3; i++) {
                        Rig rig = demo.rigs.get(i); int fuse = TechVfx.FUSE + i * TechVfx.HOP;
                        if (t == 40) { rig.critical = true; rig.struck = List.of(); rig.anchor.value = fuse; }
                        if (t == 40 + fuse) { rig.blown = true; rig.anchor.end(); }
                    }
                });
            }
            case "tech_mech" -> mech();
            case "tech_pinball" -> ArcadeDemo.pinball();
            case "tech_gate" -> ArcadeDemo.gate();
            case "tech_claw" -> ArcadeDemo.claw();
            case "tech_turret_upgrade" -> ArcadeDemo.storey();
            case "tech_mine_jump" -> ArcadeDemo.jump();
            case "tech_drone_medic" -> ArcadeDemo.medic();
            // The passives show the grid itself.
            case "tech_rack" -> {
                TechDemo demo = new TechDemo(130); demo.base(126); demo.put(30, Kind.MINE, new V(0, 0, -3), 3, 96);
                yield demo.run(t -> demo.work(t, 0));
            }
            case "tech_voltage" -> {
                TechDemo demo = new TechDemo(100);
                demo.put(0, Kind.TURRET, new V(-3, 0, 0), 0, 96); demo.put(2, Kind.TURRET, new V(3, 0, 0), 0, 94);
                yield demo.run(t -> { demo.work(t, 0); if (t > 34 && t < 84 && t % 18 == 0) for (Wire wire : demo.wires.list) { wire.spark = new V(Math.sin(t) * 1.5, 1, .5); wire.sparkedAt = wire.age + 1; } });
            }
            case "tech_scrap" -> {
                TechDemo demo = new TechDemo(70); Rig turret = demo.put(0, Kind.TURRET, V.ZERO, 0, 70);
                yield demo.run(t -> { if (t == 42) { turret.refund = new V(0, 1, -3.5); turret.anchor.end(); } });
            }
            default -> null;
        };
    }
    /** The whole life of a walker: it is put together, walks, shoots, uses its four keys and blows up without its pilot. */
    private static Preview mech() {
        int length = 236, left = 204;
        Walker walker = new Walker(Walker.FULL); Anchor stand = new Anchor(V.ZERO).turn(V.FORWARD);
        Rig rig = new Rig(walker, stand);
        V foe = new V(-1, 1, 9), second = new V(3, 1, 8);
        WalkerVfx.Salvo flock = new WalkerVfx.Salvo(V.ZERO, V.FORWARD, 6);
        V[] from = new V[6];
        return new Preview(Timeline.of(length).each(t -> {
            walker.tick();
            if (t > 28 && t < 56) stand.move(new V(0, 0, (t - 28) * .08));
            boolean shooting = t > 24 && t < 62 || t > 82 && t < 96 || t > 142 && t < 150;
            rig.look = shooting ? foe : null;
            walker.aim = foe.sub(stand.at().add(new V(0, 2.1, 0))).unit();
            if (shooting && t % 5 == 0) rig.fire(List.of(foe));
            if (t == 62) walker.start(Walker.SALVO);
            for (int i = 0; i < 6; i++) {
                int own = t - 63 - i * 2;
                if (own == 0) { from[i] = stand.at().add(new V(.62, 2.3, -.3)); flock.rockets[i] = new Anchor(from[i]); }
                if (own > 0 && own <= 15) flock.rockets[i].move(VfxMath.bezier(from[i], from[i].add(new V((i - 2.5) * .7, 4, 1.5)), new V((i - 2.5) * .8, 5, 6), i % 2 == 0 ? foe : second, own / 15.0));
                if (own == 15) flock.rockets[i].end();
            }
            if (t == 98) walker.start(Walker.FLAME);
            if (t > 98 && t < 130) walker.aim = new V(Math.sin((t - 98) * .1) * .5, -.12, 1).unit();
            if (t == 132) walker.start(Walker.DRILL);
            if (t > 132 && t <= 140) stand.move(new V(0, 0, 2.16 + (t - 132) * .6));
            if (t == 152) walker.start(Walker.FIELD);
            if (t == 164 || t == 178) { walker.sparks++; walker.spark = stand.at().add(new V(t == 164 ? 2.6 : -2.2, 1, 1.6)); }
            if (t > 160) walker.shield = Math.max(0, 1 - (t - 160) / 30.0);
            if (t == left) { rig.critical = true; stand.value = Walker.EXIT; }
            if (t == left + Walker.EXIT) { rig.blown = true; stand.end(); }
        }).add(0, TechVfx.machine(rig, length), V.ZERO).add(62, flock), Stand.AHEAD);
    }
    /** Three machines in a triangle. */
    private void base(int length) { put(0, Kind.TURRET, new V(-2.8, 0, -1), 0, length); put(3, Kind.TURRET, new V(0, 0, 2.4), 0, length - 3); put(6, Kind.TURRET, new V(2.8, 0, -.6), 0, length - 6); }
    Rig put(int at, Kind kind, V place, double radius, int length) {
        Rig rig = new Rig(kind, kind == Kind.DRONE ? place : FROM, radius, new Anchor(place).turn(V.FORWARD));
        show(at, rig, place, length);
        rigs.add(rig); started.put(rig, at);
        return rig;
    }
    void show(int at, Rig rig, V place, int length) { line.add(at, TechVfx.machine(rig, length), place); }
    private int standing(Rig rig) { return started.get(rig) + rig.kind.ready; }
    /** Wires up what has unfolded and lets it shoot now and then. */
    private void work(int t, int until) {
        for (int i = 1; i < rigs.size(); i++) if (t == Math.max(standing(rigs.get(i)), standing(rigs.get(i - 1))) + 1) wires.join(rigs.get(i - 1), rigs.get(i));
        if (t >= until) return;
        for (Rig rig : rigs) {
            int own = t - started.get(rig);
            if (own > 20) { rig.look = new V(-.5, 1, 6); if (own % 14 == 0) rig.fire(List.of(rig.look)); }
        }
    }
    /** Shows cables, also when there is only one machine. */
    void wire() { wires.anchor = new Anchor(V.ZERO).turn(V.FORWARD); line.add(0, new TechVfx.Cables(wires), V.ZERO); }
    private Preview run(IntConsumer script) { return run(script, rigs.stream().anyMatch(r -> r.kind == Kind.DRONE) ? Stand.FEET : Stand.AHEAD); }
    Preview run(IntConsumer script, Stand stand) {
        if (rigs.size() > 1) wire();
        line.each(t -> {
            script.accept(t);
            if (wires.anchor == null) return;
            wires.tick();
            if (t == length - 22) for (Wire wire : wires.list) if (wire.live()) wire.cut = wire.age;
        });
        return new Preview(line, stand);
    }
}
