package com.customrpg.crown.quest.play;

import com.customrpg.crown.StoryStage;
import org.bukkit.Location;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** What holds for every scene of the main quest, whatever is played in it. */
class PlaysTest {
    @TempDir Path folder;
    private int number;
    /** All of them, or only the ones named with -Dplays.only=7,16. */
    private static final List<Integer> STEPS = PlaysDataTest.book().all().stream().map(PlayPlan::step).filter(step -> System.getProperty("plays.only", "").isEmpty() || List.of(System.getProperty("plays.only").split(",")).contains("" + step)).toList();

    private PlayStage stage() { return PlayStage.open(folder.resolve("s" + number++)); }
    private static Stream<DynamicTest> each(Consumer<Integer> test) { return STEPS.stream().map(step -> DynamicTest.dynamicTest("step " + step, () -> test.accept(step))); }
    /** Whether the scene of this step counts as done. */
    private static boolean through(StoryStage.Hero hero, int step) { return hero.log().step() > step || hero.log().has("main.played." + step); }

    @TestFactory Stream<DynamicTest> everySceneCanBePlayedToItsEndAndLeavesNothingBehind() {
        return each(step -> {
            var on = stage();
            on.through(on.before(on.hero, step));
            assertTrue(through(on.hero, step));
            on.seconds(8);
            assertEquals(List.of(), on.left());
            on.clean();
        });
    }
    /** On a full server or in a blocked corner nobody can appear. Then the scene is easier, but it never waits for them. */
    @TestFactory Stream<DynamicTest> itGoesOnWhereNoMonsterFindsRoom() {
        return each(step -> {
            var on = stage();
            on.crowded = true;
            on.through(on.before(on.hero, step));
            assertTrue(through(on.hero, step));
            on.seconds(8);
            assertEquals(List.of(), on.left());
            on.clean();
        });
    }
    @TestFactory Stream<DynamicTest> whoComesBackLaterBeginsWithTheStageTheyHadReached() {
        return each(step -> {
            int stages = PlaysDataTest.book().of(step).stages().size();
            for (int i = 0; i < stages; i++) {
                var on = stage();
                on.hero.log().number("play." + step, i);
                var plan = on.before(on.hero, step);
                // Whoever had to speak to somebody first is already in the middle of the first stage.
                if (on.play() != null) { on.go(300, 74, 300); on.seconds(14); }
                on.hero.log().number("play." + step, i);
                on.hero.walk(plan.stages().get(i).start());
                on.seconds(3);
                assertEquals(i, on.play().number());
                assertTrue(on.stage.board(on.hero).lines().contains(plan.stages().get(i).goal()), on.stage.board(on.hero).lines().toString());
                assertNotNull(on.stage.crown.plays().where(on.hero.player));
                on.go(300, 74, 300);
                on.seconds(14);
                assertNull(on.play(), "Nobody is left");
                assertEquals(List.of(), on.left(), plan.stages().get(i).id());
                assertNotNull(on.stage.crown.plays().where(on.hero.player), "The way back");
                on.hero.walk(plan.stages().get(i).start());
                on.seconds(3);
                assertEquals(i, on.play().number());
                on.stage.stop();
                assertEquals(List.of(), on.left(), "After the server has stopped");
                on.clean();
            }
        });
    }
    @TestFactory Stream<DynamicTest> anAdminCanSkipStageAfterStage() {
        return each(step -> {
            var on = stage();
            var plan = on.before(on.hero, step);
            on.hero.allowed.add("customrpg.admin");
            on.seconds(2);
            for (int i = 0; i < plan.stages().size(); i++) {
                assertEquals(i, on.play().number());
                on.stage.crown.command().onCommand(on.hero.player, null, "crown", new String[]{"play", "阿拾", "next"});
                on.seconds(1);
            }
            assertTrue(through(on.hero, step));
            on.seconds(8);
            assertEquals(List.of(), on.left());
            on.clean();
        });
    }
    /** The main quest is a way everybody has to go. Whoever keeps falling meets weaker foes every time, up to three times. */
    @Test void whoHasFallenMeetsWeakerFoes() {
        var on = stage();
        var plan = on.before(on.hero, 11);
        int least = plan.levels().min(), most = plan.levels().max();
        for (int falls = 0; falls < 5; falls++) {
            on.seconds(2);
            assertEquals(falls > 0, on.hero.chat.stream().anyMatch(line -> line.contains("打累了")), "falls " + falls);
            double ease = 1 - .12 * Math.min(3, falls);
            assertFalse(on.foes().isEmpty());
            for (var foe : on.foes()) assertTrue(on.levels.get(foe) >= Math.floor(least * ease) && on.levels.get(foe) <= Math.ceil(most * ease), "falls " + falls + " level " + on.levels.get(foe));
            on.hero.chat.clear();
            var death = org.mockito.Mockito.mock(org.bukkit.event.entity.PlayerDeathEvent.class);
            org.mockito.Mockito.when(death.getEntity()).thenReturn(on.hero.player);
            org.mockito.Mockito.when(death.getPlayer()).thenReturn(on.hero.player);
            on.stage.call(death);
            on.go(300, 74, 300);
            on.seconds(14);
            on.hero.walk(plan.stages().getFirst().start());
        }
        // Whoever gets through begins the next one like everybody else.
        on.through(plan);
        assertEquals(0, on.stage.crown.plays().falls(List.of(on.hero.player)));
    }
    @TestFactory Stream<DynamicTest> everybodyWhoStandsThereGetsItDoneTogether() {
        return each(step -> {
            var on = stage();
            List<StoryStage.Hero> friends = new ArrayList<>();
            for (int i = 0; i < 7; i++) { var friend = on.stage.join("友" + i); friend.race = "orc"; on.before(friend, step); friends.add(friend); }
            var early = on.stage.join("早到的");
            early.walk(friends.getFirst().at);
            on.before(on.hero, step);
            on.through(on.stage.crown.plays().book().of(step));
            for (var friend : friends) assertTrue(through(friend, step), friend.name);
            assertEquals(1, early.log().step(), "Not their turn yet");
            on.seconds(8);
            assertEquals(List.of(), on.left());
            on.clean();
        });
    }
}
