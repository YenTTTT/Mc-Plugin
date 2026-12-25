package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Wind one can see, leaves one can stand on, and debts nobody has forgotten. */
final class ElfVfx {
    private ElfVfx() {}
    private static final Look WIND = Look.block("white_stained_glass"), GREEN_WIND = Look.block("lime_stained_glass"), LEAVES = Look.block("azalea_leaves"), BLOSSOM = Look.block("flowering_azalea_leaves");
    private static final int LEAF = 0x8DBF4D;

    /** One slot per step. A flat band of air that stands upright along its way. */
    private static void ribbon(Canvas c, int slot, Look look, List<V> points, double tall) {
        for (int i = 1; i < points.size(); i++) {
            V from = points.get(i - 1), to = points.get(i), way = to.sub(from);
            double thick = tall * Math.sin(Math.PI * (i - .5) / (points.size() - 1));
            if (way.length() > .01 && thick > .01) c.model(slot + i - 1, look, from.lerp(to, .5), new V(.025, thick, way.length() * 1.06), Quat.look(way));
        }
    }
    /** Two bands of wind wound around the legs, with leaves drifting against them. */
    static final class Breeze extends TrackedEffect {
        Breeze(Anchor anchor, int ticks) { super(anchor, ticks, 8); }
        @Override public int sampleBudget() { return 80; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double wide = 1 + 2.6 * (1 - out(span(age, 0, 10))) + 2 * closing, thick = .36 * out(span(age, 0, 4)) * (1 - closing);
            for (int band = 0; band < 2; band++) {
                double turn = age * .38 + band * Math.PI;
                ribbon(c, band * 5, band == 0 ? WIND : GREEN_WIND, VfxMath.curve(t -> VfxMath.polar((.66 + .26 * t) * wide, turn - t * 3.2, .12 + t * 1.05), 6), thick);
            }
            for (int i = 0; i < 6; i++) {
                double a = -age * (.17 + .02 * i) + i * 1.7, size = (.17 + .06 * noise(c.seed(), i)) * (1 - closing) * out(span(age, 3, 9));
                if (size > .01) c.model(10 + i, i % 2 == 0 ? LEAVES : BLOSSOM, VfxMath.polar(1.02 * wide, a, .2 + .19 * i + .1 * Math.sin(age * .2 + i)), size, Quat.axis(new V(1, .6, .3), age * .25 + i));
            }
            if (age < 10) gather(c, Layer.OUTLINE, 0xDFF5D0, new V(0, .6, 0), 2.6, 5, age, 8);
            if (age % 4 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.LEAF, LEAF), VfxMath.polar(.8, age * .5, .9));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.breeze.inhale", .9f, 1.2f); c.sound(Layer.BODY, "block.azalea_leaves.place", 1f, .8f); }
            if (age == 9) c.sound(Layer.IMPACT, "entity.breeze.wind_burst", .5f, 1.5f);
        }
    }
    /** Leaves that turn around an arrow like a thread around a screw. */
    static final class LeafTrail extends TrackedEffect {
        LeafTrail(Anchor anchor) { super(anchor, 44, 4); }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = (1 - closing) * out(span(age, 0, 3));
            ribbon(c, 0, GREEN_WIND, VfxMath.curve(t -> VfxMath.polar(1, 0, 0).mul(-.1 - 2.3 * t).add(new V(Math.cos(age * 1.1 - t * 7) * (.1 + .24 * t), Math.sin(age * 1.1 - t * 7) * (.1 + .24 * t), 0)), 7), .34 * size);
            for (int i = 0; i < 4; i++) {
                double a = age * 1.1 - i * 1.5 + 1.6, r = .16 + .07 * i;
                if (size > .05) c.model(10 + i, i == 1 ? BLOSSOM : LEAVES, new V(Math.cos(a) * r, Math.sin(a) * r, -.25 - i * .5), (.3 - .04 * i) * size, Quat.axis(new V(1, .3, .6), age * .7 + i));
            }
            c.point(Layer.OUTLINE, Paint.of(ParticleKind.LEAF, LEAF), new V(0, 0, -.6));
            if (age == 0) c.sound(Layer.BODY, "entity.breeze.shoot", .35f, 1.7f);
        }
    }

    private static final Look GREEN = Look.block("lime_wool"), RIB = Look.block("green_concrete"), WOOD = Look.block("stripped_spruce_log"), STRING = Look.block("white_concrete"), SHAFT = Look.block("stripped_birch_log");

    // ---- the trait

    /** A small leaf over the head of a debtor. It jumps whenever he runs up something new. */
    static void debt(Canvas c, MarkField.Spot spot, int age) {
        double jump = swell(span(spot.since, 0, 8)), size = .3 * pop(span(spot.since, 0, 5)) * Math.min(1, spot.left * 12); if (size < .02) return;
        V at = new V(0, spot.height + .42 + .25 * jump + .04 * Math.sin(age * .12), 0); Quat turn = Quat.axis(V.UP, age * .07 + jump * 3).mul(Quat.axis(V.FORWARD, .35));
        c.model(0, GREEN, at, new V(.62, .62, .1).mul(size), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4))); c.model(1, GREEN, at.add(turn.rotate(new V(0, .36, 0).mul(size))), new V(.36, .36, .1).mul(size), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
        c.model(2, RIB, at.sub(turn.rotate(new V(0, .12, 0).mul(size))), new V(.08, 1.35, .14).mul(size), turn);
        if (spot.since == 0) c.sound(Layer.BODY, "item.book.page_turn", .45f, 1.5f);
    }

    // ---- leaves

    /** Half the width of the big leaf from its stem to its tip. */
    private static final double[] WIDTH = {.34, .72, .86, .74, .46, .2};
    /** It gives under the foot, snaps back, and sails down. The way is where it throws, in its own space. One that lies on the ground does not sink. */
    static final class Leaf implements Effect {
        private static final int SNAP = 3;
        private final V way; private final boolean lies;
        Leaf(V way, boolean lies) { this.way = way; this.lies = lies; }
        @Override public int duration() { return 32; }
        @Override public void frame(int age, Canvas c) {
            double size = pop(span(age, 0, 2)) * (1 - in(span(age, 20, 32))), bend = age < SNAP ? -.34 * span(age, 0, SNAP) : .5 * Math.exp(-(age - SNAP) / 4.0) * Math.cos((age - SNAP) * 1.1), loose = smooth(span(age, 8, 20)); if (size < .03) return;
            Quat turn = Quat.stand(V.UP.lerp(way, .55 * (1 - loose)).add(new V(0, .3, 0)).unit()).mul(Quat.axis(V.FORWARD, loose * .5 * Math.sin(age * .4))).mul(Quat.axis(V.UP, loose * .7));
            V foot = way.mul(-.15).add(new V(loose * .4 * Math.sin(age * .3), lies ? .16 : -.12 - .055 * Math.max(0, age - 9), 0)), before = null;
            for (int i = 0; i < WIDTH.length; i++) {
                double z = -.62 + .27 * i, y = bend * (z * z * 1.6 - .1); V at = foot.add(turn.rotate(new V(0, y, z).mul(size * 1.15)));
                c.model(i, GREEN, at, new V(WIDTH[i] * 1.5, .05, .29).mul(size * 1.15), turn.mul(Quat.axis(LEFT, -bend * z * 2.2)));
                if (before != null) c.beam(6 + i, RIB, before.add(turn.rotate(new V(0, .035, 0))), at.add(turn.rotate(new V(0, .035, 0))), .07 * size);
                before = at;
            }
            debris(c, 14, LEAVES, 5, foot, .13, .16, age - SNAP, age < SNAP ? .001 : .2 * (1 - span(age, 14, 24)));
            if (age == 0) { c.sound(Layer.WARNING, "block.big_dripleaf.tilt_down", 1f, 1.1f); c.sound(Layer.WARNING, "block.azalea_leaves.step", 1f, .8f); }
            if (age < SNAP || age > SNAP + 9) return;
            double run = out(span(age, SNAP, SNAP + 9));
            for (int i = 0; i < 2; i++) { double turned = i * Math.PI; ribbon(c, 20 + i * 5, i == 0 ? WIND : GREEN_WIND, VfxMath.curve(t -> V.UP.lerp(way, .7).mul(2.2 * run * t).add(VfxMath.polar(.75 * (1 - .5 * t), turned + t * 3 + run * 2, 0)), 6), .3 * swell(run)); }
            if (age != SNAP) return;
            circle(c, Layer.IMPACT, Paint.of(ParticleKind.LEAF, LEAF), foot, V.UP.lerp(way, .5), .9, 14, 0); burst(c, Layer.OUTLINE, ParticleKind.CLOUD, foot, 6, .1);
            c.sound(Layer.IMPACT, "block.big_dripleaf.tilt_up", 1f, 1.3f); c.sound(Layer.IMPACT, "entity.breeze.jump", .8f, 1.2f);
        }
    }
    /** As many small leaves run around his ankles as he has steps left. They are gone when he stands again. */
    static final class Ankles extends TrackedEffect {
        Ankles(Anchor anchor, int ticks) { super(anchor, ticks, 6); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase > 0) return;
            for (int i = 0; i < Math.round(anchor.value); i++) {
                double a = age * .32 + i * Math.PI * 2 / 3; Quat turn = Quat.axis(V.UP, a).mul(Quat.axis(LEFT, -.5));
                V at = VfxMath.polar(.62, a, .12 + .06 * Math.sin(age * .4 + i)); double size = .3 * out(span(age, 2, 8)) * (1 - closing); if (size < .02) continue;
                c.model(i * 2, GREEN, at, new V(.62, .1, .62).mul(size), turn.mul(Quat.axis(V.UP, Math.PI / 4))); c.model(i * 2 + 1, RIB, at, new V(.1, .15, 1.2).mul(size), turn);
            }
        }
    }
    /** A cushion of leaves under his feet. */
    static final class Landed implements Effect {
        @Override public int duration() { return 18; }
        @Override public void frame(int age, Canvas c) {
            double wide = .5 + 1.2 * out(span(age, 0, 9)), size = .34 * (1 - in(span(age, 6, 18))); if (size < .02) return;
            for (int i = 0; i < 9; i++) c.model(i, i % 3 == 0 ? BLOSSOM : LEAVES, VfxMath.polar(wide * (.8 + .2 * noise(c.seed(), i)), i * Math.PI * 2 / 9 + age * .06, .12 + .35 * swell(span(age, 0, 14)) * noise(c.seed(), i + 20)), size, Quat.axis(new V(1, .4, .2), i + age * .2));
            if (age == 0) { circle(c, Layer.IMPACT, Paint.of(ParticleKind.LEAF, LEAF), new V(0, .3, 0), V.UP, .8, 10, 0); c.sound(Layer.IMPACT, "block.azalea_leaves.break", 1f, .8f); c.sound(Layer.IMPACT, "entity.breeze.land", .5f, 1.4f); }
        }
    }

    // ---- the ledger

    /** From every place where he was hit a ghost of him shoots; whatever the way, the arrows arrive together. Places are in the world. */
    static final class Ghosts implements Effect {
        static final int LOOSE = 10, HIT = 16;
        private static final int EACH = 11;
        private final List<V> places; private final Anchor goal; private final Frame frame; private final double height;
        Ghosts(V origin, V look, List<V> world, Anchor goal, double height) { frame = Frame.facing(origin, look, 0); places = world.stream().map(frame::local).toList(); this.goal = goal; this.height = height; }
        @Override public int duration() { return HIT + 14; }
        @Override public int modelBudget() { return 64; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            V chest = frame.local(goal.at()).add(new V(0, height * .6, 0));
            for (int i = 0; i < places.size(); i++) ghost(c, i * EACH, i, places.get(i), chest, age);
            if (age == 0) { c.sound(Layer.WARNING, "item.book.page_turn", 1f, .7f); c.sound(Layer.WARNING, "entity.evoker.prepare_summon", .3f, 1.7f); }
            if (age == 4) c.sound(Layer.BODY, "item.crossbow.loading_middle", .8f, .8f);
            if (age == LOOSE) { c.sound(Layer.IMPACT, "entity.arrow.shoot", 1f, .8f); if (places.size() > 1) c.sound(Layer.IMPACT, "entity.arrow.shoot", .8f, 1.15f); }
        }
        /** 11 slots: head, ears, body, arm, bow, string, arrow. */
        private static void ghost(Canvas c, int slot, int i, V foot, V chest, int age) {
            double here = out(span(age, i * .6, 5 + i * .6)) * (1 - in(span(age, LOOSE + 4 + i, LOOSE + 12 + i)));
            V look = chest.sub(foot.add(new V(0, 1.4, 0))), flat = new V(look.x(), 0, look.z()); Quat turn = Quat.look(flat.length() < .1 ? V.FORWARD : flat), aim = Quat.look(look);
            V eyes = foot.add(new V(0, 1.4 + .3 * (1 - here), 0)); double drawn = age < LOOSE ? smooth(span(age, 3, LOOSE - 1)) : 0;
            if (here > .03) {
                c.model(slot, WIND, eyes.add(new V(0, .2, 0)), .42 * here, turn); c.model(slot + 1, GREEN_WIND, eyes.add(new V(0, -.45, 0)), new V(.46 * here, .95 * here, .24), turn);
                for (int s = -1; s <= 1; s += 2) column(c, slot + (s < 0 ? 2 : 3), WIND, eyes.add(turn.rotate(side(s, .2, .2, 0))), turn.rotate(side(s, .8, .45, -.35)), .3 * here, .07, 0);
                V hand = eyes.add(aim.rotate(new V(0, -.05, .72 * here))), nock = hand.sub(aim.rotate(new V(0, 0, .12 + .42 * drawn))), top = aim.rotate(new V(0, .62, -.2 - .1 * drawn).mul(here)), low = aim.rotate(new V(0, -.62, -.2 - .1 * drawn).mul(here));
                c.beam(slot + 4, WIND, eyes.add(new V(0, -.1, 0)), hand, .12 * here);
                c.beam(slot + 5, WOOD, hand, hand.add(top), .08); c.beam(slot + 6, WOOD, hand, hand.add(low), .08); c.beam(slot + 7, STRING, hand.add(top), nock, .025); c.beam(slot + 8, STRING, hand.add(low), nock, .025);
                if (age == 0) for (int j = 0; j < 4; j++) c.point(Layer.BODY, Paint.of(ParticleKind.LEAF, LEAF), foot.add(new V(jitter(c.seed(), i * 9 + j) * .4, .4 + j * .35, 0)));
            }
            double far = span(age, LOOSE, HIT); if (age < 2 || age > HIT) return;
            V from = eyes.add(aim.rotate(new V(0, -.05, .8 - .4 * drawn))), high = new V(0, .05 * look.length(), 0), at = from.lerp(chest, far).add(high.mul(swell(far))), soon = from.lerp(chest, far + .05).add(high.mul(Math.sin(Math.PI * (far + .05)))), way = age < LOOSE ? aim.rotate(V.FORWARD) : soon.sub(at).unit();
            c.beam(slot + 9, SHAFT, at.sub(way.mul(.45)), at.add(way.mul(.4)), .06); c.model(slot + 10, GREEN, at.sub(way.mul(.42)), new V(.2, .035, .28), Quat.look(way).mul(Quat.axis(V.FORWARD, age * .5)));
            if (far > 0) c.line(Layer.BODY, Paint.dust(0xDFF5D0, .8f), at, at.sub(way.mul(Math.min(2.5, look.length() / 6))), 5);
        }
    }
    /** Strokes over his head, one for every debt. With the arrows comes the line through them. */
    static final class Tally extends TrackedEffect {
        private static final int HOLD = 14;
        private final int strokes; private final double height, large;
        /** It is written larger over somebody far away. */
        Tally(Anchor debtor, int strokes, double height, double distance) { super(debtor, Ghosts.HIT + HOLD + 8, 8); this.strokes = strokes; this.height = height; large = Math.clamp(.7 + .07 * distance, 1, 2.3); }
        @Override protected void draw(int age, double closing, Canvas c) {
            V middle = new V(0, height + .65 + .32 * large, 0); double struck = out(span(age, Ghosts.HIT, Ghosts.HIT + 3)), beat = large * (1 + .25 * swell(span(age, Ghosts.HIT, Ghosts.HIT + 5))), gone = in(closing);
            for (int i = 0; i < strokes; i++) {
                double size = pop(span(age, 1 + i * 1.6, 4 + i * 1.6)) * beat * (1 - gone); if (size < .04) continue;
                c.model(i, SHAFT, middle.add(new V((i - (strokes - 1) / 2.0) * .21 * beat, -gone * (.4 + .2 * i), 0)), new V(.075 * large, .52 * size, .06 * large), Quat.axis(V.FORWARD, .08 * jitter(c.seed(), i) + gone * jitter(c.seed(), i + 9)));
                if (age == 2 + (int) (i * 1.6)) c.sound(Layer.DECORATION, "ui.cartography_table.take_result", .4f, 1.1f + .12f * i);
            }
            double half = (.16 + strokes * .11) * beat;
            if (struck > .05 && gone < .9) c.beam(5, GREEN, middle.add(new V(-half, -.17 * large, .06 * large)), middle.add(new V(-half + 2 * half * struck, (-.17 + .34 * struck) * large, .06 * large)), .1 * large * (1 - gone));
            if (age != Ghosts.HIT) return;
            V chest = new V(0, height * .6, 0); burst(c, Layer.IMPACT, ParticleKind.CRIT, chest, 6 + 4 * strokes, .45); circle(c, Layer.OUTLINE, Paint.of(ParticleKind.LEAF, LEAF), chest, V.FORWARD, .7, 10, 0);
            c.sound(Layer.IMPACT, "entity.arrow.hit", 1f, .8f); c.sound(Layer.IMPACT, "entity.player.attack.crit", .5f + .1f * strokes, .8f); c.sound(Layer.IMPACT, "block.bell.use", .15f * strokes, 1.6f);
        }
    }

    // ---- demonstrations

    static Timeline scene(String skill) {
        Anchor hero = new Anchor(V.ZERO);
        return switch (skill) {
            case "elf_wind" -> {
                Anchor one = new Anchor(new V(0, 1.5, .6)), two = new Anchor(new V(0, 1.5, .6));
                yield Timeline.of(90).each(age -> { if (age >= 30) one.move(new V(0, 1.5, .6 + (age - 30) * .9)); if (age >= 52) two.move(new V(0, 1.5, .6 + (age - 52) * .9)); if (age == 46) one.end(); if (age == 68) two.end(); })
                        .add(0, new Statue(hero, 90)).add(0, new Breeze(hero, 86)).add(30, new LeafTrail(one), new V(0, 1.5, .6)).add(52, new LeafTrail(two), new V(0, 1.5, .6));
            }
            case "elf_leaves" -> {
                V[] ways = {V.UP, new V(.75, .45, .45), new V(-.9, .3, .3), new V(.3, .2, -.93)}; int[] at = {0, 16, 30, 44}; double[] speed = {.3, .22, .22, .2}; V[] spots = new V[4]; V place = V.ZERO; double rise = 0; int next = 0;
                List<V> path = new ArrayList<>(); V drift = V.ZERO;
                for (int age = 0; age < 110; age++) {
                    if (next < 4 && age == at[next]) { spots[next] = place; drift = next == 0 ? new V(0, 0, .03) : ways[next].mul(.16); rise = speed[next]; next++; }
                    rise -= .022; place = place.add(drift).add(new V(0, Math.max(rise, -.25), 0)); if (place.y() <= 0) { place = new V(place.x(), 0, place.z()); drift = V.ZERO; }
                    path.add(place);
                }
                int down = 45; while (path.get(down).y() > 0) down++;
                int landed = down; hero.value = 3;
                Timeline scene = Timeline.of(110).each(age -> { hero.move(path.get(age)); for (int i = 1; i < 4; i++) if (age == at[i]) hero.value = 3 - i; if (age == landed) hero.phase = 1; }).add(0, new Statue(hero, 108)).add(0, new Ankles(hero, 108)).add(landed, new Landed(), path.get(landed));
                for (int i = 0; i < 4; i++) scene.add(at[i], new Leaf(ways[i].unit(), i == 0), spots[i]);
                yield scene;
            }
            case "elf_ledger" -> {
                V place = new V(0, 0, 4.5); List<V> stood = List.of(new V(1.6, 0, .3), new V(-1.7, 0, -.2), new V(2.9, 0, 1.6), new V(-3, 0, 1.4));
                yield Timeline.of(60).add(0, new Statue(hero, 60)).add(0, new Dummy(60), place).add(6, new Ghosts(V.ZERO, V.FORWARD, stood, new Anchor(place), 1.8)).add(6, new Tally(new Anchor(place), stood.size(), 1.8, 4.5), place, new V(0, 0, -1));
            }
            default -> null;
        };
    }
}
