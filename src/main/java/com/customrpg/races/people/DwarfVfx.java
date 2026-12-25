package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Walls that walk along. */
final class DwarfVfx {
    private DwarfVfx() {}
    private static final Look SLATE = Look.block("polished_deepslate"), COPPER = Look.block("waxed_cut_copper"), BOSS = Look.block("waxed_chiseled_copper"), TUFF = Look.block("tuff"),
            IRON = Look.block("iron_block"), WOOD = Look.block("stripped_spruce_log");
    private static final Look[] EARTH = {Look.block("coarse_dirt"), Look.block("rooted_dirt"), Look.block("dirt"), Look.block("packed_mud")};

    /** Four slabs out of the mountain. Directions are those of the world, so they do not swing with the bearer's head. */
    static final class Slabs extends TrackedEffect {
        private double blow = Double.NaN;
        private int struck = -1, at = -100;
        Slabs(Anchor anchor, int ticks) { super(anchor, ticks, 10); }
        /** Something hit from this angle: the slab that faces it takes the blow. */
        void strike(double angle) { blow = angle; }
        @Override public int sampleBudget() { return 90; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double turn = age * .03;
            if (!Double.isNaN(blow)) { struck = Math.floorMod((int) Math.round((blow - turn) / (Math.PI / 2)), 4); at = age; blow = Double.NaN; }
            for (int i = 0; i < 4; i++) {
                double rise = pop(span(age, i * 2, i * 2 + 7)), a = turn + i * Math.PI / 2, hit = i == struck ? Math.max(0, 1 - (age - at) / 9.0) : 0;
                double up = -1.4 + 2.06 * rise - 1.9 * in(closing);
                if (up < -1) continue;
                V middle = VfxMath.polar(1.34 - .22 * hit * Math.cos((age - at) * 1.3), a, up);
                Quat face = Quat.look(VfxMath.polar(1, a, 0)).mul(Quat.axis(LEFT, .16 * hit * Math.sin((age - at) * 1.6)));
                c.model(i * 4, SLATE, middle, new V(1.0, 1.2, .17), face);
                for (int edge = -1; edge <= 1; edge += 2) c.model(i * 4 + (edge < 0 ? 1 : 2), COPPER, middle.add(face.rotate(new V(0, edge * .56, 0))), new V(1.1, .12, .23), face);
                c.model(i * 4 + 3, hit > .55 ? GLOW : BOSS, middle.add(face.rotate(new V(0, 0, .04))), new V(.38, .38, .2), face.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
                if (age == i * 2 + 1) { for (int k = 0; k < 8; k++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "deepslate"), VfxMath.polar(1.2 + .3 * noise(c.seed(), k), a + .4 * jitter(c.seed(), k + 9), .15)); c.sound(Layer.IMPACT, "block.deepslate.break", .9f, .6f + .08f * i); }
                if (hit == 1) { for (int k = 0; k < 10; k++) c.point(Layer.IMPACT, Paint.spark(VfxMath.polar(1, a, .2).add(scatter(c.seed() + age, k).mul(.8))), middle.add(VfxMath.polar(.2, a, 0))); c.sound(Layer.IMPACT, "block.anvil.place", .45f, 1.35f); c.sound(Layer.BODY, "block.copper.hit", .9f, .7f); }
            }
            if (age == 8) c.sound(Layer.IMPACT, "block.anvil.land", .3f, .6f);
            if (closing > 0 && closing < .15) c.sound(Layer.BODY, "block.deepslate.place", .9f, .6f);
        }
    }

    /** Little stones pile up beside the feet of somebody who stands firm. A blow makes them rattle, a step makes them fall. */
    static final class Cairn extends TrackedEffect {
        static final int LASTS = 48;
        private int blows, struck = -100;
        Cairn(Anchor anchor) { super(anchor, LASTS, 8); }
        @Override public int sampleBudget() { return 30; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != blows) { blows = anchor.phase; struck = age; for (int i = 0; i < 5; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "tuff"), new V(.5 * jitter(c.seed() + age, i), .2, .5 * jitter(c.seed() - age, i))); }
            double rattle = Math.max(0, 1 - (age - struck) / 7.0) * Math.sin(age * 2.6) * .05;
            for (int pile = 0; pile < 3; pile++) for (int i = 0; i < 3; i++) {
                double a = .9 + pile * Math.PI * 2 / 3, size = new double[]{.25, .19, .12}[i], up = new double[]{.09, .25, .37}[i], grown = pop(span(age, i * 4 + pile, i * 4 + pile + 4));
                V at = VfxMath.polar(.55, a, up + .5 * (1 - grown)).add(new V(rattle * (i + 1) + .03 * jitter(c.seed(), pile * 3 + i), 0, rattle * i));
                if (closing > 0) at = at.add(VfxMath.polar(.35 * i * closing, a, -up * in(closing)));
                c.model(pile * 3 + i, i == 2 ? COPPER : i == 1 ? SLATE : TUFF, at, new V(size, size * .72, size * .9).mul(Math.min(1, grown) * (1 - in(closing))), Quat.axis(V.UP, noise(c.seed(), pile * 3 + i) * 3));
            }
            if (age == 4) c.sound(Layer.BODY, "block.deepslate.place", .4f, 1.2f);
        }
    }
    /** He goes down head first: a pick bites the ground, a hole tears open and the earth flies. */
    static final class Dive implements Effect {
        @Override public int duration() { return 20; }
        @Override public void frame(int age, Canvas c) {
            double open = out(span(age, 0, 4)), gone = 1 - in(span(age, 10, 20));
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4 + .2 * jitter(c.seed(), i); V foot = VfxMath.polar(.95, a, -.15);
                column(c, i, EARTH[i % 4], foot, VfxMath.polar(.9, a, 1), (.65 + .3 * noise(c.seed(), i + 9)) * open * gone, .38, i);
            }
            debris(c, 8, EARTH[0], 9, new V(0, .2, 0), .14, .4, age, .26);
            if (age == 0) { c.sound(Layer.IMPACT, "block.rooted_dirt.break", 1f, .6f); c.sound(Layer.IMPACT, "item.mace.smash_ground", .5f, .8f); c.sound(Layer.BODY, "block.gravel.break", 1f, .6f); }
            if (age < 4) for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "coarse_dirt"), VfxMath.polar(.8 * noise(c.seed() + age, i), i, .3));
        }
    }
    /** A mound that runs over the ground with the point of a pick in it, like a fin, and leaves a furrow that slowly closes. */
    static final class Mound extends TrackedEffect {
        private static final int TRAIL = 9;
        private final Deque<V> furrow = new ArrayDeque<>();
        Mound(Anchor anchor, int ticks) { super(anchor, ticks, 4); }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double up = pop(span(age, 3, 9)) * (1 - closing); V here = anchor.at();
            if (furrow.isEmpty() || furrow.getFirst().sub(here).length() > .7) furrow.addFirst(here);
            if (furrow.size() > TRAIL + 1) furrow.removeLast();
            Frame frame = Frame.facing(here, anchor.direction() == null ? V.FORWARD : anchor.direction(), 0); int slot = 10, n = 0;
            for (V place : furrow) {
                V at = frame.local(place); double left = (1 - n / (double) (TRAIL + 1)) * (1 - closing);
                if (n > 0 && left > .05) for (int s = -1; s <= 1; s += 2) c.model(slot + n * 2 + (s > 0 ? 1 : 0), EARTH[(n + (s > 0 ? 2 : 0)) % 4], at.add(side(s, .3, .02, 0)), new V(.32, .34, .5).mul(left), Quat.axis(new V(.4, 1, .2 * s), n * 1.7));
                n++;
            }
            if (up < .03) return;
            for (int i = 0; i < 7; i++) {
                double a = i * Math.PI * 2 / 6, heave = .05 * Math.sin(age * .9 + i * 2);
                V at = i == 6 ? new V(0, .2 * up + heave, 0) : VfxMath.polar(.44, a, .08 * up + heave);
                c.model(i, EARTH[i % 4], at, (i == 6 ? .62 : .46) * up, Quat.axis(scatter(c.seed(), i), 1 + i + .06 * Math.sin(age * .7)));
            }
            double cut = .1 * Math.sin(age * .8); V root = new V(cut, .32, .1);
            column(c, 7, WOOD, root.sub(new V(0, .2, .1)), new V(cut, 1, .15), .62 * up, .11, 0); column(c, 8, SLATE, root.add(new V(0, .38, -.34)), new V(cut, .3, .9), .52 * up, .17, 0); column(c, 9, COPPER, root.add(new V(0, .52, .13)), new V(cut, -.5, .9), .34 * up, .1, 0);
            // The ground heaves ahead of him: that much he sees himself.
            for (int i = 0; i < 3; i++) { double t = ((age + i * 4) % 12) / 12.0; c.model(30 + i, EARTH[i], new V(.55 * jitter(c.seed(), i + age / 12 * 3), .3 * swell(t) - .12, 1.7 + .45 * i - .8 * t), .3 * swell(t) + .02, Quat.axis(scatter(c.seed(), i + 30), t * 2)); }
            if (age % 2 == 0) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "coarse_dirt"), new V(.5 * jitter(c.seed() + age, i), .3, .3));
            if (age % 5 == 0) c.sound(Layer.BODY, "block.rooted_dirt.break", .7f, .5f + .1f * (age % 3)); if (age % 10 == 4) c.sound(Layer.BODY, "block.deepslate.hit", .6f, .8f);
        }
    }
    /** The ground gives way: slabs fold outward like a flower. The outer ring is the reach of it, and the middle stays free for the eyes of whoever jumps out. */
    static final class Burst implements Effect {
        private final double radius;
        Burst(double radius) { this.radius = radius; }
        @Override public int duration() { return 28; }
        @Override public void frame(int age, Canvas c) {
            double gone = in(span(age, 14, 28));
            for (int ring = 0; ring < 2; ring++) for (int i = 0; i < (ring == 0 ? 7 : 11); i++) {
                int slot = ring * 14 + i * (ring == 0 ? 2 : 1), count = ring == 0 ? 7 : 11; double a = (i + ring * .5) * Math.PI * 2 / count, tilt = ring == 0 ? .25 + .75 * out(span(age, 0, 8)) : .7;
                double long_ = (ring == 0 ? 1.7 : .75) * (.75 + .4 * noise(c.seed(), slot)) * pop(span(age, ring * 2, ring * 2 + 4)) * (1 - gone);
                if (long_ < .04) continue;
                V foot = VfxMath.polar(ring == 0 ? 1.25 : radius * .95, a, -.1), way = VfxMath.polar(tilt, a, 1).unit();
                column(c, slot, ring == 0 ? SLATE : EARTH[i % 4], foot, way, long_, ring == 0 ? .5 : .36, a); if (ring == 0) column(c, slot + 1, EARTH[i % 4], foot.add(way.mul(long_ * .62)), way, long_ * .5, .36, a + .7);
            }
            debris(c, 26, EARTH[1], 12, new V(0, .3, 0), .2, .5, age, .34); debris(c, 39, TUFF, 6, new V(0, .3, 0), .26, .42, age, .24);
            if (age != 0) return;
            for (int i = 0; i < 40; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "coarse_dirt" : "deepslate"), VfxMath.polar(radius * noise(c.seed(), i), i * 2.4, .2 + .8 * noise(c.seed(), i + 50)));
            wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 22, .3);
            c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1f, .7f); c.sound(Layer.IMPACT, "block.rooted_dirt.break", 1f, .5f); c.sound(Layer.BODY, "block.deepslate.break", 1f, .6f);
        }
    }
    /**
     * An anvil and a hammer that keeps time. Three things tell when it comes down: it hangs still before it falls, four embers close in on the
     * iron, and three rising bells count to the blow. It looks at the smith, so +x is his right hand.
     */
    static final class Anvil extends TrackedEffect {
        static final int TAIL = 9, LAST = DwarfSkills.FIRST + (DwarfSkills.BLOWS - 1) * DwarfSkills.BEAT;
        private static final double SIZE = .72, TOP = SIZE + .02, ARM = 1.3;
        private double good; private int missed, sparks = -100, dull = -100;
        Anvil(Anchor anchor) { super(anchor, LAST + DwarfSkills.LATE + 3 + TAIL, TAIL); }
        /** Ticks until the next blow, negative after the last one. */
        private static int until(int age) { for (int i = 0; i < DwarfSkills.BLOWS; i++) if (DwarfSkills.FIRST + i * DwarfSkills.BEAT >= age) return DwarfSkills.FIRST + i * DwarfSkills.BEAT - age; return LAST - age; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double up = pop(span(age, 0, 6)) * (1 - in(closing)), sink = -1.1 * (1 - Math.min(1, up)); int until = until(age), since = until < 0 ? -until : DwarfSkills.BEAT - until;
            c.model(0, Look.block("anvil[facing=east]"), new V(0, SIZE / 2 + sink, 0), SIZE, Quat.IDENTITY);
            if (anchor.value > good) { good = anchor.value; sparks = age; }
            if (anchor.phase > missed) { missed = anchor.phase; dull = age; c.sound(Layer.IMPACT, "block.heavy_core.break", .8f, .7f); for (int i = 0; i < 6; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.SMOKE), new V(.3 * jitter(c.seed(), i), TOP + .1, .2 * jitter(c.seed(), i + 9))); }
            // The iron glows more with every good blow. In the end it goes to the hand of the smith.
            V iron = new V(0, TOP + .06 + sink, 0); if (good > 0 && closing > 0) iron = new V(0, TOP + .06, 0).lerp(new V(.5, .7, 1.3), smooth(closing));
            double flat = age - sparks < 6 ? .04 * (6 - age + sparks) / 6 : 0;
            c.model(1, good == 0 ? IRON : good == 1 ? COPPER : good == 2 ? MAGMA : GLOW, iron, new V(.5 + flat * 4, .11 - flat, .17 + flat).mul(Math.max(.02, good > 0 ? 1 - .6 * closing : up)), Quat.axis(V.UP, .15));
            // The hammer swings about a point at the smith's right.
            double raised = until < 0 ? .75 * smooth(span(since, 2, 10)) : age < DwarfSkills.FIRST ? pop(span(age, 4, 13)) : smooth(span(since, 3, 13)); if (until >= 0 && until < 11) raised += .1 * swell(span(until, 5, 11)); if (until >= 0 && until < 5) raised *= 1 - in(1 - until / 5.0);
            double turn = .95 * raised + (age - dull < 8 ? .12 * Math.sin((age - dull) * 1.8) : 0), size = Math.min(1, up) * (closing > 0 ? 1 - out(closing) : 1);
            V pivot = new V(ARM, TOP + .25, 0), arm = new V(-Math.cos(turn), Math.sin(turn), 0), head = pivot.add(arm.mul(ARM)); Quat q = Quat.axis(V.FORWARD, -turn);
            if (size > .03) {
                column(c, 2, WOOD, pivot, arm, ARM * size, .1, 0); c.model(3, SLATE, head, new V(.29, .42, .29).mul(size), q); c.model(4, COPPER, head.add(q.rotate(new V(0, .17, 0))), new V(.34, .09, .34).mul(size), q); c.model(5, COPPER, head.add(q.rotate(new V(0, -.17, 0))), new V(.34, .09, .34).mul(size), q);
            }
            if (until >= 0 && until <= 14 && age > 4) for (int i = 0; i < 4; i++) c.model(6 + i, GLOW, VfxMath.polar(.42 + .55 * until / 14.0, Math.PI / 4 + i * Math.PI / 2, TOP + .05), .07 + .05 * (1 - until / 14.0), Quat.axis(V.UP, age * .3));
            if (age - sparks < 9) for (int i = 0; i < 8; i++) { double t = (age - sparks) / 9.0; V way = scatter(c.seed() + (int) good, i); c.model(10 + i, i % 2 == 0 ? GLOW : MAGMA, new V(way.x() * 1.1 * out(t), TOP + .15 + Math.abs(way.y()) * .9 * t - .9 * t * t, way.z() * .7 * out(t)), .13 * (1 - t), Quat.axis(way, t * 9)); }
            if (age == 1) { c.sound(Layer.BODY, "block.anvil.place", .5f, .7f); c.sound(Layer.BODY, "block.deepslate.break", .8f, .7f); }
            if (until == 12 || until == 8 || until == 4) c.sound(Layer.WARNING, "block.note_block.bell", .6f, until == 12 ? .63f : until == 8 ? .79f : 1f);
            if (until == 0) { c.sound(Layer.IMPACT, "block.anvil.land", .45f, 1.3f); c.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), new V(0, TOP + .15, 0)); }
            if (age == sparks) { c.sound(Layer.IMPACT, "block.anvil.use", .8f, .9f + .15f * (float) good); c.sound(Layer.BODY, "item.firecharge.use", .4f, 1.2f); burst(c, Layer.IMPACT, ParticleKind.LAVA, new V(0, TOP + .2, 0), 4, 0); for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed(), i).add(new V(0, .6, 0))), new V(0, TOP + .15, 0)); }
        }
    }
    /** The hot weapon at the right hip, one ember for each good blow. */
    static final class Glow extends TrackedEffect {
        private final int good;
        Glow(Anchor anchor, int good, int ticks) { super(anchor, ticks, 6); this.good = good; }
        @Override public int sampleBudget() { return 20; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < good; i++) {
                double size = pop(span(age, i * 3, i * 3 + 5)) * (1 - closing) * (1 + .12 * Math.sin(age * .5 + i * 2)); V at = new V(-.6 - .05 * i, .45 + .13 * i, .3 + .24 * i);
                if (size < .03) continue;
                c.model(i * 2, MAGMA, at, new V(.13, .13, .22).mul(size), Quat.axis(LEFT, -.5)); c.model(i * 2 + 1, GLOW, at.add(new V(0, .02, .02)), new V(.09, .15, .13).mul(size), Quat.axis(LEFT, -.5));
                if ((age + i * 3) % 9 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SMALL_FLAME, V.UP, .01), at);
            }
        }
    }
    /** The hot edge leaves its mark. */
    static final class Scorch implements Effect {
        private final int good;
        Scorch(int good) { this.good = good; }
        @Override public int duration() { return 14; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < good; i++) c.model(i, age < 6 ? GLOW : MAGMA, new V(.26 * (i - (good - 1) / 2.0), .1 * (i - 1), -.36), new V(.09, .6 * out(span(age, 0, 3)), .06).mul(1 - in(span(age, 6, 14)) * .98), Quat.axis(V.FORWARD, .6));
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.SMALL_FLAME, new V(0, 0, -.35), 2 + good * 2, .07); c.sound(Layer.IMPACT, "block.fire.extinguish", .3f, 1.5f); }
        }
    }

    // ---- demonstrations

    static Timeline scene(String skill) {
        Anchor hero = new Anchor(V.ZERO);
        return switch (skill) {
            case "dwarf_bulwark" -> {
                Slabs slabs = new Slabs(hero, 96);
                yield Timeline.of(100).each(age -> { if (age == 34) slabs.strike(0); if (age == 56) slabs.strike(2.2); }).add(0, new Statue(hero, 100)).add(0, slabs);
            }
            case "dwarf_tunnel" -> {
                Anchor low = new Anchor(new V(0, 0, -4)); low.turn(V.FORWARD);
                yield Timeline.of(100).each(age -> low.move(new V(1.6 * Math.sin(span(age, 8, 56) * Math.PI * 2), 0, -4 + 7 * span(age, 8, 56)))
                                .turn(new V(1.6 * Math.PI * 2 / 7 * Math.cos(span(age, 8, 56) * Math.PI * 2), 0, 1)))
                        .add(0, new Statue(new Anchor(V.ZERO), 6), new V(0, 0, -4)).add(0, new Dummy(58), new V(0, 0, 3.4)).add(3, new Dive(), new V(0, 0, -4)).add(3, new Mound(low, 55), new V(0, 0, -4))
                        .add(58, new Burst(2.5), new V(0, 0, 3)).add(58, new Statue(new Anchor(V.ZERO), 42), new V(0, 0, 3)).add(58, new Tossed(), new V(0, 0, 3.4));
            }
            case "dwarf_forge" -> {
                Anchor anvil = new Anchor(new V(0, 0, 1.8)), hot = new Anchor(V.ZERO);
                yield Timeline.of(Anvil.LAST + 60).each(age -> { if (age == DwarfSkills.FIRST || age == Anvil.LAST) anvil.value++; if (age == DwarfSkills.FIRST + DwarfSkills.BEAT - 9) anvil.phase++; if (age == Anvil.LAST + DwarfSkills.LATE) anvil.end(); })
                        .add(0, new Statue(hero, Anvil.LAST + 60)).add(0, new Anvil(anvil), new V(0, 0, 1.8), new V(0, 0, -1)).add(Anvil.LAST + 14, new Glow(hot, 2, 46)).add(Anvil.LAST + 16, new Dummy(44), new V(0, 0, 1.8)).add(Anvil.LAST + 28, new Scorch(2), new V(0, 1.1, 1.8));
            }
            default -> null;
        };
    }
    /** The straw enemy goes up with the ground and comes down again. */
    private static final class Tossed implements Effect {
        private final Dummy straw = new Dummy(42);
        @Override public int duration() { return 42; }
        @Override public void frame(int age, Canvas c) { double t = span(age, 0, 22); straw.frame(age, c.child(0, new V(0, 9 * t * (1 - t), .6 * t), new V(Math.sin(t * Math.PI * 2), 0, Math.cos(t * Math.PI * 2)))); }
    }
}
