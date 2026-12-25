package com.customrpg.talents.series.bow;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;
import java.util.function.IntSupplier;

import static com.customrpg.vfx.VfxShapes.*;

/** Wind is drawn as motion: thin white hoops that tilt and spin, ribbons that trail, and arrows with red and white vanes. */
final class BowVfx {
    private BowVfx() {}
    static final double RADIUS = 1.5;
    /** Ticks a held breath lasts before the heavy arrow leaves. */
    static final int HOLD = 10;
    static final Look CLAY = Look.block("white_terracotta"), BULL = Look.block("target"), GLASS = Look.block("white_stained_glass"), AIR = Look.block("light_blue_stained_glass"),
            WOOD = Look.block("stripped_birch_log[axis=y]"), RED = Look.block("red_terracotta"), SNOW = Look.block("snow_block"), MINT = Look.block("verdant_froglight[axis=y]");
    private static final int PALE = 0xEAF8FF, SKY = 0x9FDCF2;
    private static final V SIDE = new V(1, 0, 0);

    /** The geometry of a gate, shared by combat and demonstrations. */
    record Ring(V center, V normal, double radius) {
        /** The point where a straight step passes through the opening, from either side, or null. */
        V cross(V from, V to) { return cross(this, from, to); }
        /** The same for a ring that stood somewhere else when the step began. */
        V cross(Ring before, V from, V to) {
            double a = from.sub(before.center).dot(before.normal), b = to.sub(center).dot(normal);
            if (a < 0 == b < 0) return null;
            double t = a / (a - b);
            V at = from.lerp(to, t);
            return at.sub(before.center.lerp(center, t)).length() <= radius ? at : null;
        }
    }

    // ---- parts

    /** One slot per side: a hoop that may be squeezed to a slit. */
    static void hoop(Canvas c, int slot, Look look, V center, Quat turn, double rx, double ry, int sides, double width, double angle) {
        if (width < .012 || Math.max(rx, ry) < .03) return;
        V before = null;
        for (int i = 0; i <= sides; i++) {
            double a = angle + Math.PI * 2 * i / sides;
            V at = center.add(turn.rotate(new V(Math.cos(a) * rx, Math.sin(a) * ry, 0)));
            if (before != null) c.beam(slot + i - 1, look, before, at, width);
            before = at;
        }
    }
    /** One slot per piece: a ribbon along an arc that is thick at its head and runs out into nothing. */
    static void ribbon(Canvas c, int slot, Look look, V center, Quat turn, double radius, double head, double degrees, int pieces, double width, double drift) {
        ribbon(c, slot, look, center, turn, radius, head, degrees, pieces, width, drift, 0, false);
    }
    /** Coil is the share of the radius lost toward the tail. A blade lies in the plane of its arc, a band stands across it. */
    static void ribbon(Canvas c, int slot, Look look, V center, Quat turn, double radius, double head, double degrees, int pieces, double width, double drift, double coil, boolean blade) {
        if (width < .012 || radius < .03) return;
        V axis = turn.rotate(V.FORWARD);
        for (int i = 0; i < pieces; i++) {
            double p = i / (double) pieces, q = (i + 1) / (double) pieces, a = head - Math.toRadians(degrees) * p, b = head - Math.toRadians(degrees) * q, thin = width * (1 - .82 * p);
            V from = new V(Math.cos(a), Math.sin(a), 0).mul(radius * (1 - coil * p)).add(new V(0, 0, drift * p)), to = new V(Math.cos(b), Math.sin(b), 0).mul(radius * (1 - coil * q)).add(new V(0, 0, drift * q)), along = turn.rotate(to.sub(from));
            c.model(slot + i, look, center.add(turn.rotate(from.lerp(to, .5))), new V(thin, Math.max(.02, Math.min(.06, thin * .35)), along.length() * 1.13), Quat.look(along, blade ? axis : turn.rotate(from.lerp(to, .5))));
        }
    }
    /** 10 slots: a flat shock ring lying on the ground. */
    private static void shock(Canvas c, int slot, Look look, double height, double radius, double width) {
        if (width < .02) return;
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5;
            c.model(slot + i, look, VfxMath.polar(radius, a, height), new V(radius * .66, .05 + width * .12, width), Quat.axis(V.UP, a));
        }
    }
    /** 4 slots: shaft, head and two crossed vanes in the colours of a target. */
    static void arrow(Canvas c, int slot, V tip, V way, double length, double thick, double roll) {
        if (length < .05) return;
        V d = way.unit(), end = tip.sub(d.mul(length));
        Quat q = Quat.look(d).mul(Quat.axis(V.FORWARD, roll));
        c.beam(slot, WOOD, end, tip.sub(d.mul(thick * 2)), thick);
        // A square standing on its corner: two of its edges are the cutting edges.
        c.model(slot + 1, SNOW, tip.sub(d.mul(thick * 2.2)), new V(thick * 3.1, thick * .9, thick * 3.1), q.mul(Quat.axis(V.UP, .785)));
        V tail = end.add(d.mul(length * .16));
        c.model(slot + 2, BULL, tail, new V(thick * 4.4, thick * .4, length * .3), q);
        c.model(slot + 3, RED, tail, new V(thick * .4, thick * 4.4, length * .3), q);
    }
    /**
     * 7 slots: a bow made of wind, and 4 more for the arrow on its string. Pull runs from 0 to 1 and may fall below
     * zero for the moment after the shot, when the limbs swing through.
     */
    static void bow(Canvas c, int slot, V grip, V way, V up, double size, double pull, boolean loaded) {
        if (size < .05) return;
        V d = way.unit(), u = up.sub(d.mul(up.dot(d))).unit();
        c.beam(slot, BULL, grip.sub(u.mul(.16 * size)), grip.add(u.mul(.16 * size)), .13 * size);
        V nock = grip.sub(d.mul((.3 + .62 * pull) * size));
        for (int s = -1; s <= 1; s += 2) {
            int at = slot + (s < 0 ? 1 : 4);
            V bend = grip.add(u.mul(s * .62 * size)).add(d.mul((.16 - .1 * pull) * size)), tip = grip.add(u.mul(s * (1.12 - .12 * pull) * size)).sub(d.mul((.2 + .34 * pull) * size));
            c.beam(at, SNOW, grip.add(u.mul(s * .12 * size)), bend, .1 * size);
            c.beam(at + 1, AIR, bend, tip, .075 * size);
            c.beam(at + 2, GLASS, tip, nock, .022);
        }
        if (loaded) arrow(c, slot + 7, nock.add(d.mul(1.35 * size)), d, 1.35 * size, .055 * size, .4);
    }

    // ---- gates

    /** A standing wind gate. The phase of its anchor counts arrows that went through, its value says from which side. */
    static final class Gate extends TrackedEffect {
        static final int OPEN = 6;
        private final double gust; private final boolean plain; private IntSupplier barbs = () -> 0; private int seen; private int kick = -100;
        Gate(Anchor anchor, int ticks, double gust) { this(anchor, ticks, gust, false); }
        /** Plain gates leave room for several of them in one demonstration. */
        Gate(Anchor anchor, int ticks, double gust, boolean plain) { super(anchor, ticks, 9); this.gust = gust; this.plain = plain; }
        /** Red feathers on top: as many arrows of enemies as it still turns round. */
        Gate barbs(IntSupplier left) { barbs = left; return this; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; kick = age; }
            int since = age - kick;
            double hit = Math.max(0, 1 - since / 9.0), tall = out(span(age, 0, 5)), wide = pop(span(age, 2, 10)), bye = in(closing);
            double r = RADIUS * (1 + .09 * Math.sin(hit * Math.PI) + .35 * bye), spin = age * .05 + (since < 40 ? 1.6 * out(span(since, 0, 14)) : 1.6);
            // Three blades of wind chase each other like the leaves of a shutter, each leaning a little out of the plane.
            for (int i = 0; i < (plain ? 2 : 3); i++) {
                double head = -spin * 2.2 + i * Math.PI * 2 / (plain ? 2 : 3);
                Quat lean = Quat.axis(VfxMath.rotate(SIDE, V.FORWARD, head), .13 + .5 * (1 - Math.min(1, wide)));
                ribbon(c, i * 4, i == 0 ? SNOW : i == 1 ? AIR : GLASS, V.ZERO, lean, (r + .2) * Math.max(.08, wide * .5 + tall * .5), head, plain ? 190 : 165, 4, (.3 + .16 * hit) * tall * (1 - bye), .0, .24, true);
            }
            // Two studs, so it always has a top and a bottom.
            if (!plain) for (int s = -1; s <= 1; s += 2) c.model(s < 0 ? 14 : 15, BULL, new V(0, s * (r - .06) * tall, 0), (.24 + .14 * hit) * Math.min(1, wide) * (1 - bye) + .001, Quat.axis(V.FORWARD, Math.PI / 4 + hit * 2));
            for (int i = 0; i < Math.min(3, barbs.getAsInt()); i++) {
                V out = VfxMath.rotate(V.UP, V.FORWARD, (i == 0 ? 0 : i == 1 ? .3 : -.3) + .08 * Math.sin(age * .2 + i));
                c.model(16 + i, RED, out.mul((r + .32) * tall), new V(.2, .55, .06).mul(Math.min(1, wide) * (1 - bye) + .001), orient(out, V.FORWARD));
            }
            if (since < 9) {
                // What went through drags a collar of wind out of the gate.
                double t = out(span(since, 0, 9)), way = anchor.value < 0 ? -1 : 1;
                hoop(c, 20, since < 4 ? SNOW : GLASS, new V(0, 0, way * 2.1 * t), Quat.IDENTITY, .35 + 1.0 * t, .35 + 1.0 * t, 6, .12 * (1 - t) + .004, -age * .4);
                if (since == 0) {
                    burst(c, Layer.BODY, ParticleKind.CLOUD, V.ZERO, 6, .12);
                    c.point(Layer.IMPACT, Paint.of(ParticleKind.SMALL_GUST), new V(0, 0, way * .4));
                    c.sound(Layer.IMPACT, "entity.breeze.deflect", .5f, 1.45f);
                }
            }
            if (gust > 0 && age >= 4 && age < 18) for (int i = 0; i < 2; i++) {
                double t = out(span(age, 4 + i * 2, 15 + i * 2)), z = gust * t * (1 - i * .25);
                if (t > 0 && t < 1) hoop(c, 28 + i * 8, i == 0 ? SNOW : AIR, new V(0, 0, z), Quat.IDENTITY, RADIUS * (.8 - .15 * i), RADIUS * (.8 - .15 * i), 8, .17 * (1 - t) + .01, age * .5 * (i == 0 ? 1 : -1));
            }
            if (gust > 0 && age == OPEN) for (int i = 0; i < 10; i++) c.point(Layer.OUTLINE, Paint.moving(ParticleKind.CLOUD, new V(0, 0, 1), .4), new V(jitter(c.seed(), i) * 1.1, jitter(c.seed(), i + 20) * 1.1, 0));
            if (age == 0) { c.sound(Layer.WARNING, "entity.breeze.inhale", .5f, 1.5f); }
            if (age == 4) c.sound(Layer.IMPACT, gust > 0 ? "entity.wind_charge.wind_burst" : "entity.breeze.slide", .5f, 1.5f);
            if (age % 12 == 0 && closing == 0) c.point(Layer.DECORATION, Paint.dust(PALE, .9f), VfxMath.rotate(new V(0, RADIUS, 0), V.FORWARD, spin * 3.1));
            if (closing > 0 && closing < .15) { burst(c, Layer.BODY, ParticleKind.CLOUD, V.ZERO, 5, .08); c.sound(Layer.BODY, "entity.breeze.land", .3f, 1.6f); }
        }
    }

    // ---- arrows

    /** One arrow as the effect sees it. Combat moves the anchor and raises the level; the flock draws the rest. */
    static final class Dart {
        enum Kind { MAIN(9), SIDE(6), HEAVY(30), REAL(6), GALE(11), SPIRIT(5); final int cost; Kind(int cost) { this.cost = cost; } }
        final Kind kind; final Anchor anchor; final V start; final double seed;
        double speed, gust; int level; boolean struck, taken;
        private int born = -1, ended = -1, changed = -100, drawn, place; private V before;
        Dart(Kind kind, Anchor anchor, double speed) { this.kind = kind; this.anchor = anchor; this.speed = speed; start = anchor.at(); seed = start.x() * 3.7 + start.z() * 1.3; }
    }
    /**
     * All arrows a player has in the air, drawn by one effect. Its space has the axes of the world, so places are
     * simply differences to its root.
     */
    static final class Flock implements Effect {
        private static final int BUDGET = 64, REACH = 30, OVER = 9;
        private final Anchor root; private final long since; private final int patience;
        private final List<Dart> darts = new ArrayList<>();
        private int places; private boolean closed;
        Flock(Anchor root, long now) { this(root, now, 4); }
        /** Patience is how long it waits for its first arrow; demonstrations shoot late. */
        Flock(Anchor root, long now, int patience) { this.root = root; since = now; this.patience = patience; }
        void add(Dart dart) { dart.place = places++; darts.add(dart); }
        /** Whether another arrow may still join instead of starting an effect of its own. */
        boolean joinable(V from, long now) { return !closed && now - since < 100 && from.sub(root.start()).length() < 5 && !darts.isEmpty(); }
        @Override public int duration() { return 400; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return BUDGET; }
        @Override public V direction() { return V.FORWARD; }
        @Override public boolean done(int age) { closed |= age > patience && darts.isEmpty(); return closed; }
        @Override public void frame(int age, Canvas c) {
            int used = 0;
            for (Dart dart : darts) {
                if (dart.born < 0) { dart.born = age; if (dart.kind != Dart.Kind.REAL && dart.kind != Dart.Kind.SIDE) twang(c, dart); }
                if (dart.drawn != dart.level) { dart.drawn = dart.level; dart.changed = age; }
                if (dart.ended < 0 && dart.anchor.ended()) { dart.ended = dart.taken ? age - OVER : age; if (!dart.taken) impact(c, dart); }
                if (dart.taken) continue;
                V at = dart.anchor.at().sub(root.start());
                if (at.length() > REACH || used + dart.kind.cost > BUDGET) continue;
                used += dart.kind.cost;
                if (dart.ended < 0) fly(c, dart, at, age - dart.born, age); else rest(c, dart, at, age - dart.ended);
                dart.before = at;
            }
            darts.removeIf(dart -> dart.ended >= 0 && age - dart.ended >= OVER);
        }
        private V way(Dart dart) { return dart.anchor.direction() == null ? V.FORWARD : dart.anchor.direction(); }
        private void twang(Canvas c, Dart dart) {
            V at = dart.start.sub(root.start());
            if (dart.kind == Dart.Kind.HEAVY) { c.soundAt(Layer.IMPACT, at, "item.crossbow.shoot", .8f, .6f); c.soundAt(Layer.IMPACT, at, "entity.breeze.shoot", .7f, .7f); c.point(Layer.IMPACT, Paint.of(ParticleKind.SMALL_GUST), at.add(way(dart))); }
            else if (dart.kind == Dart.Kind.GALE) { c.soundAt(Layer.BODY, at, "entity.breeze.shoot", .35f, 1.5f + .06f * (dart.place % 5)); c.soundAt(Layer.BODY, at, "entity.arrow.shoot", .35f, 1.5f); }
            else c.soundAt(Layer.BODY, at, "entity.arrow.shoot", .5f, 1.3f + .08f * (dart.place % 5));
        }
        private void fly(Canvas c, Dart dart, V at, int age, int clock) {
            int slot = dart.place * 40;
            V d = way(dart);
            double gone = at.add(root.start()).sub(dart.start).length(), tail = Math.min(gone, (1.1 + .5 * Math.min(2, dart.level)) * Math.max(1, dart.speed)), flash = Math.max(0, 1 - (clock - dart.changed) / 6.0);
            boolean wind = dart.level > 0;
            switch (dart.kind) {
                case MAIN -> {
                    arrow(c, slot, at.add(d.mul(.5)), d, 1.05, .07, age * .5);
                    if (tail > .3) c.beam(slot + 4, wind ? AIR : GLASS, at.sub(d.mul(.6)), at.sub(d.mul(.6 + tail)), .05 + .03 * Math.min(2, dart.level));
                    if (flash > 0 && dart.level == 1) hoop(c, slot + 5, SNOW, at.sub(d.mul(.8)), Quat.look(d), .7 * (1 - flash) + .15, .7 * (1 - flash) + .15, 4, .07 * flash, age);
                }
                case SIDE -> {
                    // Made of wind only: a pale sliver with a bright head.
                    c.beam(slot, SNOW, at.sub(d.mul(.45)), at.add(d.mul(.25)), .07);
                    c.model(slot + 1, SNOW, at.add(d.mul(.3)), new V(.2, .07, .2), Quat.look(d).mul(Quat.axis(V.UP, .785)));
                    if (tail > .3) c.beam(slot + 2, AIR, at.sub(d.mul(.45)), at.sub(d.mul(.45 + tail * .8)), .075);
                }
                case HEAVY -> {
                    arrow(c, slot, at.add(d.mul(1.1)), d, 2.3, .14, age * .35);
                    Quat q = Quat.look(d);
                    for (int i = 0; i < 2; i++) ribbon(c, slot + 4 + i * 3, i == 0 ? GLASS : AIR, at.add(d.mul(.2)), q, .42, age * 1.4 + i * Math.PI, 200, 3, .2, -1.9);
                    // Hoops it has punched into the air hang where they were made.
                    for (int i = 0; i < 4; i++) {
                        double mark = 3 + (Math.floor((gone - 3) / 3.4) - i) * 3.4, late = (gone - mark) / Math.max(1, dart.speed);
                        if (mark < 3 || gone < 3 || late > 5) continue;
                        double t = out(span(late, 0, 5)), r = .35 + .85 * t;
                        hoop(c, slot + 10 + ((int) Math.round((mark - 3) / 3.4) % 3) * 6, SNOW, at.sub(d.mul(gone - mark)), q, r, r, 6, .1 * (1 - t), mark);
                        if (i == 2) break;
                    }
                    for (int i = 0; i < 5; i++) c.point(Layer.OUTLINE, Paint.moving(ParticleKind.CLOUD, d, .05), at.sub(d.mul(i * .7)).add(scatter(clock, i).mul(.2)));
                }
                case GALE -> {
                    // An arrow of wind: a bright spine with the vanes of a real one, and every gate winds another coil around it.
                    c.beam(slot, SNOW, at.sub(d.mul(.55)), at.add(d.mul(.4)), .09);
                    c.model(slot + 1, SNOW, at.add(d.mul(.45)), new V(.3, .08, .3), Quat.look(d).mul(Quat.axis(V.UP, .785)));
                    Quat q = Quat.look(d).mul(Quat.axis(V.FORWARD, age * .6));
                    c.model(slot + 2, RED, at.sub(d.mul(.45)), new V(.36, .035, .34), q);
                    c.model(slot + 3, GLASS, at.sub(d.mul(.45)), new V(.035, .36, .34), q);
                    if (gone > 4) c.beam(slot + 4, AIR, at.sub(d.mul(.6)), at.sub(d.mul(.6 + Math.min(gone - 3, tail * .8))), .06);
                    for (int i = 0; i < Math.min(2, dart.level); i++) ribbon(c, slot + 5 + i * 3, i == 0 ? GLASS : SNOW, at.add(d.mul(.1)), Quat.look(d), .24 + .3 * flash, age * 1.4 + i * Math.PI, 190, 3, .13, -1.5);
                }
                case SPIRIT -> {
                    c.beam(slot, SNOW, at.sub(d.mul(.5)), at.add(d.mul(.3)), .075);
                    c.model(slot + 1, SNOW, at.add(d.mul(.36)), new V(.24, .07, .24), Quat.look(d).mul(Quat.axis(V.UP, .785)));
                    c.model(slot + 2, MINT, at.sub(d.mul(.42)), new V(.3, .04, .3), Quat.look(d).mul(Quat.axis(V.FORWARD, age * .5)));
                    if (tail > .3) c.beam(slot + 3, AIR, at.sub(d.mul(.5)), at.sub(d.mul(.5 + tail * .8)), .06 + .03 * Math.min(2, dart.level));
                }
                case REAL -> {
                    Quat q = Quat.look(d);
                    for (int i = 0; i < Math.min(2, dart.level); i++) ribbon(c, slot + i * 3, i == 0 ? GLASS : AIR, at, q, .24, age * 1.3 + i * Math.PI, 170, 3, .13, -1.5);
                }
            }
            if (dart.kind != Dart.Kind.REAL && age % 2 == 0) c.point(Layer.DECORATION, Paint.dust(wind ? SKY : PALE, .7f), at.sub(d.mul(.8)));
        }
        private void impact(Canvas c, Dart dart) {
            V at = dart.anchor.at().sub(root.start());
            if (at.length() > REACH) return;
            if (dart.struck) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, at, dart.kind == Dart.Kind.SIDE ? 4 : 9, .25);
                c.soundAt(Layer.IMPACT, at, "entity.arrow.hit", dart.kind == Dart.Kind.SIDE ? .25f : .5f, 1.25f + .05f * (dart.place % 6));
            } else burst(c, Layer.BODY, ParticleKind.POOF, at, 3, .05);
            if (dart.gust > 0) { c.point(Layer.IMPACT, Paint.of(ParticleKind.GUST), at); wave(c, Layer.OUTLINE, ParticleKind.CLOUD, at, 14, .12 * dart.gust); c.soundAt(Layer.IMPACT, at, "entity.breeze.wind_burst", .6f, 1.2f); }
        }
        /** The arrow stays in what it hit, trembles and is gone; around it the wind lets go. */
        private void rest(Canvas c, Dart dart, V at, int age) {
            if (dart.kind == Dart.Kind.REAL) return;
            int slot = dart.place * 40;
            double left = 1 - in(span(age, 4, OVER)), t = out(span(age, 0, 6)), size = dart.kind == Dart.Kind.SIDE || dart.kind == Dart.Kind.SPIRIT ? .45 : dart.kind == Dart.Kind.HEAVY ? 1.6 : .85;
            V d = way(dart), shaken = VfxMath.rotate(d, V.UP, Math.sin(age * 2.4) * .16 * left);
            if (dart.kind == Dart.Kind.SIDE || dart.kind == Dart.Kind.GALE || dart.kind == Dart.Kind.SPIRIT) c.beam(slot, GLASS, at, at.sub(shaken.mul(.7 * left)), .06 * left + .005);
            else arrow(c, slot, at.add(d.mul(.2)), shaken, (dart.kind == Dart.Kind.HEAVY ? 2.2 : 1.05) * left, (dart.kind == Dart.Kind.HEAVY ? .14 : .07) * left, 0);
            if (age < 6 && (dart.struck || dart.kind == Dart.Kind.HEAVY)) {
                double r = dart.gust > 0 ? .4 + dart.gust * t : .12 + size * t;
                hoop(c, slot + (dart.kind == Dart.Kind.SPIRIT ? 1 : 5), dart.kind == Dart.Kind.SIDE ? AIR : SNOW, at.sub(d.mul(.1)), dart.gust > 0 ? flat(0) : Quat.look(d), r, r, dart.kind == Dart.Kind.HEAVY ? 8 : 4, (dart.gust > 0 ? .16 : .1) * (1 - t), age * .3);
            }
        }
    }

    /** The bow of wind in the caster's hands. It is pulled for some ticks, then shoots one or more times. */
    static final class Draw extends TrackedEffect {
        private static final V GRIP = new V(-.12, 1.12, .95);
        private final double rise; private final int hold, shots, gap;
        Draw(Anchor body, double rise, int hold, int shots, int gap) { super(body, hold + shots * gap + 11, 5); this.rise = Math.clamp(rise, -.97, .97); this.hold = hold; this.shots = shots; this.gap = gap; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V way = new V(0, rise, Math.sqrt(1 - rise * rise));
            int shot = age < hold ? 0 : Math.min(shots - 1, (age - hold) / gap), since = age - hold - shot * gap;
            boolean pulling = age < hold;
            // After the string is let go it swings through and settles.
            double pull = pulling ? smooth(span(age, 0, Math.max(1, hold - 2))) + (age > hold - 3 ? .04 * Math.sin(age * 3) : 0) : -.35 * Math.exp(-since * .45) * Math.cos(since * 1.5);
            double size = (hold >= HOLD ? 1.05 : .85) * out(span(age, 0, Math.min(4, hold + 1))) * (1 - in(closing));
            V kick = pulling ? V.ZERO : way.mul(-.14 * Math.exp(-since * .5));
            V lean = new V(.8, .6 * way.z() + .05, -.6 * way.y());
            bow(c, 0, GRIP.add(way.mul(.1)).add(kick), way, lean, size, pull, pulling && hold > 1);
            if (hold >= HOLD && pulling) {
                // Air is drawn in along a spiral toward the arrowhead.
                double t = span(age, 0, hold);
                for (int i = 0; i < 2; i++) ribbon(c, 12 + i * 4, i == 0 ? GLASS : AIR, GRIP.add(way.mul(1.15)), Quat.look(way), 1.15 * (1 - in(t)) + .16, age * .55 + i * Math.PI, 150, 4, .12, .5);
                if (age % 2 == 0) gather(c, Layer.WARNING, SKY, GRIP.add(way), 1.6, 5, age, 6);
                if (age == 0) { c.sound(Layer.WARNING, "entity.breeze.inhale", .7f, .8f); c.sound(Layer.WARNING, "item.crossbow.loading_middle", .7f, .7f); }
            }
            if (!pulling && since == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.CLOUD, way, .12), GRIP.add(way.mul(.6)));
        }
    }

    // ---- skills

    /** A bullseye on the ground and arrows that stay in it, six waves of three. */
    static final class Rain implements Effect {
        static final int FIRST = 16, BEAT = 7, WAVES = 6, FALL = 5;
        static final double LENS = 5.5;
        private static final int EACH = 3;
        private final double radius, height; private final boolean lens; private final int waves;
        Rain(double radius, boolean lens, double height) { this(radius, lens, height, WAVES); }
        /** Fewer waves when something else comes down instead of the last. */
        Rain(double radius, boolean lens, double height, int waves) { this.waves = waves; this.radius = radius; this.lens = lens; this.height = height; }
        @Override public int duration() { return FIRST + BEAT * WAVES + 14; }
        @Override public double extent() { return 24; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            double grow = out(span(age, 2, 10)), gone = in(span(age, duration() - 12, duration())), life = grow * (1 - gone);
            Quat down = flat(0);
            hoop(c, 0, SNOW, new V(0, .04, 0), down, radius * grow, radius * grow, 10, .13 * (1 - gone), .26);
            hoop(c, 12, RED, new V(0, .04, 0), down, radius * .52 * grow, radius * .52 * grow, 6, .14 * (1 - gone), .4);
            c.model(20, BULL, new V(0, .03, 0), new V(.9 * life + .01, .05, .9 * life + .01), Quat.axis(V.UP, .4));
            int last = age - FIRST;
            for (int w = 0; w < waves; w++) for (int j = 0; j < EACH; j++) {
                int i = w * EACH + j, land = w * BEAT - (j == 0 ? 0 : j % 2), t = last - land;
                if (t < -FALL) continue;
                double a = i * 2.4 + .5 * jitter(c.seed(), i), r = radius * (i == 0 ? .12 : Math.sqrt((i + .5) / (WAVES * EACH)) * .92);
                V foot = VfxMath.polar(r, a, 0), lean = new V(.16 * jitter(c.seed(), i + 30), -1, .16 * jitter(c.seed(), i + 60)).unit();
                double top = lens ? height : 11, drop = Math.max(0, -t) * top / FALL, left = 1 - in(span(age, duration() - 14 + i % 5, duration() - 2));
                // Seen through the gate they start close together and fan out; without it they fall straight from the sky.
                V at = lens ? foot.lerp(new V(foot.x() * .3, top, foot.z() * .3), drop / top) : foot.sub(lean.mul(drop));
                V way = lens && t < 0 ? foot.sub(new V(foot.x() * .3, top, foot.z() * .3)).unit() : t >= 0 ? VfxMath.rotate(lean, SIDE, Math.sin(t * 2.2) * .13 * Math.exp(-t * .3)) : lean;
                V tip = t < 0 ? at : at.add(way.mul(.28));
                c.beam(22 + i * 2, WOOD, tip.sub(way.mul(1.75 * left + .02)), tip, .095 * left + .004);
                if (j < 2) c.model(23 + i * 2, i % 2 == 0 ? BULL : RED, tip.sub(way.mul(1.5 * left)), new V(.36, .42, .06).mul(left + .02), orient(way, VfxMath.polar(1, i, 0)));
                if (t < 0) for (int k = 1; k < 4; k++) c.point(Layer.OUTLINE, Paint.dust(lens ? SKY : PALE, 1f), at.sub(way.mul(1 + k * .6)));
                if (t == 0) {
                    burst(c, Layer.IMPACT, ParticleKind.CRIT, foot.add(new V(0, .2, 0)), 4, .2);
                    c.point(Layer.BODY, Paint.textured(ParticleKind.CRUMBLE, "white_terracotta"), foot.add(new V(0, .1, 0)));
                    if (j == 0) c.soundAt(Layer.IMPACT, foot, "entity.arrow.hit", .7f, .8f + .05f * w);
                }
            }
            if (last >= 0 && last % BEAT == 0 && last < BEAT * waves) wave(c, Layer.OUTLINE, lens ? ParticleKind.CLOUD : ParticleKind.POOF, new V(0, .1, 0), 8, .1);
            if (lens && last >= -4 && last < BEAT * WAVES && last % 2 == 0) circle(c, Layer.BODY, Paint.dust(SKY, 1f), new V(0, height, 0), V.UP, RADIUS * .7, 6, age * .3);
            if (age == 8) c.sound(Layer.WARNING, "item.elytra.flying", .3f, 1.8f);
        }
    }

    /** A leap carried by the wind: two ribbons wind around the body and unroll where it lands. */
    static final class Leap extends TrackedEffect {
        static final int FLIGHT = 6;
        Leap(Anchor body) { super(body, FLIGHT + 9, 8); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double open = out(span(age, 0, 3)), r = .95 + 1.0 * out(closing), thin = .2 * open * (1 - in(closing));
            for (int i = 0; i < 2; i++) {
                Quat turn = flat(age * .75 + i * Math.PI);
                ribbon(c, i * 5, i == 0 ? GLASS : AIR, new V(0, .25 + i * .5 + .15 * closing, 0), turn, r - i * .12, 0, 250, 5, thin, (i == 0 ? .7 : -.5) * (1 - closing));
            }
            // Streaks point back to where the leap began.
            for (int i = 0; i < 4; i++) { V at = new V((i - 1.5) * .42, .35 + .4 * noise(c.seed(), i), .7); double l = 1.9 * (1 - closing) * open * (.6 + .4 * noise(c.seed(), i + 9)); if (l > .05) c.beam(12 + i, i % 2 == 0 ? SNOW : AIR, at, at.add(new V(0, 0, l)), .055); }
            if (age == 0) { wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 14, .18); c.point(Layer.IMPACT, Paint.of(ParticleKind.SMALL_GUST), new V(0, .4, .3)); c.sound(Layer.IMPACT, "entity.breeze.jump", .7f, 1.2f); }
            if (closing > 0 && closing < .2) { wave(c, Layer.OUTLINE, ParticleKind.POOF, new V(0, .1, 0), 10, .1); c.sound(Layer.BODY, "entity.breeze.land", .5f, 1.3f); }
        }
    }

    /** A hawk of white clay and wind. It comes out of the caster's hand, circles, and stoops when the anchor's phase rises. */
    static final class Hawk extends TrackedEffect {
        static final int ARRIVE = 10, DIVE = 4;
        private final V hand; private final double height, width; private int seen, dive = -100;
        Hawk(Anchor anchor, int ticks, V hand, double height, double width) { super(anchor, ticks, 10); this.hand = hand.length() > 28 ? hand.unit().mul(28) : hand; this.height = height; this.width = width; }
        @Override public double extent() { return 32; }
        private V orbit(double age) { double a = age * .14; return VfxMath.polar(width * .5 + 1.55, a, height + .55 + .22 * Math.sin(age * .11)); }
        private V place(double age) {
            V at = orbit(age);
            if (age < ARRIVE) at = hand.lerp(at, out(Math.max(0, age) / ARRIVE)).add(new V(0, Math.sin(Math.PI * Math.max(0, age) / ARRIVE) * 1.4, 0));
            double t = age - dive;
            if (t >= 0 && t < DIVE + 8) { V prey = new V(0, height * .72, 0); at = t < DIVE ? at.lerp(prey, in(t / DIVE)) : prey.lerp(at, smooth((t - DIVE) / 8)); }
            return at;
        }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; dive = age; }
            double t = age - dive, size = out(span(age, 0, 5)) * (1 - in(closing)) * 1.4;
            V at = place(age).add(new V(0, 3 * in(closing), 0)), d = place(age + .6).sub(place(age - .6));
            if (d.length() < 1e-3) d = V.FORWARD;
            boolean stoop = t >= 0 && t < DIVE;
            Quat q = Quat.look(d).mul(Quat.axis(V.FORWARD, stoop ? 0 : -.3));
            c.model(0, SNOW, at, new V(.26, .24, .62).mul(size), q);
            c.model(1, CLAY, at.add(q.rotate(new V(0, .09, .4)).mul(size)), .23 * size, q);
            c.model(2, RED, at.add(q.rotate(new V(0, .05, .56)).mul(size)), new V(.07, .08, .17).mul(size), q.mul(Quat.axis(SIDE, .4)));
            c.model(3, BULL, at.add(q.rotate(new V(0, .02, -.48)).mul(size)), new V(.34, .04, .42).mul(size), q);
            // Wings: two joints each. Folded back while it stoops.
            double beat = Math.sin(age * .55) * .55 + .1, fold = stoop ? 1.15 : 0;
            for (int s = -1; s <= 1; s += 2) {
                Quat arm = q.mul(Quat.axis(V.UP, s * fold)).mul(Quat.axis(V.FORWARD, s * (stoop ? .15 : beat)));
                V shoulder = at.add(q.rotate(new V(s * .1, .07, .08)).mul(size)), elbow = shoulder.add(arm.rotate(new V(s * .55, 0, 0)).mul(size));
                Quat tip = arm.mul(Quat.axis(V.UP, s * .35)).mul(Quat.axis(V.FORWARD, s * (stoop ? 0 : -beat * .9)));
                int slot = s < 0 ? 4 : 7;
                c.model(slot, SNOW, shoulder.lerp(elbow, .5), new V(.58, .05, .38).mul(size), arm);
                c.model(slot + 1, GLASS, elbow.add(tip.rotate(new V(s * .34, 0, -.03)).mul(size)), new V(.7, .035, .28).mul(size), tip);
                c.model(slot + 2, AIR, elbow.add(tip.rotate(new V(s * .55, -.01, -.16)).mul(size)), new V(.55, .03, .16).mul(size), tip);
            }
            if (t == DIVE) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, height * .7, 0), 10, .28);
                c.point(Layer.IMPACT, Paint.of(ParticleKind.SWEEP), new V(0, height * .7, 0));
                c.sound(Layer.IMPACT, "entity.player.attack.sweep", .5f, 1.6f);
            }
            if (t >= DIVE && t < DIVE + 5) { double o = out((t - DIVE) / 5); for (int i = 0; i < 3; i++) { V cut = new V((i - 1) * .2, height * .7, 0); c.beam(12 + i, SNOW, cut.add(new V(.35, .5, .3).mul(1 - o * .3)), cut.sub(new V(.35, .5, -.3).mul(.4 + o * .6)), .07 * (1 - o) + .005); } }
            if (t == 0 && age > 0) c.sound(Layer.WARNING, "entity.parrot.fly", .6f, .7f);
            if (age == 0) { c.soundAt(Layer.IMPACT, hand, "entity.breeze.whirl", .5f, 1.6f); c.soundAt(Layer.IMPACT, hand, "entity.parrot.ambient", .4f, .6f); }
            if (age % 3 == 0) c.point(Layer.BODY, Paint.dust(PALE, .8f), at.sub(d.unit().mul(.6)));
            if (age % 40 == 20) c.sound(Layer.DECORATION, "entity.parrot.fly", .3f, .8f);
        }
    }

    /** A whirlwind on its side with an arrow at its tip. When the arrow is spent the whirlwind stands up and lets go. */
    static final class Cyclone extends TrackedEffect {
        static final double SPEED = .75;
        static final int FALL = 14;
        private static final int HOOPS = 6;
        private double wide, spin;
        Cyclone(Anchor head, int ticks) { super(head, ticks, FALL + 2); }
        @Override public double extent() { return 26; }
        @Override public int modelBudget() { return 52; }
        @Override protected void draw(int age, double closing, Canvas c) {
            wide = wide == 0 ? anchor.value * .6 : wide + (anchor.value - wide) * .25;
            spin += .55;
            double gone = anchor.offset().length(), up = smooth(Math.min(1, closing * 2.2)), life = 1 - in(span(closing, .55, 1)), grow = out(span(age, 0, 4));
            V axis = new V(0, 0, -1).lerp(new V(0, 1, 0), up).unit();
            // It stands up over the people it carried, a little behind the arrow.
            V root = new V(0, -1.0 * up, -1.0 * up);
            if (closing == 0) arrow(c, 0, new V(0, 0, .7), V.FORWARD, 1.5, .1, age * .6);
            for (int j = 0; j < HOOPS; j++) {
                double back = .25 + j * (.62 + .1 * up);
                // Nothing turns behind the place it started from, or it would turn around the caster's head.
                if (closing == 0 && back > gone + .2) break;
                double r = (wide * Math.pow((j + 1.2) / (HOOPS + .2), .9)) * grow * (1 + .12 * Math.sin(spin * .9 + j)) * (.55 + .45 * life);
                V at = root.add(axis.mul(back)).add(VfxMath.rotate(Math.abs(axis.y()) > .7 ? SIDE : V.UP, axis, spin * .6 - j * .7).mul(.1 + .05 * j));
                Quat q = Quat.look(axis, new V(0, 1, .3));
                ribbon(c, 6 + j * 6, j % 3 == 0 ? GLASS : j % 3 == 1 ? AIR : SNOW, at, q, r, spin * (1.5 - j * .09) + j * 1.9, 265, 6, (.16 + .07 * j) * life, .4);
            }
            // Torn grit on the widest turn.
            for (int i = 0; i < 4; i++) {
                double a = spin * 1.1 + i * 1.57, r = wide * (.7 + .25 * noise(c.seed(), i)) * life;
                if (gone < 1.5 || r < .1) continue;
                V at = root.add(axis.mul(1.2 + i * .75)).add(VfxMath.rotate(Math.abs(axis.y()) > .7 ? SIDE : V.UP, axis, a).mul(r));
                c.model(46 + i, i % 2 == 0 ? CLAY : RED, at, .17 * life + .01, Quat.axis(scatter(5, i), age * .6));
            }
            for (int i = 0; i < 4; i++) c.point(Layer.OUTLINE, Paint.dust(i % 2 == 0 ? PALE : SKY, 1.1f), root.add(axis.mul(i * 1.1)).add(VfxMath.rotate(Math.abs(axis.y()) > .7 ? SIDE : V.UP, axis, -spin + i * 1.6).mul(wide * (.3 + i * .22) * life)));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.breeze.shoot", .8f, .8f); c.sound(Layer.IMPACT, "entity.arrow.shoot", .6f, .7f); }
            if (age % 8 == 2 && closing < .5) c.sound(Layer.BODY, "entity.breeze.whirl", .6f, .7f);
            if (closing > 0 && closing < .08) { c.point(Layer.IMPACT, Paint.of(ParticleKind.GUST), new V(0, .2, -1)); c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .8f, .8f); }
            if (closing > .86 && closing < .95) { wave(c, Layer.IMPACT, ParticleKind.CLOUD, root.add(new V(0, .05, 0)), 18, .2); c.sound(Layer.IMPACT, "entity.player.big_fall", .7f, .8f); }
        }
    }

    // ---- flight

    /** The wind under the caster draws breath, then throws them up. It stays where the flight began. */
    static final class Takeoff implements Effect {
        @Override public int duration() { return 26; }
        @Override public void frame(int age, Canvas c) {
            int t = age - Vanes.LIFT;
            if (t < 0) {
                double q = span(age, 0, Vanes.LIFT);
                for (int i = 0; i < 2; i++) ribbon(c, i * 5, i == 0 ? SNOW : AIR, new V(0, .1 + i * .15, 0), flat(0), 2.4 - 1.5 * q, age * .8 + i * Math.PI, 200, 5, .3 * q, 0, .3, true);
                gather(c, Layer.WARNING, SKY, new V(0, .3, 0), 2.6, 10, age, Vanes.LIFT);
                if (age == 0) c.sound(Layer.WARNING, "entity.breeze.inhale", .9f, .8f);
                return;
            }
            double burst = out(span(t, 0, 12)), left = 1 - smooth(span(t, 3, 15));
            // Two ribbons climb after the caster and widen at the foot.
            for (int i = 0; i < 2; i++) {
                double rise = 3.6 * out(span(t, i, 14 + i));
                ribbon(c, i * 5, i == 0 ? SNOW : AIR, new V(0, .2 + rise, 0), flat(0), 1.0 + .5 * burst, t * .5 + i * Math.PI, 300, 5, .42 * left, -rise * .6, -.35, false);
            }
            shock(c, 20, SNOW, .1, .6 + 3.2 * burst, .8 * (1 - span(t, 0, 12)));
            for (int i = 0; i < 5; i++) {
                double h = 2.6 * swell(span(t, 0, 13 + i % 3)), r = .9 + 1.7 * burst;
                V foot = VfxMath.polar(r, i * Math.PI * .4 + .3, 0);
                if (h > .1) c.beam(32 + i, i % 2 == 0 ? GLASS : AIR, foot, foot.mul(1.25).add(new V(0, h, 0)), .1);
            }
            if (t == 0) {
                c.point(Layer.IMPACT, Paint.of(ParticleKind.GUST), new V(0, .5, 0));
                wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 26, .34);
                c.sound(Layer.IMPACT, "entity.breeze.jump", 1f, .8f); c.sound(Layer.IMPACT, "entity.wind_charge.wind_burst", .9f, .9f); c.sound(Layer.IMPACT, "item.elytra.flying", .25f, 1.7f);
            }
        }
    }
    /** Two vanes like those of an arrow on the caster's back and a small whirl under the feet. Phase 1 folds them for the dive, 2 means landed. */
    static final class Vanes extends TrackedEffect {
        /** When the wind throws, when it carries by itself, and how long the caster hangs before a dive. */
        static final int LIFT = 4, UP = 11, TUCK = 3;
        private static final Look[] SLATS = {SNOW, RED, BULL};
        private V before; private double climb, stroke, fold; private int diving = -1;
        Vanes(Anchor body) { super(body, 420, 20); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (before != null) climb = climb * .8 + .2 * Math.clamp((anchor.at().y() - before.y()) * 4, -.6, 1);
            before = anchor.at(); stroke += .24 + .2 * Math.max(0, climb);
            if (anchor.phase > 0 && diving < 0) { diving = age; c.sound(Layer.WARNING, "item.trident.riptide_1", .6f, 1.5f); }
            fold += ((anchor.phase > 0 ? 1 : 0) - fold) * .45;
            boolean landed = anchor.phase == 2;
            double open = pop(span(age, LIFT, LIFT + 9)), flap = Math.sin(stroke) * (.12 + .25 * Math.max(0, climb)) - .8 * (1 - span(age, LIFT, LIFT + 8)), away = landed ? 0 : out(closing), size = Math.max(0, open) * (1 - in(landed ? Math.min(1, closing * 2.2) : closing));
            if (size > .03) for (int s = -1; s <= 1; s += 2) for (int j = 0; j < 3; j++) {
                double a = .78 - j * .5 + flap * (1 - j * .18);
                V spread = new V(s * Math.cos(a), Math.sin(a), -.42).unit(), folded = new V(s * (.16 + .07 * j), 1, -.3 - .08 * j).unit(), way = spread.lerp(folded, fold).unit();
                V root = new V(s * .14, 1.42 - j * .16, -.34);
                // When the time is over the wind takes the slats along like feathers.
                if (away > 0) { root = root.add(new V(s * (.9 + j * .5), .5 - j * .25 - 1.1 * closing, -.5).mul(away)); way = VfxMath.rotate(way, V.FORWARD, s * closing * (2 + j)); }
                double length = (1.7 - j * .3) * size;
                c.model((s < 0 ? 0 : 3) + j, SLATS[j], root.add(way.mul(length * .5)), new V((.46 - .06 * j) * size, length, .045), orient(way, new V(0, .35, -1)));
                if (age % 3 == 0 && j == 0 && closing == 0) c.point(Layer.DECORATION, Paint.dust(PALE, .8f), root.add(way.mul(length)));
            }
            if (closing == 0) for (int i = 0; i < 2; i++) ribbon(c, 6 + i * 3, i == 0 ? GLASS : AIR, new V(0, .02 - i * .22, 0), flat(0), (.72 - i * .2) * Math.min(1, Math.max(.05, open)) * (1 - .5 * fold), age * .42 + i * 2.6, 210, 3, .15, -.12);
            // The dive leaves lines in the air above.
            if (diving >= 0 && closing == 0 && age - diving >= TUCK) for (int i = 0; i < 3; i++) { V at = VfxMath.polar(.75, i * 2.1 + age * .5, 2.2); c.beam(12 + i, i == 0 ? SNOW : AIR, at, at.add(new V(0, 2.2, -1.2)), .07); }
            if (closing > 0 && closing <= .05 && !landed) {
                c.point(Layer.IMPACT, Paint.of(ParticleKind.GUST), new V(0, .2, -.4)); wave(c, Layer.OUTLINE, ParticleKind.CLOUD, new V(0, .1, 0), 18, .26);
                c.sound(Layer.IMPACT, "entity.breeze.slide", .8f, .9f); c.sound(Layer.BODY, "entity.breeze.land", .6f, .8f);
            }
        }
    }
    /** A gate that travels in front of the caster. Seen from behind it is only a thin line around what they aim at. */
    static final class Escort extends TrackedEffect {
        /** Blocks in front of the eye, and how wide each of them is. The far one is wider, for arrows shot in flight drift aside. */
        static final double[] AHEAD = {2.6, 5}, WIDE = {RADIUS, 1.9};
        private final int place; private int seen, kick = -100;
        Escort(Anchor anchor, int place) { super(anchor, 420, 10); this.place = place; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; kick = age; }
            double open = pop(span(age, 3 + place * 3, 13 + place * 3)), hit = Math.max(0, 1 - (age - kick) / 7.0), bye = out(closing), r = WIDE[place] * open * (1 + .07 * hit + .9 * bye), wide = (place == 0 ? .055 + .05 * hit : .075 + .06 * hit) * (1 - in(closing));
            if (open <= .02) return;
            for (int i = 0; i < 2; i++)
                ribbon(c, i * 5, (i + place) % 2 == 0 ? SNOW : AIR, V.ZERO, Quat.axis(V.UP, .1 - .2 * i), r + .06, (place == 0 ? 1 : -1) * (age * .13 + hit * .9) + i * Math.PI, 200, 5, wide, 0, .08, true);
            for (int s = -1; s <= 1; s += 2) c.model(s < 0 ? 10 : 11, RED, new V(0, s * r, 0), (.09 + .07 * hit) * Math.min(1, open) * (1 - bye) + .001, Quat.axis(V.FORWARD, .785 + hit * 2));
            if (age == kick) { c.point(Layer.BODY, Paint.of(ParticleKind.SMALL_GUST), new V(0, -r, 0)); c.sound(Layer.BODY, "entity.breeze.deflect", .3f, 1.35f + place * .3f); }
        }
    }
    /** The caster strikes the ground like an arrow: both gates lie down and run outward, and blades of wind stand up behind them. */
    static final class Landing implements Effect {
        private static final int BLADES = 10, ARROWS = 5;
        private final double radius;
        Landing(double radius) { this.radius = radius; }
        @Override public int duration() { return 34; }
        @Override public int modelBudget() { return 56; }
        @Override public void frame(int age, Canvas c) {
            double run = out(span(age, 0, 9)), left = 1 - in(span(age, 6, 20));
            shock(c, 0, SNOW, .12, radius * (.12 + .88 * run), 1.3 * (1 - span(age, 0, 12)));
            for (int i = 0; i < 2; i++) {
                double lift = i * .45 * swell(span(age, 0, 20));
                ribbon(c, 10 + i * 5, i == 0 ? AIR : SNOW, new V(0, .25 + lift, 0), flat(0).mul(Quat.axis(SIDE, .12 * i * left)), radius * (i == 0 ? .3 + .66 * run : .25 + .4 * run), age * (i == 0 ? .3 : -.45), 300, 5, .32 * left, .1, .12, false);
            }
            // No blade stands straight ahead of the caster.
            for (int i = 0; i < BLADES; i++) {
                double from = 1 + i % 2 * 2.5, up = swell(span(age, from - 1, from + 15)), a = (i + .5) * Math.PI * 2 / BLADES, r = radius * (i % 2 == 0 ? .68 : .95) * (.6 + .4 * run);
                if (up < .04) continue;
                V foot = VfxMath.polar(r, a, -.1), way = VfxMath.polar(.5, a + .9, 1).unit();
                double length = (i % 2 == 0 ? 3.2 : 2) * up;
                c.model(20 + i, i % 2 == 0 ? GLASS : SNOW, foot.add(way.mul(length * .5)), new V(.6 * (.3 + .7 * up), length, .07), orient(way, VfxMath.polar(1, a, 0)));
            }
            // Arrows of the flight come down with the caster and stay in the ground for a moment.
            for (int i = 0; i < ARROWS; i++) {
                double a = i * Math.PI * 2 / ARROWS + .6, t = age - 2 - i % 3 * 2;
                if (t < -2) continue;
                V foot = VfxMath.polar(1.5 + .35 * (i % 2), a, .1), way = VfxMath.polar(-.35, a + .5 * jitter(c.seed(), i), -1).unit();
                double still = 1 - in(span(age, 22 + i, 33));
                if (t >= 0) way = VfxMath.rotate(way, SIDE, Math.sin(t * 2.1) * .14 * Math.exp(-t * .25));
                arrow(c, 32 + i * 4, foot.sub(way.mul(Math.max(0, -t) * 2.4)), way, 1.35 * still, .08 * still, i);
                if (t == 0) { c.soundAt(Layer.BODY, foot, "entity.arrow.hit", .5f, .9f + .08f * i); c.point(Layer.BODY, Paint.textured(ParticleKind.CRUMBLE, "white_terracotta"), foot); }
            }
            if (age != 0) return;
            c.shake(9);
            c.point(Layer.IMPACT, Paint.of(ParticleKind.GUST), new V(0, .4, 0));
            burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, .4, 0), 18, .5);
            wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 34, .11 * radius);
            c.sound(Layer.IMPACT, "entity.wind_charge.wind_burst", 1f, .55f); c.sound(Layer.IMPACT, "entity.breeze.wind_burst", 1f, .7f); c.sound(Layer.IMPACT, "entity.player.big_fall", .8f, .7f);
        }
    }

    /** The breath is held: two thin ribbons turn around the knees until the next shot takes them. */
    static final class Breath extends TrackedEffect {
        Breath(Anchor body, int ticks) { super(body, ticks, 5); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double open = out(span(age, 0, 8)), r = 1.25 - .45 * open + 1.1 * in(closing);
            ribbon(c, 0, GLASS, new V(0, .5, 0), flat(0), r, age * .16, 120, 3, .1 * open * (1 - closing), -.3);
            ribbon(c, 3, AIR, new V(0, .5, 0), flat(0), r, age * .16 + Math.PI, 120, 3, .1 * open * (1 - closing), -.3);
            if (age == 0) c.sound(Layer.BODY, "entity.breeze.idle_ground", .35f, 1.6f);
        }
    }
}
