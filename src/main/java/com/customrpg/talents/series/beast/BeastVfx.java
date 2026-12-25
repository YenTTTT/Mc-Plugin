package com.customrpg.talents.series.beast;

import com.customrpg.talents.series.beast.Beasts.Pose;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;
import java.util.function.*;

import static com.customrpg.talents.series.beast.Beasts.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * The pack and its prey. Claws come in parallel, teeth close from two sides, and everybody leaves paw prints;
 * red is only ever blood.
 */
final class BeastVfx {
    private BeastVfx() {}
    static final Look RED = Look.block("redstone_block"), DIRT = Look.block("coarse_dirt"), LEAVES = Look.block("jungle_leaves"), MOSS = Look.block("azalea_leaves"),
            FERN = Look.block("fern"), BUSH = Look.block("bush"), NEST = Look.block("bee_nest[facing=north,honey_level=5]"), COMB = Look.block("honeycomb_block"), HONEY = Look.block("honey_block"),
            YELLOW = Look.block("yellow_wool"), BLACK = Look.block("black_wool"), WING = Look.block("white_stained_glass");
    static final int PALE = 0xD8EFC2, GOLD = 0xE9D58A, BLOOD = 0xB3181B, EARTH = 0x7A5C3C;

    // ---- the common language

    private static final double[][] TOES = {{-.37, .1, .42}, {-.135, .34, .12}, {.135, .34, -.12}, {.37, .1, -.42}};
    /**
     * 6 slots. A paw print in the plane of a turn whose +y points at the toes and whose +z leaves the print.
     * Looks and growth are asked for each part: 0 to 3 are the toes from left to right, 4 is the pad.
     */
    static void print(Canvas c, int slot, V at, Quat turn, double size, double thick, IntFunction<Look> look, IntToDoubleFunction grown) {
        for (int i = 0; i < 4; i++) {
            double g = grown.applyAsDouble(i) * size;
            if (g > .02) c.model(slot + i, look.apply(i), at.add(turn.rotate(new V(TOES[i][0], TOES[i][1], 0).mul(size))), new V(.19 * g, .29 * g, thick), turn.mul(Quat.axis(V.FORWARD, TOES[i][2])));
        }
        double g = grown.applyAsDouble(4) * size;
        if (g <= .02) return;
        c.model(slot + 4, look.apply(4), at.add(turn.rotate(new V(0, -.25, 0).mul(size))), new V(.56 * g, .3 * g, thick), turn);
        c.model(slot + 5, look.apply(4), at.add(turn.rotate(new V(0, -.12, 0).mul(size))), new V(.37 * g, .37 * g, thick * .96), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }
    /** 6 slots. The same print trodden into the ground, walking along an angle. */
    static void track(Canvas c, int slot, V at, double angle, double size, Look look, double grown) { print(c, slot, at, flat(angle), size, .05, i -> look, i -> grown); }

    private static final double[][] SMALL = {{-.3, .14, .3}, {0, .34, 0}, {.3, .14, -.3}};
    /** 4 slots. A print that is one of many in a row: three toes and a pad. */
    static void step(Canvas c, int slot, V at, double angle, double size, Look look, double grown) {
        double g = grown * size;
        if (g <= .02) return;
        Quat turn = flat(angle);
        for (int i = 0; i < 3; i++) c.model(slot + i, look, at.add(turn.rotate(new V(SMALL[i][0], SMALL[i][1], 0).mul(size))), new V(.22 * g, .3 * g, .05), turn.mul(Quat.axis(V.FORWARD, SMALL[i][2])));
        c.model(slot + 3, look, at.add(turn.rotate(new V(0, -.18, 0).mul(size))), new V(.52 * g, .36 * g, .05), turn);
    }

    /**
     * Count times segments slots. Parallel cuts through a point, seen from behind the attacker. They bow across their
     * direction, spread where they end and bend around a body. Only the part between two points of their length
     * exists; it is thin at both ends, and the outer cuts are shorter and later.
     */
    static void claws(Canvas c, int slot, IntFunction<Look> look, int count, int segments, V at, double tilt, double size, double width, double from, double to) {
        for (int k = 0; k < count; k++) {
            double row = k - (count - 1) / 2.0, late = .16 * k / count, a = Math.clamp(from * 1.16 - late, 0, 1), b = Math.clamp(to * 1.16 - late, 0, 1);
            if (b - a < .04) continue;
            V across = new V(-Math.sin(tilt), Math.cos(tilt), 0), last = cut(tilt, row, size, a);
            for (int i = 0; i < segments; i++) {
                V next = cut(tilt, row, size, a + (b - a) * (i + 1) / segments), way = next.sub(last);
                double wide = width * (1 - .14 * Math.abs(row)) * Math.pow(Math.sin(Math.PI * Math.pow((i + .5) / segments, 1.15)), segments > 3 ? .6 : .4);
                c.model(slot + k * segments + i, look.apply(i), at.add(last.lerp(next, .5)), new V(wide * .4, wide, way.length() * 1.16), Quat.look(way, across));
                last = next;
            }
        }
    }
    private static V cut(double tilt, double row, double size, double s) {
        double u = 2 * s - 1, along = (u * (1.02 - .12 * Math.abs(row)) + row * .1) * size, across = (row * .34 * (1 + .18 * u) + .24 * (1 - u * u)) * size;
        return new V(Math.cos(tilt) * along - Math.sin(tilt) * across, Math.sin(tilt) * along + Math.cos(tilt) * across, .34 * size * u * u);
    }

    /** 2 slots. A tooth or claw that narrows to a point. */
    static void fang(Canvas c, int slot, Look look, V root, V way, double length, double width) {
        column(c, slot, look, root, way, length * .62, width, Math.PI / 4);
        column(c, slot + 1, look, root, way, length, width * .5, 0);
    }
    static Paint dirt() { return Paint.textured(ParticleKind.BLOCK, "coarse_dirt"); }

    // ---- 獵物

    /**
     * The print over the prey turns to its hunter. Every bite colours a toe; the pad comes last. It floats above the name
     * of the enemy; for a hunter who stands close it comes down beside it, at eye level, so it never leaves the view.
     */
    static void prey(Canvas c, MarkField.Spot spot, int age) { prey(c, spot, age, c.local(c.origin())); }
    /** In a demonstration nobody hunts; whoever watches stands six blocks in front of it. */
    static void shown(Canvas c, MarkField.Spot spot, int age) { prey(c, spot, age, c.local(c.origin()).sub(new V(0, 0, 6))); }
    private static void prey(Canvas c, MarkField.Spot spot, int age, V hunter) {
        boolean full = spot.count > BeastSeries.FULL;
        int red = Math.min(spot.count - 1, BeastSeries.FULL);
        double fresh = 1 - span(spot.since, 0, 7), beat = full ? .1 * Math.max(0, Math.sin(age * .55)) : 0, size = (.66 + .08 * Math.min(2, spot.width)) * (1 + beat) * Math.min(1, spot.left * 6);
        // Never quite gone, so a washed print keeps its place on the stage.
        if (spot.count == 1) size *= .3 + .7 * pop(span(spot.since, 0, 6));
        Quat turn = Quat.look(new V(hunter.x(), 0, hunter.z())).mul(Quat.axis(V.FORWARD, full ? .07 * Math.sin(age * 1.9) : .05 * Math.sin(age * .11)));
        double far = Math.hypot(hunter.x(), hunter.z()), near = 1 - smooth(span(far - spot.width / 2, 2.5, 5.5));
        V toward = far < .01 ? V.FORWARD : new V(hunter.x() / far, 0, hunter.z() / far), above = toward.mul(.3).add(new V(0, spot.height + .96, 0));
        V beside = new V(toward.z(), 0, -toward.x()).mul(spot.width / 2 + .36).add(toward.mul(spot.width / 2 + .15)).add(new V(0, Math.clamp(hunter.y() + 1.85, .5, spot.height + .1), 0));
        V at = above.lerp(beside, near).add(new V(0, .05 * Math.sin(age * .13), 0));
        size *= 1 - .2 * near;
        print(c, 0, at, turn, size, .13 * size, i -> i < red ? RED : IVORY, i -> i == red - 1 ? 1 + .8 * fresh * fresh : 1);
        if (full && age % 5 == 0) c.point(Layer.BODY, Paint.dust(BLOOD, .9f), at.add(new V(.3 * Math.sin(age), -.3, 0)));
        if (spot.since == 0 && spot.count > 1) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.dust(BLOOD, .8f), at.add(scatter(spot.seed + age, i).mul(.3)));
    }

    /** A print for demonstrations, whose count follows a script. Nobody hunts; zero hides it. */
    static Effect print(MarkField.Spot spot, IntUnaryOperator count) {
        int[] grown = {0};
        return new Effect() {
            public int duration() { return 120; }
            public void frame(int age, Canvas c) {
                int now = count.applyAsInt(age);
                if (now > spot.count) grown[0] = age;
                spot.count = now; spot.since = age - grown[0];
                if (now > 0) shown(c, spot, age);
            }
        };
    }

    /** One bite of a real wolf: four teeth meet in the prey. */
    static final class Bite implements Effect {
        private final double size;
        Bite(double size) { this.size = size; }
        @Override public int duration() { return 10; }
        @Override public int sampleBudget() { return 24; }
        @Override public void frame(int age, Canvas c) {
            double gape = (1 - in(span(age, 0, 3))) * .34 * size, fade = 1 - in(span(age, 5, 10)), length = .34 * size * fade;
            for (int i = 0; i < 4; i++) {
                double up = i < 2 ? 1 : -1, side = (i % 2 == 0 ? 1 : -1) * (i < 2 ? .15 : .08) * size;
                column(c, i, IVORY, new V(side, up * (gape + .2 * size), -.28 * size), new V(-side * .35, -up, .12), length, .085 * size * fade, Math.PI / 4);
            }
            if (age == 3) for (int i = 0; i < 5; i++) c.point(Layer.BODY, Paint.dust(BLOOD, .9f), scatter(c.seed(), i).mul(.22));
            if (age == 0) c.sound(Layer.BODY, "entity.wolf_angry.growl", .3f, (float) (1.05 + .25 * noise(c.seed(), 3)));
            if (age == 2) c.sound(Layer.IMPACT, "entity.fox.bite", .5f, .75f);
        }
    }

    /** Claw marks torn through a body: one swipe, or a second one across it. They flash, fill with blood and close before they hide the body. */
    static final class Rend implements Effect {
        static final int AGAIN = 4;
        private final int cuts, sets, blood, segments; private final double size, tilt, skin;
        /** Skin is how far the cuts lie in front of the point, half the width of the body they tear. An ordinary blow has one swipe of few parts, because it comes again and again. */
        Rend(int cuts, int sets, double size, double tilt, int blood, double skin) {
            this.cuts = cuts; this.sets = sets; this.size = size; this.tilt = tilt; this.skin = skin;
            segments = sets > 1 || size > 1.5 ? 4 : 3; this.blood = Math.min(blood, sets > 1 ? 6 : 2);
        }
        @Override public int duration() { return Math.max(15, 11 + (sets - 1) * AGAIN); }
        @Override public void frame(int age, Canvas c) {
            for (int s = 0; s < sets; s++) {
                double t = age - s * AGAIN, erase = in(span(t, 3, 10));
                Look look = t < 3 || blood == 0 ? IVORY : RED;
                if (t >= 0 && erase < 1) claws(c, s * 16, i -> t < 3 && i >= segments - 2 ? SPIRIT : look, cuts - s, segments, new V(0, 0, -skin - .08 - .05 * s), s == 0 ? tilt : Math.PI - tilt, size, .21 * size * (1 - .5 * span(t, 3, 10)), erase, out(span(t, -1, 3)));
                if (t == 0) c.sound(Layer.IMPACT, "entity.player.attack.sweep", .5f, 1.25f - .25f * s);
            }
            if (age < 14) debris(c, 32, RED, blood, V.ZERO, .1 * size, .16, age, .14 * (1 - span(age, 6, 14)) + .01);
            if (age == 0) for (int i = 0; i < 5 + blood; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.CRIT, scatter(c.seed(), i), .25), V.ZERO);
        }
    }

    /** A leaping wolf, from its crouch on a circle to the bite in the middle. It grows smaller as it dives into its prey. */
    private static void leaper(Canvas c, int slot, double angle, double radius, double progress, double lift, double bite, double size) {
        double q = Math.clamp(progress, 0, 1), grown = size * (1 - .55 * in(q));
        Pose pose = progress <= 0 ? new Pose(0, 0, -.08, -.35, .15, 0) : new Pose(0, 0, .5 - q, .1, Math.min(1, q * 2.2), 1);
        double crouch = progress <= 0 ? .22 * size : .5 * grown * q;
        c.point(Layer.DECORATION, Paint.dust(PALE, .7f), VfxMath.polar(radius * (1 - q), angle, bite * q + Math.sin(Math.PI * q) * lift + .4));
        wolf(c, slot, VfxMath.polar(radius + (.6 - radius) * q, angle, bite * q + Math.sin(Math.PI * q) * lift - crouch), Quat.look(VfxMath.polar(-1, angle, 0)), grown, pose, WOLF_LEAPING, null);
    }

    /** The print is full: spirits of the pack spring at the prey, as many as real wolves are missing, and their teeth meet in it. */
    static final class Leap implements Effect {
        static final int STRIKE = 10;
        private static final int JUMP = 4, FANGS = 6;
        private final Anchor prey; private final int wolves; private final double height, width;
        Leap(Anchor prey, int wolves, double height, double width) { this.prey = prey; this.wolves = wolves; this.height = height; this.width = width; }
        @Override public int duration() { return STRIKE + 10; }
        @Override public V offset() { return prey.offset(); }
        @Override public void frame(int age, Canvas c) {
            double turn = noise(c.seed(), 1) * 2;
            int t = age - STRIKE;
            for (int i = 0; i < wolves && t < 0; i++) {
                double angle = turn + i * Math.PI * 2 / wolves;
                leaper(c, i * WOLF, angle, 3.4 + width / 2, (age - JUMP) / (double) (STRIKE - JUMP), 1.1, height * .55, 1.15 * pop(span(age, -1, 4)));
                if (age == JUMP) for (int k = 0; k < 4; k++) c.point(Layer.BODY, dirt(), VfxMath.polar(3.4, angle + .1 * k, .1));
            }
            V heart = new V(0, height * .55, 0);
            if (t >= 0) {
                double shut = out(span(t, -1, 2)), gone = in(span(t, 4, 9));
                for (int i = 0; i < FANGS; i++) {
                    double angle = turn + .4 + i * Math.PI * 2 / FANGS, up = i % 2 == 0 ? 1 : -1, r = width / 2 + .95 - .72 * shut + .5 * gone;
                    V root = VfxMath.polar(r, angle, height * (.55 + .24 * up));
                    fang(c, i * 2, IVORY, root, VfxMath.polar(-1, angle, -.35 * up), (.5 + .1 * noise(c.seed(), i)) * (1 - gone), .17 * (1 - gone));
                }
                debris(c, 20, RED, 5, heart, .12, .2, t, .17 * (1 - span(t, 5, 10)) + .01);
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.wolf_angry.growl", .7f, .75f);
            if (age == JUMP) c.sound(Layer.BODY, "entity.wolf_big.growl", .6f, 1.1f);
            if (t == 0) {
                c.soundAt(Layer.IMPACT, heart, "entity.evoker_fangs.attack", .6f, 1.1f); c.soundAt(Layer.IMPACT, heart, "entity.player.attack.crit", .7f, .8f);
                for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.dust(BLOOD, 1.3f), heart.add(scatter(c.seed(), i).mul(.45)));
            }
        }
    }

    // ---- 野性呼喚

    /** A moon rises in front of the leader, a wolf howls before it; the bushes at both sides shake, look back, and burst open. */
    static final class Call implements Effect {
        static final int BURST = 16;
        private static final Look MOON = Look.block("end_stone"), CRATER = Look.block("sandstone"), ROCK = Look.block("jungle_wood[axis=x]");
        private final List<V> bushes;
        private final BeastSeries.Shape caller;
        /** The caller is who stands before the moon. */
        Call(List<V> bushes, BeastSeries.Shape caller) { this.bushes = bushes; this.caller = caller; }
        @Override public int duration() { return 40; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < Math.min(3, bushes.size()); i++) bush(c, i * 8, bushes.get(i), age - i * 2);
            howl(c, age);
        }
        private static void bush(Canvas c, int slot, V at, double t) {
            if (t < 0) return;
            double grown = pop(span(t, 0, 7)), open = out(span(t, BURST, BURST + 5)), gone = in(span(t, 24, 35)), nervous = t < BURST ? span(t, 6, BURST) * .16 : 0;
            long seed = c.seed() ^ slot;
            for (int k = 0; k < 2; k++) {
                double a = k * Math.PI + .6, lean = .16 + .85 * open, sway = nervous * Math.sin(t * 2.4 + k * 2);
                V foot = at.add(VfxMath.polar(.26 + .36 * open, a, -.9 * gone));
                Quat turn = Quat.axis(VfxMath.polar(1, a + Math.PI / 2, 0), lean + sway).mul(Quat.axis(V.UP, k * 1.1));
                double size = (1.25 + .35 * noise(seed, k)) * grown * (1 - gone);
                if (size > .03) c.model(slot + k, k % 2 == 0 ? FERN : BUSH, foot.add(turn.rotate(new V(0, size / 2, 0))), size, turn);
            }
            // The leafy heart that hides the wolf flies apart when it leaps.
            for (int k = 0; k < 3; k++) {
                V way = VfxMath.polar(1, k * Math.PI * 2 / 3 + noise(seed, k + 9), .5 + .5 * noise(seed, k + 20));
                double u = t - BURST, size = (.56 + .2 * noise(seed, k + 30)) * grown * (1 - in(span(u, 2, 13)));
                V from = at.add(new V(Math.sin(k * 2.1) * .24, .34 + .24 * (k % 2), Math.cos(k * 2.1) * .24)).add(scatter(seed + (long) t, k).mul(nervous * .4));
                V spot = u <= 0 ? from : from.add(way.mul(.22 * u)).sub(new V(0, .011 * u * u, 0));
                if (size > .03) c.model(slot + 3 + k, k % 2 == 0 ? LEAVES : MOSS, spot, size, Quat.axis(scatter(seed, k), k + nervous * Math.sin(t * 3 + k) + Math.max(0, u) * .4));
            }
            // Somebody is in there, and looks at its leader.
            double lid = Math.min(out(span(t, 5, 7)), 1 - swell(span(t, 10, 13))) * (1 - span(t, BURST - 1, BURST));
            V back = new V(-at.x(), 0, -at.z()).unit(), side = new V(back.z(), 0, -back.x()).mul(.14);
            for (int k = -1; k <= 1 && lid > .05; k += 2) c.model(slot + 6 + (k + 1) / 2, SPIRIT, at.add(back.mul(.62)).add(side.mul(k)).add(new V(0, .62, 0)), new V(.17, .11 * lid, .05), Quat.look(back).mul(Quat.axis(V.FORWARD, k * .3)));
            if (t == 2) c.soundAt(Layer.BODY, at, "block.azalea_leaves.place", .6f, .7f);
            if (t > 5 && t < BURST && t % 3 == 0) { c.soundAt(Layer.DECORATION, at, "block.azalea_leaves.hit", .35f, 1.2f); c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "jungle_leaves"), at.add(new V(0, .6, 0))); }
            if (t == BURST) {
                c.soundAt(Layer.IMPACT, at, "block.azalea_leaves.break", .8f, .75f); c.soundAt(Layer.IMPACT, at, "entity.wolf_angry.growl", .7f, 1f);
                for (int k = 0; k < 10; k++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "jungle_leaves"), at.add(scatter(seed, k).mul(.5)).add(new V(0, .6, 0)));
            }
        }
        private void howl(Canvas c, int age) {
            double rise = out(span(age, 0, 9)), gone = in(span(age, 27, 36)), side = c.seed() % 2 == 0 ? 1 : -1, radius = 2.2 * (.4 + .6 * rise) * (1 - gone);
            V moon = new V(0, 2.4 + 2.7 * rise - 1.2 * gone, 8.6);
            if (radius > .05) {
                disc(c, 24, MOON, moon, radius, .1);
                c.model(27, CRATER, moon.add(new V(side * -.5, .52, -.08).mul(radius)), new V(.3, .3, .03).mul(radius), Quat.axis(V.FORWARD, .5));
            }
            // The wolf stands on a ledge before the moon, so one sees nothing but its outline.
            double grown = out(span(age, 2, 7)) * (1 - in(span(age, 25, 32))), up = smooth(span(age, 5, 10)) * (1 - smooth(span(age, 22, 27)));
            V foot = moon.add(new V(-side * .35, -1.5 * grown, -.75));
            if (grown < .03) return;
            Quat way = Quat.look(new V(side, 0, -.25));
            Pose pose = new Pose(0, 0, .14 * up, 1.0 * up, .8 * up, 0);
            switch (caller) {
                case WOLF -> wolf(c, 30, foot, way, 1.75 * grown, pose, WOLF_OUTLINE, null);
                case BEAR -> bear(c, 60, foot, way, 1.2 * grown, new Pose(0, 0, .5 * up, .7 * up, .9 * up, 0), null);
                case FOX -> fox(c, 60, foot, way, 2.1 * grown, pose, 0);
            }
            c.model(45, ROCK, foot.add(new V(side * .1, -.22, 0)), new V(2.7, .42, .9).mul(grown), Quat.axis(V.FORWARD, side * .05));
            c.model(46, DARK, foot.add(new V(-side * .35, -.55, .05)), new V(1.5, .5, .7).mul(grown), Quat.axis(V.FORWARD, -side * .12));
            V mouth = foot.add(new V(side * 1.35, 2.5, -.3)), out = new V(side * .62, .78, 0).unit();
            for (int r = 0; r < 3; r++) {
                double t = age - 9 - r * 6, q = span(t, 0, 12);
                if (t >= 0 && q < 1) crescent(c, 48 + r * 4, SPIRIT, mouth, V.FORWARD, out, .45 + 2.1 * out(q), 95, 4, .28 * (1 - in(q)));
            }
            if (age == 1) c.sound(Layer.IMPACT, "entity.wolf.whine", .9f, .55f);
            if (age == 8) c.soundAt(Layer.IMPACT, new V(0, 2, 4), "entity.wolf_big.whine", 1f, .5f);
        }
        /** 3 slots. A disc in steps, as round as the moon gets in this world. */
        private static void disc(Canvas c, int slot, Look look, V at, double radius, double thick) {
            c.model(slot, look, at, new V(1.96, .9, thick / radius).mul(radius), Quat.IDENTITY);
            c.model(slot + 1, look, at, new V(.9, 1.96, thick / radius * .94).mul(radius), Quat.IDENTITY);
            c.model(slot + 2, look, at, new V(1.5, 1.5, thick / radius * .97).mul(radius), Quat.IDENTITY);
        }
    }

    // ---- 首領號令

    /** The print of the pack lights up under the prey, eyes open all around it, then everything leaps at once. Spirits take the sides where neither the hunter nor a real wolf comes from. */
    static final class Hunt implements Effect {
        static final int STRIKE = 14;
        private static final int JUMP = 7;
        private static final double[][] SIDES = {{.95, -.95}, {0, 1.85, -1.85}}, EYES = {{0, 2.4}, {.95, -.95}};
        private final Anchor prey; private final double height, width; private final double[] sides, eyes;
        /** Alone means that no real wolf is there to help. */
        Hunt(Anchor prey, boolean alone, double height, double width) { this.prey = prey; this.height = height; this.width = width; sides = SIDES[alone ? 1 : 0]; eyes = EYES[alone ? 1 : 0]; }
        @Override public int duration() { return STRIKE + 16; }
        @Override public int modelBudget() { return 64; }
        @Override public V offset() { return prey.offset(); }
        @Override public void frame(int age, Canvas c) {
            int t = age - STRIKE;
            for (int i = 0; i < sides.length && t < 0; i++) {
                leaper(c, i * WOLF, sides[i], 4.6 + width / 2, (age - JUMP) / (double) (STRIKE - JUMP), 1.8, height * .6, 1.6 * pop(span(age, -1, 5)));
                if (age == JUMP) for (int k = 0; k < 6; k++) c.point(Layer.BODY, dirt(), VfxMath.polar(4.6, sides[i] + .06 * (k - 3), .1));
            }
            // More eyes in the dark between them.
            double lid = Math.min(out(span(age, 0, 4)), 1 - in(span(age, STRIKE - 3, STRIKE)));
            for (int i = 0; i < eyes.length; i++) {
                double a = eyes[i], r = 5.6 + .5 * noise(c.seed(), i), blink = age == 5 + i ? .2 : 1;
                V face = VfxMath.polar(r, a, .8 + .5 * noise(c.seed(), i + 7)), side = VfxMath.polar(.27, a + Math.PI / 2, 0);
                for (int k = -1; k <= 1 && lid * blink > .05; k += 2) c.model(45 + i * 2 + (k + 1) / 2, SPIRIT, face.add(side.mul(k)), new V(.32, .16 * lid * blink, .06), Quat.axis(V.UP, a).mul(Quat.axis(V.FORWARD, k * .32)));
            }
            double stamp = pop(span(age, 1, 7)) * (1 - in(span(t, 5, 15)));
            if (stamp > .02) track(c, 52, new V(0, .04, 0), 0, 1.5 + width, t < 0 ? IVORY : RED, stamp);
            if (age == 0) { c.sound(Layer.WARNING, "entity.wolf_angry.growl", .8f, .6f); c.sound(Layer.WARNING, "entity.wolf_big.growl", .6f, .8f); }
            if (age == JUMP) c.sound(Layer.BODY, "entity.wolf_angry.ambient", .8f, .8f);
            if (t == 0) {
                V heart = new V(0, height * .55, 0);
                c.soundAt(Layer.IMPACT, heart, "entity.evoker_fangs.attack", .8f, .75f); c.soundAt(Layer.IMPACT, heart, "entity.ravager.attack", .6f, 1.1f);
                wave(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .1, 0), 14, .2);
                for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, dirt(), VfxMath.polar(1 + noise(c.seed(), i), i * .6, .15));
            }
        }
    }

    // ---- 蜂巢誓盟

    /** 3 slots. One angry bee, about a hand long at size 1. */
    private static void bee(Canvas c, int slot, V at, V way, double size, double beat) {
        Quat turn = Quat.look(way);
        c.model(slot, YELLOW, at, new V(.19, .17, .27).mul(size), turn);
        c.model(slot + 1, BLACK, at.add(turn.rotate(new V(0, 0, -.05 * size))), new V(.2, .18, .08).mul(size), turn);
        c.model(slot + 2, WING, at.add(turn.rotate(new V(0, .12 * size, -.02 * size))), new V(.46, .02, .14).mul(size), turn.mul(Quat.axis(V.FORWARD, .5 * Math.sin(beat))));
    }

    /** The nest on its way, tumbling, with its first furious guards. */
    static final class Nest extends TrackedEffect {
        Nest(Anchor anchor) { super(anchor, 44, 2); }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = out(span(age, 0, 4)) * (1 - closing);
            c.model(0, NEST, V.ZERO, .72 * size + .01, Quat.axis(new V(1, .25, 0), age * .42));
            for (int i = 0; i < 3; i++) {
                double a = age * .75 + i * Math.PI * 2 / 3;
                V at = new V(Math.cos(a) * .66, Math.sin(a) * .5 + .1 * i - .1, Math.sin(a * .7) * .4);
                if (size > .1) bee(c, 1 + i * 3, at, new V(-Math.sin(a), Math.cos(a), .4), size, age * 2.5 + i);
            }
            if (age % 3 == 0) c.point(Layer.BODY, Paint.textured(ParticleKind.FALLING, "honey_block"), new V(0, -.3, 0));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.snowball.throw", .7f, .5f); c.sound(Layer.BODY, "entity.bee.loop_aggressive", .7f, 1.1f); }
        }
    }
    /** The nest bursts: combs fly, honey splashes flat. The bees belong to the swarm, which starts in the same place. */
    static final class Crack implements Effect {
        static final double RADIUS = 2.2;
        @Override public int duration() { return 26; }
        @Override public void frame(int age, Canvas c) {
            debris(c, 0, COMB, 5, new V(0, .3, 0), .2, .34, age, .32 * (1 - span(age, 12, 22)) + .01);
            debris(c, 8, NEST, 4, new V(0, .35, 0), .16, .42, age, .4 * (1 - span(age, 12, 22)) + .01);
            double wide = out(span(age, 0, 5)) * (1 - in(span(age, 16, 26)));
            for (int i = 0; i < 5; i++) {
                double a = i * 1.6 + noise(c.seed(), i), r = i == 0 ? 0 : 1.45 * wide, size = (i == 0 ? 1.9 : .6 + .45 * noise(c.seed(), i + 5)) * wide;
                if (size > .05) c.model(16 + i, HONEY, VfxMath.polar(r, a, .03 + .006 * i), new V(size, .06, size * .86), Quat.axis(V.UP, a));
            }
            if (age == 0) {
                c.sound(Layer.IMPACT, "block.honey_block.break", .9f, .7f); c.sound(Layer.IMPACT, "block.beehive.exit", 1f, .8f); c.sound(Layer.BODY, "block.wood.break", .7f, .8f);
                for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "honeycomb_block"), scatter(c.seed(), i).mul(.5).add(new V(0, .4, 0)));
            }
        }
    }
    /** Six bees on crooked orbits, and sparks of yellow for all the others. They burst out of the nest, then one after another darts in to sting; on the way to a new host they string out. */
    static final class Swarm extends TrackedEffect {
        private static final int BEES = 6;
        private final Frame turned;
        private int seen; private int stung = -9; private V last = V.ZERO, drift = V.ZERO;
        /** Heading is the direction the effect is shown along. */
        Swarm(V heading, Anchor anchor, int ticks) { super(anchor, ticks, 12); turned = Frame.facing(V.ZERO, heading, 0); }
        @Override public int sampleBudget() { return 40; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; stung = age; }
            V moved = turned.local(anchor.offset().sub(last));
            last = anchor.offset(); drift = drift.lerp(moved, .35);
            double burst = 1.5 * swell(span(age, 0, 9));
            for (int i = 0; i < BEES; i++) {
                double speed = .3 + .16 * noise(c.seed(), i), a = age * speed * (i % 2 == 0 ? 1 : -1) + i * 2.4, radius = .62 + .4 * noise(c.seed(), i + 10);
                double dart = i == seen % BEES ? swell(span(age, stung - 1, stung + 5)) : 0, r = radius * (1 - .85 * dart) * out(span(age, 0, 5)) + burst + 2.4 * in(closing);
                double y = .55 * Math.sin(a * .63 + i) * (1 - dart) + 1.8 * closing;
                V at = new V(Math.sin(a) * r, y, Math.cos(a) * r).sub(drift.mul(i * .55));
                V way = dart > .3 ? at.mul(-1) : new V(Math.cos(a), .4 * Math.cos(a * .63 + i), -Math.sin(a)).mul(i % 2 == 0 ? 1 : -1).add(drift.mul(3));
                bee(c, i * 3, at, way, 1.3 * (1 - in(closing)), age * 2.7 + i);
            }
            if (closing == 0) for (int i = 0; i < 3; i++) c.point(i == 0 ? Layer.BODY : Layer.DECORATION, Paint.dust(i == 1 ? 0x2B2320 : 0xF0B62E, .55f), scatter(c.seed() + age, i).mul(.75 + burst * .6).sub(drift.mul(1.5)));
            if (age == stung) { c.sound(Layer.BODY, "entity.bee.sting", .4f, 1.2f); c.point(Layer.BODY, Paint.of(ParticleKind.CRIT), V.ZERO); }
            if (age % 36 == 0 && closing == 0) c.sound(Layer.BODY, "entity.bee.loop_aggressive", .6f, 1f);
        }
    }

    // ---- passives

    /** What the pack takes from its prey comes back to the leader: a cub of pure light brings it and lies down at their feet. It stays small and low, because it runs toward the camera. */
    static final class Bond implements Effect {
        private static final int ARRIVES = 16;
        private final Frame space; private final Anchor leader;
        Bond(Frame space, Anchor leader) { this.space = space; this.leader = leader; }
        @Override public int duration() { return ARRIVES + 12; }
        @Override public double extent() { return 28; }
        @Override public int sampleBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            V feet = space.local(leader.at()), flat = new V(feet.x(), 0, feet.z()), side = new V(flat.z(), 0, -flat.x()).unit().mul(c.seed() % 2 == 0 ? 1.5 : -1.5);
            int t = age - ARRIVES;
            if (t < 0) {
                V from = flat.unit().mul(Math.min(.9, flat.length() * .3)), to = feet.sub(flat.unit().mul(Math.min(.7, flat.length() * .3)));
                double q = smooth(span(age, 0, ARRIVES)), jump = span(age, ARRIVES - 5, ARRIVES), grown = .74 * pop(span(age, 0, 4)) * (1 - .65 * in(jump));
                V at = run(from, side, to, q), way = run(from, side, to, Math.min(1, q + .05)).sub(at);
                if (way.length() < .01) way = flat.unit();
                wolf(c, 0, at.add(new V(0, .12 * Math.abs(Math.sin(age * .9)), 0)), Quat.look(new V(way.x(), 0, way.z())), grown, Pose.gallop(age * 1.1), WOLF_FAR, SPIRIT);
                if (age % 2 == 0 && jump == 0) c.point(Layer.BODY, Paint.dust(PALE, .9f), at.add(new V(0, .4, 0)));
                if (age % 5 == 2) c.soundAt(Layer.DECORATION, at, "entity.wolf.step", .5f, 1.5f);
            } else {
                step(c, 16, feet.add(new V(0, .04, 0)), Math.atan2(-flat.x(), -flat.z()), 1.5 * (1 + .12 * swell(span(t, 0, 6))), SPIRIT, pop(span(t, 0, 4)) * (1 - in(span(t, 6, 11))));
                if (t == 0) {
                    c.soundAt(Layer.BODY, feet, "entity.wolf.pant", .6f, 1.1f); c.soundAt(Layer.BODY, feet, "block.amethyst_block.chime", .5f, .9f);
                    for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, i % 2 == 0 ? Paint.of(ParticleKind.GROWTH) : Paint.dust(PALE, 1.1f), feet.add(VfxMath.polar(.6, i * Math.PI / 5, .2 + .06 * i)));
                }
            }
        }
        private static V run(V from, V side, V to, double q) { return VfxMath.bezier(from, from.lerp(to, .3).add(side), from.lerp(to, .7).add(side), to, q); }
    }
    /** The scent runs on: red prints walk from the dead prey to the next one. */
    static final class Trail implements Effect {
        static final int RUN = 14;
        private final V to; private final int steps;
        Trail(V to) { this.to = to; steps = (int) Math.clamp(Math.round(to.length() / 1.2), 3, 7); }
        @Override public int duration() { return RUN + 18; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            double length = Math.max(.1, to.length()), angle = Math.atan2(to.x(), to.z());
            V side = VfxMath.polar(.26, angle + Math.PI / 2, 0);
            for (int i = 0; i < steps; i++) {
                double t = age - i * (RUN - 2.0) / steps, grown = pop(span(t, 0, 4)) * (1 - in(span(t, 8, 17)));
                if (t < 0 || grown <= 0) continue;
                V at = to.mul((i + .6) / steps).add(side.mul(i % 2 == 0 ? 1 : -1)).add(new V(0, .04, 0));
                step(c, i * 4, at, angle, Math.min(1, length / steps * .85), RED, grown);
                if ((int) t == 0 && age % 2 == 0) c.soundAt(Layer.DECORATION, at, "entity.wolf.step", .7f, .8f);
            }
            if (age == 0) c.sound(Layer.BODY, "entity.fox.sniff", .9f, .7f);
            if (age == RUN) c.soundAt(Layer.BODY, to, "entity.wolf_angry.growl", .6f, 1.1f);
        }
    }
}
