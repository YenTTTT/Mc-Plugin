package com.customrpg.worldevent;

import com.customrpg.worldevent.core.WorldEventDefinition;
import com.customrpg.worldevent.location.*;
import com.customrpg.worldevent.meteor.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.nio.file.Path;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MeteorPermanentTerrainTest {
    MeteorImpactEvent definition() throws Exception {
        var yaml=new YamlConfiguration(); yaml.load(Path.of("src/main/resources/config/world_events.yml").toFile());
        return new MeteorImpactEvent(yaml.getConfigurationSection("world-events.meteor"));
    }
    World world(int highest) {
        World world=mock(World.class); when(world.getUID()).thenReturn(UUID.randomUUID());
        when(world.getEnvironment()).thenReturn(World.Environment.NORMAL); when(world.getDifficulty()).thenReturn(Difficulty.NORMAL);
        when(world.getMinHeight()).thenReturn(-64); when(world.getMaxHeight()).thenReturn(320);
        when(world.isChunkLoaded(anyInt(),anyInt())).thenReturn(true);
        when(world.getHighestBlockYAt(anyInt(),anyInt(),eq(HeightMap.WORLD_SURFACE))).thenReturn(highest);
        var border=mock(WorldBorder.class); when(border.isInside(any())).thenReturn(true); when(world.getWorldBorder()).thenReturn(border);
        return world;
    }
    @ParameterizedTest @CsvSource({"63,minecraft:water[level=0]","140,minecraft:copper_ore","140,minecraft:chest[facing=north]","319,minecraft:bedrock"})
    void permanentImpactsAcceptFluidsOresContainersAndHeightLimitWithoutAnEmptyVolumeRequirement(int highest,String before) throws Exception {
        var world=world(highest); var definition=definition(); var service=new EventLocationService(mock(ProtectionValidator.class),4);
        var site=service.validatePermanent(new Location(world,0,65,0),definition.requirements(),List.of(),false,false);
        assertNotNull(site); assertTrue(definition.permanentTerrain());
        assertEquals(Math.min(highest-3,307),site.center().getBlockY());
        var block=mock(Block.class); var data=mock(BlockData.class); when(data.getAsString()).thenReturn(before); when(block.getBlockData()).thenReturn(data);
        when(world.getBlockAt(anyInt(),anyInt(),anyInt())).thenReturn(block);
        var snapshot=service.snapshot(UUID.randomUUID(),definition,site,42);
        assertFalse(snapshot.blocks().isEmpty()); assertTrue(snapshot.blocks().stream().allMatch(b->b.before().equals(before)));
        assertTrue(snapshot.blocks().stream().anyMatch(b->b.after().equals("minecraft:air")));
        assertTrue(snapshot.blocks().stream().anyMatch(b->b.after().equals("minecraft:obsidian")));
        assertTrue(snapshot.blocks().stream().allMatch(b->b.position().y()<320&&b.position().y()>=-64));
        assertTrue(snapshot.blocks().size()<10000);
        verify(block,never()).isEmpty(); verify(block,never()).getState();
    }
    @Test void announcedPermanentImpactKeepsItsHeightEvenIfTerrainChangesBeforeLanding() throws Exception {
        var world=world(140); var protection=mock(ProtectionValidator.class); var service=new EventLocationService(protection,4);
        var definition=definition(); var site=service.validatePermanent(new Location(world,0,65,0),definition.requirements(),List.of(),false,false);
        assertNotNull(site); when(world.getHighestBlockYAt(anyInt(),anyInt(),eq(HeightMap.WORLD_SURFACE))).thenReturn(319);
        clearInvocations(world);
        var impact=service.validatePermanent(site.center(),definition.requirements(),List.of(),false,true);
        assertNotNull(impact); assertEquals(site.center().getBlockY(),impact.center().getBlockY());
        verify(world,never()).getHighestBlockYAt(anyInt(),anyInt(),any(HeightMap.class));
        when(protection.rejection(any())).thenReturn("Claim denied");
        assertNull(service.validatePermanent(site.center(),definition.requirements(),List.of(),false,true));
        assertEquals("Claim denied",service.lastRejection);
    }
    @Test void emptyAirRemainsInThePermanentPlanSoLaterObstructionsAreForceCleared() throws Exception {
        var world=world(64); var definition=definition(); var service=new EventLocationService(mock(ProtectionValidator.class),4);
        var site=service.validatePermanent(new Location(world,0,65,0),definition.requirements(),List.of(),false,false);
        var block=mock(Block.class); var air=mock(BlockData.class); when(air.getAsString()).thenReturn("minecraft:air"); when(block.getBlockData()).thenReturn(air);
        when(world.getBlockAt(anyInt(),anyInt(),anyInt())).thenReturn(block);
        var snapshot=service.snapshot(UUID.randomUUID(),definition,site,42);
        assertTrue(snapshot.blocks().stream().anyMatch(b->b.before().equals("minecraft:air")&&b.after().equals("minecraft:air")));
    }
    @Test void permanentModeIsDefaultForExistingConfigsAndTemporaryModeRemainsAvailable() throws Exception {
        var yaml=new YamlConfiguration(); yaml.load(Path.of("src/main/resources/config/world_events.yml").toFile());
        var section=yaml.getConfigurationSection("world-events.meteor"); section.set("terrain-mode",null);
        assertTrue(new MeteorImpactEvent(section).permanentTerrain());
        section.set("terrain-mode","TEMPORARY_ARENA"); assertFalse(new MeteorImpactEvent(section).permanentTerrain());
        section.set("terrain-mode","unknown"); assertThrows(IllegalArgumentException.class,()->new MeteorImpactEvent(section));
    }
}
