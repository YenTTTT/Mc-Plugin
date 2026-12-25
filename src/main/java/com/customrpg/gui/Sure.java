package com.customrpg.gui;

import com.customrpg.CustomRPG;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;

import java.util.Arrays;

/** For a choice nobody can take back, in a window of three rows with the offers in the middle one: the first click marks an offer, the second takes it. */
public final class Sure {
    private static final int NOTE = 4, BELOW = 9;
    private final CustomRPG plugin;
    private final Inventory window;
    private int marked = -1;

    /** @param later where to find the window again after closing it */
    public Sure(CustomRPG plugin, Inventory window, String later) {
        this.plugin = plugin;
        this.window = window;
        window.setItem(NOTE, sign("paper", "點一下選，再點一下帶走", "只能挑一樣，挑了就不能換。", later));
    }
    /** @return true when this offer was marked already */
    public boolean twice(Player player, int slot) {
        if (marked == slot) return true;
        if (marked >= 0) window.setItem(marked + BELOW, null);
        window.setItem(slot + BELOW, sign("lime_dye", "就是它？", "再點一次上面那一樣，就帶走了。"));
        marked = slot;
        player.playSound(player.getLocation(), "ui.button.click", .5f, 1.4f);
        return false;
    }
    private ItemStack sign(String type, String name, String... lines) {
        ItemStack item = plugin.getItemRefs().create("vanilla:" + type, 1);
        item.editMeta(meta -> {
            meta.displayName(Component.text(name, NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
            meta.lore(Arrays.stream(lines).map(line -> Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)).toList());
        });
        return item;
    }
}
