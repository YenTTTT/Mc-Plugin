package com.customrpg.crown.road.side;

import com.customrpg.crown.StoryStage;
import com.customrpg.crown.npc.Conversation.Sign;
import com.customrpg.crown.road.side.SideQuest.*;
import org.bukkit.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Side quests as a player lives through them, undisturbed and disturbed in every way there is. */
class SideQuestsTest {
    @TempDir Path folder;
    private SideWalk walk;
    private StoryStage stage;
    private StoryStage.Hero hero;
    private Errands errands;
    @BeforeEach void setup() { enter(new SideWalk(folder)); }
    private void enter(SideWalk next) { walk = next; stage = walk.stage; hero = walk.hero; errands = walk.errands; }
    private void restart() {
        stage.stop();
        assertEquals(0, walk.left());
        enter(new SideWalk(folder, hero.id));
    }
    private boolean holds(String quest) { return errands.burdens().holds(hero.player, walk.quest(quest)); }
    /** Takes a quest right to one of its goals. */
    private SideQuest at(String id, int goal) {
        SideQuest quest = walk.quest(id);
        errands.set(hero.player, quest, goal);
        return quest;
    }

    @Test void everyQuestCanBeFinished() {
        for (SideQuest quest : errands.script().quests().values()) {
            long before = hero.xp;
            walk.accept(quest.id());
            // Waiting beside somebody may be done while they are still talking, so a goal can pass on its own.
            for (int goal = 0; goal >= 0; ) {
                assertNotNull(errands.target(hero.player, errands.now(hero.player, quest)));
                walk.play(quest);
                int next = walk.at(quest);
                assertTrue(next > goal || next < 0, quest.id() + " is stuck at goal " + (goal + 1) + " " + hero.chat.subList(Math.max(0, hero.chat.size() - 5), hero.chat.size()));
                goal = next;
            }
            assertTrue(errands.done(hero.player, quest), quest.id());
            assertEquals(quest.reward().xp(), hero.xp - before, quest.id());
            assertFalse(errands.open(hero.player, quest), "A story is told once");
            assertEquals("", stage.crown.quests().guide().followed(hero.player), "The compass goes back to the main road");
            stage.tick(40);
            assertEquals(0, walk.left(), quest.id() + " leaves something behind");
        }
        for (String relic : List.of("halfling", "human", "elf", "angel", "dwarf", "golem", "dark_elf", "undead", "beast", "orc", "dragon", "demon", "nameless"))
            assertTrue(hero.bag.contains("weapon:relic_" + relic + "*1"), relic);
        assertEquals(List.of(), stage.warnings);
        hero.quest("side");
        for (String page : hero.read()) assertTrue(page.split("\n", -1).length <= 14, page);
    }
    /** The server stops before every single goal. */
    @Test void aRestartKeepsTheGoal() {
        for (String id : List.of("hen_lost", "half_bowl", "human_applause", "elf_seed", "beast_cub", "orc_egg", "dragon_fire")) {
            SideQuest quest = at(id, 1);
            for (int goal = 0; goal >= 0; goal = walk.at(quest)) {
                restart();
                quest = walk.quest(id);
                assertEquals(goal, walk.at(quest), id);
                walk.play(quest);
                assertNotEquals(goal, walk.at(quest), id);
            }
            assertTrue(errands.done(hero.player, quest), id);
        }
    }
    @Test void aQuestIsOfferedInTimeAndOnlyOnce() {
        SideQuest bread = walk.quest("bread");
        stage.crown.quests().set(hero.player, 9);
        assertEquals(Sign.NONE, errands.sign(hero.player, "guard"));
        stage.crown.quests().set(hero.player, 10);
        hero.stats.setLevel(1);
        assertTrue(errands.open(hero.player, bread));
        assertFalse(errands.open(hero.player, walk.quest("half_bowl")), "Two others come first");
        assertEquals(Sign.NEW, errands.sign(hero.player, "guard"));
        walk.talk("guard");
        hero.answer(bread.no());
        assertNull(errands.now(hero.player, bread));
        walk.talk("guard");
        var late = hero.reply;
        hero.answer(bread.yes());
        late.accept(0);
        assertEquals(0, walk.at(bread));
        assertEquals("side.bread", stage.crown.quests().guide().followed(hero.player));
        assertTrue(hero.said().contains("5 級再去比較穩"));
        assertEquals(Sign.TALK, errands.sign(hero.player, "guard"), "He reminds of what was promised");
        assertEquals(Sign.READY, errands.sign(hero.player, "mayor"));
    }
    @Test void aLoadIsLostInManyWaysAndFetchedAgain() {
        SideQuest soup = walk.quest("half_soup");
        Runnable fetch = () -> { walk.talk("mayor"); assertTrue(holds("half_soup"), hero.said()); };
        walk.accept("half_soup");
        assertTrue(holds("half_soup"), "The mayor hands it over at once");
        assertEquals(1, walk.left());
        // Dying.
        PlayerDeathEvent death = mock(PlayerDeathEvent.class);
        when(death.getPlayer()).thenReturn(hero.player);
        stage.call(death);
        assertFalse(holds("half_soup"));
        assertEquals(0, walk.left());
        assertEquals(0, walk.at(soup), "The quest goes on");
        assertEquals(walk.npc("mayor"), errands.target(hero.player, errands.now(hero.player, soup)), "The compass leads back to the pot");
        fetch.run();
        // Waystones, but not a blink.
        Location here = hero.at.clone();
        stage.call(new PlayerTeleportEvent(hero.player, here, here.clone().add(8, 0, 0)));
        assertTrue(holds("half_soup"));
        stage.call(new PlayerTeleportEvent(hero.player, here, here.clone().add(80, 0, 0)));
        assertFalse(holds("half_soup"));
        fetch.run();
        // Running: seven seconds are too many, six are not.
        hero.memory.put("Sprinting", true);
        stage.tick(6 * 20);
        assertTrue(holds("half_soup"));
        stage.tick(20);
        assertFalse(holds("half_soup"));
        hero.memory.remove("Sprinting");
        assertTrue(hero.said().contains("湯全灑了"));
        // Leaving the game.
        fetch.run();
        stage.quit(hero);
        assertEquals(0, walk.left());
        hero = stage.join("阿拾", hero.id);
        stage.tick(40);
        assertEquals(1, stage.crown.progress().of(hero.id).number("side.half_soup"), "Still the first goal");
        assertFalse(holds("half_soup"));
    }
    @Test void timeAndWaterSpoilWhatMustNotWait() {
        SideQuest fire = at("dragon_fire", 1);
        assertFalse(holds("dragon_fire"), "It lies at the forge, far away");
        Carry carry = (Carry) fire.goals().getFirst().task();
        hero.walk(carry.from());
        stage.tick(20);
        assertTrue(holds("dragon_fire"));
        hero.walk(walk.npc("chicken"));
        stage.tick(109 * 20);
        assertTrue(holds("dragon_fire"));
        stage.tick(20);
        assertFalse(holds("dragon_fire"));
        hero.walk(carry.from());
        stage.tick(20);
        assertTrue(holds("dragon_fire"), "And again");
        hero.walk(walk.npc("chicken"));
        hero.memory.put("InWater", true);
        stage.tick(20);
        assertFalse(holds("dragon_fire"));
        assertEquals(0, walk.at(fire));
    }
    @Test void onlyOneLoadFitsOnABack() {
        at("half_soup", 1);
        hero.walk(walk.npc("mayor"));
        stage.tick(20);
        walk.talk("mayor");
        assertTrue(holds("half_soup"));
        at("inn_key", 1);
        hero.walk(walk.npc("innkeep"));
        stage.tick(20);
        walk.talk("innkeep");
        assertTrue(holds("half_soup"));
        assertFalse(holds("inn_key"));
        assertTrue(hero.said().contains("你背上已經有一鍋雞湯了"));
        assertEquals(1, walk.left());
    }
    @Test void nobodyTakesAFindAwayFromAnother() {
        var friend = walk.join("小石", UUID.randomUUID());
        SideQuest ledger = at("human_ledger", 1);
        errands.set(friend.player, ledger, 1);
        var spot = ((Find) ledger.goals().getFirst().task()).at().getFirst();
        hero.walk(spot); friend.walk(spot);
        stage.tick(20);
        var mine = hero.box(errands.in(spot));
        assertFalse(friend.sees(mine));
        hero.touch(mine);
        stage.call(new org.bukkit.event.player.PlayerInteractEntityEvent(hero.player, mine.entity, org.bukkit.inventory.EquipmentSlot.HAND));
        assertEquals(1, Integer.bitCount(errands.count(hero.player, ledger)), "Twice is once");
        assertEquals(0, errands.count(friend.player, ledger));
        assertTrue(hero.said().contains("麵粉商人"));
        friend.touch(friend.box(errands.in(spot)));
        assertEquals(1, Integer.bitCount(errands.count(friend.player, ledger)));
        // What was found stays found.
        restart();
        hero.walk(spot);
        stage.tick(20);
        assertEquals(1, Integer.bitCount(errands.count(hero.player, walk.quest("human_ledger"))));
        stage.quit(hero);
        assertEquals(0, walk.left());
    }
    @Test void aPlaceIsDefendedTogetherAndLostWhenEverybodyLeaves() {
        SideQuest watch = at("human_watch", 1);
        var friend = walk.join("小石", UUID.randomUUID());
        errands.set(friend.player, watch, 1);
        Guard guard = (Guard) watch.goals().getFirst().task();
        hero.walk(guard.at()); friend.walk(guard.at());
        stage.tick(6 * 20);
        assertEquals(2, walk.foes().size(), "The first wave");
        // Somebody falls, the other holds out.
        hero.memory.put("dead", true);
        stage.tick(12 * 20);
        assertEquals(2, walk.foes().size());
        friend.walk(new Location(stage.world, 0, 74, 300));
        stage.tick(9 * 20);
        assertEquals(0, walk.foes().size(), "Nobody is left, so nothing is");
        hero.memory.remove("dead");
        stage.tick(10 * 20);
        assertEquals(0, walk.foes().size(), "It takes a breath");
        friend.walk(guard.at());
        for (int i = 0; i < 60 && walk.at(watch) == 0; i++) { stage.tick(20); walk.foes().forEach(foe -> foe.removed = true); }
        assertEquals(1, walk.at(watch));
        assertEquals(2, stage.crown.progress().of(friend.id).number("side.human_watch"), "Both have done it");
        at("human_watch", 1);
        stage.tick(6 * 20);
        assertFalse(walk.foes().isEmpty());
        restart();
        assertEquals(0, walk.foes().size());
    }
    @Test void aPlaceWithoutRoomDoesNotTrapAnybody() {
        walk.crowded = true;
        SideQuest egg = at("orc_egg", 2);
        hero.walk(((Guard) egg.goals().get(1).task()).at());
        stage.tick(60 * 20);
        assertEquals(2, walk.at(egg));
    }
    @Test void thingsAreHandedOverAsAWhole() {
        SideQuest pick = at("dwarf_pick", 1);
        hero.player.getInventory().addItem(SideWalk.item("material:rotwood", 5));
        hero.player.getInventory().addItem(SideWalk.item("material:bell_shard", 2));
        hero.player.getInventory().addItem(SideWalk.item("material:bog_moss", 9));
        walk.talk("miner");
        assertEquals(0, walk.at(pick));
        assertEquals(5, errands.satchel().count(hero.player, "material:rotwood"), "Half of it is not taken");
        assertTrue(hero.said().contains("2／3"), hero.said());
        hero.player.getInventory().addItem(SideWalk.item("material:bell_shard", 2));
        walk.talk("miner");
        assertEquals(1, walk.at(pick));
        assertEquals(3, errands.satchel().count(hero.player, "material:rotwood"));
        assertEquals(1, errands.satchel().count(hero.player, "material:bell_shard"));
        assertEquals(9, errands.satchel().count(hero.player, "material:bog_moss"));
    }
    @Test void aNamedThingIsNeverTaken() {
        at("dwarf_pick", 1);
        var dear = SideWalk.item("vanilla:bread", 5);
        dear.getItemMeta();
        hero.player.getInventory().addItem(dear);
        assertEquals(0, errands.satchel().count(hero.player, "vanilla:bread"));
    }
    @Test void aWrongAnswerCostsNothing() {
        SideQuest lies = at("delf_lies", 4);
        walk.talk("spymaster");
        hero.answer("石長老三七");
        stage.tick(300);
        assertEquals(3, walk.at(lies));
        walk.play(lies);
        assertTrue(errands.done(hero.player, lies));
    }
    @Test void whoWalksAwayHearsItAgain() {
        SideQuest letter = at("elf_letter", 2);
        walk.talk("angelguard");
        hero.walk(walk.npc("elfelder").add(1, 0, 1));
        stage.tick(40);
        hero.click("elfelder");
        stage.tick(10);
        hero.walk(walk.npc("chicken"));
        stage.tick(200);
        assertEquals(1, walk.at(letter));
        walk.talk("elfelder");
        assertTrue(errands.done(hero.player, letter));
    }
    @Test void gesturesCountOnlyAtTheirPlace() {
        SideQuest key = at("inn_key", 2);
        hero.walk(((Emote) key.goals().get(1).task()).at());
        stage.tick(6 * 20);
        hero.at.add(2, 0, 0);
        stage.tick(20);
        assertEquals(0, errands.count(hero.player, key), "Waiting means standing still");
        hero.walk(walk.npc("chicken"));
        stage.tick(400);
        assertEquals(1, walk.at(key));
        SideQuest voice = at("orc_voice", 2);
        walk.jump(hero);
        assertEquals(0, errands.count(hero.player, voice));
        SideQuest bowl = at("half_bowl", 2);
        verify(walk.drop(SideWalk.item("vanilla:bread", 1)), never()).remove();
        hero.walk(((Emote) bowl.goals().get(1).task()).at());
        verify(walk.drop(SideWalk.item("vanilla:egg", 1)), never()).remove();
        verify(walk.drop(SideWalk.item("vanilla:bread", 16))).remove();
        assertEquals(2, walk.at(bowl));
        assertEquals(15, errands.satchel().count(hero.player, "vanilla:bread"), "The rest comes back");
    }
    @Test void partiesShareKillsAndOnlyTheRightOnesCount() {
        SideQuest song = at("elf_song", 1);
        var friend = walk.join("小石", UUID.randomUUID());
        errands.set(friend.player, song, 1);
        hero.slays("mist_spider", "spider", List.of(hero.player, friend.player));
        hero.slays("meadow_slime", "slime", List.of(hero.player, friend.player));
        assertEquals(1, errands.count(hero.player, song));
        assertEquals(1, errands.count(friend.player, song));
        SideQuest beat = at("dwarf_beat", 1);
        hero.slays("faceless_miner", "mine", List.of(hero.player));
        assertEquals(0, errands.count(hero.player, beat));
        hero.slays("bell_ghost", "mine", List.of(hero.player));
        assertEquals(1, errands.count(hero.player, beat));
    }
    /** Three rulers leave for the ruined city in the middle of the story. */
    @Test void whoMovesAwayIsStillTheSame() {
        SideQuest applause = at("human_applause", 3);
        stage.crown.quests().set(hero.player, 36);
        assertEquals(walk.npc("delegate_dawn"), errands.target(hero.player, errands.now(hero.player, applause)));
        walk.talk("delegate_dawn");
        hero.answer("他刻了一句話");
        stage.tick(400);
        assertTrue(errands.done(hero.player, applause));
    }
    @Test void theBookAndThePanelTell() {
        hero.quest();
        assertTrue(String.join("\n", hero.read()).contains("支線　0／40"));
        walk.accept("inn_tab");
        stage.tick(20);
        assertTrue(stage.board(hero).lines().stream().anyMatch(line -> line.contains("◇ 三筆酒帳")), stage.board(hero).lines().toString());
        hero.quest("track", "main");
        stage.tick(20);
        assertTrue(stage.board(hero).lines().stream().noneMatch(line -> line.contains("三筆酒帳")));
        hero.quest("side");
        String book = String.join("\n", hero.read());
        assertTrue(book.contains("◇ 三筆酒帳") && book.contains("追蹤這件事") && book.contains("有人想找你") && book.contains("雞農阿咕"), book);
        hero.quest("side", "follow", "inn_tab");
        assertEquals("side.inn_tab", stage.crown.quests().guide().followed(hero.player));
        hero.quest("side", "follow", "nonsense");
        assertTrue(hero.said().contains("你手上沒有這件事"));
        at("elf_song", 1);
        hero.slays("mist_spider", "spider", List.of(hero.player));
        stage.tick(20);
        assertTrue(stage.board(hero).lines().stream().anyMatch(line -> line.contains("1／8")), stage.board(hero).lines().toString());
    }
    @Test void aReloadKeepsWhatWasReached() {
        at("half_soup", 1);
        hero.walk(walk.npc("mayor"));
        walk.talk("mayor");
        assertTrue(holds("half_soup"));
        stage.crown.reload();
        assertEquals(0, walk.left());
        assertEquals(0, walk.at(walk.quest("half_soup")));
        walk.talk("mayor");
        assertTrue(holds("half_soup"));
    }

    // ---- boards

    private void read(String town) {
        var board = errands.script().boards().boards().get(town);
        hero.walk(errands.in(board.at()));
        stage.tick(20);
        hero.choices = List.of();
        hero.touch(stage.things.stream().filter(thing -> !thing.removed && Float.valueOf(1.5f).equals(thing.memory.get("InteractionWidth")))
                .min(Comparator.comparingDouble(thing -> thing.at.distance(hero.at))).orElseThrow());
    }
    @Test void everyBoardPaysOnceADay() {
        for (var board : errands.script().boards().boards().values()) {
            read(board.id());
            assertEquals(Boards.CHOICES + 1, hero.choices.size(), board.id());
            var late = hero.reply;
            hero.answer(hero.choices.getFirst());
            stage.tick(3);
            var notice = errands.script().boards().choices(board, Boards.today()).getFirst();
            assertEquals(0, walk.at(notice), board.id());
            late.accept(1);
            long before = hero.xp;
            for (int i = 0; i < notice.goals().size(); i++) walk.play(notice);
            assertEquals(-1, walk.at(notice), board.id() + ": " + notice.title() + hero.chat.subList(hero.chat.size() - 4, hero.chat.size()));
            assertEquals(notice.reward().xp(), hero.xp - before, board.id());
            read(board.id());
            assertEquals(List.of(), hero.choices, "One a day");
            stage.tick(40);
            assertEquals(0, walk.left(), board.id());
        }
    }
    @Test void aNoticeSurvivesTheNightUntilANewOneIsTaken() {
        var board = errands.script().boards().boards().get("half");
        read("half");
        hero.answer(hero.choices.get(1));
        var log = hero.log();
        assertEquals(1, errands.active(hero.player).size());
        log.number("side.board.half.day", Boards.today() - 1);
        restart();
        var old = errands.active(hero.player).getFirst().quest();
        assertEquals(errands.script().boards().choices(board, Boards.today() - 1).get(1).title(), old.title());
        read("half");
        assertTrue(hero.said().contains("還沒做完"));
        hero.answer(hero.choices.get(2));
        assertEquals(1, errands.active(hero.player).size());
        assertEquals(errands.script().boards().choices(board, Boards.today()).get(2).title(), errands.active(hero.player).getFirst().quest().title());
    }
    @Test void aBoardWaitsUntilOneIsKnown() {
        stage.crown.quests().set(hero.player, 5);
        read("half");
        assertEquals(List.of(), hero.choices);
        assertTrue(hero.said().contains("還不認得你"));
    }
}
