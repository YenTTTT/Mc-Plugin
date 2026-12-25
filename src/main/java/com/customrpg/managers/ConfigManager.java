package com.customrpg.managers;

import com.customrpg.CustomRPG;
import org.bukkit.configuration.InvalidConfigurationException;
import com.customrpg.utils.Explain;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * ConfigManager - Manages multiple configuration files
 *
 * This class handles loading and accessing configuration files from the configs/ directory.
 * It supports nested folder structures like configs/mobs/types/boss.yml
 */
public class ConfigManager {

    /** Copied to the plugin folder when missing. Everything found in the directories below is loaded. */
    private static final java.util.List<String> BUNDLED = java.util.List.of("config/config.yml",
            "config/mobs/training.yml", "config/mobs/slime.yml", "config/mobs/mill.yml", "config/mobs/bandit.yml", "config/mobs/spider.yml", "config/mobs/tree.yml",
            "config/mobs/north.yml", "config/mobs/mine.yml", "config/mobs/bog.yml", "config/mobs/crypt.yml", "config/mobs/west.yml", "config/mobs/hunt.yml",
            "config/mobs/scorch.yml", "config/mobs/forge.yml", "config/mobs/imp.yml", "config/mobs/treaty.yml", "config/mobs/crown.yml", "config/mobs/nameless.yml",
            "config/mobs/bosses.yml", "config/mobs/events.yml",
            "config/races.yml");
    /** Read here and handed out by {@link #getConfig}; everything else is read by the service it belongs to. */
    private static final java.util.List<String> LOADED = java.util.List.of("config/config.yml", "config/world_events.yml");
    private final CustomRPG plugin;
    private final Map<String, FileConfiguration> configs;

    public ConfigManager(CustomRPG plugin) {
        this.plugin = plugin;
        this.configs = new HashMap<>();
        loadAllConfigs();
    }

    /**
     * Load all configuration files from config/ directory
     */
    private void loadAllConfigs() {
        for (String file : BUNDLED) ensureDefaultConfigExists(file);
        LOADED.forEach(this::loadConfig);

        plugin.getLogger().info("讀了 " + configs.size() + " 個設定檔");
    }

    private void ensureDefaultConfigExists(String relativePath) {
        File configFile = new File(plugin.getDataFolder(), relativePath);
        if (configFile.exists()) {
            return;
        }

        if (!configFile.getParentFile().exists() && !configFile.getParentFile().mkdirs()) {
            plugin.getLogger().warning("建不出資料夾：" + relativePath);
            return;
        }

        try {
            plugin.saveResource(relativePath, false);
            plugin.getLogger().info("放了一份預設的設定檔：" + relativePath);
        } catch (IllegalArgumentException ex) {
            // Not bundled in jar; ignore
        } catch (Exception ex) {
            plugin.getLogger().warning("放不進預設的設定檔：" + relativePath + "。" + Explain.why(ex));
        }
    }

    private void loadConfig(String relativePath) { reload(relativePath); }

    /**
     * Reads one file again. One that is no YAML changes nothing; at the start the one in the jar stands in for it.
     * @param relativePath Path relative to plugin data folder
     * @return what is wrong with the file, or null when it was read
     */
    public String reload(String relativePath) {
        File configFile = new File(plugin.getDataFolder(), relativePath);

        // Save default file from resources if it doesn't exist
        if (!configFile.exists()) {
            if (!configFile.getParentFile().exists() && !configFile.getParentFile().mkdirs()) {
                plugin.getLogger().warning("建不出資料夾：" + relativePath);
            }

            try {
                // JavaPlugin#saveResource 支援帶子資料夾的路徑（例如 config/mobs/types/example.yml）
                plugin.saveResource(relativePath, false);
                plugin.getLogger().info("放了一份預設的設定檔：" + relativePath);
            } catch (IllegalArgumentException ex) {
                // resource 不存在於 jar 內
                plugin.getLogger().warning("插件裡沒有這個設定檔：" + relativePath);
                return relativePath;
            } catch (Exception ex) {
                plugin.getLogger().severe("寫不出設定檔：" + relativePath + "。" + Explain.why(ex));
                return relativePath + "：" + Explain.why(ex);
            }
        }

        YamlConfiguration config = new YamlConfiguration();
        try { config.load(configFile); }
        catch (IOException | InvalidConfigurationException broken) {
            String problem = relativePath + " 整個讀不懂，" + (configs.containsKey(relativePath) ? "維持原本的設定：" : "先用插件自帶的那一份：") + Explain.why(broken);
            plugin.getLogger().severe(problem);
            if (!configs.containsKey(relativePath)) configs.put(relativePath, bundled(relativePath));
            return problem;
        }
        configs.put(relativePath, config);
        plugin.getLogger().info("讀了 " + relativePath);
        return null;
    }
    private YamlConfiguration bundled(String relativePath) {
        try (var in = new InputStreamReader(Objects.requireNonNull(plugin.getResource(relativePath), relativePath), StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(in);
        } catch (IOException impossible) { throw new UncheckedIOException(impossible); }
    }

    /**
     * Get a configuration file
     * @param relativePath Path relative to plugin data folder
     * @return FileConfiguration, or null if not found
     */
    public FileConfiguration getConfig(String relativePath) {
        return configs.get(relativePath);
    }

    /**
     * Reload all configuration files
     */
    public void reloadAllConfigs() {
        loadAllConfigs();
        plugin.getLogger().info("設定檔都重讀了");
    }
}
