package com.customrpg.talents.series.hunter;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.hunter.HunterVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What ties a body down: gum that stretches and snaps back, and a chain that passes judgement. */
final class BondVfx {
    private BondVfx() {}
    private static final Look LINK = Look.block("iron_chain[axis=y]"), BRIGHT = Look.block("weathered_copper_chain[axis=y]");
    /** Where the caster's right hand holds the near end. */
    private static final V HAND = new V(-.42, 1.02, .4);

    // ---- gum

    /** One string. The series moves its end: first with the thrown blob, then with the body it stuck to. */
    static final class Strand {
        Anchor end;
        boolean stuck, lost;
        Strand(Anchor end) { this.end = end; }
    }
    /**
     * Strings of gum from the caster's hand to bodies: fat at both ends, thin in the middle, thinner the farther they
     * are pulled. Phase 1 of the anchor pulls the bodies in, phase 2 lets go and everything flies to the knot.
     */
    static final class Gum extends TrackedEffect {
        static final int CRASH = 7;
        private final List<Strand> strands; private final boolean staged;
        private final Map<Strand, Integer> stuck = new HashMap<>(), lost = new HashMap<>();
        private int snapped = -1;
        /** Where the strings meet once the caster lets go. */
        V knot = V.ZERO;
        Gum(Anchor body, List<Strand> strands, int ticks, boolean staged) { super(body, ticks, 3); this.strands = strands; this.staged = staged; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase > 0 && snapped < 0) {
                snapped = age;
                c.sound(Layer.IMPACT, "entity.slime.jump", 1, 1.7f); c.sound(Layer.IMPACT, "entity.fishing_bobber.retrieve", .8f, .6f);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.slime.squish", .8f, 1.5f); c.sound(Layer.BODY, "entity.fishing_bobber.throw", .6f, .7f); }
            double snap = snapped < 0 ? 0 : span(age, snapped, snapped + 5), gone = 1 - in(closing);
            V meeting = seen(c, staged, knot), near = anchor.phase == 2 ? HAND.lerp(meeting, in(snap)) : HAND;
            boolean rich = strands.size() <= 2;
            int parts = strands.size() == 1 ? 12 : rich ? 9 : 8, each = parts * (rich ? 2 : 1) + 3;
            c.model(0, GUM_CORE, near, new V(.19, .19, .19).mul(gone * (1 + .1 * Math.sin(age * .5))), Quat.axis(new V(1, 1, 0), age * .1));
            for (int j = 0; j < strands.size(); j++) {
                Strand strand = strands.get(j);
                V end = seen(c, staged, strand.end.at());
                if (strand.stuck && stuck.putIfAbsent(strand, age) == null) c.soundAt(Layer.IMPACT, end, "entity.slime.attack", .8f, 1.3f);
                if (strand.lost) {
                    lost.putIfAbsent(strand, age);
                    double back = in(span(age, lost.get(strand), lost.get(strand) + 6));
                    if (back >= 1) continue;
                    end = end.lerp(near, back);
                }
                string(c, 1 + j * each, parts, rich, near, end, strand.stuck ? age - stuck.get(strand) : -1, age + j * 5, snap, gone);
            }
        }
        private void string(Canvas c, int slot, int parts, boolean rich, V from, V to, int since, double time, double snap, double gone) {
            V way = to.sub(from);
            double length = way.length();
            if (length < .12) return;
            V across = V.UP.cross(way).unit();
            boolean held = since >= 0, taut = snapped >= 0;
            // Slack gum hangs; stretched gum hums; gum that just hit something still swings.
            double sag = held && !taut ? Math.max(0, 1 - length / 7.5) * 1.15 * out(span(since, 2, 10)) : 0, tense = Math.clamp((length - 5) / 7, 0, 1);
            double swing = !held ? .16 * Math.sin(time * .9) : taut ? 0 : .45 * Math.exp(-since / 5.0) * Math.cos(since * 1.1) + .03 * tense * Math.sin(time * 2.6);
            double girth = Math.clamp(1.3 - .062 * length, .42, 1.3) * (1 + .55 * snap) * (1 + .07 * Math.sin(time * .45)) * gone;
            // Two threads wound around each other, thick at the ends and nearly one where they are pulled thin.
            V up = way.cross(across).unit();
            double turns = 1.2 + .22 * length;
            for (int thread = 0; thread < (rich ? 2 : 1); thread++) {
                V before = null; double wideBefore = 0;
                for (int k = 0; k <= parts; k++) {
                    double t = k / (double) parts, width = (.06 + .17 * Math.pow(Math.abs(2 * t - 1), 1.7)) * girth, a = t * turns * Math.PI * 2 + thread * Math.PI + time * .09;
                    V next = from.lerp(to, t).add(new V(0, -sag * Math.sin(Math.PI * t), 0)).add(across.mul(swing * Math.sin(Math.PI * 2 * t) * Math.sin(Math.PI * t)));
                    if (rich) next = next.add(across.mul(Math.cos(a) * width * .62)).add(up.mul(Math.sin(a) * width * .62));
                    if (k > 0) c.beam(slot + thread * parts + k - 1, thread == 0 ? GUM_CORE : GUM_LIGHT, before, next, (width + wideBefore) * .5 * (rich ? 1 : 1.25));
                    before = next; wideBefore = width;
                }
            }
            // The far end: a flying drop, or a splat that clings to the body and beats.
            int blob = slot + parts * (rich ? 2 : 1);
            V face = way.unit(), at = held ? to.sub(face.mul(.3)) : to;
            double beat = gone * (1 + .1 * Math.sin(time * .5)), spread = held ? pop(span(since, 0, 5)) : 0;
            c.model(blob, GUM_DEEP, at, held ? new V(.3 + .34 * spread, .3 + .2 * spread, .17).mul(beat) : new V(.26, .26, .46).mul(gone), Quat.look(face).mul(Quat.axis(V.FORWARD, .3)));
            c.model(blob + 1, GUM_CORE, at.sub(face.mul(.02)), held ? new V(.22 + .2 * spread, .24 + .4 * spread, .16).mul(beat) : new V(.34, .34, .2).mul(gone), Quat.look(face).mul(Quat.axis(V.FORWARD, -.45)));
            if (held) c.beam(blob + 2, GUM_CORE, at.add(new V(0, -.2, 0)), at.add(new V(.04 * Math.sin(time * .2), -.25 - .5 * spread * (.75 + .25 * Math.sin(time * .17)), 0)), .09 * beat);
        }
    }
    /** Gum thrown apart by a crash, then pulled together again by itself. */
    static final class Splash implements Effect {
        private final double size;
        Splash(double size) { this.size = size; }
        @Override public int duration() { return 17; }
        @Override public void frame(int age, Canvas c) {
            double apart = age <= 5 ? out(span(age, 0, 5)) : 1 - smooth(span(age, 5, 12)), gone = 1 - in(span(age, 12, 17));
            for (int i = 0; i < 9; i++) {
                V way = scatter(c.seed(), i);
                way = new V(way.x(), Math.abs(way.y()) * .8 - .1, way.z()).unit();
                double far = size * apart * (.7 + .6 * noise(c.seed(), i + 40)), fat = (.2 - .08 * apart) * size * gone;
                V half = way.mul(far * .5).add(new V(0, -.06 * far * span(age, 2, 8), 0)), tip = way.mul(far).add(new V(0, -.3 * far * span(age, 2, 8), 0));
                // Each strand is fat at its root, thin behind the drop at its end.
                if (far > .08) { c.beam(i, i % 3 == 0 ? GUM_LIGHT : GUM_CORE, V.ZERO, half, fat); c.beam(9 + i, i % 3 == 0 ? GUM_LIGHT : GUM_CORE, half, tip, fat * .5); }
                c.model(18 + i, i % 2 == 0 ? GUM_LIGHT : GUM_CORE, tip, new V(1, 1, 1.5).mul((.07 + .1 * noise(c.seed(), i + 70)) * size * gone), Quat.look(way));
            }
            // What is left in the middle wobbles flat and tall until it is still.
            double wobble = .45 * Math.exp(-age / 6.0) * Math.cos(age * 1.1), lump = (.2 + .2 * (1 - apart)) * size * gone;
            for (int i = 0; i < 3; i++) c.model(27 + i, i == 1 ? GUM_LIGHT : GUM_CORE, V.ZERO, new V(1 + wobble, 1 - wobble, 1 + wobble).mul(lump), Quat.axis(new V(i == 0 ? 1 : .3, i == 1 ? 1 : .2, i == 2 ? 1 : .4), .9 + i + age * .05));
            if (age < 10) flare(c, 30, STICKY, GUM_CORE, V.ZERO, V.UP, 6, size * 1.1, age);
            if (age == 0) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, (int) (10 * size), .35);
                for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.dust(PINK, 1.6f), scatter(c.seed(), i + 100).mul(size * .6));
                c.sound(Layer.IMPACT, "entity.slime.attack", 1, .8f); c.sound(Layer.IMPACT, "entity.player.attack.knockback", .9f, .8f); c.sound(Layer.IMPACT, "item.mace.smash_ground", .5f, 1.5f);
            }
            if (age == 12) c.sound(Layer.BODY, "entity.slime.squish_small", .6f, 1.6f);
        }
    }

    // ---- the chain

    /** What the chain holds. While it flies, the anchor is its tip; once closed, the feet of the prey. */
    static final class Grip {
        Anchor end;
        boolean closed;
        double width = .6, height = 1.8;
        int squeezes;
        Grip(Anchor end) { this.end = end; }
    }
    private static void link(Canvas c, int slot, V a, V b, double size, int twist) {
        V along = b.sub(a);
        if (along.length() < .02 || size < .03) return;
        c.model(slot, BRIGHT, a.lerp(b, .5), new V(size, along.length() * 1.12, size), Quat.stand(along).mul(Quat.axis(V.UP, twist % 2 * Math.PI / 2 + Math.PI / 4)));
    }
    /** Links run out of the hand, wind around a body from the feet up, and draw tight with every squeeze. */
    static final class Chain extends TrackedEffect {
        private static final int COIL = 16, LEASH = 10;
        private static final double TURNS = 2.4;
        private final Grip grip; private final int form; private final boolean staged;
        private int closedAt = -1, squeezes, squeezed = -100;
        Chain(Anchor body, Grip grip, int form, int ticks, boolean staged) { super(body, ticks, 8); this.grip = grip; this.form = form; this.staged = staged; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V end = seen(c, staged, grip.end.at());
            if (age == 0) { c.sound(Layer.IMPACT, "block.chain.break", 1, .7f); c.sound(Layer.IMPACT, "item.trident.throw", .5f, .8f); }
            if (grip.closed && closedAt < 0) { closedAt = age; c.soundAt(Layer.IMPACT, end, "block.chain.place", 1, .6f); c.soundAt(Layer.IMPACT, end, "item.armor.equip_chain", 1, .6f); }
            if (grip.squeezes != squeezes) {
                squeezes = grip.squeezes; squeezed = age;
                c.soundAt(Layer.IMPACT, end, "block.chain.place", 1, .5f + .15f * squeezes); c.soundAt(Layer.IMPACT, end, "block.chain.fall", .8f, .6f);
                for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.CRIT, VfxMath.polar(1, i * .785, .2), .25), end.add(new V(0, grip.height * .5, 0)));
            }
            if (closedAt < 0) fly(c, age, end, closing); else hold(c, age, age - closedAt, end, closing);
        }
        private void fly(Canvas c, int age, V tip, double closing) {
            V way = tip.sub(HAND);
            if (way.length() < .3) return;
            V across = V.UP.cross(way).unit(), before = HAND;
            int links = 14;
            for (int k = 1; k <= links; k++) {
                double t = k / (double) links, whip = .3 * Math.sin(Math.PI * t) * Math.sin(t * 8 - age * 1.4);
                V next = HAND.lerp(tip, t).add(across.mul(whip)).add(new V(0, whip * .5 - closing * t * 1.2, 0));
                link(c, k, before, next, 1.25 * (1 - closing), k);
                before = next;
            }
            spike(c, 18, GOLD, tip.sub(way.unit().mul(.2)), way, .8 * (1 - closing) + .02, .24);
        }
        private void hold(Canvas c, int age, int t, V feet, double closing) {
            double wind = out(span(t, 0, 7)), open = in(closing), tight = .09 * swell(span(age, squeezed, squeezed + 6)), top = grip.height * .78;
            double radius = grip.width / 2 + .17 + .95 * (1 - wind) - tight;
            V before = coil(0, radius, wind, top, feet, open);
            for (int k = 1; k <= COIL; k++) {
                V next = coil(k / (double) COIL, radius, wind, top, feet, open);
                // Set free, every link drops away by itself.
                if (closing == 0) link(c, k, before, next, 1.35 + 2 * tight, k);
                else {
                    V at = before.lerp(next, .5), outward = at.sub(feet).scale(new V(1, 0, 1)).unit();
                    c.model(k, LINK, at.add(outward.mul(closing * (.5 + noise(c.seed(), k)))).sub(new V(0, Math.min(at.y() - feet.y(), closing * closing * 1.6), 0)), new V(.8, .45, .8).mul(1 - open), Quat.axis(scatter(c.seed(), k), closing * 4 + k));
                }
                before = next;
            }
            V knot = coil(.97, radius, wind, top, feet, 0), hand = HAND;
            if (closing == 0) for (int k = 0; k < LEASH; k++) {
                double sag = .1 + .5 * swell(span(age, squeezed, squeezed + 5)) * .3;
                link(c, COIL + 1 + k, hang(hand, knot, sag, k / (double) LEASH), hang(hand, knot, sag, (k + 1) / (double) LEASH), 1.05, k);
            }
            // A golden lock falls shut over the chest.
            V front = hand.sub(feet).scale(new V(1, 0, 1)).unit(), lock = feet.add(front.mul(grip.width / 2 + .26 - tight)).add(new V(0, grip.height * .56, 0));
            double shut = pop(span(t, 4, 8)) * (1 - open);
            if (shut > .02) { c.model(30, GOLD, lock, new V(.34, .3, .16).mul(shut), Quat.look(front)); c.model(31, EMERALD, lock.add(front.mul(.07 * shut)), new V(.12, .15, .06).mul(shut), Quat.look(front)); }
            if (t == 6) c.soundAt(Layer.IMPACT, lock, "block.iron_trapdoor.close", .8f, 1.5f);
            if (form == 0) return;
            for (int i = 0; i < 4; i++) {
                double fall = in(span(t, 4 + i, 8 + i)), shown = span(t, 3 + i, 5 + i) * (1 - open), a = Math.PI / 4 + i * Math.PI / 2;
                if (shown <= 0) continue;
                V outward = VfxMath.polar(1, a, 0), foot = feet.add(outward.mul(grip.width / 2 + 1.15)).add(new V(0, 2.4 * (1 - fall) - .25, 0)), lean = outward.mul(.35).add(V.UP).unit();
                column(c, 32 + i * 4, ORE, foot, lean, 1.0 * shown, .13, .3);
                c.model(33 + i * 4, GOLD, foot.add(lean.mul(1.0 * shown)), new V(.32, .14, .32).mul(shown), Quat.stand(lean));
                V eyelet = foot.add(lean.mul(.8)), body = feet.add(outward.mul(radius * .8)).add(new V(0, grip.height * .42, 0));
                if (fall >= 1) { link(c, 34 + i * 4, eyelet, eyelet.lerp(body, .5).sub(new V(0, .06, 0)), .6 * shown, i); link(c, 35 + i * 4, eyelet.lerp(body, .5).sub(new V(0, .06, 0)), body, .6 * shown, i + 1); }
                if (t == 8 + i) { c.soundAt(Layer.IMPACT, foot, "item.trident.hit_ground", .6f, 1.1f + .1f * i); for (int k = 0; k < 4; k++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.CRIT, new V(outward.x(), 1, outward.z()), .2), foot.add(new V(0, .3, 0))); }
            }
        }
        private static V coil(double share, double radius, double wind, double top, V feet, double open) {
            return feet.add(VfxMath.polar(radius + .25 * open, share * TURNS * Math.PI * 2 - (1 - wind) * 4, .16 + (top - .16) * share * (.35 + .65 * wind)));
        }
        private static V hang(V from, V to, double sag, double t) { return from.lerp(to, t).sub(new V(0, Math.sin(Math.PI * t) * sag, 0)); }
    }
    /** The verdict: a golden nail circles the condemned and drives itself in whenever the anchor's phase rises. */
    static final class Verdict extends TrackedEffect {
        private final double height, width;
        private int stabs, stabbed = -100;
        Verdict(Anchor anchor, double height, double width, int ticks) { super(anchor, ticks, 6); this.height = height; this.width = width; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != stabs) { stabs = anchor.phase; stabbed = age; }
            int t = age - stabbed;
            double grown = pop(span(age, 0, 6)) * (1 - in(closing)), drive = t < 2 ? in(t / 2.0) : 1 - smooth(span(t, 4, 11)), turn = age * .045;
            if (grown < .02) return;
            V heart = new V(0, height * .62, 0), from = VfxMath.polar(1, turn, .8).unit(), tip = heart.add(from.mul(width * .5 + .12 + .75 * (1 - drive)));
            column(c, 0, GOLD, tip.add(from.mul(.16)), from, .78 * grown, .12 * grown, 0);
            column(c, 1, SUN, tip, from, .3 * grown, .06 * grown, .78);
            c.model(2, GOLD, tip.add(from.mul(.95 * grown)), new V(.36, .1, .36).mul(grown), Quat.stand(from));
            c.model(3, EMERALD, tip.add(from.mul(1.04 * grown)), .17 * grown, Quat.stand(from).mul(Quat.axis(V.UP, .78)));
            double flash = t < 8 ? 1 - t / 8.0 : 0;
            runes(c, 4, "judgment", flash > 0 ? 0xFFFFFFFF : 0xFFFFCF40, new V(0, .04, 0), width * .5 + .75 + .25 * flash, -turn, (.42 + .14 * flash) * grown);
            if (t < 8) ring(c, 12, SUN, heart, from, .2 + .9 * out(t / 8.0), 8, .08 * (1 - t / 8.0) + .004, 0);
            if (t == 1) { burst(c, Layer.IMPACT, ParticleKind.CRIT, heart, 8, .3); c.sound(Layer.IMPACT, "item.trident.hit", .8f, 1.4f); c.sound(Layer.IMPACT, "block.bell.use", .35f, 1.8f); }
            if (age == 0) c.sound(Layer.WARNING, "block.bell.use", .6f, 1.2f);
        }
    }

    // ---- the holy chain

    /**
     * The same chain with another errand: golden links wind loosely around somebody in need, below the eyes, and light runs
     * along them into the body. One's own chain rises from the ground and needs no hand.
     */
    static final class Holy extends TrackedEffect {
        /** When it touches, and with that heals. */
        static final int TOUCH = 5;
        private static final int LIFE = 30, COIL = 22, LEASH = 9;
        private final Anchor friend; private final boolean own, staged; private final int form;
        Holy(Anchor giver, Anchor friend, boolean own, int form, boolean staged) { super(giver, LIFE, 8); this.friend = friend; this.own = own; this.form = form; this.staged = staged; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        private static V coil(V feet, double share, double turn, double radius) { return feet.add(VfxMath.polar(radius, share * Math.PI * 3.6 + turn, .12 + .98 * share)); }
        private static void link(Canvas c, int slot, V a, V b, double size, int twist) {
            V along = b.sub(a);
            // Flat golden links, every second one on its edge.
            if (along.length() > .02 && size > .03) c.model(slot, twist % 2 == 0 ? GOLD : SUN, a.lerp(b, .5), new V((twist % 2 == 0 ? .15 : .06) * size, along.length() * (twist % 2 == 0 ? .96 : 1.2), (twist % 2 == 0 ? .05 : .11) * size), Quat.stand(along));
        }
        @Override protected void draw(int age, double closing, Canvas c) {
            V feet = own ? V.ZERO : seen(c, staged, friend.at());
            double fly = out(span(age, 0, TOUCH)), wind = own ? smooth(span(age, 0, TOUCH + 3)) : out(span(age, TOUCH - 1, TOUCH + 6)), gone = 1 - in(closing), turn = age * .06, radius = .78 + .5 * (1 - wind) + .25 * closing;
            if (!own && age < 18) {
                V goal = feet.add(new V(0, 1, 0)).add(HAND.sub(feet).scale(new V(1, 0, 1)).unit().mul(.78)), tip = HAND.lerp(goal, fly), before = HAND;
                double slack = age < TOUCH ? .35 * Math.sin(age * 1.3) : .5 * span(age, TOUCH, 14), size = 1 - in(span(age, 11, 18));
                for (int k = 1; k <= LEASH; k++) {
                    V next = HAND.lerp(tip, k / (double) LEASH).sub(new V(0, Math.sin(Math.PI * k / LEASH) * slack, 0));
                    link(c, COIL + k, before, next, 1.1 * size, k);
                    before = next;
                }
                if (age <= TOUCH) crystal(c, 40, SUN, tip.sub(goal.sub(HAND).unit().mul(.2)), goal.sub(HAND), .6, .2, age * .5);
            }
            if (own || age >= TOUCH - 1) for (int k = 1; k <= COIL; k++) {
                double end = k / (double) COIL * wind;
                link(c, k - 1, coil(feet, (k - 1.0) / COIL * wind, turn, radius), coil(feet, end, turn, radius), 1.15 * gone * Math.min(1, wind * 2), k);
            }
            // Light runs up the links and goes out in the pendant at their end.
            if (age >= TOUCH) for (int i = 0; i < 3 + form; i++) {
                double q = ((age - TOUCH) * .055 + i / (double) (3 + form)) % 1;
                c.model(52 + i, form == 2 ? SUN : i % 2 == 0 ? SUN : GLOW, coil(feet, q * wind, turn, radius), (.1 + .12 * swell(q)) * gone, Quat.axis(V.UP, age * .3 + i));
            }
            V end = coil(feet, wind, turn, radius);
            if (own || age >= TOUCH) { V drop = end.sub(new V(0, .16, 0)); link(c, 57, end, drop, .7 * gone, 0); crystal(c, 58, GOLD, drop, new V(0, -1, 0), .34 * gone * wind + .01, .17 * gone, age * .1); }
            double open = span(age, TOUCH, TOUCH + 9);
            if (open > 0 && open < 1) {
                ring(c, 42, form == 0 ? GLOW : SUN, feet.add(new V(0, .06, 0)), V.UP, .4 + (.8 + .3 * form) * out(open), 10, .1 * (1 - open) + .004, 0);
                // What was wrong with them drops off as dull splinters.
                debris(c, 33, DARK, 6, feet.add(new V(0, .9, 0)), .1, .12, age - TOUCH, .12 * (1 - open) + .01);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.chain.place", .9f, 1.3f); c.sound(Layer.IMPACT, "item.armor.equip_gold", .7f, 1.2f); }
            if (age == TOUCH) {
                for (int i = 0; i < 6 + 3 * form; i++) c.point(Layer.IMPACT, Paint.trail(form == 0 ? GREEN : PALE, new V(0, .7, 0), 12), feet.add(VfxMath.polar(.7, i * Math.PI * 2 / (6 + 3 * form), .1)));
                c.soundAt(Layer.IMPACT, feet, "block.amethyst_block.resonate", 1, 1.1f + .15f * form); c.soundAt(Layer.IMPACT, feet, "block.note_block.bell", .6f, 1.2f + .2f * form);
            }
            if (closing > 0 && closing < .2) c.soundAt(Layer.BODY, feet, "block.chain.fall", .5f, 1.4f);
        }
    }
}
