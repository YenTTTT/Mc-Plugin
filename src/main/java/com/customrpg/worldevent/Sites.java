package com.customrpg.worldevent;

import com.customrpg.CustomRPG;
import com.customrpg.world.Zone;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Finds a place. On the story map these are known clearings and stretches of road, elsewhere open ground near a player.
 * Towns, camps, boss fights and places where people live are left alone.
 */
final class Sites {
    /** Room around an event that has to be free of towns, camps and arenas. */
    static final double MARGIN = 10;
    private static final int TRIES = 48;
    private final CustomRPG plugin;
    private final ThreadLocalRandom random = ThreadLocalRandom.current();
    Sites(CustomRPG plugin) { this.plugin = plugin; }

    /** Null when there is no room anywhere, or nobody to enjoy it. @param taken places of other events */
    Site find(EventSpec spec, EventBook book, List<Site> taken) {
        List<Player> people = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) if (WorldEvent.playing(player) && welcome(player.getWorld(), book)) people.add(player);
        Collections.shuffle(people, random);
        for (Player player : people) {
            World world = player.getWorld();
            if (people.stream().filter(other -> other.getWorld().equals(world)).count() < spec.players()) continue;
            Site site = switch (spec.place()) {
                case "world" -> everywhere(player);
                case "player" -> beside(player);
                case "road" -> story(world) ? road(player, book, taken) : path(player);
                default -> story(world) ? clearing(player, spec.place(), book, taken) : open(player, spec.place());
            };
            if (site != null) return site;
        }
        return null;
    }
    /** Right where somebody stands, for administrators. Null when the event needs a road and there is none. */
    Site here(Player player, EventSpec spec) {
        Location at = player.getLocation();
        if (spec.place().equals("world")) return everywhere(player);
        List<Location> road = spec.place().equals("road") ? walk(at, at.getYaw()) : List.of();
        return spec.place().equals("road") && road.isEmpty() ? null : new Site(near(at), spec.place(), at, level(at), road);
    }
    private Site everywhere(Player player) { return new Site("", "world", player.getWorld().getSpawnLocation(), level(player.getLocation()), List.of()); }
    private boolean story(World world) { return plugin.getCrownWorld() != null && plugin.getCrownWorld().is(world); }
    private boolean welcome(World world, EventBook book) { return story(world) || book.elsewhere() && world.getEnvironment() == World.Environment.NORMAL; }
    private String near(Location at) { return story(at.getWorld()) ? plugin.getCrownWorld().data().nearestPlace(at.getX(), at.getZ()).name() : ""; }

    // ---- the story map

    private Site clearing(Player player, String kind, EventBook book, List<Site> taken) {
        Map<Location, Double> weights = new LinkedHashMap<>();
        for (EventBook.Spot spot : book.spots()) {
            Location at = middle(player.getWorld(), spot.x(), spot.y(), spot.z());
            if (!busy(spot.area()) && free(at, taken)) weights.put(at, appeal(player, at) * (spot.kind().equals(kind) ? 2 : 1));
        }
        Location at = pick(weights);
        return at == null ? null : new Site(near(at), kind, at, level(at), List.of());
    }
    private Site road(Player player, EventBook book, List<Site> taken) {
        Map<EventBook.Road, Double> weights = new LinkedHashMap<>();
        for (EventBook.Road road : book.roads()) {
            double[] middle = road.middle();
            Location at = middle(player.getWorld(), middle[0], middle[1], middle[2]);
            if (free(at, taken)) weights.put(road, appeal(player, at));
        }
        EventBook.Road road = pick(weights);
        if (road == null) return null;
        List<Location> points = new ArrayList<>();
        for (double[] point : road.points()) points.add(middle(player.getWorld(), point[0], point[1], point[2]));
        // Meet it at the end that is closer.
        if (points.getLast().distanceSquared(player.getLocation()) < points.getFirst().distanceSquared(player.getLocation())) Collections.reverse(points);
        return new Site(near(points.getFirst()), "road", points.getFirst(), level(points.get(points.size() / 2)), points);
    }
    private static Location middle(World world, double x, double y, double z) { return new Location(world, x + .5, y, z + .5); }
    private boolean busy(String area) {
        var crown = plugin.getCrownModule();
        return crown != null && crown.running() && crown.bosses().busy(area);
    }
    /** Nothing in the way, and not on top of another event. */
    private boolean free(Location at, List<Site> taken) {
        return plugin.getCrownWorld().map().open(at.getX(), at.getY(), at.getZ(), MARGIN)
                && taken.stream().noneMatch(site -> !site.everywhere() && site.world().equals(at.getWorld()) && site.distance(at) < 140);
    }
    /** Close by is better than far away. Certain death is no invitation at all. */
    private double appeal(Player player, Location at) {
        Zone zone = plugin.getWorldZoneManager().getZone(at);
        int own = plugin.getPlayerStatsManager().getStats(player).getLevel();
        double fitting = zone.minLevel() > own + 6 ? 0 : zone.maxLevel() < own - 12 ? .35 : 1;
        return fitting / (1 + Math.pow(player.getLocation().distance(at) / 180, 2));
    }
    private <T> T pick(Map<T, Double> weights) {
        weights.values().removeIf(weight -> weight <= 0);
        double left = random.nextDouble() * weights.values().stream().mapToDouble(Double::doubleValue).sum();
        for (var entry : weights.entrySet()) if ((left -= entry.getValue()) <= 0) return entry.getKey();
        return null;
    }

    // ---- everywhere else

    private Site beside(Player player) {
        Location from = player.getLocation();
        for (int i = 0; i < TRIES; i++) {
            Location at = around(from, 14, 30);
            if (at != null && Math.abs(at.getY() - from.getY()) < 12 && quiet(at) && even(at, 3)) return new Site(near(at), "player", at, level(at), List.of());
        }
        return null;
    }
    private Site open(Player player, String kind) {
        for (int i = 0; i < TRIES; i++) {
            Location at = around(player.getLocation(), 56, 120);
            if (at != null && quiet(at) && !lived(at) && even(at, 12)) return new Site("", kind, at, level(at), List.of());
        }
        return null;
    }
    private Site path(Player player) {
        for (int i = 0; i < TRIES; i++) {
            Location at = around(player.getLocation(), 24, 60);
            if (at == null || !quiet(at) || lived(at)) continue;
            List<Location> road = walk(at, random.nextDouble(360));
            if (!road.isEmpty() && road.stream().allMatch(point -> quiet(point) && !lived(point))) return new Site("", "road", at, level(at), road);
        }
        return null;
    }
    private Location around(Location from, double near, double far) {
        double angle = random.nextDouble(Math.PI * 2), distance = random.nextDouble(near, far);
        return Ground.surface(from.getWorld(), from.getX() + Math.sin(angle) * distance, from.getZ() + Math.cos(angle) * distance);
    }
    private boolean quiet(Location at) {
        return at.getWorld().getWorldBorder().isInside(at) && !plugin.getWorldZoneManager().isSafeZone(at) && !plugin.getProtectionAreaManager().isInProtectedArea2D(at)
                && (!story(at.getWorld()) || plugin.getCrownWorld().map().open(at.getX(), at.getY(), at.getZ(), 4));
    }
    /** Chests, furnaces and beds: somebody calls this home, and monsters have no business there. */
    private static boolean lived(Location at) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int x = (at.getBlockX() >> 4) + dx, z = (at.getBlockZ() >> 4) + dz;
            if (!at.getWorld().isChunkLoaded(x, z)) return true;
            Chunk chunk = at.getWorld().getChunkAt(x, z);
            if (chunk != null) for (BlockState state : chunk.getTileEntities(false)) if (state instanceof InventoryHolder || state instanceof Bed) return true;
        }
        return false;
    }
    private static boolean even(Location at, double radius) {
        for (int i = 0; i < 8; i++) if (Ground.near(at.clone().add(Math.sin(i * Math.PI / 4) * radius, 0, Math.cos(i * Math.PI / 4) * radius), 4) == null) return false;
        return true;
    }
    /** A way of about seventy blocks that a cart could take, starting towards a yaw and bending where it has to. Empty when there is none. */
    static List<Location> walk(Location from, double yaw) {
        Location at = Ground.near(from, 3);
        if (at == null) return List.of();
        List<Location> points = new ArrayList<>(List.of(at));
        double heading = Math.toRadians(yaw);
        for (int i = 0; i < 14; i++) {
            Location next = null;
            for (double bend : new double[]{0, .35, -.35, .7, -.7, 1.1, -1.1}) if ((next = stride(at, heading + bend)) != null) { heading += bend; break; }
            if (next == null) return List.of();
            points.add(at = next);
        }
        return points;
    }
    private static Location stride(Location from, double heading) {
        Location at = from;
        for (int i = 0; i < 5 && at != null; i++) at = Ground.near(at.clone().add(-Math.sin(heading), 0, Math.cos(heading)), 1);
        return at;
    }

    /** The place decides, unless the people there have clearly outgrown it. */
    int level(Location at) {
        Zone zone = plugin.getWorldZoneManager().getZone(at);
        int middle = zone == null ? 1 : (zone.minLevel() + zone.maxLevel()) / 2, highest = zone == null ? 1 : zone.maxLevel();
        double people = at.getWorld().getPlayers().stream().filter(player -> WorldEvent.playing(player) && WorldEvent.flat(player.getLocation(), at) < 160)
                .mapToInt(player -> plugin.getPlayerStatsManager().getStats(player).getLevel()).average().orElse(0);
        return Math.clamp(people > highest + 3 ? (int) people - 1 : middle, 1, 60);
    }
}
