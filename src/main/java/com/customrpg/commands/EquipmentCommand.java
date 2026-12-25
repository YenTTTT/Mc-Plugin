package com.customrpg.commands;

import com.customrpg.CustomRPG;
import com.customrpg.equipment.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.*;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.stream.*;

/** /equipment, /equipment give id [player], /equipment list [word], /equipment reload */
public final class EquipmentCommand implements CommandExecutor, TabCompleter {
    private static final String GIVE = "customrpg.equipment.give", RELOAD = "customrpg.equipment.reload";
    private final CustomRPG plugin;
    private final EquipmentManager equipment;
    public EquipmentCommand(CustomRPG plugin) { this.plugin = plugin; equipment = plugin.getEquipmentManager(); }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (args.length == 0 ? "open" : args[0].toLowerCase(Locale.ROOT)) {
            case "open" -> { if (sender instanceof Player player) plugin.getEquipmentGUI().openEquipmentGUI(player); else help(sender); }
            case "give" -> give(sender, args);
            case "list" -> list(sender, args.length > 1 ? args[1] : "");
            case "reload" -> reload(sender);
            default -> help(sender);
        }
        return true;
    }
    private static void help(CommandSender sender) {
        sender.sendMessage(Component.text("/equipment　打開裝備畫面\n/equipment give <代號> [玩家]　拿一件\n/equipment list [字]　找裝備\n/equipment reload　重讀裝備檔", NamedTextColor.GRAY));
    }
    private void give(CommandSender sender, String[] args) {
        if (!sender.hasPermission(GIVE)) { refuse(sender, "拿裝備需要管理員。"); return; }
        if (args.length < 2) { refuse(sender, "要寫代號。用 /equipment list 找找看。"); return; }
        Player target = args.length > 2 ? plugin.getServer().getPlayerExact(args[2]) : sender instanceof Player self ? self : null;
        if (target == null) { refuse(sender, args.length > 2 ? "找不到玩家「" + args[2] + "」。" : "從控制台用的話，要寫給誰。"); return; }
        String id = args[1].toLowerCase(Locale.ROOT);
        ItemStack item = equipment.item(id, plugin.getPlayerStatsManager().getStats(target).getLevel());
        if (item == null) { refuse(sender, "沒有「" + args[1] + "」這件裝備。用 /equipment list 找找看。"); return; }
        Component name = EquipmentText.name(equipment.createEquipment(id));
        plugin.getItemRefs().give(target, item);
        target.sendMessage(Component.text("拿到 ", NamedTextColor.GREEN).append(name));
        if (!sender.equals(target)) sender.sendMessage(Component.text("給了 " + target.getName() + " ", NamedTextColor.GREEN).append(name));
    }
    private void list(CommandSender sender, String word) {
        if (!sender.hasPermission(GIVE)) { refuse(sender, "看清單需要管理員。"); return; }
        List<EquipmentData> found = equipment.getEquipmentTemplates().values().stream().filter(data -> matches(data, word.toLowerCase(Locale.ROOT))).toList();
        sender.sendMessage(Component.text("裝備 " + found.size() + " 件" + (word.isEmpty() ? "" : "，含有「" + word + "」"), NamedTextColor.GOLD));
        for (EquipmentData data : found) sender.sendMessage(Component.text("Lv." + data.getRequiredLevel() + " " + data.getSlot().getDisplayName() + " ", NamedTextColor.GRAY)
                .append(EquipmentText.name(data)).append(Component.text("　" + data.getId(), NamedTextColor.DARK_GRAY))
                .clickEvent(ClickEvent.suggestCommand("/equipment give " + data.getId())).hoverEvent(HoverEvent.showText(Component.text("點一下填入指令"))));
    }
    private static boolean matches(EquipmentData data, String word) {
        return Stream.of(data.getId(), data.getName(), data.getSlot().getDisplayName(), data.getRarity().getDisplayName()).anyMatch(text -> text.contains(word));
    }
    private void reload(CommandSender sender) {
        if (!sender.hasPermission(RELOAD)) { refuse(sender, "重讀檔案需要管理員。"); return; }
        equipment.reload();
        plugin.getServer().getOnlinePlayers().forEach(equipment::changed);
        sender.sendMessage(Component.text("裝備檔重讀好了，共 " + equipment.getEquipmentTemplates().size() + " 件，" + equipment.sets().size() + " 套。有問題的會寫在伺服器紀錄裡。", NamedTextColor.GREEN));
    }
    private static void refuse(CommandSender sender, String reason) { sender.sendMessage(Component.text(reason, NamedTextColor.RED)); }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(GIVE)) return List.of();
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        boolean gives = args[0].equalsIgnoreCase("give");
        Stream<String> words = args.length == 1 ? Stream.of("open", "give", "list", "reload")
                : args.length == 2 && gives ? equipment.getEquipmentTemplates().keySet().stream()
                : args.length == 3 && gives ? plugin.getServer().getOnlinePlayers().stream().map(Player::getName) : Stream.empty();
        return words.filter(word -> word.toLowerCase(Locale.ROOT).contains(typed)).collect(Collectors.toList());
    }
}
