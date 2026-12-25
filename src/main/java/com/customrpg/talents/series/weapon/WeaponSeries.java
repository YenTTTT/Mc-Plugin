package com.customrpg.talents.series.weapon;

import com.customrpg.talents.runtime.*;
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

import static com.customrpg.talents.series.weapon.Arms.*;

/**
 * Every skill is a different weapon, and every weapon stays where it struck. Weapons in the ground fight on when an
 * ordinary hit wakes them, some skills move them about, and the recall brings them all home through whatever stands
 * in between. The question is always how many to plant, and on which side of the enemy.
 */
public final class WeaponSeries extends WeaponArts {
    private static final int HOP_GATE = 12, PARRY_GATE = 8, WARD = 120, GUARDS = 4;
    /** Ticks between two weapons of the host. A blow is worth the time since the last one, up to the pace of the slowest weapon. */
    private static final int PACE = 8, SLOWEST = 28;
    /** What part of a blow lands at once; the rest is saved for the strike of all, and an early one gives only this much of it. */
    private static final double AT_ONCE = .6, EARLY = .66;
    /** How near a weapon must stand to be woken by a hit, what an answered blow is worth, and how far weapons may be left behind. */
    private static final double WAKE = 5, COUNTER = .1, LEASH = 29;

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
    private final Map<UUID, Host> hosts = new HashMap<>();

    public WeaponSeries(TalentRuntimes hub) {
        super(hub);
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
        when(cast, Spear.DRAW + flight + 1, () -> { if (stand == null) leave(arm); else { plant(arm, stand); offerLeap(cast, arm, force, Spear.DRAW + flight + 2); } });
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
        Reel reel = new Reel(radius);
        List<Motion> blades = List.of(Whirl.motion(own.body, start, reel), Whirl.motion(own.body, start + Math.PI, reel));
        List<Arm> pair = List.of(fetch(cast, Kind.SILVER, blades.getFirst()), fetch(cast, Kind.SHADOW, blades.getLast()));
        Strikes strikes = new Strikes(true);
        stage(cast, own, new Whirl(own.body, own.body, blades, ticks, strikes, tint(source)), VisualStage.SKILL);
        // Two blades pass every direction once in half a turn, and cut whoever stands there at that moment.
        double k = force / (Math.floor(ticks * Whirl.TURN / Math.PI) + 1);
        Map<UUID, Long> rested = new HashMap<>();
        if (knows(source, "weapon_twin_reach")) every(cast, 1, 1, ticks, i -> reach(source, reel));
        every(cast, Whirl.OPEN, 1, ticks - Whirl.OPEN, i -> {
            double angle = start + reel.turned(i + Whirl.OPEN - 2), wide = reel.radius(i + Whirl.OPEN);
            Location here = source.getLocation();
            List<LivingEntity> near = targeting.around(source, here, wide, 2.2);
            for (int n = 0; n < near.size(); n++) {
                LivingEntity target = near.get(n);
                Vector to = target.getLocation().toVector().subtract(here.toVector());
                double passed = ((angle - Math.atan2(to.getX(), to.getZ())) % Math.PI + Math.PI) % Math.PI;
                if (passed > reel.pace() || rested.getOrDefault(target.getUniqueId(), 0L) > now()) continue;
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
        Location beside = targeting.ground(place(source, frame.point(target.add(Smash.ROLLED))), 1, 1);
        Location spot = beside == null || targeting.protectedAt(beside) || !targeting.clear(at.clone().add(0, 1, 0), beside.clone().add(0, 1, 0)) ? at : beside;
        Motion motion = Smash.motion(landing, target, rest(Kind.HAMMER, frame.local(v(spot)), Smash.TIPPED, 1));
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
            plant(arm, spot);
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
        later(cast, Bash.TILT + path.size() + 1, () -> { if (knows(source, "weapon_shield_bounce")) bounce(cast, arm, end, force, new HashSet<>()); else plant(arm, end); });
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
        // What has a place on the wheel comes along: one of every kind takes it, the others melt into it. Sickle and great sword stay where they stand.
        Map<Kind, Pose> planted = new EnumMap<>(Kind.class);
        for (Placed.Item<Arm> item : standing.of(source)) {
            Arm arm = item.data; Pose pose = arm.pose(now());
            if (!HostVfx.WHEEL.contains(arm.kind)) continue;
            uproot(arm);
            if (planted.putIfAbsent(arm.kind, pose) == null) { own.arms.remove(arm); continue; }
            Motion home = host.place(arm.kind);
            arm.play(HostVfx.join(arm.kind, pose, t -> { Pose p = home.at(t); return new Pose(p.at(), p.turn(), p.size() * .3); }), now());
            arm.busy = arm.gone = now() + Muster.GATHER + 11;
        }
        for (Kind kind : HostVfx.WHEEL) {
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
        if (prey != null) later(host.cast, wait, () -> { if (serves(host)) union(host, prey, host.saved, HostVfx.SLOTS); });
        later(host.cast, wait + (prey == null ? 0 : HostVfx.BREAK + 1), () -> { if (serves(host)) plantAll(host, prey); });
    }
    /** Whoever calls the weapons again while they are leaving has all of them in the new wheel. */
    private boolean serves(Host host) { return hosts.get(host.cast.source.getUniqueId()) == host; }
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
            uproot(arm); arm.until = now() + start + 100;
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
        Shot shot = shoot(all.cast, from, speed).thickness(arm.kind == Kind.GREAT ? 1.3 : .7).life(80);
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
            case SICKLE -> controls.slow(source, target, arm.cast.skill.equals("weapon_chain") ? arm.cast.value("trip") : .3, SLOWED);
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
        super.basicHit(source, target, damage);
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
        if (attacker == null || lingering(event, attacker)) return;
        Armoury own = armouries.get(victim.getUniqueId());
        Host host = hosts.get(victim.getUniqueId());
        if (host != null && host.cover > now()) { cover(event, host, attacker); return; }
        Guard guard = own == null ? null : own.guard;
        if (guard == null || guard.arms.isEmpty() || guard.until <= now() || guard.next > now()) return;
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
    @Override public String gauge(Player player) {
        int count = standing.of(player).size(), steps = steps(player);
        List<String> parts = new ArrayList<>();
        Host host = hosts.get(player.getUniqueId());
        // Which weapon comes next, how far the round is, and whether the shield still covers its owner.
        if (host != null && !host.mode.over()) {
            int struck = host.dial.struck;
            parts.add(host.mode.bar("§6隨行") + (struck == HostVfx.SLOTS ? " §e§l下一擊：合擊" : " §f下一把：" + name(HostVfx.ORDER.get(struck)) + " §7" + struck + "/" + HostVfx.SLOTS) + (host.cover > now() ? " §b盾" : ""));
        }
        String lent = super.gauge(player);
        if (lent != null) parts.add(lent);
        if (count > 0 || steps > 0 && parts.isEmpty()) parts.add("§f兵器 " + count);
        if (steps > 0 && (host == null || host.mode.over())) parts.add("§6節奏 " + steps);
        return parts.isEmpty() ? null : String.join(" ", parts);
    }
    @Override protected void onTick(long now) {
        super.onTick(now);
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
        super.onCancel(player);
        Armoury own = armouries.remove(player.getUniqueId()); if (own != null) close(own);
        Host host = hosts.remove(player.getUniqueId()); if (host != null) host.close();
        beats.remove(player.getUniqueId());
    }
    @Override protected void onClear() { super.onClear(); armouries.values().forEach(WeaponSeries::close); armouries.clear(); hosts.values().forEach(Host::close); hosts.clear(); beats.clear(); }

    @Override public Preview preview(String skill, long seed) { return WeaponDemo.of(skill); }
}
