package com.customrpg.talents.series.nature;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * Nature plants now and harvests later. Seeds stand in the ground or ride on enemies, grow through three stages by
 * themselves and bloom. Every skill plants, hastens or harvests, so the question is always whether to wait.
 */
public final class NatureSeries extends NatureWilds {
    private final Placed<Double> caps = placed();

    /** Ticks the seed swells in the hand, how long it must grow before a harvest, blossoms before it falls by itself, looks for a host on the ground, and has left at least after a leap. */
    static final int WINDUP = 4, PATIENT = 40, RIPE = 30, WITHER = 80, FAREWELL = 60;
    /** Stages a second when the host loses exactly one second of the gardener's normal attack in every second. */
    private static final double THIRST = .46;
    private static final int FRUIT = 240, BASKET = 4;
    /** Where the vine puts down what it brings. */
    private static final double REELED = 2.5;
    /** The seed of the world tree of one player: in a host, on its way to the next, or on the ground. */
    private static final class Seed {
        final Cast cast; Mode mode; double growth, flow; int ripe, lent, side; boolean open;
        LivingEntity host; Tally tally; WorldSeed.Growth tree;
        LivingEntity next; Location at, from, rest; Anchor pip; int way, left, idle;
        Seed(Cast cast, Location at) { this.cast = cast; this.at = at; }
        int stage() { return Math.min(WorldSeed.STAGES, 1 + (int) (growth + 1e-9)); }
    }
    private final Map<UUID, Seed> seeds = new HashMap<>();
    private final Placed<Double> fruits = larder(WorldSeed.Fruit.FALL), cherries = larder(Windfall.Cherries.FALL);
    /** Fruit on the ground. It heals the first friend who needs it and walks over it. */
    private Placed<Double> larder(int fall) {
        Placed<Double> made = placed();
        return made.onTick(item -> {
            if (now() - item.born < fall || now() % 4 != 0) return;
            for (Player friend : targeting.allies(item.cast.source, item.at, 1.5)) {
                if (friend.getHealth() >= friend.getMaxHealth()) continue;
                heal(item.cast, friend, item.data);
                item.anchor.phase = 1; made.remove(item);
                return;
            }
        });
    }
    /** Players thrown by a mushroom. Not tied to a cast, so nobody falls to death because the caster died meanwhile. */
    private record Flight(Player player, long since, long until) {}
    private final Map<UUID, Flight> flights = new HashMap<>();

    public NatureSeries(TalentRuntimes hub) {
        super(hub);
        active("nature_seed", this::seed).value("range", 6, 24);
        active("nature_petal", this::petal).value("range", 4, 14).value("angle", 20, 120);
        active("nature_bloom", this::bloom).value("range", 8, 30);
        active("nature_vine", this::vine).value("range", 5, 16).value("root", .5, 2.5);
        active("nature_rain", this::rain).value("range", 6, 24).value("radius", 2, 7).value("duration", 2, 12).value("heal", 0, .02).value("slow", 0, .5).value("boost", 1, 5);
        active("nature_mushroom", this::mushroom).value("range", 6, 24).value("radius", 1, 4);
        active("nature_wind", this::wind).value("duration", 2, 7).value("pull", 1, 6);
        active("nature_drift", this::drift).value("duration", 1, 5).value("height", 2, 8).value("speed", 2, 8);
        active("nature_trap", this::trap).value("range", 6, 24).value("wait", 5, 30).value("hold", .5, 2.5).value("most", .5, 2.5);
        active("nature_treant", this::treant).value("range", 6, 24).value("duration", 4, 20).value("radius", 1.5, 4).value("health", .2, 3);
        ultimate("nature_worldseed", this::worldseed).value("range", 6, 24).value("duration", 6, 15).value("least", .1, 1).value("heal", 0, .1).value("bounty", 0, .15).value("reach", 3, 12).value("leap", 3, 14).value("fruit", 0, .1);
        passive("nature_growth").value("speed", 0, 1).value("plots", 0, 2);
        passive("nature_reseed").value("share", 0, .6);
        passive("nature_shelter").value("shield", 0, .15).value("duration", 1, 10);
        passive("nature_petal_burst").value("share", 0, .3);
        passive("nature_rain_fruit").value("heal", 0, .06).value("duration", 3, 20);
        passive("nature_vine_reel").value("window", 1, 6).value("share", 0, .3);
    }

    // ---- skills

    private boolean seed(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        var frame = VfxMath.Frame.facing(v(cast.origin), v(Targeting.flat(cast.source)), 0);
        List<Location> holes = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            V side = frame.vector(VfxMath.polar(1.35, i * Math.PI * 2 / 3, 0));
            Location hole = targeting.ground(at.clone().add(side.x(), side.y(), side.z()), 1, 2);
            boolean good = hole != null && !targeting.protectedAt(hole) && targeting.clear(at.clone().add(0, .6, 0), hole.clone().add(0, .6, 0));
            holes.add(good ? hole : at);
        }
        show(cast, new NatureVfx.Throw(holes.stream().map(hole -> frame.local(v(hole))).toList()));
        for (int i = 0; i < holes.size(); i++) {
            Location hole = holes.get(i);
            later(cast, NatureVfx.Throw.landing(i), () -> plant(cast, hole, cast.power() / 3));
        }
        return true;
    }
    private boolean petal(Cast cast) {
        double range = cast.value("range"), angle = cast.value("angle");
        Location eye = cast.source.getEyeLocation();
        Vector aim = eye.getDirection();
        show(cast, eye, aim, new NatureVfx.Petals(range, angle));
        Set<LivingEntity> seen = new HashSet<>();
        boolean bursting = knows(cast.source, "nature_petal_burst");
        boolean[] fallen = {false};
        every(cast, 2, 1, NatureVfx.Petals.FLIGHT, i -> {
            for (LivingEntity target : targeting.cone(cast.source, eye, aim, range * NatureVfx.Petals.way(i + 2.0), angle)) {
                if (!seen.add(target)) continue;
                Plant rider = bursting ? riding(cast.source, target) : null;
                hit(cast, target, cast.power() * .65 * (seen.size() == 1 ? 1 : SECONDARY));
                sow(cast, target, cast.power() * .35, 1);
                // The petals have just made it a flower, or it was one already.
                if (rider == null || rider.stage() < 3 || riding(cast.source, target) != rider) continue;
                ripen(rider);
                if (fallen[0]) continue;
                fallen[0] = true;
                Location print = targeting.ground(target.getLocation().add(aim.clone().setY(0).multiply(-.9)));
                if (print == null || targeting.protectedAt(print)) continue;
                show(cast, print, Targeting.flat(cast.source), new Windfall.Petalfall());
                later(cast, Windfall.Petalfall.SINK, () -> plant(cast, print, cast.power() * passive(cast.source, "nature_petal_burst", "share", 0)));
            }
        });
        return true;
    }
    private boolean bloom(Cast cast) {
        Garden garden = gardens.get(cast.source.getUniqueId());
        List<Plant> left = new ArrayList<>();
        if (garden != null) { plots.of(cast.source).stream().map(item -> item.data).filter(p -> p.habit == null || p.habit.worthy()).forEach(left::add); left.addAll(garden.riding.values()); }
        left.removeIf(p -> p.host != null && p.host.isDead() || !p.place().getWorld().equals(cast.origin.getWorld()) || p.place().distance(cast.origin) > cast.value("range"));
        if (left.isEmpty()) return refuse(cast.source, "附近還沒有種下任何植物。");
        // From flower to nearest flower, so the garland is one line and not a knot.
        List<Plant> row = new ArrayList<>();
        Location from = cast.origin;
        while (!left.isEmpty() && row.size() < HARVEST) {
            Location here = from;
            Plant next = Collections.min(left, Comparator.comparingDouble(p -> p.place().distanceSquared(here)));
            left.remove(next); row.add(next); from = next.place();
        }
        row.forEach(this::ripen);
        garden.ripe.removeAll(row);
        row.removeIf(p -> p.habit != null);
        if (!row.isEmpty()) open(cast.source, row, cast);
        return true;
    }
    private boolean vine(Cast cast) {
        LivingEntity aimed = targeting.aim(cast.source, cast.value("range"));
        Vector way = aimed == null ? Targeting.flat(cast.source) : aimed.getLocation().toVector().subtract(cast.origin.toVector()).setY(0);
        if (way.lengthSquared() < .01) way = Targeting.flat(cast.source);
        way.normalize();
        List<Location> track = new ArrayList<>();
        Location last = cast.origin;
        for (double d = .6; d <= cast.value("range"); d += NatureVfx.Vine.STEP) {
            Location next = targeting.ground(new Location(last.getWorld(), cast.origin.getX() + way.getX() * d, last.getY(), cast.origin.getZ() + way.getZ() * d), 1, 3);
            if (next == null || targeting.protectedAt(next) || !targeting.clear(last.clone().add(0, .9, 0), next.clone().add(0, .9, 0))) break;
            track.add(next); last = next;
        }
        if (track.size() < 2) return refuse(cast.source, "前面沒有地方可以鑽。");
        var frame = VfxMath.Frame.facing(v(cast.origin), v(way), 0);
        var effect = new NatureVfx.Vine(track.stream().map(at -> frame.local(v(at))).toList());
        show(cast, cast.origin, way, effect);
        Set<LivingEntity> seen = new HashSet<>(), caught = new LinkedHashSet<>(); Set<Plant> fed = new HashSet<>();
        double window = passive(cast.source, "nature_vine_reel", "window", 0);
        every(cast, NatureVfx.Vine.WINDUP, 1, track.size(), i -> {
            Location head = track.get(i);
            for (LivingEntity target : targeting.around(cast.source, head, 1.1, 2.2)) {
                if (!seen.add(target)) continue;
                hit(cast, target, cast.power() * .85 * (seen.size() == 1 ? 1 : SECONDARY));
                if (seen.size() <= 3 && controls.root(cast.source, target, cast.ticks("root"))) {
                    effect.hold(frame.local(v(target.getLocation())), target.getHeight(), cast.ticks("root"));
                    if (window > 0) { caught.add(target); again(cast, (int) (window * 20), () -> reel(cast, caught)); }
                }
                Plant rider = riding(cast.source, target);
                if (rider != null && fed.add(rider)) advance(rider);
            }
            for (var item : plots.near(cast.source, head, 1.7)) if (fed.add(item.data)) advance(item.data);
            if (i == track.size() - 1) plant(cast, head, cast.power() * .15);
        });
        return true;
    }
    /** The vine runs back and brings everybody it holds before its gardener, side by side. Bosses stay where they are. */
    private void reel(Cast cast, Set<LivingEntity> caught) {
        Player source = cast.source;
        List<LivingEntity> prey = caught.stream().filter(target -> targeting.enemy(source, target)).toList();
        // The vine may still be on its way: whom it catches later can be fetched too, but nobody twice.
        caught.clear();
        if (prey.isEmpty()) return;
        Vector way = Targeting.flat(source);
        Location here = source.getLocation();
        var frame = VfxMath.Frame.facing(v(here), v(way), 0);
        var effect = new Windfall.Reel(prey.stream().map(target -> frame.local(v(target.getLocation()))).toList(), prey.getFirst().getHeight());
        show(cast, here, way, effect);
        List<Location> goals = new ArrayList<>();
        for (int i = 0; i < prey.size(); i++) {
            double side = (i + 1) / 2 * (i % 2 == 0 ? -1.1 : 1.1);
            Location goal = targeting.ground(here.clone().add(way.clone().multiply(REELED)).add(new Vector(way.getZ() * side, 0, -way.getX() * side)));
            goals.add(goal == null || !targeting.clear(source.getEyeLocation(), goal.clone().add(0, .8, 0)) ? here : goal);
        }
        every(cast, 1, 1, Windfall.Reel.PULL, i -> {
            boolean last = i == Windfall.Reel.PULL - 1;
            for (int k = 0; k < prey.size(); k++) {
                LivingEntity target = prey.get(k);
                if (!targeting.enemy(source, target)) continue;
                effect.place(k, frame.local(v(target.getLocation())));
                if (!controls.boss(target)) {
                    Vector rest = goals.get(k).toVector().subtract(target.getLocation().toVector());
                    controls.push(target, last || rest.length() < .3 ? new Vector() : rest.multiply(1.0 / (Windfall.Reel.PULL - 1 - i)));
                }
                if (last) hit(cast, target, cast.power() * passive(source, "nature_vine_reel", "share", 0) * (k == 0 ? 1 : SECONDARY));
            }
        });
    }
    private boolean rain(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        int ticks = cast.ticks("duration");
        var cloud = rains.add(cast, at, radius, 1, ticks + 1);
        show(cast, at, Targeting.flat(cast.source), new NatureVfx.Rain(cloud.anchor, radius, ticks + NatureVfx.Rain.TAIL));
        if (knows(cast.source, "nature_rain_fruit")) {
            Basket basket = new Basket();
            every(cast, 1, 4, ticks / 4, i -> { if (!cloud.gone()) bear(cast, at, radius, basket); });
        }
        every(cast, 20, 20, ticks / 20, i -> {
            if (cloud.gone()) return;
            for (Player friend : targeting.allies(cast.source, at, radius)) heal(cast, friend, cast.value("heal"));
            for (LivingEntity target : targeting.around(cast.source, at, radius, 3)) controls.slow(cast.source, target, cast.value("slow"), 25);
        });
        return true;
    }
    /** What one rain has borne so far, and the one effect that shows it. */
    private static final class Basket { final Set<Plant> bore = Collections.newSetFromMap(new IdentityHashMap<>()); Windfall.Cherries picture; }
    /** Every flower in the rain bears once. */
    private void bear(Cast rain, Location middle, double radius, Basket basket) {
        Player source = rain.source;
        List<Plant> all = new ArrayList<>(garden(source).riding.values());
        plots.of(source).forEach(item -> all.add(item.data));
        for (Plant plant : all) {
            Location at = plant.place();
            if (basket.bore.size() >= BASKET) return;
            if (plant.stage() < 3 || !at.getWorld().equals(middle.getWorld()) || at.distance(middle) > radius + .5 || !basket.bore.add(plant)) continue;
            Vector side = new Vector(1.1, 0, 0).rotateAroundY(plant.spot.seed % 7 + basket.bore.size());
            Location hole = targeting.ground(at.clone().add(side), 1, 3);
            if (hole == null || !targeting.clear(at.clone().add(0, .6, 0), hole.clone().add(0, .6, 0))) hole = targeting.ground(at, 1, 6);
            if (hole == null || targeting.protectedAt(hole)) continue;
            Cast ripe = proc(source, "nature_rain_fruit");
            int ticks = ripe.ticks("duration");
            var cherry = cherries.add(ripe, hole, ripe.value("heal"), BASKET, ticks);
            if (basket.picture == null) show(rain, middle, new Vector(0, 0, 1), basket.picture = new Windfall.Cherries(rain.ticks("duration") + ticks + 10));
            V high = v(at.clone().add(0, plant.host == null ? 1.4 : plant.host.getHeight(), 0));
            basket.picture.add(high.sub(v(middle)), v(hole).sub(v(middle)), cherry.anchor);
        }
    }
    private boolean mushroom(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        var cap = caps.add(cast, at, radius, 1, NatureVfx.Mushroom.LIFE);
        show(cast, at, Targeting.flat(cast.source), new NatureVfx.Mushroom(cap.anchor, radius));
        double[] parts = {.5, .15, .15};
        every(cast, NatureVfx.Mushroom.POP, NatureVfx.Mushroom.BEAT, 3, i -> {
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, radius, 3), cast.power() * parts[i])) {
                // A little toward the middle, so the next bounce catches them too.
                Vector home = at.toVector().subtract(target.getLocation().toVector()).setY(0).multiply(.04);
                controls.push(target, home.setY(i == 0 ? .9 : .7));
                if (i == 0) sow(cast, target, cast.power() * .2, 1);
            }
        });
        return true;
    }
    private boolean wind(Cast cast) {
        Vector way = Targeting.flat(cast.source);
        Location start = targeting.ground(cast.origin.clone().add(way.clone().multiply(1.8)));
        if (start == null || !targeting.clear(cast.origin.clone().add(0, .9, 0), start.clone().add(0, .9, 0))) return refuse(cast.source, "前面沒有空地。");
        int beats = cast.ticks("duration") / 2, pulses = beats / 5;
        Anchor anchor = new Anchor(v(start));
        anchor.phase = 1;
        show(cast, start, way, new NatureVfx.Whirl(anchor, beats * 2 + 20));
        Location[] at = {start};
        Vector drift = way.clone();
        Set<UUID> met = new HashSet<>();
        every(cast, 2, 2, beats, i -> {
            List<LivingEntity> near = targeting.around(cast.source, at[0], 7, 3);
            LivingEntity goal = near.stream().filter(t -> !met.contains(t.getUniqueId())).findFirst().orElse(near.isEmpty() ? null : near.getFirst());
            if (goal != null) {
                Vector to = goal.getLocation().toVector().subtract(at[0].toVector()).setY(0);
                drift.multiply(.75).add(to.lengthSquared() < .04 ? to : to.normalize().multiply(.25));
            }
            if (drift.length() > 1) drift.normalize();
            Location next = targeting.ground(at[0].clone().add(drift.clone().multiply(.3)), 1, 2);
            if (next != null && !targeting.protectedAt(next) && targeting.clear(at[0].clone().add(0, .9, 0), next.clone().add(0, .9, 0))) at[0] = next;
            else drift.multiply(-1);
            anchor.move(v(at[0]));
            if (i % 5 == 4) sweep(cast, at[0], anchor, met, pulses);
            if (i == beats - 1) anchor.end();
        });
        return true;
    }
    /** One turn of the whirlwind: hurts, pulls, and hands on the largest plant it has met. */
    private void sweep(Cast cast, Location at, Anchor anchor, Set<UUID> met, int pulses) {
        for (LivingEntity target : targeting.around(cast.source, at, cast.value("pull"), 3)) shove(cast, target, at, -.22, .06);
        List<LivingEntity> touched = targeting.around(cast.source, at, NatureVfx.Whirl.WIDTH, 3);
        for (LivingEntity target : touched) { Plant rider = riding(cast.source, target); if (rider != null) anchor.phase = Math.max(anchor.phase, rider.stage()); }
        for (var item : plots.near(cast.source, at, NatureVfx.Whirl.WIDTH)) anchor.phase = Math.max(anchor.phase, item.data.stage());
        hitAll(cast, touched, cast.power() * .8 / pulses);
        for (LivingEntity target : touched) if (met.add(target.getUniqueId()) && riding(cast.source, target) == null) sow(cast, target, cast.power() * .2, anchor.phase);
    }

    // ---- the ultimate

    private boolean worldseed(Cast cast) {
        Player source = cast.source;
        LivingEntity target = targeting.aim(source, cast.value("range"));
        if (target == null) return noTarget(source);
        Vector way = Targeting.flat(source);
        Location hand = cast.origin.clone().add(way.clone().multiply(1.1)).add(-way.getZ() * .7, 1.05, way.getX() * .7);
        Seed seed = new Seed(cast, hand);
        send(seed, target, WINDUP);
        int lead = seed.left;
        // A second seed breaks the first one off, so its state has to begin before this one is written down.
        seed.mode = enter(cast, lead + cast.ticks("duration")).each(age -> live(seed)).onEnd(how -> end(seed, how));
        seeds.put(source.getUniqueId(), seed);
        later(cast, lead + PATIENT, () -> { seed.open = true; offer(seed); });
        return true;
    }
    /** The second press. One that could only waste the harvest is refused and stays open. */
    private void offer(Seed seed) {
        if (seed.mode.over()) return;
        again(seed.cast, seed.mode.left() + 1, () -> {
            if (seed.host != null && targeting.enemy(seed.cast.source, seed.host)) { seed.mode.stop(); return; }
            refuse(seed.cast.source, seed.host == null ? "種子還在找宿主。" : "現在傷不到宿主，先別收。");
            offer(seed);
        });
    }
    private static boolean lost(Seed seed, LivingEntity host) { return host.isDead() || !host.isValid() || !host.getWorld().equals(seed.cast.origin.getWorld()); }
    private void live(Seed seed) {
        if (seed.host != null) {
            if (lost(seed, seed.host)) leave(seed); else drink(seed);
        } else if (seed.left > 0) fly(seed);
        else {
            if (seed.idle % 5 == 0) { LivingEntity next = heir(seed); if (next != null) { send(seed, next, 0); return; } }
            if (++seed.idle >= WITHER) seed.mode.stop();
        }
    }

    /** The seed sets out for an enemy, or for the ground when there is none. */
    private void send(Seed seed, LivingEntity next, int wait) {
        Location goal = next == null ? Objects.requireNonNullElse(targeting.ground(seed.at, 1, 20), seed.at) : Targeting.chest(next);
        seed.next = next; seed.from = seed.at.clone(); seed.rest = goal; seed.idle = 0;
        seed.way = Math.clamp(Math.round(goal.distance(seed.at) * .7), 5, 12); seed.left = seed.way + wait;
        if (seed.pip == null || seed.pip.ended()) {
            seed.pip = new Anchor(v(seed.at));
            show(seed.cast, seed.at, Targeting.flat(seed.cast.source), new WorldSeed.Pip(seed.pip, seed.stage(), 400));
        }
        seed.pip.phase = 0;
    }
    private void fly(Seed seed) {
        if (seed.next != null) { if (lost(seed, seed.next)) seed.next = null; else seed.rest = Targeting.chest(seed.next); }
        seed.left--;
        double u = 1 - Math.min(1, seed.left / (double) seed.way);
        seed.at = seed.from.clone().add(seed.rest.toVector().subtract(seed.from.toVector()).multiply(u)).add(0, 4 * (.35 + .12 * seed.way) * u * (1 - u), 0);
        seed.pip.move(v(seed.at));
        if (seed.left > 0) return;
        if (seed.next != null && targeting.enemy(seed.cast.source, seed.next)) { settle(seed, seed.next); return; }
        if (targeting.ground(seed.at, 0, 1) == null) { send(seed, null, 0); return; }
        seed.pip.phase = 1;
    }
    private void settle(Seed seed, LivingEntity host) {
        seed.pip.end();
        // Trees of several gardeners on one host lean to different sides.
        Set<Integer> taken = new HashSet<>();
        for (Seed other : seeds.values()) if (other != seed && host.equals(other.host)) taken.add(other.side);
        seed.side = 0; while (taken.contains(seed.side)) seed.side++;
        seed.host = host; seed.next = null; seed.tally = new Tally(host); seed.flow = 0;
        Anchor anchor = new Anchor(v(host.getLocation())).turn(v(back(seed)));
        seed.tree = new WorldSeed.Growth(anchor, host.getWidth(), host.getHeight(), seed.stage(), seed.side == 0);
        show(seed.cast, host.getLocation(), back(seed), new WorldSeed.Tree(seed.tree, 600));
    }
    /** Away from the back of the host; the second tree stands at its left side, the third at its right. */
    private static Vector back(Seed seed) {
        double yaw = Math.toRadians(seed.host.getBodyYaw()) + (seed.side + 1) / 2 * (seed.side % 2 == 0 ? -1 : 1) * Math.PI / 2;
        return new Vector(Math.sin(yaw), 0, -Math.cos(yaw));
    }
    /** What the host loses in a second counts by its root, so five friends fill the seed about twice as fast as one, not five times. Skills hurt more than swings, so they feed it better. */
    private void drink(Seed seed) {
        Location at = seed.host.getLocation();
        seed.at = Targeting.chest(seed.host);
        seed.flow = seed.flow * .95 + seed.tally.take() / Math.max(1, dps(seed.cast.source));
        if (seed.flow < .02) seed.flow = 0;
        seed.growth = Math.min(WorldSeed.STAGES - 1, seed.growth + THIRST * Math.sqrt(seed.flow) / 20);
        WorldSeed.Growth tree = seed.tree;
        V heading = tree.anchor.direction().lerp(v(back(seed)), .25);
        tree.anchor.move(v(at));
        if (heading.length() > .1) tree.anchor.turn(heading);
        tree.since++;
        tree.sap = Math.min(1, seed.flow);
        tree.lift += ((targeting.ground(at, 0, 1) == null ? 1 : 0) - tree.lift) * .2;
        if (seed.stage() > tree.stage) tree.rise(seed.stage());
        if (tree.stage == WorldSeed.STAGES && ++seed.ripe >= RIPE && targeting.enemy(seed.cast.source, seed.host)) seed.mode.stop();
    }
    /** The host is gone. A dead one leaves two fruits, and the seed looks for the next. */
    private void leave(Seed seed) {
        LivingEntity host = seed.host;
        seed.host = null; seed.ripe = 0; seed.tree.anchor.end();
        if (host.isDead()) for (int i = 0; i < 2; i++) {
            Vector side = back(seed.tree).rotateAroundY(Math.PI * (i + .5)).multiply(1.1);
            Location hole = targeting.ground(seed.at.clone().add(side), 1, 20);
            if (hole == null || !targeting.clear(seed.at, hole.clone().add(0, .5, 0))) hole = targeting.ground(seed.at, 1, 20);
            if (hole == null || targeting.protectedAt(hole)) continue;
            var fruit = fruits.add(seed.cast, hole, seed.cast.value("fruit"), 4, FRUIT);
            show(seed.cast, hole, new Vector(0, 0, 1), new WorldSeed.Fruit(fruit.anchor, v(seed.at.clone().subtract(hole)), FRUIT + 10));
        }
        send(seed, heir(seed), WorldSeed.Tree.TAIL - 2);
        // Time enough to arrive and to drink, but not without end when one host after the other falls.
        int more = Math.min(FAREWELL - seed.mode.left(), FAREWELL - seed.lent);
        if (more > 0) { seed.lent += more; seed.mode.extend(more); if (seed.open) offer(seed); }
    }
    private static Vector back(WorldSeed.Growth tree) { V way = tree.anchor.direction(); return new Vector(way.x(), 0, way.z()); }
    private LivingEntity heir(Seed seed) { return targeting.around(seed.cast.source, seed.at, seed.cast.value("leap"), 6).stream().findFirst().orElse(null); }

    private void end(Seed seed, Mode.End how) {
        seeds.remove(seed.cast.source.getUniqueId(), seed);
        close(seed.cast);
        if (seed.pip != null) seed.pip.end();
        if (seed.host == null) return;
        seed.tree.anchor.end();
        if (how != Mode.End.BROKEN) reap(seed);
    }
    /** From the share of a fresh seed to the full power, steeper toward the end: waiting pays. */
    private static double worth(Cast cast, int stage) { double least = cast.value("least"); return least + (1 - least) * Math.pow((stage - 1) / (WorldSeed.STAGES - 1.0), 1.35); }
    private void reap(Seed seed) {
        Cast cast = seed.cast; Player source = cast.source; LivingEntity host = seed.host;
        int stage = seed.stage(); double reach = cast.value("reach");
        Location[] at = {host.getLocation()};
        Vector way = at[0].toVector().subtract(source.getLocation().toVector()).setY(0);
        if (way.lengthSquared() < .01) way = Targeting.flat(source);
        Anchor anchor = new Anchor(v(at[0]));
        var frame = VfxMath.Frame.facing(v(at[0]), v(way.normalize()), 0);
        show(cast, at[0], way, new WorldSeed.Harvest(anchor, seed.tree, reach, targeting.allies(source, at[0], reach).stream().map(friend -> frame.local(v(friend.getLocation()))).toArray(V[]::new)));
        every(cast, 1, 1, WorldSeed.Harvest.GATHER, i -> { if (!lost(seed, host)) { at[0] = host.getLocation(); anchor.move(v(at[0])); } });
        later(cast, WorldSeed.Harvest.GATHER, () -> {
            // Whoever stands closest pays for a host that fell in the very last moment.
            LivingEntity payer = lost(seed, host) ? targeting.around(source, at[0], 3).stream().findFirst().orElse(null) : host;
            if (payer != null) hit(cast, payer, cast.power() * worth(cast, stage));
            // Its pollen opens everything the gardener has planted around it.
            List<Plant> all = new ArrayList<>(garden(source).riding.values());
            plots.of(source).forEach(item -> all.add(item.data));
            for (Plant plant : all) if (plant.place().getWorld().equals(at[0].getWorld()) && plant.place().distance(at[0]) <= reach) { plant.growth = Math.max(plant.growth, STAGE * 2); plant.ripe = true; }
        });
        later(cast, WorldSeed.Harvest.RAIN, () -> {
            double least = cast.value("heal"), share = least + (cast.value("bounty") - least) * (stage - 1) / (WorldSeed.STAGES - 1);
            for (Player friend : targeting.allies(source, at[0], reach)) heal(cast, friend, share);
        });
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (!invested(source)) return;
        super.basicHit(source, target, damage);
        Plant rider = riding(source, target);
        if (rider != null) push(rider); else sow(proc(source, null), target, WILD, 1);
        for (var item : plots.near(source, target.getLocation(), 3)) push(item.data);
    }
    /** The plant of a fallen enemy drops to the ground and keeps growing there. */
    @Override public void killed(Player source, LivingEntity victim) {
        Plant rider = riding(source, victim);
        if (rider == null) return;
        garden(source).riding.remove(victim.getUniqueId()); buds.take(source, victim);
        Location ground = targeting.ground(victim.getLocation());
        if (ground == null || targeting.protectedAt(ground) || !alive(rider.cast)) return;
        Plant fallen = plant(rider.cast, ground, rider.k);
        fallen.growth = Math.min(rider.growth, STAGE * 2); fallen.offspring = rider.offspring;
    }
    @Override public void crouched(Player source, boolean down) {
        super.crouched(source, down);
        if (!down || drifting(source)) return;
        Flight flight = flights.get(source.getUniqueId());
        if (flight != null && now() - flight.since < 15) return;
        for (Player owner : targeting.allies(source, source.getLocation(), 24)) for (var cap : caps.near(owner, source.getLocation(), 3)) {
            if (cap.at.distance(source.getLocation()) > cap.data + .3 || now() - cap.born < NatureVfx.Mushroom.POP) continue;
            cap.anchor.phase++;
            source.setFallDistance(0);
            source.setVelocity(Targeting.flat(source).multiply(.35).setY(1.15));
            flights.put(source.getUniqueId(), new Flight(source, now(), now() + 120));
            return;
        }
    }
    @Override public String gauge(Player player) {
        String plants = plants(player), walker = walking(player);
        if (walker != null) plants = plants == null ? walker : walker + " " + plants;
        Seed seed = seeds.get(player.getUniqueId());
        if (seed == null) return plants;
        return seed.mode.bar((seed.host == null ? "§7世界樹 " : "§d世界樹 ") + seed.stage() + "/" + WorldSeed.STAGES) + (plants == null ? "" : " " + plants);
    }
    private String plants(Player player) {
        Garden garden = gardens.get(player.getUniqueId());
        if (garden == null) return null;
        List<Plant> all = new ArrayList<>(garden.riding.values());
        plots.of(player).forEach(item -> all.add(item.data));
        long open = all.stream().filter(p -> p.stage() == 3).count();
        return all.isEmpty() ? null : "§a植物 " + all.size() + (open == 0 ? "" : " §d滿開 " + open);
    }
    @Override protected void onTick(long now) {
        super.onTick(now);
        for (var flying = flights.values().iterator(); flying.hasNext(); ) {
            Flight flight = flying.next();
            flight.player.setFallDistance(0);
            if (flight.until <= now || flight.player.isDead() || now - flight.since > 10 && ((Entity) flight.player).isOnGround()) flying.remove();
        }
    }
    @Override protected void onClear() { super.onClear(); flights.clear(); }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) {
        Anchor a = new Anchor(V.ZERO);
        List<V> trio = List.of(new V(0, 0, 1.35), new V(1.17, 0, -.67), new V(-1.17, 0, -.67)), one = List.of(V.ZERO);
        return switch (skill) {
            case "nature_seed" -> new Preview(Timeline.of(160)
                    .add(0, new NatureVfx.Throw(trio.stream().map(at -> at.add(new V(0, 0, 6))).toList()), new V(0, 0, -6))
                    .add(NatureVfx.Throw.landing(0), new NatureVfx.Bed(trio, 112, 0, 40, 80))
                    .add(NatureVfx.Throw.landing(0) + 112, new NatureVfx.Blossoms(buds(trio, 3), REACH, false)), Stand.AHEAD);
            case "nature_petal" -> new Preview(new NatureVfx.Petals(9, 50), Stand.EYES);
            case "nature_bloom" -> {
                List<V> row = List.of(new V(3, 0, -2), new V(1.6, 0, 1.4), new V(-1.2, 0, 0), new V(-3.4, 0, 2), new V(-5, 0, -1.2));
                yield new Preview(Timeline.of(80).add(0, new NatureVfx.Bed(row, 20, -60, -30, -10)).add(20, new NatureVfx.Blossoms(buds(row, 3), REACH, true)), Stand.AHEAD);
            }
            case "nature_vine" -> {
                List<V> track = new ArrayList<>();
                for (double d = .6; d <= 13; d += NatureVfx.Vine.STEP) track.add(new V(0, 0, d));
                var vine = new NatureVfx.Vine(track);
                yield new Preview(Timeline.of(vine.duration()).each(t -> { if (t == 14) vine.hold(new V(.2, 0, 6), 1.8, 30); }).add(0, vine), Stand.FEET);
            }
            case "nature_rain" -> new Preview(Timeline.of(126).each(t -> { if (t >= 110) a.end(); }).add(0, new NatureVfx.Rain(a, 4, 124)).add(0, new NatureVfx.Bed(trio, 124, -10, 34, 68)), Stand.AHEAD);
            case "nature_mushroom" -> new Preview(Timeline.of(NatureVfx.Mushroom.LIFE + 14).each(t -> { if (t >= NatureVfx.Mushroom.LIFE) a.end(); }).add(0, new NatureVfx.Mushroom(a, 2.2)), Stand.AHEAD);
            case "nature_wind" -> new Preview(Timeline.of(96).each(t -> {
                a.phase = t < 30 ? 1 : t < 50 ? 2 : 3;
                if (t < 80) a.move(new V(Math.sin(t * .07) * 1.6, 0, -2.5 + t * .085)); else a.end();
            }).add(0, new NatureVfx.Whirl(a, 94)), Stand.AHEAD);
            case "nature_worldseed" -> {
                List<V> beds = List.of(new V(2.6, 0, -.6));
                int planted = WINDUP + 8, reap = planted + 128, burst = reap + WorldSeed.Harvest.GATHER;
                var tree = new WorldSeed.Growth(new Anchor(V.ZERO).turn(V.FORWARD), .6, 1.9, 1, true);
                V hand = new V(-.5, 1.15, -5.3), chest = new V(0, 1.1, 0);
                a.move(hand);
                yield new Preview(Timeline.of(burst + 46).each(t -> {
                    if (t <= planted) { double u = Math.max(0, t - WINDUP) / 8.0; a.move(hand.lerp(chest, u).add(new V(0, 4 * u * (1 - u), 0))); }
                    if (t == planted) a.end();
                    int grown = t - planted;
                    tree.since++; tree.sap = grown > 8 ? .8 : 0;
                    if (grown > 0 && grown % 25 == 0 && tree.stage < WorldSeed.STAGES) tree.rise(tree.stage + 1);
                    if (t == reap) tree.anchor.end();
                }).add(0, new WorldSeed.Straw(burst + 40), V.ZERO, new V(0, 0, -1)).add(0, new WorldSeed.Pip(a, 1, 60))
                        .add(planted, new WorldSeed.Tree(tree, 300)).add(reap, new WorldSeed.Harvest(new Anchor(V.ZERO), tree, 6))
                        .add(planted, new NatureVfx.Bed(beds, burst - planted, 10, 50, 90)).add(burst, new NatureVfx.Blossoms(buds(beds, 3), REACH, false)), Stand.AHEAD);
            }
            case "nature_drift" -> {
                List<V> spots = List.of(new V(1.2, 0, 0), new V(-.6, 0, 3), new V(.5, 0, 6));
                Timeline scene = Timeline.of(130);
                scene.each(t -> {
                    double up = out(span(t, Dandelion.PLUCK, Dandelion.UP)), way = smooth(span(t, Dandelion.UP - 4, 76));
                    a.move(new V(0, 4 * up - 4 * smooth(span(t, 80, 100)), -5 + 12 * way)); a.value = swell(span(t, Dandelion.UP, 80));
                    a.phase = t < 26 ? 0 : t < 42 ? 1 : t < 58 ? 2 : 3;
                    if (t == 80) a.end();
                }).add(0, new Dandelion(a, 120));
                for (int i = 0; i < 3; i++) scene.add(26 + i * 16, new Dandelion.Parachute(new V(i % 2 == 0 ? 1.2 : -1.2, 6.5, 0), 18, LANDS), spots.get(i)).add(44 + i * 16, new NatureVfx.Bed(spots.subList(i, i + 1), 84 - i * 16, 0, 40, 200));
                yield new Preview(scene, Stand.AHEAD);
            }
            case "nature_trap" -> {
                var trap = new Flytrap(a, 170, BITE);
                V prey = new V(.5, 0, .3);
                yield new Preview(Timeline.of(170).each(t -> {
                    if (t == 40 || t == 72) trap.grow(t == 40 ? 2 : 3);
                    if (t == 92) trap.snap(0, prey, 1.8, false);
                    if (t == 103 || t == 114 || t == 125) trap.chew(0);
                    if (t == 137) { trap.spit(0); a.end(); }
                }).add(0, trap), Stand.AHEAD);
            }
            case "nature_treant" -> {
                var body = new Treant.Body(a.turn(V.FORWARD.mul(-1)), 3);
                yield new Preview(Timeline.of(170).each(t -> {
                    double way = 3 * span(t, Treant.RISE + 4, 54);
                    a.move(new V(0, 0, 3 - way)); body.walked = way;
                    if (t == 58 || t == 98) body.slam();
                    if (t == 134) a.end();
                }).add(0, new NatureVfx.Bed(List.of(new V(0, 0, 3)), 3, -80, -50, -30)).add(0, new Treant(body, 160))
                        .add(58 + Treant.BLOW, new Treant.Quake(2.5, 3), new V(0, 0, -Treant.FIST * Treant.SIZE[3])).add(98 + Treant.BLOW, new Treant.Quake(2.5, 3), new V(0, 0, -Treant.FIST * Treant.SIZE[3]))
                        .add(138, new NatureVfx.Bed(one, 32, -80, -40, 0)), Stand.AHEAD);
            }
            case "nature_petal_burst" -> {
                List<V> print = List.of(new V(0, 0, -.9));
                yield new Preview(Timeline.of(100).add(0, new WorldSeed.Straw(60), V.ZERO, new V(0, 0, -1)).add(0, new NatureVfx.Ridden(1.9, 20, 18)).add(12, new NatureVfx.Petals(9, 50), new V(0, 1.6, -6))
                        .add(20, new NatureVfx.Blossoms(List.of(new NatureVfx.Bud(V.ZERO, 3, 1.8)), REACH, false)).add(20, new Windfall.Petalfall(), print.getFirst()).add(36, new NatureVfx.Bed(print, 64, 0, 40, 200)), Stand.AHEAD);
            }
            case "nature_rain_fruit" -> {
                List<V> pair = trio.subList(1, 3);
                Anchor[] cherry = {new Anchor(V.ZERO), new Anchor(V.ZERO)};
                var basket = new Windfall.Cherries(130);
                yield new Preview(Timeline.of(140).each(t -> {
                    if (t >= 110) a.end();
                    for (int i = 0; i < 2; i++) { if (t == 36 + i * 14) basket.add(pair.get(i).add(new V(0, 1.4, 0)), pair.get(i).add(new V(0, 0, -1.4)), cherry[i]); if (t == 100 + i * 10) { cherry[i].phase = 1; cherry[i].end(); } }
                }).add(0, new NatureVfx.Rain(a, 4, 124)).add(0, new NatureVfx.Bed(pair, 138, -60, -30, 14)).add(0, basket), Stand.AHEAD);
            }
            case "nature_vine_reel" -> {
                List<V> track = new ArrayList<>();
                for (double d = .6; d <= 13; d += NatureVfx.Vine.STEP) track.add(new V(0, 0, d));
                var vine = new NatureVfx.Vine(track); var reel = new Windfall.Reel(List.of(new V(.2, 0, 8)), 1.8);
                Anchor straw = new Anchor(V.ZERO);
                yield new Preview(Timeline.of(80).each(t -> {
                    if (t == 18) vine.hold(new V(.2, 0, 8), 1.8, 26);
                    double pull = in(span(t, 44, 44 + Windfall.Reel.PULL));
                    V at = new V(.2 * (1 - pull), 0, 8 - 5.5 * pull);
                    straw.move(at.sub(new V(.2, 0, 8)));
                    reel.place(0, at);
                }).add(0, new WorldSeed.Straw(80) { @Override public V offset() { return straw.at(); } }, new V(.2, 0, 8), new V(0, 0, -1)).add(0, vine).add(44, reel), Stand.FEET);
            }
            case "nature_growth" -> new Preview(new NatureVfx.Bed(trio, 100, 0, 30, 60), Stand.AHEAD);
            case "nature_reseed" -> new Preview(Timeline.of(110).add(0, new NatureVfx.Bed(one, 12, -60, -30, -20)).add(12, new NatureVfx.Blossoms(buds(one, 3), REACH, false)).add(18, new NatureVfx.Bed(one, 88, 0, 30, 60)), Stand.AHEAD);
            default -> null;
        };
    }
    private static List<NatureVfx.Bud> buds(List<V> places, int stage) { return places.stream().map(at -> new NatureVfx.Bud(at, stage, 0)).toList(); }
}
