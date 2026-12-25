package com.customrpg.talents.series.blood;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** What blood promises: it costs health but never a life, every drop can be fetched back, and the jet goes where the player looks. */
class BloodSeriesTest {
    private static final double LITTLE = 1e-6;
    private static Arena arena() { return Arena.of(TalentBranch.BLOOD); }
    /** A beginner: only these talents, each at its first rank. */
    private static Arena beginner(String... known) {
        Arena arena = Arena.of(TalentBranch.BLOOD, 0);
        for (String id : known) arena.talents.getPlayerTalents(arena.player).setTalentLevel(id, 1);
        return arena;
    }
    private static int pools(Arena arena, Player player) {
        String text = String.valueOf(arena.hub.of(TalentBranch.BLOOD).gauge(player));
        var found = java.util.regex.Pattern.compile("血窪 (\\d+)").matcher(text);
        return found.find() ? Integer.parseInt(found.group(1)) : 0;
    }
    private static int pools(Arena arena) { return pools(arena, arena.player); }
    private static double power(Arena arena, String talent, int rank) { return arena.tree.talent(talent).power(rank); }
    private static void unharmed(Arena arena) { assertTrue(arena.recorder.failures.isEmpty(), () -> String.valueOf(arena.recorder.failures)); }

    @Test void payingNeverKillsAndWeakSkillsStillWork() {
        Arena arena = beginner("blood_pierce");
        Fighter boss = arena.foe(0, 6);
        boss.boss = true;
        arena.look(0, 5);
        assertTrue(arena.cast("blood_pierce"));
        assertEquals(96, arena.hero.health, LITTLE);
        arena.tick(50);
        assertEquals(power(arena, "blood_pierce", 1), boss.taken(), LITTLE, "a lone boss takes everything");
        boss.hits.clear();
        arena.hero.health = 12;
        assertTrue(arena.cast("blood_pierce"));
        assertEquals(12, arena.hero.health, LITTLE, "too little blood left to pay with");
        arena.tick(50);
        assertEquals(power(arena, "blood_pierce", 1) * BloodSeries.WEAK, boss.taken(), LITTLE);
        for (int i = 0; i < 40; i++) { arena.cast("blood_pierce"); arena.tick(2); }
        assertTrue(arena.hero.health >= 10);
        unharmed(arena);
    }

    @Test void theJetFollowsTheEyesAndBendsOnItsWay() {
        Arena arena = beginner("blood_pierce");
        Fighter ahead = arena.foe(0, 10), left = arena.foe(7, 7), friend = arena.friend(3.8, 9);
        arena.look(0, 3);
        assertTrue(arena.cast("blood_pierce"));
        arena.tick(19);
        double before = ahead.taken();
        assertTrue(before > 0); assertEquals(0, left.taken(), LITTLE);
        arena.look(-45, 3);
        arena.tick(3);
        assertEquals(0, left.taken(), LITTLE, "the hose needs time to swing round");
        arena.tick(28);
        assertTrue(left.taken() > 0, "the jet arrives where the player looks now");
        assertTrue(ahead.taken() < power(arena, "blood_pierce", 1), "and has left the first one");
        assertEquals(0, friend.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void poolsGiveBackWhatWasPaidAndALittleMore() {
        Arena arena = beginner("blood_blade", "blood_return");
        Fighter foe = arena.foe(0, 5);
        arena.lookAt(foe);
        assertFalse(arena.cast("blood_return"), "nothing to call back yet");
        assertTrue(arena.cast("blood_blade"));
        assertEquals(98, arena.hero.health, LITTLE);
        arena.tick(8);
        assertEquals(1, pools(arena));
        arena.hero.health = 90;
        arena.tick(30);
        assertEquals(power(arena, "blood_blade", 1), foe.taken(), LITTLE, "one cut on the way out and one on the way back");
        assertEquals(0, pools(arena), "the blade brings the pool home");
        assertEquals(90 + 100 * BloodSeries.POOL, arena.hero.health, LITTLE);
        unharmed(arena);
    }

    /** The pool falls anywhere around the enemy and the blade comes back in a curve, widest right in front of the player. */
    @Test void theBladeNeverLeavesItsOwnPoolBehind() {
        for (double far : new double[]{1.5, 2, 3, 5, 9}) for (double width : new double[]{.6, 2}) for (int i = 0; i < 4; i++) {
            Arena arena = beginner("blood_blade");
            Fighter foe = arena.foe(0, far); foe.width = width;
            arena.lookAt(foe); assertTrue(arena.cast("blood_blade")); arena.tick(40);
            assertEquals(0, pools(arena), "an enemy " + width + " wide at " + far + " blocks");
            unharmed(arena);
        }
    }

    @Test void aWoundedPlayerDrinksByWalkingOverAHealthyOneLeavesItLying() {
        Arena arena = beginner("blood_wave");
        Fighter foe = arena.foe(0, 3);
        arena.look(0, 0); assertTrue(arena.cast("blood_wave")); arena.tick(40);
        assertEquals(1, pools(arena));
        arena.hero.health = 100;
        arena.hero.at = foe.at.clone(); arena.tick(30);
        assertEquals(1, pools(arena));
        arena.hero.health = 50; arena.hero.healed = 0;
// The enemy was pushed away from where it bled, so the player looks around a little.
        for (int x = -2; x <= 2; x++) for (int z = 1; z <= 6 && pools(arena) > 0; z++) { arena.hero.at.setX(x); arena.hero.at.setZ(z); arena.tick(3); }
        arena.tick(20);
        assertEquals(0, pools(arena));
        assertEquals(52.5, arena.hero.health, LITTLE);
        unharmed(arena);
    }

    @Test void callingPoolsBackHurtsWhoeverStandsInTheWay() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 6), friend = arena.friend(.8, 3), aside = arena.foe(9, 0);
        for (int i = 0; i < 4; i++) { arena.lookAt(foe); arena.cast("blood_pierce"); arena.tick(50); }
        int lying = pools(arena);
        assertTrue(lying >= 4, "pools: " + lying);
        foe.hits.clear(); arena.hero.health = 40;
        assertTrue(arena.cast("blood_return")); arena.tick(40);
        assertEquals(power(arena, "blood_return", 3) * 1.16, foe.taken(), 1e-3, "four streams are the whole power, stronger with little health left");
        assertEquals(0, aside.taken(), LITTLE); assertEquals(0, friend.taken(), LITTLE);
        assertEquals(40 + lying * 2.5, arena.hero.health, LITTLE);
        unharmed(arena);
    }

    @Test void neverMoreThanEightPoolsAndTheyDryUp() {
        Arena arena = beginner("blood_pierce");
        Fighter foe = arena.foe(0, 8);
        for (int i = 0; i < 6; i++) { arena.lookAt(foe); arena.cast("blood_pierce"); arena.tick(12); }
        arena.tick(30);
        assertEquals(BloodSeries.POOLS, pools(arena));
        arena.tick(BloodSeries.POOL_TICKS + 20);
        assertEquals(0, pools(arena)); assertEquals(0, arena.recorder.models());
        unharmed(arena);
    }

    @Test void theTideWashesPoolsOntoEnemies() {
        double[] taken = new double[2];
        for (int run = 0; run < 2; run++) {
            Arena arena = beginner("blood_pierce", "blood_wave");
            if (run == 1) {
                Fighter bait = arena.foe(0, 2.6);
                arena.look(0, 5); arena.cast("blood_pierce"); arena.tick(50);
                arena.kill(bait);
                assertEquals(2, pools(arena));
            }
            Fighter foe = arena.foe(0, 4.6);
            foe.width = 3;
            arena.look(0, 0);
            assertTrue(arena.cast("blood_wave")); arena.tick(30);
            taken[run] = foe.taken();
            unharmed(arena);
        }
        double k = 1.2;
        assertEquals(k * .7, taken[0], LITTLE);
        assertTrue(taken[1] > taken[0] + k * .1 - LITTLE, taken[0] + " " + taken[1]);
    }

    @Test void morePoolsBindLongerAndAreKept() {
        Arena bare = beginner("blood_bind", "blood_pierce"), rich = beginner("blood_bind", "blood_pierce");
        for (Arena arena : new Arena[]{bare, rich}) {
            Fighter foe = arena.foe(0, 7);
            arena.lookAt(foe);
            if (arena == rich) { for (int i = 0; i < 2; i++) { arena.cast("blood_pierce"); arena.tick(45); } foe.hits.clear(); }
            int before = pools(arena);
            assertTrue(arena.cast("blood_bind"));
            arena.tick(26);
            assertEquals(arena == rich, arena.hub.controls().held(foe.body), "pools make it last");
            arena.tick(40);
            assertEquals(power(arena, "blood_bind", 1) * (arena == rich ? 1 : .6), foe.taken(), LITTLE);
            assertEquals(before + 1, pools(arena));
            unharmed(arena);
        }
    }

    @Test void orbsAreFiredOneByOneOrAllAtOnceAndTheRestComesHome() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 8), other = arena.foe(3, 8);
        arena.lookAt(foe);
        assertTrue(arena.cast("blood_orbs")); arena.tick(20);
        assertTrue(arena.again("blood_orbs")); arena.tick(12);
        double one = power(arena, "blood_orbs", 3) / 5;
        assertEquals(one, foe.taken(), LITTLE);
        arena.crouch(true); assertTrue(arena.again("blood_orbs")); arena.tick(16);
        assertEquals(one * 5, foe.taken() + other.taken(), LITTLE);
        assertTrue(other.taken() > 0, "a volley spreads over the group");
        assertFalse(arena.open("blood_orbs"));
        arena.tick(60); arena.hero.health = 50; arena.hero.at.setX(-12);
        assertTrue(arena.cast("blood_orbs")); assertEquals(46, arena.hero.health, LITTLE);
        arena.tick(230);
        assertEquals(50, arena.hero.health, LITTLE, "five unused orbs return four percent");
        unharmed(arena);
    }

    @Test void scalesBreakOneByOneOnWeaponHits() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 3);
        arena.lookAt(foe);
        assertTrue(arena.cast("blood_scale")); arena.tick(5);
        for (int i = 0; i < 12; i++) { arena.basic(foe); arena.tick(10); }
        assertEquals(power(arena, "blood_scale", 3), foe.taken(), LITTLE, "eight scales, no more");
        assertTrue(arena.hero.health >= 92, "every scale costs one percent");
        assertFalse(String.valueOf(arena.hub.of(TalentBranch.BLOOD).gauge(arena.player)).contains("赤鱗"));
        unharmed(arena);
    }

    @Test void twoPlayersKeepTheirOwnPoolsAndFriendsMayDrink() {
        Arena arena = arena();
        Fighter friend = arena.friend(-8, 0), foe = arena.foe(0, 6);
        // Where the drops land is chance. One is drunk, so there have to be two.
        for (int i = 0; i < 5 && pools(arena) < 2; i++) { arena.lookAt(foe); arena.cast("blood_pierce"); arena.tick(50); }
        int lying = pools(arena);
        assertTrue(lying > 1); assertEquals(0, pools(arena, (Player) friend.body));
        friend.health = 50; arena.hero.health = 50;
        for (int i = 0; i < 24 && pools(arena) == lying; i++) { friend.at = foe.at.clone().add(new Vector(Math.sin(i * .5) * 1.2, 0, Math.cos(i * .5) * 1.2)); arena.tick(3); }
        friend.at.setX(-8); arena.tick(20);
        assertEquals(54, friend.health, 4 + LITTLE); assertTrue(friend.health > 53);
        assertTrue(arena.hero.health > 51, "half of it goes to the owner");
        // The old ones dry up in the meantime.
        for (int i = 0; i < 5 && pools(arena) == 0; i++) { arena.lookAt(foe); arena.cast("blood_pierce"); arena.tick(50); }
        int left = pools(arena);
        assertTrue(left > 0);
        arena.hub.cancel((Player) friend.body);
        assertEquals(left, pools(arena), "one player leaving does not take the other's pools");
        unharmed(arena);
    }

    @Test void theSeaIsSafeBehindWallsAndEndsWithItsCaster() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 8), friend = arena.friend(1, 8), hidden = arena.foe(0, 13);
        arena.wall(-30, 11, 30, 11.6, 12);
        arena.lookAt(foe); arena.hero.health = 60;
        assertTrue(arena.cast("blood_moon")); assertEquals(52, arena.hero.health, LITTLE);
        arena.tick(200);
        assertEquals(power(arena, "blood_moon", 1), foe.taken(), power(arena, "blood_moon", 1) * .3);
        assertEquals(0, friend.taken(), LITTLE); assertEquals(0, hidden.taken(), LITTLE);
        assertTrue(arena.hero.health >= 62, "the sea comes home: " + arena.hero.health);
        assertTrue(arena.cast("blood_moon")); arena.tick(60); foe.hits.clear();
        arena.hub.cancel(arena.player); arena.tick(40);
        assertEquals(0, foe.taken(), LITTLE); assertEquals(0, pools(arena)); assertEquals(0, arena.recorder.models());
        unharmed(arena);
    }

    @Test void whatDoesNotFitBecomesAShield() {
        Arena arena = arena();
        Fighter foe = arena.foe(0, 6);
        arena.lookAt(foe); arena.cast("blood_pierce"); arena.tick(50); arena.lookAt(foe); arena.cast("blood_pierce"); arena.tick(50);
        int lying = pools(arena);
        arena.hero.health = 100;
        arena.cast("blood_return"); arena.tick(30);
        assertEquals(Math.min(14, lying * 2.5), arena.hub.shieldLeft(arena.player, arena.player, "blood_brim"), LITTLE);
        assertEquals(100, arena.hero.health, LITTLE);
        unharmed(arena);
    }
}
