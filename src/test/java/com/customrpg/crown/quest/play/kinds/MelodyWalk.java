package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Listens, gets one wrong, and in the end strikes the place where nothing is. */
final class MelodyWalk implements PlayStage.Walk {
    private static final int[] ROWS = {3, 4, 5};
    private static final int PAUSE = 44;
    /** What the panel says behind its squares. */
    private static int done(PlayStage on) {
        on.tick(2);
        return on.stage.board(on.hero).lines().stream().filter(line -> line.endsWith("/13")).mapToInt(line -> Integer.parseInt(line.substring(line.lastIndexOf(' ') + 1, line.length() - 3))).findFirst().orElse(-1);
    }

    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "names" -> {
                assertEquals(12, on.things("stone").size());
                assertEquals(List.of(0), on.things("grass"));
                // He has begun already, while they still stood before him. The stones are deaf until he is through.
                for (int i = 0; i < 20 && done(on) < 1; i++) { on.touch("stone", 0); on.tick(14); }
                assertEquals(1, done(on));
                on.touch("stone", 0);
                assertEquals(1, done(on), "Two people may strike the same stone");
                on.touch("stone", 7);
                assertEquals(0, done(on), "Wrong, so the row begins again");
                on.go(-324.5, 92, -474.5);
                on.tick(PAUSE + 28);
                on.photo("sings", -329.5, 94, -472.6, -320.5, 92.8, -479.5);
                on.seconds(6);
                on.touch("grass", 0);
                int first = 0;
                for (int row : ROWS) {
                    for (int i = 0; i < row; i++) on.touch("stone", first + i);
                    first += row;
                    assertEquals(first, done(on));
                    if (first == 7) on.photo("row", -330.5, 94, -471.5, -324, 92.8, -484);
                    if (first < 12) on.seconds(10);
                }
                on.seconds(3);
            }
            case "gap" -> {
                on.go(-322, 92, -474.5);
                on.tick(26);
                on.photo("gap", -319.6, 94, -476.4, -314.4, 92.2, -479.6);
                on.touch("stone", 4);
                assertEquals(12, done(on));
                on.touch("grass", 0);
                on.go(-319.5, 92, -476);
                on.tick(68);
                on.photo("thirteen", -321.6, 93.9, -476.2, -314.5, 94, -480);
                on.photo("ring", -331, 99.5, -470, -318, 93, -479.5);
                on.tick(38);
                on.photo("breaks", -320.6, 93.9, -478, -314.5, 94.4, -479.8);
                on.seconds(6);
            }
        }
    }
}
