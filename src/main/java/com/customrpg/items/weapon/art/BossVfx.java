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
    static Effect emptyCopy(WeaponTheme theme, Anchor stand, int first, int second, int wait) {
        Look metal = Look.block("iron_block"), trim = Look.block("polished_deepslate"), air = Look.sheet(theme.accent(0x90));
        return Clip.on(stand, second + wait + 8, 8, (age, closing, c) -> {
            double thin = 1 - span(age, first, first + 6);
            if (age >= first - 2 && thin > 0) crescent(c, 0, WHITE, up(1.1), VfxMath.rotate(V.UP, V.FORWARD, .25), V.FORWARD, 2.6, 120 * out(span(age, first - 2, first + 1)), 8, .42 * thin);
            double there = pop(span(age, first - 2, first + 4)) * (1 - in(closing));
            if (there > .05) {
                double a = swing(age, second, 1.75);
                V feet = v(1.25, 0, -1.3 + .9 * smooth(span(age, first, second))), way = VfxMath.polar(1, age < second - 4 ? 1.75 : -a, age < second - 4 ? .5 : -.12);
                // Afterwards it leans on its sword and waits.
                way = way.lerp(v(-.15, -1, .55), smooth(span(age, second + 6, second + 16))).unit();
                V grip = armour(c, 8, metal, trim, feet, V.FORWARD, 1.5 * there, way, .25);
                sword(c, 18, new Blade(metal, WHITE, trim, BLACK), grip, way, V.UP, 2.9 * there);
            }
            double wide = 1 - in(span(age, second + 1, second + 10));
            if (age >= second - 2 && wide > 0) crescent(c, 24, block(theme), v(.6, 1.35, -.2), VfxMath.rotate(V.UP, V.FORWARD, -.22), V.FORWARD, 4, 150 * out(span(age, second - 2, second + 2)), 10, .95 * wide);
            if (age == first) { c.point(Layer.IMPACT, Paint.of(ParticleKind.SWEEP), v(0, 1.1, 2)); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .8f, 1.1f); c.sound(Layer.BODY, "item.armor.equip_iron", .8f, .6f); }
            if (age == second) { for (int i = -1; i <= 1; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.SWEEP), v(i * 1.8, 1.2, 3)); c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .55f); c.sound(Layer.BODY, "block.anvil.land", .35f, .7f); }
            if (closing > 0 && closing < .15) { burst(c, Layer.DECORATION, ParticleKind.WHITE_SMOKE, v(1.2, 1.4, -.4), 14, .06); c.sound(Layer.BODY, "item.armor.equip_chain", .7f, .5f); }
        });
    }
    /** Out and back: how far the stone is at a tick. */
    static double roll(double age, int ticks, double length) { double t = age / ticks; return .8 + (length - .8) * (t < .5 ? out(t * 2) : 1 - in(t * 2 - 1)); }
    /** How far it leaves the way to the holder's left at the end, so that it waits beside him and not before his face. */
    static double aside(double age, int ticks) { return 2.1 * smooth(span(age, ticks - 6, ticks)); }
    /** The radius of the millstone, and how high the feet of somebody are who rides on it. */
    static final double STONE = 1.15, SEAT = 2.2;
    /** 12 slots. A millstone on its edge that rolls along +z. */
    static void millstone(Canvas c, WeaponTheme theme, V at, V axis, double size, double spin) {
        Look dark = Look.block("polished_andesite"); Quat turn = Quat.stand(axis).mul(Quat.axis(V.UP, spin));
        disc(c, 0, block(theme), at, axis, size, .62 * size / STONE, spin); disc(c, 4, dark, at, axis, size * .62, .7 * size / STONE, spin);
        box(c, 8, Look.block("stripped_oak_log"), at, v(.26, 1.1, .26).mul(size), turn);
        for (int i = 0; i < 3; i++) box(c, 9 + i, dark, at, v(.09, .68 * size / STONE, size * 1.75), turn.mul(Quat.axis(V.UP, i * Math.PI / 3)));
    }
    /** Phase 1 means that somebody took the stone. */
    static Effect rollingStone(WeaponTheme theme, Anchor stone, int ticks, int wait, double length) {
        return Clip.on(stone, ticks + wait + 8, 8, (age, closing, c) -> {
            if (stone.phase == 1) return;
            double size = STONE * out(span(age, 0, 4)) * (1 - in(closing)), far = roll(Math.min(age, ticks), ticks, length), rock = age < ticks ? 0 : .12 * Math.sin((age - ticks) * .45) * Math.exp(-(age - ticks) * .05);
            V at = v(aside(age, ticks), size, far + rock);
            millstone(c, theme, at, LEFT, size, (far + rock) / STONE);
            double furthest = age * 2 >= ticks ? length : far;
            for (int i = 0; i < 8; i++) {
                double z = 1 + i * (length - 1) / 7;
                if (z < furthest) box(c, 12 + i, DUST, v(jitter(c.seed(), i) * .1, .02, z), v(.55, .06, 1.1).mul(1 - in(span(age, ticks, ticks + 10))), Quat.axis(V.UP, jitter(c.seed(), i + 9) * .15));
            }
            if (age < ticks) {
                crumbs(c, "dirt", v(0, 0, far), .6, 4);
                c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, v(jitter(c.seed(), age), .4, age * 2 < ticks ? -1 : 1), .08), v(0, .2, far));
                if (age % 4 == 0) sound(c, Layer.BODY, "block.grindstone.use", at, .7f, .6f + .02f * age);
            }
            if (age * 2 == ticks) { burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 12, .3); sound(c, Layer.IMPACT, "block.stone.break", at, 1, .5f); }
        });
    }
    static V seedAt(int seed, double radius) { return VfxMath.polar(radius * Math.sqrt((seed + .5) / 15) * .95, seed * 2.4, 0); }
    /** Around the place it rains on. The roots wait for the harvest; the phase says how many showers of them are pulled up already. */
    static Effect seedRain(WeaponTheme theme, Anchor field, double radius, int first, int apart, int pulses, int wait) {
        Look root = block(theme), seed = Look.item("mangrove_propagule");
        int last = first + apart * (pulses - 1);
        return Clip.on(field, last + wait + 10, 10, (age, closing, c) -> {
            if (field.phase == pulses) return;
            double gone = 1 - in(closing);
            warn(c, 0, 0x50000000 | 0x3D5222, radius * out(span(age, 0, 6)) * gone, age * .01);
            for (int i = 0; i < 15; i++) {
                if (i % pulses < field.phase) continue;
                double land = first + apart * (i % pulses) + 2 * jitter(c.seed(), i + 60);
                V at = seedAt(i, radius);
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
    /** 40 slots. The tree of the thirteenth branch. Bare goes from 0 to 1 while the leaves come down; the lean moves its top. */
    static void tree(Canvas c, WeaponTheme theme, double radius, double age, double gone, V lean, double bare) {
        Look bark = Look.block("pale_oak_log"), leaves = block(theme), bloom = Look.block("flowering_azalea_leaves");
        double grow = pop(span(age, 0, 14)), tall = 3.6 * grow * gone;
        V knee = v(.25, tall * .5, .1).add(lean.mul(.35)), top = v(-.1, tall, 0).add(lean);
        if (tall > .1) { c.beam(0, bark, V.ZERO, knee, .42 * gone); c.beam(1, bark, knee, top, .32 * gone); }
        for (int i = 0; i < 5; i++) {
            double open = out(span(age, 8 + i, 18 + i)) * gone; V from = V.ZERO.lerp(top, .62 + .07 * i), tip = from.add(VfxMath.polar(radius * .5 * open, i * 2.4 + .3, .9 * open)).add(lean.mul(.4));
            if (open > .05) { c.beam(2 + i, bark, from, tip, .14); spike(c, 7 + i * 3, bark, V.ZERO, VfxMath.polar(1, i * 1.26, .25), 1.1 * grow * gone, .24); }
        }
        for (int i = 0; i < 18; i++) {
            double fallen = in(span(bare, i % 6 * .1, i % 6 * .1 + .5)), open = pop(span(age, 10 + i * .5, 19 + i * .5)) * gone * (1 - .8 * fallen), a = i * 2.4;
            if (fallen == 1) continue;
            V at = VfxMath.polar(radius * .62 * Math.sqrt((i + .5) / 18), a, (4 - .9 * i / 18.0 + .07 * Math.sin(age * .08 + i)) * (1 - fallen)).add(lean.mul(1.1));
            cube(c, 22 + i, i % 5 == 4 ? bloom : leaves, at, (1.15 - .02 * i) * open, Quat.axis(V.UP, a).mul(Quat.axis(LEFT, fallen * 2)));
        }
    }
    /** Around the foot of the tree. Phase 1 means that somebody shakes it. */
    static Effect youngTree(WeaponTheme theme, Anchor foot, double radius, int ticks) {
        return Clip.on(foot, ticks + 14, 14, (age, closing, c) -> {
            if (foot.phase == 1) return;
            double gone = 1 - in(closing);
            tree(c, theme, radius, age, gone, V.ZERO, 0);
            warn(c, 40, theme.color(0x38), radius * out(span(age, 4, 16)) * gone, age * .012);
            if (age > 14 && age < ticks && age % 3 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.PALE_LEAF), VfxMath.polar(radius * .7 * noise(c.seed(), age), age, 3.3));
            if (age > 14 && age < ticks && age % 10 == 0) circle(c, Layer.OUTLINE, Paint.dust(theme.color(), 1), up(.15), V.UP, radius, 18, age * .05);
            if (age == 0) { crumbs(c, "dirt", V.ZERO, 1, 14); c.sound(Layer.IMPACT, "block.rooted_dirt.break", 1, .6f); c.sound(Layer.BODY, "block.wood.place", 1, .5f); }
            if (age == 12) { c.sound(Layer.IMPACT, "block.azalea_leaves.place", 1, .7f); c.sound(Layer.BODY, "block.amethyst_block.chime", .6f, .8f); burst(c, Layer.BODY, ParticleKind.CHERRY, up(3.6), 14, .1); }
            if (age == ticks) c.sound(Layer.BODY, "block.azalea_leaves.break", 1, .6f);
        });
    }
    static final double BELL = 3.6, HOIST = 2.6;
    /** Once it was struck it is drawn up on its chain, so that one sees who stands under it. */
    static double hoisted(double age, int strike) { return HOIST * smooth(span(age, strike + 3, strike + 13)); }
    /** Around the target. The bell hangs there until somebody strikes it again, which is phase 1. */
    static Effect greatBell(WeaponTheme theme, Anchor place, int drop, int strike, int echo, int wait, double radius) {
        Look metal = block(theme), trim = Look.block("raw_gold_block");
        return Clip.on(place, echo + wait + 12, 12, (age, closing, c) -> {
            if (place.phase == 1) return;
            double size = BELL * (1 - in(closing));
            if (age < drop) warn(c, 0, 0x60000000, 2 * age / drop, 0);
            double swing = age < strike ? .06 * Math.sin(age * 1.4) * (1 - span(age, drop, strike)) : .3 * Math.sin((age - strike) * .5) * Math.exp(-(age - strike) * .08);
            bell(c, 2, metal, trim, up(fall(age, 2, drop, 10) + hoisted(age, strike) + size * 1.02), size, swing);
            if (age > strike + 3) chain(c, 44, up(hoisted(age, strike) + size * 1.02), up(hoisted(age, strike) + size * 1.02 + 2.5), 4, 0, .5 * size / BELL);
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
    /** How high the blade hangs while it waits for the appeal. */
    static final double HUNG = 4;
    /** Around the target. Phase 1 means that the blade is let down once more. */
    static Effect sentence(WeaponTheme theme, Anchor place, int ready, int blow, int wait) {
        Look paper = Look.block("smooth_sandstone"), steel = Look.block("netherite_block"), edge = block(theme);
        String letters = "IVDEXREGNVM";
        return Clip.on(place, blow + wait + 8, 8, (age, closing, c) -> {
            if (place.phase == 1) return;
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
                double high = age < blow - 4 ? 5.2 + .3 * span(age, 4, blow) : 5.5 - 4.4 * in(span(age, blow - 4, blow)) + (HUNG - 1.1) * smooth(span(age, blow + 6, blow + 16)), size = pop(span(age, 5, 13)) * (1 - in(closing));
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
    /** At the target, looking away from the holder: the door stands behind it and stays shut for a while. Phase 1 means that the holder leaves through it, which shuts it at once. */
    static Effect tombDoor(WeaponTheme theme, Anchor place, int open, int slam, int wait) {
        Look stone = Look.block("chiseled_polished_blackstone"), gold = block(theme), skin = Look.block("calcite"), key = Look.item("trial_key");
        return Clip.on(place, slam + wait + 14, 14, (age, closing, c) -> {
            boolean left = place.phase == 1; double sunk = !left ? closing : age < slam + 14 ? span(closing, .25, .6) : span(closing, 0, .3), rise = out(span(age, 2, 9)) * (1 - in(sunk)), h = 3.5 * rise, z = 1.6;
            if (age < 9) c.model(0, key, v(0, 2.9, 0), 1.3 * Math.min(1, age / 2.0) * (1 - span(age, 7, 9)) + .01, Quat.axis(V.UP, Math.PI).mul(Quat.axis(V.FORWARD, Math.PI / 4 + 1.57 * smooth(span(age, 2, 7)))));
            double wide = age < slam - 3 ? 1.9 * out(span(age, open - 4, open + 3)) : 1.9 * (1 - in(span(age, slam - 3, slam)));
            if (left && age < slam) wide = 1.9 * (1 - in(span(closing, 0, .22)));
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
                double out = out(span(age, open + i * 2, open + 7 + i * 2)) * (1 - in(span(age, slam - 5, slam - 1))) * (left ? 0 : 1), pull = .25 * Math.sin(age * .5 + i); if (out < .05) continue;
                V from = v((i - 1.5) * .5, .7 + i % 2 * 1.1, z + .2), to = v((i - 1.5) * .3, .9 + i % 2 * .5, .35 + pull);
                hand(c, 10 + i * 6, skin, from.lerp(to, out - .55).add(v(0, 0, .1)), to.sub(from), i % 2 == 0 ? V.UP : DOWN, 1.05 * Math.min(1, out + .3), .5 + .5 * span(age, open + 8, open + 14));
            }
            if (age > open && age < slam && !left) for (int i = 0; i < 2; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.SCULK_SOUL, V.FORWARD, .12), v(jitter(c.seed() + age, i) * 1.5, 1 + jitter(c.seed() + age, i + 4), -1));
            if (age == 2) { crumbs(c, "blackstone", v(0, 0, z), 1.6, 12); c.sound(Layer.BODY, "block.vault.insert_item", 1, .6f); }
            if (age == open - 4) { c.sound(Layer.IMPACT, "block.iron_door.open", 1, .5f); c.sound(Layer.BODY, "entity.warden.ambient", .5f, .6f); }
            if (left ? age <= slam && closing > .15 && closing < .25 : age == slam) { burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, v(0, 1, z - .4), 20, .25); wave(c, Layer.IMPACT, ParticleKind.SOUL, v(0, .2, z), 10, .1); c.sound(Layer.IMPACT, "block.iron_door.close", 1, .5f); c.sound(Layer.IMPACT, "entity.zombie.break_wooden_door", .5f, .6f); }
        });
    }
}
