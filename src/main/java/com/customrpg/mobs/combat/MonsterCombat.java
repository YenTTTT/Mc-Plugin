package com.customrpg.mobs.combat;

import com.customrpg.CustomRPG;
import com.customrpg.balance.InitialBalanceModel;
import com.customrpg.talents.runtime.Controls;
import com.customrpg.utils.ControlledSummons;
import com.customrpg.utils.SkillDamageGuard;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.*;

/**
 * How monsters, bosses and events fight: a warning on the ground, then a hit that players could have avoided.
 * Damage is written in k, ordinary hits of that monster; about six ordinary hits of a normal monster of the same level
 * kill a player. The clock decides everything, effects only show it.
 */
public final class MonsterCombat implements Listener {
    private record Wound(UUID source, UUID victim, String kind) {}
    /** A harmful warning on the ground, and the tick at which it strikes. */
    public record Warned(World world, Shape shape, long at) {
        public boolean covers(Player player) {
            Location feet = player.getLocation();
            return world.equals(feet.getWorld()) && Math.abs(feet.getY() - shape.at().y()) <= 3 && shape.covers(feet.getX(), feet.getZ());
        }
    }
    private static final class Dot {
        final LivingEntity source;
        final Player victim;
        final double perSecond;
        int left;
        Dot(LivingEntity source, Player victim, double perSecond, int left) { this.source = source; this.victim = victim; this.perSecond = perSecond; this.left = left; }
    }
    private final CustomRPG plugin;
    private final Supplier<VisualStage> stage;
    private final ToDoubleFunction<LivingEntity> ordinaryHit;
    private final List<Act> acts = new ArrayList<>();
    private final List<Missile> missiles = new ArrayList<>();
    private final Map<Wound, Dot> dots = new LinkedHashMap<>();
    private final List<Warned> warned = new ArrayList<>();
    private Predicate<Player> spared = player -> false;
    private String wounding;
    private boolean thrown;
    private BukkitTask task;
    private long now;

    public MonsterCombat(CustomRPG plugin) {
        this(plugin, plugin::getVfxService, mob -> InitialBalanceModel.mobRawDamage(
                plugin.getBalanceCombatListener().level(mob), plugin.getBalanceCombatListener().role(mob)));
    }
    /** @param ordinaryHit damage of one plain hit, before the victim's defence */
    public MonsterCombat(CustomRPG plugin, Supplier<VisualStage> stage, ToDoubleFunction<LivingEntity> ordinaryHit) {
        this.plugin = plugin;
        this.stage = stage;
        this.ordinaryHit = ordinaryHit;
    }
    public void start() { task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, 1); }
    public void shutdown() {
        if (task != null) { task.cancel(); task = null; }
        clear();
    }
    public void clear() {
        List.copyOf(acts).forEach(Act::stop);
        acts.clear();
        missiles.forEach(Missile::finish);
        missiles.clear();
        dots.clear(); warned.clear();
    }
    public long now() { return now; }
    public void tick() {
        now++;
        for (Act act : List.copyOf(acts)) guard(() -> act.tick(now), act::stop);
        acts.removeIf(act -> !act.running());
        for (Missile missile : List.copyOf(missiles)) { thrown = true; try { guard(missile::tick, missile::finish); } finally { thrown = false; } }
        warned.removeIf(warning -> warning.at + 2 < now);
        missiles.removeIf(Missile::finished);
        if (now % 20 == 0) bleed();
    }
    /** What flies right now. */
    public List<Missile> missiles() { return missiles.stream().filter(missile -> !missile.finished()).toList(); }
    /** Every missile that is at such a place right now is stopped there. */
    public void stopMissiles(java.util.function.Predicate<Location> where) { for (Missile missile : missiles) if (!missile.finished() && where.test(missile.at())) missile.finish(); }
    /** One broken ability must not stop the others. */
    private void guard(Runnable action, Runnable giveUp) {
        try { action.run(); }
        catch (RuntimeException error) {
            giveUp.run();
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "怪物或首領的一招出錯，先收掉這一招", error);
        }
    }
    private void bleed() {
        for (var entry : List.copyOf(dots.entrySet())) {
            Dot dot = entry.getValue();
            if (!fair(dot.victim) || dot.source.isDead() || !dot.source.isValid()) { dots.remove(entry.getKey()); continue; }
            dot.left -= 20;
            if (dot.left <= 0) dots.remove(entry.getKey());
            wounding = entry.getKey().kind;
            try { strike(dot.source, dot.victim, dot.perSecond); }
            finally { wounding = null; }
        }
    }
    /** While a blow falls: the kind of wound it comes from, or null when it is a direct one. */
    public String wounding() { return wounding; }
    /** While a blow falls: whether it comes from something thrown. */
    public boolean thrown() { return thrown; }
    /** Warnings that have not struck yet, or only just. */
    public List<Warned> warnings() { return warned; }

    // ---- time

    /** Something this monster does. It ends when the monster dies, unloads or, unless steadfast, is stunned. */
    public Act act(LivingEntity source) {
        return add(new Act(() -> source.isValid() && !source.isDead(), () -> controls().stunned(source), now));
    }
    /** Something a place does, for as long as the condition holds. */
    public Act scene(BooleanSupplier alive) { return add(new Act(alive, () -> false, now)); }
    private Act add(Act act) { acts.add(act); return act; }

    // ---- people

    /** Some people are left alone for a while, for example those who are in the middle of a talk. */
    public void spare(Predicate<Player> who) { spared = who; }
    public boolean spares(Player player) { return spared.test(player); }
    /** Somebody who may be attacked: alive, playing, not left alone and not inside a town. */
    public boolean fair(Player player) {
        return player.isOnline() && !player.isDead() && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE)
                && !sheltered(player.getLocation()) && !spares(player);
    }
    public boolean sheltered(Location at) { return plugin.getWorldZoneManager() != null && plugin.getWorldZoneManager().isSafeZone(at); }
    /** Fair players around a point, the nearest first. */
    public List<Player> players(Location at, double radius) {
        List<Player> result = new ArrayList<>();
        for (Player player : at.getWorld().getNearbyPlayers(at, radius)) if (player.getLocation().distanceSquared(at) <= radius * radius && fair(player)) result.add(player);
        result.sort(Comparator.comparingDouble(p -> p.getLocation().distanceSquared(at)));
        return result;
    }
    /** Everybody standing on a shape, at most three blocks above or below its ground. */
    public List<Player> standing(World world, Shape shape) { return standing(world, shape, 3); }
    public List<Player> standing(World world, Shape shape, double height) {
        V at = shape.at();
        List<Player> result = new ArrayList<>();
        for (Player player : world.getNearbyPlayers(new Location(world, at.x(), at.y(), at.z()), shape.reach() + 1, height + 2)) {
            Location feet = player.getLocation();
            if (Math.abs(feet.getY() - at.y()) <= height && shape.covers(feet.getX(), feet.getZ()) && fair(player)) result.add(player);
        }
        return result;
    }
    /** Whom a monster is after, or the nearest player it can see and does not look past. Null when there is nobody. */
    public Player target(LivingEntity source, double range) {
        Player prey = prey(source, range);
        if (prey != null) return prey;
        for (Player player : players(source.getLocation(), range)) if (sees(source, player) && !plugin.getTalentRuntimes().overlooked(source, player)) return player;
        return null;
    }
    /** Whom a monster is after, as long as they may be attacked and are near enough. */
    public Player prey(LivingEntity source, double range) {
        return source instanceof Mob mob && mob.getTarget() instanceof Player player && player.getWorld().equals(source.getWorld()) && fair(player)
                && player.getLocation().distanceSquared(source.getLocation()) <= range * range ? player : null;
    }
    public boolean sees(LivingEntity source, Player player) {
        return !plugin.getTalentRuntimes().stealth().hidden(player) && source.hasLineOfSight(player);
    }

    // ---- harm

    /** One hit worth k ordinary hits, before the victim's defence. Knockback and shields work as usual. */
    public void strike(LivingEntity source, Player victim, double k) { if (!source.isDead()) hit(source, victim, k); }
    /** The last thing a monster does, after its death. Everything else ends with it. */
    public void strikeOnceMore(LivingEntity source, Player victim, double k) { hit(source, victim, k); }
    private void hit(LivingEntity source, Player victim, double k) {
        double amount = ordinaryHit.applyAsDouble(source) * k;
        if (amount > 0 && Double.isFinite(amount) && fair(victim)) SkillDamageGuard.monster(victim, amount, source);
    }
    /** Strikes everybody on a shape, and does something more to each of them. */
    public int strikeAll(LivingEntity source, Shape shape, double k, Consumer<Player> also) {
        List<Player> victims = standing(source.getWorld(), shape);
        for (Player victim : victims) { strike(source, victim, k); also.accept(victim); }
        return victims.size();
    }
    /** Damage over time worth k in all. The same kind from the same monster starts over instead of adding up. */
    public void wound(LivingEntity source, Player victim, String kind, double k, int ticks) {
        int seconds = Math.max(1, ticks / 20);
        dots.put(new Wound(source.getUniqueId(), victim.getUniqueId(), kind), new Dot(source, victim, k / seconds, seconds * 20));
    }
    /** Burning that does its own damage, in place of vanilla fire. */
    public void burn(LivingEntity source, Player victim, double k, int ticks) {
        if (victim.isInWater()) return;
        wound(source, victim, "burn", k, ticks);
        stage().show(source.getUniqueId(), "burn", victim.getLocation(), new Vector(0, 0, 1), new Flames(follow(victim, ticks), ticks), 0, VisualStage.STATUS);
    }
    public boolean slow(Player victim, double percent, int ticks) { return fair(victim) && controls().slow(null, victim, percent, ticks); }
    public boolean root(Player victim, int ticks) { return fair(victim) && controls().root(null, victim, ticks); }
    public boolean stun(Player victim, int ticks) { return fair(victim) && controls().stun(null, victim, ticks); }
    public boolean weaken(Player victim, double percent, int ticks) { return fair(victim) && controls().weaken(null, victim, percent, ticks); }
    /** Throws a player away from a point; a negative strength pulls. */
    public void shove(Player victim, Location from, double strength, double lift) {
        if (!fair(victim)) return;
        Vector away = victim.getLocation().toVector().subtract(from.toVector()).setY(0);
        if (away.lengthSquared() < 1e-4) away = new Vector(0, 0, 1);
        controls().push(victim, away.normalize().multiply(strength).setY(lift));
    }

    // ---- movement

    /**
     * Throws a monster along the ground. Everybody it runs into is reported once; it stops at walls and edges.
     * Nothing else may move the monster during that time.
     */
    public Act charge(LivingEntity source, Vector direction, double distance, int ticks, double width, Consumer<Player> touched, Runnable arrived) {
        Vector step = direction.clone().setY(0).normalize().multiply(distance / ticks);
        Set<UUID> met = new HashSet<>();
        Act act = act(source);
        return act.every(1, 1, ticks, i -> {
            Location at = source.getLocation();
            double free = reach(at.clone().add(0, .6, 0), step, step.length() + .4);
            Location next = plugin.getTalentRuntimes().targeting().ground(at.clone().add(step), 1, 2);
            if (free < step.length() || next == null || sheltered(next)) {
                source.setVelocity(new Vector());
                arrived.run();
                act.stop();
                return;
            }
            source.setVelocity(step.clone().setY(next.getY() > at.getY() + .3 ? .42 : Math.min(0, source.getVelocity().getY())));
            for (Player player : players(at, width + 2.5)) {
                Location feet = player.getLocation();
                if (Math.hypot(feet.getX() - at.getX(), feet.getZ() - at.getZ()) <= width + .4 && Math.abs(feet.getY() - at.getY()) < 2.2
                        && met.add(player.getUniqueId())) touched.accept(player);
            }
            if (i == ticks - 1) arrived.run();
        });
    }
    /** Flies in an arc and lands after the given ticks. */
    public Act leap(LivingEntity source, Location to, int ticks, Runnable landed) {
        if (ticks < 4) throw new IllegalArgumentException("跳躍至少要 4 刻，現在是 " + ticks);
        Vector way = to.toVector().subtract(source.getLocation().toVector()).multiply(1.0 / ticks);
        // Against gravity of .08 a tick; the flight is steered sideways, so only the height is an estimate.
        source.setVelocity(way.clone().setY(way.getY() + .04 * ticks));
        return act(source).every(2, 1, ticks - 1, i -> {
            if (i < ticks - 2) { source.setVelocity(way.clone().setY(source.getVelocity().getY())); return; }
            source.setVelocity(new Vector());
            source.setFallDistance(0);
            landed.run();
        });
    }
    public Missile launch(Location from, Vector velocity) {
        Missile missile = new Missile(this, from, velocity);
        missiles.add(missile);
        return missile;
    }
    /** How far something gets along a direction before a wall stops it. */
    public double reach(Location from, Vector direction, double range) { return plugin.getTalentRuntimes().targeting().reach(from, direction, range); }
    /** The floor at or near a point, or the point itself where there is none. */
    public Location floor(Location at) {
        Location ground = plugin.getTalentRuntimes().targeting().ground(at, 2, 5);
        return ground == null ? at.clone() : ground;
    }

    // ---- showing it

    public VisualStage stage() { return stage.get(); }
    /** Draws where an attack will land. Strike after the same number of ticks, with the same shape. */
    public void warn(LivingEntity source, Shape shape, int ticks, Theme theme) { warn(source.getUniqueId(), source.getWorld(), shape, ticks, theme, Danger.Tone.HARM); }
    public void warn(UUID owner, World world, Shape shape, int ticks, Theme theme, Danger.Tone tone) {
        if (tone == Danger.Tone.HARM) warned.add(new Warned(world, shape, now + ticks));
        V at = Danger.origin(shape);
        DoubleBinaryOperator heights = (x, z) -> {
            Location ground = plugin.getTalentRuntimes().targeting().ground(new Location(world, x, at.y(), z), 2, 3);
            return ground == null ? at.y() : ground.getY();
        };
        stage().show(owner, "danger", new Location(world, at.x(), at.y(), at.z()), new Vector(shape.direction().x(), 0, shape.direction().z()),
                new Danger(shape, ticks, theme, tone, heights), 0, VisualStage.ULTIMATE);
    }
    public UUID show(LivingEntity source, String id, Location at, Vector direction, VfxRuntime.Effect effect) {
        return stage().show(source.getUniqueId(), id, at, direction, effect, 0, VisualStage.SKILL);
    }
    /** An anchor that moves with a body for some time. */
    public Anchor follow(LivingEntity body, int ticks) {
        Anchor anchor = new Anchor(VisualStage.v(body.getLocation()));
        scene(() -> body.isValid() && !body.isDead()).every(1, 1, ticks, i -> anchor.move(VisualStage.v(body.getLocation()))).onEnd(done -> anchor.end());
        return anchor;
    }
    private Controls controls() { return plugin.getTalentRuntimes().controls(); }

    /** Small flames that climb a burning body. */
    private static final class Flames extends TrackedEffect {
        Flames(Anchor anchor, int ticks) { super(anchor, ticks + 8, 8); }
        @Override protected void draw(int age, double closing, VfxRuntime.Canvas canvas) {
            for (int i = 0; i < 3; i++) {
                int turn = age + i * 7;
                double t = turn % 20 / 20.0, size = .34 * Math.sin(Math.PI * t) * (1 - closing);
                if (size < .04) continue;
                V at = VfxMath.polar(.32, i * 2.1 + turn / 20 * 1.7, .2 + t * 1.3);
                canvas.model(i, VfxRuntime.Look.block(i == 1 ? "magma_block" : "shroomlight"), at, size, VfxMath.Quat.axis(V.UP, age * .2 + i));
            }
            if (age % 4 == 0 && closing == 0) canvas.point(VfxRuntime.Layer.BODY, VfxRuntime.Paint.of(VfxRuntime.ParticleKind.SMALL_FLAME), new V(0, 1, 0));
        }
    }

    /** Bites and arrows obey the same rule as abilities. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onBite(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim) || !spares(victim)) return;
        Entity by = event.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Entity shooter ? shooter : event.getDamager();
        if (by instanceof Mob && !ControlledSummons.is(by) && !(by instanceof Tameable pet && pet.isTamed())) event.setCancelled(true);
    }
    private void forget(UUID id) { dots.keySet().removeIf(wound -> wound.victim.equals(id) || wound.source.equals(id)); }
    @EventHandler public void onRemove(EntityRemoveEvent event) {
        if (!(event.getEntity() instanceof LivingEntity living) || living instanceof Player) return;
        forget(living.getUniqueId());
        stage().cancel(living.getUniqueId());
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { forget(event.getPlayer().getUniqueId()); }
    @EventHandler public void onDeath(PlayerDeathEvent event) { forget(event.getEntity().getUniqueId()); }
}
