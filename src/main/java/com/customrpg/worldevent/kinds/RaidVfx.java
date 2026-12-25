package com.customrpg.worldevent.kinds;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Pictures of the faceless raid. */
final class RaidVfx {
    static final int ASSEMBLY = 22;
    private RaidVfx() {}

    /** A travellers' camp around its flag. The anchor's value is how high the flag still flies; ended, everything is packed up. */
    static final class Camp extends TrackedEffect {
        private final Props.Colours colours;
        Camp(Anchor anchor, Props.Colours colours) { super(anchor, VfxRuntime.MAX_DURATION, 16); this.colours = colours; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double leave = 1 - in(closing);
            Props.flag(c, 0, V.ZERO, colours, 5.4, anchor.value, age, Math.max(.05, pop(span(age, 0, 14)) * leave));
            for (int i = 0; i < 3; i++) {
                double up = pop(span(age, 5 + i * 5, 19 + i * 5)) * leave, a = i * 2.2 + .5;
                if (up > .03) Props.tent(c, 16 + i * 7, VfxMath.polar(6.4 + i * .5, a, 0), a + Math.PI, i == 1 ? colours.trim : colours.cloth, i == 1 ? colours.cloth : colours.trim, up);
            }
            double small = pop(span(age, 16, 28)) * leave;
            if (small < .03) return;
            V fire = new V(-1.9, 0, 2.2);
            c.model(38, Look.block("campfire[lit=true]"), fire.add(new V(0, .5 * small, 0)), small);
            V crates = new V(2.3, 0, -1.5);
            Props.box(c, 39, Props.wood("barrel[facing=up]"), crates, .95 * small, .95 * small, .95 * small, .3);
            Props.box(c, 40, Props.wood("spruce_planks"), crates.add(new V(1.1, 0, .3)), .8 * small, .7 * small, .8 * small, -.4);
            Props.box(c, 41, Props.wood("hay_block"), crates.add(new V(.5, .9 * small, .1)), .7 * small, .5 * small, .6 * small, .9);
            Props.lantern(c, 42, new V(0, 2.3, .32), .75 * small, Math.sin(age * .07) * .12);
            // Torn cloth flies off while somebody pulls at it.
            if (anchor.phase > 0 && closing == 0) for (int i = 0; i < Math.min(4, anchor.phase); i++) {
                double t = (age + i * 5) % 20 / 20.0;
                V at = new V(.6 + i * .3, .9 + 4.4 * anchor.value - .6, 0).add(VfxMath.polar(1 + 2.2 * t, i * 1.9 + age / 20, .3 - 1.8 * t * t));
                c.model(44 + i, i % 2 == 0 ? colours.cloth : colours.trim, at, new V(.34, .3, .05).mul(1 - .6 * t), Quat.axis(scatter(i, age / 20), age * .4));
            }
            if (age % 12 == 0 && closing == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.SMOKE), fire.add(new V(0, 1.3, 0)));
        }
    }

    /** Armour that nobody wears flies together, piece by piece, and stands up. */
    static final class Assemble implements Effect {
        private static final String[] PARTS = {"iron_boots", "iron_leggings", "iron_chestplate", "iron_helmet"};
        private final boolean big;
        Assemble(boolean big) { this.big = big; }
        @Override public int duration() { return ASSEMBLY + 4; }
        @Override public void frame(int age, Canvas c) {
            double size = big ? 1.35 : 1;
            if (age == 0) c.sound(Layer.WARNING, "item.armor.equip_chain", .6f, .6f);
            for (int i = 0; i < PARTS.length; i++) {
                double t = smooth(span(age, i * 2, ASSEMBLY - 6 + i)), far = (1 - t) * (1.8 + i * .3), up = (.22 + i * .5) * size;
                double a = i * 1.9 + (1 - t) * 3.4;
                V at = VfxMath.polar(far, a, .12 + (up - .12) * t + Math.sin(Math.PI * t) * .5);
                double gone = 1 - span(age, ASSEMBLY, ASSEMBLY + 4);
                if (gone > 0) c.model(i, Look.item(PARTS[i]), at, (.5 + .3 * out(t)) * size * gone, Props.turn(a + (1 - t) * 5).mul(Quat.axis(Props.X, (1 - t) * 2)));
            }
            double glow = swell(span(age, 4, ASSEMBLY + 2));
            if (glow > .05) c.model(5, Look.panel((int) (120 * glow) << 24 | 0x5FD3D3), new V(0, 1.68 * size, 0), new V(.34, .1, 1).mul(size), Quat.IDENTITY);
            gather(c, Layer.BODY, 0xB8BCC6, new V(0, .9 * size, 0), 1.8, 2, age, 12);
            if (age == ASSEMBLY) { c.sound(Layer.IMPACT, "item.armor.equip_netherite", .8f, .6f); wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 8, .12); }
        }
    }

    /** A letter rises out of empty armour, opens and shows its seal. */
    static final class Order implements Effect {
        @Override public int duration() { return 120; }
        @Override public void frame(int age, Canvas c) {
            double up = out(span(age, 0, 18)), open = pop(span(age, 14, 26)), gone = 1 - in(span(age, 104, 120));
            V at = new V(0, .5 + 1.5 * up + .06 * Math.sin(age * .12), 0);
            Quat turn = Props.turn(age * .035);
            if (gone < .03) return;
            double tall = .12 + .9 * Math.max(0, open);
            c.model(0, Props.wood("white_wool").light(13), at, new V(.8, tall, .03).mul(gone), turn);
            for (int side = -1; side <= 1; side += 2) c.model(side < 0 ? 1 : 2, Look.block("stripped_birch_log[axis=x]"), at.add(new V(0, side * tall / 2, 0).mul(gone)), new V(.96, .13, .13).mul(gone), turn);
            if (open > .6) {
                for (int i = 0; i < 4; i++) c.model(3 + i, Look.block("black_concrete"), at.add(turn.rotate(new V(i == 3 ? -.12 : 0, .28 - i * .13, .02)).mul(gone)), new V(i == 3 ? .34 : .58, .035, .03).mul(gone), turn);
                c.model(7, Look.block("red_concrete"), at.add(turn.rotate(new V(.2, -.3, .03)).mul(gone)), new V(.2, .2, .05).mul(gone), turn.mul(Quat.axis(V.FORWARD, .4)));
            }
            if (age == 14) c.sound(Layer.IMPACT, "item.book.page_turn", 1, .8f);
            if (age < 20) c.point(Layer.BODY, Paint.of(ParticleKind.SCULK_SOUL), new V(0, .4 + up, 0));
        }
    }
}
