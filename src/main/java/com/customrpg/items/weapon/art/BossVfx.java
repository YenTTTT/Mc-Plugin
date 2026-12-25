package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of boss weapons look like. Distances are in blocks in front of the holder unless a comment names another origin. */
final class BossVfx {
    private BossVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }

    /** Angle of a wide cut that arrives in its middle at the tick. */
    private static double swing(double age, double hit, double half) { return -half + 2 * half * smooth(span(age, hit - 4, hit + 3)); }
    static Effect emptyCopy(WeaponTheme theme, int first, int second) {
        Look metal = Look.block("iron_block"), trim = Look.block("polished_deepslate"), air = Look.sheet(theme.accent(0x90));
        return Clip.of(second + 16, (age, c) -> {
            double thin = 1 - span(age, first, first + 6);
            if (age >= first - 2 && thin > 0) crescent(c, 0, WHITE, up(1.1), VfxMath.rotate(V.UP, V.FORWARD, .25), V.FORWARD, 2.6, 120 * out(span(age, first - 2, first + 1)), 8, .42 * thin);
            double there = pop(span(age, first - 2, first + 4)) * (1 - in(span(age, second + 8, second + 16)));
            if (there > .05) {
                double a = swing(age, second, 1.75);
                V feet = v(1.25, 0, -1.3 + .9 * smooth(span(age, first, second))), way = VfxMath.polar(1, age < second - 4 ? 1.75 : -a, age < second - 4 ? .5 : -.12);
                V grip = armour(c, 8, metal, trim, feet, V.FORWARD, 1.5 * there, way, .25);
                sword(c, 18, new Blade(metal, WHITE, trim, BLACK), grip, way, V.UP, 2.9 * there);
            }
            double wide = 1 - in(span(age, second + 1, second + 10));
            if (age >= second - 2 && wide > 0) crescent(c, 24, block(theme), v(.6, 1.35, -.2), VfxMath.rotate(V.UP, V.FORWARD, -.22), V.FORWARD, 4, 150 * out(span(age, second - 2, second + 2)), 10, .95 * wide);
            if (age == first) { c.point(Layer.IMPACT, Paint.of(ParticleKind.SWEEP), v(0, 1.1, 2)); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .8f, 1.1f); c.sound(Layer.BODY, "item.armor.equip_iron", .8f, .6f); }
            if (age == second) { for (int i = -1; i <= 1; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.SWEEP), v(i * 1.8, 1.2, 3)); c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .55f); c.sound(Layer.BODY, "block.anvil.land", .35f, .7f); }
            if (age == second + 8) { burst(c, Layer.DECORATION, ParticleKind.WHITE_SMOKE, v(1.2, 1.4, -.4), 14, .06); c.sound(Layer.BODY, "item.armor.equip_chain", .7f, .5f); }
        });
    }

    /** Out and back: how far the stone is at a tick. */
    static double roll(double age, int ticks, double length) { double t = age / ticks; return .8 + (length - .8) * (t < .5 ? out(t * 2) : 1 - in(t * 2 - 1)); }
    static Effect rollingStone(WeaponTheme theme, int ticks, double length) {
        Look stone = block(theme), dark = Look.block("polished_andesite");
        return Clip.of(ticks + 10, (age, c) -> {
            double size = 1.15 * out(span(age, 0, 4)) * (1 - in(span(age, ticks, ticks + 8))), far = roll(Math.min(age, ticks), ticks, length), spin = far / 1.15;
            V at = v(.05 * Math.sin(age), size, far);
            disc(c, 0, stone, at, LEFT, size, .62, spin);
            disc(c, 4, dark, at, LEFT, size * .62, .7, spin);
            box(c, 8, Look.block("stripped_oak_log"), at, v(1.1, .26, .26).mul(size), Quat.axis(LEFT, spin));
            for (int i = 0; i < 4; i++) box(c, 9 + i, dark, at, v(.68, size * 1.7, .09), Quat.axis(LEFT, spin + i * Math.PI / 4));
            double furthest = age * 2 >= ticks ? length : far;
            for (int i = 0; i < 8; i++) {
                double z = 1 + i * (length - 1) / 7;
                if (z < furthest) box(c, 14 + i, DUST, v(jitter(c.seed(), i) * .1, .02, z), v(.55, .06, 1.1).mul(1 - in(span(age, ticks, ticks + 10))), Quat.axis(V.UP, jitter(c.seed(), i + 9) * .15));
            }
            if (age < ticks) {
                crumbs(c, "dirt", v(0, 0, far), .6, 4);
                c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, v(jitter(c.seed(), age), .4, age * 2 < ticks ? -1 : 1), .08), v(0, .2, far));
                if (age % 4 == 0) sound(c, Layer.BODY, "block.grindstone.use", at, .7f, .6f + .02f * age);
            }
            if (age * 2 == ticks) { burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 12, .3); sound(c, Layer.IMPACT, "block.stone.break", at, 1, .5f); }
        });
    }

    /** Around the place it rains on. */
    static Effect seedRain(WeaponTheme theme, double radius, int first, int apart, int pulses, int hold) {
        Look root = block(theme), seed = Look.item("mangrove_propagule");
        int last = first + apart * (pulses - 1);
        return Clip.of(last + hold + 10, (age, c) -> {
            double gone = 1 - in(span(age, last + hold, last + hold + 10));
            warn(c, 0, 0x50000000 | 0x3D5222, radius * out(span(age, 0, 6)) * gone, age * .01);
            for (int i = 0; i < 15; i++) {
                double land = first + apart * (i % pulses) + 2 * jitter(c.seed(), i + 60);
                V at = VfxMath.polar(radius * Math.sqrt((i + .5) / 15) * .95, i * 2.4, 0);
                if (age < land) { if (age > land - 9) c.model(2 + i * 3, seed, at.add(up(.4 + fall(age, land - 9, land, 10))), 1.1, orient(DOWN, VfxMath.polar(1, age * .6 + i, 0))); continue; }
                double grow = out(span(age, land, land + 6)) * gone, curl = .9 * Math.sin(i * 1.7);
                spike(c, 2 + i * 3, root, at, v(Math.sin(i * 2.4 + curl) * .55, 1, Math.cos(i * 2.4 + curl) * .55), (1.7 + noise(c.seed(), i)) * grow, .34);
            }
            for (int p = 0; p < pulses; p++) if (age == first + apart * p) {
                wave(c, Layer.IMPACT, ParticleKind.CRIMSON_SPORE, up(.2), 10, .15); crumbs(c, "rooted_dirt", V.ZERO, radius, 14); dust(c, Layer.BODY, theme.accent(), up(.8), radius * .7, 10, age);
                c.sound(Layer.IMPACT, "block.mangrove_roots.break", .9f, .6f + p * .1f); c.sound(Layer.BODY, "entity.warden.heartbeat", .8f, .8f + p * .15f);
            }
        });
    }

    /** Around the foot of the tree. */
    static Effect youngTree(WeaponTheme theme, double radius, int ticks) {
        Look bark = Look.block("pale_oak_log"), leaves = block(theme), bloom = Look.block("flowering_azalea_leaves");
        return Clip.of(ticks + 14, (age, c) -> {
            double grow = pop(span(age, 0, 14)), gone = 1 - in(span(age, ticks, ticks + 14)), tall = 3.6 * grow * gone;
            V knee = v(.25, tall * .5, .1), top = v(-.1, tall, 0);
            if (tall > .1) { c.beam(0, bark, V.ZERO, knee, .42 * gone); c.beam(1, bark, knee, top, .32 * gone); }
            for (int i = 0; i < 5; i++) {
                double open = out(span(age, 8 + i, 18 + i)) * gone; V from = V.ZERO.lerp(top, .62 + .07 * i), tip = from.add(VfxMath.polar(radius * .5 * open, i * 2.4 + .3, .9 * open));
                if (open > .05) { c.beam(2 + i, bark, from, tip, .14); spike(c, 7 + i * 3, bark, V.ZERO, VfxMath.polar(1, i * 1.26, .25), 1.1 * grow * gone, .24); }
            }
            for (int i = 0; i < 18; i++) {
                double open = pop(span(age, 10 + i * .5, 19 + i * .5)) * gone, a = i * 2.4; V at = VfxMath.polar(radius * .62 * Math.sqrt((i + .5) / 18), a, 4 - .9 * i / 18.0 + .07 * Math.sin(age * .08 + i));
                cube(c, 22 + i, i % 5 == 4 ? bloom : leaves, at, (1.15 - .02 * i) * open, Quat.axis(V.UP, a));
            }
            warn(c, 40, theme.color(0x38), radius * out(span(age, 4, 16)) * gone, age * .012);
            if (age > 14 && age < ticks && age % 3 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.PALE_LEAF), VfxMath.polar(radius * .7 * noise(c.seed(), age), age, 3.3));
            if (age > 14 && age < ticks && age % 10 == 0) circle(c, Layer.OUTLINE, Paint.dust(theme.color(), 1), up(.15), V.UP, radius, 18, age * .05);
            if (age == 0) { crumbs(c, "dirt", V.ZERO, 1, 14); c.sound(Layer.IMPACT, "block.rooted_dirt.break", 1, .6f); c.sound(Layer.BODY, "block.wood.place", 1, .5f); }
            if (age == 12) { c.sound(Layer.IMPACT, "block.azalea_leaves.place", 1, .7f); c.sound(Layer.BODY, "block.amethyst_block.chime", .6f, .8f); burst(c, Layer.BODY, ParticleKind.CHERRY, up(3.6), 14, .1); }
            if (age == ticks) c.sound(Layer.BODY, "block.azalea_leaves.break", 1, .6f);
        });
    }

    /** Around the target. */
    static Effect greatBell(WeaponTheme theme, int drop, int strike, int echo, double radius) {
        Look metal = block(theme), trim = Look.block("raw_gold_block");
        return Clip.of(echo + 18, (age, c) -> {
            double gone = 1 - in(span(age, echo + 6, echo + 18)), size = 3.6 * gone;
            if (age < drop) warn(c, 0, 0x60000000, 2 * age / drop, 0);
            double swing = age < strike ? .06 * Math.sin(age * 1.4) * (1 - span(age, drop, strike)) : .3 * Math.sin((age - strike) * .5) * Math.exp(-(age - strike) * .08);
            bell(c, 2, metal, trim, up(fall(age, 2, drop, 10) + size * 1.02), size, swing);
            if (age >= strike - 9 && age < strike + 8) {
                // The hammer comes in from the holder's left and stops dead at the metal.
                double a = age < strike ? 1.9 * (1 - in(span(age, strike - 7, strike))) : .25 * out(span(age, strike, strike + 4)), shown = Math.min(out(span(age, strike - 9, strike - 5)), 1 - span(age, strike + 4, strike + 8));
                V hinge = v(2.2, 4.6, 0), arm = v(Math.sin(a), -Math.cos(a), 0); double length = 3.1 * shown;
                column(c, 8, Look.block("dark_oak_log"), hinge, arm, length, .2, 0);
                if (shown > .05) box(c, 9, Look.block("iron_block"), hinge.add(arm.mul(length)), v(1.4, .8, .8).mul(shown), orient(arm, V.FORWARD));
            }
            shock(c, 10, metal, up(0), 2.6, 10, span(age, drop, drop + 8));
            for (int wave = 0; wave < 2; wave++) { int at = wave == 0 ? strike : echo; shock(c, 20 + wave * 12, Look.block("yellow_stained_glass"), up(1.2), radius, 12, span(age, at, at + 12)); }
            if (age == drop) { crumbs(c, "stone", V.ZERO, 2, 16); burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, up(.2), 14, .2); c.sound(Layer.IMPACT, "block.anvil.land", 1, .5f); }
            if (age == strike || age == echo) {
                circle(c, Layer.IMPACT, Paint.of(ParticleKind.NOTE), up(2), V.UP, 2.4, 8, age); burst(c, Layer.IMPACT, ParticleKind.WAX_ON, up(1.8), 12, .4);
                c.sound(Layer.IMPACT, "block.bell.use", 1, age == strike ? .5f : .6f); c.sound(Layer.BODY, "block.bell.resonate", age == strike ? 1 : .6f, .6f);
            }
        });
    }

    /** From one target to the next. The goal is a way in the world from where it starts. */
    static Effect clapperJump(WeaponTheme theme, V goal, int ticks, int step) {
        Look metal = block(theme), rod = Look.block("copper_block");
        return Clip.of(ticks + 10, (age, c) -> {
            V end = c.local(c.origin().add(goal)); double t = age / (double) ticks;
            V at = end.mul(Math.min(1, t)).add(up(1.1 * swell(Math.min(1, t)))), way = end.add(up(3 * Math.cos(Math.PI * Math.min(1, t)))).unit();
            if (age <= ticks) {
                column(c, 0, rod, at.sub(way.mul(1.5)), way, 1.4, .13, 0);
                for (int i = 0; i < 2; i++) cube(c, 1 + i, metal, at, .5 - i * .04, orient(way, V.UP).mul(Quat.axis(V.UP, age * .5 + i * Math.PI / 4)));
                for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.dust(theme.accent(), 1.3f), at.sub(way.mul(i * .4)));
            } else ring(c, 4, metal, end, V.UP, .4 + 2 * out(span(age, ticks, ticks + 9)), 10, .13 * (1 - span(age, ticks, ticks + 10)), age * .1);
            if (age == ticks) {
                for (int i = 0; i < 3; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.NOTE), end.add(v((i - 1) * .5, .7, 0)));
                burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, end, 10, .2); sound(c, Layer.IMPACT, "block.note_block.bell", end, 1, (float) Math.pow(2, -.7 + step * .24)); sound(c, Layer.BODY, "block.bell.use", end, .5f, .8f + step * .15f);
            }
        });
    }

    /** Around the target. */
    static Effect sentence(WeaponTheme theme, int ready, int blow) {
        Look paper = Look.block("smooth_sandstone"), steel = Look.block("netherite_block"), edge = block(theme);
        String letters = "IVDEXREGNVM";
        return Clip.of(blow + 18, (age, c) -> {
            double gone = 1 - in(span(age, blow + 6, blow + 18));
            for (int i = 0; i < 16; i++) {
                double shown = out(span(age, i * ready / 18.0, i * ready / 18.0 + 4)) * gone; if (shown < .05) continue;
                double torn = age <= blow ? 0 : out(span(age, blow, blow + 12)), a = i * .56, side = i % 2 == 0 ? 1 : -1;
                V out = VfxMath.polar(1, a, 0), at = out.mul(1.55 + torn * 1.6).add(up(.35 + i * .125 + torn * .4 * side - torn * torn * .5));
                Quat turn = orient(V.UP, out).mul(Quat.axis(LEFT, torn * side * 1.6));
                box(c, i, paper, at, v(.92 * shown, .66, .04), turn);
                if (i >= 2 && i < 13) c.model(16 + i, Look.rune(letters.substring(i - 2, i - 1), 0xFF000000 | 0x7A1010), at.add(turn.rotate(v(0, -.28, .05))), .55 * shown, turn);
            }
            if (age > 4) {
                double high = age < blow - 4 ? 5.2 + .3 * span(age, 4, blow) : 5.5 - 4.4 * in(span(age, blow - 4, blow)), size = pop(span(age, 5, 13)) * gone;
                V mid = up(high + .2);
                box(c, 30, steel, mid.add(up(.75 * size)), v(2.9, 1.1, .16).mul(size), Quat.IDENTITY);
                box(c, 31, edge, mid.add(up(.12 * size)), v(2.95, .5, .12).mul(size), Quat.axis(V.FORWARD, .16));
                box(c, 32, WHITE, mid.sub(up(.16 * size)), v(2.9, .14, .07).mul(size), Quat.axis(V.FORWARD, .16));
                for (int s = -1; s <= 1; s += 2) chain(c, 33 + (s + 1) * 2, mid.add(v(s * size, 1.3 * size, 0)), v(s, high + 4.4, 0), 4, 0, .5 * size);
            }
            shock(c, 41, edge, V.ZERO, 2.8, 7, span(age, blow, blow + 9));
            if (age < ready && age % 4 == 0) c.sound(Layer.BODY, "item.book.page_turn", 1, .6f + age * .03f);
            if (age == ready) c.sound(Layer.BODY, "block.chain.break", 1, .5f);
            if (age == blow) {
                burst(c, Layer.IMPACT, ParticleKind.SOUL, up(1), 14, .15); for (int i = 0; i < 3; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.SWEEP), v(i - 1, 1, 0)); crumbs(c, "bone_block", up(.8), 1.4, 16);
                c.sound(Layer.IMPACT, "block.anvil.place", 1, .5f); c.sound(Layer.IMPACT, "entity.player.attack.crit", 1, .5f);
            }
        });
    }

    /** At the target, looking away from the holder: the door stands behind it. */
    static Effect tombDoor(WeaponTheme theme, int open, int slam) {
        Look stone = Look.block("chiseled_polished_blackstone"), gold = block(theme), skin = Look.block("calcite"), key = Look.item("trial_key");
        return Clip.of(slam + 16, (age, c) -> {
            double rise = out(span(age, 2, 9)) * (1 - in(span(age, slam + 6, slam + 16))), h = 3.5 * rise, z = 1.6;
            if (age < 9) c.model(0, key, v(0, 2.9, 0), 1.3 * Math.min(1, age / 2.0) * (1 - span(age, 7, 9)) + .01, Quat.axis(V.UP, Math.PI).mul(Quat.axis(V.FORWARD, Math.PI / 4 + 1.57 * smooth(span(age, 2, 7)))));
            double wide = age < slam - 3 ? 1.9 * out(span(age, open - 4, open + 3)) : 1.9 * (1 - in(span(age, slam - 3, slam)));
            if (h > .1) {
                for (int s = -1; s <= 1; s += 2) {
                    box(c, s < 0 ? 1 : 2, gold, v(s * 1.4, h / 2, z), v(.45, h, .6), Quat.IDENTITY);
                    Quat turn = Quat.axis(V.UP, s * -(Math.PI - wide)); V hinge = v(s * 1.18, h / 2, z - .1);
                    box(c, s < 0 ? 3 : 4, stone, hinge.add(turn.rotate(v(s * .58, 0, 0))), v(1.16, h * .94, .18), turn);
                    box(c, s < 0 ? 5 : 6, gold, hinge.add(turn.rotate(v(s * .95, 0, 0))), v(.14, .5, .3), turn);
                }
                box(c, 7, gold, v(0, h + .2, z), v(3.5, .5, .7), Quat.IDENTITY);
                box(c, 8, BLACK, v(0, h / 2, z + .25), v(2.4, h, .1), Quat.IDENTITY);
                c.model(9, Look.rune("XIII", 0xFF000000 | theme.accent()), v(0, h + .02, z - .37), .5 * rise + .01, Quat.axis(V.UP, Math.PI));
            }
            for (int i = 0; i < 4; i++) {
                double out = out(span(age, open + i * 2, open + 7 + i * 2)) * (1 - in(span(age, slam - 5, slam - 1))), pull = .25 * Math.sin(age * .5 + i); if (out < .05) continue;
                V from = v((i - 1.5) * .5, .7 + i % 2 * 1.1, z + .2), to = v((i - 1.5) * .3, .9 + i % 2 * .5, .35 + pull);
                hand(c, 10 + i * 6, skin, from.lerp(to, out - .55).add(v(0, 0, .1)), to.sub(from), i % 2 == 0 ? V.UP : DOWN, 1.05 * Math.min(1, out + .3), .5 + .5 * span(age, open + 8, open + 14));
            }
            if (age > open && age < slam) for (int i = 0; i < 2; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.SCULK_SOUL, V.FORWARD, .12), v(jitter(c.seed() + age, i) * 1.5, 1 + jitter(c.seed() + age, i + 4), -1));
            if (age == 2) { crumbs(c, "blackstone", v(0, 0, z), 1.6, 12); c.sound(Layer.BODY, "block.vault.insert_item", 1, .6f); }
            if (age == open - 4) { c.sound(Layer.IMPACT, "block.iron_door.open", 1, .5f); c.sound(Layer.BODY, "entity.warden.ambient", .5f, .6f); }
            if (age == slam) { burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, v(0, 1, z - .4), 20, .25); wave(c, Layer.IMPACT, ParticleKind.SOUL, v(0, .2, z), 10, .1); c.sound(Layer.IMPACT, "block.iron_door.close", 1, .5f); c.sound(Layer.IMPACT, "entity.zombie.break_wooden_door", .5f, .6f); }
        });
    }

    /** Where the holder lands. */
    static Effect arenaLeap(WeaponTheme theme, int land, double radius) {
        Look sand = Look.block("red_sand"), rock = block(theme);
        return Clip.of(land + 24, (age, c) -> {
            if (age < land) warn(c, 0, 0x50000000, radius * .9 * age / land, 0);
            double t = span(age, land - 8, land), a = 2.6 - 2.15 * in(t), shown = Math.min(out(span(age, 1, 5)), 1 - in(span(age, land + 10, land + 20)));
            V hand = v(0, .4 + fall(age, 2, land, 3.2), -1.2), way = v(0, Math.sin(a), Math.cos(a));
            if (shown > .05) {
                column(c, 2, Look.block("dark_oak_log"), hand, way, 2.9 * shown, .16, 0);
                for (int i = 0; i < 2; i++) box(c, 3 + i, i == 0 ? Look.block("netherite_block") : Look.block("gold_block"), hand.add(way.mul(2.5)).add(v(0, -Math.cos(a), Math.sin(a)).mul(-(.45 + i * .4))), v(.16 - i * .04, 1.25 + i * .35, i == 0 ? .85 : .14).mul(shown), orient(way, v(0, -Math.cos(a), Math.sin(a))));
            }
            if (age < land) return;
            double up = swell(span(age, land, land + 18)), far = radius * (.35 + .65 * out(span(age, land, land + 8)));
            for (int i = 0; i < 18; i++) {
                double ang = i * Math.PI / 9, high = (1.7 + .9 * noise(c.seed(), i)) * up;
                column(c, 5 + i, i % 3 == 0 ? rock : sand, VfxMath.polar(far, ang, -.1), VfxMath.polar(.35, ang, 1), high, .85 * Math.min(1, up + .3), ang);
            }
            cracks(c, 23, Look.block("red_terracotta"), v(0, 0, .6), 6, radius * .9 * out(span(age, land, land + 4)), .14 * (1 - span(age, land + 12, land + 24)));
            if (age % 2 == 0 && age < land + 12) crumbs(c, "red_sand", up(1.2 * up), far, 10);
            if (age == land) { burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, up(.3), 20, .3); c.sound(Layer.IMPACT, "entity.generic.explode", .7f, .7f); c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, .8f); c.sound(Layer.BODY, "block.sand.break", 1, .5f); }
        });
    }

    static Effect ovation(WeaponTheme theme, int first, int apart, double[] radii) {
        Look cloth = block(theme), gold = Look.block("gold_block"), skin = Look.block("stripped_jungle_log"), shoe = Look.block("brown_terracotta");
        return Clip.of(first + apart * 2 + 14, (age, c) -> {
            int beat = Math.clamp((age - first + apart - 2) / apart, 0, 2), hit = first + apart * beat;
            double radius = radii[beat], high = age <= hit ? fall(age, hit - 5, hit, 1.7) : 1.7 * smooth(span(age, hit + 3, hit + 8)), shown = Math.min(span(age, hit - 8, hit - 4), 1 - span(age, hit + 5, hit + 8));
            for (int i = 0; i < 14; i++) {
                double a = i * Math.PI / 7 + beat * .2; V in = VfxMath.polar(-1, a, 0), at = VfxMath.polar(radius * .86, a, high * (.8 + .4 * noise(c.seed(), i)));
                if (shown < .05) continue;
                box(c, i * 2, shoe, at.add(up(.16)).add(in.mul(.15)), v(.42, .3, .8).mul(shown), orient(V.UP, in));
                column(c, i * 2 + 1, skin, at.add(up(.3)), V.UP, 1.2 * shown, .3, a);
            }
            double gone = 1 - span(age, first + apart * 2 + 6, first + apart * 2 + 14);
            for (int i = 0; i < 3; i++) banner(c, 28 + i * 5, i == 1 ? gold : cloth, VfxMath.polar(1.5, i * 2.1 + .9, 0), VfxMath.polar(1, i * 2.1 + .9, 0), 2.7 * pop(span(age, i * 4, i * 4 + 8)) * gone, age + i * 3);
            if (age != hit) return;
            wave(c, Layer.IMPACT, ParticleKind.POOF, up(.2), 22, .12 + .06 * beat); circle(c, Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "red_sandstone"), up(.1), V.UP, radius * .86, 28, 0); circle(c, Layer.OUTLINE, Paint.dust(theme.accent(), 1.5f), up(.2), V.UP, radius, 24, 0);
            c.sound(Layer.IMPACT, "entity.ravager.step", 1, .6f + .1f * beat); c.sound(Layer.IMPACT, "entity.generic.explode", .4f, 1.1f - .15f * beat); c.sound(Layer.BODY, "entity.villager.celebrate", .7f, .8f + .15f * beat);
        });
    }

    /** How far the crest has come. */
    static double crest(double age, int ticks, double length) { return 1 + (length - 1) * Math.min(1, age / ticks); }
    static Effect moltenCrest(WeaponTheme theme, int ticks, double length, double width) {
        Look hot = Look.block("ochre_froglight"), gold = block(theme), cold = Look.block("raw_gold_block");
        return Clip.large(ticks + 34, (age, c) -> {
            double far = crest(age, ticks, length), high = 2.1 * out(span(age, 0, 6)), gone = 1 - in(span(age, ticks + 22, ticks + 34));
            boolean frozen = age > ticks + 3;
            for (int i = 0; i < 9; i++) {
                double x = (i - 4) * width / 9, h = high * (1 - .055 * (i - 4) * (i - 4) * .7 + .1 * Math.sin((frozen ? ticks : age) * .6 + i * 1.3)) * gone, back = .12 * Math.abs(i - 4);
                box(c, i, frozen ? cold : gold, v(x, h * .45, far - back), v(width / 8.6, h * .95, .8), Quat.axis(LEFT, .18));
                box(c, 9 + i, frozen ? gold : hot, v(x, h * .98, far - back + .5), v(width / 8.6, .34 * gone, 1.05), Quat.axis(LEFT, .75));
            }
            for (int f = 0; f < 3; f++) {
                // Two eyes that look down and a mouth that is not happy about it.
                V face = v((f - 1) * width * .3, high * gone * (f == 1 ? .62 : .5), far + .55 - (f == 1 ? 0 : .2)); double size = (f == 1 ? .95 : .75) * Math.min(1, high) * gone;
                for (int s = -1; s <= 1; s += 2) box(c, 18 + f * 3 + (s + 1) / 2, BLACK, face.add(v(s * .22 * size, .2 * size, 0)), v(.2, .13, .12).mul(size), Quat.axis(V.FORWARD, s * -.5));
                box(c, 20 + f * 3, BLACK, face.sub(up(.2 * size)), v(.24, (frozen ? .34 : .3 + .08 * Math.sin(age + f)), .12).mul(size), Quat.IDENTITY);
            }
            for (int i = 0; i < 9; i++) {
                double z = 1 + i * (length - 1) / 9; if (z > far - .4) continue;
                box(c, 28 + i, age - i * 2 > ticks ? cold : i % 2 == 0 ? hot : gold, v(jitter(c.seed(), i) * .3, .03, z), v(width * (.75 + .25 * noise(c.seed(), i + 5)) * gone, .07, 1.2), Quat.axis(V.UP, jitter(c.seed(), i + 20) * .2));
            }
            if (age < ticks) { for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.of(ParticleKind.LAVA), v(jitter(c.seed() + age, i) * width / 2, high, far)); if (age % 4 == 0) sound(c, Layer.BODY, "block.lava.pop", v(0, 1, far), 1, .5f); }
            if (age == 0) { c.sound(Layer.IMPACT, "item.bucket.empty_lava", 1, .6f); c.sound(Layer.BODY, "entity.ghast.hurt", .4f, .5f); }
            if (age == ticks + 3) { burst(c, Layer.IMPACT, ParticleKind.WHITE_SMOKE, v(0, 1.4, far), 18, .08); sound(c, Layer.IMPACT, "block.fire.extinguish", v(0, 1, far), .8f, .6f); sound(c, Layer.BODY, "entity.ghast.ambient", v(0, 1, far), .4f, .6f); }
        });
    }

    /** Around the place it is poured on. */
    static Effect tippedCrucible(WeaponTheme theme, int pour, int ticks, double radius) {
        Look iron = Look.block("netherite_block"), rim = Look.block("gold_block"), gold = Look.block("ochre_froglight"), cold = Look.block("raw_gold_block");
        return Clip.of(pour + ticks + 14, (age, c) -> {
            double shown = pop(span(age, 0, 8)) * (1 - in(span(age, pour + 18, pour + 28))), tip = 1.75 * smooth(span(age, 9, pour));
            if (shown > .05) {
                V at = v(0, 5.6, -1.5); Quat turn = Quat.axis(LEFT, tip);
                for (int i = 0; i < 4; i++) {
                    Quat q = turn.mul(Quat.axis(V.UP, i * Math.PI / 4));
                    box(c, i, iron, at.add(turn.rotate(up(-.1))), v(1.9, 1.5 - i * .01, .8).mul(shown), q); box(c, 4 + i, rim, at.add(turn.rotate(up(.72))), v(2.1, .24 - i * .01, .88).mul(shown), q);
                }
                disc(c, 8, gold, at.add(turn.rotate(up(.83))), turn.rotate(V.UP), .85 * shown, .06, 0);
                for (int s = -1; s <= 1; s += 2) chain(c, 12 + (s + 1) / 2 * 4, at.add(v(s * 1.05 * shown, 0, 0)), at.add(v(s * 1.05, 4.5, 0)), 4, 0, .6 * shown);
            }
            double stream = Math.min(span(age, pour - 6, pour), 1 - span(age, pour + 12, pour + 18));
            if (stream > 0) { double foot = age < pour ? 5.4 * (1 - in(span(age, pour - 6, pour))) : 0; if (foot < 5.2) { c.beam(20, gold, v(0, 5.5, -.45), v(0, (5.5 + foot) / 2 + .6, -.1), .5 * stream); c.beam(21, gold, v(0, (5.5 + foot) / 2 + .6, -.1), v(0, foot, 0), .42 * stream); } }
            if (age < pour) warn(c, 22, theme.color(0x58), radius * age / pour, 0);
            else {
                double size = radius * out(span(age, pour, pour + 12)) * (1 - .4 * in(span(age, pour + ticks, pour + ticks + 14))), cool = span(age, pour + ticks - 6, pour + ticks), sink = .05 - .08 * span(age, pour + ticks + 4, pour + ticks + 14);
                disc(c, 24, cool < 1 ? Look.block("magma_block") : cold, up(sink), V.UP, size, .07, .2); disc(c, 28, cool < 1 ? gold : cold, up(sink + .03), V.UP, size * (.72 + .05 * Math.sin(age * .2)), .07, .5);
                for (int i = 0; i < 7; i++) { double b = (age * .05 + noise(c.seed(), i)) % 1; V at = VfxMath.polar(size * .8 * noise(c.seed() + i, (int) (age * .05 + noise(c.seed(), i))), i * 2.4, .08); if (cool < 1) cube(c, 32 + i, gold, at, .38 * swell(b) + .001, Quat.axis(V.UP, i)); }
                if (age % 3 == 0 && cool < 1) c.point(Layer.BODY, Paint.of(ParticleKind.LAVA), VfxMath.polar(size * noise(c.seed(), age), age, .2));
                if (age % 20 == 0 && cool < 1) c.sound(Layer.BODY, "block.lava.ambient", .7f, .8f);
            }
            if (age == 9) c.sound(Layer.BODY, "block.chain.place", 1, .5f);
            if (age == pour) { burst(c, Layer.IMPACT, ParticleKind.FLAME, up(.3), 22, .18); wave(c, Layer.IMPACT, ParticleKind.SMALL_FLAME, up(.1), 18, .15); c.sound(Layer.IMPACT, "item.bucket.empty_lava", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.burn", .7f, .6f); }
        });
    }

    private static final String[] SIDES = {"gold_block", "purple_concrete", "red_concrete"};
    static Effect truce(WeaponTheme theme, int ticks, double radius, double blow) {
        Look rim = Look.block("iron_block"), field = block(theme);
        return Clip.of(ticks + 14, (age, c) -> {
            double gone = 1 - in(span(age, ticks + 3, ticks + 13)), drop = fall(age, 0, 5, 2.5), open = pop(span(age, 4, 14)), clap = in(span(age, ticks - 5, ticks));
            sword(c, 0, new Blade(field, WHITE, Look.block("gold_block"), BLACK), v(0, 2.15 + drop, 1.25), DOWN, V.FORWARD, 2.5 * gone);
            double r = (radius + .5 * swell(span(age, ticks - 12, ticks - 4))) * (1 - clap) + 1.45 * clap;
            for (int i = 0; i < 9; i++) {
                double a = i * Math.PI * 2 / 9 + age * .045; V out = VfxMath.polar(1, a, 0);
                shield(c, 5 + i * 3, Look.block(SIDES[i % 3]), rim, out.mul(r).add(up(1.05 + .06 * Math.sin(age * .1 + i))), out, 1.75 * open * gone);
            }
            if (age < ticks) ring(c, 32, Look.block("quartz_block"), up(.05), V.UP, radius * open, 12, .07, 0); else shock(c, 32, WHITE, up(.6), blow, 12, span(age, ticks, ticks + 12));
            if (age == 5) { crumbs(c, "stone", v(0, 0, 1.25), .8, 10); wave(c, Layer.BODY, ParticleKind.END_ROD, up(.2), 12, .12); c.sound(Layer.IMPACT, "item.trident.hit_ground", 1, .6f); c.sound(Layer.BODY, "block.bell.resonate", .7f, 1.3f); }
            if (age == 8) c.sound(Layer.BODY, "item.shield.block", 1, .7f);
            if (age == ticks) { burst(c, Layer.IMPACT, ParticleKind.CRIT, up(1.1), 24, .45); wave(c, Layer.IMPACT, ParticleKind.CLOUD, up(.5), 20, .25); c.sound(Layer.IMPACT, "item.shield.break", 1, .6f); c.sound(Layer.IMPACT, "block.anvil.land", .7f, .8f); }
        });
    }

    private static final String[] ARMIES = {"blue_concrete", "purple_concrete", "red_concrete"};
    private static final int[] ARMY_COLORS = {0x4C78E0, 0x9A5CE0, 0xE8452E};
    /** Around the place they meet. */
    static Effect threeVolleys(WeaponTheme theme, int first, int apart, double radius) {
        Look shaft = Look.block("stripped_birch_log");
        return Clip.of(first + apart * 2 + 14, (age, c) -> {
            warn(c, 0, 0x44000000 | ARMY_COLORS[Math.clamp((age - first) / apart + (age >= first ? 1 : 0), 0, 2)], radius * out(span(age, 0, 6)) * (1 - span(age, first + apart * 2, first + apart * 2 + 10)), age * .02);
            for (int g = 0; g < 3; g++) {
                int land = first + apart * g, base = 2 + g % 2 * 14; V from = VfxMath.polar(1, g * 2.094 + .6, 0);
                if (age >= land - 8 && age < land + (g == 2 ? 12 : 8)) for (int i = 0; i < 7; i++) {
                    V goal = VfxMath.polar(radius * .8 * Math.sqrt(noise(c.seed(), g * 8 + i)), i * 2.4 + g, .15), way = from.mul(-9).add(up(-8)).unit(); double t = span(age, land - 8 + i * .3, land);
                    V tip = age >= land ? goal : goal.sub(way.mul(12 * (1 - t)));
                    arrow(c, base + i * 2, shaft, Look.block(ARMIES[g]), tip, way, 1.5 * (1 - span(age, land + 5, land + 12)));
                    if (age < land) c.point(Layer.BODY, Paint.dust(ARMY_COLORS[g], 1.2f), tip.sub(way.mul(1.4)));
                }
                banner(c, 30 + g * 5, Look.block(ARMIES[g]), from.mul(radius + 1), from.mul(-1), 2.6 * envelope(age, 6, first + apart * 2 + 14, 8), age + g);
                if (age == land - 8) sound(c, Layer.BODY, "entity.arrow.shoot", from.mul(6).add(up(3)), 1, .6f + g * .15f);
                if (age != land) continue;
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, ARMY_COLORS[g]), up(.6)); wave(c, Layer.IMPACT, g == 0 ? ParticleKind.SNOWFLAKE : g == 1 ? ParticleKind.WITCH : ParticleKind.FLAME, up(.3), 16, .18); dust(c, Layer.BODY, ARMY_COLORS[g], up(.7), radius * .6, 16, g);
                c.sound(Layer.IMPACT, "entity.arrow.hit", 1, .6f); c.sound(Layer.IMPACT, g == 0 ? "block.glass.break" : g == 1 ? "entity.illusioner.cast_spell" : "item.firecharge.use", .7f, .9f);
            }
        });
    }

    static final int CROWN_RISE = 14, CROWN_OUT = 10;
    /** How far the pieces are, from 0 to 1. */
    static double pieces(double age) { double t = span(age, CROWN_RISE, CROWN_RISE + CROWN_OUT * 2); return t <= .5 ? out(t * 2) : 1 - in(t * 2 - 1); }
    static Effect brokenCrown(WeaponTheme theme, double radius) {
        Look gold = Look.block("gold_block"), dark = Look.block("gilded_blackstone"), gem = Look.block("diamond_block"), pale = block(theme);
        int end = CROWN_RISE + CROWN_OUT * 2;
        return Clip.of(end + 12, (age, c) -> {
            double rise = pop(span(age, 0, CROWN_RISE - 4)), far = pieces(age), gone = 1 - in(span(age, end + 3, end + 12)), size = (.75 + .7 * far) * rise * gone, high = 3.1 - 2 * far;
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4 + age * .03 + far * 1.2; V out = VfxMath.polar(1, a, 0), along = VfxMath.polar(1, a + Math.PI / 2, 0), at = out.mul(.95 + (radius - .95) * far).add(up(high + .06 * Math.sin(age * .3 + i)));
                V tine = V.UP.lerp(out, Math.min(1, far * 2.5)).unit(), face = along; if (size < .05) continue;
                // Upright they make a crown; on the way out they lie down and become blades.
                box(c, i * 4, i % 3 == 1 ? dark : gold, at, v(.2, .36, .8).mul(size), orient(tine, face)); column(c, i * 4 + 1, gold, at, tine, (i % 2 == 0 ? 1.25 : .85) * size, .26 * size, 0);
                column(c, i * 4 + 2, pale, at, tine, (i % 2 == 0 ? 1.55 : 1.1) * size, .13 * size, Math.PI / 4); cube(c, i * 4 + 3, gem, at.add(out.mul(.12 * size)), .2 * size, orient(tine, face).mul(Quat.axis(V.FORWARD, .78)));
                if (far > .05) for (int k = 0; k < 2; k++) c.point(Layer.BODY, Paint.dust(theme.accent(), 1.1f), at.sub(out.mul(k * .5)));
            }
            if (age >= CROWN_RISE) shock(c, 32, pale, up(1), radius, 12, span(age, CROWN_RISE, CROWN_RISE + 12));
            if (age == 0) { gather(c, Layer.BODY, theme.accent(), up(3), 2.5, 16, age, 10); c.sound(Layer.BODY, "block.beacon.activate", .8f, .6f); }
            if (age == CROWN_RISE) { burst(c, Layer.IMPACT, ParticleKind.WAX_ON, up(2), 20, .5); c.sound(Layer.IMPACT, "block.glass.break", 1, .5f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .6f); c.sound(Layer.BODY, "item.trident.throw", 1, .6f); }
            if (age == CROWN_RISE + CROWN_OUT) c.sound(Layer.BODY, "item.trident.return", 1, .7f);
            if (age == end) { c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, theme.accent()), up(3.4)); c.sound(Layer.IMPACT, "block.anvil.use", .6f, 1.4f); }
        });
    }

    static V lampAt(int i, double radius, double age) { double a = i * Math.PI * 2 / 13; return VfxMath.polar(radius, a, 1.7 + .12 * Math.sin(age * .09 + i)); }
    static Effect thirteenLamps(WeaponTheme theme, double radius, int apart, int ticks) {
        return Clip.of(ticks + 16, (age, c) -> {
            for (int i = 0; i < 13; i++) {
                double shown = pop(span(age, i * apart, i * apart + 8)) * (1 - in(span(age, ticks + i * .6, ticks + i * .6 + 8))); V at = lampAt(i, radius, age);
                lamp(c, i * 3, i == 12 ? "lantern" : "soul_lantern", i == 12 ? theme.accent() : theme.color(), at.add(up(.4 * (1 - shown))), (i == 12 ? 1.35 : 1.1) * shown, 0);
                if (age == i * apart) { burst(c, Layer.BODY, i == 12 ? ParticleKind.FLAME : ParticleKind.SOUL_FLAME, at, 5, .04); sound(c, Layer.BODY, "block.note_block.chime", at, .8f, (float) Math.pow(2, -1 + i / 7.0)); sound(c, Layer.BODY, "block.candle.ambient", at, 1, 1); }
                if (shown > .5 && (age + i * 3) % 14 == 0) { V next = lampAt((i + 5) % 13, radius, age); c.point(Layer.OUTLINE, Paint.trail(theme.accent(), next.sub(at), 24), at); }
            }
            if (age > 12 * apart && age < ticks && age % 6 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.FIREFLY), VfxMath.polar(radius * noise(c.seed(), age), age, 1 + noise(c.seed(), age + 1)));
            if (age == 12 * apart) { circle(c, Layer.IMPACT, Paint.of(ParticleKind.END_ROD), up(.2), V.UP, radius, 26, 0); c.sound(Layer.IMPACT, "block.beacon.power_select", .9f, 1.1f); }
            if (age == ticks) c.sound(Layer.BODY, "block.fire.extinguish", .5f, 1.4f);
        });
    }
    /** From a lamp to whoever it found. */
    static Effect lampRay(WeaponTheme theme, V goal) {
        return Clip.of(9, (age, c) -> {
            V end = c.local(c.origin().add(goal)); double thin = 1 - span(age, 2, 9);
            c.beam(0, WHITE, V.ZERO, end, .09 * thin + .01); c.beam(1, Look.block("light_blue_stained_glass"), V.ZERO, end, .26 * thin + .01);
            ring(c, 2, block(theme), end, V.FORWARD, .25 + .6 * out(age / 9.0), 8, .08 * thin + .01, 0);
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.SOUL_FLAME, end, 8, .1); sound(c, Layer.IMPACT, "entity.allay.hurt", end, .4f, 1.6f); c.sound(Layer.BODY, "block.beacon.ambient", .5f, 2); }
        });
    }
}
