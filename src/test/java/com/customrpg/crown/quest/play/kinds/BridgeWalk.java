package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;

import static org.junit.jupiter.api.Assertions.*;

/** Lifts every visor, runs back behind the shields once and stays outside once, and brings the last one down. */
final class BridgeWalk implements PlayStage.Walk {
    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "visors" -> {
                on.go(101.5, 75, -313.5);
                on.tick(40);
                for (int i = 0; i < 3; i++) { on.photo("duel" + i, 99.5, 76.6, -308.9, 97.5, 76.3, -311.8); on.tick(14); }
                on.photo("bridge", 116, 77.4, -310.5, 103, 75.4, -314.5);
                assertEquals(8, on.things("visor").size());
                int empty = 0;
                while (!on.things("visor").isEmpty()) {
                    int next = on.things("visor").getFirst();
                    on.touch("visor", next);
                    on.tick(8);
                    if (next < 2) on.photo("lift" + next, next == 0 ? 90.3 : 92.7, 76.4, -314.4, next == 0 ? 92.6 : 90.4, 76, -315.5);
                    on.tick(16);
                    empty += on.foes().size();
                    on.slayAll();
                    on.tick(30);
                }
                if (!on.crowded) assertEquals(4, empty, "Half of them are empty");
                on.fight(stage, 10);
            }
            case "middle" -> {
                on.go(101.5, 75, -313.5);
                on.tick(100);
                on.meets("those from both ends");
                on.photo("line", 101.5, 77.6, -309.2, 101.5, 75.6, -314.5);
                int before = on.hero.wounds.size();
                on.tick(76);
                on.photo("roof", 93, 77.5, -309.5, 101, 76, -313.8);
                on.photo("inside", 99.4, 76.6, -313.5, 104.4, 76.4, -312.5);
                on.tick(24);
                on.photo("arrows", 91.5, 77.5, -309.5, 100, 75.6, -313.8);
                assertEquals(before, on.hero.wounds.size(), "Behind the shields nothing happens");
                on.go(110.5, 74.5, -313.5);
                for (int i = 0; i < 18 && on.now().equals(stage); i++) on.tick(10);
                if (!on.crowded) assertTrue(on.hero.wounds.size() > before, "Outside it does");
                on.fight(stage, 30);
            }
            case "banner" -> {
                on.go(107.5, 75, -313.5);
                on.tick(60);
                on.meets("the one with the flag");
                on.photo("standard", 104.5, 77, -311.5, 114.5, 76.4, -313.5);
                on.tick(68);
                on.photo("gust", 105.5, 77.6, -310, 112, 75.4, -313.8);
                on.slayAll();
                on.go(101.5, 75, -308.9);
                on.tick(84);
                on.photo("planted", 103, 77, -306.5, 101.5, 77.6, -313.5);
            }
        }
    }
}
