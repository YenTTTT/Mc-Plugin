package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** A circle creeps along under somebody's feet, stops, and then something falls on it or breaks out of it. */
final class Mark extends Ability {
    private static final Key.Number RADIUS = new Key.Number("radius", 2, 1.2, 5), COUNT = new Key.Number("count", 1, 1, 5);
    private static final Key.Word FROM = new Key.Word("from", "sky", "ground");
    Mark() { super("mark", new Usual(8, 0, 14, 20, 1.2), RADIUS, COUNT, FROM, TOUCH); }
    @Override double reach(AbilitySpec spec) { return 24; }
    @Override double escape(AbilitySpec spec) { return RADIUS.of(spec); }
    @Override public void use(Cast c) {
        c.hold();
        c.pose("mark_call", new Pose.Beckon(c));
        one(c, 0, c.windup);
    }
    private void one(Cast c, int turn, int ticks) {
        double radius = RADIUS.of(c.spec);
        int count = COUNT.whole(c.spec), notice = Cast.notice(radius);
        Anchor spot = new Anchor(c.prey(24));
        if (ticks > notice) c.act.every(1, 1, ticks - notice, i -> spot.move(c.prey(24)));
        c.show("mark", spot.start(), V.FORWARD, FROM.of(c.spec).equals("sky") ? new Plunge(spot, c, radius, ticks) : new Eruption(spot, c, radius, ticks));
        c.aim(ticks, notice, () -> new Shape.Circle(spot.at(), radius), area -> {
            c.strike(area, 1.0 / count);
            if (turn + 1 < count) one(c, turn + 1, notice + 4);
            else c.recover(8);
        });
    }

    /** A blade longer than a man hangs over the mark, point down. It falls in four ticks and stays in the ground. */
    private static final class Plunge extends TrackedEffect {
        private static final double HIGH = 6.5;
        private final Palette palette;
        private final Touch touch;
        private final double radius, length;
        private final int ticks;
        Plunge(Anchor spot, Cast c, double radius, int ticks) {
            super(spot, ticks + 22, 7);
            palette = c.palette; touch = c.touch; this.radius = radius; this.ticks = ticks; length = 2.2 + radius * 1.1;
        }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grow = pop(span(age, 1, 9)) * (1 - in(closing)), fall = in(span(age, ticks - 4, ticks)), after = age - ticks;
            double tip = HIGH * (1 - fall) - .3 * length * out(span(age, ticks, ticks + 2)) + .12 * Math.sin(age * .3) * (1 - fall);
            double sway = after > 0 ? .1 * Math.sin(after * 1.5) * Math.exp(-after * .22) : 0;
            V down = new V(sway, -1, sway * .6).unit();
            if (grow > .05) Weapon.BLADE.draw(c, 0, palette, new V(0, tip, 0).sub(down.mul(length * .88 * grow)), down, VfxMath.polar(1, .25 * Math.min(age, ticks - 8), 0), length * grow);
            // A plumb line ties the blade to its mark.
            if (after < 0 && age > 4) column(c, 6, palette.glass(), V.ZERO, V.UP, Math.max(.1, tip), .045, 0);
            if (after >= 0) broken(c, (int) after, age);
            if (age == 1) c.soundAt(Layer.WARNING, new V(0, 2, 0), "block.beacon.power_select", .4f, .7f);
            if (age == ticks - 4) c.sound(Layer.WARNING, "item.trident.throw", .8f, .6f);
        }
        private void broken(Canvas c, int after, int age) {
            double gone = in(span(after, 10, 21));
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + .3 * jitter(c.seed(), i), up = pop(span(after, 0, 4));
                c.model(7 + i, i % 2 == 0 ? palette.stone() : Palette.DARK, VfxMath.polar(radius * .55, a, .12 * up - gone * .5), new V(radius * .42, .16, radius * .4),
                        Quat.axis(V.UP, a).mul(Quat.axis(new V(1, 0, 0), -.55 * up)));
            }
            debris(c, 13, palette.bright(), 4, new V(0, .2, 0), .12, .32, after, .16 * (1 - span(after, 10, 18)) + .01);
            for (int i = 0; i < 2; i++) touch.adorn(c, 17 + i, VfxMath.polar(radius * .5, i * Math.PI + 1, 0), .9 * envelope(after, 3, 20, 8), age * .2 + i);
            if (after > 0) return;
            wave(c, Layer.IMPACT, ParticleKind.DUST_PLUME, new V(0, .2, 0), 8, .16);
            c.sound(Layer.IMPACT, "item.trident.hit_ground", 1, .6f);
            c.sound(Layer.IMPACT, "item.mace.smash_ground", .6f, .8f);
            touch.sound(c, .4f, .9f);
        }
    }

    /** The ground swells and trembles, then spikes break through it. */
    private static final class Eruption extends TrackedEffect {
        private final Palette palette;
        private final Touch touch;
        private final double radius;
        private final int ticks;
        Eruption(Anchor spot, Cast c, double radius, int ticks) { super(spot, ticks + 20, 6); palette = c.palette; touch = c.touch; this.radius = radius; this.ticks = ticks; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (age >= ticks) { spikes(c, age - ticks, age); return; }
            double swell = in(span(age, 0, ticks));
            for (int i = 0; i < 7; i++) {
                double a = i * 2.4, shake = .05 * swell * Math.sin(age * 2.1 + i * 2);
                c.model(i, i % 3 == 0 ? palette.bright() : palette.stone(), VfxMath.polar(radius * (.15 + .11 * i), a, .02 + .28 * swell * noise(c.seed(), i) + shake), (.18 + .3 * swell) * (1 - closing), Quat.axis(scatter(c.seed(), i), .4 * i + shake * 3));
            }
            if (age == 1) c.sound(Layer.WARNING, "entity.warden.dig", .4f, 1.2f);
        }
        private void spikes(Canvas c, int after, int age) {
            double sink = in(span(after, 9, 20));
            for (int i = 0; i < 5; i++) {
                double a = i * Math.PI / 2 + .4 + .2 * jitter(c.seed(), i), up = pop(span(after - (i == 0 ? 0 : 1 + i % 2), 0, 4)) * (1 - sink), tall = (i == 0 ? 1.5 : .95 + .25 * noise(c.seed(), i + 5)) * radius * up;
                if (tall < .05) continue;
                V base = i == 0 ? new V(0, -.1, 0) : VfxMath.polar(radius * .55, a, -.1), way = i == 0 ? new V(.08, 1, 0) : VfxMath.polar(.4, a, 1);
                Shot.THORN.draw(c, i * Shot.SLOTS, palette, base.add(way.unit().mul(tall * .45)), way, tall, i);
            }
            debris(c, 20, palette.stone(), 4, new V(0, .3, 0), .13, .36, after, .24 * (1 - span(after, 10, 18)) + .01);
            for (int i = 0; i < 2; i++) touch.adorn(c, 24 + i, VfxMath.polar(radius * .4, i * Math.PI + 1, 0), .9 * envelope(after, 3, 18, 8), age * .2 + i);
            if (after > 0) return;
            for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, palette.dust()), VfxMath.polar(radius * .6, i * Math.PI / 5, .3));
            c.sound(Layer.IMPACT, "entity.evoker_fangs.attack", .9f, .6f);
            c.sound(Layer.IMPACT, "item.mace.smash_ground", .5f, .9f);
            touch.sound(c, .4f, .9f);
        }
    }
}
