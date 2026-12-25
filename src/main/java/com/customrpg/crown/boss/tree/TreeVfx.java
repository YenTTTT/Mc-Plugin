package com.customrpg.crown.boss.tree;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.crown.boss.tree.TreeParts.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the rotten tree does to its floor. Everything is drawn around the middle of the arena, with the axes of the world. */
final class TreeVfx {
    private TreeVfx() {}
    private static final Look POD = Look.block("brown_mushroom_block"), THREAD = Look.block("white_wool"), WEB = Look.block("cobweb"), MOSS = Look.block("moss_block"), LEAF = Look.block("oak_leaves[persistent=true]"),
            MUD = Look.block("muddy_mangrove_roots[axis=y]"), STUMP = Look.block("stripped_oak_log[axis=y]"), LIT = Look.block("ochre_froglight[axis=y]");

    private static void dust(Canvas c, V at, int count, double speed) {
        for (int i = 0; i < count; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, Math.PI * 2 * i / count, .25), speed), at);
    }

    /** Roots creep in from everywhere and the trunk rises where they meet. The trunk itself is another effect. */
    record Arrival(double radius) implements Effect {
        static final int TRUNK = 26, TICKS = 72;
        @Override public int duration() { return TICKS; }
        @Override public int modelBudget() { return 64; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4 + .2, gone = in(span(age, 46 + i, 62 + i));
                V before = null;
                for (int j = 0; j <= 5; j++) {
                    double t = span(age, 2 + i + j * 4, 8 + i + j * 4);
                    V at = VfxMath.polar((radius - 2) * (1 - j / 5.6), a + jitter(i, j) * .28, .12 + noise(i, j + 9) * .25 - gone * 1.2);
                    if (before != null && t > 0) c.beam(i * 5 + j - 1, j % 2 == 0 ? ROOT : BARK2, before, before.lerp(at, out(t)), .2 + j * .07);
                    before = at;
                }
            }
            if (age == 2 || age == 14) c.sound(Layer.IMPACT, "block.mangrove_roots.break", 1, .5f);
            if (age == 6 || age == 22 || age == 38 || age == 54) c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1, .6f);
            if (age == TRUNK) { c.sound(Layer.IMPACT, "entity.creaking.spawn", 1, .5f); dust(c, new V(0, .1, 0), 24, .3); }
            if (age > TRUNK && age < 54) {
                debris(c, 40, MUD, 10, new V(0, .2, 0), .16, .34, (age - TRUNK) % 14, .34);
                if (age % 6 == 0) { c.sound(Layer.BODY, "block.muddy_mangrove_roots.break", 1, .5f); dust(c, VfxMath.polar(1.6, age, .1), 8, .12); }
            }
            if (age == 58) { c.sound(Layer.IMPACT, "entity.creaking.activate", 1, .5f); c.sound(Layer.IMPACT, "entity.ravager.roar", .5f, .5f); burst(c, Layer.IMPACT, ParticleKind.CRIMSON_SPORE, new V(0, 3.4, 0), 30, .5); }
        }
    }

    /** Which ring of the floor is struck when. The fight and the picture ask the same one. */
    record Years(double[] edges, int windup, int gap, boolean outward) {
        int count() { return edges.length - 1; }
        int ring(int turn) { return outward ? turn : count() - 1 - turn; }
        int strike(int turn) { return windup + turn * gap; }
        boolean covers(int turn, double distance) { int ring = ring(turn); return distance >= edges[ring] && distance <= edges[ring + 1]; }
    }
    /** One year ring of the floor after the other goes soft, glows and bursts into thorns. */
    record Rot(Years years, double radius) implements Effect {
        private static final int BOARDS = 12, THORNS = 11;
        @Override public int duration() { return years.strike(years.count() - 1) + 18; }
        @Override public int modelBudget() { return 64; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            for (int turn = 0; turn < years.count(); turn++) {
                int strike = years.strike(turn), t = age - strike, ring = years.ring(turn), lane = turn % 2;
                double inner = Math.max(.2, years.edges[ring]), outer = Math.min(radius, years.edges[ring + 1]);
                if (t >= -years.windup && t < 0) {
                    double q = span(age, strike - years.windup, strike - 1), far = inner + (outer - inner) * q;
                    band(c, lane * 24, argb(.16 + .34 * q + (t > -5 ? .2 : 0), RESIN), inner, outer, BOARDS, .05);
                    band(c, lane * 24 + BOARDS, argb(.35 + .45 * q, PALE), Math.max(inner, far - .3), far, BOARDS, .07);
                    if (t == -years.windup) c.sound(Layer.BODY, "block.creaking_heart.hurt", .9f, .5f + turn * .12f);
                    if (t == -8) c.sound(Layer.BODY, "entity.creaking.sway", .8f, .6f);
                } else if (t >= 0 && t < 18) {
                    double grow = out(span(t, -1, 3)) * (1 - in(span(t, 7, 18)));
                    for (int i = 0; i < THORNS; i++) {
                        double a = Math.PI * 2 * i / THORNS + jitter(turn, i) * .2, r = inner + .5 + (outer - inner - 1) * noise(turn + 5, i);
                        V lean = new V(jitter(turn, i + 20) * .5, 1, jitter(turn, i + 40) * .5);
                        column(c, 100 + turn * 30 + i, i % 2 == 0 ? THORN : ROOT, VfxMath.polar(r, a, -.1), lean, (1.7 + 1.3 * noise(turn, i + 60)) * grow, .62 * (1 - .4 * noise(turn, i + 80)), i);
                    }
                    if (t > 0) continue;
                    for (int i = 0; i < 18; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .16), VfxMath.polar((inner + outer) / 2, i * .35, .2));
                    V near = VfxMath.polar((inner + outer) / 2, 0, 0);
                    c.sound(Layer.IMPACT, "block.mangrove_roots.break", 1, .5f);
                    c.sound(Layer.IMPACT, "entity.creaking.attack", .9f, .6f);
                    c.soundAt(Layer.IMPACT, near, "block.muddy_mangrove_roots.break", 1, .6f);
                }
            }
        }
    }

    /** One root as long as the room rises out of the trunk, stands still for a moment and falls. Local +z is the lane. */
    record Lash(int windup, double length, double width) implements Effect {
        private static final int PARTS = 9;
        @Override public int duration() { return windup + 26; }
        @Override public double extent() { return 28; }
        @Override public void frame(int age, Canvas c) {
            double rise = smooth(span(age, 0, windup - 8)), fall = in(span(age, windup - 4, windup)), back = in(span(age, windup + 12, windup + 26));
            double lift = 1.35 * rise * (1 - fall) + (age < windup - 4 ? Math.sin(age * .6) * .03 : 0), long_ = length * (.12 + .46 * rise + .42 * fall) * (1 - back), bounce = age >= windup ? swell(span(age, windup, windup + 7)) * .35 : 0;
            V at = new V(0, 1.1 - .7 * fall, 1.1);
            for (int i = 0; i < PARTS; i++) {
                double step = long_ / PARTS, up = lift * (1.25 - .75 * i / PARTS) * (1 - .9 * Math.pow((double) i / PARTS, 2) * (1 - fall));
                V to = at.add(new V(Math.sin(i * .9 + age * .08) * .12 * (1 - fall), Math.sin(up) * step, Math.cos(up) * step));
                to = new V(to.x(), Math.max(.3 + bounce * Math.sin(i * .8), to.y()), to.z());
                double thick = width * (.5 - .34 * i / PARTS);
                c.beam(i, i % 2 == 0 ? BARK2 : BARK, at, to, thick + .12);
                if (i % 2 == 1) column(c, 12 + i, ROOT, at.lerp(to, .5), new V(i % 4 == 1 ? 1 : -1, .6, .3), (.75 - .05 * i) * Math.max(.1, rise) * (1 - back), .16, i);
                at = to;
            }
            if (age == 1) c.sound(Layer.BODY, "entity.creaking.twitch", 1, .5f);
            if (age == windup / 2) c.sound(Layer.BODY, "block.mangrove_roots.step", 1, .5f);
            if (age == windup - 4) c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .5f);
            if (age < windup) return;
            for (int i = 0; i < 8; i++) debris(c, 30 + i, MUD, 1, new V((i % 2 * 2 - 1) * width * .4, .1, 2 + i * (length - 2) / 8), .05, .32, age - windup, .3 * (1 - span(age, windup + 8, windup + 18)) + .01);
            if (age > windup) return;
            for (int i = 0; i < 20; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, new V(i % 2 * 2 - 1, .4, 0), .2), new V(0, .2, 1 + i * (length - 1) / 20));
            for (double far : new double[]{length * .25, length * .75}) {
                c.soundAt(Layer.IMPACT, new V(0, 0, far), "entity.zombie.break_wooden_door", .8f, .5f);
                c.soundAt(Layer.IMPACT, new V(0, 0, far), "block.muddy_mangrove_roots.break", 1, .5f);
            }
        }
    }

    /** Fingers of root come up around a circle and close over whoever is still in it. */
    record Grip(int windup, double radius, int hold) implements Effect {
        @Override public int duration() { return windup + hold + 8; }
        @Override public void frame(int age, Canvas c) {
            double peek = out(span(age, 2, windup - 4)) * .28, close = out(span(age, windup - 2, windup + 2)), gone = in(span(age, windup + hold, windup + hold + 8));
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3, r = radius * (.82 - .34 * close), tall = (.3 + peek + 1.2 * close) * (1 - gone);
                V foot = VfxMath.polar(r, a, -.1), knee = VfxMath.polar(r * 1.08, a + .15, tall * .62), tip = VfxMath.polar(r * (1 - .75 * close), a + .3, tall);
                c.beam(i * 2, BARK2, foot, knee, .24 * (1 - gone) + .01);
                c.beam(i * 2 + 1, ROOT, knee, tip, .17 * (1 - gone) + .01);
            }
            if (age == 2) c.sound(Layer.BODY, "block.hanging_roots.place", 1, .5f);
            if (age == windup) { c.sound(Layer.IMPACT, "block.mangrove_roots.place", 1, .5f); c.sound(Layer.IMPACT, "entity.creaking.attack", .7f, 1.1f); dust(c, new V(0, .1, 0), 10, .1); }
        }
    }
    /** The grip was struck and lets go. */
    record Freed() implements Effect {
        @Override public int duration() { return 14; }
        @Override public void frame(int age, Canvas c) {
            debris(c, 0, ROOT, 8, new V(0, .5, 0), .16, .26, age, .26 * (1 - span(age, 6, 14)) + .01);
            if (age == 0) { c.sound(Layer.IMPACT, "block.mangrove_roots.break", 1, 1.1f); burst(c, Layer.IMPACT, ParticleKind.GROWTH, new V(0, .8, 0), 10, .2); }
        }
    }

    /** Caps let go of the ceiling. Where they are tells the time. Places are local, each with its turn. */
    record Spores(List<V> places, int windup, int gap, double radius) implements Effect {
        @Override public int duration() { return windup + gap + 14; }
        @Override public int modelBudget() { return 64; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < places.size(); i++) {
                int strike = windup + i % 2 * gap, t = age - strike;
                V at = places.get(i);
                if (t < -windup || t >= 14) continue;
                if (t < 0) {
                    double q = span(t, -windup, 0), high = 11 * (1 - in(q)) + .5, big = out(span(t, -windup, -windup + 6));
                    for (int j = 0; j < 2; j++) c.model(i * 4 + j, Look.sheet(argb(.2 + .35 * q, RESIN)), at.add(new V(0, .05 + j * .01, 0)), new V(radius * 1.8, radius * 1.8, 1).mul(.5 + .5 * q), Quat.axis(V.UP, j * Math.PI / 4).mul(Quat.axis(X, -Math.PI / 2)));
                    Quat turn = Quat.axis(new V(1, 0, .4), Math.sin(age * .2 + i) * .25);
                    c.model(i * 4 + 2, POD, at.add(new V(0, high + .3, 0)), new V(1.1, .5, 1.1).mul(big), turn);
                    c.model(i * 4 + 3, CORE, at.add(new V(0, high, 0)), new V(.5, .6, .5).mul(big), turn);
                    if (age % 4 == i % 4) c.point(Layer.BODY, Paint.of(ParticleKind.CRIMSON_SPORE), at.add(new V(0, high + .7, 0)));
                } else {
                    double puff = out(span(t, -1, 6)) * (1 - in(span(t, 6, 14)));
                    for (int j = 0; j < 4; j++) if (puff > .03) {
                        V lump = VfxMath.polar(radius * .5 * out(span(t, -1, 8)), j * Math.PI / 2 + i, .35 + t * .03);
                        c.model(i * 4 + j, j % 2 == 0 ? FLESH : POD, at.add(lump), .72 * puff, Quat.axis(scatter(i, j), t * .12));
                    }
                    if (t > 0) continue;
                    for (int j = 0; j < 12; j++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.CRIMSON_SPORE, VfxMath.polar(1, j * .52, .4), .2), at.add(VfxMath.polar(radius * .6, j * .52, .3)));
                    c.soundAt(Layer.IMPACT, at, "block.fungus.break", 1, .6f);
                }
            }
            if (age == 0 || age == gap) c.sound(Layer.BODY, "entity.creaking.sway", 1, .7f);
            if (age == windup || age == windup + gap) c.sound(Layer.IMPACT, "entity.puffer_fish.blow_up", .8f, .5f);
        }
    }
    /** A bundle comes down on a thread and opens. */
    record Cocoon(int ticks) implements Effect {
        @Override public int duration() { return ticks + 12; }
        @Override public void frame(int age, Canvas c) {
            double high = 11 * (1 - out(span(age, 0, ticks))) + .7, gone = span(age, ticks, ticks + 10);
            if (gone >= 1) return;
            V at = new V(Math.sin(age * .15) * .12, high, 0);
            column(c, 0, THREAD, at, V.UP, 12.2 - high, .05 * (1 - gone) + .006, 0);
            if (age < ticks) {
                c.model(1, THREAD, at, new V(.75, 1.05, .75), Quat.axis(V.UP, age * .15));
                c.model(2, WEB, at, 1.25, Quat.axis(V.UP, age * .15 + .6));
                c.model(3, BLACK, at.add(new V(0, -.2, 0)), new V(.6, .5, .82), Quat.axis(V.UP, age * .15));
            } else debris(c, 4, THREAD, 6, new V(0, .8, 0), .14, .24, age - ticks, .22 * (1 - gone) + .01);
            if (age == 0) c.sound(Layer.BODY, "entity.spider.ambient", .8f, .6f);
            if (age == ticks) { c.sound(Layer.IMPACT, "block.cobweb.break", 1, .7f); c.sound(Layer.IMPACT, "entity.spider.hurt", .8f, .7f); }
        }
    }

    /** Twelve rings everybody knows and the one nobody should have counted. Only the green places stay healthy. */
    record Thirteen(int windup, double radius, List<V> safe, double room) implements Effect {
        static final int RINGS = 13;
        @Override public int duration() { return windup + 30; }
        @Override public int modelBudget() { return 64; }
        @Override public double extent() { return 28; }
        @Override public void frame(int age, Canvas c) {
            int t = age - windup, counted = Math.min(RINGS, (int) (span(age, 0, windup - 2) * RINGS) + 1), before = age == 0 ? 0 : Math.min(RINGS, (int) (span(age - 1, 0, windup - 2) * RINGS) + 1);
            double fade = 1 - span(t, 10, 30);
            // A wreath of thirteen lamps over the roots: the clock, seen from everywhere.
            for (int i = 0; i < RINGS; i++) {
                double a = -Math.PI * 2 * i / RINGS, lit = i < counted ? 1 : 0, big = (.24 + .2 * lit) * (t < 0 ? out(span(age, i / 2, i / 2 + 6)) : 1 - span(t, 0, 8));
                if (big > .03) c.model(i, lit > 0 ? i == RINGS - 1 ? FLESH : LIT : BLACK, VfxMath.polar(2.5, a, 5 + Math.sin(age * .1 + i) * .08), new V(big, big * 1.5, big), Quat.axis(V.UP, a));
            }
            // The sick floor: one ring runs outward with every count, and the colour rises behind it.
            double colour = t < 0 ? .08 + .3 * span(age, 0, windup) : .6 * (1 - span(t, 0, 14));
            for (int i = 0; i < 8; i++) if (colour > .02) sheet(c, 13 + i, argb(colour, i % 2 == 0 ? RESIN : 0xC05A2A), radius * .52, i * Math.PI / 4, .04 + i % 2 * .004, radius * .84, radius);
            if (t < 0) {
                double q = (span(age, 0, windup - 2) * RINGS) % 1, far = 2 + (radius - 2) * out(q);
                band(c, 21, argb(.75 * (1 - q), PALE), far - .5, far, 14, .08);
            }
            for (int i = 0; i < safe.size(); i++) {
                double grow = pop(span(age, i * 2, i * 2 + 10)) * (t < 14 ? 1 : 1 - span(t, 14, 26));
                if (grow < .03) continue;
                V at = safe.get(i);
                for (int j = 0; j < 2; j++) c.model(40 + i * 5 + j, MOSS, at.add(new V(0, .03 + j * .012, 0)), new V(room * 1.8 * grow, .09, room * 1.8 * grow), Quat.axis(V.UP, j * Math.PI / 4));
                c.model(42 + i * 5, LEAF, at.add(new V(room * .55, .3, 0)), .55 * grow, Quat.axis(V.UP, .5));
                c.model(43 + i * 5, LEAF, at.add(new V(-room * .5, .25, room * .35)), .42 * grow, Quat.axis(V.UP, 1.2));
                if (age % 3 == 0) c.point(Layer.OUTLINE, Paint.of(ParticleKind.GROWTH), at.add(VfxMath.polar(room * .9, age + i, .4 + noise(i, age))));
            }
            if (counted != before && t < 0) { c.sound(Layer.IMPACT, "block.note_block.bass", 1, .5f + counted * .07f); c.sound(Layer.BODY, "entity.warden.heartbeat", .9f, .6f + counted * .05f); }
            if (t < 0) return;
            double grow = out(span(t, -1, 4)) * (1 - in(span(t, 12, 30)));
            for (int i = 0; i < 13 && fade > 0; i++) {
                double a = i * 2.4, r = 3 + (radius - 4) * Math.sqrt((i + .5) / 13);
                V foot = VfxMath.polar(r, a, -.1);
                if (safe.stream().anyMatch(place -> place.sub(foot).length() < room + .8)) continue;
                column(c, 60 + i, i % 2 == 0 ? THORN : MUD, foot, new V(jitter(8, i) * .5, 1, jitter(9, i) * .5), (2.4 + 1.6 * noise(8, i)) * grow, .7, i);
            }
            if (t > 0) return;
            c.shake(16);
            for (int i = 0; i < 40; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .3), VfxMath.polar(radius * Math.sqrt(noise(3, i)), i * 2.4, .2));
            c.sound(Layer.IMPACT, "entity.generic.explode", .9f, .5f);
            c.sound(Layer.IMPACT, "entity.creaking.death", 1, .5f);
            c.sound(Layer.IMPACT, "block.mangrove_roots.break", 1, .5f);
        }
    }

    /** It shakes off bark and old years before it goes on. */
    record Shudder(int ticks) implements Effect {
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 3; i++) {
                int t = age - i * 9;
                if (t >= 0 && t < 18) debris(c, i * 8, i == 1 ? FLESH : BARK, 8, new V(0, 5 + i * 1.5, 0), .26, .16, t, .4 * (1 - span(t, 12, 18)) + .01);
            }
            if (age % 9 == 0 && age < 28) { c.sound(Layer.IMPACT, "entity.creaking.twitch", 1, .5f + age * .01f); dust(c, new V(0, .1, 0), 18, .28); }
            if (age == 4) c.sound(Layer.IMPACT, "entity.ravager.roar", .8f, .5f);
            if (age < 30) for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.of(ParticleKind.CRIMSON_SPORE), VfxMath.polar(3 + 5 * noise(i, age), age * .9 + i * 1.6, 9));
        }
    }
    /** A heart breaks. */
    record Burst(double angle) implements Effect {
        @Override public int duration() { return 20; }
        @Override public void frame(int age, Canvas c) {
            V at = VfxMath.polar(1.8, angle, HEART_HEIGHT);
            debris(c, 0, FLESH, 10, at, .2, .3, age, .34 * (1 - span(age, 8, 20)) + .01);
            if (age == 0) {
                burst(c, Layer.IMPACT, ParticleKind.WAX_ON, at, 24, .5);
                c.soundAt(Layer.IMPACT, at, "block.creaking_heart.break", 1, .6f);
                c.sound(Layer.IMPACT, "entity.creaking.deactivate", 1, .5f);
            }
        }
    }

    /** The hearts stop one after the other, the trunk dries and sinks, and on the stump one can finally count. */
    record Withering() implements Effect {
        static final int TICKS = 100;
        private static final double TOP = .95;
        @Override public int duration() { return TICKS; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            double sink = in(span(age, 24, 56)), leave = 1 - in(span(age, TICKS - 10, TICKS));
            if (sink < 1) {
                double shake = age > 18 ? jitter(2, age) * .04 : 0;
                trunk(c, 0, age < 8 ? BARK : DRY, age < 16 ? BARK2 : DRY, -11.5 * sink, 1 + shake);
                for (int i = 0; i < HEARTS; i++) if (age < 6 + i * 8) heart(c, 20 + i * 5, TreeParts.angle(i), 0, 1, heartbeat(age + i * 4));
            }
            // What is left: a clean cut with its rings.
            double cut = out(span(age, 40, 56)) * leave;
            if (cut > .03) {
                c.model(40, STUMP, new V(0, TOP / 2 * cut, 0), new V(2.3, TOP * cut, 2.3), Quat.IDENTITY);
                for (int i = 0; i < 4; i++) c.beam(41 + i, DRY, VfxMath.polar(.9, i * Math.PI / 2 + .6, .5 * cut), VfxMath.polar(2.1, i * Math.PI / 2 + .6, .05), .4 * cut);
            }
            // Thirteen lights, one for each year ring, then something green.
            double q = span(age, 58, 80);
            int ring = (int) (q * 13);
            if (q > 0 && q < 1) ring(c, 46, LIT, new V(0, TOP + .03, 0), V.UP, .08 + .085 * ring, 12, .05, 0);
            double green = pop(span(age, 80, 89)) * leave;
            if (green > .03) {
                column(c, 60, Look.block("oak_log[axis=y]"), new V(0, TOP, 0), V.UP, .55 * green, .09, 0);
                for (int i = 0; i < 3; i++) c.model(61 + i, LEAF, new V(0, TOP + .45 * green + i * .09, 0).add(VfxMath.polar(.16, i * 2.1, 0)), .3 * green, Quat.axis(V.UP, i));
            }
            if (age < 24 && age % 8 == 6) { c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1, .5f); c.soundAt(Layer.IMPACT, VfxMath.polar(1.6, TreeParts.angle(age / 8), HEART_HEIGHT), "block.creaking_heart.break", .8f, .7f); burst(c, Layer.IMPACT, ParticleKind.SMOKE, VfxMath.polar(1.6, TreeParts.angle(age / 8), HEART_HEIGHT), 10, .1); }
            if (age == 24) c.sound(Layer.IMPACT, "entity.creaking.death", 1, .5f);
            if (age > 24 && age < 56) {
                if (age % 5 == 0) { c.sound(Layer.BODY, "block.mangrove_roots.break", .9f, .5f); dust(c, new V(0, .1, 0), 14, .2); }
                for (int i = 0; i < 2; i++) c.point(Layer.BODY, Paint.of(ParticleKind.PALE_LEAF), VfxMath.polar(3 * noise(i, age), age, 6 + 2 * noise(i + 3, age)));
            }
            if (q > 0 && q < 1 && ring != (int) (span(age - 1, 58, 80) * 13)) c.sound(Layer.BODY, "block.note_block.harp", .6f, .6f + ring * .07f);
            if (age == 80) { c.sound(Layer.IMPACT, "block.azalea.place", 1, 1.2f); c.sound(Layer.IMPACT, "block.amethyst_block.chime", .8f, 1.2f); burst(c, Layer.IMPACT, ParticleKind.GROWTH, new V(0, 1.4, 0), 14, .2); }
        }
    }
}
