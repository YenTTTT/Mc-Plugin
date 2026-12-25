package com.customrpg.crown;

import com.customrpg.CustomRPG;
import com.customrpg.players.PlayerFiles;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProgressTest {
    @TempDir Path folder;
    private final CustomRPG plugin = mock(CustomRPG.class);
    private final UUID player = UUID.randomUUID();
    @BeforeEach void setup() {
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger());
    }

    @Test void everythingSurvivesARestart() {
        var before = new Progress(plugin, new PlayerFiles(plugin.getLogger()));
        var log = before.of(player);
        assertEquals(1, log.step());
        log.step(7);
        log.count(3);
        assertTrue(log.mark("way.start"));
        assertFalse(log.mark("way.start"));
        log.add("road.7", 2);
        log.time("boss.mill", 1234567890123L);
        before.saveAll();
        var after = new Progress(plugin, new PlayerFiles(plugin.getLogger())).of(player);
        assertEquals(7, after.step());
        assertEquals(3, after.count());
        assertTrue(after.done(6));
        assertFalse(after.done(7));
        assertTrue(after.has("way.start"));
        assertEquals(2, after.number("road.7"));
        assertEquals(1234567890123L, after.time("boss.mill"));
    }
    @Test void aNewStepStartsCountingFromZero() {
        var log = new Progress(plugin, new PlayerFiles(plugin.getLogger())).of(player);
        log.count(5);
        log.step(6);
        assertEquals(0, log.count());
    }
    @Test void aDamagedFileIsNeverOverwritten() throws Exception {
        Path file = folder.resolve("crown/players/" + player + ".yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "step: [broken");
        when(plugin.getLogger()).thenReturn(mock(Logger.class));
        var progress = new Progress(plugin, new PlayerFiles(plugin.getLogger()));
        progress.of(player).step(12);
        progress.saveAll();
        assertEquals("step: [broken", Files.readString(file));
    }
    /** Ten bags written in the same moment would be felt by everybody. */
    @Test void manyAreWrittenDownOneAfterTheOther() {
        var server = mock(org.bukkit.Server.class); var clock = mock(org.bukkit.scheduler.BukkitScheduler.class); var tasks = new java.util.ArrayDeque<Runnable>();
        when(plugin.getServer()).thenReturn(server); when(server.getScheduler()).thenReturn(clock); when(plugin.isEnabled()).thenReturn(true);
        when(clock.runTaskLater(eq(plugin), any(Runnable.class), anyLong())).thenAnswer(call -> { tasks.add(call.getArgument(1)); return null; });
        var stats = mock(com.customrpg.managers.PlayerStatsManager.class); when(plugin.getPlayerStatsManager()).thenReturn(stats);
        var progress = new Progress(plugin, new PlayerFiles(plugin.getLogger()));
        var crowd = new java.util.ArrayList<org.bukkit.entity.Player>();
        for (int i = 0; i < 3; i++) {
            var one = mock(org.bukkit.entity.Player.class); UUID id = UUID.randomUUID();
            when(one.getUniqueId()).thenReturn(id); if (i != 1) when(server.getPlayer(id)).thenReturn(one);
            crowd.add(one);
        }
        crowd.forEach(progress::settleSoon); progress.settleSoon(crowd.getFirst());
        for (int i = 0; i < 3; i++) { assertEquals(1, tasks.size()); tasks.remove().run(); }
        assertTrue(tasks.isEmpty());
        verify(crowd.getFirst()).saveData(); verify(crowd.get(1), never()).saveData(); verify(crowd.getLast()).saveData();
        progress.settleSoon(crowd.getLast());
        assertEquals(1, tasks.size(), "Later ones start anew");
    }
    /** An empty file used to count as a new player: the whole story with all its rewards once more. */
    @Test void whoeverHasNoReadableStoryDoesNotGetIn() throws Exception {
        Path file = folder.resolve("crown/players/" + player + ".yml");
        Files.createDirectories(file.getParent());
        when(plugin.getLogger()).thenReturn(mock(Logger.class));
        var progress = new Progress(plugin, new PlayerFiles(plugin.getLogger()));
        var guest = mock(org.bukkit.entity.Player.class);
        when(guest.getUniqueId()).thenReturn(player);
        for (String text : new String[]{"", "step: 9\nnumbers: [{key: homes}]\n"}) {
            Files.writeString(file, text);
            clearInvocations(guest);
            progress.onJoin(new org.bukkit.event.player.PlayerJoinEvent(guest, net.kyori.adventure.text.Component.empty()));
            verify(guest).kick(any(net.kyori.adventure.text.Component.class));
            progress.of(player).step(2);
            progress.onQuit(new org.bukkit.event.player.PlayerQuitEvent(guest, net.kyori.adventure.text.Component.empty(), org.bukkit.event.player.PlayerQuitEvent.QuitReason.KICKED));
            assertEquals(text, Files.readString(file));
        }
        Files.writeString(file, "step: 9\n");
        clearInvocations(guest);
        progress.onJoin(new org.bukkit.event.player.PlayerJoinEvent(guest, net.kyori.adventure.text.Component.empty()));
        verify(guest, never()).kick(any(net.kyori.adventure.text.Component.class));
    }
}
