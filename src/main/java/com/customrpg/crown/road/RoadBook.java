package com.customrpg.crown.road;

import com.customrpg.crown.CrownMap;
import com.customrpg.rewards.Reward;
import com.customrpg.utils.Explain;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Reads crown/roadside.yml. A broken entry is named in {@link #problems()} and left out, the rest goes on. */
final class RoadBook {
    record Blessing(String name, double heal, List<String> effects, int seconds) {}
    record Tale(String figure, List<String> lines) {}
    record Riddle(List<String> question, String right, List<String> wrong, String after) {}
    /** One name is the right one. @param clues what the ghost still knows; @param others wrong names with what stands on their stones */
    record Lost(String name, String epitaph, List<String> clues, Map<String, String> others) {}
    record Dish(String name, String item, String colour, String line, String blessing) {}
    record Wish(double chance, String line, List<Reward.Entry> items) {}
    private record Band(int upTo, List<String> foes, List<Reward.Entry> bounty) {}
    private interface Reader<T> { T read(ConfigurationSection row); }

    private final List<String> problems = new ArrayList<>();
    private final Map<String, Place> places = new LinkedHashMap<>();
    private final Map<String, String> texts = new HashMap<>();
    private final Map<String, Blessing> blessings = new HashMap<>();
    private final Map<String, Integer> rest = new HashMap<>();
    private final List<Band> bands;
    final List<Tale> tales;
    final List<Riddle> riddles;
    final List<Lost> lost;
    final List<Dish> dishes;
    final List<Wish> wishes;
    final List<String> plates;
    final ConfigurationSection people;
    final double share;

    RoadBook(YamlConfiguration yaml, CrownMap map, World world) {
        for (String key : section(yaml, "rest").getKeys(false)) rest.put(key, Math.max(0, yaml.getInt("rest." + key)));
        share = yaml.getDouble("share", .05);
        for (String id : section(yaml, "blessings").getKeys(false)) entry("blessings." + id, yaml.getConfigurationSection("blessings." + id),
                row -> blessings.put(id, new Blessing(need(row, "name"), row.getDouble("heal"), row.getStringList("effects"), row.getInt("seconds", 600))));
        bands = list(yaml, "levels", row -> new Band(row.getInt("up-to"), row.getStringList("foes"), row.getStringList("bounty").stream().map(Reward.Entry::parse).toList()));
        tales = list(yaml, "tales", row -> new Tale(need(row, "figure"), lines(row, "lines")));
        riddles = list(yaml, "riddles", row -> new Riddle(lines(row, "ask"), need(row, "right"), lines(row, "wrong"), need(row, "after")));
        dishes = list(yaml, "dishes", row -> new Dish(need(row, "name"), need(row, "item"), need(row, "colour"), need(row, "line"), need(row, "blessing")));
        wishes = list(yaml, "wishes", row -> new Wish(row.getDouble("chance"), need(row, "line"), row.getStringList("items").stream().map(Reward.Entry::parse).toList()));
        lost = list(yaml, "lost-names", row -> {
            Map<String, String> others = new LinkedHashMap<>();
            var stones = section(row, "others");
            stones.getKeys(false).forEach(name -> others.put(name, stones.getString(name)));
            return new Lost(need(row, "name"), need(row, "epitaph"), lines(row, "clues"), others);
        });
        plates = yaml.getStringList("plates");
        people = section(yaml, "people");
        var words = section(yaml, "texts");
        for (String key : words.getKeys(true)) if (words.isString(key)) texts.put(key, words.getString(key));
        for (var spot : map.data().spots()) {
            String path = "spots." + spot.number();
            entry(path, yaml.getConfigurationSection(path), row -> {
                var kind = Place.Kind.of(spot.kind());
                if (kind == null) throw new IllegalArgumentException("插件不認得地圖上的「" + spot.kind() + "」");
                places.put("" + spot.number(), place("" + spot.number(), kind, row, map, world));
            });
        }
        entry("hen", yaml.getConfigurationSection("hen"), row -> places.put("hen", place("hen", Place.Kind.HEN, row, map, world)));
        for (Dish dish : dishes) if (!blessings.containsKey(dish.blessing)) problems.add("roadside.yml 的 dishes：blessings 裡沒有「" + dish.blessing + "」");
    }
    private Place place(String id, Place.Kind kind, ConfigurationSection row, CrownMap map, World world) {
        Location middle = block(row.getIntegerList("at"), world);
        Vector faces = switch (row.getString("faces", "")) {
            case "south" -> new Vector(0, 0, 1); case "north" -> new Vector(0, 0, -1); case "east" -> new Vector(1, 0, 0); case "west" -> new Vector(-1, 0, 0);
            default -> throw new IllegalArgumentException("faces 要寫 south、west、north 或 east，現在是「" + row.getString("faces", "") + "」");
        };
        List<Location> points = new ArrayList<>();
        for (Object point : row.getList("points", List.of())) points.add(block(((List<?>) point).stream().map(number -> ((Number) number).intValue()).toList(), world));
        Location person = row.contains("person") ? block(row.getIntegerList("person"), world) : null;
        if (person != null) person.setDirection(faces);
        var levels = map.zone(middle.getX(), middle.getY(), middle.getZ());
        return new Place(id, kind, kind.label, middle, faces, person, List.copyOf(points), List.copyOf(row.getIntegerList("tops")), (levels.minLevel() + levels.maxLevel()) / 2, UUID.randomUUID());
    }
    private static Location block(List<Integer> at, World world) {
        if (at.size() != 3) throw new IllegalArgumentException("位置要寫成 [x, y, z]，現在是 " + at);
        return new Location(world, at.get(0) + .5, at.get(1), at.get(2) + .5);
    }

    private interface Entry { void read(ConfigurationSection row); }
    private void entry(String path, ConfigurationSection row, Entry entry) {
        try {
            if (row == null) throw new IllegalArgumentException("沒有寫");
            entry.read(row);
        } catch (RuntimeException broken) { problems.add("roadside.yml 的 " + path + "：" + Explain.why(broken)); }
    }
    private <T> List<T> list(YamlConfiguration yaml, String path, Reader<T> reader) {
        List<T> found = new ArrayList<>();
        int number = 0;
        for (Map<?, ?> row : yaml.getMapList(path)) entry(path + " 第 " + ++number + " 筆", new MemoryConfiguration().createSection("row", row), section -> found.add(reader.read(section)));
        if (found.isEmpty()) problems.add("roadside.yml 的 " + path + " 是空的");
        return List.copyOf(found);
    }
    private static ConfigurationSection section(ConfigurationSection yaml, String path) {
        var found = yaml.getConfigurationSection(path);
        return found == null ? new MemoryConfiguration() : found;
    }
    private static String need(ConfigurationSection row, String key) {
        String value = row.getString(key);
        if (value == null) throw Explain.missing(key);
        return value;
    }
    private static List<String> lines(ConfigurationSection row, String key) {
        var found = row.getStringList(key);
        if (found.isEmpty()) throw Explain.missing(key);
        return found;
    }

    List<String> problems() { return Collections.unmodifiableList(problems); }
    Collection<Place> places() { return Collections.unmodifiableCollection(places.values()); }
    Place place(String id) { return places.get(id); }
    /** Values replace {0}, {1} and so on. */
    String text(String key, Object... values) {
        String found = texts.get(key);
        if (found == null) {
            problems.add("roadside.yml 少了 texts." + key);
            return "……";
        }
        for (int i = 0; i < values.length; i++) found = found.replace("{" + i + "}", String.valueOf(values[i]));
        return found;
    }
    Blessing blessing(String id) { return blessings.get(id); }
    Set<String> blessings() { return blessings.keySet(); }
    /** Minutes until a place has something to give again. */
    int rest(Place place) { return rest.getOrDefault(place.kind().key(), rest.getOrDefault("default", 90)); }
    private Band band(int level) { return bands.stream().filter(band -> level <= band.upTo).findFirst().orElse(bands.getLast()); }
    List<String> foes(int level) { return band(level).foes; }
    /** Something small that fits the level. */
    Reward bounty(int level) {
        var pool = band(level).bounty;
        return new Reward((int) Math.round(share * 100 * level), 0, pool.isEmpty() ? List.of() : List.of(pool.get(ThreadLocalRandom.current().nextInt(pool.size()))));
    }
}
