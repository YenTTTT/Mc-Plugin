package com.customrpg.talents.series.assassin;

import com.customrpg.managers.MobManager;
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
 * Assassins fight from several places at once. Skills leave doubles where they were used, doubles repeat what
 * their owner does, and every blow asks where it came from: an enemy can only watch one of them.
 */
public final class AssassinSeries extends SeriesRuntime {
    static final int DOUBLES = 3, LIFE = 160, COPY_GATE = 12, AFTERGLOW = 20;
    static final double BACKSTAB = 1.3, EXPOSED = .08, CROWDED = 1.3, LEASH = 30, COPY_REACH = 8;
    /** Shares of the power: what the player does alone, and what every double adds. */
    /** The first cut at a healthy enemy, as a share of the power; at the edge of death it is worth twice as much. */
    static final double FIRST_CUT = .16, WEAK = .35;
    /** Presses closer together than this are one press. */
    static final int GAP = 5;
    /** Ticks between two stabs of a double off the leash; what the first one on an enemy is worth more than the others. */
    static final int PACE = 14;
    static final double PACK_FIRST = .42, PACK_EACH = .16;
    /** What one prick of a caltrop and one cut added to the flurry are worth. */
    static final double PRICK = .05, MORE_CUT = .06;
    static final double CROSS_OWN = .7, CROSS_COPY = .1, RUSH_OWN = .44, RUSH_COPY = .14;

    static final class Haze { final double radius; final AssassinVfx.Smoke effect; int turn, cuts; Haze(double radius, AssassinVfx.Smoke effect) { this.radius = radius; this.effect = effect; } }
    private static final class Seal { Cast cast; LivingEntity target; AssassinVfx.Daggers daggers; Anchor anchor; long until; boolean closing; }
    /** The next own blow before this time is an ambush. A firm one is not spoiled by being hit. */
    private record Veil(Cast cast, long until, boolean firm) {}
    /** Caltrops on the ground: how often each enemy was pricked, and when it can be again. */
    private static final class Strewn { Caltrops effect; final Map<UUID, Integer> pricks = new HashMap<>(); final Map<UUID, Long> next = new HashMap<>(); }
    /** Ten steps: cuts in hand, how many were given out in all, and who was cut last. */
    private static final class Spree {
        final Cast cast; final Mode mode; final Anchor blades; final Map<AssassinVfx.Stroke, V> strokes = new IdentityHashMap<>(); Anchor omen; LivingEntity last, weak; int cuts, given; long pressed;
        Spree(Cast cast, Mode mode, Anchor blades) { this.cast = cast; this.mode = mode; this.blades = blades; cuts = given = cast.count("cuts"); }
    }
    private record Way(LivingEntity target, Location goal) {}
    private static final class Crew { final Player owner; final List<Shade> shades = new ArrayList<>(); final List<Troupe.Cut> cuts = new ArrayList<>(); Anchor anchor; long shown, busy; Crew(Player owner) { this.owner = owner; } }

    private final Placed<Shade> doubles = this.<Shade>placed().onTick(this::watch);
    private final Placed<Haze> smokes = this.<Haze>placed().onTick(this::pulse);
    private final Placed<Strewn> caltrops = this.<Strewn>placed().onTick(this::prick);
    private final Placed<Straw> dummies = this.<Straw>placed().onTick(item -> item.data.tick((int) (now() - item.born))).onExpire(item -> item.data.end());
    private final Venom venom = new Venom(this, targeting, marks(VenomVfx::veins));
    private final Map<UUID, Straw> straws = new HashMap<>();
    private final Map<UUID, Crew> crews = new HashMap<>();
    private final Map<UUID, Seal> seals = new HashMap<>();
    private final Map<UUID, Veil> veils = new HashMap<>();
    private final Map<UUID, LivingEntity> prey = new HashMap<>();
    private final Map<UUID, Spree> sprees = new HashMap<>();
    /** Ticks until which something holds, per player: hard to hit after a cut, half a step ahead, and the pauses of small gifts. */
    private final Map<UUID, Long> blurred = new HashMap<>(), nimble = new HashMap<>(), nextCopy = new HashMap<>(), nextHeal = new HashMap<>(), nextKill = new HashMap<>();

    public AssassinSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.ASSASSIN);
        active("assassin_step", this::step).value("range", 6, 24).value("window", 1, 8);
        active("assassin_cross", this::cross).value("range", 6, 28);
        active("assassin_flurry", this::flurry).value("range", 2, 6).value("reach", 3, 14);
        active("assassin_stealth", this::stealth).value("duration", 1, 8);
        active("assassin_smoke", this::smoke).value("range", 6, 24).value("radius", 2, 6).value("duration", 2, 12);
        active("assassin_mark", this::mark).value("range", 6, 24).value("duration", 4, 20);
        active("assassin_rush", this::rush).value("range", 6, 24);
        active("assassin_venom", this::poison).value("duration", 3, 14).value("spread", 2, 8).value("doses", 1, 4);
        active("assassin_decoy", this::decoy).value("wait", .5, 4).value("range", 4, 24).value("window", 1, 8).value("stays", 1, 10).value("back", 0, 8);
        active("assassin_pack", this::pack).value("range", 6, 24).value("duration", 1.5, 8);
        passive("assassin_cross_caltrops").value("radius", 1, 4).value("duration", 2, 10).value("slow", .05, .5).value("pricks", 1, 5);
        passive("assassin_smoke_blast").value("stun", .2, 1.5);
        passive("assassin_flurry_more").value("most", 1, AssassinVfx.Flurry.EXTRA).value("reach", 4, 9);
        ultimate("assassin_tensteps", this::tenSteps).value("range", 8, 24).value("seconds", 3, 12).value("cuts", 1, 4).value("most", 3, 10).value("back", 0, 3).value("guard", 0, .9);
        passive("assassin_vigil").value("count", 0, 2).value("linger", 0, 8);
        passive("assassin_edge").value("bonus", 0, .3).value("heal", 0, .04);
        passive("assassin_feint").value("window", .5, 4).value("guard", 0, .9);
    }

    // ---- doubles

    private int limit(Player source) { return DOUBLES + (int) passive(source, "assassin_vigil", "count", 0); }
    private int life(Player source) { return LIFE + (int) (passive(source, "assassin_vigil", "linger", 0) * 20); }
    int standing(Player source) { return doubles.of(source).size(); }
    List<Location> places(Player source) { return doubles.of(source).stream().map(item -> place(item, source)).toList(); }
    private static Location place(Placed.Item<Shade> item, Player like) { V at = item.data.at; return new Location(like.getWorld(), at.x(), at.y(), at.z()); }
    private static Location heart(Placed.Item<Shade> item, Player like) { return place(item, like).add(0, 1.2, 0); }

    /** The one effect that draws everything this player's doubles do. */
    private Crew crew(Player source) {
        Crew crew = crews.computeIfAbsent(source.getUniqueId(), id -> new Crew(source));
        crew.busy = now();
        if (crew.anchor == null || crew.anchor.ended() || now() - crew.shown > 5600) {
            if (crew.anchor != null) crew.anchor.end();
            Cast cast = proc(source, null);
            crew.anchor = follow(cast, source, 0); crew.shown = now();
            show(cast, source.getLocation(), new Vector(0, 0, 1), new Troupe(crew.anchor, crew.shades, crew.cuts));
        }
        return crew;
    }
    /** Leaves a double. One that already stands there is refreshed instead, so staying put never fills the stage. */
    private Placed.Item<Shade> leave(Cast cast, Location at, Vector facing) {
        Player source = cast.source;
        for (var item : doubles.of(source)) if (item.data.at.sub(v(at)).length() < CROWDED) {
            item.renew(now(), life(source)); item.data.facing = v(facing);
            return item;
        }
        Shade shade = new Shade(v(at), v(facing), cast.seed);
        var made = doubles.add(cast, at, shade, limit(source), life(source));
        crew(source).shades.add(shade);
        return made;
    }
    private void watch(Placed.Item<Shade> item) {
        Player source = item.owner();
        Shade shade = item.data;
        shade.left = Math.min(1, item.left(now()) / (double) LIFE);
        if (shade.at.sub(v(source.getLocation())).length() > LEASH) { doubles.remove(item); return; }
        LivingEntity target = prey.get(source.getUniqueId());
        if (target != null && shade.act == Shade.Act.STAND && !shade.hunting) {
            V to = v(target.getLocation()).sub(shade.at);
            if (to.length() < 20 && Math.hypot(to.x(), to.z()) > .3) shade.facing = shade.facing.lerp(new V(to.x(), 0, to.z()).unit(), .2).unit();
        }
    }
    /** Doubles that can reach a point without a wall in between, nearest first. */
    private List<Placed.Item<Shade>> able(Player source, Location point, double range) {
        return doubles.of(source).stream().filter(item -> heart(item, source).distance(point) <= range && targeting.clear(heart(item, source), point))
                .sorted(Comparator.comparingDouble(item -> heart(item, source).distanceSquared(point))).toList();
    }
    /** A double jumps at a target; its blade arrives a moment later. */
    private void lunge(Cast cast, Placed.Item<Shade> item, LivingEntity target, double k) {
        Location from = place(item, cast.source);
        item.data.lunge(v(target.getLocation()));
        later(cast, Shade.LUNGE, () -> strike(cast, target, k, from, false));
    }
    private boolean swap(Cast cast, Placed.Item<Shade> item) {
        Player source = cast.source;
        Location mine = source.getLocation(), there = place(item, source);
        if (item.gone() || source.collidesAt(there) || targeting.protectedAt(there)) return refuse(source, "那個位置現在站不下人。");
        LivingEntity target = prey.get(source.getUniqueId());
        Location goal = target != null && !target.isDead() && target.getWorld().equals(there.getWorld()) && target.getLocation().distance(there) < 24 ? facing(there, Targeting.chest(target)) : turned(there, mine);
        if (!blink(cast, goal)) return false;
        item.data.move(v(mine), v(flat(mine)));
        slipped(source);
        show(cast, mine, new Vector(0, 0, 1), new AssassinVfx.Slip(V.ZERO, v(there).sub(v(mine)), true));
        return true;
    }
    private void slipped(Player source) { if (knows(source, "assassin_feint")) nimble.put(source.getUniqueId(), now() + (long) (passive(source, "assassin_feint", "window", 0) * 20)); }

    // ---- where a blow comes from

    private static Vector flat(Location at) { double yaw = Math.toRadians(at.getYaw()); return new Vector(-Math.sin(yaw), 0, Math.cos(yaw)); }
    private static Location turned(Location at, Location like) { Location out = at.clone(); out.setYaw(like.getYaw()); out.setPitch(like.getPitch()); return out; }
    private static Location facing(Location feet, Location point) {
        Vector d = point.toVector().subtract(feet.toVector()).subtract(new Vector(0, 1.62, 0));
        Location out = feet.clone();
        out.setYaw((float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ()))); out.setPitch((float) -Math.toDegrees(Math.atan2(d.getY(), Math.hypot(d.getX(), d.getZ()))));
        return out;
    }
    /** The rear 140 degrees of where a body looks. */
    static boolean behind(LivingEntity target, Location from) {
        Location at = target.getLocation();
        Vector to = from.toVector().subtract(at.toVector()).setY(0);
        return to.lengthSquared() > .04 && flat(at).dot(to.normalize()) < -.34;
    }
    private boolean veiled(Player source, LivingEntity target) {
        Location at = target.getLocation();
        for (var smoke : smokes.of(source)) if (smoke.at.getWorld().equals(at.getWorld()) && Math.abs(at.getY() - smoke.at.getY()) < 4
                && Math.hypot(at.getX() - smoke.at.getX(), at.getZ() - smoke.at.getZ()) <= smoke.data.radius + .3) return true;
        return false;
    }
    /** Every blow of this branch. Own ones spend an ambush; all of them can be backstabs and drive in a dagger of the seal. How bad it was, or -1 when it did not land. */
    private int strike(Cast cast, LivingEntity target, double k, Location from, boolean own) {
        int kind = blow(cast, target, k, from, own, behind(target, from));
        if (kind >= 0) cut(cast.source, target, from, kind);
        return kind;
    }
    /** How bad it was, or -1 when it did not land. */
    private int blow(Cast cast, LivingEntity target, double k, Location from, boolean own, boolean rear) {
        Player source = cast.source;
        Veil veil = own ? veils.remove(source.getUniqueId()) : null;
        if (veil != null && veil.until < now()) veil = null;
        boolean back = veil != null || rear || veiled(source, target);
        double factor = back ? BACKSTAB + passive(source, "assassin_edge", "bonus", 0) : 1;
        boolean landed = hit(cast, target, k * factor);
        if (veil != null) landed |= hit(veil.cast, target, veil.cast.power() * factor);
        if (!landed) return -1;
        if (own) prey.put(source.getUniqueId(), target);
        if (back) {
            controls.expose(source, target, EXPOSED, 60);
            if (own && knows(source, "assassin_edge") && nextHeal.getOrDefault(source.getUniqueId(), 0L) <= now()) {
                nextHeal.put(source.getUniqueId(), now() + 40);
                heal(cast, source, passive(source, "assassin_edge", "heal", 0));
            }
        }
        press(source, target, from);
        if (back) venom.open(source, target);
        if (!own) venom.dose(source, target);
        return veil != null ? Troupe.AMBUSH : back ? Troupe.BACK : Troupe.PLAIN;
    }
    private void cut(Player source, LivingEntity target, Location from, int kind) {
        Crew crew = crew(source);
        if (crew.cuts.size() < 24) crew.cuts.add(new Troupe.Cut(v(Targeting.chest(target)), v(Targeting.chest(target)).sub(v(from).add(new V(0, 1.1, 0))), kind));
    }

    // ---- skills

    /** A place to stand at the back of a target, or beside it when the back is against a wall. */
    private Location rear(Player source, LivingEntity target, Vector look) { return rear(source, target, look, 0, .6, -.6, 1.1, -1.1); }
    /** The first place of these around a target, as angles from its back. */
    private Location rear(Player source, LivingEntity target, Vector look, double... turns) {
        Location heart = Targeting.chest(target);
        for (double turn : turns) for (double extra : new double[]{1, .7}) {
            Vector way = look.clone().rotateAroundY(turn).multiply(-(target.getWidth() / 2 + extra));
            Location at = targeting.landing(source, target.getLocation().add(way));
            if (at != null && Math.abs(at.getY() - target.getLocation().getY()) < 2.2 && targeting.clear(heart, at.clone().add(0, 1.2, 0))) return facing(at, heart);
        }
        return null;
    }
    private Placed.Item<Shade> aimed(Player source, double range) {
        Location eye = source.getEyeLocation();
        Vector look = eye.getDirection();
        Placed.Item<Shade> best = null; double close = Math.cos(Math.toRadians(9));
        for (var item : doubles.of(source)) {
            Vector to = heart(item, source).toVector().subtract(eye.toVector());
            if (to.length() > range + 8 || to.length() < 1) continue;
            double fit = to.normalize().dot(look);
            if (fit > close) { close = fit; best = item; }
        }
        return best;
    }
    private boolean step(Cast cast) {
        Player source = cast.source;
        LivingEntity target = targeting.aim(source, cast.value("range"));
        if (target == null) { var item = aimed(source, cast.value("range")); return item == null ? noTarget(source) : swap(cast, item); }
        Location start = source.getLocation(), goal = rear(source, target, flat(target.getLocation()));
        if (goal == null) return refuse(source, "敵人身邊沒有落腳的地方。");
        Vector way = Targeting.flat(source);
        if (!blink(cast, goal)) return false;
        prey.put(source.getUniqueId(), target);
        var left = leave(cast, start, way);
        slipped(source);
        show(cast, start, new Vector(0, 0, 1), new AssassinVfx.Slip(V.ZERO, v(goal).sub(v(start)), false));
        later(cast, AssassinVfx.Slip.STAB, () -> strike(cast, target, cast.power() * .7, source.getLocation(), true));
        again(cast, cast.ticks("window"), () -> {
            if (!left.gone() && swap(cast, left) && targeting.enemy(source, target) && heart(left, source).distance(Targeting.chest(target)) < COPY_REACH && targeting.clear(heart(left, source), Targeting.chest(target)))
                lunge(cast, left, target, cast.power() * .3);
        });
        return true;
    }

    /** One flying crescent in combat. */
    private static final class Thrown { final AssassinVfx.Blade blade; final Location from; final double k; final Set<LivingEntity> met = new HashSet<>(); Location at; Vector last = new Vector(); Thrown(AssassinVfx.Blade blade, Location from, double k) { this.blade = blade; this.from = from; this.k = k; at = from.clone(); } }
    private boolean cross(Cast cast) {
        Player source = cast.source;
        double range = cast.value("range");
        Location eye = source.getEyeLocation(), start = source.getLocation();
        Vector look = eye.getDirection();
        LivingEntity target = targeting.aim(source, range);
        Location[] goal = {target != null ? Targeting.chest(target) : eye.clone().add(look.clone().multiply(Math.max(1, targeting.reach(eye, look, range) - .4)))};
        List<Thrown> thrown = new ArrayList<>();
        V origin = v(start);
        Location hand = eye.clone().subtract(0, .45, 0);
        thrown.add(new Thrown(new AssassinVfx.Blade(v(hand).sub(origin), v(goal[0]).sub(origin)), hand, cast.power() * CROSS_OWN));
        for (var item : able(source, goal[0], 24)) {
            Location from = heart(item, source);
            if (from.distance(goal[0]) < 1) continue;
            item.data.toss(v(goal[0]));
            thrown.add(new Thrown(new AssassinVfx.Blade(v(from).sub(origin), v(goal[0]).sub(origin)), from, cast.power() * CROSS_COPY));
        }
        if (target != null) prey.put(source.getUniqueId(), target);
        show(cast, start, new Vector(0, 0, 1), new AssassinVfx.Cross(thrown.stream().map(t -> t.blade).toList()));
        int flight = AssassinVfx.Cross.FLIGHT, beyond = AssassinVfx.Cross.BEYOND;
        every(cast, AssassinVfx.Cross.WIND, 1, flight + beyond, i -> {
            if (target != null && !target.isDead() && target.getWorld().equals(start.getWorld())) goal[0] = Targeting.chest(target);
            for (Thrown one : thrown) {
                if (i < flight) one.blade.goal = v(goal[0]).sub(origin);
                if (one.blade.stuck) continue;
                Location next;
                if (i < flight) { next = one.from.clone().add(goal[0].toVector().subtract(one.from.toVector()).multiply((i + 1.0) / flight)); one.last = next.toVector().subtract(one.at.toVector()); }
                else next = one.at.clone().add(one.last.clone().normalize().multiply(Math.min(1.1, one.last.length())));
                Vector step = next.toVector().subtract(one.at.toVector());
                double length = step.length();
                if (length > 1e-3) {
                    double free = targeting.reach(one.at, step, length);
                    for (LivingEntity met : targeting.along(source, one.at, step, free, .45)) reap(cast, one, met, target);
                    if (free < length - .05) { one.blade.stuck = true; next = one.at.clone().add(step.normalize().multiply(free)); }
                }
                one.at = next; one.blade.at = v(next).sub(origin);
                if (i == flight - 1 && target != null && !one.blade.stuck) reap(cast, one, target, target);
            }
            if (i == flight - 1 && knows(source, "assassin_cross_caltrops")) strew(cast, goal[0]);
        });
        leave(cast, start, Targeting.flat(source));
        return true;
    }
    private void reap(Cast cast, Thrown one, LivingEntity met, LivingEntity main) {
        boolean first = one.met.isEmpty();
        if (one.met.add(met)) strike(cast, met, one.k * (met.equals(main) || main == null && first ? 1 : SECONDARY), one.from, one.k > cast.power() * .5);
    }

    private void strew(Cast cast, Location meeting) {
        Player source = cast.source;
        Location floor = targeting.ground(meeting, 1, 6);
        if (floor == null || targeting.protectedAt(floor)) return;
        double radius = passive(source, "assassin_cross_caltrops", "radius", 0);
        int ticks = (int) (passive(source, "assassin_cross_caltrops", "duration", 0) * 20);
        var item = caltrops.add(cast, floor, new Strewn(), 2, Caltrops.FALL + ticks);
        item.data.effect = new Caltrops(item.anchor, v(meeting).sub(v(floor)), radius, ticks);
        show(cast, floor, new Vector(0, 0, 1), item.data.effect);
    }
    private void prick(Placed.Item<Strewn> item) {
        long now = now();
        if (now - item.born < Caltrops.FALL || (now - item.born) % 5 != 0) return;
        Player source = item.owner();
        Strewn strewn = item.data;
        for (LivingEntity target : targeting.around(source, item.at, passive(source, "assassin_cross_caltrops", "radius", 0), 1.2)) {
            UUID id = target.getUniqueId();
            controls.slow(source, target, passive(source, "assassin_cross_caltrops", "slow", 0), 10);
            if (strewn.next.getOrDefault(id, 0L) > now || strewn.pricks.getOrDefault(id, 0) >= passive(source, "assassin_cross_caltrops", "pricks", 0)) continue;
            strewn.next.put(id, now + 20); strewn.pricks.merge(id, 1, Integer::sum);
            if (hit(item.cast, target, item.cast.power() * PRICK)) strewn.effect.pricks.add(v(target.getLocation()).sub(v(item.at)));
        }
    }

    private boolean flurry(Cast cast) {
        Player source = cast.source;
        if (!slashed(source, cast.value("range")).isEmpty()) return slash(cast);
        LivingEntity target = knows(source, "assassin_flurry_more") ? targeting.aim(source, passive(source, "assassin_flurry_more", "reach", 0)) : null;
        if (target == null) return refuse(source, "面前沒有敵人。");
        Vector way = target.getLocation().toVector().subtract(source.getLocation().toVector()).setY(0);
        prey.put(source.getUniqueId(), target);
        return rush(cast, way, way.length() - target.getWidth() / 2 - 1.8, 3, null, () -> slash(cast)) || refuse(source, "前面過不去。");
    }
    private boolean slash(Cast cast) {
        Player source = cast.source;
        double range = cast.value("range");
        boolean more = knows(source, "assassin_flurry_more");
        int[] tally = new int[2];
        Anchor body = follow(cast, source, 0).turn(v(Targeting.flat(source)));
        var effect = new AssassinVfx.Flurry(body, range, more);
        show(cast, effect);
        int[] beats = AssassinVfx.Flurry.BEATS; int end = AssassinVfx.Flurry.FINISH;
        every(cast, 1, 1, effect.duration() - 10, i -> body.turn(v(Targeting.flat(source))));
        later(cast, effect.duration(), body::end);
        for (int beat : beats) later(cast, beat, () -> tally[0] += sweep(cast, slashed(source, range), cast.power() * .5 / beats.length).back ? 1 : 0);
        later(cast, end - Shade.LUNGE, () -> {
            List<LivingEntity> near = slashed(source, range);
            if (near.isEmpty()) return;
            LivingEntity target = near.getFirst();
            for (var item : able(source, Targeting.chest(target), cast.value("reach"))) { lunge(cast, item, target, cast.power() * .075); tally[1]++; }
        });
        later(cast, end, () -> {
            Sweep last = sweep(cast, slashed(source, range), cast.power() * .2);
            for (LivingEntity target : last.hurt) controls.slow(source, target, .35, 40);
            if (!more) return;
            effect.extra = Math.min((int) passive(source, "assassin_flurry_more", "most", 0), tally[0] + (last.back ? 1 : 0));
            // Many doubles have already paid most of what the whole may be worth.
            double k = cast.power() * Math.min(MORE_CUT, Math.max(.01, .11 - .025 * tally[1]));
            every(cast, AssassinVfx.Flurry.MORE, AssassinVfx.Flurry.MORE, effect.extra, i -> sweep(cast, slashed(source, range), k));
        });
        return true;
    }
    /** Who was hurt, and whether the first of them got it in the back. */
    private record Sweep(List<LivingEntity> hurt, boolean back) {}
    private List<LivingEntity> slashed(Player source, double range) {
        List<LivingEntity> met = new ArrayList<>(targeting.cone(source, source.getEyeLocation(), Targeting.flat(source), range, 110));
        LivingEntity before = prey.get(source.getUniqueId());
        // The whole series stays on one throat as long as it is in reach.
        if (before != null && met.remove(before)) met.addFirst(before);
        return met;
    }
    private Sweep sweep(Cast cast, List<LivingEntity> targets, double k) {
        List<LivingEntity> hurt = new ArrayList<>();
        int kind = -1;
        for (int i = targets.size() - 1; i >= 0; i--) {
            kind = strike(cast, targets.get(i), i == 0 ? k : k * SECONDARY, cast.source.getLocation(), i == 0);
            if (kind >= 0) hurt.add(targets.get(i));
        }
        return new Sweep(hurt, kind >= Troupe.BACK);
    }

    private boolean stealth(Cast cast) {
        Player source = cast.source;
        Location at = source.getLocation();
        List<Mob> hunters = hunters(source, 16);
        leave(cast, at, Targeting.flat(source));
        show(cast, new AssassinVfx.Fold());
        UUID id = source.getUniqueId();
        int ticks = cast.ticks("duration");
        hub.stealth().hide(source, ticks, () -> { Veil veil = veils.get(id); if (alive(cast) && veil != null && veil.cast == cast) veils.put(id, new Veil(cast, now() + AFTERGLOW, false)); });
        veils.put(id, new Veil(cast, now() + ticks + AFTERGLOW, false));
        every(cast, 1, 10, ticks / 10, i -> {
            if (!hub.stealth().hidden(source)) return;
            lead(hunters, at);
        });
        return true;
    }
    /** Small monsters that are after this player. */
    private List<Mob> hunters(Player source, double radius) {
        List<Mob> hunters = new ArrayList<>();
        for (Entity entity : source.getNearbyEntities(radius, 8, radius)) if (entity instanceof Mob mob && source.equals(mob.getTarget()) && !controls.boss(mob)) hunters.add(mob);
        return hunters;
    }
    /** Monsters without a prey walk to a place and stare at it. */
    static void lead(List<Mob> hunters, Location at) {
        for (Mob mob : hunters) if (!mob.isDead() && mob.getTarget() == null && mob.getWorld().equals(at.getWorld()) && mob.getLocation().distance(at) < 24) {
            if (mob.getLocation().distance(at) > 1.6) mob.getPathfinder().moveTo(at, 1.1); else mob.getPathfinder().stopPathfinding();
            mob.lookAt(at.clone().add(0, 1.6, 0));
        }
    }

    private boolean smoke(Cast cast) {
        Player source = cast.source;
        Location at = targeting.aimGround(source, cast.value("range"));
        if (at == null) return noGround(source);
        int ticks = cast.ticks("duration");
        var effect = new AssassinVfx.Smoke(v(source.getEyeLocation()).sub(v(at)).add(new V(0, -.3, 0)), cast.value("radius"), ticks);
        show(cast, at, new Vector(0, 0, 1), effect);
        later(cast, AssassinVfx.Smoke.THROW, () -> {
            var item = smokes.add(cast, at, new Haze(cast.value("radius"), effect), 1, ticks);
            if (knows(source, "assassin_smoke_blast")) again(cast, ticks - AssassinVfx.Smoke.FUSE - 1, () -> light(item));
        });
        return true;
    }
    /** The smoke goes off, and everybody in it gets the cuts that were still to come. */
    private void light(Placed.Item<Haze> item) {
        if (item.gone()) return;
        Cast cast = item.cast;
        Player source = cast.source;
        item.data.effect.lit = true;
        later(cast, AssassinVfx.Smoke.FUSE, () -> {
            if (item.gone()) return;
            List<LivingEntity> inside = targeting.around(source, item.at, item.data.radius, 3);
            int beats = cast.ticks("duration") / AssassinVfx.Smoke.BEAT;
            double k = cast.power() * Math.max(0, beats - item.data.cuts) / beats;
            for (int i = 0; i < inside.size(); i++) {
                LivingEntity target = inside.get(i);
                strike(cast, target, i == 0 ? k : k * SECONDARY, target.getLocation().add(flat(target.getLocation()).multiply(-1.8)), false);
                controls.stun(source, target, (int) (passive(source, "assassin_smoke_blast", "stun", 0) * 20));
            }
            smokes.remove(item);
        });
    }
    private void pulse(Placed.Item<Haze> item) {
        long age = now() - item.born;
        Cast cast = item.cast;
        Player source = cast.source;
        if (age % 10 == 1) for (LivingEntity target : targeting.around(source, item.at, item.data.radius, 3)) {
            controls.slow(source, target, .3, 14); controls.weaken(source, target, .2, 14);
            if (target instanceof Mob mob && !controls.boss(mob) && mob.getTarget() instanceof Player) mob.setTarget(null);
        }
        int beat = AssassinVfx.Smoke.BEAT, beats = cast.ticks("duration") / beat;
        if (age % beat != beat - 1) return;
        item.data.cuts++;
        List<LivingEntity> inside = targeting.around(source, item.at, item.data.radius, 3);
        for (int i = 0; i < Math.min(2, inside.size()); i++) {
            LivingEntity target = inside.get((item.data.turn++) % inside.size());
            Vector back = flat(target.getLocation()).rotateAroundY(item.data.turn % 2 == 0 ? .7 : -.7).multiply(-1.8);
            Location from = target.getLocation().add(back);
            item.data.effect.stab(v(target.getLocation()).sub(v(item.at)), v(back));
            later(cast, AssassinVfx.Smoke.STAB, () -> strike(cast, target, cast.power() / beats, from, false));
        }
    }

    private boolean mark(Cast cast) {
        Player source = cast.source;
        LivingEntity target = targeting.aim(source, cast.value("range"));
        if (target == null) return noTarget(source);
        release(source.getUniqueId());
        Seal seal = new Seal();
        seal.cast = cast; seal.target = target; seal.until = now() + cast.ticks("duration");
        Vector axis = source.getLocation().toVector().subtract(target.getLocation().toVector()).setY(0);
        seal.daggers = new AssassinVfx.Daggers(axis.lengthSquared() < .01 ? V.FORWARD : v(axis.normalize()));
        seal.anchor = follow(cast, target, 0);
        seals.put(source.getUniqueId(), seal);
        prey.put(source.getUniqueId(), target);
        show(cast, target.getLocation(), new Vector(0, 0, 1), new AssassinVfx.Seal(seal.anchor, seal.daggers, target.getHeight(), target.getWidth(), cast.ticks("duration")));
        // Its first dagger is driven in by a double that appears at the back.
        Location back = rear(source, target, flat(target.getLocation()));
        if (back == null) return true;
        Vector away = back.toVector().subtract(target.getLocation().toVector()).setY(0).normalize();
        Location further = targeting.landing(source, back.clone().add(away.clone().multiply(1.2)));
        Location stand = further != null && targeting.clear(Targeting.chest(target), further.clone().add(0, 1.2, 0)) ? further : back;
        var item = leave(cast, stand, away.clone().multiply(-1));
        later(cast, 6, () -> { if (!item.gone() && targeting.enemy(source, target)) lunge(cast, item, target, cast.power() * .16); });
        return true;
    }
    /** Drives in the dagger on the side a blow came from. */
    private void press(Player source, LivingEntity target, Location from) {
        Seal seal = seals.get(source.getUniqueId());
        if (seal == null || seal.closing || !seal.target.equals(target)) return;
        V to = v(from).sub(v(target.getLocation()));
        if (Math.hypot(to.x(), to.z()) < .15 || !seal.daggers.drive(to)) return;
        hit(seal.cast, target, seal.cast.power() * .06);
        if (!seal.daggers.full()) return;
        seal.closing = true; seal.daggers.burst = true;
        later(seal.cast, AssassinVfx.Seal.CLOSE, () -> {
            hit(seal.cast, target, seal.cast.power() * .6);
            controls.expose(source, target, .15, 60);
            controls.root(source, target, 20);
            seals.remove(source.getUniqueId(), seal);
            later(seal.cast, 14, seal.anchor::end);
        });
    }
    /** How many daggers of the seal on this target are in, or -1 without a seal. */
    int driven(Player source, LivingEntity target) { Seal seal = seals.get(source.getUniqueId()); return seal == null || !seal.target.equals(target) ? -1 : seal.daggers.count(); }
    private void release(UUID source) { Seal seal = seals.remove(source); if (seal != null) seal.anchor.end(); }

    private boolean rush(Cast cast) {
        Player source = cast.source;
        LivingEntity target = targeting.aim(source, cast.value("range"));
        if (target == null) return noTarget(source);
        Location start = source.getLocation();
        List<Placed.Item<Shade>> runners = new ArrayList<>(able(source, Targeting.chest(target), 24));
        Collections.reverse(runners);
        prey.put(source.getUniqueId(), target);
        int gap = AssassinVfx.Hanging.GAP, lead = AssassinVfx.Hanging.LEAD, last = lead + runners.size() * gap + Shade.THROUGH;
        var lines = new ArrayList<V>();
        Anchor body = follow(cast, target, 0);
        show(cast, target.getLocation(), new Vector(0, 0, 1), new AssassinVfx.Hanging(body, lines, runners.stream().map(item -> item.data.at).toList(), last, target.getHeight()));
        later(cast, last + AssassinVfx.Hanging.TAIL, body::end);
        for (int i = 0; i < runners.size(); i++) {
            var item = runners.get(i);
            later(cast, lead + i * gap, () -> {
                if (item.gone()) return;
                Location from = place(item, source);
                item.data.through(v(target.getLocation()));
                doubles.remove(item);
                later(cast, Shade.THROUGH, () -> { lines.add(v(target.getLocation()).sub(v(from))); pass(cast, target, from, cast.power() * RUSH_COPY, false); });
            });
        }
        later(cast, last, () -> {
            Location from = source.getLocation();
            Vector way = target.getLocation().toVector().subtract(from.toVector()).setY(0);
            boolean near = from.getWorld().equals(target.getWorld()) && way.length() <= cast.value("range") + 6 && targeting.clear(from.clone().add(0, 1.2, 0), Targeting.chest(target));
            if (!near || target.isDead()) return;
            Location goal = rear(source, target, way.lengthSquared() < .01 ? Targeting.flat(source).multiply(-1) : way.clone().normalize().multiply(-1));
            if (goal != null && blink(cast, goal)) { slipped(source); show(cast, from, new Vector(0, 0, 1), new AssassinVfx.Slip(V.ZERO, v(goal).sub(v(from)), false)); leave(cast, start, flat(start)); }
            lines.add(way.lengthSquared() < .01 ? V.FORWARD : v(way));
            pass(cast, target, from, cast.power() * RUSH_OWN, true);
        });
        return true;
    }
    /** One body runs through a target and a little further. */
    private void pass(Cast cast, LivingEntity target, Location from, double k, boolean own) {
        Location chest = from.clone().add(0, 1.1, 0);
        Vector way = Targeting.chest(target).toVector().subtract(chest.toVector());
        if (way.lengthSquared() > .01) for (LivingEntity met : targeting.along(cast.source, chest, way, targeting.reach(chest, way, way.length() + 1.5), .6))
            if (!met.equals(target)) strike(cast, met, k * SECONDARY, from, false);
        strike(cast, target, k, from, own);
    }

    private boolean tenSteps(Cast cast) {
        Player source = cast.source;
        Way way = way(cast, null);
        if (way == null) return false;
        Location start = source.getLocation();
        if (!blink(cast, way.goal)) return false;
        Spree spree = new Spree(cast, enter(cast, cast.ticks("seconds")), follow(cast, source, 0));
        sprees.put(source.getUniqueId(), spree);
        spree.blades.turn(v(Targeting.flat(source)));
        show(cast, way.goal, Targeting.flat(source), new AssassinVfx.InHand(spree.blades));
        spree.mode.each(age -> watch(spree, age)).onEnd(how -> sheathe(spree, how));
        cut(spree, start, way);
        return true;
    }
    /** The same key while cuts are left. Hasty presses are swallowed, and one that finds nobody costs nothing. */
    private void press(Spree spree) {
        offer(spree);
        if (spree.cuts <= 0 || now() - spree.pressed < GAP) return;
        Player source = spree.cast.source;
        spree.pressed = now();
        Way way = way(spree.cast, spree.last);
        if (way == null) return;
        Location start = source.getLocation();
        if (!blink(spree.cast, way.goal)) return;
        // Like every other use of a skill it gives a hidden caster away, and the cut becomes the ambush.
        hub.stealth().reveal(source);
        cut(spree, start, way);
    }
    private void offer(Spree spree) { again(spree.cast, spree.mode.left(), () -> press(spree)); }
    /** Whoever hammers the key hears no complaint about the cooldown right after the last cut. */
    private void hush(Cast cast, long until) { if (until > now()) again(cast, (int) (until - now()), () -> hush(cast, until)); }

    /** Who is next and where to stand: the crosshair decides, then what is near it, then the nearest that was not cut last. Tells the player when there is nobody. */
    private Way way(Cast cast, LivingEntity last) {
        Player source = cast.source;
        double range = cast.value("range");
        List<LivingEntity> wanted = new ArrayList<>();
        LivingEntity aimed = targeting.aim(source, range);
        if (aimed != null) wanted.add(aimed);
        else {
            Location eye = source.getEyeLocation();
            Vector look = eye.getDirection();
            Map<LivingEntity, Double> fits = new HashMap<>();
            List<LivingEntity> near = targeting.around(source, source.getLocation(), range, range);
            for (LivingEntity one : near) {
                Vector to = Targeting.chest(one).toVector().subtract(eye.toVector());
                double fit = to.lengthSquared() < .01 ? 1 : to.normalize().dot(look);
                if (fit > .88) { fits.put(one, fit); wanted.add(one); }
            }
            wanted.sort(Comparator.comparingDouble(one -> -fits.get(one)));
            if (wanted.isEmpty()) { wanted.addAll(near); if (wanted.remove(last)) wanted.add(last); }
        }
        for (LivingEntity target : wanted.subList(0, Math.min(6, wanted.size()))) {
            Location goal = beside(source, target);
            if (goal != null) return new Way(target, goal);
        }
        if (wanted.isEmpty()) noTarget(source); else refuse(source, "敵人身邊沒有落腳的地方。");
        return null;
    }
    /** At its back, else beside it, else in front. Whoever stands there already changes over to the other shoulder. */
    private Location beside(Player source, LivingEntity target) {
        Vector look = flat(target.getLocation());
        Location goal = rear(source, target, look, 0, .6, -.6, 1.1, -1.1, Math.PI / 2, -Math.PI / 2, 2.3, -2.3, Math.PI);
        if (goal == null || goal.distance(source.getLocation()) > 1.4) return goal;
        Vector from = source.getLocation().toVector().subtract(target.getLocation().toVector());
        double hand = look.getX() * from.getZ() - look.getZ() * from.getX() > 0 ? -1 : 1;
        Location other = rear(source, target, look, hand * .95, -hand * .95);
        return other == null ? goal : other;
    }
    private static double health(LivingEntity target) { return Math.clamp(MobManager.getVirtualCurrentHP(target) / Math.max(1, MobManager.getVirtualMaxHP(target)), 0, 1); }
    /** What a cut is worth against somebody with this share of health. It rises late, so the order of the enemies matters. */
    static double worth(double health) { return FIRST_CUT * (1 + (1 - health) * (1 - health)); }

    private void cut(Spree spree, Location start, Way way) {
        Cast cast = spree.cast;
        Player source = cast.source;
        LivingEntity target = way.target;
        boolean first = spree.last == null, rear = behind(target, way.goal);
        spree.cuts--; spree.last = target; spree.pressed = now();
        spree.blades.phase = spree.cuts; spree.blades.value = 1;
        blurred.put(source.getUniqueId(), now() + 20);
        prey.put(source.getUniqueId(), target);
        leave(cast, start, flat(start));
        slipped(source);
        double health = health(target);
        Location feet = target.getLocation();
        var stroke = new AssassinVfx.Stroke(v(start).sub(v(feet)), v(way.goal).sub(v(feet)), target.getHeight(), target.getWidth(), 1 - health, first);
        V eyes = v(way.goal).add(new V(0, 1.62, 0));
        spree.strokes.forEach((before, at) -> { if (before.blinds(eyes.sub(at))) before.shut = true; });
        spree.strokes.put(stroke, v(feet));
        show(cast, feet, new Vector(0, 0, 1), stroke);
        int wait = AssassinVfx.Stroke.HIT;
        if (spree.mode.left() <= wait) spree.mode.extend(wait + 1 - spree.mode.left());
        offer(spree);
        later(cast, wait, () -> {
            if (!targeting.enemy(source, target)) {
                // Somebody else was faster: the blade is still clean.
                if (!spree.mode.over()) { spree.cuts++; spree.blades.phase = spree.cuts; }
                return;
            }
            int kind = blow(cast, target, cast.power() * worth(health), way.goal, true, rear);
            if (kind == Troupe.AMBUSH) cut(source, target, way.goal, kind);
            if (target.isDead()) { stroke.fatal = true; reward(spree); }
            if (spree.cuts <= 0) spree.mode.stop();
        });
    }
    private void reward(Spree spree) {
        if (spree.mode.over() || spree.given >= spree.cast.count("most")) return;
        spree.given++; spree.cuts++; spree.blades.phase = spree.cuts;
        spree.mode.extend(Math.clamp(spree.cast.ticks("seconds") - spree.mode.left(), 0, spree.cast.ticks("back")));
        offer(spree);
    }
    private void watch(Spree spree, int age) {
        Player source = spree.cast.source;
        spree.blades.turn(v(Targeting.flat(source)));
        // The blades take no part in the leap, or they would fly through their owner's eyes.
        if (now() - spree.pressed > 3) spree.blades.value = 0;
        if (age % 5 == 1) {
            LivingEntity weak = targeting.around(source, source.getLocation(), spree.cast.value("range"), 10).stream().filter(one -> health(one) < WEAK).min(Comparator.comparingDouble(AssassinSeries::health)).orElse(null);
            if (weak != spree.weak) {
                if (spree.omen != null) spree.omen.end();
                spree.weak = weak; spree.omen = weak == null ? null : follow(spree.cast, weak, weak.getHeight());
                if (weak != null) show(spree.cast, weak.getLocation(), new Vector(0, 0, 1), new AssassinVfx.Omen(spree.omen), VisualStage.STATUS);
            }
        }
    }
    private void sheathe(Spree spree, Mode.End how) {
        Player source = spree.cast.source;
        sprees.remove(source.getUniqueId(), spree);
        spree.blades.end();
        if (spree.omen != null) spree.omen.end();
        if (how == Mode.End.BROKEN) return;
        show(spree.cast, new AssassinVfx.Sheathe());
        hush(spree.cast, now() + 10);
    }

    private boolean poison(Cast cast) {
        Player source = cast.source;
        Anchor blades = follow(cast, source, 0).turn(v(Targeting.flat(source)));
        int ticks = cast.ticks("duration");
        venom.coat(cast, blades);
        show(cast, new VenomVfx.Coat(blades, ticks));
        every(cast, 1, 1, ticks, i -> blades.turn(v(Targeting.flat(source))));
        return true;
    }

    /** Where the straw man of a player stands: at the back, on the ground if there is any. */
    private Location backOf(Player source) {
        Location at = source.getLocation(), behind = at.clone().subtract(Targeting.flat(source).multiply(Straw.BEHIND)), floor = targeting.ground(behind);
        return floor != null && Math.abs(floor.getY() - at.getY()) < 1.2 ? floor : behind;
    }
    private boolean decoy(Cast cast) {
        Player source = cast.source;
        UUID id = source.getUniqueId();
        drop(id);
        int wait = cast.ticks("wait"), stays = cast.ticks("stays");
        Location behind = backOf(source);
        Anchor anchor = new Anchor(v(behind)).turn(v(Targeting.flat(source)));
        Straw straw = new Straw(cast, anchor, now() + wait);
        straws.put(id, straw);
        show(cast, behind, Targeting.flat(source), new StrawVfx(anchor, wait + stays + StrawVfx.FALLEN));
        every(cast, 1, 1, wait, i -> { if (straws.get(id) == straw && !straw.struck) anchor.move(v(backOf(source))).turn(v(Targeting.flat(source))); });
        later(cast, wait + 1, () -> {
            if (straws.get(id) != straw || straw.struck) return;
            straws.remove(id);
            Location back = backOf(source), at = targeting.clear(source.getLocation().add(0, 1, 0), back.clone().add(0, 1, 0)) ? targeting.ground(back) : null;
            Location stand = at == null ? source.getLocation() : at;
            straw.plant(stand, hunters(source, 16));
            dummies.of(source).forEach(this::fell);
            dummies.add(cast, stand, straw, 1, stays);
            hasten(source, "assassin_decoy", cast.value("back"));
        });
        return true;
    }
    /** Where the straw man of a player holds their hunters, or null. */
    Location straw(Player source) { return dummies.of(source).stream().map(item -> item.at.clone()).findFirst().orElse(null); }
    private void fell(Placed.Item<Straw> item) { item.data.end(); dummies.remove(item); }
    private void drop(UUID source) { Straw straw = straws.remove(source); if (straw != null) straw.anchor.end(); }
    /** The blow has gone into the straw. Its owner is already behind whoever dealt it, if there is a way to be. */
    private void trade(Straw straw, LivingEntity attacker) {
        Cast cast = straw.cast;
        Player source = cast.source;
        if (!straws.remove(source.getUniqueId(), straw)) return;
        Location mine = source.getLocation();
        Vector look = Targeting.flat(source);
        boolean near = targeting.enemy(source, attacker) && attacker.getLocation().distance(mine) <= cast.value("range")
                && (targeting.clear(source.getEyeLocation(), Targeting.chest(attacker)) || targeting.clear(source.getEyeLocation(), attacker.getEyeLocation()));
        Location goal = near ? rear(source, attacker, flat(attacker.getLocation())) : null;
        if (goal != null && blink(cast, goal)) {
            prey.put(source.getUniqueId(), attacker);
            veils.put(source.getUniqueId(), new Veil(cast, now() + cast.ticks("window"), true));
            slipped(source);
            straw.anchor.move(v(mine));
            show(cast, mine, new Vector(0, 0, 1), new AssassinVfx.Slip(V.ZERO, v(goal).sub(v(mine)), false).filled());
            later(cast, StrawVfx.FALLEN / 2, () -> leave(cast, mine, look));
        }
        straw.anchor.phase = StrawVfx.CLEFT;
        later(cast, StrawVfx.FALLEN, straw.anchor::end);
    }

    private boolean pack(Cast cast) {
        Player source = cast.source;
        List<LivingEntity> enemies = Pack.seen(source, targeting, cast.value("range"));
        if (enemies.isEmpty()) return noTarget(source);
        int ticks = cast.ticks("duration"), stabs = ticks / PACE;
        if (doubles.of(source).isEmpty()) leave(cast, source.getLocation(), Targeting.flat(source));
        crew(source);
        List<Placed.Item<Shade>> sent = doubles.of(source);
        sent.forEach(item -> item.renew(now(), ticks + life(source) / 2));
        Pack pack = new Pack(source, targeting, cast.value("range"), PACE, ticks, (item, target, hunters) -> {
            Location from = place(item, source);
            item.data.stab(v(target.getLocation()));
            later(cast, Shade.STAB, () -> strike(cast, target, cast.power() * (PACK_FIRST / hunters + PACK_EACH) / stabs, from, false));
        });
        pack.send(sent, enemies);
        V here = v(source.getLocation());
        show(cast, source.getLocation(), new Vector(0, 0, 1), new Pack.Loose(pack.ways().stream().map(way -> new V[]{way[0].sub(here), way[1].sub(here)}).toList()));
        every(cast, Shade.STAB, 1, ticks, pack::tick);
        later(cast, Shade.STAB + ticks, pack::end);
        return true;
    }

    // ---- what the poison needs of this clock

    boolean lives(Cast cast) { return alive(cast); }
    void after(Cast cast, int ticks, Runnable action) { later(cast, ticks, action); }
    void play(Cast cast, Location at, Vector way, VfxRuntime.Effect effect) { show(cast, at, way, effect); }
    void eat(Cast cast, LivingEntity target, double k) { hit(cast, target, k, com.customrpg.balance.DamagePool.DOT); }
    int doses(Player source, LivingEntity target) { return venom.doses(source, target); }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (!invested(source)) return;
        Cast cast = proc(source, null);
        Location from = source.getLocation();
        UUID id = source.getUniqueId();
        prey.put(id, target);
        if (veils.containsKey(id) || behind(target, from) || veiled(source, target)) strike(cast, target, .06, from, true);
        else press(source, target, from);
        venom.dose(source, target);
        if (nextCopy.getOrDefault(id, 0L) > now()) return;
        // The double at the enemy's back goes first; it is the one the enemy cannot see.
        able(source, Targeting.chest(target), COPY_REACH).stream().min(Comparator.comparingInt(item -> behind(target, place(item, source)) ? 0 : 1)).ifPresent(item -> {
            nextCopy.put(id, now() + COPY_GATE);
            lunge(cast, item, target, .06);
        });
    }
    @Override public void killed(Player source, LivingEntity victim) {
        UUID id = source.getUniqueId();
        if (!invested(source) || nextKill.getOrDefault(id, 0L) > now()) return;
        nextKill.put(id, now() + 20);
        Location floor = targeting.ground(victim.getLocation());
        if (floor != null && victim.getWorld().equals(source.getWorld()) && floor.distance(source.getLocation()) < LEASH) {
            Cast cast = proc(source, null);
            Vector way = Targeting.flat(source);
            if (!sprees.containsKey(id)) leave(cast, floor, way);
            // During the ten steps it waits for the body to fall, and never takes the place of one its owner left behind.
            else later(cast, AssassinVfx.Stroke.FALLEN, () -> { if (standing(source) < limit(source)) leave(cast, floor, way); });
        }
        for (String skill : skills()) {
            var talent = plugin.getTalentManager().findTalent(skill);
            if (talent != null && talent.type() == com.customrpg.talents.TalentType.ACTIVE && knows(source, skill)) hasten(source, skill, 1);
        }
    }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) { veils.computeIfPresent(victim.getUniqueId(), (id, veil) -> veil.firm ? veil : null); }
    /** Whoever takes the straw man for its owner looks for nobody else. */
    @Override public boolean overlooked(LivingEntity monster, Player prey) { return dummies.of(prey).stream().anyMatch(item -> item.data.fools(monster)); }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        UUID id = victim.getUniqueId();
        Straw straw = straws.get(id);
        if (straw != null && attacker != null && !attacker.equals(victim) && !event.isCancelled() && event.getDamage() > 0 && !lingering(event, attacker) && straw.ready(now())) {
            avert(event);
            if (!straw.struck) { straw.struck = true; later(straw.cast, 1, () -> trade(straw, attacker)); }
            return;
        }
        if (blurred.getOrDefault(id, 0L) > now()) TalentMitigation.reduce(event, guard(victim));
        if (attacker == null || nimble.getOrDefault(id, 0L) <= now() || !knows(victim, "assassin_feint") || lingering(event, attacker)) return;
        nimble.remove(id);
        Cast cast = proc(victim, "assassin_feint");
        TalentMitigation.reduce(event, cast.value("guard"));
        show(cast, new AssassinVfx.Blur());
    }
    private double guard(Player player) { var talent = plugin.getTalentManager().findTalent("assassin_tensteps"); return talent == null ? 0 : talent.value("guard", 1); }
    @Override public String gauge(Player player) {
        Spree spree = sprees.get(player.getUniqueId());
        if (spree != null) return spree.mode.bar("§c十步 §f" + spree.cuts + " 刀§7") + " 秒";
        int count = standing(player);
        List<String> all = new ArrayList<>();
        if (count > 0) all.add("§7分身 " + count + "/" + limit(player));
        if (venom.left(player) > 0) all.add("§a毒 " + (venom.left(player) + 19) / 20 + " 秒");
        if (straws.containsKey(player.getUniqueId())) all.add("§e草人");
        return all.isEmpty() ? null : String.join(" ", all);
    }
    @Override protected void onTick(long now) {
        venom.tick(now);
        for (var entry : List.copyOf(seals.entrySet())) {
            Seal seal = entry.getValue();
            if (seal.until <= now && !seal.closing || seal.anchor.ended() || !alive(seal.cast)) release(entry.getKey());
        }
        for (Crew crew : List.copyOf(crews.values())) {
            Set<Shade> kept = Collections.newSetFromMap(new IdentityHashMap<>());
            for (var item : doubles.of(crew.owner)) kept.add(item.data);
            crew.anchor.phase = venom.left(crew.owner) > 0 ? Troupe.COATED : 0;
            for (Shade shade : crew.shades) if (!kept.contains(shade)) shade.gone = true;
            if (crew.anchor.ended() || crew.shades.size() > 10) crew.shades.removeIf(shade -> shade.gone);
            if (crew.anchor.ended()) { if (kept.isEmpty()) crews.remove(crew.owner.getUniqueId()); else crew(crew.owner); continue; }
            if (!crew.shades.isEmpty() || !crew.cuts.isEmpty()) crew.busy = now;
            else if (now - crew.busy > 30) { crew.anchor.end(); crews.remove(crew.owner.getUniqueId()); }
        }
        if (now % 200 == 0) {
            for (Map<UUID, Long> times : List.of(blurred, nimble, nextCopy, nextHeal, nextKill)) times.values().removeIf(at -> at <= now);
            veils.values().removeIf(veil -> veil.until <= now); prey.values().removeIf(target -> target.isDead() || !target.isValid());
        }
    }
    @Override protected void onCancel(Player player) {
        UUID id = player.getUniqueId();
        release(id); drop(id); venom.cancel(id); veils.remove(id); prey.remove(id); blurred.remove(id); nimble.remove(id); nextCopy.remove(id);
        Crew crew = crews.remove(id);
        if (crew != null && crew.anchor != null) crew.anchor.end();
    }
    @Override protected void onForget(LivingEntity target) {
        prey.values().removeIf(target::equals); venom.forget(target);
        for (var entry : List.copyOf(seals.entrySet())) if (entry.getValue().target.equals(target)) release(entry.getKey());
    }
    @Override protected void onClear() {
        venom.clear(); List.copyOf(straws.keySet()).forEach(this::drop);
        seals.values().forEach(seal -> seal.anchor.end()); crews.values().forEach(crew -> crew.anchor.end());
        for (Map<UUID, ?> map : List.of(seals, crews, veils, prey, blurred, nimble, nextCopy, nextHeal, nextKill)) map.clear();
    }

    @Override public Preview preview(String skill, long seed) { return AssassinDemo.of(skill); }
}
