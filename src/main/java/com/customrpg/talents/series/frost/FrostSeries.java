package com.customrpg.talents.series.frost;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.series.frost.FrostVfx.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.*;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Frost works with light. Crystals stand on the field and pass every ray on to whoever is near; cold hits lay
 * frost, and light breaks the frozen. So the question is always where the next crystal should stand.
 */
public final class FrostSeries extends SeriesRuntime {
    private static final int FULL = 5, LAYER_TICKS = 140, FREEZE = 50, CRYSTALS = 3, CRYSTAL_TICKS = 280, RAYS = 3;
    /** Ticks the light needs from one crystal to the next, and how often one use of light may strike the same enemy. */
    private static final int HOP = 2, STRIKES = 4;
    private static final double CHILL = .06, REFRACTED = .6, REPEATED = .4, SHATTER = .4, REACH = 10, CATCH = 1.5;

    private final Marks frost = marks(FrostVfx::frost);
    private final Placed<Crystal> crystals = placed();
    /** The crystals of one player as the single effect that draws them sees them, the breaking ones included. */
    private static final class Garden {
        final Player owner; final Set<Crystal> crystals = new LinkedHashSet<>(); Anchor anchor; long shown, retry, remnant;
        Garden(Player owner) { this.owner = owner; }
    }
    private static final class Ring {
        final Cast cast; final Anchor anchor; final Mirrors view; final VfxMath.Frame frame; final long born; long next;
        Ring(Cast cast, Anchor anchor, Mirrors view, VfxMath.Frame frame, long born) { this.cast = cast; this.anchor = anchor; this.view = view; this.frame = frame; this.born = born; }
    }
    private final Map<UUID, Garden> gardens = new HashMap<>();
    private final Map<UUID, Ring> rings = new HashMap<>();
    /** Everyone who has laid frost on somebody; their targets are kept slow. */
    private final Map<UUID, Player> winters = new HashMap<>();

    public FrostSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.FROST);
        active("frost_shard", this::shard).value("range", 8, 32);
        active("frost_nova", this::thorns).value("range", 6, 16);
        active("frost_step", this::slide).value("distance", 3, 12).value("life", 2, 12).value("radius", 1.5, 5);
        active("frost_mirror", this::mirrors).value("duration", 2, 12).value("shield", 0, .15);
        active("frost_lance", this::cross).value("range", 6, 24).value("hold", .4, 2.5).value("reach", 4, 16);
        active("frost_blizzard", this::blizzard).value("range", 6, 24).value("radius", 2, 6).value("duration", 2, 8);
        active("frost_prism", this::prism).value("range", 6, 24).value("life", 4, 20);
        ultimate("frost_crown", this::crown).value("range", 8, 30).value("radius", 4, 8);
        passive("frost_facets").value("crystals", 0, 3).value("rays", 0, 4);
        passive("frost_splinter").value("radius", 2, 8).value("targets", 1, 6).value("layers", 1, 4);
        passive("frost_remnant").value("life", 2, 14);
        crystals.onExpire(item -> { if (item.data.kind == Kind.STATUE) burst(item); });
    }

    // ---- frost

    /** Lays frost. True when this closed the ice around the target. */
    private boolean chill(Cast cast, LivingEntity target, int layers) {
        Player source = cast.source;
        int before = frost.count(source, target);
        if (target.isDead() || before >= FULL) return false;
        boolean full = before + layers >= FULL;
        int count = frost.add(source, target, layers, FULL, full ? FREEZE : LAYER_TICKS);
        if (count == 0) return false;
        winters.put(source.getUniqueId(), source);
        controls.slow(source, target, CHILL * count, 14);
        if (full) controls.root(source, target, FREEZE);
        return full;
    }
    private boolean frozen(Player source, LivingEntity target) { return frost.count(source, target) >= FULL; }
    /** Breaks frozen enemies. Each one is struck once more, and whoever stands beside it as well. */
    private void shatter(Cast cast, List<LivingEntity> broken) {
        Player source = cast.source;
        Location middle = broken.getFirst().getLocation();
        var frame = VfxMath.Frame.facing(v(middle), V.FORWARD, 0);
        List<Shatter.Block> blocks = new ArrayList<>();
        broken.forEach(target -> frost.take(source, target));
        // However many break at once, the flying ice strikes each enemy only once.
        Set<LivingEntity> grazed = new HashSet<>();
        for (LivingEntity target : broken) {
            Location at = target.getLocation();
            hit(cast, target, SHATTER);
            for (LivingEntity near : targeting.around(source, at, Shatter.RADIUS, 3)) if (!near.equals(target) && grazed.add(near)) hit(cast, near, SHATTER * SECONDARY);
            List<LivingEntity> seeds = List.of();
            if (knows(source, "frost_splinter")) {
                seeds = targeting.around(source, at, passive(source, "frost_splinter", "radius", 0), 4).stream().filter(t -> !broken.contains(t) && !frozen(source, t))
                        .limit((long) passive(source, "frost_splinter", "targets", 0)).toList();
                List<LivingEntity> reached = seeds;
                int layers = (int) passive(source, "frost_splinter", "layers", 0);
                if (!seeds.isEmpty()) later(cast, Shatter.FLIGHT, () -> reached.forEach(t -> chill(cast, t, layers)));
            }
            blocks.add(new Shatter.Block(frame.local(v(at)), target.getWidth(), target.getHeight(), seeds.stream().map(t -> frame.local(v(Targeting.chest(t)))).toList()));
        }
        show(cast, middle, new Vector(0, 0, 1), new Shatter(blocks));
        remnant(source, middle);
    }
    /** What is left of the ice stands on as a crystal; a big break leaves only one. */
    private void remnant(Player source, Location at) {
        if (!knows(source, "frost_remnant")) return;
        Garden garden = garden(source);
        if (garden.remnant > now()) return;
        garden.remnant = now() + 10;
        Cast cast = proc(source, "frost_remnant");
        plant(cast, targeting.ground(at), Kind.CLUSTER, Targeting.flat(source), cast.ticks("life"));
    }

    // ---- crystals

    private int limit(Player source) { return CRYSTALS + (int) passive(source, "frost_facets", "crystals", 0); }
    private Garden garden(Player source) { return gardens.computeIfAbsent(source.getUniqueId(), id -> new Garden(source)); }
    private static Location heart(Placed.Item<Crystal> item) { return item.at.clone().add(0, item.data.kind.heart, 0); }
    private Placed.Item<Crystal> plant(Cast cast, Location at, Kind kind, Vector facing, int ticks) {
        if (at == null || targeting.protectedAt(at)) return null;
        Player source = cast.source;
        // Light never comes back from a crystal left far behind, and no effect reaches that far.
        for (var item : crystals.of(source)) if (!item.at.getWorld().equals(at.getWorld()) || item.at.distance(at) > 28) crystals.remove(item);
        // The big prism is worth more than a common crystal, so it goes last.
        for (var own = crystals.of(source); own.size() >= limit(source); own = crystals.of(source)) {
            var oldest = own.stream().filter(i -> i.data.kind != Kind.PRISM).findFirst().orElse(own.getFirst());
            crystals.remove(oldest);
            if (oldest.data.kind == Kind.STATUE) burst(oldest);
        }
        Crystal crystal = new Crystal(kind, v(at), v(facing), cast.seed ^ now(), now(), ticks);
        garden(source).crystals.add(crystal);
        return crystals.add(cast, at, crystal, limit(source), ticks);
    }
    /** Brings the drawn crystals up to date and keeps their effect running. False when there is nothing left to show. */
    private boolean tend(Garden garden, long now) {
        var live = crystals.of(garden.owner);
        for (Crystal crystal : garden.crystals) { crystal.age = (int) (now - crystal.born); crystal.gone = true; }
        for (var item : live) { item.data.gone = false; item.data.left = Math.min(1, item.left(now) / (double) item.data.life); }
        for (Crystal crystal : garden.crystals) if (crystal.gone && crystal.ended < 0) crystal.ended = crystal.age;
        garden.crystals.removeIf(crystal -> crystal.ended >= 0 && crystal.age - crystal.ended > Crystal.BREAK);
        if (garden.crystals.isEmpty()) { if (garden.anchor != null) garden.anchor.end(); garden.anchor = null; return garden.remnant > now; }
        V at = garden.crystals.stream().reduce((a, b) -> b).orElseThrow().at;
        if (garden.anchor != null && now - garden.shown < VfxRuntime.MAX_DURATION && garden.anchor.start().sub(at).length() < 40) { garden.anchor.move(at); return true; }
        if (hub.stage() == null || now < garden.retry) return true;
        if (garden.anchor != null) garden.anchor.end();
        garden.anchor = new Anchor(at); garden.shown = now;
        Location place = new Location(garden.owner.getWorld(), at.x(), at.y(), at.z());
        if (show(proc(garden.owner, null), place, new Vector(0, 0, 1), new Field(garden.anchor, garden.crystals), VisualStage.ULTIMATE) == null) { garden.anchor = null; garden.retry = now + 20; }
        return true;
    }

    // ---- light

    /** One use of light: where it has been, whom it has struck, and how often it may still branch off. */
    private final class Light {
        final Cast cast; final double k; final Rays view = new Rays(); final VfxMath.Frame frame;
        final Set<Crystal> lit = new HashSet<>(); final Map<UUID, Integer> struck = new HashMap<>(); final Set<UUID> fresh = new HashSet<>();
        int left; LivingEntity aim;
        Light(Cast cast, double k, Location from, Vector facing) {
            this.cast = cast; this.k = k; left = RAYS + (int) passive(cast.source, "frost_facets", "rays", 0);
            frame = VfxMath.Frame.facing(v(from), v(facing), 0);
            show(cast, from, facing, view);
        }
        V local(Location at) { return frame.local(v(at)); }
        int struck(LivingEntity target) { return struck.getOrDefault(target.getUniqueId(), 0); }
    }
    private void strike(Light light, LivingEntity target, double share) {
        Cast cast = light.cast; UUID id = target.getUniqueId();
        int times = light.struck.merge(id, 1, Integer::sum);
        if (times > STRIKES) return;
        // Light does not break the ice it has just made itself.
        boolean breaks = frozen(cast.source, target) && !light.fresh.contains(id);
        if (!hit(cast, target, light.k * share * (times == 1 ? 1 : REPEATED))) return;
        if (breaks) shatter(cast, List.of(target)); else if (chill(cast, target, 1)) light.fresh.add(id);
    }
    /** Sends light off. It goes through enemies and ends in the first crystal it meets, or in one close to its end. */
    private void shine(Light light, Location from, V start, Vector direction, double range) {
        Player source = light.cast.source;
        Vector way = direction.clone().normalize();
        double length = targeting.reach(from, way, range);
        Placed.Item<Crystal> caught = null;
        for (var item : crystals.of(source)) {
            double met = item.at.getWorld().equals(from.getWorld()) ? touch(item, from, way, length) : -1;
            if (met >= 0) { length = met; caught = item; }
        }
        Location end = from.clone().add(way.clone().multiply(length));
        if (caught == null) caught = crystals.near(source, end, 4).stream().filter(i -> heart(i).distance(end) <= CATCH && targeting.clear(from, heart(i))).findFirst().orElse(null);
        light.view.ray(start, light.local(caught == null ? end : heart(caught)), 0, 1);
        List<LivingEntity> met = targeting.along(source, from, way, length, .4);
        for (int i = 0; i < met.size(); i++) strike(light, met.get(i), i == 0 ? 1 : SECONDARY);
        if (caught == null) return;
        Placed.Item<Crystal> next = caught;
        light.lit.add(next.data);
        later(light.cast, HOP, () -> refract(light, next, way));
    }
    /** How far along its way the light meets a crystal; negative when it passes by. */
    private static double touch(Placed.Item<Crystal> item, Location from, Vector way, double length) {
        double r = item.data.kind == Kind.PRISM ? .95 : .7;
        BoundingBox box = new BoundingBox(item.at.getX() - r, item.at.getY() - .1, item.at.getZ() - r, item.at.getX() + r, item.at.getY() + item.data.kind.height + .2, item.at.getZ() + r);
        if (box.contains(from.toVector())) return 0;
        RayTraceResult ray = box.rayTrace(from.toVector(), way, length);
        return ray == null ? -1 : ray.getHitPosition().distance(from.toVector());
    }
    /** A crystal passes the light on: to the next crystal, and to the enemies around it. */
    private void refract(Light light, Placed.Item<Crystal> item, Vector way) {
        if (item.gone()) return;
        Player source = light.cast.source;
        Location heart = heart(item); V from = light.local(heart);
        item.data.lit = item.data.age = (int) (now() - item.data.born);
        var next = crystals.near(source, item.at, REACH).stream().filter(i -> !light.lit.contains(i.data) && targeting.clear(heart, heart(i))).findFirst().orElse(null);
        if (next != null) {
            light.lit.add(next.data);
            Vector on = heart(next).toVector().subtract(heart.toVector());
            light.view.ray(from, light.local(heart(next)), 0, .85);
            for (LivingEntity target : targeting.along(source, heart, on, on.length(), .4)) strike(light, target, REFRACTED);
            later(light.cast, HOP, () -> refract(light, next, on));
        }
        boolean prism = item.data.kind == Kind.PRISM;
        List<LivingEntity> near = new ArrayList<>(targeting.around(source, item.at, REACH, 6));
        near.removeIf(t -> light.struck(t) >= STRIKES);
        near.sort(Comparator.<LivingEntity>comparingInt(light::struck).thenComparingInt(t -> t.equals(light.aim) ? 0 : 1));
        // The big prism always makes three rays, even out of the last bit of light.
        int fan = prism ? 3 : Math.min(2, light.left), sent = 0;
        for (; sent < fan && sent < (prism ? 3 : near.size()) && !near.isEmpty(); sent++) {
            LivingEntity target = near.get(sent % near.size());
            light.view.ray(from, light.local(Targeting.chest(target)), prism ? sent + 1 : 0, .75);
            strike(light, target, REFRACTED);
            if (!prism) light.left--;
        }
        if (sent > 0 || next != null && !prism) return;
        // Nobody there: the light leaves the crystal and is lost.
        for (int i = 0; i < (prism ? 3 : 1); i++) {
            Vector out = way.clone().setY(0).lengthSquared() < .01 ? Targeting.flat(source) : way.clone().setY(0).normalize();
            out.rotateAroundY(prism ? (i - 1) * .5 : .35).setY(.12).normalize();
            light.view.ray(from, light.local(heart.clone().add(out.clone().multiply(targeting.reach(heart, out, 4.5)))), prism ? i + 1 : 0, .5);
        }
    }

    // ---- skills

    private boolean shard(Cast cast) {
        Player source = cast.source;
        Light light = new Light(cast, cast.power(), source.getEyeLocation(), Targeting.flat(source));
        lens(light, source);
        later(cast, Rays.LENS, () -> {
            Location eye = source.getEyeLocation();
            light.aim = targeting.aim(source, cast.value("range"));
            shine(light, eye, lens(light, source), eye.getDirection(), cast.value("range"));
        });
        return true;
    }
    /** Holds the lens in front of the right hand, wherever the caster looks. */
    private V lens(Light light, Player source) {
        Location eye = source.getEyeLocation(); V way = v(eye.getDirection());
        V hand = light.frame.local(VfxMath.Frame.facing(v(eye), way, Math.toRadians(eye.getYaw())).point(new V(-.45, -.38, .95)));
        light.view.lens(hand, light.frame.local(way.add(light.frame.origin())));
        return hand;
    }
    private boolean thorns(Cast cast) {
        Player source = cast.source;
        Location start = targeting.ground(source.getLocation(), 1, 3);
        if (start == null) return noGround(source);
        LivingEntity prey = targeting.aim(source, cast.value("range") + 2);
        Vector way = Targeting.flat(source);
        Thorns view = new Thorns();
        show(cast, start, way, view);
        creep(cast, view, VfxMath.Frame.facing(v(start), v(way), 0), start, way, prey, cast.count("range"), new HashSet<>());
        return true;
    }
    /** One thorn per tick. It bends toward the prey and goes straight on when there is none. */
    private void creep(Cast cast, Thorns view, VfxMath.Frame frame, Location head, Vector way, LivingEntity prey, int left, Set<LivingEntity> seen) {
        later(cast, 1, () -> {
            Player source = cast.source;
            boolean hunting = prey != null && targeting.enemy(source, prey);
            Vector toward = hunting ? prey.getLocation().toVector().subtract(head.toVector()).setY(0) : way;
            if (hunting && toward.length() < 1.3) { bloom(cast, view, frame, prey.getLocation(), way, prey, seen); return; }
            Vector next = bend(way, toward, .55);
            Location at = left <= 0 ? null : targeting.ground(head.clone().add(next), 1, 3);
            if (at == null || !targeting.clear(head.clone().add(0, .5, 0), at.clone().add(0, .5, 0))) { bloom(cast, view, frame, head, way, null, seen); return; }
            view.grow(frame.local(v(at)));
            for (LivingEntity target : targeting.around(source, at, .8, 2)) if (!target.equals(prey) && seen.add(target) && hit(cast, target, cast.power() * (hunting || seen.size() > 1 ? SECONDARY : 1))) chill(cast, target, 2);
            creep(cast, view, frame, at, next, prey, left - 1, seen);
        });
    }
    private static Vector bend(Vector way, Vector toward, double most) {
        if (toward.lengthSquared() < 1e-4) return way;
        double turn = Math.atan2(toward.getX(), toward.getZ()) - Math.atan2(way.getX(), way.getZ());
        turn = Math.atan2(Math.sin(turn), Math.cos(turn));
        return way.clone().rotateAroundY(Math.clamp(turn, -most, most));
    }
    private void bloom(Cast cast, Thorns view, VfxMath.Frame frame, Location at, Vector way, LivingEntity prey, Set<LivingEntity> seen) {
        Player source = cast.source;
        Location floor = Optional.ofNullable(targeting.ground(at, 1, 3)).orElse(at);
        view.bloom(frame.local(v(floor)));
        List<LivingEntity> pierced = new ArrayList<>(targeting.around(source, floor, Thorns.BLOOM, 3));
        pierced.removeIf(seen::contains);
        if (prey != null && pierced.remove(prey)) pierced.addFirst(prey);
        for (int i = 0; i < pierced.size(); i++) if (hit(cast, pierced.get(i), cast.power() * (i == 0 && (prey != null || seen.isEmpty()) ? 1 : SECONDARY))) {
            chill(cast, pierced.get(i), 2);
            controls.push(pierced.get(i), new Vector(0, .34, 0));
        }
        // Behind the prey, so that the next ray goes through it into the crystal.
        Location behind = floor.clone().add(way.clone().multiply(prey == null ? 0 : 1.5));
        Location spot = targeting.clear(floor.clone().add(0, .6, 0), behind.clone().add(0, .6, 0)) ? targeting.ground(behind, 1, 2) : null;
        plant(cast, spot == null ? floor : spot, Kind.CLUSTER, way, CRYSTAL_TICKS);
    }
    /** Where the player is steering, or ahead when no key is pressed. */
    private static Vector steer(Player player) {
        Vector ahead = Targeting.flat(player), left = new Vector(ahead.getZ(), 0, -ahead.getX());
        var keys = player.getCurrentInput();
        if (keys == null) return ahead;
        Vector way = ahead.clone().multiply((keys.isForward() ? 1 : 0) - (keys.isBackward() ? 1 : 0)).add(left.multiply((keys.isLeft() ? 1 : 0) - (keys.isRight() ? 1 : 0)));
        return way.lengthSquared() < .01 ? ahead : way.normalize();
    }
    private boolean slide(Cast cast) {
        Player source = cast.source;
        Vector way = steer(source);
        double distance = cast.value("distance");
        Location goal = targeting.slide(source, way, distance);
        if (goal == null) return refuse(source, "前面被擋住了。");
        List<V> track = new ArrayList<>();
        var frame = VfxMath.Frame.facing(v(cast.origin), v(way), 0);
        double length = goal.distance(cast.origin);
        for (double d = .5; d <= length; d += Slide.PACE) {
            Location floor = targeting.ground(cast.origin.clone().add(way.clone().multiply(d)), 2, 3);
            if (floor != null) track.add(frame.local(v(floor)));
        }
        show(cast, cast.origin, way, new Slide(track));
        int life = cast.ticks("life");
        Location feet = targeting.ground(cast.origin, 1, 3);
        var statue = plant(cast, feet == null ? cast.origin : feet, Kind.STATUE, Targeting.flat(source), life);
        if (statue != null) again(cast, life, () -> { if (!statue.gone()) { crystals.remove(statue); burst(statue); } });
        return rush(cast, way, distance, Slide.TICKS, null, null);
    }
    private void burst(Placed.Item<Crystal> statue) {
        Cast cast = statue.cast; double radius = cast.value("radius");
        show(cast, statue.at, new Vector(0, 0, 1), new Burst(radius));
        for (LivingEntity target : hitAll(cast, targeting.around(cast.source, statue.at, radius, 3), cast.power())) { chill(cast, target, 2); shove(cast, target, statue.at, .35, .2); }
    }
    private boolean mirrors(Cast cast) {
        Player source = cast.source;
        Ring old = rings.remove(source.getUniqueId());
        if (old != null) old.anchor.end();
        int ticks = cast.ticks("duration");
        Anchor anchor = follow(cast, source, 0);
        Mirrors view = new Mirrors(anchor, ticks);
        Ring ring = new Ring(cast, anchor, view, VfxMath.Frame.facing(V.ZERO, v(Targeting.flat(source)), 0), now());
        rings.put(source.getUniqueId(), ring);
        show(cast, view);
        shield(cast, source, cast.value("shield"), ticks);
        later(cast, ticks, () -> {
            if (!rings.remove(source.getUniqueId(), ring)) return;
            Location at = source.getLocation(), front = at.clone().add(Targeting.flat(source).multiply(1.8));
            Location spot = targeting.clear(at.clone().add(0, .6, 0), front.clone().add(0, .6, 0)) ? targeting.ground(front, 1, 2) : null;
            if (spot == null) spot = targeting.ground(at, 1, 3);
            if (spot != null) view.gather(ring.frame.local(v(spot).sub(v(at))));
            anchor.end();
            Location place = spot;
            later(cast, Mirrors.GATHER, () -> plant(cast, place, Kind.CLUSTER, Targeting.flat(source), CRYSTAL_TICKS));
        });
        return true;
    }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) {
        Ring ring = rings.get(victim.getUniqueId());
        if (ring == null || ring.next > now() || attacker.equals(victim) || !targeting.enemy(victim, attacker)) return;
        Location chest = Targeting.chest(attacker);
        if (chest.distance(victim.getLocation()) > 20) return;
        int age = (int) (now() - ring.born), best = -1; Location from = null;
        for (int i = 0; i < Mirrors.COUNT; i++) {
            if ((ring.anchor.phase >> i & 1) != 0) continue;
            V at = v(victim.getLocation()).add(ring.frame.vector(Mirrors.place(i, age)));
            Location place = new Location(victim.getWorld(), at.x(), at.y(), at.z());
            if (from == null || place.distanceSquared(chest) < from.distanceSquared(chest)) { from = place; best = i; }
        }
        if (best < 0 || !targeting.clear(from, chest)) return;
        ring.next = now() + 10;
        ring.anchor.phase |= 1 << best;
        Location mirror = from; Cast cast = ring.cast;
        // The mirror flares up first. This also keeps the answer out of the event that caused it.
        later(cast, HOP, () -> {
            if (!targeting.enemy(victim, attacker)) return;
            Vector way = Targeting.chest(attacker).toVector().subtract(mirror.toVector());
            Light light = new Light(cast, cast.power() / Mirrors.COUNT, mirror, Targeting.flat(victim));
            light.aim = attacker;
            shine(light, mirror, V.ZERO, way, way.length() + 2);
        });
        if (Integer.bitCount(ring.anchor.phase) == Mirrors.COUNT) { rings.remove(victim.getUniqueId()); later(cast, Mirrors.GATHER, ring.anchor::end); }
    }
    private boolean cross(Cast cast) {
        Player source = cast.source;
        LivingEntity target = targeting.aim(source, cast.value("range"));
        if (target == null) return noTarget(source);
        Location at = target.getLocation();
        Vector facing = Targeting.flat(source);
        var frame = VfxMath.Frame.facing(v(at), v(facing), 0);
        var helpers = crystals.near(source, at, cast.value("reach")).stream().filter(i -> targeting.clear(heart(i), Targeting.chest(target))).limit(Cross.MOST).toList();
        helpers.forEach(i -> i.data.lit = i.data.age);
        int hold = cast.ticks("hold");
        Anchor anchor = follow(cast, target, 0);
        show(cast, at, facing, new Cross(anchor, hold, target.getWidth(), helpers.stream().map(i -> frame.local(v(heart(i)))).toList()));
        later(cast, Cross.STRIKE, () -> {
            Location where = target.isValid() ? target.getLocation() : at;
            if (hit(cast, target, cast.power() * (1 + .1 * helpers.size())) && !chill(cast, target, 2 + helpers.size())) controls.root(source, target, hold);
            for (LivingEntity near : targeting.around(source, where, Cross.ARM, 3)) if (!near.equals(target) && hit(cast, near, cast.power() * SECONDARY)) chill(cast, near, 1);
        });
        return true;
    }
    private boolean blizzard(Cast cast) {
        Player source = cast.source;
        Location at = targeting.aimGround(source, cast.value("range"));
        if (at == null) return noGround(source);
        double radius = cast.value("radius"); int pulses = cast.count("duration");
        show(cast, at, Targeting.flat(source), new Frostwork(radius, pulses));
        every(cast, Frostwork.FIRST, 20, pulses, i -> {
            for (LivingEntity target : hitAll(cast, targeting.around(source, at, radius, 2.5), cast.power() / pulses)) chill(cast, target, 1);
            for (var item : crystals.near(source, at, radius + .5)) item.renew(now(), (int) item.left(now()) + 20);
        });
        return true;
    }
    private boolean prism(Cast cast) {
        Player source = cast.source;
        Location at = targeting.aimGround(source, cast.value("range"));
        if (at == null) return noGround(source);
        var item = plant(cast, at, Kind.PRISM, Targeting.flat(source), cast.ticks("life"));
        if (item == null) return noGround(source);
        later(cast, Crystal.PRISM_RISE, () -> {
            Light light = new Light(cast, cast.power(), heart(item), Targeting.flat(source));
            light.lit.add(item.data);
            refract(light, item, Targeting.flat(source));
        });
        return true;
    }
    private boolean crown(Cast cast) {
        Player source = cast.source;
        Location at = targeting.aimGround(source, cast.value("range"));
        if (at == null) return noGround(source);
        double radius = cast.value("radius"), k = cast.power();
        show(cast, at, Targeting.flat(source), new Crown(radius));
        later(cast, Crown.CLOSED, () -> { for (LivingEntity target : hitAll(cast, targeting.around(source, at, radius, 6), k * .1)) chill(cast, target, 1); });
        every(cast, Crown.NET, Crown.BEAT, Crown.BEATS, i -> {
            for (LivingEntity target : hitAll(cast, targeting.around(source, at, radius, 6), k * .54 / Crown.BEATS))
                // Whoever is frozen stays so until the crown falls.
                if (frozen(source, target)) frost.add(source, target, 1, FULL, FREEZE); else chill(cast, target, 1);
        });
        later(cast, Crown.FALL, () -> {
            List<LivingEntity> inside = targeting.around(source, at, radius, 6), frozen = inside.stream().filter(t -> frozen(source, t)).toList();
            hitAll(cast, inside, k * .36);
            if (!frozen.isEmpty()) shatter(cast, frozen);
            plant(cast, at, Kind.CLUSTER, Targeting.flat(source), CRYSTAL_TICKS);
        });
        return true;
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) { if (invested(source)) chill(proc(source, null), target, 1); }
    @Override public String gauge(Player player) {
        int standing = crystals.of(player).size(); long iced = frost.targets(player).stream().filter(t -> frozen(player, t)).count();
        return standing == 0 && iced == 0 ? null : "§b冰晶 " + standing + "／" + limit(player) + (iced > 0 ? " §f冰封 " + iced : "");
    }
    @Override protected void onTick(long now) {
        gardens.values().removeIf(garden -> !tend(garden, now));
        if (now % 10 == 0) winters.values().removeIf(source -> {
            var cold = frost.targets(source);
            for (LivingEntity target : cold) controls.slow(source, target, CHILL * frost.count(source, target), 14);
            return cold.isEmpty();
        });
    }
    @Override protected void onCancel(Player player) {
        UUID id = player.getUniqueId();
        winters.remove(id);
        Garden garden = gardens.remove(id); if (garden != null && garden.anchor != null) garden.anchor.end();
        Ring ring = rings.remove(id); if (ring != null) ring.anchor.end();
    }
    @Override protected void onClear() {
        for (Garden garden : gardens.values()) if (garden.anchor != null) garden.anchor.end();
        rings.values().forEach(ring -> ring.anchor.end());
        gardens.clear(); rings.clear(); winters.clear();
    }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) { return FrostDemo.of(skill, seed); }
}
