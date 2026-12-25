package com.customrpg.crown.quest;

import com.customrpg.crown.StoryStage;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Nobody has to ask where to go next. */
class GuideTest {
    @TempDir Path folder;
    private StoryStage stage;
    private StoryStage.Hero hero;
    private Guide guide;
    @BeforeEach void setup() {
        stage = new StoryStage(folder).start();
        hero = stage.join("阿拾");
        hero.race = "elf";
        guide = stage.crown.quests().guide();
        stage.tick(40);
    }
    private Location at(double x, double y, double z) { return new Location(stage.world, x + .5, y, z + .5); }
    private void step(int number) { stage.crown.quests().set(hero.player, number); }
    private Guide.Way way() { stage.tick(20); return guide.way(hero.player); }
    private static void near(Location wanted, Location found) { assertTrue(wanted.distance(found) < 2, wanted.toVector() + " but " + found.toVector()); }
    private List<StoryStage.Body> marks() { return stage.things.stream().filter(b -> !b.removed && "guide".equals(com.customrpg.crown.CrownTags.owner(b.entity))).toList(); }

    @Test void theArrowTurnsWithThePlayer() {
        hero.walk(at(0, 70, 0));
        String[] seen = new String[8];
        Location goal = at(0, 70, 100);
        for (int i = 0; i < 8; i++) { hero.at.setYaw(i * 45); seen[i] = Guide.pointer(hero.player, goal).substring(0, 1); }
        // Yaw 0 looks south, straight at it; turning right lets it wander to the left.
        assertArrayEquals(new String[]{"↑", "↖", "←", "↙", "↓", "↘", "→", "↗"}, seen);
        assertEquals("↗ 100 格", Guide.pointer(hero.player, goal));
        assertEquals("上面 14 格", Guide.pointer(hero.player, at(2, 84, 2)));
        assertEquals("就在這裡", Guide.pointer(hero.player, at(1, 70, 1)));
    }
    @Test void theNeedlePointsToTheGoalOfTheStory() {
        near(at(498, 74, 414), way().at());
        near(at(498, 74, 414), hero.compass);
        step(9);
        assertEquals("暖爐丘", way().place());
        near(at(536, 73, 181), hero.compass);
        step(41);
        assertNull(way());
        near(stage.crown.data().spawn().in(stage.world), hero.compass);
    }
    @Test void aGoalUnderTheGroundBeginsAtItsEntrance() {
        step(7);
        assertEquals(Guide.Leg.ENTRANCE, way().leg());
        assertEquals("老磨坊入口", way().place());
        near(at(457, 76, 296), way().at());
        hero.walk(at(457, 76, 293));
        assertEquals(Guide.Leg.GOAL, way().leg(), "On the doorstep it already points down");
        hero.walk(at(457, 60, 282));
        assertEquals(Guide.Leg.GOAL, way().leg());
        assertTrue(way().at().getY() < 60);
        step(9);
        assertEquals(Guide.Leg.EXIT, way().leg(), "The next goal is outside");
        near(at(457, 76, 296), way().at());
        hero.walk(at(445, 53, 252));
        near(at(440, 53, 257), way().at());
    }
    @Test void everyStepHasAWayAndEveryDungeonADoorAboveIt() {
        for (int number = 1; number <= 40; number++) {
            step(number);
            hero.walk(at(495, 74, 405));
            var way = way();
            assertNotNull(way, "step " + number);
            assertTrue(way.at().getY() > 60, "From the village the way never begins below the ground: " + number + " " + way);
            var step = stage.crown.data().step(number);
            hero.walk(step.target());
            if (stage.crown.world().zone(hero.at).area().isEmpty()) continue;
            assertEquals(Guide.Leg.GOAL, way().leg(), "step " + number);
        }
        for (String id : List.of("mill", "tree", "mine", "crypt", "forge", "nameless")) {
            var out = stage.crown.world().read("crown/story.yml").getIntegerList("ways." + id + ".out");
            assertEquals(id, stage.crown.world().zone(at(out.get(0), out.get(1), out.get(2))).area(), "The lift stands inside " + id);
        }
        assertEquals(List.of(), stage.warnings);
    }
    @Test void whoStillHasToChooseIsLedThere() {
        hero.race = null;
        step(2);
        hero.talkTo("keeper");
        assertEquals("命運殿", way().place());
        near(at(455, 74, 405), way().at());
        hero.race = "elf";
        assertEquals("拾星村・命運殿", way().place());
    }
    @Test void aSideQuestMayTakeTheNeedleForAWhile() {
        Location[] hen = {at(520, 74, 380)};
        guide.follow(hero.player, "hen", "走丟的雞", () -> hen[0]);
        assertEquals("hen", guide.followed(hero.player));
        assertEquals("走丟的雞", way().place());
        near(hen[0], hero.compass);
        hen[0] = null;
        assertEquals("拾星村・星泉", way().place(), "When it is over the story takes over again");
        assertEquals("", guide.followed(hero.player));
        guide.follow(hero.player, "hen", "走丟的雞", () -> at(520, 74, 380));
        guide.unfollow(hero.player);
        assertEquals("拾星村・星泉", way().place());
    }
    @Test void onlyTheOneWhoSeeksSeesTheMark() {
        var other = stage.join("路人");
        hero.walk(at(498, 74, 360));
        other.walk(at(498, 74, 360));
        step(6);
        stage.crown.quests().set(other.player, 41);
        stage.tick(20);
        assertEquals(2, marks().size(), "A column and an arrow");
        for (var mark : marks()) {
            assertTrue(hero.sees(mark));
            assertFalse(other.sees(mark));
        }
        near(at(498, 74, 414), marks().getFirst().at);
        hero.walk(at(498, 74, 402));
        stage.tick(20);
        assertEquals(1, marks().size(), "Close by the column would only be in the way");
        hero.walk(at(498, 74, 409));
        stage.tick(20);
        assertEquals(0, marks().size(), "燈伯 has a sign of his own");
        hero.walk(at(498, 74, 360));
        stage.tick(20);
        stage.quit(hero);
        assertEquals(0, marks().size());
    }
    @Test void trackingCanBeSwitchedOffAndStaysSo() {
        hero.walk(at(498, 74, 360));
        guide.track(hero.player, false);
        assertNull(way());
        assertEquals(0, marks().size());
        assertFalse(stage.board(hero).lines().stream().anyMatch(line -> line.contains("格")));
        stage.stop();
        stage = new StoryStage(folder).start();
        hero = stage.join("阿拾", hero.id);
        stage.tick(20);
        assertFalse(stage.crown.quests().guide().tracking(hero.player));
    }
    @Test void theCompassDrawsTheWayOnTheGround() {
        stage.floor = 74;
        guide.compass().give(hero.player);
        assertTrue(guide.compass().carried(hero.player));
        hero.walk(at(498, 74, 380));
        guide.track(hero.player, false);
        var event = hero.use(5, null);
        assertEquals(Event.Result.DENY, event.useItemInHand());
        assertTrue(stage.shown.contains("guide_trail"));
        assertTrue(guide.tracking(hero.player), "Who asks the way wants to know it");
        assertTrue(hero.said().contains("拾星村・星泉　"), hero.said());
        stage.shown.clear();
        hero.use(5, null);
        assertEquals(List.of(), stage.shown, "One answer at a time");
    }
    @Test void aLodestoneDoesNotGetTheNeedle() {
        guide.compass().give(hero.player);
        Block lodestone = mock(Block.class);
        when(lodestone.getType()).thenReturn(Material.LODESTONE);
        when(lodestone.getLocation()).thenReturn(new Location(stage.world, 0, 0, 0));
        var event = hero.use(5, lodestone);
        assertEquals(Event.Result.DENY, event.useItemInHand());
        assertFalse(stage.shown.contains("guide_trail"), "That click belongs to the stone");
    }
    @Test void nothingIsLeftWhenTheServerStops() {
        hero.walk(at(498, 74, 360));
        stage.tick(20);
        assertEquals(2, marks().size());
        stage.stop();
        assertEquals(0, marks().size());
        assertEquals(0, stage.runningTasks());
    }
}
