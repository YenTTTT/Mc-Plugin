package com.customrpg.talents.series.frost;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.series.frost.FrostVfx.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffectType;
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
    /** The block of ice: how many of those who strike it get a ray back, ticks before the key opens it again, and the overlay of cold at the edges of the view, just below what hurts. */
    private static final int ANSWERS = 3, OPEN = 6, COLD = 130;
    private static final String BLOCK = "frost_block";
    /** How far above and below the caster time stands still. */
    private static final double HIGH = 8;
    private static final double CHILL = .06, REFRACTED = .6, REPEATED = .4, SHATTER = .4, REACH = 10, CATCH = 1.5;
    /** What each crystal inside a snowball adds, as a share of the power, and ticks before the key can burst it. */
    private static final double GLASS_RAY = .15;
    private static final int GRIP = 8;
    /** How long a ball holds another player. */
    private static final int RIVAL = 24;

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
    /** An enemy whose time stands still, and what the ice will add when it breaks, in seconds of the caster's damage. */
    private static final class Held {
        final LivingEntity body; final Tally tally; final Anchor ice; double owed;
        Held(LivingEntity body, Anchor ice) { this.body = body; this.ice = ice; tally = new Tally(body); }
    }
    private static final class Stop {
        final Cast cast; final Location middle; final Mode mode; final Stasis view; final Map<UUID, Held> held = new LinkedHashMap<>();
        Stop(Cast cast, Location middle, Mode mode, Stasis view) { this.cast = cast; this.middle = middle; this.mode = mode; this.view = view; }
        V local(Location at) { return v(at).sub(v(middle)); }
        double most() { return cast.power() - cast.value("base"); }
        void owe(Held one, double k) { one.owed = Math.min(most(), one.owed + k); one.ice.value = most() <= 0 ? 0 : one.owed / most(); }
    }
    /** Somebody inside a block of ice, the caster or a friend. Not a mode: time may stand still meanwhile. */
    private static final class Shell {
        final Cast cast; final Player inside; final Location at; final Anchor anchor; final Placed.Item<Crystal> glass; final long since, until; long next; int answers, lit;
        Shell(Cast cast, Player inside, Anchor anchor, Placed.Item<Crystal> glass, long since, long until) { this.cast = cast; this.inside = inside; at = inside.getLocation(); this.anchor = anchor; this.glass = glass; this.since = since; this.until = until; lit = glass.data.lit; }
        boolean gift() { return !inside.equals(cast.source); }
    }
    /** Something that bends light: a crystal, or the rim of a ring where a ray crosses it. Through a rim the light also goes on as before. */
    private record Facet(Object key, Location foot, Location heart, boolean prism, boolean rim, java.util.function.BooleanSupplier gone, Runnable flash) {}
    private final Placed<FrostLane> lanes = placed();
    private final Placed<FrostRing> rims = placed();
    private final Map<UUID, FrostSnowball> balls = new HashMap<>();
    private final Map<UUID, Stop> stops = new HashMap<>();
    private final Map<UUID, Shell> shells = new HashMap<>();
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
        active("frost_block", this::encase).value("duration", 1, 2.5).value("heal", 0, .12).value("radius", 1, 5);
        active("frost_prism", this::prism).value("range", 6, 24).value("life", 4, 20);
        ultimate("frost_zero", this::zero).value("radius", 6, 14).value("stop", 1, 5).value("share", 0, 1).value("base", 0, 4);
        passive("frost_facets").value("crystals", 0, 3).value("rays", 0, 4);
        passive("frost_splinter").value("radius", 2, 8).value("targets", 1, 6).value("layers", 1, 4);
        passive("frost_remnant").value("life", 2, 14);
        active("frost_slide", this::lane).value("length", 4, 18).value("duration", 2, 12).value("speed", 0, .6).value("hold", .2, 1.5);
        active("frost_snowball", this::snowball).value("duration", 1, 8).value("carry", 0, 4).value("base", 0, 1);
        active("frost_ring", this::rim).value("range", 6, 24).value("radius", 2, 8).value("duration", 2, 12).value("hold", .2, 2).value("slow", 0, .6);
        passive("frost_shard_echo").value("range", 2, 16).value("share", 0, 1);
        passive("frost_block_gift").value("range", 4, 24);
        passive("frost_step_twin").value("share", 0, 1);
        lanes.onTick(item -> item.data.tick(item.cast, (int) (now() - item.born)));
        rims.onTick(item -> item.data.tick(item.cast, (int) (now() - item.born)));
        crystals.onExpire(item -> { if (item.data.kind == Kind.STATUE) burst(item); });
    }

    // ---- frost

    /** Lays frost. True when this closed the ice around the target. */
    boolean chill(Cast cast, LivingEntity target, int layers) {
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
    /** The crystals that count toward the limit; the block of ice somebody sits in does not. */
    private List<Placed.Item<Crystal>> standing(Player source) { return crystals.of(source).stream().filter(i -> i.data.kind != Kind.BLOCK).toList(); }
    private static Location heart(Placed.Item<Crystal> item) { return item.at.clone().add(0, item.data.kind.heart, 0); }
    private Placed.Item<Crystal> plant(Cast cast, Location at, Kind kind, Vector facing, int ticks) {
        if (at == null || targeting.protectedAt(at)) return null;
        Player source = cast.source;
        // Light never comes back from a crystal left far behind, and no effect reaches that far.
        for (var item : standing(source)) if (!item.at.getWorld().equals(at.getWorld()) || item.at.distance(at) > 28) crystals.remove(item);
        // The big prism is worth more than a common crystal, so it goes last.
        for (var own = standing(source); own.size() >= limit(source); own = standing(source)) {
            var oldest = own.stream().filter(i -> i.data.kind != Kind.PRISM).findFirst().orElse(own.getFirst());
            crystals.remove(oldest);
            if (oldest.data.kind == Kind.STATUE) burst(oldest);
        }
        Crystal crystal = new Crystal(kind, v(at), v(facing), cast.seed ^ now(), now(), ticks);
        garden(source).crystals.add(crystal);
        return crystals.add(cast, at, crystal, limit(source) + 1, ticks);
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
        final Set<Object> lit = new HashSet<>(); final Map<UUID, Integer> struck = new HashMap<>(); final Set<UUID> fresh = new HashSet<>();
        int left; LivingEntity aim;
        /** The first ray may still come back once from what it hits. */
        boolean echo;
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
        // An enemy whose time stands still is a crystal too, and light does not break this ice.
        Stop stop = stops.get(cast.source.getUniqueId());
        if (stop != null && stop.held.containsKey(id) && light.lit.add(target)) later(cast, HOP, () -> scatter(light, target));
    }
    /** Light leaves a stopped enemy toward others around it. */
    private void scatter(Light light, LivingEntity target) {
        if (target.isDead() || !target.isValid()) return;
        Location heart = Targeting.chest(target); V from = light.local(heart);
        List<LivingEntity> near = new ArrayList<>(targeting.around(light.cast.source, target.getLocation(), REACH, 6));
        near.removeIf(t -> t.equals(target) || light.struck(t) >= STRIKES);
        near.sort(Comparator.comparingInt(light::struck));
        var next = crystals.near(light.cast.source, target.getLocation(), REACH).stream().filter(i -> !light.lit.contains(i.data) && targeting.clear(heart, heart(i))).findFirst().orElse(null);
        if (next != null) {
            light.lit.add(next.data);
            light.view.ray(from, light.local(heart(next)), 0, .85);
            later(light.cast, HOP, () -> refract(light, facet(next), heart(next).toVector().subtract(heart.toVector())));
        }
        for (int i = 0; i < near.size() && i < 2 && light.left > 0; i++, light.left--) {
            light.view.ray(from, light.local(Targeting.chest(near.get(i))), 0, .75);
            strike(light, near.get(i), REFRACTED);
        }
    }
    /** Sends light off. It goes through enemies and ends in the first crystal it meets, or in one close to its end. */
    private void shine(Light light, Location from, V start, Vector direction, double range) { shine(light, from, start, direction, range, false); }
    private void shine(Light light, Location from, V start, Vector direction, double range, boolean back) {
        Player source = light.cast.source;
        Vector way = direction.clone().normalize();
        double open = targeting.reach(from, way, range), length = open;
        Placed.Item<Crystal> caught = null;
        for (var item : crystals.of(source)) {
            double met = item.at.getWorld().equals(from.getWorld()) && !light.lit.contains(item.data) ? touch(item, from, way, length) : -1;
            if (met >= 0) { length = met; caught = item; }
        }
        Location end = from.clone().add(way.clone().multiply(length));
        if (caught == null) caught = crystals.near(source, end, 4).stream().filter(i -> !light.lit.contains(i.data) && heart(i).distance(end) <= CATCH && targeting.clear(from, heart(i))).findFirst().orElse(null);
        light.view.ray(start, light.local(caught == null ? end : heart(caught)), 0, back ? .8 : 1);
        List<LivingEntity> met = targeting.along(source, from, way, length, .4);
        for (int i = 0; i < met.size(); i++) strike(light, met.get(i), (i == 0 ? 1 : SECONDARY) * (back ? faded(light, met.get(i)) : 1));
        for (var lane : lanes.of(source)) {
            List<LivingEntity> sliding = light.lit.contains(lane.data) ? null : lane.data.lit(source, from, way, length);
            if (sliding == null) continue;
            light.lit.add(lane.data);
            for (LivingEntity target : sliding) if (!met.contains(target)) strike(light, target, SECONDARY);
        }
        for (var ring : rims.of(source)) {
            Location at = light.lit.contains(ring.data) ? null : ring.data.meets(from, way, length);
            if (at == null) continue;
            light.lit.add(ring.data);
            Facet facet = new Facet(ring.data, at.clone().subtract(0, .6, 0), at, false, true, ring::gone, () -> ring.data.flash(at));
            later(light.cast, HOP, () -> refract(light, facet, way));
        }
        if (caught == null) { if (light.echo && open < range - .05) echo(light, from, way, open); return; }
        Facet next = facet(caught);
        light.lit.add(next.key);
        later(light.cast, HOP, () -> refract(light, next, way));
    }
    /** What a returning ray is worth: whoever has met this light before gets half of it. */
    private double faded(Light light, LivingEntity target) {
        double share = passive(light.cast.source, "frost_shard_echo", "share", 0);
        return light.struck(target) == 0 ? share : share / 2 / REPEATED;
    }
    /** The ray bounces off the block it has hit, bent a little toward an enemy, and stops short of its owner's eyes. */
    private void echo(Light light, Location from, Vector way, double length) {
        light.echo = false;
        Player source = light.cast.source;
        var wall = from.getWorld().rayTraceBlocks(from, way, length + .5, FluidCollisionMode.NEVER, true);
        if (wall == null || wall.getHitBlockFace() == null) return;
        Vector normal = wall.getHitBlockFace().getDirection(), out = way.clone().subtract(normal.clone().multiply(2 * way.dot(normal)));
        Location at = from.clone().add(way.clone().multiply(length)).add(normal.multiply(.08));
        double range = passive(source, "frost_shard_echo", "range", 0);
        LivingEntity prey = targeting.cone(source, at, out, range, 80).stream().min(Comparator.comparingInt(light::struck)).orElse(null);
        if (prey != null) out = Targeting.chest(prey).toVector().subtract(at.toVector());
        if (out.lengthSquared() < .01) return;
        Vector back = out.normalize(), eye = source.getEyeLocation().toVector().subtract(at.toVector());
        double near = eye.dot(back);
        if (near > 0 && eye.clone().subtract(back.clone().multiply(near)).length() < 1) range = Math.min(range, near - 1.6);
        if (range < .5) return;
        double reach = range;
        light.view.pane(light.local(at), light.local(at.clone().add(wall.getHitBlockFace().getDirection())).sub(light.local(at)));
        later(light.cast, HOP, () -> shine(light, at, light.local(at), back, reach, true));
    }
    /** How far along its way the light meets a crystal; negative when it passes by. */
    private static double touch(Placed.Item<Crystal> item, Location from, Vector way, double length) {
        double r = item.data.kind == Kind.PRISM ? .95 : .7;
        BoundingBox box = new BoundingBox(item.at.getX() - r, item.at.getY() - .1, item.at.getZ() - r, item.at.getX() + r, item.at.getY() + item.data.kind.height + .2, item.at.getZ() + r);
        if (box.contains(from.toVector())) return 0;
        RayTraceResult ray = box.rayTrace(from.toVector(), way, length);
        return ray == null ? -1 : ray.getHitPosition().distance(from.toVector());
    }
    private Facet facet(Placed.Item<Crystal> item) {
        return new Facet(item.data, item.at, heart(item), item.data.kind == Kind.PRISM, false, item::gone, () -> item.data.lit = item.data.age = (int) (now() - item.data.born));
    }
    /** A crystal passes the light on: to the next crystal, and to the enemies around it. */
    private void refract(Light light, Facet facet, Vector way) {
        if (facet.gone.getAsBoolean()) return;
        Player source = light.cast.source;
        Location heart = facet.heart; V from = light.local(heart);
        facet.flash.run();
        var next = crystals.near(source, facet.foot, REACH).stream().filter(i -> !light.lit.contains(i.data) && targeting.clear(heart, heart(i))).findFirst().orElse(null);
        if (next != null) {
            light.lit.add(next.data);
            Vector on = heart(next).toVector().subtract(heart.toVector());
            light.view.ray(from, light.local(heart(next)), 0, .85);
            for (LivingEntity target : targeting.along(source, heart, on, on.length(), .4)) strike(light, target, REFRACTED);
            later(light.cast, HOP, () -> refract(light, facet(next), on));
        }
        boolean prism = facet.prism;
        List<LivingEntity> near = new ArrayList<>(targeting.around(source, facet.foot, REACH, 6));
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
        if (sent > 0 || facet.rim || next != null && !prism) return;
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
            light.aim = targeting.aim(source, cast.value("range")); light.echo = knows(source, "frost_shard_echo");
            shine(light, eye, lens(light, source), eye.getDirection(), cast.value("range"));
            if (knows(source, "frost_step_twin")) for (var item : crystals.of(source)) if (item.data.kind == Kind.STATUE) copy(cast, light.aim, item);
        });
        return true;
    }
    /** The statue sends a weaker ray at the same target, or at the same place when there is nobody. */
    private void copy(Cast cast, LivingEntity aim, Placed.Item<Crystal> statue) {
        Player source = cast.source; Location eye = source.getEyeLocation(); double range = cast.value("range");
        V hand = VfxMath.Frame.facing(v(statue.at), statue.data.facing, 0).point(FrostVfx.LENS_HAND);
        Location from = new Location(statue.at.getWorld(), hand.x(), hand.y(), hand.z());
        Vector goal = aim == null ? eye.toVector().add(eye.getDirection().multiply(targeting.reach(eye, eye.getDirection(), range))) : Targeting.chest(aim).toVector();
        Vector way = goal.subtract(from.toVector());
        if (way.lengthSquared() < .04 || !targeting.clear(heart(statue), from)) return;
        Light light = new Light(statue.cast, cast.power() * passive(source, "frost_step_twin", "share", 0), from, way);
        light.aim = aim; light.left = 1; light.lit.add(statue.data);
        statue.data.lit = statue.data.age = (int) (now() - statue.data.born);
        light.view.plain();
        shine(light, from, V.ZERO, way, range);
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
    static Vector bend(Vector way, Vector toward, double most) {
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
        if (statue != null) statue.data.lens = knows(source, "frost_step_twin");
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
    private boolean prism(Cast cast) {
        Player source = cast.source;
        Location at = targeting.aimGround(source, cast.value("range"));
        if (at == null) return noGround(source);
        var item = plant(cast, at, Kind.PRISM, Targeting.flat(source), cast.ticks("life"));
        if (item == null) return noGround(source);
        later(cast, Crystal.PRISM_RISE, () -> {
            Light light = new Light(cast, cast.power(), heart(item), Targeting.flat(source));
            light.lit.add(item.data);
            refract(light, facet(item), Targeting.flat(source));
        });
        return true;
    }

    // ---- the lane, the ball and the ring. Each lives in a class of its own; this is what they need from here.

    boolean wound(Cast cast, LivingEntity target, double k, int layers) {
        if (!hit(cast, target, k)) return false;
        if (layers > 0) chill(cast, target, layers);
        return true;
    }
    void quicken(Cast cast, Player player, double share, int ticks) { speed(cast, player, share, ticks); }
    /** The crystals of a player around a place that something could take away. */
    List<Placed.Item<Crystal>> within(Player source, Location at, double radius) { return crystals.near(source, at, radius).stream().filter(i -> i.data.kind != Kind.BLOCK).toList(); }
    void swallow(Placed.Item<Crystal> item) { crystals.remove(item); }
    /** Holds somebody on a ball, a player only for a moment. False when that does not work: time stands still for him, another ball has him, or nothing holds him. */
    boolean stick(FrostSnowball ball, LivingEntity target, int ticks) {
        UUID id = target.getUniqueId();
        if (stops.values().stream().anyMatch(stop -> stop.held.containsKey(id)) || balls.values().stream().anyMatch(other -> other != ball && other.guests.containsKey(id))) return false;
        return (target instanceof Player ? controls.stun(ball.cast.source, target, Math.min(ticks, RIVAL)) : controls.freeze(ball.cast.source, target, ticks)) && controls.stunned(target);
    }
    void loose(Player source, LivingEntity target) { thaw(source, target); }

    private boolean lane(Cast cast) {
        Player source = cast.source;
        Location feet = targeting.ground(cast.origin, 1, 3);
        if (feet == null) return noGround(source);
        Vector way = Targeting.flat(source);
        FrostLane lane = FrostLane.lay(this, hub, feet, way, cast.count("length"));
        if (lane == null) return refuse(source, "前面不夠鋪一條冰道。");
        int ticks = cast.ticks("duration");
        var item = lanes.add(cast, feet, lane, 1, ticks);
        show(cast, feet, way, lane.show(item.anchor, ticks));
        return true;
    }
    private boolean rim(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        FrostRing ring = new FrostRing(this, hub, at, cast.value("radius"));
        int ticks = FrostRing.CLOSE + cast.ticks("duration");
        var item = rims.add(cast, at, ring, 1, ticks);
        show(cast, at, new Vector(0, 0, 1), ring.show(item.anchor, ticks));
        return true;
    }
    private boolean snowball(Cast cast) {
        Player source = cast.source; Vector way = Targeting.flat(source); Location before = cast.origin.clone().add(way.clone().multiply(1.4));
        Location start = targeting.clear(cast.origin.clone().add(0, 1.15, 0), before.clone().add(0, 1.15, 0)) ? targeting.ground(before, 1, 3) : null;
        if (start == null || targeting.protectedAt(start)) return refuse(source, "前面沒有地方可以滾。");
        FrostSnowball old = balls.remove(source.getUniqueId());
        if (old != null) old.release();
        int ticks = cast.ticks("duration");
        FrostSnowball ball = new FrostSnowball(this, hub, cast, start, way, ticks);
        balls.put(source.getUniqueId(), ball);
        show(cast, start, new Vector(0, 0, 1), ball.view);
        later(cast, GRIP, () -> { if (balls.get(source.getUniqueId()) == ball) again(cast, ticks, () -> burst(ball)); });
        return true;
    }
    /** It is gone without a burst, and everybody on it is free. */
    private void drop(FrostSnowball ball) { balls.remove(ball.cast.source.getUniqueId(), ball); ball.release(); }
    private void burst(FrostSnowball ball) {
        Cast cast = ball.cast; Player source = cast.source;
        if (!balls.remove(source.getUniqueId(), ball)) return;
        double size = ball.size(), radius = FrostSnowball.radius(size), reach = radius + FrostSnowball.SPLASH, base = cast.value("base");
        Location at = ball.at(), middle = ball.middle();
        // Whoever stopped it bears the brunt, then those inside, then the others.
        Set<LivingEntity> targets = new LinkedHashSet<>();
        if (ball.struck() != null) targets.add(ball.struck());
        targets.addAll(ball.passengers()); targets.addAll(targeting.around(source, at, reach, 3));
        ball.release(); close(cast);
        show(cast, at, new Vector(0, 0, 1), new FrostSnowball.Splash(radius, reach));
        for (LivingEntity target : hitAll(cast, List.copyOf(targets), cast.power() * (base + (1 - base) * size))) { chill(cast, target, 2); shove(cast, target, at, .6, .4); }
        if (ball.glass() == 0) return;
        later(cast, HOP, () -> {
            Light light = new Light(cast, cast.power() * GLASS_RAY, middle, Targeting.flat(source));
            for (int i = 0; i < ball.glass(); i++) {
                LivingEntity target = targeting.around(source, at, REACH, 6).stream().min(Comparator.comparingInt(light::struck)).orElse(null);
                Vector way = target == null ? new Vector(0, .1, 1).rotateAroundY(i * Math.PI * 2 / ball.glass()) : Targeting.chest(target).toVector().subtract(middle.toVector());
                shine(light, middle, V.ZERO, way, REACH);
            }
        });
    }

    // ---- the block of ice

    private boolean encase(Cast cast) {
        Player source = cast.source, aimed = knows(source, "frost_block_gift") ? targeting.aimAlly(source, passive(source, "frost_block_gift", "range", 0)) : source;
        // Whoever crouches does not want it.
        Player inside = aimed.isSneaking() ? source : aimed;
        if (shells.containsKey(inside.getUniqueId())) return !inside.equals(source) && refuse(source, "他已經在冰裡了。");
        if (!hub.usable(inside)) return refuse(source, "這裡不能把他冰起來。");
        controls.cleanse(inside); inside.setFireTicks(0);
        for (var effect : List.copyOf(inside.getActivePotionEffects())) if (effect.getType().getEffectCategory() == PotionEffectType.Category.HARMFUL) inside.removePotionEffect(effect.getType());
        heal(cast, inside, cast.value("heal"));
        // No arm reaches out of the ice and no step is possible.
        for (Attribute attribute : List.of(Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH, Attribute.ENTITY_INTERACTION_RANGE, Attribute.BLOCK_INTERACTION_RANGE))
            hub.physique().lend(inside, BLOCK, attribute, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        int ticks = cast.ticks("duration");
        Location at = inside.getLocation(), floor = Optional.ofNullable(targeting.ground(at, 1, 3)).orElse(at);
        Crystal crystal = new Crystal(Kind.BLOCK, v(floor), V.FORWARD, cast.seed, now(), ticks);
        Anchor anchor = follow(cast, inside, 0);
        Shell shell = new Shell(cast, inside, anchor, crystals.add(cast, floor, crystal, limit(source) + 1, ticks + 5), now(), now() + ticks);
        shells.put(inside.getUniqueId(), shell);
        show(cast, at, Targeting.flat(inside), new Casing(anchor, ticks + Casing.CLOSE));
        if (shell.gift()) {
            V from = v(source.getLocation()); var frame = VfxMath.Frame.facing(from, v(Targeting.flat(source)), 0);
            show(cast, new Handed(new V(-.4, 1, .8), frame.local(v(Targeting.chest(inside)))));
            inside.sendMessage("§b" + source.getName() + " 把冰塊借給你。蹲下可以提早出來。");
        }
        later(cast, OPEN, () -> { if (shells.get(inside.getUniqueId()) == shell) again(cast, (int) (shell.until - now()), () -> leave(shell, true)); });
        return true;
    }
    /** Every tick inside. Whatever happens to either of the two, the one inside comes out. */
    private void hold(Shell shell) {
        Player inside = shell.inside; Location at = inside.getLocation();
        if (!alive(shell.cast) || !hub.usable(inside) || !at.getWorld().equals(shell.at.getWorld())) { leave(shell, false); return; }
        boolean carried = Math.hypot(at.getX() - shell.at.getX(), at.getZ() - shell.at.getZ()) > 1.5;
        if (now() >= shell.until || carried) { leave(shell, true); return; }
        // A stun from outside would also lock the key that opens the ice.
        if (controls.held(inside)) controls.cleanse(inside);
        Vector drift = inside.getVelocity();
        if (drift.getX() * drift.getX() + drift.getZ() * drift.getZ() > 1e-4 || drift.getY() > .01) inside.setVelocity(new Vector(0, Math.min(0, drift.getY()), 0));
        inside.setFallDistance(0); inside.setFreezeTicks(COLD);
        if (shell.glass.data.lit != shell.lit) { shell.lit = shell.glass.data.lit; shell.anchor.phase++; }
    }
    /** Gives everything back. Broken off, it does no more than that. */
    private void leave(Shell shell, boolean whole) {
        Player inside = shell.inside;
        if (!shells.remove(inside.getUniqueId(), shell)) return;
        hub.physique().giveBack(inside, BLOCK);
        inside.setFreezeTicks(0); inside.setFallDistance(0);
        crystals.remove(shell.glass); close(shell.cast); shell.anchor.end();
        if (!whole) return;
        double radius = shell.cast.value("radius");
        show(shell.cast, inside.getLocation(), Targeting.flat(inside), new Thaw(radius));
        for (LivingEntity target : targeting.around(shell.cast.source, inside.getLocation(), radius, 3)) chill(shell.cast, target, 2);
    }
    /** Whoever was given the ice has no key to it; crouching opens it. */
    @Override public void crouched(Player player, boolean down) { Shell shell = shells.get(player.getUniqueId()); if (down && shell != null && shell.gift()) leave(shell, true); }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        Shell shell = shells.get(victim.getUniqueId());
        if (shell == null) return;
        avert(event); shell.anchor.phase++;
        if (attacker == null || lingering(event, attacker) || shell.answers >= ANSWERS || shell.next > now() || !targeting.enemy(shell.cast.source, attacker) || Targeting.chest(attacker).distance(heart(shell.glass)) > REACH) return;
        shell.answers++; shell.next = now() + 8;
        // Not inside the event that caused it.
        later(shell.cast, 1, () -> {
            if (shell.glass.gone() || !targeting.enemy(shell.cast.source, attacker)) return;
            Vector way = Targeting.chest(attacker).toVector().subtract(heart(shell.glass).toVector());
            Light light = new Light(shell.cast, shell.cast.power() / ANSWERS / REFRACTED, heart(shell.glass), Targeting.flat(victim));
            light.aim = attacker; light.lit.add(shell.glass.data);
            refract(light, facet(shell.glass), way);
        });
    }
    /** Whoever acts all the same gives the ice up. Arrows and bolts on their way since before do not count. */
    private void acted(Player source, int patience) { Shell shell = shells.get(source.getUniqueId()); if (shell != null && now() >= shell.since + patience) leave(shell, true); }
    @Override public void casted(Player source, com.customrpg.talents.Talent talent) { if (!talent.id().equals(BLOCK)) acted(source, 0); }
    @Override public void shot(Player source, Projectile projectile) { acted(source, 0); }
    private boolean opens(Player player, int key) { return BLOCK.equals(plugin.getTalentManager().getPlayerTalents(player).getSelectedSkills()[key]); }
    @Override public List<Key> keys(Player player) {
        Shell shell = shells.get(player.getUniqueId());
        if (shell == null) return null;
        List<Key> keys = new ArrayList<>();
        for (int key = 0; key < 4; key++) keys.add(shell.gift() ? new Key("蹲下破冰", shell.until - now()) : opens(player, key) ? new Key("破冰", 0) : new Key("冰封", shell.until - now()));
        return keys;
    }
    @Override public boolean press(Player player, int key) {
        Shell shell = shells.get(player.getUniqueId());
        if (shell == null || shell.gift() || !opens(player, key) || now() < shell.since + OPEN) return false;
        leave(shell, true);
        return true;
    }

    // ---- time stands still

    private boolean zero(Cast cast) {
        Player source = cast.source;
        int ticks = Stasis.SPREAD + cast.ticks("stop");
        Mode mode = enter(cast, ticks);
        Location floor = Optional.ofNullable(targeting.ground(cast.origin, 1, 4)).orElse(cast.origin);
        Stop stop = new Stop(cast, floor, mode, new Stasis(cast.value("radius"), ticks));
        stops.put(source.getUniqueId(), stop);
        // The silence is half of it. What the skill itself sounds like is sent after this.
        source.stopAllSounds();
        for (Player friend : targeting.allies(source, floor, cast.value("radius") * 1.5)) if (!friend.equals(source)) friend.stopAllSounds();
        show(cast, floor, new Vector(0, 0, 1), stop.view);
        mode.each(age -> stand(stop, age)).onEnd(end -> release(stop, end));
        later(cast, Stasis.SPREAD + 14, () -> again(cast, mode.left(), mode::stop));
        return true;
    }
    private void stand(Stop stop, int age) {
        Player source = stop.cast.source;
        // The cold runs outward from the caster and stops everybody it passes.
        double reach = stop.cast.value("radius") * Math.min(1, age / (double) Stasis.SPREAD);
        if (age <= Stasis.SPREAD || age % 2 == 0) for (LivingEntity target : targeting.around(source, stop.middle, reach, HIGH)) if (!stop.held.containsKey(target.getUniqueId())) {
            Anchor ice = follow(stop.cast, target, 0);
            stop.held.put(target.getUniqueId(), new Held(target, ice));
            stop.view.close(ice, stop.local(target.getLocation()), target.getWidth(), target.getHeight());
            controls.freeze(source, target, stop.mode.left());
        }
        dropShots(stop, reach);
        for (Held one : List.copyOf(stop.held.values())) {
            if (one.body.isDead() || !one.body.isValid()) { inherit(stop, one); continue; }
            count(stop, one);
            Vector drift = one.body.getVelocity();
            if (!controls.boss(one.body) && (drift.getX() * drift.getX() + drift.getZ() * drift.getZ() > 1e-4 || drift.getY() > .01)) one.body.setVelocity(new Vector(0, Math.min(0, drift.getY()), 0));
        }
    }
    private void count(Stop stop, Held one) { stop.owe(one, one.tally.take() * stop.cast.value("share") / Math.max(1e-6, dps(stop.cast.source))); }
    /** The debt of the dead passes to whoever stands nearest. */
    private void inherit(Stop stop, Held dead) {
        if (!stop.held.remove(dead.body.getUniqueId(), dead)) return;
        count(stop, dead); dead.ice.end();
        Location at = dead.body.getLocation();
        Held heir = stop.held.values().stream().filter(h -> !h.body.isDead() && h.body.isValid() && h.body.getWorld().equals(at.getWorld())).min(Comparator.comparingDouble(h -> h.body.getLocation().distanceSquared(at))).orElse(null);
        if (heir == null || dead.owed <= 0) return;
        stop.owe(heir, dead.owed);
        stop.view.pass(stop.local(at.add(0, 1, 0)), stop.local(Targeting.chest(heir.body)));
    }
    /** Arrows and missiles of enemies turn to ice in the air and fall. */
    private void dropShots(Stop stop, double reach) {
        Location middle = stop.middle;
        java.util.function.Predicate<Location> inside = at -> at.getWorld().equals(middle.getWorld()) && Math.hypot(at.getX() - middle.getX(), at.getZ() - middle.getZ()) <= reach && Math.abs(at.getY() - middle.getY()) <= HIGH;
        if (plugin.getMonsterCombat() != null) plugin.getMonsterCombat().stopMissiles(at -> { if (!inside.test(at)) return false; stop.view.drop(stop.local(at)); return true; });
        for (Entity entity : middle.getWorld().getNearbyEntities(middle, reach, HIGH, reach))
            if (entity instanceof Projectile shot && catchable(shot) && shot.getShooter() instanceof LivingEntity shooter && targeting.enemy(stop.cast.source, shooter) && inside.test(shot.getLocation())) { stop.view.drop(stop.local(shot.getLocation())); shot.remove(); }
    }
    private void release(Stop stop, Mode.End end) {
        Player source = stop.cast.source;
        stops.remove(source.getUniqueId(), stop);
        List<Held> held = stop.held.values().stream().filter(h -> !h.body.isDead() && h.body.isValid()).toList();
        for (Held one : held) { count(stop, one); one.ice.end(); if (end != Mode.End.TIME) thaw(source, one.body); }
        stop.view.end();
        if (end == Mode.End.BROKEN) return;
        show(stop.cast, stop.middle, new Vector(0, 0, 1), new Onward(stop.cast.value("radius")));
        if (!held.isEmpty()) show(stop.cast, stop.middle, new Vector(0, 0, 1), new Shatter(held.stream().map(h -> new Shatter.Block(stop.local(h.body.getLocation()), h.body.getWidth() * (1 + h.ice.value), h.body.getHeight(), List.of())).toList()));
        for (Held one : held) hit(stop.cast, one.body, stop.cast.value("base") + one.owed);
    }
    /** Lets somebody go before the time is over, but not out of the ice of others. */
    private void thaw(Player source, LivingEntity target) {
        if (controls.boss(target)) return;
        controls.thaw(source, target);
        for (Stop other : stops.values()) if (other.held.containsKey(target.getUniqueId())) controls.freeze(other.cast.source, target, other.mode.left());
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) { acted(source, 10); if (invested(source)) chill(proc(source, null), target, 1); }
    @Override public String gauge(Player player) {
        int standing = standing(player).size(); long iced = frost.targets(player).stream().filter(t -> frozen(player, t)).count();
        String text = standing == 0 && iced == 0 ? "" : "§b冰晶 " + standing + "／" + limit(player) + (iced > 0 ? " §f冰封 " + iced : "");
        FrostSnowball ball = balls.get(player.getUniqueId());
        if (ball != null) text = "§f雪球 " + Math.round(100 * ball.size()) + "%" + (text.isEmpty() ? "" : " " + text);
        Stop stop = stops.get(player.getUniqueId());
        if (stop != null) text = stop.mode.bar("§b時停") + " §f積傷 " + Math.round(100 * stop.held.values().stream().mapToDouble(h -> h.ice.value).max().orElse(0)) + "%" + (text.isEmpty() ? "" : " " + text);
        return text.isEmpty() ? null : text;
    }
    @Override protected void onTick(long now) {
        for (Shell shell : List.copyOf(shells.values())) hold(shell);
        for (FrostSnowball ball : List.copyOf(balls.values())) if (!alive(ball.cast)) drop(ball); else if (!ball.roll()) burst(ball);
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
        for (Shell shell : List.copyOf(shells.values())) if (shell.inside.equals(player) || shell.cast.source.equals(player)) leave(shell, false);
        FrostSnowball ball = balls.get(id); if (ball != null) drop(ball);
        Garden garden = gardens.remove(id); if (garden != null && garden.anchor != null) garden.anchor.end();
        Ring ring = rings.remove(id); if (ring != null) ring.anchor.end();
    }
    @Override protected void onForget(LivingEntity target) {
        for (Stop stop : stops.values()) { Held one = stop.held.get(target.getUniqueId()); if (one != null) inherit(stop, one); }
    }
    @Override protected void onClear() {
        for (Shell shell : List.copyOf(shells.values())) leave(shell, false);
        for (FrostSnowball ball : List.copyOf(balls.values())) drop(ball);
        stops.clear();
        for (Garden garden : gardens.values()) if (garden.anchor != null) garden.anchor.end();
        rings.values().forEach(ring -> ring.anchor.end());
        gardens.clear(); rings.clear(); winters.clear();
    }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) { return FrostDemo.of(skill, seed); }
}
