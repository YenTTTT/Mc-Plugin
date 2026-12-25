package com.customrpg.talents.series.sukuna;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.sukuna.SukunaVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * The ultimate: a room of eight thin ribs with a dim lid, and a shrine behind it whose doors open wider with every cut.
 * One last cut goes through all of it, and what is above that cut slides away.
 */
final class ShrineVfx {
    private ShrineVfx() {}
    /** Ticks until the border holds, until the first cut, of silence before the last one, from that one until everything comes apart, and until the rest has vanished. */
    static final int SHUT = 6, RISE = 26, STILL = 10, PART = 4, FALL = 34;
    /** How far behind the border the shrine stands, and the height at which the last cut goes through it. */
    static final double REAR = 2.8, SPLIT = 2.6;
    private static final Look BLACK = Look.block("polished_blackstone_bricks");

    /** What the series tells the pictures. All places are measured from the middle of the domain. */
    static final class Scene {
        V eye = new V(0, 1.62, 0);
        /** Set before the last cut, and set when everything has to vanish at once. */
        boolean over, gone;
        private int cuts, touches; private List<V> struck = List.of(); private V touched = V.ZERO;
        void cut(List<V> bodies) { cuts++; struck = bodies; }
        /** Somebody was pushed off the border here. */
        void touch(V at) { touches++; touched = at; }
    }

    /** The eight sides around the caught ones. Side 0 lies toward the shrine. */
    static final class Shell implements Effect {
        private static final int SIDES = 8, LIFE = 6, AIMED = 2, LID = 4;
        private static final double TOP = 6.2, LEAN = .66;
        private final double radius; private final int ticks; private final Scene scene; private final boolean rich;
        private final int[] flared = new int[SIDES]; private final int[] born = {-99, -99}; private final List<List<V>> struck = new ArrayList<>(List.of(List.of(), List.of()));
        private int last = -1, cuts, touches;
        /** Rich also draws the threads between the ribs and the lid, for which a demonstration has no models left. */
        Shell(double radius, int ticks, Scene scene, boolean rich) { this.radius = radius; this.ticks = ticks; this.scene = scene; this.rich = rich; Arrays.fill(flared, -99); }
        @Override public int duration() { return ticks + PART + 20; }
        @Override public double extent() { return radius + 12; }
        @Override public int modelBudget() { return 60; }
        @Override public boolean done(int age) { return scene.gone || last >= 0 && age > last + PART + 18; }
        private static double angle(double side) { return side * Math.PI * 2 / SIDES; }
        private V corner(int i) { return VfxMath.polar(radius / Math.cos(Math.PI / SIDES), angle(i + .5), 0); }
        @Override public void frame(int age, Canvas c) {
            if (scene.over && last < 0) last = age;
            if (scene.touches != touches) { touches = scene.touches; touch(c, age); }
            double t = last < 0 ? -1 : age - last - PART, still = last >= 0 ? 1 : in(span(age, ticks - STILL - 2, ticks));
            walls(c, age, t, still);
            if (rich) lid(c, age, t, still);
            if (last < 0) cuts(c, age);
            sounds(c, age);
        }
        private void touch(Canvas c, int age) {
            int best = 0; double most = -1e9;
            for (int i = 0; i < SIDES; i++) { double d = scene.touched.dot(VfxMath.polar(1, angle(i), 0)); if (d > most) { most = d; best = i; } }
            flared[best] = age;
            c.soundAt(Layer.BODY, VfxMath.polar(radius, angle(best), 1), "block.nether_bricks.hit", .8f, .7f);
        }
        private void walls(Canvas c, int age, double t, double still) {
            for (int i = 0; i < SIDES; i++) {
                // Drawn from the side of the caster to the shrine, both ways at once.
                double far = Math.abs(i - 4), drawn = out(span(age, far * 1.1 - 1, far * 1.1 + 3));
                V a = corner(i + SIDES - 1), b = corner(i);
                if (i <= SIDES / 2) { V swap = a; a = b; b = swap; }
                double flare = Math.max(1 - span(age - flared[i], 0, 7), Math.max(1 - span(age, far + 3, far + 9), still));
                double leave = t < 0 ? 0 : in(span(t, 4, 17));
                if (drawn > .02 && leave < .98 && (rich || last < 0)) c.beam(i, flare > .35 ? WHITE : SLIT, a.lerp(b, leave).add(new V(0, .03, 0)), a.lerp(b, Math.max(leave, drawn)).add(new V(0, .03, 0)), .09 + .05 * flare);
                rib(c, i, age, t, still);
            }
        }
        /** The foot stands until the end; what is above the last cut slides off with everything else. */
        private void rib(Canvas c, int i, int age, double t, double still) {
            double from = Math.abs(i + .5 - SIDES / 2.0), grown = pop(span(age, 3 + from * 1.6, 11 + from * 1.6));
            if (age < 3 + from * 1.6) return;
            V foot = corner(i), top = foot.mul(LEAN).add(new V(0, TOP, 0)), head = foot.lerp(top, grown);
            double flare = Math.max(1 - span(age - flared[i], 0, 7), 1 - span(age - flared[(i + 1) % SIDES], 0, 7));
            Look look = still > .5 || flare > .4 ? WHITE : CRIMSON;
            if (t < 0) c.beam(8 + i, look, foot, head, .1 + .04 * flare);
            else if (t < 17) {
                V cut = foot.lerp(top, .3), slid = new V(-2.4 * out(span(t, 0, 12)), .3 * out(span(t, 0, 6)) - 3 * in(span(t, 4, 17)), 0);
                double left = 1 - in(span(t, 7, 17));
                c.beam(8 + i, CRIMSON, cut.add(slid), cut.lerp(top, left).add(slid), .1 * left + .01);
                if (rich) c.beam(40 + i, CRIMSON, foot, foot.lerp(cut, left), .1);
            }
            if (!rich || t >= 0) return;
            // One straight thread from this rib to the next, so that the gap between them reads as shut.
            V next = corner((i + 1) % SIDES), low = foot.lerp(foot.mul(LEAN).add(new V(0, TOP, 0)), i % 2 == 0 ? .16 : .8), high = next.lerp(next.mul(LEAN).add(new V(0, TOP, 0)), i % 2 == 0 ? .8 : .16);
            double run = out(span(age, 13 + from * 1.6, 18 + from * 1.6));
            if (run > .02 && away(low, high) > 1.6) c.beam(16 + i, flare > .4 || still > .5 ? WHITE : RED, low, low.lerp(high, run), .04 + .03 * flare);
            // The rim that the lid lies on.
            double shut = out(span(age, 11 + from * 1.6, 15 + from * 1.6));
            V end = next.mul(LEAN).add(new V(0, TOP, 0));
            if (shut > .02) c.beam(48 + i, look, end, end.lerp(top, shut), .11);
        }
        /** Four sheets make a dim octagon that is seen only from below. */
        private void lid(Canvas c, int age, double t, double still) {
            double shut = out(span(age, 14, 24)), left = t < 0 ? 1 : 1 - in(span(t, 0, 12)), wide = radius * LEAN * 2 * shut * (t < 0 ? 1 : .6 + .4 * left);
            if (wide < .3 || left < .03) return;
            V slid = t < 0 ? V.ZERO : new V(-3.2 * out(span(t, 0, 12)), 0, 0);
            int alpha = (int) ((0x38 + 0x14 * still) * left);
            for (int i = 0; i < LID; i++) {
                double a = i * Math.PI / LID;
                c.model(24 + i, Look.sheet(alpha << 24 | (i % 2 == 0 ? 0x12060A : 0x2A0810)), new V(0, TOP - .02 * i, 0).add(slid), new V(wide, wide * Math.tan(Math.PI / SIDES), 1), Quat.look(new V(0, -1, 0), VfxMath.polar(1, a, 0)));
            }
        }
        /** Every cut goes through each body it is meant for, and one more runs through the empty room. */
        private void cuts(Canvas c, int age) {
            if (scene.cuts != cuts) {
                cuts = scene.cuts; born[cuts % 2] = age; struck.set(cuts % 2, scene.struck);
                // Three times seven: the first of every seven is the heavy one.
                boolean heavy = cuts % 7 == 1;
                c.sound(Layer.BODY, heavy ? "entity.player.attack.sweep" : "item.shears.snip", heavy ? .7f : .4f, heavy ? .7f : 1f + .1f * (cuts % 7));
                if (heavy) c.sound(Layer.BODY, "item.axe.strip", .6f, .7f);
            }
            for (int k = 0; k < 2; k++) {
                int t = age - born[k];
                if (t < 0 || t >= LIFE) continue;
                int number = cuts % 2 == k ? cuts : cuts - 1, base = 28 + k * (2 * AIMED + 2);
                long seed = c.seed() + number * 31L;
                List<V> bodies = struck.get(k);
                for (int i = 0; i < Math.min(AIMED, bodies.size()); i++) {
                    V body = bodies.get((i + number * AIMED) % bodies.size()), to = scene.eye.sub(body), flat = new V(to.x(), 0, to.z()), face = flat.length() < .3 ? BACK : flat.unit();
                    V way = VfxMath.rotate(V.UP.cross(face), face, (number % 2 == 0 ? .5 : 2.5) + .7 * jitter(seed, i));
                    flash(c, base + i * 2, body.add(face.mul(.5)).add(new V(0, .5 * jitter(seed, i + 9), 0)), way, face, 4.2, .035, t, LIFE);
                }
                double a = noise(seed, 20) * Math.PI * 2, b = a + Math.PI * (.6 + .6 * noise(seed, 21));
                V from = VfxMath.polar(radius * .95, a, .4 + 3 * noise(seed, 22)), to = VfxMath.polar(radius * .95, b, .4 + 3 * noise(seed, 23));
                if (away(from, to) > 2) flash(c, base + 2 * AIMED, from.lerp(to, .5), to.sub(from).unit(), V.UP, to.sub(from).length(), .02, t, LIFE);
            }
        }
        /** How close a line comes to the eyes of the caster. */
        private double away(V a, V b) { V way = b.sub(a); return scene.eye.sub(a.lerp(b, Math.clamp(scene.eye.sub(a).dot(way) / way.dot(way), 0, 1))).length(); }
        private void sounds(Canvas c, int age) {
            if (age == 0) { c.sound(Layer.WARNING, "block.respawn_anchor.deplete", .8f, .5f); c.sound(Layer.WARNING, "item.axe.strip", 1f, .55f); }
            if (age == SHUT) { c.sound(Layer.IMPACT, "block.iron_door.close", 1f, .5f); c.sound(Layer.IMPACT, "block.nether_bricks.place", 1f, .5f); }
        }
    }

    /** A cupboard as large as a house: nether brick under a steep roof, knives on the lintel, two cleavers over the gable, and a white slit between its doors. */
    static final class Shrine implements Effect {
        private static final double[] KNIFE = {1.15, .75, 1.35, .9};
        private final double radius, lift; private final int ticks; private final Scene scene;
        private int last = -1, cuts, cutAt = -99;
        private Canvas c; private int slot; private double age;
        /** Lift is the height of the ground it stands on, seen from the middle of the domain. */
        Shrine(double radius, double lift, int ticks, Scene scene) { this.radius = radius; this.lift = lift; this.ticks = ticks; this.scene = scene; }
        @Override public int duration() { return ticks + PART + FALL; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 36; }
        @Override public boolean done(int now) { return scene.gone || last >= 0 && now > last + PART + FALL; }
        @Override public void frame(int now, Canvas canvas) {
            if (scene.over && last < 0) last = now;
            if (scene.cuts != cuts) { cuts = scene.cuts; cutAt = now; }
            c = canvas.child(0, new V(0, lift, radius + REAR), BACK); slot = 0; age = now;
            boolean whole = last < 0 || now < last + PART;
            double hush = last >= 0 ? 1 : smooth(span(now, ticks - STILL, ticks - 1)), door = 1.75 * smooth(Math.min(1, cuts / 18.0)) * (1 - .9 * hush);
            // From the ground.
            rise(0, BRICK, new V(0, .25, 0), new V(7.6, .5, 4.6), Quat.IDENTITY);
            rise(3, CRIMSON, new V(0, .72, 0), new V(6.4, .45, 3.8), Quat.IDENTITY);
            for (int s = -1; s <= 1; s += 2) rise(6, CRIMSON, new V(s * 2.35, 2.75, 1.25), new V(.55, 3.6, .55), Quat.IDENTITY);
            rise(9, SLIT, new V(0, 2.65, -.45), new V(4.1, 3.4, 2.4), Quat.IDENTITY);
            for (int s = -1; s <= 1; s += 2) {
                V hinge = new V(s * 1.62, 2.55, .82), leaf = VfxMath.rotate(new V(-s * .76, 0, 0), V.UP, s * door);
                rise(10, WOOD, hinge.add(leaf), new V(1.5, 3.15, .12), Quat.axis(V.UP, s * door));
            }
            double glow = now < RISE - 4 ? 0 : .05 + .01 * Math.min(cuts, 21) + .08 * Math.max(0, 1 - (now - cutAt) / 3.0) + .2 * in(hush);
            piece(whole && glow > 0, WHITE, new V(0, 2.55, .78), new V(glow + .004, 2.7, .05), Quat.IDENTITY);
            // From above.
            drop(13, BLACK, new V(0, 4.85, 1.25), new V(6.6, .55, .7), Quat.IDENTITY);
            for (int i = 0; i < KNIFE.length; i++) {
                double hang = pop(span(now, 18 + i, 23 + i)), swing = .1 * Math.sin(now * .15 + i * 1.7) + .35 * Math.max(0, 1 - (now - cutAt) / 6.0) * Math.sin(now * 1.3 + i);
                V way = new V(Math.sin(swing), -Math.cos(swing), 0);
                piece(now > 18 + i, i % 2 == 0 ? WHITE : STEEL, new V((i - 1.5) * .82, 4.55, 1.45).add(way.mul(KNIFE[i] * hang / 2)), new V(.3, KNIFE[i] * hang, .05), Quat.axis(V.FORWARD, swing));
            }
            for (int s = -1; s <= 1; s += 2) {
                slope(16, s, new V(0, 9.1, 0), new V(s * 2.35, 6.35, 0), 4.8, .32);
                slope(18, s, new V(s * 2.2, 6.45, 0), new V(s * 4.5, 5.25, 0), 5.3, .28);
            }
            // One square on its corner fills the steep gable, a board the space below it.
            drop(17, SLIT, new V(0, 6.65, 1.34), new V(3.2, 3.2, .3), Quat.axis(V.FORWARD, Math.PI / 4));
            drop(17, SLIT, new V(0, 5.75, 1.32), new V(5.7, 1, .3), Quat.IDENTITY);
            // Two cleavers cross over the gable.
            for (int s = -1; s <= 1; s += 2) {
                double swing = 1 - out(span(now, 21, 26)), lean = s * (.62 + 1.5 * swing);
                V axis = new V(Math.sin(lean), Math.cos(lean), 0), at = new V(0, 8.7, 2.5 + s * .07).add(axis.mul(.75));
                piece(now >= 21, STEEL, at, new V(.62, 3.6, .09), Quat.axis(V.FORWARD, -lean));
                piece(now >= 21, WHITE, at.add(new V(Math.cos(lean), -Math.sin(lean), 0).mul(s * .34)), new V(.07, 3.5, .1), Quat.axis(V.FORWARD, -lean));
            }
            if (last >= 0 && now == last + PART + 20) for (int i = 0; i < 16; i++) canvas.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, i * .39, .3), .12 + .1 * noise(c.seed(), i)), new V(-5 + 4 * jitter(c.seed(), i), lift + .2, radius + 1 + 2 * noise(c.seed(), i + 20)));
            sounds(now, canvas);
        }
        private void sounds(int now, Canvas canvas) {
            V at = new V(0, lift + 2, radius + REAR);
            if (now == 19) { canvas.soundAt(Layer.IMPACT, at, "block.anvil.land", .5f, .5f); canvas.soundAt(Layer.IMPACT, at, "block.nether_bricks.break", 1f, .5f); }
            if (now == RISE - 2) { canvas.soundAt(Layer.IMPACT, at, "item.trident.hit", .8f, .6f); canvas.soundAt(Layer.IMPACT, at, "block.bell.use", 1f, .5f); }
            if (now == ticks - STILL && last < 0) canvas.soundAt(Layer.BODY, at, "block.bell.resonate", .8f, .5f);
            if (last >= 0 && now == last + PART + 18) { canvas.soundAt(Layer.BODY, at, "block.nether_bricks.break", 1f, .5f); canvas.soundAt(Layer.BODY, at, "block.nether_bricks.fall", 1f, .5f); }
        }
        /** A part that pushes up out of the ground. */
        private void rise(double from, Look look, V at, V scale, Quat turn) {
            double up = pop(span(age, from, from + 7));
            piece(age >= from, look, new V(at.x(), at.y() - (scale.y() + at.y() * .5) * (1 - up), at.z()), scale, turn);
        }
        /** A part that comes down from above and slams into its place. */
        private void drop(double from, Look look, V at, V scale, Quat turn) { piece(age >= from, look, at.add(new V(0, 6 * (1 - in(span(age, from, from + 5))), 0)), scale, turn); }
        /** Half a roof from its ridge to its edge; the upper halves have a red board along the front. */
        private void slope(double from, int side, V ridge, V edge, double deep, double thick) {
            V way = edge.sub(ridge), middle = ridge.lerp(edge, .5);
            Quat turn = Quat.axis(V.FORWARD, Math.atan2(way.y(), way.x()));
            drop(from, BRICK, middle, new V(way.length() * 1.04, thick, deep), turn);
            if (ridge.x() == 0) drop(from, CRIMSON, middle.add(new V(0, -.02, deep / 2 + .06)), new V(way.length() * 1.04, thick * 1.35, .16), turn);
        }
        /** Two slots, the second for what stays below the cut. Everything above it slides off sideways and topples, everything below sinks. */
        private void piece(boolean there, Look look, V at, V scale, Quat turn) {
            int own = slot; slot += 2;
            if (!there) return;
            double t = last < 0 ? -1 : age - last - PART;
            if (t < 0) { c.model(own, look, at, scale, turn); return; }
            double gone = in(span(t, FALL - 12, FALL));
            if (gone >= 1) return;
            V size = scale.mul(1 - gone);
            boolean upright = scale.y() > 2 && Math.abs(at.y() - SPLIT) < scale.y() / 2;
            if (upright) {
                double foot = at.y() - scale.y() / 2, head = at.y() + scale.y() / 2;
                c.model(own + 1, look, new V(at.x(), (foot + SPLIT) / 2 - sunk(t), at.z()), new V(size.x(), SPLIT - foot, size.z()), turn);
                topple(own, look, new V(at.x(), (head + SPLIT) / 2, at.z()), new V(size.x(), head - SPLIT, size.z()), turn, t);
            } else if (at.y() > SPLIT) topple(own, look, at, size, turn, t);
            else c.model(own, look, at.sub(new V(0, sunk(t), 0)), size, turn);
        }
        private static double sunk(double t) { return 3.2 * in(span(t, 10, FALL)); }
        private void topple(int own, Look look, V at, V scale, Quat turn, double t) {
            double slide = 2.1 * out(span(t, 0, 12)), tip = 1.15 * in(span(t, 6, 26)), loose = in(span(t, 12, FALL));
            V pivot = new V(2.4, SPLIT, 0), arm = VfxMath.rotate(at.sub(pivot), V.FORWARD, -tip);
            V to = pivot.add(arm).add(new V(slide + loose * 1.2 * jitter(11, own), -4.2 * in(span(t, 8, FALL)), loose * 1.4 * jitter(12, own)));
            c.model(own, look, to, scale, Quat.axis(V.FORWARD, -tip).mul(turn));
        }
    }

    /**
     * One cut through everything inside the border. It rises from the ground before the caster, through every chest, to
     * the pillars of the shrine. For a moment nothing happens; then what is above it slides away.
     */
    static final class Verdict implements Effect {
        private static final double WAIST = 1;
        private final double radius, rise;
        Verdict(double radius, double lift) { this.radius = radius; rise = (SPLIT + lift - WAIST) / (radius + REAR); }
        @Override public int duration() { return 34; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 12; }
        @Override public void frame(int age, Canvas c) {
            double t = age - PART, life = 1 - in(span(t, 0, 10)), slide = out(span(t, 0, 12)), wide = Math.min(24, 2 * radius + 8);
            V deep = new V(0, rise, 1), slid = new V(-2.1 * slide, .35 * slide, 0);
            if (life > 0) {
                // The plane is a flash and gone; what hangs in the air are its edges.
                double z = (REAR - .5) / 2, flash = Math.pow(.62, age);
                veil(c, 0, Look.panel((int) ((0x78 * flash + 0x16) * life) << 24 | 0xFFFFFF), at(z).add(slid), LEFT, deep.unit(), wide * .94, 2 * radius + 2);
                veil(c, 1, Look.panel((int) ((0x60 * flash + 0x20) * life) << 24 | 0xFF3347), at(z).sub(new V(0, .03 + .25 * slide, 0)), LEFT, deep.unit(), wide * .9, 2 * radius + 2);
                // Through the shrine, through the middle, and close by.
                double[] place = {radius + REAR - 2.2, radius * .45, -radius * .05, -radius * .5}, thick = {.17, .1, .08, .06};
                for (int i = 0; i < place.length; i++)
                    stroke(c, 2 + i * 2, at(place[i]).add(slid.mul(i % 2 == 0 ? 1 : -.5)), LEFT.mul(i % 2 == 0 ? 1 : -1), new V(0, .4, -1), wide * (1 - .1 * i) * (1 - in(span(t, 1, 10))), thick[i] * (age < 2 ? 1.6 : 1) * life);
            }
            // Where it left the ground.
            double z = -WAIST / rise, half = Math.sqrt(Math.max(1, radius * radius - z * z)) + 1.2, groove = half * (1 - in(span(age, 20, 34)));
            c.beam(10, SLIT, new V(-groove, .012, z), new V(groove, .012, z), .13);
            c.beam(11, age < 8 ? WHITE : RED, new V(-groove, .03, z), new V(groove, .03, z), .05 * (1 - .7 * span(age, 8, 30)));
            if (age == 0) { c.sound(Layer.IMPACT, "item.trident.hit", 1f, 1.9f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1f, .5f); c.sound(Layer.IMPACT, "block.glass.break", .5f, 2f); }
            if (t == 0) {
                c.shake(16);
                c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1f, .7f); c.sound(Layer.IMPACT, "item.trident.thunder", .6f, 1.2f); c.sound(Layer.IMPACT, "block.bell.use", 1f, .5f);
            }
        }
        private V at(double z) { return new V(0, WAIST + rise * z, z); }
    }
}
