package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** For one leap the beast is there. */
final class BeastkinVfx {
    private BeastkinVfx() {}
    private static final Look FUR = Look.block("stripped_jungle_log"), MANE = Look.block("hay_block"), MUZZLE = Look.block("stripped_birch_wood"), DARK = Look.block("black_concrete");

    static final class Pounce extends TrackedEffect {
        Pounce(Anchor anchor) { super(anchor, 20, 6); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = 1.1 * pop(span(age, 0, 4)) * (1 - in(closing)), reach = out(span(age, 2, 8)) - 1.3 * in(span(age, 9, 14)), bite = age < 8 ? .5 * out(span(age, 2, 6)) : .5 * (1 - in(span(age, 8, 12)));
            if (size < .03) return;
            V skull = new V(0, 2.5, .1);
            Quat nod = Quat.axis(LEFT, -.2 + .45 * span(age, 4, 14));
            put(c, 0, FUR, skull, nod, size, new V(0, 0, 0), new V(.74, .62, .62));
            put(c, 1, MUZZLE, skull, nod, size, new V(0, -.1, .46), new V(.42, .26, .4));
            put(c, 2, DARK, skull, nod, size, new V(0, .02, .67), new V(.18, .12, .06));
            put(c, 3, MUZZLE, skull, nod.mul(Quat.axis(LEFT, bite)), size, new V(0, -.31, .36), new V(.34, .1, .44));
            for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 4 : 11;
                put(c, k, GLOW, skull, nod, size, side(s, .21, .11, .31), new V(.14, .1, .05));
                put(c, k + 1, FUR, skull, nod, size, side(s, .27, .4, -.02), new V(.2, .22, .12));
                put(c, k + 2, BONE, skull, nod, size, side(s, .13, -.3, .58), new V(.07, .2, .07));
                // Fore paws left and right of the jumper, claws out.
                V paw = side(s, .72, 1.02 + .18 * reach, .3 + .75 * reach);
                Quat push = Quat.axis(LEFT, .35 - .7 * reach);
                put(c, k + 3, FUR, paw, push, size, V.ZERO, new V(.3, .3, .62));
                for (int i = -1; i <= 1; i++) put(c, k + 5 + i, BONE, paw, push.mul(Quat.axis(LEFT, .5)), size, new V(i * .1, .03, .46), new V(.06, .06, .3));
            }
            put(c, 18, MANE, skull, nod, size, new V(0, .02, -.36), new V(.94, .94, .3));
            put(c, 19, MANE, skull, nod.mul(Quat.axis(V.FORWARD, Math.PI / 4)), size, new V(0, .02, -.5), new V(.62, .62, .2));
            for (int i = 0; i < 9; i++) {
                double a = i * Math.PI * 2 / 9;
                put(c, 20 + i, MANE, skull, nod.mul(Quat.axis(V.FORWARD, a)), size, new V(0, .5 + .05 * Math.sin(age + i), -.14), new V(.36, .36, .34));
            }
            if (age < 12) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "hay_block"), new V(.5 * jitter(c.seed(), age * 3 + i), .6 + noise(c.seed(), age + i), -.6));
            if (age == 0) { wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 14, .2); c.sound(Layer.IMPACT, "entity.ravager.attack", .7f, 1.3f); c.sound(Layer.BODY, "entity.goat.long_jump", 1f, .7f); }
            if (age == 3) c.sound(Layer.IMPACT, "entity.polar_bear.warning", .8f, 1.2f);
        }
        private static void put(Canvas c, int slot, Look look, V center, Quat turn, double size, V at, V scale) { c.model(slot, look, center.add(turn.rotate(at.mul(size))), scale.mul(size), turn); }
    }
    /** Claws on both hands until the first hit. */
    static final class Claws extends TrackedEffect {
        Claws(Anchor anchor, int ticks) { super(anchor, ticks, 5); }
        @Override public int sampleBudget() { return 20; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 12, 17)) * (1 - closing);
            if (size < .03) return;
            for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 3; i++)
                column(c, (s < 0 ? 0 : 3) + i, BONE, side(s, .38 + .06 * i, .78, .12), side(s, .1 * (i - 1), -.45, 1), .36 * size, .055, 0);
        }
    }
    /** Three furrows through the body. Shown at the victim's feet, facing away from the attacker. */
    static final class Rend implements Effect {
        private static final Look WOUND = Look.block("red_stained_glass");
        @Override public int duration() { return 16; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 3; i++) {
                double run = out(span(age, i, i + 4)), thin = 1 - in(span(age, 6 + i, 15));
                if (run <= 0 || thin < .03) continue;
                List<V> cut = new ArrayList<>();
                for (int k = 0; k <= 4; k++) {
                    double t = run * k / 4;
                    cut.add(new V(.95 - 1.75 * t + (i - 1) * .34, 2.05 - 1.75 * t + (i - 1) * .2, -.55 - .34 * Math.sin(Math.PI * t)));
                }
                for (int k = 0; k < 4; k++) {
                    double w = Math.sin(Math.PI * (k + .7) / 4.6) * thin;
                    c.beam(i * 8 + k, BONE, cut.get(k), cut.get(k + 1), .09 * w + .005); c.beam(i * 8 + 4 + k, WOUND, cut.get(k), cut.get(k + 1), .22 * w + .005);
                }
                if (age == i) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", .7f, .7f + .12f * i); for (int k = 0; k < 4; k++) c.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), cut.get(k)); }
            }
            if (age == 2) { burst(c, Layer.IMPACT, ParticleKind.DAMAGE, new V(0, 1.1, -.4), 9, .2); c.sound(Layer.IMPACT, "entity.player.attack.crit", 1f, .7f); c.sound(Layer.BODY, "entity.wolf.growl", .7f, .8f); }
        }
    }

    // ---- the nose

    /** A paw above the head of whoever smells of blood, outlined through every wall. It turns to the hunter and grows with the distance. The canvas stands at the victim's feet. */
    static void scent(Canvas c, MarkField.Spot spot, V hunter) {
        V to = c.local(hunter); double away = Math.hypot(to.x(), to.z()), size = pop(span(spot.since, 0, 6)) * (.8 + Math.min(1.4, away * .05));
        if (size < .03) return;
        Quat turn = away < .1 ? Quat.IDENTITY : Quat.look(new V(to.x(), 0, to.z())); V at = new V(0, spot.height + .75 + .05 * Math.sin(spot.since * .15), 0); Look nose = Look.block("red_terracotta").glow(0xFF5A3C);
        c.model(0, nose, at, new V(.24, .18, .06).mul(size), turn);
        for (int i = -1; i <= 1; i++) c.model(2 + i, nose, at.add(turn.rotate(new V(i * .14, i == 0 ? .21 : .15, 0).mul(size))), new V(.1, .13, .06).mul(size), turn.mul(Quat.axis(V.FORWARD, -i * .35)));
        if (spot.since == 0) c.soundAt(Layer.BODY, to, "entity.fox.sniff", .5f, .8f);
    }

    // ---- demonstrations

    /** Where the last leap of the runner goes. */
    private static final V LEAP = new V(-.54, 0, .84);
    static Timeline scene(String skill) {
        Anchor hero = new Anchor(V.ZERO);
        return switch (skill) {
            case "beastkin_pounce" -> Timeline.of(54).each(age -> { double t = span(age, 2, 13); hero.move(new V(0, 1.5 * swell(t), 3.6 * t)); })
                    .add(0, new Statue(hero, 54)).add(0, new Pounce(hero)).add(0, new Claws(hero, 24)).add(0, new Dummy(54), new V(0, 0, 5)).add(19, new Rend(), new V(0, 0, 5));
            case "beastkin_bone" -> {
                Anchor first = new Anchor(V.ZERO), second = new Anchor(V.ZERO), prey = new Anchor(V.ZERO);
                yield Timeline.of(130).each(age -> {
                    hero.move(new V(0, 0, age < 84 ? 1.6 * (1 - smooth(span(age, 12, 20))) : 1.6 * smooth(span(age, 84, 96)))); prey.move(new V(0, 0, 6.5 - 3.4 * span(age, 26, 58)));
                    if (age == 58) second.end(); if (age == 98) first.end();
                }).add(0, new Statue(hero, 130)).add(0, new BeastkinHunt.Mound(second, 90), new V(0, 0, 3.1)).add(22, new BeastkinHunt.Mound(first, 100), new V(0, 0, 1.6)).add(0, new Walker(prey, 130))
                        .add(58, new BeastkinHunt.Jaws(new Anchor(V.ZERO), 24, .6), new V(0, 0, 3.1)).add(98, new BeastkinHunt.Treat(), new V(0, 0, 1.6));
            }
            case "beastkin_run" -> {
                Anchor runner = new Anchor(V.ZERO).turn(V.FORWARD), leaper = new Anchor(V.ZERO).turn(V.FORWARD);
                yield Timeline.of(110).each(age -> {
                    double t = span(age, 6, 52), a = t * Math.PI * 1.5; V at, way;
                    if (age < 58) { at = new V(2.6 - 2.6 * Math.cos(a), 0, 2.6 * Math.sin(a) + 1); way = new V(Math.sin(a), 0, Math.cos(a)); } else { at = new V(2.6, 0, -1.6).lerp(new V(.35, 0, 1.9), span(age, 58, 70)).add(new V(0, 1.1 * swell(span(age, 58, 70)), 0)); way = LEAP; }
                    hero.move(at).turn(way); runner.move(at).turn(way); leaper.move(at).turn(way);
                    if (age == 58) runner.end();
                }).add(0, new Statue(hero, 110)).add(0, new BeastkinHunt.Gallop(runner, 108, 3)).add(0, new Dummy(110), new V(-.5, 0, 3.2)).add(14, new BeastkinHunt.Rake(false), new V(-.5, 0, 3.2), new V(.64, 0, .76))
                        .add(58, new BeastkinHunt.Dive(leaper, 18)).add(69, new BeastkinHunt.Rake(true), new V(-.5, 0, 3.2), LEAP).add(70, new BeastkinHunt.Skid(), new V(.35, 0, 1.9), LEAP);
            }
            default -> null;
        };
    }
    /** A straw dummy on its way. */
    private static final class Walker extends TrackedEffect {
        private final Dummy dummy;
        Walker(Anchor anchor, int ticks) { super(anchor, ticks, 1); dummy = new Dummy(ticks); }
        @Override protected void draw(int age, double closing, Canvas c) { dummy.frame(age, c); }
    }
}
