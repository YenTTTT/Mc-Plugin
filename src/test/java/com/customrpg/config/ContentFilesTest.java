package com.customrpg.config;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.*;

import static org.junit.jupiter.api.Assertions.*;

class ContentFilesTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 19, 11, 30, 5);
    private static final String MILL = "config/mobs/mill.yml", CONFIG = "config/config.yml";
    @TempDir Path home;

    private Path put(String path, String text) throws IOException {
        Path file = home.resolve(path);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, text);
    }
    private static Map<String, byte[]> jar(String... pathsAndTexts) {
        Map<String, byte[]> files = new TreeMap<>();
        for (int i = 0; i < pathsAndTexts.length; i += 2) files.put(pathsAndTexts[i], pathsAndTexts[i + 1].getBytes(StandardCharsets.UTF_8));
        return files;
    }
    private String on(String path) throws IOException { return Files.readString(home.resolve(path)); }
    /** One start of the server: what is missing afterwards is copied by the service it belongs to. */
    private ContentFiles.Report start(Map<String, byte[]> jar) throws IOException {
        var report = ContentFiles.apply(home, jar, NOW);
        for (var file : jar.entrySet()) if (!Files.exists(home.resolve(file.getKey()))) put(file.getKey(), new String(file.getValue(), StandardCharsets.UTF_8));
        return report;
    }

    @Test void aNumberChangedInTheSourcesArrivesWhereNobodyTouchedTheFile() throws IOException {
        assertEquals(List.of(), start(jar(MILL, "health: 10\n", CONFIG, "a: 1\n")).lines());
        var report = start(jar(MILL, "health: 12\n", CONFIG, "a: 1\n"));
        assertEquals("health: 12\n", on(MILL)); assertEquals("a: 1\n", on(CONFIG));
        assertEquals(List.of(MILL), report.renewed()); assertEquals(List.of(), report.kept());
        assertEquals(List.of("設定檔跟著這一版更新了 1 個：" + MILL), report.lines());
        assertEquals(List.of(), start(jar(MILL, "health: 12\n", CONFIG, "a: 1\n")).lines());
    }
    @Test void whatTheOwnerChangedIsNeverOverwrittenAndToldOnce() throws IOException {
        start(jar(CONFIG, "world: auto\n"));
        put(CONFIG, "world: mine\n");
        assertEquals(List.of(), start(jar(CONFIG, "world: auto\n")).lines(), "nothing new in the jar, nothing to say");
        var report = start(jar(CONFIG, "world: auto\npvp: false\n"));
        assertEquals("world: mine\n", on(CONFIG));
        assertEquals("world: auto\npvp: false\n", on(ContentFiles.FRESH + "/" + CONFIG));
        assertEquals(List.of(CONFIG), report.kept()); assertEquals(List.of(), report.renewed());
        assertEquals(List.of(), start(jar(CONFIG, "world: auto\npvp: false\n")).lines(), "once is enough");
        assertEquals(List.of(CONFIG), start(jar(CONFIG, "world: auto\npvp: true\n")).kept(), "the next change is news again");
        assertEquals("world: mine\n", on(CONFIG));
    }
    @Test void talentsOfAnOlderReleaseAreLeftToWhoeverReadsThem() throws IOException {
        String fire = "config/talents/fire.yml";
        start(jar(fire, "branch: FIRE\nversion: 2\npower: 1\n"));
        put(fire, "branch: FIRE\r\nversion: 2\r\npower: 9\r\n");
        assertEquals(List.of(), start(jar(fire, "branch: FIRE\nversion: 3\npower: 2\n")).lines(), "the talent manager replaces it, keeps a copy and says so");
        assertFalse(Files.exists(home.resolve(ContentFiles.FRESH + "/" + fire)));
        // Only numbers changed: the owner's file still fits, so it stays.
        put(fire, "branch: FIRE\nversion: 3\npower: 9\n");
        assertEquals(List.of(fire), start(jar(fire, "branch: FIRE\nversion: 3\npower: 4\n")).kept());
        assertTrue(on(fire).contains("power: 9"));
        // Another file with such a line has nobody who replaces it.
        start(jar(CONFIG, "version: 1\na: 1\n")); put(CONFIG, "version: 1\na: 2\n");
        assertEquals(List.of(CONFIG), start(jar(CONFIG, "version: 2\na: 3\n")).kept());
    }
    @Test void anotherKindOfLineEndIsNoChange() throws IOException {
        start(jar(MILL, "a: 1\nb: 2\n"));
        put(MILL, "a: 1\r\nb: 2\r\n");
        assertEquals(List.of(MILL), start(jar(MILL, "a: 1\nb: 3\n")).renewed());
        assertEquals(List.of(), start(jar(MILL, "a: 1\r\nb: 3\r\n")).lines());
    }
    @Test void aFileThePluginGaveUpLeavesUnlessItIsTheOwners() throws IOException {
        start(jar(MILL, "a: 1\n", "config/mobs/old.yml", "o: 1\n", "config/mobs/liked.yml", "l: 1\n"));
        put("config/mobs/liked.yml", "l: 2\n"); put("config/mobs/own.yml", "new: monster\n");
        assertEquals(List.of("config/mobs/old.yml"), start(jar(MILL, "a: 1\n")).retired());
        assertFalse(Files.exists(home.resolve("config/mobs/old.yml")));
        assertEquals("o: 1\n", on(ContentRelease.ARCHIVE + "/20261219-113005/config/mobs/old.yml"));
        assertEquals("l: 2\n", on("config/mobs/liked.yml")); assertEquals("new: monster\n", on("config/mobs/own.yml"));
        assertEquals(List.of(), start(jar(MILL, "a: 1\n")).lines());
    }
    @Test void withoutARecordEveryDifferenceCountsAsTheOwners() throws IOException {
        put(MILL, "health: 99\n"); put(CONFIG, "a: 1\n");
        var report = start(jar(MILL, "health: 10\n", CONFIG, "a: 1\n"));
        assertEquals("health: 99\n", on(MILL)); assertEquals(List.of(MILL), report.kept());
        // The same as the jar: from now on it follows.
        assertEquals(List.of(CONFIG), start(jar(MILL, "health: 10\n", CONFIG, "a: 2\n")).renewed());
        put(ContentFiles.RECORD, "nonsense\n" + "0".repeat(64) + "  config/../../elsewhere.yml\n"); 
        assertEquals(List.of(MILL, CONFIG).stream().sorted().toList(), start(jar(MILL, "health: 11\n", CONFIG, "a: 3\n")).kept());
        assertEquals("a: 2\n", on(CONFIG));
    }
    @Test void aStartThatWasCutOffIsFinishedByTheNextOne() throws IOException {
        start(jar(MILL, "a: 1\n", CONFIG, "c: 1\n"));
        put(MILL, "a: 2\n"); // replaced, but the server died before the record was written
        var report = start(jar(MILL, "a: 2\n", CONFIG, "c: 2\n"));
        assertEquals(List.of(CONFIG), report.renewed()); assertEquals(List.of(), report.kept());
        assertEquals(List.of(MILL, CONFIG).stream().sorted().toList(), start(jar(MILL, "a: 3\n", CONFIG, "c: 3\n")).renewed());
        try (var files = Files.walk(home)) { assertTrue(files.noneMatch(file -> file.toString().endsWith(".part"))); }
    }
    @Test void onlyTheContentFilesOfTheJarAreRead() throws IOException {
        Path jar = home.resolve("plugin.jar");
        try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (String name : List.of(MILL, "config/readme.txt", "crown/npcs.yml", "plugin.yml")) { zip.putNextEntry(new ZipEntry(name)); zip.write("a: 1\n".getBytes(StandardCharsets.UTF_8)); zip.closeEntry(); }
        }
        var files = ContentFiles.bundled(jar);
        assertEquals(Set.of(MILL), files.keySet()); assertEquals("a: 1\n", new String(files.get(MILL), StandardCharsets.UTF_8));
    }
    @Test void aLongListIsCutShort() {
        var many = new ArrayList<String>(); for (int i = 0; i < 20; i++) many.add("config/" + i + ".yml");
        String line = new ContentFiles.Report(many, List.of(), List.of()).lines().getFirst();
        assertTrue(line.contains("20 個：config/0.yml、") && line.endsWith("config/7.yml……"), line);
    }
}
