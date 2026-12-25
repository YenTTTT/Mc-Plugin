package com.customrpg.mobs.ability;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** What several abilities do with the body before something happens. */
final class Pose {
    private static final V LEFT = new V(1, 0, 0);
    private Pose() {}

    /** Points at somebody: shards of its colour circle the raised hand and close in. 9 models. */
    static final class Beckon extends TrackedEffect {
        private final Palette palette;
        private final double size;
        private final int ticks;
        Beckon(Cast c) { super(c.anchor, c.windup + 5, 5); palette = c.palette; size = c.self.size(); ticks = c.windup; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grow = pop(span(age, 0, 6)) * (1 - closing), pull = in(span(age, ticks - 6, ticks));
            V hand = new V(-.45, 2.15, .25).mul(size);
            c.model(0, palette.bright(), hand, (.2 + .14 * pull) * size * grow, Quat.axis(new V(1, 1, 0), age * .3));
            for (int i = 0; i < 4; i++) {
                V around = VfxMath.polar((.5 - .28 * pull) * size, age * (.22 + .3 * pull) + i * Math.PI / 2, .1 * Math.sin(age * .4 + i));
                crystal(c, 1 + i * 2, i % 2 == 0 ? palette.stone() : palette.glass(), hand.add(around), around.add(new V(0, .35, 0)), .42 * size * grow, .12 * size, age * .1);
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.evoker.prepare_attack", .5f, .8f);
        }
    }

    /** What will be thrown swells in or above the hands, fed by splinters, and is drawn back for the throw. 8 models. */
    static final class Raise extends TrackedEffect {
        private final Palette palette;
        private final Shot shot;
        private final double size, big;
        private final int ticks;
        private final V from, to;
        /** @param from where it grows, and where it is drawn back to, for a monster of ordinary size */
        Raise(Cast c, Shot shot, int ticks, double big, V from, V to) {
            super(c.anchor, ticks + 1, 1);
            palette = c.palette; size = c.self.size(); this.shot = shot; this.ticks = ticks; this.big = big; this.from = from; this.to = to;
        }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            double grow = pop(span(age, 0, ticks * .6)), back = smooth(span(age, ticks - 5, ticks));
            V at = from.lerp(to, back).mul(size).add(new V(0, .04 * Math.sin(age * .7), 0));
            if (grow > .03) shot.draw(c, 0, palette, at, new V(0, .25, 1), big * grow, .3 * Math.sin(age * .6) + age * .04);
            for (int i = 0; i < 4; i++) {
                double t = ((age + i * 2) % 8) / 8.0, a = i * Math.PI / 2 + age / 8 * 1.1;
                V away = new V(Math.cos(a), Math.sin(a) * .8 + .2, .4 * jitter(c.seed(), i + age / 8)).mul((.5 + 1.1 * big) * (1 - in(t)));
                c.model(4 + i, i % 2 == 0 ? palette.stone() : palette.glass(), at.add(away.mul(size)), .2 * size * swell(.15 + t * .85) + .01, Quat.axis(scatter(c.seed(), i), age * .3));
            }
            if (age == 0) c.sound(Layer.WARNING, shot == Shot.FLASK ? "item.bottle.fill" : "block.respawn_anchor.charge", .6f, .6f);
        }
    }

    /** Lifts a stake with both hands and rams it into the ground in front of itself. 8 models. */
    static final class Stake extends TrackedEffect {
        private final Palette palette;
        private final double size;
        private final int ticks;
        Stake(Cast c, int after) { super(c.anchor, c.windup + after, 6); palette = c.palette; size = c.self.size(); ticks = c.windup; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double up = smooth(span(age, 0, ticks - 4)), down = in(span(age, ticks - 3, ticks)), grow = pop(span(age, 0, 7)) * (1 - closing);
            double foot = (.15 + 1.35 * up) * (1 - down) - .55 * down, lean = .22 * up * (1 - down);
            V base = new V(.02 * up * (1 - down) * Math.sin(age * 2.4), foot, .75 - .15 * up).mul(size), way = new V(0, 1, -lean).unit();
            double tall = 2.3 * size * grow;
            if (tall > .05) {
                column(c, 0, palette.stone(), base.add(way.mul(tall * .16)), way, tall * .84, .3 * size * grow, .4);
                column(c, 1, palette.bright(), base, way, tall * .24, .17 * size * grow, .4);
                column(c, 2, Palette.DARK, base.add(way.mul(tall * .62)), way, .2 * size, .42 * size * grow, .4);
                column(c, 3, palette.glass(), base.add(way.mul(tall * .9)), way, .34 * size * grow, .36 * size * grow, age * .1);
            }
            if (age >= ticks) debris(c, 4, palette.stone(), 4, new V(0, .1, .75 * size), .1, .3, age - ticks, .2 * (1 - closing) + .01);
            else for (int i = 0; i < 4; i++) {
                double near = span(age, 0, ticks - 4);
                V head = base.add(way.mul(tall * (.9 - .25 * i * (1 - near)))), around = VfxMath.polar((.95 - .6 * near) * size, age * (.18 + .25 * near) + i * Math.PI / 2, 0);
                column(c, 4 + i, i % 2 == 0 ? palette.bright() : palette.glass(), head.add(around), V.UP, .34 * size * grow, .1 * size, age * .2);
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.iron_golem.repair", .4f, .6f);
            if (age == ticks) c.sound(Layer.IMPACT, "block.anvil.place", .5f, .6f);
        }
    }

    /** One of 12 pieces a body falls into: where it sits, and what it is made of. */
    private static void piece(Canvas c, int i, Palette palette, V at, double size, double spin) {
        c.model(i, i % 3 == 0 ? palette.stone() : i % 3 == 1 ? palette.glass() : palette.bright(), at, new V(1, 1.35, .6).mul(size * (i % 3 == 2 ? .6 : 1)), Quat.axis(scatter(c.seed(), i), spin));
    }
    private static V home(int i, double size) { return VfxMath.polar((.24 + .12 * (i % 2)) * size, i * 2.4, (i + .8) / 12 * 1.75 * size); }
    /** Shards run up from the ground and cover the body until nothing is left to see of it. 12 models. */
    static final class Shroud extends TrackedEffect {
        private final Palette palette;
        private final double size;
        private final int ticks;
        Shroud(Cast c) { super(c.anchor, c.windup + 1, 1); palette = c.palette; size = c.self.size(); ticks = c.windup; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            for (int i = 0; i < 12; i++) {
                double t = smooth(span(age, i * ticks / 26.0, i * ticks / 26.0 + ticks * .5));
                V from = VfxMath.polar(1.25 * size, i * 2.4 + 2.4 * (1 - t), .08);
                piece(c, i, palette, from.lerp(home(i, size), t), (.14 + .24 * t) * size * pop(span(age, 0, 4)), age * .25 * (1 - .7 * t) + i);
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.illusioner.prepare_mirror", .7f, .8f);
        }
    }
    /** The body bursts into shards, or the other way round they gather and become a body. 12 models. */
    static final class Scatter implements Effect {
        private final Palette palette;
        private final double size;
        private final int ticks;
        private final boolean together;
        private final String sound;
        Scatter(Cast c, int ticks, boolean together, String sound) { palette = c.palette; size = c.self.size(); this.ticks = ticks; this.together = together; this.sound = sound; }
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, Canvas c) {
            double t = (age + 1.0) / ticks, gone = together ? 1 - out(t) : out(t);
            for (int i = 0; i < 12; i++) {
                V home = home(i, size), away = VfxMath.polar((.9 + .9 * noise(c.seed(), i)) * size, i * 2.4 + 1.1 * gone, home.y() + (.2 + .9 * noise(c.seed(), i + 20)) * size * gone);
                piece(c, i, palette, home.lerp(away, gone), .38 * size * (1 - .9 * gone) + .01, i + gone * 4);
            }
            if (age == 0) { c.sound(Layer.IMPACT, sound, .7f, .8f); burst(c, Layer.BODY, ParticleKind.SMOKE, new V(0, size, 0), 6, .05); }
        }
    }

    /** 8 slots. Two jaws of stone around a point, with teeth in front; open 0 is shut. */
    static void jaws(Canvas c, int slot, Palette palette, V at, V forward, double open, double size) {
        if (size < .05) return;
        for (int row = 0; row < 2; row++) {
            int up = row == 0 ? 1 : -1;
            Quat turn = Quat.look(forward).mul(Quat.axis(LEFT, -up * open * .75));
            c.model(slot + row * 4, palette.stone(), at.add(turn.rotate(new V(0, up * .17, .42)).mul(size)), new V(.86, .24, .95).mul(size), turn);
            for (int i = 0; i < 3; i++)
                c.model(slot + row * 4 + 1 + i, palette.bright(), at.add(turn.rotate(new V((i - 1) * .3, -up * .06, i == 1 ? .84 : .74)).mul(size)), new V(.13, .34, .13).mul(size), turn.mul(Quat.axis(V.UP, .78)));
        }
    }
}
