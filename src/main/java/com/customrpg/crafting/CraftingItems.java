package com.customrpg.crafting;

import com.customrpg.CustomRPG;
import com.customrpg.equipment.EquipmentData;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.function.Function;

/** Makes and recognises what the workshop deals with. A stack is known by its mark, never by its name. */
public final class CraftingItems {
    public static final NamespacedKey MATERIAL = new NamespacedKey("customrpg", "craft_material"), PRODUCT = new NamespacedKey("customrpg", "craft_product"),
            VERSION = new NamespacedKey("customrpg", "craft_schema");
    static final NamespacedKey WEAPON = new NamespacedKey("customrpg", "custom_weapon_key");
    /** Every material is this item and only looks like another: nothing in the vanilla game eats, burns, places or buys it. */
    static final Material BODY = Material.ECHO_SHARD;
    private static final TextColor[] COLORS = {NamedTextColor.WHITE, TextColor.color(0x7FD77F), TextColor.color(0x7FD77F), TextColor.color(0x6FB4F0), TextColor.color(0x6FB4F0), TextColor.color(0xC08BE8), TextColor.color(0xC08BE8)};
    private final CustomRPG plugin;
    private final CraftingCatalog catalog;
    private final Function<String, List<String>> uses;
    private final Map<String, ItemStack> materials = new HashMap<>(), products = new HashMap<>();

    public CraftingItems(CustomRPG plugin, CraftingCatalog catalog, Function<String, List<String>> uses) { this.plugin = plugin; this.catalog = catalog; this.uses = uses; }

    static Component plain(String text, TextColor color) { return Component.text(text, color).decoration(TextDecoration.ITALIC, false); }

    public ItemStack material(String id, int amount) {
        var known = catalog.materials().get(id);
        if (known == null || amount < 1 || amount > 64) throw new IllegalArgumentException("沒有「" + id + "」這種素材，或數量 " + amount + " 不在 1 到 64 之間");
        ItemStack item = materials.computeIfAbsent(id, key -> make(known)).clone();
        item.setAmount(amount);
        return item;
    }
    private ItemStack make(CraftingCatalog.Ingredient known) {
        ItemStack item = new ItemStack(BODY);
        var meta = item.getItemMeta();
        meta.displayName(plain(known.name(), COLORS[known.tier() - 1]));
        List<Component> lore = new ArrayList<>();
        lore.add(plain("工坊素材・" + numeral(known.tier()) + "階", NamedTextColor.GRAY));
        lore.add(plain("來自：" + known.from(), NamedTextColor.GRAY));
        if (!uses.apply(known.id()).isEmpty()) lore.add(plain("用來：" + String.join("、", uses.apply(known.id())), NamedTextColor.GRAY));
        lore.add(plain("/rpgcraft 看做法", NamedTextColor.DARK_GRAY));
        meta.lore(lore);
        meta.setItemModel(known.look().getKey());
        if (known.glint()) meta.setEnchantmentGlintOverride(true);
        var data = meta.getPersistentDataContainer();
        data.set(MATERIAL, PersistentDataType.STRING, known.id());
        data.set(VERSION, PersistentDataType.INTEGER, 1);
        item.setItemMeta(meta);
        return item;
    }
    static String numeral(int tier) { return tier < 1 || tier > 7 ? String.valueOf(tier) : "一二三四五六七".substring(tier - 1, tier); }

    public ItemStack product(String id) {
        if (!catalog.gear().containsKey(id)) throw new IllegalArgumentException("沒有「" + id + "」這件工坊裝備");
        return products.computeIfAbsent(id, key -> product(id, 0)).clone();
    }
    /** @param enhanced how often it was reinforced before */
    ItemStack product(String id, int enhanced) {
        boolean weapon = catalog.gear().get(id).kind().weapon();
        ItemStack item;
        if (weapon) item = plugin.getWeaponManager().createWeapon(id);
        else {
            var data = plugin.getEquipmentManager().createEquipment(id);
            for (int i = 0; data != null && i < enhanced && data.enhance(); i++);
            item = data == null ? null : data.toItemStack();
        }
        if (item == null) throw new IllegalStateException("做不出「" + id + "」，它的裝備資料沒有載入");
        var meta = item.getItemMeta();
        meta.setMaxStackSize(1);
        var data = meta.getPersistentDataContainer();
        data.set(PRODUCT, PersistentDataType.STRING, id);
        data.set(VERSION, PersistentDataType.INTEGER, 1);
        if (weapon && enhanced > 0) data.set(EquipmentData.PDC_ENHANCE_LEVEL, PersistentDataType.INTEGER, enhanced);
        item.setItemMeta(meta);
        return item;
    }
    private static String mark(ItemStack item, NamespacedKey key) {
        return empty(item) || !item.hasItemMeta() ? null : item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }
    public String materialId(ItemStack item) {
        String id = mark(item, MATERIAL);
        return id != null && item.getType() == BODY && catalog.materials().containsKey(id) ? id : null;
    }
    public String productId(ItemStack item) {
        String id = mark(item, PRODUCT);
        var gear = id == null ? null : catalog.gear().get(id);
        return gear != null && item.getType() == catalog.base(gear) ? id : null;
    }
    static int enhanced(ItemStack item) {
        Integer level = item.getItemMeta().getPersistentDataContainer().get(EquipmentData.PDC_ENHANCE_LEVEL, PersistentDataType.INTEGER);
        return level == null ? 0 : Math.max(0, level);
    }
    /** Whether a stack is what a data file calls {@code material:x} or {@code vanilla:x}. Named and marked vanilla items are somebody's treasure, not an ingredient. */
    public boolean is(String ref, ItemStack item) {
        if (empty(item)) return false;
        if (ref.startsWith("material:")) return ref.substring(9).equals(materialId(item));
        return ref.startsWith("vanilla:") && !item.hasItemMeta() && item.getType() == Material.matchMaterial(ref.substring(8));
    }
    /** Anything of this plugin, which has no place in a vanilla recipe. */
    public boolean custom(ItemStack item) {
        if (empty(item) || !item.hasItemMeta()) return false;
        var data = item.getItemMeta().getPersistentDataContainer();
        return data.has(MATERIAL) || data.has(PRODUCT) || data.has(WEAPON) || data.has(EquipmentData.PDC_EQUIPMENT_ID) || data.has(PotionItems.ID);
    }
    static boolean empty(ItemStack item) { return item == null || item.getType().isAir() || item.getAmount() <= 0; }
}
