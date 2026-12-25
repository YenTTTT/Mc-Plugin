package com.customrpg.commands;

import com.customrpg.CustomRPG;
import com.customrpg.gui.*;
import com.customrpg.races.*;
import com.customrpg.talents.Talent;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.*;

/** /race opens the menu; info and list for everybody; set, reset and reload for admins. */
public class RaceCommand implements CommandExecutor, TabCompleter {
    private static final String ADMIN = "customrpg.race.admin";
    private final CustomRPG plugin;
    private final RaceManager races;
    private final RaceGUI menu;

    public RaceCommand(CustomRPG plugin, RaceManager races, RaceGUI menu) { this.plugin = plugin; this.races = races; this.menu = menu; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String what = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (List.of("set", "reset", "reload").contains(what) && !sender.hasPermission(ADMIN)) { sender.sendMessage("§c你沒有權限。"); return true; }
        switch (what) {
            case "" -> { if (sender instanceof Player player) menu.openOwn(player); else sender.sendMessage("§c選種族要本人來。"); }
            case "info" -> { Player target = target(sender, args); if (target != null) info(sender, target); }
            case "list" -> races.getAllRaces().forEach(race -> sender.sendMessage("§e" + race.getId() + " §7" + race.getDisplayName() + " §8" + race.getHome()));
            case "set" -> {
                Player target = args.length < 3 ? null : target(sender, args);
                RaceData race = args.length < 3 ? null : races.getRaceData(args[2]);
                if (args.length < 3) sender.sendMessage("§c用法：/race set <玩家> <種族>");
                else if (target != null && race == null) sender.sendMessage("§c沒有這個種族。可以用：" + String.join(", ", races.getAllRaceIds()));
                else if (target != null && races.setPlayerRace(target, race.getId())) {
                    sender.sendMessage("§a" + target.getName() + " 現在是" + race.getDisplayName() + "§a。");
                    target.sendMessage("§a你現在是" + race.getDisplayName() + "§a了。");
                } else if (target != null) sender.sendMessage("§c沒有改成，原本的種族還在。" + races.getLastError());
            }
            case "reset" -> {
                Player target = args.length < 2 ? null : target(sender, args);
                if (args.length < 2) sender.sendMessage("§c用法：/race reset <玩家>");
                else if (target != null && races.tryResetPlayerRace(target)) {
                    sender.sendMessage("§a" + target.getName() + " 可以重新選種族了。");
                    target.sendMessage("§e你可以重新選一次種族：/race");
                } else if (target != null) sender.sendMessage("§c沒有重置成，原本的種族還在。" + races.getLastError());
            }
            case "reload" -> sender.sendMessage(races.reloadConfiguration() ? "§a已重新讀取 " + races.getRaceCount() + " 個種族，線上玩家也更新了。" : "§c讀取失敗，先沿用舊的設定。" + races.getLastError());
            default -> {
                sender.sendMessage("§e/race §7選種族、換種族技能");
                sender.sendMessage("§e/race info [玩家] §7看種族加成");
                sender.sendMessage("§e/race list §7所有種族");
                if (sender.hasPermission(ADMIN)) sender.sendMessage("§c/race set <玩家> <種族>、/race reset <玩家>、/race reload");
            }
        }
        return true;
    }
    private Player target(CommandSender sender, String[] args) {
        if (args.length < 2) { if (sender instanceof Player self) return self; sender.sendMessage("§c請指定玩家。"); return null; }
        Player found = plugin.getServer().getPlayerExact(args[1]);
        if (found == null) sender.sendMessage("§c" + args[1] + " 不在線上。");
        return found;
    }
    private void info(CommandSender sender, Player target) {
        RaceData race = races.getPlayerRaceData(target);
        if (!races.isPlayerDataAvailable(target)) { sender.sendMessage("§c種族資料讀不出來，選擇先鎖住。請管理員檢查 data/races 裡的檔案。"); return; }
        if (race == null) { sender.sendMessage("§e" + target.getName() + (races.hasRace(target) ? " 選過的種族已經停用。" : " 還沒有選種族。")); return; }
        var stats = plugin.getPlayerStatsManager().getStats(target);
        sender.sendMessage("§e" + target.getName() + " §7是" + race.getDisplayName() + " §8" + race.getHome());
        sender.sendMessage("§7Lv." + stats.getLevel() + " 的種族加成：§c力量 +" + stats.getRaceStrength() + " §b魔法 +" + stats.getRaceMagic() + " §a敏捷 +" + stats.getRaceAgility()
                + " §d體力 +" + stats.getRaceVitality() + " §9防禦 +" + stats.getRaceDefense() + " §5精神 +" + stats.getRaceSpirit());
        if (race.getTrait() != null) tell(sender, "§6天性・" + race.getTrait().name(), race.getTrait());
        List<Talent> carried = plugin.getRacialSkillManager().carried(target);
        for (RaceData.Skill skill : race.getSkills()) {
            int key = carried.indexOf(skill.talent());
            tell(sender, "§d" + skill.talent().name() + (skill.level() > stats.getLevel() ? "　§8" + skill.level() + " 級學會" : key < 0 ? "　§8沒有帶著" : "　§a" + RacialSkillManager.KEY_NAMES.get(key)), skill.talent());
        }
    }
    private static void tell(CommandSender sender, String title, Talent gift) { sender.sendMessage(title); TalentLore.text(gift).forEach(line -> sender.sendMessage("　" + line)); }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        boolean admin = sender.hasPermission(ADMIN);
        List<String> choices = switch (args.length) {
            case 1 -> admin ? List.of("info", "list", "set", "reset", "reload") : List.of("info", "list");
            case 2 -> args[0].equalsIgnoreCase("info") || admin && List.of("set", "reset").contains(args[0].toLowerCase(Locale.ROOT))
                    ? plugin.getServer().getOnlinePlayers().stream().map(Player::getName).toList() : List.of();
            case 3 -> admin && args[0].equalsIgnoreCase("set") ? List.copyOf(races.getAllRaceIds()) : List.of();
            default -> List.of();
        };
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return choices.stream().filter(choice -> choice.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }
}
