package com.customrpg.equipment;

import com.customrpg.balance.*;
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
    /** Four pieces, a ring, half a ring and a necklace of one's level stay within a tenth of what the balance expects. */
    @Test void aFullCharacterMatchesTheBalance() {
        var places = List.of(EquipmentSlot.HELMET, EquipmentSlot.CHESTPLATE, EquipmentSlot.LEGGINGS, EquipmentSlot.BOOTS, EquipmentSlot.RING_1, EquipmentSlot.RING_2, EquipmentSlot.NECKLACE);
        for (int level = 5; level <= 60; level++) {
            double sum = 0;
            for (var place : places) for (double value : BalanceItemRules.equipment(level, place, EquipmentAttribute.PRIMARY).values()) sum += place == EquipmentSlot.RING_2 ? value / 2 : value;
            var expected = InitialBalanceModel.referenceGear(level);
            double wanted = expected.primary() + expected.vitality() + expected.defense();
            assertTrue(Math.min(sum, BalancePlayerRules.equipmentCap(level)) >= wanted * .999 && Math.min(sum, BalancePlayerRules.equipmentCap(level)) <= wanted * 1.1 + 1, level + ": " + sum + " / " + wanted);
        }
        for (var place : EquipmentSlot.values()) if (place.isAccessory() && !place.isRing() && place != EquipmentSlot.NECKLACE) assertTrue(BalanceItemRules.equipment(60, place, EquipmentAttribute.PRIMARY).isEmpty());
    }
}
