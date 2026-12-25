package com.customrpg.worldevent;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.List;

/**
 * Where an event happens.
 *
 * @param name what people call it, empty in worlds without a map; @param kind battlefield, wild, road, player or world
 * @param level of its monsters; @param road points to walk along, empty for everything that stays in one place
 */
public record Site(String name, String kind, Location at, int level, List<Location> road) {
    public Site { at = at.clone(); road = List.copyOf(road); }
    @Override public Location at() { return at.clone(); }
    public World world() { return at.getWorld(); }
    /** The whole world takes part, no matter where somebody is. */
    public boolean everywhere() { return kind.equals("world"); }
    public double distance(Location other) { return Math.hypot(other.getX() - at.getX(), other.getZ() - at.getZ()); }
}
