package com.customrpg.crown;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownData.*;
import com.customrpg.world.Zone;
import org.bukkit.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CrownMapTest {
    private final CrownMap map = CrownFiles.map();
    private final CrownData data = map.data();
    private Zone at(Point p) { return map.zone(p.x() + .5, p.y(), p.z() + .5); }

    @Test void theWholeMapIsThere() {
        assertEquals(40, data.lastStep());
        assertEquals(26, data.places().size());
        assertEquals(18, data.areas().size());
        assertEquals(8, data.bosses().size());
        assertEquals(35, data.npcs().size());
        assertEquals(14, data.waystones().size());
        assertEquals(37, data.spots().size());
        assertEquals(37, data.gates().get("nameless_seal").unlockStep());
        assertNull(data.step(0));
        assertNull(data.step(41));
    }
    @Test void everyRaceHasAPedestalAndEveryTalentBranchAStele() throws Exception {
        String races = Files.readString(Path.of("src/main/resources/config/races.yml"));
        for (var pedestal : data.pedestals())
            if (!pedestal.race().startsWith("spare")) assertTrue(races.contains("\n  " + pedestal.race() + ":"), pedestal.race());
        assertTrue(data.steles().size() >= com.customrpg.talents.TalentBranch.values().length);
    }
    @Test void townsAreSafeAndDungeonsAreNot() {
        assertEquals("town_start", at(data.spawn()).id());
        assertTrue(at(data.spawn()).safe());
        for (Waystone stone : data.waystones().values()) assertTrue(at(stone.at()).safe(), stone.name());
        for (MobArea area : data.areas().values()) for (Point point : area.points()) {
            Zone zone = at(point);
            assertFalse(zone.safe(), area.id() + " " + point + " lies in " + zone.name());
            assertTrue(zone.area().equals(area.id()) || zone.kind() == Zone.Kind.BOSS, area.id() + " " + point + " belongs to " + zone.id());
        }
        for (Boss boss : data.bosses().values()) {
            assertEquals("boss_" + boss.id(), at(boss.at()).id());
            assertEquals(boss.level(), at(boss.at()).minLevel());
        }
    }
    @Test void theTrainingFieldInsideTheVillageIsNoTownAndTheCellarIsNotTheFarmAbove() {
        assertEquals("training", map.zone(542, 74, 438).area());
        assertEquals("mill", map.zone(465, 55, 259).area());
        assertEquals("", map.zone(465, 76, 259).area());
        assertEquals("nameless", map.zone(0, -33, 3).area());
        assertEquals("crown", map.zone(0, 69, 3).area());
        assertEquals("camp_crown", map.zone(6, 69, 80).id());
    }
    @Test void charactersStandWhereNobodyFights() {
        for (Npc npc : data.npcs().values()) {
            Zone zone = at(npc.at());
            assertTrue(zone.safe() || Set.of("trainer", "council", "lastelder").contains(npc.id()), npc.id() + " stands in " + zone.name());
        }
    }
    @Test void theRoadGetsHarderStepByStep() {
        int last = 0;
        for (Step step : data.steps()) {
            int level = step.goal() == Goal.KILL ? data.areas().get(step.area()).levels().min() : step.goal() == Goal.BOSS ? data.bosses().get(step.boss()).level() : 0;
            if (level == 0) continue;
            assertTrue(level >= last, "step " + step.number() + " falls from " + last + " to " + level);
            last = level;
        }
        assertEquals(60, last);
    }
    @Test void openCountryTakesTheLevelOfTheNearestPlace() {
        Zone wild = map.zone(520, 72, 120);
        assertEquals(Zone.Kind.WILD, wild.kind());
        assertTrue(wild.minLevel() >= 3 && wild.maxLevel() <= 8, wild.toString());
        assertFalse(wild.safe());
        assertFalse(map.open(495, 74, 405, 10));
        assertTrue(map.open(170, 72, 180, 10));
    }
    @Test void brokenDataIsRefusedOnStart() {
        var yaml = CrownFiles.yaml("crown-era-data.yml");
        var steps = new ArrayList<>(yaml.getMapList("quests"));
        var wrong = new LinkedHashMap<Object, Object>(steps.get(0));
        wrong.put("npc", "nobody");
        steps.set(0, wrong);
        yaml.set("quests", steps);
        assertEquals("crown-era-data.yml 的 quests 第 1 步：地圖上沒有人物「nobody」", complaint(yaml, CrownFiles.yaml("story.yml")));
        var story = CrownFiles.yaml("story.yml");
        story.set("areas.mill", null);
        assertEquals("story.yml 少了 areas.mill，或它底下沒有內容", complaint(CrownFiles.yaml("crown-era-data.yml"), story));
    }
    @Test void aMistakeInTheDataSaysWhichFileAndWhichRow() {
        var map = CrownFiles.yaml("crown-era-data.yml");
        var npcs = new ArrayList<Map<?, ?>>(map.getMapList("npcs"));
        var nameless = new LinkedHashMap<Object, Object>(npcs.get(2));
        nameless.remove("name");
        npcs.set(2, nameless);
        map.set("npcs", npcs);
        assertEquals("crown-era-data.yml 的 npcs 第 3 筆（" + nameless.get("id") + "）：少了 name", complaint(map, CrownFiles.yaml("story.yml")));
        var levels = CrownFiles.yaml("story.yml");
        levels.set("areas.mill.levels", List.of(5, 90));
        assertEquals("story.yml 的 areas.mill.levels：等級要寫成 [最低, 最高]，都在 1 到 60 之間，現在是 [5, 90]", complaint(CrownFiles.yaml("crown-era-data.yml"), levels));
        var depth = CrownFiles.yaml("story.yml");
        depth.set("difficulty.deep", List.of(1, 2));
        assertEquals("story.yml 的 difficulty：「deep」不是能用的數字", complaint(CrownFiles.yaml("crown-era-data.yml"), depth));
        var camps = CrownFiles.yaml("story.yml");
        camps.set("camps.short.at", List.of(1));
        assertEquals("story.yml 的 camps.short.at：列表裡少寫了幾個數字", complaint(CrownFiles.yaml("crown-era-data.yml"), camps));
    }
    private static String complaint(org.bukkit.configuration.file.YamlConfiguration map, org.bukkit.configuration.file.YamlConfiguration story) {
        return assertThrows(IllegalArgumentException.class, () -> new CrownData(map, story)).getMessage();
    }

    private static World world(String name, double x, double z, double border) {
        World world = mock(World.class);
        UUID id = UUID.randomUUID();
        when(world.getName()).thenReturn(name);
        when(world.getUID()).thenReturn(id);
        when(world.getEnvironment()).thenReturn(World.Environment.NORMAL);
        when(world.getSpawnLocation()).thenReturn(new Location(world, x, 74, z));
        var edge = mock(WorldBorder.class);
        when(edge.getSize()).thenReturn(border);
        when(world.getWorldBorder()).thenReturn(edge);
        return world;
    }
    private CrownWorld among(World... worlds) {
        var plugin = mock(CustomRPG.class);
        var server = mock(Server.class);
        when(plugin.getServer()).thenReturn(server);
        when(server.getWorlds()).thenReturn(List.of(worlds));
        for (World world : worlds) { UUID id = world.getUID(); when(server.getWorld(id)).thenReturn(world); }
        var found = new CrownWorld(plugin, map);
        found.find();
        return found;
    }
    /** An owner's broken quests.yml used to count as an empty one: nobody was paid for anything. */
    @Test void aBrokenFileOfTheOwnerIsRefusedAndAtTheStartTheJarHelpsOut(@org.junit.jupiter.api.io.TempDir Path folder) throws Exception {
        var plugin = mock(CustomRPG.class);
        var log = java.util.logging.Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        when(plugin.getLogger()).thenReturn(log);
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        when(plugin.getResource(anyString())).thenAnswer(call -> Files.newInputStream(Path.of("src/main/resources", call.<String>getArgument(0))));
        var crown = new CrownWorld(plugin, map);
        crown.check();
        Path own = Files.createDirectories(folder.resolve("crown")).resolve("quests.yml");
        Files.writeString(own, "steps:\n  1: {xp: 7}\n");
        crown.check();
        assertEquals(7, crown.read("crown/quests.yml").getInt("steps.1.xp"));
        Files.writeString(own, "steps: [oops\n  1: {");
        assertTrue(assertThrows(IllegalArgumentException.class, crown::check).getMessage().contains("crown/quests.yml"));
        assertTrue(crown.read("crown/quests.yml").getKeys(false).size() > 1);
        Files.delete(own);
        when(plugin.getServer()).thenReturn(mock(Server.class));
        Files.writeString(own.resolveSibling("crown-era-data.yml"), "steps: {}\n");
        assertThrows(RuntimeException.class, crown::load);
        crown.start();
        assertEquals(40, crown.data().lastStep());
    }
    @Test void theStoryWorldIsFoundByNameOrByItsVillageSquareAndOtherWorldsAreLeftAlone() {
        World plain = world("world", 0, 0, 5.9e7), story = world("crown_era", 495, 417, 1536), renamed = world("world", 495.5, 417.5, 1536);
        assertEquals(story, among(plain, story).world());
        assertTrue(among(plain, renamed).is(renamed));
        var none = among(plain);
        assertFalse(none.active());
        assertFalse(none.is(plain));
    }
}
