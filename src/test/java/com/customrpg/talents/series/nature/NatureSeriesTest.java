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
