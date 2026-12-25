package com.customrpg.worldevent.kinds;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Pictures of the fog and its bell. */
final class FogVfx {
    static final double RADIUS = 24;
    private FogVfx() {}

    /** Banks of mist that creep around the middle, and a ring of them at the edge. The anchor ended, the last of it lifts. */
    static final class Fog extends TrackedEffect {
        private static final int INNER = 13, OUTER = 15, PUFFS = 14;
        private final boolean fresh;
        Fog(Anchor anchor, boolean fresh) { super(anchor, VfxRuntime.MAX_DURATION, 60); this.fresh = fresh; }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            // Each puff hangs in the air for about five seconds, so a few a tick are enough. The first seconds fill the place.
            int puffs = closing > .5 ? 0 : fresh && age < 60 ? PUFFS * 3 : PUFFS;
            for (int i = 0; i < puffs; i++) {
                int bank = (int) Math.floorMod(age * 7L + i, INNER + OUTER);
                boolean edge = bank >= INNER;
                double around = edge ? bank * Math.PI * 2 / OUTER + age * .0009 : bank * 2.4 + age * (.0012 + .0008 * noise(1, bank)), far = edge ? RADIUS - .5 : RADIUS * Math.sqrt(.04 + .72 * bank / INNER);
                // Thick at the ground and in the middle, so that they flow into each other.
                double out = (edge ? 5.4 : 5) * noise(age, i) * (noise(age, i + 90) < .5 ? 1 : .55), turn = Math.PI * 2 * noise(age, i + 30), up = noise(age, i + 60);
                V middle = VfxMath.polar(far, around, 0), along = VfxMath.polar(1, around + Math.PI / 2, 0), across = VfxMath.polar(1, around, 0);
                V at = middle.add(along.mul(out * Math.sin(turn))).add(across.mul(out * Math.cos(turn) * (edge ? .35 : .5))).add(new V(0, .1 + (edge ? 2.8 : .9) * up * up, 0));
                c.point(Layer.BODY, closing > 0 ? Paint.moving(ParticleKind.MIST, V.UP, .02 + .03 * up) : Paint.moving(ParticleKind.MIST, along, .012), at);
            }
            if (closing == 0) for (int i = 0; i < 3; i++) c.point(Layer.DECORATION, Paint.of(ParticleKind.WHITE_ASH), VfxMath.polar(RADIUS * noise(age, i + 120), age + i * 2.1, .3 + 2.5 * noise(age, i + 130)));
        }
    }
    /** For the length of one stroke there is a bell in the sky. The last time it stays a little longer. */
    static final class Bell implements Effect {
        private final boolean last;
        Bell(boolean last) { this.last = last; }
        @Override public int duration() { return last ? 110 : 64; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            double seen = Math.min(smooth(span(age, 0, 12)), 1 - smooth(span(age, duration() - 34, duration())));
            if (seen < .03) return;
            Look skin = Look.block(last ? "white_stained_glass" : "light_gray_stained_glass"), rim = Look.block(last ? "pearlescent_froglight" : "bone_block").light(last ? 15 : 9);
            double swing = .34 * Math.exp(-Math.max(0, age - 14) / 38.0) * Math.sin((age - 14) * .16) - .3 * smooth(span(age, 0, 10)) * (1 - span(age, 10, 16));
            V hook = new V(0, 13.5, 0);
            Quat turn = Quat.axis(V.FORWARD, swing);
            double size = .85 + .15 * seen;
            // Six staves make each ring of the body; it widens towards the lip.
            double[][] rings = {{-1.1, 1.0, 1.2}, {-2.3, 1.55, 1.5}, {-3.9, 1.85, 2}, {-5.3, 2.45, 1.1}};
            int slot = 0;
            for (double[] ring : rings) for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                V at = hook.add(turn.rotate(VfxMath.polar(ring[1], a, ring[0])).mul(size));
                c.model(slot++, ring == rings[3] ? rim : skin, at, new V(ring[1] * .84, ring[2], .28).mul(seen * size), turn.mul(Props.turn(a)).mul(Quat.axis(Props.X, ring == rings[3] ? -.4 : -.13)));
            }
            c.model(slot++, rim, hook.add(turn.rotate(new V(0, -.2, 0))), new V(1.2, .6, 1.2).mul(seen), turn);
            Quat late = Quat.axis(V.FORWARD, swing * 1.9 - .1);
            c.model(slot++, rim, hook.add(late.rotate(new V(0, -3.6, 0))), new V(.3, 4.2, .3).mul(seen), late);
            c.model(slot, rim, hook.add(late.rotate(new V(0, -5.9, 0))), .95 * seen, late);
            if (age == 14) {
                c.sound(Layer.IMPACT, "block.bell.use", 1, .5f);
                c.sound(Layer.IMPACT, "block.bell.resonate", 1, last ? .7f : .5f);
            }
            double out = span(age, 14, 44);
            if (out > 0 && out < 1) ring(c, 40, Look.sheet((int) (90 * (1 - out)) << 24 | 0xE6F2F4), new V(0, 8.2, 0), V.UP, 3 + 15 * out(out), 12, .3, 0);
        }
    }
    /** The one who counts: numbers climb over the head, up to twelve; the thirteenth never gets finished. */
    static final class Counting extends TrackedEffect {
        private static final String[] NUMBERS = {"一", "二", "三", "四", "五", "六", "七", "八", "九", "十", "十一", "十二", "十三"};
        static final int BEAT = 16, ROUND = BEAT * 17;
        Counting(Anchor anchor) { super(anchor, VfxRuntime.MAX_DURATION, 10); }
        @Override protected void draw(int age, double closing, Canvas c) {
            int now = age % ROUND / BEAT;
            double t = age % BEAT / (double) BEAT;
            boolean thirteen = anchor.phase == 1;
            if (thirteen || now < NUMBERS.length) {
                int number = thirteen ? 12 : now;
                double size = (number == 12 && !thirteen ? .55 * swell(t) * (age % 3 == 0 ? .4 : 1) : .55 * pop(span(t, 0, .35))) * (thirteen ? 1.7 : 1) * (1 - closing);
                if (size > .04) for (int back = 0; back < 2; back++)
                    c.model(back, Look.glyph(NUMBERS[number], number == 12 ? 0xFF5FD3D3 : 0xFFE8EEF0), new V(0, 2.25 + .25 * t * (thirteen ? 0 : 1), 0), size, Props.turn(back * Math.PI + age * .01));
            }
            // Tally marks he has laid out around himself, one little stone for each people.
            for (int i = 0; i < 13; i++) {
                double up = thirteen || i < 12 ? 1 : 0;
                c.model(4 + i, Look.block(i == 12 ? "prismarine_bricks" : "polished_diorite").light(i == 12 ? 15 : 10), VfxMath.polar(1.25, i * Math.PI * 2 / 13, .1 + (i <= now || thirteen ? .06 : 0)),
                        new V(.18, .26, .12).mul(Math.max(.02, up * (1 - closing))), Props.turn(i * Math.PI * 2 / 13));
            }
        }
    }
}
