package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What flies and hangs about in the dark: moths, a moon, a nightcap. */
final class DarkElfNight {
    private DarkElfNight() {}
    private static final Look VIOLET = Look.block("purpur_block"), AMETHYST = Look.block("amethyst_block"), VEIL = Look.block("purple_stained_glass"), MOON = Look.block("pearlescent_froglight"), WOOL = Look.block("white_wool"), CLOTH = Look.block("purple_wool"), BODY = Look.block("gray_wool"), SHADOW = Look.block("black_stained_glass");
    private static final int POWDER = 0xE4D6FF;

    /** 7 slots. A sickle of a moon in the plane across the local z axis of the turn. */
    private static void moon(Canvas c, int slot, V center, Quat turn, double size) {
        if (size < .03) return;
        for (int i = 0; i < 7; i++) {
            double a = Math.toRadians(-108 + 36 * i), thick = .3 * Math.sin(Math.PI * (i + .7) / 7.4);
            c.model(slot + i, MOON, center.add(turn.rotate(new V(-Math.cos(a) * .36, Math.sin(a) * .4, 0).mul(size))), new V(thick, .27, .12).mul(size), turn.mul(Quat.axis(V.FORWARD, -a)));
        }
    }
    /** 6 slots. It sits on a place, its tip hangs to one side. */
    private static void nightcap(Canvas c, int slot, V place, Quat turn, double size, double nod) {
        if (size < .03) return;
        c.model(slot, WOOL, place.add(turn.rotate(new V(0, .08, 0).mul(size))), new V(1.12, .2, 1.12).mul(size), turn);
        V at = new V(0, .16, 0);
        for (int i = 0; i < 4; i++) {
            Quat lean = Quat.axis(V.FORWARD, -(.12 + .42 * i + nod * i * .3)); V way = lean.rotate(V.UP); double wide = .92 - .2 * i;
            c.model(slot + 1 + i, i % 2 == 0 ? CLOTH : VIOLET, place.add(turn.rotate(at.add(way.mul(.17)).mul(size))), new V(wide, .4, wide).mul(size), turn.mul(lean)); at = at.add(way.mul(.3));
        }
        c.model(slot + 5, WOOL, place.add(turn.rotate(at.mul(size))), .32 * size, turn.mul(Quat.axis(new V(1, 1, 0), .8)));
    }
    /** 5 slots. A moth that flies along the local z axis of the turn; flap 0 holds the wings flat, 1 nearly closed above the back. */
    private static void moth(Canvas c, int slot, V at, Quat turn, double size, double flap) {
        if (size < .04) return;
        c.model(slot, BODY, at, new V(.08, .08, .34).mul(size), turn);
        for (int s = -1; s <= 1; s += 2) {
            Quat wing = turn.mul(Quat.axis(V.FORWARD, s * (1.25 * flap - .15)));
            c.model(s < 0 ? slot + 1 : slot + 3, AMETHYST, at.add(wing.rotate(new V(s * .2, 0, .07).mul(size))), new V(.38, .03, .27).mul(size), wing.mul(Quat.axis(V.UP, -s * .35)));
            c.model(s < 0 ? slot + 2 : slot + 4, VIOLET, at.add(wing.rotate(new V(s * .13, -.01, -.13).mul(size))), new V(.24, .03, .2).mul(size), wing.mul(Quat.axis(V.UP, s * .4)));
        }
    }

    // ---- the trait

    /** A hem of shadow around the ankles of somebody nobody has noticed. */
    static final class Hem extends TrackedEffect {
        Hem(Anchor anchor) { super(anchor, VfxRuntime.MAX_DURATION, 8); }
        @Override public int sampleBudget() { return 8; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = out(span(age, 0, 8)) * (1 - closing);
            if (size < .04) return;
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + age * .02, sway = .06 * Math.sin(age * .13 + i * 1.9);
                c.model(i, i % 3 == 0 ? SHADOW : VEIL, VfxMath.polar(.5 + sway * .5 + .4 * closing, a, .28 + sway + .5 * closing), new V(.36, .42 * size, .04), Quat.look(VfxMath.polar(1, a, 0)).mul(Quat.axis(LEFT, -.18)));
            }
            if (age % 12 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.ASH), VfxMath.polar(.5, age, .3));
            if (age == 0) c.sound(Layer.DECORATION, "block.wool.step", .5f, .6f);
        }
    }

    // ---- moon powder

    /** A small moon leaves the open hand, turns over on its way and sheds powder until it hangs above the enemy's head. */
    static final class Powder extends TrackedEffect {
        static final int LAND = 8;
        private final Anchor goal;
        /** @param from the feet of the elf, looking at the enemy
         *  @param goal the top of the enemy's head */
        Powder(Anchor from, Anchor goal) { super(from, LAND + 1, 1); this.goal = goal; }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V hand = new V(-.42, 1.25, .75), end = Frame.facing(anchor.at(), anchor.direction(), 0).local(goal.at()).add(new V(0, .95, 0)); double t = smooth(span(age, 1, LAND));
            V at = hand.lerp(end, t).add(new V(0, .7 * swell(t), 0));
            moon(c, 0, at, Quat.axis(V.UP, Math.PI * (1 + t * 2)), .35 + .65 * t);
            for (int i = 0; i < (age < 3 ? 3 : 7); i++) c.point(Layer.BODY, Paint.dust(i % 3 == 0 ? 0xB477FF : POWDER, .9f), at.add(new V(.22 * jitter(c.seed(), age * 7 + i), -.15 * i * noise(c.seed(), age + i), .22 * jitter(c.seed(), age * 11 + i))));
            if (age == 0) { burst(c, Layer.WARNING, ParticleKind.END_ROD, hand, 5, .04); c.sound(Layer.WARNING, "block.amethyst_block.chime", 1f, .7f); c.sound(Layer.BODY, "entity.breeze.inhale", .3f, 1.6f); }
        }
    }
    /** The moon hangs over somebody with a nightcap on. Shown at his feet, facing the elf. */
    static final class Slumber extends TrackedEffect {
        /** The phase of the anchor once the {@link Alarm} has taken over the moon and the cap. */
        static final int WOKEN = 1;
        private final double height, head; private final boolean dozing;
        Slumber(Anchor anchor, int ticks, double height, double width, boolean dozing) { super(anchor, ticks, 6); this.height = height; head = Math.clamp(width * .92, .4, 1.6); this.dozing = dozing; }
        @Override public int sampleBudget() { return 40; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = pop(span(age, 0, 5)) * (1 - closing), breath = Math.sin(age * .13);
            if (size < .03 || anchor.phase == WOKEN) return;
            nightcap(c, 0, new V(0, height - .04, 0), Quat.axis(V.FORWARD, dozing ? -.3 : -.08 + .04 * breath), head * size, .5 + .3 * breath);
            moon(c, 6, new V(0, height + .9 + .05 * breath, 0), Quat.axis(V.UP, Math.PI + .5 * Math.sin(age * .05)), .85 * (1 - closing));
            for (int i = 0; i < 3; i++) {
                double t = ((age + i * 14) % 42) / 42.0, letter = .5 * (.5 + t) * swell(Math.min(1, t * 1.15)) * (1 - closing) * span(age, 4, 10); V at = new V(-.45 - .5 * t, height - .1 + 1.15 * t, .2 + .12 * Math.sin(age * .1 + i));
                // A letter can be read from one side only, so every one has a brother behind it.
                if (letter > .05) for (int side = 0; side < 2; side++) c.model(13 + i * 2 + side, Look.glyph("z", 0xFFE4D6FF), at, letter, Quat.axis(V.UP, side * Math.PI).mul(Quat.axis(V.FORWARD, side == 0 ? -.2 : .2)));
            }
            if (age % 3 == 0) for (int i = 0; i < 2; i++) c.point(Layer.BODY, Paint.dust(POWDER, .7f), new V(.5 * jitter(c.seed(), age + i), height + .7 * noise(c.seed(), age * 3 + i), .5 * jitter(c.seed(), age * 5 + i)));
            if (age == 0) { circle(c, Layer.IMPACT, Paint.dust(POWDER, 1.2f), new V(0, height + .3, 0), V.UP, .6, 16, 0); c.sound(Layer.IMPACT, "block.amethyst_block.resonate", 1f, .8f); c.sound(Layer.BODY, "entity.fox.sleep", 1f, .6f); }
            else if (age % 36 == 0) c.sound(Layer.DECORATION, "entity.fox.sleep", .6f, .6f);
        }
    }
    /** The moon drops on the sleeper's head and rings like an alarm clock; the nightcap takes off. The anchor is the top of the head. */
    static final class Alarm extends TrackedEffect {
        static final int DROP = 3;
        Alarm(Anchor anchor) { super(anchor, 24, 4); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double t = span(age, 0, DROP), fly = age - DROP;
            if (age < DROP) moon(c, 0, new V(0, .9 - .75 * in(t), 0), Quat.axis(V.UP, Math.PI).mul(Quat.axis(V.FORWARD, .8 * t)), .85);
            nightcap(c, 7, new V(0, fly < 0 ? 0 : .24 * fly - .011 * fly * fly, fly < 0 ? 0 : -.05 * fly), Quat.axis(LEFT, Math.max(0, fly) * .42), .55 * (1 - closing), 0);
            debris(c, 14, MOON, 9, new V(0, .1, 0), .17, .22, fly, fly < 0 ? .001 : .2 * (1 - span(age, 12, 20)) + .004); debris(c, 24, AMETHYST, 5, new V(0, .1, 0), .13, .28, fly, fly < 0 ? .001 : .15 * (1 - span(age, 12, 20)) + .004);
            if (age != DROP) return;
            c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xE4D6FF), new V(0, .2, 0)); burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, .1, 0), 14, .4); circle(c, Layer.IMPACT, Paint.dust(POWDER, 1.4f), new V(0, .1, 0), V.UP, .9, 20, 0);
            c.sound(Layer.IMPACT, "block.bell.use", 1f, 1.7f); c.sound(Layer.IMPACT, "block.amethyst_block.break", 1f, .7f); c.sound(Layer.BODY, "entity.player.attack.crit", 1f, .7f);
        }
    }

    // ---- moths

    /** A swarm of moths where somebody was. In front of the eyes they fly low, or he would see nothing else. */
    static final class Moths extends TrackedEffect {
        private final int swarm;
        Moths(Anchor anchor, int ticks, int swarm) { super(anchor, ticks, 6); this.swarm = swarm; }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double apart = (.5 + .5 * out(span(age, 0, 6))) * (1 - in(closing)), size = pop(span(age, 0, 4)) * (1 - in(closing));
            for (int i = 0; i < swarm; i++) {
                double a = i * Math.PI * 2 / swarm + age * .1 * (i % 2 == 0 ? 1 : .8), front = Math.max(0, Math.cos(a)), high = .45 + 1.25 * noise(c.seed(), i) + .16 * Math.sin(age * .3 + i * 2), y = high + (Math.min(high, .6) - high) * Math.min(1, front * 1.7);
                V at = VfxMath.polar((1.05 + .35 * noise(c.seed(), i + 20) + .35 * front) * apart + .1, a, .6 + (y - .6) * apart);
                moth(c, i * 5, at, Quat.axis(V.UP, .5 * Math.sin(age * .22 + i * 1.7)).mul(Quat.axis(LEFT, -.25)), (.95 + .5 * noise(c.seed(), i + 40)) * size, .5 + .5 * Math.sin(age * 1.1 + i * 1.3));
                if ((age + i) % 4 == 0) c.point(Layer.BODY, Paint.dust(i % 2 == 0 ? POWDER : 0x9A5CD6, .7f), at.sub(new V(0, 0, .3)));
            }
            if (age < 5) for (int i = 0; i < 8; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.WITCH, scatter(c.seed() + age, i), .06), new V(.25 * jitter(c.seed(), age * 9 + i), 1.5 * noise(c.seed(), age * 5 + i), -.1));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.illusioner.mirror_move", .8f, 1.3f); c.sound(Layer.BODY, "entity.phantom.flap", .9f, 1.6f); }
            else if (age % 6 == 0) c.sound(Layer.DECORATION, "entity.phantom.flap", .3f, 1.9f);
        }
    }
    /** Three small ones that sit on somebody and nibble, then fly home. */
    static final class Clinging extends TrackedEffect {
        private final Anchor home; private final double sits;
        Clinging(Anchor anchor, Anchor home, int ticks, double width) { super(anchor, ticks, 8); this.home = home; sits = width / 2 + .1; }
        @Override public int sampleBudget() { return 30; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V back = Frame.facing(anchor.at(), anchor.direction(), 0).local(home.at()).add(new V(0, .3, 0));
            if (back.length() > 18) back = back.unit().mul(18);
            for (int i = 0; i < 3; i++) {
                double a = i * 2.1 + .6, t = smooth(span(closing, .1 * i, .8 + .1 * i)); V seat = VfxMath.polar(sits, a, .3 * (i - 1)), at = seat.lerp(back, t).add(new V(.4 * Math.sin(t * 9 + i) * (1 - t), .5 * swell(t), 0));
                moth(c, i * 5, at, t > 0 ? Quat.look(back.sub(seat)) : Quat.look(VfxMath.polar(1, a, 0)).mul(Quat.axis(LEFT, -1.35)), .72 * out(span(age, 0, 3)) * (1 - .8 * in(t)), t > 0 ? .5 + .5 * Math.sin(age * 1.3 + i) : .25 + .25 * Math.sin(age * .5 + i * 2));
            }
            if (age == 0 || closing > 0 && closing < .2) { burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 8, .25); burst(c, Layer.IMPACT, ParticleKind.WITCH, V.ZERO, 6, .1); c.sound(Layer.IMPACT, "block.wool.break", 1f, .8f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .5f, 1.6f); }
        }
    }
    /** Somebody again: strips of dusk fall from the shoulders to the ground. */
    static final class Whole implements Effect {
        @Override public int duration() { return 14; }
        @Override public void frame(int age, Canvas c) {
            double fall = in(span(age, 0, 9)), gone = in(span(age, 8, 14));
            // None of the strips falls before the eyes.
            for (int i = 0; i < 7; i++) {
                double a = Math.PI * (.32 + 1.36 * i / 6), top = 2.15 - 1.9 * fall;
                c.model(i, i == 2 || i == 4 ? VIOLET : VEIL, VfxMath.polar(.62 + .35 * fall, a, top / 2), new V(.4 * (1 - gone) + .01, top, .05), Quat.look(VfxMath.polar(1, a, 0)));
            }
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.WITCH, new V(0, .8, -.2), 14, .14); wave(c, Layer.BODY, ParticleKind.ASH, new V(0, .1, 0), 14, .12); c.sound(Layer.IMPACT, "entity.illusioner.mirror_move", .8f, .8f); c.sound(Layer.BODY, "item.armor.equip_leather", 1f, .7f); }
        }
    }
}
