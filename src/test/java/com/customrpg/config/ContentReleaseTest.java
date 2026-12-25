package com.customrpg.config;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class ContentReleaseTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 18, 7, 30, 5);
    @TempDir Path home;

    private Path write(String path, String text) throws IOException {
        Path file = home.resolve(path);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, text);
    }
    @Test void aNewServerHasNothingToMove() throws IOException {
        assertNull(ContentRelease.apply(home, NOW));
        assertEquals(String.valueOf(ContentRelease.CURRENT), Files.readString(home.resolve(ContentRelease.MARK)).strip());
        assertFalse(Files.exists(home.resolve(ContentRelease.ARCHIVE)));
    }
    @Test void oldContentIsSetAsideCompletelyAndPlayersAreLeftAlone() throws IOException {
        write("config/weapons/types/old.yml", "sword: 1"); write("config/config.yml", "a: b"); write("equipment/sets.yml", "x: 1");
        write("data/players/one.yml", "level: 60"); write("data/talents/one.yml", "fire: 3"); write("data/world-events/state.yml", "wallet: 5");
        Path archive = ContentRelease.apply(home, NOW);
        assertEquals(home.resolve("data/old-content/20261218-073005"), archive);
        assertEquals("sword: 1", Files.readString(archive.resolve("config/weapons/types/old.yml")));
        assertEquals("x: 1", Files.readString(archive.resolve("equipment/sets.yml")));
        assertFalse(Files.exists(home.resolve("config"))); assertFalse(Files.exists(home.resolve("equipment")));
        assertEquals("level: 60", Files.readString(home.resolve("data/players/one.yml")));
        assertEquals("fire: 3", Files.readString(home.resolve("data/talents/one.yml")));
        assertEquals("wallet: 5", Files.readString(home.resolve("data/world-events/state.yml")));
    }
    @Test void whatTheOwnerChangesAfterwardsStays() throws IOException {
        ContentRelease.apply(home, NOW);
        write("config/mobs/mill.yml", "my own monster");
        assertNull(ContentRelease.apply(home, NOW.plusDays(1)));
        assertEquals("my own monster", Files.readString(home.resolve("config/mobs/mill.yml")));
    }
    @Test void aStartThatWasCutOffIsFinishedByTheNextOne() throws IOException {
        // The folder config had already been moved when the server died; the mark was never written.
        write("data/old-content/20261218-073005/config/config.yml", "a: b"); write("equipment/runes.yml", "y: 2");
        Path archive = ContentRelease.apply(home, NOW.plusMinutes(1));
        assertEquals("y: 2", Files.readString(archive.resolve("equipment/runes.yml")));
        assertEquals("a: b", Files.readString(home.resolve("data/old-content/20261218-073005/config/config.yml")));
    }
    @Test void aDamagedMarkNeverDeletesAnything() throws IOException {
        write(ContentRelease.MARK, "???"); write("config/config.yml", "mine");
        assertEquals("mine", Files.readString(ContentRelease.apply(home, NOW).resolve("config/config.yml")));
    }
}
