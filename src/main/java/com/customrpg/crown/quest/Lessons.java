package com.customrpg.crown.quest;

import com.customrpg.crown.CrownModule;
import org.bukkit.entity.Player;

/** How the things of this game work, to look up later: the keys, and every lesson of the steps that are done. */
record Lessons(CrownModule crown) implements LogPage {
    @Override public String title(Player player) { return "操作說明"; }
    @Override public void write(Player player, LogWriter out) {
        out.heading("操作說明").text("1～4 和 F 放天賦，Shift 加 F 放大絕，5 和 Shift 加 5 放種族技能。").space().text("武器的絕招按右鍵。法杖先蹲下，弓按左鍵。出現綠字的時候再按一次，還有下一招。");
        var quests = crown.quests();
        for (var step : crown.data().steps()) if (crown.progress().of(player).done(step.number()))
            for (String line : quests.script().step(step.number()).lesson()) out.space().text(line);
    }
}
