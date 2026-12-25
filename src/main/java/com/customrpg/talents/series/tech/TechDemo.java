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
    private final Timeline line; private final int length;
    private final List<Rig> rigs = new ArrayList<>(); private final Map<Rig, Integer> started = new IdentityHashMap<>(); private final Wires wires = new Wires();
    private TechDemo(int length) { this.length = length; line = Timeline.of(length); }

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
            case "tech_tesla" -> {
                TechDemo demo = new TechDemo(120); Rig tesla = demo.put(0, Kind.TESLA, V.ZERO, 6, 110);
                yield demo.run(t -> { if (t < 92) load(tesla, t, 22, List.of(new V(3, 1, 2), new V(-2.6, .9, 2.4), new V(.5, 1.1, -3))); });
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
            case "tech_orbital" -> {
                Anchor beam = new Anchor(V.ZERO).turn(V.FORWARD); int burn = 80;
                TechVfx.Orbital sky = new TechVfx.Orbital(beam, 3, burn);
                yield new Preview(Timeline.of(TechVfx.Orbital.STRIKE + burn + 28).each(t -> {
                    int s = t - TechVfx.Orbital.STRIKE;
                    if (s > 4 && s < burn) beam.move(new V(Math.sin(s * .045) * 2.4, 0, Math.min(3.5, s * .05)));
                    if (s == 14) sky.side(0, new V(-3.5, 0, 1));
                    if (s == 30) sky.side(1, new V(3, 0, -2.5));
                    if (s == 46) sky.side(2, new V(-1.5, 0, -3));
                }).add(0, sky), Stand.AHEAD);
            }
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
    /** Three machines in a triangle. */
    private void base(int length) { put(0, Kind.TURRET, new V(-2.8, 0, -1), 0, length); put(3, Kind.TESLA, new V(0, 0, 2.4), 6, length - 3); put(6, Kind.TURRET, new V(2.8, 0, -.6), 0, length - 6); }
    private Rig put(int at, Kind kind, V place, double radius, int length) {
        Rig rig = new Rig(kind, kind == Kind.DRONE ? place : FROM, radius, new Anchor(place).turn(V.FORWARD));
        line.add(at, TechVfx.machine(rig, length), place);
        rigs.add(rig); started.put(rig, at);
        return rig;
    }
    private static void load(Rig rig, int t, int every, List<V> struck) {
        if (t < 24) return;
        rig.charge = (t - 24) % every / (double) every;
        if (t > 24 && (t - 24) % every == 0) rig.fire(struck);
    }
    private int standing(Rig rig) { return started.get(rig) + rig.kind.ready; }
    /** Wires up what has unfolded and lets it shoot now and then. */
    private void work(int t, int until) {
        for (int i = 1; i < rigs.size(); i++) if (t == Math.max(standing(rigs.get(i)), standing(rigs.get(i - 1))) + 1) wires.join(rigs.get(i - 1), rigs.get(i));
        if (t >= until) return;
        for (Rig rig : rigs) {
            int own = t - started.get(rig);
            if (rig.kind == Kind.TESLA) load(rig, own, 22, List.of(new V(1.5, 1, 5.5), new V(-2, 1, 5)));
            else if (own > 20) { rig.look = new V(-.5, 1, 6); if (own % 14 == 0) rig.fire(List.of(rig.look)); }
        }
    }
    private Preview run(IntConsumer script) {
        boolean wired = rigs.size() > 1;
        if (wired) { wires.anchor = new Anchor(V.ZERO).turn(V.FORWARD); line.add(0, new TechVfx.Cables(wires), V.ZERO); }
        line.each(t -> {
            script.accept(t);
            if (!wired) return;
            wires.tick();
            if (t == length - 22) for (Wire wire : wires.list) if (wire.live()) wire.cut = wire.age;
        });
        return new Preview(line, rigs.stream().anyMatch(r -> r.kind == Kind.DRONE) ? Stand.FEET : Stand.AHEAD);
    }
}
