package com.customrpg.mobs;

import org.bukkit.configuration.file.YamlConfiguration;

import java.nio.file.Path;
import java.util.*;

/** Monster kinds for tests: the real ones of the jar, or one written down in a few words. */
public final class TestKinds {
    public static final Path FOLDER = Path.of("src/main/resources/config/mobs");
    private static MobKinds bundled;
    private TestKinds() {}

    public static synchronized MobKinds bundled() { return bundled == null ? bundled = MobKinds.load(FOLDER.toFile(), ability -> {}) : bundled; }
    private static final Map<MobKind.Tier, MobKind> ANYBODY = new EnumMap<>(MobKind.Tier.class);
    /**
     * Somebody of whom only the tier matters. A real one: as soon as a test mocks a record, Mockito looks at every record that anybody
     * makes from then on, and the effects make millions of them.
     */
    public static synchronized MobKind anybody(MobKind.Tier tier) {
        if (!ANYBODY.containsKey(tier)) ANYBODY.put(tier, kind("anybody", "tier: " + tier.name().toLowerCase(Locale.ROOT)));
        return ANYBODY.get(tier);
    }
    /** Everything left out is a plain husk of any level that lives nowhere. */
    public static MobKind kind(String id, String yaml) {
        var kinds = kinds(Map.of(id, yaml));
        if (!kinds.errors().isEmpty()) throw new AssertionError(kinds.errors());
        return kinds.get(id);
    }
    public static MobKinds kinds(Map<String, String> entries) {
        var file = new YamlConfiguration();
        entries.forEach((id, yaml) -> {
            var one = new YamlConfiguration();
            try { one.loadFromString(yaml); } catch (org.bukkit.configuration.InvalidConfigurationException broken) { throw new AssertionError(broken); }
            if (!one.contains("name")) one.set("name", "測試");
            if (!one.contains("family")) one.set("family", "faceless");
            if (!one.contains("levels")) one.set("levels", List.of(1, 60));
            if (!one.contains("body")) one.set("body.entity", "husk");
            for (String key : one.getKeys(true)) if (!one.isConfigurationSection(key)) file.set("kinds." + id + "." + key, one.get(key));
        });
        return MobKinds.read(Map.of("test.yml", file), ability -> {});
    }
}
