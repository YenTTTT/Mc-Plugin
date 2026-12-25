package com.customrpg.worldevent;

import com.customrpg.CustomRPG;
import com.customrpg.worldevent.bloodmoon.*;
import com.customrpg.worldevent.core.*;
import com.customrpg.worldevent.location.ProtectionValidator;
import com.customrpg.worldevent.persistence.WorldEventRepository;
import com.customrpg.worldevent.reward.*;
import com.customrpg.worldevent.scheduler.EventRaritySelector;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BloodMoonTest {
    @TempDir Path directory;
    private BloodMoonSettings settings() {
        var yaml=new YamlConfiguration(); yaml.set("blood-moon.rewards.survival-seconds",10);
        yaml.set("blood-moon.spawning.wave-seconds",120);
        return BloodMoonSettings.load(yaml);
    }
    private WorldEventInstance event() {
        return new WorldEventInstance(UUID.randomUUID(),"blood_moon",UUID.randomUUID(),"world",0,64,0,1,1,60,1,1,1,1000);
    }
    @Test void rarityDoesNotRedistributeEmptyTiersIntoLegendary() {
        var selector=new EventRaritySelector(new YamlConfiguration()); var random=new Random(42);
        Map<String,EventRarity> catalog=Map.of("meteor",EventRarity.LEGENDARY,"blood_moon",EventRarity.EPIC);
        int meteor=0,blood=0,quiet=0;
        for(int i=0;i<10000;i++) {
            var result=selector.choose(catalog,random);
            if(result.isEmpty()) quiet++; else if(result.get().equals("meteor")) meteor++; else blood++;
        }
        assertTrue(meteor>200&&meteor<400); assertTrue(blood>1000&&blood<1400); assertTrue(quiet>8300);
        assertEquals(EventRarity.LEGENDARY,WorldEventLifecycleTest.event().rarity);
        assertEquals(EventRarity.EPIC,event().rarity);
    }
    @Test void invalidAllZeroOrNegativeWeightsFailValidation() {
        var c=new YamlConfiguration(); c.set("rarities.COMMON.weight",-1);
        assertThrows(IllegalArgumentException.class,()->new EventRaritySelector(c));
        for(var r:EventRarity.values()) c.set("rarities."+r+".weight",0);
        assertThrows(IllegalArgumentException.class,()->new EventRaritySelector(c));
    }
    @Test void skyClockPreservesTimeOfDayAndEightMoonPhasesInEitherBank() {
        for(long t:new long[]{0,13000,23000,192000,205000,384000,9000000,-12345}) for(boolean blood:new boolean[]{false,true}) {
            long mapped=BloodMoonSky.mappedTime(t,blood);
            assertEquals(Math.floorMod(t,24000),Math.floorMod(mapped,24000));
            assertEquals(Math.floorMod(t,192000),Math.floorMod(mapped,192000));
            assertEquals(blood,mapped>=192000);
        }
    }
    @Test void skySelectsNativeTimelineBankAndRestoresPlayerTimeOnWorldExit() {
        var plugin=mock(CustomRPG.class); var server=mock(Server.class); var world=mock(World.class); var player=mock(Player.class);
        var packs=mock(io.papermc.paper.datapack.DatapackManager.class); var pack=mock(io.papermc.paper.datapack.Datapack.class);
        when(plugin.getServer()).thenReturn(server); when(server.getDatapackManager()).thenReturn(packs);
        when(pack.getName()).thenReturn("file/customrpg_blood_moon"); when(packs.getEnabledPacks()).thenReturn(List.of(pack));
        doReturn(List.of(player)).when(server).getOnlinePlayers(); when(player.getWorld()).thenReturn(world); when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(world.getUID()).thenReturn(UUID.randomUUID()); when(world.getEnvironment()).thenReturn(World.Environment.NORMAL); when(world.getFullTime()).thenReturn(205000L);
        var offset=new java.util.concurrent.atomic.AtomicLong(40); when(player.getPlayerTimeOffset()).thenAnswer(i->offset.get()); when(player.isPlayerTimeRelative()).thenReturn(true);
        doAnswer(i->{ offset.set(i.getArgument(0)); return null; }).when(player).setPlayerTime(anyLong(),eq(true));
        var sky=new BloodMoonSky(plugin); assertTrue(sky.available());
        sky.update(Set.of()); assertEquals(-191960,offset.get());
        sky.update(Set.of(world.getUID())); assertEquals(40,offset.get());
        sky.update(Set.of()); when(world.getEnvironment()).thenReturn(World.Environment.NETHER); sky.update(Set.of());
        assertEquals(40,offset.get()); verify(world,never()).setFullTime(anyLong()); sky.close();
    }
    @Test void survivalRequiresContinuousPresenceAtDawnAndDeathResetWhileEliteCreditCanBeOffline() {
        var progress=new BloodMoonProgress(); var e=event(); UUID survivor=UUID.randomUUID(),dead=UUID.randomUUID(),offline=UUID.randomUUID(),helper=UUID.randomUUID();
        for(int i=0;i<10;i++) progress.tick(Set.of(survivor,dead,offline));
        progress.reset(dead); progress.tick(Set.of(survivor,dead));
        var elite=new WorldEventInstance.EventMob(UUID.randomUUID(),"blood_moon_elite","ELITE",1); elite.state=WorldEventInstance.MobState.DEAD;
        elite.damage.put(helper,8.0); elite.damage.put(dead,0.5); e.mobs.put(elite.id,elite);
        progress.finish(e,Set.of(survivor,dead),settings());
        assertEquals(Map.of("blood_moon_essence",8L),e.entitlements.get(survivor));
        assertEquals(Map.of("blood_moon_essence",3L,"blood_moon_crystal",1L),e.entitlements.get(helper));
        assertFalse(e.entitlements.containsKey(dead)); assertFalse(e.entitlements.containsKey(offline));
    }
    @Test void survivalAndCombatRewardsCombineAndRemainExactlyOnceAfterRestart() throws Exception {
        var repo=new WorldEventRepository(directory); var e=event(); UUID player=UUID.randomUUID();
        var progress=new BloodMoonProgress(); for(int i=0;i<10;i++) progress.tick(Set.of(player));
        var elite=new WorldEventInstance.EventMob(UUID.randomUUID(),"blood_moon_elite","ELITE",1);
        elite.state=WorldEventInstance.MobState.DEAD; elite.damage.put(player,50.0); e.mobs.put(elite.id,elite);
        progress.finish(e,Set.of(player),settings()); e.successful=true; e.state=WorldEventState.CLOSED; repo.events.put(e.id,e);
        var rewards=new EventRewardService(repo,new EventContributionService());
        assertEquals(EventRewardService.ClaimResult.GRANTED,rewards.claim(e,player));
        assertEquals(11,rewards.balance(player).get("blood_moon_essence"));
        var restarted=new WorldEventRepository(directory); restarted.load();
        assertEquals(EventRarity.EPIC,restarted.events.get(e.id).rarity);
        assertEquals(e.entitlements,restarted.events.get(e.id).entitlements);
        assertEquals(EventRewardService.ClaimResult.ALREADY_CLAIMED,new EventRewardService(restarted,new EventContributionService()).claim(restarted.events.get(e.id),player));
        assertEquals(3,YamlConfiguration.loadConfiguration(directory.resolve("state.yml").toFile()).getInt("version"));
    }
    @Test void cancelledNightCannotRewardEvenWithCombatCredit() throws Exception {
        var repo=new WorldEventRepository(directory); var e=event(); UUID player=UUID.randomUUID();
        e.contribution.put(player,200.0); e.entitlements.put(player,Map.of("blood_moon_essence",10L));
        e.state=WorldEventState.CLOSED;
        assertEquals(EventRewardService.ClaimResult.NOT_COMPLETED,new EventRewardService(repo,new EventContributionService()).claim(e,player));
    }
    @Test void fatalVirtualHpDamageCanBeCreditedAfterSynchronousDeathWithoutChangingMeteorRules() {
        UUID player=UUID.randomUUID(); var e=event(); e.state=WorldEventState.ACTIVE;
        var mob=new WorldEventInstance.EventMob(UUID.randomUUID(),"blood_moon_elite","ELITE",1); mob.state=WorldEventInstance.MobState.DEAD;
        var contributions=new EventContributionService(); contributions.damage(e,mob,player,100);
        assertEquals(100.0,mob.damage.get(player));
        var meteor=WorldEventLifecycleTest.event(); meteor.state=WorldEventState.ACTIVE;
        var oldMob=new WorldEventInstance.EventMob(UUID.randomUUID(),"meteor_elite","ELITE",1); oldMob.state=WorldEventInstance.MobState.DEAD;
        contributions.damage(meteor,oldMob,player,100); assertTrue(oldMob.damage.isEmpty());
    }
    @Test void interruptedBloodMoonRecoversWithoutRequiringATerrainSnapshot() throws Exception {
        var e=event(); e.state=WorldEventState.ACTIVE;
        var repo=new WorldEventRepository(directory.resolve("data/world-events")); repo.events.put(e.id,e); repo.save();
        Path config=directory.resolve("config/world_events.yml"); Files.createDirectories(config.getParent()); Files.copy(Path.of("src/main/resources/config/world_events.yml"),config);
        var plugin=mock(CustomRPG.class); var server=mock(Server.class);
        when(plugin.getServer()).thenReturn(server); when(plugin.getDataFolder()).thenReturn(directory.toFile());
        when(server.getPluginManager()).thenReturn(mock(org.bukkit.plugin.PluginManager.class));
        when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
        var manager=new WorldEventManager(plugin);
        assertEquals(WorldEventState.CLOSED,manager.find(e.id).state); assertFalse(manager.find(e.id).successful);
        assertTrue(manager.diagnostic().startsWith("Ready")); assertNull(manager.at(new Location(mock(World.class),0,64,0)));
        assertFalse(Files.exists(directory.resolve("data/world-events/snapshots/"+e.id+".yml")));
        manager.shutdown();
    }
    @Test void additionalWavesRespectCapSpawnElitesAndCleanUpOrTolerateSpawnCancellation() throws Exception {
        for(boolean cancelled:List.of(false,true)) {
            var config=new YamlConfiguration(); config.set("blood-moon.spawning.wave-seconds",3); config.set("blood-moon.spawning.max-alive",2);
            var plugin=mock(CustomRPG.class); var server=mock(Server.class); var world=mock(World.class); var player=mock(Player.class);
            when(plugin.getServer()).thenReturn(server); when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
            when(world.getUID()).thenReturn(UUID.randomUUID()); when(world.getName()).thenReturn("world"); when(world.getEnvironment()).thenReturn(World.Environment.NORMAL);
            when(world.getDifficulty()).thenReturn(Difficulty.NORMAL); when(world.getTime()).thenReturn(17000L); when(world.getFullTime()).thenReturn(17000L);
            when(world.getPlayers()).thenReturn(List.of(player)); when(server.getWorld(world.getUID())).thenReturn(world);
            when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
            when(player.getLocation()).thenReturn(new Location(world,1000,65,1000)); when(world.isChunkLoaded(anyInt(),anyInt())).thenReturn(true);
            when(world.getHighestBlockYAt(anyInt(),anyInt(),any(HeightMap.class))).thenReturn(64);
            var block=mock(org.bukkit.block.Block.class); when(world.getBlockAt(anyInt(),anyInt(),anyInt())).thenReturn(block);
            when(world.getBlockAt(any(Location.class))).thenReturn(block);
            var border=mock(WorldBorder.class); when(world.getWorldBorder()).thenReturn(border); when(border.isInside(any())).thenReturn(true);
            var manager=mock(WorldEventManager.class); when(manager.protection()).thenReturn(mock(ProtectionValidator.class));
            var mobs=mock(com.customrpg.managers.MobManager.class); when(plugin.getMobManager()).thenReturn(mobs);
            when(mobs.findSafeSpawnLocationExact(any())).thenAnswer(i->i.getArgument(0));
            var zones=mock(com.customrpg.managers.WorldZoneManager.class); when(plugin.getWorldZoneManager()).thenReturn(zones); when(zones.rollLevel(any())).thenReturn(15);
            var actors=new HashMap<UUID,org.bukkit.entity.LivingEntity>();
            when(server.getEntity(any(UUID.class))).thenAnswer(i->actors.get(i.getArgument(0)));
            when(mobs.spawnEventMob(anyString(),any(),anyInt(),any())).thenAnswer(i->{
                if(cancelled) return null;
                var living=mock(org.bukkit.entity.LivingEntity.class); when(living.getUniqueId()).thenReturn(UUID.randomUUID()); when(living.isValid()).thenReturn(true);
                when(living.getPersistentDataContainer()).thenReturn(mock(org.bukkit.persistence.PersistentDataContainer.class));
                java.util.function.Consumer<org.bukkit.entity.LivingEntity> setup=i.getArgument(3); setup.accept(living); actors.put(living.getUniqueId(),living); return living;
            });
            var repo=new WorldEventRepository(directory.resolve(cancelled?"cancelled":"spawned")); var controller=new BloodMoonController(plugin,repo,manager,BloodMoonSettings.load(config));
            controller.start(player.getLocation()); for(int i=0;i<12;i++) controller.tick();
            var e=repo.events.values().iterator().next(); assertEquals(WorldEventState.ACTIVE,e.state);
            if(cancelled) { assertTrue(e.mobs.values().stream().allMatch(m->m.state==WorldEventInstance.MobState.REMOVED_BY_CLEANUP)); assertTrue(actors.isEmpty()); }
            else {
                assertEquals(2,actors.size()); assertTrue(e.mobs.values().stream().anyMatch(m->m.rank.equals("ELITE")));
                var elite=e.mobs.values().stream().filter(m->m.rank.equals("ELITE")).findFirst().orElseThrow(); elite.damage.put(player.getUniqueId(),10.0);
                controller.death(e,elite);
            }
            when(world.getTime()).thenReturn(23000L); when(world.getFullTime()).thenReturn(23000L); controller.tick();
            assertTrue(e.successful); assertEquals(WorldEventState.CLOSED,e.state);
            if(!cancelled) { assertEquals(3L,e.entitlements.get(player.getUniqueId()).get("blood_moon_essence")); for(var actor:actors.values()) verify(actor).remove(); }
            controller.shutdown();
        }
    }
    @Test void configuredNightAndPhasesAreBounded() {
        var s=settings(); assertFalse(s.night(12999)); assertTrue(s.night(13000)); assertFalse(s.night(23000)); assertTrue(s.night(37000));
        assertEquals(0,s.phase(13000)); assertEquals(1,s.phase(17000)); assertEquals(2,s.phase(22000));
        var yaml=new YamlConfiguration(); yaml.set("blood-moon.spawning.max-alive",10000);
        assertThrows(IllegalArgumentException.class,()->BloodMoonSettings.load(yaml));
    }
    @Test void spawnOnlyProtectionIgnoresTerrainEditorsButNeverIgnoresGameplaySafeZones() {
        var plugin=mock(CustomRPG.class); var server=mock(Server.class); var plugins=mock(org.bukkit.plugin.PluginManager.class);
        when(plugin.getServer()).thenReturn(server); when(server.getPluginManager()).thenReturn(plugins);
        var safe=mock(com.customrpg.managers.SafeZoneManager.class); when(plugin.getSafeZoneManager()).thenReturn(safe);
        var areas=mock(com.customrpg.managers.ProtectionAreaManager.class); when(plugin.getProtectionAreaManager()).thenReturn(areas);
        when(plugin.getBossZoneManager()).thenReturn(mock(com.customrpg.managers.BossZoneManager.class));
        var protection=new ProtectionValidator(plugin); var at=new Location(mock(World.class),0,65,0);
        when(plugins.isPluginEnabled("FastAsyncWorldEdit")).thenReturn(true);
        assertNull(protection.rejectionForSpawning(at));
        when(safe.isInSafeZone(at)).thenReturn(true);
        assertEquals("Spawn / safe zone",protection.rejectionForSpawning(at));
        when(safe.isInSafeZone(at)).thenReturn(false); when(areas.isInProtectedArea2D(at)).thenReturn(true);
        assertEquals("CustomRPG protected region",protection.rejectionForSpawning(at));
        when(areas.isInProtectedArea2D(at)).thenReturn(false); when(plugins.isPluginEnabled("WorldGuard")).thenReturn(true);
        assertEquals("No protection adapter for WorldGuard",protection.rejectionForSpawning(at));
    }
    @Test void worldWideMobsAreNotConfinedToTheOneBlockMetadataCenter() {
        var manager=mock(WorldEventManager.class); var listener=new WorldEventListener(mock(CustomRPG.class),manager); var e=event(); e.state=WorldEventState.ACTIVE;
        var entity=mock(org.bukkit.entity.Zombie.class); var pdc=mock(org.bukkit.persistence.PersistentDataContainer.class);
        when(entity.getPersistentDataContainer()).thenReturn(pdc);
        when(pdc.get(com.customrpg.worldevent.mob.EventMobSpawner.EVENT_ID,org.bukkit.persistence.PersistentDataType.STRING)).thenReturn(e.id.toString());
        when(manager.find(e.id)).thenReturn(e);
        var world=mock(World.class); when(world.getUID()).thenReturn(e.world);
        var teleport=mock(org.bukkit.event.entity.EntityTeleportEvent.class); when(teleport.getEntity()).thenReturn(entity); when(teleport.getTo()).thenReturn(new Location(world,2000,80,2000));
        listener.mobTeleport(teleport); verify(teleport,never()).setCancelled(true);
        var target=mock(org.bukkit.event.entity.EntityTargetLivingEntityEvent.class); when(target.getEntity()).thenReturn(entity);
        listener.target(target); verify(target,never()).setCancelled(true);
    }
    @Test void controllerRejectsDaytimeAndNetherThenSettlesAtDawnWithoutTouchingTerrainOrChangingClock() throws Exception {
        CustomRPG plugin=mock(CustomRPG.class); Server server=mock(Server.class); World world=mock(World.class); Player player=mock(Player.class);
        when(plugin.getServer()).thenReturn(server); when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
        when(world.getUID()).thenReturn(UUID.randomUUID()); when(world.getName()).thenReturn("world"); when(world.getEnvironment()).thenReturn(World.Environment.NORMAL);
        when(world.getDifficulty()).thenReturn(Difficulty.HARD); when(world.getTime()).thenReturn(6000L); when(world.getFullTime()).thenReturn(6000L);
        when(server.getWorld(world.getUID())).thenReturn(world); when(world.getPlayers()).thenReturn(List.of(player));
        when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getLocation()).thenReturn(new Location(world,500,65,500));
        var manager=mock(WorldEventManager.class); when(manager.protection()).thenReturn(mock(ProtectionValidator.class));
        var repo=new WorldEventRepository(directory); var controller=new BloodMoonController(plugin,repo,manager,settings());
        assertTrue(controller.start(player.getLocation()).contains("夜晚")); assertTrue(repo.events.isEmpty());
        when(world.getTime()).thenReturn(13000L); when(world.getFullTime()).thenReturn(13000L);
        when(world.getEnvironment()).thenReturn(World.Environment.NETHER);
        assertTrue(controller.start(player.getLocation()).contains("主世界")); assertTrue(repo.events.isEmpty());
        when(world.getEnvironment()).thenReturn(World.Environment.NORMAL);
        controller.start(player.getLocation()); assertEquals(1,controller.activeCount());
        var e=repo.events.values().iterator().next();
        for(int i=0;i<10;i++) controller.tick();
        when(world.getTime()).thenReturn(23000L); when(world.getFullTime()).thenReturn(23000L); controller.tick();
        assertEquals(WorldEventState.CLOSED,e.state); assertTrue(e.successful); assertEquals(8L,e.entitlements.get(player.getUniqueId()).get("blood_moon_essence"));
        assertEquals(0,controller.activeCount());
        verify(world,never()).setTime(anyLong()); verify(world,never()).setFullTime(anyLong()); verify(world,never()).getBlockAt(anyInt(),anyInt(),anyInt());
        verify(world,never()).addPluginChunkTicket(anyInt(),anyInt(),any());
        controller.shutdown();
    }
}
