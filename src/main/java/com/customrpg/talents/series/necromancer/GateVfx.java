package com.customrpg.talents.series.necromancer;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.necromancer.Bones.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The ultimate: a gate behind the caster, the soldiers it lets out, and how they end. */
final class GateVfx {
    private GateVfx() {}
    /** The doors are open; between two soldiers; between two in a hurry. */
    static final int OPEN = 26, STEP = 24, HURRY = 8;
    /** A thrown bone in the air; from the shutting to the first burst; between two bursts; the souls on their way home. */
    static final int FLY = 7, FUSE = 16, BEAT = 2, HOME = 10;
    /** They leave by the sides of the door, so that nobody walks through the caster. */
    static final double ASIDE = 1.3;
    private static final int TAIL = 34, COME = 12;

    /** Stands at the origin and opens toward +z. When its anchor ends it falls shut and sinks. */
    static final class Gate extends TrackedEffect {
        private final Anchor caster; private final double size; private final int[] times;
        private double clear = 1;
        Gate(Anchor anchor, Anchor caster, double size, int[] times, int open) { super(anchor, open + TAIL + 4, TAIL); this.caster = caster; this.size = size; this.times = times; }
        @Override public double extent() { return 30; }
        @Override protected void draw(int age, double closing, Canvas c) {
            int shut = closing > 0 ? (int) Math.round(closing * TAIL) - 1 : -1;
            double up = .35 * out(span(age, 0, 9)) + .65 * out(span(age, 9, 19)), gone = in(span(shut, 13, TAIL - 1));
            double tremble = age < 19 || gone > 0 ? Math.sin(age * 2.1) * .05 : shut >= 5 && shut < 11 ? Math.sin(age * 3) * .09 : 0;
            // Whoever steps under the arch sees through it.
            V gap = caster.at().sub(anchor.at());
            clear += ((Math.hypot(gap.x(), gap.z()) < 2.8 * size ? 0 : 1) - clear) * .3;
            V base = new V(tremble, -8.2 * (1 - up) - 8.2 * gone, 0);
            if (gone < 1) frame(c, base, age, shut, gone);
            for (int i = 0; i < times.length && shut < 0; i++) {
                int t = age - times[i] + COME;
                if (t >= 0 && t <= COME) comer(c, 40 + i % 2 * 8, new V((i % 2 == 0 ? ASIDE : -ASIDE), 0, -.3 + 1.4 * t / COME), t, RANK[i % RANK.length]);
                if (t == COME) {
                    V sill = new V(0, .3, .9).mul(size);
                    for (int k = 0; k < 10; k++) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL_FLAME, new V(jitter(i, k), .5, 1.6), .16), sill.add(new V((i % 2 == 0 ? ASIDE : -ASIDE) + .5 * jitter(i, k + 20), .8 * noise(i, k + 40), 0).mul(size)));
                    c.soundAt(Layer.BODY, sill, RANK[i % RANK.length] > 1 ? "entity.wither_skeleton.ambient" : "entity.skeleton.ambient", .8f, .6f);
                    c.soundAt(Layer.BODY, sill, "item.armor.equip_chain", .8f, .7f);
                }
            }
            if (age < 19) {
                for (int i = 0; i < 7; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, i % 2 == 0 ? "deepslate" : "soul_soil"), new V(-3.4 + i * 1.13, .15, .9).mul(size));
                debris(c, 70, EARTH, 6, new V(0, .1, .6), .26, .4, age < 9 ? age : age - 9, .45 * (1 - span(age < 9 ? age : age - 8, 6, 11)) + .01);
            }
            if (age == 0) { c.sound(Layer.WARNING, "entity.warden.dig", .8f, .5f); c.sound(Layer.WARNING, "block.bell.resonate", .9f, .5f); }
            if (age == 9) c.sound(Layer.WARNING, "entity.warden.emerge", .5f, .6f);
            if (age == OPEN - 8) { c.sound(Layer.WARNING, "block.iron_door.open", 1f, .5f); c.sound(Layer.WARNING, "entity.wither.ambient", .35f, .5f); }
            if (shut == 5) {
                for (int i = 0; i < 18; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.SOUL_FLAME, new V(jitter(3, i), jitter(4, i) * .5, 1.6), .3), new V(jitter(5, i) * .3, .4 + i * .26, .4).mul(size));
                wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .2, .6), 20, .3);
                c.sound(Layer.IMPACT, "block.iron_door.close", 1f, .5f); c.sound(Layer.IMPACT, "block.bell.use", 1f, .5f);
            }
            if (shut == 13) c.sound(Layer.BODY, "entity.warden.dig", .6f, .6f);
        }
        private void frame(Canvas c, V base, int age, int shut, double gone) {
            for (int side = -1; side <= 1; side += 2) {
                int slot = side < 0 ? 0 : 4;
                block(c, slot, DARK, base, new V(side * 2.65, 2.45, 0), new V(1.05, 5.9, 1.15), Quat.IDENTITY);
                block(c, slot + 1, SLATE, base, new V(side * 2.65, 5.5, 0), new V(1.45, .5, 1.5), Quat.IDENTITY);
                // Two long ribs grip the pillar and bend over whoever steps out.
                bone(c, slot + 2, BONE, at(base, side * 3.5, -.2, .5), at(base, side * 3.9, 3.6, .75), .42 * size);
                bone(c, slot + 3, BONE, at(base, side * 3.9, 3.5, .75), at(base, side * 2.5, 6.9, .9), .34 * size);
            }
            block(c, 8, DARK, base, new V(0, 5.95, 0), new V(6.4, .8, 1.1), Quat.IDENTITY);
            for (int side = -1; side <= 1; side += 2) block(c, side < 0 ? 9 : 10, SLATE, base, new V(side * 1.5, 6.85, 0), new V(3.5, .5, 1), Quat.axis(V.FORWARD, -side * .42));
            double wide = out(span(age, OPEN - 8, OPEN + 3)) * (shut < 0 ? 1 : 1 - in(span(shut, 0, 5))), bite = 0;
            // The skull breathes a soldier out: its jaw drops each time one steps over the sill.
            for (int time : times) bite = Math.max(bite, swell(span(age, time - 8, time + 6)));
            skull(c, 60, BONE, at(base, 0, 6.5, .75), Quat.axis(LEFT, .18), 1.9 * size, shut >= 0 ? .75 * (1 - span(shut, 2, 5)) : .12 + .6 * bite * wide, span(age, 16, 23) * (age % 9 == 0 ? .7 : 1) * (1 - gone));
            // The leaves turn on the inner edges of the pillars.
            for (int side = -1; side <= 1; side += 2) {
                int slot = side < 0 ? 22 : 26;
                Quat turn = Quat.axis(V.UP, side * 1.8 * wide);
                V hinge = new V(side * 2.15, 2.75, .25), leaf = hinge.add(turn.rotate(new V(-side * 1.06, 0, 0)));
                block(c, slot, SLATE, base, leaf, new V(2.1, 5.3, .22), turn);
                for (int bar = 0; bar < 2; bar++) block(c, slot + 1 + bar, BONE, base, leaf.add(turn.rotate(new V(0, 0, .16))).add(new V(0, bar == 0 ? 1.5 : -1.5, 0)), new V(.3, 2, .22), turn.mul(Quat.axis(V.FORWARD, Math.PI / 2)));
            }
            double lit = wide * clear;
            if (lit <= .06) return;
            block(c, 30, VOID, base, new V(0, 2.75, -.5), new V(4.3, 5.4 * Math.min(1, lit * 2), .1), Quat.IDENTITY);
            block(c, 31, EARTH, base, new V(0, 2.75, -.57), new V(4.3, 5.4 * Math.min(1, lit * 2), .05), Quat.IDENTITY);
            for (int i = 0; i < 3; i++) {
                double tall = (1.5 + .4 * Math.sin(age * .35 + i * 2.1) + (i == 1 ? .4 : 0) + 1.5 * bite) * lit;
                block(c, 13 + i, SOUL, base, new V((i - 1) * 1.36, .05 + tall / 2, -.3 + .05 * i), new V(1.5, tall, .34), Quat.IDENTITY);
            }
        }
        private V at(V base, double x, double y, double z) { return base.add(new V(x, y, z)).mul(size); }
        private void block(Canvas c, int slot, Look look, V base, V place, V scale, Quat turn) { c.model(slot, look, base.add(place).mul(size), scale.mul(size), turn); }
        /** 7 slots. Somebody comes up from behind the dark; the real soldier takes over at the sill. */
        private void comer(Canvas c, int slot, V at, int t, int rank) {
            double tall = (rank > 1 ? 1.4 : 1) * Math.min(1, size * 1.3) * (.3 + .7 * out(t / (double) COME)) * clear, step = Math.abs(Math.sin(t * .6)) * .06;
            V feet = at.mul(size).add(new V(0, step, 0));
            Look look = rank > 1 ? DARK : BONE;
            c.model(slot, look, feet.add(new V(0, 1.15 * tall, 0)), new V(.52, .62, .3).mul(tall), Quat.IDENTITY);
            c.model(slot + 1, look, feet.add(new V(0, .45 * tall, 0)), new V(.3, .9, .2).mul(tall), Quat.IDENTITY);
            head(c, slot + 2, look, feet.add(new V(0, 1.68 * tall, .02)), Quat.IDENTITY, .5 * tall, .2);
            bone(c, slot + 6, rank == 1 ? PALE : SLATE, feet.add(new V(-.38 * tall, .8 * tall, .3)), feet.add(new V(-.42 * tall, 1.75 * tall, .5)), .1 * tall);
        }
    }
    /** Who comes, as the series sends them: 0 a sword, 1 a thrower, 2 the captain. */
    private static final int[] RANK = Arrays.stream(NecromancerSeries.RANKS).mapToInt(Enum::ordinal).toArray();

    /** A flame in every soldier's chest, the bones they throw, the holes they dig, and their end. All places are places in the world. */
    static final class Army extends TrackedEffect {
        private static final int LIFE = 14;
        private record Man(Anchor at, boolean captain) {}
        private static final class Event {
            final V from; final Anchor to; final double size; final boolean big; int born = -1;
            Event(V from, Anchor to, double size, boolean big) { this.from = from; this.to = to; this.size = size; this.big = big; }
            int age(int now) { if (born < 0) born = now; return now - born; }
        }
        private final List<Man> men = new ArrayList<>();
        private final List<Event> bones = new ArrayList<>(), holes = new ArrayList<>(), bursts = new ArrayList<>();
        private boolean hot, home; private int hotSince = -1, homeSince = -1, burst;
        private V end;
        Army(Anchor caster, int duration) { super(caster, duration, 6); }
        void enlist(Anchor at, boolean captain) { men.add(new Man(at, captain)); }
        void hurl(V from, Anchor to, boolean skull) { bones.add(new Event(from, to, 1, skull)); }
        void dig(V at) { holes.add(new Event(at, null, 1, false)); }
        void burst(V at, double radius, boolean captain) { bursts.add(new Event(at, null, radius, captain)); end = at; }
        void heat() { hot = true; }
        void home() { home = true; }
        void end() { anchor.end(); }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        private V local(V world) { return world.sub(anchor.at()); }
        private static boolean near(V at) { return at.length() < 27; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (hot && hotSince < 0) hotSince = age;
            double heat = hotSince < 0 ? 0 : span(age, hotSince, hotSince + FUSE);
            for (int i = 0; i < men.size(); i++) {
                Man man = men.get(i);
                V at = local(man.at.at());
                if (man.at.ended() || !near(at)) continue;
                double beat = heat > 0 ? .5 * heat * (1 + .3 * Math.sin(age * 1.7 + i)) : 0;
                flame(c, i, at.add(new V(0, man.captain ? 1.35 : .95, 0)), (man.captain ? .8 : .5) + beat, age * .2 + i);
                if (man.captain) {
                    // The captain carries the colours, high enough to be found in any crowd.
                    V foot = at.add(new V(0, 1.6, -.3)), top = foot.add(new V(0, 2.5, 0));
                    bone(c, 14, BONE, foot, top, .13);
                    Quat hang = Quat.axis(V.UP, Math.sin(age * .06) * .8).mul(Quat.axis(LEFT, .12 * Math.sin(age * .17)));
                    c.model(15, Look.block("cyan_wool"), top.add(hang.rotate(new V(.5, -.45, 0))), new V(.9, .85, .06), hang);
                    c.model(16, BONE, top.add(hang.rotate(new V(.5, -.42, 0))), new V(.34, .34, .1), hang.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
                }
                if (heat > 0 && age % 3 == i % 3) c.point(Layer.WARNING, Paint.moving(ParticleKind.SOUL_FLAME, V.UP, .06), at.add(new V(0, 1.7, 0)));
            }
            fly(age, c); dig(age, c); burst(age, c);
            if (home && homeSince < 0 && end != null) homeSince = age;
            if (homeSince >= 0) for (int i = 0; i < NecromancerSeries.FLAMES; i++) {
                double t = in(span(age - homeSince, i * .4, HOME));
                if (t >= 1) continue;
                V goal = VfxMath.polar(1.3, i * Math.PI / 3, .7), from = local(end).add(new V(0, .8, 0));
                V side = VfxMath.polar(2.4, i * Math.PI / 3 + age * .1, 1.5);
                V at = from.lerp(goal, t).add(side.mul(swell(t)));
                flame(c, 100 + i, at, .8, age * .4 + i);
                if (age % 2 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SOUL), at);
                if (i == 0 && age == homeSince) c.sound(Layer.BODY, "particle.soul_escape", 1f, .7f);
            }
        }
        private void fly(int age, Canvas c) {
            bones.removeIf(bone -> bone.age(age) > FLY);
            for (int i = 0; i < Math.min(bones.size(), 8); i++) {
                Event one = bones.get(i);
                double t = span(one.age(age), 0, FLY);
                V a = local(one.from), b = local(one.to.at()), at = a.lerp(b, t).add(new V(0, (one.big ? 1.4 : .6) * swell(t), 0));
                if (!near(at)) continue;
                int slot = 20 + i * 5;
                if (one.big) { head(c, slot, BONE, at, Quat.look(b.sub(a).length() < .1 ? V.FORWARD : b.sub(a)), .62, .7); flame(c, slot + 4, at.sub(new V(0, .1, 0)), .9, age * .4); }
                else { V turn = VfxMath.rotate(V.UP, new V(b.z() - a.z(), 0, a.x() - b.x()).add(new V(.001, 0, 0)).unit(), one.age(age) * 1.3).mul(.36); bone(c, slot, BONE, at.sub(turn), at.add(turn), .16); }
                c.point(Layer.BODY, Paint.of(ParticleKind.SOUL_FLAME), at);
                if (one.age(age) == 0) c.soundAt(Layer.BODY, a, one.big ? "entity.vex.charge" : "entity.snowball.throw", .6f, .6f);
                if (one.age(age) == FLY && !one.big) { for (int k = 0; k < 6; k++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "bone_block"), b); c.soundAt(Layer.IMPACT, b, "block.bone_block.break", .7f, 1.2f); }
            }
        }
        private void dig(int age, Canvas c) {
            holes.removeIf(hole -> hole.age(age) > 10);
            for (int i = 0; i < Math.min(holes.size(), 4); i++) {
                Event one = holes.get(i);
                V at = local(one.from);
                int t = one.age(age);
                if (!near(at)) continue;
                double size = pop(span(t, 0, 4)) * (1 - in(span(t, 5, 10)));
                if (size > .03) c.model(110 + i, EARTH, at.add(new V(0, .06, 0)), new V(1.2, .34, 1.1).mul(size), Quat.axis(V.UP, i + 1));
                if (t < 3) for (int k = 0; k < 6; k++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "soul_soil"), at.add(VfxMath.polar(.4, k + t, .3)));
                if (t == 0) c.soundAt(Layer.BODY, at, "block.rooted_dirt.break", .9f, .6f);
            }
        }
        private void burst(int age, Canvas c) {
            for (Event one : bursts) one.age(age);
            burst += (int) bursts.stream().filter(one -> age - one.born >= LIFE).count();
            bursts.removeIf(one -> age - one.born >= LIFE);
            for (int n = 0; n < Math.min(bursts.size(), 8); n++) {
                Event one = bursts.get(n);
                int b = age - one.born, seed = burst + n, slot = 200 + seed % 9 * 6;
                V at = local(one.from), heart = at.add(new V(0, one.big ? 1.4 : 1, 0));
                if (!near(at)) continue;
                double grow = out(span(b, 0, 4)), gone = in(span(b, 6, LIFE)), land = in(span(b, 4, 9));
                for (int i = 0; i < 4; i++) {
                    double a = i * Math.PI / 2 + seed * .7 + .4 * jitter(seed, i), far = one.size * (.7 + .3 * noise(seed, i + 9)) * grow, high = (1.1 + 1.5 * noise(seed, i + 20)) * (1 - land);
                    V tip = at.add(VfxMath.polar(far, a, .1 + high)), tail = at.add(VfxMath.polar(far * .4, a, .1 + .7 * high));
                    bone(c, slot + i, i == 1 ? PALE : BONE, tail.lerp(tip, gone * .8), tip.sub(new V(0, gone * .4, 0)), (one.big ? .36 : .24) * (1 - gone * .7));
                }
                double flash = 1 - span(b, 0, 5);
                if (flash > 0) c.model(slot + 4, LIGHT, heart, (one.big ? 1.9 : 1) * flash, Quat.axis(new V(.3, 1, 1), seed + b));
                flame(c, slot + 5, at, (one.big ? 4.6 : 2.6) * out(span(b, 0, 3)) * (1 - span(b, 3, LIFE)), b * .12);
                if (b > 0) continue;
                VfxShapes.burst(c, Layer.IMPACT, ParticleKind.SOUL_FLAME, heart, one.big ? 26 : 10, one.big ? .3 : .2);
                for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "bone_block"), heart.add(scatter(seed, i).mul(.6)));
                c.soundAt(Layer.IMPACT, at, "block.bone_block.break", .9f, .5f + seed % 9 * .05f); c.soundAt(Layer.IMPACT, at, "entity.generic.explode", .4f, 1.5f - seed % 9 * .06f);
                if (!one.big) continue;
                c.shake(12);
                circle(c, Layer.OUTLINE, Paint.of(ParticleKind.SOUL_FLAME), at.add(new V(0, .15, 0)), V.UP, one.size, 30, 0);
                wave(c, Layer.IMPACT, ParticleKind.CLOUD, at.add(new V(0, .2, 0)), 24, .35);
                c.soundAt(Layer.IMPACT, at, "entity.warden.attack_impact", 1f, .5f); c.soundAt(Layer.IMPACT, at, "entity.wither_skeleton.death", .9f, .5f); c.soundAt(Layer.IMPACT, at, "block.bell.use", .8f, .5f);
            }
        }
    }

    // ---- the demonstration: no real soldiers there, so four made of blocks walk the road

    private static final int[] SHOWN = {OPEN, OPEN + COME + 1, OPEN + 2 * COME + 2, OPEN + 3 * COME + 3};
    private static final int SHUT = 124;
    static Effect demonstration() {
        Anchor gate = new Anchor(new V(0, 0, 7)), caster = new Anchor(new V(0, 0, 3)).turn(V.FORWARD), prey = new Anchor(new V(0, 1, -1.5));
        Army army = new Army(caster, SHUT + 60);
        List<Anchor> men = new ArrayList<>();
        for (int i = 0; i < SHOWN.length; i++) men.add(new Anchor(road(i, 0)).turn(new V(0, 0, -1)));
        return Timeline.of(SHUT + 62).each(t -> {
            for (int i = 0; i < men.size(); i++) {
                Anchor man = men.get(i);
                int walked = t - SHOWN[i], end = SHUT + FUSE + i * 3;
                if (walked < 0 || t > end) continue;
                if (walked == 0) army.enlist(man, RANK[i] == 2);
                man.move(road(i, walked)); man.phase = walked; man.value = t >= SHUT ? 1 : 0;
                if (RANK[i] == 1 && walked > 24 && walked % 22 == 0 && t < SHUT) army.hurl(man.at().add(new V(0, 1.7, 0)), prey, false);
                if (t == end) { man.end(); army.burst(man.at(), RANK[i] == 2 ? 3.6 : 2.6, RANK[i] == 2); }
            }
            if (t == SHUT) { gate.end(); army.heat(); }
            if (t == SHUT + FUSE + 9 + FLY) army.home();
        }).add(0, new Gate(gate, caster, 1, SHOWN, SHUT + 60), new V(0, 0, 7), new V(0, 0, -1)).add(0, army, new V(0, 0, 3)).add(0, new Parade(men));
    }
    /** From the gate around the caster to the enemy. */
    private static V road(int i, int walked) {
        double side = i % 2 == 0 ? -1 : 1, t = smooth(Math.min(1, walked / 34.0)), wide = RANK[i] == 1 ? 3 : 1.5 + .25 * i;
        V goal = RANK[i] == 1 ? new V(side * 3, 0, 1.5) : VfxMath.polar(1.5, side * (.6 + i * .4), 0).add(new V(0, 0, -1.5));
        return VfxMath.bezier(new V(side * -ASIDE, 0, 5.9), new V(side * wide, 0, 4.5), new V(side * wide * 1.2, 0, 1.5), goal, t);
    }
    private static final class Parade implements Effect {
        private final List<Anchor> men;
        Parade(List<Anchor> men) { this.men = men; }
        @Override public int duration() { return SHUT + 50; }
        @Override public double extent() { return 30; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < men.size(); i++) if (age > SHOWN[i] && !men.get(i).ended()) figure(c, i * 6, men.get(i), RANK[i], i);
        }
        /** 6 slots, so that four of them and the gate fit on one stage. */
        private void figure(Canvas c, int slot, Anchor man, int rank, int i) {
            double tall = rank == 2 ? 1.4 : 1, going = 1 - span(man.phase, 30, 36), swing = Math.sin(man.phase * .55) * .5 * going, chop = going > 0 ? 0 : swell((man.phase + i * 5) % 20 / 9.0);
            Look look = rank == 2 ? DARK : BONE, steel = Look.block(rank == 2 ? "netherite_block" : "iron_block");
            Quat turn = Quat.look(new V(rank == 1 ? 0 : -man.at().x() * .5, 0, -1));
            V feet = man.at(), hip = feet.add(new V(0, .8 * tall, 0)), neck = feet.add(new V(0, 1.45 * tall, 0)), hand = neck.add(turn.rotate(new V(-.42, -.45 + .7 * chop, .4).mul(tall)));
            c.model(slot, rank == 1 ? look : steel, hip.lerp(neck, .55), new V(.6, .72, .34).mul(tall), turn);
            c.model(slot + 1, rank == 2 ? Look.block("gold_block") : rank == 1 ? look : steel, neck.add(new V(0, .3 * tall, 0)), new V(.5, .5, .5).mul(tall), turn);
            c.model(slot + 2, VOID, neck.add(turn.rotate(new V(0, .27, .25).mul(tall))), new V(.36, .14, .06).mul(tall), turn);
            for (int side = -1; side <= 1; side += 2) bone(c, slot + (side < 0 ? 3 : 4), look, hip.add(turn.rotate(new V(side * .15 * tall, 0, 0))), feet.add(turn.rotate(new V(side * .17 * tall, .05, side * swing))), .17 * tall);
            bone(c, slot + 5, rank == 1 ? PALE : steel, hand, hand.add(turn.rotate(new V(0, 1 - .6 * chop, .25 + .75 * chop).mul(tall))), (rank == 2 ? .2 : .13) * tall);
        }
    }
}
