package com.customrpg.crown.road.side;

import com.customrpg.crown.*;
import com.customrpg.crown.road.side.SideQuest.*;
import com.customrpg.rewards.Reward;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Everything crown/sidequests.yml names exists: people, places, areas, monsters and items. */
class SideScriptTest {
    private static final CrownMap MAP = CrownFiles.map();
    private static SideScript script(YamlConfiguration yaml) { return new SideScript(yaml, new Places(MAP, CrownFiles.yaml("story.yml"))); }
    private static final SideScript SCRIPT = script(CrownFiles.yaml("sidequests.yml"));

    private static YamlConfiguration mobs(String area) {
        try { var yaml = new YamlConfiguration(); yaml.loadFromString(Files.readString(Path.of("src/main/resources/config/mobs/" + area + ".yml"))); return yaml; }
        catch (Exception error) { throw new AssertionError(area, error); }
    }
    private static boolean lives(String mob) { return MAP.data().areas().keySet().stream().anyMatch(area -> mobs(area).contains("kinds." + mob)); }
    private static void item(String where, Reward.Entry entry) { assertTrue(WorldNames.item(entry.ref()), where + ": " + entry.ref()); }
    private static void check(String where, Task task) {
        switch (task) {
            case Kill t -> t.mobs().forEach(mob -> assertTrue(mobs(t.area()).contains("kinds." + mob), where + mob));
            case Elite t -> assertEquals("elite", mobs(t.area()).getString("kinds." + t.mob() + ".tier"), where + t.mob());
            case Bring t -> t.items().forEach(entry -> { item(where, entry); assertTrue(Names.knows(entry.ref()), "Names has no Chinese word for " + entry.ref()); });
            case Guard t -> {
                t.waves().forEach(wave -> wave.forEach(mob -> assertTrue(lives(mob.ref().substring(4)), where + mob.ref())));
                assertFalse(MAP.zone(t.at().x() + .5, t.at().y(), t.at().z() + .5).safe(), where + "no monster may enter there");
            }
            case Emote t -> { if (!t.item().isEmpty()) assertTrue(Names.knows(t.item()) && WorldNames.item(t.item()), where + t.item()); }
            default -> {}
        }
    }

    @Test void theFileIsWhole() {
        assertEquals(List.of(), SCRIPT.problems());
        assertTrue(SCRIPT.quests().size() >= 30, SCRIPT.quests().size() + " quests");
        assertEquals(15, SCRIPT.boards().boards().size());
    }
    @Test void everyNameIsKnown() {
        for (SideQuest quest : SCRIPT.quests().values()) {
            quest.reward().items().forEach(entry -> item(quest.id(), entry));
            quest.goals().forEach(goal -> { check(quest.id() + ": ", goal.task()); assertFalse(goal.where().isBlank(), quest.id()); });
            for (String before : quest.after()) {
                assertTrue(SCRIPT.quests().get(before).step() <= quest.step(), quest.id() + " waits for something later");
                assertTrue(List.copyOf(SCRIPT.quests().keySet()).indexOf(before) < List.copyOf(SCRIPT.quests().keySet()).indexOf(quest.id()), quest.id());
            }
        }
    }
    @Test void everyPeopleGivesItsRelicOnce() {
        Set<String> relics = new TreeSet<>();
        for (SideQuest quest : SCRIPT.quests().values()) for (var entry : quest.reward().items())
            if (entry.ref().startsWith("weapon:relic_")) assertTrue(relics.add(entry.ref().substring(13)), entry.ref() + " twice");
        assertEquals(new TreeSet<>(List.of("halfling", "human", "elf", "angel", "dwarf", "golem", "dark_elf", "undead", "beast", "orc", "dragon", "demon", "nameless")), relics);
    }
    @Test void nobodyTalksTooLong() {
        for (SideQuest quest : SCRIPT.quests().values()) {
            assertTrue(quest.offer().size() <= 4, quest.id());
            for (Goal goal : quest.goals()) {
                assertTrue(goal.say().size() <= 4, quest.id());
                assertTrue(!(goal.task() instanceof Find find) || find.tell().size() >= find.need(), quest.id() + " has nothing to tell about a find");
                assertTrue(goal.text().length() <= 42, quest.id() + ": " + goal.text());
            }
        }
    }
    /** Plain fighting is never the whole story, and all ten kinds of goals are in use. */
    @Test void goalsVary() {
        Set<Class<?>> kinds = new HashSet<>();
        for (SideQuest quest : SCRIPT.quests().values()) {
            quest.goals().forEach(goal -> kinds.add(goal.task().getClass()));
            assertTrue(quest.goals().stream().anyMatch(goal -> !(goal.task() instanceof Kill || goal.task() instanceof Elite || goal.task() instanceof Guard)), quest.id());
        }
        assertEquals(Set.of(Task.class.getPermittedSubclasses()), kinds);
    }
    /** The quests stay a side dish: about a quarter of a level each. */
    @Test void experienceFitsTheLevel() {
        for (SideQuest quest : SCRIPT.quests().values()) assertEquals(25 * quest.level(), quest.reward().xp(), quest.id());
    }
    /** The word thirteen belongs to the main quest until its fourteenth step is done. */
    @Test void nothingIsGivenAway() {
        for (SideQuest quest : SCRIPT.quests().values()) {
            var said = new StringBuilder(quest.title()).append(quest.topic()).append(quest.offer());
            quest.goals().forEach(goal -> said.append(goal.text()).append(goal.say()).append(goal.task()));
            if (quest.step() <= 14) assertFalse(said.toString().contains("十三"), quest.id());
            if (quest.step() <= 40) for (String secret : List.of("第十三族", "掌燈人", "燈伯是", "燈伯的哥哥", "無名王")) assertFalse(said.toString().contains(secret), quest.id() + " tells " + secret);
        }
    }
    @Test void boardsShowThreeDifferentNoticesEveryDay() {
        for (var board : SCRIPT.boards().boards().values()) {
            Set<String> seen = new HashSet<>();
            for (int day = 20_000; day < 20_060; day++) {
                var three = SCRIPT.boards().choices(board, day);
                assertEquals(Boards.CHOICES, three.stream().map(SideQuest::title).distinct().count());
                assertEquals(three, SCRIPT.boards().choices(board, day), "The same for everybody, all day");
                for (SideQuest notice : three) {
                    seen.add(notice.title());
                    notice.goals().forEach(goal -> check(board.id() + ": ", goal.task()));
                    notice.reward().items().forEach(entry -> item(board.id(), entry));
                    assertEquals(10 * notice.level(), notice.reward().xp());
                }
            }
            assertTrue(seen.size() > 3, board.id() + " never changes");
        }
    }
    @Test void aBrokenQuestIsNamedAndTheOthersStay() throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString("""
                quests:
                  good: {title: 好, from: guard, level: 3, offer: [喂], goals: [{talk: guard, text: 說話}]}
                  waits: {title: 壞, from: guard, level: 3, after: [lost], offer: [喂], goals: [{talk: guard, text: 說話}]}
                  nobody: {title: 壞, from: ghost, level: 3, offer: [喂], goals: [{talk: guard, text: 說話}]}
                  spot: {title: 壞, from: guard, level: 3, offer: [喂], goals: [{visit: "spot:99", text: 走}]}
                  luck: {title: 壞, from: guard, level: 3, offer: [喂], goals: [{bring: guard, items: ["vanilla:egg@0.5"], text: 蛋}]}
                  wrong: {title: 壞, from: guard, level: 3, offer: [喂], goals: [{answer: guard, text: 答, choices: [{text: 一}, {text: 二}]}]}
                  lost: {title: 壞, from: guard, level: 3, after: [spot], offer: [喂], goals: [{talk: guard, text: 說話}]}
                boards: {}
                notices: {}
                """);
        var read = script(yaml);
        assertEquals(Set.of("good"), read.quests().keySet());
        for (String part : List.of("quests.nobody：地圖上沒有 npc:ghost", "quests.spot：goals 第 1 個，地圖上沒有 spot:99", "「vanilla:egg@0.5」要寫固定的數量", "其中一個要寫 right: true", "quests.lost：after 寫了 spot", "quests.waits：after 寫了 lost"))
            assertTrue(read.problems().stream().anyMatch(problem -> problem.contains(part)), part + " in " + read.problems());
    }
}
