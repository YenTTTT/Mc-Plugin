package com.customrpg.crown.boss;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** The signs every boss shares. Gold always means: something good for you. */
public final class BossVfx {
    private BossVfx() {}
    public static final Look GOLD = Look.block("gold_block"), LIGHT = Look.block("ochre_froglight[axis=y]");
    private static final Look RED = Look.block("red_stained_glass"), EMBER = Look.block("redstone_block");
    private static final int SHINE = 0xFFD75A;

    /** One sound at a place. */
    record Cue(String sound, float volume, float pitch) implements Effect {
        @Override public int duration() { return 1; }
        @Override public void frame(int age, Canvas c) { c.sound(Layer.IMPACT, sound, volume, pitch); }
    }

    /**
     * The boss is open. A golden arrow hangs over it, and a ring of twelve pieces on the floor goes out one after the
     * other, so everybody sees how much time is left.
     */
    static final class Opening implements Effect {
        private static final int PIECES = 12;
        private final double height, radius;
        private int ticks;
        Opening(double height, double radius, int ticks) { this.height = height; this.radius = radius; this.ticks = ticks; }
        void longer(int more) { ticks += more; }
        @Override public int duration() { return ticks + 8; }
        @Override public void frame(int age, Canvas c) {
            double in = pop(span(age, 0, 8)), out = 1 - in(span(age, ticks, ticks + 8)), left = 1 - span(age, 4, ticks);
            for (int i = 0; i < PIECES; i++) {
                double mine = Math.clamp(left * PIECES - i, 0, 1), a = -Math.PI * 2 * i / PIECES, size = in * out * mine;
                if (size < .05) continue;
                V at = VfxMath.polar(radius * (1.5 - .5 * in), a, .07 + .05 * (1 - mine));
                c.model(i, i % 3 == 0 ? LIGHT : GOLD, at, new V(radius * .42 * size, .08, .16), Quat.axis(V.UP, a));
            }
            double hurry = left < .3 ? .75 + .25 * Math.sin(age * .9) : 1, bob = height + .95 + Math.sin(age * .22) * .12 + .6 * (1 - in), big = .9 * in * out * hurry;
            if (big > .03) {
                column(c, 14, LIGHT, new V(0, bob, 0), new V(0, 1, 0), big * .75, big * .2, age * .12);
                for (int i = 0; i < 4; i++) {
                    V wing = VfxMath.polar(1, i * Math.PI / 2 + age * .12, 0);
                    c.beam(15 + i, GOLD, new V(0, bob - big * .3, 0), new V(wing.x() * big * .42, bob + big * .22, wing.z() * big * .42), big * .16);
                }
            }
            if (age == 0) {
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, SHINE), new V(0, height * .55, 0));
                burst(c, Layer.IMPACT, ParticleKind.WAX_ON, new V(0, height * .55, 0), 26, .5);
                wave(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, .25, 0), 24, .5);
                c.sound(Layer.IMPACT, "item.shield.break", .9f, .7f);
                c.sound(Layer.IMPACT, "block.beacon.power_select", .9f, 1.5f);
            }
            if (age < ticks && age % 3 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.WAX_ON, V.UP, .12), VfxMath.polar(radius * .6, age * 1.9, .3 + height * .5 * noise(c.seed(), age)));
            if (age > 0 && age < ticks && age % 20 == 0) c.sound(Layer.BODY, "block.note_block.bell", .5f, left < .3 ? 1.6f : 1.2f);
            if (age == ticks) c.sound(Layer.BODY, "block.beacon.deactivate", .6f, 1.6f);
        }
    }

    /** Golden splinters that circle something players should strike. Draw it inside the effect of that thing, in five slots. */
    public static void beckon(Canvas c, int slot, V at, double radius, double size, int age) {
        for (int i = 0; i < 4; i++) {
            double a = age * .11 + i * Math.PI / 2, reach = radius * (1 + .16 * Math.sin(age * .3));
            V from = at.add(VfxMath.polar(reach + .34, a, 0)), to = at.add(VfxMath.polar(reach, a, 0));
            if (size > .05) c.beam(slot + i, i % 2 == 0 ? GOLD : LIGHT, from, from.lerp(to, size), .1 * size);
        }
        if (age % 5 == 0 && size > .5) c.point(Layer.OUTLINE, Paint.of(ParticleKind.WAX_ON), at.add(VfxMath.polar(radius, age * .7, .1)));
    }

    /** It has lost its patience: red heat stands on its back and beats like a heart. */
    static final class Rage extends TrackedEffect {
        Rage(Anchor anchor) { super(anchor, VfxRuntime.MAX_DURATION, 10); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double beat = .75 + .25 * Math.abs(Math.sin(age * .25));
            for (int i = 0; i < 5; i++) {
                double a = Math.PI + (i - 2) * .55, tall = (.8 + .5 * noise(7, i)) * beat * out(span(age, i * 2, i * 2 + 12)) * (1 - closing);
                if (tall > .05) column(c, i, i % 2 == 0 ? RED : EMBER, VfxMath.polar(.5, a, 1.3), new V(Math.sin(a) * .6, 1, Math.cos(a) * .6), tall, .16, age * .1 + i);
            }
            if (age % 3 == 0 && closing == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.LARGE_SMOKE, V.UP, .08), VfxMath.polar(.5, Math.PI + jitter(c.seed(), age), 1.8));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.ravager.roar", .9f, .6f); burst(c, Layer.IMPACT, ParticleKind.CRIMSON_SPORE, new V(0, 1.4, 0), 30, .4); }
        }
    }

    /** Nobody is left to fight. It sinks into the floor. */
    static final class Vanish implements Effect {
        private final String block;
        Vanish(String block) { this.block = block; }
        @Override public int duration() { return 18; }
        @Override public void frame(int age, Canvas c) {
            debris(c, 0, Look.block(block), 8, new V(0, .4, 0), .08, .16, age, .24 * (1 - span(age, 8, 18)) + .01);
            if (age < 6) for (int i = 0; i < 6; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.LARGE_SMOKE, V.UP, .05), VfxMath.polar(.6, i + age, .3 + i * .3));
            if (age == 0) c.sound(Layer.IMPACT, "block.sculk_shrieker.break", .7f, .6f);
        }
    }
}
