package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Wings wide enough for everybody. */
final class AngelVfx {
    private AngelVfx() {}
    private static final Look FEATHER = Look.block("smooth_quartz"), DOWN = Look.block("white_wool");
    private static final int LIGHT = 0xFFE9A8;

    /** Two wings unfold behind the angel, close around the whole group and open again. */
    static final class Shelter extends TrackedEffect {
        static final int CLOSE = 15;
        private static final int FEATHERS = 7;
        private final double radius;
        Shelter(Anchor anchor, double radius) { super(anchor, 42, 10); this.radius = radius; }
        @Override public double extent() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double open = pop(span(age, 0, 9)), shut = smooth(span(age, 9, CLOSE)) * (1 - smooth(span(age, 22, 32))), left = 1 - in(closing);
            for (int s = -1; s <= 1; s += 2) for (int i = 0; i < FEATHERS; i++) {
                double late = pop(span(age, i * .6, i * .6 + 7));
                // Open: hanging from the arch of a wing. Shut: standing in a half circle around the group.
                V bone = side(s, (.2 + .37 * i) * open, 1.45 + .95 * Math.sin(Math.min(i, 5) / 5.0 * 2.2) * open, -.42 - .05 * i), hang = side(s, .12 + .17 * i, -1 + .13 * i, -.12);
                double a = s * (Math.PI - (i + .5) / FEATHERS * Math.PI);
                V stand = VfxMath.polar(radius * .86, a, 3.5), lean = VfxMath.polar(.32, a, -1);
                V root = bone.lerp(stand, shut), way = hang.unit().lerp(lean.unit(), shut).unit();
                double long_ = (1.25 + .12 * i + (3.6 - 1.25 - .12 * i) * shut) * late * left, wide = (.36 + .75 * shut) * left;
                if (long_ < .05 || wide < .02) continue;
                Quat turn = orient(way, shut > .5 ? VfxMath.polar(1, a, 0) : new V(0, .1, -1));
                int slot = (s < 0 ? 0 : 20) + i * 2;
                c.model(slot, i % 2 == 0 ? FEATHER : DOWN, root.add(way.mul(long_ / 2)), new V(wide, long_, .06), turn);
                c.model(slot + 1, GOLD, root.add(way.mul(long_ * .46)), new V(.05 + .05 * shut, long_ * .94, .1), turn);
                if (age == CLOSE) c.point(Layer.IMPACT, Paint.moving(ParticleKind.END_ROD, V.UP, .12), root.add(way.mul(long_)));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.phantom.flap", .9f, .8f); c.sound(Layer.BODY, "block.beacon.activate", .5f, 1.6f); }
            if (age == 9) c.sound(Layer.IMPACT, "entity.ender_dragon.flap", .6f, 1.3f);
            if (age == CLOSE) {
                wave(c, Layer.IMPACT, ParticleKind.END_ROD, new V(0, .3, 0), 24, .22);
                circle(c, Layer.OUTLINE, Paint.dust(LIGHT, 1.8f), new V(0, .1, 0), V.UP, radius, 46, 0);
                c.sound(Layer.IMPACT, "block.beacon.power_select", .8f, 1.5f); c.sound(Layer.BODY, "block.amethyst_block.chime", 1f, 1f);
            }
            if (age > CLOSE && age < 26 && age % 2 == 0) for (int k = 0; k < 4; k++) c.point(Layer.BODY, Paint.dust(LIGHT, 1.1f), VfxMath.polar(radius * .75 * noise(c.seed(), age + k), k * 1.6 + age, .2 + (age - CLOSE) * .2));
        }
    }
    /** A halo and two slow feathers, as long as the protection lasts. */
    static final class Halo extends TrackedEffect {
        Halo(Anchor anchor, int ticks) { super(anchor, ticks, 8); }
        @Override public int sampleBudget() { return 40; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 6, 14)) * (1 - closing);
            if (size < .03) return;
            V center = new V(0, 2.2 + .04 * Math.sin(age * .15) + .5 * closing, -.06);
            ring(c, 0, GOLD, center, new V(0, 1, -.22), .36 * size, 10, .06 * size, age * .04);
            for (int i = 0; i < 2; i++) {
                double t = (age * .02 + i * .5) % 1, a = i * Math.PI + 1.3 + Math.sin(age * .1 + i) * .3;
                double s = swell(t) * size;
                if (s > .05) c.model(12 + i, DOWN, VfxMath.polar(.72, a, 1.5 - 1.3 * t), new V(.1 * s, .3 * s, .02), Quat.axis(new V(.4, 1, .3), Math.sin(age * .16 + i * 2) * 1.2));
            }
        }
    }
    /** A straw enemy that can be carried about. */
    private static final class Straw extends TrackedEffect {
        private final Dummy dummy;
        Straw(Anchor anchor, int ticks) { super(anchor, ticks, 2); dummy = new Dummy(ticks); }
        @Override protected void draw(int age, double closing, Canvas c) { dummy.frame(age, c); }
    }
    /** On everybody the wings covered. */
    static final class Blessing extends TrackedEffect {
        Blessing(Anchor anchor) { super(anchor, 24, 8); }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = out(span(age, 0, 4)) * (1 - closing);
            if (size > .03) ring(c, 0, GOLD, new V(0, .15 + 1.9 * smooth(span(age, 0, 18)), 0), V.UP, .55 * size, 8, .05, age * .1);
            if (age % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.HEART), VfxMath.polar(.5, age * 1.3, 1 + age * .04));
            if (age < 14) c.point(Layer.OUTLINE, Paint.moving(ParticleKind.END_ROD, V.UP, .05), VfxMath.polar(.5, age * .9, .1 + age * .1));
        }
    }

    /** Two wide wings, held up and still, from the shoulders outwards and behind the back: the one who falls does not see them. */
    static final class Glide extends TrackedEffect {
        private static final int FEATHERS = 6;
        Glide(Anchor anchor) { super(anchor, 2400, 7); }
        @Override public int sampleBudget() { return 40; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double open = pop(span(age, 0, 6)) * (1 - smooth(closing)), sway = .05 * Math.sin(age * .23);
            if (open < .04) return;
            for (int s = -1; s <= 1; s += 2) {
                int slot = s < 0 ? 0 : 10;
                V root = side(s, .16, 1.32, -.3), elbow = root.add(side(s, .85 * open, .75 + sway, -.12)), tip = elbow.add(side(s, 1.5 * open, .28 + sway * 3, -.1));
                c.beam(slot, FEATHER, root, elbow, .15); c.beam(slot + 1, FEATHER, elbow, tip, .11);
                c.beam(slot + 2, GOLD, root.add(new V(0, .04, -.03)), elbow.add(new V(0, .07, -.03)), .07);
                for (int i = 0; i < FEATHERS; i++) {
                    double t = (i + .6) / FEATHERS; V from = t < .4 ? root.lerp(elbow, t / .4) : elbow.lerp(tip, (t - .4) / .6);
                    V way = side(s, .1 + .75 * t * open, -1 + .55 * t, -.3).unit(); double long_ = (.7 + .75 * t) * Math.min(1, open);
                    c.model(slot + 3 + i, i % 2 == 0 ? DOWN : FEATHER, from.add(way.mul(long_ / 2)), new V(.36, long_, .05), orient(way, new V(0, .25, -1)));
                }
            }
            if (age % 6 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.END_ROD, V.UP, .06), side(age % 12 == 0 ? 1 : -1, 1.7, 1.7, -.5));
            if (age == 0) { wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .2, 0), 10, .16); c.sound(Layer.IMPACT, "entity.phantom.flap", .8f, 1.2f); }
        }
    }
    /** A balance over the head of the judged: his weight on the one side, that of the angel on the other. Then the hammer comes down between them. In phase 1 of the anchor a finger helps. */
    static final class Balance extends TrackedEffect {
        static final int STRIKE = 27, JUDGED = 23;
        private static final Look HIS = Look.block("redstone_block"), MINE = Look.block("sea_lantern");
        private static final int PARTS = 5;
        private final double his, mine, weight, tall;
        private int cheated = -1;
        Balance(Anchor anchor, double his, double mine, double weight, double tall) { super(anchor, 43, 9); this.his = his; this.mine = mine; this.weight = weight; this.tall = tall; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 0, 5)) * (1 - in(closing)), t = span(age, 9, 19);
            if (size < .04) return;
            if (anchor.phase == 1 && cheated < 0) cheated = age;
            double push = cheated < 0 ? 0 : out(span(age, cheated + 2, cheated + 5));
            // It swings past the truth once before it settles.
            double tilt = (his - mine) * .5 * (smooth(t) + .35 * Math.sin(t * Math.PI * 2) * (1 - t)) + .22 * push, drop = age < STRIKE ? 0 : .35 * out(span(age, STRIKE, STRIKE + 3));
            V hub = new V(0, tall + .75 - drop, -.5), arm = new V(Math.cos(tilt), Math.sin(tilt), 0).mul(1.3 * size);
            c.beam(0, GOLD, hub.sub(arm), hub.add(arm), .11); c.model(1, GOLD, hub, .24 * size, Quat.axis(V.FORWARD, Math.PI / 4));
            for (int s = -1; s <= 1; s += 2) {
                int slot = s < 0 ? 2 : 10; double share = s < 0 ? his : mine;
                V tip = hub.add(arm.mul(s)), pan = tip.sub(new V(0, 1.15 * size, 0));
                for (int k = -1; k <= 1; k += 2) c.beam(slot + (k < 0 ? 0 : 1), GOLD, tip, pan.add(new V(k * .34 * size, .03, 0)), .035);
                c.model(slot + 2, GOLD, pan, new V(.8, .07, .5).mul(size), Quat.IDENTITY);
                for (int i = 0; i < PARTS; i++) {
                    double part = Math.clamp(share * PARTS - i, 0, 1), fall = span(age, 3 + i, 7 + i);
                    if (part * fall < .02) continue;
                    double high = .17 * part * size;
                    c.model(slot + 3 + i, s < 0 ? HIS : MINE, pan.add(new V(0, .05 + (.185 * i) * size + high / 2 + .7 * (1 - in(fall)), 0)), new V((.52 - .03 * i) * size, high, .36 * size), Quat.IDENTITY);
                }
            }
            if (cheated >= 0) finger(hub.sub(arm).sub(new V(0, 1.15 * size - .15 - his * .9, 0)), span(age, cheated, cheated + 3) * size, c);
            hammer(age, size, c);
            if (age == 0) { c.sound(Layer.WARNING, "block.chain.place", .8f, .8f); c.sound(Layer.BODY, "block.amethyst_block.chime", .7f, 1.3f); }
            if (age == 5) c.sound(Layer.BODY, "item.armor.equip_gold", .7f, 1.4f);
            if (age != STRIKE) return;
            circle(c, Layer.IMPACT, Paint.dust(LIGHT, 1.6f), new V(0, tall * .8, 0), V.UP, .7 + .6 * weight, 22, 0); burst(c, Layer.IMPACT, ParticleKind.END_ROD, new V(0, tall * .8, 0), 8 + (int) (14 * weight), .2 + .15 * weight);
            c.sound(Layer.IMPACT, "block.bell.use", 1f, 1.1f - .4f * (float) weight); c.sound(Layer.IMPACT, "block.anvil.land", .3f + .3f * (float) weight, 1.3f - .5f * (float) weight);
        }
        /** Nobody saw that. */
        private static void finger(V tip, double here, Canvas c) {
            if (here < .05) return;
            V at = tip.add(new V(0, .9 * (1 - here), 0)), knuckle = at.add(new V(-.12, .42, 0)), root = knuckle.add(new V(-.42, .22, 0));
            c.beam(24, FEATHER, at, knuckle, .17); c.beam(25, FEATHER, knuckle, root, .19); c.model(26, FEATHER, root.add(new V(-.22, -.04, 0)), new V(.46, .46, .4), Quat.axis(V.FORWARD, .3)); c.model(27, GOLD, root.add(new V(-.52, .02, 0)), new V(.14, .56, .5), Quat.axis(V.FORWARD, .3));
        }
        /** The more there is to even out, the larger it is. */
        private void hammer(int age, double size, Canvas c) {
            double big = (.75 + .6 * weight) * size * pop(span(age, 6, 12)); if (big < .05) return;
            double lifted = smooth(span(age, 14, JUDGED)), fall = in(span(age, JUDGED + 1, STRIKE)), bounce = .22 * swell(span(age, STRIKE, STRIKE + 6));
            V head = new V(0, (tall + 1.05 + .5 * lifted) * (1 - fall) + (tall * .86 + bounce) * fall, 0); Quat turn = Quat.axis(V.FORWARD, .22 * (1 - fall) * lifted);
            c.model(20, FEATHER, head.add(turn.rotate(new V(0, .3 * big, 0))), new V(.95, .5, .55).mul(big), turn);
            for (int s = -1; s <= 1; s += 2) c.model(s < 0 ? 21 : 22, GOLD, head.add(turn.rotate(new V(s * .4, .3, 0).mul(big))), new V(.14, .58, .63).mul(big), turn);
            c.model(23, Look.block("stripped_birch_log"), head.add(turn.rotate(new V(0, 1.05 * big, 0))), new V(.15, 1.1, .15).mul(big), turn);
        }
    }
    /**
     * A hand of marble on an arm of light. It takes somebody up on its palm, turns over and slaps him down. Whoever is too heavy gets the slap only.
     * Phases of the anchor: 0 up, 1 falling, 2 landed, 3 landed on others; its value says how high the body hangs.
     */
    static final class Hand extends TrackedEffect {
        /** As long as a fall in {@link AngelSkills}. */
        private static final int SLAP = 5;
        private final boolean lifts; private final double tall, size;
        private int phase, since;
        Hand(Anchor anchor, boolean lifts, double tall, double wide, int ticks) { super(anchor, ticks, 8); this.lifts = lifts; this.tall = tall; size = Math.clamp(wide / .6, .9, 2.4); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != phase) { phase = anchor.phase; since = age; }
            int t = age - since; double grown = pop(span(age, 0, 5)) * (1 - in(closing)), floor = -anchor.value;
            if (grown < .04) return;
            double over = phase > 0 || !lifts ? 1 : 0, turning = phase == 1 && lifts ? out(span(t, 0, 3)) : over;
            double above = tall + .1 + (phase == 0 ? 1.1 : phase == 1 ? 1.1 * (1 - in(span(t, 0, SLAP))) : 0), y = lifts ? -.1 * size + (above + .1 * size) * turning : above;
            if (phase > 1) y = tall + .1 + .25 * out(span(t, 1, 5)) + 1.2 * in(closing);
            hand(c, new V(0, y, 0), Math.PI * turning, size * grown, phase == 0 && lifts ? .45 * smooth(span(age, 2, 7)) : .1);
            // The arm of light: from the ground while it lifts, from the sky when it strikes.
            double long_ = lifts && phase == 0 ? Math.max(.05, y - floor) : 2.6;
            V foot = lifts && phase == 0 ? new V(0, floor, 0) : new V(0, y + .1, 0);
            for (int i = 0; i < 2; i++) c.model(10 + i, Look.panel(i == 0 ? 0x66FFE9A8 : 0x55FFFFFF), foot.add(new V(0, long_ / 2, 0)), new V((.62 - .16 * i) * size * grown, long_, .01), Quat.axis(V.UP, Math.PI / 2 * i + .4));
            ring(c, 12, GOLD, new V(0, floor + .05, 0), V.UP, .95 * size * grown, 8, .06, age * .06);
            if (phase == 0 && age % 2 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.END_ROD, V.UP, .1), VfxMath.polar(.8 * size, age * 1.1, floor + .1));
            if (age == 0) { c.sound(Layer.WARNING, "block.beacon.power_select", .6f, 1.4f); c.sound(Layer.BODY, "block.amethyst_block.resonate", .8f, 1.2f); }
            if (phase == 1 && t == 0) c.sound(Layer.BODY, "entity.phantom.flap", .8f, .6f);
            if (phase > 1 && t == 0) {
                wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .15, 0), 16, .26); circle(c, Layer.IMPACT, Paint.dust(LIGHT, 1.7f), new V(0, .12, 0), V.UP, phase == 3 ? AngelSkills.SPLASH : 1.1 * size, 26, 0);
                c.sound(Layer.IMPACT, "item.mace.smash_ground", .9f, .9f); c.sound(Layer.IMPACT, "block.bell.use", .5f, .7f);
            }
        }
        /** Slots 0 to 9: the palm, four fingers of two joints and the thumb. Turned by half a circle it looks down. */
        private static void hand(Canvas c, V at, double over, double size, double curl) {
            Quat turn = Quat.axis(LEFT, over);
            c.model(0, FEATHER, at, new V(.95, .2, .85).mul(size), turn);
            for (int i = 0; i < 4; i++) {
                double x = (-.36 + .24 * i) * size, long_ = (i == 0 ? .3 : i == 3 ? .34 : .4) * size;
                V knuckle = new V(x, 0, .42 * size), one = new V(0, Math.sin(curl), Math.cos(curl)), two = new V(0, Math.sin(curl * 2.4), Math.cos(curl * 2.4)), joint = knuckle.add(one.mul(long_));
                c.beam(1 + i * 2, i % 2 == 0 ? FEATHER : DOWN, at.add(turn.rotate(knuckle)), at.add(turn.rotate(joint)), .19 * size); c.beam(2 + i * 2, i % 2 == 0 ? FEATHER : DOWN, at.add(turn.rotate(joint)), at.add(turn.rotate(joint.add(two.mul(long_ * .8)))), .16 * size);
            }
            V thumb = new V(.45 * size, .02, -.1 * size); c.beam(9, FEATHER, at.add(turn.rotate(thumb)), at.add(turn.rotate(thumb.add(new V(.32, .1 + .4 * curl, .3).mul(size)))), .2 * size);
        }
    }

    // ---- demonstrations

    static Timeline scene(String skill) {
        Anchor hero = new Anchor(V.ZERO);
        return switch (skill) {
            case "angel_shelter" -> Timeline.of(80).add(0, new Statue(hero, 80)).add(0, new Statue(new Anchor(V.ZERO), 80), new V(2, 0, 1.4)).add(0, new Shelter(hero, 6)).add(Shelter.CLOSE, new Blessing(new Anchor(V.ZERO)), new V(2, 0, 1.4)).add(0, new Halo(hero, 78));
            case "angel_scales" -> {
                // First with less health than the other, then with as much and a finger.
                Anchor beam = new Anchor(V.ZERO); V foe = new V(0, 0, 3); int second = 76;
                yield Timeline.of(126).each(age -> beam.phase = age < second + 13 ? 0 : 1).add(0, new Statue(hero, 126)).add(0, new Dummy(126), foe)
                        .add(8, new Balance(new Anchor(V.ZERO), 1, .35, 1, 1.9), foe).add(8 + Balance.STRIKE, new Blessing(new Anchor(V.ZERO))).add(second, new Balance(beam, 1, 1, 0, 1.9), foe);
            }
            case "angel_lift" -> {
                Anchor[] foes = {new Anchor(new V(-.3, 0, 3.2)), new Anchor(new V(1.5, 0, 4))}; Timeline scene = Timeline.of(80).add(0, new Statue(hero, 80));
                scene.each(age -> { for (int i = 0; i < 2; i++) {
                    double up = 2.6 * out(span(age, 10, 20)) * (1 - in(span(age, 38, 43))); foes[i].value = up; foes[i].phase = age < 38 ? 0 : age < 43 ? 1 : 3 - i;
                    foes[i].move(foes[i].start().add(new V((i == 0 ? .5 : -.6) * in(span(age, 38, 43)), up, 0)));
                } });
                for (Anchor foe : foes) scene.add(0, new Straw(foe, 80), foe.start()).add(10, new Hand(foe, true, 1.9, .6, 50), foe.start());
                yield scene;
            }
            default -> null;
        };
    }
}
