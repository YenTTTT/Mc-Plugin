package com.customrpg.crown.quest;

import com.customrpg.crown.StoryStage;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** The quest book, its words, and the main quest in the side panel. */
class JournalTest {
    @TempDir Path folder;
    private StoryStage stage;
    private StoryStage.Hero hero;
    @BeforeEach void setup() {
        stage = new StoryStage(folder).start();
        hero = stage.join("阿拾");
        hero.race = "elf";
        stage.tick(40);
    }
    private void step(int number) { stage.crown.quests().set(hero.player, number); stage.tick(20); }
    private String text() { return String.join("\n", hero.read()); }
    private void fits() {
        assertTrue(hero.read().size() <= 100, hero.read().size() + " pages");
        for (String page : hero.read()) assertTrue(page.split("\n", -1).length <= 14, page);
    }

    @Test void theBookOpensWithTheGoal() {
        step(8);
        hero.quest();
        fits();
        String first = hero.read().getFirst();
        for (String part : List.of("第一章・曙光之路", "◆ 空盔甲", "擊敗無面斥候長", "先去老磨坊入口", "建議 5 級，你 1 級", "主線 8／40")) assertTrue(first.contains(part), part + " in " + first);
        assertTrue(text().contains("序章・拾星村"));
        assertFalse(text().contains("第二章"), "Nobody is told what is still to come");
    }
    @Test void theStorySoFarCanBeReadAgain() {
        step(8);
        hero.quest("story", "0");
        fits();
        for (var step : stage.crown.data().steps()) if (step.number() <= 6) for (String line : step.dialogue())
            assertTrue(text().replace("\n", "").contains(line), line);
        hero.quest("story", "1");
        assertTrue(text().contains("磨坊底下的聲音") && !text().contains("空盔甲") && text().contains("後面還沒寫"), text());
        hero.quest("story", "5");
        assertFalse(text().contains("第五章"), "Later chapters stay closed");
        step(41);
        for (int chapter = 0; chapter < 7; chapter++) { hero.quest("story", "" + chapter); fits(); assertFalse(text().contains("後面還沒寫")); }
        assertTrue(text().contains("終章"));
    }
    @Test void whatWasSaidOnceCanBeLookedUpLater() {
        hero.quest("help");
        fits();
        String flat = text().replaceAll("\\s", "");
        assertTrue(flat.contains("Shift加5放種族技能") && !flat.contains("傳送石"), flat);
        step(10);
        hero.quest();
        assertTrue(text().contains("操作說明"));
        hero.quest("help");
        fits();
        flat = text().replaceAll("\\s", "");
        for (int number = 1; number < 10; number++) for (String line : stage.crown.quests().script().step(number).lesson()) assertTrue(flat.contains(line.replaceAll("\\s", "")), line + " in " + flat);
    }
    @Test void otherFeaturesAddPages() {
        stage.crown.quests().journal().add("side", 20, new LogPage() {
            @Override public String title(Player player) { return "支線　1／30"; }
            @Override public void write(Player player, LogWriter out) { for (int i = 0; i < 20; i++) out.heading("走丟的雞" + i).text("牠往北跑了。往北都是壞主意，雞也知道。"); }
        });
        stage.crown.quests().journal().add("lore", 30, new LogPage() {
            @Override public String title(Player player) { return null; }
            @Override public void write(Player player, LogWriter out) { out.text("空的"); }
        });
        hero.quest();
        assertTrue(text().contains("支線　1／30"));
        hero.quest("side");
        fits();
        assertTrue(text().contains("走丟的雞19") && hero.read().size() >= 5);
        for (String page : hero.read()) assertFalse(page.strip().lines().reduce((a, b) -> b).orElse("").startsWith("走丟的雞"), "A heading alone at the bottom: " + page);
        assertTrue(stage.crown.quests().journal().onTabComplete(hero.player, null, "quest", new String[]{"s"}).contains("side"));
        hero.quest("nonsense");
        assertTrue(hero.said().contains("用法：/quest [track|panel|compass|reward|help|side|pages|lore|road]"));
    }
    @Test void wordsSwitchThings() {
        hero.quest("track");
        assertFalse(stage.crown.quests().guide().tracking(hero.player));
        hero.quest("track", "main");
        assertTrue(stage.crown.quests().guide().tracking(hero.player));
        hero.quest("panel");
        assertTrue(stage.sidebar.hidden(hero.player));
        hero.quest("panel");
        assertFalse(stage.sidebar.hidden(hero.player));
        hero.quest("compass");
        assertTrue(hero.said().contains("你還沒拿到羅盤"));
        step(7);
        hero.quest("compass");
        assertTrue(stage.crown.quests().guide().compass().carried(hero.player));
        hero.quest("compass");
        assertTrue(hero.said().contains("羅盤就在你身上"));
        hero.quest("reward");
        assertTrue(hero.said().contains("沒有還沒領的禮物"));
    }
    @Test void thePanelShowsChapterGoalProgressAndDirection() {
        step(7);
        hero.walk(stage.crown.data().places().get("mill").arrive().in(stage.world).add(0, 0, 60));
        hero.at.setYaw(180);
        hero.slays("mill", 3);
        stage.tick(20);
        assertEquals(List.of("第一章・曙光之路", "◆ 磨坊底下的聲音", "從穀倉的樓梯下去，清掉地窖裡", "的無面斥候", "■■■□□□□□ 3/8", "老磨坊入口", "↑ 60 格", "4 級再來比較穩"), stage.board(hero).lines());
        step(41);
        assertNotNull(stage.board(hero));
        assertFalse(stage.board(hero).visible && stage.board(hero).lines().contains("◆ 回家"));
    }
    @Test void everyStepFitsIntoThePanel() {
        for (int number = 1; number <= 40; number++) {
            step(number);
            var lines = stage.board(hero).lines();
            assertTrue(lines.size() >= 4 && lines.size() <= 9, number + ": " + lines);
            for (String line : lines) assertTrue(com.customrpg.hud.TextWrap.width(line) <= 144, line);
        }
    }
}
