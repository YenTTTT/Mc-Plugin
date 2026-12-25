package com.customrpg.talents.series.tech;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.series.tech.Rig.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import org.bukkit.Location;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * A field engineer. Skills put up machines, machines close to each other are wired together, and a wired machine
 * works faster. The rifle overclocks the grid, the drone drags its cable through the enemy, the hook throws one
 * across the field, and the overload spends everything that was built. At last the engineer becomes a machine.
 */
public final class TechSeries extends SeriesRuntime {
    static final double CABLE = 8;
    private static final double LINK = .12, SHOCK = .06, TRIGGER = 2.2, SENSE = 6, GUN_WIDTH = 1.3, GUN_SPLASH = 3;
    private static final int BASE = 4, SNAP = 26, TURRET_EVERY = 14, DRONE_EVERY = 20, SHIELD_EVERY = 60;
    /** What the walker is worth, in shares of the ultimate's power: the gun over the whole time, the others for each use against one enemy. */
    private static final double MOW = .38, STAMP = .05, SALVO = .06, DRILL = .06, SPARK = .04, FLAME = .08, BLAST = .25, LIMIT = 1.5;
    private static final int MOW_EVERY = 5, ROCKETS = 6;
    private static final String MECH = "tech_mech";
    /** The hook: how fast it flies, how fast it pulls, and the shares of its power for the catch and the arrival. */
    private static final double HOOK_SPEED = 2.4, PULL_SPEED = 1.5, CATCH = .35, CRASH = .45, HEAVY = 3;

    /** The cables of one player, and who was shocked when. */
    private static final class Grid {
        Player owner; final Wires wires = new Wires(); final Map<UUID, Long> shocked = new HashMap<>(); int largest = 1; boolean stale = true, shown;
        Grid(Player owner) { this.owner = owner; }
    }
    private record Focus(LivingEntity target, long until) {}
    private final Placed<Rig> machines = this.<Rig>placed().onTick(this::run).onExpire(this::scrap);
    private final Map<UUID, Grid> grids = new HashMap<>();
    private final Map<UUID, Focus> focus = new HashMap<>();
    /** Who sits in a walker. */
    private final Map<UUID, Placed.Item<Rig>> pilots = new HashMap<>();

    public TechSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.TECH);
        active("tech_turret", this::turret).value("range", 4, 20).value("reach", 4, 20).value("life", 4, 30);
        active("tech_gun", this::gun).value("range", 8, 30).value("boost", 1, 10).value("speed", 0, 1);
        active("tech_overload", this::overload).value("chain", 0, .3).value("radius", 1, 6);
        active("tech_hook", this::hook).value("range", 8, 24).value("life", 2, 10);
        active("tech_mine", this::mine).value("radius", 2.4, 5).value("life", 4, 40);
        active("tech_shield", this::dome).value("radius", 2, 6).value("guard", 0, .15).value("more", 0, .06).value("cut", 0, .2).value("life", 3, 14);
        active("tech_drone", this::drone).value("reach", 4, 20).value("life", 4, 30);
        ultimate(MECH, this::mech).value("life", 6, 16).value("reach", 8, 24).value("cut", 0, .4).value("guard", 0, .3);
        passive("tech_rack").value("slots", 0, 2).value("life", 0, .3);
        passive("tech_voltage").value("bonus", 0, 1.5).value("slow", 0, .5).value("expose", 0, .15);
        passive("tech_scrap").value("mana", 0, 8).value("seconds", 0, 2);
    }

    // ---- building

    private int most(Player source) { return BASE + (int) passive(source, "tech_rack", "slots", 0); }
    /** The machines a player has put up. The walker they sit in is no such thing: it neither takes a place nor explodes with the others. */
    private List<Placed.Item<Rig>> built(Player owner) { return machines.of(owner).stream().filter(item -> item.data.kind != Kind.WALKER).toList(); }
    private static V hand(Player source) { return v(source.getLocation().add(Targeting.flat(source).multiply(.5)).add(0, 1.1, 0)); }
    /** Where the crosshair points, or a few steps ahead when that is the sky or too far. */
    private Location site(Cast cast, double range) {
        Location at = targeting.aimGround(cast.source, range);
        if (at != null) {
            // Aimed at an enemy: it goes up in front of them, not inside them.
            LivingEntity enemy = targeting.aim(cast.source, range);
            if (enemy == null) return at;
            Vector back = cast.origin.toVector().subtract(at.toVector()).setY(0);
            Location before = back.length() < 1.2 ? null : targeting.ground(at.clone().add(back.normalize().multiply(Math.min(back.length(), 1.4 + enemy.getWidth() / 2))));
            return before != null && Math.abs(before.getY() - at.getY()) < 1.5 ? before : at;
        }
        Vector ahead = Targeting.flat(cast.source);
        double free = Math.max(0, targeting.reach(cast.source.getEyeLocation(), ahead, 4) - .6);
        Location near = targeting.ground(cast.origin.clone().add(ahead.multiply(free)));
        return near == null || targeting.protectedAt(near) ? null : near;
    }
    private void build(Cast cast, Location at, Kind kind, double radius, V from) {
        Player owner = cast.source;
        List<Placed.Item<Rig>> own = new ArrayList<>(built(owner));
        if (kind == Kind.DRONE) own.removeIf(old -> { if (old.data.kind != Kind.DRONE) return false; machines.remove(old); scrap(old); return true; });
        while (own.size() >= most(owner)) { Placed.Item<Rig> old = own.removeFirst(); machines.remove(old); scrap(old); }
        int life = (int) (cast.ticks("life") * (1 + passive(owner, "tech_rack", "life", 0))) + kind.ready;
        Placed.Item<Rig> made = machines.add(cast, at, new Rig(kind, from, radius, null), Integer.MAX_VALUE, life);
        made.data.anchor = made.anchor.turn(v(Targeting.flat(owner)));
        Grid grid = grids.computeIfAbsent(owner.getUniqueId(), id -> new Grid(owner));
        grid.owner = owner; grid.stale = true;
        // The overload may keep a machine a little longer than its time.
        show(cast, at, Targeting.flat(owner), TechVfx.machine(made.data, life + 100));
    }
    private boolean turret(Cast cast) {
        Location at = site(cast, cast.value("range"));
        if (at == null) return noGround(cast.source);
        build(cast, at, Kind.TURRET, 0, hand(cast.source));
        return true;
    }
    private boolean dome(Cast cast) {
        Location at = targeting.ground(cast.origin);
        if (at == null) return refuse(cast.source, "要站在地面上才能架設。");
        build(cast, at, Kind.SHIELD, cast.value("radius"), hand(cast.source));
        return true;
    }
    private boolean drone(Cast cast) {
        build(cast, cast.source.getLocation().add(0, 1.2, 0), Kind.DRONE, 0, hand(cast.source));
        return true;
    }
    private boolean mine(Cast cast) {
        Location eye = cast.source.getEyeLocation();
        Vector aim = eye.getDirection();
        Shot shot = shoot(cast, eye.clone().add(aim.clone().multiply(.5)).subtract(0, .2, 0), aim.clone().multiply(.75).add(new Vector(0, .16, 0))).gravity(.055).thickness(.3).life(40);
        java.util.function.Consumer<Location> land = at -> {
            Location floor = targeting.ground(at);
            if (floor == null) floor = targeting.ground(cast.source.getLocation());
            if (floor != null && !targeting.protectedAt(floor)) build(cast, floor, Kind.MINE, cast.value("radius"), v(at));
        };
        shot.onHit((flying, met) -> { land.accept(flying.at().subtract(flying.velocity().normalize().multiply(met.getWidth() / 2 + .3))); return true; }).onWall(land).onEnd(land);
        return launch(shot, new TechVfx.Toss(shot.anchor));
    }
    /** Parts of a machine that has served are worth something. */
    private void scrap(Placed.Item<Rig> item) {
        Player owner = item.owner();
        if (!knows(owner, "tech_scrap")) return;
        item.data.refund = v(owner.getLocation().add(0, 1, 0));
        // A machine replaced by a new one is scrapped in the middle of the cast, before that has been paid for and cools down.
        later(item.cast, 1, () -> {
            mana(owner, passive(owner, "tech_scrap", "mana", 0));
            hasten(owner, item.cast.skill, passive(owner, "tech_scrap", "seconds", 0));
        });
    }

    // ---- what machines do

    private static double boost(Rig rig) { return 1 + LINK * (rig.grid - 1); }
    private void run(Placed.Item<Rig> item) {
        Rig rig = item.data; Cast cast = item.cast; Player owner = item.owner();
        rig.age++;
        rig.hot = rig.hotUntil > now();
        if (rig.kind == Kind.DRONE) { if (rig.critical) ram(item, owner); else hover(item, owner); }
        if (!rig.ready() || rig.critical) return;
        if (rig.age == rig.kind.ready) stale(owner);
        double rate = boost(rig) * (rig.hot ? 1 + passive(owner, "tech_gun", "speed", 0) : 1);
        switch (rig.kind) {
            case TURRET -> { if (aimed(item, cast.value("reach"), rate / TURRET_EVERY)) shootAt(item, cast.power() / (cast.ticks("life") / (double) TURRET_EVERY)); }
            case DRONE -> { if (aimed(item, cast.value("reach"), rate / DRONE_EVERY)) shootAt(item, cast.power() / (cast.ticks("life") / (double) DRONE_EVERY)); }
            case MINE -> lurk(item, cast, owner);
            case SHIELD -> project(item, cast, owner, rate);
            // Its pilot moves it and pulls the trigger.
            case WALKER, PEG -> {}
        }
    }
    /** Follows the shoulder of its owner, a little ahead so that they see it at the edge of their view. */
    private void hover(Placed.Item<Rig> item, Player owner) {
        Vector ahead = Targeting.flat(owner), right = new Vector(-ahead.getZ(), 0, ahead.getX());
        Location goal = owner.getLocation().add(right.multiply(1.35)).add(ahead.multiply(.9)).add(0, 2.05, 0);
        item.at.add(goal.toVector().subtract(item.at.toVector()).multiply(.28));
        item.anchor.move(v(item.at)).turn(v(Targeting.flat(owner)));
        Focus mark = focus.get(owner.getUniqueId());
        boolean locked = mark != null && mark.until > now() && !mark.target.isDead() && mark.target.getWorld().equals(item.at.getWorld())
                && mark.target.getLocation().distance(item.at) <= item.cast.value("reach") + 2;
        item.data.locked = locked ? v(mark.target.getLocation()) : null;
        if (locked) item.data.lockedHeight = mark.target.getHeight();
    }
    /** An overloaded drone does not wait at the shoulder: it throws itself at the enemy, or flies ahead when there is none. */
    private void ram(Placed.Item<Rig> item, Player owner) {
        List<LivingEntity> near = preferred(owner, targeting.around(owner, item.at.clone().subtract(0, .5, 0), item.cast.value("reach"), 8));
        Vector way = near.isEmpty() ? Targeting.flat(owner).multiply(.5) : Targeting.chest(near.getFirst()).toVector().subtract(item.at.toVector());
        if (way.length() > .85) way.normalize().multiply(.85);
        if (near.isEmpty() && targeting.reach(item.at, way, way.length() + .4) < way.length() + .39) return;
        item.at.add(way);
        item.anchor.move(v(item.at));
        item.data.look = near.isEmpty() ? null : v(Targeting.chest(near.getFirst()));
    }
    /** The enemy its owner fights comes first, then the nearest. */
    private List<LivingEntity> preferred(Player owner, List<LivingEntity> near) {
        Focus mark = focus.get(owner.getUniqueId());
        if (mark == null || mark.until <= now() || near.isEmpty() || near.getFirst().equals(mark.target) || !near.contains(mark.target)) return near;
        List<LivingEntity> sorted = new ArrayList<>(near);
        sorted.remove(mark.target); sorted.addFirst(mark.target);
        return sorted;
    }
    /** Looks for a target and loads. True when a shot is ready and there is something to shoot at. */
    private boolean aimed(Placed.Item<Rig> item, double reach, double step) {
        Rig rig = item.data;
        rig.charge = Math.min(1.5, rig.charge + step);
        // Searching is cheap but not free, so a machine looks around only when it is about to fire.
        if (rig.charge < .6 || rig.age % 2 != 0) return false;
        Location from = item.at.clone().add(0, rig.kind == Kind.DRONE ? -.5 : .35, 0);
        List<LivingEntity> near = preferred(item.owner(), targeting.around(item.owner(), from, reach, 8));
        if (near.isEmpty()) { rig.look = null; return false; }
        rig.look = v(Targeting.chest(near.getFirst()));
        return rig.charge >= 1;
    }
    private void shootAt(Placed.Item<Rig> item, double k) {
        Location from = item.at.clone().add(0, item.data.kind == Kind.DRONE ? -.5 : .35, 0);
        List<LivingEntity> near = preferred(item.owner(), targeting.around(item.owner(), from, item.cast.value("reach"), 8));
        if (near.isEmpty()) return;
        item.data.charge -= 1;
        item.data.fire(List.of(v(Targeting.chest(near.getFirst()))));
        hit(item.cast, near.getFirst(), k);
    }
    private void lurk(Placed.Item<Rig> item, Cast cast, Player owner) {
        Rig rig = item.data;
        if (rig.armed || rig.age % 2 != 0) return;
        List<LivingEntity> near = targeting.around(owner, item.at, SENSE, 3);
        double distance = near.isEmpty() ? SENSE : Math.max(0, Math.hypot(near.getFirst().getLocation().getX() - item.at.getX(), near.getFirst().getLocation().getZ() - item.at.getZ()) - near.getFirst().getWidth() / 2);
        rig.near = 1 - Math.clamp((distance - TRIGGER) / (SENSE - TRIGGER), 0, 1);
        if (distance > TRIGGER) return;
        rig.armed = true;
        item.renew(now(), TechVfx.Mine.JUMP + 5);
        later(cast, TechVfx.Mine.JUMP, () -> {
            // An overload that came in between has its own plans for it.
            if (item.gone() || rig.critical) return;
            rig.blown = true;
            machines.remove(item); scrap(item);
            for (LivingEntity target : hitAll(cast, targeting.around(owner, item.at, rig.radius, 4), cast.power() * Math.min(1.5, boost(rig)))) shove(cast, target, item.at, .3, .42);
        });
    }
    private void project(Placed.Item<Rig> item, Cast cast, Player owner, double rate) {
        Rig rig = item.data;
        if (rig.fired == 0) {
            rig.fire(List.of());
            for (LivingEntity target : hitAll(cast, targeting.around(owner, item.at, rig.radius, 4), cast.power())) shove(cast, target, item.at, .95, .28);
            for (Player friend : targeting.allies(owner, item.at, rig.radius)) shield(cast, friend, cast.value("guard"), 140);
            return;
        }
        rig.charge += rate / SHIELD_EVERY;
        if (rig.charge < 1) return;
        rig.charge = 0;
        rig.fire(List.of());
        for (Player friend : targeting.allies(owner, item.at, rig.radius)) refill(cast, friend, cast.value("more"), cast.value("guard"), 100);
    }

    // ---- the grid

    private void stale(Player owner) { Grid grid = grids.get(owner.getUniqueId()); if (grid != null) grid.stale = true; }
    /** Wires everything that stands close enough with as few cables as possible. Cables that exist already are kept if they can be. */
    private void rewire(Grid grid, List<Placed.Item<Rig>> standing) {
        record Pair(Placed.Item<Rig> a, Placed.Item<Rig> b, Wire old, double length) {}
        List<Pair> pairs = new ArrayList<>();
        for (int i = 0; i < standing.size(); i++) for (int j = i + 1; j < standing.size(); j++) {
            var a = standing.get(i); var b = standing.get(j);
            if (!a.data.ready() || !b.data.ready()) continue;
            Wire old = grid.wires.list.stream().filter(w -> w.live() && w.joins(a.data, b.data)).findFirst().orElse(null);
            double length = a.data.plug().sub(b.data.plug()).length() - (old == null ? 0 : 1.2);
            if (length <= CABLE) pairs.add(new Pair(a, b, old, length));
        }
        pairs.sort(Comparator.comparingDouble(Pair::length));
        Map<Rig, Rig> root = new IdentityHashMap<>();
        standing.forEach(item -> root.put(item.data, item.data));
        Set<Wire> kept = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Pair pair : pairs) {
            Rig a = root(root, pair.a.data), b = root(root, pair.b.data);
            if (a == b || !targeting.clear(plug(pair.a), plug(pair.b))) continue;
            root.put(a, b);
            Wire wire = pair.old != null ? pair.old : grid.wires.join(pair.a.data, pair.b.data);
            if (wire != null) kept.add(wire);
        }
        for (Wire wire : grid.wires.list) if (wire.until == 0 && wire.live() && !kept.contains(wire)) wire.cut = wire.age;
        Map<Rig, Integer> sizes = new IdentityHashMap<>();
        for (var item : standing) sizes.merge(root(root, item.data), 1, Integer::sum);
        grid.largest = 1;
        for (var item : standing) { item.data.grid = sizes.get(root(root, item.data)); grid.largest = Math.max(grid.largest, item.data.grid); }
    }
    private static Rig root(Map<Rig, Rig> roots, Rig of) { while (roots.get(of) != of) of = roots.get(of); return of; }
    private static Location plug(Placed.Item<Rig> item) { return item.at.clone().add(0, Math.max(.4, item.data.kind.plug), 0); }
    private static Location place(Location world, V at) { return new Location(world.getWorld(), at.x(), at.y(), at.z()); }

    @Override protected void onTick(long now) {
        for (Grid grid : List.copyOf(grids.values())) {
            List<Placed.Item<Rig>> standing = machines.of(grid.owner);
            if (standing.isEmpty() && grid.wires.list.isEmpty()) { drop(grids.remove(grid.owner.getUniqueId())); continue; }
            if (!standing.isEmpty() && (grid.stale || now % 5 == 0)) { grid.stale = false; rewire(grid, standing); }
            for (Wire wire : grid.wires.list) if (wire.until > 0 && wire.live() && (now >= wire.until || wire.a.plug().sub(wire.b.plug()).length() > SNAP)) wire.cut = wire.age;
            grid.wires.tick();
            if (grid.wires.list.isEmpty()) continue;
            Location here = grid.owner.getLocation();
            Cast cast = proc(grid.owner, null);
            if (!grid.shown) {
                // One effect for all cables; it is started again when a long fight has outlived it.
                V middle = grid.wires.list.getFirst().a.plug();
                grid.wires.anchor = new Anchor(middle).turn(V.FORWARD);
                grid.wires.tick();
                grid.shown = show(cast, place(here, middle), new Vector(0, 0, 1), new TechVfx.Cables(grid.wires), VisualStage.STATUS) != null;
                grid.wires.anchor.value = now;
            } else if (now - grid.wires.anchor.value > TechVfx.Cables.LIFE - 20) { grid.wires.anchor.end(); grid.shown = false; }
            if (now % 4 == 0) shock(grid, cast, here, now);
        }
        if (now % 100 == 0) focus.values().removeIf(mark -> mark.until <= now);
    }
    private void shock(Grid grid, Cast cast, Location here, long now) {
        grid.shocked.values().removeIf(until -> until <= now);
        for (Wire wire : grid.wires.list) {
            if (!wire.live() || wire.age < Wires.GROW) continue;
            V from = wire.a.plug(), way = wire.b.plug().sub(from);
            if (way.length() < .3) continue;
            // Cables hang lower than where they are plugged in, and nobody should walk under the one of a drone.
            Location start = place(here, from.add(new V(0, wire.until > 0 ? 0 : -.25, 0))); Vector along = new Vector(way.x(), way.y(), way.z());
            // The grid never runs through walls, but nobody looked where the hook was thrown over.
            double free = wire.until > 0 ? targeting.reach(start, along, way.length()) : way.length();
            for (LivingEntity target : targeting.along(grid.owner, start, along, free, .45)) {
                if (grid.shocked.putIfAbsent(target.getUniqueId(), now + 20) != null) continue;
                wire.spark = v(Targeting.chest(target)); wire.sparkedAt = wire.age;
                hit(cast, target, SHOCK * (1 + passive(grid.owner, "tech_voltage", "bonus", 0)));
                controls.slow(grid.owner, target, passive(grid.owner, "tech_voltage", "slow", .25), 25);
                if (knows(grid.owner, "tech_voltage")) controls.expose(grid.owner, target, passive(grid.owner, "tech_voltage", "expose", 0), 40);
            }
        }
    }
    private void drop(Grid grid) { if (grid != null && grid.wires.anchor != null) grid.wires.anchor.end(); }
    /** Everything wired to a machine, itself first, each with its number of steps along the cables. */
    private LinkedHashMap<Placed.Item<Rig>, Integer> connected(Player owner, Placed.Item<Rig> start) {
        LinkedHashMap<Placed.Item<Rig>, Integer> found = new LinkedHashMap<>(Map.of(start, 0));
        Grid grid = grids.get(owner.getUniqueId());
        List<Placed.Item<Rig>> all = machines.of(owner);
        Deque<Placed.Item<Rig>> open = new ArrayDeque<>(List.of(start));
        while (grid != null && !open.isEmpty()) {
            var from = open.poll();
            for (Wire wire : grid.wires.list) {
                if (!wire.live() || wire.a != from.data && wire.b != from.data) continue;
                Rig other = wire.a == from.data ? wire.b : wire.a;
                for (var item : all) if (item.data == other && found.putIfAbsent(item, found.get(from) + 1) == null) open.add(item);
            }
        }
        return found;
    }

    // ---- spending it

    private boolean gun(Cast cast) {
        Player source = cast.source;
        Location eye = source.getEyeLocation();
        Vector aim = eye.getDirection().normalize();
        double range = cast.value("range");
        LivingEntity target = targeting.aim(source, range);
        Location end = target != null ? Targeting.chest(target) : eye.clone().add(aim.clone().multiply(targeting.reach(eye, aim, range)));
        Vector flat = Targeting.flat(source);
        show(cast, source.getLocation(), flat, new TechVfx.Gun(Frame.facing(v(source.getLocation()), v(flat), 0).local(v(end))));
        later(cast, TechVfx.Gun.FIRE, () -> {
            if (target != null && hit(cast, target, cast.power())) focus.put(source.getUniqueId(), new Focus(target, now() + 100));
            for (var item : machines.of(source)) {
                if (!item.data.ready() || item.data.hotUntil == now() + cast.ticks("boost") || distance(v(eye), v(end), item.data.plug()) > GUN_WIDTH && v(end).sub(item.data.plug()).length() > GUN_SPLASH) continue;
                for (var wired : connected(source, item).keySet()) wired.data.hotUntil = now() + cast.ticks("boost");
            }
        });
        return true;
    }
    /** From a point to a line between two others. */
    private static double distance(V from, V to, V point) {
        V way = to.sub(from);
        double t = way.dot(way) < 1e-9 ? 0 : Math.clamp(point.sub(from).dot(way) / way.dot(way), 0, 1);
        return from.lerp(to, t).sub(point).length();
    }
    private boolean overload(Cast cast) {
        Player source = cast.source;
        List<Placed.Item<Rig>> waiting = new ArrayList<>(built(source));
        waiting.removeIf(item -> !item.data.ready() || item.data.critical);
        if (waiting.isEmpty()) return refuse(source, "場上沒有架好的機器可以超載。");
        waiting.sort(Comparator.comparingDouble(item -> item.at.distanceSquared(cast.origin)));
        show(cast, new TechVfx.Plunger());
        // Power is written for three machines; a target never takes more than one and a half times of it.
        Map<UUID, Double> taken = new HashMap<>();
        while (!waiting.isEmpty()) {
            for (var step : connected(source, waiting.getFirst()).entrySet()) {
                var item = step.getKey(); int hop = step.getValue();
                // The walker takes what runs through its cable as a present.
                if (item.data.kind == Kind.WALKER) item.data.hotUntil = now() + 80;
                if (!waiting.remove(item)) continue;
                int fuse = TechVfx.FUSE + hop * TechVfx.HOP;
                item.data.critical = true;
                item.anchor.value = fuse;
                item.renew(now(), fuse + 5);
                later(cast, fuse, () -> { if (!item.gone()) blow(cast, item, cast.power() / 3.2 * (1 + hop * cast.value("chain")), taken); });
            }
        }
        return true;
    }
    private void blow(Cast cast, Placed.Item<Rig> item, double k, Map<UUID, Double> taken) {
        item.data.blown = true;
        Location at = item.data.kind == Kind.DRONE ? item.at.clone().subtract(0, .8, 0) : item.at;
        List<LivingEntity> near = targeting.around(cast.source, at, cast.value("radius"), 4);
        boolean thrown = near.isEmpty();
        if (thrown) {
            near = preferred(cast.source, targeting.around(cast.source, at, 10, 6)).stream().limit(1).toList();
            k *= .6;
            item.data.struck = near.stream().map(t -> v(Targeting.chest(t))).toList();
        } else item.data.struck = List.of();
        machines.remove(item); scrap(item); stale(cast.source);
        for (int i = 0; i < near.size(); i++) {
            LivingEntity target = near.get(i);
            double had = taken.getOrDefault(target.getUniqueId(), 0.0), share = Math.min(k * (i == 0 ? 1 : SECONDARY), cast.power() * 1.5 - had);
            if (share <= 0 || !hit(cast, target, share)) continue;
            taken.put(target.getUniqueId(), had + share);
            if (!thrown) shove(cast, target, at, .3, .25);
        }
    }
    // ---- the hook

    /** A place to end up at, and for an edge the point above it that the way leads over. */
    private record Perch(Location goal, Location over) {}
    private static double bulk(LivingEntity body) { return body.getWidth() * body.getWidth() * body.getHeight(); }
    /** The heavier end stays where it is. A pilot in a walker counts with the size it gives. */
    private boolean heavy(Player source, LivingEntity target) { return controls.boss(target) || bulk(target) > HEAVY * bulk(source); }
    private boolean hook(Cast cast) {
        Player source = cast.source;
        Location eye = source.getEyeLocation();
        Vector aim = eye.getDirection().normalize(), flat = Targeting.flat(source);
        double range = cast.value("range");
        LivingEntity aimed = targeting.aim(source, range);
        double free = targeting.reach(eye, aim, range), far = aimed == null ? free : Targeting.chest(aimed).distance(eye);
        Placed.Item<Rig> machine = built(source).stream().filter(item -> item.data.kind != Kind.DRONE && item.data.ready() && !item.data.critical)
                .filter(item -> item.at.distance(eye) < far + (aimed == null ? .8 : -.6) && distance(v(eye), v(eye.clone().add(aim.clone().multiply(far))), item.data.anchor.at().add(new V(0, .5, 0))) < .8)
                .min(Comparator.comparingDouble(item -> item.at.distanceSquared(eye))).orElse(null);
        LivingEntity enemy = machine == null ? aimed : null;
        if (machine == null && enemy == null && free >= range - .01) return refuse(source, "射程內沒有東西可以勾。");
        Location end = machine != null ? place(eye, machine.data.plug()) : enemy != null ? Targeting.chest(enemy) : eye.clone().add(aim.clone().multiply(free - .08));
        boolean pulled = enemy == null || heavy(source, enemy);
        if (enemy == null) {
            Perch perch = machine != null ? beside(source, machine.at, .4) : perch(source, end, flat);
            if (perch == null) return refuse(source, "那裡沒有安全的落腳處。");
            if (perch.goal.distance(source.getLocation()) < 2.5) return refuse(source, "太近了，用走的就好。");
        }
        TechVfx.Line line = new TechVfx.Line(follow(cast, source, 0), enemy == null ? new Anchor(v(end)) : follow(cast, enemy, enemy.getHeight() * .55));
        int flight = Math.max(2, (int) Math.ceil(end.distance(eye) / HOOK_SPEED));
        show(cast, source.getLocation(), flat, new TechVfx.Hook(line, v(source.getLocation()), v(flat), flight));
        later(cast, flight, () -> {
            if (enemy != null && (!targeting.enemy(source, enemy) || !targeting.clear(source.getEyeLocation(), Targeting.chest(enemy)))) { line.over = true; return; }
            line.caught = true;
            if (enemy != null) { hit(cast, enemy, cast.power() * CATCH); focus.put(source.getUniqueId(), new Focus(enemy, now() + 100)); }
            Rig head = machine != null ? machine.data : Rig.peg(line.tip);
            if (!pulled) { reel(cast, line, enemy, head); return; }
            // Looked for again: the enemy has walked on, and the caster may have been pushed.
            Perch perch = machine != null ? beside(source, machine.at, .4) : enemy != null ? beside(source, enemy.getLocation(), enemy.getWidth() / 2) : perch(source, end, flat);
            if (perch == null) {
                // Nowhere to go, or there already.
                line.over = true; stretch(cast, head);
                if (enemy != null && enemy.getLocation().distance(source.getLocation()) < 3 + enemy.getWidth()) hit(cast, enemy, cast.power() * CRASH);
                return;
            }
            zip(cast, line, perch, head);
        });
        return true;
    }
    /** In front of something, on the side the caster comes from. */
    private Perch beside(Player source, Location thing, double half) {
        Vector way = thing.toVector().subtract(source.getLocation().toVector()).setY(0);
        if (way.length() < half + 1) return null;
        return stand(source, thing.clone().subtract(way.normalize().multiply(half + .9)));
    }
    /** On top of the edge that was hit, else in front of it, else hanging there with ground below. */
    private Perch perch(Player source, Location hit, Vector flat) {
        Location edge = targeting.landing(source, hit.clone().add(flat.clone().multiply(.45)));
        if (edge != null) {
            Location over = edge.clone().subtract(flat.clone().multiply(.9)).add(0, .9, 0);
            // Both ways must be open, or the edge lies behind a wall.
            if (targeting.clear(source.getEyeLocation(), over.clone().add(0, .6, 0)) && targeting.clear(over.clone().add(0, .6, 0), edge.clone().add(0, .9, 0))) return new Perch(edge, over);
        }
        return stand(source, hit.clone().subtract(flat.clone().multiply(.35 + source.getWidth() / 2)));
    }
    private Perch stand(Player source, Location wanted) {
        Location floor = targeting.landing(source, wanted);
        if (floor != null && targeting.clear(source.getEyeLocation(), floor.clone().add(0, 1.2, 0))) return new Perch(floor, null);
        Location below = targeting.ground(wanted, 0, 14);
        return below == null || below.getBlock().isLiquid() || source.collidesAt(wanted) || targeting.protectedAt(wanted) || !wanted.getWorld().getWorldBorder().isInside(wanted) ? null : new Perch(wanted, null);
    }
    /** The caster flies along the cable. */
    private void zip(Cast cast, TechVfx.Line line, Perch perch, Rig head) {
        Player source = cast.source;
        int ticks = Math.clamp((int) Math.ceil(perch.goal.distance(source.getLocation()) / PULL_SPEED), 4, 14), bend = perch.over == null ? 0 : (int) Math.ceil(ticks * .7);
        every(cast, 1, 1, ticks + 1, i -> {
            source.setFallDistance(0);
            if (i == ticks) {
                source.setVelocity(new Vector(0, 0, 0));
                line.over = true; line.landed = v(source.getLocation());
                hitAll(cast, targeting.around(source, source.getLocation(), 2.2, 3), cast.power() * CRASH);
                soften(cast); stretch(cast, head);
                return;
            }
            boolean rising = i < bend;
            Vector way = (rising ? perch.over : perch.goal).toVector().subtract(source.getLocation().toVector()).multiply(1.0 / ((rising ? bend : ticks) - i));
            if (way.length() > 2.4) way.normalize().multiply(2.4);
            source.setVelocity(way);
        });
    }
    /** The enemy flies along the cable and ends up in front of the caster. */
    private void reel(Cast cast, TechVfx.Line line, LivingEntity caught, Rig head) {
        Player source = cast.source;
        every(cast, 1, 1, 15, i -> {
            if (line.over) return;
            if (!targeting.enemy(source, caught)) { line.over = true; return; }
            Vector way = source.getLocation().add(Targeting.flat(source).multiply(1.4 + caught.getWidth() / 2)).toVector().subtract(caught.getLocation().toVector());
            double left = Math.hypot(way.getX(), way.getZ());
            if (left < .8 || i == 14) {
                controls.push(caught, new Vector(0, 0, 0));
                line.over = true;
                if (left < 2) { line.landed = v(caught.getLocation()); hit(cast, caught, cast.power() * CRASH); controls.slow(source, caught, .3, 30); }
                stretch(cast, head);
                return;
            }
            double lift = Math.clamp(way.getY() * .3, -.6, .6) + .08;
            controls.push(caught, way.setY(0).normalize().multiply(Math.min(PULL_SPEED, left * .6)).setY(lift));
        });
    }
    /** What the hook has thrown over the field stays there: from a peg where the caster stood to what it has caught. */
    private void stretch(Cast cast, Rig head) {
        Player source = cast.source;
        // A step to the right, out of the caster's view.
        Vector ahead = cast.origin.getDirection();
        Location beside = targeting.ground(cast.origin.clone().add(new Vector(-ahead.getZ(), 0, ahead.getX()).multiply(.6)), 1, 1), floor = beside == null ? targeting.ground(cast.origin) : beside;
        Anchor foot = new Anchor(v(floor == null ? cast.origin : floor).add(new V(0, .5, 0)));
        if (head.anchor.ended() || head.plug().sub(foot.at()).length() < .5) return;
        Grid grid = grids.computeIfAbsent(source.getUniqueId(), id -> new Grid(source));
        grid.owner = source;
        grid.wires.stretch(Rig.peg(foot), head, now() + cast.ticks("life"));
    }
    /** Whoever is in the air a moment from now comes down without harm. */
    private void soften(Cast cast) {
        Player source = cast.source; boolean[] done = {false};
        every(cast, 3, 2, 8, i -> {
            if (done[0] || source.isOnGround()) return;
            done[0] = true;
            hub.flight().lend(source, cast.skill); hub.flight().end(source, cast.skill);
        });
    }

    // ---- the walker

    private boolean mech(Cast cast) {
        Player owner = cast.source;
        Mode mode = enter(cast, Walker.SHUT + cast.ticks("life"));
        double size = hub.physique().fits(owner, Walker.FULL) ? Walker.FULL : hub.physique().fits(owner, 1.15) ? 1.15 : 1;
        body(owner, Attribute.SCALE, size - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        body(owner, Attribute.MOVEMENT_SPEED, -.12, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        body(owner, Attribute.KNOCKBACK_RESISTANCE, .8, AttributeModifier.Operation.ADD_NUMBER);
        body(owner, Attribute.STEP_HEIGHT, .5, AttributeModifier.Operation.ADD_NUMBER);
        double guard = shield(cast, owner, cast.value("guard"), mode.left());
        Placed.Item<Rig> seat = machines.add(cast, owner.getLocation(), new Rig(new Walker(size), null), Integer.MAX_VALUE, mode.left() + 40);
        Rig rig = seat.data;
        rig.anchor = seat.anchor.turn(v(Targeting.flat(owner)));
        pilots.put(owner.getUniqueId(), seat);
        Grid grid = grids.computeIfAbsent(owner.getUniqueId(), id -> new Grid(owner));
        grid.owner = owner; grid.stale = true;
        show(cast, owner.getLocation(), Targeting.flat(owner), TechVfx.machine(rig, mode.left() + 100));
        mode.each(age -> drive(seat, age, guard)).onEnd(end -> eject(seat, end));
        // Not at once, so that a double press does not throw the walker away.
        later(cast, Walker.SHUT * 2, () -> again(cast, mode.left(), mode::stop));
        return true;
    }
    private void body(Player owner, Attribute attribute, double amount, AttributeModifier.Operation how) { hub.physique().lend(owner, MECH, attribute, amount, how); }
    /** Everything the walker does to an enemy comes from the ultimate, and nobody gets more than one and a half times its power. The last blast always has its share. */
    private boolean strike(Placed.Item<Rig> seat, LivingEntity target, double share) {
        Map<UUID, Double> dealt = seat.data.walker.dealt;
        double had = dealt.getOrDefault(target.getUniqueId(), 0.0), given = Math.min(share, (seat.data.critical ? LIMIT : LIMIT - BLAST) - had);
        if (given <= 0 || !hit(seat.cast, target, given * seat.cast.power())) return false;
        dealt.put(target.getUniqueId(), had + given);
        return true;
    }
    private void strikeAll(Placed.Item<Rig> seat, List<LivingEntity> targets, double share, java.util.function.Consumer<LivingEntity> then) {
        for (int i = 0; i < targets.size(); i++) { strike(seat, targets.get(i), i == 0 ? share : share * SECONDARY); then.accept(targets.get(i)); }
    }
    private void drive(Placed.Item<Rig> seat, int age, double guard) {
        Player owner = seat.owner(); Cast cast = seat.cast; Rig rig = seat.data; Walker walker = rig.walker;
        Location here = owner.getLocation(), eye = owner.getEyeLocation();
        V step = v(here).sub(v(seat.at));
        seat.at.setX(here.getX()); seat.at.setY(here.getY()); seat.at.setZ(here.getZ());
        // Drawn one step ahead of what is known, or the arms would hang behind the pilot who runs and in front of one who backs off.
        rig.anchor.move(v(here).add(step.length() < 2 ? step : V.ZERO)).turn(v(Targeting.flat(owner)));
        walker.aim = v(eye.getDirection());
        walker.shield = guard <= 0 ? 0 : Math.clamp(hub.shieldLeft(owner, owner, cast.skill) / guard, 0, 1);
        walker.tick();
        if (age == Walker.SHUT) strikeAll(seat, targeting.around(owner, here, Walker.STOMP, 3), STAMP, target -> shove(cast, target, here, .5, .3));
        if (age < Walker.SHUT) return;
        rig.charge = Math.min(1.5, rig.charge + Math.min(1.4, boost(rig) * (rig.hot ? 1 + passive(owner, "tech_gun", "speed", 0) : 1)) / MOW_EVERY);
        if (rig.charge >= 1) {
            LivingEntity target = targeting.aim(owner, cast.value("reach"));
            rig.look = target == null ? null : v(Targeting.chest(target));
            if (target == null) rig.charge = .5;
            else {
                rig.charge -= 1;
                rig.fire(List.of(rig.look));
                strike(seat, target, MOW * MOW_EVERY / cast.ticks("life"));
                focus.put(owner.getUniqueId(), new Focus(target, now() + 60));
            }
        }
        if (walker.working(Walker.FLAME) && walker.work[Walker.FLAME] % 5 == 4)
            strikeAll(seat, targeting.cone(owner, eye.clone().subtract(0, .3, 0), eye.getDirection(), Walker.FLAME_REACH, 40), FLAME * 5 / Walker.WORK[Walker.FLAME], target -> {});
    }
    /** Six rockets climb out of the pod and come down one after another: three on the enemy in the crosshair, three on the others. */
    private boolean salvo(Placed.Item<Rig> seat) {
        Player owner = seat.owner(); Cast cast = seat.cast;
        Location eye = owner.getEyeLocation();
        LivingEntity chosen = targeting.aim(owner, cast.value("reach"));
        List<LivingEntity> others = new ArrayList<>(targeting.cone(owner, eye, eye.getDirection(), cast.value("reach"), 100));
        others.remove(chosen);
        if (chosen == null && others.isEmpty()) return refuse(owner, "前面沒有敵人，飛彈先留著。");
        LivingEntity first = chosen == null ? others.getFirst() : chosen;
        Vector ahead = Targeting.flat(owner), left = new Vector(ahead.getZ(), 0, -ahead.getX());
        double size = seat.data.walker.size / Walker.FULL;
        boolean roof = targeting.reach(eye, new Vector(0, 1, 0), 4) < 3.5;
        WalkerVfx.Salvo flock = new WalkerVfx.Salvo(v(owner.getLocation()), v(ahead), ROCKETS);
        show(cast, owner.getLocation(), ahead, flock);
        for (int i = 0; i < ROCKETS; i++) {
            int number = i;
            LivingEntity prey = i % 2 == 0 || others.isEmpty() ? first : others.get(i / 2 % others.size());
            later(cast, 1 + i * 2, () -> {
                Location pod = owner.getLocation().add(left.clone().multiply(.62 * size)).add(ahead.clone().multiply(-.3 * size)).add(0, 2.3 * size, 0);
                if (!targeting.clear(owner.getEyeLocation(), pod)) pod = owner.getEyeLocation();
                Vector climb = ahead.clone().multiply(roof ? .6 : .22).add(left.clone().multiply((number - 2.5) * .09)).setY(roof ? .05 : .6);
                int[] age = {0};
                Shot rocket = shoot(cast, pod, climb).thickness(.3).life(50);
                rocket.onStep(shot -> { if (++age[0] == 5) { shot.velocity(shot.velocity().normalize().multiply(1.05)); shot.homing(prey, .3); } })
                        .onHit((shot, target) -> { strike(seat, target, SALVO / ROCKETS); return true; });
                if (launch(rocket)) flock.rockets[number] = rocket.anchor;
            });
        }
        return true;
    }
    private boolean drill(Placed.Item<Rig> seat) {
        Player owner = seat.owner(); Vector way = Targeting.flat(owner);
        Set<UUID> met = new HashSet<>();
        return rush(seat.cast, way, 8, Walker.WORK[Walker.DRILL], at -> {
            for (LivingEntity target : targeting.around(owner, at, 1.7, 3)) {
                if (!met.add(target.getUniqueId())) continue;
                strike(seat, target, DRILL);
                // They are ploughed aside, each to the side it stood on.
                Vector side = new Vector(way.getZ(), 0, -way.getX());
                if (target.getLocation().toVector().subtract(at.toVector()).dot(side) < 0) side.multiply(-1);
                controls.push(target, side.multiply(.55).add(way.clone().multiply(.35)).setY(.38));
            }
        }, null) || refuse(owner, "前面沒有路可以鑽。");
    }
    private void defend(EntityDamageEvent event, Placed.Item<Rig> seat, LivingEntity attacker) {
        Walker walker = seat.data.walker;
        TalentMitigation.reduce(event, seat.cast.value("cut"));
        if (attacker == null || !walker.working(Walker.FIELD)) return;
        if (controls.boss(attacker)) TalentMitigation.reduce(event, .6); else avert(event);
        if (walker.sparks >= 6) return;
        walker.sparks++; walker.spark = v(Targeting.chest(attacker));
        later(seat.cast, 1, () -> strike(seat, attacker, SPARK));
    }
    /** The pilot goes up and out, the walker stays where it stood and blows up. */
    private void eject(Placed.Item<Rig> seat, Mode.End end) {
        Player owner = seat.owner(); Cast cast = seat.cast;
        pilots.remove(owner.getUniqueId(), seat);
        hub.physique().giveBack(owner, MECH);
        // The shield belongs to the walker: replaced by next to nothing.
        hub.shield(owner, owner, cast.skill, 1e-6, 1);
        if (end == Mode.End.BROKEN) { machines.remove(seat); return; }
        close(cast);
        seat.data.critical = true; seat.data.look = null;
        seat.anchor.move(v(seat.at)).value = Walker.EXIT;
        seat.renew(now(), Walker.EXIT + 5);
        Vector back = Targeting.flat(owner).multiply(-1);
        Location goal = targeting.slide(owner, back, 5), floor = goal == null ? null : targeting.ground(goal, 1, 4);
        double out = floor == null || floor.getBlock().isLiquid() ? 0 : .6 * goal.distance(owner.getLocation()) / 5;
        owner.setVelocity(back.multiply(out).setY(Math.min(.95, .2 + .16 * targeting.reach(owner.getEyeLocation(), new Vector(0, 1, 0), 6))));
        soften(cast);
        later(cast, Walker.EXIT, () -> {
            if (seat.gone()) return;
            seat.data.blown = true;
            machines.remove(seat); stale(owner);
            strikeAll(seat, targeting.around(owner, seat.at, Walker.BLAST, 4), BLAST, target -> shove(cast, target, seat.at, .7, .45));
        });
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) { if (invested(source)) focus.put(source.getUniqueId(), new Focus(target, now() + 100)); }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        var seat = pilots.get(victim.getUniqueId());
        if (seat != null) defend(event, seat, attacker);
        double best = 0;
        for (Grid grid : grids.values()) for (var item : machines.of(grid.owner)) {
            if (item.data.kind != Kind.SHIELD || item.data.fired == 0 || !item.at.getWorld().equals(victim.getWorld()) || item.at.distance(victim.getLocation()) > item.data.radius) continue;
            if (targeting.ally(grid.owner, victim)) best = Math.max(best, item.cast.value("cut"));
        }
        if (best > 0) TalentMitigation.reduce(event, best);
    }
    @Override public String gauge(Player player) {
        List<Placed.Item<Rig>> own = machines.of(player);
        var seat = pilots.get(player.getUniqueId());
        int count = own.size() - (int) own.stream().filter(item -> item.data.kind == Kind.WALKER).count();
        Grid grid = grids.get(player.getUniqueId());
        if (grid == null || count == 0 && seat == null) return null;
        List<String> parts = new ArrayList<>();
        if (seat != null) parts.add(mode(player).bar("§6鐵偶機甲") + (seat.data.walker.shield > 0 ? " §b護盾 " + Math.round(seat.data.walker.shield * 100) + "%" : ""));
        if (count > 0) parts.add("§6機器 " + count + "/" + most(player));
        if (grid.largest > 1) parts.add("§e電網 +" + Math.round((grid.largest - 1) * LINK * 100) + "%");
        if (own.stream().anyMatch(item -> item.data.hot)) parts.add("§c超頻");
        return String.join(" ", parts);
    }
    @Override public List<Key> keys(Player player) {
        var seat = pilots.get(player.getUniqueId());
        if (seat == null) return null;
        List<Key> keys = new ArrayList<>();
        for (int i = 0; i < 4; i++) keys.add(new Key(Walker.NAMES.get(i), Math.max(seat.data.walker.wait[i], Walker.SHUT - seat.data.age)));
        return keys;
    }
    @Override public boolean press(Player player, int key) {
        var seat = pilots.get(player.getUniqueId());
        if (seat == null || !seat.data.ready() || seat.data.walker.wait[key] > 0) return false;
        boolean done = switch (key) { case Walker.SALVO -> salvo(seat); case Walker.DRILL -> drill(seat); default -> true; };
        if (done) seat.data.walker.start(key);
        return done;
    }
    @Override protected void onCancel(Player player) { focus.remove(player.getUniqueId()); drop(grids.remove(player.getUniqueId())); }
    @Override protected void onForget(LivingEntity target) { focus.values().removeIf(mark -> mark.target.equals(target)); grids.values().forEach(grid -> grid.shocked.remove(target.getUniqueId())); }
    @Override protected void onClear() { focus.clear(); grids.values().forEach(this::drop); grids.clear(); }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) { return TechDemo.of(skill); }

    /** For tests: the machines and cables of a player. */
    List<Rig> standing(Player player) { return machines.of(player).stream().map(item -> item.data).toList(); }
    List<Wire> cables(Player player) { Grid grid = grids.get(player.getUniqueId()); return grid == null ? List.of() : grid.wires.list.stream().filter(Wire::live).toList(); }
}
