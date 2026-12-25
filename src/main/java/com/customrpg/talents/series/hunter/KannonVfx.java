package com.customrpg.talents.series.hunter;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.hunter.HunterVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * The ultimate: hands pressed together, and behind the caster rises a golden shape without a head, only a seat of
 * petals, a body, a floating jewel and arms. The arms strike one after the other, faster and faster; the last blow is
 * one hand made of all of them. Everything is drawn from where the caster stood, looking at the place that is struck.
 */
final class KannonVfx {
    private KannonVfx() {}
    /** The first and last of the single blows, the great one, and when everything is gone. */
    static final int RISE = 12, FIRST = 40, LAST = 88, CRUSH = 106, END = 140;
    private static final double BACK = 3.7;
    private static final int SHINE = 0xFFD75A;
    /** The tick of one blow; the pauses between them shrink to a third. */
    static int strike(int i, int strikes) {
        double x = strikes < 2 ? 0 : i / (strikes - 1.0);
        return FIRST + (int) Math.round((LAST - FIRST) * x * (1.5 - .5 * x));
    }

    /** Two hands meet in front of the chest; the moment they touch, it begins. */
    static final class Prayer implements Effect {
        private static final int CLAP = 8;
        private final boolean lean;
        /** A demonstration is one effect with room for 64 models, so there everything is built from fewer parts. */
        Prayer(boolean lean) { this.lean = lean; }
        @Override public int duration() { return lean ? 26 : 34; }
        @Override public void frame(int age, Canvas c) {
            double apart = 1.15 * (1 - in(span(age, 1, CLAP))) + .085, size = .82 * pop(span(age, 0, 6)) * (1 - in(span(age, duration() - 10, duration() - 1))), high = .86 + .3 * smooth(span(age, duration() - 12, duration() - 1)) + .012 * Math.sin(age * .6);
            var skin = new Hand.Skin(GOLD, SUN, GOLD, EMERALD);
            for (int s = -1; s <= 1; s += 2)
                if (lean) Hand.plain(c, s < 0 ? 0 : 12, GOLD, SUN, new V(s * apart, high, 1.3), new V(-s * .05, 1, .12), new V(-s, 0, 0), size, .02, .03, -s);
                else Hand.draw(c, s < 0 ? 0 : 12, skin, new V(s * apart, high, 1.3), new V(-s * .05, 1, .12), new V(-s, 0, 0), size, .02, .03, -s);
            int t = age - CLAP;
            if (t >= 0 && t < 12) {
                ring(c, 24, SUN, new V(0, high + .1, 1.3), V.FORWARD, .45 + 2.6 * out(t / 11.0), 12, .1 * (1 - t / 12.0) + .004, 0);
                if (!lean) ring(c, 36, GOLD, new V(0, .07, 0), V.UP, .8 + 3.4 * out(t / 11.0), 12, .12 * (1 - t / 12.0) + .004, .2);
            }
            if (age == 0) c.sound(Layer.WARNING, "block.beacon.activate", .8f, .7f);
            if (t == 0) {
                c.sound(Layer.IMPACT, "block.bell.use", 1, .5f); c.sound(Layer.IMPACT, "block.bell.resonate", 1, .7f); c.sound(Layer.IMPACT, "block.conduit.activate", 1, .7f);
                for (int i = 0; i < 24; i++) c.point(Layer.IMPACT, Paint.trail(SHINE, VfxMath.polar(2.4, i * .262, .4 * noise(c.seed(), i)), 14), new V(0, high + .2, 1.3));
            }
        }
    }

    /** Seat, body, jewel and halo, and the ring that marks where the hands will land. */
    static final class Statue implements Effect {
        private static final int HANDS = 6;
        private final V zone; private final double radius; private final int[] blows; private final boolean lean;
        /** The zone in local space; the ticks of all blows. */
        Statue(V zone, double radius, int[] blows, boolean lean) { this.zone = zone; this.radius = radius; this.blows = blows; this.lean = lean; }
        @Override public int modelBudget() { return 64; }
        @Override public int duration() { return END; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            double gone = in(span(age, CRUSH + 8, END - 2)), float_ = .07 * Math.sin(age * .12) + 2.2 * gone, seat = out(span(age, RISE, RISE + 8)) * (1 - gone);
            V root = new V(0, float_, -BACK);
            if (seat > .02) c.model(0, DARK, root.add(new V(0, .35, 0)), new V(2.3, .5, 2.3).mul(seat), Quat.axis(V.UP, .785));
            int outer = lean ? 6 : 8;
            for (int i = 0; i < outer; i++) petal(c, 1 + i, EMERALD, root, (i + .5) * Math.PI * 2 / outer, 1.25, span(age, RISE + i * .7, RISE + 16 + i * .7), 1.0, 1.9, 9.6 / outer, gone);
            if (!lean) for (int i = 0; i < 4; i++) petal(c, 9 + i, GOLD, root.add(new V(0, .25, 0)), (i - 1.5) * .8, .85, span(age, RISE + 4 + i * .7, RISE + 18 + i * .7), .62, 1.75, .95, gone);
            // The body is pushed up out of the flower, block by block.
            part(c, 15, ORE, root, 1.75, new V(1.5, 1.7, 1.1), age, RISE + 6, gone);
            part(c, 16, GOLD, root, 3.2, new V(2.25, 1.5, 1.35), age, RISE + 9, gone);
            part(c, 17, ORE, root, 4.25, new V(3.3, .75, 1.25), age, RISE + 12, gone);
            double gem = pop(span(age, RISE + 16, RISE + 24)) * (1 - gone), heat = 0;
            for (int blow : blows) if (age >= blow) heat = Math.max(heat, 1 - (age - blow) / 5.0);
            if (!lean) c.model(18, EMERALD, root.add(new V(0, 3.25, .68)), new V(.62, .62, .16).mul(gem * (1 + .2 * heat)), Quat.axis(V.FORWARD, .785));
            c.model(19, SUN, root.add(new V(0, 5.75 + .12 * Math.sin(age * .15), 0)), .95 * gem * (1 + .15 * heat) + .004, Quat.axis(V.UP, age * .07).mul(Quat.axis(new V(1, 0, 1), .955)));
            V halo = root.add(new V(0, 5.6, -.85));
            double wheel = out(span(age, RISE + 14, RISE + 24)) * (1 - gone);
            if (wheel > .02) ring(c, 21, GOLD, halo, V.FORWARD, 2.7 * wheel, lean ? 8 : 10, .24 * wheel, age * .012);
            // Lesser hands stand around the halo like rays. Every blow runs through them, and in the end they give themselves to the great one.
            double given = in(span(age, LAST - 2, LAST + 4));
            for (int i = 0; i < HANDS; i++) {
                double off = i - (HANDS - 1) / 2.0, grown = pop(span(age, RISE + 14 + Math.abs(off) * 1.6, RISE + 24 + Math.abs(off) * 1.6)) * (1 - given) * (1 - gone), a = off * .56 + .03 * Math.sin(age * .09 + i);
                if (grown < .03) continue;
                V out = new V(Math.sin(a), Math.cos(a), 0), wrist = halo.add(out.mul((3.6 + .45 * heat + .12 * Math.sin(age * .13 + i * 2)) * grown));
                int slot = 64 + i * 5;
                c.beam(slot, ORE, halo.add(out.mul(1.6)), wrist, .36 * grown);
                if (lean) c.model(slot + 1, GOLD, wrist.add(out.mul(.5)), new V(.66, 1.15, .22).mul(grown), orient(out, V.FORWARD));
                else lesser(c, slot + 1, wrist.add(out.mul(.3)), out, grown);
            }
            double marked = out(span(age, RISE, RISE + 10)) * (1 - in(span(age, CRUSH, CRUSH + 8)));
            if (marked > .02) ring(c, 40, SUN, zone.add(new V(0, .07, 0)), V.UP, radius * marked, lean ? 8 : 12, .08 + .12 * heat + .1 * in(span(age, LAST, CRUSH)), age * .01);
            if (age == RISE) c.sound(Layer.WARNING, "block.respawn_anchor.charge", 1, .5f);
            if (age == RISE + 9 || age == RISE + 14) c.sound(Layer.WARNING, "entity.iron_golem.repair", .9f, .5f + .02f * (age - RISE));
            if (age == RISE + 18) { c.sound(Layer.WARNING, "block.beacon.power_select", 1, .55f); c.sound(Layer.WARNING, "block.bell.resonate", .8f, 1); }
            if (age > RISE + 4 && age < CRUSH && age % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), root.add(new V(jitter(age, 1) * 3, 1 + 6 * noise(age, 2), jitter(age, 3) * 1.5)));
            if (age > CRUSH + 8 && age % 2 == 0) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.trail(SHINE, new V(0, 2.5, 0), 24), root.add(new V(jitter(age, i) * 2.4, 1 + 5 * noise(age, i + 5), jitter(age, i + 9) * 1.2)));
        }
        /** 3 slots. An open hand seen from far away. */
        private static void lesser(Canvas c, int slot, V at, V out, double size) {
            c.model(slot, GOLD, at, new V(.74, .68, .24).mul(size), orient(out, V.FORWARD));
            V across = V.FORWARD.cross(out);
            for (int s = -1; s <= 1; s += 2) { V way = out.add(across.mul(s * .2)).unit(); c.model(slot + (s < 0 ? 1 : 2), SUN, at.add(across.mul(s * .21 * size)).add(way.mul(.6 * size)), new V(.28, .68, .18).mul(size), orient(way, V.FORWARD)); }
        }
        private static void petal(Canvas c, int slot, Look look, V root, double a, double foot, double open, double lean, double tall, double wide, double gone) {
            double grown = out(span(open, 0, .55)) * (1 - gone), tilt = lean * pop(span(open, .3, 1)) + gone * .5;
            if (grown < .02) return;
            V out = VfxMath.polar(1, a, 0), way = V.UP.mul(Math.cos(tilt)).add(out.mul(Math.sin(tilt)));
            c.model(slot, look, root.add(out.mul(foot)).add(new V(0, .3, 0)).add(way.mul(tall * grown / 2)), new V(wide * grown, tall * grown, .17), orient(way, out));
        }
        private static void part(Canvas c, int slot, Look look, V root, double high, V size, int age, int from, double gone) {
            double up = pop(span(age, from, from + 9)), big = up * (1 - gone);
            if (big > .02) c.model(slot, look, root.add(new V(0, high - 1.6 * (1 - up), 0)), size.mul(big), Quat.IDENTITY);
        }
    }

    /** What the series tells the arms: the place of every blow, as soon as it is chosen. World space, or local in a demonstration. */
    static final class Aims { final V[] at; Aims(int strikes) { at = new V[strikes]; } }

    /** Six arms that take turns, and the hand they become. */
    static final class Arms implements Effect {
        private static final double[][] REST = {{2.5, 8.4}, {4.5, 6.4}, {4.5, 3.9}};
        private static final int REACH = 2, RAISE = 5, HOLD = 2, BACKWARD = 9;
        private static final int[] ORDER = {1, 4, 0, 5, 2, 3}, FEWER = {0, 3, 1, 2};
        private final V zone; private final double radius; private final int strikes; private final Aims aims; private final boolean staged;
        Arms(V zone, double radius, int strikes, Aims aims, boolean staged) { this.zone = zone; this.radius = radius; this.strikes = strikes; this.aims = aims; this.staged = staged; }
        @Override public int duration() { return END; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            if (age < LAST + 12) for (int k = 0; k < order().length; k++) arm(c, k, age);
            if (age >= LAST + 4) hand(c, age);
        }
        private int[] order() { return staged ? FEWER : ORDER; }
        private V aim(Canvas c, int i) {
            V at = aims.at[i];
            return (at == null ? zone.add(VfxMath.polar(radius * .6 * Math.sqrt(noise(c.seed(), i)), i * 2.4, 0)) : seen(c, staged, at)).add(new V(0, .32, 0));
        }
        private void arm(Canvas c, int k, int age) {
            int half = order().length / 2, side = k < half ? -1 : 1, level = k % half;
            double born = pop(span(age, RISE + 12 + level * 2 + (side + 1) / 2, RISE + 23 + level * 2));
            if (born < .02) return;
            V shoulder = new V(side * 1.5, 4.3 - .35 * level, -BACK), fold = new V(side * .8, 3.6, 1.1 - BACK);
            V rest = fold.lerp(new V(side * REST[level][0], REST[level][1] + .12 * Math.sin(age * .11 + k), .7 - BACK), born);
            V at = rest; double down = 0, raised = 0;
            for (int i = 0; i < strikes; i++) if (order()[i % order().length] == k) {
                int blow = strike(i, strikes);
                if (age >= blow) {
                    double back = smooth(span(age, blow + HOLD, blow + BACKWARD));
                    V hit = aim(c, i);
                    at = VfxMath.bezier(hit, hit.add(new V(0, 3.5, 0)), rest.add(new V(0, 1.5, 2)), rest, back); down = 1 - back; raised = 0;
                } else {
                    // Raised first, then thrown over the caster's head.
                    double lift = smooth(span(age, blow - RAISE - REACH, blow - REACH)), thrown = in(span(age, blow - REACH, blow));
                    V high = at.lerp(rest.add(new V(0, 1.6, -.9)), lift), hit = aim(c, i);
                    at = thrown <= 0 ? high : VfxMath.bezier(high, high.add(new V(0, 1.5, 3)), hit.add(new V(0, 4, -1.5)), hit, thrown);
                    down = Math.max(down * (1 - lift), thrown); raised = lift;
                    break;
                }
            }
            // In the end all of them reach for the sky above the zone and melt together.
            double join = smooth(span(age, LAST + 3, LAST + 11)), size = (1.75 + .95 * down + .2 * raised) * born * (1 - in(join) * .9);
            if (join > 0) { at = at.lerp(zone.add(new V(side * .6, 13, 0)), join); down = Math.max(0, down - join); }
            if (join >= 1) return;
            V fingers = new V(side * -.12, 1, .05).lerp(new V(0, .1, 1), down).unit(), palm = V.FORWARD.lerp(new V(0, -1, .12), down).unit(), wrist = at.sub(fingers.mul(size * .34));
            V elbow = shoulder.lerp(wrist, .46).add(new V(side * .55, .5 + 1.3 * down, -.3));
            double thick = born * (1 - .7 * join);
            c.beam(k * 8, ORE, shoulder, elbow, .66 * thick); c.beam(k * 8 + 1, GOLD, elbow, wrist, .5 * thick);
            if (staged) Hand.small(c, k * 8 + 2, GOLD, SUN, at, fingers, palm, size, .12 + .12 * down, -side);
            else Hand.plain(c, k * 8 + 2, GOLD, SUN, at, fingers, palm, size, .1 - .16 * down, .1 + .12 * down, -side);
        }
        /** The great hand gathers high above, waits, and falls. */
        private void hand(Canvas c, int age) {
            double size = radius * 1.72 * pop(span(age, LAST + 5, LAST + 13)), fall = in(span(age, CRUSH - 4, CRUSH)), sink = in(span(age, CRUSH + 12, CRUSH + 24)), flat = .12 * size;
            V high = zone.add(new V(0, 12.5 + .8 * smooth(span(age, LAST + 8, CRUSH - 4)), 0)), at = high.lerp(zone.add(new V(0, flat, 0)), fall).sub(new V(0, sink * (flat + .12 * size), 0));
            if (age > CRUSH && age < CRUSH + 6) at = at.add(new V(.06 * jitter(age, 1), 0, .06 * jitter(age, 2)));
            if (sink < 1) Hand.draw(c, 48, new Hand.Skin(GOLD, SUN, GOLD, EMERALD), at, V.FORWARD, DOWN, size, -.05 - .05 * fall, .1 + .1 * fall, 1);
            int t = age - CRUSH;
            if (age == LAST + 5) { c.soundAt(Layer.WARNING, zone, "entity.evoker.prepare_summon", .8f, .6f); c.soundAt(Layer.WARNING, zone, "block.bell.resonate", 1, .5f); }
            if (age == CRUSH - 4) c.soundAt(Layer.WARNING, zone, "item.mace.smash_air", 1, .5f);
            if (t < 0) return;
            ring(c, 0, SUN, zone.add(new V(0, .12, 0)), V.UP, radius * (.7 + 1.1 * out(span(t, 0, 12))), staged ? 10 : 16, .5 * (1 - span(t, 1, 13)) + .004, 0);
            int stones = staged ? 7 : 12;
            for (int i = 0; i < stones; i++) {
                double a = i * Math.PI * 2 / stones + .2 * jitter(c.seed(), i), up = pop(span(t, 0, 4)) * (1 - in(span(t, 16, 28)));
                if (up > .02) column(c, 16 + i, i % 3 == 0 ? EMERALD : DARK, zone.add(VfxMath.polar(radius * (.96 + .12 * noise(c.seed(), i + 20)), a, -.2)), VfxMath.polar(.8, a, 1), (1.1 + 1.3 * noise(c.seed(), i)) * up, .8, i);
            }
            debris(c, 30, GOLD, staged ? 5 : 12, zone.add(new V(0, .4, 0)), .3, .55, t, .34 * (1 - span(t, 14, 22)) + .01);
            if (t == 0) {
                c.shake(12);
                for (int i = 0; i < 3; i++) wave(c, Layer.IMPACT, ParticleKind.CLOUD, zone.add(new V(0, .15 + i * .3, 0)), 30, .35 + .12 * i);
                burst(c, Layer.IMPACT, ParticleKind.FIREWORK, zone.add(new V(0, 1, 0)), 40, .6);
                c.soundAt(Layer.IMPACT, zone, "item.mace.smash_ground_heavy", 1, .5f); c.soundAt(Layer.IMPACT, zone, "entity.generic.explode", 1, .6f); c.soundAt(Layer.IMPACT, zone, "block.bell.use", 1, .5f);
            }
            if (t < 30) print(c, 44, zone, size, t < 12 ? 0xE0FFD75A : t < 20 ? 0xA0FFC83A : 0x58E0A020);
        }
    }
    /** 3 slots. The print a hand leaves on the ground. */
    private static void print(Canvas c, int slot, V at, double size, int argb) {
        Look gold = Look.sheet(argb);
        c.model(slot, gold, at.add(new V(0, .05, 0)), new V(.56 * size, .5 * size, 1), flat(0));
        c.model(slot + 1, gold, at.add(new V(0, .055, .46 * size)), new V(.5 * size, .42 * size, 1), flat(0));
        c.model(slot + 2, gold, at.add(new V(.34 * size, .06, -.02 * size)), new V(.14 * size, .4 * size, 1), flat(.5));
    }
    /** Where the many hands land, each a little higher in pitch than the one before. One effect for all of them. */
    static final class Slams implements Effect {
        private static final int LIFE = 9, SIDES = 6;
        private final double size; private final int[] blows; private final Aims aims; private final boolean staged;
        Slams(double size, int[] blows, Aims aims, boolean staged) { this.size = size; this.blows = blows; this.aims = aims; this.staged = staged; }
        @Override public int duration() { return LAST + LIFE; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < blows.length; i++) {
                int t = age - blows[i];
                if (t < 0 || t >= LIFE || aims.at[i] == null) continue;
                V at = seen(c, staged, aims.at[i]);
                float rise = i / (float) blows.length;
                if (!staged) {
                    int slot = i * (SIDES + 3);
                    if (t < 6) ring(c, slot, SUN, at.add(new V(0, .1, 0)), V.UP, size * (.35 + .65 * out(span(t, 0, 5))), SIDES, .2 * (1 - span(t, 0, 6)) + .004, .4);
                    else print(c, slot + SIDES, at, size * 1.15, 0x70FFC020);
                }
                if (t == 0) {
                    wave(c, Layer.IMPACT, ParticleKind.CLOUD, at.add(new V(0, .15, 0)), 10, .22); burst(c, Layer.IMPACT, ParticleKind.WAX_ON, at.add(new V(0, .4, 0)), 8, .6);
                    c.soundAt(Layer.IMPACT, at, "item.mace.smash_ground", .9f, .7f + .6f * rise); c.soundAt(Layer.IMPACT, at, "entity.iron_golem.attack", .6f, .7f + .5f * rise); c.soundAt(Layer.IMPACT, at, "block.bell.use", .25f, .8f + rise);
                }
            }
        }
    }
}
