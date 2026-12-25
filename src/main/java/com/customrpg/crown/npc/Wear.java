package com.customrpg.crown.npc;

import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.*;
import org.bukkit.inventory.meta.trim.ArmorTrim;

/** Something a character wears or holds. @param dye of leather, or null; @param trim pattern/material, or empty */
record Wear(Material item, Color dye, String trim, boolean glint) {
    static Wear read(ConfigurationSection look, String key) {
        if (look.isString(key)) return new Wear(material(look.getString(key)), null, "", false);
        var row = look.getConfigurationSection(key);
        if (row == null) throw new IllegalArgumentException(key + " 要寫物品的代號，或 {item, color, trim, glint}");
        String trim = row.getString("trim", "");
        if (!trim.isEmpty() && !trim.matches("[a-z]+/[a-z]+")) throw new IllegalArgumentException(key + " 的 trim 要寫成 sentry/lapis 的樣子，現在是「" + trim + "」");
        return new Wear(material(row.getString("item", "")), row.contains("color") ? Color.fromRGB(Integer.decode(row.getString("color"))) : null, trim, row.getBoolean("glint"));
    }
    static Material material(String name) {
        Material found = Material.matchMaterial(name);
        if (found == null) throw new IllegalArgumentException(name.isEmpty() ? "有一格少了物品的代號" : "沒有「" + name + "」這種物品");
        return found;
    }
    ItemStack stack() {
        ItemStack stack = ItemStack.of(item);
        if (dye != null) stack.editMeta(LeatherArmorMeta.class, meta -> meta.setColor(dye));
        if (!trim.isEmpty()) stack.editMeta(ArmorMeta.class, meta -> meta.setTrim(new ArmorTrim(
                Registry.TRIM_MATERIAL.getOrThrow(NamespacedKey.minecraft(trim.substring(trim.indexOf('/') + 1))),
                Registry.TRIM_PATTERN.getOrThrow(NamespacedKey.minecraft(trim.substring(0, trim.indexOf('/')))))));
        if (glint) stack.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
        return stack;
    }
}
