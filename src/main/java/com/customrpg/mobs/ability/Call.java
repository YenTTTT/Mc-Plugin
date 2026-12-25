package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import static com.customrpg.vfx.VfxShapes.*;

/** Opens the ground and lets helpers climb out. They are worth nothing, and they crumble when their master falls. */
final class Call extends Ability {
    private static final Key.Kind KIND = new Key.Kind("kind", true);
    private static final Key.Number COUNT = new Key.Number("count", 2, 1, 3), MOST = new Key.Number("most", 3, 1, 6);
    private static final double[] AROUND = {.9, -.9, Math.PI};
    Call() { super("call", new Usual(20, 0, 20, 24, 0), KIND, COUNT, MOST); }
    @Override double reach(AbilitySpec spec) { return 32; }
    @Override public boolean sight() { return false; }
    @Override public boolean ready(Actor self, Player target, AbilitySpec spec) { return self.helpers() < MOST.whole(spec); }
    @Override public void use(Cast c) {
        int count = Math.min(COUNT.whole(c.spec), MOST.whole(c.spec) - c.self.helpers());
        c.hold();
        c.pose("call", new Pose.Beckon(c));
        for (int i = 0; i < count; i++) {
            V way = VfxMath.rotate(c.facing(), V.UP, AROUND[i]).mul(1.4 + c.self.size());
            Location spot = c.combat.floor(c.place(c.open(c.at().add(way).add(new V(0, .6, 0)))));
            c.show("rift", VisualStage.v(spot), c.facing(), new Rift(c.palette, c.windup, i));
            c.act.later(c.windup, () -> {
                Mob helper = c.self.summon(KIND.of(c.spec), spot);
                if (helper == null) return;
                c.self.follow(helper);
                helper.setTarget(c.target);
                helper.setVelocity(new Vector(0, .36, 0));
            });
        }
        c.recover(c.windup + 8);
    }

    /** Slabs tilt up around a dark hole, and light climbs out of it until somebody does. 8 models. */
    private static final class Rift implements Effect {
        private static final Look HOLE = Look.block("black_concrete");
        private final Palette palette;
        private final int ticks, turn;
        Rift(Palette palette, int ticks, int turn) { this.palette = palette; this.ticks = ticks; this.turn = turn; }
        @Override public int duration() { return ticks + 18; }
        @Override public void frame(int age, Canvas c) {
            double open = pop(span(age, turn * 2, ticks * .5 + turn * 2)), shut = in(span(age, ticks + 6, ticks + 18)), wide = open * (1 - shut);
            if (wide < .03) return;
            for (int i = 0; i < 2; i++) c.model(i, HOLE, new V(0, .035 + .006 * i, 0), new V(1.35 * wide, .05, 1.35 * wide), Quat.axis(V.UP, .3 + i * Math.PI / 4));
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + .4 + .2 * jitter(c.seed(), i), tremble = age < ticks ? .05 * Math.sin(age * 1.7 + i) : 0;
                c.model(2 + i, palette.stone(), VfxMath.polar(.98 * wide, a, .16 * wide), new V(.85, .16, .5).mul(.4 + .6 * wide), Quat.axis(V.UP, a).mul(Quat.axis(new V(1, 0, 0), -.75 * open * (1 - shut) + tremble)));
            }
            double light = in(span(age, ticks * .35, ticks)) * (1 - out(span(age, ticks, ticks + 9)));
            column(c, 6, palette.glass(), V.ZERO, V.UP, 2.5 * light, .8 * wide, age * .08);
            column(c, 7, palette.bright(), V.ZERO, V.UP, 2 * light, .2 * wide, -age * .1);
            if (age == 0 && turn == 0) c.sound(Layer.WARNING, "entity.evoker.prepare_summon", .7f, .8f);
            if (age % 6 == 3 && age < ticks) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, palette.dust()), VfxMath.polar(.7, age, .3));
            if (age != ticks) return;
            for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, palette.dust()), VfxMath.polar(.6, i * Math.PI / 4, .3));
            c.sound(Layer.IMPACT, "block.trial_spawner.spawn_mob", .9f, .8f);
        }
    }
}
