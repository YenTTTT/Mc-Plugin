package com.customrpg.talents.runtime;

import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.Location;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What ultimates lend to a player for a while, and that all of it comes back. */
class StatesTest {
    final Arena arena = Arena.of(TalentBranch.FIRE);
    final SeriesRuntime series = (SeriesRuntime) arena.hub.of(TalentBranch.FIRE);
    final List<Mode.End> ends = new ArrayList<>();
    final List<Integer> ages = new ArrayList<>();

    private Mode enter(int ticks) { return series.enter(series.proc(arena.player, "fire_kindling"), ticks).each(ages::add).onEnd(ends::add); }

    @Test void aStateRunsEveryTickAndEndsOnce() {
        Mode mode = enter(5);
        assertSame(mode, series.mode(arena.player)); arena.tick(3); assertEquals(List.of(1, 2, 3), ages); assertEquals(2, mode.left()); assertEquals("焚心 1", mode.bar("焚心"));
        arena.tick(10); assertEquals(List.of(Mode.End.TIME), ends); assertNull(series.mode(arena.player)); assertTrue(mode.over());
        mode.stop(); arena.hub.cancel(arena.player); assertEquals(1, ends.size());
    }
    @Test void thePlayerOrTheWorldCanEndItEarly() {
        enter(50).stop(); assertEquals(List.of(Mode.End.CHOICE), ends);
        enter(50); arena.hub.cancel(arena.player); assertEquals(List.of(Mode.End.CHOICE, Mode.End.BROKEN), ends);
        enter(50); arena.hero.health = 0; arena.tick(1); assertEquals(3, ends.size()); assertEquals(Mode.End.BROKEN, ends.getLast());
    }
    @Test void aSecondStateReplacesTheFirstAndTimeCanBeAdded() {
        Mode first = enter(50), second = enter(5);
        assertEquals(List.of(Mode.End.BROKEN), ends); assertTrue(first.over()); assertSame(second, series.mode(arena.player));
        second.extend(10); arena.tick(12); assertFalse(second.over()); arena.tick(5); assertTrue(second.over());
    }
    @Test void aBrokenStepEndsTheStateInsteadOfRepeatingTheFault() {
        int[] runs = {0};
        series.enter(series.proc(arena.player, "fire_kindling"), 50).each(age -> { runs[0]++; throw new IllegalStateException("planned"); }).onEnd(ends::add);
        arena.tick(5); assertEquals(1, runs[0]); assertEquals(List.of(Mode.End.BROKEN), ends);
    }
    @Test void aBorrowedBodyIsGivenBack() {
        var physique = arena.hub.physique();
        physique.lend(arena.player, "titan", Attribute.SCALE, .75, AttributeModifier.Operation.ADD_SCALAR); assertEquals(1.75, arena.scale(), 1e-9);
        physique.lend(arena.player, "titan", Attribute.SCALE, .5, AttributeModifier.Operation.ADD_SCALAR); assertEquals(1.5, arena.scale(), 1e-9);
        physique.giveBack(arena.player, "somebody else"); assertEquals(1.5, arena.scale(), 1e-9); physique.giveBack(arena.player, "titan"); assertEquals(1, arena.scale(), 1e-9);
        physique.lend(arena.player, "titan", Attribute.SCALE, .75, AttributeModifier.Operation.ADD_SCALAR); arena.hub.cancel(arena.player); assertEquals(1, arena.scale(), 1e-9);
    }
    @Test void aLargeBodyNeedsRoom() {
        assertTrue(arena.hub.physique().fits(arena.player, 1.75));
        arena.wall(.4, -1, 1, 1, 5); assertTrue(arena.hub.physique().fits(arena.player, 1)); assertFalse(arena.hub.physique().fits(arena.player, 1.75));
    }
    @Test void whoIsThawedKeepsWhatOthersDidToThem() {
        Fighter foe = arena.foe(0, 4); Player friend = (Player) arena.friend(2, 0).body; var controls = arena.hub.controls();
        assertTrue(controls.freeze(arena.player, foe.body, 70)); controls.root(friend, foe.body, 60); controls.weaken(friend, foe.body, .2, 60);
        arena.tick(5); assertTrue(controls.stunned(foe.body));
        controls.thaw(friend, foe.body); assertTrue(controls.stunned(foe.body), "only the one who froze it may");
        controls.thaw(arena.player, foe.body); assertFalse(controls.stunned(foe.body)); assertTrue(controls.held(foe.body)); assertEquals(.8, controls.outgoing(foe.body), 1e-9);
    }
    @Test void midnightIsGivenBackWithTheHourThatWasThere() {
        arena.player.setPlayerTime(500, true); arena.hub.nights().darken(arena.player, 20);
        assertEquals(18000, arena.player.getPlayerTimeOffset()); assertFalse(arena.player.isPlayerTimeRelative()); assertTrue(arena.hub.nights().holds(arena.player));
        arena.tick(10); arena.hub.nights().darken(arena.player, 20); arena.tick(15); assertTrue(arena.hub.nights().holds(arena.player));
        arena.tick(10); assertFalse(arena.hub.nights().holds(arena.player)); assertEquals(500, arena.player.getPlayerTimeOffset()); assertTrue(arena.player.isPlayerTimeRelative());
    }
    @Test void aPlayerWhoCallsAMonsterIsHeard() {
        Fighter foe = arena.foe(0, 4), friend = arena.friend(2, 0); Mob mob = (Mob) foe.body; mob.setTarget(friend.body);
        var taunts = arena.hub.taunts();
        assertTrue(taunts.draw(mob, arena.player, 40)); assertSame(arena.player, mob.getTarget()); assertSame(arena.player, taunts.bait(mob));
        mob.setTarget(friend.body); arena.tick(1); assertSame(arena.player, mob.getTarget(), "it is reminded");
        arena.tick(41); assertNull(taunts.bait(mob)); assertSame(friend.body, mob.getTarget(), "then it goes back to whom it was after");
        arena.tick(5); mob.setTarget(arena.player); arena.tick(1); assertSame(arena.player, mob.getTarget(), "and chooses for itself again");
        assertTrue(taunts.draw(mob, arena.player, 40), "and may be called again at once");
    }
    @Test void aMonsterFallsForACreatureOnlyNowAndThen() {
        Fighter foe = arena.foe(0, 4), wolf = arena.foe(1, 4); Mob mob = (Mob) foe.body; mob.setTarget(arena.player);
        var taunts = arena.hub.taunts();
        assertTrue(taunts.draw(mob, wolf.body, 20)); assertFalse(taunts.draw(mob, wolf.body, 20)); arena.tick(22);
        assertSame(arena.player, mob.getTarget(), "back to its old prey"); assertFalse(taunts.draw(mob, wolf.body, 20)); arena.tick(60); assertTrue(taunts.draw(mob, wolf.body, 20));
    }
    @Test void whoIsStillOnTheDeathScreenStandsUpBesideTheHealer() {
        Fighter friend = arena.friend(6, 0); Player fallen = (Player) friend.body; arena.fall(friend);
        assertEquals(List.of(fallen), arena.hub.fallen().near(arena.player, 24)); assertEquals(6, arena.hub.fallen().body(fallen).getX(), 1e-9);
        Location side = new Location(arena.world, 1, Arena.FLOOR, 1);
        assertTrue(arena.hub.fallen().raise(arena.player, fallen, side, .4)); assertFalse(fallen.isDead()); assertEquals(1, friend.at.getX(), 1e-9);
        assertTrue(arena.hub.fallen().rising(fallen)); arena.tick(6); assertEquals(40, friend.health, 1e-9); assertFalse(arena.hub.fallen().rising(fallen));
        assertFalse(arena.hub.fallen().raise(arena.player, fallen, side, .4), "once for each death");
    }
    @Test void whoHasGoneToAWaystoneIsAskedFirst() {
        Fighter friend = arena.friend(6, 0); Player fallen = (Player) friend.body; arena.fall(friend); fallen.spigot().respawn(); assertEquals(200, friend.at.getX(), 1e-9);
        assertTrue(arena.hub.fallen().raise(arena.player, fallen, new Location(arena.world, 1, Arena.FLOOR, 1), .4)); assertEquals(200, friend.at.getX(), 1e-9);
        arena.hub.fallen().crouched(fallen); assertEquals(1, friend.at.getX(), 1e-9);
    }
    @Test void aBodyGrowsColdAndStrangersAreLeftAlone() {
        Fighter friend = arena.friend(6, 0); arena.fall(friend); arena.tick(Fallen.REMEMBERED + 2); assertTrue(arena.hub.fallen().near(arena.player, 24).isEmpty());
        Fighter second = arena.friend(40, 0); arena.fall(second); assertTrue(arena.hub.fallen().near(arena.player, 24).isEmpty(), "too far away");
        arena.hub.targeting().party((a, b) -> false); assertTrue(arena.hub.fallen().near(arena.player, 60).isEmpty());
    }
    @Test void timeStopsAsLongAsItWasPaidFor() {
        Fighter foe = arena.foe(0, 4); var controls = arena.hub.controls();
        for (int i = 0; i < 3; i++) controls.stun(arena.player, foe.body, 10);
        assertTrue(controls.freeze(arena.player, foe.body, 70)); arena.tick(65); assertTrue(controls.stunned(foe.body)); arena.tick(10); assertFalse(controls.stunned(foe.body));
    }
    @Test void everythingATargetLosesIsCounted() {
        Fighter foe = arena.foe(0, 4); var tally = new SeriesRuntime.Tally(foe.body);
        foe.health -= 70; assertEquals(70, tally.take(), 1e-9); assertEquals(0, tally.take(), 1e-9); foe.health += 50; assertEquals(0, tally.take(), 1e-9); foe.health -= 20; assertEquals(20, tally.take(), 1e-9);
    }
}
