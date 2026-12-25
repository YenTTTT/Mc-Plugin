package com.customrpg.worldevent;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class WalletsTest {
    private static final UUID ANNA = new UUID(1, 2), BEN = new UUID(3, 4);
    @TempDir Path folder;
    private Path file;
    @BeforeEach void where() { file = folder.resolve("data/world-events/state.yml"); }
    private Wallets open() {
        Logger quiet = Logger.getAnonymousLogger();
        quiet.setUseParentHandlers(false);
        Wallets wallets = new Wallets(file, quiet);
        wallets.load();
        return wallets;
    }
    @Test void moneySurvivesAStop() {
        Wallets first = open();
        assertTrue(first.add(ANNA, "meteor_fragment", 9));
        first.flush();
        assertTrue(first.add(ANNA, "blood_moon_essence", 3));
        first.next(1234);
        first.close();
        Wallets second = open();
        assertEquals(Map.of("meteor_fragment", 9L, "blood_moon_essence", 3L), second.all(ANNA));
        assertEquals(1234, second.next());
        second.close();
    }
    @Test void aPriceIsPaidInFullOrNotAtAll() {
        Wallets wallets = open();
        wallets.add(ANNA, "meteor_fragment", 5);
        assertFalse(wallets.spend(ANNA, Map.of("meteor_fragment", 5L, "astral_crystal", 1L)));
        assertEquals(5, wallets.balance(ANNA, "meteor_fragment"));
        assertFalse(wallets.spend(ANNA, Map.of("meteor_fragment", -5L)));
        assertTrue(wallets.spend(ANNA, Map.of("meteor_fragment", 4L, "astral_crystal", 0L)));
        assertEquals(1, wallets.balance(ANNA, "meteor_fragment"));
        assertFalse(wallets.add(ANNA, "pebbles", 1));
        wallets.close();
    }
    @Test void filesOfOlderReleasesStillHoldTheirMoney() throws Exception {
        Files.createDirectories(file.getParent());
        for (int version = 1; version <= 3; version++) {
            Files.writeString(file, """
                    version: %d
                    next-trigger-at: 77
                    events:
                    - id: 0b7c8a1e-0000-4000-8000-000000000001
                      type: meteor
                      world: 0b7c8a1e-0000-4000-8000-000000000002
                      world-name: world
                      state: ACTIVE
                      permanent-terrain: true
                      mobs: []
                    wallets:
                      %s: {meteor_fragment: 12, meteor_core_fragment: 1}
                      %s: {blood_moon_essence: 8}
                    """.formatted(version, ANNA, BEN));
            Wallets wallets = open();
            assertFalse(wallets.locked());
            assertEquals(12, wallets.balance(ANNA, "meteor_fragment"));
            assertEquals(8, wallets.balance(BEN, "blood_moon_essence"));
            wallets.close();
            assertTrue(Files.readString(file).contains("version: 4"));
            assertFalse(Files.readString(file).contains("meteor\n"));
        }
    }
    @Test void aFileNobodyCanReadIsLeftAlone() throws Exception {
        Files.createDirectories(file.getParent());
        for (String broken : List.of("version: 9\nwallets: {}\n", "version: 1\nwallets:\n  " + ANNA + ": {meteor_fragment: -3}\n", "version: [1\n")) {
            Files.writeString(file, broken);
            Wallets wallets = open();
            assertTrue(wallets.locked());
            assertFalse(wallets.add(ANNA, "meteor_fragment", 1));
            assertFalse(wallets.spend(ANNA, Map.of()));
            wallets.next(5);
            wallets.flush();
            wallets.close();
            assertEquals(broken, Files.readString(file));
        }
    }
}
