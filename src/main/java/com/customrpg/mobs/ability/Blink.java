package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.util.Vector;

/** Falls into shards and stands somewhere else: behind its target, beside it, or far away. Then it may cut at once. */
final class Blink extends Ability {
    private static final Key.Word TO = new Key.Word("to", "behind", "beside", "away");
    private static final Key.Number DISTANCE = new Key.Number("distance", 2.4, 2, 12);
    /** The shards gather at the new place this long before it arrives. */
    private static final int GLIMMER = 6, CUT = 14, NOTICE = 8, FAR = 5;
    private static final double REACH = 3, ARC = 100;
    Blink() { super("blink", new Usual(10, 2, 12, 12, .8), TO, DISTANCE, Swing.WEAPON, TOUCH); }
    @Override double reach(AbilitySpec spec) { return 24; }
    @Override boolean harmless(AbilitySpec spec) { return true; }
    @Override public boolean moves() { return true; }
    @Override void check(AbilitySpec spec) {
        if (TO.of(spec).equals("away") && DISTANCE.of(spec) < FAR) throw new IllegalArgumentException("blink 的 to 寫 away 的時候，distance 至少要 " + FAR + "，現在是 " + Key.plain(DISTANCE.of(spec)));
    }
    @Override public void use(Cast c) {
        c.hold();
        c.pose("blink", new Pose.Shroud(c));
        c.act.later(c.windup - GLIMMER, () -> {
            Location spot = spot(c);
            if (spot == null) { c.fail(); return; }
            c.show("blink_to", VisualStage.v(spot), c.facing(), new Pose.Scatter(c, GLIMMER + 2, true, "entity.illusioner.mirror_move"));
            c.act.later(GLIMMER, () -> arrive(c, spot));
        });
    }
    private static void arrive(Cast c, Location spot) {
        c.last("blink_from", VisualStage.v(c.self.body.getLocation()), c.facing(), new Pose.Scatter(c, 12, false, "entity.enderman.teleport"));
        c.self.body.teleport(spot.setDirection(c.target.getLocation().toVector().subtract(spot.toVector())));
        if (c.spec.damage() == 0) { c.recover(6); return; }
        Swing.cut(c, REACH, ARC, CUT, NOTICE, 1, area -> {
            c.swing();
            c.strike(area, 1, victim -> c.shove(victim, .25));
            c.recover(10);
        });
    }
    /** Room for the body at or near the wanted place, with no wall between it and the target. */
    private static Location spot(Cast c) {
        Location target = c.target.getLocation(), eyes = c.target.getEyeLocation();
        if (!c.combat.fair(c.target)) return null;
        V feet = VisualStage.v(target), from = VisualStage.v(c.self.body.getLocation()).sub(feet);
        double back = Math.toRadians(-target.getYaw()) + Math.PI, middle = switch (TO.of(c.spec)) {
            case "beside" -> back + (c.combat.now() % 2 == 0 ? Math.PI / 2 : -Math.PI / 2);
            case "away" -> Math.atan2(from.x(), from.z());
            default -> back;
        };
        for (double off : new double[]{0, .5, -.5, 1, -1, 1.6, -1.6, 2.4, -2.4}) {
            Location ground = c.self.plugin.getTalentRuntimes().targeting().ground(c.place(feet.add(VfxMath.polar(DISTANCE.of(c.spec), middle + off, 0))), 1, 3);
            if (ground == null || ground.getY() > target.getY() + 1.3 || c.combat.sheltered(ground) || c.self.body.collidesAt(ground)) continue;
            Vector path = ground.toVector().add(new Vector(0, 1, 0)).subtract(eyes.toVector());
            if (c.combat.reach(eyes, path, path.length()) >= path.length() - .05) return ground;
        }
        return null;
    }
}
