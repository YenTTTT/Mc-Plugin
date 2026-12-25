package com.customrpg.talents.series.bow;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BowSeriesTest {
    private static final double LITTLE = 1e-6;
    private static Arena knowing(int rank, String... known) {
        Arena arena = Arena.of(TalentBranch.BOW, 0);
        for (String id : known) arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, rank);
        return arena;
    }
    private static double power(Arena arena, String id, int rank) { return arena.tree.talent(id).power(rank); }
    private static String gauge(Arena arena, Player player) { return String.valueOf(arena.hub.of(TalentBranch.BOW).gauge(player)); }
    private static int gates(Arena arena) { String text = gauge(arena, arena.player); return text.contains("風門") ? Integer.parseInt(text.replaceAll(".*風門 (\\d+).*", "$1")) : 0; }
    /** Stands a gate four blocks in front of a place and goes back to the start. */
    private static void gate(Arena arena, double z) {
        Location home = arena.hero.at.clone();
        arena.hero.at.setZ(z - 4); assertTrue(arena.cast("bow_gate")); arena.tick(12);
        arena.hero.at = home; arena.fighters.forEach(f -> f.hits.clear());
    }
    private static Fighter boss(Arena arena, double x, double z) { Fighter foe = arena.foe(x, z); foe.boss = true; return foe; }
    private static void fine(Arena arena) { assertTrue(arena.recorder.failures.isEmpty(), () -> String.valueOf(arena.recorder.failures)); }

    /** A real arrow as the server moves it: it ends on the first target in its way, or lies down when told to. */
    private static final class Flying {
        final Arrow arrow = mock(Arrow.class); Location at; Vector speed; boolean dead, stuck;
        Flying(Arena arena, Player shooter, double x, double z, double pace) {
            at = new Location(arena.world, x, Arena.FLOOR + 1.62, z); speed = new Vector(0, 0, pace);
            when(arrow.getLocation()).thenAnswer(i -> at.clone()); when(arrow.getVelocity()).thenAnswer(i -> speed.clone()); when(arrow.getWorld()).thenReturn(arena.world);
            when(arrow.isValid()).thenAnswer(i -> !dead); when(arrow.isDead()).thenAnswer(i -> dead); when(arrow.isInBlock()).thenAnswer(i -> stuck); when(arrow.getUniqueId()).thenReturn(UUID.randomUUID());
            doAnswer(i -> { speed = ((Vector) i.getArgument(0)).clone(); return null; }).when(arrow).setVelocity(any());
            arena.hub.of(TalentBranch.BOW).shot(shooter, arrow);
        }
        void fly(Arena arena, int ticks, double end) {
            for (int i = 0; i < ticks; i++) { if (!dead) { at.add(speed); if (at.getZ() >= end) { at.setZ(end); dead = true; } } arena.tick(1); }
        }
    }

    @Test void onlyTheLineCountsHoweverFastTheArrowIs() {
        var ring = new BowVfx.Ring(new V(0, 1.6, 4), V.FORWARD, 1.5);
        V at = ring.cross(new V(.5, 1.6, -20), new V(.5, 1.6, 60));
        assertNotNull(at); assertEquals(4, at.z(), 1e-9); assertEquals(.5, at.x(), 1e-9);
        assertNotNull(ring.cross(new V(0, 1.6, 5), new V(0, 1.6, 3)), "from behind as well");
        assertNull(ring.cross(new V(1.6, 1.6, 0), new V(1.6, 1.6, 9)), "beside the opening");
        assertNull(ring.cross(new V(0, 1.6, 0), new V(0, 1.6, 3.9)), "not there yet");
        assertNull(ring.cross(new V(-5, 1.6, 4), new V(5, 1.6, 4)), "along the ring is not through it");
        assertNull(ring.cross(new V(-4, 1.6, 3), new V(4, 1.6, 5)) == null ? "missed" : null, "slanted through the middle");
    }

    @Test void aGateSplitsEveryArrowAndALoneBossTakesAllOfThem() {
        for (boolean gated : new boolean[]{false, true}) {
            Arena arena = knowing(1, "bow_gate", "bow_fan");
            Fighter boss = boss(arena, 0, 10);
            if (gated) gate(arena, 4);
            assertTrue(arena.cast("bow_fan")); arena.tick(40);
            assertEquals(gated ? 15 : 5, boss.hits.size());
            assertEquals(power(arena, "bow_fan", 1) * (gated ? 1 + 2 * BowSeries.SIDE : 1), boss.taken(), LITTLE);
            fine(arena);
        }
    }

    @Test void theSideArrowsFindTheOthersAndLeaveFriendsAlone() {
        Arena arena = knowing(1, "bow_gate", "bow_step");
        Fighter main = arena.foe(0, 8), left = arena.foe(3, 9), right = arena.foe(-3, 9), friend = arena.friend(1.5, 7);
        assertTrue(arena.cast("bow_step")); arena.tick(40);
        double k = power(arena, "bow_step", 1);
        assertEquals(1, gates(arena));
        assertEquals(k, main.taken(), LITTLE);
        assertEquals(k * BowSeries.SIDE, left.taken(), LITTLE); assertEquals(k * BowSeries.SIDE, right.taken(), LITTLE);
        assertTrue(friend.hits.isEmpty());
        assertTrue(arena.hero.at.getZ() < -4, "leapt back");
    }

    @Test void theSecondGateMakesItPierce() {
        Arena arena = knowing(1, "bow_gate", "bow_fan");
        Fighter first = boss(arena, 0, 12), behind = boss(arena, 0, 15);
        gate(arena, 3); gate(arena, 6);
        assertEquals(2, gates(arena));
        assertTrue(arena.cast("bow_fan")); arena.tick(40);
        double k = power(arena, "bow_fan", 1);
        assertTrue(first.taken() > k * 1.3 && first.taken() <= k * 1.5 + LITTLE, "first " + first.taken() / k);
        assertTrue(behind.taken() > k * .2, "pierced " + behind.taken() / k);
        fine(arena);
    }

    @Test void aRealArrowIsSplitButItsOwnDamageIsNotRepeated() {
        for (double pace : new double[]{1.2, 3.1, 7.5}) for (boolean gated : new boolean[]{false, true}) {
            Arena arena = knowing(1, "bow_gate");
            Fighter boss = boss(arena, 0, 6);
            if (gated) gate(arena, 4);
            // The fastest one passes the gate and strikes within a single tick.
            new Flying(arena, arena.player, 0, .5, pace).fly(arena, 40, 5.7);
            assertEquals(gated ? 2 * BowSeries.REAL_SIDE : 0, boss.taken(), LITTLE, pace + " " + gated);
            assertEquals(boss.taken(), boss.taken(DamagePool.PROC), LITTLE);
            fine(arena);
        }
    }

    @Test void aRealArrowThroughAGateSlowsWhomItHits() {
        for (double pace : new double[]{1.2, 3.1, 7.5}) for (boolean gated : new boolean[]{false, true}) {
            Arena arena = knowing(1, "bow_gate", "bow_wake");
            // The side arrows go to the other two, so only the real one can slow the first.
            Fighter main = arena.foe(0, 7); arena.foe(3, 9); arena.foe(-3, 9);
            if (gated) gate(arena, 4);
            Flying flying = new Flying(arena, arena.player, 0, .5, pace);
            while (!flying.dead) {
                flying.at.add(flying.speed);
                if (flying.at.getZ() >= 6.7) { flying.at.setZ(6.7); flying.dead = true; arena.basic(main); }
                arena.tick(1);
            }
            assertEquals(gated ? .15 : 0, arena.hub.controls().slowed(main.body), LITTLE, pace + " " + gated);
            fine(arena);
        }
    }

    @Test void aRealArrowIsForgottenWhenItLies() {
        Arena arena = knowing(1, "bow_gate");
        Fighter boss = boss(arena, 0, 12);
        Flying flying = new Flying(arena, arena.player, 0, .5, 1);
        flying.fly(arena, 2, 99); flying.stuck = true; flying.fly(arena, 1, 99);
        gate(arena, 6);
        flying.stuck = false; flying.fly(arena, 12, 99);
        assertTrue(boss.hits.isEmpty(), "it was no longer watched");
        for (int i = 0; i < 30; i++) new Flying(arena, arena.player, 0, .5, 1.5);
        arena.tick(5); arena.hub.cancel(arena.player); arena.tick(20);
        assertTrue(boss.hits.isEmpty()); assertEquals(0, arena.recorder.models());
    }

    @Test void gatesAreLimitedApartAndTemporary() {
        Arena arena = knowing(1, "bow_gate");
        gate(arena, 4); gate(arena, 5);
        assertEquals(1, gates(arena), "two gates need room between them");
        for (int i = 2; i <= 6; i++) { gate(arena, 4 + i * 3); assertEquals(Math.min(3, i), gates(arena)); }
        arena.tick(BowSeries.GATE_TICKS + 12);
        assertEquals(0, gates(arena)); assertEquals(0, arena.recorder.models());
        Arena more = knowing(1, "bow_gate", "bow_gates");
        for (int i = 0; i < 6; i++) gate(more, 4 + i * 3);
        assertEquals(4, gates(more));
    }

    @Test void everybodyHasGatesOfTheirOwn() {
        Arena arena = knowing(1, "bow_gate");
        Fighter other = arena.friend(9, 0), boss = boss(arena, 0, 8);
        arena.talents.getPlayerTalents((Player) other.body).setTalentLevel("bow_gate", 1);
        gate(arena, 4);
        new Flying(arena, (Player) other.body, 0, .5, 2).fly(arena, 25, 7.7);
        assertTrue(boss.hits.isEmpty(), "a gate listens to its owner only");
        arena.hub.cancel((Player) other.body); arena.tick(1);
        assertEquals(1, gates(arena), "and stays when somebody else leaves");
        new Flying(arena, arena.player, 0, .5, 2).fly(arena, 25, 7.7);
        assertEquals(2 * BowSeries.REAL_SIDE, boss.taken(), LITTLE);
    }

    @Test void theHeavyArrowPreparesTheNextShot() {
        Arena arena = knowing(1, "bow_pierce", "bow_fan");
        Fighter first = boss(arena, 0, 10), second = boss(arena, 0, 13);
        assertTrue(arena.cast("bow_pierce")); arena.tick(30);
        assertEquals(power(arena, "bow_pierce", 1), first.taken(), LITTLE);
        assertEquals(power(arena, "bow_pierce", 1) * .6, second.taken(), LITTLE);
        assertEquals(1, gates(arena));
        first.hits.clear();
        assertTrue(arena.cast("bow_fan")); arena.tick(40);
        assertEquals(15, first.hits.size() + (int) second.hits.stream().filter(h -> h.skill().equals("bow_fan")).count(), "all five arrows went through the gate it left");
    }

    @Test void theHawkBitesOnceForEveryHitAndBendsRealArrows() {
        Arena arena = knowing(1, "bow_mark");
        Fighter boss = boss(arena, 3, 12);
        arena.lookAt(boss);
        assertTrue(arena.cast("bow_mark")); arena.tick(20);
        double k = power(arena, "bow_mark", 1);
        assertEquals(k * .25, boss.taken(), LITTLE);
        Flying flying = new Flying(arena, arena.player, 0, .5, 1.5); flying.fly(arena, 4, 99);
        assertTrue(flying.speed.getX() > .1, "the arrow leans toward the mark: " + flying.speed);
        for (int i = 0; i < 9; i++) { arena.basic(boss); arena.tick(15); }
        assertEquals(k, boss.taken(), LITTLE, "five more bites and no sixth");
        arena.tick(60);
        assertFalse(gauge(arena, arena.player).contains("風鷹"));
    }

    @Test void theHawkBitesForTheStormToo() {
        Arena arena = knowing(1, "bow_mark", "bow_storm");
        Fighter boss = boss(arena, 0, 10);
        arena.lookAt(boss);
        assertTrue(arena.cast("bow_mark")); arena.tick(20); boss.hits.clear();
        assertTrue(arena.cast("bow_storm")); arena.tick(130);
        assertEquals(power(arena, "bow_mark", 1) * .75, boss.taken(DamagePool.TALENT), LITTLE);
    }

    @Test void theWhirlwindCarriesPeopleAlongAndGrowsInAGate() {
        double[] far = new double[2];
        for (boolean gated : new boolean[]{false, true}) {
            Arena arena = knowing(3, "bow_cyclone", "bow_gate");
            Fighter near = arena.foe(1, 4), beside = arena.foe(-2.9, 9);
            if (gated) { gate(arena, 2.5); near.at.setZ(4); near.at.setX(1); }
            assertTrue(arena.cast("bow_cyclone")); arena.tick(60);
            assertEquals(power(arena, "bow_cyclone", 3), near.taken(), LITTLE);
            assertTrue(near.at.getZ() > 7, "carried to " + near.at.getZ());
            far[gated ? 1 : 0] = beside.taken();
        }
        assertEquals(0, far[0]); assertTrue(far[1] > 0, "only the wider one reaches that far");
    }

    @Test void theRainBorrowsAGateAndGivesItBack() {
        double[] taken = new double[2];
        for (boolean gated : new boolean[]{false, true}) {
            Arena arena = knowing(1, "bow_rain", "bow_gate", "bow_fan");
            Fighter boss = boss(arena, 0, 9);
            if (gated) gate(arena, 4);
            assertTrue(arena.cast("bow_rain")); arena.tick(75);
            taken[gated ? 1 : 0] = boss.taken(); boss.hits.clear();
            assertTrue(arena.cast("bow_fan")); arena.tick(40);
            assertEquals(gated ? 15 : 5, boss.hits.size(), "the gate stands where it stood");
        }
        assertEquals(1.25, taken[1] / taken[0], LITTLE);
    }

    @Test void theStormCallsTheGatesAndEndsWithItsCaster() {
        double[] taken = new double[2];
        for (boolean gated : new boolean[]{false, true}) {
            Arena arena = knowing(1, "bow_storm", "bow_gate");
            Fighter boss = boss(arena, 0, 10), friend = arena.friend(1, 10);
            if (gated) gate(arena, 4);
            assertTrue(arena.cast("bow_storm"));
            assertEquals(0, gates(arena));
            arena.tick(60);
            // An arrow of the caster that flies into the ring is split as well.
            double before = boss.taken();
            if (!gated) { new Flying(arena, arena.player, 2.7, .5, 2).fly(arena, 16, 14); assertTrue(boss.taken(DamagePool.PROC) > 0, "ring gates change arrows"); assertTrue(boss.taken() > before); }
            arena.tick(100);
            taken[gated ? 1 : 0] = boss.taken(DamagePool.ULTIMATE);
            assertTrue(friend.hits.isEmpty());
            fine(arena);
        }
        Arena arena = knowing(1, "bow_storm");
        assertEquals(power(arena, "bow_storm", 1), taken[0], LITTLE);
        assertEquals(1.05, taken[1] / taken[0], LITTLE);
        Fighter boss = boss(arena, 0, 10);
        assertTrue(arena.cast("bow_storm")); arena.tick(70); arena.hub.cancel(arena.player); boss.hits.clear(); arena.tick(80);
        assertTrue(boss.hits.isEmpty()); assertEquals(0, arena.recorder.models());
    }

    @Test void aHeldBreathSplitsOneShotWithoutAGate() {
        Arena arena = knowing(1, "bow_fan", "bow_calm");
        Fighter boss = boss(arena, 0, 9);
        arena.swing(); arena.tick(60);
        assertTrue(gauge(arena, arena.player).contains("屏息"));
        for (int hits : new int[]{15, 5}) { boss.hits.clear(); assertTrue(arena.cast("bow_fan")); arena.tick(30); assertEquals(hits, boss.hits.size()); }
        arena.tick(60); assertTrue(gauge(arena, arena.player).contains("屏息"), "and again after standing still");
        fine(arena);
    }
}
