package com.customrpg.crown.travel;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownModule;
import com.customrpg.items.Purse;
import com.customrpg.vfx.VfxRuntime.Effect;
import com.customrpg.vfx.VisualStage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.*;

/** Two seconds on the spot, then somewhere else. Whoever walks off or gets into a fight stays, and keeps the money. */
final class Journey {
    enum Style {
        STAR("travel_star", 36), BOAT("travel_boat", 40), LAMPS("travel_lamps", 36);
        private final String id;
        private final int ticks;
        Style(String id, int ticks) { this.id = id; this.ticks = ticks; }
        private Effect leaving() { return switch (this) { case STAR -> TravelVfx.depart(); case BOAT -> TravelVfx.boat(false); case LAMPS -> TravelVfx.lamps(); }; }
        private Effect arriving() { return switch (this) { case STAR -> TravelVfx.arrive(); case BOAT -> TravelVfx.boat(true); case LAMPS -> null; }; }
    }
    private static final double STAYS = 1.5;
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Map<UUID, BukkitTask> trips = new HashMap<>();
    Journey(CustomRPG plugin, CrownModule crown) { this.plugin = plugin; this.crown = crown; }

    /** Why this player cannot leave right now, or null. */
    String refusal(Player player, Location to) {
        if (player.isDead()) return "死人走不了這條路。";
        if (trips.containsKey(player.getUniqueId())) return "已經在路上了。";
        if (crown.bosses().occupied(player.getLocation())) return "牠還站著。先打完，再談去哪裡。";
        if (plugin.getCombatBalance().inCombat(player)) return "還有東西在追你。甩掉牠再走。";
        if (crown.bosses().occupied(to)) return "那一頭正在打。等他們打完。";
        return null;
    }
    /** @param fare paid on arrival; @return false when it did not even begin, which the player has been told */
    boolean begin(Player player, Location to, int fare, Style style, String welcome) {
        String no = refusal(player, to);
        if (no == null && Purse.of(player) < fare) no = "要 " + fare + " 顆綠寶石。你身上只有 " + Purse.of(player) + " 顆。";
        if (no != null) { say(player, no, NamedTextColor.RED); return false; }
        Location from = player.getLocation();
        player.leaveVehicle();
        UUID picture = UUID.randomUUID();
        show(picture, style, from, style.leaving());
        int[] age = {0};
        trips.put(player.getUniqueId(), plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            boolean gone = !player.isOnline() || player.isDead() || !player.getWorld().equals(from.getWorld());
            if (gone || player.getLocation().distance(from) > STAYS || plugin.getCombatBalance().inCombat(player)) {
                stop(player);
                if (plugin.getVfxService() != null) plugin.getVfxService().cancel(picture);
                if (!gone) say(player, "路斷了。要站著別動，也別打架。", NamedTextColor.RED);
            } else if ((age[0] += 2) >= style.ticks) {
                stop(player);
                player.teleportAsync(to).thenAccept(moved -> { if (moved) arrived(player, to, fare, style, welcome); });
            }
        }, 2, 2));
        return true;
    }
    private void arrived(Player player, Location to, int fare, Style style, String welcome) {
        Purse.pay(player, fare);
        if (style.arriving() != null) show(UUID.randomUUID(), style, to, style.arriving());
        if (!welcome.isEmpty()) say(player, welcome, NamedTextColor.GRAY);
    }
    private void show(UUID picture, Style style, Location at, Effect effect) {
        if (plugin.getVfxService() == null) return;
        Vector ahead = at.getDirection().setY(0);
        if (ahead.lengthSquared() < .01) ahead = new Vector(0, 0, 1);
        plugin.getVfxService().show(picture, style.id, at, ahead.normalize(), effect, 0, VisualStage.SKILL);
    }
    boolean travelling(Player player) { return trips.containsKey(player.getUniqueId()); }
    void stop(Player player) {
        BukkitTask trip = trips.remove(player.getUniqueId());
        if (trip != null) trip.cancel();
    }
    void shutdown() { trips.values().forEach(BukkitTask::cancel); trips.clear(); }
    static void say(Player player, String text, NamedTextColor color) { player.sendMessage(Component.text(text, color)); }
}
