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

    static Effect honeyThrow(WeaponTheme theme, V goal, int land, double radius, int hold) {
        Look honey = block(theme), comb = Look.block("honeycomb_block"), gold = Look.block("orange_stained_glass");
        return Clip.of(land + hold + 12, (age, c) -> {
            V end = c.local(c.origin().add(goal)), from = v(-.5, 1.6, 1); double t = age / (double) land, gone = 1 - in(span(age, land + hold, land + hold + 12));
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
    static Effect blackBanner(WeaponTheme theme, double radius, int ticks) {
        Look coin = Look.item("gold_nugget");
        return Clip.of(ticks + 12, (age, c) -> {
            double gone = 1 - in(span(age, ticks, ticks + 12)), drop = fall(age, 0, 5, 3);
            banner(c, 0, block(theme), up(drop), v(0, 0, -1), 3.9 * gone, age); cube(c, 5, Look.block("gold_block"), up(drop + 4 * gone), .26 * gone, Quat.axis(v(1, 0, 1), .78));
            box(c, 6, Look.block("yellow_concrete"), v(-.75, drop + 2.9 * gone, -.1 - .1 * Math.sin(age * .35)), v(.42, .42, .07).mul(gone), Quat.axis(V.FORWARD, .78));
            warn(c, 7, 0x40101014, radius * out(span(age, 5, 14)) * gone, 0); if (age >= 5) shock(c, 9, BLACK, V.ZERO, 3.4, 12, span(age, 5, 16));
            for (int i = 0; i < 9; i++) { double t = age - 5 - i * .4; if (t < 0 || t > 26) continue; V way = VfxMath.polar(.11 + .05 * noise(c.seed(), i), i * 2.4, 0), at = way.mul(t).add(up(.3 + Math.max(0, .42 * t - .025 * t * t))); c.model(21 + i, coin, at, .5 * (1 - in(t / 26.5)), Quat.axis(V.UP, age * .4 + i)); }
            if (age > 12 && age < ticks && age % 12 == 0) { circle(c, Layer.OUTLINE, Paint.dust(0x18181C, 1.4f), up(.15), V.UP, radius, 22, age); c.sound(Layer.BODY, "item.armor.equip_leather", .5f, .6f); }
            if (age == 5) { burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, up(.2), 14, .2); crumbs(c, "stone", V.ZERO, 1, 12); c.sound(Layer.IMPACT, "item.trident.hit_ground", 1, .6f); c.sound(Layer.IMPACT, "entity.generic.explode", .3f, 1.3f); c.sound(Layer.BODY, "block.chain.hit", 1, 1.8f); c.sound(Layer.BODY, "event.raid.horn", .5f, .8f); }
        });
    }

    /** Around the target. */
    static Effect eightLegs(WeaponTheme theme, int first, int second) {
        Look fog = Look.block("light_gray_stained_glass"), pale = Look.block("white_stained_glass"), web = block(theme);
        return Clip.of(second + 14, (age, c) -> {
            double gone = 1 - in(span(age, second + 3, second + 14)), up = out(span(age, 0, first - 3));
            for (int i = 0; i < 8; i++) {
                int hit = i % 2 == 0 ? first : second; double a = i * Math.PI / 4 + .2, stab = in(span(age, hit - 4, hit)); V out = VfxMath.polar(1, a, 0);
                V body = out.mul(.35).add(up(3.1)), knee = out.mul(2.3).add(up(3.7 - .6 * stab)), tip = out.mul(2.5 - 2.9 * stab).add(up(1.9 - 1.7 * stab)); V shown = body.lerp(knee, up);
                c.beam(i * 3, fog, body, shown, .24 * gone + .01); if (up > .6) { c.beam(i * 3 + 1, pale, knee, knee.lerp(tip, .55), .2 * gone + .01); c.beam(i * 3 + 2, WHITE, knee.lerp(tip, .55), tip, .11 * gone + .01); }
            }
            cube(c, 24, fog, up(3.1), 1 * up * gone, Quat.axis(V.UP, .4)); cube(c, 25, web, up(3.1), 1.35 * up * gone, Quat.axis(V.UP, .4)); cube(c, 26, fog, v(0, 3.3, -.9), .75 * up * gone, Quat.axis(LEFT, .3));
            for (int i = 0; i < 4; i++) cube(c, 27 + i, Look.block("redstone_block"), v((i - 1.5) * .16, 3.35 + i % 2 * .12, -1.28), .09 * up * gone, Quat.IDENTITY);
            if (age % 2 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.CLOUD, VfxMath.polar(1, age, .1), .05), VfxMath.polar(1.6, age * 1.7, .3));
            for (int hit : new int[]{first, second}) if (age == hit) { burst(c, Layer.IMPACT, ParticleKind.WHITE_SMOKE, up(.6), 16, .12); burst(c, Layer.IMPACT, ParticleKind.CRIT, up(1), 8, .3); c.sound(Layer.IMPACT, "entity.spider.hurt", .8f, .6f); c.sound(Layer.IMPACT, "entity.player.attack.strong", 1, .7f); }
            if (age == 0) { burst(c, Layer.BODY, ParticleKind.CLOUD, up(1.4), 20, .14); c.sound(Layer.BODY, "entity.spider.ambient", .9f, .5f); }
        });
    }

    /** How wide the outermost ring is. */
    static double growth(double age, int bloom, double radius) { return radius * smooth(span(age, 0, bloom - 4)); }
    static Effect yearRings(WeaponTheme theme, int bloom, double radius) {
        Look bark = block(theme), wood = Look.block("stripped_oak_log"), leaf = Look.block("azalea_leaves"), flower = Look.block("flowering_azalea");
        return Clip.large(bloom + 24, (age, c) -> {
            double gone = 1 - in(span(age, bloom + 12, bloom + 24)), now = growth(age, bloom, radius);
            for (int r = 0; r < 5; r++) {
                double size = radius * (r + 1) / 5; if (now < size - radius / 5) continue;
                ring(c, r * 8, r % 2 == 0 ? wood : bark, up(.05 + .01 * r), V.UP, Math.min(size, now), 8, (.12 + .05 * r) * gone + .01, r * .35);
                if (age % 4 == 0 && now < size) circle(c, Layer.BODY, Paint.textured(ParticleKind.BLOCK, "oak_log"), up(.1), V.UP, now, 10 + r * 3, r);
            }
            for (int i = 0; i < 16; i++) { double up = pop(span(age, bloom - 2 + i % 3, bloom + 5 + i % 3)) * gone; V at = VfxMath.polar(radius * (i % 2 == 0 ? .98 : .62), i * Math.PI / 8, .35 * up); cube(c, 40 + i, i % 4 == 1 ? flower : leaf, at, (i % 2 == 0 ? .85 : .6) * up, Quat.axis(V.UP, i)); }
            if (age < bloom && age % 4 == 0) c.sound(Layer.BODY, "block.wood.place", 1, .5f + age * .03f);
            if (age == bloom) { circle(c, Layer.IMPACT, Paint.of(ParticleKind.GROWTH), up(.6), V.UP, radius * .8, 26, 0); burst(c, Layer.IMPACT, ParticleKind.CHERRY, up(1), 16, .2); c.sound(Layer.IMPACT, "block.azalea_leaves.break", 1, .6f); c.sound(Layer.IMPACT, "item.bone_meal.use", 1, .7f); }
        });
    }

    static Effect twoFaces(WeaponTheme theme, int first, int apart) {
        Look blue = Look.block("blue_wool"), purple = Look.block("purple_wool"), gold = Look.block("gold_block");
        return Clip.of(first + apart * 2 + 18, (age, c) -> {
            int end = first + apart * 2; double gone = 1 - in(span(age, end + 8, end + 18)), turn = age * .52;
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
    static Effect threeRuns(WeaponTheme theme, V goal, int meet) {
        Look ore = block(theme), rock = Look.block("cobblestone"), copper = Look.block("exposed_copper");
        return Clip.of(meet + 22, (age, c) -> {
            V end = c.local(c.origin().add(goal)); double gone = 1 - in(span(age, meet + 10, meet + 22));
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
    static Effect lureLantern(WeaponTheme theme, int ticks, double reach, double radius) {
        Look frog = block(theme), vine = Look.block("mangrove_roots");
        return Clip.of(ticks + 20, (age, c) -> {
            double shown = pop(span(age, 0, 8)), flash = span(age, ticks, ticks + 5), gone = 1 - flash, high = 1.9 + .15 * Math.sin(age * .12), full = .9 + .45 * span(age, 0, ticks);
            lamp(c, 0, "lantern", theme.color(), v(.2 * Math.sin(age * .08), high, 0), full * shown * gone, 0); cube(c, 3, frog, v(.2 * Math.sin(age * .08), high - .1 * full, 0), .42 * full * shown * gone, Quat.axis(V.UP, age * .1));
            for (int i = 0; i < 6; i++) { double a = i * 1.047 + age * .02; V foot = VfxMath.polar(1.6, a, 0), bend = VfxMath.polar(1.2, a + .4, 1.5), tip = v(0, high + .6, 0); double g = shown * gone; if (g > .05) { c.beam(4 + i * 2, vine, foot, foot.lerp(bend, shown), .13 * g); c.beam(5 + i * 2, vine, bend, bend.lerp(tip, span(age, 4, 12)), .09 * g); } }
            for (int i = 0; i < 2; i++) ring(c, 16 + i * 10, Look.block("lime_stained_glass"), up(.07), V.UP, reach * (1 - (age * .025 + i * .5) % 1) + .05, 10, .1 * gone + .01, i);
            if (age < ticks && age % 2 == 0) { V at = VfxMath.polar(reach * .9, age * 1.3, .6); c.point(Layer.BODY, Paint.trail(theme.accent(), v(0, high, 0).sub(at), 18), at); c.point(Layer.DECORATION, Paint.of(ParticleKind.FIREFLY), VfxMath.polar(2, age, 1)); }
            blast(c, 36, 10, up(1.4), radius * .7, span(age, ticks, ticks + 16), WHITE, frog, Look.block("lime_stained_glass"), Look.block("green_stained_glass"));
            if (age < ticks && age % 15 == 0) c.sound(Layer.BODY, "block.amethyst_block.resonate", .9f, .6f + age * .008f);
            if (age == ticks) { c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, theme.accent()), up(1.6)); wave(c, Layer.IMPACT, ParticleKind.GLOW, up(.3), 24, .25); c.sound(Layer.IMPACT, "entity.generic.explode", .8f, 1.2f); c.sound(Layer.IMPACT, "block.froglight.break", 1, .6f); }
        });
    }

    /** Moves with the holder. */
    static Effect guards(WeaponTheme theme, Anchor anchor, int ticks, double radius) {
        Look gold = Look.block("gold_block"), dark = block(theme), edge = Look.block("diamond_block");
        return Clip.on(anchor, ticks + 8, 8, (age, closing, c) -> {
            double size = 1.15 * pop(span(age, 0, 5)) * (1 - closing); if (size < .05) return;
            for (int g = 0; g < 2; g++) {
                double a = g * Math.PI + 6.28 * 1.5 * age / ticks; V out = VfxMath.polar(1, a, 0), face = VfxMath.polar(1, a + Math.PI / 2, 0); int b = g * 22;
                V hand = armour(c, b, gold, dark, out.mul(1.75), face, size, out.add(up(-.25)), .4 * Math.sin(age));
                c.beam(b + 10, Look.block("dark_oak_log"), hand.sub(out.mul(.5)), hand.add(out.mul(1.2 * size)), .1);
                crescent(c, b + 11, edge, hand.add(out.mul(1.1 * size)).sub(face.mul(.9)), V.UP, face, 1 * size, 110, 5, .3 * size);
                crescent(c, b + 16, Look.block("yellow_stained_glass"), up(1.1), V.UP, VfxMath.polar(1, a - .5, 0), radius * .92, 62, 6, .5 * size);
            }
            if (age % 10 == 5) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", .9f, .7f); circle(c, Layer.BODY, Paint.dust(theme.accent(), 1.2f), up(1), V.UP, radius, 20, age); }
            if (age == 0) c.sound(Layer.BODY, "item.armor.equip_gold", 1, .6f);
        });
    }

    /** Moves with the bolt. */
    static Effect siegeBolt(WeaponTheme theme, Anchor anchor) {
        Look beam = block(theme), iron = Look.block("iron_block"), rope = Look.block("stripped_birch_log");
        return Clip.on(anchor, 70, 12, (age, closing, c) -> {
            double s = 1 - closing; if (s < .05) return;
            for (int i = 0; i < 2; i++) column(c, i, beam, v(0, 0, -3), V.FORWARD, 3.6, .44 * s, i * .78 + age * .1);
            spike(c, 2, iron, v(0, 0, .5), V.FORWARD, 1.5, .6 * s); for (int i = 0; i < 3; i++) column(c, 5 + i, i == 1 ? iron : rope, v(0, 0, -2.4 + i * 1.1), V.FORWARD, .2, .56 * s, .4);
            for (int i = 0; i < 4; i++) box(c, 8 + i, Look.block("gray_wool"), VfxMath.rotate(up(.45), V.FORWARD, i * Math.PI / 2 + age * .1).add(v(0, 0, -2.8)), v(.06, .6, .9).mul(s), Quat.axis(V.FORWARD, i * Math.PI / 2 + age * .1));
            if (closing == 0) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, scatter(c.seed() + age, i), .06), v(0, 0, -3));
            if (age == 0) { c.sound(Layer.IMPACT, "item.crossbow.shoot", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .4f, 1.4f); }
            if (closing > 0 && closing < .2) { burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 14, .4); c.sound(Layer.IMPACT, "item.trident.hit_ground", 1, .5f); }
        });
    }

    /** Three marks in the air where a leap ended. */
    static Effect claws(WeaponTheme theme, int nth) {
        Look hot = Look.block("shroomlight"), fire = block(theme); double side = nth % 2 == 0 ? 1 : -1;
        return Clip.of(18, (age, c) -> {
            double go = out(span(age, 0, 4)), thin = 1 - in(span(age, 5, 18));
            for (int i = 0; i < 3; i++) {
                V from = v(side * (1.5 - i * .2), 2.95 - i * .55, 1.5), to = v(-side * (1.2 + i * .2), 1.2 - i * .5, 1.7), bend = v(0, 2.1 - i * .55, 2.5);
                for (int k = 0; k < 5; k++) {
                    double a = k / 5.0, b = (k + 1) / 5.0; if (go < b - .1) continue;
                    V p = curve(from, bend, to, a), q = curve(from, bend, to, b); c.beam(i * 10 + k, hot, p, q, .12 * thin * Math.sin(Math.PI * (k + .7) / 5.4) + .01); c.beam(i * 10 + 5 + k, fire, p.add(v(0, -.05, .06)), q.add(v(0, -.05, .06)), .17 * thin * Math.sin(Math.PI * (k + .7) / 5.4) + .01);
                }
                if (age == 1) for (int k = 0; k < 4; k++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.FLAME, to.sub(from), .15), curve(from, bend, to, k / 4.0));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, 1.1f - .15f * nth); c.sound(Layer.IMPACT, "entity.blaze.hurt", .5f, .8f); c.sound(Layer.BODY, "entity.wolf_angry.growl", .6f, 1.2f - nth * .2f); }
        });
    }
    private static V curve(V a, V b, V c, double t) { return a.lerp(b, t).lerp(b.lerp(c, t), t); }

    /** Around the holder. */
    static Effect crustBreak(WeaponTheme theme, int hit, double radius) {
        Look crust = Look.block("blackstone"), glow = block(theme), fire = Look.block("fire"), hot = Look.block("shroomlight");
        return Clip.of(hit + 34, (age, c) -> {
            double gone = 1 - in(span(age, hit + 22, hit + 34)), t = age - hit;
            if (t < 0) { double a = 2.5 - 2.2 * in(span(age, hit - 6, hit)); V way = v(0, Math.sin(a), Math.cos(a)), hand = up(1.1); column(c, 0, Look.block("dark_oak_log"), hand, way, 2 * out(span(age, 0, 3)), .16, 0); box(c, 1, glow, hand.add(way.mul(2.2)), v(.8, .8, 1.2).mul(out(span(age, 0, 3))), orient(way, V.UP)); warn(c, 2, theme.color(0x48), radius * age / hit, 0); return; }
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6 + .13, far = radius * (i % 2 == 0 ? .45 : .8), up = swell(Math.min(.6, t / 10)) * gone; V out = VfxMath.polar(1, a, 0);
                if (t >= i % 2 * 2) box(c, i, crust, out.mul(far).add(up(.28 * up)), v(i % 2 == 0 ? 1.1 : 1.5, .35, 1.3).mul(gone), orient(V.UP.add(out.mul(-.9 * up)), out));
            }
            for (int i = 0; i < 6; i++) { double a = i * Math.PI / 3 + .4, go = out(span(t, 0, 5)); V end = VfxMath.polar(radius * go, a, .04); path(c, 12 + i * 3, i % 2 == 0 ? hot : glow, VfxMath.jagged(up(.04), end, 3, .35, c.seed() + i), .24 * gone + .01); }
            for (int i = 0; i < 12; i++) { double up = swell(span(t, 1 + i % 4, 16 + i % 5)) ; V at = VfxMath.polar(radius * (.3 + .6 * noise(c.seed(), i)), i * 2.4, 0); if (up > .05) c.model(30 + i, fire, at.add(up(.7 * up)), v(.7, 1.5 * up + .02, .7), Quat.axis(V.UP, i)); }
            if (t % 4 == 0 && t < 20) for (int i = 0; i < 5; i++) c.point(Layer.BODY, Paint.of(ParticleKind.LAVA), VfxMath.polar(radius * noise(c.seed() + age, i), i * 1.3 + age, .2));
            if (t == 0) { wave(c, Layer.IMPACT, ParticleKind.FLAME, up(.2), 26, .3); burst(c, Layer.IMPACT, ParticleKind.LARGE_SMOKE, up(.4), 14, .12); c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, .6f); c.sound(Layer.IMPACT, "entity.generic.explode", .7f, .7f); c.sound(Layer.BODY, "item.firecharge.use", 1, .5f); }
        });
    }

    static Effect goldFan(WeaponTheme theme, int pour, double range, double half) {
        Look hot = Look.block("shroomlight"), gold = block(theme), cold = Look.block("raw_gold_block");
        return Clip.of(pour + 46, (age, c) -> {
            double go = out(span(age, pour - 2, pour + 8)), gone = 1 - in(span(age, pour + 34, pour + 46)); boolean hard = age > pour + 14;
            for (int i = 0; i < 9; i++) for (int k = 0; k < 4; k++) {
                double a = (i - 4) / 4.0 * half, far = range * (k + .7) / 4; if (far > range * go + .3) continue;
                double wide = far * half * 2 / 8.2 + .12, wall = k == 3 && hard ? .35 * noise(c.seed(), i) : 0;
                box(c, i * 4 + k, hard ? (i + k) % 3 == 0 ? gold : cold : (i + k) % 2 == 0 ? hot : gold, VfxMath.polar(far, a, .05 + wall / 2 + .01 * (i % 2)), v(wide, .09 + wall, range / 4 + .1).mul(gone), Quat.axis(V.UP, a));
            }
            double stream = swell(span(age, 0, pour + 6)); for (int i = 0; i < 5; i++) { double t = (age * .2 + i / 5.0) % 1; cube(c, 36 + i, hot, v(0, 1.9 - 1.8 * t * t, .9 + 1.5 * t), .42 * stream, Quat.axis(v(1, 1, 0), age + i)); }
            column(c, 41, Look.block("iron_block"), v(-.1, 1.7, .4), v(.1, .25, 1), 1.2 * stream, .12, 0); cube(c, 42, gold, v(0, 2, 1.5), .55 * stream, Quat.axis(LEFT, .7 * stream));
            if (age == pour) { for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.LAVA), VfxMath.polar(range * noise(c.seed(), i), (noise(c.seed(), i + 20) - .5) * 2 * half, .2)); c.sound(Layer.IMPACT, "item.bucket.empty_lava", 1, .8f); c.sound(Layer.BODY, "entity.generic.burn", .6f, .7f); }
            if (age == pour + 15) { for (int i = 0; i < 12; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .05), VfxMath.polar(range * noise(c.seed(), i + 50), (noise(c.seed(), i + 70) - .5) * 2 * half, .2)); c.sound(Layer.IMPACT, "block.lava.extinguish", .8f, 1); c.sound(Layer.BODY, "block.metal.place", 1, .6f); }
        });
    }

    /** Around the target. The stamp comes first, the bill at the end. */
    static Effect taxBill(WeaponTheme theme, int stamp, int bill) {
        Look wood = Look.block("stripped_dark_oak_log"), red = Look.block("red_concrete"), paper = Look.block("smooth_sandstone"), coin = Look.item("gold_nugget");
        return Clip.of(bill + 26, (age, c) -> {
            double lift = age < stamp ? fall(age, stamp - 4, stamp, 2) : 2.4 * smooth(span(age, stamp + 4, stamp + 12)), shown = pop(span(age, 0, 4)) * (1 - span(age, stamp + 8, stamp + 13));
            V at = up(2.3 + lift); box(c, 0, red, at, v(1.6, .18, 1.6).mul(shown), Quat.IDENTITY); box(c, 1, block(theme), at.add(up(.28 * shown)), v(1.5, .4, 1.5).mul(shown), Quat.IDENTITY); column(c, 2, wood, at.add(up(.4 * shown)), V.UP, 1.1 * shown, .4, 0); cube(c, 3, wood, at.add(up(1.6 * shown)), .62 * shown, Quat.axis(V.UP, .78));
            double due = span(age, stamp, bill), open = age < stamp ? 0 : 1 - in(span(age, bill, bill + 8));
            if (open > 0 && age > stamp) {
                // The bill unrolls while the sum grows.
                double length = .4 + 2 * due, x = 1.25; box(c, 4, paper, v(x, 2.9 - length / 2, 0), v(.9 * open, length, .05), Quat.axis(V.UP, .25)); column(c, 5, wood, v(x - .55, 2.9, 0), LEFT, 1.1 * open, .13, 0);
                for (int i = 0; i < 8; i++) if (due > i / 8.0 + .03) box(c, 6 + i, i == 7 ? red : BLACK, v(x, 2.7 - i * .25, .04), v((.4 + .25 * noise(c.seed(), i)) * open, .07, .05), Quat.axis(V.UP, .25));
                if (age % 8 == 0 && age < bill) c.sound(Layer.BODY, "entity.villager.work_cartographer", .7f, .8f + .6f * (float) due);
            }
            mark(c, 14, theme.color(0x88), up(.06), 1.6 * Math.min(1, age / 6.0) * open, .3);
            for (int i = 0; i < 24; i++) { double t = span(age, bill - 5 + i * .35, bill + 2 + i * .35); if (age < bill - 5 + i * .35 || age > bill + 14 + i * .4) continue; V end = VfxMath.polar(1.3 * Math.sqrt(noise(c.seed(), i)), i * 2.4, .1 + i % 4 * .05); c.model(16 + i, i % 6 == 5 ? Look.item("emerald") : coin, end.add(up(5 * (1 - in(t)))), .6, t >= 1 ? flat(i) : Quat.axis(v(1, .5, 0), age * .5 + i)); }
            if (age == stamp) { burst(c, Layer.IMPACT, ParticleKind.CRIT, up(2), 10, .25); c.sound(Layer.IMPACT, "block.anvil.land", .6f, 1.4f); c.sound(Layer.IMPACT, "item.book.put", 1, .6f); }
            if (age == bill) { burst(c, Layer.IMPACT, ParticleKind.WAX_ON, up(1), 20, .4); c.sound(Layer.IMPACT, "block.chain.break", 1, 1.6f); c.sound(Layer.IMPACT, "entity.experience_orb.pickup", .8f, .6f); c.sound(Layer.IMPACT, "entity.player.attack.strong", 1, .7f); }
        });
    }

    static double charge(double age, int ticks, double length) { return -.8 + (length + .8) * smooth(span(age, 2, ticks)); }
    static Effect pointedCharge(WeaponTheme theme, int ticks, double length) {
        String[] colors = {"red_wool", "blue_wool", "purple_wool"};
        return Clip.of(ticks + 10, (age, c) -> {
            double size = 1.3 * pop(span(age, 0, 5)) * (1 - in(span(age, ticks, ticks + 10))); if (size < .05) return;
            for (int lane = -1; lane <= 1; lane++) {
                double z = charge(age - Math.abs(lane) * 1.5, ticks, length) + (age > ticks ? (age - ticks) * .1 : 0); V feet = v(lane * 2, .08 * Math.abs(Math.sin(age)), z), face = V.FORWARD.add(up(-.1)).unit(); int b = (lane + 1) * 16;
                V hand = armour(c, b, block(theme), Look.block(colors[lane + 1]), feet, V.FORWARD, size, v(.1, -.1, 1), Math.sin(age * 1.3));
                column(c, b + 10, Look.block("stripped_spruce_log"), hand.sub(face.mul(1)), face, 2.9 * size, .1, 0); spike(c, b + 11, Look.block("iron_block"), hand.add(face.mul(1.9 * size - .4)), face, .8 * size, .22 * size); box(c, b + 14, Look.block(colors[lane + 1]), feet.add(v(0, 1.05 * size, -.32 * size)), v(.62, 1.2, .07).mul(size), Quat.axis(LEFT, .35 + .15 * Math.sin(age)));
                if (age < ticks) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, v(0, .3, -1), .08), feet);
            }
            if (age < ticks && age % 3 == 0) c.soundAt(Layer.BODY, v(0, 1, charge(age, ticks, length)), "entity.iron_golem.step", .9f, 1.1f);
            if (age == 0) { c.sound(Layer.IMPACT, "item.goat_horn.sound.1", .5f, 1.1f); c.sound(Layer.BODY, "item.armor.equip_netherite", 1, .7f); }
        });
    }

    /** Around the target, looking at the holder. */
    static Effect reservedSeat(WeaponTheme theme, int sit, int curtain) {
        Look marble = block(theme), gold = Look.block("gold_block"), red = Look.block("red_wool");
        return Clip.of(curtain + 22, (age, c) -> {
            double gone = 1 - in(span(age, curtain + 12, curtain + 22)), slide = 5 * (1 - out(span(age, 0, sit))); V at = v(0, 0, -slide); Quat q = Quat.IDENTITY;
            box(c, 0, marble, at.add(up(.45 * gone)), v(1.3, .22, 1.2).mul(gone), q); box(c, 1, marble, at.add(v(0, 1.35 * gone, -.62)), v(1.3, 1.9, .2).mul(gone), q); box(c, 2, red, at.add(v(0, .6 * gone, .03)), v(1.05, .12, 1).mul(gone), q); box(c, 3, red, at.add(v(0, 1.35 * gone, -.53)), v(.9, 1.4, .1).mul(gone), q);
            for (int i = 0; i < 4; i++) { int s = i % 2 == 0 ? 1 : -1; if (i < 2) { column(c, 4 + i, gold, at.add(v(s * .6, 0, .5)), V.UP, 1.05 * gone, .14, 0); cube(c, 10 + i, gold, at.add(v(s * .6, 2.4 * gone, -.62)), .26 * gone, Quat.axis(v(1, 0, 1), .78)); box(c, 8 + i, marble, at.add(v(s * .6, 1 * gone, 0)), v(.16, .14, 1.15).mul(gone), q); } else column(c, 4 + i, gold, at.add(v(s * .6, 0, -.55)), V.UP, .5 * gone, .14, 0); }
            double frame = pop(span(age, sit, sit + 8)) * gone, drop = in(span(age, curtain - 5, curtain)); box(c, 12, gold, up(4.4 * frame), v(4.2, .2, .24).mul(frame), q);
            for (int i = 0; i < 12; i++) {
                double x = (i - 5.5) * .34, length = (.5 + 3.8 * drop) * frame, sway = .16 * Math.sin(i * 1.6 + age * .2); box(c, 13 + i, i % 2 == 0 ? red : Look.block("red_concrete"), v(x, 4.3 * frame - length / 2, 1.1 * drop + .2 + sway), v(.38, length, .14), q);
            }
            if (age == 0) c.sound(Layer.BODY, "block.grindstone.use", .8f, 1.3f); if (age == sit) { crumbs(c, "quartz_block", V.ZERO, .9, 8); c.sound(Layer.IMPACT, "block.wood.place", 1, .5f); c.sound(Layer.BODY, "entity.villager.yes", .5f, .8f); }
            if (age == curtain) { for (int i = -3; i <= 3; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, v(i * .3, .3, 1), .15), v(i * .6, .2, 1.3)); burst(c, Layer.IMPACT, ParticleKind.CRIT, up(1), 12, .3); c.sound(Layer.IMPACT, "entity.player.attack.knockback", 1, .6f); c.sound(Layer.IMPACT, "block.wool.break", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .4f, .9f); }
        });
    }

    /** Around the middle of the gate, seen by the holder. */
    static Effect fallingGate(WeaponTheme theme, int land, int ticks) {
        Look stone = block(theme), iron = Look.block("iron_bars"), dark = Look.block("polished_deepslate"), glow = Look.block("diamond_block");
        return Clip.of(land + ticks + 14, (age, c) -> {
            double gone = 1 - in(span(age, land + ticks, land + ticks + 14)), y = fall(age, 0, land, 11) - 3.6 * (1 - gone) + (age > land && age < land + 4 ? .05 * (age % 2) : 0); Quat q = Quat.IDENTITY;
            if (age < land) warn(c, 0, theme.accent(0x40), 2.4 * age / land, 0);
            for (int s = -1; s <= 1; s += 2) { int b = 2 + (s + 1) / 2 * 3; box(c, b, stone, v(s * 2.2, y + 1.7, 0), v(.7, 3.4, .9), q); box(c, b + 1, dark, v(s * 2.2, y + 3.6, 0), v(.95, .4, 1.15), q); spike(c, 26 + (s + 1) / 2 * 3, dark, v(s * 2.2, y + 3.7, 0), V.UP, .9, .5); box(c, b + 2, glow, v(s * 2.2, y + 2.3, -.46), v(.18, .7, .05), q); }
            box(c, 8, stone, v(0, y + 3.4, 0), v(3.8, .6, .75), q); c.model(9, Look.rune("NAMELESS", 0xFF000000 | theme.accent()), v(0, y + 3.22, -.4), .42, Quat.axis(V.UP, Math.PI));
            for (int i = 0; i < 9; i++) column(c, 10 + i, dark, v((i - 4) * .42, y, 0), V.UP, 3.2, .12, 0); for (int i = 0; i < 4; i++) box(c, 19 + i, dark, v(0, y + .5 + i * .8, 0), v(3.8, .12, .16), q);
            for (int i = 0; i < 3; i++) box(c, 23 + i, glow, v((i - 1) * .84, y + .08, 0), v(.14, .3, .14), Quat.axis(V.UP, .78));
            if (age > land && age < land + ticks && age % 10 == 0) for (int i = 0; i < 7; i++) c.point(Layer.OUTLINE, Paint.dust(theme.accent(), 1.1f), v((i - 3) * .6, .2 + 3 * noise(c.seed() + age, i), 0));
            shock(c, 32, dark, V.ZERO, 3.2, 12, span(age, land, land + 10));
            if (age == land) { for (int i = -3; i <= 3; i++) { crumbs(c, "deepslate", v(i * .7, 0, 0), .6, 4); c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, v(i * .2, .4, -1), .2), v(i * .7, .2, 0)); } c.sound(Layer.IMPACT, "block.iron_door.close", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .8f, .6f); c.sound(Layer.IMPACT, "block.anvil.land", .7f, .6f); }
            if (age == land + ticks) c.sound(Layer.BODY, "block.iron_door.open", .8f, .5f);
        });
    }
}
