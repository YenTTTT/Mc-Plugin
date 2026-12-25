package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.WeaponTheme;
import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.*;

/** The common body of weapon skills: the colours of the weapon that is used, and the few moves several skills share. */
abstract class ArtRuntime extends SeriesRuntime {
    private final Map<Talent, WeaponTheme> themes = new IdentityHashMap<>();
    protected final Wards wards;
    protected ArtRuntime(TalentRuntimes hub, Wards wards) { super(hub, "weapon_art"); this.wards = wards; }

    void adopt(Talent skill, WeaponTheme theme) { themes.put(skill, theme); }
    void forgetAll() { themes.clear(); }
    protected final WeaponTheme theme(Cast cast) { return themes.getOrDefault(cast.talent, WeaponTheme.PLAIN); }

    /** The ground in front of the holder. */
    protected final Location ahead(Cast cast, double distance) { return beside(cast.source.getLocation(), Targeting.flat(cast.source), distance, 0); }
    /** A place on the ground, so many steps along a direction and so many to its left. */
    protected final Location beside(Location from, Vector way, double along, double left) {
        Location place = from.clone().add(way.clone().multiply(along)).add(new Vector(way.getZ(), 0, -way.getX()).multiply(left));
        Location ground = targeting.ground(place);
        return ground == null ? place : ground;
    }
    protected static Vector flat(Location from, Location to) {
        Vector way = to.toVector().subtract(from.toVector()).setY(0);
        return way.lengthSquared() < 1e-4 ? new Vector(0, 0, 1) : way.normalize();
    }
    /**
     * Strikes whomever a moving thing touches. Each target is met once per pass; the first of a pass takes the full
     * share, the others less.
     */
    protected final void sweep(Cast cast, int delay, int ticks, IntFunction<Location> path, double radius, IntUnaryOperator pass, IntToDoubleFunction power, Consumer<LivingEntity> also) {
        Map<Integer, Set<UUID>> met = new HashMap<>();
        every(cast, delay, 1, ticks, i -> {
            int round = pass.applyAsInt(i);
            Set<UUID> seen = met.computeIfAbsent(round, key -> new HashSet<>());
            for (LivingEntity target : targeting.around(cast.source, path.apply(i), radius, 2.5)) {
                if (!seen.add(target.getUniqueId())) continue;
                hit(cast, target, power.applyAsDouble(round) * (seen.size() == 1 ? 1 : SECONDARY));
                if (also != null) also.accept(target);
            }
        });
    }
    protected final void sweep(Cast cast, int delay, int ticks, IntFunction<Location> path, double radius, double power, Consumer<LivingEntity> also) {
        sweep(cast, delay, ticks, path, radius, i -> 0, round -> power, also);
    }
    /** The target and those near it, each the closest to the one before. */
    protected final List<LivingEntity> chain(Cast cast, LivingEntity first, int count, double range) {
        List<LivingEntity> chain = new ArrayList<>(List.of(first));
        while (chain.size() < count) {
            LivingEntity next = targeting.around(cast.source, chain.getLast().getLocation(), range).stream().filter(other -> !chain.contains(other)).findFirst().orElse(null);
            if (next == null) break;
            chain.add(next);
        }
        return chain;
    }
    /** In a skill that passes over many, the one the holder looked at takes the full share; without such a one, the first that is met. */
    protected static double share(LivingEntity aimed, LivingEntity target, int met) { return (aimed == null ? met == 1 : target.equals(aimed)) ? 1 : SECONDARY; }
    /** Jumps in an arc to a place on the ground. */
    protected final void leap(Cast cast, Location goal, int ticks, double height, Runnable landed) {
        Location start = cast.source.getLocation();
        every(cast, 1, 1, ticks, i -> {
            double t = (i + 1.0) / ticks;
            Vector wanted = start.toVector().multiply(1 - t).add(goal.toVector().multiply(t)).add(new Vector(0, 4 * height * t * (1 - t), 0));
            Vector velocity = wanted.subtract(cast.source.getLocation().toVector());
            if (velocity.length() > 2.4) velocity.normalize().multiply(2.4);
            cast.source.setVelocity(velocity); cast.source.setFallDistance(0);
        });
        later(cast, ticks + 1, () -> { cast.source.setVelocity(new Vector(0, -.1, 0)); cast.source.setFallDistance(0); landed.run(); });
    }
    protected final List<LivingEntity> strikeAround(Cast cast, Location at, double radius, double k) { return hitAll(cast, targeting.around(cast.source, at, radius, 3), k); }
}
