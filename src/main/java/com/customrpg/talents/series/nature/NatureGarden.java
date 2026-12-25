package com.customrpg.talents.series.nature;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** What every skill of the gardener has in common: plants in the ground and on enemies, how they grow, and how they bloom. */
abstract class NatureGarden extends SeriesRuntime {
    /** Ticks from one stage to the next, and how long an open flower waits for an enemy before it blooms anyway. */
    static final int STAGE = 40, PATIENCE = 160;
    static final double REACH = 2.5;
    static final int HARVEST = 10;
    private static final int PUSH = 12, PLOTS = 4, SHOWN = 10, BEAT = 8;
    private static final double[] SHARE = {0, .4, .7, 1};
    static final double WILD = .2;
    private static final double TRIGGER = 1.9, BLOOM_HEAL = .02, SPLASH = .3;

    /** What a plant does that is no flower. It grows and is hastened like the others, but draws itself. */
    interface Habit {
        /** Every tick while it stands, after it has grown. */
        void tend();
        /** It has been taken out of the garden: its great moment. */
        void open();
        /** Whether a harvest would find anything here. */
        boolean worthy();
    }
    static final class Plant {
        Cast cast; double k, growth; boolean offspring, ripe; Habit habit;
        final LivingEntity host; final Location at; final MarkField.Spot spot;
        Plant(Cast cast, double k, Location at, LivingEntity host, long seed) { this.cast = cast; this.k = k; this.at = at; this.host = host; spot = new MarkField.Spot(v(at), seed); spot.count = 1; }
        int stage() { return Math.min(3, 1 + (int) (growth / STAGE)); }
        Location place() { return host == null ? at : host.getLocation(); }
    }
    /** Everything one player has planted. What stands in the ground is drawn by one effect. */
    static final class Garden {
        final Player owner; final Set<MarkField.Spot> spots = Collections.newSetFromMap(new IdentityHashMap<>());
        final Map<UUID, Plant> riding = new LinkedHashMap<>(); final List<Plant> ripe = new ArrayList<>();
        Anchor anchor; long shown, retry;
        Garden(Player owner) { this.owner = owner; }
    }
    final Marks buds = marks(NatureVfx::rider);
    final Placed<Plant> plots = this.<Plant>placed().onTick(item -> {
        Plant plant = item.data;
        grow(plant);
        if (plant.habit != null) { plant.habit.tend(); return; }
        double open = plant.growth - STAGE * 2;
        if (now() % BEAT == 0 && (plant.ripe || open >= PATIENCE || open >= SHOWN && !targeting.around(plant.cast.source, plant.at, TRIGGER, 2).isEmpty())) ripen(plant);
    });
    /** Where it rains, and how far. */
    final Placed<Double> rains = placed();
    final Map<UUID, Garden> gardens = new HashMap<>();

    NatureGarden(TalentRuntimes hub) { super(hub, TalentBranch.NATURE); }

    // ---- planting and growing

    Garden garden(Player owner) { return gardens.computeIfAbsent(owner.getUniqueId(), id -> new Garden(owner)); }
    int room(Player source) { return PLOTS + (int) passive(source, "nature_growth", "plots", 0) - away(source); }
    /** Plants that have left their place for a while and will want it back. */
    abstract int away(Player source);
    Plant riding(Player source, LivingEntity target) { Garden garden = gardens.get(source.getUniqueId()); return garden == null ? null : garden.riding.get(target.getUniqueId()); }

    /** Plants in the ground. A full garden lets its oldest plant bloom to make room. */
    Plant plant(Cast cast, Location at, double k) {
        List<Placed.Item<Plant>> own = plots.of(cast.source);
        for (int i = 0; i <= own.size() - room(cast.source); i++) ripen(own.get(i).data);
        Plant plant = new Plant(cast, k, at, null, cast.seed + own.size() * 31L);
        plots.add(cast, at, plant, 8, 6000);
        garden(cast.source);
        return plant;
    }
    /** Plants on an enemy, or lets the seed it already carries grow one stage. */
    void sow(Cast cast, LivingEntity target, double k, int stage) {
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
    void advance(Plant plant) { if (plant.stage() == 3) plant.ripe = true; else plant.growth += STAGE; }
    void push(Plant plant) { if (plant.stage() < 3 || plant.host != null) plant.growth += PUSH; }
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
    void ripen(Plant plant) {
        Player source = plant.cast.source;
        Garden garden = garden(source);
        if (plant.host == null) uproot(plant);
        else { garden.riding.remove(plant.host.getUniqueId()); buds.take(source, plant.host); }
        if (plant.habit != null) plant.habit.open(); else if (!garden.ripe.contains(plant)) garden.ripe.add(plant);
    }
    /** Takes a plant out of the ground without letting it bloom. */
    void uproot(Plant plant) { plots.of(plant.cast.source).stream().filter(item -> item.data == plant).findFirst().ifPresent(plots::remove); }

    // ---- blooming

    /** Opens plants one after the other. With a harvest cast every flower throws one more round of petals. */
    void open(Player source, List<Plant> ripe, Cast harvest) {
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

    // ---- clock

    @Override protected void onTick(long now) {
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
            List<Placed.Item<Plant>> standing = plots.of(garden.owner);
            for (var item : standing) {
                if (item.data.habit != null) continue;
                MarkField.Spot spot = item.data.spot;
                if (item.data.stage() != spot.count) { spot.count = item.data.stage(); spot.since = 0; } else spot.since++;
                garden.spots.add(spot);
            }
            if (!garden.spots.isEmpty()) draw(garden, now);
            else {
                if (garden.anchor != null) { garden.anchor.end(); garden.anchor = null; }
                if (garden.riding.isEmpty() && standing.isEmpty()) gardens.remove(garden.owner.getUniqueId());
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
    @Override protected void onClear() { gardens.values().forEach(this::abandon); gardens.clear(); }
}
