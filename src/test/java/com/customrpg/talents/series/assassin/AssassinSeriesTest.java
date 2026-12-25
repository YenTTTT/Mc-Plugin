package com.customrpg.talents.series.assassin;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.*;

import java.util.*;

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
        arena.without("assassin_cross_caltrops");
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

    private static final String TEN = "assassin_tensteps";
    private double cut(double health) { return power(TEN) * AssassinSeries.worth(health) * BACK; }
    private void next(Fighter target) { arena.lookAt(target); assertTrue(arena.again(TEN)); arena.tick(6); }
    private Fighter weak(double x, double z) { return arena.foe(x, z).health(1); }

    @Test void theFirstCutComesWithTheCastAndLandsBehindTheEnemy() {
        Fighter foe = arena.foe(0, 8);
        assertTrue(cast(TEN, foe)); arena.tick(AssassinVfx.Stroke.HIT);
        assertTrue(arena.hero.at.getZ() > 8.5); assertEquals(cut(1), foe.taken(), 1e-3); assertEquals(foe.taken(), foe.taken(com.customrpg.balance.DamagePool.ULTIMATE), EPS);
        assertEquals(0, series.places(arena.player).getFirst().getZ(), .01, "a double where the hero stood");
        assertTrue(Math.abs(Math.abs(arena.hero.at.getYaw()) - 180) < 1, "the view turns to the enemy");
        assertTrue(series.gauge(arena.player).contains("2 刀"));
    }
    @Test void threeCutsOnALoneBossAreWorthMoreTheWeakerItIs() {
        double[] health = {1, .5, 0}, least = {.6, .75, 1.2}, most = {.8, 1, 1.6};
        for (int i = 0; i < 3; i++) {
            Arena own = Arena.of(TalentBranch.ASSASSIN);
            Fighter boss = own.monster(Warden.class, EntityType.WARDEN, 0, 6); boss.health = Math.max(5000, boss.maxHealth * health[i]);
            own.lookAt(boss); assertTrue(own.cast(TEN)); own.tick(6);
            for (int press = 0; press < 2; press++) { double x = own.hero.at.getX(); own.lookAt(boss); assertTrue(own.again(TEN)); assertTrue(Math.abs(own.hero.at.getX() - x) > .7, "it changes shoulders"); own.tick(6); }
            own.tick(12); assertFalse(own.open(TEN)); own.tick(120);
            double share = boss.taken() / power(TEN);
            assertEquals(3, boss.hits.size()); assertTrue(share > least[i] && share < most[i], health[i] + ": " + share);
        }
    }
    @Test void killsGiveCutsBackButNeverMoreThanEight() {
        List<Fighter> crowd = new ArrayList<>();
        for (int i = 0; i < 12; i++) crowd.add(weak(i % 4 * 3 - 4.5, 5 + i / 4 * 3));
        assertTrue(cast(TEN, crowd.getFirst())); arena.tick(6);
        for (int i = 1; i < 12 && arena.open(TEN); i++) if (!crowd.get(i).dead()) next(crowd.get(i));
        assertEquals(8, crowd.stream().filter(Fighter::dead).count());
        assertTrue(standing() <= 4, "no more doubles than the series allows");
        arena.tick(20); assertFalse(arena.open(TEN));
    }
    @Test void aKillGivesTimeBackAndTimeEndsIt() {
        Fighter foe = weak(0, 6); arena.foe(0, 14);
        assertTrue(cast(TEN, foe)); arena.tick(60);
        assertTrue(series.gauge(arena.player).startsWith("§c十步 §f3 刀"));
        arena.tick(59); assertTrue(series.gauge(arena.player).startsWith("§c十步"), "never more than six seconds in hand, counted from the kill");
        arena.tick(4); assertTrue(series.gauge(arena.player).startsWith("§7分身"));
        arena.tick(12); assertFalse(arena.open(TEN));
    }
    @Test void hastyPressesAndPressesAtNobodyCostNothing() {
        Fighter foe = arena.foe(0, 6);
        assertTrue(cast(TEN, foe)); arena.messages.clear();
        for (int i = 0; i < 4; i++) { arena.tick(1); assertTrue(arena.again(TEN)); }
        assertEquals(1, foe.hits.size()); assertTrue(arena.messages.isEmpty()); assertTrue(arena.open(TEN));
        foe.removed = true; arena.tick(6); arena.messages.clear();
        Location before = arena.hero.at.clone();
        assertTrue(arena.again(TEN)); assertEquals(1, arena.messages.size()); assertEquals(before.toVector(), arena.hero.at.toVector());
        assertTrue(arena.open(TEN)); assertTrue(series.gauge(arena.player).contains("2 刀"));
    }
    @Test void theCrosshairChoosesAndOtherwiseTheNearestNotCutLast() {
        Fighter left = arena.foe(6, 6), right = arena.foe(-6, 6);
        assertTrue(cast(TEN, left)); arena.tick(6);
        // Looking away from both: the nearest one is the one just cut, so the other is next.
        arena.look(-90, 0);
        assertTrue(arena.again(TEN)); arena.tick(6);
        assertEquals(1, right.hits.size()); assertEquals(1, left.hits.size());
        next(right);
        assertEquals(2, right.hits.size(), "but whoever wants to may stay on one");
    }
    @Test void withoutRoomBehindItLandsBesideAndNeverInAWall() {
        Fighter foe = arena.foe(0, 8);
        arena.wall(-6, 8.35, 6, 9.5, 5);
        assertTrue(cast(TEN, foe)); arena.tick(3);
        assertTrue(arena.hero.at.getZ() < 8.35 && arena.hero.at.distance(foe.at) < 2.2); assertEquals(1, foe.hits.size());
        Arena tight = Arena.of(TalentBranch.ASSASSIN);
        Fighter jailed = tight.foe(0, 8);
        tight.wall(-4, 5.8, -.35, 11, 5); tight.wall(.35, 5.8, 4, 11, 5); tight.wall(-4, 8.35, 4, 11, 5); tight.wall(-4, 5.8, 4, 7.6, 1);
        tight.lookAt(jailed);
        assertFalse(tight.cast(TEN)); assertEquals(0, tight.hero.at.getZ(), EPS); assertTrue(jailed.hits.isEmpty()); assertFalse(tight.open(TEN));
    }
    @Test void aCutTakesSixtyPercentOffForASecond() {
        Fighter foe = arena.foe(0, 6);
        arena.talents.getPlayerTalents(arena.player).setTalentLevel("assassin_feint", 0);
        assertTrue(cast(TEN, foe)); arena.tick(2);
        assertEquals(4, blow(foe).getDamage(), EPS); assertEquals(4, blow(foe).getDamage(), EPS);
        arena.tick(20); assertEquals(10, blow(foe).getDamage(), EPS);
    }
    @Test void aCutFromHidingIsTheAmbushAndEndsTheHiding() {
        Fighter foe = arena.foe(0, 6);
        assertTrue(cast(TEN, foe)); arena.tick(6); foe.hits.clear();
        assertTrue(arena.cast("assassin_stealth")); assertTrue(arena.hub.stealth().hidden(arena.player));
        next(foe);
        assertFalse(arena.hub.stealth().hidden(arena.player));
        assertEquals(cut(1) + power("assassin_stealth") * BACK, foe.taken(), 1e-3);
        foe.hits.clear(); next(foe);
        assertEquals(cut(1), foe.taken(), 1e-3, "only once");
    }
    @Test void nothingHangsInFrontOfTheEyesHoweverFastItGoes() {
        Fighter boss = arena.foe(0, 6); boss.health = boss.maxHealth * .05;
        arena.keepFrames = true;
        assertTrue(cast(TEN, boss));
        for (int i = 1; i < 40; i++) {
            arena.tick(1);
            var eye = arena.hero.at.toVector().setY(Arena.FLOOR + 1.62); var look = arena.hero.at.getDirection();
            for (var body : arena.frames.getLast().bodies()) {
                var to = new org.bukkit.util.Vector(body.at().x(), body.at().y(), body.at().z()).subtract(eye);
                assertFalse(to.length() < .75 && to.dot(look) > .1 && to.getY() > -.5, "tick " + i + ": " + to);
            }
            if (i % 6 == 0 && arena.open(TEN)) { arena.lookAt(boss); arena.again(TEN); }
        }
        assertEquals(3, boss.hits.size());
    }
    @Test void aKillAmongTheTenStepsLeavesItsDoubleOnlyWhereThereIsRoom() {
        Fighter foe = weak(0, 6);
        assertTrue(cast(TEN, foe)); arena.tick(6);
        assertEquals(1, standing(), "the body falls first");
        arena.tick(20); assertEquals(2, standing());
    }
    @Test void cancellingEndsEverythingAndTwoPlayersCountForThemselves() {
        Fighter friend = arena.friend(3, 0), foe = arena.foe(0, 7);
        Player other = (Player) friend.body;
        for (String id : arena.tree.talents().keySet()) arena.talents.getPlayerTalents(other).setTalentLevel(id, 3);
        assertTrue(cast(TEN, foe));
        assertTrue(arena.hub.cast(other, arena.tree.talent(TEN), 1)); arena.tick(6); next(foe);
        assertTrue(series.gauge(arena.player).contains("1 刀")); assertTrue(series.gauge(other).contains("2 刀"));
        int hits = foe.hits.size();
        arena.lookAt(foe); assertTrue(arena.again(TEN)); arena.hub.cancel(arena.player); arena.tick(10);
        assertEquals(hits, foe.hits.size(), "the blow under way dies with the cast"); assertFalse(arena.open(TEN)); assertNull(series.gauge(arena.player));
        assertEquals(10, blow(foe).getDamage(), EPS);
        assertTrue(series.gauge(other).contains("2 刀")); assertTrue(friend.hits.isEmpty()); assertTrue(arena.hero.hits.isEmpty());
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

    // ---- poison

    private static final String VENOM = "assassin_venom", DECOY = "assassin_decoy", PACK = "assassin_pack";
    private int doses(Fighter foe) { return series.doses(arena.player, foe.body); }
    private double poison(Fighter foe) { return foe.taken(com.customrpg.balance.DamagePool.DOT); }

    @Test void wetBladesLeaveDosesThatEatForFourSeconds() {
        Fighter foe = arena.foe(0, 2.5);
        arena.basic(foe); arena.tick(1); assertEquals(0, doses(foe), "dry blades leave nothing");
        assertTrue(arena.cast(VENOM)); arena.tick(1);
        arena.basic(foe); arena.tick(1); assertEquals(1, doses(foe));
        arena.tick(90); assertEquals(0, doses(foe)); assertEquals(power(VENOM) * Venom.DOSE, poison(foe), EPS, "one dose to the end");
        assertTrue(arena.cast(VENOM)); arena.basics(foe, 9); assertEquals(Venom.MOST, doses(foe), "five and no more");
        arena.tick(160); assertEquals(0, doses(foe));
        arena.basic(foe); arena.tick(1); assertEquals(0, doses(foe), "the blades have run dry");
    }
    @Test void doublesPoisonTooAndABackstabBurstsFiveDosesOnce() {
        Fighter foe = arena.foe(0, 3), near = arena.foe(2.5, 4), far = arena.foe(0, 12);
        assertTrue(arena.cast(VENOM)); arena.basics(foe, 4); assertEquals(4, doses(foe));
        stand(0, 4.5); arena.basic(foe); arena.tick(1);
        assertEquals(5, doses(foe), "the stab that brings the fifth dose does not burst it");
        double before = poison(foe); arena.tick(9); arena.basic(foe); arena.tick(1);
        assertTrue(poison(foe) - before > power(VENOM) * Venom.DOSE * Venom.MOST * .7, "what was still to come is paid at once");
        assertEquals(1, doses(foe), "only the dose of the bursting blow is left");
        arena.tick(VenomVfx.Burst.FLIGHT); assertEquals(2, doses(near)); assertEquals(0, doses(far));
        arena.tick(200); leaveAt(5, 3); stand(0, 0); foe.hits.clear();
        assertTrue(arena.cast(VENOM)); arena.lookAt(foe); assertTrue(arena.cast("assassin_cross")); arena.tick(14);
        assertEquals(1, doses(foe), "the blade of the double was wet");
    }
    /** One enemy, hit twice a second from the front or from behind, with doubles around. */
    private double venomous(boolean behind) {
        Arena own = Arena.of(TalentBranch.ASSASSIN); 
        Fighter boss = own.monster(Warden.class, EntityType.WARDEN, 0, 3);
        if (behind) for (double x : new double[]{5, -5}) { own.hero.at = new Location(own.world, x, Arena.FLOOR, 5); own.tick(1); own.look(x > 0 ? -90 : 90, -60); own.cast("assassin_cross"); own.tick(16); }
        own.hero.at = new Location(own.world, 0, Arena.FLOOR, behind ? 5 : 1); own.tick(1); own.lookAt(boss);
        boss.hits.clear(); assertTrue(own.cast(VENOM));
        for (int i = 0; i < 300; i++) { if (i % 10 == 5) own.basic(boss); own.tick(1); }
        return boss.taken(com.customrpg.balance.DamagePool.DOT) / own.tree.talent(VENOM).power(3);
    }
    @Test void poisonIsWorthItsPowerAndBackstabsMakeItBetter() {
        double front = venomous(false), back = venomous(true);
        assertTrue(front > .6 && front < 1.1, "front " + front); assertTrue(back > front * 1.1 && back < 1.6, "back " + back);
    }
    @Test void poisonAmongFiveDoesNotFeedItself() {
        List<Fighter> crowd = new ArrayList<>();
        for (int i = 0; i < 5; i++) crowd.add(arena.foe(Math.sin(i * 1.26) * 1.6, 5 + Math.cos(i * 1.26) * 1.6));
        arena.look(0, 15); assertTrue(arena.cast("assassin_smoke")); arena.tick(12);
        crowd.forEach(f -> f.hits.clear());
        assertTrue(arena.cast(VENOM)); stand(0, 2.4);
        for (int i = 0; i < 400; i++) {
            if (i % 10 == 0) arena.basic(crowd.get(i / 10 % 5));
            if (i % 40 == 10) { arena.look(0, 0); arena.cast("assassin_flurry"); }
            if (i % 100 == 99) { arena.look(0, 15); arena.cast("assassin_smoke"); }
            arena.tick(1);
            if (i > 160 + VenomVfx.Burst.FLIGHT + Venom.EATS) for (Fighter one : crowd) assertEquals(0, doses(one), "tick " + i);
        }
        double most = crowd.stream().mapToDouble(this::poison).max().orElseThrow() / power(VENOM);
        assertTrue(most < 1.6, "" + most);
    }

    // ---- the straw man

    @Test void theBlowHitsStrawAndItsOwnerStandsBehindTheAttacker() {
        Fighter boss = arena.foe(0, 6); boss.boss = true;
        arena.lookAt(boss); assertTrue(arena.cast(DECOY)); arena.tick(10);
        assertEquals("§e草人", series.gauge(arena.player));
        arena.without("assassin_feint"); assertEquals(0, blow(boss).getDamage(), EPS);
        arena.tick(2);
        assertTrue(arena.hero.at.getZ() > 6.5, "behind him"); assertTrue(Math.abs(Math.abs(arena.hero.at.getYaw()) - 180) < 1);
        arena.tick(14); assertEquals(1, standing()); assertEquals(0, series.places(arena.player).getFirst().getZ(), .01, "a double where the blow fell");
        arena.hurt(boss, 1); boss.hits.clear(); arena.tick(16);
        arena.basic(boss); arena.tick(1);
        assertEquals((.06 + power(DECOY)) * BACK, boss.hits.stream().filter(h -> h.tick() == arena.now()).mapToDouble(Hit::k).sum(), EPS, "an ambush, also after being hurt");
        assertEquals(10, blow(boss).getDamage(), EPS, "one blow only");
    }
    @Test void withoutRoomOrFromAfarOnlyTheBlowIsLost() {
        Fighter archer = arena.foe(0, 20);
        assertTrue(arena.cast(DECOY)); arena.tick(5);
        assertEquals(0, blow(archer).getDamage(), EPS); arena.tick(3);
        assertEquals(0, arena.hero.at.getZ(), EPS); assertEquals(0, standing());
        assertEquals(10, blow(archer).getDamage(), EPS, "used up");
        Fighter jailed = arena.foe(0, 8);
        arena.wall(-4, 5.8, -.35, 11, 5); arena.wall(.35, 5.8, 4, 11, 5); arena.wall(-4, 8.35, 4, 11, 5);
        assertTrue(arena.cast(DECOY)); arena.tick(5);
        assertEquals(0, blow(jailed).getDamage(), EPS); arena.tick(3); assertEquals(0, arena.hero.at.getZ(), EPS);
        arena.tick(60); jailed.hits.clear(); stand(0, 6.5); arena.basic(jailed); arena.tick(1); assertTrue(jailed.taken() < .2, "no ambush either");
    }
    @Test void anUnusedStrawManHoldsMonstersUntilTheyAreStruck() {
        Fighter one = arena.foe(4, 6), two = arena.foe(-4, 6), boss = arena.foe(0, 9); boss.boss = true;
        for (Fighter each : List.of(one, two, boss)) ((Mob) each.body).setTarget(arena.player);
        arena.look(180, 0); assertTrue(arena.cast(DECOY)); arena.tick(33);
        assertNull(series.gauge(arena.player));
        assertNull(((Mob) one.body).getTarget()); assertEquals(arena.player, ((Mob) boss.body).getTarget(), "a boss is not fooled");
        assertTrue(arena.hub.overlooked(one.body, arena.player)); assertFalse(arena.hub.overlooked(boss.body, arena.player));
        stand(8, -6); arena.tick(30);
        assertTrue(one.at.distance(new Location(arena.world, 0, Arena.FLOOR, Straw.BEHIND)) < 3.5, "it goes for the straw: " + one.at);
        ((Mob) two.body).setTarget(arena.player); arena.tick(1); assertFalse(arena.hub.overlooked(two.body, arena.player), "who was struck knows better");
        arena.tick(60);
        assertFalse(arena.hub.overlooked(one.body, arena.player)); assertEquals(arena.player, ((Mob) one.body).getTarget(), "and then it remembers"); assertEquals(0, arena.recorder.models());
    }

    // ---- the pack

    @Test void doublesRunOverTheGroundEachToItsOwnEnemyAndStabItsBack() {
        Fighter left = arena.foe(5, 8), right = arena.foe(-5, 8);
        leaveAt(4, 0); leaveAt(-4, 0); stand(0, -2);
        for (Fighter foe : List.of(left, right)) foe.hits.clear();
        assertTrue(arena.cast(PACK));
        List<Location> before = series.places(arena.player);
        for (int i = 0; i < 70; i++) {
            arena.tick(1);
            List<Location> now = series.places(arena.player);
            for (int d = 0; d < 2; d++) assertTrue(now.get(d).distance(before.get(d)) < Pack.SPEED + .05, "they run, they do not jump");
            before = now;
        }
        arena.tick(10);
        for (Fighter foe : List.of(left, right)) {
            assertTrue(foe.hits.size() >= 3, "" + foe.hits.size());
            double k = power(PACK) * (AssassinSeries.PACK_FIRST + AssassinSeries.PACK_EACH) / 5 * BACK;
            assertEquals(k * foe.hits.size(), foe.taken(), EPS, "every one from behind");
            assertTrue(series.places(arena.player).stream().anyMatch(at -> at.distance(foe.at) < 2 && AssassinSeries.behind(foe.body, at)), "and there they stay");
        }
        // From there everything else works as ever.
        assertEquals(2, standing()); right.removed = true; left.hits.clear();
        arena.lookAt(left); assertTrue(arena.cast("assassin_cross")); arena.tick(12); assertTrue(left.hits.size() >= 2);
        left.hits.clear(); arena.lookAt(left); assertTrue(arena.cast("assassin_rush")); arena.tick(40); assertTrue(left.hits.size() >= 2); assertEquals(1, standing());
    }
    @Test void severalOnOneBossAreWorthThePower() {
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, 8);
        assertTrue(arena.cast(PACK)); assertEquals(1, standing(), "one steps out of its owner"); arena.tick(90);
        double alone = boss.taken() / power(PACK);
        arena.tick(300); for (int i = 0; i < 4; i++) leaveAt(i < 2 ? 5 : -5, i % 2 * 5); stand(0, 0); boss.hits.clear();
        assertTrue(arena.cast(PACK)); arena.tick(90);
        double four = boss.taken() / power(PACK);
        assertTrue(alone > .5 && four > alone * 1.4 && four < 1.6, alone + " " + four);
    }
    @Test void theNextOneIsHuntedWhenOneFallsAndSwappingWorksOnTheRun() {
        Fighter first = arena.foe(0, 5).health(5), second = arena.foe(6, 9);
        assertTrue(arena.cast(PACK)); arena.tick(60);
        assertTrue(first.dead()); assertFalse(second.hits.isEmpty(), "it went on");
        arena.tick(30); Location there = series.places(arena.player).stream().filter(at -> at.distance(second.at) < 2.2).findFirst().orElseThrow();
        second.removed = true;
        var d = there.clone().add(0, 1.2, 0).toVector().subtract(arena.player.getEyeLocation().toVector());
        arena.look(Math.toDegrees(Math.atan2(-d.getX(), d.getZ())), -Math.toDegrees(Math.atan2(d.getY(), Math.hypot(d.getX(), d.getZ()))));
        assertTrue(arena.cast("assassin_step")); assertTrue(arena.hero.at.distance(there) < .2);
    }
    @Test void theyGoRoundAWallAndNotThroughIt() {
        Fighter foe = arena.foe(0, 9);
        arena.wall(-2, 4, 2, 5, 1);
        assertTrue(arena.cast(PACK));
        for (int i = 0; i < 74; i++) {
            arena.tick(1); Location at = series.places(arena.player).getFirst();
            assertFalse(at.getX() > -1.9 && at.getX() < 1.9 && at.getZ() > 4.1 && at.getZ() < 4.9 && at.getY() < Arena.FLOOR + .9, "inside the wall at tick " + i);
        }
        assertFalse(foe.hits.isEmpty());
    }

    // ---- variants

    @Test void caltropsPrickThreeTimesAndSlow() {
        Fighter foe = arena.foe(0, 7);
        assertTrue(cast("assassin_cross", foe)); arena.tick(16 + Caltrops.FALL);
        assertTrue(arena.hub.controls().slowed(foe.body) > .25); arena.tick(110);
        assertEquals(3, foe.hits.stream().filter(h -> Math.abs(h.k() - power("assassin_cross") * AssassinSeries.PRICK) < EPS).count());
        assertEquals(0, arena.hub.controls().slowed(foe.body), EPS);
    }
    @Test void litSmokeStunsPaysTheRestAndIsGone() {
        Fighter foe = arena.foe(0, 7); Arena watched = arena.twin(); Fighter other = watched.foe(0, 7);
        for (Arena one : List.of(arena, watched)) { one.look(0, 12); assertTrue(one.cast("assassin_smoke")); one.tick(50); }
        assertTrue(arena.again("assassin_smoke")); arena.tick(AssassinVfx.Smoke.FUSE + 1);
        assertTrue(arena.hub.controls().stunned(foe.body)); double paid = foe.taken();
        watched.tick(120); assertEquals(other.taken(), paid, .02, "neither more nor less than watching would have given");
        arena.tick(60); assertEquals(paid, foe.taken(), EPS); assertEquals(0, arena.hub.controls().slowed(foe.body), EPS); assertFalse(arena.open("assassin_smoke"));
    }
    @Test void backstabsKeepTheFlurryGoingAndDistanceIsNoExcuse() {
        Fighter foe = arena.foe(0, 3);
        assertTrue(cast("assassin_flurry", foe)); arena.tick(40); assertEquals(8, foe.hits.size(), "from the front nothing is added");
        stand(0, 5); foe.hits.clear(); arena.lookAt(foe); assertTrue(arena.cast("assassin_flurry")); arena.tick(40);
        assertEquals(11, foe.hits.size()); assertTrue(foe.taken() < power("assassin_flurry") * 1.5, "" + foe.taken() / power("assassin_flurry"));
        stand(0, -3.5); foe.hits.clear(); assertTrue(cast("assassin_flurry", foe)); arena.tick(40); assertEquals(8, foe.hits.size()); assertTrue(arena.hero.at.getZ() > 0);
        arena.without("assassin_flurry_more"); stand(0, -3.5); arena.lookAt(foe); assertFalse(arena.cast("assassin_flurry"));
    }
    @Test void twoAssassinsKeepTheirPoisonAndStrawApart() {
        Fighter friend = arena.friend(3, 0), foe = arena.foe(0, 3); Player other = (Player) friend.body;
        for (String id : arena.tree.talents().keySet()) arena.talents.getPlayerTalents(other).setTalentLevel(id, 1);
        assertTrue(arena.cast(VENOM)); arena.basic(friend, foe); arena.tick(1); assertEquals(0, doses(foe)); assertEquals(0, series.doses(other, foe.body));
        arena.basic(foe); arena.tick(1); assertEquals(1, doses(foe)); assertEquals(0, series.doses(other, foe.body));
        assertTrue(arena.hub.cast(other, arena.tree.talent(DECOY), 1)); arena.tick(3);
        assertEquals(10, blow(foe).getDamage(), EPS, "a friend's straw man is not mine");
        arena.hub.cancel(arena.player); arena.tick(1); assertEquals(0, doses(foe)); assertEquals("§e草人", series.gauge(other));
    }

    // ---- what the straw man is no use against

    @Test void burnsAndBlowsAlreadyDodgedDoNotCutTheStraw() {
        Fighter foe = arena.foe(0, 6);
        arena.lookAt(foe); assertTrue(arena.cast(DECOY)); arena.tick(5);
        EntityDamageEvent burn = mock(EntityDamageEvent.class); when(burn.getDamage()).thenReturn(2.0); when(burn.getCause()).thenReturn(EntityDamageEvent.DamageCause.FIRE_TICK);
        series.mitigate(burn, arena.player, foe.body, 2); verify(burn, never()).setCancelled(true);
        EntityDamageEvent dodged = mock(EntityDamageEvent.class); when(dodged.isCancelled()).thenReturn(true);
        series.mitigate(dodged, arena.player, foe.body, 0); arena.tick(2);
        assertEquals("§e草人", series.gauge(arena.player), "still waiting for a real blow"); assertEquals(0, arena.hero.at.getZ(), EPS);
        assertEquals(0, blow(foe).getDamage(), EPS); arena.tick(2); assertTrue(arena.hero.at.getZ() > 6.5);
    }
    @Test void nobodySlipsThroughAWallBehindWhoeverStruck() {
        Fighter foe = arena.foe(0, 6);
        arena.wall(-9, 3, 9, 4, 5);
        assertTrue(arena.cast(DECOY)); arena.tick(5);
        assertEquals(0, blow(foe).getDamage(), EPS); arena.tick(3);
        assertEquals(0, arena.hero.at.getZ(), EPS); assertEquals(0, standing());
    }
    @Test void withAWallAtTheBackTheStrawManStaysInTheSameRoom() {
        arena.wall(-9, -1, 9, -.5, 5);
        arena.look(0, 0); assertTrue(arena.cast(DECOY)); arena.tick(33);
        assertTrue(series.straw(arena.player).getZ() > -.5, "" + series.straw(arena.player));
    }
    @Test void doublesDoNotStabThroughAWall() {
        Fighter foe = arena.foe(0, 9);
        assertTrue(cast(PACK, foe)); arena.tick(2);
        // Doors fall shut on all sides of him before his hunter arrives.
        for (double[] w : new double[][]{{-1, 7.9, 1, 8.3}, {-1, 9.7, 1, 10.1}, {-1, 7.9, -.7, 10.1}, {.7, 7.9, 1, 10.1}}) arena.wall(w[0], w[1], w[2], w[3], 3);
        arena.tick(90); assertTrue(foe.hits.isEmpty(), foe.hits.size() + " stabs through the wall");
    }
}
