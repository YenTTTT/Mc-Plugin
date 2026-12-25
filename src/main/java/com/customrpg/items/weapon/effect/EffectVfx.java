package com.customrpg.items.weapon.effect;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** The small signs of weapon effects. They come every few hits, so they are over within half a second and use a handful of models. Most start at the chest of the target. */
final class EffectVfx {
    private EffectVfx() {}
    private static final Look FLAME = Look.block("fire"), MAGMA = Look.block("magma_block"), ICE = Look.block("blue_ice"), GLASS = Look.block("light_blue_stained_glass");
    private static final V LEFT = new V(1, 0, 0);
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }

    static Effect burn() {
        return Clip.of(12, (age, c) -> {
            double life = swell(age / 12.0);
            for (int i = 0; i < 3; i++) c.model(i, i == 0 ? MAGMA : FLAME, new V(jitter(c.seed(), i) * .35, age * .05 + i * .12 - .3, jitter(c.seed(), i + 9) * .35), (i == 0 ? .16 : .6) * life + .005, Quat.axis(V.UP, i + age * .15));
            if (age == 0) { burst(c, Layer.BODY, ParticleKind.FLAME, V.ZERO, 6, .08); c.sound(Layer.BODY, "item.firecharge.use", .25f, 1.6f); }
        });
    }
    static Effect firework(WeaponTheme theme) {
        return Clip.of(20, (age, c) -> {
            for (int i = 0; i < 12; i++) {
                V way = scatter(c.seed(), i);
                double far = 1.9 * out(span(age, 0, 10)), size = .16 * (1 - in(span(age, 6, 20)));
                c.model(i, Look.block(i % 3 == 0 ? "yellow_concrete" : i % 3 == 1 ? "red_concrete" : "white_concrete"), way.mul(far).sub(new V(0, .006 * age * age, 0)), size + .005, Quat.axis(way, age * .4));
            }
            if (age > 0) return;
            burst(c, Layer.IMPACT, ParticleKind.FIREWORK, V.ZERO, 20, .2); c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, theme.accent()), V.ZERO);
            c.sound(Layer.IMPACT, "entity.firework_rocket.blast", .6f, 1.1f); c.sound(Layer.BODY, "entity.firework_rocket.twinkle", .4f, 1.2f);
        });
    }
    static Effect frost(double height, int hold) {
        return Clip.of(hold + 8, (age, c) -> {
            double grow = pop(span(age, 0, 4)), melt = 1 - in(span(age, hold, hold + 8));
            for (int i = 0; i < 4; i++) crystal(c, i * 2, i % 2 == 0 ? ICE : GLASS, VfxMath.polar(.5, i * 1.57 + .4, -height * .55), VfxMath.polar(.35, i * 1.57 + .4, 1), height * (.7 + .2 * noise(c.seed(), i)) * grow * melt, .22, i);
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.SNOWFLAKE, V.ZERO, 12, .1); c.sound(Layer.IMPACT, "block.glass.break", .5f, 1.4f); }
        });
    }
    /** @param from where it jumped from, as a way in the world from the chest it strikes */
    static Effect shock(WeaponTheme theme, V from) {
        return Clip.of(8, (age, c) -> {
            V start = c.local(c.origin().add(from));
            if (age < 6) path(c, 0, Look.block(age % 4 < 2 ? "white_concrete" : theme.block()), VfxMath.jagged(start, V.ZERO, 6, .5, c.seed() + age / 2), .07 * (1 - age / 8.0));
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, V.ZERO, 8, .12); c.sound(Layer.IMPACT, "block.copper_bulb.turn_on", .6f, 1.8f); c.sound(Layer.BODY, "entity.lightning_bolt.impact", .15f, 2f); }
        });
    }
    static Effect bite(WeaponTheme theme) {
        return Clip.of(10, (age, c) -> {
            double shut = in(span(age, 0, 4)), gone = 1 - span(age, 6, 10);
            for (int i = 0; i < 4; i++) { double side = i < 2 ? 1 : -1; spike(c, i * 3, block(theme), new V((i % 2 - .5) * .42, side * (.75 - .4 * shut), -.35), new V(0, -side, 0), .42 * gone, .13); }
            if (age == 4) { burst(c, Layer.IMPACT, ParticleKind.DAMAGE, V.ZERO, 3, .1); c.sound(Layer.IMPACT, "entity.wolf.growl", .2f, 1.7f); }
        });
    }
    static void venom(Canvas c, MarkField.Spot spot, int age) {
        for (int i = 0; i < spot.count; i++) {
            double rise = (age * .02 + i * .37) % 1;
            c.model(i, Look.block("lime_stained_glass"), VfxMath.polar(spot.width * .5 + .12, i * 2.1 + age * .04, spot.height * rise), .14 * swell(rise) + .02, Quat.axis(new V(1, 1, 0), age * .1 + i));
        }
    }
    static Effect motes(int color, V way) {
        return Clip.of(10, (age, c) -> {
            V goal = c.local(c.origin().add(way));
            if (age < 4) for (int i = 0; i < 4; i++) { V at = scatter(c.seed() + age, i).mul(.3); c.point(Layer.BODY, Paint.trail(color, goal.sub(at), 8), at); }
            double t = out(age / 10.0);
            c.model(0, Look.block("shroomlight"), V.ZERO.lerp(goal, t).add(new V(0, .5 * swell(t), 0)), .1 * (1 - .5 * t), Quat.axis(LEFT, age));
        });
    }
    static Effect pierce(WeaponTheme theme) {
        return Clip.of(10, (age, c) -> {
            double go = out(span(age, 0, 4)), thin = 1 - span(age, 4, 10);
            spike(c, 0, block(theme), new V(0, 0, -1.4 + 1.2 * go), V.FORWARD, 2.1 * go, .2 * thin);
            ring(c, 4, Look.block("white_concrete"), new V(0, 0, .3 + .5 * go), V.FORWARD, .2 + .4 * go, 6, .05 * thin, 0);
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 8, .25); c.sound(Layer.IMPACT, "item.trident.hit", .5f, 1.5f); }
        });
    }
    static Effect cut(WeaponTheme theme, double tilt) {
        return Clip.of(8, (age, c) -> {
            double go = out(span(age, 0, 4)), thin = 1 - in(span(age, 3, 8));
            crescent(c, 0, block(theme), new V(0, 0, -.9), VfxMath.rotate(V.UP, V.FORWARD, tilt), V.FORWARD, 1.25, 110 * go, 6, .24 * thin);
            if (age == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SWEEP), V.ZERO);
        });
    }
    static Effect cross(WeaponTheme theme, boolean silent) {
        return Clip.of(10, (age, c) -> {
            double thin = 1 - in(span(age, 4, 10));
            for (int i = 0; i < 2; i++) {
                V way = new V(i == 0 ? 1 : -1, 1, 0).unit().mul(.95 * out(span(age, i * 2 - 1, i * 2 + 3))), front = new V(0, 0, -.5);
                c.beam(i, block(theme), front.sub(way), front.add(way), .1 * thin);
                c.beam(2 + i, Look.block("white_concrete"), front.sub(way.mul(.7)), front.add(way.mul(.7)).sub(new V(0, 0, .04)), .05 * thin);
            }
            if (age == 2) { burst(c, Layer.IMPACT, ParticleKind.MAGIC_CRIT, V.ZERO, 8, .2); if (!silent) c.sound(Layer.IMPACT, "entity.player.attack.crit", .6f, .8f); }
        });
    }
    static Effect verdict(WeaponTheme theme) {
        return Clip.of(10, (age, c) -> {
            double fall = in(span(age, 0, 4)), thin = 1 - span(age, 5, 10);
            c.model(0, block(theme), new V(0, 1.6 - 1.5 * fall, -.1), new V(.9, .7 * thin + .02, .07), Quat.IDENTITY);
            c.model(1, Look.block("white_concrete"), new V(0, 1.25 - 1.5 * fall, -.1), new V(.92, .07 * thin + .01, .08), Quat.IDENTITY);
            if (age == 4) { burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 8, .2); c.sound(Layer.IMPACT, "block.anvil.land", .25f, 1.7f); }
        });
    }
    static Effect knock(WeaponTheme theme, boolean clang) {
        return Clip.of(12, (age, c) -> {
            ring(c, 0, block(theme), new V(0, 0, -.2 + .05 * age), V.FORWARD, .25 + .75 * out(span(age, 0, 7)), 8, .11 * (1 - span(age, 5, 12)), .39);
            debris(c, 10, block(theme), 5, V.ZERO, .12, .2, age, .16 * (1 - span(age, 8, 12)) + .005);
            if (age > 0) return;
            c.sound(Layer.IMPACT, clang ? "block.anvil.place" : "entity.player.attack.knockback", clang ? .45f : .7f, clang ? 1.6f : .8f);
            if (clang) c.sound(Layer.BODY, "block.bell.use", .4f, 1.9f);
        });
    }
    static Effect echo(WeaponTheme theme) {
        return Clip.of(10, (age, c) -> {
            double go = out(span(age, 0, 5)), fade = 1 - span(age, 4, 10);
            for (int k = 0; k < 2; k++) crescent(c, k * 8, Look.block(k == 0 ? "white_stained_glass" : theme.block()), new V(0, .1, -1.1 + k * .12), new V(.5, 1, 0), V.FORWARD, 1.5 - k * .18, 140 * go, 7, (k == 0 ? .4 : .14) * fade);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", .5f, .6f); c.sound(Layer.BODY, "block.amethyst_block.resonate", .35f, 1.4f); }
        });
    }
    static Effect guard(WeaponTheme theme) {
        return Clip.of(14, (age, c) -> {
            double size = pop(span(age, 0, 4)) * (1 - in(span(age, 8, 14)));
            V at = new V(0, 1, 1);
            c.model(0, Look.panel(theme.accent(0x60)), at, new V(1.5 * size, 1.7 * size, 1), Quat.IDENTITY);
            ring(c, 1, block(theme), at, V.FORWARD, .95 * size + .01, 6, .1, Math.PI / 6);
            if (age == 0) c.sound(Layer.IMPACT, "item.shield.block", .7f, 1.2f);
        });
    }
    static Effect toll(WeaponTheme theme, double radius) {
        return Clip.of(18, (age, c) -> {
            for (int k = 0; k < 2; k++) ring(c, k * 14, block(theme), new V(0, .15 + k * .5, 0), V.UP, .4 + (radius - .4) * out(span(age, k * 3, 12 + k * 3)), 14, .12 * (1 - span(age, 8 + k * 3, 18)), k * .22);
            if (age == 0) { wave(c, Layer.OUTLINE, ParticleKind.WAX_ON, new V(0, .3, 0), 20, .3); c.sound(Layer.IMPACT, "block.bell.use", .9f, .8f); c.sound(Layer.BODY, "block.bell.resonate", .5f, 1.3f); }
        });
    }
    static Effect lantern(WeaponTheme theme, V way) {
        return Clip.of(14, (age, c) -> {
            V goal = c.local(c.origin().add(way)); double t = smooth(span(age, 2, 12)); V at = V.ZERO.lerp(goal, t).add(new V(0, 1.1 * swell(t), 0));
            c.model(0, Look.block("lantern"), at, .6 * pop(span(age, 0, 4)) * (1 - span(age, 12, 14)), Quat.axis(V.FORWARD, .3 * Math.sin(age * .8)));
            c.point(Layer.BODY, Paint.dust(theme.accent(), .9f), at);
            if (age != 12) return;
            for (int i = 0; i < 3; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.HEART), goal.add(new V(jitter(c.seed(), i) * .4, .8 + i * .15, 0)));
            c.soundAt(Layer.IMPACT, goal, "block.amethyst_block.chime", .6f, 1.5f);
        });
    }
    static Effect sticky(WeaponTheme theme, double height) {
        return Clip.of(20, (age, c) -> {
            double t = out(span(age, 0, 5)), thin = 1 - span(age, 12, 20);
            for (int i = 0; i < 4; i++) {
                V top = VfxMath.polar(.35, i * 1.6 + .3, -height * .1), foot = VfxMath.polar(.75, i * 1.6 + .3, -height * .55 + .05);
                c.beam(i, block(theme), top, top.lerp(foot, t), .09 * thin);
                c.model(4 + i, block(theme), foot, new V(.42 * t, .06, .42 * t).mul(thin), Quat.axis(V.UP, i));
            }
            if (age == 0) c.sound(Layer.BODY, "block.honey_block.place", .6f, 1.1f);
        });
    }
    static Effect face(int color) {
        return Clip.of(16, (age, c) -> {
            double turn = Math.PI * 2 * out(span(age, 0, 10)), size = envelope(age, 3, 16, 5);
            V at = new V(.9, 1.1, .3);
            c.model(0, Look.block("stripped_spruce_log"), at, new V(.06, 1.3 * size, .06), Quat.IDENTITY);
            c.model(1, Look.panel(0xE0 << 24 | color), at.add(VfxMath.polar(.32, turn + 1.57, .35)), new V(.6 * size, .5 * size, 1), Quat.axis(V.UP, turn));
            if (age == 0) c.sound(Layer.BODY, "item.armor.equip_leather", .7f, 1.4f);
        });
    }
    static Effect cheer(WeaponTheme theme, int crowd) {
        return Clip.of(10, (age, c) -> {
            for (int i = 0; i < crowd; i++) c.model(i, block(theme), VfxMath.polar(.8, i * Math.PI * 2 / crowd, .3 * swell(age / 10.0)), new V(.08, .4 * swell(age / 10.0) + .01, .08), Quat.IDENTITY);
            if (age == 0 && crowd > 1) c.sound(Layer.BODY, "block.wooden_button.click_on", .3f + .08f * crowd, 1.2f);
        });
    }
    /** Pieces of the crown circling at the knees, out of sight of the one who wears it. */
    static Effect crown(Anchor anchor, WeaponTheme theme) {
        return Clip.on(anchor, 6000, 8, (age, closing, c) -> {
            for (int i = 0; i < (int) anchor.value; i++) {
                double a = age * .07 + i * Math.PI * 2 / EffectKind.CROWN;
                V at = VfxMath.polar(1.35 + closing * 1.5, a, .55 + .08 * Math.sin(age * .1 + i));
                c.model(i, Look.block(i % 3 == 0 ? "gold_block" : theme.block()), at, new V(.2, i % 3 == 0 ? .42 : .26, .07).mul(1 - closing), Quat.axis(V.UP, a));
            }
        });
    }
    static Effect crownfall(WeaponTheme theme, double radius) {
        return Clip.of(22, (age, c) -> {
            double fall = in(span(age, 0, 6)), gone = 1 - in(span(age, 12, 22));
            for (int i = 0; i < EffectKind.CROWN; i++) {
                double a = i * Math.PI / 6; V at = VfxMath.polar(radius * (.35 + .55 * (i % 2)), a, .5 + 4 * (1 - fall));
                c.model(i, Look.block(i % 2 == 0 ? "gold_block" : theme.block()), at, new V(.28, 1.2, .12).mul(gone), Quat.axis(V.UP, a).mul(Quat.axis(LEFT, .35 + (1 - fall))));
            }
            if (age < 6) return;
            ring(c, 20, block(theme), new V(0, .1, 0), V.UP, radius * out(span(age, 5, 14)), 12, .12 * (1 - span(age, 10, 18)), 0);
            if (age == 6) { wave(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .1, 0), 18, .25); c.sound(Layer.IMPACT, "block.anvil.land", .5f, 1.3f); c.sound(Layer.BODY, "block.bell.use", .6f, .6f); }
        });
    }
    static Effect pact(WeaponTheme theme) {
        return Clip.of(16, (age, c) -> {
            double size = pop(span(age, 0, 5)) * (1 - in(span(age, 10, 16)));
            for (int i = 0; i < 2; i++) c.model(i, Look.sheet(theme.color(0xC0)), new V(0, 0, -.6 - i * .02), size, Quat.axis(V.UP, Math.PI).mul(Quat.axis(V.FORWARD, i * Math.PI / 4 + age * .08)));
            c.model(3, Look.rune("x", theme.accent(0xFF)), new V(0, 0, -.65), .9 * size, Quat.axis(V.UP, Math.PI));
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.FLAME, V.ZERO, 8, .12); c.sound(Layer.IMPACT, "item.book.page_turn", .9f, .6f); c.sound(Layer.BODY, "entity.evoker.cast_spell", .4f, .7f); }
        });
    }
    static Effect string(int which) {
        int color = which == 1 ? 0x3F6BD8 : which == 2 ? 0x9A5BE0 : 0xE0442A;
        Look wool = Look.block(which == 1 ? "blue_wool" : which == 2 ? "purple_wool" : "red_wool");
        return Clip.of(12, (age, c) -> {
            double go = out(span(age, 0, 6)), thin = 1 - span(age, 5, 12);
            for (int i = 0; i < 5; i++) { V way = VfxMath.rotate(V.UP, V.FORWARD, i * Math.PI * .4); c.beam(i, wool, way.mul(.25 + .5 * go), way.mul(.45 + .7 * go), .09 * thin); }
            if (age == 0) { circle(c, Layer.IMPACT, Paint.dust(color, 1f), V.ZERO, V.FORWARD, .5, 10, 0); c.sound(Layer.IMPACT, which == 1 ? "block.glass.hit" : which == 2 ? "block.copper_bulb.turn_on" : "item.firecharge.use", .35f, 1.5f); }
        });
    }
    static Effect hatch() {
        return Clip.of(16, (age, c) -> {
            debris(c, 0, Look.block("white_concrete"), 8, V.ZERO, .12, .22, age, .18 * (1 - span(age, 10, 16)) + .01);
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.POOF, V.ZERO, 6, .06); c.sound(Layer.IMPACT, "entity.turtle.egg_hatch", .8f, 1.2f); c.sound(Layer.BODY, "entity.chicken.hurt", .7f, 1.8f); }
        });
    }
    static Effect coin() {
        return Clip.of(16, (age, c) -> {
            c.model(0, Look.item("emerald"), new V(0, .6 + 1.4 * out(age / 16.0), 0), .5 * (1 - in(span(age, 10, 16))), Quat.axis(V.UP, age * .6));
            if (age == 0) c.sound(Layer.IMPACT, "entity.experience_orb.pickup", .6f, .7f);
        });
    }
    static Effect arrow(Anchor anchor, WeaponTheme theme) {
        V[] last = {null};
        return Clip.on(anchor, 60, 3, (age, closing, c) -> {
            boolean flying = last[0] == null || anchor.at().sub(last[0]).length() > .1;
            last[0] = anchor.at();
            if (!flying) return;
            c.model(0, block(theme), new V(0, 0, -.7), new V(.05, .05, 1.3 * (1 - closing) + .01), Quat.IDENTITY);
            c.point(Layer.BODY, Paint.fade(theme.accent(), theme.color(), .8f), new V(0, 0, -1));
        });
    }
}
