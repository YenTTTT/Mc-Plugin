package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;

import static org.junit.jupiter.api.Assertions.*;

/** Follows a wrong trail once, stands up at the wrong moment once, pulls too early once, and then waits for the whole pack. */
final class TracksWalk implements PlayStage.Walk {
    @Override public void play(PlayStage on, String stage) {
        switch (stage) {
            case "tracks" -> {
                on.tick(30);
                on.photo("trail", -460.5, 78.7, 299.5, -449, 77, 304.5);
                for (int sign = 1; sign <= 6; sign++) {
                    assertEquals(sign, on.things("sign").getFirst());
                    if (sign == 2) { on.tick(50); on.photo("fork", -450, 79.6, 307.4, -445, 77, 302.5); on.touch("wrong", 2); on.slayAll(); }
                    if (sign == 4) { on.tick(40); on.touch("wrong", 4); on.tick(10); on.meets("the wolves"); on.slayAll(); }
                    on.touch("sign", sign);
                    on.tick(30);
                    if (sign == 1) on.photo("sign1", -450.4, 78.4, 303.2, -447.8, 77.6, 305);
                    if (sign == 4) on.meets("those who come back for the bones");
                    on.slayAll();
                }
                on.seconds(3);
            }
            case "bait" -> {
                on.touch("meat", 0);
                on.tick(10);
                on.go(-429.5, 77, 301.5);
                on.tick(10);
                assertEquals(3, on.things("rope").size());
                on.go(-436.5, 77, 299.2);
                on.hero.player.setSneaking(true);
                // The first one comes, and somebody stands up.
                patient(on, stage, 8);
                if (on.now().equals(stage)) on.meets("the first one");
                on.hero.player.setSneaking(false);
                patient(on, stage, 8);
                assertEquals(0, on.foes().size(), "They run when they see somebody");
                on.hero.player.setSneaking(true);
                // Too early the first time, and then not before everybody has come: a bell says so.
                patient(on, stage, 9);
                for (int i = 0; i < 6 && on.now().equals(stage); i++) {
                    if (i == 1) on.photo("waiting", -436, 78.3, 299.3, -429.5, 77.8, 300.5);
                    if (!on.crowded) pull(on);
                    if (i == 1) on.photo("caught", -434.2, 79.2, 304.6, -429.5, 77.6, 300.6);
                    on.slayAll();
                    on.hero.sounds.clear();
                    for (int k = 0; k < 60 && on.now().equals(stage) && !on.hero.sounds.contains("block.note_block.bell"); k++) on.tick(10);
                }
            }
            case "alpha" -> {
                on.hero.player.setSneaking(false);
                on.go(-429, 77, 306);
                on.tick(30);
                on.photo("roar", -429.5, 78.6, 308.5, -429, 79.6, 297);
                int before = on.hero.wounds.size();
                on.go(-428.5, 77, 304.5);
                on.tick(56);
                if (!on.crowded) {
                    assertTrue(on.hero.wounds.size() > before, "It lands on whoever stays");
                    on.photo("landing", -433.5, 79.2, 310, -428.5, 77.8, 303);
                    on.seconds(3);
                    var alpha = on.foes("molten_alpha").getFirst();
                    alpha.teleport(on.at(-429.5, 77, 301));
                    on.touch("rope", 0);
                    on.tick(20);
                    on.photo("king", -434.8, 79, 305, -429.5, 77.9, 300.8);
                    on.slay(alpha);
                    on.tick(20);
                    on.go(-425, 77, 303.2);
                    on.photo("out", -425.4, 78.9, 299.4, -429.5, 77.8, 301.6);
                    on.tick(104);
                    on.photo("empty", -425.4, 78.9, 299.4, -429.5, 78.2, 301.6);
                }
                on.seconds(5);
            }
        }
    }
    private static void patient(PlayStage on, String stage, int seconds) { for (int i = 0; i < seconds * 2 && on.now().equals(stage); i++) on.tick(10); }
    private static void pull(PlayStage on) {
        on.touch("rope", 0);
        on.go(-436.5, 77, 299.2);
        on.tick(12);
    }
}
