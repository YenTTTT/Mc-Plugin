package com.customrpg.rewards;

import com.customrpg.CustomRPG;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/**
 * What somebody gets for a quest, a boss, a shrine or an event. Written in data files as
 * <pre>{xp: 120, talent-points: 1, items: ["gear:dawn_t1_sword", "vanilla:emerald*4-6", "weapon:bell_hammer@0.2"]}</pre>
 * where {@code *n} or {@code *a-b} is the amount and {@code @p} the chance.
 */
public record Reward(int xp, int talentPoints, List<Entry> items) {
    public static final Reward NONE = new Reward(0, 0, List.of());
    private static final Pattern ITEM = Pattern.compile("([a-z]+:[A-Za-z0-9_]+)(?:\\*(\\d+)(?:-(\\d+))?)?(?:@(0?\\.\\d+|1))?");

    public record Entry(String ref, int min, int max, double chance) {
        public static Entry parse(String text) {
            var match = ITEM.matcher(text.trim());
            if (!match.matches()) throw new IllegalArgumentException("看不懂「" + text + "」，要寫成 種類:代號、種類:代號*數量 或 種類:代號*數量@機率");
            int min = match.group(2) == null ? 1 : Integer.parseInt(match.group(2));
            int max = match.group(3) == null ? min : Integer.parseInt(match.group(3));
            double chance = match.group(4) == null ? 1 : Double.parseDouble(match.group(4));
            if (min < 1 || max < min || max > 2304) throw new IllegalArgumentException("「" + text + "」的數量不對，要在 1 到 2304 之間，小的寫前面");
            return new Entry(match.group(1), min, max, chance);
        }
        /** Zero when luck said no. */
        public int roll(ThreadLocalRandom random) { return random.nextDouble() >= chance ? 0 : random.nextInt(min, max + 1); }
    }
    public Reward {
        if (xp < 0 || talentPoints < 0) throw new IllegalArgumentException("獎勵的 xp 和 talent-points 不能是負的");
        items = List.copyOf(items);
    }
    public static Reward parse(ConfigurationSection section) {
        if (section == null) return NONE;
        return new Reward(section.getInt("xp"), section.getInt("talent-points"), section.getStringList("items").stream().map(Entry::parse).toList());
    }
    public boolean empty() { return xp == 0 && talentPoints == 0 && items.isEmpty(); }
    /** The same with more or less experience, for shares and difficulty. */
    public Reward scaled(double factor) { return new Reward((int) Math.round(xp * factor), talentPoints, items); }

    /** For everything but quests: the experience is shared with the party, the things are his own. */
    public void share(CustomRPG plugin, Player player) { share(plugin, Map.of(player, this)); }
    /** The same for several people who earned something at the same moment, so that each of them hears of it once. */
    public static void share(CustomRPG plugin, Map<Player, Reward> earned) {
        Map<Player, Double> experience = new LinkedHashMap<>();
        earned.forEach((player, reward) -> {
            List<Player> near = plugin.getParties().companions(player);
            for (Player one : near) experience.merge(one, reward.xp / (double) near.size(), Double::sum);
        });
        experience.forEach((player, part) -> {
            int xp = (int) Math.round(part);
            Reward own = earned.get(player);
            if (own != null) new Reward(xp, own.talentPoints, own.items).grant(plugin, player);
            else if (xp > 0) {
                plugin.getPlayerStatsManager().addExp(player, xp);
                player.sendMessage(Component.text("隊友分你 ", NamedTextColor.GOLD).append(Component.text("經驗 +" + xp, NamedTextColor.GREEN)));
            }
        });
    }
    /** Hands everything over and says so in one line. Returns the names for a summary elsewhere. */
    public List<Component> grant(CustomRPG plugin, Player player) {
        List<Component> lines = new ArrayList<>();
        if (xp > 0) {
            plugin.getPlayerStatsManager().addExp(player, xp);
            lines.add(Component.text("經驗 +" + xp, NamedTextColor.GREEN));
        }
        if (talentPoints > 0) {
            plugin.getPlayerStatsManager().getStats(player).addTalentPoints(talentPoints);
            plugin.getPlayerStatsManager().saveStats(player);
            lines.add(Component.text("天賦點 +" + talentPoints, NamedTextColor.AQUA));
        }
        for (Entry entry : items) {
            int amount = entry.roll(ThreadLocalRandom.current());
            if (amount == 0) continue;
            ItemStack sample = plugin.getItemRefs().create(entry.ref, 1);
            if (sample == null || !plugin.getItemRefs().give(player, entry.ref, amount)) continue;
            lines.add(sample.effectiveName().append(Component.text(amount > 1 ? " ×" + amount : "", NamedTextColor.GRAY)));
        }
        if (!lines.isEmpty()) {
            Component message = Component.text("獲得 ", NamedTextColor.GOLD);
            for (int i = 0; i < lines.size(); i++) message = message.append(i == 0 ? Component.empty() : Component.text("、", NamedTextColor.GRAY)).append(lines.get(i));
            player.sendMessage(message);
        }
        return lines;
    }
}
