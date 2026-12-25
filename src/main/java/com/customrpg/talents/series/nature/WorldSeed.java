package com.customrpg.talents.series.nature;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.nature.NatureVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * The ultimate. One seed digs into one enemy and a tree grows out of its back: a sprout, a sapling, branches, a green
 * crown, blossom. Every stage has another outline and one more glowing root, so it can be read from afar.
 */
final class WorldSeed {
    private WorldSeed() {}
    static final int STAGES = 5;
    private static final Look BARK = Look.block("stripped_oak_log[axis=y]"), DARK = Look.block("oak_log[axis=y]"), GLOW = Look.block("pearlescent_froglight"), SKIN = Look.block("red_concrete");
    private static final Look[] GREEN = {Look.block("azalea_leaves"), Look.block("flowering_azalea_leaves"), Look.block("moss_block")},
            PINK = {Look.block("cherry_leaves"), Look.block("pink_concrete_powder"), Look.block("cherry_leaves")};
    private static final int ROSE = 0xFF8FC0;

    /** One tree on one host, as the series tells it to the picture. Forward of its anchor is the side the tree leans to. */
    static final class Growth {
        final Anchor anchor; final double width, height, size, stout;
        /** Stout is the size of what is thick: trunks of large trees stay slim. Since counts the ticks of the stage, sap is how much the tree drinks right now, from 0 to 1. */
        int stage, since; double sap, lift;
        /** Only the first tree of a host stands on its back. The others are smaller and lean to its sides. */
        Growth(Anchor anchor, double width, double height, int stage, boolean first) {
            this.anchor = anchor; this.width = width; this.height = height; this.stage = stage;
            size = Math.clamp((width * 1.1 + height * .55) / 1.65, .8, 2.6) * (first ? 1 : .72); stout = Math.pow(size, .65);
        }
        void rise(int next) { stage = next; since = 0; }
    }

    /** The tree. Its closing is the harvest and the leap alike: everything is drawn back into the seed. */
    static final class Tree extends TrackedEffect {
        static final int TAIL = 8;
        private static final double[] TOP = {-.4, .3, .62, .95, 1.3, 1.42}, OUT = {.05, .3, .42, .6, .82, .86}, THICK = {.04, .1, .15, .21, .27, .3};
        private final Growth g;
        Tree(Growth growth, int duration) { super(growth.anchor, duration + TAIL, TAIL); g = growth; }
        @Override public int modelBudget() { return 48; }
        private double at(double[] table, double grow) { return table[g.stage - 1] + (table[g.stage] - table[g.stage - 1]) * grow; }

        @Override protected void draw(int age, double closing, Canvas c) {
            int s = g.stage;
            double S = g.size, shut = in(closing), here = pop(span(age, 0, 8)) * (1 - shut), grow = pop(span(g.since, 0, 12));
            if (here < .02) return;
            double half = g.width / 2, sway = .06 * Math.sin(age * .09);
            V root = new V(0, g.height * .62, half * .75), top = root.lerp(new V(sway * S, g.height + at(TOP, grow) * S, half + at(OUT, grow) * S), here);
            V knee = root.lerp(top, .42).add(new V(0, -.08 * S, .24 * S * here));
            double thick = at(THICK, grow) * g.stout * (.4 + .6 * here);
            c.beam(0, DARK, root, knee.add(knee.sub(root).unit().mul(thick * .3)), thick * 1.15);
            c.beam(1, BARK, knee, top, thick * .85);
            c.model(2, MOSS, root, new V(.42 + .05 * s, .34, .3).mul(S * here), Quat.axis(V.FORWARD, .4));
            leaves(c, s, grow, age, knee, top, S * here, s > 3 ? 1 - span(g.since, 0, 6) : 1);
            if (s >= 3) branches(c, s, grow, top, S * here);
            if (s >= 4) crown(c, s, age, top, S * here, shut);
            coils(c, age, half, here, closing);
            roots(c, age, half, S, here, grow);
            if (g.sap > .12 && closing == 0) {
                double u = age % 12 / 12.0;
                c.model(47, POLLEN, u < .4 ? root.lerp(knee, u / .4) : knee.lerp(top, (u - .4) / .6), new V(1, .6, 1).mul(thick * 1.05 + .1 * g.sap * g.stout), Quat.axis(V.UP, age * .3));
                if (age % 3 == 0) c.point(Layer.BODY, Paint.dust(s == 5 ? ROSE : FRESH, .9f), new V(half * jitter(c.seed() + age, 1), g.height * (.2 + .5 * noise(c.seed() + age, 2)), half * .8));
            }
            if (s == 5 && closing == 0 && age % 3 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.CHERRY), top.add(scatter(c.seed() + age, 3).scale(new V(1.1, .2, 1.1)).mul(S)));
            moments(c, s, age, closing, root, top, S);
        }
        /** 6 slots. What a young tree has instead of a crown: two large seed leaves, then four more below them. */
        private void leaves(Canvas c, int s, double grow, int age, V knee, V top, double S, double left) {
            if (left <= 0) return;
            for (int i = 0; i < 2; i++) petal(c, 3 + i, i == 0 ? LEAF : FROG, top, Math.PI / 2 + i * Math.PI, 1.05 + .1 * Math.sin(age * .12 + i), (s == 1 ? .72 * grow : .62) * S * left);
            if (s >= 2) for (int i = 0; i < 4; i++) petal(c, 5 + i, i % 2 == 0 ? DEEP : LEAF, knee.lerp(top, .3 + .18 * i), .7 + i * 1.9, 1.15, .58 * S * left * (s == 2 ? pop(span(g.since, 3 + i, 11 + i)) : 1));
        }
        /** 8 slots. Four branches that fork wide. They carry tufts of leaves until the crown closes over them. */
        private void branches(Canvas c, int s, double grow, V top, double S) {
            double far = (s == 3 ? .75 * grow : .7) * S;
            for (int i = 0; i < 4; i++) {
                double a = Math.PI / 4 + i * Math.PI / 2;
                V from = top.add(new V(0, -.25 * S, 0)), to = from.add(VfxMath.polar(far, a, .5 * far));
                c.beam(9 + i, BARK, from, to, .1 * S);
                double tuft = s == 3 ? pop(span(g.since, 5 + i, 13 + i)) : 1 - span(g.since, 0, 6);
                if (tuft > .02) c.model(13 + i, GREEN[i % 2], to, new V(.5, .38, .5).mul(S * tuft), Quat.axis(V.UP, i * .7));
            }
        }
        /** 12 slots. A flat green crown well above the head. At full growth it turns pink and hangs out its lamps. */
        private void crown(Canvas c, int s, int age, V top, double S, double shut) {
            for (int i = 0; i < 7; i++) {
                boolean ring = i > 0;
                double a = i * Math.PI / 3, grow = s == 4 ? pop(span(g.since, i * .8, 9 + i * .8)) : 1, bloom = s == 5 ? .2 * swell(span(g.since, i, 8 + i)) + .08 : 0;
                V at = top.add(VfxMath.polar(ring ? .72 * S * (1 - .8 * shut) : 0, a, (ring ? .22 : .5) * S + .03 * Math.sin(age * .08 + i)));
                double size = (ring ? .72 + .12 * noise(c.seed(), i) : .95) * S * (grow + bloom);
                if (size > .03) c.model(20 + i, s == 5 && g.since > i ? PINK[i % 3] : GREEN[i % 2], at, new V(size, size * .66, size), Quat.axis(V.UP, i * 1.3).mul(Quat.axis(new V(1, 0, .5), .25 * jitter(c.seed(), i + 9))));
            }
            if (s == 5) for (int i = 0; i < 4; i++) {
                double size = .2 * S * pop(span(g.since, 6 + i * 2, 14 + i * 2));
                if (size > .02) c.model(27 + i, GLOW, top.add(VfxMath.polar(.78 * S, .5 + i * Math.PI / 2, (-.28 + .05 * Math.sin(age * .11 + i * 2)) * S)), new V(size, size * 1.25, size), Quat.axis(V.UP, age * .04 + i));
            }
        }
        /** 6 slots. Two roots wind from the wound around the body and down into the ground. They never climb to the face. */
        private void coils(Canvas c, int age, double half, double here, double closing) {
            double r = half * 1.25 + .06;
            for (int k = 0; k < 2; k++) {
                double run = out(span(age, k * 3, 9 + k * 3)) * (1 - in(closing)), way = k == 0 ? 1 : -1;
                V previous = null;
                for (int i = 0; i <= 3 && run > .03; i++) {
                    double u = i / 3.0 * run;
                    V at = VfxMath.polar(r + .03 * k, way * (.25 + u * 4.1), g.height * (.6 - .56 * u));
                    if (previous != null) c.beam(31 + k * 3 + i - 1, k == 0 ? DARK : DEEP, previous, at, (.13 - .03 * u) * Math.sqrt(g.size) * (.4 + .6 * here));
                    previous = at;
                }
            }
        }
        /** 10 slots. One root for every stage, each with a bud of light at its end. Off the ground they hang down. */
        private void roots(Canvas c, int age, double half, double S, double here, double grow) {
            for (int i = 0; i < g.stage; i++) {
                double a = Math.PI + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * Math.PI * .4, own = (i == g.stage - 1 ? grow : 1) * here, far = half + .2 + .62 * S;
                V from = VfxMath.polar(half * .7, a, .12), ground = VfxMath.polar(far, a, .07), hang = VfxMath.polar(half + .15, a, -.65 * S + .08 * Math.sin(age * .15 + i));
                V tip = from.lerp(ground.lerp(hang, g.lift), own);
                c.beam(37 + i, i % 2 == 0 ? DARK : BARK, from, tip, .12 * Math.sqrt(S));
                double glow = (.17 + .03 * Math.sin(age * .2 - i)) * Math.sqrt(S) * own;
                if (glow > .02) c.model(42 + i, g.stage == STAGES ? GLOW : POLLEN, tip.add(new V(0, glow * .4, 0)), glow, Quat.axis(V.UP, a + .78));
            }
        }
        private void moments(Canvas c, int s, int age, double closing, V root, V top, double S) {
            if (age == 0) {
                for (int i = 0; i < 14; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "rooted_dirt" : "oak_log"), root.add(scatter(c.seed(), i).mul(.35)));
                circle(c, Layer.OUTLINE, Paint.dust(FRESH, 1.2f), new V(0, .1, 0), V.UP, g.width / 2 + .8 * S, 18, 0);
                c.sound(Layer.IMPACT, "block.mangrove_roots.break", 1f, .6f); c.sound(Layer.IMPACT, "block.creaking_heart.spawn", .8f, .8f); c.sound(Layer.BODY, "block.rooted_dirt.place", 1f, .6f);
            } else if (g.since == 0 && closing == 0) {
                for (int i = 0; i < 12; i++) c.point(Layer.OUTLINE, s == 5 ? Paint.of(ParticleKind.CHERRY) : Paint.dust(FRESH, 1.2f), top.add(scatter(c.seed() + s, i).mul((.4 + .1 * s) * S)));
                // The same chime climbs with the stages, so the ear can count too.
                c.sound(Layer.IMPACT, "block.amethyst_block.chime", 1f, .6f + .2f * s); c.sound(Layer.BODY, s < 4 ? "block.azalea.place" : "block.azalea_leaves.place", 1f, .6f + .08f * s);
                if (s == 5) { c.sound(Layer.IMPACT, "block.spore_blossom.place", 1f, .6f); c.sound(Layer.IMPACT, "block.composter.ready", .8f, .8f); }
            }
        }
    }

    /** The seed on its way: from the hand to a host, from a dead host to the next, or lying on the ground, which is phase 1. */
    static final class Pip extends TrackedEffect {
        private final int stage;
        Pip(Anchor anchor, int stage, int duration) { super(anchor, duration, 5); this.stage = stage; }
        @Override protected void draw(int age, double closing, Canvas c) {
            boolean down = anchor.phase == 1;
            double size = (.3 + .05 * stage) * (down ? 1.3 : .45 + .55 * span(age, 2, 9)) * pop(span(age, 0, 5)) * (1 - closing), spin = down ? .4 : age * .9;
            if (size < .02) return;
            V at = new V(0, down ? .22 + .04 * Math.sin(age * .3) : 0, 0);
            c.model(0, DARK, at, new V(size * .8, size * 1.15, size * .8), Quat.axis(V.UP, spin));
            c.model(1, stage == STAGES ? GLOW : POLLEN, at.add(new V(0, size * .35, 0)), new V(size * .6, size * 1.1, size * .6), Quat.axis(V.UP, spin + .78));
            // As many leaves as stages: it lands as the tree it was.
            for (int i = 0; i < stage + 1; i++) petal(c, 2 + i, i % 2 == 0 ? LEAF : stage == STAGES ? BLOOM[3] : DEEP, at.add(new V(0, size * .3, 0)), spin + i * Math.PI * 2 / (stage + 1), down ? 1.2 : .9, size * 1.9);
            if (closing > 0) return;
            if (down) { if (age % 10 == 0) circle(c, Layer.OUTLINE, Paint.dust(FRESH, 1f), at, V.UP, 1.1, 14, age); }
            else for (int i = 0; i < 3; i++) c.point(Layer.BODY, i == 0 ? Paint.of(ParticleKind.CHERRY) : Paint.dust(FRESH, 1f), at.add(scatter(c.seed() + age, i).mul(.2)));
            if (age == 0) { c.sound(Layer.BODY, "block.azalea.break", .8f, 1.3f); c.sound(Layer.BODY, "entity.breeze.whirl", .4f, 1.7f); }
        }
    }

    /**
     * The harvest. For a moment everything runs back into the seed, then roots stab the host from all sides and a fan of
     * giant petals opens behind it. How many and how large tells how long somebody has waited.
     */
    static final class Harvest extends TrackedEffect {
        static final int GATHER = 8, RAIN = GATHER + 7, END = 46;
        private final Growth g; private final double reach; private final V[] friends;
        /** The friends' places are relative to the host, in the space of the effect. */
        Harvest(Anchor anchor, Growth growth, double reach, V... friends) { super(anchor, END, 1); g = growth; this.reach = reach; this.friends = friends; }
        @Override protected void draw(int age, double closing, Canvas c) {
            int s = g.stage, t = age - GATHER;
            double S = g.size, power = (s - 1) / 4.0, half = g.width / 2;
            V heart = new V(0, g.height * .6, half + .1);
            if (t < 0) {
                gather(c, Layer.WARNING, s == 5 ? ROSE : FRESH, heart, 1.4 * S, 12, age, GATHER);
                c.model(0, POLLEN, heart, (.2 + .3 * in(span(age, 0, GATHER))) * g.stout, Quat.axis(new V(1, 1, 0), age * .5));
                if (age == 0) { c.sound(Layer.WARNING, "block.creaking_heart.hurt", 1f, .6f); c.sound(Layer.WARNING, "entity.warden.heartbeat", .8f, 1.2f); }
                return;
            }
            double wilt = in(span(t, 14, END - GATHER - 2));
            fan(c, t, s, S, power, wilt, heart);
            spears(c, t, s, S, half);
            petals(c, t, s, S, heart);
            double core = (.4 + .4 * power) * g.stout * pop(span(t, -1, 3)) * (1 - in(span(t, 4, 14)));
            if (core > .03) c.model(0, s == 5 ? GLOW : POLLEN, heart, core, Quat.axis(new V(1, 1, 0), t * .2));
            if (t == 0) {
                if (s >= 4) c.shake(12);
                burst(c, Layer.IMPACT, ParticleKind.CHERRY, heart, 12 + 6 * s, .25);
                wave(c, Layer.IMPACT, ParticleKind.POOF, new V(0, .2, 0), 8 + 2 * s, .2);
                for (int i = 0; i < 6 * s; i++) c.point(Layer.BODY, Paint.trail(i % 2 == 0 ? ROSE : FRESH, scatter(c.seed(), i).mul(1.2 * S + power * 1.5), 10), heart);
                c.sound(Layer.IMPACT, "block.flowering_azalea.break", 1f, .5f); c.sound(Layer.IMPACT, "block.mangrove_roots.break", 1f, .5f);
                c.sound(Layer.IMPACT, "entity.generic.explode", (float) (.3 + .4 * power), 1.1f - .1f * s); c.sound(Layer.BODY, "block.amethyst_block.resonate", 1f, .6f + .1f * s);
            }
            if (t >= 1 && t <= RAIN - GATHER) circle(c, Layer.OUTLINE, Paint.dust(ROSE, 1.3f), new V(0, .15, 0), V.UP, reach * out(span(t, 0, RAIN - GATHER)), 32, t * .1);
            if (t == 1) for (V friend : friends) for (int i = 0; i < 6; i++) { V from = heart.add(scatter(c.seed() + i, 5).mul(.6)); c.point(Layer.BODY, Paint.trail(ROSE, friend.add(new V(0, 1, 0)).sub(from), 6), from); }
            if (t == RAIN - GATHER) for (V friend : friends) {
                c.point(Layer.IMPACT, Paint.of(ParticleKind.HEART), friend.add(new V(0, 2.1, 0)));
                c.soundAt(Layer.BODY, friend, "block.cherry_leaves.place", .8f, 1.4f);
            }
        }
        /** Up to 24 slots. A row of slim petals stands behind the host like the tail of a peacock, a paler one looks through its gaps. */
        private void fan(Canvas c, int t, int s, double S, double power, double wilt, V heart) {
            int front = 3 + s / 2 * 2;
            for (int i = 0; i < front * 2 - 1; i++) {
                boolean behind = i % 2 == 1;
                double side = i / (front - 1.0) - 1, late = Math.abs(side) * 2 + (behind ? 1.5 : 0), open = pop(span(t, -1 + late, 4 + late));
                double a = side * (1.8 * open + .5 * wilt), length = (1.5 + 1.5 * power) * (behind ? .82 : 1) * S * open * (1 - wilt);
                V way = new V(Math.sin(a), Math.cos(a), .15 + (behind ? .22 : 0) - .6 * wilt).unit(), base = heart.add(new V(0, -.5 * wilt, .05 + (behind ? .12 : .012 * (i % 4)))).add(way.mul(.12 * S));
                Look look = behind ? s == 5 ? POLLEN : s >= 3 ? LEAF : DEEP : i % 4 == 0 ? BLOOM[s == 5 ? 3 : s >= 3 ? 2 : 1] : PALE[s == 5 ? 3 : s >= 3 ? 2 : 1];
                blade(c, 60 + i * 2, look, base, way, new V(0, .1, -1), length, length * (behind ? .16 : .3 - .02 * front));
            }
        }
        /** Up to 10 slots. Bent roots break out around the host and run into it. */
        private void spears(Canvas c, int t, int s, double S, double half) {
            int n = 3 + s / 2; double sink = in(span(t, 8, 20));
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n + .4, up = out(span(t, -1, 2)) * (1 - sink);
                if (up < .04) continue;
                V foot = VfxMath.polar(half + .95 * S, a, -.1), bend = VfxMath.polar(half + .8 * S, a, g.height * .5 * up), tip = VfxMath.polar(half * .5, a + .25, g.height * .5 * up);
                c.beam(20 + i * 2, DARK, foot, bend.add(new V(0, .06, 0)), .2 * g.stout);
                c.beam(21 + i * 2, BARK, bend, bend.lerp(tip, up), .12 * g.stout);
            }
        }
        /** Up to 8 slots. Loose petals sail as far as the harvest heals. */
        private void petals(Canvas c, int t, int s, double S, V heart) {
            double u = span(t, 0, END - GATHER - 2);
            for (int i = 0; i < 3 + s; i++) {
                double a = i * 2.4 + u, far = reach * (.45 + .5 * noise(c.seed(), i)) * out(u);
                V at = VfxMath.polar(far, a, Math.max(.1, heart.y() * (1 - u) + (1.6 + noise(c.seed(), i + 20)) * swell(Math.sqrt(u)) * (1 - .4 * u)));
                leaf(c, 40 + i, i % 3 == 0 ? PALE[3] : BLOOM[3], at, scatter(c.seed(), i), VfxMath.rotate(V.UP, new V(1, 0, 0), t * .35 + i), .45 * (1 - in(span(u, .6, 1))));
            }
        }
    }

    /** A fruit falls from a dying tree, bounces once and waits. Phase 1 means that somebody has eaten it. */
    static final class Fruit extends TrackedEffect {
        static final int FALL = 10;
        private final V from;
        /** Where it hung, relative to where it comes to lie. */
        Fruit(Anchor anchor, V from, int duration) { super(anchor, duration, 7); this.from = from; }
        @Override protected void draw(int age, double closing, Canvas c) {
            boolean eaten = anchor.phase == 1;
            double u = span(age, 0, FALL), size = .42 * out(span(age, 0, 4)) * (eaten ? 1 + .5 * closing : 1) * (1 - in(closing));
            V at = from.mul(1 - u).add(new V(0, .28 + 1.1 * u * (1 - u) * 2 + (from.y() * (u - u * u)) + .35 * swell(span(age, FALL, FALL + 7)) + .05 * Math.sin(age * .12) + (eaten ? 1.2 * closing : 0), 0));
            if (size < .02) return;
            Quat turn = Quat.axis(V.UP, age * .05);
            c.model(0, SKIN, at, new V(size, size * .7, size), turn);
            c.model(1, SKIN, at, new V(size * .8, size * .98, size * .8), turn.mul(Quat.axis(V.UP, Math.PI / 4)));
            c.model(2, DARK, at.add(new V(0, size * .6, 0)), new V(size * .16, size * .4, size * .16), Quat.axis(V.FORWARD, .2));
            petal(c, 3, LEAF, at.add(new V(0, size * .55, 0)), age * .05, 1.1, size * .9);
            petal(c, 4, DEEP, at.add(new V(0, size * .55, 0)), age * .05 + 2.6, 1.2, size * .7);
            if (age == FALL) c.sound(Layer.IMPACT, "block.spore_blossom.fall", .9f, .8f);
            if (age > FALL && age % 16 == 0 && closing == 0) circle(c, Layer.OUTLINE, Paint.dust(ROSE, .9f), new V(0, .1, 0), V.UP, .7, 10, age);
            if (eaten && closing < .2) { burst(c, Layer.IMPACT, ParticleKind.HEART, at, 4, .1); c.sound(Layer.IMPACT, "block.sweet_berry_bush.pick_berries", 1f, 1.2f); c.sound(Layer.BODY, "entity.generic.eat", .7f, 1.1f); }
        }
    }

    /** A straw man for the demonstration, looking along +z. */
    static final class Straw implements Effect {
        private static final Look HAY = Look.block("hay_block[axis=y]"), HEAD = Look.block("carved_pumpkin[facing=south]");
        private final int life;
        Straw(int life) { this.life = life; }
        @Override public int duration() { return life; }
        @Override public void frame(int age, Canvas c) {
            double here = envelope(age, 4, life, 8);
            c.model(0, DARK, new V(0, .35, 0), new V(.18, .7, .18).mul(here), Quat.IDENTITY);
            c.model(1, HAY, new V(0, 1.02, 0), new V(.56, .75, .36).mul(here), Quat.IDENTITY);
            c.model(2, DARK, new V(0, 1.2, 0), new V(1.25, .13, .13).mul(here), Quat.IDENTITY);
            c.model(3, HEAD, new V(0, 1.62, 0), .48 * here, Quat.IDENTITY);
        }
    }
}
