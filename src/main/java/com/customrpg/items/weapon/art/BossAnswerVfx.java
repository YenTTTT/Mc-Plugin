package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the second presses of boss weapons look like. */
final class BossAnswerVfx {
    private BossAnswerVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }

    /** Around the holder, who wears it: a suit several sizes too large, so nothing of it is before the eyes. The pieces come from where it stood; phase 1 means its sword is spent. */
    static Effect worn(WeaponTheme theme, Anchor holder, V from, int on, int ticks) {
        Look metal = block(theme), trim = Look.block("polished_deepslate");
        V[] rest = {v(0, 3, 0), v(1.25, 1.35, -.1), v(-1.25, 1.35, -.1), v(0, 1.2, -1.2), v(.42, .3, 0), v(-.42, .3, 0), v(1.2, .8, .3), v(-1.2, .8, .3)}, size = {v(.6, .6, .6), v(.6, .34, .62), v(.6, .34, .62), v(1, 1, .2), v(.36, .5, .4), v(.36, .5, .4), v(.28, .4, .3), v(.28, .4, .3)};
        return Clip.on(holder, ticks + 10, 10, (age, closing, c) -> {
            V stood = c.local(from); double drop = in(closing);
            for (int i = 0; i < rest.length; i++) {
                double t = span(age, i * .6, on - 4 + i * .6), snap = pop(t), swing = .05 * Math.sin(age * .35 + i);
                V start = stood.add(up(rest[i].y() * .75)), at = start.lerp(rest[i], snap).add(up(1.1 * swell(t) + swing * .6)).add(v(rest[i].x() * drop * .8, -rest[i].y() * drop * .9, rest[i].z() * drop * .6));
                Quat turn = Quat.axis(v(1, i % 2 == 0 ? .6 : -.6, 0), 2 * (1 - smooth(t)) + drop * (i % 2 == 0 ? 1.6 : -1.6)).mul(Quat.axis(V.FORWARD, i == 1 ? -.25 : i == 2 ? .25 : 0));
                box(c, i, i == 1 || i == 2 ? trim : metal, at, size[i].mul(1 - .9 * drop), turn);
                if (i == 0) box(c, 8, BLACK, at.add(turn.rotate(v(0, -.02, .28))), v(.46, .14, .1).mul(1 - .9 * drop), turn);
                if (i == 7 && holder.phase == 0) sword(c, 10, new Blade(metal, WHITE, trim, BLACK), at, v(-.35, .85, -.4).unit(), LEFT, 2.1 * out(t) * (1 - drop));
            }
            if (age < on && age % 2 == 0) sound(c, Layer.BODY, "item.armor.equip_iron", up(1), .7, .6 + age * .05);
            if (age == on) { circle(c, Layer.IMPACT, Paint.of(ParticleKind.CRIT), up(.6), V.UP, 1.2, 12, 0); sound(c, Layer.IMPACT, "item.armor.equip_netherite", up(1), 1, .6); sound(c, Layer.IMPACT, "block.anvil.land", up(1), .25, 1.4); }
            if (closing > 0 && closing < .15) { burst(c, Layer.DECORATION, ParticleKind.WHITE_SMOKE, up(1), 12, .06); sound(c, Layer.BODY, "item.armor.equip_chain", up(1), .8, .5); }
        });
    }
    /** From the holder toward the one who was hit: the empty hand cuts downward over the holder's shoulder. */
    static Effect wornCut(WeaponTheme theme, double length, int hit) {
        Look metal = Look.block("iron_block"), trim = Look.block("polished_deepslate");
        return Clip.of(hit + 12, (age, c) -> {
            double gone = 1 - in(span(age, hit + 3, hit + 12)), a = 2.5 - 2.1 * in(span(age, 0, hit)) - .25 * out(span(age, hit, hit + 3)), far = Math.max(1.3, length - 2);
            V grip = v(-.75, 1.9, far * .6), way = v(.28 * (1 - a / 2.5), Math.sin(a), Math.cos(a)).unit();
            sword(c, 0, new Blade(metal, WHITE, trim, BLACK), grip, way, LEFT, 2.6 * gone);
            cube(c, 5, metal, grip.sub(way.mul(.15)), .34 * gone, orient(way, LEFT));
            if (age >= hit - 2) crescent(c, 6, block(theme), grip, LEFT, v(0, .7, .8), 2.4, 125 * out(span(age, hit - 2, hit + 1)), 9, .55 * (1 - in(span(age, hit, hit + 9))));
            if (age == hit) { V at = v(0, 1, length); c.point(Layer.IMPACT, Paint.of(ParticleKind.SWEEP), at); burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 12, .3); sound(c, Layer.IMPACT, "entity.player.attack.sweep", at, 1, .55); sound(c, Layer.BODY, "item.armor.equip_iron", at, 1, .5); }
        });
    }

    /** Under the feet of the rider. The value counts the blocks it rolled. At the end it goes on without him and falls over. */
    static Effect ride(WeaponTheme theme, Anchor stone, int mounted, int end) {
        return Clip.on(stone, end + 26, 24, (age, closing, c) -> {
            double tip = in(span(closing, .3, .62)), size = BossVfx.STONE * (1 - in(span(closing, .8, 1))), on = 2.4 * out(closing), dip = .12 * swell(span(age, mounted, mounted + 5));
            V at = v(0, size * (1 - dip) * (1 - tip) + .33 * tip, on);
            BossVfx.millstone(c, theme, at, VfxMath.rotate(LEFT, V.FORWARD, tip * Math.PI / 2), size, (stone.value + on) / BossVfx.STONE);
            if (closing == 0) {
                // Clods hop out of its way and pass the rider on both sides, which is all he sees of it from up there.
                if (age > mounted) for (int i = 0; i < 8; i++) { double t = (stone.value * .11 + i / 8.0) % 1; cube(c, 12 + i, DUST, v((i % 2 == 0 ? 1 : -1) * (.9 + .5 * noise(c.seed(), i) + t), .1 + 1.5 * swell(t), 8 - 10.5 * t), (.36 + .2 * noise(c.seed(), i + 9)) * swell(t), Quat.axis(v(1, .4, 0), age * .3 + i)); }
                if (age > mounted && age % 2 == 0) { crumbs(c, "dirt", v(0, 0, -.8), .5, 4); c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, v(jitter(c.seed(), age), .5, -1), .1), v(0, .2, -1)); }
                if (age > mounted && age % 4 == 0) sound(c, Layer.BODY, "block.grindstone.use", at, .7, .7 + .02 * (age - mounted));
                if (age == mounted) { burst(c, Layer.IMPACT, ParticleKind.CRIT, up(2.2), 8, .2); crumbs(c, "stone", V.ZERO, 1, 12); sound(c, Layer.IMPACT, "block.stone.place", at, 1, .5); sound(c, Layer.IMPACT, "entity.horse.saddle", at, .8, .7); }
            }
            if (closing > .6 && closing < .64) { wave(c, Layer.IMPACT, ParticleKind.POOF, v(0, .15, on), 14, .15); crumbs(c, "stone", v(0, 0, on), 1.4, 16); sound(c, Layer.IMPACT, "block.anvil.land", at, .5, .5); sound(c, Layer.IMPACT, "block.stone.break", at, 1, .5); }
        });
    }

    /** Around the field. What was sown so far is torn out, turns over in the air and drops; the one in the middle is a heart. */
    static Effect harvest(WeaponTheme theme, double radius, int sown, int pulses, int tear) {
        Look root = block(theme), bulb = Look.block("nether_wart_block"), leaf = Look.block("flowering_azalea_leaves");
        return Clip.large(tear + 30, (age, c) -> {
            for (int i = 0; i < 15; i++) {
                if (i % pulses >= sown) continue;
                V at = BossVfx.seedAt(i, radius); boolean heart = i == 0; double size = heart ? 1.9 : .75 + .35 * noise(c.seed(), i), late = heart ? 0 : 1.5 * noise(c.seed(), i + 30), t = span(age, tear + late, tear + (heart ? 24 : 15 + late));
                double strain = age < tear ? in(age / (double) tear) : 0, high = (heart ? 3.1 : 1.6 + 1.2 * noise(c.seed(), i + 50)) * swell(.5 * out(span(t, 0, .4)) + .5 * in(span(t, .4, 1))), shown = 1 - span(age, tear + (heart ? 24 : 15), tear + (heart ? 30 : 21));
                V way = VfxMath.rotate(V.UP, v(Math.cos(i * 2.4), 0, -Math.sin(i * 2.4)), (heart ? .5 : 2.6) * in(t) + (age < tear ? .22 * Math.sin(age * 2.6 + i) : 0));
                V mid = at.add(up(high + (age < tear ? -.5 : .1))).add(at.mul(.25 * t)); double beat = heart ? 1 + .14 * Math.max(0, Math.sin(age * .9)) : 1;
                column(c, i * 4, root, mid, way, size * (1.15 + .5 * strain) * shown, .26 * size * (1 - .3 * strain), i);
                if (age < tear) { mark(c, i * 4 + 1, 0x90000000 | 0x3A2417, at.add(up(.05)), size * strain * 1.3, i); continue; }
                cube(c, i * 4 + 1, bulb, mid, .55 * size * beat * shown, orient(way, V.FORWARD).mul(Quat.axis(v(1, 0, 1), .6)));
                column(c, i * 4 + 2, root, mid, way.mul(-1), .8 * size * shown, .13 * size, i + 1);
                if (heart) box(c, i * 4 + 3, leaf, mid.add(way.mul(size * 1.05)), v(1.1, .5, 1.1).mul(shown), orient(way, V.FORWARD));
            }
            if (age >= tear && age < tear + 24) for (int i = 0; i < 4; i++) column(c, 60 + i, root, up(3.1 * swell(.5 * out(span(age, tear, tear + 9)) + .5 * in(span(age, tear + 9, tear + 24)))), v(Math.sin(i * 1.57 + .4) * .8, -1, Math.cos(i * 1.57 + .4) * .8), 1.3, .15, 0);
            if (age < tear && age % 2 == 0) { crumbs(c, "rooted_dirt", V.ZERO, radius, 8); sound(c, Layer.BODY, "block.hanging_roots.break", V.ZERO, 1, .5 + age * .05); }
            if (age == tear) {
                crumbs(c, "rooted_dirt", up(.3), radius, 26); wave(c, Layer.IMPACT, ParticleKind.CRIMSON_SPORE, up(.3), 14, .2); burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, up(.3), 12, .2);
                c.sound(Layer.IMPACT, "block.rooted_dirt.break", 1, .5f); c.sound(Layer.IMPACT, "entity.item.pickup", 1, .5f); c.sound(Layer.IMPACT, "block.mangrove_roots.break", 1, .5f);
            }
            if (age == tear + 6 || age == tear + 15) c.sound(Layer.BODY, "entity.warden.heartbeat", 1, 1.1f);
            if (age == tear + 24) { crumbs(c, "nether_wart_block", up(.3), 1, 16); c.sound(Layer.BODY, "block.wart_block.break", 1, .6f); }
        });
    }

    /** Around the foot of the tree. Fruit comes down on the friends, bee nests on the enemies, and then it is bare. */
    static Effect shakenTree(WeaponTheme theme, double radius, int land, List<V> enemies, List<V> friends) {
        Look nest = Look.block("bee_nest"), apple = Look.item("golden_apple"), red = Look.item("apple");
        return Clip.large(land + 26, (age, c) -> {
            double wild = age < land ? Math.sin(Math.PI * Math.min(1, age / 5.0) / 2) * (1 - span(age, land - 4, land + 6)) : 0;
            BossVfx.tree(c, theme, radius, 60 + age, 1 - in(span(age, land + 10, land + 26)), v(.75 * Math.sin(age * 1.5), 0, .3 * Math.sin(age * 1.1)).mul(wild), span(age, 3, land + 10));
            for (int i = 0; i < 14; i++) {
                boolean bad = i < 5, good = i >= 5 && i < 10; List<V> heads = bad ? enemies : friends; int n = bad ? i : i - 5;
                if ((bad || good) && n >= heads.size()) continue;
                V goal = bad || good ? c.local(heads.get(n)) : VfxMath.polar(radius * (.35 + .5 * noise(c.seed(), i)), i * 1.9, 0); double floor = goal.y() + (bad ? 1.9 : good ? 1.2 : .2), late = bad || good ? 0 : i - 11, hung = 3.7;
                double down = in(span(age, land - 9 + late, land + late)), since = age - land - late; V at = v(goal.x(), hung + (floor - hung) * down, goal.z());
                if (bad) {
                    if (since >= 0) { debris(c, 40 + i * 3, nest, 3, at, .16, .3, since, .4 * (1 - span(since, 5, 12))); if (since == 0) { burst(c, Layer.IMPACT, ParticleKind.WAX_ON, at, 8, .3); crumbs(c, "bee_nest", at, .5, 8); sound(c, Layer.IMPACT, "block.beehive.drip", at, 1, .5); sound(c, Layer.IMPACT, "block.wood.break", at, 1, .6); } }
                    else cube(c, 40 + i * 3, nest, at, .85 * out(span(age, 0, 4)), Quat.axis(v(.3, 1, 0), down * 2 + i));
                } else {
                    double size = (good ? .75 : .5) * out(span(age, 0, 4)) * (1 - span(since, good ? 2 : 6, good ? 5 : 11));
                    c.model(50 + i, good ? apple : red, since > 0 && !good ? at.add(up(.4 * swell(since / 6.0))) : at, size + .01, Quat.axis(V.UP, age * .25 + i));
                    if (good && since == 0) { for (int h = 0; h < 3; h++) c.point(Layer.IMPACT, Paint.of(ParticleKind.HEART), at.add(v(jitter(c.seed(), h) * .5, .7, jitter(c.seed(), h + 5) * .5))); sound(c, Layer.BODY, "entity.player.burp", at, .5, 1.3); }
                }
            }
            if (age < land && age % 3 == 0) { c.sound(Layer.BODY, "block.azalea_leaves.break", 1, .6f + .05f * age); crumbs(c, theme.block(), up(3.2), radius * .6, 10); }
            if (age == land + 10) c.sound(Layer.BODY, "block.wood.break", .7f, .5f);
        });
    }
    /** At the bell, +z where the holder looks. The hammer strikes it from behind; radius is 0 when its echo was heard already. */
    static Effect ringOut(WeaponTheme theme, double high, int blow, int ticks, double range, double radius) {
        Look metal = block(theme), clear = Look.block("yellow_stained_glass"), light = Look.block("shroomlight");
        return Clip.large(blow + ticks + 14, (age, c) -> {
            double since = age - blow, gone = 1 - in(span(since, ticks, ticks + 14)), size = BossVfx.BELL * gone, swing = since < 0 ? 0 : -.75 * Math.sin(since * .42) * Math.exp(-since * .07);
            V top = up(high + (BossVfx.HOIST - high) * smooth(span(since, 1, 8)) + size * 1.02);
            bell(c, 0, metal, Look.block("raw_gold_block"), top, size, swing); chain(c, 56, top, top.add(up(2.5)), 4, 0, .5 * gone);
            double a = since < 0 ? 2.1 * (1 - in(span(age, 1, blow))) : .35 * out(span(since, 0, 4)), shown = Math.min(out(span(age, 0, 2)), 1 - span(since, 4, 9)); V hinge = v(0, high + 4.7, -2.3), arm = v(0, -Math.cos(a), -Math.sin(a));
            column(c, 6, Look.block("dark_oak_log"), hinge, arm, 3.1 * shown, .24, 0);
            if (shown > .05) box(c, 7, Look.block("iron_block"), hinge.add(arm.mul(3.1 * shown)), v(.9, .9, 1.5).mul(shown), orient(arm.mul(-1), v(0, Math.sin(a), Math.cos(a))));
            // The mouth of the sound: three hoops of growing size run out one behind the other.
            for (int i = 0; i < 3; i++) {
                double t = span(since, i * 1.6, ticks + i * 1.6), fade = 1 - span(since, ticks + i * 1.6 - 1, ticks + i * 1.6 + 4); if (t <= 0 || fade <= 0) continue;
                ring(c, 8 + i * 12, i == 0 ? light : i == 1 ? metal : clear, v(0, 1.4 + high * (1 - out(t)), .8 + Math.max(0, range - .8) * t), V.FORWARD, (.8 + 1 * out(t)) * (1 - i * .16), 12, (.26 - .05 * i) * fade + .005, i * .26);
            }
            if (radius > 0) shock(c, 44, clear, up(1.2), radius, 12, span(since, 0, 12));
            if (since >= 0 && since < ticks) for (int i = 0; i < 2; i++) crumbs(c, "coarse_dirt", v(i == 0 ? .9 : -.9, .1, range * since / ticks), .4, 3);
            if (since != 0) return;
            circle(c, Layer.IMPACT, Paint.of(ParticleKind.NOTE), v(0, high + 2, .6), V.FORWARD, 1.6, 8, 0); burst(c, Layer.IMPACT, ParticleKind.WAX_ON, v(0, high + 1.8, -1), 14, .4);
            c.sound(Layer.IMPACT, "block.bell.use", 1, .5f); c.sound(Layer.IMPACT, "block.anvil.land", .6f, .7f); c.sound(Layer.BODY, "entity.warden.sonic_boom", .35f, 1.5f); c.sound(Layer.BODY, "block.bell.resonate", 1, .5f);
        });
    }

    /** Hangs between those the clapper touched so far; alone, a target is tied to the holder. Knots are added while it runs. */
    static Effect tether(WeaponTheme theme, Anchor end, Anchor holder, List<Anchor> knots, int ticks) {
        Look line = Look.block("copper_block"), tongue = block(theme);
        return Clip.on(end, ticks, 6, (age, closing, c) -> {
            if (end.phase == 1) return;
            double thin = 1 - closing;
            for (int i = 0; i < knots.size(); i++) {
                V at = c.local(knots.get(i).at()), from = i > 0 ? c.local(knots.get(i - 1).at()) : c.local(holder.at()).add(v(-.35, 0, .4));
                if (i > 0 || knots.size() == 1) thread(c, i * 5, line, from, at, 4, .35 + .1 * Math.sin(age * .4 + i), .07 * thin);
                cube(c, i * 5 + 4, tongue, at.add(up(.75)), (.26 + .05 * Math.sin(age * .5 + i)) * thin, Quat.axis(V.UP, age * .15));
            }
        });
    }
    /** Around the place where they meet. A great clapper stands there and winds the lines up. */
    static Effect reel(WeaponTheme theme, List<Anchor> caught, int clash) {
        Look line = Look.block("copper_block"), tongue = block(theme), clear = Look.block("orange_stained_glass");
        return Clip.of(clash + 16, (age, c) -> {
            double grow = pop(span(age, 0, 4)), gone = 1 - in(span(age, clash + 6, clash + 16)), spin = 2.4 * in(span(age, 0, clash)) * Math.PI, size = grow * gone; V foot = up(2.9 + .5 * (1 - out(span(age, clash - 2, clash))));
            column(c, 0, line, foot, V.UP, 1.9 * size, .2 * size, spin);
            for (int i = 0; i < 2; i++) cube(c, 1 + i, tongue, foot, (.95 - .05 * i) * size, Quat.axis(V.UP, spin + i * Math.PI / 4));
            box(c, 3, tongue, foot.sub(up(.6 * size)), v(.4, .4, .4).mul(size), Quat.axis(V.UP, -spin));
            for (int i = 0; i < caught.size() && age < clash; i++) thread(c, 4 + i * 4, line, foot.add(VfxMath.polar(.4, spin + i * 2.1, 0)), c.local(caught.get(i).at()), 4, .5 * (1 - span(age, 0, 3)), .1);
            ring(c, 26, clear, up(1), V.UP, .4 + 2.2 * out(span(age, clash, clash + 10)), 12, age < clash ? 0.001 : .22 * (1 - span(age, clash, clash + 11)) + .005, age * .1);
            if (age < clash && age % 2 == 0) sound(c, Layer.BODY, "item.crossbow.loading_middle", foot, 1, .7 + age * .1);
            if (age == clash) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, up(1), 18, .4); circle(c, Layer.IMPACT, Paint.of(ParticleKind.NOTE), up(2.4), V.UP, 1, 6, 0);
                c.sound(Layer.IMPACT, "block.bell.use", 1, .7f); c.sound(Layer.IMPACT, "block.note_block.bell", 1, .5f); c.sound(Layer.IMPACT, "block.anvil.land", .4f, 1.2f);
            }
        });
    }
    /** At the place of the verdict, +z toward the holder. The blade comes off its chains and goes round once, from the far side. */
    static Effect appeal(WeaponTheme theme, int down, int round, double radius) {
        Look steel = Look.block("netherite_block"), edge = block(theme), paper = Look.block("smooth_sandstone");
        return Clip.of(down + round + 12, (age, c) -> {
            double low = in(span(age, 0, down)), t = span(age, down, down + round), gone = 1 - in(span(age, down + round, down + round + 9)), a = Math.PI + Math.PI * 2 * t; V out = VfxMath.polar(1, a, 0), high = up((BossVfx.HUNG + .9) * (1 - low) + .85 * low);
            // Hanging it is upright and centred, sweeping it lies flat with one end in the middle and its edge ahead.
            V along = LEFT.lerp(out, low).unit(), face = V.FORWARD.lerp(DOWN, low); Quat turn = orient(face.cross(along), face); double length = 2.9 + (radius - 3.1) * low; V mid = high.add(out.mul((length / 2 + .2) * low));
            box(c, 0, steel, mid, v(length, 1.1, .16).mul(gone), turn); box(c, 1, edge, mid.add(turn.rotate(v(0, -.62, 0))), v(length * 1.02, .5, .12).mul(gone), turn); box(c, 2, WHITE, mid.add(turn.rotate(v(0, -.9, 0))), v(length, .14, .07).mul(gone), turn);
            if (t > 0) crescent(c, 3, edge, up(.85), V.UP, VfxMath.polar(1, a - Math.PI * Math.min(t, .55), 0), radius * .92, 360 * Math.min(t, .55), 14, .5 * (1 - in(span(age, down + round - 2, down + round + 9))));
            for (int i = 0; i < 12; i++) { double b = i * 2.4 + 5 * out(t), r = 1 + (radius - 1) * noise(c.seed(), i) * out(t); box(c, 17 + i, paper, VfxMath.polar(r, b, .2 + 2.4 * noise(c.seed(), i + 20) * swell(.1 + .9 * span(age, down - 2, down + round + 12))), v(.5, .36, .03).mul(out(span(age, down - 2, down + 2)) * gone), Quat.axis(scatter(c.seed(), i), age * .3 + i)); }
            for (int s = -1; s <= 1; s += 2) chain(c, 29 + (s + 1) * 2, v(s, BossVfx.HUNG + 1.5 + 4 * low, 0), v(s, BossVfx.HUNG + 4.4 + 4 * low, 0), 4, 0, .5 * (1 - low) + .001);
            if (age == 0) { c.sound(Layer.IMPACT, "block.chain.break", 1, .6f); c.sound(Layer.BODY, "item.book.page_turn", 1, .5f); }
            if (age == down) { c.sound(Layer.IMPACT, "item.trident.throw", 1, .5f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .5f); }
            if (t > 0 && t < 1) { V tip = VfxMath.polar(radius, a, .8); c.point(Layer.IMPACT, Paint.of(ParticleKind.SWEEP), tip); c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .05), tip); }
            if (age == down + round) c.sound(Layer.IMPACT, "block.anvil.place", .8f, .5f);
        });
    }
    /** 9 slots. The frame of a tomb door standing across +z, its leaves open by an angle. */
    private static void gate(Canvas c, WeaponTheme theme, V foot, double rise, double wide) {
        if (rise < .03) return;
        Look stone = Look.block("chiseled_polished_blackstone"), gold = block(theme); double h = 2.9 * rise;
        for (int s = -1; s <= 1; s += 2) {
            int side = s < 0 ? 0 : 1; box(c, side, gold, foot.add(v(s * 1.1, h / 2, 0)), v(.34, h, .4), Quat.IDENTITY);
            Quat turn = Quat.axis(V.UP, s * -wide); V hinge = foot.add(v(s * .92, h / 2, .1)); box(c, 2 + side, stone, hinge.add(turn.rotate(v(s * -.45, 0, 0))), v(.9, h * .95, .14), turn);
        }
        box(c, 4, gold, foot.add(up(h + .16)), v(2.7, .36, .5), Quat.IDENTITY); box(c, 5, BLACK, foot.add(v(0, h / 2, -.12)), v(1.9, h, .06), Quat.IDENTITY);
        c.model(6, Look.rune("XIII", 0xFF000000 | theme.accent()), foot.add(v(0, h + .02, .27)), .4 * rise + .01, Quat.IDENTITY);
    }
    /** Where the holder went in: a door shuts behind him. */
    static Effect wayIn(WeaponTheme theme, int gone) {
        return Clip.of(gone + 14, (age, c) -> {
            gate(c, theme, v(0, 0, .9), out(span(age, 0, gone)) * (1 - in(span(age, gone + 5, gone + 14))), 1.9 * (1 - in(span(age, gone, gone + 4))));
            if (age == 0) c.sound(Layer.BODY, "block.iron_door.open", 1, .6f);
            if (age == gone) { burst(c, Layer.BODY, ParticleKind.SCULK_SOUL, v(0, 1, .6), 10, .08); c.sound(Layer.IMPACT, "block.iron_door.close", .8f, .6f); }
        });
    }
    /** Where he comes out, +z toward the target's back: a door behind him, and before him a key as long as a spear that is pushed in and turned. */
    static Effect wayOut(WeaponTheme theme, double length, int hit) {
        Look gold = block(theme), bright = Look.block("gold_block");
        return Clip.of(hit + 18, (age, c) -> {
            double gone = 1 - in(span(age, hit + 9, hit + 18)), t = in(span(age, 0, hit)), twist = Math.PI / 2 * pop(span(age, hit + 2, hit + 6));
            gate(c, theme, v(0, 0, -.9), out(span(age, 0, 3)) * (1 - in(span(age, 9, 18))), 1.9 * out(span(age, 0, 3)) * (1 - in(span(age, 6, 9))));
            V tip = v(-.45, 1.25, .9).lerp(v(0, 1.15, length + .15), t), way = tip.sub(v(-.75, 1.2, -.9)).unit(); double size = Math.min(1, length / 2 + .3) * gone * out(span(age, 0, 2)); Quat turn = orient(way, V.UP).mul(Quat.axis(V.UP, twist)); V bow = tip.sub(way.mul(1.5 * size));
            column(c, 9, bright, tip, way.mul(-1), 1.5 * size, .13 * size, 0);
            for (int i = 0; i < 2; i++) box(c, 10 + i, bright, tip.sub(way.mul((.12 + .26 * i) * size)).add(turn.rotate(v(0, 0, .2 * size))), v(.1, .15, .36 - .1 * i).mul(size), turn);
            for (int i = 0; i < 4; i++) { double a = i * Math.PI / 2; box(c, 12 + i, gold, bow.add(turn.rotate(v(0, -.2 + .2 * Math.cos(a), .2 * Math.sin(a)).mul(size))), v(.12, i % 2 == 0 ? .1 : .4, i % 2 == 0 ? .4 : .1).mul(size), turn); }
            if (age >= hit + 2) ring(c, 16, Look.block("light_blue_stained_glass"), v(0, 1.15, length), V.FORWARD, .2 + 1.1 * out(span(age, hit + 2, hit + 10)), 10, .12 * (1 - span(age, hit + 2, hit + 12)) + .002, twist);
            if (age == 0) { burst(c, Layer.BODY, ParticleKind.SCULK_SOUL, v(0, 1, -.6), 10, .08); c.sound(Layer.BODY, "block.iron_door.open", 1, .8f); }
            if (age == hit) { burst(c, Layer.IMPACT, ParticleKind.CRIT, v(0, 1.15, length), 14, .3); sound(c, Layer.IMPACT, "block.vault.insert_item", v(0, 1.2, length), 1, .7); sound(c, Layer.IMPACT, "entity.player.attack.crit", v(0, 1.2, length), 1, .7); }
            if (age == hit + 3) sound(c, Layer.IMPACT, "block.vault.open_shutter", v(0, 1.2, length), 1, .8);
        });
    }
}
