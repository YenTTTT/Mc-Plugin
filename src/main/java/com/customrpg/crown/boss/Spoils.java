package com.customrpg.crown.boss;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownData;
import com.customrpg.crown.Progress;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

/**
 * Hands out what was won. It is owed from the last blow on and paid when the scene is over, or at once to somebody who
 * leaves before. After the first victory over a boss everybody chooses one of its two weapons.
 */
final class Spoils implements Listener {
    private static final int[] SLOTS = {11, 15};
    private static final class Debt {
        final UUID player; final CrownData.Boss boss; final Loot loot;
        boolean due;
        Debt(UUID player, CrownData.Boss boss, Loot loot) { this.player = player; this.boss = boss; this.loot = loot; }
    }
    /** The menu with the two weapons. */
    private static final class Choice implements InventoryHolder {
        final CrownData.Boss boss; final Loot loot;
        Inventory inventory;
        com.customrpg.gui.Sure sure;
        boolean done;
        Choice(CrownData.Boss boss, Loot loot) { this.boss = boss; this.loot = loot; }
        @Override public Inventory getInventory() { return inventory; }
    }
    private final CustomRPG plugin;
    private final Progress progress;
    /** Spoils and names by boss, for choices that are still open from an earlier day. */
    private final Function<String, Loot> loot;
    private final CrownData data;
    private final List<Debt> debts = new ArrayList<>();

    Spoils(CustomRPG plugin, Progress progress, CrownData data, Function<String, Loot> loot) {
        this.plugin = plugin;
        this.progress = progress;
        this.data = data;
        this.loot = loot;
    }
    private static String won(String boss) { return "boss." + boss + ".won"; }
    private static String first(String boss) { return "boss." + boss + ".first"; }

    void owe(Collection<Player> winners, CrownData.Boss boss, Loot loot) {
        for (Player winner : winners) {
            debts.add(new Debt(winner.getUniqueId(), boss, loot));
            progress.of(winner).add(won(boss.id()), 1);
        }
    }
    /** The scene is over. */
    void due(CrownData.Boss boss) {
        for (Debt debt : debts) if (debt.boss.equals(boss)) debt.due = true;
        second();
    }
    /** Somebody who died in the last moment is paid as soon as they stand again. */
    void second() {
        for (Debt debt : List.copyOf(debts)) {
            Player player = plugin.getServer().getPlayer(debt.player);
            if (debt.due && player != null && !player.isDead()) pay(player, debt);
        }
    }
    void shutdown() { for (Debt debt : List.copyOf(debts)) { Player player = plugin.getServer().getPlayer(debt.player); if (player != null) pay(player, debt); } }
    private void pay(Player player, Debt debt) {
        debts.remove(debt);
        var haul = debt.loot.roll(ThreadLocalRandom.current());
        haul.reward().grant(plugin, player);
        if (!haul.luck().isEmpty()) {
            player.playSound(Sound.sound(Key.key("ui.toast.challenge_complete"), Sound.Source.PLAYER, .7f, 1.2f));
            for (var entry : haul.luck()) {
                ItemStack item = plugin.getItemRefs().create(entry.ref(), 1);
                if (item != null) player.sendMessage(Component.text("★ ", NamedTextColor.GOLD).append(item.effectiveName()).append(Component.text("，從" + debt.boss.name() + "身上掉下來的。", NamedTextColor.GRAY)));
            }
        }
        progress.settleSoon(player);
        if (!progress.of(player).has(first(debt.boss.id()))) choose(player, debt.boss, debt.loot);
    }

    // ---- the first victory

    private void choose(Player player, CrownData.Boss boss, Loot loot) {
        if (!player.isOnline() || progress.of(player).has(first(boss.id()))) return;
        var menu = new Choice(boss, loot);
        menu.inventory = plugin.getServer().createInventory(menu, 27, Component.text("第一次打贏" + boss.name() + "，挑一把"));
        menu.sure = new com.customrpg.gui.Sure(plugin, menu.inventory, "關掉也不會丟，聊天欄裡可以再打開。");
        boolean any = false;
        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack weapon = plugin.getItemRefs().create(loot.weapons().get(i), 1);
            if (weapon == null) { plugin.getLogger().warning("[Crown] bosses.yml：沒有這件武器：" + loot.weapons().get(i)); continue; }
            menu.inventory.setItem(SLOTS[i], weapon);
            any = true;
        }
        if (any) player.openInventory(menu.inventory);
    }
    private void remind(Player player, CrownData.Boss boss, Loot loot) {
        player.sendMessage(Component.text(boss.name() + "的武器你還沒挑。", NamedTextColor.GRAY)
                .append(Component.text("［打開］", NamedTextColor.GOLD).clickEvent(ClickEvent.callback(clicked -> choose(player, boss, loot)))));
    }
    @EventHandler public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Choice menu)) return;
        event.setCancelled(true);
        if (menu.done || !(event.getWhoClicked() instanceof Player player)) return;
        for (int i = 0; i < SLOTS.length; i++) if (event.getRawSlot() == SLOTS[i] && menu.inventory.getItem(SLOTS[i]) != null) {
            if (!menu.sure.twice(player, SLOTS[i])) return;
            menu.done = true;
            if (progress.of(player).mark(first(menu.boss.id()))) {
                plugin.getItemRefs().give(player, menu.loot.weapons().get(i), 1);
                progress.settle(player);
            }
            player.closeInventory();
            return;
        }
    }
    @EventHandler public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Choice) event.setCancelled(true);
    }
    @EventHandler public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Choice menu && !menu.done && event.getPlayer() instanceof Player player && player.isOnline()) remind(player, menu.boss, menu.loot);
    }
    @EventHandler public void onJoin(PlayerJoinEvent event) {
        var log = progress.of(event.getPlayer());
        for (CrownData.Boss boss : data.bosses().values()) {
            Loot spoils = loot.apply(boss.id());
            if (spoils != null && log.number(won(boss.id())) > 0 && !log.has(first(boss.id()))) remind(event.getPlayer(), boss, spoils);
        }
    }
    /** Before the progress of the player is saved and forgotten. */
    @EventHandler(priority = EventPriority.LOWEST) public void onQuit(PlayerQuitEvent event) {
        for (Debt debt : List.copyOf(debts)) if (debt.player.equals(event.getPlayer().getUniqueId())) pay(event.getPlayer(), debt);
    }
}
