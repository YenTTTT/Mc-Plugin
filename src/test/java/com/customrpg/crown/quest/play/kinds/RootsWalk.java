package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;

import static org.junit.jupiter.api.Assertions.*;

/** Cuts the knots while they are open, is caught once by the roots and once by the thorns, and counts the years. */
final class RootsWalk implements PlayStage.Walk {
    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "knots" -> {
                on.go(321.5, 58, -194);
                on.meets("those who guard them");
                on.slayAll();
                on.photo("knots", 318.5, 59.7, -187.5, 320.5, 59.2, -200.5);
                int before = on.hero.wounds.size();
                for (int i = 0; i < 80 && on.hero.wounds.size() == before; i++) on.tick(2);
                on.tick(5);
                assertTrue(on.hero.wounds.size() > before, "The roots strike whoever stays");
                on.photo("grab", 316, 60.4, -191, 321.5, 58.6, -197);
                for (int i = 0; i < 40 && on.now().equals(stage); i++) {
                    if (i == 0) { on.photo("wall", 327.5, 59.7, -196.5, 334.3, 59.8, -194.5); on.photo("ceiling", 308.5, 59.7, -190.5, 306.5, 60.6, -196.5); }
                    int broken = on.smash();
                    assertTrue(broken < 3, "They never open all at once");
                    if (broken > 0) { on.tick(12); on.photo("burst" + i, 317, 59.8, -193, 320.5, 59.4, -200.5); }
                    on.slayAll();
                    on.tick(20);
                }
            }
            case "rings" -> {
                on.go(293, 55, -181);
                on.tick(70);
                on.photo("rings", 289, 58.6, -180.5, 291.5, 54.6, -168);
                on.go(291.5, 55, -162.5);
                int before = on.hero.wounds.size();
                on.go(286, 55, -169.5);
                for (int i = 0; i < 60 && on.now().equals(stage); i++) {
                    var here = on.stage.crown.plays().where(on.hero.player);
                    if (on.things("black").isEmpty()) on.hero.walk(here); else { on.photo("black", 291, 58.2, -160, 291.5, 54.6, -169.5); on.touch("black", 0); }
                    on.tick(24);
                    if (i == 2) on.photo("thorns", 283, 57.8, -176, 291.5, 55, -168.5);
                    on.slayAll();
                }
                assertTrue(on.hero.wounds.size() - before < 8, "One can get through");
            }
            case "warden" -> {
                on.go(293, 55, -179);
                on.tick(40);
                on.photo("warden", 290, 57, -181, 291.5, 55.8, -168);
                on.meets("the warden");
                on.slayAll();
                on.tick(36);
                on.photo("whole", 288.5, 57.4, -181, 291.5, 56, -168);
            }
        }
    }
}
