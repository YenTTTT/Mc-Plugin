package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the second presses of elite weapons look like. A goal is a way in the world from where the effect starts. */
final class EliteAgainVfx {
    private EliteAgainVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }

    /** From the old post to where the holder is now. */
    static Effect relief(WeaponTheme theme, V goal, int dash) {
        Look shade = Look.block("black_stained_glass");
        return Clip.of(dash + 16, (age, c) -> {
            V end = c.local(c.origin().add(goal)); double length = Math.max(.1, end.length() - 1.3), t = span(age, 0, dash), gone = 1 - in(span(age, dash + 2, dash + 12)); V way = end.length() < .1 ? V.FORWARD : end.unit();
            V feet = way.mul(length * t);
            V hand = armour(c, 0, BLACK, shade, feet.add(up(-.12)), way, 1.05 * gone, v(.7, .1, .5), age < dash ? .8 * Math.sin(age * 1.6) : 0);
            if (gone > .1) sword(c, 10, EliteVfx.SHIV, hand, v(.9, .15, .5), V.UP, 1 * gone);
            // Three streaks that it leaves in the air, and the long cut of the blade through all of them.
            for (int i = 0; i < 3; i++) { double tail = length * span(age, 2 + i, dash + 6 + i); V from = way.mul(tail), to = feet.sub(way.mul(.4)); if (to.sub(from).length() > .15 && tail < length * t) c.beam(15 + i, i == 1 ? BLACK : shade, from.add(up(.5 + i * .5)), to.add(up(.5 + i * .5)), .3 - .06 * i); }
            V cut = way.mul(length * .5).add(up(1.05)).add(leftOf(way).mul(.25)); double shown = out(span(age, 1, dash + 1)), thin = 1 - in(span(age, dash, dash + 9));
            box(c, 18, WHITE, cut.sub(way.mul(length * .5 * (1 - shown))), v(.07 * thin, .1 * thin, length * shown + .6), Quat.look(way));
            crescent(c, 19, block(theme), feet.add(up(1)).sub(way.mul(.9)), v(.2, 1, 0), way, 1.9, 150 * shown, 7, .4 * thin);
            for (int i = 0; i < 5; i++) { double open = swell(span(age, dash - 1, dash + 11)); box(c, 26 + i, i == 2 ? BLACK : shade, v((i - 2) * .3 * open, 1, -.35), v(.32 * open, 2.3 - Math.abs(i - 2) * .5, .08), Quat.axis(V.FORWARD, jitter(c.seed(), i) * .15)); }
            if (age == 0) { burst(c, Layer.BODY, ParticleKind.SMOKE, up(1), 12, .08); c.sound(Layer.BODY, "entity.illusioner.cast_spell", .7f, 1.6f); c.sound(Layer.BODY, "entity.player.attack.sweep", 1, .7f); }
            if (age == dash) { burst(c, Layer.IMPACT, ParticleKind.SMOKE, end.add(up(1)), 12, .06); sound(c, Layer.IMPACT, "item.trident.hit", end, .7, 1.7); c.sound(Layer.IMPACT, "entity.illusioner.mirror_move", .8f, .9f); c.sound(Layer.BODY, "block.note_block.hat", .8f, .8f); }
        });
    }
    /** Around the middle of the honey. The arm reaches in from the far side, and the paw lands no nearer to the holder than the clear line behind the middle. */
    static Effect bearPaw(WeaponTheme theme, double radius, int down, double clear) {
        Look fur = Look.block("brown_wool"), dark = Look.block("brown_terracotta"), claw = Look.block("polished_blackstone"), honey = block(theme), gold = Look.block("orange_stained_glass"); double near = Math.max(-.2 * radius, 1.25 * radius - clear);
        return Clip.of(down + 22, (age, c) -> {
            double fall = in(span(age, 1, down)), rake = out(span(age, down + 1, down + 12)), leave = in(span(age, down + 10, down + 22)), size = radius * .95 * (1 - .6 * leave);
            V at = v(0, 5.5 * (1 - fall) + .35 + 3.5 * leave, 2.4 * radius * (1 - fall) + near + (radius * 1.2 + .5) * rake + 1.2 * leave); double tilt = -.9 * (1 - fall) + .12 + .5 * leave;
            Quat turn = Quat.axis(LEFT, tilt); V back = turn.rotate(V.FORWARD), top = turn.rotate(V.UP);
            box(c, 0, fur, at.add(top.mul(size * .12)), v(1.25, .5, 1.05).mul(size), turn); box(c, 1, dark, at.add(top.mul(size * .32)).add(back.mul(size * .15)), v(1, .3, .85).mul(size), turn);
            for (int i = 0; i < 4; i++) {
                double x = (i - 1.5) * .34; V toe = at.add(v(x * size, 0, 0)).sub(back.mul(size * (.62 - .06 * Math.abs(i - 1.5)))).add(top.mul(size * .05));
                box(c, 2 + i, fur, toe, v(.32, .4, .42).mul(size), turn); V tip = toe.sub(back.mul(size * .2));
                spike(c, 6 + i * 3, claw, tip, back.mul(-1).sub(top.mul(.55)), size * .46, size * .15);
            }
            V wrist = at.add(back.mul(size * .4)).add(top.mul(size * .2)), elbow = wrist.add(v(0, size * 1.1, size * 1.5)); double thick = size * .8;
            c.beam(18, fur, wrist, elbow, thick); c.beam(19, dark, elbow.lerp(wrist, .15), elbow.add(v(0, size * 1.7, size * .7)), thick * 1.12);
            if (age >= down) for (int i = 0; i < 5; i++) { V lump = at.add(v((i - 2) * .36 * size, -.05, -.75 * size - .15 * (i % 2))); cube(c, 20 + i, honey, lump, (.55 - .08 * (i % 2)) * size * (1 - leave), Quat.axis(scatter(c.seed(), i), age * .15)); V foot = v((i - 2) * .4 * radius, .05, at.z() - radius * .9 * (1 + rake)); if (rake < 1) thread(c, 25 + i * 3, gold, lump, foot, 3, .3, .13 * (1 - rake) + .01); }
            if (age < down) warn(c, 40, 0x50201008, radius * (.5 + .5 * fall), 0);
            if (age == 0) c.sound(Layer.BODY, "entity.polar_bear.warning", .9f, .7f);
            if (age == down) { crumbs(c, "honey_block", up(.2), radius, 18); burst(c, Layer.IMPACT, ParticleKind.WAX_ON, up(.5), 14, .4); wave(c, Layer.IMPACT, ParticleKind.CLOUD, up(.2), 14, .2); c.sound(Layer.IMPACT, "item.mace.smash_ground", .9f, .7f); c.sound(Layer.IMPACT, "block.honey_block.break", 1, .5f); }
            if (age == down + 8) c.sound(Layer.BODY, "entity.generic.eat", .9f, .6f);
        });
    }
    /** Follows the flag, which turns to its holder. */
    static Effect pulledFlag(WeaponTheme theme, Anchor flag, int free, int fly) {
        Look cloth = block(theme), wood = Look.block("stripped_spruce_log"), gold = Look.block("gold_block");
        return Clip.on(flag, free + fly + 5, 5, (age, closing, c) -> {
            double lift = out(span(age, 0, free)), tilt = smooth(span(age, free - 2, free + 2)), size = 1 - in(closing); if (size < .05) return;
            // It leaves the ground upright, then lies down in the air with its tip ahead.
            V way = v(0, 1 - tilt * .97, tilt).unit(), tail = v(0, .1 + .9 * lift - .1 * tilt, -2.1 * tilt - 2.1 * smooth(span(age, free - 1, free + fly * .6))), tip = tail.add(way.mul(3.3 * size));
            column(c, 0, wood, tail, way, 3.3 * size, .11, 0); spike(c, 1, gold, tip, way, .75 * size, .24); cube(c, 4, gold, tip, .24 * size, Quat.axis(v(1, 1, 0), .78));
            V from = tip.sub(way.mul(.35)), droop = v(1 - tilt, 0, -tilt * .2).add(up(-.02)).unit();
            for (int i = 0; i < 6; i++) {
                V along = droop.mul(1 - tilt).add(way.mul(-tilt)).add(v(.55 * Math.sin(age * .9 - i * .9) * (.3 + i * .15), .12 * Math.cos(age * .7 - i), 0)).unit(), to = from.add(along.mul(.46 * size)); V across = way.mul(1 - tilt).add(up(tilt));
                box(c, 5 + i, cloth, from.lerp(to, .5).sub(across.mul(.35 * (1 - tilt))), v(.5, (1.15 - .09 * i) * size, .06), orient(across, along.cross(across))); from = to;
            }
            for (int i = 0; i < 3; i++) if (tilt > .5) box(c, 11 + i, Look.block("yellow_concrete"), tail.add(v(.25 * (i - 1), .15 * jitter(c.seed(), i), -.6 - .5 * i)), v(.03, .03, 1.4 * size), Quat.IDENTITY);
            if (age > free && age % 2 == 0) c.point(Layer.BODY, Paint.dust(theme.accent(), 1.1f), tail);
            if (age == 0) { crumbs(c, "stone", V.ZERO, .8, 14); burst(c, Layer.BODY, ParticleKind.DUST_PLUME, up(.2), 8, .15); c.sound(Layer.BODY, "block.rooted_dirt.break", 1, .6f); c.sound(Layer.BODY, "item.armor.equip_leather", 1, .6f); }
            if (age == free) c.sound(Layer.IMPACT, "item.trident.throw", 1, .7f);
            if (age == free + fly) { c.sound(Layer.IMPACT, "item.armor.equip_leather", 1, 1.2f); c.sound(Layer.IMPACT, "block.wood.hit", 1, .8f); }
        });
    }
    /** On the target. A tight one hangs by a thread that comes from nowhere. */
    static Effect cocoon(WeaponTheme theme, Anchor target, double width, double height, int tight, int until) {
        Look silk = Look.block("white_wool"), web = block(theme), mist = Look.block("light_gray_stained_glass");
        return Clip.on(target, until + 8, 8, (age, closing, c) -> {
            double wound = span(age, 0, tight), half = Math.max(.42, width * .72), squeeze = 1 - .14 * swell(span(age, tight - 1, tight + 5)) + .04 * Math.sin(age * .9) * wound; int bands = 22;
            // One strip that runs around and upward. When it lets go, every piece flies off by itself.
            for (int i = 0; i < bands; i++) {
                if (i > wound * bands) break;
                double h = (i + .5) / bands * .84, a = i * 1.15, wide = half * squeeze * (.45 + .75 * Math.sin(Math.PI * Math.min(1, h * .85 + .12))); V out = VfxMath.polar(1, a, 0), at = out.mul(wide + 1.6 * closing).add(up(height * 1.02 * h + .4 * closing * jitter(c.seed(), i)));
                box(c, i, i % 5 == 3 ? mist : silk, at, v(wide * 1.5, height * (.1 - .045 * span(age, tight + 4, tight + 12)), .05).mul(1 - closing), orient(V.UP.add(leftOf(out).mul(.22)), out));
            }
            double hang = out(span(age, tight - 2, tight + 3)) * (1 - closing); V top = up(height * 1.05);
            if (hang > .05) { c.beam(22, silk, top, top.add(up(4.5 * hang)), .05); cube(c, 23, web, top.add(up(.1)), .5 * hang, Quat.axis(V.UP, .4)); for (int i = 0; i < 4; i++) c.beam(24 + i, mist, up(height * .55).add(VfxMath.polar(half, i * 1.571 + .5, 0)), VfxMath.polar(half + 1.1 * hang, i * 1.571 + .5, .04), .045); }
            // The end of the strip while it is being wound.
            if (age < tight) { V end = VfxMath.polar(half + .5, wound * bands * 1.15 + .6, height * wound); c.beam(28, silk, VfxMath.polar(half * .8, wound * bands * 1.15, height * wound), end, .09); c.point(Layer.BODY, Paint.of(ParticleKind.WHITE_SMOKE), end); if (age % 2 == 0) c.sound(Layer.BODY, "block.wool.place", .9f, .9f + age * .12f); }
            if (age == 0) c.sound(Layer.BODY, "entity.spider.step", 1, .6f);
            if (age == tight) { burst(c, Layer.IMPACT, ParticleKind.CLOUD, up(height * .5), 12, .12); c.sound(Layer.IMPACT, "block.cobweb.place", 1, .5f); c.sound(Layer.IMPACT, "item.lead.tied", 1, .6f); }
            if (closing > 0 && closing < .2) { crumbs(c, "white_wool", up(height * .5), .7, 10); c.sound(Layer.BODY, "block.cobweb.break", 1, .9f); }
        });
    }
    /** How wide the outermost ring still is. */
    static double shrink(double age, int ticks, double radius) { return radius * (1 - smooth(span(age, 0, ticks))); }
    /** Around the middle of the rings. */
    static Effect countDown(WeaponTheme theme, int ticks, double radius) {
        Look bark = block(theme), wood = Look.block("stripped_oak_log"), leaf = Look.block("azalea_leaves"); String[] words = {"五", "四", "三", "二", "一"};
        return Clip.of(ticks + 14, (age, c) -> {
            double now = shrink(age, ticks, radius), stump = pop(span(age, ticks - 1, ticks + 4)) * (1 - in(span(age, ticks + 7, ticks + 14)));
            // Two walls of bark that close, with roots in front that bend over whatever they push.
            if (age < ticks) for (int wall = 0; wall < 2; wall++) {
                double size = Math.max(.35, now - wall * radius * .22), high = (.55 - .2 * wall) * out(span(age, 0, 4)); if (wall == 1 && now < radius * .35) break;
                for (int i = 0; i < 12; i++) { V out = VfxMath.polar(1, i * Math.PI / 6 - age * .06 * (wall == 0 ? 1 : -1), 0); box(c, wall * 12 + i, (i + wall) % 2 == 0 ? bark : wood, out.mul(size).add(up(high / 2)), v(size * .56, high * (.75 + .5 * noise(c.seed(), i)), .16), orient(up(1).add(out.mul(-.5)), out)); }
            }
            int nth = Math.min(4, age * 5 / ticks); double beat = age * 5.0 / ticks - nth;
            if (age < ticks) for (int back = 0; back < 2; back++) c.model(24 + back, Look.glyph(words[nth], 0xFFB9D65E), up(2.9 + .15 * beat), 1.5 * (1 - .35 * beat), back == 0 ? Quat.IDENTITY : Quat.axis(V.UP, Math.PI));
            column(c, 26, bark, V.ZERO, V.UP, .5 * stump, .95 * stump, .3); column(c, 27, wood, up(.02), V.UP, .52 * stump, .8 * stump, .3);
            for (int i = 0; i < 4; i++) { cube(c, 28 + i, leaf, VfxMath.polar(.62, i * 1.571 + .4, .3 * stump), .36 * stump, Quat.axis(V.UP, i)); spike(c, 32 + i * 3, bark, VfxMath.polar(.35, i * 1.571, .1), VfxMath.polar(1, i * 1.571, .05), .95 * stump, .3 * stump); }
            if (age < ticks && age % 3 == 0) { c.sound(Layer.BODY, "block.note_block.basedrum", 1, .7f + nth * .16f); c.sound(Layer.BODY, "block.wood.break", .7f, 1 - nth * .1f); circle(c, Layer.BODY, Paint.textured(ParticleKind.BLOCK, "oak_log"), up(.15), V.UP, now, 14, age); }
            if (age == ticks) { wave(c, Layer.IMPACT, ParticleKind.DUST_PLUME, up(.2), 10, .12); crumbs(c, "oak_log", up(.4), .9, 16); c.sound(Layer.IMPACT, "entity.zombie.break_wooden_door", .5f, 1.1f); c.sound(Layer.IMPACT, "block.note_block.bell", .8f, .7f); }
        });
    }
    /** Around the target: the flag as a carpet beater, from the side. */
    static Effect purpleSide(WeaponTheme theme, int down) {
        Look purple = Look.block("purple_wool"), trim = Look.block("magenta_wool"), wood = Look.block("stripped_dark_oak_log"), gold = Look.block("gold_block");
        return Clip.of(down + 15, (age, c) -> {
            double raise = out(span(age, 0, 3)), swing = in(span(age, 2, down)), gone = 1 - in(span(age, down + 7, down + 15)), bounce = age > down ? .1 * swell(span(age, down, down + 5)) : 0;
            V pivot = v(3.4, .25, .4); double a = 1.9 * (1 - swing) + .02 + bounce; V way = v(-Math.cos(a), Math.sin(a), 0), over = v(way.y(), -way.x(), 0);
            column(c, 0, wood, pivot, way, 4.9 * raise * gone, .14, 0); cube(c, 1, gold, pivot.add(way.mul(5 * raise * gone)), .3 * gone, Quat.axis(v(1, 0, 1), .78));
            for (int i = 0; i < 6; i++) {
                double lag = .55 * Math.sin(Math.PI * Math.min(1, span(age, 2, down + 1))) * Math.abs(i - 2.5) / 2.5, ripple = age >= down ? .16 * Math.sin(age * 1.1 - i * 1.4) * (1 - span(age, down, down + 9)) : 0;
                V at = pivot.add(way.mul((1.95 + .5 * i) * raise)).add(over.mul(lag * .5 + ripple));
                box(c, 2 + i, i % 5 == 0 ? trim : purple, at, v(.52, .1, 2.7).mul(gone), orient(over, V.FORWARD));
            }
            if (age < down) warn(c, 8, 0x506B4E9B, 1.6 * raise, .2); else shock(c, 10, trim, V.ZERO, 2.6, 10, span(age, down, down + 10));
            if (age == 0) { sound(c, Layer.BODY, "item.armor.equip_leather", pivot, 1, .6); sound(c, Layer.BODY, "block.wood.place", pivot, 1, .7); }
            if (age == 3) sound(c, Layer.BODY, "entity.player.attack.sweep", up(2), 1, .5);
            if (age == down) { wave(c, Layer.IMPACT, ParticleKind.CLOUD, up(.15), 16, .22); burst(c, Layer.IMPACT, ParticleKind.WITCH, up(.6), 12, .2); c.sound(Layer.IMPACT, "entity.player.attack.knockback", 1, .6f); c.sound(Layer.IMPACT, "block.wool.break", 1, .5f); c.sound(Layer.IMPACT, "item.shield.block", .6f, .6f); }
        });
    }
    /** Around the holder: the flag as a parasol. Its rim stays above everybody's eyes. */
    static Effect blueSide(WeaponTheme theme, int open) {
        Look blue = Look.block("blue_wool"), pale = Look.block("light_blue_wool"), wood = Look.block("stripped_dark_oak_log");
        return Clip.of(34, (age, c) -> {
            double up = pop(span(age, 0, open + 3)), fold = in(span(age, 24, 34)), wide = 3.1 * up * (1 - fold); V top = up(3.9 + .1 * Math.sin(age * .2) - .4 * fold), foot = v(-1.3, 0, -.3);
            if (fold > .97) return;
            c.beam(0, wood, foot, top.add(up(.35)), .11 * (1 - fold)); cube(c, 1, Look.block("gold_block"), top.add(up(.45)), .26 * (1 - fold), Quat.axis(v(1, 0, 1), .78));
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4 + age * .02; V out = VfxMath.polar(1, a, 0), rim = top.add(out.mul(wide)).sub(up(.75 * up)), slope = rim.sub(top); if (slope.length() < .1) continue;
                V normal = slope.cross(leftOf(out)).unit(); if (normal.y() < 0) normal = normal.mul(-1);
                box(c, 2 + i, i % 2 == 0 ? blue : pale, top.lerp(rim, .5), v(wide * .66, .07, slope.length()), orient(normal, slope)); box(c, 10 + i, i % 2 == 0 ? pale : blue, rim.sub(up(.13)), v(wide * .83, .3 * up, .06), orient(V.UP, out));
            }
            if (age == open) { circle(c, Layer.IMPACT, Paint.dust(theme.color(), 1.5f), up(.2), V.UP, 3, 26, 0); for (int i = 0; i < 12; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.END_ROD, DOWN, .06), VfxMath.polar(2.6, i * .524, 2.9)); c.sound(Layer.IMPACT, "item.shield.block", 1, .8f); c.sound(Layer.IMPACT, "block.beacon.activate", .4f, 1.7f); }
            if (age == 0) { c.sound(Layer.BODY, "item.armor.equip_leather", 1, .9f); c.sound(Layer.BODY, "entity.ender_dragon.flap", .5f, 1.5f); }
        });
    }
    /** Around the place where the three runs met: props that creak, until somebody orders overtime. */
    static Effect props(WeaponTheme theme, Anchor place, int ticks, double radius) {
        Look plank = Look.block("spruce_planks");
        return Clip.on(place, ticks + 3, 3, (age, closing, c) -> {
            double shown = out(span(age, 2, 10)) * (1 - closing);
            cracks(c, 0, BLACK, V.ZERO, 5, radius * shown, .1 * shown);
            for (int i = 0; i < 2; i++) { V foot = v(i == 0 ? radius * .8 : -radius * .8, 0, 0); column(c, 15 + i, plank, foot, v(.03 * Math.sin(age * 1.3), 1, i == 0 ? .1 : -.1), 1.15 * shown, .17, 0); cube(c, 17 + i, block(theme), foot.add(up(1.22 * shown)), .26 * shown, Quat.axis(V.UP, i + .4)); }
            if (age % 12 == 6) { crumbs(c, "cobblestone", up(.1), radius * .8, 6); c.sound(Layer.BODY, "block.wood.step", .8f, .5f); }
        });
    }
    /** The ground under the meeting place falls in; whoever stands there sticks between the slabs. */
    static Effect caveIn(WeaponTheme theme, int drop, int until, double radius) {
        Look ore = block(theme), rock = Look.block("cobblestone"), deep = Look.block("deepslate"), plank = Look.block("spruce_planks");
        return Clip.of(until + 10, (age, c) -> {
            double open = pop(span(age, drop - 2, drop + 3)), gone = 1 - in(span(age, until, until + 10)), hole = radius * .92 * open * gone, shake = age < drop ? .05 * jitter(c.seed(), age) : 0;
            disc(c, 0, BLACK, up(.04), V.UP, hole, .05, .2);
            for (int i = 0; i < 10; i++) {
                // Slabs of the rim: they lift a little, then tip into the hole one after the other.
                double t = pop(span(age, drop - 1 + i % 3, drop + 4 + i % 3)), a = i * .628 + .2; V out = VfxMath.polar(1, a, 0);
                box(c, 4 + i, i % 3 == 0 ? ore : i % 3 == 1 ? rock : deep, out.mul(radius * (.95 - .04 * t)).add(up(.1 + shake + .1 * swell(span(age, 0, drop)) + .1 * t)), v(radius * .58, .3, radius * .5).mul(gone), orient(up(1).add(out.mul(-.75 * t)), out));
            }
            for (int i = 0; i < 6; i++) { double t = out(span(age, drop, drop + 4)); V out = VfxMath.polar(.62, i * 1.05 + .5, 0); box(c, 14 + i, i % 2 == 0 ? rock : ore, out.mul(radius * (.75 - .2 * t)).add(up(.12)), v(.55, .6, .45).mul(t * gone), Quat.axis(scatter(c.seed(), i), 1 + i)); }
            for (int i = 0; i < 2; i++) { double side = i == 0 ? 1 : -1, tip = in(span(age, 1, drop + 1)); V foot = v(side * radius * .8, .1, 0); for (int half = 0; half < 2; half++) column(c, 20 + i * 2 + half, plank, foot.add(up(half * .55 * (1 - tip))), v(-side * tip * (half == 0 ? .8 : 2), 1, half * tip), .58 * gone, .17, 0); }
            debris(c, 24, rock, 7, up(.3), .11, .42, Math.max(0, age - drop), age < drop ? .01 : .34 * gone);
            if (age == 0) { c.sound(Layer.BODY, "block.wood.break", 1, .5f); c.sound(Layer.BODY, "block.bell.use", .4f, 1.7f); }
            if (age == drop) { burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, up(.3), 18, .2); crumbs(c, "deepslate", up(.1), radius, 18); c.sound(Layer.IMPACT, "entity.generic.explode", .7f, .6f); c.sound(Layer.IMPACT, "block.gravel.break", 1, .5f); c.sound(Layer.IMPACT, "block.deepslate.break", 1, .5f); }
            if (age > drop && age < until && age % 8 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.DUST_PLUME), VfxMath.polar(radius * .8, age, .2));
        });
    }
    /** Follows a guide of moss who carries the lantern on a crook. He leaves footprints of light. */
    static Effect guide(WeaponTheme theme, Anchor guide, V start, int walk, int burst, double radius) {
        Look moss = Look.block("moss_block"), dark = Look.block("green_wool"), frog = block(theme), wood = Look.block("mangrove_roots");
        return Clip.on(guide, burst + 18, 1, (age, closing, c) -> {
            double here = pop(span(age, 0, 5)) * (1 - span(age, burst, burst + 3)), step = age < walk ? Math.abs(Math.sin(age * .55)) * .14 : 0, look = age >= walk ? .5 * smooth(span(age, walk, walk + 3)) : 0; V at = up(step);
            if (here > .05) {
                Quat lean = Quat.axis(LEFT, .14 - look * .3).mul(Quat.axis(V.FORWARD, .07 * Math.sin(age * .55)));
                for (int i = 0; i < 4; i++) box(c, i, i % 2 == 0 ? moss : dark, at.add(lean.rotate(up((.25 + .42 * i) * here))), v(1.1 - .19 * i, .46, .95 - .16 * i).mul(here), lean);
                V head = at.add(lean.rotate(up(1.98 * here))); cube(c, 4, dark, head, .62 * here, lean); box(c, 5, BLACK, head.add(lean.rotate(v(0, -.03, .27 * here))), v(.44, .4, .12).mul(here), lean);
                for (int i = 0; i < 2; i++) cube(c, 6 + i, frog, head.add(lean.rotate(v((i - .5) * .22 * here, .02, .34 * here))), .09 * here, lean);
                V hand = at.add(v(-.62, 1.15, .45).mul(here)), top = hand.add(v(-.05, 1.55, .25).mul(here)), hook = top.add(v(0, .05, .55).mul(here)); c.beam(8, wood, hand.add(v(0, -1.1 * here - step, -.15)), top, .1 * here); c.beam(9, wood, top, hook, .09 * here); c.beam(10, dark, at.add(v(-.3, 1.35, .1).mul(here)), hand, .2 * here);
                lamp(c, 11, "lantern", theme.color(), hook.add(v(0, -.42, .14 * Math.sin(age * .55)).mul(here)), .72 * here, 0);
            }
            V back = c.local(start), way = back.sub(V.ZERO); double gone = way.length();
            for (int i = 0; i < 8; i++) { double along = (i + 1) * .75; if (along > gone || age > burst + 6) break; V foot = way.unit().mul(along); mark(c, 14 + i, (int) (150 * (1 - i / 8.0)) << 24 | theme.color(), foot.add(leftOf(way.unit()).mul(i % 2 == 0 ? .2 : -.2)).add(up(.05 + .002 * i)), .3, .2); }
            if (age < burst && age % 2 == 0) { V from = VfxMath.polar(2.6, age * 1.9, .7); c.point(Layer.BODY, Paint.trail(theme.accent(), v(-.6, 2.2, .9).sub(from), 14), from); }
            if (age == walk) circle(c, Layer.OUTLINE, Paint.dust(theme.color(), 1.3f), up(.15), V.UP, radius, 26, 0);
            if (age >= burst) {
                // The light goes out in every direction at once.
                double t = span(age, burst, burst + 13), thin = .34 * (1 - in(t));
                for (int i = 0; i < 8; i++) { V out = v(Math.sin(i * .785 + .3), i % 2 == 0 ? .75 : .22, Math.cos(i * .785 + .3)).unit(), core = up(1.5); c.beam(22 + i, i % 2 == 0 ? frog : Look.block("lime_stained_glass"), core.add(out.mul(radius * .8 * in(t))), core.add(out.mul(radius * (.25 + .75 * out(t)))), thin + .01); }
                debris(c, 30, frog, 6, up(1.6), .16, .34, age - burst, .4 * (1 - t) + .01); shock(c, 36, frog, V.ZERO, radius, 12, t);
            }
            if (age == 0) { c.sound(Layer.BODY, "block.moss.break", 1, .7f); c.sound(Layer.BODY, "block.note_block.chime", .9f, .8f); }
            if (age < walk && age % 6 == 3) { c.sound(Layer.BODY, "block.moss.step", 1, .8f); c.sound(Layer.BODY, "block.lantern.hit", .5f, 1.3f); }
            if (age == walk) c.sound(Layer.BODY, "block.note_block.chime", 1, 1.4f);
            if (age == burst) { wave(c, Layer.IMPACT, ParticleKind.GLOW, up(.3), 24, .28); c.sound(Layer.IMPACT, "entity.generic.explode", .8f, 1.1f); c.sound(Layer.IMPACT, "block.froglight.break", 1, .6f); }
        });
    }
    /** From the holder: the guards jump at a target from both sides and cut through it, one after the other. */
    static Effect sentGuards(WeaponTheme theme, Anchor target, int fly, int apart) {
        Look edge = Look.block("diamond_block"), light = Look.block("yellow_stained_glass");
        return Clip.of(fly + apart + 16, (age, c) -> {
            V goal = c.local(target.at()), way = goal.sub(up(goal.y())).length() < .1 ? V.FORWARD : goal.sub(up(goal.y())).unit(), left = leftOf(way);
            for (int side = -1; side <= 1; side += 2) {
                int late = side < 0 ? 0 : apart, land = fly + late; double t = smooth(span(age, late, land)), past = out(span(age, land, land + 8)), size = 1.05 * (1 - in(span(age, land + 5, land + 14))), cut = in(span(age, land - 4, land + 1));
                V from = EliteVfx.beside(side), stand = goal.add(left.mul(side * 1.5)).sub(way.mul(.5)), feet = from.lerp(stand, t).add(up(1.7 * swell(t))).add(left.mul(-side * 3 * past)).add(way.mul(1.3 * past)); V look = age < land ? goal.sub(feet) : left.mul(-side).add(way.mul(.4)); look = look.sub(up(look.y())); if (look.length() < .2) look = way;
                EliteVfx.guard(c, side < 0 ? 0 : 19, theme, feet, look.unit(), size, side * (1.6 - 3 * cut), .9 - .7 * cut);
                double thin = 1 - span(age, land, land + 8);
                if (age >= land && thin > 0) crescent(c, side < 0 ? 38 : 43, side < 0 ? edge : light, goal.add(up(1)).sub(way.mul(1.3)), v(side * .75, 1, 0), way, 1.9, 150 * out(span(age, land - 1, land + 3)), 5, .42 * thin);
                if (age == land) { burst(c, Layer.IMPACT, ParticleKind.CRIT, goal.add(up(1)), 10, .35); c.point(Layer.IMPACT, Paint.of(ParticleKind.SWEEP), goal.add(up(1))); sound(c, Layer.IMPACT, "entity.player.attack.crit", goal, 1, side < 0 ? .7 : .9); sound(c, Layer.IMPACT, "block.bone_block.hit", goal, 1, .6); }
            }
            if (age == 0) { c.sound(Layer.BODY, "entity.wither_skeleton.ambient", .8f, 1.1f); c.sound(Layer.BODY, "item.armor.equip_gold", 1, .9f); }
        });
    }
}
