package com.customrpg.talents.series.dark;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.talents.series.dark.DarkVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the tailor does with a single needle: nail a shadow down, sew a wound, cut along the dotted line. */
final class Needlework {
    private Needlework() {}
    private static final V SIDE = new V(1, 0, 0);

    /** A long needle flies into the shadow of an enemy and holds it like a peg holds a tent. A chalk line shows how far the shadow gives. */
    static final class Nail extends TrackedEffect {
        /** Ticks it is drawn back before it leaves. */
        private static final int WIND = 2, CHALK = 12;
        /** Ticks from the hand into the ground. */
        static int flight(double distance) { return WIND + Math.clamp((int) Math.ceil(distance / 3.2), 3, 6); }
        private final Anchor prey; private final V hand; private final int fly, tugs; private final double leash;
        private int landed = -1, tugged = -100, seen = 1;
        /** The anchor is the place in the shadow; its phase is 1 once the needle sticks and grows with every tug. */
        Nail(Anchor anchor, Anchor prey, V hand, int fly, int ticks, double leash, int tugs) { super(anchor, fly + ticks + 10, 10); this.prey = prey; this.hand = hand; this.fly = fly; this.leash = leash; this.tugs = tugs; }
        @Override public V direction() { return V.FORWARD; }
        @Override public double extent() { return 26; }
        private V path(double u) { V from = hand.sub(anchor.at()); return VfxMath.bezier(from, from.mul(.62).add(new V(0, 1.5, 0)), from.mul(.12).add(new V(0, 2.6, 0)), V.ZERO, u); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase > 0 && landed < 0) { landed = age; land(c); }
            if (anchor.phase > seen) { seen = anchor.phase; tugged = age; }
            V foot = prey.at().sub(anchor.at()), from = hand.sub(anchor.at());
            double size = 2.4 * Math.clamp(anchor.value / 1.9, 1, 1.5);
            if (landed < 0) {
                double u = Math.min(1, span(age, WIND, fly + 1)), drawn = swell(span(age, 0, WIND + 1)) * .45;
                V at = path(u), way = path(Math.min(1, u + .04)).sub(path(Math.max(0, u - .04))).unit();
                needle(c, 0, at.sub(way.mul(drawn)).add(way.mul(.4)), way, 1.1 + (size - 1.1) * smooth(u));
                tail(c, from, at.sub(way.mul(.7 + 1.1 * u)), age < WIND ? 0 : .25, .035);
                if (age == 0) { c.soundAt(Layer.IMPACT, from, "item.trident.throw", .55f, 1.6f); c.soundAt(Layer.BODY, from, "block.tripwire.attach", .4f, 1.6f); }
                return;
            }
            int t = age - landed, torn = age - tugged;
            double far = Math.hypot(foot.x(), foot.z()), tight = smooth(span(far, leash * .45, leash)), hit = torn < 9 ? 1 - torn / 9.0 : 0;
            V toPrey = new V(foot.x(), 0, foot.z()).unit(), back = new V(from.x(), 0, from.z()).unit();
            // The more it was pulled at, the less of it is left in the ground.
            double loose = (seen - 1.0) / tugs, wobble = .34 * Math.sin(t * 1.9) * Math.max(0, 1 - t / 9.0) + .3 * hit * Math.sin(torn * 1.7);
            boolean out = seen > tugs && closing > 0;
            V stand = V.UP.add(back.mul(.42 * (1 - tight))).add(toPrey.mul(.5 * tight + .5 * hit)).add(V.UP.cross(toPrey).mul(wobble)).unit();
            V tip = new V(0, -.5 + .3 * loose, 0);
            if (out) { stand = VfxMath.rotate(stand, V.UP.cross(toPrey), closing * 7); tip = tip.add(new V(0, 2.4 * out(closing), 0)).add(toPrey.mul(1.2 * closing)); }
            needle(c, 0, tip, stand.mul(-1), size * (1 - in(closing)));
            double slack = span(t, 0, 5);
            if (t < 9) tail(c, from, stand.mul(size * .67), .25 + 1.1 * slack, .04 * (1 - in(span(t, 3, 9))));
            shadow(c, foot, tight, hit, closing);
            chalk(c, t, far, hit, closing);
            // The hole in the ground: cloth that was pierced curls up around the needle.
            for (int i = 0; i < 5; i++) {
                double a = i * Math.PI * .4 + .4, up = pop(span(t, 0, 4)) * (1 - in(closing)), steep = .75 + .5 * hit;
                V o = VfxMath.polar(1, a, 0), lip = o.mul(Math.cos(steep)).add(new V(0, Math.sin(steep), 0));
                if (up > .05) c.model(30 + i, i % 2 == 0 ? INK : SEAM, o.mul(.14).add(lip.mul(.17 * up)), new V(.26 * up, .36 * up, .035), orient(lip, o));
            }
            if (torn == 0) {
                c.sound(Layer.IMPACT, "item.lead.tied", 1f, .6f); c.sound(Layer.IMPACT, "item.crossbow.loading_end", .7f, .7f + .12f * seen); c.soundAt(Layer.BODY, foot, "block.wool.break", .8f, .7f);
                for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed() + age, i).sub(toPrey.mul(.8))), foot.add(new V(0, .3, 0)));
            }
            if (closing > 0 && closing < .11) { c.sound(Layer.IMPACT, "item.lead.break", .8f, out ? .7f : 1.2f); if (out) c.sound(Layer.BODY, "item.trident.return", .5f, 1.5f); }
        }
        private void land(Canvas c) {
            c.sound(Layer.IMPACT, "item.trident.hit_ground", .8f, 1.15f); c.sound(Layer.BODY, "block.wool.hit", 1f, .6f);
            for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed(), i).add(new V(0, .6, 0))), new V(0, .1, 0));
        }
        /** 5 slots. The thread that hangs from the eye of the needle back to the hand. */
        private static void tail(Canvas c, V hand, V eye, double sag, double thin) {
            if (thin < .006) return;
            V before = hand;
            for (int i = 1; i <= 5; i++) { double u = i / 5.0; V next = hand.lerp(eye, u).sub(new V(0, Math.sin(Math.PI * u) * sag, 0)); c.beam(7 + i, THREAD, before, next, thin); before = next; }
        }
        /** 13 slots. The shadow itself is the leash: it lies at the feet of its owner and stretches as far as it must. */
        private void shadow(Canvas c, V foot, double tight, double hit, double closing) {
            double far = Math.hypot(foot.x(), foot.z()), own = Math.max(1, anchor.value), tall = Math.max(own, far / .6), gone = in(closing);
            V head = far < .2 ? V.FORWARD : new V(-foot.x(), 0, -foot.z()).unit(), side = V.UP.cross(head);
            Puppet p = new Puppet(c, 40, foot.add(new V(0, .045, 0)), Puppet.lying(head).mul(Quat.axis(V.FORWARD, .1 * hit * Math.sin(hit * 20))), 1.15 * own * (1 - .3 * tight) * (1 - gone), Math.max(.02, tall * (1 - gone)));
            p.thick = .03; p.edge = .05 + .05 * hit; p.rim = hit > .35 ? HOT : SEAM;
            if (gone < .95) p.body(0, .5 + 1.1 * tight, .5 + 1.1 * tight, .13 * (1 - tight) + .05, false);
            // A pull runs through it like through a rope.
            if (hit > .05) { V mid = foot.mul(.5).add(side.mul(.35 * hit * Math.sin(hit * 14))).add(new V(0, .12 + .4 * hit, 0)); thread(c, 14, HOT, new V(0, .5, 0), mid, .07 * hit); thread(c, 15, HOT, mid, foot.add(new V(0, .25, 0)), .07 * hit); }
        }
        /** 12 slots. As far as the shadow gives. It lights up where the prisoner strains against it. */
        private void chalk(Canvas c, int t, double far, double hit, double closing) {
            V foot = prey.at().sub(anchor.at());
            for (int i = 0; i < CHALK; i++) {
                double a = i * Math.PI * 2 / CHALK, drawn = pop(span(t, 1 + i * .45, 4 + i * .45)) * (1 - in(closing));
                if (drawn < .05) continue;
                V o = VfxMath.polar(1, a, 0); double near = o.dot(new V(foot.x(), 0, foot.z()).unit()), strain = span(far, leash * .6, leash) * Math.max(0, near - .55) * 2.2;
                double at = leash + .28 * strain + .45 * hit * Math.max(0, near) + .5 * closing;
                c.model(18 + i, strain > .35 || t < 4 + i * .45 ? HOT : THREAD, o.mul(at).add(new V(0, .06, 0)), new V(.09 + .06 * strain, .04, .72 * drawn), Quat.look(new V(o.z(), 0, -o.x())));
            }
        }
    }

    /** A wound is sewn up like a torn sleeve: the needle goes in at the chest and out at the back, and its thread comes out of the enemies' shadows. */
    static final class Mend extends TrackedEffect {
        /** The ticks at which a loop is drawn tight, and when the whole seam holds. */
        static final int FIRST = 4, GAP = 4, LOOPS = 3, TIGHT = 13;
        private static final int ROW = 5;
        /** From the left shoulder to the right hip, always below the eyes. */
        private static final V TOP = new V(.21, 1.22, 0), END = new V(-.21, .72, 0), DOWN = END.sub(TOP).unit(), OVER = V.FORWARD.cross(DOWN);
        private static final double DEEP = .2;
        private final List<V> shadows;
        /** The anchor stays on the patient and turns with them; phase 1 means that a blow has split the seam. */
        Mend(Anchor anchor, List<V> shadows, int hold) { super(anchor, TIGHT + hold + 10, 10); this.shadows = List.copyOf(shadows); }
        @Override public double extent() { return 24; }
        private static V loop(double u) { double a = Math.PI * 2 * LOOPS * u + .5; return TOP.lerp(END, u).add(V.FORWARD.mul(.82 * Math.cos(a))).add(OVER.mul(.2 * Math.sin(a))); }
        @Override protected void draw(int age, double closing, Canvas c) {
            boolean split = anchor.phase > 0;
            double u = span(age, 0, TIGHT - 1), flash = age >= TIGHT ? Math.max(0, 1 - (age - TIGHT) / 6.0) : 0, fade = split ? 0 : in(closing);
            if (age < TIGHT) {
                V tip = loop(u), way = loop(u + .015).sub(loop(u - .015)).unit();
                needle(c, 0, tip.add(way.mul(.3)), way, 1.05 * out(span(age, -1, 2)));
                V before = null;
                for (int i = 0; i <= 6; i++) { V next = i == 6 ? tip.sub(way.mul(.62)) : loop(Math.max(0, u - .3 * (1 - i / 6.0))); if (before != null) c.beam(7 + i, THREAD, before, next, .045); before = next; }
            }
            for (int s = 0; s < 2; s++) {
                V face = V.FORWARD.mul(s == 0 ? DEEP : -DEEP);
                double sewn = out(span(age, 2, TIGHT - 1)) * (1 - fade);
                if (!split && sewn > .05) c.model(14 + s, INK, TOP.lerp(END, sewn / 2).add(face.mul(.96)), new V(.1, .7 * sewn, .03), orient(DOWN, V.FORWARD));
                // A patch over the worst of it.
                if (!split && sewn > .4) c.model(41 + s, SEAM, TOP.lerp(END, .5).add(face.mul(.9)), new V(.36, .36, .02).mul(pop(span(sewn, .4, 1))), orient(OVER.lerp(V.UP, .5), V.FORWARD));
                for (int i = 0; i < ROW; i++) {
                    double place = (i + .5) / ROW, t = age - place * (TIGHT - 2) - s, in = pop(span(t, 0, 3)) * (1 - fade);
                    if (in < .05) continue;
                    V at = TOP.lerp(END, place).add(face), along = OVER.add(DOWN.mul(i % 2 == 0 ? .35 : -.35)).unit(); double length = .3;
                    if (split) {
                        // Every stitch jumps out of the cloth.
                        double far = out(closing); length *= 1 - in(closing);
                        at = at.add(face.unit().mul(1.1 * far)).add(OVER.mul(.7 * far * jitter(c.seed(), i + s * 7))).add(new V(0, .5 * swell(closing) - .5 * closing, 0)); along = VfxMath.rotate(along, V.FORWARD, closing * 6 * (i % 2 == 0 ? 1 : -1));
                    }
                    c.model(16 + s * ROW + i, split || flash > 0 || t < 3 ? HOT : THREAD, at, new V(.06 + .04 * flash, length * in * (1 + .25 * flash), .05), orient(along, V.FORWARD));
                }
            }
            if (age < TIGHT + 5) threads(age, c);
            if (age == 0) { c.sound(Layer.IMPACT, "ui.loom.select_pattern", .9f, 1.1f); c.sound(Layer.BODY, "item.armor.equip_leather", .7f, 1.4f); }
            if (age >= FIRST && age < TIGHT && (age - FIRST) % GAP == 0) { c.sound(Layer.IMPACT, "block.wool.place", .9f, 1.1f + .02f * age); c.sound(Layer.BODY, "block.tripwire.attach", .45f, 1.2f + .04f * age); }
            if (age == TIGHT) {
                c.sound(Layer.IMPACT, "item.lead.tied", .9f, 1.3f); c.sound(Layer.BODY, "block.amethyst_block.chime", .8f, .8f);
                for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.dust(0xC79BFF, .9f), TOP.lerp(END, i / 11.0).add(new V(i % 4 < 2 ? .35 : -.35, -.15, i % 2 == 0 ? .3 : -.3)));
            }
            if (split && closing < .11) {
                c.sound(Layer.IMPACT, "item.lead.break", 1f, .8f); c.sound(Layer.IMPACT, "block.wool.break", 1f, .8f); c.sound(Layer.BODY, "block.tripwire.detach", .8f, .7f);
                for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed(), i)), new V(0, 1.05, .3));
            }
        }
        /** 3 slots for each shadow. It gives a thread, and what is good for the patient runs along it. */
        private void threads(int age, Canvas c) {
            Frame frame = Frame.facing(anchor.at(), anchor.direction() == null ? V.FORWARD : anchor.direction(), 0);
            for (int i = 0; i < shadows.size(); i++) {
                V from = frame.local(shadows.get(i)).add(new V(0, .1, 0)), to = new V(i % 2 == 0 ? .28 : -.28, .8, 0);
                double head = out(span(age, i * .6, 4 + i * .6)), end = in(span(age, TIGHT - 5 + i * .5, TIGHT + 2 + i * .5));
                if (head <= 0 || end >= 1) continue;
                V a = hang(from, to, end, .9), b = hang(from, to, head, .9);
                if (b.sub(a).length() < .1) continue;
                V mid = hang(from, to, (end + head) / 2, .9);
                thread(c, 26 + i * 3, THREAD, a, mid, .05); thread(c, 27 + i * 3, THREAD, mid, b, .05);
                double bead = span((age + i * 2) % 6, 0, 5);
                if (bead > end && bead < head) c.model(28 + i * 3, HOT, hang(from, to, bead, .9), .15, Quat.axis(new V(1, 1, 0), age * .5));
            }
        }
        private static V hang(V from, V to, double u, double sag) { return from.lerp(to, u).add(new V(0, Math.sin(Math.PI * u) * -.25 * sag + u * (1 - u) * .4, 0)); }
    }

    /** "Cut here": a dotted line between somebody and their shadow, and the cloth springs apart along it. */
    static final class Snip implements Effect {
        private final V side; private final double tall;
        Snip(V side, double tall) { this.side = side; this.tall = tall; }
        @Override public int duration() { return 18; }
        @Override public void frame(int age, Canvas c) {
            V line = V.UP.cross(side).unit(); double wide = .5 * Math.clamp(tall / 1.8, .8, 1.8), gone = in(span(age, 9, 17));
            for (int i = 0; i < 5; i++) {
                double t = age - i * .7, on = pop(span(t, 0, 3)) * (1 - gone);
                V at = line.mul((i - 2) * .44 * wide * 1.2).add(side.mul(.3 + .5 * out(span(t, 3, 9)))).add(new V(0, .1, 0));
                if (on > .05) c.model(i, HOT, at, new V(.08 * on, .05, .3 * wide * on), Quat.look(line));
            }
            for (int s = -1; s <= 1; s += 2) {
                // Both edges of the cut curl up and lie down again.
                double curl = 1.25 * swell(span(age, 1, 12)), open = out(span(age, 1, 6)), width = .36 * wide * (1 - gone);
                V o = side.mul(s), wing = o.mul(Math.cos(curl)).add(new V(0, Math.sin(curl), 0)), root = side.mul(.42).add(o.mul(.16 * open)).add(new V(0, .06, 0));
                if (width > .03) { c.model(s < 0 ? 5 : 6, INK, root.add(wing.mul(width / 2)), new V(width, .035, 2.1 * wide), Quat.look(line, line.cross(wing).mul(-1))); c.model(s < 0 ? 7 : 8, SEAM, root.add(wing.mul(width)), new V(.06, .05, 2.14 * wide), Quat.look(line, line.cross(wing).mul(-1))); }
            }
            for (int i = 0; i < 4; i++) scrap(c, 9 + i, line.mul(jitter(c.seed(), i) * wide).add(side.mul(.4)).add(new V(0, .7 + .3 * i, 0)), age - 2 - i, i);
            if (age == 0) { c.sound(Layer.IMPACT, "item.shears.snip", 1f, .7f); c.sound(Layer.BODY, "block.wool.break", .7f, 1.1f); }
        }
    }
}
