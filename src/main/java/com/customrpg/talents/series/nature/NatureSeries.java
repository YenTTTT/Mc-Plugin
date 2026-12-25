package com.customrpg.talents.series.nature;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Nature plants now and harvests later. Seeds stand in the ground or ride on enemies, grow through three stages by
 * themselves and bloom. Every skill plants, hastens or harvests, so the question is always whether to wait.
 */
public final class NatureSeries extends SeriesRuntime {
    /** Ticks from one stage to the next, and how long an open flower waits for an enemy before it blooms anyway. */
    static final int STAGE = 40, PATIENCE = 160;
    static final double REACH = 2.5;
    private static final int PUSH = 12, PLOTS = 4, HARVEST = 10, SHOWN = 10, BEAT = 8;
    private static final double[] SHARE = {0, .4, .7, 1};
    private static final double TRIGGER = 1.9, WILD = .2, BLOOM_HEAL = .02, SPLASH = .3;

    private static final class Plant {
        Cast cast; double k, growth; boolean offspring, ripe;
        final LivingEntity host; final Location at; final MarkField.Spot spot;
        Plant(Cast cast, double k, Location at, LivingEntity host, long seed) { this.cast = cast; this.k = k; this.at = at; this.host = host; spot = new MarkField.Spot(v(at), seed); spot.count = 1; }
        int stage() { return Math.min(3, 1 + (int) (growth / STAGE)); }
        Location place() { return host == null ? at : host.getLocation(); }
    }
    /** Everything one player has planted. What stands in the ground is drawn by one effect. */
    private static final class Garden {
        final Player owner; final Set<MarkField.Spot> spots = Collections.newSetFromMap(new IdentityHashMap<>());
        final Map<UUID, Plant> riding = new LinkedHashMap<>(); final List<Plant> ripe = new ArrayList<>();
        Anchor anchor; long shown, retry;
        Garden(Player owner) { this.owner = owner; }
    }
    private final Marks buds = marks(NatureVfx::rider);
    private final Placed<Plant> plots = this.<Plant>placed().onTick(item -> {
        Plant plant = item.data;
        grow(plant);
        double open = plant.growth - STAGE * 2;
        if (now() % BEAT == 0 && (plant.ripe || open >= PATIENCE || open >= SHOWN && !targeting.around(plant.cast.source, plant.at, TRIGGER, 2).isEmpty())) ripen(plant);
    });
    private final Placed<Double> rains = placed(), caps = placed();
    private final Map<UUID, Garden> gardens = new HashMap<>();
    /** Players thrown by a mushroom. Not tied to a cast, so nobody falls to death because the caster died meanwhile. */
    private record Flight(Player player, long since, long until) {}
    private final Map<UUID, Flight> flights = new HashMap<>();

    public NatureSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.NATURE);
        active("nature_seed", this::seed).value("range", 6, 24);
        active("nature_petal", this::petal).value("range", 4, 14).value("angle", 20, 120);
        active("nature_bloom", this::bloom).value("range", 8, 30);
        active("nature_vine", this::vine).value("range", 5, 16).value("root", .5, 2.5);
        active("nature_rain", this::rain).value("range", 6, 24).value("radius", 2, 7).value("duration", 2, 12).value("heal", 0, .02).value("slow", 0, .5).value("boost", 1, 5);
        active("nature_mushroom", this::mushroom).value("range", 6, 24).value("radius", 1, 4);
        active("nature_wind", this::wind).value("duration", 2, 7).value("pull", 1, 6);
        ultimate("nature_tree", this::tree).value("range", 8, 28).value("radius", 4, 9).value("heal", 0, .03);
        passive("nature_growth").value("speed", 0, 1).value("plots", 0, 2);
        passive("nature_reseed").value("share", 0, .6);
        passive("nature_shelter").value("shield", 0, .15).value("duration", 1, 10);
    }

    // ---- planting and growing

    private Garden garden(Player owner) { return gardens.computeIfAbsent(owner.getUniqueId(), id -> new Garden(owner)); }
    private int room(Player source) { return PLOTS + (int) passive(source, "nature_growth", "plots", 0); }
    private Plant riding(Player source, LivingEntity target) { Garden garden = gardens.get(source.getUniqueId()); return garden == null ? null : garden.riding.get(target.getUniqueId()); }

    /** Plants in the ground. A full garden lets its oldest plant bloom to make room. */
    private Plant plant(Cast cast, Location at, double k) {
        List<Placed.Item<Plant>> own = plots.of(cast.source);
        for (int i = 0; i <= own.size() - room(cast.source); i++) ripen(own.get(i).data);
        Plant plant = new Plant(cast, k, at, null, cast.seed + own.size() * 31L);
        plots.add(cast, at, plant, 8, 6000);
        garden(cast.source);
        return plant;
    }
    /** Plants on an enemy, or lets the seed it already carries grow one stage. */
    private void sow(Cast cast, LivingEntity target, double k, int stage) {
        if (target.isDead() || !alive(cast) || !targeting.enemy(cast.source, target)) return;
        Plant old = riding(cast.source, target);
        if (old != null) {
            if (k > old.k) { old.k = k; old.cast = cast; }
            advance(old);
            return;
        }
        if (buds.add(cast.source, target, stage, 3, 1200) == 0) return;
        Plant plant = new Plant(cast, k, target.getLocation(), target, target.getUniqueId().getLeastSignificantBits());
        plant.growth = (stage - 1) * STAGE;
        garden(cast.source).riding.put(target.getUniqueId(), plant);
    }
    /** One whole stage forward; a flower that is already open blooms. */
    private void advance(Plant plant) { if (plant.stage() == 3) plant.ripe = true; else plant.growth += STAGE; }
    private void push(Plant plant) { if (plant.stage() < 3 || plant.host != null) plant.growth += PUSH; }
    private void grow(Plant plant) {
        Player source = plant.cast.source;
        double speed = 1;
        if (plant.growth < STAGE * 2 || plant.host != null) {
            speed += passive(source, "nature_growth", "speed", 0);
            Location at = plant.place();
            for (var rain : rains.of(source))
                if (rain.at.getWorld().equals(at.getWorld()) && Math.hypot(rain.at.getX() - at.getX(), rain.at.getZ() - at.getZ()) <= rain.data && Math.abs(rain.at.getY() - at.getY()) < 4) speed *= rain.cast.value("boost");
        }
        plant.growth += speed;
    }
    /** Takes a plant out of the garden. Plants ripen on a common beat, so neighbours open in one effect. */
    private void ripen(Plant plant) {
        Player source = plant.cast.source;
        Garden garden = garden(source);
        if (plant.host == null) plots.of(source).stream().filter(item -> item.data == plant).findFirst().ifPresent(plots::remove);
        else { garden.riding.remove(plant.host.getUniqueId()); buds.take(source, plant.host); }
        if (!garden.ripe.contains(plant)) garden.ripe.add(plant);
    }

    // ---- blooming

    /** Opens plants one after the other. With a harvest cast every flower throws one more round of petals. */
    private void open(Player source, List<Plant> ripe, Cast harvest) {
        Location first = ripe.getFirst().place();
        var frame = VfxMath.Frame.facing(v(first), v(Targeting.flat(source)), 0);
        boolean chained = harvest != null && ripe.size() >= 3;
        var effect = new NatureVfx.Blossoms(ripe.stream().map(p -> new NatureVfx.Bud(frame.local(v(p.place())), p.stage(), p.host == null ? 0 : p.host.getHeight())).toList(), REACH, chained);
        show(harvest != null ? harvest : ripe.getFirst().cast, first, Targeting.flat(source), effect);
        Map<UUID, Integer> showered = new HashMap<>();
        List<Location> opened = new ArrayList<>();
        for (int i = 0; i < ripe.size(); i++) {
            Plant plant = ripe.get(i);
            int index = i, stage = plant.stage();
            later(harvest != null ? harvest : plant.cast, i * NatureVfx.Blossoms.GAP + NatureVfx.Blossoms.OPEN, () -> {
                Location at = plant.place();
                effect.place(index, frame.local(v(at)));
                burst(plant, at, stage);
                if (harvest == null) return;
                Set<LivingEntity> touched = new LinkedHashSet<>(targeting.around(source, at, REACH, 3));
                if (chained && !opened.isEmpty()) touched.addAll(between(source, opened.getLast(), at));
                opened.add(at);
                int rank = 0;
                for (LivingEntity target : touched) if (showered.merge(target.getUniqueId(), 1, Integer::sum) <= 3) hit(harvest, target, harvest.power() * .2 * (rank++ == 0 ? 1 : SECONDARY));
            });
        }
    }
    /** Enemies on the garland between two flowers. */
    private List<LivingEntity> between(Player source, Location from, Location to) {
        Vector way = to.toVector().subtract(from.toVector());
        double length = way.length();
        if (length < .1 || length > 24) return List.of();
        Location low = from.clone().add(0, .8, 0);
        return targeting.along(source, low, way, targeting.reach(low, way, length), .9);
    }
    private void burst(Plant plant, Location at, int stage) {
        Cast cast = plant.cast; Player source = cast.source;
        double share = SHARE[stage];
        if (plant.host != null) hit(cast, plant.host, plant.k * share);
        boolean first = plant.host == null;
        for (LivingEntity target : targeting.around(source, at, REACH, 3)) {
            if (target.equals(plant.host)) continue;
            hit(cast, target, plant.k * share * (first ? 1 : plant.host == null ? SECONDARY : SPLASH));
            first = false;
        }
        for (Player friend : targeting.allies(source, at, REACH + .5)) {
            heal(cast, friend, BLOOM_HEAL * share);
            if (!knows(source, "nature_shelter")) continue;
            Cast shade = proc(source, "nature_shelter");
            // A grant replaces the one before, and a sprout must not take away what a flower gave.
            double worth = shade.value("shield") * share;
            if (hub.shieldLeft(source, friend, shade.skill) <= friend.getMaxHealth() * worth * support(source)) shield(shade, friend, worth, shade.ticks("duration"));
        }
        if (stage < 3 || plant.offspring || plant.host != null || !knows(source, "nature_reseed") || plots.of(source).size() >= room(source)) return;
        Location ground = targeting.ground(at);
        if (ground == null || targeting.protectedAt(ground)) return;
        Cast child = proc(source, "nature_reseed");
        plant(child, ground, plant.k * child.value("share")).offspring = true;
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
        every(cast, 2, 1, NatureVfx.Petals.FLIGHT, i -> {
            for (LivingEntity target : targeting.cone(cast.source, eye, aim, range * NatureVfx.Petals.way(i + 2.0), angle)) {
                if (!seen.add(target)) continue;
                hit(cast, target, cast.power() * .65 * (seen.size() == 1 ? 1 : SECONDARY));
                sow(cast, target, cast.power() * .35, 1);
            }
        });
        return true;
    }
    private boolean bloom(Cast cast) {
        Garden garden = gardens.get(cast.source.getUniqueId());
        List<Plant> left = new ArrayList<>();
        if (garden != null) { plots.of(cast.source).forEach(item -> left.add(item.data)); left.addAll(garden.riding.values()); }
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
        open(cast.source, row, cast);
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
        Set<LivingEntity> seen = new HashSet<>(); Set<Plant> fed = new HashSet<>();
        every(cast, NatureVfx.Vine.WINDUP, 1, track.size(), i -> {
            Location head = track.get(i);
            for (LivingEntity target : targeting.around(cast.source, head, 1.1, 2.2)) {
                if (!seen.add(target)) continue;
                hit(cast, target, cast.power() * .85 * (seen.size() == 1 ? 1 : SECONDARY));
                if (seen.size() <= 3 && controls.root(cast.source, target, cast.ticks("root"))) effect.hold(frame.local(v(target.getLocation())), target.getHeight(), cast.ticks("root"));
                Plant rider = riding(cast.source, target);
                if (rider != null && fed.add(rider)) advance(rider);
            }
            for (var item : plots.near(cast.source, head, 1.7)) if (fed.add(item.data)) advance(item.data);
            if (i == track.size() - 1) plant(cast, head, cast.power() * .15);
        });
        return true;
    }
    private boolean rain(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        int ticks = cast.ticks("duration");
        var cloud = rains.add(cast, at, radius, 1, ticks + 1);
        show(cast, at, Targeting.flat(cast.source), new NatureVfx.Rain(cloud.anchor, radius, ticks + NatureVfx.Rain.TAIL));
        every(cast, 20, 20, ticks / 20, i -> {
            if (cloud.gone()) return;
            for (Player friend : targeting.allies(cast.source, at, radius)) heal(cast, friend, cast.value("heal"));
            for (LivingEntity target : targeting.around(cast.source, at, radius, 3)) controls.slow(cast.source, target, cast.value("slow"), 25);
        });
        return true;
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
    private boolean tree(Cast cast) {
        Location aimed = targeting.aimGround(cast.source, cast.value("range"));
        if (aimed == null) return noGround(cast.source);
        // Behind the aimed place, so the trunk does not hide the enemy it was meant for.
        Location behind = targeting.ground(aimed.clone().add(Targeting.flat(cast.source).multiply(2.6)));
        Location at = behind != null && !targeting.protectedAt(behind) && targeting.clear(aimed.clone().add(0, .9, 0), behind.clone().add(0, .9, 0)) ? behind : aimed;
        double radius = cast.value("radius"), k = cast.power();
        show(cast, at, Targeting.flat(cast.source), new NatureVfx.Tree(radius));
        later(cast, NatureVfx.Tree.ROOTS, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, radius, 6), k * .08)) controls.root(cast.source, target, 40);
        });
        later(cast, NatureVfx.Tree.TRUNK, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, radius, 6), k * .2)) {
                if (target.getLocation().distance(at) < 2.4) shove(cast, target, at, .5, .3);
                sow(cast, target, k * .05, 1);
            }
        });
        later(cast, NatureVfx.Tree.CROWN, () -> {
            List<Plant> all = new ArrayList<>(garden(cast.source).riding.values());
            plots.of(cast.source).forEach(item -> all.add(item.data));
            for (Plant plant : all) if (plant.place().getWorld().equals(at.getWorld()) && plant.place().distance(at) <= radius + 1) { plant.growth = Math.max(plant.growth, STAGE * 2); plant.ripe = true; }
        });
        every(cast, NatureVfx.Tree.LASH, NatureVfx.Tree.BEAT, NatureVfx.Tree.LASHES, i -> {
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, radius, 6), k * .07)) sow(cast, target, k * .05, 1);
            for (Player friend : targeting.allies(cast.source, at, radius)) heal(cast, friend, cast.value("heal"));
        });
        later(cast, NatureVfx.Tree.FALL, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, radius, 6), k * .2)) controls.slow(cast.source, target, .4, 40);
        });
        return true;
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (!invested(source)) return;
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
        if (!down) return;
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
        Garden garden = gardens.get(player.getUniqueId());
        if (garden == null) return null;
        List<Plant> all = new ArrayList<>(garden.riding.values());
        plots.of(player).forEach(item -> all.add(item.data));
        long open = all.stream().filter(p -> p.stage() == 3).count();
        return all.isEmpty() ? null : "§a植物 " + all.size() + (open == 0 ? "" : " §d滿開 " + open);
    }
    @Override protected void onTick(long now) {
        for (var flying = flights.values().iterator(); flying.hasNext(); ) {
            Flight flight = flying.next();
            flight.player.setFallDistance(0);
            if (flight.until <= now || flight.player.isDead() || now - flight.since > 10 && ((Entity) flight.player).isOnGround()) flying.remove();
        }
        for (Garden garden : List.copyOf(gardens.values())) {
            for (Plant plant : List.copyOf(garden.riding.values())) {
                if (plant.host.isDead() || !plant.host.isValid() || !alive(plant.cast)) { garden.riding.remove(plant.host.getUniqueId()); buds.take(garden.owner, plant.host); continue; }
                grow(plant);
                if (now % BEAT == 0 && (plant.ripe || plant.growth >= STAGE * 3)) { ripen(plant); continue; }
                int shown = buds.count(garden.owner, plant.host);
                if (plant.stage() > shown) buds.add(garden.owner, plant.host, plant.stage() - shown, 3, 1200);
            }
            while (!garden.ripe.isEmpty()) {
                List<Plant> row = List.copyOf(garden.ripe.subList(0, Math.min(HARVEST, garden.ripe.size())));
                garden.ripe.removeAll(row);
                open(garden.owner, row, null);
            }
            garden.spots.clear();
            for (var item : plots.of(garden.owner)) {
                MarkField.Spot spot = item.data.spot;
                if (item.data.stage() != spot.count) { spot.count = item.data.stage(); spot.since = 0; } else spot.since++;
                garden.spots.add(spot);
            }
            if (!garden.spots.isEmpty()) draw(garden, now);
            else {
                if (garden.anchor != null) { garden.anchor.end(); garden.anchor = null; }
                if (garden.riding.isEmpty()) gardens.remove(garden.owner.getUniqueId());
            }
        }
    }
    private void draw(Garden garden, long now) {
        if (hub.stage() == null || now < garden.retry) return;
        Location at = garden.owner.getLocation();
        if (garden.anchor != null && now - garden.shown < VfxRuntime.MAX_DURATION) { garden.anchor.move(v(at)); return; }
        garden.anchor = new Anchor(v(at)); garden.shown = now;
        if (show(proc(garden.owner, null), at, new Vector(0, 0, 1), new MarkField(garden.anchor, garden.spots, NatureVfx::plant), VisualStage.ULTIMATE) == null) { garden.anchor = null; garden.retry = now + 20; }
    }
    private void abandon(Garden garden) { if (garden.anchor != null) garden.anchor.end(); garden.riding.clear(); garden.ripe.clear(); garden.spots.clear(); }
    @Override protected void onCancel(Player player) { Garden garden = gardens.remove(player.getUniqueId()); if (garden != null) abandon(garden); }
    @Override protected void onForget(LivingEntity target) { for (Garden garden : gardens.values()) garden.riding.remove(target.getUniqueId()); }
    @Override protected void onClear() { gardens.values().forEach(this::abandon); gardens.clear(); flights.clear(); }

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
            case "nature_tree" -> new Preview(new NatureVfx.Tree(7), Stand.AHEAD);
            case "nature_growth" -> new Preview(new NatureVfx.Bed(trio, 100, 0, 30, 60), Stand.AHEAD);
            case "nature_reseed" -> new Preview(Timeline.of(110).add(0, new NatureVfx.Bed(one, 12, -60, -30, -20)).add(12, new NatureVfx.Blossoms(buds(one, 3), REACH, false)).add(18, new NatureVfx.Bed(one, 88, 0, 30, 60)), Stand.AHEAD);
            default -> null;
        };
    }
    private static List<NatureVfx.Bud> buds(List<V> places, int stage) { return places.stream().map(at -> new NatureVfx.Bud(at, stage, 0)).toList(); }
}
