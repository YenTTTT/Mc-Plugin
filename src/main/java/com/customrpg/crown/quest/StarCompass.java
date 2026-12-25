package com.customrpg.crown.quest;

import com.customrpg.CustomRPG;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

/** 星路羅盤: a compass that points to the next goal instead of north. {@link Guide} turns the needle. */
final class StarCompass {
    private static final NamespacedKey KEY = new NamespacedKey("customrpg", "star_compass");
    private final CustomRPG plugin;
    StarCompass(CustomRPG plugin) { this.plugin = plugin; }

    ItemStack create() {
        ItemStack item = plugin.getItemRefs().create("vanilla:compass", 1);
        item.editMeta(meta -> {
            meta.displayName(Component.text("星路羅盤", TextColor.color(0xFFD97A)).decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(line("指針不指北，指你該去的地方。", NamedTextColor.WHITE), line("右鍵：地上亮出一段路", NamedTextColor.GRAY),
                    line("弄丟了就打 /quest compass", NamedTextColor.DARK_GRAY)));
            meta.setEnchantmentGlintOverride(true);
            meta.setMaxStackSize(1);
            meta.getPersistentDataContainer().set(KEY, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }
    private static Component line(String text, TextColor color) { return Component.text(text, color).decoration(TextDecoration.ITALIC, false); }
    boolean is(ItemStack item) {
        return item != null && item.getType() == Material.COMPASS && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(KEY, PersistentDataType.BYTE);
    }
    boolean carried(Player player) {
        for (ItemStack item : player.getInventory().getContents()) if (is(item)) return true;
        return false;
    }
    void give(Player player) { plugin.getItemRefs().give(player, create()); }
}
