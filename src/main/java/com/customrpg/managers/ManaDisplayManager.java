package com.customrpg.managers;

import com.customrpg.CustomRPG;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/** Health and mana in numbers above the hotbar. */
public class ManaDisplayManager {
    private static final TextColor GREEN = TextColor.color(0x7FD16A), YELLOW = TextColor.color(0xE8D24B), ORANGE = TextColor.color(0xE8742C), RED = TextColor.color(0xE04B3C),
            BLUE = TextColor.color(0x6FB4F0), FAINT = TextColor.color(0x4A6C94);
    private final PlayerStatsManager stats;
    private final BukkitTask task;

    public ManaDisplayManager(CustomRPG plugin, PlayerStatsManager stats) {
        this.stats = stats;
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> { for (Player player : plugin.getServer().getOnlinePlayers()) show(player); }, 0, 10);
    }
    private void show(Player player) {
        var own = stats.getStats(player);
        double most = player.getAttribute(Attribute.MAX_HEALTH).getValue(), share = player.getHealth() / most;
        player.sendActionBar(part("❤ ", player.getHealth(), most, share > .75 ? GREEN : share > .5 ? YELLOW : share > .25 ? ORANGE : RED)
                .append(Component.text("    "))
                .append(part("✦ ", Math.floor(own.getCurrentMana()), own.getMaxMana(), own.getCurrentMana() > own.getMaxMana() * .25 ? BLUE : FAINT)));
    }
    /** Somebody who is alive never reads 0. */
    private static Component part(String sign, double value, double most, TextColor color) {
        return Component.text(sign + (int) Math.ceil(value), color).append(Component.text("／" + Math.round(most), NamedTextColor.GRAY));
    }
    public void shutdown() { task.cancel(); }
}
