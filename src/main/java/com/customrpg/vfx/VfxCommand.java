package com.customrpg.vfx;

import com.customrpg.CustomRPG;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.*;

/** What a player wants to see of a fight; administrators can also play any skill animation and read the load. */
public final class VfxCommand implements CommandExecutor, TabCompleter {
    private static final Map<String, VfxRuntime.Quality> QUALITY = new LinkedHashMap<>();
    static { QUALITY.put("低", VfxRuntime.Quality.LOW); QUALITY.put("中", VfxRuntime.Quality.MEDIUM); QUALITY.put("高", VfxRuntime.Quality.HIGH); }
    private final CustomRPG plugin;
    private final BukkitVfxService service;
    public VfxCommand(CustomRPG plugin, BukkitVfxService service) { this.plugin = plugin; this.service = service; }

    private static boolean admin(CommandSender sender) { return sender.hasPermission("customrpg.vfx.admin"); }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (action.equals("stats") && admin(sender)) { stats(sender); return true; }
        if (!(sender instanceof Player player)) { sender.sendMessage("這個指令要在遊戲裡使用。"); return true; }
        switch (action) {
            case "quality" -> quality(player, args.length > 1 ? args[1] : "");
            case "numbers" -> player.sendMessage(plugin.getDamageNumbers().toggle(player) ? "§a傷害數字：開。" : "§7傷害數字：關。");
            case "preview" -> { if (admin(player)) preview(player, args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : ""); else help(player); }
            case "stop" -> { service.stopPreview(player); player.sendMessage("§7示範停了。"); }
            default -> help(player);
        }
        return true;
    }
    private void help(Player player) {
        player.sendMessage("§e/vfx quality <低|中|高> §7特效粒子的多寡，目前是" + name(service.quality(player)) + "。電腦吃力就調低。");
        player.sendMessage("§e/vfx numbers §7開關傷害數字");
        player.sendMessage("§7想看技能的動畫，打開 /talent，指著技能按 Q。");
        if (admin(player)) player.sendMessage("§e/vfx preview <技能代號> §7｜ §e/vfx stats §7（管理員）");
    }
    private void quality(Player player, String word) {
        VfxRuntime.Quality chosen = QUALITY.get(word);
        for (VfxRuntime.Quality known : VfxRuntime.Quality.values()) if (known.name().equalsIgnoreCase(word)) chosen = known;
        if (chosen == null) { help(player); return; }
        service.quality(player, chosen);
        player.sendMessage("§a特效品質：" + name(chosen) + "。只影響你自己看到的。");
    }
    private static String name(VfxRuntime.Quality quality) { for (var entry : QUALITY.entrySet()) if (entry.getValue() == quality) return entry.getKey(); return quality.name(); }
    private void preview(Player player, String id) {
        var talent = plugin.getTalentManager().findTalent(id);
        if (talent == null) player.sendMessage("§e/vfx preview <技能代號>，按 Tab 看清單。");
        else if (service.preview(player, talent.id()) > 0) player.sendMessage("§a示範 " + talent.name() + "，只有你看得到。");
        else player.sendMessage("§c" + talent.name() + " 沒有動畫可以示範，或者眼前的特效太多了。");
    }
    private void stats(CommandSender sender) {
        var stats = service.runtime().stats(); var limits = service.runtime().limits();
        sender.sendMessage("§e特效 " + stats.active() + "／" + limits.instances() + "　立體模型 " + stats.models() + "／" + limits.models() + "　粒子 " + stats.sent() + "／" + limits.globalSends());
        sender.sendMessage("§7上一刻模型更新 " + stats.modelUpdates() + "，被擋下的模型 " + stats.rejectedModels() + "、取樣 " + stats.rejectedSamples() + "、發送 " + stats.rejectedSends()
                + "，耗時 " + String.format(Locale.ROOT, "%.3f", stats.frameNanos() / 1e6) + " 毫秒");
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> values = new ArrayList<>();
        if (args.length == 1) { values.addAll(List.of("quality", "numbers", "stop")); if (admin(sender)) values.addAll(List.of("preview", "stats")); }
        else if (args.length == 2 && args[0].equalsIgnoreCase("quality")) values.addAll(QUALITY.keySet());
        else if (args.length == 2 && args[0].equalsIgnoreCase("preview") && admin(sender))
            plugin.getTalentManager().getAllTalentTrees().values().forEach(tree -> values.addAll(tree.talents().keySet()));
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        return values.stream().filter(value -> value.startsWith(prefix)).sorted().toList();
    }
}
