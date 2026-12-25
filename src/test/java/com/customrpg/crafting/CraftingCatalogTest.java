package com.customrpg.crafting;

import com.customrpg.balance.*;
import com.customrpg.crafting.CraftingCatalog.*;
import com.customrpg.equipment.EquipmentAttribute;
import com.customrpg.items.weapon.EffectKind;
import com.customrpg.mobs.*;
import com.customrpg.players.Stat;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.*;

import java.io.File;
import java.util.*;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;

class CraftingCatalogTest {
    private static CraftingCatalog catalog;
    private static PotionCatalog potions;
    private static Formulas formulas;
    static YamlConfiguration yaml(String name) { return YamlConfiguration.loadConfiguration(new File("src/main/resources/config/" + name)); }
    @BeforeAll static void load() {
        catalog = new CraftingCatalog(yaml("crafting.yml"));
        potions = new PotionCatalog(yaml("potions.yml"), ref -> ref.startsWith("material:") && catalog.materials().containsKey(ref.substring(9)));
        formulas = new Formulas(catalog, potions);
    }

    @Test void theFilesAreWithoutMistakeAndHoldWhatTheWorldReliesOn() {
        assertEquals(List.of(), catalog.problems());
        assertEquals(List.of(), potions.problems());
        assertEquals(196, catalog.gear().size());
        var known = Stream.concat(catalog.materials().keySet().stream().map(id -> "material:" + id), potions.potions().keySet().stream().map(id -> "potion:" + id)).collect(Collectors.toSet());
        var agreed = WorldIds.ITEMS.stream().filter(ref -> ref.startsWith("material:") || ref.startsWith("potion:")).collect(Collectors.toSet());
        assertTrue(known.containsAll(agreed), () -> { agreed.removeAll(known); return "Missing: " + agreed; });
        for (String id : catalog.gear().keySet()) assertTrue(com.customrpg.crown.WorldNames.item("gear:" + id), id);
        assertEquals(196, catalog.gear().values().stream().map(Gear::name).distinct().count(), "Every piece has a name of its own");
    }
    @Test void everyBuildFindsItsAttributeForEveryPlaceFromTheFourthTierOn() {
        for (int tier = 4; tier <= 6; tier++) for (Kind kind : Kind.values()) if (!kind.weapon()) {
            int wanted = tier;
            var offered = catalog.gear().values().stream().filter(gear -> gear.tier().id() == wanted && gear.kind() == kind).map(gear -> gear.craft().line().primary().get(kind)).collect(Collectors.toSet());
            assertEquals(Set.of(EquipmentAttribute.STRENGTH, EquipmentAttribute.AGILITY, EquipmentAttribute.INTELLIGENCE), offered, kind + " of tier " + tier);
        }
    }
    @Test void aLineMovesPointsAndAddsOnlyWhatIsItsOwn() {
        for (Craft craft : catalog.crafts().values()) {
            double sum = catalog.gear().values().stream().filter(gear -> gear.craft() == craft && !gear.kind().weapon())
                    .flatMap(gear -> catalog.equipment(gear).getBaseAttributes().values().stream()).mapToDouble(Double::doubleValue).sum();
            var budget = BalanceItemRules.kit(craft.tier().level());
            double own = catalog.gear().values().stream().filter(gear -> gear.craft() == craft && !gear.kind().weapon())
                    .mapToDouble(gear -> BalanceItemRules.own(craft.tier().level(), gear.kind().slot(), catalog.equipment(gear).getRarity())).sum();
            assertEquals(budget.primary() + budget.vitality() + budget.defense() + own, sum, 1e-9, craft.id());
        }
    }
    @Test void everyWeaponGivesWhatItFeedsOnAndSomethingOfItsLine() {
        for (Gear gear : catalog.gear().values()) if (gear.kind().weapon()) {
            var gives = List.copyOf(catalog.weapon(gear).stats().keySet());
            assertEquals(2, gives.size(), gear.id()); assertEquals(BalanceItemRules.main(gear.kind().category()), gives.getFirst(), gear.id());
            assertTrue(gear.craft().line().stats().contains(gives.getLast()), gear.id());
        }
        assertEquals(List.of(Stat.STRENGTH, Stat.SPIRIT), List.copyOf(catalog.weapon(catalog.gear().get("dawn_t2_sword")).stats().keySet()));
        assertEquals(List.of(Stat.AGILITY, Stat.SPIRIT), List.copyOf(catalog.weapon(catalog.gear().get("nameless_t7_bow")).stats().keySet()), "it already gives agility");
    }
    @Test void theTraitOfALineIsWorthAFewPercentOnEveryWeapon() {
        for (Gear gear : catalog.gear().values()) if (gear.kind().weapon()) {
            var effect = catalog.weapon(gear).effect();
            double speed = BalanceItemRules.weapon(gear.kind().category()).attacksPerSecond;
            double worth = effect.kind() == EffectKind.BURN ? effect.value("power") / effect.value("seconds") : effect.value("power") * speed / Math.max(1, effect.value("every"));
            if (effect.kind() == EffectKind.LIGHT) { assertTrue(effect.value("heal") * speed / effect.value("every") < .005, gear.id()); continue; }
            assertTrue(worth >= .035 && worth <= .06, gear.id() + " adds " + worth);
        }
        assertEquals(Set.of(EffectKind.LIGHT, EffectKind.PIERCE, EffectKind.BURN, EffectKind.ECHO), catalog.lines().values().stream().map(line -> line.effect().kind()).collect(Collectors.toSet()));
    }
    @Test void everyMaterialHasTwoUsesAndSaysWhereItComesFrom() {
        assertEquals(List.of(), catalog.materials().keySet().stream().filter(id -> formulas.uses(id).size() < 2).map(id -> id + formulas.uses(id)).toList());
        for (var material : catalog.materials().values()) {
            assertFalse(material.from().isBlank());
            assertTrue(material.look().isItem(), material.id());
        }
    }
    @Test void everyMaterialFallsSomewhereOnTheMap() {
        Set<String> found = new TreeSet<>();
        for (MobKind kind : TestKinds.bundled().all()) {
            kind.drops().forEach(drop -> found.add(drop.ref()));
            for (int level = kind.minLevel(); level <= kind.maxLevel(); level++) for (int i = 0; i < 60; i++) MobLoot.roll(kind, level).forEach(drop -> found.add(drop.ref()));
        }
        var bosses = YamlConfiguration.loadConfiguration(new File("src/main/resources/crown/bosses.yml")).getConfigurationSection("bosses");
        for (String boss : bosses.getKeys(false)) found.add("material:" + bosses.getString(boss + ".loot.core"));
        // The other alliances trade these two for their own.
        for (String swapped : List.of("dawn_essence_t4", "dawn_essence_t5", "deep_essence_t5")) found.add("material:" + swapped);
        for (String id : catalog.materials().keySet()) assertTrue(found.contains("material:" + id), id + " falls nowhere");
    }
    @Test void noTwoRecipesLookTheSameAtTheBench() {
        Map<String, String> seen = new HashMap<>();
        for (Formula formula : formulas.all().values()) {
            assertFalse(formula.materials().isEmpty(), formula.id() + " could be a vanilla recipe");
            for (String look : looks(formula)) { String other = seen.put(look, formula.id()); assertNull(other, formula.id() + " and " + other); }
        }
    }
    /** Every way to lay a recipe out with one kind of core: shapes may be mirrored, and empty rows and columns do not count. */
    private static Set<String> looks(Formula formula) {
        Set<String> looks = new HashSet<>();
        int cores = formula.needs().stream().mapToInt(need -> need.refs().size()).max().orElseThrow();
        for (int core = 0; core < cores; core++) {
            int pick = core;
            List<String> cells = formula.grid().stream().map(need -> need == null ? "-" : need.refs().get(Math.min(pick, need.refs().size() - 1))).toList();
            if (formula.shape().isEmpty()) { looks.add("loose" + cells.stream().filter(cell -> !cell.equals("-")).sorted().toList()); continue; }
            List<List<String>> rows = new ArrayList<>();
            for (int y = 0; y < 3; y++) if (cells.subList(y * 3, y * 3 + 3).stream().anyMatch(cell -> !cell.equals("-"))) rows.add(cells.subList(y * 3, y * 3 + 3));
            List<Integer> columns = IntStream.range(0, 3).filter(x -> rows.stream().anyMatch(row -> !row.get(x).equals("-"))).boxed().toList();
            looks.add(rows.stream().map(row -> columns.stream().map(row::get).toList()).toList().toString());
            looks.add(rows.stream().map(row -> columns.reversed().stream().map(row::get).toList()).toList().toString());
        }
        return looks;
    }
    @Test void oneBrokenEntryLeavesTheOthersAlone() {
        var file = yaml("crafting.yml");
        file.set("lines.deep.tiers.4.names", List.of("只有一個"));
        file.set("families.rotwood.look", "nothing_at_all");
        var broken = new CraftingCatalog(file);
        assertEquals(182, broken.gear().size());
        assertFalse(broken.gear().containsKey("deep_t4_sword"));
        assertTrue(broken.problems().stream().anyMatch(text -> text.contains("names")) && broken.problems().stream().anyMatch(text -> text.contains("rotwood")), broken.problems().toString());
        var drinks = new PotionCatalog(yaml("potions.yml"), ref -> broken.materials().containsKey(ref.substring(9)));
        assertEquals(potions.potions().size() - 1, drinks.potions().size(), "One needs the root that is gone");
        assertTrue(drinks.potions().containsKey("health_crude"));
        new Formulas(broken, drinks);
    }
    @Test void oldThingsBecomeNewOnes() {
        for (String theme : "plains forest desert swamp cave ice mountain nether ocean end".split(" ")) for (int tier = 1; tier <= 7; tier++) {
            assertTrue(catalog.materials().containsKey(OldCrafts.today(theme + "_essence_t" + tier)), theme + tier);
            for (Kind kind : Kind.values()) assertTrue(catalog.gear().containsKey(OldCrafts.today("forge_" + theme + "_t" + tier + "_" + kind.id())), theme + tier + kind);
        }
        for (int tier = 1; tier <= 7; tier++) assertTrue(catalog.materials().containsKey(OldCrafts.today("boss_core_t" + tier)) && catalog.materials().containsKey(OldCrafts.today("monster_binding_t" + tier)));
        assertNull(OldCrafts.today("dawn_t2_sword"));
    }
}
