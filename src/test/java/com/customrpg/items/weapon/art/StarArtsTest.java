package com.customrpg.items.weapon.art;

import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** What makes the first four village weapons special. */
class StarArtsTest {
    private final ArtStage stage = new ArtStage();
    private final Arena arena = stage.arena;
    private double power(String id) { return stage.weapon(id).art().skill().power(1); }
    private double second(String id) { return stage.weapon(id).art().again().power(1); }
    private double value(String id, String key) { return stage.weapon(id).art().skill().value(key, 1); }
    private Fighter foe(double x, double z) { return arena.foe(x, z).health(1e6); }

    // ---- sword

    @Test void theStarFindsAHeadAlsoOfSomebodyWhoWalksAway() {
        Fighter foe = foe(1, 6); arena.look(0, 0); assertTrue(stage.perform("star_sword"));
        foe.walking(.08, .03); arena.tick(60); assertEquals(power("star_sword"), foe.taken(), 1e-9);
    }
    @Test void theBatSendsItToWhereTheHolderLooksThen() {
        Fighter near = foe(0, 3), far = foe(12, 12); arena.lookAt(near); assertTrue(stage.perform("star_sword")); arena.tick(20);
        arena.lookAt(far); assertTrue(stage.again("star_sword")); arena.tick(60);
        assertEquals(0, near.taken(), "it does not come down any more"); assertEquals(power("star_sword") + second("star_sword"), far.taken(), 1e-9);
    }
    @Test void aStarThatIsAlmostDownCannotBeHitAnyMore() {
        foe(0, 4); assertTrue(stage.perform("star_sword")); arena.tick(3); assertFalse(stage.open("star_sword")); arena.tick(2); assertTrue(stage.open("star_sword"));
        arena.tick(StarVfx.LAND - 5); assertFalse(stage.open("star_sword"));
    }

    // ---- axe

    @Test void whoStandsBesideTheBlockIsHitByAHalf() {
        Fighter front = foe(0, 3), beside = foe(3, 2.8); arena.lookAt(front); assertTrue(stage.perform("star_axe")); arena.tick(30);
        assertEquals(power("star_axe"), front.taken(), 1e-9); assertEquals(power("star_axe") * .6, beside.taken(), 1e-9);
    }
    /** It pays to wait until somebody stands between the halves. */
    @Test void theFireIsWhereTheBlockStands() {
        assertTrue(stage.perform("star_axe")); arena.tick(40); Fighter late = foe(0, 2.6), away = foe(0, 7);
        assertTrue(stage.again("star_axe")); arena.tick(40); assertEquals(second("star_axe"), late.taken(), 1e-9); assertEquals(0, away.taken()); assertFalse(arena.ignited.isEmpty(), "it burns");
    }
    @Test void aHalfThatPassesSomebodyInTheMiddleDoesNotCountTwice() {
        arena.look(0, 0); assertTrue(stage.perform("star_axe")); arena.tick(40); Fighter foe = foe(1.4, 2.6);
        assertTrue(stage.again("star_axe")); arena.tick(40); assertEquals(second("star_axe"), foe.taken(), 1e-9);
    }

    // ---- greatsword

    @Test void theDoorKeepsOutWhatComesFromTheFrontAndOnlySoOften() {
        Fighter front = foe(0, 3), back = foe(0, -2); arena.lookAt(front); assertTrue(stage.perform("star_greatsword")); arena.tick(6); int knocks = (int) value("star_greatsword", "knocks");
        assertEquals(5, arena.blow(back, 5), "from behind"); for (int i = 0; i < knocks; i++) assertEquals(0, arena.blow(front, 5), "knock " + i); assertEquals(5, arena.blow(front, 5), "the boards are broken");
    }
    @Test void aBossKnocksOnlyOnce() {
        Fighter boss = foe(0, 3); boss.boss = true; arena.lookAt(boss); assertTrue(stage.perform("star_greatsword")); arena.tick(6);
        assertEquals(0, arena.blow(boss, 5)); assertEquals(5, arena.blow(boss, 5), "and the door is open");
    }
    @Test void theDoorFollowsTheHolderAndIsGoneAfterItsTime() {
        Fighter one = foe(0, 3), two = foe(0, -3); arena.lookAt(one); assertTrue(stage.perform("star_greatsword")); arena.tick(6); arena.lookAt(two); arena.tick(1);
        assertEquals(0, arena.blow(two, 5)); assertEquals(5, arena.blow(one, 5)); arena.tick(40); assertEquals(5, arena.blow(two, 5));
    }
    @Test void everyKnockMakesTheKickHarder() {
        double[] dealt = new double[2];
        for (int knocks : new int[]{0, 2}) {
            ArtStage fresh = new ArtStage(); Fighter foe = fresh.arena.foe(0, 3).health(1e6); fresh.arena.lookAt(foe); fresh.perform("star_greatsword"); fresh.arena.tick(8);
            double before = foe.taken(); for (int i = 0; i < knocks; i++) fresh.arena.blow(foe, 5);
            assertTrue(fresh.again("star_greatsword")); assertEquals(5, fresh.arena.blow(foe, 5), "nobody holds the door any more"); fresh.arena.tick(20); dealt[knocks / 2] = foe.taken() - before; assertTrue(foe.at.getZ() > 4.5, "he flies");
        }
        assertEquals(second("star_greatsword"), dealt[0], 1e-9); assertEquals(dealt[0] + 2 * stage.weapon("star_greatsword").art().again().value("more", 1), dealt[1], 1e-9);
    }
    @Test void aTownTakesTheDoorAway() {
        Fighter foe = foe(0, 3); arena.lookAt(foe); stage.perform("star_greatsword"); arena.tick(8); arena.hub.cancel(arena.player); assertEquals(5, arena.blow(foe, 5));
    }

    // ---- scythe

    @Test void theScytheReachesHalfACircleAndNobodyBehind() {
        Fighter front = foe(0, 3), left = foe(3, .3), right = foe(-3, .3), back = foe(0, -2); arena.look(0, 0); assertTrue(stage.perform("star_scythe")); arena.tick(30);
        assertEquals(power("star_scythe"), front.taken(), 1e-9); assertEquals(power("star_scythe") * .6, left.taken(), 1e-9); assertEquals(power("star_scythe") * .6, right.taken(), 1e-9); assertEquals(0, back.taken());
    }
    @Test void breadHealsAlsoFarFromTheFieldAndTheRestHitsAhead() {
        assertTrue(stage.perform("star_scythe")); arena.tick(60); arena.hero.health = arena.hero.maxHealth * .5; double before = arena.hero.health;
        Fighter boss = arena.monster(Warden.class, EntityType.WARDEN, 0, -3).health(1e6); boss.boss = true; arena.lookAt(boss);
        assertTrue(stage.again("star_scythe")); arena.tick(40);
        assertEquals(stage.weapon("star_scythe").art().again().value("heal", 1), (arena.hero.health - before) / arena.hero.maxHealth, .015); assertEquals(second("star_scythe"), boss.taken(), 1e-9);
    }
}
