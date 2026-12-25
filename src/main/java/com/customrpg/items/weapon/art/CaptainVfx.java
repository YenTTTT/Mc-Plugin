package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of the later elite weapons look like. A goal is a way in the world from where the effect starts. */
final class CaptainVfx {
    private CaptainVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }
    /** What the log is doing, told by the phase of its anchor. */
    static final int LIES = 1, HAULED = 2;
    /** Moves with the log. A rope runs from its tail to the holder. */
    static Effect siegeBolt(WeaponTheme theme, Anchor log, Anchor hand, int ticks) {
        Look beam = block(theme), iron = Look.block("iron_block"), rope = Look.block("stripped_birch_log"); int[] lain = {0};
        return Clip.on(log, ticks, 10, (age, closing, c) -> {
            double s = 1 - closing, turn = log.phase == LIES ? .3 : age * .1; if (s < .05) return;
            for (int i = 0; i < 2; i++) column(c, i, beam, v(0, 0, -3), V.FORWARD, 3.6, .44 * s, i * .78 + turn);
            spike(c, 2, iron, v(0, 0, .5), V.FORWARD, 1.5, .6 * s); for (int i = 0; i < 3; i++) column(c, 5 + i, i == 1 ? iron : rope, v(0, 0, -2.4 + i * 1.1), V.FORWARD, .2, .56 * s, .4);
            for (int i = 0; i < 4; i++) box(c, 8 + i, Look.block("gray_wool"), VfxMath.rotate(up(.45), V.FORWARD, i * Math.PI / 2 + turn).add(v(0, 0, -2.8)), v(.06, .6, .9).mul(s), Quat.axis(V.FORWARD, i * Math.PI / 2 + turn));
            V tail = v(0, 0, -3), end = c.local(hand.at()), way = end.sub(tail);
            if (closing == 0 && way.length() > .5) thread(c, 12, rope, tail, tail.add(way.mul(Math.min(1, 26 / way.length()))), 8, log.phase == LIES ? .3 : .1, .09);
            if (log.phase != LIES && closing == 0) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, scatter(c.seed() + age, i), .06), v(0, 0, -3));
            if (log.phase == LIES && lain[0]++ == 0) { crumbs(c, "coarse_dirt", V.ZERO, .8, 8); burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 14, .4); c.sound(Layer.IMPACT, "item.trident.hit_ground", 1, .5f); c.sound(Layer.IMPACT, "block.wood.break", 1, .6f); }
            if (age == 0) { c.sound(Layer.IMPACT, "item.crossbow.shoot", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .4f, 1.4f); }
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
    /** When the slab comes loose and when it lies on its back, and half its width. */
    static final int PRIED = 6, TURNED = 15;
    static final double SLAB = 1.6;
    /** The slab reaches from one step ahead to its hinge; beyond the hinge it comes down as long again. */
    static double hinge(double range) { return 1 + (range - 1) / 2; }
    /** In front of the holder. The hole stays until its anchor ends. */
    static Effect crustLift(WeaponTheme theme, Anchor hole, double range, int ticks) {
        Look crust = Look.block("blackstone"), under = Look.block("basalt"), glow = block(theme), hot = Look.block("shroomlight"); double hinge = hinge(range), deep = hinge - 1;
        return Clip.on(hole, ticks, 8, (age, closing, c) -> {
            double open = 1 - closing, turn = Math.PI * (.05 * out(span(age, 2, PRIED)) + .95 * in(span(age, PRIED, TURNED))), gone = open * (1 - in(span(age, TURNED + 22, TURNED + 32)));
            Quat tilt = Quat.axis(LEFT, turn);
            for (int i = 0; i < 6 && age >= 2; i++) {
                double x = (i % 3 - 1) * SLAB * 2 / 3, z = -deep * (i / 3 == 0 ? .25 : .75), thick = .34 + .14 * noise(c.seed(), i), broken = age < TURNED ? 0 : .22 * jitter(c.seed(), i + 9);
                V axle = v(0, .05 + .2 * turn / Math.PI, hinge); Quat q = tilt.mul(Quat.axis(v(jitter(c.seed(), i), 0, 1), broken));
                box(c, i * 2, i % 2 == 0 ? crust : under, axle.add(tilt.rotate(v(x, .03, z))), v(SLAB * .64, thick, deep * .48).mul(gone), q);
                box(c, i * 2 + 1, i % 2 == 0 ? glow : hot, axle.add(tilt.rotate(v(x, .01 - thick / 2, z))), v(SLAB * .5, .08, deep * .38).mul(gone), q);
            }
            // A lever under the near edge.
            double pry = out(span(age, 0, 3)) * (1 - span(age, PRIED + 1, PRIED + 4)), down = .75 * in(span(age, 2, PRIED)); V grip = v(-.35, 1.5 - down, .35), foot = v(-.1, .05, 1.35);
            if (pry > .05) { column(c, 12, Look.block("dark_oak_log"), foot, grip.sub(foot), grip.sub(foot).length() * pry, .14, 0); box(c, 13, glow, foot, v(.5, .3, .6).mul(pry), Quat.IDENTITY); }
            if (age >= PRIED) {
                double wide = SLAB * 2 * open, long_ = deep * open, beat = .85 + .08 * Math.sin(age * .25); V middle = v(0, .02, 1 + deep / 2);
                box(c, 14, BLACK, middle, v(wide, .05, long_), Quat.IDENTITY); box(c, 15, glow, middle.add(up(.02)), v(wide * .82, .05, long_ * .8), Quat.IDENTITY); box(c, 16, hot, middle.add(up(.035)), v(wide * .55 * beat, .05, long_ * .5 * beat), Quat.axis(V.UP, .1));
                for (int i = 0; i < 8; i++) { V side = v((i % 2 == 0 ? 1 : -1) * SLAB, .06, 1 + deep * (i / 2 + .5) / 4); cube(c, 17 + i, i % 3 == 0 ? under : crust, side, (.26 + .2 * noise(c.seed(), i + 30)) * open, Quat.axis(scatter(c.seed(), i), 1)); }
                if (age % 5 == 0) { V at = middle.add(v(jitter(c.seed(), age) * SLAB * .7, .1, jitter(c.seed(), age + 1) * deep * .35)); c.point(Layer.BODY, Paint.of(ParticleKind.FLAME), at); c.point(Layer.DECORATION, Paint.moving(ParticleKind.SMOKE, V.UP, .05), at); }
                if (age % 30 == 10 && age > TURNED && closing == 0) sound(c, Layer.BODY, "block.lava.pop", middle, .5, .7);
            }
            if (age == 0) c.sound(Layer.BODY, "item.brush.brushing.gravel", 1, .5f);
            if (age == PRIED) { crumbs(c, "blackstone", v(0, .2, 1.2), 1.2, 10); c.sound(Layer.IMPACT, "block.deepslate.break", 1, .5f); c.sound(Layer.BODY, "entity.iron_golem.damage", .7f, .5f); }
            if (age >= TURNED) shock(c, 25, crust, v(0, .02, hinge + deep / 2), SLAB * 1.5, 10, span(age, TURNED - .5, TURNED + 8));
            if (age == TURNED) { V at = v(0, .3, hinge + deep / 2); for (int i = 0; i < 16; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, i * .4, .25), .2), at.add(VfxMath.polar(1.3, i * .4, 0))); burst(c, Layer.IMPACT, ParticleKind.LAVA, at, 6, .2); sound(c, Layer.IMPACT, "item.mace.smash_ground_heavy", at, 1, .6); sound(c, Layer.IMPACT, "block.stone.break", at, 1, .5); }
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
    /** A body that gold sticks to. */
    record Coat(Anchor at, double width, double height) {}
    static final int COATS = 6;
    /** The gold on everybody whom the ladle met, until it is knocked off or falls off. */
    static Effect gilded(WeaponTheme theme, Anchor gold, List<Coat> coats, int ticks) {
        Look hot = Look.block("shroomlight"), hard = block(theme), dull = Look.block("raw_gold_block");
        return Clip.on(gold, ticks, 6, (age, closing, c) -> {
            for (int i = 0; i < coats.size(); i++) {
                Coat coat = coats.get(i); if (coat.at.ended()) continue;
                V feet = c.local(coat.at.at()); double w = coat.width, h = coat.height, set = out(span(age, 0, 8)) * (1 - closing); Look top = age < 12 ? hot : hard, low = age < 12 ? hot : dull;
                box(c, i * 5, low, feet.add(up(h * .08)), v(w * 1.7, h * .16, w * 1.5).mul(set), Quat.axis(V.UP, .2)); box(c, i * 5 + 1, top, feet.add(v(0, h * .2, 0)), v(w * 1.25, h * .14, w * 1.2).mul(set), Quat.axis(V.UP, -.25));
                box(c, i * 5 + 2, top, feet.add(v(w * .5, h * .74, 0)), v(w * .75, h * .13, w * .95).mul(set), Quat.axis(V.FORWARD, -.25)); box(c, i * 5 + 3, low, feet.add(v(w * .62, h * .56, w * .1)), v(w * .3, h * .3 * set, w * .4), Quat.IDENTITY);
                cube(c, i * 5 + 4, top, feet.add(v(-w * .1, h * 1.02, 0)), w * .55 * set, Quat.axis(v(1, 0, 1), .2));
                if (age == 13) for (int k = 0; k < 4; k++) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .05), feet.add(VfxMath.polar(w, k * 1.6, h * .3)));
                if (closing > 0 && closing < .2) crumbs(c, "gold_block", feet.add(up(h * .4)), w, 5);
            }
            if (age == 13) c.sound(Layer.BODY, "block.metal.place", .8f, .5f); if (age > 13 && age % 12 == 0 && closing == 0) c.sound(Layer.DECORATION, "block.amethyst_block.hit", .3f, .6f + age * .006f);
        });
    }
    /** Follows the target. The stamp comes first, the bill at the end. */
    static Effect taxBill(WeaponTheme theme, Anchor debtor, int stamp, int bill) {
        Look wood = Look.block("stripped_dark_oak_log"), red = Look.block("red_concrete"), paper = Look.block("smooth_sandstone"), coin = Look.item("gold_nugget");
        return Clip.on(debtor, bill + 26, 6, (age, closing, c) -> {
            double lift = age < stamp ? fall(age, stamp - 4, stamp, 2) : 2.4 * smooth(span(age, stamp + 4, stamp + 12)), shown = pop(span(age, 0, 4)) * (1 - span(age, stamp + 8, stamp + 13)) * (1 - closing);
            V at = up(2.3 + lift); box(c, 0, red, at, v(1.6, .18, 1.6).mul(shown), Quat.IDENTITY); box(c, 1, block(theme), at.add(up(.28 * shown)), v(1.5, .4, 1.5).mul(shown), Quat.IDENTITY); column(c, 2, wood, at.add(up(.4 * shown)), V.UP, 1.1 * shown, .4, 0); cube(c, 3, wood, at.add(up(1.6 * shown)), .62 * shown, Quat.axis(V.UP, .78));
            double due = span(age, stamp, bill), open = age < stamp ? 0 : (1 - in(span(age, bill, bill + 8))) * (1 - closing);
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
    private static final String[] TROOPS = {"red_wool", "blue_wool", "purple_wool"};
    /** 15 slots. One of the three suits of armour, with a lance that is raised at rest and level in a charge. Returns where its hand is. */
    static V rider(Canvas c, int slot, WeaponTheme theme, int lane, V feet, V face, double size, double stride, double level) {
        Look cloth = Look.block(TROOPS[lane + 1]); V lance = face.mul(level).add(up(1.02 - level)).unit(), hand = armour(c, slot, block(theme), cloth, feet, face, size, face.add(up(-.1)).sub(leftOf(face).mul(.1)), stride);
        column(c, slot + 10, Look.block("stripped_spruce_log"), hand.sub(lance.mul(size * .9)), lance, 2.9 * size, .1, 0); spike(c, slot + 11, Look.block("iron_block"), hand.add(lance.mul(1.9 * size - .1)), lance, .8 * size, .22 * size);
        box(c, slot + 14, cloth, feet.add(up(1.05 * size)).sub(face.mul(.32 * size)), v(.62, 1.2, .07).mul(size), orient(V.UP, face).mul(Quat.axis(LEFT, .1 + .3 * Math.abs(stride)))); return hand;
    }
    /** From the holder. After the charge they wait at its end until the anchor ends. */
    static Effect pointedCharge(WeaponTheme theme, Anchor squad, int ticks, double length, int end) {
        return Clip.on(squad, end, 2, (age, closing, c) -> {
            double size = 1.3 * pop(span(age, 0, 5)) * (1 - in(span(age, end - 10, end))); if (size < .05 || closing >= 1) return;
            for (int lane = -1; lane <= 1; lane++) {
                double late = age - Math.abs(lane) * 1.5, z = charge(late, ticks, length), run = 1 - span(late, ticks - 2, ticks + 3);
                rider(c, (lane + 1) * 16, theme, lane, v(lane * 2, .08 * Math.abs(Math.sin(age)) * run, z), V.FORWARD, size, Math.sin(age * 1.3) * run, run * .95);
                if (age < ticks) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, v(0, .3, -1), .08), v(lane * 2, .1, z));
            }
            if (age < ticks && age % 3 == 0) c.soundAt(Layer.BODY, v(0, 1, charge(age, ticks, length)), "entity.iron_golem.step", .9f, 1.1f); if (age == ticks + 3) c.soundAt(Layer.BODY, v(0, 1, length), "item.armor.equip_iron", 1, .6f);
            if (age == 0) { c.sound(Layer.IMPACT, "item.goat_horn.sound.1", .5f, 1.1f); c.sound(Layer.BODY, "item.armor.equip_netherite", 1, .7f); }
        });
    }
    /** The chair stands where its anchor is and looks at the holder. Its value is the tick at which the curtain is down. */
    static Effect reservedSeat(WeaponTheme theme, Anchor chair, int sit, int end) {
        Look marble = block(theme), gold = Look.block("gold_block"), red = Look.block("red_wool");
        return Clip.on(chair, end, 10, (age, closing, c) -> {
            double curtain = chair.value, gone = 1 - in(closing), slide = 5 * (1 - out(span(age, 0, sit))); V at = v(0, 0, -slide); Quat q = Quat.IDENTITY;
            box(c, 0, marble, at.add(up(.45 * gone)), v(1.3, .22, 1.2).mul(gone), q); box(c, 1, marble, at.add(v(0, 1.35 * gone, -.62)), v(1.3, 1.9, .2).mul(gone), q); box(c, 2, red, at.add(v(0, .6 * gone, .03)), v(1.05, .12, 1).mul(gone), q); box(c, 3, red, at.add(v(0, 1.35 * gone, -.53)), v(.9, 1.4, .1).mul(gone), q);
            for (int i = 0; i < 4; i++) { int s = i % 2 == 0 ? 1 : -1; if (i < 2) { column(c, 4 + i, gold, at.add(v(s * .6, 0, .5)), V.UP, 1.05 * gone, .14, 0); cube(c, 10 + i, gold, at.add(v(s * .6, 2.4 * gone, -.62)), .26 * gone, Quat.axis(v(1, 0, 1), .78)); box(c, 8 + i, marble, at.add(v(s * .6, 1 * gone, 0)), v(.16, .14, 1.15).mul(gone), q); } else column(c, 4 + i, gold, at.add(v(s * .6, 0, -.55)), V.UP, .5 * gone, .14, 0); }
            double frame = pop(span(age, sit, sit + 8)) * gone * (1 - in(span(age, curtain + 12, curtain + 20))), drop = in(span(age, curtain - 5, curtain)); box(c, 12, gold, up(4.4 * frame), v(4.2, .2, .24).mul(frame), q);
            for (int i = 0; i < 12; i++) {
                double x = (i - 5.5) * .34, length = (.5 + 3.8 * drop) * frame, sway = .16 * Math.sin(i * 1.6 + age * .2); box(c, 13 + i, i % 2 == 0 ? red : Look.block("red_concrete"), v(x, 4.3 * frame - length / 2, 1.1 * drop + .2 + sway), v(.38, length, .14), q);
            }
            if (age == 0) c.sound(Layer.BODY, "block.grindstone.use", .8f, 1.3f); if (age == sit) { crumbs(c, "quartz_block", V.ZERO, .9, 8); c.sound(Layer.IMPACT, "block.wood.place", 1, .5f); c.sound(Layer.BODY, "entity.villager.yes", .5f, .8f); }
            if (age == curtain) { for (int i = -3; i <= 3; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, v(i * .3, .3, 1), .15), v(i * .6, .2, 1.3)); burst(c, Layer.IMPACT, ParticleKind.CRIT, up(1), 12, .3); c.sound(Layer.IMPACT, "entity.player.attack.knockback", 1, .6f); c.sound(Layer.IMPACT, "block.wool.break", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .4f, .9f); }
        });
    }
    static final int PUSHED = 1;
    /** Slots 2 to 31. The gate, its foot so high above the ground. */
    static void gate(Canvas c, WeaponTheme theme, double y) {
        Look stone = block(theme), dark = Look.block("polished_deepslate"), glow = Look.block("diamond_block"); Quat q = Quat.IDENTITY;
        for (int s = -1; s <= 1; s += 2) { int b = 2 + (s + 1) / 2 * 3; box(c, b, stone, v(s * 2.2, y + 1.7, 0), v(.7, 3.4, .9), q); box(c, b + 1, dark, v(s * 2.2, y + 3.6, 0), v(.95, .4, 1.15), q); spike(c, 26 + (s + 1) / 2 * 3, dark, v(s * 2.2, y + 3.7, 0), V.UP, .9, .5); box(c, b + 2, glow, v(s * 2.2, y + 2.3, -.46), v(.18, .7, .05), q); }
        box(c, 8, stone, v(0, y + 3.4, 0), v(3.8, .6, .75), q); c.model(9, Look.rune("NAMELESS", 0xFF000000 | theme.accent()), v(0, y + 3.22, -.4), .42, Quat.axis(V.UP, Math.PI));
        for (int i = 0; i < 9; i++) column(c, 10 + i, dark, v((i - 4) * .42, y, 0), V.UP, 3.2, .12, 0); for (int i = 0; i < 4; i++) box(c, 19 + i, dark, v(0, y + .5 + i * .8, 0), v(3.8, .12, .16), q);
        for (int i = 0; i < 3; i++) box(c, 23 + i, glow, v((i - 1) * .84, y + .08, 0), v(.14, .3, .14), Quat.axis(V.UP, .78));
    }
    /** Around the middle of the gate, seen by the holder. */
    static Effect fallingGate(WeaponTheme theme, Anchor stands, int land, int ticks) {
        Look dark = Look.block("polished_deepslate");
        return Clip.on(stands, land + ticks + 14, 14, (age, closing, c) -> {
            if (stands.phase == PUSHED) return;
            double gone = 1 - in(closing), y = fall(age, 0, land, 11) - 3.6 * (1 - gone) + (age > land && age < land + 4 ? .05 * (age % 2) : 0);
            if (age < land) warn(c, 0, theme.accent(0x40), 2.4 * age / land, 0);
            gate(c, theme, y);
            if (age > land && age < land + ticks && age % 10 == 0) for (int i = 0; i < 7; i++) c.point(Layer.OUTLINE, Paint.dust(theme.accent(), 1.1f), v((i - 3) * .6, .2 + 3 * noise(c.seed() + age, i), 0));
            shock(c, 32, dark, V.ZERO, 3.2, 12, span(age, land, land + 10));
            if (age == land) { for (int i = -3; i <= 3; i++) { crumbs(c, "deepslate", v(i * .7, 0, 0), .6, 4); c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, v(i * .2, .4, -1), .2), v(i * .7, .2, 0)); } c.sound(Layer.IMPACT, "block.iron_door.close", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .8f, .6f); c.sound(Layer.IMPACT, "block.anvil.land", .7f, .6f); }
            if (age == land + ticks) c.sound(Layer.BODY, "block.iron_door.open", .8f, .5f);
        });
    }
}
