package com.customrpg.gui;

import com.customrpg.balance.InitialBalanceModel;
import com.customrpg.items.weapon.*;
import com.customrpg.listeners.DamageNumbers;
import com.customrpg.managers.WeaponManager.*;
import com.customrpg.players.*;
import com.customrpg.talents.*;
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
        assertTrue(lore.contains("武器一下　" + StatsGUI.round(now.hit(), 2) + " → " + StatsGUI.round(then.hit(), 2)) && lore.contains("技能 100%"), lore);
        // A sword does not read books.
        assertFalse(desk.lore(slot(Stat.MAGIC)).contains("武器一下"));
        assertTrue(desk.lore(slot(Stat.VITALITY)).contains("生命　132 → 135"), desk.lore(slot(Stat.VITALITY)));
        assertTrue(desk.lore(slot(Stat.SPIRIT)).contains("魔力　88 → 90"), desk.lore(slot(Stat.SPIRIT)));
        assertTrue(desk.lore(slot(Stat.DEFENSE)).contains("減傷　0.0% → " + StatsGUI.round(InitialBalanceModel.reduction(5, 1) * 100, 1) + "%"));
        desk.hold(Material.BLAZE_ROD); screen.open(desk.player);
        assertTrue(desk.lore(slot(Stat.MAGIC)).contains("武器一下"));
        assertEquals(0, desk.own().getStrength() + desk.own().getMagic());
    }
    /** A staff for level 1 that gives magic and spirit, with a skill that has two parts. */
    private WeaponData staff(int level) {
        var both = Scaling.of(Stat.MAGIC, Stat.SPIRIT);
        var art = new WeaponArt("light_lamp", skill("light_lamp", "點燈", .8, both), skill("light_lamp_again", "調亮", .4, both));
        WeaponData staff = new WeaponData("star_staff", "點燈杖", Material.BLAZE_ROD, java.util.List.of(), level, WeaponRarity.COMMON, WeaponCategory.STAFF, WeaponTheme.PLAIN, null, art, null, false).giving(java.util.List.of(Stat.MAGIC, Stat.SPIRIT));
        boolean light = level <= desk.own().getLevel(); when(desk.weapons.weapon(any())).thenReturn(staff); when(desk.weapons.held(desk.player)).thenReturn(light ? staff : null);
        desk.hold(Material.BLAZE_ROD); return staff;
    }
    private static Talent skill(String id, String name, double power, Scaling scaling) {
        return new Talent(id, name, java.util.List.of(name), TalentType.ACTIVE, "", null, 1, 0, "STONE", 0, java.util.List.of(), 5, 5, new double[]{power}, java.util.Map.of(), "", scaling);
    }
    @Test void theWeaponInHandShowsWhatItGivesAndWhatItsArtReallyDeals() {
        staff(1); desk.own().setEquipmentMagic(3); desk.own().setEquipmentSpirit(2); screen.open(desk.player);
        String lore = desk.lore(StatsGUI.WEAPON); assertEquals("點燈杖", desk.name(StatsGUI.WEAPON)); assertTrue(lore.contains("魔法 +3　精神 +2"), lore);
        double whole = desk.balance.skillSecond(desk.player, Scaling.of(Stat.MAGIC, Stat.SPIRIT));
        assertTrue(lore.contains("絕招・點燈") && lore.contains("全部打中 " + DamageNumbers.format(.8 * whole) + " 傷害"), lore); assertTrue(lore.contains("接招・調亮　全部打中 " + DamageNumbers.format(.4 * whole)), lore);
        assertTrue(lore.contains("看魔法＋精神，你有 5 點"), lore);
        lore = desk.lore(slot(Stat.MAGIC)); assertTrue(lore.contains("裝備 +3\n裝備裡的 3 點來自手上的武器"), lore); assertTrue(lore.contains("這些招式會把它算進去：點燈"), lore); assertFalse(desk.lore(slot(Stat.STRENGTH)).contains("算進去"));
    }
    @Test void aWeaponThatIsTooHeavyPromisesNothing() {
        staff(20); screen.open(desk.player); String lore = desk.lore(StatsGUI.WEAPON); assertTrue(lore.contains("要到 20 級"), lore); assertFalse(lore.contains("+") || lore.contains("絕招・"), lore);
        when(desk.weapons.weapon(any())).thenReturn(null); screen.open(desk.player); assertTrue(desk.lore(StatsGUI.WEAPON).contains("沒有名字"), desk.lore(StatsGUI.WEAPON));
    }
    @Test void anAttributeNamesTheSkillsThatAddIt() {
        for (int i = 1; i <= 5; i++) { String id = "mix_" + i; desk.learned.setTalentLevel(id, 1); Talent mix = skill(id, "混" + i, 1, i < 5 ? Scaling.of(Stat.STRENGTH, Stat.VITALITY) : Scaling.BEST); when(desk.talents.findTalent(id)).thenReturn(mix); }
        screen.open(desk.player); String lore = desk.lore(slot(Stat.VITALITY)); assertTrue(lore.contains("等 4 招") && lore.chars().filter(c -> c == '混').count() == 3, lore); assertFalse(desk.lore(slot(Stat.DEFENSE)).contains("算進去"));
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
