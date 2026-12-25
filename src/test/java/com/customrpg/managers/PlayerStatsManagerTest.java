package com.customrpg.managers;

import com.customrpg.CustomRPG;
import org.bukkit.Server;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PlayerStatsManagerTest {
    @TempDir Path directory;
    final UUID id = UUID.randomUUID();
    final Player player = mock(Player.class);
    final Server server = mock(Server.class);
    final List<String> rises = new ArrayList<>();
    PlayerStatsManager manager;

    @BeforeEach void setup() { when(player.getUniqueId()).thenReturn(id); manager = manager(); }
    /** A server start on the same folder. */
    private PlayerStatsManager manager() {
        CustomRPG plugin = mock(CustomRPG.class);
        when(plugin.getDataFolder()).thenReturn(directory.toFile());
        Logger log = Logger.getAnonymousLogger(); log.setUseParentHandlers(false);
        when(plugin.getLogger()).thenReturn(log);
        when(server.getScheduler()).thenReturn(mock(BukkitScheduler.class)); when(plugin.getServer()).thenReturn(server);
        var made = new PlayerStatsManager(plugin);
        made.onAscent((who, from, to) -> rises.add(from + ">" + to));
        return made;
    }
    private Path file() { return directory.resolve("data/players/" + id + ".yml"); }
    private YamlConfiguration disk() { return YamlConfiguration.loadConfiguration(file().toFile()); }

    @Test void savesAndReloadsLongExperienceAndTalentPoints() {
        manager.getStats(id).setExp(8_000_000_000L);
        manager.getStats(id).setTalentPoints(17);
        manager.saveStats(id);
        manager.unloadStats(id);
        assertEquals(8_000_000_000L, manager.getStats(id).getExp());
        assertEquals(17, manager.getStats(id).getTalentPoints());
    }
    @Test void anOldFileLoadsAndKeepsWhatThisVersionDoesNotKnow() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "stats:\n  balance-version: 2\n  strength: 12\n  level: 9\n  exp: 45\n  talentPoints: 3\nbalance-migration:\n  original-level: 80\n");
        assertEquals(12, manager.getStats(id).getStrength()); assertEquals(9, manager.getStats(id).getLevel()); assertEquals(45, manager.getStats(id).getExp());
        manager.getStats(id).setStrength(13); manager.saveStats(id);
        assertEquals(13, disk().getInt("stats.strength")); assertEquals(80, disk().getInt("balance-migration.original-level")); assertEquals(3, disk().getInt("stats.talentPoints"));
    }
    @Test void aKillWritesNothingUntilTheMinuteIsOver() {
        when(server.getPlayer(id)).thenReturn(player);
        manager.addExp(player, 30); manager.addExp(player, 30);
        assertFalse(Files.exists(file()));
        manager.saveChanged();
        assertEquals(60, disk().getLong("stats.exp"));
    }
    @Test void whatHasNotChangedIsNotWrittenAgain() throws Exception {
        when(server.getPlayer(id)).thenReturn(player);
        manager.addExp(player, 30); manager.saveChanged();
        Files.delete(file());
        manager.saveChanged(); manager.saveStats(id);
        assertFalse(Files.exists(file()));
        manager.getStats(id).setMagic(1);
        manager.saveChanged();
        assertTrue(Files.exists(file()));
    }
    @Test void whoComesBackAtOnceFindsTheNewestNumbersAndStoppingLosesNothing() {
        manager.start();
        for (int i = 1; i <= 50; i++) {
            manager.getStats(id).setExp(i);
            manager.saveStats(id); manager.unloadStats(id);
            assertEquals(i, manager.getStats(id).getExp());
        }
        manager.getStats(id).setExp(77);
        manager.shutdown();
        assertEquals(77, disk().getLong("stats.exp"));
        assertEquals(77, manager().getStats(id).getExp());
    }
    @Test void somebodyWhoIsNotHereIsSavedAndForgotten() {
        manager.getStats(id).setExp(5);
        manager.saveChanged();
        assertEquals(5, disk().getLong("stats.exp"));
        var before = manager.getStats(id);
        manager.saveChanged();
        assertNotSame(before, manager.getStats(id));
    }
    @Test void malformedPlayerFileIsNeverOverwrittenWithDefaults() throws Exception {
        String broken = "stats: [unterminated";
        Files.writeString(file(), broken);
        manager.getStats(id).setStrength(99);
        assertFalse(manager.isDataAvailable(player));
        manager.addExp(player, 5000);
        assertTrue(rises.isEmpty());
        manager.saveStats(id);
        assertFalse(manager.saveAfter(id, directory.resolve("other.yml"), "x"));
        assertFalse(Files.exists(directory.resolve("other.yml")));
        manager.unloadStats(id);
        manager.getStats(id);
        manager.shutdown();
        assertEquals(broken, Files.readString(file()));
    }
    @Test void severalLevelsAreOneRise() {
        manager.addExp(player, 100 + 200 + 300 + 50);
        assertEquals(List.of("1>4"), rises);
        var stats = manager.getStats(id);
        assertEquals(4, stats.getLevel()); assertEquals(50, stats.getExp()); assertEquals(9, stats.getStatPoints()); assertEquals(3, stats.getTalentPoints());
        // A level is worth a file of its own.
        assertEquals(4, disk().getInt("stats.level"));
        manager.addExp(player, Long.MAX_VALUE);
        assertEquals(60, manager.getStats(id).getLevel());
        assertEquals(List.of("1>4", "4>60"), rises);
        manager.addExp(player, 1000);
        assertEquals(2, rises.size());
    }
    @Test void aFileEditedByHandIsTakenOver() throws Exception {
        manager.getStats(id).setStrength(5); manager.saveStats(id);
        assertFalse(manager.reload(id));
        Files.writeString(file(), Files.readString(file()).replace("strength: 5", "strength: 8"));
        assertTrue(manager.reload(id));
        assertEquals(8, manager.getStats(id).getStrength());
    }
    @Test void pointsAndWhatWasBoughtWithThemReachTheDiskTogether() throws Exception {
        Path talents = directory.resolve("data/talents/x.yml");
        manager.getStats(id).setTalentPoints(4);
        assertTrue(manager.saveBefore(id, talents, "ranks: 1"));
        assertEquals(4, disk().getInt("stats.talentPoints")); assertEquals("ranks: 1", Files.readString(talents));
        // Neither side moves when one of them cannot be written.
        Files.createDirectories(talents.resolveSibling("x.yml.tmp").resolve("inside"));
        manager.getStats(id).setTalentPoints(3);
        manager.saveBefore(id, talents, "ranks: 2");
        assertEquals(4, disk().getInt("stats.talentPoints")); assertEquals("ranks: 1", Files.readString(talents));
    }
    @Test void atomicReplacementProducesCompleteYaml() throws Exception {
        Path file = directory.resolve("player.yml");
        Files.writeString(file, "old: true\n");
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("stats.name", "冒險者");
        PlayerStatsManager.saveAtomically(yaml, file.toFile());
        var loaded = YamlConfiguration.loadConfiguration(file.toFile());
        assertEquals("冒險者", loaded.getString("stats.name"));
        assertFalse(loaded.contains("old"));
        assertFalse(Files.exists(directory.resolve("player.yml.tmp")));
    }
    @Test void failedTemporaryWritePreservesOriginalFile() throws Exception {
        Path file = directory.resolve("player.yml");
        Files.writeString(file, "original: true\n");
        YamlConfiguration yaml = mock(YamlConfiguration.class);
        doThrow(new IOException("disk failure")).when(yaml).save(any(java.io.File.class));
        assertThrows(IOException.class, () -> PlayerStatsManager.saveAtomically(yaml, file.toFile()));
        assertEquals("original: true\n", Files.readString(file));
    }
}
