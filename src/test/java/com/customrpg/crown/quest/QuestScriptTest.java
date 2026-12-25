package com.customrpg.crown.quest;

import com.customrpg.crown.*;
import com.customrpg.crown.CrownData.Goal;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** The reward table keeps the promises of the level curve. */
class QuestScriptTest {
    private final QuestScript script = new QuestScript(CrownFiles.yaml("quests.yml"), 40);
    /** All experience a player has ever needed to reach a level; going from L to L+1 costs 100·L. */
    private static int total(int level) { return 50 * level * (level - 1); }

    @Test void theFileHasNoProblems() {
        assertEquals(List.of(), script.problems());
        assertEquals(List.of(), script.items().stream().filter(ref -> !WorldNames.item(ref)).toList());
    }
    @Test void theFirstHourExplainsTheKeysAndNoLineWraps() {
        for (int step : List.of(3, 4, 5, 6, 9)) assertFalse(script.step(step).lesson().isEmpty(), "step " + step);
        for (int step = 1; step <= 40; step++) for (String line : script.step(step).lesson()) assertTrue(line.length() <= 40, line);
    }
    @Test void theMainQuestGivesAboutTwoThirdsOfTheExperienceBetweenItsSteps() {
        var table = script.levels();
        for (int from : table.keySet()) {
            Integer to = table.higherKey(from);
            if (to == null) continue;
            int needed = total(table.get(to)) - total(table.get(from)), given = 0;
            for (int step = from + 1; step <= to; step++) given += script.step(step).reward().xp();
            if (needed > 0) assertEquals(.65, given / (double) needed, .05, "steps " + (from + 1) + " to " + to);
            else assertTrue(given < 20, "Nobody gains a level from waking up");
        }
        assertEquals(60, table.lastEntry().getValue());
    }
    @Test void theLevelsFitTheLandTheStepsLeadTo() {
        var data = CrownFiles.data();
        for (var step : data.steps()) {
            int level = script.level(step.number() - 1);
            if (step.goal() == Goal.KILL) {
                var band = data.areas().get(step.area()).levels();
                assertTrue(level >= band.min() - 2 && level <= band.max() + 3, "step " + step.number() + " at level " + level + " meets " + band);
            }
            if (step.goal() == Goal.BOSS) assertTrue(level >= data.bosses().get(step.boss()).level() - 8, "step " + step.number() + " at level " + level);
        }
        assertEquals(1, script.level(0));
        assertEquals(4, script.level(6));
        assertEquals(60, script.level(40));
    }
    @Test void aPointWaitsAtTheStelesAndAtTheEndOfEveryChapter() {
        var data = CrownFiles.data();
        assertEquals(1, script.step(3).gift());
        for (var step : data.steps()) {
            var next = data.step(step.number() + 1);
            boolean last = next == null || !next.chapter().equals(step.chapter());
            assertEquals(last ? 1 : 0, script.step(step.number()).reward().talentPoints(), "step " + step.number());
        }
    }
    @Test void everyStepIsWorthSomethingAndStarterWeaponsAreEight() {
        for (int step = 1; step <= 40; step++) assertFalse(script.step(step).reward().empty(), "step " + step);
        assertEquals(8, script.step(4).choose().size());
        assertTrue(script.step(6).compass());
        assertTrue(script.step(6).reward().items().stream().anyMatch(item -> item.ref().equals("accessory:lamp_oil")));
    }
    @Test void aBrokenEntryIsNamedAndTheRestStillWorks() throws Exception {
        var yaml = new YamlConfiguration();
        yaml.loadFromString("levels: {0: 1, 1: 2}\nsteps:\n  1: {reward: {xp: 5}}\n  2: {reward: {items: ['not an item']}}\n  99: {reward: {xp: 5}}\n  3: {need: wings}\n");
        var broken = new QuestScript(yaml, 40);
        assertEquals(3, broken.problems().size(), broken.problems().toString());
        assertTrue(broken.problems().getFirst().startsWith("quests.yml 的 steps.2：看不懂「not an item」"), broken.problems().toString());
        assertEquals("quests.yml 的 steps.99：主線只有 40 步", broken.problems().get(1));
        assertEquals("quests.yml 的 steps.3：need：沒有「wings」這種，可以寫的是 none、race、talent", broken.problems().get(2));
        assertEquals(5, broken.step(1).reward().xp());
        assertTrue(broken.step(2).reward().empty());
    }
}
