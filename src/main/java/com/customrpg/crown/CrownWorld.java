package com.customrpg.crown;

import com.customrpg.CustomRPG;
import com.customrpg.world.Zone;
import com.customrpg.utils.Explain;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Finds the world that holds the map of 《碎冠紀元》 among the loaded ones. Every other world is left alone, and
 * without that map nothing of the story runs.
 */
public final class CrownWorld {
    private static final double SPAWN_TOLERANCE = 4;
    private final CustomRPG plugin;
    private CrownMap map;
    private UUID world;

    public CrownWorld(CustomRPG plugin) { this(plugin, null); }
    /** @param map given by tests; otherwise read from the plugin */
    public CrownWorld(CustomRPG plugin, CrownMap map) { this.plugin = plugin; this.map = map; }

    /** At the start a mistake in the owner's map data must not keep the whole plugin off: the map of the jar stands in. */
    public void start() {
        try { load(); }
        catch (RuntimeException broken) {
            plugin.getLogger().log(Level.SEVERE, "[Crown] crown/crown-era-data.yml 或 crown/story.yml 有誤，先用插件自帶的那一份", broken);
            map = new CrownMap(new CrownData(bundled("crown/crown-era-data.yml"), bundled("crown/story.yml")));
            find();
        }
    }
    /** Reads the map data and looks for the world. Throws when the data is broken, so a reload can be refused as a whole. */
    public void load() {
        map = new CrownMap(new CrownData(read("crown/crown-era-data.yml"), read("crown/story.yml")));
        if (!active()) find(); // a story that runs stays in its world until the server restarts
    }
    /** Throws when one of the owner's own files is no YAML, before anything of the running story is touched. */
    void check() {
        File[] own = new File(plugin.getDataFolder(), "crown").listFiles((folder, name) -> name.endsWith(".yml"));
        if (own != null) for (File file : own) {
            try { new YamlConfiguration().load(file); }
            catch (java.io.IOException | InvalidConfigurationException broken) { throw new IllegalArgumentException("crown/" + file.getName() + " 整個讀不懂：" + Explain.why(broken), broken); }
        }
    }
    /**
     * A file in the plugin folder wins over the one inside the jar, so a server owner can change places and levels.
     * One that is no YAML at all would leave the story empty, so the one in the jar stands in for it.
     */
    public YamlConfiguration read(String path) {
        var own = new File(plugin.getDataFolder(), path);
        if (own.isFile()) {
            var yaml = new YamlConfiguration();
            try { yaml.load(own); return yaml; }
            catch (java.io.IOException | InvalidConfigurationException broken) { plugin.getLogger().severe("[Crown] " + path + " 整個讀不懂，先用插件自帶的那一份：" + Explain.why(broken)); }
        }
        return bundled(path);
    }
    private YamlConfiguration bundled(String path) {
        try (var in = plugin.getResource(path)) {
            if (in == null) throw new IllegalStateException("插件裡少了檔案 " + path);
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (java.io.IOException error) { throw new IllegalStateException("插件裡的 " + path + " 讀不出來", error); }
    }
    public void find() {
        var config = config();
        String wanted = config == null ? "auto" : config.getString("crown.world", "auto");
        world = null;
        for (World loaded : plugin.getServer().getWorlds()) if (matches(loaded, wanted)) { world = loaded.getUID(); return; }
    }
    private ConfigurationSection config() { return plugin.getConfigManager() == null ? null : plugin.getConfigManager().getConfig("config/config.yml"); }
    /** A switch of the story world in config.yml. Everything is on unless somebody turned it off. */
    public boolean enabled(String name) { return enabled(name, true); }
    public boolean enabled(String name, boolean otherwise) { return config() == null ? otherwise : config().getBoolean("crown." + name, otherwise); }
    private boolean matches(World loaded, String wanted) {
        if (wanted.equalsIgnoreCase("none")) return false;
        if (!wanted.equalsIgnoreCase("auto")) return loaded.getName().equals(wanted);
        if (loaded.getName().equals(data().worldFolder())) return true;
        // The folder may have been renamed to "world"; the village square still lies where the map put it.
        var spawn = loaded.getSpawnLocation();
        return loaded.getEnvironment() == World.Environment.NORMAL && data().spawn().distance(spawn.getX(), spawn.getZ()) <= SPAWN_TOLERANCE
                && loaded.getWorldBorder().getSize() <= 2048;
    }

    public CrownMap map() { return map; }
    public CrownData data() { return map.data(); }
    /** Null when the map is not loaded on this server. */
    public World world() { return world == null ? null : plugin.getServer().getWorld(world); }
    public boolean active() { return world() != null; }
    public boolean is(World other) { return other != null && world != null && world.equals(other.getUID()); }
    public Zone zone(Location at) { return map.zone(at.getX(), at.getY(), at.getZ()); }
}
