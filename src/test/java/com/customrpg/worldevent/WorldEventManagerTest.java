package com.customrpg.worldevent;

import com.customrpg.crown.*;
import com.customrpg.mobs.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

class WorldEventManagerTest {
    @TempDir Path folder;
    private EventField world;
    @BeforeEach void make() { world = new EventField(folder); }
    /** The writer has to be done before the folder goes. */
    @AfterEach void theWriterIsDone() { if (world != null) world.events.shutdown(); }

    private static EventBook book(YamlConfiguration yaml, List<String> problems) { return EventBook.read(yaml, EventKinds.ALL.keySet(), problems::add); }

    // ---- the file

    @Test void theFileIsCompleteAndEveryNameExists() {
        List<String> problems = new ArrayList<>();
        EventBook book = book(EventField.yaml(), problems);
        assertEquals(List.of(), problems);
        assertEquals(EventKinds.ALL.keySet(), book.events().keySet());
        for (EventSpec spec : book.events().values()) {
            for (var band : spec.pay().loot()) for (var entry : band.items()) assertTrue(entry.ref().startsWith("weapon:") ? weapons().contains(entry.ref().substring(7)) : WorldNames.item(entry.ref()), entry.ref());
            if (!spec.place().equals("world")) assertTrue(spec.announce().contains("{where}"), spec.id());
            assertFalse(spec.line("won").isEmpty(), spec.id());
        }
        assertEquals(29, book.spots().size());
    }
    private static Set<String> weapons() {
        Set<String> all = new HashSet<>();
        for (var file : new java.io.File("src/main/resources/config/weapons").listFiles((folder, name) -> name.endsWith(".yml"))) all.addAll(YamlConfiguration.loadConfiguration(file).getKeys(false));
        return all;
    }
    @Test void everyPlaceOnTheStoryMapIsOpenCountry() {
        EventBook book = book(EventField.yaml(), new ArrayList<>());
        CrownMap map = CrownFiles.map();
        for (var spot : book.spots()) {
            assertTrue(map.open(spot.x(), spot.y(), spot.z(), Sites.MARGIN), spot.id());
            assertTrue(spot.area().isEmpty() || map.data().areas().containsKey(spot.area()), spot.area());
        }
        for (var road : book.roads()) for (double[] point : road.points()) {
            assertTrue(map.open(point[0], point[1], point[2], 8), road.id() + " " + Arrays.toString(point));
        }
        for (var road : book.roads()) for (int i = 1; i < road.points().size(); i++) {
            double[] a = road.points().get(i - 1), b = road.points().get(i);
            double flat = Math.hypot(a[0] - b[0], a[2] - b[2]);
            assertTrue(flat < 14 && Math.abs(a[1] - b[1]) <= flat, road.id() + " " + i);
        }
    }
    @Test void reloadReadsTheFileAgainAndSaysWhenItCannot() {
        var files = world.field.plugin.getConfigManager();
        assertTrue(world.events.reload().isEmpty());
        org.mockito.Mockito.verify(files).reload("config/world_events.yml");
        org.mockito.Mockito.when(files.reload("config/world_events.yml")).thenReturn("broken");
        assertEquals(List.of("broken"), world.events.reload());
    }
    @Test void oneBrokenBlockDoesNotTakeTheOthersDown() {
        YamlConfiguration yaml = EventField.yaml();
        yaml.set("world-events.events.faceless_raid.place", "moon");
        yaml.set("world-events.events.tea_party.name", "茶會");
        yaml.set("world-events.sites.north.at", List.of(1, 2));
        yaml.set("world-events.every-minutes", 5);
        List<String> problems = new ArrayList<>();
        EventBook book = book(yaml, problems);
        assertEquals(4, problems.size(), problems.toString());
        assertTrue(problems.stream().anyMatch(line -> line.contains("faceless_raid") && line.contains("place")));
        assertFalse(book.events().containsKey("faceless_raid"));
        assertEquals(EventKinds.ALL.size() - 1, book.events().size());
        assertEquals(28, book.spots().size());
        assertEquals(20, book.from());
    }

    // ---- when and where

    @Test void somethingHappensEveryTwentyToFortyMinutesWhilePlayersAreThere() {
        world.events.start();
        world.join(0, 0, 10);
        int begun = 0;
        long before = -1;
        for (int second = 0; second < 4 * 3600; second += 5) {
            world.field.tick(100);
            for (WorldEvent event : world.events.running()) if (before != event.id.getMostSignificantBits()) { before = event.id.getMostSignificantBits(); begun++; world.events.stopAll(); }
        }
        assertTrue(begun >= 5 && begun <= 13, "events in four hours: " + begun);
        world.events.shutdown();
    }
    @Test void nothingHappensForNobody() {
        world.events.start();
        world.field.tick(60 * 60 * 20);
        assertEquals(List.of(), world.events.running());
    }
    @Test void neverTwoLargeOnesAndNeverTheSameTwice() {
        world.events.start();
        var hero = world.join(0, 0, 20);
        assertNull(world.events.start("faceless_raid", hero.player()));
        assertNotNull(world.events.start("faceless_raid", hero.player()));
        assertNotNull(world.events.start("nonsense", hero.player()));
        if (EventKinds.ALL.containsKey("meteor") && EventKinds.ALL.containsKey("blood_moon")) {
            assertNull(world.events.start("meteor", hero.player()));
            assertNotNull(world.events.start("blood_moon", hero.player()));
        }
    }
    @Test void theStoryMapOffersItsClearingsAndNotItsTowns() {
        world.story();
        world.events.start();
        var hero = world.join(520, -60, 10);
        EventBook book = book(EventField.yaml(), new ArrayList<>());
        Sites sites = new Sites(world.field.plugin);
        Map<String, Integer> seen = new HashMap<>();
        for (int i = 0; i < 300; i++) {
            Site site = sites.find(book.events().get("faceless_raid"), book, List.of());
            assertTrue(book.spots().stream().anyMatch(spot -> site.distance(new Location(world.field.world, spot.x() + .5, 0, spot.z() + .5)) < 1));
            seen.merge(site.name(), 1, Integer::sum);
        }
        // Mostly around the castle where the player is; never where the monsters are far too strong.
        assertTrue(seen.getOrDefault("王盾城", 0) + seen.getOrDefault("旅人驛站", 0) + seen.getOrDefault("暖爐丘", 0) > 180, seen.toString());
        for (String deadly : List.of("斷盟平原", "灰燼渡口", "冠都", "焦獄裂谷")) assertFalse(seen.containsKey(deadly), seen.toString());
        Site first = sites.find(book.events().get("faceless_raid"), book, List.of());
        Site second = sites.find(book.events().get("faceless_raid"), book, List.of(first));
        assertTrue(second == null || second.distance(first.at()) >= 140);
        assertEquals("北邊，" + first.name() + "方向", Herald.where(hero.player(), new Site(first.name(), "wild", world.field.at(520, -400), 1, List.of())));
    }
    @Test void elsewhereItHappensOnEmptyLandNearAPlayer() {
        world.events.start();
        world.join(1000, 1000, 10);
        EventBook book = book(EventField.yaml(), new ArrayList<>());
        Sites sites = new Sites(world.field.plugin);
        Site site = sites.find(book.events().get("faceless_raid"), book, List.of());
        double distance = site.distance(world.field.at(1000, 1000));
        assertTrue(distance >= 50 && distance <= 130, "" + distance);
        when(world.field.zones.isSafeZone(any())).thenReturn(true);
        assertNull(sites.find(book.events().get("faceless_raid"), book, List.of()));
    }
    @Test void strongerPlayersMeetStrongerMonsters() {
        Sites sites = new Sites(world.field.plugin);
        assertEquals(10, sites.level(world.field.at(0, 0)));
        world.join(3, 3, 14);
        assertEquals(10, sites.level(world.field.at(0, 0)));
        world.join(5, 3, 30);
        assertEquals(21, sites.level(world.field.at(0, 0)));
    }
    @Test void arrowsPointWhereOneHasToGo() {
        assertEquals("↑", Herald.arrow(0, 0, 10));
        assertEquals("→", Herald.arrow(0, -10, 0));
        assertEquals("←", Herald.arrow(0, 10, 0));
        assertEquals("↓", Herald.arrow(180, 0, 10));
        assertEquals("東邊", Herald.wind(10, 0));
        assertEquals("西北邊", Herald.wind(-10, -10));
    }

    // ---- endings

    @Test void whenNobodyComesItPacksUp() {
        world.story();
        world.events.start();
        var hero = world.join(495, 405, 5);
        assertNull(world.events.start("faceless_raid", null));
        WorldEvent event = world.events.running().getFirst();
        world.seconds(event.spec().patience() + 2);
        assertEquals(WorldEvent.Phase.GONE, event.phase());
        assertEquals(List.of(), world.events.running());
        assertEquals(List.of(), world.leftovers());
        assertTrue(world.field.given.isEmpty());
    }
    /** Every event, broken off in every way one can think of, at different times. */
    @TestFactory List<DynamicTest> nothingIsLeftBehind() {
        List<DynamicTest> tests = new ArrayList<>();
        for (String id : EventKinds.ALL.keySet()) for (int after : new int[]{1, 9, 31, 70}) for (String how : List.of("stop", "leave", "die", "shutdown"))
            tests.add(DynamicTest.dynamicTest(id + " " + how + " after " + after + " s", () -> {
                EventField field = new EventField(folder.resolve(id + how + after));
                field.events.start();
                var hero = field.join(0, 0, 20);
                field.begin(id, hero);
                field.seconds(after);
                switch (how) {
                    case "stop" -> field.events.stopAll();
                    case "shutdown" -> field.events.shutdown();
                    case "leave" -> {
                        field.field.call(new org.bukkit.event.player.PlayerQuitEvent(hero.player(), net.kyori.adventure.text.Component.empty(), org.bukkit.event.player.PlayerQuitEvent.QuitReason.DISCONNECTED));
                        hero.removed = true;
                        field.seconds(id.equals("blood_moon") ? 20 * 60 + 5 : 60 * 9);
                    }
                    default -> { hero.health = 0; field.seconds(id.equals("blood_moon") ? 20 * 60 + 5 : 60 * 9); }
                }
                field.tick(4);
                assertEquals(List.of(), field.leftovers());
                assertEquals(List.of(), field.trouble());
                assertEquals(List.of(), field.events.running());
                field.events.shutdown();
            }));
        return tests;
    }
    @Test void everybodyIsPaidByWhatTheyDid() {
        Contribution work = new Contribution();
        UUID a = new UUID(0, 1), b = new UUID(0, 2), c = new UUID(0, 3);
        work.add(a, 30);
        work.add(b, 10);
        work.add(c, .5);
        assertEquals(1.25, work.factor(a));
        assertEquals(.74, work.factor(b), .01);
        assertEquals(0, work.factor(c));
        Contribution alone = new Contribution();
        alone.add(a, 2);
        assertEquals(1, alone.factor(a));
    }
    @Test void currencyIsSpentThroughTheManager() {
        world.events.start();
        Player hero = world.join(0, 0, 5).player();
        assertTrue(world.events.earn(hero.getUniqueId(), "meteor_fragment", 7));
        assertTrue(world.events.spend(hero, Map.of("meteor_fragment", 5L)));
        assertFalse(world.events.spend(hero, Map.of("meteor_fragment", 5L)));
        assertEquals(2, world.events.balance(hero, "meteor_fragment"));
        world.events.shutdown();
        assertTrue(Files.exists(folder.resolve("data/world-events/state.yml")));
    }
}
