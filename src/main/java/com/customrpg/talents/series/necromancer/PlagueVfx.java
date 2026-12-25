package com.customrpg.talents.series.necromancer;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.talents.series.necromancer.Bones.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The rot: bone-rimmed boils on a body and the flies that carry it on. */
final class PlagueVfx {
    private PlagueVfx() {}
    /** Ticks the flies need to the next body. */
    static final int FLY = 9;
    private static final Look PUS = Look.block("green_terracotta"), WING = Look.block("bone_block[axis=y]");
    private static final int OLIVE = 0x4B5320;

    /** 2 slots. A swollen lump in a rim of bone; out is where it grows to. */
    private static void boil(Canvas c, int slot, V at, V out, double size) {
        if (size < .03) return;
        Quat turn = Quat.stand(out);
        c.model(slot, BONE, at, new V(1.4, .3, 1.4).mul(size), turn);
        c.model(slot + 1, PUS, at.add(out.unit().mul(.34 * size)), new V(1.02, 1.05, 1.02).mul(size), turn.mul(Quat.axis(V.UP, Math.PI / 4)));
    }
    /** 2 slots. Body and beating wings. */
    private static void fly(Canvas c, int slot, V at, V way, double size, int age) {
        Quat turn = Quat.look(way);
        c.model(slot, VOID, at, new V(.1, .09, .16).mul(size), turn);
        c.model(slot + 1, WING, at.add(new V(0, .06 * size, 0)), new V(age % 4 < 2 ? .24 : .14, .02, .09).mul(size), turn);
    }
    /** 12 slots. Three boils that swell until the next beat, three flies. */
    static void boils(Canvas c, MarkField.Spot spot, int age) {
        double wide = Math.clamp(Math.sqrt(spot.width / .6), .8, 1.8), grown = pop(span(spot.since, 0, 8)), beat = spot.since % 20 / 20.0;
        double size = (.21 + .11 * Math.min(1, spot.since / 160.0)) * wide * grown * (.82 + .34 * in(beat));
        for (int i = 0; i < 3; i++) {
            double a = i * Math.PI * 2 / 3 + .5 + (spot.seed & 7);
            V out = VfxMath.polar(1, a, .12);
            boil(c, i * 2, out.mul(spot.width * .5 + .04).add(new V(0, spot.height * (.42 + .2 * i), 0)), out, size * (i == 1 ? 1.25 : 1));
            double turn = age * (.23 + .05 * i) + i * 2.1, far = spot.width * .5 + .42 + .12 * Math.sin(age * .31 + i);
            V at = VfxMath.polar(far, turn, spot.height * (.55 + .2 * i) + .16 * Math.sin(age * .4 + i * 2)), next = VfxMath.polar(far, turn + .2, at.y());
            fly(c, 6 + i * 2, at, next.sub(at), grown * wide, age + i);
        }
        if (spot.since > 0 && spot.since % 20 == 0) {
            for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "green_terracotta"), VfxMath.polar(spot.width * .6, i * 1.6 + spot.since, spot.height * (.4 + .12 * i)));
            c.sound(Layer.BODY, "entity.slime.squish_small", .4f, .6f);
        }
    }

    /** Flies on their way from one place to one or more bodies. */
    static final class Swarm extends TrackedEffect {
        /** Out of the caster's hand with a skull; from one sick body to the next; out of a body that burst. */
        static final int THROWN = 0, JUMP = 1, BURST = 2;
        private static final int SETTLE = 14;
        private final List<Anchor> goals; private final int how; private final double radius;
        Swarm(Anchor from, List<Anchor> goals, int how, double radius) { super(from, FLY + SETTLE + 1, 1); this.goals = List.copyOf(goals); this.how = how; this.radius = radius; }
        @Override public double extent() { return 26; }
        @Override public int modelBudget() { return 64; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int n = 0; n < goals.size(); n++) flight(c, 10 * n, age, n, goals.get(n).at().sub(anchor.at()));
            if (how == BURST) burst(c, age);
            if (how == THROWN && age == 0) { c.sound(Layer.WARNING, "entity.silverfish.ambient", .8f, .5f); c.sound(Layer.WARNING, "entity.skeleton.hurt", .6f, .7f); }
            if (how == JUMP && age == 0) c.sound(Layer.WARNING, "entity.silverfish.step", .7f, 1.4f);
        }
        /** 10 slots. */
        private void flight(Canvas c, int slot, int age, int n, V to) {
            if (age >= FLY) {
                if (age == FLY) {
                    for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "green_terracotta"), to.add(scatter(n, i).mul(.4)));
                    c.soundAt(Layer.IMPACT, to, "entity.slime.attack", .6f, .6f);
                    if (how == THROWN) c.soundAt(Layer.IMPACT, to, "block.bone_block.break", .8f, .8f);
                }
                return;
            }
            double t = smooth(age / (double) FLY), far = to.length(), size = how == THROWN ? .35 + .65 * span(age, 0, 4) : 1;
            V side = new V(to.z(), 0, -to.x()).unit(), rise = new V(0, how == THROWN ? .35 : Math.min(1.3, .3 + far * .1), 0);
            V at = to.mul(t).add(rise.mul(swell(t))).add(side.mul(.35 * Math.sin(t * 6 + n) * swell(t)));
            V way = to.length() < .1 ? V.FORWARD : to;
            if (how == THROWN) head(c, slot, BONE, at, Quat.look(way).mul(Quat.axis(V.FORWARD, age * .35)), .46 * size, .5 + .3 * Math.sin(age));
            else boil(c, slot, at, new V(Math.sin(age), 1, Math.cos(age)), .26);
            for (int i = 0; i < 3; i++) {
                V trail = way.unit().mul(-.25 - .22 * i), loop = side.mul(.38 * Math.sin(age * 1.1 + i * 2.1)).add(new V(0, .38 * Math.cos(age * 1.1 + i * 2.1), 0));
                fly(c, slot + 4 + i * 2, at.add(trail).add(loop.mul(size)), way, 1.35 * size, age + i);
            }
            if (age % 2 == 0) c.point(Layer.BODY, Paint.dust(OLIVE, .7f), at);
        }
        /** 14 slots from 50. The boils of the dead one go off together: rims fly, lumps drop, a ring shows how far it reaches. */
        private void burst(Canvas c, int age) {
            double open = out(span(age, 0, 6)), gone = in(span(age, 10, 22));
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4 + .3 * jitter(c.seed(), i), far = (1.2 + 1.5 * noise(c.seed(), i + 9)) * open, high = Math.max(-.55, .9 * open * noise(c.seed(), i + 20) + .14 * age - .024 * age * age);
                V at = VfxMath.polar(far, a, high);
                c.model(50 + i, BONE, at, new V(.3, .1, .16).mul(1.3 * (1 - gone)), Quat.axis(VfxMath.polar(1, a + 1.5, 0), age * .5));
                if (i < 6) c.model(58 + i, PUS, at.mul(.62).add(new V(0, .1, 0)), .24 * (1 - gone), Quat.axis(new V(1, 1, 0), age * .4 + i));
            }
            if (age <= 6 && age % 2 == 0) circle(c, Layer.OUTLINE, Paint.dust(OLIVE, 1.1f), new V(0, -.5, 0), V.UP, radius * open + .2, 22, 0);
            if (age == 0) {
                for (int i = 0; i < 14; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "green_terracotta" : "bone_block"), scatter(5, i).mul(.6));
                c.sound(Layer.IMPACT, "entity.slime.squish", 1f, .5f); c.sound(Layer.IMPACT, "block.bone_block.break", .9f, .6f);
            }
        }
    }
    /** One falls ill, passes it on, dies of it, and his neighbours have it too. */
    static Effect demonstration() {
        V[] at = {new V(0, 0, 5), new V(2.2, 0, 6), new V(-2, 0, 6.6)};
        MarkField.Spot[] spots = new MarkField.Spot[3];
        for (int i = 0; i < 3; i++) { spots[i] = new MarkField.Spot(at[i], i * 3 + 1); }
        int[] from = {FLY, 40 + FLY, 78 + FLY}, to = {78, 130, 130};
        Timeline scene = Timeline.of(132);
        for (int i = 0; i < 3; i++) {
            MarkField.Spot spot = spots[i];
            int length = to[i] - from[i];
            scene.add(from[i], new Effect() {
                @Override public int duration() { return length; }
                @Override public void frame(int age, Canvas c) { spot.since = age; boils(c, spot, age); victim(c, 20); }
            }, at[i]);
        }
        V belt = new V(0, 1.08, 0), hand = new V(-.45, 1, .9);
        return scene.add(0, swarm(hand, at[0].add(belt), Swarm.THROWN), hand).add(40, swarm(at[0].add(belt), at[1].add(belt), Swarm.JUMP), at[0].add(belt))
                .add(78, swarm(at[0].add(new V(0, .7, 0)), at[2].add(belt), Swarm.BURST), at[0].add(new V(0, .7, 0)));
    }
    /** 4 slots. Somebody to be ill. */
    private static void victim(Canvas c, int slot) {
        Look flesh = Look.block("gray_terracotta");
        c.model(slot, flesh, new V(0, .38, 0), new V(.46, .76, .26), Quat.IDENTITY); c.model(slot + 1, flesh, new V(0, 1.1, 0), new V(.5, .7, .28), Quat.IDENTITY);
        c.model(slot + 2, flesh, new V(0, 1.68, 0), new V(.44, .44, .44), Quat.IDENTITY); c.model(slot + 3, flesh, new V(0, 1.12, 0), new V(.92, .62, .22), Quat.IDENTITY);
    }
    private static Swarm swarm(V from, V to, int how) { return new Swarm(new Anchor(from).turn(V.FORWARD), List.of(new Anchor(to)), how, 4); }
}
