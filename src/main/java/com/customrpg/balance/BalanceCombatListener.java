package com.customrpg.balance;

import com.customrpg.CustomRPG;
import com.customrpg.managers.MobManager;
import com.customrpg.mobs.MobKind;
import com.customrpg.utils.SkillDamageGuard;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/** Final RPG mitigation runs after racial/skill effects and before virtual-HP projection. */
public final class BalanceCombatListener implements Listener {
    private static final NamespacedKey VERSION = new NamespacedKey("customrpg","mob_balance_version");
    private static final NamespacedKey VANILLA_LEVEL = new NamespacedKey("customrpg","balance_vanilla_level");
    private static final NamespacedKey GROUP = new NamespacedKey("customrpg","balance_group_size");
    private final CustomRPG plugin;
    private final CombatBalance balance;
    private final java.util.function.LongSupplier fireClock;
    private final Map<EntityDamageEvent,ExtraDamageBudget.Reservation> reservations = new IdentityHashMap<>();
    private final Map<EntityDamageEvent,Double> appliedRaw = new IdentityHashMap<>();
    private final ExtraDamageBudget healing=new ExtraDamageBudget(System::currentTimeMillis,.35,.04);
    private final Map<EntityRegainHealthEvent,ExtraDamageBudget.Reservation> healReservations=new IdentityHashMap<>();
    /** Abilities that overlap cannot kill at once. Bosses may ask for more: their big hits are announced and meant to be deadly. */
    private final ExtraDamageBudget monsterSkills=new ExtraDamageBudget(System::currentTimeMillis,2.5,.4),bossSkills=new ExtraDamageBudget(System::currentTimeMillis,4.5,.7);
    private final Map<EntityDamageEvent,ExtraDamageBudget.Reservation> monsterReservations=new IdentityHashMap<>();
    private final Map<EntityDamageEvent,UUID> mobAttacks=new IdentityHashMap<>();
    private final Map<UUID,Long> nextMobAttack=new HashMap<>();
    private record FireOwner(UUID source,long expires,double unit) {}
    private record Hit(UUID source,UUID target) {}
    private static final long BASIC_GATE=200,ENVIRONMENT_GATE=500;
    private final Map<Hit,Long> basicHits=new HashMap<>();
    private final Map<UUID,Long> environmentHits=new HashMap<>();
    private final Map<UUID,FireOwner> fires=new HashMap<>();
    private BukkitTask cleanup;

    public BalanceCombatListener(CustomRPG plugin, CombatBalance balance) { this(plugin,balance,System::currentTimeMillis); }
    BalanceCombatListener(CustomRPG plugin, CombatBalance balance, java.util.function.LongSupplier fireClock) {
        this.plugin=plugin; this.balance=balance; this.fireClock=fireClock;
    }
    public void start() {
        for (Player player:plugin.getServer().getOnlinePlayers()) if (!plugin.getPlayerStatsManager().isDataAvailable(player))
            player.kickPlayer("角色資料遷移失敗；原始檔案保留，請通知管理員。");
        for (var world : plugin.getServer().getWorlds()) for (Entity entity : world.getEntities()) migrateMob(entity);
        cleanup=plugin.getServer().getScheduler().runTaskTimer(plugin,()->{
            balance.cleanup(); healing.prune(); monsterSkills.prune(); bossSkills.prune();
            long now=System.currentTimeMillis(); nextMobAttack.values().removeIf(until->until<now);
            basicHits.values().removeIf(until->until<now); environmentHits.values().removeIf(until->until<now);
            fires.values().removeIf(fire->fire.expires<fireClock.getAsLong());
        },200L,200L);
    }
    public void shutdown() { if (cleanup!=null) cleanup.cancel(); reservations.clear(); appliedRaw.clear(); healReservations.clear(); healing.clear(); monsterSkills.clear(); bossSkills.clear(); monsterReservations.clear(); mobAttacks.clear(); nextMobAttack.clear(); fires.clear(); basicHits.clear(); environmentHits.clear(); balance.shutdown(); }

    public static boolean hostile(Entity entity) { return entity instanceof Enemy && !com.customrpg.utils.ControlledSummons.is(entity); }
    public int level(LivingEntity entity) {
        if (plugin.getMobManager().getCustomMobKey(entity)!=null) return BalanceMigration.level(plugin.getMobManager().getMobLevel(entity));
        return BalanceMigration.level(entity.getPersistentDataContainer().getOrDefault(VANILLA_LEVEL,PersistentDataType.INTEGER,1));
    }
    public InitialBalanceModel.Role role(LivingEntity entity) {
        var kind=kind(entity);
        if (kind!=null) return kind.tier().role;
        return entity instanceof Wither || entity instanceof EnderDragon || entity instanceof Warden
                ? InitialBalanceModel.Role.WILDERNESS_BOSS : InitialBalanceModel.Role.NORMAL;
    }
    private MobKind kind(LivingEntity entity) { return plugin.getMobManager().getMobData(plugin.getMobManager().getCustomMobKey(entity)); }
    double health(LivingEntity mob,int fighters) {
        var kind=kind(mob);
        return kind==null?InitialBalanceModel.mobHealth(level(mob),role(mob),fighters):kind.health(level(mob),fighters);
    }
    /** One ordinary hit of a monster before the victim's defence: level, tier and kind, and what strengthens or weakens it right now. */
    public double hit(LivingEntity mob) {
        var kind=kind(mob);
        double hit=kind==null?InitialBalanceModel.mobRawDamage(level(mob),role(mob)):kind.hit(level(mob)),sum=1,product=1;
        var strength=mob.getAttribute(Attribute.ATTACK_DAMAGE);
        // The weapon it holds is only for show, and so is everything else that comes from vanilla.
        if (strength!=null) for (var modifier:strength.getModifiers()) if (!NamespacedKey.MINECRAFT.equals(modifier.getKey().getNamespace())) {
            if (modifier.getOperation()==AttributeModifier.Operation.ADD_SCALAR) sum+=modifier.getAmount();
            else if (modifier.getOperation()==AttributeModifier.Operation.MULTIPLY_SCALAR_1) product*=1+modifier.getAmount();
        }
        return hit*Math.max(0,sum*product);
    }
    public void migrateMob(Entity entity) {
        if (!(entity instanceof LivingEntity mob) || entity instanceof Player || mob.isDead()) return;
        String key=plugin.getMobManager().getCustomMobKey(mob);
        if (key==null&&!hostile(mob)) return;
        // Hurt frames would make every skill cancel the weapon swings of a whole party.
        mob.setMaximumNoDamageTicks(0);
        var pdc=mob.getPersistentDataContainer();
        if (Integer.valueOf(BalanceMigration.VERSION).equals(pdc.get(VERSION,PersistentDataType.INTEGER))) return;
        double fraction=MobManager.hasVirtualHP(mob)?MobManager.getVirtualCurrentHP(mob)/MobManager.getVirtualMaxHP(mob)
                :mob.getHealth()/Math.max(.01,mob.getMaxHealth());
        if (key==null) {
            int zoneLevel=plugin.getWorldZoneManager()==null?1:plugin.getWorldZoneManager().getBaseLevel(mob.getLocation());
            pdc.set(VANILLA_LEVEL,PersistentDataType.INTEGER,BalanceMigration.level(zoneLevel));
        }
        double hp=health(mob,1);
        MobManager.applyMobMaxHealth(mob,hp);
        double remaining=hp*Math.clamp(fraction,0,1);
        if (MobManager.hasVirtualHP(mob)) MobManager.setVirtualCurrentHP(mob,remaining);
        else mob.setHealth(Math.max(.01,Math.min(mob.getMaxHealth(),remaining)));
        pdc.set(VERSION,PersistentDataType.INTEGER,BalanceMigration.VERSION);
    }
    @EventHandler public void onLoad(EntitiesLoadEvent event) { event.getEntities().forEach(this::migrateMob); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onSpawn(CreatureSpawnEvent event) { migrateMob(event.getEntity()); }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player) || !(event.getProjectile() instanceof Projectile shot)) return;
        var attack=balance.calculate(player,event.getBow(),1,event.getForce());
        if (plugin.getPlayerStatsManager().getStats(player).getLevel()<attack.requiredLevel()) { event.setCancelled(true); return; }
        balance.snapshot(shot,attack);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow shot) || !(shot.getShooter() instanceof Player player)) return;
        var item=shot instanceof Trident trident?trident.getItemStack():player.getInventory().getItemInMainHand();
        var attack=balance.calculate(player,item,1,1);
        if (plugin.getPlayerStatsManager().getStats(player).getLevel()<attack.requiredLevel()) { event.setCancelled(true); return; }
        balance.snapshot(shot,attack);
    }

    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
    public void startDamage(EntityDamageByEntityEvent event) {
        if(SkillDamageGuard.isTransfer(event.getEntity()))return;
        Player source=CombatBalance.playerSource(event.getDamager());
        if (source==null) return;
        var direct=balance.directBasic(source);
        if (direct!=null && !SkillDamageGuard.isFireTick(source)) { event.setDamage(direct.damage()); balance.record(event,source,direct); return; }
        if (!SkillDamageGuard.isSkillDamage(source)) {
            // One volley or one burst of clicks is one basic hit; mobs no longer have hurt frames to enforce that.
            var key=new Hit(source.getUniqueId(),event.getEntity().getUniqueId());
            long now=System.currentTimeMillis();
            if (basicHits.getOrDefault(key,0L)>now) { event.setCancelled(true); return; }
            if (basicHits.size()<4096) basicHits.put(key,now+BASIC_GATE);
        }
        if (event.getDamager() instanceof Projectile shot && !SkillDamageGuard.isSkillDamage(source)) {
            Double raw=shot.getPersistentDataContainer().get(CombatBalance.SHOT_DAMAGE,PersistentDataType.DOUBLE);
            Double dps=shot.getPersistentDataContainer().get(CombatBalance.SHOT_DPS,PersistentDataType.DOUBLE);
            if (raw!=null&&dps!=null&&Double.isFinite(raw)&&Double.isFinite(dps)) {
                double pierce=shot.getPersistentDataContainer().getOrDefault(CombatBalance.SHOT_PIERCE,PersistentDataType.DOUBLE,0.0);
                event.setDamage(raw); balance.record(event,source,raw,dps,pierce);
            }
        }
    }

    /** Whoever does a real part of the damage counts, at the start or later. Spectators do not, and nobody who leaves takes his part away. */
    private void lockGroup(LivingEntity mob) {
        if (role(mob)!=InitialBalanceModel.Role.GROUP_BOSS) return;
        int locked=mob.getPersistentDataContainer().getOrDefault(GROUP,PersistentDataType.INTEGER,0);
        if (locked>=8) return;
        int fighting=plugin.getKillCredit()==null?1:Math.clamp(plugin.getKillCredit().contributors(mob),1,8);
        if (fighting>locked) scale(mob,fighting);
    }
    /** The wounds it already has stay the same part of its health. */
    private void scale(LivingEntity mob, int count) {
        double fraction=MobManager.getVirtualCurrentHP(mob)/Math.max(.01,MobManager.getVirtualMaxHP(mob));
        MobManager.applyMobMaxHealth(mob,health(mob,count));
        if (MobManager.hasVirtualHP(mob)) MobManager.setVirtualCurrentHP(mob,MobManager.getVirtualMaxHP(mob)*fraction);
        else mob.setHealth(Math.max(.01,mob.getMaxHealth()*fraction));
        mob.getPersistentDataContainer().set(GROUP,PersistentDataType.INTEGER,count);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target)) return;
        if(SkillDamageGuard.isTransfer(target)){
            if(target instanceof Player p&&!plugin.getPlayerStatsManager().isDataAvailable(p)){event.setCancelled(true);return;}
            removeNativeArmor(event);return;
        }
        boolean custom=plugin.getMobManager().getCustomMobKey(target)!=null;
        if (custom||hostile(target)) migrateMob(target);
        Player source=null;
        LivingEntity mobSource=null;
        if (event instanceof EntityDamageByEntityEvent attack) {
            source=CombatBalance.playerSource(attack.getDamager());
            if (attack.getDamager() instanceof LivingEntity living) mobSource=living;
            else if (attack.getDamager() instanceof Projectile shot && shot.getShooter() instanceof LivingEntity living) mobSource=living;
            if (source!=null) {
                if (!plugin.getPlayerStatsManager().isDataAvailable(source)||talents()!=null&&talents().controls().stunned(source)&&!SkillDamageGuard.isPeriodic(source)) { event.setCancelled(true); return; }
                if (custom) lockGroup(target);
                var pending=balance.pending(event);
                if (pending==null && attack.getDamager() instanceof AbstractArrow shot
                        && !SkillDamageGuard.isSkillDamage(source)) {
                    Double raw=shot.getPersistentDataContainer().get(CombatBalance.SHOT_DAMAGE,PersistentDataType.DOUBLE);
                    Double dps=shot.getPersistentDataContainer().get(CombatBalance.SHOT_DPS,PersistentDataType.DOUBLE);
                    if (raw==null||dps==null||!Double.isFinite(raw)||!Double.isFinite(dps)) {
                        // Old arrows cannot acquire the currently held weapon's new damage.
                        event.setCancelled(true); return;
                    }
                    event.setDamage(raw); balance.record(event,source,raw,dps); pending=balance.pending(event);
                }
                if (pending!=null) {
                    double requested=event.getDamage();
                    double armor=target instanceof Player victim?InitialBalanceModel.reduction(plugin.getPlayerStatsManager().getStats(victim).getLevel(),
                            plugin.getPlayerStatsManager().getStats(victim).getTotalDefense()+plugin.getPlayerStatsManager().getStats(victim).getBonusDefenseValue())
                            :(custom||hostile(target)?role(target).reduction:0);
                    requested+=requested*armor*Math.clamp(pending.pierce(),0,1)/Math.max(.01,1-armor);
                    if (attack.getDamager().hasMetadata("balanced_extra_arrow")) requested+=Math.max(0,attack.getDamager().getMetadata("balanced_extra_arrow").getFirst().asDouble());
                    double extra=Math.max(0,requested-pending.damage());
                    if (extra>0) {
                        var permit=balance.extras().reserve(source.getUniqueId(),target.getUniqueId(),extra,pending.baselineDps());
                        reservations.put(event,permit); event.setDamage(Math.min(requested,pending.damage()+permit.damage(pending.baselineDps())));
                    }
                } else {
                    double unit=SkillDamageGuard.unit(source), baseline=unit>0?unit:balance.swingSecond(source);
                    double requested=event.getDamage()*(SkillDamageGuard.isNormalized(source)?1:
                            Math.sqrt(InitialBalanceModel.referenceDps(plugin.getPlayerStatsManager().getStats(source).getLevel())/InitialBalanceModel.referenceDps(1)));
                    requested*=talents()==null?1:talents().controls().incoming(target);
                    // Skills are made to fell monsters. Between players they stay on a level with weapons.
                    if (unit>0&&target instanceof Player) { double more=balance.skillPower(); requested/=more; baseline/=more; }
                    var permit=balance.pool(SkillDamageGuard.pool(source)).reserve(source.getUniqueId(),target.getUniqueId(),requested,baseline);
                    reservations.put(event,permit);
                    event.setDamage(Math.max(permit.damage(baseline),Math.min(requested,baseline)*DamagePool.FLOOR));
                }
            } else if (mobSource!=null && (plugin.getMobManager().getCustomMobKey(mobSource)!=null||hostile(mobSource))) {
                migrateMob(mobSource);
                double base=hit(mobSource);
                boolean skill=SkillDamageGuard.isSkillDamage(mobSource);
                if (skill) {
                    boolean boss=role(mobSource).healthMultiplier>InitialBalanceModel.Role.ELITE.healthMultiplier;
                    double requested=Math.max(0,SkillDamageGuard.monsterDamage(mobSource,event.getDamage()));
                    var permit=(boss?bossSkills:monsterSkills).reserve(mobSource.getUniqueId(),target.getUniqueId(),requested,base);
                    monsterReservations.put(event,permit); event.setDamage(permit.damage(base));
                } else {
                    boolean explosion=event.getCause()==EntityDamageEvent.DamageCause.ENTITY_EXPLOSION;
                    if (!explosion&&nextMobAttack.getOrDefault(mobSource.getUniqueId(),0L)>System.currentTimeMillis()) { event.setCancelled(true); return; }
                    if (!explosion) mobAttacks.put(event,mobSource.getUniqueId());
                    if (plugin.getMobManager().getCustomMobKey(mobSource)==null) {
                        @SuppressWarnings("deprecation") double original=event.getOriginalDamage(EntityDamageEvent.DamageModifier.BASE);
                        event.setDamage(base*(original>0?Math.clamp(event.getDamage()/original,.01,2.5):1));
                    }
                    // Fist, sword, arrow and trident of our monsters are worth the same on every difficulty. An explosion fades with distance.
                    else event.setDamage(explosion?base*Math.clamp(event.getDamage()/20,.1,2):base);
                }
            }
        } else if ((target instanceof Player || custom || hostile(target)) && environment(event.getCause())) {
            if (!(target instanceof Player)) {
                long now=System.currentTimeMillis();
                if (environmentHits.getOrDefault(target.getUniqueId(),0L)>now) { event.setCancelled(true); return; }
                environmentHits.put(target.getUniqueId(),now+ENVIRONMENT_GATE);
            }
            // An empty stomach makes slow and weak, but nobody dies of it while reading a sign.
            if (event.getCause()==EntityDamageEvent.DamageCause.STARVATION&&target.getHealth()<=target.getMaxHealth()*HUNGRY) { event.setCancelled(true); return; }
            double environmentalHp=target instanceof Player?target.getMaxHealth():InitialBalanceModel.mobHealth(level(target),InitialBalanceModel.Role.NORMAL,1);
            event.setDamage(event.getDamage()*environmentalHp/20);
        }
        if (target instanceof Player player && !plugin.getPlayerStatsManager().isDataAvailable(player)) { event.setCancelled(true); return; }
        double reduction=0,beyond=1;
        if (target instanceof Player player && (source!=null||event instanceof EntityDamageByEntityEvent)) {
            var stats=plugin.getPlayerStatsManager().getStats(player);
            beyond=BalancePlayerRules.beyondLimit(stats);
            reduction=InitialBalanceModel.reduction(stats.getLevel(),stats.getTotalDefense()+stats.getBonusDefenseValue());
        } else if (custom||hostile(target)) reduction=role(target).reduction;
        // A shield stops what comes from the front. What already burns or poisons its bearer it cannot stop.
        if (custom&&source!=null&&plugin.getMobBrains()!=null&&!SkillDamageGuard.isPeriodic(source)) reduction=1-(1-reduction)*plugin.getMobBrains().guarded(target,source.getLocation());
        double raw=event.getDamage();
        if (!Double.isFinite(raw)||raw<=0) { event.setCancelled(true); return; }
        double minimum=0;
        if (source!=null&&balance.pending(event)!=null) minimum=balance.pending(event).damage()*.25;
        else if (mobSource!=null&&(hostile(mobSource)||plugin.getMobManager().getCustomMobKey(mobSource)!=null))
            minimum=Math.min(raw,hit(mobSource)*.25);
        event.setDamage(Math.max(minimum,raw*(1-reduction))/beyond);
        if (event instanceof EntityDamageByEntityEvent || source!=null || custom || hostile(target)) removeNativeArmor(event);
        var talents=talents();
        if (talents!=null) {
            double outgoing=mobSource==null?1:talents.controls().outgoing(mobSource);
            if (outgoing!=1) event.setDamage(event.getDamage()*outgoing);
            if (target instanceof Player victim) {
                talents.mitigate(event,victim,mobSource,com.customrpg.utils.TalentMitigation.baseline(event,raw)*outgoing/beyond);
                // Nothing saves anybody from the command of an admin.
                if (event.getCause()!=EntityDamageEvent.DamageCause.KILL&&event.getFinalDamage()>=victim.getHealth()&&talents.lastStand(event,victim)) { event.setCancelled(true); return; }
                talents.share(event,victim,mobSource);
            }
        }
        appliedRaw.put(event,event.getFinalDamage());
    }

    /** The share of health hunger cannot take. */
    private static final double HUNGRY=.3;
    /** Seconds of reference DPS per burn tick, which comes once a second. */
    public static final double BURN_TICK=.12;
    private static boolean environment(EntityDamageEvent.DamageCause cause) {
        return switch(cause) {
            case FALL,FIRE,FIRE_TICK,LAVA,DROWNING,SUFFOCATION,FREEZE,HOT_FLOOR,CONTACT,POISON,WITHER,STARVATION,FLY_INTO_WALL,VOID,BLOCK_EXPLOSION -> true;
            default -> false;
        };
    }
    @SuppressWarnings("deprecation")
    public static void removeNativeArmor(EntityDamageEvent event) {
        for (var modifier : new EntityDamageEvent.DamageModifier[]{EntityDamageEvent.DamageModifier.ARMOR,
                EntityDamageEvent.DamageModifier.MAGIC,EntityDamageEvent.DamageModifier.RESISTANCE})
            if (event.isApplicable(modifier)) event.setDamage(modifier,0);
        if (event.getEntity() instanceof LivingEntity target && event.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION)) {
            double beforeAbsorption=event.getFinalDamage()-event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION);
            event.setDamage(EntityDamageEvent.DamageModifier.ABSORPTION,-Math.min(target.getAbsorptionAmount(),Math.max(0,beforeAbsorption)));
        }
        // Native shield blocking and absorption remain effective and are consumed by Paper.
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void afterDamage(EntityDamageEvent event) {
        com.customrpg.utils.TalentMitigation.finish(event);
        boolean accepted=!event.isCancelled()&&event.getFinalDamage()>0;
        var permit=reservations.remove(event); if (permit!=null) permit.finish(accepted);
        var monster=monsterReservations.remove(event); if (monster!=null) monster.finish(accepted);
        UUID mob=mobAttacks.remove(event); if (accepted&&mob!=null) nextMobAttack.put(mob,System.currentTimeMillis()+1800);
        Double rpg=appliedRaw.remove(event);
        if (accepted) {
            if (event.getEntity() instanceof Player player) balance.mark(player);
            if (event instanceof EntityDamageByEntityEvent attack) {
                Player source=CombatBalance.playerSource(attack.getDamager()); if (source!=null) balance.mark(source);
                if (talents()!=null&&event.getEntity() instanceof LivingEntity target) {
                    double dealt=CombatBalance.rpgFinalDamage(event);
                    if (source!=null&&balance.pending(event)!=null) talents().basicHit(source,target,dealt);
                    if (target instanceof Player victim&&!SkillDamageGuard.isTransfer(victim)) {
                        LivingEntity attacker=attack.getDamager() instanceof LivingEntity living?living
                                :attack.getDamager() instanceof Projectile shot&&shot.getShooter() instanceof LivingEntity living?living:null;
                        if (attacker!=null&&!attacker.equals(victim)) talents().hurt(victim,attacker,dealt);
                    }
                }
                var config=plugin.getConfigManager()==null?null:plugin.getConfigManager().getConfig("config/config.yml");
                if (config!=null&&config.getBoolean("balance.debug-damage",false)) plugin.getLogger().info("[Balance:v2] source="+attack.getDamager().getUniqueId()
                        +" target="+event.getEntity().getUniqueId()+" rpgDamage="+rpg+" nativeDamage="+event.getFinalDamage());
            }
        }
        balance.finish(event);
        balance.runAccepted(event,accepted);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onHeal(EntityRegainHealthEvent event) {
        if (!(event.getEntity() instanceof Player player)) { weakenHealing(event);return; }
        if (balance.isPotionHeal(event)) {weakenHealing(event);return;} // Fixed consumable amount, separate shared potion cooldown.
        if (event.getRegainReason()==EntityRegainHealthEvent.RegainReason.SATIATED) {
            event.setCancelled(true); // One out-of-combat recovery timer owns passive healing.
        } else if (event.getRegainReason()==EntityRegainHealthEvent.RegainReason.MAGIC
                || event.getRegainReason()==EntityRegainHealthEvent.RegainReason.MAGIC_REGEN) {
            event.setAmount(Math.min(player.getMaxHealth()*.25,event.getAmount()*player.getMaxHealth()/20));
        } else event.setAmount(Math.min(event.getAmount(),player.getMaxHealth()*.25));
        if (!event.isCancelled()&&balance.inCombat(player)) {
            var permit=healing.reserve(player.getUniqueId(),player.getUniqueId(),event.getAmount(),player.getMaxHealth());
            event.setAmount(permit.damage(player.getMaxHealth())); healReservations.put(event,permit);
        }
        weakenHealing(event);
    }
    private com.customrpg.talents.runtime.TalentRuntimes talents() { return plugin.getTalentRuntimes(); }
    private void weakenHealing(EntityRegainHealthEvent event) {
        if (talents()!=null&&event.getEntity() instanceof LivingEntity living) event.setAmount(event.getAmount()*talents().controls().healing(living));
    }
    /** A skill in the middle of a swing must not reset the swing. */
    @EventHandler(ignoreCancelled=true)
    public void onSwingReset(com.destroystokyo.paper.event.player.PlayerAttackEntityCooldownResetEvent event) {
        if (SkillDamageGuard.isSkillDamage(event.getPlayer())&&balance.directBasic(event.getPlayer())==null) event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void afterHeal(EntityRegainHealthEvent event) {
        var permit=healReservations.remove(event); if (permit!=null) permit.finish(!event.isCancelled()&&event.getAmount()>0);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onDurability(PlayerItemDamageEvent event) {
        String material=event.getItem().getType().name();
        if (event.getDamage()<=0 || !(material.endsWith("_HELMET")||material.endsWith("_CHESTPLATE")
                ||material.endsWith("_LEGGINGS")||material.endsWith("_BOOTS")||material.equals("SHIELD"))) return;
        // RPG HP/damage units must not make armor and shields disintegrate after a handful of ordinary hits.
        event.setDamage(Math.max(1,(int)Math.ceil(event.getDamage()*20.0/Math.max(20,event.getPlayer().getMaxHealth()))));
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { balance.forgetOldFights(); }
    @EventHandler public void onDeath(EntityDeathEvent event) {
        UUID id=event.getEntity().getUniqueId(); nextMobAttack.remove(id); fires.remove(id);
        balance.forgetTarget(id); monsterSkills.remove(id); bossSkills.remove(id); environmentHits.remove(id);
    }
    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
    public void attributeFireTick(EntityDamageEvent event) {
        if (event.isCancelled() || event instanceof EntityDamageByEntityEvent
                || event.getCause()!=EntityDamageEvent.DamageCause.FIRE_TICK
                || !(event.getEntity() instanceof LivingEntity target)) return;
        FireOwner fire=fires.get(target.getUniqueId());
        if (fire==null) return;
        if (fire.expires<=fireClock.getAsLong()) { fires.remove(target.getUniqueId()); return; }
        Player source=plugin.getServer().getPlayer(fire.source);
        // The nested hit carries the player in the actual DamageSource, not just a reward metadata tag.
        event.setCancelled(true);
        if (source==null || !source.isOnline() || source.isDead() || !source.getWorld().equals(target.getWorld())
                || target.isDead()) return;
        // Burning belongs to the one who lit it: it scales with that player, not with how much health the target has.
        // Between players it is the plain fire of the game.
        double unit=target instanceof Player?0:fire.unit;
        double amount=target instanceof Player victim?event.getDamage()*victim.getMaxHealth()/20:BURN_TICK*(unit>0?unit:balance.swingSecond(source));
        if (Double.isFinite(amount) && amount>0) SkillDamageGuard.damageFireTick(target,amount,source,unit);
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onIgnite(EntityCombustEvent event) {
        if (event.isCancelled() || !Float.isFinite(event.getDuration()) || event.getDuration()<=0) return;
        Player source=event instanceof EntityCombustByEntityEvent ignition?CombatBalance.playerSource(ignition.getCombuster()):null;
        UUID id=event.getEntity().getUniqueId();
        if (source==null) { fires.remove(id); return; }
        if (fires.containsKey(id) || fires.size()<4096) fires.put(id,
                new FireOwner(source.getUniqueId(),fireClock.getAsLong()+(long)(Math.min(10,event.getDuration())*1000)+1000,balance.kindling()));
    }
}
