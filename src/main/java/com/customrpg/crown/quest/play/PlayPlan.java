package com.customrpg.crown.quest.play;

import com.customrpg.crown.CrownData.Area;
import com.customrpg.crown.CrownData.Levels;
import com.customrpg.crown.CrownData.Point;
import com.customrpg.utils.Explain;
import org.bukkit.configuration.ConfigurationSection;

import java.util.*;

/**
 * One scene as crown/plays.yml describes it. What happens in it is written in the class of its kind.
 *
 * @param before how many lines of the talk come before it, where the step is a talk; the others follow afterwards
 * @param cue    name of its music in crown/music.yml, or empty
 * @param start  where it begins
 * @param area   whoever is inside takes part, and ordinary monsters stay out
 * @param levels of its foes
 * @param end    told when it is over
 * @param foes   groups of monsters by name, every kind as often as it comes
 * @param texts  whatever else is said, by name; of several lines one is chosen
 * @param people looks of the characters it brings along, or null
 */
public record PlayPlan(int step, String kind, int before, String cue, Point start, Area area, Levels levels, List<Stage> stages, List<String> end,
                       Map<String, List<String>> foes, Map<String, List<String>> texts, ConfigurationSection people) {
    /**
     * @param goal  what to do, one short sentence for the panel
     * @param start where to go for it
     * @param tell  told when it begins
     * @param hints for those who do not get on, one after the other
     */
    public record Stage(String id, String goal, Point start, List<String> tell, List<String> hints) {}

    private static final Set<String> FIELDS = Set.of("kind", "before", "cue", "start", "area", "levels", "stages", "end", "foes", "texts", "people"),
            STAGE = Set.of("goal", "start", "tell", "hints"), AREA = Set.of("at", "radius", "height");
    private static final int MOST = 12;

    /** @param usual levels of the monsters of that place; @throws IllegalArgumentException with the reason for the owner of the file */
    static PlayPlan read(int step, ConfigurationSection row, Levels usual) {
        Explain.only(row, "", FIELDS);
        String kind = row.getString("kind");
        if (kind == null) throw Explain.missing("kind");
        Point start = point(row, "start");
        if (start == null) throw Explain.missing("start");
        var levels = row.getIntegerList("levels");
        List<Stage> stages = new ArrayList<>();
        for (String id : section(row, "stages").getKeys(false)) {
            var stage = section(row, "stages." + id);
            Explain.only(stage, "stages." + id + ".", STAGE);
            String goal = stage.getString("goal", "");
            if (goal.isBlank()) throw Explain.missing("stages." + id + ".goal");
            Point from = point(stage, "start");
            stages.add(new Stage(id, goal, from == null ? start : from, lines(stage, "tell"), lines(stage, "hints")));
        }
        Map<String, List<String>> foes = new LinkedHashMap<>(), texts = new LinkedHashMap<>();
        if (row.isConfigurationSection("foes")) for (String name : section(row, "foes").getKeys(false)) foes.put(name, group("foes." + name, lines(row, "foes." + name)));
        if (row.isConfigurationSection("texts")) for (String name : section(row, "texts").getKeys(false)) {
            var said = lines(row, "texts." + name);
            if (said.isEmpty()) throw Explain.missing("texts." + name);
            texts.put(name, said);
        }
        return new PlayPlan(step, kind, row.getInt("before"), row.getString("cue", ""), start, area(section(row, "area")), levels.size() == 2 ? new Levels(levels.get(0), levels.get(1)) : usual,
                List.copyOf(stages), lines(row, "end"), Collections.unmodifiableMap(foes), Collections.unmodifiableMap(texts), row.getConfigurationSection("people"));
    }
    private static ConfigurationSection section(ConfigurationSection row, String key) {
        var found = row.getConfigurationSection(key);
        if (found == null) throw Explain.missing(key);
        return found;
    }
    private static Point point(ConfigurationSection row, String key) {
        if (!row.contains(key)) return null;
        var at = row.getDoubleList(key);
        if (at.size() != 3) throw new IllegalArgumentException(key + " 要寫成 [x, y, z]");
        return new Point(at.get(0), at.get(1), at.get(2), 0);
    }
    private static Area area(ConfigurationSection row) {
        Explain.only(row, "area.", AREA);
        var at = row.getDoubleList("at");
        var height = row.getDoubleList("height");
        if (at.size() != 2 || height.size() != 2 || height.get(0) >= height.get(1)) throw new IllegalArgumentException("area 要寫成 {at: [x, z], radius: 半徑, height: [最低, 最高]}");
        Explain.within("area.radius", row.getDouble("radius"), 4, 120);
        return new Area(at.get(0), at.get(1), row.getDouble("radius"), height.get(0), height.get(1));
    }
    /** One line may stand without a list. */
    private static List<String> lines(ConfigurationSection row, String key) { return row.isList(key) ? List.copyOf(row.getStringList(key)) : row.contains(key) ? List.of(row.getString(key, "")) : List.of(); }
    /** {@code faceless_scout*3} becomes three of them. */
    private static List<String> group(String key, List<String> written) {
        List<String> all = new ArrayList<>();
        for (String entry : written) {
            String[] parts = entry.trim().split("\\*");
            if (parts.length > 2 || parts.length == 2 && !parts[1].matches("\\d{1,2}")) throw new IllegalArgumentException(key + "：「" + entry + "」要寫成 怪物代號 或 怪物代號*隻數");
            all.addAll(Collections.nCopies(parts.length == 2 ? Integer.parseInt(parts[1]) : 1, parts[0]));
        }
        Explain.within(key + " 的隻數", all.size(), 1, MOST);
        return List.copyOf(all);
    }
    public int stage(String id) { for (int i = 0; i < stages.size(); i++) if (stages.get(i).id.equals(id)) return i; return -1; }
}
