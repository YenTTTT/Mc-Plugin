package com.customrpg.races.people;

import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/** Scales, a tail, and relatives with wings. */
final class DragonkinSkills extends RaceRuntime {
    /** Ticks between two scales that come back, and how long all of them are shown once they are complete. */
    private static final int GROWS = 12, SHOWN = 40;
    /** Half as wide as the slam of the tail. */
    private static final double BESIDE = 1.2;

    private static final class Scales {
        final Cast cast; final Anchor worn; final long until; int left; long hurt, grown; EntityDamageEvent last;
        Scales(Cast cast, Anchor worn, int left, long until) { this.cast = cast; this.worn = worn; this.left = left; this.until = until; worn.phase = left; }
    }
    /** Of everybody who was struck a short time ago; whoever is not in here has all his scales. */
    private final Map<UUID, Scales> scales = new HashMap<>();

    DragonkinSkills(TalentRuntimes hub) {
        super(hub, "dragonkin");
        trait().value("scales", 1, 5).value("less", 0, .25).value("seconds", 2, 20);
        active("dragonkin_wings", this::wings).value("seconds", 2, 30).value("fire", 0, .3);
        active("dragonkin_tail", this::tail).value("range", 2, 8).value("sweep", .2, .8).value("seconds", 1, 5).value("kept", 0, 1);
        active("dragonkin_real", this::real).value("length", 8, 24).value("width", 2, 7).value("seconds", 1, 5).value("breath", .2, .9);
    }
    @Override protected Timeline scene(String skill) { return DragonkinVfx.scene(skill); }

    // ---- scales

    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        super.mitigate(event, victim, attacker, baseline);
        Talent trait = trait(victim);
        if (trait == null || attacker == null || lingering(event, attacker) || event.isCancelled() || event.getDamage() <= 0) return;
        Scales own = scales.get(victim.getUniqueId());
        if (own == null) scales.put(victim.getUniqueId(), own = wear(victim, trait, (int) Math.round(trait.value("scales", 1))));
        if (own.last == event) return;
        own.last = event; own.hurt = now();
        if (own.left <= 0) return;
        own.worn.phase = --own.left; TalentMitigation.reduce(event, trait.value("less", 1));
    }
    private Scales wear(Player player, Talent trait, int left) {
        Cast cast = trigger(player, trait); Scales made = new Scales(cast, follow(cast, player, 0), left, now() + DragonkinVfx.Scales.LONGEST);
        made.worn.turn(v(Targeting.flat(player)));
        show(cast, player.getLocation(), Targeting.flat(player), new DragonkinVfx.Scales(made.worn, (int) Math.round(trait.value("scales", 1))), VisualStage.STATUS);
        return made;
    }
    @Override protected void onTick(long now) {
        super.onTick(now);
        for (Scales own : List.copyOf(scales.values())) {
            Player player = own.cast.source; Talent trait = trait(player);
            if (trait == null || !alive(own.cast)) { shed(player); continue; }
            own.worn.turn(v(Targeting.flat(player)));
            int all = (int) Math.round(trait.value("scales", 1)); long calm = now - own.hurt - Math.round(trait.value("seconds", 1) * 20);
            if (own.left < all) { if (calm >= 0 && now - own.grown >= GROWS) { own.grown = now; own.worn.phase = ++own.left; } }
            else if (calm >= 0 && now - own.grown >= SHOWN) { shed(player); continue; }
            if (now >= own.until) { shed(player); Scales next = wear(player, trait, own.left); next.hurt = own.hurt; next.grown = own.grown; scales.put(player.getUniqueId(), next); }
        }
    }
    private void shed(Player player) { Scales own = scales.remove(player.getUniqueId()); if (own != null) { own.worn.end(); own.cast.stop(); } }
    @Override protected void onCancel(Player player) { super.onCancel(player); shed(player); }
    @Override protected void onClear() { super.onClear(); for (Scales own : List.copyOf(scales.values())) shed(own.cast.source); }

    // ---- skills

    private boolean wings(Cast cast) {
        Player dragon = cast.source; Boon boon = lend(cast);
        show(cast, new DragonkinVfx.Wings(boon.anchor, cast.ticks("seconds")));
        hub.flight().lend(dragon, name()); boon.end = () -> hub.flight().end(dragon, name());
        // The client stops flying as soon as it touches the ground, so the first beat has to lift.
        later(cast, DragonkinVfx.Wings.BEAT, () -> dragon.setVelocity(dragon.getVelocity().setY(.92)));
        later(cast, DragonkinVfx.Wings.BEAT + 7, () -> { if (hub.flight().lent(dragon)) dragon.setFlying(true); });
        return true;
    }
    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        super.basicHit(source, target, damage);
        Boon boon = boon(source, "dragonkin_wings");
        if (boon != null && hit(trigger(source, boon.cast.talent), target, boon.cast.value("fire"))) show(boon.cast, target.getLocation(), Targeting.flat(source), new DragonkinVfx.Scorch(), VisualStage.STATUS);
    }

    /** The tail goes round from the left over the back to the right and meets everybody when it passes him. What it did not spend is left for the slam. */
    private boolean tail(Cast cast) {
        Player dragon = cast.source; int window = cast.ticks("seconds"); double range = cast.value("range");
        Boon boon = lend(cast, DragonkinVfx.Tail.SWEPT + window + DragonkinVfx.Tail.SLAM + 8); Set<UUID> met = new HashSet<>();
        show(cast, new DragonkinVfx.Tail(boon.anchor, range, DragonkinVfx.Tail.SWEPT + window + 40));
        every(cast, DragonkinVfx.Tail.START + 1, 1, DragonkinVfx.Tail.SWEPT - DragonkinVfx.Tail.START, i -> {
            double from = DragonkinVfx.Tail.angle(DragonkinVfx.Tail.START + i), to = DragonkinVfx.Tail.angle(DragonkinVfx.Tail.START + i + 1);
            for (LivingEntity target : targeting.around(dragon, dragon.getLocation(), range, 2.5)) {
                V at = ahead(dragon, target); double angle = Math.atan2(at.x(), at.z()); if (angle < 0) angle += Math.PI * 2;
                if (angle <= from || angle > to || !met.add(target.getUniqueId())) continue;
                hit(cast, target, cast.power() * cast.value("sweep") * (met.size() == 1 ? 1 : SECONDARY)); shove(cast, target, dragon.getLocation(), .55, .22);
            }
        });
        later(cast, DragonkinVfx.Tail.SWEPT + 1, () -> again(cast, window, () -> {
            boon.anchor.phase = 1;
            later(cast, DragonkinVfx.Tail.SLAM, () -> {
                List<LivingEntity> hit = targeting.around(dragon, dragon.getLocation(), range, 2.5).stream().filter(target -> { V at = ahead(dragon, target); return at.z() > 0 && Math.abs(at.x()) <= BESIDE + target.getWidth() / 2; }).toList();
                hitAll(cast, hit, cast.power() * (met.isEmpty() ? cast.value("kept") : 1 - cast.value("sweep")));
            });
            later(cast, DragonkinVfx.Tail.SLAM + 7, () -> end(boon));
        }));
        later(cast, DragonkinVfx.Tail.SWEPT + 2 + window, () -> { if (boon.anchor.phase == 0) end(boon); });
        return true;
    }
    /** Where somebody stands as this player sees it: x to his left, z ahead of him. */
    private static V ahead(Player player, LivingEntity target) {
        return VfxMath.Frame.facing(v(player.getLocation()), v(Targeting.flat(player)), 0).local(v(target.getLocation()));
    }

    private boolean real(Cast cast) {
        Player caller = cast.source; Location feet = caller.getLocation(); double length = cast.value("length"), width = cast.value("width"); int burns = cast.ticks("seconds");
        double high = Math.clamp(caller.getEyeHeight() + targeting.reach(caller.getEyeLocation(), new Vector(0, 1, 0), 6) - 1.6, 3.2, 4.7);
        Flyover flight = new Flyover(v(feet), v(Targeting.flat(caller)), high, length); int flies = Flyover.ticks(length), lasts = Flyover.reaches(Flyover.FIRST + length) + burns;
        V from = flight.head.at(); Anchor strip = new Anchor(v(feet)).turn(v(Targeting.flat(caller)));
        show(cast, new Location(feet.getWorld(), from.x(), from.y(), from.z()), Targeting.flat(caller), new DragonVfx.Dragon(flight, length));
        show(cast, new DragonVfx.Strip(strip, flight, width, burns, 2, lasts + 8)); show(cast, new DragonVfx.Wind());
        Set<UUID> met = new HashSet<>(); LivingEntity[] first = {null}; Location[] last = {feet.clone()};
        every(cast, 1, 1, lasts, i -> {
            Flyover.Fire next = flight.step();
            if (i == flies) flight.head.end();
            if (next != null) {
                Location ground = targeting.ground(new Location(feet.getWorld(), next.at().x(), last[0].getY(), next.at().z()), 3, 5);
                if (ground == null || !targeting.clear(last[0].clone().add(0, 1.2, 0), ground.clone().add(0, 1.2, 0))) flight.leave();
                else { last[0] = ground; Flyover.Fire fire = new Flyover.Fire(v(ground), next.way(), next.born()); flight.fires.add(fire); scorch(cast, burning(caller, List.of(fire), width), first, met, cast.power() * cast.value("breath")); }
            }
            if (i % 10 != 9) return;
            List<Flyover.Fire> alight = flight.fires.stream().filter(fire -> { int old = flight.age() - fire.born(); return old > 0 && old <= burns; }).toList();
            scorch(cast, burning(caller, alight, width), first, new HashSet<>(), cast.power() * (1 - cast.value("breath")) * 10 / burns);
        });
        again(cast, Flyover.reaches(length * .6), () -> flight.turn(v(Targeting.flat(caller))));
        later(cast, lasts + 1, strip::end);
        return true;
    }
    /** Everybody new in the fire takes k; whoever it caught first takes all of it, the others less. */
    private void scorch(Cast cast, Collection<LivingEntity> targets, LivingEntity[] first, Set<UUID> met, double k) {
        for (LivingEntity target : targets) {
            if (!met.add(target.getUniqueId())) continue;
            if (first[0] == null || first[0].isDead()) first[0] = target;
            hit(cast, target, target.equals(first[0]) ? k : k * SECONDARY);
        }
    }
    private List<LivingEntity> burning(Player caller, List<Flyover.Fire> fires, double width) {
        Map<UUID, LivingEntity> found = new LinkedHashMap<>();
        for (Flyover.Fire fire : fires) for (LivingEntity target : targeting.around(caller, new Location(caller.getWorld(), fire.at().x(), fire.at().y(), fire.at().z()), width, 3)) {
            V at = VfxMath.Frame.facing(fire.at(), fire.way(), 0).local(v(target.getLocation())); double body = target.getWidth() / 2;
            if (Math.abs(at.x()) <= width / 2 + body && Math.abs(at.z()) <= Flyover.PIECE / 2 + body) found.put(target.getUniqueId(), target);
        }
        return List.copyOf(found.values());
    }
}
