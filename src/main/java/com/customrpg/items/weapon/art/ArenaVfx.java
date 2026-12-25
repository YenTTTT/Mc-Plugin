package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of the champion of the arena look like: his axe, and the people who paid to see it. */
final class ArenaVfx {
    private ArenaVfx() {}
    private static final Look SAND = Look.block("red_sand"), GOLD = Look.block("gold_block"), POLE = Look.block("dark_oak_log"), HEAD = Look.block("netherite_block");
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }

    /** How far ahead of the holder the axe bites into the ground. */
    static final double STUCK = 2.3;
    private static final V BITE = v(-.2, .5, STUCK), REST = v(-.52, -.32, .72).unit();
    /** 4 slots. A great axe; the edge faces across the pole. */
    private static void axe(Canvas c, int slot, V hand, V way, V edge, double size) {
        if (size < .05) return;
        V pole = way.unit(), cut = edge.sub(pole.mul(edge.dot(pole))).unit(); Quat turn = orient(pole, cut);
        column(c, slot, POLE, hand, pole, 2.3 * size, .13 * size, 0);
        box(c, slot + 1, HEAD, hand.add(pole.mul(1.95 * size)).add(cut.mul(.36 * size)), v(.13, .95, .62).mul(size), turn);
        box(c, slot + 2, GOLD, hand.add(pole.mul(1.95 * size)).add(cut.mul(.7 * size)), v(.1, 1.25, .13).mul(size), turn);
        box(c, slot + 3, GOLD, hand.add(pole.mul(1.95 * size)).sub(cut.mul(.18 * size)), v(.17, .34, .3).mul(size), turn);
    }
    /** Around the place where the holder lands. */
    static Effect leap(WeaponTheme theme, int land, double radius) {
        Look rock = block(theme);
        return Clip.of(land + 24, (age, c) -> {
            if (age < land) {
                warn(c, 0, 0x50000000, radius * .9 * age / land, 0);
                double t = span(age, land - 8, land), a = 2.6 - 3.02 * in(t), near = in(t); V end = BITE.sub(REST.mul(1.95));
                axe(c, 2, v(end.x() * near, .4 + (end.y() - .4) * near + fall(age, 2, land, 3.2), -1.2 + (end.z() + 1.2) * near), v(REST.x() * near, Math.sin(a), Math.cos(a)), v(0, -Math.cos(a), Math.sin(a)), out(span(age, 1, 5)));
                return;
            }
            double up = swell(span(age, land, land + 18)), far = radius * (.35 + .65 * out(span(age, land, land + 8)));
            for (int i = 0; i < 18; i++) {
                double ang = i * Math.PI / 9, high = (1.7 + .9 * noise(c.seed(), i)) * up;
                column(c, 6 + i, i % 3 == 0 ? rock : SAND, VfxMath.polar(far, ang, -.1), VfxMath.polar(.35, ang, 1), high, .85 * Math.min(1, up + .3), ang);
            }
            cracks(c, 24, Look.block("red_terracotta"), v(0, 0, .6), 6, radius * .9 * out(span(age, land, land + 4)), .14 * (1 - span(age, land + 12, land + 24)));
            if (age % 2 == 0 && age < land + 12) crumbs(c, "red_sand", up(1.2 * up), far, 10);
            if (age == land) { burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, up(.3), 20, .3); c.sound(Layer.IMPACT, "entity.generic.explode", .7f, .7f); c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, .8f); c.sound(Layer.BODY, "block.sand.break", 1, .5f); }
        });
    }
    /** From where the holder landed: the axe stands in the ground and hums until somebody pulls it out, or tips over. */
    static Effect stuckAxe(Anchor held, WeaponTheme theme, int ticks) {
        return Clip.on(held, ticks + 8, 8, (age, closing, c) -> {
            double sway = held.ended() ? 0 : .13 * Math.sin(age * 1.5) * Math.exp(-age * .12), tip = in(closing) * 1.1, size = held.ended() ? 0 : 1 - in(span(closing, .5, 1));
            V way = VfxMath.rotate(REST, V.FORWARD, sway - tip); axe(c, 0, BITE.sub(way.mul(1.95)).sub(up(tip * .3)), way, v(0, -1, -.5), size);
            for (int i = 0; i < 5 && size > 0; i++) { double a = i * 1.26 + .4; box(c, 4 + i, i % 2 == 0 ? block(theme) : SAND, BITE.add(VfxMath.polar(.5, a, -.42)), v(.42, .3, .3).mul(size), orient(V.UP.add(VfxMath.polar(.7, a, 0)), VfxMath.polar(1, a, 0))); }
            if (age % 12 == 6 && closing == 0) c.point(Layer.OUTLINE, Paint.dust(theme.accent(), 1.2f), BITE.sub(REST.mul(1.9)));
            if (closing > 0 && !held.ended() && closing < .2) sound(c, Layer.BODY, "block.wood.place", BITE, .6, .6);
        });
    }
    /** Around the axe, toward where the holder looks. The floor it takes along breaks over them. */
    static Effect pullAxe(WeaponTheme theme, int rip, double radius) {
        Look rock = block(theme), clay = Look.block("red_terracotta");
        return Clip.of(rip + 26, (age, c) -> {
            double t = out(span(age, rip - 1, rip + 6)), gone = 1 - in(span(age, rip + 12, rip + 22)), a = -.55 + 2.2 * t;
            // The pole turns about a hand that stays low: the head comes out of the ground and ends up high.
            V hand = v(1.35, .8 + .5 * t, -1.1), way = v(-.5 + .75 * t, Math.sin(a), Math.cos(a)); axe(c, 0, hand.add(up(.12 * Math.sin(age * 2.4) * (1 - t))), way, v(0, Math.cos(a), -Math.sin(a)), 1.15 * gone);
            if (age < rip) { cracks(c, 4, clay, V.ZERO, 6, radius * .9 * span(age, 0, rip), .16); crumbs(c, "red_sandstone", V.ZERO, 1, 6); }
            else {
                double since = age - rip, fly = span(since, 0, 18), broken = 1 - in(span(since, 9, 18));
                crescent(c, 4, Look.block("orange_stained_glass"), v(1, .9, -.9), LEFT.mul(-1), v(0, .75, 1), 2.8, 150 * t, 10, .9 * (1 - span(since, 2, 9)) + .001);
                for (int i = 0; i < 9; i++) {
                    // Three rows of flagstones that go up like a carpet somebody has pulled.
                    int row = i / 3; double late = row * 1.5, go = span(since, late, 18), high = (8.5 - row * 1.4) * go * (1 - go);
                    V at = v((i % 3 - 1) * (.95 + go * .9), .1 + high, .3 + row * .7 + go * radius * (1.25 - row * .12));
                    box(c, 14 + i, i % 2 == 0 ? rock : clay, at, v(.95, .34, .85).mul(broken), Quat.axis(v(1, jitter(c.seed(), i) * .5, 0), -go * (2.6 + row)));
                }
                for (int i = 0; i < 9; i++) { double ang = (i - 4) * .3, high = (1.1 + .9 * noise(c.seed(), i)) * swell(span(since, i % 3, 15)); column(c, 23 + i, i % 3 == 0 ? rock : SAND, VfxMath.polar(radius * (.45 + .5 * out(fly)), ang, -.1), VfxMath.polar(.8, ang, 1), high, .6, ang); }
                disc(c, 32, Look.block("brown_terracotta"), up(.02), V.UP, 1.1 * gone, .05, .2); debris(c, 36, SAND, 10, up(.4), .28, .62, since, .34 * broken);
                if (since > 0 && since < 9) crumbs(c, "red_sandstone", v(0, 1.5, radius * fly), 1.6, 8);
            }
            if (age == 0) { c.sound(Layer.BODY, "block.wood.break", .7f, .6f); c.sound(Layer.BODY, "block.grindstone.use", .5f, .6f); }
            if (age == rip) { for (int i = 0; i < 16; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, v(jitter(c.seed(), i) * .7, 1, .6), .3 + .25 * noise(c.seed(), i)), up(.2)); c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .5f); c.sound(Layer.IMPACT, "block.trial_spawner.break", 1, .6f); c.sound(Layer.BODY, "entity.breeze.wind_burst", .7f, .7f); }
            if (age == rip + 13) sound(c, Layer.IMPACT, "block.stone.break", v(0, 0, radius), 1, .6);
        });
    }

    private static final String[] COATS = {"red_wool", "yellow_wool", "white_wool", "orange_wool", "light_blue_wool", "lime_wool"}, FACES = {"stripped_jungle_log", "terracotta", "stripped_birch_wood", "brown_terracotta"};
    private static final int SEATS = 16;
    private static Look pick(String[] looks, long seed, int i) { return Look.block(looks[(int) (noise(seed, i) * looks.length)]); }

    /** Around the middle of the ring. Every stamp raises the phase of the anchor; its value is when somebody was last pushed back in. */
    static Effect fullHouse(Anchor seats, Anchor holder, WeaponTheme theme, int ticks, double radius) {
        Look cloth = block(theme); int[] stamp = {0, -20}; double[] pushed = {0};
        return new TrackedEffect(seats, ticks + 6, 16) {
            @Override public int modelBudget() { return 64; }
            @Override protected void draw(int age, double closing, Canvas c) {
                V me = c.local(holder.at()); int since = age - stamp[1];
                if (stamp[0] != seats.phase) {
                    stamp[0] = seats.phase; stamp[1] = age; since = 0;
                    circle(c, Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "red_sandstone"), up(.1), V.UP, radius * .9, 26, age); wave(c, Layer.IMPACT, ParticleKind.POOF, up(.15), 14, .2);
                    c.sound(Layer.IMPACT, "entity.ravager.step", 1, .55f); c.sound(Layer.IMPACT, "entity.generic.explode", .35f, 1.2f + .1f * seats.phase); c.sound(Layer.BODY, "entity.villager.celebrate", .7f, .75f + .1f * seats.phase);
                }
                for (int i = 0; i < SEATS; i++) {
                    double a = (i + .5) * Math.PI * 2 / SEATS, come = pop(span(age, 1 + i % 5, 9 + i % 5)) * (1 - in(span(closing, .6, 1))), size = 1.15 + .25 * noise(c.seed(), i);
                    V out = VfxMath.polar(1, a, 0), at = out.mul(radius + .55); if (come < .05 || at.sub(me).length() < 1.7) continue;
                    // They hop just before they stamp all at once; in between a wave runs through the rows.
                    double hop = since < 8 ? .3 * swell(span(since, 1, 8)) : .22 * Math.max(0, Math.sin(age * .22 - a * 2)), lean = .12 * Math.sin(age * .3 + i * 2);
                    Quat turn = orient(V.UP.add(leftOf(out).mul(lean)), out.mul(-1)); V feet = at.add(up(hop - (1 - come) * 1.2));
                    box(c, i * 3, pick(COATS, c.seed(), i), feet.add(up(.42 * size)), v(.66, .84, .42).mul(size * come), turn); cube(c, i * 3 + 1, pick(FACES, c.seed(), i + 40), feet.add(up(1.06 * size)), .44 * size * come, turn);
                    box(c, i * 3 + 2, i % 2 == 0 ? cloth : GOLD, feet.add(up((1.45 + hop * .6) * size)), v(1.05, .2, .07).mul(size * come), turn.mul(Quat.axis(V.FORWARD, .25 * Math.sin(age * .4 + i))));
                }
                double shown = out(span(age, 0, 8)) * (1 - span(closing, .5, 1)); ring(c, 48, Look.block("stripped_dark_oak_log"), up(.35 * shown), V.UP, radius * shown + .01, 14, .11 * shown + .005, .2);
                if (seats.value != pushed[0]) { if (seats.value - pushed[0] > 10) c.sound(Layer.BODY, "entity.villager.no", .7f, 1.1f); pushed[0] = seats.value; }
                if (age == 0) { c.sound(Layer.BODY, "entity.player.levelup", .5f, .6f); c.sound(Layer.BODY, "block.wooden_door.open", .8f, .7f); }
                if (age == 5) c.sound(Layer.BODY, "entity.villager.celebrate", .8f, 1.1f);
            }
        };
    }
    private static final String[] THROWN = {"leather_boots", "beetroot", "potato", "bread", "leather_helmet", "gold_nugget", "carrot", "cod"};
    /** Around the middle of the ring. Whatever they held comes down in it; the flowers go to the holder, and the curtain closes behind it all. */
    static Effect curtainCall(Anchor holder, WeaponTheme theme, int land, double radius, double seen) {
        Look cloth = block(theme), fold = Look.block("red_concrete"); int items = 10 + (int) (10 * seen);
        return Clip.large(land + 30, (age, c) -> {
            V me = c.local(holder.at());
            for (int i = 0; i < items; i++) {
                double start = noise(c.seed(), i) * 3, t = span(age, start, land), a = i * 2.4, since = age - land, bounce = since <= 0 ? 0 : Math.max(0, .55 * since - .05 * since * since) * (.5 + .5 * noise(c.seed(), i + 60));
                V from = VfxMath.polar(radius + .4, a, 1.7), goal = VfxMath.polar(radius * .85 * Math.sqrt(noise(c.seed(), i + 20)), a + 2, .25); if (goal.sub(me).length() < 1.9) goal = goal.add(goal.sub(me).add(v(0, 0, .2)).unit().mul(1.6)); V at = from.lerp(goal, t).add(up(3 * swell(t) + bounce));
                c.model(i, Look.item(THROWN[i % THROWN.length]), at, (i % 4 == 0 ? 1.3 : .95) * (1 - in(span(since, 14, 24))) + .01, Quat.axis(scatter(c.seed(), i), (age - start) * .4));
            }
            for (int i = 0; i < 6; i++) {
                double t = span(age, 2 + i, land + i), a = i * 1.05; V goal = me.add(VfxMath.polar(1.15, a, .3)), from = VfxMath.polar(radius + .4, a + .5, 1.6);
                c.model(20 + i, Look.item(i % 2 == 0 ? "poppy" : "sunflower"), from.lerp(goal, t).add(up(2.6 * swell(t) * (t < .8 ? 1 : .6))), .62 * (1 - in(span(age, land + 20, land + 29))) + .01, orient(V.UP.add(VfxMath.polar(.6 * (1 - t), a, 0)), VfxMath.polar(1, a, 0)));
            }
            // The curtain hangs on the far side and comes from both wings.
            double close = smooth(span(age, land - 3, land + 9)), lift = in(span(age, land + 20, land + 30)), high = 3.4 * out(span(age, land - 6, land - 1)) * (1 - lift);
            if (high > .1) for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 6; i++) {
                double x = side * (3.9 - (3.9 - i * .68 - .34) * close - (1 - close) * i * .16), sway = .12 * Math.sin(age * .5 + i * 1.7) * (1 - span(age, land + 9, land + 16)); int slot = 26 + (side < 0 ? 0 : 6) + i;
                box(c, slot, i % 2 == 0 ? cloth : fold, v(x, 3.5 - high / 2, radius + .3 + (i % 2) * .14 + sway), v(.3 + .42 * close, high, .2), Quat.IDENTITY);
            }
            if (high > .1) box(c, 38, GOLD, v(0, 3.55, radius + .3), v(8.4, .22, .3).mul(Math.min(1, high)), Quat.IDENTITY);
            if (age == 0) { c.sound(Layer.BODY, "entity.villager.celebrate", 1, 1.2f); c.sound(Layer.BODY, "entity.egg.throw", 1, .7f); c.sound(Layer.BODY, "entity.witch.throw", .6f, .9f); }
            if (age == land) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, up(.6), 16, .5); wave(c, Layer.IMPACT, ParticleKind.POOF, up(.3), 18, .22); for (int i = 0; i < 4; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.HEART), me.add(VfxMath.polar(1.1, (i % 2 == 0 ? 1 : -1) * (1.2 + i * .3), .9)));
                c.sound(Layer.IMPACT, "entity.generic.explode", .5f, 1.5f); c.sound(Layer.IMPACT, "entity.slime.squish", 1, .7f); c.sound(Layer.IMPACT, "block.wood.fall", 1, .8f); c.sound(Layer.BODY, "entity.villager.yes", .8f, 1);
            }
            if (age == land + 9) sound(c, Layer.BODY, "block.wool.place", v(0, 2, radius), 1, .5);
        });
    }
}
