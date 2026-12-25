package com.customrpg.talents.series.beast;

import com.customrpg.talents.series.beast.Beasts.Pose;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.beast.Beasts.*;
import static com.customrpg.talents.series.beast.BeastVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the helpers of a moment look like: a feast in the grass, a python, a boar at full speed, and what small things the variants leave. */
final class WildVfx {
    private WildVfx() {}

    /** Turns places in the world into places of an effect that follows an anchor. Both live on the same stage. */
    private static Frame seat(Anchor anchor, V heading) { return Frame.facing(anchor.at(), anchor.direction() == null ? heading : anchor.direction(), 0); }

    // ---- 誘餌

    /** A joint of roast meat tumbles through the air, thuds down, and loses a piece with every bite until only bones are left. Eyes watch it from the ferns until the pack springs. */
    static final class Feast extends TrackedEffect {
        static final int FLIGHT = 11;
        private static final int REST = 36, WATCHERS = 3;
        private static final Look CRUST = Look.block("terracotta"), DONE = Look.block("brown_terracotta"), FLESH = Look.block("red_terracotta"), FAT = Look.block("pink_terracotta");
        private final V hand;
        /** The phase of the anchor counts bites; its value is one once the pack has sprung. Hand is where the meat leaves it. */
        Feast(Anchor anchor, V hand, int stay) { super(anchor, FLIGHT + stay + REST, REST); this.hand = hand; }
        @Override public int sampleBudget() { return 60; }
        private int bitten, bite = -20;
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != bitten) { bitten = anchor.phase; bite = age; }
            double q = span(age, 0, FLIGHT), gone = in(span(closing, .6, 1)), after = age - FLIGHT, thud = after < 0 ? 0 : swell(span(after, 0, 5));
            V at = hand.lerp(new V(0, .42, 0), q).add(new V(0, 3 * 4 * q * (1 - q), 0));
            double shake = age - bite < 5 ? .07 * Math.sin((age - bite) * 2.6) : 0;
            Quat turn = after < 0 ? Quat.axis(new V(1, .2, 0), (1 - q) * -5.2).mul(Quat.axis(V.UP, .5)) : Quat.axis(V.UP, .5 + shake).mul(Quat.axis(V.FORWARD, .1 + shake));
            joint(c, at.sub(new V(0, .1 * thud + .5 * gone, 0)), turn, 1.15 * (.3 + .7 * q * q) * (1 - gone), closing > 0 ? 9 : bitten, thud);
            if (after >= 0 && closing == 0) watch(c, after);
            if (age == 0) c.soundAt(Layer.BODY, hand, "entity.snowball.throw", .7f, .5f);
            if (after == 0) {
                c.sound(Layer.IMPACT, "block.slime_block.fall", .9f, .7f); c.sound(Layer.IMPACT, "entity.player.attack.weak", .7f, .6f);
                wave(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .1, 0), 12, .14);
            }
            if (after > 0 && closing == 0 && age % 6 == 0) c.point(Layer.DECORATION, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .03), new V(.2 * Math.sin(age), .95, 0));
            if (age == bite && closing == 0) {
                c.sound(Layer.BODY, "entity.generic.eat", .7f, .7f); c.sound(Layer.BODY, "entity.panda.bite", .5f, .8f);
                for (int i = 0; i < 6; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "red_terracotta" : "terracotta"), new V(.5 - .12 * Math.min(8, bitten), .6, 0).add(scatter(c.seed() + age, i).mul(.25)));
            }
            if (closing > 0 && closing < .04) c.sound(Layer.BODY, "block.bone_block.break", .7f, 1.1f);
        }
        /** 22 slots. The bone with its four knobs, and the meat in slices along it, each a rough eight-sided drum; bites take slice after slice. */
        private static void joint(Canvas c, V at, Quat turn, double size, int bites, double thud) {
            if (size < .05) return;
            Joint meat = new Joint(c, 0, at, turn, size);
            meat.box(0, IVORY, 0, 0, 0, 2.05, .15, .15);
            for (int k = 0; k < 4; k++) meat.box(1 + k, IVORY, (k < 2 ? 1 : -1) * 1.05, (k % 2 == 0 ? .09 : -.09), 0, .19, .19, .19, Quat.axis(V.FORWARD, .5));
            double[] wide = {.52, .74, .8, .62};
            for (int s = 0; s < 4; s++) {
                double x = .57 - .38 * s, left = Math.clamp(1 - (bites - s * 1.6) / 1.6, 0, 1), w = wide[s] * (1 + .12 * thud);
                // Under the crust it is red, and at the end there are only ribs.
                if (left > .05) {
                    Look skin = left > .7 ? s % 2 == 0 ? CRUST : DONE : FLESH;
                    double d = w * (.45 + .55 * left);
                    meat.box(5 + s * 4, skin, x, 0, 0, .4, d, d);
                    meat.box(6 + s * 4, skin, x, 0, 0, .385, d, d, Quat.axis(LEFT, Math.PI / 4));
                    if (s == 0 || s == 3) meat.box(7 + s * 4, FAT, x + (s == 0 ? .19 : -.19), 0, 0, .05, d * .74, d * .74, Quat.axis(LEFT, .4));
                } else if (s > 0) for (int k = 0; k < 2; k++) meat.limb(5 + s * 4 + k, IVORY, new V(x, 0, 0), new V(.12, .8, k == 0 ? .8 : -.8), .5 + .06 * s, .07, .13);
            }
        }
        /** 9 slots. Whoever lies in wait. */
        private void watch(Canvas c, double t) {
            for (int i = 0; i < WATCHERS; i++) {
                double a = 1.2 + i * 2.1 + noise(c.seed(), i), up = pop(span(t, 3 + i * 3, 9 + i * 3)) * (anchor.value > 0 ? 0 : 1), blink = (int) (t + i * 17) % 34 < 2 ? .2 : 1;
                if (up < .05) continue;
                V place = VfxMath.polar(3.3, a, 0), side = VfxMath.polar(.15, a + Math.PI / 2, 0);
                c.model(24 + i * 3, i % 2 == 0 ? FERN : BUSH, place.add(new V(0, .55 * up, 0)), 1.15 * up, Quat.axis(V.UP, a + .1 * Math.sin(t * .4 + i)));
                for (int k = -1; k <= 1; k += 2) c.model(25 + i * 3 + (k + 1) / 2, SPIRIT, place.add(place.unit().mul(-.42)).add(side.mul(k)).add(new V(0, .62, 0)), new V(.17, .1 * blink * up, .05), Quat.look(place.mul(-1)).mul(Quat.axis(V.FORWARD, k * .3)));
            }
        }
    }

    // ---- 巨蟒纏身

    /**
     * One long body on one long way: through the grass in bends, up around the victim, tight at every beat, and away again.
     * Every scale sits at its distance behind the head on that way, so it flows like a real snake.
     */
    static final class Python extends TrackedEffect {
        private static final int BODY = 32, CLIMB = 9, LEAVE = 18, SKULL_AT = 43;
        private static final double LENGTH = 9, TURNS = 1.94;
        private static final Look PALE_SCALE = Look.block("bamboo_mosaic"), DARK_SCALE = Look.block("dark_oak_planks"), SADDLE = Look.block("brown_terracotta"), SKULL = Look.block("bamboo_planks"), TONGUE = Look.block("redstone_block"), EYE = Look.block("ochre_froglight");
        private final Frame space; private final V from; private final int way, hold; private final double height, width;
        private int squeezed, squeeze = -20, left = -1;
        /** From is a place in the world of the anchor. The victim is reached after so many ticks and held for so many; the phase of the anchor counts the squeezes. */
        Python(Frame space, Anchor anchor, V from, int way, int hold, double height, double width) {
            super(anchor, way + hold + LEAVE, LEAVE);
            this.space = space; this.from = from; this.way = way; this.hold = hold; this.height = height; this.width = width;
        }
        /** How many ticks it needs for a distance. */
        static int way(double far) { return (int) Math.clamp(Math.round(4 + far * .75), 6, 14); }
        @Override public int sampleBudget() { return 60; }
        @Override public double extent() { return 24; }
        @Override public int modelBudget() { return 60; }
        private double grip(int age) { return swell(span(age, squeeze - 1, squeeze + 7)); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != squeezed) { squeezed = anchor.phase; squeeze = age; }
            if (closing > 0 && left < 0) left = age;
            double radius = (width / 2 + .3) * (1 - .2 * grip(age)), tall = Math.min(1.75, height * .72);
            List<V> line = new ArrayList<>();
            V start = space.local(from).sub(space.local(anchor.at()).sub(space.local(anchor.start())));
            start = new V(start.x(), Math.max(-.6, start.y()), start.z());
            double enters = Math.atan2(start.x(), start.z()), flat = Math.hypot(start.x(), start.z()), bend = Math.min(.75, flat * .12);
            V foot = VfxMath.polar(radius + .1, enters, .13), side = VfxMath.polar(1, enters + Math.PI / 2, 0);
            for (int i = 0; i <= 18; i++) {
                double u = i / 18.0;
                line.add(start.lerp(foot, u).add(side.mul(bend * Math.sin(u * Math.PI * 3) * swell(u))).add(new V(0, u < .12 ? -.5 * (1 - u / .12) : 0, 0)));
            }
            int approach = line.size();
            for (int i = 1; i <= 40; i++) {
                double u = i / 40.0;
                line.add(VfxMath.polar((radius + .1 * (1 - u)) * (1 - .1 * u), enters + u * TURNS * Math.PI * 2, .13 + tall * Math.pow(u, 1.15)));
            }
            // The neck leaves the coil and the head hangs before the face of its victim.
            double last = enters + TURNS * Math.PI * 2;
            V top = line.getLast();
            for (int i = 1; i <= 6; i++) { double u = i / 6.0; line.add(top.add(VfxMath.polar(.5 * swell(u * .8), last, .52 * swell(u * .7)).add(VfxMath.polar(.46 * u, last + Math.PI / 2, 0)))); }
            int coiled = line.size();
            V edge = line.getLast(), out = VfxMath.polar(1, last + .7, 0), away = VfxMath.polar(1, last + .7 + Math.PI / 2, 0);
            for (int i = 1; i <= 20; i++) {
                double u = i / 20.0;
                V down = VfxMath.bezier(edge, edge.add(out.mul(.8)).add(new V(0, .1, 0)), out.mul(1.9).add(new V(0, .13, 0)), out.mul(4.6).add(new V(0, .13, 0)), u);
                line.add(down.add(away.mul(.5 * Math.sin(u * Math.PI * 2.5) * u)));
            }
            double[] far = new double[line.size()];
            for (int i = 1; i < far.length; i++) far[i] = far[i - 1] + line.get(i).sub(line.get(i - 1)).length();
            double reached = far[approach - 1], held = far[coiled - 1], total = far[far.length - 1];
            double head = age < way ? reached * smooth(span(age, 0, way)) : reached + (held - reached) * out(span(age, way, way + CLIMB));
            double sunk = 0;
            if (left >= 0) { double t = span(age, left, left + LEAVE); head += (total - head + LENGTH * .5) * in(t); sunk = in(span(t, .45, 1)); }
            snake(c, line, far, Math.min(head, total), head, age, sunk);
            sounds(c, age, foot, tall);
        }
        private static V at(List<V> line, double[] far, double d) {
            if (d <= 0) return line.getFirst();
            int i = Arrays.binarySearch(far, d);
            i = i >= 0 ? i : -i - 1;
            if (i >= far.length) return line.getLast();
            if (i == 0) return line.getFirst();
            double gap = far[i] - far[i - 1];
            return line.get(i - 1).lerp(line.get(i), gap < 1e-9 ? 1 : (d - far[i - 1]) / gap);
        }
        private static double thick(double s) { return .34 * (s < .1 ? .62 + 3 * s : s < .55 ? .92 + .18 * Math.sin((s - .1) / .45 * Math.PI) : .92 * (1 - Math.pow((s - .55) / .45, 1.4)) + .05); }
        /** 32 for the body, 11 saddles, 9 for the head. */
        private void snake(Canvas c, List<V> line, double[] far, double reach, double head, int age, double sunk) {
            double step = LENGTH / BODY, over = head - reach;
            for (int i = 0; i < BODY; i++) {
                double d = head - (i + .5) * step;
                if (d < .02 || d > reach + .01) continue;
                V a = at(line, far, d - step * .7), b = at(line, far, d + step * .7), middle = at(line, far, d), along = b.sub(a);
                if (along.length() < .02) continue;
                V back = new V(middle.x(), 0, middle.z()).unit().lerp(V.UP, middle.y() < .3 ? 1 : .15);
                double wide = thick((i + .5) / BODY) * (1 + .16 * grip(age - i / 6)) * (1 - sunk);
                if (wide < .02) continue;
                Quat turn = Quat.look(along, back);
                boolean dark = i % 3 == 2;
                c.model(i, dark ? DARK_SCALE : PALE_SCALE, middle.sub(new V(0, .3 * sunk, 0)), new V(wide * (i % 2 == 0 ? 1 : .8), wide * (i % 2 == 0 ? .8 : 1), along.length() * 1.12), turn.mul(Quat.axis(V.FORWARD, i % 2 == 0 ? 0 : Math.PI / 4)));
                if (dark) c.model(BODY + i / 3, SADDLE, middle.add(turn.rotate(new V(0, wide * .42, 0))).sub(new V(0, .3 * sunk, 0)), new V(wide * .74, wide * .22, wide * .74), turn.mul(Quat.axis(V.UP, Math.PI / 4)));
            }
            if (over > .3 || sunk > .9) return;
            V tip = at(line, far, reach), neck = at(line, far, reach - .3), way = tip.sub(neck);
            if (way.length() < .02) return;
            double strike = grip(age);
            // It looks around, and into the face of its victim whenever it squeezes.
            V look = age >= this.way + CLIMB && left < 0 ? way.unit().lerp(new V(-tip.x(), .1, -tip.z()).unit(), .2 + .3 * Math.sin(age * .13) + .45 * strike) : way;
            head(c, SKULL_AT, tip.add(new V(0, .04, 0)), Quat.look(look), (1 - sunk) * (1 + .1 * strike), .25 + .75 * strike, age);
        }
        /** 9 slots. A flat wedge: broad cheeks, a narrow snout, a lower jaw, two eyes and a forked tongue. */
        private static void head(Canvas c, int slot, V at, Quat facing, double size, double jaw, int age) {
            Joint skull = new Joint(c, slot, at, facing, size);
            skull.box(0, SKULL, 0, .02, .02, .34, .22, .34, Quat.axis(V.UP, Math.PI / 4));
            skull.box(1, SKULL, 0, .0, .24, .28, .16, .32);
            skull.box(2, SADDLE, 0, .12, .13, .2, .06, .46);
            Joint chin = skull.to(0, -.07, -.04).lift(-.55 * jaw);
            chin.box(3, SKULL, 0, -.02, .22, .24, .05, .36);
            for (int side = -1; side <= 1; side += 2) skull.box(4 + (side + 1) / 2, EYE, side * .145, .085, .2, .06, .1, .11);
            double flick = Math.max(0, Math.sin(age * .55)) * (Math.sin(age * .21) > -.3 ? 1 : 0);
            if (flick < .1) return;
            Joint tongue = skull.to(0, -.03, .34).lift(.25 * Math.sin(age * 1.9));
            tongue.limb(6, TONGUE, V.ZERO, V.FORWARD, .2 * flick, .035, .035);
            for (int side = -1; side <= 1; side += 2) tongue.limb(7 + (side + 1) / 2, TONGUE, new V(0, 0, .19 * flick), new V(side * .55, 0, 1), .12 * flick, .025, .025);
        }
        private void sounds(Canvas c, int age, V foot, double tall) {
            if (age == 0) c.soundAt(Layer.WARNING, foot, "entity.cat.hiss", .8f, .5f);
            if (age < way && age % 3 == 0) { V at = space.local(from).sub(space.local(anchor.start())).lerp(foot, age / (double) way); c.soundAt(Layer.BODY, at, "block.moss.step", .7f, .8f); c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "jungle_leaves"), at.add(new V(0, .2, 0))); }
            if (age == way) { c.sound(Layer.IMPACT, "entity.cat.hiss", .9f, .7f); c.sound(Layer.IMPACT, "item.lead.tied", .9f, .6f); }
            if (age != squeeze) return;
            V belly = new V(0, tall * .6, 0);
            c.soundAt(Layer.IMPACT, belly, "entity.turtle.egg_crack", .8f, .6f); c.soundAt(Layer.IMPACT, belly, "block.slime_block.step", .8f, .5f);
            for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.CRIT, VfxMath.polar(1, i * Math.PI / 4, .3), .3), belly);
            for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.dust(BLOOD, 1f), belly.add(scatter(c.seed() + age, i).mul(.4)));
        }
    }

    // ---- 騎野豬

    /** The thicket the boar breaks out of: it shakes at the whistle, then bursts away to both sides and lies flat. */
    static final class Whistle implements Effect {
        static final int BURST = 6;
        private final double size;
        Whistle(double size) { this.size = size; }
        @Override public int duration() { return 34; }
        @Override public void frame(int age, Canvas c) {
            thicket(c, 0, V.ZERO, size, age, BURST);
            if (age == 0) { c.sound(Layer.WARNING, "block.note_block.flute", .9f, 1.5f); c.sound(Layer.WARNING, "entity.parrot.ambient", .6f, 1.7f); }
            if (age == 3) c.sound(Layer.WARNING, "block.note_block.flute", 1f, 2f);
            if (age == BURST) { c.sound(Layer.IMPACT, "entity.hoglin.angry", 1f, .8f); c.sound(Layer.IMPACT, "block.azalea_leaves.break", .9f, .7f); }
        }
    }
    /** 9 slots. Ferns and leaves that hide something big, until it breaks through them. */
    private static void thicket(Canvas c, int slot, V at, double size, double t, int burst) {
        double grown = pop(span(t, 0, 4)), open = out(span(t, burst, burst + 5)), gone = in(span(t, burst + 14, burst + 26)), nervous = t < burst ? .14 : 0;
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3 + .4, r = (.55 + .75 * open) * size;
            Quat turn = Quat.axis(VfxMath.polar(1, a + Math.PI / 2, 0), 1.35 * open + nervous * Math.sin(t * 2.6 + i)).mul(Quat.axis(V.UP, i * 1.3));
            double tall = (1.5 + .4 * noise(c.seed(), i)) * grown * (1 - gone) * size;
            if (tall > .04) c.model(slot + i, i % 3 == 2 ? BUSH : FERN, at.add(VfxMath.polar(r, a, 0)).add(turn.rotate(new V(0, tall / 2, 0))), tall, turn);
        }
        for (int i = 0; i < 3; i++) {
            double u = t - burst, big = (.85 + .2 * i) * size * grown * (1 - in(span(u, 2, 14)));
            V way = VfxMath.polar(.16, i * 2.1 + .3, .2 + .05 * i), spot = at.add(VfxMath.polar(.4 * size, i * 2.1 + .3, .5 * size)).add(u > 0 ? way.mul(u).sub(new V(0, .016 * u * u, 0)) : scatter(c.seed() + (long) t, i).mul(nervous * .5));
            if (big > .04) c.model(slot + 6 + i, i == 1 ? MOSS : LEAVES, spot, big, Quat.axis(scatter(c.seed(), i), i + Math.max(0, u) * .3));
        }
        if (t == burst) for (int i = 0; i < 14; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "jungle_leaves"), at.add(scatter(c.seed(), i).mul(.8 * size)).add(new V(0, .8 * size, 0)));
    }
    /**
     * What a running boar does to the ground: two curls of turf before its shoulders, clods from its hooves, cloven prints.
     * The value of the anchor is 0 while it comes, 1 under its rider and 2 as it charges with lowered tusks; the phase counts whom it ran over.
     */
    static final class Gallop extends TrackedEffect {
        private record Print(V at, double angle, int born) {}
        private record Clod(V at, V way, int born, int kind) {}
        private static final int PRINTS = 6, CLODS = 10, FADES = 26, FALLS = 13;
        private final double size; private final V heading;
        private final Deque<Print> prints = new ArrayDeque<>(); private final Deque<Clod> clods = new ArrayDeque<>();
        private V last; private double walked, pace; private int met, struck = -20, thrown;
        Gallop(Anchor anchor, double size, int ticks) { super(anchor, ticks, 8); this.size = size; heading = anchor.direction(); met = anchor.phase; }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != met) { met = anchor.phase; struck = age; }
            boolean charges = anchor.value > 1.5;
            Frame here = seat(anchor, heading);
            V at = anchor.at(), moved = last == null ? V.ZERO : at.sub(last);
            last = at;
            double way = Math.hypot(moved.x(), moved.z());
            pace += (Math.min(1, way * 2.6) - pace) * .35; walked += way;
            tread(age, at, moved, way);
            int i = 0;
            for (Print print : prints) {
                double t = age - print.born, grown = pop(span(t, 0, 3)) * (1 - in(span(t, FADES - 8, FADES))) * (1 - closing);
                if (grown > .05) for (int k = -1; k <= 1; k += 2) {
                    V local = here.local(print.at.add(VfxMath.polar(.07 * k * size, print.angle + Math.PI / 2, 0)));
                    c.model(i * 2 + (k + 1) / 2, DARK, local, new V(.1, .3, .04).mul(size * grown), flat(Math.atan2(here.forward().cross(VfxMath.polar(1, print.angle, 0)).y(), here.forward().dot(VfxMath.polar(1, print.angle, 0))) + k * .16));
                }
                i++;
            }
            i = 0;
            for (Clod clod : clods) {
                double t = age - clod.born, big = (.2 + .16 * noise(c.seed(), clod.kind)) * size * (1 - in(span(t, 6, FALLS)));
                V place = clod.at.add(clod.way.mul(t)).add(new V(0, -.022 * t * t, 0));
                if (t >= 0 && big > .02 && place.y() > clod.at.y() - .15) c.model(12 + i, clod.kind % 3 == 0 ? MOSS : DIRT, here.local(place), big, Quat.axis(scatter(c.seed(), clod.kind), t * .5));
                i++;
            }
            plough(c, age, charges ? 1.35 : 1, pace * (1 - closing));
            if (charges) tusks(c, 30, age, 1 - closing);
            int t = age - struck;
            if (t < 7) crescent(c, 36, IVORY, new V(0, .6 * size, .7 * size), new V(0, .85, -.5), new V(0, .5, 1), 1.35 * size, 170 * out(span(t, -1, 3)), 7, .3 * size * (1 - in(span(t, 2, 7))));
            sounds(c, age, charges, t, way);
        }
        private void tread(int age, V at, V moved, double way) {
            prints.removeIf(print -> age - print.born > FADES); clods.removeIf(clod -> age - clod.born > FALLS);
            if (way < .05) return;
            double angle = Math.atan2(moved.x(), moved.z());
            if (walked > 1.05) {
                walked = 0;
                if (prints.size() >= PRINTS) prints.removeFirst();
                prints.add(new Print(at.add(VfxMath.polar((prints.size() + age & 1) == 0 ? .3 * size : -.3 * size, angle + Math.PI / 2, .035)), angle, age));
            }
            if (clods.size() < CLODS) {
                int kind = thrown++;
                double side = kind % 2 == 0 ? 1 : -1;
                clods.add(new Clod(at.add(VfxMath.polar(-.55 * size, angle + .3 * side, .12)), VfxMath.polar(-.07 - .05 * noise(kind, 1), angle + side * (.35 + .5 * noise(kind, 2)), .16 + .1 * noise(kind, 3)), age, kind));
            }
        }
        /** 8 slots. On both sides of the snout the ground stands up and falls outward. */
        private void plough(Canvas c, int age, double strong, double pace) {
            if (pace < .1) return;
            for (int side = -1; side <= 1; side += 2) for (int k = 0; k < 4; k++) {
                double beat = .5 + .5 * Math.sin(age * 1.25 + k * 1.7 + side), tall = (.62 - .11 * k) * (.7 + .5 * beat) * pace * strong * size, lean = side * (.35 + .28 * k);
                V foot = new V(side * (.42 + .2 * k), -.04, 1.15 - .42 * k).mul(size);
                column(c, 22 + (side + 1) * 2 + k, k % 2 == 0 ? DIRT : MOSS, foot, new V(Math.sin(lean), Math.cos(lean), -.25), tall, .3 * size * strong, k * .7 + side);
            }
        }
        /** 6 slots. In its last charge everything is behind two tusks as long as an arm. */
        private void tusks(Canvas c, int slot, int age, double grown) {
            for (int side = -1; side <= 1; side += 2) {
                V a = new V(side * .3, .45, .95).mul(size), b = new V(side * .62, .5, 1.45).mul(size), d = new V(side * .58, .95, 1.85).mul(size), e = new V(side * .4, 1.4, 1.9).mul(size);
                int i = slot + (side + 1) / 2 * 3;
                c.beam(i, IVORY, a, b, .22 * size * grown); c.beam(i + 1, IVORY, b, d, .17 * size * grown); c.beam(i + 2, IVORY, d, e, .1 * size * grown);
            }
        }
        private void sounds(Canvas c, int age, boolean charges, int struck, double way) {
            if (way > .05 && age % 5 == 0) { c.sound(Layer.BODY, "entity.horse.gallop", .55f, charges ? .75f : .65f); c.point(Layer.BODY, Paint.of(ParticleKind.DUST_PLUME), new V(0, .15, -.8 * size)); }
            if (age % 26 == 12) c.sound(Layer.BODY, "entity.hoglin.ambient", .6f, .85f);
            if (age % 13 == 4) for (int k = -1; k <= 1; k += 2) c.point(Layer.DECORATION, Paint.moving(ParticleKind.WHITE_SMOKE, new V(k * .5, .1, 1), .09), new V(k * .14, .75, 1.35).mul(size));
            if (struck == 0) {
                c.sound(Layer.IMPACT, "entity.hoglin.attack", 1f, charges ? .6f : .85f); c.sound(Layer.IMPACT, "entity.goat.ram_impact", charges ? 1f : .7f, charges ? .6f : .9f);
                for (int i = 0; i < 9; i++) c.point(Layer.IMPACT, i % 3 == 0 ? Paint.of(ParticleKind.CRIT) : dirt(), new V(0, .7, 1.1).mul(size).add(scatter(c.seed() + age, i).mul(.6)));
            }
        }
    }
    /** The grass closes behind it. */
    static final class Gone implements Effect {
        private final double size;
        Gone(double size) { this.size = size; }
        @Override public int duration() { return 30; }
        @Override public void frame(int age, Canvas c) {
            thicket(c, 0, V.ZERO, size * .95, age + 3, 5);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.hoglin.retreat", .8f, .8f); c.sound(Layer.IMPACT, "block.azalea_leaves.place", .9f, .6f); }
        }
    }
    /** The boar and its rider for demonstrations, where no real animal can be. The value of the anchor is 1 while somebody sits on it. */
    static final class Mount extends TrackedEffect {
        private static final Look COAT = Look.block("green_terracotta"), SKIN = Look.block("terracotta"), HAIR = Look.block("spruce_planks");
        private final double size; private double stride; private V last;
        Mount(Anchor anchor, double size, int ticks) { super(anchor, ticks, 2); this.size = size; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V moved = last == null ? V.ZERO : anchor.at().sub(last);
            last = anchor.at();
            double way = Math.hypot(moved.x(), moved.z());
            stride += way * 1.9;
            Pose pose = way > .03 ? new Pose(stride, .75, .07 * Math.cos(stride), anchor.value > 1.5 ? -.3 : -.06 * Math.cos(stride), 0, 0) : new Pose(0, 0, 0, .1, 0, 0);
            boar(c, 0, V.ZERO, Quat.IDENTITY, size * (1 - closing), pose);
            if (anchor.value < .5 || anchor.value > 1.5 || closing > 0) return;
            Joint rider = new Joint(c, 24, new V(0, 1.42 * size + .05 * Math.sin(stride), -.02), Quat.IDENTITY, 1).lift(.08 * Math.cos(stride));
            rider.box(0, COAT, 0, .32, -.05, .46, .62, .25);
            rider.box(1, SKIN, 0, .86, -.02, .42, .42, .42); rider.box(2, HAIR, 0, 1.02, -.05, .45, .16, .46);
            for (int side = -1; side <= 1; side += 2) {
                int k = (side + 1) / 2;
                rider.limb(3 + k, DARK, new V(side * .24, .04, .0), new V(side * .35, -.55, .7), .62, .2, .2);
                rider.limb(5 + k, COAT, new V(side * .3, .52, -.02), new V(side * -.05, -.5, .8), .55, .15, .15);
            }
        }
    }

    // ---- what the variants leave

    /** A piece of comb, dripping with honey. It leans in the grass, breathes a little, and bursts into drops for whoever eats it. */
    static final class Comb extends TrackedEffect {
        /** The value of the anchor is one when somebody has eaten it. */
        Comb(Anchor anchor, int ticks) { super(anchor, ticks + 8, 8); }
        @Override public int sampleBudget() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grown = pop(span(age, 0, 7)) * (1 - in(closing)), rise = .05 * Math.sin(age * .12);
            if (grown > .03) {
                Joint comb = new Joint(c, 0, new V(0, .5 + rise, 0), Quat.axis(V.UP, age * .03), grown).lift(-.35);
                // Three bars at sixty degrees make a hexagon.
                for (int k = 0; k < 3; k++) comb.box(k, COMB, 0, 0, 0, .8, .46, .16 + .012 * k, Quat.axis(V.FORWARD, k * Math.PI / 3));
                for (int k = 0; k < 3; k++) {
                    double drip = (age * .03 + k * .37) % 1;
                    comb.limb(3 + k, HONEY, new V(-.22 + .22 * k, -.28, .02), DOWN, .14 + .26 * drip, .09, .07);
                }
                for (int k = 0; k < 2; k++) c.model(6 + k, HONEY, new V(.1 * k, .03 + .008 * k, 0), new V(.85 - .25 * k, .05, .7 + .1 * k).mul(grown), Quat.axis(V.UP, .4 + k));
            }
            if (age % 24 == 6 && closing == 0) c.point(Layer.DECORATION, Paint.textured(ParticleKind.FALLING, "honey_block"), new V(0, .3, 0));
            if (age == 0) c.sound(Layer.BODY, "block.honey_block.place", .7f, .9f);
            if (closing > 0 && closing < .2 && anchor.value > 0) {
                c.sound(Layer.IMPACT, "item.honey_bottle.drink", .8f, 1.1f); c.sound(Layer.IMPACT, "block.beehive.drip", 1f, 1.2f);
                for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, i % 3 == 0 ? Paint.of(ParticleKind.HEART) : Paint.textured(ParticleKind.BLOCK, "honey_block"), new V(0, .6, 0).add(scatter(c.seed(), i).mul(.5)));
            }
        }
    }
    /** The wolves lift their heads and howl along: rings of sound leave every mouth. */
    static final class Choir implements Effect {
        static final int MOST = 4;
        private final List<V> mouths;
        Choir(List<V> mouths) { this.mouths = mouths.subList(0, Math.min(MOST, mouths.size())); }
        @Override public int duration() { return 26; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < mouths.size(); i++) for (int r = 0; r < 2; r++) {
                double t = age - i * 2 - r * 6, q = span(t, 0, 12);
                if (t >= 0 && q < 1) crescent(c, i * 12 + r * 6, r == 0 ? SPIRIT : IVORY, mouths.get(i), V.FORWARD, V.UP, .3 + 1.3 * out(q), 110, 6, .2 * (1 - in(q)));
            }
            for (int i = 0; i < mouths.size(); i++) if (age == i * 2) c.soundAt(Layer.BODY, mouths.get(i), i % 2 == 0 ? "entity.wolf_big.whine" : "entity.wolf.whine", .8f, .5f + .08f * i);
        }
    }
}
