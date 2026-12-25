package com.customrpg.crown.road.side;

import com.customrpg.crown.quest.*;
import com.customrpg.crown.road.side.Errands.Now;
import com.customrpg.hud.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

import java.util.*;

/** Side quests in the quest book and at the right edge of the screen. */
final class SideBook implements LogPage {
    private final Errands errands;
    private final Defences defences;
    SideBook(Errands errands, Defences defences) { this.errands = errands; this.defences = defences; }

    @Override public String title(Player player) {
        var all = errands.script().quests().values();
        long done = all.stream().filter(quest -> errands.done(player, quest)).count();
        boolean news = !errands.active(player).isEmpty() || all.stream().anyMatch(quest -> errands.open(player, quest));
        return done == 0 && !news ? null : "支線　" + done + "／" + all.size();
    }
    @Override public void write(Player player, LogWriter out) {
        var all = errands.script().quests().values();
        var active = errands.active(player);
        out.heading("手上的事");
        if (active.isEmpty()) out.quiet("沒有。難得清閒。");
        for (Now now : active) {
            out.space().heading("◇ " + now.quest().title()).text(now.goal().text());
            String progress = state(player, now);
            if (!progress.isEmpty()) out.text(progress);
            out.quiet(now.goal().where()).quiet("建議 " + now.quest().level() + " 級");
            if (errands.followed(player, now.quest())) out.link("改追主線", "羅盤指回主線", "/quest track main");
            else out.link("追蹤這件事", "讓羅盤指過去", "/quest side follow " + now.quest().id());
        }
        var offered = all.stream().filter(quest -> errands.open(player, quest)).toList();
        if (!offered.isEmpty()) {
            out.page().heading("有人想找你");
            for (SideQuest quest : offered) out.text(errands.script().places().name(quest.from())).quiet(quest.town() + "　" + quest.level() + " 級");
        }
        var done = all.stream().filter(quest -> errands.done(player, quest)).toList();
        if (!done.isEmpty()) {
            out.page().heading("做完的事");
            String town = "";
            for (SideQuest quest : done) {
                if (!quest.town().equals(town)) out.space().quiet(town = quest.town());
                out.text("◆ " + quest.title());
            }
        }
    }
    @Override public boolean act(Player player, List<String> words) {
        if (words.size() != 2 || !words.getFirst().equals("follow")) return false;
        var now = errands.active(player).stream().filter(busy -> busy.quest().id().equals(words.get(1))).findFirst().orElse(null);
        if (now == null) { player.sendMessage(Component.text("你手上沒有這件事。", NamedTextColor.RED)); return true; }
        errands.follow(player, now.quest());
        player.sendMessage(Component.text("羅盤改指「" + now.quest().title() + "」。", NamedTextColor.GREEN));
        return true;
    }
    private String state(Player player, Now now) { return now.task() instanceof SideQuest.Guard ? defences.state(now) : errands.progress(player, now); }

    /** The quest that is followed, and any load on the back: nobody should have to open a book to see the time run out. */
    List<Component> panel(Player player) {
        List<Component> lines = new ArrayList<>();
        if (!errands.crown().world().is(player.getWorld())) return lines;
        for (Now now : errands.active(player)) {
            boolean followed = errands.followed(player, now.quest());
            if (!followed && !errands.burdens().holds(player, now.quest())) continue;
            lines.add(Component.text("◇ " + now.quest().title(), Errands.SKY));
            String state = state(player, now);
            if (followed) for (String line : TextWrap.wrap(now.goal().text(), Sidebar.WIDTH)) lines.add(Component.text(line, NamedTextColor.WHITE));
            if (!state.isEmpty()) for (String line : TextWrap.wrap(state, Sidebar.WIDTH)) lines.add(Component.text(line, NamedTextColor.GREEN));
            var way = followed ? errands.crown().quests().guide().way(player) : null;
            if (way != null) lines.add(Component.text(way.place() + "　" + Guide.pointer(player, way.at()), NamedTextColor.GRAY));
        }
        return lines;
    }
}
