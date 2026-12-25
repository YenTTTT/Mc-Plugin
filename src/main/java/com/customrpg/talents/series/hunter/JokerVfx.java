package com.customrpg.talents.series.hunter;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.hunter.HunterVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The fourth card. Its colour says in flight already which of four tricks it plays where it lands. */
final class JokerVfx {
    private JokerVfx() {}
    enum Trick {
        BANG("orange_concrete", "★", 0xFFB040), AURA("lime_concrete", "◆", GREEN), LIFE("red_concrete", "♥", 0xFF6070), STARS("purple_concrete", "✦", 0xD9A0FF);
        final Look card;
        final String sign;
        final int light;
        Trick(String card, String sign, int light) { this.card = Look.block(card); this.sign = sign; this.light = light; }
        static Trick drawn(long seed) { return values()[(int) (noise(seed, 311) * 4)]; }
    }
    private static final Look FLAME = Look.block("shroomlight"), EMBER = Look.block("orange_stained_glass"), RED = Look.block("redstone_block"), ROSE = Look.block("red_stained_glass"), STAR = Look.block("yellow_concrete"), VIOLET = Look.block("purple_stained_glass");

    /** The card has landed on a body. The effect stands at its chest, +z points at the player who gets something from it. */
    static final class Played implements Effect {
        private static final int LIFE = 22, STUNNED = 14;
        private final Trick trick; private final Anchor owner; private final double radius, height, width; private final boolean staged;
        Played(Trick trick, Anchor owner, double radius, double height, double width, boolean staged) { this.trick = trick; this.owner = owner; this.radius = radius; this.height = height; this.width = width; this.staged = staged; }
        @Override public int duration() { return LIFE; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            // The card itself stands large for a moment, whatever it does next.
            double shown = pop(span(age, 0, 3)) * (1 - in(span(age, 3, 8)));
            V front = new V(0, .1, width / 2 + .3);
            if (shown > .03) {
                c.model(0, trick.card, front, new V(.62, .92, .05).mul(shown), Quat.axis(V.UP, age * .5));
                Quat turn = Quat.axis(V.UP, age * .5);
                for (int side = 0; side < 2; side++) c.model(1 + side, Look.glyph(trick.sign, 0xFFFFFFFF), front.add(turn.rotate(new V(0, 0, side == 0 ? .035 : -.035)).mul(shown)), 1.1 * shown, side == 0 ? turn : turn.mul(Quat.axis(V.UP, Math.PI)));
            }
            switch (trick) { case BANG -> bang(c, age); case AURA -> aura(c, age); case LIFE -> life(c, age); case STARS -> stars(c, age); }
        }
        private void bang(Canvas c, int age) {
            double open = out(span(age, 1, 6)), gone = 1 - in(span(age, 5, 14));
            if (age >= 1 && gone > .02) {
                for (int i = 0; i < 8; i++) {
                    V way = VfxMath.polar(1, i * Math.PI / 4 + .2, .22 + .5 * noise(c.seed(), i)).unit();
                    spike(c, 3 + i * 3, i % 2 == 0 ? FLAME : EMBER, way.mul(.25 + .5 * open), way, (i % 2 == 0 ? 1 : .7) * (radius - .6) * open * gone, .34 * gone);
                }
                ring(c, 27, FLAME, new V(0, .08 - height * .55, 0), V.UP, .3 + (radius - .3) * open, 14, .13 * gone + .005, .1);
            }
            if (age < 14) debris(c, 41, Look.block("orange_concrete"), 6, V.ZERO, .16, .3, age, .16 * gone + .01);
            if (age == 1) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 14, .5);
                c.sound(Layer.IMPACT, "entity.firework_rocket.blast", .9f, .9f); c.sound(Layer.IMPACT, "entity.generic.explode", .35f, 1.7f);
            }
        }
        /** Where something thrown to the owner is; it swings out to one side and is caught at the belt. */
        private V thrown(Canvas c, double t, double side) {
            V goal = seen(c, staged, owner.at());
            return VfxMath.bezier(V.ZERO, new V(side, .9, 0), goal.lerp(V.ZERO, .4).add(new V(side, .5, 0)), goal, t);
        }
        private void aura(Canvas c, int age) {
            for (int i = 0; i < 7; i++) {
                double t = smooth(span(age, 2 + i * .7, 13 + i)), side = (i - 3) * .55;
                if (t <= 0 || t >= 1) continue;
                V at = thrown(c, t, side), next = thrown(c, Math.min(1, t + .06), side);
                lick(c, 3 + i * 4, i % 3 == 0 ? HARD : WILD, at, next.sub(at), V.UP, 1.3 * swell(t) + .2, .42);
                c.beam(5 + i * 4, GLOW, at, at.add(next.sub(at).unit().mul(.45)), .1 * swell(t) + .02);
            }
            if (age == 1) { c.sound(Layer.IMPACT, "block.conduit.activate", .8f, 1.9f); c.sound(Layer.IMPACT, "block.amethyst_block.resonate", .9f, 1.5f); }
        }
        private void life(Canvas c, int age) {
            double t = smooth(span(age, 5, 18)), size = .75 * pop(span(age, 1, 5)) * (1 - .55 * t) * (age >= 18 ? 0 : 1) * (1 + .15 * Math.sin(age * 1.2));
            if (size > .03) heart(c, 3, thrown(c, t, .7).add(new V(0, .45 * (1 - t), 0)), size);
            for (int i = 0; i < 4; i++) {
                double late = smooth(span(age, 7 + i * 1.5, 20 + i * .4));
                if (late > 0 && late < 1) c.model(7 + i, i % 2 == 0 ? RED : ROSE, thrown(c, late, .7 + .3 * jitter(c.seed(), i)), .15 * (1 - late) + .03, Quat.axis(V.UP, .78));
            }
            if (age == 18) { V goal = seen(c, staged, owner.at()); for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.dust(trick.light, 1.2f), goal.add(VfxMath.polar(.55, i * .785, 0))); }
            if (age == 1) c.sound(Layer.IMPACT, "block.note_block.harp", .9f, 1.2f);
            if (age == 5) c.sound(Layer.IMPACT, "block.note_block.harp", .9f, 1.6f);
        }
        /** 4 slots. Two lobes and a point, facing along +z. */
        private static void heart(Canvas c, int slot, V at, double size) {
            Quat tilt = Quat.axis(V.FORWARD, Math.PI / 4);
            c.model(slot, RED, at, new V(.6, .6, .3).mul(size), tilt);
            for (int i = -1; i <= 1; i += 2) c.model(slot + (i < 0 ? 1 : 2), RED, at.add(new V(i * .22, .22, 0).mul(size)), new V(.5, .5, .29).mul(size), tilt);
            c.model(slot + 3, CARD, at.add(new V(.2, .28, .13).mul(size)), new V(.16, .16, .08).mul(size), tilt);
        }
        private void stars(Canvas c, int age) {
            double shown = pop(span(age, 1, 5)) * (1 - in(span(age, STUNNED, LIFE))), top = height * .45 + .3;
            if (shown < .03) return;
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + age * .28;
                V at = VfxMath.polar(width * .5 + .42, a, top + .1 * Math.sin(age * .4 + i * 1.6)), face = VfxMath.polar(1, a, 0);
                for (int k = 0; k < 2; k++) c.model(3 + i * 2 + k, STAR, at, new V(.32, .32, .08).mul(shown), Quat.look(face).mul(Quat.axis(V.FORWARD, k * Math.PI / 4 + age * .1)));
            }
            ring(c, 11, VIOLET, new V(0, top, 0), new V(.12, 1, .05), width * .5 + .42, 10, .05 * shown, -age * .1);
            if (age == 1) { c.sound(Layer.IMPACT, "block.note_block.cow_bell", 1, .8f); c.sound(Layer.IMPACT, "block.note_block.cow_bell", .7f, 1.2f); }
            if (age % 5 == 0 && age < STUNNED) c.sound(Layer.BODY, "block.note_block.chime", .4f, 1.4f + .1f * (age / 5));
        }
    }
}
