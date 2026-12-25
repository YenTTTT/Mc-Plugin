package com.customrpg.worldevent;

import com.customrpg.CustomRPG;
import com.customrpg.rewards.Reward;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

import java.util.*;

/** The only way out of an event for experience, money, currency and items. Everybody gets a share of their own, and a party shares the experience. */
final class EventPay {
    /** A lost fight is not worth nothing. */
    private static final double CONSOLATION = .35;
    private final CustomRPG plugin;
    EventPay(CustomRPG plugin) { this.plugin = plugin; }

    void pay(WorldEvent event, boolean won) {
        Map<Player, Reward> earned = new LinkedHashMap<>();
        for (UUID id : event.contribution().players()) {
            double factor = event.share(id) * (won ? 1 : CONSOLATION);
            if (factor <= 0) continue;
            List<String> currency = new ArrayList<>();
            // Currency also reaches somebody whose connection broke a minute too early.
            if (won) event.spec().pay().wallet().forEach((key, amount) -> {
                long part = Math.max(1, Math.round(amount * factor));
                if (plugin.getWorldEventManager().earn(id, key, part)) currency.add(Wallets.NAMES.get(key) + " ×" + part);
            });
            Player player = plugin.getServer().getPlayer(id);
            if (player == null || !player.isOnline()) continue;
            player.sendMessage(Component.text(event.spec().name() + (won ? "結束。" : "沒有守住。"), event.spec().color()).append(Component.text(remark(factor, won), NamedTextColor.GRAY)));
            earned.put(player, reward(event, player, factor, won));
            if (!currency.isEmpty()) player.sendMessage(Component.text("收進錢包 ", NamedTextColor.GOLD).append(Component.text(String.join("、", currency), NamedTextColor.WHITE)));
        }
        Reward.share(plugin, earned);
        if (plugin.getCrownModule() != null) earned.keySet().forEach(plugin.getCrownModule().progress()::settleSoon);
    }
    private static String remark(double factor, boolean won) {
        return !won ? "辛苦費還是有的。" : factor >= 1.15 ? "大半是你做的，大家都看到了。" : factor >= .75 ? "你出了力。" : "你有來，這也算。";
    }
    private Reward reward(WorldEvent event, Player player, double factor, boolean won) {
        var pay = event.spec().pay();
        int own = plugin.getPlayerStatsManager().getStats(player).getLevel(), level = Math.min(own, event.site().level() + 3);
        List<Reward.Entry> items = new ArrayList<>();
        int emeralds = (int) Math.round(pay.emeralds() * factor * (1 + level / 15.0));
        if (emeralds > 0) items.add(new Reward.Entry("vanilla:emerald", emeralds, emeralds, 1));
        if (won) for (Reward.Entry entry : pay.items(event.site().level()))
            items.add(new Reward.Entry(entry.ref(), entry.min(), entry.max(), Math.min(1, entry.chance() * factor)));
        return new Reward((int) Math.round(pay.xp() * 100 * level * factor), 0, items);
    }
}
