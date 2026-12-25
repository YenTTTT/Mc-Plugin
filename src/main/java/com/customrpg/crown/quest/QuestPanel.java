package com.customrpg.crown.quest;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownData.*;
import com.customrpg.crown.CrownModule;
import com.customrpg.hud.Sidebar;
import com.customrpg.hud.TextWrap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** The main quest in the side panel: chapter, goal, progress, and an arrow that says where. */
final class QuestPanel {
    private static final TextColor GOLD = TextColor.color(0xE8B84B), STAR = TextColor.color(0xFFD97A);
    /** Below the advised level by more than this, the panel says so. */
    private static final int BRAVE = 2;
    private final CustomRPG plugin;
    private final CrownModule crown;
    QuestPanel(CustomRPG plugin, CrownModule crown) { this.plugin = plugin; this.crown = crown; }

    List<Component> lines(Player player) {
        List<Component> lines = new ArrayList<>();
        if (!crown.world().is(player.getWorld())) return lines;
        var quests = crown.quests();
        Step step = quests.step(player);
        if (step != null) {
            lines.add(Component.text(step.chapter(), NamedTextColor.GRAY));
            lines.add(Component.text("◆ " + step.title(), GOLD));
            if (quests.guide().tracking(player) && quests.guide().followed(player).isEmpty()) goal(player, step, lines);
        }
        if (quests.owing(player) > 0) lines.add(Component.text("★ 有禮物沒領：/quest", STAR));
        return lines;
    }
    private void goal(Player player, Step step, List<Component> lines) {
        for (String line : TextWrap.wrap(crown.quests().objective(player), Sidebar.WIDTH)) lines.add(Component.text(line, NamedTextColor.WHITE));
        boolean fight = step.goal() == Goal.KILL || step.goal() == Goal.BOSS;
        var tally = crown.plays().tally(player);
        if (tally != null) lines.add(bar(tally.done(), tally.all()));
        else if (step.goal() == Goal.KILL && !crown.plays().covers(step)) lines.add(bar(crown.progress().of(player).count(), step.count()));
        var way = crown.quests().guide().way(player);
        if (way != null) {
            lines.add(Component.text(way.place(), NamedTextColor.GRAY));
            lines.add(Component.text(Guide.pointer(player, way.at()), STAR));
        }
        int level = crown.quests().script().level(step.number() - 1);
        if (fight && plugin.getPlayerStatsManager().getStats(player).getLevel() < level - BRAVE) lines.add(Component.text(level + " 級再來比較穩", NamedTextColor.RED));
    }
    private static Component bar(int done, int all) {
        return Component.text("■".repeat(Math.min(done, all)), NamedTextColor.GREEN).append(Component.text("□".repeat(Math.max(0, all - done)), NamedTextColor.DARK_GRAY))
                .append(Component.text(" " + done + "/" + all, NamedTextColor.WHITE));
    }
}
