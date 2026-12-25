package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.Anchor;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** The skills of the other four weapons from the village where a star fell: spear, staff, bow and musket. */
final class VillageArts extends ArtRuntime {
    /** How far beside the crosshair an enemy may stand and still be meant, in degrees of the full cone. */
    private static final double NEAR = 26;

    VillageArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("pole_vault", this::poleVault).value("range", 3, 6).value("over", 1.5, 5);
        second("pole_vault").value("reach", 6, 18).value("radius", 1.5, 4).value("root", .5, 2);
        active("light_lamp", this::lightLamp).value("range", 8, 28).value("seconds", 2, 8);
        second("light_lamp").value("far", 4, 16).value("more", 0, .5);
        active("call_birds", this::callBirds).value("range", 8, 32);
        second("call_birds").value("seconds", 1, 4).value("slow", 0, .5).value("expose", 0, .2);
        active("fireworks", this::fireworks).value("radius", 2, 5).value("fuse", .5, 2);
        second("fireworks").value("wide", 2, 7);
    }
    private static Location hand(Player player) {
        Vector way = player.getEyeLocation().getDirection();
        return player.getEyeLocation().add(way.clone().multiply(.9)).add(new Vector(-way.getZ(), 0, way.getX()).multiply(.35)).add(0, -.3, 0);
    }
    private static boolean gone(LivingEntity target) { return target == null || target.isDead() || !target.isValid(); }
    /** Whom the holder means: under the crosshair, or beside it. Null for nobody. */
    private LivingEntity meant(Player player, double range) {
        LivingEntity target = targeting.aim(player, range);
        return target != null ? target : targeting.cone(player, player.getEyeLocation(), player.getEyeLocation().getDirection(), range, NEAR).stream().findFirst().orElse(null);
    }
    /** The one the holder means now, else the old one, else whoever is nearest to the place. */
    private LivingEntity next(Player player, double range, LivingEntity old, Location at) {
        LivingEntity target = meant(player, range);
        if (target != null) return target;
        return gone(old) ? targeting.around(player, at, 10, 5).stream().findFirst().orElse(null) : old;
    }
    /** Everybody around a place, the main target first. */
    private List<LivingEntity> crowd(Cast cast, LivingEntity main, Location at, double radius) {
        List<LivingEntity> targets = new ArrayList<>(targeting.around(cast.source, at, radius, Math.max(3, radius)));
        if (!gone(main)) { targets.remove(main); targets.addFirst(main); }
        return targets;
    }

    // ---- the laundry pole

    static final int PLANT = 4, FLY = 28, DIVE = 7;

    /** The pole is set on somebody's foot, and the holder goes over him. */
    private boolean poleVault(Cast cast) {
        Player player = cast.source; Location from = player.getLocation(); double range = cast.value("range");
        LivingEntity under = targeting.aim(player, range);
        Vector way = under == null ? Targeting.flat(player) : flat(from, under.getLocation());
        double there = under == null ? 3 : Math.max(1, under.getLocation().toVector().subtract(from.toVector()).setY(0).length());
        Location foot = beside(from, way, there, 0), slid = targeting.slide(player, way, there + cast.value("over")), goal = slid == null ? from : slid;
        show(cast, from, way, new VillageVfx.Vault(theme(cast), follow(cast, player, 0), v(foot)));
        later(cast, PLANT, () -> {
            hitAll(cast, crowd(cast, under, foot, 1.4), cast.power());
            leap(cast, goal, FLY, 3.4, () -> {});
            then(cast, FLY, dive -> { cast.stop(); hangUp(dive); });
        });
        return true;
    }
    private void hangUp(Cast cast) {
        Player player = cast.source; double reach = cast.value("reach"), radius = cast.value("radius"); int root = cast.ticks("root");
        LivingEntity under = targeting.aim(player, reach);
        Location aimed = targeting.aimGround(player, reach), below = targeting.ground(player.getLocation(), 1, 12), at = aimed != null ? aimed : below != null ? below : player.getLocation();
        Vector way = flat(player.getLocation(), at);
        Location beside = targeting.landing(player, at.clone().subtract(way.clone().multiply(1.4))), goal = beside == null ? at : beside;
        show(cast, at, way, new VillageVfx.Laundry(theme(cast), follow(cast, player, 0), radius, root));
        leap(cast, goal, DIVE - 1, 0, () -> { for (LivingEntity target : hitAll(cast, crowd(cast, under, at, radius), cast.power())) controls.root(player, target, root); });
    }

    // ---- the lamp

    static final int SPARK = 6, BURN = 16, HOP = 10;
    /** The share of the first touch; the rest burns. */
    private static final double TOUCH = .4;
    /** A flame, whom it sits on and what it has left to burn. */
    private static final class Flame { LivingEntity on; Location at; int left; Anchor seat; }

    private boolean lightLamp(Cast cast) {
        Player player = cast.source; double range = cast.value("range"); LivingEntity target = targeting.aim(player, range);
        if (target == null) return noTarget(player);
        int burns = Math.max(1, cast.ticks("seconds") / BURN); double each = cast.power() * (1 - TOUCH) / burns;
        Flame flame = new Flame(); flame.on = target; flame.at = target.getLocation(); flame.left = burns;
        Location from = hand(player);
        show(cast, from, flat(from, flame.at), VillageVfx.spark(theme(cast), v(crown(target)).sub(v(from)), SPARK));
        later(cast, SPARK, () -> { hit(cast, target, cast.power() * TOUCH); sit(cast, flame, each, 1); offerHop(cast, flame, each, range, burns * BURN); });
        return true;
    }
    private static Location crown(LivingEntity target) { return target.getLocation().add(0, target.getHeight(), 0); }
    /** The flame burns whom it sits on. When he dies it stays where he fell, and waits. */
    private void sit(Cast cast, Flame flame, double each, double fierce) {
        int ticks = flame.left * BURN; Location crown = crown(flame.on);
        Anchor seat = flame.seat = new Anchor(v(crown));
        show(cast, crown, flat(cast.source.getLocation(), crown), new VillageVfx.Lamp(theme(cast), seat, ticks, fierce));
        every(cast, 1, 1, ticks, i -> {
            if (gone(flame.on)) return;
            flame.at = flame.on.getLocation(); seat.move(v(crown(flame.on)));
            if ((i + 1) % BURN == 0) { flame.left--; hit(cast, flame.on, each); }
        });
    }
    private void offerHop(Cast cast, Flame flame, double each, double range, int ticks) {
        long until = now() + ticks;
        then(cast, ticks, hop -> {
            LivingEntity target = next(cast.source, range, flame.on, flame.at);
            if (target == null) { noTarget(cast.source); offerHop(cast, flame, each, range, (int) (until - now())); return; }
            cast.stop(); flame.seat.end(); jump(hop, flame, target, each);
        });
    }
    /** From one to the other, past a row of lamps that light up one by one. */
    private void jump(Cast cast, Flame flame, LivingEntity target, double each) {
        boolean same = target.equals(flame.on); Location from = flame.at.clone(), to = target.getLocation(); double distance = same ? 0 : from.distance(to);
        double bonus = Math.min(1, distance / cast.value("far")) * cast.value("more");
        show(cast, from, same ? flat(cast.source.getLocation(), from) : flat(from, to), VillageVfx.lane(theme(cast), v(to).sub(v(from)), target.getHeight(), same, HOP));
        later(cast, HOP, () -> {
            flame.on = target; hit(cast, target, cast.power() * (1 + bonus));
            if (flame.left > 0) sit(cast, flame, each, 1.25 + bonus);
        });
    }

    // ---- the birds

    static final int ROUSED = 8, FIRST = 16, APART = 4, BIRDS = 3, CIRCLE = 70, SETTLE = 8, PECK = 8;
    /** The birds, whom they are angry with, and how many have not dived yet. */
    private static final class Flock { LivingEntity prey; Location at; int left = BIRDS; Anchor center; }

    private boolean callBirds(Cast cast) {
        Player player = cast.source; double range = cast.value("range"); LivingEntity prey = meant(player, range);
        if (prey == null) return noTarget(player);
        Flock flock = new Flock(); flock.prey = prey; flock.at = prey.getLocation(); flock.center = new Anchor(v(flock.at)); flock.center.value = prey.getHeight();
        int stay = FIRST + APART * BIRDS + CIRCLE;
        show(cast, hand(player), Targeting.flat(player), VillageSkyVfx.upward(theme(cast)));
        show(cast, flock.at, flat(player.getLocation(), flock.at), new VillageSkyVfx.Birds(theme(cast), flock.center, stay + SETTLE + 100));
        every(cast, 1, 1, stay, i -> {
            if (gone(flock.prey)) flock.prey = targeting.around(player, flock.at, 8, 4).stream().findFirst().orElse(null);
            else { flock.at = flock.prey.getLocation(); flock.center.value = flock.prey.getHeight(); }
            glide(flock, .35);
        });
        every(cast, FIRST, APART, BIRDS, i -> { flock.left--; if (!gone(flock.prey)) hit(cast, flock.prey, cast.power() / BIRDS); });
        later(cast, stay, flock.center::end);
        later(cast, ROUSED, () -> then(cast, stay - ROUSED, sit -> { cast.stop(); distract(sit, flock, range, cast.power() / BIRDS); }));
        return true;
    }
    private static void glide(Flock flock, double share) { flock.center.move(flock.center.at().lerp(v(flock.at), share)); }
    /** They sit down on the head of the one the holder looks at. Whoever has not dived yet does it now. */
    private void distract(Cast cast, Flock flock, double range, double dive) {
        Player player = cast.source; int ticks = cast.ticks("seconds"), pecks = Math.max(1, ticks / PECK);
        LivingEntity prey = flock.prey = next(player, range, flock.prey, flock.at);
        if (prey == null) { flock.center.end(); return; }
        flock.center.phase = 1; flock.center.value = prey.getHeight();
        every(cast, 1, 1, SETTLE + ticks, i -> { if (gone(prey)) { flock.center.end(); return; } flock.at = prey.getLocation(); glide(flock, i < SETTLE ? .4 : 1); });
        later(cast, SETTLE, () -> {
            hit(cast, prey, dive * flock.left);
            controls.slow(player, prey, cast.value("slow"), ticks); controls.expose(player, prey, cast.value("expose"), ticks);
        });
        every(cast, SETTLE + PECK, PECK, pecks, i -> { if (!gone(prey)) hit(cast, prey, cast.power() / pecks); });
        later(cast, SETTLE + ticks + 1, flock.center::end);
    }

    // ---- the rocket

    static final int SECOND = 5;
    private static final int LIFE = 70;
    private static final double SLOW = .32, FAST = .62;
    /** The rocket, and whom it sticks to. */
    private static final class Rocket { LivingEntity on; Location at; Anchor fuse; }

    private boolean fireworks(Cast cast) {
        Player player = cast.source; Location from = hand(player); int fuse = cast.ticks("fuse"); double radius = cast.value("radius");
        Rocket rocket = new Rocket(); rocket.at = from;
        Shot shot = shoot(cast, from, player.getEyeLocation().getDirection().multiply(SLOW)).thickness(.45).life(LIFE);
        Runnable burst = () -> { close(cast); show(cast, rocket.at, Targeting.flat(player), VillageSkyVfx.flower(theme(cast), radius)); hitAll(cast, crowd(cast, rocket.on, rocket.at, radius), cast.power()); };
        shot.onStep(flying -> { rocket.at = flying.at(); steer(player, flying); }).onWall(at -> { rocket.at = at; burst.run(); }).onEnd(at -> { rocket.at = at; burst.run(); });
        shot.onHit((flying, target) -> {
            rocket.on = target; rocket.at = Targeting.chest(target); rocket.fuse = new Anchor(v(rocket.at));
            show(cast, rocket.at, flying.velocity(), new VillageSkyVfx.Fuse(theme(cast), rocket.fuse, fuse, target.getWidth() / 2));
            every(cast, 1, 1, fuse, i -> { if (!gone(target)) { rocket.at = Targeting.chest(target); rocket.fuse.move(v(rocket.at)); } });
            later(cast, fuse, () -> { rocket.fuse.end(); burst.run(); });
            then(cast, fuse, now -> now(now, cast, shot, rocket));
            return true;
        });
        if (!launch(shot, new VillageSkyVfx.Rocket(theme(cast), shot.anchor, LIFE))) return false;
        then(cast, LIFE, now -> now(now, cast, shot, rocket));
        return true;
    }
    /** It turns toward the crosshair, slowly enough to be seen and quickly enough to be of use, and gets faster. */
    private void steer(Player player, Shot shot) {
        Location eye = player.getEyeLocation(); Vector goal = eye.toVector().add(eye.getDirection().multiply(eye.distance(shot.at()) + 4)), way = shot.velocity(); double speed = Math.min(FAST, way.length() + .012);
        shot.velocity(way.normalize().multiply(.75).add(goal.subtract(shot.at().toVector()).normalize().multiply(.25)).normalize().multiply(speed));
    }
    /** Red at once with what the rocket was good for anyway, then gold and green. */
    private void now(Cast cast, Cast flight, Shot shot, Rocket rocket) {
        flight.stop(); shot.finish(); if (rocket.fuse != null) rocket.fuse.end();
        double wide = cast.value("wide"); Location at = rocket.at.clone();
        show(cast, at, Targeting.flat(cast.source), VillageSkyVfx.finale(theme(cast), wide));
        hitAll(cast, crowd(cast, rocket.on, at, wide), flight.power());
        every(cast, SECOND, SECOND, 2, i -> hitAll(cast, crowd(cast, rocket.on, at, wide), cast.power() / 2));
    }
}
