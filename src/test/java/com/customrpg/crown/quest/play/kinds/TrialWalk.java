package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;
import com.customrpg.crown.quest.play.kinds.Trial.Proof;

import static org.junit.jupiter.api.Assertions.*;

/** Lays down two wrong things first, changes the mind once, and then answers every question. */
final class TrialWalk implements PlayStage.Walk {
    @Override public void play(PlayStage on, String stage) {
        if (stage.equals("oath")) {
            on.go(290.5, 127, -499);
            on.photo("down", 290.5, 128.9, -499.5, 290.5, 130.4, -514);
            on.touch("pan", 0);
            on.tick(70);
            on.photo("aisle", 290.5, 128.7, -497.5, 290.5, 129.6, -514);
            wrong(on, Proof.PANCAKE);
            wrong(on, Proof.HELMET);
            on.photo("proofs", 290.8, 128.8, -499.6, 290.3, 127.9, -507);
            assertNotEquals(Proof.RUBBING, answer(on), "The number of peoples comes last");
            on.tick(88);
            answer(on);
            on.tick(56);
        } else {
            on.tick(70);
            assertEquals(Proof.RUBBING, answer(on));
            on.photo("right", 290, 128.7, -503.5, 291, 130.6, -514);
            on.tick(88);
            on.photo("feather", 290.5, 128.7, -506.5, 289.5, 130, -514);
            on.seconds(6);
        }
    }
    /** Takes something else first and changes the mind. */
    private static Proof answer(PlayStage on) {
        Proof right = wanted(on);
        assertNotNull(right);
        on.touch("proof", (right.ordinal() + 1) % 5);
        on.touch("proof", right.ordinal());
        on.touch("pan", 0);
        on.go(292, 127, -509.5);
        on.tick(62);
        return right;
    }
    private static Proof wanted(PlayStage on) { return ((Trial) on.play()).wanted(); }
    private static void wrong(PlayStage on, Proof proof) {
        Proof wanted = wanted(on);
        if (wanted == proof) return;
        on.touch("proof", proof.ordinal());
        on.touch("pan", 0);
        assertNull(wanted(on), "She waits until the scales hang still");
        on.tick(14);
        on.photo("wrong_" + proof.key(), 290.5, 128.7, -506.5, 291, 129.8, -514);
        on.tick(60);
        assertEquals(wanted, wanted(on), "A mistake costs nothing but time");
        assertEquals(5, on.things("proof").size());
    }
}
