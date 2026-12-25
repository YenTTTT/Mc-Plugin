package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayStage;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class RaidTest {
    @TempDir Path folder;
    private PlayStage on;

    @BeforeEach void theFirstPileBurns() {
        on = PlayStage.open(folder);
        on.before(on.hero, 11);
        on.seconds(2);
        on.slayAll();
        on.go(457.5, 74, -132.5);
        on.tick(90);
    }
    private boolean burns() { return !on.hero.chat.contains("　火被澆熄了。要重點一次。"); }
    /** Whoever comes in addition to those who woke up has a bucket. */
    private LivingEntity carrier(Set<LivingEntity> known) {
        for (int i = 0; i < 160; i++) {
            for (var foe : on.foes()) if (!known.contains(foe)) return foe;
            on.tick(1);
        }
        throw new AssertionError("Nobody comes with a bucket");
    }

    @Test void oneBlowSpillsTheBucket() {
        var woken = new HashSet<>(on.foes());
        for (int i = 0; i < 2; i++) {
            var carrier = carrier(woken);
            on.tick(10);
            on.hurt(carrier, i == 1);
            on.tick(8);
            assertEquals(woken, new HashSet<>(on.foes()), "He runs");
        }
        on.seconds(3);
        assertTrue(burns());
    }
    /** Those who struggle would get more and more of them. */
    @Test void aFireThatHasToBeLitAgainWakesNobodyNew() {
        int woken = on.foes().size();
        assertTrue(woken >= 2, "The camp wakes up");
        for (int round = 0; round < 3; round++) {
            on.go(450, 73, -110);
            on.seconds(20);
            assertEquals(woken, on.foes().size(), "The one with the bucket has put it out and is gone");
            on.go(457.5, 74, -132.5);
            on.tick(90);
            assertEquals(woken, on.foes().size(), "Burning again");
        }
        assertFalse(burns());
    }
}
