package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** A curtain falls, and the stage is empty. */
final class DarkElfVfx {
    private DarkElfVfx() {}
    private static final Look VIOLET = Look.block("purpur_block"), AMETHYST = Look.block("amethyst_block"), VEIL = Look.block("purple_stained_glass");

    static final class Curtain implements Effect {
        static final int GONE = 8;
        private static final int STRIPS = 14;
        @Override public int duration() { return 30; }
        @Override public void frame(int age, Canvas c) {
            double lift = in(span(age, GONE + 4, GONE + 14));
            for (int i = 0; i < STRIPS; i++) {
                double fall = in(span(age, i % 3, 5 + i % 3)), a = i * Math.PI * 2 / STRIPS + .05 * jitter(c.seed(), i), sway = .04 * Math.sin(age * .5 + i);
                double bottom = 4.6 * (1 - fall) + 3.1 * lift, long_ = (2.75 + .35 * noise(c.seed(), i)) * out(span(age, 0, 3)) * (1 - lift);
                if (long_ < .05) continue;
                // Pointed strips: the shard below hangs out of the cloth above.
                V foot = VfxMath.polar(1.12 + sway, a, bottom + .25), face = VfxMath.polar(1, a, 0);
                // Before the wearer's own face hangs only what one can look through.
                c.model(i * 2, i % 3 == 2 ? VIOLET : VEIL, foot.add(new V(0, long_ / 2, 0)), new V(.5, long_, .07), Quat.look(face));
                c.model(i * 2 + 1, AMETHYST, foot, new V(.26, .26, .09), Quat.look(face).mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            }
            if (age == GONE) {
                burst(c, Layer.IMPACT, ParticleKind.WITCH, new V(0, 1, 0), 16, .12); wave(c, Layer.BODY, ParticleKind.ASH, new V(0, .1, 0), 16, .1);
                c.sound(Layer.IMPACT, "entity.illusioner.mirror_move", .9f, .7f); c.sound(Layer.BODY, "block.amethyst_block.break", 1f, .6f);
            }
            debris(c, 40, AMETHYST, 7, new V(0, 1.4, 0), .12, .16, age - GONE, age < GONE ? .001 : .17 * (1 - span(age, 18, 29)) + .005);
            c.model(50, Look.sheet(0x88200A33), new V(0, .03, 0), 2.6 * out(span(age, 2, 8)) * (1 - in(span(age, 18, 29))) + .01, flat(.4));
            if (age == 0) c.sound(Layer.WARNING, "block.amethyst_cluster.place", 1f, .5f);
        }
    }
    /** Three shards at knee height: seen again, but still hard to hit. */
    static final class Shards extends TrackedEffect {
        Shards(Anchor anchor, int ticks) { super(anchor, ticks, 6); }
        @Override public int sampleBudget() { return 30; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 0, 6)) * (1 - closing);
            if (size > .03) for (int i = 0; i < 3; i++) {
                double a = age * .11 + i * Math.PI * 2 / 3;
                crystal(c, i * 2, i == 0 ? VIOLET : AMETHYST, VfxMath.polar(.82 + .6 * closing, a, .28 + .1 * Math.sin(age * .17 + i)), VfxMath.polar(.25, a + 1.2, 1), .5 * size, .15 * size, age * .1);
            }
            if (age % 6 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.WITCH), VfxMath.polar(.8, age * .11, .5));
        }
    }
    /** Two long blades cross in the victim's chest and break. Facing away from the attacker. */
    static final class Ambush implements Effect {
        private static final Blade BLADE = Blade.of("amethyst_block", "purple_stained_glass", "purpur_block", "obsidian");
        private static final int MEET = 4;
        @Override public int duration() { return 20; }
        @Override public void frame(int age, Canvas c) {
            double in = in(span(age, 0, MEET)), gone = in(span(age, 9, 15));
            for (int s = -1; s <= 1; s += 2) {
                V way = side(s, -.62, -.78, .25).unit(), grip = side(s, 1.05, 2.5, -.9).sub(way.mul(2.4 * (1 - in)));
                sword(c, s < 0 ? 0 : 5, BLADE, grip, way, new V(0, .3, -1), 2.5 * (1 - gone) * out(span(age, 0, 2)));
            }
            if (age >= MEET) debris(c, 12, AMETHYST, 9, new V(0, 1.2, -.3), .17, .24, age - MEET, .2 * (1 - span(age, 13, 20)) + .005);
            if (age == 0) c.sound(Layer.WARNING, "item.trident.throw", .6f, 1.6f);
            if (age == MEET) {
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xB477FF), new V(0, 1.2, -.3)); burst(c, Layer.IMPACT, ParticleKind.WITCH, new V(0, 1.2, -.2), 20, .2);
                c.sound(Layer.IMPACT, "entity.player.attack.crit", 1f, .6f); c.sound(Layer.IMPACT, "block.amethyst_block.break", 1f, .8f); c.sound(Layer.BODY, "item.trident.hit", .8f, .8f);
            }
        }
    }

    // ---- demonstrations

    static Timeline scene(String skill) {
        return switch (skill) {
            case "dark_elf_veil" -> {
                Anchor seen = new Anchor(V.ZERO);
                yield Timeline.of(74).each(age -> { if (age == Curtain.GONE) seen.end(); }).add(0, new Statue(seen, 70)).add(0, new Curtain()).add(0, new Dummy(74), new V(0, 0, 4))
                        .add(38, new Ambush(), new V(0, 0, 4)).add(38, new Statue(new Anchor(V.ZERO), 36), new V(0, 0, 2.4)).add(40, new Shards(new Anchor(V.ZERO), 34), new V(0, 0, 2.4));
            }
            case "dark_elf_sleep" -> {
                Anchor elf = new Anchor(V.ZERO).turn(V.FORWARD), head = new Anchor(new V(0, 1.85, 3.4)), sleeper = new Anchor(V.ZERO); V bed = new V(0, 0, 3.4);
                yield Timeline.of(104).each(age -> { elf.move(new V(0, 0, 1.4 * smooth(span(age, 46, 58)))); if (age == 66) { sleeper.phase = DarkElfNight.Slumber.WOKEN; sleeper.end(); } }).add(0, new Statue(elf, 104)).add(0, new Dummy(104), bed)
                        .add(4, new DarkElfNight.Powder(new Anchor(V.ZERO).turn(V.FORWARD), head)).add(4 + DarkElfNight.Powder.LAND, new DarkElfNight.Slumber(sleeper, 80, 1.87, .6, false), bed, new V(0, 0, -1))
                        .add(66, new DarkElfNight.Alarm(new Anchor(V.ZERO)), new V(0, 1.85, 3.4));
            }
            case "dark_elf_moths" -> {
                Anchor before = new Anchor(V.ZERO), swarm = new Anchor(V.ZERO).turn(V.FORWARD), bitten = new Anchor(new V(0, 1.1, 2.5)).turn(V.FORWARD);
                yield Timeline.of(80).each(age -> {
                    double t = span(age, 10, 34); V at = new V(-1.6 * swell(t * .5), 0, 5.2 * t); swarm.move(at);
                    if (age == 10) before.end(); if (age == 36) { swarm.end(); bitten.end(); }
                }).add(0, new Statue(before, 80)).add(0, new Dummy(80), new V(0, 0, 2.5)).add(10, new DarkElfNight.Moths(swarm, 40, 5)).add(19, new DarkElfNight.Clinging(bitten, swarm, 50, .6), new V(0, 1.1, 2.5)).add(36, new DarkElfNight.Whole(), new V(-1.6, 0, 5.2)).add(36, new Statue(new Anchor(V.ZERO), 44), new V(-1.6, 0, 5.2));
            }
            default -> null;
        };
    }
}
