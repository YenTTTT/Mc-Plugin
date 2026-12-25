package com.customrpg.talents.runtime;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.talents.*;
import com.customrpg.utils.Faults;
import com.customrpg.vfx.VisualStage;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.function.*;

/** One clock, one event hub and one set of shared services for all talent branches. */
public final class TalentRuntimes implements Listener {
    private static final NamespacedKey SHIELD = new NamespacedKey("customrpg", "talent_shield");
    private static final int MAX_REACTIONS = 2048, MANA_PER_HIT = 2, MANA_GATE = 8;
    private final CustomRPG plugin;
    private final Supplier<VisualStage> stage;
    private final Targeting targeting;
    private final Controls controls;
    private final Shields shields;
    private final Summons summons;
    private final Stealth stealth;
    private final Taunts taunts;
    private final Physique physique;
    private final LentFlight flight;
    private final Nights nights;
    private final Fallen fallen;
    private final Map<TalentBranch, TalentRuntime> runtimes = new EnumMap<>(TalentBranch.class);
    /** The branches, and after them the skills that belong to no tree. All of them live by the same clock and events. */
    private final List<TalentRuntime> everyone = new ArrayList<>();
    private final List<Runnable> reactions = new ArrayList<>();
    private final Set<UUID> moving = new HashSet<>();
    private final Map<UUID, Long> nextMana = new HashMap<>();
    private final Map<UUID, Boolean> usable = new HashMap<>();
    private final Faults faults = new Faults();
    private Consumer<Player> deeds = player -> {};
    private BiConsumer<Player, TalentRuntime> skills = (player, runtime) -> {};
    private BukkitTask task;
    private long now;

    public TalentRuntimes(CustomRPG plugin, Function<TalentRuntimes, List<? extends TalentRuntime>> series) {
        this(plugin, plugin::getVfxService, series, null, null);
    }
    /** Tests pass their own stage, shield access and creature factory. */
    public TalentRuntimes(CustomRPG plugin, Supplier<VisualStage> stage, Function<TalentRuntimes, List<? extends TalentRuntime>> series, Shields.Access absorption, Summons.Bodies bodies) {
        this.plugin = plugin; this.stage = stage; summons = new Summons(this, bodies); stealth = new Stealth(this);
        targeting = new Targeting(plugin); controls = new Controls(plugin); taunts = new Taunts(controls);
        physique = new Physique(plugin.getServer()); flight = new LentFlight(plugin, System::currentTimeMillis); nights = new Nights(plugin.getServer()); fallen = new Fallen(this);
        shields = new Shields(absorption != null ? absorption : new Shields.Access() {
            public double amount(Player player) { return player.getAbsorptionAmount(); }
            public void amount(Player player, double value) { player.setAbsorptionAmount(value); }
            public void capacity(Player player, double own) {
                var attribute = player.getAttribute(Attribute.MAX_ABSORPTION);
                if (attribute == null) return;
                attribute.removeModifier(SHIELD);
                if (own > 0) attribute.addTransientModifier(new AttributeModifier(SHIELD, own, AttributeModifier.Operation.ADD_NUMBER));
            }
        });
        for (TalentRuntime runtime : series.apply(this)) {
            if (runtimes.put(runtime.branch(), runtime) != null) throw new IllegalStateException("Two runtimes for " + runtime.branch());
            everyone.add(runtime);
        }
    }
    public void start() {
        if (task != null) return;
        for (var world : plugin.getServer().getWorlds()) for (Entity entity : world.getEntities()) { Controls.repair(entity); summons.sweep(entity); }
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getPluginManager().registerEvents(summons, plugin);
        for (Listener service : List.of(stealth, flight, fallen)) plugin.getServer().getPluginManager().registerEvents(service, plugin);
        flight.start();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }
    public void shutdown() { if (task != null) { task.cancel(); task = null; } clear(); flight.shutdown(); }

    public CustomRPG plugin() { return plugin; }
    public Targeting targeting() { return targeting; }
    public Controls controls() { return controls; }
    public Summons summons() { return summons; }
    public Stealth stealth() { return stealth; }
    public Taunts taunts() { return taunts; }
    public Physique physique() { return physique; }
    public LentFlight flight() { return flight; }
    public Nights nights() { return nights; }
    public Fallen fallen() { return fallen; }
    public long now() { return now; }
    /** Null only before the visual service exists. */
    public VisualStage stage() { return stage.get(); }
    public TalentRuntime of(TalentBranch branch) { return runtimes.get(branch); }
    public Collection<TalentRuntime> all() { return Collections.unmodifiableCollection(everyone); }
    /** Adds skills that belong to no tree. Their owner checks cooldown and mana and casts them with {@link #cast(TalentRuntime, Player, Talent, int)}. */
    public <T extends TalentRuntime> T add(T runtime) { everyone.add(runtime); return runtime; }
    public void validate(TalentTree tree) {
        TalentRuntime runtime = runtimes.get(tree.branch());
        if (runtime == null) throw new IllegalArgumentException("插件裡沒有 " + tree.branch().name().toLowerCase(Locale.ROOT) + " 這一系的技能");
        runtime.validate(tree);
    }
    /** Told whenever a player lands an ordinary hit or uses a skill of any kind: of a talent, a race or a weapon. */
    public void deeds(Consumer<Player> listener) { deeds = listener; }
    /** Told whenever a player has used a skill, and to what it belongs. */
    public void skills(BiConsumer<Player, TalentRuntime> listener) { skills = listener; }
    public boolean cast(Player player, Talent talent, int rank) { return cast(runtimes.get(talent.branch()), player, talent, rank); }
    public boolean cast(TalentRuntime runtime, Player player, Talent talent, int rank) {
        if (runtime == null || !usable(runtime, player) || controls.stunned(player)) return false;
        Object hidden = stealth.state(player);
        boolean done = runtime.cast(player, talent, rank);
        if (done) { deeds.accept(player); skills.accept(player, runtime); }
        if (done) for (TalentRuntime other : everyone) guarded(other, () -> other.casted(player, talent));
        // A skill that hides its caster keeps them hidden; any other use gives them away.
        if (done && hidden != null && hidden == stealth.state(player)) stealth.reveal(player);
        return done;
    }
    /** A second press of a skill whose first use is still open. Free, and allowed while it cools down. */
    public boolean again(Player player, Talent talent) { return again(runtimes.get(talent.branch()), player, talent); }
    public boolean again(TalentRuntime runtime, Player player, Talent talent) {
        boolean done = runtime != null && usable(runtime, player) && !controls.stunned(player) && runtime.again(player, talent);
        if (done) deeds.accept(player);
        return done;
    }
    public boolean open(Player player, Talent talent) { TalentRuntime runtime = runtimes.get(talent.branch()); return runtime != null && runtime.open(player, talent); }
    /** Alive, playing, and outside towns. Asked often, so the answer is kept for the rest of the tick. */
    public boolean usable(Player player) {
        return usable.computeIfAbsent(player.getUniqueId(), id -> targeting.fighting(player) && !targeting.protectedAt(player.getLocation()));
    }
    /** The same for the skills of one runtime, which may allow towns. */
    boolean usable(TalentRuntime runtime, Player player) { return runtime.inTowns() ? targeting.fighting(player) : usable(player); }
    public List<String> gauges(Player player) {
        List<String> result = new ArrayList<>();
        for (TalentRuntime runtime : everyone) { String gauge = runtime.gauge(player); if (gauge != null) result.add(gauge); }
        return result;
    }
    public TalentRuntime.Preview preview(TalentBranch branch, String skill, long seed) {
        TalentRuntime runtime = runtimes.get(branch);
        return runtime == null ? null : runtime.preview(skill, seed);
    }

    // ---- shields

    /** Absorption worth a share of the target's health. One skill never stacks with itself, and all shields together stop at 40%. */
    public double shield(Player source, Player target, String skill, double fraction, int ticks) {
        double max = target.getMaxHealth(), room = max * .4 - shields.total(target) + shields.left(target, source.getUniqueId(), skill);
        double amount = Math.min(max * Math.clamp(fraction * factor(runtime -> runtime.shielding(target)), 0, .3), room);
        if (amount <= 0 || ticks <= 0) return 0;
        shields.grant(target, source.getUniqueId(), skill, amount, now + Math.round(ticks * factor(runtime -> runtime.lasting(target))));
        return amount;
    }
    /** Adds to what is left of a shield instead of replacing it, up to a full share. A shield that is larger already stays as it is. */
    public double refill(Player source, Player target, String skill, double fraction, double full, int ticks) {
        double max = target.getMaxHealth(), left = shields.left(target, source.getUniqueId(), skill), factor = factor(runtime -> runtime.shielding(target));
        double room = max * .4 - shields.total(target) + left;
        double amount = Math.min(Math.max(left, Math.min(left + max * fraction * factor, max * Math.clamp(full * factor, 0, .3))), room);
        if (amount <= 0 || ticks <= 0) return 0;
        shields.grant(target, source.getUniqueId(), skill, amount, now + Math.round(ticks * factor(runtime -> runtime.lasting(target))));
        return amount;
    }
    private double factor(ToDoubleFunction<TalentRuntime> of) {
        double product = 1;
        for (TalentRuntime runtime : everyone) product *= of.applyAsDouble(runtime);
        return product;
    }
    /** How much more others get from this player's healing. */
    double helping(Player source) { return factor(runtime -> runtime.helping(source)); }
    /** How much faster than usual this player swings. */
    public double haste(Player player) { return factor(runtime -> runtime.haste(player)); }
    /** What a skill costs now and how long it cools down, as a share of what its file says. */
    public double cooling(Player player, Talent talent) { return factor(runtime -> runtime.cooling(player, talent)); }
    public double price(Player player, Talent talent) { return factor(runtime -> runtime.price(player, talent)); }
    /** The keys 1 to 4 while a branch has taken them over, otherwise null. */
    public List<TalentRuntime.Key> keys(Player player) {
        for (TalentRuntime runtime : everyone) { var keys = runtime.keys(player); if (keys != null) return keys; }
        return null;
    }
    public boolean press(Player player, int key) {
        if (!usable(player) || controls.stunned(player)) return false;
        for (TalentRuntime runtime : everyone) {
            var keys = runtime.keys(player);
            if (keys == null) continue;
            boolean done = key < keys.size() && runtime.press(player, key);
            if (done) deeds.accept(player);
            return done;
        }
        return false;
    }
    /** Whether a monster misses this player: it is running for its life, or a skill or a garment hides them. */
    public boolean overlooked(LivingEntity monster, Player prey) { return taunts.scared(monster) || all().stream().anyMatch(runtime -> runtime.overlooked(monster, prey)); }
    public double shieldLeft(Player source, Player target, String skill) { return shields.left(target, source.getUniqueId(), skill); }

    // ---- movement

    /** Moves a player without ending their own skills. Enemies' teleports and commands still do. */
    public boolean move(Player player, Location to) {
        boolean added = moving.add(player.getUniqueId());
        try {
            boolean moved = player.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN);
            if (moved) player.setFallDistance(0);
            return moved;
        } finally { if (added) moving.remove(player.getUniqueId()); }
    }
    public boolean moving(Player player) { return moving.contains(player.getUniqueId()); }
    /** Whether a teleport takes a player away from what they are doing. The game also calls it one when somebody gets out of a saddle or a bed. */
    public boolean leaving(PlayerTeleportEvent event) {
        return !moving(event.getPlayer()) && event.getCause() != PlayerTeleportEvent.TeleportCause.DISMOUNT && event.getCause() != PlayerTeleportEvent.TeleportCause.EXIT_BED;
    }

    // ---- life cycle

    public void cancel(Player player) {
        for (TalentRuntime runtime : everyone) guarded(runtime, () -> runtime.cancel(player));
        shields.owner(player.getUniqueId()); summons.cancel(player); stealth.reveal(player); physique.giveBack(player); nights.restore(player);
        if (stage() != null) stage().cancel(player);
        usable.remove(player.getUniqueId());
    }
    private void leave(Player player) { cancel(player); shields.target(player.getUniqueId()); forget(player); nextMana.remove(player.getUniqueId()); }
    private void forget(LivingEntity target) { controls.forget(target); for (TalentRuntime runtime : everyone) runtime.forget(target); }
    public void clear() {
        for (TalentRuntime runtime : everyone) guarded(runtime, runtime::clear);
        reactions.clear(); controls.clear(); shields.clear(); summons.clear(); stealth.clear(); taunts.clear(); physique.clear(); nights.clear(); fallen.clear();
        moving.clear(); nextMana.clear(); usable.clear();
    }
    public void tick() {
        now++; usable.clear();
        guarded("控制效果", () -> controls.tick(now)); guarded("護盾", () -> shields.tick(now));
        guarded("召喚物", () -> summons.tick(now)); guarded("隱身", () -> stealth.tick(now)); guarded("挑釁", () -> taunts.tick(now));
        guarded("天色", () -> nights.tick(now)); guarded("復活", () -> fallen.tick(now)); guarded("體型", () -> physique.tick(now));
        if (!reactions.isEmpty()) {
            List<Runnable> due = List.copyOf(reactions);
            reactions.clear();
            for (Runnable reaction : due) guarded("連帶觸發", reaction);
        }
        for (TalentRuntime runtime : everyone) guarded(runtime, () -> runtime.tick(now));
        if (now % 1200 == 0 && plugin.getTalentSkillManager() != null) plugin.getTalentSkillManager().prune();
    }
    /** One broken branch must not stop the others. */
    private void guarded(TalentRuntime runtime, Runnable action) { guarded(runtime.name(), action); }
    private void guarded(String name, Runnable action) {
        try { action.run(); }
        catch (RuntimeException error) { faults.report(plugin.getLogger(), "技能的「" + name + "」這一塊出錯，其他的照常", error); }
    }
    /** Reactions wait for the next tick, so a hit can never recurse into the event that caused it. */
    private void react(Consumer<TalentRuntime> action) {
        if (reactions.size() < MAX_REACTIONS) reactions.add(() -> { for (TalentRuntime runtime : everyone) guarded(runtime, () -> action.accept(runtime)); });
    }

    // ---- combat, called by BalanceCombatListener

    public void basicHit(Player source, LivingEntity target, double damage) {
        deeds.accept(source);
        if (nextMana.getOrDefault(source.getUniqueId(), 0L) <= now && plugin.getManaManager() != null) {
            nextMana.put(source.getUniqueId(), now + MANA_GATE);
            plugin.getManaManager().restoreMana(source, MANA_PER_HIT);
        }
        react(runtime -> { if (usable(source) && !target.isDead()) runtime.basicHit(source, target, damage); });
        reactions.add(() -> stealth.reveal(source));
    }
    public void hurt(Player victim, LivingEntity attacker, double damage) { stealth.reveal(victim); react(runtime -> { if (usable(victim)) runtime.hurt(victim, attacker, damage); }); }
    public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        for (TalentRuntime runtime : everyone) guarded(runtime, () -> runtime.mitigate(event, victim, attacker, baseline));
    }
    public boolean lastStand(EntityDamageEvent event, Player victim) {
        for (TalentRuntime runtime : everyone) if (runtime.lastStand(event, victim)) return true;
        return false;
    }
    public void share(EntityDamageEvent event, Player victim, LivingEntity attacker) {
        for (TalentRuntime runtime : everyone) guarded(runtime, () -> runtime.share(event, victim, attacker));
    }

    // ---- events

    /** Enemies look past whoever a skill or a garment hides from them. Whoever was struck still knows, unless it is too frightened. */
    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        boolean noticed = event.getReason() == EntityTargetEvent.TargetReason.CLOSEST_PLAYER || event.getReason() == EntityTargetEvent.TargetReason.CLOSEST_ENTITY;
        if (event.getTarget() != null && taunts.scared(event.getEntity())) event.setCancelled(true);
        else if (noticed && event.getEntity() instanceof LivingEntity monster && event.getTarget() instanceof Player prey && overlooked(monster, prey)) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBow(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player player && event.getProjectile() instanceof Projectile shot && usable(player))
            for (TalentRuntime runtime : everyone) guarded(runtime, () -> runtime.shot(player, shot));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onThrow(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof Trident shot && shot.getShooter() instanceof Player player && usable(player))
            for (TalentRuntime runtime : everyone) guarded(runtime, () -> runtime.shot(player, shot));
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() == PlayerAnimationType.ARM_SWING && usable(event.getPlayer())) for (TalentRuntime runtime : everyone) guarded(runtime, () -> runtime.swung(event.getPlayer()));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCrouch(PlayerToggleSneakEvent event) {
        if (event.isSneaking()) fallen.crouched(event.getPlayer());
        if (usable(event.getPlayer())) for (TalentRuntime runtime : everyone) guarded(runtime, () -> runtime.crouched(event.getPlayer(), event.isSneaking()));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim instanceof Player player) { leave(player); fallen.fell(player); return; }
        if (Summons.is(victim)) { forget(victim); return; }
        Player killer = victim.getKiller();
        if (killer == null && victim.getLastDamageCause() instanceof EntityDamageByEntityEvent hit) killer = CombatBalance.playerSource(hit.getDamager());
        Player source = killer;
        if (source != null) react(runtime -> { if (usable(source)) runtime.killed(source, victim); });
        if (reactions.size() < MAX_REACTIONS) reactions.add(() -> forget(victim)); else forget(victim);
    }
    /** Unloading, despawning and removal by other plugins. Death is handled above, after its reactions. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onRemove(EntityRemoveEvent event) {
        if (event.getEntity() instanceof LivingEntity target && !(target instanceof Player) && event.getCause() != EntityRemoveEvent.Cause.DEATH) forget(target);
    }
    @EventHandler public void onLoad(EntitiesLoadEvent event) { event.getEntities().forEach(entity -> { Controls.repair(entity); summons.sweep(entity); }); }
    @EventHandler public void onQuit(PlayerQuitEvent event) { leave(event.getPlayer()); fallen.leave(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) { if (leaving(event)) { cancel(event.getPlayer()); controls.cleanse(event.getPlayer()); } }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMode(PlayerGameModeChangeEvent event) { cancel(event.getPlayer()); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event instanceof PlayerTeleportEvent || !controls.held(event.getPlayer())) return;
        Location from = event.getFrom(), to = event.getTo();
        if (from.getX() == to.getX() && from.getZ() == to.getZ()) return;
        event.setTo(new Location(from.getWorld(), from.getX(), to.getY(), from.getZ(), to.getYaw(), to.getPitch()));
    }
}
