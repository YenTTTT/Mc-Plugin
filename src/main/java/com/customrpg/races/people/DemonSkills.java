package com.customrpg.races.people;

import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.util.Vector;

import java.util.*;

/** Hands off. */
final class DemonSkills extends RaceRuntime {
    private static final Vector PLAIN = new Vector(0, 0, 1);
    /** The ring and the line together give one enemy this much of the power at most. The line burns this far to both sides. */
    private static final double BOTH = 1.25, BESIDE = 1.1;
    /** Whoever comes out at once gets this share of the power, and the rest of it with the time. */
    private static final double AT_ONCE = .4;
    /** The host strikes for the first time after so many ticks, and then again after so many. */
    private static final int FIRST_BLOW = 10, NEXT_BLOW = 14;

    private static final class Circle {
        final Boon boon; final FireLine line = new FireLine(); final Anchor anchor; final long runs; final Map<UUID, Double> got = new HashMap<>(); boolean ringed, spent;
        Circle(Boon boon, Anchor anchor, long runs) { this.boon = boon; this.anchor = anchor; this.runs = runs; }
    }
    private static final class Host {
        final Boon boon; final LivingEntity body, before; final Anchor mask; final long since; final int ticks;
        /** Too large, or a mind of its own: the demon only clings to it. */
        final boolean heavy; LivingEntity prey; boolean left;
        Host(Boon boon, LivingEntity body, boolean heavy, Anchor mask, long since, int ticks) {
            this.boon = boon; this.body = body; this.heavy = heavy; this.mask = mask; this.since = since; this.ticks = ticks;
            before = !heavy && body instanceof Mob mob ? mob.getTarget() : null;
        }
    }
    /** For every demon the enemies that have burnt their hands on him, and when they can do so again. */
    private final Map<UUID, Map<UUID, Long>> burnt = new HashMap<>();
    private final Map<UUID, Circle> circles = new HashMap<>();
    private final Map<UUID, Host> hosts = new HashMap<>();

    DemonSkills(TalentRuntimes hub) {
        super(hub, "demon");
        trait().value("burn", 0, 5).value("pause", 1, 20).value("cool", 0, .9);
        active("demon_burst", this::burst).value("radius", 3, 8).value("burn", 0, 10);
        active("demon_circle", this::circle).value("seconds", 2, 8).value("speed", 0, .6).value("line", 0, 1);
        active("demon_possess", this::possess).value("range", 4, 20).value("seconds", 1, 4).value("blow", 0, .3).value("splash", 0, .5);
    }
    @Override protected Timeline scene(String skill) { return DemonVfx.scene(skill); }

    private boolean burst(Cast cast) {
        if (peaceful(cast)) return false;
        double radius = cast.value("radius"); Set<UUID> struck = new HashSet<>();
        show(cast, new DemonVfx.Horns(radius));
        // Each ring hits whom the rings before it did not reach.
        for (int ring = 1; ring <= DemonVfx.Horns.RINGS; ring++) {
            double reach = radius * ring / DemonVfx.Horns.RINGS;
            later(cast, DemonVfx.Horns.FIRST + (ring - 1) * DemonVfx.Horns.NEXT, () -> {
                for (LivingEntity target : targeting.around(cast.source, cast.origin, reach, 3)) {
                    if (!struck.add(target.getUniqueId())) continue;
                    hit(cast, target, cast.power() * (struck.size() == 1 ? 1 : SECONDARY));
                    burn(cast, target, cast.ticks("burn"));
                    controls.push(target, new Vector(0, .32, 0));
                }
            });
        }
        return true;
    }

    // ---- the trait: whoever touches him burns his hands, and fire is an old friend

    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        super.mitigate(event, victim, attacker, baseline);
        Host host = hosts.get(victim.getUniqueId());
        if (host != null && event.getCause() != DamageCause.VOID && (host.heavy ? attacker != null && attacker.equals(host.body) && !(attacker instanceof Player) : true)) { avert(event); return; }
        Talent trait = trait(victim);
        if (trait == null || event.isCancelled()) return;
        if (attacker == null ? hot(event.getCause()) : SkillDamageGuard.isFireTick(attacker)) TalentMitigation.reduce(event, trait.value("cool", 1));
        else if (attacker != null && event instanceof EntityDamageByEntityEvent blow && blow.getDamager().equals(attacker) && !lingering(event, attacker) && !SkillDamageGuard.isSkillDamage(attacker)) touched(event, victim, attacker, trait);
    }
    private static boolean hot(DamageCause cause) { return cause != null && switch (cause) { case FIRE, FIRE_TICK, LAVA, HOT_FLOOR, CAMPFIRE -> true; default -> false; }; }
    private void touched(EntityDamageEvent event, Player demon, LivingEntity attacker, Talent trait) {
        Map<UUID, Long> own = burnt.computeIfAbsent(demon.getUniqueId(), id -> new HashMap<>());
        if (own.getOrDefault(attacker.getUniqueId(), 0L) > now() || !targeting.enemy(demon, attacker)) return;
        own.put(attacker.getUniqueId(), now() + Math.round(trait.value("pause", 1) * 20));
        Cast cast = trigger(demon, trait);
        // Not inside the blow, which something else may still stop.
        later(cast, 1, () -> {
            if (event.isCancelled() || attacker.isDead()) { own.remove(attacker.getUniqueId()); return; }
            burn(cast, attacker, cast.ticks("burn"));
            show(cast, Targeting.chest(attacker), demon.getLocation().toVector().subtract(attacker.getLocation().toVector()).setY(0), new DemonVfx.Palm(follow(cast, attacker, attacker.getHeight() * .55), attacker.getWidth() / 2));
        });
    }

    // ---- a ring of fire, drawn by running

    private boolean circle(Cast cast) {
        Player demon = cast.source; int ticks = cast.ticks("seconds");
        // A ring that closes at the last moment still needs its time to fill.
        Boon boon = lend(cast, ticks + DemonVfx.Ring.FILL + 2); Circle circle = new Circle(boon, new Anchor(v(demon.getLocation())), now() + ticks);
        circles.put(demon.getUniqueId(), circle);
        boon.end = () -> { circles.remove(demon.getUniqueId(), circle); circle.anchor.end(); hub.physique().giveBack(demon, cast.skill); };
        speed(cast, demon, cast.value("speed"), ticks);
        show(cast, demon.getLocation(), PLAIN, new DemonVfx.Line(circle.anchor, circle.line, ticks + DemonVfx.Ring.FILL + 10));
        again(cast, ticks, () -> flare(circle));
        return true;
    }
    private void draw(Circle circle) {
        Player demon = circle.boon.cast.source; Location ground = circle.spent || now() >= circle.runs ? null : targeting.ground(demon.getLocation(), 1, 3);
        if (circle.runs == now()) circle.anchor.end();
        if (ground == null || !circle.line.add(v(ground)) || circle.ringed) return;
        List<V> ring = circle.line.ring();
        if (ring != null) { circle.line.clear(); circle.line.add(v(ground)); close(circle, ring); }
    }
    /** Everything inside goes up. A ring with nobody in it was practice, and he may draw another. */
    private void close(Circle circle, List<V> ring) {
        Cast cast = circle.boon.cast; V middle = FireLine.middle(ring);
        Location heart = new Location(cast.origin.getWorld(), middle.x(), middle.y(), middle.z());
        show(cast, heart, PLAIN, new DemonVfx.Ring(ring.stream().map(point -> point.sub(middle)).toList()));
        later(cast, DemonVfx.Ring.FILL, () -> {
            List<LivingEntity> inside = near(cast.source, ring, target -> FireLine.inside(ring, v(target.getLocation()), target.getWidth() / 2), middle);
            circle.ringed |= !inside.isEmpty();
            for (LivingEntity target : inside) { scorch(circle, target, target == inside.getFirst() ? 1 : SECONDARY); controls.push(target, new Vector(0, .42, 0)); }
        });
    }
    /** The line itself burns up, and with it the skill. */
    private void flare(Circle circle) {
        Cast cast = circle.boon.cast; Player demon = cast.source; List<V> line = List.copyOf(circle.line.points()); V from = v(demon.getLocation());
        circle.spent = true; circle.anchor.end();
        show(cast, demon.getLocation(), PLAIN, new DemonVfx.Flare(line.stream().map(point -> point.sub(from)).toList()));
        later(cast, DemonVfx.Flare.HIT, () -> {
            List<LivingEntity> beside = near(demon, line, target -> FireLine.distance(line, v(target.getLocation())) <= BESIDE + target.getWidth() / 2, from);
            for (LivingEntity target : beside) scorch(circle, target, cast.value("line") / cast.power() * (target == beside.getFirst() ? 1 : SECONDARY));
        });
        later(cast, DemonVfx.Ring.FILL + 1, () -> end(circle.boon));
    }
    private void scorch(Circle circle, LivingEntity target, double share) {
        double had = circle.got.getOrDefault(target.getUniqueId(), 0.0), more = Math.min(share, BOTH - had);
        if (more > 0 && hit(circle.boon.cast, target, circle.boon.cast.power() * more)) circle.got.put(target.getUniqueId(), had + more);
    }
    /** Enemies around a line that some part of it can see, those nearest to a place first. */
    private List<LivingEntity> near(Player demon, List<V> line, java.util.function.Predicate<LivingEntity> met, V place) {
        if (line.isEmpty()) return List.of();
        var world = demon.getWorld(); V middle = FireLine.middle(line); double reach = 0;
        for (V point : line) reach = Math.max(reach, FireLine.flat(middle, point));
        List<LivingEntity> found = new ArrayList<>();
        for (Entity entity : world.getNearbyEntities(new Location(world, middle.x(), middle.y(), middle.z()), reach + 2, 4, reach + 2)) {
            if (!(entity instanceof LivingEntity target) || !targeting.enemy(demon, target) || !met.test(target)) continue;
            V at = v(target.getLocation()); V next = line.stream().min(Comparator.comparingDouble(point -> FireLine.flat(point, at))).orElseThrow();
            if (Math.abs(at.y() - next.y()) <= 3 && targeting.clear(new Location(world, next.x(), next.y() + .7, next.z()), Targeting.chest(target))) found.add(target);
        }
        found.sort(Comparator.comparingDouble(target -> FireLine.flat(v(target.getLocation()), place)));
        return found.size() > Targeting.MAX_TARGETS ? found.subList(0, Targeting.MAX_TARGETS) : found;
    }

    // ---- somebody else's skin

    private boolean possess(Cast cast) {
        if (peaceful(cast)) return false;
        Player demon = cast.source; LivingEntity body = targeting.aim(demon, cast.value("range"));
        if (body == null) return noTarget(demon);
        int ticks = cast.ticks("seconds"); boolean heavy = controls.boss(body) || !(body instanceof Mob) || Summons.is(body);
        Location from = demon.getLocation(), in = entrance(demon, body);
        Boon boon = lend(cast, ticks + 2); Host host = new Host(boon, body, heavy, follow(cast, body, 0), now(), ticks);
        hosts.put(demon.getUniqueId(), host);
        boon.end = () -> release(host);
        show(cast, from, PLAIN, new DemonVfx.Slip(v(Targeting.chest(body)).sub(v(from))));
        if (in != null) blink(cast, in);
        hub.flight().lend(demon, cast.skill);
        // Whoever has no hands cannot strike with them.
        if (!heavy) { boon.melee = boon.shots = 0; hub.stealth().hide(demon, ticks + 5, () -> burstOut(host)); }
        show(cast, body.getLocation(), body.getLocation().getDirection().setY(0), new DemonVfx.Horned(host.mask, body.getWidth(), body.getHeight(), ticks));
        again(cast, ticks, () -> burstOut(host));
        later(cast, ticks, () -> burstOut(host));
        return true;
    }
    /** A free place from which one looks over the shoulder of this body, or null when he is near enough or there is none. */
    private Location entrance(Player demon, LivingEntity body) {
        Location at = body.getLocation(); double away = body.getWidth() / 2 + 1.1;
        if (demon.getLocation().distance(at) <= away + 1.2) return null;
        for (double turn : new double[]{0, .8, -.8, 1.6, -1.6, 2.4, -2.4, Math.PI}) {
            Location wanted = at.clone().subtract(Targeting.flat(demon).rotateAroundY(turn).multiply(away)), found = targeting.landing(demon, wanted);
            if (found != null && targeting.clear(Targeting.chest(body), found.clone().add(0, 1, 0))) return found;
        }
        return null;
    }
    private void ride(Host host) {
        Player demon = host.boon.cast.source; LivingEntity body = host.body; int age = (int) (now() - host.since);
        if (body.isDead() || !body.isValid() || !body.getWorld().equals(demon.getWorld())) { burstOut(host); return; }
        // He floats after his host and looks over its shoulder. His own body still stops at walls, so he cannot end up in one.
        Location at = body.getLocation(), goal = at.clone().subtract(Targeting.flat(demon).multiply(body.getWidth() / 2 + (host.heavy ? .55 : 1.1))).add(0, body.getHeight() * (host.heavy ? .55 : .4), 0);
        Vector way = goal.toVector().subtract(demon.getLocation().toVector()).multiply(.45);
        if (way.length() > 1) way.normalize();
        demon.setVelocity(way); demon.setFallDistance(0);
        host.mask.turn(v(at.getDirection().setY(0))); host.mask.value = Math.min(1, age / (double) host.ticks);
        if (host.heavy || !(body instanceof Mob mob)) return;
        if (mob.getTarget() != null) mob.setTarget(null);
        if (age % 5 == 0) {
            host.prey = targeting.around(demon, at, 8, 4).stream().filter(other -> !other.equals(body)).min(Comparator.comparingDouble(other -> demon.getEyeLocation().getDirection().angle(Targeting.chest(other).toVector().subtract(demon.getEyeLocation().toVector())))).orElse(null);
            if (host.prey == null) mob.getPathfinder().stopPathfinding(); else mob.getPathfinder().moveTo(host.prey, 1.35);
        }
        if (host.prey == null || age < FIRST_BLOW || (age - FIRST_BLOW) % NEXT_BLOW != 0 || !targeting.enemy(demon, host.prey) || host.prey.getLocation().distance(at) > 2.4 + (body.getWidth() + host.prey.getWidth()) / 2) return;
        mob.lookAt(host.prey); mob.swingMainHand();
        show(host.boon.cast, Targeting.chest(host.prey), host.prey.getLocation().toVector().subtract(at.toVector()).setY(0), new DemonVfx.Claws());
        hit(host.boon.cast, host.prey, host.boon.cast.value("blow"));
    }
    private void burstOut(Host host) {
        if (host.left || hosts.get(host.boon.cast.source.getUniqueId()) != host) return;
        host.left = true;
        Cast cast = host.boon.cast; Player demon = cast.source; double k = cast.power() * (AT_ONCE + (1 - AT_ONCE) * Math.min(1, (now() - host.since) / (double) host.ticks));
        Location at = host.body.getLocation();
        show(cast, at.clone().add(0, host.body.getHeight() * .55, 0), Targeting.flat(demon).multiply(-1), new DemonVfx.Burst(host.body.getWidth()));
        hit(cast, host.body, k);
        for (LivingEntity other : targeting.around(demon, at, DemonVfx.Burst.REACH, 3)) if (!other.equals(host.body)) hit(cast, other, k * cast.value("splash"));
        demon.setVelocity(Targeting.flat(demon).multiply(-.45).setY(.3));
        end(host.boon);
    }
    /** Everybody gets back what is his: the demon his body, the monster its mind. */
    private void release(Host host) {
        Player demon = host.boon.cast.source;
        hosts.remove(demon.getUniqueId(), host); host.left = true; host.mask.end(); hub.flight().end(demon, host.boon.cast.skill);
        if (!host.heavy) hub.stealth().reveal(demon);
        if (host.heavy || !(host.body instanceof Mob mob) || mob.isDead() || !mob.isValid()) return;
        mob.getPathfinder().stopPathfinding();
        LivingEntity before = host.before;
        if (before != null && !before.isDead() && before.isValid() && before.getWorld().equals(mob.getWorld()) && hub.taunts().bait(mob) == null) mob.setTarget(before);
    }

    @Override protected void onTick(long now) {
        super.onTick(now);
        for (Circle circle : List.copyOf(circles.values())) draw(circle);
        for (Host host : List.copyOf(hosts.values())) ride(host);
        if (now % 200 == 0) { burnt.values().forEach(own -> own.values().removeIf(until -> until <= now)); burnt.values().removeIf(Map::isEmpty); }
    }
    @Override protected void onCancel(Player player) { super.onCancel(player); burnt.remove(player.getUniqueId()); }
    @Override protected void onForget(LivingEntity target) { super.onForget(target); burnt.values().forEach(own -> own.remove(target.getUniqueId())); }
    @Override protected void onClear() { super.onClear(); burnt.clear(); }
}
