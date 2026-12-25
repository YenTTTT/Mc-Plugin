package com.customrpg.talents.series.nature;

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

    @Test void theWorldTreeOpensEverythingAndWorksOnALoneBoss() {
        Arena arena = beginner("nature_tree", "nature_seed");
        Fighter boss = arena.foe(0, AHEAD); boss.boss = true;
        assertTrue(arena.cast("nature_seed")); arena.tick(17);
        assertTrue(arena.cast("nature_tree")); arena.tick(NatureVfx.Tree.CROWN + 26);
        assertFalse(gauge(arena).contains("3"), gauge(arena));
        assertTrue(boss.taken() > power(arena, "nature_seed") + power(arena, "nature_tree") * .3, "seeds count in full: " + boss.taken());
        arena.tick(160);
        assertTrue(boss.taken() > power(arena, "nature_tree") * .8, "only " + boss.taken());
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
