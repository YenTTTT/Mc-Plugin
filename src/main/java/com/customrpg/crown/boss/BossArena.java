package com.customrpg.crown.boss;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;

/** The round floor a fight takes place on. Whoever stands on it takes part. */
public record BossArena(Location center, double radius) {
    /** Rooms are not perfectly round, and nobody is sent away for one step. */
    static final double PATIENCE = 2;
    private static final double ABOVE = 10, BELOW = 3;

    public BossArena {
        if (center.getWorld() == null || !(radius >= 4) || radius > 30) throw new IllegalArgumentException("場地的半徑（arena.radius）要在 4 到 30 之間，現在是 " + radius);
        center = center.clone();
    }
    @Override public Location center() { return center.clone(); }
    public World world() { return center.getWorld(); }
    public double floor() { return center.getY(); }
    /** Distance from the middle along the ground. */
    public double distance(Location at) { return Math.hypot(at.getX() - center.getX(), at.getZ() - center.getZ()); }
    public boolean contains(Location at) {
        double up = at.getY() - center.getY();
        return world().equals(at.getWorld()) && distance(at) <= radius + PATIENCE && up >= -BELOW && up <= ABOVE;
    }
    /** A place on the floor. Angle 0 is south (+z) and grows toward east (+x), like everywhere in the effects. */
    public Location at(double angle, double distance) { return center().add(Math.sin(angle) * distance, 0, Math.cos(angle) * distance); }
    /** The same place, or the nearest one that keeps this distance from the rim. */
    public Location inside(Location at, double margin) {
        double distance = distance(at), most = Math.max(0, radius - margin);
        if (distance <= most) return at.clone();
        double share = most / distance;
        var moved = at.clone();
        moved.setX(center.getX() + (at.getX() - center.getX()) * share);
        moved.setZ(center.getZ() + (at.getZ() - center.getZ()) * share);
        return moved;
    }
    /** How far one gets from a place in a direction before the rim. */
    public double toRim(Location from, Vector direction) {
        double length = Math.hypot(direction.getX(), direction.getZ());
        if (length < 1e-9) return 0;
        double x = from.getX() - center.getX(), z = from.getZ() - center.getZ(), dx = direction.getX() / length, dz = direction.getZ() / length;
        double half = x * dx + z * dz, rest = half * half - (x * x + z * z - radius * radius);
        return rest <= 0 ? 0 : Math.max(0, Math.sqrt(rest) - half);
    }
}
