package com.customrpg.talents.series.sukuna;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.*;
import org.bukkit.entity.*;
import org.junit.jupiter.api.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Cuts that sleep, what wakes them, and what they are worth when they open. One basic hit hides .04, a full body opens 1.2 times as deep. */
class SukunaSeriesTest {
    private static final double TOUCH = .04, EPS = 1e-6;
    private final Arena arena = Arena.of(TalentBranch.SUKUNA);
    private final SukunaSeries series = (SukunaSeries) arena.hub.of(TalentBranch.SUKUNA);

    private int lines(Fighter foe) { return series.lines(arena.player, foe.body); }
    private void learn(String talent, int rank) { arena.talents.getPlayerTalents(arena.player).setTalentLevel(talent, rank); }
    private boolean cast(String id, Fighter target) { arena.lookAt(target); return arena.cast(id); }
    /** Basic hits one tick apart, each with one line because the rhythm of the passive is not learned. */
    private void cut(Fighter foe, int times) { learn("sukuna_edge", 0); for (int i = 0; i < times; i++) { arena.basic(foe); arena.tick(1); } }
    private static long lastTick(Fighter foe) { return foe.hits.getLast().tick(); }
    private static double takenAt(Fighter foe, long tick) { return foe.hits.stream().filter(hit -> hit.tick() == tick).mapToDouble(Hit::k).sum(); }

    @Test void aCutHurtsLongAfterItHasLanded() {
        Fighter foe = arena.foe(0, 6);
        assertTrue(cast("sukuna_dismantle", foe));
        arena.tick(12);
        double power = arena.tree.talent("sukuna_dismantle").power(3);
        assertEquals(3, lines(foe)); assertEquals(power * .15, foe.taken(), EPS, "only a scratch at first");
        assertEquals("§c切口 3/7", series.gauge(arena.player));
        foe.hits.clear();
        arena.tick(SukunaSeries.DORMANT);
        assertEquals(1, foe.hits.size(), "everything opens in one blow");
        assertEquals(power * .85 * .8, foe.taken(), EPS); assertEquals(0, lines(foe)); assertNull(series.gauge(arena.player));
        arena.tick(100);
        assertEquals(1, foe.hits.size(), "a line opens only once");
    }
    @Test void everyNewCutLetsTheOthersSleepOnAndAllOpenTogether() {
        Fighter first = arena.foe(0, 4), second = arena.foe(3, 4);
        cut(first, 1); arena.tick(SukunaSeries.DORMANT - 6);
        cut(second, 1); arena.tick(SukunaSeries.DORMANT - 6);
        assertEquals(1, lines(first)); assertTrue(first.hits.isEmpty() && second.hits.isEmpty());
        arena.tick(8);
        assertEquals(1, first.hits.size()); assertEquals(1, second.hits.size()); assertEquals(lastTick(first), lastTick(second));
    }
    @Test void aFullBodyDoesNotWaitAndTakesTheOthersAlong() {
        Fighter full = arena.foe(0, 4), other = arena.foe(3, 4);
        cut(full, 7);
        long filled = arena.now();
        while (full.hits.isEmpty() && arena.now() < filled + 60) { arena.basic(other); arena.tick(6); if (lines(other) > 5) other.hits.clear(); }
        assertTrue(lastTick(full) <= filled + SukunaSeries.DORMANT + 1, "new cuts on others cannot hold a full body");
        assertEquals(lastTick(full), lastTick(other)); assertEquals(0, lines(other) / 2, "the other one starts again");
    }
    @Test void moreLinesOpenDeeperAndSevenAreWorthTheWait() {
        Fighter six = arena.foe(0, 4), seven = arena.foe(3, 4);
        cut(six, 6); arena.tick(30); cut(seven, 7); cut(seven, 2);
        assertEquals(7, lines(seven), "a full body takes no eighth line");
        arena.tick(30);
        assertEquals(6 * TOUCH * .95, six.taken(), EPS);
        assertEquals(9 * TOUCH * 1.2, seven.taken(), EPS, "but the same lines go deeper");
        assertTrue(arena.hub.controls().slowed(seven.body) > 0 && arena.hub.controls().slowed(six.body) == 0, "only a full body staggers");
    }
    @Test void theRunnerAlsoCutsWhoStandsWhereHeStops() {
        Fighter passed = arena.foe(0, 3), last = arena.foe(0, 8.2);
        arena.look(0, 0);
        assertTrue(arena.cast("sukuna_rush")); arena.tick(4 + SukunaVfx.Reveal.PAUSE + 4);
        assertEquals(3, lines(passed)); assertEquals(3, lines(last));
    }
    @Test void theCleaverAsksHowMuchABodyNeeds() {
        Fighter healthy = arena.foe(0, 3), wounded = arena.foe(0, 3), boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 3);
        wounded.health = wounded.maxHealth * .45;
        int[] expected = {3, 5, 5}; int i = 0;
        for (Fighter target : List.of(healthy, wounded, boss)) {
            for (Fighter each : List.of(healthy, wounded, boss)) each.at.setZ(each == target ? 3 : 30);
            assertTrue(cast("sukuna_cleave", target)); arena.tick(8);
            assertEquals(expected[i++], lines(target));
            arena.tick(40);
        }
        assertTrue(wounded.taken() > healthy.taken() * 1.3);
    }
    @Test void theFireArrowHoldsEverythingShutAndOpensWhatItReaches() {
        Fighter near = arena.foe(0, 12), far = arena.foe(9, 12);
        cut(far, 2); cut(near, 7); arena.tick(12);
        assertTrue(cast("sukuna_flame", near));
        arena.tick(SukunaVfx.Nock.DRAW);
        assertEquals(7, lines(near), "their own time would have been up by now"); assertTrue(near.hits.isEmpty());
        arena.tick(10);
        assertEquals(0, lines(near)); assertEquals(1, near.hits.stream().mapToLong(Hit::tick).distinct().count());
        assertEquals(arena.tree.talent("sukuna_flame").power(3) + 7 * TOUCH * 1.2, near.taken(), EPS);
        assertEquals(2, lines(far), "out of reach, so still asleep"); assertTrue(far.hits.isEmpty());
        arena.tick(SukunaSeries.DORMANT);
        assertEquals(2 * TOUCH * .75, far.taken(), EPS);
    }
    @Test void aDeathByOpeningCutsPassesTheLinesOn() {
        Fighter weak = arena.foe(0, 4).health(5), near = arena.foe(2, 4), far = arena.foe(0, 14), friend = arena.friend(-1.5, 4);
        cut(weak, 3); arena.tick(SukunaSeries.DORMANT + 8);
        assertTrue(weak.dead());
        assertEquals(arena.tree.talent("sukuna_spread").value("lines", 3), lines(near)); assertEquals(0, lines(far));
        arena.tick(SukunaSeries.DORMANT);
        assertTrue(near.taken() > .2); assertTrue(far.hits.isEmpty() && friend.hits.isEmpty());
    }
    @Test void woundsThatOpenCloseOnesOwn() {
        Fighter foe = arena.foe(0, 4);
        arena.hero.health = 50;
        arena.hub.controls().slow(arena.player, arena.hero.body, .5, 400);
        cut(foe, 7);
        assertTrue(cast("sukuna_reverse", foe));
        assertEquals(0, arena.hub.controls().slowed(arena.hero.body));
        arena.tick(SukunaVfx.Reverse.CLOSED + 1);
        assertEquals(6 + .5 * 3, arena.hero.healed, EPS, "the part that depends on lost health");
        arena.tick(SukunaSeries.DORMANT);
        assertEquals(7.5 + 7 * .4, arena.hero.healed, EPS, "one thread for each line");
        cut(foe, 7); arena.tick(30);
        assertEquals(10.3, arena.hero.healed, EPS, "seven threads are all there are");
    }
    @Test void theShrineOpensEverythingWithItsLastCut() {
        Fighter first = arena.foe(0, 8), second = arena.foe(2, 10), outside = arena.foe(0, 25);
        assertTrue(cast("sukuna_shrine", first));
        int last = SukunaVfx.Shrine.RISE + 120 + SukunaVfx.Shrine.STILL + SukunaVfx.Shrine.PART;
        arena.tick(60); arena.basic(first); arena.tick(last - 60);
        double power = arena.tree.talent("sukuna_shrine").power(1);
        assertEquals(power / 2, first.taken(), EPS, "half of it while the blades fall"); assertEquals(7, lines(first)); assertTrue(lastTick(first) < arena.now() - 10, "then silence");
        arena.tick(2);
        assertEquals(power / 2 + TOUCH * 1.3, takenAt(first, lastTick(first)), EPS, "the other half with the last cut, and all that slept");
        assertEquals(lastTick(first), lastTick(second)); assertEquals(power * .6, second.taken(), EPS); assertTrue(outside.hits.isEmpty());
        arena.settle(200);
        assertEquals(0, arena.recorder.models()); assertTrue(arena.recorder.failures.isEmpty(), () -> arena.recorder.failures.toString());
    }
    @Test void everyPlayerHasCutsOfTheirOwn() {
        Fighter foe = arena.foe(0, 4), friend = arena.friend(1, 0);
        Player other = (Player) friend.body;
        arena.talents.getPlayerTalents(other).setTalentLevel("sukuna_dismantle", 1);
        cut(foe, 3);
        for (int i = 0; i < 2; i++) arena.hub.basicHit(other, foe.body, 20);
        arena.tick(2);
        assertEquals(3, lines(foe)); assertEquals(2, series.lines(other, foe.body));
        arena.hub.cancel(arena.player);
        assertEquals(0, lines(foe)); assertNull(series.gauge(arena.player));
        arena.tick(60);
        assertEquals(2 * TOUCH * .75, foe.taken(), EPS, "only the cuts of the one who stayed");
    }
    @Test void littleHealthMakesAnEasyKnife() {
        Fighter foe = arena.foe(0, 6);
        arena.hero.health = 30;
        assertTrue(cast("sukuna_dismantle", foe)); arena.tick(12);
        assertEquals(3 + arena.tree.talent("sukuna_ease").value("extra", 3), lines(foe));
    }
    @Test void withoutATalentInThisBranchNothingIsCut() {
        Arena stranger = Arena.of(TalentBranch.SUKUNA, 0);
        Fighter foe = stranger.foe(0, 3);
        stranger.basics(foe, 4); stranger.tick(40);
        assertTrue(foe.hits.isEmpty()); assertEquals(0, stranger.recorder.models());
    }
}
