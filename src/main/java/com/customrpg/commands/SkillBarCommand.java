package com.customrpg.commands;

import com.customrpg.listeners.SkillBarListener;
import com.customrpg.managers.SkillBarManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.List;

/** /skillbar turns the number keys into skills and back. */
public class SkillBarCommand implements TabExecutor {
    private final SkillBarManager manager;
    private final SkillBarListener bar;
    public SkillBarCommand(SkillBarManager manager, SkillBarListener bar) { this.manager = manager; this.bar = bar; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("主控台沒有技能可以放。"); return true; }
        boolean on = manager.toggle(player);
        if (on) bar.showSkillBarHud(player, -1); else bar.hideSkillBarHud(player);
        player.sendMessage(on ? Component.text("快捷技能打開了。1～4 和 F 放天賦，Shift＋F 放大絕，5 和 Shift＋5 放種族技能。武器放 6～9。", NamedTextColor.GREEN)
                : Component.text("快捷技能關掉了。1～9 又是普通的物品欄。", NamedTextColor.GRAY));
        player.playSound(player, on ? Sound.BLOCK_BEACON_ACTIVATE : Sound.BLOCK_BEACON_DEACTIVATE, SoundCategory.PLAYERS, .5f, 1.4f);
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) { return List.of(); }
}
