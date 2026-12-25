package com.customrpg.talents.series.weapon;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.series.weapon.Arms.Pose;
import com.customrpg.talents.series.weapon.WeaponVfx.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

import static com.customrpg.talents.series.weapon.Arms.*;

/** The armoury every player has: weapons are brought on stage, stand in the ground, leap at enemies and leave again. */
abstract class WeaponBase extends SeriesRuntime {
    static final int CAP = 6, STAY = 240, RHYTHM = 120, STEPS = 3, SLOWED = 30;
    /** What a blow of a woken weapon is worth. */
    static final double NIP = .07;
    /** A weapon that stands this near to its owner must mind his eyes. */
    private static final double NEAR = 3.5;
    static final Vector SOUTH = new Vector(0, 0, 1);

    record Beat(String skill, int steps, long until) {}
    /** Recalled weapons that circle their owner. */
    static final class Guard { final Cast cast; final List<Arm> arms; final long until; long next; Guard(Cast cast, List<Arm> arms, long until) { this.cast = cast; this.arms = arms; this.until = until; } }
    /** Everything one player has out. The items know what stands in the ground; this also knows what is in the air. */
    static final class Armoury {
        final Player owner; final Anchor body; final Shelf shelf = new Shelf(); final List<Arm> arms = shelf.arms;
        Guard guard; int next; long nextHop;
        Armoury(Player owner, V at) { this.owner = owner; body = new Anchor(at); }
    }
    /** Weapons that are shown together. */
    static final class Shelf { final List<Arm> arms = new ArrayList<>(); Arsenal stage; V pitched; int beat; long check; }
    final Placed<Arm> standing = placed();
    final Map<UUID, Armoury> armouries = new HashMap<>();
    final Map<UUID, Beat> beats = new HashMap<>();

    WeaponBase(TalentRuntimes hub) { super(hub, TalentBranch.WEAPON); }

    // ---- the armoury

    Armoury armoury(Player owner) {
        Armoury own = armouries.computeIfAbsent(owner.getUniqueId(), id -> new Armoury(owner, v(owner.getLocation())));
        own.body.move(v(owner.getLocation())).turn(v(Targeting.flat(owner)));
        return own;
    }
    /** Brings a weapon on stage. There is room for 64 parts, so the ones already leaving, then the oldest, give way. */
    Arm fetch(Cast cast, Kind kind, Motion motion) { return fetch(cast, kind, motion, Detail.WHOLE); }
    Arm fetch(Cast cast, Kind kind, Motion motion, Detail detail) {
        Armoury own = armoury(cast.source);
        Arm arm = new Arm(kind, cast, own.next++ % 90, motion, now());
        arm.detail = detail;
        own.arms.add(arm);
        int parts = own.arms.stream().mapToInt(Arm::count).sum();
        while (parts > Arsenal.BUDGET) {
            Arm out = own.arms.stream().filter(other -> other.gone != Long.MAX_VALUE).findFirst().orElse(own.arms.getFirst());
            uproot(out);
            own.arms.remove(out); parts -= out.count();
        }
        if (own.shelf.stage == null || own.shelf.stage.over) raise(own, own.shelf);
        return arm;
    }
    /** Sets up the display of a shelf around the owner. */
    void raise(Armoury own, Shelf shelf) {
        if (shelf.stage != null) shelf.stage.over = true;
        own.body.move(v(own.owner.getLocation()));
        shelf.stage = new Arsenal(own.body, shelf.arms); shelf.pitched = own.body.at(); shelf.beat = 0; shelf.check = now() + 10;
        stage(proc(own.owner, null), own, shelf.stage, VisualStage.ULTIMATE);
    }
    /** Sets it up again when it was taken away, or when its owner has walked far from where it was set up. */
    void watch(Armoury own, Shelf shelf) {
        if (shelf.stage == null || shelf.stage.over) return;
        if (shelf.arms.isEmpty()) { shelf.stage.over = true; return; }
        if (now() < shelf.check) return;
        boolean stopped = shelf.stage.beat == shelf.beat;
        shelf.beat = shelf.stage.beat; shelf.check = now() + 10;
        if (stopped || own.body.at().sub(shelf.pitched).length() > 24) raise(own, shelf);
    }
    void stage(Cast cast, Armoury own, Stage picture, int priority) { show(cast, place(own.owner, own.body.at()), SOUTH, picture, priority); }
    /** From now on the weapon stands in the world: it counts, wakes up, can be called, and serves its time. */
    void plant(Arm arm, Location at) {
        Player owner = arm.cast.source;
        if (arm.gone != Long.MAX_VALUE || !armoury(owner).arms.contains(arm)) return;
        arm.item = standing.add(arm.cast, at, arm, CAP + (int) passive(owner, "weapon_rack", "more", 0), STAY + (int) (20 * passive(owner, "weapon_rack", "linger", 0)));
        arm.detail = Detail.STANDING; arm.until = Long.MAX_VALUE; arm.busy = Math.max(arm.busy, now() + 4);
    }
    /** Out of the ground. What its skill still offered goes with it. */
    void uproot(Arm arm) {
        if (arm.item == null) return;
        standing.remove(arm.item); arm.item = null; close(arm.cast);
    }
    void leave(Arm arm) {
        uproot(arm);
        if (arm.gone != Long.MAX_VALUE) return;
        arm.play(fade(arm.pose(now())), now()); arm.gone = now() + FADE + 1;
    }
    /** A standing weapon leaps at an enemy and comes down on its far side. */
    Motion jump(Cast cast, Arm arm, LivingEntity target, double k, Strikes strikes) {
        Player source = cast.source;
        Location feet = target.getLocation(), chest = Targeting.chest(target);
        Vector away = feet.toVector().subtract(source.getLocation().toVector()).setY(0), way = away.lengthSquared() < .01 ? Targeting.flat(source) : away.normalize();
        Location land = targeting.ground(feet.clone().add(way.clone().multiply(1.2 + target.getWidth() / 2)), 1, 3);
        if (land == null || targeting.protectedAt(land) || !targeting.clear(chest, land.clone().add(0, .6, 0))) land = arm.item.at.clone();
        V ahead = v(way);
        Motion leap = hop(arm.kind, arm.pose(now()), v(chest), rest(arm.kind, v(land), ahead, 1), ahead, arm.item.at.distance(source.getLocation()) < NEAR);
        arm.play(leap, now()); arm.busy = now() + HOP + 4; arm.detail = Detail.TRAVELLING;
        later(cast, HOP + 1, () -> { if (arm.item != null) arm.detail = Detail.STANDING; });
        arm.item.at.set(land.getX(), land.getY(), land.getZ());
        later(cast, CHOP + 1, () -> { if (targeting.enemy(source, target) && v(Targeting.chest(target)).sub(v(chest)).length() < 2.5) cut(cast, strikes, target, k, ahead); });
        return leap;
    }

    /** Comes down in the ground at a place, or stays stuck in the wall it met there. */
    void stick(Cast cast, Arm arm, Location at, Vector way, int ticks) {
        Location ground = targeting.ground(at, 1, 2);
        boolean wall = ground == null || at.getY() - ground.getY() > 1.2;
        Location spot = wall ? at : ground;
        if (targeting.protectedAt(spot)) { leave(arm); return; }
        V dir = v(way).unit();
        Pose rest = wall ? new Pose(v(at).sub(dir.mul(Math.max(1.1, arm.kind.bite.y()) * .95)), along(dir), 1) : rest(arm.kind, v(ground), v(way.clone().setY(0).lengthSquared() < .01 ? Targeting.flat(cast.source) : way), arm.kind == Kind.GREAT ? .8 : 1);
        arm.play(stand(arm.kind, rest, .2).from(arm.pose(now()), ticks), now());
        later(cast, ticks + 1, () -> { show(cast, spot, Targeting.flat(cast.source), new Landing(1, new Strikes(true))); plant(arm, spot); });
    }
    /** The end of a throw that met nothing: it comes down to the ground, or is gone when there is none near. */
    void drop(Cast cast, Arm arm, Location at, Vector way) {
        Location ground = targeting.ground(at, 1, 12);
        if (ground == null) leave(arm); else stick(cast, arm, ground, way, 4 + (int) Math.max(0, at.getY() - ground.getY()));
    }
    /** The far side of an enemy, seen from the owner, or its feet when there is no room. */
    Location beyond(Player source, LivingEntity target, double far) {
        Vector away = toward(source, v(target.getLocation()));
        Location land = targeting.ground(target.getLocation().add(away.multiply(far + target.getWidth() / 2)), 1, 3);
        return land != null && !targeting.protectedAt(land) && targeting.clear(Targeting.chest(target), land.clone().add(0, .6, 0)) ? land : targeting.ground(target.getLocation(), 1, 5);
    }
    List<LivingEntity> others(Player source, LivingEntity prey, double radius) { return targeting.around(source, prey.getLocation(), radius, 2.5).stream().filter(target -> target != prey).toList(); }
    static Vector toward(Player source, V at) {
        Vector way = vector(at).subtract(source.getLocation().toVector()).setY(0);
        return way.lengthSquared() < .04 ? Targeting.flat(source) : way.normalize();
    }
    Anchor chest(Cast cast, LivingEntity target) { return follow(cast, target, target.getHeight() * .55).move(v(Targeting.chest(target))); }

    // ---- small helpers

    /** Runs when the picture of a skill reaches an age. A key press falls between two ticks, so its picture begins one tick later. */
    void when(Cast cast, int age, Runnable action) { later(cast, age + 1, action); }
    boolean cut(Cast cast, Strikes strikes, LivingEntity target, double k, V way) {
        strikes.add(v(Targeting.chest(target)), way);
        return hit(cast, target, k);
    }
    static Vector vector(V at) { return new Vector(at.x(), at.y(), at.z()); }
    static Location place(Player near, V at) { return new Location(near.getWorld(), at.x(), at.y(), at.z()); }
    static Frame facing(Location feet, Vector way) { return Frame.facing(v(feet), v(way), 0); }
    /** The ground at a place in front of the caster, or as near to it as walls and edges allow. */
    Location ahead(Player source, Frame frame, V wanted) {
        Location feet = source.getLocation();
        double free = targeting.reach(feet.clone().add(0, 1, 0), vector(frame.forward()), wanted.z() + .5) - .5;
        for (double d = Math.min(wanted.z(), free); d > .7; d -= .8) {
            Location ground = targeting.ground(place(source, frame.point(new V(wanted.x(), 0, d))), 1, 3);
            if (ground != null && !targeting.protectedAt(ground)) return ground;
        }
        return feet;
    }
    /** Follows the ground one block at a time until a wall, a hole or a town ends it. */
    List<Location> track(Location from, Vector way, double length) {
        List<Location> path = new ArrayList<>();
        Location last = from;
        for (int i = 1; i <= length; i++) {
            Location next = targeting.ground(last.clone().add(way), 1, 2);
            if (next == null || targeting.protectedAt(next) || !targeting.clear(last.clone().add(0, 1.1, 0), next.clone().add(0, 1.1, 0))) break;
            path.add(last = next);
        }
        return path;
    }
    int steps(Player source) { Beat beat = beats.get(source.getUniqueId()); return beat == null || beat.until <= now() ? 0 : beat.steps; }
    double rhythm(Player source) { return 1 + steps(source) * passive(source, "weapon_rhythm", "bonus", 0); }
    /** The power of this cast. Another weapon than last time adds a step, the same one breaks the rhythm. */
    double force(Cast cast) {
        Player source = cast.source;
        if (!knows(source, "weapon_rhythm")) return cast.power();
        Beat last = beats.get(source.getUniqueId());
        int steps = last == null || last.until <= now() || last.skill.equals(cast.skill) ? 0 : Math.min(STEPS, last.steps + 1);
        beats.put(source.getUniqueId(), new Beat(cast.skill, steps, now() + RHYTHM));
        return cast.power() * rhythm(source);
    }
    int tint(Player source) { return WeaponVfx.tint(steps(source) / (double) STEPS); }
    /** A thrown weapon has come down: whoever stands there is cut, and it stays. */
    List<LivingEntity> settle(Cast cast, Arm arm, Location land, Vector way, double radius, double k) {
        Strikes strikes = new Strikes(true);
        show(cast, land, way, new Landing(1, strikes));
        List<LivingEntity> near = targeting.around(cast.source, land, radius, 2);
        for (int i = 0; i < near.size(); i++) cut(cast, strikes, near.get(i), i == 0 ? k : k * SECONDARY, v(way));
        plant(arm, land);
        return near;
    }
}
