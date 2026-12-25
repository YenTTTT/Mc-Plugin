package com.customrpg.items;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.function.Predicate;

/**
 * A copy of what a player carries, to try a trade on. Nothing happens to the real one before {@link #commit}, so a
 * trade that does not work out in the middle simply never was.
 */
public final class Bag {
    private final Player player;
    private final ItemStack[] slots;
    private Bag(Player player, ItemStack[] slots) { this.player = player; this.slots = slots; }

    public static Bag of(Player player) {
        ItemStack[] slots = player.getInventory().getStorageContents();
        for (int i = 0; i < slots.length; i++) slots[i] = empty(slots[i]) ? null : slots[i].clone();
        return new Bag(player, slots);
    }
    private static boolean empty(ItemStack item) { return item == null || item.getType().isAir() || item.getAmount() <= 0; }

    public int size() { return slots.length; }
    public ItemStack at(int slot) { return slot < 0 || slot >= slots.length ? null : slots[slot]; }
    public int count(Predicate<ItemStack> wanted) {
        int sum = 0;
        for (ItemStack item : slots) if (item != null && wanted.test(item)) sum += item.getAmount();
        return sum;
    }
    /** Takes the whole amount, or says no. After a no this copy is worth nothing. */
    public boolean take(Predicate<ItemStack> wanted, int amount) {
        int left = amount;
        for (int i = 0; i < slots.length && left > 0; i++) if (slots[i] != null && wanted.test(slots[i])) {
            int part = Math.min(left, slots[i].getAmount());
            left -= part;
            if (part == slots[i].getAmount()) slots[i] = null; else slots[i].setAmount(slots[i].getAmount() - part);
        }
        return left == 0;
    }
    public void replace(int slot, ItemStack item) { slots[slot] = item; }
    /** Puts the whole amount in, over as many stacks as it needs, or says no. */
    public boolean add(ItemStack item, int amount) {
        int left = amount, stack = Math.max(1, item.getMaxStackSize());
        for (ItemStack slot : slots) if (left > 0 && slot != null && slot.isSimilar(item) && slot.getAmount() < stack) {
            int part = Math.min(left, stack - slot.getAmount());
            slot.setAmount(slot.getAmount() + part);
            left -= part;
        }
        for (int i = 0; i < slots.length && left > 0; i++) if (slots[i] == null) {
            int part = Math.min(left, stack);
            slots[i] = item.clone();
            slots[i].setAmount(part);
            left -= part;
        }
        return left == 0;
    }
    public void commit() { player.getInventory().setStorageContents(slots); }
}
