package com.customrpg.players;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;
import java.util.logging.*;

import static org.junit.jupiter.api.Assertions.*;

class PlayerFilesTest {
    @TempDir Path home;
    final UUID one = UUID.randomUUID(), two = UUID.randomUUID();
    final Logger log = Logger.getAnonymousLogger();
    PlayerFiles files;
    @BeforeEach void quiet() { log.setUseParentHandlers(false); files = new PlayerFiles(log); }

    @Test void theNewestTextIsReadAtOnceAndIsTheOneThatStays() throws Exception {
        files.start();
        Path file = home.resolve("a.yml");
        for (int i = 0; i <= 300; i++) {
            files.write(one, file, "n: " + i);
            assertEquals("n: " + i, files.read(one, file));
        }
        assertTrue(files.stop());
        assertEquals("n: 300", Files.readString(file));
        assertEquals("n: 300", files.read(one, file));
        assertNull(files.read(two, home.resolve("nobody.yml")));
    }
    @Test void afterStoppingEverythingIsWrittenByTheCaller() throws Exception {
        files.start(); files.stop();
        files.write(one, home.resolve("late.yml"), "late");
        assertEquals("late", Files.readString(home.resolve("late.yml")));
    }
    @Test void whatCannotBeWrittenWaitsAndIsTriedAgainAndStopsNobodyElse() throws Exception {
        // A folder of that name is in the way.
        Path blocked = home.resolve("b.yml"), beside = home.resolve("b2.yml");
        Files.createDirectories(blocked.resolve("inside"));
        files.write(one, List.of(Map.entry(blocked, "old"), Map.entry(beside, "pair")));
        files.write(two, home.resolve("c.yml"), "fine");
        assertEquals("fine", Files.readString(home.resolve("c.yml")));
        assertEquals("old", files.read(one, blocked));
        files.write(one, blocked, "new");
        Files.delete(blocked.resolve("inside")); Files.delete(blocked);
        files.retry();
        assertEquals("new", Files.readString(blocked));
        assertEquals("pair", Files.readString(beside));
        assertTrue(files.stop());
    }
    @Test void aPairOfWhichOneCannotBePreparedChangesNeitherFile() throws Exception {
        Path stats = home.resolve("stats.yml"), talents = home.resolve("talents.yml");
        Files.writeString(stats, "points: 5"); Files.writeString(talents, "ranks: 0");
        Files.createDirectories(home.resolve("talents.yml.tmp/inside"));
        files.write(one, List.of(Map.entry(stats, "points: 4"), Map.entry(talents, "ranks: 1")));
        assertEquals("points: 5", Files.readString(stats)); assertEquals("ranks: 0", Files.readString(talents));
        assertFalse(files.stop());
    }
    @Test void umlautsAndChineseSurvive() throws Exception {
        files.write(one, home.resolve("d/e/name.yml"), "名字: 燈伯");
        assertEquals("名字: 燈伯", Files.readString(home.resolve("d/e/name.yml")));
    }
}
