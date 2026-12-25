package com.customrpg.gui;

import com.customrpg.commands.MenuCommand;
import com.customrpg.hud.Sidebar;
import com.customrpg.listeners.DamageNumbers;
import com.customrpg.managers.SkillBarManager;
import com.customrpg.party.PartyService;
import com.customrpg.races.RaceManager;
import com.customrpg.testing.TestItems;
import com.customrpg.vfx.BukkitVfxService;
import com.customrpg.vfx.VfxRuntime.Quality;
import com.customrpg.worldevent.Wallets;
import com.customrpg.worldevent.WorldEventManager;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MenuGUITest {
    @TempDir Path home;
    Desk desk; MenuGUI menu;
    final Map<String, PluginCommand> commands = new HashMap<>();
    final BukkitVfxService stage = mock(BukkitVfxService.class);
    final WorldEventManager events = mock(WorldEventManager.class);
    final String coin = Wallets.NAMES.keySet().iterator().next();
    Quality quality = Quality.MEDIUM;

    @BeforeEach void setup() {
        desk = new Desk(home); menu = new MenuGUI(desk.plugin);
        var plugin = desk.plugin;
        when(plugin.getCommand(anyString())).thenAnswer(call -> commands.get(call.<String>getArgument(0)));
        for (String name : List.of("stats", "talent", "race", "equipment", "quest", "party", "rpgcraft", "events", "skillbar", "rpg", "mmorpg", "crown", "custommob", "weapon", "protectarea", "mana", "rpgvfx")) command(name, mock(CommandExecutor.class));
        when(plugin.getVfxService()).thenReturn(stage); when(stage.quality(desk.player)).thenAnswer(call -> quality);
        doAnswer(call -> { quality = call.getArgument(1); return null; }).when(stage).quality(eq(desk.player), any());
        var numbers = new DamageNumbers(plugin); when(plugin.getDamageNumbers()).thenReturn(numbers);
        when(plugin.getSkillBarManager()).thenReturn(new SkillBarManager());
        var panel = mock(Sidebar.class); when(plugin.getSidebar()).thenReturn(panel);
        var races = mock(RaceManager.class); when(plugin.getRaceManager()).thenReturn(races);
        var parties = new PartyService(plugin); when(plugin.getParties()).thenReturn(parties);
        when(plugin.getWorldEventManager()).thenReturn(events); when(events.running()).thenReturn(List.of()); when(events.balance(desk.player)).thenReturn(Map.of(coin, 3L));
    }
    private void command(String name, CommandExecutor executor) {
        var command = mock(PluginCommand.class); when(command.getExecutor()).thenReturn(executor); when(command.testPermissionSilent(any())).thenReturn(true);
        commands.put(name, command);
    }
    private boolean empty(int slot) { return desk.item(slot).getType() == Material.BLACK_STAINED_GLASS_PANE; }

    @Test void everyEntryTellsHowThingsStandAndNothingIsLeftOver() {
        desk.own().setLevel(20); desk.own().setStatPoints(4);
        desk.bag[0] = TestItems.of(Material.EMERALD, 7);
        menu.open(desk.player);
        assertTrue(desk.lore(MenuGUI.STATS).contains("4 點沒分配"), desk.lore(MenuGUI.STATS)); assertTrue(desk.lore(MenuGUI.RACE).contains("還沒選"), desk.lore(MenuGUI.RACE));
        assertTrue(desk.lore(MenuGUI.EQUIPMENT).contains("第 3 階，下一階要 28 級"), desk.lore(MenuGUI.EQUIPMENT)); assertTrue(desk.lore(MenuGUI.PARTY).contains("自己一個人"), desk.lore(MenuGUI.PARTY)); assertTrue(desk.lore(MenuGUI.CRAFTING).contains("7 顆"), desk.lore(MenuGUI.CRAFTING));
        assertTrue(desk.lore(MenuGUI.QUEST).contains("沒有故事"), desk.lore(MenuGUI.QUEST)); assertTrue(desk.lore(MenuGUI.FACE).contains("20 級"), desk.lore(MenuGUI.FACE)); assertTrue(desk.lore(MenuGUI.EVENTS).contains(Wallets.NAMES.get(coin) + " ×3"), desk.lore(MenuGUI.EVENTS));
        for (int slot = 0; slot < desk.size(); slot++) assertFalse((desk.name(slot) + desk.lore(slot)).matches("(?s).*(null|setmob|§|=).*"), desk.name(slot) + desk.lore(slot));
    }
    @Test void clicksRunTheCommandBehindTheEntry() {
        for (var entry : Map.of(MenuGUI.STATS, "stats", MenuGUI.TALENT, "talent", MenuGUI.RACE, "race", MenuGUI.EQUIPMENT, "equipment", MenuGUI.QUEST, "quest", MenuGUI.PARTY, "party", MenuGUI.CRAFTING, "rpgcraft", MenuGUI.EVENTS, "events").entrySet()) {
            menu.open(desk.player);
            verify(desk.click(entry.getKey())).setCancelled(true);
            assertEquals(entry.getValue(), desk.ran.getLast());
        }
        menu.open(desk.player); desk.click(MenuGUI.EVENTS, ClickType.RIGHT);
        assertEquals("events shop", desk.ran.getLast());
    }
    @Test void whatHasNobodyBehindItIsNotShown() {
        command("party", desk.plugin); commands.remove("rpgcraft");
        menu.open(desk.player);
        assertTrue(empty(MenuGUI.PARTY)); assertTrue(empty(MenuGUI.CRAFTING)); assertFalse(empty(MenuGUI.RACE));
        desk.click(MenuGUI.PARTY); assertTrue(desk.ran.isEmpty());
    }
    @Test void helpBelongsToTheStoryWorld() {
        menu.open(desk.player); assertTrue(empty(MenuGUI.HELP));
        var crown = mock(com.customrpg.crown.CrownModule.class, RETURNS_DEEP_STUBS); when(desk.plugin.getCrownModule()).thenReturn(crown);
        when(crown.running()).thenReturn(true); when(crown.world().is(any())).thenReturn(true); when(crown.quests().step(desk.player)).thenReturn(null);
        menu.open(desk.player); desk.click(MenuGUI.HELP);
        assertEquals("quest help", desk.ran.getLast());
    }
    @Test void toolsAreForAdministratorsOnly() {
        when(desk.player.hasPermission(anyString())).thenReturn(false);
        menu.open(desk.player);
        assertTrue(empty(MenuGUI.ADMIN));
        when(desk.player.hasPermission(anyString())).thenReturn(true);
        menu.open(desk.player); desk.click(MenuGUI.ADMIN); desk.click(9);
        assertEquals("rpg help", desk.ran.getLast());
    }
    @Test void settingsSwitchInPlace() {
        menu.open(desk.player); desk.click(MenuGUI.SETTINGS);
        assertEquals("特效：中", desk.name(MenuGUI.QUALITY)); desk.click(MenuGUI.QUALITY); assertEquals("特效：高", desk.name(MenuGUI.QUALITY)); desk.click(MenuGUI.QUALITY); assertEquals(Quality.LOW, quality);
        assertEquals("傷害數字：開", desk.name(MenuGUI.NUMBERS)); desk.click(MenuGUI.NUMBERS); assertEquals("傷害數字：關", desk.name(MenuGUI.NUMBERS));
        desk.click(MenuGUI.PANEL); verify(desk.plugin.getSidebar()).hide(desk.player, true);
        desk.click(MenuGUI.BACK); assertEquals(45, desk.size());
    }
    @Test void theMusicIsSwitchedInTheStoryWorld() {
        var crown = mock(com.customrpg.crown.CrownModule.class, RETURNS_DEEP_STUBS); when(desk.plugin.getCrownModule()).thenReturn(crown);
        when(crown.running()).thenReturn(true); when(crown.world().is(any())).thenReturn(true); when(crown.quests().step(desk.player)).thenReturn(null);
        var music = new com.customrpg.crown.music.Music(desk.plugin, crown); when(crown.music()).thenReturn(music);
        command("music", mock(CommandExecutor.class));
        menu.open(desk.player); desk.click(MenuGUI.SETTINGS);
        assertEquals("配樂：開", desk.name(MenuGUI.MUSIC)); desk.click(MenuGUI.MUSIC); assertEquals("配樂：關", desk.name(MenuGUI.MUSIC)); assertFalse(music.on(desk.player));
        desk.click(MenuGUI.MUSIC); assertTrue(music.on(desk.player));
    }
    @Test void theCompassIsHandedOutOnceAndOpensTheMenu() {
        var command = new MenuCommand(desk.plugin, menu);
        var refs = desk.plugin.getItemRefs();
        doAnswer(call -> { desk.bag[3] = call.getArgument(1); return null; }).when(refs).give(any(), any(ItemStack.class));
        for (int i = 0; i < 2; i++) command.onCommand(desk.player, mock(Command.class), "menu", new String[]{"item"});
        verify(refs, times(1)).give(any(), any(ItemStack.class));
        var event = mock(PlayerInteractEvent.class); when(event.getHand()).thenReturn(EquipmentSlot.HAND); when(event.getAction()).thenReturn(Action.RIGHT_CLICK_AIR);
        when(event.getItem()).thenReturn(desk.bag[3]); when(event.getPlayer()).thenReturn(desk.player);
        command.onClick(event);
        verify(event).setCancelled(true); assertNotNull(desk.open);
    }
}
