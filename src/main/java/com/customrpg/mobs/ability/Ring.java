package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** A rotor of blades reaches out from the monster. Right next to it one is as safe as far away. */
final class Ring extends Ability {
    private static final Key.Number RADIUS = new Key.Number("radius", 6.5, 3.5, 12), INNER = new Key.Number("inner", 2.6, 1.5, 8), SHOVE = new Key.Number("shove", .2, 0, 1.2);
    Ring() { super("ring", new Usual(10, 0, 6.5, 22, 1.4), RADIUS, INNER, SHOVE, TOUCH); }
    /** The safe middle grows with the ring unless it is written down. */
    private static double inner(AbilitySpec spec) { return spec.values().containsKey(INNER.name()) ? INNER.of(spec) : Math.max(INNER.min(), RADIUS.of(spec) * .4); }
    @Override double reach(AbilitySpec spec) { return RADIUS.of(spec); }
    @Override double escape(AbilitySpec spec) { return (RADIUS.of(spec) - inner(spec)) / 2; }
    @Override public boolean sight() { return false; }
    @Override void check(AbilitySpec spec) {
        if (RADIUS.of(spec) < inner(spec) + 1.5) throw new IllegalArgumentException("ring 的 radius 至少要比 inner 大 1.5，現在是 " + Key.plain(RADIUS.of(spec)) + " 和 " + Key.plain(inner(spec)));
    }
    @Override public void use(Cast c) {
        double inner = inner(c.spec), outer = RADIUS.of(c.spec);
        Shape area = new Shape.Ring(c.at(), inner, outer);
        c.hold();
        c.warn(area, c.windup);
        c.pose("ring", new Rotor(c, inner, outer));
        c.act.later(c.windup, () -> {
            c.swing();
            c.strike(area, 1, victim -> c.shove(victim, SHOVE.of(c.spec)));
            c.recover(12);
        });
    }

    /** Five blades turn around the waist, faster and faster, then leap outward and mow once around. */
    private static final class Rotor extends TrackedEffect {
        private static final int ARMS = 5, SAFE = 0x58D68D;
        private final Palette palette;
        private final Touch touch;
        private final double inner, outer, size;
        private final int ticks;
        Rotor(Cast c, double inner, double outer) {
            super(c.anchor, c.windup + 15, 5);
            palette = c.palette; touch = c.touch; size = c.self.size(); ticks = c.windup; this.inner = inner; this.outer = outer;
        }
        @Override public double extent() { return outer + 3; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double charge = smooth(span(age, 0, ticks - 5)), tuck = swell(span(age, ticks - 6, ticks + 1)), go = out(span(age, ticks - 1, ticks + 3)), left = 1 - in(closing);
            double wound = Math.min(age, ticks), angle = .05 * wound + .011 * wound * wound + 3.1 * out(span(age, ticks - 1, ticks + 11));
            double from = .7 * size + (inner - .7 * size) * go, to = (.95 + 1.1 * charge - .5 * tuck) * size;
            to += (outer - to) * go;
            double high = (.35 + .75 * charge - .45 * go) * size, middle = (from + to) / 2, length = (to - from) * left, wide = (.26 + .2 * go) * size;
            for (int i = 0; i < ARMS && length > .05; i++) {
                double a = angle + i * Math.PI * 2 / ARMS;
                V at = VfxMath.polar(middle, a, high + .05 * Math.sin(age * .7 + i));
                Quat turn = Quat.axis(V.UP, a).mul(Quat.axis(V.FORWARD, .22));
                c.model(i * 2, palette.stone(), at, new V(wide, .09, length), turn);
                c.model(i * 2 + 1, palette.bright(), at.add(VfxMath.polar(wide * .55, a + Math.PI / 2, -.02)), new V(.1 * size, .06, length * .97), turn);
                if (go > .2) crescent(c, 10 + i * 2, palette.glass(), new V(0, high, 0), V.UP, VfxMath.polar(1, a - .42, 0), middle, 44, 2, (to - from) * .55 * left);
                if (i < 3) touch.adorn(c, 20 + i, VfxMath.polar(to * .9, a, high), .7 * size * left, age * .4 + i);
                if (go > 0 && closing == 0) touch.mote(c, VfxMath.polar(middle, a, high), new V(0, 1, 0), .03);
            }
            // The quiet spot in the middle, in the colour every safe place has.
            if (age < ticks) for (int i = 0; i < 2; i++) mark(c, 30 + i, (int) (70 + 35 * Math.sin(age * .5)) << 24 | SAFE, new V(0, .05 + i * .01, 0), inner * 1.25, i * Math.PI / 4);
            if (age == 0) c.sound(Layer.WARNING, "block.grindstone.use", .5f, .8f);
            if (age == ticks / 2) c.sound(Layer.WARNING, "entity.breeze.whirl", .6f, .7f);
            if (age == ticks - 1) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .5f); c.sound(Layer.IMPACT, "item.trident.riptide_3", .4f, .8f); touch.sound(c, .4f, .9f); }
        }
    }
}
