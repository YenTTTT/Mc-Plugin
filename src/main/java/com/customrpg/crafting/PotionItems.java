package com.customrpg.crafting;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

public final class PotionItems {
    public static final NamespacedKey ID = new NamespacedKey("customrpg", "potion_id"), VERSION = new NamespacedKey("customrpg", "potion_version");
    private static final int STACK = 16;
    private final PotionCatalog catalog;
    public PotionItems(PotionCatalog catalog) { this.catalog = catalog; }

    public ItemStack create(String id, int amount) {
        var potion = catalog.potions().get(id);
        if (potion == null || amount < 1 || amount > STACK) throw new IllegalArgumentException("沒有「" + id + "」這種藥水，或數量 " + amount + " 不在 1 到 " + STACK + " 之間");
        ItemStack item = new ItemStack(Material.POTION, amount);
        item.editMeta(PotionMeta.class, meta -> {
            meta.setColor(Color.fromRGB(potion.color()));
            meta.setMaxStackSize(STACK);
            meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            meta.displayName(CraftingItems.plain(potion.name(), color(potion)));
            List<Component> lore = new ArrayList<>();
            if (!potion.about().isBlank()) lore.add(Component.text(potion.about(), NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, true));
            lore.add(Component.empty());
            lore.add(CraftingItems.plain(promise(potion), NamedTextColor.WHITE));
            lore.add(CraftingItems.plain("藥水和飲料共用 " + catalog.cooldownMillis() / 1000 + " 秒冷卻，瓶子會還你", NamedTextColor.GRAY));
            meta.lore(lore);
            var data = meta.getPersistentDataContainer();
            data.set(ID, PersistentDataType.STRING, id);
            data.set(VERSION, PersistentDataType.INTEGER, 1);
        });
        return item;
    }
    private static TextColor color(PotionCatalog.Potion potion) {
        return switch (potion.type()) { case HEALTH -> TextColor.color(0xF07A86); case MANA -> TextColor.color(0x7FB4F0); case DRINK -> TextColor.color(0xE8B84B); };
    }
    static String promise(PotionCatalog.Potion potion) {
        return switch (potion.type()) {
            case HEALTH -> "回復 " + Math.round(potion.restore()) + " 點生命";
            case MANA -> "回復 " + Math.round(potion.restore()) + " 點魔力";
            case DRINK -> String.join("、", potion.effects().stream().map(PotionCatalog::label).toList());
        };
    }
    public PotionCatalog.Potion identify(ItemStack item) {
        if (!tagged(item) || item.getType() != Material.POTION) return null;
        return catalog.potions().get(item.getItemMeta().getPersistentDataContainer().get(ID, PersistentDataType.STRING));
    }
    public static boolean tagged(ItemStack item) { return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(ID); }
}
