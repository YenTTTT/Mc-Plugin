package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the second presses of the later elite weapons look like. */
final class CaptainAnswerVfx {
    private CaptainAnswerVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }

    /** Beside the holder, facing the log: a winch that turns until the rope is in. */
    static Effect winch(WeaponTheme theme, int ticks) {
        Look wood = block(theme), rope = Look.block("stripped_birch_log"), iron = Look.block("iron_block");
        return Clip.of(ticks + 16, (age, c) -> {
            double s = pop(span(age, 0, 3)) * (1 - in(span(age, ticks + 8, ticks + 16))), spin = -Math.PI * 7 * smooth(span(age, 0, ticks)), shake = age < ticks ? .03 * (age % 2) : 0; V axle = v(-1.1, .75 * s + shake, 1.5); Quat turn = Quat.axis(LEFT, spin);
            for (int i = -1; i <= 1; i += 2) { int b = (i + 1) * 2; for (int k = 0; k < 2; k++) column(c, b + k, wood, axle.add(v(i * .5, .12, 0)), v(0, -1, k == 0 ? .5 : -.5), .95 * s, .16, 0); }
            for (int i = 0; i < 2; i++) box(c, 8 + i, rope, axle, v(.72, .3 + .25 * span(age, 0, ticks), .3 + .25 * span(age, 0, ticks)).mul(s), turn.mul(Quat.axis(LEFT, i * .78)));
            for (int side = -1; side <= 1; side += 2) { int b = 11 + side; V arm = turn.rotate(up(side * .45 * s)); column(c, b, iron, axle.add(v(-.66, 0, 0)), arm, .45 * s, .09, 0); column(c, b + 1, wood, axle.add(v(-.66, 0, 0)).add(arm), v(-1, 0, 0), .3 * s, .1, 0); }
            if (age < ticks && age % 2 == 0) c.soundAt(Layer.BODY, axle, "block.wooden_trapdoor.close", .5f, 1 + .8f * age / ticks);
            if (age == 0) { c.soundAt(Layer.IMPACT, axle, "item.crossbow.loading_start", 1, .5f); c.soundAt(Layer.BODY, axle, "block.chain.place", 1, .6f); }
            if (age == ticks) { V at = v(0, .3, 2.4); crumbs(c, theme.block(), at, 1, 12); for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, i * .63, .2), .15), at); c.soundAt(Layer.IMPACT, at, "block.wood.fall", 1, .5f); c.soundAt(Layer.IMPACT, at, "entity.player.attack.knockback", 1, .6f); }
        });
    }

    /** For how many ticks the fire that was kicked off flies, and where it is. */
    static final int KICK = 7;
    static double kick(double age, double range) { return .9 + (range - 1.9) * out(span(age, 2, KICK + 1)); }
    /** From where the holder jumped off: three claws of a hind foot draw half moons of fire that run ahead. */
    static Effect fireKick(WeaponTheme theme, double range) {
        Look hot = Look.block("shroomlight"), glow = block(theme), fire = Look.block("fire");
        return Clip.of(KICK + 22, (age, c) -> {
            double up = out(span(age, 0, 3)), thin = 1 - in(span(age, KICK - 1, KICK + 7)), far = kick(age, range);
            for (int claw = 0; claw < 3 && thin > .02; claw++) {
                double tall = claw == 1 ? 1.7 : 1.35, x = (claw - 1) * .62; V last = null; int parts = 7;
                for (int k = 0; k <= parts; k++) {
                    double a = -.35 + (Math.PI * .8) * up * k / parts; V at = v(x, Math.max(.05, 1.05 + tall * -Math.cos(a) * .85), far - 1 + tall * .8 * Math.sin(a));
                    if (last != null) { double w = (.08 + .2 * Math.sin(Math.PI * k / (parts + 1))) * thin; c.beam(claw * 14 + k - 1, hot, last, at, w); c.beam(claw * 14 + 6 + k, glow, last.lerp(v(x, 1.05, far - 1), .14), at.lerp(v(x, 1.05, far - 1), .14), w); }
                    last = at;
                }
            }
            for (int i = 0; i < 5; i++) { double z = .9 + (range - .9) * (i + .5) / 5, t = span(age, 3 + i * 1.5, 16 + i * 2.5); if (t > 0 && t < 1) c.model(42 + i, fire, v(.25 * jitter(c.seed(), i), .4 * swell(t), z), v(.6, .8 * swell(t) + .02, .6), Quat.axis(V.UP, i)); }
            if (age < KICK) for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, v(0, 1, .4), .08), v((i - 1.5) * .4, .2 + noise(c.seed() + age, i) * 2, far - .3));
            // The way of the somersault, backward.
            if (age < 9) { double t = age / 9.0; for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.of(i == 0 ? ParticleKind.LAVA : ParticleKind.SMALL_FLAME), v(jitter(c.seed() + age, i) * .4, .3 + 5.6 * t * (1 - t), -4 * t)); }
            if (age == 0) { c.sound(Layer.IMPACT, "item.firecharge.use", 1, 1.3f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .7f); c.sound(Layer.BODY, "entity.ravager.attack", .6f, 1.5f); } if (age == 10) c.soundAt(Layer.BODY, v(0, 0, -4), "entity.wolf_angry.pant", .8f, .8f);
        });
    }

    /** Around the hole. It bursts at one tick and burns low until another. */
    static Effect eruption(WeaponTheme theme, int burst, int end, double radius, double deep) {
        Look hot = Look.block("shroomlight"), glow = block(theme), fire = Look.block("fire"), dark = Look.block("blackstone");
        return Clip.of(end + 10, (age, c) -> {
            double gone = 1 - in(span(age, end, end + 10)), jet = swell(span(age, burst - 2, burst + 8));
            for (int i = 0; i < 5; i++) { double tall = (i == 0 ? 3 : .7 + .6 * noise(c.seed(), i)) * jet; V foot = i == 0 ? V.ZERO : VfxMath.polar(.75, i * 1.57 + .4, 0); column(c, i, i == 0 ? hot : glow, foot, up(1).add(foot.mul(.25)), tall, (i == 0 ? .5 : .32) * Math.min(1, jet * 2), i + age * .3); }
            debris(c, 5, age / 3 % 2 == 0 ? hot : glow, 8, up(.4), .2 * radius / 3, .55, age - burst, age < burst ? 0 : .4 * (1 - span(age, burst + 16, burst + 24)) + .01);
            box(c, 42, BLACK, up(.02), v(CaptainVfx.SLAB * 2, .05, deep).mul(gone), Quat.IDENTITY); box(c, 43, hot, up(.045), v(CaptainVfx.SLAB * 1.6, .05, deep * .8).mul(gone * (.9 + .06 * Math.sin(age * .6))), Quat.IDENTITY);
            // Low fire in the whole circle for as long as it hurts, but not at the feet of the holder.
            for (int i = 0; i < 11; i++) { double lit = pop(span(age, burst + i % 5, burst + 5 + i % 5)) * gone; if (lit < .05) continue; double far = radius * Math.sqrt((i + .6) / 11), flick = .75 + .25 * Math.sin(age * .5 + i * 2); V at = VfxMath.polar(far, i * 2.4, .38 * flick * lit); if (at.sub(v(0, .4, -1 - deep / 2)).length() > 1.5) c.model(13 + i, fire, at, v(.62, .76 * flick, .62).mul(lit), Quat.axis(V.UP, i)); }
            if (age >= burst) ring(c, 24, glow, up(.05), V.UP, radius * out(span(age, burst, burst + 5)) + .05, 14, .11 * gone + .006, .1);
            for (int i = 0; i < 4; i++) cube(c, 38 + i, dark, VfxMath.polar(radius, i * 1.57 + .3, .1), .3 * gone * span(age, burst + 3, burst + 6), Quat.axis(scatter(c.seed(), i), 1));
            if (age < burst) gather(c, Layer.BODY, theme.accent(), up(.2), 1.6, 5, age, 4);
            else if (age < end && age % 4 == 0) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.of(ParticleKind.FLAME), VfxMath.polar(radius * noise(c.seed() + age, i), age + i * 2, .3));
            if (age == 0) c.sound(Layer.BODY, "block.lava.pop", 1, .5f);
            if (age == burst) { wave(c, Layer.IMPACT, ParticleKind.FLAME, up(.2), 20, .22); for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.LAVA), up(.6)); c.sound(Layer.IMPACT, "item.firecharge.use", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .7f, .8f); c.sound(Layer.IMPACT, "entity.blaze.shoot", .8f, .5f); }
            else if (age > burst && age < end && (age - burst) % 10 == 0) c.sound(Layer.BODY, "block.fire.ambient", .8f, .8f);
        });
    }

    /** At the holder: the ladle comes down once, and at the same moment the gold bursts off everybody. */
    static Effect knockOff(WeaponTheme theme, List<CaptainVfx.Coat> coats, int strike, double splash) {
        Look gold = block(theme), dull = Look.block("raw_gold_block"), iron = Look.block("iron_block");
        return Clip.large(strike + 24, (age, c) -> {
            double swing = age < strike ? 2.2 - 1.6 * in(span(age, 1, strike)) : .6 + .18 * Math.sin(span(age, strike, strike + 6) * 9) * (1 - span(age, strike, strike + 6)), s = pop(span(age, 0, 2)) * (1 - in(span(age, strike + 6, strike + 12)));
            V hand = v(-.75, .55, .7), way = v(0, Math.sin(swing - .75), Math.cos(swing - .75)); column(c, 0, iron, hand, way, 1.7 * s, .13, 0); box(c, 1, gold, hand.add(way.mul(1.85 * s)), v(.6, .45, .6).mul(s), orient(way, V.UP)); box(c, 2, BLACK, hand.add(way.mul(1.85 * s)).add(orient(way, V.UP).rotate(v(0, 0, .29))), v(.42, .3, .05).mul(s), orient(way, V.UP));
            for (int i = 0; i < coats.size(); i++) {
                var coat = coats.get(i); V middle = c.local(coat.at().at()).add(up(coat.height() * .5)); double t = age - strike, w = coat.width();
                if (t < 0) { for (int k = 0; k < 2; k++) cube(c, 3 + i * 10 + k, gold, middle.add(up((k - .5) * coat.height() * .7)), w * (1.1 + .15 * (age % 2)), Quat.axis(V.UP, k + age * .4)); continue; }
                for (int k = 0; k < 10; k++) {
                    V out = VfxMath.polar(1, k * .628 + i, 0); double run = out(Math.min(1, t / 7)) * splash * (.55 + .45 * noise(c.seed() + i, k)), high = coat.height() * (.35 + .5 * noise(c.seed() + i, k + 20)) + .22 * t - .045 * t * t, small = 1 - in(span(t, 8, 20));
                    V at = middle.sub(up(coat.height() * .5)).add(out.mul(run)).add(up(Math.max(.06, high))); box(c, 3 + i * 10 + k, k % 3 == 0 ? dull : gold, at, v(.5, .1, .34).mul(small * Math.max(1, w)), Quat.axis(scatter(c.seed(), k), t * .5 * (high > .06 ? 1 : .3) + k));
                }
                if (t == 0) { burst(c, Layer.IMPACT, ParticleKind.WAX_ON, middle, 10, .5); burst(c, Layer.IMPACT, ParticleKind.CRIT, middle, 8, .4); if (i < 3) { c.soundAt(Layer.IMPACT, middle, "block.anvil.land", .5f, 1.5f - i * .15f); c.soundAt(Layer.IMPACT, middle, "block.metal.break", 1, .6f + i * .1f); } }
            }
            if (age == strike) { c.sound(Layer.IMPACT, "block.bell.use", .7f, 1.7f); c.sound(Layer.IMPACT, "item.mace.smash_ground", .7f, 1.3f); }
        });
    }

    /** From the debtor to his guarantor: a contract that is signed in the air, and a chain that snaps tight when both pay. Without a goal the chain goes round the debtor himself. */
    static Effect guarantee(WeaponTheme theme, V goal, int pay) {
        Look paper = Look.block("smooth_sandstone"), red = Look.block("red_concrete"), coin = Look.item("gold_nugget");
        return Clip.of(pay + 26, (age, c) -> {
            V to = c.local(c.origin().add(goal)); boolean alone = to.length() < .3; double gone = 1 - in(span(age, pay + 12, pay + 20)), reach = out(span(age, 0, pay - 1)); V sheet = to.mul(.5).add(up(2.7));
            if (alone) for (int k = 0; k < 2; k++) ring(c, 20 + k * 8, Look.block("iron_block"), up(.7 + k * .5), V.UP, (1.5 - .8 * out(span(age, pay - 2, pay))) * Math.max(.1, reach * gone), 8, .1 * gone + .005, k * .4 + age * .1);
            else { V from = up(1.1), end = to.add(up(1.1)); chain(c, 20, from, from.lerp(end, Math.max(.05, reach)), 14, age < pay ? .8 * reach : .25 * Math.sin((age - pay) * 1.6) * Math.exp(-(age - pay) * .25), 1.5 * gone + .01); }
            // The sheet stands across the way so that the holder can read it.
            Quat turn = alone ? Quat.IDENTITY : Quat.axis(V.UP, Math.PI / 2); double open = pop(span(age, 0, 4)) * gone;
            box(c, 0, paper, sheet, v(1.7 * open, 1.05 * open, .05), turn); for (int i = 0; i < 3; i++) box(c, 1 + i, BLACK, sheet.add(up(.33 - i * .19)), v((1.2 - .3 * (i % 2)) * open, .05, .09), turn);
            double sign = span(age, 1, pay); V left = turn.rotate(LEFT), nib = sheet.add(left.mul(-.55 + 1.1 * sign)).add(up(-.3 + .1 * Math.sin(sign * 14)));
            for (int i = 0; i < 6; i++) if (sign > i / 6.0) { double a = i / 6.0, b = Math.min(sign, (i + 1) / 6.0); c.beam(5 + i, red, sheet.add(left.mul(-.55 + 1.1 * a)).add(up(-.3 + .1 * Math.sin(a * 14))), sheet.add(left.mul(-.55 + 1.1 * b + .01)).add(up(-.3 + .1 * Math.sin(b * 14))), .1 * open + .005); }
            if (age < pay + 4) tool(c, 12, "feather", nib.add(up(.45)).add(left.mul(.25)), v(0, -1, 0).add(left.mul(-.5)), turn.rotate(V.FORWARD), 1.1 * open);
            for (int side = 0; side < 2 && age >= pay; side++) { if (side == 1 && alone) break; for (int i = 0; i < 6; i++) { double t = (age - pay) - i * .4, fly = Math.max(0, t); V at = (side == 0 ? V.ZERO : to).add(VfxMath.polar(.14 * Math.min(fly, 9), i * 1.05 + side, Math.max(.08, 1.3 + .3 * fly - .045 * fly * fly))); c.model(36 + side * 6 + i, i == 5 ? Look.item("emerald") : coin, at, .62 * (1 - in(span(age, pay + 16, pay + 26))), Quat.axis(v(1, .5, 0), age * .6 + i)); } }
            if (age == 0) { c.sound(Layer.IMPACT, "item.book.page_turn", 1, .8f); c.sound(Layer.BODY, "block.chain.place", 1, .7f); } if (age == 2) c.sound(Layer.BODY, "ui.cartography_table.take_result", .8f, 1.4f);
            if (age == pay) for (V at : alone ? List.of(V.ZERO) : List.of(V.ZERO, to)) { burst(c, Layer.IMPACT, ParticleKind.WAX_ON, at.add(up(1)), 12, .4); burst(c, Layer.IMPACT, ParticleKind.CRIT, at.add(up(1)), 8, .3); c.soundAt(Layer.IMPACT, at, "block.chain.break", 1, .7f); c.soundAt(Layer.IMPACT, at, "entity.experience_orb.pickup", .9f, .5f); c.soundAt(Layer.IMPACT, at, "entity.player.attack.strong", 1, .8f); }
        });
    }

    /** For how long they turn round, and where they are on the way back. */
    static final int ABOUT = 5;
    static double retreat(double age, int ticks, double far) { double end = Math.min(far, 2.8); return end + (far - end) * (1 - in(span(age, ABOUT - 1, ticks)) * .35 - span(age, ABOUT - 1, ticks) * .65); }
    /** From where the charge began: the three turn on their heels, lower their shields and come home. */
    static Effect aboutTurn(WeaponTheme theme, int ticks, double far) {
        Look rim = Look.block("gold_block");
        return Clip.large(ticks + 12, (age, c) -> {
            double gone = 1 - in(span(age, ticks + 3, ticks + 12)), size = 1.3 * gone; if (size < .05) return;
            for (int lane = -1; lane <= 1; lane++) {
                double turn = smooth(span(age, Math.abs(lane), ABOUT)), run = span(age, ABOUT - 1, ABOUT + 1) * (1 - span(age, ticks, ticks + 4)), z = retreat(age - Math.abs(lane), ticks, far); V face = VfxMath.polar(1, Math.PI * turn * (lane == 0 ? 1 : -lane), 0), feet = v(lane * 2, .35 * swell(turn) + .08 * Math.abs(Math.sin(age)) * run, z);
                rider(c, lane, theme, feet, face, size, Math.sin(age * 1.4) * run, run * .95 * (1 - out(span(age, ticks - 5, ticks - 1))));
                shield(c, 48 + (lane + 1) * 3, block(theme), rim, feet.add(up(.85 * size)).add(face.mul(.5 * size)).add(leftOf(face).mul(.32 * size)), face, 1.05 * size * out(span(age, 2, ABOUT)));
                if (age >= ABOUT && age < ticks) { c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, v(0, .3, 1), .08), feet); c.point(Layer.BODY, Paint.moving(ParticleKind.CRIT, v(0, .2, -1), .2), feet.add(up(1.2)).add(face)); }
                if (age == 2) for (int i = 0; i < 4; i++) c.point(Layer.DECORATION, Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, i * 1.6, .2), .08), feet);
            }
            if (age == 0) { c.soundAt(Layer.IMPACT, v(0, 1, far), "item.armor.equip_netherite", 1, .6f); c.sound(Layer.IMPACT, "item.goat_horn.sound.5", .5f, 1.2f); } if (age == ABOUT - 1) c.soundAt(Layer.IMPACT, v(0, 1, far), "item.shield.block", 1, .6f);
            if (age >= ABOUT && age < ticks && age % 2 == 0) c.soundAt(Layer.BODY, v(0, 1, retreat(age, ticks, far)), "entity.iron_golem.step", 1, .9f); if (age == ticks + 2) c.sound(Layer.BODY, "item.armor.equip_iron", .8f, .7f);
        });
    }
    private static void rider(Canvas c, int lane, WeaponTheme theme, V feet, V face, double size, double stride, double level) { CaptainVfx.rider(c, (lane + 1) * 16, theme, lane, feet, face, size, stride, level); }

    /** From the old place of the chair along its way: the white glove of an usher gives it a push. */
    static Effect reseat(WeaponTheme theme, int go, int ticks, double far) {
        Look glove = Look.block("white_wool"), gold = Look.block("gold_block"), skid = Look.block("smooth_quartz");
        return Clip.of(go + ticks + 16, (age, c) -> {
            double s = pop(span(age, 0, go)) * (1 - in(span(age, go + 5, go + 10))), t = out(span(age, go - 1, go + ticks - 1)), back = age < go ? -.6 * swell(age / (double) go) : Math.min(1.1, far * t); V palm = v(0, 1.35, -1.55 + back);
            if (s > .05) { hand(c, 0, glove, palm, V.UP.mul(.25).add(V.FORWARD), up(1).add(V.FORWARD.mul(-.25)), .95 * s, .15); box(c, 6, gold, palm.add(v(0, .02, -.05)), v(.42, .42, .3).mul(s), Quat.axis(LEFT, -.25)); box(c, 7, BLACK, palm.add(v(0, -.12, -.42)), v(.38, .38, .6).mul(s), Quat.axis(LEFT, -.25)); }
            double fade = 1 - in(span(age, go + ticks, go + ticks + 14)); for (int i = 0; i < 4; i++) { double x = i % 2 == 0 ? .6 : -.6, long_ = (far - (i > 1 ? 1 : 0)) * t; if (long_ > .1) box(c, 8 + i, i > 1 ? gold : skid, v(x * (i > 1 ? .8 : 1), .04, long_ / 2), v(.1 * fade, .03, long_), Quat.IDENTITY); }
            if (age >= go && age < go + ticks) for (int s2 = -1; s2 <= 1; s2 += 2) { c.point(Layer.BODY, Paint.moving(ParticleKind.CRIT, v(s2 * .4, .5, -1), .25), v(s2 * .6, .1, far * t)); c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, v(0, .2, -1), .06), v(s2 * .5, .1, far * t)); }
            if (age == go) { burst(c, Layer.IMPACT, ParticleKind.CRIT, v(0, 1.3, 0), 10, .35); c.sound(Layer.IMPACT, "entity.player.attack.knockback", 1, .7f); c.sound(Layer.IMPACT, "block.grindstone.use", .9f, 1.6f); c.sound(Layer.BODY, "entity.villager.trade", .6f, .7f); }
            if (age == go + ticks) { V end = v(0, .2, far); crumbs(c, "quartz_block", end, 1, 8); c.soundAt(Layer.IMPACT, end, "block.wood.place", 1, .5f); }
        });
    }

    /** At the foot of the gate, away from the holder: it leans, falls flat and breaks the ground. */
    static Effect topple(WeaponTheme theme, int land, double range) {
        Look dark = Look.block("polished_deepslate"), glow = Look.block("diamond_block");
        return Clip.of(land + 30, (age, c) -> {
            double lean = Math.toRadians(89) * (age < land ? in(span(age, 0, land)) : 1 - .06 * swell(span(age, land, land + 5))), sink = .9 * in(span(age, land + 18, land + 30));
            CaptainVfx.gate(c.child(0, v(0, .25 * span(age, 0, land) - sink, 0), v(0, -Math.sin(lean), Math.cos(lean))), theme, 0);
            if (age < land) warn(c, 0, theme.accent(0x40), range * .4 * age / land, 0);
            cracks(c, 34, glow, v(0, 0, range / 2), 4, 2.9 * out(span(age, land, land + 4)), .13 * (1 - in(span(age, land + 10, land + 22))));
            if (age == 0) { c.sound(Layer.IMPACT, "block.iron_door.open", 1, .5f); c.sound(Layer.BODY, "entity.warden.step", 1, .6f); } if (age == 4) c.sound(Layer.BODY, "block.chain.break", 1, .5f);
            if (age != land) return;
            for (int i = 0; i < 22; i++) { V at = v((i % 2 == 0 ? 1 : -1) * 2.5, .15, range * (i / 2) / 10.0); c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, v(at.x(), .8, 0), .2), at); } for (int i = -2; i <= 2; i++) { c.point(Layer.IMPACT, Paint.moving(ParticleKind.POOF, v(i * .2, .3, 1), .25), v(i, .2, range)); crumbs(c, dark.id(), v(i, .1, range * .6), 1, 4); }
            c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .8f, .5f); c.sound(Layer.IMPACT, "block.anvil.land", .6f, .5f);
        });
    }
}
