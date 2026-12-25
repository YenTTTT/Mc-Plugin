package com.customrpg.managers;

import com.customrpg.CustomRPG;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

/** Monsters belong somewhere. They give up a hunt that leads too far away, into a town or to somebody who is left alone, and walk home. */
public class MobLeashManager {
    public static final double DEFAULT_RANGE = 48;
    private static final String NAMESPACE = "customrpg";
    private static final NamespacedKey WORLD = new NamespacedKey(NAMESPACE, "spawn_world"), X = new NamespacedKey(NAMESPACE, "spawn_x"),
            Y = new NamespacedKey(NAMESPACE, "spawn_y"), Z = new NamespacedKey(NAMESPACE, "spawn_z"), RANGE = new NamespacedKey(NAMESPACE, "spawn_range");
    private final CustomRPG plugin;

    public MobLeashManager(CustomRPG plugin) { this.plugin = plugin; }

    public void recordHome(LivingEntity entity) { recordHome(entity, entity.getLocation(), DEFAULT_RANGE); }
    /** @param range how far from home the monster may hunt */
    public void recordHome(LivingEntity entity, Location home, double range) {
        var data = entity.getPersistentDataContainer();
        data.set(WORLD, PersistentDataType.STRING, home.getWorld().getName());
        data.set(X, PersistentDataType.DOUBLE, home.getX());
        data.set(Y, PersistentDataType.DOUBLE, home.getY());
        data.set(Z, PersistentDataType.DOUBLE, home.getZ());
        data.set(RANGE, PersistentDataType.DOUBLE, Math.max(8, range));
    }
    public boolean hasHome(Entity entity) { return entity.getPersistentDataContainer().has(WORLD, PersistentDataType.STRING); }
    public Location getHome(Entity entity) {
        var data = entity.getPersistentDataContainer();
        String name = data.get(WORLD, PersistentDataType.STRING);
        World world = name == null ? null : plugin.getServer().getWorld(name);
        Double x = data.get(X, PersistentDataType.DOUBLE), y = data.get(Y, PersistentDataType.DOUBLE), z = data.get(Z, PersistentDataType.DOUBLE);
        return world == null || x == null || y == null || z == null ? null : new Location(world, x, y, z);
    }
    private static double range(Entity entity) {
        return entity.getPersistentDataContainer().getOrDefault(RANGE, PersistentDataType.DOUBLE, DEFAULT_RANGE);
    }

    /** True when the monster must not go after this target. Monsters without a home follow vanilla rules, towns excepted. */
    public boolean shouldCancelTarget(Mob mob, LivingEntity target) {
        if (target == null) return false;
        if (target instanceof Player player && plugin.getMonsterCombat() != null && plugin.getMonsterCombat().spares(player)) return true;
        Location home = getHome(mob), at = target.getLocation();
        if (home == null) return plugin.getMobManager().getCustomMobKey(mob) != null && plugin.getWorldZoneManager().isSafeZone(at);
        return !home.getWorld().equals(at.getWorld()) || plugin.getWorldZoneManager().isSafeZone(at)
                || home.distanceSquared(at) > range(mob) * range(mob);
    }
    /** Called now and then for every tracked monster: sends strays home and takes away those that are hopelessly lost. */
    public void update(LivingEntity entity) {
        Location home = getHome(entity);
        if (home == null) {
            if (entity instanceof Mob mob && shouldCancelTarget(mob, mob.getTarget())) mob.setTarget(null);
            return;
        }
        boolean elsewhere = !home.getWorld().equals(entity.getWorld());
        double distance = elsewhere ? Double.MAX_VALUE : home.distance(entity.getLocation()), range = range(entity);
        boolean forbidden = plugin.getWorldZoneManager().isSafeZone(entity.getLocation());
        boolean loaded = home.getWorld().isChunkLoaded(home.getBlockX() >> 4, home.getBlockZ() >> 4);
        if (distance > range * 1.6 || forbidden) {
            if (loaded && !plugin.getWorldZoneManager().isSafeZone(home) && plugin.getMobManager().findSafeSpawnLocationExact(home, true) != null) entity.teleport(home);
            else entity.remove();
            return;
        }
        if (entity instanceof Mob mob && (distance > range || shouldCancelTarget(mob, mob.getTarget()))) {
            mob.setTarget(null);
            if (loaded) mob.getPathfinder().moveTo(home);
        }
    }
}
