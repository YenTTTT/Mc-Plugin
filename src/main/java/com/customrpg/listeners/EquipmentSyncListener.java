package com.customrpg.listeners;

import com.customrpg.CustomRPG;
import com.customrpg.equipment.EquipmentItems;
import com.customrpg.equipment.EquipmentManager;
import com.customrpg.gui.ActionBar;
import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;

import java.util.*;

/** Tells the equipment service when somebody comes, goes, or wears something else than before, however that happened. */
public final class EquipmentSyncListener implements Listener {
    private final CustomRPG plugin;
    private final EquipmentManager equipment;
    private final Set<UUID> due = new HashSet<>();
    public EquipmentSyncListener(CustomRPG plugin, EquipmentManager equipment) { this.plugin = plugin; this.equipment = equipment; }

    /** Once in the next tick, however many pieces change together. */
    private void later(Player player) {
        if (!due.add(player.getUniqueId())) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            due.remove(player.getUniqueId());
            if (!player.isOnline()) return;
            equipment.changed(player);
            plugin.getEquipmentGUI().refresh(player);
        });
    }
    @EventHandler public void join(PlayerJoinEvent event) { equipment.loadPlayerEquipment(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR) public void quit(PlayerQuitEvent event) { equipment.unloadPlayerEquipment(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR) public void armor(PlayerArmorChangeEvent event) { later(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR) public void respawn(PlayerRespawnEvent event) { later(event.getPlayer()); }

    /** An accessory in the hand goes on with a right click, like armour does. */
    @EventHandler public void use(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_AIR
                || event.getItem() == null || event.getItem().getType() != EquipmentItems.TRINKET || !equipment.knows(event.getItem())) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        ActionBar.say(player, equipment.equip(player, player.getInventory().getHeldItemSlot()).message());
    }
}
