package com.customrpg.players;

import java.util.List;

/**
 * The attributes a skill grows with. Every skill may use whichever of the four that hurt is highest, so no way of spending points
 * is wrong for it. A mixed one also adds two attributes together and takes that when it comes to more.
 */
public record Scaling(List<Stat> mixed) {
    public static final Scaling BEST = new Scaling(List.of());
    /** Vitality and defence already keep their owner alive, so here they count half. */
    public static final double HALF = .5;
    private static final List<Stat> HURT = List.of(Stat.STRENGTH, Stat.MAGIC, Stat.AGILITY, Stat.SPIRIT);

    public Scaling {
        mixed = List.copyOf(mixed);
        if (!mixed.isEmpty() && (mixed.size() != 2 || mixed.get(0) == mixed.get(1) || HURT.stream().noneMatch(mixed::contains)))
            throw new IllegalArgumentException("要寫兩種不同的屬性，其中至少一種是 strength、magic、agility 或 spirit");
    }
    public static Scaling of(Stat first, Stat second) { return new Scaling(List.of(first, second)); }
    /** What fits something that gives these attributes, such as the skill of a weapon. */
    public static Scaling suiting(List<Stat> gives) { return gives.size() == 2 && gives.stream().anyMatch(HURT::contains) ? new Scaling(gives) : BEST; }

    /** The highest of the four attributes that hurt, with everything race, equipment and weapon add. */
    public static Stat best(PlayerStats stats) {
        Stat best = HURT.getFirst();
        for (Stat stat : HURT) if (stat.total(stats) > best.total(stats)) best = stat;
        return best;
    }
    /** How many points count for this player. */
    public double points(PlayerStats stats) { return Math.max(best(stats).total(stats), together(stats)); }
    /** Whether the two together are what counts, and not a third one that is higher than both. */
    public boolean adds(PlayerStats stats) { return !mixed.isEmpty() && together(stats) >= best(stats).total(stats); }
    /** Whether a point more in this attribute could ever make the skill stronger, apart from being the highest. */
    public boolean uses(Stat stat) { return mixed.contains(stat); }
    private double together(PlayerStats stats) { return mixed.stream().mapToDouble(stat -> stat.total(stats) * share(stat)).sum(); }
    private static double share(Stat stat) { return HURT.contains(stat) ? 1 : HALF; }

    /** For texts: 「魔法＋精神」, 「力量＋一半體力」, or the highest one. */
    public String label() {
        return mixed.isEmpty() ? "最高的屬性" : word(mixed.get(0)) + "＋" + word(mixed.get(1));
    }
    private static String word(Stat stat) { return (share(stat) < 1 ? "一半" : "") + stat.label; }
}
