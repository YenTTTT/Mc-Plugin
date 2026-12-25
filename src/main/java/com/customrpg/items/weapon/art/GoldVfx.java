package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of the weapons of the molten giant look like: gold that runs, and what stops it. */
final class GoldVfx {
    private GoldVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }
    private static final Look STEAM = Look.block("white_stained_glass"), CRUST = Look.block("obsidian"), CLAMMY = Look.block("light_gray_stained_glass");
    /** Room for 64 models; gone in the moment the anchor ends, because something else stands there from then on. */
    private static Effect large(Anchor anchor, int duration, Clip.Draw draw) {
        return new Effect() {
            @Override public int duration() { return duration; }
            @Override public int modelBudget() { return 64; }
            @Override public boolean done(int age) { return anchor.ended(); }
            @Override public void frame(int age, Canvas canvas) { if (!anchor.ended()) draw.frame(age, canvas); }
        };
    }
    /** How far the crest has come. */
    static double crest(double age, int ticks, double length) { return 1 + (length - 1) * Math.min(1, age / ticks); }
    static Effect moltenCrest(Anchor wave, WeaponTheme theme, int ticks, double length, double width) {
        Look hot = Look.block("ochre_froglight"), gold = block(theme), cold = Look.block("raw_gold_block");
        return large(wave, ticks + 34, (age, c) -> {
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
    static Effect tippedCrucible(Anchor pool, WeaponTheme theme, int pour, int ticks, double radius) {
        Look iron = Look.block("netherite_block"), rim = Look.block("gold_block"), gold = Look.block("ochre_froglight"), cold = Look.block("raw_gold_block");
        return large(pool, pour + ticks + 14, (age, c) -> {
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
    /** How high the glass stands, and how far from it somebody is still caught in it. */
    static final double HIGH = 2.4, CAUGHT = 1.9;
    /** Around the middle of its foot, across the way the wave ran. */
    static Effect glassWall(WeaponTheme theme, int ticks, double width) {
        Look amber = Look.block("orange_stained_glass"), clear = Look.block("yellow_stained_glass"), gold = block(theme);
        return Clip.of(ticks + 16, (age, c) -> {
            double set = pop(span(age, 0, 5)); boolean whole = age < ticks;
            for (int i = 0; i < 9; i++) {
                double x = (i - 4) * width / 9, h = HIGH * (1 - .035 * (i - 4) * (i - 4) + .14 * noise(c.seed(), i)) * set, lean = jitter(c.seed(), i + 30) * .1;
                if (whole) {
                    // Panes that a wave has left behind: each a little crooked, with a frozen lip of gold that still hangs over.
                    box(c, i, i % 2 == 0 ? amber : clear, v(x, h * .46, .1 * jitter(c.seed(), i + 9)), v(width / 8.4, h * .95, .34), Quat.axis(LEFT, lean));
                    box(c, 9 + i, gold, v(x, h * .95, .22), v(width / 8.8, .2 * set, .62), Quat.axis(LEFT, .5 + lean));
                    column(c, 18 + i, gold, v(x + jitter(c.seed(), i + 50) * .2, h * .9, .42), DOWN, (.35 + .5 * noise(c.seed(), i + 60)) * out(span(age, 2, 16)), .09, 0);
                } else {
                    double t = age - ticks, gone = 1 - in(span(t, 2, 16)); V way = v(jitter(c.seed(), i) * .1, .16 + .1 * noise(c.seed(), i + 3), (i % 2 == 0 ? 1 : -1) * .09);
                    for (int k = 0; k < 2; k++) box(c, i + k * 9, k == 0 ? amber : clear, v(x, h * (.3 + k * .45), 0).add(way.mul(t)).sub(up(.03 * t * t * .7)), v(.45, .7, .14).mul(gone), Quat.axis(scatter(c.seed(), i + k * 9), t * .28));
                }
            }
            if (whole) for (int f = 0; f < 3; f++) {
                // The faces are still in there, with their mouths open.
                V face = v((f - 1) * width * .3, HIGH * set * (f == 1 ? .62 : .48), .2); double size = (f == 1 ? 1 : .75) * set;
                for (int s = -1; s <= 1; s += 2) box(c, 27 + f * 3 + (s + 1) / 2, BLACK, face.add(v(s * .2 * size, .2 * size, 0)), v(.16, .1, .2).mul(size), Quat.axis(V.FORWARD, s * -.5));
                box(c, 29 + f * 3, BLACK, face.sub(up(.2 * size)), v(.2, .32, .2).mul(size), Quat.IDENTITY);
            }
            if (age < 9) for (int i = 0; i < 6; i++) { double t = span(age, i % 3, 9); cube(c, 36 + i, STEAM, v((i - 2.5) * width / 6, .3 + 1.6 * t, .5 * (i % 2 == 0 ? 1 : -1)), .9 * swell(t) + .001, Quat.axis(scatter(c.seed(), i), t)); }
            if (whole && age % 16 == 8) c.point(Layer.DECORATION, Paint.of(ParticleKind.WAX_ON), v(jitter(c.seed(), age) * width / 2, 1 + noise(c.seed(), age), .4));
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.WHITE_SMOKE, up(1), 16, .16); for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "yellow_stained_glass"), v(jitter(c.seed(), i) * width / 2, 2 * noise(c.seed(), i + 9), .3)); c.sound(Layer.IMPACT, "block.fire.extinguish", 1, .7f); c.sound(Layer.IMPACT, "block.glass.place", 1, .5f); c.sound(Layer.IMPACT, "block.amethyst_cluster.place", 1, .6f); c.sound(Layer.BODY, "entity.ghast.ambient", .25f, .5f); }
            if (age == ticks) { for (int i = 0; i < 14; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "orange_stained_glass"), v(jitter(c.seed(), i) * width / 2, 2 * noise(c.seed(), i + 9), 0)); c.sound(Layer.IMPACT, "block.glass.break", 1, .6f); }
        });
    }
    /** Around the pool: a bucketful comes down, the gold turns black and bursts, and a column of steam stands where it was. */
    static Effect coldWater(V holder, WeaponTheme theme, int land, double radius) {
        Look water = Look.block("blue_stained_glass"), foam = Look.block("light_blue_stained_glass"), hot = block(theme), wood = Look.block("spruce_planks"), hoop = Look.block("iron_block");
        return Clip.large(land + 34, (age, c) -> {
            double held = Math.min(pop(span(age, 0, 3)), 1 - in(span(age, land + 5, land + 11))), tip = 2 * smooth(span(age, 1, land - 1));
            if (held > .05) {
                V at = v(0, 5, 1.2); Quat turn = Quat.axis(LEFT, -tip); disc(c, 0, wood, at, turn.rotate(V.UP), .72 * held, 1.05 * held, 0); disc(c, 4, hoop, at.add(turn.rotate(up(.3))), turn.rotate(V.UP), .78 * held, .14 * held, .39);
            }
            if (age < land + 4) for (int i = 0; i < 7; i++) {
                double start = 2 + (i % 3) * .5, t = span(age, start, land + (i % 3)); if (t <= 0 || t >= 1) continue;
                V at = v(jitter(c.seed(), i) * (.3 + radius * .4 * t), 5 - 4.7 * in(t), .7 - .7 * t + jitter(c.seed(), i + 9) * radius * .4 * t); box(c, 8 + i, i % 2 == 0 ? water : foam, at, v(1, 1.9, 1).mul(.6 + .6 * t), Quat.axis(scatter(c.seed(), i), age * .15));
            }
            if (age < land) return;
            double since = age - land, gone = 1 - in(span(since, 22, 34));
            for (int i = 0; i < 9; i++) {
                // The crust breaks into plates; each jumps, turns and lies down again.
                double a = i * .7 + .2, far = radius * (i == 0 ? 0 : i % 2 == 0 ? .78 : .5), t = span(since, i % 3 * .6, 15 + i % 3), jump = (1.7 + .9 * noise(c.seed(), i)) * swell(t);
                V at = VfxMath.polar(far * (1 + .15 * t), a, .06), me = c.local(holder); boolean near = v(at.x() - me.x(), 0, at.z() - me.z()).length() < 2.4;
                // Those before the holder's face only rattle.
                box(c, 15 + i, CRUST, at.add(up(near ? jump * .12 : jump)), v(radius * .55, .2, radius * .46).mul(gone), Quat.axis(V.UP, a).mul(Quat.axis(scatter(c.seed(), i), t < 1 ? near ? .12 * Math.sin(t * 19) : t * 6.28 : 0)));
            }
            disc(c, 24, hot, up(.02), V.UP, radius * (1 - .15 * span(since, 0, 16)) * (1 - span(since, 8, 18)), .05, .2);
            for (int i = 0; i < 16; i++) {
                // Hollow, and nothing of it before the holder's face: who was thrown up stays in sight.
                double t = span(since, i * .4, 14 + i * .8); if (t <= 0 || t >= 1) continue;
                double high = 6.5 * out(t), wide = radius * (.6 + .3 * t + .15 * noise(c.seed(), i)); V at = VfxMath.polar(wide, i * 2.4 + t * 1.5, .2 + high), me = c.local(holder);
                if (v(at.x() - me.x(), 0, at.z() - me.z()).length() < radius * .9) continue;
                cube(c, 28 + i, i % 3 == 0 ? CLAMMY : STEAM, at, (.5 + .8 * t) * (1 - in(span(t, .55, 1))) + .01, Quat.axis(scatter(c.seed(), i), t * 2 + i));
            }
            if (since < 14) for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, v(jitter(c.seed() + age, i) * .2, 1, jitter(c.seed() + age, i + 9) * .2), .45), VfxMath.polar(radius * .6 * noise(c.seed() + age, i), i + age, .3));
            if (since == 0) {
                burst(c, Layer.IMPACT, ParticleKind.SPLASH, up(.4), 24, .5); wave(c, Layer.IMPACT, ParticleKind.CLOUD, up(.3), 18, .3); crumbs(c, "obsidian", up(.4), radius, 16);
                c.sound(Layer.IMPACT, "block.fire.extinguish", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.extinguish_fire", 1, .6f); c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .9f, .6f); c.sound(Layer.IMPACT, "block.basalt.break", 1, .5f);
            }
            if (age % 6 == 0 && since > 0 && since < 20) c.sound(Layer.BODY, "block.lava.extinguish", .4f, 1.4f);
        });
    }
}
