package com.customrpg.crown.keep;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownModule;
import com.customrpg.crown.CrownPart;
import com.customrpg.rewards.Reward;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VisualStage;
import com.customrpg.utils.Explain;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.*;
import org.bukkit.block.data.Directional;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.logging.Level;

/**
 * The chests of the map. Those that wait for treasure in the dungeons hold some for everybody, again after a while;
 * the empty ones in people's houses each hide one small thing that a player finds once.
 */
public final class Treasures implements CrownPart, Listener {
    /** Nobody loots a room whose owners are still standing in it. */
    private static final double GUARDS = 10;
    private static final int LID = 40;
    record Find(String text, Reward reward) {}

    private final CustomRPG plugin;
    private final CrownModule crown;
    private final NavigableMap<Integer, Reward> dungeons = new TreeMap<>();
    private final NavigableMap<Integer, Find> milestones = new TreeMap<>();
    private final List<Find> homes = new ArrayList<>();
    private List<String> again = List.of();
    private long refill;
    /** How many people hold each lid open. */
    private final Map<Location, Integer> lids = new HashMap<>();

    public Treasures(CustomRPG plugin, CrownModule crown) { this.plugin = plugin; this.crown = crown; }

    @Override public void start() {
        read(crown.world().read("crown/treasures.yml"));
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }
    @Override public void shutdown() {
        HandlerList.unregisterAll(this);
        for (Location lid : List.copyOf(lids.keySet())) if (lid.getBlock().getState() instanceof Lidded chest) chest.close();
        lids.clear();
    }
    @Override public void reload() { read(crown.world().read("crown/treasures.yml")); }

    private void read(ConfigurationSection file) {
        dungeons.clear(); milestones.clear(); homes.clear();
        refill = Math.round(Math.max(0, file.getDouble("refill-hours", 20)) * 3_600_000);
        again = file.getStringList("again");
        each(file, "dungeons", (level, row) -> dungeons.put(level, Reward.parse(row)));
        each(file, "milestones", (count, row) -> milestones.put(count, find(row)));
        int number = 0;
        for (var row : file.getMapList("homes")) {
            int n = ++number;
            entry("homes 第 " + n + " 筆", () -> homes.add(find(new MemoryConfiguration().createSection("find", row))));
        }
    }
    /** Sections whose names are numbers. */
    private void each(ConfigurationSection file, String name, java.util.function.BiConsumer<Integer, ConfigurationSection> reader) {
        var rows = file.getConfigurationSection(name);
        if (rows != null) for (String number : rows.getKeys(false)) entry(name + "." + number, () -> reader.accept(Integer.parseInt(number), rows.getConfigurationSection(number)));
    }
    private static Find find(ConfigurationSection row) {
        String text = row.getString("text", "");
        if (text.isBlank()) throw Explain.missing("text");
        return new Find(text, Reward.parse(row));
    }
    private void entry(String where, Runnable read) {
        try { read.run(); }
        catch (RuntimeException broken) { plugin.getLogger().log(Level.WARNING, "[Crown] treasures.yml 的 " + where + "：" + Explain.why(broken)); }
    }

    @EventHandler(priority = EventPriority.NORMAL) public void onOpen(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null || !crown.world().is(block.getWorld()) || Keeper.builder(event.getPlayer())) return;
        if (block.getType() != Material.CHEST && block.getType() != Material.TRAPPED_CHEST || !(block.getState() instanceof Chest chest)) return;
        boolean treasure = chest.getLootTable() != null;
        // Whatever an administrator has put into a chest is meant to be found there.
        if (!treasure && !chest.getBlockInventory().isEmpty()) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (treasure) treasure(event.getPlayer(), block);
        else rummage(event.getPlayer(), block);
    }
    private static String key(Block block) { return block.getX() + "." + block.getY() + "." + block.getZ(); }

    private void treasure(Player player, Block block) {
        if (guarded(block)) { tell(player, "旁邊還有人看著這個箱子。先請他們走開。"); return; }
        var log = crown.progress().of(player);
        String key = "chest." + key(block);
        long left = log.time(key) + refill - System.currentTimeMillis();
        if (log.time(key) > 0 && left > 0) {
            tell(player, "空的。大約 " + Math.max(1, Math.round(left / 3_600_000.0)) + " 小時後會有人補貨。別問是誰。");
            return;
        }
        var tier = dungeons.floorEntry(crown.world().zone(block.getLocation()).maxLevel());
        if (tier == null) { tell(player, "空的。"); return; }
        log.time(key, System.currentTimeMillis());
        lift(block);
        show(player, block, true);
        tier.getValue().share(plugin, player);
        crown.progress().settle(player);
    }
    private boolean guarded(Block block) {
        return !block.getWorld().getNearbyEntities(block.getLocation().add(.5, .5, .5), GUARDS, 4, GUARDS,
                near -> near instanceof Mob && !near.isDead() && plugin.getMobManager().getCustomMobKey(near) != null).isEmpty();
    }
    private void rummage(Player player, Block block) {
        if (homes.isEmpty()) return;
        var log = crown.progress().of(player);
        int number = Math.floorMod(block.getX() * 31 + block.getY() * 7 + block.getZ() * 17, homes.size());
        if (!log.mark("home." + key(block))) {
            if (!again.isEmpty()) tell(player, again.get(number % again.size()));
            return;
        }
        Find find = homes.get(number);
        lift(block);
        show(player, block, false);
        tell(player, find.text);
        find.reward.share(plugin, player);
        Find more = milestones.get(log.add("homes", 1));
        if (more == null) return;
        player.sendMessage(Component.text("◆ " + more.text, NamedTextColor.GOLD));
        more.reward.share(plugin, player);
    }
    private static void tell(Player player, String text) { player.sendMessage(Component.text("　" + text, NamedTextColor.GRAY)); }

    private void lift(Block block) {
        Location at = block.getLocation();
        if (lids.merge(at, 1, Integer::sum) == 1 && block.getState() instanceof Lidded lid) lid.open();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!lids.containsKey(at) || lids.merge(at, -1, (all, one) -> all + one == 0 ? null : all + one) != null) return;
            if (block.getState() instanceof Lidded lid) lid.close();
        }, LID);
    }
    private void show(Player player, Block block, boolean treasure) {
        Vector front = block.getBlockData() instanceof Directional chest ? chest.getFacing().getDirection() : new Vector(0, 0, 1);
        V way = new V(front.getX(), 0, front.getZ());
        long seed = block.getLocation().hashCode();
        plugin.getVfxService().show(UUID.randomUUID(), treasure ? "treasure" : "moth", block.getLocation().add(.5, .45, .5), front,
                treasure ? TreasureVfx.shine(way, seed) : TreasureVfx.moth(way, seed), 0, VisualStage.AMBIENT);
    }
}
