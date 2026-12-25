package com.customrpg.talents.series.earth;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.Frame;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

/**
 * Earth is loaded by its enemies. Damage taken, and damage its walls, stones and shields take for others, becomes
 * pressure; pressure makes the next skill bigger. Skills also leave stones standing, and other skills break them.
 */
public final class EarthSeries extends EarthCrafts {
    /** Losing one percent of health is worth this much pressure; a single blow never fills more than a third. */
    private static final double PER_PERCENT = 2, MOST_PER_BLOW = 35;
    private static final double COVER = .15, OATH_REACH = 16, STONE_REACH = 8, REPRISAL_REACH = 14;
    private static final int STILL = 20;
    /** Stones this near pass a shout on to what stands within the second number of them. Only so many monsters make the caster harder. */
    private static final double STONE_CALL = 20, STONE_EARS = 4;
    private static final int MOST_CALLED = 5;
    /** The titan grows by one step at a time and rests between two of them. */
    private static final String BODY = "earth_avatar";
    private static final double STEP = .25, CALL = 10, DROP = .8;
    /** A thrown body: how far the hand looks for its goal, how long it flies at most, and how many times its first step it gets before the air has stopped it. */
    private static final double THROW_AIM = 16;
    private static final int FLIGHT = 16;
    /** How far the boulder rolls in a tick. */
    private static final double ROLL_STEP = .62;
    /** How far a walking wall gets in a tick, and how far it turns. */
    private static final double MARCH_STEP = .26, MARCH_TURN = .08;
    private static final int EASE = 5, HOLD = 30, RECALL = 60, GATE = 7, QUAKE_EVERY = 40;
    /** Shares of the ultimate's power: a slam at full weight, a landing, the burst at the end. A slam has its full weight after so many ticks. */
    private static final double SLAM = .042, QUAKE = .07, BURST = .1, BEAT = 14, SLAM_COST = 10;

    private static final class Wall {
        final double half; Frame frame; int pushed;
        Wall(Frame frame, double half) { this.frame = frame; this.half = half; }
    }
    /** A shield this branch gave away. What it loses before its time is up was damage. */
    private static final class Ward {
        final Cast cast; final Player target; final long until; final EarthVfx.Shell shell; double left;
        Ward(Cast cast, Player target, long until, EarthVfx.Shell shell, double left) { this.cast = cast; this.target = target; this.until = until; this.shell = shell; this.left = left; }
    }
    /** Either a friend, with one anchor at each end, or the caster's own stone. */
    private record Oath(Cast cast, Player friend, Placed.Item<EarthVfx.Stone> stone, Anchor mine, long until) {
        void end() { if (mine != null) mine.end(); }
    }
    /** Somebody who is a titan. The value of the body is its size. */
    private static final class Giant {
        final Cast cast; final Anchor body; int steps, air; long grown, struck, landed, quake; double top; boolean lifted; LivingEntity prey;
        Giant(Cast cast, Anchor body, long now, double y) { this.cast = cast; this.body = body; grown = landed = now; top = y; }
    }
    /** What the branch remembers about somebody who uses it. */
    private static final class Keeper {
        final Player player; final EarthVfx.Body body = new EarthVfx.Body(); final List<Ward> wards = new ArrayList<>();
        Cast cast; Anchor anchor; long shown, seen, nextBasic; Location stood; int still;
        Keeper(Player player) { this.player = player; }
    }

    private final Placed<Wall> walls = this.<Wall>placed().onTick(this::march).onExpire(this::topple);
    private final Map<UUID, Oath> oaths = new HashMap<>();
    private final Map<UUID, Keeper> keepers = new HashMap<>();
    private final Map<UUID, Giant> giants = new HashMap<>();
    private final Marks calls = marks(EarthVfx::called);

    public EarthSeries(TalentRuntimes hub) {
        super(hub);
        active("earth_shockwave", this::shockwave).value("range", 4, 10);
        active("earth_guard", this::guard).value("duration", 2, 8).value("guard", 0, .4);
        active("earth_reprisal", this::reprisal).value("radius", 3, 8);
        active("earth_grasp", this::grasp).value("range", 6, 18).value("radius", 1, 3);
        active("earth_rush", this::charge).value("distance", 3, 12).value("shield", 0, .12);
        active("earth_oath", this::swear).value("duration", 3, 12).value("share", 0, .5).value("alone", 0, .3).value("shield", 0, .1);
        active("earth_taunt", this::taunt).value("range", 4, 12).value("duration", 2, 6).value("points", 0, 15).value("shield", 0, .1).value("each", 0, .03);
        ultimate("earth_avatar", this::avatar).value("duration", 6, 15).value("size", 1.25, 2).value("guard", 0, .4).value("slam", 1.5, 4).value("quake", 2, 6);
        passive("earth_vein").value("gain", 0, 1).value("basic", 0, 4);
        passive("earth_monolith").value("linger", 0, 10).value("cover", 0, .15);
        passive("earth_root").value("guard", 0, .15);
        passive("earth_guard_march").value("points", 0, 8);
        passive("earth_grasp_throw").value("hold", .5, 1.5).value("reach", 4, 10).value("share", 0, .3);
        passive("earth_rush_roll").value("distance", 5, 14).value("share", 0, .4);
    }

    // ---- pressure

    private Keeper keeper(Player player) {
        Keeper keeper = keepers.computeIfAbsent(player.getUniqueId(), id -> new Keeper(player));
        keeper.seen = now();
        return keeper;
    }
    @Override void load(Player player, double points) { pressure.add(player, points); keeper(player); }
    /** Damage that this player, or something of theirs, took. */
    private void press(Player player, double damage) {
        if (damage <= 0) return;
        double points = damage / Math.max(1, player.getMaxHealth()) * 100 * PER_PERCENT * (1 + passive(player, "earth_vein", "gain", 0));
        load(player, Math.min(MOST_PER_BLOW, points));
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
    /** A wall that has learned to walk stays before its owner. It is heavy: it comes after them in small steps and turns slowly. */
    private void march(Placed.Item<Wall> item) {
        Player source = item.cast.source;
        if (!knows(source, "earth_guard_march")) return;
        Wall wall = item.data;
        V before = wall.frame.forward();
        Vector wish = Targeting.flat(source);
        double off = Math.clamp(Math.atan2(before.z() * wish.getX() - before.x() * wish.getZ(), before.x() * wish.getX() + before.z() * wish.getZ()), -MARCH_TURN, MARCH_TURN);
        Vector way = new Vector(before.x() * Math.cos(off) + before.z() * Math.sin(off), 0, before.z() * Math.cos(off) - before.x() * Math.sin(off));
        Location from = source.getLocation();
        double ahead = Math.min(EarthVfx.Rampart.AHEAD, targeting.reach(from.clone().add(0, .8, 0), way, EarthVfx.Rampart.AHEAD + .4) - .4);
        Vector step = from.toVector().add(way.clone().multiply(Math.max(.7, ahead))).subtract(item.at.toVector()).setY(0);
        double far = step.length();
        if (far > MARCH_STEP) step.multiply(MARCH_STEP / far);
        if (far > .05) {
            Location floor = targeting.ground(item.at.clone().add(step), 1, 2);
            if (floor != null && targeting.clear(item.at.clone().add(0, 1.1, 0), floor.clone().add(0, 1.1, 0))) item.at.set(floor.getX(), floor.getY(), floor.getZ());
        }
        wall.frame = Frame.facing(v(item.at), v(way), 0);
        item.anchor.move(v(item.at)).turn(v(way));
        // Carried like a shield it also stops what flies at it.
        for (Incoming shot : incoming(source, item.at.clone().add(0, 1, 0), wall.half + 2)) {
            V at = wall.frame.local(v(shot.at())); double speed = shot.velocity().length();
            if (Math.abs(at.x()) > wall.half + .2 || at.y() > 2.4 || at.z() < -.3 || at.z() > speed + .4 || shot.velocity().dot(way) >= 0) continue;
            shot.stop().run();
            item.anchor.phase++;
            load(source, passive(source, "earth_guard_march", "points", 0));
        }
        if (++wall.pushed % 3 == 0) for (LivingEntity target : targeting.around(source, item.at, wall.half + 1, 3)) {
            V at = wall.frame.local(v(target.getLocation())); double slack = target.getWidth() / 2;
            if (Math.abs(at.x()) > wall.half + slack || Math.abs(at.z()) > .5 + slack) continue;
            controls.push(target, way.clone().multiply(at.z() >= -.1 ? .42 : -.3).setY(.1));
        }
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
        int hold = (int) (passive(cast.source, "earth_grasp_throw", "hold", 0) * 20);
        show(cast, at, home, new EarthVfx.Hand(hand, radius, hold));
        later(cast, EarthVfx.Hand.GRAB, () -> {
            List<LivingEntity> held = new ArrayList<>(targeting.around(cast.source, at, radius, 3));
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
            Runnable open = () -> {
                hand.end();
                Location behind = targeting.ground(place[0].clone().add(home.clone().multiply(-EarthVfx.Hand.REST)));
                raise(cast, behind == null ? place[0] : behind, home, EarthVfx.Kind.HAND);
            };
            later(cast, EarthVfx.Hand.SQUEEZE + EarthVfx.Hand.DRAG + 1, () -> {
                held.removeIf(target -> target.isDead() || !targeting.enemy(cast.source, target) || target.getLocation().distance(place[0]) > radius + 1.5);
                if (hold == 0 || held.isEmpty()) open.run(); else keep(cast, held, place[0], hand, hold, open);
            });
        });
        return true;
    }
    /** The hand does not let go yet. The next press throws what it holds; without one it opens in the end. */
    private void keep(Cast cast, List<LivingEntity> held, Location at, Anchor hand, int hold, Runnable open) {
        boolean[] over = {false};
        for (LivingEntity target : held) controls.stun(cast.source, target, hold);
        every(cast, 2, 2, hold / 2 - 1, i -> {
            if (!over[0]) for (LivingEntity target : held) {
                Vector rest = at.toVector().subtract(target.getLocation().toVector()).setY(0);
                if (rest.length() > .7) controls.push(target, rest.multiply(.3).setY(.04));
            }
        });
        later(cast, hold, () -> { if (!over[0]) { over[0] = true; close(cast); open.run(); } });
        again(cast, hold, () -> {
            if (over[0]) return;
            over[0] = true;
            Location goal = targeting.aimGround(cast.source, THROW_AIM);
            Vector line = goal == null ? Targeting.flat(cast.source).multiply(THROW_AIM) : goal.toVector().subtract(at.toVector()).setY(0);
            Vector way = line.lengthSquared() < .25 ? Targeting.flat(cast.source) : line.clone().normalize();
            double most = passive(cast.source, "earth_grasp_throw", "reach", 0), far = Math.max(0, Math.min(Math.min(most, Math.max(2, line.length())), targeting.reach(at.clone().add(0, .9, 0), way, most + .8) - .8));
            hand.turn(v(way)).phase++;
            later(cast, EarthVfx.Hand.WHIP, () -> hurl(cast, held, way, far));
            later(cast, EarthVfx.Hand.WHIP + 6, open);
        });
    }
    /** Bodies in the air. Each of them, and each it meets, pays once. */
    private void hurl(Cast cast, List<LivingEntity> thrown, Vector way, double far) {
        double k = cast.power() * passive(cast.source, "earth_grasp_throw", "share", 0);
        List<LivingEntity> flying = new ArrayList<>(thrown); Set<LivingEntity> paid = new HashSet<>();
        for (LivingEntity target : flying) { controls.thaw(cast.source, target); controls.hurl(target, way, far, .5); }
        every(cast, 1, 1, FLIGHT, i -> flying.removeIf(body -> {
            if (body.isDead()) return true;
            LivingEntity met = targeting.around(cast.source, body.getLocation(), 1, 2).stream().filter(other -> !thrown.contains(other) && !paid.contains(other)).findFirst().orElse(null);
            boolean down = i == FLIGHT - 1 || i > 3 && ((Entity) body).isOnGround();
            if (met == null && !down) return false;
            Location at = body.getLocation();
            show(cast, at, way, new CraftVfx.Thud());
            if (met != null) { paid.add(met); hit(cast, met, k); shove(cast, met, at, .5, .3); }
            if (paid.add(body)) hit(cast, body, body == thrown.getFirst() ? k : k * SECONDARY);
            return true;
        }));
    }

    /** Calls every monster around, and around the standing stones, which pass the shout on. The more come, the harder the caster gets. */
    private boolean taunt(Cast cast) {
        if (called(cast).isEmpty()) return noTarget(cast.source);
        double range = cast.value("range");
        Giant giant = giants.get(cast.source.getUniqueId());
        show(cast, new EarthVfx.Stomp(range, giant == null ? 1 : giant.body.value));
        later(cast, EarthVfx.Stomp.HIT, () -> {
            Location at = cast.source.getLocation();
            int came = 0;
            for (LivingEntity monster : called(cast)) if (turn(cast.source, monster, cast.ticks("duration"))) came++;
            for (var item : stones.near(cast.source, at, STONE_CALL)) item.anchor.phase++;
            came = Math.min(MOST_CALLED, came);
            load(cast.source, came * cast.value("points"));
            if (came > 0) ward(cast, cast.source, cast.value("shield") + came * cast.value("each"), 100);
            Set<LivingEntity> seen = new HashSet<>();
            for (LivingEntity target : targeting.around(cast.source, at, range, 5)) {
                double k = cast.power() * (seen.isEmpty() ? 1 : SECONDARY);
                if (seen.add(target)) later(cast, EarthVfx.Stomp.delay(target.getLocation().distance(at), range), () -> { if (hit(cast, target, k)) controls.push(target, new Vector(0, .24, 0)); });
            }
        });
        return true;
    }
    private Set<LivingEntity> called(Cast cast) {
        Set<LivingEntity> near = new LinkedHashSet<>(targeting.around(cast.source, cast.source.getLocation(), cast.value("range"), 5));
        for (var item : stones.near(cast.source, cast.source.getLocation(), STONE_CALL)) near.addAll(targeting.around(cast.source, item.at, STONE_EARS, 4));
        return near;
    }
    /** Turns a monster to the caster and shows it. A boss listens for half the time. */
    private boolean turn(Player source, LivingEntity monster, int ticks) {
        if (!hub.taunts().draw(monster, source, ticks)) return false;
        calls.add(source, monster, 1, 1, controls.boss(monster) ? ticks / 2 : ticks);
        return true;
    }

    /** An oath stone that is moved keeps its word: the oath goes on where it lands. */
    @Override Consumer<Placed.Item<EarthVfx.Stone>> torn(Placed.Item<EarthVfx.Stone> item) {
        UUID id = item.owner().getUniqueId();
        Oath oath = oaths.get(id);
        if (oath == null || oath.stone != item) return landed -> {};
        return landed -> { if (alive(oath.cast) && oath.until > now()) oaths.putIfAbsent(id, new Oath(oath.cast, null, landed, null, oath.until)); };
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
            Location at = cast.source.getLocation();
            if (knows(cast.source, "earth_rush_roll")) { body.phase = 1; roll(cast, at, way, body.value, surge, broken); }
            body.end();
            show(cast, at, way, new EarthVfx.Bulwark());
            for (Player ally : targeting.allies(cast.source, at, EarthVfx.Bulwark.RADIUS)) ward(cast, ally, cast.value("shield") * (1 + .5 * surge), 100);
            for (LivingEntity target : targeting.around(cast.source, at, EarthVfx.Bulwark.RADIUS, 2)) shove(cast, target, at, .45, .2);
        });
    }

    /** Nobody pushes any more and the boulder rolls on. The first wall sends it back, the second one breaks it. */
    private void roll(Cast cast, Location start, Vector direction, double size, double surge, Set<Object> broken) {
        Location at = targeting.ground(start.clone().add(direction.clone().multiply(Math.max(0, targeting.reach(start.clone().add(0, .8, 0), direction, EarthVfx.Boulder.AHEAD + .8) - .8))), 1, 3);
        if (at == null) return;
        double k = power(cast, surge) * passive(cast.source, "earth_rush_roll", "share", 0);
        int steps = (int) Math.round(passive(cast.source, "earth_rush_roll", "distance", 0) / ROLL_STEP);
        Vector way = direction.clone(); boolean[] turned = {false}; Set<LivingEntity> seen = new HashSet<>();
        Anchor stone = new Anchor(v(at)).turn(v(way)); stone.value = size;
        show(cast, at, way, new EarthVfx.Boulder(stone, steps));
        every(cast, 1, 1, steps + 1, i -> {
            if (stone.ended()) return;
            if (i == steps) { stone.end(); return; }
            if (walled(at, way, ROLL_STEP + .8)) {
                if (turned[0]) { stone.end(); return; }
                turned[0] = true;
                boolean x = Math.abs(way.getX()) > .05 && walled(at, new Vector(Math.signum(way.getX()), 0, 0), 1.6), z = Math.abs(way.getZ()) > .05 && walled(at, new Vector(0, 0, Math.signum(way.getZ())), 1.6);
                if (x || !z) way.setX(-way.getX());
                if (z || !x) way.setZ(-way.getZ());
                stone.turn(v(way)).phase = 2;
            }
            Location next = targeting.ground(at.clone().add(way.clone().multiply(ROLL_STEP)), 1, 3);
            if (next == null || targeting.protectedAt(next)) { stone.end(); return; }
            at.set(next.getX(), next.getY(), next.getZ());
            stone.move(v(at));
            for (LivingEntity target : targeting.around(cast.source, at, 1.2, 2)) if (seen.add(target) && hit(cast, target, seen.size() == 1 ? k : k * SECONDARY)) controls.push(target, way.clone().multiply(.45).setY(.34));
            int before = broken.size();
            shatter(cast, at, 1.4, broken);
            stone.value += .15 * (broken.size() - before);
        });
    }

    /** Whether the boulder strikes something it cannot roll up. A step of one block is none. */
    private boolean walled(Location at, Vector way, double range) {
        return targeting.reach(at.clone().add(0, .8, 0), way, range) < range - .05 && targeting.reach(at.clone().add(0, 1.4, 0), way, range) < range - .05;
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

    // ---- the titan

    private boolean avatar(Cast cast) {
        Player source = cast.source;
        int ticks = cast.ticks("duration");
        Mode mode = enter(cast, ticks);
        Giant giant = new Giant(cast, follow(cast, source, 0), now(), source.getLocation().getY());
        giant.body.value = 1; giant.body.turn(v(Targeting.flat(source)));
        giants.put(source.getUniqueId(), giant);
        mode.each(age -> live(giant, age)).onEnd(how -> crumble(giant, how));
        hub.physique().lend(source, BODY, Attribute.KNOCKBACK_RESISTANCE, 1, AttributeModifier.Operation.ADD_NUMBER);
        show(cast, new EarthVfx.Rise());
        show(cast, new EarthVfx.Titan(giant.body, ticks));
        // Not at once: the hand that called it may still be on the key.
        later(cast, HOLD, () -> again(cast, ticks - HOLD, mode::stop));
        return true;
    }
    private void live(Giant giant, int age) {
        Player source = giant.cast.source;
        giant.body.turn(v(Targeting.flat(source)));
        if (age % 2 == 0) grow(giant);
        if (age % RECALL == RECALL / 3) for (LivingEntity monster : targeting.around(source, source.getLocation(), CALL, 6)) turn(source, monster, RECALL);
        double y = source.getLocation().getY();
        if (!((Entity) source).isOnGround()) { giant.air++; giant.top = Math.max(giant.top, y); return; }
        if (giant.air > 3 && giant.top - y >= DROP && giant.quake <= now()) quake(giant);
        giant.air = 0; giant.top = y;
    }
    /** As large as there is room for, one step after the other. Small at once when it gets narrow or the player crouches. */
    private void grow(Giant giant) {
        Player source = giant.cast.source;
        int most = (int) Math.round((giant.cast.value("size") - 1) / STEP), room = 0;
        // Getting larger needs a little more room than staying large, or a wall it touches would make it flicker.
        if (!source.isSneaking()) for (room = most; room > 0 && !hub.physique().fits(source, (1 + room * STEP) * (room > giant.steps ? 1.03 : .97)); ) room--;
        if (room == giant.steps || room > giant.steps && now() - giant.grown < EASE) return;
        giant.steps = room > giant.steps ? giant.steps + 1 : room;
        giant.grown = now();
        double more = giant.steps * STEP;
        giant.body.value = 1 + more;
        hub.physique().lend(source, BODY, Attribute.SCALE, more, AttributeModifier.Operation.ADD_SCALAR);
        hub.physique().lend(source, BODY, Attribute.ENTITY_INTERACTION_RANGE, 2 * more, AttributeModifier.Operation.ADD_NUMBER);
        hub.physique().lend(source, BODY, Attribute.STEP_HEIGHT, .6 * more, AttributeModifier.Operation.ADD_NUMBER);
        hub.physique().lend(source, BODY, Attribute.JUMP_STRENGTH, .16 * more, AttributeModifier.Operation.ADD_NUMBER);
        hub.physique().lend(source, BODY, Attribute.SAFE_FALL_DISTANCE, 8 * more, AttributeModifier.Operation.ADD_NUMBER);
    }
    /** The arm moves: a fist of stone follows. A hit names the target, a swing alone takes whom the player looks at, or the ground ahead. */
    private void strike(Player source, LivingEntity prey) {
        Giant giant = giants.get(source.getUniqueId());
        if (giant == null) return;
        if (giant.lifted) { if (prey != null) giant.prey = prey; return; }
        if (now() - giant.struck < GATE) return;
        giant.prey = prey;
        giant.lifted = true; giant.struck = now();
        later(giant.cast, 2, () -> {
            LivingEntity aimed = giant.prey != null ? giant.prey : targeting.aim(source, 4 + 2 * (giant.body.value - 1));
            giant.lifted = false; giant.prey = null;
            if (mode(source) == null) return;
            Vector way = Targeting.flat(source);
            Location ahead = source.getLocation().add(way.clone().multiply(Math.max(0, targeting.reach(source.getLocation().add(0, .8, 0), way, 3) - .3)));
            Location at = targeting.ground(aimed == null ? ahead : aimed.getLocation(), 1, 6);
            if (at == null) return;
            Vector line = at.toVector().subtract(source.getLocation().toVector()).setY(0);
            show(giant.cast, at, line.lengthSquared() < .04 ? way : line, new EarthVfx.Slam(giant.cast.value("slam"), Math.min(1, pressure.get(source) / SLAM_COST), giant.body.value, ++giant.body.phase % 2 == 0 ? 1 : -1));
            later(giant.cast, EarthVfx.Slam.HIT, () -> slam(giant, at));
        });
    }
    private void slam(Giant giant, Location at) {
        Cast cast = giant.cast;
        List<LivingEntity> under = targeting.around(cast.source, at, cast.value("slam"), 3);
        if (under.isEmpty()) return;
        // What a blow is worth hangs on the time since the last one, so fast weapons gain nothing.
        double weight = Math.min(1, (now() - giant.landed) / BEAT), surge = pressure.take(cast.source, SLAM_COST) / SLAM_COST;
        giant.landed = now();
        for (LivingEntity target : hitAll(cast, under, power(cast, surge) * SLAM * weight)) if (surge > .5) controls.push(target, new Vector(0, .22, 0));
    }
    private void quake(Giant giant) {
        Cast cast = giant.cast; Location at = cast.source.getLocation();
        giant.quake = now() + QUAKE_EVERY;
        show(cast, new EarthVfx.Quake(cast.value("quake")));
        for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, cast.value("quake"), 3), cast.power() * QUAKE)) { controls.slow(cast.source, target, .3, 30); controls.push(target, new Vector(0, .34, 0)); }
    }
    /** The body is given back however it ends. When it was not broken off, the shell bursts with everything stored and four pieces stay as stones. */
    private void crumble(Giant giant, Mode.End how) {
        Cast cast = giant.cast; Player source = cast.source;
        giants.remove(source.getUniqueId(), giant);
        giant.body.end();
        hub.physique().giveBack(source, BODY);
        if (how == Mode.End.BROKEN) return;
        close(cast);
        Location floor = targeting.ground(source.getLocation(), 1, 6), at = floor == null ? source.getLocation() : floor;
        Vector way = Targeting.flat(source); Frame frame = Frame.facing(v(at), v(way), 0);
        double share = pressure.take(source, pressure.max()) / pressure.max(), radius = cast.value("quake") + 1;
        List<Location> spots = new ArrayList<>();
        for (int i = 0; i < STONES; i++) {
            V spot = frame.point(EarthVfx.Shed.spot(i));
            Location stand = targeting.ground(new Location(at.getWorld(), spot.x(), spot.y(), spot.z()), 2, 4);
            if (stand != null && targeting.clear(at.clone().add(0, 1.2, 0), stand.clone().add(0, 1.2, 0))) spots.add(stand);
        }
        show(cast, at, way, new EarthVfx.Shed(spots.stream().map(spot -> frame.local(v(spot))).toList(), radius, giant.body.value, share));
        later(cast, EarthVfx.Shed.LAND, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(source, at, radius, 4), cast.power() * BURST * (.3 + .7 * share))) shove(cast, target, at, .5 + .3 * share, .3);
            for (Location spot : spots) raise(cast, spot, spot.toVector().subtract(at.toVector()).setY(0), EarthVfx.Kind.SHELL);
        });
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
        strike(source, target);
        Keeper keeper = keeper(source);
        if (keeper.nextBasic > now()) return;
        // Fast weapons do not fill faster than slow ones.
        keeper.nextBasic = now() + 8;
        load(source, 3 + passive(source, "earth_vein", "basic", 0));
    }
    @Override public void swung(Player source) { strike(source, null); if (knows(source, "earth_root")) keeper(source); }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) { if (invested(victim)) press(victim, damage); }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        if (attacker == null || attacker.equals(victim)) return;
        cover(event, victim, attacker);
        Giant giant = giants.get(victim.getUniqueId());
        if (giant != null) {
            double shell = giant.cast.value("guard"), caught = event.getDamage() * shell;
            TalentMitigation.reduce(event, shell);
            press(victim, caught);
        }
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
        Mode titan = mode(player);
        if (titan != null) return titan.bar("§6泰坦") + (now >= 100 ? " §l地壓 全滿" : " §e地壓 " + now);
        String task = task(player), load = now <= 0 ? null : now >= 100 ? "§6§l地壓 全滿" : (now >= SURGE ? "§e地壓 " : "§7地壓 ") + now;
        return task == null ? load : load == null ? task : task + " " + load;
    }
    @Override protected void onTick(long now) {
        super.onTick(now);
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
        super.onCancel(player);
        drop(keepers.remove(player.getUniqueId()));
        Oath oath = oaths.remove(player.getUniqueId());
        if (oath != null) oath.end();
    }
    @Override protected void onForget(LivingEntity target) { oaths.values().removeIf(oath -> { if (!target.equals(oath.friend)) return false; oath.end(); return true; }); }
    @Override protected void onClear() { super.onClear(); keepers.values().forEach(EarthSeries::drop); keepers.clear(); oaths.values().forEach(Oath::end); oaths.clear(); }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) { return EarthStage.preview(skill); }
}
