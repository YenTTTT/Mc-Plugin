package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of firearms look like. Those that start at the muzzle have local +z along the barrel. */
final class GunVfx {
    private GunVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }
    private static final Look SMOKE = Look.block("white_stained_glass"), GREY = Look.block("light_gray_stained_glass"), HOT = Look.block("shroomlight"), FLAME = Look.block("orange_stained_glass");

    /** At the muzzle: a wide blast from one or two barrels, and the smoke it leaves. */
    static Effect muzzle(WeaponTheme theme, int barrels, double range, double half, boolean cloud) {
        return Clip.of(cloud ? 34 : 24, (age, c) -> {
            double go = out(span(age, 0, 6)), thin = 1 - in(span(age, 2, 10));
            for (int b = 0; b < barrels; b++) {
                V from = v(barrels == 1 ? 0 : b == 0 ? .28 : -.28, 0, 0);
                if (thin > 0) for (int i = 0; i < 7; i++) {
                    double a = (i - 3) / 3.0 * half, up = (i % 2 == 0 ? .5 : -.5) * half * .5; V way = v(Math.sin(a), Math.sin(up), Math.cos(a)).unit(), tip = from.add(way.mul(range * go));
                    c.beam(b * 10 + i, i % 2 == 0 ? HOT : block(theme), from.add(way.mul(range * go * .35)), tip, .12 * thin + .01);
                }
                double flash = 1 - span(age, 0, 5); for (int i = 0; i < 2 && flash > 0; i++) cube(c, b * 10 + 7 + i, i == 0 ? WHITE : FLAME, from.add(v(0, 0, .4)), (i == 0 ? .6 : 1) * flash, Quat.axis(v(1, 1, 1), i + age));
                ring(c, 20 + b * 8, FLAME, from.add(v(0, 0, .6 + go)), V.FORWARD, .3 + 1.1 * go, 8, .13 * thin + .005, b);
            }
            for (int i = 0; i < (cloud ? 11 : 6); i++) { double t = span(age, 1 + i % 4, cloud ? 34 : 24); if (t <= 0) continue; V way = scatter(c.seed(), i); cube(c, 37 + i, i % 2 == 0 ? SMOKE : GREY, v(way.x() * (.5 + (cloud ? 1.3 : .6) * t), way.y() * .5 + .6 * t, way.z() * .8 + (cloud ? .2 : 1) + .5 * t), (cloud ? 1.5 : .9) * swell(.25 + .75 * t) + .01, Quat.axis(way, i + t)); }
            if (age > 0) return;
            for (int i = 0; i < 18; i++) c.point(Layer.IMPACT, Paint.moving(i % 3 == 0 ? ParticleKind.LARGE_SMOKE : ParticleKind.FLAME, v(jitter(c.seed(), i) * Math.tan(half), jitter(c.seed(), i + 20) * .25, 1), .3 + .3 * noise(c.seed(), i)), v(0, 0, .4));
            c.sound(Layer.IMPACT, "entity.generic.explode", .8f, barrels == 1 ? 1.5f : 1.1f); c.sound(Layer.IMPACT, "entity.firework_rocket.large_blast", 1, barrels == 1 ? 1 : .6f); if (cloud) c.sound(Layer.BODY, "entity.breeze.jump", .8f, 1);
        });
    }

    static Effect bellJump(WeaponTheme theme, V goal, int ticks, int step) {
        Look gold = block(theme), clear = Look.block("yellow_stained_glass");
        return Clip.of(ticks + 14, (age, c) -> {
            V end = c.local(c.origin().add(goal)); double t = Math.min(1, age / (double) ticks), thin = 1 - in(span(age, 2, ticks + 10)); V at = end.mul(t);
            c.beam(0, HOT, V.ZERO, at.length() < .05 ? v(0, 0, .05) : at, .07 * thin + .01); c.beam(1, clear, V.ZERO, at.length() < .05 ? v(0, 0, .05) : at, .2 * thin + .01);
            if (age < ticks) cube(c, 2, gold, at, .34, Quat.axis(v(1, 1, 0), age));
            else {
                double size = (.75 + .22 * step) * envelope(age - ticks, 3, 14, 6); bell(c, 3, gold, Look.block("raw_gold_block"), end.add(up(size * .6)), size, .5 * Math.sin((age - ticks) * .9));
                ring(c, 9, clear, end, V.UP, .5 + (1.2 + .35 * step) * out(span(age, ticks, ticks + 10)), 12, .16 * (1 - span(age, ticks, ticks + 12)) + .005, age * .1);
            }
            if (age == 0) sound(c, Layer.BODY, "entity.firework_rocket.blast", V.ZERO, .6, 1.5);
            if (age == ticks) { for (int i = 0; i < 2 + step; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.NOTE), end.add(VfxMath.polar(.7, i * 1.3, .9))); burst(c, Layer.IMPACT, ParticleKind.CRIT, end, 8 + step * 2, .3); sound(c, Layer.IMPACT, "block.bell.use", end, .5 + .12 * step, 1.5 - .16 * step); }
        });
    }

    /** At the muzzle: one of a row of shots. The heat grows with each. */
    static Effect ember(WeaponTheme theme, double length, boolean struck, int nth) {
        return Clip.of(9, (age, c) -> {
            double t = span(age, 0, 3), thin = 1 - span(age, 2, 9), heat = nth / 7.0; V from = v(0, 0, Math.min(length - .1, length * t * .6)), to = v(0, 0, Math.max(.2, length * t));
            c.beam(0, HOT, from, to, .11 * thin + .01); c.beam(1, block(theme), from.lerp(to, .3), to, .22 * thin + .01);
            cube(c, 2, WHITE, v(0, 0, .25), .34 * (1 - span(age, 0, 3)), Quat.axis(V.FORWARD, nth)); cube(c, 3, FLAME, v(0, 0, .35), (.45 + .35 * heat) * (1 - span(age, 0, 5)), Quat.axis(v(1, 1, 0), nth + age));
            for (int i = 0; i < 3; i++) column(c, 4 + i, i % 2 == 0 ? HOT : FLAME, v(0, 0, -.1), VfxMath.rotate(v(0, 1, .7), V.FORWARD, i * 2.1 + nth), (.4 + .4 * heat) * thin, .07, 0);
            if (struck && age >= 2) for (int i = 0; i < 4; i++) { V way = scatter(c.seed(), i); cube(c, 7 + i, i % 2 == 0 ? block(theme) : HOT, v(0, 0, length).add(way.mul(.8 * span(age, 2, 9))), .3 * thin, Quat.axis(way, age)); }
            if (age == 2 && struck) burst(c, Layer.IMPACT, ParticleKind.FLAME, v(0, 0, length), 8, .12);
            if (age > 0) return;
            for (int i = 0; i < 2 + nth / 2; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, v(jitter(c.seed(), i) * .4, 1, 0), .06), v(0, .1, .1)); c.sound(Layer.IMPACT, "entity.blaze.shoot", .5f, 1.2f + .08f * nth); c.sound(Layer.IMPACT, "entity.firework_rocket.blast", .7f, .9f + .06f * nth); if (nth == 7) c.sound(Layer.BODY, "block.fire.extinguish", .7f, 1);
        });
    }

    static Effect mortar(WeaponTheme theme, V goal, int land, double radius) {
        Look iron = block(theme), dark = Look.block("black_concrete"), dirt = Look.block("coarse_dirt");
        return Clip.of(land + 34, (age, c) -> {
            V end = c.local(c.origin().add(goal)), from = v(0, 1.5, .8); double t = span(age, 0, land), gone = 1 - in(span(age, land + 22, land + 34));
            if (age < land) {
                V at = from.lerp(end, t).add(up(13 * swell(t))); cube(c, 0, iron, at, 1.05, Quat.axis(v(1, .6, 0), age * .25)); cube(c, 1, dark, at, .95, Quat.axis(v(1, .6, 0), age * .25 + .78)); column(c, 2, HOT, at.add(up(.5)), V.UP, .3, .12, age);
                for (int i = 0; i < 2; i++) mark(c, 3 + i, (int) (0x30 + 0x58 * t) << 24, end.add(up(.06 + i * .01)), radius * 1.75 * (.15 + .85 * t), i * .78); ring(c, 5, Look.block("red_concrete"), end.add(up(.08)), V.UP, radius, 12, .06 + .05 * (age / 4 % 2), 0);
                c.point(Layer.BODY, Paint.of(ParticleKind.LARGE_SMOKE), at); c.point(Layer.BODY, Paint.of(ParticleKind.FLAME), at.add(up(.8)));
                double puff = 1 - span(age, 2, 12); for (int i = 0; i < 4; i++) cube(c, 17 + i, i % 2 == 0 ? SMOKE : GREY, from.add(scatter(c.seed(), i).mul(.3 + age * .07)).add(v(0, .4, .5)), .9 * puff, Quat.axis(V.UP, i + age * .1));
            } else {
                for (int i = 0; i < 12; i++) { double a = i * Math.PI / 6, up = pop(span(age, land, land + 5)) * gone; V out = VfxMath.polar(1, a, 0); box(c, i, i % 3 == 0 ? Look.block("stone") : dirt, end.add(out.mul(radius * .72)).add(up(.2 * up)), v(1.2, .7, .9).mul(up), orient(V.UP.add(out.mul(.9)), out)); }
                disc(c, 12, dark, end.add(up(.03)), V.UP, radius * .66 * gone, .05, .2); blast(c, 16, 14, end.add(up(.8)), radius * .8, span(age, land, land + 18), WHITE, HOT, FLAME, Look.block("gray_concrete"), GREY); debris(c, 30, dirt, 12, end.add(up(.3)), .3, .6, age - land, .45 * gone);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.generic.explode", .6f, 1.4f); c.sound(Layer.BODY, "entity.firework_rocket.launch", 1, .5f); } if (age == land - 14) sound(c, Layer.BODY, "entity.arrow.shoot", end.add(up(6)), 1, .5);
            if (age == land) { c.point(Layer.IMPACT, Paint.of(ParticleKind.EXPLOSION), end.add(up(1))); for (int i = 0; i < 22; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.POOF, VfxMath.polar(1, i * .29, .12), .35), end.add(up(.3))); sound(c, Layer.IMPACT, "entity.generic.explode", end, 1, .55); sound(c, Layer.IMPACT, "item.mace.smash_ground_heavy", end, 1, .7); }
        });
    }

    /** At the muzzle. Nothing is heard until something is missing. */
    static Effect hole(WeaponTheme theme, int shot, double length) {
        Look rim = Look.block("diamond_block"), thread = Look.block("cyan_stained_glass");
        return Clip.of(shot + 34, (age, c) -> {
            double gone = 1 - in(span(age, shot + 22, shot + 34)), far = Math.max(1, length);
            if (age < shot) {
                double t = age / (double) shot; c.beam(0, WHITE, v(0, 0, .6), v(0, 0, .6 + (far - .6) * out(t)), .02 + .02 * t); for (int i = 0; i < 2; i++) ring(c, 1 + i * 10, thread, v(0, 0, 1 + i * .8), V.FORWARD, .15 + 1.5 * (1 - in(t)) * (1 + i * .3), 10, .05, (i == 0 ? 1 : -1) * age * .12);
                gather(c, Layer.BODY, theme.accent(), v(0, 0, .8), 2, 3, age, 10); if (age % 5 == 0) c.sound(Layer.BODY, "block.sculk_sensor.clicking", .25f, 1.6f + age * .02f); return;
            }
            double shut = span(age, shot, shot + 5); c.beam(0, BLACK, v(0, 0, .5), v(0, 0, far), .34 * (1 - in(span(age, shot, shot + 14))) + .01); c.beam(1, thread, v(0, 0, .5), v(0, 0, far), .5 * (1 - shut) + .01);
            // The hole: a black disc with a thin bright edge that wobbles and heals.
            double size = 1.35 * pop(span(age, shot, shot + 5)) * gone; V at = v(0, 0, far); disc(c, 2, BLACK, at, V.FORWARD, size, .12, 0); ring(c, 6, rim, at, V.FORWARD, size * 1.06 + .01, 12, .07 * gone + .005, age * .05); ring(c, 18, thread, at, V.FORWARD, size * (1.3 + .1 * Math.sin(age * .5)) + .01, 10, .05 * gone + .005, -age * .08);
            for (int i = 0; i < 10; i++) { double t = (age * .06 + i * .1) % 1; V from = VfxMath.rotate(v(2.6 * (1 - t), 0, 0), V.FORWARD, i * .63 + t * 3).add(v(0, 0, far - .4 * (1 - t))); cube(c, 28 + i, i % 2 == 0 ? Look.block("polished_deepslate") : BLACK, from, .22 * (1 - t) * gone, Quat.axis(scatter(c.seed(), i), age * .3)); }
            if (age == shot) { c.point(Layer.IMPACT, Paint.of(ParticleKind.SONIC), v(0, 0, far * .5)); burst(c, Layer.IMPACT, ParticleKind.REVERSE_PORTAL, at, 20, .4); sound(c, Layer.IMPACT, "block.sculk_shrieker.break", at, .5, .5); sound(c, Layer.BODY, "entity.enderman.teleport", at, .25, .5); }
        });
    }
}
