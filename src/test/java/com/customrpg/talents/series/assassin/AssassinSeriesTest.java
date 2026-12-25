package com.customrpg.talents.series.assassin;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Doubles, who strikes from where, and what that is worth. Enemies in the arena look toward the hero at 0,0 and never turn. */
class AssassinSeriesTest {
    /** A backstab with the whole passive learned. */
    private static final double BACK = AssassinSeries.BACKSTAB + .15, EPS = 1e-6;
    private final Arena arena = Arena.of(TalentBranch.ASSASSIN);
    private final AssassinSeries series = (AssassinSeries) arena.hub.of(TalentBranch.ASSASSIN);

    private boolean cast(String id, Fighter target) { arena.lookAt(target); return arena.cast(id); }
    private double power(String id) { return arena.tree.talent(id).power(3); }
    private void stand(double x, double z) { arena.hero.at = new Location(arena.world, x, Arena.FLOOR, z, arena.hero.at.getYaw(), 0); arena.tick(1); }
    /** Throws a crescent into the air from a place, which leaves a double there. */
    private void leaveAt(double x, double z) { stand(x, z); arena.look(x > 0 ? -90 : 90, -60); assertTrue(arena.cast("assassin_cross")); arena.tick(16); }
    private int standing() { return series.standing(arena.player); }

    @Test void skillsLeaveDoublesUpToALimitAndNeverTwoInOnePlace() {
        for (int i = 0; i < 3; i++) leaveAt(8, 0);
        assertEquals(1, standing(), "standing still fills nothing");
        for (int i = 1; i < 7; i++) leaveAt(8, i * 3);
        assertEquals(4, standing(), "three and one from the passive");
        assertEquals("§7分身 4/4", series.gauge(arena.player));
        arena.tick(400);
        assertEquals(0, standing()); assertNull(series.gauge(arena.player)); assertEquals(0, arena.recorder.models());
    }
    @Test void aDoubleInTheBackFollowsOrdinaryHitsWithBackstabs() {
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 3);
        arena.basic(boss); arena.tick(8);
        assertTrue(boss.hits.isEmpty(), "from the front and alone there is nothing to add");
        leaveAt(0, 7); stand(0, 0);
        arena.basic(boss); arena.tick(8);
        assertEquals(.06 * BACK, boss.taken(), EPS);
        assertTrue(arena.hub.controls().incoming(boss.body) > 1, "a backstab opens even a boss");
        arena.tick(8);
        arena.basic(boss); arena.tick(1); arena.basic(boss); arena.tick(8);
        assertEquals(2, boss.hits.size(), "a double needs a moment between two blows");
    }
    @Test void shadowStepStabsFromBehindAndTheSecondPressLeavesTheDoubleThere() {
        Fighter foe = arena.foe(0, 8);
        assertTrue(cast("assassin_step", foe));
        assertTrue(arena.hero.at.getZ() > 8.5); assertEquals(0, series.places(arena.player).getFirst().getZ(), .01);
        arena.tick(5);
        assertEquals(power("assassin_step") * .7 * BACK, foe.taken(), EPS);
        assertTrue(arena.open("assassin_step")); assertTrue(arena.again("assassin_step"));
        assertEquals(0, arena.hero.at.getZ(), .01); assertTrue(series.places(arena.player).getFirst().getZ() > 8.5, "they changed places");
        arena.tick(8);
        assertEquals(power("assassin_step") * BACK, foe.taken(), EPS, "the double left behind stabs once more");
        assertFalse(arena.again("assassin_step"));
        // The same key on a double changes places without an enemy.
        foe.removed = true; Location there = series.places(arena.player).getFirst();
        arena.look(0, 2);
        assertTrue(arena.cast("assassin_step")); assertEquals(there.getZ(), arena.hero.at.getZ(), .01); assertEquals(1, standing());
    }
    @Test void crescentsComeFromEveryDoubleThatCanSeeTheEnemy() {
        Fighter foe = arena.foe(0, 8);
        leaveAt(7, 8); leaveAt(-7, 8); leaveAt(0, 15); stand(0, 0);
        arena.wall(-4.5, 5, -4, 11, 5);
        foe.hits.clear();
        assertTrue(cast("assassin_cross", foe)); arena.tick(20);
        assertEquals(3, foe.hits.size(), "the one behind the wall throws in vain");
        assertEquals(power("assassin_cross") * (AssassinSeries.CROSS_OWN + AssassinSeries.CROSS_COPY * (1 + BACK)), foe.taken(), EPS);
        assertEquals(1, foe.hits.stream().mapToLong(Hit::tick).distinct().count(), "all blades meet in the same instant");
    }
    @Test void hidingMisleadsHuntersAndTheFirstBlowIsAnAmbush() {
        Fighter hunter = arena.foe(4, 6);
        Mob mob = (Mob) hunter.body; mob.setTarget(arena.player);
        assertTrue(arena.cast("assassin_stealth"));
        assertTrue(arena.hub.stealth().hidden(arena.player)); assertNull(mob.getTarget()); assertEquals(1, standing());
        stand(5, 2); arena.tick(6);
        assertTrue(hunter.at.getX() < 4, "it walks to the decoy");
        arena.basic(hunter); arena.tick(1);
        assertFalse(arena.hub.stealth().hidden(arena.player));
        assertEquals((.06 + power("assassin_stealth")) * BACK, hunter.hits.stream().filter(h -> h.tick() == arena.now()).mapToDouble(Hit::k).sum(), EPS);
        hunter.hits.clear(); arena.tick(20); hunter.hits.clear();
        arena.basic(hunter); arena.tick(1);
        assertTrue(hunter.taken() < .2, "only once");
    }
    @Test void beingHitSpoilsTheAmbushAndTimeEndsIt() {
        Fighter foe = arena.foe(0, 2);
        assertTrue(arena.cast("assassin_stealth"));
        arena.hurt(foe, 4); arena.tick(2);
        assertFalse(arena.hub.stealth().hidden(arena.player));
        arena.basic(foe); arena.tick(1);
        assertTrue(foe.taken() < .2);
        assertTrue(arena.cast("assassin_stealth")); arena.tick(81);
        assertFalse(arena.hub.stealth().hidden(arena.player)); arena.tick(AssassinSeries.AFTERGLOW + 1);
        foe.hits.clear(); arena.basic(foe); arena.tick(1);
        assertTrue(foe.taken() < .2, "waiting too long wastes it");
    }
    @Test void theSealAsksForABlowFromEverySide() {
        Fighter foe = arena.foe(0, 5);
        assertTrue(cast("assassin_mark", foe));
        assertEquals(1, standing(), "a double appears at its back"); assertTrue(series.places(arena.player).getFirst().getZ() > 5);
        arena.tick(12);
        assertEquals(1, series.driven(arena.player, foe.body));
        arena.basic(foe); arena.tick(1); arena.basic(foe); arena.tick(20);
        assertEquals(2, series.driven(arena.player, foe.body), "the same side counts once");
        stand(2.5, 5); arena.basic(foe); arena.tick(10);
        assertEquals(3, series.driven(arena.player, foe.body));
        foe.hits.clear();
        stand(-2.5, 5); arena.basic(foe); arena.tick(1 + AssassinVfx.Seal.CLOSE);
        assertEquals(power("assassin_mark") * .6, foe.hits.getLast().k(), EPS); assertEquals(-1, series.driven(arena.player, foe.body));
    }
    @Test void theRushSpendsEveryDoubleAndEndsBehindTheEnemy() {
        Fighter foe = arena.foe(0, 7);
        assertTrue(cast("assassin_rush", foe)); arena.tick(30);
        double alone = foe.taken();
        assertEquals(power("assassin_rush") * AssassinSeries.RUSH_OWN, alone, EPS); assertTrue(arena.hero.at.getZ() > 7.5);
        arena.tick(200);
        leaveAt(6, 7); leaveAt(-6, 7); leaveAt(0, 13); stand(0, 0); foe.hits.clear();
        assertTrue(cast("assassin_rush", foe)); arena.tick(40);
        assertEquals(alone + power("assassin_rush") * AssassinSeries.RUSH_COPY * (2 + BACK), foe.taken(), EPS);
        assertEquals(1, standing(), "only the one where it began"); assertEquals(0, series.places(arena.player).getFirst().getZ(), .01);
    }
    @Test void inSmokeEveryBlowIsABackstab() {
        Fighter foe = arena.foe(0, 6);
        assertTrue(arena.hub.controls().slowed(foe.body) == 0);
        arena.look(0, 15); assertTrue(arena.cast("assassin_smoke")); arena.tick(16);
        assertTrue(arena.hub.controls().slowed(foe.body) > 0); assertTrue(arena.hub.controls().outgoing(foe.body) < 1);
        foe.hits.clear();
        stand(0, 4); arena.basic(foe); arena.tick(1);
        assertEquals(.06 * BACK, foe.taken(), EPS);
        arena.tick(200); foe.hits.clear(); arena.basic(foe); arena.tick(1);
        assertEquals(0, foe.taken(), EPS, "the fog is gone");
    }
    private EntityDamageEvent blow(Fighter from) {
        EntityDamageEvent event = mock(EntityDamageEvent.class); double[] damage = {10};
        when(event.getDamage()).thenAnswer(c -> damage[0]); doAnswer(c -> { damage[0] = c.getArgument(0); return null; }).when(event).setDamage(anyDouble());
        series.mitigate(event, arena.player, from.body, 10);
        return event;
    }
    @Test void theUltimateIsSafeUntilItsOwnerActs() {
        Fighter foe = arena.foe(0, 6);
        assertTrue(cast("assassin_massacre", foe)); arena.tick(20);
        verify(blow(foe)).setCancelled(true);
        assertFalse(cast("assassin_cross", foe), "no other skill of this branch"); assertTrue(arena.hub.stealth().hidden(arena.player));
        arena.tick(AssassinVfx.Massacre.LAST - 18);
        assertFalse(arena.hub.stealth().hidden(arena.player)); assertTrue(arena.hero.at.getZ() > 6.5, "behind the enemy");
        assertEquals(power("assassin_massacre") * .45 * BACK, foe.hits.getLast().k(), EPS);
        assertTrue(foe.taken() > power("assassin_massacre") && foe.taken() < power("assassin_massacre") * 1.6);
        verify(blow(foe), never()).setCancelled(true);
        arena.tick(100); stand(0, 4);
        assertTrue(cast("assassin_massacre", foe)); arena.tick(10); arena.basic(foe); arena.tick(1);
        verify(blow(foe), never()).setCancelled(true);
    }
    @Test void halfAStepAheadWorksForOneBlow() {
        Fighter foe = arena.foe(0, 6);
        assertEquals(10, blow(foe).getDamage(), EPS);
        assertTrue(cast("assassin_step", foe));
        assertEquals(2, blow(foe).getDamage(), EPS); assertEquals(10, blow(foe).getDamage(), EPS);
    }
    @Test void doublesServeOnlyTheirOwnerAndLeaveWithThem() {
        Fighter friend = arena.friend(3, 0), foe = arena.foe(0, 5);
        Player other = (Player) friend.body;
        for (String id : arena.tree.talents().keySet()) arena.talents.getPlayerTalents(other).setTalentLevel(id, 3);
        friend.at.setYaw(-90);
        assertTrue(arena.hub.cast(other, arena.tree.talent("assassin_cross"), 3));
        friend.at = new Location(arena.world, 12, Arena.FLOOR, 0);
        leaveAt(0, 9); stand(0, 0); foe.hits.clear();
        assertEquals(1, standing()); assertEquals(1, series.standing(other));
        arena.basic(foe); arena.tick(8);
        assertEquals(1, foe.hits.size()); assertTrue(friend.hits.isEmpty());
        arena.hub.cancel(arena.player); arena.tick(2);
        assertEquals(0, standing()); assertEquals(1, series.standing(other));
        foe.hits.clear(); arena.kill(foe); arena.tick(2);
        assertEquals(1, standing(), "a kill leaves a double where the enemy fell");
    }
}
