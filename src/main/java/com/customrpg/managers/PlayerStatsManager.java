package com.customrpg.managers;

import com.customrpg.CustomRPG;
import com.customrpg.balance.*;
import com.customrpg.players.*;
import com.customrpg.races.RaceData;
import com.customrpg.utils.Explain;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Level, experience and attribute points of every player, kept in data/players. Whoever changes a
 * {@link PlayerStats} need not say so: once a minute, on quit and on stop everything that differs from the
 * file is written. {@link #saveStats} is for what should not wait that long.
 */
public class PlayerStatsManager {
    /** Told once for every rise, however many levels it was. */
    public interface Ascent { void risen(Player player, int from, int to); }
    private static final long MINUTE = 20 * 60;
    private static final double HEARTS = 20;

    private static final class Loaded {
        final PlayerStats stats;
        /** Also holds entries that this version does not know. Null when the file could not be read; it is then never written. */
        final YamlConfiguration yaml;
        /** What the file holds, or will hold in a moment. */
        String text;
        Loaded(PlayerStats stats, YamlConfiguration yaml, String text) { this.stats = stats; this.yaml = yaml; this.text = text; }
    }
    private final CustomRPG plugin;
    private final Path folder;
    private final PlayerFiles files;
    private final Map<UUID, Loaded> loaded = new ConcurrentHashMap<>();
    private Ascent ascent = (player, from, to) -> {};

    public PlayerStatsManager(CustomRPG plugin) {
        this.plugin = plugin;
        folder = plugin.getDataFolder().toPath().resolve("data/players");
        files = new PlayerFiles(plugin.getLogger());
        if (!folder.toFile().isDirectory() && !folder.toFile().mkdirs()) plugin.getLogger().severe("建不出玩家存檔資料夾 " + folder);
    }
    public void start() {
        files.start();
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::saveChanged, MINUTE, MINUTE);
    }
    public void shutdown() {
        saveAllStats();
        if (!files.stop()) plugin.getLogger().severe("有玩家存檔沒能寫進硬碟，請檢查空間與權限");
    }
    /** Also for other files that belong to one player. */
    public PlayerFiles files() { return files; }
    public void onAscent(Ascent ascent) { this.ascent = ascent; }

    // ---- reading

    /** False when the file exists but cannot be read. Such a player must not play, and the file stays as it is. */
    public boolean isDataAvailable(Player player) { return isReadable(player.getUniqueId()); }
    public boolean isReadable(UUID id) { return load(id).yaml != null; }
    public PlayerStats getStats(Player player) { return getStats(player.getUniqueId()); }
    public PlayerStats getStats(UUID id) { return load(id).stats; }
    private Loaded load(UUID id) { return loaded.computeIfAbsent(id, this::read); }
    private Path file(UUID id) { return folder.resolve(id + ".yml"); }

    private Loaded read(UUID id) {
        var yaml = new YamlConfiguration();
        try {
            String text = files.read(id, file(id));
            if (text == null) return new Loaded(new PlayerStats(), yaml, "");
            yaml.loadFromString(text);
            if (BalanceMigration.migratePlayer(yaml, file(id), plugin.getDataFolder().toPath().resolve("data/balance-backups/v2/players"))) {
                plugin.getLogger().info("玩家 " + id + " 的舊存檔已備份並換成新數值");
                text = yaml.saveToString();
            }
            return new Loaded(parse(yaml), yaml, text);
        } catch (IOException | InvalidConfigurationException | RuntimeException error) {
            plugin.getLogger().severe("讀不出玩家存檔 " + file(id) + "，檔案原封不動，請手動檢查：" + Explain.why(error));
            return new Loaded(new PlayerStats(), null, "");
        }
    }
    private static PlayerStats parse(YamlConfiguration yaml) {
        Map<String, Object> data = new HashMap<>();
        for (String key : List.of("strength", "magic", "agility", "vitality", "defense", "spirit", "statPoints", "talentPoints")) data.put(key, yaml.getInt("stats." + key, 0));
        data.put("balance-version", yaml.getInt("stats.balance-version", BalanceMigration.VERSION));
        data.put("level", yaml.getInt("stats.level", 1));
        data.put("exp", yaml.getLong("stats.exp", 0));
        data.put("maxMana", yaml.getDouble("stats.maxMana", 100));
        data.put("currentMana", yaml.getDouble("stats.currentMana", 100));
        data.put("manaRegen", yaml.getDouble("stats.manaRegen", 1));
        return PlayerStats.deserialize(data);
    }

    // ---- writing

    /** Hands the present state over to the writer, which costs the main thread next to nothing. */
    public void saveStats(Player player) { saveStats(player.getUniqueId()); }
    public void saveStats(UUID id) {
        var text = changed(id);
        if (text != null) files.write(id, file(id), text);
    }
    /** For something bought with points: the points are gone from the disk no later than the goods are there. */
    public boolean saveBefore(UUID id, Path other, String text) { return saveWith(id, other, text, false); }
    /** For something given back for points: the points are on the disk no earlier than the goods are gone. */
    public boolean saveAfter(UUID id, Path other, String text) { return saveWith(id, other, text, true); }
    private boolean saveWith(UUID id, Path other, String text, boolean otherFirst) {
        if (!isReadable(id)) return false;
        List<Map.Entry<Path, String>> texts = new ArrayList<>(List.of(Map.entry(other, text)));
        String own = changed(id);
        if (own != null) texts.add(otherFirst ? 1 : 0, Map.entry(file(id), own));
        files.write(id, texts);
        return true;
    }
    /** The new text of a player's file, null when nothing has changed or nothing may be written. */
    private String changed(UUID id) {
        var mine = loaded.get(id);
        if (mine == null || mine.yaml == null) return null;
        mine.yaml.set("stats.balance-version", mine.stats.getBalanceVersion());
        var data = mine.stats.serialize();
        for (String key : List.of("strength", "magic", "agility", "vitality", "defense", "spirit", "level", "exp", "statPoints", "talentPoints", "maxMana", "currentMana", "manaRegen"))
            mine.yaml.set("stats." + key, data.get(key));
        String text = mine.yaml.saveToString();
        if (text.equals(mine.text)) return null;
        return mine.text = text;
    }
    public void saveAllStats() { List.copyOf(loaded.keySet()).forEach(this::saveStats); }
    void saveChanged() {
        files.retry();
        for (UUID id : List.copyOf(loaded.keySet())) {
            saveStats(id);
            // Somebody asked for a player who is not here.
            if (plugin.getServer().getPlayer(id) == null) unloadStats(id);
        }
    }
    /** Forgets the player. Save first. */
    public void unloadStats(UUID id) { loaded.remove(id); }
    /** Takes over a file that somebody edited by hand. @return false when it holds nothing new */
    public boolean reload(UUID id) throws IOException {
        var mine = load(id);
        String text = files.read(id, file(id));
        if (text == null || text.equals(mine.text)) return false;
        unloadStats(id);
        return true;
    }
    /** At once and on this thread. */
    public static void saveAtomically(YamlConfiguration config, File file) throws IOException {
        File temp = new File(file.getParentFile(), file.getName() + ".tmp");
        config.save(temp);
        try { Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (AtomicMoveNotSupportedException error) { Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING); }
    }

    // ---- what follows from the numbers

    public void recalculateMana(Player player) {
        PlayerStats stats = getStats(player);
        stats.setMaxMana(maxMana(player));
        stats.setManaRegen(manaRegen(player));
    }
    private RaceData race(Player player) { return plugin.getRaceManager() == null ? null : plugin.getRaceManager().getPlayerRaceData(player); }
    public double maxMana(Player player) {
        PlayerStats stats = getStats(player);
        var race = race(player);
        int level = BalanceMigration.level(stats.getLevel());
        return InitialBalanceModel.maxMana(level, stats.getTotalSpirit(), Math.clamp(stats.getBonusMaxMana(), 0, 10)) + (race == null ? 0 : race.calculateManaBonus(level));
    }
    public double manaRegen(Player player) {
        PlayerStats stats = getStats(player);
        var race = race(player);
        int level = BalanceMigration.level(stats.getLevel());
        return InitialBalanceModel.manaRegen(level, stats.getTotalSpirit()) + (race == null ? 0 : race.calculateManaRegenBonus(level)) + Math.clamp(stats.getBonusManaRegen(), 0, .5);
    }
    public void updateMaxHealth(Player player) { updateMaxHealth(player, false); }
    /** Keeps the share of health the player has, or fills it up. Ten hearts always stand for all of it. */
    public void updateMaxHealth(Player player, boolean heal) {
        var attribute = player.getAttribute(Attribute.MAX_HEALTH);
        if (attribute == null) return;
        double before = attribute.getValue(), health = player.getHealth();
        attribute.setBaseValue(Math.max(1, BalancePlayerRules.maxHealth(getStats(player))));
        player.setHealthScaled(true);
        player.setHealthScale(HEARTS);
        if (player.isDead() || health <= 0) return;
        double most = attribute.getValue();
        player.setHealth(Math.clamp(heal || before <= 0 ? most : health / before * most, Math.min(.1, most), most));
    }
    /** After points, level or race have changed. */
    public void refresh(Player player, boolean heal) {
        if (plugin.getRaceManager() != null) plugin.getRaceManager().applyRaceStats(player);
        if (plugin.getEquipmentManager() != null) plugin.getEquipmentManager().updatePlayerAttributes(player);
        recalculateMana(player);
        updateMaxHealth(player, heal);
    }
    /** Items say whether their owner is strong enough for them. */
    public void refreshItems(Player player) {
        int level = getStats(player).getLevel();
        if (plugin.getEquipmentManager() != null) plugin.getEquipmentManager().refreshRequiredLevelLore(player, level);
        if (plugin.getWeaponManager() != null) plugin.getWeaponManager().refreshRequiredLevelLore(player, level);
    }

    // ---- experience

    public long getRequiredExp(int level) { return level * 100L; }
    public void addExp(Player player, long amount) {
        if (amount <= 0 || !isDataAvailable(player)) return;
        PlayerStats stats = getStats(player);
        stats.setExp(stats.getExp() > Long.MAX_VALUE - amount ? Long.MAX_VALUE : stats.getExp() + amount);
        int before = stats.getLevel();
        while (BalancePlayerRules.advanceLevel(stats)) { /* one level each time */ }
        if (stats.getLevel() == before) return;
        refresh(player, true);
        refreshItems(player);
        saveStats(player);
        ascent.risen(player, before, stats.getLevel());
    }
}
