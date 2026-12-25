package com.customrpg;

import org.junit.jupiter.api.Test;

import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Things that work in every test and fail on a real server. Each of them has happened once. */
class ServerRulesTest {
    private static final Map<String, String> FORBIDDEN = Map.of(
            "RandomGenerator.getDefault(", "Paper's launcher does not find the algorithm it wants; use new Random() or ThreadLocalRandom",
            "RandomGenerator.of(", "Paper's launcher does not find the algorithm it wants; use new Random() or ThreadLocalRandom");

    @Test void nothingIsUsedThatOnlyWorksInTests() throws Exception {
        List<String> found = new ArrayList<>();
        try (var files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String source = Files.readString(file);
                FORBIDDEN.forEach((words, why) -> { if (source.contains(words)) found.add(file + ": " + words + " " + why); });
            }
        }
        assertEquals(List.of(), found);
    }
}
