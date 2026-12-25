package com.customrpg.managers;

import com.customrpg.CustomRPG;
import com.customrpg.world.DistanceZone;
import com.customrpg.world.Zone;
import com.customrpg.utils.Explain;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Answers how strong the monsters of a position are and whether it is safe. The crown map knows its own places;
 * every other world grows harder with the distance from its spawn.
 */
public class WorldZoneManager {
    private static final String FILE = "config/world_zones.yml";
    private final CustomRPG plugin;
    private final List<DistanceZone> rings = new ArrayList<>();
    private FileConfiguration config;

    public WorldZoneManager(CustomRPG plugin) {
        this.plugin = plugin;
        File file = new File(plugin.getDataFolder(), FILE);
        if (!file.exists()) plugin.saveResource(FILE, false);
        try {
            var own = new YamlConfiguration();
            own.load(file);
            read(own);
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException broken) {
            // Without zones nothing else would start either.
            plugin.getLogger().severe(FILE + " 有誤，先用插件自帶的那一份：" + Explain.why(broken));
            read(YamlConfiguration.loadConfiguration(new InputStreamReader(Objects.requireNonNull(plugin.getResource(FILE)), StandardCharsets.UTF_8)));
        }
    }
    private void read(FileConfiguration loaded) {
        List<DistanceZone> found = new ArrayList<>();
        ConfigurationSection section = loaded.getConfigurationSection("zones");
        if (section != null) for (String id : section.getKeys(false)) {
            ConfigurationSection zone = section.getConfigurationSection(id);
            if (zone != null) found.add(new DistanceZone(id, zone.getString("name", id), zone.getDouble("min-distance"),
                    zone.getDouble("max-distance"), zone.getInt("level-min"), zone.getInt("level-max")));
        }
        found.sort(Comparator.comparingDouble(DistanceZone::minDistance));
        if (found.isEmpty()) throw new IllegalArgumentException("config/world_zones.yml 少了 zones，至少要有一個區域");
        for (int i = 1; i < found.size(); i++)
            if (found.get(i).minDistance() != found.get(i - 1).maxDistance())
                throw new IllegalArgumentException("config/world_zones.yml 的 zones." + found.get(i).id() + "：min-distance 要剛好接著 zones." + found.get(i - 1).id()
                        + " 的 max-distance " + Explain.plain(found.get(i - 1).maxDistance()) + "，現在是 " + Explain.plain(found.get(i).minDistance()));
        config = loaded;
        rings.clear();
        rings.addAll(found);
    }

    private boolean crown(Location location) {
        return plugin.getCrownWorld() != null && plugin.getCrownWorld().is(location.getWorld());
    }
    public Location getOrigin(World world) {
        Location spawn = world.getSpawnLocation();
        String path = "worlds." + world.getName() + ".origin";
        return !config.isConfigurationSection(path) ? spawn : new Location(world, config.getDouble(path + ".x", spawn.getX()), spawn.getY(),
                config.getDouble(path + ".z", spawn.getZ()));
    }
    public double getDistance(Location location) {
        Location origin = getOrigin(location.getWorld());
        return Math.hypot(location.getX() - origin.getX(), location.getZ() - origin.getZ());
    }
    private DistanceZone ring(double distance) {
        for (DistanceZone zone : rings) if (distance < zone.maxDistance()) return zone;
        return rings.getLast();
    }

    public Zone getZone(Location location) {
        if (crown(location)) return plugin.getCrownWorld().zone(location);
        DistanceZone ring = ring(getDistance(location));
        int floor = getDimensionMinLevel(location.getWorld()), min = Math.max(ring.minLevel(), floor);
        return new Zone(isSafeZone(location) ? "safe" : ring.id(), ring.name(), isSafeZone(location) ? Zone.Kind.TOWN : Zone.Kind.WILD,
                min, Math.max(min, ring.maxLevel()), "", "");
    }
    /** The level of something that has none of its own, such as a vanilla monster. */
    public int getBaseLevel(Location location) {
        if (crown(location)) {
            Zone zone = getZone(location);
            return (zone.minLevel() + zone.maxLevel()) / 2;
        }
        double distance = getDistance(location);
        return Math.max(getDimensionMinLevel(location.getWorld()), ring(distance).baseLevel(distance));
    }
    public int rollLevel(Location location) {
        Zone zone = getZone(location);
        if (crown(location)) return ThreadLocalRandom.current().nextInt(zone.minLevel(), zone.maxLevel() + 1);
        int variation = Math.clamp(config.getInt("level-variation", 2), 0, 100);
        return zone.clampLevel(getBaseLevel(location) + ThreadLocalRandom.current().nextInt(-variation, variation + 1));
    }
    public int clampLevel(Location location, int level) { return getZone(location).clampLevel(level); }
    public int getDimensionMinLevel(World world) {
        return Math.max(1, config.getInt("dimensions." + world.getEnvironment().name() + ".min-level", 1));
    }
    /** Nobody fights in towns and camps, and nothing hostile enters them. */
    public boolean isSafeZone(Location location) {
        if (location == null || location.getWorld() == null) return false;
        if (crown(location)) return plugin.getCrownWorld().zone(location).safe();
        double radius = config.getDouble("dimensions." + location.getWorld().getEnvironment().name() + ".safe-radius", 0);
        return radius > 0 && getDistance(location) < radius;
    }
    public boolean isNotificationEnabled() { return config.getBoolean("zone-notifications", true); }
    public String getZoneKey(Location location) { return location.getWorld().getUID() + ":" + getZone(location).id(); }
    public String getDescription(Location location) {
        Zone zone = getZone(location);
        return zone.safe() ? "§a安全區域" : "§7建議等級 §fLv." + zone.minLevel() + (zone.maxLevel() > zone.minLevel() ? " ~ " + zone.maxLevel() : "");
    }
}
