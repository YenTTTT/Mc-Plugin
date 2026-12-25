package com.customrpg.equipment.effect;

import com.customrpg.equipment.GearEffect;
import com.customrpg.equipment.GearKind;
import com.customrpg.vfx.Anchor;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.*;

/** One player with everything that works for them, and what it remembers. */
final class Worn {
    /** What one effect remembers. It outlives taking the piece off, so putting it on again gives nothing back early. */
    static final class State {
        /** When it may work again, and until when it works now. */
        long next, until, since;
        int count;
        double sum;
        boolean flag;
        Anchor anchor;
        final Deque<Long> times = new ArrayDeque<>();
        final Set<Object> met = new HashSet<>();
        void end() { if (anchor != null) anchor.end(); anchor = null; }
    }
    private static final int FIGHT = 160, LONG_AGO = -100_000;
    final Player player;
    /** By where it comes from: an accessory, or a set and its step. */
    Map<String, GearEffect> effects = Map.of();
    private final Map<String, State> states = new HashMap<>();
    /** When the player last dealt or took a blow, last did something to others, last moved, and last showed a sign of a harder blow. */
    long fight = LONG_AGO, acted = LONG_AGO, moved, sign;
    /** The last foe struck by hand, and the last one struck by hand or by a skill. */
    LivingEntity target, struck;
    double speed, push, haste = 1;
    private double x, z;

    Worn(Player player, long now) { this.player = player; moved = now; }
    State state(String origin) { return states.computeIfAbsent(origin, key -> new State()); }
    Collection<State> states() { return states.values(); }
    boolean fighting(long now) { return now - fight < FIGHT; }
    void look(long now) {
        Location at = player.getLocation();
        if (Math.abs(at.getX() - x) + Math.abs(at.getZ() - z) < .003) return;
        x = at.getX(); z = at.getZ(); moved = now;
    }
    /** The sum of one number over every effect of a kind. */
    double sum(GearKind kind, String key) {
        double sum = 0;
        for (GearEffect effect : effects.values()) if (effect.kind() == kind) sum += effect.value(key);
        return sum;
    }
    /** The part that is left when several reductions follow each other. */
    double left(GearKind kind, String key) {
        double left = 1;
        for (GearEffect effect : effects.values()) if (effect.kind() == kind) left *= 1 - effect.value(key);
        return left;
    }
    double health() { return player.getHealth() / Math.max(.01, player.getMaxHealth()); }
}
