package com.customrpg.commands;

import com.customrpg.CustomRPG;
import com.customrpg.gui.MenuGUI;
import com.customrpg.gui.Window;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

/** /menu, and the compass that opens the same window. */
public final class MenuCommand implements TabExecutor, Listener {
    /** Also on the compasses older releases handed out. */
    private static final NamespacedKey MARK = new NamespacedKey("customrpg", "menu_compass");
    private final CustomRPG plugin;
    private final MenuGUI menu;
    public MenuCommand(CustomRPG plugin, MenuGUI menu) { this.plugin = plugin; this.menu = menu; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) sender.sendMessage("選單要在遊戲裡打開。");
        else if (args.length == 0) menu.open(player);
        else if (args[0].equalsIgnoreCase("item")) give(player);
        else player.sendMessage(Component.text("/menu 打開選單，/menu item 把它帶在身上", NamedTextColor.GRAY));
        return true;
    }
    private void give(Player player) {
        for (ItemStack item : player.getInventory().getStorageContents())
            if (marked(item)) { player.sendMessage(Component.text("你已經有一個了。", NamedTextColor.GRAY)); return; }
        ItemStack compass = plugin.getItemRefs().create("vanilla:compass", 1);
        compass.editMeta(meta -> {
            meta.displayName(Component.text("選單", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Window.grey("右鍵打開").decoration(TextDecoration.ITALIC, false), Component.text("它不指北，它指選單。", NamedTextColor.DARK_GRAY)));
            meta.setEnchantmentGlintOverride(true);
            meta.getPersistentDataContainer().set(MARK, PersistentDataType.BOOLEAN, true);
        });
        plugin.getItemRefs().give(player, compass);
        player.sendMessage(Component.text("拿好。右鍵就打開選單。", NamedTextColor.GREEN));
    }
    private static boolean marked(ItemStack item) { return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(MARK); }

    @EventHandler(priority = EventPriority.HIGH) public void onClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !event.getAction().isRightClick() || !marked(event.getItem())) return;
        event.setCancelled(true);
        menu.open(event.getPlayer());
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 && "item".startsWith(args[0].toLowerCase(Locale.ROOT)) ? List.of("item") : List.of();
    }
}
