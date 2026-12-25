package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of the weapons from world events look like. A goal is a way in the world from where the effect starts. */
final class EventVfx {
    private EventVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }

    /** Where the crescent is: out on one side, home on the other. */
    static V orbit(double t, double length) { double far = t < .5 ? out(t * 2) : 1 - in(t * 2 - 1); return v(1.3 * Math.sin(2 * Math.PI * t), 1.1, .8 + (length - .8) * far); }
    static Effect redCrescent(WeaponTheme theme, int ticks, double length) {
        Look red = block(theme), glass = Look.block("red_stained_glass"), bright = Look.block("pink_concrete");
        return Clip.of(ticks + 10, (age, c) -> {
            double gone = 1 - in(span(age, ticks, ticks + 10)), size = pop(span(age, 0, 5)) * gone, spin = age * .75; V at = orbit(Math.min(1, age / (double) ticks), length), tilt = v(.18, 1, 0);
            crescent(c, 0, red, at, tilt, VfxMath.polar(1, spin, 0), 1.7 * size + .01, 200, 10, 1.05 * size); crescent(c, 10, bright, at.add(up(.03)), tilt, VfxMath.polar(1, spin, 0), 2.05 * size + .01, 170, 10, .2 * size);
            for (int i = 1; i <= 3; i++) { double back = age - i * 1.6; if (back > 0 && age < ticks) crescent(c, 20 + (i - 1) * 7, glass, orbit(back / ticks, length), tilt, VfxMath.polar(1, back * .75, 0), 1.6, 170, 7, .7 - i * .16); }
            if (age < ticks) { for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.dust(i % 2 == 0 ? theme.color() : theme.accent(), 1.3f), at.add(VfxMath.polar(1.8, spin + i * .8, 0))); if (age % 5 == 0) sound(c, Layer.BODY, "entity.player.attack.sweep", at, .8, .6 + .015 * age); }
            if (age == 0) { c.sound(Layer.IMPACT, "item.trident.throw", 1, .6f); c.sound(Layer.BODY, "block.amethyst_block.resonate", .8f, .6f); } if (age == ticks) c.sound(Layer.BODY, "item.trident.return", 1, .8f);
        });
    }

    static Effect eclipse(WeaponTheme theme, int hit, double radius) {
        Look dark = BLACK, red = Look.block("redstone_block"), flesh = block(theme);
        return Clip.of(hit + 24, (age, c) -> {
            double rise = out(span(age, 0, hit - 5)), down = in(span(age, hit - 5, hit)), gone = 1 - in(span(age, hit + 10, hit + 24)), size = (1 + 1.6 * rise) * gone;
            // It rises behind the holder and comes over the head with the blow.
            V at = VfxMath.bezier(v(0, 1 + 3.9 * rise, -2.4), v(0, 6.5, -1), v(0, 4, 2.5), v(0, .35, 2.8), down), way = v(0, .15 + down, 1 - down * .95).unit();
            disc(c, 0, dark, at, way, size, .22, 0); ring(c, 4, red, at, way, size * 1.06 + .01, 14, .2 * gone + .005, age * .04);
            for (int i = 0; i < 14; i++) { double a = i * Math.PI / 7 - age * .05, flare = .5 + .35 * Math.sin(age * .5 + i * 2.3); V base = around(at, way, size * 1.12, a); column(c, 18 + i, i % 2 == 0 ? flesh : Look.block("red_stained_glass"), base, base.sub(at), flare * gone * (i % 2 == 0 ? 1 : 1.5), .16, 0); }
            if (age < hit) { warn(c, 32, 0x60300008, radius * age / hit, 0); gather(c, Layer.BODY, theme.accent(), at, 3, 3, age, 10); } else shock(c, 32, red, v(0, 0, 2.8), radius + .6, 14, span(age, hit, hit + 12));
            if (age == 0) { c.sound(Layer.BODY, "entity.warden.sonic_charge", .7f, .6f); c.sound(Layer.BODY, "block.beacon.deactivate", .8f, .6f); }
            if (age == hit) { burst(c, Layer.IMPACT, ParticleKind.CRIMSON_SPORE, v(0, .6, 2.8), 20, .2); crumbs(c, "crimson_hyphae", v(0, 0, 2.8), radius * .7, 18); c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0x80101A), v(0, 1, 2.8)); c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, .5f); c.sound(Layer.IMPACT, "entity.wither.break_block", .4f, .6f); }
        });
    }

    /** Around the place it falls on. */
    static Effect smallMeteor(WeaponTheme theme, int land, double radius) {
        Look rock = block(theme), glow = Look.block("amethyst_block"), glass = Look.block("magenta_stained_glass"), hot = Look.block("shroomlight");
        return Clip.of(land + 30, (age, c) -> {
            V way = v(-.5, 1, -.75).unit(); double gone = 1 - in(span(age, land + 18, land + 30)), t = span(age, 0, land);
            if (age < land) {
                warn(c, 0, theme.accent(0x50), radius * t, age * .05); V at = way.mul(21 * (1 - t * t)).add(up(.5));
                for (int i = 0; i < 3; i++) cube(c, 2 + i, i == 1 ? glow : rock, at, 1.35 - i * .12, Quat.axis(scatter(c.seed(), i), age * .3 + i)); for (int i = 0; i < 9; i++) cube(c, 5 + i, i < 2 ? hot : i % 2 == 0 ? glass : Look.block("purple_stained_glass"), at.add(way.mul(.8 + i * .55)).add(scatter(c.seed() + age / 2, i).mul(.05 * i)), 1.15 * (1 - i / 10.0), Quat.axis(way, age * .4 + i));
                c.point(Layer.BODY, Paint.moving(ParticleKind.FIREWORK, way, .1), at.add(way)); c.point(Layer.BODY, Paint.dust(theme.accent(), 1.6f), at.add(way.mul(2)));
            } else {
                for (int i = 0; i < 2; i++) cube(c, 2 + i, i == 1 ? glow : rock, up(.25), (1.3 - i * .1) * gone, Quat.axis(v(1, .5, .3), 1 + i)); for (int i = 0; i < 7; i++) crystal(c, 5 + i * 2, i % 2 == 0 ? glow : Look.block("purple_stained_glass"), VfxMath.polar(radius * .45, i * .9, 0), VfxMath.polar(.8, i * .9, 1), (1.1 + .8 * noise(c.seed(), i)) * pop(span(age, land, land + 5)) * gone, .36, i);
                shock(c, 20, glow, V.ZERO, radius + .5, 12, span(age, land, land + 10)); cracks(c, 32, hot, V.ZERO, 5, radius * out(span(age, land, land + 4)), .13 * gone);
            }
            if (age == 0) { c.soundAt(Layer.BODY, up(8), "entity.firework_rocket.launch", 1, .5f); c.sound(Layer.BODY, "block.amethyst_block.resonate", 1, .5f); }
            if (age == land) { burst(c, Layer.IMPACT, ParticleKind.END_ROD, up(.5), 18, .25); c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, theme.accent()), up(.8)); wave(c, Layer.IMPACT, ParticleKind.POOF, up(.2), 18, .25); c.sound(Layer.IMPACT, "entity.generic.explode", .9f, .8f); c.sound(Layer.IMPACT, "block.amethyst_cluster.break", 1, .6f); }
        });
    }

    /** Moves with the holder. The array says how many stars are still there. */
    static Effect sixStars(WeaponTheme theme, Anchor anchor, int ticks, int[] left) {
        Look glow = block(theme);
        return Clip.on(anchor, ticks, 8, (age, closing, c) -> {
            for (int i = 0; i < left[0]; i++) { V at = starAt(i, age); star(c, i * 4, glow, at, .62 * pop(span(age, i * 2, i * 2 + 6)) * (1 - closing), age * .12 + i); if (age % 2 == 0) c.point(Layer.BODY, Paint.dust(theme.color(), 1), at); }
            if (left[0] > 0) ring(c, 24, Look.block("purple_stained_glass"), up(1.25), v(.15, 1, .1), 1.75, 14, .04 * (1 - closing) + .005, age * .02);
            if (age < 12 && age % 2 == 0) c.sound(Layer.BODY, "block.amethyst_block.chime", .9f, .7f + age * .08f);
        });
    }
    static V starAt(int i, double age) { double a = i * Math.PI / 3 + age * .09; return VfxMath.polar(1.75, a, 1.35 + .25 * Math.sin(a * 2 + age * .03)); }
    /** 4 slots. */
    private static void star(Canvas c, int slot, Look look, V at, double size, double spin) {
        Quat turn = Quat.axis(V.UP, spin); cube(c, slot, WHITE, at, size * .42, turn.mul(Quat.axis(v(1, 1, 0), .9)));
        box(c, slot + 1, look, at, v(.2, 1.15, .2).mul(size), turn); box(c, slot + 2, look, at, v(1.15, .2, .2).mul(size), turn); box(c, slot + 3, look, at, v(.2, .2, 1.15).mul(size), turn);
    }
    /** Moves with one star. */
    static Effect starShot(WeaponTheme theme, Anchor anchor) {
        return Clip.on(anchor, 60, 7, (age, closing, c) -> {
            if (closing == 0) { star(c, 0, block(theme), V.ZERO, .75, age * .5); for (int i = 0; i < 4; i++) cube(c, 4 + i, Look.block("purple_stained_glass"), v(0, 0, -.35 - i * .35), .34 - i * .07, Quat.axis(V.FORWARD, age + i)); c.point(Layer.BODY, Paint.dust(theme.color(), 1.2f), v(0, 0, -1)); }
            else ring(c, 0, block(theme), V.ZERO, V.UP, .3 + 1.2 * closing, 8, .12 * (1 - closing) + .005, age);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.illusioner.cast_spell", .5f, 1.6f); c.sound(Layer.BODY, "entity.arrow.shoot", .5f, 1.5f); } if (closing > 0 && closing < .2) { burst(c, Layer.IMPACT, ParticleKind.END_ROD, V.ZERO, 8, .15); c.sound(Layer.IMPACT, "block.amethyst_block.break", .9f, 1.2f); }
        });
    }

    /** Where the holder stood. */
    static Effect falseFlag(WeaponTheme theme, int ticks, double radius) {
        Look iron = Look.block("iron_block"), dark = Look.block("polished_deepslate");
        return Clip.of(ticks + 20, (age, c) -> {
            boolean whole = age < ticks; double up = pop(span(age, 0, 5)), hurt = whole && age % 9 < 2 ? .08 : 0;
            if (whole) {
                V hand = armour(c, 0, iron, dark, v(hurt, 0, -hurt), V.FORWARD, 1.2 * up, v(-.4, -.4, .8), 0); banner(c, 10, block(theme), hand.sub(up(1.1)), V.FORWARD, 3.5 * up, age); warn(c, 15, 0x30551515, radius * .8 * up, age * .02);
                for (int i = 0; i < 2; i++) ring(c, 17 + i * 8, Look.block("red_stained_glass"), up(.07), V.UP, 5 * (1 - (age * .03 + i * .5) % 1) + .05, 8, .07, i);
                if (age % 9 == 0 && age > 3) { burst(c, Layer.BODY, ParticleKind.CRIT, up(1.2), 6, .2); c.sound(Layer.BODY, "item.shield.block", .6f, 1.2f); }
            } else for (int i = 0; i < 12; i++) {
                double t = age - ticks, go = out(span(t, 0, 8)), gone = 1 - in(span(t, 8, 20)), a = i * Math.PI / 6 + .1; V way = VfxMath.polar(1, a, i % 3 * .18).unit(), at = way.mul(.4 + radius * go).add(up(1.1 - .5 * go));
                box(c, i * 3, i % 4 == 0 ? dark : iron, at, v(.3, .06, 1.15).mul(gone), Quat.look(way, V.UP)); spike(c, i < 4 ? 36 + i * 3 : 48, iron, at, way, i < 4 ? 1.1 * gone : 0, .25); box(c, i * 3 + 1, WHITE, at.add(way.mul(.75 * gone)), v(.14, .05, .5).mul(gone), Quat.look(way, V.UP));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "item.armor.equip_iron", 1, .7f); c.sound(Layer.BODY, "entity.illusioner.mirror_move", .8f, 1); c.sound(Layer.BODY, "item.goat_horn.sound.3", .4f, 1); }
            if (age == ticks) { burst(c, Layer.IMPACT, ParticleKind.CRIT, up(1), 24, .5); burst(c, Layer.IMPACT, ParticleKind.WHITE_SMOKE, up(1), 12, .12); c.sound(Layer.IMPACT, "item.shield.break", 1, .7f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .5f); c.sound(Layer.BODY, "block.chain.break", 1, .6f); }
        });
    }

    static final V[] MASKS = {v(1.9, 1.9, -.1), v(-1.9, 1.9, -.1), v(0, 3.5, -.5)};
    /** Moves with the holder. */
    static Effect threeMasks(WeaponTheme theme, Anchor anchor, int ticks) {
        Look white = block(theme), red = Look.block("red_concrete");
        return Clip.on(anchor, ticks + 10, 10, (age, closing, c) -> {
            for (int m = 0; m < 3; m++) {
                double size = pop(span(age, m * 3, m * 3 + 7)) * (1 - closing), kick = age > 8 && (age - 10) / 10 % 3 == m ? .3 * (1 - span((age - 10) % 10, 0, 6)) : 0; if (size < .05) continue;
                V at = MASKS[m].add(v(0, .08 * Math.sin(age * .12 + m * 2), -kick)); int b = m * 12;
                box(c, b, white, at, v(.85, .75, .14).mul(size), Quat.IDENTITY); box(c, b + 1, white, at.sub(up(.5 * size)), v(.6, .4, .13).mul(size), Quat.IDENTITY); box(c, b + 2, white, at.add(v(0, -.1 * size, .12 * size)), v(.12, .34, .14).mul(size), Quat.IDENTITY);
                for (int s = -1; s <= 1; s += 2) {
                    // As deep as the mask, so the holder sees the faces from behind.
                    int k = (s + 1) / 2; double lean = m == 0 ? .35 : m == 1 ? -.35 : 0; box(c, b + 3 + k, BLACK, at.add(v(s * .21, .1, 0).mul(size)), v(.24, m == 2 ? .22 : .11, .18).mul(size), Quat.axis(V.FORWARD, s * lean)); box(c, b + 5 + k, red, at.add(v(s * .28, -.18, 0).mul(size)), v(.07, .34, .18).mul(size), Quat.IDENTITY);
                    box(c, b + 7 + k, BLACK, at.add(v(s * .12, -.46 + (m == 1 ? -.03 : .03), 0).mul(size)), v(.24, .07, .18).mul(size), Quat.axis(V.FORWARD, s * (m == 0 ? .45 : m == 1 ? -.45 : 0)));
                }
                column(c, b + 9, red, at.add(up(.35 * size)), V.UP, .28 * size, .1, 0);
                if (age % 5 == m) c.point(Layer.DECORATION, Paint.dust(theme.color(), 1), at.sub(v(0, .5, .2)));
            }
            if (age == 0 || age == 3 || age == 6) { c.sound(Layer.BODY, "block.bone_block.place", 1, .8f + age * .06f); c.sound(Layer.BODY, "entity.illusioner.prepare_mirror", .4f, 1.4f); }
        });
    }
    /** From a mask to whoever it looked at. */
    static Effect maskArrow(WeaponTheme theme, V goal, int ticks) {
        return Clip.of(ticks + 8, (age, c) -> {
            V end = c.local(c.origin().add(goal)), tip = end.mul(Math.min(1, (age + 1.0) / ticks)), way = end.unit(); double thin = 1 - span(age, ticks, ticks + 8);
            arrow(c, 0, Look.block("bone_block"), Look.block("red_concrete"), tip, way, 1.4 * thin); if (age < ticks) c.beam(2, Look.block("white_stained_glass"), tip.sub(way.mul(Math.min(tip.length() - .02, 2.6))), tip, .09);
            if (age == 0) c.sound(Layer.IMPACT, "entity.arrow.shoot", .6f, 1.5f); if (age == ticks) { burst(c, Layer.IMPACT, ParticleKind.CRIT, end, 6, .25); sound(c, Layer.IMPACT, "entity.arrow.hit", end, .7, 1.3); }
        });
    }

    /** Wings that move with the holder. */
    static Effect goldWings(WeaponTheme theme, Anchor anchor, int ticks) {
        Look gold = block(theme), light = Look.block("yellow_stained_glass"), pale = Look.block("ochre_froglight");
        return Clip.on(anchor, ticks + 12, 12, (age, closing, c) -> {
            double open = pop(span(age, 0, 5)) * (1 - closing), beat = .5 * Math.sin(age * .55); if (open < .05) return;
            for (int s = -1; s <= 1; s += 2) {
                int b = (s + 1) / 2 * 18; V root = v(s * .25, 1.35, -.25), joint = root.add(v(s * 1.15, .55 + beat * .5, -.15).mul(open)), end = joint.add(v(s * 1.35, .1 + beat, -.45).mul(open)); c.beam(b, gold, root, joint, .2); c.beam(b + 1, gold, joint, end, .16);
                for (int i = 0; i < 8; i++) { double t = i / 7.0; V from = t < .5 ? root.lerp(joint, t * 2) : joint.lerp(end, t * 2 - 1), way = v(s * (.15 + t * .75), -.9 + t * .6 + beat * .3 * t, -.45 - .25 * t).unit(); box(c, b + 2 + i, i % 2 == 0 ? gold : pale, from.add(way.mul(.55 * open)), v(.3, (1.05 + .55 * t) * open, .05), orient(way, v(0, .3, 1))); if (i > 0 && i < 8) box(c, b + 10 + i % 8, light, from.add(way.mul(.3 * open)).add(v(0, .03, .07)), v(.34, .6 * open, .05), orient(way, v(0, .3, 1))); }
            }
            for (int i = 0; i < 2; i++) c.point(Layer.BODY, Paint.dust(theme.color(), 1.2f), v(jitter(c.seed() + age, i) * 2, 1.2, -.6));
            if (age == 0) { c.sound(Layer.IMPACT, "item.elytra.flying", .3f, 1.5f); c.sound(Layer.IMPACT, "entity.ender_dragon.flap", .5f, 1.5f); c.sound(Layer.BODY, "entity.chicken.ambient", .5f, .6f); }
        });
    }
    /** Feathers come down along the way that was flown. */
    static Effect featherRain(WeaponTheme theme, int first, int apart, double length) {
        Look gold = block(theme), pale = Look.block("ochre_froglight"), shaft = Look.block("smooth_quartz");
        return Clip.of(first + apart + 26, (age, c) -> {
            for (int i = 0; i < 15; i++) {
                double land = first + apart * i / 15.0, gone = 1 - in(span(age, first + apart + 14, first + apart + 26)); if (age < land - 8) continue;
                V at = v(jitter(c.seed(), i) * 1.7, fall(age, land - 8, land, 6), length * (i + .5) / 15), way = v(jitter(c.seed(), i + 20) * .35, 1, -.25 + jitter(c.seed(), i + 40) * .2).unit(); Quat turn = orient(way, v(jitter(c.seed(), i + 60), 0, 1)).mul(Quat.axis(V.UP, age < land ? age * .5 : i));
                box(c, i * 3, gold, at.add(way.mul(.85 * gone)), v(.36, 1.15, .05).mul(gone), turn); box(c, i * 3 + 1, pale, at.add(way.mul(1.35 * gone)), v(.22, .55, .06).mul(gone), turn); column(c, i * 3 + 2, shaft, at, way, 1.75 * gone, .07, 0);
                if (age == (int) Math.ceil(land)) { c.point(Layer.IMPACT, Paint.of(ParticleKind.WAX_ON), at.add(up(.3))); c.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), at.add(up(.5))); if (i % 2 == 0) sound(c, Layer.IMPACT, "item.trident.hit_ground", at, .6, 1.5 + i * .03); }
            }
        });
    }

    static Effect bigEgg(WeaponTheme theme, V goal, int land, int pop, double radius) {
        Look shell = Look.block("bone_block"), pale = block(theme), yolk = Look.block("yellow_concrete"), clear = Look.block("white_stained_glass");
        return Clip.of(pop + 22, (age, c) -> {
            V end = c.local(c.origin().add(goal)), from = v(0, 1.5, .8); double t = span(age, 0, land), gone = 1 - in(span(age, pop + 10, pop + 22));
            if (age < land) { V at = from.lerp(end.add(up(.6)), t).add(up(3.2 * swell(t))); Quat turn = Quat.axis(LEFT, age * .35); box(c, 0, shell, at, v(1.15, 1.5, 1.15), turn); box(c, 1, pale, at, v(.9, 1.8, .9), turn); box(c, 2, shell, at, v(1.3, 1.05, 1.3), turn.mul(Quat.axis(V.UP, .78))); c.point(Layer.BODY, Paint.of(ParticleKind.POOF), at); warnAt(c, 3, 0x48FFB84A, end, radius * t); }
            else {
                disc(c, 0, yolk, end.add(up(.05)), V.UP, radius * .5 * out(span(age, land, land + 5)) * gone, .08, .1); disc(c, 4, clear, end.add(up(.03)), V.UP, radius * .72 * out(span(age, land, land + 6)) * gone, .05, .4);
                for (int i = 0; i < 6; i++) { double a = i * 1.047, fly = span(age, land, land + 8); V at = end.add(VfxMath.polar(radius * .75 * out(fly), a, .3 + 1.5 * swell(fly))); double shake = age > land + 8 ? .12 * Math.sin(age * 2.4 + i) : 0; if (age < pop) { box(c, 8 + i * 2, shell, at, v(.46, .62, .46), Quat.axis(V.FORWARD, shake + fly * 6)); box(c, 9 + i * 2, pale, at, v(.36, .74, .36), Quat.axis(V.FORWARD, shake + fly * 6)); } }
                if (age < land + 14) debris(c, 20, shell, 8, end.add(up(.6)), .16, .34, age - land, .4); for (int i = 0; i < 6; i++) if (age >= pop) { V at = end.add(VfxMath.polar(radius * .75, i * 1.047, .5)); for (int k = 0; k < 3; k++) { V way = scatter(c.seed() + i, k); double p = span(age, pop, pop + 12); cube(c, 28 + i * 3 + k, k == 0 ? yolk : k == 1 ? pale : shell, at.add(way.mul(1 * out(p))), (k == 0 ? .8 : .42) * (1 - in(p)), Quat.axis(way, p * 4)); } }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.chicken.egg", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .4f, 1.6f); c.sound(Layer.BODY, "entity.chicken.hurt", .7f, .7f); }
            if (age == land) { burst(c, Layer.IMPACT, ParticleKind.POOF, end.add(up(.6)), 14, .2); sound(c, Layer.IMPACT, "entity.turtle.egg_break", end, 1, .6); sound(c, Layer.IMPACT, "entity.slime.squish", end, .8, .9); }
            if (age == pop) { for (int i = 0; i < 6; i++) burst(c, Layer.IMPACT, i % 2 == 0 ? ParticleKind.POOF : ParticleKind.FIREWORK, end.add(VfxMath.polar(radius * .75, i * 1.047, .5)), 5, .18); sound(c, Layer.IMPACT, "entity.generic.explode", end, .6, 1.5); sound(c, Layer.IMPACT, "entity.chicken.ambient", end, 1, 1.5); sound(c, Layer.BODY, "entity.turtle.egg_hatch", end, 1, 1.2); }
        });
    }
    private static void warnAt(Canvas c, int slot, int argb, V at, double radius) { for (int i = 0; i < 2; i++) mark(c, slot + i, argb, at.add(up(.06 + i * .01)), radius * 1.75, i * Math.PI / 4); }
}
