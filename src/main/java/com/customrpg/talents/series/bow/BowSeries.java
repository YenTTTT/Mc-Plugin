package com.customrpg.talents.series.bow;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.series.bow.BowVfx.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * The bow shoots the wind first and the arrow second. Wind gates stand in the world; whatever flies through one
 * is changed, so every shot is a question of where one stands and what is in between.
 */
public final class BowSeries extends SeriesRuntime {
    private static final int MAX_GATES = 3, REAL_LIFE = 100, REAL_LIMIT = 8;
    static final int GATE_TICKS = 280;
    /** Damage of the two extra arrows as a share of the one that was split, and what a second gate adds. */
    static final double SIDE = .15, RUSH = .15, GUST = .3;
    /** The same for an arrow from a real bow, in seconds of reference DPS. Counts as PROC. */
    static final double REAL_SIDE = .08, REAL_RUSH = .1;
    private static final double BEND = .16, APART = 2;
    /** Ticks a spread shot is drawn, and how near somebody has to stand to get all of it. */
    private static final int SPREAD = 3;
    private static final double ARM = 3.5;
    /** What the long arrow is worth in waves of the rain. */
    private static final double POLE = 2;
    /** The share of the kick itself; the rest is in the arrow after it. Ticks of a flight, and how long gates on the way count. */
    static final double FOOT = .45;
    private static final int THROW = 9, WATCHED = 22;
    /** What the burst of a whirl is worth without an arrow in it. */
    static final double CALM = .9;

    /** The flight: ticks between two wind arrows, their speed, the longest dive and its speed. */
    static final int GAP = 8, DIVE_MOST = 24;
    static final double GALE = 2.6, DIVE = 1.5;
    /** What each side arrow of a wind arrow is worth. Together with the arrow itself they make up one volley, on one target or on three. */
    static final double GALE_SIDE = .35;
    /** What the dive and all volleys of a flight are worth as a share of the power, if one leaves in every gap. */
    static final double GUSTED = .2, GALES = 1.1;

    /** One gate as the combat clock sees it. It moves with a flying player, and while it lies over a rain of arrows. */
    static final class Gate {
        Ring ring, before; boolean away; Anchor anchor;
        /** How many arrows of enemies it still sends back. */
        int turns;
        Gate(V center, V normal, double radius) { ring = before = new Ring(center, normal, radius); }
        void move(V center, V normal) { before = ring; ring = new Ring(center, normal, ring.radius()); anchor.move(center).turn(normal); }
        V cross(V from, V to) { return ring.cross(before, from, to); }
        void passed(V way) { if (anchor == null) return; anchor.value = way.dot(ring.normal()) < 0 ? -1 : 1; anchor.phase++; }
    }
    /** An arrow of the branch on its way. */
    private static final class Flight {
        final Cast cast; final Dart.Kind kind; Flock flock; Shot shot; Dart dart; double k; int passed, met; boolean splits = true, piercing;
        /** Has been in a whirl. No arrow is caught twice. */
        boolean loose; Location from;
        V last; LivingEntity goal; double turning, side = SIDE;
        final Set<Gate> crossed = Collections.newSetFromMap(new IdentityHashMap<>());
        java.util.function.Consumer<LivingEntity> first = target -> {};
        Flight(Cast cast, Flock flock, double k, Dart.Kind kind) { this.cast = cast; this.flock = flock; this.kind = kind; this.k = k; }
    }
    /** A real arrow of a real bow. The server moves it, this only watches and bends it. */
    private static final class Real {
        final Projectile arrow; final Cast cast; long born; V last; int passed; LivingEntity goal, struck; Dart dart; boolean loose; Catch held;
        final Set<Gate> crossed = Collections.newSetFromMap(new IdentityHashMap<>());
        Real(Projectile arrow, Cast cast, long born) { this.arrow = arrow; this.cast = cast; this.born = born; last = v(arrow.getLocation()); }
    }
    /** A whirl and what circles in it, in the order of the seats: arrows of the branch or real ones, with their old pace. */
    private static final class Catch {
        final Whirl whirl; final List<Object> arrows = new ArrayList<>(); final List<Vector> speeds = new ArrayList<>();
        Catch(Whirl whirl) { this.whirl = whirl; }
        void add(Object arrow, Vector speed, Dart.Kind kind) { arrows.add(arrow); speeds.add(speed); whirl.hold(kind); }
    }
    /** Somebody in flight after a kick. */
    private static final class Thrown {
        final LivingEntity body; final Anchor anchor; Vector way; double distance; int begun; boolean through; V last;
        Thrown(LivingEntity body, Anchor anchor, Vector way, double distance) { this.body = body; this.anchor = anchor; this.way = way; this.distance = distance; last = v(Targeting.chest(body)); }
    }
    private static final class Hawk { final Cast cast; final LivingEntity target; final Anchor anchor; final long until; int left; long next; Hawk(Cast cast, LivingEntity target, Anchor anchor, long until, int left) { this.cast = cast; this.target = target; this.anchor = anchor; this.until = until; this.left = left; } }
    /** Somebody the wind carries: the two gates that travel along, and the arrows sent so far. */
    private static final class Sky {
        final Cast cast; final Mode mode; final Anchor body; final Gate[] gates = new Gate[2]; final V[] sight = new V[2]; final List<Flight> sent = new ArrayList<>();
        long next, lift; Location before; LivingEntity last; Vector fall; int fallen;
        Sky(Cast cast, Mode mode, Anchor body) { this.cast = cast; this.mode = mode; this.body = body; before = cast.origin; }
    }
    private static final class Calm { Player source; Location at; long since, seen; Anchor sign; }

    private final Placed<Gate> gates = this.<Gate>placed().onTick(this::turnRound);
    private final Placed<Catch> whirls = this.<Catch>placed().onTick(this::circle);
    private final Map<UUID, Spirits> spirits = new HashMap<>();
    private final Map<UUID, Sky> skies = new HashMap<>();
    private final Map<UUID, List<Real>> arrows = new HashMap<>();
    private final Map<UUID, Hawk> hawks = new HashMap<>();
    private final Map<UUID, Calm> calms = new HashMap<>();
    private final Map<UUID, Flock> flocks = new HashMap<>();

    public BowSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.BOW);
        active("bow_fan", this::fan).value("range", 8, 28);
        active("bow_gate", this::gate).value("ahead", 2, 8).value("gust", 2, 8);
        active("bow_pierce", this::pierce).value("range", 8, 28);
        active("bow_rain", this::rain).value("range", 8, 28).value("radius", 1.5, 6).value("reach", 0, 20).value("lens", 0, .3).value("slow", 0, .5);
        active("bow_step", this::step).value("distance", 3, 10).value("range", 8, 28);
        active("bow_mark", this::mark).value("range", 8, 28).value("duration", 3, 15).value("pecks", 1, 10);
        active("bow_cyclone", this::cyclone).value("range", 6, 20).value("radius", 1, 4).value("grow", 0, 1);
        active("bow_kick", this::kick).value("reach", 2, 4).value("range", 8, 28).value("back", 3, 10).value("through", 4, 12).value("bonus", 0, .4).value("spring", 1, 6);
        active("bow_vortex", this::vortex).value("range", 6, 24).value("seconds", 3, 12).value("radius", 2, 8).value("more", 0, .2);
        active("bow_spirits", this::spirits).value("seconds", 4, 14).value("range", 8, 28).value("near", 2, 8);
        ultimate("bow_ascend", this::ascend).value("seconds", 4, 12).value("height", 3, 12).value("range", 8, 28).value("radius", 2, 6);
        passive("bow_gates").value("extra", 0, 2).value("radius", 1, 5);
        passive("bow_wake").value("slow", 0, .5).value("time", .5, 5);
        passive("bow_calm").value("still", 1, 5);
        passive("bow_gate_turn").value("share", 0, .4).value("times", 1, 3);
        passive("bow_fan_spread").value("degrees", 20, 100);
        passive("bow_rain_pole").value("radius", 1, 3).value("stun", .2, 1.5);
    }

    // ---- gates

    private static Location place(Player source, V at) { return new Location(source.getWorld(), at.x(), at.y(), at.z()); }
    private static Vector vector(V v) { return new Vector(v.x(), v.y(), v.z()); }
    /** Stands a gate in the air, its lower edge above the floor. One that stands too close already gives way. */
    private Gate open(Cast cast, Location center, Vector facing, double gust) { return open(cast, center, facing, gust, 0); }
    private Gate open(Cast cast, Location center, Vector facing, double gust, int turns) {
        Player source = cast.source;
        Vector normal = facing.clone().normalize();
        double flat = Math.hypot(normal.getX(), normal.getZ());
        normal = flat < .3 ? Targeting.flat(source) : new Vector(normal.getX() / flat, Math.clamp(normal.getY() / flat, -.6, .6), normal.getZ() / flat).normalize();
        Location floor = targeting.ground(center, 1, 3), at = center.clone();
        if (floor != null) at.setY(Math.max(at.getY(), floor.getY() + BowVfx.RADIUS + .1));
        if (targeting.protectedAt(at)) return null;
        gates.near(source, at, APART).forEach(old -> { if (!old.data.away) gates.remove(old); });
        Gate gate = new Gate(v(at), v(normal), BowVfx.RADIUS);
        gate.anchor = gates.add(cast, at, gate, MAX_GATES + (int) passive(source, "bow_gates", "extra", 0), GATE_TICKS).anchor;
        gate.anchor.turn(v(normal)); gate.turns = turns;
        show(cast, at, normal, new BowVfx.Gate(gate.anchor, GATE_TICKS + 120, gust).barbs(() -> gate.turns), VisualStage.STATUS);
        return gate;
    }
    private List<Gate> standing(Player source) {
        Sky sky = skies.get(source.getUniqueId());
        List<Gate> all = sky == null ? new ArrayList<>() : new ArrayList<>(List.of(sky.gates));
        for (var item : gates.of(source)) if (!item.data.away) all.add(item.data);
        return all;
    }
    private Flock flock(Cast cast, Location from) {
        Flock running = flocks.get(cast.source.getUniqueId());
        if (running != null && running.joinable(v(from), now())) return running;
        Flock made = new Flock(new Anchor(v(from)), now());
        flocks.put(cast.source.getUniqueId(), made);
        show(cast, from, new Vector(0, 0, 1), made);
        return made;
    }

    // ---- arrows

    private LivingEntity prey(Player source) { Hawk hawk = hawks.get(source.getUniqueId()); return hawk == null || hawk.target.isDead() ? null : hawk.target; }
    /** Where a shot goes: at the enemy under the crosshair, else straight ahead. */
    private Vector aim(Player source, LivingEntity target) {
        Vector way = target == null ? source.getEyeLocation().getDirection() : Targeting.chest(target).toVector().subtract(source.getEyeLocation().toVector());
        return way.lengthSquared() < .01 ? Targeting.flat(source) : way.normalize();
    }
    private Location string(Player source, Vector way) { return source.getEyeLocation().add(way.clone().multiply(.5)).subtract(0, .12, 0); }
    private Flight arrow(Cast cast, Flock flock, Location from, Vector velocity, double k, Dart.Kind kind, LivingEntity goal, double turning, int life) {
        Flight flight = new Flight(cast, flock, k, kind);
        flight.goal = goal; flight.turning = turning;
        LivingEntity prey = prey(cast.source);
        if (prey != null && (goal == null || kind == Dart.Kind.SIDE) && prey.getLocation().distance(from) < 30) { flight.goal = prey; flight.turning = Math.max(turning, BEND); }
        send(flight, from, velocity, life);
        return flight;
    }
    /** Puts an arrow into the air, for the first time or out of a whirl. */
    private void send(Flight flight, Location from, Vector velocity, int life) {
        Cast cast = flight.cast;
        flight.from = from; flight.last = v(from);
        flight.shot = shoot(cast, from, velocity).thickness(flight.kind == Dart.Kind.HEAVY ? .7 : .5).life(life);
        flight.dart = new Dart(flight.kind, flight.shot.anchor, velocity.length());
        flight.dart.level = flight.passed;
        if (flight.goal != null) flight.shot.homing(flight.goal, flight.turning);
        flight.shot.onStep(shot -> {
            through(flight, v(shot.at()));
            if (caught(flight, v(shot.at()))) return;
            flight.last = v(shot.at());
            // It turns harder the longer it flies, and goes straight in when the next step can reach: no arrow circles its target.
            if (flight.goal == null) return;
            flight.turning += flight.passed > 0 ? .07 : .035;
            boolean close = Targeting.chest(flight.goal).distance(shot.at()) <= shot.velocity().length() * 1.5;
            shot.homing(flight.goal, close ? 1 : Math.min(.85, flight.turning));
        }).onHit((shot, met) -> {
            // A gate right in front of the target counts, although both are passed in the same tick.
            V way = v(shot.velocity()).unit();
            V here = flight.last.add(way.mul(Math.max(0, v(shot.at()).sub(flight.last).dot(way))));
            through(flight, here);
            if (caught(flight, here)) return true;
            strike(flight, met);
            if (flight.piercing) { flight.goal = null; shot.homing(met, 0); return false; }
            flight.dart.struck = true;
            return true;
        });
        if (launch(flight.shot)) {
            flight.flock.add(flight.dart);
            Sky sky = sky(cast);
            if (sky != null) sky.sent.add(flight);
        }
    }
    /** Checks one step of a flight against every gate; speed does not matter, only the line. */
    private void through(Flight flight, V to) {
        for (Gate gate : standing(flight.cast.source)) {
            V at = flight.crossed.contains(gate) ? null : gate.cross(flight.last, to);
            if (at == null) continue;
            flight.crossed.add(gate);
            gate.passed(to.sub(flight.last));
            change(flight, place(flight.cast.source, at));
        }
    }
    private void change(Flight flight, Location at) {
        flight.passed++; flight.dart.level = flight.passed;
        Vector way = flight.shot.velocity();
        if (flight.passed == 1 && flight.splits) {
            List<LivingEntity> found = ahead(flight.cast.source, at, way);
            if (flight.goal == null && !flight.piercing && !found.isEmpty()) { flight.goal = found.getFirst(); flight.turning = BEND; flight.shot.homing(flight.goal, BEND); }
            split(flight.cast, flight.flock, at, way, flight.k * flight.side, flight.goal, found, flight.passed, flight.crossed);
        }
        if (flight.passed == 2) {
            flight.piercing = true; flight.k *= 1 + RUSH;
            flight.shot.velocity(way.multiply(1.5)); flight.dart.speed *= 1.5;
        }
    }
    private List<LivingEntity> ahead(Player source, Location at, Vector way) { return targeting.cone(source, at, way, 16, 90); }
    /** Two more arrows swing out to the sides. They look for targets of their own first and share the same one otherwise. */
    private void split(Cast cast, Flock flock, Location at, Vector way, double k, LivingEntity taken, List<LivingEntity> found, int passed, Set<Gate> crossed) {
        double speed = Math.clamp(way.length(), 1.2, 1.7);
        List<LivingEntity> others = found.stream().filter(t -> !t.equals(taken)).limit(2).toList();
        for (int side = 0; side < 2; side++) {
            LivingEntity goal = side < others.size() ? others.get(side) : taken != null ? taken : found.isEmpty() ? null : found.getFirst();
            V out = VfxMath.rotate(v(way).unit(), V.UP, side == 0 ? .42 : -.42);
            Flight extra = arrow(cast, flock, at, vector(out.mul(speed)), k, Dart.Kind.SIDE, goal, .2, 20);
            extra.splits = false; extra.passed = passed; extra.dart.level = passed; extra.crossed.addAll(crossed);
        }
    }
    /** What an arrow that came through a gate does to whom it hits. */
    private void wake(Player source, LivingEntity met) {
        if (knows(source, "bow_wake")) controls.slow(source, met, passive(source, "bow_wake", "slow", 0), (int) (passive(source, "bow_wake", "time", 0) * 20));
    }
    private void strike(Flight flight, LivingEntity met) {
        Cast cast = flight.cast; Player source = cast.source;
        boolean first = flight.met++ == 0;
        if (hit(cast, met, flight.k * (first ? 1 : SECONDARY))) {
            if (flight.passed > 0) wake(source, met);
            peck(source, met);
            Sky sky = sky(cast);
            if (sky != null) sky.last = met;
        }
        if (first) flight.first.accept(met);
        double radius = passive(source, "bow_gates", "radius", 0);
        if (first && flight.passed >= 3 && radius > 0) {
            flight.dart.gust = radius;
            for (LivingEntity near : targeting.around(source, met.getLocation(), radius, 3)) if (!near.equals(met) && hit(cast, near, flight.k * GUST)) shove(cast, near, met.getLocation(), .5, .2);
        }
    }

    // ---- skills

    private boolean fan(Cast cast) {
        double range = cast.value("range");
        if (cast.source.isSneaking() && knows(cast.source, "bow_fan_spread")) return spread(cast, range);
        show(cast, new BowVfx.Draw(follow(cast, cast.source, 0), cast.source.getEyeLocation().getDirection().getY(), 1, 5, 2));
        boolean calm = calm(cast.source);
        every(cast, 1, 2, 5, i -> {
            LivingEntity target = targeting.aim(cast.source, range);
            Vector way = aim(cast.source, target);
            // Wide to the left, wide to the right, then closer: the five lines cross each other on the body.
            double yaw = new double[]{.3, -.3, .17, -.17, 0}[i] * (target == null ? .25 : 1), lift = new double[]{.06, .1, .2, .02, .12}[i] * (target == null ? .2 : 1);
            V out = VfxMath.rotate(v(way), V.UP, yaw).add(new V(0, lift, 0)).unit();
            Location from = string(cast.source, way);
            Flight flight = arrow(cast, flock(cast, from), from, vector(out.mul(1.5)), cast.power() / 5, Dart.Kind.MAIN, target, .1, (int) (range / 1.5) + 2);
            if (calm) change(flight, from);
            accompany(cast.source, target);
        });
        return true;
    }
    /** All five at once and apart. Each looks for somebody of its own beside its line; whoever stands before the bow gets the rest. */
    private boolean spread(Cast cast, double range) {
        Player source = cast.source;
        double wide = Math.toRadians(passive(source, "bow_fan_spread", "degrees", 0));
        show(cast, new BowVfx.Draw(follow(cast, source, 0), source.getEyeLocation().getDirection().getY(), SPREAD, 1, 1));
        boolean calm = calm(source);
        later(cast, SPREAD, () -> {
            Location eye = source.getEyeLocation();
            Vector look = eye.getDirection();
            List<LivingEntity> free = new ArrayList<>(targeting.cone(source, eye, look, range, Math.toDegrees(wide) + 15));
            LivingEntity nearest = free.isEmpty() || free.getFirst().getLocation().distance(source.getLocation()) > ARM ? null : free.getFirst();
            Location from = string(source, look);
            for (int i : new int[]{2, 1, 3, 0, 4}) {
                V out = VfxMath.rotate(v(look), V.UP, wide * (i / 4.0 - .5));
                LivingEntity goal = free.stream().filter(t -> beside(eye, out, t) > Math.cos(wide / 4)).max(Comparator.comparingDouble(t -> beside(eye, out, t))).orElse(nearest);
                free.remove(goal);
                Flight flight = arrow(cast, flock(cast, from), from, vector(out.mul(1.5)), cast.power() / 5, Dart.Kind.MAIN, goal, .3, (int) (range / 1.5) + 2);
                if (calm) change(flight, from);
            }
            accompany(source, targeting.aim(source, range));
        });
        return true;
    }
    private static double beside(Location eye, V line, LivingEntity target) { return v(Targeting.chest(target)).sub(v(eye)).unit().dot(line); }
    private boolean gate(Cast cast) {
        Location eye = cast.source.getEyeLocation();
        Vector look = eye.getDirection();
        double free = targeting.reach(eye, look, cast.value("ahead"));
        // Looking at the floor is no wall: the gate is lifted until it stands on it.
        if (free < 1.6 && look.getY() > -.4) return refuse(cast.source, "前面沒有空間可以立門。");
        Location at = eye.clone().add(look.clone().multiply(Math.max(1.6, free - .1)));
        Gate gate = open(cast, at, look, cast.value("gust"), (int) passive(cast.source, "bow_gate_turn", "times", 0));
        if (gate == null) return refuse(cast.source, "這裡不能立風門。");
        later(cast, BowVfx.Gate.OPEN, () -> {
            Vector way = vector(gate.ring.normal());
            List<LivingEntity> blown = targeting.along(cast.source, at, way, targeting.reach(at, way, cast.value("gust")), BowVfx.RADIUS - .3);
            for (LivingEntity target : hitAll(cast, blown, cast.power())) { shove(cast, target, cast.source.getLocation(), .75, .25); peck(cast.source, target); }
        });
        return true;
    }
    private boolean pierce(Cast cast) {
        double range = cast.value("range"), speed = 3.2;
        show(cast, new BowVfx.Draw(follow(cast, cast.source, 0), cast.source.getEyeLocation().getDirection().getY(), BowVfx.HOLD, 1, 1));
        later(cast, BowVfx.HOLD, () -> {
            LivingEntity target = targeting.aim(cast.source, range);
            Vector way = aim(cast.source, target);
            Location from = string(cast.source, way);
            Flight flight = arrow(cast, flock(cast, from), from, way.clone().multiply(speed), cast.power(), Dart.Kind.HEAVY, target, .3, (int) Math.ceil(range / speed));
            flight.piercing = true;
            // The gate it leaves is for the next shot, not for this one.
            flight.first = met -> {
                Vector line = flight.loose ? flight.shot.velocity().normalize() : way;
                flight.crossed.add(leave(cast, flight.from, line, Targeting.chest(met).distance(flight.from) - 3));
            };
            flight.shot.onWall(at -> { if (flight.met == 0) leave(cast, from, way, at.distance(from) - 1); }).onEnd(at -> { if (flight.met == 0) leave(cast, from, way, at.distance(from)); });
            if (calm(cast.source)) change(flight, from);
            accompany(cast.source, target);
        });
        return true;
    }
    private Gate leave(Cast cast, Location from, Vector way, double distance) { return open(cast, from.clone().add(way.clone().multiply(Math.max(2, distance))), way, 0); }

    private boolean rain(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        Vector facing = Targeting.flat(cast.source);
        show(cast, new BowVfx.Draw(follow(cast, cast.source, 0), .96, 3, 1, 1));
        Location from = cast.source.getEyeLocation().add(facing.clone().multiply(.5));
        Anchor rising = new Anchor(v(from)).turn(v(facing.clone().multiply(.25).setY(1)));
        flock(cast, from).add(new Dart(Dart.Kind.MAIN, rising, 1.6));
        every(cast, 3, 1, 8, i -> { rising.move(rising.at().add(rising.direction().mul(1.6))); if (i == 7) rising.end(); });
        Placed.Item<Gate> lens = gates.near(cast.source, at, cast.value("reach")).stream().filter(item -> !item.data.away).findFirst().orElse(null);
        double height = targeting.reach(at.clone().add(0, .5, 0), new Vector(0, 1, 0), BowVfx.Rain.LENS);
        if (lens != null) lie(cast, lens, v(at).add(new V(0, height, 0)));
        int waves = BowVfx.Rain.WAVES - (knows(cast.source, "bow_rain_pole") ? 1 : 0);
        show(cast, at, facing, new BowVfx.Rain(radius, lens != null, height, waves));
        if (waves < BowVfx.Rain.WAVES) pole(cast, at, facing, cast.power() / BowVfx.Rain.WAVES * (lens == null ? 1 : 1 + cast.value("lens")));
        accompany(cast.source, targeting.around(cast.source, at, radius, 4).stream().findFirst().orElse(null));
        every(cast, BowVfx.Rain.FIRST, BowVfx.Rain.BEAT, waves, i -> {
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, radius, 4), cast.power() / BowVfx.Rain.WAVES * (lens == null ? 1 : 1 + cast.value("lens")))) {
                if (lens != null) controls.slow(cast.source, target, cast.value("slow"), 20);
                peck(cast.source, target);
            }
        });
        return true;
    }
    /** One arrow as long as a man instead of the last wave. A gate stands where it sticks. */
    private void pole(Cast cast, Location at, Vector facing, double wave) {
        Player source = cast.source;
        double radius = passive(source, "bow_rain_pole", "radius", 0);
        int land = BowVfx.Rain.FIRST + BowVfx.Rain.BEAT * (BowVfx.Rain.WAVES - 1), stun = (int) (passive(source, "bow_rain_pole", "stun", 0) * 20);
        WindVfx.Pole pole = new WindVfx.Pole(radius, targeting.reach(at.clone().add(0, .5, 0), new Vector(0, 1, 0), 14));
        later(cast, land - WindVfx.Pole.FALL, () -> show(cast, at, facing, pole));
        later(cast, land, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(source, at, radius, 4), wave * POLE)) { controls.stun(source, target, stun); peck(source, target); }
            Gate gate = open(cast, at.clone().add(0, 1.6, 0), facing, 0);
            if (gate != null) pole.gate = gate.anchor;
        });
    }
    /** The gate flies over the target area, lies down flat for the rain and goes home again. */
    private void lie(Cast cast, Placed.Item<Gate> item, V above) {
        Gate gate = item.data;
        Ring home = gate.ring;
        gate.away = true;
        int stay = BowVfx.Rain.FIRST + BowVfx.Rain.BEAT * BowVfx.Rain.WAVES;
        item.renew(now(), stay + 12);
        every(cast, 1, 1, stay + 12, i -> {
            double t = VfxShapes.smooth(VfxShapes.span(i, 0, 11)) * (1 - VfxShapes.smooth(VfxShapes.span(i, stay, stay + 11)));
            V at = home.center().lerp(above, t).add(new V(0, Math.sin(Math.PI * t) * .8, 0)), normal = home.normal().mul(1.03 - t).add(new V(0, t, 0)).unit();
            gate.move(at, normal);
            if (i == stay + 11) {
                gate.move(home.center(), home.normal()); gate.before = home; gate.away = false;
                // Another one has taken its place meanwhile.
                if (gates.near(cast.source, item.at, APART).size() > 1) gates.remove(item);
            }
        });
    }
    private boolean step(Cast cast) {
        Player source = cast.source;
        Vector way = Targeting.flat(source), back = way.clone().multiply(-1);
        Location goal = targeting.slide(source, back, cast.value("distance"));
        if (goal == null || goal.distance(cast.origin) < 1.5) return refuse(source, "背後沒有空間。");
        Location eye = source.getEyeLocation();
        if (open(cast, eye, way, 0) == null) return refuse(source, "這裡不能立風門。");
        Anchor body = follow(cast, source, 0);
        show(cast, cast.origin, way, new BowVfx.Leap(body));
        rush(cast, back, cast.value("distance"), BowVfx.Leap.FLIGHT, null, body::end);
        show(cast, new BowVfx.Draw(follow(cast, source, 0), eye.getDirection().getY(), BowVfx.Leap.FLIGHT + 4, 1, 1));
        later(cast, BowVfx.Leap.FLIGHT + 4, () -> {
            LivingEntity target = targeting.aim(source, cast.value("range"));
            Vector shot = aim(source, target);
            Location from = string(source, shot);
            Flight flight = arrow(cast, flock(cast, from), from, shot.clone().multiply(2.1), cast.power(), Dart.Kind.MAIN, target, .12, (int) (cast.value("range") / 2.1) + 2);
            if (calm(source)) change(flight, from);
            accompany(source, target);
        });
        return true;
    }
    private boolean mark(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, cast.value("range"));
        if (target == null) return noTarget(cast.source);
        dismiss(cast.source);
        int ticks = cast.ticks("duration");
        Anchor anchor = follow(cast, target, 0);
        Hawk hawk = new Hawk(cast, target, anchor, now() + ticks, cast.count("pecks"));
        hawk.next = now() + BowVfx.Hawk.ARRIVE + 4;
        hawks.put(cast.source.getUniqueId(), hawk);
        VfxMath.Frame frame = VfxMath.Frame.facing(v(target.getLocation()), v(Targeting.flat(cast.source)), 0);
        show(cast, target.getLocation(), Targeting.flat(cast.source), new BowVfx.Hawk(anchor, ticks + 10, frame.local(v(cast.source.getEyeLocation())), target.getHeight(), target.getWidth()));
        later(cast, BowVfx.Hawk.ARRIVE, () -> bite(hawk, cast.power() * .25));
        return true;
    }
    /** Every arrow or blow of the hunter that lands on the marked target calls the hawk down once. */
    private void peck(Player source, LivingEntity met) {
        Hawk hawk = hawks.get(source.getUniqueId());
        if (hawk == null || !hawk.target.equals(met) || hawk.left <= 0 || hawk.next > now()) return;
        hawk.left--; hawk.next = now() + 14;
        bite(hawk, hawk.cast.power() * .75 / hawk.cast.value("pecks"));
    }
    private void bite(Hawk hawk, double k) {
        hawk.anchor.phase++;
        later(hawk.cast, BowVfx.Hawk.DIVE, () -> { if (!hawk.target.isDead()) hit(hawk.cast, hawk.target, k); });
    }
    private void dismiss(Player source) { Hawk hawk = hawks.remove(source.getUniqueId()); if (hawk != null) hawk.anchor.end(); }

    private boolean cyclone(Cast cast) {
        Player source = cast.source;
        Vector way = Targeting.flat(source);
        Location from = source.getLocation().add(0, 1.15, 0).add(way.clone().multiply(.6));
        double length = targeting.reach(from, way, cast.value("range")), wide = cast.value("radius");
        if (length < 2) return refuse(source, "前面被擋住了。");
        int steps = (int) Math.floor(length / BowVfx.Cyclone.SPEED);
        Anchor head = new Anchor(v(from)).turn(v(way));
        head.value = wide;
        show(cast, from, way, new BowVfx.Cyclone(head, steps + 30));
        accompany(source, null);
        Set<LivingEntity> caught = new LinkedHashSet<>();
        Set<Gate> crossed = Collections.newSetFromMap(new IdentityHashMap<>());
        every(cast, 1, 1, steps, i -> {
            V before = head.at(), next = before.add(v(way).mul(BowVfx.Cyclone.SPEED));
            Location floor = targeting.ground(place(source, next), 1, 3);
            if (floor != null) next = new V(next.x(), before.y() + Math.clamp(floor.getY() + 1.15 - before.y(), -.4, .4), next.z());
            for (Gate gate : standing(source)) if (gate.cross(before, next) != null && crossed.add(gate)) { gate.passed(v(way)); head.value = wide * (1 + cast.value("grow")); head.phase++; }
            head.move(next);
            Location eye = place(source, next.sub(v(way).mul(.8)));
            for (LivingEntity target : targeting.around(source, eye, head.value, 3)) if (caught.size() < Targeting.MAX_TARGETS && caught.add(target) && hit(cast, target, cast.power() * .5 * (caught.size() == 1 ? 1 : SECONDARY))) peck(source, target);
            if (i % 2 == 0) for (LivingEntity target : caught) {
                Vector pull = eye.toVector().subtract(target.getLocation().toVector()).setY(0);
                if (target.isDead() || !target.getWorld().equals(eye.getWorld()) || pull.lengthSquared() > 25) continue;
                controls.push(target, pull.multiply(.28).add(way.clone().multiply(.35)).setY(.16));
            }
            if (i == steps - 1) { head.end(); drop(cast, caught); }
        });
        return true;
    }
    private void drop(Cast cast, Set<LivingEntity> caught) {
        for (LivingEntity target : caught) if (!target.isDead()) controls.push(target, new Vector(0, .75, 0));
        later(cast, BowVfx.Cyclone.FALL, () -> hitAll(cast, caught.stream().filter(t -> !t.isDead() && t.getWorld().equals(cast.origin.getWorld())).toList(), cast.power() * .5).forEach(target -> peck(cast.source, target)));
    }

    // ---- kick

    private boolean kick(Cast cast) {
        Player source = cast.source;
        show(cast, new WindVfx.Kick());
        later(cast, WindVfx.Kick.LAND, () -> {
            List<LivingEntity> met = within(cast);
            if (met.isEmpty()) { after(cast, targeting.aim(source, cast.value("range"))); return; }
            Vector way = Targeting.flat(source);
            for (LivingEntity target : hitAll(cast, met, cast.power() * FOOT)) peck(source, target);
            for (LivingEntity target : met) if (!target.isDead() && !controls.boss(target)) toss(cast, target, way, target.equals(met.getFirst()) ? 1 : SECONDARY);
            boolean stands = controls.boss(met.getFirst());
            if (stands) rush(cast, way.clone().multiply(-1), footing(source, way.clone().multiply(-1), cast.value("spring")), 5, null, null);
            later(cast, stands ? 7 : 3, () -> after(cast, met.getFirst()));
        });
        return true;
    }
    /** How far somebody can go this way, up to a distance, before the ground ends. Nobody looks where a spring back takes him. */
    private double footing(Player source, Vector way, double most) {
        double safe = 0;
        while (safe < most && targeting.ground(source.getLocation().add(way.clone().multiply(safe + .8)), 1, 3) != null) safe = Math.min(most, safe + .5);
        return safe;
    }
    /** Whom the leg reaches, the one under the crosshair first. */
    private List<LivingEntity> within(Cast cast) {
        double reach = cast.value("reach");
        List<LivingEntity> met = new ArrayList<>(targeting.cone(cast.source, cast.source.getEyeLocation(), Targeting.flat(cast.source), reach, 150));
        LivingEntity aimed = targeting.aim(cast.source, reach + .5);
        if (aimed != null && met.remove(aimed)) met.addFirst(aimed);
        return met;
    }
    private void after(Cast cast, LivingEntity kicked) {
        Player source = cast.source;
        LivingEntity target = kicked == null || kicked.isDead() || !kicked.isValid() ? targeting.aim(source, cast.value("range")) : kicked;
        Vector way = aim(source, target);
        Location from = string(source, way);
        arrow(cast, flock(cast, from), from, way.clone().multiply(2.1), cast.power() * (1 - FOOT), Dart.Kind.MAIN, target, .25, (int) (cast.value("range") / 2.1) + 2);
        accompany(source, target);
    }
    /** Carries somebody along by velocity, fast at first, so walls stop them as they stop everybody. The first gate on the way shoots them out again. */
    private void toss(Cast cast, LivingEntity body, Vector way, double share) {
        Anchor anchor = follow(cast, body, body.getHeight() * .5).turn(v(way));
        Thrown thrown = new Thrown(body, anchor, way, cast.value("back"));
        show(cast, body.getLocation(), way, new WindVfx.Thrown(anchor, body.getHeight()));
        carry(thrown, 0);
        every(cast, 1, 1, WATCHED, i -> {
            if (anchor.ended()) return;
            V here = v(Targeting.chest(body));
            if (!thrown.through) for (Gate gate : standing(cast.source)) {
                if (gate.cross(thrown.last, here) == null) continue;
                V out = here.sub(thrown.last);
                gate.passed(out);
                V line = gate.ring.normal().mul(out.dot(gate.ring.normal()) < 0 ? -1 : 1);
                thrown.through = true; thrown.begun = i + 1; thrown.distance = cast.value("through"); thrown.way = vector(line).setY(0).normalize();
                anchor.turn(v(thrown.way)); anchor.phase++;
                hit(cast, body, cast.power() * cast.value("bonus") * share);
                break;
            }
            thrown.last = here;
            int t = i + 1 - thrown.begun;
            if (t < THROW) carry(thrown, t); else if (t == THROW) anchor.end();
        });
    }
    private void carry(Thrown thrown, int t) {
        double pace = thrown.distance * 2 * (THROW - t) / (THROW * (THROW + 1.0)), free = targeting.reach(Targeting.chest(thrown.body), thrown.way, pace + 1) - thrown.body.getWidth() / 2 - .1;
        controls.push(thrown.body, thrown.way.clone().multiply(Math.clamp(free, 0, pace)).setY(t == 0 ? .3 : thrown.body.getVelocity().getY()));
    }

    // ---- the ball of wind

    private boolean vortex(Cast cast) {
        Player source = cast.source;
        Location eye = source.getEyeLocation();
        double range = cast.value("range");
        LivingEntity target = targeting.aim(source, range);
        Vector way = aim(source, target);
        double free = targeting.reach(eye, way, range);
        // In front of the enemy, so that every arrow at them goes through it.
        double ahead = target == null ? free - Whirl.RADIUS : Math.min(free - .5, Targeting.chest(target).distance(eye) - Whirl.RADIUS);
        Location at = eye.clone().add(way.multiply(Math.max(Math.min(3.2, free - .3), ahead)));
        Location floor = targeting.ground(at, 1, 3);
        if (floor != null) at.setY(Math.max(at.getY(), floor.getY() + 1.3));
        if (free < 1.5 || targeting.protectedAt(at)) return refuse(source, "這裡掛不住風。");
        int ticks = cast.ticks("seconds");
        whirls.of(source).forEach(whirls::remove);
        var item = whirls.add(cast, at, new Catch(new Whirl(v(at))), 1, ticks + Whirl.PULL + 4);
        item.data.whirl.anchor = item.anchor;
        show(cast, at, Targeting.flat(source), new WindVfx.Ball(item.data.whirl, ticks + Whirl.PULL + 30, cast.value("radius")));
        again(cast, ticks, () -> release(item));
        return true;
    }
    /** Every tick of a hanging whirl. Real arrows are led round by their velocity: they stay ordinary arrows all the time. */
    private void circle(Placed.Item<Catch> item) {
        Catch held = item.data; Whirl whirl = held.whirl;
        whirl.tick();
        for (int i = 0; i < held.arrows.size(); i++) if (held.arrows.get(i) instanceof Real real && flying(real)) {
            Vector step = vector(whirl.seat(i)).subtract(real.arrow.getLocation().toVector());
            real.arrow.setVelocity(step.length() > 1 ? step.normalize() : step);
        }
        if (now() - item.born >= item.cast.ticks("seconds")) release(item);
    }
    private static boolean flying(Real real) { return !real.arrow.isDead() && real.arrow.isValid() && !(real.arrow instanceof AbstractArrow arrow && arrow.isInBlock()); }
    private boolean caught(Flight flight, V to) {
        if (flight.loose) return false;
        for (var item : whirls.of(flight.cast.source)) {
            if (!item.data.whirl.takes(flight.last, to)) continue;
            flight.loose = true; flight.dart.taken = true;
            item.data.add(flight, flight.shot.velocity(), flight.kind);
            flight.shot.finish();
            filled(item);
            return true;
        }
        return false;
    }
    private void filled(Placed.Item<Catch> item) { if (item.data.arrows.size() >= Whirl.ROOM) release(item); }
    private void release(Placed.Item<Catch> item) {
        Cast cast = item.cast; Whirl whirl = item.data.whirl;
        if (whirl.letting || item.gone()) return;
        whirl.letting = true;
        close(cast);
        item.renew(now(), Whirl.PULL + 4);
        double radius = cast.value("radius");
        Location at = item.at.clone().subtract(0, .6, 0);
        every(cast, 1, 2, Whirl.PULL / 2, i -> {
            for (LivingEntity target : targeting.around(cast.source, at, radius, 4)) {
                Vector pull = at.toVector().subtract(target.getLocation().toVector()).setY(0);
                if (!controls.boss(target) && pull.lengthSquared() > .5) controls.push(target, pull.multiply(.3).setY(.12));
            }
        });
        later(cast, Whirl.PULL, () -> burst(item, at, radius));
    }
    private void burst(Placed.Item<Catch> item, Location at, double radius) {
        Cast cast = item.cast; Player source = cast.source; Catch held = item.data;
        List<LivingEntity> near = targeting.around(source, at, radius, 4);
        for (LivingEntity target : hitAll(cast, near, cast.power() * CALM * (1 + cast.value("more") * held.arrows.size()))) {
            peck(source, target);
            if (!controls.boss(target)) controls.push(target, new Vector(0, .75, 0));
        }
        near = near.stream().filter(target -> !target.isDead()).toList();
        for (int i = 0; i < held.arrows.size(); i++) fling(item, i, near.isEmpty() ? null : near.get(i % near.size()));
        whirls.remove(item);
    }
    /** An arrow leaves the whirl with the pace it came with. It keeps its strength and the gates it has seen. */
    private void fling(Placed.Item<Catch> item, int index, LivingEntity goal) {
        Vector old = item.data.speeds.get(index);
        V from = item.data.whirl.seat(index), way = goal == null ? v(old).unit() : v(Targeting.chest(goal)).sub(from).unit();
        if (item.data.arrows.get(index) instanceof Real real) {
            real.held = null; real.born = now(); real.goal = goal;
            if (flying(real)) real.arrow.setVelocity(vector(way.mul(Math.max(1, old.length()))));
            return;
        }
        Flight flight = (Flight) item.data.arrows.get(index);
        if (!alive(flight.cast)) return;
        Location start = place(flight.cast.source, from);
        flight.goal = goal; flight.turning = .35; flight.flock = flock(flight.cast, start);
        send(flight, start, vector(way.mul(Math.max(1.3, old.length()))), 16);
    }

    // ---- the two bows

    private boolean spirits(Cast cast) {
        Player source = cast.source;
        dismissSpirits(source.getUniqueId());
        int ticks = cast.ticks("seconds");
        Spirits made = new Spirits(cast, follow(cast, source, 0), v(Targeting.flat(source)), now(), ticks);
        spirits.put(source.getUniqueId(), made);
        show(cast, new WindVfx.Guardians(made.body, made.bows, ticks + 10));
        return true;
    }
    private void dismissSpirits(UUID owner) { Spirits old = spirits.remove(owner); if (old != null) old.end(); }
    /** The owner shoots, with whatever. The spirits shoot too, at the same enemy if one can be told. Their own arrows never come here. */
    private void accompany(Player source, LivingEntity target) {
        Spirits own = spirits.get(source.getUniqueId());
        if (own == null || now() < own.next) return;
        double range = own.cast.value("range");
        LivingEntity goal = target != null ? target : targeting.aim(source, range);
        if (goal == null) goal = targeting.cone(source, source.getEyeLocation(), source.getEyeLocation().getDirection(), range, 60).stream().findFirst().orElse(null);
        if (goal != null) round(own, goal);
    }
    private void round(Spirits own, LivingEntity target) {
        own.next = now() + Spirits.GAP; own.idle = now() + Spirits.IDLE;
        own.draw(target);
        station(own);
        for (int i = 0; i < 2; i++) {
            int bow = i;
            later(own.cast, Spirits.LOOSE[i], () -> {
                if (target.isDead() || !target.isValid()) return;
                Location from = place(own.cast.source, own.bows[bow].at());
                // Whatever is in the way of the bow is not in the way of its owner.
                if (!targeting.clear(own.cast.source.getEyeLocation(), from)) from = own.cast.source.getEyeLocation();
                Vector way = vector(own.way(bow, v(from)));
                arrow(own.cast, flock(own.cast, from), from, way.multiply(Spirits.SPEED), own.cast.power() * Spirits.ROUND / 2, Dart.Kind.SPIRIT, target, own.gate == null ? .25 : .03, 20);
            });
        }
    }
    /** Beside the nearest gate when it is close enough and can be shot through, on the side away from the enemy. */
    private void station(Spirits own) {
        Player source = own.cast.source;
        Location eye = source.getEyeLocation();
        own.gate = null;
        for (var item : gates.near(source, source.getLocation(), own.cast.value("near") + BowVfx.RADIUS)) {
            Ring ring = item.data.ring;
            V from = own.target != null && own.target.isValid() ? v(Targeting.chest(own.target)).mul(-1).add(ring.center().mul(2)) : v(eye);
            if (item.data.away || Math.hypot(item.at.getX() - eye.getX(), item.at.getZ() - eye.getZ()) > own.cast.value("near") || !targeting.clear(eye, item.at)) continue;
            own.gate = ring; own.side = from.sub(ring.center()).dot(ring.normal()) > 0 ? -1 : 1;
            return;
        }
    }
    private boolean guard(Spirits own) {
        Player source = own.cast.source;
        if (now() >= own.until || !alive(own.cast)) { own.end(); return false; }
        if (own.target != null && (own.target.isDead() || !own.target.isValid())) own.target = null;
        station(own);
        own.move(v(source.getLocation()), v(Targeting.flat(source)));
        if (now() >= own.idle) {
            LivingEntity near = targeting.around(source, source.getLocation(), own.cast.value("range"), 8).stream().findFirst().orElse(null);
            if (near == null) own.idle = now() + 10; else round(own, near);
        }
        return true;
    }

    // ---- arrows of enemies

    private void turnRound(Placed.Item<Gate> item) {
        Gate gate = item.data; Player source = item.owner();
        if (gate.turns <= 0 || gate.away) return;
        for (Incoming shot : incoming(source, place(source, gate.ring.center()), BowVfx.RADIUS + 3.5)) {
            V at = v(shot.at()), way = v(shot.velocity());
            V met = way.length() < .05 ? null : gate.ring.cross(at.sub(way), at.add(way));
            if (met == null || gate.turns <= 0) continue;
            shot.stop().run();
            gate.turns--; gate.passed(way.mul(-1));
            Location from = place(source, met);
            LivingEntity goal = shot.shooter() != null && !shot.shooter().isDead() ? shot.shooter() : targeting.cone(source, from, vector(way.mul(-1)), 24, 30).stream().findFirst().orElse(null);
            V back = goal == null ? way.mul(-1).unit() : v(Targeting.chest(goal)).sub(met).unit();
            Flight flight = arrow(item.cast, flock(item.cast, from), from, vector(back.mul(Math.clamp(way.length(), 1.4, 2.4))), passive(source, "bow_gate_turn", "share", 0), Dart.Kind.MAIN, goal, .3, 24);
            flight.splits = false; flight.crossed.add(gate);
        }
    }

    // ---- flight

    /** The flight this cast began, while it lasts. */
    private Sky sky(Cast cast) { Sky sky = skies.get(cast.source.getUniqueId()); return sky != null && sky.cast == cast ? sky : null; }
    private boolean ascend(Cast cast) {
        Player source = cast.source;
        int ticks = BowVfx.Vanes.UP + cast.ticks("seconds");
        Mode mode = enter(cast, ticks);
        Location at = source.getLocation();
        V look = v(source.getEyeLocation().getDirection());
        Sky sky = new Sky(cast, mode, new Anchor(v(at)).turn(v(Targeting.flat(source))));
        for (int i = 0; i < 2; i++) {
            Gate gate = sky.gates[i] = new Gate(ahead(source, look, i), look, BowVfx.Escort.WIDE[i]);
            sky.sight[i] = look; gate.anchor = new Anchor(gate.ring.center()).turn(look);
            show(cast, place(source, gate.ring.center()), vector(look), new BowVfx.Escort(gate.anchor, i));
        }
        show(cast, new BowVfx.Takeoff()); show(cast, new BowVfx.Vanes(sky.body));
        skies.put(source.getUniqueId(), sky);
        hub.flight().lend(source, name());
        sky.lift = now() + BowVfx.Vanes.LIFT; sky.next = now() + GAP;
        offer(sky);
        mode.each(age -> fly(sky, age)).onEnd(how -> land(sky, how));
        return true;
    }
    /** The key stays taken until the end, so nobody hears about a cooldown when they crouch for the dive and press it as well. */
    private void offer(Sky sky) { again(sky.cast, sky.mode.left(), () -> { dive(sky); if (!sky.mode.over()) offer(sky); }); }
    private static V ahead(Player source, V sight, int gate) { return v(source.getEyeLocation()).add(sight.mul(BowVfx.Escort.AHEAD[gate])); }
    /** A gate swings after the view, but never so late that a shot would miss it. */
    private static void follow(Sky sky, int gate, V look, double share) {
        V sight = sky.sight[gate].lerp(look, share).unit(), off = sight.sub(look);
        double most = .8 / BowVfx.Escort.AHEAD[gate];
        sky.sight[gate] = off.length() > most ? look.add(off.mul(most / off.length())).unit() : sight;
        sky.gates[gate].move(ahead(sky.cast.source, sky.sight[gate], gate), sky.sight[gate]);
        // A leap of the view is no movement: nothing is swept up by it.
        if (off.length() > most) sky.gates[gate].before = sky.gates[gate].ring;
    }
    private void fly(Sky sky, int age) {
        Player source = sky.cast.source;
        Location here = source.getLocation();
        V look = v(source.getEyeLocation().getDirection());
        if (sky.fall != null) look = v(sky.fall);
        for (int i = 0; i < 2; i++) follow(sky, i, look, i == 0 ? .6 : .42);
        sky.body.move(v(here)).turn(v(Targeting.flat(source)));
        sky.sent.removeIf(flight -> flight.shot.finished());
        if (sky.fall != null) fall(sky); else hover(sky, age, here);
        sky.before = here;
    }
    private void hover(Sky sky, int age, Location here) {
        Player source = sky.cast.source;
        if (now() >= sky.lift) {
            // The client stops flying as soon as it stands on something. Under a low roof there is nothing to rise into, so nobody is thrown against it.
            if (source.isOnGround()) {
                double room = targeting.reach(source.getEyeLocation(), new Vector(0, 1, 0), 6) - .3;
                boolean start = age <= BowVfx.Vanes.UP;
                if (!source.isFlying() && room >= 1 && (start || !source.isSneaking())) {
                    source.setVelocity(source.getVelocity().setY(Math.min(start ? .92 : .6, Math.sqrt(.15 * room))));
                    sky.lift = now() + (start ? BowVfx.Vanes.UP - BowVfx.Vanes.LIFT : 4);
                } else sky.lift = now() + 5;
            } else if (!source.isFlying()) source.setFlying(true);
        }
        if (!source.isFlying()) return;
        double most = sky.cast.value("height"), high = height(here, most + 8) - most;
        // Pushed with the speed the player really has, or flying along the limit would stutter.
        if (high > .2 && age % 2 == 0) source.setVelocity(here.toVector().subtract(sky.before.toVector()).setY(-Math.min(.45, .12 + high * .16)));
    }
    /** Water counts as ground here. */
    private static double height(Location feet, double most) {
        var ray = feet.getWorld().rayTraceBlocks(feet, new Vector(0, -1, 0), most, org.bukkit.FluidCollisionMode.ALWAYS, true);
        return ray == null ? most : feet.getY() - ray.getHitPosition().getY();
    }
    /** One wind arrow at the crosshair, without touching the bow. */
    private void gale(Player source) {
        Sky sky = skies.get(source.getUniqueId());
        if (sky == null || sky.fall != null || now() < sky.next) return;
        sky.next = now() + GAP;
        Cast cast = sky.cast;
        double range = cast.value("range");
        LivingEntity target = targeting.aim(source, range);
        Vector way = aim(source, target);
        Location from = string(source, way);
        // Whoever turns and shoots in the same moment finds the gates in front of the arrow already.
        V look = v(source.getEyeLocation().getDirection());
        for (int i = 0; i < 2; i++) follow(sky, i, look, 0);
        double volley = cast.power() * GALES * GAP / cast.ticks("seconds");
        Flight flight = arrow(cast, flock(cast, from), from, way.multiply(GALE), volley / (1 + RUSH) / (1 + 2 * GALE_SIDE), Dart.Kind.GALE, target, .15, (int) (range / GALE) + 2);
        flight.side = GALE_SIDE;
        accompany(source, target);
    }
    /** Down to where the player looks, never flatter than the wind can fall. */
    private void dive(Sky sky) {
        if (sky.fall != null || sky.mode.age() < BowVfx.Vanes.UP) return;
        Vector look = sky.cast.source.getEyeLocation().getDirection();
        sky.fall = look.setY(Math.min(look.getY(), -.6)).normalize();
        sky.mode.extend(Math.max(0, DIVE_MOST + 2 - sky.mode.left()));
        sky.body.phase = 1;
        sky.cast.source.setFlying(false);
    }
    private void fall(Sky sky) {
        Player source = sky.cast.source;
        int t = sky.fallen++;
        if (t > BowVfx.Vanes.TUCK && down(source) || t >= DIVE_MOST) { sky.mode.stop(); return; }
        if (source.isFlying()) source.setFlying(false);
        source.setVelocity(t < BowVfx.Vanes.TUCK ? new Vector(0, .12, 0) : sky.fall.clone().multiply(DIVE));
    }
    private static boolean down(Player source) { return source.isOnGround() || source.isInWater(); }
    private void land(Sky sky, Mode.End how) {
        Cast cast = sky.cast; Player source = cast.source;
        skies.remove(source.getUniqueId());
        close(cast);
        boolean dived = sky.fall != null && down(source);
        if (dived) sky.body.phase = 2;
        sky.body.end();
        for (Gate gate : sky.gates) gate.anchor.end();
        hub.flight().end(source, name());
        if (how == Mode.End.BROKEN) return;
        turn(sky);
        if (!dived) return;
        source.setVelocity(new Vector()); source.setFallDistance(0);
        Location at = source.getLocation();
        double radius = cast.value("radius");
        show(cast, at, Targeting.flat(source), new BowVfx.Landing(radius));
        for (LivingEntity target : hitAll(cast, targeting.around(source, at, radius, 3), cast.power() * GUSTED)) { shove(cast, target, at, .3, .6); peck(source, target); }
    }
    /** Everything still in the air turns round to the enemy that was hit last. */
    private void turn(Sky sky) {
        LivingEntity goal = sky.last;
        if (goal == null || goal.isDead() || !goal.isValid()) return;
        for (Flight flight : sky.sent) {
            if (flight.shot.finished()) continue;
            V way = v(Targeting.chest(goal)).sub(v(flight.shot.at())).unit().add(new V(0, .35, 0)).unit();
            flight.goal = goal; flight.turning = .2; flight.dart.level++;
            flight.shot.forgetHits();
            flight.shot.homing(goal, .2).life(24).velocity(vector(way.mul(GALE)));
        }
    }

    // ---- real arrows

    @Override public void shot(Player source, Projectile projectile) {
        if (!invested(source) || !(projectile instanceof AbstractArrow) || projectile.getVelocity().lengthSquared() < .04) return;
        touch(source);
        List<Real> own = arrows.computeIfAbsent(source.getUniqueId(), id -> new ArrayList<>());
        while (own.size() >= REAL_LIMIT) drop(own.removeFirst());
        Real real = new Real(projectile, proc(source, null), now());
        own.add(real);
        gale(source); accompany(source, null);
        if (calm(source)) change(real, projectile.getLocation(), projectile.getVelocity());
    }
    private void drop(Real real) { if (real.dart != null) real.dart.anchor.end(); }
    /** True when this arrow needs no more attention. */
    private boolean watch(Player source, Real real) {
        Projectile arrow = real.arrow;
        Location here = arrow.getLocation();
        if (!here.getWorld().equals(source.getWorld()) || !alive(real.cast)) return true;
        boolean over = arrow.isDead() || !arrow.isValid() || arrow instanceof AbstractArrow stuck && stuck.isInBlock() || now() - real.born > REAL_LIFE && real.held == null;
        if (real.held != null) { real.last = v(here); return over; }
        Vector speed = arrow.getVelocity();
        V to = v(here);
        if (to.sub(real.last).length() > 1e-4) for (Gate gate : standing(source)) {
            V at = real.crossed.contains(gate) ? null : gate.cross(real.last, to);
            if (at == null) continue;
            real.crossed.add(gate); gate.passed(to.sub(real.last));
            change(real, place(source, at), speed.lengthSquared() > .04 ? speed : vector(to.sub(real.last)));
            speed = arrow.getVelocity();
        }
        if (!over && !real.loose) for (var item : whirls.of(source)) if (item.data.whirl.takes(real.last, to)) {
            real.loose = true; real.held = item.data; real.last = to;
            if (real.dart != null) { real.dart.taken = true; drop(real); real.dart = null; }
            item.data.add(real, speed, Dart.Kind.REAL);
            filled(item);
            return false;
        }
        real.last = to;
        if (real.struck != null) { if (real.passed > 0) wake(source, real.struck); real.struck = null; }
        if (real.dart != null && speed.lengthSquared() > .04) real.dart.anchor.move(to).turn(v(speed));
        if (over) return true;
        LivingEntity goal = prey(source) != null ? prey(source) : real.goal;
        double pace = speed.length();
        if (goal != null && !goal.isDead() && goal.getWorld().equals(here.getWorld()) && pace > .3) {
            Vector wish = Targeting.chest(goal).toVector().subtract(here.toVector());
            // An arrow that is already past its target flies on.
            if (wish.lengthSquared() > .5 && wish.length() < 30 && wish.normalize().dot(speed.clone().normalize()) > .1)
                arrow.setVelocity(speed.normalize().multiply(1 - BEND).add(wish.multiply(BEND)).normalize().multiply(pace));
        }
        return false;
    }
    /** The arrow itself keeps its ordinary damage; only small wind arrows are added. */
    private void change(Real real, Location at, Vector speed) {
        Player source = real.cast.source;
        real.passed++;
        Flock flock = flock(real.cast, at);
        if (real.dart == null) flock.add(real.dart = new Dart(Dart.Kind.REAL, new Anchor(v(real.arrow.getLocation())).turn(v(speed)), 1.6));
        real.dart.level = real.passed;
        List<LivingEntity> found = ahead(source, at, speed);
        if (real.passed == 1) {
            if (!found.isEmpty()) real.goal = found.getFirst();
            split(real.cast, flock, at, speed, REAL_SIDE, real.goal, found, 1, real.crossed);
        } else if (real.passed == 2) {
            Flight wind = arrow(real.cast, flock, at, speed.clone().normalize().multiply(2.4), REAL_RUSH, Dart.Kind.SIDE, real.goal, BEND, 12);
            wind.splits = false; wind.piercing = true; wind.passed = 2; wind.dart.level = 2; wind.crossed.addAll(real.crossed);
            if (speed.length() < 3.5) real.arrow.setVelocity(speed.clone().multiply(1.4));
        }
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) { 
        if (!invested(source)) return;
        touch(source); peck(source, target);
        // The arrow that struck lies near by. Its last gate may not be counted yet, so the rest waits for its watch.
        arrows.getOrDefault(source.getUniqueId(), List.of()).stream().filter(real -> real.struck == null && real.arrow.getWorld().equals(target.getWorld()) && real.arrow.getLocation().distance(target.getLocation()) < 8)
                .min(Comparator.comparingDouble(real -> real.arrow.getLocation().distance(target.getLocation()))).ifPresent(real -> real.struck = target);
    }
    @Override public void swung(Player source) { touch(source); gale(source); }
    @Override public void crouched(Player source, boolean down) {
        Sky sky = skies.get(source.getUniqueId());
        if (down && sky != null) dive(sky);
    }
    /** Notes that the player is fighting; only then standing still is worth watching. */
    private void touch(Player source) {
        if (!knows(source, "bow_calm")) return;
        Calm calm = calms.computeIfAbsent(source.getUniqueId(), id -> { Calm made = new Calm(); made.source = source; made.at = source.getLocation(); made.since = now(); return made; });
        calm.seen = now();
    }
    private boolean calm(Player source) {
        touch(source);
        Calm calm = calms.get(source.getUniqueId());
        if (calm == null) return false;
        boolean ready = calm.sign != null && !calm.sign.ended();
        if (ready) calm.sign.end();
        calm.sign = null; calm.since = now();
        return ready;
    }
    private void breathe(Player source, Calm calm) {
        Location here = source.getLocation();
        if (!here.getWorld().equals(calm.at.getWorld()) || here.distanceSquared(calm.at) > .04) { calm.at = here; calm.since = now(); }
        if (calm.sign != null && calm.sign.ended()) { calm.sign = null; calm.since = now(); }
        if (calm.sign != null || now() - calm.since < passive(source, "bow_calm", "still", 99) * 20) return;
        Cast cast = proc(source, "bow_calm");
        calm.sign = follow(cast, source, 0);
        show(cast, new BowVfx.Breath(calm.sign, 1200), VisualStage.STATUS);
    }
    private void show(Cast cast, VfxRuntime.Effect effect, int priority) { show(cast, cast.source.getLocation(), Targeting.flat(cast.source), effect, priority); }

    @Override public String gauge(Player player) {
        List<String> parts = new ArrayList<>();
        Sky sky = skies.get(player.getUniqueId());
        if (sky != null) parts.add(sky.mode.bar("§f§l御風"));
        int standing = gates.of(player).size();
        if (standing > 0) parts.add("§f風門 " + standing);
        var hanging = whirls.of(player);
        if (!hanging.isEmpty()) parts.add("§a懸風 " + hanging.getFirst().data.arrows.size() + "/" + Whirl.ROOM);
        Spirits bows = spirits.get(player.getUniqueId());
        if (bows != null) parts.add("§a弓靈 " + Math.max(0, (bows.until - now() + 19) / 20));
        Hawk hawk = hawks.get(player.getUniqueId());
        if (hawk != null) parts.add("§b風鷹 " + hawk.left);
        Calm calm = calms.get(player.getUniqueId());
        if (calm != null && calm.sign != null) parts.add("§e屏息");
        return parts.isEmpty() ? null : String.join(" ", parts);
    }
    @Override protected void onTick(long now) {
        for (var entry : List.copyOf(arrows.entrySet())) {
            entry.getValue().removeIf(real -> { if (!watch(real.cast.source, real)) return false; drop(real); return true; });
            if (entry.getValue().isEmpty()) arrows.remove(entry.getKey());
        }
        spirits.values().removeIf(own -> !guard(own));
        hawks.values().removeIf(hawk -> { if (hawk.until > now && !hawk.target.isDead() && hawk.target.isValid() && alive(hawk.cast)) return false; hawk.anchor.end(); return true; });
        calms.entrySet().removeIf(entry -> {
            Player source = entry.getValue().source;
            if (source.isOnline() && now - entry.getValue().seen < 600) { breathe(source, entry.getValue()); return false; }
            if (entry.getValue().sign != null) entry.getValue().sign.end();
            return true;
        });
    }
    private void forgetAll(UUID id) {
        List<Real> own = arrows.remove(id); if (own != null) own.forEach(this::drop);
        Hawk hawk = hawks.remove(id); if (hawk != null) hawk.anchor.end();
        Calm calm = calms.remove(id); if (calm != null && calm.sign != null) calm.sign.end();
        flocks.remove(id); dismissSpirits(id);
    }
    @Override protected void onCancel(Player player) { forgetAll(player.getUniqueId()); }
    @Override protected void onForget(LivingEntity target) { hawks.values().removeIf(hawk -> { if (!hawk.target.equals(target)) return false; hawk.anchor.end(); return true; }); }
    @Override protected void onClear() { for (var map : List.of(arrows, hawks, calms, flocks, spirits)) for (UUID id : List.copyOf(map.keySet())) forgetAll(id); }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) { return BowStage.preview(skill); }
}
