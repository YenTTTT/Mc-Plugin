package com.customrpg.mobs;

import com.customrpg.mobs.MobLoot.Drop;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.*;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;

class MobLootTest {
    /** Dice that always fall the same way: 0 is the smallest number everywhere, .999 the greatest. */
    private record Loaded(double face) implements RandomGenerator {
        @Override public long nextLong() { throw new AssertionError("Only whole rolls are expected"); }
        @Override public double nextDouble() { return face; }
        @Override public int nextInt(int bound) { return (int) (face * bound); }
        @Override public int nextInt(int from, int to) { return from + (int) (face * (to - from)); }
    }
    private static final MobKind PLAIN = TestKinds.kind("plain", "lines: [dawn]\ndrops: ['vanilla:bone*2-5@0.5', 'material:mist_silk']"),
            ELITE = TestKinds.kind("great", "tier: elite\nlines: [dawn]\ndrops: ['weapon:mist_fang@0.15']"), BOSS = TestKinds.kind("king", "tier: boss\nlines: [ember]");

    @ParameterizedTest @CsvSource({"1,1", "7,1", "8,2", "17,2", "18,3", "27,3", "28,4", "37,4", "38,5", "47,5", "48,6", "57,6", "58,7", "60,7"})
    void aLevelFeedsOneTierOfGear(int level, int tier) { assertEquals(tier, MobLoot.tier(level)); }

    @ParameterizedTest @CsvSource({"dawn,1,1", "dawn,7,6", "deep,1,3", "deep,5,5", "ember,2,4", "ember,7,6", "nameless,6,7", "nameless,7,7"})
    void aLineGivesTheNearestTierItHas(String line, int wanted, int given) { assertEquals("material:" + line + "_essence_t" + given, MobLoot.essence(line, wanted)); }

    @Test void luckDecidesWhatAnOrdinaryMonsterLeaves() {
        assertEquals(Set.of(new Drop("material:dawn_essence_t2", 1), new Drop("material:binding_t2", 1), new Drop("vanilla:emerald", 1), new Drop("vanilla:bone", 2), new Drop("material:mist_silk", 1)),
                Set.copyOf(MobLoot.roll(PLAIN, 10, new Loaded(0))));
        assertEquals(List.of(new Drop("material:mist_silk", 1)), MobLoot.roll(PLAIN, 10, new Loaded(.999)), "What has no chance written down always falls");
    }
    @Test void theChancesOfOrdinaryMonstersAreKept() {
        Map<String, Integer> seen = new HashMap<>();
        var dice = new Random(7);
        for (int i = 0; i < 40_000; i++) for (Drop drop : MobLoot.roll(PLAIN, 10, dice)) seen.merge(drop.ref(), 1, Integer::sum);
        assertEquals(.35, seen.get("material:dawn_essence_t2") / 40_000.0, .01);
        assertEquals(.35, seen.get("material:binding_t2") / 40_000.0, .01);
        assertEquals(.25, seen.get("vanilla:emerald") / 40_000.0, .01);
        assertEquals(.5, seen.get("vanilla:bone") / 40_000.0, .01);
    }
    @Test void elitesAndBossesAlwaysPay() {
        assertEquals(Set.of(new Drop("material:dawn_essence_t3", 2), new Drop("material:binding_t3", 1), new Drop("vanilla:emerald", 3), new Drop("weapon:mist_fang", 1)), Set.copyOf(MobLoot.roll(ELITE, 20, new Loaded(0))));
        assertEquals(Set.of(new Drop("material:dawn_essence_t3", 3), new Drop("material:binding_t3", 2), new Drop("vanilla:emerald", 6)), Set.copyOf(MobLoot.roll(ELITE, 20, new Loaded(.999))));
        assertEquals(Set.of(new Drop("material:ember_essence_t6", 4), new Drop("material:binding_t6", 2), new Drop("vanilla:emerald", 8)), Set.copyOf(MobLoot.roll(BOSS, 52, new Loaded(0))));
        assertEquals(Set.of(new Drop("material:ember_essence_t6", 6), new Drop("material:binding_t6", 3), new Drop("vanilla:emerald", 16)), Set.copyOf(MobLoot.roll(BOSS, 52, new Loaded(.999))));
    }
    @Test void oneItemIsNamedOnceWithItsWholeAmount() {
        var taxman = TestKinds.kind("taxman", "tier: elite\nlines: [ember]\ndrops: ['vanilla:emerald*3', 'material:ember_essence_t6']");
        assertEquals(Set.of(new Drop("material:ember_essence_t6", 3), new Drop("material:binding_t6", 1), new Drop("vanilla:emerald", 6)), Set.copyOf(MobLoot.roll(taxman, 48, new Loaded(0))));
    }
    @Test void aKindWithoutALineHasNoEssenceAndOneWithTwoGivesBoth() {
        assertTrue(MobLoot.roll(TestKinds.kind("poor", "tier: elite"), 20, new Loaded(0)).stream().noneMatch(drop -> drop.ref().contains("essence")));
        var torn = TestKinds.kind("torn", "tier: elite\nlines: [dawn, deep]");
        Set<String> lines = new HashSet<>();
        var dice = new Random(3);
        for (int i = 0; i < 50; i++) MobLoot.roll(torn, 20, dice).stream().map(Drop::ref).filter(ref -> ref.contains("essence")).forEach(lines::add);
        assertEquals(Set.of("material:dawn_essence_t3", "material:deep_essence_t3"), lines);
    }
}
