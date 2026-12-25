package com.customrpg.crown.keep;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.crown.CrownModule;
import com.customrpg.crown.CrownPart;
import com.customrpg.gui.ActionBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/** Players do not fight each other in the story world unless its owner allows it, and even then never in a town or within a party. */
public final class Truce implements CrownPart, Listener {
    private final CustomRPG plugin;
    private final CrownModule crown;
    public Truce(CustomRPG plugin, CrownModule crown) { this.plugin = plugin; this.crown = crown; }

    @SuppressWarnings("deprecation") // Skills ask the world the same way.
    @Override public void start() {
        boolean fights = crown.world().enabled("pvp", false);
        crown.world().world().setPVP(fights);
        if (fights) plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }
    @Override public void shutdown() { HandlerList.unregisterAll(this); }
    @Override public void reload() { shutdown(); start(); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim) || !crown.world().is(victim.getWorld())) return;
        Player attacker = CombatBalance.playerSource(event.getDamager());
        if (attacker == null || attacker.equals(victim)) return;
        boolean town = town(victim) || town(attacker);
        if (!town && !plugin.getParties().together(attacker, victim)) return;
        event.setCancelled(true);
        if (town) ActionBar.say(attacker, Component.text("鎮上停戰。要打，出去打。", NamedTextColor.GRAY));
    }
    private boolean town(Player player) { return plugin.getWorldZoneManager().isSafeZone(player.getLocation()); }
}
