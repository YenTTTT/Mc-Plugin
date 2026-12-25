package com.customrpg.talents.series.weapon;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.series.weapon.Arms.*;
import com.customrpg.talents.series.weapon.Arms.Pose;
import com.customrpg.talents.series.weapon.HostVfx.*;
import com.customrpg.talents.series.weapon.WeaponVfx.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.IntConsumer;

import static com.customrpg.talents.series.weapon.Arms.*;

/**
 * Every skill is a different weapon, and every weapon stays where it struck. Weapons in the ground fight on when an
 * ordinary hit wakes them, some skills move them about, and the recall brings them all home through whatever stands
 * in between. The question is always how many to plant, and on which side of the enemy.
 */
public final class WeaponSeries extends SeriesRuntime {
    private static final int CAP = 6, STAY = 240, HOP_GATE = 12, PARRY_GATE = 8, RHYTHM = 120, STEPS = 3, WARD = 120, GUARDS = 4, SLOWED = 30;
    /** Ticks between two weapons of the host. A blow is worth the time since the last one, up to the pace of the slowest weapon. */
    private static final int PACE = 8, SLOWEST = 28;
    /** What part of a blow lands at once; the rest is saved for the strike of all, and an early one gives only this much of it. */
    private static final double AT_ONCE = .6, EARLY = .66;
    /** How near a weapon must stand to be woken by a hit, what such blows are worth, and how far weapons may be left behind. */
    private static final double WAKE = 5, NIP = .07, COUNTER = .1, LEASH = 29;
    private static final Vector SOUTH = new Vector(0, 0, 1);

    private record Beat(String skill, int steps, long until) {}
    /** Recalled weapons that circle their owner. */
    private static final class Guard { final Cast cast; final List<Arm> arms; final long until; long next; Guard(Cast cast, List<Arm> arms, long until) { this.cast = cast; this.arms = arms; this.until = until; } }
    /** Everything one player has out. The items know what stands in the ground; this also knows what is in the air. */
    private static final class Armoury {
        final Player owner; final Anchor body; final Shelf shelf = new Shelf(); final List<Arm> arms = shelf.arms;
        Guard guard; int next; long nextHop;
        Armoury(Player owner, V at) { this.owner = owner; body = new Anchor(at); }
    }
    /** Weapons that are shown together. */
    private static final class Shelf { final List<Arm> arms = new ArrayList<>(); Arsenal stage; V pitched; int beat; long check; }
    /** The six weapons that strike along with their owner. It outlives its mode until all of them stand in the ground. */
    private static final class Host {
        final Cast cast; final Mode mode; final Armoury own; final Shelf shelf = new Shelf(); final Dial dial = new Dial(); final Halo halo;
        /** Saved for the strike of all, in seconds of damage. */
        double saved; long last, ready, cover;
        /** The key was pressed, or somebody swung during a strike of all: it happens as soon as the weapons are free. */
        boolean hurry, swung, together;
        Host(Cast cast, Mode mode, Armoury own, long now) { this.cast = cast; this.mode = mode; this.own = own; last = now; ready = now + Muster.GATHER; halo = new Halo(own.body, own.body, dial, VfxRuntime.MAX_DURATION); dial.next = -1; }
        List<Arm> arms(Kind kind) { return shelf.arms.stream().filter(arm -> arm.kind.family() == kind).toList(); }
        Motion place(Kind kind) { return dial.place(own.body, kind); }
        void close() { shelf.arms.clear(); halo.over = true; if (shelf.stage != null) shelf.stage.over = true; }
    }
    /** One recall. All weapons on their way home share it. */
    private static final class Homeward {
        final Cast cast; final Armoury own; final double k; final int total; final Strikes strikes = new Strikes(true); final List<Arm> home = new ArrayList<>(); int open;
        Homeward(Cast cast, Armoury own, double k, int total) { this.cast = cast; this.own = own; this.k = k; this.total = total; open = total; }
    }
    private final Placed<Arm> standing = placed();
    private final Map<UUID, Armoury> armouries = new HashMap<>();
    private final Map<UUID, Beat> beats = new HashMap<>();
    private final Map<UUID, Host> hosts = new HashMap<>();

    public WeaponSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.WEAPON);
        active("weapon_spear", this::spear).value("range", 5, 16);
        active("weapon_axe", this::axe).value("length", 3, 10);
        active("weapon_recall", this::recall).value("variety", 0, .15);
        active("weapon_twin", this::twin).value("duration", 1, 6).value("radius", 2, 4);
        active("weapon_bolts", this::bolts).value("range", 10, 30).value("slow", 0, .5);
        active("weapon_shield", this::wall).value("guard", 0, .15).value("hold", 1, 6).value("distance", 3, 10);
        active("weapon_hammer", this::hammer).value("range", 5, 14).value("radius", 1.5, 4).value("stun", .4, 1.5);
        ultimate("weapon_host", this::host).value("duration", 5, 12).value("range", 8, 24).value("guard", 0, .8).value("cover", 1, 6);
        passive("weapon_rack").value("more", 0, 2).value("linger", 0, 8);
        passive("weapon_rhythm").value("bonus", 0, .1);
        passive("weapon_guard").value("duration", 2, 10).value("block", 0, .4);
    }

    // ---- the armoury

    private Armoury armoury(Player owner) {
        Armoury own = armouries.computeIfAbsent(owner.getUniqueId(), id -> new Armoury(owner, v(owner.getLocation())));
        own.body.move(v(owner.getLocation())).turn(v(Targeting.flat(owner)));
        return own;
    }
    /** Brings a weapon on stage. There is room for 64 parts, so the ones already leaving, then the oldest, give way. */
    private Arm fetch(Cast cast, Kind kind, Motion motion) { return fetch(cast, kind, motion, Detail.WHOLE); }
    private Arm fetch(Cast cast, Kind kind, Motion motion, Detail detail) {
        Armoury own = armoury(cast.source);
        Arm arm = new Arm(kind, cast, own.next++ % 90, motion, now());
        arm.detail = detail;
        own.arms.add(arm);
        int parts = own.arms.stream().mapToInt(Arm::count).sum();
        while (parts > Arsenal.BUDGET) {
            Arm out = own.arms.stream().filter(other -> other.gone != Long.MAX_VALUE).findFirst().orElse(own.arms.getFirst());
            if (out.item != null) standing.remove(out.item);
            own.arms.remove(out); parts -= out.count();
        }
        if (own.shelf.stage == null || own.shelf.stage.over) raise(own, own.shelf);
        return arm;
    }
    /** Sets up the display of a shelf around the owner. */
    private void raise(Armoury own, Shelf shelf) {
        if (shelf.stage != null) shelf.stage.over = true;
        own.body.move(v(own.owner.getLocation()));
        shelf.stage = new Arsenal(own.body, shelf.arms); shelf.pitched = own.body.at(); shelf.beat = 0; shelf.check = now() + 10;
        stage(proc(own.owner, null), own, shelf.stage, VisualStage.ULTIMATE);
    }
    /** Sets it up again when it was taken away, or when its owner has walked far from where it was set up. */
    private void watch(Armoury own, Shelf shelf) {
        if (shelf.stage == null || shelf.stage.over) return;
        if (shelf.arms.isEmpty()) { shelf.stage.over = true; return; }
        if (now() < shelf.check) return;
        boolean stopped = shelf.stage.beat == shelf.beat;
        shelf.beat = shelf.stage.beat; shelf.check = now() + 10;
        if (stopped || own.body.at().sub(shelf.pitched).length() > 24) raise(own, shelf);
    }
    private void stage(Cast cast, Armoury own, Stage picture, int priority) { show(cast, place(own.owner, own.body.at()), SOUTH, picture, priority); }
    /** From now on the weapon stands in the world: it counts, wakes up, can be called, and serves its time. */
    private void plant(Arm arm, Location at) {
        Player owner = arm.cast.source;
        if (arm.gone != Long.MAX_VALUE || !armoury(owner).arms.contains(arm)) return;
        arm.item = standing.add(arm.cast, at, arm, CAP + (int) passive(owner, "weapon_rack", "more", 0), STAY + (int) (20 * passive(owner, "weapon_rack", "linger", 0)));
        arm.detail = Detail.STANDING; arm.until = Long.MAX_VALUE; arm.busy = Math.max(arm.busy, now() + 4);
    }
    private void leave(Arm arm) {
        if (arm.item != null) { standing.remove(arm.item); arm.item = null; }
        if (arm.gone != Long.MAX_VALUE) return;
        arm.play(fade(arm.pose(now())), now()); arm.gone = now() + FADE + 1;
    }
    /** A standing weapon leaps at an enemy and comes down on its far side. */
    private Motion jump(Cast cast, Arm arm, LivingEntity target, double k, Strikes strikes) {
        Player source = cast.source;
        Location feet = target.getLocation(), chest = Targeting.chest(target);
        Vector away = feet.toVector().subtract(source.getLocation().toVector()).setY(0), way = away.lengthSquared() < .01 ? Targeting.flat(source) : away.normalize();
        Location land = targeting.ground(feet.clone().add(way.clone().multiply(1.2 + target.getWidth() / 2)), 1, 3);
        if (land == null || targeting.protectedAt(land) || !targeting.clear(chest, land.clone().add(0, .6, 0))) land = arm.item.at.clone();
        V ahead = v(way);
        Motion leap = hop(arm.kind, arm.pose(now()), v(chest), rest(arm.kind, v(land), ahead, 1), ahead);
        arm.play(leap, now()); arm.busy = now() + HOP + 4; arm.detail = Detail.TRAVELLING;
        later(cast, HOP + 1, () -> { if (arm.item != null) arm.detail = Detail.STANDING; });
        arm.item.at.set(land.getX(), land.getY(), land.getZ());
        later(cast, CHOP + 1, () -> { if (targeting.enemy(source, target) && v(Targeting.chest(target)).sub(v(chest)).length() < 2.5) cut(cast, strikes, target, k, ahead); });
        return leap;
    }

    // ---- small helpers

    /** Runs when the picture of a skill reaches an age. A key press falls between two ticks, so its picture begins one tick later. */
    private void when(Cast cast, int age, Runnable action) { later(cast, age + 1, action); }
    private boolean cut(Cast cast, Strikes strikes, LivingEntity target, double k, V way) {
        strikes.add(v(Targeting.chest(target)), way);
        return hit(cast, target, k);
    }
    private static Vector vector(V at) { return new Vector(at.x(), at.y(), at.z()); }
    private static Location place(Player near, V at) { return new Location(near.getWorld(), at.x(), at.y(), at.z()); }
    private static Frame facing(Location feet, Vector way) { return Frame.facing(v(feet), v(way), 0); }
    /** The ground at a place in front of the caster, or as near to it as walls and edges allow. */
    private Location ahead(Player source, Frame frame, V wanted) {
        Location feet = source.getLocation();
        double free = targeting.reach(feet.clone().add(0, 1, 0), vector(frame.forward()), wanted.z() + .5) - .5;
        for (double d = Math.min(wanted.z(), free); d > .7; d -= .8) {
            Location ground = targeting.ground(place(source, frame.point(new V(wanted.x(), 0, d))), 1, 3);
            if (ground != null && !targeting.protectedAt(ground)) return ground;
        }
        return feet;
    }
    /** Follows the ground one block at a time until a wall, a hole or a town ends it. */
    private List<Location> track(Location from, Vector way, double length) {
        List<Location> path = new ArrayList<>();
        Location last = from;
        for (int i = 1; i <= length; i++) {
            Location next = targeting.ground(last.clone().add(way), 1, 2);
            if (next == null || targeting.protectedAt(next) || !targeting.clear(last.clone().add(0, 1.1, 0), next.clone().add(0, 1.1, 0))) break;
            path.add(last = next);
        }
        return path;
    }
    private int steps(Player source) { Beat beat = beats.get(source.getUniqueId()); return beat == null || beat.until <= now() ? 0 : beat.steps; }
    private double rhythm(Player source) { return 1 + steps(source) * passive(source, "weapon_rhythm", "bonus", 0); }
    /** The power of this cast. Another weapon than last time adds a step, the same one breaks the rhythm. */
    private double force(Cast cast) {
        Player source = cast.source;
        if (!knows(source, "weapon_rhythm")) return cast.power();
        Beat last = beats.get(source.getUniqueId());
        int steps = last == null || last.until <= now() || last.skill.equals(cast.skill) ? 0 : Math.min(STEPS, last.steps + 1);
        beats.put(source.getUniqueId(), new Beat(cast.skill, steps, now() + RHYTHM));
        return cast.power() * rhythm(source);
    }
    private int tint(Player source) { return WeaponVfx.tint(steps(source) / (double) STEPS); }

    // ---- skills that plant a weapon

    private boolean spear(Cast cast) {
        Player source = cast.source;
        Location eye = source.getEyeLocation();
        Vector aim = eye.getDirection();
        double force = force(cast), range = cast.value("range"), reach = targeting.reach(eye, aim, range);
        Location end = eye.clone().add(aim.clone().multiply(Math.max(.6, reach - .1))), ground = targeting.ground(end, 1, 6);
        // Stopped by a wall and not by the floor: there it sticks.
        boolean wall = reach < range - .05 && (ground == null || end.getY() - ground.getY() > 1);
        Location spot = wall ? end : ground, stand = spot == null || targeting.protectedAt(spot) ? null : spot;
        Frame frame = facing(source.getLocation(), Targeting.flat(source));
        V way = frame.local(frame.origin().add(v(aim))), point = frame.local(v(stand == null ? end : stand));
        Pose rest = wall || stand == null ? new Pose(point.sub(way.mul(1.85)), along(way), 1) : rest(Kind.SPEAR, point, way, 1);
        int flight = Spear.flight(rest.at().length());
        Motion motion = Spear.motion(way, rest, flight);
        Strikes strikes = new Strikes(true);
        Arm arm = fetch(cast, Kind.SPEAR, motion.in(frame));
        show(cast, new Spear(motion, flight, point, stand != null, strikes, tint(source)));
        when(cast, Spear.DRAW, () -> {
            List<LivingEntity> line = targeting.along(source, eye, aim, reach, .55);
            for (int i = 0; i < line.size(); i++) {
                LivingEntity target = line.get(i);
                double k = i == 0 ? force : force * SECONDARY;
                later(cast, 1 + (int) (target.getLocation().distance(eye) / Math.max(1, reach) * flight), () -> cut(cast, strikes, target, k, v(aim)));
            }
        });
        when(cast, Spear.DRAW + flight + 1, () -> { if (stand == null) leave(arm); else plant(arm, stand); });
        return true;
    }

    private boolean axe(Cast cast) {
        Player source = cast.source;
        Vector flat = Targeting.flat(source);
        Frame frame = facing(source.getLocation(), flat);
        Location bite = ahead(source, frame, Cleave.BITE);
        List<Location> crack = track(bite, flat, cast.value("length"));
        V local = frame.local(v(bite));
        double force = force(cast);
        Motion motion = Cleave.motion(local, rest(Kind.AXE, local, Cleave.way(local), 1));
        Strikes strikes = new Strikes(true);
        Arm arm = fetch(cast, Kind.AXE, motion.in(frame));
        arm.busy = now() + Cleave.FALL + 14;
        show(cast, new Cleave(motion, local, crack.stream().map(at -> frame.local(v(at))).toList(), strikes, tint(source)));
        Set<LivingEntity> seen = new HashSet<>();
        // The bite itself, then the crack one step further every tick.
        every(cast, Cleave.FALL + 2, 1, crack.size() + 1, i -> {
            for (LivingEntity target : targeting.around(source, i == 0 ? bite : crack.get(i - 1), i == 0 ? 1.9 : 1.3, 2.5)) {
                if (!seen.add(target)) continue;
                cut(cast, strikes, target, seen.size() == 1 ? force : force * SECONDARY, V.UP);
                shove(cast, target, source.getLocation(), .15, .55);
            }
        });
        when(cast, Cleave.FALL + 1, () -> plant(arm, bite));
        return true;
    }

    private boolean twin(Cast cast) {
        Player source = cast.source;
        Armoury own = armoury(source);
        int ticks = cast.ticks("duration");
        double force = force(cast), radius = cast.value("radius");
        Vector flat = Targeting.flat(source);
        double start = Math.atan2(flat.getX(), flat.getZ()) + Math.PI / 2;
        List<Motion> blades = List.of(Whirl.motion(own.body, start, radius), Whirl.motion(own.body, start + Math.PI, radius));
        List<Arm> pair = List.of(fetch(cast, Kind.SILVER, blades.getFirst()), fetch(cast, Kind.SHADOW, blades.getLast()));
        Strikes strikes = new Strikes(true);
        stage(cast, own, new Whirl(own.body, own.body, blades, ticks, strikes, tint(source)), VisualStage.SKILL);
        // Two blades pass every direction once in half a turn, and cut whoever stands there at that moment.
        double k = force / (Math.floor(ticks * Whirl.TURN / Math.PI) + 1);
        Map<UUID, Long> rested = new HashMap<>();
        every(cast, Whirl.OPEN, 1, ticks - Whirl.OPEN, i -> {
            double angle = start + Whirl.TURN * (i + Whirl.OPEN - 2);
            Location here = source.getLocation();
            List<LivingEntity> near = targeting.around(source, here, radius, 2.2);
            for (int n = 0; n < near.size(); n++) {
                LivingEntity target = near.get(n);
                Vector to = target.getLocation().toVector().subtract(here.toVector());
                double passed = ((angle - Math.atan2(to.getX(), to.getZ())) % Math.PI + Math.PI) % Math.PI;
                if (passed > Whirl.TURN || rested.getOrDefault(target.getUniqueId(), 0L) > now()) continue;
                rested.put(target.getUniqueId(), now() + 5);
                cut(cast, strikes, target, n == 0 ? k : k * SECONDARY, VfxMath.polar(1, Math.atan2(to.getX(), to.getZ()) + Math.PI / 2, .1));
            }
        });
        when(cast, ticks, () -> {
            for (int i = 0; i < 2; i++) {
                Arm arm = pair.get(i);
                Vector way = Targeting.flat(source).rotateAroundY(Math.toRadians(i == 0 ? 50 : -50));
                Location land = ahead(source, facing(source.getLocation(), way), new V(0, 0, 4.6));
                arm.play(toss(arm.kind, arm.pose(now()), rest(arm.kind, v(land), v(way), 1), 8, 1.1, V.UP, 1), now());
                later(cast, 9, () -> settle(cast, arm, land, way, 1.5, k));
            }
        });
        return true;
    }
    /** A thrown weapon has come down: whoever stands there is cut, and it stays. */
    private List<LivingEntity> settle(Cast cast, Arm arm, Location land, Vector way, double radius, double k) {
        Strikes strikes = new Strikes(true);
        show(cast, land, way, new Landing(1, strikes));
        List<LivingEntity> near = targeting.around(cast.source, land, radius, 2);
        for (int i = 0; i < near.size(); i++) cut(cast, strikes, near.get(i), i == 0 ? k : k * SECONDARY, v(way));
        plant(arm, land);
        return near;
    }

    private boolean bolts(Cast cast) {
        Player source = cast.source;
        Armoury own = armoury(source);
        double force = force(cast), range = cast.value("range"), slow = cast.value("slow"), k = force / (Volley.SHOTS + 1);
        Anchor sight = new Anchor(v(source.getEyeLocation())).turn(v(source.getEyeLocation().getDirection()));
        List<Bolt> bolts = new ArrayList<>();
        Strikes strikes = new Strikes(true);
        Arm arm = fetch(cast, Kind.CROSSBOW, Volley.hover(own.body, sight, 0));
        stage(cast, own, new Volley(own.body, own.body, sight, bolts, strikes), VisualStage.SKILL);
        every(cast, 1, 1, Volley.THROW, i -> sight.turn(v(source.getEyeLocation().getDirection())));
        every(cast, Volley.FIRST + 1, Volley.GAP, Volley.SHOTS, i -> {
            Location eye = source.getEyeLocation(), muzzle = place(source, Volley.muzzle(own.body, sight, i % 3));
            if (!targeting.clear(eye, muzzle)) muzzle = eye;
            LivingEntity aimed = targeting.aim(source, range);
            Location goal = aimed != null ? Targeting.chest(aimed) : eye.clone().add(eye.getDirection().multiply(targeting.reach(eye, eye.getDirection(), range)));
            Vector way = goal.toVector().subtract(muzzle.toVector());
            if (way.lengthSquared() < .25) way = eye.getDirection();
            Shot shot = shoot(cast, muzzle, way.normalize().multiply(2.4)).thickness(.3).life((int) (range / 2.4) + 2);
            Bolt bolt = new Bolt(shot.anchor);
            bolts.add(bolt);
            launch(shot.onHit((flying, met) -> {
                cut(cast, strikes, met, k, v(flying.velocity()));
                controls.slow(source, met, slow, SLOWED);
                return true;
            }).onWall(at -> bolt.stuck = true));
        });
        when(cast, Volley.THROW, () -> {
            Location aimed = targeting.aimGround(source, range), land = aimed != null ? aimed : ahead(source, facing(source.getLocation(), Targeting.flat(source)), new V(0, 0, 4));
            Vector way = land.toVector().subtract(source.getLocation().toVector()).setY(0), flat = way.lengthSquared() < .01 ? Targeting.flat(source) : way.normalize();
            int ticks = 2 * Math.max(3, (int) Math.round(land.distance(source.getLocation()) / 3.4));
            arm.play(toss(arm.kind, arm.pose(now()), rest(arm.kind, v(land), v(flat), 1), ticks, 1.4, V.UP.cross(v(flat)), 1), now());
            later(cast, ticks + 1, () -> settle(cast, arm, land, flat, 1.5, k).forEach(target -> controls.slow(source, target, slow, SLOWED)));
        });
        return true;
    }

    private boolean hammer(Cast cast) {
        Player source = cast.source;
        Location at = targeting.aimGround(source, cast.value("range")), feet = source.getLocation();
        if (at == null) return noGround(source);
        Vector line = at.toVector().subtract(feet.toVector()).setY(0);
        double distance = line.length(), radius = cast.value("radius");
        Vector way = distance < .3 ? Targeting.flat(source) : line.normalize();
        // The caster comes down one step short of the blow.
        Location stand = targeting.landing(source, at.clone().subtract(way.clone().multiply(Math.min(1.7, distance))));
        if (stand == null) return noGround(source);
        double force = force(cast);
        Frame frame = facing(feet, way);
        V landing = frame.local(v(stand)), target = frame.local(v(at));
        Motion motion = Smash.motion(landing, target, rest(Kind.HAMMER, target, V.FORWARD, 1));
        Strikes strikes = new Strikes(true);
        List<V> called = new ArrayList<>();
        Arm arm = fetch(cast, Kind.HAMMER, motion.in(frame));
        arm.busy = now() + Smash.LEAP + 16;
        show(cast, feet, way, new Smash(motion, target, radius, called, strikes, tint(source)));
        every(cast, 1, 1, Smash.LEAP + 1, i -> {
            source.setFallDistance(0);
            if (i == Smash.LEAP) { source.setVelocity(new Vector(0, 0, 0)); return; }
            // Along the arc the hammer draws, with a gentle pull back onto it.
            V now = frame.point(Smash.leap(landing, i / (double) Smash.LEAP)), next = frame.point(Smash.leap(landing, (i + 1.0) / Smash.LEAP));
            Vector step = vector(next.sub(now).add(now.sub(v(source.getLocation())).mul(.25)));
            source.setVelocity(step.length() > 2.4 ? step.normalize().multiply(2.4) : step);
        });
        when(cast, Smash.LEAP + 1, () -> {
            List<LivingEntity> near = targeting.around(source, at, radius, 3);
            for (int i = 0; i < near.size(); i++) {
                cut(cast, strikes, near.get(i), i == 0 ? force : force * SECONDARY, V.UP);
                controls.stun(source, near.get(i), cast.ticks("stun"));
            }
            // The blow shakes every weapon that stands around awake.
            List<LivingEntity> prey = targeting.around(source, at, 8, 4);
            int n = 0;
            if (!prey.isEmpty()) for (Placed.Item<Arm> item : standing.near(source, at, 8)) {
                if (item.data.busy > now()) continue;
                called.add(frame.local(v(item.at)));
                jump(cast, item.data, prey.get(n++ % prey.size()), NIP, strikes);
            }
            plant(arm, at);
        });
        return true;
    }

    private boolean wall(Cast cast) {
        Player source = cast.source;
        Frame frame = facing(source.getLocation(), Targeting.flat(source));
        Location at = ahead(source, frame, new V(0, 0, Bulwark.AHEAD));
        V place = frame.local(v(at));
        double force = force(cast);
        int hold = cast.ticks("hold");
        Arm arm = fetch(cast, Kind.SHIELD, Bulwark.motion(rest(Kind.SHIELD, place, V.FORWARD, Bulwark.SIZE)).in(frame));
        List<Player> kept = targeting.allies(source, source.getLocation(), 3.5);
        Anchor signal = new Anchor(v(at));
        show(cast, new Bulwark(signal, place, kept.stream().map(friend -> frame.local(v(friend.getLocation()))).toList(), Bulwark.DROP + hold));
        when(cast, Bulwark.DROP + 1, () -> kept.forEach(friend -> shield(cast, friend, cast.value("guard"), WARD)));
        boolean[] kicked = {false};
        Runnable kick = () -> { if (!kicked[0]) { kicked[0] = true; signal.end(); bash(cast, arm, at, force); } };
        when(cast, Bulwark.DROP + 2, () -> again(cast, hold - 2, () -> later(cast, 1, kick)));
        when(cast, Bulwark.DROP + hold, kick);
        return true;
    }
    /** The shield runs along the ground, throws enemies ahead of it and takes the weapons on its way along. */
    private void bash(Cast cast, Arm arm, Location from, double force) {
        Player source = cast.source;
        Vector way = Targeting.flat(source);
        List<Location> path = new ArrayList<>(List.of(from));
        path.addAll(track(from, way, cast.value("distance")));
        Location end = path.getLast();
        Frame frame = facing(from, way);
        List<V> steps = path.stream().map(at -> frame.local(v(at))).toList();
        Motion motion = Bash.motion(arm.pose(now()).local(frame), steps, rest(Kind.SHIELD, steps.getLast(), V.FORWARD, .9));
        Strikes strikes = new Strikes(true);
        arm.play(motion.in(frame), now());
        show(cast, from, way, new Bash(motion, steps, strikes, tint(source)));
        Set<LivingEntity> seen = new HashSet<>();
        Set<Arm> carried = new HashSet<>();
        every(cast, Bash.TILT + 1, 1, path.size(), i -> {
            for (LivingEntity target : targeting.around(source, path.get(i), 1.4, 2)) {
                if (!seen.add(target)) continue;
                cut(cast, strikes, target, seen.size() == 1 ? force : force * SECONDARY, v(way));
                controls.push(target, way.clone().multiply(1.1).setY(.34));
            }
            for (Placed.Item<Arm> item : standing.near(source, path.get(i), 1.6)) {
                if (item.data.busy > now() || !carried.add(item.data)) continue;
                Vector side = way.clone().rotateAroundY(carried.size() % 2 == 0 ? 1.4 : -1.4).multiply(.6 + .5 * carried.size());
                Location spot = targeting.ground(end.clone().add(side), 1, 2), land = spot == null || targeting.protectedAt(spot) || !targeting.clear(end.clone().add(0, 1, 0), spot.clone().add(0, 1, 0)) ? end : spot;
                Arm swept = item.data;
                swept.play(toss(swept.kind, swept.pose(now()), rest(swept.kind, v(land), v(way), 1), 12, 1.6, V.UP.cross(v(way)), 1), now());
                swept.busy = now() + 16;
                item.at.set(land.getX(), land.getY(), land.getZ());
            }
        });
        later(cast, Bash.TILT + path.size() + 1, () -> plant(arm, end));
    }

    // ---- the host

    /** Six weapons rise behind their owner. From now on every swing sends one of them out, the seventh sends all. */
    private boolean host(Cast cast) {
        Player source = cast.source;
        // It counts as a weapon of its own, but the limit of an ultimate has no room for more.
        force(cast);
        Mode mode = enter(cast, Muster.RISE + cast.ticks("duration"));
        Host old = hosts.remove(source.getUniqueId());
        if (old != null) old.close();
        Armoury own = armoury(source);
        Host host = new Host(cast, mode, own, now());
        hosts.put(source.getUniqueId(), host);
        // What stands in the ground comes along: one of every kind takes its place on the wheel, the others melt into it.
        Map<Kind, Pose> planted = new EnumMap<>(Kind.class);
        for (Placed.Item<Arm> item : standing.of(source)) {
            Arm arm = item.data; Pose pose = arm.pose(now());
            standing.remove(item); arm.item = null;
            if (planted.putIfAbsent(arm.kind, pose) == null) { own.arms.remove(arm); continue; }
            Motion home = host.place(arm.kind);
            arm.play(HostVfx.join(arm.kind, pose, t -> { Pose p = home.at(t); return new Pose(p.at(), p.turn(), p.size() * .3); }), now());
            arm.busy = arm.gone = now() + Muster.GATHER + 11;
        }
        for (Kind kind : Kind.values()) {
            Motion home = host.place(kind); Pose pose = planted.get(kind); int slot = HostVfx.ORDER.indexOf(kind.family());
            Arm arm = new Arm(kind, cast, kind.ordinal(), pose == null ? HostVfx.rise(own.body, slot, home) : HostVfx.join(kind, pose, home), now());
            arm.detail = Detail.TRAVELLING; arm.busy = now() + Muster.RISE + 4;
            host.shelf.arms.add(arm);
        }
        raise(own, host.shelf);
        stage(cast, own, host.halo, VisualStage.ULTIMATE);
        stage(cast, own, new Muster(own.body, own.body.at(), places(source, source.getLocation(), Muster.WIDE, true).stream().map(SeriesRuntime::v).toList(), false), VisualStage.ULTIMATE);
        later(cast, Muster.GATHER, () -> host.dial.next = 0);
        offer(host);
        mode.onEnd(how -> dismiss(host, how));
        return true;
    }
    /** Six places on the ground around a middle. Where there is no room it is the middle itself. */
    private List<Location> places(Player source, Location feet, double wide, boolean round) {
        Frame frame = facing(feet, Targeting.flat(source));
        List<Location> places = new ArrayList<>();
        for (int i = 0; i < HostVfx.SLOTS; i++) {
            Location spot = targeting.ground(place(source, frame.point(VfxMath.polar(wide, Muster.angle(i, round), 0))), 1, 3);
            places.add(spot == null || targeting.protectedAt(spot) || !targeting.clear(feet.clone().add(0, 1, 0), spot.clone().add(0, 1, 0)) ? feet : spot);
        }
        return places;
    }
    /** The key stays taken until the end; pressed too early it does nothing. */
    private void offer(Host host) { again(host.cast, host.mode.left(), () -> { hurry(host); if (!host.mode.over()) offer(host); }); }
    private void hurry(Host host) { host.hurry = host.dial.struck >= 2; }
    /** What had to wait for the weapons to be free. */
    private void resume(Host host) {
        if (host.mode.over() || now() < host.ready) return;
        host.together = false;
        if (host.swung && !host.hurry) { host.swung = false; answer(host.cast.source); }
        if (!host.hurry) return;
        host.hurry = false;
        LivingEntity prey = prey(host.cast);
        if (prey != null) union(host, prey, host.saved * (host.dial.struck == HostVfx.SLOTS ? 1 : EARLY), host.dial.struck);
    }
    /** Under the crosshair, or else the nearest one. */
    private LivingEntity prey(Cast cast) {
        double range = cast.value("range");
        LivingEntity aimed = targeting.aim(cast.source, range);
        return aimed != null ? aimed : targeting.around(cast.source, cast.source.getLocation(), range, 8).stream().findFirst().orElse(null);
    }
    /** A swing, or a real shot. A swing and its hit are one blow, because only the swing is asked. */
    private void answer(Player source) {
        Host host = hosts.get(source.getUniqueId());
        if (host == null || host.mode.over()) return;
        if (now() < host.ready) { host.swung = host.together; return; }
        LivingEntity prey = prey(host.cast);
        int slot = host.dial.struck;
        if (prey == null) { if (slot < HostVfx.SLOTS) sortie(host, HostVfx.ORDER.get(slot), null, 0); return; }
        // Slow weapons save up more between two blows, so every weapon earns the same, and so does a mad clicker.
        double worth = host.cast.power() * Math.clamp(now() - host.last, PACE, SLOWEST) / host.cast.ticks("duration");
        host.last = now();
        if (slot == HostVfx.SLOTS) { union(host, prey, host.saved + worth, HostVfx.SLOTS); return; }
        host.saved += worth * (1 - AT_ONCE);
        sortie(host, HostVfx.ORDER.get(slot), prey, worth * AT_ONCE);
        host.dial.struck++; host.dial.next = slot + 1 < HostVfx.SLOTS ? slot + 1 : -1;
    }
    private Anchor chest(Cast cast, LivingEntity target) { return follow(cast, target, target.getHeight() * .55).move(v(Targeting.chest(target))); }
    private static Vector toward(Player source, V at) {
        Vector way = vector(at).subtract(source.getLocation().toVector()).setY(0);
        return way.lengthSquared() < .04 ? Targeting.flat(source) : way.normalize();
    }
    /** One weapon leaves the wheel, strikes in its own way and comes back. Without an enemy it cuts the air and keeps its turn. */
    private void sortie(Host host, Kind kind, LivingEntity prey, double k) {
        Cast cast = host.cast; Player source = cast.source;
        Location eye = source.getEyeLocation();
        host.ready = now() + PACE;
        V shoulder = HostVfx.shoulder(host.own.body);
        Anchor mark = prey != null ? chest(cast, prey) : new Anchor(v(eye.clone().add(eye.getDirection().multiply(Math.max(1, targeting.reach(eye, eye.getDirection(), 4) - .4)))));
        Vector flat = toward(source, mark.at()); V way = v(flat);
        List<Motion> motions = new ArrayList<>();
        for (Arm arm : host.arms(kind)) {
            Motion motion = HostVfx.sortie(arm.kind, arm.pose(now()), shoulder, mark, way, host.own.body, host.place(arm.kind));
            motions.add(motion); arm.play(motion, now()); arm.detail = Detail.TRAVELLING; arm.busy = now() + HostVfx.turns(arm.kind) + HostVfx.HOME;
        }
        Strikes strikes = new Strikes(true);
        List<Anchor> marks = new ArrayList<>(List.of(mark));
        double length = 6;
        int hit = HostVfx.hits(kind) + 1;
        if (prey != null) switch (kind) {
            case SPEAR -> {
                Vector line = vector(mark.at()).subtract(eye.toVector());
                double reach = length = targeting.reach(eye, line, cast.value("range"));
                when(cast, hit, () -> {
                    cut(cast, strikes, prey, k, v(line));
                    for (LivingEntity target : targeting.along(source, eye, line, reach, .6)) if (target != prey) cut(cast, strikes, target, k, v(line));
                });
            }
            case AXE -> when(cast, hit, () -> { cut(cast, strikes, prey, k, V.UP.mul(-1).add(way)); others(source, prey, 1.8).forEach(target -> cut(cast, strikes, target, k * SECONDARY, way)); });
            case SILVER -> {
                V left = V.UP.cross(way);
                for (int i = 0; i < 2; i++) {
                    V cut = left.mul(i == 0 ? -1 : 1).sub(V.UP.mul(.5));
                    when(cast, hit + i * 2, () -> { cut(cast, strikes, prey, k / 2, cut); others(source, prey, 1.8).forEach(target -> cut(cast, strikes, target, k / 2 * SECONDARY, cut)); });
                }
            }
            case CROSSBOW -> {
                // A bolt for each of three enemies, or all of them for one.
                List<LivingEntity> targets = new ArrayList<>(List.of(prey));
                others(source, prey, 6).stream().filter(target -> targeting.clear(eye, Targeting.chest(target))).limit(2).forEach(target -> { targets.add(target); marks.add(chest(cast, target)); });
                for (int i = 0; i < 3; i++) {
                    LivingEntity target = targets.get(i % targets.size()); double part = target == prey ? k / 3 : k * SECONDARY;
                    when(cast, hit + i * HostVfx.REPEAT, () -> { cut(cast, strikes, target, part, way); controls.slow(source, target, .2, SLOWED); });
                }
            }
            case HAMMER -> when(cast, hit, () -> {
                List<LivingEntity> near = others(source, prey, 2.6);
                cut(cast, strikes, prey, k, V.UP); controls.push(prey, new Vector(0, .3, 0));
                for (LivingEntity target : near) { cut(cast, strikes, target, k * SECONDARY, V.UP); controls.push(target, new Vector(0, .3, 0)); }
            });
            case SHIELD -> when(cast, hit, () -> {
                List<LivingEntity> near = others(source, prey, 1.5);
                cut(cast, strikes, prey, k, way); controls.push(prey, flat.clone().multiply(.6).setY(.2));
                for (LivingEntity target : near) { cut(cast, strikes, target, k * SECONDARY, way); controls.push(target, flat.clone().multiply(.6).setY(.2)); }
                host.cover = now() + cast.ticks("cover");
            });
            default -> {}
        }
        stage(cast, host.own, new Sortie(host.own.body, kind, motions, shoulder, marks, way, prey == null ? 1.2 : prey.getHeight() * .55, length, strikes, tint(source), host.dial.struck), VisualStage.SKILL);
    }
    private List<LivingEntity> others(Player source, LivingEntity prey, double radius) { return targeting.around(source, prey.getLocation(), radius, 2.5).stream().filter(target -> target != prey).toList(); }
    /** The first weapons of the wheel, or all of them, strike in the same moment. */
    private void union(Host host, LivingEntity prey, double k, int count) {
        Cast cast = host.cast; Player source = cast.source;
        Anchor mark = chest(cast, prey); V way = v(toward(source, mark.at()));
        host.saved = 0; host.cover = 0; host.ready = now() + HostVfx.UNION + 4; host.together = true; host.swung = host.hurry = false;
        host.dial.rewind(); host.dial.next = -1;
        for (int i = 0; i < count; i++) for (Arm arm : host.arms(HostVfx.ORDER.get(i))) {
            arm.play(HostVfx.union(arm.kind, arm.pose(now()), mark, way, host.own.body, host.place(arm.kind)), now());
            arm.detail = Detail.TRAVELLING; arm.busy = now() + HostVfx.BREAK + HostVfx.HOME;
        }
        stage(cast, host.own, new Union(host.own.body, mark, way, prey.getHeight() * .55, count == HostVfx.SLOTS), VisualStage.ULTIMATE);
        when(cast, HostVfx.UNION + 1, () -> {
            // Too late for this one: the next strike of all gets it back.
            if (prey.isDead() || !prey.isValid()) host.saved += k; else hit(cast, prey, k);
            if (!host.mode.over()) host.dial.next = host.dial.struck;
        });
    }
    /** All strike together for what is still saved, then all six stand behind the last enemy, or around their owner when there is none. */
    private void dismiss(Host host, Mode.End how) {
        close(host.cast);
        if (how == Mode.End.BROKEN) { host.close(); hosts.remove(host.cast.source.getUniqueId(), host); return; }
        LivingEntity prey = host.dial.struck == 0 ? null : prey(host.cast);
        host.dial.next = -1;
        // A strike of all that began just now is allowed to end.
        int wait = (int) Math.max(1, host.ready - now());
        if (prey != null) later(host.cast, wait, () -> union(host, prey, host.saved, HostVfx.SLOTS));
        later(host.cast, wait + (prey == null ? 0 : HostVfx.BREAK + 1), () -> plantAll(host, prey));
    }
    private void plantAll(Host host, LivingEntity last) {
        Cast cast = host.cast; Player source = cast.source;
        // What has stood longest makes room.
        List<Placed.Item<Arm>> old = standing.of(source);
        int room = CAP + (int) passive(source, "weapon_rack", "more", 0) - HostVfx.SLOTS;
        for (int i = 0; i < old.size() - room; i++) leave(old.get(i).data);
        LivingEntity prey = last != null && !last.isDead() && last.isValid() ? last : prey(cast);
        Location ground = prey == null ? null : targeting.ground(prey.getLocation(), 1, 4), middle = ground == null || targeting.protectedAt(ground) ? source.getLocation() : ground;
        List<Location> places = places(source, middle, Muster.PLANT, middle != ground);
        for (int i = 0; i < HostVfx.SLOTS; i++) {
            Kind kind = HostVfx.ORDER.get(i); Location land = places.get(i);
            Pose from = host.arms(kind).getFirst().pose(now()); V off = v(land).sub(v(middle)), out = off.length() < .2 ? v(Targeting.flat(source)) : new V(off.x(), 0, off.z()).unit();
            Arm arm = fetch(cast, kind, toss(kind, from, rest(kind, v(land), out, kind == Kind.SHIELD ? .9 : 1), Muster.FALL + i, 2.2, V.UP.cross(out), 1), Detail.TRAVELLING);
            arm.busy = now() + Muster.FALL + i + 6;
            when(cast, Muster.FALL + i, () -> plant(arm, land));
        }
        stage(cast, host.own, new Muster(host.own.body, v(middle), places.stream().map(SeriesRuntime::v).toList(), true), VisualStage.ULTIMATE);
        host.close(); hosts.remove(source.getUniqueId(), host);
    }

    // ---- the way home

    private boolean recall(Cast cast) {
        Player source = cast.source;
        List<Placed.Item<Arm>> called = new ArrayList<>(standing.of(source));
        if (called.isEmpty()) return refuse(source, "場上沒有插著的武器。");
        Armoury own = armoury(source);
        called.sort(Comparator.<Placed.Item<Arm>>comparingDouble(item -> item.at.distanceSquared(source.getLocation())).reversed());
        long kinds = called.stream().map(item -> item.data.kind.family()).distinct().count();
        double k = cast.power() * rhythm(source) * (1 + cast.value("variety") * (kinds - 1)) / CAP;
        Homeward all = new Homeward(cast, own, k, called.size());
        List<Flight> flights = new ArrayList<>();
        for (int i = 0; i < called.size(); i++) {
            Placed.Item<Arm> item = called.get(i);
            Arm arm = item.data;
            int index = i, start = Return.RATTLE + i * Return.GAP;
            Flight flight = new Flight(start, v(item.at));
            flights.add(flight);
            standing.remove(item); arm.item = null; arm.until = now() + start + 100;
            arm.play(rattle(arm.kind, arm.pose(now()), start), now());
            when(cast, start, () -> {
                Pose torn = arm.pose(now());
                arm.detail = Detail.TRAVELLING;
                V toward = Return.hand(own.body, index).sub(torn.at()).unit();
                flight.path.move(torn.at()).turn(toward);
                arm.play(fly(arm.kind, flight.path, index % 2 == 0 ? 1 : -1).from(torn, 3), now());
                leg(all, arm, flight, index, place(source, torn.at()), vector(toward.add(new V(0, .2, 0)).unit().mul(.75)), new HashSet<>(), 0, now() + 40);
            });
        }
        stage(cast, own, new Return(own.body, own.body, flights, all.strikes, tint(source)), VisualStage.SKILL);
        return true;
    }
    /** One leg of the way home. It bends to enemies close to the way until it has met them; a wall is climbed, four steps at most. */
    private void leg(Homeward all, Arm arm, Flight flight, int index, Location from, Vector speed, Set<UUID> met, int climbs, long hunting) {
        Player source = all.cast.source;
        Shot shot = shoot(all.cast, from, speed).thickness(.7).life(80);
        boolean[] over = {false};
        // At the border of a safe zone a shot ends without a word.
        every(all.cast, 1, 1, 82, i -> { if (shot.finished() && !over[0]) { over[0] = true; lose(all, arm, flight); } });
        shot.onStep(flying -> {
            Vector at = flying.at().toVector(), home = vector(Return.hand(all.own.body, index)).subtract(at), wish = home;
            flight.path.move(v(at)).turn(v(flying.velocity()));
            if (home.length() < 1.7) { over[0] = true; flying.finish(); arrive(all, arm, flight); return; }
            boolean blade = arm.kind.blade();
            if (now() < hunting) for (LivingEntity near : targeting.around(source, flying.at(), blade ? 6 : 3, 4)) {
                Vector to = Targeting.chest(near).toVector().subtract(at);
                if (met.contains(near.getUniqueId()) || !blade && to.dot(home) <= 0) continue;
                wish = to; break;
            }
            Vector heading = flying.velocity(), goal = wish.clone().normalize();
            // A weapon that has to turn sharply slows down, or it would circle around its goal.
            double pace = Math.clamp(heading.length() + (heading.clone().normalize().dot(goal) > .6 ? .15 : -.25), .7, 1.7);
            flying.velocity(heading.normalize().multiply(.55).add(goal.multiply(.45)).normalize().multiply(pace));
        }).onHit((flying, target) -> {
            if (met.add(target.getUniqueId())) pierce(all, arm, target, v(flying.velocity()), met.size() == 1);
            return false;
        }).onWall(at -> {
            over[0] = true;
            Vector heading = shot.velocity().normalize();
            Location back = at.clone().subtract(heading.clone().multiply(.5));
            if (climbs >= 4 || targeting.reach(back, new Vector(0, 1, 0), 1.5) < 1.45) { lose(all, arm, flight); return; }
            heading.setY(0);
            leg(all, arm, flight, index, back.add(0, 1.4, 0), (heading.lengthSquared() < .01 ? Targeting.flat(source) : heading.normalize()).multiply(.8), met, climbs + 1, hunting);
        }).onEnd(at -> { over[0] = true; lose(all, arm, flight); });
        if (!launch(shot)) { over[0] = true; lose(all, arm, flight); }
    }
    /** Every kind of weapon treats those it passes in its own way. */
    private void pierce(Homeward all, Arm arm, LivingEntity target, V way, boolean first) {
        Player source = all.cast.source;
        cut(all.cast, all.strikes, target, first || arm.kind == Kind.SPEAR ? all.k : all.k * SECONDARY, way);
        switch (arm.kind) {
            case AXE -> controls.push(target, new Vector(0, .55, 0));
            case HAMMER -> { if (target.getLocation().distance(source.getLocation()) > 2.5) shove(all.cast, target, source.getLocation(), -.75, .22); }
            case CROSSBOW -> controls.slow(source, target, arm.cast.skill.equals("weapon_bolts") ? arm.cast.value("slow") : .2, SLOWED);
            default -> {}
        }
    }
    private void arrive(Homeward all, Arm arm, Flight flight) {
        flight.home = true; arm.until = now() + 60;
        arm.play(fan(all.own.body, all.home.size(), all.total).from(arm.pose(now()), 5), now());
        all.home.add(arm);
        if (arm.kind == Kind.SHIELD) shield(all.cast, all.cast.source, .05, WARD / 2);
        gather(all);
    }
    private void lose(Homeward all, Arm arm, Flight flight) { flight.lost = true; leave(arm); gather(all); }
    /** When the last one is home they go back to where they came from, or stand guard. */
    private void gather(Homeward all) {
        if (--all.open > 0) return;
        Player source = all.cast.source;
        later(all.cast, 14, () -> {
            if (all.own.guard != null) { all.own.guard.arms.forEach(this::leave); all.own.guard = null; }
            // Those that came first may have been sent away while the last was still under way.
            all.home.removeIf(arm -> arm.gone != Long.MAX_VALUE || !all.own.arms.contains(arm));
            int count = knows(source, "weapon_guard") ? Math.min(GUARDS, all.home.size()) : 0;
            for (Arm arm : all.home.subList(count, all.home.size())) leave(arm);
            if (count == 0) return;
            Cast cast = proc(source, "weapon_guard");
            int ticks = cast.ticks("duration");
            for (int i = 0; i < count; i++) {
                Arm arm = all.home.get(i);
                arm.play(orbit(all.own.body, i, count, 0).from(arm.pose(now()), 8), now()); arm.until = now() + ticks + 20;
            }
            all.own.guard = new Guard(cast, new ArrayList<>(all.home.subList(0, count)), now() + ticks);
        });
    }

    // ---- what happens by itself

    @Override public void swung(Player source) { answer(source); }
    @Override public void shot(Player source, Projectile projectile) { answer(source); }
    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (!invested(source)) return;
        Armoury own = armouries.get(source.getUniqueId());
        if (own == null || own.nextHop > now()) return;
        // The one that has rested longest answers, so they take turns.
        Arm woken = standing.near(source, target.getLocation(), WAKE).stream().map(item -> item.data).filter(arm -> arm.busy <= now()).min(Comparator.comparingLong(arm -> arm.busy)).orElse(null);
        if (woken == null) return;
        own.nextHop = now() + HOP_GATE;
        Cast cast = proc(source, null);
        // Hits are reported before this branch has its turn in the tick; from there on both clocks agree.
        later(cast, 1, () -> {
            if (woken.item == null || woken.item.gone()) return;
            Strikes strikes = new Strikes(true);
            V from = v(woken.item.at);
            Motion leap = jump(cast, woken, target, NIP, strikes);
            stage(cast, own, new Chop(own.body, woken.kind, leap, from, v(woken.item.at), strikes, tint(source)), VisualStage.STATUS);
        });
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        Armoury own = armouries.get(victim.getUniqueId());
        Host host = hosts.get(victim.getUniqueId());
        if (host != null && host.cover > now() && attacker != null) { cover(event, host, attacker); return; }
        Guard guard = own == null ? null : own.guard;
        if (guard == null || attacker == null || guard.arms.isEmpty() || guard.until <= now() || guard.next > now()) return;
        guard.next = now() + PARRY_GATE;
        TalentMitigation.reduce(event, guard.cast.value("block"));
        V foe = v(Targeting.chest(attacker)), chest = v(victim.getLocation()).add(new V(0, 1.05, 0)), way = foe.sub(chest);
        Arm arm = guard.arms.stream().min(Comparator.comparingDouble(a -> a.pose(now()).at().sub(foe).length())).orElseThrow();
        guard.arms.remove(arm);
        V meet = chest.add(new V(way.x(), 0, way.z()).unit().mul(1.1));
        boolean near = way.length() < 5;
        // Shots from afar are turned away, but nobody is there to be stabbed.
        Motion motion = Parry.motion(arm.pose(now()), meet, near ? foe : meet.add(way.unit().mul(1.2)), .62);
        Strikes strikes = new Strikes(true);
        arm.play(motion, now()); arm.gone = now() + Parry.HIT + FADE + 2;
        stage(guard.cast, own, new Parry(own.body, arm.kind, motion, meet, strikes, tint(victim)), VisualStage.SKILL);
        if (near) when(guard.cast, Parry.HIT + 1, () -> cut(guard.cast, strikes, attacker, COUNTER, way));
    }
    /** The shield of the host catches half of one blow. */
    private void cover(EntityDamageEvent event, Host host, LivingEntity attacker) {
        host.cover = 0;
        TalentMitigation.reduce(event, host.cast.value("guard"));
        Arm shield = host.arms(Kind.SHIELD).getFirst();
        V foe = v(Targeting.chest(attacker)), meet = v(host.cast.source.getLocation()).add(new V(0, .85, 0)).add(v(toward(host.cast.source, foe)).mul(1.1));
        shield.play(HostVfx.parry(shield.pose(now()), meet, foe, host.place(Kind.SHIELD)), now());
        shield.detail = Detail.TRAVELLING; shield.busy = now() + 7 + HostVfx.HOME;
        stage(host.cast, host.own, new Caught(host.own.body, meet), VisualStage.SKILL);
    }
    private static String name(Kind kind) { return switch (kind) { case SPEAR -> "長槍"; case AXE -> "巨斧"; case SILVER, SHADOW -> "雙刃"; case CROSSBOW -> "連弩"; case HAMMER -> "戰錘"; case SHIELD -> "塔盾"; }; }
    @Override public String gauge(Player player) {
        int count = standing.of(player).size(), steps = steps(player);
        Host host = hosts.get(player.getUniqueId());
        // Which weapon comes next, how far the round is, and whether the shield still covers its owner.
        if (host != null && !host.mode.over()) {
            int struck = host.dial.struck;
            return host.mode.bar("§6隨行") + (struck == HostVfx.SLOTS ? " §e§l下一擊：合擊" : " §f下一把：" + name(HostVfx.ORDER.get(struck)) + " §7" + struck + "/" + HostVfx.SLOTS) + (host.cover > now() ? " §b盾" : "") + (count == 0 ? "" : " §f兵器 " + count);
        }
        return count == 0 && steps == 0 ? null : "§f兵器 " + count + (steps == 0 ? "" : " §6節奏 " + steps);
    }
    @Override protected void onTick(long now) {
        for (Armoury own : armouries.values()) {
            own.body.move(v(own.owner.getLocation())).turn(v(Targeting.flat(own.owner)));
            own.arms.removeIf(arm -> arm.gone <= now || !alive(arm.cast));
            for (Arm arm : own.arms) if (arm.until <= now || arm.item != null && (arm.item.gone() || v(arm.item.at).sub(own.body.at()).length() > LEASH)) leave(arm);
            if (own.guard != null && (own.guard.until <= now || own.guard.arms.isEmpty())) { own.guard.arms.forEach(this::leave); own.guard = null; }
            watch(own, own.shelf);
        }
        for (Host host : hosts.values()) {
            resume(host);
            host.dial.cover = host.cover > now;
            host.dial.step();
            for (Arm arm : host.shelf.arms) if (arm.busy <= now) arm.detail = Detail.WAITING;
            watch(host.own, host.shelf);
        }
    }
    private static void close(Armoury own) { own.arms.clear(); own.guard = null; if (own.shelf.stage != null) own.shelf.stage.over = true; }
    @Override protected void onCancel(Player player) {
        Armoury own = armouries.remove(player.getUniqueId()); if (own != null) close(own);
        Host host = hosts.remove(player.getUniqueId()); if (host != null) host.close();
        beats.remove(player.getUniqueId());
    }
    @Override protected void onClear() { armouries.values().forEach(WeaponSeries::close); armouries.clear(); hosts.values().forEach(Host::close); hosts.clear(); beats.clear(); }

    // ---- demonstrations

    /** A demonstration has an armoury of its own, in local space. */
    private static final class Demo {
        final Anchor body = new Anchor(V.ZERO).turn(V.FORWARD); final List<Arm> arms = new ArrayList<>(); final Strikes cuts = new Strikes(false);
        private final Timeline line;
        Demo(int ticks) {
            line = Timeline.of(ticks).add(0, new Arsenal(arms, ticks));
            at(ticks - FADE - 1, t -> arms.forEach(arm -> arm.play(fade(arm.pose(t)), t)));
        }
        Arm arm(int tick, Kind kind, Motion motion) { Arm arm = new Arm(kind, null, arms.size(), motion, tick); arms.add(arm); return arm; }
        Demo at(int tick, IntConsumer run) { line.each(t -> { if (t == tick) run.accept(t); }); return this; }
        Demo cut(int tick, V at, V way) { return at(tick, t -> cuts.add(at, way)); }
        Demo play(int tick, VfxRuntime.Effect effect) { line.add(tick, effect); return this; }
        Demo dummy(int ticks, V at, int... blows) { line.add(0, new Dummy(ticks, blows), at); return this; }
        Preview end() { return new Preview(line, Stand.FEET); }
    }
    @Override public Preview preview(String skill, long seed) {
        int steel = WeaponVfx.tint(0);
        return switch (skill) {
            case "weapon_spear" -> {
                V aim = new V(0, -.1, 1).unit(), point = new V(0, 0, 9);
                int flight = Spear.flight(10);
                Motion motion = Spear.motion(aim, rest(Kind.SPEAR, point, aim, 1), flight);
                Demo demo = new Demo(46);
                demo.arm(0, Kind.SPEAR, motion);
                yield demo.dummy(46, new V(0, 0, 5), Spear.DRAW + 3).cut(Spear.DRAW + 3, new V(0, 1.1, 5), aim).play(0, new Spear(motion, flight, point, true, demo.cuts, steel)).end();
            }
            case "weapon_axe" -> {
                List<V> crack = new ArrayList<>();
                for (int i = 1; i <= 7; i++) crack.add(Cleave.BITE.add(new V(0, 0, i)));
                Motion motion = Cleave.motion(Cleave.BITE, rest(Kind.AXE, Cleave.BITE, Cleave.way(Cleave.BITE), 1));
                Demo demo = new Demo(58);
                demo.arm(0, Kind.AXE, motion);
                yield demo.dummy(58, new V(.1, 0, 6.6), Cleave.FALL + 4).cut(Cleave.FALL + 4, new V(.1, 1.1, 6.6), V.UP).play(0, new Cleave(motion, Cleave.BITE, crack, demo.cuts, steel)).end();
            }
            case "weapon_recall" -> recallDemo();
            case "weapon_twin" -> {
                int ticks = 60;
                Demo demo = new Demo(ticks + 34);
                List<Motion> blades = List.of(Whirl.motion(demo.body, Math.PI / 2, 3), Whirl.motion(demo.body, -Math.PI / 2, 3));
                List<Arm> pair = List.of(demo.arm(0, Kind.SILVER, blades.getFirst()), demo.arm(0, Kind.SHADOW, blades.getLast()));
                for (int i = 0; i < 2; i++) {
                    Arm arm = pair.get(i);
                    V way = VfxMath.polar(1, i == 0 ? .87 : -.87, 0), land = way.mul(4.6);
                    demo.at(ticks, t -> arm.play(toss(arm.kind, arm.pose(t), rest(arm.kind, land, way, 1), 8, 1.1, V.UP, 1), t));
                    demo.line.add(ticks + 9, new Landing(1, new Strikes(false)), land, way);
                }
                yield demo.play(0, new Whirl(null, demo.body, blades, ticks, demo.cuts, steel)).end();
            }
            case "weapon_bolts" -> boltsDemo();
            case "weapon_shield" -> {
                int kick = 34;
                V place = new V(0, 0, Bulwark.AHEAD);
                Pose rest = rest(Kind.SHIELD, place, V.FORWARD, Bulwark.SIZE);
                List<V> path = new ArrayList<>();
                for (int i = 0; i <= 7; i++) path.add(place.add(new V(0, 0, i)));
                Motion bash = Bash.motion(rest, path, rest(Kind.SHIELD, path.getLast(), V.FORWARD, .9));
                Anchor signal = new Anchor(V.ZERO);
                Demo demo = new Demo(kick + 44);
                Arm arm = demo.arm(0, Kind.SHIELD, Bulwark.motion(rest));
                demo.at(kick, t -> { signal.end(); arm.play(bash, t); });
                yield demo.play(0, new Bulwark(signal, place, List.of(V.ZERO), kick + 20)).play(kick, new Bash(bash, path, demo.cuts, steel)).end();
            }
            case "weapon_hammer" -> {
                V target = new V(0, 0, 8), landing = new V(0, 0, 6.3);
                Motion motion = Smash.motion(landing, target, rest(Kind.HAMMER, target, V.FORWARD, 1));
                Demo demo = new Demo(Smash.LEAP + 46);
                demo.arm(0, Kind.HAMMER, motion);
                yield demo.dummy(Smash.LEAP + 46, new V(-1.7, 0, 8.9), Smash.LEAP + 1).cut(Smash.LEAP + 1, new V(-1.7, 1.1, 8.9), V.UP).play(0, new Smash(motion, target, 2.9, List.of(), demo.cuts, steel)).end();
            }
            case "weapon_host" -> hostDemo();
            case "weapon_rack" -> {
                Demo demo = new Demo(90);
                Kind[] kinds = Kind.values();
                for (int i = 0; i < kinds.length; i++) {
                    Kind kind = kinds[i];
                    V out = VfxMath.polar(1, (i - 3) * .42, 0);
                    demo.at(i * 4, t -> demo.arm(t, kind, toss(kind, new Pose(new V(0, 1.6, 0), along(out.add(V.UP)), .2), rest(kind, out.mul(4.5), out, 1), 10, 2.6, V.UP.cross(out), 1)));
                }
                yield demo.end();
            }
            case "weapon_rhythm" -> {
                // Three weapons strike one after the other, each trail more golden than the last.
                Demo demo = new Demo(76);
                V foe = new V(0, 0, 4.5);
                Kind[] kinds = {Kind.SILVER, Kind.AXE, Kind.HAMMER};
                for (int i = 0; i < kinds.length; i++) {
                    Kind kind = kinds[i];
                    V side = VfxMath.polar(1, (i - 1) * 1.1, 0), from = new V((1 - i) * 2.2, 0, 2.6), to = foe.add(side.mul(1.6));
                    Motion leap = hop(kind, rest(kind, from, V.FORWARD, 1), foe.add(new V(0, 1, 0)), rest(kind, to, side, 1), side);
                    Arm arm = demo.arm(0, kind, stand(kind, rest(kind, from, V.FORWARD, 1), 0));
                    int go = 10 + i * 14;
                    demo.at(go, t -> arm.play(leap, t)).cut(go + CHOP + 1, foe.add(new V(0, 1.1, 0)), side).play(go, new Chop(null, kind, leap, from, to, i == 0 ? demo.cuts : new Strikes(false), WeaponVfx.tint((i + 1) / 3.0)));
                }
                yield demo.dummy(76, foe, 10 + CHOP, 24 + CHOP, 38 + CHOP).end();
            }
            case "weapon_guard" -> {
                Demo demo = new Demo(86);
                Kind[] kinds = {Kind.SILVER, Kind.SHIELD, Kind.AXE, Kind.SPEAR};
                for (int i = 0; i < kinds.length; i++) demo.arm(0, kinds[i], orbit(demo.body, i, kinds.length, 0));
                V foe = new V(0, 1, 3.2), meet = new V(0, 1.05, 1.1);
                Arm arm = demo.arms.getFirst();
                int blow = 40;
                Motion motion = t -> Parry.motion(arms(arm, blow), meet, foe, .62).at(t);
                demo.at(blow, t -> arm.play(motion, t));
                yield demo.dummy(86, new V(0, 0, 3.2), blow + Parry.HIT).cut(blow + Parry.HIT + 1, foe, V.FORWARD).play(blow, new Parry(null, arm.kind, motion, meet, demo.cuts, steel)).end();
            }
            default -> null;
        };
    }
    /** Where a circling weapon of a demonstration is when the blow falls. */
    private static Pose arms(Arm arm, int tick) { return orbit(new Anchor(V.ZERO).turn(V.FORWARD), 0, 4, 0).at(tick); }

    private static Preview recallDemo() {
        int call = 10;
        V foe = new V(0, 0, 4);
        Demo demo = new Demo(66);
        Kind[] kinds = {Kind.SPEAR, Kind.AXE, Kind.SILVER, Kind.HAMMER};
        List<Flight> flights = new ArrayList<>();
        int[] blows = new int[kinds.length];
        for (int i = 0; i < kinds.length; i++) {
            Kind kind = kinds[i];
            int index = i, start = Return.RATTLE + i * Return.GAP, go = call + start;
            V way = VfxMath.polar(1, (i - 1.5) * .5, 0), foot = way.mul(i % 2 == 0 ? 8.5 : 6.8);
            Arm arm = demo.arm(0, kind, stand(kind, rest(kind, foot, way, 1), 0));
            Flight flight = new Flight(start, foot);
            flights.add(flight);
            V[] speed = {V.ZERO}; boolean[] through = {false};
            blows[i] = go + 5;
            demo.at(call, t -> arm.play(rattle(kind, arm.pose(t), start), t));
            demo.at(go, t -> {
                Pose torn = arm.pose(t);
                speed[0] = foe.add(V.UP).sub(torn.at()).unit().mul(.75);
                flight.path.move(torn.at()).turn(speed[0]);
                arm.play(fly(kind, flight.path, index % 2 == 0 ? 1 : -1).from(torn, 3), t);
            });
            demo.line.each(t -> {
                if (t <= go || flight.home) return;
                V at = flight.path.at().add(speed[0]), goal = Return.hand(demo.body, index);
                if (!through[0] && at.sub(foe.add(V.UP)).length() < 1.1) { through[0] = true; demo.cuts.add(foe.add(V.UP), speed[0]); }
                V wish = (through[0] ? goal : foe.add(V.UP)).sub(at).unit();
                speed[0] = speed[0].unit().mul(.55).add(wish.mul(.45)).unit().mul(Math.min(1.7, speed[0].length() + .15));
                flight.path.move(at).turn(speed[0]);
                if (at.sub(goal).length() < 1.7) { flight.home = true; arm.play(fan(demo.body, index, kinds.length).from(arm.pose(t), 5), t); }
            });
        }
        return demo.dummy(66, foe, blows).play(call, new Return(null, demo.body, flights, demo.cuts, WeaponVfx.tint(0))).end();
    }
    /** One whole round: they rise, strike one by one, strike together, and stand behind the enemy. */
    private static Preview hostDemo() {
        int first = 22, pace = 14, together = first + pace * HostVfx.SLOTS, plant = together + HostVfx.BREAK + 2;
        V foe = new V(0, 0, 5.5), chest = foe.add(new V(0, 1.05, 0)), way = V.FORWARD;
        Demo demo = new Demo(plant + 56);
        Dial dial = new Dial(); Halo halo = new Halo(null, demo.body, dial, plant + 40);
        dial.next = -1;
        Anchor mark = new Anchor(chest);
        Map<Kind, Arm> arms = new EnumMap<>(Kind.class);
        demo.line.each(t -> { dial.step(); if (t < plant) arms.values().forEach(arm -> arm.detail = arm.busy <= t ? Detail.WAITING : Detail.TRAVELLING); });
        for (Kind kind : Kind.values()) {
            Arm arm = demo.arm(0, kind, HostVfx.rise(demo.body, HostVfx.ORDER.indexOf(kind.family()), dial.place(demo.body, kind)));
            arm.busy = Muster.RISE + 4; arms.put(kind, arm);
        }
        List<V> spots = new ArrayList<>(), stands = new ArrayList<>();
        for (int i = 0; i < HostVfx.SLOTS; i++) { spots.add(VfxMath.polar(Muster.WIDE, Muster.angle(i, true), 0)); stands.add(foe.add(VfxMath.polar(Muster.PLANT, Muster.angle(i, false), 0))); }
        demo.play(0, new Muster(null, V.ZERO, spots, false)).play(0, halo).at(Muster.GATHER, t -> dial.next = 0);
        int[] blows = new int[HostVfx.SLOTS + 1];
        V shoulder = HostVfx.shoulder(demo.body);
        for (int i = 0; i < HostVfx.SLOTS; i++) {
            Kind kind = HostVfx.ORDER.get(i); int go = first + i * pace, slot = i;
            blows[i] = go + HostVfx.hits(kind);
            List<Kind> parts = kind == Kind.SILVER ? List.of(Kind.SILVER, Kind.SHADOW) : List.of(kind);
            List<Motion> motions = new ArrayList<>();
            demo.at(go, t -> {
                for (Kind part : parts) { Arm arm = arms.get(part); Motion motion = HostVfx.sortie(part, arm.pose(t), shoulder, mark, way, demo.body, dial.place(demo.body, part)); motions.add(motion); arm.play(motion, t); arm.busy = t + HostVfx.turns(part) + HostVfx.HOME; }
                dial.struck++; dial.next = slot + 1 < HostVfx.SLOTS ? slot + 1 : -1;
            });
            demo.play(go, new Sortie(null, kind, motions, shoulder, List.of(mark), way, 1.05, 9, demo.cuts, WeaponVfx.tint(0), i)).cut(blows[i] + 1, chest, kind == Kind.AXE || kind == Kind.HAMMER ? V.UP : way);
        }
        blows[HostVfx.SLOTS] = together + HostVfx.UNION;
        demo.at(together, t -> { dial.rewind(); arms.forEach((kind, arm) -> { arm.play(HostVfx.union(kind, arm.pose(t), mark, way, demo.body, dial.place(demo.body, kind)), t); arm.busy = t; }); });
        demo.play(together, new Union(null, mark, way, 1.05, true));
        demo.at(plant, t -> {
            halo.over = true;
            for (int i = 0; i < HostVfx.SLOTS; i++) {
                Arm arm = arms.get(HostVfx.ORDER.get(i)); V out = stands.get(i).sub(foe).unit();
                arm.play(toss(arm.kind, arm.pose(t), rest(arm.kind, stands.get(i), out, arm.kind == Kind.SHIELD ? .9 : 1), Muster.FALL + i, 2.2, V.UP.cross(out), 1), t);
            }
            Arm shadow = arms.get(Kind.SHADOW); shadow.play(fade(shadow.pose(t)), t);
        });
        for (int i = 0; i < HostVfx.SLOTS; i++) { Kind kind = HostVfx.ORDER.get(i); demo.at(plant + Muster.FALL + i, t -> arms.get(kind).detail = Detail.STANDING); }
        return demo.play(plant, new Muster(null, foe, stands, true)).dummy(plant + 40, foe, blows).end();
    }
    private static Preview boltsDemo() {
        V foe = new V(0, 0, 10);
        Demo demo = new Demo(Volley.THROW + 44);
        Anchor sight = new Anchor(new V(0, 1.6, 0)).turn(new V(0, -.06, 1));
        List<Bolt> bolts = new ArrayList<>();
        Arm arm = demo.arm(0, Kind.CROSSBOW, Volley.hover(demo.body, sight, 0));
        int[] blows = new int[Volley.SHOTS];
        for (int i = 0; i < Volley.SHOTS; i++) {
            int bow = i % 3, shot = i, at = Volley.FIRST + i * Volley.GAP;
            blows[i] = at + 4;
            demo.at(at, t -> bolts.add(new Bolt(new Anchor(Volley.muzzle(demo.body, sight, bow)))));
            demo.line.each(t -> {
                if (t < at || t > at + 4) return;
                Anchor path = bolts.get(shot).path;
                V way = foe.add(new V(0, 1.1, 0)).sub(path.start());
                path.move(path.start().add(way.mul(Math.min(1, (t - at + .6) / 4)))).turn(way);
                if (t == at + 4) { path.end(); if (shot % 2 == 0) demo.cuts.add(foe.add(new V(0, 1.1, 0)), way); }
            });
        }
        V land = new V(.6, 0, 8.6);
        demo.at(Volley.THROW, t -> arm.play(toss(arm.kind, arm.pose(t), rest(arm.kind, land, V.FORWARD, 1), 6, 1.4, new V(1, 0, 0), 1), t));
        demo.line.add(Volley.THROW + 7, new Landing(1, new Strikes(false)), land);
        return demo.dummy(Volley.THROW + 40, foe, blows).play(0, new Volley(null, demo.body, sight, bolts, demo.cuts)).end();
    }
}
