package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;


import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of relics look like. Each people has a figure of its own; the larger figures stand in RelicBeasts. */
final class RelicVfx {
    private RelicVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }
    private static final String[] SNACKS = {"cookie", "cooked_porkchop", "bread", "baked_potato"};
    static Effect panFlip(WeaponTheme theme, Anchor pan, int hit) {
        Look iron = Look.block("polished_blackstone"), inside = Look.block("gray_concrete");
        return Clip.of(hit + 24, (age, c) -> {
            double go = out(span(age, 1, hit + 1)), gone = pan.ended() ? 0 : 1 - in(span(age, hit + 8, hit + 15)), size = pop(span(age, 0, 4)) * gone;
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
    /** Chest high: whoever stands behind the wall looks over it. */
    static final double WALL = 1.25;
    static Effect shieldWall(WeaponTheme theme, Anchor standing, int hold, double steps) {
        Look field = block(theme), rim = Look.block("iron_block"), gold = Look.block("gold_block");
        return Clip.on(standing, hold + 21, 1, (age, closing, c) -> {
            if (standing.ended()) return;
            double z = wall(age, hold, steps), gone = 1 - in(span(age, hold + 10, hold + 20));
            for (int i = 0; i < 7; i++) {
                double x = i - 3, up = pop(span(age, Math.abs(x), Math.abs(x) + 6)), bob = age > hold && age < hold + 8 ? .12 * Math.abs(Math.sin(age * .8)) : 0;
                V face = v(x * .12, 0, 1).unit(), at = v(x * 1.02, -.7 + 1.35 * up * gone + bob, z - .07 * x * x);
                Quat turn = orient(V.UP, face);
                shield(c, i * 5, field, rim, at, face, WALL);
                box(c, i * 5 + 3, gold, at.add(up(.08)), v(.12, .72, .16), turn);
                box(c, i * 5 + 4, gold, at.add(up(.21)), v(.38, .12, .165), turn);
            }
            banner(c, 35, field, v(3.3, 0, z - .9), V.FORWARD, 3.3 * pop(span(age, 3, 11)) * gone, age);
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
    /** Around the anchor, which the wind may carry on. */
    static Effect leafStorm(WeaponTheme theme, Anchor middle, double radius) {
        Look leaf = block(theme), silver = Look.block("iron_block"), white = Look.block("cherry_leaves");
        return Clip.on(middle, 100, 8, (age, closing, c) -> {
            double open = out(span(age, 0, 8)), gone = 1 - in(closing);
            for (int i = 0; i < 34; i++) {
                double h = noise(c.seed(), i), a = age * (.42 - .18 * h) + i * 2.4;
                V at = VfxMath.polar(radius * (.3 + .7 * h) * open, a, .25 + 3.2 * h * open + .15 * Math.sin(age * .3 + i));
                box(c, i, i % 5 == 0 ? silver : i % 5 == 1 ? white : leaf, at, v(.55, .06, .3).mul((.7 + .6 * noise(c.seed(), i + 90)) * gone), Quat.axis(V.UP, a).mul(Quat.axis(LEFT, .5 * Math.sin(age * .4 + i))));
            }
            if (age % 5 == 0 && closing == 0) {
                circle(c, Layer.OUTLINE, Paint.dust(theme.accent(), 1.2f), up(.15), V.UP, radius * open, 18, age * .2);
                c.sound(Layer.BODY, "entity.player.attack.sweep", .5f, 1.3f); c.sound(Layer.BODY, "block.cherry_leaves.break", .8f, 1.1f);
            }
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.PALE_LEAF, up(1), 16, .2); c.sound(Layer.IMPACT, "block.amethyst_block.break", .8f, 1.2f); }
        });
    }
    /** Around the place where it will stand. */
    static Effect fallingSpear(WeaponTheme theme, Anchor standing, int land, int ticks, double radius) {
        Look gold = Look.block("gold_block"), marble = block(theme), light = Look.block("yellow_stained_glass"), core = Look.block("white_stained_glass");
        return Clip.on(standing, land + ticks + 12, 12, (age, closing, c) -> {
            int beat = age - land; boolean stands = !standing.ended();
            double gone = 1 - in(closing), beam = beat < 0 ? .25 + .5 * in(span(age, 4, land)) : (1.5 - 1.15 * span(beat, 0, 8)) * gone;
            column(c, 0, light, V.ZERO, V.UP, 16, beam * 1.7, age * .03); column(c, 1, core, V.ZERO, V.UP, 16.1, beam, -age * .05);
            double y = fall(age, land - 8, land, 18) + .1;
            if (beat > -8 && stands) {
                column(c, 2, gold, up(y + 1), V.UP, 3.9 * gone, .16, 0);
                box(c, 3, marble, up(y + .55), v(.42, 1.2, .12).mul(gone), Quat.IDENTITY); box(c, 4, marble, up(y), v(.3, .3, .11).mul(gone), Quat.axis(V.FORWARD, Math.PI / 4));
                for (int s = -1; s <= 1; s += 2) for (int f = 0; f < 3; f++) column(c, 5 + (s + 1) / 2 * 3 + f, WHITE, up(y + 1.3 + f * .12), v(s, .9 - f * .45, 0), (1.5 - f * .3) * gone, .15, 0);
                cube(c, 11, gold, up(y + 4.9), .3 * gone, Quat.axis(v(1, 1, 0), age * .1));
            }
            if (beat < 0) warn(c, 12, theme.color(0x60), radius * age / land, age * .02);
            else {
                ring(c, 12, gold, up(.06), V.UP, radius * out(span(beat, 0, 6)), 12, .1 * gone, age * .01);
                for (int i = 0; i < 6; i++) column(c, 24 + i, WHITE, VfxMath.polar(radius, i * Math.PI / 3 + age * .01, 0), V.UP, .9 * gone * out(span(beat, 0, 8)), .12, .7);
                if (stands) shock(c, 30, core, V.ZERO, radius, 12, beat % 20 / 16.0);
            }
            if (beat >= 0 && beat < ticks && stands && beat % 20 == 0) { wave(c, Layer.BODY, ParticleKind.END_ROD, up(.2), 14, .1); c.sound(Layer.BODY, "block.amethyst_block.chime", .9f, .8f + beat * .006f); }
            if (beat == 0) {
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, theme.accent()), up(1)); burst(c, Layer.IMPACT, ParticleKind.FIREWORK, up(.6), 20, .3); crumbs(c, "quartz_block", V.ZERO, 1.2, 12);
                c.sound(Layer.IMPACT, "item.trident.thunder", .5f, 1.6f); c.sound(Layer.IMPACT, "item.trident.hit_ground", 1, .6f);
            }
            if (age == 1) c.sound(Layer.BODY, "block.beacon.activate", .8f, 1.6f);
        });
    }
    /** Around the target. */
    static Effect ancestorsAnvil(WeaponTheme theme, Anchor standing, int land, int first, int apart, double radius) {
        Look anvil = block(theme), copper = Look.block("cut_copper"), hot = Look.block("shroomlight");
        int end = first + apart * 2;
        return Clip.on(standing, 300, 10, (age, closing, c) -> {
            double gone = 1 - in(closing), blows = Math.clamp((age - first) / (double) apart + 1, 0, 3);
            if (age < land) warn(c, 0, 0x60000000, 1.8 * age / land, 0);
            double y = fall(age, 1, land, 11) - (age >= land ? .14 * Math.floor(blows) + .1 * standing.phase : 0);
            // While he listens for more, the anvil is only half as big: whoever stands there has to be seen.
            double less = 1 - .5 * smooth(span(age, end + 1, end + 8)), size = less * gone; V top = up((y + 2.3) * size);
            c.model(2, anvil, up((y + 1.2) * size), 2.4 * size + .01, Quat.IDENTITY);
            for (int i = 0; i < 8; i++) {
                double lit = span(age, land + i, land + i + 4) * gone;
                if (lit > 0) c.model(3 + i, Look.rune("ANCESTOR".substring(i, i + 1), 0xFF000000 | (i % 2 == 0 ? theme.accent() : theme.color())), VfxMath.polar(2.2 * less, i * Math.PI / 4, less * (.9 + .1 * Math.sin(age * .2 + i))), .8 * less * lit, Quat.axis(V.UP, i * Math.PI / 4));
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
    static Effect stoneClap(WeaponTheme theme, Anchor fists, int shut, double radius) {
        Look stone = block(theme), dark = Look.block("polished_andesite"), moss = Look.block("moss_block"), glow = Look.block("verdant_froglight");
        return Clip.of(shut + 22, (age, c) -> {
            double up = pop(span(age, 0, 7)), g = fists.ended() ? 0 : up * (1 - in(span(age, shut + 10, shut + 22))), shake = age >= shut && age < shut + 5 ? (age & 1) == 0 ? .06 : -.06 : 0;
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
}
