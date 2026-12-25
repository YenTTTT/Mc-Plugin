package com.customrpg.balance;

import com.customrpg.CustomRPG;
import com.customrpg.managers.*;
import com.customrpg.players.PlayerStats;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.*;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BalanceCombatListenerTest {
    CustomRPG plugin; Player player; PlayerStats stats; Zombie mob; MobManager mobs;
    CombatBalance balance; BalanceCombatListener listener; ItemStack item;
    @BeforeEach void setup() {
        plugin=mock(CustomRPG.class); when(plugin.getConfig()).thenReturn(new org.bukkit.configuration.file.YamlConfiguration()); player=mock(Player.class); when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        stats=new PlayerStats(); stats.setLevel(60); stats.setStrength(106); stats.setEquipmentStrength(23);
        stats.setVitality(44); stats.setEquipmentVitality(11); stats.setDefense(27); stats.setEquipmentDefense(39);
        when(player.getHealth()).thenReturn(737.0); when(player.getMaxHealth()).thenReturn(737.0);
        var manager=mock(PlayerStatsManager.class); when(plugin.getPlayerStatsManager()).thenReturn(manager);
        when(manager.getStats(player)).thenReturn(stats); when(manager.isDataAvailable(player)).thenReturn(true);
        mobs=mock(MobManager.class); when(plugin.getMobManager()).thenReturn(mobs);
        mob=mock(Zombie.class); when(mob.getUniqueId()).thenReturn(UUID.randomUUID());
        when(mob.getPersistentDataContainer()).thenReturn(BalanceTestFixtures.pdc(new HashMap<>(Map.of("mob_balance_version",2,"balance_vanilla_level",60))));
        when(mob.getMaxHealth()).thenReturn(438.208); when(mob.getHealth()).thenReturn(438.208);
        var weapons=mock(WeaponManager.class); when(plugin.getWeaponManager()).thenReturn(weapons);
        item=mock(ItemStack.class); when(item.getType()).thenReturn(Material.NETHERITE_SWORD); when(weapons.getWeaponKey(item)).thenReturn("reference");
        var data=new WeaponManager.WeaponData("reference","reference",Material.NETHERITE_SWORD,1,"none",List.of(),0,false,new HashMap<>(),60,
                WeaponManager.WeaponRarity.COMMON,WeaponManager.WeaponCategory.SWORD);
        when(weapons.getWeaponData("reference")).thenReturn(data);
        balance=new CombatBalance(plugin,()->1); listener=new BalanceCombatListener(plugin,balance);
    }
    @SuppressWarnings("deprecation")
    @Test void playerDefenseIncludesEquipmentAndNativeArmorCannotReduceDamageAgain() {
        var event=BalanceTestFixtures.damage(mob,player,10);
        event.setDamage(EntityDamageEvent.DamageModifier.ARMOR,-8);
        listener.onDamage(event);
        assertEquals(737.0/6,event.getFinalDamage(),1e-8);
        assertEquals(0,event.getDamage(EntityDamageEvent.DamageModifier.ARMOR));
    }
    @Test void healthAboveTheLimitOfTheServerCountsAsSmallerBlows() {
        stats.setVitality(177); assertEquals(1136,InitialBalanceModel.playerHealth(60,stats.getTotalVitality(),0));
        var event=BalanceTestFixtures.damage(mob,player,10); listener.onDamage(event);
        assertEquals(737.0/6*1024/1136,event.getFinalDamage(),1e-8);
    }
    @Test void hungerHurtsButNeverKills() {
        when(mobs.getCustomMobKey(player)).thenReturn(null);
        var hungry=BalanceTestFixtures.surroundings(player,EntityDamageEvent.DamageCause.STARVATION,1); listener.onDamage(hungry);
        assertEquals(737.0/20,hungry.getFinalDamage(),1e-8);
        when(player.getHealth()).thenReturn(200.0);
        var weak=BalanceTestFixtures.surroundings(player,EntityDamageEvent.DamageCause.STARVATION,1); listener.onDamage(weak); assertTrue(weak.isCancelled());
        var fall=BalanceTestFixtures.surroundings(player,EntityDamageEvent.DamageCause.FALL,1); listener.onDamage(fall); assertFalse(fall.isCancelled(),"a fall still kills");
    }
    @Test void repeatedOrdinaryMobHitsCannotIgnoreTheOnePointEightSecondAttackInterval() {
        var first=BalanceTestFixtures.damage(mob,player,10); listener.onDamage(first); listener.afterDamage(first);
        var second=BalanceTestFixtures.damage(mob,player,10); listener.onDamage(second); assertTrue(second.isCancelled());
    }
    @Test void aCancelledMobHitDoesNotConsumeItsAttackOpportunity() {
        var first=BalanceTestFixtures.damage(mob,player,10); listener.onDamage(first); first.setCancelled(true); listener.afterDamage(first);
        var second=BalanceTestFixtures.damage(mob,player,10); listener.onDamage(second); assertFalse(second.isCancelled());
    }
    @Test void ordinaryPlayerAttacksPassThroughWithoutBeingChargedAsSkills() {
        var attack=balance.calculate(player,item,1,1); var event=BalanceTestFixtures.damage(player,mob,attack.damage());
        balance.record(event,player,attack); listener.onDamage(event); listener.afterDamage(event);
        assertEquals(66.8,event.getFinalDamage(),1e-8);
        assertEquals(100*DamagePool.PROC.capacity,balance.extras().reserve(player.getUniqueId(),mob.getUniqueId(),900,100).damage(100),1e-8);
    }
    @Test void aRaisedShieldStopsMostOfAHitButNotWhatAlreadyBurns() {
        when(mobs.getCustomMobKey(mob)).thenReturn("shield_bearer");
        var brains=mock(com.customrpg.mobs.MobBrains.class); when(plugin.getMobBrains()).thenReturn(brains); when(brains.guarded(eq(mob),any())).thenReturn(1.0,.3);
        double[] through=new double[2];
        for (int i=0;i<2;i++) {
            var attack=balance.calculate(player,item,1,1); var event=BalanceTestFixtures.damage(player,mob,attack.damage());
            balance.record(event,player,attack); listener.onDamage(event); through[i]=event.getFinalDamage();
        }
        assertEquals(.3*through[0],through[1],1e-8);
        com.customrpg.utils.SkillDamageGuard.strike(mob,10,player,DamagePool.DOT);
        verify(brains,times(2)).guarded(eq(mob),any());
    }
    @Test void guardedStaffBasicDamageStillKeepsItsNormalAttackSnapshot() {
        var attack=balance.calculate(player,item,1,1);
        var event=BalanceTestFixtures.damage(player,mob,attack.damage());
        doAnswer(i->{listener.startDamage(event);return null;}).when(mob).damage(attack.damage(),player);
        balance.basicDamage(mob,player,attack);
        assertNotNull(balance.pending(event));
        assertEquals(attack.damage(),balance.pending(event).damage());
    }
    @Test void legacyMultiHitSkillsAreBoundedAndProtectionRefundsTheirBudget() {
        var rejected=BalanceTestFixtures.damage(player,mob,99999); listener.onDamage(rejected);
        assertEquals(balance.swingSecond(player)*DamagePool.PROC.capacity,rejected.getFinalDamage(),1e-8);
        rejected.setCancelled(true); listener.afterDamage(rejected);
        var accepted=BalanceTestFixtures.damage(player,mob,99999); listener.onDamage(accepted);
        assertEquals(balance.swingSecond(player)*DamagePool.PROC.capacity,accepted.getFinalDamage(),1e-8); listener.afterDamage(accepted);
        var repeated=BalanceTestFixtures.damage(player,mob,99999); listener.onDamage(repeated);
        assertTrue(repeated.isCancelled()||repeated.getFinalDamage()<=balance.swingSecond(player)*(DamagePool.FLOOR+.01)); // The floor, or the tiny elapsed-time refill.
    }
    @Test void aNormalMobTakesSevenHitsAtFirstAndTenOnceSkillsAreAvailable() {
        var weapons=plugin.getWeaponManager();
        for(int l=1;l<=60;l++) {
            var allocation=InitialBalanceModel.allocation(l,InitialBalanceModel.Build.BALANCED); var gear=InitialBalanceModel.referenceGear(l);
            stats.setLevel(l); stats.setStrength(allocation.primary()); stats.setEquipmentStrength((int)gear.primary());
            when(weapons.getWeaponData("reference")).thenReturn(new WeaponManager.WeaponData("reference","reference",Material.NETHERITE_SWORD,1,"none",List.of(),0,false,
                    new HashMap<>(),l,WeaponManager.WeaponRarity.COMMON,WeaponManager.WeaponCategory.SWORD));
            var attack=balance.calculate(player,item,1,1); double health=InitialBalanceModel.mobHealth(l,InitialBalanceModel.Role.NORMAL,1); int hits=0;
            while(health>1e-8&&hits<20) {
                var event=BalanceTestFixtures.damage(player,mob,attack.damage()); balance.record(event,player,attack);
                listener.onDamage(event); listener.afterDamage(event); health-=event.getFinalDamage(); hits++;
            }
            assertTrue(hits>=7&&hits<=10,"Level "+l+" needs "+hits); if(l==1)assertEquals(7,hits); if(l>=15)assertEquals(9.5,hits,.6);
        }
    }
    @Test void bossArmorAndVirtualProjectionTogetherKeepARealFiveThousandHpPool() {
        kind("tier: boss");
        var state=new HashMap<String,Object>(Map.of("mob_balance_version",2,"balance_group_size",1,"virtual_max_hp",5000.0,"virtual_current_hp",5000.0));
        when(mob.getPersistentDataContainer()).thenReturn(BalanceTestFixtures.pdc(state)); when(mob.getMaxHealth()).thenReturn(1024.0);
        var attack=balance.calculate(player,item,1,1); var event=BalanceTestFixtures.damage(player,mob,attack.damage()); balance.record(event,player,attack);
        listener.onDamage(event); var projection=new VirtualHealthProjection(); projection.projectDamage(event);
        listener.afterDamage(event); projection.commitDamage(event);
        assertEquals(5000-66.8*.8,MobManager.getVirtualCurrentHP(mob),1e-8);
        assertEquals(66.8*.8*1024/5000,event.getFinalDamage(),1e-8);
    }
    @Test void aBossGetsStrongerWithEverybodyWhoJoinsTheFightLater() {
        kind("tier: boss");
        double alone=listener.health(mob,1);
        var state=new HashMap<String,Object>(Map.of("mob_balance_version",2,"balance_group_size",1,"virtual_max_hp",alone,"virtual_current_hp",alone/2));
        when(mob.getPersistentDataContainer()).thenReturn(BalanceTestFixtures.pdc(state)); when(mob.getMaxHealth()).thenReturn(1024.0);
        var credit=new com.customrpg.rewards.KillCredit(plugin); when(plugin.getKillCredit()).thenReturn(credit);
        credit.record(mob,player,alone/4); credit.record(mob,somebody(),alone*.01);
        listener.onDamage(BalanceTestFixtures.damage(player,mob,10)); assertEquals(alone,MobManager.getVirtualMaxHP(mob),1e-6,"one arrow is no fighter");
        credit.record(mob,somebody(),alone/8); credit.record(mob,somebody(),alone/8);
        listener.onDamage(BalanceTestFixtures.damage(player,mob,10));
        assertEquals(listener.health(mob,3),MobManager.getVirtualMaxHP(mob),1e-6); assertEquals(.5,MobManager.getVirtualCurrentHP(mob)/MobManager.getVirtualMaxHP(mob),1e-6);
    }
    @Test void whoeverOnlyWatchesABossDoesNotMakeItStronger() {
        kind("tier: boss"); double alone=listener.health(mob,1);
        var state=new HashMap<String,Object>(Map.of("mob_balance_version",2,"virtual_max_hp",alone,"virtual_current_hp",alone));
        when(mob.getPersistentDataContainer()).thenReturn(BalanceTestFixtures.pdc(state)); when(mob.getMaxHealth()).thenReturn(1024.0);
        var world=mock(World.class); var crowd=List.of(player,somebody(),somebody()); when(mob.getWorld()).thenReturn(world); when(world.getNearbyPlayers(any(),anyDouble())).thenReturn(crowd);
        when(plugin.getKillCredit()).thenReturn(new com.customrpg.rewards.KillCredit(plugin));
        listener.onDamage(BalanceTestFixtures.damage(player,mob,10));
        assertEquals(alone,MobManager.getVirtualMaxHP(mob),1e-6); assertEquals(1,state.get("balance_group_size"));
    }
    private static Player somebody() { var made=mock(Player.class); when(made.getUniqueId()).thenReturn(UUID.randomUUID()); return made; }
    /** Turns the monster into one of ours, level 60. */
    private com.customrpg.mobs.MobKind kind(String yaml) {
        var kind=com.customrpg.mobs.TestKinds.kind("ours",yaml);
        when(mobs.getCustomMobKey(mob)).thenReturn("ours"); when(mobs.getMobData("ours")).thenReturn(kind); when(mobs.getMobLevel(mob)).thenReturn(60);
        return kind;
    }
    private double taken(Entity damager,double vanilla) {
        var event=BalanceTestFixtures.damage(damager,player,vanilla); listener.onDamage(event); return event.getFinalDamage();
    }
    @Test void anOrdinaryHitOfOurMonstersIgnoresWeaponAndDifficulty() {
        kind("stats: {damage: 1.5}");
        assertEquals(737.0/6*1.5,taken(mob,3),1e-8); assertEquals(737.0/6*1.5,taken(mob,30),1e-8);
        var arrow=mock(Arrow.class); when(arrow.getShooter()).thenReturn(mob); assertEquals(737.0/6*1.5,taken(arrow,9),1e-8);
        var trident=mock(Trident.class); when(trident.getShooter()).thenReturn(mob); assertEquals(737.0/6*1.5,taken(trident,9),1e-8);
    }
    @Test void abilitiesStrengthenAnOrdinaryHitButTheWeaponInItsHandDoesNot() {
        kind("");
        var strength=mock(org.bukkit.attribute.AttributeInstance.class); when(mob.getAttribute(org.bukkit.attribute.Attribute.ATTACK_DAMAGE)).thenReturn(strength);
        when(strength.getModifiers()).thenReturn(List.of(
                new org.bukkit.attribute.AttributeModifier(org.bukkit.NamespacedKey.minecraft("base_attack_damage"),7,org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER),
                new org.bukkit.attribute.AttributeModifier(new org.bukkit.NamespacedKey("customrpg","rage"),.3,org.bukkit.attribute.AttributeModifier.Operation.ADD_SCALAR),
                new org.bukkit.attribute.AttributeModifier(new org.bukkit.NamespacedKey("customrpg","banner"),.2,org.bukkit.attribute.AttributeModifier.Operation.ADD_SCALAR)));
        assertEquals(InitialBalanceModel.mobRawDamage(60,InitialBalanceModel.Role.NORMAL)*1.5,listener.hit(mob),1e-8);
        assertEquals(737.0/6*1.5,taken(mob,3),1e-8);
    }
    @Test void healthIsSettledWithTheFactorOfTheKind() {
        var kind=kind("stats: {health: 1.5}"); double[] base={20}; var health=mock(org.bukkit.attribute.AttributeInstance.class);
        when(mob.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH)).thenReturn(health); doAnswer(i->base[0]=i.getArgument(0)).when(health).setBaseValue(anyDouble());
        when(mob.getPersistentDataContainer()).thenReturn(BalanceTestFixtures.pdc(new HashMap<>()));
        listener.migrateMob(mob); assertEquals(Math.min(1024,kind.health(60,1)),base[0],1e-8);
    }
    @Test void unreadableOrUnmigratablePlayerDataCannotDealDamage() {
        when(plugin.getPlayerStatsManager().isDataAvailable(player)).thenReturn(false);
        var event=BalanceTestFixtures.damage(player,mob,100); listener.onDamage(event); assertTrue(event.isCancelled());
    }
    @Test void armorDurabilityUsesVanillaEquivalentDamageUnitsButWeaponsRemainUnchanged() {
        var armor=mock(ItemStack.class); when(armor.getType()).thenReturn(Material.DIAMOND_CHESTPLATE);
        var event=mock(org.bukkit.event.player.PlayerItemDamageEvent.class);
        when(event.getItem()).thenReturn(armor); when(event.getPlayer()).thenReturn(player); when(event.getDamage()).thenReturn(123);
        listener.onDurability(event); verify(event).setDamage(4);
        var sword=mock(ItemStack.class); when(sword.getType()).thenReturn(Material.DIAMOND_SWORD);
        when(event.getItem()).thenReturn(sword); clearInvocations(event); listener.onDurability(event); verify(event,never()).setDamage(anyInt());
    }
    @SuppressWarnings("deprecation")
    @Test void absorptionIsRecalculatedAfterNativeArmorIsReplaced() {
        when(player.getAbsorptionAmount()).thenReturn(50.0);
        var event=BalanceTestFixtures.damage(mob,player,10);
        event.setDamage(EntityDamageEvent.DamageModifier.ARMOR,-8);
        event.setDamage(EntityDamageEvent.DamageModifier.ABSORPTION,-2);
        listener.onDamage(event); assertEquals(737.0/6-50,event.getFinalDamage(),1e-8);
        assertEquals(-50,event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION));
    }

    private com.customrpg.talents.runtime.TalentRuntimes talents() {
        var hub=mock(com.customrpg.talents.runtime.TalentRuntimes.class); var controls=mock(com.customrpg.talents.runtime.Controls.class);
        when(hub.controls()).thenReturn(controls); when(controls.outgoing(any())).thenReturn(1.0); when(controls.incoming(any())).thenReturn(1.0); when(controls.healing(any())).thenReturn(1.0);
        when(plugin.getTalentRuntimes()).thenReturn(hub); return hub;
    }
    @Test void talentDefenseRunsAfterNativeArmorResolutionAndBeforeTransfer(){
        var hub=talents(); var event=BalanceTestFixtures.damage(mob,player,10);
        doAnswer(i->{assertEquals(737.0/6,event.getFinalDamage(),1e-8);assertTrue((double)i.getArgument(3)>event.getFinalDamage());return null;}).when(hub).mitigate(eq(event),eq(player),eq(mob),anyDouble());
        listener.onDamage(event); var order=inOrder(hub); order.verify(hub).mitigate(eq(event),eq(player),eq(mob),anyDouble()); order.verify(hub).share(event,player,mob);
    }
    @Test void aRescueCancelsTheLethalHitAndNothingIsSharedAfterwards(){
        var hub=talents(); when(player.getHealth()).thenReturn(1.0); when(hub.lastStand(any(),eq(player))).thenReturn(true);
        var event=BalanceTestFixtures.damage(mob,player,10); listener.onDamage(event);
        assertTrue(event.isCancelled()); verify(hub,never()).share(any(),any(),any());
    }
    @Test void nothingSavesAnybodyFromTheCommandOfAnAdmin(){
        var hub=talents(); when(player.getHealth()).thenReturn(1.0); when(hub.lastStand(any(),eq(player))).thenReturn(true);
        var event=BalanceTestFixtures.surroundings(player,EntityDamageEvent.DamageCause.KILL,3e38); listener.onDamage(event);
        assertFalse(event.isCancelled()); verify(hub,never()).lastStand(any(),any());
    }
    @Test void weaknessLowersTheNormalizedMobHit(){
        var hub=talents(); when(hub.controls().outgoing(mob)).thenReturn(.85);
        var event=BalanceTestFixtures.damage(mob,player,10); listener.onDamage(event); assertEquals(737.0/6*.85,event.getFinalDamage(),1e-8);
    }
    @Test void aStunnedPlayerCannotAttack(){
        var hub=talents(); when(hub.controls().stunned(player)).thenReturn(true);
        var attack=balance.calculate(player,item,1,1); var event=BalanceTestFixtures.damage(player,mob,attack.damage()); balance.record(event,player,attack);
        listener.onDamage(event); assertTrue(event.isCancelled());
    }
    @Test void antihealingAppliesAfterTheCapsAndAlsoToPotionsAndMobs(){
        var hub=talents(); when(hub.controls().healing(any())).thenReturn(.8);
        var normal=new EntityRegainHealthEvent(player,10,EntityRegainHealthEvent.RegainReason.CUSTOM); listener.onHeal(normal); assertEquals(8,normal.getAmount(),1e-8);
        var potions=spy(balance); doReturn(true).when(potions).isPotionHeal(any());
        var potion=new EntityRegainHealthEvent(player,300,EntityRegainHealthEvent.RegainReason.CUSTOM); new BalanceCombatListener(plugin,potions).onHeal(potion); assertEquals(240,potion.getAmount(),1e-8);
        var monster=new EntityRegainHealthEvent(mob,10,EntityRegainHealthEvent.RegainReason.REGEN); listener.onHeal(monster); assertEquals(8,monster.getAmount(),1e-8);
    }
    private EntityDamageByEntityEvent strike(double amount,DamagePool pool){
        var seen=new EntityDamageByEntityEvent[1];
        doAnswer(i->{var event=BalanceTestFixtures.damage(player,mob,i.getArgument(0));listener.onDamage(event);listener.afterDamage(event);seen[0]=event;return null;}).when(mob).damage(anyDouble(),eq(player));
        com.customrpg.utils.SkillDamageGuard.strike(mob,amount,player,pool); return seen[0];
    }
    @Test void eachKindOfTalentDamageSpendsItsOwnAllowance(){
        double dps=balance.swingSecond(player);
        assertEquals(dps*DamagePool.TALENT.capacity,strike(dps*50,DamagePool.TALENT).getFinalDamage(),dps*.02);
        // A spent allowance leaves a twentieth of the hit, so a skill never connects for nothing.
        assertEquals(dps*DamagePool.FLOOR,strike(dps,DamagePool.TALENT).getFinalDamage(),dps*.02);
        assertEquals(dps*DamagePool.ULTIMATE.capacity,strike(dps*50,DamagePool.ULTIMATE).getFinalDamage(),dps*.02);
    }
    private EntityDamageByEntityEvent strike(LivingEntity target,double amount,DamagePool pool,double unit){
        var seen=new EntityDamageByEntityEvent[1];
        doAnswer(i->{var event=BalanceTestFixtures.damage(player,target,i.getArgument(0));listener.onDamage(event);listener.afterDamage(event);seen[0]=event;return null;}).when(target).damage(anyDouble(),eq(player));
        com.customrpg.utils.SkillDamageGuard.strike(target,amount,player,pool,unit); assertEquals(0,com.customrpg.utils.SkillDamageGuard.unit(player),"nothing is left behind"); return seen[0];
    }
    @Test void aSkillDealsWhatItsTextSaysAndTheAllowanceCountsInItsOwnUnit(){
        double swing=balance.swingSecond(player), skill=balance.skillSecond(player,com.customrpg.players.Scaling.BEST); assertTrue(skill>2*swing);
        assertEquals(skill*1.3,strike(mob,skill*1.3,DamagePool.TALENT,skill).getFinalDamage(),1e-6,"130% is 130%");
        assertEquals(skill*(DamagePool.TALENT.capacity-1.3),strike(mob,skill*50,DamagePool.TALENT,skill).getFinalDamage(),skill*.02);
        assertEquals(skill*DamagePool.ULTIMATE.capacity,strike(mob,skill*50,DamagePool.ULTIMATE,skill).getFinalDamage(),skill*.02);
        // Whatever only rides on basic attacks stays with them.
        assertEquals(swing*DamagePool.PROC.capacity,strike(mob,skill*50,DamagePool.PROC,0).getFinalDamage(),swing*.02);
    }
    @Test void aLightSkillIsWorthMoreThanASwing(){
        var attack=balance.calculate(player,item,1,1);
        assertTrue(balance.skillSecond(player,com.customrpg.players.Scaling.BEST)*.5>attack.damage(),"half of 100% against one full swing of a sword");
    }
    @Test void betweenPlayersASkillIsWorthAsMuchAsBefore(){
        Player victim=mock(Player.class); when(victim.getUniqueId()).thenReturn(UUID.randomUUID()); when(victim.getHealth()).thenReturn(700.0); when(victim.getMaxHealth()).thenReturn(700.0); when(plugin.getPlayerStatsManager().getStats(victim)).thenReturn(stats); when(plugin.getPlayerStatsManager().isDataAvailable(victim)).thenReturn(true);
        double swing=balance.swingSecond(player), skill=balance.skillSecond(player,com.customrpg.players.Scaling.BEST);
        double felt=strike(victim,skill,DamagePool.TALENT,skill).getFinalDamage(), ridden=strike(victim,swing,DamagePool.PROC,0).getFinalDamage();
        assertTrue(felt>0); assertEquals(ridden,felt,1e-6,"100% of a skill and a second of swings are the same between players");
    }
    @Test void burningNeverEatsTheAllowanceOfSkills(){
        double dps=balance.swingSecond(player);
        strike(dps*50,DamagePool.DOT);
        assertEquals(dps*2,strike(dps*2,DamagePool.TALENT).getFinalDamage(),dps*.02);
    }
}
