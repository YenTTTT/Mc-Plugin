package com.customrpg.crown.travel;

import com.customrpg.crown.CrownData;
import com.customrpg.crown.StoryStage;
import com.customrpg.crown.StoryStage.*;
import com.customrpg.testing.TestItems;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Waystones, seals, the ferry, where people wake up, and the two scenes, with the real data. */
class TravelTest {
    @TempDir Path folder;
    private StoryStage stage;
    private Hero hero;
    private Travel travel;
    @BeforeEach void setup() {
        stage = new StoryStage(folder).start();
        hero = stage.join("阿拾");
        hero.log().step(2);
        travel = stage.crown.travel();
        stage.tick(300);
        assertEquals(List.of(), stage.warnings);
    }
    private CrownData data() { return stage.crown.data(); }
    private Location stone(String id) { return data().waystones().get(id).at().in(stage.world); }
    /** Right click on the lodestone behind the place where one stands. */
    private void touch(String id) {
        hero.walk(stone(id));
        Location at = stone(id).add(-.5, 1, -2.5);
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(Material.LODESTONE);
        when(block.getLocation()).thenReturn(at);
        assertTrue(hero.use(5, block).isCancelled());
    }
    private void emeralds(int amount) { hero.slots[7] = amount == 0 ? null : TestItems.of(Material.EMERALD, amount); }
    private int purse() { return com.customrpg.items.Purse.of(hero.player); }
    private void choose(String id) {
        ItemStack icon = null;
        for (int slot = 0; slot < hero.menu.getSize(); slot++) if ((icon = hero.menu.getItem(slot)) != null && StoryStage.plain(icon.getItemMeta().displayName()).equals(data().waystones().get(id).name())) {
            hero.pick(slot);
            return;
        }
        fail("No stone called " + id);
    }
    private boolean at(Location place) { return hero.at.distance(place) < .1; }

    // ---- waystones

    @Test void aStoneOpensWithItsStepOrWhenSomebodyWalksThere() {
        for (var stone : travel.stones().all()) {
            hero.log().step(Math.max(1, stone.step()));
            assertEquals(stone.step() == 0, travel.stones().open(hero.player, stone), stone.id() + " before");
            hero.log().step(stone.step() + 1);
            assertTrue(travel.stones().open(hero.player, stone), stone.id() + " after step " + stone.step());
        }
        hero.log().step(2);
        hero.walk(stone("dwarf").add(3, 0, 2));
        stage.tick(40);
        assertTrue(travel.stones().open(hero.player, travel.stones().of("dwarf")));
        assertEquals(1, hero.chat.stream().filter(line -> line.contains("鐵砧堡")).count(), "It says so once");
        assertFalse(travel.stones().open(hero.player, travel.stones().of("golem")));
    }
    @Test void aChapterIsFreeAndTheWorldIsNot() {
        var stones = travel.stones();
        assertEquals(0, stones.fare(stones.of("human"), stones.of("angel")));
        assertEquals(1, stones.fare(stones.of("angel"), stones.of("dwarf")));
        assertEquals(1, stones.fare(stones.of("start"), stones.of("half")));
        assertEquals(2, stones.fare(stones.of("start"), stones.of("demon")));
    }
    @Test void theListTakesAPlayerThereAndTheFareIsPaidOnArrival() {
        hero.log().step(18);
        emeralds(3);
        touch("human");
        choose("beast");
        stage.tick(60);
        assertTrue(at(stone("human")), "Nobody travels to a stone they have never seen");
        choose("dwarf");
        stage.tick(20);
        assertTrue(at(stone("human")) && purse() == 3, "Two seconds of scene first");
        stage.tick(30);
        assertTrue(at(stone("dwarf")));
        assertEquals(2, purse());
        assertEquals(2, stage.shown.stream().filter("travel_star"::equals).count(), "It leaves and it arrives");
        touch("dwarf");
        emeralds(0);
        choose("human");
        stage.tick(60);
        assertTrue(at(stone("dwarf")), "Nothing in the purse");
        assertTrue(hero.said().contains("要 1 顆綠寶石"));
    }
    @Test void nobodyLeavesAFightAndWalkingBreaksTheJourney() {
        hero.log().step(18);
        emeralds(5);
        hero.fighting = true;
        touch("human"); choose("dwarf"); stage.tick(60);
        assertTrue(at(stone("human")));
        hero.fighting = false;
        touch("human"); choose("dwarf"); stage.tick(10);
        hero.fighting = true; stage.tick(60);
        assertTrue(at(stone("human")), "A fight that begins during the scene");
        hero.fighting = false;
        touch("human"); choose("dwarf"); stage.tick(10);
        hero.walk(hero.at.clone().add(3, 0, 0)); stage.tick(60);
        assertTrue(hero.at.distance(stone("human")) < 4, "Who walks stays");
        assertEquals(5, purse());
        assertFalse(travel.journey().travelling(hero.player));
    }

    // ---- seals and doors

    private Location walkInto(CrownData.Gate gate) {
        Location from = gate.back().in(stage.world), to = new Location(stage.world, (gate.min().x() + gate.max().x() + 1) / 2, gate.min().y() + 1, (gate.min().z() + gate.max().z() + 1) / 2);
        return stage.call(new PlayerMoveEvent(hero.player, from, to.clone())).getTo();
    }
    @Test void aSealHoldsUntilItsStep() {
        for (var seal : travel.gates().seals()) {
            var gate = seal.gate();
            hero.log().step(gate.unlockStep() - 1);
            assertEquals(gate.back().in(stage.world), walkInto(gate));
            assertTrue(stage.shown.contains("gate_sealed"));
            assertNotNull(seal.behind(), gate.id() + " guards a place");
            hero.walk(seal.behind().arrive());
            stage.tick(20);
            assertTrue(at(gate.back().in(stage.world)), "There is no way around it");
            hero.log().step(gate.unlockStep());
            assertNotEquals(gate.back().in(stage.world), walkInto(gate));
            walkInto(gate);
            assertEquals(1, stage.shown.stream().filter("gate_opened"::equals).count(), "It opens once");
            hero.walk(seal.behind().arrive());
            stage.tick(40);
            assertTrue(at(seal.behind().arrive().in(stage.world)));
        }
        assertEquals(data().gates().size(), travel.gates().seals().size());
    }
    /** Places that were checked block by block against the generated map; the height of the floor is what the data calls it. */
    @Test void everyWayLeadsToAFloorTheMapKnows() {
        var known = new HashSet<Double>();
        data().npcs().values().forEach(npc -> known.add(npc.at().y()));
        data().places().values().forEach(place -> known.add(place.arrive().y()));
        data().waystones().values().forEach(stone -> known.add(stone.at().y()));
        for (var seal : travel.gates().seals()) {
            var back = seal.gate().back();
            assertTrue(known.contains(back.y()));
            for (var other : data().gates().values()) assertFalse(other.contains(back.x() + .5, back.y(), back.z() + .5), "Back in front of the seal, not into it");
        }
        for (var door : travel.gates().doors()) for (var end : List.of(door.from(), door.to())) {
            assertTrue(known.contains(end.y()), door.id());
            assertTrue(data().places().get(end.y() < 0 ? "nameless" : "crown").area().contains(end.x(), end.y(), end.z()), door.id());
        }
        for (var bank : travel.ferry().banks()) {
            assertTrue(known.contains(bank.to().getY()), bank.npc());
            assertTrue(stage.crownWorld.zone(bank.to()).safe(), bank.npc() + " lands in a quiet camp");
        }
        assertEquals(2, travel.ferry().banks().size());
    }
    @Test void theShortWayIsOnlyThereForWhoHasBeenBelow() {
        var up = travel.gates().doors().stream().filter(door -> door.id().equals("nameless_up")).findFirst().orElseThrow();
        Location here = up.from().in(stage.world);
        hero.log().step(38);
        hero.walk(here);
        stage.tick(40);
        assertTrue(stage.things.stream().noneMatch(b -> !b.removed && b.type == Interaction.class && b.at.distance(here) < .5));
        hero.log().step(39);
        stage.tick(40);
        hero.touch(hero.box(here));
        stage.tick(60);
        assertTrue(at(up.to().in(stage.world)));
    }
    @Test void theFerryGoesBothWaysAndThePoorRow() {
        hero.log().step(26);
        emeralds(1);
        hero.talkTo("ferryman");
        hero.answer("過河");
        stage.tick(60);
        assertTrue(hero.at.getZ() > 100, "The south bank");
        assertEquals(0, purse());
        hero.walk(new Location(stage.world, -322.5, 69, 109));
        stage.tick(40);
        hero.click("ferrymate");
        stage.tick(200);
        hero.answer("我沒錢");
        stage.tick(60);
        assertTrue(hero.at.getZ() < 30, "And home again");
    }

    // ---- waking up somewhere

    private String wakesUp(Location death) {
        hero.walk(death);
        PlayerDeathEvent event = mock(PlayerDeathEvent.class);
        when(event.getPlayer()).thenReturn(hero.player);
        stage.call(event);
        Location to = stage.call(new PlayerRespawnEvent(hero.player, new Location(stage.world, 0, 0, 0), false, false, false, PlayerRespawnEvent.RespawnReason.DEATH)).getRespawnLocation();
        return travel.stones().all().stream().filter(stone -> stone(stone.id()).distance(to) < .1).map(Waystones.Stone::id).findFirst().orElse("nowhere");
    }
    @Test void whoDiesWakesUpAtAnOpenStoneNearThePresentGoal() {
        for (var step : data().steps()) {
            hero.log().step(step.number());
            String id = wakesUp(step.target().in(stage.world));
            assertNotEquals("nowhere", id, "Step " + step.number());
            assertTrue(travel.stones().open(hero.player, travel.stones().of(id)));
            assertTrue(step.target().distance(stone(id).getX(), stone(id).getZ()) < 480, "Step " + step.number() + " is far from " + id);
        }
        hero.log().step(8);
        assertEquals("start", wakesUp(data().bosses().get("mill").at().in(stage.world)));
        hero.log().step(38);
        assertEquals("crown", wakesUp(data().bosses().get("nameless").at().in(stage.world)));
        stage.tick(20);
        assertTrue(hero.said().contains("冠都"), "And somebody says so");
    }
    @Test void farFromEverythingTheStoryDecides() {
        hero.log().step(10);
        assertEquals("half", wakesUp(new Location(stage.world, -700, 70, 700)));
        for (int step = 1; step <= 41; step++) { hero.log().step(step); assertTrue(travel.stones().open(hero.player, travel.respawns().hub(hero.player)), "Hub of step " + step); }
        assertEquals("start", travel.respawns().hub(hero.player).id(), "When it is over one wakes up at home");
    }

    @Test void whoFallsForTheFirstTimeHearsThatNothingIsLost() {
        for (int time = 1; time <= 2; time++) {
            PlayerDeathEvent event = mock(PlayerDeathEvent.class);
            when(event.getPlayer()).thenReturn(hero.player);
            when(event.getKeepInventory()).thenReturn(true);
            stage.call(event);
            stage.call(new PlayerRespawnEvent(hero.player, new Location(stage.world, 0, 0, 0), false, false, false, PlayerRespawnEvent.RespawnReason.DEATH));
            stage.tick(100);
        }
        assertEquals(2, hero.said().split("東西都還在身上", -1).length, "Once, not every time: " + hero.said());
    }

    // ---- scenes

    @Test void aNewPlayerWakesUpAtTheStarSpringOnce() {
        stage.shown.clear();
        UUID id = UUID.randomUUID();
        Hero fresh = stage.join("小九", id);
        stage.tick(500);
        assertTrue(fresh.at.distance(data().spawn().in(stage.world)) < .1);
        assertEquals(1, stage.shown.stream().filter("scene_awakening"::equals).count());
        assertTrue(fresh.titles.stream().anyMatch(title -> title.startsWith("碎冠紀元")));
        assertTrue(fresh.said().contains("和燈伯說話") && fresh.said().contains("右鍵"));
        stage.quit(fresh);
        Hero again = stage.join("小九", id);
        stage.tick(500);
        assertEquals(List.of(), again.titles);
        assertEquals(1, stage.shown.stream().filter("scene_awakening"::equals).count());
    }
    @Test void theEndingStartsAgainForWhoWasTakenToAnotherWorldInTheMiddle() {
        hero.log().step(41);
        hero.walk(data().npcs().get("elder").at());
        stage.tick(200);
        assertEquals(1, stage.shown.stream().filter("hall_carved"::equals).count());
        var elsewhere = org.mockito.Mockito.mock(org.bukkit.World.class);
        org.mockito.Mockito.when(elsewhere.getUID()).thenReturn(UUID.randomUUID());
        hero.at.setWorld(elsewhere);
        org.mockito.Mockito.when(stage.world.getPlayers()).thenReturn(List.of());
        stage.tick(1200);
        assertFalse(hero.said().contains("掌燈人"));
        org.mockito.Mockito.when(stage.world.getPlayers()).thenReturn(List.of(hero.player));
        hero.walk(data().npcs().get("elder").at());
        stage.tick(1500);
        assertEquals(2, stage.shown.stream().filter("hall_carved"::equals).count());
        assertTrue(hero.said().contains("掌燈人"));
    }
    @Test void theEndingIsSeenWholeOnceAndNotSomewhereElse() {
        hero.log().step(41);
        hero.walk(stone("crown"));
        stage.tick(100);
        assertFalse(stage.shown.contains("hall_carved"), "Only at home");
        hero.walk(data().npcs().get("elder").at());
        stage.tick(300);
        assertTrue(stage.shown.contains("hall_carved"));
        assertTrue(hero.at.distance(travel.monuments().thirteenth()) < 8 && hero.at.getYaw() > 60 && hero.at.getYaw() < 120, "Looks at the thirteenth stone in the west");
        // Torn away in the middle: it is told again from the start.
        stage.quit(hero);
        stage.tick(900);
        hero = stage.join("阿拾", hero.id);
        Hero other = stage.join("阿九");
        stage.tick(1200);
        assertTrue(stage.shown.contains("hall_crown"));
        assertTrue(hero.titles.contains("阿拾 | 拾星村的孩子"));
        assertTrue(hero.said().contains("掌燈人"));
        assertTrue(other.said().contains("阿拾 走完了"));
        int cards = hero.titles.size();
        stage.tick(1200);
        assertEquals(cards, hero.titles.size(), "Once");
        assertEquals(2, stage.shown.stream().filter("hall_carved"::equals).count());
    }
}
