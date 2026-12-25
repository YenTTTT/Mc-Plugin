package com.customrpg.talents.runtime;

import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.entity.*;

import java.util.*;
import java.util.function.Consumer;

/**
 * Things players leave standing in the world: machines, sigils, seeds, gates. They exist only in this clock and
 * in their effect, never as blocks. Each player keeps a limited number; placing one more removes the oldest.
 */
public final class Placed<T> {
    public static final class Item<T> {
        public final Cast cast; public final Location at; public final T data; public final long born;
        /** Show the effect of the item with this anchor; it ends together with the item. */
        public final Anchor anchor;
        private long until; private boolean gone;
        private Item(Cast cast, Location at, T data, long now, int ticks) { this.cast = cast; this.at = at.clone(); this.data = data; born = now; until = now + ticks; anchor = new Anchor(VisualStage.v(at)); }
        public Player owner() { return cast.source; }
        public boolean gone() { return gone; }
        /** Keeps the item standing for at least this long from now on. */
        public void renew(long now, int ticks) { until = Math.max(until, now + ticks); }
        public long left(long now) { return Math.max(0, until - now); }
    }
    private final SeriesRuntime series;
    private final Map<UUID, List<Item<T>>> items = new LinkedHashMap<>();
    private Consumer<Item<T>> tick = item -> {}, expired = item -> {};
    Placed(SeriesRuntime series) { this.series = series; }
    /** Runs every tick for every standing item. */
    public Placed<T> onTick(Consumer<Item<T>> action) { tick = action; return this; }
    /** Runs when an item has served its time, not when it is removed, replaced or cancelled. */
    public Placed<T> onExpire(Consumer<Item<T>> action) { expired = action; return this; }

    public Item<T> add(Cast cast, Location at, T data, int max, int ticks) {
        List<Item<T>> own = items.computeIfAbsent(cast.source.getUniqueId(), id -> new ArrayList<>());
        while (own.size() >= Math.max(1, max)) end(own.removeFirst());
        Item<T> made = new Item<>(cast, at, data, series.now(), ticks);
        own.add(made);
        return made;
    }
    /** Standing items of a player, oldest first. */
    public List<Item<T>> of(Player owner) { return List.copyOf(items.getOrDefault(owner.getUniqueId(), List.of())); }
    /** Standing items of a player within a distance of a place, nearest first. */
    public List<Item<T>> near(Player owner, Location at, double radius) {
        return of(owner).stream().filter(i -> i.at.getWorld().equals(at.getWorld()) && i.at.distanceSquared(at) <= radius * radius)
                .sorted(Comparator.comparingDouble(i -> i.at.distanceSquared(at))).toList();
    }
    public void remove(Item<T> item) { List<Item<T>> own = items.get(item.owner().getUniqueId()); if (own != null) own.remove(item); end(item); }
    private void end(Item<T> item) { item.gone = true; item.anchor.end(); }

    void tick(long now) {
        for (var owner : List.copyOf(items.entrySet())) {
            for (Item<T> item : List.copyOf(owner.getValue())) {
                if (item.gone) continue;
                if (!series.alive(item.cast)) { remove(item); continue; }
                if (item.until <= now) { remove(item); series.guarded(item.cast, () -> expired.accept(item)); continue; }
                series.guarded(item.cast, () -> tick.accept(item));
            }
            if (owner.getValue().isEmpty()) items.remove(owner.getKey(), owner.getValue());
        }
    }
    void cancel(Player owner) { List<Item<T>> own = items.remove(owner.getUniqueId()); if (own != null) own.forEach(this::end); }
    void clear() { items.values().forEach(own -> own.forEach(this::end)); items.clear(); }
}
