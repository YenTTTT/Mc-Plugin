package com.customrpg.gui;

import com.customrpg.races.*;
import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.SeriesRuntime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

/** Writes the list of all peoples for the owner: mvn test -Dtest=RaceListing -Draces.list=docs/RACES.md */
@EnabledIfSystemProperty(named = "races.list", matches = ".+")
class RaceListing {
    private final RaceStage stage = new RaceStage("human");

    @Test void write() throws Exception {
        StringBuilder body = new StringBuilder(), numbers = new StringBuilder();
        for (RaceData race : RaceStage.RACES.values()) {
            body.append("\n## ").append(plain(race.getDisplayName())).append("\n\n").append(race.getHome()).append("。").append(race.getDescription()).append("\n\n| | 名稱 | 打法 | 冷卻 | 魔力 | 威力 | 看 | 說明 |\n|---|---|---|---|---|---|---|---|\n");
            Talent trait = race.getTrait();
            if (trait != null) {
                body.append("| 天性 | **").append(trait.name()).append("** | 一直有效 | | | | | ").append(text(trait)).append(" |\n");
                numbers.append("| 天性：").append(trait.name()).append(" | `type: ").append(race.getId()).append("` | ").append(ranges(trait)).append(" |\n");
            }
            for (RaceData.Skill one : race.getSkills()) {
                Talent skill = one.talent();
                body.append("| ").append(one.level()).append(" 級 | **").append(skill.name()).append("** | ").append(skill.kind()).append(" | ").append(TalentLore.number(skill.cooldown())).append(" 秒 | ").append(skill.mana() > 0 ? TalentLore.number(skill.mana()) : "")
                        .append(" | ").append(skill.power(1) > 0 ? TalentLore.percent(skill.power(1)) : "").append(" | ").append(skill.power(1) <= 0 ? "" : skill.scaling().mixed().isEmpty() ? "最高的" : skill.scaling().label()).append(" | ").append(text(skill)).append(" |\n");
                numbers.append("| ").append(skill.name()).append(" | `").append(skill.id()).append("` | ").append(ranges(skill)).append(" |\n");
            }
        }
        Files.writeString(Path.of(System.getProperty("races.list")), """
                # 種族清單

                這份清單由程式從 `src/main/resources/config/races.yml` 產生，請不要手動修改。威力 100% 是多少傷害，看你的等級和屬性，遊戲裡的說明會直接寫出來。「看」是傷害跟著哪種屬性走，兩種的話加起來算。
                重新產生：`mvn test -Dtest=RaceListing -Draces.list=docs/RACES.md`。

                - 每族有一個**天性**，選了就有，不用按。
                - 每族有**三個種族技能**，1、10、25 級各學會一個。身上帶兩個，放在數字鍵 `5` 和 `Shift＋5`，用 `/race` 換。
                - 說明裡寫「再按一次」的，技能還在的時候再按同一個鍵，不花魔力，冷卻也不重算。上方的技能列會變成綠色的 `▶`。
                - 城鎮裡可以施放，但是傷不到人。
                """ + body + """

                ## 每個技能用到哪些數字

                改 `config/races.yml` 的 `values` 時，數字要在這個範圍內。自己加的種族可以整段抄別族的技能，天性則多寫一行 `type`。

                | 技能 | 代號 | `values` 的範圍 |
                |---|---|---|
                """ + numbers);
    }
    private static String text(Talent talent) { return TalentLore.text(talent).stream().map(RaceListing::plain).collect(Collectors.joining()); }
    private String ranges(Talent talent) {
        var runtime = stage.arena.hub.all().stream().filter(one -> one instanceof SeriesRuntime series && series.skills().contains(talent.id())).map(SeriesRuntime.class::cast).findFirst().orElseThrow();
        String all = runtime.ranges(talent.id()).entrySet().stream().map(one -> "`" + one.getKey() + "` " + TalentLore.number(one.getValue()[0]) + "~" + TalentLore.number(one.getValue()[1])).collect(Collectors.joining("、"));
        return all.isEmpty() ? "不用寫" : all;
    }
    private static String plain(String line) { return line.replaceAll("§.", "").replace("|", "／").trim(); }
}
