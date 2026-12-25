package com.customrpg.crown.road;

import com.customrpg.testing.VanillaNames;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Everything crown/roadside.yml and the code of the roadside name has to exist. */
class RoadDataTest {
    private final YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new File("src/main/resources/crown/roadside.yml"));

    private static String source() throws Exception {
        var all = new StringBuilder();
        try (var files = Files.list(Path.of("src/main/java/com/customrpg/crown/road"))) { for (Path file : files.filter(Files::isRegularFile).toList()) all.append(Files.readString(file)); }
        return all.toString();
    }
    private static Set<String> found(String text, String pattern) {
        Set<String> all = new TreeSet<>();
        var match = Pattern.compile(pattern).matcher(text);
        while (match.find()) all.add(match.group(1));
        return all;
    }
    @Test void itemsMonstersAndEffectsExist() throws Exception {
        String text = Files.readString(Path.of("src/main/resources/crown/roadside.yml"));
        for (String item : found(text, "vanilla:([a-z_]+)")) assertNotNull(Material.matchMaterial(item), item);
        for (String item : found(text, "item: ([a-z_]+),")) assertTrue(Material.matchMaterial(item).isItem(), item);
        for (String colour : found(text, "colour: ([a-z_]+)")) assertNotNull(Material.matchMaterial(colour + "_stained_glass"), colour);
        var effects = Set.of("speed", "saturation", "regeneration", "fire_resistance", "water_breathing", "jump_boost", "slow_falling", "luck", "night_vision", "resistance");
        for (String blessing : yaml.getConfigurationSection("blessings").getKeys(false)) assertTrue(effects.containsAll(yaml.getStringList("blessings." + blessing + ".effects")), blessing);
        String monsters = "";
        for (File file : new File("src/main/resources/config/mobs").listFiles()) monsters += Files.readString(file.toPath());
        for (var band : yaml.getMapList("levels")) for (Object foe : (List<?>) band.get("foes")) assertTrue(monsters.contains("  " + foe + ":"), "no monster " + foe);
        for (var tale : yaml.getMapList("tales")) assertTrue(RoadVfx.figures().contains(tale.get("figure")), "" + tale.get("figure"));
        for (String id : found(source(), "bless\\((?:player|winner|encounter\\.player), \"([a-z]+)\"\\)")) assertTrue(yaml.contains("blessings." + id), id);
    }
    @Test void everySoundAndEveryTextOfTheCodeExists() throws Exception {
        String source = source();
        for (String sound : found(source, "\"((?:block|entity|item)\\.[a-z_.]+)\"")) assertTrue(VanillaNames.sounds().contains(sound), sound);
        for (String voice : found(Files.readString(Path.of("src/main/resources/crown/roadside.yml")), "(?:hello|voice): ([a-z_.]+)")) assertTrue(VanillaNames.sounds().contains(voice), voice);
        Set<String> texts = yaml.getConfigurationSection("texts").getKeys(true);
        for (String key : found(source, "\"((?:camp|shrine|cart|tower|hut|stones|lookout|graves|well|statue|hen)\\.[a-z0-9]+)\"")) assertTrue(texts.contains(key) || key.equals("graves.wrong"), key);
        for (var kind : Place.Kind.values()) for (String word : List.of("near", "rest", "left")) assertTrue(texts.contains(kind.key() + "." + word), kind + " " + word);
    }
}
