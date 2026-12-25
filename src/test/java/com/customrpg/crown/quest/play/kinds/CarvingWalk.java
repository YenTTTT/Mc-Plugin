package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;

import static org.junit.jupiter.api.Assertions.*;

/** Strikes too early once, then listens to the beat. */
final class CarvingWalk implements PlayStage.Walk {
    @Override public void play(PlayStage on, String stage) {
        var stone = (Carving) on.play();
        switch (stage) {
            case "stone" -> {
                on.go(.5, -32, -65.8);
                while (stone.beat() != 6) on.tick(1);
                on.touch("stone", 0);
                assertEquals(0, stone.cut, "Too early cuts nothing");
                on.tick(30);
                int strikes = 0;
                for (; strikes < 40 && CarvingVfx.finished(stone.cut) < CarvingVfx.LETTERS; strikes++) {
                    do on.tick(1); while (stone.beat() != Carving.CLOSE - 2);
                    if (strikes == 2) on.photo("ring", .5, -29.9, -65, .5, -29, -67.6);
                    double before = stone.cut;
                    on.touch("stone", 0);
                    assertTrue(stone.cut > before, "In time");
                    on.tick(3);
                    if (strikes == 5) on.photo("cut", 2.4, -29.6, -65, .4, -29.2, -67.6);
                    on.tick(20);
                }
                assertEquals(on.stage.heroes.size() == 1 ? 10 : 30, strikes, "Ten for somebody alone, a stroke each where many could help");
                on.go(2.6, -33, -64.2);
                on.tick(34);
                on.photo("done", .5, -29.9, -63.6, .5, -29.3, -67.6);
                on.tick(10);
            }
            case "name" -> {
                on.tick(110);
                on.photo("spoken", -.6, -30.8, -60.6, .5, -28.4, -67.6);
                on.tick(80);
                on.photo("lamps", .5, -29.4, -66.4, .5, -29.6, -40);
                on.tick(40);
            }
        }
    }
}
