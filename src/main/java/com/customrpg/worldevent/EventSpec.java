package com.customrpg.worldevent;

import com.customrpg.rewards.Reward;
import com.customrpg.utils.Explain;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.configuration.ConfigurationSection;

import java.util.*;

/**
 * One event as config/world_events.yml describes it. Everything an owner may want to change without programming.
 *
 * @param place battlefield, wild, road, player or world: what {@link Sites} looks for
 * @param large never at the same time as another large one
 * @param patience seconds until somebody has to be there; @param seconds how long it may last after that
 * @param settings the whole block, for numbers and texts only this event knows
 */
public record EventSpec(String id, boolean enabled, String name, TextColor color, Rarity rarity, boolean large, int players, String place,
                        int patience, int seconds, String announce, Pay pay, ConfigurationSection settings) {
    public enum Rarity {
        COMMON("常見", 10), UNCOMMON("少見", 5), RARE("稀有", 2);
        public final String label;
        public final int weight;
        Rarity(String label, int weight) { this.label = label; this.weight = weight; }
    }
    /** Items an event of at least this level may give. The strongest band that fits is used. */
    public record Band(int level, List<Reward.Entry> items) {}
    /** @param xp share of the experience that the player's own level takes; @param emeralds amount for a beginner, it grows with the level */
    public record Pay(double xp, int emeralds, Map<String, Integer> wallet, List<Band> loot) {
        List<Reward.Entry> items(int level) {
            List<Reward.Entry> items = List.of();
            for (Band band : loot) if (band.level <= level) items = band.items;
            return items;
        }
    }
    static final Set<String> PLACES = Set.of("battlefield", "wild", "road", "player", "world");

    static EventSpec read(String id, ConfigurationSection row) {
        try {
            String place = row.getString("place", "wild");
            if (!PLACES.contains(place)) throw new IllegalArgumentException("place 只能是 " + new TreeSet<>(PLACES) + "，不是 " + place);
            TextColor color = TextColor.fromHexString(row.getString("color", "#E8B84B"));
            if (color == null) throw new IllegalArgumentException("color 要寫成 '#RRGGBB'");
            int players = row.getInt("players", 1), patience = row.getInt("wait-seconds", 300), seconds = row.getInt("minutes", 8) * 60;
            if (players < 1 || patience < 10 || seconds < 30) throw new IllegalArgumentException("players、wait-seconds、minutes 太小");
            return new EventSpec(id, row.getBoolean("enabled", true), text(row, "name"), color, Explain.word(Rarity.class, "rarity", row.getString("rarity", "common")),
                    row.getBoolean("large"), players, place, patience, seconds, text(row, "announce"), pay(row.getConfigurationSection("reward")), row);
        } catch (IllegalArgumentException error) { throw new IllegalArgumentException("config/world_events.yml 的 events." + id + "：" + Explain.why(error), error); }
    }
    private static Pay pay(ConfigurationSection row) {
        if (row == null) return new Pay(0, 0, Map.of(), List.of());
        Map<String, Integer> wallet = new LinkedHashMap<>();
        var currency = row.getConfigurationSection("wallet");
        if (currency != null) for (String key : currency.getKeys(false)) {
            if (!Wallets.NAMES.containsKey(key)) throw new IllegalArgumentException("沒有這種貨幣：" + key);
            wallet.put(key, currency.getInt(key));
        }
        List<Band> loot = new ArrayList<>();
        var bands = row.getConfigurationSection("loot");
        if (bands != null) for (String level : bands.getKeys(false))
            loot.add(new Band(Integer.parseInt(level), bands.getStringList(level).stream().map(Reward.Entry::parse).toList()));
        loot.sort(Comparator.comparingInt(Band::level));
        double xp = row.getDouble("xp");
        if (xp < 0 || xp > 3 || row.getInt("emeralds") < 0) throw new IllegalArgumentException("reward 的 xp 要在 0 到 3 之間，emeralds 不能是負的");
        return new Pay(xp, row.getInt("emeralds"), Map.copyOf(wallet), List.copyOf(loot));
    }
    private static String text(ConfigurationSection row, String key) {
        String text = row.getString(key, "");
        if (text.isBlank()) throw new IllegalArgumentException("少了 " + key);
        return text;
    }
    public int number(String key, int fallback) { return settings.getInt(key, fallback); }
    public List<String> lines(String key) { return settings.getStringList(key); }
    /** One of several lines, or an empty text. */
    public String line(String key) {
        var lines = lines(key);
        return lines.isEmpty() ? settings.getString(key, "") : lines.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(lines.size()));
    }
}
