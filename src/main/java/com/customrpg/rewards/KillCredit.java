package com.customrpg.rewards;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.party.PartyService;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;

import java.util.*;

/**
 * Remembers who hurt a monster, so that a kill belongs to everybody who fought for it.
 * A party counts as one fighter: its members nearby are credited even when they only healed.
 */
public final class KillCredit implements Listener {
    /** Less than this share of all damage is a bystander's arrow. */
    public static final double SHARE = .05;
    public static final double REACH = 64;
    private static final String BOSS = com.customrpg.mobs.MobKind.Tier.BOSS.name();
    private final CustomRPG plugin;
    private final Map<UUID, Map<UUID, Double>> damage = new HashMap<>();
    public KillCredit(CustomRPG plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target) || target instanceof Player) return;
        Player source = CombatBalance.playerSource(event.getDamager());
        if (source == null && event.getDamageSource() != null) source = CombatBalance.playerSource(event.getDamageSource().getCausingEntity());
        if (source != null) record(target, source, CombatBalance.rpgFinalDamage(event));
    }
    /** For damage that reaches a monster without a damage event of its own. */
    public void record(LivingEntity target, Player source, double amount) {
        if (Double.isFinite(amount) && amount > 0)
            damage.computeIfAbsent(target.getUniqueId(), ignored -> new HashMap<>()).merge(source.getUniqueId(), amount, Double::sum);
    }
    /** Its wounds have healed, and nobody has a claim on it any more. */
    public void forget(LivingEntity target) { damage.remove(target.getUniqueId()); }
    @EventHandler public void onRemove(EntityRemoveEvent event) { damage.remove(event.getEntity().getUniqueId()); }

    public Map<UUID, Double> damage(LivingEntity target) {
        return Collections.unmodifiableMap(damage.getOrDefault(target.getUniqueId(), Map.of()));
    }
    /** How many players did a real part of the damage, wherever they are now. */
    public int contributors(LivingEntity target) {
        var dealt = damage(target);
        double total = dealt.values().stream().mapToDouble(Double::doubleValue).sum();
        return (int) dealt.values().stream().filter(amount -> amount >= total * SHARE).count();
    }
    private static boolean near(LivingEntity target, Player player, double reach) {
        return player.isOnline() && player.getWorld().equals(target.getWorld()) && player.getLocation().distanceSquared(target.getLocation()) <= reach * reach;
    }
    /** Players nearby who did a real part of the damage, strongest first. The killer always belongs to them. */
    public List<Player> fighters(LivingEntity target, Player killer) { return fighters(target, killer, ""); }
    /** For a boss distance does not matter: whoever fell in the last phase is on his way back while it dies. */
    public List<Player> fighters(LivingEntity target, Player killer, String tier) {
        double reach = BOSS.equals(tier) ? Double.POSITIVE_INFINITY : REACH;
        var dealt = damage(target);
        double total = dealt.values().stream().mapToDouble(Double::doubleValue).sum();
        List<Player> result = new ArrayList<>();
        dealt.entrySet().stream().sorted(Map.Entry.<UUID, Double>comparingByValue().reversed()).forEach(entry -> {
            Player player = plugin.getServer().getPlayer(entry.getKey());
            if (player != null && entry.getValue() >= total * SHARE && near(target, player, reach)) result.add(player);
        });
        if (killer != null && !result.contains(killer)) result.add(0, killer);
        return result;
    }
    /** Fighters and the members of their parties who are close enough to have been part of it. */
    public List<Player> credited(LivingEntity target, List<Player> fighters) {
        var result = new LinkedHashSet<>(fighters);
        if (plugin.getParties() != null) for (Player fighter : fighters)
            for (Player member : plugin.getParties().members(fighter)) if (near(target, member, PartyService.REACH)) result.add(member);
        return List.copyOf(result);
    }
    /** Fires the event everything else listens to. */
    public MobSlainEvent slain(LivingEntity mob, String id, String tier, int level, Player killer) {
        var fighters = fighters(mob, killer, tier);
        var event = new MobSlainEvent(mob, id, tier, level, killer, fighters, credited(mob, fighters));
        plugin.getServer().getPluginManager().callEvent(event);
        return event;
    }
    public void clear() { damage.clear(); }
}
