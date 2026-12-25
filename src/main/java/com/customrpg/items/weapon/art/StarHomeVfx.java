package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.items.weapon.art.StarVfx.front;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of the village greatsword, which is a door, and of the village scythe look like. All of it is seen from the holder's feet. */
final class StarHomeVfx {
    private StarHomeVfx() {}
    private static final Look DARK = Look.block("spruce_planks"), PLATE = Look.block("birch_planks"), STEEL = Look.block("iron_block"), LEATHER = Look.block("brown_terracotta"),
            CRUST = Look.block("yellow_terracotta"), CRUMB = Look.block("smooth_sandstone"), HANDLE = Look.block("stripped_spruce_log"), CLEAR = Look.block("white_stained_glass");
    private static final V HOLDER = v(0, 0, -1);
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }

    // ---- the stable door

    static final int SHUT = 4, KICK = 4, DOORWAY = 80;
    private static final double FAR = 2.05, WIDE = 2.05, HIGH = 1.05;
    /** 15 slots. Five boards on two battens and a brace, with a sign on both sides. Every knock it took has broken a board. */
    private static void leaf(Canvas c, int slot, WeaponTheme theme, V foot, V upward, V face, int knocks, String near, String far) {
        V up = upward.unit(), side = up.cross(face).unit(); Quat turn = orient(up, face);
        for (int i = 0; i < 5; i++) {
            boolean broken = i == 3 && knocks > 0 || i == 1 && knocks > 1 || i == 2 && knocks > 2; double high = (broken ? .62 : 1 - .03 * (i % 2)) * HIGH;
            box(c, slot + i, block(theme), foot.add(side.mul((i - 2) * WIDE / 5)).add(up.mul(high / 2)), v(WIDE / 5 - .03, high, .1), broken ? turn.mul(Quat.axis(V.FORWARD, .06 * (i - 1.6))) : turn);
        }
        for (int i = 0; i < 2; i++) box(c, slot + 5 + i, DARK, foot.add(up.mul(HIGH * (.17 + .62 * i))), v(WIDE * .98, .15, .17), turn);
        box(c, slot + 7, DARK, foot.add(up.mul(HIGH * .48)), v(1.75, .13, .15), turn.mul(Quat.axis(V.FORWARD, .33)));
        cube(c, slot + 8, STEEL, foot.add(side.mul(-WIDE * .42)).add(up.mul(HIGH * .55)).add(face.mul(.12)), .13, turn);
        for (int i = 0; i < 2; i++) {
            V out = face.mul(i == 0 ? 1 : -1), at = foot.add(up.mul(HIGH * .52)).add(out.mul(.11));
            box(c, slot + 9 + i, PLATE, at, v(1.18, .33, .03), turn); c.model(slot + 11 + i, Look.glyph(i == 0 ? near : far, 0xFF2E1B0C), at.add(out.mul(.03)), v(.27, .27, .27), orient(up, out));
        }
        for (int i = 0; i < 2; i++) box(c, slot + 13 + i, STEEL, foot.add(side.mul(WIDE * .4)).add(up.mul(HIGH * (.17 + .62 * i))).add(face.mul(.1)), v(.34, .07, .03), turn);
    }
    private static void posts(Canvas c, int slot, double size) {
        for (int i = 0; i < 2; i++) box(c, slot + i, HANDLE, v((i == 0 ? 1 : -1) * (WIDE / 2 + .1), (HIGH + .1) / 2 * size, FAR), v(.16, (HIGH + .1) * size, .16), Quat.IDENTITY);
    }
    /** Goes where the holder goes. A knock shakes it; when its time is over it swings open by itself. */
    static Effect door(WeaponTheme theme, Anchor anchor, double range, int most, int lasting) {
        int[] seen = {0, -99}; boolean[] kicked = {false};
        return Clip.on(anchor, lasting + 9, 7, (age, closing, c) -> {
            kicked[0] |= closing > 0 && age < lasting - 1; if (kicked[0]) return;
            if (anchor.phase > seen[0]) { seen[0] = anchor.phase; seen[1] = age; }
            double shake = Math.max(0, 1 - (age - seen[1]) / 7.0), fall = .9 * (1 - in(span(age, 0, SHUT))), swing = 1.9 * smooth(closing), jolt = age >= SHUT ? .08 * swell(span(age, SHUT, SHUT + 5)) : 0;
            V hinge = v(WIDE / 2, 0, FAR), away = VfxMath.rotate(v(-WIDE / 2, 0, 0), V.UP, swing), face = VfxMath.rotate(HOLDER, V.UP, swing);
            V tilt = V.UP.add(v(.1 * shake * Math.sin(age * 2.2), 0, -.28 * shake * Math.cos(age * 1.4))); double size = 1 - in(Math.max(0, closing * 2 - 1));
            if (size > .3) leaf(c, 0, theme, hinge.add(away).add(up(fall + jolt)), tilt, face, seen[0], "先別進來", "裡面沒人"); posts(c, 15, Math.min(out(span(age, 0, 3)), size));
            if (age >= SHUT && age < SHUT + 7) for (int i = 0; i < 6; i++) { double t = (age - SHUT) / 7.0; cube(c, 17 + i, Look.block("light_gray_stained_glass"), v((i - 2.5) * .48 * (1 + .4 * t), .12 + .3 * t, FAR + .25 + .5 * t), .4 * (1 - t), Quat.axis(v(1, i, 0), i + t)); }
            front(c, 28, CLEAR, V.ZERO, range, DOORWAY, span(age, SHUT - 1, SHUT + 7));
            if (seen[0] > 0 && age - seen[1] < 12) debris(c, 23, block(theme), 5, v(0, .9, FAR + .1), .1, .3, age - seen[1], .17 * (1 - (age - seen[1]) / 14.0));
            if (age == 0) sound(c, Layer.BODY, "block.wooden_door.open", v(0, 1, FAR), .7, .8);
            if (age == SHUT) { sound(c, Layer.IMPACT, "block.wooden_door.close", v(0, 1, FAR), 1, .6); sound(c, Layer.IMPACT, "entity.zombie.attack_wooden_door", v(0, 1, FAR), .5, .7); wave(c, Layer.IMPACT, ParticleKind.DUST_PLUME, v(0, .1, FAR), 10, .08); }
            if (age == seen[1]) { sound(c, Layer.IMPACT, "entity.zombie.attack_wooden_door", v(0, 1, FAR), .9, .9 + .15 * seen[0]); if (seen[0] == most) sound(c, Layer.IMPACT, "entity.zombie.break_wooden_door", v(0, 1, FAR), .6, 1.1); burst(c, Layer.IMPACT, ParticleKind.CRIT, v(0, 1, FAR + .2), 8, .3); }
            if (age == lasting) sound(c, Layer.BODY, "block.wooden_door.open", v(0, 1, FAR), .8, .55);
        });
    }
    /** A boot, and the door flies off its hinges and ends as a doormat. */
    static Effect kick(WeaponTheme theme, int knocks, double range) {
        return Clip.of(36, (age, c) -> {
            double go = out(span(age, KICK, KICK + 7)), lean = Math.PI / 2 * smooth(span(age, KICK, KICK + 7)), gone = 1 - in(span(age, 28, 36)), pull = .14 * swell(span(age, 0, KICK));
            V foot = v(0, .12 + .55 * swell(go) , FAR - pull + (range - HIGH - FAR + .1) * go), upward = v(0, Math.cos(lean), Math.sin(lean)), face = v(0, Math.sin(lean), -Math.cos(lean));
            if (gone > .3) leaf(c, 0, theme, foot.sub(up(.3 * (1 - gone))), upward, face, knocks, age < KICK ? "先別進來" : "歡迎光臨", "裡面沒人");
            posts(c, 15, 1 - in(span(age, 12, 20)));
            double leg = age <= KICK ? in(span(age, 0, KICK)) : 1 - smooth(span(age, KICK + 2, KICK + 9));
            if (leg > .02) {
                V sole = v(-.3, .55 + .15 * leg, .5 + (FAR - .75) * leg), toe = v(0, .95, .3).unit();
                box(c, 17, LEATHER, sole.add(toe.mul(.12)), v(.24, .5, .2), orient(toe, HOLDER)); box(c, 18, DARK, sole.add(toe.mul(.12)).add(v(0, -.02, .12)), v(.27, .54, .07), orient(toe, HOLDER));
                column(c, 19, LEATHER, sole.sub(toe.mul(.05)), v(0, -.28, -1), .5, .21, 0);
            }
            if (age >= KICK && age < KICK + 8) for (int i = 0; i < 6; i++) { double t = (age - KICK) / 8.0, x = (i - 2.5) * .42; c.beam(20 + i, CLEAR, v(x, .35 + .2 * (i % 3), FAR + .2 + 1.2 * go), v(x * 1.15, .35 + .2 * (i % 3), FAR + .5 + (range - FAR) * go), .07 * (1 - t) + .005); }
            debris(c, 26, block(theme), 5 + knocks, v(0, .7, FAR), .16, .34, age - KICK < 0 ? 99 : age - KICK, .18 * (1 - span(age, 14, 22)));
            front(c, 34, CLEAR, V.ZERO, range, DOORWAY, span(age, KICK - 1, KICK + 9));
            if (age == 1) sound(c, Layer.BODY, "entity.player.attack.sweep", v(0, .6, .8), .6, .7);
            if (age == KICK) { sound(c, Layer.IMPACT, "entity.zombie.break_wooden_door", v(0, .8, FAR), .8, 1 - .08 * knocks); sound(c, Layer.IMPACT, "entity.player.attack.knockback", v(0, .8, FAR), 1, .7); sound(c, Layer.IMPACT, "block.note_block.bell", v(0, 1, FAR), 1, 1.26); burst(c, Layer.IMPACT, ParticleKind.POOF, v(0, .7, FAR), 12, .25); }
            if (age == KICK + 6) { sound(c, Layer.BODY, "block.note_block.bell", v(0, 1, FAR), 1, 1); sound(c, Layer.BODY, "block.wood.fall", v(0, .1, range - .8), 1, .6); wave(c, Layer.IMPACT, ParticleKind.DUST_PLUME, v(0, .1, range - .8), 12, .1); }
        });
    }

    // ---- wheat and bread

    static final int GROW = 8, MOW = 6, BAKED = 9, BONK = 18, CLUB = 70;
    static final List<V> SHEAVES = List.of(VfxMath.polar(2.3, -1.05, 0), VfxMath.polar(2.5, 0, 0), VfxMath.polar(2.3, 1.05, 0));
    private static final int[] ROW = {5, 6, 8};
    /** How far the scythe has come at an age of the effect: from the right of the holder, a quarter turn below zero, to the left. */
    static double mown(double age) { return Math.PI * 1.06 * (smooth(span(age, GROW, GROW + MOW)) - .5); }
    /** 3 slots. */
    private static void sheaf(Canvas c, int slot, WeaponTheme theme, V foot, double size, Quat turn) {
        box(c, slot, block(theme), foot.add(turn.rotate(up(.3 * size))), v(.36, .6, .36).mul(size), turn); box(c, slot + 1, LEATHER, foot.add(turn.rotate(up(.42 * size))), v(.4, .09, .4).mul(size), turn);
        cube(c, slot + 2, Look.block("wheat[age=7]"), foot.add(turn.rotate(up(.95 * size))), .85 * size, turn);
    }
    /** The field stays where it was mown until the anchor ends. */
    static Effect harvest(WeaponTheme theme, Anchor anchor, double radius, int lie) {
        int cut = GROW + MOW;
        return Clip.on(anchor, cut + 2 + lie + 6, 6, (age, closing, c) -> {
            double angle = mown(age); int slot = 0;
            for (int row = 0; row < ROW.length; row++) for (int i = 0; i < ROW[row]; i++, slot++) {
                double at = Math.PI * .92 * ((i + .5) / ROW[row] - .5), far = radius * (.44 + .25 * row), tall = pop(span(age, row, row + 6)) * (.7 + .3 * noise(c.seed(), slot));
                double since = GROW + MOW * (at / Math.PI + .5), t = span(age, since, since + 6); if (t >= 1 || tall < .05) continue;
                V foot = VfxMath.polar(far, at, 0), sheaf = SHEAVES.get(at < -.5 ? 0 : at < .5 ? 1 : 2); int ripe = Math.min(7, 2 + age);
                cube(c, slot, Look.block("wheat[age=" + ripe + "]"), foot.lerp(sheaf, in(t)).add(up(.5 * tall + .5 * swell(t))), tall * (1 - .5 * t), Quat.axis(VfxMath.polar(1, at, 0), -1.3 * t).mul(Quat.axis(V.UP, noise(c.seed(), slot + 60))));
            }
            double size = .75 * pop(span(age, cut, cut + 5)) * (1 - closing);
            for (int i = 0; i < 3; i++) if (size > .02) sheaf(c, 19 + i * 3, theme, SHEAVES.get(i), size, Quat.axis(V.UP, i * 1.1));
            double tool = out(span(age, GROW - 4, GROW)) * (1 - in(span(age, cut + 1, cut + 5)));
            if (tool > .02) {
                V way = VfxMath.polar(1, angle, 0), on = VfxMath.polar(1, angle + Math.PI / 2, 0), hand = v(0, .85, 0).add(way.mul(.7)), end = way.mul(radius * .62).add(up(.3));
                column(c, 28, HANDLE, hand, end.sub(hand), end.sub(hand).length(), .1, 0);
                for (int i = 0; i < 4; i++) { V a = end.add(on.mul(.36 * i * tool)).add(way.mul(.42 * Math.sin(i * .8))), b = end.add(on.mul(.36 * (i + 1) * tool)).add(way.mul(.42 * Math.sin((i + 1) * .8))); box(c, 29 + i, STEEL, a.lerp(b, .5), v(.3 - .06 * i, .05, a.sub(b).length() * 1.1), Quat.look(b.sub(a), V.UP)); }
                if (age > GROW) crescent(c, 33, CLEAR, up(.3), V.UP, VfxMath.polar(1, angle - .5, 0), radius * .92, 62, 7, .55);
            }
            if (age % 2 == 0 && age >= GROW && age <= cut) for (int i = 0; i < 6; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, theme.block()), VfxMath.polar(radius * (.4 + .1 * i), angle, .6));
            if (age == 0) { sound(c, Layer.BODY, "item.crop.plant", V.FORWARD, 1, .8); sound(c, Layer.BODY, "item.bone_meal.use", V.FORWARD, .8, 1); }
            if (age == GROW) { sound(c, Layer.IMPACT, "entity.player.attack.sweep", V.FORWARD, 1, .7); sound(c, Layer.IMPACT, "block.crop.break", V.FORWARD, 1, .8); }
            if (age == GROW + 3) sound(c, Layer.IMPACT, "block.growing_plant.crop", V.FORWARD, 1, 1); if (age == cut) sound(c, Layer.BODY, "block.composter.fill_success", V.FORWARD, .8, 1);
        });
    }
    /** 9 slots. A long loaf from its near end. */
    private static void loaf(Canvas c, int slot, V end, V way, V top, double length) {
        if (length < .05) return;
        V along = way.unit(); Quat turn = orient(along, top); double[] thick = {.09, .13, .145, .13, .08}; V above = turn.rotate(V.FORWARD);
        for (int i = 0; i < 5; i++) box(c, slot + i, CRUST, end.add(along.mul(length * (.1 + .2 * i))), v(thick[i] * length, length * .23, thick[i] * length * .85), turn);
        for (int i = 0; i < 4; i++) box(c, slot + 5 + i, CRUMB, end.add(along.mul(length * (.2 + .2 * i))).add(above.mul(.055 * length)), v(.12 * length, .035 * length, .03 * length), turn.mul(Quat.axis(V.FORWARD, .5)));
    }
    /** The sheaves fly together, a loaf comes out, and what is left of it is a club. */
    static Effect bread(WeaponTheme theme, Anchor anchor, List<V> from, double range) {
        V start = anchor.at(), oven = v(0, .85, 1.7), hand = v(-.6, .8, 1);
        return Clip.on(anchor, 34, 2, (age, closing, c) -> {
            double t = in(span(age, 0, BAKED));
            if (age < BAKED) for (int i = 0; i < 3; i++) sheaf(c, i * 3, theme, c.local(start.add(from.get(i))).lerp(oven, t).add(up(.7 * swell(t))), .75 - .3 * t, Quat.axis(v(.4, 1, 0), age * (.25 + .5 * t)));
            else {
                double lift = smooth(span(age, BAKED + 1, BONK - 3)), blow = in(span(age, BONK - 3, BONK)), size = (.9 * pop(span(age, BAKED - 1, BAKED + 3)) + (range - 1.9) * lift) * (1 - in(span(age, BONK + 7, BONK + 14)));
                double knock = age > BONK ? .16 * swell(span(age, BONK, BONK + 5)) : 0, pitch = 1.4 * lift - 1.5 * blow + knock; V way = v(-.35 * lift * (1 - blow), Math.sin(pitch), Math.cos(pitch)), level = v(1, 0, 0);
                V aim = level.lerp(way, lift).unit(), end = oven.sub(level.mul(.45)).lerp(hand, lift); loaf(c, 9, end, aim, V.UP.lerp(HOLDER, lift * (1 - blow)), size);
                if (blow > 0 && age <= BONK + 4) crescent(c, 18, CLEAR, hand, LEFT, v(0, Math.sin(pitch + .6), Math.cos(pitch + .6)), range - 1.1, 55, 6, .4 * (1 - span(age, BONK, BONK + 4)));
                if (age >= BONK) { debris(c, 24, CRUST, 8, v(0, .8, range - 1.2), .15, .32, age - BONK, .17 * (1 - span(age, BONK + 8, BONK + 14))); front(c, 32, CRUMB, V.ZERO, range, CLUB, span(age, BONK - 1, BONK + 9)); }
            }
            if (age >= BAKED && age < BAKED + 6) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .05), oven.add(v(jitter(c.seed(), age) * .4, .1, 0)));
            if (age == 0) sound(c, Layer.BODY, "block.composter.ready", oven, .8, 1);
            if (age == BAKED) { sound(c, Layer.IMPACT, "block.furnace.fire_crackle", oven, 1, 1.2); sound(c, Layer.IMPACT, "entity.generic.eat", oven, 1, .9); for (int i = 0; i < 5; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.HEART), v(jitter(c.seed(), i) * .9, 1 + .25 * i, 1.3)); }
            if (age == BAKED + 5) sound(c, Layer.BODY, "entity.player.burp", V.UP, .5, 1.1);
            if (age == BONK) { sound(c, Layer.IMPACT, "block.bamboo_wood.hit", v(0, 1, range - 1.2), 1, .5); sound(c, Layer.IMPACT, "entity.player.attack.knockback", v(0, 1, range - 1.2), .8, .8); sound(c, Layer.IMPACT, "block.note_block.xylophone", v(0, 1, range - 1.2), 1, .7); burst(c, Layer.IMPACT, ParticleKind.CRIT, v(0, .9, range - 1.2), 14, .35); }
        });
    }
}
