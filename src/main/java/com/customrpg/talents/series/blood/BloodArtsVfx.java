package com.customrpg.talents.series.blood;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.blood.BloodVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Whip, lily, steam and scabs. The materials and the drops are those of {@link BloodVfx}. */
final class BloodArtsVfx {
    private BloodArtsVfx() {}
    private static final Look CRUST = Look.block("polished_blackstone");
    private static final Look PALE = Look.block("white_stained_glass");
    private static final int MIST = 0xB3101C, BRIGHT = 0xFF3B45;

    // ---- 血鞭

    /** Where the whip has struck somebody, in the world, and whether it was the biting end. */
    record Splash(V at, boolean far) {}
    /** What the combat side knows: the number of the stroke, its direction in the world, and who was struck. */
    static final class Swing { int lash; V way = V.FORWARD; final List<Splash> splashes = new ArrayList<>(); }
    /** One long wet cord that lags behind the hand. Left to right, right to left, then over the shoulder and down. */
    static final class Whip extends TrackedEffect {
        static final double RANGE = 7.5;
        /** The hand moves from WIND on for SWEEP ticks, the tip follows LAG ticks later. READY is when the next stroke may begin. */
        static final int WIND = 2, SWEEP = 4, LAG = 3, DONE = WIND + SWEEP + LAG, READY = 7, WINDOW = 24;
        private static final double SIDE = 1.1, BACK = 2.55;
        private static final int PARTS = 14, CRACK = WIND + SWEEP / 2 + LAG;
        private static final V HAND = new V(-.46, .98, .32);
        private final Swing swing;
        private int seen, begun, splashed;
        private List<V> shape = List.of(), kept = List.of();
        private record Wet(Splash splash, int age) {}
        private final List<Wet> wet = new ArrayList<>();
        Whip(Anchor body, Swing swing) { super(body, 3 * (READY + WINDOW) + 12, 7); this.swing = swing; }
        @Override public int modelBudget() { return 64; }

        /** The angle of a place on the whip: to the left of the stroke's direction, or above it in the third one. */
        static double angle(int lash, double u, double t) {
            double done = smooth(span(t - LAG * u, WIND, WIND + SWEEP));
            return lash == 1 ? SIDE - 2 * SIDE * done : lash == 2 ? 2 * SIDE * done - SIDE : BACK * (1 - done);
        }
        /** Whether the whip has reached a body by now. The body is seen from the hands, in the axes of the world. */
        static boolean passes(int lash, double t, V way, V body, double width, double height) {
            V at = VfxMath.Frame.facing(V.ZERO, new V(way.x(), 0, way.z()), 0).local(body);
            double far = Math.hypot(at.x(), at.z()), u = Math.min(1, far / RANGE), half = Math.asin(Math.min(1, (width / 2 + .25) / Math.max(.01, far)));
            if (lash > 2) return angle(3, u, t) < .12;
            double at0 = Math.atan2(at.x(), at.z()), slope = way.y() / Math.max(.1, Math.hypot(way.x(), way.z()));
            if (Math.abs(at0) > SIDE + half || Math.abs(at.y() - far * slope * Math.cos(at0)) > height / 2 + 1.1) return false;
            return lash == 1 ? angle(1, u, t) <= at0 + half : angle(2, u, t) >= at0 - half;
        }
        private static V point(int lash, double u, double t, V way) {
            VfxMath.Frame f = VfxMath.Frame.facing(V.ZERO, way, 0);
            double a = angle(lash, u, t), long_ = RANGE * u * (.45 + .55 * out(span(t, 0, WIND + 3 + u)));
            // A wave runs out to the tip.
            double wave = .34 * Math.sin(u * 7.5 - t * 1.15) * swell(.15 + .75 * u) * (1 - .8 * span(t, DONE - 1, DONE + 2));
            V dir = lash < 3 ? f.vector(new V(Math.sin(a), 0, Math.cos(a))) : f.vector(new V(0, Math.sin(a), Math.cos(a)));
            // Over the shoulder it keeps well away from the head.
            V at = HAND.lerp(up(1), smooth(u)).add(lash < 3 ? V.ZERO : f.vector(new V(-.75 * swell(Math.min(1, u * 1.4)), 0, 0))).add(dir.mul(long_)).add(lash < 3 ? up(wave) : f.vector(new V(wave * .8, 0, 0)));
            // The last stroke lies down on the ground.
            if (lash > 2) at = at.sub(up(.95 * u * smooth(span(t - LAG * u, WIND + SWEEP - 1, WIND + SWEEP + 1))));
            return at.y() < .1 ? new V(at.x(), .1, at.z()) : at;
        }
        /** Between two strokes it trails on the ground beside the caster, never still. */
        private static V rest(double u, int age, int lash) {
            double side = lash == 2 ? 1 : -1, y = u < .3 ? VfxMath.bezier(HAND, up(.8), up(.2), up(.07), u / .3).y() : .07;
            return new V(HAND.x() + side * (1.5 * u + .35 * Math.sin(u * 7 + age * .16) * u), y, HAND.z() + 3.1 * u + .2 * Math.sin(u * 5 - age * .12));
        }
        @Override protected void draw(int age, double closing, Canvas c) {
            VfxMath.Frame f = seat(anchor);
            if (swing.lash != seen) { seen = swing.lash; begun = age; kept = shape; }
            int t = age - begun;
            V way = f.local(f.origin().add(swing.way));
            double settle = smooth(span(t, DONE, DONE + 6)), length = 1 - in(closing);
            List<V> now = new ArrayList<>();
            for (int i = 0; i <= PARTS; i++) {
                double u = i / (double) PARTS * length;
                V at = point(seen, u, t, way).lerp(rest(u, age, seen), settle);
                if (t < 3 && !kept.isEmpty()) at = kept.get(i).lerp(at, smooth((t + 1) / 4.0));
                now.add(at);
            }
            shape = now;
            double hot = Math.max(0, 1 - Math.abs(t - (seen < 3 ? CRACK : DONE)) / 2.5);
            for (int i = 0; i < PARTS; i++) {
                double u = i / (double) PARTS, w = (.17 - .125 * u) * (1 + .25 * Math.sin(i * 1.7 - age * 1.2)) * (1 - .5 * closing);
                V a = now.get(i), b = now.get(i + 1), step = b.sub(a);
                if (step.length() < .02) continue;
                V over = step.unit().mul(w * .4);
                c.beam(i, u > .66 && hot > .4 ? HOT : u > .66 ? STONE : i % 4 == 3 ? DEEP : RED, a.sub(over), b.add(over), w);
                // The clear skin is thick near the hand and gone at the biting end.
                if (i < 9 && i > (seen < 3 ? 0 : 3)) c.beam(PARTS + i, GLASS, a.sub(over), b.add(over), w * 1.75);
            }
            V hand = now.getFirst(), toward = now.get(1).sub(hand).unit();
            column(c, 24, DEEP, hand.sub(toward.mul(.34)), toward, .42, .1 * length + .01, .4);
            c.model(25, STONE, hand.sub(toward.mul(.36)), .15 * length + .01, Quat.axis(V.UP, .7));
            tip(c, t, hot, now.getLast(), now.get(PARTS - 1));
            if (t <= DONE + 5) wake(c, t, way);
            splashes(c, age, f);
            sounds(c, age, t, now.getLast());
        }
        /** The barb at the end. When it cracks it opens into a small hard star. */
        private void tip(Canvas c, int t, double hot, V at, V before) {
            V way = at.sub(before);
            if (way.length() < .01) return;
            spike(c, 26, hot > .4 ? HOT : STONE, at.sub(way.unit().mul(.1)), way, .5, .15);
            if (hot > .2) for (int i = 0; i < 5; i++) column(c, 29 + i, i % 2 == 0 ? HOT : RED, at, around(V.ZERO, way, 1, i * 1.257 + t).add(way.unit().mul(.4)), .85 * hot, .07, i);
        }
        /** What hangs in the air behind the biting end: exactly the band in which the whip hits with all its power. */
        private void wake(Canvas c, int t, V way) {
            VfxMath.Frame f = VfxMath.Frame.facing(V.ZERO, way, 0);
            for (int i = 0; i < 9; i++) {
                double q = (i + .5) / 9;
                if (seen < 3) {
                    double a = (seen == 1 ? 1 : -1) * SIDE * (1 - 2 * q), since = t - (WIND + LAG * .85 + SWEEP * (.12 + .76 * q)), w = out(span(since, 0, 2)) * (1 - in(span(since, 2, 7)));
                    if (since < 0 || w < .05) continue;
                    V dir = f.vector(new V(Math.sin(a), 0, Math.cos(a))), along = f.vector(new V(Math.cos(a), 0, -Math.sin(a)));
                    double wide = (.2 + 1.9 * swell(q)) * w, r = RANGE - .1 - wide / 2;
                    V at = up(1).add(dir.mul(r));
                    c.model(34 + i, GLASS, at.y() < .15 ? new V(at.x(), .15, at.z()) : at, new V(wide, .035, 1.78), Quat.look(along, dir.cross(along)));
                } else {
                    // Thorns tear up along the last third where the whip came down.
                    double since = t - (WIND + SWEEP + LAG * (.66 + .34 * q)), grow = pop(span(since, 0, 3)) * (1 - in(span(since, 3, 8)));
                    if (since < 0 || grow < .05) continue;
                    V foot = new V(way.x(), 0, way.z()).unit().mul(RANGE * (.62 + .4 * q)).add(f.vector(new V((i % 2 == 0 ? .16 : -.16), 0, 0)));
                    column(c, 34 + i, i % 3 == 0 ? GLASS : i % 3 == 1 ? RED : DEEP, new V(foot.x(), 0, foot.z()), new V(foot.z() * (i % 2 == 0 ? .1 : -.1), 1, foot.x() * (i % 2 == 0 ? -.1 : .1)), (.45 + .75 * q) * grow, .2 * grow, i);
                }
            }
        }
        private void splashes(Canvas c, int age, VfxMath.Frame f) {
            for (; splashed < swing.splashes.size(); splashed++) {
                Splash splash = swing.splashes.get(splashed);
                wet.add(new Wet(splash, age));
                V at = f.local(splash.at);
                if (splash.far) {
                    c.soundAt(Layer.IMPACT, at, "item.trident.hit", .8f, 1.5f); c.soundAt(Layer.IMPACT, at, "block.amethyst_cluster.break", .7f, 1.3f);
                    mist(c, at, 9, .5);
                } else { c.soundAt(Layer.IMPACT, at, "entity.slime.squish", .7f, .7f); mist(c, at, 3, .25); }
            }
            wet.removeIf(one -> age - one.age > 8);
            for (int i = 0; i < Math.min(3, wet.size()); i++) {
                Wet one = wet.get(wet.size() - 1 - i);
                V at = f.local(one.splash.at), back = at.mul(-1).add(up(at.y() + .5));
                // Far: a tall crown. Near: only a flat slap.
                if (one.splash.far) crown(c, 43 + i * 7, 7, at, back, .85, 1.25, (age - one.age + 1) / 10.0, .22);
                else crown(c, 43 + i * 7, 4, at, back, .5, .4, (age - one.age + 1) / 7.0, .2);
            }
        }
        private void sounds(Canvas c, int age, int t, V tip) {
            if (t == 0) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", .5f, seen == 3 ? .6f : .8f); c.sound(Layer.IMPACT, "block.honey_block.slide", .7f, 1.5f); }
            if (t == (seen < 3 ? CRACK : DONE)) {
                c.soundAt(Layer.IMPACT, tip, "entity.firework_rocket.blast", seen < 3 ? .55f : .8f, seen < 3 ? 1.9f : 1.4f);
                c.soundAt(Layer.IMPACT, tip, "item.trident.throw", .5f, 2f);
                if (seen == 3) { c.soundAt(Layer.IMPACT, tip, "entity.generic.splash", .5f, 1f); wave(c, Layer.IMPACT, ParticleKind.CRIMSON_SPORE, tip, 10, .2); }
            }
            if (age == 0) mist(c, HAND, 5, .25);
            if (t > 2 && t < DONE) c.point(Layer.OUTLINE, Paint.dust(BRIGHT, 1f), tip);
        }
    }

    // ---- 輸血

    /** Which way the blood runs, how many beats have arrived, and whether the thread was torn. */
    static final class Vein {
        final boolean give; final double width, height; int beats; boolean torn;
        Vein(boolean give, double width, double height) { this.give = give; this.width = width; this.height = height; }
    }
    /**
     * A thin soft thread from the left hand to a spider lily that opens on the other body. Drops run the way the blood
     * runs; every beat the lily opens further for a friend, or fades for an enemy.
     */
    static final class Thread extends TrackedEffect {
        private static final int PARTS = 9, DROPS = 5;
        private final Anchor other; private final Vein vein; private int beats, flash = -100, ended = -1;
        Thread(Anchor body, Anchor other, Vein vein) { super(body, BloodArts.BEATS * BloodArts.BEAT + 22, 14); this.other = other; this.vein = vein; }
        @Override public double extent() { return 28; }
        @Override public int modelBudget() { return 56; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (vein.beats != beats) { beats = vein.beats; flash = age; }
            if (closing > 0 && ended < 0) ended = age;
            int gone = ended < 0 ? -1 : age - ended;
            VfxMath.Frame f = seat(anchor);
            V hand = new V(.42, .86, .38), foot = f.local(other.at()), flat = new V(foot.x(), 0, foot.z()), near = flat.length() < .1 ? V.FORWARD : flat.unit();
            V heart = foot.add(up(vein.height * .62)).sub(near.mul(vein.width / 2 + .08)), side = near.cross(V.UP);
            double far = heart.sub(hand).length(), sag = .3 + far * .06, grow = out(span(age, 0, 5));
            V a = hand.lerp(heart, .3).sub(up(sag)).sub(side.mul(.5 + .3 * Math.sin(age * .13))), b = hand.lerp(heart, .72).add(up(.35 * sag)).add(side.mul(.45 + .3 * Math.sin(age * .17 + 1)));
            java.util.function.DoubleFunction<V> way = u -> VfxMath.bezier(hand, a, b, heart, u);
            // Torn: both halves whip back to their ends. Done: the whole thread is drawn into whoever it fed.
            double from = 0, to = grow;
            if (gone >= 0 && !vein.torn) { double q = in(span(gone, 0, 6)); if (vein.give) from = q; else to = 1 - q; }
            double gap = gone >= 0 && vein.torn ? out(span(gone, 0, 7)) * .5 : 0;
            for (int i = 0; i < PARTS; i++) {
                double u = from + (to - from) * i / PARTS, w = from + (to - from) * (i + 1) / PARTS, middle = (u + w) / 2;
                if (w - u < .004 || gap > 0 && Math.abs(middle - .5) < gap) continue;
                double thick = .04 + .05 * bulge(age, middle);
                V p = way.apply(u), q = way.apply(w), over = q.sub(p).unit().mul(.03);
                if (gap > 0) { p = p.sub(up(gap * swell(u) * 1.4)); q = q.sub(up(gap * swell(w) * 1.4)); }
                c.beam(i, RED, p.sub(over), q.add(over), thick);
                c.beam(PARTS + i, GLASS, p.sub(over), q.add(over), thick * 1.9);
            }
            if (gone < 0) for (int i = 0; i < DROPS; i++) {
                double u = place(age, i);
                if (u > grow) continue;
                V at = way.apply(u), step = way.apply(Math.min(1, u + .03)).sub(way.apply(Math.max(0, u - .03)));
                bead(c, 18 + i, STONE, at, step.mul(vein.give ? 1 : -1), (.13 + .1 * u) * swell(.12 + .76 * u), 2.1);
            }
            lily(c, age, gone, heart, near.mul(-1).add(up(.55)).unit());
            // Drops fall where the thread sags lowest.
            if (gone < 0 && age % 6 == 3) c.point(Layer.BODY, Paint.dust(MIST, 1f), way.apply(.35).sub(up(.2)));
            sounds(c, age, gone, heart);
        }
        /** A drop's place on the thread, 0 at the caster. It reaches its end exactly on a beat. */
        private double place(int age, int index) {
            double u = ((age - BloodArts.BEAT) / (double) (BloodArts.BEAT * 2.5) + index / (double) DROPS) % 1;
            if (u < 0) u++;
            return vein.give ? u : 1 - u;
        }
        private double bulge(int age, double u) {
            double most = 0;
            for (int i = 0; i < DROPS; i++) { double d = u - place(age, i); most = Math.max(most, Math.exp(-d * d * 160)); }
            return most;
        }
        private void lily(Canvas c, int age, int gone, V heart, V normal) {
            double beat = Math.max(0, 1 - (age - flash) / 7.0), open = out(span(age, 3, 11)) * (.45 + .55 * (vein.give ? beats : BloodArts.BEATS - beats) / BloodArts.BEATS) + .18 * beat;
            double fade = gone < 0 ? 1 : vein.torn ? 1 - in(span(gone, 0, 6)) : 1 - in(span(gone, 5, 13)), size = .82 * Math.max(.8, Math.min(1.7, vein.height / 1.8)) * fade;
            if (size * open < .04) return;
            if (gone >= 0 && vein.give && !vein.torn) open += .5 * out(span(gone, 0, 5));
            for (int i = 0; i < 6; i++) {
                double angle = i * Math.PI / 3 + age * .012;
                V out = around(V.ZERO, normal, 1, angle), knee = heart.add(out.mul(.5 * open).add(normal.mul(.42)).mul(size)), end = knee.add(out.mul(.5 * open).sub(normal.mul(.62 * open - .15)).mul(size)), curl = end.add(out.mul(-.22 * open).sub(normal.mul(.3 * open)).mul(size));
                c.beam(23 + i * 3, RED, heart, knee, .1 * size);
                c.beam(24 + i * 3, i % 2 == 0 ? RED : STONE, knee, end, .13 * size);
                c.beam(25 + i * 3, GLASS, end, curl, .1 * size);
            }
            // The long threads are what makes a spider lily.
            for (int i = 0; i < 6; i++) {
                V out = around(V.ZERO, normal, 1, i * Math.PI / 3 + .52 + age * .012), end = heart.add(out.mul(.85 * open).add(normal.mul(.8 + .25 * beat)).mul(size));
                c.beam(41 + i, HOT, heart.add(normal.mul(.2 * size)), end, .022 * size + .008);
            }
            ball(c, 47, heart, .24 * size * (1 + .5 * beat), age);
        }
        private void sounds(Canvas c, int age, int gone, V heart) {
            if (age == 0) { c.sound(Layer.IMPACT, "item.trident.throw", .4f, 1.7f); c.sound(Layer.IMPACT, "block.honey_block.slide", .8f, 1.3f); }
            if (age == 5) c.soundAt(Layer.IMPACT, heart, "block.honey_block.place", .7f, 1.2f);
            if (flash == age && beats > 0) {
                if (vein.give) c.soundAt(Layer.IMPACT, heart, "entity.generic.drink", .5f, 1.1f + beats * .1f); else c.sound(Layer.IMPACT, "entity.generic.drink", .5f, .8f + beats * .08f);
                c.soundAt(Layer.IMPACT, heart, "entity.warden.heartbeat", .7f, vein.give ? 1.3f : .8f);
                mist(c, heart, 5, .35);
            }
            if (gone != 0) return;
            if (vein.torn) { c.sound(Layer.IMPACT, "item.lead.break", .9f, .8f); c.soundAt(Layer.IMPACT, heart, "entity.slime.squish_small", .7f, 1.2f); }
            else { c.soundAt(Layer.IMPACT, heart, vein.give ? "block.amethyst_block.chime" : "entity.generic.splash", .8f, vein.give ? .9f : 1.1f); if (vein.give) c.point(Layer.IMPACT, Paint.of(ParticleKind.HEART), heart.add(up(.7))); }
        }
    }

    // ---- 沸血

    /** Two plumes of steam behind the shoulders, veins that glow on the back, and a boil around the feet. The phase counts hits. */
    static final class Steam extends TrackedEffect {
        private static final int WISP = 6;
        private int seen, flare = -100;
        Steam(Anchor body, int ticks) { super(body, ticks + 8, 8); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; flare = age; }
            double hot = Math.max(0, 1 - (age - flare) / 8.0), heat = out(span(age, 0, 10)) * (1 - closing), rush = 1 + .5 * hot;
            for (int side = -1; side <= 1; side += 2) {
                // A wisp that leaves the shoulder thin and hot, swings up and back, and thins out again. A hit drives it higher.
                V before = null;
                double tall = heat * (.8 + .5 * hot);
                for (int i = 0; i <= WISP; i++) {
                    double u = i / (double) WISP, swing = Math.sin(u * 6.5 - age * .34 + side) * .26 * u;
                    V at = new V(side * (.3 + .5 * u * tall) + swing, 1.36 + 1.5 * u * tall, -.24 - (.95 * out(u) - .35 * u * u) * tall + swing * .4);
                    if (before != null && at.sub(before).length() > .03) c.beam((side < 0 ? 0 : WISP) + i - 1, i == 1 ? GLASS : PALE, before, before.lerp(at, 1 - .55 * u * u), (.04 + .1 * swell(.1 + .85 * u)) * heat);
                    before = at;
                }
            }
            // Veins: a stem on the spine and branches to the shoulders and hips.
            double pulse = Math.max(hot * .9, Math.max(0, Math.sin(age * .55))), w = (.035 + .025 * pulse) * heat;
            Look vein = hot > .6 ? HOT : STONE;
            if (w > .008) {
                V low = new V(0, .82, -.19), high = new V(0, 1.24, -.19);
                c.beam(12, vein, low, high, w * 1.3);
                for (int side = -1; side <= 1; side += 2) {
                    c.beam(side < 0 ? 13 : 14, vein, high, new V(side * .3, 1.42, -.16), w);
                    c.beam(side < 0 ? 15 : 16, vein, new V(0, 1.02, -.19), new V(side * .22, .9, -.18), w * .8);
                    c.beam(side < 0 ? 17 : 18, vein, new V(side * .43, 1.36, -.1), new V(side * .46, .78, -.08), w);
                }
            }
            // The ground boils: bubbles swell and burst, all below the knees. Half of them rise ahead, where the caster sees them.
            for (int i = 0; i < 6; i++) {
                double clock = age * .07 + i * .37, u = clock % 1, a = i % 2 == 0 ? i * 1.05 + (int) clock * 2.4 : 1.5 * noise(c.seed(), i * 7 + (int) clock) - .75, r = (i % 2 == 0 ? .75 : 2.3) + .5 * noise(c.seed(), i + (int) clock);
                double size = (.1 + .22 * smooth(u)) * (u > .85 ? 1 + (u - .85) * 2 : 1) * heat;
                if (size < .03) continue;
                c.model(19 + i, i % 3 == 0 ? RED : GLASS, VfxMath.polar(r, a, size * .35), new V(size, size * (.7 + .3 * u), size), Quat.axis(V.UP, a));
                if (u > .93) c.point(Layer.BODY, Paint.dust(BRIGHT, .8f), VfxMath.polar(r, a, .3));
            }
            if (closing == 0 && age % 5 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, new V(age % 2 == 0 ? .3 : -.3, 1, -.7), .05), new V(age % 2 == 0 ? .32 : -.32, 1.4, -.3));
            if (closing > 0 && closing < .2) { c.sound(Layer.IMPACT, "block.fire.extinguish", .6f, 1.1f); wave(c, Layer.IMPACT, ParticleKind.WHITE_SMOKE, up(.3), 12, .08); }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1f, 1.2f); c.sound(Layer.IMPACT, "block.lava.extinguish", .5f, .8f); circle(c, Layer.IMPACT, Paint.dust(BRIGHT, 1.2f), up(.15), V.UP, 1, 14, 0); }
            if (closing == 0 && age % 20 == 10) { c.sound(Layer.DECORATION, "block.bubble_column.upwards_ambient", .35f, 1.2f); c.sound(Layer.DECORATION, "entity.warden.heartbeat", .3f, 1.7f); }
        }
    }
    /** Boiling drops spit off the enemy and turn to steam. The third time it is a whole gush. */
    static final class Scald implements Effect {
        private final boolean gush;
        Scald(boolean gush) { this.gush = gush; }
        @Override public int duration() { return gush ? 16 : 12; }
        @Override public void frame(int age, Canvas c) {
            int drops = gush ? 7 : 4;
            for (int i = 0; i < drops; i++) {
                double a = i * Math.PI * 2 / drops + noise(c.seed(), i), speed = .16 + .07 * noise(c.seed(), i + 9);
                V at = new V(Math.sin(a) * speed * age, .25 * age - .028 * age * age + .1, Math.cos(a) * speed * age - .3), way = new V(Math.sin(a) * speed, .25 - .056 * age, Math.cos(a) * speed);
                bead(c, i, i % 2 == 0 ? RED : GLASS, at, way, (gush ? .26 : .2) * (1 - in(span(age, 2, 11))), 2);
            }
            for (int curl = 0; curl < (gush ? 3 : 2); curl++) {
                double t = span(age, curl, duration() - 3 + curl), head = out(t), tail = in(t), w = (gush ? .17 : .12) * swell(.15 + .85 * t);
                V before = null;
                for (int i = 0; i <= 3 && t > 0 && t < 1; i++) {
                    double u = tail + (head - tail) * i / 3;
                    V at = new V((curl - .5) * .5 + .2 * Math.sin(u * 7 + curl * 2), .15 + 1.5 * u, -.35 + .15 * Math.cos(u * 7 + curl));
                    if (before != null && at.sub(before).length() > .02) c.beam(24 + curl * 3 + i, PALE, before, at, w * swell(.2 + .25 * i));
                    before = at;
                }
            }
            if (gush) crown(c, 14, 8, new V(0, -.5, 0), V.UP, .9, 1.1, (age + 1) / 13.0, .2);
            if (age != 0) return;
            c.sound(Layer.IMPACT, "block.fire.extinguish", gush ? .45f : .25f, gush ? 1.4f : 1.9f); c.sound(Layer.IMPACT, "entity.slime.squish_small", .5f, 1.2f);
            if (gush) c.sound(Layer.IMPACT, "entity.generic.splash", .45f, 1.3f);
            mist(c, V.ZERO, gush ? 8 : 4, .3);
        }
    }

    // ---- 凝血

    /** The debt: dark crusts hang on the hips and drip, one for every {@link #EACH} of health. The value is the share of health that waits, below zero once it was washed off; the phase counts blows. */
    static final class Scab extends TrackedEffect {
        private static final int COUNT = 6;
        private static final double EACH = .05;
        private static final int[] ORDER = {0, 3, 1, 5, 2, 4};
        private double shown; private int seen, flare = -100;
        Scab(Anchor body) { super(body, 5990, 10); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; flare = age; c.sound(Layer.IMPACT, "block.honey_block.place", .7f, .6f); c.sound(Layer.IMPACT, "block.nether_wart.break", .6f, .6f); }
            boolean washed = anchor.value < 0;
            if (!washed) shown += (anchor.value / EACH - shown) * .5;
            double fall = in(closing), knock = Math.max(0, 1 - (age - flare) / 6.0);
            for (int i = 0; i < COUNT; i++) {
                double a = i * Math.PI * 2 / COUNT + .3, there = Math.clamp(shown - ORDER[i] + (ORDER[i] == 0 ? .5 : 0), 0, 1), size = there * (.25 + .06 * noise(c.seed(), i)) * (1 + .35 * knock) * (washed ? 1 : 1 - closing);
                if (size < .03) continue;
                V out = VfxMath.polar(1, a, 0), at = VfxMath.polar(.42 + .1 * knock + (washed ? .9 * out(closing) : 0), a, (.8 + .12 * (i % 2)) * (1 - (washed ? fall : 0)) + .05);
                c.model(i, CRUST, at, new V(size, size * 1.25, size * .55), Quat.look(out).mul(Quat.axis(V.FORWARD, .5 * jitter(c.seed(), i + 9))));
                c.model(COUNT + i, knock > .5 ? HOT : STONE, at.add(out.mul(size * .2)), new V(size * .22, size * .85, size * .3), Quat.look(out).mul(Quat.axis(V.FORWARD, .5 * jitter(c.seed(), i + 9) + .3)));
                double u = (age * .05 + i * .41) % 1;
                if (closing == 0 && i % 2 == 0) bead(c, 12 + i / 2, RED, new V(at.x(), at.y() * (1 - in(u)), at.z()), V.UP, .1 * there * (1 - .3 * u), 2.2);
            }
            if (!washed || closing <= 0) return;
            crown(c, 16, 10, V.ZERO, V.UP, 1.1, .7, closing, .2);
            if (closing < .15) { c.sound(Layer.IMPACT, "entity.generic.splash", .6f, 1.4f); c.sound(Layer.IMPACT, "block.honey_block.break", .6f, 1.3f); }
        }
    }

    // ---- 星衛

    /** An orb leaves its circle, closes around an arrow and takes it down. The anchor stands where the caster stood; orb, arrow and its way are world places. */
    static final class Gulp implements Effect {
        private static final int MEET = 3;
        private final Anchor body; private final V orb, at, way;
        Gulp(Anchor body, V orb, V at, V way) { this.body = body; this.orb = orb; this.at = at; this.way = way.length() < 1e-6 ? V.FORWARD : way.unit(); }
        @Override public int duration() { return 17; }
        @Override public void frame(int age, Canvas c) {
            VfxMath.Frame f = seat(body);
            V from = f.local(orb), to = f.local(at), fly = f.local(at.add(way)).sub(to);
            double q = in(span(age, 0, MEET)), size = .36 + .5 * out(span(age, MEET - 1, MEET + 2)) - .5 * in(span(age, MEET + 2, MEET + 6));
            V ball = from.lerp(to, q);
            if (age < MEET + 6) ball(c, 0, ball, size, age);
            if (age <= MEET) bead(c, 3, RED, ball.sub(to.sub(from).unit().mul(.3)), to.sub(from), .16, 3);
            // The arrow: held still for a moment, then two halves that fall.
            double broken = span(age, MEET + 2, 16);
            for (int half = 0; half < 2; half++) {
                double s = half == 0 ? 1 : -1;
                V middle = to.add(fly.mul(s * (.24 + .5 * out(broken)))).sub(up(Math.min(to.y() - .05, 1.5 * in(broken))));
                V lean = VfxMath.rotate(fly, new V(.4, 1, .3), s * broken * 2.4);
                double wide = .06 * (1 - in(span(age, 13, 17))) + .004;
                c.beam(4 + half, DEEP, middle.sub(lean.mul(.22)), middle.add(lean.mul(.22)), wide);
                c.beam(6 + half, half == 0 ? HOT : GLASS, middle.add(lean.mul(s * .2)), middle.add(lean.mul(s * .34)), wide * 2);
            }
            if (age > MEET) crown(c, 10, 8, to, fly.mul(-1).add(up(.2)), .75, .9, (age - MEET) / 10.0, .2);
            if (age == 0) c.sound(Layer.IMPACT, "entity.slime.jump_small", .7f, 1.4f);
            if (age == MEET) { c.soundAt(Layer.IMPACT, to, "entity.slime.squish", .8f, .9f); c.soundAt(Layer.IMPACT, to, "entity.item.break", .5f, 1.4f); mist(c, to, 7, .4); }
        }
    }
}
