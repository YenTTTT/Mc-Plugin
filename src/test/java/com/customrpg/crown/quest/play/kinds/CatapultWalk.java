package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;

import static org.junit.jupiter.api.Assertions.*;

/** Gets hit once, learns to hide under the boards, and lets the first shot go into the river. */
final class CatapultWalk implements PlayStage.Walk {
    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "run" -> {
                on.go(-324.5, 64, 50);
                on.tick(134);
                on.photo("volley", -324, 65.7, 47.8, -324.4, 67.4, 62);
                on.tick(16);
                on.photo("bombs", -330.5, 71, 42.5, -323.5, 65.5, 58);
                int before = on.hero.wounds.size();
                for (int i = 0; i < 60 && on.hero.wounds.size() == before; i++) on.seconds(1);
                assertTrue(on.hero.wounds.size() > before, "Whoever stays gets a stone on the head");
                on.go(-325.8, 64, 54.5);
                int under = on.hero.wounds.size();
                on.seconds(9);
                assertEquals(under, on.hero.wounds.size(), "The boards hold");
                on.meets("those on the bridge");
                on.slayAll();
                on.go(-323, 64, 71);
                on.tick(10);
                on.photo("roof", -324.5, 65.6, 49.5, -325, 65.5, 56);
                on.go(-324.5, 69, 81);
                on.tick(4);
            }
            case "crew" -> {
                on.go(-327, 69, 81.5);
                on.tick(40);
                on.meets("the crew");
                on.tick(140);
                on.photo("crew", -328.5, 71.4, 79.5, -321, 70, 84);
                on.tick(60);
                on.fight(stage, 20);
            }
            case "fire" -> {
                on.go(-325, 69, 83);
                on.seconds(4);
                assertEquals(1, on.things("winch").size());
                on.touch("lever", 0);
                wind(on);
                on.touch("lever", 0);
                on.tick(20);
                on.photo("shot", -327.5, 71.8, 89, -323.5, 68.5, 74);
                on.seconds(5);
                for (int i = 0; i < 40 && on.now().equals(stage); i++) {
                    wind(on);
                    if (i == 0) on.photo("wound", -324.4, 70.6, 82, -324.5, 65.5, 66);
                    // It chimes when the shields walk into the ring.
                    on.hero.sounds.clear();
                    for (int k = 0; k < 40 && !on.hero.sounds.contains("block.note_block.pling"); k++) on.tick(4);
                    if (on.now().equals(stage) && !on.things("lever").isEmpty()) on.touch("lever", 0);
                    on.tick(32);
                    if (i == 0) on.photo("hit", -329.6, 69, 73.5, -324.5, 65.5, 62);
                    on.tick(14);
                    // Whoever has lost his shield can be beaten; the others stand in line and nothing hurts them.
                    for (var foe : on.foes()) if (!Boolean.TRUE.equals(on.stage.of(foe).memory.get("Invulnerable"))) on.slay(foe);
                    if (on.things("lever").isEmpty()) {
                        on.tick(68);
                        on.photo("wheel", -329, 69.5, 78, -326, 65.5, 66);
                        on.tick(22);
                        on.photo("splash", -324.4, 70.6, 82, -327, 65.5, 62);
                        on.seconds(6);
                    }
                }
                if (!on.crowded) assertTrue(on.hero.titles.stream().filter(title -> title.contains("命中")).count() >= 3, "Whoever waits for the chime hits");
            }
        }
    }
    private static void wind(PlayStage on) {
        for (int i = 0; i < 6 && !on.things("winch").isEmpty(); i++) on.touch("winch", 0);
    }
}
