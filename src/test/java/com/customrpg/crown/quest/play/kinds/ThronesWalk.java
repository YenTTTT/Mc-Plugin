package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;

import static org.junit.jupiter.api.Assertions.*;

/** Goes once around the hall, listens to everybody, and kneels where nobody sits. */
final class ThronesWalk implements PlayStage.Walk {
    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "voices" -> {
                on.tick(20);
                on.photo("hall", .5, 72, 13.5, .5, 70.5, -6);
                for (int i = 0; i < 12 && on.now().equals(stage); i++) {
                    on.hero.walk(on.stage.crown.plays().where(on.hero.player));
                    on.tick(60);
                    // From beside the one who listens.
                    if (i == 2) { double x = on.hero.at.getX(), z = on.hero.at.getZ(); on.tick(26); on.photo("king", x * .8 - z * .12, 71.4, z * .8 + x * .12, x * 1.25, 71.4, z * 1.25); }
                    if (i == 6) { on.tick(40); on.photo("half", .5, 82, 1.5, .5, 69, .4); }
                }
                on.seconds(6);
            }
            case "gap" -> {
                on.go(.5, 69, 6);
                on.sneak();
                on.tick(10);
                on.photo("star", .5, 74, 14, .5, 68, -9);
                assertEquals(stage, on.now(), "Kneeling somewhere else changes nothing");
                on.go(.5, 69, -14.8);
                on.tick(10);
                on.sneak();
                on.tick(ThronesVfx.BOW + 24);
                on.photo("king_bows", 8, 71.5, -10, 13, 71.4, -13.5);
                on.photo("bow", .5, 72.5, -21, .5, 70, 0);
                on.tick(ThronesVfx.SINK - ThronesVfx.BOW - 24);
                on.photo("turn", 6.5, 74.5, -13, 0, 69.5, 2);
                on.tick(36);
                on.photo("open", .5, 76, -20, .5, 69.5, 2);
                on.tick(40);
            }
        }
    }
}
