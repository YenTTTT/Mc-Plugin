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

    // ---- kick, whirl, spirits

    private static double kick(Arena arena) { return power(arena, "bow_kick", 3); }

    @Test void theKickThrowsSixBlocksAndTheArrowFollows() {
        Arena arena = knowing(3, "bow_kick");
        Fighter foe = arena.foe(0, 2), friend = arena.friend(1, 2);
        assertTrue(arena.cast("bow_kick")); arena.tick(40);
        assertEquals(8, foe.at.getZ(), 1.2, "thrown to " + foe.at.getZ());
        assertEquals(kick(arena), foe.taken(), LITTLE);
        assertTrue(friend.hits.isEmpty()); assertEquals(2, friend.at.getZ(), LITTLE);
        assertEquals(0, arena.hero.at.getZ(), LITTLE); assertEquals(0, arena.recorder.models()); fine(arena);
    }
    @Test void aGateOnTheWayShootsTheKickedOneOutAgain() {
        for (double side : new double[]{0, 6}) {
            Arena arena = knowing(3, "bow_kick", "bow_gate");
            Fighter foe = boss(arena, 0, 2); foe.boss = false;
            arena.hero.at.setX(side); gate(arena, 5); arena.hero.at.setX(0);
            foe.at.setX(0); foe.at.setZ(2);
            assertTrue(arena.cast("bow_kick")); arena.tick(50);
            boolean through = side == 0;
            assertEquals(through ? 14 : 8, foe.at.getZ(), 1.8, "to " + foe.at.getZ());
            double share = foe.taken() / kick(arena);
            // The arrow goes through the same gate and is split there.
            assertEquals(through ? 1.3 + (1 - BowSeries.FOOT) * 2 * BowSeries.SIDE : 1, share, LITTLE);
            assertTrue(share < 1.5);
            fine(arena);
        }
    }
    @Test void aWallStopsWhoIsKicked() {
        Arena arena = knowing(3, "bow_kick", "bow_gate");
        Fighter foe = arena.foe(0, 2);
        gate(arena, 7); foe.at.setX(0); foe.at.setZ(2);
        arena.wall(-5, 5, 5, 5.4, 5);
        assertTrue(arena.cast("bow_kick"));
        for (int i = 0; i < 50; i++) { arena.tick(1); assertTrue(foe.at.getZ() < 4.8, "behind the wall at " + foe.at.getZ()); }
        assertEquals(kick(arena), foe.taken(), LITTLE);
    }
    @Test void aBossStaysAndTheCasterSpringsBack() {
        Arena arena = knowing(3, "bow_kick");
        Fighter boss = boss(arena, 0, 2);
        assertTrue(arena.cast("bow_kick")); arena.tick(40);
        assertEquals(2, boss.at.getZ(), .3); assertEquals(-3, arena.hero.at.getZ(), .6);
        assertEquals(kick(arena), boss.taken(), LITTLE);
    }
    @Test void theSpringBackEndsAtALedge() {
        Arena arena = knowing(3, "bow_kick");
        arena.wall(-3, -2, 3, 6, 10); arena.hero.at.setY(74);
        Fighter boss = boss(arena, 0, 2); boss.at.setY(74);
        assertTrue(arena.cast("bow_kick")); arena.tick(40);
        assertEquals(74, arena.hero.at.getY(), .05, "still up there"); assertEquals(kick(arena), boss.taken(), LITTLE);
    }
    @Test void aKickIntoTheAirStillSendsItsArrow() {
        Arena arena = knowing(3, "bow_kick");
        Fighter far = arena.foe(0, 9);
        assertTrue(arena.cast("bow_kick")); arena.tick(40);
        assertEquals(kick(arena) * (1 - BowSeries.FOOT), far.taken(), LITTLE); assertEquals(9, far.at.getZ(), .2);
    }

    private static double burst(Arena arena, int caught) { return power(arena, "bow_vortex", 3) * BowSeries.CALM * (1 + .15 * caught); }

    @Test void theThirdArrowOpensTheWhirlAndAllThreeFlyOut() {
        Arena arena = knowing(3, "bow_vortex", "bow_fan");
        Fighter boss = boss(arena, 0, 9), beside = arena.foe(4, 8);
        arena.lookAt(boss);
        assertTrue(arena.cast("bow_vortex")); arena.tick(12);
        assertTrue(arena.cast("bow_fan")); arena.tick(9);
        assertTrue(gauge(arena, arena.player).contains("懸風 3/3"), gauge(arena, arena.player));
        assertTrue(boss.taken() < power(arena, "bow_fan", 3), "three of the five are missing");
        assertFalse(arena.open("bow_vortex"));
        double high = 0;
        for (int i = 0; i < 40; i++) { arena.tick(1); high = Math.max(high, beside.at.getY() - Arena.FLOOR); }
        assertEquals(burst(arena, 3) + power(arena, "bow_fan", 3), boss.taken() + beside.taken() - burst(arena, 3) * .6, LITTLE);
        assertTrue(high > 1, "tossed up " + high); assertTrue(Math.abs(beside.at.getX()) < 3, "dragged to " + beside.at.getX());
        assertEquals(9, boss.at.getZ(), .3, "a boss is not dragged");
        assertFalse(gauge(arena, arena.player).contains("懸風")); arena.tick(20); assertEquals(0, arena.recorder.models()); fine(arena);
    }
    @Test void theKeyOrTheTimeOpensItToo() {
        for (boolean key : new boolean[]{true, false}) {
            Arena arena = knowing(3, "bow_vortex");
            Fighter boss = boss(arena, 0, 9);
            arena.lookAt(boss);
            assertTrue(arena.cast("bow_vortex")); arena.tick(30);
            assertTrue(boss.hits.isEmpty());
            if (key) assertTrue(arena.again("bow_vortex"));
            arena.tick(key ? 20 : 150);
            assertEquals(burst(arena, 0), boss.taken(), LITTLE, "key " + key);
            assertFalse(arena.again("bow_vortex"));
        }
    }
    @Test void aRealArrowCirclesAndFliesOnWithItsOldPace() {
        Arena arena = knowing(3, "bow_vortex");
        Fighter boss = boss(arena, 0, 12);
        arena.lookAt(boss);
        assertTrue(arena.cast("bow_vortex")); arena.tick(12);
        Flying flying = new Flying(arena, arena.player, 0, .5, 2);
        flying.fly(arena, 130, 99);
        V center = new V(0, Arena.FLOOR + 1.6, 10.5);
        assertTrue(new V(flying.at.getX(), flying.at.getY(), flying.at.getZ()).sub(center).length() < 1.6, "it circles at " + flying.at);
        assertTrue(flying.speed.length() < .8);
        assertTrue(gauge(arena, arena.player).contains("懸風 1/3"));
        assertTrue(arena.again("bow_vortex")); flying.fly(arena, 11, 99);
        assertEquals(2, flying.speed.length(), .05); assertTrue(flying.speed.getZ() > 0, "toward the enemy: " + flying.speed);
        assertEquals(burst(arena, 1), boss.taken(), LITTLE, "its own damage is the server's affair");
        fine(arena);
    }
    @Test void aHeavyArrowOutOfTheWhirlLeavesItsGateWhereItHits() {
        Arena arena = knowing(3, "bow_vortex", "bow_pierce");
        Fighter boss = boss(arena, 0, 12);
        arena.lookAt(boss);
        assertTrue(arena.cast("bow_vortex")); arena.tick(12);
        assertTrue(arena.cast("bow_pierce")); arena.tick(16);
        assertTrue(boss.hits.isEmpty()); assertEquals(0, gates(arena));
        assertTrue(arena.again("bow_vortex")); arena.tick(30);
        assertEquals(burst(arena, 1) + power(arena, "bow_pierce", 3), boss.taken(), LITTLE); assertEquals(1, gates(arena));
    }

    @Test void theSpiritsShootWithTheirOwnerAndOtherwiseByThemselves() {
        for (int rhythm : new int[]{0, 4}) {
            Arena arena = knowing(3, "bow_spirits");
            Fighter near = boss(arena, 3, 6), aimed = boss(arena, 0, 12);
            arena.lookAt(aimed);
            assertTrue(arena.cast("bow_spirits"));
            for (int i = 0; i < 230; i++) {
                if (rhythm > 0 && i % rhythm == 0) { Flying shot = new Flying(arena, arena.player, 0, .5, .3); shot.dead = true; }
                arena.tick(1);
            }
            Fighter main = rhythm > 0 ? aimed : near;
            double share = main.taken() / power(arena, "bow_spirits", 3);
            assertEquals(0, (rhythm > 0 ? near : aimed).taken(), LITTLE);
            assertTrue(rhythm > 0 ? share > .85 && share < 1.1 : share > .25 && share < .5, rhythm + " share " + share);
            assertFalse(gauge(arena, arena.player).contains("弓靈")); assertEquals(0, arena.recorder.models()); fine(arena);
        }
    }
    @Test void nearAGateTheSpiritsShootThroughIt() {
        for (double z : new double[]{3.5, 9}) {
            Arena arena = knowing(3, "bow_spirits", "bow_gate");
            Fighter boss = boss(arena, 6, 14);
            gate(arena, z); arena.lookAt(boss); arena.look(arena.hero.at.getYaw(), 0);
            assertTrue(arena.cast("bow_spirits")); arena.tick(38);
            assertEquals(z < 4 ? 6 : 2, boss.hits.size(), "gate at " + z);
        }
    }
    /** Two gates in a line and an owner who never stops shooting: the best there is for the spirits. */
    @Test void theSpiritsStayWithinTheirPowerEvenAtTwoGates() {
        Arena arena = knowing(3, "bow_spirits", "bow_gate");
        Fighter boss = boss(arena, 0, 12);
        gate(arena, 3.5); gate(arena, 6.5); arena.lookAt(boss);
        assertTrue(arena.cast("bow_spirits"));
        for (int i = 0; i < 230; i++) { arena.hub.of(TalentBranch.BOW).shot(arena.player, new Flying(arena, arena.player, 9, .5, .3).arrow); arena.tick(1); }
        double share = boss.taken(DamagePool.TALENT) / power(arena, "bow_spirits", 3);
        assertTrue(share > 1.2 && share < 1.6, "share " + share);
    }
    /** Everything that multiplies arrows at once, on one enemy. */
    @Test void arrowsNeverMultiplyWithoutEnd() {
        Arena arena = Arena.of(TalentBranch.BOW);
        Fighter boss = boss(arena, 0, 10);
        gate(arena, 2.8); gate(arena, 5); gate(arena, 7.2);
        arena.lookAt(boss);
        assertTrue(arena.cast("bow_vortex")); assertTrue(arena.cast("bow_spirits")); assertTrue(arena.cast("bow_ascend"));
        int most = 0;
        for (int i = 0; i < 240; i++) {
            arena.lookAt(boss); arena.swing();
            if (i % 60 == 20) arena.cast("bow_fan");
            if (i == 100) arena.cast("bow_vortex");
            int before = boss.hits.size(); arena.tick(1); most = Math.max(most, boss.hits.size() - before);
        }
        arena.tick(80);
        double bows = boss.hits.stream().filter(h -> h.pool() == DamagePool.TALENT).mapToDouble(Arena.Hit::k).sum(), flight = boss.taken(DamagePool.ULTIMATE);
        // A fan is five arrows, a round two, a volley one: each of them becomes three at most.
        assertTrue(boss.hits.size() < 3 * (4 * 5 + 15 * 2 + 21) + 40, "hits " + boss.hits.size());
        assertTrue(flight < 1.36 * power(arena, "bow_ascend", 1), "flight " + flight);
        double allowed = 1.6 * (power(arena, "bow_spirits", 3) + 2 * power(arena, "bow_vortex", 3) + 4 * power(arena, "bow_fan", 3));
        assertTrue(bows < allowed, "talents " + bows + " of " + allowed);
        assertTrue(most <= 12, "in one tick " + most);
        fine(arena);
    }
    @Test void newThingsEndWithTheirOwnerAndBelongToOne() {
        Arena arena = knowing(3, "bow_vortex", "bow_spirits", "bow_fan");
        Fighter other = arena.friend(6, 0), boss = boss(arena, 0, 9);
        Player second = (Player) other.body;
        arena.talents.getPlayerTalents(second).setTalentLevel("bow_spirits", 3);
        arena.lookAt(boss);
        assertTrue(arena.cast("bow_vortex")); assertTrue(arena.cast("bow_spirits")); assertTrue(arena.hub.cast(second, arena.tree.talent("bow_spirits"), 3)); arena.tick(12);
        Flying flying = new Flying(arena, second, 0, .5, 1.5); flying.fly(arena, 3, 99);
        assertFalse(gauge(arena, arena.player).contains("懸風 1"), "a whirl takes the arrows of its owner only");
        arena.cast("bow_fan"); arena.tick(3);
        arena.hub.cancel(arena.player); boss.hits.clear(); arena.tick(6);
        assertNull(arena.hub.of(TalentBranch.BOW).gauge(arena.player)); assertTrue(gauge(arena, second).contains("弓靈"));
        arena.hub.cancel(second); boss.hits.clear(); arena.tick(60);
        assertTrue(boss.hits.isEmpty()); assertEquals(0, arena.recorder.models()); fine(arena);
    }

    // ---- variants

    @Test void aTurnedGateSendsThreeMissilesBackFromEitherSide() {
        for (boolean learned : new boolean[]{true, false}) for (int side : new int[]{1, -1}) {
            Arena arena = knowing(3, "bow_gate");
            if (learned) arena.talents.getPlayerTalents(arena.player).setTalentLevel("bow_gate_turn", 1);
            Fighter foe = boss(arena, 0, 4 + side * 7);
            foe.at.setX(0); assertTrue(arena.cast("bow_gate")); arena.tick(10); foe.hits.clear();
            int[] struck = {0};
            for (int i = 0; i < 4; i++) {
                arena.hero.at.setZ(4 - side * 5);
                arena.combat.launch(new Location(arena.world, 0, Arena.FLOOR + 1.4, 4 + side * 5.5), new Vector(0, 0, -side * 1.1)).onHit((missile, player) -> { struck[0]++; return true; });
                arena.tick(16);
            }
            assertEquals(learned ? 3 * .25 : 0, foe.taken(), LITTLE, "side " + side);
            assertEquals(learned ? 1 : 4, struck[0], "the gate is used up after three");
            fine(arena);
        }
    }
    @Test void theSpreadFindsFiveEnemiesOrFillsOne() {
        Arena arena = knowing(3, "bow_fan"); arena.talents.getPlayerTalents(arena.player).setTalentLevel("bow_fan_spread", 1);
        List<Fighter> five = new ArrayList<>();
        for (int i = -2; i <= 2; i++) { double a = Math.toRadians(i * 14); five.add(arena.foe(Math.sin(a) * 9, Math.cos(a) * 9)); }
        arena.crouch(true);
        assertTrue(arena.cast("bow_fan")); arena.tick(30);
        for (Fighter foe : five) assertEquals(power(arena, "bow_fan", 3) / 5, foe.taken(), LITTLE, "at " + foe.at.getX());
        Arena close = knowing(3, "bow_fan"); close.talents.getPlayerTalents(close.player).setTalentLevel("bow_fan_spread", 1);
        Fighter boss = boss(close, 0, 1.8);
        close.crouch(true); assertTrue(close.cast("bow_fan")); close.tick(30);
        assertEquals(power(close, "bow_fan", 3), boss.taken(), LITTLE);
        close.crouch(false); boss.hits.clear(); boss.at.setZ(12);
        assertTrue(close.cast("bow_fan")); close.tick(30);
        assertEquals(5, boss.hits.size(), "standing it is played as before");
    }
    @Test void theLongArrowStunsAndLeavesAGate() {
        Arena arena = knowing(3, "bow_rain"); arena.talents.getPlayerTalents(arena.player).setTalentLevel("bow_rain_pole", 1);
        Fighter middle = arena.foe(0, 9), edge = arena.foe(3, 9), boss = boss(arena, -.8, 9);
        arena.lookAt(middle);
        assertTrue(arena.cast("bow_rain"));
        arena.tick(BowVfx.Rain.FIRST + 5 * BowVfx.Rain.BEAT);
        assertEquals(1, gates(arena));
        assertTrue(arena.hub.controls().stunned(middle.body)); assertFalse(arena.hub.controls().stunned(edge.body)); assertFalse(arena.hub.controls().stunned(boss.body));
        arena.tick(20);
        double k = power(arena, "bow_rain", 3);
        assertFalse(arena.hub.controls().stunned(middle.body));
        assertEquals(k * 7 / 6, Math.max(middle.taken(), boss.taken()), LITTLE); assertEquals(k * 5 / 6 * .6, edge.taken(), LITTLE);
        arena.tick(BowSeries.GATE_TICKS); assertEquals(0, arena.recorder.models()); fine(arena);
    }
}
