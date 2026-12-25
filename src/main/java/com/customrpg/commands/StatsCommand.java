package com.customrpg.commands;

import com.customrpg.CustomRPG;
import com.customrpg.gui.StatsGUI;
import com.customrpg.players.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.*;

/** /stats opens one's own attributes. Administrators and the console read those of others as text. */
public final class StatsCommand implements TabExecutor {
    private final CustomRPG plugin;
    private final StatsGUI screen;
    public StatsCommand(CustomRPG plugin, StatsGUI screen) { this.plugin = plugin; this.screen = screen; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || !sender.hasPermission(RpgCommand.ADMIN)) {
            if (sender instanceof Player player) screen.open(player); else sender.sendMessage("/stats <玩家>");
            return true;
        }
        Player player = plugin.getServer().getPlayerExact(args[0]);
        if (player == null) sender.sendMessage(Component.text("找不到 " + args[0] + "。要在線上才看得到。", NamedTextColor.RED));
        else report(sender, player);
        return true;
    }
    private void report(CommandSender sender, Player player) {
        var manager = plugin.getPlayerStatsManager();
        PlayerStats stats = manager.getStats(player);
        var sheet = CharacterSheet.of(plugin, player);
        sender.sendMessage(Component.text(player.getName() + "　" + stats.getLevel() + " 級　", NamedTextColor.GOLD)
                .append(text("經驗 " + stats.getExp() + "／" + manager.getRequiredExp(stats.getLevel()) + "　沒用的點數：屬性 " + stats.getStatPoints() + "、天賦 " + stats.getTalentPoints())));
        for (Stat stat : Stat.values()) sender.sendMessage(Component.text(stat.label + " " + stat.total(stats), stat.color)
                .append(text("　自己 " + stat.own(stats) + "　種族 " + stat.race(stats) + "　裝備 " + stat.gear(stats))));
        sender.sendMessage(text(String.format(Locale.ROOT, "生命 %.0f　魔力 %.0f（每秒 %.2f）　減傷 %.1f%%　暴擊 %.1f%%　武器一下 %.1f　技能 100%% %.1f",
                sheet.health(), sheet.mana(), sheet.regen(), sheet.reduction() * 100, sheet.crit() * 100, sheet.hit(), sheet.skill())));
    }
    private static Component text(String text) { return Component.text(text, NamedTextColor.GRAY); }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 && sender.hasPermission(RpgCommand.ADMIN) ? RpgCommand.starting(args[0], RpgCommand.players(plugin)) : List.of();
    }
}
