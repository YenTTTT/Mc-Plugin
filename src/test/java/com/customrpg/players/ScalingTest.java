package com.customrpg.players;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ScalingTest {
    private static PlayerStats stats(int strength, int magic, int agility, int vitality, int defense, int spirit) {
        var stats = new PlayerStats();
        stats.setStrength(strength); stats.setMagic(magic); stats.setAgility(agility); stats.setVitality(vitality); stats.setDefense(defense); stats.setSpirit(spirit);
        return stats;
    }
    @Test void aPlainSkillTakesTheHighestOfTheFourThatHurt() {
        assertEquals(12, Scaling.BEST.points(stats(3, 12, 5, 40, 40, 6))); assertEquals(Stat.MAGIC, Scaling.best(stats(3, 12, 5, 40, 40, 6)));
        assertEquals(9, Scaling.BEST.points(stats(0, 0, 0, 0, 0, 9)), "spirit hurts as well as the others");
        assertFalse(Scaling.BEST.adds(stats(1, 1, 1, 1, 1, 1))); assertFalse(Scaling.BEST.uses(Stat.MAGIC));
    }
    @Test void whatRaceEquipmentAndWeaponAddCounts() {
        var stats = stats(2, 0, 0, 0, 0, 0); stats.setRaceStrength(3); stats.setEquipmentStrength(4); assertEquals(9, Scaling.BEST.points(stats));
    }
    @Test void aMixAddsTwoAndTakesHalfOfWhatKeepsAlive() {
        assertEquals(18, Scaling.of(Stat.MAGIC, Stat.SPIRIT).points(stats(3, 12, 5, 0, 0, 6)));
        assertEquals(15, Scaling.of(Stat.STRENGTH, Stat.VITALITY).points(stats(10, 0, 0, 10, 0, 0))); assertEquals(12.5, Scaling.of(Stat.DEFENSE, Stat.AGILITY).points(stats(0, 0, 10, 0, 5, 0)));
    }
    @Test void aMixIsNeverWorseThanTheHighestAlone() {
        var random = new Random(7);
        for (int i = 0; i < 500; i++) {
            var stats = stats(random.nextInt(60), random.nextInt(60), random.nextInt(60), random.nextInt(60), random.nextInt(60), random.nextInt(60));
            for (Stat first : Stat.values()) for (Stat second : Stat.values()) {
                if (first == second || first == Stat.VITALITY && second == Stat.DEFENSE || first == Stat.DEFENSE && second == Stat.VITALITY) continue;
                Scaling mix = Scaling.of(first, second); assertTrue(mix.points(stats) >= Scaling.BEST.points(stats)); assertEquals(Scaling.of(second, first).points(stats), mix.points(stats));
                assertEquals(mix.adds(stats) ? mix.points(stats) : Scaling.BEST.points(stats), mix.points(stats));
            }
        }
    }
    @Test void onlyTwoDifferentOnesOfWhichOneHurts() {
        for (var wrong : List.of(List.of(Stat.MAGIC), List.of(Stat.MAGIC, Stat.MAGIC), List.of(Stat.VITALITY, Stat.DEFENSE), List.of(Stat.MAGIC, Stat.SPIRIT, Stat.AGILITY)))
            assertThrows(IllegalArgumentException.class, () -> new Scaling(wrong), wrong.toString());
        assertEquals(Scaling.of(Stat.MAGIC, Stat.VITALITY), Scaling.suiting(List.of(Stat.MAGIC, Stat.VITALITY)));
        assertEquals(Scaling.BEST, Scaling.suiting(List.of(Stat.MAGIC))); assertEquals(Scaling.BEST, Scaling.suiting(List.of(Stat.VITALITY, Stat.DEFENSE)));
    }
    @Test void theTextSaysWhichOnesAndHowMany() {
        assertEquals("魔法＋精神", Scaling.of(Stat.MAGIC, Stat.SPIRIT).label()); assertEquals("力量＋一半體力", Scaling.of(Stat.STRENGTH, Stat.VITALITY).label());
        var sheet = new SkillSheet(stats(0, 12, 0, 5, 0, 6), scaling -> 10);
        assertEquals("看最高的屬性，你是魔法 12 點", sheet.feeds(Scaling.BEST)); assertEquals("看魔法＋精神，你有 18 點", sheet.feeds(Scaling.of(Stat.MAGIC, Stat.SPIRIT)));
        assertEquals("看魔法＋一半體力，你有 14.5 點", sheet.feeds(Scaling.of(Stat.MAGIC, Stat.VITALITY))); assertEquals("看力量＋敏捷，你的魔法 12 點比較高，用它", sheet.feeds(Scaling.of(Stat.STRENGTH, Stat.AGILITY)));
        assertEquals(13, sheet.damage(1.3, Scaling.BEST), 1e-9);
    }
}
