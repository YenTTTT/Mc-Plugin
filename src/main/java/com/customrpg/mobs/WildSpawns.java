package com.customrpg.mobs;

import com.customrpg.CustomRPG;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Enemy;
import org.bukkit.event.*;
import org.bukkit.event.entity.CreatureSpawnEvent;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

/** In worlds without the story map, some of the monsters that vanilla puts somewhere are ours instead. */
public final class WildSpawns implements Listener {
    private static final double SHARE = .35;
    private static final int SEA = 62, ROOF = 8;
    /** No sun shines here, so it does not matter what time it is. */
    private static final Set<String> DARK = Set.of("cave", "nether", "end");
    private final CustomRPG plugin;
    private final Function<Location, String> biome;
    public WildSpawns(CustomRPG plugin) { this(plugin, at -> at.getBlock().getBiome().getKey().getKey()); }
    /** @param biome name of the biome at a place */
    WildSpawns(CustomRPG plugin, Function<Location, String> biome) { this.plugin = plugin; this.biome = biome; }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        Location at = event.getLocation();
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL || !(event.getEntity() instanceof Enemy)
                || plugin.getCrownWorld().is(at.getWorld()) || ThreadLocalRandom.current().nextDouble() >= SHARE) return;
        MobKind kind = choose(place(at), at.getWorld().isDayTime());
        // The level is that of the place, even when the story knows this monster only as a stronger one.
        if (kind != null && plugin.getMobManager().spawnReservedMob(kind.id(), at, plugin.getWorldZoneManager().rollLevel(at), mob -> {
            mob.setPersistent(false);
            mob.setRemoveWhenFarAway(true);
        }) != null) event.setCancelled(true);
    }
    private MobKind choose(String place, boolean day) {
        var fitting = plugin.getMobManager().kinds().wild().stream().filter(kind -> fits(kind.wild(), place, day)).toList();
        int left = fitting.isEmpty() ? 0 : ThreadLocalRandom.current().nextInt(fitting.stream().mapToInt(kind -> kind.wild().weight()).sum());
        for (MobKind kind : fitting) if ((left -= kind.wild().weight()) < 0) return kind;
        return null;
    }
    static boolean fits(MobKind.Wild wild, String place, boolean day) {
        return wild.where().contains(place) && (DARK.contains(place) || wild.when().equals("any") || wild.when().equals("day") == day);
    }

    String place(Location at) {
        World world = at.getWorld();
        if (world.getEnvironment() == World.Environment.NETHER) return "nether";
        if (world.getEnvironment() == World.Environment.THE_END) return "end";
        if (at.getBlockY() < Math.min(SEA, world.getHighestBlockYAt(at) - ROOF)) return "cave";
        return country(biome.apply(at));
    }
    /** @param biome such as snowy_taiga; the first word that fits decides */
    static String country(String biome) {
        if (has(biome, "snowy", "frozen", "ice_", "jagged") || biome.equals("grove")) return "snow";
        if (has(biome, "ocean", "river", "beach", "shore")) return "ocean";
        if (has(biome, "desert", "badlands")) return "desert";
        if (has(biome, "swamp")) return "swamp";
        if (has(biome, "jungle")) return "jungle";
        if (has(biome, "peaks", "slopes", "windswept", "cherry")) return "mountain";
        return has(biome, "forest", "taiga", "garden") ? "forest" : "plains";
    }
    private static boolean has(String biome, String... words) { return Arrays.stream(words).anyMatch(biome::contains); }
}
