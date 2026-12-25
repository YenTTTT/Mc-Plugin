package com.customrpg.crown;

import com.customrpg.CustomRPG;
import com.customrpg.utils.Explain;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.*;

/** /crown: looks after the story world. Features hang their own words on it with {@link #add}. */
public final class CrownCommand implements CommandExecutor, TabCompleter {
    /** One word after /crown. The arguments no longer contain it. */
    public interface Word { void run(CommandSender sender, List<String> arguments); }
    public record Entry(String usage, Word word, java.util.function.Function<List<String>, List<String>> completion) {}
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Map<String, Entry> words = new TreeMap<>();

    public CrownCommand(CustomRPG plugin, CrownModule crown) {
        this.plugin = plugin;
        this.crown = crown;
        add("status", "status", (sender, arguments) -> {
            var world = crown.world().world();
            sender.sendMessage(world == null ? "§e沒有載入劇情世界。把世界資料夾命名為 §fcrown_era§e，或在 config/config.yml 設定 crown.world。"
                    : "§a劇情世界：§f" + world.getName() + " §7主線 " + crown.data().lastStep() + " 步");
        }, arguments -> List.of());
        add("reload", "reload", (sender, arguments) -> {
            try {
                crown.reload();
                sender.sendMessage("§a劇情資料已重新讀取。");
            } catch (RuntimeException broken) { sender.sendMessage("§c資料有誤，維持原本的設定：" + Explain.why(broken)); }
        }, arguments -> List.of());
        add("tp", "tp <地點>", (sender, arguments) -> {
            var place = arguments.isEmpty() ? null : crown.data().places().get(arguments.get(0));
            if (!(sender instanceof Player player) || place == null || !crown.world().active()) { sender.sendMessage("§c用法：/crown tp <地點>"); return; }
            player.teleport(place.arrive().in(crown.world().world()));
        }, arguments -> List.copyOf(crown.data().places().keySet()));
    }
    public void add(String name, String usage, Word word, java.util.function.Function<List<String>, List<String>> completion) {
        words.put(name, new Entry(usage, word, completion));
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("customrpg.admin")) { sender.sendMessage("§c沒有權限。"); return true; }
        var entry = args.length == 0 ? null : words.get(args[0].toLowerCase(Locale.ROOT));
        if (entry == null) {
            sender.sendMessage("§6/crown 碎冠紀元管理");
            words.values().forEach(word -> sender.sendMessage("§7/crown " + word.usage));
        } else entry.word.run(sender, List.of(args).subList(1, args.length));
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("customrpg.admin")) return List.of();
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        var entry = words.get(args[0].toLowerCase(Locale.ROOT));
        Collection<String> options = args.length == 1 ? words.keySet() : entry == null ? List.of() : entry.completion.apply(List.of(args).subList(1, args.length));
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(typed)).sorted().toList();
    }
}
