package com.customrpg.mobs.ability;

import com.customrpg.mobs.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.entity.Player;

import java.util.Comparator;

import static com.customrpg.vfx.VfxShapes.*;

/** Ties a thread to the most wounded friend and heals it. Stun or wound the healer, or drive the two apart, and it tears. */
final class Mend extends Ability {
    private static final Key.Number AMOUNT = new Key.Number("amount", .25, .05, .5), TIME = new Key.Number("time", 3, 1, 5), RADIUS = new Key.Number("radius", 10, 4, 14);
    /** Friends below this share of their health are worth it; this much taken from the healer tears the thread. */
    private static final double WOUNDED = .7, PAIN = .08, SLACK = 3;
    private static final int STEP = 10;
    Mend() { super("mend", new Usual(14, 0, 20, 14, 0), AMOUNT, TIME, RADIUS); }
    @Override double reach(AbilitySpec spec) { return 24; }
    @Override public boolean sight() { return false; }
    @Override public boolean ready(Actor self, Player target, AbilitySpec spec) { return patient(self, spec) != null; }
    private static Actor patient(Actor self, AbilitySpec spec) {
        return self.pack.near(self.body.getLocation(), RADIUS.of(spec)).stream().filter(friend -> friend != self && friend.health() < WOUNDED).min(Comparator.comparingDouble(Actor::health)).orElse(null);
    }
    @Override public void use(Cast c) {
        Actor friend = patient(c.self, c.spec);
        if (friend == null) { c.fail(); return; }
        int time = TIME.ticks(c.spec);
        // Bosses have so much health that the same share would undo a minute of fighting.
        double share = AMOUNT.of(c.spec) * STEP / time * (friend.kind.tier() == MobKind.Tier.BOSS ? .2 : 1), health = c.self.health();
        c.hold();
        c.fix(toward(c, friend));
        c.pose("mend_call", new Pose.Beckon(c));
        c.act.later(c.windup, () -> {
            c.pose("mend", new Strand(c, friend, time));
            c.act.every(1, 1, time, i -> {
                if (!friend.alive() || far(c, friend) > RADIUS.of(c.spec) + SLACK || c.self.health() < health - PAIN) { c.fail(); return; }
                c.fix(toward(c, friend));
                if (i % STEP == STEP - 1) friend.heal(share);
            });
        });
    }
    private static V toward(Cast c, Actor friend) {
        V way = VisualStage.v(friend.body.getLocation()).sub(VisualStage.v(c.self.body.getLocation()));
        return Math.hypot(way.x(), way.z()) < .1 ? c.facing() : new V(way.x(), 0, way.z()).unit();
    }
    private static double far(Cast c, Actor friend) {
        return friend.body.getWorld().equals(c.self.body.getWorld()) ? friend.body.getLocation().distance(c.self.body.getLocation()) : Double.MAX_VALUE;
    }

    /** A wavering thread from the raised hand to the friend's chest; beads run along it and splinters climb the friend. 19 models. */
    private static final class Strand extends TrackedEffect {
        private final Palette palette;
        private final double size, other;
        private final Actor friend;
        Strand(Cast c, Actor friend, int time) { super(c.anchor, time + 7, 7); palette = c.palette; size = c.self.size(); other = friend.size(); this.friend = friend; }
        @Override public double extent() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grow = out(span(age, 0, 6)) * (1 - closing);
            if (grow < .04) return;
            V hand = new V(-.45, 2.15, .25).mul(size), feet = c.local(VisualStage.v(friend.body.getLocation())), heart = feet.add(new V(0, other, 0));
            crystal(c, 0, palette.bright(), hand.sub(new V(0, .25 * size, 0)), V.UP, .6 * size * grow, .24 * size, age * .12);
            double rise = .35 + .07 * heart.sub(hand).length(), reach = out(span(age, 0, 6));
            V last = hand;
            for (int i = 1; i <= 8; i++) {
                V next = point(hand, heart, rise, reach * i / 8.0, age);
                c.beam(1 + i, palette.glass(), last, next, (.11 + .03 * Math.sin(age * .5 + i)) * grow);
                last = next;
            }
            for (int i = 0; i < 5; i++) {
                double t = (i + age * .11) % 5 / 5;
                c.model(10 + i, palette.bright(), point(hand, heart, rise, t * reach, age), (.17 + .17 * swell(t)) * grow, Quat.axis(new V(1, 1, 0), age * .3 + i));
            }
            for (int i = 0; i < 4; i++) {
                double t = (age + i * 6) % 24 / 24.0;
                column(c, 15 + i, i % 2 == 0 ? palette.bright() : palette.glass(), feet.add(VfxMath.polar(.62 * other, i * Math.PI / 2 + age * .13, t * 1.7 * other)), V.UP, .55 * swell(t) * grow, .16, age * .2);
            }
            if (age % STEP == 0 && closing == 0) {
                c.point(Layer.BODY, Paint.of(ParticleKind.HEART), feet.add(new V(0, 2.1 * other, 0)));
                c.sound(Layer.BODY, "block.amethyst_block.chime", .9f, .8f + age * .012f);
            }
        }
        private static V point(V from, V to, double rise, double t, int age) {
            V way = to.sub(from), side = new V(way.z(), 0, -way.x());
            double wave = .13 * Math.sin(t * 8 - age * .35) * swell(t);
            return from.lerp(to, t).add(new V(0, rise * swell(t), 0)).add(side.length() < 1e-6 ? V.ZERO : side.unit().mul(wave));
        }
    }
}
