package com.customrpg.talents.runtime;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

/** Players nobody can see. Monsters forget them and cannot pick them until they show themselves. */
public final class Stealth implements Listener {
    private record Hidden(Player player, long until, Runnable end) {}
    /** The server saves invisibility with the player. Whoever was hidden when it crashed is recognised by this mark. */
    private static final NamespacedKey HIDDEN = new NamespacedKey("customrpg", "stealth");
    private final TalentRuntimes hub;
    private final Map<UUID, Hidden> hidden = new HashMap<>();
    Stealth(TalentRuntimes hub) { this.hub = hub; }

    /** Hides a player. The end action runs once, whether time runs out or something reveals the player. */
    public void hide(Player player, int ticks, Runnable end) {
        // What an earlier hiding promised for its end comes first: that may well show the player.
        Hidden before = hidden.remove(player.getUniqueId());
        if (before != null) before.end.run();
        hidden.put(player.getUniqueId(), new Hidden(player, hub.now() + ticks, end));
        player.getPersistentDataContainer().set(HIDDEN, PersistentDataType.BYTE, (byte) 1);
        player.setInvisible(true);
        equipment(player, false);
        for (Entity entity : player.getNearbyEntities(24, 12, 24)) if (entity instanceof Mob mob && player.equals(mob.getTarget())) mob.setTarget(null);
    }
    public boolean hidden(Player player) { return hidden.containsKey(player.getUniqueId()); }
    /** The same object for as long as one hiding lasts, or null. */
    Object state(Player player) { return hidden.get(player.getUniqueId()); }
    /** Invisible players still show what they wear and hold, so nobody around is told about it. */
    private static void equipment(Player player, boolean shown) {
        var worn = player.getEquipment();
        Map<EquipmentSlot, ItemStack> view = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)) {
            ItemStack item = worn == null ? null : worn.getItem(slot);
            if (item != null && !item.isEmpty()) view.put(slot, shown ? item : ItemStack.empty());
        }
        if (!view.isEmpty()) for (Player viewer : player.getWorld().getNearbyPlayers(player.getLocation(), 96)) if (!viewer.equals(player)) viewer.sendEquipmentChange(player, view);
    }
    /** Returns whether the player was hidden. Attacking, casting and being hurt do this by themselves. */
    public boolean reveal(Player player) {
        Hidden state = hidden.remove(player.getUniqueId());
        if (state == null) return false;
        repair(player);
        equipment(player, true);
        state.end.run();
        return true;
    }
    static void repair(Player player) {
        if (!player.getPersistentDataContainer().has(HIDDEN, PersistentDataType.BYTE)) return;
        player.getPersistentDataContainer().remove(HIDDEN);
        player.setInvisible(false);
    }
    @EventHandler(priority = EventPriority.LOWEST) public void onJoin(PlayerJoinEvent event) { repair(event.getPlayer()); }
    void tick(long now) { for (Hidden state : List.copyOf(hidden.values())) if (state.until <= now) reveal(state.player); }
    void clear() { for (Hidden state : List.copyOf(hidden.values())) reveal(state.player); }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) { if (event.getTarget() instanceof Player player && hidden(player)) event.setCancelled(true); }
}
