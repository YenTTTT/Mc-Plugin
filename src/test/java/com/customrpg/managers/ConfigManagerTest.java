package com.customrpg.managers;

import com.customrpg.CustomRPG;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConfigManagerTest {
    @TempDir Path folder;

    private CustomRPG plugin() {
        CustomRPG plugin = mock(CustomRPG.class);
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        Logger silent = Logger.getAnonymousLogger();
        silent.setUseParentHandlers(false);
        when(plugin.getLogger()).thenReturn(silent);
        doAnswer(call -> {
            String path = call.getArgument(0);
            Path source = Path.of("src/main/resources", path);
            if (!Files.exists(source)) throw new IllegalArgumentException(path);
            Files.createDirectories(folder.resolve(path).getParent());
            return Files.copy(source, folder.resolve(path));
        }).when(plugin).saveResource(anyString(), anyBoolean());
        when(plugin.getResource(anyString())).thenAnswer(call -> Files.newInputStream(Path.of("src/main/resources", call.<String>getArgument(0))));
        return plugin;
    }
    /** A broken file used to count as an empty one: no events at all, and the story looked for its world somewhere else. */
    @Test void aBrokenFileChangesNothing() throws Exception {
        Path file = folder.resolve("config/config.yml");
        var configs = new ConfigManager(plugin());
        Files.writeString(file, "crown:\n  world: my_map\n");
        assertNull(configs.reload("config/config.yml"));
        assertEquals("my_map", configs.getConfig("config/config.yml").getString("crown.world"));
        Files.writeString(file, "crown: [oops\n  world: {");
        assertNotNull(configs.reload("config/config.yml"));
        configs.reloadAllConfigs();
        assertEquals("my_map", configs.getConfig("config/config.yml").getString("crown.world"));
        assertEquals("auto", new ConfigManager(plugin()).getConfig("config/config.yml").getString("crown.world"), "At the start the jar helps out");
    }
    /** A fresh server: files come out of the jar, and whoever asks for one gets it. */
    @Test void everyFileSomebodyAsksForIsLoaded() throws Exception {
        var configs = new ConfigManager(plugin());

        Set<String> asked = new TreeSet<>();
        var call = Pattern.compile("getConfig\\(\"([^\"]+)\"\\)");
        try (var files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList())
                call.matcher(Files.readString(file)).results().forEach(found -> asked.add(found.group(1)));
        }
        assertTrue(asked.contains("config/world_events.yml"), asked.toString());
        for (String path : asked) {
            assertNotNull(configs.getConfig(path), path + " is asked for and never loaded");
            assertFalse(configs.getConfig(path).getKeys(false).isEmpty(), path);
        }
    }
}
