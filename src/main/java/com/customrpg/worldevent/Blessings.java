package com.customrpg.worldevent;

import com.customrpg.CustomRPG;
import com.customrpg.rewards.MobSlainEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongSupplier;

/** What a wish upon a falling star brings for a while. One at a time; a server stop ends it. */
public final class Blessings {
    public enum Blessing {
        WISDOM("多一點經驗", "打倒怪物，經驗多三成。"), FORTUNE("多一點綠寶石", "打倒怪物，常常多掉一顆綠寶石。"), MANA("多一點魔力", "魔力回得快很多。");
        public final String wish, effect;
        Blessing(String wish, String effect) { this.wish = wish; this.effect = effect; }
    }
    private record Granted(Blessing what, long until) {}
    private static final double SHARE = .3, LUCK = .35, MANA = 3;
    private final CustomRPG plugin;
    private final LongSupplier clock;
    private final Map<UUID, Granted> granted = new HashMap<>();
    Blessings(CustomRPG plugin, LongSupplier clock) { this.plugin = plugin; this.clock = clock; }

    public void grant(Player player, Blessing what, int minutes) {
        granted.put(player.getUniqueId(), new Granted(what, clock.getAsLong() + minutes * 60_000L));
        player.sendMessage(Component.text("星星聽見了。" + minutes + " 分鐘內，" + what.effect, NamedTextColor.GREEN));
    }
    public Blessing of(Player player) {
        Granted own = granted.get(player.getUniqueId());
        return own == null || own.until <= clock.getAsLong() ? null : own.what;
    }
    void second() {
        for (var entry : List.copyOf(granted.entrySet())) {
            Player player = plugin.getServer().getPlayer(entry.getKey());
            if (entry.getValue().until <= clock.getAsLong()) {
                granted.remove(entry.getKey());
                if (player != null) player.sendMessage(Component.text("星星的忙幫到這裡為止。", NamedTextColor.GRAY));
            } else if (player != null && entry.getValue().what == Blessing.MANA && !player.isDead()) plugin.getManaManager().restoreMana(player, MANA);
        }
    }
    void slain(MobSlainEvent event) {
        double worth = (8 + 4.5 * event.level()) * switch (event.tier()) { case "BOSS" -> 10; case "ELITE" -> 3; default -> 1; };
        for (Player player : event.credited()) {
            Blessing own = of(player);
            if (own == Blessing.WISDOM) plugin.getPlayerStatsManager().addExp(player, Math.round(worth * SHARE));
            else if (own == Blessing.FORTUNE && ThreadLocalRandom.current().nextDouble() < LUCK) plugin.getItemRefs().give(player, "vanilla:emerald", 1);
        }
    }
}
