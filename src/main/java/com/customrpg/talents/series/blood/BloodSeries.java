package com.customrpg.talents.series.blood;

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
 * Blood pays with health and wants it back. Every hit spills a pool; pools are walked over, turned into
 * threads, used as doors, dragged home by the blade or called back all at once. Nothing here can kill its caster.
 */
public final class BloodSeries extends BloodArts {
    /** What one pool gives back, as a share of maximum health. */
    static final double POOL = .025, ORB = .008, SCALE_COST = .01;
    /** Below FLOOR no skill takes health any more; it works with WEAK of its power instead. */
    static final double FLOOR = .10, WEAK = .7;
    static final int POOLS = 8, POOL_TICKS = 200;
    /** A pool this near is a way in. */
    private static final double ENTRY = 3;
    private static final double SIP = 1.1;
    /** Whoever has no more than this left owes the whole power of the exchange. */
    static final double DRAINED = .2;
    static final int POURS = 2, AROUND = 4;
    /** How far the rope stretches, how far it jumps, and what each throb brings of the damage. */
    static final double ROPE = 24, JUMP = 8;
    private static final double[] THROBS = {.2, .2, .2, .4};
    private static final int FRESH = 12;
    /** Ticks between two bites of a hanging saw. */
    private static final int BITE = 5;
    /** Orbs meet a missile this near to the caster, or one that would strike within the next ticks. */
    private static final double CATCH = 2.4, SOON = 1.6, PASSING = 1.7;

    private static final class Pool { MarkField.Spot spot; Cast by; boolean lit; }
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
    /** A caster and the one enemy who will pay. It lasts from the first pull until the last throb. */
    private static final class Tie {
        final Cast cast; final Anchor anchor; final BloodVfx.Bond bond; Mode mode; LivingEntity target; Location last;
        /** The least health while tied, and how far the exchange brings it back. */
        double low, ceiling; int pours; boolean offered, filled;
        Tie(Cast cast, Anchor anchor, BloodVfx.Bond bond, LivingEntity target) { this.cast = cast; this.anchor = anchor; this.bond = bond; aim(target); }
        void aim(LivingEntity next) { target = next; last = next.getLocation(); bond.width = next.getWidth(); bond.height = next.getHeight(); bond.foe = v(last); }
        boolean lost() { return target.isDead() || !target.isValid() || !target.getWorld().equals(cast.source.getWorld()); }
    }
    private record Held(Cast cast, Anchor anchor) {}

    private final Placed<Pool> pools = this.<Pool>placed().onTick(this::sip);
    private final Map<UUID, Field> fields = new HashMap<>();
    private final Map<UUID, Halo> halos = new HashMap<>();
    private final Map<UUID, Scales> scales = new HashMap<>();
    private final Map<UUID, Tie> ties = new HashMap<>();
    /** Who is under the ground at the moment. */
    private final Map<UUID, Cast> sunk = new HashMap<>();
    /** Health spent and not yet recovered. This part comes back as it is and does not use up the healing allowance. */
    private final Map<UUID, Double> owed = new HashMap<>();
    private final Map<UUID, Long> beat = new HashMap<>();
    /** Anchors this series moves itself; they end with their cast. */
    private final List<Held> held = new ArrayList<>();

    public BloodSeries(TalentRuntimes hub) {
        super(hub);
        active("blood_blade", this::blade).value("cost", 0, .1).value("range", 6, 16);
        active("blood_pierce", this::pierce).value("cost", 0, .1).value("range", 8, 21);
        active("blood_return", this::recall).value("range", 8, 28);
        active("blood_orbs", this::orbs).value("cost", 0, .1).value("orbs", 2, 5).value("duration", 4, 11).value("range", 8, 24);
        active("blood_dive", this::dive).value("cost", 0, .1).value("range", 10, 24).value("ahead", 4, 10).value("radius", 1.5, 4);
        active("blood_scale", this::scale).value("scales", 2, 8).value("duration", 4, 14).value("guard", 0, .2);
        active("blood_bind", this::bind).value("cost", 0, .1).value("range", 6, 20).value("others", 0, 4);
        ultimate("blood_debt", this::debt).value("cost", 0, .2).value("range", 8, 20).value("rope", 1, 3).value("least", 1, 8).value("back", .3, .8).value("pour", .05, .25);
        passive("blood_brink").value("below", .2, .6).value("more", 0, .25);
        passive("blood_share").value("linger", 0, 10).value("friend", 0, .06);
        passive("blood_brim").value("cap", 0, .2).value("hold", 2, 12);
        passive("blood_blade_hang").value("seconds", .5, 3).value("share", 0, .5);
        passive("blood_orbs_guard");
    }

    // ---- paying and getting back

    /** Takes the price in health and returns how strong the skill is. Too little health means a weaker skill, never none. */
    @Override double pay(Player source, double cost) {
        if (cost <= 0) return 1;
        double max = source.getMaxHealth();
        if (source.getHealth() - cost * max < FLOOR * max || !bleed(source, cost)) return WEAK;
        owe(source, cost);
        return 1;
    }
    @Override void owe(Player source, double share) { owed.merge(source.getUniqueId(), share, Double::sum); }
    static double missing(Player player) { return Math.max(0, 1 - player.getHealth() / player.getMaxHealth()); }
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
    static Anchor facing(Anchor anchor, Player player) { return anchor.turn(v(Targeting.flat(player))); }
    private void onBody(Cast cast, Player body, VfxRuntime.Effect effect) { show(cast, body.getLocation(), Targeting.flat(body), effect, VisualStage.STATUS); }
    private boolean desperate(Player source) { return knows(source, "blood_brink") && left(source) < passive(source, "blood_brink", "below", 0); }
    @Override boolean strike(Cast cast, LivingEntity target, double k) {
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
    @Override void spill(Cast cast, LivingEntity target) { spill(cast, target.getLocation(), target.getWidth() / 2 + .45); }
    /** Whoever walks over a pool drinks it, if it does them any good. */
    private void sip(Placed.Item<Pool> pool) {
        if (now() - pool.born < FRESH || (now() + pool.born) % 2 != 0) return;
        Player owner = pool.owner();
        if (on(owner, pool.at) && (missing(owner) > .004 || brimRoom(owner) > .004 || clotted(owner))) {
            drink(pool, owner);
            // The blood that washes a debt away is used up by it; only what is left of the pool comes back.
            double rest = POOL - wash(owner);
            if (rest > 1e-6) later(pool.cast, BloodVfx.Homeward.FLY, () -> regain(owner, rest));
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
    @Override boolean tap(Player source, Player drinker, double radius) {
        for (Placed.Item<Pool> pool : pools.near(source, drinker.getLocation(), radius)) { drink(pool, drinker); return true; }
        return false;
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

    /** One flight of the blade, out and back. */
    private static final class Flight { Location turn; LivingEntity main; boolean back; int age, length = BloodVfx.Saw.OUT, caught, cuts, hang; final Set<UUID> cut = new HashSet<>(); }
    private boolean blade(Cast cast) {
        Player source = cast.source;
        LivingEntity aimed = targeting.aim(source, cast.value("range"));
        double k = cast.power() * pay(source, cast.value("cost")) / 2;
        double range = aimed == null ? cast.value("range") : Math.max(4, Targeting.chest(aimed).distance(source.getEyeLocation()) + 1.3);
        Vector look = toward(source, range);
        Vector way = aimed == null ? look : Targeting.chest(aimed).toVector().subtract(hand(source, look).toVector()).normalize(), across = new Vector(way.getZ(), 0, -way.getX()), side = across.lengthSquared() < .01 ? new Vector(1, 0, 0) : across.normalize();
        Location start = hand(source, way), goal = start.clone().add(way.clone().multiply(range)), at = start.clone();
        Anchor disc = hold(cast, new Anchor(v(start)).turn(v(way)));
        BloodVfx.Saw saw = new BloodVfx.Saw(disc);
        show(cast, start, way, saw);
        Flight fly = new Flight(); fly.main = aimed;
        int hang = (int) (passive(source, "blood_blade_hang", "seconds", 0) * 20);
        if (hang > 0) again(cast, 40, () -> { fly.hang = hang; saw.hung = true; });
        every(cast, 1, 1, 64 + hang, i -> {
            if (disc.ended()) return;
            if (fly.hang > 0) {
                if (fly.hang % BITE == 0) gnaw(cast, fly, at, k * 2 * passive(source, "blood_blade_hang", "share", 0) * BITE / hang, disc);
                if (--fly.hang > 0) return;
                // Home from here. Whoever was cut on the way back already is not cut again.
                saw.hung = false; if (!fly.back) { fly.cut.clear(); fly.cuts = 0; }
                fly.turn = at.clone(); fly.back = true; fly.age = 0; fly.length = home(at, source);
            }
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
                fly.length = home(at, source);
            } else if (fly.back && (wall || t >= 1)) {
                disc.end(); close(cast);
                // What it carries is never lost: it reaches the hand, or falls where the blade broke.
                if (!wall) regain(source, fly.caught * POOL); else for (int n = 0; n < fly.caught; n++) spill(cast, at, .4);
            }
        });
        return true;
    }

    private static int home(Location at, Player source) { return (int) Math.max(7, at.distance(source.getLocation()) / 1.05); }
    /** One bite of the saw that hangs in the air. */
    private void gnaw(Cast cast, Flight fly, Location at, double k, Anchor disc) {
        for (LivingEntity target : targeting.around(cast.source, at.clone().subtract(0, .6, 0), 1.5, 2)) {
            if (fly.main == null) fly.main = target;
            if (strike(cast, target, target.equals(fly.main) ? k : k * SECONDARY)) disc.phase++;
        }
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

    /** An orb leaves its circle for every arrow that comes at the caster. Both are gone. */
    private void guard(Halo halo) {
        Player source = halo.cast.source;
        Location chest = source.getLocation().add(0, 1, 0);
        for (Incoming missile : incoming(source, chest, 7)) {
            if (halo.left <= 0) break;
            Vector gap = chest.toVector().subtract(missile.at().toVector()), way = missile.velocity();
            double speed = way.lengthSquared(), soon = speed < 1e-6 ? 0 : gap.dot(way) / speed;
            if (soon < 0 || gap.clone().subtract(way.clone().multiply(soon)).length() > PASSING || gap.length() > CATCH && soon > SOON) continue;
            missile.stop().run();
            int index = --halo.left;
            halo.anchor.value = halo.left;
            var seat = VfxMath.Frame.facing(v(source.getLocation()), halo.anchor.direction(), 0);
            // It is met on its way in, never in the caster's face.
            Location at = gap.length() > CATCH ? missile.at() : chest.clone().subtract(gap.lengthSquared() < .01 ? Targeting.flat(source).multiply(-CATCH) : gap.normalize().multiply(CATCH));
            show(halo.cast, source.getLocation(), Targeting.flat(source), new BloodArtsVfx.Gulp(new Anchor(v(source.getLocation())).turn(v(Targeting.flat(source))), seat.point(BloodVfx.Orbit.place(index, halo.total, (int) (now() - halo.born))), v(at), v(way)));
        }
        if (halo.left > 0) return;
        halo.anchor.end(); close(halo.cast);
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
            Vector flat = Targeting.flat(source);
            if (roots.isEmpty()) roots.add(VfxMath.Frame.facing(v(source.getLocation()), v(flat), 0).point(new V(bound.indexOf(target) % 2 == 0 ? -.45 : .45, .75, .3)));
            double k = cast.power() * force * (first ? .6 + .1 * count : .7 * SECONDARY);
            Anchor body = facing(follow(cast, target, 0), source);
            show(cast, target.getLocation(), Targeting.flat(source), new BloodVfx.Threads(body, roots, tied, target.getWidth(), target.getHeight(), first, count == 0));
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
        show(cast, new BloodVfx.Plates(body, count, ticks, knows(cast.source, "blood_scale_clot")));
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

    // ---- 血遁

    /** The pool the player looks at, if there is a way there and room to stand. Far ones win when both lie in the same line of sight. */
    private Placed.Item<Pool> door(Player source, double range) {
        Location eye = source.getEyeLocation(), feet = source.getLocation();
        Vector look = eye.getDirection(), flat = Targeting.flat(source);
        record Way(Placed.Item<Pool> pool, double angle) {}
        List<Way> ways = new ArrayList<>();
        for (Placed.Item<Pool> pool : pools.near(source, feet, range)) {
            Vector to = pool.at.toVector().subtract(eye.toVector()), along = to.clone().setY(0);
            if (flat(pool.at, feet) <= ENTRY || along.angle(flat) > Math.toRadians(12)) continue;
            double angle = to.angle(look);
            if (angle <= Math.toRadians(30)) ways.add(new Way(pool, angle));
        }
        ways.sort(Comparator.comparingDouble(Way::angle));
        for (Way way : ways) if (targeting.clear(eye, way.pool.at.clone().add(0, .3, 0)) && targeting.landing(source, way.pool.at) != null) return way.pool;
        return null;
    }
    private boolean dive(Cast cast) {
        Player source = cast.source;
        Placed.Item<Pool> door = door(source, cast.value("range"));
        Location goal = door == null ? targeting.slide(source, Targeting.flat(source), cast.value("ahead")) : targeting.landing(source, door.at);
        if (goal == null) return refuse(source, "前面沒有地方可以鑽出來。");
        Location start = source.getLocation(), floor = targeting.ground(start.clone().add(0, .2, 0)), from = floor == null ? start : floor;
        double force = 1;
        List<Placed.Item<Pool>> entries = pools.near(source, start, ENTRY);
        if (entries.isEmpty()) { force = pay(source, cast.value("cost")); spill(cast, start, 0); }
        double k = cast.power() * force;
        // The way of the blood over the ground, for the eyes of friends.
        int parts = Math.clamp((int) Math.ceil(from.distance(goal) / 1.6), 2, 10);
        List<V> way = new ArrayList<>();
        for (int i = 0; i <= parts; i++) {
            Location at = from.clone().add(goal.toVector().subtract(from.toVector()).multiply(i / (double) parts)), low = i == 0 || i == parts ? at : targeting.ground(at.clone().add(0, .3, 0));
            way.add(v(low == null ? at : low));
        }
        show(cast, from, Targeting.flat(source), new BloodVfx.Sink(way, entries.isEmpty() ? way.getFirst() : v(entries.getFirst().at), v(Targeting.flat(source))));
        sunk.put(source.getUniqueId(), cast);
        hub.stealth().hide(source, BloodVfx.Sink.UNDER + 1, () -> {});
        later(cast, BloodVfx.Sink.UNDER, () -> {
            sunk.remove(source.getUniqueId(), cast);
            goal.setYaw(source.getLocation().getYaw()); goal.setPitch(source.getLocation().getPitch());
            blink(cast, goal);
            hub.stealth().reveal(source);
            Location at = source.getLocation();
            show(cast, new BloodVfx.Spikes(cast.value("radius")));
            List<LivingEntity> hurt = strikeAll(cast, targeting.around(source, at, cast.value("radius"), 3), k);
            for (LivingEntity target : hurt) shove(cast, target, at, .25, .3);
            if (!hurt.isEmpty()) spill(cast, hurt.getFirst());
        });
        return true;
    }

    // ---- 血債血償

    /** What the enemy would pay with this share of health left. The price alone is worth nothing yet. */
    private static double owing(double power, double least, double cost, double left) {
        return least + (power - least) * Math.clamp((1 - cost - left) / (1 - cost - DRAINED), 0, 1);
    }
    private static double owing(Cast cast, double left) { return owing(cast.power(), cast.value("least"), cast.value("cost"), left); }
    private double fury(Player source, double left) { return left < passive(source, "blood_brink", "below", 0) ? 1 + passive(source, "blood_brink", "more", 0) : 1; }
    static double left(Player source) { return source.getHealth() / source.getMaxHealth(); }

    private boolean debt(Cast cast) {
        Player source = cast.source;
        LivingEntity target = targeting.aim(source, cast.value("range"));
        if (target == null) return noTarget(source);
        double max = source.getMaxHealth(), price = Math.min(cast.value("cost"), Math.max(0, source.getHealth() - 1) / max);
        source.setHealth(source.getHealth() - price * max);
        owed.merge(source.getUniqueId(), price, Double::sum);
        int ticks = cast.ticks("rope");
        Tie tie = new Tie(cast, facing(follow(cast, source, 0), source), new BloodVfx.Bond(), target);
        tie.low = left(source); tie.ceiling = cast.value("back"); tie.bond.left = tie.low;
        ties.put(source.getUniqueId(), tie);
        tie.mode = enter(cast, ticks).each(age -> pull(tie, age)).onEnd(how -> { if (how == Mode.End.BROKEN) drop(tie); else settle(tie); });
        show(cast, new BloodVfx.Rope(tie.anchor, tie.bond, ticks));
        return true;
    }
    private void pull(Tie tie, int age) {
        Player source = tie.cast.source;
        tie.low = Math.min(tie.low, left(source));
        tie.bond.left = tie.low;
        if (!attached(tie) || tie.last.distance(source.getLocation()) > ROPE) { tie.mode.stop(); return; }
        boolean room = age >= 5 && tie.pours < POURS && tie.low > DRAINED + .01;
        if (room && !tie.offered) { tie.offered = true; again(tie.cast, tie.mode.left() + 1, () -> pour(tie)); }
        if (!room && tie.offered) { tie.offered = false; close(tie.cast); }
    }
    /** When the enemy falls the rope leaps to the next one. False when nobody is there. */
    private boolean attached(Tie tie) {
        if (!tie.lost()) { tie.last = tie.target.getLocation(); tie.bond.foe = v(tie.last); return true; }
        if (!tie.last.getWorld().equals(tie.cast.source.getWorld())) return false;
        List<LivingEntity> near = targeting.around(tie.cast.source, tie.last, JUMP, 5);
        if (near.isEmpty()) return false;
        tie.aim(near.getFirst()); tie.bond.jumps++;
        return true;
    }
    /** The second press: more of the caster's own blood. It hurts the enemy more, and this part stays lost. */
    private void pour(Tie tie) {
        Player source = tie.cast.source;
        tie.offered = false;
        double share = Math.min(tie.cast.value("pour"), left(source) - DRAINED);
        if (share <= 0) return;
        source.setHealth(source.getHealth() - share * source.getMaxHealth());
        tie.low = Math.min(tie.low, left(source)); tie.ceiling -= share;
        tie.pours++; tie.bond.pours++; tie.bond.left = tie.low;
    }
    /** The stream stands still for a moment, turns, and brings everything back. */
    private void settle(Tie tie) {
        Cast cast = tie.cast;
        close(cast);
        tie.bond.turned = true;
        later(cast, BloodVfx.Rope.FILL, () -> fill(tie));
        for (int i = 0; i < THROBS.length; i++) {
            int beat = i;
            later(cast, BloodVfx.Rope.throb(i), () -> {
                if (attached(tie)) hit(cast, tie.target, owing(cast, tie.low) * fury(cast.source, tie.low) * THROBS[beat]);
                if (beat < THROBS.length - 1) return;
                if (tie.last.getWorld().equals(cast.source.getWorld())) for (int n = 0; n < AROUND; n++) spill(cast, tie.last, tie.bond.width / 2 + 1.1);
                ties.remove(cast.source.getUniqueId(), tie);
            });
        }
    }
    /** Set, not healed: what a fight allows everybody to heal would swallow most of it. */
    private void fill(Tie tie) {
        Player source = tie.cast.source;
        double gain = tie.ceiling - left(source);
        tie.filled = true;
        if (gain <= 0) return;
        source.setHealth(Math.min(source.getMaxHealth(), tie.ceiling * source.getMaxHealth()));
        owed.computeIfPresent(source.getUniqueId(), (id, rest) -> rest > gain ? rest - gain : null);
        tie.bond.left = tie.ceiling;
    }
    private void drop(Tie tie) { tie.anchor.end(); ties.remove(tie.cast.source.getUniqueId(), tie); }

    /** Carried and not cooling down. */
    private boolean ready(Player player, String skill) {
        return knows(player, skill) && plugin.getTalentManager().getPlayerTalents(player).carries(skill)
                && (plugin.getTalentSkillManager() == null || plugin.getTalentSkillManager().remaining(player, skill) == 0);
    }
    private static String percent(double k) { return Math.round(k * 100) + "%"; }
    /** What the exchange is worth at this moment: the damage, and the health it would add. */
    private String forecast(Player player) {
        double cost = passive(player, "blood_debt", "cost", 0), left = Math.max(0, left(player) - cost), gain = passive(player, "blood_debt", "back", 0) - left(player);
        double k = owing(plugin.getTalentManager().findTalent("blood_debt").power(1), passive(player, "blood_debt", "least", 0), cost, left) * fury(player, left);
        return "§4換命 " + percent(k) + (gain >= .005 ? " §c回血 " + percent(gain) : "");
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        super.basicHit(source, target, damage);
        Scales worn = scales.get(source.getUniqueId());
        if (worn == null || worn.until <= now() || worn.next > now()) return;
        worn.next = now() + 8;
        double force = pay(source, SCALE_COST);
        show(worn.cast, Targeting.chest(target), Targeting.flat(source), new BloodVfx.Shatter());
        if (strike(worn.cast, target, worn.cast.power() * force / worn.total)) spill(worn.cast, target);
        worn.anchor.value = --worn.left; worn.anchor.phase++;
        if (worn.left <= 0) { scales.remove(source.getUniqueId()); worn.anchor.end(); }
    }
    /**
     * Whoever is tied cannot fall. A deadly blow is caught here and not in lastStand, where the rescue of another
     * branch could be asked first and would be spent for nothing.
     */
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        Scales worn = scales.get(victim.getUniqueId());
        if (worn != null && worn.until > now() && attacker != null) TalentMitigation.reduce(event, worn.cast.value("guard"));
        if (event.getCause() != EntityDamageEvent.DamageCause.VOID && event.getCause() != EntityDamageEvent.DamageCause.KILL) {
            if (sunk.containsKey(victim.getUniqueId())) { avert(event); return; }
            if (worn != null && worn.until > now() && knows(victim, "blood_scale_clot")) withhold(event, victim);
            Tie tie = ties.get(victim.getUniqueId());
            if (tie != null && !tie.filled && event.getFinalDamage() >= victim.getHealth()) {
                victim.setHealth(Math.min(1, victim.getHealth()));
                tie.low = Math.min(tie.low, left(victim)); tie.bond.left = tie.low; tie.bond.saved++;
                avert(event);
                return;
            }
        }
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
        tell(player, line);
        Tie tie = ties.get(player.getUniqueId());
        if (tie != null) { if (!tie.bond.turned) line.add(tie.mode.bar("§4換命 " + percent(owing(tie.cast, tie.low) * fury(player, tie.low)))); }
        else if (ready(player, "blood_debt")) line.add(forecast(player));
        return line.length() == 0 ? null : line.toString();
    }

    @Override protected void onTick(long now) {
        super.onTick(now);
        for (Held item : held) if (!item.anchor.ended() && !alive(item.cast)) item.anchor.end();
        held.removeIf(item -> item.anchor.ended());
        halos.values().removeIf(halo -> !alive(halo.cast));
        for (Halo halo : List.copyOf(halos.values())) if (knows(halo.cast.source, "blood_orbs_guard")) guard(halo);
        halos.values().removeIf(halo -> halo.left <= 0);
        scales.values().removeIf(worn -> !alive(worn.cast));
        ties.values().removeIf(tie -> { if (alive(tie.cast)) return false; tie.anchor.end(); return true; });
        for (Tie tie : ties.values()) { facing(tie.anchor, tie.cast.source); if (!tie.lost()) tie.bond.foe = v(tie.target.getLocation()); }
        sunk.values().removeIf(cast -> !alive(cast));
        for (Scales worn : scales.values()) facing(worn.anchor, worn.cast.source);
        if (now % 200 == 0) beat.values().removeIf(at -> at <= now);
        for (var iterator = fields.values().iterator(); iterator.hasNext(); ) {
            Field field = iterator.next();
            List<Placed.Item<Pool>> own = pools.of(field.source);
            Set<MarkField.Spot> live = Collections.newSetFromMap(new IdentityHashMap<>());
            // The pool a dive would come out of now shows itself.
            if (now % 4 == 0) {
                Placed.Item<Pool> door = ready(field.source, "blood_dive") ? door(field.source, passive(field.source, "blood_dive", "range", 0)) : null;
                for (Placed.Item<Pool> pool : own) pool.data.lit = pool == door;
            }
            for (Placed.Item<Pool> pool : own) {
                MarkField.Spot spot = pool.data.spot;
                spot.at = v(pool.at); spot.since = (int) (now - pool.born); spot.left = Math.min(1, pool.left(now) / 40.0); spot.count = pool.data.lit ? 2 : 1;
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
        super.onCancel(player);
        UUID id = player.getUniqueId();
        held.removeIf(item -> { if (!item.cast.source.getUniqueId().equals(id)) return false; item.anchor.end(); return true; });
        halos.remove(id); scales.remove(id); sunk.remove(id);
        Tie tie = ties.get(id);
        if (tie != null) drop(tie);
        owed.remove(id); beat.remove(id);
        Field field = fields.remove(id);
        if (field != null && field.anchor != null) field.anchor.end();
    }
    @Override protected void onClear() {
        super.onClear();
        held.forEach(item -> item.anchor.end()); held.clear();
        fields.values().forEach(field -> { if (field.anchor != null) field.anchor.end(); }); fields.clear();
        ties.values().forEach(tie -> tie.anchor.end()); ties.clear(); sunk.clear();
        halos.clear(); scales.clear(); owed.clear(); beat.clear();
    }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) { return BloodDemo.of(skill); }
}
