package com.customrpg.talents.series.blood;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Blood is a liquid that can turn hard: red glass around a dense core, beads that stretch in flight, sharp crystals on impact. */
final class BloodVfx {
    private BloodVfx() {}
    static final Look GLASS = Look.block("red_stained_glass"), RED = Look.block("red_concrete"), STONE = Look.block("redstone_block"),
            DEEP = Look.block("nether_wart_block"), HOT = Look.block("quartz_block");
    private static final int MIST = 0xB3101C, BRIGHT = 0xFF3B45;
    private static final V LEFT = new V(1, 0, 0);

    // ---- the common language: beads, streams, crowns

    static VfxMath.Frame seat(Anchor anchor) { return VfxMath.Frame.facing(anchor.at(), anchor.direction() == null ? V.FORWARD : anchor.direction(), 0); }
    static V up(double y) { return new V(0, y, 0); }
    /** 1 slot. A drop stretched along its flight. */
    static void bead(Canvas c, int slot, Look look, V at, V way, double size, double stretch) {
        if (size < .012) return;
        c.model(slot, look, at, new V(size, size, size * stretch), Quat.look(way.length() < 1e-6 ? V.UP : way).mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }
    /** 3 slots. A living ball of blood: wobbling skin, dense core, one wet highlight. */
    static void ball(Canvas c, int slot, V at, double size, double age) {
        if (size < .02) return;
        double w = .1 * Math.sin(age * .9);
        c.model(slot, GLASS, at, new V(size * (1 + w), size * (1 - w), size * (1 + w * .5)), Quat.axis(new V(.3, 1, .2), age * .13));
        c.model(slot + 1, RED, at, new V(size * (.74 - w), size * (.74 + w), size * .74), Quat.axis(new V(1, .4, .7), -age * .17 + .7));
        c.model(slot + 2, HOT, at.add(new V(size * .24, size * .4, -size * .24)), new V(size * .2, size * .1, size * .2), Quat.axis(V.UP, .6));
    }
    /** One slot per petal. The crown a drop throws up: it opens, hangs and falls back. t runs from 0 to 1. */
    static void crown(Canvas c, int slot, int petals, V at, V normal, double radius, double height, double t, double width) {
        if (t <= 0 || t >= 1) return;
        double open = out(t), tall = height * swell(Math.pow(t, .7));
        for (int i = 0; i < petals; i++) {
            double a = Math.PI * 2 * i / petals + .25 * jitter(c.seed(), i);
            V foot = around(at, normal, radius * (.35 + .65 * open), a), lean = foot.sub(at).unit().mul(.35 + .9 * t).add(normal.unit());
            column(c, slot + i, i % 3 == 0 ? GLASS : i % 3 == 1 ? RED : DEEP, foot, lean, tall * (.65 + .5 * noise(c.seed(), i + 30)) + .02, width * (1 - .6 * t), a);
        }
    }
    /** One slot per part. A ribbon of blood on a curve, thickest a little behind its head and thin at the tail. */
    static void ribbon(Canvas c, int slot, java.util.function.DoubleFunction<V> curve, double tail, double head, int parts, double width, double age) {
        if (head - tail < .01) return;
        V before = curve.apply(tail);
        for (int i = 1; i <= parts; i++) {
            V at = curve.apply(tail + (head - tail) * i / parts);
            double w = width * (.3 + .7 * Math.pow((i - .5) / parts, .7)) * (1 + .18 * Math.sin(i * 2.1 - age * 1.3));
            V step = at.sub(before);
            if (w > .01 && step.length() > 1e-4) c.beam(slot + i - 1, i == parts - 1 || i == 1 ? GLASS : RED, before.sub(step.unit().mul(w * .25)), at.add(step.unit().mul(w * .25)), w);
            before = at;
        }
    }
    /** 2 slots. A flat shard with a pointed end, like a scale or a thorn. */
    private static void shard(Canvas c, int slot, Look body, Look tip, V base, V way, V face, double length, double width) {
        if (length < .03) return;
        Quat turn = orient(way, face);
        V axis = way.unit();
        c.model(slot, body, base.add(axis.mul(length * .36)), new V(width, length * .72, width * .3), turn);
        c.model(slot + 1, tip, base.add(axis.mul(length * .72)), new V(width * .7071, width * .7071, width * .26), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }
    static void mist(Canvas c, V at, int count, double spread) {
        for (int i = 0; i < count; i++) c.point(Layer.BODY, Paint.dust(i % 2 == 0 ? MIST : BRIGHT, 1f), at.add(scatter(c.seed() + count, i).mul(spread)));
    }

    /** One pool on the ground. Four slots, eight while it is the way out of a dive; the drop that makes it falls first, then it spreads out. */
    static void pool(Canvas c, MarkField.Spot spot, int age) {
        int t = spot.since;
        double lean = noise(spot.seed, 1) * 6.28;
        if (t < 4) {
            V at = VfxMath.polar(.5 * (1 - t / 4.0), lean, 1.3 * (1 - in(t / 4.0)) + .1);
            bead(c, 0, RED, at, V.UP, .2, 1.4 + t * .4); bead(c, 1, GLASS, at.add(up(.3)), V.UP, .13, 2);
            return;
        }
        double grow = pop(span(t, 4, 13)) * (.25 + .75 * smooth(spot.left)), size = (1.02 + .22 * noise(spot.seed, 2)) * grow, breathe = 1 + .035 * Math.sin(age * .16 + lean);
        Quat turn = Quat.axis(V.UP, lean);
        c.model(0, DEEP, up(.02), new V(size * 1.12 * breathe, .035, size * .86), turn);
        c.model(1, RED, up(.032), new V(size * .7, .035, size * .92 * breathe), turn.mul(Quat.axis(V.UP, .8)));
        c.model(2, DEEP, VfxMath.polar(size * .78, lean + 2.2, .016), new V(.3 * grow, .03, .24 * grow), turn);
        // A wet shine that wanders along the rim.
        double a = lean + Math.sin(age * .05 + lean) * .7;
        c.model(3, HOT, VfxMath.polar(size * .3, a, .05), new V(.2 * grow, .012, .045), Quat.axis(V.UP, a));
        if (spot.count > 1) {
            // An open door: a hot rim, and drops that climb out of it.
            for (int i = 0; i < 3; i++) {
                double u = (age * .06 + i / 3.0) % 1;
                bead(c, 4 + i, i == 1 ? GLASS : RED, VfxMath.polar(.32, lean + i * 2.1 + u, .08 + .85 * u), V.UP, .17 * swell(u), 2.2);
            }
            c.model(7, STONE, up(.012), new V(size * 1.3, .03, size * 1.3), turn.mul(Quat.axis(V.UP, age * .04)));
        }
        if (t == 4) { c.sound(Layer.DECORATION, "entity.slime.squish_small", .35f, .7f); wave(c, Layer.DECORATION, ParticleKind.CRIMSON_SPORE, up(.1), 4, .05); }
    }

    // ---- 穿血

    /** What the combat side knows about the jet, in world places. */
    static final class Stream { List<V> points = List.of(), struck = List.of(); boolean blocked; int pulse; }
    /** Blood is pressed between the hands until it is small and hard, then it leaves as a thin jet that bends with the player's turning. */
    static final class Jet extends TrackedEffect {
        static final int CHARGE = 12, HOLD = 24, PULSES = 6;
        static final double SPEED = 3;
        private final Stream stream;
        private int pulses, flash = -100;
        private List<V> hits = List.of();
        Jet(Anchor hand, Stream stream) { super(hand, CHARGE + HOLD + 8, 6); this.stream = stream; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            VfxMath.Frame f = seat(anchor);
            double squeeze = in(span(age, 7, CHARGE)), kick = age < CHARGE ? 0 : 1 - span(age, CHARGE, CHARGE + 5);
            double size = (.15 + .62 * out(span(age, 0, 8)) - .47 * squeeze + .2 * kick) * (1 - closing);
            ball(c, 0, V.ZERO, size * (1 + .08 * Math.sin(age * 1.7)), age);
            if (age < CHARGE) {
                // Beads are drawn from both sides and from below, never across the view.
                for (int i = 0; i < 5; i++) for (int j = 0; j < 2; j++) {
                    double q = (age / 9.0 + j * .5 + i * .13) % 1, a = Math.PI * (1 + .05 + i * .225) + q * 1.1, r = 1.25 * (1 - in(q));
                    V at = new V(Math.cos(a) * r, Math.sin(a) * r * .8, -.25 * (1 - q)), to = at.mul(-1).add(new V(-Math.sin(a), Math.cos(a), 0).mul(.5));
                    bead(c, 3 + i * 2 + j, i % 2 == 0 ? RED : GLASS, at, to, .2 * swell(q) * (1 - .5 * squeeze), 2.8);
                }
                if (age == 0) { c.sound(Layer.WARNING, "block.honey_block.slide", .8f, .6f); c.sound(Layer.WARNING, "entity.warden.heartbeat", .8f, 1.4f); }
                if (age == 6) c.sound(Layer.WARNING, "entity.warden.heartbeat", .9f, 1.8f);
                if (age == 8) c.sound(Layer.WARNING, "block.bubble_column.whirlpool_ambient", .5f, 1.8f);
                return;
            }
            int t = age - CHARGE;
            if (t < 7) {
                double wide = .25 + 1.1 * out(t / 7.0);
                ring(c, 3, t < 2 ? HOT : RED, new V(0, 0, .25), V.FORWARD, wide, 8, .12 * (1 - t / 7.0) + .01, t * .3);
            }
            if (t == 0) {
                c.sound(Layer.IMPACT, "item.trident.riptide_1", .7f, 1.5f); c.sound(Layer.IMPACT, "item.trident.throw", .9f, 1.7f);
                burst(c, Layer.IMPACT, ParticleKind.CRIMSON_SPORE, V.ZERO, 12, .2);
            }
            if (t % 6 == 3 && closing == 0) c.sound(Layer.BODY, "block.bubble_column.upwards_inside", .55f, 1.9f);
            List<V> points = stream.points.stream().map(f::local).toList();
            double thin = 1 - closing, length = 0;
            for (int i = 1; i < points.size() && i <= 7; i++) {
                V a = points.get(i - 1), b = points.get(i);
                // White-hot pressure inside, a clear skin around it, and one dark thread that winds along the outside.
                double skin = (.25 + .06 * Math.sin(i * 1.9 - age * 1.5)) * (1 - .045 * i) * thin;
                V over = b.sub(a).unit().mul(.1);
                c.beam(12 + i, GLASS, a, b.add(over), Math.max(.01, skin));
                c.beam(28 + i, i < 5 ? HOT : RED, a, b.add(over), Math.max(.008, skin * .36));
                c.beam(20 + i, RED, a.add(winding(i - 1, age, skin)), b.add(winding(i, age, skin)), Math.max(.01, skin * .42));
                length += b.sub(a).length();
            }
            for (int i = 0; i < 6 && length > 1; i++) {
                double u = (t * .16 + i / 6.0) % 1, at = u * length;
                for (int s = 1; s < points.size(); s++) {
                    V step = points.get(s).sub(points.get(s - 1));
                    if (at > step.length()) { at -= step.length(); continue; }
                    V spot = points.get(s - 1).add(step.unit().mul(at)), side = new V(Math.cos(i * 2.4 + age * .8), Math.sin(i * 2.4 + age * .8), 0).mul(.13);
                    bead(c, 37 + i, RED, spot.add(side), step, .22 * swell(u) * thin, 2.6);
                    break;
                }
            }
            if (stream.pulse != pulses) { pulses = stream.pulse; flash = age; hits = stream.struck; if (!hits.isEmpty()) c.soundAt(Layer.IMPACT, f.local(hits.getFirst()), "item.trident.hit", .45f, 1.5f); }
            double q = (age - flash + 1) / 5.0;
            V back = new V(0, 0, -1);
            for (int i = 0; i < hits.size() && q < 1; i++) crown(c, 43 + i * 5, 5, f.local(hits.get(i)), back, .55, .7, q, .15);
            if (stream.blocked && points.size() > 1) {
                V end = points.getLast(), from = points.get(points.size() - 2).sub(end);
                crown(c, 53, 6, end, from, .6, .8, ((age % 5) + 1) / 6.0, .16 * thin);
                c.point(Layer.OUTLINE, Paint.dust(BRIGHT, 1f), end);
            } else if (points.size() > 1) bead(c, 53, RED, points.getLast(), points.getLast().sub(points.get(points.size() - 2)), .16 * thin, 3);
        }
    }

    private static V winding(int i, int age, double skin) { double a = i * 2.2 - age * 1.1; return new V(Math.cos(a), Math.sin(a), 0).mul(skin * .55); }

    // ---- 血星

    /** Balls of blood waiting around the caster. The anchor's value is how many are left. */
    static final class Orbit extends TrackedEffect {
        private final int total;
        Orbit(Anchor anchor, int total, int ticks) { super(anchor, ticks + 5, 4); this.total = total; }
        static V place(int index, int total, int age) { return VfxMath.polar(1.35, index * Math.PI * 2 / total + age * .05, .92 + .1 * Math.sin(age * .11 + index * 1.9)); }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < Math.round(anchor.value); i++) {
                // Each one is wrung out of the ground and snaps into a ball.
                double born = span(age, i * 2, i * 2 + 9);
                if (born <= 0) continue;
                V at = place(i, total, age);
                if (born < 1) {
                    V low = new V(at.x(), 0, at.z());
                    bead(c, 30 + i, RED, low.lerp(at, out(born) * .5), V.UP, .16 * (1 - born) + .02, 1 + 5 * swell(born));
                    if (Math.abs(age - i * 2 - 8) < 1) c.soundAt(Layer.BODY, at, "block.bubble_column.bubble_pop", .6f, .7f + i * .12f);
                }
                ball(c, i * 3, low(at, born), .36 * pop(born) * (1 - closing), age + i * 7);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.honey_block.place", .8f, .7f); c.sound(Layer.IMPACT, "entity.warden.heartbeat", .6f, 1.5f); }
            if (age % 40 == 20) c.sound(Layer.DECORATION, "block.bubble_column.upwards_ambient", .25f, 1.4f);
        }
        private static V low(V at, double born) { return new V(at.x(), at.y() * (.15 + .85 * out(born)), at.z()); }
    }
    /** Balls in flight, drawn out into teardrops; each bursts into a small crown where it ends. */
    static final class Volley implements Effect {
        private final List<Anchor> shots; private final int[] ended;
        private final V look;
        Volley(List<Anchor> shots, V look) { this.shots = List.copyOf(shots); this.look = look; ended = new int[shots.size()]; }
        @Override public int duration() { return 46; }
        @Override public double extent() { return 32; }
        @Override public boolean done(int age) { for (int end : ended) if (end == 0 || age - end < 9) return false; return true; }
        @Override public void frame(int age, Canvas c) {
            // All shots are seen from where the first one started.
            VfxMath.Frame f = VfxMath.Frame.facing(shots.getFirst().start(), look, 0);
            for (int i = 0; i < shots.size(); i++) {
                Anchor shot = shots.get(i);
                V at = f.local(shot.at()), way = f.local(f.origin().add(shot.direction()));
                if (shot.ended() && ended[i] == 0) {
                    ended[i] = Math.max(1, age);
                    c.soundAt(Layer.IMPACT, at, "entity.slime.squish", .6f, 1.2f); c.soundAt(Layer.IMPACT, at, "block.amethyst_cluster.break", .4f, 1.3f);
                    mist(c, at, 5, .3);
                }
                if (ended[i] > 0) { crown(c, i * 10, 7, at, way.mul(-1).add(up(.3)), .8, 1.05, (age - ended[i] + 1) / 8.0, .24); continue; }
                double pull = out(span(age, 0, 5));
                bead(c, i * 10 + 7, RED, at, way, .27, 1.2 + pull);
                bead(c, i * 10 + 8, GLASS, at.sub(way.unit().mul(.12 * pull)), way, .37, 1 + pull * .9);
                bead(c, i * 10 + 9, RED, at.sub(way.unit().mul(.75 * pull)), way, .12, 1 + 7 * pull);
                if (age % 2 == 0) c.point(Layer.OUTLINE, Paint.dust(MIST, .9f), at.sub(way.unit().mul(.9)));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.slime.attack", .7f, 1.5f); c.sound(Layer.IMPACT, "item.trident.throw", .5f, 1.8f); }
        }
    }

    // ---- 血縛

    /** Threads leap out of the pools, wind around the body, stay taut and finally cut in with a ring of crystals. */
    static final class Threads extends TrackedEffect {
        static final int SHOOT = 6;
        private static final int PARTS = 5;
        private final List<V> roots; private final int hold; private final double wide, tall; private final boolean main, bare;
        /** @param bare no pool helps: the thread runs out of the caster's sleeve, flat and low, so that it stays out of their own sight */
        Threads(Anchor target, List<V> roots, int hold, double width, double height, boolean main, boolean bare) { super(target, SHOOT + hold + 16, 4); this.roots = List.copyOf(roots); this.hold = hold; wide = width; tall = height; this.main = main; this.bare = bare; }
        @Override public double extent() { return 24; }
        @Override public int modelBudget() { return main ? 60 : 26; }
        @Override protected void draw(int age, double closing, Canvas c) {
            VfxMath.Frame f = seat(anchor);
            double reach = out(span(age, 0, SHOOT)), taut = smooth(span(age, SHOOT - 2, SHOOT + 4)), gone = out(span(age, SHOOT + hold, SHOOT + hold + 4));
            int snap = age - SHOOT - hold;
            V heart = up(tall * .5);
            for (int r = 0; r < roots.size() && gone < 1; r++) {
                V from = f.local(roots.get(r)).add(up(.06)), side = heart.sub(from).cross(V.UP).unit(), to = heart.add(up(tall * (.16 * (r % 3) - .12))).sub(heart.sub(from).unit().mul(wide * .4));
                // Slack and high while it flies, straight as a wire once it holds.
                double arch = bare ? -.15 : 1;
                V a = from.lerp(to, .3).add(up(2.4 * arch * (1 - taut))).add(side.mul((r % 2 == 0 ? 1.1 : -1.1) * (1 - taut))), b = from.lerp(to, .75).add(up(1.5 * arch * (1 - taut)));
                double shake = taut * .035 * Math.sin(age * 2.3 + r);
                ribbon(c, r * 6 + 1, u -> VfxMath.bezier(from, a, b, to, u).add(side.mul(shake * Math.sin(u * 9))), gone, reach, PARTS, (.15 - .03 * taut) * (1 - closing), age);
                // The thread grows out of a thorn standing in its pool.
                V toward = to.sub(from);
                if (!bare) column(c, r * 6, RED, from.sub(up(.1)), toward.unit().add(up(.5)), .6 * pop(span(age, 0, 4)) * (1 - gone), .2, age * .05);
            }
            double wind = out(span(age, SHOOT - 2, SHOOT + 5)), cut = snap >= 0 ? .45 * out(span(snap, 0, 2)) : 0;
            for (int n = 0; n < (main ? 2 : 1); n++) {
                if (wind <= 0 || snap >= 4) break;
                double y = tall * (main ? .34 + .3 * n : .5), reachOut = (wide * .5 + .34 + 1.1 * (1 - wind) + .03 * Math.sin(age * 1.9 + n)) * (1 - cut);
                ring(c, 26 + n * 8, n == 0 ? RED : GLASS, up(y), new V(.22 * (n * 2 - 1), 1, .12), reachOut, 7, (n == 0 ? .1 : .13) * wind * (1 - closing), (n * 2 - 1) * (age * .04 + 3 * (1 - wind)));
            }
            if (snap >= 1) for (int i = 0; i < (main ? 9 : 5); i++) {
                double n = noise(c.seed(), i), grow = pop(span(snap, 1, 4)) * (1 - in(span(snap, 6, 13))), a = i * 2.4 + n;
                V way = VfxMath.polar(1, a, -.3 + 1.1 * n), base = up(tall * (.2 + .6 * noise(c.seed(), i + 9))).add(VfxMath.polar(wide * .3, a, 0));
                column(c, 44 + i, i % 2 == 0 ? RED : GLASS, base, way, (main ? 1.5 : 1) * (.6 + .6 * n) * grow, .17 * grow, a);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.honey_block.slide", .7f, 1.6f); c.sound(Layer.IMPACT, "item.trident.throw", .5f, 1.4f); }
            if (age == SHOOT) { c.sound(Layer.IMPACT, "entity.slime.attack", .7f, .7f); circle(c, Layer.IMPACT, Paint.dust(BRIGHT, 1f), heart, V.UP, wide + .3, 12, 0); }
            if (snap < 0 && age > SHOOT && (age - SHOOT) % 12 == 0) c.sound(Layer.BODY, "entity.warden.heartbeat", .5f, 1.6f);
            if (snap == 1) { c.sound(Layer.IMPACT, "block.amethyst_cluster.break", .9f, .8f); c.sound(Layer.IMPACT, "item.trident.hit", .7f, 1.2f); mist(c, heart, 10, .6); }
        }
    }

    // ---- 赤鱗

    /** Crystals on shoulders, arms and back, out of the caster's own sight. The value is how many are left, phase counts the broken ones. */
    static final class Plates extends TrackedEffect {
        private static final double[][] SEAT = {{.34, 1.38, -.12, .9, .75, -.6}, {-.34, 1.38, -.12, -.9, .75, -.6}, {.16, 1.3, -.2, .35, .75, -1}, {-.16, 1.3, -.2, -.35, .75, -1},
                {.45, 1.16, -.06, 1, .5, -.45}, {-.45, 1.16, -.06, -1, .5, -.45}, {.46, .84, -.02, 1, .2, -.4}, {-.46, .84, -.02, -1, .2, -.4}};
        private final int total; private final boolean scabs; private int seen, flare = -100;
        /** With scabs dark crusts sit at the roots of the crystals: what holds the blood back. */
        Plates(Anchor anchor, int total, int ticks, boolean scabs) { super(anchor, ticks + 6, 6); this.total = total; this.scabs = scabs; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; flare = age; }
            double hot = Math.max(0, 1 - (age - flare) / 8.0);
            for (int i = 0; i < Math.min(SEAT.length, Math.round(anchor.value)); i++) {
                double[] s = SEAT[i];
                int late = (total - 1 - i) * 2;
                double grow = pop(span(age, late, late + 7)) * (1 - closing), beat = 1 + .05 * Math.sin(age * .3 + i) + .35 * hot;
                if (grow < .05) continue;
                V base = new V(s[0], s[1], s[2]), way = new V(s[3], s[4], s[5]);
                double length = (i < 2 ? .52 : .44) * grow * beat;
                shard(c, i * 2, i % 4 < 2 ? RED : DEEP, hot > .55 ? HOT : GLASS, base, way, new V(s[3], .2, s[5]).cross(way).cross(way), length, (i < 2 ? .2 : .17) * grow);
                if (scabs && i < 6) c.model(24 + i, DEEP, base.add(way.unit().mul(.05)), new V(.27, .15, .23).mul(grow * beat), orient(way, new V(s[3], .2, s[5])));
                if (Math.abs(age - late - 1) < 1) c.soundAt(Layer.BODY, base, "block.amethyst_cluster.place", .5f, .6f + i * .05f);
            }
            // Veins along the arms that pulse with the heart.
            for (int side = -1; side <= 1; side += 2) {
                double w = (.035 + .02 * Math.max(0, Math.sin(age * .45))) * out(span(age, 2, 10)) * (1 - closing);
                if (w < .006) continue;
                V shoulder = new V(side * .42, 1.38, -.12), elbow = new V(side * .5, 1.08, -.1), wrist = new V(side * .47, .74, -.02);
                c.beam(side < 0 ? 20 : 22, RED, shoulder, elbow, w); c.beam(side < 0 ? 21 : 23, RED, elbow, wrist, w);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1f, .9f); c.sound(Layer.IMPACT, "block.amethyst_block.resonate", .5f, .6f); circle(c, Layer.IMPACT, Paint.dust(MIST, 1.2f), up(.1), V.UP, .8, 14, 0); }
            if (age % 24 == 12 && closing == 0) c.sound(Layer.DECORATION, "entity.warden.heartbeat", .3f, 1.3f);
        }
    }
    /** A broken scale driven into the enemy: sharp pieces and a short red star. */
    static final class Shatter implements Effect {
        @Override public int duration() { return 12; }
        @Override public void frame(int age, Canvas c) {
            double grow = out(span(age, 0, 3)), fade = 1 - in(span(age, 3, 11));
            for (int i = 0; i < 5; i++) {
                double a = i * 1.257 + noise(c.seed(), i) * .7;
                column(c, i, i % 2 == 0 ? GLASS : RED, new V(0, 0, -.2), new V(Math.cos(a), Math.sin(a), -.35), (.95 + .4 * noise(c.seed(), i + 5)) * grow * fade, .13 * fade, a);
            }
            debris(c, 8, STONE, 4, V.ZERO, .13, .2, age, .13 * fade + .01);
            if (age == 0) { c.sound(Layer.IMPACT, "block.amethyst_cluster.break", .8f, 1.1f); c.sound(Layer.IMPACT, "entity.slime.squish_small", .5f, .9f); mist(c, V.ZERO, 5, .3); }
        }
    }

    // ---- 血刃

    /** A spinning saw of blood. It leans into its curve; the value counts pools it is bringing home, phase counts cuts. */
    static final class Saw extends TrackedEffect {
        static final int OUT = 12;
        private int cuts, flash = -100;
        /** Widest near the hand and narrow near the turning point, where the target stands. Out on one side, back on the other. */
        static double bow(double t, boolean back) { return 2.6 * Math.sin(Math.PI * t) * (back ? -t : 1 - t); }
        /** It stands in the air and gnaws. */
        boolean hung; private double hang, turn;
        Saw(Anchor anchor) { super(anchor, 112, 6); }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != cuts) { cuts = anchor.phase; flash = age; c.sound(Layer.IMPACT, "item.trident.hit", .6f, 1.7f); c.sound(Layer.IMPACT, "entity.slime.squish_small", .5f, 1.3f); mist(c, V.ZERO, 6, .5); }
            hang += ((hung ? 1 : 0) - hang) * .3; turn += .85 + .5 * hang;
            double size = (.35 + .65 * pop(span(age, 0, 5))) * (1 + .3 * hang) * (1 - closing), bite = Math.max(0, 1 - (age - flash) / 5.0);
            Quat lean = Quat.axis(V.FORWARD, .38 * (1 - hang)), spin = lean.mul(Quat.axis(V.UP, turn));
            if (size > .05) {
                c.model(0, RED, V.ZERO, new V(1.3 * size, .08, 1.3 * size), spin);
                c.model(1, RED, V.ZERO, new V(1.3 * size, .09, 1.3 * size), spin.mul(Quat.axis(V.UP, Math.PI / 4)));
                c.model(2, DEEP, V.ZERO, new V(.62 * size, .13, .62 * size), spin.mul(Quat.axis(V.UP, .4)));
                for (int i = 0; i < 2; i++) { Quat turn = spin.mul(Quat.axis(V.UP, i * Math.PI)); c.model(10 + i, HOT, turn.rotate(new V(0, 0, .5).mul(size)), new V(.5 * size, .12, .06), turn); }
                // Hooked teeth, all swept the same way: this is what makes it a saw.
                for (int i = 0; i < 7; i++) {
                    Quat turn = spin.mul(Quat.axis(V.UP, i * Math.PI * 2 / 7));
                    c.model(3 + i, bite > .6 ? HOT : i % 2 == 0 ? GLASS : RED, turn.rotate(new V(.16, 0, .84).mul(size)), new V(.27, .06, .62).mul(size * (1 + .2 * bite)), turn.mul(Quat.axis(V.UP, .8)));
                }
            }
            // A wet ribbon drawn behind it.
            if (age > 2 && hang < .5) for (int i = 0; i < 3; i++) bead(c, 12 + i, i == 1 ? GLASS : RED, new V((i - 1) * .55, (i - 1) * .22, -1.3 - .25 * Math.sin(age + i * 2)), V.FORWARD, .11 * size, 8 - i % 2 * 3);
            // Hanging, it throws blood off its teeth and drips straight down.
            if (hang >= .5) for (int i = 0; i < 6; i++) {
                double u = (age * .13 + i / 6.0) % 1, a = turn * .4 + i * 1.05;
                bead(c, 21 + i, i % 2 == 0 ? RED : GLASS, VfxMath.polar(size * (.9 + 1.1 * u), a - .5 * u, .1 * swell(u) - .35 * u * u), VfxMath.polar(1, a - 1.1, -.2), .34 * (1 - u) * hang, 3);
                if (i < 2) bead(c, 27 + i, RED, new V(.2 * i - .1, -.15 - .9 * in((age * .09 + i * .5) % 1), .1 * i), V.UP, .11, 2.4);
            }
            if (hung && age % 6 == 0) c.sound(Layer.BODY, "block.grindstone.use", .25f, 1.9f);
            for (int i = 0; i < Math.min(5, anchor.value); i++) bead(c, 16 + i, i % 2 == 0 ? RED : GLASS, new V(Math.sin(age * .5 + i * 2) * .5, Math.cos(age * .6 + i) * .3, -1.5 - i * .42), V.FORWARD, .3 * size, 1.7);
            c.point(Layer.OUTLINE, Paint.dust(MIST, 1f), new V(0, 0, -1.2));
            if (age == 0) { c.sound(Layer.IMPACT, "item.trident.throw", .8f, 1.2f); c.sound(Layer.IMPACT, "entity.slime.jump_small", .6f, .8f); }
            else if (age % 5 == 0 && closing == 0) c.sound(Layer.BODY, "entity.player.attack.sweep", .25f, 1.8f);
            if (closing > 0 && closing < .2) { c.sound(Layer.IMPACT, "item.trident.return", .7f, 1.4f); if (anchor.value > 0) c.sound(Layer.IMPACT, "entity.generic.drink", .5f, .8f); }
        }
    }

    // ---- 血回收, and every pool that is drunk

    /** Pools rear up, tear loose and stream through the air into a body. */
    static final class Homeward extends TrackedEffect {
        static final int FLY = 13;
        private static final int PARTS = 5;
        private final List<V> from; private final boolean small;
        Homeward(Anchor body, List<V> from, boolean small) { super(body, from.size() - 1 + FLY + 14, 4); this.from = List.copyOf(from); this.small = small; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override protected void draw(int age, double closing, Canvas c) {
            VfxMath.Frame f = seat(anchor);
            V chest = new V(0, 1, .25);
            for (int i = 0; i < from.size() && i < 8; i++) {
                int t = age - i;
                V start = f.local(from.get(i)), along = chest.sub(start), side = along.cross(V.UP);
                side = side.length() < .05 ? LEFT : side.unit().mul(i % 2 == 0 ? 1 : -1);
                double far = along.length(), bow = Math.min(2.2, .35 + far * .22);
                V a = start.add(up(small ? .7 : 1.4 + far * .12)).add(side.mul(bow)), b = chest.sub(new V(along.x(), 0, along.z()).mul(Math.min(.4, 1.6 / Math.max(.5, far)))).add(side.mul(bow * .8)).add(up(small ? -.2 : .3));
                // First all pools rear up into thorns; one after the other they tear loose.
                double rear = out(span(age, 0, 4)) * (1 - in(span(t, 3, 9))), big = small ? .5 : 1;
                if (rear > .05) {
                    V lean = a.sub(start).unit().add(up(1.1));
                    column(c, i * 7, RED, start, lean, .95 * big * rear, .5 * big * (1.2 - .5 * rear), age * .12 + i);
                    column(c, i * 7 + 1, GLASS, start, lean, 1.75 * big * rear, .26 * big, age * .12 + i + .7);
                }
                double head = Math.pow(span(t, 2, FLY), 1.5), tail = Math.pow(span(t, 5, FLY + 3), 1.5);
                ribbon(c, i * 7 + 2, u -> VfxMath.bezier(start, a, b, chest, u), tail, head, PARTS, small ? .14 : .24, age);
                if (!small && head > .02 && head < 1 && t % 2 == 0) c.point(Layer.OUTLINE, Paint.dust(MIST, .9f), VfxMath.bezier(start, a, b, chest, tail));
                if (t == 0 && !small) c.soundAt(Layer.BODY, start, "entity.slime.squish", .5f, .8f + i * .08f);
                if (t == FLY && !small) c.sound(Layer.IMPACT, "entity.generic.drink", .35f, 1.1f + i * .1f);
            }
            int swallowed = age - (from.size() - 1) - FLY;
            if (swallowed >= 0) {
                // The last mouthful: a band closes around the waist and lies down.
                double t = swallowed / 11.0, r = 1.05 + (small ? .1 : .7) * out(t), w = (small ? .05 : .12) * (1 - t);
                if (w > .008) ring(c, 56, RED, up(.75 - .6 * in(t)), V.UP, r, 8, w, t);
                if (swallowed == 0) { c.sound(Layer.IMPACT, "entity.generic.drink", small ? .35f : .8f, small ? 1.3f : .7f); if (!small) c.sound(Layer.IMPACT, "entity.warden.heartbeat", .9f, 1.1f); circle(c, Layer.IMPACT, Paint.dust(BRIGHT, small ? .8f : 1.2f), up(.9), V.UP, .8, small ? 8 : 20, 0); }
            }
            if (age == 0) c.sound(Layer.IMPACT, small ? "block.honey_block.step" : "block.bubble_column.whirlpool_inside", small ? .5f : .6f, small ? 1.3f : 1.2f);
        }
    }

    // ---- passives

    /** Blood that did not fit inside hardens outside: curved plates around the waist. */
    static final class Shell extends TrackedEffect {
        Shell(Anchor anchor) { super(anchor, 26, 8); }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < 6; i++) {
                double grow = pop(span(age, i, i + 8)) * (1 - closing), a = i * Math.PI / 3 + age * .05;
                if (grow < .04) continue;
                Quat face = Quat.axis(V.UP, a);
                c.model(i * 2, GLASS, VfxMath.polar(1.02, a, .72 + .08 * (i % 2)), new V(.8 * grow, .85 * grow, .06), face);
                c.model(i * 2 + 1, RED, VfxMath.polar(1.03, a, .3), new V(.84 * grow, .1 * grow, .1), face);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.glass.place", .7f, .7f); c.sound(Layer.IMPACT, "block.honey_block.place", .6f, 1.2f); }
        }
    }
    /** Two heartbeats on the ground around someone with little blood left. */
    static final class Heartbeat extends TrackedEffect {
        Heartbeat(Anchor anchor) { super(anchor, 34, 4); }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int b = 0; b < 2; b++) {
                int t = age - b * 10;
                if (t == 0) c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1f, b == 0 ? .8f : 1f);
                double p = span(t, 0, 18);
                if (t < 0 || p >= 1) continue;
                double r = .6 + 1.7 * out(p), w = .12 * (1 - p);
                for (int i = 0; i < 12; i++) {
                    double a = i * Math.PI / 6 + b * .26;
                    if (i % 2 == 0) column(c, b * 20 + i, b == 0 ? RED : STONE, VfxMath.polar(r, a, 0), VfxMath.polar(.5, a, 1), .7 * swell(p) + .02, .16 * (1 - p), a);
                    else c.model(b * 20 + i, DEEP, VfxMath.polar(r, a, .04), new V(r * .62, .05, w + .02), Quat.axis(V.UP, a));
                }
            }
        }
    }

    // ---- 血遁

    /** The caster turns to blood, sinks, and runs over the ground as a red fin with a wet wake behind it. */
    static final class Sink implements Effect {
        static final int UNDER = 12;
        private static final int WAKE = 10;
        private final List<V> way; private final V mouth, look;
        /** Places in the world. The way begins at the caster's feet; the mouth is the pool that takes them in. */
        Sink(List<V> way, V mouth, V look) { this.way = List.copyOf(way); this.mouth = mouth; this.look = look; }
        @Override public int duration() { return UNDER + 14; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            VfxMath.Frame f = VfxMath.Frame.facing(way.getFirst(), look, 0);
            List<V> path = way.stream().map(f::local).toList();
            // A body of blood that melts from the feet up. It is gone before it could stand in the caster's view.
            double melt = in(span(age, 0, 6)), tall = 1.35 * (1 - melt), wide = .5 + .5 * melt;
            if (tall > .06) {
                c.model(0, RED, up(tall * .32), new V(wide * .8, tall * .62, wide * .62), Quat.axis(V.UP, age * .35));
                c.model(1, GLASS, up(tall * .5), new V(wide * 1.15, tall, wide * .9), Quat.axis(V.UP, age * .35 + .2));
                c.model(2, DEEP, up(tall * .86), new V(.42, .3 * (1 - melt), .42), Quat.axis(V.UP, age * .35 + .5));
            }
            double lake = pop(span(age, 1, 7)) * (1 - in(span(age, 12, 24)));
            if (lake > .03) for (int i = 0; i < 2; i++) c.model(3 + i, i == 0 ? DEEP : RED, up(.03 + .015 * i), new V((2.3 - .6 * i) * lake, .035, (1.7 - .3 * i) * lake), Quat.axis(V.UP, i * .7 + .3));
            if (age >= 2 && age < 11) ring(c, 30, i(age) ? GLASS : RED, up(.08), V.UP, .5 + 1.2 * out(span(age, 2, 11)), 8, .13 * (1 - span(age, 2, 11)), age * .1);
            V pool = f.local(mouth);
            if (pool.length() > .5 && age < 6) ribbon(c, 40, u -> VfxMath.bezier(pool, pool.add(up(1)), up(.9), up(.15), u), in(span(age, 1, 6)), out(span(age, 0, 3)), 4, .2, age);
            double head = smooth(span(age, 2, UNDER)), tail = in(span(age, 7, UNDER + 11));
            for (int i = 0; i < WAKE; i++) {
                double a = Math.max(tail, i / (double) WAKE), b = Math.min(head, (i + 1) / (double) WAKE);
                if (b - a < .004) continue;
                V from = at(path, a).add(up(.035)), to = at(path, b).add(up(.035)), step = to.sub(from);
                c.model(5 + i, i % 3 == 1 ? DEEP : RED, from.lerp(to, .5), new V(.5 - .12 * Math.sin(i * 2.3), .04, step.length() + .15), Quat.look(step));
            }
            if (head > 0 && head < 1) {
                V at = at(path, head), step = at(path, Math.min(1, head + .05)).sub(at(path, head - .05)).unit();
                double big = swell(.15 + .7 * head);
                // The fin: a tall blade that leans back, with a bow wave to both sides.
                c.model(20, GLASS, at.add(up(.42 * big)), new V(.2, 1 * big, .95), Quat.look(step).mul(Quat.axis(LEFT, -.62)));
                c.model(21, RED, at.add(up(.3 * big)), new V(.28, .72 * big, .6), Quat.look(step).mul(Quat.axis(LEFT, -.62)));
                V side = step.cross(V.UP).unit();
                for (int s = -1; s <= 1; s += 2) c.beam(s < 0 ? 22 : 23, RED, at.add(step.mul(.45)).add(up(.12)), at.sub(step.mul(.7)).add(side.mul(.62 * s)).add(up(.26)), .16);
                c.point(Layer.OUTLINE, Paint.dust(BRIGHT, 1.2f), at.add(up(.5)));
                for (int s = -1; s <= 1; s += 2) c.point(Layer.BODY, Paint.dust(MIST, 1f), at.sub(step.mul(.6)).add(side.mul(.6 * s)).add(up(.4)));
            }
            // The way out boils before anybody comes up.
            double boil = span(age, 4, UNDER) * (1 - span(age, UNDER, UNDER + 3));
            for (int i = 0; i < 4 && boil > 0; i++) {
                double u = (age * .17 + i * .25) % 1;
                bead(c, 24 + i, i % 2 == 0 ? GLASS : RED, path.getLast().add(VfxMath.polar(.35 + .5 * noise(c.seed(), i), i * 1.7, .1 + .5 * u)), V.UP, .34 * swell(u) * boil, 1.4);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.generic.splash", .6f, .7f); c.sound(Layer.IMPACT, "block.honey_block.slide", .8f, .7f); }
            if (age == 5) c.soundAt(Layer.BODY, at(path, head), "block.bubble_column.whirlpool_inside", .5f, 1.5f);
        }
        private static boolean i(int age) { return age % 4 < 2; }
        private static V at(List<V> path, double u) {
            double place = Math.clamp(u, 0, 1) * (path.size() - 1); int i = Math.min(path.size() - 2, (int) place);
            return path.get(i).lerp(path.get(i + 1), place - i);
        }
    }
    /** Thorns of hard blood break out around whoever comes up. Their points stay below the eyes. */
    static final class Spikes implements Effect {
        private static final int COUNT = 9;
        private final double radius;
        Spikes(double radius) { this.radius = radius; }
        @Override public int duration() { return 18; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < COUNT; i++) {
                double n = noise(c.seed(), i), a = i * Math.PI * 2 / COUNT + .2 * jitter(c.seed(), i + 20), late = i % 3;
                double grow = pop(span(age, -1 + late * .7, 3 + late)) * (1 - in(span(age, 9 + late, 17)));
                if (grow < .04) continue;
                // What stands between the caster and the enemies stays low.
                boolean front = Math.cos(a) > .45, high = i % 2 == 0 && !front;
                V foot = VfxMath.polar(high ? .7 : 1.1, a, -.12), tip = VfxMath.polar(radius * (high ? .72 : 1), a + .1 * jitter(c.seed(), i + 40), high ? 1.55 : front ? .3 + .2 * n : .75 + .35 * n), way = tip.sub(foot);
                spike(c, i * 3, i % 3 == 0 ? DEEP : age < 3 ? STONE : i % 3 == 1 ? RED : GLASS, foot, way, way.length() * grow, (high ? .5 : .38) * Math.min(1, grow));
            }
            double t = (age + 1) / 14.0;
            crown(c, 40, 8, V.ZERO, V.UP, 1.5, .9, t, .26);
            double lake = pop(span(age, 0, 4)) * (1 - in(span(age, 7, 17)));
            if (lake > .03) for (int i = 0; i < 2; i++) c.model(50 + i, i == 0 ? DEEP : RED, up(.03 + .012 * i), new V(radius * (1.25 - .3 * i) * lake, .035, radius * (1.25 - .3 * i) * lake), Quat.axis(V.UP, .4 + i * .78));
            if (age == 0) {
                c.sound(Layer.IMPACT, "entity.generic.splash", .7f, 1.1f); c.sound(Layer.IMPACT, "block.amethyst_cluster.break", .9f, .7f); c.sound(Layer.IMPACT, "item.trident.hit_ground", .6f, .8f);
                for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.dust(i % 2 == 0 ? MIST : BRIGHT, 1.2f), VfxMath.polar(radius * .9, i * .52, .5));
            }
        }
    }

    // ---- 血債血償

    /** What the combat side knows about the rope. The foe is where the enemy stands in the world. */
    static final class Bond {
        V foe = V.ZERO; double width = .6, height = 1.8;
        /** The share of health the caster shows, and whether the stream has turned. */
        double left = 1; boolean turned;
        /** They count up whenever it happens: blood poured in, a deadly blow survived, a leap to another enemy. */
        int pours, saved, jumps;
    }
    /**
     * A rope of blood between two hearts. First it runs the wrong way and drips. It stops. Then it is pulled tight and
     * every throb tears a clot out of the enemy, who turns pale from the head down while the caster fills up.
     */
    static final class Rope extends TrackedEffect {
        /** Ticks the stream stands still, and the ticks after that when a clot comes off. */
        static final int STILL = 5, FLIGHT = 4;
        private static final int[] BEATS = {0, 4, 8, 13};
        /** From the end of the rope's time until the first clot has arrived. */
        static final int FILL = STILL + FLIGHT;
        static int throb(int index) { return STILL + BEATS[index]; }
        private static final int LAST = STILL + BEATS[BEATS.length - 1], REST = 16, PARTS = 10;
        private static final Look PALE = Look.block("white_stained_glass");
        private final Bond bond;
        private int turned = -1, pours, saved, jumps, poured = -100, flash = -100, jumped; private double level = 1;
        Rope(Anchor caster, Bond bond, int ticks) { super(caster, ticks + LAST + REST + 4, 4); this.bond = bond; level = 1; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (bond.turned && turned < 0) turned = age;
            if (bond.pours != pours) { pours = bond.pours; poured = age; c.sound(Layer.IMPACT, "block.honey_block.break", .9f, .6f); c.sound(Layer.IMPACT, "entity.generic.splash", .5f, .8f); }
            if (bond.saved != saved) { saved = bond.saved; flash = age; c.sound(Layer.IMPACT, "item.totem.use", .35f, .6f); c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1f, .5f); }
            if (bond.jumps != jumps) { jumps = bond.jumps; jumped = age; c.sound(Layer.IMPACT, "entity.slime.jump", .7f, .7f); }
            int t = turned < 0 ? -1 : age - turned;
            VfxMath.Frame f = seat(anchor);
            V foot = f.local(bond.foe), heart = foot.add(up(bond.height * .6)), hand = new V(-.44, .92, .34);
            V toward = heart.sub(hand).unit(), goal = heart.sub(toward.mul(bond.width * .5));
            double far = goal.sub(hand).length(), reach = out(span(age, jumped, jumped + (jumped == 0 ? 6 : 4)));
            boolean still = t >= 0 && t < STILL;
            double taut = t < 0 ? 0 : out(span(t, 0, 3)), rest = t < 0 ? 0 : out(span(t, LAST + 1, LAST + 9));
            double sag = Math.min(1.1, .25 + far * .07) * (1 - taut) + (still ? 0 : .05 * taut * Math.sin(age * 2.6)), sway = still ? 0 : .22 * Math.sin(age * .37) * (1 - taut);
            V side = toward.cross(V.UP).unit(), a = hand.lerp(goal, .33).add(up(-sag)).add(side.mul(sway)), b = hand.lerp(goal, .7).add(up(-sag * .8)).add(side.mul(-sway));
            java.util.function.DoubleFunction<V> way = u -> VfxMath.bezier(hand, a, b, goal, u);
            // Two strands wound around each other. At the end they tear off the enemy and whip home.
            double end = reach * (1 - rest), twist = still ? turned * .16 : t < 0 ? age * .16 : (turned - t * 2.2) * .16;
            if (end > .03) for (int strand = 0; strand < 2; strand++) {
                V before = null;
                for (int i = 0; i <= PARTS; i++) {
                    double u = end * i / PARTS, bump = bump(age, t, u), turn = u * Math.min(16, 3 + far) - twist + strand * Math.PI, w = (.1 - .035 * taut + .16 * bump) * swell(.08 + .84 * i / PARTS);
                    V at = way.apply(u).add(side.mul(Math.cos(turn) * w)).add(up(Math.sin(turn) * w));
                    if (before != null) { V over = at.sub(before).unit().mul(.04); c.beam(strand * PARTS + i - 1, strand == 1 ? GLASS : t >= STILL && bump > .5 ? STONE : RED, before.sub(over), at.add(over), (strand == 0 ? .1 : .15) + .16 * bump); }
                    before = at;
                }
            }
            clots(c, age, t, end, way);
            heart(c, age, t, hand, toward);
            foe(c, age, t, foot, toward);
            self(c, age, t, closing);
            sounds(c, age, t, heart);
        }
        /** How thick the rope is at a place, because something runs through it there. */
        private double bump(int age, int t, double u) {
            double most = 0;
            if (t < 0) for (int j = 0; j < 2; j++) most = Math.max(most, .5 * near(u, (age * .055 + j * .5) % 1));
            if (t < STILL && age - poured < 9) most = Math.max(most, 1.3 * near(u, (age - poured) / 8.0));
            if (t >= STILL) for (int beat : BEATS) most = Math.max(most, 1.2 * near(u, 1 - (t - STILL - beat) / (double) FLIGHT));
            return most;
        }
        private static double near(double u, double at) { return at < -.1 || at > 1.1 ? 0 : Math.exp(-(u - at) * (u - at) * 90); }
        private void clots(Canvas c, int age, int t, double end, java.util.function.DoubleFunction<V> way) {
            // The caster bleeds: drops fall off the rope while it runs the wrong way, and hang in the air when it stops.
            if (t < STILL) for (int i = 0; i < 5; i++) {
                int clock = t < 0 ? age : turned;
                double u = (i * .21 + .1 + .06 * (clock / 9)) % 1, fall = (clock * .11 + i * .37) % 1;
                if (u < end) bead(c, 20 + i, RED, way.apply(u).sub(up(.08 + .8 * fall * fall)), V.UP, .12 * (1 - .4 * fall), 1.7);
            }
            if (t < STILL && age - poured < 9) ball(c, 26, way.apply(out((age - poured) / 8.0)), .42, age);
            if (t >= STILL) for (int i = 0; i < BEATS.length; i++) {
                double u = 1 - (t - STILL - BEATS[i]) / (double) FLIGHT;
                if (u < 0 || u > 1) continue;
                // Small near the caster, so that it never fills the view.
                ball(c, 26, way.apply(u), (i == BEATS.length - 1 ? 1.1 : .75) * (.3 + .7 * u), age);
                break;
            }
        }
        /** 4 slots. The caster's own beating heart, held out in the hand. The rope grows out of it. */
        private void heart(Canvas c, int age, int t, V hand, V toward) {
            double beat = 0;
            if (t < 0) beat = Math.exp(-((age * (1 + age * .02)) % 9) * .45);
            else if (t >= STILL) for (int b : BEATS) if (t >= STILL + b + FLIGHT) beat = Math.exp(-(t - STILL - b - FLIGHT) * .4);
            double size = .34 * pop(span(age, 0, 6)) * (1 + .4 * beat) * (t < 0 ? 1 : 1 - in(span(t, LAST + 9, LAST + REST)));
            if (size < .03) return;
            Quat turn = Quat.axis(V.UP, .3), tilt = turn.mul(Quat.axis(V.FORWARD, Math.PI / 4));
            c.model(46, RED, hand, new V(size, size, size * .8), tilt);
            c.model(47, DEEP, hand.add(turn.rotate(new V(-.42 * size, .42 * size, 0))), new V(size * .8, size * .8, size * .72), tilt);
            c.model(48, RED, hand.add(turn.rotate(new V(.42 * size, .42 * size, 0))), new V(size * .8, size * .8, size * .72), tilt);
            c.model(49, STONE, hand.add(turn.rotate(new V(.1 * size, .95 * size, 0))), new V(.34, .5, .34).mul(size), turn);
        }
        /** A barb in the chest, two bands across the body, and the level of its blood: pale above, red below. */
        private void foe(Canvas c, int age, int t, V foot, V toward) {
            double wide = bond.width * .5, tall = bond.height, wind = out(span(age, jumped + 4, jumped + 10)), paid = 0, jerk = 0;
            if (t >= STILL) for (int i = 0; i < BEATS.length; i++) {
                int since = t - STILL - BEATS[i];
                paid += (i == BEATS.length - 1 ? .4 : .2) * out(span(since, 0, 3));
                if (since >= 0 && since < 4) jerk = 1 - since / 4.0;
            }
            double fade = t < 0 ? 1 : 1 - in(span(t, LAST + 6, LAST + REST));
            V flat = new V(toward.x(), 0, toward.z()), chest = foot.add(up(tall * .6)).sub(toward.mul(jerk * .25));
            if (wind > 0 && t < LAST) {
                for (int n = 0; n < 2; n++)
                    ring(c, 30 + n * 6, jerk > .4 ? HOT : n == 0 ? RED : GLASS, chest, VfxMath.rotate(V.UP, flat, n == 0 ? .62 : -.62), (wide * 1.12 + .2 + (1 - wind)) * (1 - .14 * jerk), 6, (n == 0 ? .11 : .15) * wind * Math.max(1, tall / 2.4), .5);
                for (int i = 0; i < 3; i++) {
                    V base = chest.sub(toward.mul(wide + .12)), way = around(V.ZERO, toward, .75, i * 2.09 + .4).sub(toward);
                    column(c, 50 + i, i == 0 ? STONE : DEEP, base, way, .5 * wind, .11, i);
                }
            }
            if (paid > .02 && fade > .05) {
                double top = tall * paid, girth = bond.width + .14 + .22 * jerk;
                Quat turn = Quat.look(flat);
                c.model(42, PALE, foot.add(up(tall + .08 - top / 2)), new V(girth, top, girth * .85), turn);
                if (t < LAST + 4) c.model(43, STONE, foot.add(up(tall * (1 - paid) + .03)), new V(girth + .16, .09, girth * .85 + .16), turn);
                if (age % 2 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.WHITE_ASH), foot.add(up(tall)).add(scatter(c.seed() + age, 3).mul(.4)));
            }
            if (t >= LAST) crown(c, 56, 10, foot.add(up(tall * .5)), toward.mul(-1).add(up(.6)), wide + .7, 1.5 + .3 * tall, (t - LAST + 1) / 12.0, .3);
        }
        /** The caster is a vessel: clear red up to the share of health that is left. It sinks, and at the end it is filled again. */
        private void self(Canvas c, int age, int t, double closing) {
            level += (bond.left - level) * .3;
            double grow = out(span(age, 0, 5)) * (t < 0 ? 1 : 1 - in(span(t, LAST + 8, LAST + REST))) * (1 - closing), high = .1 + 1.15 * level, hot = Math.max(0, 1 - (age - flash) / 8.0);
            if (grow < .05) return;
            double beat = 0;
            if (t >= STILL) for (int b : BEATS) if (t >= STILL + b + FLIGHT) beat = Math.exp(-(t - STILL - b - FLIGHT) * .4);
            double girth = (.7 + .12 * beat + .25 * hot) * grow;
            c.model(44, GLASS, new V(0, high / 2, -.06), new V(girth, high, girth * .72), Quat.IDENTITY);
            c.model(45, hot > .3 ? HOT : RED, new V(0, high, -.06), new V(girth + .04, .04 + .05 * beat, girth * .72 + .04), Quat.IDENTITY);
            // What does not fit runs over: the last clot splashes low around the feet.
            if (t >= LAST + FLIGHT) crown(c, 66, 8, V.ZERO, V.UP, 1.15, .85, (t - LAST - FLIGHT + 1) / 11.0, .24);
        }
        private void sounds(Canvas c, int age, int t, V heart) {
            if (age == 0) { c.sound(Layer.WARNING, "block.honey_block.slide", 1f, .5f); c.sound(Layer.WARNING, "item.trident.throw", .5f, .7f); mist(c, new V(-.44, .9, .4), 8, .3); }
            if (age == 6) { c.soundAt(Layer.BODY, heart, "entity.slime.attack", .8f, .6f); }
            if (t < 0 && (age == 8 || age == 16 || age == 22 || age == 27)) c.sound(Layer.WARNING, "entity.warden.heartbeat", .9f, .7f + age * .015f);
            if (t == 0) c.sound(Layer.WARNING, "block.respawn_anchor.deplete", .5f, 1.6f);
            if (t < STILL) return;
            for (int i = 0; i < BEATS.length; i++) if (t == STILL + BEATS[i]) {
                boolean last = i == BEATS.length - 1;
                c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1f, last ? .5f : .9f + i * .1f);
                c.soundAt(Layer.IMPACT, heart, last ? "item.trident.riptide_1" : "entity.slime.squish", last ? .8f : .9f, last ? .8f : .6f + i * .1f);
                mist(c, heart, last ? 16 : 7, last ? .9 : .5);
                if (last) { c.shake(14); c.soundAt(Layer.IMPACT, heart, "entity.generic.splash", .8f, .6f); burst(c, Layer.IMPACT, ParticleKind.CRIMSON_SPORE, heart, 20, .3); }
            }
            if (t == FILL) c.sound(Layer.IMPACT, "entity.generic.drink", .8f, .6f);
            if (t == LAST + FLIGHT) c.sound(Layer.IMPACT, "entity.generic.drink", 1f, .5f);
        }
    }
}
