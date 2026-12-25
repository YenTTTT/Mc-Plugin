package com.customrpg.talents.runtime;

import org.bukkit.entity.Player;

import java.util.*;

/** A store each player fills by fighting and spends on skills: pressure, aura, blood. It drains when left alone. */
public final class Gauge {
    private static final class Store { double value; long touched; }
    private final SeriesRuntime series;
    private final double max, drain;
    private final int patience;
    private final Map<UUID, Store> stores = new HashMap<>();
    Gauge(SeriesRuntime series, double max, int patience, double drain) { this.series = series; this.max = max; this.patience = patience; this.drain = drain; }
    public double max() { return max; }
    public double get(Player player) { Store store = stores.get(player.getUniqueId()); return store == null ? 0 : store.value; }
    public double share(Player player) { return get(player) / max; }
    /** Returns the new value. */
    public double add(Player player, double amount) {
        Store store = stores.computeIfAbsent(player.getUniqueId(), id -> new Store());
        store.value = Math.clamp(store.value + amount, 0, max); store.touched = series.now();
        return store.value;
    }
    /** Spends up to this amount and returns what there was to spend. */
    public double take(Player player, double amount) {
        Store store = stores.get(player.getUniqueId());
        if (store == null) return 0;
        double spent = Math.min(store.value, amount);
        store.value -= spent;
        return spent;
    }
    void tick(long now) {
        for (var iterator = stores.values().iterator(); iterator.hasNext(); ) {
            Store store = iterator.next();
            if (now - store.touched > patience) store.value -= drain / 20;
            if (store.value <= 0) iterator.remove();
        }
    }
    void cancel(Player player) { stores.remove(player.getUniqueId()); }
    void clear() { stores.clear(); }
}
