package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.items.weapon.art.VillageArts.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of the village bow and the village musket look like: birds and fireworks. */
final class VillageSkyVfx {
    private VillageSkyVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }
    private static final Look BROWN = Look.block("brown_terracotta"), CREAM = Look.block("smooth_sandstone"), BEAK = Look.block("orange_concrete");
    private static final Look HOT = Look.block("shroomlight"), GLOW = Look.block("yellow_stained_glass"), GOLD = Look.block("gold_block"), LIME = Look.block("lime_concrete"), STICK = Look.block("stripped_oak_log");

    // ---- birds

    /** 7 slots. A sparrow; flap lifts the wings from -1 to 1 and nod tips it forward onto its beak. */
    private static void bird(Canvas c, int slot, WeaponTheme theme, V at, V face, double size, double flap, double nod) {
        if (size < .05) return;
        Quat turn = Quat.look(face).mul(Quat.axis(LEFT, nod));
        box(c, slot, BROWN, at, v(.5, .46, .72).mul(size), turn); box(c, slot + 1, CREAM, at.add(turn.rotate(v(0, -.13, .08).mul(size))), v(.42, .3, .62).mul(size), turn);
        V head = at.add(turn.rotate(v(0, .3, .4).mul(size))); cube(c, slot + 2, BROWN, head, .4 * size, turn); box(c, slot + 3, BEAK, head.add(turn.rotate(v(0, -.04, .28).mul(size))), v(.14, .12, .26).mul(size), turn);
        box(c, slot + 4, block(theme), at.add(turn.rotate(v(0, .1, -.55).mul(size))), v(.3, .08, .55).mul(size), turn.mul(Quat.axis(LEFT, .25)));
        for (int side = -1; side <= 1; side += 2) {
            Quat wing = turn.mul(Quat.axis(V.FORWARD, side * flap * .95));
            box(c, slot + (side < 0 ? 5 : 6), block(theme), at.add(turn.rotate(v(.22 * side, .14, -.02).mul(size))).add(wing.rotate(v(.42 * side, 0, 0).mul(size))), v(.84, .07, .5).mul(size), wing);
        }
    }

    /** From the bow. An arrow that goes up and out of sight, for no reason. */
    static Effect upward(WeaponTheme theme) {
        return Clip.of(12, (age, c) -> {
            double t = age / 9.0; arrow(c, 0, block(theme), Look.block("iron_block"), v(0, .8 + 13 * t, .6 + 3.2 * t), v(0, 1, .25), 1.5 * (1 - in(span(age, 8, 12))));
            c.beam(2, WHITE, v(0, .3 + 9 * t, .5 + 2.2 * t), v(0, .5 + 12.3 * t, .6 + 3 * t), .05 * (1 - t * .7));
            if (age == 0) c.sound(Layer.IMPACT, "entity.arrow.shoot", 1, 1.2f);
        });
    }

    /** Around the feet of whom they are angry with, local +z away from the holder, so that he sees them come from behind his enemy. The anchor's value is his height, its phase 1 once they sit on his head. */
    static final class Birds extends TrackedEffect {
        private final WeaponTheme theme; private int sat = -1;
        Birds(WeaponTheme theme, Anchor center, int duration) { super(center, duration, 14); this.theme = theme; }
        @Override public double extent() { return 30; }
        @Override public V direction() { return null; }
        private V above(int bird, int age) { return VfxMath.polar(1.25, age * .16 + bird * 2.1, anchor.value + .85 + .25 * Math.sin(age * .2 + bird)); }
        private V flying(int bird, int age) {
            V high = v((bird - 1) * 3 + .4 * Math.sin(age * .3 + bird), anchor.value + 3.6 + .5 * (bird % 2), 4.2); int dive = FIRST + APART * bird; V chest = up(anchor.value * .6);
            if (age < dive) return high.lerp(chest, in(span(age, dive - 9, dive))).add(up(4 * (1 - out(span(age, 4, 10))) + (age < dive - 9 ? .3 * Math.sin(age + bird) : 0)));
            double t = span(age, dive, dive + 9); return chest.lerp(above(bird, age), smooth(t)).add(VfxMath.polar(1.2 * swell(t), bird * 2.1 + 2, 0));
        }
        private V perch(int bird) { return bird == 0 ? up(anchor.value + .24) : v(bird == 1 ? .5 : -.5, anchor.value - .1, bird == 1 ? .1 : -.1); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase == 1 && sat < 0) sat = age;
            int since = sat < 0 ? -1 : age - sat; boolean sitting = since >= SETTLE;
            for (int i = 0; i < BIRDS; i++) {
                if (age < 4) break;
                double size = .8 * out(span(age, 4, 10)); V at = flying(i, age), ahead = flying(i, age + 1).sub(at); double flap = Math.sin(age * 1.5 + i * 2), nod = 0;
                if (since >= 0) {
                    double t = smooth(span(since, i, SETTLE)); V seat = perch(i); at = flying(i, sat).lerp(seat, t).add(up(.9 * swell(t))); ahead = t < 1 ? seat.sub(at) : VfxMath.polar(1, Math.PI + (i - 1) * .9 + (i == 0 ? .9 : 0), 0);
                    if (sitting) { int beat = (since - SETTLE + i) % PECK; nod = beat >= PECK - 2 || beat == 0 && since > SETTLE ? .95 : -.1; flap = beat < 3 ? .8 : -1.25; }
                }
                if (closing > 0) { at = at.add(VfxMath.polar(5 * in(closing), i * 2.1 + 1, 6 * in(closing))); ahead = VfxMath.polar(1, i * 2.1 + 1, .8); flap = Math.sin(age * 1.8 + i); nod = 0; size *= 1 - in(span(closing, .5, 1)); }
                V level = v(ahead.x(), ahead.y() * .8, ahead.z()); bird(c, i * 7, theme, at, level.length() < .02 ? V.FORWARD : level, size, flap, nod);
                int dive = FIRST + APART * i;
                if (since < 0 && age > dive - 6 && age < dive) c.beam(24 + i, WHITE, at, at.sub(ahead.unit().mul(1.6)), .07);
                if (since < 0 && age == dive) { peck(c, at, 8); sound(c, Layer.IMPACT, "entity.player.attack.weak", at, 1, 1.3 + .1 * i); sound(c, Layer.IMPACT, "entity.parrot.ambient", at, .8, 1 + .15 * i); }
                if (closing == 0 && since < 0 && age % 12 == i * 4) sound(c, Layer.BODY, "entity.parrot.fly", at, .5, 1.3);
            }
            if (age == 6) sound(c, Layer.BODY, "entity.parrot.ambient", up(8), 1, .8);
            if (since == 0) sound(c, Layer.BODY, "entity.parrot.fly", up(anchor.value), 1, 1);
            if (sitting && closing == 0) {
                int pecked = since - SETTLE;
                for (int i = 0; i < 2; i++) { double t = (pecked * .05 + i * .5) % 1; c.model(30 + i, Look.glyph("？", (int) (240 * swell(t)) << 24 | 0xFFF3C2), v(i == 0 ? .75 : -.75, anchor.value + .35 + .8 * t, 0), .55 + .2 * t, Quat.axis(V.UP, Math.PI + .15 * Math.sin(age * .3))); }
                if (pecked % PECK == 0) { peck(c, up(anchor.value), 5); sound(c, Layer.IMPACT, "entity.chicken.step", up(anchor.value), 1, 1.5); sound(c, Layer.IMPACT, "block.wood.hit", up(anchor.value), .7, 1.7); if (pecked == 0) sound(c, Layer.IMPACT, "entity.parrot.step", up(anchor.value), 1, 1); }
            }
            if (closing > 0 && closing < .1) sound(c, Layer.BODY, "entity.parrot.fly", up(anchor.value), 1, .8);
        }
        private static void peck(Canvas c, V at, int count) { burst(c, Layer.IMPACT, ParticleKind.CRIT, at, count, .3); for (int i = 0; i < 3; i++) c.point(Layer.DECORATION, Paint.textured(ParticleKind.ITEM, "feather"), at.add(scatter(c.seed(), i).mul(.3))); }
    }

    // ---- fireworks

    /** 7 slots. The rocket: a tube with a paper band, a point, a stick far too long for it, and what comes out behind. Its middle is at a point. */
    private static void rocket(Canvas c, int slot, WeaponTheme theme, V at, V way, double size, double fire, double age) {
        if (size < .05) return;
        V dir = way.unit(); Quat turn = Quat.stand(dir).mul(Quat.axis(V.UP, age * .12));
        box(c, slot, block(theme), at, v(.3, .8, .3).mul(size), turn); box(c, slot + 1, GOLD, at.add(dir.mul(.12 * size)), v(.33, .2, .33).mul(size), turn);
        box(c, slot + 2, GOLD, at.add(dir.mul(.48 * size)), v(.24, .2, .24).mul(size), turn); box(c, slot + 3, WHITE, at.add(dir.mul(.65 * size)), v(.12, .18, .12).mul(size), turn);
        column(c, slot + 4, STICK, at.sub(dir.mul(1.35 * size)), dir, 1.3 * size, .06 * size, 0);
        column(c, slot + 5, HOT, at.sub(dir.mul(.4 * size)), dir.mul(-1), fire * size, .18 * size, age); column(c, slot + 6, WHITE, at.sub(dir.mul(.4 * size)), dir.mul(-1), .5 * fire * size, .11 * size, age * .5);
    }
    static final class Rocket extends TrackedEffect {
        private final WeaponTheme theme;
        Rocket(WeaponTheme theme, Anchor shot, int life) { super(shot, life + 4, 1); this.theme = theme; }
        @Override public double extent() { return 31; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            rocket(c, 0, theme, v(.05 * Math.sin(age * .7), .05 * Math.cos(age * .7), 0), V.FORWARD, .9 * pop(span(age, 0, 4)), .5 + .2 * Math.sin(age * 1.7), age);
            for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.FIREWORK, v(jitter(c.seed() + age, i), jitter(c.seed() + age, i + 9), -2), .12), v(0, 0, -.6));
            if (age % 2 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.WHITE_SMOKE), v(0, 0, -.9));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.firework_rocket.launch", 1, .8f); c.sound(Layer.IMPACT, "item.flintandsteel.use", .8f, 1.2f); }
            if (age % 10 == 5) c.sound(Layer.BODY, "block.fire.extinguish", .15f, 1.8f);
        }
    }
    /** Stuck to somebody, hissing, and swelling faster and faster. */
    static final class Fuse extends TrackedEffect {
        private final WeaponTheme theme; private final int ticks; private final double deep;
        Fuse(WeaponTheme theme, Anchor chest, int ticks, double deep) { super(chest, ticks + 4, 1); this.theme = theme; this.ticks = ticks; this.deep = deep; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            double t = span(age, 0, ticks), beat = Math.abs(Math.sin(age * (.35 + .55 * t))); V way = v(.16 * Math.sin(age * 1.9), .2 + .16 * Math.cos(age * 2.3), 1), at = v(0, .1, -deep - .25);
            rocket(c, 0, theme, at, way, .9 + .4 * t + .16 * beat * t, .4 + .5 * beat, age);
            ring(c, 8, beat > .6 ? WHITE : HOT, at, V.FORWARD, .45 + .35 * beat, 8, .05 + .03 * t, age * .2);
            for (int i = 0; i < 3 + 4 * t; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.FIREWORK, v(jitter(c.seed() + age, i), .6, -1), .16), at.add(v(0, 0, -.6)));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.arrow.hit", 1, .8f); c.sound(Layer.BODY, "entity.creeper.primed", .7f, 1.3f); }
        }
    }

    /** One slot per streak. Sparks that fly out of a point, mostly upward, hang and droop: each a beam from where it is to where it was a moment ago. */
    private static void peony(Canvas c, int slot, int count, V at, double radius, double t, Look... colours) {
        if (t <= 0 || t >= 1) return;
        for (int i = 0; i < count; i++) {
            // Spread evenly over the sphere by the golden angle, so that it is a flower and not a splash.
            double high = 1 - 1.45 * (i + .5) / count, flat = Math.sqrt(1 - high * high); V way = VfxMath.polar(flat, i * 2.39996, high);
            double head = out(span(t, 0, .6)), tail = Math.max(.12, out(span(t - .22, 0, .6))) * (1 - .15 * (1 - t)); c.beam(slot + i, colours[i % colours.length], at.add(way.mul(radius * tail)).sub(up(radius * .3 * t * t * t)), at.add(way.mul(radius * Math.max(.2, head))).sub(up(radius * .5 * t * t * t)), .15 * (1 - in(t)) + .015);
        }
    }
    private static final int LINGER = 24;
    /** By itself: one big red flower, and the paper with the sign for spring. It hangs upside down, as it should. */
    static Effect flower(WeaponTheme theme, double radius) {
        return Clip.of(LINGER + 8, (age, c) -> {
            core(c, 0, V.ZERO, 1.3, age); peony(c, 2, 24, V.ZERO, radius, span(age, 0, LINGER), block(theme), block(theme), GOLD); double size = pop(span(age, 3, 9)) * (1 - in(span(age, LINGER, LINGER + 8)));
            if (age < 14) ring(c, 26, GOLD, V.ZERO, V.UP, radius * out(span(age, 0, 9)) + .1, 14, .12 * (1 - span(age, 0, 14)) + .004, 0);
            V paper = up(1.75 + .01 * age); Quat turn = Quat.axis(V.UP, Math.PI + 1.4 * (1 - out(span(age, 3, 14)))); box(c, 42, GOLD, paper, v(.98, .98, .05).mul(size), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4))); box(c, 43, block(theme), paper, v(.86, .86, .08).mul(size), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            if (size > .05) c.model(44, Look.glyph("春", 0xFFFFE9A0), paper.add(turn.rotate(v(0, 0, .07))), .8 * size, turn.mul(Quat.axis(V.FORWARD, Math.PI)));
            if (age == 0) bang(c, V.ZERO, 0); if (age == 9) c.sound(Layer.BODY, "entity.firework_rocket.twinkle", .8f, 1);
        });
    }
    /** Now: a red flower, then a golden willow above it, then a green ring around everything. */
    static Effect finale(WeaponTheme theme, double wide) {
        return Clip.large(SECOND * 2 + LINGER + 6, (age, c) -> {
            core(c, 0, V.ZERO, 1.2, age); peony(c, 2, 18, V.ZERO, wide * .8, span(age, 0, LINGER), block(theme));
            V high = up(1.5); int second = age - SECOND; core(c, 20, high, 1.2, second);
            for (int i = 0; i < 12 && second > 0; i++) {
                double t = span(second, 0, LINGER + 4), a = i * Math.PI / 6 + .2; if (t >= 1) break;
                V from = willow(high, a, wide, out(span(t - .2, 0, .8))), to = willow(high, a, wide, out(span(t, 0, .8))); c.beam(22 + i, GOLD, from, to, .16 * (1 - in(t)) + .02); if (age % 2 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.WAX_ON), to);
            }
            int third = age - SECOND * 2; core(c, 34, V.ZERO, 1, third);
            if (third > 0) { double t = span(third, 0, 16); if (t < 1) ring(c, 36, LIME, up(-.75), V.UP, .3 + (wide - .3) * out(t), 18, .2 * (1 - in(t)) + .01, t * .6); }
            for (int i = 0; i < 3; i++) if (age == i * SECOND) bang(c, i == 1 ? high : V.ZERO, i);
            if (age == SECOND * 2 + 6) c.sound(Layer.BODY, "entity.firework_rocket.twinkle", 1, 1.2f);
        });
    }
    private static V willow(V high, double a, double wide, double t) { return high.add(VfxMath.polar(wide * .85 * t, a, 1.3 * swell(t * .8) - 2.4 * t * t * t)); }
    /** 2 slots. The flash in the middle, gone at once. */
    private static void core(Canvas c, int slot, V at, double size, int age) {
        double t = span(age, 0, 5); if (age < 0 || t >= 1) return;
        cube(c, slot, WHITE, at, size * .6 * (1 - t), Quat.axis(v(1, 1, 0), .9 + age)); cube(c, slot + 1, GLOW, at, size * (1 - in(t)), Quat.axis(v(0, 1, 1), .5 + age * .6));
    }
    private static void bang(Canvas c, V at, int nth) {
        int[] colours = {0xFF5040, 0xFFD040, 0x70FF60}; burst(c, Layer.IMPACT, ParticleKind.FIREWORK, at, 26, .32); dust(c, Layer.IMPACT, colours[nth], at, 1.6, 14, nth);
        sound(c, Layer.IMPACT, nth == 0 ? "entity.firework_rocket.large_blast" : "entity.firework_rocket.blast", at, 1, .8 + .25 * nth); if (nth == 0) sound(c, Layer.IMPACT, "entity.generic.explode", at, .5, 1.6);
    }
}
