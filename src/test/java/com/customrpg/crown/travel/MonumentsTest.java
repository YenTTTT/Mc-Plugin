package com.customrpg.crown.travel;

import com.customrpg.crown.StoryStage;
import com.customrpg.crown.StoryStage.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MonumentsTest {
    @TempDir Path folder;
    private StoryStage stage;
    private Hero hero;

    @BeforeEach void wakeUp() {
        stage = new StoryStage(folder).start();
        hero = stage.join("阿拾");
        hero.log().step(2);
    }
    private void before(int pedestal) { hero.walk(stage.crown.data().pedestals().get(pedestal).at()); stage.tick(45); }
    private Location hall() { return stage.crown.travel().monuments().middle(true); }
    private List<Body> boxes() { return stage.things.stream().filter(b -> !b.removed && b.type == Interaction.class && stage.crown.npcs().who(b.entity) == null).toList(); }

    @Test void everyPedestalAndSteleStandsWhereTheMapPutIt() {
        hero.walk(hall().add(40, 0, 0));
        stage.tick(40);
        assertEquals(List.of(), stage.warnings);
        assertEquals(37, boxes().size(), "16 pedestals, 20 steles and the notice board of the village");
        // Blocks written by src/s1.py: the first pedestal stands north, the second 22.5 degrees further.
        assertTrue(boxes().stream().anyMatch(b -> b.at.getBlockX() == 455 && b.at.getBlockZ() == 395));
        assertTrue(boxes().stream().anyMatch(b -> b.at.getBlockX() == 459 && b.at.getBlockZ() == 395));
        for (var pedestal : stage.crown.data().pedestals())
            assertTrue(boxes().stream().anyMatch(b -> Math.abs(b.at.distance(pedestal.at().in(stage.world)) - 3) < 1), pedestal.race() + " is read from three steps away");
        for (var stele : stage.crown.data().steles()) assertTrue(boxes().stream().anyMatch(b -> Math.abs(b.at.distance(stele.at().in(stage.world)) - 3) < 1), stele.name());
    }
    @Test void standingBeforeAPedestalOpensItsPageOnce() {
        before(1);
        assertEquals(List.of("race:elf"), hero.pages);
        stage.tick(200);
        assertEquals(1, hero.pages.size(), "Closing it does not open it again");
        hero.walk(hall());
        stage.tick(40);
        before(9);
        assertEquals(List.of("race:elf", "race:dark_elf"), hero.pages);
        hero.race = "dark_elf";
        before(3);
        assertEquals(2, hero.pages.size(), "Who has chosen is left alone");
        Location stand = stage.crown.data().pedestals().get(3).at().in(stage.world);
        hero.touch(boxes().stream().min(java.util.Comparator.comparingDouble(b -> Math.abs(b.at.distance(stand) - 3))).orElseThrow());
        assertEquals("race:dwarf", hero.pages.getLast(), "but may still read");
    }
    @Test void passingByOpensNothing() {
        hero.walk(hall().add(0, 0, -5));
        stage.tick(100);
        assertEquals(List.of(), hero.pages);
        assertTrue(stage.shown.contains("hall_glimmer"));
    }
    @Test void aSteleOpensWhileThereIsSomethingToLearn() {
        var stele = stage.crown.data().steles().get(10);
        hero.walk(stele.at());
        stage.tick(60);
        assertEquals(List.of(), hero.pages);
        hero.stats.setTalentPoints(1);
        hero.walk(stage.crown.travel().monuments().middle(false));
        stage.tick(40);
        hero.walk(stele.at());
        stage.tick(60);
        assertEquals(List.of("talents:FROST"), hero.pages);
    }
    @Test void theHallAnswersAChoice() {
        before(0);
        hero.race = "human";
        stage.tick(20);
        assertTrue(stage.shown.contains("hall_chosen"));
        assertTrue(hero.titles.stream().anyMatch(t -> t.startsWith("人類")), hero.titles.toString());
        stage.tick(300);
        assertEquals(1, stage.shown.stream().filter("hall_chosen"::equals).count());
        assertTrue(hero.said().contains("第十三座"));
    }
    @Test void whoComesWithARaceIsNotGreetedLikeThat() {
        hero.race = "orc";
        before(2);
        stage.tick(60);
        assertFalse(stage.shown.contains("hall_chosen"));
    }
    @Test void theThirteenthStaysEmptyUntilTheEnd() {
        Location stone = stage.crown.travel().monuments().thirteenth();
        hero.walk(stone.clone().add(3, 0, 0));
        stage.tick(40);
        hero.touch(hero.box(stone));
        assertTrue(hero.chat.getLast().contains("刮掉"), hero.chat.getLast());
        assertEquals(0, stage.things.stream().filter(b -> !b.removed && b.text().equals("掌燈人")).count());
        hero.log().step(41);
        stage.tick(40);
        var name = stage.things.stream().filter(b -> !b.removed && b.text().equals("掌燈人")).findFirst().orElseThrow();
        assertTrue(hero.sees(name));
        var other = stage.join("新來的");
        other.walk(hero.at);
        stage.tick(40);
        assertFalse(other.sees(name));
        hero.touch(hero.box(stone));
        assertTrue(hero.chat.getLast().startsWith("掌燈人"));
        stage.crown.travel().monuments().onThirteenth(player -> { hero.chat.add("LORE"); return true; });
        hero.touch(hero.box(stone));
        assertEquals("LORE", hero.chat.getLast());
    }
    @Test void theHallSleepsWhenNobodyIsThere() {
        before(0);
        hero.walk(new Location(stage.world, -500, 70, -500));
        stage.tick(40);
        assertEquals(0, stage.things.stream().filter(b -> !b.removed).count());
    }
}
