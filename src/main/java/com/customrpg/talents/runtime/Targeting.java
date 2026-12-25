package com.customrpg.talents.runtime;

import com.customrpg.CustomRPG;
import com.customrpg.utils.ControlledSummons;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.util.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.BiPredicate;

/** Who may be hit, who may be helped, and what stands in between. Shared by talents, races and weapons. */
public final class Targeting {
    /** No single cast looks at more entities than this. */
    public static final int MAX_TARGETS = 24;
    private final CustomRPG plugin;
    private BiPredicate<Player, Player> party = (a, b) -> false;
    public Targeting(CustomRPG plugin) { this.plugin = plugin; }
    /** Parties decide who counts as a friend; scoreboard teams always do. */
    public void party(BiPredicate<Player, Player> friends) { party = Objects.requireNonNull(friends); }

    public boolean fighting(Player player) {
        return player.isOnline() && !player.isDead() && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE);
    }
    /** Towns and protected areas: nothing may be cast in or into them. */
    public boolean protectedAt(Location at) {
        return plugin.getWorldZoneManager() != null && plugin.getWorldZoneManager().isSafeZone(at)
                || plugin.getProtectionAreaManager() != null && plugin.getProtectionAreaManager().isInProtectedArea2D(at);
    }
    public boolean friends(Player a, Player b) {
        if (a.equals(b) || party.test(a, b)) return true;
        var board = a.getScoreboard();
        var team = board == null ? null : board.getEntryTeam(a.getName());
        return team != null && team.hasEntry(b.getName());
    }
    public boolean ally(Player source, Player other) {
        return fighting(other) && source.getWorld().equals(other.getWorld()) && friends(source, other);
    }
    /** A living target this player may hurt. Villagers, tame animals, summons of friends and decorations never are. */
    public boolean enemy(Player source, LivingEntity target) {
        if (source.equals(target) || target.isDead() || !target.isValid() || target.isInvulnerable() || target instanceof ArmorStand
                || !source.getWorld().equals(target.getWorld()) || protectedAt(target.getLocation())) return false;
        if (target instanceof Player other) return fighting(other) && source.getWorld().getPVP() && !friends(source, other);
        if (Summons.is(target)) {
            UUID id = Summons.owner(target);
            Player owner = id == null ? null : plugin.getServer().getPlayer(id);
            return owner != null && source.getWorld().getPVP() && fighting(owner) && !friends(source, owner);
        }
        if (ControlledSummons.is(target) || target instanceof Tameable pet && pet.isTamed()) return false;
        return target instanceof Enemy || plugin.getMobManager() != null && plugin.getMobManager().getCustomMobKey(target) != null;
    }
    public boolean loaded(Location at) { return at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4); }
    /** Distance a ray travels before a block stops it, up to range. */
    public double reach(Location from, Vector direction, double range) {
        if (range <= 0) return 0;
        Vector unit = direction.clone().normalize();
        for (double d = 0; d < range + 8; d += 8) if (!loaded(from.clone().add(unit.clone().multiply(Math.min(d, range))))) return Math.max(0, d - 8);
        var ray = from.getWorld().rayTraceBlocks(from, unit, range, FluidCollisionMode.NEVER, true);
        return ray == null ? range : ray.getHitPosition().distance(from.toVector());
    }
    /** Nothing solid between two points. */
    public boolean clear(Location from, Location to) {
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        return length < .1 || reach(from, delta, length) >= length - .1;
    }
    public static Location chest(LivingEntity target) { return target.getLocation().add(0, target.getHeight() * .55, 0); }

    /** The enemy under the crosshair, with a little help: bodies count as .35 blocks thicker than they are. */
    public LivingEntity aim(Player source, double range) {
        Location eye = source.getEyeLocation();
        Vector look = eye.getDirection();
        double reach = reach(eye, look, range);
        return first(source, eye, look, reach, .35, Set.of());
    }
    public LivingEntity first(Player source, Location from, Vector direction, double length, double thickness, Set<UUID> ignore) {
        return along(source, from, direction, length, thickness).stream().filter(e -> !ignore.contains(e.getUniqueId())).findFirst().orElse(null);
    }
    /** Enemies touched by a beam, nearest first. Walls must already be taken off the length. */
    public List<LivingEntity> along(Player source, Location from, Vector direction, double length, double thickness) {
        if (length <= 0) return List.of();
        Vector unit = direction.clone().normalize();
        Location middle = from.clone().add(unit.clone().multiply(length / 2));
        double x = Math.abs(unit.getX()) * length / 2 + thickness + 2, y = Math.abs(unit.getY()) * length / 2 + thickness + 3, z = Math.abs(unit.getZ()) * length / 2 + thickness + 2;
        record Found(LivingEntity target, double distance) {}
        List<Found> found = new ArrayList<>();
        for (Entity entity : from.getWorld().getNearbyEntities(middle, x, y, z)) {
            if (!(entity instanceof LivingEntity target) || !enemy(source, target)) continue;
            BoundingBox box = target.getBoundingBox().clone().expand(thickness);
            if (box.contains(from.toVector())) { found.add(new Found(target, 0)); continue; }
            RayTraceResult ray = box.rayTrace(from.toVector(), unit, length);
            if (ray != null) found.add(new Found(target, ray.getHitPosition().distance(from.toVector())));
        }
        found.sort(Comparator.comparingDouble(Found::distance));
        return found.stream().limit(MAX_TARGETS).map(Found::target).toList();
    }
    public List<LivingEntity> around(Player source, Location center, double radius) { return around(source, center, radius, radius); }
    /** Enemies in an upright cylinder that the center can see, nearest first. */
    public List<LivingEntity> around(Player source, Location center, double radius, double height) {
        if (!loaded(center)) return List.of();
        Location from = center.clone().add(0, .6, 0);
        record Found(LivingEntity target, double distance) {}
        List<Found> found = new ArrayList<>();
        for (Entity entity : center.getWorld().getNearbyEntities(center, radius + 1, height, radius + 1)) {
            if (!(entity instanceof LivingEntity target) || !enemy(source, target)) continue;
            Location at = target.getLocation();
            double distance = Math.hypot(at.getX() - center.getX(), at.getZ() - center.getZ()) - target.getWidth() / 2;
            if (distance > radius || !clear(from, chest(target))) continue;
            found.add(new Found(target, distance));
        }
        found.sort(Comparator.comparingDouble(Found::distance));
        return found.stream().limit(MAX_TARGETS).map(Found::target).toList();
    }
    /** Enemies inside a cone. Degrees is the full opening angle. */
    public List<LivingEntity> cone(Player source, Location eye, Vector direction, double range, double degrees) {
        Vector unit = direction.clone().normalize();
        double cos = Math.cos(Math.toRadians(degrees / 2));
        return around(source, eye.clone().subtract(0, .6, 0), range, range).stream().filter(target -> {
            Vector delta = chest(target).toVector().subtract(eye.toVector());
            return delta.lengthSquared() < 1.5 || delta.normalize().dot(unit) >= cos;
        }).toList();
    }
    /** The friend under the crosshair, or the caster when there is none. */
    public Player aimAlly(Player source, double range) {
        Location eye = source.getEyeLocation();
        Vector look = eye.getDirection();
        double reach = reach(eye, look, range);
        Player best = source; double nearest = Double.MAX_VALUE;
        for (Player friend : allies(source, source.getLocation(), range)) {
            if (friend.equals(source)) continue;
            RayTraceResult ray = friend.getBoundingBox().clone().expand(.5).rayTrace(eye.toVector(), look, reach);
            double distance = ray == null ? Double.MAX_VALUE : ray.getHitPosition().distance(eye.toVector());
            if (distance < nearest) { nearest = distance; best = friend; }
        }
        return best;
    }
    /** The caster and friends in a cylinder, nearest first. */
    public List<Player> allies(Player source, Location center, double radius) {
        if (!loaded(center)) return List.of();
        return center.getWorld().getNearbyPlayers(center, radius).stream().filter(p -> ally(source, p))
                .sorted(Comparator.comparingDouble(p -> p.getLocation().distanceSquared(center))).limit(12).toList();
    }
    /** The standable surface at or just below a point, or null. */
    public Location ground(Location sample) { return ground(sample, 1, 4); }
    public Location ground(Location sample, int up, int down) {
        World world = sample.getWorld();
        if (!loaded(sample)) return null;
        for (int y = sample.getBlockY() + up; y >= sample.getBlockY() - down; y--) {
            if (y < world.getMinHeight() || y + 1 >= world.getMaxHeight()) continue;
            Block block = world.getBlockAt(sample.getBlockX(), y, sample.getBlockZ());
            if (block.isPassable() || block.isLiquid() || !world.getBlockAt(sample.getBlockX(), y + 1, sample.getBlockZ()).isPassable()) continue;
            return new Location(world, sample.getX(), block.getBoundingBox().getMaxY() + .02, sample.getZ(), sample.getYaw(), 0);
        }
        return null;
    }
    /** The ground under the enemy the player looks at, else the ground itself, else the farthest ground that way. Null in towns and over a void. */
    public Location aimGround(Player source, double range) {
        Location eye = source.getEyeLocation();
        LivingEntity under = aim(source, range);
        Location feet = under == null ? null : ground(under.getLocation(), 1, 6);
        if (feet != null && !protectedAt(feet)) return feet;
        double reach = reach(eye, eye.getDirection(), range);
        Location at = eye.clone().add(eye.getDirection().multiply(Math.max(0, reach - .05)));
        Location ground = ground(at, 1, reach < range ? 4 : 12);
        return ground == null || protectedAt(ground) ? null : ground;
    }
    public static Vector flat(Player player) {
        Vector look = player.getLocation().getDirection().setY(0);
        if (look.lengthSquared() < 1e-4) { double yaw = Math.toRadians(player.getLocation().getYaw()); look = new Vector(-Math.sin(yaw), 0, Math.cos(yaw)); }
        return look.normalize();
    }
    /** How far a player can slide along the ground before something stops them. Never through walls, water or into towns. */
    public Location slide(Player player, Vector direction, double distance) {
        Vector unit = direction.clone().setY(0);
        if (unit.lengthSquared() < 1e-4) return null;
        unit.normalize();
        Location start = player.getLocation(), last = null;
        for (double d = .25; d <= distance + 1e-6; d += .25) {
            Location at = start.clone().add(unit.clone().multiply(d));
            boolean stepUp = false;
            if (!loaded(at) || !at.getWorld().getWorldBorder().isInside(at) || protectedAt(at)) break;
            if (player.collidesAt(at)) { at.add(0, 1.05, 0); stepUp = true; if (player.collidesAt(at)) break; }
            if (at.getBlock().isLiquid()) break;
            if (stepUp) { Location floor = ground(at); if (floor == null) break; start = start.clone().add(0, floor.getY() - start.getY(), 0); at.setY(floor.getY()); }
            // At the edge of a step the ground under the middle of the body is still the lower one: half of the player would end up in the block.
            if (!stepUp || !player.collidesAt(at)) last = at;
        }
        return last == null || last.distanceSquared(player.getLocation()) < .25 ? null : last;
    }
    /** A place a player can stand in, at or next to the wanted point. */
    public Location landing(Player player, Location wanted) {
        for (double[] offset : new double[][]{{0, 0}, {.6, 0}, {-.6, 0}, {0, .6}, {0, -.6}}) {
            Location ground = ground(wanted.clone().add(offset[0], 0, offset[1]), 2, 3);
            if (ground == null) continue;
            ground.setYaw(player.getLocation().getYaw()); ground.setPitch(player.getLocation().getPitch());
            if (!player.collidesAt(ground) && !protectedAt(ground) && ground.getWorld().getWorldBorder().isInside(ground) && !ground.getBlock().isLiquid()) return ground;
        }
        return null;
    }
}
