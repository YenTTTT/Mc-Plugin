package com.customrpg.crown.quest;

import com.customrpg.CustomRPG;
import com.customrpg.gui.Sure;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;

import java.util.*;
import java.util.function.Consumer;

/** A small chest from which a player takes one thing home. Closing it loses nothing. */
public final class PickMenu implements Listener {
    private static final class Holder implements InventoryHolder {
        private final List<String> offers;
        private final Consumer<String> picked;
        private Inventory inventory;
        private Sure sure;
        private Holder(List<String> offers, Consumer<String> picked) { this.offers = offers; this.picked = picked; }
        @Override public Inventory getInventory() { return inventory; }
    }
    private final CustomRPG plugin;
    public PickMenu(CustomRPG plugin) { this.plugin = plugin; }

    /** @return false when none of the items exists */
    public boolean open(Player player, String title, List<String> offers, Consumer<String> picked) {
        List<String> known = offers.stream().filter(plugin.getItemRefs()::known).toList();
        if (known.isEmpty()) return false;
        var holder = new Holder(known, picked);
        holder.inventory = plugin.getServer().createInventory(holder, 27, Component.text(title));
        holder.sure = new Sure(plugin, holder.inventory, "關掉也不會丟，打 /quest 就會再打開。");
        for (int i = 0; i < known.size(); i++) holder.inventory.setItem(slot(i, known.size()), plugin.getItemRefs().create(known.get(i), 1));
        player.openInventory(holder.inventory);
        player.playSound(player.getLocation(), "block.barrel.open", .8f, 1);
        return true;
    }
    /** Centred in the middle row; the ninth place of an even number stays empty in the middle. */
    static int slot(int index, int count) {
        int first = 9 + (9 - count) / 2;
        return first + index + (count % 2 == 0 && index >= count / 2 ? 1 : 0);
    }
    @EventHandler public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder) || !(event.getWhoClicked() instanceof Player player)) return;
        event.setCancelled(true);
        for (int i = 0; i < holder.offers.size(); i++) if (slot(i, holder.offers.size()) == event.getRawSlot()) {
            if (!holder.sure.twice(player, event.getRawSlot())) return;
            player.closeInventory();
            holder.picked.accept(holder.offers.get(i));
            return;
        }
    }
    @EventHandler public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) event.setCancelled(true);
    }
}
