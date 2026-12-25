package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

/** The skills of the relics, one for each people. */
final class RelicArts extends ArtRuntime {
    RelicArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("pan_flip", this::panFlip).value("range", 2, 7).value("heal", 0, .08);
        active("shield_wall", this::shieldWall).value("seconds", 1, 6).value("steps", 1, 8);
        active("leaf_arrow", this::leafArrow).value("radius", 2, 5).value("range", 10, 40);
        active("falling_spear", this::fallingSpear).value("radius", 2, 5).value("seconds", 2, 6).value("heal", 0, .04);
        active("ancestors_anvil", this::ancestorsAnvil).value("radius", 2, 5);
        active("stone_clap", this::stoneClap).value("radius", 1.5, 4).value("stun", 0, 1.5);
        active("five_cuts", this::fiveCuts).value("range", 3, 12);
        active("ferry", this::ferry).value("range", 4, 14);
        active("ancestor_wolf", this::ancestorWolf).value("range", 4, 14).value("antiheal", 0, .5);
        active("war_drums", this::warDrums).value("radius", 3, 6);
        active("dragon_breath", this::dragonBreath).value("range", 4, 12).value("burn", 0, .7);
        active("binding_contract", this::bindingContract).value("cost", 0, .3).value("targets", 1, 4).value("range", 4, 14);
        active("old_lampman", this::oldLampman).value("radius", 4, 12).value("seconds", 2, 8).value("heal", 0, .04).value("weaken", 0, .3);
    }

    private boolean panFlip(Cast cast) {
        Player player = cast.source;
        show(cast, RelicVfx.panFlip(theme(cast), 7));
        later(cast, 7, () -> {
            var met = hitAll(cast, targeting.cone(player, player.getEyeLocation(), Targeting.flat(player), cast.value("range"), 120), cast.power());
            for (LivingEntity target : met) shove(cast, target, player.getLocation(), .12, .75);
            if (!met.isEmpty()) later(cast, 14, () -> heal(cast, player, cast.value("heal")));
        });
        return true;
    }
    private boolean shieldWall(Cast cast) {
        int hold = cast.ticks("seconds"); double steps = cast.value("steps");
        Location start = cast.source.getLocation(); Vector way = Targeting.flat(cast.source), left = new Vector(way.getZ(), 0, -way.getX());
        show(cast, RelicVfx.shieldWall(theme(cast), hold, steps));
        LivingEntity aimed = targeting.aim(cast.source, 8);
        later(cast, 4, () -> strikeWall(cast, start, way, left, 1.6, cast.power() * .4, aimed, new HashSet<>()));
        Location middle = beside(start, way, 1.6, 0).add(0, 1.2, 0);
        wards.screen(cast, middle, 4, hold, at -> Math.abs(at.toVector().subtract(middle.toVector()).dot(way)) < .9);
        Set<UUID> met = new HashSet<>();
        every(cast, hold + 1, 1, 8, i -> strikeWall(cast, start, way, left, RelicVfx.wall(hold + i + 1, hold, steps), cast.power() * .6, aimed, met));
        return true;
    }
    private void strikeWall(Cast cast, Location start, Vector way, Vector left, double far, double k, LivingEntity aimed, Set<UUID> met) {
        Location wall = beside(start, way, far, 0);
        for (LivingEntity target : targeting.around(cast.source, wall, 4, 3)) {
            Vector off = target.getLocation().toVector().subtract(wall.toVector());
            if (Math.abs(off.dot(way)) > 1.3 || Math.abs(off.dot(left)) > 3.7 || !met.add(target.getUniqueId())) continue;
            hit(cast, target, k * share(aimed, target, met.size()));
            controls.push(target, way.clone().multiply(.45).setY(.15));
        }
    }
    private boolean leafArrow(Cast cast) {
        Player player = cast.source; double radius = cast.value("radius"), speed = 1.7;
        Vector way = player.getEyeLocation().getDirection();
        Shot shot = shoot(cast, player.getEyeLocation().add(way.clone().multiply(.8)).add(0, -.2, 0), way.multiply(speed)).thickness(.5).life((int) Math.ceil(cast.value("range") / speed));
        Consumer<Location> open = at -> {
            Location floor = targeting.ground(at, 1, 5), middle = floor == null ? at : floor;
            show(cast, middle, Targeting.flat(player), RelicVfx.leafStorm(theme(cast), radius, 32));
            every(cast, 6, 8, 4, i -> { for (LivingEntity target : strikeAround(cast, middle, radius, cast.power() * .125)) shove(cast, target, middle, -.18, .05); });
        };
        return launch(shot.onHit((arrow, target) -> { hit(cast, target, cast.power() * .5); open.accept(target.getLocation()); return true; }).onWall(open).onEnd(open), RelicVfx.leafArrow(theme(cast), shot.anchor));
    }
    private boolean fallingSpear(Cast cast) {
        Location at = targeting.aimGround(cast.source, 16);
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius"); int seconds = cast.count("seconds");
        show(cast, at, Targeting.flat(cast.source), RelicVfx.fallingSpear(theme(cast), 16, seconds * 20, radius));
        later(cast, 16, () -> strikeAround(cast, at, radius, cast.power() * .7));
        every(cast, 17, 20, seconds, i -> {
            for (Player friend : targeting.allies(cast.source, at, radius)) heal(cast, friend, cast.value("heal"));
            if (i > 0) strikeAround(cast, at, radius, cast.power() * .3 / (seconds - 1));
        });
        return true;
    }
    private boolean ancestorsAnvil(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, 12);
        if (target == null) return noTarget(cast.source);
        Location at = beside(target.getLocation(), new Vector(0, 0, 1), 0, 0); double radius = cast.value("radius");
        show(cast, at, flat(cast.source.getLocation(), at), RelicVfx.ancestorsAnvil(theme(cast), 10, 18, 8, radius));
        later(cast, 10, () -> { for (LivingEntity under : strikeAround(cast, at, 2, cast.power() * .25)) controls.stun(cast.source, under, 8); });
        every(cast, 18, 8, 3, i -> strikeAround(cast, at, radius, cast.power() * .25));
        return true;
    }
    private boolean stoneClap(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, 9);
        if (target == null) return noTarget(cast.source);
        Location at = beside(target.getLocation(), new Vector(0, 0, 1), 0, 0); double radius = cast.value("radius");
        show(cast, at, flat(cast.source.getLocation(), at), RelicVfx.stoneClap(theme(cast), 14, radius));
        later(cast, 14, () -> { for (LivingEntity met : strikeAround(cast, at, radius, cast.power())) controls.stun(cast.source, met, cast.ticks("stun")); });
        return true;
    }
    private boolean fiveCuts(Cast cast) {
        Player player = cast.source; LivingEntity target = targeting.aim(player, cast.value("range"));
        if (target == null) return noTarget(player);
        show(cast, Targeting.chest(target), flat(player.getLocation(), target.getLocation()), RelicVfx.fiveCuts(theme(cast), 5, 4, 21));
        hub.stealth().hide(player, 21, () -> {});
        controls.slow(player, target, .4, 24);
        every(cast, 5, 4, 4, i -> hit(cast, target, cast.power() * .15));
        later(cast, 19, () -> {
            Location behind = targeting.landing(player, target.getLocation().add(flat(player.getLocation(), target.getLocation()).multiply(1.6)));
            if (behind == null || behind.distance(target.getLocation()) > 3) return;
            behind.setDirection(flat(behind, target.getLocation())); blink(cast, behind);
        });
        later(cast, 21, () -> {
            hub.stealth().reveal(player);
            hit(cast, target, cast.power() * .4);
            for (LivingEntity other : targeting.around(player, target.getLocation(), 2.5)) if (other != target) hit(cast, other, cast.power() * .4 * SECONDARY);
        });
        return true;
    }
    private boolean ferry(Cast cast) {
        Player player = cast.source; Vector way = Targeting.flat(player); int ticks = 14; List<LivingEntity> aboard = new ArrayList<>(); Anchor boat = follow(cast, player, 0);
        boolean moves = rush(cast, way, cast.value("range"), ticks, at -> {
            for (LivingEntity target : targeting.around(player, at.clone().add(way), 1.9, 2.5)) {
                if (aboard.contains(target)) continue;
                aboard.add(target); hit(cast, target, cast.power() * (aboard.size() == 1 ? 1 : SECONDARY));
            }
            Vector along = way.clone().multiply(cast.value("range") / ticks * 1.05).setY(.06);
            for (LivingEntity target : aboard) if (!target.isDead()) controls.push(target, along);
        }, null);
        if (!moves) { boat.end(); return refuse(player, "前面沒有路。船也不會爬牆。"); }
        wards.ward(player, .3, ticks);
        show(cast, RelicVfx.ferry(theme(cast), boat, ticks));
        return true;
    }
    private boolean ancestorWolf(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, cast.value("range"));
        if (target == null) return noTarget(cast.source);
        Location from = cast.source.getLocation(); int bite = 9; int[] shakes = {14, 19};
        show(cast, from, flat(from, target.getLocation()), RelicBeasts.wolf(theme(cast), v(Targeting.chest(target)).sub(v(from)), bite, shakes, 24));
        controls.slow(cast.source, target, .6, 24);
        later(cast, bite, () -> { hit(cast, target, cast.power() * .4); controls.root(cast.source, target, 14); });
        for (int shake : shakes) later(cast, shake, () -> hit(cast, target, cast.power() * .2));
        later(cast, 24, () -> { hit(cast, target, cast.power() * .2); controls.antiheal(cast.source, target, cast.value("antiheal"), 80); });
        return true;
    }
    private boolean warDrums(Cast cast) {
        double radius = cast.value("radius"); Anchor turning = follow(cast, cast.source, 0);
        show(cast, RelicVfx.warDrums(theme(cast), turning, 10, 5, radius));
        every(cast, 10, 10, 5, i -> strikeAround(cast, cast.source.getLocation(), radius, cast.power() / 5));
        return true;
    }
    private boolean dragonBreath(Cast cast) {
        Player player = cast.source; int first = 8, ticks = 20; double half = Math.toRadians(35), range = cast.value("range"), burn = cast.value("burn");
        Location at = player.getLocation(); Vector way = Targeting.flat(player); VfxPlace place = new VfxPlace(at, way); Set<UUID> met = new HashSet<>();
        LivingEntity aimed = targeting.aim(player, range);
        show(cast, RelicBeasts.dragon(theme(cast), first, ticks, half, range));
        every(cast, first, 1, ticks, i -> {
            double look = RelicBeasts.breath(first + i, first, ticks, half);
            Vector mouth = place.at(new V(Math.sin(look), 0, Math.cos(look))).toVector().subtract(at.toVector());
            for (LivingEntity target : targeting.cone(player, player.getEyeLocation(), mouth, range, 34)) {
                if (!met.add(target.getUniqueId())) continue;
                double share = share(aimed, target, met.size());
                hit(cast, target, (cast.power() - burn) * share); dot(cast, target, burn * share, 60); target.setFireTicks(Math.max(target.getFireTicks(), 40));
            }
        });
        return true;
    }
    private boolean bindingContract(Cast cast) {
        Player player = cast.source; List<LivingEntity> near = targeting.around(player, player.getLocation(), cast.value("range"), 4), bound = near.subList(0, Math.min(near.size(), cast.count("targets")));
        if (bound.isEmpty()) return refuse(player, "附近沒有人可以簽約。");
        if (!bleed(player, cast.value("cost"))) return refuse(player, "血不夠蓋手印。");
        V from = v(player.getLocation());
        show(cast, RelicVfx.bindingContract(theme(cast), bound.stream().map(target -> v(Targeting.chest(target)).sub(from)).toList(), 30));
        for (LivingEntity target : bound) controls.root(player, target, 30);
        later(cast, 10, () -> hitAll(cast, bound, cast.power() * .4));
        later(cast, 30, () -> { hitAll(cast, bound, cast.power() * .6); for (LivingEntity target : bound) shove(cast, target, player.getLocation(), -.8, .2); });
        return true;
    }
    private boolean oldLampman(Cast cast) {
        Player player = cast.source; int seconds = cast.count("seconds"); double radius = cast.value("radius"); Anchor beside = follow(cast, player, 0);
        show(cast, RelicBeasts.lampman(theme(cast), beside, seconds * 20, radius));
        every(cast, 10, 20, seconds, i -> {
            for (LivingEntity target : strikeAround(cast, player.getLocation(), radius, cast.power() / seconds)) {
                controls.weaken(player, target, cast.value("weaken"), 30);
                // The light itself reminds them of somebody, so they have to forget again each time.
                if (target instanceof Mob mob && !controls.boss(target)) mob.setTarget(null);
            }
            for (Player friend : targeting.allies(player, player.getLocation(), radius)) heal(cast, friend, cast.value("heal"));
        });
        return true;
    }
}
