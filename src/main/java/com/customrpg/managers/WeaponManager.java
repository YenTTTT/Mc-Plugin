package com.customrpg.managers;

import com.customrpg.CustomRPG;
import com.customrpg.balance.BalanceItemRules;
import com.customrpg.items.weapon.*;
import com.customrpg.players.Stat;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.util.*;

/** All weapons: what they are, the items that carry them, and how an item is recognised. An item is a weapon by its id alone, never by its name. */
public class WeaponManager {
    public enum WeaponRarity {
        COMMON("普通", 0xE4E4E4), UNCOMMON("優良", 0x74D680), RARE("稀有", 0x6AA8FF), EPIC("史詩", 0xC98BFF), LEGENDARY("傳說", 0xFFB53D), MYTHIC("神話", 0xFF7A6B);

        public final String displayName;
        public final TextColor color;
        WeaponRarity(String displayName, int color) { this.displayName = displayName; this.color = TextColor.color(color); }
    }

    public enum WeaponCategory {
        SWORD("劍"), TWO_HAND_SWORD("雙手劍"), STAFF("法杖"), SCYTHE("鐮刀"), TWO_HAND_SCYTHE("雙手鐮刀"), AXE("斧"), TWO_HAND_AXE("雙手斧"),
        TWO_HAND_STAFF("雙手長棍"), BOW("弓"), FIREARM("火槍"), SPEAR("長槍"), UNKNOWN("未知");

        public final String displayName;
        WeaponCategory(String displayName) { this.displayName = displayName; }

        /** What an item without an id counts as. */
        public static WeaponCategory detectFromMaterial(Material material, boolean twoHanded) {
            String name = material.name();
            if (name.contains("SWORD")) return twoHanded ? TWO_HAND_SWORD : SWORD;
            if (name.contains("BOW")) return BOW;
            if (name.contains("HOE")) return twoHanded ? TWO_HAND_SCYTHE : SCYTHE;
            if (name.contains("AXE")) return twoHanded ? TWO_HAND_AXE : AXE;
            if (name.equals("MACE")) return TWO_HAND_AXE;
            if (name.endsWith("_SPEAR") || name.equals("FISHING_ROD") || name.equals("TRIDENT")) return SPEAR;
            return name.equals("BLAZE_ROD") || name.equals("STICK") || name.equals("BREEZE_ROD") ? STAFF : UNKNOWN;
        }
        public static WeaponCategory fromName(String name) {
            for (WeaponCategory category : values()) if (category.name().equalsIgnoreCase(name) || category.displayName.equals(name)) return category;
            return null;
        }
    }

    private static final NamespacedKey ID = new NamespacedKey("customrpg", "custom_weapon_key"), MADE = new NamespacedKey("customrpg", "weapon_make"),
            CRAFTED = new NamespacedKey("customrpg", "craft_product"), SPEED = new NamespacedKey("customrpg", "customrpg_attack_speed"), REACH = new NamespacedKey("customrpg", "weapon_reach");
    /** Raised when items have to be made anew. Items without it come from before the crown broke. */
    private static final int MAKE = 3;
    /** Spears reach this much farther than an arm. */
    private static final double SPEAR_REACH = 1.5;
    private final CustomRPG plugin;
    private final Map<String, WeaponData> weapons = new LinkedHashMap<>();
    /** False while not a single weapon file can be read. */
    private boolean readable;

    public WeaponManager(CustomRPG plugin) { this.plugin = plugin; load(); }

    private void load() {
        for (String file : WeaponCatalog.BUNDLED) {
            String path = "config/weapons/" + file + ".yml";
            if (!new File(plugin.getDataFolder(), path).exists()) plugin.saveResource(path, false);
        }
        WeaponCatalog catalog = WeaponCatalog.load(plugin.getDataFolder().toPath().resolve("config/weapons"));
        catalog.problems().forEach(plugin.getLogger()::warning);
        catalog.weapons().forEach((id, weapon) -> weapons.put(id, BalanceItemRules.normalize(weapon)));
        readable = !weapons.isEmpty();
    }
    public void reloadWeapons() {
        weapons.clear();
        load();
        if (plugin.getCraftingModule() != null) plugin.getCraftingModule().registerTemplates();
    }
    /** Adds a weapon that comes from somewhere else, such as the forge. It may carry an effect: see {@link WeaponData#with}. */
    public void registerSupplemental(WeaponData data) { weapons.putIfAbsent(data.getKey(), BalanceItemRules.normalize(data)); }

    public WeaponData getWeaponData(String id) { return weapons.get(id); }
    public List<String> getWeaponKeys() { return new ArrayList<>(weapons.keySet()); }
    public int getWeaponCount() { return weapons.size(); }
    /** Gives a weapon another skill, or none. One that cannot be performed is better left out, and then the item says nothing about it. */
    public void rearm(String id, WeaponArt art) { weapons.computeIfPresent(id, (key, weapon) -> weapon.with(art)); }

    /** The id on the item, or null when it is none of these weapons. */
    public String getWeaponKey(ItemStack item) {
        String id = written(item);
        return id != null && weapons.containsKey(id) ? id : null;
    }
    private static String written(ItemStack item) {
        return item == null || !item.hasItemMeta() ? null : item.getItemMeta().getPersistentDataContainer().get(ID, PersistentDataType.STRING);
    }
    public WeaponData weapon(ItemStack item) { String id = getWeaponKey(item); return id == null ? null : weapons.get(id); }
    /** What kind of weapon this is, also for plain ones without an id. */
    public WeaponCategory category(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return WeaponCategory.UNKNOWN;
        WeaponData weapon = weapon(item);
        return weapon == null ? WeaponCategory.detectFromMaterial(item.getType(), false) : weapon.getCategory();
    }
    /** The weapon in the main hand, if its holder is strong enough for it. */
    public WeaponData held(Player player) {
        WeaponData weapon = weapon(player.getInventory().getItemInMainHand());
        return weapon == null || plugin.getPlayerStatsManager().getStats(player).getLevel() < weapon.getMinLevel() ? null : weapon;
    }

    // ---- items

    /** The item of a weapon, or null when there is no such weapon. Templates show the level they need. */
    public ItemStack createWeapon(String id) { return createWeapon(id, 0); }
    public ItemStack createWeapon(String id, int playerLevel) {
        WeaponData weapon = weapons.get(id);
        if (weapon == null) return null;
        ItemStack item = new ItemStack(weapon.getMaterial());
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(ID, PersistentDataType.STRING, id);
        meta.getPersistentDataContainer().set(MADE, PersistentDataType.INTEGER, MAKE);
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        if (weapon.isEnchantedGlow()) meta.setEnchantmentGlintOverride(true);
        meta.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(SPEED, weapon.getDoubleExtra("attack-speed", 0), AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        if (weapon.getCategory() == WeaponCategory.SPEAR)
            meta.addAttributeModifier(Attribute.ENTITY_INTERACTION_RANGE, new AttributeModifier(REACH, SPEAR_REACH, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        // A loaded crossbow is held at the shoulder, which is how one holds a gun.
        if (weapon.getCategory() == WeaponCategory.FIREARM && meta instanceof CrossbowMeta gun) gun.addChargedProjectile(new ItemStack(Material.FIREWORK_ROCKET));
        write(meta, weapon, playerLevel);
        item.setItemMeta(meta);
        if (weapon.getMaterial().name().endsWith("_SPEAR")) {
            // Charging would take the right click away from the skill, and a spear has to reach whoever stands close.
            item.unsetData(DataComponentTypes.KINETIC_WEAPON);
            item.unsetData(DataComponentTypes.ATTACK_RANGE);
        }
        return item;
    }
    private static void write(ItemMeta meta, WeaponData weapon, int level) {
        meta.displayName(WeaponText.name(weapon));
        meta.lore(WeaponText.lore(weapon, level));
    }

    /** Brings the text of one item up to date for its holder. Everything else about it stays. */
    public boolean refreshRequiredLevelLore(ItemStack item, int playerLevel) {
        WeaponData weapon = playerLevel < 0 ? null : weapon(item);
        if (weapon == null) return false;
        ItemMeta meta = item.getItemMeta();
        if (WeaponText.lore(weapon, playerLevel).equals(meta.lore()) && WeaponText.name(weapon).equals(meta.displayName())) return false;
        write(meta, weapon, playerLevel);
        item.setItemMeta(meta);
        return true;
    }
    /** The same for everything a player carries. Weapons from before the crown broke are exchanged on the way. */
    public void refreshRequiredLevelLore(Player player, int playerLevel) {
        boolean changed = false;
        List<String> exchanged = new ArrayList<>();
        List<ItemStack> more = new ArrayList<>();
        ItemStack[] bag = player.getInventory().getContents();
        for (int slot = 0; slot < bag.length; slot++) {
            ItemStack fresh = renew(bag[slot], playerLevel, exchanged, more);
            if (fresh != null) { player.getInventory().setItem(slot, fresh); changed = true; }
            else changed |= refreshRequiredLevelLore(bag[slot], playerLevel);
        }
        ItemStack cursor = renew(player.getItemOnCursor(), playerLevel, exchanged, more);
        if (cursor != null) { player.setItemOnCursor(cursor); changed = true; }
        else changed |= refreshRequiredLevelLore(player.getItemOnCursor(), playerLevel);
        more.forEach(item -> plugin.getItemRefs().give(player, item));
        if (changed) player.updateInventory();
        for (String line : exchanged) player.sendMessage(Component.text(line, NamedTextColor.GRAY));
    }
    /** Null unless the item is a weapon that no longer exists. As long as files are broken, a new weapon that is missing stays what it is, and an old one waits for something to turn into. */
    private ItemStack renew(ItemStack old, int playerLevel, List<String> notes, List<ItemStack> more) {
        String id = written(old);
        if (id == null || !readable || weapons.containsKey(id)) return null;
        ItemMeta meta = old.getItemMeta();
        var data = meta.getPersistentDataContainer();
        if (data.has(MADE) || data.has(CRAFTED)) return null;
        List<Component> lore = meta.lore();
        WeaponData next = OldWeapons.replacement(old.getType(), lore == null ? List.of() : lore.stream().map(PlainTextComponentSerializer.plainText()::serialize).toList(), weapons.values());
        if (next == null) return null;
        ItemStack fresh = createWeapon(next.getKey(), playerLevel);
        old.getEnchantments().forEach(fresh::addUnsafeEnchantment);
        // Two of the old staffs could lie on one another.
        for (int i = 1; i < old.getAmount(); i++) more.add(fresh.clone());
        String name = meta.displayName() == null ? "舊武器" : PlainTextComponentSerializer.plainText().serialize(meta.displayName());
        notes.add("舊的「" + name + "」睡了一覺，醒來說自己叫「" + next.getDisplayName() + "」。");
        return fresh;
    }

    /** For monsters that use a player's weapon. */
    public double getBaseDamage(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return 1;
        WeaponData weapon = weapon(item);
        if (weapon != null) return weapon.getDoubleExtra("base-damage", 1);
        return switch (item.getType()) {
            case WOODEN_SWORD, GOLDEN_SWORD -> 4;
            case STONE_SWORD -> 5;
            case IRON_SWORD -> 6;
            case DIAMOND_SWORD, WOODEN_AXE, GOLDEN_AXE -> 7;
            case NETHERITE_SWORD -> 8;
            case STONE_AXE, IRON_AXE, DIAMOND_AXE, TRIDENT -> 9;
            case NETHERITE_AXE -> 10;
            default -> 1;
        };
    }

    /** One weapon. Damage and speed are no property of it: they follow from its category and level. */
    public static final class WeaponData {
        private final String key, displayName, source;
        private final Material material;
        private final List<String> lore;
        private final boolean glint;
        private final Map<String, Object> extra;
        private final int minLevel;
        private final WeaponRarity rarity;
        private final WeaponCategory category;
        private final WeaponTheme theme;
        private final WeaponEffect effect;
        private final WeaponArt art;
        private final List<Stat> gives;

        private WeaponData(String key, String displayName, Material material, List<String> lore, boolean glint, Map<String, Object> extra, int minLevel,
                           WeaponRarity rarity, WeaponCategory category, WeaponTheme theme, WeaponEffect effect, WeaponArt art, String source, List<Stat> gives) {
            this.gives = List.copyOf(gives); this.key = key; this.displayName = displayName; this.material = material; this.lore = List.copyOf(lore); this.glint = glint; this.extra = extra; this.minLevel = minLevel;
            this.rarity = rarity; this.category = category; this.theme = theme; this.effect = effect; this.art = art; this.source = source;
        }
        /** A weapon of the files. It gives the attribute it feeds on; see {@link #giving} for more. */
        public WeaponData(String key, String displayName, Material material, List<String> about, int level, WeaponRarity rarity, WeaponCategory category,
                          WeaponTheme theme, WeaponEffect effect, WeaponArt art, String source, boolean glint) {
            this(key, displayName, material, about, glint, Map.of(), level, rarity, category, theme, effect, art, source, List.of(BalanceItemRules.main(category)));
        }
        /** Gear of the forge. Multiplier, effect name and model number are leftovers of the old format and mean nothing. */
        public WeaponData(String key, String displayName, Material material, double damageMultiplier, String specialEffect, List<String> lore, int customModelData,
                          boolean enchantedGlow, Map<String, Object> extra, int minLevel, WeaponRarity rarity, WeaponCategory category) {
            this(key, displayName, material, lore, enchantedGlow, extra, minLevel, rarity == null ? WeaponRarity.COMMON : rarity, kind(category, material, extra), WeaponTheme.PLAIN, null, null, null,
                    List.of(BalanceItemRules.main(kind(category, material, extra))));
        }
        private static WeaponCategory kind(WeaponCategory category, Material material, Map<String, Object> extra) {
            return category != null ? category : WeaponCategory.detectFromMaterial(material, Boolean.TRUE.equals(extra.get("two-handed")));
        }
        /** The same weapon with one or two attributes of its own, the stronger one first. */
        public WeaponData giving(List<Stat> gives) {
            return new WeaponData(key, displayName, material, lore, glint, extra, minLevel, rarity, category, theme, effect, art, source, gives);
        }
        /** The same weapon with colours and an effect of its own. */
        public WeaponData with(WeaponTheme theme, WeaponEffect effect) {
            return new WeaponData(key, displayName, material, lore, glint, extra, minLevel, rarity, category, theme, effect, art, source, gives);
        }
        /** The same weapon with the numbers the balance gives it. */
        public WeaponData balanced(int level, Map<String, Object> numbers) {
            return new WeaponData(key, displayName, material, lore, glint, numbers, level, rarity, category, theme, effect, art, source, gives);
        }
        WeaponData with(WeaponArt art) { return new WeaponData(key, displayName, material, lore, glint, extra, minLevel, rarity, category, theme, effect, art, source, gives); }

        public String getKey() { return key; }
        public String getDisplayName() { return displayName; }
        public Material getMaterial() { return material; }
        /** The one or two lines of story. */
        public List<String> getLore() { return lore; }
        public boolean isEnchantedGlow() { return glint; }
        public Map<String, Object> getExtra() { return extra; }
        public int getMinLevel() { return minLevel; }
        public WeaponRarity getRarity() { return rarity; }
        public WeaponCategory getCategory() { return category; }
        public WeaponTheme theme() { return theme; }
        /** Null when the weapon does nothing by itself. */
        public WeaponEffect effect() { return effect; }
        /** Null when the weapon has no skill. */
        public WeaponArt art() { return art; }
        /** What it adds to whoever holds it in the main hand, the stronger attribute first. */
        public Map<Stat, Integer> stats() { return BalanceItemRules.held(minLevel, rarity, gives); }
        /** Where it comes from, or null. */
        public String getSource() { return source; }
        public double getDoubleExtra(String key, double fallback) { return extra.get(key) instanceof Number number ? number.doubleValue() : fallback; }
    }
}
