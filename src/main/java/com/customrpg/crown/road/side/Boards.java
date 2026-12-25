package com.customrpg.crown.road.side;

import com.customrpg.crown.CrownData.Point;
import com.customrpg.crown.Progress;
import com.customrpg.crown.road.side.SideQuest.*;
import com.customrpg.rewards.Reward;
import com.customrpg.utils.Explain;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.time.LocalDate;
import java.util.*;

/**
 * The notices of the towns. Every board shows three a day, drawn from the notices of the areas around it and the parcels
 * for its neighbours. They are the same for everybody and the same after a restart, and one may be taken each day.
 */
public final class Boards {
    static final String PREFIX = "board.";
    public static final int CHOICES = 3;
    /** Experience and levels: a notice is worth a tenth of a level. */
    private static final int XP = 10;
    private static final int[] TIERS = {1, 8, 18, 28, 38, 48, 58};
    /** @param npc who pays; @param at the board stands near this; @param mail whom parcels go to */
    public record Board(String id, String name, int step, String npc, Point at, List<String> areas, List<String> mail) {}
    /** @param area empty for parcels */
    private record Notice(String area, String title, String text, String thanks, Task task) {}
    private final Places places;
    private final Map<String, Board> boards = new LinkedHashMap<>();
    private final Map<String, List<Notice>> notices = new LinkedHashMap<>();
    private final List<Notice> parcels = new ArrayList<>();
    /** What was drawn for a board and a day, because it is asked for all the time. */
    private final Map<String, List<SideQuest>> drawn = new HashMap<>();
    private static final int REMEMBERED = 100;

    Boards(SideScript script, YamlConfiguration yaml, Places places) {
        this.places = places;
        script.each(yaml, "notices", (area, row) -> {
            if (!places.area(area)) throw new IllegalArgumentException("地圖上沒有這個怪物區");
            List<Notice> found = new ArrayList<>();
            for (var map : row.getMapList("list")) found.add(notice(area, SideScript.section(map)));
            notices.put(area, List.copyOf(found));
        });
        int number = 0;
        for (var map : yaml.getMapList("parcels")) {
            number++;
            try {
                var row = SideScript.section(map);
                String load = SideScript.text(row, "load"), look = SideScript.item(row);
                parcels.add(new Notice("", SideScript.text(row, "title"), SideScript.text(row, "text"), SideScript.text(row, "thanks"),
                        new Carry(new Point(0, 0, 0, 0), "", new Point(0, 0, 0, 0), "", load, look, 0, row.getInt("care"), row.getBoolean("dry"), row.getString("lost", load + "沒了。回去再拿一份。"))));
            } catch (RuntimeException broken) { script.problem("parcels 第 " + number + " 筆", Explain.why(broken)); }
        }
        script.each(yaml, "boards", (id, row) -> boards.put(id, board(id, row)));
    }
    private Board board(String id, ConfigurationSection row) {
        String npc = SideScript.text(row, "npc");
        places.npc(npc);
        var mail = List.copyOf(row.getStringList("mail"));
        mail.forEach(places::npc);
        var areas = List.copyOf(row.getStringList("areas"));
        for (String area : areas) if (!notices.containsKey(area)) throw new IllegalArgumentException("areas：notices 裡沒有 " + area + " 的告示");
        var board = new Board(id, SideScript.text(row, "name"), row.getInt("step", 1), npc, places.at(row.getString("at", "way:" + id)), areas, mail);
        if (pool(board).size() < CHOICES) throw new IllegalArgumentException("areas 和 mail 加起來不夠 " + CHOICES + " 張告示");
        return board;
    }
    private static Notice notice(String area, ConfigurationSection row) {
        Task task = row.contains("kill") ? new Kill(Set.of(), area, row.getInt("kill"))
                : row.contains("elite") ? new Elite(SideScript.text(row, "elite"), area)
                : new Bring("", row.getStringList("items").stream().map(SideScript::fixed).toList());
        if (task instanceof Kill kill && kill.count() < 1 || task instanceof Bring bring && bring.items().isEmpty()) throw new IllegalArgumentException("每張告示要寫 kill、elite 或 items，kill 至少要 1");
        return new Notice(area, SideScript.text(row, "title"), SideScript.text(row, "text"), SideScript.text(row, "thanks"), task);
    }

    public Map<String, Board> boards() { return Collections.unmodifiableMap(boards); }
    static int today() { return (int) LocalDate.now().toEpochDay(); }

    // ---- what hangs there

    /** Everything that may hang on a board: the notices of its areas, and one parcel of every sort for somebody nearby. */
    private List<SideQuest> pool(Board board) {
        List<SideQuest> found = new ArrayList<>();
        for (String area : board.areas()) for (Notice notice : notices.get(area)) found.add(quest(board, notice, places.levels(area), null));
        for (int i = 0; i < parcels.size() && !board.mail().isEmpty(); i++) found.add(quest(board, parcels.get(i), level(board), board.mail().get(i % board.mail().size())));
        return found;
    }
    private int level(Board board) { return (int) Math.round(board.areas().stream().mapToInt(places::levels).average().orElse(5)); }
    private SideQuest quest(Board board, Notice notice, int level, String to) {
        Point home = places.npc(board.npc());
        String payer = places.name(board.npc());
        List<Goal> goals = new ArrayList<>();
        int pay = 2 + level / 6;
        switch (notice.task) {
            case Bring bring -> goals.add(new Goal(notice.text + "交給" + payer + "。", List.of(notice.thanks), places.named(home), new Bring(board.npc(), bring.items())));
            case Carry parcel -> {
                Point there = places.npc(to);
                pay = 2 + level / 12 + (int) Math.hypot(there.x() - home.x(), there.z() - home.z()) / 150;
                goals.add(new Goal(notice.text + "收件人：" + places.name(to) + "。", List.of(notice.thanks), places.named(there),
                        new Carry(board.at(), "", there, to, parcel.load(), parcel.look(), 0, parcel.care(), parcel.dry(), parcel.lost())));
            }
            default -> {
                goals.add(new Goal(notice.text, List.of(), places.named(places.at("area:" + notice.area)), notice.task));
                goals.add(new Goal("回去找" + payer + "領錢。", List.of(notice.thanks), places.named(home), new Talk(board.npc())));
            }
        }
        var reward = new Reward(XP * level, 0, List.of(Reward.Entry.parse("vanilla:emerald*" + pay), Reward.Entry.parse("material:binding_t" + tier(level))));
        return new SideQuest(PREFIX + board.id(), notice.title, board.id(), "", board.step(), level, List.of(), "", List.of(), "", "", List.copyOf(goals), reward);
    }
    private static int tier(int level) { int tier = 1; while (tier < TIERS.length && level >= TIERS[tier]) tier++; return tier; }
    /** The notices of one day. */
    public List<SideQuest> choices(Board board, int day) {
        if (drawn.size() > REMEMBERED) drawn.clear();
        return drawn.computeIfAbsent(board.id() + day, key -> draw(board, day));
    }
    private List<SideQuest> draw(Board board, int day) {
        var pool = pool(board);
        Collections.shuffle(pool, new Random(day * 7_919L + board.id().hashCode()));
        return List.copyOf(pool.subList(0, CHOICES));
    }

    // ---- what a player has taken

    private static String key(Board board) { return "side." + PREFIX + board.id(); }
    /** Notices this player is busy with. They stay the same when a new day begins. */
    List<SideQuest> taken(Progress.Log log) {
        List<SideQuest> found = new ArrayList<>();
        for (Board board : boards.values()) if (log.number(key(board)) > 0) found.add(choices(board, log.number(key(board) + ".day")).get(Math.clamp(log.number(key(board) + ".pick"), 0, CHOICES - 1)));
        return found;
    }
    /** Took one today already, whether it is done or not. */
    boolean used(Progress.Log log, Board board) { return log.number(key(board) + ".day") >= today(); }
    void take(Progress.Log log, Board board, int pick) {
        log.number(key(board), 0);
        log.number(key(board) + ".day", today());
        log.number(key(board) + ".pick", pick);
    }
}
