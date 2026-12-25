package com.customrpg.gui;

import com.customrpg.balance.BalancePlayerRules;
import com.customrpg.commands.EquipmentCommand;
import com.customrpg.equipment.*;
import com.customrpg.equipment.EquipmentSlot;
import com.customrpg.listeners.EquipmentSyncListener;
import com.customrpg.testing.TestItems;
import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The screen of worn things: whatever is clicked, nothing appears, vanishes or lands where it does not belong. */
class EquipmentGUITest {
    private static final int BAG = EquipmentGUI.SIZE, RING = 21, OTHER_RING = 22, NECKLACE = 12, CHEST = 19, HAND = 20;
    @TempDir Path folder;
    private Dresser d;
    private EquipmentGUI gui;
    private final Server server = mock(Server.class);
    private Inventory open;

    @BeforeEach void open() throws Exception {
        d = new Dresser(folder, 60);
        when(d.plugin.getServer()).thenReturn(server);
        when(d.player.getLocation()).thenReturn(new Location(null, 0, 64, 0));
        when(server.createInventory(any(InventoryHolder.class), anyInt(), any(Component.class))).thenAnswer(call -> chest(call.getArgument(0), call.getArgument(1)));
        when(d.player.openInventory(any(Inventory.class))).thenAnswer(call -> { open = call.getArgument(0); return null; });
        InventoryView view = mock(InventoryView.class);
        when(view.getTopInventory()).thenAnswer(call -> open);
        when(d.player.getOpenInventory()).thenReturn(view);
        doAnswer(call -> { open = null; return null; }).when(d.player).closeInventory();
        gui = new EquipmentGUI(d.plugin, d.equipment);
        when(d.plugin.getEquipmentGUI()).thenReturn(gui); when(d.plugin.getEquipmentManager()).thenReturn(d.equipment);
        gui.openEquipmentGUI(d.player);
    }
    private static Inventory chest(InventoryHolder holder, int size) {
        ItemStack[] content = new ItemStack[size];
        Inventory made = mock(Inventory.class, withSettings().stubOnly());
        when(made.getHolder()).thenReturn(holder);
        when(made.getItem(anyInt())).thenAnswer(call -> content[call.<Integer>getArgument(0)]);
        doAnswer(call -> { content[call.<Integer>getArgument(0)] = call.getArgument(1); return null; }).when(made).setItem(anyInt(), any());
        return made;
    }
    private InventoryClickEvent click(Player who, int raw, ClickType type) {
        InventoryClickEvent event = mock(InventoryClickEvent.class);
        InventoryView view = d.player.getOpenInventory();
        when(event.getView()).thenReturn(view); when(event.getWhoClicked()).thenReturn(who); when(event.getClick()).thenReturn(type);
        when(event.getRawSlot()).thenReturn(raw);
        // The bag below a chest starts with its second row; the hotbar comes last.
        int below = raw - BAG;
        when(event.getSlot()).thenReturn(below < 0 ? raw : below < 27 ? below + 9 : below - 27);
        when(event.getHotbarButton()).thenReturn(type == ClickType.NUMBER_KEY ? 0 : -1);
        gui.onClick(event);
        return event;
    }
    private void click(int raw, ClickType type) { verify(click(d.player, raw, type)).setCancelled(true); }
    private void click(int raw) { click(raw, ClickType.LEFT); }
    private static int hotbar(int slot) { return BAG + 27 + slot; }
    private String name(int slot) { return Dresser.plain(open.getItem(slot).getItemMeta().displayName()); }
    private String lore(int slot) { return Dresser.lore(open.getItem(slot)); }
    private String said() { return d.told.getLast(); }

    @Test void aClickPutsItOnAndAnotherTakesItOff() {
        d.lay(3, "lamp_oil"); EquipmentSlot place = d.equipment.getEquipmentTemplates().get("lamp_oil").getSlot();
        int shown = EquipmentGUI.PLACES.entrySet().stream().filter(entry -> entry.getValue() == place).findFirst().orElseThrow().getKey();
        click(hotbar(3)); assertNull(d.bag[3]); assertEquals("lamp_oil", d.worn(place)); assertTrue(lore(shown).contains("左鍵脫下"));
        click(shown); assertNull(d.worn(place)); assertEquals(List.of("lamp_oil"), d.everything()); assertTrue(name(shown).contains("空"));
        assertFalse(Dresser.lore(d.bag[0]).contains("左鍵脫下"), "The picture never becomes the thing");
    }
    /** Every kind of click on every field, over and over, with a bag full of things to wear. */
    @ParameterizedTest @EnumSource(ClickType.class) void nothingAppearsOrVanishesWhateverIsClicked(ClickType type) {
        List<String> ids = new ArrayList<>(d.equipment.getEquipmentTemplates().keySet());
        Random random = new Random(13);
        Collections.shuffle(ids, random);
        for (int i = 0; i < 30; i++) d.lay(i, ids.get(i));
        d.bag[30] = TestItems.of(Material.EMERALD, 64); d.bag[31] = TestItems.of(Material.DIRT, 5);
        var before = d.everything();
        for (int round = 0; round < 400; round++) {
            int raw = round < 91 ? round - 1 : random.nextInt(-1, BAG + 36);
            if (raw == EquipmentGUI.ENHANCE) continue;
            click(raw < 0 ? -999 : raw, type);
            assertEquals(before, d.everything(), type + " on " + raw);
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack worn = d.equipment.worn(d.player, slot);
            if (worn != null && !slot.isWeapon()) assertTrue(slot.accepts(d.equipment.getEquipmentTemplates().get(EquipmentItems.id(worn)).getSlot()), slot + " holds " + EquipmentItems.id(worn));
        }
        boolean changes = type == ClickType.LEFT || type == ClickType.SHIFT_LEFT;
        assertEquals(changes || type.isRightClick() && type != ClickType.DROP, !d.told.isEmpty());
        assertEquals(List.of(), d.warnings);
    }
    @Test void aDragIsAlwaysRefused() {
        InventoryDragEvent event = mock(InventoryDragEvent.class); InventoryView view = d.player.getOpenInventory(); when(event.getView()).thenReturn(view);
        gui.onDrag(event); verify(event).setCancelled(true);
    }
    @Test void otherChestsAreLeftAlone() {
        open = chest(null, 27); InventoryClickEvent event = click(d.player, 3, ClickType.LEFT); verify(event, never()).setCancelled(anyBoolean());
        InventoryDragEvent drag = mock(InventoryDragEvent.class); InventoryView view = d.player.getOpenInventory(); when(drag.getView()).thenReturn(view); gui.onDrag(drag); verify(drag, never()).setCancelled(anyBoolean());
    }
    @Test void onlyTheOwnerAndOnlyTheLiving() {
        d.lay(0, "lamp_oil"); Player other = mock(Player.class); when(other.getUniqueId()).thenReturn(UUID.randomUUID());
        verify(click(other, hotbar(0), ClickType.LEFT)).setCancelled(true); assertEquals("lamp_oil", EquipmentItems.id(d.bag[0])); verify(other, never()).getInventory();
        when(d.player.isDead()).thenReturn(true); click(hotbar(0)); assertEquals("lamp_oil", EquipmentItems.id(d.bag[0]));
    }
    @Test void aFullBagKeepsTheRingOnTheFinger() {
        d.dress("ring_of_rings"); for (int i = 0; i < 36; i++) d.bag[i] = TestItems.of(Material.DIRT, 64);
        click(RING); assertEquals("ring_of_rings", d.worn(EquipmentSlot.RING_1)); assertTrue(said().contains("背包"), said()); assertTrue(d.dropped.isEmpty());
    }
    @Test void exchangingWorksWithAFullBag() {
        var necklaces = d.equipment.getEquipmentTemplates().values().stream().filter(data -> data.getSlot() == EquipmentSlot.NECKLACE).map(EquipmentData::getId).toList();
        d.dress(necklaces.get(0)); for (int i = 0; i < 36; i++) d.bag[i] = TestItems.of(Material.DIRT, 64); d.lay(5, necklaces.get(1));
        click(hotbar(5)); assertEquals(necklaces.get(1), d.worn(EquipmentSlot.NECKLACE)); assertEquals(necklaces.get(0), EquipmentItems.id(d.bag[5]));
    }
    @Test void theSameRingTwiceIsRefused() {
        d.dress("ring_of_rings"); d.lay(7, "ring_of_rings"); click(hotbar(7)); assertNull(d.worn(EquipmentSlot.RING_2)); assertEquals(2, d.everything().size()); assertFalse(said().isEmpty());
        assertTrue(lore(OTHER_RING).contains("一半"));
    }
    @Test void weaponsAreOnlyShown() {
        d.bag[0] = TestItems.of(Material.IRON_SWORD, 1); gui.refresh(d.player); click(HAND); click(HAND, ClickType.RIGHT);
        assertEquals(Material.IRON_SWORD, d.bag[0].getType()); assertTrue(d.told.isEmpty()); assertEquals(Material.IRON_SWORD, open.getItem(HAND).getType());
    }
    @Test void theScreenSaysWhatTheSetGivesAndWhatIsMissing() {
        d.dress("mill_helmet", "mill_boots"); gui.refresh(d.player);
        String set = lore(EquipmentGUI.SETS[0]); assertTrue(set.contains("還缺：" + d.equipment.getEquipmentTemplates().get("mill_chestplate").getName()), set); assertTrue(set.contains("4"), set);
        assertTrue(lore(CHEST).contains(d.equipment.getEquipmentTemplates().get("mill_chestplate").getName()), lore(CHEST));
        assertTrue(lore(EquipmentGUI.HEAD).contains("裝備加武器最多算 " + BalancePlayerRules.equipmentCap(d.stats.getLevel()) + " 點"), lore(EquipmentGUI.HEAD)); assertTrue(lore(EquipmentGUI.HEAD).contains("手上的武器　沒有加屬性"), lore(EquipmentGUI.HEAD)); d.dress("mill_chestplate", "mill_leggings"); gui.refresh(d.player); assertTrue(lore(EquipmentGUI.SETS[0]).contains("一件都沒少"));
    }
    @Test void enhancingIsChosenPaidAndShownHonestly() {
        d.stats.setLevel(60); d.dress("nameless_chestplate"); gui.refresh(d.player); click(EquipmentGUI.ENHANCE); assertTrue(d.told.isEmpty());
        click(CHEST, ClickType.RIGHT); assertTrue(lore(EquipmentGUI.ENHANCE).contains("0/"), lore(EquipmentGUI.ENHANCE));
        click(EquipmentGUI.ENHANCE); assertEquals(0, EquipmentItems.enhancement(d.equipment.worn(d.player, EquipmentSlot.CHESTPLATE)));
        d.bag[20] = TestItems.of(Material.EMERALD, 64); d.bag[21] = TestItems.of(Material.EMERALD, 64); d.bag[22] = TestItems.of(Material.EMERALD, 64);
        int gain = d.equipment.gain(d.player, EquipmentSlot.CHESTPLATE); gui.refresh(d.player); assertEquals(gain > 0, lore(EquipmentGUI.ENHANCE).contains("真的會多 " + gain));
        click(EquipmentGUI.ENHANCE); assertEquals(1, EquipmentItems.enhancement(d.equipment.worn(d.player, EquipmentSlot.CHESTPLATE))); assertEquals(List.of("nameless_chestplate"), d.everything());
    }
    @Test void takingOffTheChosenPieceForgetsTheChoice() {
        d.dress("nameless_chestplate"); click(CHEST, ClickType.RIGHT); click(CHEST); assertTrue(lore(EquipmentGUI.ENHANCE).contains("先用右鍵")); d.told.clear(); click(EquipmentGUI.ENHANCE); assertTrue(d.told.isEmpty());
    }
    @Test void stoppingClosesOnlyThisScreen() {
        doReturn(List.of(d.player)).when(server).getOnlinePlayers(); gui.cleanup(); assertNull(open);
        open = chest(null, 27); gui.cleanup(); assertNotNull(open);
    }

    // ---- the command, and what happens outside the screen

    @Test void theConsoleGivesToANamedPlayer() {
        var command = new EquipmentCommand(d.plugin); CommandSender console = mock(CommandSender.class); List<String> heard = new ArrayList<>();
        when(console.hasPermission(anyString())).thenReturn(true); doAnswer(call -> heard.add(Dresser.plain(call.getArgument(0)))).when(console).sendMessage(any(Component.class)); when(server.getPlayerExact("Ashi")).thenReturn(d.player);
        for (String[] args : new String[][]{{"give"}, {"give", "lamp_oil"}, {"give", "lamp_oil", "Nobody"}, {"give", "nothing", "Ashi"}}) command.onCommand(console, mock(Command.class), "equipment", args);
        assertEquals(4, heard.size()); assertEquals(List.of(), d.everything());
        command.onCommand(console, mock(Command.class), "equipment", new String[]{"give", "lamp_oil", "Ashi"}); assertEquals(List.of("lamp_oil"), d.everything());
        when(console.hasPermission(anyString())).thenReturn(false); command.onCommand(console, mock(Command.class), "equipment", new String[]{"give", "lamp_oil", "Ashi"}); assertEquals(List.of("lamp_oil"), d.everything());
    }
    @Test void fourPiecesAtOnceAreCountedOnce() {
        BukkitScheduler scheduler = mock(BukkitScheduler.class); List<Runnable> next = new ArrayList<>(); when(server.getScheduler()).thenReturn(scheduler);
        when(scheduler.runTask(any(), any(Runnable.class))).thenAnswer(call -> { next.add(call.getArgument(1)); return null; });
        var listener = new EquipmentSyncListener(d.plugin, d.equipment); PlayerArmorChangeEvent event = mock(PlayerArmorChangeEvent.class); when(event.getPlayer()).thenReturn(d.player);
        for (int i = 0; i < 4; i++) listener.armor(event);
        assertEquals(1, next.size()); next.removeFirst().run(); listener.armor(event); assertEquals(1, next.size());
        when(d.player.isOnline()).thenReturn(false); next.getFirst().run();
    }
    @Test void aRightClickWearsWhatIsInTheHand() {
        d.lay(0, "ring_of_rings"); var listener = new EquipmentSyncListener(d.plugin, d.equipment); PlayerInteractEvent event = mock(PlayerInteractEvent.class);
        when(event.getPlayer()).thenReturn(d.player); when(event.getHand()).thenReturn(org.bukkit.inventory.EquipmentSlot.HAND); when(event.getAction()).thenReturn(Action.RIGHT_CLICK_AIR); when(event.getItem()).thenAnswer(call -> d.bag[0]);
        listener.use(event); assertEquals("ring_of_rings", d.worn(EquipmentSlot.RING_1)); listener.use(event); assertEquals(List.of("ring_of_rings"), d.everything());
    }
}
