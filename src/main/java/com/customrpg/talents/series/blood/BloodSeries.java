package com.customrpg.talents.series.blood;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Blood pays with health and wants it back. Every hit spills a pool; pools are walked over, washed onto enemies,
 * turned into threads, dragged home by the blade or called back all at once. Nothing here can kill its caster.
 */
public final class BloodSeries extends SeriesRuntime {
    /** What one pool gives back, as a share of maximum health. */
    static final double POOL = .025, ORB = .008, SCALE_COST = .01;
    /** Below FLOOR no skill takes health any more; it works with WEAK of its power instead. */
    static final double FLOOR = .10, WEAK = .7;
    static final int POOLS = 8, POOL_TICKS = 200;
    private static final double SIP = 1.1;
    private static final int FRESH = 12;

    private static final class Pool { MarkField.Spot spot; Cast by; }
    /** The one effect that draws all pools of a player. */
    private static final class Field {
        final Player source; final Set<MarkField.Spot> spots = Collections.newSetFromMap(new IdentityHashMap<>());
        Anchor anchor; long shown, retry;
        Field(Player source) { this.source = source; }
    }
    private static final class Halo {
        final Cast cast; final Anchor anchor; final long born, until; final double force; final int total; int left;
        Halo(Cast cast, Anchor anchor, long born, long until, double force, int total) { this.cast = cast; this.anchor = anchor; this.born = born; this.until = until; this.force = force; this.total = left = total; }
    }
    private static final class Scales {
        final Cast cast; final Anchor anchor; final long until; final int total; int left; long next;
        Scales(Cast cast, Anchor anchor, long until, int total) { this.cast = cast; this.anchor = anchor; this.until = until; this.total = left = total; }
    }
    private record Held(Cast cast, Anchor anchor) {}

    private final Placed<Pool> pools = this.<Pool>placed().onTick(this::sip);
    private final Map<UUID, Field> fields = new HashMap<>();
    private final Map<UUID, Halo> halos = new HashMap<>();
    private final Map<UUID, Scales> scales = new HashMap<>();
    /** Health spent and not yet recovered. This part comes back as it is and does not use up the healing allowance. */
    private final Map<UUID, Double> owed = new HashMap<>();
    private final Map<UUID, Long> beat = new HashMap<>();
    /** Anchors this series moves itself; they end with their cast. */
    private final List<Held> held = new ArrayList<>();

    public BloodSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.BLOOD);
        active("blood_blade", this::blade).value("cost", 0, .1).value("range", 6, 16);
        active("blood_pierce", this::pierce).value("cost", 0, .1).value("range", 8, 21);
        active("blood_return", this::recall).value("range", 8, 28);
        active("blood_orbs", this::orbs).value("cost", 0, .1).value("orbs", 2, 5).value("duration", 4, 11).value("range", 8, 24);
        active("blood_wave", this::wave).value("cost", 0, .1).value("range", 4, 10);
        active("blood_scale", this::scale).value("scales", 2, 8).value("duration", 4, 14).value("guard", 0, .2);
        active("blood_bind", this::bind).value("cost", 0, .1).value("range", 6, 20).value("others", 0, 4);
        ultimate("blood_moon", this::moon).value("cost", 0, .15).value("range", 8, 20).value("radius", 4, 9).value("heal", 0, .12);
        passive("blood_brink").value("below", .2, .6).value("more", 0, .25);
        passive("blood_share").value("linger", 0, 10).value("friend", 0, .06);
        passive("blood_brim").value("cap", 0, .2).value("hold", 2, 12);
    }

    // ---- paying and getting back

    /** Takes the price in health and returns how strong the skill is. Too little health means a weaker skill, never none. */
    private double pay(Player source, double cost) {
        if (cost <= 0) return 1;
        double max = source.getMaxHealth();
        if (source.getHealth() - cost * max < FLOOR * max || !bleed(source, cost)) return WEAK;
        owed.merge(source.getUniqueId(), cost, Double::sum);
        return 1;
    }
    private static double missing(Player player) { return Math.max(0, 1 - player.getHealth() / player.getMaxHealth()); }
    /** Blood flows back into its owner: first what was spent, then healing, and what does not fit may become a shield. */
    private void regain(Player player, double share) {
        if (player.isDead() || share <= 0) return;
        double gain = Math.min(missing(player), share), own = Math.min(gain, owed.getOrDefault(player.getUniqueId(), 0.0));
        if (own > 0) {
            player.setHealth(Math.min(player.getMaxHealth(), player.getHealth() + own * player.getMaxHealth()));
            owed.merge(player.getUniqueId(), -own, Double::sum);
        }
        if (gain > own) heal(proc(player, null), player, gain - own);
        if (missing(player) < 1e-6) owed.remove(player.getUniqueId());
        if (share - gain > 1e-6) brim(player, share - gain);
    }
    private double brimmed(Player player) { return hub.shieldLeft(player, player, "blood_brim") / player.getMaxHealth(); }
    private double brimRoom(Player player) { return knows(player, "blood_brim") ? passive(player, "blood_brim", "cap", 0) - brimmed(player) : 0; }
    private void brim(Player player, double extra) {
        double room = brimRoom(player), before = brimmed(player);
        if (room <= .001) return;
        Cast cast = proc(player, "blood_brim");
        if (hub.shield(player, player, "blood_brim", before + Math.min(room, extra), cast.ticks("hold")) > 0 && before < .001)
            onBody(cast, player, new BloodVfx.Shell(facing(follow(cast, player, 0), player)));
    }
    private static Anchor facing(Anchor anchor, Player player) { return anchor.turn(v(Targeting.flat(player))); }
    private void onBody(Cast cast, Player body, VfxRuntime.Effect effect) { show(cast, body.getLocation(), Targeting.flat(body), effect, VisualStage.STATUS); }
    private boolean desperate(Player source) { return knows(source, "blood_brink") && 1 - missing(source) < passive(source, "blood_brink", "below", 0); }
    private boolean strike(Cast cast, LivingEntity target, double k) {
        return hit(cast, target, desperate(cast.source) ? k * (1 + passive(cast.source, "blood_brink", "more", 0)) : k);
    }
    private List<LivingEntity> strikeAll(Cast cast, List<LivingEntity> targets, double k) {
        List<LivingEntity> hurt = new ArrayList<>();
        for (LivingEntity target : targets) if (strike(cast, target, hurt.isEmpty() ? k : k * SECONDARY)) hurt.add(target);
        return hurt;
    }
    private Anchor hold(Cast cast, Anchor anchor) { held.add(new Held(cast, anchor)); return anchor; }

    // ---- pools

    /** A pool beside a wounded enemy, or where blood fell. Several pools spread out instead of lying on each other. */
    private void spill(Cast cast, Location around, double reach) {
        Location from = around.clone().add(0, .8, 0), best = null;
        List<Placed.Item<Pool>> own = pools.near(cast.source, around, 5);
        long seed = cast.seed + now() * 31 + own.size();
        double widest = -1;
        for (int i = 0; i < 7; i++) {
            double a = VfxShapes.noise(seed, i) * Math.PI * 2, r = reach + .7 * VfxShapes.noise(seed, i + 20);
            Location at = targeting.ground(around.clone().add(Math.sin(a) * r, .2, Math.cos(a) * r));
            if (at == null || targeting.protectedAt(at) || Math.abs(at.getY() - around.getY()) > 2.5 || !targeting.clear(from, at.clone().add(0, .25, 0))) continue;
            double gap = own.stream().mapToDouble(p -> p.at.distance(at)).min().orElse(9);
            if (gap > widest) { widest = gap; best = at; }
            if (gap > 1.2) break;
        }
        if (best == null) best = targeting.ground(around.clone().add(0, .2, 0));
        if (best == null || targeting.protectedAt(best)) return;
        Pool pool = new Pool();
        pool.spot = new MarkField.Spot(v(best), seed); pool.by = cast;
        // The pool belongs to its owner, not to the skill that spilled it.
        pools.add(proc(cast.source, null), best, pool, POOLS, POOL_TICKS + (int) (passive(cast.source, "blood_share", "linger", 0) * 20));
        fields.computeIfAbsent(cast.source.getUniqueId(), id -> new Field(cast.source));
    }
    private void spill(Cast cast, LivingEntity target) { spill(cast, target.getLocation(), target.getWidth() / 2 + .45); }
    /** Whoever walks over a pool drinks it, if it does them any good. */
    private void sip(Placed.Item<Pool> pool) {
        if (now() - pool.born < FRESH || (now() + pool.born) % 2 != 0) return;
        Player owner = pool.owner();
        if (on(owner, pool.at) && (missing(owner) > .004 || brimRoom(owner) > .004)) {
            drink(pool, owner);
            later(pool.cast, BloodVfx.Homeward.FLY, () -> regain(owner, POOL));
            return;
        }
        if (!knows(owner, "blood_share")) return;
        for (Player friend : targeting.allies(owner, pool.at, 2)) {
            if (friend.equals(owner) || !on(friend, pool.at) || missing(friend) < .004) continue;
            drink(pool, friend);
            later(pool.cast, BloodVfx.Homeward.FLY, () -> { heal(proc(owner, "blood_share"), friend, passive(owner, "blood_share", "friend", 0)); regain(owner, POOL / 2); });
            return;
        }
    }
    private static boolean on(Player player, Location at) {
        Location feet = player.getLocation();
        return Math.hypot(feet.getX() - at.getX(), feet.getZ() - at.getZ()) <= SIP && Math.abs(feet.getY() - at.getY()) < 1.5;
    }
    private void drink(Placed.Item<Pool> pool, Player by) { pools.remove(pool); flow(pool.cast, by, List.of(pool.at), true); }
    /** Shows blood streaming from these places into a player. */
    private void flow(Cast cast, Player into, List<Location> from, boolean small) {
        Anchor body = facing(follow(cast, into, 0), into);
        show(cast, into.getLocation(), Targeting.flat(into), new BloodVfx.Homeward(body, from.stream().map(SeriesRuntime::v).toList(), small), VisualStage.SKILL);
    }

    // ---- skills

    private Location hand(Player source, Vector way) {
        Location chest = source.getLocation().add(0, 1.15, 0);
        return chest.clone().add(way.clone().multiply(Math.max(.2, Math.min(.95, targeting.reach(chest, way, 1.1) - .15))));
    }
    /** The direction from the hands to whatever is under the crosshair. */
    private Vector toward(Player source, double range) {
        Location eye = source.getEyeLocation();
        Vector look = eye.getDirection();
        Vector way = eye.clone().add(look.clone().multiply(Math.max(3, targeting.reach(eye, look, range)))).toVector().subtract(hand(source, look).toVector());
        return way.lengthSquared() < .01 ? look : way.normalize();
    }
    static Vector turned(Vector from, Vector to, double most) {
        double angle = from.angle(to);
        if (!(angle > most)) return to.clone().normalize();
        Vector axis = from.clone().crossProduct(to);
        if (axis.lengthSquared() < 1e-8) axis = new Vector(0, 1, 0);
        return from.clone().rotateAroundAxis(axis.normalize(), most).normalize();
    }

    private static final class Parcel {
        final Location at; final Vector way; double gone; boolean stuck;
        Parcel(Location at, Vector way) { this.at = at; this.way = way; }
    }
    /**
     * The jet is made of parcels that keep flying the way they were fired, so it bends like water from a hose when
     * the player turns. Damage follows exactly that bent line.
     */
    private boolean pierce(Cast cast) {
        Player source = cast.source;
        double range = cast.value("range"), k = cast.power() * pay(source, cast.value("cost")) / BloodVfx.Jet.PULSES;
        Vector[] way = {toward(source, range)};
        Anchor hand = hold(cast, new Anchor(v(hand(source, way[0]))).turn(v(way[0])));
        BloodVfx.Stream stream = new BloodVfx.Stream();
        List<Parcel> parcels = new ArrayList<>();
        Map<UUID, Integer> touched = new HashMap<>();
        show(cast, hand(source, way[0]), way[0], new BloodVfx.Jet(hand, stream));
        int charge = BloodVfx.Jet.CHARGE, end = charge + BloodVfx.Jet.HOLD;
        every(cast, 1, 1, end + 1, i -> {
            if (i == end) { hand.end(); return; }
            way[0] = i < charge ? toward(source, range) : turned(way[0], toward(source, range), Math.toRadians(9));
            Location from = hand(source, way[0]);
            hand.move(v(from)).turn(v(way[0]));
            if (i < charge) return;
            parcels.removeIf(p -> p.stuck || p.gone >= range - .01);
            parcels.addFirst(new Parcel(from.clone(), way[0].clone()));
            for (Parcel p : parcels) {
                double step = Math.min(BloodVfx.Jet.SPEED, range - p.gone), free = targeting.reach(p.at, p.way, step);
                p.at.add(p.way.clone().multiply(free)); p.gone += step; p.stuck = free < step - .01;
            }
            List<Location> line = new ArrayList<>(List.of(from));
            boolean blocked = false;
            for (Parcel p : parcels) {
                Location before = line.getLast();
                if (targeting.clear(before, p.at)) { line.add(p.at.clone()); blocked = p.stuck; }
                else {
                    Vector gap = p.at.toVector().subtract(before.toVector());
                    double free = targeting.reach(before, gap, gap.length());
                    if (free > .05) line.add(before.clone().add(gap.normalize().multiply(free)));
                    blocked = true;
                }
                if (blocked) break;
            }
            stream.points = line.stream().map(SeriesRuntime::v).toList(); stream.blocked = blocked;
            if ((i - charge) % 4 != 2) return;
            Map<UUID, LivingEntity> met = new LinkedHashMap<>();
            for (int s = 1; s < line.size(); s++) {
                Vector part = line.get(s).toVector().subtract(line.get(s - 1).toVector());
                if (part.lengthSquared() > 1e-4) for (LivingEntity target : targeting.along(source, line.get(s - 1), part, part.length(), .4)) met.putIfAbsent(target.getUniqueId(), target);
            }
            stream.struck = met.values().stream().limit(2).map(t -> v(Targeting.chest(t))).toList();
            stream.pulse++;
            boolean first = true;
            for (LivingEntity target : met.values()) {
                if (!strike(cast, target, first ? k : k * SECONDARY)) continue;
                first = false;
                int times = touched.merge(target.getUniqueId(), 1, Integer::sum);
                if (times == 1 && touched.size() <= 4 || times == 4) spill(cast, target);
            }
        });
        return true;
    }

    private boolean wave(Cast cast) {
        double range = cast.value("range"), k = cast.power() * pay(cast.source, cast.value("cost"));
        Vector facing = Targeting.flat(cast.source);
        Location eye = cast.source.getEyeLocation();
        show(cast, new BloodVfx.Tide(range));
        Map<UUID, Integer> washed = new HashMap<>();
        Set<LivingEntity> seen = new HashSet<>();
        Set<Placed.Item<Pool>> waiting = new LinkedHashSet<>(pools.of(cast.source)), carried = new HashSet<>();
        every(cast, 1, 1, BloodVfx.Tide.ROLL, i -> {
            double front = BloodVfx.Tide.front(i + 1, range);
            for (LivingEntity target : targeting.cone(cast.source, eye, facing, front + .3, 180)) {
                if (!seen.add(target) || !strike(cast, target, k * .7 * (seen.size() == 1 ? 1 : SECONDARY))) continue;
                shove(cast, target, cast.origin, .5, .18);
                if (seen.size() <= 3) spill(cast, target);
            }
            // Only pools that lay there before the wave are swept along; each stops at a body, a wall or the end.
            waiting.removeIf(pool -> {
                if (pool.gone() || !pool.at.getWorld().equals(cast.origin.getWorld()) || Math.abs(pool.at.getY() - cast.origin.getY()) > 3) return true;
                Vector out = pool.at.toVector().subtract(cast.origin.toVector()).setY(0);
                double far = out.length();
                if (far > range || out.dot(facing) < -.4) return true;
                if (far > front && !carried.contains(pool)) return false;
                carried.add(pool);
                out = far < .3 ? facing.clone() : out.multiply(1 / far);
                Location next = targeting.ground(cast.origin.clone().add(out.multiply(front)).add(0, .3, 0));
                if (next == null || targeting.protectedAt(next) || !targeting.clear(pool.at.clone().add(0, .3, 0), next.clone().add(0, .3, 0))) return true;
                pool.at.setX(next.getX()); pool.at.setY(next.getY()); pool.at.setZ(next.getZ());
                List<LivingEntity> met = targeting.around(cast.source, next, 1.3, 2);
                if (met.isEmpty()) return false;
                if (washed.merge(met.getFirst().getUniqueId(), 1, Integer::sum) <= 3) strike(cast, met.getFirst(), k * .1);
                return true;
            });
        });
        return true;
    }

    /** One flight of the blade, out and back. */
    private static final class Flight { Location turn; LivingEntity main; boolean back; int age, length = BloodVfx.Saw.OUT, caught, cuts; final Set<UUID> cut = new HashSet<>(); }
    private boolean blade(Cast cast) {
        Player source = cast.source;
        LivingEntity aimed = targeting.aim(source, cast.value("range"));
        double k = cast.power() * pay(source, cast.value("cost")) / 2;
        double range = aimed == null ? cast.value("range") : Math.max(4, Targeting.chest(aimed).distance(source.getEyeLocation()) + 1.3);
        Vector look = toward(source, range);
        Vector way = aimed == null ? look : Targeting.chest(aimed).toVector().subtract(hand(source, look).toVector()).normalize(), across = new Vector(way.getZ(), 0, -way.getX()), side = across.lengthSquared() < .01 ? new Vector(1, 0, 0) : across.normalize();
        Location start = hand(source, way), goal = start.clone().add(way.clone().multiply(range)), at = start.clone();
        Anchor disc = hold(cast, new Anchor(v(start)).turn(v(way)));
        show(cast, start, way, new BloodVfx.Saw(disc));
        Flight fly = new Flight(); fly.main = aimed;
        every(cast, 1, 1, 64, i -> {
            if (disc.ended()) return;
            double t = Math.min(1, ++fly.age / (double) fly.length), bow = BloodVfx.Saw.bow(t, fly.back);
            Location from = fly.back ? fly.turn : start, to = fly.back ? source.getLocation().add(0, 1.05, 0) : goal;
            Location next = from.clone().add(to.toVector().subtract(from.toVector()).multiply(fly.back ? t : VfxShapes.out(t) * .35 + t * .65)).add(side.clone().multiply(bow));
            Vector step = next.toVector().subtract(at.toVector());
            boolean wall = !targeting.clear(at, next);
            if (!wall && step.lengthSquared() > 1e-4) {
                for (LivingEntity target : targeting.along(source, at, step, step.length(), .85)) {
                    if (!fly.cut.add(target.getUniqueId())) continue;
                    if (fly.main == null) fly.main = target;
                    if (!strike(cast, target, target.equals(fly.main) ? k : k * SECONDARY)) continue;
                    fly.cuts++; disc.phase++;
                    if (!fly.back && fly.cuts <= 3) spill(cast, target);
                }
                if (fly.back) for (Placed.Item<Pool> pool : pools.of(source)) if (now() - pool.born > 3 && carried(cast, pool, next)) { pools.remove(pool); disc.value = ++fly.caught; }
                at.setX(next.getX()); at.setY(next.getY()); at.setZ(next.getZ());
                disc.move(v(at)).turn(v(step));
            }
            if (!fly.back && (wall || t >= 1)) {
                fly.turn = at.clone(); fly.back = true; fly.cut.clear(); fly.cuts = fly.age = 0;
                fly.length = (int) Math.max(7, at.distance(source.getLocation()) / 1.05);
            } else if (fly.back && (wall || t >= 1)) {
                disc.end();
                // What it carries is never lost: it reaches the hand, or falls where the blade broke.
                if (!wall) regain(source, fly.caught * POOL); else for (int n = 0; n < fly.caught; n++) spill(cast, at, .4);
            }
        });
        return true;
    }

    /** The blade brings home what it touches. What it spilled itself comes along for certain, as soon as the blade is level with it. */
    private static boolean carried(Cast cast, Placed.Item<Pool> pool, Location blade) {
        Location home = cast.source.getLocation();
        if (!pool.at.getWorld().equals(blade.getWorld())) return false;
        return pool.at.distanceSquared(blade.clone().subtract(0, .8, 0)) <= 1.9 * 1.9 || pool.data.by == cast && flat(blade, home) <= flat(pool.at, home);
    }
    private static double flat(Location a, Location b) { return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()); }

    private boolean orbs(Cast cast) {
        Player source = cast.source;
        Halo old = halos.remove(source.getUniqueId());
        if (old != null) old.anchor.end();
        double force = pay(source, cast.value("cost"));
        Anchor body = facing(follow(cast, source, 0), source);
        int ticks = cast.ticks("duration"), count = cast.count("orbs");
        Halo halo = new Halo(cast, body, now(), now() + ticks, force, count);
        body.value = count;
        halos.put(source.getUniqueId(), halo);
        show(cast, new BloodVfx.Orbit(body, count, ticks));
        offer(halo);
        later(cast, ticks, () -> {
            if (!halos.remove(source.getUniqueId(), halo)) return;
            body.end();
            flow(cast, source, List.of(source.getLocation().add(Targeting.flat(source).multiply(1.3))), true);
            later(cast, BloodVfx.Homeward.FLY, () -> regain(source, halo.left * ORB));
        });
        return true;
    }
    /** The same key fires, again and again until the orbs are gone. */
    private void offer(Halo halo) {
        int left = (int) (halo.until - now());
        if (halo.left > 0 && left > 1) again(halo.cast, left, () -> { fire(halo, halo.cast.source.isSneaking() ? halo.left : 1); offer(halo); });
    }
    private void fire(Halo halo, int count) {
        Cast cast = halo.cast;
        Player source = cast.source;
        double range = cast.value("range");
        Location eye = source.getEyeLocation();
        Vector look = eye.getDirection(), facing = Targeting.flat(source);
        LivingEntity aimed = targeting.aim(source, range);
        List<LivingEntity> goals = new ArrayList<>();
        if (aimed != null) goals.add(aimed);
        if (count > 1) for (LivingEntity near : targeting.cone(source, eye, look, range, 70)) if (!goals.contains(near) && goals.size() < count) goals.add(near);
        List<Shot> shots = new ArrayList<>();
        var seat = VfxMath.Frame.facing(v(source.getLocation()), halo.anchor.direction(), 0);
        for (int n = 0; n < count && halo.left > 0; n++) {
            int index = --halo.left;
            halo.anchor.value = halo.left;
            V at = seat.point(BloodVfx.Orbit.place(index, halo.total, (int) (now() - halo.born)));
            Location from = new Location(source.getWorld(), at.x(), at.y(), at.z());
            if (!targeting.clear(eye, from)) from = eye.clone().add(facing.clone().multiply(.2)).subtract(0, .4, 0);
            LivingEntity target = goals.isEmpty() ? null : goals.get(n % goals.size());
            Location goal = target == null ? eye.clone().add(look.clone().multiply(targeting.reach(eye, look, range))) : Targeting.chest(target);
            Vector way = goal.toVector().subtract(from.toVector());
            if (way.lengthSquared() < .01) way = look.clone();
            way.normalize();
            // A volley opens like a flower before it closes on its targets.
            if (count > 1) way.add(from.toVector().subtract(source.getLocation().add(0, .7, 0).toVector()).normalize().multiply(target == null ? .12 : .5)).normalize();
            Shot shot = shoot(cast, from, way.multiply(1.35)).thickness(.4).life((int) (range / 1.2)).onHit((flying, met) -> {
                if (strike(cast, met, cast.power() * halo.force / halo.total) && index % 2 == 0) spill(cast, met);
                return true;
            });
            if (target != null) shot.homing(target, .3);
            if (launch(shot)) shots.add(shot);
        }
        if (!shots.isEmpty()) show(cast, shots.getFirst().at(), look, new BloodVfx.Volley(shots.stream().map(s -> s.anchor).toList(), v(look)));
        if (halo.left == 0 && halos.remove(source.getUniqueId(), halo)) halo.anchor.end();
    }

    private boolean bind(Cast cast) {
        Player source = cast.source;
        LivingEntity main = targeting.aim(source, cast.value("range"));
        if (main == null) return noTarget(source);
        double force = pay(source, cast.value("cost"));
        List<LivingEntity> bound = new ArrayList<>(List.of(main));
        for (LivingEntity near : targeting.around(source, main.getLocation(), 5, 3)) if (!near.equals(main) && bound.size() <= cast.count("others")) bound.add(near);
        for (LivingEntity target : bound) {
            boolean first = target == main;
            List<V> roots = new ArrayList<>();
            for (Placed.Item<Pool> pool : pools.near(source, target.getLocation(), 6))
                if (roots.size() < (first ? 4 : 1) && targeting.clear(pool.at.clone().add(0, .3, 0), Targeting.chest(target))) roots.add(v(pool.at));
            int count = roots.size(), tied = 16 + 6 * count;
            if (roots.isEmpty()) roots.add(v(hand(source, Targeting.flat(source))));
            double k = cast.power() * force * (first ? .6 + .1 * count : .7 * SECONDARY);
            Anchor body = facing(follow(cast, target, 0), source);
            show(cast, target.getLocation(), Targeting.flat(source), new BloodVfx.Threads(body, roots, tied, target.getWidth(), target.getHeight(), first));
            later(cast, BloodVfx.Threads.SHOOT, () -> { if (strike(cast, target, k * .4) && !controls.root(source, target, tied)) controls.slow(source, target, .3, tied); });
            later(cast, BloodVfx.Threads.SHOOT + tied, () -> { if (strike(cast, target, k * .6)) spill(cast, target); });
        }
        return true;
    }

    private boolean scale(Cast cast) {
        Scales old = scales.remove(cast.source.getUniqueId());
        if (old != null) old.anchor.end();
        int ticks = cast.ticks("duration"), count = cast.count("scales");
        Anchor body = facing(follow(cast, cast.source, 0), cast.source);
        body.value = count;
        Scales made = new Scales(cast, body, now() + ticks, count);
        scales.put(cast.source.getUniqueId(), made);
        show(cast, new BloodVfx.Plates(body, count, ticks));
        later(cast, ticks, () -> { if (scales.remove(cast.source.getUniqueId(), made)) body.end(); });
        return true;
    }

    private boolean recall(Cast cast) {
        List<Placed.Item<Pool>> found = pools.near(cast.source, cast.source.getLocation(), cast.value("range"));
        if (found.isEmpty()) return refuse(cast.source, "附近沒有血窪可以收回。");
        List<Location> from = found.stream().map(p -> p.at.clone()).toList();
        found.forEach(pools::remove);
        flow(cast, cast.source, from, false);
        Map<UUID, Integer> taken = new HashMap<>();
        LivingEntity[] main = {null};
        for (int i = 0; i < from.size(); i++) {
            Location pool = from.get(i);
            Set<UUID> met = new HashSet<>();
            later(cast, i + 3, () -> targeting.around(cast.source, pool, 1.8, 2.2).forEach(t -> lash(cast, t, met, taken, main)));
            later(cast, i + 8, () -> {
                Location low = pool.clone().add(0, 1, 0);
                Vector way = cast.source.getLocation().add(0, 1, 0).toVector().subtract(low.toVector());
                if (way.lengthSquared() > .04) targeting.along(cast.source, low, way, targeting.reach(low, way, way.length()), .6).forEach(t -> lash(cast, t, met, taken, main));
            });
            later(cast, i + BloodVfx.Homeward.FLY, () -> regain(cast.source, POOL));
        }
        return true;
    }
    private void lash(Cast cast, LivingEntity target, Set<UUID> met, Map<UUID, Integer> taken, LivingEntity[] main) {
        if (!met.add(target.getUniqueId()) || taken.merge(target.getUniqueId(), 1, Integer::sum) > 4) return;
        if (main[0] == null) main[0] = target;
        strike(cast, target, cast.power() / 4 * (target.equals(main[0]) ? 1 : SECONDARY));
    }

    private boolean moon(Cast cast) {
        Player source = cast.source;
        Location at = targeting.aimGround(source, cast.value("range"));
        if (at == null) return noGround(source);
        double radius = cast.value("radius"), k = cast.power() * pay(source, cast.value("cost"));
        Anchor middle = hold(cast, new Anchor(v(at)).turn(v(Targeting.flat(source)))), body = follow(cast, source, 0);
        BloodVfx.Sea sea = new BloodVfx.Sea();
        show(cast, at, Targeting.flat(source), new BloodVfx.Moon(middle, body, sea, radius));
        later(cast, BloodVfx.Moon.FALL, () -> {
            for (LivingEntity target : strikeAll(cast, targeting.around(source, at, radius, 6), k * .2)) shove(cast, target, at, .3, .4);
            every(cast, 4, 20, 6, i -> targeting.around(source, at, radius, 3).forEach(t -> controls.slow(source, t, .35, 24)));
        });
        for (int s = 0; s < BloodVfx.Moon.SURGES; s++) {
            int rise = BloodVfx.Moon.surge(s);
            later(cast, rise - BloodVfx.Moon.WARN, () -> {
                List<Location> spots = targeting.around(source, at, radius, 3).stream().limit(5).map(t -> { Location g = targeting.ground(t.getLocation(), 1, 4); return g == null ? t.getLocation() : g; }).toList();
                sea.rise(spots.stream().map(SeriesRuntime::v).toList(), rise);
                later(cast, BloodVfx.Moon.WARN, () -> {
                    Map<UUID, LivingEntity> pierced = new LinkedHashMap<>();
                    for (Location spot : spots) for (LivingEntity target : targeting.around(source, spot, 1.6, 3)) pierced.putIfAbsent(target.getUniqueId(), target);
                    List<LivingEntity> hurt = strikeAll(cast, List.copyOf(pierced.values()), k * .1);
                    for (int i = 0; i < hurt.size(); i++) { controls.push(hurt.get(i), new Vector(0, .34, 0)); if (i < 2) spill(cast, hurt.get(i)); }
                });
            });
        }
        later(cast, BloodVfx.Moon.DRAIN, () -> {
            for (LivingEntity target : strikeAll(cast, targeting.around(source, at, radius, 6), k * .3)) shove(cast, target, at, -.55, .35);
            List<Placed.Item<Pool>> swept = pools.near(source, at, radius + 1);
            swept.forEach(pools::remove);
            later(cast, BloodVfx.Moon.HOME - BloodVfx.Moon.DRAIN, () -> regain(source, cast.value("heal") + swept.size() * POOL));
        });
        return true;
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        Scales worn = scales.get(source.getUniqueId());
        if (worn == null || worn.until <= now() || worn.next > now()) return;
        worn.next = now() + 8;
        double force = pay(source, SCALE_COST);
        show(worn.cast, Targeting.chest(target), Targeting.flat(source), new BloodVfx.Shatter());
        if (strike(worn.cast, target, worn.cast.power() * force / worn.total)) spill(worn.cast, target);
        worn.anchor.value = --worn.left; worn.anchor.phase++;
        if (worn.left <= 0) { scales.remove(source.getUniqueId()); worn.anchor.end(); }
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        Scales worn = scales.get(victim.getUniqueId());
        if (worn != null && worn.until > now() && attacker != null) TalentMitigation.reduce(event, worn.cast.value("guard"));
    }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) {
        if (!desperate(victim) || beat.getOrDefault(victim.getUniqueId(), 0L) > now()) return;
        beat.put(victim.getUniqueId(), now() + 160);
        Cast cast = proc(victim, "blood_brink");
        onBody(cast, victim, new BloodVfx.Heartbeat(facing(follow(cast, victim, 0), victim)));
    }
    @Override public String gauge(Player player) {
        int count = pools.of(player).size();
        Halo halo = halos.get(player.getUniqueId()); Scales worn = scales.get(player.getUniqueId());
        StringJoiner line = new StringJoiner(" ");
        if (count > 0) line.add("§c血窪 " + count);
        if (halo != null) line.add("§4血星 " + halo.left);
        if (worn != null) line.add("§4赤鱗 " + worn.left);
        return line.length() == 0 ? null : line.toString();
    }

    @Override protected void onTick(long now) {
        for (Held item : held) if (!item.anchor.ended() && !alive(item.cast)) item.anchor.end();
        held.removeIf(item -> item.anchor.ended());
        halos.values().removeIf(halo -> !alive(halo.cast));
        scales.values().removeIf(worn -> !alive(worn.cast));
        for (Scales worn : scales.values()) facing(worn.anchor, worn.cast.source);
        if (now % 200 == 0) beat.values().removeIf(at -> at <= now);
        for (var iterator = fields.values().iterator(); iterator.hasNext(); ) {
            Field field = iterator.next();
            List<Placed.Item<Pool>> own = pools.of(field.source);
            Set<MarkField.Spot> live = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Placed.Item<Pool> pool : own) {
                MarkField.Spot spot = pool.data.spot;
                spot.at = v(pool.at); spot.since = (int) (now - pool.born); spot.left = Math.min(1, pool.left(now) / 40.0); spot.count = 1;
                live.add(spot);
            }
            field.spots.retainAll(live); field.spots.addAll(live);
            if (own.isEmpty()) { if (field.anchor != null) field.anchor.end(); iterator.remove(); }
            else draw(field, now);
        }
    }
    private void draw(Field field, long now) {
        if (hub.stage() == null || now < field.retry) return;
        Location at = field.source.getLocation();
        if (field.anchor != null && now - field.shown < VfxRuntime.MAX_DURATION) { field.anchor.move(v(at)); return; }
        field.anchor = new Anchor(v(at)); field.shown = now;
        if (hub.stage().show(field.source, name(), at, at.getDirection(), new MarkField(field.anchor, field.spots, BloodVfx::pool), 0, VisualStage.ULTIMATE) == null) { field.anchor = null; field.retry = now + 20; }
    }
    @Override protected void onCancel(Player player) {
        UUID id = player.getUniqueId();
        held.removeIf(item -> { if (!item.cast.source.getUniqueId().equals(id)) return false; item.anchor.end(); return true; });
        halos.remove(id); scales.remove(id); owed.remove(id); beat.remove(id);
        Field field = fields.remove(id);
        if (field != null && field.anchor != null) field.anchor.end();
    }
    @Override protected void onClear() {
        held.forEach(item -> item.anchor.end()); held.clear();
        fields.values().forEach(field -> { if (field.anchor != null) field.anchor.end(); }); fields.clear();
        halos.clear(); scales.clear(); owed.clear(); beat.clear();
    }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) { return BloodDemo.of(skill); }
}
