package com.customrpg.items.weapon;

import com.customrpg.managers.WeaponManager.*;
import com.customrpg.utils.Explain;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/**
 * Reads config/weapons/*.yml. Every weapon stands alone: one with a mistake is left out and reported with file,
 * name, field and reason, and the others still load.
 */
public final class WeaponCatalog {
    /** The files that come with the plugin. The owner may add others beside them. */
    public static final List<String> BUNDLED = List.of("star", "elites", "bosses", "guns", "events", "relics");
    private static final List<String> KEYS = List.of("name", "about", "category", "level", "rarity", "material", "glint", "theme", "effect", "art", "source");

    private final Map<String, WeaponData> weapons = new LinkedHashMap<>();
    private final List<String> problems = new ArrayList<>();
    private WeaponCatalog() {}
    public Map<String, WeaponData> weapons() { return weapons; }
    public List<String> problems() { return problems; }

    public static WeaponCatalog load(Path folder) {
        WeaponCatalog catalog = new WeaponCatalog();
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> found = Files.newDirectoryStream(folder, "*.yml")) { found.forEach(files::add); }
        catch (IOException error) { catalog.problems.add("config/weapons：讀不到資料夾（" + Explain.why(error) + "）"); }
        // The files of the plugin come first and in the order of the story, then those of the owner.
        files.sort(Comparator.comparingInt((Path file) -> { int at = BUNDLED.indexOf(stem(file)); return at < 0 ? BUNDLED.size() : at; }).thenComparing(Path::getFileName));
        files.forEach(catalog::read);
        return catalog;
    }
    private static String stem(Path file) { return file.getFileName().toString().replace(".yml", ""); }

    private void read(Path file) {
        String where = "config/weapons/" + file.getFileName();
        var yaml = new YamlConfiguration();
        try { yaml.loadFromString(Files.readString(file)); }
        catch (IOException | InvalidConfigurationException error) { problems.add(where + "：整個檔案讀不懂，裡面的武器都沒有載入。" + Explain.why(error)); return; }
        for (String id : yaml.getKeys(false)) {
            try {
                if (!id.matches("[a-z][a-z0-9_]{2,40}")) throw Fields.bad("代號", "只能用小寫英文、數字和底線");
                if (weapons.containsKey(id)) throw Fields.bad("代號", "已經有一把同名的了");
                ConfigurationSection section = yaml.getConfigurationSection(id);
                if (section == null) throw Fields.bad("內容", "是空的");
                weapons.put(id, weapon(id, section));
            } catch (IllegalArgumentException error) { problems.add(where + " 的 " + id + "，" + Explain.why(error)); }
        }
    }

    static WeaponData weapon(String id, ConfigurationSection s) {
        Fields.only(s, "", KEYS);
        Material material = Material.matchMaterial(s.getString("material", ""));
        if (material == null || !material.isItem() || material.isAir()) throw Fields.bad("material", "沒有「" + s.getString("material", "") + "」這種物品");
        List<String> about = s.isList("about") ? s.getStringList("about") : List.of(Fields.text(s, "about", 60));
        if (about.isEmpty() || about.size() > 2) throw Fields.bad("about", "寫一行或兩行");
        ConfigurationSection theme = s.getConfigurationSection("theme"), effect = s.getConfigurationSection("effect"), art = s.getConfigurationSection("art");
        if (theme == null) throw Fields.bad("theme", "沒有寫");
        for (String key : List.of("effect", "art")) if (s.contains(key) && s.getConfigurationSection(key) == null) throw Fields.bad(key, "要寫成 {type: …} 的樣子，沒有就整行拿掉");
        if (s.contains("glint") && !s.isBoolean("glint")) throw Fields.bad("glint", "要寫 true 或 false");
        WeaponArt skill = art == null ? null : WeaponArt.parse(art, material.name());
        if (skill != null) skill.text();
        return new WeaponData(id, Fields.text(s, "name", 16), material, about,
                (int) Fields.number(s, "", "level", 1, 60),
                Fields.choice(s, "", "rarity", WeaponRarity.class, List.of(WeaponRarity.values())),
                Fields.choice(s, "", "category", WeaponCategory.class, Arrays.stream(WeaponCategory.values()).filter(c -> c != WeaponCategory.UNKNOWN).toList()),
                WeaponTheme.parse(theme), effect == null ? null : WeaponEffect.parse(effect), skill, Fields.text(s, "source", 24), s.getBoolean("glint"));
    }
}
