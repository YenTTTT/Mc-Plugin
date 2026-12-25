package com.customrpg.commands;

import com.customrpg.mobs.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class MobCommandTest {
    private final Field field = new Field();
    private final Field.Creature admin = field.join(0, 0);
    private final MobCommand command = new MobCommand(field.plugin, field.mobs, field.herd);

    private String say(String... args) {
        admin.messages.clear();
        assertTrue(command.onCommand(admin.player(), null, "custommob", args));
        return String.join("\n", admin.messages);
    }
    private List<String> complete(String... args) { return command.onTabComplete(admin.player(), null, "custommob", args); }

    @Test void listsAreasAndWhoLivesThere() {
        assertTrue(say("list").contains("mill：faceless_lookout、faceless_scout、faceless_slinger、mill_rat"));
        String mill = say("list", "mill");
        assertTrue(mill.contains("◆ [Lv.6] 無面瞭望手"), mill);
        assertFalse(mill.contains("meadow_slime"));
        assertTrue(say("list", "moon").startsWith("沒有這個地區"));
    }
    @Test void putsOneIntoTheWorld() {
        assertTrue(say("spawn", "faceless_scout", "5").contains("無面斥候"));
        assertEquals(5, field.mobs.getMobLevel(field.monsters().getFirst().body));
        say("spawn", "faceless_lookout");
        assertEquals(6, field.mobs.getMobLevel(field.monsters().getLast().body));
    }
    @ParameterizedTest @ValueSource(strings = {"abc", "0", "61"}) void refusesLevelsThatDoNotExist(String level) {
        assertEquals("等級是 1 到 60。", say("spawn", "faceless_scout", level));
        assertTrue(field.monsters().isEmpty());
    }
    @Test void takesThemAwayAroundTheAdmin() {
        field.spawn("mill_rat", 5, 0, 3);
        field.spawn("mill_rat", 50, 0, 3);
        assertEquals("清掉了 1 隻。", say("kill", "10"));
        assertEquals(1, field.monsters().size());
        assertTrue(field.experience.isEmpty() && field.lying.isEmpty());
    }
    @Test void readsTheFilesAgainAndSaysWhatIsWrong() {
        field.spawn("mill_rat", 5, 0, 3);
        field.kinds = TestKinds.kinds(Map.of("mill_rat", "", "bad", "tier: huge"));
        String answer = say("reload");
        assertTrue(answer.contains("test.yml 的 bad：tier：沒有「huge」這種，可以寫的是 normal、elite、boss"), answer);
        assertEquals(1, field.mobs.getMobTypeCount());
    }
    @Test void completesWordsIdsAndAreas() {
        assertEquals(List.of("spawn"), complete("s"));
        assertEquals(List.of("faceless_scout"), complete("spawn", "faceless_sc"));
        assertEquals(List.of("mill", "mine"), complete("list", "mi"));
    }
}
