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

    @Test void theHawkBitesForWindArrowsToo() {
        Arena arena = knowing(1, "bow_mark", "bow_ascend");
        Fighter boss = boss(arena, 0, 12);
        arena.lookAt(boss);
        assertTrue(arena.cast("bow_mark")); arena.tick(20); boss.hits.clear();
        ascend(arena); shootAt(arena, boss, 100);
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

    // ---- the flight

    private static final int UP = BowVfx.Vanes.UP;
    /** Begins the flight and waits until the wind carries. */
    private static void ascend(Arena arena) { assertTrue(arena.cast("bow_ascend")); arena.tick(UP + 1); assertTrue(arena.flying()); }
    private static void shootAt(Arena arena, Fighter target, int ticks) { for (int i = 0; i < ticks; i++) { arena.lookAt(target); arena.swing(); arena.tick(1); } }
    private static double high(Arena arena) { return arena.hero.at.getY() - Arena.FLOOR; }
    /** One wind arrow with both its side arrows on the same target. */
    private static double volley(Arena arena) { var talent = arena.tree.talent("bow_ascend"); return talent.power(1) * BowSeries.GALES * BowSeries.GAP / (talent.value("seconds", 1) * 20); }
    private static double gust(Arena arena) { return power(arena, "bow_ascend", 1) * BowSeries.GUSTED; }
    private static void grounded(Arena arena) {
        assertFalse(arena.flying()); assertFalse(arena.player.isFlying()); assertFalse(gauge(arena, arena.player).contains("御風")); assertFalse(arena.open("bow_ascend"));
        assertEquals(0, arena.recorder.models()); fine(arena);
    }

    @Test void theWindLiftsCarriesAndLetsGo() {
        Arena arena = knowing(1, "bow_ascend");
        ascend(arena);
        assertTrue(arena.player.isFlying()); assertTrue(high(arena) > 2, "lifted " + high(arena));
        assertTrue(gauge(arena, arena.player).contains("御風")); assertEquals(0, gates(arena), "the two gates do not count as standing ones");
        arena.tick(150); assertTrue(arena.flying());
        arena.tick(60); grounded(arena);
        assertTrue(arena.hero.hits.isEmpty());
    }

    @Test void everySwingAndEveryRealShotSendsOneArrowThroughBothGates() {
        for (boolean real : new boolean[]{false, true}) {
            Arena arena = knowing(1, "bow_ascend");
            Fighter boss = boss(arena, 0, 12);
            ascend(arena); arena.lookAt(boss);
            if (real) { Flying flying = new Flying(arena, arena.player, 0, .5, .3); flying.dead = true; } else { arena.swing(); arena.swing(); arena.tick(BowSeries.GAP - 1); arena.swing(); }
            arena.tick(30);
            assertEquals(volley(arena), boss.taken(DamagePool.ULTIMATE), LITTLE, "real " + real);
            assertEquals(3, boss.hits.stream().filter(hit -> hit.pool() == DamagePool.ULTIMATE).count());
        }
    }

    /** Whoever turns and flies about still shoots through the gates, in whatever part of a tick they move. */
    @Test void theGatesKeepUpWithTheirOwner() {
        Arena arena = knowing(1, "bow_ascend");
        Fighter boss = boss(arena, 0, 12);
        ascend(arena);
        int volleys = 0;
        for (int i = 0; i < 128; i++) {
            arena.look(30 * Math.sin(i * .9), 20); arena.hero.velocity = new Vector(Math.sin(i * .35) * .5, 0, Math.cos(i * .5) * .5);
            if (i % 8 == 0) { arena.lookAt(boss); arena.swing(); volleys++; }
            arena.tick(1);
        }
        arena.tick(20);
        assertEquals(volleys * 3, boss.hits.size());
        assertTrue(boss.taken() > .97 * volleys * volley(arena), "a side arrow may miss the second gate, no more: " + boss.taken());
    }

    @Test void aWholeFlightIsWorthItsPowerAndNeverMuchMore() {
        for (int rhythm : new int[]{1, 10}) {
            Arena arena = knowing(1, "bow_ascend");
            Fighter boss = boss(arena, 0, 8);
            assertTrue(arena.cast("bow_ascend"));
            for (int i = 0; i < 165; i++) { arena.lookAt(boss); if (i % rhythm == 0) arena.swing(); arena.tick(1); }
            arena.crouch(true); arena.tick(60);
            double share = boss.taken() / power(arena, "bow_ascend", 1);
            assertTrue(share > .85 && share < 1.36, "rhythm " + rhythm + ": " + share);
            assertEquals(boss.taken(), boss.taken(DamagePool.ULTIMATE), LITTLE);
            grounded(arena);
        }
    }

    @Test void severalEnemiesShareTheArrowsAndFriendsTakeNone() {
        Arena arena = knowing(1, "bow_ascend");
        Fighter main = boss(arena, 0, 12), left = boss(arena, 3, 13), right = boss(arena, -3, 13), friend = arena.friend(1, 11);
        ascend(arena); shootAt(arena, main, 150);
        arena.hero.at.setX(0); arena.hero.at.setZ(9); arena.crouch(true); arena.tick(60);
        double power = power(arena, "bow_ascend", 1);
        for (Fighter foe : List.of(main, left, right)) assertTrue(foe.taken() > .15 * power && foe.taken() < 1.4 * power, "took " + foe.taken() / power);
        assertTrue(main.taken() > 2 * left.taken());
        assertTrue(friend.hits.isEmpty());
    }

    @Test void crouchingOrTheKeyDivesToWhereOneLooks() {
        for (boolean key : new boolean[]{false, true}) {
            Arena arena = knowing(1, "bow_ascend");
            Fighter near = arena.foe(0, 7), far = arena.foe(0, 22);
            assertTrue(arena.cast("bow_ascend"));
            arena.crouch(true); assertTrue(arena.again("bow_ascend")); arena.crouch(false);
            arena.tick(40);
            assertTrue(arena.player.isFlying(), "too early for a dive");
            arena.lookAt(near);
            if (key) assertTrue(arena.again("bow_ascend")); else arena.crouch(true);
            arena.tick(2);
            assertTrue(arena.again("bow_ascend"), "the key belongs to the flight until it is over");
            assertTrue(near.hits.isEmpty());
            arena.tick(12);
            assertTrue(arena.hero.at.getZ() > 3, "dived forward to " + arena.hero.at.getZ()); assertEquals(0, high(arena), .05);
            assertEquals(gust(arena), near.taken(), LITTLE); assertTrue(near.at.getY() > Arena.FLOOR, "thrown up"); assertTrue(far.hits.isEmpty());
            assertFalse(arena.flying()); arena.tick(60); grounded(arena);
        }
    }

    @Test void withoutADiveThereIsNoGust() {
        Arena arena = knowing(1, "bow_ascend");
        Fighter under = arena.foe(0, .5);
        ascend(arena); arena.tick(200);
        assertTrue(under.hits.isEmpty()); grounded(arena);
    }

    @Test void atTheEndEveryArrowTurnsToTheLastEnemyHit() {
        Arena arena = knowing(1, "bow_ascend");
        Fighter boss = boss(arena, 0, 10);
        ascend(arena); shootAt(arena, boss, 1); arena.tick(20);
        assertEquals(volley(arena), boss.taken(), LITTLE);
        arena.tick((int) (arena.tree.talent("bow_ascend").value("seconds", 1) * 20) - 26);
        boss.hits.clear();
        // The last one goes the other way and is still in the air when the time is over.
        arena.look(180, -10); arena.swing(); arena.tick(3);
        assertTrue(arena.flying()); assertTrue(boss.hits.isEmpty());
        arena.tick(40);
        assertFalse(arena.flying());
        assertTrue(boss.taken() > volley(arena) * .5 && boss.taken() <= volley(arena) + LITTLE, "came back with " + boss.taken());
    }

    @Test void nobodyFliesHigherThanTheWindReaches() {
        Arena arena = knowing(1, "bow_ascend");
        double most = arena.tree.talent("bow_ascend").value("height", 1);
        ascend(arena);
        arena.hero.at.setY(Arena.FLOOR + 14);
        double before = high(arena);
        for (int i = 0; i < 60; i++) { arena.hero.velocity.setX(.4); arena.tick(1); assertTrue(before - high(arena) < .6, "gently"); before = high(arena); }
        assertTrue(high(arena) < most + .5 && high(arena) > most - 2, "sank to " + high(arena));
        assertTrue(arena.hero.at.getX() > 15, "and kept its speed: " + arena.hero.at.getX());
    }

    @Test void underALowRoofNobodyIsThrownAgainstIt() {
        Arena arena = knowing(1, "bow_ascend");
        Fighter boss = boss(arena, 0, 9);
        arena.walls.add(new org.bukkit.util.BoundingBox(-20, Arena.FLOOR + 2.5, -20, 20, Arena.FLOOR + 4, 20));
        assertTrue(arena.cast("bow_ascend"));
        for (int i = 0; i < 60; i++) { arena.tick(1); assertEquals(0, high(arena), .01); }
        arena.lookAt(boss); arena.swing(); arena.tick(20);
        assertEquals(volley(arena), boss.taken(), LITTLE, "one can still shoot");
        arena.crouch(true); arena.tick(60); grounded(arena);
    }

    @Test void whoTouchesTheGroundIsLiftedAgainUnlessTheyCrouch() {
        Arena arena = knowing(1, "bow_ascend");
        ascend(arena); arena.tick(10);
        for (boolean crouching : new boolean[]{true, false}) {
            // The client has stopped flying by itself.
            arena.hero.memory.put("sneaking", crouching); arena.player.setFlying(false); arena.hero.at.setY(Arena.FLOOR); arena.hero.velocity = new Vector();
            arena.tick(20);
            assertEquals(!crouching, high(arena) > 1, "at " + high(arena)); assertEquals(!crouching, arena.player.isFlying());
        }
    }

    @Test void theFlightEndsWithItsCasterAndBelongsToOnePlayer() {
        Arena arena = knowing(1, "bow_ascend");
        Fighter other = arena.friend(6, 0), boss = boss(arena, 0, 12);
        Player second = (Player) other.body;
        arena.talents.getPlayerTalents(second).setTalentLevel("bow_ascend", 1);
        ascend(arena);
        assertTrue(arena.hub.cast(second, arena.tree.talent("bow_ascend"), 1)); arena.tick(UP + 1);
        arena.lookAt(boss); arena.swing(); arena.tick(2);
        arena.hub.cancel(arena.player); arena.tick(30);
        assertTrue(boss.hits.isEmpty()); assertFalse(arena.flying()); assertFalse(arena.open("bow_ascend"));
        assertTrue(second.isFlying(), "the other one flies on"); assertTrue(gauge(arena, second).contains("御風"));
        arena.crouch(true); arena.tick(5); assertTrue(second.isFlying());
        arena.hub.cancel(second); arena.tick(30);
        assertFalse(second.isFlying()); assertEquals(0, arena.recorder.models()); fine(arena);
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
