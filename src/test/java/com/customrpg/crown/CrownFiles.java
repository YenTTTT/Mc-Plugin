package com.customrpg.crown;

import org.bukkit.configuration.file.YamlConfiguration;

import java.nio.file.Files;
import java.nio.file.Path;

/** The real data files of the jar, for tests that want the real world. */
public final class CrownFiles {
    public static final Path FOLDER = Path.of("src/main/resources/crown");
    private CrownFiles() {}
    public static YamlConfiguration yaml(String name) {
        try {
            var yaml = new YamlConfiguration();
            yaml.loadFromString(Files.readString(FOLDER.resolve(name)));
            return yaml;
        } catch (Exception error) { throw new AssertionError(name, error); }
    }
    public static CrownData data() { return new CrownData(yaml("crown-era-data.yml"), yaml("story.yml")); }
    private static java.util.Set<String> monsters;
    /** Every kind of monster the jar brings along. */
    public static synchronized java.util.Set<String> monsters() {
        if (monsters != null) return monsters;
        monsters = new java.util.TreeSet<>();
        try (var files = Files.list(Path.of("src/main/resources/config/mobs"))) {
            for (Path file : files.toList()) monsters.addAll(YamlConfiguration.loadConfiguration(file.toFile()).getConfigurationSection("kinds").getKeys(false));
        } catch (java.io.IOException error) { throw new AssertionError(error); }
        return monsters;
    }
    public static CrownMap map() { return new CrownMap(data()); }
}
