package com.customrpg.gui;

import com.customrpg.balance.InitialBalanceModel;
import com.customrpg.players.*;
import com.customrpg.testing.TestItems;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.InventoryView;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StatsGUITest {
    @TempDir Path home;
    Desk desk; StatsGUI screen;
    @BeforeEach void setup() {
        desk = new Desk(home); screen = new StatsGUI(desk.plugin);
        desk.own().setLevel(5); desk.own().setStatPoints(12);
    }
    private static int slot(Stat stat) { return StatsGUI.SLOTS.get(stat); }

    @Test void onePointTellsWhatItDoesForThisWeaponWithTheNumbersOfTheModel() {
        desk.hold(Material.IRON_SWORD); screen.open(desk.player);
        var now = CharacterSheet.of(desk.plugin, desk.player); var then = CharacterSheet.with(desk.plugin, desk.player, Stat.STRENGTH, 1);
        assertEquals(.25 * 1.025, then.hit() - now.hit(), 1e-9);
        String lore = desk.lore(slot(Stat.STRENGTH));
        assertTrue(lore.contains("武器一下　" + StatsGUI.round(now.hit(), 2) + " → " + StatsGUI.round(then.hit(), 2)) && lore.contains("技能一秒份"), lore);
        // A sword does not read books.
        assertFalse(desk.lore(slot(Stat.MAGIC)).contains("武器一下"));
        assertTrue(desk.lore(slot(Stat.VITALITY)).contains("生命　132 → 135"), desk.lore(slot(Stat.VITALITY)));
        assertTrue(desk.lore(slot(Stat.SPIRIT)).contains("魔力　88 → 90"), desk.lore(slot(Stat.SPIRIT)));
        assertTrue(desk.lore(slot(Stat.DEFENSE)).contains("減傷　0.0% → " + StatsGUI.round(InitialBalanceModel.reduction(5, 1) * 100, 1) + "%"));
        desk.hold(Material.BLAZE_ROD); screen.open(desk.player);
        assertTrue(desk.lore(slot(Stat.MAGIC)).contains("武器一下"));
        assertEquals(0, desk.own().getStrength() + desk.own().getMagic());
    }
    @Test void whatChangesNothingSaysSo() {
        desk.hold(Material.IRON_SWORD); desk.own().setStrength(90);
        screen.open(desk.player);
        assertTrue(desk.lore(slot(Stat.MAGIC)).contains("什麼都不會變"), desk.lore(slot(Stat.MAGIC)));
    }
    @Test void aPointOfVitalityIsWorthItsHealthAlsoAboveWhatTheServerDraws() {
        desk.own().setLevel(60); desk.own().setVitality(177); desk.own().setRaceVitality(18); desk.own().setBonusMaxHealth(400);
        var now = CharacterSheet.of(desk.plugin, desk.player); var then = CharacterSheet.with(desk.plugin, desk.player, Stat.VITALITY, 1);
        assertTrue(now.health() > 1024, "health " + now.health()); assertEquals(3, then.health() - now.health(), 1e-6);
        screen.open(desk.player);
        assertTrue(desk.lore(slot(Stat.VITALITY)).contains("生命"), desk.lore(slot(Stat.VITALITY)));
        assertTrue(desk.lore(StatsGUI.SUMMARY).contains("1024"), desk.lore(StatsGUI.SUMMARY));
    }
    @Test void clicksSpendOneOrFivePointsAndNeverMoreThanThereAre() {
        screen.open(desk.player);
        desk.click(slot(Stat.VITALITY)); desk.click(slot(Stat.VITALITY), ClickType.SHIFT_LEFT);
        assertEquals(6, desk.own().getVitality()); assertEquals(6, desk.own().getStatPoints());
        assertTrue(desk.name(StatsGUI.POINTS).contains("6"));
        desk.click(slot(Stat.DEFENSE), ClickType.SHIFT_LEFT); desk.click(slot(Stat.DEFENSE), ClickType.SHIFT_LEFT); desk.click(slot(Stat.DEFENSE));
        assertEquals(6, desk.own().getDefense()); assertEquals(0, desk.own().getStatPoints());
        assertTrue(desk.lore(slot(Stat.DEFENSE)).contains("沒有點數"));
        assertEquals(6, YamlConfiguration.loadConfiguration(home.resolve("data/players/" + desk.player.getUniqueId() + ".yml").toFile()).getInt("stats.defense"));
    }
    @Test void noWayOfClickingTakesAnythingOrSpendsByAccident() {
        screen.open(desk.player);
        for (ClickType type : ClickType.values()) for (int slot : new int[]{slot(Stat.MAGIC), 0, 60, -999}) {
            if (slot == slot(Stat.MAGIC) && (type == ClickType.LEFT || type == ClickType.SHIFT_LEFT)) continue;
            verify(desk.click(slot, type), description(type + " on " + slot)).setCancelled(true);
        }
        assertEquals(12, desk.own().getStatPoints());
        var drag = mock(InventoryDragEvent.class); var view = mock(InventoryView.class); when(view.getTopInventory()).thenReturn(desk.open); when(drag.getView()).thenReturn(view);
        new Window.Guard().onDrag(drag);
        verify(drag).setCancelled(true);
    }
    @Test void startingOverIsFreeOnceBelowTenAndCostsLater() {
        desk.own().setStrength(8); desk.own().setSpirit(2); desk.own().setStatPoints(2);
        screen.open(desk.player);
        assertTrue(desk.lore(StatsGUI.RESET).contains("不用錢"));
        desk.click(StatsGUI.RESET);
        assertEquals(8, desk.own().getStrength(), "one click only asks");
        desk.click(StatsGUI.RESET);
        assertEquals(0, Stat.spent(desk.own())); assertEquals(12, desk.own().getStatPoints());

        desk.own().setStrength(12); desk.own().setStatPoints(0);
        assertEquals(24, StatsGUI.price(desk.player, desk.own()));
        screen.open(desk.player);
        desk.click(StatsGUI.RESET); desk.click(StatsGUI.RESET);
        assertEquals(12, desk.own().getStrength(), "no money");
        desk.bag[0] = TestItems.of(Material.EMERALD, 30);
        desk.click(StatsGUI.RESET); desk.click(StatsGUI.RESET);
        assertEquals(12, desk.own().getStatPoints()); assertEquals(6, desk.bag[0].getAmount());
        desk.own().setStrength(150);
        assertEquals(60, StatsGUI.price(desk.player, desk.own()));
    }
    @Test void aFightIsNoTimeToThinkAboutIt() {
        desk.own().setStrength(8); desk.balance.mark(desk.player); screen.open(desk.player);
        desk.click(StatsGUI.RESET); desk.click(StatsGUI.RESET);
        assertEquals(8, desk.own().getStrength());
    }
    @Test void aClickInBetweenTakesTheQuestionBack() {
        desk.own().setStrength(8); screen.open(desk.player);
        desk.click(StatsGUI.RESET); desk.click(slot(Stat.MAGIC)); desk.click(StatsGUI.RESET);
        assertEquals(8, desk.own().getStrength());
    }
    @Test void theAdviceFollowsTheWeaponAndEndsInTheBalancedBuild() {
        desk.hold(Material.BOW); screen.open(desk.player);
        assertTrue(desk.lore(StatsGUI.ADVICE).contains("弓吃敏捷") && desk.lore(StatsGUI.ADVICE).contains("下一點：敏捷"), desk.lore(StatsGUI.ADVICE));
        var stats = new PlayerStats(); stats.setLevel(21);
        for (int point = 0; point < 60; point++) { Stat next = PointAdvice.next(stats, Stat.MAGIC); next.set(stats, next.own(stats) + 1); }
        assertEquals(36, stats.getMagic()); assertEquals(15, stats.getVitality()); assertEquals(9, stats.getDefense());
        stats.setRaceAgility(4); stats.setRaceStrength(2);
        assertEquals(Stat.AGILITY, PointAdvice.gift(stats));
    }
}
