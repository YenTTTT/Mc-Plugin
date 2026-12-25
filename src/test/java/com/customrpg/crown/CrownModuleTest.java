package com.customrpg.crown;

import org.bukkit.World;
import org.bukkit.event.world.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CrownModuleTest {
    @TempDir Path folder;

    /** World managers unload and load worlds while players are online. */
    @Test void theStoryRestsWhileItsWorldIsUnloadedAndGoesOnAfterwards() {
        StoryStage stage = new StoryStage(folder).start();
        StoryStage.Hero hero = stage.join("阿拾");
        stage.tick(600);
        hero.log().step(5);
        World story = stage.world, other = mock(World.class);
        when(other.getUID()).thenReturn(UUID.randomUUID());
        when(other.getName()).thenReturn("world"); when(other.getEnvironment()).thenReturn(World.Environment.NETHER);
        when(other.getSpawnLocation()).thenReturn(new org.bukkit.Location(other, 900, 70, 900));
        hero.at = new org.bukkit.Location(other, 0, 64, 0);
        stage.call(new WorldUnloadEvent(story));
        when(stage.server.getWorlds()).thenReturn(List.of(other));
        when(stage.server.getWorld(any(UUID.class))).thenReturn(null);
        assertEquals(5, new Progress(stage.plugin, stage.plugin.getPlayerStatsManager().files()).of(hero.id).step(), "Nothing waits in memory for an autosave that does not come any more");
        stage.tick(200);
        assertFalse(stage.crown.running());

        when(stage.server.getWorlds()).thenReturn(List.of(other, story));
        when(stage.server.getWorld(any(UUID.class))).thenReturn(story);
        stage.call(new WorldLoadEvent(story));
        assertTrue(stage.crown.running());
        hero.walk(stage.crown.data().spawn());
        stage.tick(200);
        assertFalse(stage.board(hero).lines().isEmpty());
        assertEquals(List.of(), stage.warnings);
    }
}
