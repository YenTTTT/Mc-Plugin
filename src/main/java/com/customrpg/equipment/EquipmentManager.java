package com.customrpg.equipment;

import com.customrpg.CustomRPG;
import com.customrpg.balance.BalanceItemRules;
import com.customrpg.balance.BalancePlayerRules;
import com.customrpg.balance.InitialBalanceModel;
import com.customrpg.crafting.CraftingItems;
import com.customrpg.equipment.effect.GearEffects;
import com.customrpg.items.Purse;
import com.customrpg.managers.WeaponManager.WeaponCategory;
import com.customrpg.mobs.MobLoot;
import com.customrpg.players.*;
import com.customrpg.utils.Explain;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * What exists, what somebody wears, and what that is worth. Armour lives in the vanilla slots and is always read from
 * there; accessories live in the {@link Wardrobe}. Nothing here keeps a second truth.
 */
public class EquipmentManager {
    /** What became of something a player wanted to do. */
    public record Result(boolean done, Component message) {
        static Result no(String reason) { return new Result(false, Component.text(reason, NamedTextColor.RED)); }
        static Result yes(Component message) { return new Result(true, message); }
    }
    /** What all equipment of a player adds up to, and what the weapon in hand adds to that. Only {@code cap} points of both together count. */
    public record Totals(Map<EquipmentAttribute, Double> values, Map<Stat, Integer> weapon, int cap) {
        public double sum() {
            return values.entrySet().stream().filter(entry -> entry.getKey().isBasicAttribute()).mapToDouble(Map.Entry::getValue).sum() + weapon.values().stream().mapToInt(Integer::intValue).sum();
        }
        public boolean capped() { return sum() > cap; }
    }
    /** What the next enhancement costs. {@code material} is null while nobody makes that material. */
    public record Price(int emeralds, String material, int amount) {}
    private static final double SECOND_RING = .5, MOST_PROTECTION = 2;

    private final CustomRPG plugin;
    private final Wardrobe.Codec codec;
    private final Map<String, EquipmentData> templates = new LinkedHashMap<>(), crafted = new LinkedHashMap<>();
    private Map<String, GearSet> sets = Map.of();
    private final Map<UUID, Wardrobe> wardrobes = new HashMap<>();
    private GearEffects effects;

    public EquipmentManager(CustomRPG plugin) { this(plugin, Wardrobe.Codec.SERVER); }
    EquipmentManager(CustomRPG plugin, Wardrobe.Codec codec) { this.plugin = plugin; this.codec = codec; reload(); }
    /** From now on sets and accessories really do what they say. */
    public void effects(GearEffects effects) { this.effects = effects; }

    // ---- what exists

    public void reload() {
        Path home = plugin.getDataFolder().toPath();
        for (String file : List.of(EquipmentCatalog.SETS, EquipmentCatalog.ACCESSORIES)) if (!Files.exists(home.resolve(file))) plugin.saveResource(file, false);
        EquipmentCatalog catalog = EquipmentCatalog.load(home);
        catalog.problems().forEach(plugin.getLogger()::warning);
        templates.clear();
        templates.putAll(catalog.items());
        crafted.forEach(templates::putIfAbsent);
        sets = catalog.sets();
        plugin.getLogger().info("裝備檔讀好了：" + sets.size() + " 套防具，" + catalog.items().values().stream().filter(data -> data.getPassive() != null).count() + " 件飾品");
    }
    /** Whether both files could be read. */
    private boolean complete() { return !sets.isEmpty() && templates.values().stream().anyMatch(data -> data.getPassive() != null); }
    /** Gear from the workbench. The files come first when both use the same id. */
    public void registerSupplemental(EquipmentData data) { crafted.put(data.getId(), data); templates.putIfAbsent(data.getId(), data); }
    public Map<String, EquipmentData> getEquipmentTemplates() { return Collections.unmodifiableMap(templates); }
    public Map<String, GearSet> sets() { return sets; }
    /** The set a piece belongs to, or null. */
    public GearSet set(EquipmentData data) { return data == null ? null : sets.get(data.getSetId()); }
    public boolean knows(ItemStack item) { return templates.containsKey(EquipmentItems.id(item)); }
    /** A fresh copy, or null when nobody knows the id. */
    public EquipmentData createEquipment(String id) {
        EquipmentData template = id == null ? null : templates.get(id);
        return template == null ? null : template.copy(template.getSlot());
    }
    /** The item as its holder sees it, or null when nobody knows the id. */
    public ItemStack item(String id, int playerLevel) {
        EquipmentData data = createEquipment(id);
        return data == null ? null : EquipmentItems.make(data, view(Map.of(), data), playerLevel);
    }
    /** What this item is when it is worn there. Null for everything that does not belong there. */
    public EquipmentData findTemplate(ItemStack item, EquipmentSlot slot) {
        String id = EquipmentItems.id(item);
        EquipmentData template = id == null ? null : templates.get(id);
        return template != null && slot.accepts(template.getSlot()) ? template : null;
    }
    /** The same with its enhancement. Vanilla armour counts for what it is; in the other places only accessories do. */
    public EquipmentData toEquipmentData(ItemStack item, EquipmentSlot slot) {
        if (item == null || item.getType() == Material.AIR) return null;
        EquipmentData data = findTemplate(item, slot);
        if (data != null) { data = data.copy(slot); data.setEnhanceLevel(EquipmentItems.enhancement(item)); }
        else if (EquipmentItems.id(item) == null && slot.isArmor() && OldEquipment.armor(item.getType().name()) == slot) data = vanilla(item.getType(), slot);
        if (data == null || !slot.isArmor()) return data;
        double protection = Math.min(MOST_PROTECTION, item.getEnchantmentLevel(Enchantment.PROTECTION) * .25);
        if (protection > 0) data.getBaseAttributes().put(EquipmentAttribute.PHYSICAL_RESISTANCE, protection);
        return data;
    }
    private static EquipmentData vanilla(Material material, EquipmentSlot slot) {
        int level = BalanceItemRules.vanillaLevel(material.name());
        EquipmentData data = new EquipmentData("", "", slot, EquipmentRarity.COMMON, material);
        data.setLevel(level); data.setRequiredLevel(level);
        data.setBaseAttributes(BalanceItemRules.equipment(level, slot, EquipmentAttribute.PRIMARY));
        return data;
    }

    // ---- what somebody wears

    private Wardrobe wardrobe(Player player) { return wardrobes.computeIfAbsent(player.getUniqueId(), id -> new Wardrobe(player, codec)); }
    /** The item in one of the places, or null. */
    public ItemStack worn(Player player, EquipmentSlot slot) {
        if (slot.isAccessory()) return wardrobe(player).get(slot);
        PlayerInventory bag = player.getInventory();
        ItemStack item = switch (slot) {
            case HELMET -> bag.getHelmet(); case CHESTPLATE -> bag.getChestplate(); case LEGGINGS -> bag.getLeggings(); case BOOTS -> bag.getBoots();
            case MAIN_HAND -> bag.getItemInMainHand(); default -> bag.getItemInOffHand();
        };
        return item == null || item.getType() == Material.AIR ? null : item;
    }
    private void wear(Player player, EquipmentSlot slot, ItemStack item) {
        PlayerInventory bag = player.getInventory();
        switch (slot) {
            case HELMET -> bag.setHelmet(item); case CHESTPLATE -> bag.setChestplate(item); case LEGGINGS -> bag.setLeggings(item); case BOOTS -> bag.setBoots(item);
            default -> wardrobe(player).put(slot, item);
        }
    }
    /** Armour and accessories, also those whose wearer is still too weak for them. */
    public Map<EquipmentSlot, EquipmentData> getPlayerEquipment(Player player) {
        Map<EquipmentSlot, EquipmentData> all = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            EquipmentData data = slot.isWeapon() ? null : toEquipmentData(worn(player, slot), slot);
            if (data != null) all.put(slot, data);
        }
        return all;
    }
    private int level(Player player) { return plugin.getPlayerStatsManager().getStats(player).getLevel(); }
    /** How many pieces of each set count for this player right now. */
    public Map<String, Integer> setCounts(Player player) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        int level = level(player);
        for (EquipmentData data : getPlayerEquipment(player).values()) if (data.getRequiredLevel() <= level && set(data) != null) counts.merge(data.getSetId(), 1, Integer::sum);
        return counts;
    }
    private EquipmentText.SetView view(Map<String, Integer> counts, EquipmentData data) {
        GearSet set = set(data);
        return set == null ? null : new EquipmentText.SetView(set, counts.getOrDefault(set.id(), 0));
    }
    public Totals totals(Player player) {
        int level = level(player);
        Map<EquipmentAttribute, Double> values = new EnumMap<>(EquipmentAttribute.class);
        getPlayerEquipment(player).forEach((slot, data) -> {
            if (data.getRequiredLevel() <= level) data.getAllAttributes().forEach((attribute, value) -> values.merge(attribute, value * share(slot), Double::sum));
        });
        var held = plugin.getWeaponManager() == null ? null : plugin.getWeaponManager().held(player);
        return new Totals(values, held == null ? Map.of() : held.stats(), BalancePlayerRules.equipmentCap(level));
    }
    private static double share(EquipmentSlot slot) { return slot == EquipmentSlot.RING_2 ? SECOND_RING : 1; }
    /** The attribute that {@link EquipmentAttribute#PRIMARY} goes to: the one with the most points of one's own. Among equals it is what the weapon in hand feeds on. */
    public EquipmentAttribute primary(Player player) {
        PlayerStats stats = plugin.getPlayerStatsManager().getStats(player);
        var category = plugin.getWeaponManager() == null ? null : plugin.getWeaponManager().category(player.getInventory().getItemInMainHand());
        Stat best = category == null || category == WeaponCategory.UNKNOWN ? Stat.STRENGTH : BalanceItemRules.main(category);
        for (Stat stat : List.of(Stat.STRENGTH, Stat.MAGIC, Stat.AGILITY, Stat.SPIRIT)) if (stat.own(stats) > best.own(stats)) best = stat;
        return EquipmentAttribute.of(best);
    }
    /** What each player had in the main hand when everything was counted last. */
    private final Map<UUID, String> hands = new HashMap<>();
    private String hand(Player player) {
        var held = plugin.getWeaponManager() == null ? null : plugin.getWeaponManager().held(player);
        ItemStack item = player.getInventory().getItemInMainHand();
        return held != null ? held.getKey() : item == null ? "" : item.getType().name();
    }
    /** The hand may hold something else by now, whatever put it there. What a weapon gives comes and goes with it. */
    public void lookAtHand(Player player) { if (!hand(player).equals(hands.get(player.getUniqueId()))) updatePlayerAttributes(player); }

    /** Counts everything anew. Call it whenever equipment, level or points of a player change. */
    public void updatePlayerAttributes(Player player) {
        PlayerStats stats = plugin.getPlayerStatsManager().getStats(player);
        Map<EquipmentAttribute, Double> values = new EnumMap<>(EquipmentAttribute.class);
        Totals totals = totals(player);
        values.putAll(totals.values);
        Double own = values.remove(EquipmentAttribute.PRIMARY);
        if (own != null) values.merge(primary(player), own, Double::sum);
        totals.weapon.forEach((stat, points) -> values.merge(EquipmentAttribute.of(stat), (double) points, Double::sum));
        hands.put(player.getUniqueId(), hand(player));
        stats.setEquipmentStrength(whole(values, EquipmentAttribute.STRENGTH));
        stats.setEquipmentMagic(whole(values, EquipmentAttribute.INTELLIGENCE));
        stats.setEquipmentAgility(whole(values, EquipmentAttribute.AGILITY));
        stats.setEquipmentSpirit(whole(values, EquipmentAttribute.SPIRIT));
        stats.setEquipmentVitality(whole(values, EquipmentAttribute.VITALITY));
        stats.setEquipmentDefense(whole(values, EquipmentAttribute.DEFENSE));
        stats.setBonusDefenseValue(values.getOrDefault(EquipmentAttribute.PHYSICAL_RESISTANCE, 0.0));
        Map<String, GearEffect> active = activeEffects(player);
        double regeneration = 0, health = 0;
        for (GearEffect effect : active.values()) {
            if (effect.kind() == GearKind.WELLSPRING) regeneration += effect.value("mana");
            if (effect.kind() == GearKind.HEALTH) health += effect.value("more");
        }
        stats.setBonusManaRegen(regeneration);
        BalancePlayerRules.limitEquipment(stats);
        stats.setBonusMaxHealth(health * InitialBalanceModel.playerHealth(stats.getLevel(), stats.getTotalVitality(), 0));
        plugin.getPlayerStatsManager().updateMaxHealth(player);
        plugin.getPlayerStatsManager().recalculateMana(player);
        if (effects != null) effects.wear(player, active);
    }
    private static int whole(Map<EquipmentAttribute, Double> values, EquipmentAttribute attribute) { return (int) (values.getOrDefault(attribute, 0.0) + 1e-9); }
    /** Everything that works for this player right now, by where it comes from: an accessory, or a set and its step. */
    public Map<String, GearEffect> activeEffects(Player player) {
        Map<String, GearEffect> active = new LinkedHashMap<>();
        setCounts(player).forEach((id, worn) -> {
            if (worn >= 2) active.put(id + ".2", sets.get(id).two());
            if (worn >= 4) active.put(id + ".4", sets.get(id).four());
        });
        int level = level(player);
        for (EquipmentData data : getPlayerEquipment(player).values()) if (data.getPassive() != null && data.getRequiredLevel() <= level) active.put(data.getId(), data.getPassive());
        return active;
    }

    // ---- putting on and taking off

    /** Puts on what lies in a place of the bag. What was worn there goes back into the bag; nothing leaves the player. */
    public Result equip(Player player, int bagSlot) {
        PlayerInventory bag = player.getInventory();
        ItemStack source = bag.getItem(bagSlot);
        if (source == null || source.getType() == Material.AIR) return Result.no("這一格是空的。");
        EquipmentSlot slot = place(player, source);
        if (slot == null) return Result.no(EquipmentItems.id(source) != null ? "這件東西現在沒有人認得。先收好。" : "這個穿不上去。");
        if (wardrobe(player).unreadable().contains(slot)) return Result.no("這一格的資料讀不出來，先不要動它。請告訴管理員。");
        EquipmentData data = toEquipmentData(source, slot);
        if (data.getRequiredLevel() > level(player)) return Result.no("要到 " + data.getRequiredLevel() + " 級才能用。你現在 " + level(player) + " 級。");
        if (slot.isRing()) {
            EquipmentSlot other = slot == EquipmentSlot.RING_1 ? EquipmentSlot.RING_2 : EquipmentSlot.RING_1;
            if (data.getId().equals(EquipmentItems.id(worn(player, other)))) return Result.no("同一枚已經戴著了。戴兩枚，它們會吵架。");
        }
        ItemStack previous = worn(player, slot);
        if (previous != null && bound(previous, slot)) return Result.no("身上那件拿不下來。");
        ItemStack single = source.clone();
        single.setAmount(1);
        if (source.getAmount() <= 1) bag.setItem(bagSlot, previous);
        else {
            int free = previous == null ? bagSlot : bag.firstEmpty();
            if (free < 0) return Result.no("背包滿了，換下來的沒地方放。");
            ItemStack rest = source.clone();
            rest.setAmount(source.getAmount() - 1);
            bag.setItem(bagSlot, rest);
            if (previous != null) bag.setItem(free, previous);
        }
        wear(player, slot, single);
        changed(player);
        return Result.yes(Component.text("穿上了 ", NamedTextColor.GRAY).append(title(single, data)));
    }
    private static boolean bound(ItemStack item, EquipmentSlot slot) { return slot.isArmor() && item.getEnchantmentLevel(Enchantment.BINDING_CURSE) > 0; }
    /** Where an item would go: a ring replaces its own kind, then takes a free hand, then the first one. Null when it cannot be worn. */
    private EquipmentSlot place(Player player, ItemStack item) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.isWeapon() || toEquipmentData(item, slot) == null) continue;
            if (!slot.isRing()) return slot;
            ItemStack first = worn(player, EquipmentSlot.RING_1), second = worn(player, EquipmentSlot.RING_2);
            String id = EquipmentItems.id(item);
            if (first == null && second != null && id.equals(EquipmentItems.id(second))) return EquipmentSlot.RING_2;
            if (first == null || id.equals(EquipmentItems.id(first))) return EquipmentSlot.RING_1;
            return second == null || id.equals(EquipmentItems.id(second)) ? EquipmentSlot.RING_2 : EquipmentSlot.RING_1;
        }
        return null;
    }
    public Result unequip(Player player, EquipmentSlot slot) {
        ItemStack item = slot.isWeapon() ? null : worn(player, slot);
        if (item == null) return Result.no("這裡什麼都沒有。");
        if (bound(item, slot)) return Result.no("這件拿不下來。");
        int free = player.getInventory().firstEmpty();
        if (free < 0) return Result.no("背包滿了，脫下來沒地方放。");
        Component title = title(item, toEquipmentData(item, slot));
        wear(player, slot, null);
        player.getInventory().setItem(free, item);
        changed(player);
        return Result.yes(Component.text("脫下了 ", NamedTextColor.GRAY).append(title));
    }
    private static Component title(ItemStack item, EquipmentData data) { return data == null || data.getId().isEmpty() ? item.effectiveName() : EquipmentText.name(data); }
    /** Something is worn or no longer worn: numbers, effects and texts follow at once. */
    public void changed(Player player) {
        updatePlayerAttributes(player);
        refreshRequiredLevelLore(player, level(player));
    }

    // ---- enhancing

    public Price price(EquipmentData data) {
        String material = "binding_t" + MobLoot.tier(data.getLevel());
        var crafting = plugin.getCraftingModule();
        boolean made = crafting != null && crafting.catalog().materials().containsKey(material);
        return new Price((data.getEnhanceLevel() + 1) * data.getRarity().getLevel(), made ? material : null, made ? 1 + data.getEnhanceLevel() / 3 : 0);
    }
    /** How much of the material a player carries. */
    public int carries(Player player, Price price) {
        if (price.material == null) return 0;
        int found = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) if (price.material.equals(material(item))) found += item.getAmount();
        return found;
    }
    private String material(ItemStack item) { return item == null || item.getType() == Material.AIR ? null : plugin.getCraftingModule().items().materialId(item); }
    /** How many points one more enhancement of a worn piece really adds: only whole points count, and only up to the limit. */
    public int gain(Player player, EquipmentSlot slot) {
        EquipmentData data = toEquipmentData(worn(player, slot), slot);
        if (data == null || !data.enhanceable() || data.getRequiredLevel() > level(player)) return 0;
        Totals now = totals(player);
        Map<EquipmentAttribute, Double> then = new EnumMap<>(now.values);
        data.getBaseAttributes().forEach((attribute, value) -> then.merge(attribute, value * EquipmentData.PER_ENHANCEMENT * share(slot), Double::sum));
        int room = now.cap - now.weapon.values().stream().mapToInt(Integer::intValue).sum();
        return Math.min(room, points(then)) - Math.min(room, points(now.values));
    }
    private static int points(Map<EquipmentAttribute, Double> values) { return values.keySet().stream().filter(EquipmentAttribute::isBasicAttribute).mapToInt(attribute -> whole(values, attribute)).sum(); }
    /** Enhancing never fails and never breaks anything. It costs what {@link #price} says. */
    public Result enhance(Player player, EquipmentSlot slot) {
        ItemStack item = slot.isWeapon() ? null : worn(player, slot);
        EquipmentData data = item == null ? null : toEquipmentData(item, slot);
        if (data == null || data.getId().isEmpty()) return Result.no("這件不能強化。");
        if (data.getBaseAttributes().isEmpty()) return Result.no("它不帶屬性，強化沒有東西可以加。");
        if (!data.enhanceable()) return Result.no("已經到頂了，+" + data.getEnhanceLevel() + "。");
        Price price = price(data);
        if (Purse.of(player) < price.emeralds) return Result.no("綠寶石不夠，要 " + price.emeralds + " 顆。");
        if (carries(player, price) < price.amount) return Result.no("材料不夠，要 " + price.amount + " 個。");
        data.enhance();
        ItemStack stronger = item.clone();
        var meta = stronger.getItemMeta();
        meta.getPersistentDataContainer().set(EquipmentData.PDC_ENHANCE_LEVEL, PersistentDataType.INTEGER, data.getEnhanceLevel());
        stronger.setItemMeta(meta);
        if (!Purse.pay(player, price.emeralds)) return Result.no("綠寶石不夠，要 " + price.emeralds + " 顆。");
        take(player, price);
        wear(player, slot, stronger);
        changed(player);
        return Result.yes(Component.text("敲好了：", NamedTextColor.GRAY).append(EquipmentText.name(data)));
    }
    private void take(Player player, Price price) {
        ItemStack[] bag = player.getInventory().getStorageContents();
        int left = price.amount;
        for (int i = 0; i < bag.length && left > 0; i++) if (price.material.equals(material(bag[i]))) {
            int part = Math.min(left, bag[i].getAmount());
            left -= part;
            if (part == bag[i].getAmount()) bag[i] = null; else bag[i].setAmount(bag[i].getAmount() - part);
        }
        if (price.amount > 0) player.getInventory().setStorageContents(bag);
    }

    // ---- items in the bag

    /** Brings the text of everything a player carries and wears up to date and exchanges what comes from the old world. */
    public void refreshRequiredLevelLore(Player player, int playerLevel) {
        Map<String, Integer> counts = setCounts(player);
        PlayerInventory bag = player.getInventory();
        ItemStack[] all = bag.getContents();
        for (int i = 0; i < all.length; i++) {
            if (all[i] == null || all[i].getType() == Material.AIR) continue;
            ItemStack fresh = refreshed(player, all[i], counts, playerLevel);
            if (fresh != null) bag.setItem(i, fresh);
        }
        Wardrobe wardrobe = wardrobe(player);
        for (var entry : List.copyOf(wardrobe.items().entrySet())) {
            ItemStack fresh = refreshed(player, entry.getValue(), counts, playerLevel);
            if (fresh != null) wardrobe.put(entry.getKey(), fresh);
        }
    }
    /** The item as it should be, or null when it is right already. */
    private ItemStack refreshed(Player player, ItemStack item, Map<String, Integer> counts, int playerLevel) {
        EquipmentData data = createEquipment(EquipmentItems.id(item));
        if (data != null) {
            data.setEnhanceLevel(EquipmentItems.enhancement(item));
            return EquipmentItems.refresh(item, data, view(counts, data), playerLevel) ? item : null;
        }
        // Whoever crafts things exchanges crafted things.
        if (item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(CraftingItems.PRODUCT, PersistentDataType.STRING)) return null;
        return exchanged(player, item, playerLevel, Set.of());
    }
    /** What something from the old world becomes: the nearest new piece, or emeralds. Null for everything else. */
    private ItemStack exchanged(Player player, ItemStack item, int playerLevel, Set<String> taken) {
        OldEquipment.Trace trace = OldEquipment.read(item);
        // While the new files cannot be read nobody can say what an old thing should become.
        if (trace == null || !complete()) return null;
        EquipmentData next = OldEquipment.closest(trace, templates.values().stream().filter(data -> !crafted.containsKey(data.getId())).toList(), taken);
        Component old = Component.text("舊的「", NamedTextColor.GRAY).append(item.effectiveName());
        if (next == null) {
            int worth = trace.emeralds() * item.getAmount();
            player.sendMessage(old.append(Component.text("」已經沒有人認得。有人用 " + worth + " 顆綠寶石收走了。", NamedTextColor.GRAY)));
            for (int rest = worth - 64; rest > 0; rest -= 64) plugin.getItemRefs().give(player, emeralds(Math.min(64, rest)));
            return emeralds(Math.min(64, worth));
        }
        next = next.copy(next.getSlot());
        next.setEnhanceLevel(EquipmentItems.enhancement(item));
        player.sendMessage(old.append(Component.text("」睡了一覺，醒來說自己叫「", NamedTextColor.GRAY)).append(EquipmentText.name(next)).append(Component.text("」。", NamedTextColor.GRAY)));
        for (int i = 1; i < item.getAmount(); i++) plugin.getItemRefs().give(player, remade(next, item, playerLevel));
        return remade(next, item, playerLevel);
    }
    private ItemStack remade(EquipmentData data, ItemStack old, int playerLevel) {
        ItemStack made = EquipmentItems.make(data, view(Map.of(), data), playerLevel);
        old.getEnchantments().forEach(made::addUnsafeEnchantment);
        return made;
    }
    private static ItemStack emeralds(int amount) { ItemStack item = EquipmentItems.blank.apply(Material.EMERALD); item.setAmount(amount); return item; }

    // ---- coming and going

    /** Reads what a player wears. The file of the time before is taken over once; a broken one stays where it is for the next time. */
    public void loadPlayerEquipment(Player player) {
        wardrobes.remove(player.getUniqueId());
        Wardrobe wardrobe = wardrobe(player);
        if (!wardrobe.unreadable().isEmpty()) plugin.getLogger().warning(player.getName() + " 身上有飾品讀不出來，原始資料留著沒動：" + wardrobe.unreadable());
        Path file = Wardrobe.oldFile(player, plugin.getDataFolder().toPath());
        if (file != null) {
            try { takeOver(player, wardrobe, file); }
            catch (Exception error) { plugin.getLogger().warning("玩家的舊裝備檔讀不懂，先放著沒動：" + file + "。" + Explain.why(error)); }
        }
        changed(player);
    }
    private void takeOver(Player player, Wardrobe wardrobe, Path file) throws Exception {
        Map<EquipmentSlot, ItemStack> old = Wardrobe.readOld(file);
        if (!complete()) throw new IOException("新的裝備檔還沒有載入");
        List<ItemStack> rest = new ArrayList<>();
        old.forEach((slot, item) -> {
            Set<String> taken = new HashSet<>();
            wardrobe.items().values().forEach(other -> taken.add(EquipmentItems.id(other)));
            if (createEquipment(EquipmentItems.id(item)) == null) {
                ItemStack next = exchanged(player, item, level(player), taken);
                if (next != null) item = next;
            }
            EquipmentData data = findTemplate(item, slot);
            // What was never an accessory, and what does not fit, goes back into the bag.
            if (data == null || item.getAmount() > 1 || wardrobe.get(slot) != null || wardrobe.unreadable().contains(slot) || taken.contains(data.getId())) rest.add(item);
            else wardrobe.put(slot, item);
        });
        rest.forEach(item -> plugin.getItemRefs().give(player, item));
        wardrobe.tookOver(file);
    }
    public void unloadPlayerEquipment(Player player) { wardrobes.remove(player.getUniqueId()); hands.remove(player.getUniqueId()); }
}
