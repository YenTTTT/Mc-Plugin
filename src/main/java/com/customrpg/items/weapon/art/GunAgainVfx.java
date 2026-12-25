package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the second presses of firearms look like. */
final class GunAgainVfx {
    private GunAgainVfx() {}
    /** Ticks from the press to the moment that counts: the third barrel is out, the breech is open, the hole snaps shut. */
    static final int FOLD = 5, PUT_AWAY = 22, BREECH = 4, SNAP = 4;
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }
    private static final Look SMOKE = Look.block("white_stained_glass"), GREY = Look.block("light_gray_stained_glass"), HOT = Look.block("shroomlight"), FLAME = Look.block("orange_stained_glass"), RED = Look.block("red_stained_glass");

    // ---- 空中補槍

    /** Under the feet of somebody in the air: a cushion of smoke that he sits on for a moment. */
    static Effect puff(WeaponTheme theme) {
        return Clip.of(20, (age, c) -> {
            double go = out(span(age, 0, 9)), thin = 1 - in(span(age, 5, 20));
            for (int i = 0; i < 9; i++) { V out = VfxMath.polar(.35 + 1.15 * go, i * Math.PI * 2 / 9 + age * .03, 0); cube(c, i, i % 3 == 0 ? GREY : SMOKE, out.sub(up(.35 + .5 * go)), (.6 - .06 * (i % 4)) * thin * (.4 + .6 * go), Quat.axis(out, i + age * .12)); }
            for (int i = 0; i < 4; i++) box(c, 9 + i, block(theme), VfxMath.polar(.3 + .9 * go, i * 1.57 + .5, -.5 - 1.1 * in(span(age, 0, 16))), v(.12, .3, .05).mul(thin), Quat.axis(scatter(c.seed(), i), age * .5));
            if (age == 0) { wave(c, Layer.BODY, ParticleKind.POOF, up(-.3), 10, .12); c.sound(Layer.BODY, "entity.breeze.jump", .6f, 1.5f); }
        });
    }
    /** Follows the bullet: a splinter of the stock that screws itself through the air. */
    static Effect parting(WeaponTheme theme, Anchor shot) {
        return Clip.on(shot, 40, 9, (age, closing, c) -> {
            double tail = Math.min(4.5, age * 2) * (1 - closing), thin = 1 - closing;
            if (closing == 0) { column(c, 0, block(theme), v(0, 0, -.35), V.FORWARD, .7, .2, age * .9); column(c, 1, HOT, v(0, 0, .2), V.FORWARD, .28, .13, age * .9 + .78); }
            if (tail > .3) for (int arm = 0; arm < 2; arm++) {
                V from = v(0, 0, -.2);
                for (int i = 1; i <= 7; i++) { double t = i / 7.0, a = arm * Math.PI + t * 7 - age * 1.1; V to = v(Math.cos(a) * .34 * t, Math.sin(a) * .34 * t, -.2 - tail * t); c.beam(2 + arm * 7 + i - 1, arm == 0 ? SMOKE : FLAME, from, to, .09 * (1 - .8 * t) * thin + .006); from = to; }
            }
            if (closing > 0) for (int i = 0; i < 6; i++) { V way = scatter(c.seed(), i); box(c, 16 + i, block(theme), way.mul(.2 + 1.1 * out(closing)), v(.07, .34, .07).mul(thin), Quat.axis(way, i + age * .6)); }
            if (age == 0) { cube(c, 22, WHITE, V.ZERO, .5, Quat.axis(v(1, 1, 1), 1)); c.sound(Layer.IMPACT, "entity.firework_rocket.blast", .9f, 1.3f); c.sound(Layer.IMPACT, "item.crossbow.shoot", .8f, .8f); }
        });
    }
    /** Around the legs of the one that was hit: two boards and a rope, as if somebody had already seen to it. */
    static Effect splints(WeaponTheme theme, Anchor legs, int ticks, double width) {
        return Clip.on(legs, ticks, 6, (age, closing, c) -> {
            double shut = pop(span(age, 0, 5)), size = 1 - closing, half = width * .5 + .12, wobble = .12 * Math.sin(age * .8) * (1 - span(age, 4, 16));
            for (int side = -1; side <= 1; side += 2) box(c, side < 0 ? 0 : 1, block(theme), v(side * (half + .8 * (1 - shut)), .42, 0), v(.1, .85, .26).mul(size), Quat.axis(V.FORWARD, wobble + .08 * side));
            if (age >= 4) for (int i = 0; i < 2; i++) ring(c, 2 + i * 8, Look.block("white_wool"), up(.25 + .34 * i), V.UP, half * 1.12, 8, .07 * size + .004, i * .4);
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.CRIT, up(.5), 9, .25); c.sound(Layer.IMPACT, "block.wood.break", .9f, .8f); }
            if (age == 4) c.sound(Layer.IMPACT, "block.wooden_trapdoor.close", .7f, 1.5f);
        });
    }

    // ---- 第三根

    /** At the muzzle, turning with the holder: a third barrel folds out from below, fires and folds back in. */
    static Effect barrel(WeaponTheme theme, Anchor muzzle) {
        V[] fired = {null};
        return Clip.of(24, (age, c) -> {
            Frame at = Frame.facing(muzzle.at(), muzzle.direction(), 0); V look = c.local(c.origin().add(at.forward())), side = c.local(c.origin().add(at.right())), high = c.local(c.origin().add(at.up())), hinge = c.local(muzzle.at()).sub(high.mul(.42)).add(look.mul(.3));
            double open = age <= FOLD ? pop(span(age, 0, FOLD - 1)) : 1 - in(span(age, FOLD + 10, PUT_AWAY)), kick = age < FOLD ? 0 : .25 * (1 - out(span(age, FOLD, FOLD + 8))), swing = (1 - open) * 1.9;
            V way = VfxMath.rotate(look, side, swing), base = hinge.sub(way.mul(kick)); double size = Math.min(1, .3 + open);
            column(c, 0, block(theme), base, way, 1.15 * size, .26 * size, .78); column(c, 1, Look.block("cut_copper"), base.add(way.mul(.95 * size)), way, .2 * size, .36 * size, .78); column(c, 2, BLACK, base.add(way.mul(1.0 * size)), way, .17 * size, .2 * size, .78); column(c, 3, Look.block("dark_oak_planks"), base.sub(way.mul(.1)), way, .22 * size, .28 * size, .78);
            V mouth = base.add(way.mul(1.2));
            if (age >= FOLD) {
                // The smoke stays where the shot was, the holder does not.
                double since = age - FOLD, flash = 1 - span(since, 0, 4); if (fired[0] == null) fired[0] = muzzle.at().add(at.forward().mul(1.2)); V smoke = c.local(fired[0]);
                for (int i = 0; i < 4; i++) column(c, 4 + i, i % 2 == 0 ? HOT : FLAME, mouth, VfxMath.rotate(side, look, i * Math.PI / 2 + .78).add(look.mul(.5)), 1.1 * out(span(since, 0, 2)) * flash, .2 * flash, 0);
                for (int i = 0; i < 5; i++) { double t = span(since, i % 3, 19); cube(c, 8 + i, i % 2 == 0 ? SMOKE : GREY, smoke.add(scatter(c.seed(), i).mul(.15 + .5 * t)).add(look.mul(.9 * out(t))).add(up(.5 * t)), .38 * swell(.2 + .8 * t), Quat.axis(V.UP, i + age * .1)); }
            }
            if (age == 0) { c.sound(Layer.BODY, "block.copper_trapdoor.open", 1, .8f); c.sound(Layer.BODY, "block.iron_trapdoor.open", .6f, 1.4f); }
            if (age == FOLD - 1) c.sound(Layer.BODY, "block.lever.click", .8f, .8f);
            if (age == FOLD) { c.sound(Layer.IMPACT, "entity.generic.explode", .7f, .8f); c.sound(Layer.IMPACT, "entity.iron_golem.attack", .9f, .6f); }
        });
    }
    /** Follows the slug: a lump of copper that pushes the air aside like a plough. */
    static Effect slug(WeaponTheme theme, Anchor shot) {
        return Clip.on(shot, 40, 10, (age, closing, c) -> {
            double thin = 1 - closing, back = Math.min(3.4, age * 2.6);
            if (closing == 0) { for (int i = 0; i < 2; i++) box(c, i, block(theme), V.ZERO, v(.5, .5, .62), Quat.axis(V.FORWARD, age * .5 + i * .78)); cube(c, 2, Look.block("cut_copper"), v(0, 0, .34), .32, Quat.axis(V.FORWARD, age * .5)); cube(c, 3, HOT, v(0, 0, -.34), .36, Quat.axis(V.FORWARD, -age * .5)); }
            if (back > .3) for (int i = 0; i < 6; i++) { V out = VfxMath.rotate(V.UP, V.FORWARD, i * Math.PI / 3 + .5); c.beam(4 + i, i % 2 == 0 ? SMOKE : FLAME, out.mul(.36).add(v(0, 0, .1)), out.mul(.36 + .22 * back).add(v(0, 0, -back)), .1 * thin + .006); }
            if (closing == 0) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.of(ParticleKind.LARGE_SMOKE), v(0, 0, -.6 - i * .8));
        });
    }
    /** Where the slug goes through somebody. */
    static Effect dent(WeaponTheme theme) {
        return Clip.of(13, (age, c) -> {
            double go = out(span(age, 0, 9)), thin = 1 - in(span(age, 2, 13));
            for (int i = 0; i < 8; i++) { V out = VfxMath.rotate(V.UP, V.FORWARD, i * Math.PI / 4); column(c, i, i % 2 == 0 ? HOT : block(theme), out.mul(.3 + .8 * go), out.add(v(0, 0, .7)), .5 * thin, .12 * thin, 0); }
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 12, .4); c.sound(Layer.IMPACT, "block.anvil.land", .5f, .7f); c.sound(Layer.IMPACT, "block.copper.break", 1, .6f); }
        });
    }

    // ---- 散熱

    /** Beside the holder while the barrel is red hot: it only smokes and drips. */
    static Effect glow(WeaponTheme theme, Anchor holder, int ticks) {
        return Clip.on(holder, ticks, 4, (age, closing, c) -> {
            V hand = v(-.55, 1.0, 1.15); if (age % 4 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .05), hand); if (age % 9 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.LAVA), hand);
            for (int i = 0; i < 3; i++) { double t = (age / 16.0 + i / 3.0) % 1; cube(c, i, i == 0 ? FLAME : GREY, hand.add(v(.12 * Math.sin(age * .2 + i * 2), .15 + .6 * t, 0)), .16 * swell(t) * (1 - closing), Quat.axis(V.UP, age * .1 + i)); }
            if (age % 14 == 0) c.sound(Layer.BODY, "block.fire.ambient", .5f, 1.6f);
        });
    }
    /** The breech opens beside the holder: something white hot looks out. */
    static Effect breech(WeaponTheme theme, Anchor holder) {
        return Clip.on(holder, 16, 6, (age, closing, c) -> {
            double open = pop(span(age, 0, BREECH)), size = 1 - closing; V at = v(-.75, .95, .95); Quat lid = Quat.axis(LEFT, -1.7 * open);
            column(c, 0, block(theme), at.sub(v(0, 0, .55)), V.FORWARD, 1.1 * size, .3 * size, 0); box(c, 1, HOT, at.add(up(.1)), v(.2, .22, .6).mul(size * open), Quat.IDENTITY);
            box(c, 2, Look.block("polished_blackstone"), at.add(v(0, .2, -.35)).add(lid.rotate(v(0, 0, .35))), v(.34, .08, .7).mul(size), lid);
            if (age == 0) { c.sound(Layer.BODY, "block.iron_trapdoor.open", .9f, .7f); c.sound(Layer.BODY, "block.lava.pop", 1, .7f); }
        });
    }
    /** At the feet: walls of shimmering air run outward and lie down at the edge. They stay below the eyes. */
    static Effect vent(WeaponTheme theme, double radius) {
        return Clip.of(30, (age, c) -> {
            double go = out(span(age, 0, 10)), at = 1.1 + (radius - 1.1) * go, fade = 1 - in(span(age, 7, 18));
            for (int i = 0; i < 10; i++) {
                double a = i * Math.PI / 5 + .1 * Math.sin(age * .5 + i); V out = VfxMath.polar(1, a, 0), axis = V.UP.add(out.mul(.25 + 1.3 * go)); double high = (1.05 + .3 * noise(c.seed(), i)) * Math.min(1, .5 + age * .25) * fade;
                box(c, i, i % 2 == 0 ? FLAME : RED, out.mul(at - .35).add(up(high * .4)), v(at * .5, high, .09), orient(axis, out)); box(c, 10 + i, i % 3 == 0 ? block(theme) : HOT, out.mul(at).add(up(.12 + .1 * Math.sin(age * .9 + i * 2))), v(at * .42, .14 * fade, .14 * fade), orient(V.UP, out));
            }
            for (int i = 0; i < 9; i++) { double t = span(age, 6 + i % 4, 30); V out = VfxMath.polar(radius * (.45 + .5 * noise(c.seed(), i + 9)), i * 2.4, 0); if (t > 0) cube(c, 20 + i, i % 2 == 0 ? SMOKE : GREY, out.add(up(.2 + 1.1 * t)), .5 * swell(.15 + .85 * t), Quat.axis(V.UP, i + age * .08)); }
            for (int i = 0; i < 8; i++) { double t = span(age, 0, 9 + i % 4); if (t < 1) cube(c, 29 + i, HOT, VfxMath.polar(1 + radius * .85 * out(t), i * .785 + .4, .4 + 1.1 * swell(t) * noise(c.seed(), i + 30)), .16 * (1 - t) + .02, Quat.axis(scatter(c.seed(), i), age)); }
            if (age > 0) return;
            for (int i = 0; i < 28; i++) c.point(Layer.IMPACT, Paint.moving(i % 3 == 0 ? ParticleKind.WHITE_SMOKE : ParticleKind.FLAME, VfxMath.polar(1, i * .2244, .04), .28 + .08 * (i % 3)), VfxMath.polar(1, i * .2244, .4));
            c.sound(Layer.IMPACT, "block.fire.extinguish", 1, .6f); c.sound(Layer.IMPACT, "entity.breeze.wind_burst", 1, .7f); c.sound(Layer.IMPACT, "entity.blaze.shoot", .7f, .5f);
        });
    }

    // ---- 改落點

    /** At the old place: arrows on the ground run to the new one, and high above the ball is kicked aside. Both vectors lead from the old place: to the new one and to the ball. */
    static Effect redirect(WeaponTheme theme, V way, V ball) {
        return Clip.of(22, (age, c) -> {
            V goal = c.local(c.origin().add(way)); double far = v(goal.x(), 0, goal.z()).length(); V along = far < .1 ? V.FORWARD : v(goal.x(), 0, goal.z()).unit(), side = leftOf(along); int count = (int) Math.clamp(Math.round(far / 1.6), 1, 9);
            for (int i = 0; i < count && far > 1; i++) {
                double t = (i + .7) / count, size = envelope(age - i * 8.0 / count, 2, 12, 5); if (size <= .02) continue; V tip = goal.mul(t).add(up(.12)).add(along.mul(.35));
                for (int s = -1; s <= 1; s += 2) c.beam(i * 2 + (s < 0 ? 0 : 1), i % 2 == 0 ? Look.block("red_concrete") : HOT, tip, tip.sub(along.mul(.55)).add(side.mul(.55 * s)), .16 * size);
            }
            V kick = c.local(c.origin().add(ball)); double go = out(span(age, 0, 8)), thin = 1 - span(age, 3, 14);
            for (int i = 0; i < 6; i++) { V out = VfxMath.rotate(V.UP, along, i * 1.047); column(c, 18 + i, i % 2 == 0 ? HOT : FLAME, kick, out.mul(.6).sub(along), 2.6 * go * thin, .4 * thin, 0); cube(c, 24 + i, i % 2 == 0 ? SMOKE : GREY, kick.add(out.mul(.4 + go)).sub(along.mul(1.6 * go)), .9 * thin, Quat.axis(out, i + age * .1)); }
            if (age == 0) { sound(c, Layer.IMPACT, "item.mace.smash_air", kick, 1, .6); c.sound(Layer.BODY, "block.anvil.use", .4f, 1.7f); }
        });
    }
    /** The ball still spins when it is down: iron blades cut a circle, exactly as wide as the middle that hurts more. */
    static Effect drill(WeaponTheme theme, double core) {
        return Clip.of(26, (age, c) -> {
            double spin = 9 * out(span(age, 0, 22)), size = pop(span(age, 0, 4)) * (1 - in(span(age, 15, 26)));
            for (int i = 0; i < 3; i++) crescent(c, i * 6, i == 1 ? HOT : block(theme), up(.2 + .3 * i), V.UP, VfxMath.polar(1, spin + i * 2.1, 0), Math.max(.05, core * (1 - .22 * i) * size), 200, 6, .5 * size);
            ring(c, 18, block(theme), up(.1), V.UP, Math.max(.05, core * size), 12, .1 * size + .005, spin); cube(c, 30, Look.block("black_concrete"), up(.2), .6 * size, Quat.axis(V.UP, spin * 1.5));
            if (age < 14 && age % 2 == 0) for (int i = 0; i < 4; i++) { V out = VfxMath.polar(core, spin + i * 1.57, .2); c.point(Layer.BODY, Paint.spark(out.add(up(1))), out); }
            if (age == 0) { c.sound(Layer.IMPACT, "block.grindstone.use", 1, .6f); c.sound(Layer.IMPACT, "block.anvil.land", .5f, .5f); }
        });
    }

    // ---- 鑽洞

    /** One end of the hole: black with a bright edge that never keeps still, and crumbs of the world that fall in. */
    static Effect gap(WeaponTheme theme, Anchor place, int ticks, double radius, boolean floor) {
        Look rim = Look.block("diamond_block"), thread = Look.block("cyan_stained_glass"); V axis = floor ? V.UP : V.FORWARD, lift = floor ? up(.05) : V.ZERO;
        return Clip.on(place, ticks, 4, (age, closing, c) -> {
            double size = radius * pop(span(age, 0, 6)) * (1 - closing) * (1 + .03 * Math.sin(age * .6)); if (size < .06) return;
            disc(c, 0, BLACK, lift, axis, size, .06, 0); ring(c, 4, rim, lift, axis, size * 1.05, 10, .07, age * .05); ring(c, 14, thread, lift, axis, size * (1.24 + .06 * Math.sin(age * .4)), 8, .05, -age * .08);
            for (int i = 0; i < 6; i++) { double t = (age * .05 + i / 6.0) % 1; V from = VfxShapes.around(lift.add(axis.mul(floor ? .5 * swell(t) : -.4 * swell(t))), axis, size * 1.9 * (1 - t), i * 1.05 + t * 3); cube(c, 22 + i, i % 2 == 0 ? block(theme) : BLACK, from, .2 * (1 - t), Quat.axis(scatter(c.seed(), i), age * .3)); }
            if (age % 20 == 0) c.sound(Layer.BODY, "block.sculk_sensor.clicking", .2f, .6f);
        });
    }
    /** At the feet of the one who stepped out: the edge of the world comes together around him and closes with a click. */
    static Effect shut(WeaponTheme theme, double radius) {
        Look rim = Look.block("diamond_block"), thread = Look.block("cyan_stained_glass");
        return Clip.of(18, (age, c) -> {
            double close = in(span(age, 0, SNAP)), after = span(age, SNAP, 18), at = age <= SNAP ? radius * (1 - .75 * close) : radius * .25 * (1 - out(after)), thin = 1 - in(after);
            for (int i = 0; i < 10; i++) { V out = VfxMath.polar(1, i * .628 + .3 * close, 0); double lean = age < SNAP ? 0 : .9 * out(after); box(c, i, i % 2 == 0 ? block(theme) : BLACK, out.mul(Math.max(.75, at) + .5 * after).add(up(.3)), v(.5, .62, .14).mul(thin), orient(V.UP.add(out.mul(lean - .5)), out)); }
            ring(c, 10, rim, up(.07), V.UP, Math.max(.1, at), 12, .09 * thin + .005, age * .1); if (age < SNAP + 6) ring(c, 22, thread, up(.05), V.UP, radius, 12, .06 * (1 - span(age, SNAP, SNAP + 6)) + .005, 0);
            if (age == 0) c.sound(Layer.BODY, "entity.enderman.teleport", .25f, .6f);
            if (age == SNAP) { wave(c, Layer.IMPACT, ParticleKind.REVERSE_PORTAL, up(.3), 16, .2); c.sound(Layer.IMPACT, "block.end_portal_frame.fill", .8f, .6f); c.sound(Layer.IMPACT, "block.sculk_shrieker.break", .5f, .5f); }
        });
    }
}
