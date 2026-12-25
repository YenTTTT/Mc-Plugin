package com.customrpg.equipment;

import com.customrpg.crown.WorldNames;
import com.customrpg.crown.CrownFiles;
import org.junit.jupiter.api.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

import static org.junit.jupiter.api.Assertions.*;

/** Whoever promises a piece of equipment, in a data file or in code, promises one that exists. */
class EquipmentReferenceTest {
    private static final Pattern PROMISE = Pattern.compile("\\b(armor|accessory):([a-z][a-z0-9_]*)");

    private static Map<String, Set<String>> promises(Path folder, String ending) throws IOException {
        Map<String, Set<String>> all = new TreeMap<>();
        try (var files = Files.walk(folder)) {
            for (Path file : files.filter(path -> path.toString().endsWith(ending)).toList())
                for (String line : Files.readAllLines(file)) {
                    Matcher found = PROMISE.matcher(line);
                    while (found.find()) all.computeIfAbsent(found.group(), ref -> new TreeSet<>()).add(file.getFileName().toString());
                }
        }
        return all;
    }
    @Test void everyPieceInAFileExists() throws IOException {
        var promised = promises(Path.of("src/main/resources"), ".yml");
        assertTrue(promised.size() > 40, "Only " + promised.size() + " found");
        promised.keySet().removeIf(WorldNames::item);
        assertEquals(Map.of(), promised);
    }
    @Test void everyPieceInTheCodeExists() throws IOException {
        var promised = promises(Path.of("src/main/java"), ".java");
        promised.keySet().removeIf(WorldNames::item);
        assertEquals(Map.of(), promised);
    }
    @Test void everyBossHasItsSetAndItsAccessory() {
        var bosses = CrownFiles.yaml("bosses.yml").getConfigurationSection("bosses");
        for (String boss : bosses.getKeys(false)) {
            for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) assertTrue(WorldNames.item("armor:" + bosses.getString(boss + ".loot.set") + "_" + piece), boss);
            assertTrue(WorldNames.item("accessory:" + bosses.getString(boss + ".loot.accessory")), boss);
        }
        assertEquals(8, bosses.getKeys(false).size());
    }
    @Test void namesAreCheckedAgainstTheRealFiles() {
        assertTrue(WorldNames.item("armor:mill_boots")); assertTrue(WorldNames.item("accessory:hollow_helmet")); assertTrue(WorldNames.item("weapon:star_sword"));
        for (String wrong : List.of("armor:mill_hat", "armor:lamp_oil", "accessory:mill_boots", "weapon:lamp_oil", "accessory:ring")) assertFalse(WorldNames.item(wrong), wrong);
    }
}
