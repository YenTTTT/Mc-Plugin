package com.customrpg.talents.series.frost;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.frost.Ice.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Frost is cut, not cloudy: clear pointed glass, opaque blue shards, and light as a white core in a blue sleeve. */
final class FrostVfx {
    private FrostVfx() {}
    private static final V SIDE = new V(1, 0, 0);

    // ---- crystals standing in the world

    enum Kind {
        CLUSTER(.95, 1.6), STATUE(1.15, 1.8), PRISM(1.4, 2.8),
        /** The ice around the caster; {@link Casing} draws it. */
        BLOCK(1.05, 2.3);
        /** How high above the ground it catches light, and where it ends. */
        final double heart, height;
        Kind(double heart, double height) { this.heart = heart; this.height = height; }
    }
    /** One standing crystal. The combat clock keeps it up to date, the effect only reads it. */
    static final class Crystal {
        /** Ticks it takes to fall apart after its end, and ticks the big prism needs to rise. */
        static final int BREAK = 14, PRISM_RISE = 9;
        final Kind kind; final V at, facing; final long seed, born; final int life;
        int age, ended = -1, lit = -100;
        /** 1 when fresh, 0 when about to melt. */
        double left = 1;
        /** The statue holds a lens and copies what its owner does with light. */
        boolean gone, lens;
        Crystal(Kind kind, V at, V facing, long seed, long born, int life) { this.kind = kind; this.at = at; this.facing = facing; this.seed = seed; this.born = born; this.life = life; }
        /** 1 when a ray has just passed, fading to 0. */
        double flash() { return age < lit ? 0 : Math.max(0, 1 - (age - lit) / 10.0); }
    }
    /** All crystals of one player in a single effect, so that they never take the places of skills. Without an anchor the places are local, for demonstrations. */
    static final class Field implements Effect {
        private final Anchor anchor; private final Collection<Crystal> crystals;
        private final Map<Crystal, Integer> places = new IdentityHashMap<>();
        Field(Anchor anchor, Collection<Crystal> live) { this.anchor = anchor; crystals = live; }
        @Override public int duration() { return VfxRuntime.MAX_DURATION; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public V offset() { return anchor == null ? V.ZERO : anchor.offset(); }
        @Override public V direction() { return anchor == null ? null : V.FORWARD; }
        @Override public boolean done(int age) { return anchor != null && anchor.ended(); }
        @Override public void frame(int age, Canvas c) {
            places.keySet().removeIf(crystal -> !crystals.contains(crystal));
            for (Crystal crystal : crystals) {
                Integer place = places.get(crystal);
                if (place == null) {
                    int free = 0;
                    while (places.containsValue(free)) free++;
                    if (free > 40) continue;
                    places.put(crystal, place = free);
                }
                draw(c.child(place, anchor == null ? crystal.at : c.local(crystal.at), crystal.facing), crystal, crystals.size() < 4);
            }
        }
    }
    private static void draw(Canvas c, Crystal s, boolean rich) {
        int broken = s.ended < 0 ? -1 : s.age - s.ended;
        switch (s.kind) {
            case CLUSTER -> cluster(c, s, broken, rich);
            case STATUE -> statue(c, s, broken);
            case PRISM -> prism(c, s, broken);
            case BLOCK -> {}
        }
    }
    private static void crack(Canvas c, double height) {
        burst(c, Layer.BODY, ParticleKind.ICE_BLOCK, new V(0, height, 0), 10, .12); c.sound(Layer.BODY, "block.glass.break", .45f, 1.3f);
    }
    /** 9 slots, 12 while it glints, and 2 fewer when many stand. Clear glass around a light that burns down while the crystal stands; a passing ray fills it again for a moment. */
    private static void cluster(Canvas c, Crystal s, int broken, boolean rich) {
        if (broken >= 0) { splinters(c, 0, 12, new V(0, .6, 0), .16, .16, broken, .62, Crystal.BREAK); if (broken == 0) crack(c, .7); return; }
        double turn = noise(s.seed, 1) * 6.28, flash = s.flash(), grow = pop(span(s.age, 0, 7));
        V axis = VfxMath.polar(.12, turn + 2, 1);
        double tall = 1.6 * grow, wick = Math.max(.12, s.left) * (tall - .45);
        gem(c, 0, GLASS, flash > .5 ? CLEAR : GLASS, V.ZERO, axis, tall, .5 + .06 * flash, .16, turn);
        column(c, 4, SNOW, axis.unit().mul(.1), axis, flash > 0 ? Math.max(wick, (tall - .4) * Math.min(1, flash * 1.6)) : wick, (.13 + .16 * flash) * grow, turn + .785);
        for (int i = 0; i < (rich ? 2 : 1); i++) {
            double a = turn + 1 + i * (2.3 + .8 * noise(s.seed, i)), g = pop(span(s.age, 3 + i * 2, 10 + i * 2));
            Look ice = flash > .4 ? SNOW : i == 0 ? BLUE : PACKED;
            blade(c, 5 + i * 2, ice, ice, VfxMath.polar(.08, a, -.02), VfxMath.polar(.42 + .3 * noise(s.seed, i + 3), a, 1), (.72 + .3 * noise(s.seed, i + 7)) * g, .24 * g, .12 * g, a + .4);
        }
        // Now and then the edge catches the sun.
        double glint = swell(span((s.age + (s.seed & 31)) % 46, 0, 9));
        if (flash == 0 && glint > .05) star(c, 9, SNOW, axis.unit().mul(tall - .1), .5 * glint, s.age * .12);
        if (s.age == 0) { c.sound(Layer.BODY, "block.amethyst_cluster.place", .8f, 1.2f); for (int i = 0; i < 8; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.SNOWFLAKE, VfxMath.polar(1, i * .785, .5), .07), V.ZERO); }
    }
    /** 11 slots, 14 with a lens. The caster's double, caught in the first step of the slide. */
    private static void statue(Canvas c, Crystal s, int broken) {
        if (broken >= 0) return;
        double flash = Math.max(s.flash(), s.age < 3 ? 1 : 0), late = s.left * s.life < 16 ? .05 * Math.sin(s.age * 2.6) : 0;
        Look body = flash > .5 ? SNOW : ICE;
        Quat lean = Quat.axis(SIDE, .16);
        V hip = new V(late, .74, 0);
        limb(c, 0, body, hip.add(new V(.12, 0, 0)), new V(0, -1, .5), .78, .22); limb(c, 1, body, hip.add(new V(-.12, 0, 0)), new V(0, -1, -.45), .78, .22);
        c.model(2, body, hip.add(new V(0, .34, .05)), new V(.48, .68, .26), lean);
        V neck = hip.add(new V(0, .66, .1));
        limb(c, 3, body, neck.add(new V(.33, -.04, 0)), new V(.15, -.75, -.7), .68, .17); limb(c, 4, body, neck.add(new V(-.33, -.04, 0)), new V(-.1, -.12, 1), .68, .17);
        c.model(5, body, neck.add(new V(0, .25, .05)), .44, Quat.axis(V.UP, .2).mul(lean));
        column(c, 6, flash > 0 ? SNOW : BLUE, hip.sub(new V(0, .1, 0)), new V(0, 1, .16), .1 + .85 * Math.max(s.left, flash), .14, 0);
        for (int i = 0; i < 4; i++) fin(c, 7 + i, i % 2 == 0 ? PACKED : BLUE, VfxMath.polar(.34, i * 1.6 + .5, 0), i * 1.6 + .5, i % 2 == 0 ? .4 : -.35, .4, (.5 + .12 * i) * pop(span(s.age, 2 + i, 9 + i)), .26);
        if (s.lens) plate(c, 11, flash > .5 ? SNOW : CLEAR, LENS_HAND, V.FORWARD, .2 * pop(span(s.age, 4, 10)) * (1 + .5 * s.flash()), .03, s.age * .06);
        if (s.age == 0) { c.sound(Layer.BODY, "block.glass.place", .8f, .8f); c.sound(Layer.BODY, "entity.player.hurt_freeze", .35f, 1.2f); burst(c, Layer.BODY, ParticleKind.SNOWFLAKE, new V(0, 1, 0), 14, .08); }
    }
    /** Where the statue holds its lens, seen from its feet. */
    static final V LENS_HAND = new V(-.4, 1.28, .85);
    private static void limb(Canvas c, int slot, Look look, V joint, V way, double length, double width) { column(c, slot, look, joint, way, length, width, 0); }
    /** 16 slots. A triangular glass prism; the three colours turn inside it. */
    private static void prism(Canvas c, Crystal s, int broken) {
        double flash = s.flash(), rise = pop(span(s.age, 0, Crystal.PRISM_RISE)), side = 1.1, tall = 2.15, turn = .52 + (1 - out(span(s.age, 0, Crystal.PRISM_RISE + 3))) * 2.4;
        if (broken == 0) { crack(c, 1.4); c.sound(Layer.BODY, "block.amethyst_cluster.break", .8f, .7f); }
        if (broken >= 0) splinters(c, 20, 14, new V(0, 1.3, 0), .2, .2, broken, .8, Crystal.BREAK);
        double fall = broken < 0 ? 0 : in(span(broken, 0, 9)), keep = broken < 0 ? 1 : 1 - in(span(broken, 8, Crystal.BREAK));
        if (keep < .05) return;
        V low = new V(0, -2.6 * (1 - rise), 0), top = low.add(new V(0, tall, 0)), apex = top.add(new V(0, .62, 0));
        for (int i = 0; i < 3; i++) {
            double a = turn + i * Math.PI * 2 / 3, b = a + Math.PI / 3;
            V out = VfxMath.polar(1, a, 0), edge = VfxMath.polar(side * .577, b, 0);
            // When it breaks, the three panes fall outward.
            Quat tip = Quat.axis(V.UP.cross(out), 1.4 * fall);
            c.model(i, flash > .35 ? CLEAR : GLASS, low.add(out.mul(side * .289)).add(tip.rotate(new V(0, tall / 2, 0))).add(out.mul(fall * .3)), new V(side * keep, tall * keep, .05), tip.mul(Quat.axis(V.UP, a)));
            if (broken >= 0) continue;
            double w = .06 + .05 * flash;
            c.beam(3 + i, SNOW, low.add(edge), top.add(edge), w);
            c.beam(6 + i, SNOW, top.add(edge), apex, w);
            double spin = s.age * .07 + i * Math.PI * 2 / 3, reach = .16 + .1 * flash;
            c.model(9 + i, TINTS[i + 1], low.add(VfxMath.polar(reach, spin, .35 + tall * .42)), new V(.13, tall * (.45 + .3 * s.left + .15 * flash), .13), Quat.axis(V.UP, spin + .785));
        }
        for (int i = 0; i < 2 && broken < 0; i++) blade(c, 12 + i * 2, i == 0 ? BLUE : PACKED, i == 0 ? BLUE : PACKED, VfxMath.polar(.45, turn + 1.2 + i * 2.6, -.05), VfxMath.polar(.5, turn + 1.2 + i * 2.6, 1), (.95 - .2 * i) * pop(span(s.age, 5 + i * 2, 13 + i * 2)), .3, .15, i);
        if (s.age == 0) { c.sound(Layer.WARNING, "block.amethyst_cluster.place", 1f, .6f); wave(c, Layer.BODY, ParticleKind.SNOWFLAKE, new V(0, .1, 0), 16, .16); }
        if (s.age == Crystal.PRISM_RISE) c.sound(Layer.IMPACT, "block.amethyst_block.resonate", 1f, 1.2f);
    }

    // ---- light

    /** A net of rays that grows while the combat clock works out where the light goes. All points are local. */
    static final class Rays implements Effect {
        /** Ticks the lens gathers light before the first ray leaves. */
        static final int LENS = 2;
        private static final int FADE = 15, MOST = 10;
        private static final class Ray { final V from, to; final int tint; final double width; int born = -1; Ray(V from, V to, int tint, double width) { this.from = from; this.to = to; this.tint = tint; this.width = width; } }
        private final List<Ray> rays = new ArrayList<>();
        private V lens, aim, turn, wall;
        private int last; private boolean plain;
        /** Without hoarfrost on the first ray, for light that only accompanies another. */
        Rays plain() { plain = true; return this; }
        /** The glass in front of the caster's hand that bundles the light. */
        Rays lens(V at, V way) { lens = at; aim = way.unit(); return this; }
        /** A pane of ice on the wall that throws the light back. */
        Rays pane(V at, V normal) { turn = at; wall = normal.unit(); return this; }
        private int paned = -1;
        Rays ray(V from, V to, int tint, double width) { if (rays.size() < MOST && to.sub(from).length() > .05) rays.add(new Ray(from, to, tint, width)); return this; }
        @Override public int duration() { return 70; }
        @Override public double extent() { return 32; }
        @Override public boolean done(int age) { return age > last + FADE && age > 4; }
        @Override public void frame(int age, Canvas c) {
            if (lens != null && age < 11) {
                double open = pop(span(age, 0, 3)) * (1 - in(span(age, 5, 11)));
                plate(c, 900, CLEAR, lens, aim, .2 * open, .03, age * .12); plate(c, 903, GLASS, lens.add(aim.mul(.22 * open)), aim, .12 * open, .03, -age * .2);
                if (age == 0) c.soundAt(Layer.WARNING, lens, "block.amethyst_block.place", .6f, 1.8f);
            }
            for (int i = 0; i < rays.size(); i++) {
                Ray ray = rays.get(i);
                if (ray.born < 0) { ray.born = last = age; strike(c, ray, i); }
                int t = age - ray.born;
                V way = ray.to.sub(ray.from); double length = way.length();
                // It stands at once in full length, then its tail is drawn into the place it hit.
                double bright = t == 0 ? 1.7 : t == 1 ? 1.25 : 1 - in(span(t, 2, 10)), w = ray.width * bright;
                V tail = ray.from.lerp(ray.to, .96 * in(span(t, 3, 11)));
                if (w > .06) { c.beam(i * 3, SNOW, tail, ray.to, .075 * w); c.beam(i * 3 + 1, TINTS[ray.tint], tail, ray.to, .2 * w); }
                double glint = ray.width * .5 * (1 - in(span(t, 1, 8)));
                if (glint > .04 && !plain) c.model(i * 3 + 2, SNOW, ray.to, new V(glint, glint, .04), Quat.look(way).mul(Quat.axis(V.FORWARD, Math.PI / 4 + t * .12)));
            }
            if (turn != null) {
                if (paned < 0) { paned = last = age; c.soundAt(Layer.IMPACT, turn, "block.amethyst_block.resonate", .9f, 1.9f); }
                int t = age - paned; double open = pop(span(t, 0, 4)) * (1 - in(span(t, 7, 14)));
                plate(c, 906, t < 3 ? SNOW : GLASS, turn.add(wall.mul(.04)), wall, .5 * open, .05, t * .07);
            }
            if (!rays.isEmpty() && !plain) fern(age, c, rays.getFirst(), rays.size() > 3 ? 3 : 7);
        }
        /** Up to 14 slots. Hoarfrost grows on the path of the first ray in pairs, like a fern, and melts with the light. A large net of rays gets less of it. */
        private static void fern(int age, Canvas c, Ray ray, int most) {
            int t = age - ray.born, pairs = (int) Math.clamp(ray.to.sub(ray.from).length() / 1.15, 1, most);
            V way = ray.to.sub(ray.from).unit(), side = way.cross(V.UP).unit();
            for (int k = 0; k < pairs; k++) {
                double along = (k + .6) / (pairs + .2), size = pop(span(t, along * 3, along * 3 + 4)) * (1 - in(span(t, 4 + along * 3, 8 + along * 3))) * (1 - .45 * along);
                if (size < .08) continue;
                for (int j = 0; j < 2; j++) {
                    V barb = way.mul(.5).add(side.mul(j == 0 ? .86 : -.86)), root = ray.from.lerp(ray.to, along);
                    c.model(100 + k * 2 + j, k % 2 == 0 ? SNOW : PACKED, root.add(barb.mul(.3 * size)), new V(.07, .03, .6 * size), Quat.look(barb));
                }
            }
        }
        private void strike(Canvas c, Ray ray, int index) {
            for (V at : VfxMath.line(ray.from, ray.to, (int) Math.clamp(ray.to.sub(ray.from).length() * 1.6, 3, 22))) c.point(Layer.BODY, Paint.of(ParticleKind.SNOWFLAKE), at);
            burst(c, Layer.IMPACT, ParticleKind.SNOWFLAKE, ray.to, 5, .12);
            if (index == 0) { c.sound(Layer.IMPACT, "entity.player.hurt_freeze", .45f, 1.7f); c.soundAt(Layer.IMPACT, ray.to, "block.glass.break", .4f, 1.7f); }
            else c.soundAt(Layer.IMPACT, ray.from, "block.amethyst_block.chime", .9f, (float) Math.min(2, .9 + index * .13));
        }
    }

    // ---- frost on enemies

    /** Every layer drives one more shard out of the ground around the feet; the fifth closes the ice up to the chest. 7 models at most. */
    static void frost(Canvas c, MarkField.Spot spot, int age) {
        double w = Math.max(.5, spot.width), turn = (spot.seed & 63) * .1, shiver = spot.left < .25 ? .03 * Math.sin(age * 2.4) : 0;
        boolean frozen = spot.count >= 5;
        double snap = pop(span(spot.since, 0, 6)), layer = Math.min(5, spot.count) - 1 + snap, high = spot.height * (.03 + (frozen ? .1 : .05) * layer), wide = w * (frozen ? 1.4 : 1.25);
        c.model(0, ICE, new V(shiver, high * .5, 0), new V(wide, high, wide), Quat.axis(V.UP, turn));
        c.model(1, GLASS, new V(shiver, high * .38, 0), new V(wide * 1.06, high * .76, wide * 1.06), Quat.axis(V.UP, turn + Math.PI / 4));
        for (int i = 0; i < 5; i++) {
            double a = turn + i * Math.PI * 4 / 5, grown = Math.clamp(layer - i, 0, 1.2), tall = spot.height * (frozen ? .5 + .16 * noise(spot.seed, i) : .24 + .05 * layer) * grown;
            // White for a moment when the ice closes.
            Look ice = frozen && spot.since < 3 ? SNOW : i % 2 == 0 ? BLUE : PACKED;
            fin(c, 2 + i, ice, VfxMath.polar(wide * .52, a, -.08), a, i % 2 == 0 ? .42 : -.38, .34, tall, Math.min(tall * .55, w * .55));
        }
        if (spot.since == 0 && frozen) { burst(c, Layer.IMPACT, ParticleKind.SNOWFLAKE, new V(0, spot.height * .4, 0), 12, .14); c.sound(Layer.IMPACT, "block.glass.place", .9f, .6f); c.sound(Layer.IMPACT, "entity.player.hurt_freeze", .5f, .8f); }
    }

    /** Light breaks the ice: the walls of the block fall outward and slivers burst away. Some may carry frost on to given places. */
    static final class Shatter implements Effect {
        static final int FLIGHT = 8; static final double RADIUS = 2.5;
        /** One broken enemy: its feet and size, and where its slivers fly. All points are local. */
        record Block(V at, double width, double height, List<V> ends) {}
        private final List<Block> blocks;
        Shatter(List<Block> blocks) { this.blocks = blocks.subList(0, Math.min(blocks.size(), 8)); }
        @Override public int duration() { return 24; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            int share = 46 / blocks.size(), walls = blocks.size() == 1 ? 5 : share > 10 ? 3 : 2;
            for (int i = 0; i < blocks.size(); i++) one(c.child(i, blocks.get(i).at, null), blocks.get(i), age, walls, Math.min(24, share - walls - Math.min(4, blocks.get(i).ends.size())), blocks.size() == 1 ? 1 : .75f);
        }
        private static void one(Canvas c, Block block, int age, int walls, int slivers, float loud) {
            V heart = new V(0, block.height * .42, 0); double size = .7 + block.width * .6;
            splinters(c, 10, slivers, heart, .44 * size, .36 * size, age, .8 * size, 22);
            for (int i = 0; i < walls; i++) {
                double a = i * Math.PI * 2 / walls + .4, fall = in(span(age, 1, 8)), left = 1 - in(span(age, 13, 22));
                V out = VfxMath.polar(1, a, 0);
                if (left > .05) c.model(40 + i, age < 2 ? SNOW : i % 2 == 0 ? BLUE : PACKED, out.mul(.35 * size + .5 * size * fall).add(new V(0, .36 * size * (1 - fall) + .06, 0)), new V(.46, .78, .1).mul(left * size), Quat.axis(V.UP.cross(out), 1.45 * fall).mul(Quat.axis(V.UP, a)).mul(Quat.axis(V.FORWARD, i % 2 == 0 ? .35 : -.3)));
            }
            for (int i = 0; i < Math.min(4, block.ends.size()) && age <= FLIGHT; i++) {
                V to = block.ends.get(i).sub(block.at); double t = age / (double) FLIGHT;
                V at = arc(heart, to, t), next = arc(heart, to, t + .1);
                c.model(50 + i, SNOW, at, new V(.16, .05, .7), Quat.look(next.sub(at)).mul(Quat.axis(V.FORWARD, age)));
                c.point(Layer.OUTLINE, Paint.of(ParticleKind.SNOWFLAKE), at);
            }
            if (age == 0) {
                burst(c, Layer.IMPACT, ParticleKind.ICE_BLOCK, heart, 20, .2); burst(c, Layer.IMPACT, ParticleKind.SNOWFLAKE, heart, 12, .22);
                c.sound(Layer.IMPACT, "block.glass.break", loud, .55f); c.sound(Layer.IMPACT, "block.amethyst_cluster.break", loud, .7f); c.sound(Layer.BODY, "block.glass.break", .7f * loud, 1.4f);
            }
        }
        private static V arc(V from, V to, double t) { return from.lerp(to, t).add(new V(0, Math.sin(Math.PI * Math.min(1, t)) * .9, 0)); }
    }

    // ---- thorns

    /** Thorns race along the ground, one per tick. The combat clock says where each stands and where they bloom. All points are local. */
    static final class Thorns implements Effect {
        /** How far the last burst of thorns reaches. */
        static final double BLOOM = 1.6;
        private static final int STAY = 8, SINK = 7, MOST = 12;
        private final List<V> path = new ArrayList<>(); private final List<Integer> born = new ArrayList<>();
        private V flower; private int opened = -1;
        void grow(V at) { if (path.size() < MOST) path.add(at); }
        void bloom(V at) { flower = at; }
        @Override public int duration() { return 64; }
        @Override public double extent() { return 24; }
        @Override public int modelBudget() { return 62; }
        @Override public boolean done(int age) { return opened >= 0 ? age > opened + 26 : age > 40; }
        @Override public void frame(int age, Canvas c) {
            while (born.size() < path.size()) born.add(age);
            for (int i = 0; i < path.size(); i++) {
                int t = age - born.get(i);
                // The wave swells on its way to the prey; what lies behind it sinks again.
                double size = .5 + .085 * i, up = pop(span(t, 0, 4)) * (1 - in(span(t, STAY, STAY + SINK)));
                if (up < .04) continue;
                V at = path.get(i), way = at.sub(i == 0 ? V.ZERO : path.get(i - 1)); way = new V(way.x(), 0, way.z()).unit();
                V side = new V(way.z(), 0, -way.x()).mul(i % 2 == 0 ? 1 : -1);
                Look ice = t < 2 ? SNOW : i % 2 == 0 ? BLUE : PACKED;
                double turn = Math.atan2(way.x(), way.z());
                V tall = way.mul(.75).add(side.mul(.28)).add(V.UP).unit(), low = way.mul(.45).sub(side.mul(.75)).add(V.UP).unit();
                // Rooted below the ground, or the leaning feet would show.
                blade(c, i * 4, ice, ice, at.add(side.mul(.2 * size)).sub(tall.mul(.3 * size)), tall, 1.85 * size * up, .34 * size, .2 * size, turn + .5);
                blade(c, i * 4 + 2, t < 2 ? SNOW : PACKED, t < 2 ? SNOW : PACKED, at.sub(side.mul(.22 * size)).sub(way.mul(.3)).sub(low.mul(.25 * size)), low, 1.35 * size * pop(span(t, 1, 6)) * Math.min(1, up), .26 * size, .14 * size, turn - .6);
                if (t == 0) {
                    for (int k = 0; k < 4; k++) c.point(Layer.BODY, Paint.moving(ParticleKind.SNOWFLAKE, way.add(new V(jitter(c.seed() + i, k) * .7, .9, jitter(c.seed() + i, k + 9) * .7)), .13), at);
                    if (i % 2 == 0) c.soundAt(Layer.BODY, at, "block.amethyst_cluster.place", .6f, (float) (.8 + .07 * i));
                    c.soundAt(Layer.DECORATION, at, "block.powder_snow.break", .6f, 1.1f);
                }
            }
            if (flower == null) return;
            if (opened < 0) opened = age;
            int t = age - opened;
            double up = pop(span(t, 0, 4)) * (1 - in(span(t, 14, 22)));
            for (int i = 0; i < 7 && up > .04; i++) {
                double a = i * Math.PI * 2 / 7 + .3, high = (i % 2 == 0 ? 2.1 : 1.45) + .25 * noise(c.seed(), i);
                Look ice = t < 2 ? SNOW : i % 2 == 0 ? BLUE : PACKED;
                blade(c, 50 + i * 2, ice, ice, flower.add(VfxMath.polar(.3, a, -.1)), VfxMath.polar(i % 2 == 0 ? .55 : .95, a, 1), high * up, .5, .2, a);
            }
            if (t == 0) {
                burst(c, Layer.IMPACT, ParticleKind.ICE_BLOCK, flower.add(new V(0, .6, 0)), 16, .22); wave(c, Layer.IMPACT, ParticleKind.SNOWFLAKE, flower.add(new V(0, .15, 0)), 18, .2);
                c.soundAt(Layer.IMPACT, flower, "block.glass.break", .9f, .7f); c.soundAt(Layer.IMPACT, flower, "item.trident.hit_ground", .8f, 1.2f);
            }
            if (t == 14) c.soundAt(Layer.BODY, flower, "block.amethyst_cluster.break", .5f, 1.2f);
        }
    }

    // ---- slide

    /** A strip of ice with the long strokes of a skater on it; where the slide stops, the spray freezes in the air. */
    static final class Slide implements Effect {
        static final int TICKS = 5; static final double PACE = .95;
        private final List<V> track;
        /** Ground points from the start to the goal, one pace apart. */
        Slide(List<V> track) { this.track = track.subList(0, Math.min(9, track.size())); }
        @Override public int duration() { return 36; }
        @Override public void frame(int age, Canvas c) {
            int steps = track.size();
            for (int i = 0; i < steps; i++) {
                double born = (i + .5) * TICKS / steps, t = age - born, left = 1 - in(span(age, 16 + i, 24 + i));
                if (t < 0 || left < .05) continue;
                V at = track.get(i); double wide = (1 + .25 * noise(c.seed(), i)) * out(span(t, 0, 3)) * left, hand = i % 2 == 0 ? 1 : -1;
                c.model(i, i % 3 == 1 ? PACKED : ICE, at.add(new V(.1 * jitter(c.seed(), i + 9), .015 + i % 2 * .006, 0)), new V(wide, .05, PACE * 1.2), Quat.axis(V.UP, .12 * jitter(c.seed(), i)));
                // One foot after the other pushes outward.
                c.model(10 + i, SNOW, at.add(new V(hand * .14, .055, .1)), new V(.07 * left, .03, 1.35 * out(span(t, 0, 2))), Quat.axis(V.UP, hand * .3));
                if (i > 0) fin(c, 20 + i, i % 2 == 0 ? PACKED : BLUE, at.add(new V(hand * (wide * .5 + .04), 0, 0)), hand * .9, hand * -.6, .5, (.3 + .06 * i) * pop(span(t, 1, 6)) * left, .26);
                if (t < 1) for (int k = 0; k < 6; k++) c.point(Layer.BODY, Paint.moving(ParticleKind.SNOWFLAKE, new V(k % 2 == 0 ? 1 : -1, .5 + .4 * noise(c.seed(), k + i), .6), .14), at);
            }
            if (steps > 0) {
                double stop = pop(span(age, TICKS, TICKS + 5)) * (1 - in(span(age, 24, 33)));
                for (int i = 0; i < 6 && stop > .05; i++) {
                    double a = (i - 2.5) * .42, high = 1.25 - .13 * Math.abs(i - 2.5) + .3 * noise(c.seed(), i + 20);
                    Look ice = age < TICKS + 2 ? SNOW : i % 3 == 0 ? GLASS : i % 3 == 1 ? PACKED : BLUE;
                    blade(c, 30 + i * 2, ice, ice, track.getLast().add(VfxMath.polar(.55, a, -.12)), VfxMath.polar(1.05, a, .75), high * stop, .4, .12, a);
                }
                if (age == TICKS) { wave(c, Layer.IMPACT, ParticleKind.SNOWFLAKE, track.getLast().add(new V(0, .2, .4)), 14, .16); c.soundAt(Layer.IMPACT, track.getLast(), "block.glass.hit", .9f, 1.3f); c.soundAt(Layer.IMPACT, track.getLast(), "block.powder_snow.break", 1f, .9f); }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "item.trident.riptide_1", .35f, 1.7f); c.sound(Layer.BODY, "block.powder_snow.step", .9f, 1.3f); }
            if (age == 24) c.sound(Layer.DECORATION, "block.glass.break", .25f, 1.6f);
        }
    }
    /** The statue bursts: its ice shoots out along the ground as a star that shows exactly how far it reaches. */
    static final class Burst implements Effect {
        private final double radius;
        Burst(double radius) { this.radius = radius; }
        @Override public int duration() { return 28; }
        @Override public void frame(int age, Canvas c) {
            double left = 1 - in(span(age, 15, 26));
            for (int i = 0; i < 10 && left > .04; i++) {
                double a = i * Math.PI / 5, reach = radius * (i % 2 == 0 ? 1 : .66) * out(span(age, 0, 4)) * left;
                Look ice = age < 2 ? SNOW : i % 2 == 0 ? BLUE : PACKED;
                blade(c, i * 2, ice, ice, VfxMath.polar(.15, a, .02), VfxMath.polar(1, a, i % 2 == 0 ? .16 : .42), reach, .55 * (i % 2 == 0 ? 1 : .8), .16, a + Math.PI / 2);
            }
            splinters(c, 24, 20, new V(0, 1, 0), .34, .34, age, .7, 24);
            if (age == 0) {
                burst(c, Layer.IMPACT, ParticleKind.ICE_BLOCK, new V(0, 1, 0), 24, .25); wave(c, Layer.IMPACT, ParticleKind.SNOWFLAKE, new V(0, .15, 0), 24, .26);
                c.sound(Layer.IMPACT, "block.glass.break", 1f, .6f); c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .5f, 1.4f); c.sound(Layer.BODY, "block.amethyst_cluster.break", .8f, .8f);
            }
        }
    }

    // ---- mirrors

    /** Four pointed mirrors circle the caster. A bit in the anchor's phase says that a mirror is broken. */
    static final class Mirrors extends TrackedEffect {
        static final int COUNT = 4;
        /** Ticks the mirrors that are left need to fly together at the end. */
        static final int GATHER = 8;
        private final int[] broken = {-1, -1, -1, -1};
        private V goal;
        Mirrors(Anchor anchor, int ticks) { super(anchor, ticks + 30, GATHER + 2); }
        /** The place, seen from the caster's feet, where the mirrors that are left become a crystal. */
        void gather(V local) { goal = local; }
        private static double angle(int i, int age) { return i * Math.PI * 2 / COUNT + .5 + age * .045; }
        /** Middle of a mirror, seen from the caster's feet. The combat clock sends the answering ray from there. */
        static V place(int i, int age) { return VfxMath.polar(1.4, angle(i, age), .62 + .04 * Math.sin(age * .12 + i * 1.6)); }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < COUNT; i++) {
                Canvas one = c.child(i, V.ZERO, null);
                if ((anchor.phase >> i & 1) != 0) {
                    if (broken[i] < 0) { broken[i] = age; one.soundAt(Layer.IMPACT, place(i, age), "block.glass.break", .9f, 1.2f); burst(one, Layer.IMPACT, ParticleKind.ICE_BLOCK, place(i, age), 10, .16); }
                    int t = age - broken[i];
                    if (t >= 2) splinters(one, 10, 9, place(i, broken[i]), .2, .2, t - 2, .5, 14); else mirror(one, place(i, age), angle(i, age), 1.12, 1, true, age, i);
                    continue;
                }
                double open = pop(span(age, i * 2, 9 + i * 2)), fly = goal == null ? 0 : in(Math.min(1, closing * 1.2)), keep = goal == null ? 1 - closing : 1 - .75 * fly;
                if (open < .05 || keep < .05) continue;
                V at = place(i, age).scale(new V(.4 + .6 * open, 1, .4 + .6 * open));
                if (goal != null) at = at.lerp(goal.add(new V(0, .8, 0)), fly);
                mirror(one, at, angle(i, age) + fly * 5, open * keep, keep, fly > .6, age, i);
                if (age == i * 2 + 1) one.soundAt(Layer.BODY, at, "block.amethyst_block.chime", .8f, 1.1f + i * .15f);
            }
            if (age == 0) c.sound(Layer.BODY, "block.glass.place", .8f, 1.2f);
            if (goal != null && closing >= 1) burst(c, Layer.IMPACT, ParticleKind.SNOWFLAKE, goal.add(new V(0, .8, 0)), 12, .12);
        }
        /** 6 slots. A polished face in a dark frame, with a double glare that keeps sliding across it. */
        private static void mirror(Canvas c, V middle, double angle, double tall, double wide, boolean flash, int age, int i) {
            V out = VfxMath.polar(1, angle, 0), foot = middle.sub(new V(0, .5 * tall, 0));
            blade(c, 0, flash ? SNOW : CLEAR, flash ? SNOW : CLEAR, foot.add(out.mul(.035)).add(new V(0, .06, 0)), V.UP, .88 * tall, .42 * wide, .05, angle);
            blade(c, 2, flash ? SNOW : BLUE, flash ? SNOW : BLUE, foot, V.UP, 1.03 * tall, .56 * wide, .05, angle);
            for (int k = 0; k < 2 && !flash; k++) {
                double sweep = ((age + i * 11) % 44 / 44.0 - .5) * .85 - k * .085, inside = Math.sqrt(Math.max(0, 1 - Math.pow(sweep / .2, 2)));
                if (inside > .2) c.model(4 + k, SNOW, foot.add(new V(0, .44 * tall, 0)).add(out.mul(.065)).add(new V(out.z(), 0, -out.x()).mul(sweep * wide)), new V(k == 0 ? .07 : .03, .56 * inside * tall, .02), Quat.axis(V.UP, angle).mul(Quat.axis(V.FORWARD, -.35)));
            }
        }
    }

    // ---- the cross

    /** Four lances turn into place around the target, draw back and cross in its middle; crystals nearby send one more each. */
    static final class Cross implements Effect {
        static final int STRIKE = 12;
        /** The lances also hurt whoever stands this close. */
        static final double ARM = 2.4; static final int MOST = 5;
        private final Anchor target; private final int hold; private final double width; private final List<V> helpers; private int end;
        Cross(Anchor target, int hold, double width, List<V> helpers) { this.target = target; this.hold = hold; this.width = width; this.helpers = helpers; end = STRIKE + hold; }
        @Override public int duration() { return STRIKE + hold + 20; }
        @Override public double extent() { return 24; }
        @Override public V offset() { return target.offset(); }
        @Override public void frame(int age, Canvas c) {
            int after = age - STRIKE;
            // Nobody left to pin: the lances break at once.
            if (target.ended() && after >= 3) end = Math.min(end, age);
            V middle = new V(0, .85, 0);
            boolean white = after >= 0 && after < 2;
            if (age < end) {
                double wobble = after < 0 ? 0 : Math.sin(after * 2.1) * .12 * Math.exp(-after * .25), swirl = (1 - out(span(age, 0, 8))) * 1.7;
                double away = after >= 0 ? -1.12 : 2.1 + .9 * smooth(span(age, 5, 9)) - 4.12 * in(span(age, 9, STRIKE));
                for (int i = 0; i < 4; i++) {
                    double grown = pop(span(age, i * .7, 6 + i * .7)), a = Math.PI / 4 + i * Math.PI / 2 + swirl, steep = -.73 + wobble * (i % 2 == 0 ? 1 : -1);
                    lance(c, i * 5, white ? SNOW : i % 2 == 0 ? BLUE : PACKED, middle, VfxMath.polar(-.68, a, steep).unit(), away, 3.3 * grown, 1);
                }
                for (int i = 0; i < Math.min(MOST, helpers.size()) && age >= STRIKE - 5; i++) {
                    V from = helpers.get(i), way = middle.sub(from).unit();
                    double far = middle.sub(from).length();
                    lance(c, 20 + i * 5, white ? SNOW : BLUE, middle, way, after >= 0 ? -.55 : (far + .55) * (1 - in(span(age, STRIKE - 5, STRIKE))) - .55, 2.1 * Math.min(1, (age - STRIKE + 6) / 3.0), .8);
                    if (age == STRIKE - 5) c.soundAt(Layer.BODY, from, "block.amethyst_block.chime", .9f, 1.3f + i * .12f);
                }
            }
            // Two cracks on the ground show how far the cross reaches; they flare up with the strike and are gone.
            double arm = 2 * ARM * out(span(age, 0, 8)), thick = after < 0 ? .06 : .3 * (1 - in(span(after, 0, 9)));
            if (thick > .02) for (int i = 0; i < 2; i++) c.model(50 + i, after < 0 ? GLASS : SNOW, new V(0, .03 + i * .004, 0), new V(thick, .03, arm), Quat.axis(V.UP, Math.PI / 4 + i * Math.PI / 2));
            if (age >= end) splinters(c, 70, 26, middle, .24, .2, age - end, .85, 18);
            if (age == 0) c.sound(Layer.WARNING, "block.amethyst_cluster.place", .9f, .7f);
            if (age == 7) c.sound(Layer.WARNING, "item.trident.throw", .5f, 1.5f);
            if (after == 0) {
                burst(c, Layer.IMPACT, ParticleKind.ICE_BLOCK, middle, 18, .2);
                for (int i = 0; i < 4; i++) for (int k = 1; k <= 5; k++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.SNOWFLAKE, VfxMath.polar(.3, Math.PI / 4 + i * Math.PI / 2, 1), .1), VfxMath.polar(ARM * k / 5.0, Math.PI / 4 + i * Math.PI / 2, .1));
                c.sound(Layer.IMPACT, "item.trident.hit", 1f, .9f); c.sound(Layer.IMPACT, "block.glass.break", .9f, .7f);
            }
            if (age == end) c.sound(Layer.BODY, "block.glass.break", .7f, 1.2f);
        }
        /** 5 slots. A long shaft with a cut head; away is how far the point still is from the middle. */
        private static void lance(Canvas c, int slot, Look look, V middle, V way, double away, double length, double thick) {
            if (length < 1.2) return;
            V tip = middle.sub(way.mul(away));
            gem(c, slot, look, look, tip.sub(way.mul(1.1 * thick)), way, 1.1 * thick, .28 * thick, .1 * thick, .4);
            column(c, slot + 4, look == SNOW ? SNOW : PACKED, tip.sub(way.mul(length)), way, length - .85 * thick, .085 * thick, .785);
        }
    }

    // ---- the block of ice

    /** A rough block of ice around the caster with an open window at the height of the eyes. A rising phase means that it was struck. */
    static final class Casing extends TrackedEffect {
        static final int CLOSE = 3;
        private int struck, flare = -9;
        Casing(Anchor anchor, int ticks) { super(anchor, ticks, CLOSE); }
        @Override public V direction() { return V.FORWARD; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase > struck) {
                struck = anchor.phase; flare = age;
                burst(c, Layer.IMPACT, ParticleKind.ICE_BLOCK, new V(0, .9, 0), 8, .16); c.sound(Layer.IMPACT, "block.glass.hit", .9f, .7f);
            }
            if (closing > 0) return;
            boolean white = age < 2 || age - flare < 2; double shiver = age - flare < 5 ? .03 * Math.sin((age - flare) * 2.6) : 0;
            double up = pop(span(age, 0, 5)), lid = pop(span(age, 3, 8));
            // Two hulls askew up to the chin, so that it is hewn and not a cube.
            c.model(0, white ? CLEAR : ICE, new V(shiver, .69 * up, 0), new V(1.56, 1.38 * up, 1.44), Quat.axis(V.UP, .1));
            c.model(1, GLASS, new V(shiver, .6 * up, 0), new V(1.5, 1.2 * up, 1.62), Quat.axis(V.UP, .62));
            for (int i = 0; i < 4; i++) {
                double a = Math.PI / 4 + i * Math.PI / 2 + .1;
                column(c, 2 + i, white ? SNOW : i % 2 == 0 ? PACKED : BLUE, VfxMath.polar(.98, a, 1.2), new V(0, 1, 0), .95 * lid, .2, a + .5);
                blade(c, 6 + i * 2, white ? SNOW : i % 2 == 0 ? BLUE : PACKED, i % 2 == 0 ? BLUE : PACKED, VfxMath.polar(.8, a + .5, -.12), VfxMath.polar(.22, a + .5, 1), (1.25 + .3 * noise(c.seed(), i)) * pop(span(age, 1 + i, 7 + i)), .56, .24, a);
            }
            if (lid > .05) {
                c.model(14, white ? CLEAR : ICE, new V(shiver, 2.22, 0), new V(1.6 * lid, .66 * lid, 1.48 * lid), Quat.axis(V.UP, .1));
                c.model(21, GLASS, new V(shiver, 2.5, 0), new V(1.2 * lid, .7 * lid, 1.26 * lid), Quat.axis(V.UP, .7));
                for (int i = 0; i < 3; i++) blade(c, 15 + i * 2, i == 0 ? BLUE : PACKED, i == 0 ? BLUE : PACKED, VfxMath.polar(.4, i * 2.1 + .4, 2.35), VfxMath.polar(.32, i * 2.1 + .4, 1), (1.15 - .22 * i) * pop(span(age, 5 + i, 11 + i)), .48, .22, i);
            }
            if (age % 5 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.SNOWFLAKE), VfxMath.polar(1.1, noise(c.seed(), age) * 6.28, .3 + noise(c.seed(), age + 1)));
            if (age == 0) { c.sound(Layer.IMPACT, "block.glass.place", 1f, .5f); c.sound(Layer.IMPACT, "entity.player.hurt_freeze", .5f, .6f); c.sound(Layer.BODY, "block.amethyst_cluster.place", .8f, .6f); wave(c, Layer.BODY, ParticleKind.SNOWFLAKE, new V(0, .2, 0), 16, .14); }
        }
    }
    /** Pieces of ice fly from the caster to a friend and close around them. */
    static final class Handed implements Effect {
        private static final int FLIGHT = 5;
        private final V from, to;
        Handed(V from, V to) { this.from = from; this.to = to; }
        @Override public int duration() { return 14; }
        @Override public void frame(int age, Canvas c) {
            V way = to.sub(from), side = way.cross(V.UP).unit();
            for (int i = 0; i < 5; i++) {
                double t = span(age, i * .8, FLIGHT + i * .8);
                if (t <= 0 || t >= 1) continue;
                double bow = Math.sin(Math.PI * t) * (.35 + way.length() * .05); V out = side.mul(Math.cos(i * 1.256)).add(V.UP.mul(Math.sin(i * 1.256) * .7 + .3)), at = from.lerp(to, t).add(out.mul(bow));
                gem(c, i * 4, i % 2 == 0 ? BLUE : PACKED, SNOW, at, from.lerp(to, Math.min(1, t + .1)).add(out.mul(Math.sin(Math.PI * Math.min(1, t + .1)) * (.35 + way.length() * .05))).sub(at), .8, .26, .12, age * .4 + i);
                c.point(Layer.OUTLINE, Paint.of(ParticleKind.SNOWFLAKE), at);
            }
            if (age == 0) { c.soundAt(Layer.IMPACT, from, "block.amethyst_block.chime", .9f, .8f); c.soundAt(Layer.BODY, from, "entity.snowball.throw", .6f, .7f); }
        }
    }
    /** The block bursts open and its frost runs over the ground, as far as it reaches. */
    static final class Thaw implements Effect {
        private final double radius;
        Thaw(double radius) { this.radius = radius; }
        @Override public int duration() { return 24; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 4; i++) {
                double a = Math.PI / 4 + i * Math.PI / 2, fall = in(span(age, 0, 9)), left = 1 - in(span(age, 13, 22)); V out = VfxMath.polar(1, a, 0);
                if (left > .05) c.model(i, age < 2 ? CLEAR : ICE, out.mul(.75 + .95 * fall).add(new V(0, .62 * (1 - fall) + .08, 0)), new V(1.05, 1.24, .16).mul(left), Quat.axis(V.UP.cross(out), 1.5 * fall).mul(Quat.axis(V.UP, a)));
            }
            // Six arms of a snowflake with twigs: as long as the frost reaches.
            double run = out(span(age, 0, 6)), left = 1 - in(span(age, 12, 23)); Look ice = age < 2 ? SNOW : PACKED;
            for (int i = 0; i < 6 && left > .05; i++) {
                double a = i * Math.PI / 3 + .2, far = Math.max(.1, (radius - .5) * run);
                c.model(5 + i, i % 2 == 0 ? ice : SNOW, VfxMath.polar(.5 + far / 2, a, .03 + i * .003), new V(.26 * left, .04, far), Quat.axis(V.UP, a));
                for (int k = 0; k < 2; k++) {
                    double turn = a + (k == 0 ? 1 : -1) * Math.PI / 3.4, twig = radius * .34 * pop(span(age, 3, 9)) * left;
                    if (twig > .05) c.model(11 + i * 2 + k, age < 4 ? SNOW : BLUE, VfxMath.polar(radius * .62, a, .05).add(VfxMath.polar(twig / 2, turn, 0)), new V(.18 * left, .05, twig), Quat.axis(V.UP, turn));
                }
            }
            splinters(c, 30, 16, new V(0, 2.3, 0), .3, .3, age, .62, 22);
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.ICE_BLOCK, new V(0, 1, 0), 20, .22); c.sound(Layer.IMPACT, "block.glass.break", 1f, .7f); c.sound(Layer.BODY, "block.powder_snow.break", 1f, .8f); }
        }
    }

    // ---- time stands still

    /**
     * The hours of a clock stand around the area and one hand steps from hour to hour; every hour that has passed goes dark. The air is grey, snow
     * hangs in it. Whoever is held stands in clear ice, whose cracks grow with what it will pay; full ice is outlined.
     */
    static final class Stasis implements Effect {
        /** Ticks the cold needs from the caster to the edge. */
        static final int SPREAD = 6;
        static final int HOURS = 12, FLAKES = 8;
        private static final Look AIR = Look.sheet(0x38718CA6), SKY = Look.sheet(0x4A5F7890);
        private static final int CAGES = 100, PARTS = 6, ROOM = 20;
        private static final class Cage { final Anchor body; final V at; final double width, height; int born = -1; Cage(Anchor body, V at, double width, double height) { this.body = body; this.at = at; this.width = width; this.height = height; } }
        private static final class Fall { final V at, to; int born = -1; Fall(V at, V to) { this.at = at; this.to = to; } }
        private final double radius; private final int ticks;
        private final List<Cage> cages = new ArrayList<>(); private final List<Fall> drops = new ArrayList<>(), passes = new ArrayList<>();
        private boolean over;
        Stasis(double radius, int ticks) { this.radius = radius; this.ticks = ticks; }
        /** All places are local, with the axes of the world. */
        void close(Anchor body, V at, double width, double height) { cages.add(new Cage(body, at, width, height)); }
        void drop(V at) { if (drops.size() < 24) drops.add(new Fall(at, null)); }
        void pass(V from, V to) { if (passes.size() < 12) passes.add(new Fall(from, to)); }
        void end() { over = true; }
        static V flake(long seed, int i, double radius) { return VfxMath.polar(radius * (.3 + .6 * noise(seed, i + 60)), (i + .7 * noise(seed, i + 70)) * Math.PI * 2 / FLAKES, .7 + 3.6 * noise(seed, i + 80)); }
        @Override public int duration() { return ticks + 4; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public boolean done(int age) { return over; }
        @Override public void frame(int age, Canvas c) {
            if (over) return;
            double grown = out(span(age, 0, SPREAD)), wide = radius * grown, gone = HOURS * span(age, SPREAD, ticks);
            int hour = (int) gone;
            for (int i = 0; i < HOURS; i++) {
                double a = -i * Math.PI * 2 / HOURS, up = pop(span(age, 3 + i % 3, 9 + i % 3)); boolean passed = i < hour, large = i % 3 == 0;
                Look ice = passed ? i % 2 == 0 ? BLUE : PACKED : SNOW;
                double tall = (large ? 3.1 : 1.6) * up * (passed ? .55 : 1);
                if (large) blade(c, 40 + i, ice, ice, VfxMath.polar(radius, a, -.15), VfxMath.polar(.12, a, 1), tall, .95, .4, a);
                else c.model(i, ice, VfxMath.polar(radius, a, tall * .45), new V(.42, tall, .3), Quat.axis(V.UP, a));
            }
            // It steps and quivers, as the hand of a clock does.
            double point = -(hour - 1 + pop(Math.min(1, (gone - hour) * 3))) * Math.PI * 2 / HOURS;
            if (age > SPREAD) { c.model(20, SNOW, VfxMath.polar((radius + 2) / 2, point, .07), new V(.12, .04, radius - 2.4), Quat.axis(V.UP, point)); c.model(21, BLUE, VfxMath.polar(radius - 1.6, point, .09), new V(.5, .05, .5), Quat.axis(V.UP, point + Math.PI / 4)); }
            for (int i = 0; i < 6 && wide > 1.5; i++) { V out = VfxMath.polar(1, i * Math.PI / 3, 0); c.model(22 + i, AIR, out.mul(wide + .3).add(new V(0, 4, 0)), new V(wide * 1.17, 9, 1), Quat.look(out.mul(-1))); }
            if (wide > 1.5) c.model(28, SKY, new V(0, 8.4, 0), new V(wide * 2, wide * 2, 1), Quat.look(new V(0, -1, 0), V.FORWARD));
            for (int i = 0; i < FLAKES; i++) { V at = flake(c.seed(), i, radius); if (at.length() < wide) c.model(30 + i, SNOW, at, new V(.24, .04, .24), Quat.axis(scatter(c.seed(), i), 1 + i)); }
            cages(age, c);
            for (int i = Math.max(0, drops.size() - 6); i < drops.size(); i++) {
                Fall fall = drops.get(i); if (fall.born < 0) { fall.born = age; c.soundAt(Layer.BODY, fall.at, "block.glass.hit", .6f, 1.7f); c.point(Layer.BODY, Paint.of(ParticleKind.SNOWFLAKE), fall.at); }
                int t = age - fall.born; double left = 1 - in(span(t, 14, 22));
                if (left > .05) c.model(60 + i % 6, t < 2 ? SNOW : PACKED, new V(fall.at.x(), Math.max(.08, fall.at.y() - .035 * t * t), fall.at.z()), new V(.14, .14, .5).mul(left), Quat.axis(scatter(c.seed(), i), 1 + Math.min(t, 8) * .15));
            }
            for (int i = 0; i < passes.size(); i++) {
                Fall pass = passes.get(i); if (pass.born < 0) { pass.born = age; c.soundAt(Layer.IMPACT, pass.at, "block.amethyst_block.chime", .9f, 1.5f); }
                double left = 1 - in(span(age - pass.born, 0, 9));
                if (left > .08) c.beam(70 + i, SNOW, pass.at.lerp(pass.to, 1 - left), pass.to, .14 * left);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.bell.resonate", .8f, .5f); c.sound(Layer.IMPACT, "entity.player.hurt_freeze", .8f, .5f); }
            if (age <= SPREAD) circle(c, Layer.OUTLINE, Paint.of(ParticleKind.SNOWFLAKE), new V(0, .3, 0), V.UP, Math.max(1, wide), 32, 0);
            // Nothing else is to be heard but the clock, and toward the end it hurries.
            if (age > SPREAD && (int) (HOURS * span(age - 1, SPREAD, ticks)) != hour) c.sound(Layer.WARNING, "block.note_block.hat", hour >= 9 ? .7f : .45f, hour >= 9 ? 1.8f : hour % 2 == 0 ? 1.2f : .9f);
        }
        /** Up to 6 slots for each, fewer in a crowd. */
        private void cages(int age, Canvas c) {
            cages.removeIf(cage -> cage.body.ended());
            int parts = Math.clamp(ROOM / Math.max(1, cages.size()), 1, PARTS);
            for (int i = 0; i < cages.size() && i < ROOM; i++) {
                Cage cage = cages.get(i);
                if (cage.born < 0) { cage.born = age; if (i < 4) c.soundAt(Layer.IMPACT, cage.at, "block.glass.place", .7f, .8f + .1f * i); }
                int t = age - cage.born, slot = CAGES + i * PARTS; double snap = pop(span(t, 0, 4)), full = cage.body.value, turn = .2 + .5 * noise(c.seed(), i);
                V at = cage.at.add(cage.body.offset()); double w = cage.width + .42, h = cage.height + .2;
                Look hull = t < 2 ? CLEAR : full >= .999 ? GLASS.glow(0xE8FBFF) : GLASS;
                c.model(slot, hull, at.add(new V(0, h * .5 * snap, 0)), new V(w * snap, h * snap, w * snap), Quat.axis(V.UP, turn));
                if (parts > 1) c.model(slot + 1, PACKED, at.add(new V(0, .09, 0)), new V(w * 1.25 * snap, .22, w * 1.25 * snap), Quat.axis(V.UP, turn + .7));
                // One crack on each side of the ice, from the bottom up.
                for (int k = 0; k < parts - 2; k++) {
                    double a = turn + k * Math.PI / 2, open = Math.clamp(full * 2.2 - k * .12, 0, 1); V out = VfxMath.polar(w * .5 + .02, a, 0), side = new V(out.z(), 0, -out.x()).mul(k % 2 == 0 ? .7 : -.7);
                    if (open > .04) { V low = at.add(out).sub(side).add(new V(0, h * .12, 0)); c.beam(slot + 2 + k, SNOW, low, low.lerp(at.add(out).add(side).add(new V(0, h * .92, 0)), open), .035 + .07 * full); }
                }
            }
        }
    }
    /** Time runs on: the grey air breaks like a window, the hours fly apart and the snow falls at last. */
    static final class Onward implements Effect {
        private final double radius; private final int parts;
        Onward(double radius) { this(radius, 12); }
        /** With 4 parts of everything instead of 12, for a demonstration that has fewer models to spend. */
        Onward(double radius, int parts) { this.radius = radius; this.parts = parts; }
        @Override public int duration() { return 40; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 60; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < parts; i++) {
                double a = (i + .5) * Math.PI * 2 / parts, t = Math.max(0, age - 1), high = 1.6 + 4.6 * noise(c.seed(), i), left = 1 - in(span(age, 16, 32)), size = 1.7 + 1.5 * noise(c.seed(), i + 20);
                if (left < .05) continue;
                // Three corners make a splinter of a pane: a blade with a broad cut end.
                V out = VfxMath.polar(1, a, 0), at = out.mul(radius * .92 + .16 * t).add(new V(0, Math.max(.1, high + .05 * t - .016 * t * t), 0));
                blade(c, i * 2, age < 2 ? CLEAR : GLASS, age < 2 ? CLEAR : GLASS, at, scatter(c.seed(), i + 40).add(V.UP).unit(), size * 1.7 * left, size * left, .07, a + t * (.05 + .08 * noise(c.seed(), i + 9)));
            }
            for (int i = 0; i < 12; i += 12 / parts) {
                double a = i * Math.PI / 6, fall = in(span(age, 0, 10)), left = 1 - in(span(age, 14, 26)), tall = i % 3 == 0 ? 2.4 : 1.4; V out = VfxMath.polar(1, a, 0);
                if (left > .05) c.model(24 + i, age < 3 ? SNOW : i % 2 == 0 ? BLUE : PACKED, out.mul(radius + tall * .5 * fall).add(new V(0, tall * .5 * (1 - fall) + .1, 0)), new V(.45, tall, .28).mul(left), Quat.axis(V.UP.cross(out), 1.5 * fall).mul(Quat.axis(V.UP, a)));
            }
            for (int i = 0; i < Math.min(parts, Stasis.FLAKES); i++) { V at = Stasis.flake(c.seed(), i, radius); double y = at.y() - .012 * age * age, left = 1 - in(span(age, 26, 38)); if (left > .1) c.model(36 + i, SNOW, new V(at.x(), Math.max(.04, y), at.z()), new V(.24, .04, .24).mul(left), Quat.axis(scatter(c.seed(), i), 1 + i + (y > .04 ? age * .1 : 0))); }
            if (age == 0) {
                c.shake(16);
                wave(c, Layer.IMPACT, ParticleKind.SNOWFLAKE, new V(0, .3, 0), 48, .5);
                for (int i = 0; i < 40; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.SNOWFLAKE, new V(jitter(c.seed(), i), -.4, jitter(c.seed(), i + 50)), .06), VfxMath.polar(radius * Math.sqrt(noise(c.seed(), i + 100)), i * 2.4, 1 + 4 * noise(c.seed(), i + 150)));
                c.sound(Layer.IMPACT, "block.glass.break", 1f, .5f); c.sound(Layer.IMPACT, "block.glass.break", 1f, .9f); c.sound(Layer.IMPACT, "block.amethyst_cluster.break", 1f, .5f); c.sound(Layer.IMPACT, "item.trident.thunder", .45f, 1.6f);
            }
            if (age == 8) c.sound(Layer.BODY, "block.glass.break", .6f, 1.4f);
        }
    }
}
