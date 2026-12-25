package com.customrpg.world;

/**
 * Where somebody stands: what the place is called, how strong its monsters are and whether anybody may fight there.
 *
 * @param place id of the settlement, dungeon or ruin on the crown map, empty elsewhere
 * @param area id of the monster area, empty when none claims the spot
 */
public record Zone(String id, String name, Kind kind, int minLevel, int maxLevel, String place, String area) {
    public enum Kind {
        TOWN("安全區域"), CAMP("安全區域"), HUNTING("獵場"), DUNGEON("副本"), BOSS("首領"), BATTLEFIELD("戰場"), RUIN("廢墟"), WILD("野外");
        public final String label;
        Kind(String label) { this.label = label; }
    }
    public Zone {
        if (minLevel < 1 || maxLevel < minLevel) throw new IllegalArgumentException("區域 " + id + " 的等級不對，要從 1 起、最低不超過最高，現在是 " + minLevel + " 到 " + maxLevel);
    }
    public boolean safe() { return kind == Kind.TOWN || kind == Kind.CAMP; }
    public int clampLevel(int level) { return Math.clamp(level, minLevel, maxLevel); }
}
