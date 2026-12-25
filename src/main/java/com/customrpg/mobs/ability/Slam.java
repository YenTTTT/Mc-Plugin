package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Lifts two fists of stone, jumps, and comes down with everything: whoever stands close is hit and thrown. */
final class Slam extends Ability {
    private static final Key.Number RADIUS = new Key.Number("radius", 3.5, 2, 8), SHOVE = new Key.Number("shove", .5, 0, 1.2);
    /** How long a body is in the air after a jump. */
    private static final int AIR = 12;
    Slam() { super("slam", new Usual(9, 0, 3.5, 18, 1.4), RADIUS, SHOVE, TOUCH); }
    @Override double reach(AbilitySpec spec) { return RADIUS.of(spec); }
    @Override double escape(AbilitySpec spec) { return RADIUS.of(spec) - 1; }
    @Override public boolean sight() { return false; }
    @Override public void use(Cast c) {
        double radius = RADIUS.of(c.spec);
        Shape area = new Shape.Circle(c.at(), radius);
        c.hold();
        c.warn(area, c.windup);
        c.pose("slam_fists", new Fists(c, radius));
        c.act.later(Math.max(1, c.windup - AIR), () -> c.push(0, .44));
        c.act.later(c.windup, () -> {
            c.strike(area, 1, victim -> c.shove(victim, SHOVE.of(c.spec)));
            c.show("slam", area.at(), c.facing(), new Impact.Crater(c.palette, c.touch, radius));
            c.recover(12);
        });
    }

    /** Two big fists on long sleeves rise from the sides to above the head, tremble there, and drop. The ground already loosens. */
    private static final class Fists extends TrackedEffect {
        private static final V LEFT = new V(1, 0, 0);
        private final Palette palette;
        private final int ticks;
        private final double size, radius;
        Fists(Cast c, double radius) {
            super(c.anchor, c.windup + 3, 3);
            palette = c.palette; ticks = c.windup; size = c.self.size(); this.radius = radius;
        }
        @Override protected void draw(int age, double closing, Canvas c) {
            double up = smooth(span(age, 1, ticks - 5)), down = in(span(age, ticks - 4, ticks)), big = size * pop(span(age, 0, 6)) * (1 - closing);
            if (big < .03) return;
            for (int side = -1; side <= 1; side += 2) {
                double shake = .04 * up * (1 - down) * Math.sin(age * 2.3 + side);
                V at = new V(side * (1.02 - .42 * up + .35 * down) + shake, .75 + 2.1 * up * (1 - down) - .3 * down, .2 + .15 * up + .55 * down).mul(size);
                int slot = side < 0 ? 0 : 6;
                fist(c, slot, at, Quat.axis(LEFT, -1.2 * up + 2.4 * down), side, 1.5 * big);
                V shoulder = new V(side * .36, 1.4, 0).mul(size), sleeve = at.sub(shoulder);
                column(c, slot + 5, palette.cloth(), shoulder, sleeve, sleeve.length(), .3 * big, 0);
            }
            double loose = in(span(age, 4, ticks));
            for (int i = 0; i < 5; i++) {
                double a = i * Math.PI * 2 / 5 + .6 * noise(c.seed(), i);
                V at = VfxMath.polar(radius * (.55 + .25 * noise(c.seed(), i + 5)), a, .06 + .55 * loose * noise(c.seed(), i + 9) * (1 - down)).sub(new V(0, anchor.offset().y(), 0));
                c.model(12 + i, palette.stone(), at, (.14 + .16 * loose) * (1 - closing), Quat.axis(scatter(c.seed(), i), loose * 2 + i));
            }
            if (age == 0) c.sound(Layer.WARNING, "block.grindstone.use", .45f, .55f);
            if (age == ticks - AIR) c.sound(Layer.WARNING, "entity.breeze.jump", .5f, .6f);
        }
        private void fist(Canvas c, int slot, V at, Quat turn, int side, double big) {
            c.model(slot, palette.stone(), at, new V(.62, .5, .58).mul(big), turn);
            for (int i = 0; i < 3; i++) c.model(slot + 1 + i, i == 1 ? palette.bright() : Palette.DARK, at.add(turn.rotate(new V((i - 1) * .2, -.08, .32)).mul(big)), new V(.17, .3, .16).mul(big), turn);
            c.model(slot + 4, palette.stone(), at.add(turn.rotate(new V(-side * .34, -.04, .12)).mul(big)), new V(.16, .2, .36).mul(big), turn);
        }
    }
}
