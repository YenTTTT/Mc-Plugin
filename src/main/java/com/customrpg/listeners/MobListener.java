package com.customrpg.listeners;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.balance.VirtualHealthProjection;
import com.customrpg.managers.MobManager;
import com.customrpg.mobs.MobKind;
import com.customrpg.mobs.MobRewards;
import com.customrpg.utils.ControlledSummons;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;

import java.util.*;

/**
 * The rules our monsters live by: whom they hunt, what cannot harm or change them, and what their death is worth.
 * It is registered after all other listeners, because health beyond 1024 is settled with the final damage.
 */
public final class MobListener implements Listener {
    /** The map is full of magma, fire, water and low ceilings that belong to the monsters' homes, and players must not let them do their work. */
    private static final Set<DamageCause> HOME = EnumSet.of(DamageCause.FIRE, DamageCause.FIRE_TICK, DamageCause.LAVA, DamageCause.HOT_FLOOR, DamageCause.CAMPFIRE,
            DamageCause.CONTACT, DamageCause.FREEZE, DamageCause.DROWNING, DamageCause.DRYOUT, DamageCause.CRAMMING, DamageCause.SUFFOCATION);
    private final CustomRPG plugin;
    private final MobManager mobs;
    private final MobRewards rewards;
    private final VirtualHealthProjection projection = new VirtualHealthProjection();
    private UUID bitten;
    private int bittenTick;

    public MobListener(CustomRPG plugin, MobManager mobs, MobRewards rewards) { this.plugin = plugin; this.mobs = mobs; this.rewards = rewards; }

    private boolean ours(Entity entity) { return mobs.getCustomMobKey(entity) != null; }
    /** Players and what fights for them. */
    private static boolean friend(Entity entity) { return entity instanceof Player || ControlledSummons.is(entity) || entity instanceof Tameable pet && pet.isTamed(); }
    /** Who is behind an arrow or a ball of fire. */
    private static Entity origin(Entity direct) { return direct instanceof Projectile shot && shot.getShooter() instanceof Entity shooter ? shooter : direct; }

    // ---- health beyond 1024

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void projectDamage(EntityDamageEvent event) { projection.projectDamage(event); }
    @EventHandler(priority = EventPriority.MONITOR) public void commitDamage(EntityDamageEvent event) { projection.commitDamage(event); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void projectHeal(EntityRegainHealthEvent event) { projection.projectHeal(event); }
    @EventHandler(priority = EventPriority.MONITOR) public void commitHeal(EntityRegainHealthEvent event) { projection.commitHeal(event); }

    // ---- friends and foes

    /** Our monsters go for players and their companions only. Golems, wolves and other monsters leave them alone and are left alone. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true) public void onTarget(EntityTargetEvent event) {
        Entity hunter = event.getEntity(), prey = event.getTarget();
        if (prey != null && (ours(hunter) ? !friend(prey) || begins(hunter, event.getReason()) : ours(prey) && !friend(hunter))) event.setCancelled(true);
    }
    /** Somebody patient who picks a fight without having been struck. */
    private boolean begins(Entity hunter, EntityTargetEvent.TargetReason why) {
        return why != EntityTargetEvent.TargetReason.TARGET_ATTACKED_ENTITY && why != EntityTargetEvent.TargetReason.CUSTOM
                && mobs.getMobData(mobs.getCustomMobKey(hunter)) instanceof MobKind kind && kind.is(MobKind.PATIENT);
    }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onHarm(EntityDamageEvent event) {
        if (!ours(event.getEntity())) return;
        if (event instanceof EntityDamageByEntityEvent hit) {
            if (origin(hit.getDamager()) instanceof LivingEntity attacker && !friend(attacker)) event.setCancelled(true);
        } else if (HOME.contains(event.getCause())) event.setCancelled(true);
    }

    // ---- an ordinary hit does its damage and nothing else; what burns, slows or poisons is announced by an ability

    @EventHandler(ignoreCancelled = true) public void onShoot(EntityShootBowEvent event) {
        if (ours(event.getEntity()) && event.getProjectile() instanceof Arrow arrow) arrow.clearCustomEffects();
    }
    @EventHandler(ignoreCancelled = true) public void onIgnite(EntityCombustByEntityEvent event) {
        if (ours(origin(event.getCombuster()))) event.setCancelled(true);
    }
    /** Vanilla adds poison, hunger or decay right after the bite, without saying whose it is. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onBite(EntityDamageByEntityEvent event) {
        if (!ours(event.getDamager())) return;
        bitten = event.getEntity().getUniqueId();
        bittenTick = plugin.getServer().getCurrentTick();
    }
    @EventHandler(ignoreCancelled = true) public void onBiteEffect(EntityPotionEffectEvent event) {
        if (event.getCause() == EntityPotionEffectEvent.Cause.ATTACK && event.getEntity().getUniqueId().equals(bitten)
                && plugin.getServer().getCurrentTick() == bittenTick) event.setCancelled(true);
    }

    // ---- they stay what they are and where they are

    @EventHandler(ignoreCancelled = true) public void onTransform(EntityTransformEvent event) { if (ours(event.getEntity())) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onSplit(SlimeSplitEvent event) { if (ours(event.getEntity())) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onEnterVehicle(VehicleEnterEvent event) { if (ours(event.getEntered())) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onChangeBlock(EntityChangeBlockEvent event) { if (ours(event.getEntity())) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onExplode(EntityExplodeEvent event) { if (ours(origin(event.getEntity()))) event.blockList().clear(); }
    /** No name tags, leads, shears, bones or boats. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void onTouch(PlayerInteractEntityEvent event) {
        if (ours(event.getRightClicked())) event.setCancelled(true);
    }

    // ---- death

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void onDeath(EntityDeathEvent event) {
        LivingEntity mob = event.getEntity();
        if (mob instanceof Player || ControlledSummons.is(mob)) return;
        boolean ours = ours(mob);
        if (ours) { event.getDrops().clear(); event.setDroppedExp(0); }
        Player killer = killer(event);
        if (killer == null) return;
        if (!ours) { rewards.vanilla(mob, killer); return; }
        String id = mobs.getCustomMobKey(mob);
        var slain = plugin.getKillCredit().slain(mob, id, mobs.getMobTier(mob), mobs.getMobLevel(mob), killer);
        var kind = mobs.getMobData(id);
        if (kind != null && !mobs.isSummoned(mob)) rewards.slain(kind, slain);
    }
    /** Who struck last, or else who did most of the work: a monster that falls to its death belongs to those who drove it there. */
    private Player killer(EntityDeathEvent event) {
        Player last = event.getEntity().getKiller();
        if (last == null) last = CombatBalance.playerSource(event.getDamageSource().getCausingEntity());
        if (last != null) return last;
        var fighters = plugin.getKillCredit().fighters(event.getEntity(), null);
        return fighters.isEmpty() ? null : fighters.getFirst();
    }
    @EventHandler(priority = EventPriority.LOWEST) public void onQuit(PlayerQuitEvent event) { rewards.pay(event.getPlayer().getUniqueId()); }
}
