package com.customrpg.talents.series.tech;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.series.tech.Rig.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * A field engineer. Skills put up machines, machines close to each other are wired together, and a wired machine
 * works faster. The rifle overclocks the grid, the drone drags its cable through the enemy, and the overload
 * spends everything that was built.
 */
public final class TechSeries extends SeriesRuntime {
    static final double CABLE = 8;
    private static final double LINK = .12, SHOCK = .06, TRIGGER = 2.2, SENSE = 6, GUN_WIDTH = 1.3, GUN_SPLASH = 3;
    private static final int BASE = 4, TURRET_EVERY = 14, TESLA_EVERY = 22, DRONE_EVERY = 20, SHIELD_EVERY = 60;

    /** The cables of one player, and who was shocked when. */
    private static final class Grid {
        Player owner; final Wires wires = new Wires(); final Map<UUID, Long> shocked = new HashMap<>(); int largest = 1; boolean stale = true, shown;
        Grid(Player owner) { this.owner = owner; }
    }
    private record Focus(LivingEntity target, long until) {}
    private final Placed<Rig> machines = this.<Rig>placed().onTick(this::run).onExpire(this::scrap);
    private final Map<UUID, Grid> grids = new HashMap<>();
    private final Map<UUID, Focus> focus = new HashMap<>();

    public TechSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.TECH);
        active("tech_turret", this::turret).value("range", 4, 20).value("reach", 4, 20).value("life", 4, 30);
        active("tech_gun", this::gun).value("range", 8, 30).value("boost", 1, 10).value("speed", 0, 1);
        active("tech_overload", this::overload).value("chain", 0, .3).value("radius", 1, 6);
        active("tech_tesla", this::tesla).value("range", 4, 20).value("reach", 3, 10).value("arcs", 1, 3).value("life", 4, 30);
        active("tech_mine", this::mine).value("radius", 2.4, 5).value("life", 4, 40);
        active("tech_shield", this::dome).value("radius", 2, 6).value("guard", 0, .15).value("more", 0, .06).value("cut", 0, .2).value("life", 3, 14);
        active("tech_drone", this::drone).value("reach", 4, 20).value("life", 4, 30);
        ultimate("tech_orbital", this::orbital).value("range", 8, 26).value("radius", 2, 5).value("burn", 1, 6);
        passive("tech_rack").value("slots", 0, 2).value("life", 0, .3);
        passive("tech_voltage").value("bonus", 0, 1.5).value("slow", 0, .5).value("expose", 0, .15);
        passive("tech_scrap").value("mana", 0, 8).value("seconds", 0, 2);
    }

    // ---- building

    private int most(Player source) { return BASE + (int) passive(source, "tech_rack", "slots", 0); }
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
        List<Placed.Item<Rig>> own = new ArrayList<>(machines.of(owner));
        if (kind == Kind.DRONE) own.removeIf(old -> { if (old.data.kind != Kind.DRONE) return false; machines.remove(old); scrap(old); return true; });
        while (own.size() >= most(owner)) { Placed.Item<Rig> old = own.removeFirst(); machines.remove(old); scrap(old); }
        int life = (int) (cast.ticks("life") * (1 + passive(owner, "tech_rack", "life", 0))) + kind.ready;
        Placed.Item<Rig> made = machines.add(cast, at, new Rig(kind, from, radius, null), most(owner), life);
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
    private boolean tesla(Cast cast) {
        Location at = site(cast, cast.value("range"));
        if (at == null) return noGround(cast.source);
        build(cast, at, Kind.TESLA, cast.value("reach"), hand(cast.source));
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
            case TESLA -> {
                rig.charge = Math.min(1.5, rig.charge + rate / TESLA_EVERY);
                if (rig.charge < 1 || rig.age % 2 != 0) return;
                List<LivingEntity> near = preferred(owner, targeting.around(owner, item.at, cast.value("reach"), 5)).stream().limit(cast.count("arcs")).toList();
                if (near.isEmpty()) return;
                rig.charge -= 1;
                rig.fire(near.stream().map(t -> v(Targeting.chest(t))).toList());
                for (LivingEntity target : hitAll(cast, near, cast.power() / (cast.ticks("life") / (double) TESLA_EVERY))) controls.slow(owner, target, .2, 20);
            }
            case MINE -> lurk(item, cast, owner);
            case SHIELD -> project(item, cast, owner, rate);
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
        for (Wire wire : grid.wires.list) if (wire.live() && !kept.contains(wire)) wire.cut = wire.age;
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
            grid.wires.tick();
            if (standing.isEmpty() || grid.wires.list.isEmpty()) continue;
            Location here = standing.getFirst().at;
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
            for (LivingEntity target : targeting.along(grid.owner, place(here, from.add(new V(0, -.25, 0))), new Vector(way.x(), way.y(), way.z()), way.length(), .45)) {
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
        List<Placed.Item<Rig>> waiting = new ArrayList<>(machines.of(source));
        waiting.removeIf(item -> !item.data.ready() || item.data.critical);
        if (waiting.isEmpty()) return refuse(source, "場上沒有架好的機器可以超載。");
        waiting.sort(Comparator.comparingDouble(item -> item.at.distanceSquared(cast.origin)));
        show(cast, new TechVfx.Plunger());
        // Power is written for three machines; a target never takes more than one and a half times of it.
        Map<UUID, Double> taken = new HashMap<>();
        while (!waiting.isEmpty()) {
            for (var step : connected(source, waiting.getFirst()).entrySet()) {
                var item = step.getKey(); int hop = step.getValue();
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
    private boolean orbital(Cast cast) {
        Player source = cast.source;
        Location at = targeting.aimGround(source, cast.value("range"));
        if (at == null) return noGround(source);
        double radius = cast.value("radius");
        int burn = cast.ticks("burn"), pulses = burn / 8;
        Anchor beam = new Anchor(v(at)).turn(v(Targeting.flat(source)));
        TechVfx.Orbital sky = new TechVfx.Orbital(beam, radius, burn);
        show(cast, at, Targeting.flat(source), sky, VisualStage.ULTIMATE);
        later(cast, TechVfx.Orbital.STRIKE, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(source, at, radius + .5, 8), cast.power() * .4)) { controls.stun(source, target, 20); shove(cast, target, at, .25, .4); }
            Location walking = at.clone();
            every(cast, 1, 1, burn, i -> {
                LivingEntity prey = preferred(source, targeting.around(source, walking, 9, 5)).stream().filter(t -> t.getLocation().distance(at) <= 10).findFirst().orElse(null);
                if (prey != null) {
                    Vector way = prey.getLocation().toVector().subtract(walking.toVector()).setY(0);
                    if (way.length() > .2) {
                        Location next = targeting.ground(walking.clone().add(way.normalize().multiply(Math.min(.17, way.length()))));
                        if (next != null && Math.abs(next.getY() - walking.getY()) <= 1.6) { walking.setX(next.getX()); walking.setY(next.getY()); walking.setZ(next.getZ()); beam.move(v(walking)); }
                    }
                }
                if (i % 8 == 7) hitAll(cast, targeting.around(source, walking, radius, 8), cast.power() * .6 / pulses);
            });
            // Every machine on the field guides one more beam down.
            int guides = Math.min(5, (int) machines.of(source).stream().filter(item -> item.data.ready()).count());
            for (int i = 0; i < guides; i++) {
                int number = i;
                later(cast, 10 + i * 12, () -> {
                    List<LivingEntity> near = targeting.around(source, walking, 9, 5);
                    if (near.isEmpty()) return;
                    LivingEntity target = near.get(number % near.size());
                    sky.side(number, v(target.getLocation()));
                    hit(cast, target, cast.power() * .06);
                });
            }
        });
        return true;
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) { if (invested(source)) focus.put(source.getUniqueId(), new Focus(target, now() + 100)); }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        double best = 0;
        for (Grid grid : grids.values()) for (var item : machines.of(grid.owner)) {
            if (item.data.kind != Kind.SHIELD || item.data.fired == 0 || !item.at.getWorld().equals(victim.getWorld()) || item.at.distance(victim.getLocation()) > item.data.radius) continue;
            if (targeting.ally(grid.owner, victim)) best = Math.max(best, item.cast.value("cut"));
        }
        if (best > 0) TalentMitigation.reduce(event, best);
    }
    @Override public String gauge(Player player) {
        int count = machines.of(player).size();
        Grid grid = grids.get(player.getUniqueId());
        if (count == 0 || grid == null) return null;
        return "§6機器 " + count + "/" + most(player) + (grid.largest > 1 ? " §e電網 +" + Math.round((grid.largest - 1) * LINK * 100) + "%" : "") + (machines.of(player).stream().anyMatch(i -> i.data.hot) ? " §c超頻" : "");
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
