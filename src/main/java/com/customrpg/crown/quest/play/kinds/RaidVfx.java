package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.Scope.Draw;
import com.customrpg.crown.quest.play.kinds.Raid.Pile;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.crown.CrownVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Stolen armour in crates, fire, water, and one very old coin. */
final class RaidVfx {
    private static final Look CRATE = Look.block("stripped_spruce_wood").shaded(), LID = Look.block("spruce_planks").shaded(), CLOTH = Look.block("black_wool").shaded(), CHARRED = Look.block("coal_block").shaded(), GLOW = Look.block("magma_block");
    private static final String[] LOOT = {"iron_chestplate", "golden_helmet", "iron_helmet"};
    private RaidVfx() {}

    /** Per pile 5 slots for the goods, 6 for the flames or 16 for the ring, whichever is there. */
    static Draw piles(List<Pile> piles, V middle) {
        return (age, canvas) -> {
            for (int i = 0; i < piles.size(); i++) {
                Pile pile = piles.get(i);
                V at = pile.at.sub(middle);
                int slot = i * 21;
                goods(canvas, slot, at, pile, age, i);
                if (pile.burning < 0) pile.torch.draw(canvas, slot + 5, at, age); else fire(canvas, slot + 5, at, pile);
            }
        };
    }
    private static void goods(Canvas canvas, int slot, V at, Pile pile, int age, int number) {
        double left = pile.left(), low = .35 + .65 * left;
        boolean lit = pile.burning >= 0;
        Look box = !lit || left > .75 ? CRATE : left > .4 ? GLOW : CHARRED;
        canvas.model(slot, box, at.add(new V(-.42, .4 * low, -.1)), new V(.84, .8 * low, .84), Quat.axis(V.UP, .2));
        canvas.model(slot + 1, box, at.add(new V(.5, .36 * low, .16)), new V(.76, .72 * low, .76), Quat.axis(V.UP, -.35));
        if (left > .3) canvas.model(slot + 2, lit && left < .7 ? CHARRED : LID, at.add(new V(.02, 1.12 * low, -.02)), new V(.72, .6 * low, .7), Quat.axis(V.UP, .55));
        if (left > .55) canvas.model(slot + 3, CLOTH, at.add(new V(-.42, .83 * low, -.1)), new V(.9, .06, .9), Quat.axis(V.UP, .2));
        if (left > .5) canvas.model(slot + 4, Look.item(LOOT[number % LOOT.length]).shaded(), at.add(new V(.5, .95 * low, .2)), .7, Quat.axis(new V(1, 0, 0), -1.1).mul(Quat.axis(V.FORWARD, .4 + number)));
    }
    private static void fire(Canvas canvas, int slot, V at, Pile pile) {
        int age = pile.burning;
        double strong = Math.min(out(span(age, 0, 30)), .35 + .65 * span(pile.left(), 0, .35));
        if (pile.ashes()) { if (age % 9 == 0) canvas.point(Layer.DECORATION, Paint.of(ParticleKind.SMOKE), at.add(new V(0, .5, 0))); return; }
        flame(canvas, slot, at.add(new V(-.1, .55, 0)), 2.1 * strong, age, false);
        flame(canvas, slot + 6, at.add(new V(.45, .3, .3)), 1.3 * strong, age + 31, false);
        if (age % 4 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.LARGE_SMOKE, V.UP, .12), at.add(new V(jitter(3, age) * .4, 2.2, jitter(4, age) * .4)));
        if (age % 7 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.LAVA), at.add(new V(0, 1, 0)));
    }

    /** Water on a fire. */
    record Steam() implements Effect {
        @Override public int duration() { return 30; }
        @Override public void frame(int age, Canvas canvas) {
            if (age == 0) burst(canvas, Layer.IMPACT, ParticleKind.SPLASH, new V(0, 1, 0), 24, .5);
            if (age < 16 && age % 2 == 0) for (int i = 0; i < 3; i++) canvas.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .14), new V(jitter(age, i) * .7, .6, jitter(age, i + 9) * .7));
            debris(canvas, 0, Look.block("light_blue_stained_glass"), 7, new V(0, 1.2, 0), .16, .28, age, .22);
        }
    }
    /** The bucket turns over: a sheet of water that falls flat, and the empty bucket that rolls away. */
    record Spill() implements Effect {
        private static final Look WATER = Look.block("blue_stained_glass"), DROP = Look.block("light_blue_stained_glass");
        @Override public int duration() { return 26; }
        @Override public void frame(int age, Canvas canvas) {
            double wide = 1.9 * out(span(age, 2, 12)), left = 1 - span(age, 16, 26);
            if (age == 0) burst(canvas, Layer.IMPACT, ParticleKind.SPLASH, new V(0, 1.1, 0), 22, .4);
            if (wide * left > .05) for (int i = 0; i < 3; i++) canvas.model(i, WATER, new V(.2 * Math.sin(i * 2.1), .04 + i * .012, .5 + .2 * Math.cos(i * 2.1)), new V(wide * left, .03, wide * left * .8), Quat.axis(V.UP, i * .7));
            debris(canvas, 3, DROP, 6, new V(0, 1.1, .3), .15, .26, age, .2);
            double roll = out(span(age, 0, 22));
            canvas.model(9, Look.item("bucket"), new V(.5 + roll, .25 + .7 * (1 - span(age, 0, 7)), .3), new V(.6, .6, .6), Quat.axis(new V(1, 0, 0), age * .3).mul(Quat.axis(V.UP, .5)));
        }
    }
    /** A burning rag that flies over in an arc. @param from in relation to where it lands */
    record Ember(V from, int ticks) implements Effect {
        @Override public int duration() { return ticks + 14; }
        @Override public double extent() { return 16; }
        @Override public void frame(int age, Canvas canvas) {
            if (age < ticks) {
                double t = span(age, 0, ticks);
                V at = VfxMath.bezier(from, from.add(new V(0, 4, 0)), new V(0, 6, 0), new V(0, .1, 0), t);
                canvas.model(0, GLOW, at, new V(.42, .1, .5), Quat.axis(new V(.4, 1, .2), age * .5));
                canvas.model(1, Look.block("shroomlight"), at, new V(.24, .24, .24), Quat.axis(new V(1, .3, 0), age * .4));
                if (age % 2 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.SMALL_FLAME), at);
                return;
            }
            if (age == ticks) { canvas.sound(Layer.IMPACT, "block.fire.ambient", .8f, 1.3f); burst(canvas, Layer.IMPACT, ParticleKind.FLAME, new V(0, .3, 0), 9, .14); }
            flame(canvas, 2, new V(0, .05, 0), 1.3 * (1 - span(age, ticks, ticks + 14)), age, false);
        }
    }
    /** It turns slowly so everybody can see that the king on it has no face. */
    record Coin() implements Effect {
        private static final int LAST = 80;
        @Override public int duration() { return LAST; }
        @Override public void frame(int age, Canvas canvas) {
            double size = .62 * envelope(age, 10, LAST, 12), up = .5 * out(span(age, 0, 16));
            if (size < .02) return;
            V at = new V(0, up + .04 * Math.sin(age * .12), 0);
            Quat turn = Quat.axis(V.UP, age * .11);
            for (int i = 0; i < 4; i++) canvas.model(i, Look.block(i == 3 ? "ochre_froglight" : "gold_block"), at, new V(size * .72, size * .72, i == 3 ? .05 : .1).scale(i == 3 ? new V(.62, .62, 2.4) : new V(1, 1, 1)), turn.mul(Quat.axis(V.FORWARD, Math.PI / 6 * i)));
            star(canvas, 4, at, size * 2.6 * (.8 + .2 * Math.sin(age * .2)), age * .04, Look.sheet(0x44FFD97A));
            if (age % 12 == 0) canvas.point(Layer.DECORATION, Paint.of(ParticleKind.WAX_ON), at.add(new V(jitter(1, age) * .5, .2, jitter(2, age) * .5)));
        }
    }
}
