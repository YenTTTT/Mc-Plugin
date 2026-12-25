package com.customrpg.world;

import com.customrpg.CustomRPG;
import com.customrpg.gui.ActionBar;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.player.*;

import java.util.*;

/** Tells travellers where they are, keeps monsters out of towns and calls off hunts that go too far. */
public final class ZoneListener implements Listener {
    /** Walking along a border must not flood the screen with the same names. */
    private static final long REPEAT = 45_000;
    private final CustomRPG plugin;
    private final Map<UUID, String> current = new HashMap<>();
    private final Map<UUID, Map<String, Long>> announced = new HashMap<>();

    public ZoneListener(CustomRPG plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.COMMAND || event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CUSTOM) return;
        if (event.getEntity() instanceof Enemy && plugin.getWorldZoneManager().isSafeZone(event.getLocation())) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (event.getEntity() instanceof Mob mob && plugin.getMobLeashManager().shouldCancelTarget(mob, event.getTarget())) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom(), to = event.getTo();
        if (from.getBlockX() != to.getBlockX() || from.getBlockZ() != to.getBlockZ() || from.getBlockY() != to.getBlockY()) enter(event.getPlayer(), to);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) { enter(event.getPlayer(), event.getTo()); }
    @EventHandler public void onJoin(PlayerJoinEvent event) { enter(event.getPlayer(), event.getPlayer().getLocation()); }
    @EventHandler public void onWorldChange(PlayerChangedWorldEvent event) { enter(event.getPlayer(), event.getPlayer().getLocation()); }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        current.remove(event.getPlayer().getUniqueId());
        announced.remove(event.getPlayer().getUniqueId());
    }

    private void enter(Player player, Location at) {
        if (at == null || at.getWorld() == null) return;
        String key = plugin.getWorldZoneManager().getZoneKey(at);
        if (key.equals(current.put(player.getUniqueId(), key)) || !plugin.getWorldZoneManager().isNotificationEnabled()) return;
        long now = System.currentTimeMillis();
        var seen = announced.computeIfAbsent(player.getUniqueId(), ignored -> new HashMap<>());
        seen.values().removeIf(when -> now - when > REPEAT);
        if (seen.put(key, now) != null) return;
        Zone zone = plugin.getWorldZoneManager().getZone(at);
        String line = plugin.getWorldZoneManager().getDescription(at);
        // Open country is worth a line at the bottom, a place with a name deserves the middle of the screen.
        if (zone.kind() == Zone.Kind.WILD) ActionBar.say(player, net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection()
                .deserialize("§6" + zone.name() + " §8| " + line));
        else player.sendTitle((zone.safe() ? "§a" : "§6") + zone.name(), line, 8, 45, 14);
    }
}
