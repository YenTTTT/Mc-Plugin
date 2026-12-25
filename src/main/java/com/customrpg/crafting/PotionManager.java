package com.customrpg.crafting;

import com.customrpg.CustomRPG;
import com.customrpg.crafting.PotionCatalog.*;
import com.customrpg.gui.ActionBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;

import java.util.*;
import java.util.function.LongSupplier;

/** Drinking. The game itself takes the bottle away and hands back the empty one. */
public final class PotionManager implements Listener {
    public static final NamespacedKey COOLDOWN = new NamespacedKey("customrpg", "potion_cooldown_until");
    private final CustomRPG plugin;
    private final PotionCatalog catalog;
    private final CraftingItems ingredients;
    private final PotionItems items;
    private final LongSupplier clock;
    /** Between the check and the last word of other listeners. */
    private final Map<PlayerItemConsumeEvent, Potion> swallowed = new IdentityHashMap<>();

    public PotionManager(CustomRPG plugin, PotionCatalog catalog, CraftingItems ingredients, PotionItems items) { this(plugin, catalog, ingredients, items, System::currentTimeMillis); }
    PotionManager(CustomRPG plugin, PotionCatalog catalog, CraftingItems ingredients, PotionItems items, LongSupplier clock) {
        this.plugin = plugin; this.catalog = catalog; this.ingredients = ingredients; this.items = items; this.clock = clock;
    }
    public PotionCatalog catalog() { return catalog; }
    public PotionItems items() { return items; }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBrew(BrewEvent event) {
        if (Arrays.stream(event.getContents().getContents()).anyMatch(ingredients::custom)) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void beforeDrink(PlayerItemConsumeEvent event) {
        if (!PotionItems.tagged(event.getItem())) return;
        Player player = event.getPlayer();
        Potion potion = items.identify(event.getItem());
        String refusal = potion == null ? "瓶子裡的東西已經認不出來了。別喝。" : refusal(player, potion);
        if (refusal == null) { swallowed.put(event, potion); return; }
        event.setCancelled(true);
        say(player, refusal, NamedTextColor.RED);
    }
    private String refusal(Player player, Potion potion) {
        if (!plugin.getPlayerStatsManager().isDataAvailable(player)) return "你的資料還在路上，等一下再喝。";
        Long until = player.getPersistentDataContainer().get(COOLDOWN, PersistentDataType.LONG);
        long left = until == null ? 0 : until - clock.getAsLong();
        // A clock that was set back must not lock anybody's throat for a year.
        if (left > 0 && left <= catalog.cooldownMillis()) return "上一瓶還沒消化完，再等 " + (left + 999) / 1000 + " 秒。";
        var stats = plugin.getPlayerStatsManager().getStats(player);
        return switch (potion.type()) {
            case HEALTH -> player.getHealth() >= player.getMaxHealth() ? "你現在好得很。留著。" : null;
            case MANA -> stats.getCurrentMana() >= stats.getMaxMana() ? "魔力是滿的。再喝只會多跑廁所。" : null;
            case DRINK -> null;
        };
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void afterDrink(PlayerItemConsumeEvent event) {
        Potion potion = swallowed.remove(event);
        Player player = event.getPlayer();
        if (potion == null || event.isCancelled() || player.isDead()) return;
        String news = switch (potion.type()) {
            case HEALTH -> { double healed = plugin.getCombatBalance().healPotion(player, potion.restore()); yield healed > 0 ? "生命 +" + Math.round(healed) : null; }
            case MANA -> {
                var stats = plugin.getPlayerStatsManager().getStats(player);
                double before = stats.getCurrentMana();
                stats.restoreMana(potion.restore() * (plugin.getGearEffects() == null ? 1 : plugin.getGearEffects().draught(player)));
                yield "魔力 +" + Math.round(stats.getCurrentMana() - before);
            }
            case DRINK -> { potion.effects().forEach(effect -> apply(player, effect)); yield PotionItems.promise(potion); }
        };
        if (news == null) { say(player, "喝下去了，但是傷口不領情。", NamedTextColor.GRAY); return; }
        player.getPersistentDataContainer().set(COOLDOWN, PersistentDataType.LONG, clock.getAsLong() + catalog.cooldownMillis());
        say(player, potion.name() + "　" + news, NamedTextColor.GREEN);
    }
    private static void apply(Player player, PotionCatalog.Effect effect) {
        var type = Registry.MOB_EFFECT.get(NamespacedKey.minecraft(effect.id()));
        if (type != null) player.addPotionEffect(new PotionEffect(type, effect.seconds() * 20, effect.level() - 1, false, false, true));
    }
    private static void say(Player player, String text, TextColor color) { ActionBar.say(player, Component.text(text, color)); }
}
