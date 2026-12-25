package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.util.Vector;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Leans back behind a lance, then races down a lane. Whoever is still in it gets run over. */
final class Lunge extends Ability {
    private static final Key.Number LENGTH = new Key.Number("length", 8, 4, 14), WIDTH = new Key.Number("width", 1.8, 1.2, 4), SHOVE = new Key.Number("shove", .6, 0, 1.5);
    private static final int NOTICE = 7;
    Lunge() { super("lunge", new Usual(8, 2, 8, 16, 1.2), LENGTH, WIDTH, SHOVE, TOUCH); }
    @Override double reach(AbilitySpec spec) { return LENGTH.of(spec); }
    @Override double escape(AbilitySpec spec) { return WIDTH.of(spec) / 2; }
    @Override public boolean moves() { return true; }
    @Override public void use(Cast c) {
        double length = LENGTH.of(c.spec), width = WIDTH.of(c.spec);
        int dash = (int) Math.ceil(length);
        c.hold();
        c.act.later(2, () -> c.push(-.16, 0));
        c.pose("lunge", new Lance(c, dash, width));
        c.aim(c.windup, NOTICE, () -> new Shape.Lane(c.at(), c.facing(), length, width), area -> {
            if (c.self.held()) { c.fail(); return; }
            V way = c.facing();
            Act run = c.combat.charge(c.self.body, new Vector(way.x(), 0, way.z()), length, dash, width / 2 - .4, victim -> {
                c.hit(victim, 1);
                c.shove(victim, SHOVE.of(c.spec));
            }, () -> c.last("lunge_stop", c.at(), way, new Impact.Crown(c.palette, c.touch, .7 + width * .3, "entity.ravager.step")));
            c.act.onEnd(finished -> run.stop());
            c.recover(dash + 10);
        });
    }

    /** A lance as long as a man, pulled back and then thrust ahead of the body, which leaves its outline behind. */
    private static final class Lance extends TrackedEffect {
        private static final int GHOSTS = 4;
        private final Palette palette;
        private final Touch touch;
        private final int ticks, dash;
        private final double size, width;
        private final List<V> past = new ArrayList<>();
        Lance(Cast c, int dash, double width) {
            super(c.anchor, c.windup + dash + 12, 8);
            palette = c.palette; touch = c.touch; ticks = c.windup; size = c.self.size(); this.dash = dash; this.width = width;
        }
        @Override public double extent() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double pull = smooth(span(age, 0, ticks - 3)), go = out(span(age, ticks - 2, ticks + 2)), big = pop(span(age, 0, 7)) * (1 - in(closing));
            double shake = .03 * pull * (1 - go) * Math.sin(age * 2.5);
            V hand = new V(shake, 1.02 * size, (.35 - .75 * pull + 1.3 * go) * size), way = new V(0, .16 * pull * (1 - go), 1).unit();
            double length = 2.3 * size * big;
            if (length > .1) {
                Shot.THORN.draw(c, 0, palette, hand.add(way.mul(length * .25)), way, length, age * .1);
                c.model(3, Palette.DARK, hand.sub(way.mul(length * .22)), new V(.5, .5, .12).mul(size * big), Quat.look(way).mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            }
            // Fins that open like the wake of a ship once it moves.
            double wake = go * (1 - span(age, ticks + dash - 2, ticks + dash + 4));
            for (int i = 0; i < 4 && wake > .05; i++) {
                V out = new V((i % 2 == 0 ? 1 : -1) * (.3 + width * .22), i < 2 ? .28 : -.34, -1);
                column(c, 4 + i, i < 2 ? palette.glass() : palette.bright(), hand.add(way.mul(length * .6)), out, (1.5 + width * .5) * wake * (.85 + .15 * Math.sin(age * 1.9 + i)), (i < 2 ? .16 : .07) * size, 0);
            }
            ghosts(c, age);
            if (age >= ticks && age < ticks + dash) {
                touch.adorn(c, 17, hand.add(way.mul(length * .5)).sub(new V(0, .3 * size, 0)), .8 * size, age);
                c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, palette.dust()), new V(.3 * jitter(c.seed(), age), .1, -.3));
                touch.mote(c, new V(0, .6, -.5), new V(0, .3, -1), .08);
            }
            if (age == 0) c.sound(Layer.WARNING, "item.crossbow.loading_middle", .7f, .6f);
            if (age == ticks - 1) { c.sound(Layer.IMPACT, "item.trident.riptide_2", .5f, .9f); c.sound(Layer.IMPACT, "entity.breeze.slide", .6f, .7f); touch.sound(c, .4f, .9f); }
        }
        private void ghosts(Canvas c, int age) {
            if (age > ticks && age <= ticks + dash && (age - ticks) % 2 == 1 && past.size() < GHOSTS) past.add(anchor.at());
            for (int i = 0; i < past.size(); i++) {
                double left = (1 - span(age, ticks + 4 + i * 2, ticks + 13 + i * 2)) * size;
                V at = c.local(past.get(i));
                if (left < .05) continue;
                c.model(8 + i * 2, palette.glass(), at.add(new V(0, .85 * size, 0)), new V(.5 * left, 1.1 * size, .26 * left), Quat.axis(new V(1, 0, 0), .25));
                c.model(9 + i * 2, palette.glass(), at.add(new V(0, 1.62 * size, .14 * size)), .38 * left, Quat.IDENTITY);
            }
        }
    }
}
