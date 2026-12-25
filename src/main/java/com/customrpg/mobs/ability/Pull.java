package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import static com.customrpg.vfx.VfxShapes.*;

/** Throws a hook on a chain, drags in whoever it catches, and bites. Missing leaves it open for a moment. */
final class Pull extends Ability {
    private static final Key.Number LENGTH = new Key.Number("length", 9, 5, 16), WIDTH = new Key.Number("width", 1.4, 1, 2.5);
    private static final int NOTICE = 7, BITE = 16;
    private static final double SPEED = 1.2, HOOK = .35, TEETH = 3.2;
    Pull() { super("pull", new Usual(11, 4, 9, 16, 1.3), LENGTH, WIDTH, TOUCH); }
    @Override double reach(AbilitySpec spec) { return LENGTH.of(spec); }
    @Override double escape(AbilitySpec spec) { return WIDTH.of(spec) / 2; }
    @Override public void use(Cast c) {
        double length = LENGTH.of(c.spec), width = WIDTH.of(c.spec);
        Hook hook = new Hook(c);
        c.hold();
        c.pose("pull", hook);
        c.aim(c.windup, NOTICE, () -> new Shape.Lane(c.at(), c.facing(), free(c, length), width), area -> {
            c.swing();
            int out = (int) Math.ceil(area.reach() / SPEED);
            hook.thrown = true;
            c.act.every(1, 1, out, i -> {
                if (hook.prey != null) return;
                double from = i * SPEED;
                hook.head = Math.min(area.reach(), from + SPEED);
                for (Player victim : c.combat.standing(c.self.body.getWorld(), new Shape.Lane(area.at().add(area.direction().mul(from)), area.direction(), SPEED + .3, width))) { drag(c, hook, victim); return; }
            });
            c.act.later(out + 1, () -> { if (hook.prey == null) hook.back = true; });
            c.recover(out + 16);
        });
    }
    private static double free(Cast c, double length) {
        V way = c.facing();
        return Math.max(2, c.combat.reach(c.place(c.at().add(new V(0, 1.1, 0))), new Vector(way.x(), 0, way.z()), length));
    }
    private static void drag(Cast c, Hook hook, Player victim) {
        hook.prey = victim;
        c.hit(victim, HOOK);
        double far = victim.getLocation().distance(c.self.body.getLocation());
        // Thrown through the air somebody lands about six times as far as this.
        c.combat.shove(victim, c.self.body.getLocation(), -Math.clamp((far - 1.8) / 6, .25, 2.2), .28);
        c.act.later(8, () -> {
            hook.bite = BITE;
            c.aim(BITE, 9, () -> new Shape.Cone(c.at(), c.facing(), TEETH, 110), area -> {
                c.strike(area, 1 - HOOK);
                c.recover(10);
            });
        });
    }

    /** The hook circles over the head like a lasso, flies out, and the chain comes back with somebody or without. 19 models. */
    private static final class Hook extends TrackedEffect {
        private static final int LINKS = 8;
        private final Palette palette;
        private final Touch touch;
        private final double size;
        private final int ticks;
        boolean thrown, back;
        double head;
        Player prey;
        int bite;
        private int bitten = -1;
        Hook(Cast c) { super(c.anchor, 120, 5); palette = c.palette; touch = c.touch; size = c.self.size(); ticks = c.windup; }
        @Override public double extent() { return 22; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grow = pop(span(age, 0, 6)) * (1 - closing);
            V hand = new V(-.5, 1.5, .3).mul(size), at, way;
            if (!thrown) {
                double turn = -age * .55, wide = (.6 + .7 * span(age, 0, ticks)) * size;
                hand = new V(-.3, 2.05, 0).mul(size);
                at = hand.add(VfxMath.polar(wide, turn, .12 * Math.sin(turn * 2)));
                way = VfxMath.polar(1, turn - 1.2, 0);
            }
            else if (prey != null) { at = c.local(VisualStage.v(prey.getLocation())).add(new V(0, 1, 0)); way = at.sub(hand); }
            else {
                if (back) head = Math.max(.6, head - 1.6);
                at = new V(0, 1.1, head);
                way = V.FORWARD;
            }
            if (grow < .05) return;
            boolean held = prey == null || bite == 0;
            if (held) {
                chain(c, 0, hand, at, LINKS, thrown ? .12 : .04, .95 * grow);
                barbs(c, at, way, grow);
            }
            if (bite > 0) jaw(c, age, grow);
            if (age % 6 == 0 && !thrown) c.sound(Layer.WARNING, "block.chain.step", .8f, .6f + age * .02f);
            if (thrown && head > 0 && head <= SPEED) { c.sound(Layer.IMPACT, "item.trident.throw", .9f, .7f); c.sound(Layer.IMPACT, "block.chain.break", .8f, .7f); }
        }
        private void barbs(Canvas c, V at, V way, double grow) {
            V ahead = way.length() < 1e-6 ? V.FORWARD : way.unit();
            Quat turn = orient(ahead, V.UP);
            column(c, 8, palette.stone(), at.sub(ahead.mul(.5 * size)), ahead, 1.2 * size * grow, .27 * size, .4);
            for (int i = -1; i <= 1; i += 2) {
                V side = turn.rotate(new V(i, 0, 0)), root = at.add(ahead.mul(.66 * size * grow));
                column(c, 10 + (i + 1) / 2, palette.bright(), root, side.mul(.85).sub(ahead.mul(.9)), .95 * size * grow, .18 * size, .3);
            }
        }
        /** Jaws open in front of the body and snap shut on the tick of the bite. */
        private void jaw(Canvas c, int age, double grow) {
            if (bitten < 0) { bitten = age + bite; c.sound(Layer.WARNING, "entity.ravager.ambient", .6f, .8f); }
            double since = age - bitten, open = since < -2 ? .25 + .85 * smooth(span(since, -bite, -4)) : 1.1 * (1 - out(span(since, -2, 0)));
            Pose.jaws(c, 11 + 1, palette, new V(0, 1.1, .25 + .9 * out(span(since, -3, 0))).mul(size), V.FORWARD, open, 1.9 * size * Math.min(grow, pop(span(since, -bite, -bite + 5))));
            if (since == 0) { c.sound(Layer.IMPACT, "entity.evoker_fangs.attack", 1, .7f); c.sound(Layer.IMPACT, "entity.phantom.bite", .8f, .6f); touch.sound(c, .4f, .9f); }
        }
    }
}
