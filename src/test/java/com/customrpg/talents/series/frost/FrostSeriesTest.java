package com.customrpg.talents.series.frost;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.balance.DamagePool;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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

    // ---- time stands still

    private static final int STOP = 76;
    private static Arena stopped(Arena arena) { arena.look(0, 0); assertTrue(arena.cast("frost_zero")); arena.tick(8); return arena; }

    @Test void timeStandsStillAndTheBillComesAtOnce() {
        Arena arena = beginner("frost_zero");
        Fighter near = arena.foe(0, 4).walking(0, .1), far = arena.foe(5, 9).walking(.1, 0), outside = arena.foe(0, 15), friend = arena.friend(2, 2);
        stopped(arena);
        double x = far.at.getX(), z = near.at.getZ();
        arena.tick(STOP - 9);
        assertEquals(z, near.at.getZ(), .01); assertEquals(x, far.at.getX(), .01);
        assertEquals(0, near.taken() + far.taken(), LITTLE, "nothing hurts them while they stand");
        arena.tick(2);
        assertEquals(2.4, near.taken(DamagePool.ULTIMATE), LITTLE); assertEquals(2.4, far.taken(DamagePool.ULTIMATE), LITTLE);
        assertEquals(near.hits.getLast().tick(), far.hits.getLast().tick(), "all at the same moment");
        assertEquals(0, outside.taken() + friend.taken(), LITTLE);
        arena.tick(10);
        assertTrue(far.at.getX() > x + .3, "time runs on");
        assertEquals(1, near.hits.size(), "the payment does not pay again");
        unharmed(arena);
    }

    @Test void whateverAnybodyDoesToThemIsPaidAgainUpToTheLimit() {
        Arena arena = beginner("frost_zero");
        Fighter foe = arena.foe(0, 4), beaten = arena.foe(3, 4);
        stopped(arena);
        for (int i = 0; i < 6; i++) { arena.strike(foe); arena.tick(10); }
        // Somebody else, and far more than the ice can hold.
        for (int i = 0; i < 40; i++) arena.strike(beaten);
        arena.tick(STOP);
        assertEquals(2.4 + .4 * 3, foe.taken(DamagePool.ULTIMATE), .01);
        assertEquals(5.6, beaten.taken(DamagePool.ULTIMATE), .01);
        unharmed(arena);
    }

    @Test void theSecondPressLetsTimeRunOn() {
        Arena arena = beginner("frost_zero");
        Fighter foe = arena.foe(0, 4).walking(0, .1);
        stopped(arena); assertFalse(arena.again("frost_zero"), "a nervous finger does not end it"); arena.tick(20);
        double z = foe.at.getZ();
        assertTrue(arena.again("frost_zero")); arena.tick(5);
        assertEquals(2.4, foe.taken(), LITTLE);
        assertFalse(arena.hub.controls().held(foe.body)); assertTrue(foe.at.getZ() > z + .2);
        assertEquals("null", gauge(arena));
        arena.tick(STOP);
        assertEquals(1, foe.hits.size());
        unharmed(arena);
    }

    @Test void theDebtOfTheDeadPassesToTheNearest() {
        Arena arena = beginner("frost_zero");
        Fighter weak = arena.foe(0, 4).health(200), heir = arena.foe(2, 4), other = arena.foe(-6, 4);
        stopped(arena);
        arena.kill(weak); arena.tick(STOP);
        assertEquals(0, weak.taken(), LITTLE);
        assertTrue(heir.taken() > 2.41, "took " + heir.taken()); assertTrue(heir.taken() <= 5.6 + LITTLE);
        assertEquals(2.4, other.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void whoeverWalksInStopsForTheTimeThatIsLeft() {
        Arena arena = beginner("frost_zero");
        Fighter late = arena.foe(0, 16).walking(0, -.2);
        stopped(arena); arena.tick(40);
        assertTrue(arena.hub.controls().stunned(late.body)); assertTrue(late.at.getZ() > 11);
        arena.tick(STOP - 48 + 2);
        assertFalse(arena.hub.controls().stunned(late.body)); assertEquals(2.4, late.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void raysBendThroughTheStoppedAndCountNoCrystal() {
        Arena arena = beginner("frost_zero", "frost_shard");
        Fighter hit = arena.foe(0, 5), aside = arena.foe(5, 6);
        stopped(arena);
        arena.look(0, 0); assertTrue(arena.cast("frost_shard")); arena.tick(8);
        double k = power(arena, "frost_shard", 1);
        assertEquals(k * .6, aside.taken(), LITTLE);
        assertEquals(k * (1 + .6 * .4), hit.taken(), LITTLE, "and the other one sends a last bit back");
        assertFalse(gauge(arena).contains("冰晶"), gauge(arena));
        unharmed(arena);
    }

    @Test void enemyArrowsFallAndThoseOfFriendsFlyOn() {
        Arena arena = beginner("frost_zero");
        Fighter archer = arena.foe(0, 6), friend = arena.friend(1, 0);
        stopped(arena);
        Fighter theirs = arrow(arena, archer), ours = arrow(arena, friend);
        arena.tick(2);
        assertTrue(theirs.removed); assertFalse(ours.removed);
        unharmed(arena);
    }
    /** Something in the air that the arena can hold. */
    interface Dart extends Mob, Projectile {}
    private static Fighter arrow(Arena arena, Fighter shooter) {
        Fighter arrow = arena.monster(Dart.class, EntityType.ARROW, 2, 2);
        arrow.memory.put("Shooter", shooter.body);
        return arrow;
    }

    @Test void aBossAlonePaysWhatOrdinaryPlayIsWorth() {
        Arena arena = arena();
        Fighter boss = arena.foe(0, 4).walking(0, .02); boss.boss = true;
        stopped(arena);
        assertFalse(arena.hub.controls().held(boss.body)); assertEquals(.3, arena.hub.controls().slowed(boss.body), LITTLE);
        for (int t = 0; t < STOP; t++) {
            arena.lookAt(boss);
            if (t % 12 == 0) arena.strike(boss);
            if (t % 50 == 2) assertTrue(arena.cast("frost_shard"));
            if (t == 6) assertTrue(arena.cast("frost_lance"));
            if (t == 26) assertTrue(arena.cast("frost_nova"));
            arena.tick(1);
        }
        arena.tick(5);
        double paid = boss.taken(DamagePool.ULTIMATE), power = power(arena, "frost_zero", 1);
        System.out.printf("boss alone: %.2f of %.2f%n", paid, power);
        assertTrue(paid >= .8 * power && paid <= power + .01, "paid " + paid);
        unharmed(arena);
    }

    @Test void twoStopsOverlapAndBreakingOneOffFreesOnlyItsOwn() {
        Arena arena = beginner("frost_zero");
        Player other = (Player) arena.friend(0, -10).body;
        arena.talents.getPlayerTalents(other).setTalentLevel("frost_zero", 1);
        Fighter both = arena.foe(0, 1), mine = arena.foe(0, 8);
        stopped(arena);
        assertTrue(arena.hub.cast(other, arena.tree.talent("frost_zero"), 1)); arena.tick(10);
        arena.hub.cancel(arena.player); arena.tick(1);
        assertFalse(arena.hub.controls().held(mine.body)); assertTrue(arena.hub.controls().stunned(both.body));
        arena.tick(STOP + 5);
        assertEquals(0, mine.taken(), LITTLE); assertEquals(2.4, both.taken(), LITTLE);
        assertFalse(arena.hub.controls().held(both.body));
        unharmed(arena);
    }

    // ---- the block of ice

    private static EntityDamageEvent struck(Arena arena, Fighter by) {
        EntityDamageEvent event = mock(EntityDamageEvent.class);
        when(event.getCause()).thenReturn(EntityDamageEvent.DamageCause.ENTITY_ATTACK);
        arena.hub.mitigate(event, arena.player, by == null ? null : by.body, 10);
        return event;
    }
    private static double pace(Arena arena) { return arena.player.getAttribute(Attribute.MOVEMENT_SPEED).getValue(); }

    @Test void nothingArrivesInsideTheIceAndItGivesEverythingBack() {
        Arena arena = beginner("frost_block");
        Fighter foe = arena.foe(0, 2), away = arena.foe(0, 7);
        double pace = pace(arena); arena.hero.health = 50;
        arena.hub.controls().slow(null, arena.player, .5, 100);
        assertTrue(arena.cast("frost_block")); arena.tick(3);
        assertEquals(55, arena.hero.health, LITTLE);
        assertEquals(0, pace(arena), LITTLE); assertEquals(0, arena.hub.controls().slowed(arena.player), LITTLE);
        verify(struck(arena, null)).setCancelled(true);
        arena.hero.velocity.setX(1); arena.tick(1); assertEquals(0, arena.hero.velocity.getX(), .01);
        assertEquals(0, foe.taken(), LITTLE);
        arena.tick(40);
        assertEquals(pace, pace(arena), LITTLE); assertEquals(0, arena.player.getFreezeTicks()); assertNull(arena.hub.keys(arena.player));
        verify(struck(arena, null), never()).setCancelled(true);
        arena.basics(foe, 3); arena.tick(1); assertTrue(gauge(arena).endsWith("冰封 1"), "two layers were there already: " + gauge(arena));
        arena.basics(away, 3); arena.tick(1); assertTrue(gauge(arena).endsWith("冰封 1"), "too far for the frost");
        unharmed(arena);
    }

    @Test void whoeverStrikesTheIceGetsALimitedAnswer() {
        Arena arena = beginner("frost_block");
        Fighter foe = arena.foe(0, 2).health(1e6), friend = arena.friend(1, 2);
        assertTrue(arena.cast("frost_block"));
        for (int i = 0; i < 34; i++) { struck(arena, foe); arena.tick(1); }
        arena.tick(20);
        assertEquals(power(arena, "frost_block", 1), foe.taken(), LITTLE);
        assertEquals(0, friend.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void theSameKeyOpensTheIceAndNoOtherDoes() {
        Arena arena = beginner("frost_block", "frost_shard");
        arena.talents.getPlayerTalents(arena.player).setSelectedSkill(1, "frost_block");
        assertTrue(arena.cast("frost_block")); arena.tick(2);
        assertFalse(arena.press(1), "not in the same moment"); arena.tick(8);
        arena.hub.controls().stun(null, arena.player, 60); arena.tick(1);
        assertFalse(arena.press(0)); assertNotNull(arena.hub.keys(arena.player));
        assertTrue(arena.press(1)); assertNull(arena.hub.keys(arena.player));
        assertFalse(arena.open("frost_block"));
        // The same with the key F, which no branch can take over.
        assertTrue(arena.cast("frost_block")); arena.tick(10);
        assertTrue(arena.again("frost_block")); assertNull(arena.hub.keys(arena.player));
        // Another skill gives the ice up as well.
        assertTrue(arena.cast("frost_block")); arena.tick(3);
        assertTrue(arena.cast("frost_shard")); assertNull(arena.hub.keys(arena.player));
        unharmed(arena);
    }

    @Test void nobodyStaysInTheIceAfterACancelAndTheStopSurvivesIt() {
        Arena arena = beginner("frost_block", "frost_zero");
        double pace = pace(arena); Fighter foe = arena.foe(0, 6);
        stopped(arena);
        assertTrue(arena.cast("frost_block")); arena.tick(STOP);
        assertEquals(2.4, foe.taken(), LITTLE, "the ice does not end the stop");
        assertTrue(arena.cast("frost_block")); arena.tick(5);
        arena.hub.cancel(arena.player);
        assertEquals(pace, pace(arena), LITTLE); assertNull(arena.hub.keys(arena.player)); assertEquals(0, arena.player.getFreezeTicks());
        verify(struck(arena, null), never()).setCancelled(true);
        arena.tick(60); assertEquals(0, arena.vfx.stats().active());
        unharmed(arena);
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
        for (String id : List.of("frost_prism", "frost_mirror", "frost_lance", "frost_zero", "frost_block")) { arena.lookAt(foe); assertTrue(arena.cast(id), id); arena.tick(3); }
        arena.hub.cancel(arena.player);
        double before = foe.taken();
        arena.hurt(foe, 1); arena.tick(200);
        assertEquals(before, foe.taken(), LITTLE);
        assertEquals("null", gauge(arena));
        assertEquals(0, arena.vfx.stats().active());
        unharmed(arena);
    }
}
