package com.customrpg.commands;

import com.customrpg.CustomRPG;
import com.customrpg.managers.WeaponManager;
import com.customrpg.managers.WeaponManager.WeaponData;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.*;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.stream.*;

/** /weapon id [player], /weapon list [word], /weapon reload */
public final class WeaponCommand implements CommandExecutor, TabCompleter {
    private final CustomRPG plugin;
    private final WeaponManager weapons;
    public WeaponCommand(CustomRPG plugin, WeaponManager weapons) { this.plugin = plugin; this.weapons = weapons; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) { sender.sendMessage(Component.text("/weapon <代號> [玩家]　拿一把武器\n/weapon list [字]　找武器\n/weapon reload　重讀武器檔", NamedTextColor.GRAY)); return true; }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "list" -> list(sender, args.length > 1 ? args[1] : "");
            case "reload" -> reload(sender);
            default -> give(sender, args);
        }
        return true;
    }
    private void give(CommandSender sender, String[] args) {
        if (args.length > 1 && !sender.hasPermission("customrpg.weapon.others")) { refuse(sender, "你不能替別人拿武器。"); return; }
        Player target = args.length > 1 ? plugin.getServer().getPlayerExact(args[1]) : sender instanceof Player self ? self : null;
        if (target == null) { refuse(sender, args.length > 1 ? "找不到玩家「" + args[1] + "」。" : "從控制台用的話，要寫給誰。"); return; }
        ItemStack item = weapons.createWeapon(args[0].toLowerCase(Locale.ROOT), plugin.getPlayerStatsManager().getStats(target).getLevel());
        if (item == null) { refuse(sender, "沒有「" + args[0] + "」這把武器。用 /weapon list 找找看。"); return; }
        Component name = item.getItemMeta().displayName();
        plugin.getItemRefs().give(target, item);
        target.sendMessage(Component.text("拿到 ", NamedTextColor.GREEN).append(name));
        if (!sender.equals(target)) sender.sendMessage(Component.text("給了 " + target.getName() + " ", NamedTextColor.GREEN).append(name));
    }
    private void list(CommandSender sender, String word) {
        List<WeaponData> found = weapons.getWeaponKeys().stream().map(weapons::getWeaponData).filter(weapon -> matches(weapon, word.toLowerCase(Locale.ROOT))).toList();
        sender.sendMessage(Component.text("武器 " + found.size() + " 把" + (word.isEmpty() ? "" : "，含有「" + word + "」"), NamedTextColor.GOLD));
        for (WeaponData weapon : found) sender.sendMessage(Component.text("Lv." + weapon.getMinLevel() + " ", NamedTextColor.GRAY)
                .append(Component.text(weapon.getDisplayName(), weapon.getRarity().color)).append(Component.text("　" + weapon.getKey(), NamedTextColor.DARK_GRAY))
                .clickEvent(ClickEvent.suggestCommand("/weapon " + weapon.getKey())).hoverEvent(HoverEvent.showText(Component.text("點一下填入指令"))));
    }
    private static boolean matches(WeaponData weapon, String word) {
        return Stream.of(weapon.getKey(), weapon.getDisplayName(), weapon.getCategory().displayName, weapon.getRarity().displayName).anyMatch(text -> text.contains(word));
    }
    private void reload(CommandSender sender) {
        if (!sender.hasPermission("customrpg.admin")) { refuse(sender, "重讀檔案需要管理員。"); return; }
        plugin.getConfigManager().reloadAllConfigs();
        plugin.getWeaponService().reload();
        sender.sendMessage(Component.text("武器檔重讀好了，共 " + weapons.getWeaponCount() + " 把。有問題的會寫在伺服器紀錄裡。", NamedTextColor.GREEN));
    }
    private static void refuse(CommandSender sender, String reason) { sender.sendMessage(Component.text(reason, NamedTextColor.RED)); }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        Stream<String> words = args.length == 1 ? Stream.concat(Stream.of("list", "reload"), weapons.getWeaponKeys().stream())
                : args.length == 2 && !args[0].equalsIgnoreCase("list") ? plugin.getServer().getOnlinePlayers().stream().map(Player::getName) : Stream.empty();
        return words.filter(word -> word.toLowerCase(Locale.ROOT).contains(typed)).collect(Collectors.toList());
    }
}
