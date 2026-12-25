package com.customrpg.mobs.ability;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.Locale;

import static com.customrpg.vfx.VfxShapes.*;

/** Things monsters throw and shoot, about one block long at size 1. Each takes 4 slots and points along a direction. */
enum Shot {
    ARROW {
        @Override void draw(Canvas c, int slot, Palette p, V at, V way, double size, double spin) {
            Quat turn = orient(way, V.UP).mul(Quat.axis(V.UP, spin));
            V axis = way.unit();
            c.model(slot, Palette.WOOD, at, new V(.075, 1, .075).mul(size), turn);
            c.model(slot + 1, p.stone(), at.add(axis.mul(.52 * size)), new V(.2, .2, .06).mul(size), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            c.model(slot + 2, p.bright(), at.sub(axis.mul(.42 * size)), new V(.28, .26, .03).mul(size), turn);
            c.model(slot + 3, p.glass(), at.sub(axis.mul(.42 * size)), new V(.03, .26, .28).mul(size), turn);
        }
    },
    BLADE {
        @Override void draw(Canvas c, int slot, Palette p, V at, V way, double size, double spin) {
            // Tumbles end over end like a thrown knife.
            V axis = VfxMath.rotate(way.unit(), V.UP.cross(way.unit()), spin);
            Quat turn = orient(axis, V.UP);
            c.model(slot, p.stone(), at.add(axis.mul(.12 * size)), new V(.17, .56, .045).mul(size), turn);
            c.model(slot + 1, p.bright(), at.add(axis.mul(.4 * size)), new V(.12, .12, .044).mul(size), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            c.model(slot + 2, Palette.DARK, at.sub(axis.mul(.18 * size)), new V(.32, .07, .09).mul(size), turn);
            c.model(slot + 3, Palette.WOOD, at.sub(axis.mul(.34 * size)), new V(.08, .26, .08).mul(size), turn);
        }
    },
    ROCK {
        @Override void draw(Canvas c, int slot, Palette p, V at, V way, double size, double spin) {
            Quat turn = Quat.axis(new V(1, .4, .2), spin);
            c.model(slot, p.stone(), at, .46 * size, turn);
            c.model(slot + 1, p.stone(), at.add(turn.rotate(new V(.2, .1, -.06)).mul(size)), .3 * size, turn.mul(Quat.axis(V.UP, .7)));
            c.model(slot + 2, Palette.DARK, at.add(turn.rotate(new V(-.15, -.14, .12)).mul(size)), .28 * size, turn.mul(Quat.axis(V.FORWARD, .6)));
            c.model(slot + 3, p.bright(), at.add(turn.rotate(new V(.02, .2, .16)).mul(size)), .14 * size, turn);
        }
    },
    THORN {
        @Override void draw(Canvas c, int slot, Palette p, V at, V way, double size, double spin) {
            V base = at.sub(way.unit().mul(.45 * size));
            column(c, slot, p.stone(), base, way, .5 * size, .24 * size, spin);
            column(c, slot + 1, p.stone(), base, way, .8 * size, .15 * size, spin + .5);
            column(c, slot + 2, p.bright(), base, way, 1.05 * size, .07 * size, spin + 1);
        }
    },
    ORB {
        @Override void draw(Canvas c, int slot, Palette p, V at, V way, double size, double spin) {
            c.model(slot, p.bright(), at, .34 * size, Quat.axis(new V(1, 1, 0), spin * 1.4));
            c.model(slot + 1, p.glass(), at, .58 * size, Quat.axis(new V(.3, 1, .5), -spin));
            V turning = VfxMath.polar(.46 * size, spin * 1.8, .1 * size);
            c.model(slot + 2, p.stone(), at.add(turning), .15 * size, Quat.axis(V.UP, spin * 2));
            c.model(slot + 3, p.stone(), at.sub(turning), .15 * size, Quat.axis(V.UP, spin * 2));
        }
    },
    FLASK {
        @Override void draw(Canvas c, int slot, Palette p, V at, V way, double size, double spin) {
            Quat turn = Quat.axis(V.UP.cross(way.length() < 1e-6 ? V.FORWARD : way).add(new V(1e-4, 0, 0)), spin);
            V up = turn.rotate(V.UP);
            c.model(slot, p.glass(), at, .5 * size, turn);
            c.model(slot + 1, p.bright(), at.sub(up.mul(.07 * size)), .34 * size, turn);
            c.model(slot + 2, p.glass(), at.add(up.mul(.34 * size)), new V(.2, .24, .2).mul(size), turn);
            c.model(slot + 3, Palette.WOOD, at.add(up.mul(.5 * size)), new V(.14, .14, .14).mul(size), turn);
        }
    };
    static final int SLOTS = 4;

    /** @param spin the angle it has turned by, for those that tumble or roll */
    abstract void draw(Canvas c, int slot, Palette palette, V at, V way, double size, double spin);
    String word() { return name().toLowerCase(Locale.ROOT); }
    static Shot of(String word) { return valueOf(word.toUpperCase(Locale.ROOT)); }

    /** A shot in the air, with a streak of the monster's colour behind it. */
    static final class Flight extends TrackedEffect {
        private final Palette palette;
        private final Touch touch;
        private final Shot shot;
        private final double size, spin;
        Flight(Anchor anchor, Palette palette, Touch touch, Shot shot, double size, double spin) {
            super(anchor, 200, 2);
            this.palette = palette; this.touch = touch; this.shot = shot; this.size = size; this.spin = spin;
        }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double big = size * (1 - closing);
            if (big < .05) return;
            shot.draw(c, 0, palette, V.ZERO, V.FORWARD, big, age * spin);
            for (int i = 0; i < 2; i++) {
                double tail = Math.min(age * .4, 1.3 - i * .45);
                if (tail > .05) column(c, 4 + i, i == 0 ? palette.glass() : palette.bright(), new V(0, 0, -.3 * big), new V(0, 0, -1), tail * big, (i == 0 ? .16 : .06) * big, age * .3);
            }
            touch.adorn(c, 6, new V(0, -.2 * big, -.5 * big), .55 * big, age * .5);
            touch.mote(c, new V(0, 0, -.6 * big), new V(0, .2, -1), .03);
        }
    }
    /** Where a shot ends: it bursts into pieces of itself. */
    static final class Smash implements Effect {
        private final Palette palette;
        private final Touch touch;
        private final double size;
        Smash(Palette palette, Touch touch, double size) { this.palette = palette; this.touch = touch; this.size = size; }
        @Override public int duration() { return 13; }
        @Override public void frame(int age, Canvas c) {
            blast(c, 0, 4, V.ZERO, size * .6, age / 9.0, palette.bright(), palette.glass(), palette.stone());
            debris(c, 5, palette.stone(), 4, V.ZERO, .13 * Math.sqrt(size), .2, age, .2 * size * (1 - span(age, 7, 13)) + .01);
            if (age > 0) return;
            burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 6, .25);
            for (int i = 0; i < 5; i++) touch.mote(c, V.ZERO, scatter(c.seed(), i), .12);
            c.sound(Layer.IMPACT, "item.trident.hit", .5f, 1.1f);
            touch.sound(c, .35f, 1.3f);
        }
    }
}
