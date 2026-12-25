package com.customrpg.equipment;

import com.customrpg.balance.*;
import com.customrpg.players.Stat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class EquipmentCatalogTest {
    private static final Path REAL = Path.of("src/main/resources");
    @TempDir Path home;

    @Test void theRealFilesHaveNoMistakesAndEveryKindIsUsed() {
        var catalog = EquipmentCatalog.load(REAL);
        assertEquals(List.of(), catalog.problems());
        assertEquals(14, catalog.sets().size());
        assertEquals(14 * 4 + 32, catalog.items().size());
        Set<GearKind> used = EnumSet.noneOf(GearKind.class);
        catalog.sets().values().forEach(set -> { used.add(set.two().kind()); used.add(set.four().kind()); });
        catalog.items().values().stream().filter(item -> item.getPassive() != null).forEach(item -> used.add(item.getPassive().kind()));
        assertEquals(EnumSet.allOf(GearKind.class), used);
    }
    @Test void everySentenceShowsItsNumbers() {
        var catalog = EquipmentCatalog.load(REAL);
        List<GearEffect> all = new ArrayList<>();
        catalog.sets().values().forEach(set -> { all.add(set.two()); all.add(set.four()); });
        catalog.items().values().forEach(item -> { if (item.getPassive() != null) all.add(item.getPassive()); });
        for (GearEffect effect : all) assertFalse(effect.text().matches(".*[\\[\\]{}].*"), effect.text());
    }
    @Test void oneBrokenEntryLeavesTheOthersAlone() throws Exception {
        for (String file : List.of(EquipmentCatalog.SETS, EquipmentCatalog.ACCESSORIES)) { Files.createDirectories(home.resolve(file).getParent()); Files.copy(REAL.resolve(file), home.resolve(file)); }
        Path file = home.resolve(EquipmentCatalog.ACCESSORIES);
        String text = Files.readString(file);
        Files.writeString(file, text.replaceFirst("slot: \\w+", "slot: elbow") + "\nextra: {name: 多的}\n");
        var catalog = EquipmentCatalog.load(home);
        assertEquals(2, catalog.problems().size(), catalog.problems().toString());
        assertTrue(catalog.problems().getFirst().contains("accessories.yml") && catalog.problems().getFirst().contains("slot"));
        assertEquals(14 * 4 + 31, catalog.items().size());
    }
    /** Whatever somebody finds to wear counts in full: the limit is for enhancing the best of everything, not for wearing it. */
    @Test void aFullCharacterStaysBelowTheLimit() {
        var places = List.of(EquipmentSlot.HELMET, EquipmentSlot.CHESTPLATE, EquipmentSlot.LEGGINGS, EquipmentSlot.BOOTS, EquipmentSlot.RING_1, EquipmentSlot.RING_2, EquipmentSlot.NECKLACE);
        for (int level = 1; level <= 60; level++) {
            double sum = 0;
            for (var place : places) for (double value : BalanceItemRules.equipment(level, place, EquipmentAttribute.PRIMARY).values()) sum += place == EquipmentSlot.RING_2 ? value / 2 : value;
            for (var place : EquipmentSlot.values()) if (!place.isWeapon()) sum += BalanceItemRules.own(level, place, EquipmentRarity.LEGENDARY) * (place == EquipmentSlot.RING_2 ? .5 : 1);
            for (int points : BalanceItemRules.held(level, com.customrpg.managers.WeaponManager.WeaponRarity.LEGENDARY, List.of(Stat.STRENGTH, Stat.AGILITY)).values()) sum += points;
            assertTrue(sum <= BalancePlayerRules.equipmentCap(level), level + ": " + sum + " / " + BalancePlayerRules.equipmentCap(level));
            assertTrue(BalancePlayerRules.equipmentCap(level) <= sum * 1.5 + 6, level + ": " + sum + " / " + BalancePlayerRules.equipmentCap(level));
        }
    }
    @Test void everythingToWearAddsAnAttribute() {
        var catalog = EquipmentCatalog.load(REAL);
        for (var item : catalog.items().values()) {
            var values = item.getBaseAttributes(); boolean plain = item.getSlot().isAccessory() && !item.getSlot().isRing() && item.getSlot() != EquipmentSlot.NECKLACE;
            assertTrue(plain ? values.size() == 1 : values.size() >= (item.getSlot().isArmor() ? 3 : 2), item.getId() + values); assertTrue(values.values().stream().allMatch(value -> value >= 1 && value == Math.rint(value)), item.getId() + values);
        }
        // Magic on the helmet, spirit on the chestplate.
        assertEquals(2, catalog.items().get("roadside_charm").getAttribute(EquipmentAttribute.SPIRIT));
        assertTrue(catalog.items().get("meteor_helmet").getAttribute(EquipmentAttribute.INTELLIGENCE) > 0 && catalog.items().get("meteor_chestplate").getAttribute(EquipmentAttribute.SPIRIT) > 0);
        assertEquals(Set.of(Stat.values()), catalog.items().values().stream().filter(item -> item.getSlot().isAccessory()).flatMap(item -> item.getBaseAttributes().keySet().stream()).filter(one -> one != EquipmentAttribute.PRIMARY)
                .map(one -> Arrays.stream(Stat.values()).filter(stat -> EquipmentAttribute.of(stat) == one).findFirst().orElseThrow()).collect(java.util.stream.Collectors.toSet()));
    }
}
