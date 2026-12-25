package com.customrpg.talents.series.dark;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.dark.DarkVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * The ultimate. A black disc slides over a pale sun that hangs from the sky on three threads. Every heartbeat cuts
 * one of them and the sun drops closer. Then it turns on its edge, falls, and sets at the far side of the field: the
 * victims stand in front of it, and the low light pulls their shadows out long.
 */
final class Eclipse implements Effect {
    /** Ticks: the eclipse is total and sews everybody below, the heartbeats, and the fall. */
    static final int CATCH = 16, FALL = 64, THREADS = 12;
    static final int[] BEATS = {26, 38, 46};
    /** How high it wants to hang. With less room it hangs lower. */
    static final double HIGH = 7.8, LOW = 4.6;
    /** How far behind the middle of the field it sets, as a share of the radius. */
    static final double BEHIND = .55;
    private static final int SNAP = FALL - 14, DIVE = FALL - 8, BREAK = 11;
    private static final double R = 3.3;
    private static final Look GLOOM = Look.sheet(0x6A060311);
    private final V base, foot, caster, side; private final double radius, high; private final List<Anchor> threads; private final List<Integer> tied = new ArrayList<>(); private final boolean plain;

    /** Foot is the ground where it sets. Caster is the way back to whoever called it; it looks there. Threads may still be added while it hangs. */
    Eclipse(V base, V foot, V caster, double radius, double high, List<Anchor> threads, boolean plain) {
        this.base = base; this.foot = foot.sub(base); this.caster = caster.unit(); side = V.UP.cross(this.caster).unit(); this.radius = radius; this.high = Math.clamp(high, LOW, HIGH); this.threads = threads; this.plain = plain;
    }
    @Override public int duration() { return FALL + 46; }
    @Override public double extent() { return 32; }
    @Override public int modelBudget() { return 64; }

    @Override public void frame(int age, Canvas c) {
        while (tied.size() < threads.size()) tied.add(age);
        hem(c, age);
        // Moving models are sent every second tick. On this clock all parts of the sun are sent together and stay in one piece.
        if (age < FALL) hang(c, age & ~1); else set(c, age - FALL);
        sounds(c, age);
    }

    // ---- above the field

    private void hang(Canvas c, int age) {
        double beat = 0, dropped = 0, swing = 0;
        for (int i = 0; i < BEATS.length; i++) {
            int t = age - BEATS[i];
            if (t < 0) continue;
            beat = Math.max(beat, Math.exp(-t * .3)); dropped += pop(span(t, 0, 5)) / BEATS.length;
            // It hangs a little crooked after each cut, and swings.
            swing += (i % 2 == 0 ? 1 : -1) * (.1 + .3 * Math.exp(-t * .12) * Math.cos(t * .42));
        }
        double turned = smooth(span(age, SNAP, DIVE)), dive = in(span(age, DIVE, FALL - 2)), low = Math.min(high, LOW);
        double y = high + (low - high) * dropped + 1.5 * turned; y += (.25 - y) * dive;
        V sun = foot.add(new V(0, y, 0));
        // It looks down at the field, then at the caster, so that it comes down on its edge.
        double stoop = .72 * (1 - turned);
        Quat plane = Quat.look(caster.mul(Math.cos(stoop)).sub(new V(0, Math.sin(stoop), 0)), V.UP).mul(Quat.axis(V.FORWARD, swing * (1 - turned)));
        double total = age - CATCH + 2, born = pop(span(age, 0, 6)), flash = total >= 0 ? Math.exp(-total * .22) : 0;
        double glare = (.12 + .6 * beat + .7 * flash) * (1 - turned);
        // The pale sun, and the black disc that slides over it.
        star(c, 6, sun, plane, R * (2 + .42 * glare) * born, age * .012);
        double away = -2.5 * R * (1 - smooth(span(age, 2, CATCH - 2)));
        disc(c, sun.add(plane.rotate(new V(away, 0, 0))), plane, R * pop(span(age, 0, 5)));
        rays(c, age, sun, plane, glare, pop(span(total, 0, 5)) * (1 - turned), span(age, DIVE, FALL - 2));
        // It is sewn to the sky, and cut loose.
        for (int i = 0; i < 3; i++) {
            V tie = sun.add(plane.rotate(new V((i == 2 ? 0 : i == 0 ? -.75 : .75) * R, (i == 2 ? 1 : .66) * R, 0))), cut = tie.add(new V(0, 1.6, 0));
            int t = age - BEATS[i];
            if (t < 0) { c.beam(18 + i, THREAD, tie, tie.add(new V(0, 10 * out(span(age, 1, 6)), 0)), .07); continue; }
            double thin = .07 * (1 - in(span(t, 1, 7))), up = 5 * out(span(t, 0, 7));
            if (thin > .01) c.beam(18 + i, HOT, cut.add(new V(0, up, 0)), cut.add(new V(.5 * Math.sin(t), up + 4, 0)), thin);
            if (t < 5) for (int s = -1; s <= 1; s += 2) dash(c, s < 0 ? 21 : 22, HOT, cut, side.mul(s).add(new V(0, .8, 0)), 1.9 * (1 - in(span(t, 1, 5))), .12);
        }
        for (int i = 0; i < Math.min(threads.size(), THREADS); i++) {
            int t = age - tied.get(i); double a = i * 2.4;
            V end = threads.get(i).at().sub(base).add(new V(0, 1, 0)), from = sun.add(plane.rotate(new V(Math.cos(a) * R * .6, Math.sin(a) * R * .6, 0)));
            thread(c, 40 + i, beat > .3 || t < 5 || turned > .2 ? HOT : THREAD, from, from.lerp(end, out(span(t, 0, 5))), .045 + .06 * beat + .05 * turned);
        }
        // Its shadow on the field grows as it comes closer.
        double near = born * (.35 + .65 * (1 - (y - .25) / HIGH));
        for (int i = 0; i < 2; i++) c.model(23 + i, GLOOM, new V(0, .03 + .004 * i, 0), radius * 1.45 * near, flat(i * Math.PI / 4));
    }
    /** 6 slots. Six bars across each other make an even disc with twelve sides. */
    private static void disc(Canvas c, V at, Quat plane, double r) {
        if (r > .05) for (int i = 0; i < 6; i++) c.model(i, INK, at, new V(r * 2, r * 2 * Math.tan(Math.PI / 12) * 1.02, .36), plane.mul(Quat.axis(V.FORWARD, i * Math.PI / 6)));
    }
    /** 4 slots. Turned squares whose corners stand out behind the disc like flames, white and violet by turns. */
    private static void star(Canvas c, int slot, V at, Quat plane, double size, double turn) {
        if (size > .05) for (int i = 0; i < 4; i++) c.model(slot + i, i % 2 == 0 ? HOT : THREAD, at, new V(size, size, i % 2 == 0 ? .18 : .14), plane.mul(Quat.axis(V.FORWARD, i * Math.PI / 8 + turn)));
    }
    /** 8 slots. Thin rays of the corona; while it falls they stream up behind it. */
    private void rays(Canvas c, int age, V sun, Quat plane, double glare, double open, double falling) {
        for (int i = 0; i < 8; i++) {
            if (falling > 0) {
                double x = (i - 3.5) / 3.5 * .92 * R; V top = sun.add(side.mul(x)).add(new V(0, Math.sqrt(R * R - x * x), 0));
                c.beam(10 + i, i % 2 == 0 ? HOT : THREAD, top, top.add(new V(0, (3.5 + 2.5 * noise(5, i)) * falling, 0)), .24);
                continue;
            }
            double a = i * Math.PI / 4 + .39 - age * .012, far = (.3 + .35 * noise(77, i) + .12 * Math.sin(age * .3 + i * 2) + 1.1 * glare) * open;
            if (far < .04) continue;
            V way = plane.rotate(new V(Math.cos(a), Math.sin(a), 0));
            c.beam(10 + i, i % 2 == 0 ? HOT : THREAD, sun.add(way.mul(R * 1.2)), sun.add(way.mul(R * (1.25 + far))), .1 + .1 * glare);
        }
    }
    /** 12 slots. The field is hemmed with stitches, so everybody can see how far it reaches. The fall tears them out. */
    private void hem(Canvas c, int age) {
        int count = plain ? 8 : 12, t = age - FALL; boolean lit = false;
        for (int beat : BEATS) lit |= age >= beat && age < beat + 3;
        for (int i = 0; i < count; i++) {
            double start = i * 10.0 / count, sewn = pop(span(age, start, start + 4)) * (1 - in(span(t, 6, 18))), a = i * Math.PI * 2 / count;
            if (sewn < .05) continue;
            double thrown = t < 0 ? 0 : out(span(t, 0, 12)), up = t < 0 ? 0 : Math.max(0, .42 * t - .03 * t * t) * (.7 + .6 * noise(3, i));
            V along = VfxMath.polar(1, a + Math.PI / 2 + (i % 2 == 0 ? .16 : -.16), t < 0 ? 0 : .5 * Math.sin(t * .6 + i));
            dash(c, 26 + i, lit || age < start + 5 || t >= 0 && t < 8 ? HOT : THREAD, VfxMath.polar(radius + 1.6 * thrown, a, .08 + up), along, radius * (plain ? .46 : .34) * sewn, .16);
        }
    }

    // ---- it sets

    private void set(Canvas c, int t) {
        V heart = foot.add(new V(0, .25, 0)); Quat plane = Quat.look(caster, V.UP);
        // The half that still shows stands in strips, which come apart and fall over to both sides.
        int strips = plain ? 7 : 9; double w = 2 * R / strips;
        for (int i = 0; i < strips; i++) {
            int place = i - strips / 2; double x = place * w, tall = Math.sqrt(R * R - x * x) + .25, late = t - BREAK - Math.abs(place) * .9;
            double tip = (place % 2 == 0 ? 1 : -1) * 1.5 * in(span(late, 0, 8)), gone = in(span(late, 12, 20)), quake = t < 6 ? .07 * Math.sin(t * 2.4 + i) : 0;
            if (gone > .97) continue;
            Quat turn = Quat.axis(side, tip + quake * .4); V up = turn.rotate(V.UP);
            c.model(52 + i, INK, foot.add(side.mul(x * (1 + .05 * span(t, 4, BREAK)))).add(up.mul(tall / 2)).add(new V(0, .05, 0)), new V(w * (1.01 - .09 * span(t, 4, BREAK)) * (1 - gone), tall * (1 - .4 * gone), .3 - .2 * span(late, 0, 4)), turn.mul(plane));
        }
        // Light bursts out behind it, shrinks to a rim, and goes down at last.
        double sunset = smooth(span(t, BREAK + 5, BREAK + 17));
        star(c, 100, heart.sub(new V(0, R * 1.1 * sunset, 0)), plane, R * (2 + 1.2 * (1 - out(span(t, 0, 7))) - .5 * sunset) * (sunset < 1 ? 1 : 0), t * .02);
        double burst = out(span(t, -1, 3)) * (1 - in(span(t, 5, 15)));
        for (int i = 0; i < 7 && burst > .02; i++) {
            V way = VfxMath.rotate(side, caster, (i + .5) / 7 * Math.PI);
            c.beam(104 + i, i % 2 == 0 ? HOT : THREAD, heart.add(way.mul(R * 1.15)), heart.add(way.mul(R * (1.2 + (i % 2 == 0 ? 1.75 : 1.25) * burst))), .42 * (1 - span(t, 3, 15)) + .04);
        }
        // A seam of light runs from it across the field, and whoever stands there throws a long shadow.
        double run = 1.2 + radius * 1.4 * out(span(t, 0, 8)), broad = .5 * (1 - in(span(t, 3, 11)));
        for (int i = 0; i < 7 && broad > .02; i++) {
            double a = (i - 3) * .27;
            c.model(64 + i, HOT, foot.add(VfxMath.rotate(caster, V.UP, a).mul(run)).add(new V(0, .1 + .3 * swell(span(t, 0, 10)), 0)), new V(broad, .07, run * .285), Quat.look(VfxMath.rotate(side, V.UP, a)));
        }
        double pulled = out(span(t, 0, 6)), narrow = .78 * (1 - smooth(span(t, BREAK + 4, BREAK + 14)));
        for (int i = 0; i < Math.min(threads.size(), THREADS) && narrow > .03; i++) {
            V at = threads.get(i).at().sub(base), way = at.sub(foot).scale(new V(1, 0, 1));
            V away = way.length() < .6 ? caster : way.unit();
            strip(c, 40 + i, INK, at.add(away.mul(.2)).add(new V(0, .055 + .004 * i, 0)), at.add(away.mul(.2 + (3.4 + 2 * span(t, 6, BREAK + 14)) * pulled)).add(new V(0, .055 + .004 * i, 0)), narrow, .02);
        }
        ground(c, t);
        if (t < 24 && !plain) debris(c, 90, STONE, 5, foot.add(new V(0, .6, 0)), .34, .62, t, .6);
        if (t == 0) {
            c.shake(16);
            c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xE9DBFF), heart.add(new V(0, 1.5, 0)));
            for (int i = 0; i < 40; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed(), i).add(new V(0, .8, 0))), heart.add(side.mul((i / 39.0 * 2 - 1) * R)).add(new V(0, .3, 0)));
            wave(c, Layer.BODY, ParticleKind.LARGE_SMOKE, foot.add(new V(0, .2, 0)), 24, .35);
        }
        if (t < 5) for (int i = 0; i < 10; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "obsidian"), foot.add(side.mul(radius * .8 * jitter(c.seed() + t, i))).add(new V(0, .3, 0)));
    }
    /** 14 slots. Where it went down the ground is cut open like a horizon, and sewn up again. */
    private void ground(Canvas c, int t) {
        double far = radius * .82 * out(span(t, 0, 4)), gape = 1 - smooth(span(t, 20, 32)), lift = .3 + .8 * swell(span(t, 0, 14));
        if (gape > .03) for (int s = -1; s <= 1; s += 2) {
            V from = foot.add(side.mul(s * R * .7)), to = foot.add(side.mul(s * Math.max(R * .7 + .1, far))); int own = s < 0 ? 74 : 77;
            strip(c, own, INK, from.add(new V(0, .05, 0)), to.add(new V(0, .05, 0)), 1.25 * gape, .03);
            for (int e = -1; e <= 1; e += 2) {
                V out = caster.mul(e), wing = out.mul(Math.cos(lift)).add(new V(0, Math.sin(lift), 0));
                c.model(own + (e < 0 ? 1 : 2), SEAM, from.lerp(to, .5).add(out.mul(.6 * gape)).add(wing.mul(.22)).add(new V(0, .04, 0)), new V(.46 * gape, .04, to.sub(from).length()), Quat.look(side, side.cross(wing).mul(side.cross(wing).y() < 0 ? -1 : 1)));
            }
        }
        for (int i = 0; i < 8; i++) {
            double late = t - 19 - Math.abs(i - 3.5), sewn = pop(span(late, 0, 4)) * (1 - in(span(t, 38, 45)));
            if (late <= 0 || sewn < .05) continue;
            dash(c, 80 + i, late < 4 ? HOT : THREAD, foot.add(side.mul((i - 3.5) / 3.5 * radius * .74)).add(new V(0, .1, 0)), caster.add(side.mul(i % 2 == 0 ? .35 : -.35)), (1.7 - .7 * span(late, 3, 10)) * sewn, .13);
        }
    }

    private static void sounds(Canvas c, int age) {
        if (age == 0) { c.sound(Layer.WARNING, "block.bell.resonate", .7f, .5f); c.sound(Layer.BODY, "block.sculk_shrieker.shriek", .4f, .5f); }
        if (age == 3) c.sound(Layer.BODY, "item.armor.equip_elytra", 1f, .5f);
        if (age == CATCH) { c.sound(Layer.IMPACT, "item.crossbow.loading_end", 1f, .5f); c.sound(Layer.IMPACT, "block.respawn_anchor.deplete", .5f, .6f); }
        for (int i = 0; i < BEATS.length; i++) if (age == BEATS[i]) { c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1f, .7f + .15f * i); c.sound(Layer.IMPACT, "entity.sheep.shear", .9f, .6f + .1f * i); c.sound(Layer.BODY, "item.crossbow.loading_middle", .7f, .6f + .1f * i); }
        if (age == SNAP) c.sound(Layer.WARNING, "item.armor.equip_elytra", .8f, 1.6f);
        if (age == DIVE) c.sound(Layer.WARNING, "entity.phantom.swoop", 1f, .5f);
        if (age == FALL) { c.sound(Layer.IMPACT, "entity.generic.explode", .9f, .5f); c.sound(Layer.IMPACT, "entity.warden.sonic_boom", .7f, .5f); c.sound(Layer.IMPACT, "block.anvil.land", .5f, .5f); }
        if (age == FALL + BREAK) { c.sound(Layer.BODY, "block.glass.break", .8f, .5f); c.sound(Layer.BODY, "block.wool.break", 1f, .5f); }
        if (age == FALL + 20) c.sound(Layer.BODY, "ui.loom.select_pattern", .9f, .7f);
    }
}
