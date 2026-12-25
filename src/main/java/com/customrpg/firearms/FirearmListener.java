package com.customrpg.firearms;

import com.customrpg.CustomRPG;
import com.customrpg.balance.BalanceItemRules;
import com.customrpg.managers.WeaponManager;
import com.customrpg.utils.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.*;
import org.bukkit.util.RayTraceResult;
import java.util.*;
import java.util.function.LongSupplier;

/** Crossbow-backed firearms are ammo-free, ray-traced basic attacks, with one cooldown per shooter. */
public final class FirearmListener implements Listener {
    private final CustomRPG plugin;
    private final FirearmVisuals visuals;
    private final LongSupplier clock;
    private final Map<UUID,Long> nextShot=new HashMap<>();
    public FirearmListener(CustomRPG plugin) { this(plugin,new FirearmVisuals(plugin),System::currentTimeMillis); }
    FirearmListener(CustomRPG plugin,FirearmVisuals visuals,LongSupplier clock) { this.plugin=plugin; this.visuals=visuals; this.clock=clock; }
    public void start() { visuals.start(); }
    private WeaponManager.WeaponData firearm(ItemStack item) {
        if(item==null||item.getType()!=Material.CROSSBOW) return null;
        String key=plugin.getWeaponManager().getWeaponKey(item);
        var data=key==null?null:plugin.getWeaponManager().getWeaponData(key);
        return data!=null&&data.getCategory()==WeaponManager.WeaponCategory.FIREARM?data:null;
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void interact(PlayerInteractEvent event) {
        if(event.useItemInHand()==Event.Result.DENY) return;
        var item=event.getItem(); var data=firearm(item); if(data==null) return;
        Action action=event.getAction();
        if(action==Action.RIGHT_CLICK_AIR||action==Action.RIGHT_CLICK_BLOCK) {
            event.setUseItemInHand(Event.Result.DENY); return;
        }
        if(event.getHand()!=EquipmentSlot.HAND) return;
        if(action!=Action.LEFT_CLICK_AIR&&action!=Action.LEFT_CLICK_BLOCK) return;
        if(action==Action.LEFT_CLICK_BLOCK&&event.useInteractedBlock()==Event.Result.DENY) return;
        event.setCancelled(true); shoot(event.getPlayer(),item,data);
    }
    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
    public void melee(EntityDamageByEntityEvent event) {
        if(!(event.getDamager() instanceof Player player)||SkillDamageGuard.isSkillDamage(player)) return;
        var item=player.getInventory().getItemInMainHand(); var data=firearm(item); if(data==null) return;
        event.setCancelled(true); shoot(player,item,data);
    }
    private void shoot(Player player,ItemStack item,WeaponManager.WeaponData data) {
        if(!player.isOnline()||player.isDead()||player.getGameMode()==GameMode.SPECTATOR
                ||!plugin.getPlayerStatsManager().isDataAvailable(player)) return;
        if(plugin.getPlayerStatsManager().getStats(player).getLevel()<data.getMinLevel()) {
            player.sendMessage("§c需要等級 "+data.getMinLevel()+" 才能使用這把火槍。"); return;
        }
        long now=clock.getAsLong(); if(now<nextShot.getOrDefault(player.getUniqueId(),Long.MIN_VALUE)) return;
        long interval=(long)Math.ceil(1000/BalanceItemRules.weapon(data.getCategory()).attacksPerSecond);
        nextShot.put(player.getUniqueId(),now+interval);
        Location start=player.getEyeLocation().clone(); var direction=start.getDirection().normalize();
        double configured=data.getDoubleExtra("firearm-range",28);
        double range=Double.isFinite(configured)?Math.clamp(configured,4,64):28;
        RayTraceResult ray=start.getWorld().rayTrace(start,direction,range,FluidCollisionMode.NEVER,true,0.12,
                entity->entity!=player&&entity instanceof LivingEntity living&&!living.isDead()&&living.isValid()
                        &&!(living instanceof ArmorStand)&&!ControlledSummons.is(living)
                        &&(!(living instanceof Player p)||p.getGameMode()!=GameMode.CREATIVE&&p.getGameMode()!=GameMode.SPECTATOR));
        Location end=ray==null?start.clone().add(direction.clone().multiply(range)):ray.getHitPosition().toLocation(start.getWorld());
        if(ray!=null&&ray.getHitEntity() instanceof LivingEntity target&&canDamage(player,target)) {
            var attack=plugin.getCombatBalance().calculate(player,item,1,1,target);
            int previous=target.getNoDamageTicks(); target.setNoDamageTicks(0);
            try { plugin.getCombatBalance().basicDamage(target,player,attack); }
            finally { target.setNoDamageTicks(Math.max(previous,target.getNoDamageTicks())); }
        }
        try { visuals.show(player,start,end); }
        catch(RuntimeException error) { plugin.getLogger().fine("Firearm visual unavailable: "+error.getMessage()); }
    }
    private boolean canDamage(Player source,LivingEntity target) {
        if(target.isInvulnerable()||protectedAt(source.getLocation())||protectedAt(target.getLocation())) return false;
        if(target instanceof Tameable pet&&pet.isTamed()) return false;
        if(target instanceof Player other) {
            if(!source.getWorld().getPVP()) return false;
            var board=source.getScoreboard(); var team=board==null?null:board.getEntryTeam(source.getName());
            if(team!=null&&team.hasEntry(other.getName())&&!team.allowFriendlyFire()) return false;
        }
        return true;
    }
    private boolean protectedAt(Location at) {
        return plugin.getSafeZoneManager()!=null&&plugin.getSafeZoneManager().isInSafeZone(at)
                ||plugin.getProtectionAreaManager()!=null&&plugin.getProtectionAreaManager().isInProtectedArea2D(at);
    }
    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
    public void vanillaShot(EntityShootBowEvent event) { if(firearm(event.getBow())!=null) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void durability(PlayerItemDamageEvent event) { if(firearm(event.getItem())!=null) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void mining(BlockDamageEvent event) { if(firearm(event.getItemInHand())!=null) event.setCancelled(true); }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void visualDamage(EntityDamageEvent event) {
        if(VisualActors.is(event.getEntity())||event instanceof EntityDamageByEntityEvent attack&&VisualActors.is(attack.getDamager())) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void visualTarget(EntityTargetLivingEntityEvent event) {
        if(VisualActors.is(event.getEntity())&&event.getTarget()!=null&&!VisualActors.is(event.getTarget())) event.setCancelled(true);
    }
    @EventHandler public void visualDeath(EntityDeathEvent event) {
        if(VisualActors.is(event.getEntity())) { event.getDrops().clear(); event.setDroppedExp(0); }
    }
    @EventHandler public void load(EntitiesLoadEvent event) { event.getEntities().stream().filter(VisualActors::is).forEach(Entity::remove); }
    @EventHandler public void quit(PlayerQuitEvent event) { nextShot.remove(event.getPlayer().getUniqueId()); visuals.clear(event.getPlayer().getUniqueId()); }
    @EventHandler public void worldChange(PlayerChangedWorldEvent event) { visuals.clear(event.getPlayer().getUniqueId()); }
    public void shutdown() { visuals.shutdown(); nextShot.clear(); }
}
