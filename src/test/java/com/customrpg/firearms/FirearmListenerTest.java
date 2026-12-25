package com.customrpg.firearms;

import com.customrpg.CustomRPG;
import com.customrpg.balance.*;
import com.customrpg.managers.*;
import com.customrpg.players.PlayerStats;
import com.customrpg.utils.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.util.Vector;
import org.bukkit.util.RayTraceResult;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FirearmListenerTest {
    CustomRPG plugin; WeaponManager weapons; Player player; LivingEntity target; World world; PlayerStats stats;
    ItemStack gun; FirearmListener listener; FirearmVisuals visuals; CombatBalance balance;
    AtomicLong clock=new AtomicLong(1000); AtomicInteger frames=new AtomicInteger(18); AtomicReference<Double> hp=new AtomicReference<>(100.0);
    WeaponManager.WeaponData data;
    @BeforeEach void setup() {
        plugin=mock(CustomRPG.class); when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
        weapons=mock(WeaponManager.class); when(plugin.getWeaponManager()).thenReturn(weapons);
        world=mock(World.class); when(world.getUID()).thenReturn(UUID.randomUUID()); when(world.getPVP()).thenReturn(true);
        player=mock(Player.class); when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.getWorld()).thenReturn(world);
        when(player.isOnline()).thenReturn(true); when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getLocation()).thenAnswer(i->new Location(world,0,64,0));
        when(player.getEyeLocation()).thenAnswer(i->new Location(world,0,65.6,0));
        gun=mock(ItemStack.class); when(gun.getType()).thenReturn(Material.CROSSBOW);
        var inventory=mock(PlayerInventory.class); when(player.getInventory()).thenReturn(inventory); when(inventory.getItemInMainHand()).thenReturn(gun);
        data=new WeaponManager.WeaponData("musket_recruit","新兵火槍",Material.CROSSBOW,1,"none",List.of(),0,false,
                Map.of("firearm-range",24),1,WeaponManager.WeaponRarity.COMMON,WeaponManager.WeaponCategory.FIREARM);
        when(weapons.getWeaponKey(gun)).thenReturn(data.getKey()); when(weapons.getWeaponData(data.getKey())).thenReturn(data);
        stats=new PlayerStats(); stats.setLevel(60);
        var sm=mock(PlayerStatsManager.class); when(plugin.getPlayerStatsManager()).thenReturn(sm);
        when(sm.getStats(player)).thenReturn(stats); when(sm.isDataAvailable(player)).thenReturn(true);
        target=mock(Zombie.class); when(target.getUniqueId()).thenReturn(UUID.randomUUID()); when(target.isValid()).thenReturn(true);
        when(target.getWorld()).thenReturn(world); when(target.getLocation()).thenReturn(new Location(world,0,64,5));
        when(target.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        when(target.getNoDamageTicks()).thenAnswer(i->frames.get());
        doAnswer(i->{frames.set(i.getArgument(0));return null;}).when(target).setNoDamageTicks(anyInt());
        balance=spy(new CombatBalance(plugin,()->1)); when(plugin.getCombatBalance()).thenReturn(balance);
        doAnswer(i->{
            assertTrue(SkillDamageGuard.isSkillDamage(player)); assertNotNull(balance.directBasic(player));
            assertEquals(0,frames.get()); hp.updateAndGet(v->v-(double)i.getArgument(0)); frames.set(20); return null;
        }).when(target).damage(anyDouble(),eq(player));
        when(world.rayTrace(any(Location.class),any(Vector.class),anyDouble(),eq(FluidCollisionMode.NEVER),eq(true),eq(0.12),any()))
                .thenReturn(new RayTraceResult(new Vector(0,65,5),target));
        visuals=mock(FirearmVisuals.class); listener=new FirearmListener(plugin,visuals,clock::get);
    }
    PlayerInteractEvent click(Action action) {
        var event=mock(PlayerInteractEvent.class); when(event.getPlayer()).thenReturn(player); when(event.getItem()).thenReturn(gun);
        when(event.getHand()).thenReturn(EquipmentSlot.HAND); when(event.getAction()).thenReturn(action);
        when(event.useItemInHand()).thenReturn(Event.Result.DEFAULT); when(event.useInteractedBlock()).thenReturn(Event.Result.DEFAULT); return event;
    }
    @Test void leftClickDealsOneAttributedBasicShotWithoutAmmoManaOrDurabilityChanges() {
        var event=click(Action.LEFT_CLICK_AIR); listener.interact(event);
        verify(event).setCancelled(true); assertEquals(100-12.16,hp.get(),1e-8); assertEquals(20,frames.get());
        verify(target,times(1)).damage(anyDouble(),eq(player)); assertNull(balance.directBasic(player)); assertFalse(SkillDamageGuard.isSkillDamage(player));
        verify(visuals).show(eq(player),any(),any()); verify(gun,never()).setAmount(anyInt()); verify(gun,never()).setItemMeta(any());
    }
    @Test void clickingAnEntityAndItsDuplicateInteractDoNotDoubleShootAndSwapCannotResetCooldown() {
        var melee=mock(EntityDamageByEntityEvent.class); when(melee.getDamager()).thenReturn(player); listener.melee(melee);
        verify(melee).setCancelled(true); listener.interact(click(Action.LEFT_CLICK_AIR));
        var second=mock(ItemStack.class); when(second.getType()).thenReturn(Material.CROSSBOW);
        when(weapons.getWeaponKey(second)).thenReturn(data.getKey()); when(player.getInventory().getItemInMainHand()).thenReturn(second);
        listener.melee(melee); verify(target,times(1)).damage(anyDouble(),eq(player));
        clock.addAndGet(1000); listener.melee(melee); verify(target,times(2)).damage(anyDouble(),eq(player));
    }
    @Test void ordinaryCrossbowsOffhandAndDeniedItemClicksKeepTheirExistingBehavior() {
        when(weapons.getWeaponKey(gun)).thenReturn(null); var vanilla=click(Action.LEFT_CLICK_AIR); listener.interact(vanilla);
        when(weapons.getWeaponKey(gun)).thenReturn(data.getKey());
        var offhand=click(Action.LEFT_CLICK_AIR); when(offhand.getHand()).thenReturn(EquipmentSlot.OFF_HAND); listener.interact(offhand);
        var denied=click(Action.LEFT_CLICK_AIR); when(denied.useItemInHand()).thenReturn(Event.Result.DENY); listener.interact(denied);
        verify(target,never()).damage(anyDouble(),eq(player)); verifyNoInteractions(visuals);
        verify(vanilla,never()).setCancelled(anyBoolean());
    }
    @Test void underLevelAndUnavailableStatsCannotShoot() {
        stats.setLevel(1);
        var high=new WeaponManager.WeaponData(data.getKey(),"高階火槍",Material.CROSSBOW,1,"none",List.of(),0,false,
                Map.of(),60,WeaponManager.WeaponRarity.COMMON,WeaponManager.WeaponCategory.FIREARM);
        when(weapons.getWeaponData(data.getKey())).thenReturn(high); listener.interact(click(Action.LEFT_CLICK_AIR));
        verify(player).sendMessage(contains("需要等級")); stats.setLevel(60);
        when(plugin.getPlayerStatsManager().isDataAvailable(player)).thenReturn(false); listener.interact(click(Action.LEFT_CLICK_AIR));
        verifyNoInteractions(visuals); verify(target,never()).damage(anyDouble(),eq(player));
    }
    @Test void wallsStopTheRayAndMissesStillHaveAFixedRangeVisual() {
        when(world.rayTrace(any(Location.class),any(Vector.class),anyDouble(),any(),anyBoolean(),anyDouble(),any()))
                .thenReturn(new RayTraceResult(new Vector(0,65.6,3)),null);
        listener.interact(click(Action.LEFT_CLICK_AIR)); clock.addAndGet(1000); listener.interact(click(Action.LEFT_CLICK_AIR));
        var end=org.mockito.ArgumentCaptor.forClass(Location.class); verify(visuals,times(2)).show(eq(player),any(),end.capture());
        assertEquals(3,end.getAllValues().get(0).getZ(),1e-8); assertEquals(24,end.getAllValues().get(1).getZ(),1e-8);
        verify(target,never()).damage(anyDouble(),eq(player));
    }
    @Test void gunDirectionTracksPlayerYawAndPitchAndBlockLeftClicksAlsoShoot() {
        when(player.getEyeLocation()).thenAnswer(i->new Location(world,0,65.6,0,90,-30));
        listener.interact(click(Action.LEFT_CLICK_BLOCK));
        var direction=org.mockito.ArgumentCaptor.forClass(Vector.class);
        verify(world).rayTrace(any(),direction.capture(),eq(24.0),eq(FluidCollisionMode.NEVER),eq(true),eq(0.12),any());
        assertEquals(-Math.sqrt(3)/2,direction.getValue().getX(),1e-8); assertEquals(0.5,direction.getValue().getY(),1e-8);
    }
    @Test void pvpDisabledBlocksPlayerDamageAndNativeReloadFiringAndDurabilityAreSuppressed() {
        Player other=mock(Player.class); when(other.getLocation()).thenReturn(new Location(world,0,64,5)); when(world.getPVP()).thenReturn(false);
        when(world.rayTrace(any(),any(),anyDouble(),any(),anyBoolean(),anyDouble(),any())).thenReturn(new RayTraceResult(new Vector(0,65,5),other));
        listener.interact(click(Action.LEFT_CLICK_AIR)); verify(other,never()).damage(anyDouble(),any(Entity.class));
        var right=click(Action.RIGHT_CLICK_AIR); listener.interact(right); verify(right).setUseItemInHand(Event.Result.DENY);
        var offhand=click(Action.RIGHT_CLICK_AIR); when(offhand.getHand()).thenReturn(EquipmentSlot.OFF_HAND);
        listener.interact(offhand); verify(offhand).setUseItemInHand(Event.Result.DENY);
        var vanilla=mock(EntityShootBowEvent.class); when(vanilla.getBow()).thenReturn(gun); listener.vanillaShot(vanilla); verify(vanilla).setCancelled(true);
        var wear=mock(PlayerItemDamageEvent.class); when(wear.getItem()).thenReturn(gun); listener.durability(wear); verify(wear).setCancelled(true);
    }
    @Test void cancelledDamageAndFailedVisualsDoNotCreateAnotherHitOrLoseHurtProtection() {
        doAnswer(i->null).when(target).damage(anyDouble(),eq(player)); doThrow(new IllegalStateException("visual cancelled")).when(visuals).show(any(),any(),any());
        listener.interact(click(Action.LEFT_CLICK_AIR)); assertEquals(100,hp.get()); assertEquals(18,frames.get());
        verify(target,times(1)).damage(anyDouble(),eq(player)); assertNull(balance.directBasic(player));
    }
}
