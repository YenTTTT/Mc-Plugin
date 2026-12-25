package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.Missile;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;

/** One big slow missile that follows its target a little. Step aside late, or put a wall in between. */
final class Bolt extends Ability {
    private static final Key.Number SPEED = new Key.Number("speed", 8.5, 5, 16), HOMING = new Key.Number("homing", .05, 0, .08), SIZE = new Key.Number("size", 1.6, 1, 2.5);
    private static final Key.Word SHOT = new Key.Word("shot", "orb", "rock", "thorn", "blade", "arrow");
    Bolt() { super("bolt", new Usual(8, 4, 18, 18, 1.3), SPEED, HOMING, SIZE, SHOT, TOUCH); }
    @Override double reach(AbilitySpec spec) { return 26; }
    @Override double escape(AbilitySpec spec) { return 1.5; }
    @Override public void use(Cast c) {
        Shot shot = Shot.of(SHOT.of(c.spec));
        double size = SIZE.of(c.spec), speed = SPEED.pace(c.spec);
        c.hold();
        c.pose("bolt_charge", new Pose.Raise(c, shot, c.windup, size, new V(0, 1.5, 1), new V(0, 1.6, .45)));
        c.act.later(c.windup, () -> {
            c.fix(c.facing());
            c.swing();
            V from = c.open(VisualStage.v(c.self.body.getLocation()).add(new V(0, 1.6 * c.self.size(), 0)).add(c.facing().mul(.5)));
            V way = VisualStage.v(c.target.getLocation()).add(new V(0, 1, 0)).sub(from).unit();
            Missile missile = c.launch(from, way.mul(speed)).thickness(.3 + size * .25).homing(c.target, HOMING.of(c.spec)).life((int) (28 / speed)).onWall(wall -> smash(c, VisualStage.v(wall), size));
            // Once past, it does not come back.
            missile.onStep(self -> { if (self.velocity().dot(c.target.getLocation().toVector().subtract(self.at().toVector())) < 0) self.homing(null, 0); });
            missile.onHit((self, victim) -> { c.hit(victim, 1); c.combat.shove(victim, c.place(from), .35, .2); smash(c, VisualStage.v(self.at()), size); return true; });
            c.last("bolt", from, way, new Shot.Flight(missile.anchor, c.palette, c.touch, shot, size, .3));
            c.push(-.22, .08);
            c.recover(10);
        });
    }
    private static void smash(Cast c, V at, double size) { c.last("bolt_hit", at, V.FORWARD, new Shot.Smash(c.palette, c.touch, size * 1.1)); }
}
