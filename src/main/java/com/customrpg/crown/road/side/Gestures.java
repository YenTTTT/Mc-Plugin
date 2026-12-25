package com.customrpg.crown.road.side;

import com.customrpg.CustomRPG;
import com.customrpg.crown.road.side.Errands.Now;
import com.customrpg.crown.road.side.SideQuest.*;
import com.customrpg.gui.ActionBar;
import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;

import java.util.*;

/** Things said without words: kneeling, waiting, jumping, leaving something behind. */
final class Gestures implements Listener {
    private final CustomRPG plugin;
    private final Errands errands;
    /** Where somebody stood a second ago. */
    private final Map<UUID, Location> stood = new HashMap<>();
    Gestures(CustomRPG plugin, Errands errands) { this.plugin = plugin; this.errands = errands; }

    void second(Player player, List<Now> active) {
        Location here = player.getLocation(), before = stood.put(player.getUniqueId(), here);
        boolean calm = before != null && before.getWorld().equals(here.getWorld()) && before.distance(here) < .3;
        for (Now now : active) if (now.task() instanceof Emote emote && near(player, emote)) {
            if (emote.act() == Act.SNEAK && player.isSneaking() || emote.act() == Act.WAIT && calm) count(player, now, emote, 1);
            else if (emote.act() == Act.WAIT) errands.count(player, now.quest(), 0);
        }
    }
    private boolean near(Player player, Emote emote) {
        Location at = errands.in(emote.at()), here = player.getLocation();
        return !player.isDead() && here.getWorld().equals(at.getWorld()) && Math.abs(here.getY() - at.getY()) < 5 && Math.hypot(here.getX() - at.getX(), here.getZ() - at.getZ()) <= emote.radius();
    }
    private void count(Player player, Now now, Emote emote, int by) {
        int count = errands.count(player, now.quest()) + by;
        errands.count(player, now.quest(), count);
        ActionBar.say(player, Component.text("●".repeat(Math.min(count, emote.times())) + "○".repeat(Math.max(0, emote.times() - count)), Errands.SKY));
        player.playSound(player.getLocation(), "block.amethyst_block.chime", .4f, Math.min(2, .7f + .8f * count / emote.times()));
        if (count >= emote.times()) errands.reached(player, now, false);
    }
    private List<Now> busy(Player player, Act act) {
        if (!errands.crown().world().is(player.getWorld())) return List.of();
        return errands.active(player).stream().filter(now -> now.task() instanceof Emote emote && emote.act() == act && near(player, emote)).toList();
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onJump(PlayerJumpEvent event) {
        for (Now now : busy(event.getPlayer(), Act.JUMP)) count(event.getPlayer(), now, (Emote) now.task(), 1);
    }
    /** What is left behind here is gone. More than was needed comes back at once. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true) public void onDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        var stack = event.getItemDrop().getItemStack();
        for (Now now : busy(player, Act.DROP)) {
            Emote emote = (Emote) now.task();
            if (!errands.satchel().is(emote.item(), stack)) continue;
            int used = Math.min(emote.times() - errands.count(player, now.quest()), stack.getAmount()), rest = stack.getAmount() - used;
            event.getItemDrop().remove();
            if (rest > 0) {
                var back = stack.clone();
                back.setAmount(rest);
                plugin.getItemRefs().give(player, back);
            }
            count(player, now, emote, used);
            return;
        }
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { stood.remove(event.getPlayer().getUniqueId()); }
    void clear() { stood.clear(); }
}
