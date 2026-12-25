package com.customrpg.managers;

import com.customrpg.CustomRPG;
import com.customrpg.gui.ActionBar;
import com.customrpg.items.weapon.art.WeaponArts;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/** Above the hotbar: health and mana in numbers, and the skill of the weapon in hand. */
public class ManaDisplayManager implements Listener {
    private static final TextColor GREEN = TextColor.color(0x7FD16A), YELLOW = TextColor.color(0xE8D24B), ORANGE = TextColor.color(0xE8742C), RED = TextColor.color(0xE04B3C),
            BLUE = TextColor.color(0x6FB4F0), FAINT = TextColor.color(0x4A6C94);
    /** The whole line is written twice a second; a chance to press again shows and goes at once. */
    private static final int LOOK = 2, WRITE = 10;
    private final CustomRPG plugin;
    private final PlayerStatsManager stats;
    private final BukkitTask task;
    private final Set<UUID> offered = new HashSet<>();
    private int age;

    public ManaDisplayManager(CustomRPG plugin, PlayerStatsManager stats) {
        this.plugin = plugin; this.stats = stats;
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 0, LOOK);
    }
    private WeaponArts arts() { return plugin.getWeaponService() == null ? null : plugin.getWeaponService().arts(); }
    private void tick() {
        boolean write = (age += LOOK) % WRITE == 0; WeaponArts arts = arts();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            boolean offer = arts != null && arts.offering(player);
            if (offer ? offered.add(player.getUniqueId()) : offered.remove(player.getUniqueId())) { if (offer) ActionBar.forget(player); show(player); }
            else if (write) show(player);
        }
    }
    private void show(Player player) {
        if (ActionBar.busy(player)) return;
        var own = stats.getStats(player);
        double most = player.getAttribute(Attribute.MAX_HEALTH).getValue(), share = player.getHealth() / most;
        Component line = part("❤ ", player.getHealth(), most, share > .75 ? GREEN : share > .5 ? YELLOW : share > .25 ? ORANGE : RED)
                .append(Component.text("    "))
                .append(part("✦ ", Math.floor(own.getCurrentMana()), own.getMaxMana(), own.getCurrentMana() > own.getMaxMana() * .25 ? BLUE : FAINT));
        Component art = arts() == null ? null : arts().line(player);
        player.sendActionBar(art == null ? line : line.append(Component.text("    ")).append(art));
    }
    /** Somebody who is alive never reads 0. */
    private static Component part(String sign, double value, double most, TextColor color) {
        return Component.text(sign + (int) Math.ceil(value), color).append(Component.text("／" + Math.round(most), NamedTextColor.GRAY));
    }
    /** Another weapon in hand has another skill. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTask(plugin, () -> { if (player.isOnline()) show(player); });
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { offered.remove(event.getPlayer().getUniqueId()); ActionBar.forget(event.getPlayer()); }
    public void shutdown() { task.cancel(); }
}
