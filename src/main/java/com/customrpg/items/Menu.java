package com.customrpg.items;

import com.customrpg.CustomRPG;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;

import java.util.*;
import java.util.function.Consumer;

/**
 * A chest full of buttons. Nothing in it is real: no click of any kind moves an item while it is open, in either
 * half of the window. Buttons answer plain and shift clicks only, one tick later, if the player still looks at it.
 */
public abstract class Menu implements InventoryHolder {
    public static final TextColor GOLD = TextColor.color(0xE8B84B), GOOD = TextColor.color(0x7FD77F), BAD = TextColor.color(0xF07070), HINT = NamedTextColor.GRAY;
    protected final CustomRPG plugin;
    protected final Player player;
    private final Inventory inventory;
    private final Map<Integer, Consumer<Boolean>> buttons = new HashMap<>();

    protected Menu(CustomRPG plugin, Player player, int rows, String title) {
        this.plugin = plugin; this.player = player;
        inventory = plugin.getServer().createInventory(this, rows * 9, Component.text(title));
    }
    @Override public final Inventory getInventory() { return inventory; }
    /** Puts every button where it belongs. Called anew after each click. */
    protected abstract void draw();

    public final void open() { refresh(); player.openInventory(inventory); }
    protected final void refresh() { inventory.clear(); buttons.clear(); draw(); }
    protected final void icon(int slot, ItemStack item) { inventory.setItem(slot, item); }
    /** @param action is told whether shift was held */
    protected final void button(int slot, ItemStack item, Consumer<Boolean> action) { icon(slot, item); buttons.put(slot, action); }

    /** A plain picture with a name and grey lines. */
    protected static ItemStack picture(Material look, Component name, List<Component> lines) {
        ItemStack item = new ItemStack(look);
        item.editMeta(meta -> {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            meta.lore(lines.stream().map(line -> line.decoration(TextDecoration.ITALIC, false)).toList());
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        });
        return item;
    }
    protected static ItemStack picture(Material look, String name, TextColor color, String... lines) {
        return picture(look, Component.text(name, color), Arrays.stream(lines).map(line -> (Component) Component.text(line, HINT)).toList());
    }
    /** The item itself with a few more lines under its own. */
    protected static ItemStack noted(ItemStack item, List<Component> lines) {
        ItemStack copy = item.clone();
        copy.editMeta(meta -> {
            List<Component> lore = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
            lore.add(Component.empty());
            for (Component line : lines) lore.add(line.decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
        });
        return copy;
    }
    protected final void say(String text, TextColor color) { player.sendMessage(Component.text(text, color)); }
    protected final void sound(String id, float pitch) { player.playSound(player.getLocation(), id, .7f, pitch); }
    protected final void refuse(String text) { say(text, BAD); sound("block.note_block.bass", .7f); }

    private void click(int slot, boolean shift) {
        if (!buttons.containsKey(slot)) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            var action = buttons.get(slot);
            if (action == null || !player.isOnline() || player.isDead() || player.getOpenInventory().getTopInventory().getHolder() != this) return;
            action.accept(shift);
            if (player.getOpenInventory().getTopInventory().getHolder() == this) refresh();
        });
    }
    public static final class Clicks implements Listener {
        @EventHandler(priority = EventPriority.LOWEST) public void onClick(InventoryClickEvent event) {
            if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
            event.setCancelled(true);
            boolean plain = switch (event.getClick()) { case LEFT, RIGHT, SHIFT_LEFT, SHIFT_RIGHT -> true; default -> false; };
            if (plain && event.getWhoClicked() == menu.player) menu.click(event.getRawSlot(), event.isShiftClick());
        }
        @EventHandler(priority = EventPriority.LOWEST) public void onDrag(InventoryDragEvent event) {
            if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
        }
    }
    /** When the plugin stops: a window of ours that nobody listens to any more would be a chest full of gifts, whichever feature opened it. */
    public static void closeAll(CustomRPG plugin) {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            var holder = player.getOpenInventory().getTopInventory().getHolder();
            if (holder != null && holder.getClass().getName().startsWith("com.customrpg.")) player.closeInventory();
        }
    }
}
