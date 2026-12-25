package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;
import org.bukkit.entity.LivingEntity;

import static org.junit.jupiter.api.Assertions.*;

/** Takes the lamp, draws everybody into its light, lights the street and turns it on the one before the gate. */
final class LampsWalk implements PlayStage.Walk {
    private static final double[][] BESIDE = {{-3.9, 24.5}, {4.9, 24.5}, {-3.9, 12.5}, {4.9, 12.5}, {-3.9, .5}, {4.9, .5}, {-3.9, -11.5}, {4.9, -11.5}};
    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "flame" -> {
                on.photo("street", .5, -19.2, 37, .5, -32, 12);
                on.go(1.5, -33, 23.5);
                on.seconds(2);
                on.tick(10);
                on.photo("old", -.6, -31.2, 25.6, 2.2, -31.8, 21);
                on.hero.click("play_old");
                on.seconds(9);
                on.go(.5, -33, 21.5);
                on.tick(10);
                on.go(.5, -33, 21);
                on.tick(4);
                on.meets("those whom the light wakes");
                on.photo("light", .5, -31.2, 26, .5, -32, 16);
                on.fight(stage, 20);
            }
            case "avenue" -> {
                on.go(.5, -33, 20.5);
                on.tick(10);
                for (int i = 0; i < 40 && on.now().equals(stage); i++) {
                    var lamps = ((Lamps) on.play()).posts;
                    var next = lamps.stream().filter(post -> post.lit < 0).findFirst().orElse(null);
                    if (next == null) { on.slayAll(); on.seconds(3); continue; }
                    on.go(BESIDE[next.number][0], -33, BESIDE[next.number][1]);
                    on.tick(24);
                    if (i == 3) on.photo("lamp", .2, -31.2, 18.5, 6, -31, 10.5);
                    for (LivingEntity foe : on.foes()) assertEquals(((Lamps) on.play()).bright(foe.getLocation()), !foe.isInvulnerable(), "Only what stands in the light can be struck");
                    // The first who comes to put a lamp out gets his way.
                    if (i != 3) on.slayAll();
                    on.tick(28);
                    if (i == 3) { on.tick(30); on.photo("names", -2.5, -31.2, 5.5, 7.5, -30.9, 11.5); }
                    if (i == 5) on.photo("half", .5, -29, 26, .5, -32, -4);
                }
            }
            case "gatekeeper" -> {
                on.go(.5, -33, -6);
                on.tick(20);
                on.meets("the one before the gate");
                on.photo("dark", -2, -31.2, -6.5, .8, -31, -15);
                for (LivingEntity foe : on.foes()) assertTrue(foe.isInvulnerable(), "He stands in the dark");
                for (int i = 0; i < 20 && on.now().equals(stage) && !on.things("lamp").isEmpty(); i++) {
                    if (i == 0) for (int lamp : new int[]{6, 5, 2}) on.touch("lamp", lamp); else on.touch("lamp", i % 8);
                    on.tick(12);
                    if (i == 0) { on.go(.5, -33, -8); on.tick(4); on.photo("beams", -3.5, -29.5, 3, 1, -31, -14); }
                    for (LivingEntity foe : on.foes()) assertFalse(foe.isInvulnerable(), "The light of the street is on him");
                    on.slayAll();
                }
                on.tick(90);
                on.go(.5, -33, -12);
                on.photo("everybody", .5, -28.5, -18.5, .5, -32.5, 6);
                on.tick(40);
            }
        }
    }
}
