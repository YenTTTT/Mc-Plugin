package com.customrpg.talents.series.storm;

import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;
import java.util.function.IntSupplier;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * All lightning of one cast. The combat clock adds a wire at the moment it strikes; every wire flickers, burns out
 * and disappears on its own, and its ends stay on the bodies it joins, so it shrinks while it pulls them together.
 */
final class Current implements Effect {
    /** Ticks an arc needs from body to body. */
    static final int TRAVEL = 2;
    /** Slots of one wire: two shapes of 26, then the star, two crawls of 8 and the scar. */
    private static final int PLACES = 12, SLOTS = 82, STAR = 52, CRAWL = 57, SCAR = 73;
    private enum Kind {
        LEAP(TRAVEL + 14), SNAP(16), FALL(26), EARTH(24), APART(9);
        final int life;
        Kind(int life) { this.life = life; }
    }
    private static final class Wire {
        final Kind kind; final Anchor from, to; final Pole start, end; final double strength;
        int born = -1, place, steps = 3, met = -1; V way; long seed;
        Wire(Kind kind, Anchor from, Anchor to, Pole start, Pole end, double strength) { this.kind = kind; this.from = from; this.to = to; this.start = start; this.end = end; this.strength = strength; }
        /** Models it cannot do without. */
        int least() { return kind == Kind.APART ? 10 : steps; }
        int most(double far) { return (int) switch (kind) { case LEAP -> Math.clamp(Math.round(far * 1.3) + 2, 5, 10); case SNAP -> Math.clamp(Math.round(far * 1.4) + 3, 5, 10); case FALL -> Math.clamp(Math.round(far * .9) + 1, 4, 9); case EARTH -> 4; case APART -> 3; }; }
    }
    private final List<Wire> wires = new ArrayList<>();
    private final BitSet taken = new BitSet(PLACES);
    private final int patience;
    private final IntSupplier left;
    private final boolean staged;
    private int last, count, room, spare, used;

    /** Stays open for this many idle ticks after its last wire. Left says how many models its wires may use together at the moment. */
    Current(int patience, IntSupplier left) { this(patience, left, false); }
    private Current(int patience, IntSupplier left, boolean staged) { this.patience = patience; this.left = left; this.staged = staged; }
    /** For demonstrations: the anchors already live in the space of the stage, and other effects share the models. */
    static Current staged(int room) { return new Current(400, () -> room, true); }
    /** Models it showed in its last frame. */
    int used() { return used; }

    /** An arc that leaps high from one body to the next. It arrives after TRAVEL ticks. */
    void leap(Anchor from, Anchor to, Pole pole) { wires.add(new Wire(Kind.LEAP, from, to, pole, pole, 1)); }
    /** The same arc from the hand of the caster: it starts as a thread, so it does not cover the caster's own view. */
    void cast(Anchor hand, Anchor to, Pole pole) { wires.add(new Wire(Kind.LEAP, hand, to, pole, pole, 0)); }
    /** A bolt out of a cloud, in the colour of the sign it brings. */
    void fall(Anchor cloud, Anchor to, Pole pole, double strength) { wires.add(new Wire(Kind.FALL, cloud, to, pole, pole, strength)); }
    /** Two opposite charges meet. Strength is how much charge is in it. */
    void snap(Anchor from, Anchor to, Pole start, double strength) { wires.add(new Wire(Kind.SNAP, from, to, start, start.other(), strength)); }
    /** A charge finds no partner and goes into the ground. */
    void earth(Anchor from, Anchor ground, Pole pole, double strength) { wires.add(new Wire(Kind.EARTH, from, ground, pole, pole, strength)); }
    /** Two equal charges push each other away. */
    void apart(Anchor a, Anchor b, Pole pole) { wires.add(new Wire(Kind.APART, a, b, pole, pole, 1)); }

    @Override public int duration() { return 400; }
    @Override public double extent() { return 32; }
    @Override public int modelBudget() { return 64; }
    @Override public boolean done(int age) { return wires.isEmpty() && age - last > patience; }
    @Override public void frame(int age, Canvas c) {
        wires.removeIf(wire -> wire.born >= 0 && age - wire.born >= wire.kind.life && release(wire));
        // However crowded it is, two thin bolts that have just struck always fit. Those that only glow give way.
        room = Math.clamp(left.getAsInt(), wires.isEmpty() || fading(wires.getLast(), age) ? 0 : 12, 62);
        while (!wires.isEmpty() && free() < 0 && fading(wires.getFirst(), age)) release(wires.removeFirst());
        begin(age, c);
        // All wires share one budget. Each keeps its channel; the youngest gets its glow, branches and sparks first.
        spare = free();
        boolean heard = false;
        for (Wire wire : wires.reversed()) {
            V a = at(c, wire.from), b = at(c, wire.to);
            if (a.length() > 30 || b.length() > 30) continue;
            int t = age - wire.born, slot = wire.place * SLOTS;
            boolean loud = !heard && t == (wire.kind == Kind.LEAP ? TRAVEL : 0);
            switch (wire.kind) {
                case LEAP -> leap(c, wire, a, b, t - TRAVEL, slot, loud);
                case SNAP -> snap(c, wire, a, b, t, slot, loud);
                case FALL -> fall(c, wire, a, b, t, slot, loud);
                case EARTH -> earth(c, wire, a, b, t, slot, loud);
                case APART -> apart(c, wire, a, b, t, slot, loud);
            }
            heard |= loud;
        }
        used = room - spare;
    }
    private V at(Canvas c, Anchor anchor) { return staged ? anchor.at() : c.local(anchor.at()); }
    private static boolean fading(Wire wire, int age) { return wire.born >= 0 && age - wire.born >= 6; }
    private boolean release(Wire wire) { taken.clear(wire.place); return true; }
    /** New wires get a place and as many corners as fit. When nothing fits any more the oldest wire goes out early. */
    private void begin(int age, Canvas c) {
        List<Wire> fresh = wires.stream().filter(wire -> wire.born < 0).limit(PLACES).toList();
        if (fresh.isEmpty()) return;
        wires.removeIf(wire -> wire.born < 0);
        int open = fresh.size();
        for (Wire wire : fresh) {
            while (!wires.isEmpty() && (wires.size() >= PLACES || free() < wire.least() * open)) release(wires.removeFirst());
            int share = free() / open--;
            wire.way = at(c, wire.to).sub(at(c, wire.from));
            if (wire.kind != Kind.APART) wire.steps = Math.clamp(share, 3, wire.most(wire.way.length()));
            if (wire.least() > free()) continue;
            wire.place = taken.nextClearBit(0); taken.set(wire.place);
            wire.born = last = age; wire.seed = c.seed() + 977L * ++count;
            wires.add(wire);
        }
    }
    private int free() { int free = room; for (Wire wire : wires) free -= wire.least(); return free; }
    private boolean pay(int models) { if (spare < models) return false; spare -= models; return true; }

    /** The channel of a wire with as much glow and as many branches as the budget allows. */
    private void channel(Canvas c, Wire wire, int slot, List<V> way, double reach, double width, double taper, Volt.Beat beat, int forks) {
        int own = slot + beat.shape() * 26, steps = way.size() - 1;
        Volt.bolt(c, own, way, reach, width, taper, wire.start, wire.end, beat, beat.gone() == 0 && pay(steps), wire.seed);
        double far = way.getLast().sub(way.getFirst()).length();
        if (reach == 1 && beat.gone() < .3) for (int i = 0; i < forks; i++) {
            int corner = 1 + (int) ((steps - 1) * (i + .5) / forks);
            if (corner < steps && pay(3)) Volt.fork(c, own + 20 + i * 3, way, corner, Math.min(2.4, far * .3), width * (beat.hot() ? 1 : .6), (corner * 2 <= steps ? wire.start : wire.end).bright, wire.seed + beat.shape() * 13L + i);
        }
    }

    private void leap(Canvas c, Wire wire, V a, V b, int t, int slot, boolean loud) {
        Pole pole = wire.start;
        Volt.Beat beat = Volt.beat(Math.max(0, t), 14);
        double far = b.sub(a).length();
        boolean hand = wire.strength == 0;
        List<V> way = Volt.path(a, b, wire.steps, .85, hand ? .1 : .2 + .12 * far, wire.seed + beat.shape());
        // Models can only move every second tick, so a growing arc gains whole pieces instead of stretching one.
        double reach = t >= 0 ? 1 : t == -TRAVEL ? .4 : .75;
        channel(c, wire, slot, way, reach, hand ? .05 : .11, hand ? -1.4 : .25, beat, far > 2.5 ? 1 : 0);
        if (t < 0) { c.point(Layer.OUTLINE, Paint.of(ParticleKind.ELECTRIC), way.get((int) (reach * (way.size() - 1)))); return; }
        if (t < 6 && pay(5)) Volt.star(c, slot + STAR, b, .5, 5, t / 6.0, pole.bright, wire.seed);
        if (t < 8 && pay(4)) Volt.crawl(c, slot + CRAWL + t / 2 % 2 * 4, feet(wire.to, b), tall(wire.to), tall(wire.to) * .2, t / 8.0, pole.bright, wire.seed + t / 2);
        if (t > 0) return;
        sparks(c, b, pole, 5);
        if (!loud) return;
        c.soundAt(Layer.IMPACT, b, "entity.lightning_bolt.impact", .32f, 1.75f);
        c.soundAt(Layer.BODY, b, "item.axe.scrape", .5f, pole == Pole.PLUS ? 1.9f : 1.5f);
    }

    /** Each side brings its own colour; where they meet in the middle a star breaks out, and once more when the bodies clap together. */
    private void snap(Canvas c, Wire wire, V a, V b, int t, int slot, boolean loud) {
        double far = b.sub(a).length(), power = .75 + .25 * wire.strength / 3;
        Volt.Beat beat = Volt.beat(t, 16);
        List<V> way = Volt.path(a, b, wire.steps, .85, Math.max(.12 * far, 1 - .35 * far), wire.seed + beat.shape());
        channel(c, wire, slot, way, 1, .15 * power, 0, beat, far > 2.5 ? 2 : 0);
        V middle = way.get(wire.steps / 2).lerp(way.get((wire.steps + 1) / 2), .5);
        if (t < 6 && pay(5)) Volt.star(c, slot + STAR, middle, .7 * power, 5, t / 6.0, wire.end.bright, wire.seed);
        if (t >= 6 && wire.met < 0 && wire.way.length() > 2.2 && far < 1.6) {
            wire.met = t;
            sparks(c, middle, wire.start, 4); sparks(c, middle, wire.end, 4);
            c.soundAt(Layer.BODY, middle, "block.copper.hit", .9f, .6f); c.soundAt(Layer.BODY, middle, "block.anvil.land", .16f, 1.9f);
        }
        if (wire.met >= 0 && t - wire.met < 7 && pay(6)) clap(c, slot + SCAR, wire, middle, (t - wire.met) / 7.0);
        if (t < 8 && wire.met < 0 && pay(8)) {
            Volt.crawl(c, slot + CRAWL + t / 2 % 2 * 4, feet(wire.from, a), tall(wire.from), tall(wire.from) * .2, t / 8.0, wire.start.bright, wire.seed + t / 2);
            Volt.crawl(c, slot + CRAWL + 8 + t / 2 % 2 * 4, feet(wire.to, b), tall(wire.to), tall(wire.to) * .2, t / 8.0, wire.end.bright, wire.seed + t / 2 + 9);
        }
        if (t > 0) return;
        sparks(c, a, wire.start, 6); sparks(c, b, wire.end, 6);
        if (!loud) return;
        c.soundAt(Layer.IMPACT, a, "entity.lightning_bolt.impact", .5f, 1.45f);
        c.soundAt(Layer.BODY, b, "block.copper.break", .7f, .7f);
        c.soundAt(Layer.BODY, b, "entity.firework_rocket.twinkle", .35f, 1.8f);
    }

    /** Rays burst out of the seam between two bodies, up and to both sides, each leaning back to where its colour came from. */
    private static void clap(Canvas c, int slot, Wire wire, V at, double progress) {
        V along = wire.way.scale(new V(1, 0, 1)).unit(), side = along.cross(V.UP);
        for (int i = 0; i < 6; i++) {
            double a = Math.PI / 2 + (i / 2 - 1) * 1.15 + .2 * jitter(wire.seed, i + 400), far = (i / 2 == 1 ? 1.7 : 1.3) * (.5 + .5 * out(span(progress, 0, .4)));
            V ray = side.mul(Math.cos(a)).add(new V(0, Math.sin(a), 0)).add(along.mul((i % 2 == 0 ? -.7 : .7) + .2 * jitter(wire.seed, i + 410))).unit();
            c.beam(slot + i, progress < .25 ? Volt.WHITE : (i % 2 == 0 ? wire.start : wire.end).bright, at.add(ray.mul(.35 + .9 * out(progress))), at.add(ray.mul(far)), .13 * (1 - progress));
        }
    }

    private void fall(Canvas c, Wire wire, V a, V b, int t, int slot, boolean loud) {
        Pole pole = wire.start;
        double power = .7 + .3 * wire.strength / 3;
        Volt.Beat beat = Volt.beat(t, 17);
        channel(c, wire, slot, Volt.path(a, b, wire.steps, .7, 0, wire.seed + beat.shape()), 1, .17 * power, .25, beat, 2);
        if (t < 6 && pay(5)) Volt.star(c, slot + STAR, b, .8 * power, 5, t / 6.0, pole.bright, wire.seed);
        if (pay(9)) Volt.scar(c, slot + SCAR, feet(wire.to, b), 1.5 * power, 3, .13 * power, t, 26, pole, wire.seed);
        if (t < 8 && pay(4)) Volt.crawl(c, slot + CRAWL + t / 2 % 2 * 4, feet(wire.to, b), tall(wire.to), tall(wire.to) * .2, t / 8.0, pole.bright, wire.seed + t / 2);
        if (t > 0) return;
        sparks(c, b, pole, 6);
        if (!loud) return;
        c.soundAt(Layer.IMPACT, b, "entity.lightning_bolt.impact", .6f, 1.1f);
        c.soundAt(Layer.BODY, b, "item.trident.thunder", .3f, 1.5f);
    }

    private void earth(Canvas c, Wire wire, V a, V b, int t, int slot, boolean loud) {
        Pole pole = wire.start;
        double power = .7 + .3 * wire.strength / 3;
        Volt.Beat beat = Volt.beat(t, 13);
        channel(c, wire, slot, Volt.path(a, b, wire.steps, .8, .35, wire.seed + beat.shape()), 1, .15 * power, .2, beat, 1);
        if (pay(9)) Volt.scar(c, slot + SCAR, b, 1.4 * power, 3, .12 * power, t, 24, pole, wire.seed);
        if (t < 6 && pay(5)) Volt.star(c, slot + STAR, a, .65 * power, 5, t / 6.0, pole.bright, wire.seed);
        if (t < 8 && pay(4)) Volt.crawl(c, slot + CRAWL + t / 2 % 2 * 4, feet(wire.from, a), tall(wire.from), tall(wire.from) * .2, t / 8.0, pole.bright, wire.seed + t / 2);
        if (t > 0) return;
        sparks(c, a, pole, 5); sparks(c, b, pole, 5);
        if (!loud) return;
        c.soundAt(Layer.IMPACT, b, "entity.lightning_bolt.impact", .45f, 1.25f);
        c.soundAt(Layer.BODY, b, "block.copper_bulb.turn_off", .8f, .7f);
    }
    /** A wire that ends on a body learns its height from the anchor's value. */
    private static double tall(Anchor body) { return body.value > 0 ? body.value : 1.8; }
    private static V feet(Anchor body, V chest) { return chest.sub(new V(0, tall(body) * .55, 0)); }

    /** Field lines of two equal poles: two arcs that turn their backs on each other. */
    private void apart(Canvas c, Wire wire, V a, V b, int t, int slot, boolean loud) {
        V middle = a.lerp(b, .5), way = b.sub(a).scale(new V(1, 0, 1));
        way = way.length() < .05 ? V.FORWARD : way.unit();
        double part = .12 + .5 * out(t / 8.0), width = .16 * (1 - in(t / 9.0));
        for (int side = -1; side <= 1; side += 2)
            crescent(c, slot + (side < 0 ? 0 : 8), wire.start.bright, middle.add(way.mul(side * (part + .9))), way.cross(V.UP), way.mul(-side), .9, 95, 5, width);
        if (loud) c.soundAt(Layer.BODY, middle, "block.copper_bulb.turn_on", .7f, .6f);
    }

    /** Small stars of the right colour, thrown out of a body. */
    private static void sparks(Canvas c, V at, Pole pole, int count) {
        ParticleKind kind = pole == Pole.PLUS ? ParticleKind.WAX_ON : ParticleKind.WAX_OFF;
        for (int i = 0; i < count; i++) c.point(Layer.BODY, Paint.moving(i % 2 == 0 ? kind : ParticleKind.ELECTRIC, scatter(c.seed(), i), .35 + .3 * noise(c.seed(), i)), at);
    }
}
