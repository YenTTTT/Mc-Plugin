package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.items.weapon.art.EmberRelicArts.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the ship, the drums and the contract look like; the living figures stand in RelicBeasts. */
final class EmberRelicVfx {
    private EmberRelicVfx() {}
    /** Ticks from a press to the moment the axe strikes, and to the moment the contract is torn. */
    static final int SWING = 2, RIP = 4;
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }

    // ---- the ship

    /** 15 slots. The ship around a point, turned as a whole. */
    private static void boat(Canvas c, WeaponTheme theme, V at, Quat turn, double size, double swing, double row) {
        Look hull = Look.block("dark_prismarine"), trim = Look.block("warped_planks");
        box(c, 0, hull, at.add(turn.rotate(v(0, .14, .2))), v(1.5, .2, 3.4).mul(size), turn);
        for (int s = -1; s <= 1; s += 2) {
            int b = 1 + (s + 1) / 2 * 4; Quat side = turn.mul(Quat.axis(V.FORWARD, -s * .35));
            box(c, b, hull, at.add(turn.rotate(v(s * .88, .48, 0))), v(.16, .75, 3.1).mul(size), side); box(c, b + 1, trim, at.add(turn.rotate(v(s * 1.02, .86, 0))), v(.2, .12, 3.3).mul(size), side);
            box(c, b + 2, hull, at.add(turn.rotate(v(s * .46, .6, 2))), v(.16, .8, 1.5).mul(size), turn.mul(Quat.axis(V.UP, -s * .68))); box(c, b + 3, hull, at.add(turn.rotate(v(s * .46, .55, -1.75))), v(.16, .7, 1.1).mul(size), turn.mul(Quat.axis(V.UP, s * .85)));
        }
        V stem = at.add(turn.rotate(v(0, .7, 2.6))), rise = turn.rotate(v(0, 1, .35)).unit(), hook = stem.add(rise.mul(1.85 * size)), arm = turn.rotate(v(0, .1, .6)).mul(size);
        column(c, 9, trim, stem, rise, 1.9 * size, .18, 0); c.beam(10, trim, hook, hook.add(arm), .13);
        lamp(c, 11, "soul_lantern", theme.accent(), hook.add(arm).add(v(.3 * Math.sin(swing), -.35, 0)), .55 * size, at.y() + .05);
        column(c, 14, Look.block("stripped_warped_stem"), at.add(turn.rotate(v(-1.15, .2, -.9))), turn.rotate(v(-.35, 1, -.45 + .4 * Math.sin(row))), 2.6 * size, .1, 0);
    }
    /** 6 slots. The mist the ship pushes aside; the faster, the longer. */
    private static void mist(Canvas c, int slot, double run, double size) {
        for (int i = 0; i < 6; i++) {
            double back = (run + i * .7) % 4.2; int s = i % 2 == 0 ? 1 : -1;
            box(c, slot + i, Look.block("light_blue_stained_glass"), v(s * (.9 + back * .35), .12, 1.6 - back), v(.4, .16, .9).mul(size * (1 - back / 4.5)), Quat.axis(V.UP, s * -.4));
        }
    }
    /** Moves with the holder, who stands in it, and then lies there for a while. */
    static Effect ferry(WeaponTheme theme, Anchor anchor, int ticks, int moored) {
        return Clip.on(anchor, ticks + moored + 10, 10, (age, closing, c) -> {
            double size = out(span(age, 0, 4)) * (1 - closing); boolean sails = age < ticks;
            if (size < .05 || anchor.phase == HANDED_ON) return;
            boat(c, theme, V.ZERO, Quat.axis(LEFT, sails ? -.12 + .08 * Math.sin(age * .5) : .04 * Math.sin(age * .25)), size, age * .2, age * .4);
            mist(c, 15, Math.min(age, ticks) * .5 + Math.max(0, age - ticks) * .06, size);
            if (sails || age % 4 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SCULK_SOUL), v(jitter(c.seed(), age), .3, -1.6));
            if (sails) c.point(Layer.BODY, Paint.moving(ParticleKind.SPLASH, V.UP, .1), v(jitter(c.seed(), age + 40) * 1.4, .2, 2));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.player.splash.high_speed", .6f, .7f); c.sound(Layer.BODY, "particle.soul_escape", 1, .6f); } else if (sails && age % 5 == 0) c.sound(Layer.BODY, "entity.boat.paddle_water", 1, .7f);
            if (age == ticks + 2) c.sound(Layer.BODY, "block.wood.place", .8f, .6f);
        });
    }
    /** How far the ship without its passenger has come: it takes a moment to gather way. */
    static double sail(double t) { return .3 * t + .7 * t * t; }
    /** The ferryman stands up in the stern and takes the ship away; at the end it goes down with its bow in the air. */
    static Effect shipLeaves(WeaponTheme theme, Anchor anchor, int ticks) {
        Look cloak = Look.block("cyan_terracotta"), hood = Look.block("black_wool"), eye = Look.block("sea_lantern");
        return Clip.on(anchor, ticks + 22, 6, (age, closing, c) -> {
            double sink = in(span(age, ticks + 1, ticks + 20)), size = 1 - .5 * closing, pitch = -.1 - .3 * swell(span(age, 0, 8)) - 1.05 * out(span(age, ticks, ticks + 10)); Quat turn = Quat.axis(LEFT, pitch); V at = up(-3.4 * sink);
            boat(c, theme, at, turn, size, age * .9, age * .8);
            mist(c, 15, age * .9, Math.max(0, 1.5 - 1.5 * sink));
            double tall = pop(span(age, 0, 5)); V feet = at.add(turn.rotate(v(0, .25, -1.35))), lean = turn.rotate(v(0, 1, .12 + .16 * Math.sin(age * .8))).unit(), neck = feet.add(lean.mul(1.45 * tall));
            column(c, 21, cloak, feet, lean, 1.5 * tall, .62, 0); column(c, 22, cloak, feet, lean, .7 * tall, .8, .78);
            cube(c, 23, hood, neck.add(lean.mul(.22)), .5 * tall, turn); box(c, 24, BLACK, neck.add(lean.mul(.2)).add(turn.rotate(v(0, 0, .22))), v(.34, .34, .1).mul(tall), turn);
            for (int s = -1; s <= 1; s += 2) cube(c, 26 + s, eye, neck.add(lean.mul(.24)).add(turn.rotate(v(s * .09, 0, .28))), .07 * tall, turn);
            c.beam(26, cloak, neck.sub(lean.mul(.25)).add(turn.rotate(v(-.25, 0, 0))), at.add(turn.rotate(v(-1.4, 1.35, -1.1 + .2 * Math.sin(age * .8)))), .17);
            if (age < ticks) for (int i = 0; i < 3; i++) { c.point(Layer.BODY, Paint.of(ParticleKind.SOUL_FLAME), v(jitter(c.seed() + age, i), .2, -1.8 - noise(c.seed() + age, i + 9))); c.point(Layer.BODY, Paint.moving(ParticleKind.SPLASH, V.UP, .1), v(jitter(c.seed() + age, i + 20) * 1.5, .2, 2.2)); }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.player.splash.high_speed", .7f, .9f); c.sound(Layer.BODY, "entity.allay.item_thrown", .5f, .5f); }
            if (age < ticks && age % 4 == 1) c.sound(Layer.BODY, "entity.boat.paddle_water", 1, .8f + age * .02f);
            if (age == ticks) { c.sound(Layer.IMPACT, "entity.player.splash", .8f, .5f); c.sound(Layer.IMPACT, "particle.soul_escape", 1, .5f); burst(c, Layer.IMPACT, ParticleKind.SCULK_SOUL, up(.4), 12, .1); circle(c, Layer.IMPACT, Paint.of(ParticleKind.SPLASH), up(.1), V.UP, 1.9, 24, 0); }
        });
    }

    // ---- the drums

    private static int beatOf(int age) { return age < FIRST ? -1 : Math.min(BEATS, (age - FIRST) / APART); }
    /** The drums stay where they rose and play their song to the end. */
    static Effect warDrums(WeaponTheme theme, double radius) {
        Look shell = Look.block("red_terracotta"), skin = Look.block("stripped_birch_log"), band = Look.block("gold_block"), bone = Look.block("bone_block"), shock = Look.block("orange_stained_glass");
        int last = FIRST + BEATS * APART;
        return Clip.of(last + 14, (age, c) -> {
            int nth = beatOf(age); double since = nth < 0 ? 99 : age - FIRST - nth * APART, hit = 1 - span(since, 0, 6), up = pop(span(age, 0, 8)) * (1 - in(span(age, last + 5, last + 14))), size = 1.25 * up * (1 + .12 * hit);
            if (up < .05) return;
            double next = nth < 0 ? span(age, 0, FIRST) : nth == BEATS ? 0 : since / APART;
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + .78; V at = VfxMath.polar(radius * 1.12, a, 0), tilt = VfxMath.polar(-.35, a, 1).unit();
                for (int k = 0; k < 2; k++) {
                    column(c, i * 8 + k, shell, at, tilt, size, size * .78, k * Math.PI / 4); column(c, i * 8 + 2 + k, skin, at.add(tilt.mul(size)), tilt, .1, size * .84, k * Math.PI / 4);
                    column(c, i * 8 + 4 + k, band, at.add(tilt.mul(size * .46)), tilt, .14 * size, size * .9, k * Math.PI / 4);
                    V side = leftOf(VfxMath.polar(1, a, 0)).mul(k == 0 ? .5 : -.5); double lift = (nth + 1 + k) % 2 == 0 ? .2 + 1.1 * swell(next * .5) * (next < .86 ? 1 : (1 - next) / .14) : .3;
                    column(c, i * 8 + 6 + k, bone, at.add(tilt.mul(size + .08 + lift * .5)).add(side), side.mul(1.4).add(up(lift)), .9 * up, .1, 0);
                }
                if (since == 0) burst(c, Layer.IMPACT, ParticleKind.CLOUD, at.add(tilt.mul(size)), 3, .08);
            }
            if (nth > 0) shock(c, 32, shock, V.ZERO, radius, 12, since / 9);
            if (age == 0) c.sound(Layer.BODY, "item.goat_horn.sound.2", .5f, .8f);
            if (nth >= 0 && since == 0) { c.sound(Layer.IMPACT, "block.note_block.basedrum", 1, .5f); c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1, .7f); }
        });
    }
    /** Around the holder: the outer ring closes at a steady pace and meets the inner one, which is as wide as the axe reaches, exactly on the beat. */
    static Effect beat(WeaponTheme theme, Anchor anchor, double radius) {
        Look gold = Look.block("gold_block"), hot = Look.block("shroomlight"), dim = Look.block("orange_stained_glass");
        int last = FIRST + BEATS * APART;
        return Clip.on(anchor, last + 10, 5, (age, closing, c) -> {
            int nth = beatOf(age); double since = nth < 0 ? age - FIRST + APART : age - FIRST - nth * APART, flash = nth < 0 ? 0 : 1 - span(since, 0, 5), shown = out(span(age, 0, 6)) * (1 - closing);
            if (shown < .05) return;
            ring(c, 0, flash > .3 ? hot : gold, up(.06), V.UP, radius, 12, (.07 + .16 * flash) * shown, 0);
            if (nth < BEATS && age > 2) { double t = since / APART; ring(c, 12, t > .8 ? hot : dim, up(.1), V.UP, radius + 4 * (1 - t), 12, (.09 + .09 * t) * shown, 0); }
            int hits = (int) anchor.value;
            for (int i = 0; i < hits; i++) { V at = VfxMath.polar(radius, i * Math.PI / 2, .3 + .08 * Math.sin(age * .5 + i)); cube(c, 24 + i, block(theme), at, .3 * shown, Quat.axis(v(1, 1, 0), age * .15)); if (age % 3 == i % 3) c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, V.UP, .04), at); }
            if (nth < BEATS && age > 2) { if (since == APART - 9) c.sound(Layer.BODY, "block.note_block.hat", .6f, .8f); if (since == APART - 4) c.sound(Layer.BODY, "block.note_block.hat", .8f, 1.2f); }
        });
    }
    /** One turn of the axe around the holder, a whole one or half of one. The nth in a row burns brighter; 0 is the first of the song. */
    static Effect turn(WeaponTheme theme, Anchor anchor, double radius, int nth, boolean weak) {
        Look metal = Look.block("netherite_block"), trail = weak ? Look.block("gray_stained_glass") : Look.block(nth >= 3 ? "shroomlight" : "orange_stained_glass");
        return Clip.on(anchor, 13, 5, (age, closing, c) -> {
            double t = out(span(age, 0, 6)), whole = weak ? Math.PI : Math.PI * 2, a = (weak ? Math.PI / 2 : .5) - whole * t, thick = 1 - in(span(age, 4, 12)), high = weak ? .55 : .95, reach = radius - .5;
            V way = VfxMath.polar(1, a, 0), side = VfxMath.polar(1, a - Math.PI / 2, 0), head = way.mul(reach - .3).add(up(high)); Quat flat = Quat.look(way, V.UP);
            if (age < 8) { column(c, 0, Look.block("dark_oak_log"), way.mul(1.25).add(up(high)), way, reach - 1.2, .13, 0); box(c, 1, metal, head.add(side.mul(.42)), v(.95, .12, .95), flat); box(c, 2, block(theme), head.add(side.mul(.95)), v(.16, .1, 1.5), flat); }
            for (int i = 0; i < 12; i++) {
                double from = i / 12.0, to = (i + 1) / 12.0; if (to > t + .01) break;
                double lag = in(from) * .4 + .6, width = (weak ? .3 : .5 + .12 * nth) * thick * lag; V p = VfxMath.polar(reach, (weak ? Math.PI / 2 : .5) - whole * from, high), q = VfxMath.polar(reach, (weak ? Math.PI / 2 : .5) - whole * to, high);
                box(c, 3 + i, i % 3 == 0 && !weak ? block(theme) : trail, p.lerp(q, .5), v(width, .05, q.sub(p).length() * 1.05), Quat.look(q.sub(p), V.UP));
            }
            if (!weak && nth > 0) shock(c, 15, Look.block("gold_block"), V.ZERO, radius, 12, span(age, SWING, 11));
            if (nth == BEATS && age >= SWING) for (int i = 0; i < 8; i++) { double r = span(age, SWING, 12); crystal(c, 27 + i * 2, i % 2 == 0 ? Look.block("shroomlight") : block(theme), VfxMath.polar(radius * (.55 + .4 * out(r)), i * Math.PI / 4 + .4, 0), VfxMath.polar(.4, i * Math.PI / 4 + .4, 1), 1.5 * swell(.15 + r * .85), .35 * (1 - closing), i); }
            if (age == 0) c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, weak ? 1.3f : .6f);
            if (age != SWING) return;
            if (weak) { c.sound(Layer.IMPACT, "block.note_block.didgeridoo", .7f, .6f); c.sound(Layer.IMPACT, "block.wood.hit", 1, .6f); return; }
            circle(c, Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, theme.block()), up(.1), V.UP, radius * .8, 18, 0);
            c.sound(Layer.IMPACT, "entity.player.attack.crit", .8f, .6f); if (nth > 0) { c.sound(Layer.IMPACT, "block.note_block.bell", .9f, .6f + .2f * nth); c.sound(Layer.IMPACT, "entity.ravager.step", 1, .7f); }
            if (nth == BEATS) { c.sound(Layer.IMPACT, "item.goat_horn.sound.2", .6f, 1.2f); circle(c, Layer.IMPACT, Paint.moving(ParticleKind.FLAME, V.UP, .12), up(.2), V.UP, radius * .9, 24, 0); }
        });
    }

    // ---- the contract

    /** Around the holder; every hook stays on somebody who signed. After the pull the chains hang loose until the contract runs out. */
    static Effect bindingContract(WeaponTheme theme, Anchor anchor, List<Anchor> hooks, int pull, int valid) {
        Look iron = Look.block("netherite_block"); int end = pull + valid;
        return Clip.on(anchor, end + 9, 9, (age, closing, c) -> {
            if (anchor.phase == HANDED_ON) return;
            double gone = 1 - in(closing), open = out(span(age, 0, 8)), calm = 1 - .45 * span(age, pull, pull + 10);
            for (int i = 0; i < 2; i++) mark(c, i, i == 0 ? theme.color(0x88) : theme.accent(0x60), up(.05 + i * .02), 4.2 * open * gone * calm, age * (i == 0 ? .02 : -.03));
            runes(c, 2, "SIGNHERE", 0xFF000000 | theme.accent(), up(.1), 1.9 * open * calm, age * .02, .7 * gone * calm + .01);
            ring(c, 10, block(theme), up(.07), V.UP, 2.4 * open * calm, 8, .14 * gone, -age * .02);
            for (int i = 0; i < hooks.size(); i++) {
                if (hooks.get(i).ended()) continue;
                V goal = c.local(hooks.get(i).at()), start = VfxMath.polar(1.2 * calm, Math.atan2(goal.x(), goal.z()), .1);
                double t = out(span(age, 4 + i, 10 + i)) * gone, slack = age < pull ? .5 * (1 - span(age, pull - 6, pull)) : .45 * span(age, pull + 2, pull + 10);
                if (t < .05) continue;
                V hook = start.lerp(goal, t);
                chain(c, 18 + i * 6, start, hook, 6, slack, age < pull ? 1.1 : .75); cube(c, 42 + i, iron, hook, .34, Quat.axis(v(1, 1, 0), age < pull ? age * .2 : pull * .2));
                if (age == 10 + i) { burst(c, Layer.IMPACT, ParticleKind.CRIT, goal, 8, .25); sound(c, Layer.IMPACT, "block.chain.place", goal, 1, .6); sound(c, Layer.BODY, "item.book.put", goal, 1, .8); }
                if (age == pull) { burst(c, Layer.IMPACT, ParticleKind.DAMAGE, goal, 6, .2); burst(c, Layer.IMPACT, ParticleKind.FLAME, goal, 10, .12); }
            }
            if (age % (age < pull ? 3 : 7) == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, V.UP, .05), VfxMath.polar(2.4 * calm, age, .1));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.vex.charge", .7f, .5f); c.sound(Layer.BODY, "item.firecharge.use", .8f, .6f); }
            if (age == pull) { c.sound(Layer.IMPACT, "block.chain.break", 1, .5f); c.sound(Layer.IMPACT, "entity.wither.hurt", .4f, .8f); }
        });
    }
    /** The page stands low in front of the holder and is torn in two. At everybody who signed the chain bursts, and what he owes flies to the holder. */
    static Effect breach(WeaponTheme theme, List<Anchor> signed, Anchor holder) {
        Look page = Look.block("smooth_sandstone"), ink = Look.block("red_nether_bricks"), blood = Look.block("redstone_block"), glass = Look.block("red_stained_glass"), link = Look.block("iron_chain[axis=y]"), hot = Look.block("shroomlight");
        return Clip.large(26, (age, c) -> {
            double rise = pop(span(age, 0, 3)), apart = out(span(age, RIP - 1, 13)), burnt = 1 - in(span(age, 10, 22));
            for (int s = -1; s <= 1; s += 2) {
                int b = (s + 1) / 2 * 8; Quat turn = Quat.axis(V.FORWARD, -s * 1.1 * apart).mul(Quat.axis(LEFT, -.3 - .8 * apart)); V at = v(s * (.33 + 1.5 * apart), .82 * rise + .5 * swell(apart * .8) - .5 * span(age, 10, 24), 2 + .3 * apart); double size = rise * burnt;
                box(c, b, page, at, v(.64, 1.25, .05).mul(size), turn);
                for (int i = 0; i < 3; i++) box(c, b + 1 + i, page, at.add(turn.rotate(v(-s * (.34 + .05 * (i % 2)), .4 - i * .4, 0).mul(size))), v(.2, .2, .045).mul(size), turn.mul(Quat.axis(V.FORWARD, .78 + i)));
                for (int i = 0; i < 3; i++) box(c, b + 4 + i, ink, at.add(turn.rotate(v(s * .04 * i, .38 - i * .24, 0).mul(size))), v(.44 - .07 * i, .08, .09).mul(size), turn);
                cube(c, b + 7, s > 0 ? blood : hot, at.add(turn.rotate(v(s * .1, -.42, -.02).mul(size))), (s > 0 ? .26 : .2 * span(age, 6, 12)) * size, turn.mul(Quat.axis(V.FORWARD, .78)));
                if (age > RIP && age < 20) c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, V.UP, .05), at.add(turn.rotate(v(-s * .35, jitter(c.seed(), age) * .5, 0))));
            }
            V feet = c.local(holder.at());
            for (int i = 0; i < signed.size(); i++) {
                V at = c.local(signed.get(i).at()), home = feet.add(at.sub(feet).unit().mul(.9)).add(up(.4)); int b = 16 + i * 12; double t = span(age, RIP, RIP + 14), jag = envelope(age - RIP, 2, 9, 6);
                if (age < RIP) { for (int k = 0; k < 4; k++) { double a = k * Math.PI / 2 + age * .1; column(c, b + k, link, at.add(VfxMath.polar(.75 - .06 * age, a, -.2)), VfxMath.polar(1, a + Math.PI / 2, 0), .8, 1, 0); } continue; }
                debris(c, b, link, 4, at, .2, .32, age - RIP, .8 * (1 - in(t)));
                for (int k = 0; k < 3; k++) { double a = Math.atan2(at.x() - feet.x(), at.z() - feet.z()) + (k - 1) * 1.1; if (jag > .02) crystal(c, b + 4 + k * 2, k == 1 ? glass : blood, at, VfxMath.polar(1, a, .35 - .3 * k), 1.6 * jag, .3 * jag, k); }
                for (int k = 0; k < 2; k++) { double go = smooth(span(age, RIP + 1 + k, RIP + 8 + k)); if (go > 0 && go < 1) cube(c, b + 10 + k, blood, at.lerp(home, go).add(up((.9 + .3 * k) * swell(go))), (.24 - .05 * k) * (1 - .6 * go), Quat.axis(v(1, 1, 0), age * .4 + k)); }
                if (age == RIP) { burst(c, Layer.IMPACT, ParticleKind.DAMAGE, at, 6, .2); burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 10, .35); sound(c, Layer.IMPACT, "block.chain.break", at, 1, .8); }
            }
            if (age == 0) { c.sound(Layer.BODY, "item.book.page_turn", 1, .6f); c.sound(Layer.BODY, "entity.vex.charge", .4f, .8f); }
            if (age == RIP) { c.sound(Layer.IMPACT, "item.shears.snip", 1, .5f); c.sound(Layer.IMPACT, "entity.wither.break_block", .35f, 1.5f); }
            if (age == RIP + 9 && !signed.isEmpty()) { c.sound(Layer.IMPACT, "entity.experience_orb.pickup", .5f, .5f); c.sound(Layer.BODY, "item.honey_bottle.drink", .5f, .7f); }
        });
    }
}
