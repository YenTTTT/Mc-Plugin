package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class KnockingTest {
    /** Whoever listens well leaves the full barrels alone, and must not be punished for it. */
    @Test void thoseWhoAreStillInsideClimbOutOneAfterTheOther(@TempDir Path folder) {
        int waited = 0;
        // What is in which barrel is luck, and sometimes nobody is left. It goes on until enough of them have climbed out.
        for (int round = 0; round < 60 && waited < 8; round++) {
            var on = PlayStage.open(folder.resolve("r" + round));
            on.before(on.hero, 7);
            on.seconds(2);
            while (!on.things("barrel").isEmpty()) {
                on.touch("barrel", on.things("barrel").getFirst());
                on.slayAll();
                on.seconds(2);
            }
            for (int i = 0; i < 20 && on.now().equals("barrels"); i++) {
                on.seconds(4);
                assertTrue(on.foes().size() <= 2, "At once: " + on.foes().size());
                waited += on.foes().size();
                on.slayAll();
            }
            assertEquals("runner", on.now());
        }
        assertTrue(waited >= 8, "Climbed out: " + waited);
    }
}
