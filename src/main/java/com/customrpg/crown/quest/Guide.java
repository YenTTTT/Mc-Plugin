package com.customrpg.crown.quest;

import com.customrpg.CustomRPG;
import com.customrpg.crown.*;
import com.customrpg.crown.CrownData.*;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VisualStage;
import com.customrpg.world.Zone;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Supplier;

/**
 * Knows the way. For every player there is one place they want to reach: the goal of the main quest, or something else they
 * follow. The star compass, the arrow in the side panel and the light that only they can see all point there.
 */
public final class Guide implements Listener {
    public enum Leg { GOAL, ENTRANCE, EXIT }
    /** @param at where to walk now; @param leg whether that is the goal, or first the way into or out of a dungeon; @param marked false for prey, which runs about */
    public record Way(String place, Location at, Leg leg, boolean marked) {}
    private record Track(String id, String place, Supplier<Location> at) {}
    private record Doors(Location in, Location out) {}

    private static final String OFF = "guide.off";
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
    private static final double DOORSTEP = 8, PREY = 28, SHOWS = 110, BEAM = 16, HERE = 4;
    private static final int SIGHT = 24, TRIES = 1200;
    private static final long PAUSE = 2500;
    private final CustomRPG plugin;
    private final CrownModule crown;
    private final StarCompass compass;
    private final Map<String, Doors> doors = new HashMap<>();
    private final Map<UUID, Track> tracks = new HashMap<>();
    private final Map<UUID, Way> ways = new HashMap<>();
    private final Map<UUID, Location> needles = new HashMap<>();
    private final Map<UUID, Marker> markers = new HashMap<>();
    private final Map<UUID, Long> asked = new HashMap<>();

    Guide(CustomRPG plugin, CrownModule crown) { this.plugin = plugin; this.crown = crown; compass = new StarCompass(plugin); }
    void start() { reload(); plugin.getServer().getPluginManager().registerEvents(this, plugin); }
    void shutdown() {
        HandlerList.unregisterAll(this);
        markers.values().forEach(Marker::hide);
        markers.clear(); ways.clear(); needles.clear(); tracks.clear(); asked.clear();
    }
    void reload() {
        doors.clear();
        var table = crown.world().read("crown/story.yml").getConfigurationSection("ways");
        for (Place place : crown.data().places().values()) {
            if (place.type() != PlaceType.DUNGEON && place.type() != PlaceType.FINAL_DUNGEON) continue;
            Location in = door(table == null ? null : table.getIntegerList(place.id() + ".in")), out = door(table == null ? null : table.getIntegerList(place.id() + ".out"));
            Location arrive = place.arrive().in(crown.world().world());
            doors.put(place.id(), new Doors(in == null ? arrive : in, out == null ? in == null ? arrive : in : out));
        }
        if (table != null) for (String id : table.getKeys(false)) if (!doors.containsKey(id)) plugin.getLogger().warning("[Crown] story.yml 的 ways." + id + "：地圖上沒有這個副本");
    }
    private Location door(List<Integer> at) { return at == null || at.size() != 3 ? null : new Location(crown.world().world(), at.get(0) + .5, at.get(1), at.get(2) + .5); }

    // ---- where to

    StarCompass compass() { return compass; }
    /** Puts something else before the main quest, such as a side quest. It lasts until {@link #unfollow}, or until the place is null. */
    public void follow(Player player, String id, String place, Supplier<Location> at) {
        tracks.put(player.getUniqueId(), new Track(id, place, at));
        track(player, true);
    }
    /** Back to the main quest. */
    public void unfollow(Player player) { if (tracks.remove(player.getUniqueId()) != null) refresh(player); }
    /** What somebody follows instead of the main quest, or empty. */
    public String followed(Player player) { var track = tracks.get(player.getUniqueId()); return track == null ? "" : track.id; }
    public boolean tracking(Player player) { return !crown.progress().of(player).has(OFF); }
    public void track(Player player, boolean on) {
        if (on) crown.progress().of(player).unmark(OFF); else crown.progress().of(player).mark(OFF);
        refresh(player);
    }
    /** Where this player has to go now, or null when nothing leads them. As of the last second. */
    public Way way(Player player) { return ways.get(player.getUniqueId()); }

    private Way find(Player player) {
        if (!crown.world().is(player.getWorld())) return null;
        Track track = tracks.get(player.getUniqueId());
        if (track != null) {
            Location at = track.at.get();
            if (at != null) return leg(player.getLocation(), track.place, at, true);
            tracks.remove(player.getUniqueId());
        }
        Step step = crown.quests().step(player);
        if (step == null) return null;
        Location here = player.getLocation(), scene = crown.plays().where(player);
        if (scene != null) return leg(here, step.place(), scene, crown.plays().marked(player));
        var monuments = crown.travel().monuments();
        return switch (crown.quests().waiting(player)) {
            case RACE -> leg(here, "命運殿", monuments.middle(true), true);
            case TALENT -> leg(here, "星碑園", monuments.middle(false), true);
            case NONE -> step.goal() == Goal.KILL ? hunt(here, step) : leg(here, step.place(), step.target().in(crown.world().world()), true);
        };
    }
    /** Inside the hunting ground the needle finds the nearest prey, outside of it the ground itself. */
    private Way hunt(Location here, Step step) {
        MobArea area = crown.data().areas().get(step.area());
        if (area.area().contains(here.getX(), here.getY(), here.getZ())) {
            var prey = here.getWorld().getNearbyEntities(here, PREY, 12, PREY, entity -> entity.isValid() && area.id().equals(CrownTags.area(entity)));
            var nearest = prey.stream().map(Entity::getLocation).min(Comparator.comparingDouble(here::distanceSquared));
            if (nearest.isPresent()) return new Way(step.place(), nearest.get(), Leg.GOAL, false);
        }
        Location ground = area.points().stream().map(point -> point.in(here.getWorld())).min(Comparator.comparingDouble(here::distanceSquared)).orElse(step.target().in(here.getWorld()));
        return leg(here, step.place(), ground, !area.area().contains(here.getX(), here.getY(), here.getZ()));
    }
    private Way leg(Location here, String place, Location goal, boolean marked) {
        Place from = dungeon(here), to = dungeon(goal);
        if (from == to) return new Way(place, goal, Leg.GOAL, marked);
        if (from != null) {
            Doors way = doors.get(from.id());
            return new Way(from.name() + "出口", here.distance(way.in) < here.distance(way.out) ? way.in : way.out, Leg.EXIT, true);
        }
        Location in = doors.get(to.id()).in;
        return flat(here, in) <= DOORSTEP ? new Way(place, goal, Leg.GOAL, marked) : new Way(to.name() + "入口", in, Leg.ENTRANCE, true);
    }
    /** The dungeon somebody is in. Above one that has rooms under the ground one is still outside. */
    private Place dungeon(Location at) {
        Zone zone = crown.world().zone(at);
        Place place = crown.data().places().get(zone.area().isEmpty() ? zone.place() : zone.area());
        return place == null || !doors.containsKey(place.id()) || zone.area().isEmpty() && crown.data().areas().containsKey(place.id()) ? null : place;
    }
    private static double flat(Location a, Location b) { return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()); }
    /** An arrow as seen by the player, and how far it is. */
    public static String pointer(Player player, Location goal) {
        Location here = player.getLocation();
        if (!goal.getWorld().equals(here.getWorld())) return "另一個世界";
        double away = flat(here, goal), up = goal.getY() - here.getY();
        if (away < DOORSTEP && Math.abs(up) >= HERE) return (up > 0 ? "上面 " : "下面 ") + Math.round(Math.abs(up)) + " 格";
        if (away < HERE) return "就在這裡";
        double bearing = Math.toDegrees(Math.atan2(here.getX() - goal.getX(), goal.getZ() - here.getZ()));
        return ARROWS[Math.floorMod(Math.round((float) (bearing - here.getYaw()) / 45), 8)] + " " + Math.round(away) + " 格";
    }

    // ---- once a second

    void second() { for (Player player : crown.world().world().getPlayers()) update(player); }
    /** Looks for the way again at once, because something has changed. */
    public void refresh(Player player) {
        update(player);
        if (plugin.getSidebar() != null) plugin.getSidebar().refresh(player);
    }
    private void update(Player player) {
        UUID id = player.getUniqueId();
        Way way = tracking(player) ? find(player) : null;
        if (way == null) ways.remove(id); else ways.put(id, way);
        if (!crown.world().is(player.getWorld())) { unmark(id); return; }
        // Who has nothing left to do is led home.
        Location needle = way == null ? crown.data().spawn().in(player.getWorld()) : way.at, before = needles.get(id);
        if (before == null || before.distanceSquared(needle) > 1) { needles.put(id, needle.clone()); player.setCompassTarget(needle); }
        double away = way == null ? 0 : flat(player.getLocation(), way.at);
        if (way == null || !way.marked || away < HERE || away > SHOWS || !player.getWorld().isPositionLoaded(way.at)) { unmark(id); return; }
        // A character carries a sign of their own over the head; close by that is enough.
        if (away < 10 && way.leg == Leg.GOAL && !tracks.containsKey(id) && crown.quests().waiting(player) == QuestScript.Need.NONE
                && crown.quests().step(player).goal() == Goal.TALK) { unmark(id); return; }
        markers.computeIfAbsent(id, key -> new Marker(plugin, player)).show(way.at, away > BEAM && dungeon(way.at) == null);
    }
    private void unmark(UUID id) { Marker marker = markers.remove(id); if (marker != null) marker.hide(); }
    private void forget(UUID id) { unmark(id); ways.remove(id); needles.remove(id); asked.remove(id); }
    @EventHandler public void onQuit(PlayerQuitEvent event) { forget(event.getPlayer().getUniqueId()); tracks.remove(event.getPlayer().getUniqueId()); }
    @EventHandler public void onWorld(PlayerChangedWorldEvent event) { forget(event.getPlayer().getUniqueId()); }

    // ---- the star compass

    @EventHandler public void onUse(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick() || !compass.is(event.getItem())) return;
        // A lodestone would bind the needle for good.
        event.setUseItemInHand(Event.Result.DENY);
        if (event.getClickedBlock() != null && event.getClickedBlock().getType() == Material.LODESTONE) return;
        light(event.getPlayer());
    }
    /** Draws the next stretch of the way on the ground. */
    public void light(Player player) {
        if (!crown.world().is(player.getWorld())) return;
        Long last = asked.get(player.getUniqueId());
        if (last != null && System.currentTimeMillis() - last < PAUSE) return;
        asked.put(player.getUniqueId(), System.currentTimeMillis());
        if (!tracking(player)) track(player, true); else update(player);
        Way way = way(player);
        Location here = player.getLocation(), goal = way == null ? crown.data().spawn().in(here.getWorld()) : way.at;
        player.sendMessage(Component.text(way == null ? "它現在只認得回家的路。　" : way.place + "　", TextColor.color(0xFFD97A)).append(Component.text(pointer(player, goal), NamedTextColor.GRAY)));
        var from = new WayFinder.Cell(here.getBlockX(), here.getBlockY(), here.getBlockZ());
        var to = new WayFinder.Cell(goal.getBlockX(), goal.getBlockY(), goal.getBlockZ());
        var cells = new WayFinder(new Blocks(here.getWorld()), SIGHT, TRIES).path(from, to);
        if (cells.size() < 3) {
            if (flat(here, goal) > HERE) player.sendMessage(Component.text("光撞到牆就散了。換個位置再問它一次。", NamedTextColor.GRAY));
            return;
        }
        List<V> points = cells.stream().map(cell -> new V(cell.x() + .5 - here.getX(), cell.y() - here.getY(), cell.z() + .5 - here.getZ())).toList();
        if (plugin.getVfxService() != null) plugin.getVfxService().show(player.getUniqueId(), "guide_trail", here, new Vector(0, 0, 1),
                GuideVfx.trail(points, cells.getLast().to(to) < 2), 0, VisualStage.AMBIENT);
    }
    /** The blocks around a player, each looked at only once. */
    private static final class Blocks implements WayFinder.Ground {
        private final World world;
        private final Map<Long, Integer> seen = new HashMap<>();
        private Blocks(World world) { this.world = world; }
        private int look(int x, int y, int z) {
            return seen.computeIfAbsent((x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL, key -> {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return 0;
                Block block = world.getBlockAt(x, y, z);
                String name = block.getType().name();
                if (name.endsWith("LAVA") || name.endsWith("FIRE")) return 0;
                if (block.isPassable() || name.endsWith("_DOOR") || name.endsWith("_GATE")) return 1;
                return name.endsWith("_FENCE") || name.endsWith("_WALL") ? 0 : 2;
            });
        }
        @Override public boolean free(int x, int y, int z) { return look(x, y, z) == 1; }
        @Override public boolean firm(int x, int y, int z) { return look(x, y, z) == 2; }
    }
}
