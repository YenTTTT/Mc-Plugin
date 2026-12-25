package com.customrpg.talents.series.storm;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * A thundercloud that gathers over the caster and walks along. The anchor's value is its height above the ground, its
 * phase the volleys so far, its direction the side on which the last bolt left.
 */
final class Cloud extends TrackedEffect {
    /** Ticks until the first volley, and between two. */
    static final int GATHER = 24, GAP = 12;
    /** How far from its middle bolts leave it. */
    static final double RIM = 3;
    private static final int INHALE = 14, BURST = 36;
    private static final Look NIGHT = Look.block("gray_concrete"), DARK = Look.block("gray_concrete_powder"), MID = Look.block("light_blue_terracotta"), PALE = Look.block("clay"), LIT = Look.block("powder_snow");

    /** One lump: distance from the middle, turn, height, the small circle it rolls on, where on it, its size and colour. */
    private record Lump(double ring, double a, double y, double roll, double phase, double wide, double tall, Look look) {}
    /** A dark core, a rim that rolls outward over the top and back underneath, shoulders, a pale crown and loose shreds. */
    private static List<Lump> sculpt(int rim, int shoulder, int crown, int shreds) {
        List<Lump> all = new ArrayList<>(List.of(new Lump(0, 0, .6, 0, 0, 4.7, 1, NIGHT), new Lump(0, Math.PI / 4, .66, 0, 0, 4.6, 1.1, NIGHT), new Lump(0, .5, 1.5, 0, 0, 3, 1.2, DARK)));
        ring(all, rim, 1, 2.6, .62, .42, 1.15, i -> i % 3 == 0 ? DARK : NIGHT);
        ring(all, shoulder, 2, 1.85, 1.5, .34, 1.15, i -> i % 2 == 0 ? MID : DARK);
        ring(all, crown, 3, .95, 2.25, .2, 1.1, i -> i % 3 == 0 ? MID : PALE);
        for (int i = 0; i < shreds; i++) all.add(new Lump(3.7 + .7 * noise(7, i), i * 2.4, .3 + .8 * noise(8, i), 0, 0, .9 + .7 * noise(9, i), .24, i % 2 == 0 ? MID : DARK));
        return List.copyOf(all);
    }
    private static void ring(List<Lump> all, int count, long seed, double ring, double y, double roll, double size, java.util.function.IntFunction<Look> look) {
        for (int i = 0; i < count; i++) {
            double w = size * (.8 + .5 * noise(seed, i));
            all.add(new Lump(ring * (.92 + .16 * noise(seed, i + 20)), (i + .4 * jitter(seed, i + 40)) * Math.PI * 2 / count, y + (i % 2 == 0 ? .2 : -.2), roll, i * 2.4, w, w * (.8 + .2 * noise(seed, i + 60)), look.apply(i)));
        }
    }
    private static final List<Lump> WHOLE = sculpt(13, 8, 6, 3), SMALL = sculpt(8, 4, 3, 1);

    private final Pole first; private final double radius; private final int release; private final boolean whole; private final List<Lump> lumps;
    private int seen, flash = -100;

    /** First is the sign of the first volley; they alternate. Release is the age at which everything comes down at once. */
    Cloud(Anchor anchor, Pole first, double radius, int release) { this(anchor, first, radius, release, true); }
    private Cloud(Anchor anchor, Pole first, double radius, int release, boolean whole) {
        super(anchor, release + BURST, BURST); this.first = first; this.radius = radius; this.release = release; this.whole = whole; lumps = whole ? WHOLE : SMALL;
    }
    /** For demonstrations, where the bolts have to share its models. */
    static Cloud small(Anchor anchor, Pole first, double radius, int release) { return new Cloud(anchor, first, radius, release, false); }
    @Override public double extent() { return 32; }
    @Override public V direction() { return V.FORWARD; }
    @Override public int modelBudget() { return 64; }
    /** Under a low ceiling it stays small, so it does not hang into the view. */
    private double size() { return .6 + .55 * span(anchor.value, 2.8, 5); }

    @Override protected void draw(int age, double closing, Canvas c) {
        if (anchor.phase != seen) { seen = anchor.phase; flash = age; }
        int t = age - release, since = age - flash;
        Pole next = seen % 2 == 0 ? first : first.other();
        if (t < 0) gathered(c, age, t, since, next); else torn(c, t);
        if (t < 0) {
            if (t < -INHALE) belly(c, age, since, next); else streamers(c, t);
            edge(c, age, t);
            haze(c, age);
        } else release(c, t);
        sound(c, age, t);
    }

    /** The lumps spiral in, pile up and roll; before the end the cloud draws its breath: smaller, darker, faster. */
    private void gathered(Canvas c, int age, int t, int since, Pole next) {
        double breath = 1 - .22 * smooth(span(t, -INHALE, -2)), scale = size() * breath, spin = .05 * age + 2.6 * in(span(t, -INHALE, 0));
        V exit = anchor.direction();
        for (int i = 0; i < lumps.size(); i++) {
            Lump lump = lumps.get(i);
            double come = span(age, i * .35, i * .35 + 13), far = 1 - out(come), grown = pop(come) * scale;
            if (grown < .04) continue;
            double a = lump.a + age * (lump.roll == 0 && lump.ring > 0 ? .013 : .006) - far * 2.2, roll = lump.phase + spin;
            V out = VfxMath.polar(1, a, 0);
            V at = out.mul((lump.ring + lump.roll * Math.sin(roll)) * scale + far * 6).add(new V(0, anchor.value + (lump.y + .8 * lump.roll * Math.cos(roll)) * scale + far * 1.4 * jitter(14, i), 0));
            // All lumps lie square to each other, like the clouds of the game: a flat base and a heaped top instead of a pile of rocks.
            c.model(i, look(lump, i, age, t, since, exit == null ? 0 : exit.dot(out), next), at, new V(lump.wide, lump.tall, lump.wide * .94).mul(grown), Quat.axis(V.UP, age * .006 + .09 * jitter(18, i)));
        }
    }
    /** Lightning inside lights the lumps near the place where a bolt leaves; now and then one glows by itself. */
    private Look look(Lump lump, int i, int age, int t, int since, double side, Pole next) {
        if (since < 4 && side > .5 && lump.ring > 1) return since < 2 ? LIT : next.other().pale;
        if (t > -INHALE + 2 && lump.ring > 0 && (age / 2 + i * 3) % 5 == 0) return i % 2 == 0 ? Pole.PLUS.pale : Pole.MINUS.pale;
        return lump.ring > 0 && age % 8 < 2 && noise(age / 8, i) > .94 ? next.pale : lump.look;
    }
    /** The end: the cloud bursts. White, empty puffs fly out over the whole reach and shrink to nothing one by one. */
    private void torn(Canvas c, int t) {
        int puffs = whole ? 6 : 3;
        double away = out(span(t, 0, 8));
        for (int i = 0; i < puffs; i++) {
            double size = size() * (1.1 + .4 * noise(13, i)) * (1 - in(span(t, 4 + 8 * noise(14, i), 18 + 16 * noise(16, i)))), a = (i + .3 * jitter(15, i)) * Math.PI * 2 / puffs + .004 * t;
            if (size < .08) continue;
            V at = VfxMath.polar(1.6 * (1 - away) + radius * (i % 2 == 0 ? .86 : .52) * away, a, anchor.value + (.8 + 1.1 * away * noise(17, i)) * size() + .015 * t);
            Look look = t < 4 ? LIT : PALE;
            c.model(3 + i * 2, look, at, new V(1.7, .95, 1.4).mul(size), Quat.IDENTITY);
            c.model(4 + i * 2, look, at.add(new V(.55 * (i % 2 == 0 ? 1 : -1), .38, .3).mul(size)), new V(1, .85, 1.1).mul(size), Quat.IDENTITY);
        }
    }
    /** Light gathers under it in the colour that comes next, and small currents run over its face. */
    private void belly(Canvas c, int age, int since, Pole next) {
        int step = age / 2, coming = age < GATHER ? 0 : (age - GATHER) % GAP;
        for (int i = 0; i < 3; i++) {
            double glow = since < 5 ? 1 - since / 5.0 : in(span(coming, 5, GAP)), a = i * 2.1 + seen * .9;
            if (glow > .05) c.model(40 + i, since < 2 ? Volt.WHITE : (since < 5 ? next.other() : next).bright, VfxMath.polar((.9 + 1.2 * noise(13, i + seen)) * size(), a, anchor.value + .05), new V(1.2 * glow + .1, .1, .4 * glow + .1), Quat.axis(V.UP, a * 2));
        }
        if (age < GATHER - 10 || step % 6 > 2) return;
        double a = noise(step / 6, 1) * Math.PI * 2, b = a + .7 + .6 * noise(step / 6, 2), r = 3.35 * size();
        List<V> way = Volt.path(VfxMath.polar(r, a, anchor.value + 1.3 * noise(step / 6, 3)), VfxMath.polar(r, b, anchor.value + 1.3 * noise(step / 6, 4)), 5, .8, 0, c.seed() + step);
        Volt.bolt(c, 44 + step % 2 * 5, way, 1, .09, 0, next, next, new Volt.Beat(0, false, 1, 0), false, step);
    }
    /** Small plus and minus signs on the ground run round the edge of what it can reach. */
    private void edge(Canvas c, int age, int t) {
        double grow = radius * out(span(age, 6, GATHER)), near = span(t, -INHALE, 0);
        if (grow > .3) for (int i = 0; i < 8; i++) {
            Pole pole = i % 2 == 0 ? Pole.PLUS : Pole.MINUS;
            double a = i * Math.PI / 4 + age * .022 + 1.2 * in(near), half = .06 + .03 * near;
            c.beam(54 + i, pole.bright, VfxMath.polar(grow, a - half, .08), VfxMath.polar(grow, a + half, .08), .13 + .05 * near);
            if (whole && pole == Pole.PLUS) c.beam(62 + i, pole.bright, VfxMath.polar(grow * (1 - half), a, .085), VfxMath.polar(grow * (1 + half), a, .085), .13 + .05 * near);
        }
    }
    /** Soft dark puffs fill the gaps between the lumps, and a little rain falls. */
    private void haze(Canvas c, int age) {
        if (age < 6 || age % 2 != 0) return;
        for (int i = 0; i < 6; i++) {
            double h = noise(age, i + 9), a = noise(age, i + 5) * Math.PI * 2;
            c.point(Layer.BODY, Paint.dust(h > .6 ? 0x7E8496 : 0x34383F, 4), VfxMath.polar((3.9 - 2.4 * h + .5 * noise(age, i)) * size(), a, anchor.value + (.1 + 2.5 * h) * size()));
        }
        if (age > GATHER - 6) for (int i = 0; i < 4; i++) c.point(Layer.DECORATION, Paint.trail(0x9FB9CC, new V(.25, .1 - anchor.value, .1), 9), VfxMath.polar(1.9 + 2.2 * noise(age, i + 20), noise(age, i + 30) * Math.PI * 2, anchor.value));
    }

    private int strikes() { return whole ? 5 : 3; }
    private static Pole sign(int i, int round) { return (i + round) % 2 == 0 ? Pole.PLUS : Pole.MINUS; }
    /** Where the cloud ends in bolts: a near round, then a far one between the places of the first. */
    private V foot(Canvas c, int i, int round) { return VfxMath.polar(radius * (round == 0 ? .5 : .88), (i + round * .5 + .2 * jitter(c.seed(), i + round * 9)) * Math.PI * 2 / strikes(), .04); }
    /** Before it lets go, something answers from the ground where the first round will fall. */
    private void streamers(Canvas c, int t) {
        double high = .4 + 1.7 * in(span(t, -INHALE, 0));
        int step = Math.floorMod(t / 2, 64);
        for (int i = 0; i < strikes(); i++) {
            V foot = foot(c, i, 0);
            Volt.bolt(c, 70 + step % 2 * 24 + i * 3, Volt.path(foot, foot.add(new V(.5 * jitter(step, i), high * (.7 + .3 * noise(step, i)), .5 * jitter(step, i + 9))), 3, .9, 0, c.seed() + step * 11L + i), 1, .1, .6, sign(i, 1), sign(i, 1), new Volt.Beat(0, t % 4 == 0, 1, 0), false, i);
        }
    }
    /** Two rounds of bolts run outward from the caster and burn what they hit. */
    private void release(Canvas c, int t) {
        Volt.Beat beat = Volt.beat(t, 17);
        int round = beat.shape();
        for (int i = 0; i < strikes(); i++) {
            V foot = foot(c, i, round), top = foot.scale(new V(.86, 0, .86)).add(new V(.7 * jitter(c.seed(), i + 30), anchor.value + .9 * size(), .7 * jitter(c.seed(), i + 40)));
            Pole pole = sign(i, round);
            List<V> way = Volt.path(top, foot, 6, .85, 0, c.seed() + i * 31L + round);
            // Some go out at once, so the marks of both rounds fit in.
            if (t < 6 || t < 17 && i % 2 == 0) Volt.bolt(c, 120 + round * 60 + i * 6, way, 1, .19, .2, pole, pole, beat, false, c.seed() + i);
            if (t < 6) Volt.fork(c, 120 + round * 60 + 36 + i * 3, way, 1 + (i + round) % 3, 2.6, beat.hot() ? .22 : .13, pole.bright, c.seed() + i + round);
            else for (int r = 0; r < 2; r++) Volt.scar(c, 250 + r * 20 + i * 3, foot(c, i, r), 2.1, 1, .12, t - 2 - r * 2, BURST - 4, sign(i, r), c.seed() + i + r * 7);
            if (t == 0 || t == 4) for (int j = 0; j < 5; j++) c.point(Layer.BODY, Paint.moving(j < 2 ? ParticleKind.CLOUD : ParticleKind.ELECTRIC, scatter(c.seed() + i, j).add(new V(0, .8, 0)), .3 + .2 * noise(i, j)), foot);
        }
    }
    private void sound(Canvas c, int age, int t) {
        if (age == 0) { c.sound(Layer.WARNING, "entity.lightning_bolt.thunder", .5f, .6f); c.sound(Layer.WARNING, "item.trident.thunder", .5f, .6f); }
        if (age == 12) c.sound(Layer.BODY, "entity.breeze.inhale", .7f, .6f);
        if (t < -INHALE && age % 46 == 30) c.sound(Layer.DECORATION, "entity.lightning_bolt.thunder", .25f, .8f);
        if (t == -INHALE) { c.sound(Layer.WARNING, "block.beacon.deactivate", .7f, .8f); c.sound(Layer.WARNING, "entity.breeze.inhale", .8f, .5f); }
        if (t == 4) c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", .8f, .8f);
        if (t == 14) c.sound(Layer.BODY, "entity.lightning_bolt.thunder", .35f, .5f);
        if (t != 0) return;
        c.shake(12);
        c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xFFFFFF), new V(0, anchor.value + .5, 0));
        burst(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, anchor.value + .8, 0), 30, .5); wave(c, Layer.IMPACT, ParticleKind.ELECTRIC, new V(0, .4, 0), 24, .9);
        c.sound(Layer.IMPACT, "entity.lightning_bolt.thunder", 1f, .7f); c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", 1f, .6f); c.sound(Layer.IMPACT, "item.trident.thunder", .8f, .8f);
    }
}
