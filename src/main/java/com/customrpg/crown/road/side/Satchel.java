package com.customrpg.crown.road.side;

import com.customrpg.CustomRPG;
import com.customrpg.items.Purse;
import com.customrpg.rewards.Reward;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Counts and takes what somebody was asked to bring. Named and marked things are never mistaken for plain ones. */
final class Satchel {
    private static final String MONEY = "vanilla:emerald";
    private final CustomRPG plugin;
    Satchel(CustomRPG plugin) { this.plugin = plugin; }

    boolean is(String ref, ItemStack item) {
        if (item == null || item.isEmpty()) return false;
        if (ref.startsWith("material:") && plugin.getCraftingModule() != null) return ref.substring(9).equals(plugin.getCraftingModule().items().materialId(item));
        ItemStack sample = plugin.getItemRefs().create(ref, 1);
        return sample != null && (ref.startsWith("vanilla:") ? !item.hasItemMeta() && item.getType() == sample.getType() : sample.isSimilar(item));
    }
    int count(Player player, String ref) {
        if (ref.equals(MONEY)) return Purse.of(player);
        int sum = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) if (is(ref, item)) sum += item.getAmount();
        return sum;
    }
    boolean has(Player player, List<Reward.Entry> items) { return items.stream().allMatch(entry -> count(player, entry.ref()) >= entry.min()); }
    /** Takes everything or nothing. */
    boolean take(Player player, List<Reward.Entry> items) {
        if (!has(player, items)) return false;
        for (var entry : items) take(player, entry.ref(), entry.min());
        return true;
    }
    private void take(Player player, String ref, int amount) {
        if (ref.equals(MONEY)) { Purse.pay(player, amount); return; }
        ItemStack[] content = player.getInventory().getStorageContents();
        for (int i = 0, left = amount; i < content.length && left > 0; i++) if (is(ref, content[i])) {
            int part = Math.min(left, content[i].getAmount());
            left -= part;
            if (part == content[i].getAmount()) content[i] = null; else content[i].setAmount(content[i].getAmount() - part);
        }
        player.getInventory().setStorageContents(content);
    }
    /** What is still missing, such as 黏液凝膠 2／5. */
    String missing(Player player, List<Reward.Entry> items) {
        var out = new StringBuilder();
        for (var entry : items) {
            int own = count(player, entry.ref());
            if (own < entry.min()) out.append(out.isEmpty() ? "" : "、").append(name(entry.ref())).append(' ').append(own).append('／').append(entry.min());
        }
        return out.toString();
    }
    private String name(String ref) {
        ItemStack sample = plugin.getItemRefs().create(ref, 1);
        // The server knows vanilla items only by their key; the client would translate them, but this goes into a sentence.
        return sample == null ? ref : Names.item(ref, sample);
    }
}
