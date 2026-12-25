package com.customrpg.commands;

import com.customrpg.CustomRPG;
import com.customrpg.balance.BalanceMigration;
import com.customrpg.balance.InitialBalanceModel;
import com.customrpg.gui.StatsGUI;
import com.customrpg.managers.PlayerStatsManager;
import com.customrpg.players.*;
import com.customrpg.utils.Explain;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.*;
import java.util.stream.Stream;

/** /rpg changes characters and belongs to administrators. For everybody else it is only another way to open the attributes. */
public final class RpgCommand implements TabExecutor {
    static final String ADMIN = "customrpg.admin";
    static final int MOST_EXP = 2_000_000, MOST_POINTS = InitialBalanceModel.earnedPoints(InitialBalanceModel.MAX_LEVEL), MOST_TALENTS = 100;
    private static final String TALENT = "天賦", FREE = "屬性";
    private static final Map<String, String> USAGES = new LinkedHashMap<>();
    static {
        USAGES.put("addxp", "<玩家> <經驗>　給經驗，會正常升級");
        USAGES.put("setlevel", "<玩家> <1-" + InitialBalanceModel.MAX_LEVEL + ">　換等級，點數照新等級重算");
        USAGES.put("setstat", "<玩家> <屬性> <0-" + MOST_POINTS + ">　直接改一項屬性");
        USAGES.put("addpoints", "<玩家> <屬性|天賦> <數量>　給沒用過的點數");
        USAGES.put("reload", "[玩家]　重讀手動改過的玩家存檔");
    }
    private final CustomRPG plugin;
    private final PlayerStatsManager manager;
    private final StatsGUI screen;
    public RpgCommand(CustomRPG plugin, StatsGUI screen) { this.plugin = plugin; this.screen = screen; manager = plugin.getPlayerStatsManager(); }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String word = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        boolean admin = sender.hasPermission(ADMIN);
        if (sender instanceof Player player && (!admin || word.equals("gui"))) { screen.open(player); return true; }
        if (!admin) return true;
        switch (word) {
            case "addxp" -> addExperience(sender, args);
            case "setlevel" -> setLevel(sender, args);
            case "setstat" -> setStat(sender, args);
            case "addpoints" -> addPoints(sender, args);
            case "reload" -> reload(sender, args);
            default -> USAGES.forEach((name, usage) -> say(sender, "/rpg " + name + " " + usage, NamedTextColor.GRAY));
        }
        return true;
    }

    // ---- what it does

    private void addExperience(CommandSender sender, String[] args) {
        Player player = player(sender, args, 3);
        Integer amount = player == null ? null : number(sender, args[2], 1, MOST_EXP);
        if (amount == null) return;
        if (manager.getStats(player).getLevel() >= InitialBalanceModel.MAX_LEVEL) { say(sender, player.getName() + " 已經到頂了，給了也沒有用。", NamedTextColor.RED); return; }
        manager.addExp(player, amount);
        done(sender, player, "多了 " + amount + " 經驗，現在 " + manager.getStats(player).getLevel() + " 級。");
    }
    private void setLevel(CommandSender sender, String[] args) {
        Player player = player(sender, args, 3);
        Integer level = player == null ? null : number(sender, args[2], 1, InitialBalanceModel.MAX_LEVEL);
        if (level == null) return;
        PlayerStats stats = manager.getStats(player);
        // What is spent stays as long as the new level pays for it. Otherwise it shrinks evenly.
        int earned = InitialBalanceModel.earnedPoints(level);
        if (Stat.spent(stats) > earned) {
            int[] points = BalanceMigration.redistribute(Arrays.stream(Stat.values()).mapToLong(stat -> stat.own(stats)).toArray(), earned);
            for (Stat stat : Stat.values()) stat.set(stats, points[stat.ordinal()]);
        }
        stats.setStatPoints(earned - Stat.spent(stats));
        boolean forgot = talents(player, stats, level);
        stats.setLevel(level);
        stats.setExp(0);
        settle(player);
        manager.refreshItems(player);
        done(sender, player, "現在 " + level + " 級，點數照新等級算過，經驗歸零。" + (forgot ? "天賦學得比新等級多，全部退回重點。" : ""));
    }
    /** One talent point for every level, and whatever quests gave on top stays. @return true when the learned talents no longer fit and were given back */
    private boolean talents(Player player, PlayerStats stats, int level) {
        int spent = plugin.getTalentManager().getPlayerTalents(player).getTotalPointsSpent();
        int extra = Math.max(0, spent + stats.getTalentPoints() - (stats.getLevel() - 1)), right = extra + level - 1;
        boolean forgot = spent > right && plugin.getTalentManager().resetAllTalents(player);
        stats.setTalentPoints(Math.max(0, forgot ? right : right - spent));
        return forgot;
    }
    private void setStat(CommandSender sender, String[] args) {
        Player player = player(sender, args, 4);
        if (player == null) return;
        Stat stat = Stat.find(args[2]);
        if (stat == null) { say(sender, "沒有這項屬性。可以用：" + String.join("、", labels()), NamedTextColor.RED); return; }
        Integer value = number(sender, args[3], 0, MOST_POINTS);
        if (value == null) return;
        stat.set(manager.getStats(player), value);
        settle(player);
        done(sender, player, stat.label + "改成 " + value + "，不含種族和裝備。");
    }
    private void addPoints(CommandSender sender, String[] args) {
        Player player = player(sender, args, 4);
        if (player == null) return;
        boolean talent = args[2].equals(TALENT) || args[2].equalsIgnoreCase("talent");
        if (!talent && !args[2].equals(FREE) && !args[2].equalsIgnoreCase("stat")) { say(sender, "是" + FREE + "點還是" + TALENT + "點？", NamedTextColor.RED); return; }
        Integer amount = number(sender, args[3], 1, talent ? MOST_TALENTS : MOST_POINTS);
        if (amount == null) return;
        PlayerStats stats = manager.getStats(player);
        if (talent) stats.addTalentPoints(amount); else stats.setStatPoints(stats.getStatPoints() + amount);
        manager.saveStats(player);
        done(sender, player, "多了 " + amount + " 點" + (talent ? TALENT : FREE) + "。");
    }
    private void reload(CommandSender sender, String[] args) {
        Player one = args.length < 2 ? null : player(sender, args, 2);
        if (args.length >= 2 && one == null) return;
        int changed = 0;
        for (Player player : one == null ? plugin.getServer().getOnlinePlayers() : List.of(one)) {
            try {
                if (!manager.reload(player.getUniqueId())) continue;
                changed++;
                if (manager.isDataAvailable(player)) settle(player);
                else say(sender, player.getName() + " 的存檔改壞了，讀不出來。檔案沒有動，修好以前也不會寫它。先請他離線。", NamedTextColor.RED);
            } catch (IOException error) { say(sender, player.getName() + " 的存檔打不開：" + Explain.why(error), NamedTextColor.RED); }
        }
        say(sender, changed == 0 ? "沒有存檔被改過，什麼都不用重讀。" : changed + " 個玩家的存檔重讀過了。", NamedTextColor.GREEN);
    }
    private void settle(Player player) { manager.refresh(player, false); manager.saveStats(player); }

    // ---- words and limits

    private Player player(CommandSender sender, String[] args, int words) {
        String word = args[0].toLowerCase(Locale.ROOT);
        if (args.length < words) { say(sender, "/rpg " + word + " " + USAGES.get(word), NamedTextColor.RED); return null; }
        Player player = plugin.getServer().getPlayerExact(args[1]);
        if (player == null) say(sender, "找不到 " + args[1] + "。要在線上才行。", NamedTextColor.RED);
        return player;
    }
    private static Integer number(CommandSender sender, String word, int least, int most) {
        try { int value = Integer.parseInt(word); if (value >= least && value <= most) return value; }
        catch (NumberFormatException error) { /* said below */ }
        say(sender, word + " 不行，要 " + least + " 到 " + most + " 之間的整數。", NamedTextColor.RED);
        return null;
    }
    private static void done(CommandSender sender, Player player, String what) {
        say(sender, player.getName() + "：" + what, NamedTextColor.GREEN);
        if (!player.equals(sender)) say(player, "管理員動了你的角色：" + what, NamedTextColor.YELLOW);
    }
    private static void say(CommandSender to, String text, NamedTextColor color) { to.sendMessage(Component.text(text, color)); }
    private static List<String> labels() { return Arrays.stream(Stat.values()).map(stat -> stat.label).toList(); }

    static List<String> players(CustomRPG plugin) { return plugin.getServer().getOnlinePlayers().stream().map(Player::getName).toList(); }
    static List<String> starting(String typed, List<String> words) { return words.stream().filter(word -> word.toLowerCase(Locale.ROOT).startsWith(typed.toLowerCase(Locale.ROOT))).toList(); }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(ADMIN) || args.length == 0) return List.of();
        String word = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 1) return starting(word, List.copyOf(USAGES.keySet()));
        if (!USAGES.containsKey(word)) return List.of();
        List<String> words = args.length == 2 ? players(plugin) : switch (word + args.length) {
            case "addxp3" -> List.of("100", "1000", "10000");
            case "setlevel3" -> Stream.of(1, 8, 18, 28, 38, 48, 58, 60).map(String::valueOf).toList();
            case "setstat3" -> labels();
            case "addpoints3" -> List.of(FREE, TALENT);
            case "setstat4", "addpoints4" -> List.of("1", "10", "50");
            default -> List.of();
        };
        return starting(args[args.length - 1], words);
    }
}
