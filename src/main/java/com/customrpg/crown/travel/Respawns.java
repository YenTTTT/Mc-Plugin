package com.customrpg.crown.travel;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownModule;
import com.customrpg.world.Zone;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;

import java.util.*;

/** Who falls wakes up at the nearest waystone they know; far from all of them, at the one their story belongs to. */
final class Respawns implements Listener {
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Waystones stones;
    private final NavigableMap<Integer, String> hubs = new TreeMap<>();
    private static final String FELL = "scene.fell";
    private final Map<UUID, Location> fallen = new HashMap<>();
    /** Players who have lost nothing and do not know it yet, because it was their first time. */
    private final Set<UUID> puzzled = new HashSet<>();
    private List<String> lines = List.of(), bossLines = List.of();
    private String comfort = "";
    private double near;
    private int turn;
    Respawns(CustomRPG plugin, CrownModule crown, Waystones stones) { this.plugin = plugin; this.crown = crown; this.stones = stones; }

    void read(YamlConfiguration story) {
        hubs.clear();
        var rows = story.getConfigurationSection("hubs");
        if (rows != null) for (String step : rows.getKeys(false)) {
            String id = rows.getString(step, "");
            if (!step.matches("\\d{1,3}") || stones.of(id) == null) plugin.getLogger().warning("[Crown] story.yml：hubs." + step + " 寫的傳送石不存在：" + id);
            else hubs.put(Integer.parseInt(step), id);
        }
        near = story.getDouble("respawn.near", 450);
        lines = story.getStringList("respawn.lines");
        comfort = story.getString("respawn.first", "");
        bossLines = story.getStringList("respawn.boss-lines");
    }
    /** The hub of the last step this player has finished. */
    Waystones.Stone hub(Player player) {
        var entry = hubs.floorEntry(crown.progress().of(player).step() - 1);
        return entry == null ? stones.all().iterator().next() : stones.of(entry.getValue());
    }
    Waystones.Stone of(Player player, Location death) {
        var nearest = stones.nearest(player, death);
        return nearest.at().at().distance(death.getX(), death.getZ()) <= near ? nearest : hub(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        if (!crown.world().is(player.getWorld())) return;
        fallen.put(player.getUniqueId(), player.getLocation());
        if (event.getKeepInventory() && crown.progress().of(player).mark(FELL)) puzzled.add(player.getUniqueId());
    }
    /** Runs after everybody who has an opinion of their own, such as a bed. */
    @EventHandler(priority = EventPriority.HIGHEST) public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Location death = Optional.ofNullable(fallen.remove(player.getUniqueId())).orElseGet(player::getLocation);
        if (!crown.world().is(death.getWorld())) return;
        // A friend holds out a hand: nobody walks back from a waystone, and nobody comments on it.
        if (plugin.getTalentRuntimes() != null && plugin.getTalentRuntimes().fallen().rising(player)) return;
        var stone = of(player, death);
        event.setRespawnLocation(stones.place(stone));
        if (puzzled.remove(player.getUniqueId())) crown.quests().narrator().later(player, 60, () -> player.sendMessage(Component.text("　" + comfort, NamedTextColor.AQUA)));
        var said = crown.world().zone(death).kind() == Zone.Kind.BOSS && !bossLines.isEmpty() ? bossLines : lines;
        if (said.isEmpty()) return;
        String line = said.get(turn++ % said.size()).replace("{place}", stone.at().name());
        crown.quests().narrator().later(player, 15, () -> player.sendMessage(Component.text("　" + line, NamedTextColor.GRAY, TextDecoration.ITALIC)));
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { fallen.remove(event.getPlayer().getUniqueId()); puzzled.remove(event.getPlayer().getUniqueId()); }
}
