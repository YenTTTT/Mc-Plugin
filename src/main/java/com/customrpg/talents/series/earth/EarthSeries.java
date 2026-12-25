package com.customrpg.talents.series.earth;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.Frame;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Earth is loaded by its enemies. Damage taken, and damage its walls, stones and shields take for others, becomes
 * pressure; pressure makes the next skill bigger. Skills also leave stones standing, and other skills break them.
 */
public final class EarthSeries extends SeriesRuntime {
    /** What one skill can spend, and how many standing stones it can break. */
    private static final double SURGE = 30;
    private static final int BREAKS = 2, STONES = 4, STONE_TICKS = 200;
    /** Losing one percent of health is worth this much pressure; a single blow never fills more than a third. */
    private static final double PER_PERCENT = 2, MOST_PER_BLOW = 35;
    private static final double COVER = .15, OATH_REACH = 16, STONE_REACH = 8, REPRISAL_REACH = 14, THROW = 9;
    private static final int STILL = 20;

    private record Wall(Frame frame, double half) {}
    /** A shield this branch gave away. What it loses before its time is up was damage. */
    private static final class Ward {
        final Cast cast; final Player target; final long until; final EarthVfx.Shell shell; double left;
        Ward(Cast cast, Player target, long until, EarthVfx.Shell shell, double left) { this.cast = cast; this.target = target; this.until = until; this.shell = shell; this.left = left; }
    }
    /** Either a friend, with one anchor at each end, or the caster's own stone. */
    private record Oath(Cast cast, Player friend, Placed.Item<EarthVfx.Stone> stone, Anchor mine, long until) {
        void end() { if (mine != null) mine.end(); }
    }
    /** What the branch remembers about somebody who uses it. */
    private static final class Keeper {
        final Player player; final EarthVfx.Body body = new EarthVfx.Body(); final List<Ward> wards = new ArrayList<>();
        Cast cast; Anchor anchor; long shown, seen, nextBasic; Location stood; int still;
        Keeper(Player player) { this.player = player; }
    }

    private final Gauge pressure = store(100, 200, 6);
    private final Placed<EarthVfx.Stone> stones = placed();
    private final Placed<Wall> walls = this.<Wall>placed().onExpire(this::topple);
    private final Map<UUID, Oath> oaths = new HashMap<>();
    private final Map<UUID, Keeper> keepers = new HashMap<>();

    public EarthSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.EARTH);
        active("earth_shockwave", this::shockwave).value("range", 4, 10);
        active("earth_guard", this::guard).value("duration", 2, 8).value("guard", 0, .4);
        active("earth_reprisal", this::reprisal).value("radius", 3, 8);
        active("earth_grasp", this::grasp).value("range", 6, 18).value("radius", 1, 3);
        active("earth_rush", this::charge).value("distance", 3, 12).value("shield", 0, .12);
        active("earth_oath", this::swear).value("duration", 3, 12).value("share", 0, .5).value("alone", 0, .3).value("shield", 0, .1);
        active("earth_bastion", this::bastion).value("range", 6, 20).value("radius", 1.5, 4).value("sink", 1, 5);
        ultimate("earth_titan", this::titan).value("radius", 3, 7).value("last", 4, 9);
        passive("earth_vein").value("gain", 0, 1).value("basic", 0, 4);
        passive("earth_monolith").value("linger", 0, 10).value("cover", 0, .15);
        passive("earth_root").value("guard", 0, .15);
    }

    // ---- pressure

    private Keeper keeper(Player player) {
        Keeper keeper = keepers.computeIfAbsent(player.getUniqueId(), id -> new Keeper(player));
        keeper.seen = now();
        return keeper;
    }
    private void load(Player player, double points) { pressure.add(player, points); keeper(player); }
    /** Damage that this player, or something of theirs, took. */
    private void press(Player player, double damage) {
        if (damage <= 0) return;
        double points = damage / Math.max(1, player.getMaxHealth()) * 100 * PER_PERCENT * (1 + passive(player, "earth_vein", "gain", 0));
        load(player, Math.min(MOST_PER_BLOW, points));
    }
    /** Spends pressure on a bigger version of a skill. 0 is the plain one, 1 the biggest. */
    private double surge(Cast cast) { return pressure.take(cast.source, SURGE) / SURGE; }
    private static double power(Cast cast, double surge) { return cast.power() * (.85 + .35 * surge); }

    // ---- standing stones

    private Placed.Item<EarthVfx.Stone> raise(Cast cast, Location at, Vector facing, EarthVfx.Kind kind) {
        int most = STONES + (knows(cast.source, "earth_monolith") ? 1 : 0), ticks = STONE_TICKS + (int) (passive(cast.source, "earth_monolith", "linger", 0) * 20);
        // Two stones in one spot would look like one and hide each other.
        stones.near(cast.source, at, .9).forEach(stones::remove);
        var item = stones.add(cast, at, new EarthVfx.Stone(kind, Frame.facing(v(at), v(facing), 0)), most, ticks);
        show(cast, at, facing, new EarthVfx.Standing(item.anchor, item.data, ticks), VisualStage.STATUS);
        return item;
    }
    /** A stone bursts and throws pieces at up to three enemies near it. */
    private void shatter(Cast cast, Placed.Item<EarthVfx.Stone> item, double k) {
        if (item.gone()) return;
        List<LivingEntity> near = targeting.around(cast.source, item.at, THROW, 5).stream().limit(3).toList();
        item.data.burst(near.stream().map(t -> item.data.frame.local(v(Targeting.chest(t)))).toList());
        stones.remove(item);
        later(cast, EarthVfx.Standing.FLIGHT, () -> hitAll(cast, near, k));
    }
    /** Breaks stones around a place until this cast has broken its share. */
    private void shatter(Cast cast, Location at, double radius, Set<Object> broken) {
        for (var item : stones.near(cast.source, at, radius)) {
            if (broken.size() >= BREAKS) return;
            if (item.cast != cast && broken.add(item)) shatter(cast, item, cast.power() * .12);
        }
    }

    // ---- skills

    private boolean shockwave(Cast cast) {
        Vector way = Targeting.flat(cast.source);
        Location start = cast.source.getLocation();
        double stored = Math.min(1, pressure.get(cast.source) / SURGE), reach = targeting.reach(start.clone().add(0, .8, 0), way, cast.value("range") + 3 * stored);
        List<Location> steps = new ArrayList<>();
        for (double d = EarthVfx.Hammer.FIRST; d <= Math.max(reach, EarthVfx.Hammer.FIRST) + .3; d += EarthVfx.Hammer.GAP) {
            Location floor = targeting.ground(start.clone().add(way.clone().multiply(d)));
            if (floor == null || Math.abs(floor.getY() - (steps.isEmpty() ? start : steps.getLast()).getY()) > 1.6) break;
            steps.add(floor);
        }
        if (steps.isEmpty() || reach < 1) return refuse(cast.source, "前面沒有地方可以砸。");
        double surge = surge(cast), width = 1.25 + .55 * surge, k = power(cast, surge);
        Frame frame = Frame.facing(v(start), v(way), 0);
        show(cast, start, way, new EarthVfx.Hammer(steps.stream().map(at -> frame.local(v(at))).toList(), width, surge));
        Set<LivingEntity> seen = new HashSet<>(); Set<Object> broken = new HashSet<>();
        for (int i = 0; i < steps.size(); i++) {
            Location at = steps.get(i); boolean last = i == steps.size() - 1;
            later(cast, EarthVfx.Hammer.HIT + i * EarthVfx.Hammer.EVERY, () -> {
                for (LivingEntity target : targeting.around(cast.source, at, width, 2.5)) if (seen.add(target) && hit(cast, target, seen.size() == 1 ? k : k * SECONDARY))
                    controls.push(target, way.clone().multiply(.22).setY(.46 + .12 * surge));
                shatter(cast, at, 1.5, broken);
                if (last) raise(cast, at, way, EarthVfx.Kind.PILLAR);
            });
        }
        return true;
    }

    private boolean guard(Cast cast) {
        Vector way = Targeting.flat(cast.source);
        Location from = cast.source.getLocation();
        double ahead = Math.min(EarthVfx.Rampart.AHEAD, targeting.reach(from.clone().add(0, .8, 0), way, EarthVfx.Rampart.AHEAD + .4) - .4);
        Location at = ahead < .7 ? null : targeting.ground(from.clone().add(way.clone().multiply(ahead)));
        if (at == null) return refuse(cast.source, "身前沒有地方可以立牆。");
        double surge = surge(cast), half = EarthVfx.Rampart.HALF + surge;
        int ticks = cast.ticks("duration");
        var item = walls.add(cast, at, new Wall(Frame.facing(v(at), v(way), 0), half), 1, ticks);
        item.anchor.value = surge;
        show(cast, at, way, new EarthVfx.Rampart(item.anchor, half, ticks));
        again(cast, ticks, () -> { if (!item.gone()) { walls.remove(item); topple(item); } });
        return true;
    }
    /** The wall falls on whoever stands in front of it, and its stump stays. */
    private void topple(Placed.Item<Wall> item) {
        Cast cast = item.cast; Frame frame = item.data.frame; double half = item.data.half, surge = item.anchor.value;
        Vector way = new Vector(frame.forward().x(), 0, frame.forward().z());
        later(cast, EarthVfx.Rampart.FALL, () -> {
            List<LivingEntity> under = targeting.around(cast.source, item.at.clone().add(way.clone().multiply(1.2)), half + 1.6, 3).stream().filter(target -> {
                V at = frame.local(v(target.getLocation())); double slack = target.getWidth() / 2;
                return Math.abs(at.x()) <= half + slack && at.z() >= -.4 - slack && at.z() <= EarthVfx.Rampart.DEPTH + slack;
            }).toList();
            for (LivingEntity target : hitAll(cast, under, power(cast, surge))) controls.slow(cast.source, target, .35, 40);
            raise(cast, item.at, way, EarthVfx.Kind.STUMP);
        });
    }

    private boolean grasp(Cast cast) {
        LivingEntity aimed = targeting.aim(cast.source, cast.value("range"));
        Location at = aimed == null ? targeting.aimGround(cast.source, cast.value("range")) : targeting.ground(aimed.getLocation(), 1, 6);
        if (at == null) return noGround(cast.source);
        if (aimed == null && targeting.around(cast.source, at, cast.value("radius") + 1, 3).isEmpty()) return noTarget(cast.source);
        double surge = surge(cast), radius = cast.value("radius") + surge;
        Vector toward = cast.origin.toVector().subtract(at.toVector()).setY(0);
        Vector home = toward.lengthSquared() < .01 ? Targeting.flat(cast.source).multiply(-1) : toward.normalize();
        Anchor hand = new Anchor(v(at));
        hand.turn(v(home)).value = surge;
        show(cast, at, home, new EarthVfx.Hand(hand, radius));
        later(cast, EarthVfx.Hand.GRAB, () -> {
            List<LivingEntity> held = targeting.around(cast.source, at, radius, 3);
            hitAll(cast, held, power(cast, surge));
            for (LivingEntity target : held) controls.slow(cast.source, target, .5, 30);
            LivingEntity main = held.isEmpty() ? null : held.getFirst();
            Location[] place = {at};
            every(cast, EarthVfx.Hand.SQUEEZE, 1, EarthVfx.Hand.DRAG, i -> {
                Location goal = cast.source.getLocation().add(home.clone().multiply(-2.2));
                if (i % 2 == 0) for (LivingEntity target : held) {
                    if (target.isDead() || !targeting.enemy(cast.source, target)) continue;
                    Vector rest = goal.toVector().subtract(target.getLocation().toVector()).setY(0);
                    double far = rest.length();
                    if (far > .5) controls.push(target, rest.multiply(Math.min(1.1, far * .42) / far).setY(.06));
                }
                // The hand holds on to its victim, so it stops where the victim stops.
                if (main == null || main.isDead()) return;
                Location floor = targeting.ground(main.getLocation(), 1, 3);
                if (floor != null && floor.distance(place[0]) < 3) { place[0] = floor; hand.move(v(floor)); }
            });
            later(cast, EarthVfx.Hand.SQUEEZE + EarthVfx.Hand.DRAG + 1, () -> {
                hand.end();
                Location behind = targeting.ground(place[0].clone().add(home.clone().multiply(-EarthVfx.Hand.REST)));
                raise(cast, behind == null ? place[0] : behind, home, EarthVfx.Kind.HAND);
            });
        });
        return true;
    }

    private boolean bastion(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        double surge = surge(cast), radius = cast.value("radius") + surge, k = power(cast, surge);
        int seconds = Math.max(1, cast.count("sink")), bite = EarthVfx.Jaw.OPEN + seconds * 20;
        show(cast, at, Targeting.flat(cast.source), new EarthVfx.Jaw(radius, bite));
        every(cast, EarthVfx.Jaw.OPEN, 10, seconds * 2, i -> {
            for (LivingEntity target : targeting.around(cast.source, at, radius, 2)) {
                controls.slow(cast.source, target, Math.min(.5, .25 + .1 * i), 14);
                if (i % 2 == 1) hit(cast, target, k * .35 / seconds, DamagePool.DOT);
            }
        });
        later(cast, bite, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, radius, 3), k * .65)) {
                shove(cast, target, at, -.3, .1);
                controls.root(cast.source, target, 20);
            }
            shatter(cast, at, radius + .6, new HashSet<>());
        });
        return true;
    }

    private boolean swear(Cast cast) {
        Player aimed = targeting.aimAlly(cast.source, 14), friend = cast.source.equals(aimed) ? null : aimed;
        Vector way = Targeting.flat(cast.source);
        Location beside = friend == null ? beside(cast.source, way) : null;
        if (friend == null && beside == null) return refuse(cast.source, "這裡沒有地面可以立契石。");
        double shield = cast.value("shield") * (1 + surge(cast));
        int ticks = cast.ticks("duration");
        Oath old = oaths.remove(cast.source.getUniqueId());
        if (old != null) old.end();
        Anchor mine = null; Placed.Item<EarthVfx.Stone> stone = null;
        if (friend == null) {
            stone = raise(cast, beside, way, EarthVfx.Kind.OATH);
        } else {
            mine = follow(cast, cast.source, 0);
            show(cast, cast.source.getLocation(), new Vector(0, 0, 1), new EarthVfx.Bond(mine, follow(cast, friend, 0), ticks));
            ward(cast, friend, shield, ticks);
        }
        oaths.put(cast.source.getUniqueId(), new Oath(cast, friend, stone, mine, now() + ticks));
        ward(cast, cast.source, shield, ticks);
        return true;
    }
    /** A free spot to the left or right of somebody, or their own. */
    private Location beside(Player player, Vector way) {
        for (int side = 1; side >= -1; side -= 2) {
            Vector off = new Vector(way.getZ() * side, 0, -way.getX() * side);
            if (targeting.reach(player.getLocation().add(0, .8, 0), off, 2) < 1.95) continue;
            Location floor = targeting.ground(player.getLocation().add(off.multiply(1.6)).add(way.clone().multiply(.6)));
            if (floor != null) return floor;
        }
        return targeting.ground(player.getLocation());
    }

    private boolean charge(Cast cast) {
        Vector way = Targeting.flat(cast.source);
        if (targeting.slide(cast.source, way, cast.value("distance")) == null) return refuse(cast.source, "前面被擋住了。");
        double surge = surge(cast), k = power(cast, surge);
        Set<LivingEntity> seen = new HashSet<>(); Set<Object> broken = new HashSet<>();
        Anchor body = follow(cast, cast.source, 0);
        body.value = 1 + .25 * surge;
        show(cast, cast.source.getLocation(), way, new EarthVfx.Boulder(body));
        return rush(cast, way, cast.value("distance"), EarthVfx.Boulder.ROLL, at -> {
            Location front = at.clone().add(way.clone().multiply(EarthVfx.Boulder.AHEAD * .6));
            for (LivingEntity target : targeting.around(cast.source, front, 1.5, 2)) {
                if (!seen.add(target) || !hit(cast, target, seen.size() == 1 ? k : k * SECONDARY)) continue;
                Vector off = target.getLocation().toVector().subtract(at.toVector());
                double side = off.getX() * way.getZ() - off.getZ() * way.getX() >= 0 ? 1 : -1;
                controls.push(target, new Vector(way.getZ() * side, 0, -way.getX() * side).multiply(.75).add(way.clone().multiply(.3)).setY(.32));
            }
            // A stone it runs over becomes part of it.
            int before = broken.size();
            shatter(cast, front, 1.6, broken);
            body.value += .15 * (broken.size() - before);
        }, () -> {
            body.end();
            Location at = cast.source.getLocation();
            show(cast, at, way, new EarthVfx.Bulwark());
            for (Player ally : targeting.allies(cast.source, at, EarthVfx.Bulwark.RADIUS)) ward(cast, ally, cast.value("shield") * (1 + .5 * surge), 100);
            for (LivingEntity target : targeting.around(cast.source, at, EarthVfx.Bulwark.RADIUS, 2)) shove(cast, target, at, .45, .2);
        });
    }

    private boolean reprisal(Cast cast) {
        if (pressure.get(cast.source) < 10 && stones.near(cast.source, cast.origin, REPRISAL_REACH).isEmpty()) return refuse(cast.source, "地壓不足，附近也沒有立石。");
        double share = pressure.take(cast.source, pressure.max()) / pressure.max(), radius = 3 + (cast.value("radius") - 3) * share, k = cast.power() * (.35 + .65 * share);
        Anchor centre = new Anchor(v(cast.origin));
        show(cast, cast.origin, Targeting.flat(cast.source), new EarthVfx.Reprisal(centre, radius, share));
        every(cast, 1, 1, EarthVfx.Reprisal.BURST - 1, i -> centre.move(v(cast.source.getLocation())));
        later(cast, EarthVfx.Reprisal.BURST, () -> {
            Location at = cast.source.getLocation();
            Set<LivingEntity> seen = new HashSet<>();
            every(cast, 1, EarthVfx.Reprisal.EVERY, EarthVfx.Reprisal.WAVES, i -> {
                for (LivingEntity target : targeting.around(cast.source, at, radius * (i + 1) / EarthVfx.Reprisal.WAVES, 3)) if (seen.add(target) && hit(cast, target, seen.size() == 1 ? k : k * SECONDARY))
                    shove(cast, target, at, .4 + .6 * share, .3 + .15 * share);
            });
            int i = 0;
            for (var item : stones.near(cast.source, at, REPRISAL_REACH)) later(cast, 2 + 2 * i++, () -> shatter(cast, item, cast.power() * .1));
        });
        return true;
    }

    private boolean titan(Cast cast) {
        Vector way = Targeting.flat(cast.source);
        double ahead = Math.clamp(targeting.reach(cast.origin.clone().add(0, .8, 0), way, EarthVfx.Titan.AHEAD + .5) - .5, 0, EarthVfx.Titan.AHEAD);
        Location wanted = targeting.ground(cast.origin.clone().add(way.clone().multiply(ahead)), 2, 5), at = wanted == null ? cast.origin.clone() : wanted;
        double radius = cast.value("radius"), last = cast.value("last");
        show(cast, at, way, new EarthVfx.Titan(radius, last, wanted == null ? 0 : ahead));
        for (int blow = 0; blow < 3; blow++) {
            boolean end = blow == 2;
            later(cast, EarthVfx.Titan.BLOWS[blow], () -> {
                for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, end ? last : radius, 5), cast.power() * (end ? .46 : .27))) {
                    if (end) controls.stun(cast.source, target, 24);
                    controls.push(target, new Vector(0, end ? .6 : .38, 0));
                }
                for (var item : stones.near(cast.source, at, end ? last : radius)) shatter(cast, item, cast.power() * .04);
                if (end) range(cast, at, way, last);
            });
        }
        return true;
    }
    /** The mountains of the last blow: four of them are standing stones, and nobody inside walks quickly. */
    private void range(Cast cast, Location at, Vector way, double radius) {
        load(cast.source, pressure.max());
        Frame frame = Frame.facing(v(at), v(way), 0);
        for (int i = 0; i < STONES; i++) {
            V spot = frame.point(EarthVfx.Titan.peak(i * 2 + 1, radius));
            Location floor = targeting.ground(new Location(at.getWorld(), spot.x(), spot.y(), spot.z()), 2, 4);
            if (floor != null && targeting.clear(at.clone().add(0, 1.2, 0), floor.clone().add(0, 1.2, 0))) raise(cast, floor, floor.toVector().subtract(at.toVector()).setY(0), EarthVfx.Kind.PEAK);
        }
        every(cast, 1, 10, 8, i -> { for (LivingEntity target : targeting.around(cast.source, at, radius, 4)) controls.slow(cast.source, target, .4, 14); });
    }

    // ---- shields that feed the mountain

    private void ward(Cast cast, Player target, double share, int ticks) {
        if (shield(cast, target, share, ticks) <= 0) return;
        Keeper keeper = keeper(cast.source);
        // The same skill renews its shield; what was left of the old one was not damage.
        keeper.wards.removeIf(w -> { if (!w.target.equals(target) || !w.cast.skill.equals(cast.skill)) return false; w.shell.anchor.end(); return true; });
        EarthVfx.Shell shell = new EarthVfx.Shell(follow(cast, target, 0), target.equals(cast.source));
        keeper.wards.add(new Ward(cast, target, now() + ticks, shell, hub.shieldLeft(cast.source, target, cast.skill)));
        keeper.body.shells.add(shell);
    }
    /** Counts what the shields lost since the last tick. */
    private void count(Keeper keeper) {
        keeper.wards.removeIf(ward -> {
            boolean over = now() >= ward.until || !alive(ward.cast) || ward.target.isDead();
            if (!over) {
                double left = hub.shieldLeft(ward.cast.source, ward.target, ward.cast.skill);
                if (left < ward.left - 1e-6) { press(keeper.player, ward.left - left); ward.shell.struck = true; }
                ward.left = left; over = left <= 1e-6;
            }
            if (over) ward.shell.anchor.end();
            return over;
        });
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (!invested(source)) return;
        Keeper keeper = keeper(source);
        if (keeper.nextBasic > now()) return;
        // Fast weapons do not fill faster than slow ones.
        keeper.nextBasic = now() + 8;
        load(source, 3 + passive(source, "earth_vein", "basic", 0));
    }
    @Override public void swung(Player source) { if (knows(source, "earth_root")) keeper(source); }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) { if (invested(victim)) press(victim, damage); }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        if (attacker == null || attacker.equals(victim)) return;
        cover(event, victim, attacker);
        double guard = passive(victim, "earth_root", "guard", 0);
        if (guard <= 0 || keeper(victim).still < STILL) return;
        double taken = event.getDamage() * guard;
        TalentMitigation.reduce(event, guard);
        press(victim, taken);
    }
    /** The best wall or stone between the two takes its part. Several of them do not add up. */
    private void cover(EntityDamageEvent event, Player victim, LivingEntity attacker) {
        V from = v(attacker.getLocation()), to = v(victim.getLocation());
        double best = 0; Player owner = null; Anchor struck = null;
        for (Player keeper : targeting.allies(victim, victim.getLocation(), 20)) {
            for (var item : walls.of(keeper)) {
                V a = item.data.frame.local(from), b = item.data.frame.local(to);
                if (a.z() <= .05 || b.z() > .05 || Math.abs(b.y()) > 4) continue;
                double x = a.lerp(b, a.z() / (a.z() - b.z())).x(), share = item.cast.value("guard");
                if (Math.abs(x) <= item.data.half + .3 && share > best) { best = share; owner = keeper; struck = item.anchor; }
            }
            double share = COVER + passive(keeper, "earth_monolith", "cover", 0);
            if (share <= best) continue;
            for (var item : stones.of(keeper)) if (between(from, to, v(item.at))) { best = share; owner = keeper; struck = item.anchor; break; }
        }
        if (owner == null) return;
        double taken = event.getDamage() * best;
        TalentMitigation.reduce(event, best);
        struck.phase++;
        press(owner, taken);
    }
    /** Whether a stone stands in the line of a blow, seen from above. */
    private static boolean between(V from, V to, V stone) {
        V line = new V(to.x() - from.x(), 0, to.z() - from.z()), off = new V(stone.x() - from.x(), 0, stone.z() - from.z());
        double length = line.length();
        if (length < .5 || Math.abs(stone.y() - to.y()) > 3) return false;
        double along = off.dot(line) / length;
        return along > .1 && along < length - .1 && Math.abs(off.x() * line.z() - off.z() * line.x()) / length < .85;
    }
    /** Part of the damage goes where the oath says, after everything else has reduced it. */
    @Override public void share(EntityDamageEvent event, Player victim, LivingEntity attacker) {
        if (attacker == null || attacker.equals(victim)) return;
        for (Oath oath : List.copyOf(oaths.values())) {
            Player keeper = oath.cast.source;
            if (oath.until <= now() || !alive(oath.cast) || !victim.equals(oath.friend == null ? keeper : oath.friend)) continue;
            double part = oath.cast.value(oath.friend == null ? "alone" : "share"), moved = event.getFinalDamage() * part;
            if (moved <= 0) continue;
            if (oath.friend == null) {
                if (oath.stone.gone() || !near(oath.stone.at, victim.getLocation(), STONE_REACH)) continue;
                oath.stone.anchor.phase++;
            } else {
                // An oath never kills the one who swore it: what they cannot carry stays with the friend.
                if (!targeting.ally(keeper, victim) || !near(keeper.getLocation(), victim.getLocation(), OATH_REACH) || keeper.getHealth() - moved / 2 < 2) continue;
                keeper.setHealth(keeper.getHealth() - moved / 2);
                oath.mine.phase++;
            }
            event.setDamage(event.getDamage() * (1 - part));
            press(keeper, moved);
        }
    }
    private static boolean near(Location a, Location b, double range) { return a.getWorld().equals(b.getWorld()) && a.distanceSquared(b) <= range * range; }

    @Override public String gauge(Player player) {
        int now = (int) Math.round(pressure.get(player));
        return now <= 0 ? null : now >= 100 ? "§6§l地壓 全滿" : (now >= SURGE ? "§e地壓 " : "§7地壓 ") + now;
    }
    @Override protected void onTick(long now) {
        oaths.values().removeIf(oath -> {
            boolean over = oath.until <= now || !alive(oath.cast) || (oath.friend == null ? oath.stone.gone()
                    : oath.friend.isDead() || !targeting.ally(oath.cast.source, oath.friend) || !near(oath.friend.getLocation(), oath.cast.source.getLocation(), OATH_REACH + 2));
            if (over) oath.end();
            return over;
        });
        for (var iterator = keepers.values().iterator(); iterator.hasNext(); ) {
            Keeper keeper = iterator.next();
            count(keeper);
            if (now % 5 == 0) settle(keeper);
            double share = pressure.share(keeper.player);
            boolean visible = share > 0 || !keeper.wards.isEmpty() || keeper.body.firm;
            // A new effect in time, because no effect may run forever.
            if (keeper.anchor != null && (!visible || keeper.anchor.ended() || now - keeper.shown > 5900)) { keeper.anchor.end(); keeper.anchor = null; }
            if (visible && keeper.anchor == null && hub.usable(keeper.player)) {
                keeper.cast = proc(keeper.player, null); keeper.shown = now;
                keeper.anchor = follow(keeper.cast, keeper.player, 0);
                show(keeper.cast, keeper.player.getLocation(), new Vector(0, 0, 1), new EarthVfx.Pressure(keeper.anchor, keeper.body));
            }
            if (keeper.anchor != null) keeper.anchor.value = share;
            // Normally the effect lets go of spent shields once they have faded.
            if (keeper.anchor == null || keeper.body.shells.size() > 8) keeper.body.shells.removeIf(shell -> shell.anchor.ended());
            if (!visible && now - keeper.seen > 1200) iterator.remove();
        }
    }
    /** Notices who stands still. */
    private void settle(Keeper keeper) {
        Location at = keeper.player.getLocation();
        boolean same = keeper.stood != null && keeper.stood.getWorld().equals(at.getWorld()) && Math.hypot(keeper.stood.getX() - at.getX(), keeper.stood.getZ() - at.getZ()) < .06;
        keeper.still = same ? Math.min(1000, keeper.still + 5) : 0;
        keeper.stood = at;
        keeper.body.firm = keeper.still >= STILL && now() - keeper.seen < 200 && knows(keeper.player, "earth_root");
    }
    private static void drop(Keeper keeper) {
        if (keeper == null) return;
        if (keeper.anchor != null) keeper.anchor.end();
        keeper.wards.forEach(ward -> ward.shell.anchor.end());
    }
    @Override protected void onCancel(Player player) {
        drop(keepers.remove(player.getUniqueId()));
        Oath oath = oaths.remove(player.getUniqueId());
        if (oath != null) oath.end();
    }
    @Override protected void onForget(LivingEntity target) { oaths.values().removeIf(oath -> { if (!target.equals(oath.friend)) return false; oath.end(); return true; }); }
    @Override protected void onClear() { keepers.values().forEach(EarthSeries::drop); keepers.clear(); oaths.values().forEach(Oath::end); oaths.clear(); }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) { return EarthStage.preview(skill); }
}
