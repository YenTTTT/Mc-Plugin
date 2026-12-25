package com.customrpg.commands;

import com.customrpg.CustomRPG;
import com.customrpg.gui.TalentMainMenuGUI;
import com.customrpg.managers.TalentManager;
import com.customrpg.players.PlayerTalents;
import com.customrpg.talents.TalentBranch;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.stream.Stream;

/** /talent opens the menu, /talent fire one branch. Giving, resetting, looking, ending cooldowns and reloading are for administrators. */
public class TalentCommand implements CommandExecutor, TabCompleter {
    private static final List<String> ADMIN = List.of("give", "reset", "info", "ready", "reload");
    private final CustomRPG plugin;
    private final TalentManager talents;
    private final TalentMainMenuGUI menu;

    public TalentCommand(CustomRPG plugin, TalentManager talents, TalentMainMenuGUI menu) { this.plugin = plugin; this.talents = talents; this.menu = menu; }

    private static boolean admin(CommandSender sender) { return sender.hasPermission("customrpg.talent.admin"); }
    private static Optional<TalentBranch> branch(String word) { return Stream.of(TalentBranch.values()).filter(branch -> branch.name().equalsIgnoreCase(word)).findFirst(); }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String word = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        var branch = branch(word);
        if (word.isEmpty() || branch.isPresent()) {
            if (!(sender instanceof Player player)) sender.sendMessage("§c只有玩家可以打開天賦選單。");
            else if (branch.isPresent()) plugin.getTalentTreeGUI().open(player, branch.get());
            else menu.open(player);
            return true;
        }
        if (!ADMIN.contains(word)) { help(sender); return true; }
        if (!admin(sender)) {
            if (word.equals("reset") && sender instanceof Player player) { player.sendMessage("§7點選單右下角的砂輪就能重新分配天賦。"); menu.open(player); }
            else sender.sendMessage("§c你沒有權限使用這個指令。");
            return true;
        }
        switch (word) {
            case "give" -> give(sender, args);
            case "reset" -> { Player target = target(sender, args); if (target != null) reset(sender, target); }
            case "info" -> { Player target = target(sender, args); if (target != null) info(sender, target); }
            case "ready" -> { Player target = target(sender, args); if (target != null) ready(sender, target); }
            default -> reload(sender);
        }
        return true;
    }
    /** The named player, or the sender when no name is given. Says so when there is nobody. */
    private Player target(CommandSender sender, String[] args) {
        Player target = args.length > 1 ? plugin.getServer().getPlayerExact(args[1]) : sender instanceof Player self ? self : null;
        if (target == null) sender.sendMessage(args.length > 1 ? "§c玩家 " + args[1] + " 不在線上。" : "§c請寫上玩家名稱。");
        return target;
    }
    private void give(CommandSender sender, String[] args) {
        int points = 0;
        try { if (args.length == 3) points = Integer.parseInt(args[2]); } catch (NumberFormatException notANumber) { /* explained below */ }
        if (points < 1 || points > 1000) { sender.sendMessage("§c用法：/talent give <玩家> <1～1000>"); return; }
        Player target = target(sender, args);
        if (target == null) return;
        talents.givePoints(target, points);
        sender.sendMessage("§a已給 " + target.getName() + " " + points + " 點天賦點數。");
    }
    private void reset(CommandSender sender, Player target) {
        if (!talents.resetAllTalents(target)) { sender.sendMessage("§c" + target.getName() + " 沒有可以重置的天賦。"); return; }
        sender.sendMessage("§a已重置 " + target.getName() + " 的天賦。");
        if (target != sender) target.sendMessage("§e管理員重置了你的天賦。");
    }
    private void ready(CommandSender sender, Player target) {
        plugin.getTalentSkillManager().resetCooldowns(target);
        if (plugin.getRacialSkillManager() != null) plugin.getRacialSkillManager().resetCooldowns(target);
        if (plugin.getWeaponService() != null) plugin.getWeaponService().arts().resetCooldowns(target);
        sender.sendMessage("§a" + target.getName() + " 的天賦、種族技能和武器絕招全部冷卻完畢。");
    }
    private void info(CommandSender sender, Player target) {
        PlayerTalents own = talents.getPlayerTalents(target);
        sender.sendMessage("§6" + target.getName() + "§7：可用 §a" + own.getAvailablePoints() + "§7 點，已用 §e" + own.getTotalPointsSpent() + "§7 點");
        for (TalentBranch branch : TalentBranch.values()) {
            int points = own.points(talents.getTalentTree(branch));
            if (points > 0) sender.sendMessage("§7　" + branch.getDisplayName() + " " + points);
        }
        List<String> carried = own.equippedSkills().stream().map(talents::findTalent).filter(Objects::nonNull).map(talent -> talent.name()).toList();
        if (!carried.isEmpty()) sender.sendMessage("§7攜帶：§f" + String.join("、", carried));
    }
    private void reload(CommandSender sender) {
        if (plugin.getTalentRuntimes() != null) plugin.getTalentRuntimes().clear();
        boolean clean = talents.reloadConfigurations();
        plugin.getTalentTreeGUI().cleanup();
        menu.cleanup();
        sender.sendMessage(clean ? "§a天賦設定已重新載入。玩家的點數與技能槽不變，場上的技能已清除。"
                : "§e天賦設定有錯誤，出錯的流派改用內建版本，細節在主控台。");
    }
    private static void help(CommandSender sender) {
        sender.sendMessage("§e/talent §7打開天賦選單");
        sender.sendMessage("§e/talent <流派代號> §7直接打開某一系，例如 /talent fire");
        if (!admin(sender)) return;
        sender.sendMessage("§e/talent give <玩家> <點數> §7給天賦點數");
        sender.sendMessage("§e/talent reset [玩家] §7重置天賦，不收費");
        sender.sendMessage("§e/talent info [玩家] §7查看學了什麼");
        sender.sendMessage("§e/talent ready [玩家] §7天賦、種族技能和武器絕招的冷卻全部歸零，試招用");
        sender.sendMessage("§e/talent reload §7重新載入設定");
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        Stream<String> words = Stream.empty();
        if (args.length == 1) words = Stream.concat(Stream.concat(Stream.of(TalentBranch.values()).map(branch -> branch.name().toLowerCase(Locale.ROOT)), Stream.of("help")), admin(sender) ? ADMIN.stream() : Stream.empty());
        else if (args.length == 2 && admin(sender) && ADMIN.indexOf(args[0].toLowerCase(Locale.ROOT)) >= 0 && !args[0].equalsIgnoreCase("reload")) words = plugin.getServer().getOnlinePlayers().stream().map(Player::getName);
        else if (args.length == 3 && admin(sender) && args[0].equalsIgnoreCase("give")) words = Stream.of("1", "5", "10");
        String start = args[args.length - 1].toLowerCase(Locale.ROOT);
        return words.filter(word -> word.toLowerCase(Locale.ROOT).startsWith(start)).toList();
    }
}
