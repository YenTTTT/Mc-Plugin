package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

/** The skills of the first four weapons from the village where a star fell: sword, axe, greatsword and scythe. */
final class StarArts extends ArtRuntime {
    StarArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("toss_star", this::tossStar).value("range", 4, 12).value("radius", 1.5, 3);
        second("toss_star").value("reach", 10, 32);
        active("split_log", this::splitLog).value("range", 2.5, 5);
        second("split_log").value("radius", 1.5, 3.5).value("burn", 0, 4);
        active("open_door", this::openDoor).value("range", 2.5, 5).value("knocks", 1, 5).value("seconds", 1, 3);
        second("open_door").value("range", 2.5, 6).value("more", 0, .2);
        active("harvest", this::harvest).value("radius", 2.5, 5);
        second("harvest").value("range", 2.5, 6).value("heal", 0, .08);
    }
    /** Whom somebody means who only looks roughly that way: under the crosshair, else the nearest in front. */
    private LivingEntity meant(Player player, double range) {
        LivingEntity aimed = targeting.aim(player, range);
        return aimed != null ? aimed : targeting.cone(player, player.getEyeLocation(), Targeting.flat(player), range, 60).stream().findFirst().orElse(null);
    }

    /** Everybody in front, the one who is meant first. */
    private List<LivingEntity> facing(Player player, double range, double degrees) {
        LivingEntity aimed = meant(player, range); List<LivingEntity> near = new ArrayList<>(targeting.cone(player, player.getEyeLocation(), Targeting.flat(player), range, degrees));
        if (near.remove(aimed)) near.addFirst(aimed);
        return near;
    }

    // ---- sword: a star is tossed up, and may be hit like a ball

    private boolean tossStar(Cast cast) {
        Player player = cast.source; double radius = cast.value("radius"); LivingEntity target = meant(player, cast.value("range"));
        VfxPlace feet = new VfxPlace(player.getLocation(), Targeting.flat(player)); Location from = feet.at(StarVfx.PALM), top = feet.at(StarVfx.TOP), spot = ahead(cast, 4);
        if (target != null) under(target, spot);
        Anchor star = new Anchor(v(from)), mark = new Anchor(v(spot));
        show(cast, from, Targeting.flat(player), StarVfx.tossed(theme(cast), star));
        show(cast, spot, Targeting.flat(player), StarVfx.landingMark(theme(cast), mark, radius));
        every(cast, 1, 1, StarVfx.LAND, i -> {
            if (target != null && target.isValid() && !target.isDead() && target.getWorld().equals(spot.getWorld())) under(target, spot);
            mark.move(v(spot)); star.move(StarVfx.tossedAt(i + 1, v(from), v(top), v(spot)));
        });
        later(cast, StarVfx.LAND, () -> {
            star.end(); mark.end(); show(cast, spot, Targeting.flat(player), StarVfx.landed(theme(cast), radius));
            strikeAround(cast, spot, radius, cast.power());
        });
        later(cast, 4, () -> then(cast, StarVfx.LAND - 6, bat -> {
            cast.stop(); mark.end(); star.end();
            batStar(bat, new Location(spot.getWorld(), star.at().x(), star.at().y(), star.at().z()), radius, cast.power() + bat.power());
        }));
        return true;
    }
    private void under(LivingEntity target, Location spot) {
        Location ground = targeting.ground(target.getLocation(), 1, 6), at = ground == null ? target.getLocation() : ground;
        spot.set(at.getX(), at.getY(), at.getZ());
    }
    private void batStar(Cast cast, Location star, double radius, double k) {
        Player player = cast.source; double speed = 1.5;
        show(cast, StarVfx.bat(theme(cast), v(star).sub(v(player.getLocation()))));
        later(cast, StarVfx.BAT, () -> {
            Location eye = player.getEyeLocation(), from = player.getLocation().add(Targeting.flat(player).multiply(StarVfx.BALL.z())).add(0, StarVfx.BALL.y(), 0);
            double reach = targeting.reach(eye, eye.getDirection(), cast.value("reach")); LivingEntity aimed = targeting.aim(player, reach);
            Vector way = (aimed == null ? eye.clone().add(eye.getDirection().multiply(reach)) : Targeting.chest(aimed)).toVector().subtract(from.toVector());
            if (way.dot(eye.getDirection()) < .5) way = eye.getDirection();
            Shot ball = shoot(cast, from, way.clone().normalize().multiply(speed)).thickness(.6).life((int) Math.ceil(cast.value("reach") / speed)).homing(aimed, .15);
            Runnable burst = () -> show(cast, ball.at(), Targeting.flat(player), StarVfx.homeRun(theme(cast), radius));
            Consumer<Location> miss = at -> { burst.run(); strikeAround(cast, at.clone().subtract(ball.velocity().normalize().multiply(.3)), radius, k); };
            launch(ball.onHit((shot, first) -> {
                burst.run(); hit(cast, first, k); shove(cast, first, player.getLocation(), .7, .3);
                for (LivingEntity other : targeting.around(player, first.getLocation(), radius, 3)) if (!other.equals(first)) hit(cast, other, k * SECONDARY);
                return true;
            }).onWall(miss).onEnd(miss), StarVfx.ball(theme(cast), ball.anchor));
        });
    }

    // ---- axe: a log is split, and its halves come back burning

    private boolean splitLog(Cast cast) {
        Player player = cast.source; double range = cast.value("range");
        Location block = ahead(cast, 2.4); Vector way = Targeting.flat(player); Location[] ends = {half(block, way, 1), half(block, way, -1)};
        Anchor pile = new Anchor(v(block)); int lie = 80;
        show(cast, block, way, StarVfx.splitLog(theme(cast), pile, v(ends[0]).sub(v(block)), v(ends[1]).sub(v(block)), range, lie));
        Set<UUID> met = new HashSet<>();
        later(cast, StarVfx.CUT, () -> {
            for (LivingEntity target : hitAll(cast, facing(player, range, StarVfx.CHOP), cast.power())) { met.add(target.getUniqueId()); shove(cast, target, block, .25, .2); }
        });
        for (Location end : ends) every(cast, StarVfx.CUT + 1, 1, StarVfx.FLY, i -> touch(cast, block, end, (i + 1.0) / StarVfx.FLY, cast.power() * SECONDARY, met));
        later(cast, StarVfx.CUT + StarVfx.FLY, () -> then(cast, lie, stoke -> { cast.stop(); pile.end(); stoke(stoke, block, way, ends); }));
        return true;
    }
    /** Where a half comes to rest: well to the side, and never behind a wall. */
    private Location half(Location block, Vector way, int side) {
        Vector out = new Vector(way.getZ(), 0, -way.getX()).multiply(side * 3.4).add(way.clone().multiply(.6));
        double far = Math.max(0, targeting.reach(block.clone().add(0, .6, 0), out, out.length() + .4) - .4);
        return beside(block, out.clone().normalize(), Math.min(far, out.length()), 0);
    }
    private void touch(Cast cast, Location from, Location to, double t, double k, Set<UUID> met) {
        Location at = from.clone().add(to.toVector().subtract(from.toVector()).multiply(StarVfx.flung(t)));
        for (LivingEntity target : targeting.around(cast.source, at, .7, 2)) if (met.add(target.getUniqueId())) hit(cast, target, k);
    }
    private void stoke(Cast cast, Location block, Vector way, Location[] ends) {
        double radius = cast.value("radius"); Set<UUID> met = new HashSet<>(); Player player = cast.source;
        show(cast, block, way, StarVfx.stoke(theme(cast), v(ends[0]).sub(v(block)), v(ends[1]).sub(v(block)), radius));
        for (Location end : ends) every(cast, StarVfx.LIGHT, 1, StarVfx.MEET - StarVfx.LIGHT - 3, i -> {
            double t = StarVfx.homeward(StarVfx.LIGHT + i);
            for (LivingEntity target : targeting.around(player, end.clone().add(block.toVector().subtract(end.toVector()).multiply(t)), .7, 2)) if (met.add(target.getUniqueId())) hit(cast, target, cast.power() * SECONDARY);
        });
        later(cast, StarVfx.MEET, () -> {
            int[] nth = {0};
            for (LivingEntity target : targeting.around(player, block, radius, 3)) {
                double whole = nth[0]++ == 0 ? 1 : SECONDARY;
                hit(cast, target, cast.power() * (whole - (met.contains(target.getUniqueId()) ? SECONDARY : 0)));
                burn(cast, target, cast.ticks("burn")); shove(cast, target, block, .4, .35);
            }
        });
    }

    // ---- greatsword: a stable door that is held before oneself and kicked open

    /** A door somebody holds. The anchor's phase counts the knocks it took. */
    private record Door(Cast cast, Anchor anchor, int knocks) {}
    private final Map<UUID, Door> doors = new HashMap<>();

    private boolean openDoor(Cast cast) {
        Player player = cast.source; int hold = cast.ticks("seconds"), shut = StarHomeVfx.SHUT; double range = cast.value("range");
        Door door = new Door(cast, new Anchor(v(player.getLocation())), cast.count("knocks")); doors.put(player.getUniqueId(), door);
        show(cast, StarHomeVfx.door(theme(cast), door.anchor, range, door.knocks, shut + hold));
        every(cast, 1, 1, shut + hold, i -> door.anchor.move(v(player.getLocation())).turn(v(Targeting.flat(player))));
        later(cast, shut, () -> {
            for (LivingEntity target : hitAll(cast, facing(player, range, StarHomeVfx.DOORWAY), cast.power())) shove(cast, target, player.getLocation(), .3, .1);
            then(cast, hold, kick -> { cast.stop(); doors.remove(player.getUniqueId(), door); door.anchor.end(); kickOpen(kick, door.anchor.phase); });
        });
        later(cast, shut + hold, () -> { doors.remove(player.getUniqueId(), door); door.anchor.end(); });
        return true;
    }
    private void kickOpen(Cast cast, int knocks) {
        Player player = cast.source; double range = cast.value("range");
        show(cast, StarHomeVfx.kick(theme(cast), knocks, range));
        later(cast, StarHomeVfx.KICK, () -> {
            for (LivingEntity target : hitAll(cast, facing(player, range, StarHomeVfx.DOORWAY), cast.power() + cast.value("more") * knocks)) shove(cast, target, player.getLocation(), .8 + .15 * knocks, .3);
        });
    }
    /** What comes from the front knocks on the door instead. A boss does not knock twice. */
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        Door door = doors.get(victim.getUniqueId());
        if (door == null || attacker == null || event.isCancelled() || !alive(door.cast) || door.anchor.phase >= door.knocks || lingering(event, attacker)) return;
        if (flat(victim.getLocation(), attacker.getLocation()).dot(Targeting.flat(victim)) < .4) return;
        avert(event); door.anchor.phase = controls.boss(attacker) ? door.knocks : door.anchor.phase + 1;
    }
    @Override protected void onTick(long now) { doors.values().removeIf(door -> !alive(door.cast)); }
    @Override protected void onCancel(Player player) { doors.remove(player.getUniqueId()); }
    @Override protected void onClear() { doors.clear(); }

    // ---- scythe: wheat is mown, and becomes a loaf

    private boolean harvest(Cast cast) {
        Player player = cast.source; double radius = cast.value("radius"); Location field = player.getLocation(); Vector way = Targeting.flat(player); LivingEntity aimed = meant(player, radius);
        Anchor sheaves = new Anchor(v(field)); int lie = 100, first = StarHomeVfx.GROW;
        show(cast, field, way, StarHomeVfx.harvest(theme(cast), sheaves, radius, lie));
        Set<UUID> met = new HashSet<>();
        every(cast, first, 1, StarHomeVfx.MOW + 1, i -> {
            double cut = StarHomeVfx.mown(first + i);
            List<LivingEntity> there = targeting.around(player, field, radius, 3); LivingEntity main = there.contains(aimed) ? aimed : there.isEmpty() ? null : there.getFirst();
            for (LivingEntity target : there) {
                Vector off = target.getLocation().toVector().subtract(field.toVector()); double ahead = off.dot(way), left = off.dot(new Vector(way.getZ(), 0, -way.getX()));
                if (ahead < -.3 || Math.atan2(left, Math.max(0, ahead)) > cut || !met.add(target.getUniqueId())) continue;
                hit(cast, target, cast.power() * share(main, target, met.size()));
            }
        });
        later(cast, first + StarHomeVfx.MOW + 2, () -> then(cast, lie, bake -> { cast.stop(); sheaves.end(); bake(bake, field, way); }));
        return true;
    }
    private void bake(Cast cast, Location field, Vector way) {
        Player player = cast.source; double range = cast.value("range"); VfxPlace mown = new VfxPlace(field, way); List<V> from = new ArrayList<>();
        for (V sheaf : StarHomeVfx.SHEAVES) from.add(v(mown.at(sheaf)).sub(v(player.getLocation())));
        Anchor anchor = follow(cast, player, 0);
        show(cast, StarHomeVfx.bread(theme(cast), anchor, from, range));
        every(cast, 1, 1, StarHomeVfx.BONK, i -> anchor.turn(v(Targeting.flat(player))));
        later(cast, StarHomeVfx.BAKED, () -> heal(cast, player, cast.value("heal")));
        later(cast, StarHomeVfx.BONK, () -> {
            hitAll(cast, facing(player, range, StarHomeVfx.CLUB), cast.power());
        });
    }
}
