package com.customrpg.items.weapon.art;

import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.junit.jupiter.api.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** When, where and whether to press again: what the texts of the later elite weapons promise about it. */
class CaptainArtsTest {
    private final ArtStage stage = new ArtStage();
    private final Arena arena = stage.arena;
    private Fighter foe(double x, double z) { return arena.foe(x, z).health(1e6); }
    private Fighter boss(double x, double z) { Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, x, z).health(1e6); boss.boss = true; return boss; }
    private double power(String id) { return stage.weapon(id).art().skill().power(1); }
    private double again(String id) { return stage.weapon(id).art().again().power(1); }
    private void perform(String id, int ticks) { assertTrue(stage.perform(id), () -> "" + arena.messages); arena.tick(ticks); }
    private void press(String id, int ticks) { assertTrue(stage.again(id), "something is offered"); arena.tick(ticks); }
    @AfterEach void nothingBreaksOrStays() {
        arena.tick(200); assertEquals(List.of(), arena.faults); assertEquals(List.of(), arena.recorder.failures); assertEquals(List.of(), arena.onStage()); assertEquals(List.of(), arena.hero.changed());
    }

    // ---- siege crossbow

    @Test void theLogComesBackToWhereTheHolderStandsNow() {
        Fighter hit = foe(0, 8), aside = foe(6, 9); arena.look(0, 0); perform("siege_crossbow", 20);
        assertEquals(0, aside.taken()); arena.hero.at.setX(12); double far = hit.at.getZ(); press("siege_crossbow", 30);
        assertTrue(aside.taken() > 0, "it now stands between the log and the holder"); assertEquals(power("siege_crossbow"), hit.taken(), 1e-9, "this one no longer does; he was at " + far);
    }
    @Test void theLogDragsThemAlongButNoBoss() {
        Fighter hit = foe(0, 14); arena.look(0, 0); perform("siege_crossbow", 20); press("siege_crossbow", 30);
        assertTrue(hit.at.distance(arena.hero.at) < 6, "he lies before the holder: " + hit.at.getZ()); assertEquals(power("siege_crossbow") + again("siege_crossbow"), hit.taken(), 1e-9);
        ArtStage other = new ArtStage(); Fighter boss = other.arena.monster(Warden.class, EntityType.WARDEN, 0, 14).health(1e6); boss.boss = true; other.arena.look(0, 0);
        other.perform("siege_crossbow"); other.arena.tick(20); assertTrue(other.again("siege_crossbow")); other.arena.tick(30); assertTrue(boss.at.getZ() > 10, "a boss stays: " + boss.at.getZ()); assertEquals(1.65, boss.taken(), 1e-9);
    }
    /** After a left click into the air the client says nothing about the next one for ten ticks. */
    @Test void theRopeHoldsLongEnoughForABow() {
        arena.look(0, 0); assertTrue(stage.perform("siege_crossbow")); int open = 0;
        for (int i = 0; i < 160; i++) { arena.tick(1); if (stage.open("siege_crossbow")) open++; }
        assertTrue(open >= 60, "open for " + open);
    }

    // ---- mane claw

    @Test void theFlipLeadsAwayFromTheEnemyAndEndsTheLeaps() {
        Fighter foe = foe(0, 3); arena.lookAt(foe); perform("mane_claw", 7); double near = foe.at.distance(arena.hero.at);
        press("mane_claw", 5); Fighter wolf = foe(0, -20); assertEquals(75, arena.blow(wolf, 100), 1e-6, "a quarter less in the air"); arena.tick(25);
        assertTrue(foe.at.distance(arena.hero.at) > near + 3, "far away: " + foe.at.distance(arena.hero.at)); assertEquals(.3 * power("mane_claw") + again("mane_claw"), foe.taken(), 1e-9, "one leap and the kick");
        assertEquals(100, arena.blow(wolf, 100), 1e-6, "not any more on the ground");
    }
    @Test void theFlipNeverLeadsThroughAWall() {
        Fighter foe = foe(0, 2.5); arena.wall(-5, -1.5, 5, -1, 4); arena.lookAt(foe); perform("mane_claw", 30); press("mane_claw", 30);
        assertTrue(arena.hero.at.getZ() > -1, "" + arena.hero.at); assertFalse(arena.hero.buried());
    }

    // ---- scorch maul

    @Test void whoStandsOnTheSlabGoesUnderIt() {
        Fighter on = foe(0, 2), beyond = foe(1, 5), beside = foe(3.5, 2.5), far = foe(0, 9); arena.look(0, 0); perform("scorch_maul", 20);
        assertEquals(power("scorch_maul"), on.taken(), 1e-9); assertTrue(on.at.getZ() > 3, "turned over with it: " + on.at.getZ()); assertEquals(.6 * power("scorch_maul"), beyond.taken(), 1e-9); assertEquals(0, beside.taken()); assertEquals(0, far.taken());
        assertTrue(arena.hub.controls().held(on.body));
    }
    @Test void theFireLaunchesWhoeverStandsOnTheHoleRightThen() {
        arena.look(0, 0); perform("scorch_maul", 40); Fighter on = foe(0, 2.3), beside = foe(2.6, 2.3); press("scorch_maul", 6);
        assertTrue(on.at.getY() > Arena.FLOOR + .3, "up he goes"); assertEquals(Arena.FLOOR, beside.at.getY(), .05); arena.tick(80);
        assertTrue(beside.taken() > 0, "the ground around burns too"); assertTrue(on.taken() <= again("scorch_maul") + 1e-9);
    }

    // ---- crucible ladle

    @Test void knockingTooEarlyLosesTheHeat() {
        double[] taken = new double[2];
        for (int i = 0; i < 2; i++) {
            ArtStage stage = new ArtStage(); Fighter foe = stage.arena.foe(0, 3).health(1e6); stage.arena.lookAt(foe); stage.perform("crucible_ladle"); stage.arena.tick(i == 0 ? 24 : 75);
            assertTrue(stage.again("crucible_ladle")); stage.arena.tick(100); taken[i] = foe.taken();
        }
        assertEquals(power("crucible_ladle") + again("crucible_ladle"), taken[1], 1e-9, "all of it"); assertTrue(taken[0] < taken[1] - .2, taken[0] + " is less than " + taken[1]);
    }
    @Test void theShardsHitThoseWithoutGold() {
        Fighter gold = foe(0, 3); arena.lookAt(gold); perform("crucible_ladle", 70); Fighter near = foe(1.5, 4), far = foe(0, 9); press("crucible_ladle", 10);
        assertTrue(near.taken() > 0 && near.taken() < again("crucible_ladle")); assertEquals(0, far.taken());
    }
    @Test void withoutGoldOnAnybodyThereIsNothingToKnockOff() { arena.look(0, 0); perform("crucible_ladle", 40); assertFalse(stage.open("crucible_ladle")); }

    // ---- tax sword

    @Test void theOneTheHolderLooksAtHasToPayToo() {
        Fighter debtor = foe(0, 5), near = foe(1.5, 5), chosen = foe(-5, 6); arena.lookAt(debtor); perform("tax_sword", 30); arena.lookAt(chosen); press("tax_sword", 8);
        assertEquals(power("tax_sword"), debtor.taken(), 1e-9, "his own bill, at once"); assertEquals(again("tax_sword"), chosen.taken(), 1e-9); assertEquals(0, near.taken());
        arena.tick(100); assertEquals(power("tax_sword"), debtor.taken(), 1e-9, "nobody pays twice");
    }
    @Test void waitingMakesTheBillGrowForBoth() {
        Fighter debtor = foe(0, 5), other = foe(2, 5); arena.lookAt(debtor); perform("tax_sword", 10); arena.strike(debtor); arena.strike(debtor); arena.tick(20); press("tax_sword", 8);
        assertEquals(power("tax_sword") + .1, debtor.taken(), 1e-9); assertEquals(again("tax_sword") + .1, other.taken(), 1e-9);
    }
    @Test void aloneHeAnswersForHimself() {
        Fighter boss = boss(0, 5); arena.lookAt(boss); perform("tax_sword", 30); press("tax_sword", 8); assertEquals(power("tax_sword") + again("tax_sword"), boss.taken(), 1e-9);
    }
    @Test void theGuarantorPaysForTheDead() {
        Fighter debtor = foe(0, 5), other = foe(2, 5); arena.lookAt(debtor); perform("tax_sword", 20); arena.kill(debtor); arena.tick(2);
        press("tax_sword", 8); assertTrue(other.taken() >= again("tax_sword") - 1e-9);
    }

    // ---- colonel sabre

    @Test void theyTurnRoundWhereTheyAre() {
        Fighter far = foe(0, 11); arena.look(0, 0); perform("colonel_sabre", 7); press("colonel_sabre", 40); assertEquals(0, far.taken(), "they never got there"); arena.kill(far);
        Fighter late = foe(0, 5); assertTrue(stage.perform("colonel_sabre")); arena.tick(30); double first = late.taken(), z = late.at.getZ(); press("colonel_sabre", 40);
        assertEquals(first + again("colonel_sabre"), late.taken(), 1e-9); assertTrue(late.at.getZ() < z, "and he is thrown toward the holder");
    }
    @Test void theyCatchWhoWalkedInBehindThem() { arena.look(0, 0); perform("colonel_sabre", 25); Fighter late = foe(0, 5); press("colonel_sabre", 40); assertEquals(again("colonel_sabre"), late.taken(), 1e-9); }

    // ---- usher scepter

    @Test void theChairGoesWhereTheHolderLooksAndTheCurtainWithIt() {
        Fighter guest = foe(0, 6), there = foe(-6, 6); arena.lookAt(guest); perform("usher_scepter", 14); arena.look(-90, 0); assertTrue(arena.player.getLocation().getDirection().getX() > .9); arena.look(90, 0);
        press("usher_scepter", 40); assertTrue(guest.at.getX() < -4, "moved with the chair: " + guest.at.getX());
        assertEquals(power("usher_scepter") + again("usher_scepter"), guest.taken(), 1e-9, "the curtain finds him there"); assertTrue(there.taken() > again("usher_scepter") * .6 + .1, "and the one who stood there: " + there.taken());
    }
    @Test void aBossIsTooHeavyButPaysAll() {
        Fighter boss = boss(0, 5); arena.lookAt(boss); perform("usher_scepter", 14); press("usher_scepter", 40);
        assertEquals(5, boss.at.getZ(), .5); assertEquals(power("usher_scepter") + again("usher_scepter"), boss.taken(), 1e-9);
    }
    @Test void aWallStopsTheChair() {
        Fighter guest = foe(0, 5); arena.wall(-5, 8, 5, 9, 4); arena.lookAt(guest); perform("usher_scepter", 14); press("usher_scepter", 40); assertTrue(guest.at.getZ() < 8 && !guest.buried(), "" + guest.at.getZ());
    }

    // ---- gate greatsword

    @Test void theGateFallsAwayFromTheHolder() {
        arena.look(0, 0); perform("gate_greatsword", 14); Fighter beyond = foe(0, 5), behind = foe(0, 1); press("gate_greatsword", 12);
        assertEquals(again("gate_greatsword"), beyond.taken(), 1e-9); assertEquals(0, behind.taken()); assertTrue(arena.hub.controls().held(beyond.body));
    }
    @Test void fromTheOtherSideItFallsTheOtherWay() {
        arena.look(0, 0); perform("gate_greatsword", 14); arena.hero.at.setZ(6); Fighter near = foe(0, 5), beyond = foe(0, 1); press("gate_greatsword", 12);
        assertEquals(0, near.taken()); assertEquals(again("gate_greatsword"), beyond.taken(), 1e-9);
    }
    @Test void aFallenGateStopsNothing() {
        Fighter archer = foe(0, 12); arena.look(0, 0); perform("gate_greatsword", 14); var stopped = arena.arrow(archer, 1.2); arena.tick(20); assertTrue(stopped.gone, "the gate stops it");
        press("gate_greatsword", 12); var free = arena.arrow(archer, 1.2); arena.tick(6); assertFalse(free.gone && !free.struck, "nothing is left that would");
    }
}
