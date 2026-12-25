package com.customrpg.races.people;

import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.*;
import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** First the blow, then the question. */
final class OrcSkills extends RaceRuntime {
    /** The run: ticks to lower the head, blocks a tick, the most it turns in a tick, and how long whoever carries nobody runs before he can stop. */
    static final int LOWER = 5, STUBBORN = 12; static final double PACE = .55, TURN = Math.toRadians(3.5);
    /** The blow that lifts somebody and the blow that ends the ride are worth this share each, and what stands in the way gets the other one. */
    private static final double HALF = .5, ASIDE = .25;
    /** How long somebody flies who was thrown, and how long an orc may stay outside the ring of a duel. */
    private static final int FLIGHT = 14, OUTSIDE = 20;
    private static final double RING = 6, PUSH = .35;

    /** One run with lowered head. */
    private static final class Run {
        final Cast cast; final Anchor anchor; final Set<UUID> met = new HashSet<>();
        Vector way; LivingEntity load; int falling;
        Run(Cast cast, Anchor anchor, Vector way) { this.cast = cast; this.anchor = anchor; this.way = way; }
    }
    /** Two inside a ring that stays where it is. */
    private static final class Duel {
        final Boon boon; final LivingEntity foe; final Location middle; final double radius; final Anchor ring, sign; int outside;
        Duel(Boon boon, LivingEntity foe, Location middle, double radius, Anchor sign) { this.boon = boon; this.foe = foe; this.middle = middle; this.radius = radius; ring = new Anchor(v(middle)); this.sign = sign; }
        double from(Entity who) { Location at = who.getLocation(); return Math.hypot(at.getX() - middle.getX(), at.getZ() - middle.getZ()); }
    }
    /** Whose next blow meets somebody who is still unhurt. */
    private final Map<UUID, UUID> first = new HashMap<>();
    private final Map<UUID, Run> runs = new HashMap<>();
    private final Map<UUID, Duel> duels = new HashMap<>();

    OrcSkills(TalentRuntimes hub) {
        super(hub, "orc");
        trait().value("bonus", 0, 1);
        active("orc_roar", this::roar).value("seconds", 1, 30).value("bonus", 0, .8).value("taken", 0, .5).value("radius", 2, 10).value("weaken", 0, .3).value("weak", .5, 10);
        active("orc_charge", this::charge).value("seconds", .5, 5).value("wall", 0, 1).value("stun", 0, 1.5);
        active("orc_duel", this::duel).value("seconds", 1, 20).value("range", 3, 24).value("bonus", 0, .5).value("less", 0, .6).value("heal", 0, .3).value("refund", 0, .8);
    }
    @Override protected Timeline scene(String skill) { return OrcVfx.scene(skill); }

    @Override public double factor(Player source, LivingEntity target, boolean melee) {
        double factor = super.factor(source, target, melee) * bargain(source, target); Talent trait = trait(source);
        if (trait == null || left(target) < 1) { first.remove(source.getUniqueId()); return factor; }
        first.put(source.getUniqueId(), target.getUniqueId());
        return factor * (1 + trait.value("bonus", 1));
    }
    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        super.basicHit(source, target, damage);
        Talent trait = trait(source);
        if (trait == null || !first.remove(source.getUniqueId(), target.getUniqueId())) return;
        Cast cast = trigger(source, trait);
        shove(cast, target, source.getLocation(), PUSH, .12);
        show(cast, target.getLocation().add(0, target.getHeight() * .6, 0), Targeting.flat(source), new OrcVfx.First());
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        super.mitigate(event, victim, attacker, baseline);
        Run run = runs.get(victim.getUniqueId()); Duel duel = duels.get(victim.getUniqueId());
        if (attacker == null) return;
        if (run != null && attacker.equals(run.load)) avert(event);
        if (duel == null) return;
        if (attacker.equals(duel.foe)) event.setDamage(event.getDamage() * (1 + duel.boon.cast.value("bonus"))); else TalentMitigation.reduce(event, duel.boon.cast.value("less"));
    }
    @Override protected void onTick(long now) { super.onTick(now); for (Duel duel : List.copyOf(duels.values())) watch(duel); }
    @Override protected void onForget(LivingEntity target) { super.onForget(target); for (Duel duel : List.copyOf(duels.values())) if (duel.foe.equals(target)) watch(duel); }
    @Override protected void onCancel(Player player) { super.onCancel(player); first.remove(player.getUniqueId()); Run run = runs.get(player.getUniqueId()); if (run != null) halt(run); }
    @Override protected void onClear() { super.onClear(); first.clear(); List.copyOf(runs.values()).forEach(this::halt); }

    private boolean roar(Cast cast) {
        Player orc = cast.source; Boon boon = lend(cast);
        boon.melee = 1 + cast.value("bonus"); boon.taken = 1 + cast.value("taken");
        show(cast, new OrcVfx.Roar(boon.anchor));
        show(cast, new OrcVfx.Embers(boon.anchor, cast.ticks("seconds")));
        later(cast, OrcVfx.Roar.ROAR, () -> {
            show(cast, new OrcVfx.Tusks(cast.value("radius")));
            for (LivingEntity target : targeting.around(orc, orc.getLocation(), cast.value("radius"), 4)) {
                controls.weaken(orc, target, cast.value("weaken"), cast.ticks("weak"));
                if (target instanceof Mob mob) mob.setTarget(orc);
            }
        });
        return true;
    }

    // ---- 衝撞

    private boolean charge(Cast cast) {
        if (peaceful(cast)) return false;
        Player orc = cast.source; Vector way = Targeting.flat(orc);
        if (targeting.slide(orc, way, 1) == null) return refuse(orc, "前面沒有路可以衝。");
        Anchor anchor = follow(cast, orc, 0); anchor.turn(v(way));
        Run run = new Run(cast, anchor, way); runs.put(orc.getUniqueId(), run); int ticks = cast.ticks("seconds");
        // He runs up a step of a whole block without a jump.
        hub.physique().lend(orc, cast.skill, Attribute.STEP_HEIGHT, .5, AttributeModifier.Operation.ADD_NUMBER, LOWER + ticks + 1);
        show(cast, new OrcVfx.Horns(anchor, LOWER + ticks + OrcVfx.Horns.TAIL));
        every(cast, LOWER, 1, ticks + 1, i -> { if (runs.get(orc.getUniqueId()) == run) { if (i == ticks) arrive(run); else step(run); } });
        later(cast, STUBBORN, () -> { if (runs.get(orc.getUniqueId()) == run && run.load == null) offer(run); });
        return true;
    }
    private void offer(Run run) { again(run.cast, run.cast.ticks("seconds") + LOWER, () -> { if (run.load == null) halt(run); else hurl(run); }); }
    private void step(Run run) {
        Player orc = run.cast.source;
        if (controls.held(orc) || orc.isInsideVehicle()) { arrive(run); return; }
        run.way = steer(run.way, Targeting.flat(orc)); run.anchor.turn(v(run.way));
        if (run.load != null && (run.load.isDead() || !run.load.isValid())) run.load = null;
        if (targeting.slide(orc, run.way, 1) == null) { stopped(run); return; }
        // A little down keeps the feet on the ground, and only so a body climbs a step.
        run.falling = orc.isOnGround() ? 0 : run.falling + 1;
        orc.setVelocity(run.way.clone().multiply(PACE).setY(-.1 - .08 * run.falling));
        for (LivingEntity met : targeting.around(orc, orc.getLocation().add(run.way.clone().multiply(.7)), 1.1, 2)) if (!met.equals(run.load) && meet(run, met)) return;
        if (run.load != null) carry(run);
    }
    /** Turns toward where he looks, but slowly. */
    private static Vector steer(Vector way, Vector look) {
        double angle = Math.atan2(look.getX() * way.getZ() - look.getZ() * way.getX(), look.dot(way));
        return way.clone().rotateAroundY(Math.clamp(angle, -TURN, TURN)).normalize();
    }
    /** Somebody stands in the way. True when that is the end of the run. */
    private boolean meet(Run run, LivingEntity target) {
        Cast cast = run.cast; Player orc = cast.source; boolean known = !run.met.add(target.getUniqueId());
        if (controls.boss(target)) {
            hit(cast, target, run.load == null ? cast.power() : cast.power() * HALF);
            if (run.load != null) arrive(run); else { crash(cast, orc.getLocation(), run.way, false); halt(run); }
            orc.setVelocity(run.way.clone().multiply(-.35).setY(.2));
            return true;
        }
        if (run.load == null && !known) {
            hit(cast, target, cast.power() * HALF); show(cast, target.getLocation().add(0, target.getHeight() * .5, 0), run.way, new OrcVfx.First());
            if (target.isDead()) return false;
            target.leaveVehicle(); target.eject(); run.load = target; offer(run);
            return false;
        }
        if (!known) hit(cast, target, cast.power() * ASIDE);
        aside(target, orc.getLocation(), run.way);
        return false;
    }
    /** Off to the side on which he stands already. */
    private void aside(LivingEntity target, Location from, Vector way) {
        Vector left = new Vector(way.getZ(), 0, -way.getX()), to = target.getLocation().toVector().subtract(from.toVector());
        controls.push(target, left.multiply(to.dot(left) < 0 ? -.7 : .7).add(way.clone().multiply(.25)).setY(.25));
    }
    /** Over the right shoulder, else over the left one, else where the orc himself stands: never into a wall. Behind the eyes, so the orc sees where he runs. */
    private void carry(Run run) {
        Player orc = run.cast.source; LivingEntity load = run.load; double side = .35 + load.getWidth() / 2;
        Vector left = new Vector(run.way.getZ(), 0, -run.way.getX());
        for (double x : new double[]{-side, side, 0}) {
            Location spot = orc.getLocation().add(left.clone().multiply(x)).add(run.way.clone().multiply(x == 0 ? 0 : -.2 - load.getWidth() / 2)).add(0, x == 0 ? 0 : .9, 0);
            if (load.collidesAt(spot)) continue;
            load.setFallDistance(0);
            // Another player keeps his own eyes: he is dragged, not put somewhere.
            if (load instanceof Player) { controls.push(load, spot.toVector().subtract(load.getLocation().toVector()).multiply(.6)); return; }
            spot.setDirection(run.way); load.teleport(spot); load.setVelocity(new Vector());
            return;
        }
    }
    /** Something blocks the way. A wall is one only when he cannot step over it. */
    private void stopped(Run run) {
        Player orc = run.cast.source; Location ahead = orc.getLocation().add(run.way.clone().multiply(.5)); LivingEntity load = run.load;
        boolean wall = orc.collidesAt(ahead) && orc.collidesAt(ahead.clone().add(0, 1.05, 0));
        if (!wall) { arrive(run); return; }
        if (load != null) { hit(run.cast, load, run.cast.power() * HALF); smash(run.cast, load); }
        crash(run.cast, orc.getLocation(), run.way, true); halt(run);
    }
    /** What a wall adds. */
    private void smash(Cast cast, LivingEntity target) { hit(cast, target, cast.power() * cast.value("wall")); controls.stun(cast.source, target, cast.ticks("stun")); }
    /** The breath is gone: down with him. */
    private void arrive(Run run) {
        LivingEntity load = run.load; halt(run);
        if (load == null) return;
        hit(run.cast, load, run.cast.power() * HALF); controls.push(load, run.way.clone().multiply(.7).setY(.2)); crash(run.cast, run.cast.source.getLocation(), run.way, false);
    }
    private void hurl(Run run) {
        Cast cast = run.cast; Player orc = cast.source; LivingEntity load = run.load; Vector way = Targeting.flat(orc); halt(run);
        if (load.isDead() || !load.isValid()) return;
        hit(cast, load, cast.power() * HALF); controls.push(load, way.clone().multiply(1.25).setY(.38));
        Anchor flown = follow(cast, load, load.getHeight() / 2); show(cast, load.getLocation().add(0, load.getHeight() / 2, 0), way, new OrcVfx.Thrown(flown, FLIGHT + 6));
        boolean[] over = {false};
        every(cast, 1, 1, FLIGHT, i -> {
            if (over[0] || load.isDead() || !load.isValid()) return;
            Location at = load.getLocation(), ahead = at.clone().add(way.clone().multiply(.6));
            if (load.collidesAt(ahead) && load.collidesAt(ahead.clone().add(0, .8, 0))) { over[0] = true; flown.end(); smash(cast, load); show(cast, at, way, new OrcVfx.Crash(true, false)); return; }
            for (LivingEntity met : targeting.around(orc, at, .8, 2)) if (!met.equals(load) && run.met.add(met.getUniqueId())) { hit(cast, met, cast.power() * ASIDE); aside(met, at, way); }
        });
    }
    private void crash(Cast cast, Location at, Vector way, boolean wall) { show(cast, at, way, new OrcVfx.Crash(wall, true)); }
    /** Ends the run, whatever ended it. */
    private void halt(Run run) {
        Player orc = run.cast.source; runs.remove(orc.getUniqueId(), run); run.load = null; run.anchor.end(); close(run.cast);
        hub.physique().giveBack(orc, run.cast.skill); orc.setVelocity(new Vector(0, Math.min(0, orc.getVelocity().getY()), 0));
    }

    // ---- 單挑

    private boolean duel(Cast cast) {
        if (peaceful(cast)) return false;
        Player orc = cast.source; LivingEntity foe = targeting.aim(orc, cast.value("range"));
        if (foe == null) return noTarget(orc);
        Boon boon = lend(cast); boon.turns = false;
        Location middle = orc.getLocation().add(foe.getLocation().subtract(orc.getLocation()).multiply(.5)), ground = targeting.ground(middle, 3, 6);
        if (ground != null) middle = ground;
        Duel duel = new Duel(boon, foe, middle, Math.max(RING, orc.getLocation().distance(foe.getLocation()) / 2 + 3), follow(cast, foe, foe.getHeight()));
        duels.put(orc.getUniqueId(), duel); boon.end = () -> { duels.remove(orc.getUniqueId(), duel); duel.ring.end(); duel.sign.end(); };
        if (foe instanceof Mob mob) mob.setTarget(orc);
        show(cast, middle, Targeting.flat(orc), new OrcVfx.Ring(duel.ring, duel.radius, cast.ticks("seconds")));
        show(cast, foe.getLocation().add(0, foe.getHeight(), 0), Targeting.flat(orc), new OrcVfx.Challenged(duel.sign, cast.ticks("seconds")));
        return true;
    }
    @Override public double skillFactor(Player source, LivingEntity target) { return super.skillFactor(source, target) * bargain(source, target); }
    /** What this player deals to this enemy is multiplied with. */
    private double bargain(Player source, LivingEntity target) { Duel duel = duels.get(source.getUniqueId()); return duel != null && duel.foe.equals(target) ? 1 + duel.boon.cast.value("bonus") : 1; }
    private void watch(Duel duel) {
        Cast cast = duel.boon.cast; Player orc = cast.source; LivingEntity foe = duel.foe;
        // What is unloaded counts as dead as well, but it still has its health.
        if (foe.getHealth() <= 0) {
            duel.ring.phase = OrcVfx.Ring.WON; heal(cast, orc, cast.value("heal")); refund(orc, cast.talent, cast.value("refund"));
            Cast won = named(orc, cast.skill); show(won, new OrcVfx.Trophy(follow(won, orc, 0))); end(duel.boon); return;
        }
        if (foe.isDead() || !foe.isValid() || !foe.getWorld().equals(orc.getWorld())) { end(duel.boon); return; }
        boolean fled = duel.from(foe) > duel.radius;
        if (fled && now() % 10 == 0) {
            Vector back = duel.middle.toVector().subtract(foe.getLocation().toVector()).setY(0).normalize();
            controls.push(foe, back.clone().multiply(.8).setY(.2)); show(cast, foe.getLocation().add(0, foe.getHeight() * .5, 0), back, new OrcVfx.First());
        }
        duel.outside = !fled && duel.from(orc) > duel.radius ? duel.outside + 1 : 0;
        if (duel.outside >= OUTSIDE) { orc.sendMessage("§c你先離開了獠牙圈，單挑結束。"); end(duel.boon); }
    }
}
