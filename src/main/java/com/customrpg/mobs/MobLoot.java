package com.customrpg.mobs;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

/** What a monster leaves behind. Only rolls the dice; who gets it is up to {@link MobRewards} or to a boss fight. */
public final class MobLoot {
    public record Drop(String ref, int amount) {}
    record Span(int from, int to) {
        int roll(RandomGenerator dice) { return dice.nextInt(from, to + 1); }
    }
    /** Crafting lines and the gear tiers they exist for. */
    static final Map<String, Span> LINES = Map.of("dawn", new Span(1, 6), "deep", new Span(3, 6), "ember", new Span(4, 6), "nameless", new Span(7, 7));
    private static final int[] TIER_LEVELS = {1, 8, 18, 28, 38, 48, 58};
    private static final double ESSENCE = .35, BINDING = .35, EMERALD = .25;
    private static final Span ONE = new Span(1, 1);
    private MobLoot() {}

    /** The gear tier, 1 to 7, that a monster of this level feeds. */
    public static int tier(int level) {
        int tier = 1;
        for (int i = 1; i < TIER_LEVELS.length; i++) if (level >= TIER_LEVELS[i]) tier = i + 1;
        return tier;
    }
    /** The essence of a line for a tier, or for the nearest tier the line has. */
    static String essence(String line, int tier) {
        Span span = LINES.get(line);
        return "material:" + line + "_essence_t" + Math.clamp(tier, span.from, span.to);
    }

    /** One roll for one player. Every item appears once, with its whole amount. */
    public static List<Drop> roll(MobKind kind, int level) { return roll(kind, level, ThreadLocalRandom.current()); }
    static List<Drop> roll(MobKind kind, int level, RandomGenerator dice) {
        Map<String, Integer> found = new LinkedHashMap<>();
        switch (kind.tier()) {
            case NORMAL -> {
                if (dice.nextDouble() < ESSENCE) essences(found, kind, level, ONE, dice);
                if (dice.nextDouble() < BINDING) bindings(found, level, ONE, dice);
                if (dice.nextDouble() < EMERALD) emeralds(found, ONE, dice);
            }
            case ELITE -> { essences(found, kind, level, new Span(2, 3), dice); bindings(found, level, new Span(1, 2), dice); emeralds(found, new Span(3, 6), dice); }
            case BOSS -> { essences(found, kind, level, new Span(4, 6), dice); bindings(found, level, new Span(2, 3), dice); emeralds(found, new Span(8, 16), dice); }
        }
        for (var own : kind.drops()) if (dice.nextDouble() < own.chance()) found.merge(own.ref(), dice.nextInt(own.min(), own.max() + 1), Integer::sum);
        return found.entrySet().stream().map(drop -> new Drop(drop.getKey(), drop.getValue())).toList();
    }
    private static void essences(Map<String, Integer> found, MobKind kind, int level, Span amount, RandomGenerator dice) {
        if (!kind.lines().isEmpty()) found.merge(essence(kind.lines().get(dice.nextInt(kind.lines().size())), tier(level)), amount.roll(dice), Integer::sum);
    }
    private static void bindings(Map<String, Integer> found, int level, Span amount, RandomGenerator dice) { found.merge("material:binding_t" + tier(level), amount.roll(dice), Integer::sum); }
    private static void emeralds(Map<String, Integer> found, Span amount, RandomGenerator dice) { found.merge("vanilla:emerald", amount.roll(dice), Integer::sum); }
}
