package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Heads, and it did not hurt. */
final class HalflingVfx {
    private HalflingVfx() {}
    private static final Look RAW_GOLD = Look.block("raw_gold_block");

    /** 4 slots. A round coin with a raised star; the flat side faces local +z of the turn. */
    private static void coin(Canvas c, int slot, V at, Quat turn, double size) {
        if (size < .03) return;
        for (int i = 0; i < 2; i++) c.model(slot + i, GOLD, at, new V(.56, .23, .09).mul(size).scale(new V(1, 1, 1 - .04 * i)), turn.mul(Quat.axis(V.FORWARD, i * Math.PI / 2)));
        c.model(slot + 2, GOLD, at, new V(.43, .43, .085).mul(size), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
        c.model(slot + 3, RAW_GOLD, at, new V(.22, .22, .13).mul(size), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }
    static final class Coin extends TrackedEffect {
        private static final int UP = 13;
        Coin(Anchor anchor, int ticks) { super(anchor, ticks, 3); }
        @Override public int sampleBudget() { return 40; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double t = span(age, 0, UP), size = .95 * out(span(age, 0, 3)) * (1 - closing);
            V at = age < UP ? new V(.3 * (1 - t), 1.1 + 1.6 * out(t) + .55 * swell(t), .45 * (1 - t)) : new V(0, 2.7 + .06 * Math.sin(age * .16), 0);
            Quat turn = age < UP ? Quat.axis(LEFT, age * 1.25) : Quat.axis(V.UP, (age - UP) * .19).mul(Quat.axis(LEFT, (1 - out(span(age, UP, UP + 10))) * 3));
            coin(c, 0, at, turn, size);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.experience_orb.pickup", .8f, 1.7f); c.sound(Layer.IMPACT, "block.amethyst_block.chime", 1f, 1.6f); burst(c, Layer.BODY, ParticleKind.POOF, new V(0, .2, 0), 5, .06); }
            if (age < UP || age % 8 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), at.add(scatter(c.seed() + age, 1).mul(.3)));
        }
    }
    /** The blow lands on a cake. Somebody unseen finishes it. */
    static final class Lucky implements Effect {
        private static final int LAND = 8, FIRST_BITE = 14, BITE = 4;
        @Override public int duration() { return FIRST_BITE + 7 * BITE + 4; }
        @Override public void frame(int age, Canvas c) {
            double fall = span(age, 0, LAND), roll = span(age, LAND, LAND + 14);
            V at = new V(.55 + .25 * out(roll), 2.7 * (1 - in(fall)) + .05 + .45 * swell(span(age, LAND, LAND + 6)), .5);
            Quat turn = age < LAND ? Quat.axis(LEFT, age * 1.4) : Quat.axis(V.UP, age * .9 * (1 - roll)).mul(Quat.look(V.UP, V.FORWARD)).mul(Quat.axis(LEFT, .5 * (1 - roll) * Math.sin(age * 1.2)));
            coin(c, 0, at, turn, 1.05 * (1 - in(span(age, 30, 38))));
            int eaten = Math.max(0, (age - FIRST_BITE) / BITE + 1);
            if (age < FIRST_BITE) eaten = 0;
            double hop = age < FIRST_BITE ? pop(span(age, 0, 6)) : 1 + .12 * swell(span((age - FIRST_BITE) % BITE, 0, BITE));
            if (eaten < 7) c.model(5, Look.block(eaten == 0 ? "cake" : "cake[bites=" + eaten + "]"), new V(0, .48 * hop, 0), new V(1 + .1 * (1 - hop), hop, 1 + .1 * (1 - hop)).mul(.96), Quat.axis(V.UP, .3));
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.POOF, new V(0, .8, 0), 14, .1); c.sound(Layer.IMPACT, "entity.chicken.egg", 1f, .8f); c.sound(Layer.BODY, "entity.player.attack.nodamage", 1f, 1.2f); }
            if (age == LAND) { circle(c, Layer.IMPACT, Paint.dust(0xF2C230, 1.2f), new V(.55, .1, .5), V.UP, .55, 16, 0); c.sound(Layer.IMPACT, "block.bell.use", .6f, 1.8f); }
            if (age >= FIRST_BITE && (age - FIRST_BITE) % BITE == 0 && eaten <= 7) {
                c.sound(Layer.BODY, eaten == 7 ? "entity.player.burp" : "entity.generic.eat", .6f, 1.2f);
                for (int k = 0; k < 5; k++) c.point(Layer.BODY, Paint.textured(ParticleKind.ITEM, "cake"), new V(.3 * jitter(c.seed(), age + k), .6, .3 * jitter(c.seed(), age + k + 7)));
            }
        }
    }

    /** A die tumbles out of the hand, comes to rest beside the enemy and shows its luck to the one who threw it. Local +z leads away from him. */
    static final class Die implements Effect {
        private static final int LAND = 7;
        private static final Look WHITE = Look.block("quartz_block"), BLACK = Look.block("black_concrete"), RED = Look.block("red_concrete");
        private final int face; private final double beside;
        /** Beside is how far from the middle of the enemy it lies. */
        Die(int face, double beside) { this.face = face; this.beside = beside; }
        @Override public int duration() { return LAND + 21; }
        @Override public void frame(int age, Canvas c) {
            double t = span(age, 0, LAND), side = c.seed() % 2 == 0 ? 1 : -1, size = .46 * (1 + (face == 6 ? .45 : .15) * swell(span(age, LAND, LAND + 6))) * (1 - in(span(age, LAND + 15, LAND + 21)));
            if (size < .03) return;
            V at = new V(side * beside * out(t), 1 - .3 * t, -1.1 + .75 * t).add(new V(0, .5 * swell(t) + .1 * swell(span(age, LAND, LAND + 5)), 0));
            Quat turn = Quat.look(new V(-side * .25, .3, -1)).mul(Quat.axis(new V(.6, 1, .3), (1 - out(span(age, 0, LAND + 2))) * 9));
            c.model(0, WHITE, at, size, turn);
            boolean end = face == 1 || face == 6;
            pips(c, 1, face, at, turn, size); pips(c, 8, face == 3 || face == 4 ? 1 : 3, at, turn.mul(Quat.axis(LEFT, -Math.PI / 2)), size);
            pips(c, 12, end || face == 3 || face == 4 ? 2 : 1, at, turn.mul(Quat.axis(V.UP, side * Math.PI / 2)), size);
            if (age != LAND) return;
            c.sound(Layer.IMPACT, face == 1 ? "block.note_block.didgeridoo" : face == 6 ? "block.note_block.bell" : "block.note_block.xylophone", .7f, face == 1 ? .6f : face == 6 ? 1.6f : .8f + .12f * face);
            if (face == 1) burst(c, Layer.IMPACT, ParticleKind.SMOKE, at, 4, .03); else if (face == 6) burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 14, .4);
        }
        /** Up to 6 slots. The spots of one side, which faces local +z of the turn. One and four are red, as on every table in the inn. */
        private static void pips(Canvas c, int slot, int count, V at, Quat turn, double size) {
            Look ink = count == 1 || count == 4 ? RED : BLACK; double far = .25;
            for (int i = 0; i < count; i++) {
                double x = count == 1 || count % 2 == 1 && i == count - 1 ? 0 : i % 2 == 0 ? -far : far, y = x == 0 ? 0 : count == 6 ? far * 1.1 * (i / 2 - 1) : i < 2 ? x : -x, wide = count == 1 ? .34 : .19;
                c.model(slot + i, ink, at.add(turn.rotate(new V(x, y, .5).mul(size))), new V(wide, wide, .05).mul(size), turn);
            }
        }
    }

    // ---- light fingers

    /** A long arm reaches over, opens its fingers, and comes back with something that belongs to somebody else. From then on it hangs at the hip of the thief. */
    static final class Theft extends TrackedEffect {
        static final int GRAB = 5, BACK = 11;
        private static final Look SLEEVE = Look.block("green_wool"), CUFF = Look.block("yellow_wool"), SKIN = Look.block("stripped_birch_log");
        private static final V SHOULDER = new V(-.6, 1.02, .3), HIP = new V(-1.02, .82, -.42);
        private final Anchor owner; private final String loot;
        Theft(Anchor thief, Anchor owner, String loot, int ticks) { super(thief, ticks, 4); this.owner = owner; this.loot = loot; }
        @Override public int sampleBudget() { return 20; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V there = Frame.facing(anchor.at(), anchor.direction() == null ? V.FORWARD : anchor.direction(), 0).local(owner.at()); there = there.sub(there.sub(SHOULDER).unit().mul(.4));
            double out = age <= GRAB ? in(span(age, 0, GRAB)) : 1 - smooth(span(age, GRAB + 1, BACK));
            V hand = (age <= GRAB ? SHOULDER : HIP).lerp(there, out), way = hand.sub(SHOULDER); Quat turn = Quat.look(way.length() < .3 ? V.FORWARD : there.sub(SHOULDER));
            if (age < BACK) {
                double curl = age < GRAB ? .15 : 1.25;
                if (way.length() > .1) { c.beam(0, SLEEVE, SHOULDER, hand, .17); c.model(1, CUFF, hand, new V(.24, .24, .12), turn); }
                c.model(2, SKIN, hand.add(turn.rotate(new V(0, 0, .17))), new V(.28, .12, .26), turn);
                for (int f = 0; f < 5; f++) {
                    boolean thumb = f == 4; double bend = curl * (thumb ? -.6 : 1);
                    V root = hand.add(turn.rotate(thumb ? new V(.17, -.03, .14) : new V(-.105 + .07 * f, .02, .3)));
                    Quat finger = turn.mul(Quat.axis(LEFT, bend)).mul(Quat.axis(V.UP, thumb ? .7 : 0));
                    c.model(3 + f, SKIN, root.add(finger.rotate(new V(0, 0, .1))), new V(.058, .065, .22), finger);
                }
            }
            if (age >= GRAB) {
                double idle = span(age, BACK, BACK + 6), flip = age < BACK ? 0 : span((age - BACK) % 44, 30, 40), size = (.62 + .13 * (1 - idle)) * (1 - closing);
                V at = hand.add(new V(0, .04 * Math.sin(age * .15) * idle + .28 * swell(flip), 0));
                if (size > .03) tool(c, 9, loot, at, VfxMath.rotate(new V(0, .85, .5), LEFT, flip * Math.PI * 2), LEFT, size);
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.fishing_bobber.throw", .7f, 1.4f);
            if (age == GRAB) { burst(c, Layer.IMPACT, ParticleKind.POOF, there, 5, .07); c.sound(Layer.IMPACT, "item.armor.equip_leather", 1f, 1.3f); c.sound(Layer.IMPACT, "entity.item.pickup", .8f, .7f); }
            if (age == BACK) c.sound(Layer.BODY, "entity.villager.celebrate", .35f, 1.7f);
        }
    }
    /** It goes back faster than it came. */
    static final class Flung extends TrackedEffect {
        /** Between edge and face, so that the thrower sees it turn as well as everybody beside him. */
        private static final V SLANT = new V(.7, 0, .7);
        private final String loot;
        Flung(Anchor shot, String loot) { super(shot, 40, 1); this.loot = loot; }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            for (int i = 0; i < 3; i++) if (age >= i) tool(c, i, loot, new V(0, 0, -.45 * i), VfxMath.rotate(V.UP, SLANT, (age - i * .6) * 1.15), SLANT, .85 - .24 * i);
            if (age == 0) c.sound(Layer.IMPACT, "item.trident.throw", .7f, 1.3f);
            c.point(Layer.BODY, Paint.of(ParticleKind.CRIT), V.ZERO);
        }
    }
    /** It arrives. On somebody it stays for a moment, sticking out; from a wall it jumps back. */
    static final class Returned implements Effect {
        private final String loot; private final boolean struck;
        Returned(String loot, boolean struck) { this.loot = loot; this.struck = struck; }
        @Override public int duration() { return 18; }
        @Override public void frame(int age, Canvas c) {
            double gone = in(span(age, 11, 18)), shake = .3 * Math.cos(age * 2.1) * (1 - span(age, 0, 9));
            if (struck) tool(c, 0, loot, new V(0, .1, -.4 + .1 * (1 - span(age, 0, 2))), new V(.45 + shake, .5 + shake * .5, 1), new V(-.4, .8, -.4), 1.1 * (1 - gone));
            else tool(c, 0, loot, new V(0, .5 * swell(span(age, 0, 14)) - .04 * age, -.09 * age), VfxMath.rotate(V.UP, LEFT, -age * .7), LEFT, .8 * (1 - gone));
            if (age != 0) return;
            if (struck) { circle(c, Layer.IMPACT, Paint.dust(0xF2F2E8, 1.2f), V.ZERO, V.FORWARD, .55, 14, 0); burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 14, .4); c.sound(Layer.IMPACT, "item.trident.hit", 1f, .9f); }
            else c.sound(Layer.IMPACT, "item.shield.block", .5f, 1.4f);
        }
    }

    // ---- demonstrations

    static Timeline scene(String skill) {
        Anchor hero = new Anchor(V.ZERO);
        return switch (skill) {
            case "halfling_luck" -> {
                Anchor lucky = new Anchor(V.ZERO);
                yield Timeline.of(100).each(age -> { if (age == 44) lucky.end(); if (age >= 44) hero.move(new V(1.5 * out(span(age, 44, 52)), .5 * swell(span(age, 44, 52)), 0)); })
                        .add(0, new Statue(hero, 100)).add(0, new Coin(lucky, 90)).add(44, new Lucky());
            }
            case "halfling_pot" -> {
                Anchor pot = new Anchor(new V(-1.3, 0, 1.3)); V foe = new V(0, 1.1, 3.4);
                Timeline line = Timeline.of(130).add(0, new Statue(hero, 130)).add(0, new Dummy(130), new V(0, 0, 3.4)).add(0, new HalflingKitchen.Kitchen(pot, 128), pot.start());
                for (int i = 0; i < HalflingKitchen.MOST; i++) line.add(14 + i * 11, new HalflingKitchen.Toss(i, foe, pot.at()), foe, pot.at().sub(foe));
                int full = 14 + 11 * (HalflingKitchen.MOST - 1) + HalflingKitchen.Toss.FLY;
                yield line.each(age -> { pot.phase = Math.clamp((age - 14 - HalflingKitchen.Toss.FLY + 11) / 11, 0, HalflingKitchen.MOST); if (age == full + HalflingKitchen.Dinner.EAT) pot.end(); })
                        .add(full, new HalflingKitchen.Dinner(pot.at(), V.FORWARD, java.util.List.of(hero), true, 3), pot.start());
            }
            case "halfling_steal" -> {
                int press = 62, fly = 3; V foe = new V(0, 0, 4), chest = new V(0, 1.1, 4), hand = new V(-.35, 1.3, .3); Anchor shot = new Anchor(hand).turn(chest.sub(hand)), thief = new Anchor(V.ZERO).turn(V.FORWARD);
                yield Timeline.of(100).each(age -> { if (age == press) thief.end(); if (age >= press) shot.move(hand.lerp(chest, span(age, press, press + fly))); if (age == press + fly) shot.end(); })
                        .add(0, new Statue(hero, 100)).add(0, new Dummy(100), foe).add(0, new Theft(thief, new Anchor(chest), "golden_sword", 90))
                        .add(press, new Flung(shot, "golden_sword"), hand, chest.sub(hand)).add(press + fly, new Returned("golden_sword", true), chest);
            }
            default -> null;
        };
    }
}
