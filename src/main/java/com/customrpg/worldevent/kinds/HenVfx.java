package com.customrpg.worldevent.kinds;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Pictures of the golden hen. */
final class HenVfx {
    static final int EGG = 200, LEAVE = 90;
    private static final Look GOLD = Look.block("gold_block"), SHINE = Look.block("ochre_froglight"), RED = Look.block("red_wool");
    private HenVfx() {}

    /**
     * Her regalia: a crown that is a little too big, a cape, and a tail of gold. The anchor's phase counts touches,
     * each makes her jump; its value is how far her wings are open when she leaves.
     */
    static final class Regalia extends TrackedEffect {
        private int touched, jumped = -100;
        Regalia(Anchor anchor, int ticks) { super(anchor, ticks, 8); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != touched) { touched = anchor.phase; jumped = age; }
            double here = pop(span(age, 0, 8)) * (1 - closing), start = span(age, jumped, jumped + 14), hop = swell(start), trot = Math.sin(age * 1.1);
            if (here < .03) return;
            V head = new V(.04 * trot, 2.16 + .9 * hop + .05 * Math.abs(trot), .62);
            Quat tilt = Quat.axis(V.FORWARD, .14 * trot + .5 * hop).mul(Props.turn(hop * 5));
            c.model(0, GOLD, head, new V(.5, .12, .5).mul(here), tilt);
            for (int i = 0; i < 5; i++) {
                V at = VfxMath.polar(.22, i * 1.2566, .17);
                c.model(1 + i, i == 0 ? SHINE : GOLD, head.add(tilt.rotate(at)), new V(.12, .26, .12).mul(here), tilt);
            }
            c.model(6, Look.block("redstone_block"), head.add(tilt.rotate(new V(0, .1, .25))), .1 * here, tilt);
            double wings = anchor.value;
            for (int i = 0; i < 3 && wings < .1; i++)
                c.model(7 + i, i == 2 ? Look.block("white_wool") : RED, new V(0, 1.62 - .25 * i, -.32 - .38 * i), new V(.9 + .12 * i, .06, .46).mul(here), Quat.axis(Props.X, -.5 - .12 * Math.sin(age * .5 - i)));
            for (int i = 0; i < 5; i++) {
                double fan = (i - 2) * .42;
                V base = new V(0, 1.3, -.75), dir = new V(Math.sin(fan), 1.05, -.75 + .08 * trot);
                column(c, 10 + i, i % 2 == 0 ? GOLD : SHINE, base, dir, (.85 - .07 * Math.abs(i - 2)) * here, .15 * here, 0);
            }
            // Wings of gold, seven feathers on each side.
            if (wings > .1) for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 7; i++) {
                double beat = .55 * Math.sin(age * .55), reach = (2.4 - .18 * i) * wings;
                V base = new V(side * (.35 + .28 * i * wings), 1.4 + beat * .12 * i, .1 - .16 * i);
                column(c, 16 + i + (side < 0 ? 0 : 7), i % 3 == 0 ? SHINE : GOLD, base, new V(side * 1.2, beat - .1 * i, -.5 - .16 * i), reach, .3 * wings, 0);
            }
            if (age % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), new V(jitter(age, 1) * .5, 1 + noise(age, 2), -.9));
            if (hop > 0 && start < .12) { burst(c, Layer.IMPACT, ParticleKind.WAX_ON, new V(0, 1.3, 0), 12, .2); for (int i = 0; i < 6; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.ITEM, "feather"), new V(0, 1.4, 0)); }
        }
    }
    /** An egg of gold rolls out, wobbles and waits. The anchor ended, somebody has it. */
    static final class Egg extends TrackedEffect {
        private final V out;
        Egg(Anchor anchor, V out) { super(anchor, EGG, 8); this.out = out; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double t = out(span(age, 0, 16)), hop = Math.abs(Math.sin(span(age, 0, 16) * Math.PI * 2)) * (1 - t) * 1.2, rest = age > 16 ? .22 * Math.sin(age * .35) * (age % 50 < 22 ? 1 : 0) : 0;
            V at = out.mul(t).sub(out).add(new V(0, .34 + hop + 1.4 * closing, 0));
            Quat turn = Quat.axis(new V(out.z(), 0, -out.x()).length() < 1e-6 ? Props.X : new V(out.z(), 0, -out.x()).unit(), (1 - t) * 9 + rest);
            double size = (1 - in(closing)) * Math.min(1, .3 + age / 6.0);
            if (size < .03) return;
            c.model(0, GOLD, at, new V(.4, .52, .4).mul(size), turn);
            c.model(1, GOLD, at, new V(.5, .34, .5).mul(size), turn.mul(Props.turn(.785)));
            c.model(2, SHINE, at.add(turn.rotate(new V(0, .24, 0)).mul(size)), new V(.26, .12, .26).mul(size), turn);
            if (age % 12 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), at.add(new V(0, .4, 0)));
            if (age == 0) c.sound(Layer.IMPACT, "entity.chicken.egg", .9f, .8f);
            if (age == 8 || age == 15) c.sound(Layer.IMPACT, "block.copper.hit", .5f, 1.7f);
        }
    }
}
