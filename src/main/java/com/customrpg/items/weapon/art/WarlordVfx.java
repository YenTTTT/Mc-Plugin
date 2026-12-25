package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of the weapons of the nameless king look like: his crown and the thirteen lamps. */
final class WarlordVfx {
    private WarlordVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }
    static final int CROWN_RISE = 14, CROWN_OUT = 10;
    /** How far the pieces are, from 0 to 1. */
    static double pieces(double age) { double t = span(age, CROWN_RISE, CROWN_RISE + CROWN_OUT * 2); return t <= .5 ? out(t * 2) : 1 - in(t * 2 - 1); }
    static Effect brokenCrown(WeaponTheme theme, double radius) {
        Look gold = Look.block("gold_block"), dark = Look.block("gilded_blackstone"), gem = Look.block("diamond_block"), pale = block(theme);
        int end = CROWN_RISE + CROWN_OUT * 2;
        return Clip.of(end + 12, (age, c) -> {
            double rise = pop(span(age, 0, CROWN_RISE - 4)), far = pieces(age), size = (.75 + .7 * far) * rise, high = 3.1 - 2 * far;
            for (int i = 0; i < 8 && age <= end; i++) {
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
    /** 24 slots. The crown in one piece, or what is left of its eight tines. */
    private static void crown(Canvas c, int slot, WeaponTheme theme, V middle, double size, double spin, double tilt, double left) {
        Look gold = Look.block("gold_block"), dark = Look.block("gilded_blackstone"), gem = Look.block("diamond_block"); Quat lean = Quat.axis(v(1, 0, .4), tilt);
        for (int i = 0; i < 8; i++) {
            boolean there = i < Math.ceil(left * 8 - 1e-6); if (left <= 0 || size < .05) return;
            // They go from both sides in turn, so that what remains still looks like a crown.
            int seat = i * 3 % 8; V out = lean.rotate(VfxMath.polar(1, seat * Math.PI / 4 + spin, 0)), tine = lean.rotate(V.UP).lerp(out, .12).unit(), at = middle.add(out.mul(.95 * size)); double tall = seat % 2 == 0 ? 1.1 : .75;
            box(c, slot + i * 3, seat % 3 == 1 ? dark : gold, at, v(.78, .32, .16).mul(size), orient(tine, out)); if (!there) continue; column(c, slot + i * 3 + 1, seat % 2 == 0 ? gold : block(theme), at, tine, tall * size, .2 * size, 0);
            cube(c, slot + i * 3 + 2, gem, at.add(tine.mul(tall * size)), .2 * size, orient(tine, out).mul(Quat.axis(v(1, 0, 1), .95)));
        }
    }
    /** Where the pieces have come together again: it hangs there and waits. Nobody takes it, so it falls apart. */
    static Effect waitingCrown(Anchor waiting, WeaponTheme theme, int ticks) {
        return Clip.on(waiting, ticks + 14, 14, (age, closing, c) -> {
            if (waiting.ended()) return;
            V at = up(3.1 + .1 * Math.sin(age * .12)); if (closing == 0) crown(c, 0, theme, at, .75, age * .03, .1 * Math.sin(age * .09), 1);
            else for (int i = 0; i < 8; i++) { double t = Math.min(1, closing * 1.5 - i * .04); V out = VfxMath.polar(.75 + .7 * closing, i * Math.PI / 4 + age * .01, 0); if (t > 0) column(c, i * 3, i % 2 == 0 ? Look.block("gold_block") : block(theme), out.add(up(3.1 * (1 - in(t)) + .08)), V.UP.lerp(out, t).unit(), .75 * (1 - in(span(closing, .7, 1))), .16, 0); }
            if (age % 20 == 10 && closing == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.WAX_ON), at.add(VfxMath.polar(.8, age, .3)));
            if (closing > 0 && closing < .1) c.sound(Layer.BODY, "block.chain.break", .5f, 1.6f);
        });
    }
    /** How long the crown needs to the head it is for, how high it sits there, and how wide it is when it falls on somebody. */
    static final int CROWN_SEAT = 8;
    static final double CROWN_HIGH = 2.45, CROWN_WIDE = 1.6;
    /** On the holder. The value of the anchor is the share of tines that are left; as many stand around the feet, where the holder sees them. */
    static Effect wornCrown(Anchor head, WeaponTheme theme, V from, int ticks) {
        Look gold = Look.block("gold_block"); double[] shown = {1};
        return Clip.on(head, ticks + 14, 14, (age, closing, c) -> {
            double t = smooth(span(age, 0, CROWN_SEAT)), left = head.value; int seated = age - CROWN_SEAT;
            V start = c.local(from.add(up(3.1))), at = start.lerp(up(CROWN_HIGH), t).add(up(.8 * swell(t)));
            if (closing == 0 || left <= 0) crown(c, 0, theme, at.add(up(-.12 * swell(span(seated, 0, 5)))), .75 - .2 * t, age * .03 * (1 - t) + 6.28 * t, .5 * swell(t), closing == 0 ? left : 0);
            else for (int i = 0; i < Math.ceil(left * 8); i++) { double drop = in(Math.min(1, closing * 1.4)); V out = VfxMath.polar(.5 + 1 * closing, i * 2.356, 0); column(c, i * 3, i % 2 == 0 ? gold : block(theme), out.add(up(CROWN_HIGH * (1 - drop) + .06)), V.UP.lerp(out, drop).unit(), .45 * (1 - in(span(closing, .7, 1))), .1, 0); }
            for (int i = 0; i < 8; i++) {
                double up = pop(span(seated, i * .5, 5 + i * .5)) * (closing > 0 ? 1 - closing : 1); if (i >= Math.ceil(left * 8 - 1e-6) || up < .05) continue;
                int seat = i * 3 % 8; column(c, 24 + i, seat % 2 == 0 ? gold : block(theme), VfxMath.polar(1.5, seat * Math.PI / 4 + age * .02, 0), V.UP, (seat % 2 == 0 ? .42 : .3) * up, .12, age * .02);
            }
            if (left < shown[0]) { shown[0] = left; for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), VfxMath.polar(1.5, i * 1.57, .4)); }
            if (age == 0) { c.sound(Layer.BODY, "block.beacon.deactivate", .6f, 1.4f); c.sound(Layer.BODY, "item.trident.return", .7f, .6f); }
            if (seated == 0) { ring(c, 32, gold, up(.06), V.UP, 1.5, 12, .08, 0); wave(c, Layer.IMPACT, ParticleKind.WAX_OFF, up(.2), 16, .2); c.sound(Layer.IMPACT, "item.armor.equip_gold", 1, .5f); c.sound(Layer.IMPACT, "block.bell.use", .9f, .5f); c.sound(Layer.IMPACT, "block.beacon.activate", .5f, .7f); }
            if (closing > 0 && closing < .1 && left > 0) { c.sound(Layer.BODY, "block.chain.break", .7f, 1.4f); c.sound(Layer.BODY, "block.amethyst_block.chime", .7f, .5f); }
        });
    }
    /** From the crown: one tine leaves it, turns over once and goes in. */
    static Effect tine(WeaponTheme theme, V goal, int flight, int nth) {
        Look gold = Look.block("gold_block"), gem = Look.block("diamond_block");
        return Clip.of(flight + 9, (age, c) -> {
            V end = c.local(c.origin().add(goal)), way = end.unit(); double t = span(age, 0, flight), since = age - flight, gone = 1 - in(span(since, 1, 9)); V tip = since < 0 ? end.mul(in(t)).add(up(.5 * swell(t))) : end;
            column(c, 0, gold, tip.add(way.mul(.15)), way.mul(-1), 1.15 * gone, .17 * gone, 0); column(c, 1, block(theme), tip.add(way.mul(.25)), way.mul(-1), .5 * gone, .1 * gone, .78); cube(c, 2, gem, tip.sub(way.mul(1 * gone)), .2 * gone, Quat.axis(v(1, 0, 1), .95));
            if (since < 0) { c.beam(3, Look.block("yellow_stained_glass"), end.mul(.12), tip, .1); c.point(Layer.BODY, Paint.dust(theme.accent(), 1.1f), tip); return; }
            for (int i = 0; i < 5; i++) { V out = VfxMath.rotate(leftOf(way), way, i * 1.257 + nth); column(c, 4 + i, i % 2 == 0 ? gold : gem, end.add(out.mul(.25 + .5 * out(span(since, 0, 6)))), out.sub(way.mul(.4)), .55 * gone, .07 * gone, 0); }
            if (since == 0) { burst(c, Layer.IMPACT, ParticleKind.WAX_ON, end, 8, .3); sound(c, Layer.IMPACT, "block.amethyst_block.break", end, .8, .7 + nth * .1); sound(c, Layer.IMPACT, "block.note_block.bell", end, .8, Math.pow(2, (nth * 2 - 10) / 12.0)); sound(c, Layer.BODY, "entity.player.attack.crit", end, .7, .7); }
        });
    }
    /** On the one it is for: the crown, as large as he is, stands over him for a moment. Then it is too heavy. */
    static Effect coronation(Anchor king, WeaponTheme theme, int land) {
        Look gold = Look.block("gold_block"), pale = block(theme);
        return Clip.on(king, land + 34, 12, (age, closing, c) -> {
            double drop = in(span(age, land - 4, land)), high = 4.6 * (1 - drop) + .16, size = CROWN_WIDE / .95 * pop(span(age, 0, land - 4)) * (1 - closing); int since = age - land;
            double jolt = since < 0 ? 0 : .22 * Math.exp(-since * .35) * Math.cos(since * 1.6);
            // It lands with a gap toward the holder and sinks into the ground, so that he goes on seeing whom he has crowned.
            crown(c, 0, theme, up(high + Math.max(0, jolt) - size * smooth(span(since, 7, 22))), size, Math.PI / 8 + Math.max(0, land - age) * .12, since < 0 ? 0 : .06 * jolt, 1);
            if (age < land) { c.beam(24, Look.block("yellow_stained_glass"), up(.05), up(high), .5 * span(age, 0, land)); warn(c, 25, 0x60000000, CROWN_WIDE * span(age, 0, land), 0); if (age < land - 4) gather(c, Layer.BODY, theme.accent(), up(4.8), 2.6, 7, age, 6); }
            else {
                shock(c, 24, pale, up(.05), 3.4, 12, span(since, 0, 13)); shock(c, 36, gold, up(.05), 2.3, 8, span(since, 2, 11));
                if (since == 0) {
                    c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, theme.accent()), up(1)); burst(c, Layer.IMPACT, ParticleKind.WAX_ON, up(.8), 22, .6); wave(c, Layer.IMPACT, ParticleKind.POOF, up(.2), 20, .3); crumbs(c, "gold_block", up(.3), 1.8, 14);
                    c.sound(Layer.IMPACT, "block.anvil.land", 1, .5f); c.sound(Layer.IMPACT, "block.bell.use", 1, .5f); c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, .7f); c.sound(Layer.BODY, "block.bell.resonate", .7f, .5f);
                }
                if (since == 22) c.sound(Layer.BODY, "block.glass.break", .5f, .5f);
            }
            if (age == 0) { c.sound(Layer.BODY, "block.beacon.power_select", .9f, .6f); c.sound(Layer.BODY, "item.trident.return", .8f, .5f); }
        });
    }

    private static final int LEAVE = 1, FLY = 10;
    /** When the last lamp has arrived, counted from the call. */
    static final int LAMPS_HERE = 12 * LEAVE + FLY;
    private static double way(int i, double since) { return since < 0 ? 0 : smooth(span(since, i * LEAVE, i * LEAVE + FLY)); }
    /** Where a lamp is, from the place where the circle began. Since the call they fly to the goal one after the other; the last one takes the middle. */
    static V lampAt(int i, double radius, double age, double since, V goal) {
        double a = i * Math.PI * 2 / 13, sway = .12 * Math.sin(age * .09 + i), t = way(i, since); V home = VfxMath.polar(radius, a, 1.7 + sway);
        return t == 0 ? home : home.lerp(goal.add(i == 12 ? up(3.4 + sway) : VfxMath.polar(radius, i * Math.PI / 6, 1.7 + sway)), t).add(up(2.4 * swell(t)));
    }
    /** Where the holder called them. When the anchor gets a phase they go to where it is then. */
    static Effect thirteenLamps(Anchor circle, WeaponTheme theme, double radius, int apart, int ticks) {
        int[] called = {-1};
        return Clip.of(ticks + 16, (age, c) -> {
            if (circle.phase > 0 && called[0] < 0) called[0] = age;
            double since = called[0] < 0 ? -1 : age - called[0]; V goal = c.local(circle.at()); boolean together = since >= LAMPS_HERE;
            for (int i = 0; i < 13; i++) {
                double shown = pop(span(age, i * apart, i * apart + 8)) * (1 - in(span(age, ticks + i * .6, ticks + i * .6 + 8))), t = way(i, since); V at = lampAt(i, radius, age, since, goal);
                boolean warm = i == 12 || together; int color = warm ? theme.accent() : theme.color(); double size = (i == 12 ? 1.35 + .35 * t : 1.1) * shown;
                if (t == 1 && i % 2 == 1) cube(c, i * 3, Look.block(warm ? "lantern" : "soul_lantern"), at, size, Quat.IDENTITY);
                else lamp(c, i * 3, warm ? "lantern" : "soul_lantern", color, at.add(up(.4 * (1 - shown))), size, goal.y() * t);
                if (t > 0 && t < 1) for (int k = 0; k < 3; k++) c.point(Layer.BODY, k == 0 ? Paint.of(i == 12 ? ParticleKind.FLAME : ParticleKind.SOUL_FLAME) : Paint.dust(color, 1.2f), at.add(scatter(c.seed() + age, i * 3 + k).mul(.25)));
                if (age == i * apart) { burst(c, Layer.BODY, i == 12 ? ParticleKind.FLAME : ParticleKind.SOUL_FLAME, at, 5, .04); sound(c, Layer.BODY, "block.note_block.chime", at, .8f, (float) Math.pow(2, -1 + i / 7.0)); sound(c, Layer.BODY, "block.candle.ambient", at, 1, 1); }
                if (since == i * LEAVE && i % 2 == 0) sound(c, Layer.BODY, "block.note_block.chime", at, .7, Math.pow(2, -1 + i / 7.0)); if (since == i * LEAVE + FLY && i % 3 == 0) sound(c, Layer.BODY, "block.lantern.place", at, .8, .9);
                if (shown > .5 && (t == 0 || t == 1) && (age + i * 3) % 14 == 0) { V next = i == 12 || !together ? lampAt((i + 5) % 13, radius, age, since, goal) : lampAt(12, radius, age, since, goal); c.point(Layer.OUTLINE, Paint.trail(theme.accent(), next.sub(at), 24), at); }
            }
            V middle = since >= FLY ? goal : V.ZERO;
            if (age > 12 * apart && age < ticks && age % 6 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.FIREFLY), middle.add(VfxMath.polar(radius * noise(c.seed(), age), age, 1 + noise(c.seed(), age + 1))));
            if (age == 12 * apart) { circle(c, Layer.IMPACT, Paint.of(ParticleKind.END_ROD), up(.2), V.UP, radius, 26, 0); c.sound(Layer.IMPACT, "block.beacon.power_select", .9f, 1.1f); }
            if (age == ticks) sound(c, Layer.BODY, "block.fire.extinguish", middle, .5f, 1.4f);
        });
    }
    /** Around the lamp in the middle: twelve look at the thirteenth, and there is light. */
    static Effect together(WeaponTheme theme, double radius) {
        Look clear = Look.block("yellow_stained_glass"), glow = Look.block("ochre_froglight");
        return Clip.of(26, (age, c) -> {
            double thin = 1 - in(span(age, 5, 20)), open = out(span(age, 0, 5)); V heart = up(3.4);
            for (int i = 0; i < 12; i++) { V lamp = VfxMath.polar(radius, i * Math.PI / 6, 1.8); c.beam(i, i % 2 == 0 ? glow : clear, lamp, lamp.lerp(heart, Math.max(.05, open)), .1 * thin + .005); }
            c.beam(12, WHITE, up(.05), up(3 + 9 * open), .22 * thin + .005); c.beam(13, clear, up(.05), up(3 + 7 * open), .75 * thin + .005);
            // The light comes down like a tent and lies on the ground as far as it reaches.
            for (int i = 0; i < 8; i++) { V foot = VfxMath.polar(radius * out(span(age, 1, 8)), i * Math.PI / 4 + .2, .08); c.beam(14 + i, clear, heart, foot, .16 * (1 - span(age, 6, 18)) + .004); }
            ring(c, 22, glow, up(.08), V.UP, .4 + (radius - .4) * out(span(age, 0, 8)), 14, .2 * thin + .005, age * .02);
            for (int i = 0; i < 2; i++) mark(c, 36 + i, theme.accent((int) (0x68 * thin)), up(.05 + i * .012), radius * 1.7 * open, i * Math.PI / 4);
            if (age < 12) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.END_ROD, V.UP, .12), VfxMath.polar(radius * noise(c.seed() + age, i), i * 2 + age, .2));
            if (age == 0) { c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, theme.accent()), heart); burst(c, Layer.IMPACT, ParticleKind.FLAME, heart, 14, .12); c.sound(Layer.IMPACT, "block.bell.use", 1, .8f); c.sound(Layer.IMPACT, "block.beacon.activate", .8f, 1.5f); for (int i = 0; i < 3; i++) c.sound(Layer.BODY, "block.note_block.chime", .8f, new float[]{1, 1.26f, 1.5f}[i]); }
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
