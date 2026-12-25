package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;

import static org.junit.jupiter.api.Assertions.*;

/** Lights pile after pile, lets one bucket through on the way, and asks the bookkeeper everything. */
final class RaidWalk implements PlayStage.Walk {
    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "fires" -> {
                on.go(457.5, 74, -132.5);
                on.tick(50);
                on.photo("light", 452.5, 76.2, -124.5, 457.5, 74, -133);
                on.tick(40);
                on.meets("those who wake up");
                on.tick(60);
                on.photo("burn", 461.5, 75.6, -134.5, 456.5, 74.6, -133);
                // Nobody stops the first bucket.
                on.seconds(8);
                on.go(457.5, 74, -132.5);
                for (int i = 0; i < 40 && on.now().equals(stage); i++) {
                    var here = on.stage.crown.plays().where(on.hero.player);
                    if (here != null) on.hero.walk(here);
                    on.slayAll();
                    on.seconds(3);
                }
            }
            case "clerk" -> {
                on.go(459, 73, -120.5);
                on.seconds(3);
                on.hero.click("play_clerk");
                on.seconds(8);
                assertEquals(3, on.hero.choices.size());
                on.hero.answer("盔甲賣給誰");
                on.seconds(12);
                on.hero.answer("他買這些做什麼");
                on.seconds(12);
                on.hero.answer("他拿什麼付錢");
                on.seconds(8);
                on.photo("coin", 462.6, 74.9, -118.9, 460.5, 74.4, -121.5);
                on.seconds(8);
            }
        }
    }
}
