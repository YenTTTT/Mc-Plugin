package com.customrpg.gui;

import com.customrpg.talents.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

/** Writes the list of all talents for the owner: mvn test -Dtest=TalentListing -Dtalents.list=docs/TALENT_LIST.md */
@EnabledIfSystemProperty(named = "talents.list", matches = ".+")
class TalentListing {
    @Test void write() throws Exception {
        StringBuilder out = new StringBuilder("# 天賦清單\n\n這份清單由程式從 `src/main/resources/config/talents/*.yml` 產生，請不要手動修改。數字都是滿級的值。威力 100% 是多少傷害，看你的等級和屬性，遊戲裡的說明會直接寫出來。「看」是傷害跟著哪種屬性走，兩種的話加起來算。\n重新產生：`mvn test -Dtest=TalentListing -Dtalents.list=docs/TALENT_LIST.md`\n");
        int skills = 0;
        StringBuilder body = new StringBuilder();
        for (TalentBranch branch : TalentBranch.values()) {
            File file = new File("src/main/resources/config/talents/" + branch.name().toLowerCase(Locale.ROOT) + ".yml");
            if (!file.exists()) continue;
            TalentTree tree = TalentCatalog.parse(branch, YamlConfiguration.loadConfiguration(file));
            skills += tree.talents().size();
            body.append("\n## ").append(branch.getDisplayName()).append("\n\n**").append(tree.signature().name()).append("**：")
                    .append(tree.signature().lines().stream().map(TalentListing::plain).collect(Collectors.joining(""))).append("\n\n| 天賦 | 類型 | 打法 | 冷卻 | 魔力 | 威力 | 看 | 說明 |\n|---|---|---|---|---|---|---|---|\n");
            for (Talent talent : tree.talents().values()) {
                boolean cast = talent.type().castable();
                double power = talent.power(talent.maxRank());
                String text = TalentLore.describe(talent, talent.maxRank(), null).stream().skip(1).limit(talent.text().size()).map(TalentListing::plain).collect(Collectors.joining(""));
                body.append("| ").append(talent.name()).append(" | ").append(switch (talent.type()) { case ACTIVE -> "主動"; case ULTIMATE -> "大絕"; case PASSIVE -> talent.variant() ? "變招：" + tree.talent(talent.changes()).name() : "被動"; })
                        .append(" | ").append(talent.kind()).append(" | ").append(cast ? TalentLore.number(talent.cooldown()) + " 秒" : "").append(" | ").append(cast ? TalentLore.number(talent.mana()) : "")
                        .append(" | ").append(cast && power > 0 ? TalentLore.percent(power) : "").append(" | ").append(cast && power > 0 ? talent.scaling().mixed().isEmpty() ? "最高的" : talent.scaling().label() : "").append(" | ").append(text).append(" |\n");
            }
        }
        out.append("\n共 ").append(skills).append(" 個天賦。\n").append(body);
        Files.writeString(Path.of(System.getProperty("talents.list")), out);
    }
    private static String plain(String line) { return line.replaceAll("§.", "").replace("|", "／").trim(); }
}
