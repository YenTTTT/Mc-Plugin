package com.customrpg.crown;

import com.customrpg.equipment.EquipmentCatalog;
import com.customrpg.items.weapon.WeaponCatalog;
import org.bukkit.Material;

import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

/** The item names of this world: weapons, armour and accessories from their files, the others as everybody agreed on them. */
public final class WorldNames {
    private WorldNames() {}
    private static final Map<String, Pattern> ITEMS = Map.of(
            "gear", Pattern.compile("(dawn_t[1-6]|deep_t[3-6]|ember_t[4-6]|nameless_t7)_(sword|greatsword|axe|greataxe|scythe|staff|bow|spear|helmet|chestplate|leggings|boots|ring|necklace)"),
            "potion", Pattern.compile("(health|mana)_(crude|refined|elixir)"),
            "material", Pattern.compile("dawn_essence_t[1-6]|deep_essence_t[3-6]|ember_essence_t[4-6]|nameless_essence_t7|binding_t[1-7]|core_(mill|tree|mine|crypt|arena|forge|marshal|nameless)"
                    + "|faceless_scrap|slime_gel|mist_silk|rotwood|bell_shard|bog_moss|tomb_dust|mane_ash|scorch_shard|weeping_gold|imp_horn|crown_dust"));

    private static final Path FILES = Path.of("src/main/resources");
    private static final EquipmentCatalog WORN = EquipmentCatalog.load(FILES);
    private static final Set<String> WEAPONS = WeaponCatalog.load(FILES.resolve("config/weapons")).weapons().keySet();

    public static boolean item(String ref) {
        int colon = ref.indexOf(':');
        String kind = ref.substring(0, colon), id = ref.substring(colon + 1);
        if (kind.equals("vanilla")) return Material.matchMaterial(id) != null;
        if (kind.equals("weapon")) return WEAPONS.contains(id);
        if (kind.equals("armor") || kind.equals("accessory")) return WORN.items().containsKey(id) && WORN.items().get(id).getSlot().isAccessory() == kind.equals("accessory");
        return ITEMS.containsKey(kind) && ITEMS.get(kind).matcher(id).matches();
    }
}
