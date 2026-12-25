package com.customrpg.equipment;

import com.customrpg.balance.BalanceItemRules;
import com.customrpg.items.weapon.*;
import com.customrpg.players.Stat;
import com.customrpg.utils.Explain;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.BiConsumer;

/** Reads config/equipment. Every set and every accessory stands alone: one with a mistake is left out and reported, the others still load. */
public final class EquipmentCatalog {
    public static final String SETS = "config/equipment/sets.yml", ACCESSORIES = "config/equipment/accessories.yml";
    private static final List<EquipmentSlot> PIECES = List.of(EquipmentSlot.HELMET, EquipmentSlot.CHESTPLATE, EquipmentSlot.LEGGINGS, EquipmentSlot.BOOTS);
    private static final List<String> SET_KEYS = List.of("name", "level", "rarity", "source", "stats", "look", "pieces", "two", "four"),
            ACCESSORY_KEYS = List.of("name", "slot", "level", "rarity", "look", "source", "stats", "line", "passive"), MATERIALS = List.of("leather", "chainmail", "iron", "golden", "copper", "diamond", "netherite"),
            PATTERNS = List.of("sentry", "dune", "coast", "wild", "ward", "eye", "vex", "tide", "snout", "rib", "spire", "wayfinder", "shaper", "silence", "raiser", "host", "flow", "bolt"),
            METALS = List.of("quartz", "iron", "netherite", "redstone", "copper", "gold", "emerald", "diamond", "lapis", "amethyst", "resin");
    private static final Map<String, EquipmentSlot> SLOTS = new LinkedHashMap<>();
    static {
        SLOTS.put("ring", EquipmentSlot.RING_1);
        for (EquipmentSlot slot : EquipmentSlot.values()) if (slot.isAccessory() && !slot.isRing()) SLOTS.put(slot.name().toLowerCase(Locale.ROOT), slot);
    }
    private final Map<String, EquipmentData> items = new LinkedHashMap<>();
    private final Map<String, GearSet> sets = new LinkedHashMap<>();
    private final List<String> problems = new ArrayList<>();
    private EquipmentCatalog() {}
    /** Armour and accessories by id, in the order of the story. */
    public Map<String, EquipmentData> items() { return items; }
    public Map<String, GearSet> sets() { return sets; }
    public List<String> problems() { return problems; }

    public static EquipmentCatalog load(Path home) {
        EquipmentCatalog catalog = new EquipmentCatalog();
        catalog.read(home, SETS, catalog::set);
        catalog.read(home, ACCESSORIES, catalog::accessory);
        return catalog;
    }
    private void read(Path home, String file, BiConsumer<String, ConfigurationSection> entry) {
        var yaml = new YamlConfiguration();
        try { yaml.loadFromString(Files.readString(home.resolve(file))); }
        catch (IOException | InvalidConfigurationException error) { problems.add(file + "：整個檔案讀不懂，裡面的裝備都沒有載入。" + Explain.why(error)); return; }
        for (String id : yaml.getKeys(false)) {
            try {
                if (!id.matches("[a-z][a-z0-9_]{1,40}")) throw Fields.bad("代號", "只能用小寫英文、數字和底線");
                ConfigurationSection section = yaml.getConfigurationSection(id);
                if (section == null) throw Fields.bad("內容", "是空的");
                entry.accept(id, section);
            } catch (IllegalArgumentException error) { problems.add(file + " 的 " + id + "，" + Explain.why(error)); }
        }
    }

    private void set(String id, ConfigurationSection s) {
        Fields.only(s, "", SET_KEYS);
        String name = Fields.text(s, "name", 16), source = Fields.text(s, "source", 40);
        int level = (int) Fields.number(s, "", "level", 1, 60);
        EquipmentRarity rarity = rarity(s);
        List<Stat> stats = s.contains("stats") ? WeaponCatalog.stats(s, 2) : List.of();
        List<EquipmentData> made = new ArrayList<>();
        for (EquipmentSlot slot : PIECES) {
            String part = slot.name().toLowerCase(Locale.ROOT);
            List<String> words = pair(s, "pieces." + part, "[名字, 一句話]"), look = look(s, "look." + part);
            Material material = Material.matchMaterial(look.getFirst() + "_" + part);
            EquipmentData piece = new EquipmentData(unused(id + "_" + part), words.get(0), slot, rarity, material);
            piece.setDescription(words.get(1)); piece.setSource(source); piece.setSetId(id);
            if (look.size() == 3) { piece.setArmorTrimPattern(look.get(1)); piece.setArmorTrimMaterial(look.get(2)); }
            else if (look.size() == 2) piece.setDye(Integer.parseInt(look.get(1), 16));
            // Of two attributes helmet and leggings have the first, chestplate and boots the second.
            made.add(numbers(piece, level, stats.isEmpty() ? null : stats.get(made.size() % stats.size())));
        }
        GearSet set = new GearSet(id, name, level, rarity, source, GearEffect.parse(s, "two"), GearEffect.parse(s, "four"), made.stream().map(EquipmentData::getId).toList());
        // Only now: half a set would be worse than none.
        made.forEach(piece -> items.put(piece.getId(), piece));
        sets.put(id, set);
    }
    private void accessory(String id, ConfigurationSection s) {
        Fields.only(s, "", ACCESSORY_KEYS);
        EquipmentSlot slot = SLOTS.get(s.getString("slot", ""));
        if (slot == null) throw Fields.bad("slot", "可以寫的是 " + String.join("、", SLOTS.keySet()));
        EquipmentData made = new EquipmentData(unused(id), Fields.text(s, "name", 16), slot, rarity(s), EquipmentItems.TRINKET);
        String look = s.getString("look", "");
        Material model = Material.matchMaterial(look);
        if (model == null || !model.isItem() || model.isAir()) throw Fields.bad("look", "沒有「" + look + "」這種物品");
        made.setModel(model.getKey().getKey());
        made.setDescription(Fields.text(s, "line", 60)); made.setSource(Fields.text(s, "source", 24)); made.setPassive(GearEffect.parse(s, "passive"));
        items.put(id, numbers(made, (int) Fields.number(s, "", "level", 1, 60), s.contains("stats") ? WeaponCatalog.stats(s, 1).getFirst() : null));
    }
    /** @param own the attribute this one has besides those of every piece, or null */
    private static EquipmentData numbers(EquipmentData data, int level, Stat own) {
        data.setLevel(level); data.setRequiredLevel(level);
        var values = BalanceItemRules.equipment(level, data.getSlot(), EquipmentAttribute.PRIMARY);
        if (own != null) values.merge(EquipmentAttribute.of(own), (double) BalanceItemRules.own(level, data.getSlot(), data.getRarity()), Double::sum);
        data.setBaseAttributes(values);
        return data;
    }
    private String unused(String id) { if (items.containsKey(id)) throw Fields.bad("代號", "「" + id + "」已經有了"); return id; }
    private static EquipmentRarity rarity(ConfigurationSection s) { return Fields.choice(s, "", "rarity", EquipmentRarity.class, List.of(EquipmentRarity.values())); }
    private static List<String> pair(ConfigurationSection s, String path, String shape) {
        List<String> words = s.getStringList(path);
        if (words.size() != 2 || words.stream().anyMatch(String::isBlank)) throw Fields.bad(path, "要寫成 " + shape);
        if (words.get(0).length() > 16 || words.get(1).length() > 60) throw Fields.bad(path, "名字最多 16 個字，那句話最多 60 個字");
        return words;
    }
    /** Material alone, material and colour, or material, trim pattern and trim material. */
    private static List<String> look(ConfigurationSection s, String path) {
        List<String> words = s.getStringList(path);
        if (words.isEmpty() || words.size() > 2 || !MATERIALS.contains(words.getFirst())) throw Fields.bad(path, "第一個要寫材質：" + String.join("、", MATERIALS));
        if (words.size() == 1) return words;
        String second = words.get(1);
        if (second.matches("#[0-9A-Fa-f]{6}")) {
            if (!words.getFirst().equals("leather")) throw Fields.bad(path, "只有皮革能染色");
            return List.of(words.getFirst(), second.substring(1));
        }
        String[] trim = second.split("/");
        if (trim.length != 2 || !PATTERNS.contains(trim[0]) || !METALS.contains(trim[1])) throw Fields.bad(path, "「" + second + "」不是顏色，也不是 紋飾/材料。紋飾有 " + String.join("、", PATTERNS) + "；材料有 " + String.join("、", METALS));
        return List.of(words.getFirst(), trim[0], trim[1]);
    }
}
