package com.customrpg.talents.series.tech;

import org.bukkit.entity.Player;

import java.util.*;

/** What happens on the two pads of a gate. Pad 0 is the machine itself, pad 1 its far end. */
final class Gate {
    /** Ticks of crouching before it takes somebody along, ticks between two shocks of one enemy, and how far from its middle a pad works. */
    static final int CHARGE = 12, PAUSE = 40;
    static final double PAD = 1.1, REACH = 1.8;
    /** One enemy never takes more than so many times the power from the pads and the cable between them. */
    static final double LIMIT = 1.4;
    static final class Rider { final Player who; final int pad; int charge; Rider(Player who, int pad) { this.who = who; this.pad = pad; } }

    final Map<UUID, Rider> riders = new LinkedHashMap<>();
    final Map<UUID, Long> rested = new HashMap<>(), shocked = new HashMap<>();
    final Map<UUID, Double> taken = new HashMap<>();
    private final double limit;
    /** How many left from each pad, and how many came out there. */
    final int[] left = new int[2], came = new int[2];

    Gate(double power) { limit = power * LIMIT; }
    /** What may still be taken of this much. */
    double spend(UUID target, double k) {
        double had = taken.getOrDefault(target, 0.0), given = Math.max(0, Math.min(k, limit - had));
        taken.put(target, had + given);
        return given;
    }
}
