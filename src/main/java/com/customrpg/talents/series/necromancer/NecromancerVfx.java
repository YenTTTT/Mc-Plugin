package com.customrpg.talents.series.necromancer;

import com.customrpg.talents.runtime.Summons;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.talents.series.necromancer.Bones.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Bones, gravestones and pale fire: everything is dug up, used, and falls apart again. */
final class NecromancerVfx {
    private NecromancerVfx() {}

    /** A spine that shoots out vertebra by vertebra, opens into a fan of ribs at its end, and drops to the ground. */
    static final class Lance implements Effect {
        static final int GROW = 8;
        private static final int LINKS = 11;
        private final double length, burst;
        Lance(double length, double burst) { this.length = length; this.burst = burst; }
        @Override public int duration() { return GROW + 14; }
        @Override public int modelBudget() { return 54; }
        @Override public void frame(int age, Canvas c) {
            double head = age / (double) GROW, loose = Math.max(0, age - GROW - 4);
            for (int i = 0; i < LINKS; i++) {
                double place = (i + .5) / LINKS, t = age - place * GROW;
                if (t < 0) continue;
                double size = pop(span(t, -1, 3)) * (1 - in(span(loose - i * .25, 4, 10))), fall = Math.max(0, loose - i * .3);
                V at = spine(place, t).sub(new V(0, .035 * fall * fall, 0));
                Quat turn = Quat.axis(V.FORWARD, .55 * Math.sin(i * .9 + age * .25)).mul(Quat.axis(LEFT, fall * .12 * jitter(c.seed(), i)));
                c.model(i * 3, BONE, at, new V(.34, .34, length / LINKS * .78).mul(size), turn);
                c.model(i * 3 + 1, PALE, at.add(turn.rotate(new V(0, .06, 0))), new V(.86 - .03 * i, .11, .2).mul(size), turn);
                bone(c, i * 3 + 2, PALE, at.add(turn.rotate(new V(0, .12 * size, 0))), at.add(turn.rotate(new V(0, .46 * size, -.26 * size))), .12 * size);
            }
            V tip = new V(0, 0, length);
            if (age <= GROW) {
                V point = spine(Math.min(1, head), 0);
                spike(c, 34, BONE, point, V.FORWARD, .95, .3);
                c.point(Layer.OUTLINE, Paint.of(ParticleKind.SOUL_FLAME), point);
            }
            int t = age - GROW;
            if (t >= 0) {
                double open = pop(span(t, 0, 4)), gone = in(span(t, 6, 14));
                // Four pairs of ribs along the last vertebrae: folded against the spine, then torn open to their full reach.
                for (int i = 0; i < 4; i++) for (int side = -1; side <= 1; side += 2) {
                    double wide = burst * (1 - .13 * i) * open, late = Math.max(0, t - 4 - i * .5);
                    V root = tip.add(new V(0, .1 - .025 * late * late, -i * .62));
                    V knee = root.add(new V(side * wide * .72, .5 * open, .35 * open)), end = root.add(new V(side * wide, -.62 * open, 1.15 * open));
                    int slot = 40 + i * 4 + (side < 0 ? 0 : 2);
                    bone(c, slot, BONE, root, knee, .22 * (1 - gone)); bone(c, slot + 1, PALE, knee, end, .16 * (1 - gone));
                }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.skeleton.hurt", .8f, .55f); c.sound(Layer.BODY, "block.bone_block.place", 1f, .7f); }
            if (age == GROW) {
                for (int i = 0; i < 14; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "bone_block"), tip.add(scatter(c.seed(), i).mul(.5)));
                burst(c, Layer.IMPACT, ParticleKind.SOUL_FLAME, tip, 12, .13);
                c.soundAt(Layer.IMPACT, tip, "block.bone_block.break", 1f, .5f); c.soundAt(Layer.IMPACT, tip, "entity.skeleton.death", .5f, .6f);
            }
        }
        /** It leaves from beside the shoulder, comes onto the line of sight, and whips while it runs out. */
        private V spine(double place, double t) {
            double z = .9 + (length - .9) * place, aside = 1 - smooth(span(z, .9, 4.5)), whip = Math.sin(place * 9) * .16 * (1 - span(t, 0, 5)) * Math.sin(place * Math.PI);
            return new V(-.5 * aside + whip, -.55 * aside, z);
        }
    }

    record Spot(V at, boolean grave, boolean zombie) {}
    /** The ground when somebody digs himself out: it bulges, bursts at every heave and falls back. The body itself is a real one. */
    static final class Rise implements Effect {
        static final int OUT = 14, STEP = 3;
        /** How deep somebody lies before he comes. */
        static final double DEPTH = 2.1;
        private static final int CLODS = 6;
        private final List<Spot> spots;
        Rise(List<Spot> spots) { this.spots = List.copyOf(spots); }
        @Override public int duration() { return OUT + spots.size() * STEP + 12; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) { for (int i = 0; i < spots.size(); i++) if (age >= i * STEP) dig(c, i * 12, spots.get(i), age - i * STEP); }
        private void dig(Canvas c, int slot, Spot spot, int t) {
            V at = spot.at;
            double first = out(span(t, 4, 8)), second = out(span(t, 9, OUT)), back = in(span(t, OUT + 2, OUT + 11));
            double ground = pop(span(t, 0, 5)) * (1 - back);
            if (ground > .03) c.model(slot, EARTH, at.add(new V(0, .05 * ground, 0)), new V(1.05 * ground, .28 * ground, .95 * ground), Quat.axis(V.UP, slot));
            // The crust breaks into clods that every heave pushes further aside.
            for (int i = 0; i < CLODS && back < 1; i++) {
                double a = i * Math.PI * 2 / CLODS + .4 * jitter(slot + 1, i), far = .34 + .2 * first + .16 * second, tilt = .25 + .45 * first + .35 * second, size = (.3 + .14 * noise(slot + 1, i + 9)) * pop(span(t, i * .5, 4 + i * .5)) * (1 - back);
                if (size > .03) c.model(slot + 1 + i, i % 3 == 2 ? spot.grave ? DARK : GRAVEL : EARTH, at.add(VfxMath.polar(far, a, .1 + .16 * first * (1 - second) + .08 * second)), new V(size * 1.3, size * .7, size), Quat.axis(V.UP, a).mul(Quat.axis(LEFT, tilt)));
            }
            if (t >= 5 && t <= 16) debris(c, slot + 8, EARTH, 3, at.add(new V(0, .2, 0)), .1, .28, t < 10 ? t - 5 : t - 10, .17);
            if (t == 0) c.soundAt(Layer.WARNING, at, "block.rooted_dirt.break", 1f, .5f);
            if (t == 1 || t == 5 || t == 10) {
                for (int i = 0; i < 9; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "soul_soil" : "rooted_dirt"), at.add(VfxMath.polar(.4, i * 1.7, .25 + .1 * (i % 3))));
                c.soundAt(Layer.BODY, at, "block.soul_soil.break", 1f, t == 10 ? .8f : .6f);
            }
            if (t == 10) c.soundAt(Layer.IMPACT, at, spot.zombie ? "entity.zombie.ambient" : "entity.skeleton.ambient", .9f, spot.grave ? .7f : .9f);
            if (t == OUT) { burst(c, Layer.IMPACT, ParticleKind.SOUL_FLAME, at.add(new V(0, 1.2, 0)), spot.grave ? 14 : 6, .08); c.soundAt(Layer.BODY, at, "block.rooted_dirt.place", .9f, .6f); }
        }
    }

    /** Something that is about to burst: a servant on its way or a grave. */
    record Charge(Anchor at, int born, boolean body) {}
    /** Servants and graves going off one after another: the fire inside swells, the bones fly apart and stick. */
    static final class Blasts extends TrackedEffect {
        static final int STEP = 5, FUSE = 9;
        private static final int AFTER = 15;
        private final List<Charge> charges; private final double radius;
        Blasts(Anchor anchor, List<Charge> charges, double radius) {
            super(anchor, charges.stream().mapToInt(Charge::born).max().orElse(0) + FUSE + AFTER + 2, 1);
            this.charges = charges; this.radius = radius;
        }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int n = 0; n < charges.size(); n++) {
                Charge charge = charges.get(n);
                int t = age - charge.born, slot = n * 14;
                V at = Frame.facing(anchor.at(), V.FORWARD, 0).local(charge.at.at());
                if (t < 0 || t >= FUSE + AFTER || at.length() > 27) continue;
                V heart = at.add(new V(0, charge.body ? 1.15 : .5, 0));
                if (t < FUSE) {
                    double hot = in(t / (double) FUSE), shiver = Math.sin(t * 2.6) * .07 * hot;
                    flame(c, slot, heart.add(new V(shiver, -.4, 0)), .6 + 1.7 * hot, t * .4);
                    c.model(slot + 1, LIGHT, heart.add(new V(shiver, 0, 0)), .12 + .3 * hot, Quat.axis(new V(1, 1, 0), t * .5));
                    // Graves push their skull up first, so one sees which ground is about to go.
                    if (!charge.body) head(c, slot + 2, BONE, at.add(new V(0, -.35 + .95 * out(span(t, 0, 7)), 0)), Quat.axis(V.UP, Math.PI + shiver * 3), .7, .6 * hot);
                    if (t % 3 == 0) circle(c, Layer.WARNING, Paint.dust(t < 6 ? DEEP : CYAN, 1.1f), at.add(new V(0, .12, 0)), V.UP, radius, 18, t * .1);
                    if (t == 0) c.soundAt(Layer.WARNING, at, charge.body ? "entity.skeleton.hurt" : "block.soul_sand.break", .8f, 1.5f);
                    continue;
                }
                int b = t - FUSE;
                double grow = out(span(b, 0, 4)), gone = in(span(b, 7, AFTER));
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3 + .5 * jitter(c.seed() + n, i), far = radius * (.62 + .36 * noise(c.seed() + n, i + 9)) * grow;
                    // A star of shards first, pointing up and out; then they tip over and lie where they fell.
                    double land = in(span(b, 4, 9)), steep = 1.5 * noise(c.seed() + n, i + 20);
                    V tip = at.add(VfxMath.polar(far, a, .1 + (heart.y() - at.y() + steep) * (1 - land))), tail = at.add(VfxMath.polar(far * .42, a, .1 + (heart.y() - at.y() + .35 * steep) * (1 - in(span(b, 4, 8)))));
                    bone(c, slot + i, i % 3 == 1 ? PALE : BONE, tail.lerp(tip, gone * .8), tip.sub(new V(0, gone * .4, 0)), (.2 + .09 * noise(c.seed(), i)) * (1 - gone * .7));
                }
                double flash = 1 - span(b, 0, 5);
                if (flash > 0) c.model(slot + 7, LIGHT, heart, 1.1 * flash, Quat.axis(new V(.3, 1, 1), n + b));
                double fly = b * .42 - .032 * b * b;
                head(c, slot + 8, BONE, heart.add(new V(0, .5 + Math.max(-1.2, fly), 0)), Quat.axis(V.UP, Math.PI + n).mul(Quat.axis(LEFT, b * .5)), .56 * (1 - gone), .5);
                flame(c, slot + 12, at, 2.5 * (1 - span(b, 1, AFTER)), b * .12);
                if (b == 0) {
                    burst(c, Layer.IMPACT, ParticleKind.SOUL_FLAME, heart, 16, .24);
                    for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "bone_block"), heart.add(scatter(n, i).mul(.6)));
                    wave(c, Layer.OUTLINE, ParticleKind.SOUL_FLAME, at.add(new V(0, .15, 0)), 18, .2);
                    c.soundAt(Layer.IMPACT, at, "block.bone_block.break", 1f, .5f); c.soundAt(Layer.IMPACT, at, "entity.generic.explode", .45f, 1.5f - n * .05f); c.soundAt(Layer.BODY, at, "entity.skeleton.death", .7f, .6f);
                }
            }
        }
    }

    /** A bony hand lowers a bell over somebody's head and tolls it three times. */
    static final class Bell extends TrackedEffect {
        static final int[] TOLLS = {14, 28, 42};
        private static final Quat TURNED = Quat.axis(V.UP, Math.PI / 4);
        private final double height, radius;
        Bell(Anchor target, double height, double radius) { super(target, 60, 10); this.height = height; this.radius = radius; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double come = out(span(age, 0, 9)), up = 3.2 * (1 - come) + 2.6 * in(closing), size = (.35 + .65 * come) * (1 - in(closing)) * 1.3;
            // It is at the end of its swing exactly when it tolls: 14, 28, 42.
            double phase = (age - TOLLS[0]) * Math.PI / 14, power = span(age, 4, 12) * (1 - span(age, 44, 56)), swing = .62 * Math.cos(phase) * power, clap = .62 * Math.cos(phase - .55) * power * 1.5;
            V pivot = new V(0, height + 2.95 + up, 0);
            Quat turn = Quat.axis(V.FORWARD, swing);
            double[][] tiers = {{-.22, .44, .3}, {-.56, .78, .5}, {-1.06, .96, .62}, {-1.46, 1.3, .24}};
            for (int i = 0; i < tiers.length; i++) for (int k = 0; k < 2; k++)
                c.model(i * 2 + k, i == 3 ? BONE : i == 1 ? SLATE : DARK, pivot.add(turn.rotate(new V(0, tiers[i][0] * size, 0))), new V(tiers[i][1], tiers[i][2] + k * .012, tiers[i][1]).mul(size * (k == 0 ? 1 : .93)), k == 0 ? turn : turn.mul(TURNED));
            Quat tongue = Quat.axis(V.FORWARD, clap);
            V ball = pivot.add(tongue.rotate(new V(0, -1.72 * size, 0)));
            bone(c, 8, PALE, pivot.add(turn.rotate(new V(0, -.7 * size, 0))), ball, .1 * size);
            c.model(9, LIGHT, ball, .26 * size, tongue.mul(TURNED));
            // The hand that holds it, fingers closed around the crown.
            V wrist = pivot.add(new V(0, .62 * size, -.3 * size));
            bone(c, 10, BONE, wrist.add(new V(.1 * size, 1.5 * size, -.28 * size)), wrist, .2 * size);
            bone(c, 11, BONE, wrist.add(new V(-.14 * size, 1.45 * size, -.3 * size)), wrist.add(new V(-.1 * size, 0, 0)), .14 * size);
            hand(c, 12, BONE, wrist, Quat.axis(LEFT, .6 + swing * .1), 1.02 * size, 1.15, 1);
            // A torn sleeve: whoever the arm belongs to stays out of sight.
            Quat cloth = Quat.axis(LEFT, -.18);
            c.model(17, DARK, wrist.add(new V(0, 1.25 * size, -.26 * size)), new V(.62, .8, .6).mul(size), cloth.mul(TURNED));
            c.model(18, SLATE, wrist.add(new V(.02, 1.85 * size, -.36 * size)), new V(.86, .75, .82).mul(size), cloth);
            for (int i = 0; i < TOLLS.length; i++) {
                int t = age - TOLLS[i];
                if (t < 0 || t > 8) continue;
                double wide = out(span(t, 0, 7));
                ring(c, 20, i == 2 ? LIGHT : GHOST, new V(0, .1 + height * .5 * (1 - wide), 0), V.UP, .4 + (radius - .4) * wide, 12, .2 * (1 - span(t, 3, 9)) + .02, .2);
                if (t == 0) {
                    circle(c, Layer.OUTLINE, Paint.of(ParticleKind.SOUL_FLAME), new V(0, .15, 0), V.UP, radius, 22, 0);
                    c.point(Layer.IMPACT, Paint.of(ParticleKind.SONIC), pivot.add(new V(0, -1.1, 0)));
                    c.soundAt(Layer.IMPACT, pivot, "block.bell.use", 1f, .5f); c.soundAt(Layer.IMPACT, pivot, "block.note_block.bell", .6f, .5f); if (i == 2) c.sound(Layer.IMPACT, "block.bell.resonate", .8f, .6f);
                }
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.skeleton.ambient", .6f, .5f);
            if (age % 6 == 0) c.point(Layer.DECORATION, Paint.moving(ParticleKind.SOUL, new V(0, -1, 0), .03), ball);
        }
    }

    /** A coffin lid stands up behind somebody and a ribcage closes around him like an iron maiden. */
    static final class Coffin extends TrackedEffect {
        static final int CLOSE = 10;
        private static final int AFTER = 20;
        private final double width, height; private final int hold;
        Coffin(Anchor target, double width, double height, int hold) { super(target, CLOSE + hold + AFTER, AFTER); this.width = width; this.height = Math.max(1.2, height); this.hold = hold; }
        @Override protected void draw(int age, double closing, Canvas c) {
            int snap = age - CLOSE - hold;
            double up = out(span(age, 0, 6)), shut = in(span(age, 5, CLOSE)), shake = snap < 0 && age > CLOSE && age % 14 < 5 ? Math.sin(age * 2.4) * .05 : 0;
            double squeeze = snap < 0 ? 1 - .07 * shut * swell((age - CLOSE) % 14 / 5.0) : .72, sink = in(span(snap, 4, 18)), tall = height + .75, r = (width / 2 + .62) * squeeze;
            V back = new V(shake, -tall * (1 - up) - (tall + .4) * sink, r + .22);
            c.model(0, DARK, back.add(new V(0, tall * .68, .08)), new V(width + 1.65, tall * .6, .22), Quat.IDENTITY);
            c.model(1, DARK, back.add(new V(0, tall * .28, .08)), new V(width + 1.0, tall * .62, .2), Quat.IDENTITY);
            c.model(2, SLATE, back.add(new V(0, tall * 1.0, .08)), new V(width + .7, tall * .16, .2), Quat.IDENTITY);
            bone(c, 3, BONE, back.add(new V(0, .1, -.1)), back.add(new V(0, tall * .86, -.1)), .26);
            head(c, 4, BONE, back.add(new V(0, tall * 1.03, -.2)), Quat.axis(V.UP, Math.PI).mul(Quat.axis(LEFT, .35 * shut)), .62, .15 + .5 * (1 - shut) + (snap >= 0 && snap < 5 ? .5 : 0));
            for (int level = 0; level < 4; level++) for (int side = -1; side <= 1; side += 2) {
                int slot = 10 + level * 8 + (side < 0 ? 0 : 4);
                double late = span(age, 2 + level, 7 + level * .5), reach = (.95 + 1.95 * shut) * out(late), high = tall * (.2 + .2 * level), fat = level == 0 || level == 3 ? .86 : 1;
                if (late <= 0) continue;
                // Once it snaps the ribs break off and fall outward.
                double off = snap < 1 ? 0 : snap, gone = in(span(snap, 6, 16));
                if (gone >= 1) continue;
                V before = null;
                for (int i = 0; i <= 3; i++) {
                    double a = reach * i / 3, open = 1 + .75 * (1 - shut);
                    V at = new V(side * Math.sin(a) * r * 1.08 * fat * open + shake, back.y() + sink * tall + high - i * .07, Math.cos(a) * r * fat);
                    if (off > 0) at = at.add(new V(side * .07 * off * (1 + i * .3), .1 * off - .022 * off * off - .02 * i * off, -.03 * off * i));
                    if (before != null) bone(c, slot + i - 1, i == 3 ? PALE : BONE, before, at, (.2 - .035 * i) * (1 - gone));
                    before = at;
                }
            }
            if (snap >= 0 && snap < 14) flame(c, 44, new V(0, .05, 0), (height + 1) * (1 - span(snap, 1, 14)), age * .3);
            if (age < 7) for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "soul_soil"), new V((i - 1.5) * .4, .15, r));
            if (age == 0) c.sound(Layer.WARNING, "entity.warden.dig", .5f, .9f);
            if (age == CLOSE) { for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), new V(jitter(1, i) * .4, height * i / 10, -r)); c.sound(Layer.IMPACT, "block.bone_block.place", 1f, .5f); c.sound(Layer.IMPACT, "block.iron_door.close", .6f, .6f); }
            if (age > CLOSE && snap < 0 && age % 14 == 0) c.sound(Layer.BODY, "entity.skeleton.step", .8f, .5f);
            if (snap == 0) {
                burst(c, Layer.IMPACT, ParticleKind.SOUL_FLAME, new V(0, height * .5, 0), 22, .2);
                for (int i = 0; i < 14; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "bone_block"), new V(0, height * .5, 0).add(scatter(5, i).mul(.7)));
                c.sound(Layer.IMPACT, "block.bone_block.break", 1f, .5f); c.sound(Layer.IMPACT, "entity.wither_skeleton.hurt", .7f, .5f);
            }
            if (snap == 5) c.sound(Layer.BODY, "block.rooted_dirt.break", 1f, .5f);
        }
    }

    /**
     * A soul pulled out of somebody: its pale double leans farther out of the body with every beat, held by a thread that
     * wanders, and pieces of it run along the thread into the caster's hand. The body's phase says how it ended, its value counts the beats.
     */
    static final class Drain extends TrackedEffect {
        static final int TAIL = 16, TORN = 1, REAPED = 2;
        private static final int LINKS = 11, TRAVEL = 14;
        private final Anchor hand, heart; private final int ticks;
        private double pulled; private int beat = -20, seen;
        Drain(Anchor body, Anchor hand, Anchor heart, int ticks) { super(body, ticks + TAIL + 4, TAIL); this.hand = hand; this.heart = heart; this.ticks = ticks; }
        @Override public double extent() { return 26; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V from = hand.at().sub(anchor.at()), to = heart.at().sub(anchor.at()), way = from.sub(to);
            double far = Math.max(.5, way.length());
            V toward = way.mul(1 / far), side = new V(toward.z(), 0, -toward.x()).unit();
            if (anchor.value > seen) { seen = (int) anchor.value; beat = age; }
            pulled += (Math.min(1, anchor.value / (ticks / 10.0)) - pulled) * .2;
            boolean torn = closing > 0 && anchor.phase != REAPED, reaped = closing > 0 && !torn;
            double jerk = swell(span(age - beat, 0, 8)), reach = out(span(age, 0, 6)), left = 1 - in(closing);
            // The double: head, shoulders and two arms that still hold on to the body.
            double out = .25 + 1.15 * pulled + .25 * jerk, fly = reaped ? in(Math.min(1, closing * 1.25)) : 0;
            // From an enemy at arm's length it is drawn out sideways, over the hand, or it would hang before its drinker's eyes.
            double tight = 1 - span(far, 2.5, 6);
            V pulledTo = toward.mul(out * (1 - .85 * tight)).add(side.mul((.35 + out) * tight));
            V soul = to.add(pulledTo).add(new V(0, .45 + .15 * Math.sin(age * .2), 0)).lerp(from, fly);
            if (torn) soul = to.add(pulledTo.mul(1 - out(closing))).add(new V(0, .4 * (1 - closing), 0));
            double size = out(span(age, 3, 12)) * (torn ? 1 - closing : 1 - .75 * fly);
            Quat lean = Quat.look(toward).mul(Quat.axis(LEFT, .35 + .3 * pulled)).mul(Quat.axis(V.FORWARD, .16 * Math.sin(age * .45) * (1 + jerk)));
            if (size > .05 && fly < .98) {
                head(c, 0, GHOST, soul.add(lean.rotate(new V(0, .42 * size, .08))), lean, .62 * size, .25 + .6 * jerk);
                c.model(4, GHOST, soul, new V(.82, .4, .3).mul(size), lean);
                for (int i = -1; i <= 1; i += 2) {
                    V shoulder = soul.add(lean.rotate(new V(i * .42, 0, 0).mul(size))), grip = to.add(side.mul(i * .5)).add(new V(0, .1, 0));
                    bone(c, i < 0 ? 5 : 6, GHOST, shoulder, reaped ? shoulder.sub(toward.mul(.7 * size)) : grip, .13 * size);
                }
                flame(c, 7, soul.sub(new V(0, .5 * size, 0)), (.55 + .4 * jerk) * size, age * .2);
            }
            // The thread runs from the hand to the double's chest. Torn, both ends whip back.
            V before = null;
            for (int i = 0; i <= LINKS && !reaped; i++) {
                double t = i / (double) LINKS;
                if (t > reach) break;
                V at = thread(from, soul, side, far, t, age, torn ? closing : 0);
                boolean gap = torn && i == LINKS / 2 + 1;
                if (before != null && !gap) bone(c, 10 + i, i % 2 == 0 ? GHOST : LIGHT, before, at, (.06 + .05 * jerk + (i % 2 == 0 ? .03 : 0)) * left);
                before = at;
            }
            // Pieces of the soul: a small skull and its flame, one with every beat.
            for (int i = 0; i < 2; i++) {
                int t = age - beat - i * 4;
                if (seen == 0 || t < 0 || t >= TRAVEL - 4 || torn || reaped) continue;
                double done = smooth(t / (double) (TRAVEL - 4));
                V at = thread(from, soul, side, far, 1 - done, age, 0);
                if (i == 0) head(c, 24, PALE, at, Quat.look(toward), .34 * (1 - .4 * done), .5);
                flame(c, 30 + i, at.sub(new V(0, .1, 0)), .55 * (1 - .4 * done), age * .3);
                c.point(Layer.BODY, Paint.of(ParticleKind.SOUL_FLAME), at);
            }
            if (age % 3 == 0 && !torn) c.point(Layer.DECORATION, Paint.moving(ParticleKind.SOUL, toward, .12), soul);
            if (age == 0) { c.sound(Layer.WARNING, "entity.vex.charge", .5f, .5f); c.sound(Layer.WARNING, "block.soul_sand.break", 1f, .6f); }
            if (age == 6) { burst(c, Layer.IMPACT, ParticleKind.SOUL, to, 10, .08); c.soundAt(Layer.IMPACT, to, "item.trident.hit", .5f, .6f); }
            if (age == beat) { burst(c, Layer.IMPACT, ParticleKind.SOUL_FLAME, to, 6, .08); c.soundAt(Layer.IMPACT, to, "particle.soul_escape", 1f, .7f + seen * .08f); c.sound(Layer.BODY, "entity.warden.heartbeat", .6f, 1f + seen * .05f); }
            boolean first = closing > 0 && closing < 1.5 / TAIL;
            if (first && torn) { burst(c, Layer.IMPACT, ParticleKind.SOUL, from.lerp(to, .5), 12, .12); c.sound(Layer.IMPACT, "block.chain.break", .8f, .7f); }
            if (first && reaped) { burst(c, Layer.IMPACT, ParticleKind.SOUL_FLAME, to, 20, .18); wave(c, Layer.OUTLINE, ParticleKind.SOUL, to, 14, .15); c.soundAt(Layer.IMPACT, to, "entity.vex.death", .8f, .5f); }
            if (reaped && closing > .75 && closing < .75 + 1.01 / TAIL) { burst(c, Layer.IMPACT, ParticleKind.SOUL_FLAME, from, 12, .08); c.sound(Layer.IMPACT, "block.respawn_anchor.charge", .5f, .8f); }
        }
        /** It never lies still: two slow waves sideways and one up and down, none at its ends. */
        private static V thread(V from, V to, V side, double far, double t, int age, double torn) {
            double free = Math.sin(Math.PI * t), wide = Math.min(1.1, far * .1);
            V at = from.lerp(to, torn == 0 ? t : t < .55 ? t * (1 - torn) : 1 - (1 - t) * (1 - torn));
            return at.add(side.mul(free * wide * (Math.sin(t * 5 - age * .22) + .4 * Math.sin(t * 11 + age * .31)))).add(new V(0, free * wide * .45 * Math.sin(t * 7 + age * .17) - free * 1.2 * torn, 0));
        }
    }

    /**
     * The ground around the giant: it breaks open where the giant comes out, and where the mace comes down. The anchor's phase counts the
     * blows, its value the servants it has eaten; the goal is where the current blow goes.
     */
    static final class Colossus extends TrackedEffect {
        private static final int SLABS = 7, CRACKS = 6, SCAR = 16;
        private final Anchor goal;
        private int seen, begun = -100; private V hit;
        Colossus(Anchor body, Anchor goal, int duration) { super(body, duration, Titan.FALL); this.goal = goal; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; begun = age; }
            double wide = 1.15 + .13 * anchor.value, back = in(span(closing, .55, 1));
            for (int i = 0; i < SLABS; i++) {
                double a = i * Math.PI * 2 / SLABS + .3 * jitter(5, i), size = pop(span(age, 2 + i, 9 + i)) * (1 - back), tilt = .35 + .5 * Summons.heave(age / (double) Titan.RISE);
                if (size > .03) c.model(i, i % 3 == 0 ? DARK : i % 3 == 1 ? EARTH : SLATE, VfxMath.polar(wide + .12 * jitter(6, i), a, .1), new V(1.05, .34, .8 + .3 * noise(7, i)).mul(size), Quat.axis(V.UP, a).mul(Quat.axis(LEFT, -tilt)));
            }
            if (age < Titan.RISE + 2) {
                debris(c, 10, EARTH, 5, new V(0, .3, 0), .2, .4, age < 14 ? age - 4 : age - 14, .34);
                if (age % 2 == 0) for (int i = 0; i < 10; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "soul_soil" : "deepslate"), VfxMath.polar(1.2, i * .8 + age, .3));
            }
            if (closing > 0) { if (age % 2 == 0) for (int i = 0; i < 8; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "soul_soil"), VfxMath.polar(1.1, i * .8 + age, .2)); }
            else if (age % 4 == 0) for (int i = 0; i < 2; i++) c.point(Layer.DECORATION, Paint.moving(ParticleKind.SOUL_FLAME, V.UP, .05), VfxMath.polar(wide + .2, age * .7 + i * Math.PI, .2));
            if (age == 0) c.sound(Layer.WARNING, "entity.warden.dig", .9f, .6f);
            if (age == 12) c.sound(Layer.IMPACT, "entity.skeleton.ambient", 1f, .5f);
            if (closing > 0 && closing <= 1.01 / Titan.FALL) c.sound(Layer.BODY, "entity.skeleton.death", .9f, .5f);
            int t = age - begun;
            if (begun > 0 && t == 0) { c.sound(Layer.WARNING, "entity.skeleton.hurt", .8f, .5f); c.sound(Layer.WARNING, "item.armor.equip_chain", .8f, .5f); }
            if (begun > 0 && t == Titan.BLOW) hit = goal.at();
            if (begun > 0 && t >= Titan.BLOW && t < Titan.BLOW + SCAR && hit != null) land(c, Frame.facing(anchor.at(), anchor.direction() == null ? V.FORWARD : anchor.direction(), 0).local(hit), t - Titan.BLOW);
        }
        /** The ground jumps up in a star around the place that was hit, as wide as the blow reaches. */
        private void land(Canvas c, V at, int t) {
            double reach = 2.2 + .15 * anchor.value, up = out(span(t, 0, 3)), down = in(span(t, 6, SCAR));
            for (int i = 0; i < CRACKS; i++) {
                double a = i * Math.PI * 2 / CRACKS + seen + .3 * jitter(seen, i), far = reach * (.45 + .3 * noise(seen, i + 9)) * up, size = (.75 + .35 * noise(seen, i + 20)) * up * (1 - down);
                if (size > .04) c.model(20 + i, i % 2 == 0 ? SLATE : EARTH, at.add(VfxMath.polar(far, a, .12 + .5 * swell(span(t, 0, 7)) * noise(seen, i + 30))), new V(.6, .4, 1.2).mul(size), Quat.axis(V.UP, a).mul(Quat.axis(LEFT, -.7 * up)));
            }
            if (t > 0) return;
            V low = at.add(new V(0, .15, 0));
            wave(c, Layer.IMPACT, ParticleKind.CLOUD, low, 22, .24); burst(c, Layer.IMPACT, ParticleKind.SOUL_FLAME, low, 14 + (int) anchor.value * 3, .2);
            circle(c, Layer.OUTLINE, Paint.of(ParticleKind.SOUL_FLAME), low, V.UP, reach, 26, 0);
            for (int i = 0; i < 18; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "deepslate"), at.add(VfxMath.polar(1.4 * noise(2, i), i, .2)));
            c.soundAt(Layer.IMPACT, low, "item.mace.smash_ground_heavy", 1f, .7f); c.soundAt(Layer.IMPACT, low, "entity.warden.attack_impact", .8f, .6f);
        }
    }
    /** Servants on their way into the giant: pulled over the ground and down at its feet. Places are seen from its feet, unturned. */
    static final class Feed implements Effect {
        static final int CLIMB = 11;
        private final List<V> from;
        Feed(List<V> from) { this.from = from.size() > 5 ? from.subList(0, 5) : List.copyOf(from); }
        /** Which tick the servant with this number is gone. */
        static int gone(int i, int count) { return Math.max(4, CLIMB - (count - 1 - i) * 2); }
        /** Where its feet are; the giant stands at the origin. */
        static V pulled(V from, double t) {
            V flat = new V(from.x(), 0, from.z()), edge = (flat.length() < .1 ? V.FORWARD : flat.unit()).mul(Math.min(1.15, flat.length()));
            return from.lerp(edge, smooth(span(t, 0, .7))).sub(new V(0, Rise.DEPTH * in(span(t, .6, 1)), 0));
        }
        @Override public int duration() { return CLIMB + 14; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < from.size(); i++) {
                int end = gone(i, from.size());
                V at = pulled(from.get(i), age / (double) end), low = new V(at.x(), Math.max(0, at.y()), at.z());
                if (age < end) {
                    c.point(Layer.BODY, Paint.of(ParticleKind.SOUL_FLAME), low.add(new V(0, .3, 0))); c.point(Layer.BODY, Paint.of(ParticleKind.SOUL), low.add(new V(0, 1.2, 0)));
                    if (age * 2 > end) for (int k = 0; k < 4; k++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "soul_soil"), low.add(VfxMath.polar(.4, k * 1.6 + age, .2)));
                }
                // The soul goes up into the bones.
                double rise = out(span(age, end, end + 9));
                if (age >= end && rise < 1) flame(c, i, low.mul(1 - rise).add(new V(0, 3.2 * rise, 0)), .9 * (1 - .6 * rise), age * .3);
                if (age == 0) c.soundAt(Layer.BODY, from.get(i), i % 2 == 0 ? "entity.zombie.hurt" : "entity.skeleton.hurt", .7f, .7f);
                if (age == end) { c.soundAt(Layer.IMPACT, low, "block.soul_soil.break", 1f, .5f); c.sound(Layer.IMPACT, i == 0 ? "item.armor.equip_iron" : "item.armor.equip_netherite", 1f, .6f); }
            }
        }
    }

    /** Death reaches for the caster, and finds a servant's ribs around him instead. From is where the servant stood. */
    static final class Vessel implements Effect {
        private final V from;
        Vessel(V from) { this.from = from.length() > 14 ? from.unit().mul(14) : from; }
        @Override public int duration() { return 32; }
        @Override public void frame(int age, Canvas c) {
            double fly = out(span(age, 0, 5)), shut = pop(span(age, 3, 8)), off = Math.max(0, age - 13), gone = in(span(age, 18, 32));
            for (int i = 0; i < 6; i++) {
                int side = i % 2 == 0 ? 1 : -1;
                double high = .3 + (i / 2) * .42;
                V root = from.lerp(new V(0, high, -1.1), fly);
                V push = new V(side * .09 * off, .1 * off - .016 * off * off, .05 * off);
                V a = root.add(push), b = new V(side * 1.35, high + .12, -.75).add(push), d = new V(side * 1.5, high - .05, .5).add(push), e = new V(side * .22, high - .3, 1.35).add(push);
                rib(c, i * 4, i / 2 == 1 ? PALE : BONE, a, b, d, e, 4, .2 * (1 - gone), Math.max(0, shut));
            }
            bone(c, 24, BONE, new V(0, .1, -1.15).sub(new V(0, 1.4 * (1 - shut) + gone, 0)), new V(0, 1.35, -1.15).sub(new V(0, 1.4 * (1 - shut) + gone, 0)), .24 * (1 - gone));
            // The servant's own skull drops where it stood.
            V fallen = from.add(new V(0, Math.max(.22, 1.5 - .035 * age * age), 0));
            if (gone < .95) head(c, 26, BONE, fallen, Quat.axis(new V(1, .2, .5), Math.min(age, 7) * .3), .52 * (1 - gone), .5);
            if (age < 6) flame(c, 30, from.add(new V(0, .6, 0)).lerp(new V(0, .1, 0), fly), 1.2, age);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.skeleton.death", 1f, .5f); c.sound(Layer.IMPACT, "entity.wither.hurt", .3f, .6f); }
            if (age == 7) { circle(c, Layer.IMPACT, Paint.moving(ParticleKind.SOUL_FLAME, V.UP, .12), new V(0, .1, 0), V.UP, 1.4, 24, 0); c.sound(Layer.IMPACT, "block.bone_block.place", 1f, .5f); c.sound(Layer.BODY, "item.totem.use", .25f, .6f); }
            if (age == 14) { wave(c, Layer.BODY, ParticleKind.SOUL, new V(0, .6, 0), 16, .12); c.sound(Layer.BODY, "block.bone_block.break", .9f, .7f); }
        }
    }
}
