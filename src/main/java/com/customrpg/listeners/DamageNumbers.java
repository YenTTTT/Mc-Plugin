package com.customrpg.listeners;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.utils.SkillDamageGuard;
import com.customrpg.vfx.DisplayModels;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.*;

import java.lang.Math;
import java.util.*;

/**
 * Floating numbers that only the attacker sees. Hits on the same target within a few ticks become one number,
 * so a skill with ten hits reads as one result instead of ten lines of chat.
 */
public final class DamageNumbers implements Listener {
    private static final NamespacedKey HIDDEN = new NamespacedKey("customrpg", "damage_numbers_off");
    private static final int GATHER = 3, LIFE = 18, PER_PLAYER = 16;
    private static final double HEAVY = 2;
    private record Pair(UUID source, UUID target) {}
    private static final class Sum { final Player source; final LivingEntity target; double amount; boolean basic; final long at; Sum(Player source, LivingEntity target, long at) { this.source = source; this.target = target; this.at = at; } }
    private record Shown(TextDisplay body, UUID source, long until) {}
    private final CustomRPG plugin;
    private final Map<Pair, Sum> sums = new LinkedHashMap<>();
    private final Deque<Shown> shown = new ArrayDeque<>();
    private BukkitTask task;
    private long now;

    public DamageNumbers(CustomRPG plugin) { this.plugin = plugin; }
    public void start() { if (task == null) task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, 1); }
    public void shutdown() { if (task != null) { task.cancel(); task = null; } shown.forEach(s -> s.body.remove()); shown.clear(); sums.clear(); }
    public static boolean hidden(Player player) { return player.getPersistentDataContainer().has(HIDDEN); }
    /** Remembered with the player. Returns whether the numbers are visible after the switch. */
    public boolean toggle(Player player) {
        if (hidden(player)) { player.getPersistentDataContainer().remove(HIDDEN); return true; }
        player.getPersistentDataContainer().set(HIDDEN, PersistentDataType.BYTE, (byte) 1);
        return false;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        Player source = CombatBalance.playerSource(event.getDamager());
        if (source == null || !(event.getEntity() instanceof LivingEntity target) || target instanceof ArmorStand || source.equals(target) || hidden(source)) return;
        double amount = CombatBalance.rpgFinalDamage(event);
        if (!(amount > 0)) return;
        Sum sum = sums.computeIfAbsent(new Pair(source.getUniqueId(), target.getUniqueId()), key -> new Sum(source, target, now));
        sum.amount += amount;
        sum.basic |= !SkillDamageGuard.isSkillDamage(source);
    }
    void tick() {
        now++;
        while (!shown.isEmpty() && shown.peek().until <= now) shown.poll().body.remove();
        for (var iterator = sums.values().iterator(); iterator.hasNext(); ) {
            Sum sum = iterator.next();
            if (now - sum.at < GATHER) continue;
            iterator.remove();
            if (sum.source.isOnline() && sum.source.getWorld().equals(sum.target.getWorld())) show(sum);
        }
    }
    private void show(Sum sum) {
        if (shown.stream().filter(s -> s.source.equals(sum.source.getUniqueId())).count() >= PER_PLAYER) return;
        double side = ((now * 37) % 100) / 100.0 - .5;
        Location at = sum.target.getLocation().add(side * .9, sum.target.getHeight() * .8, ((now * 53) % 100) / 100.0 * .9 - .45);
        // Heavier than two seconds of basic attacks is gold, a basic hit is white, everything else orange.
        double weight = sum.amount / Math.max(1, plugin.getCombatBalance().swingSecond(sum.source));
        boolean heavy = weight >= HEAVY;
        TextColor color = heavy ? TextColor.color(0xFFD24A) : sum.basic ? NamedTextColor.WHITE : TextColor.color(0xFF9A3C);
        float size = (float) Math.clamp(.75 + weight * .45, .75, 1.9);
        TextDisplay body = at.getWorld().spawn(at, TextDisplay.class, text -> {
            DisplayModels.mark(text);
            text.setVisibleByDefault(false); text.setPersistent(false); text.setBillboard(Display.Billboard.CENTER);
            text.setShadowed(true); text.setBackgroundColor(org.bukkit.Color.fromARGB(0)); text.setSeeThrough(true);
            text.text(Component.text(format(sum.amount), color, heavy ? Set.of(TextDecoration.BOLD) : Set.of()));
            text.setTransformation(pose(0, size * .4f)); text.setBrightness(new Display.Brightness(15, 15)); text.setViewRange(.6f);
        });
        sum.source.showEntity(plugin, body);
        shown.add(new Shown(body, sum.source.getUniqueId(), now + LIFE));
        // The client animates the rise after it has received the first pose.
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!body.isValid()) return;
            body.setInterpolationDelay(0); body.setInterpolationDuration(6); body.setTransformation(pose(.7f, size));
        }, 2L);
    }
    private static Transformation pose(float rise, float size) { return new Transformation(new Vector3f(0, rise, 0), new Quaternionf(), new Vector3f(size), new Quaternionf()); }
    public static String format(double amount) { return amount >= 10_000 ? String.format(Locale.ROOT, "%.1f萬", amount / 10_000) : amount >= 10 ? String.valueOf(Math.round(amount)) : String.format(Locale.ROOT, "%.1f", amount); }
}
