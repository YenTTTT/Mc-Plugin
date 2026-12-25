package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;
import org.bukkit.Location;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Lets the room boil over once, then shuts the doors; loses one face and puts the others to sleep. */
final class FurnaceWalk implements PlayStage.Walk {
    private static final double[][] LEAN = {{11.1, 332}, {15.5, 322.9}, {19.9, 332}};
    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "doors" -> {
                on.go(15.5, 57, 336);
                on.tick(30);
                on.photo("open", 13.2, 58.7, 337.5, 18.5, 58.4, 329);
                on.meets("the smiths");
                // Nobody touches a door: it boils over, and only between the anvils one stays dry.
                on.go(9, 57, 337);
                boil(on);
                int before = on.hero.wounds.size();
                on.tick(46);
                assertTrue(on.hero.wounds.size() > before, "It burns beside the rivers");
                on.tick(8);
                on.photo("boil", 15.5, 59.6, 341.5, 14.5, 57, 331);
                on.go(1.5, 57, 341.9);
                boil(on);
                on.go(15.5, 57, 332);
                before = on.hero.wounds.size();
                on.tick(46);
                assertEquals(before, on.hero.wounds.size(), "Between the anvils nothing happens");
                on.slayAll();
                for (int i = 0; i < 200 && on.now().equals(stage); i++) {
                    double[] door = LEAN[i % 3];
                    on.go(door[0], 57, door[1]);
                    on.tick(30);
                    if (i == 0) on.photo("lean", 14.8, 58.8, 335.4, 10, 58.5, 331.6);
                    on.tick(40);
                    if (i > 6) on.slayAll();
                    if (i == 8) on.photo("shut", 15.5, 58.9, 341, 14.5, 58.6, 328);
                }
            }
            case "moulds" -> {
                on.go(47, 57, 332);
                on.tick(40);
                on.photo("faces", 50.9, 58.65, 323.9, 51.5, 58.2, 321.4);
                assertEquals(6, on.things("mould").size());
                on.touch("mould", 0);
                assertEquals(6, on.things("mould").size(), "Not without water");
                // One is forgotten.
                for (int i = 0; i < 40 && on.things("mould").size() == 6; i++) on.seconds(1);
                on.tick(4);
                on.meets("the one that got up");
                for (int i = 0; i < 8 && on.now().equals(stage) && !on.things("mould").isEmpty(); i++) {
                    on.touch("water", 0);
                    on.touch("mould", on.things("mould").getFirst());
                    if (i == 1) { on.tick(8); on.photo("quench", 47.6, 58.7, 326, 47.9, 58, 321.6); on.tick(20); }
                    on.slayAll();
                    on.tick(20);
                }
                on.fight(stage, 20);
            }
            case "crucible" -> {
                on.go(49.5, 57, 341);
                on.seconds(2);
                on.meets("the one with the shovel");
                if (!on.crowded) {
                    on.photo("comes", 49.5, 58.7, 336, 49.5, 58.6, 345);
                    on.touch("water", 0);
                    Location at = on.stage.of(on.foes("faceless_crucible").getFirst()).at;
                    on.go(at.getX() + 1.5, 57, at.getZ() - 1.5);
                    on.tick(14);
                    on.photo("steam", 49, 59, 338, 49.5, 58.6, 345);
                    // He wakes them again.
                    for (int i = 0; i < 20 && on.things("mould").isEmpty(); i++) on.seconds(1);
                    assertEquals(List.of(1), List.of(on.things("mould").size()));
                    on.touch("water", 0);
                    on.touch("mould", on.things("mould").getFirst());
                    on.tick(20);
                    on.slay(on.foes("faceless_crucible").getFirst());
                    on.tick(80);
                    on.photo("crown", 49.5, 58.7, 339, 49.5, 61.3, 330);
                }
                on.seconds(8);
            }
        }
    }
    /** Waits for the big warning. */
    private static void boil(PlayStage on) {
        on.hero.sounds.clear();
        for (int i = 0; i < 200 && !on.hero.sounds.contains("entity.elder_guardian.curse"); i++) on.tick(4);
        assertTrue(on.hero.sounds.contains("entity.elder_guardian.curse"), "It boils over sooner or later");
    }
}
