package com.customrpg.races.people;

import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/** Heavy, few words. */
final class GolemSkills extends RaceRuntime {
    /** What a golem holds over his head: somebody, or a rock when nobody fits. */
    private static final class Load {
        final Boon boon; final LivingEntity body; final Anchor anchor; final long born; Vector from; boolean thrown;
        Load(Boon boon, LivingEntity body, Location from, long now) { this.boon = boon; this.body = body; this.from = from.toVector(); anchor = new Anchor(v(from)); born = now; }
    }
    private final Map<UUID, Load> loads = new HashMap<>();
    /** When the ground may shake again under a golem. */
    private final Map<UUID, Long> shaken = new HashMap<>();
    /** The name under which a body is made heavy, and for how many ticks around a blow. */
    private static final String FIRM = "golem_firm";
    private static final int BRACED = 4, AFTERSHOCK = 20;
    /** The largest body two arms can hold, how far a throw goes, how fast it flies, and how near it has to come to somebody. */
    private static final double WIDEST = 1.45, TALLEST = 2.6, FAR = 16, PACE = 1.15, NEAR = .7;
    /** How long a word waits for the next one. */
    private static final int BREATH = 80;

    GolemSkills(TalentRuntimes hub) {
        super(hub, "golem");
        trait().value("hit", 0, 1).value("radius", 1, 6).value("firm", 0, 1);
        active("golem_quake", this::quake).value("radius", 2, 8).value("seconds", 1, 20).value("less", 0, .6);
        active("golem_throw", this::lift).value("range", 2, 8).value("hold", 1, 5).value("radius", 1, 5);
        active("golem_word", this::halt).value("range", 4, 14).value("angle", 30, 160).value("first", 0, 1).value("stop", .2, 1.5).value("blocks", 1, 10).value("shield", 0, .2).value("seconds", 1, 15);
    }
    @Override protected Timeline scene(String skill) { return GolemVfx.scene(skill); }

    // ---- weight

    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        super.mitigate(event, victim, attacker, baseline);
        Talent trait = trait(victim);
        if (trait == null) return;
        // The push comes right after the blow, so he only has to be heavy for a moment.
        if (attacker != null) { hub.physique().lend(victim, FIRM, Attribute.KNOCKBACK_RESISTANCE, trait.value("firm", 1), AttributeModifier.Operation.ADD_NUMBER, BRACED); return; }
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || event.isCancelled()) return;
        avert(event);
        if (shaken.getOrDefault(victim.getUniqueId(), Long.MIN_VALUE) > now()) return;
        shaken.put(victim.getUniqueId(), now() + AFTERSHOCK);
        Cast cast = trigger(victim, trait); double radius = trait.value("radius", 1);
        show(cast, new GolemVfx.Landing(radius));
        hitAll(cast, targeting.around(victim, victim.getLocation(), radius, 2.5), trait.value("hit", 1));
    }

    private boolean quake(Cast cast) {
        if (peaceful(cast)) return false;
        Boon boon = lend(cast); double radius = cast.value("radius");
        boon.taken = 1 - cast.value("less");
        show(cast, new GolemVfx.Fists(radius));
        show(cast, new GolemVfx.Plates(boon.anchor, cast.ticks("seconds")));
        later(cast, GolemVfx.Fists.SLAM, () -> { for (LivingEntity target : hitAll(cast, targeting.around(cast.source, cast.origin, radius, 3), cast.power())) shove(cast, target, cast.origin, .45, .6); });
        return true;
    }

    // ---- over the head

    private boolean light(LivingEntity target) {
        return !(target instanceof Player) && !(target instanceof Shulker) && !controls.boss(target) && target.getWidth() <= WIDEST && target.getHeight() <= TALLEST && !target.isInsideVehicle() && target.getPassengers().isEmpty()
                && loads.values().stream().noneMatch(load -> target.equals(load.body));
    }
    private boolean lift(Cast cast) {
        if (peaceful(cast)) return false;
        Player golem = cast.source; LivingEntity near = targeting.aim(golem, cast.value("range")), body;
        Vector ahead = Targeting.flat(golem); int hold = cast.ticks("hold");
        body = near != null && light(near) && controls.freeze(golem, near, hold + GolemThrow.FLIGHT) ? near : null;
        double free = Math.max(.5, Math.min(2.4, targeting.reach(golem.getEyeLocation(), ahead, 3) - .6));
        Location ground = body != null ? body.getLocation() : golem.getLocation().add(ahead.multiply(free));
        // The longest flight there is belongs to the time as well.
        Boon boon = lend(cast, hold + GolemThrow.FLIGHT); boon.anchor.turn(v(Targeting.flat(golem)));
        Load load = new Load(boon, body, ground, now()); loads.put(golem.getUniqueId(), load);
        boon.end = () -> { loads.remove(golem.getUniqueId(), load); load.anchor.end(); if (body != null) { controls.thaw(golem, body); body.setFallDistance(0); } };
        show(cast, ground, Targeting.flat(golem), new GolemThrow.Grip(load.anchor, boon.anchor, v(Targeting.flat(golem)), body == null, hold + GolemThrow.FLIGHT));
        again(cast, hold, () -> hurl(load)); later(cast, hold, () -> hurl(load));
        return true;
    }
    /** Where the load hangs. Under a low ceiling he takes it under the arm, or it would hang before his eyes. */
    private Location seat(Load load) {
        Player golem = load.boon.cast.source; Location feet = golem.getLocation(); double tall = load.body == null ? 1 : load.body.getHeight(), above = golem.getHeight() + .3;
        if (golem.getHeight() + targeting.reach(feet.clone().add(0, golem.getHeight() - .1, 0), new Vector(0, 1, 0), tall + 1) - .1 >= above + tall) return feet.add(0, above, 0);
        Vector side = Targeting.flat(golem).crossProduct(new Vector(0, 1, 0));
        return feet.add(side.multiply(Math.max(.2, targeting.reach(feet.clone().add(0, 1, 0), side, 1.5) - .4))).add(0, .15, 0);
    }
    private void place(Load load, Vector to) {
        if (load.body == null) { load.anchor.move(v(to)); return; }
        Vector step = to.clone().subtract(load.body.getLocation().toVector());
        controls.push(load.body, step); load.body.setFallDistance(0); load.anchor.move(v(load.body.getLocation()));
    }
    private void carry(Load load) {
        double t = VfxShapes.span(now() - load.born, 0, GolemThrow.UP); Vector seat = seat(load).toVector(), way = seat.clone().subtract(load.from);
        // First up, then over, so that it never crosses his face.
        place(load, load.from.clone().add(new Vector(way.getX() * VfxShapes.in(t), way.getY() * VfxShapes.out(t), way.getZ() * VfxShapes.in(t))));
    }
    private void hurl(Load load) {
        Cast cast = load.boon.cast; Player golem = cast.source;
        if (load.thrown) return;
        load.thrown = true; close(cast);
        later(cast, (int) Math.max(1, load.born + GolemThrow.UP - now()), () -> {
            Vector from = vector(load.anchor.at()), goal = goal(golem, load.body), way = goal.clone().subtract(from);
            int ticks = Math.clamp((int) Math.round(way.length() / PACE), 3, GolemThrow.FLIGHT - 2); double arc = Math.min(1.6, way.length() * .12);
            load.anchor.phase = 1; golem.swingMainHand();
            fly(load, from, way, arc, ticks, 1);
        });
    }
    private static Vector vector(VfxMath.V at) { return new Vector(at.x(), at.y(), at.z()); }
    /** The feet of whom he looks at, else the ground there. */
    private Vector goal(Player golem, LivingEntity except) {
        Location eye = golem.getEyeLocation(); Vector look = eye.getDirection();
        LivingEntity target = targeting.first(golem, eye, look, targeting.reach(eye, look, FAR), .35, except == null ? Set.of() : Set.of(except.getUniqueId()));
        if (target != null) return target.getLocation().toVector();
        // Looking up at what he holds means straight ahead, not into the sky.
        if (eye.getPitch() < -30) look = Targeting.flat(golem);
        Location at = eye.clone().add(look.clone().multiply(Math.max(1.5, targeting.reach(eye, look, eye.getPitch() < -30 ? FAR / 2 : FAR) - .4))), ground = targeting.ground(at, 1, (int) FAR);
        return (ground == null ? at : ground).toVector();
    }
    private void fly(Load load, Vector from, Vector way, double arc, int ticks, int i) {
        Cast cast = load.boon.cast; Player golem = cast.source; Vector old = load.body == null ? vector(load.anchor.at()) : load.body.getLocation().toVector();
        double t = i / (double) ticks; Vector next = from.clone().add(way.clone().multiply(t)).add(new Vector(0, arc * VfxShapes.swell(t), 0)), step = next.clone().subtract(old);
        Location middle = old.toLocation(golem.getWorld()).add(0, .6, 0); double length = step.length(), reach = length < .05 ? length : targeting.reach(middle, step, length);
        LivingEntity struck = length < .05 ? null : targeting.first(golem, middle, step, reach, NEAR, load.body == null ? Set.of() : Set.of(load.body.getUniqueId()));
        boolean wall = reach < length - .05 || targeting.protectedAt(next.toLocation(golem.getWorld()));
        if (struck == null) place(load, wall ? old : next);
        else place(load, old.clone().add(step.multiply(Math.clamp((struck.getLocation().toVector().distance(old) - NEAR) / length, 0, 1))));
        if (struck == null && !wall && i < ticks) { later(cast, 1, () -> fly(load, from, way, arc, ticks, i + 1)); return; }
        crash(load, struck != null ? struck.getLocation() : (wall ? old : next).toLocation(golem.getWorld()), struck);
    }
    private void crash(Load load, Location at, LivingEntity struck) {
        Cast cast = load.boon.cast; double radius = cast.value("radius"); LinkedHashSet<LivingEntity> hurt = new LinkedHashSet<>();
        if (load.body != null) hurt.add(load.body);
        if (struck != null) hurt.add(struck);
        hurt.addAll(targeting.around(cast.source, at, radius, 2.5));
        show(cast, at, Targeting.flat(cast.source), new GolemThrow.Crash(radius, load.body == null));
        List<LivingEntity> hit = hitAll(cast, List.copyOf(hurt), cast.power());
        if (load.body != null) controls.push(load.body, new Vector(0, .2, 0));
        for (LivingEntity target : hit) if (target != load.body) shove(cast, target, at, .4, .25);
        end(load.boon);
    }

    // ---- words

    private boolean halt(Cast cast) {
        if (peaceful(cast)) return false;
        say(cast, GolemWord.HALT, () -> {
            List<LivingEntity> heard = heard(cast); hitAll(cast, heard, cast.value("first"));
            for (LivingEntity target : heard) controls.stun(cast.source, target, cast.ticks("stop"));
            show(cast, new GolemWord.Stones(heard.stream().map(target -> v(target.getLocation())).toList(), v(cast.source.getLocation()), v(Targeting.flat(cast.source)), cast.ticks("stop")));
            again(cast, BREATH, () -> begone(cast));
        });
        return true;
    }
    private void begone(Cast cast) {
        say(cast, GolemWord.BEGONE, () -> {
            for (LivingEntity target : hitAll(cast, heard(cast), cast.power() - cast.value("first"))) controls.hurl(target, target.getLocation().toVector().subtract(cast.source.getLocation().toVector()), cast.value("blocks"), .35);
            again(cast, BREATH, () -> say(cast, GolemWord.WELL, () -> shield(cast, cast.source, cast.value("shield"), cast.ticks("seconds"))));
        });
    }
    private void say(Cast cast, int word, Runnable said) {
        Vector way = Targeting.flat(cast.source).multiply(GolemWord.AHEAD).setY(GolemWord.HIGH - GolemWord.EYES);
        double room = Math.clamp((targeting.reach(cast.source.getEyeLocation(), way, way.length() + 1) - 1) / way.length(), .3, 1);
        show(cast, new GolemWord.Letter(word, cast.value("range"), Math.toRadians(cast.value("angle")), room));
        later(cast, GolemWord.SAID, said);
    }
    private List<LivingEntity> heard(Cast cast) { return targeting.cone(cast.source, cast.source.getEyeLocation(), Targeting.flat(cast.source), cast.value("range"), cast.value("angle")); }

    @Override protected void onTick(long now) {
        super.onTick(now);
        for (Load load : List.copyOf(loads.values())) {
            if (load.body != null && (load.body.isDead() || !load.body.isValid())) end(load.boon); else if (load.anchor.phase == 0) carry(load);
        }
    }
    @Override protected void onCancel(Player player) { super.onCancel(player); shaken.remove(player.getUniqueId()); }
    @Override protected void onClear() { super.onClear(); shaken.clear(); }
}
