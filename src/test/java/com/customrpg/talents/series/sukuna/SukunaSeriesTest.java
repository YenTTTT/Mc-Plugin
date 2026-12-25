package com.customrpg.talents.series.sukuna;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.*;
import org.junit.jupiter.api.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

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

    // ---- the domain

    private static final int OPENS = 120 + ShrineVfx.PART;
    private double shrine() { return arena.tree.talent("sukuna_shrine").power(1); }
    private double crowd(int n) { return 1 + arena.tree.talent("sukuna_shrine").value("crowd", 1) * (n - 1); }
    private double middle(Fighter foe) { return Math.hypot(foe.at.getX(), foe.at.getZ() - 5); }
    /** A domain whose middle is at 0,5. */
    private void close(Fighter aimed) {
        aimed.at.setX(0); aimed.at.setZ(5);
        assertTrue(cast("sukuna_shrine", aimed), () -> String.valueOf(arena.messages));
    }
    private void clean() {
        arena.settle(200);
        assertEquals(0, arena.recorder.models()); assertTrue(arena.recorder.failures.isEmpty(), () -> arena.recorder.failures.toString());
    }

    @Test void oneAloneTakesEveryCutAndAllOpenWithTheLastOne() {
        Fighter foe = arena.foe(0, 5), outside = arena.foe(0, 20);
        close(foe); arena.tick(110);
        assertEquals(shrine() * .2, foe.taken(), EPS, "only scratches while it is closed"); assertEquals(7, lines(foe));
        assertTrue(series.gauge(arena.player).contains("21/21"), series.gauge(arena.player));
        arena.tick(OPENS - 111);
        long before = foe.hits.getLast().tick();
        arena.tick(2);
        assertTrue(before < lastTick(foe) - 10, "silence before the last cut");
        assertEquals(shrine() * .8, takenAt(foe, lastTick(foe)), EPS, "one blow"); assertEquals(shrine(), foe.taken(DamagePool.ULTIMATE), EPS);
        assertEquals(0, lines(foe)); assertTrue(outside.hits.isEmpty()); assertNull(series.gauge(arena.player));
        clean();
    }
    @Test void aCrowdSharesTheSameCuts() {
        List<Fighter> foes = List.of(arena.foe(0, 5), arena.foe(3, 5), arena.foe(-3, 7), arena.foe(1, 9));
        Fighter friend = arena.friend(1, 4);
        close(foes.getFirst()); arena.tick(OPENS + 2);
        for (Fighter foe : foes) { assertEquals(shrine() * crowd(4) / 4, foe.taken(), EPS); assertEquals(lastTick(foes.getFirst()), lastTick(foe)); }
        assertTrue(friend.hits.isEmpty()); clean();
    }
    @Test void nobodyHostileGetsOutOrIn() {
        Fighter foe = arena.foe(0, 5), out = arena.foe(3, 5).walking(.2, .1), in = arena.foe(0, 22).walking(0, -.2), boss = arena.monster(Warden.class, EntityType.WARDEN, -3, 5).walking(-.2, 0);
        close(foe);
        for (int i = 0; i < 118; i++) {
            arena.tick(1);
            assertTrue(middle(out) < 8.6 && middle(boss) < 9, "caught: " + middle(out) + " " + middle(boss)); assertTrue(middle(in) > 7.2, "kept out: " + middle(in));
        }
        assertTrue(middle(out) > 6 && middle(in) < 11, "they did try"); assertTrue(in.hits.isEmpty());
        arena.tick(60);
        assertTrue(middle(out) > 10 && middle(in) < 5, "and the border is gone with the domain");
    }
    @Test void whoLeapsOutKeepsTheWoundsAndLeavesTheRestToTheOthers() {
        Fighter foe = arena.foe(0, 5), boss = arena.monster(Warden.class, EntityType.WARDEN, 3, 5);
        close(foe); arena.tick(ShrineVfx.RISE + 10 * 4);
        boss.at.setX(30);
        arena.tick(SukunaSeries.DORMANT + 8);
        double tenth = shrine() / 21 * 10 * crowd(2) / 2;
        assertEquals(tenth * .8, boss.taken(), .25, "what it had opens in its own time"); assertEquals(0, lines(boss)); assertEquals(7, lines(foe), "inside nothing opens");
        double taken = boss.taken();
        arena.tick(80);
        assertEquals(taken, boss.taken(), EPS);
        assertEquals(shrine() / 21 * (10 * crowd(2) / 2 * .8 + 11 * .8) + shrine() * .2, foe.taken(), .25);
    }
    @Test void theDeadLeaveTheirCutsToTheLivingButNobodyGetsMoreThanOneAloneWould() {
        Fighter foe = arena.foe(0, 5), weak = arena.foe(2, 5), other = arena.foe(-2, 5);
        close(foe); arena.tick(80);
        arena.kill(weak); arena.kill(other); arena.tick(OPENS - 78);
        assertTrue(foe.taken() > shrine() * .85, "worth " + foe.taken()); assertTrue(foe.taken() <= shrine() + EPS, "worth " + foe.taken());
    }
    @Test void aSecondPressEndsItWithTheCutsMadeSoFar() {
        Fighter foe = arena.foe(0, 5);
        close(foe); arena.tick(ShrineVfx.RISE - 2);
        assertFalse(arena.open("sukuna_shrine"), "there is nothing to open yet");
        arena.tick(2 + 9 * 4 + 1);
        assertTrue(arena.again("sukuna_shrine")); arena.tick(ShrineVfx.PART + 2);
        assertEquals(shrine() * 10 / 21, foe.taken(), EPS); assertFalse(arena.open("sukuna_shrine"));
        arena.tick(150);
        assertEquals(shrine() * 10 / 21, foe.taken(), EPS); clean();
    }
    @Test void itEndsWhenItsMakerWalksOut() {
        Fighter foe = arena.foe(0, 5);
        close(foe); arena.tick(ShrineVfx.RISE + 20);
        arena.hero.at.setZ(-4); arena.tick(ShrineVfx.PART + 2);
        assertEquals(0, lines(foe)); assertEquals(shrine() * 6 / 21, foe.taken(), shrine() / 21 + EPS); assertNull(series.gauge(arena.player));
    }
    @Test void aCancelledDomainVanishesWithoutAWound() {
        Fighter foe = arena.foe(0, 5);
        close(foe); arena.tick(60);
        arena.hub.cancel(arena.player); foe.hits.clear();
        foe.walking(.2, 0); arena.tick(80);
        assertTrue(foe.hits.isEmpty()); assertEquals(0, lines(foe)); assertTrue(middle(foe) > 12); clean();
    }
    @Test void fireBurnsInsideButOpensNothing() {
        Fighter foe = arena.foe(0, 5);
        close(foe); arena.tick(60);
        assertTrue(cast("sukuna_flame", foe)); arena.tick(SukunaVfx.Nock.DRAW + 12);
        assertEquals(7, lines(foe)); assertEquals(arena.tree.talent("sukuna_flame").power(3), foe.taken(DamagePool.TALENT), EPS);
        arena.tick(60);
        assertEquals(shrine(), foe.taken(DamagePool.ULTIMATE), EPS);
    }
    @Test void ofTwoDomainsOnlyOnePushes() {
        Fighter foe = arena.foe(0, 5), friend = arena.friend(16, 5);
        Player other = (Player) friend.body;
        close(foe);
        friend.at.setYaw(90); friend.at.setPitch(12);
        assertTrue(arena.hub.cast(other, arena.tree.talent("sukuna_shrine"), 1), () -> String.valueOf(arena.messages));
        // It stands where the first one pushes inward and the second one would push it away.
        Fighter torn = arena.foe(3, 5).walking(.2, 0);
        double turns = 0, last = 0;
        for (int i = 0; i < 110; i++) {
            arena.tick(1);
            assertTrue(middle(torn) < 8.6);
            if (Math.signum(torn.velocity.getX()) * last < 0) turns++;
            if (Math.abs(torn.velocity.getX()) > .1) last = Math.signum(torn.velocity.getX());
        }
        assertEquals(0, turns, "always pushed the same way");
        arena.tick(20);
        assertTrue(foe.taken() <= shrine()); assertTrue(torn.taken() > shrine() * crowd(2) / 2 + 1, "both cut it: " + torn.taken()); clean();
    }

    // ---- the parry

    private record Blow(EntityDamageEvent event, boolean[] cancelled, double[] damage, Projectile missile) {}
    private Blow blow(Fighter from, boolean flying, EntityDamageEvent.DamageCause cause) {
        EntityDamageByEntityEvent event = mock(EntityDamageByEntityEvent.class);
        boolean[] cancelled = {false}; double[] damage = {10};
        Projectile missile = flying ? mock(Arrow.class) : null;
        when(event.getDamager()).thenReturn(flying ? missile : from.body); when(event.getCause()).thenReturn(cause);
        when(event.getDamage()).thenAnswer(call -> damage[0]); when(event.isCancelled()).thenAnswer(call -> cancelled[0]);
        doAnswer(call -> { damage[0] = call.getArgument(0); return null; }).when(event).setDamage(anyDouble());
        doAnswer(call -> { cancelled[0] = call.getArgument(0); return null; }).when(event).setCancelled(anyBoolean());
        arena.hub.mitigate(event, arena.player, from.body, 10);
        return new Blow(event, cancelled, damage, missile);
    }
    private Blow blow(Fighter from) { return blow(from, false, EntityDamageEvent.DamageCause.ENTITY_ATTACK); }

    @Test void theNextBlowIsCutDownAndAnswered() {
        Fighter foe = arena.foe(0, 3);
        assertTrue(arena.cast("sukuna_parry")); arena.tick(10);
        assertFalse(blow(foe, false, EntityDamageEvent.DamageCause.POISON).cancelled[0], "poison has no edge"); arena.tick(1);
        assertTrue(blow(foe).cancelled[0]); assertTrue(blow(foe).cancelled[0], "the same blow in two hits");
        arena.tick(2);
        double power = arena.tree.talent("sukuna_parry").power(3);
        assertEquals(4, lines(foe)); assertEquals(power * .25, foe.taken(), EPS);
        assertFalse(blow(foe).cancelled[0], "only one blow");
        arena.tick(SukunaSeries.DORMANT + 20);
        assertEquals(power * (.25 + .75 * .85), foe.taken(), EPS, "and no sweep afterwards"); clean();
    }
    @Test void aMissileIsGoneAndOnlyWhoIsNearEnoughPaysForIt() {
        Fighter near = arena.foe(0, 14), far = arena.foe(0, 24);
        assertTrue(arena.cast("sukuna_parry")); arena.tick(3);
        Blow shot = blow(far, true, EntityDamageEvent.DamageCause.PROJECTILE);
        assertTrue(shot.cancelled[0]); verify(shot.missile).remove(); arena.tick(3);
        assertEquals(0, lines(far)); assertEquals(0, lines(near));
        assertTrue(arena.cast("sukuna_parry")); arena.tick(3);
        assertTrue(blow(near, true, EntityDamageEvent.DamageCause.PROJECTILE).cancelled[0]); arena.tick(3);
        assertEquals(4, lines(near)); clean();
    }
    @Test void aBossStillGetsThroughWithLess() {
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 3);
        assertTrue(arena.cast("sukuna_parry")); arena.tick(3);
        Blow blow = blow(boss);
        assertFalse(blow.cancelled[0]); assertEquals(4, blow.damage[0], EPS); arena.tick(2);
        assertEquals(4, lines(boss));
    }
    @Test void withoutABlowTheBladeFallsByItself() {
        Fighter front = arena.foe(0, 3), back = arena.foe(0, -3);
        assertTrue(arena.cast("sukuna_parry")); arena.tick(22);
        assertEquals(0, lines(front)); arena.tick(4);
        assertEquals(2, lines(front)); assertEquals(0, lines(back)); assertFalse(blow(front).cancelled[0]);
        clean();
    }
    @Test void aCancelledStanceStopsNothing() {
        Fighter foe = arena.foe(0, 3);
        assertTrue(arena.cast("sukuna_parry")); arena.tick(5); arena.hub.cancel(arena.player);
        assertFalse(blow(foe).cancelled[0]); arena.tick(40);
        assertTrue(foe.hits.isEmpty()); clean();
    }
    // ---- coming when called

    private static final int ARRIVED = BeckonVfx.YANK + BeckonVfx.PULL + 6;
    @Test void whoCarriesMoreCutsComesFarther() {
        Fighter three = arena.foe(0, 12), one = arena.foe(5, 10), none = arena.foe(-4, 10);
        cut(three, 3); cut(one, 1);
        double far = Math.hypot(5, 10);
        assertTrue(cast("sukuna_beckon", three)); arena.tick(BeckonVfx.YANK);
        assertEquals(12, three.at.getZ(), EPS, "first the threads go tight"); assertEquals(3, lines(three));
        arena.tick(ARRIVED - BeckonVfx.YANK);
        assertEquals(6, three.at.getZ(), .3); assertEquals(far - 2, Math.hypot(one.at.getX(), one.at.getZ()), .3); assertEquals(10, none.at.getZ(), EPS);
        assertEquals(4, lines(three)); assertEquals(2, lines(one)); assertEquals(0, lines(none));
        clean();
    }
    @Test void nobodyIsPulledIntoTheCasterOrThroughAWall() {
        Fighter foe = arena.foe(0, 7), behind = arena.foe(6, 0);
        cut(foe, 6); cut(behind, 6);
        assertTrue(cast("sukuna_beckon", foe));
        // A gate that falls shut before the threads pull.
        arena.wall(2, -3, 4.5, 3, 3); arena.tick(ARRIVED);
        assertEquals(2.1, foe.at.getZ(), .2, "just in front of him"); assertTrue(behind.at.getX() > 4.6, "stopped at " + behind.at.getX());
    }
    @Test void stepsAndSlopesDoNotHoldThem() {
        Fighter over = arena.foe(0, 9), up = arena.foe(9, 0);
        arena.wall(-1, 5, 1, 6, 1);
        cut(over, 4); assertTrue(cast("sukuna_beckon", over)); arena.tick(ARRIVED + 6);
        assertEquals(2.1, over.at.getZ(), .4, "over a block in the way"); assertEquals(Arena.FLOOR, over.at.getY(), .1);
        arena.kill(over); arena.tick(200);
        // The caster stands three steps higher than the enemy.
        for (int i = 0; i < 3; i++) arena.wall(-3, -3, 6.5 - i * 1.5, 3, i + 1);
        arena.hero.at.setY(Arena.FLOOR + 3); arena.tick(1);
        cut(up, 5); assertTrue(cast("sukuna_beckon", up)); arena.tick(ARRIVED + 6);
        assertTrue(up.at.getX() < 3.5, "up the stairs: " + up.at); assertEquals(Arena.FLOOR + 3, up.at.getY(), .1); clean();
    }
    @Test void withoutCutsOnlyTheOneInTheCrosshairComes() {
        Fighter aimed = arena.foe(0, 10), other = arena.foe(2, 6);
        assertTrue(cast("sukuna_beckon", aimed)); arena.tick(ARRIVED);
        assertEquals(6, aimed.at.getZ(), .3); assertEquals(1, lines(aimed)); assertEquals(6, other.at.getZ(), EPS); assertEquals(0, lines(other));
    }
    @Test void aBossOnlyTakesAStep() {
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 9);
        cut(boss, 5);
        assertTrue(cast("sukuna_beckon", boss)); arena.tick(ARRIVED);
        assertEquals(8.2, boss.at.getZ(), .2); assertEquals(6, lines(boss));
    }
    @Test void noMoreThanFourComeAndACancelledCallMovesNobody() {
        for (int i = 0; i < 6; i++) cut(arena.foe(i * 1.5 - 4, 11), 1);
        List<Fighter> foes = arena.fighters.stream().filter(f -> !(f.body instanceof Player)).toList();
        arena.look(0, 0);
        assertTrue(arena.cast("sukuna_beckon")); arena.tick(ARRIVED);
        assertEquals(4, foes.stream().filter(foe -> foe.at.getZ() < 10).count());
        Fighter late = arena.foe(0, 8);
        cut(late, 3); assertTrue(cast("sukuna_beckon", late)); arena.tick(4); arena.hub.cancel(arena.player); arena.tick(ARRIVED);
        assertEquals(8, late.at.getZ(), EPS); clean();
    }

    // ---- the line on the ground

    @Test void theLineCutsWhoeverCrossesItAndNobodyElse() {
        Fighter comes = arena.foe(0, 7).walking(0, -.2), waits = arena.foe(6, 0), friend = arena.friend(0, -6);
        friend.walk.setZ(.2);
        assertTrue(arena.cast("sukuna_circle"));
        while (comes.at.getZ() > 4.01) { assertEquals(0, lines(comes)); arena.tick(1); }
        arena.tick(2);
        assertEquals(2, lines(comes)); assertTrue(comes.taken() > 0); assertEquals(0, lines(waits));
        arena.tick(90);
        assertTrue(waits.hits.isEmpty() && friend.hits.isEmpty()); clean();
    }
    @Test void aBlowFromInsideIsAnsweredThreeTimesAtMost() {
        Fighter near = arena.foe(0, 3), archer = arena.foe(0, 9);
        double power = arena.tree.talent("sukuna_circle").power(3);
        assertTrue(arena.cast("sukuna_circle")); arena.tick(Circle.DRAWN + 2);
        assertEquals(power / 3 * .2, near.taken(), EPS, "inside when it closes"); assertEquals(2, lines(near));
        for (int i = 0; i < 88; i++) { if (i % 8 == 0) { arena.hurt(near, 1); arena.hurt(archer, 1); arena.hero.health = 100; } arena.tick(1); }
        long scratches = near.hits.stream().filter(hit -> Math.abs(hit.k() - power / 3 * .2) < EPS).count();
        assertEquals(3, scratches, "again only after a pause"); assertTrue(archer.hits.isEmpty());
        arena.tick(40);
        assertTrue(near.taken() > power * .75 && near.taken() < power * 1.3, "worth " + near.taken());
        double taken = near.taken();
        arena.hurt(near, 1); arena.tick(40);
        assertEquals(taken, near.taken(), EPS, "the line is gone");
    }
    @Test void theLineWalksAlongAndWhatItCostsComesBack() {
        Fighter foe = arena.foe(0, 10);
        double pace = walk();
        assertTrue(arena.cast("sukuna_circle")); arena.tick(20);
        assertTrue(walk() < pace); assertTrue(series.gauge(arena.player).contains("領域"), series.gauge(arena.player));
        arena.hero.at.setZ(7); arena.tick(2);
        assertEquals(2, lines(foe), "he did not move, the line did");
        arena.tick(90);
        assertEquals(pace, walk(), EPS); assertNull(series.gauge(arena.player));
        assertTrue(arena.cast("sukuna_circle")); arena.tick(10); arena.hub.cancel(arena.player); arena.tick(105);
        assertEquals(pace, walk(), EPS); clean();
    }
    private double walk() { return arena.player.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).getValue(); }
    @Test void twoLinesOfTwoPlayersAnswerForThemselves() {
        Fighter foe = arena.foe(0, 3), friend = arena.friend(0, 6);
        assertTrue(arena.cast("sukuna_circle"));
        assertTrue(arena.hub.cast((Player) friend.body, arena.tree.talent("sukuna_circle"), 1)); arena.tick(Circle.DRAWN + 2);
        assertEquals(2, lines(foe)); assertEquals(2, series.lines((Player) friend.body, foe.body));
        arena.hub.cancel(arena.player); arena.tick(1);
        assertEquals(2, series.lines((Player) friend.body, foe.body));
    }

    // ---- the beat

    /** One blow whose second press comes after so many ticks. True when it met the beat. */
    private boolean beat(Fighter foe, int press) {
        foe.hits.clear(); foe.at.setX(0); foe.at.setZ(3);
        assertTrue(cast("sukuna_flash", foe)); arena.tick(press);
        assertTrue(arena.again("sukuna_flash"));
        boolean met = lines(foe) > 0;
        arena.tick(80);
        return met;
    }
    @Test void onlyTheRightMomentCounts() {
        double power = arena.tree.talent("sukuna_flash").power(3);
        for (int press = 1; press <= FlashVfx.BEAT + 3; press++) {
            Arena fresh = Arena.of(TalentBranch.SUKUNA);
            Fighter foe = fresh.foe(0, 3);
            fresh.lookAt(foe);
            assertTrue(fresh.cast("sukuna_flash")); fresh.tick(press); assertTrue(fresh.again("sukuna_flash")); fresh.tick(1);
            int cuts = ((SukunaSeries) fresh.hub.of(TalentBranch.SUKUNA)).lines(fresh.player, foe.body);
            assertEquals(press >= FlashVfx.BEAT - 3 ? 3 : 0, cuts, "pressed after " + press);
            assertEquals(power * (cuts > 0 ? .35 : .4), foe.taken(), EPS);
            fresh.tick(20);
            assertEquals(cuts > 0, foe.at.getZ() > 4.5, "thrown back or not: " + foe.at.getZ());
        }
        Fighter foe = arena.foe(0, 3);
        assertTrue(cast("sukuna_flash", foe)); arena.tick(FlashVfx.BEAT + 4);
        assertFalse(arena.again("sukuna_flash")); arena.tick(40);
        assertEquals(power * .4, foe.taken(), EPS, "nobody pressed: a fist"); clean();
    }
    @Test void hammeringTheKeyIsAMiss() {
        Fighter foe = arena.foe(0, 3);
        assertTrue(cast("sukuna_flash", foe));
        for (int i = 0; i < 40; i++) { arena.tick(1); arena.again("sukuna_flash"); }
        assertEquals(1, foe.hits.size()); assertEquals(0, lines(foe));
    }
    @Test void aBlowOnTheBeatMakesTheNextOneEasier() {
        Fighter foe = arena.foe(0, 3);
        assertFalse(beat(foe, FlashVfx.BEAT - 5)); arena.tick(260);
        assertTrue(beat(foe, FlashVfx.BEAT)); assertTrue(series.gauge(arena.player).contains("黑閃"));
        arena.tick(80);
        assertTrue(beat(foe, FlashVfx.BEAT - 5)); arena.tick(260);
        assertFalse(beat(foe, FlashVfx.BEAT - 5));
    }
    @Test void aSlowConnectionIsNoFault() {
        Fighter foe = arena.foe(0, 3);
        arena.hero.memory.put("Ping", 200);
        assertTrue(beat(foe, FlashVfx.BEAT + 7)); arena.tick(300);
        assertFalse(beat(foe, FlashVfx.BEAT - 1), "somebody who sees it late cannot press that early"); clean();
    }
    @Test void aFullBodyIsWorthTheBeat() {
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 3);
        cut(boss, 7);
        assertTrue(cast("sukuna_flash", boss)); arena.tick(FlashVfx.BEAT); assertEquals(7, lines(boss), "nothing opens while the fist waits");
        assertTrue(arena.again("sukuna_flash")); arena.tick(60);
        double power = arena.tree.talent("sukuna_flash").power(3);
        assertEquals(power * (.35 + .65 * 1.2) + 7 * TOUCH * 1.2, boss.taken(), EPS); assertTrue(boss.taken() < power * 1.6);
        assertTrue(boss.at.getZ() < 4, "bosses hardly move");
    }

    // ---- old skills played another way

    @Test void everyThirdCutLiesAcrossTheField() {
        Fighter aimed = arena.foe(0, 8), left = arena.foe(3.8, 7), right = arena.foe(-3.8, 11), out = arena.foe(6, 8), friend = arena.friend(2, 5);
        for (int i = 0; i < 2; i++) { assertNull(i == 0 ? series.gauge(arena.player) : null); assertTrue(cast("sukuna_dismantle", aimed)); arena.tick(60); }
        assertTrue(left.hits.isEmpty()); assertEquals("§f下一刀橫解", series.gauge(arena.player));
        aimed.hits.clear();
        assertTrue(cast("sukuna_dismantle", aimed)); arena.tick(8);
        double power = arena.tree.talent("sukuna_dismantle").power(3);
        for (Fighter foe : List.of(aimed, left, right)) assertEquals(2, lines(foe));
        assertEquals(power * .15, aimed.taken(), EPS); assertEquals(power * .15 * .6, left.taken(), EPS); assertEquals(0, lines(out)); assertTrue(friend.hits.isEmpty());
        arena.tick(60);
        assertTrue(cast("sukuna_dismantle", aimed)); arena.tick(12);
        assertEquals(3, lines(aimed)); assertEquals(0, lines(left)); clean();
    }
    @Test void aWideCutThatWouldMeetNobodyIsKept() {
        Fighter foe = arena.foe(0, 8);
        for (int i = 0; i < 2; i++) { assertTrue(cast("sukuna_dismantle", foe)); arena.tick(60); }
        arena.look(180, 0);
        assertFalse(arena.cast("sukuna_dismantle")); assertEquals("§f下一刀橫解", series.gauge(arena.player));
        arena.look(-15, 0);
        assertTrue(arena.cast("sukuna_dismantle"), "wide enough to meet him without aiming at him"); arena.tick(8);
        assertEquals(2, lines(foe));
    }
    @Test void theArrowFliesAsSoonAsOneWantsWithWhatItHas() {
        double power = arena.tree.talent("sukuna_flame").power(3), last = 0;
        for (int draw : new int[]{1, 9, 15}) {
            Fighter foe = arena.foe(0, 10);
            cut(foe, 7); foe.hits.clear();
            assertTrue(cast("sukuna_flame", foe)); arena.tick(draw);
            assertTrue(arena.again("sukuna_flame")); assertFalse(arena.again("sukuna_flame")); arena.tick(8);
            assertEquals(0, lines(foe)); assertEquals(power * (.4 + .6 * draw / SukunaVfx.Nock.DRAW) + 7 * TOUCH * 1.2, foe.taken(), EPS);
            assertTrue(foe.taken() > last); last = foe.taken();
            arena.tick(30); assertEquals(last, foe.taken(), EPS, "only one arrow"); arena.kill(foe);
        }
        clean();
    }
    @Test void aFriendIsMendedAndHalfOfItComesBack() {
        Fighter friend = arena.friend(3, 6), foe = arena.foe(0, 4);
        friend.maxHealth = 100; friend.health = 50; arena.hero.health = 50;
        cut(foe, 7);
        arena.hub.controls().slow(arena.player, friend.body, .5, 400);
        assertTrue(cast("sukuna_reverse", friend)); assertEquals(0, arena.hub.controls().slowed(friend.body));
        arena.tick(SukunaVfx.Reverse.CLOSED + 1);
        assertEquals(7.5, friend.healed, EPS); assertEquals(3.75, arena.hero.healed, EPS);
        arena.tick(SukunaSeries.DORMANT);
        assertEquals(7.5 + 7 * .4, friend.healed, EPS, "his threads, too"); assertEquals(3.75 + 7 * .2, arena.hero.healed, EPS);
        assertTrue(friend.hits.isEmpty()); clean();
    }
    @Test void anEnemyInTheWayDoesNotSpoilTheMendingAndAloneItIsForOneself() {
        Fighter friend = arena.friend(0, 8), foe = arena.foe(0, 4), far = arena.friend(9, 14);
        friend.maxHealth = far.maxHealth = 100; friend.health = far.health = arena.hero.health = 50;
        assertTrue(cast("sukuna_reverse", foe)); arena.tick(20);
        assertEquals(7.5, friend.healed, EPS); assertTrue(foe.hits.isEmpty());
        arena.hero.healed = 0; arena.hero.health = 50;
        assertTrue(cast("sukuna_reverse", far)); arena.tick(20);
        assertEquals(7.5, arena.hero.healed, EPS); assertEquals(0, far.healed, EPS);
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
