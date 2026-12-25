package com.customrpg.crown.quest;

import com.customrpg.crown.CrownData.*;
import com.customrpg.crown.StoryStage;
import com.customrpg.crown.npc.Conversation.Sign;
import com.customrpg.crown.quest.play.PlayStage;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** The whole story with the real data: everything a player does, from the star spring and back to it. */
class MainQuestTest {
    @TempDir Path folder;
    private StoryStage stage;
    private StoryStage.Hero hero;
    private PlayStage scenes;
    @BeforeEach void setup() { open(UUID.randomUUID()); }
    private void open(UUID id) {
        scenes = new PlayStage(new StoryStage(folder));
        stage = scenes.stage.start();
        hero = scenes.hero = stage.join("阿拾", id);
        stage.tick(200);
    }
    /** As if the owner had taken the scenes away: steps are done by counting. */
    private void plain() throws java.io.IOException {
        stage.stop();
        java.nio.file.Files.createDirectories(folder.resolve("crown"));
        java.nio.file.Files.writeString(folder.resolve("crown/plays.yml"), "steps: {}\n");
        open(hero.id);
    }
    private Step step() { return stage.crown.quests().step(hero.player); }
    /** Does what the present step asks for, the way a player would. */
    private void play() {
        Step step = step();
        switch (step.goal()) {
            case TALK -> {
                talk(step.npc());
                if (step.equals(step())) scene();
                if (step.number() == 2 && hero.race == null) { assertEquals(2, hero.log().step(), "小蘭 waits for a race"); hero.race = "elf"; talk(step.npc()); }
            }
            case REACH -> {
                hero.walk(step.target());
                stage.tick(40);
                if (step.number() == 3) { assertEquals(3, hero.log().step(), "The garden waits for a talent"); learn(); stage.tick(40); }
            }
            case KILL -> { if (!scene()) hero.slays(step.area(), step.count() - hero.log().count()); }
            case BOSS -> hero.slays("boss_" + step.boss(), step.area(), List.of(hero.player));
        }
        stage.tick(600);
        if (hero.menu != null) for (int slot = 9; slot < 18; slot++) if (hero.menu.getItem(slot) != null) { hero.take(slot); break; }
        stage.tick(5);
    }
    private void talk(String npc) { hero.talkTo(npc); }
    /** Plays the scene that waits for the hero, if there is one, and tells whoever asked for it. */
    private boolean scene() {
        var plan = stage.crown.plays().due(hero.player);
        if (plan == null) return false;
        Step step = step();
        hero.walk(plan.stages().get((int) hero.log().number("play." + step.number())).start());
        scenes.through(plan);
        scenes.tick(400);
        if (step.equals(step())) talk(step.npc());
        return true;
    }
    private void learn() {
        assertEquals(1, hero.stats.getTalentPoints(), "The first talent point is a gift of the garden");
        hero.stats.setTalentPoints(0);
        stage.talents(hero).setTotalPointsSpent(1);
    }

    @Test void theStoryCanBePlayedFromTheFirstStepToTheLast() {
        Set<String> chapters = new LinkedHashSet<>();
        for (int number = 1; number <= 40; number++) {
            assertEquals(number, step().number());
            chapters.add(step().chapter());
            long before = hero.xp;
            play();
            assertEquals(number + 1, hero.log().step(), "step " + number);
            assertEquals(stage.crown.quests().script().step(number).reward().xp(), hero.xp - before, "experience of step " + number);
        }
        assertTrue(stage.crown.quests().finished(hero.player));
        assertEquals(7, chapters.size());
        assertEquals(0, stage.crown.quests().owing(hero.player));
        assertEquals(7, hero.stats.getTalentPoints(), "One at the end of every chapter");
        // Nothing more to win by doing it all again.
        long before = hero.xp;
        hero.slays("boss_mill", "mill", List.of(hero.player));
        talk("elder");
        assertEquals(41, hero.log().step());
        assertEquals(before, hero.xp);
    }
    @Test void aRestartInTheMiddleOfAnyStepKeepsWhatWasDone() {
        long expected = 0;
        for (int number = 1; number <= 40; number++) {
            Step step = step();
            boolean played = stage.crown.plays().covers(step);
            if (step.goal() == Goal.KILL && !played) hero.slays(step.area(), step.count() / 2);
            if (played) half(step);
            if (step.number() == 2) talk(step.npc());
            var before = hero;
            stage.crown.shutdown();
            int spent = stage.talents(hero).getTotalPointsSpent();
            open(before.id);
            hero.xp = before.xp; hero.race = before.race; hero.stats.setTalentPoints(before.stats.getTalentPoints());
            stage.talents(hero).setTotalPointsSpent(spent);
            assertEquals(number, hero.log().step());
            if (step.goal() == Goal.KILL && !played) assertEquals(step.count() / 2, hero.log().count());
            if (played) assertEquals(1, hero.log().number("play." + number), "The second stage of step " + number);
            play();
            assertEquals(number + 1, hero.log().step());
            expected += stage.crown.quests().script().step(number).reward().xp();
            assertEquals(expected, hero.xp);
        }
    }
    /** Begins the scene of this step and gets through its first stage. */
    private void half(Step step) {
        if (step.goal() == Goal.TALK) talk(step.npc());
        hero.walk(stage.crown.plays().book().of(step.number()).start());
        scenes.seconds(2);
        hero.allowed.add("customrpg.admin");
        stage.crown.command().onCommand(hero.player, null, "crown", new String[]{"play", hero.name, "next"});
        scenes.seconds(1);
    }
    @Test void withoutAScenePlayersCountAndPartiesShare() throws java.io.IOException {
        plain();
        hero.log().step(7);
        var friend = stage.join("小石"); friend.log().step(7);
        var early = stage.join("小慢"); early.log().step(5);
        hero.slays("straw_dummy", "training", List.of(hero.player));
        assertEquals(0, hero.log().count());
        hero.slays("mill_rat", "mill", List.of(hero.player, friend.player, early.player));
        assertEquals(1, hero.log().count());
        assertEquals(1, friend.log().count());
        assertEquals(0, early.log().count());
        hero.slays("mill_rat", "mill", List.of(hero.player));
        assertEquals(1, friend.log().count());
        stage.tick(20);
        assertTrue(stage.board(hero).lines().contains("■■□□□□□□ 2/8"), stage.board(hero).lines().toString());
    }
    @Test void aGiftIsChosenOnceAndWaitsWhenTheWindowIsClosed() {
        hero.log().step(4);
        talk("trainer");
        assertNotNull(hero.menu, "The weapons are laid out");
        assertEquals(5, hero.log().step());
        hero.player.closeInventory();
        assertEquals(4, stage.crown.quests().owing(hero.player));
        assertEquals(Sign.READY, stage.crown.quests().sign(hero.player, "trainer"));
        assertTrue(stage.crown.quests().talk(hero.player, "trainer"), "老鐵 still keeps it");
        assertTrue(hero.pick(13).isCancelled());
        assertTrue(hero.bag.stream().noneMatch(item -> item.startsWith("weapon:")), "The middle of the row is empty");
        var menu = hero.menu;
        hero.pick(11); hero.pick(10);
        assertTrue(hero.bag.stream().noneMatch(item -> item.startsWith("weapon:")), "Two clicks on two things take neither");
        assertNull(menu.getItem(20)); assertNotNull(menu.getItem(19), "The mark stands below the last one");
        hero.pick(10);
        assertTrue(hero.bag.contains("weapon:star_axe*1"), hero.bag.toString());
        assertEquals(hero.bag, hero.saved, "A crash may not take the gift while the story says it was taken");
        hero.menu = menu;
        hero.take(11);
        assertEquals(1, hero.bag.stream().filter(item -> item.startsWith("weapon:")).count(), "A second click finds nothing");
        assertEquals(0, stage.crown.quests().owing(hero.player));
        assertFalse(stage.crown.quests().talk(hero.player, "trainer"));
    }
    @Test void whoPicksTheBowHasSomethingToShoot() {
        hero.log().step(4);
        talk("trainer");
        hero.take(PickMenu.slot(6, 8));
        assertTrue(hero.bag.contains("weapon:star_bow*1"), hero.bag.toString());
        assertTrue(hero.bag.contains("vanilla:arrow*64"), hero.bag.toString());
    }
    @Test void theKeysAreExplainedOnceAndAfterTheGiftIsTaken() {
        hero.log().step(4);
        talk("trainer");
        assertFalse(hero.said().contains("1～5 是招式"), "A window is open");
        hero.take(10);
        assertTrue(hero.said().contains("1～5 是招式"), hero.said());
        assertEquals(hero.said().indexOf("1～5 是招式"), hero.said().lastIndexOf("1～5 是招式"));
    }
    /** A broken weapon file for one evening used to cost everybody the gift of that evening. */
    @Test void aGiftWaitsWhileItsItemsAreMissing() {
        stage.missing.add("weapon:");
        hero.log().step(4);
        talk("trainer");
        assertNull(hero.menu);
        assertEquals(5, hero.log().step());
        assertEquals(0, stage.crown.quests().owing(hero.player), "Nothing to fetch, so nobody is sent to fetch it");
        stage.missing.clear();
        assertEquals(4, stage.crown.quests().owing(hero.player));
        stage.crown.quests().choose(hero.player);
        assertNotNull(hero.menu);
    }
    @Test void signsTellWhoHasNews() {
        var quests = stage.crown.quests();
        assertEquals(Sign.NEW, quests.sign(hero.player, "elder"));
        assertEquals(Sign.NONE, quests.sign(hero.player, "keeper"));
        hero.log().step(2);
        talk("keeper");
        assertEquals(Sign.TALK, quests.sign(hero.player, "keeper"));
        assertEquals("站到一座基座前，選出你的種族", quests.objective(hero.player));
        hero.race = "orc";
        assertEquals(Sign.READY, quests.sign(hero.player, "keeper"));
        assertEquals("到命運殿找記錄員小蘭", quests.objective(hero.player));
        hero.log().step(6);
        assertEquals(Sign.READY, quests.sign(hero.player, "elder"));
    }
    @Test void anAdminCanPutAPlayerAnywhere() {
        stage.crown.quests().set(hero.player, 24);
        assertEquals(Goal.BOSS, step().goal());
        assertEquals(0, hero.xp);
        stage.crown.quests().set(hero.player, 99);
        assertTrue(stage.crown.quests().finished(hero.player));
    }
    @Test void aMemberNearbyHearsThatSomebodyHasNews() {
        var friend = stage.join("小石");
        stage.plugin.getParties().join(hero.player, friend.player);
        talk("elder");
        assertTrue(friend.said().contains("阿拾 和燈伯談完了"), friend.said());
        assertEquals(1, friend.log().step(), "Everybody talks for themselves");
    }
}
