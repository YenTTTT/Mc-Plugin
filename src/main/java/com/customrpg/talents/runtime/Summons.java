package com.customrpg.talents.runtime;

import com.customrpg.balance.DamagePool;
import com.customrpg.utils.SkillDamageGuard;
import com.customrpg.vfx.*;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.*;

/**
 * Real creatures fighting for a player. They walk with the server's own path finding but have no will of their
 * own: this clock picks their targets and deals their damage as the owner's, so kills, experience and limits
 * stay with the player. They never drop anything, change dimension, or survive a restart.
 */
public final class Summons implements Listener {
    public static final NamespacedKey OWNER = new NamespacedKey("customrpg", "talent_summon");
    private static final int LIMIT = 160;
    /** How long a monster forgets its prey for the summon that hit it. */
    private static final int LURED = 60;
    /** How a kind of summon fights. Health is a share of the owner's; power is what one attack is worth in seconds of reference DPS. */
    public record Nature(String kind, double health, double power, int interval, double reach, double speed, int lifetime) {}
    /**
     * How a creature comes into the world when it does not simply stand there: it begins this far from its place and moves there along the
     * curve (0 to 1). On the way nobody can touch or target it, and its lifetime has not begun.
     */
    public record Entrance(Vector from, int ticks, DoubleUnaryOperator curve) {
        /** Out of the ground, in two heaves. */
        public static Entrance climb(int ticks, double depth) { return new Entrance(new Vector(0, -depth, 0), ticks, Summons::heave); }
        /** In a straight line from somewhere behind. */
        public static Entrance walk(int ticks, Vector from) { return new Entrance(from, ticks, t -> t); }
    }
    /** How far somebody is out who heaves himself up in two jerks, both between 0 and 1. */
    public static double heave(double t) { return .42 * jerk((t - .32) / .32) + .58 * jerk((t - .7) / .3); }
    private static double jerk(double t) { double left = 1 - Math.clamp(t, 0, 1); return 1 - left * left * left; }
    /** Creates the body; replaced in tests. */
    public interface Bodies { <T extends Mob> T spawn(Class<T> type, Location at, Consumer<T> dress); }

    public static final class Summon {
        public final Cast cast; public final Mob body; public final Nature nature; public final Anchor anchor;
        public final long born;
        public LivingEntity target;
        long until, nextAttack, nextPath;
        private BiConsumer<Summon, LivingEntity> attack;
        private Consumer<Summon> end = summon -> {};
        private boolean brave, mount, puppet, aiming;
        private int draw;
        private Entrance entrance; private final Location place;
        private Summon(Cast cast, Mob body, Nature nature, long now, Entrance entrance, Location place) {
            this.cast = cast; this.body = body; this.nature = nature; this.entrance = entrance; this.place = place;
            born = now; until = now + nature.lifetime + (entrance == null ? 0 : entrance.ticks); anchor = new Anchor(VisualStage.v(body.getLocation()));
        }
        public Player owner() { return cast.source; }
        /** Replaces the plain attack. The runtime decides damage, the interval stays. */
        public Summon onAttack(BiConsumer<Summon, LivingEntity> action) { attack = action; return this; }
        /** Monsters it hits turn on it for a while instead of its owner. Bosses know better. */
        public Summon brave() { brave = true; return this; }
        /**
         * The owner gets on. From now on it has no will at all: whoever called it moves it by its velocity. False when the game refuses.
         * Crouching gets the rider off, as with every animal; {@link #ridden} tells.
         */
        public boolean ride() { mount = true; target = null; body.getPathfinder().stopPathfinding(); return body.addPassenger(owner()); }
        public boolean ridden() { return body.getPassengers().contains(owner()); }
        /** It holds its weapon drawn for so many ticks before each attack, as an archer does, and does not swing its arm. */
        public Summon draws(int ticks) { draw = ticks; return this; }
        /** From now on it is scenery: it stands still, whoever called it moves it, and nobody can hurt, push or target it. It still ends with its time or its owner. */
        public Summon puppet() { puppet = true; entrance = null; target = null; aim(false); body.getPathfinder().stopPathfinding(); calm(body, true); return this; }
        /** Neither on its way in nor scenery: it fights. */
        public boolean free() { return entrance == null && !puppet; }
        /** Still on its way in. */
        public boolean rising() { return entrance != null; }
        private void aim(boolean now) {
            if (draw == 0 || aiming == now) return;
            aiming = now;
            body.setAggressive(now);
            if (now) body.startUsingItem(EquipmentSlot.HAND); else body.clearActiveItem();
        }
        /** Runs once when the summon dies, expires or is dismissed. */
        public Summon onEnd(Consumer<Summon> action) { end = action; return this; }
        public boolean gone() { return body.isDead() || !body.isValid(); }
    }
    private record Order(LivingEntity target, long until) {}
    private final TalentRuntimes hub;
    private final Bodies bodies;
    private final Map<UUID, Summon> summons = new LinkedHashMap<>();
    private final Map<UUID, Order> orders = new HashMap<>();

    Summons(TalentRuntimes hub, Bodies bodies) {
        this.hub = hub;
        this.bodies = bodies != null ? bodies : new Bodies() {
            public <T extends Mob> T spawn(Class<T> type, Location at, Consumer<T> dress) {
                // Zombies and skeletons come without random data: no babies, jockeys, leaders or gear of their own.
                boolean plain = Zombie.class.isAssignableFrom(type) || AbstractSkeleton.class.isAssignableFrom(type);
                T body = at.getWorld().spawn(at, type, CreatureSpawnEvent.SpawnReason.CUSTOM, !plain, dress);
                Bukkit.getMobGoals().removeAllGoals(body);
                return body;
            }
        };
    }
    public static boolean is(Entity entity) {
        return entity != null && entity.getPersistentDataContainer() != null && entity.getPersistentDataContainer().has(OWNER, PersistentDataType.STRING);
    }
    public static UUID owner(Entity entity) {
        if (!is(entity)) return null;
        try { return UUID.fromString(entity.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING)); }
        catch (IllegalArgumentException damaged) { return null; }
    }

    /** Calls a creature. Null when there is no room or the spawn was refused. Dress sets its looks before anybody sees it. */
    public <T extends Mob> Summon call(Cast cast, Class<T> type, Location at, Nature nature, Consumer<T> dress) { return call(cast, type, at, nature, null, dress); }
    /** The same with an entrance; it stands at the place when that is over. */
    public <T extends Mob> Summon call(Cast cast, Class<T> type, Location at, Nature nature, Entrance entrance, Consumer<T> dress) {
        if (summons.size() >= LIMIT || hub.targeting().protectedAt(at)) return null;
        double health = Math.max(1, cast.source.getMaxHealth() * nature.health);
        T body = bodies.spawn(type, entrance == null ? at : at.clone().add(entrance.from), mob -> {
            // The tag must exist before any spawn listener looks at the creature.
            mob.getPersistentDataContainer().set(OWNER, PersistentDataType.STRING, cast.source.getUniqueId().toString());
            mob.setPersistent(false); mob.setRemoveWhenFarAway(false); mob.setCanPickupItems(false); mob.setSilent(true);
            var max = mob.getAttribute(Attribute.MAX_HEALTH);
            if (max != null) { max.setBaseValue(Math.min(1024, health)); mob.setHealth(Math.min(1024, health)); }
            if (entrance != null) calm(mob, true);
            dress.accept(mob);
        });
        if (body == null || !body.isValid()) return null;
        Summon summon = new Summon(cast, body, nature, hub.now(), entrance, at.clone());
        summons.put(body.getUniqueId(), summon);
        return summon;
    }
    /** Without a will, a weight or a hitbox that pushes, and out of everybody's reach. */
    private static void calm(Mob body, boolean on) { body.setAI(!on); body.setGravity(!on); body.setCollidable(!on); body.setInvulnerable(on); }
    /** On its way in or scenery: no weapon and no monster has any business with it. */
    private boolean untouchable(Entity entity) { Summon summon = is(entity) ? summons.get(entity.getUniqueId()) : null; return summon != null && !summon.free(); }
    public List<Summon> of(Player owner) { return summons.values().stream().filter(s -> s.owner().equals(owner) && !s.gone()).toList(); }
    public List<Summon> of(Player owner, String kind) { return of(owner).stream().filter(s -> s.nature.kind.equals(kind)).toList(); }
    public Summon get(Entity body) { return summons.get(body.getUniqueId()); }
    /** Sends every summon of this player at one target for a while. */
    public void order(Player owner, LivingEntity target, int ticks) { orders.put(owner.getUniqueId(), new Order(target, hub.now() + ticks)); }
    public void extend(Summon summon, int ticks) { summon.until += ticks; }
    public void dismiss(Summon summon) {
        if (summons.remove(summon.body.getUniqueId()) == null) return;
        summon.anchor.end();
        try { summon.end.accept(summon); } finally { if (!summon.body.isDead()) summon.body.remove(); }
    }
    /** The plain attack: damage in the owner's name. True when it hurt. */
    public boolean strike(Summon summon, LivingEntity target, double k) {
        if (k <= 0 || !hub.usable(summon.owner()) || !hub.targeting().enemy(summon.owner(), target)) return false;
        double before = com.customrpg.managers.MobManager.getVirtualCurrentHP(target) + target.getAbsorptionAmount();
        SkillDamageGuard.strike(target, k * summon.cast.unit, summon.owner(), summon.cast.ultimate() ? DamagePool.ULTIMATE : DamagePool.TALENT, summon.cast.counted());
        if (com.customrpg.managers.MobManager.getVirtualCurrentHP(target) + target.getAbsorptionAmount() >= before) return false;
        if (summon.brave) hub.taunts().draw(target, summon.body, LURED);
        return true;
    }

    void tick(long now) {
        orders.values().removeIf(order -> order.until <= now || order.target.isDead() || !order.target.isValid());
        for (Summon summon : List.copyOf(summons.values())) {
            Player owner = summon.owner();
            if (summon.gone() || summon.until <= now || !hub.usable(owner) || !owner.getWorld().equals(summon.body.getWorld())) { dismiss(summon); continue; }
            if (summon.entrance != null) enter(summon, (int) (now - summon.born));
            Location at = summon.body.getLocation();
            summon.anchor.move(VisualStage.v(at));
            if (!summon.free()) continue;
            if (at.distanceSquared(owner.getLocation()) > 24 * 24) {
                Location near = hub.targeting().landing(owner, owner.getLocation().add(Targeting.flat(owner).multiply(-1.5)));
                if (near != null) summon.body.teleport(near);
                summon.target = null; continue;
            }
            if (summon.mount || hub.controls().stunned(summon.body)) continue;
            Order order = orders.get(owner.getUniqueId());
            if (order != null && hub.targeting().enemy(owner, order.target)) summon.target = order.target;
            else if (summon.target == null || !hub.targeting().enemy(owner, summon.target) || summon.target.getLocation().distanceSquared(owner.getLocation()) > 18 * 18)
                summon.target = now % 10 == 0 ? nearest(summon) : null;
            move(summon, now);
        }
    }
    private static void enter(Summon summon, int age) {
        Entrance way = summon.entrance;
        double left = age >= way.ticks ? 0 : 1 - way.curve.applyAsDouble(age / (double) way.ticks);
        summon.body.teleport(summon.place.clone().add(way.from.clone().multiply(left)));
        if (age < way.ticks) return;
        summon.entrance = null;
        calm(summon.body, false);
    }
    private LivingEntity nearest(Summon summon) {
        Player owner = summon.owner();
        return hub.targeting().around(owner, summon.body.getLocation(), 12, 5).stream()
                .filter(e -> e.getLocation().distanceSquared(owner.getLocation()) <= 16 * 16).findFirst().orElse(null);
    }
    private void move(Summon summon, long now) {
        Location at = summon.body.getLocation();
        LivingEntity target = summon.target;
        if (target == null) {
            summon.aim(false);
            if (now >= summon.nextPath) {
                summon.nextPath = now + 10;
                if (at.distanceSquared(summon.owner().getLocation()) > 16) summon.body.getPathfinder().moveTo(summon.owner(), summon.nature.speed);
                else summon.body.getPathfinder().stopPathfinding();
            }
            return;
        }
        double gap = at.distance(target.getLocation()) - target.getWidth() / 2;
        if (gap > summon.nature.reach) {
            summon.aim(false);
            if (now >= summon.nextPath) { summon.nextPath = now + 8; summon.body.getPathfinder().moveTo(target, summon.nature.speed); }
            return;
        }
        // Without this it walks on past the enemy to where the last path ended.
        summon.body.getPathfinder().stopPathfinding();
        summon.nextPath = now;
        summon.body.lookAt(target);
        if (summon.draw > 0 && !summon.aiming) {
            if (now < summon.nextAttack - summon.draw) return;
            summon.aim(true);
            summon.nextAttack = Math.max(summon.nextAttack, now + summon.draw);
        }
        if (now < summon.nextAttack || !hub.targeting().clear(summon.body.getEyeLocation(), Targeting.chest(target))) return;
        summon.nextAttack = now + summon.nature.interval;
        if (summon.draw > 0) summon.aim(false); else summon.body.swingMainHand();
        if (summon.attack != null) summon.attack.accept(summon, target); else strike(summon, target, summon.nature.power);
    }
    void cancel(Player owner) { for (Summon summon : List.copyOf(summons.values())) if (summon.owner().equals(owner)) dismiss(summon); orders.remove(owner.getUniqueId()); }
    void clear() { for (Summon summon : List.copyOf(summons.values())) dismiss(summon); orders.clear(); }
    /** Bodies left behind by a crash have no clock any more. */
    void sweep(Entity entity) { if (is(entity) && !summons.containsKey(entity.getUniqueId())) entity.remove(); }

    // ---- what a summon may not do

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event instanceof EntityDamageByEntityEvent attack && is(attack.getDamager()) && !SkillDamageGuard.isSkillDamage(attack.getDamager())) { event.setCancelled(true); return; }
        if (!is(event.getEntity())) return;
        if (untouchable(event.getEntity())) { event.setCancelled(true); return; }
        UUID owner = owner(event.getEntity());
        Player source = event instanceof EntityDamageByEntityEvent attack ? com.customrpg.balance.CombatBalance.playerSource(attack.getDamager()) : null;
        Player master = owner == null ? null : hub.plugin().getServer().getPlayer(owner);
        boolean harmless = switch (event.getCause()) { case FALL, DROWNING, FIRE_TICK, HOT_FLOOR, CRAMMING, SUFFOCATION, FREEZE -> true; default -> false; };
        if (harmless || source != null && (master == null || hub.targeting().friends(source, master) || !source.getWorld().getPVP())) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) { if (is(event.getEntity()) || untouchable(event.getTarget())) event.setCancelled(true); }
    /** Arrows fly through scenery. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProjectile(ProjectileHitEvent event) { if (untouchable(event.getHitEntity())) event.setCancelled(true); }
    /** A blade goes through it as well: the blow is meant for the enemy behind. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSwing(PrePlayerAttackEntityEvent event) {
        if (!untouchable(event.getAttacked())) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        var arm = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        LivingEntity behind = hub.targeting().aim(player, arm == null ? 3 : arm.getValue());
        if (behind != null && !untouchable(behind)) player.attack(behind);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) { if (is(event.getEntity())) event.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCombust(EntityCombustEvent event) { if (is(event.getEntity())) event.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortal(EntityPortalEvent event) { if (is(event.getEntity())) event.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) { if (is(event.getRightClicked())) event.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMount(EntityMountEvent event) {
        if (!is(event.getMount()) && !is(event.getEntity())) return;
        Summon carrier = summons.get(event.getMount().getUniqueId());
        if (carrier == null || !carrier.mount || !event.getEntity().equals(carrier.owner())) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(EntityDeathEvent event) {
        if (!is(event.getEntity())) return;
        event.getDrops().clear(); event.setDroppedExp(0);
        Summon summon = summons.get(event.getEntity().getUniqueId());
        if (summon != null) dismiss(summon);
    }
}
