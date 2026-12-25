package com.customrpg.talents.runtime;

import com.customrpg.balance.DamagePool;
import com.customrpg.utils.SkillDamageGuard;
import com.customrpg.vfx.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.persistence.PersistentDataType;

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
    /** How long a monster forgets its prey for the summon that hit it, and how long it knows better afterwards. */
    private static final int LURED = 60, WISER = 60;
    /** How a kind of summon fights. Health is a share of the owner's; power is what one attack is worth in seconds of reference DPS. */
    public record Nature(String kind, double health, double power, int interval, double reach, double speed, int lifetime) {}
    /** Creates the body; replaced in tests. */
    public interface Bodies { <T extends Mob> T spawn(Class<T> type, Location at, Consumer<T> dress); }

    public static final class Summon {
        public final Cast cast; public final Mob body; public final Nature nature; public final Anchor anchor;
        public final long born;
        public LivingEntity target;
        long until, nextAttack, nextPath;
        private BiConsumer<Summon, LivingEntity> attack;
        private Consumer<Summon> end = summon -> {};
        private boolean brave;
        private Summon(Cast cast, Mob body, Nature nature, long now) {
            this.cast = cast; this.body = body; this.nature = nature; born = now; until = now + nature.lifetime; anchor = new Anchor(VisualStage.v(body.getLocation()));
        }
        public Player owner() { return cast.source; }
        /** Replaces the plain attack. The runtime decides damage, the interval stays. */
        public Summon onAttack(BiConsumer<Summon, LivingEntity> action) { attack = action; return this; }
        /** Monsters it hits turn on it for a while instead of its owner. Bosses know better. */
        public Summon brave() { brave = true; return this; }
        /** Runs once when the summon dies, expires or is dismissed. */
        public Summon onEnd(Consumer<Summon> action) { end = action; return this; }
        public boolean gone() { return body.isDead() || !body.isValid(); }
    }
    private record Order(LivingEntity target, long until) {}
    private record Lure(Mob monster, Summon bait, LivingEntity before, long until) {}
    private final TalentRuntimes hub;
    private final Bodies bodies;
    private final Map<UUID, Summon> summons = new LinkedHashMap<>();
    private final Map<UUID, Order> orders = new HashMap<>();
    private final Map<UUID, Lure> lures = new HashMap<>();

    Summons(TalentRuntimes hub, Bodies bodies) {
        this.hub = hub;
        this.bodies = bodies != null ? bodies : new Bodies() {
            public <T extends Mob> T spawn(Class<T> type, Location at, Consumer<T> dress) {
                T body = at.getWorld().spawn(at, type, CreatureSpawnEvent.SpawnReason.CUSTOM, dress);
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
    public <T extends Mob> Summon call(Cast cast, Class<T> type, Location at, Nature nature, Consumer<T> dress) {
        if (summons.size() >= LIMIT || hub.targeting().protectedAt(at)) return null;
        double health = Math.max(1, cast.source.getMaxHealth() * nature.health);
        T body = bodies.spawn(type, at, mob -> {
            // The tag must exist before any spawn listener looks at the creature.
            mob.getPersistentDataContainer().set(OWNER, PersistentDataType.STRING, cast.source.getUniqueId().toString());
            mob.setPersistent(false); mob.setRemoveWhenFarAway(false); mob.setCanPickupItems(false); mob.setSilent(true);
            var max = mob.getAttribute(Attribute.MAX_HEALTH);
            if (max != null) { max.setBaseValue(Math.min(1024, health)); mob.setHealth(Math.min(1024, health)); }
            dress.accept(mob);
        });
        if (body == null || !body.isValid()) return null;
        Summon summon = new Summon(cast, body, nature, hub.now());
        summons.put(body.getUniqueId(), summon);
        return summon;
    }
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
        SkillDamageGuard.strike(target, k * hub.plugin().getCombatBalance().skillDps(summon.owner()), summon.owner(), DamagePool.TALENT);
        if (com.customrpg.managers.MobManager.getVirtualCurrentHP(target) + target.getAbsorptionAmount() >= before) return false;
        if (summon.brave) lure(summon, target);
        return true;
    }
    private void lure(Summon bait, LivingEntity target) {
        if (!(target instanceof Mob monster) || lures.containsKey(monster.getUniqueId()) || hub.controls().boss(monster) || is(monster.getTarget())) return;
        lures.put(monster.getUniqueId(), new Lure(monster, bait, monster.getTarget(), hub.now() + LURED));
        monster.setTarget(bait.body);
    }
    /** Every wound is dealt in the owner's name and turns the monster back to the owner, so it has to be reminded. */
    private void lured(long now) {
        for (Lure lure : List.copyOf(lures.values())) {
            Mob monster = lure.monster;
            if (monster.isDead() || !monster.isValid() || now >= lure.until + WISER) { lures.remove(monster.getUniqueId()); continue; }
            boolean bitten = lure.bait.body.equals(monster.getTarget());
            if (now < lure.until && !lure.bait.gone()) { if (!bitten) monster.setTarget(lure.bait.body); }
            else if (bitten) {
                monster.setTarget(null);
                if (lure.before != null && lure.before.isValid() && !lure.before.isDead() && lure.before.getWorld().equals(monster.getWorld())) monster.setTarget(lure.before);
            }
        }
    }

    void tick(long now) {
        orders.values().removeIf(order -> order.until <= now || order.target.isDead() || !order.target.isValid());
        lured(now);
        for (Summon summon : List.copyOf(summons.values())) {
            Player owner = summon.owner();
            if (summon.gone() || summon.until <= now || !hub.usable(owner) || !owner.getWorld().equals(summon.body.getWorld())) { dismiss(summon); continue; }
            Location at = summon.body.getLocation();
            summon.anchor.move(VisualStage.v(at));
            if (at.distanceSquared(owner.getLocation()) > 24 * 24) {
                Location near = hub.targeting().landing(owner, owner.getLocation().add(Targeting.flat(owner).multiply(-1.5)));
                if (near != null) summon.body.teleport(near);
                summon.target = null; continue;
            }
            if (hub.controls().stunned(summon.body)) continue;
            Order order = orders.get(owner.getUniqueId());
            if (order != null && hub.targeting().enemy(owner, order.target)) summon.target = order.target;
            else if (summon.target == null || !hub.targeting().enemy(owner, summon.target) || summon.target.getLocation().distanceSquared(owner.getLocation()) > 18 * 18)
                summon.target = now % 10 == 0 ? nearest(summon) : null;
            move(summon, now);
        }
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
            if (now >= summon.nextPath) {
                summon.nextPath = now + 10;
                if (at.distanceSquared(summon.owner().getLocation()) > 16) summon.body.getPathfinder().moveTo(summon.owner(), summon.nature.speed);
                else summon.body.getPathfinder().stopPathfinding();
            }
            return;
        }
        double gap = at.distance(target.getLocation()) - target.getWidth() / 2;
        if (gap > summon.nature.reach) {
            if (now >= summon.nextPath) { summon.nextPath = now + 8; summon.body.getPathfinder().moveTo(target, summon.nature.speed); }
            return;
        }
        // Without this it walks on past the enemy to where the last path ended.
        summon.body.getPathfinder().stopPathfinding();
        summon.nextPath = now;
        summon.body.lookAt(target);
        if (now < summon.nextAttack || !hub.targeting().clear(summon.body.getEyeLocation(), Targeting.chest(target))) return;
        summon.nextAttack = now + summon.nature.interval;
        summon.body.swingMainHand();
        if (summon.attack != null) summon.attack.accept(summon, target); else strike(summon, target, summon.nature.power);
    }
    void cancel(Player owner) { for (Summon summon : List.copyOf(summons.values())) if (summon.owner().equals(owner)) dismiss(summon); orders.remove(owner.getUniqueId()); }
    void clear() { for (Summon summon : List.copyOf(summons.values())) dismiss(summon); orders.clear(); lures.clear(); }
    /** Bodies left behind by a crash have no clock any more. */
    void sweep(Entity entity) { if (is(entity) && !summons.containsKey(entity.getUniqueId())) entity.remove(); }

    // ---- what a summon may not do

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event instanceof EntityDamageByEntityEvent attack && is(attack.getDamager()) && !SkillDamageGuard.isSkillDamage(attack.getDamager())) { event.setCancelled(true); return; }
        if (!is(event.getEntity())) return;
        UUID owner = owner(event.getEntity());
        Player source = event instanceof EntityDamageByEntityEvent attack ? com.customrpg.balance.CombatBalance.playerSource(attack.getDamager()) : null;
        Player master = owner == null ? null : hub.plugin().getServer().getPlayer(owner);
        boolean harmless = switch (event.getCause()) { case FALL, DROWNING, FIRE_TICK, HOT_FLOOR, CRAMMING, SUFFOCATION, FREEZE -> true; default -> false; };
        if (harmless || source != null && (master == null || hub.targeting().friends(source, master) || !source.getWorld().getPVP())) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) { if (is(event.getEntity())) event.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) { if (is(event.getEntity())) event.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCombust(EntityCombustEvent event) { if (is(event.getEntity())) event.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortal(EntityPortalEvent event) { if (is(event.getEntity())) event.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) { if (is(event.getRightClicked())) event.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMount(EntityMountEvent event) { if (is(event.getMount()) || is(event.getEntity())) event.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(EntityDeathEvent event) {
        if (!is(event.getEntity())) return;
        event.getDrops().clear(); event.setDroppedExp(0);
        Summon summon = summons.get(event.getEntity().getUniqueId());
        if (summon != null) dismiss(summon);
    }
}
