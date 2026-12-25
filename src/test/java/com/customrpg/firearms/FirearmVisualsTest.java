package com.customrpg.firearms;

import com.customrpg.CustomRPG;
import com.customrpg.utils.*;
import com.customrpg.worldevent.core.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.*;
import org.bukkit.persistence.*;
import org.bukkit.scheduler.*;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FirearmVisualsTest {
    CustomRPG plugin; World world; Player owner,viewer; Guardian guardian; ArmorStand endpoint;
    FirearmVisuals visuals; BukkitTask ticker; BukkitScheduler scheduler;
    Location start,end;
    static PersistentDataContainer tags() {
        Map<NamespacedKey,Object> values=new HashMap<>();
        var pdc=mock(PersistentDataContainer.class);
        doAnswer(i->{values.put(i.getArgument(0),i.getArgument(2));return null;}).when(pdc).set(any(),any(),any());
        when(pdc.has(any(),any())).thenAnswer(i->values.containsKey(i.getArgument(0))); return pdc;
    }
    @BeforeEach void setup() {
        plugin=mock(CustomRPG.class); var server=mock(Server.class); when(plugin.getServer()).thenReturn(server);
        world=mock(World.class); when(world.getUID()).thenReturn(UUID.randomUUID()); when(world.isChunkLoaded(anyInt(),anyInt())).thenReturn(true);
        when(server.getWorlds()).thenReturn(List.of(world));
        scheduler=mock(BukkitScheduler.class); when(server.getScheduler()).thenReturn(scheduler); ticker=mock(BukkitTask.class);
        when(scheduler.runTaskTimer(eq(plugin),any(Runnable.class),eq(1L),eq(1L))).thenReturn(ticker);
        owner=mock(Player.class); viewer=mock(Player.class); when(owner.getUniqueId()).thenReturn(UUID.randomUUID());
        when(owner.getWorld()).thenReturn(world); when(owner.isOnline()).thenReturn(true); when(server.getPlayer(owner.getUniqueId())).thenReturn(owner);
        when(world.getNearbyPlayers(any(Location.class),eq(64.0))).thenReturn(List.of(viewer));
        guardian=mock(Guardian.class); endpoint=mock(ArmorStand.class);
        for(var actor:List.<LivingEntity>of(guardian,endpoint)) {
            var data=tags(); when(actor.isValid()).thenReturn(true); when(actor.getPersistentDataContainer()).thenReturn(data);
        }
        when(guardian.setLaser(true)).thenReturn(true); when(guardian.teleport(any(Location.class))).thenReturn(true); when(guardian.getEyeHeight()).thenReturn(.5);
        when(world.spawn(any(Location.class),eq(ArmorStand.class),any(Consumer.class))).thenAnswer(i->{Consumer<ArmorStand> c=i.getArgument(2);c.accept(endpoint);return endpoint;});
        when(world.spawn(any(Location.class),eq(Guardian.class),any(Consumer.class))).thenAnswer(i->{Consumer<Guardian> c=i.getArgument(2);c.accept(guardian);return guardian;});
        start=new Location(world,1,66,2); end=new Location(world,1,66,26); visuals=new FirearmVisuals(plugin);
    }
    @Test void nativeBeamAndSpitHaveExactEndpointsAndAllActorsExpireAfterSixTicks() {
        visuals.start(); visuals.show(owner,start,end);
        assertTrue(VisualActors.is(guardian)); assertTrue(VisualActors.is(endpoint)); assertTrue(ControlledSummons.is(guardian));
        verify(guardian).setAI(false); verify(guardian).setInvisible(true); verify(guardian).setInvulnerable(true); verify(guardian).setPersistent(false);
        verify(endpoint).setMarker(true); verify(endpoint).setVisible(false); verify(guardian).setTarget(endpoint); verify(guardian).setLaser(true);
        verify(guardian).teleport(new Location(world,1,65.5,2));
        verify(viewer).spawnParticle(Particle.SPIT,end,1,0,0,0,0);
        for(int i=0;i<5;i++) visuals.tick(); verify(guardian,never()).remove(); visuals.tick();
        verify(guardian).remove(); verify(endpoint).remove(); visuals.shutdown(); verify(ticker).cancel();
        verify(scheduler,times(1)).runTaskTimer(eq(plugin),any(Runnable.class),eq(1L),eq(1L));
    }
    @Test void worldChangeLogoutAndPluginShutdownRemoveTheirActorsWithoutNewTasks() {
        visuals.show(owner,start,end); when(owner.isOnline()).thenReturn(false); visuals.tick(); verify(guardian).remove(); verify(endpoint).remove();
        when(owner.isOnline()).thenReturn(true); visuals.show(owner,start,end); visuals.clear(owner.getUniqueId());
        verify(guardian,times(2)).remove(); visuals.show(owner,start,end); visuals.shutdown(); verify(endpoint,times(3)).remove();
        verifyNoInteractions(scheduler);
    }
    @Test void cancelledGuardianSpawnRemovesItsEndpointAndLeavesTheParticleTrail() {
        when(world.spawn(any(Location.class),eq(Guardian.class),any(Consumer.class))).thenReturn(null);
        visuals.show(owner,start,end); verify(endpoint).remove(); verify(viewer,atLeastOnce()).spawnParticle(eq(Particle.SPIT),any(Location.class),eq(1),eq(0.0),eq(0.0),eq(0.0),eq(0.0));
        visuals.shutdown(); verify(endpoint,times(1)).remove();
    }
    @Test void visualActorsCannotDamagePlayersAndAreAllowedAsVisualsInEventArenas() {
        visuals.show(owner,start,end); var listener=new FirearmListener(plugin,visuals,()->0);
        var damage=mock(EntityDamageByEntityEvent.class); when(damage.getDamager()).thenReturn(guardian); when(damage.getEntity()).thenReturn(owner);
        listener.visualDamage(damage); verify(damage).setCancelled(true);
        var manager=mock(WorldEventManager.class); var arena=new WorldEventListener(plugin,manager);
        var spawn=mock(CreatureSpawnEvent.class); when(spawn.getEntity()).thenReturn(guardian);
        arena.arenaSpawn(spawn); verify(spawn,never()).setCancelled(true); verifyNoInteractions(manager);
        var target=mock(EntityTargetLivingEntityEvent.class); when(target.getEntity()).thenReturn(guardian); when(target.getTarget()).thenReturn(owner);
        listener.visualTarget(target); verify(target).setCancelled(true); visuals.shutdown();
    }
}
