package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.managers.MobManager;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** The skills of the weapons that elites drop. */
final class EliteArts extends ArtRuntime {
    EliteArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("torn_shadow", this::tornShadow).value("range", 3, 12);
        active("honey_throw", this::honeyThrow).value("radius", 1.5, 4).value("slow", 0, .8).value("seconds", 1, 5);
        active("black_banner", this::blackBanner).value("radius", 3, 8).value("seconds", 3, 12).value("weaken", 0, .3).value("rally", 0, .1);
        active("eight_legs", this::eightLegs).value("range", 3, 12);
        active("year_rings", this::yearRings).value("radius", 3, 6).value("heal", 0, .06);
        active("two_faces", this::twoFaces).value("range", 3, 7).value("shield", 0, .15);
        active("three_runs", this::threeRuns).value("range", 5, 16).value("radius", 1.5, 4);
        active("lure_lantern", this::lureLantern).value("reach", 4, 10).value("seconds", 1, 4).value("radius", 2, 5);
        active("faceless_guards", this::guards).value("radius", 2.5, 5);
        active("siege_bolt", this::siegeBolt).value("range", 10, 40).value("root", 0, 3);
        active("three_leaps", this::threeLeaps).value("step", 1.5, 5);
        active("crust_break", this::crustBreak).value("radius", 2.5, 6).value("burn", 0, .7);
        active("gold_fan", this::goldFan).value("range", 3, 8).value("burn", 0, .7).value("root", 0, 2);
        active("tax_bill", this::taxBill).value("seconds", 1, 5).value("rate", 0, .3).value("most", 0, .6);
        active("pointed_charge", this::pointedCharge).value("range", 6, 18);
        active("reserved_seat", this::reservedSeat).value("range", 4, 14);
        active("falling_gate", this::fallingGate).value("seconds", 1, 6);
    }
    /** Steps to the far side of a target and looks back at it. */
    private void stepBehind(Cast cast, LivingEntity target) {
        Vector way = flat(cast.source.getLocation(), target.getLocation());
        Location behind = targeting.landing(cast.source, target.getLocation().add(way.clone().multiply(1.6)));
        if (behind == null || behind.distance(target.getLocation()) > 3) return;
        behind.setDirection(way.multiply(-1)); blink(cast, behind);
    }

    private boolean tornShadow(Cast cast) {
        Player player = cast.source; LivingEntity target = targeting.aim(player, cast.value("range"));
        if (target == null) return noTarget(player);
        Location from = player.getLocation();
        show(cast, from, flat(from, target.getLocation()), EliteVfx.tornShadow(theme(cast), v(target.getLocation()).sub(v(from)), 3, 10));
        controls.slow(player, target, .4, 12);
        later(cast, 3, () -> stepBehind(cast, target)); later(cast, 10, () -> hit(cast, target, cast.power()));
        return true;
    }
    private boolean honeyThrow(Cast cast) {
        Location at = targeting.aimGround(cast.source, 14);
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius"); int hold = cast.ticks("seconds"); Location from = cast.source.getLocation();
        show(cast, from, flat(from, at), EliteVfx.honeyThrow(theme(cast), v(at).sub(v(from)), 12, radius, hold));
        later(cast, 12, () -> strikeAround(cast, at, radius, cast.power()));
        every(cast, 12, 10, hold / 10, i -> { for (LivingEntity target : targeting.around(cast.source, at, radius)) controls.slow(cast.source, target, cast.value("slow"), 15); });
        return true;
    }
    private boolean blackBanner(Cast cast) {
        Location at = ahead(cast, 1.6); double radius = cast.value("radius"); int ticks = cast.ticks("seconds");
        show(cast, at, Targeting.flat(cast.source), EliteVfx.blackBanner(theme(cast), radius, ticks));
        later(cast, 5, () -> { for (LivingEntity target : strikeAround(cast, at, 3, cast.power())) shove(cast, target, at, .35, .2); });
        every(cast, 6, 10, ticks / 10, i -> {
            for (LivingEntity target : targeting.around(cast.source, at, radius)) controls.weaken(cast.source, target, cast.value("weaken"), 15);
            for (Player friend : targeting.allies(cast.source, at, radius)) wards.rally(friend, cast.value("rally"), 15);
        });
        return true;
    }
    private boolean eightLegs(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, cast.value("range"));
        if (target == null) return noTarget(cast.source);
        Location at = target.getLocation();
        show(cast, at, flat(cast.source.getLocation(), at), EliteVfx.eightLegs(theme(cast), 9, 15));
        controls.slow(cast.source, target, .6, 16);
        later(cast, 4, () -> stepBehind(cast, target));
        later(cast, 9, () -> { hit(cast, target, cast.power() * .6); }); later(cast, 15, () -> hit(cast, target, cast.power() * .4));
        return true;
    }
    private boolean yearRings(Cast cast) {
        Location at = cast.source.getLocation(); double radius = cast.value("radius"); int bloom = 22; Set<UUID> met = new HashSet<>();
        show(cast, EliteVfx.yearRings(theme(cast), bloom, radius));
        every(cast, 1, 1, bloom - 3, i -> {
            for (LivingEntity target : targeting.around(cast.source, at, EliteVfx.growth(i + 1, bloom, radius))) if (met.add(target.getUniqueId())) hit(cast, target, cast.power() * .6 * (met.size() == 1 ? 1 : SECONDARY));
        });
        later(cast, bloom, () -> { strikeAround(cast, at, radius, cast.power() * .4); heal(cast, cast.source, cast.value("heal")); });
        return true;
    }
    private boolean twoFaces(Cast cast) {
        Player player = cast.source;
        show(cast, EliteVfx.twoFaces(theme(cast), 6, 7));
        later(cast, 4, () -> { for (Player friend : targeting.allies(player, player.getLocation(), 5)) shield(cast, friend, cast.value("shield"), 100); });
        every(cast, 6, 7, 3, i -> hitAll(cast, targeting.cone(player, player.getEyeLocation(), Targeting.flat(player), cast.value("range"), 120), cast.power() / 3));
        return true;
    }
    private boolean threeRuns(Cast cast) {
        Location goal = targeting.aimGround(cast.source, cast.value("range")), from = cast.source.getLocation();
        if (goal == null) return noGround(cast.source);
        Vector way = flat(from, goal); int meet = 14; V end = new V(0, 0, goal.toVector().subtract(from.toVector()).setY(0).length()); VfxPlace place = new VfxPlace(from, way); Set<UUID> met = new HashSet<>();
        show(cast, from, way, EliteVfx.threeRuns(theme(cast), v(goal).sub(v(from)), meet));
        every(cast, 1, 1, meet, i -> {
            for (int lane = -1; lane <= 1; lane++) for (LivingEntity target : targeting.around(cast.source, place.at(EliteVfx.run(lane, (i + 1.0) / meet, end)), 1.1))
                if (met.add(target.getUniqueId())) hit(cast, target, cast.power() * .4 * (met.size() == 1 ? 1 : SECONDARY));
        });
        later(cast, meet + 1, () -> { for (LivingEntity target : strikeAround(cast, goal, cast.value("radius"), cast.power() * .6)) shove(cast, target, goal, .15, .5); });
        return true;
    }
    private boolean lureLantern(Cast cast) {
        Location at = targeting.aimGround(cast.source, 12);
        if (at == null) return noGround(cast.source);
        int ticks = cast.ticks("seconds"); double reach = cast.value("reach"), radius = cast.value("radius");
        show(cast, at, Targeting.flat(cast.source), EliteVfx.lureLantern(theme(cast), ticks, reach, radius));
        every(cast, 6, 5, ticks / 5 - 1, i -> {
            for (LivingEntity target : targeting.around(cast.source, at, reach)) {
                if (i == 0 && target instanceof Mob mob && !controls.boss(target)) mob.setTarget(null);
                if (target.getLocation().distance(at) > 1.1) shove(cast, target, at, -.26, .04);
            }
        });
        later(cast, ticks, () -> strikeAround(cast, at, radius, cast.power()));
        return true;
    }
    private boolean guards(Cast cast) {
        Anchor turning = follow(cast, cast.source, 0); double radius = cast.value("radius");
        show(cast, EliteVfx.guards(theme(cast), turning, 40, radius));
        every(cast, 5, 10, 4, i -> strikeAround(cast, cast.source.getLocation(), radius, cast.power() / 4));
        return true;
    }
    private boolean siegeBolt(Cast cast) {
        Player player = cast.source; double speed = 1.9; Vector way = player.getEyeLocation().getDirection(); List<LivingEntity> met = new ArrayList<>();
        Shot bolt = shoot(cast, player.getEyeLocation().add(way.clone().multiply(1.2)).add(0, -.3, 0), way.clone().multiply(speed)).thickness(.6).life((int) (cast.value("range") / speed));
        Runnable pin = () -> { if (!met.isEmpty()) controls.root(player, met.getLast(), cast.ticks("root")); };
        bolt.onHit((shot, target) -> {
            met.add(target); hit(cast, target, cast.power() * (met.size() == 1 ? 1 : SECONDARY)); controls.push(target, way.clone().setY(0).multiply(.4).setY(.1));
            return false;
        }).onWall(at -> pin.run()).onEnd(at -> pin.run());
        return launch(bolt, EliteVfx.siegeBolt(theme(cast), bolt.anchor));
    }
    private boolean threeLeaps(Cast cast) {
        double[] shares = {.3, .3, .4}; LivingEntity aimed = targeting.aim(cast.source, 10);
        for (int n = 0; n < 3; n++) {
            int nth = n;
            Runnable jump = () -> {
                Player player = cast.source; boolean chase = aimed != null && !aimed.isDead() && aimed.getLocation().distance(player.getLocation()) < 12;
                Vector way = chase ? flat(player.getLocation(), aimed.getLocation()) : Targeting.flat(player);
                double far = chase ? Math.min(cast.value("step"), aimed.getLocation().distance(player.getLocation()) - 1.5) : cast.value("step");
                if (far > .6) rush(cast, way, far, 5, null, null);
                later(cast, 5, () -> {
                    show(cast, player.getLocation(), way, EliteVfx.claws(theme(cast), nth));
                    hitAll(cast, targeting.cone(player, player.getEyeLocation(), way, 3.8, 120), cast.power() * shares[nth]);
                });
            };
            if (n == 0) jump.run(); else later(cast, n * 8, jump);
        }
        return true;
    }
    private boolean crustBreak(Cast cast) {
        Location at = cast.source.getLocation(); double radius = cast.value("radius"), burn = cast.value("burn");
        show(cast, EliteVfx.crustBreak(theme(cast), 8, radius));
        later(cast, 8, () -> scorch(cast, targeting.around(cast.source, at, radius), burn));
        return true;
    }
    private void scorch(Cast cast, List<LivingEntity> targets, double burn) {
        for (int i = 0; i < targets.size(); i++) {
            double share = i == 0 ? 1 : SECONDARY; LivingEntity target = targets.get(i);
            hit(cast, target, (cast.power() - burn) * share); dot(cast, target, burn * share, 60); target.setFireTicks(Math.max(target.getFireTicks(), 50));
        }
    }
    private boolean goldFan(Cast cast) {
        Player player = cast.source; Vector way = Targeting.flat(player); double range = cast.value("range");
        show(cast, EliteVfx.goldFan(theme(cast), 5, range, Math.toRadians(45)));
        later(cast, 7, () -> {
            List<LivingEntity> met = targeting.cone(player, player.getEyeLocation(), way, range, 95);
            scorch(cast, met, cast.value("burn"));
            for (LivingEntity target : met) controls.root(player, target, cast.ticks("root"));
        });
        return true;
    }
    private static double life(LivingEntity target) { return MobManager.getVirtualCurrentHP(target) + target.getAbsorptionAmount(); }
    private boolean taxBill(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, 10);
        if (target == null) return noTarget(cast.source);
        int stamp = 7, bill = stamp + cast.ticks("seconds"); Location at = target.getLocation(); double[] before = {0};
        show(cast, at, flat(at, cast.source.getLocation()), EliteVfx.taxBill(theme(cast), stamp, bill));
        controls.slow(cast.source, target, .3, bill);
        later(cast, stamp, () -> { hit(cast, target, cast.power() * .35); before[0] = life(target); });
        later(cast, bill, () -> {
            double suffered = Math.max(0, before[0] - life(target)) / Math.max(1e-6, dps(cast.source));
            hit(cast, target, cast.power() * .65 + Math.min(cast.value("most"), suffered * cast.value("rate")));
        });
        return true;
    }
    private boolean pointedCharge(Cast cast) {
        Location start = cast.source.getLocation(); Vector way = Targeting.flat(cast.source); int ticks = 16; double range = cast.value("range");
        show(cast, EliteVfx.pointedCharge(theme(cast), ticks, range));
        sweep(cast, 3, ticks - 1, i -> beside(start, way, Math.max(.5, EliteVfx.charge(i + 3, ticks, range) + 1), 0), 2.8, cast.power(), target -> controls.push(target, way.clone().multiply(.5).setY(.2)));
        return true;
    }
    private boolean reservedSeat(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, cast.value("range"));
        if (target == null) return noTarget(cast.source);
        Location at = target.getLocation(); controls.slow(cast.source, target, .5, 10);
        show(cast, at, flat(at, cast.source.getLocation()), EliteVfx.reservedSeat(theme(cast), 8, 26));
        later(cast, 8, () -> { hit(cast, target, cast.power() * .2); controls.root(cast.source, target, 18); });
        later(cast, 26, () -> strikeAround(cast, at, 2.2, cast.power() * .8));
        return true;
    }
    private boolean fallingGate(Cast cast) {
        Location gate = ahead(cast, 2.6); Vector way = Targeting.flat(cast.source), left = new Vector(way.getZ(), 0, -way.getX()); int land = 10, ticks = cast.ticks("seconds");
        show(cast, gate, way, EliteVfx.fallingGate(theme(cast), land, ticks));
        later(cast, land, () -> { List<LivingEntity> under = atGate(cast, gate, way, left, 1.5); hitAll(cast, under, cast.power()); for (LivingEntity target : under) controls.push(target, way.clone().multiply(.5).setY(.2)); });
        every(cast, land + 2, 2, ticks / 2, i -> {
            for (LivingEntity target : atGate(cast, gate, way, left, .9)) {
                double side = target.getLocation().toVector().subtract(gate.toVector()).dot(way);
                controls.push(target, way.clone().multiply(side < 0 ? -.35 : .35).setY(.05));
            }
        });
        Location middle = gate.clone().add(0, 1.7, 0);
        later(cast, land, () -> wards.screen(cast, middle, 3.2, ticks, at -> Math.abs(at.toVector().subtract(middle.toVector()).dot(way)) < .9));
        return true;
    }
    private List<LivingEntity> atGate(Cast cast, Location gate, Vector way, Vector left, double deep) {
        return targeting.around(cast.source, gate, 3.2, 3.5).stream().filter(target -> {
            Vector off = target.getLocation().toVector().subtract(gate.toVector());
            return Math.abs(off.dot(way)) <= deep && Math.abs(off.dot(left)) <= 2.7;
        }).toList();
    }
}
