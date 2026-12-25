package com.customrpg.crown.field;

import com.customrpg.crown.*;
import com.customrpg.crown.CrownData.*;
import com.customrpg.mobs.Field;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.*;

import java.util.*;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** An area of the map from the moment somebody walks in until it is quiet again. */
class AreaSpawnerTest {
    private static final Area ROUND = new Area(0, 0, 40, 50, 90);
    private final Field field = new Field();
    private final CrownModule crown = mock(CrownModule.class);
    private final CrownData data = mock(CrownData.class);
    private final AreaSpawner areas = new AreaSpawner(field.plugin, crown, new Random(7));
    private boolean busy;

    @BeforeEach void start() {
        CrownWorld world = mock(CrownWorld.class);
        when(world.world()).thenReturn(field.world);
        when(world.read("crown/story.yml")).thenReturn(CrownFiles.yaml("story.yml"));
        when(crown.world()).thenReturn(world);
        when(crown.data()).thenReturn(data);
        when(data.bosses()).thenReturn(Map.of("mill", new Boss("mill", "磨坊主", 1, new Point(0, 64, 0, 0), new Point(0, 64, 9, 0), 9, "", 7, "mill")));
        area(ROUND, 10);
        areas.fights(id -> busy);
        areas.start();
    }
    private void area(Area shape, int capacity) {
        var mill = new MobArea("mill", "老磨坊", 1, shape, capacity, List.of(new Point(0, 64, 0, 0), new Point(12, 64, 6, 0), new Point(-14, 64, -8, 0)), new Levels(3, 6));
        when(data.areas()).thenReturn(Map.of("mill", mill));
    }
    private void seconds(int seconds) {
        for (int i = 0; i < seconds; i++) {
            areas.second();
            field.tick(20);
        }
    }
    private List<Field.Creature> elites() { return field.monsters().stream().filter(monster -> field.mobs.getMobTier(monster.body).equals("ELITE")).toList(); }
    private void slay(Field.Creature hero, int count) {
        for (int i = 0; i < count; i++) {
            while (elites().size() == field.monsters().size()) seconds(2);
            var victim = field.monsters().stream().filter(monster -> field.mobs.getMobTier(monster.body).equals("NORMAL")).findFirst().orElseThrow();
            field.credit.slain((LivingEntity) victim.body, field.mobs.getCustomMobKey(victim.body), field.mobs.getMobTier(victim.body), 3, hero.player());
            field.kill(victim, hero.player());
        }
    }

    @Test void anAreaWakesUpWhenSomebodyComes() {
        seconds(10);
        assertTrue(field.monsters().isEmpty());
        var hero = field.join(45, 0);
        seconds(4);
        assertEquals(6, field.monsters().size(), "Sixty percent for somebody alone, within a few seconds");
        for (var monster : field.monsters()) {
            assertTrue(Set.of("faceless_scout", "faceless_slinger", "mill_rat").contains(field.mobs.getCustomMobKey(monster.body)));
            int level = field.mobs.getMobLevel(monster.body);
            assertTrue(level >= 3 && level <= 6);
            assertEquals("mill", CrownTags.area(monster.body));
            assertEquals("area", CrownTags.owner(monster.body));
            assertEquals(false, monster.memory.get("Persistent"));
            assertTrue(field.plugin.getMobLeashManager().hasHome(monster.body));
            assertTrue(ROUND.contains(monster.at.getX(), monster.at.getY(), monster.at.getZ()));
            double distance = monster.at.distance(hero.at);
            assertTrue(distance >= 6 && distance <= 40, "Appeared " + distance + " blocks away");
        }
    }
    @Test void moreVisitorsMeetMoreMonsters() {
        field.join(30, 0);
        field.join(0, 30);
        seconds(8);
        assertEquals(8, field.monsters().size());
        field.join(-30, 0);
        field.join(0, -30);
        seconds(8);
        assertEquals(10, field.monsters().size(), "Never more than the map allows");
    }
    @Test void whoDoesNotPlayWakesNobody() {
        field.join(10, 0).memory.put("GameMode", GameMode.CREATIVE);
        field.join(60, 0);
        var above = field.join(0, 5);
        above.at = field.at(0, 95, 5);
        seconds(10);
        assertTrue(field.monsters().isEmpty());
    }
    @Test void theSlainAreReplacedOneByOne() {
        var hero = field.join(30, 0);
        seconds(6);
        slay(hero, 4);
        assertEquals(2, field.monsters().size());
        seconds(4);
        assertEquals(3, field.monsters().size());
        seconds(12);
        assertEquals(6, field.monsters().size());
    }
    @Test void monstersStayForAMinuteAndThenGo() {
        var hero = field.join(30, 0);
        seconds(6);
        hero.at = field.at(500, 500);
        seconds(50);
        assertEquals(6, field.monsters().size(), "Somebody who died may come back");
        seconds(14);
        assertTrue(field.monsters().isEmpty());
        hero.at = field.at(30, 0);
        seconds(4);
        assertEquals(6, field.monsters().size());
    }
    @Test void thePopulationFollowsTheVisitorsOfAWideArea() {
        area(new Area(0, 0, 80, 50, 90), 10);
        areas.reload();
        var hero = field.join(24, 0);
        doReturn(null).when(field.combat).target(any(), anyDouble());
        seconds(6);
        hero.at = field.at(-50, 0);
        for (var monster : field.monsters()) monster.at = field.at(26, 0);
        var before = field.monsters();
        seconds(6);
        assertTrue(before.stream().allMatch(monster -> monster.removed));
        assertEquals(6, field.monsters().size(), "The new ones do not wait until the old ones are slain");
        assertTrue(field.monsters().stream().allMatch(monster -> monster.at.distance(hero.at) <= 40));
    }

    @Test void enoughKillsCallTheElite() {
        var hero = field.join(30, 0);
        var witness = field.join(0, 48);
        var stranger = field.join(200, 0);
        seconds(6);
        slay(hero, 11);
        seconds(4);
        assertTrue(elites().isEmpty());
        slay(hero, 1);
        seconds(2);
        assertEquals(1, elites().size());
        var elite = elites().getFirst();
        assertEquals("faceless_lookout", field.mobs.getCustomMobKey(elite.body));
        assertNotNull(elite.memory.get("Target"));
        assertEquals("mill", CrownTags.area(elite.body));
        for (var player : List.of(hero, witness)) assertTrue(player.messages.contains("◆ 樓梯那頭，有人在數你們殺了幾個。"), player.messages.toString());
        assertTrue(stranger.messages.isEmpty());
        slay(hero, 14);
        seconds(4);
        assertEquals(1, elites().size(), "One at a time");
        field.kill(elite, hero.player());
        seconds(2);
        slay(hero, 14);
        seconds(200);
        assertTrue(elites().isEmpty(), "Not again for four minutes");
        seconds(60);
        assertEquals(1, elites().size());
    }
    @Test void helpersThatWereCalledDoNotCount() {
        var hero = field.join(30, 0);
        seconds(6);
        for (int i = 0; i < 15; i++) {
            var helper = field.spawn("mill_rat", 20, 20, 3);
            CrownTags.area(helper.body, "mill");
            field.mobs.setSummoned((LivingEntity) helper.body);
            field.credit.slain((LivingEntity) helper.body, "mill_rat", "NORMAL", 3, hero.player());
            field.kill(helper, hero.player());
        }
        seconds(4);
        assertTrue(elites().isEmpty());
    }
    /** The foes of a scene are not from here, and after its elite the one of the area takes its rest as well. */
    @Test void theFoesOfASceneDoNotCallTheElite() {
        var hero = field.join(30, 0);
        seconds(6);
        for (int i = 0; i < 15; i++) fromAScene(hero, "NORMAL");
        seconds(4);
        assertTrue(elites().isEmpty());
        slay(hero, 11);
        fromAScene(hero, "ELITE");
        slay(hero, 14);
        seconds(120);
        assertTrue(elites().isEmpty(), "Not two in a row");
        seconds(120);
        assertEquals(1, elites().size());
    }
    private void fromAScene(Field.Creature hero, String tier) {
        var foe = field.spawn("faceless_lookout", 20, 20, 5);
        CrownTags.area(foe.body, "mill");
        CrownTags.own(foe.body, "play");
        field.credit.slain((LivingEntity) foe.body, "faceless_lookout", tier, 5, hero.player());
        field.kill(foe, hero.player());
    }

    @Test void aBossFightIsNotDisturbed() {
        var hero = field.join(0, 12);
        seconds(6);
        slay(hero, 12);
        busy = true;
        for (var monster : field.monsters()) monster.at = field.at(3, 3);
        seconds(20);
        assertTrue(field.monsters().isEmpty(), "Neither those in the arena nor new ones nor the elite");
        field.join(34, 0);
        seconds(8);
        assertFalse(field.monsters().isEmpty(), "Somebody else in the same area still has something to do");
        assertTrue(field.monsters().stream().allMatch(monster -> monster.at.distance(field.at(.5, .5)) > 15));
        assertTrue(elites().isEmpty());
        busy = false;
        seconds(4);
        assertEquals(1, elites().size());
    }
    @Test void nothingIsLeftWhenTheStoryStops() {
        field.join(30, 0);
        seconds(6);
        assertEquals(6, field.monsters().size());
        areas.shutdown();
        assertTrue(field.monsters().isEmpty());
    }

    // ---- places

    private Set<Location> places(int tries) {
        var spots = new Spots(field.mobs, new Random(7));
        var hero = field.join(30, 0);
        return Stream.generate(() -> spots.find(field.world, data.areas().get("mill"), false, List.of(hero.player()), at -> true)).limit(tries)
                .filter(Objects::nonNull).map(Location::toBlockLocation).peek(at -> { at.setYaw(0); at.setPitch(0); }).collect(Collectors.toSet());
    }
    @Test void thereAreManyMorePlacesThanTheMapNames() { assertTrue(places(150).size() > 60); }
    /** A room with a closed door: the map names a place inside, so nobody appears outside of it. */
    @Test void wallsHoldTheWanderersBack() {
        for (int i = -18; i <= 18; i++) for (int y = 64; y < 67; y++) {
            for (int side : new int[]{-18, 18}) { field.set(i, y, side, Material.STONE); field.set(side, y, i, Material.STONE); }
        }
        var found = places(150);
        assertTrue(found.size() > 30);
        assertTrue(found.stream().allMatch(at -> Math.abs(at.getX()) < 18 && Math.abs(at.getZ()) < 18));
    }
    @Test void aPlaceNobodyLooksAtIsBetter() {
        var hero = field.join(0, 30);
        hero.sees = false;
        var spots = new Spots(field.mobs, new Random(7));
        int good = 0;
        for (int i = 0; i < 40; i++) {
            double far = spots.find(field.world, data.areas().get("mill"), false, List.of(hero.player()), place -> true).distance(hero.at);
            if (far >= 10 && far <= 34) good++;
        }
        assertTrue(good >= 36, "Nearly always within the best range: " + good);
        hero.sees = true;
        assertNotNull(spots.find(field.world, data.areas().get("mill"), false, List.of(hero.player()), place -> true), "On open ground there is nothing to hide behind");
    }
    @Test void withoutAnyPlaceNothingHappens() {
        field.unloaded.addAll(List.of("0 0", "-1 -1"));
        field.join(30, 0);
        seconds(10);
        assertTrue(field.monsters().isEmpty());
    }

    // ---- the real map

    @Test void everyAreaOfTheMapCanBeUsed() {
        var map = CrownFiles.map();
        var story = CrownFiles.yaml("story.yml");
        for (MobArea area : map.data().areas().values()) {
            long usable = area.points().stream().filter(at -> area.area().contains(at.x() + .5, at.y(), at.z() + .5) && !map.zone(at.x() + .5, at.y(), at.z() + .5).safe()).count();
            assertTrue(usable >= 3, area.id() + " has only " + usable + " places outside of camps");
            String line = story.getString("areas." + area.id() + ".elite-line", "");
            assertTrue(line.length() > 5 && line.length() <= 30, area.id() + " needs a line for its elite");
        }
    }
}
