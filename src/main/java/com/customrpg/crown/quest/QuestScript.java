package com.customrpg.crown.quest;

import com.customrpg.rewards.Reward;
import com.customrpg.utils.Explain;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.*;

/**
 * What the plugin adds to the forty steps of the map ({@code crown/quests.yml}): rewards, conditions and the level a player
 * should have. A broken entry is named in {@link #problems()} and left out; the rest still works.
 */
public final class QuestScript {
    /** What must be done before a step counts. */
    public enum Need { NONE, RACE, TALENT }
    /**
     * @param choose one of these may be taken home
     * @param before lines spoken while the condition is not met; the others follow afterwards
     * @param hint the goal shown while the condition is not met
     * @param gift talent points handed over on arrival, needed to meet the condition
     * @param lesson how the things of this game work, said once when the step is done and its gift has been taken
     */
    public record Extra(Reward reward, List<String> choose, boolean compass, Need need, int before, String hint, int gift, List<String> lesson) {
        static final Extra NONE = new Extra(Reward.NONE, List.of(), false, Need.NONE, 0, "", 0, List.of());
    }
    private final Map<Integer, Extra> steps = new TreeMap<>();
    private final NavigableMap<Integer, Integer> levels = new TreeMap<>(Map.of(0, 1));
    private final List<String> problems = new ArrayList<>();

    public QuestScript(YamlConfiguration yaml, int lastStep) {
        each(yaml.getConfigurationSection("levels"), "levels", lastStep, (section, key, step) -> levels.put(step, section.getInt(key)));
        each(yaml.getConfigurationSection("steps"), "steps", lastStep, (section, key, step) -> steps.put(step, extra(section.getConfigurationSection(key))));
    }
    private interface Entry { void read(ConfigurationSection section, String key, int step); }
    private void each(ConfigurationSection section, String path, int lastStep, Entry entry) {
        if (section == null) { problems.add("quests.yml 少了 " + path); return; }
        for (String key : section.getKeys(false)) {
            try {
                int step = Integer.parseInt(key);
                if (step < 0 || step > lastStep) throw new IllegalArgumentException("主線只有 " + lastStep + " 步");
                entry.read(section, key, step);
            } catch (RuntimeException broken) { problems.add("quests.yml 的 " + path + "." + key + "：" + Explain.why(broken)); }
        }
    }
    private static Extra extra(ConfigurationSection row) {
        if (row == null) throw new IllegalArgumentException("底下沒有內容，要寫 reward、choose 或 need");
        var choose = row.getStringList("choose");
        for (String ref : choose) if (Reward.Entry.parse(ref).max() != 1) throw new IllegalArgumentException("choose 每一樣只能給一個，現在是「" + ref + "」");
        return new Extra(Reward.parse(row.getConfigurationSection("reward")), List.copyOf(choose), row.getBoolean("compass"),
                Explain.word(Need.class, "need", row.getString("need", "none")), row.getInt("before"), row.getString("hint", ""), row.getInt("gift"),
                List.copyOf(row.getStringList("lesson")));
    }

    public Extra step(int number) { return steps.getOrDefault(number, Extra.NONE); }
    public List<String> problems() { return Collections.unmodifiableList(problems); }
    /** The level a player is expected to have once this many steps are done; between two entries of the table it rises evenly. */
    public int level(int done) {
        var from = levels.floorEntry(Math.max(0, done));
        var to = levels.higherEntry(from.getKey());
        if (to == null) return from.getValue();
        return (int) Math.round(from.getValue() + (to.getValue() - from.getValue()) * (done - from.getKey()) / (double) (to.getKey() - from.getKey()));
    }
    public NavigableMap<Integer, Integer> levels() { return Collections.unmodifiableNavigableMap(levels); }
    /** Every item the file names, to check them against the items that exist. */
    public Set<String> items() {
        Set<String> found = new TreeSet<>();
        for (Extra extra : steps.values()) {
            extra.reward.items().forEach(entry -> found.add(entry.ref()));
            found.addAll(extra.choose);
        }
        return found;
    }
}
