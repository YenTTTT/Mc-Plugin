package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Raises a shield and comes closer behind it. It turns slowly: whoever walks around it hits the bare back. */
final class Guard extends Ability {
    private static final Key.Number TIME = new Key.Number("time", 4, 2, 8), BLOCK = new Key.Number("block", .7, .3, .9), ARC = new Key.Number("arc", 130, 60, 180);
    /** Degrees a tick. Walking around it from close by is faster. */
    private static final double TURN = 2.5;
    Guard() { super("guard", new Usual(14, 0, 10, 8, 0), TIME, BLOCK, ARC); }
    @Override double reach(AbilitySpec spec) { return 24; }
    @Override public void use(Cast c) {
        int time = TIME.ticks(c.spec);
        Wall wall = new Wall(c, time, ARC.of(c.spec));
        c.hold(.55);
        c.pose("guard", wall);
        c.act.onEnd(finished -> c.self.shield(null));
        c.act.later(c.windup, () -> {
            c.fix(c.facing());
            c.free();
            c.self.shield(new Shield(c::facing, ARC.of(c.spec), BLOCK.of(c.spec)));
            c.whenStruck(from -> { if (c.self.guarded(from) < 1) wall.rings = true; });
            c.act.every(1, 1, time, i -> c.fix(c.toward(TURN)));
        });
    }

    /** Three heavy plates swing from the back to the front, and a blade of colour on the ground shows how far they cover. 15 models. */
    private static final class Wall extends TrackedEffect {
        private final Palette palette;
        private final double size, arc;
        private final int ticks;
        boolean rings;
        private int struck = -20;
        Wall(Cast c, int time, double arc) { super(c.anchor, c.windup + time + 7, 7); palette = c.palette; size = c.self.size(); ticks = c.windup; this.arc = arc; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (rings) { rings = false; struck = age; ring(c); }
            double grow = pop(span(age, 0, 5)) * (1 - in(closing)), swing = (1 - smooth(span(age, 0, ticks))) * 2.5, recoil = 1 - out(span(age, struck, struck + 6));
            if (grow < .05) return;
            double far = (.8 - .24 * recoil) * size, middle = (.98 + .5 * Math.sin(Math.PI * span(age, 0, ticks)) - .5 * closing) * size, big = size * grow;
            for (int i = -1; i <= 1; i++) {
                double a = swing + i * .72, tall = i == 0 ? 1.75 : 1.4;
                Quat turn = Quat.axis(V.UP, a);
                V at = VfxMath.polar(far + (i == 0 ? .08 * size : 0), a, middle);
                c.model(i + 1, palette.stone(), at, new V(.62, tall, .1).mul(big), turn);
                c.model(i + 4, palette.bright(), at.add(new V(0, tall / 2 * big, 0)), new V(.66, .09, .15).mul(big), turn);
                c.model(i + 7, palette.bright(), at.sub(new V(0, tall / 2 * big, 0)), new V(.66, .09, .15).mul(big), turn);
            }
            Quat face = Quat.axis(V.UP, swing);
            V front = VfxMath.polar(far + .15 * size, swing, middle + .08 * size);
            c.model(9, struck == age ? palette.bright() : Palette.DARK, front, new V(.13, 1.3, .07).mul(big), face);
            c.model(10, palette.bright(), front.add(face.rotate(new V(0, 0, .05 * big))), new V(.36, .36, .12).mul(big * (1 + .5 * recoil)), face.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            if (age >= ticks) crescent(c, 11, palette.glass(), new V(0, .07, 0), V.UP, V.FORWARD, 1.55 * size, arc, 4, .34 * (1 - closing) * (1 + .6 * recoil));
            if (age == 0) c.sound(Layer.WARNING, "item.armor.equip_netherite", .8f, .7f);
            if (age == ticks) c.sound(Layer.IMPACT, "block.anvil.place", .35f, .8f);
        }
        private void ring(Canvas c) {
            burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, 1.1 * size, size), 6, .3);
            c.sound(Layer.IMPACT, "item.shield.block", .9f, .8f);
        }
    }
}
