package com.customrpg.world;

public record DistanceZone(String id, String name, double minDistance, double maxDistance,
                           int minLevel, int maxLevel) {
    public DistanceZone {
        if (!Double.isFinite(minDistance) || !Double.isFinite(maxDistance)
                || minDistance < 0 || maxDistance <= minDistance || minLevel < 1 || maxLevel < minLevel) {
            throw new IllegalArgumentException("config/world_zones.yml 的 zones." + id + "：min-distance 要從 0 起、比 max-distance 小，level-min 要從 1 起、不超過 level-max");
        }
    }

    public int baseLevel(double distance) {
        double progress = Math.clamp((distance - minDistance) / (maxDistance - minDistance), 0.0, 1.0);
        return (int) Math.round(minLevel + progress * (maxLevel - minLevel));
    }

    public int clampLevel(int level) {
        return Math.clamp(level, minLevel, maxLevel);
    }
}
