package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.runtime.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** The skills of the weapons that bosses drop. */
final class BossArts extends ArtRuntime {
    BossArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("empty_copy", this::emptyCopy).value("range", 2, 7);
        active("rolling_stone", this::rollingStone).value("range", 4, 12);
        active("seed_rain", this::seedRain).value("radius", 2, 5).value("root", .5, 3);
        active("young_tree", this::youngTree).value("radius", 2, 6).value("seconds", 2, 10).value("less", 0, .4).value("heal", 0, .03);
        active("great_bell", this::greatBell).value("radius", 2, 6).value("stun", 0, 1.5);
        active("clapper_leap", this::clapperLeap).value("targets", 1, 8).value("range", 3, 10);
        active("sentence", this::sentence).value("more", 0, 1);
        active("tomb_door", this::tombDoor).value("radius", 1.5, 4);
        active("arena_leap", this::arenaLeap).value("range", 3, 12).value("radius", 2, 5);
        active("standing_ovation", this::ovation).value("radius", 3, 8);
        active("molten_crest", this::moltenCrest).value("range", 5, 16).value("width", 2, 7).value("burn", 0, .7);
        active("tipped_crucible", this::tippedCrucible).value("radius", 2, 5).value("seconds", 2, 6);
        active("truce", this::truce).value("seconds", 2, 8).value("less", 0, .4).value("radius", 3, 6);
        active("three_volleys", this::threeVolleys).value("radius", 2, 5).value("slow", 0, .6);
        active("broken_crown", this::brokenCrown).value("radius", 4, 9);
        active("thirteen_lamps", this::thirteenLamps).value("radius", 3, 7).value("seconds", 4, 10).value("less", 0, .4).value("heal", 0, .03);
    }
    private void cone(Cast cast, double range, double degrees, double k) {
        Player player = cast.source;
        hitAll(cast, targeting.cone(player, player.getEyeLocation(), Targeting.flat(player), range, degrees), k);
    }
    private static double missing(LivingEntity target) { return 1 - Math.clamp(target.getHealth() / target.getMaxHealth(), 0, 1); }

    private boolean emptyCopy(Cast cast) {
        double range = cast.value("range");
        show(cast, BossVfx.emptyCopy(theme(cast), 6, 14));
        later(cast, 6, () -> cone(cast, range, 110, cast.power() * .4));
        later(cast, 14, () -> cone(cast, range, 150, cast.power() * .6));
        return true;
    }
    private boolean rollingStone(Cast cast) {
        int ticks = 30; double range = cast.value("range");
        Location start = cast.source.getLocation(); Vector way = Targeting.flat(cast.source);
        show(cast, BossVfx.rollingStone(theme(cast), ticks, range));
        sweep(cast, 1, ticks, i -> beside(start, way, BossVfx.roll(i + 1, ticks, range), 0), 1.7, i -> i * 2 < ticks ? 0 : 1, round -> cast.power() * (round == 0 ? .55 : .45),
                target -> shove(cast, target, start, .3, .15));
        return true;
    }
    private boolean seedRain(Cast cast) {
        Location at = targeting.aimGround(cast.source, 20);
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius"); int root = cast.ticks("root");
        show(cast, at, Targeting.flat(cast.source), BossVfx.seedRain(theme(cast), radius, 12, 7, 4, root));
        every(cast, 12, 7, 4, i -> {
            List<LivingEntity> met = strikeAround(cast, at, radius, cast.power() / 4);
            for (LivingEntity target : met) if (i == 3) controls.root(cast.source, target, root); else controls.slow(cast.source, target, .3, 20);
        });
        return true;
    }
    /** Whoever stands within the radius takes less and is healed once a second. */
    private void shelter(Cast cast, Location at, double radius, int delay, int ticks) {
        every(cast, delay, 10, ticks / 10, i -> {
            for (Player friend : targeting.allies(cast.source, at, radius)) {
                wards.ward(friend, cast.value("less"), 15);
                if (i % 2 == 0) heal(cast, friend, cast.value("heal"));
            }
        });
    }
    private boolean youngTree(Cast cast) {
        Location at = cast.source.getLocation(); int ticks = cast.ticks("seconds"); double radius = cast.value("radius");
        Location foot = ahead(cast, 1.6);
        show(cast, foot, Targeting.flat(cast.source), BossVfx.youngTree(theme(cast), radius, ticks + 10));
        shelter(cast, foot, radius, 10, ticks);
        return true;
    }
    private boolean greatBell(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, 12);
        if (target == null) return noTarget(cast.source);
        Location at = beside(target.getLocation(), new Vector(0, 0, 1), 0, 0); double radius = cast.value("radius");
        show(cast, at, flat(cast.source.getLocation(), at), BossVfx.greatBell(theme(cast), 12, 24, 34, radius));
        later(cast, 12, () -> { for (LivingEntity under : strikeAround(cast, at, 2, cast.power() * .35)) controls.stun(cast.source, under, cast.ticks("stun")); });
        later(cast, 24, () -> strikeAround(cast, at, radius, cast.power() * .4));
        later(cast, 34, () -> strikeAround(cast, at, radius, cast.power() * .25));
        return true;
    }
    private boolean clapperLeap(Cast cast) {
        LivingEntity first = targeting.aim(cast.source, 14);
        if (first == null) return noTarget(cast.source);
        List<LivingEntity> chain = chain(cast, first, cast.count("targets"), cast.value("range"));
        Location from = Targeting.chest(cast.source);
        for (int i = 0; i <= chain.size(); i++) {
            int step = i;
            Runnable jump = () -> {
                boolean home = step == chain.size(); LivingEntity target = home ? first : chain.get(step);
                Location start = step == 0 ? from : Targeting.chest(chain.get(step - 1)), end = Targeting.chest(target);
                if (home && chain.size() == 1) start = Targeting.chest(cast.source);
                show(cast, start, flat(start, end), BossVfx.clapperJump(theme(cast), v(end).sub(v(start)), 6, step));
                later(cast, 6, () -> hit(cast, target, cast.power() * (step == 0 ? .6 : home ? .4 : .6)));
            };
            if (i == 0) jump.run(); else later(cast, i * 7, jump);
        }
        return true;
    }
    private boolean sentence(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, 9);
        if (target == null) return noTarget(cast.source);
        Location at = target.getLocation();
        controls.slow(cast.source, target, .5, 24);
        show(cast, at, flat(at, cast.source.getLocation()), BossVfx.sentence(theme(cast), 15, 22));
        later(cast, 22, () -> {
            for (LivingEntity other : targeting.around(cast.source, at, 2.4)) hit(cast, other, cast.power() * (other == target ? 1 : SECONDARY) * (1 + cast.value("more") * missing(other)));
        });
        return true;
    }
    private boolean tombDoor(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, 10);
        if (target == null) return noTarget(cast.source);
        Location at = target.getLocation(); Vector way = flat(cast.source.getLocation(), at); Location door = beside(at, way, 1.2, 0); double radius = cast.value("radius");
        show(cast, at, way, BossVfx.tombDoor(theme(cast), 10, 30));
        every(cast, 14, 5, 3, i -> { for (LivingEntity held : strikeAround(cast, at, radius, cast.power() * .15)) { shove(cast, held, door, -.35, .05); controls.slow(cast.source, held, .5, 12); } });
        later(cast, 30, () -> strikeAround(cast, door, radius + .4, cast.power() * .55));
        return true;
    }
    private boolean arenaLeap(Cast cast) {
        Location aimed = targeting.aimGround(cast.source, cast.value("range")), goal = aimed == null ? null : targeting.landing(cast.source, aimed);
        if (goal == null) return noGround(cast.source);
        double radius = cast.value("radius");
        show(cast, goal, Targeting.flat(cast.source), BossVfx.arenaLeap(theme(cast), 13, radius));
        leap(cast, goal, 12, 2.2, () -> { for (LivingEntity target : strikeAround(cast, goal, radius, cast.power())) shove(cast, target, goal, .55, .35); });
        return true;
    }
    private boolean ovation(Cast cast) {
        double most = cast.value("radius"); double[] radii = {most * .5, most * .75, most}; Location at = cast.source.getLocation();
        show(cast, BossVfx.ovation(theme(cast), 8, 10, radii));
        every(cast, 8, 10, 3, i -> { for (LivingEntity target : strikeAround(cast, at, radii[i], cast.power() / 3)) controls.slow(cast.source, target, .3, 20); });
        return true;
    }
    private boolean moltenCrest(Cast cast) {
        int ticks = 18; double range = cast.value("range"), width = cast.value("width"), burn = cast.value("burn");
        Location start = cast.source.getLocation(); Vector way = Targeting.flat(cast.source), left = new Vector(way.getZ(), 0, -way.getX());
        show(cast, BossVfx.moltenCrest(theme(cast), ticks, range, width));
        Set<UUID> met = new HashSet<>();
        every(cast, 1, 1, ticks, i -> {
            Location crest = beside(start, way, BossVfx.crest(i + 1, ticks, range), 0);
            for (LivingEntity target : targeting.around(cast.source, crest, width / 2 + .6, 2.5)) {
                Vector off = target.getLocation().toVector().subtract(crest.toVector());
                if (Math.abs(off.dot(way)) > 1.3 || Math.abs(off.dot(left)) > width / 2 + .4 || !met.add(target.getUniqueId())) continue;
                hit(cast, target, (cast.power() - burn) * (met.size() == 1 ? 1 : SECONDARY));
                dot(cast, target, burn * (met.size() == 1 ? 1 : SECONDARY), 60); controls.slow(cast.source, target, .4, 50);
            }
        });
        return true;
    }
    private boolean tippedCrucible(Cast cast) {
        Location at = targeting.aimGround(cast.source, 16);
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius"); int seconds = cast.count("seconds");
        show(cast, at, Targeting.flat(cast.source), BossVfx.tippedCrucible(theme(cast), 20, seconds * 20, radius));
        later(cast, 20, () -> strikeAround(cast, at, radius, cast.power() * .4));
        every(cast, 35, 20, seconds, i -> { for (LivingEntity target : strikeAround(cast, at, radius, cast.power() * .6 / seconds)) controls.slow(cast.source, target, .35, 25); });
        return true;
    }
    private boolean truce(Cast cast) {
        Location at = cast.source.getLocation(); int ticks = cast.ticks("seconds"); double radius = cast.value("radius");
        show(cast, BossVfx.truce(theme(cast), ticks, 2.7, radius));
        wards.screen(cast, at.clone().add(0, 1, 0), 3.3, ticks, place -> true);
        every(cast, 4, 10, ticks / 10, i -> { for (Player friend : targeting.allies(cast.source, at, 3.2)) wards.ward(friend, cast.value("less"), 14); });
        later(cast, ticks, () -> { for (LivingEntity target : strikeAround(cast, at, radius, cast.power())) shove(cast, target, at, .7, .3); });
        return true;
    }
    private boolean threeVolleys(Cast cast) {
        Location at = targeting.aimGround(cast.source, 22);
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        show(cast, at, Targeting.flat(cast.source), BossVfx.threeVolleys(theme(cast), 10, 8, radius));
        every(cast, 10, 8, 3, i -> {
            for (LivingEntity target : strikeAround(cast, at, radius, cast.power() / 3)) {
                if (i == 0) controls.slow(cast.source, target, cast.value("slow"), 40); else if (i == 1) controls.expose(cast.source, target, .1, 40); else burn(cast, target, 60);
            }
        });
        return true;
    }
    private boolean brokenCrown(Cast cast) {
        double radius = cast.value("radius"); Location at = cast.source.getLocation(); int out = BossVfx.CROWN_OUT, rise = BossVfx.CROWN_RISE;
        show(cast, BossVfx.brokenCrown(theme(cast), radius));
        List<Set<UUID>> met = List.of(new HashSet<>(), new HashSet<>());
        every(cast, rise + 1, 1, out * 2, i -> {
            double far = .95 + (radius - .95) * BossVfx.pieces(rise + 1 + i); int way = i < out ? 0 : 1; Set<UUID> seen = met.get(way);
            for (LivingEntity target : targeting.around(cast.source, at, radius + .5, 3)) {
                // On the way out they take everything they have passed; coming home, everything they still have to pass.
                double distance = Math.sqrt(Math.pow(target.getLocation().getX() - at.getX(), 2) + Math.pow(target.getLocation().getZ() - at.getZ(), 2));
                if ((way == 0 ? distance > far + .5 : distance < far - .5) || !seen.add(target.getUniqueId())) continue;
                hit(cast, target, cast.power() * (way == 0 ? .6 : .4) * (seen.size() == 1 ? 1 : SECONDARY));
            }
        });
        return true;
    }
    private boolean thirteenLamps(Cast cast) {
        double radius = cast.value("radius"); int ticks = cast.ticks("seconds"), rays = 8, lit = 39; Location at = cast.source.getLocation(); VfxPlace lamps = new VfxPlace(at, Targeting.flat(cast.source));
        show(cast, BossVfx.thirteenLamps(theme(cast), radius, 3, ticks));
        shelter(cast, at, radius, 6, ticks - 10);
        int apart = Math.max(4, (ticks - lit - 4) / rays);
        every(cast, lit, apart, rays, i -> {
            List<LivingEntity> near = targeting.around(cast.source, at, radius + 4.5, 4);
            if (near.isEmpty()) return;
            LivingEntity target = near.get(0);
            // The lamp nearest to the enemy shines.
            Location best = null;
            for (int n = 0; n < 13; n++) { Location lamp = lamps.at(BossVfx.lampAt(n, radius, lit + i * apart)); if (best == null || lamp.distanceSquared(target.getLocation()) < best.distanceSquared(target.getLocation())) best = lamp; }
            Location chest = Targeting.chest(target);
            show(cast, best, flat(best, chest), BossVfx.lampRay(theme(cast), v(chest).sub(v(best))));
            for (int n = 0; n < near.size() && n < 4; n++) hit(cast, near.get(n), cast.power() / rays * (n == 0 ? 1 : SECONDARY));
        });
        return true;
    }
}
