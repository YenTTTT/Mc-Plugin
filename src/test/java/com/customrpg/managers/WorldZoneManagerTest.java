package com.customrpg.managers;

import com.customrpg.CustomRPG;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WorldZoneManagerTest {
    @TempDir Path directory;
    WorldZoneManager manager;
    World world;

    @BeforeEach void setup() throws Exception {
        Path file = directory.resolve("config/world_zones.yml");
        Files.createDirectories(file.getParent());
        Files.copy(Path.of("src/main/resources/config/world_zones.yml"), file);
        CustomRPG plugin = mock(CustomRPG.class);
        when(plugin.getDataFolder()).thenReturn(directory.toFile());
        manager = new WorldZoneManager(plugin);
        world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(world.getEnvironment()).thenReturn(World.Environment.NORMAL);
        when(world.getSpawnLocation()).thenAnswer(i -> new Location(world, 1000, 80, -500));
    }

    @Test void usesHorizontalDistanceFromEachWorldSpawnAtEveryBoundary() {
        int[] boundaries = {150, 700, 1600, 2800, 4500, 6500, 8500};
        String[] ids = {"starter", "frontier", "wilderness", "danger", "frontier_depths", "endgame", "endgame"};
        assertTrue(manager.isSafeZone(new Location(world, 1149, -50, -500)));
        assertFalse(manager.isSafeZone(new Location(world, 1150, 300, -500)));
        for (int i = 0; i < boundaries.length; i++) {
            Location location = new Location(world, 1000 + boundaries[i], 250, -500);
            assertEquals(ids[i], manager.getZone(location).id());
            assertEquals(boundaries[i], manager.getDistance(location));
            assertEquals(manager.getBaseLevel(location), manager.getBaseLevel(location.clone().add(0, -300, 0)));
        }
    }

    /** One wrong number here used to keep the whole plugin from starting. */
    @Test void aFileWithAMistakeIsReplacedByTheOneInTheJar() throws Exception {
        CustomRPG plugin = mock(CustomRPG.class);
        var silent = java.util.logging.Logger.getAnonymousLogger();
        silent.setUseParentHandlers(false);
        when(plugin.getLogger()).thenReturn(silent);
        when(plugin.getDataFolder()).thenReturn(directory.toFile());
        when(plugin.getResource("config/world_zones.yml")).thenAnswer(call -> Files.newInputStream(Path.of("src/main/resources/config/world_zones.yml")));
        Path file = directory.resolve("config/world_zones.yml");
        for (String text : new String[]{"zones: {}\n", Files.readString(file).replace("max-distance: 700", "max-distance: 650")}) {
            Files.writeString(file, text);
            assertEquals("starter", new WorldZoneManager(plugin).getZone(new Location(world, 1690, 64, -500)).id());
            assertEquals(text, Files.readString(file));
        }
    }
    @Test void levelVariationNeverEscapesZoneAndRespectsDimensionMinimum() {
        for (int distance = 150; distance <= 10_000; distance += 11) {
            Location location = new Location(world, 1000 + distance, 64, -500);
            int level = manager.rollLevel(location);
            var zone = manager.getZone(location);
            assertTrue(level >= zone.minLevel() && level <= zone.maxLevel());
        }
        when(world.getEnvironment()).thenReturn(World.Environment.NETHER);
        assertFalse(manager.isSafeZone(new Location(world, 1000, 64, -500)));
        assertEquals(30, manager.getBaseLevel(new Location(world, 1000, 64, -500)));
        when(world.getEnvironment()).thenReturn(World.Environment.THE_END);
        assertEquals(50, manager.getBaseLevel(new Location(world, 1000, 64, -500)));
    }


}
