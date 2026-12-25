package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;

/** Lobs something that breaks where its target stood and leaves a puddle nobody should stand in. */
final class Pool extends Ability {
    private static final Key.Number RADIUS = new Key.Number("radius", 2.4, 1.5, 5), STAY = new Key.Number("stay", 5, 2, 10);
    private static final Key.Word SHOT = new Key.Word("shot", "flask", "rock", "orb", "thorn");
    /** The splash, and every half second in the puddle. */
    private static final double SPLASH = .4, SOAK = .15, GRAVITY = .045;
    private static final int RAISE = 5;
    Pool() { super("pool", new Usual(11, 3, 12, 24, 1.2), RADIUS, STAY, SHOT, TOUCH); }
    /** Ticks in the air. The place is fixed when it is thrown. */
    private static int air(AbilitySpec spec) { return Math.max(13, Cast.notice(RADIUS.of(spec))); }
    @Override double reach(AbilitySpec spec) { return 24; }
    @Override double escape(AbilitySpec spec) { return RADIUS.of(spec); }
    @Override void check(AbilitySpec spec) {
        if (spec.windup() < air(spec) + RAISE) throw new IllegalArgumentException("pool 這麼大的範圍，windup 至少要 " + (air(spec) + RAISE) + "，從舉手到落地要這麼久，現在是 " + spec.windup());
    }
    @Override public void use(Cast c) {
        double radius = RADIUS.of(c.spec);
        int air = air(c.spec);
        Shot shot = Shot.of(SHOT.of(c.spec));
        c.hold();
        c.pose("pool_raise", new Pose.Raise(c, shot, c.windup - air, 1.25, new V(-.25, 2.2, .25), new V(0, 2.1, -.4)));
        c.aim(c.windup, air, () -> new Shape.Circle(c.prey(c.spec.far() + 1), radius), area -> lob(c, shot, area.at(), air), area -> {
            c.strike(area, SPLASH);
            c.last("pool_splash", area.at().add(new V(0, .3, 0)), c.facing(), new Shot.Smash(c.palette, c.touch, radius * .7));
            spill(c, area, STAY.ticks(c.spec));
            c.recover(4);
        });
    }
    private static void lob(Cast c, Shot shot, V goal, int air) {
        V hand = c.open(c.at().add(new V(0, 2.15 * c.self.size(), 0))), way = goal.sub(hand);
        V velocity = new V(way.x() / air, (way.y() + GRAVITY * air * (air + 1) / 2) / air, way.z() / air);
        Missile missile = c.launch(hand, velocity).gravity(GRAVITY).life(air).onHit((self, victim) -> false);
        c.swing();
        c.last("pool_shot", hand, velocity, new Shot.Flight(missile.anchor, c.palette, c.touch, shot, 1.25, .33));
        c.act.onEnd(finished -> { if (!finished) missile.finish(); });
    }
    /** It stays as long as the monster lives, also when that one is stunned. */
    private static void spill(Cast c, Shape area, int ticks) {
        Anchor spot = new Anchor(area.at());
        c.last("pool", area.at(), V.FORWARD, new Puddle(spot, c.palette, c.touch, area.reach(), ticks, 6, false));
        c.combat.act(c.self.body).steadfast().every(10, 10, ticks / 10, i -> c.strike(area, SOAK)).onEnd(finished -> spot.end());
    }
}
