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
    public static CrownMap map() { return new CrownMap(data()); }
}
