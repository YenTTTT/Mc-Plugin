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

    /** At the muzzle: a wide blast from one or two barrels, and the smoke it leaves. A cloud that is given is thick, and gone soon after its anchor has ended. */
    static Effect muzzle(WeaponTheme theme, int barrels, double range, double half, Anchor smoke) {
        boolean cloud = smoke != null;
        return Clip.of(cloud ? 34 : 24, (age, c) -> {
            if (cloud && smoke.ended()) smoke.value = Math.min(1, smoke.value + .2);
            double parted = cloud ? smoke.value : 0;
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
            for (int i = 0; i < (cloud ? 11 : 6); i++) { double t = span(age, 1 + i % 4, cloud ? 34 : 24); if (t <= 0) continue; V way = scatter(c.seed(), i); cube(c, 37 + i, i % 2 == 0 ? SMOKE : GREY, v(way.x() * (.5 + (cloud ? 1.3 : .6) * t + 1.6 * parted), way.y() * (.5 + parted) + .6 * t, way.z() * .8 + (cloud ? .2 : 1) + .5 * t), (cloud ? 1.5 : .9) * swell(.25 + .75 * t) * (1 - parted) + .01, Quat.axis(way, i + t)); }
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

    /** The sound on its way back: rings that stand upright along the way, and at home the whole bell swings once more. */
    static Effect echo(WeaponTheme theme, V goal, int ticks, int step, boolean home) {
        Look gold = block(theme), clear = Look.block("yellow_stained_glass");
        return Clip.of(ticks + (home ? 24 : 12), (age, c) -> {
            V end = c.local(c.origin().add(goal)), way = end.length() < .05 ? V.FORWARD : end.unit();
            for (int i = 0; i < 3; i++) {
                double t = span(age, i, ticks + i * 2), fade = 1 - span(age, ticks + i * 2, ticks + i * 2 + 5);
                if (t > 0 && fade > 0) ring(c, i * 8, i == 0 ? HOT : clear, end.mul(t), way, .28 + .3 * t + .12 * i, 8, .1 * fade + .005, i * .4);
            }
            if (age >= ticks) {
                double since = age - ticks, size = (home ? 1.5 : .6) * envelope((int) since, 3, home ? 22 : 11, 6);
                bell(c, 24, gold, Look.block("raw_gold_block"), end.add(up(size * .6 + (home ? .5 : 0))), size, (home ? 1 : .5) * Math.sin(since * .55) * (1 - since / 30));
                if (home) ring(c, 30, gold, end.sub(up(.9)), V.UP, .4 + 2.2 * out(span(since, 0, 12)), 12, .2 * (1 - span(since, 0, 14)) + .005, since * .08);
            }
            if (age == 0) sound(c, Layer.BODY, "block.bell.resonate", V.ZERO, .5, 1.6);
            if (age == ticks) { sound(c, Layer.IMPACT, "block.bell.use", end, home ? 1 : .6, home ? .6 : 1.5 - .12 * step); for (int i = 0; i < (home ? 6 : 2); i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.NOTE), end.add(VfxMath.polar(home ? 1.1 : .6, i * 1.05, .8))); }
        });
    }

    /** At the muzzle: one of a row of shots. The heat grows with each. */
    static Effect ember(WeaponTheme theme, double length, boolean struck, int nth) {
        return Clip.of(9, (age, c) -> {
            double t = span(age, 0, 3), thin = 1 - span(age, 2, 9), heat = nth / 7.0; V from = v(0, 0, Math.min(length - .1, length * t * .6)), to = v(0, 0, Math.max(.2, length * t));
            c.beam(0, HOT, from, to, .11 * thin + .01); c.beam(1, block(theme), from.lerp(to, .3), to, .22 * thin + .01);
            cube(c, 2, WHITE, v(0, 0, .25), .34 * (1 - span(age, 0, 3)), Quat.axis(V.FORWARD, nth)); cube(c, 3, FLAME, v(0, 0, .35), (.3 + .2 * heat) * (1 - span(age, 0, 5)), Quat.axis(v(1, 1, 0), nth + age));
            for (int i = 0; i < 3; i++) column(c, 4 + i, i % 2 == 0 ? HOT : FLAME, v(0, 0, -.1), VfxMath.rotate(v(0, 1, .7), V.FORWARD, i * 2.1 + nth), (.25 + .25 * heat) * thin, .05, 0);
            if (struck && age >= 2) for (int i = 0; i < 4; i++) { V way = scatter(c.seed(), i); cube(c, 7 + i, i % 2 == 0 ? block(theme) : HOT, v(0, 0, length).add(way.mul(.8 * span(age, 2, 9))), .3 * thin, Quat.axis(way, age)); }
            if (age == 2 && struck) burst(c, Layer.IMPACT, ParticleKind.FLAME, v(0, 0, length), 8, .12);
            if (age > 0) return;
            for (int i = 0; i < 1 + nth / 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, v(-1, .5 + .4 * noise(c.seed(), i), 0), .1), v(-.25, 0, .1)); c.sound(Layer.IMPACT, "entity.blaze.shoot", .5f, 1.2f + .08f * nth); c.sound(Layer.IMPACT, "entity.firework_rocket.blast", .7f, .9f + .06f * nth); if (nth == 7) c.sound(Layer.BODY, "block.fire.extinguish", .7f, 1);
        });
    }

    /** Where the ball leaves the barrel, above the feet and in front of them. */
    static final double MORTAR_UP = 1.3, MORTAR_OUT = 1.3;
    /** Where the ball is after this share of its flight. */
    static V flight(V from, V end, double t) { return from.lerp(end, t).add(up(13 * swell(t))); }
    /** The anchor is the place where the ball comes down and knows the tick; both may still change while it flies. */
    static Effect mortar(WeaponTheme theme, V goal, Anchor spot, int latest, double radius) {
        Look iron = block(theme), dark = Look.block("black_concrete"), dirt = Look.block("coarse_dirt");
        return Clip.of(latest + 34, (age, c) -> {
            int land = spot.phase; if (age >= land + 34) return;
            V end = c.local(c.origin().add(goal).add(spot.offset())), from = v(0, MORTAR_UP, MORTAR_OUT); double t = span(age, 0, land), gone = 1 - in(span(age, land + 22, land + 34));
            if (age < land) {
                V at = flight(from, end, t); double grown = .3 + .7 * span(age, 0, 7); cube(c, 0, iron, at, 1.05 * grown, Quat.axis(v(1, .6, 0), age * .25)); cube(c, 1, dark, at, .95 * grown, Quat.axis(v(1, .6, 0), age * .25 + .78)); column(c, 2, HOT, at.add(up(.5)), V.UP, .3, .12, age);
                for (int i = 0; i < 2; i++) mark(c, 3 + i, (int) (0x30 + 0x58 * t) << 24, end.add(up(.06 + i * .01)), radius * 1.75 * (.15 + .85 * t), i * .78); ring(c, 5, Look.block("red_concrete"), end.add(up(.08)), V.UP, radius, 12, .06 + .05 * (age / 4 % 2), 0);
                c.point(Layer.BODY, Paint.of(ParticleKind.LARGE_SMOKE), at); c.point(Layer.BODY, Paint.of(ParticleKind.FLAME), at.add(up(.8)));
                double puff = 1 - span(age, 2, 12); for (int i = 0; i < 4; i++) cube(c, 17 + i, i % 2 == 0 ? SMOKE : GREY, from.add(scatter(c.seed(), i).mul(.3 + age * .07)).add(v(0, .5, .9)), .6 * puff, Quat.axis(V.UP, i + age * .1));
            } else {
                // Whoever lets it fall right before his own feet still wants to see something.
                double size = Math.min(radius * .8, Math.max(1.2, v(end.x(), 0, end.z()).length() - 1.2));
                for (int i = 0; i < 12; i++) { double a = i * Math.PI / 6, up = pop(span(age, land, land + 5)) * gone; V out = VfxMath.polar(1, a, 0), at = end.add(out.mul(radius * .72)); if (Math.hypot(at.x(), at.z()) < 2) continue; box(c, i, i % 3 == 0 ? Look.block("stone") : dirt, end.add(out.mul(radius * .72)).add(up(.2 * up)), v(1.2, .7, .9).mul(up), orient(V.UP.add(out.mul(.9)), out)); }
                disc(c, 12, dark, end.add(up(.03)), V.UP, radius * .66 * gone, .05, .2); blast(c, 16, 14, end.add(up(.8)), size, span(age, land, land + 18), WHITE, HOT, FLAME, Look.block("gray_concrete"), GREY); debris(c, 30, dirt, 12, end.add(up(.3)), .1 * size, .6, age - land, .45 * gone);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.generic.explode", .6f, 1.4f); c.sound(Layer.BODY, "entity.firework_rocket.launch", 1, .5f); } if (age == land - 14) sound(c, Layer.BODY, "entity.arrow.shoot", end.add(up(6)), 1, .5);
            if (age == land) { c.point(Layer.IMPACT, Paint.of(ParticleKind.EXPLOSION), end.add(up(1))); for (int i = 0; i < 22; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.POOF, VfxMath.polar(1, i * .29, .12), .35), end.add(up(.3))); sound(c, Layer.IMPACT, "entity.generic.explode", end, 1, .55); sound(c, Layer.IMPACT, "item.mace.smash_ground_heavy", end, 1, .7); }
        });
    }

    /** At the muzzle. Nothing is heard until something is missing. */
    static Effect hole(WeaponTheme theme, int shot, double length) {
        Look thread = Look.block("cyan_stained_glass");
        return Clip.of(shot + 11, (age, c) -> {
            double far = Math.max(1, length);
            if (age < shot) {
                double t = age / (double) shot; c.beam(0, WHITE, v(0, 0, .6), v(0, 0, .6 + (far - .6) * out(t)), .02 + .02 * t); for (int i = 0; i < 2; i++) ring(c, 1 + i * 10, thread, v(0, 0, 1 + i * .8), V.FORWARD, .15 + 1.5 * (1 - in(t)) * (1 + i * .3), 10, .05, (i == 0 ? 1 : -1) * age * .12);
                gather(c, Layer.BODY, theme.accent(), v(0, 0, .8), 2, 3, age, 10); if (age % 5 == 0) c.sound(Layer.BODY, "block.sculk_sensor.clicking", .25f, 1.6f + age * .02f); return;
            }
            double shut = span(age, shot, shot + 5); c.beam(0, BLACK, v(0, 0, Math.min(1.6, far * .5)), v(0, 0, far), .3 * (1 - in(span(age, shot, shot + 9))) + .01); c.beam(1, thread, v(0, 0, .5), v(0, 0, far), .5 * (1 - shut) + .01);
            if (age == shot) { c.point(Layer.IMPACT, Paint.of(ParticleKind.SONIC), v(0, 0, far * .5)); burst(c, Layer.IMPACT, ParticleKind.REVERSE_PORTAL, v(0, 0, far), 20, .4); sound(c, Layer.IMPACT, "block.sculk_shrieker.break", v(0, 0, far), .5, .5); sound(c, Layer.BODY, "entity.enderman.teleport", v(0, 0, far), .25, .5); }
        });
    }
}
