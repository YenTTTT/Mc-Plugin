package com.customrpg.worldevent;

import com.customrpg.CustomRPG;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.stream.Stream;

/** /events for players: what runs, where, and what is in the purse. /mmorpg event for those who run the server. */
public final class WorldEventCommand implements TabExecutor {
    private static final String ADMIN = "customrpg.event.admin";
    private final CustomRPG plugin;
    private final WorldEventManager events;
    public WorldEventCommand(CustomRPG plugin, WorldEventManager events) { this.plugin = plugin; this.events = events; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("mmorpg")) { manage(sender, args); return true; }
        if (!(sender instanceof Player player)) { say(sender, "主控台看 /mmorpg event list。", NamedTextColor.RED); return true; }
        if (args.length > 0 && args[0].equalsIgnoreCase("shop")) {
            if (!plugin.getShops().open(player, "events")) say(player, "收這些東西的人今天不在。", NamedTextColor.RED);
            return true;
        }
        look(player);
        return true;
    }
    private void look(Player player) {
        var running = events.running().stream().filter(event -> event.site().world().equals(player.getWorld())).toList();
        if (running.isEmpty()) say(player, "現在很平靜。這種話通常說完就不平靜了。", NamedTextColor.GRAY);
        for (WorldEvent event : running) {
            player.sendMessage(Component.text("◆ " + event.spec().name() + "　", event.spec().color())
                    .append(Component.text(event.site().everywhere() ? "到處都是" : WorldEventManager.where(player, event), NamedTextColor.WHITE)));
        }
        var purse = events.balance(player);
        Component line = Component.text("錢包　", NamedTextColor.GOLD);
        if (purse.isEmpty()) line = line.append(Component.text("空的。隕石和血月會留下東西。", NamedTextColor.GRAY));
        else line = line.append(Component.text(String.join("、", purse.entrySet().stream().map(own -> Wallets.NAMES.get(own.getKey()) + " ×" + own.getValue()).toList()), NamedTextColor.WHITE));
        player.sendMessage(line);
        player.sendMessage(Component.text("[拿去換東西]", NamedTextColor.AQUA).clickEvent(ClickEvent.runCommand("/events shop")));
    }

    private void manage(CommandSender sender, String[] args) {
        if (!sender.hasPermission(ADMIN)) { say(sender, "這個要管理員才能用。", NamedTextColor.RED); return; }
        String word = args.length > 1 && args[0].equalsIgnoreCase("event") ? args[1].toLowerCase(Locale.ROOT) : "";
        switch (word) {
            case "start" -> start(sender, args);
            case "stop" -> say(sender, "收掉了 " + events.stopAll() + " 個事件。沒有人拿到獎勵。", NamedTextColor.GREEN);
            case "reload" -> {
                var problems = events.reload();
                if (problems.isEmpty()) say(sender, "world_events.yml 重新讀過了。正在跑的事件照舊設定跑完。", NamedTextColor.GREEN);
                problems.forEach(problem -> say(sender, problem, NamedTextColor.RED));
            }
            case "list" -> list(sender);
            default -> say(sender, "/mmorpg event list｜start <代號> [here]｜stop｜reload", NamedTextColor.GRAY);
        }
    }
    private void start(CommandSender sender, String[] args) {
        if (args.length < 3) { say(sender, "要開哪一個？/mmorpg event start <代號> [here]", NamedTextColor.RED); return; }
        boolean here = args.length > 3 && args[3].equalsIgnoreCase("here");
        if (here && !(sender instanceof Player)) { say(sender, "主控台沒有「這裡」。", NamedTextColor.RED); return; }
        String refusal = events.start(args[2].toLowerCase(Locale.ROOT), here ? (Player) sender : null);
        say(sender, refusal == null ? "開始了。" : refusal, refusal == null ? NamedTextColor.GREEN : NamedTextColor.RED);
    }
    private void list(CommandSender sender) {
        for (EventSpec spec : events.specs()) sender.sendMessage(Component.text(spec.name(), spec.color())
                .append(Component.text("　" + spec.id() + "　" + spec.rarity().label + (spec.enabled() ? "" : "　關閉"), NamedTextColor.GRAY))
                .clickEvent(ClickEvent.suggestCommand("/mmorpg event start " + spec.id() + " here")));
        for (WorldEvent event : events.running()) {
            var at = event.site().at();
            say(sender, "進行中：" + event.spec().name() + "，" + at.getWorld().getName() + (event.site().everywhere() ? "" : " " + at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ())
                    + "，Lv." + event.site().level(), NamedTextColor.WHITE);
        }
        say(sender, "下一個大約在 " + events.minutes() + " 分鐘後。", NamedTextColor.GRAY);
    }
    private static void say(CommandSender to, String text, TextColor color) { to.sendMessage(Component.text(text, color)); }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        Stream<String> words = Stream.of();
        if (command.getName().equalsIgnoreCase("events")) { if (args.length == 1) words = Stream.of("shop"); }
        else if (sender.hasPermission(ADMIN)) words = switch (args.length) {
            case 1 -> Stream.of("event");
            case 2 -> Stream.of("list", "start", "stop", "reload");
            case 3 -> args[1].equalsIgnoreCase("start") ? events.specs().stream().map(EventSpec::id) : Stream.of();
            case 4 -> args[1].equalsIgnoreCase("start") ? Stream.of("here") : Stream.of();
            default -> Stream.of();
        };
        String typed = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        return words.filter(word -> word.startsWith(typed)).toList();
    }
}
