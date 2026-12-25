package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of the first four village weapons look like. The moments and ways that decide who is hit are here as well. */
final class StarVfx {
    private StarVfx() {}
    private static final Look GLOW = Look.block("shroomlight"), PALE = Look.block("ochre_froglight"), CLEAR = Look.block("yellow_stained_glass"), FLAME = Look.block("orange_stained_glass"),
            INSIDE = Look.block("stripped_oak_wood"), HANDLE = Look.block("stripped_spruce_log"), STONE = Look.block("stone"), STEEL = Look.block("iron_block"), COAL = Look.block("magma_block");
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }

    /** 8 slots. A low arc that runs outward from the holder to where the blow ends and shows how wide it is. */
    static void front(Canvas c, int slot, Look look, V holder, double range, double degrees, double progress) {
        if (progress > 0 && progress < 1) crescent(c, slot, look, holder.add(up(.1)), V.UP, V.FORWARD, .8 + (range - .8) * out(progress), degrees, 8, .5 * (1 - progress) + .04);
    }

    // ---- sword

    private static final int RISE = 12, HANG = 28;
    static final int LAND = 38, BAT = 5;
    /** Where the bat meets the star, seen from the holder's feet. */
    static final V BALL = v(0, 1.15, 1.7);
    /** The left hand that tosses it, and where it floats: beside the head of somebody who stands close, so that both can be seen. */
    static final V PALM = v(.5, 1.05, .9), TOP = v(1.15, 2.05, 2.9);
    /** Where a tossed star is: up, a moment of floating, down. */
    static V tossedAt(int age, V from, V top, V spot) {
        if (age <= RISE) return from.lerp(top, out(age / (double) RISE));
        if (age <= HANG) return top.add(up(.12 * Math.sin((age - RISE) * .5)));
        return top.lerp(spot.add(up(.3)), in(span(age, HANG, LAND)));
    }
    /** 11 slots. A star with five points; the face is what one looks at to see it as one. */
    private static void star(Canvas c, int slot, Look points, Look heart, V at, V face, double size, double spin) {
        if (size < .05) return;
        V first = orient(V.UP, face).rotate(V.UP), front = orient(V.UP, face).rotate(V.FORWARD);
        for (int i = 0; i < 5; i++) {
            V way = VfxMath.rotate(first, front, spin + i * Math.PI * .4); Quat turn = orient(way, front);
            box(c, slot + i, points, at.add(way.mul(size * .3)), v(.34, .5, .2).mul(size), turn);
            box(c, slot + 5 + i, points, at.add(way.mul(size * .56)), v(.15, .6, .13).mul(size), turn);
        }
        box(c, slot + 10, heart, at, v(.42, .42, .28).mul(size), orient(first, front).mul(Quat.axis(V.FORWARD, spin)));
    }
    static Effect tossed(WeaponTheme theme, Anchor anchor) {
        return Clip.on(anchor, LAND + 6, 2, (age, closing, c) -> {
            double rise = span(age, 0, RISE), dive = span(age, HANG, LAND), size = (.35 + .4 * out(rise) + .25 * dive) * (1 - closing);
            star(c, 0, PALE, block(theme), V.ZERO, v(0, 0, -1), size, age * (dive > 0 ? .55 : .12));
            if (dive > 0) c.beam(11, CLEAR, V.ZERO, up(.4 + 1.6 * dive), .2 * (1 - closing));
            else if (age > RISE) ring(c, 12, CLEAR, V.ZERO, V.FORWARD, .62 + .14 * Math.sin(age * .5), 8, .04 * (1 - closing) + .005, -age * .06);
            if (age % 2 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), scatter(c.seed(), age).mul(.35));
            if (age == 0) { sound(c, Layer.BODY, "entity.item.pickup", V.ZERO, .7, .9); sound(c, Layer.BODY, "block.amethyst_block.chime", V.ZERO, 1, 1.2); }
            if (age == RISE) sound(c, Layer.BODY, "block.note_block.chime", V.ZERO, .7, 1.8);
            if (age == HANG) sound(c, Layer.BODY, "block.amethyst_block.resonate", V.ZERO, .7, 1.7);
        });
    }
    static Effect landingMark(WeaponTheme theme, Anchor anchor, double radius) {
        return Clip.on(anchor, LAND + 6, 2, (age, closing, c) -> {
            double t = span(age, 0, LAND), open = out(span(age, 0, 8)) * (1 - closing);
            ring(c, 0, CLEAR, up(.07), V.UP, radius * open + .01, 12, .06, age * .02);
            mark(c, 12, theme.accent(0x50), up(.05), .5 + radius * 1.3 * t * open, age * .06); mark(c, 13, theme.accent(0x50), up(.06), .5 + radius * 1.3 * t * open, .78 + age * .06);
        });
    }
    static Effect landed(WeaponTheme theme, double radius) {
        return Clip.of(30, (age, c) -> {
            double gone = 1 - in(span(age, 18, 30)), sink = .25 * span(age, 18, 30);
            star(c, 0, PALE, block(theme), v(0, .42 - sink, 0), v(.3, .35, -1), .95 * pop(span(age, 0, 4)) * gone, .35 + .1 * Math.sin(age * .8) * (1 - span(age, 0, 12)));
            shock(c, 11, CLEAR, V.ZERO, radius, 12, span(age, 0, 9)); debris(c, 23, DUST, 7, up(.1), .16, .42, age, .26 * gone);
            for (int i = 0; i < 6; i++) { double t = span(age, 0, 10 + i % 3 * 2); V way = VfxMath.polar(1, i * 1.047 + .5, 0); if (t < 1) spike(c, 30 + i * 3, i % 2 == 0 ? GLOW : PALE, way.mul(radius * .8 * out(t) * .5).add(up(.15)), way.add(up(.45)), radius * .5 * swell(.2 + .8 * t), .16); }
            if (age > 0) return;
            burst(c, Layer.IMPACT, ParticleKind.WAX_ON, up(.5), 14, .5); wave(c, Layer.IMPACT, ParticleKind.POOF, up(.15), 10, .12);
            sound(c, Layer.IMPACT, "block.amethyst_cluster.break", V.ZERO, 1, .8); sound(c, Layer.IMPACT, "entity.generic.explode", V.ZERO, .4, 1.7); sound(c, Layer.IMPACT, "block.note_block.bell", V.ZERO, .8, 1);
        });
    }
    /** At the holder's feet: the star drops before the sword, which comes round like a bat. The start is seen from the feet, in the world. */
    static Effect bat(WeaponTheme theme, V start) {
        Blade blade = new Blade(block(theme), STEEL, HANDLE, HANDLE);
        return Clip.of(15, (age, c) -> {
            V from = c.local(c.origin().add(start)); double t = span(age, 0, BAT);
            // The blade waits behind the right shoulder, is level at the moment of contact and stops on the left.
            double angle = age <= BAT ? -2.2 + 2.2 * in(t) : 1.7 * out(span(age, BAT, BAT + 5)), gone = 1 - in(span(age, 10, 15)); V way = VfxMath.polar(1, angle, 0);
            sword(c, 0, blade, v(-.15, BALL.y() - .05, 0).add(way.mul(.75)), way, V.UP, 1.7 * gone);
            if (age > 2) crescent(c, 5, CLEAR, v(-.15, BALL.y() - .05, 0), V.UP, VfxMath.polar(1, angle - .55, 0), 1.95, 65, 6, .5 * gone);
            if (age < BAT - 1) star(c, 11, PALE, block(theme), from.lerp(BALL, smooth(t)), v(0, 0, -1), .6, age * .6);
            if (age >= BAT) for (int i = 0; i < 7; i++) { double far = out(span(age, BAT, BAT + 5)), thin = 1 - span(age, BAT, BAT + 7); V out = VfxMath.rotate(LEFT, V.FORWARD, i * .9 + .3).add(v(0, 0, .5)).unit(); column(c, 22 + i, i % 2 == 0 ? WHITE : GLOW, BALL.add(out.mul(.25 + .7 * far)), out, .6 * thin, .09 * thin + .005, 0); }
            if (age == 1) sound(c, Layer.BODY, "entity.player.attack.sweep", V.ZERO, .7, .7);
            if (age == BAT) { sound(c, Layer.IMPACT, "block.bamboo_wood.break", BALL, 1, .8); sound(c, Layer.IMPACT, "block.note_block.bell", BALL, 1, 1.6); sound(c, Layer.IMPACT, "entity.firework_rocket.launch", BALL, .7, 1.4); burst(c, Layer.IMPACT, ParticleKind.CRIT, BALL, 12, .4); }
        });
    }
    static Effect ball(WeaponTheme theme, Anchor anchor) {
        return Clip.on(anchor, 40, 2, (age, closing, c) -> {
            double left = 1 - closing, tail = Math.min(3.2, .5 + age * .7);
            star(c, 0, PALE, block(theme), V.ZERO, V.FORWARD, .8 * left, age * .9);
            for (int i = 0; i < 3; i++) { V side = VfxMath.rotate(v(.2, 0, 0), V.FORWARD, i * 2.094 + age * .5); c.beam(11 + i, i == 0 ? GLOW : CLEAR, side, side.mul(.3).add(v(0, 0, -tail * (1 - i * .2))), (.2 - i * .03) * left + .005); }
            c.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), v(0, 0, -.6)); c.point(Layer.BODY, Paint.of(ParticleKind.FIREWORK), v(0, 0, -1.2));
        });
    }
    /** The ball bursts into four small stars, like a firework. */
    static Effect homeRun(WeaponTheme theme, double radius) {
        return Clip.large(26, (age, c) -> {
            double t = out(span(age, 0, 9)), gone = 1 - in(span(age, 10, 26));
            for (int i = 0; i < 4; i++) { V way = VfxMath.rotate(v(0, 1, -.15), V.FORWARD, .78 + i * 1.57); star(c, i * 11, i % 2 == 0 ? PALE : GLOW, block(theme), way.mul(radius * .8 * t).sub(up(.9 * in(span(age, 8, 26)))), v(0, 0, -1), .62 * gone, age * .25 + i); }
            double flash = 1 - span(age, 0, 6); cube(c, 44, WHITE, V.ZERO, .65 * flash, Quat.axis(v(1, 1, 0), age)); cube(c, 45, CLEAR, V.ZERO, .95 * flash, Quat.axis(v(0, 1, 1), age));
            ring(c, 46, CLEAR, V.ZERO, V.FORWARD, .3 + (radius - .3) * t, 12, .14 * (1 - span(age, 2, 12)) + .005, age * .05);
            if (age > 0) return;
            burst(c, Layer.IMPACT, ParticleKind.FIREWORK, V.ZERO, 26, .3); burst(c, Layer.IMPACT, ParticleKind.WAX_ON, V.ZERO, 12, .6);
            sound(c, Layer.IMPACT, "entity.firework_rocket.large_blast", V.ZERO, 1, 1.2); sound(c, Layer.IMPACT, "entity.firework_rocket.twinkle", V.ZERO, .8, 1.3); sound(c, Layer.IMPACT, "block.amethyst_cluster.break", V.ZERO, 1, .7);
        });
    }

    // ---- axe

    static final int CUT = 8, FLY = 8, LIGHT = 5, MEET = 15, CHOP = 80;
    /** How far a half is on its way out, and on its way home by the age of the effect. */
    static double flung(double t) { return out(t); }
    static double homeward(double age) { return in(span(age, LIGHT, MEET)); }

    /** 3 slots. Half a log around a point: bark outside, pale wood on the side it was split on. */
    private static void half(Canvas c, int slot, Look bark, Look wood, V at, V axis, V split, double size) {
        if (size < .05) return;
        V way = axis.unit(), face = split.sub(way.mul(split.dot(way))).unit(); Quat turn = orient(way, face);
        box(c, slot, bark, at.sub(face.mul(.1 * size)), v(.62, 1.1, .3).mul(size), turn); box(c, slot + 1, bark, at.sub(face.mul(.22 * size)), v(.36, 1.09, .3).mul(size), turn);
        box(c, slot + 2, wood, at.add(face.mul(.06 * size)), v(.54, 1.04, .06).mul(size), turn);
    }
    /** At the chopping block, facing away from the holder. The halves lie there until the anchor ends. */
    static Effect splitLog(WeaponTheme theme, Anchor anchor, V leftEnd, V rightEnd, double range, int lie) {
        Look bark = block(theme);
        return Clip.on(anchor, CUT + FLY + lie + 6, 6, (age, closing, c) -> {
            double left = 1 - closing, come = pop(span(age, 0, 5)) * left, floor = .45; V[] ends = {c.local(c.origin().add(leftEnd)), c.local(c.origin().add(rightEnd))};
            disc(c, 0, HANDLE, up(floor / 2 * come), V.UP, .48 * come, floor, 0);
            for (int i = 0; i < 2; i++) {
                int side = i == 0 ? 1 : -1; double t = span(age, CUT, CUT + FLY);
                V at = v(.09 * side, floor + .47 * come, 0).lerp(ends[i].add(up(.24)), flung(t)).add(up(1.1 * swell(t))), out = v(side, 0, .2);
                V axis = t <= 0 ? V.UP : t >= 1 ? v(.35, 0, side) : VfxMath.rotate(V.UP, V.FORWARD, -side * (Math.PI * 2.5) * out(t));
                half(c, 4 + i * 3, bark, INSIDE, at, axis, t >= 1 ? V.UP : v(-side, 0, 0), .85 * come);
                if (t >= 1 && age % 10 == i * 5) c.point(Layer.DECORATION, Paint.moving(ParticleKind.SMOKE, V.UP, .04), ends[i].add(up(.5)));
            }
            // The axe turns around the holder's shoulders and stops dead in the block.
            double swing = age <= CUT ? -1.9 + 1.9 * in(span(age, 3, CUT)) : 0, axe = out(span(age, 0, 3)) * (1 - in(span(age, CUT + 6, CUT + 11)));
            if (axe > .02) {
                V pivot = v(0, 1.35, -2.1), way = v(0, Math.sin(-.32 - swing), Math.cos(-.32 - swing)), head = pivot.add(way.mul(2.15)), down = v(0, -way.z(), way.y());
                if (age >= 3) column(c, 10, HANDLE, pivot.add(way.mul(.9)), way, 1.4 * axe, .1, 0);
                box(c, 11, STONE, head.add(down.mul(.12)), v(.2, .42, .5).mul(axe), orient(way, down)); box(c, 12, STEEL, head.add(down.mul(.42)), v(.1, .56, .22).mul(axe), orient(way, down));
            }
            double since = age - CUT; if (since >= 0 && since < 14) debris(c, 13, INSIDE, 8, up(.6), .14, .35, since, .16 * (1 - span(since, 8, 14)));
            if (since >= 0 && since < 6) for (int i = 0; i < 2; i++) crescent(c, 21 + i * 5, WHITE, up(.6), up(1), v(i == 0 ? 1 : -1, 0, 0), .5 + 1.6 * out(since / 6), 70, 5, .22 * (1 - since / 6));
            front(c, 31, INSIDE, v(0, 0, -2.4), range, CHOP, span(age, CUT - 1, CUT + 8));
            if (age == 0) sound(c, Layer.BODY, "block.wood.place", V.ZERO, 1, .8);
            if (age == 4) sound(c, Layer.BODY, "entity.player.attack.sweep", up(1), .7, .6);
            if (age == CUT) { sound(c, Layer.IMPACT, "item.axe.strip", V.ZERO, 1, .7); sound(c, Layer.IMPACT, "block.wood.break", V.ZERO, 1, .7); sound(c, Layer.IMPACT, "entity.zombie.break_wooden_door", V.ZERO, .3, 1.6); for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, theme.block()), up(.7).add(scatter(c.seed(), i).mul(.4))); }
            if (age == CUT + FLY) for (V end : ends) sound(c, Layer.BODY, "block.wood.fall", end, 1, .8);
        });
    }
    /** The halves catch fire where they lie, race home and meet above the block. */
    static Effect stoke(WeaponTheme theme, V leftEnd, V rightEnd, double radius) {
        Look bark = block(theme);
        return Clip.of(MEET + 26, (age, c) -> {
            V[] ends = {c.local(c.origin().add(leftEnd)), c.local(c.origin().add(rightEnd))}; double lit = out(span(age, 0, LIGHT)), t = homeward(age), gone = 1 - in(span(age, MEET + 14, MEET + 26));
            disc(c, 0, HANDLE, up(.22 * gone), V.UP, .48 * gone, .45, 0);
            if (age < MEET) for (int i = 0; i < 2; i++) {
                int side = i == 0 ? 1 : -1; V at = ends[i].add(up(.24)).lerp(v(.3 * side, .9, 0), t).add(up(.55 * lit * (1 - t))), home = up(.9).sub(ends[i]);
                half(c, 4 + i * 4, t > .02 ? COAL : bark, GLOW, at, VfxMath.rotate(v(.35, 0, side), V.UP, age * 1.1 * t), V.UP, .85);
                for (int k = 0; k < 4; k++) { double high = (.55 + .3 * noise(c.seed() + age / 2, k + i * 9)) * lit; spike(c, 12 + (i * 4 + k) * 3, k % 2 == 0 ? FLAME : GLOW, at.add(v((k - 1.5) * .2, .05, (k % 2 - .5) * .3)), V.UP.sub(home.unit().mul(1.6 * t)), high * (1 + t), .24); }
                c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, V.UP, .05), at.add(scatter(c.seed(), age * 2 + i).mul(.4)));
            }
            else {
                double since = age - MEET;
                for (int i = 0; i < 6; i++) { double high = (i == 0 ? 2.3 : 1.3 + .5 * noise(c.seed(), i)) * swell(.18 + .82 * span(since, 0, 13)); V foot = i == 0 ? up(.4) : VfxMath.polar(.55, i * 1.257, .2); spike(c, 12 + i * 3, i % 3 == 0 ? GLOW : i % 3 == 1 ? FLAME : COAL, foot, V.UP.add(VfxMath.polar(i == 0 ? 0 : .3, i * 1.257, 0)), high, .6); }
                shock(c, 30, FLAME, V.ZERO, radius, 12, span(since, 0, 10)); debris(c, 4, COAL, 7, up(.8), .22, .5, since, .3 * gone);
            }
            if (age == 0) for (V end : ends) sound(c, Layer.BODY, "item.firecharge.use", end, .8, 1.1);
            if (age == LIGHT) sound(c, Layer.BODY, "entity.blaze.shoot", up(1), .5, .8);
            if (age == MEET) { sound(c, Layer.IMPACT, "entity.generic.explode", up(1), .8, 1.1); sound(c, Layer.IMPACT, "block.wood.break", up(1), 1, .5); sound(c, Layer.BODY, "block.campfire.crackle", up(1), 1, 1); burst(c, Layer.IMPACT, ParticleKind.FLAME, up(1), 24, .22); burst(c, Layer.IMPACT, ParticleKind.LAVA, up(1), 6, 0); }
        });
    }
}
