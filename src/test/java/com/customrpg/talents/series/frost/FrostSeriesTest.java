package com.customrpg.talents.series.frost;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What the optician promises: crystals bend light to enemies nobody aimed at, frost closes at five, light breaks it, and nothing stays behind. */
class FrostSeriesTest {
    private static final double LITTLE = 1e-6, SHATTER = .4;
    private static Arena arena() { return Arena.of(TalentBranch.FROST); }
    /** A beginner: only these talents, each at its first rank. */
    private static Arena beginner(String... known) {
        Arena arena = Arena.of(TalentBranch.FROST, 0);
        for (String id : known) arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, 1);
        return arena;
    }
    private static String gauge(Arena arena, Player player) { return String.valueOf(arena.hub.of(TalentBranch.FROST).gauge(player)); }
    private static String gauge(Arena arena) { return gauge(arena, arena.player); }
    private static double power(Arena arena, String talent, int rank) { return arena.tree.talent(talent).power(rank); }
    private static void unharmed(Arena arena) { assertTrue(arena.recorder.failures.isEmpty(), () -> String.valueOf(arena.recorder.failures)); }
    /** Leaves a crystal standing straight ahead, where the thorns end when they find nobody. */
    private static void crystalAhead(Arena arena) { arena.look(0, 0); assertTrue(arena.cast("frost_nova")); arena.tick(16); }

    @Test void aCrystalBendsTheRayToAnEnemyNobodyAimedAt() {
        Arena bare = beginner("frost_shard");
        Fighter missed = bare.foe(4, 11);
        bare.look(0, 0); assertTrue(bare.cast("frost_shard")); bare.tick(12);
        assertEquals(0, missed.taken(), LITTLE, "without a crystal the ray passes by");

        Arena arena = beginner("frost_shard", "frost_nova");
        crystalAhead(arena);
        assertEquals("§b冰晶 1／3", gauge(arena));
        Fighter aside = arena.foe(4, 11), friend = arena.friend(-3, 11);
        arena.look(0, 0); assertTrue(arena.cast("frost_shard")); arena.tick(12);
        assertEquals(power(arena, "frost_shard", 1) * .6, aside.taken(), LITTLE);
        assertEquals(0, friend.taken(), LITTLE);
        unharmed(arena); unharmed(bare);
    }

    @Test void wallsStopTheBentRay() {
        Arena arena = beginner("frost_shard", "frost_nova");
        crystalAhead(arena);
        Fighter hidden = arena.foe(5, 10);
        arena.wall(2.5, 5, 3, 15, 4);
        arena.look(0, 0); assertTrue(arena.cast("frost_shard")); arena.tick(12);
        assertEquals(0, hidden.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void fiveLayersFreezeAndLightBreaksTheIceOnce() {
        Arena arena = beginner("frost_shard");
        Fighter foe = arena.foe(0, 4), beside = arena.foe(1.8, 4), far = arena.foe(6, 4);
        arena.basics(foe, 4);
        assertEquals("null", gauge(arena));
        arena.basic(foe); arena.tick(1);
        assertTrue(gauge(arena).endsWith("冰封 1"), gauge(arena));
        assertEquals(0, foe.taken(), LITTLE, "frost alone does not hurt");
        arena.lookAt(foe); assertTrue(arena.cast("frost_shard")); arena.tick(12);
        double k = power(arena, "frost_shard", 1);
        assertEquals(k + SHATTER, foe.taken(), LITTLE);
        assertEquals(SHATTER * .6, beside.taken(), LITTLE, "flying ice grazes the neighbour");
        assertEquals(0, far.taken(), LITTLE);
        assertEquals("null", gauge(arena), "the ice is spent");
        unharmed(arena);
    }

    @Test void iceThawsWhenNobodyBreaksIt() {
        Arena arena = beginner("frost_shard");
        Fighter foe = arena.foe(0, 4);
        arena.basics(foe, 5); arena.tick(45);
        assertEquals("null", gauge(arena));
        arena.lookAt(foe); assertTrue(arena.cast("frost_shard")); arena.tick(12);
        assertEquals(power(arena, "frost_shard", 1), foe.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void thePrismGivesABossAloneThreeRays() {
        Arena arena = beginner("frost_prism");
        Fighter boss = arena.foe(0, 8).health(1e6);
        arena.look(0, 20); assertTrue(arena.cast("frost_prism")); arena.tick(20);
        // The first ray counts in full, the next two on the same enemy for less.
        assertEquals(power(arena, "frost_prism", 1) * .6 * (1 + .4 * 2), boss.taken(), LITTLE);
        assertEquals(3, boss.hits.size());
        unharmed(arena);
    }

    @Test void theNumberOfCrystalsIsLimitedAndThePrismGoesLast() {
        Arena arena = beginner("frost_nova", "frost_prism");
        arena.look(0, 20); assertTrue(arena.cast("frost_prism")); arena.tick(12);
        for (int i = 0; i < 5; i++) { arena.look(60 + i * 50, 0); assertTrue(arena.cast("frost_nova")); arena.tick(16); }
        assertEquals("§b冰晶 3／3", gauge(arena));
        // Were the prism gone, its three rays would be too.
        Fighter foe = arena.foe(0, 8);
        arena.talents.getPlayerTalents(arena.player).setTalentLevel("frost_shard", 1);
        arena.look(0, 12); assertTrue(arena.cast("frost_shard")); arena.tick(8);
        assertTrue(foe.hits.size() >= 3, "only " + foe.hits.size() + " rays");
        assertEquals("§b冰晶 5／5", gaugeOfMaster());
        unharmed(arena);
    }
    private static String gaugeOfMaster() {
        Arena arena = arena();
        for (int i = 0; i < 7; i++) { arena.look(i * 50, 0); assertTrue(arena.cast("frost_nova")); arena.tick(14); }
        return gauge(arena);
    }

    @Test void theStatueBreaksOnceByHandOrByTime() {
        for (boolean byHand : new boolean[]{true, false}) {
            Arena arena = beginner("frost_step");
            Fighter foe = arena.foe(1.5, 0);
            arena.look(0, 0); assertTrue(arena.cast("frost_step")); arena.tick(10);
            assertEquals(0, foe.taken(), LITTLE);
            assertTrue(arena.hero.at.getZ() > 4, "the caster slides on");
            assertEquals(byHand, byHand && arena.again("frost_step"));
            arena.tick(130);
            assertEquals(power(arena, "frost_step", 1), foe.taken(), LITTLE);
            assertFalse(arena.again("frost_step"));
            unharmed(arena);
        }
    }

    @Test void everyMirrorAnswersOneHit() {
        Arena arena = beginner("frost_mirror");
        Fighter foe = arena.foe(0, 5);
        assertTrue(arena.cast("frost_mirror")); arena.tick(10);
        // Blows in the same moment break only one mirror.
        arena.hurt(foe, 1); arena.hurt(foe, 1); arena.tick(12);
        assertEquals(power(arena, "frost_mirror", 1) / 4, foe.taken(), LITTLE);
        for (int i = 0; i < 6; i++) { arena.hurt(foe, 1); arena.tick(12); }
        assertEquals(4, foe.hits.size(), "four mirrors, four answers");
        arena.tick(60);
        assertEquals("null", gauge(arena), "nothing is left to become a crystal");
        unharmed(arena);
    }

    @Test void theCrownFreezesABossAndACrowdDoesNotMultiplyTheIce() {
        Arena alone = arena();
        Fighter boss = alone.foe(0, 8).health(1e6);
        alone.lookAt(boss); assertTrue(alone.cast("frost_crown")); alone.tick(160);
        assertEquals(power(alone, "frost_crown", 1) + SHATTER, boss.taken(), .01);

        Arena crowd = arena();
        List<Fighter> foes = new ArrayList<>();
        for (int i = 0; i < 9; i++) foes.add(crowd.foe(i % 3 - 1, 7 + i / 3).health(1e6));
        Fighter friend = crowd.friend(0, 10);
        crowd.lookAt(foes.get(4)); assertTrue(crowd.cast("frost_crown")); crowd.tick(160);
        double most = foes.stream().mapToDouble(Fighter::taken).max().orElseThrow();
        assertTrue(most <= power(crowd, "frost_crown", 1) + SHATTER * 1.6 + .01, "took " + most);
        assertEquals(0, friend.taken(), LITTLE);
        unharmed(alone); unharmed(crowd);
    }

    @Test void twoOpticiansDoNotShareCrystalsOrFrost() {
        Arena arena = beginner("frost_shard", "frost_nova");
        Player other = (Player) arena.friend(0, -3).body;
        arena.talents.getPlayerTalents(other).setTalentLevel("frost_shard", 1);
        crystalAhead(arena);
        assertEquals("null", gauge(arena, other));
        Fighter foe = arena.foe(3, 3);
        arena.basics(foe, 3);
        for (int i = 0; i < 3; i++) arena.hub.basicHit(other, foe.body, 20);
        assertFalse(gauge(arena).contains("冰封"), "three and three are not five");
        arena.hub.cancel(other);
        arena.basics(foe, 2);
        assertEquals("§b冰晶 1／3 §f冰封 1", gauge(arena), "the other one leaving changes nothing here");
        unharmed(arena);
    }

    @Test void cancelStopsEverythingThatWasStillToCome() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 6).health(1e6);
        arena.lookAt(foe);
        for (String id : List.of("frost_prism", "frost_mirror", "frost_blizzard", "frost_lance", "frost_crown")) { arena.lookAt(foe); assertTrue(arena.cast(id), id); arena.tick(3); }
        arena.hub.cancel(arena.player);
        double before = foe.taken();
        arena.hurt(foe, 1); arena.tick(200);
        assertEquals(before, foe.taken(), LITTLE);
        assertEquals("null", gauge(arena));
        assertEquals(0, arena.vfx.stats().active());
        unharmed(arena);
    }
}
