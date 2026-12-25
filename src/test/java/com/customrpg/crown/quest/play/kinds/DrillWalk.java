package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.Play.Use;
import com.customrpg.crown.quest.play.PlayStage;

import static org.junit.jupiter.api.Assertions.*;

/** Hits, uses two skills and does not find the third, stands in the way of the first bale and of no other, and passes the exam. */
final class DrillWalk implements PlayStage.Walk {
    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "plain" -> {
                on.go(541.5, 74, 438.5);
                on.tick(14);
                on.photo("weave", 541.5, 75.7, 441.5, 543.5, 74.9, 435.5);
                on.tick(16);
                on.meets("the first dummies");
                on.seconds(3);
                assertTrue(on.foes().stream().noneMatch(on.hunting::contains), "Straw strikes nobody who has not struck it");
                if (!on.foes().isEmpty()) on.hurt(on.foes().getFirst(), true);
                on.fight(stage, 20);
            }
            case "skills" -> {
                on.tick(40);
                on.meets("something to hit");
                on.use(Use.RACE);
                on.tick(40);
                on.photo("signs", 541.5, 75.7, 441.5, 541.5, 76.6, 431);
                for (int i = 0; i < 6; i++) { on.slayAll(); on.seconds(4); }
                assertTrue(on.foes().isEmpty(), "They do not get up for ever");
                assertEquals(stage, on.now());
                on.use(Use.TALENT);
                on.use(Use.TALENT);
                // The art of the weapon never comes. He lets it pass.
                on.seconds(34);
                assertEquals(stage, on.now());
                on.seconds(6);
            }
            case "dodge" -> {
                int before = on.hero.wounds.size();
                on.go(541.5, 74, 440.5);
                for (int i = 0; i < 60 && !on.stage.shown.contains("play_bale"); i++) on.tick(2);
                on.tick(44);
                on.photo("bale", 539.5, 75.7, 438.4, 548, 75, 440.6);
                on.tick(40);
                assertTrue(on.hero.wounds.size() > before, "Whoever stays is run over");
                before = on.hero.wounds.size();
                // Between the lanes, until the ring comes; then in the middle, where it is quiet as well.
                on.go(541.3, 74, 437.6);
                boolean across = false, rain = false;
                for (int i = 0; i < 600 && on.now().equals(stage); i++) {
                    on.tick(2);
                    if (!across && on.stage.shown.stream().filter("play_bale"::equals).count() == 4) { across = true; on.tick(30); on.photo("across", 536, 76.6, 444, 543, 74.6, 435); }
                    if (!rain && on.stage.shown.contains("play_rain")) { rain = true; on.tick(34); on.photo("rain", 541.5, 75.7, 441, 541.5, 77.2, 431); on.tick(16); on.photo("rain_hits", 541.5, 75.7, 441, 541.5, 75, 431); }
                }
                assertEquals(before, on.hero.wounds.size(), "Whoever steps aside is not");
            }
            case "exam" -> {
                on.go(539, 74, 439);
                on.tick(38);
                on.photo("rise", 539, 75.7, 439, 544.8, 75.6, 437.8);
                on.tick(34);
                on.photo("head", 539, 75.7, 439, 544.8, 75.8, 437.8);
                on.tick(30);
                on.meets("the captain");
                assertTrue(on.crowded || on.hunting.containsAll(on.foes("straw_captain")), "The captain does not wait");
                on.photo("captain", 539, 75.7, 439, 544.8, 75.8, 437.8);
                on.slayAll();
                on.tick(26);
                on.photo("straw", 541, 75.7, 443, 540.5, 76.2, 437);
                on.tick(24);
                on.photo("hat", 539.5, 75.7, 438.5, 536.5, 75.6, 436.5);
                on.fight(stage, 20);
            }
        }
    }
}
