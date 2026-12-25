package com.customrpg.managers;

import com.customrpg.CustomRPG;
import com.customrpg.balance.BalanceCombatListener;
import com.customrpg.balance.CombatBalance;
import com.customrpg.crown.CrownTags;
import com.customrpg.mobs.MobBody;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.function.Predicate;

/** One bar per player for the monster they are fighting, and a lasting one for every boss that was pinned. */
public final class BossBarManager implements Listener {
    private static final int BEAT = 5;
    /** Ticks an empty bar stays to be seen. */
    private static final int FAREWELL = 10;
    private enum Rank {
        NORMAL(80, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS), ELITE(240, BossBar.Color.YELLOW, BossBar.Overlay.NOTCHED_10), BOSS(400, BossBar.Color.RED, BossBar.Overlay.NOTCHED_20);
        /** Ticks after the last hit. */
        final int lasts;
        final BossBar.Color color;
        final BossBar.Overlay overlay;
        Rank(int lasts, BossBar.Color color, BossBar.Overlay overlay) { this.lasts = lasts; this.color = color; this.overlay = overlay; }
    }
    private static final class View {
        final LivingEntity mob;
        final Rank rank;
        final BossBar bar;
        int left;
        View(LivingEntity mob, Rank rank, BossBar bar) { this.mob = mob; this.rank = rank; this.bar = bar; this.left = rank.lasts; }
    }
    private record Pinned(LivingEntity mob, BossBar bar, Predicate<Player> viewers, Set<Player> shown) {}

    private final CustomRPG plugin;
    private final MobManager mobs;
    private final Map<UUID, View> views = new HashMap<>();
    private final Map<UUID, Pinned> pinned = new LinkedHashMap<>();
    private BukkitTask task;

    public BossBarManager(CustomRPG plugin, MobManager mobs) { this.plugin = plugin; this.mobs = mobs; }
    public void start() { task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::update, BEAT, BEAT); }
    public void shutdown() {
        if (task != null) task.cancel();
        views.forEach((id, view) -> hide(plugin.getServer().getPlayer(id), view.bar));
        views.clear();
        List.copyOf(pinned.values()).forEach(pin -> unpin(pin.mob));
    }

    /**
     * A bar that stays until {@link #unpin} or until the creature is gone. Only its progress is kept up to date, so the
     * caller may change name, colour and notches of the returned bar whenever a fight calls for it.
     */
    public BossBar pin(LivingEntity mob, Predicate<Player> viewers) {
        unpin(mob);
        var bar = BossBar.bossBar(name(mob), progress(mob), Rank.BOSS.color, BossBar.Overlay.PROGRESS);
        pinned.put(mob.getUniqueId(), new Pinned(mob, bar, viewers, new HashSet<>()));
        return bar;
    }
    public void unpin(LivingEntity mob) {
        Pinned pin = pinned.remove(mob.getUniqueId());
        if (pin != null) pin.shown.forEach(player -> hide(player, pin.bar));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity mob) || mob instanceof Player || pinned.containsKey(mob.getUniqueId()) || !listed(mob)) return;
        Player player = CombatBalance.playerSource(event.getDamager());
        if (player == null && event.getDamageSource() != null) player = CombatBalance.playerSource(event.getDamageSource().getCausingEntity());
        if (player != null) show(player, mob);
    }
    /** Bosses of the story have a bar of their own, and their targets and props are no monsters at all. */
    private boolean listed(LivingEntity mob) {
        var kind = mobs.getMobData(mobs.getCustomMobKey(mob));
        return kind != null ? !kind.is("fight") : BalanceCombatListener.hostile(mob) && CrownTags.owner(mob).isEmpty();
    }
    private void show(Player player, LivingEntity mob) {
        Rank rank = switch (mobs.getMobTier(mob)) { case "ELITE" -> Rank.ELITE; case "BOSS" -> Rank.BOSS; default -> Rank.NORMAL; };
        View before = views.get(player.getUniqueId());
        if (before != null && before.mob.equals(mob)) { before.left = rank.lasts; return; }
        // A rat that gets in the way must not push the elite off the screen.
        if (before != null && before.rank.compareTo(rank) > 0) return;
        if (before != null) hide(player, before.bar);
        View view = new View(mob, rank, BossBar.bossBar(title(mob), progress(mob), rank.color, rank.overlay));
        views.put(player.getUniqueId(), view);
        player.showBossBar(view.bar);
    }

    private void update() {
        views.entrySet().removeIf(entry -> {
            Player player = plugin.getServer().getPlayer(entry.getKey());
            View view = entry.getValue();
            view.left = view.mob.isValid() ? view.left - BEAT : Math.min(view.left, FAREWELL) - BEAT;
            if (player == null || view.left <= 0 || pinned.containsKey(view.mob.getUniqueId()) || !player.getWorld().equals(view.mob.getWorld())) {
                hide(player, view.bar);
                return true;
            }
            view.bar.name(title(view.mob)).progress(progress(view.mob));
            return false;
        });
        for (Pinned pin : List.copyOf(pinned.values())) {
            if (!pin.mob.isValid()) { unpin(pin.mob); continue; }
            pin.bar.progress(progress(pin.mob));
            pin.shown.removeIf(player -> !player.isOnline());
            for (Player player : plugin.getServer().getOnlinePlayers()) {
                boolean watching = player.getWorld().equals(pin.mob.getWorld()) && pin.viewers.test(player);
                if (watching && pin.shown.add(player)) player.showBossBar(pin.bar);
                else if (!watching && pin.shown.remove(player)) hide(player, pin.bar);
            }
        }
    }
    private static void hide(Player player, BossBar bar) { if (player != null) player.hideBossBar(bar); }

    private Component name(LivingEntity mob) {
        var kind = mobs.getMobData(mobs.getCustomMobKey(mob));
        return kind != null ? MobBody.name(kind, mobs.getMobLevel(mob))
                : Component.text("[Lv." + plugin.getBalanceCombatListener().level(mob) + "] ", NamedTextColor.GRAY).append(mob.name().colorIfAbsent(NamedTextColor.WHITE));
    }
    private Component title(LivingEntity mob) {
        return name(mob).append(Component.text("　" + Math.round(health(mob)) + " / " + Math.round(MobManager.getVirtualMaxHP(mob)), NamedTextColor.GRAY));
    }
    private static double health(LivingEntity mob) { return mob.isValid() ? MobManager.getVirtualCurrentHP(mob) : 0; }
    private static float progress(LivingEntity mob) { return (float) Math.clamp(health(mob) / Math.max(.01, MobManager.getVirtualMaxHP(mob)), 0, 1); }
}
