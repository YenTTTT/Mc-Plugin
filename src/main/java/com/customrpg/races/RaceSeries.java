package com.customrpg.races;

import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.Anchor;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * What the twelve peoples can do, one skill each, named after the race. Most of them lend their user something for some
 * seconds: a {@link Boon}. Numbers and texts are in config/races.yml. Unlike talents they also work in towns, because wings
 * are for showing off; nobody can be hurt there.
 */
final class RaceSeries extends SeriesRuntime {
    private static final NamespacedKey SPEED = new NamespacedKey("customrpg", "racial_skill_speed");
    private static final int PULSES = 6;

    /** One use that still lasts. Factors are 1 when the race does not touch them. */
    private static final class Boon {
        final Cast cast; final long until; final Anchor anchor;
        /** Multiply ordinary hits in melee, ordinary shots, and the damage taken. */
        double melee = 1, shots = 1, taken = 1;
        /** The first melee hit is multiplied with this, then it is gone. */
        double ambush = 1;
        /** The victim of that hit while the balance still decides about it. */
        UUID struck;
        /** Ends together with the one thing that can be used up: claws, or the coin. */
        Anchor sign;
        /** Own fire damage of every ordinary hit. */
        double fire;
        boolean rescue, dodge;
        RaceVfx.Slabs slabs;
        Boon(Cast cast, long until, Anchor anchor) { this.cast = cast; this.until = until; this.anchor = anchor; }
    }
    private final LentFlight flight;
    private final Map<UUID, Boon> boons = new HashMap<>();

    RaceSeries(TalentRuntimes hub, LentFlight flight) {
        super(hub, "race");
        this.flight = flight;
        active("human", this::human).value("seconds", 1, 30).value("bonus", 0, .6).value("mana", 0, 100).value("below", .05, .9).value("shield", 0, .3);
        active("elf", this::elf).value("seconds", 1, 30).value("speed", 0, .6).value("bonus", 0, .6);
        active("orc", this::orc).value("seconds", 1, 30).value("bonus", 0, .8).value("taken", 0, .5).value("radius", 2, 10).value("weaken", 0, .3).value("weak", .5, 10);
        active("dwarf", this::dwarf).value("seconds", 1, 30).value("less", 0, .6).value("slow", 0, .5);
        active("undead", this::undead).value("range", 4, 24).value("seconds", 1, 4).value("heal", 0, .25);
        active("demon", this::demon).value("radius", 3, 8).value("burn", 0, 10);
        active("angel", this::angel).value("radius", 2, 12).value("heal", 0, .25).value("seconds", 1, 20).value("less", 0, .6);
        active("dragonkin", this::dragonkin).value("seconds", 2, 30).value("fire", 0, .3);
        active("beastkin", this::beastkin).value("seconds", 1, 20).value("bonus", 0, 1.5);
        active("dark_elf", this::darkElf).value("seconds", 1, 20).value("hidden", 0, 10).value("bonus", 0, 1.5).value("less", 0, .6);
        active("halfling", this::halfling).value("seconds", 1, 20).value("speed", 0, .6).value("refund", 0, 1);
        active("golem", this::golem).value("radius", 2, 8).value("seconds", 1, 20).value("less", 0, .6);
    }
    @Override public boolean inTowns() { return true; }
    @Override public Preview preview(String skill, long seed) { return RaceVfx.preview(skill); }

    // ---- the skills

    private boolean human(Cast cast) {
        Boon boon = lend(cast);
        boon.melee = boon.shots = 1 + cast.value("bonus"); boon.rescue = true;
        mana(cast.source, cast.value("mana"));
        show(cast, new RaceVfx.Planted());
        show(cast, new RaceVfx.Banner(boon.anchor, cast.ticks("seconds")));
        return true;
    }
    private boolean elf(Cast cast) {
        Boon boon = lend(cast);
        boon.shots = 1 + cast.value("bonus"); speed(cast.source, cast.value("speed"));
        show(cast, new RaceVfx.Breeze(boon.anchor, cast.ticks("seconds")));
        return true;
    }
    private boolean orc(Cast cast) {
        Player orc = cast.source;
        Boon boon = lend(cast);
        boon.melee = 1 + cast.value("bonus"); boon.taken = 1 + cast.value("taken");
        show(cast, new RaceVfx.Roar(boon.anchor));
        show(cast, new RaceVfx.Embers(boon.anchor, cast.ticks("seconds")));
        later(cast, RaceVfx.Roar.ROAR, () -> {
            show(cast, new RaceVfx.Tusks(cast.value("radius")));
            for (LivingEntity target : targeting.around(orc, orc.getLocation(), cast.value("radius"), 4)) {
                controls.weaken(orc, target, cast.value("weaken"), cast.ticks("weak"));
                if (target instanceof Mob mob) mob.setTarget(orc);
            }
        });
        return true;
    }
    private boolean dwarf(Cast cast) {
        Boon boon = lend(cast);
        boon.taken = 1 - cast.value("less"); speed(cast.source, -cast.value("slow"));
        boon.slabs = new RaceVfx.Slabs(boon.anchor, cast.ticks("seconds"));
        show(cast, cast.source.getLocation(), new Vector(0, 0, 1), boon.slabs);
        return true;
    }
    private boolean undead(Cast cast) {
        if (inTown(cast)) return false;
        Player caster = cast.source;
        double range = cast.value("range");
        LivingEntity target = targeting.aim(caster, range);
        if (target == null) return noTarget(caster);
        int ticks = cast.ticks("seconds"), step = Math.max(1, ticks / PULSES);
        Anchor self = follow(cast, caster, 0), victim = follow(cast, target, 0);
        Vector plain = new Vector(0, 0, 1);
        show(cast, target.getLocation(), plain, new RaceVfx.Hands(victim, target.getWidth(), target.getHeight(), ticks));
        show(cast, caster.getLocation(), plain, new RaceVfx.Souls(self, victim, target.getHeight(), step, PULSES));
        controls.slow(caster, target, .4, RaceVfx.Hands.GRIP + ticks);
        every(cast, RaceVfx.Hands.GRIP, step, PULSES, i -> {
            if (target.isDead() || !target.isValid() || caster.getLocation().distance(target.getLocation()) > range * 1.5) { cast.stop(); return; }
            hit(cast, target, cast.power() / PULSES);
            heal(cast, caster, cast.value("heal") / PULSES);
        });
        later(cast, RaceVfx.Hands.GRIP + step * PULSES + 20, cast::stop);
        return true;
    }
    private boolean demon(Cast cast) {
        if (inTown(cast)) return false;
        double radius = cast.value("radius");
        Set<UUID> struck = new HashSet<>();
        show(cast, new RaceVfx.Horns(radius));
        // Each ring hits whom the rings before it did not reach.
        for (int ring = 1; ring <= RaceVfx.Horns.RINGS; ring++) {
            double reach = radius * ring / RaceVfx.Horns.RINGS;
            later(cast, RaceVfx.Horns.FIRST + (ring - 1) * RaceVfx.Horns.NEXT, () -> {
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
    private boolean angel(Cast cast) {
        Player angel = cast.source;
        double radius = cast.value("radius");
        Boon boon = lend(cast);
        boon.taken = 1 - cast.value("less");
        show(cast, new RaceVfx.Shelter(boon.anchor, radius));
        show(cast, new RaceVfx.Halo(boon.anchor, cast.ticks("seconds")));
        later(cast, RaceVfx.Shelter.CLOSE, () -> {
            heal(cast, angel, cast.value("heal"));
            for (Player friend : targeting.allies(angel, angel.getLocation(), radius)) {
                if (friend.equals(angel)) continue;
                heal(cast, friend, cast.value("heal"));
                Anchor at = follow(cast, friend, 0);
                show(cast, friend.getLocation(), Targeting.flat(friend), new RaceVfx.Blessing(at));
                later(cast, 24, at::end);
            }
        });
        return true;
    }
    private boolean dragonkin(Cast cast) {
        Player dragon = cast.source;
        Boon boon = lend(cast);
        boon.fire = cast.value("fire");
        show(cast, new RaceVfx.Wings(boon.anchor, cast.ticks("seconds")));
        flight.lend(dragon);
        // The client stops flying as soon as it touches the ground, so the first beat has to lift.
        later(cast, RaceVfx.Wings.BEAT, () -> dragon.setVelocity(dragon.getVelocity().setY(.92)));
        later(cast, RaceVfx.Wings.BEAT + 7, () -> { if (flight.lent(dragon)) dragon.setFlying(true); });
        return true;
    }
    private boolean beastkin(Cast cast) {
        Player beast = cast.source;
        Boon boon = lend(cast);
        boon.ambush = 1 + cast.value("bonus"); boon.sign = follow(cast, beast, 0);
        show(cast, new RaceVfx.Pounce(boon.anchor));
        show(cast, new RaceVfx.Claws(boon.sign, cast.ticks("seconds")));
        beast.setVelocity(Targeting.flat(beast).multiply(1.2).setY(.46));
        return true;
    }
    private boolean darkElf(Cast cast) {
        Player elf = cast.source;
        Boon boon = lend(cast);
        boon.ambush = 1 + cast.value("bonus"); boon.taken = 1 - cast.value("less");
        show(cast, new RaceVfx.Curtain());
        later(cast, RaceVfx.Curtain.GONE, () -> hub.stealth().hide(elf, cast.ticks("hidden"), () -> {
            int left = (int) (boon.until - now());
            if (alive(cast) && boons.get(elf.getUniqueId()) == boon && left > 10) show(cast, elf.getLocation(), Targeting.flat(elf), new RaceVfx.Shards(boon.anchor, left));
        }));
        return true;
    }
    private boolean halfling(Cast cast) {
        Boon boon = lend(cast);
        boon.dodge = true; boon.sign = follow(cast, cast.source, 0);
        speed(cast.source, cast.value("speed"));
        show(cast, new RaceVfx.Coin(boon.sign, cast.ticks("seconds")));
        return true;
    }
    private boolean golem(Cast cast) {
        if (inTown(cast)) return false;
        Boon boon = lend(cast);
        double radius = cast.value("radius");
        boon.taken = 1 - cast.value("less");
        show(cast, new RaceVfx.Fists(radius));
        show(cast, new RaceVfx.Plates(boon.anchor, cast.ticks("seconds")));
        later(cast, RaceVfx.Fists.SLAM, () -> {
            for (LivingEntity target : hitAll(cast, targeting.around(cast.source, cast.origin, radius, 3), cast.power())) shove(cast, target, cast.origin, .45, .6);
        });
        return true;
    }
    private boolean inTown(Cast cast) { return !hub.usable(cast.source) && !refuse(cast.source, "城鎮裡不打架。"); }

    // ---- what lasts

    private Boon lend(Cast cast) {
        onCancel(cast.source);
        Boon boon = new Boon(cast, now() + cast.ticks("seconds"), follow(cast, cast.source, 0));
        boons.put(cast.source.getUniqueId(), boon);
        return boon;
    }
    private void end(Boon boon) {
        boon.anchor.end();
        if (boon.sign != null) boon.sign.end();
        boon.cast.stop();
        speed(boon.cast.source, 0);
        if (boon.fire > 0) flight.end(boon.cast.source);
    }
    private static void speed(Player player, double amount) {
        AttributeInstance walk = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (walk == null) return;
        walk.removeModifier(SPEED);
        if (amount != 0) walk.addTransientModifier(new AttributeModifier(SPEED, amount, AttributeModifier.Operation.ADD_SCALAR));
    }
    /** Seconds the last use still lasts. */
    long lasts(Player player) {
        Boon boon = boons.get(player.getUniqueId());
        return boon == null ? 0 : (Math.max(0, boon.until - now()) + 19) / 20;
    }
    @Override protected void onTick(long now) {
        for (Boon boon : List.copyOf(boons.values())) {
            if (boon.until > now && alive(boon.cast)) { if (boon.slabs == null) boon.anchor.turn(v(Targeting.flat(boon.cast.source))); continue; }
            boons.remove(boon.cast.source.getUniqueId());
            end(boon);
        }
    }
    @Override protected void onCancel(Player player) { Boon boon = boons.remove(player.getUniqueId()); if (boon != null) end(boon); }
    @Override protected void onClear() { List<Boon> all = List.copyOf(boons.values()); boons.clear(); all.forEach(this::end); }

    // ---- what it changes in a fight

    /** What an ordinary hit of this player is multiplied with, before the balance limits it. */
    double basicFactor(Player source, LivingEntity target, boolean melee) {
        Boon boon = boons.get(source.getUniqueId());
        if (boon == null || !targeting.enemy(source, target)) return 1;
        boon.struck = melee && boon.ambush > 1 ? target.getUniqueId() : null;
        return (melee ? boon.melee : boon.shots) * (boon.struck == null ? 1 : boon.ambush);
    }
    /** A direct attack is about to hit. True when the halfling is elsewhere and only a cake is left. */
    boolean dodge(Player victim, Entity attacker) {
        Boon boon = boons.get(victim.getUniqueId());
        if (boon == null || !boon.dodge || attacker.equals(victim)) return false;
        boon.dodge = false; boon.sign.end();
        show(boon.cast, new RaceVfx.Lucky());
        Vector aside = Targeting.flat(victim).rotateAroundY(Math.PI / 2 * (now() % 2 == 0 ? 1 : -1));
        later(boon.cast, 1, () -> victim.setVelocity(aside.multiply(.55).setY(.28)));
        if (plugin.getRacialSkillManager() != null) plugin.getRacialSkillManager().hasten(victim, boon.cast.value("refund"));
        return true;
    }
    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        Boon boon = boons.get(source.getUniqueId());
        if (boon == null) return;
        if (boon.fire > 0 && hit(proc(source, null), target, boon.fire)) show(boon.cast, target.getLocation(), Targeting.flat(source), new RaceVfx.Scorch(), com.customrpg.vfx.VisualStage.STATUS);
        if (!target.getUniqueId().equals(boon.struck)) return;
        boon.struck = null; boon.ambush = 1;
        if (boon.sign != null) boon.sign.end();
        show(boon.cast, target.getLocation(), Targeting.flat(source), boon.cast.skill.equals("beastkin") ? new RaceVfx.Rend() : new RaceVfx.Ambush());
    }
    @Override public void shot(Player source, Projectile projectile) {
        Boon boon = boons.get(source.getUniqueId());
        if (boon == null || !boon.cast.skill.equals("elf") || projectile.getVelocity().lengthSquared() < .01) return;
        Anchor anchor = follow(boon.cast, projectile, 0);
        show(boon.cast, projectile.getLocation(), projectile.getVelocity(), new RaceVfx.LeafTrail(anchor), com.customrpg.vfx.VisualStage.STATUS);
        every(boon.cast, 1, 1, 44, i -> { if (i == 43 || projectile instanceof AbstractArrow arrow && arrow.isInBlock()) anchor.end(); else if (projectile.getVelocity().lengthSquared() > .01) anchor.turn(v(projectile.getVelocity())); });
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        Boon boon = boons.get(victim.getUniqueId());
        if (boon == null) return;
        if (boon.taken < 1) TalentMitigation.reduce(event, 1 - boon.taken); else if (boon.taken > 1) event.setDamage(event.getDamage() * boon.taken);
    }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) {
        Boon boon = boons.get(victim.getUniqueId());
        if (boon == null) return;
        if (boon.slabs != null) { Vector from = attacker.getLocation().toVector().subtract(victim.getLocation().toVector()); boon.slabs.strike(Math.atan2(from.getX(), from.getZ())); }
        if (boon.rescue && victim.getHealth() < victim.getMaxHealth() * boon.cast.value("below")) {
            boon.rescue = false;
            shield(boon.cast, victim, boon.cast.value("shield"), (int) Math.max(60, boon.until - now()));
            show(boon.cast, new RaceVfx.Crest(boon.anchor));
        }
    }
}
