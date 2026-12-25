package com.customrpg.crown.road;

import com.customrpg.crown.CrownTags;
import com.customrpg.crown.StoryStage;
import com.customrpg.crown.StoryStage.Body;
import com.customrpg.crown.StoryStage.Hero;
import com.customrpg.managers.MobManager;
import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.testing.TestItems;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Every encounter at every kind of place: it can be won, and it leaves nothing behind however it ends. */
class RoadsideTest {
    private record Case(String place, int way) {}
    @TempDir Path folder;
    private StoryStage stage;
    private RoadsideEvents road;
    private Hero hero;
    private final List<LivingEntity> foes = new ArrayList<>();

    @BeforeEach void wakeUp() {
        stage = new StoryStage(folder);
        var mobs = mock(MobManager.class, withSettings().stubOnly());
        when(mobs.spawnReservedMob(anyString(), any(), anyInt(), any())).thenAnswer(call -> {
            LivingEntity foe = (LivingEntity) stage.world.spawn(call.<Location>getArgument(1), Zombie.class, made -> call.<Consumer<LivingEntity>>getArgument(3).accept(made));
            foes.add(foe);
            return foe;
        });
        when(stage.plugin.getMobManager()).thenReturn(mobs);
        stage.start();
        road = stage.crown.roadside();
        hero = stage.join("阿拾");
        hero.log().step(20);
    }
    @AfterEach void nothingIsMissing() { assertEquals(List.of(), road.book().problems()); }

    private static final Map<Place.Kind, String> ONE = new EnumMap<>(Map.of(Place.Kind.CAMP, "1", Place.Kind.SHRINE, "2", Place.Kind.CART, "3", Place.Kind.TOWER, "4", Place.Kind.HUT, "5",
            Place.Kind.STONES, "6", Place.Kind.LOOKOUT, "7", Place.Kind.GRAVES, "8", Place.Kind.WELL, "9", Place.Kind.STATUE, "10"));
    static { ONE.put(Place.Kind.HEN, "hen"); }
    private static List<Case> cases() {
        List<Case> all = new ArrayList<>();
        for (var kind : Place.Kind.values()) for (int i = 0; i < Encounters.of(kind).size(); i++) all.add(new Case(ONE.get(kind), i));
        return all;
    }
    private Location front(Place place) {
        return switch (place.kind()) {
            case TOWER -> place.at(0, 5, 1); case LOOKOUT -> place.at(0, 7, 0);
            case CAMP, HUT, GRAVES -> place.person().clone().add(place.forward()); case HEN -> place.at(0, 0, 4); default -> place.at(0, 0, 4);
        };
    }
    private Encounter begin(Case wanted) {
        Place place = road.book().place(wanted.place);
        hero.walk(front(place));
        stage.tick(44);
        return road.begin(hero.player, place, place.kind() == Place.Kind.CAMP || place.person() != null ? "person" : "0", Encounters.of(place.kind()).get(wanted.way));
    }
    private void touch(Encounter encounter, String box) { encounter.touch(hero.player, box); }
    private void sneak() { stage.call(new PlayerToggleSneakEvent(hero.player, true)); stage.call(new PlayerToggleSneakEvent(hero.player, false)); }
    private void look(double yaw) { hero.at.setYaw((float) yaw); hero.at.setPitch(0); }
    private List<Body> mine() { return stage.things.stream().filter(thing -> !thing.removed && (CrownTags.owner(thing.entity).equals("road")) && Boolean.FALSE.equals(thing.memory.get("VisibleByDefault"))).toList(); }

    /** One step of somebody who knows how it goes. */
    private void play(Encounter encounter) {
        switch (encounter) {
            case Camp.Pot pot -> { if (!hero.choices.isEmpty()) hero.answer(hero.choices.getFirst()); }
            case Shrine.Offer offer -> touch(offer, "altar");
            case Shrine.Bow bow -> { if (encounter.age % 20 == 0) sneak(); }
            case Cart.Lift lift -> touch(lift, "cart");
            case Cart.Ambush ambush -> { for (LivingEntity foe : foes) stage.call(new MobSlainEvent(foe, "x", "NORMAL", 1, hero.player, List.of(hero.player), List.of(hero.player))); foes.clear(); }
            case Tower.Signal signal -> { if (signal.listening && signal.knocks < signal.wanted) touch(signal, "brazier"); }
            case Tower.Keep keep -> { if (keep.heat < .5) touch(keep, "brazier"); }
            case Hut.Riddle riddle -> { for (var each : road.book().riddles) if (hero.choices.contains(each.right())) hero.answer(each.right()); }
            case Hut.Pots pots -> touch(pots, "pot" + pots.under);
            case Stones.Song song -> { if (song.listening) touch(song, "" + song.tune.get(song.next)); }
            case Stones.Wrong wrong -> touch(wrong, "" + wrong.odd);
            case Lookout.Stars stars -> { for (int i = 0; i < stars.sights.size(); i++) if (!stars.named[i]) { look(stars.sights.get(i).yaw()); break; } }
            case Lookout.Kite kite -> look(kite.wind());
            case Graves.Name name -> {
                if (!hero.choices.isEmpty()) { hero.answer("你是" + name.who.name()); return; }
                if (stage.crown.npcs().talking(hero.player)) return;
                name.names.forEach((stone, who) -> { if (who.equals(name.who.name())) touch(name, "" + stone); });
                touch(name, "person");
            }
            case Graves.Candles candles -> { for (int i = 0; i < candles.count; i++) if (!candles.over()) touch(candles, "" + i); }
            case Well.Wish wish -> touch(wish, "rim");
            case Well.Pull pull -> { if (pull.beat() > .5) touch(pull, "rim"); }
            case Statue.Moss moss -> { for (int i = 0; i < 3; i++) if (moss.left[i] > 0) touch(moss, "" + i); }
            case Statue.Still still -> {
                if (!still.armed) hero.walk(still.place.at(0, 0, 11));
                else if (!still.open) { if (still.away() > 1.5) hero.walk(hero.at.clone().subtract(still.place.forward().clone().multiply(.5))); else touch(still, "1"); }
            }
            case Hen hen -> {
                Location at = hen.place.person();
                if (hen.trial == Hen.Trial.STARE) look(Math.toDegrees(Math.atan2(hero.at.getX() - at.getX(), at.getZ() - hero.at.getZ())));
                if (hen.trial == Hen.Trial.EGGS && !hen.eggs.isEmpty()) { var egg = hen.eggs.getFirst().ground(); hero.walk(hen.place.at(egg.x(), 0, egg.z())); }
                if (hen.counting && hen.sneaks < Hen.CLUCKS[hen.round]) sneak();
            }
            default -> {}
        }
    }

    @TestFactory List<DynamicTest> everyEncounterCanBeWon() {
        return cases().stream().map(each -> DynamicTest.dynamicTest(each.toString(), () -> {
            folder = java.nio.file.Files.createTempDirectory(folder, "won");
            wakeUp();
            Arrays.fill(hero.slots, 10, 12, null);
            hero.slots[10] = TestItems.of(Material.EMERALD, 5);
            Encounter encounter = begin(each);
            long before = hero.xp;
            for (int i = 0; i < 1500 && !encounter.over(); i++) { play(encounter); stage.tick(2); }
            assertTrue(encounter.over(), () -> each + " does not end; " + hero.said());
            assertNull(road.running(hero.player));
            assertTrue(hero.xp > before, () -> each + " gave nothing; " + hero.said());
            assertFalse(road.ready(hero.player, encounter.place), "the place rests now");
            assertEquals(List.of(), mine());
            assertFalse(hero.said().contains("……\n　……"));
            nothingIsMissing();
        })).toList();
    }
    @TestFactory List<DynamicTest> whateverEndsItNothingStays() {
        Map<String, Consumer<Encounter>> endings = new LinkedHashMap<>();
        endings.put("walks away", encounter -> { hero.walk(encounter.place.at(0, 0, 60)); stage.tick(4); });
        endings.put("dies", encounter -> { var death = mock(PlayerDeathEvent.class); when(death.getEntity()).thenReturn(hero.player); when(death.getPlayer()).thenReturn(hero.player); stage.call(death); });
        endings.put("quits", encounter -> stage.quit(hero));
        endings.put("server stops", encounter -> stage.stop());
        endings.put("reload", encounter -> road.reload());
        return endings.entrySet().stream().flatMap(end -> cases().stream().map(each -> DynamicTest.dynamicTest(end.getKey() + " at " + each, () -> {
            folder = java.nio.file.Files.createTempDirectory(folder, "end");
            foes.clear();
            wakeUp();
            Encounter encounter = begin(each);
            stage.tick(90);
            if (encounter.over()) return;
            end.getValue().accept(encounter);
            assertTrue(encounter.over());
            assertNull(road.running(hero.player));
            assertEquals(List.of(), mine());
            assertTrue(foes.stream().allMatch(foe -> stage.of(foe).removed), "nobody keeps fighting");
            assertEquals(0, hero.xp);
            int tasks = stage.runningTasks();
            stage.tick(100);
            assertTrue(stage.runningTasks() <= tasks);
            if (end.getKey().equals("server stops")) assertTrue(stage.things.stream().noneMatch(thing -> !thing.removed && Set.of("road", "lore").contains(CrownTags.owner(thing.entity))));
        }))).toList();
    }

    @Test void thirtySevenPlacesAndTheIslandAreKnown() {
        assertEquals(38, road.book().places().size());
        for (Place place : road.book().places()) if (place.kind() != Place.Kind.HEN) {
            var spot = stage.crown.data().spots().get(Integer.parseInt(place.id()) - 1);
            assertEquals(spot.kind(), place.kind().label);
            assertTrue(place.away(spot.at().in(stage.world)) < 9, () -> place.id() + " is not where the map has it");
            assertTrue(place.level() >= 1 && place.level() <= 60);
            if (Set.of(Place.Kind.CAMP, Place.Kind.HUT, Place.Kind.GRAVES).contains(place.kind())) assertTrue(place.person().distance(place.middle()) < 10);
            if (place.kind() == Place.Kind.GRAVES) assertTrue(place.points().size() >= 5);
            if (place.kind() == Place.Kind.STONES) assertEquals(7, place.tops().size());
            if (place.kind() == Place.Kind.CART) assertTrue(place.points().size() >= 3);
        }
    }
    @Test void aClickBeginsARunningPlaceRestsAndANextVisitBringsSomethingElse() {
        Place place = road.book().place("10");
        hero.walk(place.at(0, 0, 4));
        stage.tick(40);
        assertTrue(hero.said().contains("記下一個地方：無名石像"));
        var box = hero.box(place.at(0, 0, 2.75));
        hero.touch(box);
        Encounter first = road.running(hero.player);
        assertNotNull(first);
        road.win(first);
        stage.tick(4);
        hero.touch(box);
        assertNull(road.running(hero.player), "it rests");
        hero.log().time("road.ready.10", 0);
        stage.tick(4);
        hero.touch(box);
        assertNotEquals(first.getClass(), road.running(hero.player).getClass());
        hero.quest("road");
        assertTrue(String.join("", hero.read()).contains("無名石像"));
    }
    @Test void twoPlayersDoNotGetInEachOthersWay() {
        Hero other = stage.join("小蘭");
        Place place = road.book().place("5");
        hero.walk(front(place)); other.walk(front(place));
        stage.tick(40);
        Encounter mine = road.begin(hero.player, place, "person", Hut.Pots::new), theirs = road.begin(other.player, place, "person", Hut.Pots::new);
        stage.tick(200);
        for (Body box : mine()) assertTrue(hero.sees(box) != other.sees(box), "a pot belongs to one of them");
        stage.quit(other);
        assertTrue(theirs.over());
        assertFalse(mine.over());
    }
    @Test void friendsLiftACartTogether() {
        Hero other = stage.join("小蘭");
        Place place = road.book().place("3");
        hero.walk(place.at(0, 0, 4)); other.walk(place.at(1, 0, 4));
        stage.tick(40);
        Encounter lift = road.begin(hero.player, place, "cart", Cart.Lift::new);
        var box = hero.box(place.at(-.5, 0, .5));
        for (int i = 0; i < 200 && !lift.over(); i++) { other.touch(box); stage.tick(4); }
        assertTrue(lift.over());
        assertTrue(other.xp > 0 && hero.xp > 0);
        assertNull(road.running(other.player));
    }
    @Test void aPartySharesWhatOneOfThemEarnsByTheRoad() {
        Hero other = stage.join("小蘭");
        Place place = road.book().place("10");
        hero.walk(place.at(0, 0, 4)); other.walk(place.at(1, 0, 4));
        stage.tick(40);
        hero.touch(hero.box(place.at(0, 0, 2.75)));
        stage.plugin.getParties().join(hero.player, other.player);
        road.win(road.running(hero.player));
        assertTrue(hero.xp > 0); assertEquals(hero.xp, other.xp); assertEquals(road.book().bounty(place.level()).xp() / 2.0, hero.xp, 1);
    }
    @Test void aWrongAnswerCostsALittleTime() {
        Place place = road.book().place("5");
        hero.walk(front(place));
        stage.tick(40);
        Encounter riddle = road.begin(hero.player, place, "person", Hut.Riddle::new);
        for (int i = 0; i < 400 && hero.choices.isEmpty(); i++) stage.tick(2);
        var right = road.book().riddles.stream().map(RoadBook.Riddle::right).toList();
        hero.answer(hero.choices.stream().filter(choice -> !right.contains(choice)).findFirst().orElseThrow());
        assertTrue(riddle.over());
        assertEquals(0, hero.xp);
        assertFalse(road.ready(hero.player, place));
        assertTrue(hero.log().time("road.ready.5") - System.currentTimeMillis() < 11 * 60_000);
    }
    @Test void theShrineTakesOneEmeraldAndGivesTheCharmInTheEnd() {
        for (int i = 0; i < 6; i++) {
            hero.slots[10] = TestItems.of(Material.EMERALD, 3);
            Encounter offer = begin(new Case("2", 0));
            hero.log().time("road.ready.2", 0);
            for (int k = 0; k < 100 && !offer.over(); k++) { touch(offer, "altar"); stage.tick(2); }
            assertEquals(2, hero.slots[10].getAmount());
        }
        assertEquals(1, hero.bag.stream().filter(item -> item.startsWith("accessory:roadside_charm")).count());
    }
    @Test void nobodyPaysWithoutMoney() {
        Encounter wish = begin(new Case("9", 0));
        stage.tick(20);
        touch(wish, "rim");
        assertTrue(wish.over());
        assertTrue(road.ready(hero.player, wish.place));
    }

    // ---- the pages
    @Test void thirteenPagesLieThereForWhoHasNotReadThem() {
        var lore = road.lore();
        assertEquals(13, lore.pages().size());
        Hero other = stage.join("小蘭");
        // The last page lies behind the seal.
        hero.log().step(38); other.log().step(38);
        int found = 0;
        for (LorePages.Page page : lore.pages()) {
            assertTrue(page.lines().size() <= 6 && page.lines().stream().allMatch(line -> line.length() <= 18), page.title());
            hero.walk(page.at()); other.walk(page.at());
            stage.tick(40);
            Body box = stage.things.stream().filter(thing -> !thing.removed && thing.type == Interaction.class && CrownTags.owner(thing.entity).equals("lore") && hero.sees(thing) && thing.at.distance(page.at()) < 1).findFirst().orElseThrow();
            hero.touch(box);
            assertFalse(hero.sees(box));
            assertTrue(other.sees(box));
            stage.tick(30);
            assertTrue(hero.read().getFirst().contains(page.lines().getLast()));
            assertEquals(++found, lore.count(hero.player));
        }
        stage.tick(120);
        assertEquals(1, hero.bag.stream().filter(item -> item.startsWith("accessory:thirteen_pages")).count());
        assertEquals(0, lore.count(other.player));
        hero.quest("pages");
        assertTrue(String.join("", hero.read()).contains("麵粉袋上的字"));
    }
    /** Both gifts come a few seconds after they are earned, and used to be lost for good when somebody left in between. */
    @Test void whoLeavesTooSoonStillGetsTheLastPageAndTheLastWeapon() {
        hero.log().step(41);
        for (LorePages.Page page : road.lore().pages()) road.lore().find(hero.player, page);
        hero.online = false;
        stage.quit(hero);
        stage.tick(200);
        Hero again = stage.join("阿拾", hero.id);
        stage.tick(200);
        assertEquals(1, again.bag.stream().filter(item -> item.startsWith("accessory:thirteen_pages")).count());
        assertEquals(again.bag, again.saved);
        Location thirteenth = stage.crown.travel().monuments().thirteenth();
        again.walk(thirteenth.clone().add(0, 0, 1.2));
        stage.tick(45);
        again.touch(again.box(thirteenth));
        again.online = false;
        stage.quit(again);
        stage.tick(260);
        Hero last = stage.join("阿拾", hero.id);
        last.walk(thirteenth.clone().add(0, 0, 1.2));
        stage.tick(260);
        assertTrue(last.bag.isEmpty(), last.bag.toString());
        last.touch(last.box(thirteenth));
        stage.tick(260);
        assertEquals(List.of("weapon:relic_nameless*1"), last.bag);
    }
    @Test void theStoneIsCarvedOnceAfterTheStory() {
        Location thirteenth = stage.crown.travel().monuments().thirteenth();
        hero.walk(thirteenth.clone().add(0, 0, 1.2));
        stage.tick(45);
        Body stone = hero.box(thirteenth);
        hero.touch(stone);
        assertFalse(hero.said().contains("還不是時候"));
        hero.log().mark("lore.all");
        hero.touch(stone);
        assertTrue(hero.said().contains("還不是時候"));
        hero.log().step(41);
        hero.touch(stone);
        stage.tick(260);
        hero.touch(stone);
        stage.tick(260);
        assertEquals(1, hero.bag.stream().filter(item -> item.startsWith("weapon:relic_nameless")).count());
        assertTrue(hero.titles.stream().anyMatch(title -> title.startsWith("掌燈人")));
    }
}
