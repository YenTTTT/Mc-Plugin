package com.customrpg.commands;

import com.customrpg.CustomRPG;
import com.customrpg.gui.Window;
import com.customrpg.managers.ProtectionAreaManager;
import com.customrpg.managers.ProtectionAreaManager.Area;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

/** /protectarea draws areas without monsters. Its tool is lent, not given: it goes when the area is made or its owner leaves. */
public final class ProtectAreaCommand implements TabExecutor {
    private static final NamespacedKey MARK = new NamespacedKey("customrpg", "protection_area_wand");
    private static final List<String> WORDS = List.of("tool", "create", "list", "remove", "reload");
    private final CustomRPG plugin;
    private final ProtectionAreaManager areas;
    public ProtectAreaCommand(CustomRPG plugin, ProtectionAreaManager areas) { this.plugin = plugin; this.areas = areas; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(RpgCommand.ADMIN)) { say(sender, "這個要管理員才能用。", NamedTextColor.RED); return true; }
        String word = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT), name = args.length > 1 ? args[1] : null;
        if (List.of("create", "remove").contains(word) && name == null) { say(sender, "要哪一個？/protectarea " + word + " <名稱>", NamedTextColor.RED); return true; }
        switch (word) {
            case "tool" -> { if (sender instanceof Player player) lend(player); else say(sender, "主控台拿不了工具。", NamedTextColor.RED); }
            case "create" -> { if (sender instanceof Player player) create(player, name); else say(sender, "主控台圈不了地。", NamedTextColor.RED); }
            case "list" -> list(sender);
            case "remove" -> { if (areas.remove(name)) say(sender, name + " 拿掉了，怪物會回來。", NamedTextColor.GREEN); else say(sender, "沒有叫 " + name + " 的區域，或者檔案鎖著。", NamedTextColor.RED); }
            case "reload" -> say(sender, areas.reload() ? "重讀了，共 " + areas.areas().size() + " 個。" : "檔案讀不出來，先沿用舊的。看一下主控台。", NamedTextColor.GRAY);
            default -> {
                say(sender, "/protectarea tool　拿工具，左鍵、右鍵各點一個角", NamedTextColor.GRAY);
                say(sender, "/protectarea create <名稱>　圈起來，裡面不生怪", NamedTextColor.GRAY);
                say(sender, "/protectarea list｜remove <名稱>｜reload", NamedTextColor.GRAY);
            }
        }
        return true;
    }
    private void lend(Player player) {
        takeBack(player);
        ItemStack tool = plugin.getItemRefs().create("vanilla:wooden_hoe", 1);
        tool.editMeta(meta -> {
            meta.displayName(Component.text("圈地用的鋤頭", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Window.grey("左鍵點一個角，右鍵點另一個").decoration(TextDecoration.ITALIC, false), Component.text("只是借你的", NamedTextColor.DARK_GRAY)));
            meta.setEnchantmentGlintOverride(true);
            meta.getPersistentDataContainer().set(MARK, PersistentDataType.BOOLEAN, true);
        });
        plugin.getItemRefs().give(player, tool);
        say(player, "左鍵點一個角，右鍵點另一個，高度不用管。圈好了工具會收回來。", NamedTextColor.GREEN);
    }
    private void create(Player player, String name) {
        var outcome = areas.create(player, name);
        say(player, switch (outcome) {
            case DONE -> { Area area = areas.area(name); yield name + " 圈好了，" + area.width() + "×" + area.depth() + " 格，裡面不會再生怪。"; }
            case NO_CORNERS -> "還沒選好兩個角。先用 /protectarea tool。";
            case TWO_WORLDS -> "兩個角不在同一個世界。";
            case TAKEN -> "已經有一個叫 " + name + " 了。";
            case BAD_NAME -> "名字只能用文字、數字、底線和減號，最多 24 個字，也不能跟指令同名。";
            case LOCKED -> "保護區域的檔案讀不出來，修好以前不能改。看一下主控台。";
        }, outcome == ProtectionAreaManager.Outcome.DONE ? NamedTextColor.GREEN : NamedTextColor.RED);
        if (outcome == ProtectionAreaManager.Outcome.DONE) takeBack(player);
    }
    private void list(CommandSender sender) {
        if (areas.areas().isEmpty()) say(sender, "一個都沒有。", NamedTextColor.GRAY);
        for (Area area : areas.areas()) sender.sendMessage(Component.text(area.name(), NamedTextColor.GOLD)
                .append(Component.text("　" + area.world() + "　" + area.minX() + "," + area.minZ() + " 到 " + area.maxX() + "," + area.maxZ(), NamedTextColor.GRAY))
                .clickEvent(ClickEvent.suggestCommand("/protectarea remove " + area.name())));
    }
    private static void say(CommandSender to, String text, NamedTextColor color) { to.sendMessage(Component.text(text, color)); }

    // ---- the tool

    public static boolean tool(ItemStack item) { return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(MARK); }
    public static void takeBack(Player player) {
        var bag = player.getInventory();
        for (int slot = 0; slot < bag.getSize(); slot++) if (tool(bag.getItem(slot))) bag.setItem(slot, null);
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(RpgCommand.ADMIN)) return List.of();
        return args.length == 1 ? RpgCommand.starting(args[0], WORDS) : args.length == 2 && args[0].equalsIgnoreCase("remove") ? RpgCommand.starting(args[1], areas.areas().stream().map(Area::name).toList()) : List.of();
    }
}
