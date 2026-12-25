package com.customrpg.crown;

import com.customrpg.utils.Explain;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.*;

/**
 * The map of 《碎冠紀元》 as its generator describes it ({@code crown/crown-era-data.yml}, written by src/yamlout.py),
 * completed with what only the plugin decides ({@code crown/story.yml}: levels, depths, camps). Immutable, no server needed.
 */
public final class CrownData {
    public record Point(double x, double y, double z, float yaw) {
        /** The middle of the block, where a player or an actor is put. */
        public Location in(World world) { return new Location(world, x + .5, y, z + .5, yaw, 0); }
        public double distance(double atX, double atZ) { return Math.hypot(atX - x - .5, atZ - z - .5); }
    }
    /** A standing cylinder. */
    public record Area(double x, double z, double radius, double minY, double maxY) {
        public boolean contains(double atX, double atY, double atZ) {
            return atY >= minY && atY <= maxY && distance(atX, atZ) <= radius;
        }
        public double distance(double atX, double atZ) { return Math.hypot(atX - x, atZ - z); }
    }
    public record Levels(int min, int max) {
        public Levels {
            if (min < 1 || max < min || max > 60) throw new IllegalArgumentException("等級要寫成 [最低, 最高]，都在 1 到 60 之間，現在是 [" + min + ", " + max + "]");
        }
        public int clamp(int level) { return Math.clamp(level, min, max); }
    }
    public enum PlaceType {
        VILLAGE, CASTLE, REST, HIDDEN, DUNGEON, BATTLEFIELD, RUINED_CITY, FINAL_DUNGEON;
        /** People live here: nobody fights inside. */
        public boolean town() { return ordinal() <= HIDDEN.ordinal(); }
    }
    public record Place(String id, String name, int order, PlaceType type, int difficulty, Point arrive, String race, String alliance, Area area) {}
    public record MobArea(String id, String name, int difficulty, Area area, int capacity, List<Point> points, Levels levels) {}
    public record Boss(String id, String name, int difficulty, Point at, Point entry, double radius, String intro, int level, String area) {}
    public record Npc(String id, String name, Point at, String idle) {}
    public record Waystone(String id, String name, Point at) {}
    /** Nobody passes the box before reaching the step. */
    public record Gate(String id, String name, Point min, Point max, Point back, int unlockStep) {
        public boolean contains(double x, double y, double z) {
            return x >= min.x && x < max.x + 1 && y >= min.y && y < max.y + 1 && z >= min.z && z < max.z + 1;
        }
    }
    public enum Goal { TALK, REACH, KILL, BOSS }
    public record Step(int number, String chapter, String title, Goal goal, String objective, String place, Point target, double radius,
                       String npc, String area, String boss, int count, List<String> dialogue, List<String> done) {}
    /** One of the roadside spots. Kinds repeat, numbers do not. */
    public record Spot(int number, String kind, Point at) {}
    public record Pedestal(String race, String name, Point at) {}
    public record Stele(int number, String name, Point at) {}
    /** A quiet circle inside dangerous land, such as the tents behind a battlefield. */
    public record Camp(String id, String name, Area area) {}

    private static final String MAP = "crown-era-data.yml", STORY = "story.yml";
    private final Point spawn;
    private final String worldFolder;
    private final Map<String, Place> places = new LinkedHashMap<>();
    private final Map<String, MobArea> areas = new LinkedHashMap<>();
    private final Map<String, Boss> bosses = new LinkedHashMap<>();
    private final Map<String, Npc> npcs = new LinkedHashMap<>();
    private final Map<String, Waystone> waystones = new LinkedHashMap<>();
    private final Map<String, Gate> gates = new LinkedHashMap<>();
    private final Map<String, Point> special = new LinkedHashMap<>();
    private final Map<String, Camp> camps = new LinkedHashMap<>();
    private final List<Step> steps = new ArrayList<>();
    private final List<Spot> spots = new ArrayList<>();
    private final List<Pedestal> pedestals = new ArrayList<>();
    private final List<Stele> steles = new ArrayList<>();
    private final Map<Integer, Levels> wild = new HashMap<>();
    /** What is being read, for the complaint when it is wrong. */
    private String reading = MAP + " 的 map";

    /** @param map what the generator wrote; @param story what the plugin adds */
    public CrownData(YamlConfiguration map, YamlConfiguration story) {
        try {
            ConfigurationSection head = need(map, MAP, "map");
            worldFolder = head.getString("world_folder", "crown_era");
            spawn = point(head.get("spawn"), "map.spawn");
            for (var row : rows(map, "races")) pedestals.add(new Pedestal(text(row, "id"), text(row, "name"), point(row, "races")));
            for (var row : rows(map, "talents")) steles.add(new Stele(number(row, "id"), text(row, "name"), point(row, "talents")));
            for (var row : rows(map, "locations")) {
                String id = text(row, "id");
                var circle = child(row, "area");
                var height = circle.get("y") instanceof List<?> y && y.size() == 2 ? y : List.of(-64, 320);
                var center = (List<?>) circle.get("center");
                places.put(id, new Place(id, text(row, "name"), number(row, "order"), Explain.word(PlaceType.class, "type", text(row, "type")),
                        number(row, "difficulty"), point(row.get("arrive"), id), textOr(row, "race", ""), textOr(row, "alliance", ""),
                        new Area(real(center.get(0)), real(center.get(1)), real(circle.get("radius")), real(height.get(0)), real(height.get(1)))));
            }
            for (String id : need(story, STORY, "difficulty").getKeys(false))
                wild.put(level(id), levels(story.getIntegerList("difficulty." + id), "difficulty." + id));
            for (var row : rows(map, "mob_areas")) {
                String id = text(row, "id");
                var center = point(row.get("center"), id);
                var extra = need(story, STORY, "areas." + id);
                var height = extra.getIntegerList("height");
                if (height.size() != 2) throw new IllegalArgumentException(STORY + " 的 areas." + id + ".height 要寫成 [最低, 最高]");
                List<Point> points = new ArrayList<>();
                for (Object at : (List<?>) row.get("spawn_points")) points.add(point(at, id));
                areas.put(id, new MobArea(id, text(row, "name"), number(row, "difficulty"),
                        new Area(center.x, center.z, real(row.get("radius")), height.get(0), height.get(1)),
                        number(row, "max_alive"), List.copyOf(points), levels(extra.getIntegerList("levels"), "areas." + id + ".levels")));
            }
            for (var row : rows(map, "bosses")) {
                String id = text(row, "id");
                var extra = need(story, STORY, "bosses." + id);
                Explain.within(STORY + " 的 bosses." + id + ".level", extra.getInt("level"), 1, 60);
                bosses.put(id, new Boss(id, text(row, "name"), number(row, "difficulty"), point(row.get("pos"), id), point(row.get("arena_entry"), id),
                        real(row.get("arena_radius")), text(row, "intro"), extra.getInt("level"), extra.getString("area", "")));
            }
            for (var row : rows(map, "npcs")) npcs.put(text(row, "id"), new Npc(text(row, "id"), text(row, "name"), point(row.get("pos"), "npcs"), textOr(row, "idle_line", "")));
            for (var row : rows(map, "waystones")) waystones.put(text(row, "id"), new Waystone(text(row, "id"), text(row, "name"), point(row, "waystones")));
            for (var row : rows(map, "gates")) {
                var box = child(row, "box");
                gates.put(text(row, "id"), new Gate(text(row, "id"), text(row, "name"), point(box.get("min"), "gates"), point(box.get("max"), "gates"),
                        point(row.get("send_back_to"), "gates"), number(row, "unlock_step")));
            }
            for (var row : rows(map, "special")) special.put(text(row, "id"), point(row, "special"));
            for (var row : rows(map, "quests")) steps.add(new Step(number(row, "step"), text(row, "chapter"), text(row, "title"),
                    Explain.word(Goal.class, "type", text(row, "type")), text(row, "objective"), text(row, "place"), point(row.get("target"), "quests"),
                    row.containsKey("radius") ? real(row.get("radius")) : 4, textOr(row, "npc", ""), textOr(row, "mob_area", ""), textOr(row, "boss", ""),
                    row.containsKey("count") ? number(row, "count") : 1, lines(row.get("dialogue")), lines(row.get("on_complete"))));
            for (var row : rows(map, "points_of_interest")) spots.add(new Spot(spots.size() + 1, text(row, "name"), point(row, "points_of_interest")));
            var quiet = story.getConfigurationSection("camps");
            if (quiet != null) for (String id : quiet.getKeys(false)) {
                reading = STORY + " 的 camps." + id + ".at";
                var at = quiet.getDoubleList(id + ".at");
                camps.put(id, new Camp(id, quiet.getString(id + ".name", id), new Area(at.get(0), at.get(1), quiet.getDouble(id + ".radius"),
                        at.size() > 2 ? at.get(2) : -64, at.size() > 3 ? at.get(3) : 320)));
            }
        } catch (RuntimeException broken) {
            String why = Explain.why(broken);
            // These sentences name their own file.
            throw new IllegalArgumentException(why.startsWith(MAP) || why.startsWith(STORY) ? why : reading + "：" + why, broken);
        }
        check();
    }

    /** Broken references must show up on start, not when a player reaches chapter three. */
    private void check() {
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            if (step.number != i + 1) throw new IllegalArgumentException(MAP + " 的 quests：step 要照 1、2、3 排，第 " + (i + 1) + " 筆寫的是 " + step.number);
            boolean known = switch (step.goal) {
                case TALK -> npcs.containsKey(step.npc);
                case KILL -> areas.containsKey(step.area) && step.count > 0;
                case BOSS -> bosses.containsKey(step.boss);
                case REACH -> step.radius > 0;
            };
            if (!known) throw new IllegalArgumentException(MAP + " 的 quests 第 " + step.number + " 步：" + switch (step.goal) {
                case TALK -> "地圖上沒有人物「" + step.npc + "」";
                case KILL -> "地圖上沒有怪物區「" + step.area + "」，或 count 不到 1";
                case BOSS -> "地圖上沒有首領「" + step.boss + "」";
                case REACH -> "radius 要大於 0";
            });
        }
        if (steps.isEmpty() || places.isEmpty()) throw new IllegalArgumentException(MAP + " 少了 quests 或 locations");
    }

    public String worldFolder() { return worldFolder; }
    public Point spawn() { return spawn; }
    public Map<String, Place> places() { return Collections.unmodifiableMap(places); }
    public Map<String, MobArea> areas() { return Collections.unmodifiableMap(areas); }
    public Map<String, Boss> bosses() { return Collections.unmodifiableMap(bosses); }
    public Map<String, Npc> npcs() { return Collections.unmodifiableMap(npcs); }
    public Map<String, Waystone> waystones() { return Collections.unmodifiableMap(waystones); }
    public Map<String, Gate> gates() { return Collections.unmodifiableMap(gates); }
    public Map<String, Point> special() { return Collections.unmodifiableMap(special); }
    public Map<String, Camp> camps() { return Collections.unmodifiableMap(camps); }
    public List<Spot> spots() { return Collections.unmodifiableList(spots); }
    public List<Pedestal> pedestals() { return Collections.unmodifiableList(pedestals); }
    public List<Stele> steles() { return Collections.unmodifiableList(steles); }
    public List<Step> steps() { return Collections.unmodifiableList(steps); }
    public int lastStep() { return steps.size(); }
    /** Null before the first and after the last step. */
    public Step step(int number) { return number < 1 || number > steps.size() ? null : steps.get(number - 1); }
    /** What open country near a place of this difficulty is worth. */
    public Levels wild(int difficulty) { return wild.getOrDefault(difficulty, new Levels(1, 3)); }
    /** The place whose centre is nearest, dungeons under the ground not counted. */
    public Place nearestPlace(double x, double z) {
        return places.values().stream().filter(p -> p.type != PlaceType.FINAL_DUNGEON)
                .min(Comparator.comparingDouble(p -> p.area.distance(x, z) - p.area.radius)).orElseThrow();
    }

    private int level(String id) { reading = STORY + " 的 difficulty"; return Integer.parseInt(id); }
    private Levels levels(List<Integer> pair, String where) {
        reading = STORY + " 的 " + where;
        if (pair.size() != 2) throw new IllegalArgumentException("要寫成 [最低, 最高]");
        return new Levels(pair.get(0), pair.get(1));
    }
    private static ConfigurationSection need(ConfigurationSection root, String file, String path) {
        var section = root.getConfigurationSection(path);
        if (section == null) throw new IllegalArgumentException(file + " 少了 " + path + "，或它底下沒有內容");
        return section;
    }
    /** The rows of a list of the map data. Notes which one is being read. */
    private Iterable<Map<?, ?>> rows(ConfigurationSection root, String path) {
        int[] number = {0};
        return () -> root.getMapList(path).stream().peek(row ->
                reading = MAP + " 的 " + path + " 第 " + ++number[0] + " 筆" + (row.get("id") == null ? "" : "（" + row.get("id") + "）")).iterator();
    }
    private static Map<?, ?> child(Map<?, ?> row, String key) {
        if (row.get(key) instanceof Map<?, ?> map) return map;
        throw Explain.missing(key);
    }
    private static String text(Map<?, ?> row, String key) {
        Object value = row.get(key);
        if (value == null) throw Explain.missing(key);
        return value.toString();
    }
    private static String textOr(Map<?, ?> row, String key, String fallback) { return row.get(key) == null ? fallback : row.get(key).toString(); }
    private static int number(Map<?, ?> row, String key) {
        if (row.get(key) instanceof Number n) return (int) n.doubleValue();
        throw row.get(key) == null ? Explain.missing(key) : new IllegalArgumentException(key + " 要寫數字，現在是「" + row.get(key) + "」");
    }
    private static double real(Object value) {
        if (value instanceof Number n) return n.doubleValue();
        throw new IllegalArgumentException(value == null ? "少寫了一個數字" : "該寫數字的地方寫了「" + value + "」");
    }
    private static List<String> lines(Object value) { return value instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of(); }
    private static Point point(Object value, String where) {
        if (value instanceof ConfigurationSection s) return new Point(s.getDouble("x"), s.getDouble("y"), s.getDouble("z"), (float) s.getDouble("yaw"));
        if (value instanceof Map<?, ?> m) return new Point(real(m.get("x")), real(m.get("y")), real(m.get("z")), m.get("yaw") == null ? 0 : (float) real(m.get("yaw")));
        if (value instanceof List<?> l && l.size() >= 3) return new Point(real(l.get(0)), real(l.get(1)), real(l.get(2)), 0);
        throw new IllegalArgumentException(where + " 的位置要寫成 {x, y, z} 或 [x, y, z]，現在是 " + value);
    }
}
