package com.customrpg.talents.series.weapon;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.series.weapon.ArtsVfx.*;
import com.customrpg.talents.series.weapon.WeaponVfx.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

import static com.customrpg.talents.series.weapon.Arms.*;

/** The sickle on its chain, the borrowed weapon, the ride on the great sword, and three old skills played another way. */
abstract class WeaponArts extends WeaponBase {
    /** The chain: blocks a tick, what the hook is worth before the slash, how long it may haul, and how heavy is too heavy. */
    private static final double THROWN = 2, HOOKED = .3, HEAVY = .8;
    private static final int HAUL = 14;
    /** The loan: ticks between two tricks, how far the spear goes on behind the enemy, and how far a bolt looks for another one. */
    private static final int REST = 5;
    private static final double BEHIND = 4, SPREAD = 10;
    /** The ride: blocks a tick, how near a planted weapon must be to come along, what the brush is worth, the speed of the sword without its rider, what it climbs, how far it tilts, and how far from its owner it lands. */
    private static final double PACE = .55, ALONG = 2, BRUSH = .5, LOOSE = 1.8, STEP = 1.6, STEEP = .45, APART = 2.4;

    private static final class Loan {
        final Cast cast; final Lease show; final long until; Kind kind; Arm arm; int left, done; long next;
        Loan(Cast cast, Lease show, long until, int left) { this.cast = cast; this.show = show; this.until = until; this.left = left; }
    }
    private static final class Ride {
        final Cast cast; final double force; final Anchor board; final Arm sword; final Strikes strikes = new Strikes(true);
        final Set<UUID> met = new HashSet<>(); final List<Arm> train = new ArrayList<>(); Vector way; boolean over;
        Ride(Cast cast, double force, Anchor board, Arm sword, Vector way) { this.cast = cast; this.force = force; this.board = board; this.sword = sword; this.way = way; }
    }
    private final Map<UUID, Kind> latest = new HashMap<>();
    private final Map<UUID, Loan> loans = new HashMap<>();
    private final Map<UUID, Ride> rides = new HashMap<>();

    WeaponArts(TalentRuntimes hub) {
        super(hub);
        active("weapon_chain", this::chain).value("range", 6, 20).value("trip", 0, .5);
        active("weapon_borrow", this::borrow).value("hits", 1, 12).value("duration", 3, 15).value("guard", 0, .03).value("stun", .2, 1);
        active("weapon_ride", this::ride).value("seconds", 1, 5).value("height", 2, 10);
        passive("weapon_spear_leap").value("seconds", 1, 6).value("radius", 1, 4).value("share", 0, .3);
        passive("weapon_shield_bounce").value("times", 1, 5).value("reach", 3, 10).value("share", 0, .3);
        passive("weapon_twin_reach").value("wide", 3, 6).value("tight", 2, 4).value("faster", 0, .4);
    }
    /** The weapon a skill fights with. */
    private static Kind kind(String skill) {
        return switch (skill) {
            case "weapon_spear" -> Kind.SPEAR; case "weapon_axe" -> Kind.AXE; case "weapon_twin" -> Kind.SILVER; case "weapon_bolts" -> Kind.CROSSBOW;
            case "weapon_shield" -> Kind.SHIELD; case "weapon_hammer" -> Kind.HAMMER; case "weapon_chain" -> Kind.SICKLE; case "weapon_ride" -> Kind.GREAT; default -> null;
        };
    }
    static String name(Kind kind) {
        return switch (kind) { case SPEAR -> "長槍"; case AXE -> "巨斧"; case SILVER, SHADOW -> "雙刃"; case CROSSBOW -> "連弩"; case HAMMER -> "戰錘"; case SHIELD -> "塔盾"; case SICKLE -> "鎖鐮"; case GREAT -> "巨劍"; };
    }

    // ---- the sickle on its chain

    private boolean chain(Cast cast) {
        Player source = cast.source;
        Armoury own = armoury(source);
        double force = force(cast), range = cast.value("range");
        Location eye = source.getEyeLocation();
        Vector aim = eye.getDirection();
        Strikes strikes = new Strikes(true);
        Anchor head = new Anchor(ArtsVfx.hand(own.body)).turn(v(aim));
        Arm arm = fetch(cast, Kind.SICKLE, Chained.flight(own.body, head));
        arm.busy = now() + 40;
        stage(cast, own, new Chained(own.body, own.body, head, strikes, tint(source)), VisualStage.SKILL);
        later(cast, Chained.WIND, () -> {
            Location from = source.getEyeLocation();
            Vector way = from.getDirection(), offset = vector(ArtsVfx.hand(own.body)).subtract(from.toVector());
            int[] flown = {0};
            Shot shot = shoot(cast, from, way.clone().multiply(THROWN)).thickness(.6).life((int) Math.round(range / THROWN));
            head.phase = Chained.OUT;
            launch(shot.onStep(flying -> head.move(v(flying.at().add(offset.clone().multiply(Math.max(0, 1 - ++flown[0] / 3.0))))).turn(v(flying.velocity())))
                    .onHit((flying, met) -> { head.move(v(Targeting.chest(met))); haul(cast, own, arm, head, strikes, met, force); return true; })
                    .onWall(at -> { head.phase = Chained.LOOSE; stick(cast, arm, at, way, 4); })
                    .onEnd(at -> { head.phase = Chained.LOOSE; drop(cast, arm, at, way); }));
        });
        return true;
    }
    private boolean heavy(LivingEntity target) {
        AttributeInstance firm = target instanceof Player ? null : target.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        return controls.boss(target) || target.getWidth() > 1.6 || firm != null && firm.getValue() >= HEAVY;
    }
    /** Whoever is lighter comes to the other, and then they meet the blade. */
    private void haul(Cast cast, Armoury own, Arm arm, Anchor head, Strikes strikes, LivingEntity prey, double force) {
        Player source = cast.source;
        Anchor chest = chest(cast, prey);
        cut(cast, strikes, prey, force * HOOKED, v(toward(source, chest.at())));
        head.phase = Chained.TAUT;
        arm.play(Chained.hooked(own.body, chest).from(arm.pose(now()), 2), now());
        boolean self = heavy(prey), over[] = {false};
        Vector side = toward(source, chest.at());
        Location stand = self ? targeting.landing(source, prey.getLocation().subtract(side.multiply(1.4 + prey.getWidth() / 2))) : null;
        if (self) stepOff(source);
        every(cast, 1, 1, HAUL, i -> {
            if (over[0]) return;
            head.move(chest.at());
            Vector left = self ? stand == null ? new Vector() : stand.toVector().subtract(source.getLocation().toVector())
                    : source.getLocation().add(Targeting.flat(source).multiply(1.4 + prey.getWidth() / 2)).toVector().subtract(prey.getLocation().toVector());
            if (left.length() < .8 || prey.isDead() || !prey.isValid() || i == HAUL - 1) {
                over[0] = true;
                // Who arrives stops, or the haste would carry them past each other.
                if (!self) controls.push(prey, new Vector()); else if (stand != null) { source.setVelocity(new Vector()); source.setFallDistance(0); }
                reap(cast, own, arm, head, strikes, prey, chest, force * (1 - HOOKED));
                return;
            }
            Vector pull = left.clone().multiply(Math.min(.7, 1.5 / left.length()));
            // A little lift carries them over a step.
            if (left.length() > 2) pull.setY(Math.max(pull.getY(), .14));
            if (self) { source.setVelocity(pull); source.setFallDistance(0); } else controls.push(prey, pull);
        });
    }
    /** One wide cut as they meet. The sickle stays behind the enemy, so that it has somebody to trip on its way home. */
    private void reap(Cast cast, Armoury own, Arm arm, Anchor head, Strikes strikes, LivingEntity prey, Anchor chest, double k) {
        Player source = cast.source;
        head.phase = Chained.LOOSE;
        Vector way = toward(source, chest.at());
        Location land = beyond(source, prey, 1.1), foot = land != null ? land : source.getLocation();
        Motion slash = Chained.slash(arm.pose(now()), chest.at(), v(way)), down = toss(arm.kind, slash.at(Chained.SWEEP), rest(arm.kind, v(foot), v(way), 1), 7, 1.1, v(way), 1);
        arm.play(slash.then(Chained.SWEEP, down), now());
        stage(cast, own, new Reap(own.body, slash, tint(source)), VisualStage.SKILL);
        when(cast, Chained.CUT, () -> {
            V left = V.UP.cross(v(way));
            cut(cast, strikes, prey, k, left);
            for (LivingEntity target : others(source, prey, 1.8)) cut(cast, strikes, target, k * SECONDARY, left);
        });
        when(cast, Chained.SWEEP + 7, () -> { show(cast, foot, way, new Landing(1, new Strikes(true))); plant(arm, foot); });
    }

    // ---- the borrowed weapon

    private boolean borrow(Cast cast) {
        Player source = cast.source;
        Armoury own = armoury(source);
        Loan old = loans.remove(source.getUniqueId());
        if (old != null) end(old);
        int ticks = cast.ticks("duration"), hits = cast.count("hits");
        Loan loan = new Loan(cast, new Lease(own.body, own.body, ticks, hits), now() + ticks, hits);
        loans.put(source.getUniqueId(), loan);
        take(loan, latest.getOrDefault(source.getUniqueId(), Kind.SPEAR));
        stage(cast, own, loan.show, VisualStage.SKILL);
        return true;
    }
    /** From now on this is the weapon at the hand. */
    private void take(Loan loan, Kind kind) {
        if (loan.arm != null) leave(loan.arm);
        loan.kind = kind;
        loan.arm = fetch(loan.cast, kind, Trick.offered(armoury(loan.cast.source).body, kind), Detail.WAITING);
        loan.show.changed();
    }
    private void end(Loan loan) { loan.show.over = true; if (loan.arm.item == null) leave(loan.arm); }
    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        Loan loan = loans.get(source.getUniqueId());
        if (loan == null || loan.left <= 0 || loan.next > now()) return;
        loan.next = now() + REST; loan.left--; loan.done++;
        later(loan.cast, 1, () -> trick(loan, target));
    }
    /** The hit does once more what the weapon would have done. */
    private void trick(Loan loan, LivingEntity prey) {
        Cast cast = loan.cast; Player source = cast.source; Kind kind = loan.kind;
        Armoury own = armoury(source);
        double k = cast.power() * rhythm(source) / cast.count("hits");
        Vector way = toward(source, v(Targeting.chest(prey))); V ahead = v(way);
        Location heart = Targeting.chest(prey);
        boolean last = loan.left == 0, stunning = kind == Kind.HAMMER && loan.done % 2 == 0;
        List<LivingEntity> also = switch (kind) {
            case SPEAR -> targeting.along(source, heart, way, targeting.reach(heart, way, BEHIND), .6).stream().filter(target -> target != prey).toList();
            case AXE -> others(source, prey, 2.4).stream().limit(2).toList();
            case CROSSBOW -> others(source, prey, SPREAD).stream().filter(target -> targeting.clear(heart, Targeting.chest(target))).limit(1).toList();
            case SICKLE -> prey.getLocation().distance(source.getLocation()) > 3 ? List.of() : others(source, prey, 6).stream().limit(1).toList();
            default -> List.of();
        };
        // A bolt that finds somebody else, and a hook that does, leave the first one alone.
        boolean moved = !also.isEmpty() && (kind == Kind.CROSSBOW || kind == Kind.SICKLE);
        LivingEntity mark = moved ? also.getFirst() : prey;
        Anchor goal = chest(cast, mark);
        if (moved) ahead = v(toward(source, goal.at()));
        V dir = ahead;
        Strikes strikes = new Strikes(true);
        Motion home = Trick.hold(own.body, kind), blow = Trick.blow(kind, loan.arm.pose(now()), own.body, goal, dir, home);
        loan.arm.play(blow, now());
        loan.show.left = loan.left;
        loan.show.blow(new Trick(own.body, own.body, kind, blow, goal, dir, mark.getHeight() * .55, stunning, loan.done, strikes, tint(source)));
        when(cast, Trick.HIT + 1, () -> {
            if (kind.blade()) {
                V left = V.UP.cross(dir);
                bite(cast, strikes, prey, k / 2, left.sub(V.UP));
                later(cast, Trick.TWICE, () -> bite(cast, strikes, prey, k / 2, left.mul(-1).sub(V.UP)));
            } else bite(cast, strikes, mark, k, kind == Kind.HAMMER ? V.UP : dir);
            if (!moved) for (LivingEntity target : also) bite(cast, strikes, target, k * SECONDARY, dir);
            switch (kind) {
                case SHIELD -> { double one = cast.value("guard"); refill(cast, source, one, one * cast.count("hits"), 120); }
                case HAMMER -> { if (stunning) controls.stun(source, prey, cast.ticks("stun")); }
                case SICKLE -> { double far = mark.getLocation().distance(source.getLocation()) - 2; if (far > .3) shove(cast, mark, source.getLocation(), -Math.min(1.3, far * .4), .2); }
                default -> {}
            }
        });
        if (last) when(cast, Trick.BACK, () -> settle(loan, prey));
    }
    /** Extra damage that rides on an ordinary hit. */
    private void bite(Cast cast, Strikes strikes, LivingEntity target, double k, V way) {
        strikes.add(v(Targeting.chest(target)), way);
        hit(cast, target, k, DamagePool.PROC);
    }
    /** All hits are spent: like every other weapon it stays where it struck last. */
    private void settle(Loan loan, LivingEntity prey) {
        if (!loans.remove(loan.cast.source.getUniqueId(), loan)) return;
        loan.show.over = true;
        Player source = loan.cast.source; Arm arm = loan.arm;
        Location land = beyond(source, prey, 1.2);
        if (land == null || arm.gone != Long.MAX_VALUE) { leave(arm); return; }
        V way = v(toward(source, v(land)));
        arm.detail = Detail.TRAVELLING; arm.busy = now() + 14;
        arm.play(toss(arm.kind, arm.pose(now()), rest(arm.kind, v(land), way, arm.kind == Kind.SHIELD ? .9 : 1), 8, 1.8, V.UP.cross(way), 1), now());
        later(loan.cast, 9, () -> { show(loan.cast, land, vector(way), new Landing(1, new Strikes(true))); plant(arm, land); });
    }
    @Override public void casted(Player source, Talent talent) {
        if (rides.containsKey(source.getUniqueId()) && !talent.id().equals("weapon_ride") && (talent.kind().equals("突進") || talent.kind().equals("位移"))) stepOff(source);
        Kind kind = kind(talent.id());
        if (kind == null) return;
        latest.put(source.getUniqueId(), kind);
        Loan loan = loans.get(source.getUniqueId());
        if (loan != null && loan.left > 0 && loan.kind != kind) take(loan, kind);
    }

    // ---- the ride

    private boolean ride(Cast cast) {
        Player source = cast.source;
        if (source.isInsideVehicle()) return refuse(source, "先從坐騎上下來。");
        Armoury own = armoury(source);
        double force = force(cast);
        Vector way = source.getEyeLocation().getDirection();
        Anchor board = new Anchor(v(source.getLocation()).add(new V(0, Soar.UNDER, 0))).turn(v(Targeting.flat(source)));
        Arm sword = fetch(cast, Kind.GREAT, Soar.mount(own.body, board));
        Ride ride = new Ride(cast, force, board, sword, way);
        rides.put(source.getUniqueId(), ride);
        hub.flight().lend(source, cast.skill);
        stage(cast, own, new Soar(own.body, own.body, board, ride.strikes, tint(source)), VisualStage.SKILL);
        int ticks = Soar.MOUNT + cast.ticks("seconds");
        again(cast, ticks, () -> stop(ride, true));
        every(cast, 1, 1, ticks, i -> { if (!ride.over) { if (i == ticks - 1) stop(ride, true); else soar(ride, i); } });
        return true;
    }
    private void soar(Ride ride, int age) {
        Player source = ride.cast.source;
        // Nobody steers who sits on something else or cannot move.
        if (source.isInsideVehicle() || controls.held(source)) { stop(ride, true); return; }
        Location here = source.getLocation();
        Vector look = source.getEyeLocation().getDirection();
        source.setFallDistance(0);
        if (!source.isOnGround() && !source.isFlying()) source.setFlying(true);
        double most = ride.cast.value("height"), high = height(here, most + 6);
        Vector wish = look.clone().multiply(PACE * Math.min(1, .25 + age / (double) Soar.MOUNT));
        // Beyond an edge it glides down as fast as it flies.
        if (high > most - .6) wish.setY(Math.min(wish.getY(), Math.max(-PACE, (most - high) * .35)));
        if (high < 1.1) wish.setY(Math.max(wish.getY(), (1.3 - high) * .32));
        Vector free = age < 2 ? new Vector(0, .3, 0) : room(source, wish);
        if (free == null) { stop(ride, false); return; }
        source.setVelocity(free);
        // However steep the way is, the blade stays flat enough to stand on, and never comes near the eyes.
        V before = ride.board.direction(), course = v(free), heading = Math.hypot(course.x(), course.z()) > .08 ? new V(course.x(), 0, course.z()).unit() : v(Targeting.flat(source));
        V dir = heading.add(new V(0, Math.clamp(course.y() / PACE, -STEEP, STEEP), 0)).unit().lerp(before, .55).unit();
        // It leans into the turn.
        ride.board.value += (Math.clamp(before.cross(dir).y() * 5, -.7, .7) - ride.board.value) * .4;
        ride.way = look;
        ride.board.move(v(here).add(new V(0, Soar.UNDER, 0)).add(v(free))).turn(dir);
        for (LivingEntity target : targeting.around(source, here.clone().subtract(0, .5, 0), 1.6, 2.4)) {
            if (!ride.met.add(target.getUniqueId())) continue;
            cut(ride.cast, ride.strikes, target, ride.force * BRUSH * (ride.met.size() == 1 ? 1 : SECONDARY), dir);
        }
        for (Placed.Item<Arm> item : standing.of(source)) {
            Vector off = item.at.toVector().subtract(here.toVector());
            if (Math.hypot(off.getX(), off.getZ()) > ALONG || Math.abs(off.getY()) > most + 1.5) continue;
            Arm arm = item.data;
            uproot(arm);
            arm.detail = Detail.TRAVELLING; arm.until = now() + 200;
            arm.play(Soar.follow(ride.board, ride.train.size()).from(arm.pose(now()), 9), now());
            ride.train.add(arm);
        }
    }
    /** The way a rider can really go: as wished, along the floor or the ceiling, or over a step. Null before a wall and at the border of a town. */
    private Vector room(Player source, Vector wish) {
        Vector level = wish.clone().setY(0);
        for (Vector way : List.of(wish, level)) {
            if (way.lengthSquared() < 1e-4) continue;
            Location next = source.getLocation().add(way.clone().multiply(1.6));
            if (source.collidesAt(source.getLocation().add(way)) || source.collidesAt(next)) continue;
            return targeting.protectedAt(next) || !next.getWorld().getWorldBorder().isInside(next) ? null : way;
        }
        Location above = source.getLocation().add(0, STEP, 0);
        return level.lengthSquared() < 1e-3 || source.collidesAt(above) || source.collidesAt(above.clone().add(level.clone().multiply(1.6))) ? null : level.multiply(.12).setY(.42);
    }
    /** Water counts as ground here. */
    private static double height(Location feet, double most) {
        var ray = feet.getWorld().rayTraceBlocks(feet, new Vector(0, -1, 0), most, FluidCollisionMode.ALWAYS, true);
        return ray == null ? most : feet.getY() - ray.getHitPosition().getY();
    }
    void stepOff(Player source) { Ride ride = rides.get(source.getUniqueId()); if (ride != null) stop(ride, true); }
    /** The rider jumps off. The sword shoots on, or stays stuck in the wall that stopped it. */
    private void stop(Ride ride, boolean free) {
        if (ride.over) return;
        Cast cast = ride.cast; Player source = cast.source;
        dismount(ride);
        Vector way = ride.way.clone().normalize();
        source.setVelocity(free ? way.clone().setY(0).multiply(.3).setY(.38) : way.clone().setY(0).multiply(-.25).setY(.2));
        source.setFallDistance(0);
        Location from = place(source, ride.board.at()).add(0, .25, 0);
        ride.board.phase = Soar.LOOSE;
        if (free) loose(ride, from, way);
        else {
            double left = targeting.reach(from.clone().add(0, .8, 0), way, 3);
            ride.board.end();
            stick(cast, ride.sword, from.add(0, .8, 0).add(way.clone().multiply(left)), way, 3);
        }
        List<V> landed = new ArrayList<>();
        for (int i = 0; i < ride.train.size(); i++) {
            Arm arm = ride.train.get(i);
            if (arm.gone != Long.MAX_VALUE) continue;
            // All around, so that the way home leads through whoever comes near.
            Vector out = vector(VfxMath.polar(1, i * Math.PI * 2 / ride.train.size() + .4, 0));
            Location spot = targeting.ground(source.getLocation().add(out.clone().multiply(1.9)), 1, 12), land = spot != null && !targeting.protectedAt(spot) ? spot : targeting.ground(source.getLocation(), 1, 12);
            if (land == null || targeting.protectedAt(land)) { leave(arm); continue; }
            arm.play(toss(arm.kind, arm.pose(now()), rest(arm.kind, v(land), v(out), arm.kind == Kind.SHIELD ? .9 : 1), 9 + i, 1.6, V.UP.cross(v(out)), 1), now());
            landed.add(v(land));
            later(cast, 10 + i, () -> plant(arm, land));
        }
        if (!landed.isEmpty()) later(cast, 10, () -> show(cast, source.getLocation(), new Vector(0, 0, 1), new Settling(landed)));
    }
    private void loose(Ride ride, Location from, Vector way) {
        Cast cast = ride.cast; Player source = cast.source;
        Anchor board = ride.board; Arm sword = ride.sword;
        sword.play(Soar.loose(board).from(sword.pose(now()), 3), now());
        board.value = 0;
        launch(shoot(cast, from, way.clone().multiply(LOOSE)).thickness(.8).life(12).onStep(flying -> board.move(v(flying.at())).turn(v(flying.velocity()))).onHit((flying, met) -> {
            board.move(v(flying.at())).end();
            cut(cast, ride.strikes, met, ride.force * (1 - BRUSH), v(way));
            shove(cast, met, source.getLocation(), .35, .2);
            Location land = beyond(source, met, Math.max(.8, APART - level(source, met.getLocation())));
            if (land == null) leave(sword); else stick(cast, sword, land, way, 5);
            return true;
        }).onWall(at -> { board.end(); stick(cast, sword, apart(source, at), way, 2); }).onEnd(at -> { board.end(); drop(cast, sword, apart(source, at), way); }));
    }
    /** A shot straight down would leave the sword before the eyes of its owner. */
    private Location apart(Player source, Location at) {
        if (level(source, at) >= APART - .6) return at;
        Location aside = targeting.ground(source.getLocation().add(Targeting.flat(source).rotateAroundY(-.9).multiply(APART)), 1, 12);
        return aside == null || !targeting.clear(source.getLocation().add(0, .5, 0), aside.clone().add(0, .5, 0)) ? at : aside;
    }
    private static double level(Player source, Location at) { return at.toVector().subtract(source.getLocation().toVector()).setY(0).length(); }
    /** Gives back what was lent. */
    private void dismount(Ride ride) {
        ride.over = true;
        rides.remove(ride.cast.source.getUniqueId(), ride);
        close(ride.cast);
        hub.flight().end(ride.cast.source, ride.cast.skill);
    }
    private void breakOff(Ride ride) { dismount(ride); ride.board.end(); leave(ride.sword); ride.train.forEach(this::leave); }
    @Override public void crouched(Player source, boolean down) { if (down) stepOff(source); }

    // ---- old skills played another way

    /** While the spear stands its owner may leap to it. The offer ends when the next spear is ready, or its key would do the wrong thing. */
    void offerLeap(Cast cast, Arm arm, double force, int age) {
        Player source = cast.source;
        if (!knows(source, "weapon_spear_leap") || arm.item == null) return;
        double open = 20 * Math.min(passive(source, "weapon_spear_leap", "seconds", 0), cast.talent.cooldown() * hub.cooling(source, cast.talent)) - age;
        if (open >= 1) offerLeap(cast, arm, force, now() + (long) open);
    }
    private void offerLeap(Cast cast, Arm arm, double force, long until) { again(cast, (int) (until - now()), () -> leap(cast, arm, force, until)); }
    private void leap(Cast cast, Arm arm, double force, long until) {
        Player source = cast.source;
        if (arm.item == null || arm.item.gone()) return;
        Location spear = arm.item.at, feet = source.getLocation();
        Vector way = toward(source, v(spear));
        Location stand = targeting.landing(source, spear.clone().subtract(way.clone().multiply(1.1)).add(new Vector(way.getZ(), 0, -way.getX()).multiply(.8)));
        if (stand == null || !targeting.clear(source.getEyeLocation(), stand.clone().add(0, 1.2, 0))) { refuse(source, "槍旁邊沒有落腳的地方。"); offerLeap(cast, arm, force, until); return; }
        stepOff(source);
        Armoury own = armoury(source);
        double radius = passive(source, "weapon_spear_leap", "radius", 2.5), k = force * passive(source, "weapon_spear_leap", "share", 0);
        Frame frame = facing(feet, way); V landing = frame.local(v(stand));
        int ticks = Math.clamp((int) Math.round(landing.length() / 1.3), 4, 10);
        arm.busy = now() + ticks + Twirl.TICKS + Twirl.BACK + 5;
        show(cast, feet, way, new Vault(landing, ticks));
        every(cast, 1, 1, ticks + 1, i -> {
            source.setFallDistance(0);
            if (i == ticks) { source.setVelocity(new Vector()); return; }
            V next = frame.point(Vault.arc(landing, (i + 1.0) / ticks));
            Vector step = vector(next).subtract(source.getLocation().toVector());
            source.setVelocity(step.length() > 2.4 ? step.normalize().multiply(2.4) : step);
        });
        later(cast, ticks + 1, () -> {
            if (arm.item == null || arm.item.gone()) return;
            Vector facing = Targeting.flat(source);
            Motion whirl = Twirl.motion(own.body, Math.atan2(facing.getX(), facing.getZ()), radius);
            // It ends up beside the way ahead and leans away from its owner.
            Vector aside = facing.clone().multiply(1.9).add(new Vector(-facing.getZ(), 0, facing.getX()).multiply(1.1));
            Location spot = targeting.ground(source.getLocation().add(aside), 1, 3), back = spot != null && !targeting.protectedAt(spot) && targeting.clear(source.getEyeLocation(), spot.clone().add(0, .6, 0)) ? spot : arm.item.at.clone();
            arm.item.at.set(back.getX(), back.getY(), back.getZ());
            Strikes strikes = new Strikes(true);
            arm.detail = Detail.WHOLE;
            arm.play(Twirl.whole(whirl, rest(arm.kind, v(back), v(aside).mul(-1).unit(), 1)).from(arm.pose(now()), 2), now());
            stage(cast, own, new Twirl(own.body, whirl, strikes, tint(source)), VisualStage.SKILL);
            Set<UUID> met = new HashSet<>();
            double start = Math.atan2(facing.getX(), facing.getZ());
            // Each is hit when the point comes by, on the first round.
            every(cast, 2, 1, Twirl.TICKS - 1, i -> {
                for (LivingEntity target : targeting.around(source, source.getLocation(), radius, 2.2)) {
                    Vector to = target.getLocation().toVector().subtract(source.getLocation().toVector());
                    double behind = ((Math.atan2(to.getX(), to.getZ()) - start) % (Math.PI * 2) + Math.PI * 2) % (Math.PI * 2);
                    if (behind > Twirl.turned(i + 2) || !met.add(target.getUniqueId())) continue;
                    cut(cast, strikes, target, met.size() == 1 ? k : k * SECONDARY, VfxMath.polar(1, start + behind + Math.PI / 2, 0));
                    shove(cast, target, source.getLocation(), .35, .15);
                }
            });
            later(cast, Twirl.TICKS + Twirl.BACK, () -> { if (arm.item != null) arm.detail = Detail.STANDING; });
        });
    }
    /** The shield leaves the ground and goes from enemy to enemy, each once. Then it stands behind the last one. */
    void bounce(Cast cast, Arm arm, Location from, double force, Set<UUID> met) {
        Player source = cast.source;
        LivingEntity next = met.size() >= passive(source, "weapon_shield_bounce", "times", 0) ? null
                : targeting.around(source, from, passive(source, "weapon_shield_bounce", "reach", 0), 4).stream().filter(target -> !met.contains(target.getUniqueId())).findFirst().orElse(null);
        if (next == null) {
            if (met.isEmpty()) { plant(arm, from); return; }
            Location land = targeting.ground(from, 1, 4), foot = land == null || targeting.protectedAt(land) ? source.getLocation() : land;
            V way = v(toward(source, v(foot)));
            arm.play(toss(arm.kind, arm.pose(now()), rest(arm.kind, v(foot), way, .9), 8, 1.6, V.UP.cross(way), 1), now());
            later(cast, 9, () -> { show(cast, foot, vector(way), new Landing(1.2, new Strikes(true))); plant(arm, foot); });
            return;
        }
        met.add(next.getUniqueId());
        Anchor mark = chest(cast, next);
        Motion leg = Rebound.motion(arm.pose(now()), mark, met.size());
        Strikes strikes = new Strikes(true);
        V start = arm.pose(now()).at(), way = mark.at().sub(start);
        arm.play(leg, now());
        Armoury own = armoury(source);
        stage(cast, own, new Rebound(own.body, leg, mark, met.size(), strikes, tint(source)), VisualStage.SKILL);
        later(cast, Rebound.TICKS + 1, () -> {
            if (targeting.enemy(source, next)) {
                cut(cast, strikes, next, force * passive(source, "weapon_shield_bounce", "share", 0), way);
                controls.push(next, vector(new V(way.x(), 0, way.z()).unit().mul(.4)).setY(.22));
            }
            bounce(cast, arm, place(source, mark.at()).subtract(0, .5, 0), force, met);
        });
    }
    /** Crouching lets the blades out, standing up draws them in. */
    void reach(Player source, Reel reel) {
        boolean wide = source.isSneaking();
        reel.step(Whirl.TURN * (wide ? .9 : 1 + passive(source, "weapon_twin_reach", "faster", 0)), passive(source, "weapon_twin_reach", wide ? "wide" : "tight", 3));
    }

    // ---- what happens by itself

    @Override public String gauge(Player player) {
        Ride ride = rides.get(player.getUniqueId());
        Loan loan = loans.get(player.getUniqueId());
        String flying = ride == null ? null : "§b御劍", lent = loan == null ? null : "§6借" + name(loan.kind) + " §f" + loan.left + " 下";
        return flying == null ? lent : lent == null ? flying : flying + " " + lent;
    }
    @Override protected void onTick(long now) {
        for (Ride ride : List.copyOf(rides.values())) if (!alive(ride.cast)) breakOff(ride);
        for (Loan loan : List.copyOf(loans.values())) if (!alive(loan.cast) || loan.until <= now) { loans.remove(loan.cast.source.getUniqueId()); end(loan); }
    }
    @Override protected void onCancel(Player player) {
        Ride ride = rides.get(player.getUniqueId()); if (ride != null) breakOff(ride);
        Loan loan = loans.remove(player.getUniqueId()); if (loan != null) end(loan);
        latest.remove(player.getUniqueId());
    }
    @Override protected void onClear() { List.copyOf(rides.values()).forEach(this::breakOff); loans.values().forEach(this::end); loans.clear(); latest.clear(); }
}
