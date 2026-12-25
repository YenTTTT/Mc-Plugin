package com.customrpg.listeners;

import com.customrpg.commands.ProtectAreaCommand;
import com.customrpg.managers.ProtectionAreaManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Set;

/** Keeps wild monsters out of protected areas, and the tool that draws them out of everybody's bag. */
public final class ProtectAreaListener implements Listener {
    private static final Set<SpawnReason> WILD = Set.of(SpawnReason.NATURAL, SpawnReason.SPAWNER, SpawnReason.REINFORCEMENTS, SpawnReason.RAID, SpawnReason.PATROL);
    private final ProtectionAreaManager areas;
    public ProtectAreaListener(ProtectionAreaManager areas) { this.areas = areas; }

    @EventHandler(priority = EventPriority.HIGHEST) public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || !ProtectAreaCommand.tool(event.getItem())) return;
        event.setCancelled(true);
        if (!player.hasPermission("customrpg.admin")) { ProtectAreaCommand.takeBack(player); return; }
        var block = event.getClickedBlock();
        if (block == null) return;
        boolean first = event.getAction().isLeftClick(), both = areas.corner(player, first, block.getLocation());
        player.sendMessage(Component.text((first ? "第一個角：" : "第二個角：") + block.getX() + "," + block.getZ() + (both ? "。接著 /protectarea create <名稱>" : ""), NamedTextColor.GREEN));
    }
    @EventHandler public void onDrop(PlayerDropItemEvent event) { if (ProtectAreaCommand.tool(event.getItemDrop().getItemStack())) event.getItemDrop().remove(); }
    @EventHandler public void onJoin(PlayerJoinEvent event) { ProtectAreaCommand.takeBack(event.getPlayer()); }
    @EventHandler public void onQuit(PlayerQuitEvent event) { ProtectAreaCommand.takeBack(event.getPlayer()); areas.forget(event.getPlayer()); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void onSpawn(CreatureSpawnEvent event) {
        if (WILD.contains(event.getSpawnReason()) && areas.isInProtectedArea2D(event.getLocation())) event.setCancelled(true);
    }
}
