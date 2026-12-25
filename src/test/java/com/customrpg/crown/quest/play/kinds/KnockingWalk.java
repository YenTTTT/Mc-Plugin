package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;

import static org.junit.jupiter.api.Assertions.*;

/** Opens every barrel, then runs after the runner and meets whoever comes to look. */
final class KnockingWalk implements PlayStage.Walk {
    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "barrels" -> {
                on.go(458, 55, 266);
                on.tick(76);
                on.photo("knock", 458.5, 57, 270, 452.5, 55.6, 262);
                assertEquals(10, on.things("barrel").size());
                for (int i = 0; on.now().equals(stage) && !on.things("barrel").isEmpty(); i++) {
                    on.touch("barrel", on.things("barrel").getFirst());
                    on.tick(12);
                    if (i == 4) on.photo("open", 474, 56.8, 254, 468.5, 55.5, 248.5);
                    on.slayAll();
                    on.tick(50);
                }
                on.fight(stage, 20);
            }
            case "runner" -> {
                on.tick(30);
                on.meets("the runner");
                assertTrue(on.foes().size() <= 1, "Nobody but the runner");
                on.photo("runner", 458.5, 57, 271, 466, 55.5, 265.5);
                on.slayAll();
                on.tick(40);
                on.meets("those who come to look");
                on.fight(stage, 20);
            }
        }
    }
}
