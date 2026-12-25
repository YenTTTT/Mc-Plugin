package com.customrpg.crown.npc;

import com.customrpg.crown.StoryStage;
import com.customrpg.crown.StoryStage.*;
import com.customrpg.crown.npc.Conversation.Sign;
import com.customrpg.crown.npc.NpcService.Choice;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NpcServiceTest {
    @TempDir Path folder;
    private StoryStage stage;
    private Hero hero;

    @BeforeEach void wakeUp() {
        stage = new StoryStage(folder).start();
        hero = stage.join("阿拾");
        stage.tick(40);
    }
    private NpcService npcs() { return stage.crown.npcs(); }
    private void stand(String npc) {
        Location at = stage.crown.data().npcs().get(npc).at().in(stage.world);
        hero.walk(at.add(1.5, 0, 1.5));
        stage.tick(40);
    }
    private List<Body> bodies(String npc) { return stage.things.stream().filter(b -> !b.removed && npc.equals(npcs().who(b.entity)) && LivingEntity.class.isAssignableFrom(b.type)).toList(); }
    private List<Body> seen(Class<?> type) { return stage.things.stream().filter(b -> !b.removed && b.type == type && hero.sees(b)).toList(); }
    private boolean reads(String text) { return seen(TextDisplay.class).stream().anyMatch(b -> b.text().equals(text)); }

    @Test void everybodyStandsThereWhenSomebodyComesAndGoesWhenTheyLeave() {
        for (var npc : stage.crown.data().npcs().values()) {
            int step = npc.id().startsWith("delegate") ? 36 : npc.id().equals("lastelder") ? 39 : 1;
            hero.log().step(step);
            stand(npc.id());
            assertEquals(1, bodies(npc.id()).size(), npc.id());
            assertNotNull(npcs().body(npc.id()));
            assertTrue(seen(TextDisplay.class).stream().anyMatch(b -> b.text().startsWith(npc.name())), npc.id() + " has a name");
        }
        assertTrue(stage.things.stream().filter(b -> !b.removed).count() < 60, "Those far away are gone");
        hero.walk(new Location(stage.world, 700, 70, -700));
        stage.tick(40);
        assertEquals(0, stage.things.stream().filter(b -> !b.removed).count());
        assertEquals(List.of(), stage.warnings);
    }
    @Test void whoIsSeenDependsOnTheStoryOfEachPlayer() {
        var veteran = stage.join("老手");
        veteran.log().step(41);
        var throne = stage.crown.data().npcs().get("lastelder").at().in(stage.world);
        stand("elder");
        veteran.walk(hero.at);
        stage.tick(40);
        assertEquals(2, bodies("elder").size(), "One with a hat, one with a face");
        assertEquals(1, bodies("elder").stream().filter(hero::sees).count());
        assertEquals(1, bodies("elder").stream().filter(veteran::sees).count());
        assertNotEquals(bodies("elder").stream().filter(hero::sees).toList(), bodies("elder").stream().filter(veteran::sees).toList());
        // He leaves the village for the throne, and comes back.
        hero.log().step(39);
        stage.tick(20);
        assertEquals(0, bodies("elder").stream().filter(hero::sees).count());
        assertFalse(npcs().sees(hero.player, "elder"));
        hero.walk(throne);
        stage.tick(40);
        assertEquals(1, bodies("lastelder").stream().filter(hero::sees).count());
        hero.log().step(40);
        stand("elder");
        assertEquals(1, bodies("elder").stream().filter(hero::sees).count());
    }
    @Test void aPlayerWhoComesBackStillSeesThem() {
        stand("elder");
        assertEquals(1, bodies("elder").stream().filter(hero::sees).count());
        Location at = hero.at;
        stage.quit(hero);
        hero = stage.join("阿拾", hero.id);
        hero.walk(at);
        stage.tick(40);
        assertEquals(1, bodies("elder").stream().filter(hero::sees).count(), "The look is shown again to a new connection");
    }
    @Test void linesComeOneByOneAndAClickHurriesThem() {
        stand("guard");
        AtomicInteger after = new AtomicInteger();
        npcs().say(hero.player, "guard", List.of("第一句。", "第二句比較長一點，長到要花一點時間念，念完之前可以先看看風景，或者乾脆點一下。", "最後一句。"), after::incrementAndGet);
        assertEquals("守門人阿盾　第一句。", hero.chat.getLast());
        stage.tick(4);
        assertTrue(reads("第一句。 ▸"), seen(TextDisplay.class).stream().map(Body::text).toList().toString());
        stage.tick(40);
        assertEquals("守門人阿盾　第二句比較長一點，長到要花一點時間念，念完之前可以先看看風景，或者乾脆點一下。", hero.chat.getLast());
        hero.click("guard");
        assertTrue(reads("第二句比較長一點，長到要花一點時間念，念完之前可以先看看風景，或者乾脆點一下。 ▸"), "The first click finishes the line");
        hero.click("guard");
        assertEquals("守門人阿盾　最後一句。", hero.chat.getLast());
        assertEquals(0, after.get());
        stage.tick(60);
        assertEquals(1, after.get());
        assertFalse(npcs().talking(hero.player));
        assertFalse(reads("最後一句。"), "The bubble is gone");
    }
    @Test void walkingAwayEndsItWithoutTheRest() {
        stand("guard");
        AtomicInteger after = new AtomicInteger();
        npcs().say(hero.player, "guard", List.of("等等，我還沒", "說完。"), after::incrementAndGet);
        hero.walk(hero.at.clone().add(12, 0, 0));
        stage.tick(200);
        assertEquals(0, after.get());
        assertTrue(hero.said().contains("走開"));
        assertTrue(stage.things.stream().filter(b -> !b.removed && b.type == TextDisplay.class).noneMatch(b -> b.text().startsWith("等等")));
    }
    @Test void onlyTheOneTheyTalkToReadsTheBubble() {
        var other = stage.join("路人");
        stand("guard");
        other.walk(hero.at);
        stage.tick(40);
        npcs().say(hero.player, "guard", List.of("這句只說給你聽。"), () -> {});
        stage.tick(10);
        var bubble = stage.things.stream().filter(b -> !b.removed && b.text().startsWith("這句")).findFirst().orElseThrow();
        assertTrue(hero.sees(bubble));
        assertFalse(other.sees(bubble));
        assertFalse(other.said().contains("這句只說給你聽"));
    }
    @Test void answersCountOnceAndOnlyWhileOneIsThere() {
        stand("guard");
        List<String> chosen = new ArrayList<>();
        var choices = List.of(new Choice("好。", "", () -> chosen.add("yes")), new Choice("不要。", "", () -> chosen.add("no")));
        npcs().say(hero.player, "guard", List.of("幫個忙？"), () -> npcs().ask(hero.player, "guard", choices));
        stage.tick(80);
        assertEquals(List.of("好。", "不要。"), hero.choices);
        var reply = hero.reply;
        hero.answer("不要");
        reply.accept(0);
        assertEquals(List.of("no"), chosen, "A late click on the other line changes nothing");
        npcs().ask(hero.player, "guard", choices);
        hero.walk(hero.at.clone().add(20, 0, 0));
        hero.reply.accept(0);
        assertEquals(List.of("no"), chosen, "Nobody hears an answer from far away");
    }
    @Test void severalTopicsAreOfferedForChoice() {
        when(stage.plugin.getShops().of("elder")).thenReturn("lamps");
        when(stage.plugin.getShops().open(any(), eq("lamps"))).thenAnswer(call -> { hero.chat.add("SHOP"); return true; });
        stand("elder");
        assertTrue(reads("!"), "News weigh more than goods");
        hero.click("elder");
        assertEquals(List.of(), hero.choices, "The story does not ask whether one came to shop");
        stage.tick(700);
        assertEquals(2, hero.log().step());
        hero.click("elder");
        assertEquals("SHOP", hero.chat.getLast(), "Without news the shop opens at once");
    }
    @Test void aGiftCanWaitWhileOneBuysSomething() {
        when(stage.plugin.getShops().of("trainer")).thenReturn("blades");
        when(stage.plugin.getShops().open(any(), eq("blades"))).thenAnswer(call -> { hero.chat.add("SHOP"); return true; });
        hero.log().step(5);
        hero.log().mark("main.choose.4");
        stand("trainer");
        hero.click("trainer");
        assertEquals(List.of("我來拿你說好要給的東西。", "我想看看你賣什麼。"), hero.choices);
        hero.answer("我想看看");
        assertEquals("SHOP", hero.chat.getLast());
    }
    @Test void whoWaitsForSomethingElseLetsThePlayerChoose() {
        when(stage.plugin.getShops().of("keeper")).thenReturn("books");
        when(stage.plugin.getShops().open(any(), eq("books"))).thenReturn(true);
        hero.log().step(2);
        hero.talkTo("keeper");
        hero.click("keeper");
        assertEquals(List.of("◆ 命運殿", "我想看看你賣什麼。"), hero.choices, "She has said her part and waits for the choice of a race");
        hero.race = "elf";
        hero.talkTo("keeper");
        assertEquals(3, hero.log().step());
    }
    @Test void signsFollowTheStoryOfThePlayer() {
        stand("elder");
        assertTrue(reads("!"));
        hero.talkTo("elder");
        stand("elder");
        assertFalse(reads("!"));
        assertEquals(0, stage.things.stream().filter(b -> !b.removed && b.text().equals("!") && b.at.distance(hero.at) < 6).count(), "A sign nobody reads is taken down");
        stand("keeper");
        assertTrue(reads("!"));
        hero.talkTo("keeper");
        assertTrue(reads("…"), "She waits for the choice of a race");
        hero.race = "elf";
        stage.tick(40);
        assertTrue(reads("?"));
    }
    @Test void thereIsAlwaysSomethingSmallToSay() {
        stand("guard");
        hero.log().step(20);
        // The errand he offers comes before small talk, so it is already under way.
        var errands = stage.crown.sideQuests().errands();
        errands.set(hero.player, errands.script().quests().get("bread"), 99);
        Set<String> lines = new LinkedHashSet<>();
        for (int i = 0; i < 4; i++) { hero.click("guard"); lines.add(hero.chat.getLast()); stage.tick(200); }
        assertEquals(3, lines.size(), lines.toString());
        hero.log().step(41);
        hero.click("guard");
        assertFalse(lines.contains(hero.chat.getLast()), "After the end he has other words");
    }
    @Test void theyCannotBeHurtLedAwayOrHunted() {
        stand("queen");
        var queen = bodies("queen").getFirst();
        assertEquals(Boolean.TRUE, queen.memory.get("Invulnerable"));
        assertEquals(Boolean.FALSE, queen.memory.get("AI"));
        assertEquals(Boolean.FALSE, queen.memory.get("Persistent"));
        assertTrue(stage.call(new EntityTargetEvent(new Object() { final Zombie hunter = mock(Zombie.class); }.hunter, queen.entity, EntityTargetEvent.TargetReason.CLOSEST_ENTITY)).isCancelled());
    }
    @Test void theyTurnToWhoeverStandsThere() {
        stand("guard");
        var guard = bodies("guard").getFirst();
        hero.walk(guard.at.clone().add(3, 0, 0));
        stage.tick(60);
        assertEquals(-90, Location.normalizeYaw(guard.at.getYaw()), 4, "East of him");
        hero.walk(guard.at.clone().add(-3, 0, 0));
        stage.tick(4);
        assertNotEquals(90, Location.normalizeYaw(guard.at.getYaw()), 30, "He takes his time");
        stage.tick(60);
        assertEquals(90, Location.normalizeYaw(guard.at.getYaw()), 4);
    }
    @Test void aGuestOfAnotherFeatureStandsWhereItIsPut() {
        Location road = new Location(stage.world, 300, 80, 300);
        npcs().add("road_monk", "獨居的人", road, "你也走錯路？");
        npcs().add("road_monk_2", "另一個人", road.clone().add(6, 0, 0), "我也是。");
        hero.walk(road.clone().add(2, 0, 0));
        stage.tick(40);
        assertEquals(1, bodies("road_monk").size());
        assertEquals(1, bodies("road_monk_2").size(), "Two strangers look alike and still are two");
        hero.click("road_monk");
        assertEquals("獨居的人　你也走錯路？", hero.chat.getLast());
        npcs().dismiss("road_monk");
        assertEquals(0, bodies("road_monk").size());
        assertFalse(npcs().talking(hero.player));
    }
    @Test void whoWorksShowsIt() {
        for (String npc : List.of("smith", "keeper", "innkeep", "spymaster", "mayor", "chicken", "priest", "judge", "council")) {
            stage.shown.clear();
            stand(npc);
            assertTrue(stage.shown.contains("npc_" + npc), npc);
        }
    }
    @Test void aReloadDressesEverybodyAnew() {
        stand("guard");
        var before = bodies("guard").getFirst();
        stage.crown.reload();
        stage.tick(40);
        assertTrue(before.removed);
        assertEquals(1, bodies("guard").size());
    }
    @Test void nothingIsLeftWhenTheWorldCloses() {
        stand("elder");
        npcs().say(hero.player, "elder", List.of("再等一下。"), () -> {});
        stage.stop();
        assertEquals(0, stage.things.stream().filter(b -> !b.removed).count());
        assertEquals(0, stage.runningTasks());
    }
}
