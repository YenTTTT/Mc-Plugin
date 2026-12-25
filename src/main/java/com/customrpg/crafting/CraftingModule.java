package com.customrpg.crafting;

import com.customrpg.CustomRPG;
import com.customrpg.utils.Explain;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** The workshop: its two files, its recipes at the bench, its book and what one drinks. */
public final class CraftingModule {
    private final CustomRPG plugin;
    private final CraftingCatalog catalog;
    private final CraftingItems items;
    private final Formulas formulas;
    private final CraftingRecipes recipes;
    private final PotionManager potions;
    private final Workshop workshop;
    private final List<Listener> listeners;

    public CraftingModule(CustomRPG plugin) {
        this.plugin = plugin;
        catalog = new CraftingCatalog(file("crafting.yml"));
        var bottles = new PotionCatalog(file("potions.yml"), ref -> ref.startsWith("material:") && catalog.materials().containsKey(ref.substring(9)));
        formulas = new Formulas(catalog, bottles);
        report("crafting.yml", catalog.problems());
        report("potions.yml", bottles.problems());
        registerTemplates();
        items = new CraftingItems(plugin, catalog, formulas::uses);
        potions = new PotionManager(plugin, bottles, items, new PotionItems(bottles));
        recipes = new CraftingRecipes(plugin, items, formulas);
        workshop = new Workshop(plugin, catalog, items, formulas);
        listeners = List.of(recipes, potions, new OldCrafts(catalog, items));
    }
    private YamlConfiguration file(String name) { return read(plugin, name); }
    /** A content file of the owner. One that is no YAML at all is replaced by the one in the jar until somebody repairs it. */
    public static YamlConfiguration read(CustomRPG plugin, String name) {
        File file = new File(plugin.getDataFolder(), "config/" + name);
        var yaml = new YamlConfiguration();
        try {
            if (!file.exists()) plugin.saveResource("config/" + name, false);
            yaml.load(file);
            return yaml;
        } catch (IOException | InvalidConfigurationException error) { plugin.getLogger().warning("[工坊] config/" + name + " 整個讀不懂，先用插件自帶的那一份：" + Explain.why(error)); }
        try (var bundled = new InputStreamReader(Objects.requireNonNull(plugin.getResource("config/" + name), name), StandardCharsets.UTF_8)) { yaml.load(bundled); }
        catch (IOException | InvalidConfigurationException error) { throw new IllegalStateException("插件自帶的 config/" + name + " 也讀不出來", error); }
        return yaml;
    }
    private void report(String file, List<String> problems) { for (String problem : problems) plugin.getLogger().warning("[工坊] config/" + file + "：" + problem); }

    public CraftingCatalog catalog() { return catalog; }
    public CraftingItems items() { return items; }
    public Formulas formulas() { return formulas; }
    public PotionManager potions() { return potions; }
    public CraftingRecipes recipes() { return recipes; }
    public Workshop workshop() { return workshop; }
    /** What a thing is called, for texts. */
    public String name(String ref) {
        if (ref.startsWith("material:") && catalog.materials().containsKey(ref.substring(9))) return catalog.materials().get(ref.substring(9)).name();
        if (ref.startsWith("vanilla:")) return VANILLA.getOrDefault(ref.substring(8), ref.substring(8));
        var item = plugin.getItemRefs().create(ref, 1);
        return item == null ? ref : PlainTextComponentSerializer.plainText().serialize(item.effectiveName());
    }
    private static final Map<String, String> VANILLA = Map.of("glass_bottle", "玻璃瓶", "wheat", "小麥", "sugar", "糖", "honey_bottle", "蜂蜜瓶", "emerald", "綠寶石", "bread", "麵包");

    /** Crafted gear joins the weapons and the equipment. Both call this again after they were read anew. */
    public void registerTemplates() {
        for (var gear : catalog.gear().values()) {
            if (gear.kind().weapon()) plugin.getWeaponManager().registerSupplemental(catalog.weapon(gear));
            else plugin.getEquipmentManager().registerSupplemental(catalog.equipment(gear));
        }
    }
    /** Needs {@code plugin.getCraftingModule()} to answer already: results are looked up by name. */
    public void start() {
        recipes.register();
        for (Listener listener : listeners) plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        var command = plugin.getCommand("rpgcraft");
        if (command != null) {
            var executor = new CraftingCommand(plugin, this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        plugin.getLogger().info("[工坊] " + catalog.gear().size() + " 件裝備、" + catalog.materials().size() + " 種素材、" + potions.catalog().potions().size() + " 種藥水和飲料、" + recipes.count() + " 個配方");
    }
    public void shutdown() {
        listeners.forEach(HandlerList::unregisterAll);
        recipes.shutdown();
    }
}
