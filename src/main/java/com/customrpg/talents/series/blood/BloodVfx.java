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

    private static VfxMath.Frame seat(Anchor anchor) { return VfxMath.Frame.facing(anchor.at(), anchor.direction() == null ? V.FORWARD : anchor.direction(), 0); }
    private static V up(double y) { return new V(0, y, 0); }
    /** 1 slot. A drop stretched along its flight. */
    private static void bead(Canvas c, int slot, Look look, V at, V way, double size, double stretch) {
        if (size < .012) return;
        c.model(slot, look, at, new V(size, size, size * stretch), Quat.look(way.length() < 1e-6 ? V.UP : way).mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }
    /** 3 slots. A living ball of blood: wobbling skin, dense core, one wet highlight. */
    private static void ball(Canvas c, int slot, V at, double size, double age) {
        if (size < .02) return;
        double w = .1 * Math.sin(age * .9);
        c.model(slot, GLASS, at, new V(size * (1 + w), size * (1 - w), size * (1 + w * .5)), Quat.axis(new V(.3, 1, .2), age * .13));
        c.model(slot + 1, RED, at, new V(size * (.74 - w), size * (.74 + w), size * .74), Quat.axis(new V(1, .4, .7), -age * .17 + .7));
        c.model(slot + 2, HOT, at.add(new V(size * .24, size * .4, -size * .24)), new V(size * .2, size * .1, size * .2), Quat.axis(V.UP, .6));
    }
    /** One slot per petal. The crown a drop throws up: it opens, hangs and falls back. t runs from 0 to 1. */
    private static void crown(Canvas c, int slot, int petals, V at, V normal, double radius, double height, double t, double width) {
        if (t <= 0 || t >= 1) return;
        double open = out(t), tall = height * swell(Math.pow(t, .7));
        for (int i = 0; i < petals; i++) {
            double a = Math.PI * 2 * i / petals + .25 * jitter(c.seed(), i);
            V foot = around(at, normal, radius * (.35 + .65 * open), a), lean = foot.sub(at).unit().mul(.35 + .9 * t).add(normal.unit());
            column(c, slot + i, i % 3 == 0 ? GLASS : i % 3 == 1 ? RED : DEEP, foot, lean, tall * (.65 + .5 * noise(c.seed(), i + 30)) + .02, width * (1 - .6 * t), a);
        }
    }
    /** One slot per part. A ribbon of blood on a curve, thickest a little behind its head and thin at the tail. */
    private static void ribbon(Canvas c, int slot, java.util.function.DoubleFunction<V> curve, double tail, double head, int parts, double width, double age) {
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
    private static void mist(Canvas c, V at, int count, double spread) {
        for (int i = 0; i < count; i++) c.point(Layer.BODY, Paint.dust(i % 2 == 0 ? MIST : BRIGHT, 1f), at.add(scatter(c.seed() + count, i).mul(spread)));
    }

    /** One pool on the ground. Four slots; the drop that makes it falls first, then it spreads out. */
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

    // ---- 血潮

    /** A low tide in a half circle: a curling lip that runs out, breaks at the end and leaves a wet floor behind. */
    static final class Tide implements Effect {
        static final int ROLL = 16;
        private static final int PARTS = 13;
        private final double range;
        Tide(double range) { this.range = range; }
        static double front(double age, double range) { return .5 + (range - .5) * (.45 * out(span(age, 0, ROLL)) + .55 * span(age, 0, ROLL)); }
        @Override public int duration() { return 32; }
        @Override public double extent() { return range + 5; }
        @Override public int modelBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            double head = front(age, range), rise = pop(span(age, 0, 5)), fall = span(age, ROLL - 1, ROLL + 8), dry = in(span(age, ROLL + 2, 31));
            for (int i = 0; i < PARTS; i++) {
                double a = -Math.PI / 2 + Math.PI * i / (PARTS - 1), n = noise(c.seed(), i), edge = .45 + .55 * Math.sin(Math.PI * (i + .5) / PARTS);
                double tall = (1.15 + .5 * n + .32 * Math.sin(age * .55 + i * 1.15)) * rise * edge * (1 - in(fall)), wide = Math.PI * head / PARTS * 1.1;
                Quat face = Quat.axis(V.UP, a + .12 * jitter(c.seed(), i + 40));
                V foot = VfxMath.polar(head - .35 * n, a, 0);
                if (tall > .04) {
                    // A back that leans forward, a clear lip that hangs over, and foam on its edge.
                    c.model(i, RED, foot.add(face.rotate(new V(0, tall * .38, -.18))), new V(wide, tall * .95, .42), face.mul(Quat.axis(LEFT, .42 + .6 * fall)));
                    c.model(20 + i, GLASS, foot.add(face.rotate(new V(0, tall * .9, .3 + .35 * fall))), new V(wide * .98, .24, .85 * (1 - .4 * fall)), face.mul(Quat.axis(LEFT, .5 + 1.1 * fall + .15 * Math.sin(age * .6 + i))));
                    if (i % 2 == 0) c.model(40 + i / 2, HOT, foot.add(face.rotate(new V(.2 * jitter(c.seed(), i + 60), tall * .76, .68 + .3 * fall))), new V(wide * (.25 + .4 * n), .06, .09), face);
                }
                // The wet floor is dragged along behind the crest and dries from the back.
                if (i % 2 == 1) {
                    double from = Math.max(.5, head - 2.6 * (1 - dry) - .9 * n), to = head - .1;
                    if (to - from > .1 && dry < .97) c.model(50 + i / 2, i % 4 == 1 ? RED : GLASS, VfxMath.polar((from + to) / 2, a, .03 + .003 * i), new V(wide * 1.5 * (1 - dry), .03, to - from), face);
                }
                if (age < ROLL && (age + i) % 3 == 0) c.point(Layer.OUTLINE, Paint.dust(BRIGHT, 1.1f), foot.add(face.rotate(new V(0, tall, .5))));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.generic.splash", .8f, .6f); c.sound(Layer.BODY, "block.honey_block.break", .8f, .5f); }
            if (age == 4) c.sound(Layer.BODY, "item.trident.riptide_2", .4f, .6f);
            if (age == ROLL) {
                c.sound(Layer.IMPACT, "entity.generic.splash", .7f, .9f);
                for (int i = 0; i < 14; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.CRIMSON_SPORE, VfxMath.polar(1, -1.6 + i * .23, .4), .2), VfxMath.polar(range, -1.6 + i * .23, .4));
            }
        }
    }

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
        private final List<V> roots; private final int hold; private final double wide, tall; private final boolean main;
        Threads(Anchor target, List<V> roots, int hold, double width, double height, boolean main) { super(target, SHOOT + hold + 16, 4); this.roots = List.copyOf(roots); this.hold = hold; wide = width; tall = height; this.main = main; }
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
                V a = from.lerp(to, .3).add(up(2.4 * (1 - taut))).add(side.mul((r % 2 == 0 ? 1.1 : -1.1) * (1 - taut))), b = from.lerp(to, .75).add(up(1.5 * (1 - taut)));
                double shake = taut * .035 * Math.sin(age * 2.3 + r);
                ribbon(c, r * 6 + 1, u -> VfxMath.bezier(from, a, b, to, u).add(side.mul(shake * Math.sin(u * 9))), gone, reach, PARTS, (.15 - .03 * taut) * (1 - closing), age);
                // The thread grows out of a thorn standing in its pool.
                V toward = to.sub(from);
                column(c, r * 6, RED, from.sub(up(.1)), toward.unit().add(up(.5)), .6 * pop(span(age, 0, 4)) * (1 - gone), .2, age * .05);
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
        private final int total; private int seen, flare = -100;
        Plates(Anchor anchor, int total, int ticks) { super(anchor, ticks + 6, 6); this.total = total; }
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
        Saw(Anchor anchor) { super(anchor, 72, 6); }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != cuts) { cuts = anchor.phase; flash = age; c.sound(Layer.IMPACT, "item.trident.hit", .6f, 1.7f); c.sound(Layer.IMPACT, "entity.slime.squish_small", .5f, 1.3f); mist(c, V.ZERO, 6, .5); }
            double size = (.35 + .65 * pop(span(age, 0, 5))) * (1 - closing), bite = Math.max(0, 1 - (age - flash) / 5.0);
            Quat lean = Quat.axis(V.FORWARD, .38), spin = lean.mul(Quat.axis(V.UP, age * .85));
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
            if (age > 2) for (int i = 0; i < 3; i++) bead(c, 12 + i, i == 1 ? GLASS : RED, new V((i - 1) * .55, (i - 1) * .22, -1.3 - .25 * Math.sin(age + i * 2)), V.FORWARD, .11 * size, 8 - i % 2 * 3);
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

    // ---- 血海無涯

    /** Where crystals are about to rise, in world places. */
    static final class Sea {
        record Rise(V at, int tick) {}
        private final List<Rise> rises = new ArrayList<>();
        void rise(List<V> places, int tick) { for (V at : places) rises.add(new Rise(at, tick)); }
    }
    /** A drop as large as a house forms, falls and floods the field; crystals stab upward; then the whole sea goes home. */
    static final class Moon extends TrackedEffect {
        static final int FALL = 28, WARN = 10, SURGES = 5, DRAIN = FALL + 26 + SURGES * 20, HOME = DRAIN + 20, LENGTH = HOME + 22;
        static int surge(int index) { return FALL + 26 + index * 20; }
        private static final int SPOTS = 5, EACH = 6;
        private final Anchor body; private final Sea sea; private final double radius;
        Moon(Anchor middle, Anchor body, Sea sea, double radius) { super(middle, LENGTH, 8); this.body = body; this.sea = sea; this.radius = radius; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (age < FALL) { gathering(age, 1 - closing, c); return; }
            int t = age - FALL, d = age - DRAIN;
            if (t < 22) {
                splash((t + 1) / 21.0, c);
                debris(c, 30, RED, 8, up(1), .34, .62, t, .5 * (1 - span(t, 12, 22)) + .01);
            }
            if (t == 0) {
                c.shake(14);
                c.sound(Layer.IMPACT, "entity.generic.splash", 1f, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .6f, .6f); c.sound(Layer.IMPACT, "item.trident.riptide_3", .7f, .5f);
                wave(c, Layer.IMPACT, ParticleKind.CRIMSON_SPORE, up(.3), 30, .5); burst(c, Layer.IMPACT, ParticleKind.CRIMSON_SPORE, up(1.5), 30, .4);
            }
            flood(age, t, d, 1 - closing, c);
            if (d < 4) for (int i = Math.max(0, sea.rises.size() - SPOTS * 2), slot; i < sea.rises.size(); i++) {
                Sea.Rise rise = sea.rises.get(i);
                slot = 70 + i % SPOTS * EACH;
                int s = age - rise.tick;
                // Slots are shared by places five apart, so the old one must be gone before the new one shows.
                if (s < -WARN || s > 9) continue;
                crystal(c, slot, seat(anchor).local(rise.at), s, i, 1 - closing);
            }
            if (d >= 0) homeward(d, 1 - closing, c);
        }
        /** The crown of the fallen drop: thick feet, thin fingers that bend outward, all rising and falling together. */
        private void splash(double t, Canvas c) {
            if (t >= 1) return;
            double open = out(t), tall = 5.4 * swell(Math.pow(t, .62));
            for (int i = 0; i < 14; i++) {
                double a = Math.PI * 2 * i / 14 + .15 * jitter(c.seed(), i), reach = radius * (.2 + .55 * open), high = tall * (.6 + .5 * noise(c.seed(), i + 30));
                V foot = VfxMath.polar(reach, a, -.1), way = VfxMath.polar(.25 + .5 * t, a, 1).unit(), bend = VfxMath.polar(.7 + 1.1 * t, a, 1).unit();
                column(c, i, i % 2 == 0 ? RED : DEEP, foot, way, high * .62, 1.15 * (1 - .55 * t), a);
                column(c, 14 + i, i % 2 == 0 ? GLASS : RED, foot.add(way.mul(high * .55)), bend, high * .6, .58 * (1 - .5 * t), a + .4);
            }
        }
        private void gathering(int age, double life, Canvas c) {
            double drop = in(span(age, 18, FALL)), size = 3.1 * pop(span(age, 2, 16)) * life, high = 6.6 + .15 * Math.sin(age * .5) - 5.4 * drop;
            V at = up(high);
            double tall = 1 + .55 * drop, thin = 1 - .18 * drop;
            if (size > .05) {
                for (int i = 0; i < 3; i++) c.model(i, GLASS, at, new V(size * thin, size * tall, size * thin).mul(1 - .04 * i), Quat.axis(i == 0 ? V.UP : i == 1 ? new V(.6 * (1 - drop), 1, 0) : new V(0, 1, -.6 * (1 - drop)), age * .06 + i * .52));
                for (int i = 0; i < 2; i++) c.model(3 + i, i == 0 ? RED : DEEP, at, new V(size * thin, size * tall, size * thin).mul(.8 - .04 * i), Quat.axis(V.UP, -age * .09 + i * .78));
                c.model(5, HOT, at.add(new V(size * .3, size * .5 * tall, -size * .3)), new V(.5, .16, .5).mul(size * .32), Quat.axis(V.UP, .5));
                // The neck it still hangs from, until it tears.
                if (drop < .3) column(c, 6, GLASS, at.add(up(size * .3)), V.UP, size * (.7 + 2.4 * drop), size * .3 * (1 - 3 * drop), age * .1);
            }
            for (int i = 0; i < 6; i++) for (int j = 0; j < 3 && age < 24; j++) {
                double u = (age * .075 + j / 3.0 + i * .06) % 1, a = i * Math.PI / 3 + u * 2.6;
                V spot = VfxMath.polar(radius * .9 * (1 - u * u), a, high * Math.pow(u, 1.6)), next = VfxMath.polar(radius * .9 * (1 - (u + .03) * (u + .03)), a + .078, high * Math.pow(u + .03, 1.6));
                bead(c, 10 + i * 3 + j, j == 2 ? GLASS : RED, spot, next.sub(spot), .34 * swell(u) * life, 3.2);
            }
            ring(c, 30, STONE, up(.06), V.UP, radius * out(span(age, 0, 10)) + .05, 18, .13 * life, age * .015);
            ring(c, 50, RED, up(.05), V.UP, radius * (1 - .75 * span(age, 6, FALL)), 10, .1 * life, -age * .03);
            if (age == 0) { c.sound(Layer.WARNING, "block.respawn_anchor.deplete", .8f, .5f); c.sound(Layer.WARNING, "block.honey_block.slide", .9f, .5f); }
            if (age == 4 || age == 13 || age == 20) c.sound(Layer.WARNING, "entity.warden.heartbeat", 1f, .6f + age * .02f);
            if (age == 18) c.sound(Layer.WARNING, "item.trident.riptide_1", .6f, .5f);
        }
        private void flood(int age, int t, int d, double life, Canvas c) {
            double full = out(span(t, 0, 16)) * (d < 0 ? 1 : 1 - in(span(d, 0, 18))) * life, wide = radius * full;
            if (wide < .1) return;
            // Three squares and a broad shore make a round surface that lies still.
            for (int i = 0; i < 3; i++) c.model(40 + i, RED, up(.03 + .012 * i), new V(1.34 * wide, .03, 1.34 * wide), Quat.axis(V.UP, i * Math.PI / 6));
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6, lap = Math.sin(age * .2 + i * 1.9);
                c.model(43 + i, RED, VfxMath.polar(wide * (.84 + .015 * lap), a, .07 + .006 * (i % 2)), new V(wide * .52, .05 + .03 * (lap + 1) * full, wide * .32), Quat.axis(V.UP, a));
            }
            // Long ripples run from the middle to the shore.
            for (int w = 0; w < 3; w++) {
                double u = (age * .022 + w / 3.0) % 1;
                crescent(c, 56 + w * 4, w == 1 ? HOT : DEEP, up(.155 + .012 * w), V.UP, VfxMath.polar(1, w * 2.1 + age * .006, 0), wide * (.12 + .74 * u), w == 1 ? 80 : 130, 4, (w == 1 ? .14 : .7) * swell(u) * full);
            }
            if (age % 4 == 0 && d < 0) c.point(Layer.BODY, Paint.moving(ParticleKind.CRIMSON_SPORE, V.UP, .04), VfxMath.polar(wide * Math.sqrt(noise(c.seed(), age)), age * 1.7, .2));
            if (t > 10 && t % 26 == 0 && d < 0) c.sound(Layer.DECORATION, "block.water.ambient", .6f, .6f);
        }
        /** Six slots. The surface bulges, then a tall crystal with two smaller ones stabs through and sinks again. */
        private void crystal(Canvas c, int slot, V at, int s, int index, double life) {
            if (s < 0) {
                double bulge = smooth(span(s, -WARN, 0));
                c.model(slot, RED, at.add(up(.04)), new V(1.5 * bulge, .34 * bulge * (1 + .2 * Math.sin(s * 1.6)), 1.5 * bulge).mul(life), Quat.axis(V.UP, index + s * .08));
                c.model(slot + 1, GLASS, at.add(up(.05)), new V(1 * bulge, .5 * bulge, 1 * bulge).mul(life), Quat.axis(V.UP, index + .8 - s * .08));
                if (s == -WARN) c.soundAt(Layer.WARNING, at, "block.bubble_column.upwards_inside", .5f, .6f);
                return;
            }
            double grow = (s < 5 ? pop(span(s + 1.5, 0, 5)) : 1 - in(span(s, 5, 10))) * life, lean = .16;
            if (grow < .03) return;
            V way = VfxMath.polar(lean, index * 2.1, 1);
            // Two crossed shards make one pointed crystal; two slimmer ones lean away from it.
            V root = at.sub(up(.15)), face = VfxMath.polar(1, index * 2.1 + .5, 0);
            for (int i = 0; i < 2; i++) shard(c, slot + i * 2, i == 0 ? DEEP : RED, s < 6 ? HOT : GLASS, root, way, i == 0 ? face : face.cross(V.UP), (4.4 - .4 * i) * grow, (.92 - .14 * i) * grow);
            for (int i = 0; i < 2; i++) column(c, slot + 4 + i, i == 0 ? GLASS : DEEP, root.add(VfxMath.polar(.25, index * 2.1 + 1 + i * 2.6, 0)), VfxMath.polar(.7, index * 2.1 + 1 + i * 2.6, 1), (2.3 - .5 * i) * grow, .3 * grow, i);
            if (s == 0) { c.soundAt(Layer.IMPACT, at, "block.amethyst_cluster.break", .8f, .6f); c.soundAt(Layer.IMPACT, at, "item.trident.hit_ground", .6f, .7f); mist(c, at.add(up(.6)), 6, .7); }
        }
        private void homeward(int d, double life, Canvas c) {
            if (d == 0) { c.sound(Layer.IMPACT, "block.bubble_column.whirlpool_inside", 1f, .5f); c.sound(Layer.IMPACT, "entity.generic.splash", .8f, .7f); }
            // Walls of blood close in on the middle ...
            double in = in(span(d, 0, 13));
            if (d < 16) for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6 + d * .09, r = radius * .86 * (1 - in) + .4, tall = (1.6 + 2.2 * in) * swell(span(d, 0, 17)) * life;
                column(c, i, i % 3 == 1 ? GLASS : RED, VfxMath.polar(r, a, -.1), VfxMath.polar(-.45, a + .5, 1), tall, (radius * .22 * (1 - in) + .42) * out(span(d, 0, 4)), a);
            }
            // ... and leave as one twisted rope that ends in the caster.
            V chest = seat(anchor).local(body.at()).add(up(1)), from = up(1.2), flat = new V(chest.x(), 0, chest.z());
            double head = smooth(span(d, 5, 20)), tail = in(span(d, 12, 32)), high = 4.5 + flat.length() * .15;
            V a = from.add(up(high)), b = chest.lerp(from, .35).add(up(high * .7));
            V side = flat.length() < .1 ? LEFT : flat.cross(V.UP).unit();
            if (head > tail + .01) for (int strand = 0; strand < 2; strand++) {
                V before = null;
                for (int i = 0; i <= 8; i++) {
                    double u = tail + (head - tail) * i / 8, twist = u * 11 - d * .6 + strand * Math.PI, w = .42 * swell(.12 + .8 * u);
                    V at = VfxMath.bezier(from, a, b, chest, u).add(side.mul(Math.cos(twist) * w)).add(up(Math.sin(twist) * w));
                    if (before != null) c.beam(12 + strand * 8 + i - 1, strand == 0 ? RED : GLASS, before, at.add(at.sub(before).unit().mul(.1)), (.62 - .42 * u) * life);
                    before = at;
                }
            }
            int g = d - (HOME - DRAIN);
            if (g >= 0 && g < 16) {
                double open = out(g / 16.0);
                crown(c, 28, 10, chest.sub(up(1)), V.UP, 1.7, 1.5, (g + 1) / 17.0, .3);
                ring(c, 0, RED, chest.sub(up(.9 - .5 * (1 - open))), V.UP, .9 + 1.8 * open, 12, .14 * (1 - open) + .01, g * .05);
                if (g == 0) { c.soundAt(Layer.IMPACT, chest, "entity.generic.drink", 1f, .5f); c.soundAt(Layer.IMPACT, chest, "entity.warden.heartbeat", 1f, .7f); c.soundAt(Layer.IMPACT, chest, "entity.generic.splash", .6f, 1.2f); }
            }
        }
    }
}
