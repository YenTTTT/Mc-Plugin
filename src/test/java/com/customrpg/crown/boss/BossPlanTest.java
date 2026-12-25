package com.customrpg.crown.boss;

import com.customrpg.crown.CrownFiles;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class BossPlanTest {
    /** The names from section 7 of the world guide that bosses may give away. */
    private static final Map<String, List<String>> WEAPONS = Map.of(
            "mill", List.of("hollow_sword", "millstone_hammer"), "tree", List.of("rotheart_bow", "thirteenth_branch"),
            "mine", List.of("bell_hammer", "clapper_spear"), "crypt", List.of("confession_scythe", "tomb_key_sword"),
            "arena", List.of("champion_greataxe", "crowd_roar"), "forge", List.of("weeping_greatsword", "crucible_staff"),
            "marshal", List.of("truce_sword", "three_army_bow"), "nameless", List.of("crown_of_none", "lamp_of_thirteen"));
    private static final Map<String, String> ACCESSORIES = Map.of("mill", "hollow_helmet", "tree", "rotheart_seed", "mine", "thirteenth_toll", "crypt", "kings_confession",
            "arena", "champion_belt", "forge", "gold_tear", "marshal", "truce_ribbon", "nameless", "broken_crown");
    private static final Set<String> MATERIALS = Set.of("faceless_scrap", "slime_gel", "mist_silk", "rotwood", "bell_shard", "bog_moss", "tomb_dust", "mane_ash", "scorch_shard", "weeping_gold", "imp_horn", "crown_dust");

    private static Map<String, BossPlan> real() {
        List<String> errors = new ArrayList<>();
        var plans = BossPlan.read(CrownFiles.yaml("bosses.yml"), errors);
        assertEquals(List.of(), errors);
        return plans;
    }
    private static List<String> errors(java.util.function.Consumer<YamlConfiguration> change) {
        var yaml = SampleFight.yaml();
        change.accept(yaml);
        List<String> errors = new ArrayList<>();
        assertEquals(Map.of(), BossPlan.read(yaml, errors));
        return errors;
    }

    @Test void everyBossOfTheMapHasAPlan() {
        var plans = real();
        var bosses = CrownFiles.data().bosses();
        assertEquals(bosses.keySet(), plans.keySet());
        for (var boss : bosses.values()) {
            var plan = plans.get(boss.id());
            double far = Math.hypot(plan.center()[0] - boss.at().x(), plan.center()[1] - boss.at().z()), door = Math.hypot(plan.center()[0] - boss.entry().x(), plan.center()[1] - boss.entry().z());
            assertTrue(far <= plan.radius() && door <= plan.radius() + 3, boss.id() + ": boss and door belong into the arena");
        }
        assertEquals(List.of(14.0, 14.0, 14.0, 14.0, 13.0, 14.0, 16.0, 18.0), bosses.keySet().stream().map(id -> plans.get(id).wake()).toList());
    }
    @Test void everySpoilHasANameFromTheList() {
        var plans = real();
        plans.forEach((id, plan) -> {
            var loot = plan.loot();
            assertEquals("material:core_" + id, loot.core());
            assertEquals(WEAPONS.get(id).stream().map(weapon -> "weapon:" + weapon).toList(), loot.weapons());
            assertEquals("armor:" + id, loot.set());
            assertEquals("accessory:" + ACCESSORIES.get(id), loot.accessory());
            assertEquals(List.of(.35, .5, .15), List.of(loot.weaponChance(), loot.setChance(), loot.accessoryChance()));
            for (var item : loot.items()) {
                String name = item.ref().substring(item.ref().indexOf(':') + 1);
                assertTrue(item.ref().equals("vanilla:emerald") || item.ref().startsWith("material:")
                        && (MATERIALS.contains(name) || name.matches("binding_t[1-7]|dawn_essence_t[1-6]|deep_essence_t[3-6]|ember_essence_t[4-6]|nameless_essence_t7")), item.ref());
            }
            assertTrue(loot.items().stream().anyMatch(item -> item.ref().equals("vanilla:emerald")) && loot.items().stream().anyMatch(item -> item.ref().contains("_essence_")));
        });
    }
    @Test void luckKeepsItsPromise() {
        var loot = SampleFight.plan().loot();
        var random = new Random(3);
        int weapons = 0, armour = 0, accessories = 0, rolls = 20_000;
        for (int i = 0; i < rolls; i++) {
            var haul = loot.roll(random);
            assertEquals("material:core_mill", haul.sure().getFirst().ref());
            assertEquals(2, haul.sure().size());
            for (var entry : haul.luck()) { if (entry.ref().startsWith("weapon:")) weapons++; else if (entry.ref().startsWith("armor:mill_")) armour++; else accessories++; }
            assertEquals(haul.luck().size() + 2, haul.reward().items().size());
        }
        assertEquals(.35, weapons / (double) rolls, .015);
        assertEquals(.5, armour / (double) rolls, .015);
        assertEquals(.15, accessories / (double) rolls, .015);
        assertEquals(9, loot.all().size(), "core, accessory, two weapons, four pieces, emeralds");
    }
    @Test void mistakesNameTheBossAndTheEntry() {
        assertTrue(errors(yaml -> yaml.set("bosses.sample.attacks.blow.windup", 9)).getFirst().contains("crown/bosses.yml 的 bosses.sample：attacks.blow：windup 要在 0.5 到 6 之間，現在是 9"));
        assertTrue(errors(yaml -> yaml.set("bosses.sample.phases", List.of(.5, .6))).getFirst().contains("phases"));
        assertTrue(errors(yaml -> yaml.set("bosses.sample.lines.end", null)).getFirst().contains("少了 lines.end"));
        assertTrue(errors(yaml -> yaml.set("bosses.sample.loot.weapons", List.of("one"))).getFirst().contains("兩把武器，現在有 1 把"));
        assertTrue(errors(yaml -> yaml.set("bosses.sample.loot.items", List.of("emerald ten"))).getFirst().contains("看不懂「emerald ten」"));
        assertTrue(errors(yaml -> yaml.set("bosses.sample.theme.color", "blue")).getFirst().contains("theme.color 要寫成 '#RRGGBB'"));
    }
    @Test void oneBrokenBossDoesNotTakeTheOthersAlong() {
        var yaml = CrownFiles.yaml("bosses.yml");
        yaml.set("bosses.tree.phases", List.of(2));
        List<String> errors = new ArrayList<>();
        var plans = BossPlan.read(yaml, errors);
        assertEquals(1, errors.size());
        assertEquals(7, plans.size());
        assertFalse(plans.containsKey("tree"));
    }
    @Test void aFightMissesItsNumbersLoudly() {
        assertTrue(assertThrows(IllegalArgumentException.class, () -> SampleFight.plan().attack("bite")).getMessage().contains("sample.attacks.bite"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> SampleFight.plan().number("speed")).getMessage().contains("sample.numbers.speed"));
    }
    @Test void placesOnTheFloor() {
        var world = com.customrpg.talents.runtime.Arena.of(com.customrpg.talents.TalentBranch.FIRE).world;
        var arena = new BossArena(new org.bukkit.Location(world, 100, 64, 200), 10);
        assertTrue(arena.contains(new org.bukkit.Location(world, 111, 66, 200)));
        assertFalse(arena.contains(new org.bukkit.Location(world, 113, 64, 200)));
        assertFalse(arena.contains(new org.bukkit.Location(world, 100, 80, 200)), "the attic above is another room");
        assertFalse(arena.contains(new org.bukkit.Location(world, 100, 60, 200)));
        assertEquals(8, arena.distance(arena.inside(new org.bukkit.Location(world, 130, 64, 170), 2)), 1e-9);
        assertEquals(14, arena.toRim(new org.bukkit.Location(world, 96, 64, 200), new org.bukkit.util.Vector(2, 0, 0)), 1e-9);
        assertEquals(6, arena.toRim(new org.bukkit.Location(world, 96, 64, 200), new org.bukkit.util.Vector(-1, 0, 0)), 1e-9);
        assertEquals(105, arena.at(Math.PI / 2, 5).getX(), 1e-9, "a quarter turn is east");
    }
}
