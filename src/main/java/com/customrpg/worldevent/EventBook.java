package com.customrpg.worldevent;

import com.customrpg.utils.Explain;
import org.bukkit.configuration.ConfigurationSection;

import java.util.*;
import java.util.function.Consumer;

/** config/world_events.yml: how often something happens, where the story map has room for it, and every event. */
public record EventBook(boolean enabled, int from, int to, int most, boolean elsewhere, Map<String, EventSpec> events, List<Spot> spots, List<Road> roads) {
    /** A clearing on the story map. @param kind battlefield or wild; @param area monster area whose boss must not be fighting, or empty */
    public record Spot(String id, String kind, String area, double x, double y, double z) {}
    /** A stretch of road, one point every ten blocks or so. */
    public record Road(String id, String name, List<double[]> points) {
        double[] middle() { return points.get(points.size() / 2); }
    }

    /** One broken block is reported and left out; the others still work. */
    public static EventBook read(ConfigurationSection file, Set<String> known, Consumer<String> problem) {
        ConfigurationSection root = file.getConfigurationSection("world-events");
        if (root == null) { problem.accept("config/world_events.yml 少了 world-events"); root = file.createSection("world-events"); }
        var every = root.getIntegerList("every-minutes");
        if (every.size() != 2 || every.get(0) < 1 || every.get(1) < every.get(0)) { problem.accept("world-events.every-minutes 要寫成 [最短, 最長]，先用 [20, 40]"); every = List.of(20, 40); }
        Map<String, EventSpec> events = new LinkedHashMap<>();
        for (String id : keys(root, "events")) try {
            if (!known.contains(id)) throw new IllegalArgumentException("config/world_events.yml 的 events." + id + "：程式裡沒有這個事件");
            events.put(id, EventSpec.read(id, section(root, "events." + id)));
        } catch (RuntimeException error) { problem.accept(Explain.why(error)); }
        List<Spot> spots = new ArrayList<>();
        for (String id : keys(root, "sites")) try {
            var row = section(root, "sites." + id);
            var at = row.getDoubleList("at");
            if (at.size() != 3) throw new IllegalArgumentException("at 要寫成 [x, y, z]");
            spots.add(new Spot(id, row.getString("type", "wild"), row.getString("area", ""), at.get(0), at.get(1), at.get(2)));
        } catch (RuntimeException error) { problem.accept("config/world_events.yml 的 sites." + id + "：" + Explain.why(error)); }
        List<Road> roads = new ArrayList<>();
        for (String id : keys(root, "roads")) try {
            var row = section(root, "roads." + id);
            List<double[]> points = new ArrayList<>();
            for (Object point : Objects.requireNonNull(row.getList("points"), "少了 points")) {
                var at = (List<?>) point;
                points.add(new double[]{((Number) at.get(0)).doubleValue(), ((Number) at.get(1)).doubleValue(), ((Number) at.get(2)).doubleValue()});
            }
            if (points.size() < 4) throw new IllegalArgumentException("至少要四個點");
            roads.add(new Road(id, row.getString("name", id), List.copyOf(points)));
        } catch (RuntimeException error) { problem.accept("config/world_events.yml 的 roads." + id + "：" + Explain.why(error)); }
        return new EventBook(root.getBoolean("enabled", true), every.get(0), every.get(1), Math.max(1, root.getInt("most-at-once", 2)),
                root.getBoolean("other-worlds", true), events, List.copyOf(spots), List.copyOf(roads));
    }
    private static Set<String> keys(ConfigurationSection root, String path) {
        var section = root.getConfigurationSection(path);
        return section == null ? Set.of() : section.getKeys(false);
    }
    private static ConfigurationSection section(ConfigurationSection root, String path) {
        var section = root.getConfigurationSection(path);
        if (section == null) throw new IllegalArgumentException("config/world_events.yml 的 " + path + " 不是一個區塊");
        return section;
    }
}
