package com.customrpg.talents.runtime;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.*;

/** Who died a moment ago, and how they stand up again. */
public final class Fallen implements Listener {
    /** How long somebody can still be raised, and how long the offer stands for those who are back at a waystone already. */
    public static final int REMEMBERED = 600, OFFERED = 200;
    /** Armour and race give back their health a moment after a respawn. */
    private static final int SETTLED = 4;
    private record Body(Location at, long since) {}
    private record Rise(Player healer, Location at, double health, long until) {}
    private final TalentRuntimes hub;
    private final Map<UUID, Body> bodies = new HashMap<>();
    private final Map<UUID, Rise> rising = new HashMap<>(), offers = new HashMap<>(), settling = new HashMap<>();
    private long now;
    Fallen(TalentRuntimes hub) { this.hub = hub; }

    void fell(Player player) { offers.remove(player.getUniqueId()); bodies.put(player.getUniqueId(), new Body(player.getLocation(), now)); }
    /** Friends whose bodies lie within this distance of a player and are not cold yet. */
    public List<Player> near(Player healer, double radius) {
        List<Player> found = new ArrayList<>();
        bodies.forEach((id, body) -> {
            Player player = hub.plugin().getServer().getPlayer(id);
            if (player != null && !player.equals(healer) && healer.getWorld().equals(body.at.getWorld()) && healer.getLocation().distance(body.at) <= radius && hub.targeting().friends(healer, player)) found.add(player);
        });
        return found;
    }
    /** Where a fallen player lies, or null. */
    public Location body(Player player) { Body body = bodies.get(player.getUniqueId()); return body == null ? null : body.at.clone(); }
    /** Stands up at a place with a share of health. Who has gone on to a waystone already is asked first and comes by crouching. */
    public boolean raise(Player healer, Player fallen, Location at, double health) {
        if (bodies.remove(fallen.getUniqueId()) == null) return false;
        if (fallen.isDead()) {
            rising.put(fallen.getUniqueId(), new Rise(healer, at.clone(), health, now + 100));
            fallen.spigot().respawn();
        } else {
            offers.put(fallen.getUniqueId(), new Rise(healer, at.clone(), health, now + OFFERED));
            fallen.sendMessage("§e" + healer.getName() + " 把你叫起來了。§f蹲下就回到隊友身邊，" + OFFERED / 20 + " 秒內有效。");
        }
        return true;
    }
    /** Whether a respawn under way ends at a healer's side instead of a waystone. */
    public boolean rising(Player player) { return rising.containsKey(player.getUniqueId()); }
    void crouched(Player player) {
        Rise offer = offers.remove(player.getUniqueId());
        if (offer == null || offer.until <= now || !offer.at.getWorld().equals(player.getWorld()) || !hub.targeting().fighting(player)) return;
        if (hub.move(player, offer.at)) player.setHealth(Math.max(player.getHealth(), player.getMaxHealth() * offer.health));
    }
    @EventHandler(priority = EventPriority.HIGH) public void onRespawn(PlayerRespawnEvent event) {
        Rise rise = rising.get(event.getPlayer().getUniqueId());
        if (rise == null) return;
        event.setRespawnLocation(rise.at);
        settling.put(event.getPlayer().getUniqueId(), new Rise(rise.healer, rise.at, rise.health, now + SETTLED));
    }
    void tick(long tick) {
        now = tick;
        bodies.values().removeIf(body -> now - body.since > REMEMBERED);
        offers.values().removeIf(offer -> offer.until <= now); rising.values().removeIf(rise -> rise.until <= now);
        for (var entry : List.copyOf(settling.entrySet())) {
            if (entry.getValue().until > now) continue;
            settling.remove(entry.getKey()); rising.remove(entry.getKey());
            Player player = hub.plugin().getServer().getPlayer(entry.getKey());
            if (player != null && !player.isDead()) player.setHealth(Math.clamp(player.getMaxHealth() * entry.getValue().health, 1, player.getMaxHealth()));
        }
    }
    void leave(Player player) { UUID id = player.getUniqueId(); bodies.remove(id); rising.remove(id); offers.remove(id); settling.remove(id); }
    void clear() { bodies.clear(); rising.clear(); offers.clear(); settling.clear(); }
}
