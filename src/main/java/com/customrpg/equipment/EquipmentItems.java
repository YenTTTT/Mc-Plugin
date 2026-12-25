package com.customrpg.equipment;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.persistence.PersistentDataType;

import java.util.function.Function;

/** Turns a piece of equipment into the item players carry, and keeps the text of such an item up to date. */
public final class EquipmentItems {
    /** Marks items of this generation. Without it, an unknown id belongs to the old world and may be exchanged; with it, a file is just broken. */
    static final NamespacedKey MAKE = new NamespacedKey("customrpg", "equipment_make");
    static final int GENERATION = 4;
    /** Accessories are this, whatever they look like: nothing can be eaten, planted, lit or poured. */
    public static final Material TRINKET = Material.DISC_FRAGMENT_5;
    private EquipmentItems() {}
    /** Tests have no server that could make items. */
    static Function<Material, ItemStack> blank = ItemStack::new;

    /** Something that only shows a picture. */
    public static ItemStack trinket() { return blank.apply(TRINKET); }
    static ItemStack make(EquipmentData data, EquipmentText.SetView set, int playerLevel) {
        ItemStack item = blank.apply(data.getMaterial());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.setMaxStackSize(1);
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_DYE, ItemFlag.HIDE_ARMOR_TRIM, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        if (!data.getModel().isEmpty()) meta.setItemModel(NamespacedKey.minecraft(data.getModel()));
        if (data.getDye() != null && meta instanceof LeatherArmorMeta leather) leather.setColor(Color.fromRGB(data.getDye()));
        if (meta instanceof ArmorMeta armor) trim(armor, data);
        var tags = meta.getPersistentDataContainer();
        tags.set(PDC_ID, PersistentDataType.STRING, data.getId());
        tags.set(MAKE, PersistentDataType.INTEGER, GENERATION);
        if (data.getEnhanceLevel() > 0) tags.set(EquipmentData.PDC_ENHANCE_LEVEL, PersistentDataType.INTEGER, data.getEnhanceLevel());
        meta.displayName(EquipmentText.name(data));
        meta.lore(EquipmentText.lore(data, set, playerLevel));
        item.setItemMeta(meta);
        return item;
    }
    private static final NamespacedKey PDC_ID = EquipmentData.PDC_EQUIPMENT_ID;
    private static void trim(ArmorMeta armor, EquipmentData data) {
        if (data.getArmorTrimPattern().isEmpty() || data.getArmorTrimMaterial().isEmpty()) return;
        var pattern = Registry.TRIM_PATTERN.get(NamespacedKey.minecraft(data.getArmorTrimPattern()));
        var material = Registry.TRIM_MATERIAL.get(NamespacedKey.minecraft(data.getArmorTrimMaterial()));
        if (pattern != null && material != null) armor.setTrim(new ArmorTrim(material, pattern));
    }

    /** The id an item claims, whether or not anybody knows it. */
    public static String id(ItemStack item) {
        return item == null || item.getType() == Material.AIR || !item.hasItemMeta() ? null : item.getItemMeta().getPersistentDataContainer().get(PDC_ID, PersistentDataType.STRING);
    }
    public static int enhancement(ItemStack item) {
        Integer level = !item.hasItemMeta() ? null : item.getItemMeta().getPersistentDataContainer().get(EquipmentData.PDC_ENHANCE_LEVEL, PersistentDataType.INTEGER);
        return level == null ? 0 : Math.max(0, level);
    }
    static boolean current(ItemStack item) { return item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(MAKE); }

    /** Writes name and text anew where they are no longer right. Everything else about the item stays. */
    static boolean refresh(ItemStack item, EquipmentData data, EquipmentText.SetView set, int playerLevel) {
        ItemMeta meta = item.getItemMeta();
        var name = EquipmentText.name(data);
        var lore = EquipmentText.lore(data, set, playerLevel);
        if (lore.equals(meta.lore()) && name.equals(meta.displayName())) return false;
        meta.displayName(name);
        meta.lore(lore);
        item.setItemMeta(meta);
        return true;
    }
}
