package com.customrpg.gui;

import com.customrpg.CustomRPG;
import com.customrpg.managers.PlayerStatsManager;
import com.customrpg.players.PlayerStats;
import com.customrpg.races.*;
import com.customrpg.talents.TalentCatalog;
import com.customrpg.testing.TestMenus;
import com.customrpg.vfx.BukkitVfxService;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.*;
import org.junit.jupiter.api.*;

import java.io.File;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Looking at the twelve peoples and choosing one of them. */
class RaceGUITest {
    final CustomRPG plugin = mock(CustomRPG.class);
    final RaceManager races = mock(RaceManager.class);
    final BukkitVfxService stage = mock(BukkitVfxService.class);
    final TalentTreeGUI trees = mock(TalentTreeGUI.class);
    final Player player = mock(Player.class);
    final Map<String, RaceData> all = new LinkedHashMap<>();
    String own;
    RaceGUI gui; TestMenus screen;

    @BeforeEach void setup() {
        var file = YamlConfiguration.loadConfiguration(new File("src/main/resources/config/races.yml")).getConfigurationSection("races");
        for (String id : file.getKeys(false)) {
            var race = file.getConfigurationSection(id);
            all.put(id, new RaceData.Builder(id).displayName(race.getString("name")).description(race.getString("description")).home(race.getString("home")).icon(race.getString("icon"))
                    .skill(TalentCatalog.skill(id, race.getConfigurationSection("skill"))).build());
        }
        when(races.getAllRaces()).thenReturn(List.copyOf(all.values())); when(races.getRaceData(any())).thenAnswer(i -> all.get(i.<String>getArgument(0)));
        when(races.isPlayerDataAvailable(player)).thenReturn(true); when(races.getLastError()).thenReturn("");
        when(races.getPlayerRaceId(player)).thenAnswer(i -> own); when(races.hasRace(player)).thenAnswer(i -> own != null); when(races.getPlayerRaceData(player)).thenAnswer(i -> all.get(own));
        when(races.choosePlayerRace(eq(player), any())).thenAnswer(i -> { own = i.getArgument(1); return true; });
        var stats = mock(PlayerStatsManager.class); var state = new PlayerStats(); when(stats.getStats(player)).thenReturn(state); when(plugin.getPlayerStatsManager()).thenReturn(stats);
        when(plugin.getVfxService()).thenReturn(stage); when(plugin.getTalentTreeGUI()).thenReturn(trees); when(plugin.getRacialSkillManager()).thenReturn(mock(RacialSkillManager.class));
        when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.getLocation()).thenReturn(new Location(mock(World.class), 0, 64, 0));
        screen = new TestMenus(player); gui = new RaceGUI(plugin, races);
    }
    @AfterEach void close() { screen.close(); }
    private void click(int slot, ClickType type) { gui.onInventoryClick(screen.click(player, slot, type)); }
    private int slot(String name) { for (int slot = 0; slot < 54; slot++) if (screen.name(slot).contains(name)) return slot; return fail("nothing called " + name); }

    @Test void everyPeopleIsListedWithItsAlliance() {
        gui.open(player);
        for (RaceData race : all.values()) {
            int slot = slot(ChatColor.stripColor(race.getDisplayName())); String alliance = race.getHome().substring(race.getHome().indexOf('・') + 1);
            assertTrue(screen.name(slot - slot % 9 + 1).contains(alliance), race.getId());
        }
    }
    @Test void aPageTellsTheTruthAboutTheSkill() {
        gui.open(player); click(slot("龍裔"), ClickType.LEFT);
        assertTrue(screen.title().contains("龍裔")); assertTrue(screen.name(RaceGUI.SKILL).contains("龍翼覺醒"));
        List<String> lore = screen.lore(RaceGUI.SKILL).stream().map(ChatColor::stripColor).toList();
        for (String part : List.of("12 秒", "60 秒", "數字鍵 5")) assertTrue(lore.stream().anyMatch(line -> line.contains(part)), part + " in " + lore);
        assertTrue(screen.lore(4).stream().anyMatch(line -> line.contains("赤焰同盟")));
        click(RaceGUI.BACK, ClickType.LEFT); assertTrue(screen.title().contains("哪一族"));
    }
    @Test void choosingTakesTwoClicksAndHappensOnce() {
        gui.openRace(player, "elf"); click(RaceGUI.CHOOSE, ClickType.LEFT); verify(races, never()).choosePlayerRace(any(), any()); assertTrue(screen.name(RaceGUI.CHOOSE).contains("確定"));
        click(RaceGUI.CHOOSE, ClickType.LEFT); verify(races).choosePlayerRace(player, "elf"); assertNull(screen.open);
        gui.openRace(player, "elf"); assertTrue(screen.name(RaceGUI.CHOOSE).contains("就是你")); click(RaceGUI.CHOOSE, ClickType.LEFT); click(RaceGUI.CHOOSE, ClickType.LEFT);
        gui.openRace(player, "orc"); assertTrue(screen.name(RaceGUI.CHOOSE).contains("已經有")); click(RaceGUI.CHOOSE, ClickType.LEFT); click(RaceGUI.CHOOSE, ClickType.LEFT);
        verify(races, times(1)).choosePlayerRace(any(), any());
    }
    @Test void aPedestalWithoutARaceOpensNothing() { gui.openRace(player, "spare_1"); assertNull(screen.open); }
    @Test void pressingQShowsTheSkill() {
        when(stage.preview(eq(player), eq("orc"), any())).thenReturn(80); gui.openRace(player, "orc"); click(RaceGUI.SKILL, ClickType.DROP);
        verify(trees).demonstrate(eq(player), eq("狂戰怒吼"), eq(80), any(Runnable.class));
    }
    @Test void iconsStayInTheMenu() {
        gui.open(player);
        for (ClickType type : ClickType.values()) { var event = screen.click(player, 60, type); gui.onInventoryClick(event); verify(event).setCancelled(true); }
        var drag = mock(InventoryDragEvent.class); var view = player.getOpenInventory(); when(drag.getWhoClicked()).thenReturn(player); when(drag.getView()).thenReturn(view); gui.onDrag(drag); verify(drag).setCancelled(true);
        var old = mock(InventoryCloseEvent.class); when(old.getPlayer()).thenReturn(player); when(old.getInventory()).thenReturn(mock(org.bukkit.inventory.Inventory.class)); gui.onClose(old);
        var still = screen.click(player, 3, ClickType.LEFT); gui.onInventoryClick(still); verify(still).setCancelled(true);
        var close = mock(InventoryCloseEvent.class); when(close.getPlayer()).thenReturn(player); when(close.getInventory()).thenReturn(screen.open); gui.onClose(close);
        var chest = screen.click(player, 3, ClickType.LEFT); gui.onInventoryClick(chest); verify(chest, never()).setCancelled(anyBoolean());
    }
    @Test void weaponsHaveNamesInWords() { for (String category : List.of("SWORD", "FIREARM", "TWO_HAND_STAFF")) assertNotEquals(category, RaceGUI.weaponName(category)); }
}
