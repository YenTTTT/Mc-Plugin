package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;

import static com.customrpg.vfx.VfxShapes.*;

/** Loses its temper once for the rest of the fight: faster, stronger, a little bigger, with horns and a burning back. */
final class Rage extends Ability {
    private static final Key.Number SPEED = new Key.Number("speed", .3, .1, .6), POWER = new Key.Number("power", .25, .1, .6);
    private static final double GROWTH = .1;
    /** As long as effects may last. The rage itself ends with the fight. */
    private static final int LONG = 5900;
    Rage() { super("rage", new Usual(120, 0, 32, 20, 0, .35), SPEED, POWER); }
    @Override double reach(AbilitySpec spec) { return 48; }
    @Override public boolean sight() { return false; }
    @Override public boolean ready(Actor self, Player target, AbilitySpec spec) { return !self.raging(); }
    @Override void check(AbilitySpec spec) { if (spec.below() >= 1) throw new IllegalArgumentException("rage 要寫 below，而且要小於 1，通常是 0.35"); }
    @Override public void use(Cast c) {
        c.hold();
        c.pose("rage_roar", new Roar(c));
        c.act.later(c.windup, () -> {
            Actor self = c.self;
            self.rage(POWER.of(c.spec), SPEED.of(c.spec));
            self.change(Attribute.SCALE, type, GROWTH);
            c.last("rage", VisualStage.v(self.body.getLocation()), c.facing(), new Temper(self.wear(type), c));
        });
        c.recover(c.windup + 6);
    }

    /** 4 slots. One horn on each side of the head. */
    private static void horns(Canvas c, Palette palette, double size, double tall, double grow) {
        for (int side = -1; side <= 1; side += 2) {
            V root = new V(side * .24 * size, tall * .95, .04 * size), knee = root.add(new V(side * .24, .16, 0).mul(size * grow));
            int slot = side < 0 ? 0 : 2;
            column(c, slot, palette.stone(), root, knee.sub(root), .34 * size * grow, .15 * size * grow, 0);
            column(c, slot + 1, palette.bright(), knee, new V(side * .12, 1, .1), .42 * size * grow, .09 * size * grow, .4);
        }
    }

    /** Horns grow, tusks break out of the ground one after the other, and at last the roar runs out as a ring. 24 models. */
    private static final class Roar extends TrackedEffect {
        private final Palette palette;
        private final double size, tall;
        private final int ticks;
        Roar(Cast c) { super(c.anchor, c.windup + 12, 10); palette = c.palette; size = c.self.size(); tall = c.self.body.getHeight(); ticks = c.windup; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (age < ticks) horns(c, palette, size, tall, .15 + .85 * span(age, 0, ticks));
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + .2, up = pop(span(age, i * ticks / 9.0, i * ticks / 9.0 + 5)) * (1 - in(closing));
                V out = VfxMath.polar(1, a, 0);
                crystal(c, 4 + i * 2, i % 2 == 0 ? palette.stone() : palette.bright(), out.mul((.75 + .3 * closing) * size).add(new V(0, -.1, 0)), out.mul(.45).add(new V(Math.sin(age * 1.9 + i) * .04, 1, 0)), (1 + .35 * (i % 2)) * size * up, .26 * size * up, a);
            }
            double wave = out(span(age, ticks - 1, ticks + 9));
            if (wave > 0) ring(c, 16, palette.glass(), new V(0, .5 * size, 0), V.UP, (.5 + 3.4 * wave) * size, 8, .34 * (1 - wave) + .01, .39);
            if (age == 0) c.sound(Layer.WARNING, "entity.ravager.stunned", .7f, .6f);
            if (age != ticks) return;
            burst(c, Layer.IMPACT, ParticleKind.LARGE_SMOKE, new V(0, 1.6 * size, 0), 8, .12);
            c.sound(Layer.IMPACT, "entity.ravager.roar", 1, (float) Math.clamp(1.5 - .45 * size, .6, 1.3));
        }
    }
    /** Horns and burning eyes at the head, and tongues of its colour that keep climbing from the shoulders. 12 models. */
    private static final class Temper extends TrackedEffect {
        private final Palette palette;
        private final double size, tall;
        Temper(Anchor body, Cast c) { super(body, LONG, 12); palette = c.palette; size = c.self.size() * (1 + GROWTH); tall = c.self.body.getHeight(); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grow = 1 - closing;
            if (grow < .03) return;
            horns(c, palette, size, tall, grow);
            for (int side = 0; side < 2; side++) c.model(10 + side, palette.bright(), new V((side == 0 ? -.13 : .13) * size, tall * .87, .29 * size), new V(.14, .07, .05).mul(size * grow), Quat.axis(V.FORWARD, side == 0 ? -.35 : .35));
            for (int i = 0; i < 6; i++) {
                int turn = age + i * 4;
                double t = turn % 24 / 24.0, a = Math.PI + (i - 2.5) * .85 + .3 * jitter(c.seed(), i + turn / 24);
                column(c, 4 + i, i % 2 == 0 ? palette.glass() : palette.bright(), VfxMath.polar(.42 * size, a, tall * (.45 + .4 * t)), VfxMath.polar(.35, a, 1), .95 * size * swell(t) * grow * span(age, 0, 12), .2 * size * swell(t), age * .15 + i);
            }
            if (age % 30 == 10) c.sound(Layer.BODY, "entity.warden.heartbeat", .6f, 1.3f);
        }
    }
}
