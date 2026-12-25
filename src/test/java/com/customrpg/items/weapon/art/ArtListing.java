package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.WeaponArt;
import com.customrpg.managers.WeaponManager.WeaponData;
import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.SeriesRuntime;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.File;
import java.math.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

/** Writes the list of all skills of weapons for the owner: mvn test -Dtest=ArtListing -Darts.list=docs/WEAPON_ARTS.md */
@EnabledIfSystemProperty(named = "arts.list", matches = ".+")
class ArtListing {
    private static final String[][] FILES = {{"star", "拾星村的一級武器"}, {"elites", "精英和小首領"}, {"bosses", "首領"}, {"relics", "種族遺物"}, {"guns", "火槍"}, {"events", "世界事件"}};
    private final ArtStage stage = new ArtStage();

    @Test void write() throws Exception {
        StringBuilder body = new StringBuilder(), numbers = new StringBuilder(); int arts = 0, answers = 0;
        for (String[] file : FILES) {
            body.append("\n## ").append(file[1]).append("（`").append(file[0]).append(".yml`）\n\n| 武器 | 絕招 | 打法 | 冷卻 | 魔力 | 威力 | 看 | 說明 |\n|---|---|---|---|---|---|---|---|\n");
            for (String id : YamlConfiguration.loadConfiguration(new File("src/main/resources/config/weapons/" + file[0] + ".yml")).getKeys(false)) {
                WeaponData weapon = stage.weapon(id);
                if (weapon == null || weapon.art() == null) continue;
                WeaponArt art = weapon.art(); arts++;
                body.append(row(weapon.getDisplayName(), "**" + art.skill().name() + "**", art.skill(), number(art.skill().cooldown()) + " 秒", number(art.skill().mana()), art.text()));
                if (art.again() != null) { answers++; body.append(row("", "↳ " + art.again().name(), art.again(), "", "", art.againText())); }
                numbers.append("| `").append(art.type()).append("` | `").append(id).append("` | ").append(ranges(art.type())).append(" | ").append(art.again() == null ? "沒有" : ranges(art.again().id())).append(" |\n");
            }
        }
        Files.writeString(Path.of(System.getProperty("arts.list")), """
                # 武器絕招清單

                這份清單由程式從 `src/main/resources/config/weapons/*.yml` 產生，請不要手動修改。威力 100% 是多少傷害，看你的等級和屬性，遊戲裡的說明會直接寫出來。「看」是傷害跟著哪種屬性走，兩種的話加起來算。武器拿在手上會加同樣的兩種屬性。
                重新產生：`mvn test -Dtest=ArtListing -Darts.list=docs/WEAPON_ARTS.md`。按鍵和 YAML 寫法看 [WEAPONS.md](WEAPONS.md)。

                共\s""" + arts + " 招，" + (answers == arts ? "每一招都" : "其中 " + answers + " 招") + "可以再按一次。`↳` 是再按一次會做的事：不花魔力，冷卻也不重算。\n" + body + """

                ## 每種 `type` 用到哪些數字

                自己做武器時，`art` 底下的 `values` 要寫齊「第一次」的數字，`again` 底下的要寫齊「再按一次」的，不能多也不能少。`power` 另外寫。

                | type | 現在是誰的 | 第一次 | 再按一次 |
                |---|---|---|---|
                """ + numbers);
    }
    private static String row(String weapon, String name, Talent skill, String cooldown, String mana, List<String> text) {
        return "| " + String.join(" | ", plain(weapon), name, skill.kind(), cooldown, mana, skill.power(1) > 0 ? number(skill.power(1) * 100) + "%" : "", skill.power(1) <= 0 ? "" : skill.scaling().mixed().isEmpty() ? "最高的" : skill.scaling().label(), text.stream().map(ArtListing::plain).collect(Collectors.joining("。"))) + " |\n";
    }
    private String ranges(String type) {
        var runtime = stage.arena.hub.all().stream().filter(one -> one instanceof SeriesRuntime series && series.skills().contains(type)).map(SeriesRuntime.class::cast).findFirst().orElseThrow();
        String all = runtime.ranges(type).entrySet().stream().map(one -> "`" + one.getKey() + "` " + number(one.getValue()[0]) + "~" + number(one.getValue()[1])).collect(Collectors.joining("、"));
        return all.isEmpty() ? "不用寫" : all;
    }
    private static String plain(String line) { return line.replaceAll("§.", "").replace("|", "／").trim(); }
    private static String number(double value) { return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }
}
