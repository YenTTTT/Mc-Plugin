package com.customrpg.crown.quest.play;

import org.bukkit.Location;
import org.bukkit.entity.Mob;

import java.util.List;
import java.util.function.IntConsumer;

/** Somebody on the way from point to point. Whatever stands in the way holds them up, but not for ever. */
public final class Way {
    /** Whoever does not get STEP blocks away from where they were within STUCK ticks needs help. Even a wall of shields is faster than that. */
    private static final int THINK = 6, STUCK = 60;
    private static final double CLOSE = 2.2, STEP = .8;
    private final Mob walker;
    private final List<Location> points;
    private final double pace;
    private IntConsumer passed = point -> {};
    private int next, age, still;
    private Location mark;
    /** @param walker its own will should be gone, see {@link Play#lead} */
    public Way(Mob walker, double pace, List<Location> points) { this.walker = walker; this.pace = pace; this.points = List.copyOf(points); mark = walker.getLocation(); }
    /** Told with the number of every point that is reached. */
    public Way onPoint(IntConsumer action) { passed = action; return this; }

    public Mob walker() { return walker; }
    public boolean arrived() { return next >= points.size(); }
    /** The point it is walking to. */
    public Location next() { return points.get(Math.min(next, points.size() - 1)); }
    /** Call it every other tick. @return true once, on arrival */
    public boolean tick() {
        if (arrived() || !walker.isValid()) return false;
        Location at = walker.getLocation(), goal = points.get(next);
        if (flat(mark, at) < STEP) still += 2; else { mark = at; still = 0; }
        boolean near = flat(at, goal) < CLOSE;
        if (near || still > STUCK) {
            if (!near) walker.teleport(goal);
            mark = walker.getLocation();
            still = 0;
            passed.accept(next++);
            if (arrived()) return true;
            age = 0;
        }
        if (age % THINK == 0) walker.getPathfinder().moveTo(points.get(next), pace);
        age += 2;
        return false;
    }
    private static double flat(Location from, Location to) { return Math.hypot(from.getX() - to.getX(), from.getZ() - to.getZ()); }
}
