package com.customrpg.commands;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownTags;
import com.customrpg.managers.MobManager;
import com.customrpg.mobs.Herd;
import com.customrpg.mobs.MobKind;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.*;
import org.bukkit.entity.*;

import java.util.*;
import java.util.stream.Collectors;

/** {@code /custommob}: look at the monsters of the files, put one into the world, take them away, read the files again. */
public final class MobCommand implements CommandExecutor, TabCompleter {
    private static final List<String> WORDS = List.of("list", "spawn", "kill", "info", "reload");
    private static final int SIGHT = 24, RADIUS = 32;
    private static final String EVENTS = "其他";
    private final CustomRPG plugin;
    private final MobManager mobs;
    private final Herd herd;
    public MobCommand(CustomRPG plugin, MobManager mobs, Herd herd) { this.plugin = plugin; this.mobs = mobs; this.herd = herd; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("customrpg.mob")) { refuse(sender, "你沒有使用這個指令的權限。"); return true; }
        switch (args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT)) {
            case "list" -> list(sender, args.length > 1 ? args[1] : null);
            case "reload" -> reload(sender);
            case "spawn", "kill", "info" -> {
                if (!(sender instanceof Player player)) { refuse(sender, "這個指令要在遊戲裡用。"); return true; }
                switch (args[0].toLowerCase(Locale.ROOT)) {
                    case "spawn" -> spawn(player, args);
                    case "kill" -> kill(player, args);
                    default -> info(player);
                }
            }
            default -> hint(sender, """
                    /custommob list [地區]　有哪些怪物
                    /custommob spawn <代號> [等級]　放一隻在你看的地方
                    /custommob kill [半徑]　清掉附近的怪物，不給獎勵
                    /custommob info　你正看著的那隻
                    /custommob reload　重讀 config/mobs""");
        }
        return true;
    }

    private Map<String, List<MobKind>> places() {
        Map<String, List<MobKind>> result = new TreeMap<>();
        for (MobKind kind : mobs.kinds().all())
            for (String area : kind.areas().isEmpty() ? Set.of(EVENTS) : kind.areas().keySet()) result.computeIfAbsent(area, ignored -> new ArrayList<>()).add(kind);
        return result;
    }
    private void list(CommandSender sender, String area) {
        var places = places();
        if (area == null) {
            good(sender, "共 " + mobs.getMobTypeCount() + " 種怪物。");
            places.forEach((name, kinds) -> hint(sender, name + "：" + kinds.stream().map(MobKind::id).collect(Collectors.joining("、"))));
            return;
        }
        if (!places.containsKey(area)) { refuse(sender, "沒有這個地區。有的是：" + String.join("、", places.keySet())); return; }
        for (MobKind kind : places.get(area)) sender.sendMessage(com.customrpg.mobs.MobBody.name(kind, kind.minLevel())
                .append(Component.text("　" + kind.id() + "　等級 " + kind.minLevel() + "–" + kind.maxLevel() + "　招式 " + kind.abilities().size(), NamedTextColor.GRAY)));
    }
    private void reload(CommandSender sender) {
        mobs.reload();
        herd.renew();
        var errors = mobs.kinds().errors();
        if (errors.isEmpty()) good(sender, "重讀完成，" + mobs.getMobTypeCount() + " 種怪物，沒有錯誤。");
        else {
            refuse(sender, "讀到 " + mobs.getMobTypeCount() + " 種怪物，" + errors.size() + " 筆寫錯了，先跳過：");
            errors.forEach(error -> refuse(sender, error));
        }
    }
    private void spawn(Player player, String[] args) {
        MobKind kind = args.length < 2 ? null : mobs.getMobData(args[1]);
        if (kind == null) { refuse(player, args.length < 2 ? "要放哪一隻？用 /custommob list 看代號。" : "沒有 " + args[1] + " 這種怪物。"); return; }
        int level = kind.minLevel();
        if (args.length > 2) {
            level = number(args[2]);
            if (level < 1 || level > 60) { refuse(player, "等級是 1 到 60。"); return; }
        }
        Block seen = player.getTargetBlockExact(SIGHT);
        Location at = seen == null ? player.getLocation() : seen.getRelative(BlockFace.UP).getLocation();
        if (mobs.spawnCustomMobWithLevelExact(kind.id(), at, level) == null) refuse(player, "那裡放不下牠。換個空一點的地方，城鎮裡也不行。");
        else good(player, kind.name() + " 來了，等級 " + level + "。");
    }
    private void kill(Player player, String[] args) {
        int radius = args.length > 1 ? number(args[1]) : RADIUS;
        if (radius < 1 || radius > 200) { refuse(player, "半徑是 1 到 200。"); return; }
        var gone = herd.near(player.getLocation(), radius);
        gone.forEach(Entity::remove);
        good(player, "清掉了 " + gone.size() + " 隻。");
    }
    private void info(Player player) {
        if (!(player.getTargetEntity(SIGHT) instanceof LivingEntity mob) || mobs.getCustomMobKey(mob) == null) { refuse(player, "看著一隻怪物再打一次。"); return; }
        MobKind kind = mobs.getMobData(mobs.getCustomMobKey(mob));
        int level = mobs.getMobLevel(mob);
        if (kind == null) { refuse(player, "檔案裡已經沒有 " + mobs.getCustomMobKey(mob) + "。"); return; }
        player.sendMessage(com.customrpg.mobs.MobBody.name(kind, level));
        if (!kind.about().isEmpty()) hint(player, kind.about());
        String area = CrownTags.area(mob);
        hint(player, kind.id() + "　" + mobs.getMobTier(mob) + (area.isEmpty() ? "" : "　地區 " + area)
                + "\n生命 " + Math.round(MobManager.getVirtualCurrentHP(mob)) + " / " + Math.round(MobManager.getVirtualMaxHP(mob))
                + "　一擊 " + Math.round(plugin.getBalanceCombatListener().hit(mob))
                + "\n招式 " + (kind.abilities().isEmpty() ? "沒有" : kind.abilities().stream().map(com.customrpg.mobs.AbilitySpec::type).collect(Collectors.joining("、"))));
    }
    private static int number(String text) {
        try { return Integer.parseInt(text); } catch (NumberFormatException none) { return -1; }
    }
    private static void good(CommandSender to, String text) { to.sendMessage(Component.text(text, NamedTextColor.GREEN)); }
    private static void refuse(CommandSender to, String text) { to.sendMessage(Component.text(text, NamedTextColor.RED)); }
    private static void hint(CommandSender to, String text) { to.sendMessage(Component.text(text, NamedTextColor.GRAY)); }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("customrpg.mob")) return List.of();
        Collection<String> words = args.length == 1 ? WORDS : args.length != 2 ? List.of()
                : args[0].equalsIgnoreCase("spawn") ? mobs.getMobKeys() : args[0].equalsIgnoreCase("list") ? places().keySet() : List.of();
        String begun = args[args.length - 1].toLowerCase(Locale.ROOT);
        return words.stream().filter(word -> word.startsWith(begun)).toList();
    }
}
