package com.customrpg.talents.series.blood;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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
        Arena arena = beginner("blood_pierce");
        Fighter foe = arena.foe(0, 4);
        // One pulse of the jet is enough for one pool.
        arena.lookAt(foe); assertTrue(arena.cast("blood_pierce")); arena.tick(17); arena.look(180, 0); arena.tick(30);
        assertEquals(1, pools(arena));
        arena.hero.health = 100;
        arena.hero.at = foe.at.clone(); arena.tick(30);
        assertEquals(1, pools(arena));
        arena.hero.health = 50; arena.hero.healed = 0;
        // Where the drop fell beside the enemy is chance.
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

    // ---- 血債血償

    private static final int ROPE = 30, ALL = ROPE + 20;
    private static String bar(Arena arena, Player player) { return String.valueOf(arena.hub.of(TalentBranch.BLOOD).gauge(player)); }
    /** What the real listener does with a blow: ask all branches, then their rescues, then take the health. True when it arrived. */
    private static boolean blow(Arena arena, Fighter victim, double amount, DamageCause cause) {
        double[] damage = {amount};
        EntityDamageEvent event = mock(EntityDamageEvent.class);
        when(event.getCause()).thenReturn(cause);
        when(event.getDamage()).thenAnswer(call -> damage[0]); when(event.getFinalDamage()).thenAnswer(call -> damage[0]);
        doAnswer(call -> { damage[0] = call.getArgument(0); return null; }).when(event).setDamage(anyDouble());
        arena.hub.mitigate(event, (Player) victim.body, null, amount);
        if (damage[0] <= 0) return false;
        if (damage[0] >= victim.health && arena.hub.lastStand(event, (Player) victim.body)) return false;
        if (damage[0] >= victim.health) arena.fall(victim); else victim.health -= damage[0];
        return true;
    }

    @Test void theLessIsLeftTheMoreTheEnemyPays() {
        double[][] cases = {{100, 2.5, 90}, {65, 4.25, 60}, {30, 6, 60}, {5, 6, 60}, {1, 6, 60}};
        for (double[] row : cases) {
            Arena arena = beginner("blood_debt");
            Fighter boss = arena.foe(0, 8); boss.boss = true;
            arena.lookAt(boss); arena.hero.health = row[0];
            assertTrue(arena.cast("blood_debt"));
            assertEquals(Math.max(1, row[0] - 10), arena.hero.health, LITTLE, "the price never kills");
            arena.tick(ROPE);
            assertEquals(0, boss.taken(), LITTLE, "nothing is paid while the rope pulls the wrong way");
            arena.tick(20);
            assertEquals(row[1], boss.taken(DamagePool.ULTIMATE), LITTLE); assertEquals(row[2], arena.hero.health, LITTLE);
            assertEquals(4, boss.hits.size()); assertEquals(BloodSeries.AROUND, pools(arena));
            unharmed(arena);
        }
    }

    @Test void nobodyFallsWhileTiedAndTheBlowsCount() {
        Arena arena = beginner("blood_debt");
        Fighter foe = arena.foe(0, 6);
        arena.lookAt(foe); assertTrue(arena.cast("blood_debt")); arena.tick(10);
        assertTrue(blow(arena, arena.hero, 30, DamageCause.ENTITY_ATTACK), "ordinary blows arrive");
        assertEquals(60, arena.hero.health, LITTLE);
        assertFalse(blow(arena, arena.hero, 500, DamageCause.ENTITY_ATTACK)); assertFalse(blow(arena, arena.hero, 500, DamageCause.LAVA));
        assertEquals(1, arena.hero.health, LITTLE);
        // A friend who helps does not make the debt smaller.
        arena.hero.health = 40; arena.tick(ALL);
        assertEquals(6, foe.taken(), LITTLE); assertEquals(60, arena.hero.health, LITTLE);
        assertTrue(blow(arena, arena.hero, 500, DamageCause.ENTITY_ATTACK), "afterwards a deadly blow is deadly again");
        assertTrue(arena.hero.health <= 0);
        unharmed(arena);
    }

    /** Other branches have rescues with long pauses. A blow the rope stops anyway must not use one up. */
    @Test void theRescueOfAnotherBranchIsNotSpent() {
        Arena arena = beginner("blood_debt", "fire_rebirth");
        Fighter foe = arena.foe(0, 6);
        arena.lookAt(foe); assertTrue(arena.cast("blood_debt")); arena.tick(5);
        blow(arena, arena.hero, 500, DamageCause.ENTITY_ATTACK);
        assertEquals(1, arena.hero.health, LITTLE);
        assertTrue(arena.messages.stream().noneMatch(line -> line.contains("浴火重生")));
    }

    @Test void theVoidTakesEverybodyAndNothingStays() {
        Arena arena = beginner("blood_debt");
        Fighter foe = arena.foe(0, 6);
        arena.lookAt(foe); assertTrue(arena.cast("blood_debt")); arena.tick(10);
        assertTrue(blow(arena, arena.hero, 500, DamageCause.VOID));
        arena.tick(ALL);
        assertEquals(0, foe.taken(), LITTLE); assertEquals(0, pools(arena)); assertEquals(0, arena.recorder.models());
        // In the middle of the throbs as well.
        Arena late = beginner("blood_debt");
        Fighter other = late.foe(0, 6);
        late.lookAt(other); assertTrue(late.cast("blood_debt")); late.tick(ROPE + 6); other.hits.clear();
        late.hub.cancel(late.player); late.tick(30);
        assertEquals(0, other.taken(), LITTLE); assertEquals(0, late.recorder.models()); assertFalse(late.open("blood_debt"));
        unharmed(late);
    }

    @Test void pouringMoreInHurtsMoreAndBringsBackLess() {
        Arena arena = beginner("blood_debt");
        Fighter foe = arena.foe(0, 6);
        arena.lookAt(foe); arena.hero.health = 70; assertTrue(arena.cast("blood_debt"));
        assertFalse(arena.again("blood_debt"), "a nervous double press pours nothing");
        arena.tick(8); assertTrue(arena.again("blood_debt"));
        assertEquals(45, arena.hero.health, LITTLE);
        arena.tick(4); assertTrue(arena.again("blood_debt")); assertEquals(30, arena.hero.health, LITTLE);
        arena.tick(4); assertFalse(arena.again("blood_debt"), "twice at most");
        arena.tick(ALL);
        assertEquals(5.5, foe.taken(), LITTLE); assertEquals(30, arena.hero.health, LITTLE, "sixty less what was poured in");
        // Whoever is drained already has nothing to gain from it, so it is not offered.
        Arena low = beginner("blood_debt");
        Fighter one = low.foe(0, 6);
        low.lookAt(one); low.hero.health = 25; assertTrue(low.cast("blood_debt")); low.tick(8);
        assertFalse(low.open("blood_debt"));
        unharmed(arena);
    }

    @Test void theRopeLeapsToTheNextOneOrComesHome() {
        Arena arena = beginner("blood_debt");
        Fighter first = arena.foe(0, 6), next = arena.foe(4, 8), friend = arena.friend(1, 6);
        arena.lookAt(first); arena.hero.health = 30; assertTrue(arena.cast("blood_debt")); arena.tick(10);
        arena.kill(first); arena.tick(ALL);
        assertEquals(6, next.taken(), LITTLE); assertEquals(0, friend.taken(), LITTLE); assertEquals(60, arena.hero.health, LITTLE);
        Arena alone = beginner("blood_debt");
        Fighter only = alone.foe(0, 6);
        alone.lookAt(only); alone.hero.health = 30; assertTrue(alone.cast("blood_debt")); alone.tick(10);
        alone.kill(only); alone.tick(12);
        assertEquals(60, alone.hero.health, LITTLE, "the health comes back at once");
        alone.tick(40); unharmed(arena); unharmed(alone);
    }

    @Test void theRopeSnapsWhenItIsTooLong() {
        Arena arena = beginner("blood_debt");
        Fighter foe = arena.foe(0, 14);
        arena.lookAt(foe); arena.hero.health = 30; assertTrue(arena.cast("blood_debt")); arena.tick(5);
        foe.at.setZ(BloodSeries.ROPE - 1); arena.tick(5); assertEquals(20, arena.hero.health, LITTLE, "it holds");
        foe.at.setZ(BloodSeries.ROPE + 2); arena.tick(12);
        assertEquals(60, arena.hero.health, LITTLE); arena.tick(12);
        assertEquals(6, foe.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void twoMayTieTheSameEnemy() {
        Arena arena = beginner("blood_debt");
        Fighter foe = arena.foe(0, 6), friend = arena.friend(3, 0);
        Player other = (Player) friend.body;
        arena.talents.getPlayerTalents(other).setTalentLevel("blood_debt", 1);
        friend.at.setYaw((float) Math.toDegrees(Math.atan2(3, 6)));
        arena.hero.health = 30; friend.health = 65; arena.lookAt(foe);
        assertTrue(arena.cast("blood_debt")); assertTrue(arena.hub.cast(other, arena.tree.talent("blood_debt"), 1));
        arena.tick(10); arena.hub.cancel(arena.player); arena.tick(ALL);
        assertEquals(4.25, foe.taken(), LITTLE, "only the second one is still owed something");
        assertEquals(20, arena.hero.health, LITTLE); assertEquals(60, friend.health, LITTLE);
        unharmed(arena);
    }

    @Test void theBarTellsWhatItIsWorthNow() {
        Arena arena = beginner("blood_debt");
        assertEquals("null", bar(arena, arena.player), "not carried");
        arena.talents.getPlayerTalents(arena.player).setUltimateSkill("blood_debt");
        assertEquals("§4換命 250%", bar(arena, arena.player));
        arena.hero.health = 65; assertEquals("§4換命 425%", bar(arena, arena.player));
        arena.hero.health = 30; assertEquals("§4換命 600% §c回血 30%", bar(arena, arena.player));
        Fighter foe = arena.foe(0, 6);
        arena.lookAt(foe); assertTrue(arena.cast("blood_debt")); arena.tick(2);
        assertEquals("§4換命 600% 2", bar(arena, arena.player));
    }

    // ---- 血遁

    private static void lookAt(Arena arena, double x, double z) {
        double dx = x - arena.hero.at.getX(), dz = z - arena.hero.at.getZ();
        arena.look(Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(Math.atan2(1.62, Math.hypot(dx, dz))));
    }

    @Test void withoutPoolsADiveCostsBloodAndGoesAhead() {
        Arena arena = beginner("blood_dive");
        Fighter foe = arena.foe(1, 8), friend = arena.friend(-1, 8);
        arena.look(0, 0); assertTrue(arena.cast("blood_dive"));
        assertEquals(97, arena.hero.health, LITTLE); assertEquals(1, pools(arena));
        assertTrue(arena.player.isInvisible());
        assertFalse(blow(arena, arena.hero, 50, DamageCause.ENTITY_ATTACK), "nobody reaches a pool");
        arena.tick(BloodVfx.Sink.UNDER + 1);
        assertEquals(8, arena.hero.at.getZ(), .3); assertFalse(arena.player.isInvisible());
        assertTrue(blow(arena, arena.hero, 5, DamageCause.ENTITY_ATTACK));
        assertEquals(power(arena, "blood_dive", 1), foe.taken(), LITTLE); assertEquals(0, friend.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void poolsAreDoorsAlsoBehindTheEnemy() {
        Arena arena = beginner("blood_dive", "blood_pierce");
        Fighter foe = arena.foe(0, 14);
        arena.lookAt(foe); assertTrue(arena.cast("blood_pierce")); arena.tick(60);
        assertTrue(pools(arena) > 0);
        arena.hero.health = 100;
        lookAt(arena, 0, 14); assertTrue(arena.cast("blood_dive")); arena.tick(BloodVfx.Sink.UNDER + 1);
        assertEquals(14, arena.hero.at.getZ(), 2.2, "out of the pool beside the enemy");
        // The pool at the start is a door as well: back again, for free.
        arena.hero.health = 100; lookAt(arena, 0, 0); assertTrue(arena.cast("blood_dive"));
        assertEquals(100, arena.hero.health, LITTLE, "a pool is near, so nothing is paid");
        arena.tick(BloodVfx.Sink.UNDER + 1); assertEquals(0, arena.hero.at.getZ(), 1.2);
        // Looking elsewhere: straight ahead.
        lookAt(arena, 9, 0); assertTrue(arena.cast("blood_dive")); arena.tick(BloodVfx.Sink.UNDER + 1);
        assertEquals(8, Math.abs(arena.hero.at.getX()), 1);
        unharmed(arena);
    }

    @Test void theDoorShowsItselfWhileTheSkillIsCarried() {
        Arena arena = beginner("blood_dive", "blood_pierce");
        Fighter foe = arena.foe(0, 9);
        // Look away in time, so that one pool is all there is.
        arena.lookAt(foe); assertTrue(arena.cast("blood_pierce")); arena.tick(19); arena.look(180, 0); arena.tick(60);
        int asleep = arena.recorder.models();
        assertTrue(asleep > 0);
        lookAt(arena, 0, 9); arena.tick(8);
        assertEquals(asleep, arena.recorder.models(), "not carried");
        arena.talents.getPlayerTalents(arena.player).setSelectedSkill(0, "blood_dive"); arena.tick(8);
        assertTrue(arena.recorder.models() > asleep, "the pool in the crosshair boils");
        arena.look(180, 0); arena.tick(8);
        assertEquals(asleep, arena.recorder.models());
        unharmed(arena);
    }

    @Test void wallsStopADiveAndCancellingGivesTheBodyBack() {
        Arena arena = beginner("blood_dive", "blood_pierce");
        Fighter foe = arena.foe(0, 12);
        arena.lookAt(foe); assertTrue(arena.cast("blood_pierce")); arena.tick(60);
        arena.wall(-30, 5, 30, 5.6, 12); foe.hits.clear();
        lookAt(arena, 0, 12); assertTrue(arena.cast("blood_dive")); arena.tick(BloodVfx.Sink.UNDER + 1);
        assertTrue(arena.hero.at.getZ() < 5, "not through the wall: " + arena.hero.at.getZ());
        assertEquals(0, foe.taken(), LITTLE);
        double before = arena.hero.at.getZ();
        arena.look(180, 0); assertTrue(arena.cast("blood_dive")); arena.tick(4);
        arena.hub.cancel(arena.player);
        assertFalse(arena.player.isInvisible()); assertTrue(blow(arena, arena.hero, 5, DamageCause.ENTITY_ATTACK));
        arena.tick(30); assertEquals(before, arena.hero.at.getZ(), LITTLE); assertEquals(0, arena.recorder.models());
        unharmed(arena);
    }

    // ---- 血鞭

    /** All three strokes, one after the other as fast as they come. */
    private static void whip(Arena arena) {
        assertTrue(arena.cast("blood_whip"));
        for (int stroke = 1; stroke < 3; stroke++) { arena.tick(8); assertTrue(arena.again("blood_whip"), "stroke " + stroke); }
        arena.tick(12);
        assertFalse(arena.open("blood_whip"), "three strokes, no more");
    }

    @Test void theEndOfTheWhipBitesAndTheRestOnlySlaps() {
        Arena far = beginner("blood_whip"), near = beginner("blood_whip");
        Fighter boss = far.foe(0, 6.4), close = near.foe(0, 2.5);
        boss.boss = true;
        far.lookAt(boss); near.lookAt(close);
        whip(far); whip(near);
        assertEquals(96, far.hero.health, LITTLE, "one price for three strokes");
        assertEquals(power(far, "blood_whip", 1), boss.taken(), LITTLE); assertEquals(3, pools(far));
        assertEquals(power(near, "blood_whip", 1) * .55, close.taken(), LITTLE); assertEquals(0, pools(near));
        unharmed(far); unharmed(near);
    }

    @Test void everyStrokeSweepsAnotherWay() {
        Arena arena = beginner("blood_whip");
        Fighter middle = arena.foe(0, 6), left = arena.foe(4, 4.5), right = arena.foe(-4, 4.5), behind = arena.foe(0, -4), beyond = arena.foe(0, 9.5), friend = arena.friend(1.2, 5);
        arena.look(0, 5);
        assertTrue(arena.cast("blood_whip")); arena.tick(12);
        assertTrue(left.hits.getFirst().tick() < middle.hits.getFirst().tick() && middle.hits.getFirst().tick() < right.hits.getFirst().tick(), "from the left");
        assertTrue(arena.again("blood_whip")); arena.tick(12);
        assertTrue(left.hits.get(1).tick() > middle.hits.get(1).tick() && middle.hits.get(1).tick() > right.hits.get(1).tick(), "from the right");
        assertTrue(arena.again("blood_whip")); arena.tick(12);
        assertEquals(3, middle.hits.size()); assertEquals(2, left.hits.size(), "the last one comes straight down"); assertEquals(2, right.hits.size());
        for (Fighter spared : new Fighter[]{behind, beyond, friend}) assertEquals(0, spared.taken(), LITTLE);
        unharmed(arena);
    }

    @Test void theWhipWaitsALittleForTheNextPress() {
        Arena arena = beginner("blood_whip");
        Fighter foe = arena.foe(0, 6);
        arena.lookAt(foe); assertTrue(arena.cast("blood_whip"));
        arena.tick(3); assertFalse(arena.again("blood_whip"), "the first stroke has to be done");
        arena.tick(25); assertTrue(arena.open("blood_whip"));
        arena.tick(10); assertFalse(arena.open("blood_whip"));
        arena.tick(15); assertEquals(1, foe.hits.size());
        unharmed(arena);
    }

    // ---- 輸血

    @Test void aThreadFeedsAFriend() {
        Arena arena = beginner("blood_feed");
        Fighter friend = arena.friend(0, 8), foe = arena.foe(1, 10);
        friend.health = 50; arena.lookAt(friend);
        assertTrue(arena.cast("blood_feed")); arena.tick(25);
        assertEquals(96, arena.hero.health, LITTLE, "beat by beat"); assertEquals(55, friend.health, LITTLE);
        arena.tick(40);
        assertEquals(92, arena.hero.health, LITTLE); assertEquals(60, friend.health, LITTLE); assertEquals(0, foe.taken(), LITTLE);
        // Nobody bleeds for somebody who is whole.
        friend.health = 100;
        assertFalse(arena.cast("blood_feed")); assertEquals(92, arena.hero.health, LITTLE);
        unharmed(arena);
    }

    @Test void nobodyBleedsOnForAFriendWhoIsWholeAgain() {
        Arena arena = beginner("blood_feed");
        Fighter friend = arena.friend(0, 8);
        friend.health = 50; arena.lookAt(friend);
        assertTrue(arena.cast("blood_feed")); arena.tick(15);
        assertEquals(98, arena.hero.health, LITTLE);
        friend.health = 100; arena.tick(40);
        assertEquals(98, arena.hero.health, LITTLE); assertEquals(0, arena.recorder.models());
        unharmed(arena);
    }

    @Test void poolsBesideAFriendPayForTheCaster() {
        Arena arena = beginner("blood_feed", "blood_whip");
        Fighter foe = arena.foe(0, 6);
        arena.lookAt(foe); whip(arena);
        assertEquals(3, pools(arena));
        Fighter friend = arena.friend(1.5, 7);
        friend.health = 50; arena.hero.health = 80; arena.lookAt(friend);
        assertTrue(arena.cast("blood_feed")); arena.tick(50);
        assertEquals(0, pools(arena)); assertEquals(78, arena.hero.health, LITTLE, "three pools, one beat of the caster's own"); assertEquals(60, friend.health, LITTLE);
        unharmed(arena);
    }

    @Test void fromAnEnemyTheBloodRunsTheOtherWay() {
        Arena arena = arena();
        Fighter boss = arena.foe(0, 8); boss.boss = true;
        arena.hero.health = 70; arena.lookAt(boss);
        assertTrue(arena.cast("blood_feed")); arena.tick(50);
        assertEquals(power(arena, "blood_feed", 3), boss.taken(), LITTLE); assertEquals(75, arena.hero.health, LITTLE); assertEquals(1, pools(arena));
        unharmed(arena);
    }

    @Test void theThreadTearsBehindAWallAndWhenItIsTooLong() {
        for (boolean wall : new boolean[]{true, false}) {
            Arena arena = beginner("blood_feed");
            Fighter foe = arena.foe(0, 10);
            arena.lookAt(foe); assertTrue(arena.cast("blood_feed")); arena.tick(12);
            double one = power(arena, "blood_feed", 1) / 4;
            assertEquals(one, foe.taken(), LITTLE);
            if (wall) arena.wall(-5, 4, 5, 5, 6); else foe.at.setZ(21);
            arena.tick(60);
            assertEquals(one, foe.taken(), LITTLE); assertEquals(0, pools(arena)); assertEquals(0, arena.recorder.models());
            unharmed(arena);
        }
    }

    // ---- 沸血

    private static double pace(Arena arena) { return arena.player.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).getValue(); }

    @Test void boilingBurnsHealthAndScaldsUntilItIsPutOut() {
        Arena arena = beginner("blood_boil");
        Fighter foe = arena.foe(0, 2.5);
        double usual = pace(arena);
        assertTrue(arena.cast("blood_boil"));
        assertEquals(usual * 1.15, pace(arena), LITTLE);
        assertFalse(arena.again("blood_boil"), "a nervous double press does not put it out");
        arena.tick(8);
        for (int i = 0; i < 6; i++) { arena.basic(foe); arena.basic(foe); arena.tick(12); }
        assertEquals(power(arena, "blood_boil", 1) / 16 * 6, foe.taken(), LITTLE, "once a swing"); assertEquals(2, pools(arena));
        assertEquals(94, arena.hero.health, LITTLE, "one and a half a second");
        assertTrue(arena.again("blood_boil"));
        assertEquals(usual, pace(arena), LITTLE); assertFalse(arena.open("blood_boil"));
        foe.hits.clear(); arena.basic(foe); arena.tick(40);
        assertEquals(0, foe.taken(), LITTLE); assertEquals(94, arena.hero.health, LITTLE);
        unharmed(arena);
    }

    @Test void theFireGoesOutBeforeItKills() {
        Arena arena = beginner("blood_boil");
        double usual = pace(arena);
        arena.hero.health = 12;
        assertFalse(arena.cast("blood_boil"), "too little to boil");
        arena.hero.health = 18;
        assertTrue(arena.cast("blood_boil")); arena.tick(200);
        assertEquals(15, arena.hero.health, .75); assertTrue(arena.hero.health >= 15); assertFalse(arena.open("blood_boil")); assertEquals(usual, pace(arena), LITTLE);
        // At the longest it runs for twelve seconds; whoever is cancelled is slow again at once.
        arena.hero.health = 100;
        assertTrue(arena.cast("blood_boil")); arena.tick(235); assertTrue(arena.open("blood_boil")); arena.tick(10); assertFalse(arena.open("blood_boil"));
        assertTrue(arena.cast("blood_boil")); arena.tick(20); arena.hub.cancel(arena.player);
        assertEquals(usual, pace(arena), LITTLE); double left = arena.hero.health; arena.tick(40); assertEquals(left, arena.hero.health, LITTLE);
        unharmed(arena);
    }

    @Test void aStepIntoATownPutsTheFireOut() {
        Arena arena = beginner("blood_boil");
        double usual = pace(arena); boolean[] town = {false};
        var zones = mock(com.customrpg.managers.WorldZoneManager.class, withSettings().stubOnly());
        when(zones.isSafeZone(any(org.bukkit.Location.class))).thenAnswer(call -> town[0]); when(arena.plugin.getWorldZoneManager()).thenReturn(zones);
        assertTrue(arena.cast("blood_boil")); arena.tick(12); town[0] = true; arena.tick(3); town[0] = false;
        double left = arena.hero.health; arena.tick(40);
        assertEquals(left, arena.hero.health, LITTLE, "it does not go on burning unseen"); assertEquals(usual, pace(arena), LITTLE);
        unharmed(arena);
    }

    /** The small state must not end the great one. */
    @Test void boilingAndTheRopeRunSideBySide() {
        Arena arena = beginner("blood_debt", "blood_boil");
        Fighter foe = arena.foe(0, 6);
        arena.lookAt(foe); arena.hero.health = 60;
        assertTrue(arena.cast("blood_debt")); arena.tick(4); assertTrue(arena.cast("blood_boil")); arena.tick(ALL);
        assertTrue(foe.taken(DamagePool.ULTIMATE) > 4); assertTrue(arena.open("blood_boil"));
        unharmed(arena);
    }

    /** The cooldown is a matter of the real manager: it stands still while the blood boils. */
    @Test void theCooldownBeginsWhenItGoesOff() {
        Arena arena = beginner("blood_boil");
        var skills = mock(com.customrpg.managers.TalentSkillManager.class);
        double[] added = {0};
        doAnswer(call -> { added[0] -= call.<Double>getArgument(2); return null; }).when(skills).reduceCooldown(any(), eq("blood_boil"), anyDouble());
        when(arena.plugin.getTalentSkillManager()).thenReturn(skills);
        assertTrue(arena.cast("blood_boil")); arena.tick(100); assertTrue(arena.again("blood_boil")); arena.tick(60);
        assertEquals(5, added[0], LITTLE);
    }

    // ---- 懸鋸

    @Test void theSawHangsGnawsAndComesHome() {
        Arena arena = arena(), plain = arena.twin().without("blood_blade_hang");
        for (Arena one : new Arena[]{arena, plain}) {
            Fighter foe = one.foe(0, 7);
            one.lookAt(foe); assertTrue(one.cast("blood_blade"));
            while (foe.hits.isEmpty()) one.tick(1);
            assertEquals(one == arena, one.again("blood_blade"));
            one.tick(28);
            assertEquals(power(one, "blood_blade", 3) * (one == arena ? .8 : 1), foe.taken(), LITTLE);
            one.tick(40);
            assertEquals(power(one, "blood_blade", 3) * (one == arena ? 1.3 : 1), foe.taken(), LITTLE);
            assertEquals(0, pools(one), "it still brings its pool home"); assertFalse(one.open("blood_blade"));
            unharmed(one);
        }
    }

    // ---- 凝血

    /** A blow the way the listener deals it: reduced, shared, and then taken. */
    private static void wound(Arena arena, double amount) {
        double[] damage = {amount};
        EntityDamageEvent event = mock(EntityDamageEvent.class);
        when(event.getCause()).thenReturn(DamageCause.ENTITY_ATTACK);
        when(event.getDamage()).thenAnswer(call -> damage[0]); when(event.getFinalDamage()).thenAnswer(call -> damage[0]);
        doAnswer(call -> { damage[0] = call.getArgument(0); return null; }).when(event).setDamage(anyDouble());
        arena.hub.mitigate(event, arena.player, null, amount); arena.hub.share(event, arena.player, null);
        arena.hero.health -= damage[0];
    }

    @Test void partOfTheDamageWaitsAndSeepsOut() {
        Arena arena = arena();
        assertTrue(arena.cast("blood_scale")); arena.tick(5);
        wound(arena, 20);
        assertEquals(86, arena.hero.health, LITTLE); assertTrue(bar(arena, arena.player).contains("凝血 6%"));
        arena.tick(60); assertEquals(83, arena.hero.health, 1);
        arena.tick(70); assertEquals(80, arena.hero.health, LITTLE); assertFalse(bar(arena, arena.player).contains("凝血"));
        // It never kills.
        arena.hero.health = 15; wound(arena, 20); arena.tick(140);
        assertEquals(1, arena.hero.health, 2); assertTrue(arena.hero.health >= 1);
        unharmed(arena);
    }

    @Test void blowsAddUpAPoolWashesThemAwayAndCancellingForgetsThem() {
        Arena arena = arena().without("blood_brim");
        Fighter foe = arena.foe(0, 3);
        assertTrue(arena.cast("blood_scale")); arena.tick(5);
        arena.lookAt(foe); arena.basic(foe); arena.tick(20);
        assertEquals(1, pools(arena));
        arena.hero.health = 100;
        wound(arena, 10); wound(arena, 10);
        assertTrue(bar(arena, arena.player).contains("凝血 6%"));
        for (int x = -2; x <= 2; x++) for (int z = 1; z <= 5 && pools(arena) > 0; z++) { arena.hero.at.setX(x); arena.hero.at.setZ(z); arena.tick(2); }
        assertEquals(0, pools(arena)); assertFalse(bar(arena, arena.player).contains("凝血"));
        double left = arena.hero.health; arena.tick(140);
        assertEquals(left, arena.hero.health, LITTLE, "the pool that washes gives nothing back");
        arena.cast("blood_scale"); wound(arena, 10); arena.hub.cancel(arena.player); left = arena.hero.health; arena.tick(140);
        assertEquals(left, arena.hero.health, LITTLE); assertEquals(0, arena.recorder.models());
        unharmed(arena);
    }

    /** Small blows leave a debt worth less than a pool. Learning the variant must never cost more than it saves. */
    @Test void aPoolGivesBackWhatTheDebtLeavesOfIt() {
        double[] lost = new double[2];
        for (int way = 0; way < 2; way++) {
            Arena arena = arena(); if (way == 1) arena.without("blood_scale_clot");
            Fighter foe = arena.foe(0, 2.2); foe.boss = true; arena.lookAt(foe); arena.hero.maxHealth = 1000; arena.hero.health = 600;
            assertTrue(arena.cast("blood_scale"));
            for (int t = 0; t < 320; t++) {
                arena.hero.at.setX(Math.sin(t * .12) * 1.2); arena.hero.at.setZ(1 + Math.cos(t * .12) * .8);
                if (t < 200 && t % 12 == 0) arena.basic(foe);
                if (t < 200 && t % 20 == 10) arena.blow(foe, 40);
                arena.tick(1);
            }
            lost[way] = 600 - arena.hero.health;
            unharmed(arena);
        }
        assertTrue(lost[0] <= lost[1] + 5, "lost " + lost[0] + " with it, " + lost[1] + " without");
    }

    // ---- 星衛

    private static void missile(Arena arena, double x, double z, double speed, boolean[] struck) {
        Vector way = arena.hero.at.toVector().subtract(new Vector(x, Arena.FLOOR, z)).setY(0).normalize().multiply(speed);
        arena.combat.launch(new org.bukkit.Location(arena.world, x, Arena.FLOOR + 1.2, z), way).onHit((missile, victim) -> { struck[0] = true; return true; });
    }

    @Test void orbsCatchWhatIsShotAtTheirOwner() {
        Arena arena = arena(), plain = arena.twin().without("blood_orbs_guard");
        for (Arena one : new Arena[]{arena, plain}) {
            assertTrue(one.cast("blood_orbs")); one.tick(20);
            for (double speed : new double[]{.5, 1.2, 2.5}) {
                boolean[] struck = {false};
                missile(one, 6, 10, speed, struck); one.tick(40);
                assertEquals(one == plain, struck[0], "at a speed of " + speed);
            }
            assertTrue(bar(one, one.player).contains("血星 " + (one == arena ? 2 : 5)));
            unharmed(one);
        }
        for (int i = 0; i < 2; i++) { missile(arena, 0, 9, 1, new boolean[1]); arena.tick(15); }
        boolean[] last = {false}; missile(arena, 0, 9, 1, last); arena.tick(15);
        assertTrue(last[0], "no orbs left"); assertFalse(arena.open("blood_orbs"));
        unharmed(arena);
    }

    @Test void realArrowsMeetAnOrbFromNearAndFar() {
        for (double far : new double[]{3, 9, 16}) for (double speed : new double[]{1.6, 3}) {
            Arena arena = arena(); Fighter archer = arena.foe(far * .5, far);
            assertTrue(arena.cast("blood_orbs")); arena.tick(10);
            var arrow = arena.arrow(archer, speed); arena.tick(25);
            assertFalse(arrow.struck, "from " + far + " at " + speed); assertTrue(bar(arena, arena.player).contains("血星 4"), "one orb for one arrow");
            unharmed(arena);
        }
    }

    // ---- all together

    /** A minute against one enemy who does not strike back, with these skills. Returns the health gained per second, everything paid already taken off. */
    private static double minute(String... carried) {
        Arena arena = arena();
        Fighter boss = arena.foe(0, 6); boss.boss = true;
        java.util.Map<String, Integer> ready = new java.util.HashMap<>();
        double gained = 0;
        for (int t = 0; t < 1200; t++) {
            // Never full and never empty, so that nothing is wasted.
            arena.hero.health = 50; arena.lookAt(boss);
            if (t % 12 == 0) arena.basic(boss);
            if (t % 9 == 0) arena.again("blood_whip");
            if (t % 10 == 1) for (String id : carried) {
                double wait = arena.tree.talent(id).cooldown() + (id.equals("blood_boil") ? 12 : 0);
                if (ready.getOrDefault(id, 0) <= t && !arena.open(id) && arena.cast(id)) { ready.put(id, t + (int) (wait * 20)); break; }
            }
            arena.tick(1);
            gained += arena.hero.health - 50;
        }
        unharmed(arena);
        return gained / 60;
    }
    @Test void theNewSkillsDoNotMakeTheCircleOfBloodTurnFaster() {
        double before = minute("blood_blade", "blood_pierce", "blood_return", "blood_scale", "blood_bind");
        double now = minute("blood_boil", "blood_whip", "blood_feed", "blood_blade", "blood_return");
        assertTrue(now <= before * 1.5 && now < 1.4, now + " percent a second, with the old skills " + before);
    }
}
