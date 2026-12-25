package com.customrpg.gui;

import com.customrpg.CustomRPG;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;

import java.util.*;
import java.util.function.Consumer;

/** A chest window of buttons. Nothing can be taken out of it or put into it, {@link Guard} sees to that. */
public final class Window implements InventoryHolder {
    private final CustomRPG plugin;
    private final Inventory inventory;
    private final Map<Integer, Consumer<ClickType>> buttons = new HashMap<>();

    public Window(CustomRPG plugin, int size, String title) {
        this.plugin = plugin;
        inventory = plugin.getServer().createInventory(this, size, Component.text(title));
        ItemStack filler = icon("black_stained_glass_pane", " ", NamedTextColor.GRAY, List.of());
        for (int slot = 0; slot < size; slot++) inventory.setItem(slot, filler);
    }
    @Override public Inventory getInventory() { return inventory; }
    public void open(Player player) { player.openInventory(inventory); }
    /** Only plain clicks and shift-clicks press a button; number keys, drops and the offhand key do nothing. */
    public void put(int slot, ItemStack item, Consumer<ClickType> action) {
        inventory.setItem(slot, item);
        if (action == null) buttons.remove(slot); else buttons.put(slot, action);
    }
    public ItemStack icon(String type, String name, TextColor color, List<Component> lore) {
        ItemStack item = plugin.getItemRefs().create("vanilla:" + type, 1);
        item.editMeta(meta -> {
            meta.displayName(Component.text(name, color).decoration(TextDecoration.ITALIC, false));
            meta.lore(lore.stream().map(line -> line.decoration(TextDecoration.ITALIC, false)).toList());
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        });
        return item;
    }
    public static Component grey(String text) { return Component.text(text, NamedTextColor.GRAY); }
    public static Component white(String text) { return Component.text(text, NamedTextColor.WHITE); }
    public static Component hint(String text) { return Component.text(text, NamedTextColor.YELLOW); }
    public static void shine(ItemStack item) { item.editMeta(meta -> meta.setEnchantmentGlintOverride(true)); }

    /** One listener for all windows. */
    public static final class Guard implements Listener {
        private static final Set<ClickType> PRESSES = EnumSet.of(ClickType.LEFT, ClickType.RIGHT, ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT);
        @EventHandler public void onClick(InventoryClickEvent event) {
            if (!(event.getView().getTopInventory().getHolder() instanceof Window window)) return;
            event.setCancelled(true);
            var button = window.buttons.get(event.getRawSlot());
            if (button != null && PRESSES.contains(event.getClick())) button.accept(event.getClick());
        }
        @EventHandler public void onDrag(InventoryDragEvent event) { if (event.getView().getTopInventory().getHolder() instanceof Window) event.setCancelled(true); }
        /** Without the plugin nobody would guard the items any more. */
        public static void closeAll(Collection<? extends Player> players) {
            for (Player player : players) if (player.getOpenInventory().getTopInventory().getHolder() instanceof Window) player.closeInventory();
        }
    }
}
