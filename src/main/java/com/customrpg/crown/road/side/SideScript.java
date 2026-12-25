package com.customrpg.crown.road.side;

import com.customrpg.crown.CrownData.Point;
import com.customrpg.crown.road.side.SideQuest.*;
import com.customrpg.rewards.Reward;
import com.customrpg.utils.Explain;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.*;

/** Reads crown/sidequests.yml. A broken quest is named in {@link #problems()} and left out, the others are told as usual. */
public final class SideScript {
    /** A quarter of a level, at 100 times the level for a whole one. */
    private static final int XP = 25;
    private static final List<String> KINDS = List.of("talk", "kill", "elite", "bring", "visit", "find", "carry", "guard", "answer", "emote");
    private final Places places;
    private final Map<String, SideQuest> quests = new LinkedHashMap<>();
    private final List<String> problems = new ArrayList<>();
    private final Boards boards;

    public SideScript(YamlConfiguration yaml, Places places) {
        this.places = places;
        each(yaml, "quests", (id, row) -> quests.put(id, quest(id, row)));
        // One that falls takes along whoever waits for it.
        for (int before = -1; before != quests.size(); ) {
            before = quests.size();
            for (var quest : List.copyOf(quests.values())) for (String first : quest.after())
                if (!quests.containsKey(first) && quests.remove(quest.id()) != null) problems.add("sidequests.yml 的 quests." + quest.id() + "：after 寫了 " + first + "，可是沒有這個支線，或它自己也有錯");
        }
        boards = new Boards(this, yaml, places);
    }
    interface Entry { void read(String id, ConfigurationSection row); }
    void each(ConfigurationSection yaml, String path, Entry entry) {
        var all = yaml.getConfigurationSection(path);
        if (all == null) { problems.add("sidequests.yml 少了 " + path); return; }
        for (String id : all.getKeys(false)) {
            try {
                var row = all.getConfigurationSection(id);
                if (row == null) throw new IllegalArgumentException("要寫成 {…} 的樣子，底下要有欄位");
                entry.read(id, row);
            } catch (RuntimeException broken) { problem(path + "." + id, Explain.why(broken)); }
        }
    }
    static ConfigurationSection section(Map<?, ?> row) { return new MemoryConfiguration().createSection("row", row); }

    private SideQuest quest(String id, ConfigurationSection row) {
        int level = row.getInt("level");
        Explain.within("level", level, 1, 60);
        String from = text(row, "from");
        places.npc(from);
        List<Goal> goals = new ArrayList<>();
        for (var map : row.getMapList("goals")) {
            try { goals.add(goal(section(map), from)); }
            catch (RuntimeException broken) { throw new IllegalArgumentException("goals 第 " + (goals.size() + 1) + " 個，" + Explain.why(broken)); }
        }
        if (goals.isEmpty()) throw Explain.missing("goals");
        var reward = Reward.parse(row.getConfigurationSection("reward"));
        if (!row.contains("reward.xp")) reward = new Reward(XP * level, reward.talentPoints(), reward.items());
        return new SideQuest(id, text(row, "title"), row.getString("town", ""), from, row.getInt("step", 1), level, List.copyOf(row.getStringList("after")),
                row.getString("topic", "有什麼要幫忙的嗎？"), need(row.getStringList("offer"), "offer"), row.getString("yes", "我去。"), row.getString("no", "改天吧。"), List.copyOf(goals), reward);
    }
    private Goal goal(ConfigurationSection row, String from) {
        String kind = KINDS.stream().filter(row::contains).findFirst().orElseThrow(() -> new IllegalArgumentException("少了目標的種類，可以寫的是 " + String.join("、", KINDS)));
        Task task = switch (kind) {
            case "talk" -> new Talk(npc(row, kind));
            case "kill" -> {
                var mobs = row.isList(kind) ? Set.copyOf(row.getStringList(kind)) : Set.<String>of();
                yield new Kill(mobs, area(row, mobs.isEmpty() ? kind : "area"), positive(row.getInt("count", 1), "count"));
            }
            case "elite" -> new Elite(text(row, kind), area(row, "area"));
            case "bring" -> new Bring(npc(row, kind), need(row.getStringList("items"), "items").stream().map(SideScript::fixed).toList());
            case "visit" -> new Visit(places.at(text(row, kind)), row.getDouble("radius", 5));
            case "find" -> {
                var at = need(row.isList(kind) ? row.getStringList(kind) : List.of(text(row, kind)), kind).stream().map(places::at).toList();
                if (at.size() > 20) throw new IllegalArgumentException("find 最多 20 個位置，現在有 " + at.size() + " 個");
                int need = row.getInt("need", at.size());
                Explain.within("need", need, 1, at.size());
                yield new Find(at, need, item(row), List.copyOf(row.getStringList("tell")));
            }
            case "carry" -> {
                String start = row.getString("from", "npc:" + from);
                String end = text(row, kind), to = end.matches("\\w+") ? end : "";
                yield new Carry(places.at(start), start.startsWith("npc:") ? start.substring(4) : "", to.isEmpty() ? places.at(end) : places.npc(to), to, text(row, "load"), item(row),
                        row.getInt("seconds"), row.getInt("care"), row.getBoolean("dry"), row.getString("lost", "東西沒了。回去再拿一次。"));
            }
            case "guard" -> {
                List<List<Reward.Entry>> waves = new ArrayList<>();
                for (Object wave : need(row.getList("waves", List.of()), "waves")) waves.add(((List<?>) wave).stream().map(mob -> fixed("mob:" + mob)).toList());
                yield new Guard(places.at(text(row, kind)), List.copyOf(waves));
            }
            case "answer" -> {
                List<Reply> replies = new ArrayList<>();
                for (var map : row.getMapList("choices")) {
                    var reply = section(map);
                    replies.add(new Reply(text(reply, "text"), List.copyOf(reply.getStringList("say")), reply.getBoolean("right")));
                }
                if (replies.size() < 2 || replies.stream().noneMatch(Reply::right)) throw new IllegalArgumentException("choices 至少要兩個，而且其中一個要寫 right: true");
                yield new Answer(npc(row, kind), List.copyOf(row.getStringList("ask")), List.copyOf(replies));
            }
            default -> {
                var act = Explain.word(Act.class, "do", row.getString("do", "wait"));
                yield new Emote(places.at(text(row, kind)), row.getDouble("radius", 4), act, positive(row.getInt("times", 1), "times"), act == Act.DROP ? fixed(text(row, "item")).ref() : "");
            }
        };
        Point at = place(task);
        return new Goal(text(row, "text"), List.copyOf(row.getStringList("say")), row.getString("where", at == null ? "" : places.named(at)), task);
    }
    /** Where a goal leads to at first, or null. */
    private Point place(Task task) {
        return switch (task) {
            case Talk t -> places.npc(t.npc());
            case Bring t -> places.npc(t.npc());
            case Answer t -> places.npc(t.npc());
            case Carry t -> t.there();
            case Kill t -> places.at("area:" + t.area());
            case Elite t -> places.at("area:" + t.area());
            case Visit t -> t.at();
            case Guard t -> t.at();
            case Emote t -> t.at();
            case Find t -> t.at().getFirst();
        };
    }
    private String npc(ConfigurationSection row, String key) { String id = text(row, key); places.npc(id); return id; }
    private String area(ConfigurationSection row, String key) {
        String id = text(row, key);
        if (!places.area(id)) throw new IllegalArgumentException("地圖上沒有怪物區 " + id);
        return id;
    }
    static String item(ConfigurationSection row) {
        String look = text(row, "look");
        var material = Material.matchMaterial(look);
        if (material == null || material.isLegacy()) throw new IllegalArgumentException("look：沒有「" + look + "」這種物品");
        return look;
    }
    /** What is asked for is never a matter of luck. */
    static Reward.Entry fixed(String text) {
        var entry = Reward.Entry.parse(text);
        if (entry.min() != entry.max() || entry.chance() < 1) throw new IllegalArgumentException("「" + text + "」要寫固定的數量，不能寫範圍或機率");
        return entry;
    }
    private static int positive(int value, String key) { if (value < 1) throw new IllegalArgumentException(key + " 要大於 0，現在是 " + value); return value; }
    static String text(ConfigurationSection row, String key) {
        String found = row.getString(key);
        if (found == null || found.isBlank()) throw Explain.missing(key);
        return found;
    }
    private static <T> List<T> need(List<T> list, String key) { if (list.isEmpty()) throw Explain.missing(key); return List.copyOf(list); }

    public Map<String, SideQuest> quests() { return Collections.unmodifiableMap(quests); }
    public Boards boards() { return boards; }
    public Places places() { return places; }
    public List<String> problems() { return Collections.unmodifiableList(problems); }
    void problem(String path, String reason) { problems.add("sidequests.yml 的 " + path + "：" + reason); }
}
