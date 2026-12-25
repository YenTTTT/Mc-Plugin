package com.customrpg.equipment.effect;

import com.customrpg.items.weapon.Clip;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * The small signs of sets and accessories. They accompany a whole fight, so each is over quickly, uses a handful of
 * models and speaks softly. What belongs to a wearer starts at the feet, what belongs to a target at its chest.
 */
final class GearVfx {
    private GearVfx() {}
    private static final V LEFT = new V(1, 0, 0);
    private static Look block(String id) { return Look.block(id); }

    // ---- shared shapes

    /** A few chips fly off the target: this blow was worth more than usual. */
    static Effect chips(String block, String sound, float pitch) {
        return Clip.of(9, (age, c) -> {
            for (int i = 0; i < 4; i++) {
                V way = scatter(c.seed(), i);
                c.model(i, block(block), way.mul(.2 + .75 * out(age / 9.0)), .13 * (1 - in(age / 9.0)) + .005, Quat.axis(way, age * .5));
            }
            if (age == 0) c.sound(Layer.BODY, sound, .3f, pitch);
        });
    }
    /** Something small leaves the target and arrives at its new owner. */
    static Effect fly(Look what, V way, double size, String sound, float pitch) {
        return Clip.of(12, (age, c) -> {
            V goal = c.local(c.origin().add(way));
            double t = smooth(span(age, 0, 10));
            c.model(0, what, V.ZERO.lerp(goal, t).add(new V(0, .6 * swell(t), 0)), size * (1 - span(age, 10, 12)) + .005, Quat.axis(V.UP, age * .4));
            if (age == 10) c.soundAt(Layer.BODY, goal, sound, .4f, pitch);
        });
    }
    /** A low ring of blocks opens at the feet. */
    static Effect ripple(String block, double radius, String sound, float pitch) {
        return Clip.of(14, (age, c) -> {
            ring(c, 0, block(block), new V(0, .12, 0), V.UP, .3 + (radius - .3) * out(span(age, 0, 10)), 12, .1 * (1 - span(age, 6, 14)) + .004, 0);
            if (age == 0) c.sound(Layer.IMPACT, sound, .5f, pitch);
        });
    }
    /** A plate in front of the wearer takes the blow. */
    static Effect plate(int argb, String rim, String sound, float pitch) {
        return Clip.of(12, (age, c) -> {
            double size = pop(span(age, 0, 3)) * (1 - in(span(age, 7, 12)));
            V at = new V(0, 1, .9);
            c.model(0, Look.panel(argb), at, new V(1.2 * size + .01, 1.4 * size + .01, 1), Quat.IDENTITY);
            ring(c, 1, block(rim), at, V.FORWARD, .8 * size + .01, 6, .07, Math.PI / 6);
            if (age == 0) c.sound(Layer.IMPACT, sound, .6f, pitch);
        });
    }
    /** Little things circle upward around the wearer. */
    static Effect rise(Look what, int count, int ticks, double size, String sound, float pitch) {
        return Clip.of(ticks, (age, c) -> {
            for (int i = 0; i < count; i++) {
                double t = span(age, i * 2, ticks);
                c.model(i, what, VfxMath.polar(.65, i * Math.PI * 2 / count + age * .12, .2 + 1.7 * t), size * swell(t) + .005, Quat.axis(V.UP, age * .15 + i));
            }
            if (age == 0) c.sound(Layer.BODY, sound, .4f, pitch);
        });
    }

    // ---- sets

    /** The old lamp over the shoulder. Its light lasts as long as the shield does. */
    static Effect lamp(Anchor anchor, int ticks) {
        return Clip.on(anchor, ticks, 10, (age, closing, c) -> {
            double size = .55 * pop(span(age, 0, 6)) * (1 - closing) + .005;
            V at = new V(-.75, 1.75 + .05 * Math.sin(age * .12), -.1);
            c.model(0, block("lantern"), at, size, Quat.axis(V.FORWARD, .12 * Math.sin(age * .15)));
            c.beam(1, block("stripped_spruce_log"), at.add(new V(.5, .02, -.1)), at.add(new V(-.08, .12, 0)), .05 * (1 - closing) + .002);
            if (age % 6 == 0) c.point(Layer.BODY, Paint.dust(0xFFC766, .8f), at);
            if (age == 0) { c.sound(Layer.IMPACT, "item.flintandsteel.use", .7f, .8f); c.sound(Layer.BODY, "block.lantern.place", .7f, 1.1f); }
        });
    }
    /** The armour comes apart for a moment. Nobody is in it. */
    static Effect hollow() {
        return Clip.of(14, (age, c) -> {
            double gap = swell(age / 14.0), size = 1 - span(age, 10, 14);
            double[] heights = {.3, .8, 1.25, 1.7};
            for (int i = 0; i < 4; i++) c.model(i, block(i == 3 ? "chiseled_tuff" : "light_gray_stained_glass"), new V((i % 2 == 0 ? 1 : -1) * .5 * gap, heights[i] + .12 * gap, 0), new V(.5, .3, .32).mul(size + .01), Quat.axis(V.UP, gap * (i - 1.5)));
            if (age == 0) { c.point(Layer.IMPACT, Paint.of(ParticleKind.ASH), new V(0, 1, 0)); c.sound(Layer.IMPACT, "item.armor.equip_chain", .8f, .6f); }
        });
    }
    /** A small golden shield settles on the one who needs it. */
    static Effect vow(int ticks) {
        int shown = Math.min(24, ticks);
        return Clip.of(shown, (age, c) -> {
            double size = envelope(age, 5, shown, 6);
            V at = new V(0, 1.1, .62);
            c.model(0, Look.panel(0x70F7D774), at, new V(.5 * size + .01, .62 * size + .01, 1), Quat.IDENTITY);
            c.model(1, block("gold_block"), at, new V(.08, .5 * size + .01, .05), Quat.IDENTITY);
            c.model(2, block("gold_block"), at.add(new V(0, .08, 0)), new V(.34 * size + .01, .08, .05), Quat.IDENTITY);
            if (age == 0) c.sound(Layer.IMPACT, "block.amethyst_block.chime", .6f, 1.3f);
        });
    }
    /** Growth rings around the feet, one for every few wounds. The value of the anchor says how many. */
    static Effect years(Anchor anchor, int full) {
        return Clip.on(anchor, 6000, 12, (age, closing, c) -> {
            int years = (int) anchor.value;
            for (int i = 0; i < 4; i++) {
                int here = Math.clamp(years - i * 4L, 0, 4);
                if (here > 0) ring(c, i * 10, block(i % 2 == 0 ? "stripped_oak_log" : "stripped_spruce_log"), new V(0, .04 + .004 * i, 0), V.UP, (.45 + i * .22) * (1 - closing) + .02, 10, .03 + .02 * here, i * .3);
            }
            if (years >= full && age % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.GROWTH), new V(jitter(c.seed() + age, 1) * .8, .3, jitter(c.seed() + age, 2) * .8));
        });
    }
    static Effect closed() {
        return Clip.of(22, (age, c) -> {
            double t = in(span(age, 0, 10));
            for (int i = 0; i < 3; i++) ring(c, i * 12, block(i == 1 ? "moss_block" : "stripped_oak_log"), new V(0, .1 + .75 * i * t, 0), V.UP, 1.3 - .7 * t + i * .05, 12, .07 * (1 - span(age, 14, 22)) + .004, i * .4);
            if (age == 0) c.sound(Layer.IMPACT, "block.wood.place", .8f, .6f);
            if (age == 10) { for (int i = 0; i < 4; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.HEART), new V(jitter(c.seed(), i) * .6, 1.2 + i * .2, jitter(c.seed(), i + 9) * .6)); c.sound(Layer.IMPACT, "block.azalea_leaves.place", .9f, .8f); }
        });
    }
    static Effect toll(double radius, boolean heavy) {
        return Clip.of(18, (age, c) -> {
            for (int k = 0; k < 2; k++) ring(c, k * 14, block(k == 0 ? "copper_block" : "deepslate"), new V(0, .12 + k * .4, 0), V.UP, .4 + (radius - .4) * out(span(age, k * 3, 12 + k * 3)), 14, .11 * (1 - span(age, 8 + k * 3, 18)) + .004, k * .22);
            c.model(30, block("bell[attachment=ceiling]"), new V(0, 2.5, 0), .7 * envelope(age, 3, 18, 6) + .005, Quat.axis(V.FORWARD, .5 * Math.sin(age * .7) * (1 - age / 18.0)));
            if (age == 0) { c.sound(Layer.IMPACT, "block.bell.use", heavy ? .9f : .6f, heavy ? .6f : .9f); c.sound(Layer.BODY, "block.bell.resonate", .4f, .8f); }
        });
    }
    /** Slabs of stone lie over the skin. */
    static Effect stone(Anchor anchor, int ticks) {
        return Clip.on(anchor, ticks, 8, (age, closing, c) -> {
            double on = pop(span(age, 0, 5)) * (1 - closing) + .005;
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4 + .2;
                c.model(i, block(i % 3 == 0 ? "mossy_cobblestone" : "stone"), VfxMath.polar(.42 + .5 * closing, a, .35 + .55 * (i % 3)), new V(.3, .42, .1).mul(on), Quat.axis(V.UP, a).mul(Quat.axis(V.FORWARD, jitter(c.seed(), i) * .3)));
            }
            if (age == 0) c.sound(Layer.IMPACT, "block.deepslate.place", 1f, .5f);
            if (closing > 0 && age % 3 == 0) c.sound(Layer.BODY, "block.gravel.break", .3f, .8f);
        });
    }
    /** One of the kings who never left steps in front, takes it, and gives it back. */
    static Effect king() {
        return Clip.of(26, (age, c) -> {
            double here = envelope(age, 4, 26, 8), swing = in(span(age, 5, 10));
            V at = new V(0, 0, 1.1);
            Look ghost = block("cyan_stained_glass"), gold = block("gold_block");
            c.model(0, ghost, at.add(new V(0, .55, 0)), new V(.5, 1.05 * here + .01, .28), Quat.IDENTITY);
            c.model(1, ghost, at.add(new V(0, 1.35, 0)), new V(.72 * here + .01, .62, .34), Quat.IDENTITY);
            c.model(2, block("white_stained_glass"), at.add(new V(0, 1.95, 0)), .42 * here + .01, Quat.IDENTITY);
            for (int i = 0; i < 4; i++) c.model(3 + i, gold, at.add(VfxMath.polar(.2, i * Math.PI / 2 + .78, 2.24)), new V(.1, .2, .1).mul(here + .01), Quat.IDENTITY);
            V hand = at.add(new V(-.55, 1.4, .2)), tip = hand.add(VfxMath.rotate(V.UP, LEFT, 2.1 * swing).mul(1.3 * here + .01));
            c.beam(8, block("iron_block"), hand, tip, .09 * here + .004);
            if (age % 4 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SOUL), at.add(new V(jitter(c.seed(), age) * .4, .4, 0)));
            if (age == 0) { c.sound(Layer.IMPACT, "item.shield.block", .8f, .6f); c.sound(Layer.BODY, "particle.soul_escape", 1f, .7f); }
            if (age == 9) c.sound(Layer.IMPACT, "entity.player.attack.sweep", .6f, .6f);
        });
    }
    /** @param start height above the target the stone comes from */
    static Effect falling(String stone, String tail, double size, double start, int fall, double radius) {
        return Clip.of(fall + 12, (age, c) -> {
            if (age < fall) {
                double t = in((age + 1.0) / fall);
                V at = new V(.35 * start * (1 - t), start * (1 - t), 0);
                c.model(0, block(stone), at, size, Quat.axis(new V(1, 1, 0), age * .5));
                c.beam(1, block(tail), at.add(new V(.3, .85, 0)), at.add(new V(.12, .3, 0)), size * .45);
                c.point(Layer.BODY, Paint.of(ParticleKind.END_ROD), at.add(new V(.2, .6, 0)));
                return;
            }
            double t = (age - fall) / 12.0;
            debris(c, 2, block(stone), 6, V.ZERO, .12, .2, age - fall, size * .35 * (1 - t) + .004);
            ring(c, 10, block(tail), new V(0, -.7, 0), V.UP, .2 + radius * out(t), 12, .09 * (1 - t) + .004, 0);
            if (age == fall) { c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xD9C8FF), V.ZERO); c.sound(Layer.IMPACT, "entity.generic.explode", .3f, 1.7f); c.sound(Layer.BODY, "block.amethyst_cluster.break", .8f, .7f); }
        });
    }
    static Effect ember(int count) {
        return Clip.of(12, (age, c) -> {
            for (int i = 0; i < count; i++) c.model(i, block(i % 2 == 0 ? "shroomlight" : "magma_block"), new V(jitter(c.seed(), i) * .4, -.3 + age * .07 + i * .1, jitter(c.seed(), i + 9) * .4), .1 * swell(age / 12.0) + .005, Quat.axis(V.UP, age * .3 + i));
            if (age == 0) { burst(c, Layer.BODY, ParticleKind.SMALL_FLAME, V.ZERO, 3, .04); c.sound(Layer.BODY, "block.fire.ambient", .3f, 1.7f); }
        });
    }
    static Effect molten(double radius) {
        return Clip.of(16, (age, c) -> {
            debris(c, 0, block("gold_block"), 8, new V(0, 1, 0), .22, .25, age, .2 * (1 - span(age, 9, 16)) + .004);
            ring(c, 10, block("magma_block"), new V(0, .1, 0), V.UP, .4 + (radius - .4) * out(span(age, 0, 10)), 14, .1 * (1 - span(age, 7, 16)) + .004, 0);
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.LAVA, new V(0, 1, 0), 6, .1); c.sound(Layer.IMPACT, "item.bucket.empty_lava", .8f, 1.3f); c.sound(Layer.BODY, "block.metal.break", .7f, .8f); }
        });
    }
    /** Tells by its colour which coat is worn now. */
    static Effect coat(Anchor anchor, int which, int ticks) {
        String wool = which == 0 ? "red_wool" : which == 1 ? "purple_wool" : "blue_wool";
        return Clip.on(anchor, ticks, 6, (age, closing, c) -> {
            double turn = age * .05;
            for (int i = 0; i < 6; i++) { double a = turn + i * Math.PI / 3; c.model(i, block(wool), VfxMath.polar(.75, a, .08), new V(.34, .05, .1).mul((1 - closing) * out(span(age, 0, 5)) + .01), Quat.axis(V.UP, a)); }
            if (age < 10) c.model(7, block(wool), new V(0, .2 + age * .18, 0), new V(.9, .12, .9).mul(1 - age / 10.0 + .01), Quat.axis(V.UP, age * .5));
            if (age == 0) c.sound(Layer.IMPACT, "item.armor.equip_leather", .8f, .9f + .2f * which);
        });
    }
    static Effect forgotten() {
        return Clip.of(16, (age, c) -> {
            for (int i = 0; i < 5; i++) c.model(i, block("white_stained_glass"), VfxMath.polar(.3 + age * .05, i * 1.26 + .3, .4 + .3 * i), new V(.4, .3, .06).mul(1 - age / 16.0 + .005), Quat.axis(V.UP, i + age * .1));
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.WHITE_SMOKE, new V(0, 1, 0), 10, .05); c.sound(Layer.IMPACT, "item.book.page_turn", 1f, .6f); }
        });
    }

    // ---- accessories

    static Effect veil() {
        return Clip.of(24, (age, c) -> {
            for (int i = 0; i < 4; i++) c.model(i, Look.panel((int) (70 * swell(age / 24.0)) << 24 | 0xDDE6EE), VfxMath.polar(.7, i * Math.PI / 2 + age * .04, .9), new V(1.1, 1.6, 1), Quat.axis(V.UP, i * Math.PI / 2 + age * .04));
            if (age == 0) c.sound(Layer.BODY, "block.wool.place", .5f, .5f);
        });
    }
    static Effect whistle() {
        return Clip.of(10, (age, c) -> {
            for (int i = 0; i < 3; i++) c.model(i, Look.glyph("♪", 0xFFE8B84B), new V(.4 + i * .18, 1.7 + i * .12 + age * .04, 0), .45 * (1 - age / 10.0) + .01, Quat.axis(V.UP, Math.PI));
            if (age == 0) c.sound(Layer.IMPACT, "block.note_block.flute", .6f, 1.8f);
        });
    }
    static Effect sprout(Anchor anchor, int ticks) {
        return Clip.on(anchor, ticks, 8, (age, closing, c) -> {
            double up = out(span(age, 0, 14)), size = 1 - closing;
            c.beam(0, block("stripped_mangrove_log"), new V(.2, 1.6, 0), new V(.28, 1.6 + .55 * up, 0), .06 * size + .002);
            for (int i = 0; i < 2; i++) c.model(1 + i, block("azalea_leaves"), new V(.28 + (i == 0 ? .16 : -.14), 1.75 + .35 * up, 0), new V(.26, .08, .18).mul(up * size + .01), Quat.axis(V.FORWARD, (i == 0 ? 1 : -1) * .5));
            if (age % 20 == 10) c.point(Layer.BODY, Paint.of(ParticleKind.HEART), new V(0, 2.1, 0));
            if (age == 0) c.sound(Layer.IMPACT, "item.bone_meal.use", .8f, .9f);
        });
    }
}
