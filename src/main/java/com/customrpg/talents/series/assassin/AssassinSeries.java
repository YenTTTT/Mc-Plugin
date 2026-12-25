package com.customrpg.talents.series.assassin;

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
    static final double CROSS_OWN = .7, CROSS_COPY = .1, RUSH_OWN = .44, RUSH_COPY = .14;

    static final class Haze { final double radius; final AssassinVfx.Smoke effect; int turn; Haze(double radius, AssassinVfx.Smoke effect) { this.radius = radius; this.effect = effect; } }
    private static final class Seal { Cast cast; LivingEntity target; AssassinVfx.Daggers daggers; Anchor anchor; long until; boolean closing; }
    /** The next own blow before this time is an ambush. */
    private record Veil(Cast cast, long until) {}
    private static final class Crew { final Player owner; final List<Shade> shades = new ArrayList<>(); final List<Troupe.Cut> cuts = new ArrayList<>(); Anchor anchor; long shown, busy; Crew(Player owner) { this.owner = owner; } }

    private final Placed<Shade> doubles = this.<Shade>placed().onTick(this::watch);
    private final Placed<Haze> smokes = this.<Haze>placed().onTick(this::pulse);
    private final Map<UUID, Crew> crews = new HashMap<>();
    private final Map<UUID, Seal> seals = new HashMap<>();
    private final Map<UUID, Veil> veils = new HashMap<>();
    private final Map<UUID, LivingEntity> prey = new HashMap<>();
    /** Ticks until which something holds, per player: untouchable, half a step ahead, and the pauses of small gifts. */
    private final Map<UUID, Long> away = new HashMap<>(), nimble = new HashMap<>(), nextCopy = new HashMap<>(), nextHeal = new HashMap<>(), nextKill = new HashMap<>();

    public AssassinSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.ASSASSIN);
        active("assassin_step", this::step).value("range", 6, 24).value("window", 1, 8);
        active("assassin_cross", this::cross).value("range", 6, 28);
        active("assassin_flurry", this::flurry).value("range", 2, 6).value("reach", 3, 14);
        active("assassin_stealth", this::stealth).value("duration", 1, 8);
        active("assassin_smoke", this::smoke).value("range", 6, 24).value("radius", 2, 6).value("duration", 2, 12);
        active("assassin_mark", this::mark).value("range", 6, 24).value("duration", 4, 20);
        active("assassin_rush", this::rush).value("range", 6, 24);
        ultimate("assassin_massacre", this::massacre).value("range", 8, 24).value("radius", 3, 10);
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
        if (target != null && shade.act == Shade.Act.STAND) {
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
    /** Every blow of this branch. Own ones spend an ambush; all of them can be backstabs and drive in a dagger of the seal. */
    private boolean strike(Cast cast, LivingEntity target, double k, Location from, boolean own) {
        Player source = cast.source;
        Veil veil = own ? veils.remove(source.getUniqueId()) : null;
        if (veil != null && veil.until < now()) veil = null;
        boolean back = veil != null || behind(target, from) || veiled(source, target);
        double factor = back ? BACKSTAB + passive(source, "assassin_edge", "bonus", 0) : 1;
        boolean landed = hit(cast, target, k * factor);
        if (veil != null) landed |= hit(veil.cast, target, veil.cast.power() * factor);
        if (!landed) return false;
        if (own) prey.put(source.getUniqueId(), target);
        if (back) {
            controls.expose(source, target, EXPOSED, 60);
            if (own && knows(source, "assassin_edge") && nextHeal.getOrDefault(source.getUniqueId(), 0L) <= now()) {
                nextHeal.put(source.getUniqueId(), now() + 40);
                heal(cast, source, passive(source, "assassin_edge", "heal", 0));
            }
        }
        cut(source, target, from, veil != null ? Troupe.AMBUSH : back ? Troupe.BACK : Troupe.PLAIN);
        press(source, target, from);
        return true;
    }
    private void cut(Player source, LivingEntity target, Location from, int kind) {
        Crew crew = crew(source);
        if (crew.cuts.size() < 24) crew.cuts.add(new Troupe.Cut(v(Targeting.chest(target)), v(Targeting.chest(target)).sub(v(from).add(new V(0, 1.1, 0))), kind));
    }

    // ---- skills

    private boolean busy(Player source) { return gone(source) && !refuse(source, "你還在影子裡。"); }
    boolean gone(Player source) { return away.getOrDefault(source.getUniqueId(), 0L) > now() && hub.stealth().hidden(source); }

    /** A place to stand at the back of a target, or beside it when the back is against a wall. */
    private Location rear(Player source, LivingEntity target, Vector look) {
        Location heart = Targeting.chest(target);
        for (double turn : new double[]{0, .6, -.6, 1.1, -1.1}) for (double extra : new double[]{1, .7}) {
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
        if (busy(source)) return false;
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
        if (busy(source)) return false;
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
        });
        leave(cast, start, Targeting.flat(source));
        return true;
    }
    private void reap(Cast cast, Thrown one, LivingEntity met, LivingEntity main) {
        boolean first = one.met.isEmpty();
        if (one.met.add(met)) strike(cast, met, one.k * (met.equals(main) || main == null && first ? 1 : SECONDARY), one.from, one.k > cast.power() * .5);
    }

    private boolean flurry(Cast cast) {
        Player source = cast.source;
        if (busy(source)) return false;
        double range = cast.value("range");
        if (slashed(source, range).isEmpty()) return refuse(source, "面前沒有敵人。");
        Anchor body = follow(cast, source, 0).turn(v(Targeting.flat(source)));
        show(cast, new AssassinVfx.Flurry(body, range));
        int[] beats = AssassinVfx.Flurry.BEATS; int end = AssassinVfx.Flurry.FINISH;
        every(cast, 1, 1, end + 4, i -> body.turn(v(Targeting.flat(source))));
        later(cast, AssassinVfx.Flurry.LENGTH, body::end);
        for (int beat : beats) later(cast, beat, () -> sweep(cast, slashed(source, range), cast.power() * .5 / beats.length));
        later(cast, end - Shade.LUNGE, () -> {
            List<LivingEntity> near = slashed(source, range);
            if (near.isEmpty()) return;
            LivingEntity target = near.getFirst();
            for (var item : able(source, Targeting.chest(target), cast.value("reach"))) lunge(cast, item, target, cast.power() * .075);
        });
        later(cast, end, () -> {
            for (LivingEntity target : sweep(cast, slashed(source, range), cast.power() * .2)) controls.slow(source, target, .35, 40);
        });
        return true;
    }
    private List<LivingEntity> slashed(Player source, double range) {
        List<LivingEntity> met = new ArrayList<>(targeting.cone(source, source.getEyeLocation(), Targeting.flat(source), range, 110));
        LivingEntity before = prey.get(source.getUniqueId());
        // The whole series stays on one throat as long as it is in reach.
        if (before != null && met.remove(before)) met.addFirst(before);
        return met;
    }
    private List<LivingEntity> sweep(Cast cast, List<LivingEntity> targets, double k) {
        List<LivingEntity> hurt = new ArrayList<>();
        for (int i = targets.size() - 1; i >= 0; i--) if (strike(cast, targets.get(i), i == 0 ? k : k * SECONDARY, cast.source.getLocation(), i == 0)) hurt.add(targets.get(i));
        return hurt;
    }

    private boolean stealth(Cast cast) {
        Player source = cast.source;
        if (busy(source)) return false;
        Location at = source.getLocation();
        List<Mob> hunters = new ArrayList<>();
        for (Entity entity : source.getNearbyEntities(16, 8, 16)) if (entity instanceof Mob mob && source.equals(mob.getTarget()) && !controls.boss(mob)) hunters.add(mob);
        leave(cast, at, Targeting.flat(source));
        show(cast, new AssassinVfx.Fold());
        UUID id = source.getUniqueId();
        int ticks = cast.ticks("duration");
        hub.stealth().hide(source, ticks, () -> { if (alive(cast) && veils.containsKey(id)) veils.put(id, new Veil(cast, now() + AFTERGLOW)); });
        veils.put(id, new Veil(cast, now() + ticks + AFTERGLOW));
        every(cast, 1, 10, ticks / 10, i -> {
            if (!hub.stealth().hidden(source)) return;
            for (Mob mob : hunters) if (!mob.isDead() && mob.getTarget() == null && mob.getWorld().equals(at.getWorld()) && mob.getLocation().distance(at) < 24) {
                if (mob.getLocation().distance(at) > 1.6) mob.getPathfinder().moveTo(at, 1.1); else mob.getPathfinder().stopPathfinding();
                mob.lookAt(at.clone().add(0, 1.6, 0));
            }
        });
        return true;
    }

    private boolean smoke(Cast cast) {
        Player source = cast.source;
        if (busy(source)) return false;
        Location at = targeting.aimGround(source, cast.value("range"));
        if (at == null) return noGround(source);
        int ticks = cast.ticks("duration");
        var effect = new AssassinVfx.Smoke(v(source.getEyeLocation()).sub(v(at)).add(new V(0, -.3, 0)), cast.value("radius"), ticks);
        show(cast, at, new Vector(0, 0, 1), effect);
        later(cast, AssassinVfx.Smoke.THROW, () -> smokes.add(cast, at, new Haze(cast.value("radius"), effect), 1, ticks));
        return true;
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
        if (busy(source)) return false;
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
        if (busy(source)) return false;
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

    private boolean massacre(Cast cast) {
        Player source = cast.source;
        if (busy(source)) return false;
        LivingEntity aimed = targeting.aim(source, cast.value("range"));
        if (aimed == null) return noTarget(source);
        double radius = cast.value("radius");
        LivingEntity[] main = {aimed};
        Location middle = aimed.getLocation();
        Anchor stage = new Anchor(v(middle));
        int last = AssassinVfx.Massacre.LAST;
        away.put(source.getUniqueId(), now() + last + 1);
        hub.stealth().hide(source, last + 1, () -> away.remove(source.getUniqueId()));
        show(cast, new AssassinVfx.Fold());
        show(cast, middle, new Vector(0, 0, 1), new AssassinVfx.Massacre(stage, radius));
        // The stage follows the main target, or moves on to the next one when it falls.
        every(cast, 1, 1, last, i -> {
            if (main[0].isDead() || !main[0].isValid()) targeting.around(source, middle, radius + 2, 5).stream().findFirst().ifPresent(next -> main[0] = next);
            if (!main[0].isDead() && main[0].getWorld().equals(middle.getWorld()) && main[0].getLocation().distance(middle) < 14) stage.move(v(main[0].getLocation()));
        });
        int[] beats = AssassinVfx.Massacre.BEATS;
        for (int i = 0; i < beats.length; i++) {
            int beat = i;
            later(cast, beats[i], () -> {
                V way = AssassinVfx.Massacre.way(beat);
                strikes(cast, main[0], radius, cast.power() * .55 / beats.length, new Vector(way.x(), 0, way.z()));
            });
        }
        later(cast, last, () -> {
            LivingEntity target = main[0];
            Location goal = target.isDead() || source.getLocation().distance(target.getLocation()) > 40 ? null : rear(source, target, flat(target.getLocation()));
            boolean arrived = goal != null && blink(cast, goal);
            hub.stealth().reveal(source);
            if (target.isDead()) return;
            V back = arrived ? v(goal).sub(v(target.getLocation())) : v(flat(target.getLocation())).mul(-1);
            strikes(cast, target, radius, cast.power() * .45, v(back));
            controls.stun(source, target, 20);
        });
        return true;
    }
    private static Vector v(V at) { return new Vector(at.x(), at.y(), at.z()); }
    /** The same blow for everyone around, each from the same side of its own body. */
    private void strikes(Cast cast, LivingEntity main, double radius, double k, Vector side) {
        List<LivingEntity> near = new ArrayList<>(targeting.around(cast.source, main.getLocation(), radius, 4));
        if (near.remove(main) || targeting.enemy(cast.source, main)) strike(cast, main, k, main.getLocation().add(side), false);
        for (LivingEntity other : near) strike(cast, other, k * SECONDARY, other.getLocation().add(side), false);
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (!invested(source)) return;
        Cast cast = proc(source, null);
        Location from = source.getLocation();
        UUID id = source.getUniqueId();
        prey.put(id, target);
        if (veils.containsKey(id) || behind(target, from) || veiled(source, target)) strike(cast, target, .06, from, true);
        else press(source, target, from);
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
        if (floor != null && victim.getWorld().equals(source.getWorld()) && floor.distance(source.getLocation()) < LEASH) leave(proc(source, null), floor, Targeting.flat(source));
        for (String skill : skills()) {
            var talent = plugin.getTalentManager().findTalent(skill);
            if (talent != null && talent.type() == com.customrpg.talents.TalentType.ACTIVE && knows(source, skill)) hasten(source, skill, 1);
        }
    }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) { veils.remove(victim.getUniqueId()); }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        UUID id = victim.getUniqueId();
        if (gone(victim)) { TalentMitigation.reduce(event, .95); event.setDamage(0); event.setCancelled(true); return; }
        if (attacker == null || nimble.getOrDefault(id, 0L) <= now() || !knows(victim, "assassin_feint")) return;
        nimble.remove(id);
        Cast cast = proc(victim, "assassin_feint");
        TalentMitigation.reduce(event, cast.value("guard"));
        show(cast, new AssassinVfx.Blur());
    }
    @Override public String gauge(Player player) {
        int count = standing(player);
        return count == 0 ? null : "§7分身 " + count + "/" + limit(player);
    }
    @Override protected void onTick(long now) {
        for (var entry : List.copyOf(seals.entrySet())) {
            Seal seal = entry.getValue();
            if (seal.until <= now && !seal.closing || seal.anchor.ended() || !alive(seal.cast)) release(entry.getKey());
        }
        for (Crew crew : List.copyOf(crews.values())) {
            Set<Shade> kept = Collections.newSetFromMap(new IdentityHashMap<>());
            for (var item : doubles.of(crew.owner)) kept.add(item.data);
            for (Shade shade : crew.shades) if (!kept.contains(shade)) shade.gone = true;
            if (crew.anchor.ended() || crew.shades.size() > 10) crew.shades.removeIf(shade -> shade.gone);
            if (crew.anchor.ended()) { if (kept.isEmpty()) crews.remove(crew.owner.getUniqueId()); else crew(crew.owner); continue; }
            if (!crew.shades.isEmpty() || !crew.cuts.isEmpty()) crew.busy = now;
            else if (now - crew.busy > 30) { crew.anchor.end(); crews.remove(crew.owner.getUniqueId()); }
        }
        if (now % 200 == 0) {
            for (Map<UUID, Long> times : List.of(away, nimble, nextCopy, nextHeal, nextKill)) times.values().removeIf(at -> at <= now);
            veils.values().removeIf(veil -> veil.until <= now); prey.values().removeIf(target -> target.isDead() || !target.isValid());
        }
    }
    @Override protected void onCancel(Player player) {
        UUID id = player.getUniqueId();
        release(id); veils.remove(id); prey.remove(id); away.remove(id); nimble.remove(id); nextCopy.remove(id);
        Crew crew = crews.remove(id);
        if (crew != null && crew.anchor != null) crew.anchor.end();
    }
    @Override protected void onForget(LivingEntity target) {
        prey.values().removeIf(target::equals);
        for (var entry : List.copyOf(seals.entrySet())) if (entry.getValue().target.equals(target)) release(entry.getKey());
    }
    @Override protected void onClear() {
        seals.values().forEach(seal -> seal.anchor.end()); crews.values().forEach(crew -> crew.anchor.end());
        for (Map<UUID, ?> map : List.of(seals, crews, veils, prey, away, nimble, nextCopy, nextHeal, nextKill)) map.clear();
    }

    @Override public Preview preview(String skill, long seed) { return AssassinDemo.of(skill); }
}
