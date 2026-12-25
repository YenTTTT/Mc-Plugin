package com.customrpg.talents.series.tech;

import com.customrpg.talents.runtime.TalentRuntime.*;
import com.customrpg.talents.series.tech.Rig.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;

import java.util.List;

/** Acts out the machines from the night market and what the variants change. */
final class ArcadeDemo {
    private ArcadeDemo() {}

    /** Somebody made of wool, because a stage without people does not say who is carried and who is struck. */
    private static final class Doll implements VfxRuntime.Effect {
        static final String FOE = "red_wool", FRIEND = "light_blue_wool";
        private final Anchor at; private final V start; private final VfxRuntime.Look wool; private final int life;
        Doll(Anchor at, String wool, int life) { this.at = at; start = at.at(); this.wool = VfxRuntime.Look.block(wool).shaded(); this.life = life; }
        @Override public int duration() { return life; }
        @Override public boolean done(int age) { return at.ended(); }
        @Override public V offset() { return at.at().sub(start); }
        @Override public void frame(int age, VfxRuntime.Canvas c) {
            c.model(0, wool, new V(0, .68, 0), new V(.5, 1.36, .28), VfxMath.Quat.IDENTITY);
            c.model(1, wool, new V(0, 1.6, 0), .46, VfxMath.Quat.IDENTITY);
        }
    }
    private static Anchor doll(TechDemo demo, int from, V place, String wool, int life) { Anchor at = new Anchor(place); demo.line.add(from, new Doll(at, wool, life), place); return at; }

    static Preview pinball() {
        int length = 130;
        TechDemo demo = new TechDemo(length); Rig turret = demo.put(0, Kind.TURRET, new V(-2.6, 0, 4.4), 0, length - 4);
        V home = new V(0, .85, 1.8), cap = new V(-2.6, 1.65, 4.4);
        record Stop(V at, Ball.What what, int points) {}
        List<Stop> way = List.of(new Stop(new V(1.4, 1, 6), Ball.What.ENEMY, 100), new Stop(cap, Ball.What.BUMPER, 500), new Stop(new V(-1.2, 1, 8), Ball.What.ENEMY, 200), new Stop(home, null, 0), new Stop(new V(1.4, 1, 6), Ball.What.ENEMY, 300),
                new Stop(cap, Ball.What.BUMPER, 500), new Stop(new V(3.2, 1, 7.6), Ball.What.ENEMY, 400), new Stop(new V(-1.2, 1, 8), Ball.What.ENEMY, 500), new Stop(home, null, 0), new Stop(new V(3.2, 1, 7.6), Ball.What.ENEMY, 600), new Stop(new V(1.4, 1, 6), Ball.What.ENEMY, 700));
        Ball ball = new Ball(null, null, new Anchor(new V(0, 1.07, .9)), 8, 0);
        ball.home = home;
        for (V foe : List.of(new V(1.4, 0, 6.3), new V(-1.2, 0, 8.3), new V(3.2, 0, 7.9))) doll(demo, 0, foe, Doll.FOE, length - 4);
        int[] next = {0}; double[] speed = {Ball.SPEED};
        demo.line.add(24, new PinballVfx(ball, V.ZERO, V.FORWARD), V.ZERO);
        return demo.run(t -> {
            if (t > 24 && t % 14 == 0) turret.fire(List.of(new V(-1.2, 1, 8)));
            turret.look = t < 22 ? null : new V(-1.2, 1, 8);
            turret.hot = ball.bumps.stream().anyMatch(bump -> bump.what() == Ball.What.BUMPER);
            if (t < 26 || ball.over()) return;
            if (ball.wait > 0) {
                if (--ball.wait > 0) return;
                if (next[0] == way.size()) { ball.anchor.end(); return; }
                if (ball.homeward) { ball.homeward = false; ball.strike(home, Ball.What.BAT, 0); speed[0] = Ball.DRIVEN; }
            }
            Stop goal = way.get(next[0]);
            ball.homeward = goal.what == null;
            V step = goal.at.sub(ball.anchor.at());
            if (step.length() > speed[0]) { ball.anchor.move(ball.anchor.at().add(step.unit().mul(speed[0]))); return; }
            ball.anchor.move(goal.at); speed[0] = Ball.SPEED; next[0]++;
            if (goal.what == null) { ball.wait = Ball.DANCE; return; }
            if (goal.what == Ball.What.BUMPER) ball.strength += .1;
            ball.wait = Ball.STOP + 1; ball.strike(goal.at, goal.what, goal.points);
        }, Stand.FEET);
    }

    static Preview gate() {
        int length = 130;
        TechDemo demo = new TechDemo(length); V near = new V(0, 0, -3), far = new V(0, 0, 5);
        Rig rig = Rig.gate(new V(0, 1.1, -5.5), new Gate(1), new Anchor(far).turn(new V(0, 0, -1)));
        rig.anchor = new Anchor(near).turn(V.FORWARD);
        demo.show(0, rig, near, length); demo.show(0, rig.far, far, length);
        demo.wire();
        Anchor traveller = doll(demo, 24, near, Doll.FRIEND, 96), foe = doll(demo, 0, new V(1.2, 0, 5.4), Doll.FOE, 120);
        return demo.run(t -> {
            rig.age = rig.far.age = t;
            if (t == Kind.GATE.ready + 1) demo.wires.stretch(Wires.LINK, rig, rig.far, Long.MAX_VALUE);
            rig.charge = t >= 34 && t < 46 ? (t - 33) / 12.0 : 0; rig.far.charge = t >= 82 && t < 94 ? (t - 81) / 12.0 : 0;
            if (t == 18 || t == 66) foe.move(foe.at().add(new V(.7, 0, .3)));
            if (t == 46) traveller.move(far);
            if (t == 94) traveller.move(near);
            if (t == 46) { rig.gate.left[0]++; rig.gate.came[1]++; }
            if (t == 94) { rig.gate.left[1]++; rig.gate.came[0]++; }
            if (t == 18 || t == 66) rig.far.fire(List.of(foe.at().add(new V(0, 1, 0))));
            if (t == 58) foe.move(new V(1, 0, 5.3));
            if (t == length - 20) { rig.anchor.end(); rig.far.anchor.end(); }
        }, Stand.AHEAD);
    }

    static Preview claw() {
        int length = 104, held = 10 + Grab.DROP, let = 66, down = let + 9;
        TechDemo demo = new TechDemo(length); V start = new V(-2.4, 1.8, 0), end = new V(2.2, 0, 1.2);
        Rig mine = new Rig(Kind.MINE, new V(2, .4, .6), 3, new Anchor(end).turn(V.FORWARD));
        demo.line.add(0, TechVfx.machine(mine, length), end);
        Grab grab = new Grab(null, null, new Anchor(start)); grab.roof = 7.6;
        demo.line.add(10, new ClawVfx(grab, new V(-2.4, 0, 0), V.FORWARD), new V(-2.4, 0, 0));
        Anchor caught = doll(demo, 0, new V(-2.4, 0, 0), Doll.FOE, length - 4);
        return demo.run(t -> {
            if (t == held) grab.turn(Grab.Phase.HOLD);
            double up = VfxShapes.smooth(VfxShapes.span(t, held + Grab.SQUEEZE, held + 18)), over = VfxShapes.smooth(VfxShapes.span(t, held + 10, let - 4)), fall = VfxShapes.in(VfxShapes.span(t, let, down));
            grab.left = 1 - VfxShapes.span(t, held, held + 60);
            grab.head.move(new V(start.x() + (end.x() - start.x()) * over, 1.8 + 4 * up - 4 * fall, end.z() * over));
            grab.below = grab.head.at().scale(new V(1, 0, 1)); grab.prize = grab.below.sub(end).length() < 2;
            caught.move(grab.head.at().sub(new V(0, 1.8, 0)));
            if (t == let) grab.turn(Grab.Phase.FALL);
            if (t == down) { grab.landed = end; grab.turn(Grab.Phase.OVER); mine.armed = true; mine.blown = true; mine.anchor.end(); }
        }, Stand.AHEAD);
    }

    static Preview storey() {
        TechDemo demo = new TechDemo(150); Rig turret = demo.put(0, Kind.TURRET, V.ZERO, 0, 144); V foe = new V(3, 1, 5), rack = TechVfx.Turret.RACK;
        WalkerVfx.Salvo flight = new WalkerVfx.Salvo(rack, V.FORWARD, 2);
        demo.line.add(30, flight, V.ZERO);
        doll(demo, 0, new V(3, 0, 5), Doll.FOE, 146);
        return demo.run(t -> {
            turret.look = t < 22 ? null : foe;
            if (t > 24 && t < 128 && t % 14 == 0) turret.fire(List.of(foe));
            if (t == 30) { turret.storey = 1; turret.crate = new V(0, 1.1, -3.5); }
            for (int i = 0; i < 2; i++) {
                int own = t - 56 - i * 45;
                if (own == 0) { turret.rockets++; flight.rockets[i] = new Anchor(rack); }
                if (own > 0 && own <= 14) flight.rockets[i].move(VfxMath.bezier(rack, rack.add(new V(.4, 3, .6)), new V(2, 5, 3.5), foe, own / 14.0));
                if (own == 14) flight.rockets[i].end();
            }
        }, Stand.AHEAD);
    }

    static Preview jump() {
        TechDemo demo = new TechDemo(76); V place = new V(0, 0, -1);
        Rig mine = new Rig(Kind.MINE, new V(0, .4, -1.4), 3, new Anchor(place).turn(V.FORWARD));
        demo.line.add(0, TechVfx.machine(mine, 76), place);
        Anchor flyer = new Anchor(place);
        demo.line.add(26, new TechVfx.Leap(flyer), place);
        Anchor jumper = doll(demo, 0, place, Doll.FRIEND, 74);
        return demo.run(t -> {
            if (t == 26) { mine.blown = true; mine.anchor.end(); }
            int own = t - 26;
            if (own > 0) flyer.move(place.add(new V(0, Math.max(0, .92 * own - .0315 * own * own), .3 * own)));
            jumper.move(flyer.at());
        }, Stand.AHEAD);
    }

    static Preview medic() {
        TechDemo demo = new TechDemo(120); Rig drone = demo.put(0, Kind.DRONE, new V(-1.35, 2.3, 1.2), 0, 116); V friend = new V(1.6, 0, 4);
        doll(demo, 0, friend, Doll.FRIEND, 116);
        return demo.run(t -> {
            drone.care = Math.max(.01, t % 40 / 40.0);
            if (t == 28 || t == 68) { drone.nursed++; drone.own = false; drone.patient = new Anchor(friend); }
            if (t == 92) { drone.nursed++; drone.own = true; drone.patient = new Anchor(V.ZERO); }
        }, Stand.FEET);
    }
}
