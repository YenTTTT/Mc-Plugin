package com.customrpg.crown.keep;

import com.customrpg.testing.TestItems;
import com.customrpg.crown.StoryStage;
import com.customrpg.crown.StoryStage.Hero;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.Chest;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.loot.LootTable;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** The hand-built map stays as it is, and its chests hold something for everybody. */
class TreasuresTest {
    @TempDir Path folder;
    private StoryStage stage;
    private Hero hero;

    @BeforeEach void open() { stage = new StoryStage(folder).start(); hero = stage.join("Finder"); hero.chat.clear(); hero.bag.clear(); }
    @AfterEach void close() { stage.stop(); }

    /** A chest of the map. @param treasure whether the map filled it with a loot table */
    private Block chest(int x, int y, int z, boolean treasure, ItemStack... inside) {
        Inventory content = mock(Inventory.class);
        when(content.isEmpty()).thenReturn(inside.length == 0);
        Chest state = mock(Chest.class);
        when(state.getBlockInventory()).thenReturn(content);
        if (treasure) when(state.getLootTable()).thenReturn(mock(LootTable.class));
        return block(Material.CHEST, x, y, z, state);
    }
    private Block block(Material type, int x, int y, int z, BlockState state) {
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(type); when(block.getWorld()).thenReturn(stage.world); when(block.getState()).thenReturn(state);
        when(block.getX()).thenReturn(x); when(block.getY()).thenReturn(y); when(block.getZ()).thenReturn(z);
        when(block.getLocation()).thenAnswer(call -> new Location(stage.world, x, y, z));
        return block;
    }
    private static final int[] MILL = {439, 53, 250}, FORGE = {9, 48, 388};
    private PlayerInteractEvent open(Hero who, Block block) { return stage.call(new PlayerInteractEvent(who.player, Action.RIGHT_CLICK_BLOCK, null, block, BlockFace.UP, EquipmentSlot.HAND)); }
    private static boolean shut(PlayerInteractEvent event) { return event.useInteractedBlock() == Event.Result.DENY; }

    @Test void everybodyFindsTheirOwnTreasureAndLaterOnceMore() {
        Block chest = chest(MILL[0], MILL[1], MILL[2], true);
        assertTrue(shut(open(hero, chest)), "the vanilla loot stays away");
        assertTrue(hero.bag.stream().anyMatch(item -> item.startsWith("vanilla:emerald*")), hero.bag::toString);
        assertTrue(hero.xp > 0); assertTrue(stage.shown.contains("treasure"));
        verify((Lidded) chest.getState()).open();
        stage.tick(60);
        verify((Lidded) chest.getState()).close();
        int found = hero.bag.size();
        open(hero, chest);
        assertEquals(found, hero.bag.size()); assertTrue(hero.said().contains("小時後"), hero.said());

        Hero other = stage.join("Second");
        open(other, chest);
        assertFalse(other.bag.isEmpty(), "one treasure each");

        hero.log().time("chest.439.53.250", System.currentTimeMillis() - 21 * 3_600_000L);
        open(hero, chest);
        assertTrue(hero.bag.size() > found);
    }
    @Test void aFriendNearbyGetsHalfOfTheExperience() {
        open(hero, chest(MILL[0], MILL[1], MILL[2], true));
        long alone = hero.xp;
        Hero other = stage.join("Second"); other.bag.clear();
        stage.plugin.getParties().join(hero.player, other.player);
        open(hero, chest(MILL[0], MILL[1], MILL[2] + 1, true));
        assertEquals(alone / 2, hero.xp - alone); assertEquals(alone / 2, other.xp); assertTrue(other.bag.isEmpty(), "things belong to the finder");
    }
    @Test void deeperDungeonsHoldBetterThings() {
        open(hero, chest(FORGE[0], FORGE[1], FORGE[2], true));
        assertTrue(hero.bag.stream().anyMatch(item -> item.startsWith("material:ember_essence_t5")), hero.bag::toString);
    }
    @Test void emptyChestsInHousesHideOneSmallThingEach() {
        var rows = YamlConfiguration.loadConfiguration(new File("src/main/resources/crown/treasures.yml"));
        Set<String> seen = new HashSet<>();
        for (int x = 0; x < 60; x++) {
            Block chest = chest(480 + x, 75, 390, false);
            hero.chat.clear();
            assertTrue(shut(open(hero, chest)));
            seen.add(hero.chat.getFirst());
            int had = hero.bag.size();
            hero.chat.clear();
            open(hero, chest);
            assertEquals(had, hero.bag.size()); assertTrue(rows.getStringList("again").contains(hero.chat.getFirst().strip()), hero.said());
        }
        assertTrue(seen.size() > 30, "only " + seen.size() + " different things in 60 chests");
        assertEquals(60, hero.log().number("homes"));
        assertTrue(hero.bag.contains("vanilla:emerald*5"), "twenty-five chests are worth something: " + hero.bag);
    }
    @Test void aChestThatSomebodyFilledOpensAsUsual() {
        assertFalse(shut(open(hero, chest(480, 75, 390, false, TestItems.of(Material.APPLE, 1)))));
        assertTrue(hero.chat.isEmpty());
    }
    @Test void whateverTheFileNamesExists() {
        var rows = YamlConfiguration.loadConfiguration(new File("src/main/resources/crown/treasures.yml"));
        assertTrue(stage.warnings.isEmpty(), stage.warnings::toString);
        assertTrue(rows.getMapList("homes").size() >= 40);
        for (var row : rows.getMapList("homes")) assertTrue(String.valueOf(row.get("text")).length() <= 45, row::toString);
    }

    // ---- the map stays whole

    @Test void visitorsWalkAroundInAdventureMode() {
        hero.memory.put("GameMode", GameMode.SURVIVAL);
        stage.call(new PlayerChangedWorldEvent(hero.player, stage.world));
        assertEquals(GameMode.ADVENTURE, hero.player.getGameMode());
        World elsewhere = mock(World.class);
        when(elsewhere.getUID()).thenReturn(UUID.randomUUID());
        Location home = hero.at;
        hero.at = new Location(elsewhere, 0, 64, 0);
        stage.call(new PlayerChangedWorldEvent(hero.player, stage.world));
        assertEquals(GameMode.SURVIVAL, hero.player.getGameMode(), "and get their own mode back");
        hero.at = home;
    }
    @Test void anotherProgramCannotHandOutSurvivalMode() {
        hero.memory.put("GameMode", GameMode.SURVIVAL);
        stage.call(new PlayerGameModeChangeEvent(hero.player, GameMode.SURVIVAL, PlayerGameModeChangeEvent.Cause.PLUGIN, null));
        stage.tick(2);
        assertEquals(GameMode.ADVENTURE, hero.player.getGameMode());
    }
    @Test void onlyBuildersChangeBlocks() {
        Block stone = block(Material.STONE, 480, 73, 390, null), pot = block(Material.POTTED_POPPY, 480, 74, 390, null), door = block(Material.OAK_DOOR, 480, 74, 391, null);
        assertTrue(stage.call(new BlockBreakEvent(stone, hero.player)).isCancelled());
        assertTrue(shut(open(hero, pot)), "flowers stay in their pots"); assertFalse(shut(open(hero, door)), "doors open");
        hero.memory.put("GameMode", GameMode.CREATIVE);
        assertTrue(stage.call(new BlockBreakEvent(stone, hero.player)).isCancelled(), "creative mode alone is not enough");
        hero.allowed.add(Keeper.BUILD);
        assertFalse(stage.call(new BlockBreakEvent(stone, hero.player)).isCancelled());
        assertFalse(shut(open(hero, pot)));
    }
    @Test void explosionsLeaveTheBlocksAlone() {
        Creeper creeper = mock(Creeper.class);
        List<Block> hit = new ArrayList<>(List.of(block(Material.STONE, 480, 73, 390, null)));
        EntityExplodeEvent boom = mock(EntityExplodeEvent.class);
        when(boom.getLocation()).thenReturn(hero.at); when(boom.blockList()).thenReturn(hit); when(boom.getEntity()).thenReturn(creeper);
        stage.call(boom);
        assertTrue(hit.isEmpty()); verify(boom, never()).setCancelled(true);
    }
}
