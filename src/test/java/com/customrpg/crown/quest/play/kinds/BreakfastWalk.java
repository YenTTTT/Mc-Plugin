package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;

import static org.junit.jupiter.api.Assertions.*;

/** Leaves the first pancake to the hen, runs into every other ring, and takes the lid off the soup. */
final class BreakfastWalk implements PlayStage.Walk {
    private static int shown(PlayStage on, String what) { return (int) on.stage.shown.stream().filter(name -> name.startsWith(what)).count(); }
    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "pancakes" -> {
                // Out of the way, so the first one is missed.
                on.go(552, 73, 188);
                int before = shown(on, "play_butter"), caught = before;
                for (int i = 0; i < 80 && shown(on, "play_cake_") == 0; i++) on.tick(2);
                on.tick(30);
                on.photo("ring", 544.5, 76.2, 188.5, 537.5, 75.2, 178.5);
                on.photo("stove", 535.6, 74.9, 178.2, 531.8, 74.3, 176);
                on.tick(40);
                assertEquals(before, shown(on, "play_butter"), "Nobody was there");
                for (int i = 0; i < 2000 && on.now().equals(stage); i++) {
                    on.hero.walk(on.stage.crown.plays().where(on.hero.player));
                    on.tick(2);
                    if (i == 20) on.photo("hen", 545, 75.6, 186, 540, 73.4, 180);
                    if (shown(on, "play_butter") == caught) continue;
                    caught++;
                    on.tick(4);
                    var at = on.hero.at;
                    if (caught == 4) on.photo("plate", at.getX() + 1.6, 75.2, at.getZ() + 2.2, at.getX(), 74, at.getZ());
                }
                assertTrue(caught >= 5, "Only " + caught + " now " + on.now() + on.stage.warnings + on.recorder.failures + on.stage.shown);
            }
            case "soup" -> {
                on.go(541.6, 73, 182.4);
                on.tick(36);
                on.photo("served", 543.4, 75.2, 184, 538, 76, 180.5);
                on.tick(36);
                on.photo("lid", 541.6, 74.9, 180.3, 539, 74.4, 181.5);
                on.touch("lid", 0);
                on.go(541.6, 73, 182.4);
                on.tick(30);
                on.photo("soup", 536.9, 75.4, 183, 539, 74.3, 181.5);
                on.tick(120);
                on.photo("mayor", 537.2, 74.9, 180.4, 539, 74.9, 181.5);
                on.tick(140);
                on.photo("empty", 541.2, 75, 181.9, 539, 75, 181.5);
                on.seconds(8);
            }
        }
    }
}
