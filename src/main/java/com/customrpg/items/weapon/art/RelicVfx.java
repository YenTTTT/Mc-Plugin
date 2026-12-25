package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of relics look like. Each people has a figure of its own; the larger figures stand in RelicBeasts. */
final class RelicVfx {
    private RelicVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }
    private static final String[] SNACKS = {"cookie", "cooked_porkchop", "bread", "baked_potato"};

    static Effect panFlip(WeaponTheme theme, int hit) {
        Look iron = Look.block("polished_blackstone"), inside = Look.block("gray_concrete");
        return Clip.of(hit + 24, (age, c) -> {
            double go = out(span(age, 1, hit + 1)), gone = 1 - in(span(age, hit + 8, hit + 15)), size = pop(span(age, 0, 4)) * gone;
            // The pan comes up from below and tips over backwards, as one does with a pancake.
            V center = v(0, .25 + 1.9 * go, 2.7 - .5 * go);
            Quat turn = Quat.axis(LEFT, -.9 * go);
            V up = turn.rotate(V.UP), back = turn.rotate(v(0, 0, -1));
            disc(c, 0, iron, center, up, 1.6 * size, .16, 0);
            disc(c, 4, inside, center.add(up.mul(.07)), up, 1.35 * size, .12, 0);
            column(c, 8, Look.block("stripped_dark_oak_log"), center.add(back.mul(1.5 * size)), back.add(up(.15)), 1.7 * size, .2, 0);
            for (int i = 0; i < 4; i++) {
                double t = span(age, hit + i, hit + 14 + i * 2);
                if (age < hit || t >= 1) continue;
                V at = v((i - 1.5) * .9, 1.6, 3).lerp(v(.3, 1, .9), in(t)).add(up(2.4 * swell(t)));
                c.model(9 + i, Look.item(SNACKS[i]), at, .65, Quat.axis(V.UP, age * .3 + i).mul(Quat.axis(LEFT, age * .25)));
            }
            shock(c, 14, Look.block("orange_stained_glass"), v(0, .1, 2.7), 2.6, 10, span(age, hit, hit + 9));
            if (age == hit) {
                for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.CRIT, v(jitter(c.seed(), i), 1.6, .5), .35), v(jitter(c.seed(), i) * 1.2, 1.5, 2.6));
                burst(c, Layer.BODY, ParticleKind.SMALL_FLAME, v(0, 1, 2.7), 12, .08);
                c.sound(Layer.IMPACT, "block.anvil.land", .8f, 1.7f); c.sound(Layer.IMPACT, "block.lantern.hit", 1, .5f);
            }
            if (age == hit + 14) c.sound(Layer.BODY, "entity.generic.eat", .8f, 1);
        });
    }

    /** Distance of the wall: it stands, then it walks. */
    static double wall(double age, int hold, double steps) { return 1.6 + steps * smooth(span(age, hold, hold + 8)); }
    static Effect shieldWall(WeaponTheme theme, int hold, double steps) {
        Look field = block(theme), rim = Look.block("iron_block"), gold = Look.block("gold_block");
        return Clip.of(hold + 20, (age, c) -> {
            double z = wall(age, hold, steps), gone = 1 - in(span(age, hold + 10, hold + 20));
            for (int i = 0; i < 7; i++) {
                double x = i - 3, up = pop(span(age, Math.abs(x), Math.abs(x) + 6)), bob = age > hold && age < hold + 8 ? .12 * Math.abs(Math.sin(age * .8)) : 0;
                V face = v(x * .12, 0, 1).unit(), at = v(x * 1.02, -.9 + 1.8 * up * gone + bob, z - .07 * x * x);
                Quat turn = orient(V.UP, face);
                shield(c, i * 5, field, rim, at, face, 1.65);
                box(c, i * 5 + 3, gold, at.add(up(.1)), v(.14, .95, .2), turn);
                box(c, i * 5 + 4, gold, at.add(up(.28)), v(.5, .14, .205), turn);
            }
            banner(c, 35, field, v(0, 0, z - .7), V.FORWARD, 3.3 * pop(span(age, 3, 11)) * gone, age);
            if (age == 2) {
                for (int i = -3; i <= 3; i++) crumbs(c, "dirt", v(i, 0, 1.6), .4, 3);
                c.sound(Layer.IMPACT, "item.shield.block", 1, .6f); c.sound(Layer.BODY, "item.armor.equip_iron", 1, .6f);
            }
            if (age == hold) c.sound(Layer.BODY, "item.goat_horn.sound.0", .5f, 1);
            if (age > hold && age < hold + 9 && age % 3 == 0) {
                for (int i = -3; i <= 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, V.UP, .04), v(i, .1, z));
                sound(c, Layer.BODY, "entity.iron_golem.step", v(0, 0, z), 1, .8);
            }
            if (age == hold + 4) {
                for (int i = -2; i <= 2; i++) burst(c, Layer.IMPACT, ParticleKind.CRIT, v(i, 1, z + .4), 4, .3);
                sound(c, Layer.IMPACT, "item.shield.block", v(0, 1, z), 1, .9); sound(c, Layer.IMPACT, "block.anvil.land", v(0, 1, z), .4, .9);
            }
        });
    }

    /** Moves with the arrow. */
    static Effect leafArrow(WeaponTheme theme, Anchor anchor) {
        Look wood = Look.block("pale_oak_planks"), leaf = block(theme), silver = Look.block("iron_block");
        return Clip.on(anchor, 40, 5, (age, closing, c) -> {
            double size = 1 - closing;
            arrow(c, 0, wood, silver, v(0, 0, .9), V.FORWARD, 2.2 * size);
            for (int i = 0; i < 12; i++) {
                double back = i * .22, a = age * .9 - i * .7 + i % 2 * Math.PI, wide = .3 + back * .28;
                box(c, 2 + i, i % 3 == 0 ? silver : leaf, v(Math.cos(a) * wide, Math.sin(a) * wide, .4 - back), v(.34, .05, .2).mul(size), Quat.axis(V.FORWARD, a).mul(Quat.axis(V.UP, .6)));
            }
            c.point(Layer.BODY, Paint.dust(theme.accent(), 1.2f), v(0, 0, -1));
            c.point(Layer.DECORATION, Paint.of(ParticleKind.PALE_LEAF), v(jitter(c.seed(), age) * .5, jitter(c.seed(), age + 50) * .5, -1.5));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.arrow.shoot", 1, .7f); c.sound(Layer.BODY, "block.azalea_leaves.break", 1, 1.3f); }
        });
    }
    /** Around the place it opened at. */
    static Effect leafStorm(WeaponTheme theme, double radius, int ticks) {
        Look leaf = block(theme), silver = Look.block("iron_block"), white = Look.block("cherry_leaves");
        return Clip.of(ticks + 8, (age, c) -> {
            double open = out(span(age, 0, 8)), gone = 1 - in(span(age, ticks, ticks + 8));
            for (int i = 0; i < 34; i++) {
                double h = noise(c.seed(), i), a = age * (.42 - .18 * h) + i * 2.4;
                V at = VfxMath.polar(radius * (.3 + .7 * h) * open, a, .25 + 3.2 * h * open + .15 * Math.sin(age * .3 + i));
                box(c, i, i % 5 == 0 ? silver : i % 5 == 1 ? white : leaf, at, v(.55, .06, .3).mul((.7 + .6 * noise(c.seed(), i + 90)) * gone), Quat.axis(V.UP, a).mul(Quat.axis(LEFT, .5 * Math.sin(age * .4 + i))));
            }
            if (age % 5 == 0 && age < ticks) {
                circle(c, Layer.OUTLINE, Paint.dust(theme.accent(), 1.2f), up(.15), V.UP, radius * open, 18, age * .2);
                c.sound(Layer.BODY, "entity.player.attack.sweep", .5f, 1.3f); c.sound(Layer.BODY, "block.cherry_leaves.break", .8f, 1.1f);
            }
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.PALE_LEAF, up(1), 16, .2); c.sound(Layer.IMPACT, "block.amethyst_block.break", .8f, 1.2f); }
        });
    }

    /** Around the place where it will stand. */
    static Effect fallingSpear(WeaponTheme theme, int land, int ticks, double radius) {
        Look gold = Look.block("gold_block"), marble = block(theme), light = Look.block("yellow_stained_glass"), core = Look.block("white_stained_glass");
        return Clip.of(land + ticks + 12, (age, c) -> {
            int beat = age - land;
            double gone = 1 - in(span(age, land + ticks, land + ticks + 12)), beam = beat < 0 ? .25 + .5 * in(span(age, 4, land)) : (1.5 - 1.15 * span(beat, 0, 8)) * gone;
            column(c, 0, light, V.ZERO, V.UP, 16, beam * 1.7, age * .03); column(c, 1, core, V.ZERO, V.UP, 16.1, beam, -age * .05);
            double y = fall(age, land - 8, land, 18) + .1;
            if (beat > -8) {
                column(c, 2, gold, up(y + 1), V.UP, 3.9 * gone, .16, 0);
                box(c, 3, marble, up(y + .55), v(.42, 1.2, .12).mul(gone), Quat.IDENTITY); box(c, 4, marble, up(y), v(.3, .3, .11).mul(gone), Quat.axis(V.FORWARD, Math.PI / 4));
                for (int s = -1; s <= 1; s += 2) for (int f = 0; f < 3; f++) column(c, 5 + (s + 1) / 2 * 3 + f, WHITE, up(y + 1.3 + f * .12), v(s, .9 - f * .45, 0), (1.5 - f * .3) * gone, .15, 0);
                cube(c, 11, gold, up(y + 4.9), .3 * gone, Quat.axis(v(1, 1, 0), age * .1));
            }
            if (beat < 0) warn(c, 12, theme.color(0x60), radius * age / land, age * .02);
            else {
                ring(c, 12, gold, up(.06), V.UP, radius * out(span(beat, 0, 6)), 12, .1 * gone, age * .01);
                for (int i = 0; i < 6; i++) column(c, 24 + i, WHITE, VfxMath.polar(radius, i * Math.PI / 3 + age * .01, 0), V.UP, .9 * gone * out(span(beat, 0, 8)), .12, .7);
                if (beat < ticks) shock(c, 30, core, V.ZERO, radius, 12, beat % 20 / 16.0);
            }
            if (beat >= 0 && beat < ticks && beat % 20 == 0) { wave(c, Layer.BODY, ParticleKind.END_ROD, up(.2), 14, .1); c.sound(Layer.BODY, "block.amethyst_block.chime", .9f, .8f + beat * .006f); }
            if (beat == 0) {
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, theme.accent()), up(1)); burst(c, Layer.IMPACT, ParticleKind.FIREWORK, up(.6), 20, .3); crumbs(c, "quartz_block", V.ZERO, 1.2, 12);
                c.sound(Layer.IMPACT, "item.trident.thunder", .5f, 1.6f); c.sound(Layer.IMPACT, "item.trident.hit_ground", 1, .6f);
            }
            if (age == 1) c.sound(Layer.BODY, "block.beacon.activate", .8f, 1.6f);
        });
    }

    /** Around the target. */
    static Effect ancestorsAnvil(WeaponTheme theme, int land, int first, int apart, double radius) {
        Look anvil = block(theme), copper = Look.block("cut_copper"), hot = Look.block("shroomlight");
        int end = first + apart * 2;
        return Clip.of(end + 18, (age, c) -> {
            double gone = 1 - in(span(age, end + 8, end + 18)), blows = Math.clamp((age - first) / (double) apart + 1, 0, 3);
            if (age < land) warn(c, 0, 0x60000000, 1.8 * age / land, 0);
            double y = fall(age, 1, land, 11) - (age >= land ? .14 * Math.floor(blows) : 0);
            V top = up(y + 2.3 * gone);
            c.model(2, anvil, up(y + 1.2 * gone), 2.4 * gone + .01, Quat.IDENTITY);
            for (int i = 0; i < 8; i++) {
                double lit = span(age, land + i, land + i + 4) * gone;
                if (lit > 0) c.model(3 + i, Look.rune("ANCESTOR".substring(i, i + 1), 0xFF000000 | (i % 2 == 0 ? theme.accent() : theme.color())), VfxMath.polar(2.2, i * Math.PI / 4, .9 + .1 * Math.sin(age * .2 + i)), .8 * lit, Quat.axis(V.UP, i * Math.PI / 4));
            }
            if (age > land && age < end + 8) {
                // One hammer, three blows; between them it bounces, as a hammer does that knows its work.
                double phase = blows - 1, part = phase - Math.floor(phase), a = phase >= 2 ? .5 * span(age, end, end + 4) : phase < 0 ? 1.7 * (1 - in(span(age, first - 6, first))) : 1.5 * swell(part);
                double shown = span(age, land, land + 4) * (1 - span(age, end + 4, end + 8));
                V hinge = v(2.9, y + 2.9, 0), arm = v(-Math.cos(a), Math.sin(a), 0), face = v(Math.sin(a), Math.cos(a), 0), head = hinge.add(arm.mul(2.75));
                column(c, 11, Look.block("stripped_spruce_log"), hinge, arm, 2.8 * shown, .2, 0);
                box(c, 12, copper, head, v(.85, 1.35, .85).mul(shown), orient(face, V.FORWARD)); box(c, 13, hot, head.sub(face.mul(.66)), v(.8, .1, .8).mul(shown), orient(face, V.FORWARD));
            }
            for (int i = 0; i < 3; i++) shock(c, 14 + i * 10, i % 2 == 0 ? copper : hot, V.ZERO, radius + i * .4, 10, span(age, first + apart * i, first + apart * i + 9));
            if (age == land) {
                burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, up(.3), 18, .25); crumbs(c, "stone", V.ZERO, 1.8, 14);
                c.sound(Layer.IMPACT, "block.anvil.land", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .4f, .7f);
            }
            for (int i = 0; i < 3; i++) if (age == first + apart * i) {
                for (int s = 0; s < 18; s++) { V way = scatter(c.seed() + i, s); c.point(Layer.IMPACT, Paint.spark(v(way.x(), Math.abs(way.y()) + .1, way.z())), top); }
                for (int s = 0; s < 6; s++) c.point(Layer.BODY, Paint.of(ParticleKind.LAVA), top);
                c.sound(Layer.IMPACT, "block.anvil.use", 1, .7f + i * .15f); c.sound(Layer.IMPACT, "block.smithing_table.use", 1, .7f);
            }
        });
    }

    /** Around the target, between both fists. */
    static Effect stoneClap(WeaponTheme theme, int shut, double radius) {
        Look stone = block(theme), dark = Look.block("polished_andesite"), moss = Look.block("moss_block"), glow = Look.block("verdant_froglight");
        return Clip.of(shut + 22, (age, c) -> {
            double up = pop(span(age, 0, 7)), g = up * (1 - in(span(age, shut + 10, shut + 22))), shake = age >= shut && age < shut + 5 ? (age & 1) == 0 ? .06 : -.06 : 0;
            double far = 1.25 + 3.9 * (1 - in(span(age, shut - 6, shut))) + .5 * out(span(age, shut + 2, shut + 10));
            if (g > .05) for (int s = -1; s <= 1; s += 2) {
                int base = (s + 1) / 2 * 12; V at = v(s * far, 1.55 + shake - 1.6 * (1 - up), 0);
                box(c, base, stone, at, v(1.5, 2.2, 2.1).mul(g), Quat.IDENTITY);
                box(c, base + 1, dark, at.add(v(s * 1.35, -.1, 0)), v(1.5, 1.35, 1.35).mul(g), Quat.axis(LEFT, .78));
                box(c, base + 2, moss, at.add(v(s * 1.35, .62, 0)), v(1.2, .3, 1.1).mul(g), Quat.axis(LEFT, .1));
                for (int f = 0; f < 4; f++) box(c, base + 3 + f, f % 2 == 0 ? stone : dark, at.add(v(-s * .62, .82 - f * .55, 0)), v(.85, .5, 2.35).mul(g), Quat.IDENTITY);
                box(c, base + 7, stone, at.add(v(-s * .3, 1.2, .2)), v(.7, .5, 1.2).mul(g), Quat.axis(V.UP, s * .4));
                for (int l = 0; l < 3; l++) box(c, base + 8 + l, glow, at.add(v(s * .2, .5 - l * .5, 1.04)), v(.5, .1, .1).mul(g), Quat.axis(V.FORWARD, l % 2 == 0 ? .8 : -.8));
            }
            if (age < shut) warn(c, 24, theme.accent(0x48), radius * age / shut, 0);
            shock(c, 26, dark, V.ZERO, radius + 1, 10, span(age, shut, shut + 10));
            if (age >= shut && g > .05) debris(c, 38, Look.block("cobblestone"), 8, up(1.6), .22, .42, age - shut, .34 * g);
            if (age == 2) { for (int s = -1; s <= 1; s += 2) crumbs(c, "stone", v(s * 5, 0, 0), 1.2, 10); c.sound(Layer.BODY, "block.grindstone.use", 1, .5f); }
            if (age == shut) {
                burst(c, Layer.IMPACT, ParticleKind.POOF, up(1.5), 22, .25); c.point(Layer.IMPACT, Paint.of(ParticleKind.EXPLOSION), up(1.5));
                c.sound(Layer.IMPACT, "entity.iron_golem.attack", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .8f, .6f); c.sound(Layer.BODY, "block.stone.break", 1, .5f);
            }
        });
    }

    /** Around the chest of the target. */
    static Effect fiveCuts(WeaponTheme theme, int first, int apart, int last) {
        Look violet = block(theme), dark = Look.block("purple_concrete"), shade = Look.block("black_stained_glass");
        return Clip.of(last + 16, (age, c) -> {
            for (int i = 0; i < 5; i++) {
                boolean end = i == 4; int at = end ? last : first + apart * i;
                double thin = 1 - in(span(age, at + 2, end ? last + 14 : at + 8)), go = out(span(age, at - 2, at + 2));
                if (age < at - 1 || thin <= 0) continue;
                double tilt = end ? 1.35 : i * 1.13 + .4, size = end ? 3.4 : 2.5;
                V along = v(Math.cos(tilt), Math.sin(tilt), i % 2 == 0 ? .35 : -.35).unit(), from = along.mul(-size), mid = from.lerp(from.lerp(along.mul(size), go), .5);
                Quat turn = orient(along, V.FORWARD);
                // Thick in the middle, gone at both ends.
                box(c, i * 3, end ? WHITE : violet, mid, v(.16 * thin, size * 2 * go, .16 * thin), turn);
                box(c, i * 3 + 1, dark, mid, v(.3 * thin, size * 1.4 * go, .1 * thin), turn);
                box(c, i * 3 + 2, violet, mid, v((end ? .7 : .42) * thin, size * .8 * go, .06 * thin), turn);
                if (age != at) continue;
                c.point(Layer.IMPACT, Paint.of(ParticleKind.SWEEP), V.ZERO);
                for (int k = 0; k < 8; k++) c.point(Layer.BODY, Paint.moving(ParticleKind.WITCH, along, .2 + k * .03), along.mul(k * .3 - 1));
                c.sound(Layer.IMPACT, "entity.player.attack.sweep", .8f, 1.1f + i * .15f);
                if (!end) continue;
                burst(c, Layer.IMPACT, ParticleKind.REVERSE_PORTAL, V.ZERO, 24, .4); c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, theme.accent()), V.ZERO);
                c.sound(Layer.IMPACT, "entity.player.attack.crit", 1, .6f); c.sound(Layer.IMPACT, "block.amethyst_cluster.break", 1, .6f);
            }
            // A shadow stands at each corner for a moment.
            for (int i = 0; i < 4; i++) {
                double life = 1 - Math.abs(age - first - apart * i) / 4.0; V at = VfxMath.polar(2.4, i * 2.513 + .4, 0);
                if (life <= 0) continue;
                column(c, 15 + i * 2, shade, at.sub(up(1)), V.UP, 1.5, .45 * life, 0); cube(c, 16 + i * 2, shade, at.add(up(.75)), .4 * life, Quat.IDENTITY);
            }
            if (age == 0) { burst(c, Layer.BODY, ParticleKind.SMOKE, V.ZERO, 10, .05); c.sound(Layer.BODY, "entity.illusioner.mirror_move", .8f, .8f); }
        });
    }

    /** Moves with the holder, who stands in it. */
    static Effect ferry(WeaponTheme theme, Anchor anchor, int ticks) {
        Look hull = Look.block("dark_prismarine"), trim = Look.block("warped_planks"), mist = Look.block("light_blue_stained_glass");
        return Clip.on(anchor, ticks + 10, 10, (age, closing, c) -> {
            double size = out(span(age, 0, 4)) * (1 - closing);
            if (size < .05) return;
            Quat turn = Quat.axis(LEFT, -.12 + .08 * Math.sin(age * .5));
            box(c, 0, hull, turn.rotate(v(0, .14, .2)), v(1.5, .2, 3.4).mul(size), turn);
            for (int s = -1; s <= 1; s += 2) {
                int b = 1 + (s + 1) / 2 * 4; Quat side = turn.mul(Quat.axis(V.FORWARD, -s * .35));
                box(c, b, hull, turn.rotate(v(s * .88, .48, 0)), v(.16, .75, 3.1).mul(size), side); box(c, b + 1, trim, turn.rotate(v(s * 1.02, .86, 0)), v(.2, .12, 3.3).mul(size), side);
                box(c, b + 2, hull, turn.rotate(v(s * .46, .6, 2)), v(.16, .8, 1.5).mul(size), turn.mul(Quat.axis(V.UP, -s * .68))); box(c, b + 3, hull, turn.rotate(v(s * .46, .55, -1.75)), v(.16, .7, 1.1).mul(size), turn.mul(Quat.axis(V.UP, s * .85)));
            }
            V stem = turn.rotate(v(0, .7, 2.6)), rise = v(0, 1, .35).unit(), hook = stem.add(rise.mul(1.85 * size));
            column(c, 9, trim, stem, rise, 1.9 * size, .18, 0); c.beam(10, trim, hook, hook.add(v(0, .1, .6 * size)), .13);
            lamp(c, 11, "soul_lantern", theme.accent(), hook.add(v(0, -.35, .62 * size)), .55 * size, .05);
            column(c, 14, Look.block("stripped_warped_stem"), v(-1.15, .2, -.9), v(-.35, 1, -.45 + .4 * Math.sin(age * .4)), 2.6 * size, .1, 0);
            for (int i = 0; i < 6; i++) {
                double back = (age * .5 + i * .7) % 4.2; int s = i % 2 == 0 ? 1 : -1;
                box(c, 15 + i, mist, v(s * (.9 + back * .35), .12, 1.6 - back), v(.4, .16, .9).mul(size * (1 - back / 4.5)), Quat.axis(V.UP, s * -.4));
            }
            c.point(Layer.BODY, Paint.of(ParticleKind.SCULK_SOUL), v(jitter(c.seed(), age), .3, -1.6)); c.point(Layer.BODY, Paint.moving(ParticleKind.SPLASH, V.UP, .1), v(jitter(c.seed(), age + 40) * 1.4, .2, 2));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.player.splash.high_speed", .6f, .7f); c.sound(Layer.BODY, "particle.soul_escape", 1, .6f); } else if (age % 5 == 0) c.sound(Layer.BODY, "entity.boat.paddle_water", 1, .7f);
        });
    }

    /** The axe moves with the holder; the drums stay where they rose. */
    static Effect warDrums(WeaponTheme theme, Anchor anchor, int apart, int beats, double radius) {
        Look shell = Look.block("red_terracotta"), skin = Look.block("stripped_birch_log"), band = Look.block("gold_block"), bone = Look.block("bone_block");
        int end = apart * beats;
        return Clip.on(anchor, end + 10, 8, (age, closing, c) -> {
            V home = c.local(anchor.start());
            double beat = age % apart, hit = age < apart ? 0 : 1 - span(beat, 0, 5), up = pop(span(age, 0, 8)) * (1 - closing), size = 1.25 * up * (1 + .12 * hit);
            if (up < .05) return;
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + .78; V at = home.add(VfxMath.polar(radius * .95, a, 0)), tilt = VfxMath.polar(-.35, a, 1).unit();
                for (int k = 0; k < 2; k++) {
                    column(c, i * 8 + k, shell, at, tilt, size, size * .78, k * Math.PI / 4); column(c, i * 8 + 2 + k, skin, at.add(tilt.mul(size)), tilt, .1, size * .84, k * Math.PI / 4);
                    column(c, i * 8 + 4 + k, band, at.add(tilt.mul(size * .46)), tilt, .14 * size, size * .9, k * Math.PI / 4);
                    V side = leftOf(VfxMath.polar(1, a, 0)).mul(k == 0 ? .5 : -.5);
                    double lift = age < 8 || age > end ? .8 : .25 + .8 * ((age / apart + k) % 2 == 0 ? span(beat, 0, apart) : 1 - in(span(beat, apart - 4, apart)));
                    column(c, i * 8 + 6 + k, bone, at.add(tilt.mul(size + .1 + lift * .5)).add(side), side.mul(1.4).add(up(lift)), .9 * up, .1, 0);
                }
            }
            double a = age * .63; V way = VfxMath.polar(1, a, 0), side = VfxMath.polar(1, a + Math.PI / 2, 0), head = way.mul(2.9).add(up(1.05));
            if (age > 5) {
                column(c, 32, Look.block("dark_oak_log"), way.mul(1.2).add(up(1.05)), way, 2 * up, .13, 0);
                box(c, 33, Look.block("netherite_block"), head.add(side.mul(.42)), v(.95, .12, .95).mul(up), Quat.look(way, V.UP)); box(c, 34, block(theme), head.add(side.mul(.95)), v(.16, .1, 1.5).mul(up), Quat.look(way, V.UP));
                if (age % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SWEEP), way.mul(2.3).add(up(1.05)));
            }
            if (age >= apart) shock(c, 35, band, V.ZERO, radius, 12, beat / apart);
            if (age == 0) c.sound(Layer.BODY, "item.goat_horn.sound.2", .5f, .8f);
            if (age < apart || beat != 0 || age > end) return;
            circle(c, Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "red_sandstone"), up(.1), V.UP, radius * .7, 18, 0);
            c.sound(Layer.IMPACT, "block.note_block.basedrum", 1, .5f); c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1, .7f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .7f, .7f);
        });
    }

    /** Around the holder; each goal is a way in the world to the chest of somebody who signed. */
    static Effect bindingContract(WeaponTheme theme, List<V> goals, int pull) {
        Look iron = Look.block("netherite_block");
        return Clip.of(pull + 14, (age, c) -> {
            double gone = 1 - in(span(age, pull + 5, pull + 14)), open = out(span(age, 0, 8));
            for (int i = 0; i < 2; i++) mark(c, i, i == 0 ? theme.color(0x88) : theme.accent(0x60), up(.05 + i * .02), 4.2 * open * gone, age * (i == 0 ? .02 : -.03));
            runes(c, 2, "SIGNHERE", 0xFF000000 | theme.accent(), up(.1), 1.9 * open, age * .02, .7 * gone + .01);
            ring(c, 10, block(theme), up(.07), V.UP, 2.4 * open, 8, .14 * gone, -age * .02);
            for (int i = 0; i < goals.size(); i++) {
                V end = c.local(c.origin().add(goals.get(i))), start = VfxMath.polar(1.2, Math.atan2(end.x(), end.z()), .1);
                double t = out(span(age, 4 + i, 10 + i)) * gone, tight = span(age, pull - 6, pull);
                if (t < .05) continue;
                V hook = start.lerp(end.lerp(start, .35 * in(span(age, pull, pull + 5))), t);
                chain(c, 18 + i * 6, start, hook, 6, .5 * (1 - tight), 1.1); cube(c, 42 + i, iron, hook, .34, Quat.axis(v(1, 1, 0), age * .2));
                if (age == 10 + i) { burst(c, Layer.IMPACT, ParticleKind.CRIT, end, 8, .25); sound(c, Layer.IMPACT, "block.chain.place", end, 1, .6); sound(c, Layer.BODY, "item.book.put", end, 1, .8); }
                if (age == pull) { burst(c, Layer.IMPACT, ParticleKind.DAMAGE, end, 6, .2); burst(c, Layer.IMPACT, ParticleKind.FLAME, end, 10, .12); }
            }
            if (age % 3 == 0 && age < pull) c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, V.UP, .05), VfxMath.polar(2.4, age, .1));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.vex.charge", .7f, .5f); c.sound(Layer.BODY, "item.firecharge.use", .8f, .6f); }
            if (age == pull) { c.sound(Layer.IMPACT, "block.chain.break", 1, .5f); c.sound(Layer.IMPACT, "entity.wither.hurt", .4f, .8f); }
        });
    }
}
