package com.customrpg.crown.boss;

import com.customrpg.CustomRPG;
import com.customrpg.balance.BalanceCombatListener;
import com.customrpg.balance.CombatBalance;
import com.customrpg.crown.*;
import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.utils.Explain;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.*;

/** The eight bosses of the story: arenas, entrances, fights and spoils. */
public final class BossService implements CrownPart, Listener {
    private static final String FILE = "crown/bosses.yml";
    private static final double BESIDE = 6;
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final Cast cast;
    private final Map<String, Lair> lairs = new LinkedHashMap<>();
    private Map<String, BossPlan> plans = Map.of();
    private Spoils spoils;

    public BossService(CustomRPG plugin, CrownModule crown) { this(plugin, crown, new ServerCast(plugin)); }
    BossService(CustomRPG plugin, CrownModule crown, Cast cast) { this.plugin = plugin; this.crown = crown; this.cast = cast; }

    // ---- life

    @Override public void start() {
        read(crown.world().read(FILE));
        spoils = new Spoils(plugin, crown.progress(), crown.data(), id -> plans.containsKey(id) ? plans.get(id).loot() : null);
        open(crown.world().world());
        var events = plugin.getServer().getPluginManager();
        events.registerEvents(this, plugin);
        events.registerEvents(spoils, plugin);
        crown.command().add("boss", "boss <代號> [start|stop|1~99]", this::command, this::complete);
    }
    void read(ConfigurationSection file) {
        List<String> errors = new ArrayList<>();
        plans = BossPlan.read(file, errors);
        errors.forEach(error -> plugin.getLogger().warning("[Crown] " + error));
    }
    private void open(World world) {
        lairs.clear();
        for (CrownData.Boss boss : crown.data().bosses().values()) {
            BossPlan plan = plans.get(boss.id());
            if (plan == null || !Fights.known(boss.id())) continue;
            try { lairs.put(boss.id(), new Lair(plugin, crown.progress(), boss, plan, arena(world, boss, plan), step(boss.id()), Fights::make, cast, spoils)); }
            catch (IllegalArgumentException broken) { plugin.getLogger().warning("[Crown] " + FILE + " 的 bosses." + boss.id() + "：" + Explain.why(broken)); }
        }
    }
    static BossArena arena(World world, CrownData.Boss boss, BossPlan plan) {
        Location middle = boss.at().in(world);
        if (plan.center() != null) { middle.setX(plan.center()[0]); middle.setZ(plan.center()[1]); }
        return new BossArena(middle, plan.radius() > 0 ? plan.radius() : boss.radius());
    }
    private int step(String boss) {
        return crown.data().steps().stream().filter(step -> step.boss().equals(boss)).mapToInt(CrownData.Step::number).findFirst().orElse(1);
    }
    /** While somebody is in a scene of the main quest beside its bed, a boss goes on sleeping, unless somebody there has come for it. */
    private boolean played(Lair lair) {
        Location bed = lair.boss().at().in(crown.world().world());
        double near = plans.get(lair.boss().id()).wake() + BESIDE;
        var there = bed.getWorld().getPlayers().stream().filter(player -> player.getLocation().distance(bed) < near).toList();
        int step = step(lair.boss().id());
        return there.stream().noneMatch(player -> crown.progress().of(player).step() == step) && there.stream().anyMatch(crown.plays()::claims);
    }
    @Override public void second() {
        lairs.values().forEach(lair -> { if (lair.busy() || !played(lair)) lair.second(); });
        spoils.second();
    }
    /** Fights that are running go on with the old numbers. */
    @Override public void reload() {
        read(crown.world().read(FILE));
        if (lairs.values().stream().noneMatch(Lair::busy)) open(crown.world().world());
    }
    @Override public void shutdown() {
        HandlerList.unregisterAll(this);
        if (spoils == null) return;
        HandlerList.unregisterAll(spoils);
        lairs.values().forEach(Lair::reset);
        spoils.shutdown();
        lairs.clear();
    }

    // ---- for others

    /** True while somebody fights a boss there, so that no ordinary monsters are born into it. */
    public boolean busy(String area) { return lairs.values().stream().anyMatch(lair -> lair.busy() && lair.boss().area().equals(area)); }
    /** True when this place lies in an arena where a boss is being fought. Nobody travels in or out of it. */
    public boolean occupied(Location at) { return lairs.values().stream().anyMatch(lair -> lair.busy() && lair.fight().arena.contains(at)); }
    /** @param last whether the boss is in the last of several phases */
    public record Bout(String boss, boolean last) {}
    /** The fight this player stands in, or null. The scene after the last blow no longer counts. */
    public Bout bout(Player player) {
        return lairs.values().stream().map(lair -> lair.bout(player)).filter(Objects::nonNull).findFirst().orElse(null);
    }
    Lair lair(String boss) { return lairs.get(boss); }
    private Lair of(Entity entity) {
        for (Lair lair : lairs.values()) if (lair.busy() && lair.fight().owns(entity)) return lair;
        return null;
    }

    // ---- blows

    /** Runs after the balance model has settled the hit. Only who stands in the arena can hurt anything there. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target)) return;
        Lair lair = of(target);
        if (lair == null || event.getCause() == EntityDamageEvent.DamageCause.KILL) return;
        Fight fight = lair.fight();
        Player source = source(event);
        boolean boss = target.equals(fight.body());
        if (boss && (source == null || fight.taken() <= 0) || source != null && !fight.arena.contains(source.getLocation())) {
            event.setCancelled(true);
            return;
        }
        if (!boss || fight.taken() == 1) return;
        event.setDamage(event.getDamage() * fight.taken());
        BalanceCombatListener.removeNativeArmor(event);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onStruck(EntityDamageEvent event) {
        Player source = event.getEntity() instanceof LivingEntity ? source(event) : null;
        Lair lair = source == null ? null : of(event.getEntity());
        if (lair != null) lair.fight().struck((LivingEntity) event.getEntity(), source, CombatBalance.rpgFinalDamage(event));
    }
    private static Player source(EntityDamageEvent event) {
        Player source = event instanceof EntityDamageByEntityEvent hit ? CombatBalance.playerSource(hit.getDamager()) : null;
        return source != null || event.getDamageSource() == null ? source : CombatBalance.playerSource(event.getDamageSource().getCausingEntity());
    }
    @EventHandler public void onSlain(MobSlainEvent event) {
        Lair lair = of(event.mob());
        if (lair != null && event.mob().equals(lair.fight().body())) lair.slain(event);
    }
    /** After whoever answers for monsters has said to whom the kill belongs. */
    @EventHandler(priority = EventPriority.MONITOR) public void onDeath(EntityDeathEvent event) {
        Lair lair = of(event.getEntity());
        if (lair == null) return;
        if (event.getEntity().equals(lair.fight().body())) lair.died(); else lair.fight().died(event.getEntity());
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { lairs.values().forEach(lair -> lair.forget(event.getPlayer())); }

    // ---- admins

    private void command(CommandSender sender, List<String> words) {
        Lair lair = words.isEmpty() ? null : lairs.get(words.getFirst());
        if (lair == null) {
            sender.sendMessage(Component.text("用法：/crown boss <" + String.join("|", lairs.keySet()) + "> [start|stop|1~99]", NamedTextColor.RED));
            return;
        }
        String name = lair.boss().name();
        // For trying a later phase without fighting the ones before it.
        if (words.size() > 1 && words.get(1).matches("[1-9][0-9]?")) {
            boolean busy = lair.busy() && lair.fight().state() == Fight.State.FIGHT;
            if (busy) lair.fight().health(Integer.parseInt(words.get(1)) / 100.0);
            sender.sendMessage(busy ? Component.text(name + "的血量調到 " + words.get(1) + "%。", NamedTextColor.GREEN) : Component.text(name + "現在沒有在打。", NamedTextColor.RED));
            return;
        }
        switch (words.size() < 2 ? "" : words.get(1)) {
            case "start" -> sender.sendMessage(lair.wake() ? Component.text(name + "站起來了。觀察者和創造模式的人不算數，沒有人在場的話十秒後牠會離開。", NamedTextColor.GREEN)
                    : Component.text(name + "已經在打了，或是那裡沒有空位。", NamedTextColor.RED));
            case "stop" -> { lair.reset(); lair.rested(); sender.sendMessage(Component.text(name + "回去了。", NamedTextColor.GREEN)); }
            default -> sender.sendMessage(Component.text(name + "：" + (lair.busy() ? "正在打，第 " + lair.fight().phase() + " 階段，血量 " + Math.round(lair.fight().health() * 100) + "%，" + lair.fight().fighters().size() + " 人"
                    : lair.rest() > 0 ? "休息中，還要 " + lair.rest() + " 秒" : "等著有人來"), NamedTextColor.GRAY));
        }
    }
    private List<String> complete(List<String> words) { return words.size() <= 1 ? List.copyOf(lairs.keySet()) : words.size() == 2 ? List.of("start", "stop", "50") : List.of(); }
}
