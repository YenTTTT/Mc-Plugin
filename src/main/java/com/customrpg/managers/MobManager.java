package com.customrpg.managers;

import com.customrpg.CustomRPG;
import com.customrpg.balance.BalanceMigration;
import com.customrpg.mobs.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.*;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Turns the kinds of config/mobs into creatures, and knows which kind, level and tier a creature is. */
public class MobManager {
    public static final String VIRTUAL_MAX_HP_KEY = "virtual_max_hp", VIRTUAL_CURRENT_HP_KEY = "virtual_current_hp";
    /** The most health an attribute can hold. */
    private static final double NATIVE_HEALTH = 1024;
    /** Feet may stand on carpets, plates and slabs, which are part of the block the feet are in. */
    private static final double LOW = .5;
    private static final NamespacedKey VIRTUAL_MAX = key(VIRTUAL_MAX_HP_KEY), VIRTUAL_CURRENT = key(VIRTUAL_CURRENT_HP_KEY), BALANCED = key("mob_balance_version"),
            KIND = key("custom_mob_type"), LEVEL = key("mob_level"), TIER = key("mob_tier"), SUMMONED = key("mob_summoned");
    private static NamespacedKey key(String name) { return new NamespacedKey("customrpg", name); }
    private static final class NoRoom extends RuntimeException {
        NoRoom() { super(null, null, false, false); }
    }

    private final CustomRPG plugin;
    private final Supplier<MobKinds> source;
    private MobKinds kinds;

    public MobManager(CustomRPG plugin, Supplier<MobKinds> source) {
        this.plugin = plugin;
        this.source = source;
        reload();
    }
    /** Reads the files again. Creatures that already live learn about it through {@link Herd#renew}. */
    public void reload() {
        kinds = source.get();
        for (String error : kinds.errors()) plugin.getLogger().warning("[Mobs] " + error);
    }
    public MobKinds kinds() { return kinds; }
    public MobKind getMobData(String id) { return kinds.get(id); }
    public List<String> getMobKeys() { return List.copyOf(kinds.ids()); }
    public int getMobTypeCount() { return kinds.ids().size(); }

    // ---- what a creature is

    /** The id of its kind, or null for a creature that is not ours. */
    public String getCustomMobKey(Entity entity) { return entity instanceof LivingEntity ? entity.getPersistentDataContainer().get(KIND, PersistentDataType.STRING) : null; }
    public int getMobLevel(Entity entity) { return entity.getPersistentDataContainer().getOrDefault(LEVEL, PersistentDataType.INTEGER, 1); }
    /** NORMAL, ELITE or BOSS. */
    public String getMobTier(Entity entity) {
        String own = entity.getPersistentDataContainer().get(TIER, PersistentDataType.STRING);
        if (own != null) return own;
        var kind = getMobData(getCustomMobKey(entity));
        return kind == null ? "NORMAL" : kind.tier().name();
    }
    public void setMobTier(LivingEntity entity, String tier) { entity.getPersistentDataContainer().set(TIER, PersistentDataType.STRING, tier); }
    /** Called into a fight by another monster. Such a creature is worth nothing, or whoever calls would be a mine. */
    public void setSummoned(LivingEntity entity) { entity.getPersistentDataContainer().set(SUMMONED, PersistentDataType.BYTE, (byte) 1); }
    public boolean isSummoned(Entity entity) { return entity.getPersistentDataContainer().has(SUMMONED, PersistentDataType.BYTE); }
    /** It waits until somebody strikes it. */
    public boolean isPatient(Entity entity) { return getMobData(getCustomMobKey(entity)) instanceof MobKind kind && kind.is(MobKind.PATIENT); }

    // ---- bringing one into the world

    /** @return null when there is no such kind or no room for it right there */
    public LivingEntity spawnCustomMobWithLevelExact(String id, Location at, int level) {
        return getMobData(id) == null ? null : spawnReservedMob(id, at, level, mob -> {});
    }
    /**
     * @param before marks the creature before anybody can see it
     * @return null when there is no room for it right there
     * @throws IllegalArgumentException when no file describes this kind
     */
    public LivingEntity spawnReservedMob(String id, Location at, int level, Consumer<LivingEntity> before) { return spawn(id, at, level, before, false); }
    public LivingEntity spawnEventMob(String id, Location at, int level, Consumer<LivingEntity> before) { return spawn(id, at, level, before, false); }
    /** For events that an administrator tries out inside a town. */
    public LivingEntity spawnTestEventMob(String id, Location at, int level, Consumer<LivingEntity> before) { return spawn(id, at, level, before, true); }

    private LivingEntity spawn(String id, Location at, int level, Consumer<LivingEntity> before, boolean towns) {
        MobKind kind = getMobData(id);
        if (kind == null) throw new IllegalArgumentException("找不到怪物 " + id);
        Location spot = standing(at, kind.body().swims(), towns);
        if (spot == null) return null;
        int real = BalanceMigration.level(level);
        LivingEntity mob;
        try {
            // Without random data there are no jockeys, babies, leaders or gear that the kind does not ask for.
            mob = spot.getWorld().spawn(spot, kind.body().entity().getEntityClass().asSubclass(Mob.class), CreatureSpawnEvent.SpawnReason.CUSTOM, false, raw -> {
                raw.getPersistentDataContainer().set(KIND, PersistentDataType.STRING, id);
                raw.getPersistentDataContainer().set(LEVEL, PersistentDataType.INTEGER, real);
                if (!free(spot.getWorld(), MobBody.dress(raw, kind, spot))) throw new NoRoom();
                raw.customName(MobBody.name(kind, real));
                raw.setCustomNameVisible(true);
                applyMobMaxHealth(raw, kind.health(real, 1));
                before.accept(raw);
            });
        } catch (NoRoom tooTight) { return null; }
        return mob != null && mob.isValid() ? mob : null;
    }
    private static boolean free(World world, BoundingBox room) {
        for (int x = (int) Math.floor(room.getMinX()) >> 4; x <= (int) Math.floor(room.getMaxX()) >> 4; x++)
            for (int z = (int) Math.floor(room.getMinZ()) >> 4; z <= (int) Math.floor(room.getMaxZ()) >> 4; z++) if (!world.isChunkLoaded(x, z)) return false;
        return !world.hasCollisionsIn(room);
    }

    /** The middle of this very block when a monster may stand there, or null. Nothing nearby is tried. */
    public Location findSafeSpawnLocationExact(Location at) { return standing(at, false, false); }
    /** @param swims water will do as well as dry ground */
    public Location findSafeSpawnLocationExact(Location at, boolean swims) { return standing(at, swims, false); }
    public Location findSafeSpawnLocationExactForTesting(Location at) { return standing(at, false, true); }

    private Location standing(Location at, boolean swims, boolean towns) {
        World world = at == null ? null : at.getWorld();
        if (world == null || at.getBlockY() <= world.getMinHeight() || at.getBlockY() >= world.getMaxHeight() - 2
                || !world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4) || !world.getWorldBorder().isInside(at)
                || !towns && plugin.getWorldZoneManager().isSafeZone(at) || plugin.getProtectionAreaManager().isInProtectedArea2D(at)) return null;
        Block feet = at.getBlock(), head = feet.getRelative(BlockFace.UP), ground = feet.getRelative(BlockFace.DOWN);
        boolean wet = wet(feet);
        double rise = feet.isPassable() ? 0 : feet.getBoundingBox().getMaxY() - feet.getY();
        if (rise < 0 || rise > LOW || !head.isPassable() || feet.getType() == Material.LAVA || head.getType() == Material.LAVA
                || (wet || wet(head)) && !swims || !wet && (!ground.isSolid() || ground.isPassable())) return null;
        return new Location(world, at.getBlockX() + .5, at.getBlockY() + rise, at.getBlockZ() + .5, at.getYaw(), at.getPitch());
    }
    /** Plants of the water are no liquid, but nobody on land wants to stand in them. */
    private static boolean wet(Block block) {
        return switch (block.getType()) {
            case WATER, BUBBLE_COLUMN, KELP, KELP_PLANT, SEAGRASS, TALL_SEAGRASS -> true;
            default -> block.getBlockData() instanceof Waterlogged inside && inside.isWaterlogged();
        };
    }

    // ---- health beyond what an attribute can hold lives in the data of the creature

    /** Sets full health and marks the creature as settled for {@code BalanceCombatListener}. */
    public static void applyMobMaxHealth(LivingEntity mob, double health) {
        var attribute = mob.getAttribute(Attribute.MAX_HEALTH);
        if (attribute != null) attribute.setBaseValue(Math.min(health, NATIVE_HEALTH));
        mob.setHealth(mob.getMaxHealth());
        var data = mob.getPersistentDataContainer();
        data.set(BALANCED, PersistentDataType.INTEGER, BalanceMigration.VERSION);
        if (health > NATIVE_HEALTH) {
            data.set(VIRTUAL_MAX, PersistentDataType.DOUBLE, health);
            data.set(VIRTUAL_CURRENT, PersistentDataType.DOUBLE, health);
        } else {
            data.remove(VIRTUAL_MAX);
            data.remove(VIRTUAL_CURRENT);
        }
    }
    public static boolean hasVirtualHP(LivingEntity mob) { return mob.getPersistentDataContainer().has(VIRTUAL_MAX, PersistentDataType.DOUBLE); }
    /** Real full health of any creature. */
    public static double getVirtualMaxHP(LivingEntity mob) {
        Double max = mob.getPersistentDataContainer().get(VIRTUAL_MAX, PersistentDataType.DOUBLE);
        return max != null ? max : mob.getMaxHealth();
    }
    /** Real health of any creature. */
    public static double getVirtualCurrentHP(LivingEntity mob) {
        if (!hasVirtualHP(mob)) return mob.getHealth();
        Double current = mob.getPersistentDataContainer().get(VIRTUAL_CURRENT, PersistentDataType.DOUBLE);
        return current != null ? current : mob.getHealth() / mob.getMaxHealth() * getVirtualMaxHP(mob);
    }
    /** Sets the real health of any creature. It stays alive: only damage kills, so that somebody is responsible. */
    public static void setVirtualCurrentHP(LivingEntity mob, double health) {
        double max = getVirtualMaxHP(mob), next = Math.clamp(health, 0, max);
        if (hasVirtualHP(mob)) mob.getPersistentDataContainer().set(VIRTUAL_CURRENT, PersistentDataType.DOUBLE, next);
        mob.setHealth(Math.clamp(next / max * mob.getMaxHealth(), .1, mob.getMaxHealth()));
    }
    /** @return true when nothing is left and the creature has to die */
    public static boolean damageVirtualHP(LivingEntity mob, double damage) {
        double left = getVirtualCurrentHP(mob) - Math.max(0, damage);
        setVirtualCurrentHP(mob, left);
        return left <= 0;
    }
    public static void healVirtualHP(LivingEntity mob, double health) { setVirtualCurrentHP(mob, getVirtualCurrentHP(mob) + Math.max(0, health)); }
}
