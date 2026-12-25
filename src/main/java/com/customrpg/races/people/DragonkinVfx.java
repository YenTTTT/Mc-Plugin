package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.Arrays;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Wings with bones in them. */
final class DragonkinVfx {
    private DragonkinVfx() {}
    private static final Look WING_BONE = Look.block("polished_blackstone"), SKIN = Look.block("red_nether_bricks"), SKIN_EDGE = Look.block("nether_wart_block"), FIRE = Look.block("fire");

    /** Arm, forearm, three fingers and the skin between them, on both sides. They beat harder when climbing. */
    static final class Wings extends TrackedEffect {
        static final int BEAT = 7;
        private V before;
        private double climb, stroke;
        Wings(Anchor anchor, int ticks) { super(anchor, ticks, 13); }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (before != null) climb = climb * .8 + .2 * Math.clamp((anchor.at().y() - before.y()) * 4, -.6, 1);
            before = anchor.at();
            double earlier = stroke; stroke += .2 + .16 * Math.max(0, climb);
            double flap = age < BEAT ? 1.05 * out(span(age, 0, BEAT)) : age < BEAT + 4 ? 1.05 - 2 * out(span(age, BEAT, BEAT + 4)) : Math.sin(stroke) * (.34 + .34 * Math.max(0, climb)) - .95 * (1 - span(age, BEAT + 4, BEAT + 9));
            double open = pop(span(age, 0, BEAT)) * (1 - smooth(Math.min(1, closing * 1.6))), size = 1.12 * out(span(age, 0, 3)) * (1 - in(span(closing, .5, 1)));
            if (size < .05) return;
            for (int s = -1; s <= 1; s += 2) {
                int slot = s < 0 ? 0 : 8;
                V shoulder = side(s, .16, 1.34, -.26);
                V arm = way(s, 1.35, .95 + flap * .3, open), fore = way(s, -1.1, .22 + flap * .72, open);
                V elbow = shoulder.add(arm.mul(.82 * size)), wrist = elbow.add(fore.mul(1.0 * size));
                V[] finger = {way(s, -1.35, -.12 + flap * .95, open), way(s, -1.42, -.66 + flap * .8, open), way(s, -1.5, -1.18 + flap * .55, open)};
                double[] long_ = {1.65 * size, 1.5 * size, 1.2 * size};
                c.beam(slot, WING_BONE, shoulder, elbow, .17); c.beam(slot + 1, WING_BONE, elbow, wrist, .13);
                for (int f = 0; f < 3; f++) c.beam(slot + 2 + f, WING_BONE, wrist, wrist.add(finger[f].mul(long_[f])), .085);
                skin(c, slot + 5, SKIN_EDGE, wrist, finger[0].mul(long_[0]), finger[1].mul(long_[1]));
                skin(c, slot + 6, SKIN, wrist, finger[1].mul(long_[1]), finger[2].mul(long_[2]));
                // The last piece reaches from the innermost finger to the body.
                V inner = shoulder.add(new V(0, -.75 * size, -.05)), middle = elbow.lerp(wrist, .4).lerp(inner.lerp(wrist.add(finger[2].mul(long_[2])), .5), .5), across = wrist.sub(shoulder), down = inner.lerp(wrist.add(finger[2].mul(long_[2])), .5).sub(elbow.lerp(wrist, .2));
                if (across.length() > .1 && down.length() > .1) c.model(slot + 7, SKIN, middle, new V(across.length() * .86, down.length() * .95, .05), orient(down.mul(-1), across.cross(down)));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "item.armor.equip_leather", 1f, .5f); c.sound(Layer.BODY, "entity.ender_dragon.growl", .3f, 1.7f); }
            if (age == BEAT) { wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .1, 0), 24, .34); c.sound(Layer.IMPACT, "entity.ender_dragon.flap", 1f, .8f); }
            // The sound belongs to the downstroke.
            if (age > BEAT + 9 && Math.cos(earlier) > 0 != Math.cos(stroke) > 0 && Math.sin(stroke) > 0) c.sound(Layer.BODY, "entity.ender_dragon.flap", .45f, 1.1f);
            if (age % 5 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SMALL_FLAME), side(age % 2 == 0 ? 1 : -1, 1.6, 1.4 + flap, -.6));
        }
        /** A direction in the plane of the wing; folded wings lie along the back. */
        private static V way(int side, double folded, double spread, double open) {
            double a = folded + (spread - folded) * open;
            return new V(side * Math.cos(a), Math.sin(a), -.28 + .1 * open).unit();
        }
        private static void skin(Canvas c, int slot, Look look, V wrist, V one, V two) {
            V middle = one.add(two).mul(.5), across = one.unit().sub(two.unit());
            double wide = across.length() * middle.length() * .62;
            if (wide > .03) c.model(slot, look, wrist.add(middle.mul(.56)), new V(wide, middle.length() * .98, .045), orient(middle, one.cross(two)));
        }
    }
    /** Every blow of a dragonkin in flight leaves a lick of fire. */
    static final class Scorch implements Effect {
        @Override public int duration() { return 10; }
        @Override public int sampleBudget() { return 40; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 3; i++) {
                double size = (.95 - .18 * i) * swell(span(age, i * .7, 10));
                if (size > .05) c.model(i, FIRE, VfxMath.polar(.34, i * 2.1 + noise(c.seed(), i) * 2, .35 + .3 * i + size / 2 + age * .03), size, Quat.axis(V.UP, i * 1.3 + age * .2));
            }
            if (age == 0) { burst(c, Layer.OUTLINE, ParticleKind.FLAME, new V(0, 1, 0), 7, .1); c.sound(Layer.BODY, "entity.blaze.hurt", .25f, 1.6f); }
        }
    }

    /** One on each shoulder and one between them. The phase of the anchor says how many are left; one that breaks off spins away. */
    static final class Scales extends TrackedEffect {
        static final int LONGEST = 5900;
        private final int all; private final int[] turned; private int left;
        Scales(Anchor anchor, int all) { super(anchor, LONGEST + 20, 8); this.all = all; left = all; turned = new int[all]; Arrays.fill(turned, -99); }
        @Override public int sampleBudget() { return 40; }
        @Override protected void draw(int age, double closing, Canvas c) {
            while (left > anchor.phase && left > 0) {
                turned[--left] = age; V at = place(left); burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 6, .22); c.sound(Layer.IMPACT, "item.shield.block", .5f, 1.5f);
            }
            while (left < anchor.phase && left < all) { turned[left++] = age; c.sound(Layer.BODY, "item.armor.equip_turtle", .35f, 1.3f); }
            for (int i = 0; i < all; i++) {
                int t = age - turned[i]; double shown = out(span(age, 0, 3)) * (1 - in(closing)), size = i < left ? shown * pop(span(t, 0, 6)) : shown * (1 - in(span(t, 3, 11)));
                if (size < .04) continue;
                V at = place(i), away = new V(at.x() * 1.6, .35, -.35).unit(); Quat lie = Quat.axis(V.FORWARD, -at.x() * 1.5).mul(Quat.axis(LEFT, -.35));
                if (i >= left) { at = at.add(away.mul(.16 * t)).add(new V(0, -.012 * t * t, 0)); lie = Quat.axis(away.cross(V.UP), t * .7).mul(lie); }
                c.model(i * 2, SKIN, at, new V(.34, .09, .4).mul(size), lie); c.model(i * 2 + 1, MAGMA, at.add(lie.rotate(new V(0, .03 * size, -.17 * size))), new V(.24, .09, .16).mul(size), lie.mul(Quat.axis(V.UP, Math.PI / 4)));
            }
        }
        private V place(int i) { return i % 3 == 2 ? new V(0, 1.34 - .2 * (i / 3), -.27) : side(i % 3 == 0 ? 1 : -1, .44, 1.47 - .16 * (i / 3), -.12); }
    }
    /** A tail as long as its owner is tall, twice over. It hangs behind him while a second blow is left. Phase 1 of the anchor: over the shoulder and down. */
    static final class Tail extends TrackedEffect {
        static final int START = 5, SWEPT = 11, SLAM = 6;
        private static final double LEFT_SIDE = Math.toRadians(62), RIGHT_SIDE = Math.toRadians(298);
        private static final int JOINTS = 9;
        private final double range; private int struck = -1;
        Tail(Anchor anchor, double range, int ticks) { super(anchor, ticks, 8); this.range = range; }
        /** The way of the tail around its owner: 0 is ahead, a quarter of a turn is left, half a turn is behind. */
        static double angle(double age) { double t = span(age, START, SWEPT); return LEFT_SIDE + (RIGHT_SIDE - LEFT_SIDE) * (t * .45 + smooth(t) * .55); }
        @Override public int sampleBudget() { return 90; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase == 1 && struck < 0) struck = age;
            int t = struck < 0 ? -1 : age - struck; double size = out(span(age, 0, 4)) * (1 - in(closing));
            if (size < .05) return;
            V[] joint = new V[JOINTS + 1];
            for (int i = 0; i <= JOINTS; i++) { V sweep = swept(age, i / (double) JOINTS, size); joint[i] = t < 0 ? sweep : sweep.lerp(over(t, i / (double) JOINTS), smooth(span(t, 0, 3))); }
            for (int i = 0; i < JOINTS; i++) {
                double wide = (.46 - .034 * i) * size; V along = joint[i + 1].sub(joint[i]); if (along.length() < .02) continue;
                c.model(i, i % 2 == 0 ? SKIN : SKIN_EDGE, joint[i].lerp(joint[i + 1], .5), new V(wide, wide * .85, along.length() * 1.15), Quat.look(along));
                if (i % 2 == 1) column(c, 10 + i / 2, BONE, joint[i].add(new V(0, wide * .3, 0)), new V(0, 1, 0).sub(along.unit().mul(.8)), .5 * size, .13, 0);
            }
            V way = joint[JOINTS].sub(joint[JOINTS - 1]).unit(); Quat turn = Quat.look(way);
            c.model(15, WING_BONE, joint[JOINTS].add(way.mul(.18)), new V(.62, .16, .62).mul(size), turn.mul(Quat.axis(V.UP, Math.PI / 4))); column(c, 16, BONE, joint[JOINTS].add(way.mul(.3)), way, .6 * size, .2, 0);
            effects(age, t, joint[JOINTS], c);
        }
        /** It winds up on the left, whips round with the tip behind the rest, and then sways behind the back. */
        private V swept(int age, double along, double size) {
            double wound = Math.PI + (LEFT_SIDE - Math.PI) * smooth(span(age, 1, START)), rest = Math.PI + .3 * Math.sin(age * .13 - along * 1.6), lag = age - 1.6 * (1 - along);
            double a = age <= START ? Math.PI + (wound - Math.PI) * along : angle(age <= SWEPT ? lag : Math.max(lag, SWEPT)) + (rest - RIGHT_SIDE) * smooth(span(age, SWEPT + 1, SWEPT + 9));
            double long_ = range * (.45 + .55 * out(span(age, 1, START))) * (1 - .38 * smooth(span(age, SWEPT + 1, SWEPT + 9))) * size;
            V root = new V(0, .92, -.24); return root.add(VfxMath.polar(long_ * along, a, -.62 * Math.sin(along * Math.PI * .6) + .35 * along * along));
        }
        private V over(int t, double along) {
            double down = in(span(t, 3, SLAM)), lift = 1 - .1 * span(t, SLAM + 1, SLAM + 7);
            V root = new V(0, .92, -.24), back = new V(-.35, 2.3, -1.9), high = new V(-.6, 4.4, -1.2 + 2.3 * down), tip = new V(-.5, 4.6, -.4).lerp(new V(0, .16, range - .4), down);
            V at = VfxMath.bezier(root, back, high, tip, along); return new V(at.x(), at.y() * lift, at.z());
        }
        private void effects(int age, int t, V tip, Canvas c) {
            if (age == 0) c.sound(Layer.WARNING, "entity.ender_dragon.flap", .5f, 1.5f);
            if (age == START) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1f, .55f); c.sound(Layer.BODY, "entity.breeze.whirl", .5f, .8f); }
            if (age > START && age <= SWEPT) for (int i = 0; i < 9; i++) c.point(Layer.OUTLINE, Paint.dust(0xE8742C, 1.4f), VfxMath.polar(range, angle(age - 1 + i / 9.0), .35));
            if (t != SLAM) return;
            for (int i = 0; i < 10; i++) for (int s = -1; s <= 1; s += 2) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "red_nether_bricks"), new V(s * 1.2, .15, range * (i + .5) / 10));
            wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .15, tip.z()), 14, .24); c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", .8f, .8f); c.sound(Layer.BODY, "block.bone_block.break", .9f, .6f);
        }
    }

    // ---- demonstrations

    static Timeline scene(String skill) {
        Anchor hero = new Anchor(V.ZERO);
        return switch (skill) {
            case "dragonkin_wings" -> Timeline.of(110).each(age -> hero.move(new V(0, 2.6 * smooth(span(age, Wings.BEAT, 36)) + .25 * Math.sin(age * .15) * span(age, 36, 46) * (1 - span(age, 80, 92)) - 2.6 * smooth(span(age, 80, 100)), 1.5 * smooth(span(age, 30, 60)))))
                    .add(0, new Statue(hero, 110)).add(0, new Wings(hero, 108));
            case "dragonkin_tail" -> {
                Anchor tail = new Anchor(V.ZERO).turn(V.FORWARD); V[] foes = {new V(2.6, 0, -1.2), new V(-1.6, 0, -2.6), new V(0, 0, 3.2)}; Timeline scene = Timeline.of(86).add(0, new Statue(hero, 86));
                for (V foe : foes) scene.add(0, new Dummy(86), foe);
                yield scene.each(age -> { tail.phase = age < 45 ? 0 : 1; if (age == 62) tail.end(); }).add(8, new Tail(tail, 4.5, 90));
            }
            case "dragonkin_real" -> {
                // Straight on it would miss him: it is called round in time.
                double length = 10; Flyover flight = new Flyover(V.ZERO, V.FORWARD, 4.6, length); Anchor strip = new Anchor(V.ZERO).turn(V.FORWARD);
                yield Timeline.of(100).each(age -> { if (age == 0) return; Flyover.Fire next = flight.step(); if (next != null) flight.fires.add(next); if (age == Flyover.reaches(2)) flight.turn(new V(.7, 0, 1)); if (age == Flyover.ticks(length)) flight.head.end(); })
                        .add(0, new Statue(hero, 100)).add(0, new Dummy(100), new V(3.2, 0, 9)).add(0, new DragonVfx.Dragon(flight, length), flight.head.start()).add(0, new DragonVfx.Strip(strip, flight, 5, 50, 1, 98)).add(0, new DragonVfx.Wind());
            }
            default -> null;
        };
    }
}
