package com.customrpg.managers;

import com.customrpg.CustomRPG;
import com.customrpg.balance.BalanceMigration;
import com.customrpg.items.Purse;
import com.customrpg.players.PlayerTalents;
import com.customrpg.talents.*;
import com.customrpg.utils.Explain;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Talent trees from config/talents, and what every player learned and carries. Unspent points belong to
 * PlayerStats; this class only moves them.
 */
public class TalentManager {
    /** Version 4: rebuilt trees. Older files are backed up, refunded completely and cleared. */
    public static final int LOADOUT_VERSION = 4;
    /** How often a player has started over on their own. */
    private static final NamespacedKey respecs = new NamespacedKey("customrpg", "talent_respecs");
    private final CustomRPG plugin;
    private final File playerFolder, treeFolder;
    private final Map<TalentBranch, TalentTree> trees = new EnumMap<>(TalentBranch.class);
    private final Map<String, Talent> index = new HashMap<>();
    private final Map<UUID, PlayerTalents> players = new HashMap<>();
    /** Files that could not be read. They are never overwritten. */
    private final Set<UUID> broken = new HashSet<>();
    private final Map<UUID, Integer> refunds = new HashMap<>();

    public TalentManager(CustomRPG plugin) {
        this.plugin = plugin;
        playerFolder = new File(plugin.getDataFolder(), "data/talents");
        treeFolder = new File(plugin.getDataFolder(), "config/talents");
        if (!playerFolder.isDirectory() && !playerFolder.mkdirs()) plugin.getLogger().warning("建不出資料夾 " + playerFolder);
        for (TalentBranch branch : TalentBranch.values()) trees.put(branch, TalentTree.empty(branch));
    }

    // ---- trees

    /** Loads all branches. A faulty file falls back to the one in the jar, so one typo cannot take a class away. */
    public boolean reloadConfigurations() {
        Map<TalentBranch, TalentTree> loaded = new EnumMap<>(TalentBranch.class);
        Map<String, Talent> ids = new HashMap<>();
        boolean clean = true;
        for (TalentBranch branch : TalentBranch.values()) {
            TalentTree tree = null;
            File file = new File(treeFolder, branch.name().toLowerCase(Locale.ROOT) + ".yml");
            try { tree = checked(branch, deployed(file)); }
            catch (IOException | InvalidConfigurationException | IllegalArgumentException error) {
                clean = false;
                plugin.getLogger().severe("天賦設定 " + file.getName() + " 有誤：" + Explain.why(error) + "。改用內建版本，檔案保持原樣。");
                try { tree = checked(branch, bundled(branch)); }
                catch (IOException | InvalidConfigurationException | IllegalArgumentException fatal) { plugin.getLogger().severe("內建天賦 " + branch + " 無法載入：" + Explain.why(fatal)); }
            }
            loaded.put(branch, tree == null ? TalentTree.empty(branch) : tree);
            for (Talent talent : loaded.get(branch).talents().values())
                if (ids.put(talent.id(), talent) != null) throw new IllegalStateException("有兩個天賦都叫 " + talent.id() + "，config/talents 裡的代號不能重複");
        }
        trees.putAll(loaded); index.clear(); index.putAll(ids);
        plugin.getLogger().info("已載入 " + index.size() + " 個天賦，共 " + trees.values().stream().filter(t -> !t.talents().isEmpty()).count() + " 系。");
        return clean;
    }
    private TalentTree checked(TalentBranch branch, YamlConfiguration yaml) {
        TalentTree tree = TalentCatalog.parse(branch, yaml);
        if (plugin.getTalentRuntimes() != null) plugin.getTalentRuntimes().validate(tree);
        return tree;
    }
    private static String resource(TalentBranch branch) { return "config/talents/" + branch.name().toLowerCase(Locale.ROOT) + ".yml"; }
    private YamlConfiguration bundled(TalentBranch branch) throws IOException, InvalidConfigurationException {
        try (InputStream in = plugin.getResource(resource(branch))) {
            if (in == null) throw new FileNotFoundException(resource(branch));
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return yaml;
        }
    }
    /** The server's own copy. A copy from an older release of the plugin is replaced, with the old one kept next to the backups. */
    private YamlConfiguration deployed(File file) throws IOException, InvalidConfigurationException {
        TalentBranch branch = TalentBranch.valueOf(file.getName().replace(".yml", "").toUpperCase(Locale.ROOT));
        if (!file.exists()) plugin.saveResource(resource(branch), false);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        YamlConfiguration own = bundled(branch);
        if (yaml.getInt("version", 0) >= own.getInt("version", 1)) return yaml;
        BalanceMigration.backup(file.toPath(), plugin.getDataFolder().toPath().resolve("data/config-backups/talents"));
        plugin.saveResource(resource(branch), true);
        plugin.getLogger().info("天賦設定 " + file.getName() + " 是舊版的招式，這一版用不了，已經換成新版。舊檔備份在 data/config-backups/talents，改過的數字要自己搬過來。");
        return own;
    }
    public Talent findTalent(String id) { return id == null ? null : index.get(id); }
    public TalentTree getTalentTree(TalentBranch branch) { return trees.get(branch); }
    public Map<TalentBranch, TalentTree> getAllTalentTrees() { return Collections.unmodifiableMap(trees); }
    public int getTotalTalentCount() { return index.size(); }
    public CustomRPG getPlugin() { return plugin; }

    // ---- players

    public PlayerTalents getPlayerTalents(Player player) { return getPlayerTalents(player.getUniqueId()); }
    public PlayerTalents getPlayerTalents(UUID id) {
        PlayerTalents talents = players.get(id);
        if (talents == null) { talents = load(id); players.put(id, talents); }
        var stats = plugin.getPlayerStatsManager() == null ? null : plugin.getPlayerStatsManager().getStats(id);
        if (stats != null) talents.setAvailablePoints(stats.getTalentPoints());
        return talents;
    }
    private File file(UUID id) { return new File(playerFolder, id + ".yml"); }
    private Path backups() { return plugin.getDataFolder().toPath().resolve("data/talent-backups/v" + LOADOUT_VERSION); }

    private PlayerTalents load(UUID id) {
        PlayerTalents talents = new PlayerTalents();
        File file = file(id);
        try {
            String text = plugin.getPlayerStatsManager().files().read(id, file.toPath());
            if (text == null) return talents;
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(text);
            int version = yaml.getInt("loadout-version", 0);
            if (version > LOADOUT_VERSION) throw new IOException("這是更新版的插件存的檔");
            if (version < LOADOUT_VERSION) { migrate(id, file, yaml); return talents; }
            talents.setTotalPointsSpent(yaml.getInt("total-points-spent", 0));
            var ranks = yaml.getConfigurationSection("talents");
            if (ranks != null) for (String talent : ranks.getKeys(false)) talents.setTalentLevel(talent, ranks.getInt(talent));
            List<?> selected = yaml.getList("selected-skills", List.of());
            for (int slot = 0; slot < Math.min(selected.size(), PlayerTalents.SLOTS); slot++)
                if (selected.get(slot) instanceof String skill && !skill.isBlank()) talents.setSelectedSkill(slot, skill);
            talents.setUltimateSkill(yaml.getString("ultimate-skill"));
            reconcile(id, talents);
        } catch (IOException | InvalidConfigurationException | RuntimeException error) {
            broken.add(id);
            plugin.getLogger().severe("無法讀取玩家天賦 " + file.getName() + "，本次不會覆寫該檔案：" + Explain.why(error));
            return new PlayerTalents();
        }
        return talents;
    }
    /** Points spent in the old trees come back in full; nothing else of the old file is carried over. */
    private void migrate(UUID id, File file, YamlConfiguration old) throws IOException {
        int spent = Math.max(0, old.getInt("total-points-spent", 0)), total = 0;
        var ranks = old.getConfigurationSection("talents");
        if (ranks != null) for (String talent : ranks.getKeys(false)) total += Math.max(0, ranks.getInt(talent));
        int refund = Math.max(spent, total);
        BalanceMigration.backup(file.toPath(), backups());
        refund(id, new PlayerTalents(), refund);
    }
    /** A talent that no longer exists, or lost ranks, gives its points back. */
    private void reconcile(UUID id, PlayerTalents talents) {
        int refund = 0;
        for (var entry : Map.copyOf(talents.getTalentLevels()).entrySet()) {
            Talent talent = findTalent(entry.getKey());
            TalentTree home = talent == null ? null : trees.get(talent.branch());
            int allowed = talent == null ? 0 : Math.min(entry.getValue(), talent.maxRank());
            if (talent == null && trees.values().stream().anyMatch(tree -> tree.talents().isEmpty())) continue; // its branch failed to load; keep it
            if (home != null && allowed == entry.getValue()) continue;
            refund += entry.getValue() - allowed;
            talents.setTalentLevel(entry.getKey(), allowed);
        }
        for (int slot = 0; slot < PlayerTalents.SLOTS; slot++) if (findTalent(talents.getSelectedSkills()[slot]) == null) talents.setSelectedSkill(slot, null);
        if (findTalent(talents.getUltimateSkill()) == null) talents.setUltimateSkill(null);
        if (refund == 0) return;
        talents.setTotalPointsSpent(talents.getTotalPointsSpent() - refund);
        refund(id, talents, refund);
    }
    /** The points and the smaller talents reach the disk together, the talents first, so a crash cannot pay twice. */
    private void refund(UUID id, PlayerTalents talents, int points) {
        var manager = plugin.getPlayerStatsManager();
        if (!manager.isReadable(id)) return;
        manager.getStats(id).addTalentPoints(points);
        manager.saveAfter(id, file(id).toPath(), text(talents));
        if (points > 0) refunds.merge(id, points, Integer::sum);
    }
    /** Once after login: tells a player that the trees changed and the points are back. */
    public void announceRefund(Player player) {
        PlayerTalents talents = getPlayerTalents(player);
        Integer points = refunds.remove(player.getUniqueId());
        if (points == null) return;
        player.sendMessage(talents.getTotalPointsSpent() == 0 ? "§6§l天賦樹已經重做。§r§e你花過的 " + points + " 點全部退回來了，輸入 /talent 重新分配。"
            : "§6§l有幾招天賦換新了。§r§e花在舊招式上的 " + points + " 點退回來了。輸入 /talent 重新分配，空出來的技能格也在那裡補。");
        player.playSound(player.getLocation(), "block.enchantment_table.use", 1f, 1f);
    }

    public void savePlayerTalents(UUID id, PlayerTalents talents) {
        if (broken.contains(id)) { plugin.getLogger().warning("略過儲存玩家天賦 " + id + "：原始檔案讀取失敗，避免覆寫"); return; }
        // Talents whose points are locked away in an unreadable file stay as they are.
        if (plugin.getPlayerStatsManager().isReadable(id)) plugin.getPlayerStatsManager().files().write(id, file(id).toPath(), text(talents));
    }
    private static String text(PlayerTalents talents) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("loadout-version", LOADOUT_VERSION);
        yaml.set("total-points-spent", talents.getTotalPointsSpent());
        talents.getTalentLevels().forEach((talent, rank) -> yaml.set("talents." + talent, rank));
        yaml.set("selected-skills", Arrays.asList(talents.getSelectedSkills()));
        yaml.set("ultimate-skill", talents.getUltimateSkill());
        return yaml.saveToString();
    }
    public void saveAllPlayerTalents() { players.forEach(this::savePlayerTalents); }
    public void unloadPlayer(UUID id) {
        PlayerTalents talents = players.remove(id);
        if (talents != null) savePlayerTalents(id, talents);
        broken.remove(id); refunds.remove(id);
    }
    public void shutdown() { saveAllPlayerTalents(); players.clear(); }

    // ---- what players do

    public boolean upgradeTalent(Player player, String id) {
        Talent talent = findTalent(id);
        if (talent == null) { player.sendMessage("§c沒有這個天賦：" + id); return false; }
        if (broken.contains(player.getUniqueId())) { player.sendMessage("§c你的天賦存檔讀取失敗，已停止學習以保護原始資料，請通知管理員。"); return false; }
        PlayerTalents talents = getPlayerTalents(player);
        TalentTree tree = trees.get(talent.branch());
        String locked = talent.locked(talents.getTalentLevels(), talents.points(tree), tree.talents());
        if (locked != null) { player.sendMessage("§c" + locked + "。"); return false; }
        var stats = plugin.getPlayerStatsManager().getStats(player);
        if (!stats.spendTalentPoints(1)) { player.sendMessage("§c天賦點數不足。升級會得到點數。"); return false; }
        int rank = talents.learn(id);
        plugin.getPlayerStatsManager().saveBefore(player.getUniqueId(), file(player.getUniqueId()).toPath(), text(talents));
        player.sendMessage("§a學會了 §e" + talent.name() + "§a，等級 §6" + rank + "§7／" + talent.maxRank());
        player.playSound(player.getLocation(), "entity.player.levelup", 1f, 1.2f);
        if (rank == 1 && talent.type().castable()) equipIfFree(player, talents, talent);
        if (rank == talent.maxRank()) for (Talent other : tree.talents().values()) if (id.equals(other.changes()) && talents.getTalentLevel(other.id()) <= 0)
            player.sendMessage("§7「" + talent.name() + "」練滿了。同一頁最左邊那排，可以學它的變招 §d" + other.name() + "§7。");
        return true;
    }
    /** A freshly learned skill goes straight into the first free slot, so a new player can use it at once. */
    private void equipIfFree(Player player, PlayerTalents talents, Talent talent) {
        if (talent.ultimate()) {
            if (talents.getUltimateSkill() == null) { talents.setUltimateSkill(talent.id()); player.sendMessage("§7已放入大絕槽，按 §fShift＋F §7施放。"); }
        } else for (int slot = 0; slot < PlayerTalents.SLOTS; slot++) if (talents.getSelectedSkills()[slot] == null) {
            talents.setSelectedSkill(slot, talent.id());
            player.sendMessage("§7已放入技能槽，按 §f" + (slot == 4 ? "F" : String.valueOf(slot + 1)) + " §7施放。");
            break;
        }
        savePlayerTalents(player.getUniqueId(), talents);
    }
    /** What a player pays to choose anew: nothing the first time, later one emerald for every point they get back. */
    public int respecPrice(Player player) {
        return player.getPersistentDataContainer().has(respecs, PersistentDataType.INTEGER) ? getPlayerTalents(player).getTotalPointsSpent() : 0;
    }
    /** The player's own way to start over. Administrators use {@link #resetAllTalents} and take no money. */
    public boolean respec(Player player) {
        if (plugin.getCombatBalance() != null && plugin.getCombatBalance().inCombat(player)) { player.sendMessage("§c戰鬥中不能重新分配天賦，請脫戰八秒後再試。"); return false; }
        if (broken.contains(player.getUniqueId()) || getPlayerTalents(player).getTotalPointsSpent() == 0) { player.sendMessage("§e你還沒有學過任何天賦。"); return false; }
        int price = respecPrice(player);
        if (!Purse.pay(player, price)) { player.sendMessage("§c重新分配要 " + price + " 顆綠寶石，你身上只有 " + Purse.of(player) + " 顆。"); return false; }
        if (!resetAllTalents(player)) return false;
        var data = player.getPersistentDataContainer();
        data.set(respecs, PersistentDataType.INTEGER, data.getOrDefault(respecs, PersistentDataType.INTEGER, 0) + 1);
        return true;
    }
    public boolean resetAllTalents(Player player) {
        PlayerTalents talents = getPlayerTalents(player);
        if (broken.contains(player.getUniqueId())) return false;
        if (talents.getTotalPointsSpent() == 0) { player.sendMessage("§e你還沒有學過任何天賦。"); return false; }
        if (plugin.getTalentRuntimes() != null) plugin.getTalentRuntimes().cancel(player);
        int points = talents.reset();
        plugin.getPlayerStatsManager().getStats(player).addTalentPoints(points);
        plugin.getPlayerStatsManager().saveAfter(player.getUniqueId(), file(player.getUniqueId()).toPath(), text(talents));
        player.sendMessage("§a所有天賦已重置，退回 §6" + points + "§a 點。");
        player.playSound(player.getLocation(), "block.grindstone.use", 1f, .8f);
        return true;
    }
    public void givePoints(Player player, int points) {
        var stats = plugin.getPlayerStatsManager().getStats(player);
        stats.addTalentPoints(points);
        plugin.getPlayerStatsManager().saveStats(player);
        player.sendMessage("§a獲得 §6" + points + "§a 點天賦點數，目前有 §6" + stats.getTalentPoints() + "§a 點。");
    }
    public boolean bindSkill(Player player, String id, int slot, boolean ultimate) {
        PlayerTalents talents = getPlayerTalents(player);
        Talent talent = findTalent(id);
        if (broken.contains(player.getUniqueId())) return false;
        if (plugin.getCombatBalance() != null && plugin.getCombatBalance().inCombat(player)) { player.sendMessage("§c戰鬥中不能更換技能，請脫戰八秒後再試。"); return false; }
        if (talent != null && talent.variant()) { player.sendMessage("§e" + talent.name() + " 是變招，不用放進技能槽，學會就有效。"); return false; }
        if (talent == null || talents.getTalentLevel(id) <= 0 || !talent.type().castable()) { player.sendMessage("§c請選擇已學會的主動技能。"); return false; }
        if (ultimate != talent.ultimate() || !ultimate && (slot < 0 || slot >= PlayerTalents.SLOTS)) { player.sendMessage("§c一般技能放 1～4 或 F，大絕放 Shift＋F。"); return false; }
        if (ultimate) talents.setUltimateSkill(id); else talents.setSelectedSkill(slot, id);
        if (plugin.getTalentRuntimes() != null) plugin.getTalentRuntimes().cancel(player);
        savePlayerTalents(player.getUniqueId(), talents);
        player.sendMessage("§a已攜帶 §e" + talent.name() + " §7（" + (ultimate ? "Shift＋F" : slot == 4 ? "F" : String.valueOf(slot + 1)) + "）");
        return true;
    }
}
