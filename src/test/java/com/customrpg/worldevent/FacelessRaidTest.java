package com.customrpg.worldevent;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FacelessRaidTest {
    @TempDir Path folder;
    private EventField world;
    @BeforeEach void start() { world = new EventField(folder); world.events.start(); }
    /** The writer has to be done before the folder goes. */
    @AfterEach void theWriterIsDone() { if (world != null) world.events.shutdown(); }

    @Test void threeWavesAnOfficerAndAnOrder() {
        var hero = world.join(0, 0, 20);
        var event = world.begin("faceless_raid", hero);
        for (int i = 0; i < 200 && event.phase() != WorldEvent.Phase.AFTERMATH; i++) { world.seconds(1); if (i % 2 == 0) world.slay(event, hero); }
        assertTrue(event.won());
        world.seconds(5);
        assertTrue(hero.messages.stream().anyMatch(line -> line.startsWith("空盔甲裡有一張命令")), hero.messages.toString());
        assertTrue(world.field.given.stream().anyMatch(item -> item.startsWith("vanilla:emerald")));
        assertTrue(world.field.experience.get(hero.id) > 0);
        world.seconds(20);
        assertEquals(WorldEvent.Phase.GONE, event.phase());
        assertEquals(List.of(), world.leftovers());
        assertEquals(List.of(), world.trouble());
    }
    @Test void withoutDefendersTheFlagFalls() {
        var hero = world.join(0, 0, 20);
        var event = world.begin("faceless_raid", hero);
        world.seconds(10);
        // The hero watches from afar while everybody pulls.
        hero.at = world.field.at(60, 0);
        for (int i = 0; i < 160 && event.phase() == WorldEvent.Phase.RUNNING; i++) {
            for (var foe : world.field.monsters()) foe.at = event.site().at().add(1, 0, 1);
            world.seconds(1);
        }
        assertEquals(WorldEvent.Phase.AFTERMATH, event.phase());
        assertFalse(event.won());
        world.seconds(20);
        assertEquals(List.of(), world.leftovers());
    }
    @Test void moreDefendersMeetMoreSoldiers() {
        var hero = world.join(0, 0, 20);
        var event = world.begin("faceless_raid", hero);
        world.seconds(8);
        int alone = world.field.monsters().size();
        world.events.stopAll();
        world.tick(4);
        assertEquals(List.of(), world.leftovers());
        for (int i = 1; i < 8; i++) world.join(i, 2, 20);
        world.begin("faceless_raid", hero);
        world.seconds(8);
        assertTrue(world.field.monsters().size() > alone + 5, alone + " then " + world.field.monsters().size());
    }
}
