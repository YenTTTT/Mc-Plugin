package com.customrpg.talents.runtime;

import com.customrpg.CustomRPG;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.*;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.LongSupplier;

/**
 * Flight lent to a player for a while, and a soft landing when it ends in the air. Both are written on the player,
 * so a crash or a quit in mid-air neither leaves anybody flying nor kills them. Flight a player already had is left alone.
 * Several skills may lend it at once; the last one takes it back.
 */
public final class LentFlight implements Listener {
    static final NamespacedKey LENT = new NamespacedKey("customrpg", "racial_flight_granted");
    static final NamespacedKey LANDING = new NamespacedKey("customrpg", "racial_landing_until");
    private static final long GRACE = 60_000;
    private static final double GLIDE = -.35;
    private final CustomRPG plugin;
    private final LongSupplier clock;
    private final Map<UUID, Long> landing = new HashMap<>();
    private final Map<UUID, Set<String>> lenders = new HashMap<>();
    private BukkitTask task;

    LentFlight(CustomRPG plugin, LongSupplier clock) { this.plugin = plugin; this.clock = clock; }

    void start() {
        if (task != null) return;
        for (Player player : plugin.getServer().getOnlinePlayers()) { end(player); resume(player); }
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::glide, 5, 5);
    }
    void shutdown() {
        if (task != null) { task.cancel(); task = null; }
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            end(player);
            if (landing.containsKey(player.getUniqueId()) && !player.isDead() && !player.hasPotionEffect(PotionEffectType.SLOW_FALLING))
                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 1200, 0, false, true));
        }
        landing.clear();
    }
    /** Allows a player to fly in the name of a skill. Does nothing when they could anyway. */
    public void lend(Player player, String skill) {
        if (!lent(player) && player.getAllowFlight()) return;
        lenders.computeIfAbsent(player.getUniqueId(), id -> new HashSet<>()).add(skill);
        player.getPersistentDataContainer().set(LENT, PersistentDataType.BYTE, (byte) 1);
        player.setAllowFlight(true);
    }
    public boolean lent(Player player) { return player.getPersistentDataContainer().has(LENT, PersistentDataType.BYTE); }
    /** Takes back what this skill lent. Who is in the air when nobody lends any more sinks slowly and is spared the fall. */
    public void end(Player player, String skill) {
        Set<String> own = lenders.get(player.getUniqueId());
        if (own != null && own.remove(skill) && own.isEmpty()) end(player);
    }
    private void end(Player player) {
        lenders.remove(player.getUniqueId());
        if (!lent(player)) return;
        player.getPersistentDataContainer().remove(LENT);
        if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) return;
        player.setFlying(false); player.setAllowFlight(false);
        if (player.isDead() || player.isOnGround()) return;
        player.setFallDistance(0);
        long until = clock.getAsLong() + GRACE;
        landing.put(player.getUniqueId(), until);
        player.getPersistentDataContainer().set(LANDING, PersistentDataType.LONG, until);
    }
    private void glide() {
        for (UUID id : List.copyOf(landing.keySet())) {
            Player player = plugin.getServer().getPlayer(id);
            if (player == null) { landing.remove(id); continue; }
            if (player.isDead() || player.isOnGround() || landing.get(id) <= clock.getAsLong()) { landed(player); continue; }
            Vector velocity = player.getVelocity();
            if (!player.isFlying() && velocity.getY() < GLIDE) player.setVelocity(velocity.setY(GLIDE));
        }
    }
    private void resume(Player player) {
        Long until = player.getPersistentDataContainer().get(LANDING, PersistentDataType.LONG);
        if (until != null && until > clock.getAsLong()) landing.put(player.getUniqueId(), until); else landed(player);
    }
    private void landed(Player player) { landing.remove(player.getUniqueId()); player.getPersistentDataContainer().remove(LANDING); }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player player)) return;
        if (landing.getOrDefault(player.getUniqueId(), 0L) <= clock.getAsLong()) return;
        event.setCancelled(true); landed(player);
    }
    @EventHandler public void onJoin(PlayerJoinEvent event) { end(event.getPlayer()); resume(event.getPlayer()); }
    @EventHandler public void onQuit(PlayerQuitEvent event) { end(event.getPlayer()); landing.remove(event.getPlayer().getUniqueId()); }
    @EventHandler public void onDeath(PlayerDeathEvent event) { end(event.getEntity()); landed(event.getEntity()); }
}
