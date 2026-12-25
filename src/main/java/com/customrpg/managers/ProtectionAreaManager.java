package com.customrpg.managers;

import com.customrpg.CustomRPG;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

/** Areas without monsters, drawn by administrators and kept in data/protected_areas.yml. They reach from the sky to the ground. */
public class ProtectionAreaManager {
    public record Area(String name, String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        boolean covers(String where, int x, int z) { return world.equals(where) && x >= minX && x <= maxX && z >= minZ && z <= maxZ; }
        public int width() { return maxX - minX + 1; }
        public int depth() { return maxZ - minZ + 1; }
    }
    public enum Outcome { DONE, NO_CORNERS, TWO_WORLDS, TAKEN, BAD_NAME, LOCKED }
    /** Dots would become sections of the file. */
    private static final String NAME = "[\\p{L}\\p{N}_-]{1,24}";
    private static final Set<String> WORDS = Set.of("tool", "create", "list", "remove", "reload");
    private static final class Corners { Location first, second; }

    private final CustomRPG plugin;
    private final File file;
    private final Map<String, Area> areas = new LinkedHashMap<>();
    private final Map<UUID, Corners> corners = new HashMap<>();
    /** The file could not be read and is not written before it can. */
    private boolean locked;

    public ProtectionAreaManager(CustomRPG plugin) {
        this.plugin = plugin;
        file = new File(plugin.getDataFolder(), "data/protected_areas.yml");
        reload();
    }

    // ---- drawing

    /** @return true when both corners are set now */
    public boolean corner(Player player, boolean first, Location at) {
        var mine = corners.computeIfAbsent(player.getUniqueId(), ignored -> new Corners());
        if (first) mine.first = at; else mine.second = at;
        return mine.first != null && mine.second != null;
    }
    public void forget(Player player) { corners.remove(player.getUniqueId()); }
    public Outcome create(Player player, String name) {
        var mine = corners.get(player.getUniqueId());
        String key = name.toLowerCase(Locale.ROOT);
        if (locked) return Outcome.LOCKED;
        if (!name.matches(NAME) || WORDS.contains(key)) return Outcome.BAD_NAME;
        if (areas.containsKey(key)) return Outcome.TAKEN;
        if (mine == null || mine.first == null || mine.second == null) return Outcome.NO_CORNERS;
        if (!mine.first.getWorld().equals(mine.second.getWorld())) return Outcome.TWO_WORLDS;
        Location a = mine.first, b = mine.second;
        areas.put(key, new Area(name, a.getWorld().getName(), Math.min(a.getBlockX(), b.getBlockX()), Math.min(a.getBlockY(), b.getBlockY()), Math.min(a.getBlockZ(), b.getBlockZ()),
                Math.max(a.getBlockX(), b.getBlockX()), Math.max(a.getBlockY(), b.getBlockY()), Math.max(a.getBlockZ(), b.getBlockZ())));
        save();
        forget(player);
        return Outcome.DONE;
    }
    public boolean remove(String name) {
        if (locked || areas.remove(name.toLowerCase(Locale.ROOT)) == null) return false;
        save();
        return true;
    }
    public Collection<Area> areas() { return Collections.unmodifiableCollection(areas.values()); }
    public Area area(String name) { return areas.get(name.toLowerCase(Locale.ROOT)); }

    public boolean isInProtectedArea2D(Location at) {
        if (areas.isEmpty() || at == null || at.getWorld() == null) return false;
        String world = at.getWorld().getName();
        for (Area area : areas.values()) if (area.covers(world, at.getBlockX(), at.getBlockZ())) return true;
        return false;
    }

    // ---- the file

    /** @return false when the file cannot be read; the areas known so far stay */
    public boolean reload() {
        Map<String, Area> read = new LinkedHashMap<>();
        if (file.isFile()) {
            var yaml = new YamlConfiguration();
            try { yaml.load(file); }
            catch (Exception error) {
                locked = true;
                plugin.getLogger().log(Level.SEVERE, "讀不出保護區域 " + file + "，修好以前不會寫它", error);
                return false;
            }
            var all = yaml.getConfigurationSection("areas");
            if (all != null) for (String key : all.getKeys(false)) {
                var one = all.getConfigurationSection(key);
                if (one != null) read.put(key, new Area(one.getString("name", key), one.getString("world", "world"), one.getInt("minX"), one.getInt("minY"), one.getInt("minZ"), one.getInt("maxX"), one.getInt("maxY"), one.getInt("maxZ")));
            }
        }
        locked = false;
        areas.clear();
        areas.putAll(read);
        return true;
    }
    private void save() {
        var yaml = new YamlConfiguration();
        areas.forEach((key, area) -> {
            var one = yaml.createSection("areas." + key);
            one.set("name", area.name); one.set("world", area.world);
            one.set("minX", area.minX); one.set("minY", area.minY); one.set("minZ", area.minZ);
            one.set("maxX", area.maxX); one.set("maxY", area.maxY); one.set("maxZ", area.maxZ);
        });
        try {
            if (!file.getParentFile().isDirectory() && !file.getParentFile().mkdirs()) throw new IOException("建不出資料夾 " + file.getParentFile());
            PlayerStatsManager.saveAtomically(yaml, file);
        } catch (IOException error) { plugin.getLogger().log(Level.SEVERE, "保護區域沒有存進去：" + file, error); }
    }
}
