package com.customrpg.talents.series.beast;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.runtime.Summons.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.*;

/** The animals that help for a moment: meat for the hungry, a python in the grass, and a boar to ride on. */
abstract class Wilds extends SeriesRuntime {
    private static final String BOAR = "boar";

    /** A monster that smells the meat, and whom it was after before. */
    private record Guest(Mob monster, LivingEntity before, Placed.Item<Meal> meal) {}
    private static final class Meal { boolean sprung; int eaten; }
    /** A boar and its rider, from the whistle until it is back in the grass. */
    private static final class Ride {
        final Cast cast; final Summon boar; final double size; final Anchor anchor;
        final Map<UUID, Long> met = new HashMap<>();
        Vector heading; Location last;
        /** Where the rider could get off last. */
        Location safe;
        boolean mounted, charging; int waited, stuck; long until; double left;
        Ride(Cast cast, Summon boar, double size, Vector heading, Location safe) {
            this.cast = cast; this.boar = boar; this.size = size; this.heading = heading; this.safe = safe;
            last = boar.body.getLocation(); anchor = new Anchor(v(last)).turn(v(heading));
        }
    }
    private final Placed<Meal> meals = this.<Meal>placed().onTick(this::serve);
    private final Map<UUID, Guest> guests = new HashMap<>();
    private final Map<UUID, Ride> rides = new HashMap<>();

    Wilds(TalentRuntimes hub) {
        super(hub, TalentBranch.BEAST);
        active("beast_bait", this::bait).value("range", 6, 20).value("smell", 3, 12).value("stay", 2, 10).value("blood", 0, 5);
        active("beast_python", this::python).value("range", 6, 20).value("hold", 1, 2.5).value("next", 0, 12);
        active("beast_boar", this::boar).value("ride", 2, 10).value("speed", 0, 1).value("charge", 4, 16);
    }

    // ---- the pack, which the series leads

    abstract LivingEntity prey(Player leader);
    abstract void track(Player leader, LivingEntity target);
    abstract void stain(Player leader, LivingEntity target, int amount);
    abstract boolean within(Player leader, LivingEntity target, double range);
    abstract List<Summon> wolves(Player leader, LivingEntity near);
    /** The small signs of bites and blows make room for something great. */
    abstract void hush(Player leader, int ticks);
    static void spring(LivingEntity body, LivingEntity target) {
        Vector way = target.getLocation().toVector().subtract(body.getLocation().toVector()).setY(0);
        double far = way.length();
        if (far > .5) body.setVelocity(way.multiply(Math.min(1.1, far * .14) / far).setY(.36));
    }
    /** The place and direction an effect is shown with, for effects that look for their anchors in the world. */
    static VfxMath.Frame space(Location at, Vector direction) { return VfxMath.Frame.facing(v(at), v(direction), 0); }

    // ---- 誘餌

    /** How long the pack waits for somebody to come before it takes whoever only looks, for guests on their way, and until the first one has its mouth full; then the time between two bites. */
    private static final int LOOKS = 18, PATIENCE = 50, FIRST = 7, CHEW = 11;
    private static final double TABLE = 1.5, NEIGHBOUR = .4;

    private boolean bait(Cast cast) {
        Player source = cast.source;
        Location goal = targeting.aimGround(source, cast.value("range"));
        if (goal == null) return noGround(source);
        Vector ahead = Targeting.flat(source);
        int stay = cast.ticks("stay");
        var meal = meals.add(cast, goal, new Meal(), 1, WildVfx.Feast.FLIGHT + stay);
        // From the hip, so that it does not fly through the view.
        V hand = space(goal, ahead).local(v(source.getEyeLocation().add(ahead.clone().multiply(.9)).add(new Vector(-ahead.getZ(), 0, ahead.getX()).multiply(.75)).subtract(0, .9, 0)));
        show(cast, goal, ahead, new WildVfx.Feast(meal.anchor, hand, stay));
        return true;
    }
    /** One tick of a meal: whoever smells it comes, whoever arrives eats, and the pack waits for the first of them. */
    private void serve(Placed.Item<Meal> meal) {
        Player leader = meal.owner(); Meal data = meal.data;
        int age = (int) (now() - meal.born) - WildVfx.Feast.FLIGHT;
        if (age < 0) return;
        LivingEntity boss = null, first = null, nearest = null;
        for (LivingEntity target : targeting.around(leader, meal.at, meal.cast.value("smell"), 4)) {
            if (!(target instanceof Mob monster)) continue;
            if (controls.boss(monster)) {
                if (boss == null || target.equals(prey(leader))) boss = target;
                if (age < 2 * LOOKS && age % 4 == 0) monster.lookAt(meal.at);
                continue;
            }
            if (hub.taunts().scared(monster)) continue;
            // A player who calls it is heard over any meal.
            if (hub.taunts().bait(monster) instanceof Player) { guests.remove(monster.getUniqueId()); continue; }
            Guest guest = guests.computeIfAbsent(monster.getUniqueId(), id -> new Guest(monster, monster.getTarget(), meal));
            if (guest.meal != meal) continue;
            // Every wound and every wolf turns it back, so it has to be reminded.
            if (monster.getTarget() != null) monster.setTarget(null);
            if (nearest == null) nearest = target;
            if (target.getLocation().distance(meal.at) > TABLE + target.getWidth() / 2) {
                if (age % 5 == 0) monster.getPathfinder().moveTo(meal.at, 1.25);
                continue;
            }
            monster.getPathfinder().stopPathfinding(); monster.lookAt(meal.at);
            if (first == null || target.equals(prey(leader))) first = target;
        }
        if (first != null && data.eaten++ % CHEW == 0) meal.anchor.phase++;
        if (data.sprung) return;
        LivingEntity chosen = nearest == null ? age >= LOOKS ? boss : null : data.eaten > FIRST && first != null ? first : age >= PATIENCE ? nearest : null;
        if (chosen == null) return;
        data.sprung = true; meal.anchor.value = 1;
        ambush(meal, chosen);
    }
    private void ambush(Placed.Item<Meal> meal, LivingEntity victim) {
        Cast cast = meal.cast; Player leader = cast.source;
        track(leader, victim); hush(leader, BeastVfx.Leap.STRIKE + 4);
        List<Summon> wolves = wolves(leader, victim);
        show(cast, victim.getLocation(), Targeting.flat(leader), new BeastVfx.Leap(follow(cast, victim, 0), Math.max(1, 3 - wolves.size()), victim.getHeight(), victim.getWidth()));
        later(cast, 4, () -> wolves.forEach(wolf -> spring(wolf.body, victim)));
        later(cast, BeastVfx.Leap.STRIKE, () -> {
            if (hit(cast, victim, cast.power())) stain(leader, victim, cast.count("blood"));
            for (LivingEntity other : targeting.around(leader, meal.at, TABLE + .5, 2.5)) if (!other.equals(victim)) hit(cast, other, cast.power() * NEIGHBOUR);
        });
    }
    /** Whoever has eaten remembers whom it was after. */
    private void clear(boolean all) {
        guests.values().removeIf(guest -> {
            if (!all && !guest.meal.gone()) return false;
            Mob monster = guest.monster;
            if (monster.isDead() || !monster.isValid()) return true;
            monster.getPathfinder().stopPathfinding();
            LivingEntity before = guest.before;
            if (monster.getTarget() == null && !hub.taunts().scared(monster) && before != null && !before.isDead() && before.isValid() && before.getWorld().equals(monster.getWorld())) monster.setTarget(before);
            return true;
        });
    }
    @Override public boolean overlooked(LivingEntity monster, Player prey) { Guest guest = guests.get(monster.getUniqueId()); return guest != null && !guest.meal.gone(); }

    // ---- 巨蟒纏身

    static final int SQUEEZES = 4;

    private boolean python(Cast cast) {
        Player source = cast.source;
        double range = cast.value("range");
        LivingEntity marked = prey(source), victim = marked != null && within(source, marked, range) ? marked : targeting.aim(source, range);
        if (victim == null) return noTarget(source);
        Vector ahead = Targeting.flat(source), side = new Vector(ahead.getZ(), 0, -ahead.getX()).multiply(cast.seed % 2 == 0 ? 1.3 : -1.3);
        glide(cast, source.getLocation().add(ahead.multiply(.9)).add(side), victim, SQUEEZES);
        return true;
    }
    /** From a place in the grass to a victim, and around it. What is left of the squeezes goes on to the next one if it dies. */
    private void glide(Cast cast, Location from, LivingEntity victim, int squeezes) {
        Player source = cast.source;
        int beat = Math.max(4, cast.ticks("hold") / SQUEEZES), way = WildVfx.Python.way(from.distance(victim.getLocation()));
        Vector ahead = victim.getLocation().toVector().subtract(from.toVector()).setY(0);
        if (ahead.lengthSquared() < .01) ahead = Targeting.flat(source);
        Anchor anchor = follow(cast, victim, 0);
        show(cast, victim.getLocation(), ahead, new WildVfx.Python(space(victim.getLocation(), ahead), anchor, v(from), way, squeezes * beat, victim.getHeight(), victim.getWidth()));
        boolean[] over = {false};
        later(cast, way, () -> {
            if (!targeting.enemy(source, victim)) return;
            track(source, victim); controls.root(source, victim, squeezes * beat);
        });
        every(cast, way + 1, 1, squeezes * beat, i -> {
            if (over[0]) return;
            if (!targeting.enemy(source, victim)) {
                over[0] = true; anchor.end();
                Location at = victim.getLocation();
                LivingEntity next = targeting.around(source, at, cast.value("next"), 4).stream().filter(other -> !other.equals(victim)).findFirst().orElse(null);
                if (next != null) glide(cast, at, next, squeezes - i / beat);
                return;
            }
            if ((i + 1) % beat != 0) return;
            anchor.phase++;
            if (hit(cast, victim, cast.power() / SQUEEZES)) stain(source, victim, 1);
        });
    }

    // ---- 騎野豬

    /** Shares of the power: running somebody over, and the last charge. */
    static final double TRAMPLE = .14, CHARGE = .55;
    static final int WHISTLE = 6, COMES = 12;
    private static final int AGAIN = 20, STUCK = 10;
    /** Blocks a tick for each point of walking speed when a player runs; the boar stays between two limits. */
    private static final double RUN = 2.159 * 1.3, SLOWEST = .3, FASTEST = .52, RUSH = .8, TURN = Math.toRadians(15);
    private static final double[] GROWN = {1.15, .85};

    private boolean boar(Cast cast) {
        Player rider = cast.source;
        if (rider.isInsideVehicle()) return refuse(rider, "你已經騎在別的東西上了。");
        if (rider.getLocation().getBlock().isLiquid()) return refuse(rider, "野豬不下水，先上岸再吹口哨。");
        double size = 0;
        for (double wanted : GROWN) if (size == 0 && roomy(rider.getLocation(), wanted)) size = wanted;
        if (size == 0) return refuse(rider, "這裡太窄，野豬擠不進來。");
        end(rides.get(rider.getUniqueId()));
        Vector ahead = Targeting.flat(rider);
        Location start = rider.getLocation(), bush = targeting.landing(rider, start.clone().subtract(ahead.clone().multiply(4)));
        if (bush != null && roomy(bush, size) && targeting.clear(start.clone().add(0, 1, 0), bush.clone().add(0, 1, 0))) start = bush;
        Location from = start; double grown = size;
        show(cast, from, ahead, new WildVfx.Whistle(grown));
        later(cast, WHISTLE, () -> {
            Nature nature = new Nature(BOAR, 1, 0, 20, 1, 1, COMES + cast.ticks("ride") + 100);
            Summon boar = hub.summons().call(cast, Hoglin.class, from, nature, body -> tame(body, grown));
            if (boar == null) return;
            Ride ride = new Ride(cast, boar, grown, ahead, rider.getLocation());
            rides.put(rider.getUniqueId(), ride);
            boar.onEnd(gone -> end(ride));
            show(cast, from, ahead, new WildVfx.Gallop(ride.anchor, grown, COMES + cast.ticks("ride") + 60));
        });
        return true;
    }
    /** The rider must fit as well. */
    private static boolean roomy(Location at, double size) {
        double wide = .7 * size;
        return !at.getWorld().hasCollisionsIn(new BoundingBox(at.getX() - wide, at.getY() + .6, at.getZ() - wide, at.getX() + wide, at.getY() + size + 1.7, at.getZ() + wide));
    }
    private static void tame(Hoglin boar, double size) {
        // In this world it would shake and turn into a zoglin, and its own brain would hunt the rider.
        boar.setImmuneToZombification(true); boar.setIsAbleToBeHunted(false); boar.setAdult(); boar.setAware(false); boar.setCollidable(false);
        set(boar, Attribute.SCALE, size); set(boar, Attribute.STEP_HEIGHT, 1.1); set(boar, Attribute.KNOCKBACK_RESISTANCE, 1);
    }
    static void set(LivingEntity body, Attribute attribute, double amount) { AttributeInstance value = body.getAttribute(attribute); if (value != null) value.setBaseValue(amount); }

    private void run(Ride ride) {
        Mob body = ride.boar.body; Player rider = ride.cast.source;
        if (ride.boar.gone() || !alive(ride.cast)) { end(ride); return; }
        Location at = body.getLocation();
        double moved = Math.hypot(at.getX() - ride.last.getX(), at.getZ() - ride.last.getZ());
        ride.last = at; body.setFallDistance(0);
        if (!ride.mounted) { come(ride, at); return; }
        if (!ride.charging) {
            rider.setFallDistance(0);
            if (!ride.boar.ridden() || ride.until <= now()) { release(ride); return; }
            ride.heading = turned(ride.heading, Targeting.flat(rider));
            if (now() % 5 == 0 && targeting.landing(rider, at) instanceof Location spot) ride.safe = spot;
        }
        // Whoever is held stays where he is, on a boar as well.
        double speed = ride.charging ? RUSH : controls.held(rider) ? 0 : pace(ride);
        ride.stuck = moved < speed * .3 ? ride.stuck + 1 : 0;
        if (at.getBlock().isLiquid() || ride.stuck > (ride.charging ? 3 : STUCK) || ride.charging && (ride.left -= moved) <= 0) { end(ride); return; }
        Vector step = ride.heading.clone().multiply(speed);
        Location next = at.clone().add(ride.heading.clone().multiply(speed + .7 * ride.size));
        boolean shut = !targeting.loaded(next) || !next.getWorld().getWorldBorder().isInside(next) || targeting.protectedAt(next)
                // A ceiling that the boar fits under, but not the rider.
                || !ride.charging && rider.collidesAt(rider.getLocation().add(step.clone().multiply(1.6)));
        push(ride, shut ? new Vector() : step);
        trample(ride, at);
    }
    private static void push(Ride ride, Vector step) {
        Mob body = ride.boar.body;
        // Only along the ground: climbing and falling stay with the game.
        body.setVelocity(step.setY(body.getVelocity().getY()));
        float yaw = (float) Math.toDegrees(Math.atan2(-ride.heading.getX(), ride.heading.getZ()));
        body.setRotation(yaw, 0); body.setBodyYaw(yaw);
        ride.anchor.move(v(body.getLocation())).turn(v(ride.heading));
    }
    private double pace(Ride ride) {
        AttributeInstance own = ride.cast.source.getAttribute(Attribute.MOVEMENT_SPEED);
        return Math.clamp((own == null ? .1 : own.getValue()) * RUN * (1 + ride.cast.value("speed")), SLOWEST, FASTEST);
    }
    private static Vector turned(Vector heading, Vector wanted) {
        double angle = Math.atan2(heading.getZ() * wanted.getX() - heading.getX() * wanted.getZ(), heading.dot(wanted));
        return heading.clone().rotateAroundY(Math.clamp(angle, -TURN, TURN)).normalize();
    }
    /** It runs up from behind and slips under the rider. */
    private void come(Ride ride, Location at) {
        Player rider = ride.cast.source;
        Vector way = rider.getLocation().toVector().subtract(at.toVector()).setY(0);
        double far = way.length();
        if (far > .8 && ride.waited++ < COMES) { ride.heading = way.multiply(1 / far); push(ride, ride.heading.clone().multiply(Math.min(.65, far))); return; }
        if (far > 2.5) {
            if (!roomy(rider.getLocation(), ride.size)) { end(ride); return; }
            ride.boar.body.teleport(rider.getLocation());
        }
        ride.mounted = true; ride.until = now() + ride.cast.ticks("ride"); ride.heading = Targeting.flat(rider); ride.anchor.value = 1;
        // Whoever cannot be carried at least sees it charge.
        if (!ride.boar.ride()) { release(ride); return; }
        again(ride.cast, ride.cast.ticks("ride"), () -> release(ride));
        push(ride, new Vector());
    }
    /** The rider jumps off, and the boar runs on alone where they looked. */
    private void release(Ride ride) {
        if (ride.charging) return;
        Player rider = ride.cast.source;
        close(ride.cast);
        ride.charging = true; ride.stuck = 0; ride.left = ride.cast.value("charge"); ride.met.clear();
        ride.heading = Targeting.flat(rider); ride.anchor.value = 2;
        dismount(ride);
        rider.setVelocity(ride.heading.clone().multiply(-.18).setY(.4));
        push(ride, ride.heading.clone().multiply(RUSH));
    }
    private void dismount(Ride ride) {
        Player rider = ride.cast.source;
        if (ride.boar.ridden()) ride.boar.body.removePassenger(rider);
        if (rider.isDead() || !rider.isOnline()) return;
        rider.setFallDistance(0);
        if (!rider.collidesAt(rider.getLocation())) return;
        Location spot = targeting.landing(rider, ride.boar.body.getLocation());
        blink(ride.cast, spot != null ? spot : ride.safe);
    }
    private void trample(Ride ride, Location at) {
        Cast cast = ride.cast; Player rider = cast.source;
        for (LivingEntity target : targeting.around(rider, at.clone().add(ride.heading.clone().multiply(.7 * ride.size)), 1.1 * ride.size, 2.5)) {
            if (ride.met.getOrDefault(target.getUniqueId(), -1L * AGAIN) > now() - AGAIN) continue;
            boolean first = ride.met.isEmpty();
            ride.met.put(target.getUniqueId(), now());
            if (!hit(cast, target, cast.power() * (ride.charging ? CHARGE * (first ? 1 : SECONDARY) : TRAMPLE))) continue;
            ride.anchor.phase++;
            Vector to = target.getLocation().toVector().subtract(at.toVector());
            double side = to.getX() * ride.heading.getZ() - to.getZ() * ride.heading.getX() >= 0 ? .6 : -.6;
            Vector aside = new Vector(ride.heading.getZ(), 0, -ride.heading.getX()).multiply(side);
            controls.push(target, aside.add(ride.heading.clone().multiply(ride.charging ? .8 : .35)).setY(.42));
            if (prey(rider) == null) track(rider, target);
            stain(rider, target, 1);
        }
    }
    /** However it ends: the rider stands somewhere, and the grass takes the boar back. */
    private void end(Ride ride) {
        if (ride == null || !rides.remove(ride.cast.source.getUniqueId(), ride)) return;
        close(ride.cast);
        if (ride.mounted && !ride.charging) dismount(ride);
        ride.anchor.end();
        if (alive(ride.cast)) show(ride.cast, ride.boar.body.getLocation(), ride.heading, new WildVfx.Gone(ride.size));
        hub.summons().dismiss(ride.boar);
    }
    /** How many seconds a rider has left, or zero. */
    final int riding(Player player) { Ride ride = rides.get(player.getUniqueId()); return ride == null || !ride.mounted || ride.charging ? 0 : (int) (ride.until - now() + 19) / 20; }
    /** Skills that throw their caster somewhere begin with a jump from the saddle. */
    final void getOff(Player player) { Ride ride = rides.get(player.getUniqueId()); if (ride != null && ride.mounted) release(ride); }

    // ---- clock

    @Override protected void onTick(long now) {
        clear(false);
        List.copyOf(rides.values()).forEach(this::run);
    }
    @Override protected void onCancel(Player player) { clear(false); end(rides.get(player.getUniqueId())); }
    @Override protected void onForget(LivingEntity target) { guests.remove(target.getUniqueId()); }
    @Override protected void onClear() { clear(true); List.copyOf(rides.values()).forEach(this::end); }
}
