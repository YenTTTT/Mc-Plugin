package com.customrpg.items;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Money: plain emeralds, and blocks of them as nine. Named or marked ones are something else and stay untouched. */
public final class Purse {
    private Purse() {}

    private static int worth(ItemStack item) {
        if (item == null || item.isEmpty() || item.hasItemMeta()) return 0;
        return item.getType() == Material.EMERALD ? 1 : item.getType() == Material.EMERALD_BLOCK ? 9 : 0;
    }
    public static int of(Player player) {
        int sum = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) if (worth(item) > 0) sum += worth(item) * item.getAmount();
        return sum;
    }
    /** Pays the whole price or nothing. Single emeralds go first; a broken block gives its change back. */
    public static boolean pay(Player player, int price) {
        if (price <= 0) return true;
        if (of(player) < price) return false;
        ItemStack[] content = player.getInventory().getStorageContents();
        int left = price - take(content, 1, price), blocks = (left + 8) / 9;
        take(content, 9, blocks);
        player.getInventory().setStorageContents(content);
        int change = blocks * 9 - left;
        if (change > 0) for (ItemStack rest : player.getInventory().addItem(new ItemStack(Material.EMERALD, change)).values())
            player.getWorld().dropItem(player.getLocation(), rest).setOwner(player.getUniqueId());
        return true;
    }
    private static int take(ItemStack[] content, int worth, int amount) {
        int taken = 0;
        for (int i = 0; i < content.length && taken < amount; i++) if (worth(content[i]) == worth) {
            int part = Math.min(content[i].getAmount(), amount - taken);
            taken += part;
            if (part == content[i].getAmount()) content[i] = null; else content[i].setAmount(content[i].getAmount() - part);
        }
        return taken;
    }
}
