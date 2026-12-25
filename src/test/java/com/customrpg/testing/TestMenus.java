package com.customrpg.testing;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.mockito.MockedStatic;

import java.util.*;

import static org.mockito.Mockito.*;

/** Chest menus without a server: inventories that remember their icons, and clicks on them. Close it after the test. */
public final class TestMenus implements AutoCloseable {
    private final MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
    private final Map<Inventory, String> titles = new IdentityHashMap<>();
    /** What the player looks at now. Null after closing. */
    public Inventory open;

    public TestMenus(Player player) {
        bukkit.when(() -> Bukkit.createInventory(any(), anyInt(), anyString())).thenAnswer(call -> inventory(call.getArgument(1), call.getArgument(2)));
        when(player.openInventory(any(Inventory.class))).thenAnswer(call -> { open = call.getArgument(0); return null; });
        doAnswer(call -> { open = null; return null; }).when(player).closeInventory();
        InventoryView view = mock(InventoryView.class);
        when(view.getType()).thenAnswer(call -> open == null ? InventoryType.CRAFTING : InventoryType.CHEST);
        when(view.getTopInventory()).thenAnswer(call -> open);
        when(player.getOpenInventory()).thenReturn(view);
    }
    private Inventory inventory(int size, String title) {
        ItemStack[] content = new ItemStack[size];
        Inventory made = mock(Inventory.class, withSettings().stubOnly());
        when(made.getSize()).thenReturn(size);
        when(made.getItem(anyInt())).thenAnswer(call -> content[call.<Integer>getArgument(0)]);
        doAnswer(call -> { content[call.<Integer>getArgument(0)] = call.getArgument(1); return null; }).when(made).setItem(anyInt(), any());
        titles.put(made, title);
        return made;
    }
    public String title() { return titles.get(open); }
    public String name(int slot) { return open.getItem(slot).getItemMeta().getDisplayName(); }
    public List<String> lore(int slot) { return open.getItem(slot).getItemMeta().getLore(); }
    /** A click on the open menu, ready to be handed to its listener. */
    public InventoryClickEvent click(Player player, int slot, ClickType type) {
        InventoryClickEvent event = mock(InventoryClickEvent.class);
        InventoryView view = player.getOpenInventory();
        when(event.getWhoClicked()).thenReturn(player); when(event.getView()).thenReturn(view); when(event.getRawSlot()).thenReturn(slot);
        when(event.getClick()).thenReturn(type); when(event.isLeftClick()).thenReturn(type.isLeftClick()); when(event.isRightClick()).thenReturn(type.isRightClick()); when(event.isShiftClick()).thenReturn(type.isShiftClick());
        when(event.getHotbarButton()).thenReturn(-1);
        return event;
    }
    /** The same with a number key, 0 to 8. */
    public InventoryClickEvent key(Player player, int slot, int button) {
        InventoryClickEvent event = click(player, slot, ClickType.NUMBER_KEY);
        when(event.getHotbarButton()).thenReturn(button);
        return event;
    }
    @Override public void close() { bukkit.close(); }
}
