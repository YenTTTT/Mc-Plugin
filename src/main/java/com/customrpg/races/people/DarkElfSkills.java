package com.customrpg.races.people;

import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/** Quiet. */
final class DarkElfSkills extends RaceRuntime {
    /** The veil of the trait shows only while a monster this near could have noticed something. */
    private static final double WATCHED = 20;
    /** The moths fly at most this high above something to stand on, touch whoever is this near, and let go so softly that no fall hurts for a while. */
    private static final int HIGH = 8, SOFT = 60;
    private static final double TOUCH = 1.3;
    /** On so many enemies the moths are drawn; the others are bitten just the same. */
    private static final int SEEN = 3;

    /** Somebody under the moon powder. Bosses, players and whoever got used to being stunned only doze: they are slow and weak, but awake. */
    private static final class Nap {
        final Cast cast; final LivingEntity target; final boolean dozing; final long until; final Tally tally; final Anchor anchor;
        Nap(Cast cast, LivingEntity target, boolean dozing, long until, Anchor anchor) { this.cast = cast; this.target = target; this.dozing = dozing; this.until = until; this.anchor = anchor; tally = new Tally(target); }
    }
    /** Whom the moths have met, in this order, and what still sits on each of them. */
    private static final class Swarm { final Boon boon; final Map<LivingEntity, Anchor> met = new LinkedHashMap<>(); boolean over; Swarm(Boon boon) { this.boon = boon; } }

    /** Until when somebody is heard, and until when no fall hurts him. */
    private final Map<UUID, Long> loud = new HashMap<>(), soft = new HashMap<>();
    /** The hems of those whom some monster overlooks. */
    private final Map<UUID, Anchor> veils = new HashMap<>();
    private final Map<UUID, Nap> naps = new LinkedHashMap<>();

    DarkElfSkills(TalentRuntimes hub) {
        super(hub, "dark_elf");
        trait().value("near", 2, 16).value("quiet", 1, 20);
        active("dark_elf_veil", this::veil).value("seconds", 1, 20).value("hidden", 0, 10).value("bonus", 0, 1.5).value("less", 0, .6);
        active("dark_elf_sleep", this::lull).value("range", 4, 24).value("seconds", 1, 4).value("doze", 0, .3);
        active("dark_elf_moths", this::moths).value("seconds", .5, 3).value("range", 4, 24).value("slow", 0, .5).value("slowed", .5, 5);
    }
    @Override protected Timeline scene(String skill) { return DarkElfVfx.scene(skill); }

    @Override protected void onTick(long now) {
        super.onTick(now);
        for (Nap nap : List.copyOf(naps.values())) {
            if (!alive(nap.cast) || nap.target.isDead() || !nap.target.isValid() || nap.until <= now || !nap.dozing && !controls.stunned(nap.target)) end(nap);
            else if (nap.tally.take() > 0) wake(nap);
        }
        if (now % 5 != 0) return;
        loud.values().removeIf(until -> until <= now); soft.values().removeIf(until -> until <= now);
        Set<UUID> unnoticed = new HashSet<>();
        for (Player elf : bearers()) if (missed(elf)) {
            unnoticed.add(elf.getUniqueId());
            veils.computeIfAbsent(elf.getUniqueId(), id -> { Cast cast = trigger(elf, trait(elf)); Anchor hem = follow(cast, elf, 0); show(cast, elf.getLocation(), Targeting.flat(elf), new DarkElfNight.Hem(hem), VisualStage.AMBIENT); return hem; });
        }
        veils.entrySet().removeIf(veil -> { if (unnoticed.contains(veil.getKey()) && !veil.getValue().ended()) return false; veil.getValue().end(); return true; });
    }
    @Override protected void onCancel(Player player) {
        super.onCancel(player);
        for (Nap nap : List.copyOf(naps.values())) if (nap.cast.source.equals(player)) { end(nap); if (!nap.dozing) controls.thaw(player, nap.target); }
        Anchor veil = veils.remove(player.getUniqueId()); if (veil != null) veil.end();
        loud.remove(player.getUniqueId()); soft.remove(player.getUniqueId());
    }
    @Override protected void onForget(LivingEntity target) { Nap nap = naps.get(target.getUniqueId()); if (nap != null) end(nap); }
    @Override protected void onClear() { super.onClear(); List.copyOf(naps.values()).forEach(this::end); veils.values().forEach(Anchor::end); veils.clear(); loud.clear(); soft.clear(); }

    // ---- on tiptoe

    private boolean sneaks(Player elf, Talent trait) { return trait != null && elf.isSneaking() && !loud.containsKey(elf.getUniqueId()); }
    /** Whoever is after him already does not forget him because he crouches. */
    @Override public boolean overlooked(LivingEntity monster, Player prey) {
        Talent trait = trait(prey);
        return sneaks(prey, trait) && !controls.boss(monster) && monster.getWorld().equals(prey.getWorld()) && monster.getLocation().distance(prey.getLocation()) > trait.value("near", 1)
                && !(monster instanceof Mob mob && prey.equals(mob.getTarget()));
    }
    /** Whether somebody around would have seen him by now. */
    private boolean missed(Player elf) {
        if (!sneaks(elf, trait(elf))) return false;
        for (Entity entity : elf.getNearbyEntities(WATCHED, WATCHED / 2, WATCHED)) if (entity instanceof Mob monster && targeting.enemy(elf, monster) && overlooked(monster, elf)) return true;
        return false;
    }
    private void noise(Player elf) { Talent trait = trait(elf); if (trait != null) loud.put(elf.getUniqueId(), now() + Math.round(trait.value("quiet", 1) * 20)); }
    @Override public void basicHit(Player source, LivingEntity target, double damage) { super.basicHit(source, target, damage); noise(source); }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) { noise(victim); }
    @Override public void shot(Player source, Projectile projectile) { noise(source); }
    @Override public void casted(Player source, Talent talent) { noise(source); }

    // ---- the curtain

    private boolean veil(Cast cast) {
        Player elf = cast.source; Boon boon = lend(cast);
        boon.ambush = 1 + cast.value("bonus"); boon.taken = 1 - cast.value("less"); boon.landed = target -> show(cast, target.getLocation(), Targeting.flat(elf), new DarkElfVfx.Ambush());
        show(cast, new DarkElfVfx.Curtain());
        later(cast, DarkElfVfx.Curtain.GONE, () -> hub.stealth().hide(elf, cast.ticks("hidden"), () -> {
            int left = (int) (boon.until - now());
            if (alive(cast) && boon(elf, cast.skill) == boon && left > 10) show(cast, elf.getLocation(), Targeting.flat(elf), new DarkElfVfx.Shards(boon.anchor, left));
        }));
        return true;
    }

    // ---- moon powder

    private boolean lull(Cast cast) {
        if (peaceful(cast)) return false;
        Player elf = cast.source; LivingEntity target = targeting.aim(elf, cast.value("range"));
        if (target == null) return noTarget(elf);
        show(cast, new DarkElfNight.Powder(new Anchor(v(elf.getLocation())).turn(v(Targeting.flat(elf))), follow(cast, target, target.getHeight())));
        later(cast, DarkElfNight.Powder.LAND, () -> sleep(cast, target));
        return true;
    }
    private void sleep(Cast cast, LivingEntity target) {
        Player elf = cast.source; int ticks = cast.ticks("seconds");
        if (!targeting.enemy(elf, target)) return;
        boolean dozing = controls.boss(target) || target instanceof Player || !controls.stun(elf, target, ticks);
        if (dozing) { controls.slow(elf, target, cast.value("doze"), ticks); controls.weaken(elf, target, cast.value("doze"), ticks); }
        Nap before = naps.get(target.getUniqueId()); if (before != null) end(before);
        Nap nap = new Nap(cast, target, dozing, now() + ticks, follow(cast, target, 0)); naps.put(target.getUniqueId(), nap);
        show(cast, target.getLocation(), elf.getLocation().toVector().subtract(target.getLocation().toVector()).setY(0), new DarkElfNight.Slumber(nap.anchor, ticks, target.getHeight(), target.getWidth(), dozing));
    }
    private void end(Nap nap) { naps.remove(nap.target.getUniqueId(), nap); nap.anchor.end(); }
    /** Any damage does it, whoever it comes from. The moon that hung over the sleeper falls on his head. */
    private void wake(Nap nap) {
        nap.anchor.phase = DarkElfNight.Slumber.WOKEN; end(nap); if (!nap.dozing) controls.thaw(nap.cast.source, nap.target);
        show(nap.cast, nap.target.getLocation().add(0, nap.target.getHeight(), 0), Targeting.flat(nap.cast.source), new DarkElfNight.Alarm(follow(nap.cast, nap.target, nap.target.getHeight())));
        later(nap.cast, DarkElfNight.Alarm.DROP, () -> hit(nap.cast, nap.target, nap.cast.power()));
    }

    // ---- moths

    private boolean moths(Cast cast) {
        Player elf = cast.source; int ticks = cast.ticks("seconds"); Boon boon = lend(cast); Swarm swarm = new Swarm(boon);
        elf.leaveVehicle();
        boon.anchor.turn(v(Targeting.flat(elf)));
        boon.end = () -> { swarm.over = true; swarm.met.values().forEach(Anchor::end); hub.stealth().reveal(elf); };
        show(cast, new DarkElfNight.Moths(boon.anchor, ticks + 8, 7));
        hub.stealth().hide(elf, ticks, () -> gather(swarm));
        every(cast, 1, 1, ticks - 1, i -> { if (i == ticks - 2) gather(swarm); else flutter(swarm, cast.value("range") / ticks); });
        again(cast, ticks - 1, () -> gather(swarm));
        return true;
    }
    private void flutter(Swarm swarm, double pace) {
        Cast cast = swarm.boon.cast; Player elf = cast.source; Location at = elf.getLocation(); Vector way = at.getDirection().multiply(pace);
        if (!safe(at, way)) { way.setY(Math.min(0, way.getY())); if (!safe(at, way)) way = new Vector(0, safe(at, new Vector()) ? 0 : -pace, 0); }
        elf.setVelocity(way); elf.setFallDistance(0);
        for (LivingEntity target : targeting.around(elf, at, TOUCH, 2)) {
            if (swarm.met.containsKey(target)) continue;
            Anchor clinging = follow(cast, target, target.getHeight() * .4).turn(v(Targeting.flat(elf)));
            swarm.met.put(target, clinging);
            if (swarm.met.size() <= SEEN) show(cast, target.getLocation().add(0, target.getHeight() * .4, 0), Targeting.flat(elf), new DarkElfNight.Clinging(clinging, swarm.boon.anchor, cast.ticks("seconds") + 10, target.getWidth()));
            controls.slow(elf, target, cast.value("slow"), cast.ticks("slowed")); bite(swarm, target);
        }
    }
    /** Half of the damage on touching, the other half when the moths let go. The first one met takes the most. */
    private void bite(Swarm swarm, LivingEntity target) { hit(swarm.boon.cast, target, swarm.boon.cast.power() / 2 * (target.equals(swarm.met.keySet().iterator().next()) ? 1 : SECONDARY)); }
    /** Whether there is something to land on, or in, below the place where this way leads. */
    private boolean safe(Location from, Vector way) {
        Location at = from.clone().add(way.clone().multiply(3)); World world = at.getWorld();
        if (!targeting.loaded(at)) return false;
        for (int y = at.getBlockY(); y >= at.getBlockY() - HIGH && y >= world.getMinHeight(); y--) {
            Block block = world.getBlockAt(at.getBlockX(), y, at.getBlockZ());
            if (block.isLiquid()) return block.getType() != Material.LAVA;
            if (!block.isPassable()) return true;
        }
        return false;
    }
    /** Himself again: the moths come home from everybody they sat on. */
    private void gather(Swarm swarm) {
        if (swarm.over) return;
        swarm.over = true; Player elf = swarm.boon.cast.source;
        swarm.met.keySet().forEach(target -> bite(swarm, target));
        soft.put(elf.getUniqueId(), now() + SOFT); elf.setFallDistance(0); elf.setVelocity(Targeting.flat(elf).multiply(.15));
        show(swarm.boon.cast, new DarkElfNight.Whole());
        end(swarm.boon);
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        super.mitigate(event, victim, attacker, baseline);
        if (boon(victim, "dark_elf_moths") != null || event.getCause() == EntityDamageEvent.DamageCause.FALL && soft.containsKey(victim.getUniqueId())) avert(event);
    }
}
