package com.customrpg.crown.quest;

import java.util.*;

/** Finds a way on foot around houses and walls, about as far as one can see. */
final class WayFinder {
    /** What the finder has to know about a block. */
    interface Ground {
        /** A body passes through, such as air, grass or a door. */
        boolean free(int x, int y, int z);
        /** Feet can rest on top of it. */
        boolean firm(int x, int y, int z);
    }
    record Cell(int x, int y, int z) {
        double to(Cell other) { return Math.hypot(x - other.x, z - other.z) + Math.abs(y - other.y) * .3; }
    }
    private record Step(Cell cell, Step before, double cost, double guess) {}
    private static final int DROP = 3;
    private final Ground ground;
    private final int reach, tries;

    /** @param reach how many blocks away from the start the way may end; @param tries cells looked at before it gives up */
    WayFinder(Ground ground, int reach, int tries) { this.ground = ground; this.reach = reach; this.tries = tries; }

    private boolean stand(int x, int y, int z) { return ground.firm(x, y - 1, z) && ground.free(x, y, z) && ground.free(x, y + 1, z); }
    /** The cells from the start to the goal, or to the place nearest to it. Only the start when there is no way at all. */
    List<Cell> path(Cell from, Cell goal) {
        Cell start = from;
        // On a slab or on stairs the feet are in the block itself.
        for (int up : new int[]{0, 1, -1, -2, -3}) if (stand(from.x, from.y + up, from.z)) { start = new Cell(from.x, from.y + up, from.z); break; }
        var open = new PriorityQueue<Step>(Comparator.comparingDouble(step -> step.cost + step.guess));
        Map<Cell, Double> known = new HashMap<>();
        Step best = new Step(start, null, 0, start.to(goal));
        open.add(best);
        known.put(start, 0.0);
        for (int i = 0; i < tries && !open.isEmpty(); i++) {
            Step step = open.poll();
            if (step.guess < best.guess) best = step;
            if (step.guess < 1.5 || step.cell.to(start) >= reach) { best = step; break; }
            if (step.cost > known.get(step.cell)) continue;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (dx != 0 || dz != 0) {
                Cell next = next(step.cell, dx, dz);
                if (next == null) continue;
                double cost = step.cost + Math.hypot(dx, dz) + Math.abs(next.y - step.cell.y) * .4;
                if (cost >= known.getOrDefault(next, Double.MAX_VALUE)) continue;
                known.put(next, cost);
                open.add(new Step(next, step, cost, next.to(goal)));
            }
        }
        var cells = new ArrayDeque<Cell>();
        for (Step step = best; step != null; step = step.before) cells.addFirst(step.cell);
        return List.copyOf(cells);
    }
    private Cell next(Cell at, int dx, int dz) {
        int x = at.x + dx, z = at.z + dz;
        if (dx != 0 && dz != 0 && !(passable(at, dx, 0) && passable(at, 0, dz))) return null;
        if (ground.free(at.x, at.y + 2, at.z) && stand(x, at.y + 1, z)) return new Cell(x, at.y + 1, z);
        if (!passable(at, dx, dz)) return null;
        for (int down = 0; down <= DROP; down++) {
            if (stand(x, at.y - down, z)) return new Cell(x, at.y - down, z);
            if (!ground.free(x, at.y - down, z)) return null;
        }
        return null;
    }
    private boolean passable(Cell at, int dx, int dz) { return ground.free(at.x + dx, at.y, at.z + dz) && ground.free(at.x + dx, at.y + 1, at.z + dz); }
}
