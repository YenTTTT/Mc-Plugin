package com.customrpg.crown.npc;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownModule;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;

import java.util.*;
import java.util.function.Predicate;

/**
 * Whoever talks to a character is left alone. It begins with the click, lasts as long as somebody speaks, waits for an
 * answer, hands out a gift or keeps shop, and for a moment longer. Monsters let go and walk home, and nothing they do
 * reaches the player. Whoever strikes meanwhile has ended it, and a boss waits for nobody.
 */
final class Parley implements Listener {
    /** Ticks it goes on after the last word, and ticks at the beginning in which a blow struck earlier may still land. */
    static final int GRACE = 60, SPENT = 20;
    private static final double AROUND = 48;
    private static final class Peace {
        final long began;
        long until;
        boolean window, broken;
        Peace(long now) { began = now; until = now + GRACE; }
    }
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Map<UUID, Peace> peaces = new HashMap<>();
    /** Who has read by now why the monsters stopped. */
    private final Set<UUID> told = new HashSet<>();
    private long now;

    Parley(CustomRPG plugin, CrownModule crown) { this.plugin = plugin; this.crown = crown; }

    /** A click on a character. */
    void open(Player player) {
        Peace before = peaces.get(player.getUniqueId());
        if (before == null || before.broken) peaces.put(player.getUniqueId(), new Peace(now)); else before.until = now + GRACE;
        if (!holds(player)) return;
        boolean hunted = false;
        for (Mob mob : player.getWorld().getNearbyEntitiesByType(Mob.class, player.getLocation(), AROUND)) if (player.equals(mob.getTarget())) {
            mob.setTarget(null);
            hunted = true;
        }
        if (hunted && told.add(player.getUniqueId())) player.sendMessage(Component.text("牠們停下來，等你把話說完。你先動手就不算。", NamedTextColor.GRAY, TextDecoration.ITALIC));
    }
    /** @param busy tells whether a character still speaks to somebody or waits for an answer */
    void tick(int ticks, Predicate<UUID> busy) {
        now += ticks;
        for (var peace : peaces.entrySet()) if (peace.getValue().window || busy.test(peace.getKey())) peace.getValue().until = now + GRACE;
        peaces.values().removeIf(peace -> peace.until < now);
    }
    boolean holds(Player player) {
        Peace peace = peaces.get(player.getUniqueId());
        return peace != null && !peace.broken && !crown.bosses().occupied(player.getLocation());
    }
    /** The player struck somebody or used a skill. What was on its way before the click does not count. */
    void acted(Player player) {
        Peace peace = peaces.get(player.getUniqueId());
        if (peace != null && now - peace.began >= SPENT) peace.broken = true;
    }
    void forget(Player player) { peaces.remove(player.getUniqueId()); told.remove(player.getUniqueId()); }
    void clear() { peaces.clear(); told.clear(); }

    /** The gift, the goods, the workshop: whatever a character opens belongs to the talk. A chest at the roadside does not. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onOpen(InventoryOpenEvent event) {
        Peace peace = peaces.get(event.getPlayer().getUniqueId());
        if (peace != null) peace.window = event.getInventory().getLocation() == null;
    }
    @EventHandler(priority = EventPriority.MONITOR) public void onClose(InventoryCloseEvent event) {
        Peace peace = peaces.get(event.getPlayer().getUniqueId());
        if (peace != null && peace.window) { peace.window = false; peace.until = now + GRACE; }
    }
}
