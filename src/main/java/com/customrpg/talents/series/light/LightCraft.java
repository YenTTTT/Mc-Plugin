package com.customrpg.talents.series.light;

import com.customrpg.talents.runtime.TalentRuntime.Preview;
import com.customrpg.talents.runtime.TalentRuntime.Stand;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.light.LightVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The hand-made things of light: a ribbon, a sundial, a poster, and what the changed skills leave behind. Dark brown drawing on pale quartz, held in gold. */
final class LightCraft {
    private LightCraft() {}
    private static final Look INK = Look.block("brown_concrete").light(5);

    /** Where another anchor is, seen from the place and direction an effect was shown with. */
    private static V seen(Anchor from, V way, Anchor other) { return VfxMath.Frame.facing(from.at(), way, 0).local(other.at()); }

    /** A satin ribbon with golden hems flies from the hand, loops around a body, snaps tight and hauls it in. */
    static final class Ribbon extends TrackedEffect {
        static final int THROW = 5;
        private static final int PIECES = 11, TAIL = 9;
        private final V way; private final Anchor body; private final double wide;
        Ribbon(Anchor hand, V way, Anchor body, double width, int ticks) { super(hand, ticks + TAIL + 1, TAIL); this.way = way; this.body = body; wide = .3 + Math.min(1.6, width * .6); }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V caught = seen(anchor, way, body);
            if (caught.length() > 30) return;
            V hand = new V(-.5, .95, .7), waist = caught.add(up(1)), line = waist.sub(hand);
            double flown = out(span(age, 0, THROW)), tight = span(age, THROW, THROW + 3), hum = age > THROW ? .12 * Math.sin(age * 2.3) * Math.exp(-(age - THROW) * .3) : 0;
            double loose = 1 - closing, waves = .55 * (1 - tight) + .4 * closing;
            V side = line.cross(V.UP).unit(), rise = side.cross(line).unit(), end = waist.sub(line.unit().mul(Math.min(wide, line.length() * .4)));
            // Let go, it runs out of the hand and into the loop.
            double tail = in(closing);
            V before = null;
            for (int i = 0; i <= PIECES; i++) {
                double t = tail + (1 - tail) * i / PIECES, sway = swell(t) * waves;
                V at = hand.lerp(end, t * flown).add(side.mul(sway * Math.sin(t * 9 - age * 1.1))).add(rise.mul(sway * .7 * Math.cos(t * 7 - age * .8) + hum * swell(t) - .25 * swell(t) * (1 - tight)));
                if (before != null) {
                    V piece = at.sub(before);
                    if (piece.length() > .02) {
                        // It turns over once and a half on its way, so both of its sides are seen.
                        V face = VfxMath.rotate(rise, line.unit(), t * 4.7 + age * .1);
                        double broad = (.2 + .1 * loose) * loose;
                        c.model(i * 2, STONE, before.lerp(at, .5), new V(broad, .035, piece.length() * 1.06), Quat.look(piece, face));
                        c.model(i * 2 + 1, GOLD, before.lerp(at, .5), new V(broad * 1.5, .02, piece.length() * 1.06), Quat.look(piece, face));
                    }
                }
                before = at;
            }
            if (age < THROW - 1) return;
            // The loop: wide in the air, shut around the body, and open again when it is let go.
            double shut = pop(span(age, THROW - 1, THROW + 4)), radius = wide + .8 * (1 - shut) + .5 * closing;
            for (int i = 0; i < 8; i++) {
                V a = waist.add(VfxMath.polar(radius, i * Math.PI / 4 + age * .05, .05 * Math.sin(i * 1.6))), b = waist.add(VfxMath.polar(radius, (i + 1) * Math.PI / 4 + age * .05, .05 * Math.sin(i * 1.6 + 1.6)));
                V bit = b.sub(a), mid = a.lerp(b, .5).sub(up(.9 * tail));
                c.model(30 + i, STONE, mid, new V(.05, .24 * loose, bit.length() * 1.05), Quat.look(bit, V.UP));
                c.model(40 + i, GOLD, mid, new V(.035, .36 * loose, bit.length() * 1.05), Quat.look(bit, V.UP));
            }
            // A bow where the ribbon meets the loop.
            V knot = waist.sub(line.unit().mul(radius + .04));
            for (int k = -1; k <= 1; k += 2) {
                V ear = side.mul(k).add(rise.mul(.45 + .15 * Math.sin(age * .5))).unit(), hem = side.mul(k * .5).sub(rise).unit();
                c.model(50 + k, WARM, knot.add(ear.mul(.24 * shut * loose)), new V(.17 * loose, .44 * shut * loose + .01, .06), orient(ear, line));
                c.model(53 + k, GOLD, knot.add(hem.mul(.27 * shut * loose)), new V(.12 * loose, .5 * shut * loose + .01, .04), orient(hem, line));
            }
            if (age == 0) c.sound(Layer.IMPACT, "item.trident.throw", .5f, 1.8f);
            if (age == THROW) {
                burst(c, Layer.IMPACT, ParticleKind.END_ROD, waist, 10, .12);
                c.soundAt(Layer.IMPACT, waist, "item.lead.tied", 1f, 1.2f); c.soundAt(Layer.IMPACT, waist, "block.amethyst_block.chime", .9f, 1.3f);
            }
            if (age > THROW && closing == 0) c.point(Layer.OUTLINE, Paint.of(ParticleKind.END_ROD), caught.add(up(.3)));
            if (closing > 0 && closing <= 1.0 / TAIL) { wave(c, Layer.IMPACT, ParticleKind.CLOUD, caught.add(up(.1)), 10, .1); c.soundAt(Layer.IMPACT, caught, "item.lead.untied", .9f, 1.3f); c.soundAt(Layer.IMPACT, caught, "block.bell.use", .5f, 1.7f); }
        }
    }

    /**
     * A round face of quartz, an obelisk at its rim and its shadow, which jumps one hour line further every second. The
     * value of the anchor is the health it remembers: so many lines are gilded. With phase 1 the shadow runs back to where it began.
     */
    static final class Dial extends TrackedEffect {
        private static final int TAIL = 18, BACK = 9, LINES = 7;
        private static final double FACE = 1.75, ROOT = 1.25, FIRST = -1.02;
        private final int ticks;
        Dial(Anchor anchor, int ticks) { super(anchor, ticks + TAIL, TAIL); this.ticks = ticks; }
        /** From the foot of the obelisk to the rim. */
        private static double rim(double angle) { double off = ROOT * Math.sin(angle); return ROOT * Math.cos(angle) + Math.sqrt(FACE * FACE - off * off); }
        private static double angle(double hour) { return FIRST - 2 * FIRST * hour / (LINES - 1); }
        @Override protected void draw(int age, double closing, Canvas c) {
            boolean back = anchor.phase == 1;
            double t = closing * TAIL, laid = pop(span(age, 0, 7)) * (1 - in(span(t, back ? 11 : 4, TAIL))), stood = pop(span(age, 3, 10)) * (1 - in(span(t, back ? 11 : 2, back ? TAIL : 13)));
            if (laid < .02) return;
            for (int i = 0; i < 4; i++) {
                c.model(i, GOLD, up(.035), new V(FACE * 1.54 * laid, .07 - i * .003, FACE * 1.54 * laid), Quat.axis(V.UP, i * Math.PI / 8));
                c.model(52 + i, STONE, up(.05), new V(FACE * 1.38 * laid, .1 - i * .003, FACE * 1.38 * laid), Quat.axis(V.UP, i * Math.PI / 8));
            }
            V root = new V(0, .1, -ROOT * laid);
            long gilt = Math.round(anchor.value * LINES);
            for (int i = 0; i < LINES; i++) {
                V out = VfxMath.polar(1, angle(i), 0);
                double far = rim(angle(i)) * laid;
                c.beam(6 + i, i < gilt ? GOLD : INK, root.add(out.mul(far * .66)), root.add(out.mul(far * .92)), i < gilt ? .17 : .09);
            }
            column(c, 13, QUARTZ, root, V.UP, 1.5 * stood, .26, 0);
            column(c, 14, GOLD, root, V.UP, .16 * stood, .42, 0);
            column(c, 15, GOLD, root.add(up(1.46 * stood)), V.UP, .1 * stood, .32, 0);
            c.model(16, WARM, root.add(up(1.62 * stood)), .2 * stood, CORNER);
            // The shadow stands still on an hour and jumps to the next.
            double second = Math.min(age, ticks) / 20.0, hour = Math.min(LINES - 1, Math.floor(second) + smooth(span(second % 1, .75, 1)) * (second < ticks / 20.0 ? 1 : 0)) * (LINES - 1) / (ticks / 20.0);
            double shown = back ? hour * (1 - smooth(span(t, 0, BACK))) : hour, dark = stood * (back ? 1 : 1 - closing);
            if (dark > .05) for (int i = 0; i < (back ? 4 : 1); i++) {
                // Running back it is so fast that one sees where it just was.
                double trail = Math.min(hour, shown + i * .55), far = rim(angle(trail)) * laid * .97;
                if (i > 0 && trail - shown < .1) continue;
                V out = VfxMath.polar(1, angle(trail), 0);
                int alpha = (int) ((i == 0 ? 0xC8 : 0x78 - i * 0x1C) * Math.min(1, dark));
                c.model(17 + i, Look.sheet(alpha << 24 | 0x1A1208), root.add(out.mul(far / 2)).add(up(.03 + i * .003)), new V(.26, far, 1), Quat.look(V.UP, out));
            }
            // A small sun stands where it has to stand to cast it.
            if (stood > .05) c.model(22, WARM, root.add(VfxMath.polar(-1.1, angle(shown), 1.75 + .5 * Math.cos(angle(shown)))), .34 * stood, Quat.axis(V.UP, age * .08).mul(CORNER));
            if (back && t > BACK - 3) for (int i = 0; i < 2; i++) {
                double up = out(span(t, BACK - 3 + i * 3, TAIL - 3 + i * 3)), thin = 1 - in(span(t, 12, TAIL));
                if (thin > .03) ring(c, 24 + i * 12, i == 0 ? GOLD : WARM, up(.15 + 2.1 * up), V.UP, 1.5 + .15 * i, 12, (i == 0 ? .07 : .05) * thin, -t * .12);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.end_portal_frame.fill", .7f, 1f); c.sound(Layer.BODY, "block.note_block.chime", .7f, .9f); }
            if (closing == 0 && age > 0 && age % 20 == 0) c.sound(Layer.WARNING, "block.note_block.hat", .6f, age >= ticks - 40 ? 1.7f : 1.1f);
            if (back && Math.round(t) <= BACK && Math.round(t) % 2 == 1) c.sound(Layer.BODY, "block.note_block.hat", .6f, 1.9f - (float) t * .1f);
            if (back && Math.round(t) == 1) { wave(c, Layer.IMPACT, ParticleKind.END_ROD, up(.2), 16, .14); c.sound(Layer.IMPACT, "item.trident.return", .8f, .8f); c.sound(Layer.IMPACT, "block.amethyst_block.resonate", 1f, .7f); }
            if (back && Math.round(t) == BACK) { burst(c, Layer.IMPACT, ParticleKind.END_ROD, up(.4), 14, .12); c.sound(Layer.IMPACT, "block.bell.use", .9f, 1.3f); }
            if (!back && Math.round(t) == 1) c.sound(Layer.BODY, "block.beacon.deactivate", .4f, 1.8f);
        }
    }

    /** Who goes back in time comes apart in slices, feet first, and each of them shoots home over the ground. +z leads there. */
    static final class Unwind implements Effect {
        private static final int SLICES = 6, LATE = 7;
        private final double far;
        Unwind(double far) { this.far = Math.min(30, far); }
        @Override public int duration() { return SLICES + LATE + 2; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < SLICES; i++) {
                double head = in(span(age, 1 + i, LATE + i)), tail = in(span(age, 3 + i, LATE + 2 + i)), wide = i == SLICES - 1 ? .42 : i == 3 || i == 4 ? .78 : .5;
                if (tail >= 1) continue;
                // The last stretch is left free: there the traveller stands already.
                double goal = Math.max(.2, far - 1.3), a = goal * tail, b = goal * head;
                V mid = new V(0, .18 + i * .31, (a + b) / 2);
                c.model(i * 2, i % 2 == 0 ? WARM : STONE, mid, new V(wide * (1 - .5 * head), .2, .3 + b - a), Quat.IDENTITY);
                c.model(i * 2 + 1, GOLD, mid.sub(up(.12)), new V(wide * 1.12 * (1 - .5 * head), .05, .36 + b - a), Quat.IDENTITY);
            }
            double fled = goalOf(span(age, 0, LATE + 2)), left = goalOf(span(age, 4, duration() - 1));
            if (fled - left > .2) c.model(20, Look.sheet(0x90_1A1208), new V(0, .06, (fled + left) / 2), new V(.6, fled - left, 1), Quat.look(V.UP, V.FORWARD));
            if (age == 0) { wave(c, Layer.IMPACT, ParticleKind.END_ROD, up(.9), 12, .1); c.sound(Layer.IMPACT, "block.amethyst_cluster.break", .7f, 1.5f); }
        }
        private double goalOf(double t) { return Math.max(.2, far - .6) * in(t); }
    }

    /**
     * A scroll hangs over a head, a portrait in brown ink on it, and rolls itself up while its time runs out: the value of the
     * anchor is what is left. Every phase is one hit that was paid for, stamped on it in gold. It looks where the anchor looks.
     */
    static final class Poster extends TrackedEffect {
        private static final double WIDE = 1.1, LONG = 1.5;
        private final double high; private int seals, stamped = -100;
        Poster(Anchor anchor, double high, int ticks) { super(anchor, ticks + 8, 8); this.high = high + .55 + LONG; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (age == 0) { c.sound(Layer.IMPACT, "item.book.page_turn", 1f, .8f); c.sound(Layer.IMPACT, "block.note_block.bell", .8f, .8f); return; }
            if (anchor.phase != seals) { seals = anchor.phase; stamped = age; }
            double hit = Math.max(0, 1 - (age - stamped) / 7.0), come = out(span(age, 0, 4)), open = pop(span(age, 3, 11)), gone = 1 - in(closing);
            double left = LONG * open * (.22 + .78 * anchor.value) * (1 - .8 * closing);
            Quat tilt = Quat.axis(V.FORWARD, .05 * Math.sin(age * .09) + .13 * hit * Math.sin(age * 1.9));
            V top = up(high + 1.1 * (1 - come) + .04 * Math.sin(age * .11));
            // Everything hangs from the upper rod.
            plate(c, 0, GOLD, top, tilt, 0, 0, WIDE + .34, .13, .17, gone);
            for (int k = -1; k <= 1; k += 2) plate(c, 2 + k, WARM, top, tilt, k * (WIDE / 2 + .2), 0, .16, .22, .22, gone);
            plate(c, 2, STONE, top, tilt, 0, -left / 2, WIDE, left, .05, gone);
            for (int k = -1; k <= 1; k += 2) plate(c, 5 + k, INK, top, tilt, k * (WIDE / 2 + .02), -left / 2, .06, left, .08, gone);
            plate(c, 5, GOLD, top, tilt, 0, -left - .03, WIDE + .22, .11 + .1 * (1 - left / LONG), .13 + .1 * (1 - left / LONG), gone);
            // Head, collar and eyes of somebody wanted, then what one gets for them.
            ink(c, 8, INK, top, tilt, 0, -.44, .44, .44, left, .09, gone);
            ink(c, 9, INK, top, tilt, 0, -.8, .74, .2, left, .09, gone);
            for (int k = -1; k <= 1; k += 2) ink(c, 11 + k, WARM, top, tilt, k * .1, -.42, .09, .07, left, .12, gone);
            ink(c, 11, INK, top, tilt, 0, -1.02, .8, .06, left, .08, gone);
            for (int i = 0; i < 3; i++) ink(c, 13 + i, GOLD, top, tilt, (i - 1) * .27, -1.24, .19, .19, left, .11, gone);
            for (int i = 0; i < Math.min(5, seals / 2); i++) {
                double grow = i == seals / 2 - 1 && seals % 2 == 0 ? 1 + .8 * hit : 1;
                ink(c, 17 + i, GOLD, top, tilt, (i % 2 == 0 ? 1 : -1) * .4, -.18 - i * .21, .15 * grow, .15 * grow, left, .1 + .05 * hit, gone);
            }
            if (hit == 1) { burst(c, Layer.IMPACT, ParticleKind.WAX_ON, top.sub(up(left / 2)), 5, .1); c.sound(Layer.IMPACT, "block.note_block.pling", .35f, 1.2f + Math.min(8, seals) * .08f); }
            if (closing == 0 && age % 8 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.WAX_ON), top.add(new V(jitter(c.seed(), age) * .5, -left, 0)));
        }
        private static void plate(Canvas c, int slot, Look look, V top, Quat tilt, double x, double y, double wide, double tall, double thick, double s) {
            if (tall * s > .01) c.model(slot, look, top.add(tilt.rotate(new V(x * s, y * s, 0))), new V(wide * s, tall * s, thick * s), tilt);
        }
        /** A drawing on the sheet, cut off where the sheet is rolled up. */
        private static void ink(Canvas c, int slot, Look look, V top, Quat tilt, double x, double y, double wide, double tall, double left, double thick, double s) {
            double low = Math.max(y - tall / 2, -left), high = y + tall / 2;
            if (high - low > .02) plate(c, slot, look, top, tilt, x, (high + low) / 2, wide, high - low, thick, s);
        }
    }

    /** One hit on a wanted head: light flares up in the wound and a coin flies to the one who struck, who stands along +z. */
    static final class Toll implements Effect {
        private static final int FLY = 7;
        private final double far;
        Toll(double far) { this.far = Math.min(16, far); }
        @Override public int duration() { return FLY + 4; }
        @Override public void frame(int age, Canvas c) {
            double fade = 1 - in(span(age, 2, 8)), size = out(span(age, 0, 3));
            for (int i = 0; i < 3; i++) {
                V way = new V((i - 1) * .55, 1 - Math.abs(i - 1) * .3, .35);
                column(c, i, i == 1 ? WARM : GOLD, new V((i - 1) * .16, -.1 + .05 * age, .28), way, (i == 1 ? .6 : .38) * size, .11 * fade, i);
            }
            // The coin stops short of the face.
            double t = smooth(span(age, 1, FLY)), goal = Math.max(.3, far - .75), small = 1 - span(age, FLY, FLY + 3);
            if (age > 0 && small > .05) c.model(4, GOLD, new V(-.25 * swell(t), .7 * swell(t) - .35 * t, .3 + (goal - .3) * t), new V(.24, .24, .06).mul(small), Quat.axis(V.UP, age * 1.1));
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.END_ROD, new V(0, 0, .3), 4, .08); c.sound(Layer.IMPACT, "block.amethyst_cluster.hit", .6f, 1.5f); }
            if (age == FLY) c.soundAt(Layer.BODY, new V(0, 0, goal), "entity.experience_orb.pickup", .3f, 1.5f);
        }
    }

    /** The bounty is paid: the poster tears, coins spring up from the ground and a purse of them lands at the feet of every friend. */
    static final class Payday implements Effect {
        static final int LAND = 13;
        private final double high; private final List<V> winners;
        Payday(double high, List<V> winners) { this.high = high; this.winners = winners.size() > 6 ? List.copyOf(winners.subList(0, 6)) : List.copyOf(winners); }
        @Override public int duration() { return LAND + 14; }
        @Override public void frame(int age, Canvas c) {
            double torn = out(span(age, 1, 9)), fall = span(age, 4, 20), small = 1 - in(span(age, 13, 21));
            for (int k = -1; k <= 1; k += 2) if (small > .03) {
                V at = new V(k * (.28 + .75 * torn), high + 1 + .35 * swell(torn) - 2.2 * in(fall), .1 * k);
                Quat turn = Quat.axis(V.FORWARD, -k * (.15 + 1.1 * torn)).mul(Quat.axis(V.UP, k * fall * 2));
                c.model(k + 1, STONE, at, new V(.55, 1.4, .05).mul(small), turn); c.model(k + 2, INK, at.add(turn.rotate(new V(-k * .12, .15, 0)).mul(small)), new V(.24, .5, .09).mul(small), turn);
            }
            for (int i = 0; i < 12; i++) {
                double a = i * 2.4, t = age - 1 - i % 3, up = .42 + .1 * noise(c.seed(), i);
                V at = VfxMath.polar(.12 + .09 * Math.max(0, t), a, .3 + up * t - .032 * t * t);
                if (t >= 0 && at.y() > .05) c.model(6 + i, i % 3 == 0 ? WARM : GOLD, at, new V(.26, .26, .07), Quat.axis(V.UP, a + t * .6).mul(Quat.axis(LEFT, t * .4)));
            }
            for (int i = 0; i < winners.size(); i++) {
                V goal = winners.get(i), out = goal.length() < .1 ? V.FORWARD : goal.unit(), stop = goal.sub(out.mul(Math.min(.8, goal.length())));
                double t = smooth(span(age, 3, LAND)), after = span(age, LAND, LAND + 12);
                V at = up(1).lerp(stop.add(up(.25)), t).add(up(2.1 * swell(t)));
                for (int k = 0; k < 3 && after < 1 && age >= 3; k++) {
                    V off = VfxMath.polar(.16 + .5 * out(after), k * 2.1 + i, k * .05 - .15 * after);
                    c.model(20 + i * 3 + k, k == 0 ? WARM : GOLD, at.add(off), new V(.24, .24, .07).mul(1 - after), Quat.axis(V.UP, age * .5 + k).mul(Quat.axis(LEFT, .5 + after)));
                }
                if (age == LAND) { wave(c, Layer.IMPACT, ParticleKind.WAX_ON, stop.add(up(.3)), 8, .1); c.point(Layer.BODY, Paint.of(ParticleKind.HEART), goal.add(up(2.1))); if (i < 3) c.soundAt(Layer.IMPACT, stop, "item.bundle.drop_contents", .9f, 1.3f); }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "item.book.page_turn", 1f, 1.5f); c.sound(Layer.IMPACT, "block.bell.use", 1f, 1.2f); }
            if (age == 2) { burst(c, Layer.IMPACT, ParticleKind.WAX_ON, up(.8), 14, .2); c.sound(Layer.IMPACT, "block.vault.eject_item", .9f, 1.2f); }
        }
    }

    /** A halo of the healing light leaps from one friend to the next, or flies one round and comes home, and sinks over the body it reaches. */
    static final class Relay implements Effect {
        static final int HOP = 9, SINK = 14;
        private final Anchor from, to; private final V way; private final int ticks;
        /** The way is the direction the effect is shown with. */
        Relay(Anchor from, V way, Anchor to, int ticks) { this.from = from; this.way = way; this.to = to; this.ticks = ticks; }
        @Override public int duration() { return ticks + SINK; }
        @Override public double extent() { return 32; }
        private V place(V goal, double t) {
            V start = up(2.3), end = goal.add(up(2.3));
            // Somebody else is reached in one leap. Alone, it swings out to the front and home again.
            if (ticks <= HOP) return start.lerp(end, t).add(up(.8 * swell(t)));
            double a = Math.PI * 2 * smooth(t);
            return start.lerp(end, t).add(new V(1.5 * Math.sin(a), .5 * swell(t), 2.4 * (1 - Math.cos(a)) / 2 * 1.6));
        }
        @Override public void frame(int age, Canvas c) {
            V goal = seen(from, way, to);
            if (goal.length() > 28) return;
            double t = span(age, 0, ticks), after = span(age, ticks, ticks + 13);
            V at = place(goal, t), ahead = place(goal, Math.min(1, t + .04)).sub(place(goal, Math.max(0, t - .04)));
            V lean = age < ticks && ahead.length() > .01 ? V.UP.add(ahead.unit().mul(.75 * swell(t))).unit() : V.UP;
            double thin = 1 - in(span(after, .55, 1)), wide = .5 + .12 * swell(t) + .55 * out(span(after, .2, 1));
            at = at.sub(up(2.15 * in(span(after, 0, .45))));
            if (thin > .02) { ring(c, 0, GOLD, at, lean, wide, 8, .1 * thin, age * .25); ring(c, 8, WARM, at.add(lean.mul(.07)), lean, wide * .84, 8, .06 * thin, age * .25); }
            if (age < ticks) for (int i = 1; i <= 3; i++) {
                double late = t - i * (ticks <= HOP ? .09 : .03);
                if (late <= 0) continue;
                lantern(c, 15 + i, place(goal, late), .26 - i * .04, age * .3 + i);
                c.beam(22 + i, i % 2 == 0 ? GOLD : WARM, place(goal, late), place(goal, late + (ticks <= HOP ? .09 : .03)), .1 - i * .015);
            }
            double cross = .34 * swell(after);
            if (cross > .03) { V high = goal.add(new V(.75, .9 + 1.1 * after, 0)); c.model(20, WARM, high, new V(cross, cross * .34, cross * .3), Quat.axis(V.UP, after * 2)); c.model(21, WARM, high, new V(cross * .34, cross, cross * .34), Quat.axis(V.UP, after * 2)); }
            if (age == 0) c.sound(Layer.BODY, "block.note_block.harp", .6f, ticks > HOP ? 1.2f : 1.7f);
            if (age == ticks) { wave(c, Layer.IMPACT, ParticleKind.END_ROD, goal.add(up(.2)), 8, .06); c.point(Layer.BODY, Paint.of(ParticleKind.HEART), goal.add(new V(-.5, 1.6, 0))); c.soundAt(Layer.IMPACT, goal, "block.amethyst_block.chime", .9f, 1.8f); }
        }
    }

    /** A healing that is passed on: one effect from the first halo to the last, however many it reaches. */
    static final class Passing implements Effect {
        private record Leg(Relay relay, V start, V way) {}
        private final Anchor body; private final V way; private final LightVfx.Mend mend; private final int longest;
        private final List<Leg> legs = new ArrayList<>(); private final List<Integer> begun = new ArrayList<>();
        /** The way is the direction the effect is shown with. */
        Passing(Anchor body, V way, int longest) { this.body = body; this.way = way; this.longest = longest; mend = new LightVfx.Mend(body); }
        /** The light sets off to somebody else now. */
        void leap(Anchor from, V toward, Anchor to, int ticks) {
            var frame = VfxMath.Frame.facing(body.start(), way, 0);
            legs.add(new Leg(new Relay(from, toward, to, ticks), frame.local(from.at()), new V(toward.dot(frame.right()), toward.dot(frame.up()), toward.dot(frame.forward()))));
        }
        @Override public int duration() { return LightVfx.Mend.TOUCH + longest + Relay.SINK + 2; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public boolean done(int age) {
            for (int i = 0; i < legs.size(); i++) if (i >= begun.size() || age - begun.get(i) < legs.get(i).relay.duration()) return false;
            return age > LightVfx.Mend.TOUCH + 1 && mend.done(age);
        }
        @Override public void frame(int age, Canvas c) {
            if (age < mend.duration() && !mend.done(age)) mend.frame(age, c.child(0, VfxMath.Frame.facing(body.start(), way, 0).local(body.at()), null));
            for (int i = 0; i < legs.size(); i++) {
                if (i >= begun.size()) begun.add(age);
                Leg leg = legs.get(i); int t = age - begun.get(i);
                if (t < leg.relay.duration()) leg.relay.frame(t, c.child(1 + i, leg.start, leg.way));
            }
        }
    }

    /**
     * The pillar of judgement on foot: it falls, splits into four slender posts under one golden roof, so that everybody inside stays
     * in sight, and strides over the ground. Phase counts the beats.
     */
    static final class Stride implements Effect {
        static final int BEAT = 6; static final double PACE = .25;
        private static final int TAIL = 11;
        private final LightVfx.Judgement fall; private final Anchor anchor; private final V way; private final double radius; private final int stay;
        private int beats, beaten = -100;
        private record Print(V at, int age) {}
        private final List<Print> prints = new ArrayList<>();
        /** The way is the direction the effect is shown with. */
        Stride(Anchor anchor, V way, double radius, List<V> corners, int stay) { this.anchor = anchor; this.way = way; this.radius = radius; this.stay = stay; fall = new LightVfx.Judgement(radius, corners, true); }
        @Override public int duration() { return Math.max(fall.duration(), LightVfx.Judgement.FALL + stay + TAIL); }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas canvas) {
            if (age < fall.duration()) fall.frame(age, canvas);
            V foot = VfxMath.Frame.facing(anchor.start(), way, 0).local(anchor.at());
            // With every beat it stamps its base into the ground.
            if (anchor.phase != beats) { beats = anchor.phase; beaten = age; prints.add(new Print(foot, age)); }
            Canvas ground = canvas.child(1, V.ZERO, null);
            for (int i = 0; i < Math.min(6, prints.size()); i++) {
                double left = 1 - in(span(age - prints.get(i).age, 4, 20)), side = radius * .55;
                if (left > .03) for (int k = 0; k < 4; k++) { V a = prints.get(i).at.add(VfxMath.polar(side, k * Math.PI / 2 + Math.PI / 4, .05)), b = prints.get(i).at.add(VfxMath.polar(side, (k + 1) * Math.PI / 2 + Math.PI / 4, .05)); ground.beam(i * 4 + k, k % 2 == 0 ? GOLD : WARM, a, b, .12 * left); }
            }
            walk(age, span(age, LightVfx.Judgement.FALL + stay, LightVfx.Judgement.FALL + stay + TAIL), canvas.child(0, foot, null));
        }
        private void walk(int age, double closing, Canvas c) {
            int t = age - LightVfx.Judgement.FALL;
            if (age <= LightVfx.Judgement.FALL - LightVfx.Judgement.DROP) return;
            double beat = Math.max(0, 1 - (age - beaten) / 5.0), gone = in(closing), ring = 1 - in(span(t, 0, 8));
            double y = 13 * (1 - in(span(age, LightVfx.Judgement.FALL - LightVfx.Judgement.DROP, LightVfx.Judgement.FALL)));
            double split = out(span(t, 2, 9)), lift = .22 * swell(beat), tall = 4.6 + 1.6 * (1 - split);
            if (split <= 0) LightVfx.Judgement.shaft(c, 0, radius, up(y), 0, t, ring);
            else if (gone < 1) {
                double apart = radius * (.16 + .5 * split), w = radius * (.22 - .07 * split) * (1 - gone);
                for (int i = 0; i < 4; i++) {
                    // Opposite posts step in turn.
                    V foot = VfxMath.polar(apart, i * Math.PI / 2 + Math.PI / 4, lift * (i % 2 == beats % 2 ? 1.6 : .3));
                    column(c, i, QUARTZ, foot, V.UP, tall, w, 0);
                    c.model(26 + i, GOLD, foot.add(up(.12)), new V(w * 1.7, .24, w * 1.7), Quat.IDENTITY);
                    column(c, 30 + i, WARM, foot.add(VfxMath.polar(w * .72, i * Math.PI / 2 + Math.PI / 4, .3)), V.UP, tall - .4, .07 + .05 * beat, 0);
                }
                double roof = (apart * 1.4142 + w * 1.9) * (1 - gone);
                c.model(34, GOLD, up(tall + lift + .1), new V(roof, .2, roof), Quat.IDENTITY);
                c.model(35, STONE, up(tall + lift + .3), new V(roof * .78, .22, roof * .78), Quat.IDENTITY);
                lantern(c, 36, up(tall + lift + .72), .42 * (1 - gone), age * .12);
            }
            double edge = out(span(t, 0, 5)) * (1 - closing);
            if (t >= 0 && edge > .03) {
                ring(c, 10, GOLD, up(.07), V.UP, radius * edge, 12, .1 + .09 * beat, 0);
                for (int i = 0; i < 4; i++) c.beam(22 + i, WARM, VfxMath.polar(radius * .62 * edge, i * Math.PI / 2 + t * .1, .08), VfxMath.polar(radius * (.9 + .15 * beat) * edge, i * Math.PI / 2 + t * .1, .08), .1);
                if (closing == 0) for (int i = 0; i < 2; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "quartz_block"), VfxMath.polar(radius * .5, noise(c.seed(), age + i) * 6.28, .1));
            }
            if (beat == 1) { wave(c, Layer.IMPACT, ParticleKind.END_ROD, up(.2), 10, .12); c.sound(Layer.IMPACT, "block.stone.hit", .8f, .6f); c.sound(Layer.IMPACT, "block.note_block.bell", .5f, 1.1f + beats * .08f); }
        }
    }

    /** Kite shields burst: a crown of rays breaks out all around, the halves whirl away, and one hard golden wave shows how far the light reaches. */
    static final class Shatter implements Effect {
        private final double radius;
        Shatter(double radius) { this.radius = radius; }
        @Override public int duration() { return 18; }
        @Override public void frame(int age, Canvas c) {
            double far = out(span(age, 0, 9)), fade = 1 - in(span(age, 5, 17));
            if (fade < .03) return;
            ring(c, 0, GOLD, up(.12), V.UP, .9 + (radius - .9) * far, 12, .16 * fade, 0);
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + .3, r = 1.1 + (radius - .7) * out(span(age, 0, 11));
                V way = VfxMath.polar(1, a, 0), at = VfxMath.polar(r, a, .8 + .09 * age - .012 * age * age);
                // The rays stand between the pieces like the points of a crown.
                double from = in(span(age, 3, 14)), to = out(span(age, 0, 5));
                V low = VfxMath.polar(1.1, a + .5, .25), high = VfxMath.polar(radius + .1, a + .5, 1.7);
                c.beam(12 + i, WARM, low.lerp(high, from), low.lerp(high, Math.max(to, from + .02)), .15 * fade); c.beam(30 + i, GOLD, low.lerp(high, from).sub(up(.09)), low.lerp(high, Math.max(to * .92, from + .02)).sub(up(.1)), .1 * fade);
                Quat spin = Quat.look(way, V.UP).mul(Quat.axis(V.FORWARD, (i % 2 == 0 ? 1 : -1) * age * .35)).mul(Quat.axis(LEFT, age * .2));
                c.model(18 + i, STONE, at, new V(.4, .82, .08).mul(fade), spin); c.model(24 + i, GOLD, at.add(spin.rotate(new V(i % 2 == 0 ? .2 : -.2, 0, 0)).mul(fade)), new V(.1, .92, .14).mul(fade), spin);
            }
            if (age == 0) {
                wave(c, Layer.IMPACT, ParticleKind.END_ROD, up(.5), 18, .22); wave(c, Layer.IMPACT, ParticleKind.CLOUD, up(.1), 8, .14);
                c.sound(Layer.IMPACT, "block.glass.break", .9f, 1.2f); c.sound(Layer.IMPACT, "block.bell.use", .8f, 1.6f); c.sound(Layer.BODY, "block.amethyst_block.resonate", .8f, 1.4f);
            }
        }
    }

    // ---- demonstrations

    static Preview demonstration(String skill) {
        Anchor a = new Anchor(V.ZERO);
        V middle = centre(TRIANGLE);
        return switch (skill) {
            case "light_mend_chain" -> {
                Anchor one = new Anchor(new V(3.2, 0, 1)), two = new Anchor(new V(-3, 0, 2.4));
                Passing light = new Passing(a, V.FORWARD, 2 * Relay.HOP);
                yield new Preview(sigil(Timeline.of(70).each(t -> {
                    if (t == LightVfx.Mend.TOUCH) light.leap(a, one.at(), one, Relay.HOP);
                    if (t == LightVfx.Mend.TOUCH + Relay.HOP) light.leap(one, two.at().sub(one.at()), two, Relay.HOP);
                }).add(0, light), new V(0, 0, -1.1), 9, 58), Stand.AHEAD);
            }
            case "light_tether" -> {
                V goal = middle, start = new V(1, 0, 13);
                Anchor foe = new Anchor(start);
                int at = 16, pull = at + Ribbon.THROW, end = pull + 9;
                yield new Preview(area(Timeline.of(64).each(t -> { foe.move(start.lerp(goal, smooth(span(t, pull, end)))); if (t >= end) foe.end(); }), TRIANGLE, 0, 54, true)
                        .each(t -> { if (t >= end) a.end(); }).add(at, new Ribbon(a, V.FORWARD, foe, .6, end - at)), Stand.FEET);
            }
            case "light_pillar_sweep" -> {
                Anchor shaft = new Anchor(V.ZERO);
                V from = new V(2.5, 0, 6);
                int fall = LightVfx.Judgement.FALL;
                yield new Preview(Timeline.of(76).each(t -> { double gone = Math.clamp(t - 4 - fall, 0, 30); shaft.move(new V(-gone * .17, 0, gone * Stride.PACE * .6)); shaft.phase = (int) (gone / Stride.BEAT); })
                        .add(4, new Stride(shaft, V.FORWARD, 2.2, List.of(), 30), from), Stand.FEET);
            }
            case "light_rewind" -> {
                V away = new V(0, 0, 9);
                a.value = .86;
                yield new Preview(sigil(Timeline.of(112).each(t -> { if (t >= 82) { a.phase = 1; a.end(); } }).add(0, new Dial(a, 120)).add(82, new Unwind(9), away, V.FORWARD.mul(-1)), new V(-2.6, 0, 1.5), 10, 100), Stand.AHEAD);
            }
            case "light_aegis_flash" -> {
                Anchor friend = new Anchor(new V(3, 0, 1.6));
                yield new Preview(Timeline.of(76).each(t -> { if (t >= 34) friend.end(); if (t >= 52) a.end(); }).add(0, new LightVfx.Aegis(List.of(a, friend), V.FORWARD, 60))
                        .add(34, new Shatter(3), friend.at()).add(52, new Shatter(3)), Stand.AHEAD);
            }
            case "light_bounty" -> {
                V foe = new V(0, 0, 4);
                Anchor head = new Anchor(foe).turn(new V(0, 0, -1));
                int end = 76;
                head.value = 1;
                Timeline stage = Timeline.of(118).each(t -> { head.value = Math.max(0, 1 - t / 130.0); head.phase = Math.clamp(t / 10 - 1, 0, 6); if (t >= end) head.end(); }).add(0, new Poster(head, 1.8, 130), foe);
                for (int i = 2; i < 8; i++) stage.add(i * 10, new Toll(3.4), foe.add(up(1)), i % 2 == 0 ? new V(0, 0, -1) : new V(-.7, 0, -.7));
                yield new Preview(sigil(stage.add(end, new Payday(1.8, List.of(new V(0, 0, 4), new V(2.8, 0, 1))), foe, new V(0, 0, -1)), foe, end + 2, 112), Stand.FEET);
            }
            default -> null;
        };
    }
}
