package com.customrpg.commands;

import com.customrpg.managers.ManaManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.List;

/** /mana lets an administrator try skills without counting. Again, or a restart, ends it. */
public final class ManaCommand implements TabExecutor {
    private final ManaManager mana;
    public ManaCommand(ManaManager mana) { this.mana = mana; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(RpgCommand.ADMIN)) sender.sendMessage(Component.text("這個要管理員才能用。", NamedTextColor.RED));
        else if (!(sender instanceof Player player)) sender.sendMessage("主控台沒有魔力。");
        else player.sendMessage(mana.toggleEndless(player) ? Component.text("魔力用不完了。再打一次 /mana 就恢復。", NamedTextColor.GREEN) : Component.text("魔力又要省著用了。", NamedTextColor.GRAY));
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) { return List.of(); }
}
