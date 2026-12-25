package com.customrpg.talents.series.storm;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Everything that shows a sign: on enemies, on the caster, and the moment when all of them turn over. */
final class SignVfx {
    private SignVfx() {}
    private static final V SIDE = new V(1, 0, 0);

    /** One charged enemy as the effect sees it. The combat clock writes it. */
    static final class Sign {
        final long seed;
        V at = V.ZERO; double height = 1.8, width = .6;
        Pole pole = Pole.PLUS; int count;
        /** 1 when fresh, 0 when about to run out. */
        double left = 1;
        /** Ticks since the charge last grew. */
        int since = 20;
        /** How many signs of other players already stand over the same head. */
        int row;
        /** The enemy this charge would jump to now, or null. */
        Sign partner;
        private int place = -1, heard;
        Sign(long seed) { this.seed = seed; }
        Sign at(V at, Pole pole, int count) { this.at = at; this.pole = pole; this.count = count; return this; }
        private int models(int shown) { return pole == Pole.PLUS ? shown * 2 : shown; }
        private double size() { return SignVfx.size(width); }
    }
    /** How large a sign is over a body of this width. */
    static double size(double width) { return Math.clamp(.22 + width * .36, .4, .95); }
    /**
     * The charges of one player: each circles over its enemy's head as a plus or a minus, turned to the caster.
     * Opposite signs in reach of each other lean over, tremble, and now and then a thread jumps between them.
     */
    static final class Signs implements Effect {
        private static final int SLOTS = 24, PLACES = 40, CRAWL = 6, THREAD = 14, MOST = 44;
        private final Anchor anchor; private final List<Sign> signs; private final V eye;
        private final BitSet taken = new BitSet(PLACES);
        private final Map<Sign, Integer> places = new IdentityHashMap<>();
        private int spare = MOST;
        Signs(Anchor anchor, List<Sign> signs) { this(anchor, signs, null); }
        /** Models it showed in its last frame. */
        int used() { return MOST - spare; }
        /** For demonstrations: the signs already live in the space of the stage and turn to this point. */
        Signs(Anchor anchor, List<Sign> signs, V eye) { this.anchor = anchor; this.signs = signs; this.eye = eye; }
        @Override public int duration() { return VfxRuntime.MAX_DURATION; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public V offset() { return anchor.offset(); }
        @Override public V direction() { return eye == null ? V.FORWARD : null; }
        @Override public boolean done(int age) { return anchor.ended(); }
        @Override public void frame(int age, Canvas c) {
            places.entrySet().removeIf(entry -> { if (signs.contains(entry.getKey())) return false; taken.clear(entry.getValue()); return true; });
            int need = 0, sounds = 0;
            for (Sign sign : signs) need += sign.models(sign.count);
            // In a crowd one larger sign stands for all charges of an enemy.
            boolean crowd = need > MOST - 8;
            spare = MOST - (crowd ? signs.stream().mapToInt(s -> s.models(1)).sum() : need);
            for (Sign sign : signs) {
                Integer place = places.get(sign);
                if (place == null) {
                    int free = taken.nextClearBit(0);
                    if (free >= PLACES) continue;
                    taken.set(free); places.put(sign, place = free);
                }
                V feet = local(c, sign);
                if (feet.length() > 29) continue;
                draw(c, sign, feet, place * SLOTS, age, crowd ? 1 : sign.count);
                if (sign.count > sign.heard && sounds++ < 2) c.soundAt(Layer.BODY, feet, "block.copper_bulb.turn_on", .4f, .9f + .3f * sign.count);
                sign.heard = sign.count;
            }
        }
        private V local(Canvas c, Sign sign) { return eye == null ? c.local(sign.at) : sign.at; }
        private static V head(Sign sign, V feet, int age) { return feet.add(new V(0, sign.height + .28 + sign.size() * (.5 + 1.3 * sign.row) + .035 * Math.sin(age * .12 + sign.seed % 7), 0)); }
        private void draw(Canvas c, Sign sign, V feet, int slot, int age, int shown) {
            V to = eye == null ? V.ZERO : eye, head = head(sign, feet, age);
            Quat face = Quat.axis(V.UP, Math.atan2(to.x() - feet.x(), to.z() - feet.z()));
            if (sign.partner != null) {
                V other = local(c, sign.partner), way = other.sub(feet).scale(new V(1, 0, 1));
                if (way.length() > .1) {
                    way = way.unit();
                    head = head.add(way.mul(.2 + .035 * Math.sin(age * 1.3)));
                    face = Quat.axis(V.UP.cross(way), .34 + .05 * Math.sin(age * 1.1)).mul(face);
                }
                int beat = Math.floorMod(age + sign.seed, 20);
                if (beat < 4 && (sign.pole == Pole.PLUS || sign.partner.partner != sign) && spare >= 5) {
                    spare -= 5;
                    long seed = sign.seed + age / 2;
                    Volt.bolt(c, slot + THREAD + beat / 2 * 5, Volt.path(head, head(sign.partner, other, age), 5, .7, 0, seed), 1, .045, 0, sign.pole, sign.partner.pole, new Volt.Beat(0, false, 1, 0), false, seed);
                }
            }
            double size = sign.size() * (sign.left < .25 && age / 3 % 2 == 0 ? .65 : 1) * (shown < sign.count ? .8 + .25 * sign.count : 1), fresh = 1 - span(sign.since, 0, 6);
            double ring = shown == 1 ? 0 : size * (shown == 2 ? .6 : .8), turn = age * (sign.pole == Pole.PLUS ? .07 : -.07) + sign.seed % 7;
            for (int i = 0; i < shown; i++) {
                double drop = i == shown - 1 ? fresh : 0;
                Volt.sign(c, slot + i * 2, head.add(VfxMath.polar(ring, turn + i * Math.PI * 2 / shown, drop * .5)), sign.pole, size * (1 + .8 * drop), face, drop > .55 ? Volt.WHITE : sign.pole.bright);
            }
            // Full: now and then the charge crawls over the body.
            int beat = Math.floorMod(age + sign.seed, 24);
            if (sign.count >= Charges.FULL && beat < 8 && spare >= 4) { spare -= 4; Volt.crawl(c, slot + CRAWL + beat / 2 % 2 * 4, feet, sign.height, sign.width * .62, beat / 8.0, sign.pole.bright, sign.seed + age / 2); }
        }
    }

    /** The caster's own sign turns over beside the hand, like a coin. */
    static final class Turn extends TrackedEffect {
        private final Pole next;
        Turn(Anchor anchor, Pole next) { super(anchor, 20, 5); this.next = next; }
        @Override public int sampleBudget() { return 40; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double spin = Math.PI * pop(span(age, 2, 10)), size = .27 * pop(span(age, 0, 4)) * (1 - closing);
            Pole pole = spin < Math.PI / 2 ? next.other() : next;
            Volt.sign(c, 0, new V(.78, .98 + .16 * swell(span(age, 2, 10)), 1.1), pole, size, Quat.axis(SIDE, spin), age == 6 || age == 7 ? Volt.WHITE : pole.bright);
            if (age == 5) c.sound(Layer.BODY, next == Pole.PLUS ? "block.copper_bulb.turn_on" : "block.copper_bulb.turn_off", .6f, 1.5f);
        }
    }

    /** Sparks at the heels of someone who has just been paid with speed. Lasts until its anchor ends. */
    static final class Spurs extends TrackedEffect {
        static final int LONGEST = 1200;
        private final Pole pole;
        Spurs(Anchor anchor, int ticks, Pole pole) { super(anchor, ticks, 4); this.pole = pole; }
        @Override protected void draw(int age, double closing, Canvas c) {
            int step = age / 2;
            for (int side = -1; side <= 1; side += 2) {
                if ((step + (side < 0 ? 0 : 2)) % 4 > 1) continue;
                V heel = new V(side * .18, .1, -.05), tip = new V(side * (.35 + .3 * noise(step, side + 2)), .08 + .4 * noise(step, side + 5), -.55 - .5 * noise(step, side + 8));
                Volt.bolt(c, (step % 2 * 2 + (side + 1) / 2) * 8, Volt.path(heel, tip, 4, .75, 0, c.seed() + step * 7L + side), 1, .05 * (1 - closing), .6, pole, pole, new Volt.Beat(0, age % 2 == 0, 1, 0), false, step);
            }
            if (age % 4 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.ELECTRIC), new V(.3 * jitter(step, 1), .15, -.3));
        }
    }

    /** A sign above an enemy that is about to turn over. */
    record Coin(Anchor at, Pole before, int strength, int late) {}
    /** A bar magnet before the caster swings round like a compass needle, and every sign on the field turns over with it. */
    static final class Flip implements Effect {
        static final int TURN = 11;
        private final List<Coin> coins; private final boolean staged;
        Flip(List<Coin> coins, boolean staged) { this.coins = coins.stream().limit(10).toList(); this.staged = staged; }
        @Override public int duration() { return TURN + 14; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            double size = pop(span(age, 0, 4)) * (1 - in(span(age, TURN + 6, TURN + 13))), turn = -.35 * swell(span(age, 0, 5)) + Math.PI * pop(span(age, 4, TURN));
            Quat way = Quat.axis(V.UP, turn);
            V at = new V(0, 2.95, 3.4);
            if (size > .02) for (int side = -1; side <= 1; side += 2) {
                Pole pole = side > 0 ? Pole.PLUS : Pole.MINUS;
                int own = side > 0 ? 0 : 3;
                V sign = at.add(way.rotate(new V(side * .84 * size, 0, 0)));
                c.model(own, pole.metal, at.add(way.rotate(new V(side * .62 * size, 0, 0))), new V(1.24, .42, .42).mul(size), way);
                // The sign goes right through the bar, so both faces show it.
                c.model(own + 1, Volt.WHITE, sign, new V(.3, .085, .47).mul(size), way);
                if (pole == Pole.PLUS) c.model(own + 2, Volt.WHITE, sign, new V(.088, .3, .468).mul(size), way);
            }
            // A compass card on the ground turns with it.
            for (int i = 0; i < 12; i++) {
                double a = turn + (i + .5) * Math.PI / 6;
                c.beam(6 + i, i < 6 ? Pole.PLUS.bright : Pole.MINUS.bright, VfxMath.polar((i % 3 == 1 ? 1.2 : 1.45) * size, a, .06), VfxMath.polar(1.9 * size, a, .06), .12 * size);
            }
            for (int i = 0; i < coins.size(); i++) {
                Coin coin = coins.get(i);
                V over = staged ? coin.at.at() : c.local(coin.at.at());
                if (over.length() > 30) continue;
                double spin = Math.PI * smooth(span(age, 2 + coin.late, TURN - 4 + coin.late)), grow = (.55 + .12 * coin.strength) * pop(span(age, 0, 4)) * (1 - in(span(age, TURN, TURN + 3)));
                Pole pole = spin < Math.PI / 2 ? coin.before : coin.before.other();
                Volt.sign(c, 20 + i * 2, over.add(new V(0, .55, 0)), pole, grow, Quat.axis(SIDE, spin), Math.abs(spin - Math.PI / 2) < .5 ? Volt.WHITE : pole.bright);
            }
            if (age == 0) c.sound(Layer.WARNING, "block.copper.hit", 1f, .5f);
            if (age == 4) c.sound(Layer.BODY, "item.trident.return", .6f, 1.4f);
            if (age == TURN) { c.sound(Layer.IMPACT, "block.anvil.land", .4f, 1.4f); c.sound(Layer.IMPACT, "entity.lightning_bolt.thunder", .35f, 1.6f); }
        }
    }
}
