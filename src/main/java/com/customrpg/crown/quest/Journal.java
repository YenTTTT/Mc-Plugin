package com.customrpg.crown.quest;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownData.*;
import com.customrpg.crown.CrownModule;
import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.*;

/** {@code /quest}: a book with the present goal, the story so far and whatever pages other features add. */
public final class Journal implements CommandExecutor, TabCompleter {
    private record Part(String id, int order, LogPage page) {}
    private static final List<String> WORDS = List.of("track", "panel", "compass", "reward");
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final List<Part> parts = new ArrayList<>();
    Journal(CustomRPG plugin, CrownModule crown) { this.plugin = plugin; this.crown = crown; }

    /** @param id also the word after /quest; @param order a small number stands higher in the table of contents */
    public void add(String id, int order, LogPage page) {
        parts.removeIf(part -> part.id.equals(id));
        parts.add(new Part(id, order, page));
        parts.sort(Comparator.comparingInt(Part::order));
    }
    void clear() { parts.clear(); }

    // ---- the book

    /** The first pages: what to do now, and what else there is to read. */
    public void open(Player player) {
        var out = new LogWriter();
        var quests = crown.quests();
        Step step = quests.step(player);
        if (step == null) out.heading("主線已經走完").text("石碑上的字還很新。").text("首領還在原來的地方，路上也還有人需要幫忙。");
        else {
            int level = quests.script().level(step.number() - 1), own = plugin.getPlayerStatsManager().getStats(player).getLevel();
            out.quiet(step.chapter()).heading("◆ " + step.title()).text(quests.objective(player));
            if (step.goal() == Goal.KILL) out.text("打倒 " + crown.progress().of(player).count() + "／" + step.count());
            out.quiet(step.place());
            var way = quests.guide().way(player);
            if (way != null) out.quiet((way.leg() == Guide.Leg.GOAL ? "" : "先去" + way.place() + "　") + Guide.pointer(player, way.at()));
            out.quiet("建議 " + level + " 級，你 " + own + " 級").quiet("主線 " + step.number() + "／" + crown.data().lastStep());
        }
        out.space();
        if (quests.owing(player) > 0) out.link("領取禮物", "有一件禮物還沒挑", "/quest reward");
        if (quests.misses(player)) out.link("找回星路羅盤", "身上沒有羅盤", "/quest compass");
        if (!quests.guide().followed(player).isEmpty()) out.link("改追主線", "現在追的是別的事", "/quest track main");
        else if (step != null) out.link(quests.guide().tracking(player) ? "追蹤：開" : "追蹤：關", "羅盤、箭頭和光柱", "/quest track");
        out.link(plugin.getSidebar().hidden(player) ? "側欄：關" : "側欄：開", "畫面右邊的小面板", "/quest panel");
        out.page().heading("目錄");
        List<String> chapters = chapters();
        int reached = step == null ? chapters.size() : quests.chapter(step) + 1;
        for (int i = 0; i < reached; i++) out.link(chapters.get(i), "讀這一章發生過的事", "/quest story " + i);
        if (!parts.isEmpty()) out.space();
        for (Part part : parts) {
            String title = part.page.title(player);
            if (title != null) out.link(title, "打開", "/quest " + part.id);
        }
        show(player, out);
    }
    private List<String> chapters() { return crown.data().steps().stream().map(Step::chapter).distinct().toList(); }
    private void chapter(Player player, int number) {
        String chapter = chapters().get(number);
        var out = new LogWriter().heading(chapter);
        boolean open = false;
        for (Step step : crown.data().steps()) {
            if (!step.chapter().equals(chapter)) continue;
            if (!crown.progress().of(player).done(step.number())) { open = true; break; }
            out.space().heading("◆ " + step.title());
            if (step.goal() == Goal.TALK) out.quiet(crown.data().npcs().get(step.npc()).name());
            step.dialogue().forEach(out::text);
            step.done().forEach(out::quiet);
        }
        if (open) out.space().quiet("（後面還沒寫）");
        show(player, out.space().link("回到目錄", "回到第一頁", "/quest"));
    }
    private static void show(Player player, LogWriter out) { player.openBook(Book.book(Component.text("任務日誌"), Component.text("拾星村"), out.pages())); }

    // ---- the command

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("只有玩家有任務日誌。"); return true; }
        if (!crown.running() || !crown.world().is(player.getWorld())) { say(player, "這裡沒有碎冠紀元的故事。", NamedTextColor.GRAY); return true; }
        String word = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        var guide = crown.quests().guide();
        switch (word) {
            case "", "journal" -> open(player);
            case "story" -> {
                int number = args.length > 1 && args[1].matches("\\d") ? Integer.parseInt(args[1]) : 0;
                Step step = crown.quests().step(player);
                chapter(player, Math.min(number, step == null ? chapters().size() - 1 : crown.quests().chapter(step)));
            }
            case "track" -> {
                if (args.length > 1 && args[1].equals("main")) { guide.unfollow(player); guide.track(player, true); say(player, "羅盤指回主線了。", NamedTextColor.GREEN); break; }
                guide.track(player, !guide.tracking(player));
                say(player, guide.tracking(player) ? "追蹤打開了。跟著羅盤走。" : "追蹤關掉了。迷路也是一種走法。", NamedTextColor.GREEN);
            }
            case "panel" -> {
                boolean hide = !plugin.getSidebar().hidden(player);
                plugin.getSidebar().hide(player, hide);
                say(player, hide ? "側欄收起來了。再打一次 /quest panel 就回來。" : "側欄回來了。", NamedTextColor.GREEN);
            }
            case "compass" -> {
                if (!crown.quests().owns(player)) say(player, "你還沒拿到羅盤。把序章走完，燈伯會給你。", NamedTextColor.RED);
                else if (guide.compass().carried(player)) say(player, "羅盤就在你身上。再找一次。", NamedTextColor.GRAY);
                else { guide.compass().give(player); say(player, "羅盤自己找回來了。它比你會認路。", NamedTextColor.GREEN); }
            }
            case "reward" -> {
                if (crown.quests().owing(player) == 0) say(player, "沒有還沒領的禮物。", NamedTextColor.GRAY);
                else crown.quests().choose(player);
            }
            default -> {
                for (Part part : parts) if (part.id.equals(word)) {
                    if (args.length > 1 && part.page.act(player, List.of(args).subList(1, args.length))) return true;
                    var out = new LogWriter();
                    part.page.write(player, out);
                    show(player, out.space().link("回到目錄", "回到第一頁", "/quest"));
                    return true;
                }
                say(player, "用法：/quest [" + String.join("|", words()) + "]", NamedTextColor.RED);
            }
        }
        return true;
    }
    private static void say(Player player, String text, NamedTextColor color) { player.sendMessage(Component.text(text, color)); }
    private List<String> words() { var all = new ArrayList<>(WORDS); parts.forEach(part -> all.add(part.id)); return all; }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length != 1 ? List.of() : words().stream().filter(word -> word.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
    }
}
