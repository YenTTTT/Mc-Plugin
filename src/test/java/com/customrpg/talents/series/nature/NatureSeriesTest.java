package com.customrpg.talents.series.nature;

import com.customrpg.balance.DamagePool;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** What the gardener promises: plants grow by themselves, skills hasten and carry them, and a bloom is worth what has grown. */
class NatureSeriesTest {
    private static final double LITTLE = 1e-6, WILD = .2;
    /** Seeds thrown with this pitch land around a point this far ahead. */
    private static final double PITCH = 20, AHEAD = 1.62 / Math.tan(Math.toRadians(PITCH));

    /** A beginner: only these talents, each at its first rank. */
    private static Arena beginner(String... known) {
        Arena arena = Arena.of(TalentBranch.NATURE, 0);
        teach(arena, arena.player, known);
        arena.look(0, PITCH);
        return arena;
    }
    private static void teach(Arena arena, Player player, String... known) { for (String id : known) arena.talents.getPlayerTalents(player).setTalentLevel(id, 1); }
    private static String gauge(Arena arena, Player player) { return String.valueOf(arena.hub.of(TalentBranch.NATURE).gauge(player)); }
    private static String gauge(Arena arena) { return gauge(arena, arena.player); }
    private static double power(Arena arena, String talent) { return arena.tree.talent(talent).power(1); }
    private static void clean(Arena arena) { assertTrue(arena.recorder.failures.isEmpty(), () -> String.valueOf(arena.recorder.failures)); assertEquals(0, arena.rejectedModels, "parts that found no place"); }

    @Test void seedsGrowToFlowersAndWaitForAnEnemy() {
        Arena arena = beginner("nature_seed");
        assertTrue(arena.cast("nature_seed")); arena.tick(20);
        assertEquals("§a植物 3", gauge(arena));
        arena.tick(90);
        assertEquals("§a植物 3 §d滿開 3", gauge(arena));
        Fighter foe = arena.foe(0, AHEAD);
        arena.tick(30);
        assertEquals(power(arena, "nature_seed"), foe.taken(), LITTLE);
        assertEquals("null", gauge(arena));
        clean(arena);
    }

    @Test void aFlowerNobodyVisitsBloomsForFriends() {
        Arena arena = beginner("nature_seed");
        Fighter friend = arena.friend(0, AHEAD);
        friend.health = 50;
        assertTrue(arena.cast("nature_seed")); arena.tick(200);
        assertEquals(0, friend.healed, LITTLE);
        arena.tick(90);
        assertTrue(friend.healed > 0, "the bloom heals");
        assertTrue(friend.hits.isEmpty());
        assertEquals("null", gauge(arena));
        clean(arena);
    }

    @Test void aHarvestIsWorthWhatHasGrown() {
        double[] share = {.4, .7, 1}; int[] wait = {20, 60, 97};
        for (int stage = 0; stage < 3; stage++) {
            Arena arena = beginner("nature_seed", "nature_bloom");
            assertTrue(arena.cast("nature_seed")); arena.tick(wait[stage]);
            Fighter foe = arena.foe(0, AHEAD);
            assertTrue(arena.cast("nature_bloom")); arena.tick(20);
            assertEquals(power(arena, "nature_seed") * share[stage] + power(arena, "nature_bloom") * .6, foe.taken(), LITTLE, "stage " + (stage + 1));
            assertFalse(arena.cast("nature_bloom"), "nothing is left to open");
            clean(arena);
        }
    }

    @Test void aSproutDoesNotTakeTheShieldOfAFlowerAway() {
        Arena arena = beginner("nature_bloom", "nature_shelter");
        arena.basic(arena.foe(0, 1)); arena.tick(84);
        arena.basic(arena.foe(0, 2)); arena.tick(2);
        assertEquals("§a植物 2 §d滿開 1", gauge(arena));
        assertTrue(arena.cast("nature_bloom")); arena.tick(12);
        assertEquals(100 * arena.tree.talent("nature_shelter").value("shield", 1), arena.hero.absorption, LITTLE);
        clean(arena);
    }

    @Test void theGarlandHitsWhoeverStandsBetweenTwoFlowers() {
        Arena arena = beginner("nature_bloom");
        Fighter left = arena.foe(-5, 6), right = arena.foe(5, 6), third = arena.foe(5, 9), between = arena.foe(0, 6);
        for (Fighter foe : new Fighter[]{left, right, third}) arena.basic(foe);
        arena.tick(2);
        assertTrue(arena.cast("nature_bloom")); arena.tick(30);
        assertEquals(power(arena, "nature_bloom") * .2 * .6, between.taken(), LITTLE);
        clean(arena);
    }

    @Test void weaponHitsPlantAndHastenOnALoneBoss() {
        Arena slow = beginner("nature_seed"), fast = beginner("nature_seed");
        Fighter calm = slow.foe(0, 3), busy = fast.foe(0, 3);
        calm.boss = busy.boss = true;
        slow.basic(calm); slow.tick(70);
        for (int i = 0; i < 7; i++) { fast.basic(busy); fast.tick(10); }
        assertEquals(0, calm.taken(), LITTLE);
        assertEquals(WILD, busy.taken(), LITTLE, "seven hits make it bloom early");
        slow.tick(70);
        assertEquals(WILD, calm.taken(), LITTLE, "left alone it needs six seconds");
        clean(slow); clean(fast);
    }

    @Test void rainMakesPlantsGrowFasterAndHealsFriends() {
        Arena arena = beginner("nature_seed", "nature_rain");
        Fighter friend = arena.friend(0, AHEAD); friend.health = 50;
        assertTrue(arena.cast("nature_seed")); arena.tick(17);
        assertTrue(arena.cast("nature_rain")); arena.tick(36);
        assertEquals("§a植物 3 §d滿開 3", gauge(arena));
        assertTrue(friend.healed > 0);
        clean(arena);
    }

    @Test void theGardenIsLimitedAndTheOldestPlantMakesRoom() {
        Arena arena = beginner("nature_seed");
        Fighter foe = arena.foe(0, AHEAD);
        assertTrue(arena.cast("nature_seed")); arena.tick(30);
        assertEquals(0, foe.taken(), LITTLE);
        arena.look(90, PITCH);
        assertTrue(arena.cast("nature_seed")); arena.tick(26);
        assertEquals("§a植物 4", gauge(arena));
        assertEquals(2, foe.hits.size(), "two sprouts opened early instead of being lost");
        clean(arena);
    }

    @Test void theVineFeedsWhatItPassesHoldsEnemiesAndPlantsAtItsEnd() {
        Arena arena = beginner("nature_vine");
        Fighter foe = arena.foe(0, 4);
        arena.basic(foe); arena.tick(2);
        arena.look(0, 0);
        assertTrue(arena.cast("nature_vine")); arena.tick(14);
        assertEquals(power(arena, "nature_vine") * .85, foe.taken(), LITTLE);
        assertTrue(arena.hub.controls().held(foe.body));
        arena.tick(16);
        assertEquals("§a植物 2", gauge(arena));
        arena.tick(30);
        assertTrue(gauge(arena).contains("滿開 1"), "the seed on the enemy is one stage ahead: " + gauge(arena));
        clean(arena);
    }

    @Test void theWhirlwindHandsOnTheLargestPlantItMet() {
        Arena arena = beginner("nature_wind");
        Fighter first = arena.foe(0, 3), next = arena.foe(0, 6);
        arena.basic(first); arena.tick(84);
        assertEquals("§a植物 1 §d滿開 1", gauge(arena));
        arena.look(0, 0); assertTrue(arena.cast("nature_wind")); arena.tick(24);
        assertEquals(0, first.hits.stream().filter(hit -> hit.k() > .19).count(), "not open yet");
        assertEquals("§a植物 2 §d滿開 2", gauge(arena));
        assertTrue(next.taken() > 0);
        clean(arena);
    }

    @Test void thePlantOfAFallenEnemyGrowsOnInTheGround() {
        Arena arena = beginner("nature_seed");
        Fighter victim = arena.foe(0, 3);
        arena.basic(victim); arena.tick(50);
        arena.kill(victim); arena.tick(2);
        assertEquals("§a植物 1", gauge(arena));
        Fighter heir = arena.foe(0, 3.5);
        arena.tick(70);
        assertEquals(WILD, heir.taken(), LITTLE);
        clean(arena);
    }

    @Test void twoGardenersKeepTheirOwnPlants() {
        Arena arena = beginner("nature_seed", "nature_bloom");
        Fighter friend = arena.friend(1, 0); Player other = (Player) friend.body;
        teach(arena, other, "nature_seed", "nature_bloom");
        Fighter foe = arena.foe(0, 4);
        arena.basic(foe); arena.hub.basicHit(other, foe.body, 20); arena.tick(2);
        assertEquals("§a植物 1", gauge(arena)); assertEquals("§a植物 1", gauge(arena, other));
        assertTrue(arena.cast("nature_bloom")); arena.tick(10);
        assertEquals("null", gauge(arena)); assertEquals("§a植物 1", gauge(arena, other));
        arena.hub.cancel(other); arena.tick(160);
        assertEquals("null", gauge(arena, other));
        assertEquals(WILD * .4 + power(arena, "nature_bloom") * .2, foe.taken(), LITTLE, "the second seed died with its gardener");
        assertTrue(friend.hits.isEmpty());
        clean(arena);
    }

    @Test void crouchingOnTheMushroomThrowsFriendsButNobodyElse() {
        Arena arena = beginner("nature_mushroom");
        arena.hero.at.setZ(2); arena.look(0, 80);
        Fighter friend = arena.friend(0, 2.5);
        assertTrue(arena.cast("nature_mushroom")); arena.tick(12);
        assertTrue(friend.at.getY() < Arena.FLOOR + .1, "nobody is thrown unasked");
        arena.crouch(true);
        assertTrue(arena.hero.velocity.getY() > 1);
        arena.tick(5);
        assertTrue(arena.hero.at.getY() > Arena.FLOOR + 2);
        arena.tick(120);
        arena.crouch(true);
        assertTrue(arena.hero.velocity.getY() < .5, "the mushroom is gone");
        clean(arena);
    }

    // ---- the dandelion

    private static double high(Arena arena) { return arena.hero.at.getY() - Arena.FLOOR; }

    @Test void theDandelionCarriesItsRiderAndSowsTheWay() {
        Arena arena = beginner("nature_drift"); arena.look(0, 0);
        assertTrue(arena.cast("nature_drift")); arena.tick(17);
        assertTrue(high(arena) > 4.3 && high(arena) < 5.6, "up: " + high(arena));
        assertTrue(arena.flying(), "the server must not take it for cheating");
        double start = arena.hero.at.getZ();
        arena.tick(50);
        double way = arena.hero.at.getZ() - start;
        assertTrue(way > 9 && way < 13, "about five blocks a second: " + way);
        arena.tick(8); assertEquals("§a植物 3", gauge(arena).substring(0, 6)); arena.tick(80);
        assertFalse(arena.flying()); assertFalse(arena.hub.flight().lent(arena.player));
        clean(arena);
    }

    @Test void whoLooksDownStaysAboveTheEnemyAndRainsOnHim() {
        Arena arena = beginner("nature_drift"); arena.look(0, 0);
        Fighter foe = arena.foe(0, 3); foe.boss = true;
        assertTrue(arena.cast("nature_drift")); arena.tick(18);
        for (int i = 0; i < 100; i++) { arena.look(0, foe.at.distance(arena.hero.at) < 7 && arena.hero.at.getZ() > 2 ? 90 : 40); arena.tick(1); }
        assertTrue(arena.hero.at.getZ() < 6, "it hangs still: " + arena.hero.at.getZ());
        arena.tick(140);
        double power = power(arena, "nature_drift");
        assertTrue(foe.taken() > power * .7 && foe.taken() < power * 1.3, "all parachutes on one: " + foe.taken());
        clean(arena);
    }

    @Test void crouchingLetsGoAndTheFallIsSoft() {
        Arena arena = beginner("nature_drift"); arena.look(0, 0);
        assertTrue(arena.cast("nature_drift")); arena.tick(30);
        arena.crouch(true);
        assertFalse(arena.flying());
        var fall = org.mockito.Mockito.mock(org.bukkit.event.entity.EntityDamageEvent.class);
        org.mockito.Mockito.when(fall.getCause()).thenReturn(org.bukkit.event.entity.EntityDamageEvent.DamageCause.FALL);
        org.mockito.Mockito.when(fall.getEntity()).thenReturn(arena.player);
        arena.hub.flight().onFall(fall);
        org.mockito.Mockito.verify(fall).setCancelled(true);
        double at = arena.hero.at.getZ(); arena.tick(60);
        assertTrue(high(arena) < .1); assertTrue(arena.hero.at.getZ() - at < 4);
        clean(arena);
    }

    @Test void aCeilingIsLookedForFirst() {
        Arena low = beginner("nature_drift"), hall = beginner("nature_drift");
        low.walls.add(new org.bukkit.util.BoundingBox(-9, Arena.FLOOR + 2.2, -9, 9, Arena.FLOOR + 3, 9));
        assertFalse(low.cast("nature_drift")); assertFalse(low.flying());
        hall.walls.add(new org.bukkit.util.BoundingBox(-30, Arena.FLOOR + 5, -30, 30, Arena.FLOOR + 6, 30));
        hall.look(0, 0); assertTrue(hall.cast("nature_drift"));
        for (int i = 0; i < 90; i++) { hall.tick(1); assertTrue(high(hall) + 1.8 < 5, "its rider bumps his head: " + high(hall)); }
        clean(hall);
    }

    @Test void itLiftsOffOutOfTheWaterAndEndsInIt() {
        Arena arena = beginner("nature_drift"); arena.look(0, 0);
        arena.hero.memory.put("InWater", true);
        assertTrue(arena.cast("nature_drift")); arena.tick(10); arena.hero.memory.put("InWater", false); arena.tick(10);
        assertTrue(arena.hero.at.getY() > Arena.FLOOR + 3, "up to " + arena.hero.at.getY()); assertTrue(arena.flying());
        arena.hero.memory.put("InWater", true); arena.tick(2);
        assertFalse(arena.flying());
        arena.tick(60); clean(arena);
    }

    @Test void aRideDoesNotBreakTheWorldTree() {
        Fighter[] host = new Fighter[1];
        Arena arena = parasite(host, "nature_drift");
        arena.tick(20); assertTrue(arena.cast("nature_drift")); arena.tick(40);
        assertTrue(gauge(arena).contains("世界樹"), gauge(arena)); assertTrue(arena.again(SEED));
        arena.hub.cancel(arena.player);
        assertFalse(arena.flying()); arena.tick(20);
        assertEquals(0, arena.recorder.models()); clean(arena);
    }

    // ---- the flytrap

    private static double chewed(Arena arena, double worth) { return power(arena, "nature_trap") * worth * .8; }

    @Test void theFlytrapGrowsSwallowsAndSpitsOut() {
        double[] worth = {.72, .86, 1}; int[] wait = {14, 60, 100}, held = {20, 28, 36};
        for (int stage = 0; stage < 3; stage++) {
            Arena arena = beginner("nature_trap");
            assertTrue(arena.cast("nature_trap")); arena.tick(wait[stage]);
            Fighter foe = arena.foe(1, AHEAD), other = arena.foe(-1.5, AHEAD);
            arena.tick(6);
            assertTrue(arena.hub.controls().held(foe.body)); assertFalse(arena.hub.controls().held(other.body), "one mouth, one meal");
            int ticks = 0; while (arena.hub.controls().held(foe.body)) { arena.tick(1); ticks++; }
            assertTrue(Math.abs(ticks - held[stage]) <= 6, "held for " + ticks);
            arena.tick(3);
            assertEquals(3, foe.hits.size()); assertEquals(chewed(arena, worth[stage]), foe.taken(), LITTLE, "stage " + (stage + 1));
            assertEquals("§a植物 1", gauge(arena), "a seed in him, the trap is gone");
            assertTrue(other.hits.isEmpty()); clean(arena);
        }
    }

    @Test void aBossIsBittenButNotHeld() {
        Arena arena = beginner("nature_trap");
        Fighter boss = arena.foe(0, AHEAD); boss.boss = true;
        assertTrue(arena.cast("nature_trap")); arena.tick(60);
        assertFalse(arena.hub.controls().held(boss.body));
        assertEquals(3, boss.hits.size()); assertEquals(chewed(arena, .72), boss.taken(), LITTLE);
        assertEquals("§a植物 1", gauge(arena));
        clean(arena);
    }

    @Test void aHarvestMakesTheTrapSnapAtEverybody() {
        Arena arena = beginner("nature_trap", "nature_bloom");
        assertTrue(arena.cast("nature_trap")); arena.tick(20);
        assertFalse(arena.cast("nature_bloom"), "nobody near: it stays as it is"); assertEquals("§a植物 1", gauge(arena));
        Fighter[] all = {arena.foe(2.6, AHEAD), arena.foe(-2.6, AHEAD), arena.foe(0, AHEAD + 2.6)};
        Fighter far = arena.foe(0, AHEAD + 5);
        arena.tick(4); assertEquals(0, all[0].hits.size());
        assertTrue(arena.cast("nature_bloom")); arena.tick(4);
        for (Fighter foe : all) assertTrue(arena.hub.controls().held(foe.body));
        arena.tick(60);
        assertEquals(chewed(arena, .72) * (1 + .6 + .6), all[0].taken() + all[1].taken() + all[2].taken(), LITTLE);
        assertTrue(far.hits.isEmpty()); clean(arena);
    }

    @Test void theTrapTakesAPlaceInTheGardenAndGoesAfterItsTime() {
        Arena arena = beginner("nature_trap", "nature_seed");
        assertTrue(arena.cast("nature_trap")); arena.tick(20);
        arena.look(90, PITCH); assertTrue(arena.cast("nature_seed")); arena.tick(20);
        assertTrue(gauge(arena).startsWith("§a植物 4"), gauge(arena));
        arena.look(180, PITCH); assertTrue(arena.cast("nature_seed")); arena.tick(20);
        assertTrue(gauge(arena).startsWith("§a植物 4"), "the oldest made room: " + gauge(arena));
        Fighter late = arena.foe(0, AHEAD); arena.tick(30); assertTrue(late.hits.isEmpty(), "it was the trap");
        Arena alone = beginner("nature_trap");
        assertTrue(alone.cast("nature_trap")); alone.tick(290); assertTrue(gauge(alone).startsWith("§a植物 1"), gauge(alone));
        alone.tick(40); assertEquals("null", gauge(alone)); assertEquals(0, alone.recorder.models());
        clean(arena); clean(alone);
    }

    @Test void whoDiesOrBreaksFreeInTheMouthLeavesNothingBehind() {
        Arena arena = beginner("nature_trap");
        assertTrue(arena.cast("nature_trap")); arena.tick(14);
        Fighter victim = arena.foe(0, AHEAD); arena.tick(6);
        arena.kill(victim); arena.tick(40);
        assertEquals("null", gauge(arena)); assertEquals(0, arena.recorder.models());
        assertTrue(arena.cast("nature_trap")); arena.tick(14);
        Fighter slippery = arena.foe(0, AHEAD); arena.tick(6);
        arena.hub.controls().cleanse(slippery.body); arena.tick(2);
        assertEquals(chewed(arena, .72), slippery.taken(), LITTLE, "the rest of the meal comes at once");
        arena.tick(30); clean(arena);
    }

    // ---- the treant

    private static com.customrpg.talents.runtime.Summons.Summon treant(Arena arena) { return arena.hub.summons().of(arena.player, "nature_treant").stream().findFirst().orElse(null); }
    /** One plant of this age at the place the hero looks at, and nothing else. */
    private static Arena planted(int age) {
        Arena arena = beginner("nature_treant", "nature_seed", "nature_bloom");
        assertTrue(arena.cast("nature_seed")); arena.tick(age);
        return arena;
    }

    @Test void theTreantIsAsStrongAsThePlantWasOldAndComesBackInBloom() {
        double last = 0;
        for (int age : new int[]{20, 60, 100}) {
            Arena arena = planted(age);
            Fighter boss = arena.foe(0, 11); boss.boss = true;
            assertTrue(arena.cast("nature_treant"));
            assertTrue(gauge(arena).contains("植物 2"), "it has left its place: " + gauge(arena)); assertTrue(gauge(arena).contains("樹人"));
            arena.tick(16); assertNotNull(treant(arena));
            arena.tick(120);
            double blow = boss.hits.getFirst().k();
            assertTrue(blow > last, "every stage hits harder: " + blow); last = blow;
            assertTrue(gauge(arena).contains("植物 3"), "a sprout in its footprint: " + gauge(arena));
            arena.tick(104);
            assertNull(treant(arena)); assertTrue(gauge(arena).contains("滿開"), gauge(arena)); assertFalse(gauge(arena).contains("樹人"));
            clean(arena);
        }
        assertEquals(1.3 * .17, last, LITTLE);
    }

    @Test void aSaplingComesWithoutAPlantAndABossTakesWhatIsWritten() {
        Arena arena = beginner("nature_treant");
        Fighter boss = arena.foe(0, 4); boss.boss = true; arena.lookAt(boss);
        assertTrue(arena.cast("nature_treant")); arena.tick(420);
        double power = power(arena, "nature_treant");
        assertTrue(boss.taken() > power * .7 && boss.taken() < power * 1.5, "took " + boss.taken());
        clean(arena);
    }

    @Test void aTreantCalledAgainAndAgainStopsGrowing() {
        Arena arena = beginner("nature_treant");
        for (int i = 0; i < 6; i++) { assertTrue(arena.cast("nature_treant")); arena.tick(360); }
        Fighter foe = arena.foe(0, AHEAD); arena.tick(40);
        assertEquals(.4 * power(arena, "nature_treant"), foe.taken(), LITTLE);
        clean(arena);
    }

    @Test void theTreantFollowsTheWeaponOfItsGardener() {
        Arena arena = planted(60);
        Fighter near = arena.foe(0, 8), wanted = arena.foe(7, 6);
        assertTrue(arena.cast("nature_treant")); arena.tick(18);
        arena.basic(wanted); arena.tick(30);
        assertSame(wanted.body, treant(arena).target);
        arena.tick(90);
        assertTrue(wanted.hits.size() > near.hits.size());
        clean(arena);
    }

    @Test void aFelledTreantLeavesASproutAndItsPlaceIsKept() {
        Arena arena = planted(100);
        assertTrue(arena.cast("nature_treant")); arena.tick(20);
        arena.look(90, PITCH); assertTrue(arena.cast("nature_seed")); arena.tick(20);
        assertTrue(gauge(arena).contains("植物 3"), "one of four places is kept: " + gauge(arena));
        Fighter body = arena.fighters.stream().filter(f -> f.body == treant(arena).body).findFirst().orElseThrow();
        arena.kill(body); arena.tick(2);
        assertTrue(gauge(arena).contains("植物 4"), gauge(arena)); assertFalse(gauge(arena).contains("樹人"));
        arena.tick(30); clean(arena);
    }

    @Test void twoTreantsOfTwoGardenersAndAnEndForOne() {
        Arena arena = beginner("nature_treant");
        Fighter friend = arena.friend(4, 0); Player other = (Player) friend.body; teach(arena, other, "nature_treant");
        friend.at.setPitch((float) PITCH);
        assertTrue(arena.cast("nature_treant")); assertTrue(arena.hub.cast(other, arena.tree.talent("nature_treant"), 1)); arena.tick(30);
        arena.hub.cancel(arena.player); arena.tick(5);
        assertNull(treant(arena)); assertEquals("null", gauge(arena));
        assertEquals(1, arena.hub.summons().of(other).size()); assertTrue(gauge(arena, other).contains("樹人"));
        clean(arena);
    }

    // ---- variants

    @Test void petalsCutOpenWhatTheyMakeRipe() {
        for (boolean learned : new boolean[]{false, true}) {
            Arena arena = beginner("nature_petal"); if (learned) teach(arena, arena.player, "nature_petal_burst");
            Fighter foe = arena.foe(0, 5); foe.boss = true; arena.look(0, 0);
            arena.basic(foe); arena.tick(50);
            assertTrue(arena.cast("nature_petal")); arena.tick(16);
            double first = power(arena, "nature_petal") * .65, seed = Math.max(WILD, power(arena, "nature_petal") * .35);
            assertEquals(first + (learned ? seed : 0), foe.taken(), LITTLE, "a bud becomes a flower and opens at once");
            assertEquals(learned ? "null" : "§a植物 1 §d滿開 1", gauge(arena));
            arena.tick(16);
            if (learned) assertEquals("§a植物 1", gauge(arena), "a sprout where its petals fell");
            clean(arena);
        }
    }

    @Test void flowersInTheRainBearFruitForWhoeverWalksOverIt() {
        Arena arena = beginner("nature_seed", "nature_rain", "nature_rain_fruit");
        assertTrue(arena.cast("nature_seed")); arena.tick(100);
        assertTrue(arena.cast("nature_rain")); arena.tick(110);
        Fighter friend = arena.friend(0, AHEAD); friend.health = 50;
        for (int i = 0; i < 40; i++) { double a = i * .3; friend.at.setX(Math.sin(a) * 1.8); friend.at.setZ(AHEAD + Math.cos(a) * 1.8); arena.tick(1); }
        assertEquals(9, friend.healed, .01, "three flowers, three pairs of cherries");
        arena.tick(260); assertEquals(0, arena.recorder.models()); clean(arena);
    }

    @Test void aFlowerOnAnEnemyBearsBeforeItBlooms() {
        double[] healed = new double[2];
        for (int with = 0; with < 2; with++) {
            Arena arena = with == 1 ? beginner("nature_rain", "nature_rain_fruit") : beginner("nature_rain");
            Fighter foe = arena.foe(0, AHEAD);
            arena.basic(foe); arena.tick(104);
            assertTrue(arena.cast("nature_rain")); arena.tick(40);
            Fighter friend = arena.friend(0, AHEAD); friend.health = 50;
            for (int i = 0; i < 40; i++) { double a = i * .3; friend.at.setX(Math.sin(a) * 1.1); friend.at.setZ(AHEAD + Math.cos(a) * 1.1); arena.tick(1); }
            healed[with] = friend.healed;
            clean(arena);
        }
        assertEquals(3, healed[1] - healed[0], .01, "one pair of cherries");
    }

    @Test void theVineComesBackWithWhomItHolds() {
        Arena arena = beginner("nature_vine", "nature_vine_reel"); arena.look(0, 0);
        Fighter first = arena.foe(0, 7), second = arena.foe(.6, 9), boss = arena.foe(-.5, 8); boss.boss = true;
        assertTrue(arena.cast("nature_vine")); arena.tick(24);
        double before = first.taken(), power = power(arena, "nature_vine");
        assertTrue(arena.open("nature_vine")); assertTrue(arena.again("nature_vine")); arena.tick(12);
        assertTrue(first.at.distance(arena.hero.at) < 3.2, "brought to " + first.at.distance(arena.hero.at)); assertTrue(second.at.distance(arena.hero.at) < 3.6);
        assertTrue(boss.at.getZ() > 6, "too heavy: " + boss.at.getZ());
        assertEquals(power * .2, first.taken() - before, LITTLE);
        assertFalse(arena.open("nature_vine"));
        Arena slow = beginner("nature_vine", "nature_vine_reel"); slow.look(0, 0); slow.foe(0, 7);
        assertTrue(slow.cast("nature_vine")); slow.tick(85); assertFalse(slow.open("nature_vine"), "three seconds are over");
        clean(arena); clean(slow);
    }

    @Test void nobodyIsReeledInTwice() {
        Arena arena = beginner("nature_vine", "nature_vine_reel"); arena.look(0, 0);
        Fighter first = arena.foe(0, 3), second = arena.foe(0, 6), third = arena.foe(0, 9);
        assertTrue(arena.cast("nature_vine"));
        for (int t = 0; t < 60; t++) { arena.tick(1); if (arena.open("nature_vine")) arena.again("nature_vine"); }
        double power = power(arena, "nature_vine");
        assertEquals(power * (.85 + .2), first.taken(), LITTLE);
        assertTrue(second.at.getZ() < 3.5 && third.at.getZ() < 3.5, "whom it caught later comes too: " + second.at.getZ() + ", " + third.at.getZ());
        clean(arena);
    }

    // ---- the ultimate

    private static final String SEED = "nature_worldseed";
    private static Arena parasite(Fighter[] host, String... more) {
        Arena arena = beginner(more); teach(arena, arena.player, SEED);
        host[0] = arena.foe(0, 4); arena.lookAt(host[0]);
        assertTrue(arena.cast(SEED)); arena.tick(12);
        assertTrue(gauge(arena).contains("世界樹 1/5"), gauge(arena));
        return arena;
    }
    private static int stage(Arena arena) { return arena.hub.of(TalentBranch.NATURE).gauge(arena.player) == null ? 0 : gauge(arena).charAt(gauge(arena).indexOf('/') - 1) - '0'; }
    private static double reaped(Fighter foe) { return foe.taken(DamagePool.ULTIMATE); }
    /** Everybody strikes together, each worth one second of the gardener a second, until the tree is full. In seconds. */
    private static double rhythm(int people) {
        Fighter[] host = new Fighter[1];
        Arena arena = parasite(host); host[0].boss = true;
        for (int t = 1; t <= 260; t++) {
            if (t % 10 == 0) host[0].health -= 50 * people;
            arena.tick(1);
            if (stage(arena) == 5) return t / 20.0;
        }
        return 99;
    }

    @Test void theSeedFeedsOnWhateverTheHostLoses() {
        double alone = rhythm(1), party = rhythm(5);
        assertTrue(alone > 7.5 && alone < 10.5, "alone with nothing but the weapon: " + alone);
        assertTrue(party > 3 && party < alone * .6, "five of them: " + party);
    }

    @Test void aLoneGardenerWithSkillsFillsTheTreeInSevenToNineSeconds() {
        Arena arena = Arena.of(TalentBranch.NATURE);
        Fighter boss = arena.foe(0, 3); boss.boss = true; arena.lookAt(boss);
        assertTrue(arena.cast(SEED)); arena.tick(9);
        java.util.Map<String, Integer> ready = new java.util.HashMap<>();
        int full = 0;
        for (int t = 1, next = 5; t < 260 && full == 0; t++) {
            arena.lookAt(boss);
            if (t % 12 == 0) arena.strike(boss);
            if (t >= next) for (var talent : arena.tree.talents().values()) {
                if (!talent.type().castable() || talent.ultimate() || ready.getOrDefault(talent.id(), 0) > t || !arena.cast(talent.id())) continue;
                ready.put(talent.id(), t + (int) (talent.cooldown() * 20)); next = t + 30;
                break;
            }
            arena.tick(1);
            if (stage(arena) == 5) full = t;
        }
        System.out.println("rhythm: weapon and skills " + full / 20.0 + " s, weapon alone " + rhythm(1) + " s, five players " + rhythm(5) + " s");
        assertTrue(full >= 130 && full <= 185, "full after " + full / 20.0 + " s");
        arena.tick(60);
        assertEquals(power(arena, SEED), reaped(boss), LITTLE, "at full growth it falls by itself");
        clean(arena);
    }

    @Test void theSecondPressHarvestsAndWaitingPays() {
        Fighter[] host = new Fighter[1];
        Arena arena = parasite(host);
        assertFalse(arena.again(SEED), "too early"); arena.tick(40);
        assertTrue(arena.again(SEED)); arena.tick(40);
        assertEquals(power(arena, SEED) * .25, reaped(host[0]), LITTLE);
        assertFalse(arena.open(SEED)); assertEquals(0, stage(arena));
        double last = 1.5, step = 0;
        for (int stage = 2; stage <= 5; stage++) {
            Arena later = parasite(host);
            for (int t = 0; t < 230 && stage(later) < stage; t++) { if (t % 10 == 0) host[0].health -= 50; later.tick(1); }
            assertTrue(later.open(SEED)); assertTrue(later.again(SEED)); later.tick(40);
            double worth = reaped(host[0]);
            assertTrue(worth - last > step, "every stage adds more than the one before: " + worth);
            step = worth - last; last = worth; clean(later);
        }
        assertEquals(power(arena, SEED), last, LITTLE);
        clean(arena);
    }

    @Test void anIdleSeedIsReapedAfterItsTimeAndDoesNotFeedOnItself() {
        Fighter[] host = new Fighter[1];
        Arena arena = parasite(host); host[0].boss = true;
        arena.tick(300);
        assertEquals(1, host[0].hits.size()); assertEquals(1.5, reaped(host[0]), LITTLE);
        assertEquals("null", gauge(arena)); assertEquals(0, arena.recorder.models());
        clean(arena);
    }

    @Test void theHarvestOpensWhatIsPlantedAroundAndHealsFriends() {
        Fighter[] host = new Fighter[1];
        Arena arena = parasite(host, "nature_seed");
        Fighter near = arena.friend(3, 4), far = arena.friend(14, 4); near.health = far.health = 50;
        arena.tick(40); arena.look(0, 22);
        assertTrue(arena.cast("nature_seed")); arena.tick(20);
        assertTrue(gauge(arena).contains("植物 3"), gauge(arena));
        assertTrue(arena.again(SEED)); arena.tick(40);
        assertEquals(power(arena, "nature_seed"), host[0].taken(DamagePool.TALENT), LITTLE, "sprouts count as flowers");
        assertEquals("null", gauge(arena));
        assertTrue(near.healed >= 4 && near.healed < 12, "healed " + near.healed); assertEquals(0, far.healed, LITTLE); assertTrue(near.hits.isEmpty());
        clean(arena);
    }

    @Test void theSeedLeapsWithItsStageAndLeavesFruits() {
        Fighter[] host = new Fighter[1];
        Arena arena = parasite(host);
        Fighter heir = arena.foe(5, 6), distant = arena.foe(0, 17), friend = arena.friend(0, 4);
        while (stage(arena) < 3) { host[0].health -= 40; arena.tick(5); }
        friend.health = 50;
        arena.kill(host[0]); arena.tick(30);
        assertEquals(3, stage(arena));
        assertTrue(friend.healed >= 5, "a fruit heals who walks over it: " + friend.healed);
        assertTrue(arena.again(SEED), "still open after the leap"); arena.tick(30);
        assertTrue(reaped(heir) > 3 && reaped(heir) < 3.6, "the third stage: " + reaped(heir)); assertEquals(0, reaped(distant), LITTLE);
        clean(arena);
    }

    @Test void aHostThatFallsDuringTheHarvestDoesNotTakeItAlong() {
        Fighter[] host = new Fighter[1];
        Arena arena = parasite(host);
        Fighter beside = arena.foe(1.5, 4.5);
        arena.tick(40); assertTrue(arena.again(SEED)); arena.tick(3); arena.kill(host[0]); arena.tick(40);
        assertEquals(1.5, reaped(beside), LITTLE);
        clean(arena);
    }

    @Test void withoutAnHeirTheSeedWaitsOnTheGroundAndWithers() {
        Fighter[] host = new Fighter[1];
        Arena arena = parasite(host);
        arena.tick(40); arena.kill(host[0]); arena.tick(40);
        assertTrue(gauge(arena).startsWith("§7世界樹 1/5"), gauge(arena));
        assertTrue(arena.again(SEED)); assertTrue(arena.open(SEED), "nothing to reap, nothing lost");
        Fighter late = arena.foe(6, 4); arena.tick(24);
        assertTrue(gauge(arena).startsWith("§d世界樹"), gauge(arena));
        arena.kill(late); arena.tick(110);
        assertEquals("null", gauge(arena)); assertFalse(arena.open(SEED));
        arena.tick(260);
        assertEquals(0, arena.recorder.models(), "fruits do not lie there for ever");
        clean(arena);
    }

    @Test void aSwarmOfDyingHostsCannotCarryTheSeedForEver() {
        Fighter[] host = new Fighter[1];
        Arena arena = parasite(host);
        int t = 0;
        for (; t < 600 && stage(arena) > 0; t += 15) { for (Fighter foe : java.util.List.copyOf(arena.fighters)) if (foe != arena.hero && !foe.dead()) arena.kill(foe); arena.foe(t % 2 * 2, 5); arena.tick(15); }
        assertTrue(t <= 320, "still alive after " + t); assertTrue(arena.worstModels <= 128);
        clean(arena);
    }

    @Test void twoGardenersOnOneHost() {
        Arena arena = beginner(SEED);
        Fighter friend = arena.friend(3, 0), host = arena.foe(0, 4); host.boss = true;
        Player other = (Player) friend.body; teach(arena, other, SEED);
        arena.lookAt(host); friend.at.setYaw((float) Math.toDegrees(Math.atan2(3, 4))); friend.at.setPitch(9);
        assertTrue(arena.cast(SEED)); assertTrue(arena.hub.cast(other, arena.tree.talent(SEED), 1));
        arena.tick(60);
        assertTrue(arena.again(SEED)); arena.tick(20); host.health -= 50; arena.tick(60);
        assertEquals(1.5, reaped(host), LITTLE);
        assertTrue(gauge(arena, other).contains("世界樹 2/5"), "the harvest of one is food for the other: " + gauge(arena, other));
        arena.hub.cancel(other); arena.tick(200);
        assertEquals("null", gauge(arena, other)); assertEquals(1.5, reaped(host), LITTLE, "the second tree died with its gardener");
        assertEquals(0, arena.recorder.models()); assertTrue(friend.hits.isEmpty());
        clean(arena);
    }

    @Test void theSeedHoldsOnToAGiantInTheAir() {
        Arena arena = beginner(SEED);
        Fighter dragon = arena.foe(0, 9); dragon.boss = true; dragon.width = 4; dragon.height = 4; dragon.at.setY(Arena.FLOOR + 5); dragon.body.setGravity(false);
        arena.lookAt(dragon);
        assertTrue(arena.cast(SEED));
        for (int t = 0; t < 200; t++) { dragon.at.add(.05, 0, 0); if (t % 10 == 0) dragon.health -= 60; arena.tick(1); }
        assertTrue(stage(arena) >= 4, gauge(arena));
        assertTrue(arena.again(SEED)); arena.tick(60);
        assertTrue(reaped(dragon) > 4);
        clean(arena);
    }

    @Test void tenFlowersAtOnceFitIntoOneEffect() {
        Arena arena = beginner("nature_bloom");
        for (int i = 0; i < 12; i++) arena.basic(arena.foe(-8 + i * 1.5, 6 + i % 3 * 2));
        arena.tick(5);
        assertTrue(arena.cast("nature_bloom")); arena.tick(50);
        assertEquals("§a植物 2", gauge(arena));
        clean(arena);
    }
}
