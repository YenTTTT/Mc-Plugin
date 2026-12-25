package com.customrpg.gui;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.managers.*;
import com.customrpg.players.*;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.testing.TestMenus;
import com.customrpg.vfx.BukkitVfxService;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Choosing a branch, learning, carrying and watching, with the bundled fire tree. */
class TalentMenusTest {
    static final TalentTree FIRE = Arena.bundled(TalentBranch.FIRE);
    final PlayerTalents own = new PlayerTalents();
    final PlayerStats stats = new PlayerStats();
    final List<Runnable> scheduled = new ArrayList<>();
    CustomRPG plugin; TalentManager talents; BukkitVfxService stage; Player player; TalentTreeGUI trees; TalentMainMenuGUI menu; TestMenus screen;
    Talent spark = FIRE.talent("fire_spark"), ultimate = FIRE.talents().values().stream().filter(Talent::ultimate).findFirst().orElseThrow();
    Location stand;

    @BeforeEach void setup() {
        plugin = mock(CustomRPG.class); talents = mock(TalentManager.class); stage = mock(BukkitVfxService.class); player = mock(Player.class);
        World world = mock(World.class); stand = new Location(world, 0, 64, 0);
        Server server = mock(Server.class); BukkitScheduler scheduler = mock(BukkitScheduler.class);
        when(plugin.getServer()).thenReturn(server); when(server.getScheduler()).thenReturn(scheduler);
        when(scheduler.runTaskLater(eq(plugin), any(Runnable.class), anyLong())).thenAnswer(call -> { scheduled.add(call.getArgument(1)); return null; });
        when(plugin.getVfxService()).thenReturn(stage);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.getName()).thenReturn("Yen"); when(player.isOnline()).thenReturn(true);
        when(player.getWorld()).thenReturn(world); when(player.getLocation()).thenAnswer(call -> stand.clone());
        when(talents.getPlayerTalents(player)).thenReturn(own); when(talents.findTalent(any())).thenAnswer(call -> FIRE.talent(call.getArgument(0)));
        var manager = mock(PlayerStatsManager.class); when(plugin.getPlayerStatsManager()).thenReturn(manager); when(manager.getStats(player)).thenReturn(stats); stats.setMagic(12); stats.setSpirit(6);
        var balance = mock(CombatBalance.class); when(plugin.getCombatBalance()).thenReturn(balance); when(balance.skillSecond(eq(player), any())).thenAnswer(call -> 2 * call.<Scaling>getArgument(1).points(stats));
        when(talents.getTalentTree(any())).thenAnswer(call -> call.getArgument(0) == TalentBranch.FIRE ? FIRE : TalentTree.empty(call.getArgument(0)));
        screen = new TestMenus(player);
        trees = new TalentTreeGUI(plugin, talents); menu = new TalentMainMenuGUI(plugin, talents, trees); when(plugin.getTalentMainMenuGUI()).thenReturn(menu);
    }
    @AfterEach void close() { screen.close(); }
    private void tree(int slot, ClickType type) { trees.onInventoryClick(screen.click(player, slot, type)); }

    @Test void everyBranchHasItsPlaceInTheMenu() {
        menu.open(player);
        Set<String> names = new HashSet<>();
        for (int slot = 0; slot < 54; slot++) names.add(screen.name(slot));
        for (TalentBranch branch : TalentBranch.values()) assertTrue(names.contains("§e§l" + branch.getDisplayName()), branch.name());
    }
    @Test void learningAndCarryingWorkFromTheTree() {
        trees.open(player, TalentBranch.FIRE);
        tree(spark.slot(), ClickType.LEFT); verify(talents).upgradeTalent(player, "fire_spark");
        trees.onInventoryClick(screen.key(player, spark.slot(), 2)); verify(talents).bindSkill(player, "fire_spark", 2, false);
        trees.onInventoryClick(screen.key(player, spark.slot(), 7)); verify(talents, times(1)).bindSkill(any(), any(), anyInt(), anyBoolean());
        tree(ultimate.slot(), ClickType.RIGHT); verify(talents).bindSkill(player, ultimate.id(), -1, true);
        own.setTalentLevel("fire_spark", 1); tree(spark.slot(), ClickType.RIGHT); assertTrue(screen.title().contains(spark.name()));
        menu.onInventoryClick(screen.click(player, 50, ClickType.LEFT)); verify(talents).bindSkill(player, "fire_spark", 3, false);
    }
    @Test void pressingQShowsTheSkillAndBringsTheMenuBack() {
        when(stage.preview(player, "fire_spark")).thenReturn(30);
        trees.open(player, TalentBranch.FIRE); tree(spark.slot(), ClickType.DROP);
        assertNull(screen.open, "nothing may cover the demonstration"); verify(talents, never()).upgradeTalent(any(), any());
        scheduled.getLast().run(); assertNotNull(screen.open); assertTrue(screen.title().contains("烈焰"));
        tree(spark.slot(), ClickType.DROP); stand.add(5, 0, 0); scheduled.getLast().run(); assertNull(screen.open, "the player walked away");
    }
    @Test void theOverviewShowsTheUltimateOfABranch() {
        when(stage.preview(player, ultimate.id())).thenReturn(100);
        menu.open(player); int slot = 0; while (!screen.name(slot).contains("烈焰")) slot++;
        menu.onInventoryClick(screen.click(player, slot, ClickType.DROP)); verify(stage).preview(player, ultimate.id());
        scheduled.getLast().run(); assertTrue(screen.title().contains("流派"));
        menu.onInventoryClick(screen.click(player, slot, ClickType.LEFT)); assertTrue(screen.title().contains("烈焰"));
    }
    @Test void aVariantAndItsSkillKnowEachOther() {
        TalentTree tree = new TalentTree(TalentBranch.FIRE, 1, "BLAZE_POWDER", FIRE.signature(), Map.of("fire_spark", spark, "skip", new Talent("skip", "彈火", List.of("打中之後再跳 {hops} 個敵人。"), TalentType.PASSIVE, "",
                TalentBranch.FIRE, 1, 18, "MAGMA_CREAM", 3, List.of(new Talent.Prerequisite("fire_spark", 3)), 0, 0, new double[0], Map.of("hops", new double[]{2}), "fire_spark", com.customrpg.players.Scaling.BEST)));
        when(talents.getTalentTree(TalentBranch.FIRE)).thenReturn(tree);
        trees.open(player, TalentBranch.FIRE); assertTrue(screen.name(TalentCatalog.VARIANT_SLOT).contains("變招"));
        assertTrue(screen.lore(18).getFirst().contains("火種彈"), screen.lore(18).toString()); assertTrue(screen.lore(18).stream().anyMatch(line -> line.contains("按 Q")));
        assertTrue(screen.lore(spark.slot()).stream().anyMatch(line -> line.contains("彈火") && line.contains("還沒學")), screen.lore(spark.slot()).toString());
        assertTrue(screen.lore(spark.slot()).stream().noneMatch(line -> line.contains("再跳")));
        own.setTalentLevel("fire_spark", 3); own.setTalentLevel("skip", 1); trees.open(player, TalentBranch.FIRE);
        assertTrue(screen.lore(spark.slot()).stream().anyMatch(line -> line.replaceAll("§.", "").equals("打中之後再跳 2 個敵人。")), screen.lore(spark.slot()).toString());
        tree(TalentCatalog.VARIANT_SLOT, ClickType.LEFT); verify(talents, never()).upgradeTalent(any(), any());
        when(talents.getTalentTree(TalentBranch.FIRE)).thenReturn(TalentTree.empty(TalentBranch.FIRE)); trees.open(player, TalentBranch.FIRE); assertNull(screen.open.getItem(TalentCatalog.VARIANT_SLOT), "a tree without variants says nothing about them");
    }
    @Test void withoutAnAnimationTheMenuStaysOpen() {
        trees.open(player, TalentBranch.FIRE); Inventory before = screen.open; tree(spark.slot(), ClickType.DROP);
        assertSame(before, screen.open); assertTrue(scheduled.isEmpty());
    }
    @Test void startingOverTakesTwoClicks() {
        menu.open(player); int corner = 53; String empty = screen.name(corner); menu.onInventoryClick(screen.click(player, corner, ClickType.LEFT)); verify(talents, never()).respec(any());
        assertFalse(empty.contains("重新分配"), "nothing to give back yet");
        own.learn("fire_spark"); when(talents.respecPrice(player)).thenReturn(7); menu.open(player);
        assertTrue(screen.lore(corner).stream().anyMatch(line -> line.contains("7 顆綠寶石"))); menu.onInventoryClick(screen.click(player, corner, ClickType.LEFT));
        verify(talents, never()).respec(any()); assertTrue(screen.name(corner).contains("確定")); menu.onInventoryClick(screen.click(player, corner, ClickType.LEFT)); verify(talents).respec(player);
        assertFalse(screen.name(corner).contains("確定"));
        menu.onInventoryClick(screen.click(player, corner, ClickType.LEFT)); menu.open(player); menu.onInventoryClick(screen.click(player, corner, ClickType.LEFT)); verify(talents, times(1)).respec(player);
    }
    @Test void iconsCanNeverBeTaken() {
        trees.open(player, TalentBranch.FIRE);
        for (ClickType type : ClickType.values()) { var event = screen.click(player, 60, type); trees.onInventoryClick(event); verify(event).setCancelled(true); }
        var drag = mock(InventoryDragEvent.class); var view = player.getOpenInventory(); when(drag.getWhoClicked()).thenReturn(player); when(drag.getView()).thenReturn(view);
        trees.onDrag(drag); verify(drag).setCancelled(true);
        var close = mock(InventoryCloseEvent.class); when(close.getPlayer()).thenReturn(player); when(close.getInventory()).thenReturn(screen.open); trees.onClose(close);
        var chest = screen.click(player, 3, ClickType.LEFT); trees.onInventoryClick(chest); verify(chest, never()).setCancelled(anyBoolean());
    }
    @Test void textsShowWhatTheNextPointBuys() {
        List<String> first = TalentLore.describe(spark, 0, null), second = TalentLore.describe(spark, 1, null), last = TalentLore.describe(spark, 3, null);
        assertTrue(first.stream().anyMatch(line -> line.contains("50%")) && first.stream().noneMatch(line -> line.contains("→")), first.toString());
        assertTrue(second.stream().anyMatch(line -> line.contains("50%") && line.contains("58%")), second.toString());
        assertTrue(last.stream().anyMatch(line -> line.contains("66%")) && last.stream().noneMatch(line -> line.contains("→")), last.toString());
        for (Talent talent : FIRE.talents().values()) for (int rank = 0; rank <= talent.maxRank(); rank++)
            for (SkillSheet reader : new SkillSheet[]{null, SkillSheet.of(plugin, player)}) for (String line : TalentLore.describe(talent, rank, reader)) assertFalse(line.contains("{"), talent.id() + ": " + line);
    }
    @Test void thePageSaysHowMuchASkillHurtsAndWhichAttributesCount() {
        own.setTalentLevel("fire_spark", 1); trees.open(player, TalentBranch.FIRE);
        // 100% is 24 for twelve points of magic, and 36 where the six of spirit are added.
        String page = plain(spark.slot()); assertTrue(page.contains("全部打中 12 → 14 傷害　威力 50% → 58%"), page); assertTrue(page.contains("看最高的屬性，你是魔法 12 點"), page);
        assertEquals(Scaling.of(Stat.MAGIC, Stat.SPIRIT), ultimate.scaling()); page = plain(ultimate.slot());
        assertTrue(page.contains("全部打中 " + Math.round(36 * ultimate.power(1)) + " 傷害"), page); assertTrue(page.contains("看魔法＋精神，你有 18 點"), page);
        assertTrue(plain(TalentCatalog.PLAYER_SLOT).contains("你的技能 100% 是 24 傷害"), plain(TalentCatalog.PLAYER_SLOT));
        stats.setStrength(40); trees.open(player, TalentBranch.FIRE); page = plain(ultimate.slot()); assertTrue(page.contains("看魔法＋精神，你的力量 40 點比較高，用它"), page);
    }
    private String plain(int slot) { return String.join("\n", screen.lore(slot)).replaceAll("§.", ""); }
    @Test void aboutHalfOfTheSkillsMixAndEveryUltimateDoes() {
        int mixed = 0, all = 0; Map<Stat, Integer> used = new EnumMap<>(Stat.class);
        for (TalentBranch branch : TalentBranch.values()) {
            int here = 0, skills = 0; Set<Scaling> ways = new HashSet<>();
            for (Talent talent : Arena.bundled(branch).talents().values()) {
                if (!talent.type().castable() || talent.power(1) <= 0) { assertEquals(Scaling.BEST, talent.scaling(), talent.id() + " deals nothing"); continue; }
                skills++; if (talent.scaling().mixed().isEmpty()) { assertFalse(talent.ultimate(), talent.id()); continue; }
                here++; ways.add(talent.scaling()); talent.scaling().mixed().forEach(stat -> used.merge(stat, 1, Integer::sum));
            }
            assertTrue(here >= 5 && here < skills - 2, branch + " mixes " + here + " of " + skills); assertTrue(ways.size() >= 3, branch + " always mixes the same: " + ways); mixed += here; all += skills;
        }
        assertTrue(mixed > all * .4 && mixed < all * .6, mixed + " of " + all); assertEquals(EnumSet.allOf(Stat.class), used.keySet()); assertTrue(used.values().stream().allMatch(times -> times >= 10), used.toString());
    }
}
