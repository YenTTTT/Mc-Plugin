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
        Gate(V center, V normal, double radius) { ring = before = new Ring(center, normal, radius); }
        void move(V center, V normal) { before = ring; ring = new Ring(center, normal, ring.radius()); anchor.move(center).turn(normal); }
        V cross(V from, V to) { return ring.cross(before, from, to); }
        void passed(V way) { if (anchor == null) return; anchor.value = way.dot(ring.normal()) < 0 ? -1 : 1; anchor.phase++; }
    }
    /** An arrow of the branch on its way. */
    private static final class Flight {
        final Cast cast; final Flock flock; Shot shot; Dart dart; double k; int passed, met; boolean splits = true, piercing; V last; LivingEntity goal; double turning, side = SIDE;
        final Set<Gate> crossed = Collections.newSetFromMap(new IdentityHashMap<>());
        java.util.function.Consumer<LivingEntity> first = target -> {};
        Flight(Cast cast, Flock flock, double k) { this.cast = cast; this.flock = flock; this.k = k; }
    }
    /** A real arrow of a real bow. The server moves it, this only watches and bends it. */
    private static final class Real {
        final Projectile arrow; final Cast cast; final long born; V last; int passed; LivingEntity goal, struck; Dart dart;
        final Set<Gate> crossed = Collections.newSetFromMap(new IdentityHashMap<>());
        Real(Projectile arrow, Cast cast, long born) { this.arrow = arrow; this.cast = cast; this.born = born; last = v(arrow.getLocation()); }
    }
    private static final class Hawk { final Cast cast; final LivingEntity target; final Anchor anchor; final long until; int left; long next; Hawk(Cast cast, LivingEntity target, Anchor anchor, long until, int left) { this.cast = cast; this.target = target; this.anchor = anchor; this.until = until; this.left = left; } }
    /** Somebody the wind carries: the two gates that travel along, and the arrows sent so far. */
    private static final class Sky {
        final Cast cast; final Mode mode; final Anchor body; final Gate[] gates = new Gate[2]; final V[] sight = new V[2]; final List<Flight> sent = new ArrayList<>();
        long next, lift; Location before; LivingEntity last; Vector fall; int fallen;
        Sky(Cast cast, Mode mode, Anchor body) { this.cast = cast; this.mode = mode; this.body = body; before = cast.origin; }
    }
    private static final class Calm { Player source; Location at; long since, seen; Anchor sign; }

    private final Placed<Gate> gates = placed();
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
        ultimate("bow_ascend", this::ascend).value("seconds", 4, 12).value("height", 3, 12).value("range", 8, 28).value("radius", 2, 6);
        passive("bow_gates").value("extra", 0, 2).value("radius", 1, 5);
        passive("bow_wake").value("slow", 0, .5).value("time", .5, 5);
        passive("bow_calm").value("still", 1, 5);
    }

    // ---- gates

    private static Location place(Player source, V at) { return new Location(source.getWorld(), at.x(), at.y(), at.z()); }
    private static Vector vector(V v) { return new Vector(v.x(), v.y(), v.z()); }
    /** Stands a gate in the air, its lower edge above the floor. One that stands too close already gives way. */
    private Gate open(Cast cast, Location center, Vector facing, double gust) {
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
        gate.anchor.turn(v(normal));
        show(cast, at, normal, new BowVfx.Gate(gate.anchor, GATE_TICKS + 120, gust), VisualStage.STATUS);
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
        Flight flight = new Flight(cast, flock, k);
        flight.last = v(from); flight.goal = goal; flight.turning = turning;
        flight.shot = shoot(cast, from, velocity).thickness(kind == Dart.Kind.HEAVY ? .7 : .5).life(life);
        flight.dart = new Dart(kind, flight.shot.anchor, velocity.length());
        LivingEntity prey = prey(cast.source);
        if (prey != null && (goal == null || kind == Dart.Kind.SIDE) && prey.getLocation().distance(from) < 30) { flight.goal = prey; flight.turning = Math.max(turning, BEND); }
        if (flight.goal != null) flight.shot.homing(flight.goal, flight.turning);
        flight.shot.onStep(shot -> {
            through(flight, v(shot.at()));
            flight.last = v(shot.at());
            // It turns harder the longer it flies, and goes straight in when the next step can reach: no arrow circles its target.
            if (flight.goal == null) return;
            flight.turning += flight.passed > 0 ? .07 : .035;
            boolean close = Targeting.chest(flight.goal).distance(shot.at()) <= shot.velocity().length() * 1.5;
            shot.homing(flight.goal, close ? 1 : Math.min(.85, flight.turning));
        }).onHit((shot, met) -> {
            // A gate right in front of the target counts, although both are passed in the same tick.
            V way = v(shot.velocity()).unit();
            through(flight, flight.last.add(way.mul(Math.max(0, v(shot.at()).sub(flight.last).dot(way)))));
            strike(flight, met);
            if (flight.piercing) { flight.goal = null; shot.homing(met, 0); return false; }
            flight.dart.struck = true;
            return true;
        });
        if (launch(flight.shot)) {
            flock.add(flight.dart);
            Sky sky = sky(cast);
            if (sky != null) sky.sent.add(flight);
        }
        return flight;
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
        });
        return true;
    }
    private boolean gate(Cast cast) {
        Location eye = cast.source.getEyeLocation();
        Vector look = eye.getDirection();
        double free = targeting.reach(eye, look, cast.value("ahead"));
        // Looking at the floor is no wall: the gate is lifted until it stands on it.
        if (free < 1.6 && look.getY() > -.4) return refuse(cast.source, "前面沒有空間可以立門。");
        Location at = eye.clone().add(look.clone().multiply(Math.max(1.6, free - .1)));
        Gate gate = open(cast, at, look, cast.value("gust"));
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
            flight.first = met -> flight.crossed.add(leave(cast, from, way, Targeting.chest(met).distance(from) - 3));
            flight.shot.onWall(at -> { if (flight.met == 0) leave(cast, from, way, at.distance(from) - 1); }).onEnd(at -> { if (flight.met == 0) leave(cast, from, way, at.distance(from)); });
            if (calm(cast.source)) change(flight, from);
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
        show(cast, at, facing, new BowVfx.Rain(radius, lens != null, height));
        every(cast, BowVfx.Rain.FIRST, BowVfx.Rain.BEAT, BowVfx.Rain.WAVES, i -> {
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, radius, 4), cast.power() / BowVfx.Rain.WAVES * (lens == null ? 1 : 1 + cast.value("lens")))) {
                if (lens != null) controls.slow(cast.source, target, cast.value("slow"), 20);
                peck(cast.source, target);
            }
        });
        return true;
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
            if (i == stay + 11) { gate.move(home.center(), home.normal()); gate.before = home; gate.away = false; }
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
        gale(source);
        if (calm(source)) change(real, projectile.getLocation(), projectile.getVelocity());
    }
    private void drop(Real real) { if (real.dart != null) real.dart.anchor.end(); }
    /** True when this arrow needs no more attention. */
    private boolean watch(Player source, Real real) {
        Projectile arrow = real.arrow;
        Location here = arrow.getLocation();
        if (!here.getWorld().equals(source.getWorld()) || !alive(real.cast)) return true;
        boolean over = arrow.isDead() || !arrow.isValid() || arrow instanceof AbstractArrow stuck && stuck.isInBlock() || now() - real.born > REAL_LIFE;
        Vector speed = arrow.getVelocity();
        V to = v(here);
        if (to.sub(real.last).length() > 1e-4) for (Gate gate : standing(source)) {
            V at = real.crossed.contains(gate) ? null : gate.cross(real.last, to);
            if (at == null) continue;
            real.crossed.add(gate); gate.passed(to.sub(real.last));
            change(real, place(source, at), speed.lengthSquared() > .04 ? speed : vector(to.sub(real.last)));
            speed = arrow.getVelocity();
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
        flocks.remove(id);
    }
    @Override protected void onCancel(Player player) { forgetAll(player.getUniqueId()); }
    @Override protected void onForget(LivingEntity target) { hawks.values().removeIf(hawk -> { if (!hawk.target.equals(target)) return false; hawk.anchor.end(); return true; }); }
    @Override protected void onClear() { for (var map : List.of(arrows, hawks, calms, flocks)) for (UUID id : List.copyOf(map.keySet())) forgetAll(id); }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) { return BowStage.preview(skill); }
}
