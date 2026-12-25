package com.customrpg.talents.series.hunter;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * Aura is light with a will: it burns in tall thin tongues, and it takes the shape of hands. Every technique has
 * three sizes, and each size its own material: glass for a tap, emerald for a strong one, white gold for a full one.
 */
final class HunterVfx {
    private HunterVfx() {}
    static final Look LIME = Look.block("lime_stained_glass"), AMBER = Look.block("yellow_stained_glass"), CLEAR = Look.block("white_stained_glass"),
            GLOW = Look.block("verdant_froglight"), SUN = Look.block("ochre_froglight"), EMERALD = Look.block("emerald_block"), GOLD = Look.block("gold_block"),
            ORE = Look.block("raw_gold_block"), DARK = Look.block("green_terracotta"), QUARTZ = Look.block("smooth_quartz"),
            GUM = Look.block("pink_stained_glass"), GUM_DEEP = Look.block("magenta_stained_glass"), GUM_CORE = Look.block("pink_concrete"), GUM_LIGHT = Look.block("pearlescent_froglight"), CARD = Look.block("white_concrete"),
            SPARK = Look.block("sea_lantern"), MINT = Look.block("light_blue_stained_glass");
    static final int GREEN = 0x9CF25A, PALE = 0xFFF1B0, PINK = 0xFF86C8, STATIC = 0xD6FFF2;
    static final V LEFT = new V(1, 0, 0), DOWN = new V(0, -1, 0);
    static final Hand.Skin[] SKIN = {new Hand.Skin(LIME, LIME, AMBER, LIME), new Hand.Skin(EMERALD, GOLD, EMERALD, DARK), new Hand.Skin(QUARTZ, SUN, QUARTZ, GOLD)};
    /** The bright heart, the body and the trim of each size. */
    static final Look[] HEART = {GLOW, GLOW, SUN}, BODY = {LIME, EMERALD, QUARTZ}, TRIM = {AMBER, GOLD, GOLD}, VEIL = {LIME, LIME, AMBER};

    /** Inside a demonstration there is no world, so its anchors already speak the local language. */
    static V seen(Canvas c, boolean staged, V at) { return staged ? at : c.local(at); }
    /** Aura comes in five tempers: calm, wild, hard, charged with current, and sticky. */
    static final int CALM = 0, WILD = 1, HARD = 2, CHARGED = 3, STICKY = 4;
    private static final Look[] SOFT = {Look.glyph("♦", 0x5C9CF25A), Look.glyph("♦", 0x8092F04A), Look.glyph("♦", 0x98FFC93A), Look.glyph("♦", 0x7898E8FF), Look.glyph("♦", 0x90FF78C0)},
            HOT = {Look.glyph("♦", 0xA0E8FFB0), Look.glyph("♦", 0xD8F0FFB4), Look.glyph("♦", 0xF0FFFFF2), Look.glyph("♦", 0xF0FFFFFF), Look.glyph("♦", 0xD8FFD2EC)};
    /** 2 slots. One lick of aura: a soft spindle with a bright heart low in it. Only the side it faces shows it. */
    static void lick(Canvas c, int slot, int temper, V foot, V way, V face, double tall, double wide) {
        if (tall < .05 || wide < .015) return;
        V axis = way.unit();
        Quat turn = orient(axis, face);
        c.model(slot, SOFT[temper], foot.add(axis.mul(tall / 2)), new V(wide * 1.6, tall * 1.7, 1), turn);
        c.model(slot + 1, HOT[temper], foot.add(axis.mul(tall * .38)).add(turn.rotate(new V(0, 0, .02))), new V(wide * .8, tall * 1.15, 1), turn);
    }
    /** 3 slots per ray. Aura bursting around a blow and a little back along it: soft spindles, each around a solid splinter. */
    static void flare(Canvas c, int slot, int temper, Look splinter, V at, V blow, int rays, double size, double t) {
        double grow = out(span(t, 0, 3.5)), fade = in(span(t, 2.5, 10));
        if (t < 0 || fade >= 1) return;
        V axis = blow.unit(), back = axis.mul(-1);
        for (int i = 0; i < rays; i++) {
            double far = size * (.6 + .6 * noise(c.seed(), i + 60)), long_ = far * grow * (1 - .55 * fade) + .02, wide = size * .3 * (1 - fade) + .02;
            V way = around(V.ZERO, axis, 1, i * Math.PI * 2 / rays + .4 * jitter(c.seed(), i + 30)).add(axis.mul(-.28 + .25 * jitter(c.seed(), i + 90))).unit(), foot = at.add(way.mul(size * .1 + far * .55 * fade)), middle = foot.add(way.mul(long_ / 2));
            V large = new V(wide * 1.6, long_ * 1.7, 1);
            c.model(slot + i * 3, SOFT[temper], middle, large, orient(way, back)); c.model(slot + i * 3 + 1, SOFT[temper], middle, large, orient(way, axis));
            c.beam(slot + i * 3 + 2, splinter, foot, foot.add(way.mul(long_ * .72)), .06 * size * (1 - fade) + .004);
        }
    }
    /** 2 slots per lick. What was made of aura goes up in licks. */
    static void evaporate(Canvas c, int slot, int temper, V at, double size, int licks, double t) {
        for (int i = 0; i < licks; i++) {
            double q = span(t, i * .9, 8 + i * .9), life = Math.sqrt(swell(q));
            if (q <= 0 || q >= 1) continue;
            V off = scatter(c.seed(), i + 200).scale(new V(.34, .2, .34)).mul(size), face = VfxMath.polar(1, i * 2.4 + .5, 0);
            lick(c, slot + i * 2, temper, at.add(off).add(new V(0, size * (.75 * q - .2), 0)), new V(.12 * jitter(c.seed(), i), 1, .12 * jitter(c.seed(), i + 9)), face, size * .85 * life, size * .3 * life);
        }
    }
    /** One slot per segment, two arcs. Air torn open around the path of a blow: two blades of it, spinning apart. */
    static void gust(Canvas c, int slot, Look look, V at, V blow, double size, int segments, double turn, double t) {
        double spread = out(span(t, 0, 8)), thin = 1 - in(span(t, 1, 10));
        if (t < 0 || thin <= .02) return;
        V toward = around(V.ZERO, blow, 1, turn + spread * 1.3);
        for (int i = 0; i < 2; i++) crescent(c, slot + i * segments, look, at, blow, toward.mul(i == 0 ? 1 : -1), size * (.45 + .75 * spread), 130, segments, size * .26 * thin);
    }
    /** 2 slots. A crossed cut that opens on a body and closes again. */
    static void nick(Canvas c, int slot, V at, double size, double t, Look look) {
        double long_ = size * pop(span(t, 0, 3)), thin = .07 * size * (1 - span(t, 3, 11));
        if (thin < .004) return;
        for (int i = 0; i < 2; i++) { V way = new V(i == 0 ? .8 : -.8, .5, 0); c.beam(slot + i, look, at.sub(way.mul(long_ / 2)), at.add(way.mul(long_ / 2)), thin); }
    }

    // ---- the aura itself

    /** What the series tells the aura of one player. */
    static final class Breath {
        /** 0 nothing, 1 wrapped, 2 trained, 3 hardened. */
        int step;
        boolean gathering, hushed, vowed;
        /** Count upward: a step was reached, a blow scattered some of it, a technique took all of it. */
        int surges, losses, spends;
    }
    /**
     * Aura around a body: a shell of licks that climb it, tall behind the back and low in front. They show themselves
     * only outward, so whoever wears them never sees one in the way. Spent aura is not gone at once: it rushes
     * into the hand that strikes.
     */
    static final class Aura extends TrackedEffect {
        static final int LIFE = 1200;
        private static final int LICKS = 12, RUSH = 6;
        private static final V FIST = new V(-.62, 1.1, .45);
        private static final double[] TALL = {.5, 1.0, 1.55, 1.75}, WIDE = {.2, .34, .5, .4}, REACH = {.5, .95, 1.3, 1.35}, SPEED = {.02, .022, .04, .06}, SWAY = {.05, .05, .16, .05};
        private final Breath breath;
        private final double[] size = new double[LICKS];
        private double tall, wide, reach, sway, flow, still;
        private int surges, surged = -100, losses, lost = -100, spends, spent = -100, worn;
        @Override public int modelBudget() { return 60; }
        Aura(Anchor anchor, Breath breath) { super(anchor, LIFE, 8); this.breath = breath; surges = breath.surges; losses = breath.losses; spends = breath.spends; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (breath.surges != surges) { surges = breath.surges; surged = age; rise(c); }
            if (breath.losses != losses) { losses = breath.losses; lost = age; c.sound(Layer.BODY, "block.conduit.deactivate", .3f, 1.9f); }
            if (breath.spends != spends) { spends = breath.spends; spent = age; c.sound(Layer.IMPACT, "entity.breeze.inhale", .5f, worn == 2 ? 1.3f : 1.7f); }
            int step = breath.step;
            boolean rushing = age - spent < RUSH, hard = step == 3;
            if (age - spent == RUSH) { Arrays.fill(size, 0); burst(c, Layer.IMPACT, ParticleKind.CRIT, FIST, 6, .2); }
            if (!rushing) {
                worn = Math.max(0, step - 1);
                tall += ((breath.hushed ? 0 : TALL[step]) - tall) * .24; wide += (WIDE[step] - wide) * .24; reach += (REACH[step] - reach) * .2; sway += (SWAY[step] - sway) * .2;
            }
            double flare = Math.max(0, 1 - (age - surged) / 9.0), torn = Math.max(0, 1 - (age - lost) / 8.0), gone = 1 - in(closing), pull = rushing ? in((age - spent + 1.0) / RUSH) : 0;
            still += ((hard && !breath.hushed ? 1 : 0) - still) * .2; flow += SPEED[step] * (breath.gathering ? 1.5 : 1) + .03 * flare;
            for (int i = 0; i < LICKS; i++) {
                if (!rushing) size[i] += ((breath.hushed ? 0 : 1) - size[i]) * .3;
                double time = flow + i * .618, q = time % 1, life = Math.pow(swell(q), .55) * size[i] * gone * (1 - .7 * torn * noise(age / 2, i));
                double a = i * Math.PI / 6 + .3 * jitter((long) time * 31 + i, 1), behind = .5 - .5 * Math.cos(a);
                V out = VfxMath.polar(1, a, 0), side = VfxMath.polar(1, a + Math.PI / 2, 0);
                V way = V.UP.add(out.mul(.1 - .22 * q)).add(side.mul(sway * Math.sin(age * .4 + i * 1.7)));
                V foot = out.scale(new V(1.35, 1, 1)).mul(.4 + .07 * life - .06 * q * q + .1 * flare).add(new V(0, -.05 + reach * q * (.45 + .45 * behind), 0));
                double long_ = tall * (.35 + .65 * life) * (.8 + .4 * noise(9, i)) * (.62 + .65 * behind) * (1 + .5 * flare) * Math.min(1, life * 3), broad = wide * life * (1 + .3 * flare);
                if (rushing) {
                    // The licks nearest to the hand arrive first.
                    double near = Math.clamp(pull * (1.5 - .25 * foot.sub(FIST).length()), 0, 1);
                    way = way.unit().lerp(FIST.sub(foot).unit(), Math.min(1, near * 2)); foot = foot.lerp(FIST, near); long_ *= 1 - .75 * near; broad *= 1 + .5 * near;
                }
                lick(c, i * 2, worn, foot, way, out, long_, broad);
            }
            if (breath.gathering && !breath.hushed) gatherStreams(c, age, worn);
            // Hardened aura is heavy enough to lift what lies around it.
            if (still > .05) for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + .9 + age * .012, high = (.16 + .5 * noise(21, i)) * still + .09 * Math.sin(age * .11 + i * 2);
                c.model(34 + i, i % 2 == 0 ? DARK : EMERALD, VfxMath.polar(1.3 + .25 * noise(22, i), a, high * gone), .16 * still * gone + .01, Quat.axis(scatter(23, i), age * .06 + i));
            }
            // The oath: its words circle the feet for as long as life is low.
            if (breath.vowed && !breath.hushed) runes(c, 48, "oathoath", 0xFFFFD75A, new V(0, .04, 0), 1.2, -age * (breath.gathering ? .09 : .03), .42 * gone);
            if (flare > 0 && !breath.hushed) ring(c, 38, hard ? SUN : AMBER, new V(0, .06, 0), V.UP, .5 + 1.5 * out(1 - flare), 10, .07 * flare + .005, age * .05);
        }
        /** 10 slots. Tongues of light run in over the ground and are swallowed by the body. */
        private static void gatherStreams(Canvas c, int age, int temper) {
            for (int i = 0; i < 5; i++) {
                double time = age * .05 + i * .2, p = time % 1, a = i * 1.257 + (long) time * 2.1 + p * .7;
                V at = VfxMath.polar(2.5 - 2.1 * in(p), a, .05 + .35 * p * p * p), way = VfxMath.polar(-1, a - .35, .1);
                lick(c, 24 + i * 2, temper, at, way, V.UP, 1.25 * swell(p), .34 * swell(p));
            }
            if (age % 3 == 0) for (int i = 0; i < 2; i++) {
                V far = VfxMath.polar(2.2 + noise(age, i), noise(age, i + 5) * 6.28, .1);
                c.point(Layer.BODY, Paint.trail(temper == 2 ? PALE : GREEN, far.mul(-.8).add(new V(0, .8, 0)), 12), far);
            }
            if (age % 22 == 0) c.sound(Layer.BODY, "block.conduit.ambient.short", .55f, temper == 2 ? 1.7f : 1.15f);
        }
        private void rise(Canvas c) {
            int step = breath.step;
            for (int i = 0; i < 10; i++) c.point(Layer.OUTLINE, Paint.trail(step == 3 ? PALE : GREEN, new V(0, .9 + .6 * noise(c.seed(), i), 0), 10 + i % 4), VfxMath.polar(.75, i * .628, .1));
            if (step == 3) { c.sound(Layer.IMPACT, "block.beacon.power_select", .55f, 1.75f); c.sound(Layer.IMPACT, "block.conduit.activate", .6f, 1.6f); }
            else c.sound(Layer.IMPACT, "block.beacon.power_select", .3f, step == 2 ? 1.25f : .9f);
        }
    }

    // ---- cards

    private static final String[] SUIT = {"♠", "♥", "♣", "♦"};
    private static final int[] INK = {0xFF23233A, 0xFFE03058, 0xFF23233A, 0xFFE03058};
    /** 3 slots. One playing card lying across its normal. */
    private static void card(Canvas c, int slot, Look paper, Look sign, V at, V normal, V top, double size) {
        if (size < .03) return;
        V n = normal.unit();
        c.model(slot, paper, at, new V(.66 * size, .03, size), Quat.look(top, n));
        c.model(slot + 1, sign, at.add(n.mul(.02)), .62 * size, Quat.look(n, top));
        c.model(slot + 2, sign, at.sub(n.mul(.02)), .62 * size, Quat.look(n.mul(-1), top));
    }
    /**
     * One volley: the cards open like a fan in the hand, leave it one by one on their own curves, and whoever they
     * meet is left with a thin cut and two halves tumbling down. All of it is one effect, so a volley takes one place
     * on the stage. The phase of a card becomes 1 once the gum has thrown it back.
     */
    static final class Deck implements Effect {
        static final int FIRST = 4, GAP = 2;
        private static final int WAKE = 3, CUT = 12, LIFE = 96;
        private record Cut(V at, V way, boolean bounced, int[] born) {}
        private static final class Flight { final Anchor card; V[] past; int closed = -1; Flight(Anchor card) { this.card = card; } }
        private final Anchor body; private final int cards; private final boolean staged;
        private final Flight[] flights;
        private final List<Cut> cuts = new ArrayList<>();
        /** What the last card does, or null for an ordinary one. */
        final JokerVfx.Trick joker;
        Deck(Anchor body, int cards, boolean staged, JokerVfx.Trick joker) { this.body = body; this.cards = cards; this.staged = staged; this.joker = joker; flights = new Flight[cards]; }
        private boolean trick(int i) { return joker != null && i == cards - 1; }
        private void card(Canvas c, int slot, int i, V at, V normal, V top, double size) {
            if (trick(i)) HunterVfx.card(c, slot, joker.card, Look.glyph(joker.sign, 0xFFFFFFFF), at, normal, top, size * 1.25);
            else HunterVfx.card(c, slot, CARD, Look.glyph(SUIT[i % 4], INK[i % 4]), at, normal, top, size);
        }
        void fly(int i, Anchor card) { flights[i] = new Flight(card); }
        void cut(V at, V way, boolean bounced) { cuts.add(new Cut(at, way, bounced, new int[]{-1})); }
        @Override public int duration() { return LIFE; }
        @Override public V offset() { return body.offset(); }
        @Override public V direction() { return body.direction(); }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public boolean done(int age) {
            if (age <= FIRST + GAP * cards) return false;
            for (Flight flight : flights) if (flight != null && (flight.closed < 0 || age - flight.closed < 2)) return false;
            return cuts.stream().allMatch(cut -> cut.born[0] >= 0 && age - cut.born[0] >= CUT);
        }
        private V way(Canvas c, V at, V way) { return way == null || way.length() < 1e-3 ? V.FORWARD : seen(c, staged, at.add(way.unit())).sub(seen(c, staged, at)); }
        @Override public void frame(int age, Canvas c) {
            double open = pop(span(age, 0, FIRST));
            for (int i = 0; i < cards; i++) {
                if (flights[i] != null) fly(c, i, flights[i], age);
                else if (age <= FIRST + i * GAP) {
                    double turn = (i - (cards - 1) / 2.0) * .42 * open;
                    V top = new V(-Math.sin(turn), Math.cos(turn), -.25).unit();
                    card(c, i * 6, i, new V(-.5, 1.0, .72 + i * .012).add(top.mul(.26)), new V(0, .25, 1), top, .36 * Math.min(1, open + .2));
                }
            }
            for (int i = 0; i < cuts.size(); i++) {
                Cut cut = cuts.get(i);
                if (cut.born[0] < 0) cut.born[0] = age;
                if (age - cut.born[0] < CUT) halves(c, 48 + i * 10, seen(c, staged, cut.at), way(c, cut.at, cut.way), cut.bounced, age - cut.born[0]);
            }
            if (age == 0) c.sound(Layer.WARNING, "item.book.page_turn", .8f, 1.7f);
        }
        private void fly(Canvas c, int i, Flight flight, int age) {
            Anchor card = flight.card;
            if (flight.past == null) { flight.past = new V[WAKE * 2 + 1]; Arrays.fill(flight.past, card.at()); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .3f, 1.75f + .06f * (i % 4)); }
            V[] past = flight.past;
            System.arraycopy(past, 0, past, 1, past.length - 1); past[0] = card.at();
            if (card.ended() && flight.closed < 0) flight.closed = age;
            if (flight.closed >= 0 && age - flight.closed >= 2) return;
            V at = seen(c, staged, card.at());
            Quat along = Quat.look(way(c, card.at(), card.direction()));
            V flat = VfxMath.rotate(V.UP, V.FORWARD, (i % 2 == 0 ? 1 : -1) * (.5 + .3 * (i / 2))), normal = along.rotate(flat), top = along.rotate(VfxMath.rotate(V.FORWARD, flat, age * .95));
            card(c, i * 6, i, at, normal, top, flight.closed < 0 ? .56 : .3);
            // A ribbon along the way it really took. It looks back over even numbers of ticks, or the client would move its parts a tick apart.
            V before = at;
            for (int k = 1; k <= WAKE; k++) {
                V next = seen(c, staged, past[k * 2]), way = next.sub(before);
                if (way.length() > .06) c.model(i * 6 + 2 + k, card.phase > 0 ? k == 1 ? GUM_CORE : GUM : trick(i) ? joker.card : i % 2 == 0 ? k == 1 ? GLOW : LIME : CLEAR, before.lerp(next, .5), new V(.35 - .08 * k, .018, way.length() * 1.05), Quat.look(way, normal));
                before = next;
            }
        }
        /** 10 slots. */
        private static void halves(Canvas c, int slot, V at, V way, boolean bounced, int t) {
            Frame frame = Frame.facing(at, way, 0);
            double small = .3 * (1 - in(span(t, 5, 12)));
            for (int side = -1; side <= 1; side += 2)
                c.model(side < 0 ? slot : slot + 1, CARD, frame.point(new V(side * .09 * t, .09 * t - .022 * t * t, -.07 * t)), new V(small * .6, .025, small), Quat.axis(new V(1, side * .6, .3), t * .5 * side));
            nick(c, slot + 2, at, .85, t, bounced ? GUM : CLEAR);
            if (bounced) ring(c, slot + 4, GUM, at, way, .25 + .5 * out(span(t, 0, 6)), 6, .07 * (1 - span(t, 2, 9)) + .003, 0);
            if (t == 0) { burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 5, .2); c.soundAt(Layer.IMPACT, at, bounced ? "entity.slime.jump_small" : "entity.player.attack.crit", .4f, 1.6f); }
        }
    }

    // ---- the circle

    /** A dome of awareness swells out of the caster, then only its rim stays on the ground, with one slow sweep inside. */
    static final class En implements Effect {
        static final int GROW = 12, SHRINK = 10;
        private static final int RIM = 14;
        private static final int SNAP = 8, CLOSED = 18;
        private final double radius; private final int hold; private final boolean full, staged;
        /** Set to call the circle back: where its owner is. */
        Anchor home;
        private int called = -1;
        En(double radius, int hold, boolean full, boolean staged) { this.radius = radius; this.hold = hold; this.full = full; this.staged = staged; }
        @Override public boolean done(int age) { return called >= 0 && age - called >= CLOSED; }
        @Override public int duration() { return GROW + hold + SHRINK; }
        @Override public double extent() { return Math.min(32, radius + 6); }
        /** How far the front has come; the series feels people with the same curve. */
        static double front(double radius, int age) { return radius * out(span(age, 0, GROW)); }
        @Override public void frame(int age, Canvas c) {
            if (home != null) { if (called < 0) called = age; close(c, age, age - called); return; }
            double gone = in(span(age, GROW + hold, duration())), r = Math.max(.3, front(radius, age) * (1 - gone)), dome = 1 - in(span(age, GROW - 2, GROW + 12));
            Look line = full ? SUN : GLOW, veil = full ? AMBER : LIME;
            double w = .045 + .004 * radius;
            ring(c, 0, veil, new V(0, .06, 0), V.UP, r, RIM, w * 1.5 + .12 * (1 - span(age, GROW, GROW + 8)), age * .012);
            if (dome > .02) for (int m = 0; m < 4; m++) {
                double a = m * Math.PI / 2 + age * .035;
                for (int k = 0; k < 4; k++) c.beam(16 + m * 4 + k, k % 2 == 0 ? line : veil, dome(r, a, k / 4.0), dome(r, a, (k + 1) / 4.0), w * dome);
            }
            if (dome <= .02 && gone < 1) {
                // The sweep: a bent feeler passing over everybody once in a while.
                double a = age * .11;
                for (int k = 0; k < 4; k++) c.beam(42 + k, line, VfxMath.polar(r * (.12 + .22 * k), a - k * .13, .08), VfxMath.polar(r * (.12 + .22 * (k + 1)), a - (k + 1) * .13, .08), w * (1 - gone) * out(span(age, GROW + 12, GROW + 20)));
            }
            if (age < GROW && age % 2 == 0) circle(c, Layer.OUTLINE, Paint.dust(full ? PALE : GREEN, 1.2f), new V(0, .15, 0), V.UP, r, 26, age);
            if (age == 0) { c.sound(Layer.IMPACT, "block.conduit.activate", .8f, 1.5f); c.sound(Layer.BODY, "block.beacon.activate", .4f, 1.8f); }
            if (age == GROW + hold) c.sound(Layer.BODY, "block.conduit.deactivate", .5f, 1.5f);
        }
        /** The rim races home over the ground, pulls the grass flat behind it and is swallowed by the feet. */
        private void close(Canvas c, int age, int t) {
            V feet = seen(c, staged, home.at());
            double run = in(span(t, 0, SNAP)), r = radius * (1 - run) + .42, thin = 1 - in(span(t, SNAP, CLOSED)), w = .07 + .1 * run;
            V middle = V.ZERO.lerp(feet, run).add(new V(0, .08, 0));
            ring(c, 0, full ? SUN : GLOW, middle, V.UP, r + (t < SNAP ? 0 : 1.1 * out(span(t, SNAP, CLOSED))), RIM, w * thin + .004, age * .012);
            // Hooks of light on the rim, all bent toward the one who calls.
            if (t < SNAP + 2) for (int i = 0; i < 9; i++) {
                double a = i * Math.PI * 2 / 9 + age * .012, back = 1 - run;
                V at = middle.add(VfxMath.polar(r, a, .05)), tail = middle.add(VfxMath.polar(r + .5 + 1.7 * swell(span(t, 0, SNAP + 2)), a + .1, .05)), tip = at.lerp(feet, .16).add(new V(0, .3 + .35 * back, 0));
                c.beam(16 + i * 2, full ? AMBER : LIME, tail, at, .1); c.beam(17 + i * 2, full ? GOLD : EMERALD, at, tip, .12);
            }
            if (t >= SNAP - 1) flare(c, 36, full ? HARD : WILD, full ? SUN : GLOW, feet.add(new V(0, .25, 0)), V.UP, 4, .8, t - SNAP + 1);
            if (t == 0) { c.sound(Layer.IMPACT, "entity.breeze.inhale", .9f, 1); c.sound(Layer.IMPACT, "entity.fishing_bobber.retrieve", .7f, .7f); }
            if (t == SNAP) { c.soundAt(Layer.IMPACT, feet, "block.conduit.activate", .7f, 1.8f); c.soundAt(Layer.IMPACT, feet, "block.beacon.power_select", .5f, 1.5f); }
        }
        private static V dome(double r, double a, double share) { double e = share * Math.PI / 2; return VfxMath.polar(r * Math.cos(e), a, .05 + r * .62 * Math.sin(e)); }
    }
    /** An open eye above everybody the circle has felt. It shows through walls: feeling needs no sight. */
    static void felt(Canvas c, MarkField.Spot spot, int age) {
        double open = pop(span(spot.since, 0, 6)) * Math.min(1, spot.left * 8), turn = age * .07, high = spot.height + .55 + .05 * Math.sin(age * .12);
        V across = VfxMath.polar(1, turn, 0);
        Look lid = GLOW.glow(GREEN);
        for (int i = 0; i < 4; i++) {
            double side = i < 2 ? -1 : 1, lidUp = (i % 2 == 0 ? 1 : -1) * .22 * open;
            c.beam(i, lid, new V(0, high, 0).add(across.mul(side * .42 * open)), new V(0, high + lidUp, 0).add(across.mul(side * .03)), .07 * open + .004);
        }
        c.model(4, EMERALD.glow(GREEN), new V(0, high, 0), .18 * open + .004, Quat.axis(new V(1, 1, 0), age * .12));
        // The wave that touched it runs off as a ring.
        if (spot.since < 10) ring(c, 5, AMBER, new V(0, .1, 0), V.UP, spot.width * .5 + .9 * out(spot.since / 10.0), 6, .07 * (1 - spot.since / 10.0) + .004, 0);
        if (spot.since == 0) c.soundAt(Layer.IMPACT, V.UP, "block.amethyst_block.chime", .7f, 1f + .5f * (float) noise(spot.seed, 1));
    }

    // ---- godspeed

    static final Hand.Skin LIVE = new Hand.Skin(MINT, SPARK, MINT, SPARK);
    /** The way that was skipped: light still jumping along it, and footprints that catch up with it. Local +z runs to the goal. */
    static final class Step implements Effect {
        private final double length;
        Step(double length) { this.length = length; }
        @Override public int duration() { return 18; }
        @Override public double extent() { return length + 6; }
        @Override public void frame(int age, Canvas c) {
            double bright = 1 - in(span(age, 2, 12)), far = length * out(span(age, 0, 2) * .5 + .5);
            if (bright > .02) {
                path(c, 0, SPARK, VfxMath.jagged(new V(0, .9, .2), new V(0, .95, far), 7, .5, c.seed() + age / 2), .1 * bright);
                path(c, 8, MINT, VfxMath.jagged(new V(.15, .35, .2), new V(-.1, 1.25, far), 5, .8, c.seed() + 9 + age / 2), .05 * bright);
            }
            // What is left where the body stood: three slivers already leaning after it.
            double left = 1 - in(span(age, 1, 9));
            if (left > .02) for (int i = -1; i <= 1; i++) c.beam(15 + i, i == 0 ? SPARK : MINT, new V(i * .24, .05, -.1), new V(i * .13, 1.65 - Math.abs(i) * .3, .5 + .5 * (1 - left)), .13 * left);
            int steps = Math.min(5, (int) (length / 1.4));
            for (int i = 0; i < steps; i++) {
                double s = age - i * .6, size = .55 * pop(span(s, 0, 3)) * (1 - in(span(s, 5, 13)));
                if (size > .02) print(c, 20 + i * 2, new V(i % 2 == 0 ? .17 : -.17, .05, .5 + i * length / steps), size, c.seed() + i);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.breeze.jump", .8f, 1.7f); c.sound(Layer.IMPACT, "item.trident.riptide_1", .5f, 1.9f); }
        }
    }
    /** 2 slots. A spark pressed into the ground by a foot. */
    private static void print(Canvas c, int slot, V at, double size, long seed) {
        for (int i = 0; i < 2; i++) { V way = VfxMath.polar(size / 2, noise(seed, 5) * 3 + i * 1.3, 0); c.beam(slot + i, i == 0 ? SPARK : MINT, at.sub(way), at.add(way), .07 * size + .004); }
    }
    /** A palm full of current. It lands, and what it carries jumps on to the neighbours. */
    static final class Jolt implements Effect {
        private final List<V> next; private final double size;
        /** Neighbours in local space. */
        Jolt(double size, List<V> next) { this.size = size; this.next = next; }
        @Override public int duration() { return 12; }
        @Override public void frame(int age, Canvas c) {
            // The palm is between the eyes and the enemy, so it is gone first; the current outlasts it.
            double spread = out(span(age, 0, 3)), gone = 1 - in(span(age, 3, 11)), palm = 1 - smooth(span(age, 2, 7));
            Hand.draw(c, 0, LIVE, new V(0, 0, -.25 + .3 * spread), V.UP, V.FORWARD, size * (1 + .2 * spread) * palm, -.08, .14 + .3 * spread, 1);
            for (int i = 0; i < 5; i++) {
                V out = around(V.ZERO, V.FORWARD, 1, i * 1.257 + .4), mid = out.mul(size * (.5 + .3 * spread)).add(new V(0, 0, .1 * jitter(age / 2, i)));
                c.beam(12 + i, i % 2 == 0 ? SPARK : MINT, mid, mid.add(out.mul(size * .7 * spread)).add(new V(jitter(age / 2, i + 9) * .2, jitter(age / 2, i + 19) * .2, 0)), .08 * size * gone + .004);
            }
            for (int i = 0; i < Math.min(5, next.size()); i++) path(c, 18 + i * 4, i % 2 == 0 ? SPARK : MINT, VfxMath.jagged(V.ZERO, next.get(i), 4, .45, c.seed() + i * 7L + age / 2), .09 * (1 - span(age, 3, 11)) + .004);
            if (age == 0) {
                burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, V.ZERO, 14, .35);
                c.sound(Layer.IMPACT, "entity.player.attack.knockback", .9f, 1.4f); c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", .35f, 1.9f); c.sound(Layer.IMPACT, "block.copper_bulb.turn_on", .8f, 1.6f);
            }
        }
    }
    /** A body that runs on current: arcs jump over it, every step leaves a spark, and the blows it can still answer circle it as beads. The anchor's value counts them. */
    static final class Quick extends TrackedEffect {
        private static final int STEPS = 6;
        private final int answers; private final boolean staged;
        private final V[] steps = new V[STEPS]; private final int[] made = new int[STEPS];
        private V last; private int count;
        Quick(Anchor body, int answers, int ticks, boolean staged) { super(body, ticks, 8); this.answers = answers; this.staged = staged; anchor.value = answers; }
        @Override public double extent() { return 26; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double gone = 1 - in(closing);
            for (int i = 0; i < 4; i++) {
                long beat = c.seed() + (age + i) / 3 * 13L + i;
                if (noise(beat, 1) < .3) continue;
                double a = noise(beat, 2) * 6.28, low = .1 + .8 * noise(beat, 3);
                V from = VfxMath.polar(.42, a, low), to = VfxMath.polar(.46, a + 1.1 + noise(beat, 4), low + .35 * jitter(beat, 5) + .1), out = VfxMath.polar(.68, a + .7, (from.y() + to.y()) / 2 + .15 * jitter(beat, 6));
                c.beam(i * 2, i % 2 == 0 ? SPARK : MINT, from, out, .045 * gone + .003); c.beam(i * 2 + 1, i % 2 == 0 ? SPARK : MINT, out, to, .035 * gone + .003);
            }
            int left = (int) Math.round(anchor.value);
            for (int i = 0; i < answers; i++) {
                if (i >= left) continue;
                double a = age * .17 + i * Math.PI * 2 / answers, y = .8 + .1 * Math.sin(age * .2 + i * 2);
                V at = VfxMath.polar(1.25, a, y), tail = VfxMath.polar(1.22, a - .42, y - .05);
                double size = pop(span(age, i, i + 5)) * gone;
                c.model(8 + i * 2, SPARK, at, .17 * size, Quat.axis(new V(1, 1, 0), age * .3 + i)); c.beam(9 + i * 2, MINT, tail, at, .07 * size + .003);
            }
            V here = staged ? anchor.offset() : c.origin();
            if (last == null || here.sub(last).length() > 1.05) { steps[count % STEPS] = here; made[count % STEPS] = age; count++; last = here; if (age > 0) c.sound(Layer.DECORATION, "block.copper_bulb.turn_on", .2f, 1.9f); }
            for (int i = 0; i < STEPS; i++) {
                if (steps[i] == null) continue;
                double s = age - made[i], size = .5 * pop(span(s, 0, 3)) * (1 - in(span(s, 5, 16))) * gone;
                if (size > .02) print(c, 20 + i * 2, (staged ? steps[i].sub(anchor.offset()) : c.local(steps[i])).add(new V(i % 2 == 0 ? .16 : -.16, .05, 0)), size, made[i]);
            }
            if (age % 5 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.ELECTRIC), VfxMath.polar(.5, age, .3 + .7 * noise(age, 1)));
            if (age % 34 == 4) c.sound(Layer.BODY, "block.beacon.ambient", .4f, 1.9f);
        }
    }
    /** The body answered before the mind did: an arc to the attacker with an open hand at its end. Local +z points at them. */
    static final class Reflex implements Effect {
        private final double distance;
        Reflex(double distance) { this.distance = Math.max(.8, distance); }
        @Override public int duration() { return 11; }
        @Override public double extent() { return distance + 5; }
        @Override public void frame(int age, Canvas c) {
            double go = out(span(age, 0, 3)), gone = 1 - in(span(age, 4, 11)), reach = distance - .45;
            V at = new V(0, 1.05, .4 + (reach - .4) * go);
            Hand.draw(c, 0, LIVE, at, new V(0, 1, -.1), V.FORWARD, .85 * pop(span(age, 0, 3)) * gone, -.05, .22, 1);
            path(c, 12, SPARK, VfxMath.jagged(new V(-.2, 1, .1), at.sub(new V(0, 0, .12)), 6, .12 + .03 * distance, c.seed() + age / 2), .07 * gone + .003);
            flare(c, 18, CHARGED, SPARK, at.add(new V(0, 0, .1)), V.FORWARD, 5, .95, age - 3);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.breeze.deflect", .8f, 1.5f); c.sound(Layer.IMPACT, "entity.lightning_bolt.impact", .25f, 2); }
            if (age == 3) burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, at, 10, .3);
        }
    }

    // ---- what happens by itself

    /** The aura a body wears grows hard for a moment where it is struck. Local +z points at the attacker. */
    static final class Ward implements Effect {
        private final int step;
        Ward(int step) { this.step = step; }
        @Override public int duration() { return 10; }
        @Override public void frame(int age, Canvas c) {
            int plates = 3 + step * 2;
            for (int i = 0; i < plates; i++) {
                double side = i - (plates - 1) / 2.0, a = side * .3, up = pop(span(age, Math.abs(side) * .6, 3 + Math.abs(side) * .6)) * (1 - in(span(age, 5, 10))), tall = (1.15 - .13 * Math.abs(side)) * up;
                if (tall < .03) continue;
                V out = VfxMath.polar(1, a, 0), way = V.UP.add(out.mul(.18)).unit();
                c.model(i, i % 2 == 0 ? step == 3 ? CLEAR : LIME : AMBER, out.mul(.98).add(new V(0, .1 + tall / 2, 0)), new V(.3, tall, .05), orient(way, out));
            }
            if (age == 0) c.sound(Layer.IMPACT, "block.conduit.attack.target", .5f, 1.7f);
        }
    }
    /** Every sign of life is drawn in: a ring that closes, and slivers sinking into the ground. */
    static final class Hush implements Effect {
        @Override public int duration() { return 16; }
        @Override public void frame(int age, Canvas c) {
            double close = smooth(span(age, 0, 13)), thin = 1 - in(span(age, 8, 16));
            ring(c, 0, LIME, new V(0, .05, 0), V.UP, 1.7 - 1.45 * close, 12, .06 * thin + .003, age * .09);
            for (int i = 0; i < 6; i++) {
                double a = i * 1.047 + .4 + age * .09, tall = (.9 + .4 * noise(c.seed(), i)) * (1 - in(span(age, i * .5, 11 + i * .5)));
                if (tall > .03) c.beam(12 + i, i % 2 == 0 ? GLOW : LIME, VfxMath.polar(1.6 - 1.3 * close, a, 0), VfxMath.polar(1.5 - 1.3 * close, a + .2, tall), .06 * thin);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.conduit.deactivate", .6f, 1.2f); c.sound(Layer.BODY, "block.beacon.deactivate", .35f, 1.7f); }
        }
    }
}
