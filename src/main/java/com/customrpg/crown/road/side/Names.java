package com.customrpg.crown.road.side;

import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.inventory.ItemStack;

import java.util.Map;

/** Chinese names of the few plain items that characters ask for. */
final class Names {
    private static final Map<String, String> PLAIN = Map.of("bread", "麵包", "bone", "骨頭", "wheat", "小麥", "honey_bottle", "蜂蜜瓶", "egg", "蛋",
            "coal", "煤炭", "string", "線", "rotten_flesh", "腐肉", "gunpowder", "火藥", "emerald", "綠寶石");
    private Names() {}
    static boolean knows(String ref) { return !ref.startsWith("vanilla:") || PLAIN.containsKey(ref.substring(8)); }
    static String item(String ref, ItemStack sample) {
        if (ref.startsWith("vanilla:")) return PLAIN.getOrDefault(ref.substring(8), ref.substring(8));
        var name = sample.effectiveName();
        return name instanceof TranslatableComponent ? ref : PlainTextComponentSerializer.plainText().serialize(name);
    }
}
