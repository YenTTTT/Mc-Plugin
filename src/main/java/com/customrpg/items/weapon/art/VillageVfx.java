package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.items.weapon.art.VillageArts.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of the village spear and the village staff look like: laundry and lamps. */
final class VillageVfx {
    private VillageVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }
    private static final Look POLE = Look.block("stripped_birch_log"), POST = Look.block("stripped_spruce_log"), PEG = Look.block("oak_planks"), RED = Look.block("red_wool"), BLUE = Look.block("light_blue_wool"), NAVY = Look.block("blue_wool");
    private static final Look HOT = Look.block("shroomlight"), FLAME = Look.block("orange_stained_glass"), PALE = Look.block("yellow_stained_glass");

    // ---- laundry

    /** 5 slots. The sock nobody admits to: a peg, a leg with a red stripe, a foot with a red toe. It hangs from a point and swings along its face. */
    private static void sock(Canvas c, int slot, Look wool, V top, V face, double size, double swing) {
        if (size < .05) return;
        Quat turn = orient(V.UP, face).mul(Quat.axis(LEFT, swing));
        box(c, slot, PEG, top.add(turn.rotate(v(0, .04, 0).mul(size))), v(.12, .3, .3).mul(size), turn);
        box(c, slot + 1, wool, top.add(turn.rotate(v(0, -.42, 0).mul(size))), v(.3, .72, .34).mul(size), turn);
        box(c, slot + 2, RED, top.add(turn.rotate(v(0, -.24, 0).mul(size))), v(.32, .14, .36).mul(size), turn);
        box(c, slot + 3, wool, top.add(turn.rotate(v(0, -.86, .16).mul(size))), v(.3, .3, .66).mul(size), turn);
        box(c, slot + 4, RED, top.add(turn.rotate(v(0, -.87, .5).mul(size))), v(.31, .27, .18).mul(size), turn);
    }

    /** From where the holder stood. The pole swings down on a foot, bends, throws him over and is left behind. */
    static final class Vault extends TrackedEffect {
        private static final int LET_GO = 18;
        private final WeaponTheme theme; private final V foot;
        Vault(WeaponTheme theme, Anchor holder, V foot) { super(holder, PLANT + FLY + 8, 6); this.theme = theme; this.foot = foot; }
        @Override public V offset() { return V.ZERO; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V set = c.local(foot).add(up(.1)), me = c.local(anchor.at()), hand = me.add(v(-.5, 1.05, .25)), base, top; double reach = 4.3, bend = 0, thin = 1 - in(closing);
            if (age <= PLANT) {
                double t = in(span(age, 0, PLANT)); base = v(-.5, 2.6, 2.4).lerp(set, t); top = base.add(hand.sub(base).unit().mul(reach));
            } else if (age <= LET_GO) {
                double t = span(age, PLANT, LET_GO); base = set; top = base.add(hand.sub(base).unit().mul(reach)); bend = .75 * swell(Math.min(1, t * 1.25)) * (1 - t);
            } else {
                // Left to itself it whips straight, then tips over the way he went.
                double t = age - LET_GO; base = set; V lean = VfxMath.rotate(V.UP, LEFT, Math.min(1.45, .12 + .011 * t * t)); top = base.add(lean.mul(reach)).add(v(.12 * Math.sin(t * 1.9) / (1 + t * .3), 0, 0));
            }
            V along = top.sub(base), dip = v(0, -.4, 1).mul(bend), from = base;
            for (int i = 1; i <= 4; i++) { double s = i / 4.0; V to = base.add(along.mul(s)).add(dip.mul(Math.sin(Math.PI * s))); c.beam(i - 1, POLE, from, to, .11 * thin + .006); from = to; }
            sock(c, 4, block(theme), top.sub(along.unit().mul(.15)), V.FORWARD, .95 * thin, .9 * Math.sin(age * .42) + (age < LET_GO ? .5 : -.4));
            if (age >= PLANT && age < PLANT + 12) {
                double t = span(age, PLANT, PLANT + 12); ring(c, 10, block(theme), set, V.UP, .3 + 1.1 * out(t), 8, .14 * (1 - t) + .005, .2);
                for (int i = 0; i < 4; i++) { V way = VfxMath.polar(1, i * 1.57 + .6, .7); cube(c, 18 + i, HOT, set.add(way.mul(.3 + .8 * out(t))), .2 * (1 - t), Quat.axis(way, age * .4)); }
            }
            if (age == 0) c.sound(Layer.BODY, "entity.player.attack.sweep", .5f, .7f);
            if (age == PLANT) { burst(c, Layer.IMPACT, ParticleKind.CRIT, set.add(up(.3)), 12, .35); crumbs(c, "dirt", set, .5, 6); sound(c, Layer.IMPACT, "block.bamboo.hit", set, 1, .6); sound(c, Layer.IMPACT, "entity.player.attack.strong", set, .8, 1.1); }
            if (age == PLANT + 3) sound(c, Layer.BODY, "entity.goat.long_jump", me, .8, 1.2);
            if (age == LET_GO) sound(c, Layer.BODY, "block.bamboo.place", set, .8, 1.6);
            if (age > PLANT && age < PLANT + FLY && age % 3 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.CLOUD), me);
        }
    }

    /** Where he comes down. The pole goes in first; then two posts, a line and the washing stand there, with everybody in between. */
    static final class Laundry extends TrackedEffect {
        private final WeaponTheme theme; private final double radius; private V start;
        Laundry(WeaponTheme theme, Anchor holder, double radius, int root) { super(holder, DIVE + root + 8, 8); this.theme = theme; this.radius = radius; }
        @Override public V offset() { return V.ZERO; }
        @Override public V direction() { return null; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V me = c.local(anchor.at()).add(v(-.4, .9, 0)); if (start == null) start = me;
            double gone = 1 - in(closing);
            if (age < DIVE) {
                V way = V.ZERO.sub(start).unit(), tip = me.add(way.mul(Math.min(1.9, me.length()))); c.beam(0, POLE, tip.sub(way.mul(3.4)), tip, .13);
                spike(c, 1, POLE, tip.sub(way.mul(.5)), way, .7, .15); sock(c, 4, block(theme), tip.sub(way.mul(3.2)), way.mul(-1), 1, -1.1);
                ring(c, 9, block(theme), tip.sub(way.mul(.35)), way, .4, 8, .05, age * .3);
                if (age == 0) sound(c, Layer.BODY, "item.trident.riptide_1", start, .7, 1.5);
                return;
            }
            int since = age - DIVE; double half = Math.max(1.5, radius * .8), high = 3.2, back = .55;
            double shiver = .16 * Math.sin(since * 2.1) * Math.exp(-since * .16);
            column(c, 0, POLE, v(-.35, -.2, 0), v(-.45 + shiver, 1, -.1), 3 * gone, .13, 0);
            V[] ends = new V[2];
            for (int side = 0; side < 2; side++) {
                double t = pop(span(since, 1, 7)) * gone, x = side == 0 ? half : -half; ends[side] = v(x, high * t, back);
                column(c, 20 + side, POST, v(x, 0, back), V.UP, high * t + .15, .15, 0); box(c, 22 + side, POST, v(x, high * t, back), v(.12, .12, .8).mul(gone), Quat.IDENTITY);
            }
            double sag = .18 + .25 * Math.exp(-since * .2) * Math.abs(Math.cos(since * .7));
            if (since > 2 && gone > .05) thread(c, 24, WHITE, ends[0], ends[1], 6, sag, .05);
            wash(c, 4, theme, ends, sag, since, gone);
            shock(c, 32, block(theme), V.ZERO, radius, 12, span(since, 0, 12));
            if (since == 0) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, up(.6), 16, .5); wave(c, Layer.IMPACT, ParticleKind.CLOUD, up(.15), 16, .22); crumbs(c, "dirt", up(.1), .9, 10);
                sound(c, Layer.IMPACT, "item.trident.hit_ground", V.ZERO, 1, .8); sound(c, Layer.IMPACT, "entity.player.attack.crit", V.ZERO, .9, .8);
            }
            if (since == 4) { sound(c, Layer.BODY, "block.wool.place", up(2), 1, .9); sound(c, Layer.BODY, "block.bamboo.place", up(2), .9, 1.3); }
            if (since > 4 && since % 9 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.SPLASH), v(half * jitter(c.seed(), since), 1.7, back));
        }
        /** 14 slots: a shirt, the sock and trousers. */
        private static void wash(Canvas c, int slot, WeaponTheme theme, V[] ends, double sag, int since, double gone) {
            for (int i = 0; i < 3; i++) {
                double size = 1.3 * pop(span(since, 3 + i * 2, 9 + i * 2)) * gone, along = .2 + i * .3, swing = .22 * Math.sin(since * .28 + i * 1.7) + .8 * Math.exp(-since * .13) * Math.cos(since * .5 + i); if (size < .05) continue;
                V at = ends[0].lerp(ends[1], along).sub(up(sag * Math.sin(Math.PI * along))); Quat turn = Quat.axis(LEFT, swing); int from = slot + (i == 0 ? 0 : i == 1 ? 5 : 10);
                if (i == 1) { sock(c, from, block(theme), at, V.FORWARD, 1.05 * size, swing); continue; }
                Look cloth = i == 0 ? BLUE : NAVY;
                if (i == 0) {
                    box(c, from, cloth, at.add(turn.rotate(up(-.5 * size))), v(.62, .85, .1).mul(size), turn);
                    for (int s = -1; s <= 1; s += 2) box(c, from + (s < 0 ? 1 : 2), cloth, at.add(turn.rotate(v(.42 * s, -.28, 0).mul(size))), v(.26, .42, .09).mul(size), turn.mul(Quat.axis(V.FORWARD, .55 * s)));
                    box(c, from + 3, block(theme), at.add(turn.rotate(v(0, -.45, -.05).mul(size))), v(.05, .7, .03).mul(size), turn);
                } else {
                    box(c, from, cloth, at.add(turn.rotate(up(-.2 * size))), v(.55, .3, .12).mul(size), turn);
                    for (int s = -1; s <= 1; s += 2) box(c, from + (s < 0 ? 1 : 2), cloth, at.add(turn.rotate(v(.15 * s, -.68, 0).mul(size))), v(.23, .75, .11).mul(size), turn.mul(Quat.axis(V.FORWARD, .06 * s)));
                    box(c, from + 3, RED, at.add(turn.rotate(v(.15, -.75, -.06).mul(size))), v(.17, .17, .03).mul(size), turn);
                }
            }
        }
    }

    // ---- lamps

    /** 6 slots. A flame that stands on a point: wide at its foot, a thin tip that never keeps still, and a spark that comes loose. */
    private static void flame(Canvas c, int slot, V at, double size, double age) {
        if (size < .05) return;
        V sway = v(Math.sin(age * .5), 0, Math.cos(age * .37)).mul(.09 * size); double lick = 1 + .16 * Math.sin(age * .85);
        box(c, slot, WHITE, at.add(up(.17 * size)), v(.26, .3, .26).mul(size), Quat.axis(V.UP, age * .1)); box(c, slot + 1, HOT, at.add(up(.2 * size)), v(.44, .34, .44).mul(size), Quat.axis(V.UP, age * .06 + .78));
        box(c, slot + 2, HOT, at.add(sway.mul(.5)).add(up(.46 * size * lick)), v(.31, .34, .31).mul(size), Quat.axis(V.UP, .4 - age * .09)); box(c, slot + 3, FLAME, at.add(up(.27 * size)), v(.54, .42, .54).mul(size), Quat.axis(V.UP, age * .04));
        box(c, slot + 4, FLAME, at.add(sway).add(up(.72 * size * lick)), v(.19, .36, .19).mul(size), Quat.axis(V.UP, age * .13)); double loose = age * .09 % 1; cube(c, slot + 5, PALE, at.add(sway.mul(1 + loose)).add(up((.9 + .5 * loose) * size)), .13 * size * (1 - loose), Quat.axis(v(1, 1, 0), age * .3));
    }
    /** 9 slots. A lantern with its flame on top, which is where it should not be. */
    private static void lantern(Canvas c, int slot, WeaponTheme theme, V at, double size, double fire, double age) {
        cube(c, slot, block(theme), at.add(up(.5 * size)), size, Quat.axis(V.UP, .5)); flame(c, slot + 1, at.add(up(.5 * size)), fire, age);
    }

    /** From the staff to the top of a head. */
    static Effect spark(WeaponTheme theme, V goal, int ticks) {
        return Clip.of(ticks, (age, c) -> {
            V end = c.local(c.origin().add(goal)); double t = span(age, 0, ticks); V at = end.mul(t).add(up(1.1 * swell(t)));
            flame(c, 0, at, .35 + .35 * t, age); for (int i = 1; i < 4; i++) { double q = Math.max(0, t - i * .12); cube(c, 5 + i, i == 1 ? HOT : FLAME, end.mul(q).add(up(1.1 * swell(q))), .16 - .03 * i, Quat.axis(V.UP, age + i)); }
            c.point(Layer.BODY, Paint.of(ParticleKind.SMALL_FLAME), at); if (age == 0) { c.sound(Layer.IMPACT, "item.flintandsteel.use", .9f, 1); c.sound(Layer.BODY, "entity.blaze.shoot", .35f, 1.7f); }
        });
    }

    /** On top of whom it burns. It flares up with every bite; where he is no more it hangs in the air and waits. */
    static final class Lamp extends TrackedEffect {
        private final WeaponTheme theme; private final double fierce;
        Lamp(WeaponTheme theme, Anchor crown, int ticks, double fierce) { super(crown, ticks + 8, 8); this.theme = theme; this.fierce = fierce; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 0, 6)) * (1 - in(closing)), beat = age < BURN ? 1 - span(age, 0, 10) : 1 - span(age % BURN, 0, 9), wide = fierce * size;
            V at = up(.12 + .05 * Math.sin(age * .16)); lantern(c, 0, theme, at, 1.05 * size, (.8 + .45 * beat) * wide, age);
            // With every bite embers drip down over him.
            for (int i = 0; i < 7; i++) { double fell = (1 - beat) * (.7 + .5 * noise(c.seed(), i)); cube(c, 10 + i, i % 2 == 0 ? HOT : FLAME, VfxMath.polar(.5 + .15 * fell, i * .9 + age / BURN, .1 - 1.5 * fell * fell), .24 * beat * wide, Quat.axis(scatter(c.seed(), i), age * .3)); }
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.FLAME, at, (int) (10 * fierce), .1); c.sound(Layer.IMPACT, "block.lantern.place", 1, 1.1f); c.sound(Layer.IMPACT, "item.firecharge.use", .5f, fierce > 1 ? .8f : 1.4f); }
            if (closing == 0 && age > 0 && age % BURN == 0) { burst(c, Layer.IMPACT, ParticleKind.SMALL_FLAME, up(-.4), 6, .06); c.sound(Layer.BODY, "block.fire.ambient", .8f, 1.3f); }
            if (closing == 0 && age % 6 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.SMOKE), at.add(up(1.1 * wide)));
            if (closing > 0 && closing < .2) c.sound(Layer.BODY, "block.candle.extinguish", .8f, .8f);
        }
    }

    /** At the feet of whom it leaves. Five lamps on posts light up one after the other, up to the next one; around the same one they stand in a circle. */
    static Effect lane(WeaponTheme theme, V goal, double tall, boolean same, int ticks) {
        int lamps = 5;
        return Clip.of(ticks + 34, (age, c) -> {
            V end = c.local(c.origin().add(goal)); double gone = 1 - in(span(age, ticks + 24, ticks + 34));
            for (int i = 0; i < lamps; i++) {
                V foot = post(end, same, i, lamps); double lit = i * ticks / (double) lamps, rise = pop(span(age, lit - 3, lit + 3)) * gone, high = 1.5 * rise; if (rise < .05) continue;
                column(c, i * 4, POST, foot, V.UP, high, .11, 0); cube(c, i * 4 + 1, block(theme), foot.add(up(high + .42 * rise)), .85 * rise, Quat.axis(V.UP, i)); cube(c, i * 4 + 2, HOT, foot.add(up(high + .32 * rise)), .2 * rise * (1 + .5 * swell(span(age, lit, lit + 6))), Quat.axis(V.UP, i * .7));
                mark(c, i * 4 + 3, (int) (0x38 * gone * span(age, lit, lit + 3)) << 24 | theme.color(), foot.add(up(.05 + i * .004)), 1.7, i);
                if (age == (int) Math.ceil(lit)) { sound(c, Layer.BODY, "block.lantern.place", foot.add(up(1.6)), .7, 1 + i * .18); c.point(Layer.BODY, Paint.of(ParticleKind.FLAME), foot.add(up(2))); }
            }
            if (age <= ticks) {
                double t = span(age, 0, ticks); V at = way(end, same, t).mul(same ? Math.min(1, t * 4) * (1 - in(t)) : 1).add(up(tall + .3 + (same ? 1.4 : 1) * swell(t)));
                flame(c, 20, at, .9 + .5 * t, age); c.point(Layer.BODY, Paint.of(ParticleKind.FLAME), at); if (age == 0) sound(c, Layer.IMPACT, "entity.blaze.shoot", at, .6, 1.4);
            }
            if (age == ticks) { V at = end.add(up(tall)); burst(c, Layer.IMPACT, ParticleKind.FLAME, at, 16, .16); sound(c, Layer.IMPACT, "entity.generic.explode", at, .35, 1.8); }
            double t = span(age, ticks, ticks + 12); if (t > 0 && t < 1) ring(c, 26, HOT, end.add(up(tall * .5)), V.UP, .4 + 1.2 * out(t), 12, .1 * (1 - t) + .005, t);
        });
    }
    /** The way of the flame over the ground: straight on, or around behind the one it does not leave. */
    private static V way(V end, boolean same, double t) { return same ? VfxMath.polar(1.5, -2 + 4 * t, 0) : end.mul(t); }
    /** The lamps stand left and right of that way. */
    private static V post(V end, boolean same, int lamp, int lamps) { V at = way(end, same, (lamp + .5) / lamps); return same ? at : at.add(leftOf(end).mul(lamp % 2 == 0 ? .6 : -.6)); }
}
