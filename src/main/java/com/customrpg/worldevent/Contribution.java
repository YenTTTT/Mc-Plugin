package com.customrpg.worldevent;

import java.util.*;

/** Who did how much. Fighting, standing guard, finding and catching all end up here as points. */
public final class Contribution {
    /** Less than this part of an equal share is somebody who walked past. */
    private static final double LEAST = .1;
    private final Map<UUID, Double> points = new LinkedHashMap<>();

    public void add(UUID player, double amount) { if (amount > 0 && Double.isFinite(amount)) points.merge(player, amount, Double::sum); }
    public double of(UUID player) { return points.getOrDefault(player, 0.0); }
    public Set<UUID> players() { return Set.copyOf(points.keySet()); }
    /**
     * What somebody earns: 1 for an equal share, at most a quarter more for the one who carried the others, at least .4 for
     * everybody who really took part, 0 for the rest.
     */
    public double factor(UUID player) {
        double total = points.values().stream().mapToDouble(Double::doubleValue).sum();
        if (total <= 0) return 0;
        double part = of(player) / (total / points.size());
        return part < LEAST ? 0 : Math.clamp(part, .4, 1.25);
    }
}
