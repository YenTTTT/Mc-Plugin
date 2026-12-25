package com.customrpg.items.weapon.art;

import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** What makes the second presses of the first seven relics special. */
class RelicArtsTest {
    private final ArtStage stage = new ArtStage();
    private final Arena arena = stage.arena;
    private double power(String id) { return stage.weapon(id).art().skill().power(1); }
    private double second(String id) { return stage.weapon(id).art().again().power(1); }
    private Fighter foe(double x, double z) { return arena.foe(x, z).health(1e6); }
    private Fighter boss(double x, double z) { Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, x, z).health(1e6); boss.boss = true; return boss; }

    // ---- halfling

    @Test void theBallFliesWhereTheHolderLooksAndKnocksOverWhomItMeets() {
        Fighter ball = foe(0, 3), far = foe(4, 6); arena.lookAt(ball); assertTrue(stage.perform("relic_halfling")); arena.tick(9);
        assertEquals(0, far.taken()); arena.look(-55, 5); assertTrue(stage.again("relic_halfling")); arena.tick(40);
        assertEquals(power("relic_halfling") + second("relic_halfling"), ball.taken(), 1e-9); assertEquals(second("relic_halfling") * .6, far.taken(), 1e-9); assertTrue(ball.at.getX() > 3, "he flew there: " + ball.at);
    }
    @Test void aBossOnlyRings() {
        Fighter boss = boss(0, 3); arena.lookAt(boss); stage.perform("relic_halfling"); arena.tick(9); assertTrue(stage.again("relic_halfling")); arena.tick(40);
        assertEquals(power("relic_halfling") + second("relic_halfling"), boss.taken(), 1e-9); assertEquals(3, boss.at.getZ(), 1);
    }
    @Test void nobodyInTheAirNothingToHit() { foe(0, 9); arena.look(0, 0); stage.perform("relic_halfling"); arena.tick(10); assertFalse(stage.open("relic_halfling")); }

    // ---- human

    @Test void theSwordsFollowTheCrosshair() {
        Fighter left = foe(2.5, 6), right = foe(-2.5, 6); arena.lookAt(left); stage.perform("relic_human"); arena.tick(20); assertTrue(stage.again("relic_human"));
        arena.tick(14); arena.lookAt(right); arena.tick(30);
        assertTrue(left.hits.size() >= 2 && right.hits.size() >= 2, left.hits + " " + right.hits); assertEquals(second("relic_human") + power("relic_human") * .6, left.taken() + right.taken(), 1e-9);
    }
    @Test void theOpenWallHoldsNothingAnyMoreAndDoesNotMarch() {
        Fighter foe = foe(0, 9); arena.lookAt(foe); stage.perform("relic_human"); arena.tick(20);
        var stopped = arena.arrow(foe, 1); arena.tick(12); assertTrue(stopped.gone && !stopped.struck, "the wall stops it");
        assertTrue(stage.again("relic_human")); arena.tick(3); var passes = arena.arrow(foe, 1); arena.tick(12); assertTrue(passes.struck, "the gap lets it through");
        Fighter late = foe(3, 4); arena.tick(80); assertEquals(0, late.taken(), "nobody marches");
    }

    // ---- elf

    @Test void theWindCarriesTheLeavesAndWhoIsInThem() {
        Fighter caught = foe(0, 6), far = foe(9, 9); arena.lookAt(caught); stage.perform("relic_elf"); arena.tick(16); assertTrue(stage.open("relic_elf")); assertEquals(0, far.taken());
        arena.lookAt(far); assertTrue(stage.again("relic_elf")); arena.tick(60);
        assertTrue(far.taken() > 0, "the storm arrives"); assertTrue(caught.at.getX() > 3, "he was carried along: " + caught.at);
    }
    @Test void moreGustsOnlySteer() {
        Fighter boss = boss(0, 6); arena.lookAt(boss); stage.perform("relic_elf"); arena.tick(10); int presses = 0;
        for (int i = 0; i < 100; i++) { if (stage.again("relic_elf")) presses++; arena.tick(1); }
        assertTrue(presses > 2, "pressed " + presses); assertEquals(power("relic_elf") + second("relic_elf"), boss.taken(), 1e-9);
    }

    // ---- angel

    /** It pays to stand so that somebody is between the spear and its hand. */
    @Test void theSpearComesBackToWhereTheHolderIsNow() {
        Fighter foe = foe(0, 10); arena.lookAt(foe); stage.perform("relic_angel"); arena.tick(30); Fighter between = foe(5, 8), old = foe(0, 4);
        arena.hero.at.setX(10); arena.hero.at.setZ(6); assertTrue(stage.again("relic_angel")); arena.tick(40);
        assertEquals(second("relic_angel") * .6, between.taken(), 1e-9); assertEquals(0, old.taken(), "nothing flies where he stood before");
    }
    @Test void whoWaitsGetsAllOfTheLightAsWell() {
        Fighter foe = foe(0, 8); arena.lookAt(foe); stage.perform("relic_angel"); arena.tick(90); assertTrue(stage.again("relic_angel")); arena.tick(40);
        assertEquals(power("relic_angel") + second("relic_angel"), foe.taken(), 1e-9);
    }

    // ---- dwarf

    @Test void heHasThreeThingsToAddAndDoesNotListenInBetween() {
        Fighter foe = foe(0, 5); arena.lookAt(foe); stage.perform("relic_dwarf"); arena.tick(33); assertFalse(stage.open("relic_dwarf"), "he is still talking"); arena.tick(2); assertEquals(power("relic_dwarf"), foe.taken(), 1e-9);
        for (int i = 1; i <= 3; i++) {
            assertTrue(stage.again("relic_dwarf"), "remark " + i); assertFalse(stage.again("relic_dwarf"), "one at a time"); arena.tick(9);
            assertEquals(power("relic_dwarf") + i * second("relic_dwarf") / 3, foe.taken(), 1e-9);
        }
        assertFalse(stage.open("relic_dwarf"), "that was all");
    }
    @Test void theAnvilWaitsForSomebodyToComeBack() {
        Fighter foe = foe(0, 5); arena.lookAt(foe); stage.perform("relic_dwarf"); arena.tick(40); foe.at.setZ(12); Fighter late = foe(1, 5);
        double before = foe.taken(); assertTrue(stage.again("relic_dwarf")); arena.tick(10); assertEquals(before, foe.taken()); assertEquals(second("relic_dwarf") / 3, late.taken(), 1e-9);
    }

    // ---- golem

    @Test void theThumbComesUpUnderTheOneInTheCrosshair() {
        Fighter first = foe(-2, 6), other = foe(4, 5); arena.lookAt(first); stage.perform("relic_golem"); arena.tick(16); double before = first.taken();
        arena.lookAt(other); assertTrue(stage.again("relic_golem")); double highest = 0; for (int i = 0; i < 30; i++) { arena.tick(1); highest = Math.max(highest, other.at.getY() - first.at.getY()); }
        assertEquals(before, first.taken()); assertEquals(second("relic_golem"), other.taken(), 1e-9); assertTrue(highest > 1.5, "he goes up: " + highest);
    }
    @Test void aBossIsPraisedButNotLifted() {
        Fighter boss = boss(0, 5); arena.lookAt(boss); stage.perform("relic_golem"); arena.tick(16); double floor = boss.at.getY(); assertTrue(stage.again("relic_golem"));
        for (int i = 0; i < 30; i++) { arena.tick(1); assertEquals(floor, boss.at.getY(), .01); } assertEquals(power("relic_golem") + second("relic_golem"), boss.taken(), 1e-9);
    }

    // ---- dark elf

    @Test void afterTheSixthCutTheHolderStandsWhereHeBegan() {
        Fighter foe = foe(0, 6); arena.lookAt(foe); var home = arena.hero.at.clone(); stage.perform("relic_dark_elf"); arena.tick(24); assertTrue(arena.hero.at.getZ() > 6, "behind him");
        assertTrue(stage.again("relic_dark_elf")); arena.tick(3); assertTrue(arena.hub.stealth().hidden(arena.player)); arena.tick(10);
        assertEquals(0, arena.hero.at.distance(home), .1); assertFalse(arena.hub.stealth().hidden(arena.player)); assertEquals(power("relic_dark_elf") + second("relic_dark_elf"), foe.taken(), 1e-9);
    }
    @Test void aPlaceThatIsTakenKeepsHimWhereHeIs() {
        Fighter foe = foe(0, 6); arena.lookAt(foe); stage.perform("relic_dark_elf"); arena.tick(24); var behind = arena.hero.at.clone(); arena.wall(-2, -2, 2, 2, 8);
        assertTrue(stage.again("relic_dark_elf")); arena.tick(15); assertEquals(0, arena.hero.at.distance(behind), .1); assertFalse(arena.hub.stealth().hidden(arena.player)); assertEquals(power("relic_dark_elf") + second("relic_dark_elf"), foe.taken(), 1e-9);
    }
    @Test void aTownEndsTheHidingToo() {
        Fighter foe = foe(0, 6); arena.lookAt(foe); stage.perform("relic_dark_elf"); arena.tick(24); stage.again("relic_dark_elf"); arena.tick(3); arena.hub.cancel(arena.player); arena.tick(1);
        assertFalse(arena.hub.stealth().hidden(arena.player)); assertEquals(java.util.List.of(), arena.onStage());
    }
}
