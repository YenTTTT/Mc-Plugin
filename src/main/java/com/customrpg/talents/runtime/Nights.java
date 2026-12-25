package com.customrpg.talents.runtime;

import org.bukkit.Server;
import org.bukkit.entity.Player;

import java.util.*;

/** Midnight in the eyes of single players, whatever the hour is for everybody else. */
public final class Nights {
    private static final long MIDNIGHT = 18000;
    private record Dark(long offset, boolean relative, long until) {}
    private final Map<UUID, Dark> dark = new HashMap<>();
    private final Server server;
    private long now;
    Nights(Server server) { this.server = server; }

    public void darken(Player player, int ticks) {
        Dark old = dark.get(player.getUniqueId());
        long until = now + ticks;
        dark.put(player.getUniqueId(), old == null ? new Dark(player.getPlayerTimeOffset(), player.isPlayerTimeRelative(), until) : new Dark(old.offset, old.relative, Math.max(old.until, until)));
        if (old == null) player.setPlayerTime(MIDNIGHT, false);
    }
    /** Nobody else may set this player's clock now. */
    public boolean holds(Player player) { return dark.containsKey(player.getUniqueId()); }
    public void restore(Player player) {
        Dark before = dark.remove(player.getUniqueId());
        if (before != null) player.setPlayerTime(before.offset, before.relative);
    }
    void tick(long tick) { now = tick; end(night -> night.until <= now); }
    void clear() { end(night -> true); }
    private void end(java.util.function.Predicate<Dark> which) {
        for (var entry : List.copyOf(dark.entrySet())) {
            if (!which.test(entry.getValue())) continue;
            Player player = server.getPlayer(entry.getKey());
            if (player == null) dark.remove(entry.getKey()); else restore(player);
        }
    }
}
