package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of elite weapons look like. A goal is a way in the world from where the effect starts. */
final class EliteVfx {
    private EliteVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }
    /** From where the holder stood to the target. */
    static Effect tornShadow(WeaponTheme theme, V goal, int step, int blade) {
        Look shade = Look.block("black_stained_glass"), steel = Look.block("iron_block");
        return Clip.of(blade + 14, (age, c) -> {
            V end = c.local(c.origin().add(goal));
            for (int r = 0; r < 2; r++) {
                // A tear where the holder goes in, and one where the holder comes out.
                double open = swell(span(age, r * step, r * step + 12)); V at = r == 0 ? up(1) : v(0, 1, end.z() + 1.5);
                for (int i = 0; i < 5; i++) { double x = (i - 2) * .34; box(c, r * 5 + i, i == 2 ? BLACK : shade, at.add(v(x * open, .12 * jitter(c.seed(), i), 0)), v(.36 * open, 2.5 - Math.abs(i - 2) * .5, .1), Quat.axis(V.FORWARD, jitter(c.seed(), i + 5) * .15)); }
            }
            double go = out(span(age, blade - 2, blade + 2)), thin = 1 - in(span(age, blade + 3, blade + 12)); V mid = v(0, 1.1, end.z());
            if (age >= blade - 1) {
                box(c, 10, WHITE, mid, v(.09 * thin, .12 * thin, 5.4 * go), Quat.axis(LEFT, .12)); box(c, 11, steel, mid, v(.05 * thin, .5 * thin, 3.2 * go), Quat.axis(LEFT, .12));
                crescent(c, 12, block(theme), mid.sub(v(0, 0, 1.6)), v(.25, 1, 0), V.FORWARD, 1.9, 130 * go, 7, .45 * thin);
            }
            if (age == 0) { burst(c, Layer.BODY, ParticleKind.SMOKE, up(1), 14, .06); c.sound(Layer.BODY, "entity.illusioner.mirror_move", .8f, 1.3f); }
            if (age == blade) { burst(c, Layer.IMPACT, ParticleKind.CRIT, mid, 14, .35); c.point(Layer.IMPACT, Paint.of(ParticleKind.SWEEP), mid); c.sound(Layer.IMPACT, "entity.player.attack.crit", 1, 1.1f); c.sound(Layer.IMPACT, "item.trident.hit", .6f, 1.6f); }
        });
    }
    /** Keeps the post until the holder comes back, or until it is over. */
    static Effect sentry(WeaponTheme theme, Anchor post, int ticks) {
        Look shade = Look.block("black_stained_glass");
        return Clip.on(post, ticks, 2, (age, closing, c) -> {
            double size = 1.05 * out(span(age, 0, 6)) * (1 - closing), breath = .03 * Math.sin(age * .2); if (size < .05) return;
            V hand = armour(c, 0, BLACK, shade, up(breath * .5), V.FORWARD, size, v(-.15, -.5 + breath, .8), 0);
            sword(c, 10, SHIV, hand, v(.1, .55, 1), LEFT, .8 * size);
            box(c, 15, block(theme), v(0, .04, 0), v(.95, .08, .95).mul(size), Quat.IDENTITY);
            for (int i = 0; i < 2; i++) mark(c, 16 + i, 0x70101018, up(.1 + i * .01), 1.9 * size, i * Math.PI / 4 + age * .01);
            if (age % 5 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SMOKE, V.UP, .03), VfxMath.polar(.4, age, .3));
        });
    }
    static final Blade SHIV = Blade.of("iron_block", "white_concrete", "polished_deepslate", "black_wool");
    static Effect honeyThrow(WeaponTheme theme, Anchor pot, V goal, int land, double radius, int hold) {
        Look honey = block(theme), comb = Look.block("honeycomb_block"), gold = Look.block("orange_stained_glass");
        return Clip.on(pot, land + hold + 8, 8, (age, closing, c) -> {
            V end = c.local(c.origin().add(goal)), from = v(-.5, 1.6, 1); double t = age / (double) land, gone = 1 - in(closing);
            if (age < land) {
                V at = from.lerp(end, t).add(up(2.8 * swell(t)));
                for (int i = 0; i < 7; i++) { double late = Math.max(0, t - i * .035); V lump = from.lerp(end, late).add(up(2.8 * swell(late))); cube(c, i, i % 3 == 2 ? comb : honey, lump, 1.15 - i * .13, Quat.axis(scatter(c.seed(), i), age * .3)); }
                thread(c, 7, gold, from, at, 7, 1.2 * (1 - t) + .3, .14); thread(c, 14, gold, from.add(up(-.3)), at.sub(up(.3)), 7, 2, .09);
            } else {
                double spread = out(span(age, land, land + 7)) * gone;
                disc(c, 0, honey, end.add(up(.05)), V.UP, radius * spread, .1, .2);
                for (int i = 0; i < 6; i++) {
                    V root = end.add(VfxMath.polar(radius * .6 * spread, i * 1.05, .1)); double high = (.9 + .5 * noise(c.seed(), i)) * (1 - .5 * span(age, land + 8, land + hold)) * spread;
                    column(c, 7 + i, gold, root, VfxMath.polar(.25, i * 1.05, 1), high, .16, 0); cube(c, 14 + i, i % 2 == 0 ? honey : comb, root.add(up(.08)), .5 * spread, Quat.axis(V.UP, i));
                }
                if (age == land) { burst(c, Layer.IMPACT, ParticleKind.WAX_ON, end.add(up(.5)), 18, .3); crumbs(c, "honey_block", end, radius * .7, 16); sound(c, Layer.IMPACT, "block.honey_block.break", end, 1, .6); sound(c, Layer.IMPACT, "entity.slime.squish", end, 1, .6); }
                if (age % 20 == 10) sound(c, Layer.BODY, "block.honey_block.slide", end, .7, .8);
            }
            if (age == 0) c.sound(Layer.BODY, "entity.slime.jump", 1, .6f);
        });
    }
    /** Around the pole. */
    static Effect blackBanner(WeaponTheme theme, Anchor pole, double radius, int ticks) {
        Look coin = Look.item("gold_nugget");
        return Clip.on(pole, ticks + 2, 2, (age, closing, c) -> {
            double gone = 1 - in(closing), drop = fall(age, 0, 5, 3);
            banner(c, 0, block(theme), up(drop), v(0, 0, -1), 3.9 * gone, age); cube(c, 5, Look.block("gold_block"), up(drop + 4 * gone), .26 * gone, Quat.axis(v(1, 0, 1), .78));
            box(c, 6, Look.block("yellow_concrete"), v(-.75, drop + 2.9 * gone, -.1 - .1 * Math.sin(age * .35)), v(.42, .42, .07).mul(gone), Quat.axis(V.FORWARD, .78));
            warn(c, 7, 0x40101014, radius * out(span(age, 5, 14)) * gone, 0); if (age >= 5) shock(c, 9, BLACK, V.ZERO, 3.4, 12, span(age, 5, 16));
            for (int i = 0; i < 9; i++) { double t = age - 5 - i * .4; if (t < 0 || t > 26) continue; V way = VfxMath.polar(.11 + .05 * noise(c.seed(), i), i * 2.4, 0), at = way.mul(t).add(up(.3 + Math.max(0, .42 * t - .025 * t * t))); c.model(21 + i, coin, at, .5 * (1 - in(t / 26.5)), Quat.axis(V.UP, age * .4 + i)); }
            if (age > 12 && age < ticks && age % 12 == 0) { circle(c, Layer.OUTLINE, Paint.dust(0x18181C, 1.4f), up(.15), V.UP, radius, 22, age); c.sound(Layer.BODY, "item.armor.equip_leather", .5f, .6f); }
            if (age == 5) { burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, up(.2), 14, .2); crumbs(c, "stone", V.ZERO, 1, 12); c.sound(Layer.IMPACT, "item.trident.hit_ground", 1, .6f); c.sound(Layer.IMPACT, "entity.generic.explode", .3f, 1.3f); c.sound(Layer.BODY, "block.chain.hit", 1, 1.8f); c.sound(Layer.BODY, "event.raid.horn", .5f, .8f); }
        });
    }
    /** From the holder's feet. The thread hangs between the hand, which moves, and a place in the world. */
    static Effect silkPull(WeaponTheme theme, Anchor hand, V stuck, int stick, int fly, boolean bite) {
        Look silk = Look.block("white_wool"), fang = Look.block("bone_block"), dark = Look.block("gray_concrete"), mist = Look.block("light_gray_stained_glass"); int there = stick + fly + 1;
        return Clip.of(there + 12, (age, c) -> {
            V end = c.local(stuck), start = c.local(hand.at()).add(v(-.35, 0, .3)), way = end.sub(start).length() < .1 ? V.FORWARD : end.sub(start).unit(); double shot = out(span(age, 0, stick)), gone = 1 - in(span(age, there, there + 10));
            // Loose while it flies, tight as a string once it holds.
            if (age <= there) for (int line = 0; line < 2; line++) thread(c, line * 6, line == 0 ? silk : mist, start.add(v(line * .12, -line * .1, 0)), start.lerp(end, shot), 6, line == 0 ? .7 * (1 - span(age, stick - 1, stick + 1)) : .35 - .3 * span(age, stick, there), line == 0 ? .075 : .05);
            if (age >= stick) {
                double open = pop(span(age, stick, stick + 4)) * gone;
                for (int i = 0; i < 6; i++) { V out = around(V.ZERO, way, 1, i * 1.05 + .3), tip = out.mul((.75 + .3 * noise(c.seed(), i)) * open); c.beam(12 + i, silk, end, end.add(tip).add(way.mul(.15)), .07 * open + .005); if (open > .3) c.beam(18 + i, mist, end.add(tip.mul(.6)), end.add(around(V.ZERO, way, .6 * open, i * 1.05 + 1.35)), .045); }
            }
            if (bite && age >= there - 4) {
                // Two fangs close from the sides, stay in for a moment and dissolve.
                double shut = in(span(age, there - 4, there)), big = pop(span(age, there - 4, there - 1)) * gone;
                for (int side = -1; side <= 1; side += 2) {
                    int slot = side < 0 ? 24 : 29; V root = end.add(leftOf(way).mul(side * (1.5 - .8 * shut))).add(up(.95)).add(way.mul(.3)), knee = root.add(leftOf(way).mul(side * .3 * big)).add(up(-.55 * big)), tip = end.add(leftOf(way).mul(side * (.9 - .85 * shut))).add(up(-.55)).sub(knee);
                    cube(c, slot, dark, root, .42 * big, Quat.axis(way, .4 * side)); c.beam(slot + 1, dark, root, knee, .3 * big + .005); spike(c, slot + 2, fang, knee, tip, tip.length() * big, .3);
                }
            }
            if (age == 0) { c.sound(Layer.BODY, "entity.spider.ambient", .7f, 1.5f); c.sound(Layer.BODY, "entity.fishing_bobber.throw", 1, .6f); }
            if (age == stick) { sound(c, Layer.IMPACT, "block.cobweb.place", end, 1, .8); burst(c, Layer.BODY, ParticleKind.WHITE_SMOKE, end, 8, .08); c.sound(Layer.BODY, "item.crossbow.loading_middle", .9f, 1.5f); }
            if (age > stick && age < there && age % 2 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.CLOUD), start.sub(up(.7)));
            if (age == there && bite) { burst(c, Layer.IMPACT, ParticleKind.CRIT, end, 12, .35); burst(c, Layer.IMPACT, ParticleKind.WITCH, end, 8, .15); sound(c, Layer.IMPACT, "entity.phantom.bite", end, 1, .7); sound(c, Layer.IMPACT, "entity.player.attack.crit", end, .8, .8); }
        });
    }
    /** How wide the outermost ring is. */
    static double growth(double age, int bloom, double radius) { return radius * smooth(span(age, 0, bloom - 4)); }
    /** The rings stay on the ground until somebody counts them back, or until the rest is over. */
    static Effect yearRings(WeaponTheme theme, Anchor place, int bloom, double radius, int rest) {
        Look bark = block(theme), wood = Look.block("stripped_oak_log");
        return Clip.on(place, bloom + rest + 3, 3, (age, closing, c) -> {
            double gone = 1 - in(closing), now = growth(age, bloom, radius), flat = 1 - .45 * span(age, bloom + 6, bloom + 16);
            for (int r = 0; r < 5; r++) {
                double size = radius * (r + 1) / 5; if (now < size - radius / 5) continue;
                ring(c, r * 8, r % 2 == 0 ? wood : bark, up(.05 + .01 * r), V.UP, Math.min(size, now), 8, (.12 + .05 * r) * flat * gone + .01, r * .35);
                if (age % 4 == 0 && now < size) circle(c, Layer.BODY, Paint.textured(ParticleKind.BLOCK, "oak_log"), up(.1), V.UP, now, 10 + r * 3, r);
            }
            if (age < bloom && age % 4 == 0) c.sound(Layer.BODY, "block.wood.place", 1, .5f + age * .03f);
        });
    }
    static Effect ringBloom(double radius) {
        Look leaf = Look.block("azalea_leaves"), flower = Look.block("flowering_azalea");
        return Clip.of(26, (age, c) -> {
            double gone = 1 - in(span(age, 12, 25));
            for (int i = 0; i < 16; i++) { double up = pop(span(age, i % 3, 6 + i % 3)) * gone; V at = VfxMath.polar(radius * (i % 2 == 0 ? .98 : .62), i * Math.PI / 8, .35 * up); cube(c, i, i % 4 == 1 ? flower : leaf, at, (i % 2 == 0 ? .85 : .6) * up, Quat.axis(V.UP, i)); }
            if (age == 0) { circle(c, Layer.IMPACT, Paint.of(ParticleKind.GROWTH), up(.6), V.UP, radius * .8, 26, 0); burst(c, Layer.IMPACT, ParticleKind.CHERRY, up(1), 16, .2); c.sound(Layer.IMPACT, "block.azalea_leaves.break", 1, .6f); c.sound(Layer.IMPACT, "item.bone_meal.use", 1, .7f); }
        });
    }
    /** After the three strokes the flag keeps turning slowly and shows one side after the other, until somebody chooses or the time is over. */
    static Effect twoFaces(WeaponTheme theme, Anchor pole, int first, int apart, int until) {
        Look blue = Look.block("blue_wool"), purple = Look.block("purple_wool"), gold = Look.block("gold_block");
        return Clip.on(pole, until + 2, 2, (age, closing, c) -> {
            int end = first + apart * 2; double gone = 1 - in(closing), turn = Math.min(age, end) * .52 + Math.max(0, age - end) * .11;
            V base = v(-1.1, 0, .3); double h = 3.8 * pop(span(age, 0, 6)) * gone; V face = VfxMath.polar(1, turn, 0), along = leftOf(face); if (h < .1) return;
            column(c, 0, Look.block("stripped_dark_oak_log"), base, V.UP, h, .12, 0); cube(c, 1, gold, base.add(up(h)), .28, Quat.axis(v(1, 0, 1), .78));
            V from = base.add(up(h * .72));
            for (int i = 0; i < 5; i++) { V to = from.add(along.add(face.mul(.35 * Math.sin(age * .6 - i))).unit().mul(.42)), mid = from.lerp(to, .5); Quat q = orient(V.UP, along.cross(V.UP)); box(c, 2 + i, purple, mid.add(face.mul(.03)), v(.46, 1.5, .05), q); box(c, 7 + i, blue, mid.sub(face.mul(.03)), v(.46, 1.5, .05), q); from = to; }
            for (int p = 0; p < 3; p++) {
                int at = first + apart * p; double t = span(age, at, at + 9); if (t <= 0 || t >= 1) continue;
                crescent(c, 12 + p * 9, Look.block("purple_stained_glass"), v(0, 1 + .2 * (p - 1), 0), V.UP, V.FORWARD, 1 + 4 * out(t), 110, 9, .8 * (1 - t));
                if (age == at) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .8f + p * .12f); c.sound(Layer.BODY, "item.armor.equip_leather", 1, .7f); for (int i = -2; i <= 2; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.WITCH, VfxMath.polar(1, i * .3, .1), .4), up(1)); }
            }
            crescent(c, 39, Look.block("blue_stained_glass"), v(0, 1, 0), V.UP, v(0, 0, -1), 2.2, 130 * out(span(age, 4, 12)), 8, .7 * gone * swell(span(age, 4, end + 14)));
            if (age == 4) { circle(c, Layer.BODY, Paint.dust(0x4C78E0, 1.4f), up(.3), V.UP, 2.2, 16, 0); c.sound(Layer.BODY, "item.shield.block", .8f, 1.2f); }
        });
    }
    /** Place on one of three runs; -1, 0 and 1 from right to left. */
    static V run(int lane, double t, V goal) { V from = v(lane * 1.2, 0, 1), bend = v(lane * 4.2, 0, goal.length() * .55); return from.mul((1 - t) * (1 - t)).add(bend.mul(2 * t * (1 - t))).add(goal.mul(t * t)); }
    static Effect threeRuns(WeaponTheme theme, Anchor place, V goal, int meet) {
        Look ore = block(theme), rock = Look.block("cobblestone"), copper = Look.block("exposed_copper");
        return Clip.on(place, meet + 22, 4, (age, closing, c) -> {
            V end = c.local(c.origin().add(goal)); double gone = (1 - in(span(age, meet + 10, meet + 22))) * (1 - closing);
            for (int lane = -1; lane <= 1; lane++) for (int i = 0; i < 10; i++) {
                double passed = age - (i + 1) * (meet - 1) / 10.0; if (passed < 0) continue;
                V at = run(lane, (i + 1) / 10.0, end); double up = swell(Math.min(1, passed / 14 + .2)) * gone; if (age > meet + 4 && passed > 10) up *= .7;
                box(c, (lane + 1) * 10 + i, i % 3 == 0 ? ore : rock, at.add(up(.3 * up)), v(.7, .95 * up + .02, .6), Quat.axis(v(1, .4, jitter(c.seed(), i)).unit(), .5 * jitter(c.seed(), lane * 10 + i + 40)));
                if (passed < 1) { crumbs(c, "cobblestone", at, .5, 5); if (lane == 0 && i % 2 == 0) sound(c, Layer.BODY, "block.stone.break", at, 1, .6 + i * .05); }
            }
            for (int i = 0; i < 5; i++) { double up = pop(span(age, meet, meet + 5)) * gone; spike(c, 30 + i * 3, i % 2 == 0 ? ore : copper, end.add(VfxMath.polar(.5, i * 1.26, 0)), VfxMath.polar(.45, i * 1.26, 1), (2.1 + .7 * noise(c.seed(), i)) * up, .62); }
            if (age == meet) { burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, end.add(up(.4)), 18, .25); burst(c, Layer.IMPACT, ParticleKind.CRIT, end.add(up(1)), 14, .4); sound(c, Layer.IMPACT, "entity.generic.explode", end, .7, .8); sound(c, Layer.IMPACT, "block.copper.break", end, 1, .6); }
            if (age == 0) c.sound(Layer.IMPACT, "item.mace.smash_ground", .8f, .8f);
        });
    }
    /** Around the place under the lantern. */
    static Effect lureLantern(WeaponTheme theme, Anchor light, int ticks, double reach, double radius) {
        Look frog = block(theme), vine = Look.block("mangrove_roots");
        return Clip.on(light, ticks + 20, 2, (age, closing, c) -> {
            if (light.ended()) return;
            double shown = pop(span(age, 0, 8)), flash = span(age, ticks, ticks + 5), gone = 1 - flash, high = 1.9 + .15 * Math.sin(age * .12), full = .9 + .45 * span(age, 0, ticks);
            lamp(c, 0, "lantern", theme.color(), v(.2 * Math.sin(age * .08), high, 0), full * shown * gone, 0); cube(c, 3, frog, v(.2 * Math.sin(age * .08), high - .1 * full, 0), .42 * full * shown * gone, Quat.axis(V.UP, age * .1));
            for (int i = 0; i < 6; i++) { double a = i * 1.047 + age * .02; V foot = VfxMath.polar(1.6, a, 0), bend = VfxMath.polar(1.2, a + .4, 1.5), tip = v(0, high + .6, 0); double g = shown * gone; if (g > .05) { c.beam(4 + i * 2, vine, foot, foot.lerp(bend, shown), .13 * g); c.beam(5 + i * 2, vine, bend, bend.lerp(tip, span(age, 4, 12)), .09 * g); } }
            for (int i = 0; i < 2; i++) ring(c, 16 + i * 10, Look.block("lime_stained_glass"), up(.07), V.UP, reach * (1 - (age * .025 + i * .5) % 1) + .05, 10, .1 * gone + .01, i);
            if (age < ticks && age % 2 == 0) { V at = VfxMath.polar(reach * .9, age * 1.3, .6); c.point(Layer.BODY, Paint.trail(theme.accent(), v(0, high, 0).sub(at), 18), at); c.point(Layer.DECORATION, Paint.of(ParticleKind.FIREFLY), VfxMath.polar(2, age, 1)); }
            if (age >= ticks) blast(c, 36, 10, up(1.4), radius * .7, span(age, ticks, ticks + 16), WHITE, frog, Look.block("lime_stained_glass"), Look.block("green_stained_glass"));
            if (age < ticks && age % 15 == 0) c.sound(Layer.BODY, "block.amethyst_block.resonate", .9f, .6f + age * .008f);
            if (age == ticks) { c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, theme.accent()), up(1.6)); wave(c, Layer.IMPACT, ParticleKind.GLOW, up(.3), 24, .25); c.sound(Layer.IMPACT, "entity.generic.explode", .8f, 1.2f); c.sound(Layer.IMPACT, "block.froglight.break", 1, .6f); }
        });
    }
    /** Where a guard stands beside the holder, 1 to the left and -1 to the right. */
    static V beside(int side) { return v(side * 1.85, 0, 1.15); }
    /** Two guards without flesh who walk with the holder. The anchor says how many strokes were made and, as its value, when the last one began; below zero they were sent away. */
    static Effect guards(WeaponTheme theme, Anchor post, int ticks, int land) {
        return Clip.on(post, ticks + 8, 8, (age, closing, c) -> {
            if (post.phase < 0) return;
            double rise = pop(span(age, 0, 8)) * (1 - in(closing)), since = post.phase == 0 ? 99 : age - post.value;
            for (int side = -1; side <= 1; side += 2) {
                double stroke = in(span(since, 0, land)), back = smooth(span(since, land + 2, land + 8)), sway = .04 * Math.sin(age * .16 + side), turn = (stroke - back) * 1.7;
                V feet = beside(side).add(up(-1.4 * (1 - rise))).add(v(0, 0, .35 * (stroke - back))), face = VfxMath.polar(1, -side * (.12 + .35 * (stroke - back)), 0);
                guard(c, side < 0 ? 0 : 19, theme, feet, face, 1.05 * Math.min(1, rise + .05), 1.15 * side - turn * side + sway, 1.15 - .75 * (stroke - back));
            }
            if (post.phase > 0 && since == land - 1) c.sound(Layer.BODY, "entity.player.attack.sweep", .8f, .6f);
            if (post.phase > 0 && since == land) { crescent(c, 38, Look.block("yellow_stained_glass"), up(1), v(0, 1, .12), V.FORWARD, 3, 110, 7, .5); c.sound(Layer.IMPACT, "entity.skeleton.hurt", .5f, .7f); for (int i = -2; i <= 2; i++) c.point(Layer.IMPACT, Paint.dust(theme.accent(), 1.3f), VfxMath.polar(2.9, i * .35, 1)); }
            else if (post.phase > 0 && since > land && since < land + 5) crescent(c, 38, Look.block("yellow_stained_glass"), up(1), v(0, 1, .12), V.FORWARD, 3, 110, 7, .5 * (1 - span(since, land, land + 5)));
            if (age == 0) { for (int side = -1; side <= 1; side += 2) crumbs(c, "bone_block", beside(side), .6, 8); c.sound(Layer.BODY, "block.bone_block.break", 1, .6f); c.sound(Layer.BODY, "entity.wither_skeleton.ambient", .7f, .7f); c.sound(Layer.BODY, "item.armor.equip_gold", 1, .6f); }
        });
    }
    /** 19 slots. Ribs, a skull under a gilded helmet and a long scythe. Where the arms point is an angle from ahead; the blade is high before the stroke. */
    static void guard(Canvas c, int slot, WeaponTheme theme, V feet, V face, double size, double swing, double high) {
        if (size < .08) return;
        Look bone = Look.block("bone_block"), gilded = block(theme), gold = Look.block("gold_block"), edge = Look.block("diamond_block"); V left = leftOf(face), hip = feet.add(up(.85 * size)), neck = feet.add(up(1.5 * size)); Quat q = orient(V.UP, face);
        cube(c, slot, bone, neck.add(up(.24 * size)).add(face.mul(.03)), .36 * size, q); box(c, slot + 1, BLACK, neck.add(up(.25 * size)).add(face.mul(.19 * size)), v(.27, .1, .05).mul(size), q); box(c, slot + 2, gilded, neck.add(up(.41 * size)), v(.48, .16, .48).mul(size), q); box(c, slot + 3, gold, neck.add(up(.56 * size)), v(.08, .22, .42).mul(size), q);
        column(c, slot + 4, bone, hip, V.UP, .7 * size, .12 * size, 0); for (int i = 0; i < 3; i++) box(c, slot + 5 + i, bone, hip.add(up((.28 + .15 * i) * size)), v(.42 + .05 * i, .07, .28).mul(size), q);
        box(c, slot + 8, gilded, hip, v(.42, .18, .3).mul(size), q); box(c, slot + 9, gilded, neck.sub(up(.03 * size)), v(.86, .16, .34).mul(size), q);
        for (int i = -1; i <= 1; i += 2) column(c, slot + (i < 0 ? 10 : 11), bone, hip.add(left.mul(.14 * size * i)), DOWN, .85 * size, .11 * size, 0);
        V way = VfxMath.rotate(face, V.UP, swing), hands = neck.sub(up(.4 * size)).add(way.mul(.5 * size)); for (int i = -1; i <= 1; i += 2) c.beam(slot + (i < 0 ? 12 : 13), bone, neck.add(left.mul(.36 * size * i)).sub(up(.05 * size)), hands, .1 * size);
        V pole = way.add(up(high)).unit(), head = hands.add(pole.mul(1.35 * size)); c.beam(slot + 14, Look.block("dark_oak_log"), hands.sub(pole.mul(.7 * size)), head, .08 * size);
        V hook = VfxMath.rotate(way, V.UP, Math.signum(swing) * -1.5), along = head; for (int i = 0; i < 3; i++) { V next = along.add(hook.mul(.36 * size)).sub(up((.05 + .12 * i) * size)); box(c, slot + 15 + i, edge, along.lerp(next, .5), v(.2 - .05 * i, .05, .4).mul(size), orient(pole, next.sub(along)).mul(Quat.axis(V.FORWARD, Math.PI / 2))); along = next; }
        cube(c, slot + 18, gold, head, .16 * size, q);
    }
}
