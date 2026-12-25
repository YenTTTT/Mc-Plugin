package com.customrpg.crafting;

import com.customrpg.utils.Explain;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.*;

/** config/potions.yml. A bottle with a mistake is left out and reported, the others stay. */
public final class PotionCatalog {
    public enum Type { HEALTH, MANA, DRINK }
    /** @param level 1 is the ordinary strength */
    public record Effect(String id, int seconds, int level) {}
    public record Potion(String id, String name, String about, Type type, double restore, List<Effect> effects, int color, int makes, List<Need> needs) {}
    private static final List<String> KEYS = List.of("name", "about", "kind", "restore", "effects", "color", "makes", "needs");
    private static final Map<String, String> EFFECTS = Map.ofEntries(Map.entry("speed", "跑得快"), Map.entry("haste", "手腳快"), Map.entry("jump_boost", "跳得高"), Map.entry("slow_falling", "慢慢落"),
            Map.entry("night_vision", "夜視"), Map.entry("fire_resistance", "不怕火"), Map.entry("water_breathing", "水裡憋氣"), Map.entry("dolphins_grace", "游得快"), Map.entry("invisibility", "看不見你"),
            Map.entry("nausea", "頭暈"), Map.entry("glowing", "發亮"), Map.entry("luck", "好運"), Map.entry("conduit_power", "水下看得清"), Map.entry("slowness", "走得慢"), Map.entry("blindness", "看不見路"));
    private final Map<String, Potion> potions = new LinkedHashMap<>();
    private final List<String> problems = new ArrayList<>();
    private final double cooldown;

    /** @param known whether an item of the workshop exists */
    public PotionCatalog(ConfigurationSection file, java.util.function.Predicate<String> known) {
        double seconds = file.getDouble("cooldown-seconds", 15);
        cooldown = seconds >= 1 && seconds <= 3600 ? seconds : 15;
        if (cooldown != seconds) problems.add("cooldown-seconds 要在 1 到 3600 之間，先當成 15");
        ConfigurationSection root = file.getConfigurationSection("potions");
        if (root == null) { problems.add("potions：整段不見了，今天沒有藥水"); return; }
        for (String id : root.getKeys(false)) {
            try { potions.put(id, read(id, root.getConfigurationSection(id), known)); }
            catch (RuntimeException error) { problems.add(id + "，" + Explain.why(error)); }
        }
    }
    private static Potion read(String id, ConfigurationSection s, java.util.function.Predicate<String> known) {
        if (s == null || !id.matches("[a-z][a-z0-9_]{1,40}")) throw bad("代號只能用小寫英文、數字和底線，底下要有內容");
        for (String key : s.getKeys(false)) if (!KEYS.contains(key)) throw bad("不認得「" + key + "」這一欄");
        String name = s.getString("name", ""), color = s.getString("color", "");
        if (name.isBlank()) throw bad("沒有寫 name");
        if (!color.matches("#[0-9a-fA-F]{6}")) throw bad("color 要寫成 '#RRGGBB'");
        Type type = Arrays.stream(Type.values()).filter(t -> t.name().equalsIgnoreCase(s.getString("kind", ""))).findFirst().orElseThrow(() -> bad("kind 要是 health、mana 或 drink"));
        double restore = s.getDouble("restore");
        if (type != Type.DRINK && !(restore > 0 && restore <= 10000)) throw bad("restore 要大於 0");
        int makes = s.getInt("makes", 1);
        if (makes < 1 || makes > 8) throw bad("makes 要在 1 到 8 之間");
        List<Need> needs = s.getStringList("needs").stream().map(Need::parse).toList();
        for (Need need : needs) if (!usable(need.refs().getFirst(), known)) throw bad("沒有「" + need.refs().getFirst() + "」這種材料");
        int parts = needs.stream().mapToInt(Need::amount).sum();
        if (parts < 2 || parts > 9) throw bad("needs 要兩格到九格，現在是 " + parts + " 格");
        if (needs.stream().noneMatch(need -> need.refs().getFirst().startsWith("material:"))) throw bad("needs 至少要一種怪物素材");
        if (needs.stream().filter(need -> need.refs().getFirst().equals("vanilla:glass_bottle")).mapToInt(Need::amount).sum() != makes) throw bad("做 " + makes + " 瓶就要 " + makes + " 個玻璃瓶");
        return new Potion(id, name, s.getString("about", ""), type, restore, type == Type.DRINK ? effects(s.getConfigurationSection("effects")) : List.of(),
                Integer.parseInt(color.substring(1), 16), makes, needs);
    }
    private static boolean usable(String ref, java.util.function.Predicate<String> known) {
        if (!ref.startsWith("vanilla:")) return known.test(ref);
        Material material = Material.matchMaterial(ref.substring(8));
        return material != null && material.isItem() && !material.isAir();
    }
    private static List<Effect> effects(ConfigurationSection s) {
        if (s == null || s.getKeys(false).isEmpty()) throw bad("飲料要寫 effects");
        List<Effect> effects = new ArrayList<>();
        for (String id : s.getKeys(false)) {
            if (!EFFECTS.containsKey(id)) throw bad("effects 沒有「" + id + "」，能用的有 " + String.join("、", new TreeSet<>(EFFECTS.keySet())));
            List<Integer> numbers = s.isList(id) ? s.getIntegerList(id) : List.of(s.getInt(id));
            int seconds = numbers.isEmpty() ? 0 : numbers.getFirst(), level = numbers.size() > 1 ? numbers.get(1) : 1;
            if (seconds < 1 || seconds > 3600 || level < 1 || level > 3) throw bad("effects." + id + " 要寫秒數（1 到 3600），或 [秒數, 等級]");
            effects.add(new Effect(id, seconds, level));
        }
        return effects;
    }
    private static IllegalArgumentException bad(String text) { return new IllegalArgumentException(text); }

    static String label(Effect effect) { return EFFECTS.get(effect.id) + (effect.level > 1 ? " " + effect.level : "") + " " + (effect.seconds >= 120 && effect.seconds % 60 == 0 ? effect.seconds / 60 + " 分鐘" : effect.seconds + " 秒"); }
    public Map<String, Potion> potions() { return Collections.unmodifiableMap(potions); }
    public List<String> problems() { return problems; }
    public long cooldownMillis() { return Math.round(cooldown * 1000); }
}
