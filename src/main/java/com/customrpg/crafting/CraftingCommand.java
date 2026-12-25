package com.customrpg.crafting;

import com.customrpg.CustomRPG;
import com.customrpg.items.Menu;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.stream.Stream;

/** /rpgcraft opens the book. /rpgcraft potions, materials, upgrade open it at a page. give, shop, reload and status are for the owner. */
public final class CraftingCommand implements CommandExecutor, TabCompleter {
    private static final String ADMIN = "customrpg.crafting.admin";
    private static final Map<String, CraftingBrowser.Tab> PAGES = Map.of("potions", CraftingBrowser.Tab.POTION, "materials", CraftingBrowser.Tab.MATERIAL, "upgrade", CraftingBrowser.Tab.UPGRADE, "sets", CraftingBrowser.Tab.SUIT);
    private final CustomRPG plugin;
    private final CraftingModule module;
    CraftingCommand(CustomRPG plugin, CraftingModule module) { this.plugin = plugin; this.module = module; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String word = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (word) {
            case "status" -> say(sender, "裝備 " + module.catalog().gear().size() + " 件、素材 " + module.catalog().materials().size() + " 種、藥水和飲料 " + module.potions().catalog().potions().size() + " 種、配方 " + module.recipes().count() + " 個。", Menu.GOLD);
            case "give" -> { if (admin(sender)) give(sender, args); }
            case "shop" -> { if (admin(sender)) shop(sender, args); }
            case "reload" -> {
                if (!admin(sender)) break;
                List<String> problems = plugin.getShops().reload();
                say(sender, problems.isEmpty() ? "商店重讀好了。配方和藥水要重開伺服器才會換。" : "商店重讀好了，有 " + problems.size() + " 筆寫錯，跳過了：", problems.isEmpty() ? Menu.GOOD : Menu.BAD);
                problems.stream().limit(10).forEach(problem -> say(sender, problem, Menu.HINT));
            }
            default -> {
                if (!(sender instanceof Player player)) { say(sender, "用法：/rpgcraft status、/rpgcraft reload、/rpgcraft give <玩家> <種類:代號> [數量]、/rpgcraft shop <代號> <玩家>", Menu.HINT); break; }
                var book = new CraftingBrowser(plugin, player, module);
                (PAGES.containsKey(word) ? book.on(PAGES.get(word)) : book).open();
            }
        }
        return true;
    }
    private static boolean admin(CommandSender sender) {
        if (sender.hasPermission(ADMIN)) return true;
        say(sender, "這個要管理員才行。", Menu.BAD);
        return false;
    }
    private static void say(CommandSender sender, String text, TextColor color) { sender.sendMessage(Component.text(text, color)); }

    private void give(CommandSender sender, String[] args) {
        Player target = args.length < 3 ? null : plugin.getServer().getPlayerExact(args[1]);
        int amount = args.length < 4 ? 1 : args[3].matches("\\d{1,4}") ? Integer.parseInt(args[3]) : 0;
        if (target == null || amount < 1 || amount > 2304) { say(sender, "用法：/rpgcraft give <線上玩家> <種類:代號> [數量]，例如 gear:dawn_t2_sword、material:binding_t1、potion:health_crude", Menu.BAD); return; }
        String ref = args[2].contains(":") ? args[2] : guess(args[2]);
        if (!plugin.getItemRefs().known(ref)) { say(sender, "沒有「" + args[2] + "」這種東西。", Menu.BAD); return; }
        plugin.getItemRefs().give(target, ref, amount);
        say(sender, "給了 " + target.getName() + "：" + module.name(ref) + " ×" + amount, Menu.GOOD);
    }
    /** Any counter, wherever its owner stands and whatever the story has reached. */
    private void shop(CommandSender sender, String[] args) {
        Player target = args.length > 2 ? plugin.getServer().getPlayerExact(args[2]) : sender instanceof Player player ? player : null;
        if (args.length < 2 || target == null) { say(sender, "用法：/rpgcraft shop <代號> [線上玩家]。代號有：" + String.join("、", plugin.getShops().ids()), Menu.BAD); return; }
        if (!plugin.getShops().inspect(target, args[1].toLowerCase(Locale.ROOT))) say(sender, "沒有「" + args[1] + "」這間店。代號有：" + String.join("、", plugin.getShops().ids()), Menu.BAD);
    }
    private String guess(String id) {
        return (module.catalog().materials().containsKey(id) ? "material:" : module.potions().catalog().potions().containsKey(id) ? "potion:" : "gear:") + id;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        Stream<String> words = Stream.empty();
        boolean admin = sender.hasPermission(ADMIN);
        if (args.length == 1) words = Stream.concat(PAGES.keySet().stream().sorted(), admin ? Stream.of("give", "reload", "shop", "status") : Stream.empty());
        else if (admin && args[0].equalsIgnoreCase("shop")) words = args.length == 2 ? plugin.getShops().ids().stream() : plugin.getServer().getOnlinePlayers().stream().map(Player::getName);
        else if (admin && args[0].equalsIgnoreCase("give")) {
            if (args.length == 2) words = plugin.getServer().getOnlinePlayers().stream().map(Player::getName);
            else if (args.length == 3) words = Stream.of(module.catalog().materials().keySet().stream().map(id -> "material:" + id), module.potions().catalog().potions().keySet().stream().map(id -> "potion:" + id),
                    module.catalog().gear().keySet().stream().map(id -> "gear:" + id)).flatMap(ids -> ids);
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return words.filter(word -> word.toLowerCase(Locale.ROOT).contains(typed)).limit(60).toList();
    }
}
