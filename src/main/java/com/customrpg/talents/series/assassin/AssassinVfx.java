package com.customrpg.talents.series.assassin;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Assassins are thin, fast and quiet: black paper that unfolds, pale edges, one red line when it matters. */
final class AssassinVfx {
    private AssassinVfx() {}
    private static final Look BLACK = Figure.SKIN, DARK = Figure.CLOTH, PALE = Figure.STEEL, RED = Figure.EYES, TILE = Figure.PLATE,
            MIST = Look.block("gray_stained_glass"), HAZE = Look.block("light_gray_stained_glass");
    private static final VfxShapes.Blade STEEL = VfxShapes.Blade.of("light_gray_concrete", "white_concrete", "gray_glazed_terracotta", "black_concrete");

    private static V side(V way) { V s = V.UP.cross(way); return s.length() < .05 ? new V(1, 0, 0) : s.unit(); }
    /** A pale edge with a black back, the one blade shape of this branch. Uses two slots per segment. */
    private static void edge(Canvas c, int slot, V center, V normal, V toward, double radius, double degrees, int segments, double width) {
        if (width < .01) return;
        crescent(c, slot, BLACK, center, normal, toward, radius - width * .5, degrees, segments, width);
        crescent(c, slot + segments, PALE, center, normal, toward, radius, degrees * .96, segments, width * .32);
    }

    /** A cut in the air that tapers to both ends. Two slots. */
    private static void needle(Canvas c, int slot, Look look, V middle, V line, double reach, double width) {
        if (width < .006 || reach < .05) return;
        V half = line.unit().mul(reach);
        c.beam(slot, look, middle.sub(half), middle.add(half), width * .45);
        c.beam(slot + 1, look, middle.sub(half.mul(.52)), middle.add(half.mul(.52)), width);
    }

    /** Somebody was here and is there now: threads of shadow that their tails have to catch up with. */
    static final class Slip implements Effect {
        static final int STAB = 3;
        private final V from, to; private final boolean both;
        /** Whether something else already stands where the body left, so that no door has to close there. */
        private boolean filled;
        Slip filled() { filled = true; return this; }
        Slip(V from, V to, boolean both) { this.from = from; this.to = to; this.both = both; }
        @Override public int duration() { return 14; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            V way = to.sub(from), side = side(way);
            threads(c, 0, from, to, side, age, both ? 4 : 7, both ? .45 : 0);
            if (both) threads(c, 10, to, from, side, age, 4, -.45);
            // Two halves of a black door fall shut where the body left.
            double shut = out(span(age, 0, 5)), thin = 1 - in(span(age, 4, 11));
            for (int i = 0; i < 2; i++) {
                V at = from.add(side.mul((i * 2 - 1) * (.62 * (1 - shut) + .03))).add(new V(0, 1 + .2 * shut, 0));
                if (thin > .02 && !filled) c.model(20 + i, i == 0 ? BLACK : PALE, at, new V(.34 * (1 - shut) + .03 * thin, (1.9 + .7 * shut) * thin, .03), Quat.look(way.length() < .01 ? V.FORWARD : new V(way.x(), 0, way.z()), V.UP));
            }
            if (age == 0) {
                burst(c, Layer.BODY, ParticleKind.SMOKE, from.add(new V(0, .9, 0)), 10, .05);
                c.soundAt(Layer.IMPACT, from, "entity.phantom.flap", .6f, 1.5f); c.soundAt(Layer.BODY, to, "entity.illusioner.mirror_move", .6f, 1.25f);
            }
        }
        private static void threads(Canvas c, int slot, V from, V to, V side, int age, int count, double shift) {
            for (int i = 0; i < count; i++) {
                double late = .5 * i % 2, head = out(span(age, late, late + 3)), tail = out(span(age, late + 2, late + 9));
                if (head - tail < .02) continue;
                double y = .25 + 1.45 * ((i * 3) % count) / Math.max(1, count - 1.0), x = shift + .3 * jitter(c.seed() + slot, i);
                V line = side.mul(x).add(new V(0, y, 0)), bow = side.mul((i % 2 == 0 ? .5 : -.5) * swell((head + tail) / 2));
                c.beam(slot + i, i % 3 == 0 ? PALE : i % 3 == 1 ? BLACK : DARK, from.lerp(to, tail).add(line).add(bow), from.lerp(to, head).add(line).add(bow), (i % 3 == 0 ? .035 : .10) * (1 - .6 * tail));
            }
        }
    }

    /** One thrown crescent. The combat clock moves it; the first one is the caster's own. */
    static final class Blade { final V from; V goal, at; boolean stuck; Blade(V from, V goal) { this.from = from; this.goal = goal; at = from; } }
    /** Crescents from every side that meet in one point and go on. */
    static final class Cross implements Effect {
        static final int WIND = 3, FLIGHT = 7, BEYOND = 4, HIT = WIND + FLIGHT - 1;
        private final List<Blade> blades;
        Cross(List<Blade> blades) { this.blades = List.copyOf(blades); }
        @Override public int duration() { return HIT + 14; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            double grow = pop(span(age, 0, WIND + 1)), fade = 1 - in(span(age, HIT, HIT + BEYOND + 1));
            for (int i = 0; i < blades.size(); i++) {
                Blade blade = blades.get(i);
                V way = blade.goal.sub(blade.from).unit(), side = side(way), up = way.cross(side).unit();
                double tilt = (i == 0 ? .65 : -.75 + i * 1.15) + (i % 2 == 0 ? 1 : -1) * .10 * age;
                V normal = side.mul(Math.sin(tilt)).add(up.mul(Math.cos(tilt))), at = blade.at;
                double size = (i == 0 ? 1.35 : 1.1) * grow;
                if (age > HIT && blade.stuck) continue;
                if (fade > .02) {
                    if (i == 0) edge(c, 0, at.sub(way.mul(size * .7)), normal, way, size, 165, 5, .30 * fade * grow);
                    else crescent(c, 4 + i * 6, i % 2 == 0 ? PALE : Figure.SCARF, at.sub(way.mul(size * .7)), normal, way, size, 160, 5, .22 * fade * grow);
                    if (age >= WIND && age <= HIT) c.point(Layer.OUTLINE, Paint.of(ParticleKind.SMOKE), at.sub(way.mul(.8)));
                }
                // What remains of the meeting: one long scratch in the air per blade, all through the same point.
                int t = age - HIT;
                if (t >= 0 && !blade.stuck) {
                    double reach = 2.4 * out(span(t, -1, 2)), thin = 1 - in(span(t, 2, 12));
                    V lean = way.mul(.45).add(normal.cross(way)).unit();
                    needle(c, 40 + i * 2, i % 2 == 0 ? PALE : BLACK, blade.goal.add(lean.mul(.5 * span(t, 3, 12))), lean, reach, (i == 0 ? .16 : .11) * thin);
                }
            }
            V middle = blades.getFirst().goal;
            if (age == HIT) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, middle, 8 + blades.size() * 4, .35);
                c.point(Layer.IMPACT, Paint.of(ParticleKind.SWEEP), middle);
                c.soundAt(Layer.IMPACT, middle, "entity.player.attack.sweep", .8f, 1.5f); c.soundAt(Layer.IMPACT, middle, "item.trident.hit", .5f, 1.8f);
            }
            if (age >= HIT) debris(c, 52, BLACK, Math.min(6, 2 + blades.size()), middle, .16, .2, age - HIT, .13 * (1 - span(age, HIT + 4, HIT + 13)) + .005);
            if (age == 0) c.soundAt(Layer.BODY, blades.getFirst().from, "item.armor.equip_leather", .5f, 1.6f);
            if (age == WIND) c.soundAt(Layer.BODY, blades.getFirst().from, "item.trident.throw", .6f, 1.8f);
        }
    }

    /** Seven cuts in half a second. The caster's afterimage seems to stand on both sides of the enemy at once. */
    static final class Flurry extends TrackedEffect {
        static final int[] BEATS = {2, 3, 5, 6, 8, 9, 11};
        static final int FINISH = 15, LENGTH = FINISH + 14;
        /** Ticks between the cuts that are added after the last one, and how many there can be. */
        static final int MORE = 4, EXTRA = 3;
        private final double range;
        /** The combat clock says how many cuts it adds. */
        int extra;
        Flurry(Anchor anchor, double range) { this(anchor, range, false); }
        /** With more to come it stays around for as long as the added cuts may need. */
        Flurry(Anchor anchor, double range, boolean more) { super(anchor, LENGTH + (more ? EXTRA * MORE : 0), 4); this.range = range; }
        private static int beat(int i) { return i < BEATS.length ? BEATS[i] : FINISH + MORE * (i - BEATS.length + 1); }
        @Override public int modelBudget() { return 64; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V middle = new V(0, 1.05, range * .62);
            for (int i = 0; i < BEATS.length + extra; i++) {
                int t = age - beat(i);
                int hand = i % 2 == 0 ? 1 : -1;
                if (t >= 0 && t < 3) {
                    // Beside the enemy for three ticks, already gone when you look.
                    V at = new V(hand * 1.35, 0, range * (.5 + .22 * noise(c.seed(), i)));
                    Figure.draw(c, 100 + i % 2 * 12, at, new V(-hand, 0, .25), Figure.mix(Figure.COCK, Figure.STRIKE, span(t, -1, 1)), t < 2 ? 1 : .35, 1, .8, true, age);
                }
                if (t < 0 || t > 3) continue;
                double turn = hand * (.35 + .9 * noise(c.seed(), i + 10)), thin = 1 - in(span(t, 1, 5));
                V normal = VfxMath.rotate(V.UP, V.FORWARD, turn), toward = VfxMath.rotate(V.FORWARD, normal, hand * (.9 - 1.5 * out(span(t, -1, 3))));
                edge(c, i % 3 * 10, new V(0, 1.05, range * .28), normal, toward, range * .46, 105, 5, .20 * thin);
                // An added cut is one the enemy has asked for: it carries the red line.
                if (i >= BEATS.length && thin > .05) crescent(c, 70 + i % 2 * 5, RED, new V(0, 1.05, range * .28), normal, toward, range * .40, 90, 5, .09 * thin);
                if (t == 0) c.sound(Layer.BODY, "entity.player.attack.sweep", .35f, 1.5f + i * .07f);
            }
            int t = age - FINISH;
            if (t < -3) return;
            if (t < 0) { gather(c, Layer.WARNING, 0x2A2A30, middle, 1.2, 4, age, FINISH); return; }
            // The last one is a cross as wide as everything before.
            double open = out(span(t, -1, 2)), thin = (1 - in(span(t, 3, 12))) * (1 - closing);
            for (int i = 0; i < 2; i++) {
                V normal = VfxMath.rotate(V.UP, V.FORWARD, i == 0 ? .78 : -.78);
                edge(c, 40 + i * 12, new V(0, 1.05, range * .1), normal, V.FORWARD, range * .72 + .35 * out(span(t, 0, 8)), 40 + 80 * open, 6, .34 * thin);
            }
            if (t == 0) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, middle, 16, .4);
                c.sound(Layer.IMPACT, "entity.player.attack.sweep", .9f, .75f); c.sound(Layer.IMPACT, "entity.player.attack.strong", .6f, 1.2f);
            }
        }
    }

    /** Black cloth rises around somebody, wraps them up and is suddenly empty. */
    static final class Fold implements Effect {
        @Override public int duration() { return 16; }
        @Override public void frame(int age, Canvas c) {
            double rise = out(span(age, 0, 6)), wrap = in(span(age, 4, 9)), drop = in(span(age, 8, 15));
            for (int i = 0; i < 7; i++) {
                // Petals lying on the ground fold up around the body, then twist shut.
                double a = i * Math.PI * 2 / 7 + age * .05 + wrap * 2.4, reach = 1.15 - .98 * wrap, tilt = 1.45 * (1 - rise) + .12 * (1 - wrap), tall = (1.2 + .3 * noise(c.seed(), i)) * (.35 + .65 * rise) * (1 + .3 * wrap) * (1 - drop);
                if (tall < .03) continue;
                V out = VfxMath.polar(1, a, 0);
                c.model(i, i % 3 == 2 ? Figure.SLEEVE : BLACK, out.mul(reach + Math.sin(tilt) * tall / 2).add(new V(0, Math.cos(tilt) * tall / 2 + .03, 0)), new V(1.02 * (1 - .8 * wrap), tall, .035), Quat.look(out, V.UP).mul(Quat.axis(new V(1, 0, 0), tilt)));
            }
            if (age >= 8) ring(c, 10, BLACK, new V(0, .05, 0), V.UP, .3 + 1.3 * out(span(age, 8, 15)), 7, .07 * (1 - drop) + .003, age * .06);
            if (age == 8) wave(c, Layer.BODY, ParticleKind.SMOKE, new V(0, .15, 0), 12, .08);
            if (age == 0) { c.sound(Layer.IMPACT, "block.wool.break", .8f, .7f); c.sound(Layer.BODY, "entity.phantom.flap", .5f, .9f); }
            if (age == 8) c.sound(Layer.IMPACT, "entity.illusioner.mirror_move", .7f, .8f);
        }
    }

    /** A canister bursts into a low bank of fog, and something in there has a knife. */
    static final class Smoke implements Effect {
        static final int THROW = 10, BEAT = 15, STAB = 4;
        private static final class Stab { final V at, side; int began = -1, place; Stab(V at, V side) { this.at = at; this.side = side; } }
        private final V hand; private final double radius; private final int ticks;
        private final List<Stab> stabs = new ArrayList<>();
        /** The combat clock lights it, and FUSE ticks later all of it goes off. */
        static final int FUSE = 4;
        boolean lit; private int litAt = -1;
        private int next;
        Smoke(V hand, double radius, int ticks) { this.hand = hand; this.radius = radius; this.ticks = ticks; }
        /** A silhouette comes out of the fog at this side and cuts STAB ticks later. */
        void stab(V at, V side) { if (stabs.size() < 2) stabs.add(new Stab(at, side)); }
        @Override public int duration() { return THROW + ticks + 12; }
        @Override public double extent() { return 28; }
        @Override public int modelBudget() { return 64; }
        @Override public boolean done(int age) { return litAt >= 0 && age - litAt > FUSE + 16; }
        @Override public void frame(int age, Canvas c) {
            if (lit && litAt < 0) litAt = age;
            int blast = litAt < 0 ? -FUSE : age - litAt - FUSE;
            if (age < THROW) {
                double t = (age + 1) / (double) THROW;
                V at = hand.lerp(new V(0, .1, 0), t).add(new V(0, 1.9 * swell(t), 0));
                Quat spin = Quat.axis(new V(1, .3, 0), age * .9);
                c.model(0, TILE, at, .26, spin); c.model(1, BLACK, at.add(spin.rotate(new V(0, .16, 0))), new V(.12, .12, .12), spin);
                c.point(Layer.OUTLINE, Paint.of(ParticleKind.SMOKE), at);
                if (age == 0) c.soundAt(Layer.BODY, hand, "entity.snowball.throw", .6f, .8f);
                circle(c, Layer.WARNING, Paint.dust(0x77777F, .8f), new V(0, .08, 0), V.UP, radius, 20, age * .1);
                return;
            }
            int t = age - THROW;
            double end = (1 - in(span(t, ticks - 4, ticks + 11))) * (1 - in(span(blast, 0, 7))), burst = 1 + .45 * out(span(blast, 0, 7)) - .12 * span(blast, -FUSE, 0);
            // Three torn ribbons of smoke wind around the true edge; the fog itself is dust, so whoever stands in it stays visible.
            for (int i = 0; i < 3; i++) {
                double grow = out(span(t, i * 2, i * 2 + 9)), turn = t * (i == 1 ? -.045 : .035) + i * 2.1, wide = (.85 - .18 * i) * grow * end;
                if (wide > .02) crescent(c, i * 5, i == 1 ? HAZE : MIST, new V(0, .22 + .55 * i + .08 * Math.sin(t * .07 + i * 2), 0), new V(.12 * Math.sin(turn), 1, .12 * Math.cos(turn)), VfxMath.polar(1, turn, 0), radius * (1 - .14 * i) * grow * burst, 190, 5, wide);
            }
            if (end > .02) for (int i = 0; i < 2; i++) c.model(16 + i, Look.sheet(i == 0 ? 0x70303036 : 0x50505058), new V(0, .035 + i * .012, 0), radius * 1.7 * out(span(t, 0, 7)) * end, flat(i * Math.PI / 4));
            if (t < ticks - 8 && blast < 0) for (int i = 0; i < 10; i++) {
                // Every other puff rolls along the edge.
                double far = i % 2 == 0 ? .97 : Math.sqrt(noise(c.seed(), t * 9 + i)), high = .2 + 1.5 * noise(c.seed(), t * 9 + i + 5000) * (1.15 - .6 * far);
                c.point(Layer.BODY, Paint.fade(i % 3 == 0 ? 0x9A9AA2 : 0x55555C, 0x2C2C32, 3.4f), VfxMath.polar(radius * far, t * 2.4 + i * 2.1, high));
            }
            debris(c, 20, TILE, 5, new V(0, .1, 0), .17, .3, t, .16 * (1 - span(t, 10, 16)) + .004);
            if (t == 0) {
                wave(c, Layer.IMPACT, ParticleKind.WHITE_SMOKE, new V(0, .3, 0), 24, .22); burst(c, Layer.BODY, ParticleKind.POOF, new V(0, .4, 0), 12, .16);
                c.sound(Layer.IMPACT, "block.fire.extinguish", .7f, .7f); c.sound(Layer.IMPACT, "block.decorated_pot.shatter", .6f, .9f); c.sound(Layer.BODY, "block.wool.break", .8f, .5f);
            }
            if (litAt >= 0) blast(c, blast);
            for (int i = stabs.size() - 1; i >= 0; i--) {
                Stab stab = stabs.get(i);
                if (stab.began < 0) { stab.began = age; stab.place = next++ % 2; }
                int s = age - stab.began;
                if (s > 11) { stabs.remove(i); continue; }
                V way = stab.side.mul(-1).unit();
                double go = out(span(s, 0, STAB)), gone = in(span(s, STAB + 2, 11));
                Figure.draw(c, 30 + stab.place * 12, stab.at.add(stab.side.mul(1.5 - .9 * go)).add(way.mul(1.6 * gone)), way,
                        Figure.mix(Figure.DASH, Figure.STRIKE, go), (.25 + .75 * go) * (1 - gone), 1 + .3 * gone, 1 - go, true, age);
                if (s == STAB) c.soundAt(Layer.IMPACT, stab.at, "entity.player.attack.sweep", .4f, 1.7f);
            }
        }
        /** The canister glows, then every knife in the fog comes out at once: a low black star with pale edges. */
        private void blast(Canvas c, int t) {
            if (t < 0) {
                c.model(56, RED, new V(0, .3 + .1 * (t + FUSE), 0), .20 + .06 * (t + FUSE), Quat.axis(new V(1, 1, 0).unit(), t * .8));
                if (t == -FUSE) c.sound(Layer.WARNING, "entity.creeper.primed", .6f, 1.8f);
                return;
            }
            double open = out(span(t, -1, 4)), tail = in(span(t, 2, 11));
            for (int i = 0; i < 7; i++) {
                double a = i * Math.PI * 2 / 7 + noise(c.seed(), 40), far = radius * (.95 + .25 * noise(c.seed(), i + 41));
                V way = VfxMath.polar(1, a, .06 + .16 * noise(c.seed(), i + 50));
                // The one that would point at its owner's eyes stays short.
                if (new V(hand.x(), 0, hand.z()).length() > .1 && way.dot(new V(hand.x(), 0, hand.z()).unit()) > .8) far *= .5;
                V from = way.mul(far * tail * .9).add(new V(0, .35, 0)), to = way.mul(far * open).add(new V(0, .35, 0));
                if (to.sub(from).length() < .1) continue;
                needle(c, 56 + i * 3, BLACK, from.lerp(to, .5), way, to.sub(from).length() / 2, .24 * (1 - .7 * tail));
                c.beam(58 + i * 3, i % 3 == 0 ? RED : PALE, from.lerp(to, .3).add(new V(0, .13, 0)), to.add(way.mul(.35 * (1 - tail))), .06 * (1 - .7 * tail));
            }
            if (t < 12) debris(c, 80, TILE, 6, new V(0, .4, 0), .26, .3, t, .20 * (1 - span(t, 6, 12)) + .004);
            if (t == 0) {
                wave(c, Layer.IMPACT, ParticleKind.LARGE_SMOKE, new V(0, .4, 0), 20, .30); burst(c, Layer.BODY, ParticleKind.POOF, new V(0, .7, 0), 14, .30);
                c.sound(Layer.IMPACT, "entity.generic.explode", .5f, 1.6f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .9f, .6f); c.sound(Layer.IMPACT, "item.trident.hit", .7f, .9f);
            }
        }
    }

    /** The four daggers around a marked enemy. Axis points to the caster at the moment of the cast. */
    static final class Daggers {
        private final V axis; final boolean[] in = new boolean[4]; final int[] since = {-1, -1, -1, -1}; boolean burst; int burstAt = -1;
        Daggers(V axis) { this.axis = new V(axis.x(), 0, axis.z()).unit(); }
        V way(int i) { return VfxMath.rotate(axis, V.UP, i * Math.PI / 2); }
        /** Drives in the dagger nearest to this direction. False when it is in already. */
        boolean drive(V to) {
            int best = 0; V flat = new V(to.x(), 0, to.z()).unit();
            for (int i = 1; i < 4; i++) if (way(i).dot(flat) > way(best).dot(flat)) best = i;
            if (in[best]) return false;
            return in[best] = true;
        }
        int count() { int n = 0; for (boolean one : in) if (one) n++; return n; }
        boolean full() { return count() == 4; }
    }
    static final class Seal extends TrackedEffect {
        static final int CLOSE = 9;
        private final Daggers daggers; private final double height, width;
        Seal(Anchor anchor, Daggers daggers, double height, double width, int ticks) { super(anchor, ticks + CLOSE + 24, 10); this.daggers = daggers; this.height = height; this.width = width; }
        @Override public V direction() { return V.FORWARD; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (daggers.burst && daggers.burstAt < 0) daggers.burstAt = age;
            int b = daggers.burstAt < 0 ? -1 : age - daggers.burstAt;
            double hover = width / 2 + 1.25, length = 1.4;
            V heart = new V(0, height * .58, 0);
            for (int i = 0; i < 4; i++) {
                V way = daggers.way(i);
                if (daggers.in[i] && daggers.since[i] < 0) daggers.since[i] = age;
                int s = daggers.since[i] < 0 ? -1 : age - daggers.since[i];
                double arrive = out(span(age, i * 2, i * 2 + 7)), spin = 0, reach = hover + .10 * Math.sin(age * .13 + i * 1.6) + 1.4 * (1 - arrive), sink = 0;
                if (s >= 0) {
                    // A short pull back, then in up to the guard.
                    reach = s < 2 ? hover + .25 * s : hover + (width / 2 + .42 - hover) * out(span(s, 1, 4));
                    if (s < 8) reach += .06 * Math.sin(s * 2.6) * (1 - s / 8.0);
                }
                if (b >= 0) {
                    spin = b < CLOSE ? 6 * in(span(b, 0, CLOSE)) : 6;
                    reach += b < CLOSE ? .3 * smooth(span(b, 0, CLOSE - 1)) : -(width + 3.4) * out(span(b, CLOSE - 1, CLOSE + 4));
                } else if (closing > 0) sink = in(closing);
                double size = length * arrive * (b >= CLOSE ? 1 - in(span(b, CLOSE + 3, CLOSE + 11)) : 1 - .5 * sink);
                if (size < .06) continue;
                V tip = way.mul(-1).add(new V(0, -1.6 * sink, 0)).unit();
                V grip = heart.add(way.mul(reach + length * .72)).sub(new V(0, (heart.y() - .05) * sink, 0)).add(new V(0, .9 * (1 - arrive), 0));
                sword(c, i * 5, STEEL, grip, tip, VfxMath.rotate(V.UP, tip, spin + (i % 2) * Math.PI / 2), size);
                if (s == 3) { c.sound(Layer.IMPACT, "item.trident.hit", .5f, 1.1f + .2f * daggers.count()); burst(c, Layer.IMPACT, ParticleKind.CRIT, heart.add(way.mul(width / 2)), 6, .2); }
                // Driven daggers show a red thread to the heart: that side is done.
                if (s >= 3 && b < CLOSE && closing == 0) c.beam(20 + i, RED, heart.add(way.mul(reach + .1)), heart.add(way.mul(reach + .62)), .075);
                if (b >= CLOSE) {
                    double thin = 1 - in(span(b, CLOSE, CLOSE + 10));
                    V slant = way.add(new V(0, i % 2 == 0 ? .35 : -.35, 0)).unit();
                    needle(c, 24 + i * 2, i % 2 == 0 ? PALE : RED, heart, i < 2 ? slant : VfxMath.rotate(slant, V.UP, .5), (i < 2 ? 2.9 : 1.8) * out(span(b, CLOSE - 1, CLOSE + 2)), (i < 2 ? .17 : .12) * thin);
                }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.illusioner.prepare_mirror", .5f, 1.5f); c.sound(Layer.BODY, "item.trident.return", .6f, .8f); }
            if (b == 0) c.sound(Layer.WARNING, "entity.illusioner.prepare_blindness", .6f, 1.6f);
            if (b == CLOSE) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, heart, 26, .5); wave(c, Layer.OUTLINE, ParticleKind.SMOKE, new V(0, .15, 0), 14, .16);
                c.sound(Layer.IMPACT, "entity.player.attack.crit", .9f, .7f); c.sound(Layer.IMPACT, "item.trident.hit", .8f, .7f); c.sound(Layer.IMPACT, "block.glass.break", .4f, .7f);
            }
            if (b >= CLOSE) debris(c, 34, BLACK, 7, heart, .2, .22, b - CLOSE, .17 * (1 - span(b, CLOSE + 5, CLOSE + 13)) + .004);
        }
    }

    /** Every body that ran through leaves a cut that waits. When the last one has passed, all of them open. */
    static final class Hanging extends TrackedEffect {
        static final int LEAD = 3, GAP = 4, TAIL = 20;
        private final List<V> lines, origins; private final int last; private final double height;
        private final int[] since = new int[8];
        /** Origins are the places the bodies start from, in the order they leave. */
        Hanging(Anchor anchor, List<V> lines, List<V> origins, int last, double height) { super(anchor, last + TAIL, 5); this.lines = lines; this.origins = origins; this.last = last; this.height = height; Arrays.fill(since, -1); }
        @Override public V direction() { return V.FORWARD; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V heart = new V(0, height * .55, 0);
            int snap = age - last - 2;
            // Threads on the ground tell who will come through and from where; each is wound in by its own runner.
            if (snap < 0) for (int i = 0; i < Math.min(6, origins.size()); i++) {
                V from = origins.get(i).sub(anchor.at());
                double gone = span(age, LEAD + i * GAP, LEAD + i * GAP + Shade.THROUGH), drawn = out(span(age, i * .5, i * .5 + 4));
                if (gone < 1) c.beam(40 + i, BLACK, from.lerp(V.ZERO, gone).add(new V(0, .05, 0)), from.lerp(V.ZERO, Math.max(gone, drawn) * .999 + .001).add(new V(0, .05, 0)), .07);
            }
            for (int i = 0; i < Math.min(8, lines.size()); i++) {
                if (since[i] < 0) since[i] = age;
                V flat = new V(lines.get(i).x(), 0, lines.get(i).z()).unit();
                V line = flat.add(new V(0, i % 2 == 0 ? .42 : -.38, 0)).add(side(flat).mul(.3 * jitter(c.seed(), i))).unit(), at = heart.add(new V(0, .22 * jitter(c.seed(), i + 9), 0));
                double reach = 1.9 * out(span(age - since[i], -1, 2));
                if (snap < 0) needle(c, i * 4, PALE, at, line, reach, .05 + .05 * (1 - span(age - since[i], 0, 4)));
                else {
                    double thick = .13 * (1 - in(span(snap, 0, 12))), part = .55 * out(span(snap, 0, 9));
                    V away = side(flat).mul(part);
                    if (thick < .01) continue;
                    needle(c, i * 4, PALE, at.sub(away).add(line.mul(.5)), line, reach * 1.2, thick);
                    needle(c, i * 4 + 2, RED, at.add(away).sub(line.mul(.5)), line, reach * .9, thick * .8);
                }
            }
            if (snap >= 0) debris(c, 20, BLACK, 4 + lines.size(), heart, .2, .26, snap, .17 * (1 - span(snap, 6, 15)) + .004);
            if (snap == 0) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, heart, 12 + 6 * lines.size(), .45); c.point(Layer.IMPACT, Paint.of(ParticleKind.SWEEP), heart);
                c.sound(Layer.IMPACT, "entity.player.attack.sweep", .9f, .6f); c.sound(Layer.IMPACT, "block.glass.break", .35f + .08f * lines.size(), .6f);
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.illusioner.prepare_mirror", .6f, 1.3f);
        }
    }

    /** The blow meets an afterimage. */
    static final class Blur implements Effect {
        @Override public int duration() { return 13; }
        @Override public void frame(int age, Canvas c) {
            double go = out(span(age, 0, 6)), gone = in(span(age, 4, 12));
            for (int i = 0; i < 2; i++) Figure.draw(c, i * 12, new V((i * 2 - 1) * (.9 + 1.1 * go), 0, -.4 * go), new V((i * 2 - 1) * .5, 0, 1), Figure.mix(Figure.COCK, Figure.READY, go), 1 - gone, 1 + .3 * gone, 1 - go, false, true, age);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.phantom.flap", .7f, 1.9f); c.sound(Layer.BODY, "entity.illusioner.mirror_move", .5f, 1.8f); }
        }
    }

    /**
     * One cut of the ten steps: a thread from where the caster was to where they are, a hairline across the enemy,
     * and a moment later the wound opens, darker and wider the less life was left. The origin is the enemy's feet.
     */
    static final class Stroke implements Effect {
        static final int HIT = 2, OPEN = HIT + 2, FALLEN = OPEN + 14;
        private final V from, to; private final double height, width, low; private final boolean first;
        /** The combat clock says so when the enemy did not survive it. */
        boolean fatal;
        /** The wound is not drawn any more, because its owner has just arrived next to it. */
        boolean shut;
        Stroke(V from, V to, double height, double width, double low, boolean first) { this.from = from; this.to = to; this.height = Math.min(height, 5); this.width = Math.min(width, 4); this.low = low; this.first = first; }
        private double reach() { return (.5 + .42 * height) * (1 + .55 * low); }
        /** Whether the wound would hang in front of these eyes. The place is measured from the enemy's feet. */
        boolean blinds(V eyes) { return eyes.sub(new V(0, height * .55, 0)).length() < reach() + .8; }
        @Override public int duration() { return OPEN + 16; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            thread(c, age);
            V heart = new V(0, height * .55, 0), view = new V(to.x(), 0, to.z()).length() < .05 ? V.FORWARD : new V(to.x(), 0, to.z()).unit();
            double lean = (noise(c.seed(), 1) < .5 ? 1 : -1) * (.45 + .3 * noise(c.seed(), 2));
            V line = VfxMath.rotate(V.UP.cross(view), view, lean).unit(), up = VfxMath.rotate(V.UP, view, lean).unit();
            double reach = reach();
            int t = age - HIT, o = age - OPEN;
            if (t >= 0 && o < 0 && !shut) c.beam(2, PALE, heart.sub(line.mul(reach)), heart.add(line.mul(reach * (2 * out(span(t, -1, 1)) - 1))), .025);
            if (o >= 0) {
                // A shallow arc that gapes and closes from the ends; its outer edge is the blade, its inside is what is left of the enemy.
                double open = out(span(o, -1, 2)), late = in(span(o, 3, 11)), gape = shut ? 0 : (.10 + .20 * low) * open * (1 - late), radius = reach * 1.9;
                V middle = heart.sub(up.mul(radius - .12)).add(line.mul(.35 * out(span(o, 0, 10))));
                double degrees = 62 * (1 - .45 * late);
                if (gape > .008) {
                    crescent(c, 20, low > .3 ? BLACK : Figure.SLEEVE, middle, view, up, radius, degrees, 5, gape);
                    crescent(c, 25, PALE, middle, view, up, radius + gape * .42 + .02, degrees * 1.06, 5, .035 + .02 * (1 - late));
                    if (low > 1 - AssassinSeries.WEAK) crescent(c, 30, RED, middle, view, up, radius - gape * .42 - .02, degrees * .7, 3, .05 * (1 - late) + .004);
                }
                if (fatal) halves(c, o, view, line);
            }
            if (age == 0) c.soundAt(Layer.BODY, from, "entity.phantom.flap", .5f, 1.7f);
            if (age == 0 && first) c.soundAt(Layer.WARNING, from, "entity.warden.heartbeat", .9f, 1.2f);
            if (t == 0) c.soundAt(Layer.IMPACT, heart, "entity.player.attack.sweep", .7f, (float) (1.7 - .7 * low));
            if (o == 0 && fatal) { c.soundAt(Layer.IMPACT, heart, "entity.player.attack.crit", .8f, .6f); c.soundAt(Layer.IMPACT, heart, "item.trident.hit", .7f, .7f); }
        }
        private void thread(Canvas c, int age) {
            V way = to.sub(from);
            if (way.length() < 1.2 || age > 6) return;
            // It ends at the hip and a step away: the caster looks along it.
            V a = from.add(new V(0, 1.05, 0)), b = to.sub(way.unit().mul(.8)).add(new V(0, .6, 0));
            double tail = in(span(age, 2, 6)), thin = 1 - .7 * tail;
            c.beam(0, PALE, a.lerp(b, tail * .9), b, .03 * thin);
            c.beam(1, BLACK, a.lerp(b, tail * .95).sub(new V(0, .06, 0)), b.sub(new V(0, .06, 0)), (first ? .11 : .05) * thin);
            // The first step still shows how it is done.
            if (first) for (int i = 0; i < 3; i++) {
                double gone = in(span(age, 1 + i, 4 + i));
                if (gone < 1) Figure.draw(c, 40 + i * Figure.PARTS, from.lerp(to, .22 + i * .2), way, Figure.DASH, 1 - gone, 1 + .3 * gone, 1.2, true, true, age);
            }
        }
        /** A paper shape of the enemy: the upper half slides off along the cut and tips over, the legs stay a moment and fold. */
        private void halves(Canvas c, int o, V view, V line) {
            double slide = smooth(span(o, 1, 8)), gone = in(span(o, 7, 15)), fall = in(span(o, 3, 14));
            V down = line.y() < 0 ? line : line.mul(-1), waist = new V(0, height * .5, 0);
            Quat stand = Quat.look(view, V.UP), tip = Quat.axis(view, (down.cross(V.UP).dot(view) > 0 ? -1 : 1) * 1.1 * fall).mul(stand);
            double wide = Math.max(.5, width) * 1.05;
            if (gone < 1) {
                V loose = waist.add(down.mul(.75 * width * slide + .1 * slide)).add(new V(0, -.25 * height * fall, 0)), spine = tip.rotate(V.UP);
                c.model(8, Figure.SLEEVE, loose.add(spine.mul(height * .15)), new V(wide * (1 - gone), height * .28, .09), tip);
                c.model(9, Figure.SLEEVE, loose.add(spine.mul(height * .39)), new V(wide * .62 * (1 - gone), height * .19, .11), tip);
                c.model(10, RED, loose, new V(wide * (1 - gone), .04, .11), tip);
                double legs = height * .46 * (1 - .8 * fall);
                c.model(11, Figure.SLEEVE, new V(0, legs / 2, 0), new V(wide * .8 * (1 - gone), legs, .09), stand);
                c.model(12, RED, new V(0, legs, 0), new V(wide * .8 * (1 - gone), .04, .11), stand);
            }
            debris(c, 13, Figure.SLEEVE, 5, waist, .14, .2, o, .12 * (1 - span(o, 7, 14)) + .004);
            if (o == 0) burst(c, Layer.IMPACT, ParticleKind.CRIT, waist.sub(view.mul(.5)), 8, .3);
        }
    }

    /** The cuts that are left, fanned out behind the back where everybody but their owner sees them. Phase counts them; a value of 1 hides them during a leap. */
    static final class InHand extends TrackedEffect {
        InHand(Anchor anchor) { super(anchor, 600, 5); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.value > 0) return;
            for (int i = 0; i < Math.min(6, anchor.phase); i++) {
                double fan = (i - (anchor.phase - 1) / 2.0) * .42;
                V way = new V(Math.sin(fan), Math.cos(fan), -.12).unit(), root = new V(.10 * fan, .82 + .02 * Math.sin(age * .15 + i), -.36);
                double size = 1 - closing;
                c.beam(i * 3, BLACK, root, root.add(way.mul(.2 * size)), .06);
                c.beam(i * 3 + 1, PALE, root.add(way.mul(.2 * size)), root.add(way.mul(.85 * size)), .05);
                c.beam(i * 3 + 2, RED, root.add(way.mul(.18 * size)), root.add(way.mul(.23 * size)), .11);
            }
        }
    }

    /** A small dagger over the one who would die soonest. The anchor is the top of its head. */
    static final class Omen extends TrackedEffect {
        Omen(Anchor anchor) { super(anchor, 600, 4); }
        @Override public V direction() { return V.FORWARD; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = out(span(age, 0, 5)) * (1 - closing), y = .3 + .06 * Math.sin(age * .25) + .5 * (1 - out(span(age, 0, 5)));
            if (size < .03) return;
            Quat turn = Quat.axis(V.UP, age * .08);
            c.model(0, RED, new V(0, y + .24 * size, 0), new V(.09 * size, .46 * size, .03), turn);
            c.model(1, BLACK, new V(0, y + .5 * size, 0), new V(.30 * size, .06, .07), turn);
            c.model(2, BLACK, new V(0, y + .63 * size, 0), new V(.07, .22 * size, .07), turn);
        }
    }

    /** The blade goes home at the hip: one sound, one spark. */
    static final class Sheathe implements Effect {
        private static final int HOME = 7;
        @Override public int duration() { return HOME + 8; }
        @Override public void frame(int age, Canvas c) {
            double slide = in(span(age, 1, HOME)), gone = in(span(age, HOME + 2, HOME + 8));
            V mouth = new V(.40, .92, .06), way = new V(.12, .5, .85).unit();
            if (gone < 1) c.beam(0, BLACK, mouth, mouth.sub(way.mul(.75)), .09 * (1 - gone) + .004);
            if (slide < 1) c.beam(1, PALE, mouth, mouth.add(way.mul(.7 * (1 - slide))), .045);
            if (gone < 1) c.beam(2, RED, mouth.add(way.mul(.7 * (1 - slide))), mouth.add(way.mul(.7 * (1 - slide) + .06)), .12 * (1 - gone) + .004);
            if (age == HOME) { c.point(Layer.IMPACT, Paint.of(ParticleKind.ELECTRIC), mouth); c.sound(Layer.IMPACT, "item.armor.equip_netherite", .8f, 1.6f); }
        }
    }
}
