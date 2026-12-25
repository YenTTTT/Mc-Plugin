package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Crouches, jumps to where its target stood, and lands claws first. */
final class Leap extends Ability {
    private static final Key.Number RADIUS = new Key.Number("radius", 2.5, 1.5, 6), SHOVE = new Key.Number("shove", .4, 0, 1.2);
    private static final int CROUCH = 6;
    Leap() { super("leap", new Usual(10, 4, 11, 22, 1.3), RADIUS, SHOVE, TOUCH); }
    /** Ticks in the air; the place is fixed when it takes off. */
    private static int air(AbilitySpec spec) { return Math.max(12, Cast.notice(RADIUS.of(spec))); }
    @Override double reach(AbilitySpec spec) { return 18; }
    @Override double escape(AbilitySpec spec) { return RADIUS.of(spec); }
    @Override public boolean moves() { return true; }
    @Override void check(AbilitySpec spec) {
        if (spec.windup() < air(spec) + CROUCH) throw new IllegalArgumentException("leap 這麼大的範圍，windup 至少要 " + (air(spec) + CROUCH) + "，從蹲下到落地要這麼久，現在是 " + spec.windup());
    }
    @Override public void use(Cast c) {
        double radius = RADIUS.of(c.spec), most = c.spec.far() + 1;
        int air = air(c.spec);
        c.hold();
        c.pose("leap", new Pounce(c, c.windup - air, air));
        c.aim(c.windup, air, () -> new Shape.Circle(c.prey(most), radius), area -> {
            if (c.self.held()) { c.fail(); return; }
            Act flight = c.combat.leap(c.self.body, c.place(area.at()), air, () -> {});
            c.act.onEnd(finished -> { if (!finished) flight.stop(); });
        }, area -> {
            c.strike(area, 1, victim -> c.shove(victim, SHOVE.of(c.spec)));
            c.show("leap_land", area.at(), c.facing(), new Impact.Crown(c.palette, c.touch, radius, "item.mace.smash_ground"));
            c.recover(10);
        });
    }

    /** Two sets of claws: drawn back while it crouches, stretched out in front while it falls on somebody. */
    private static final class Pounce extends TrackedEffect {
        private final Palette palette;
        private final Touch touch;
        private final int crouch, air;
        private final double size;
        private final Deque<V> past = new ArrayDeque<>();
        Pounce(Cast c, int crouch, int air) {
            super(c.anchor, crouch + air + 6, 5);
            palette = c.palette; touch = c.touch; size = c.self.size(); this.crouch = crouch; this.air = air;
        }
        @Override public double extent() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grow = pop(span(age, 0, 6)) * (1 - closing), strike = smooth(span(age, crouch, crouch + air * .6));
            for (int side = -1; side <= 1 && grow > .03; side += 2) {
                V away = new V(side * .45, .75, -.7).unit(), ahead = new V(side * .1, -.5, 1).unit();
                V along = away.lerp(ahead, strike).unit(), root = new V(side * (.62 - .1 * strike), (.85 + .45 * strike) * size + .03 * Math.sin(age * 2.2), .1 + .35 * strike);
                Weapon.CLAW.draw(c, side < 0 ? 0 : 6, palette, root, along, new V(side, .15, 0), 1.35 * size * grow);
            }
            if (age < crouch) for (int i = 0; i < 5; i++) {
                double a = i * Math.PI * 2 / 5, rise = (age * .06 + noise(c.seed(), i)) % 1;
                c.model(12 + i, palette.stone(), VfxMath.polar((.9 - .35 * rise) * size, a, .08 + rise * .5), .16 * size * Math.sin(Math.PI * rise), Quat.axis(scatter(c.seed(), i), age * .2));
            }
            else tail(c, closing);
            if (age == 0) c.sound(Layer.WARNING, "entity.ravager.step", .7f, .6f);
            if (age == crouch) { c.sound(Layer.WARNING, "entity.phantom.swoop", .7f, .7f); c.sound(Layer.BODY, "entity.breeze.jump", .4f, .8f); }
        }
        /** The arc it has flown, thinner the older it is. */
        private void tail(Canvas c, double closing) {
            past.addFirst(anchor.at().add(new V(0, .9 * size, 0)));
            if (past.size() > 6) past.removeLast();
            List<V> points = List.copyOf(past);
            for (int i = 1; i < points.size(); i++)
                c.beam(11 + i, i < 3 ? palette.bright() : palette.glass(), c.local(points.get(i - 1)), c.local(points.get(i)), (.36 - .055 * i) * size * (1 - closing));
            touch.mote(c, new V(0, .8 * size, 0), new V(0, 0, -1), .04);
        }
    }
}
