package com.customrpg.talents.series.sukuna;

import com.customrpg.talents.runtime.Cast;
import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;

import java.util.*;

/** A thin line around somebody who walks. It knows who stands inside, who has just crossed it, and how often it has answered each of them. */
final class Circle {
    /** Ticks until the line is closed. Before that it cuts nobody. */
    static final int DRAWN = 6;
    final Cast cast; final Anchor middle; final CircleVfx.Scene scene = new CircleVfx.Scene();
    final double radius; final long since, until;
    private final int times, pause;
    private final Set<UUID> inside = new HashSet<>();
    private final Map<UUID, Integer> met = new LinkedHashMap<>();
    private final Map<UUID, Long> ready = new HashMap<>();
    private Location at;

    Circle(Cast cast, Location at, long now) {
        this.cast = cast; middle = new Anchor(new V(at.getX(), at.getY(), at.getZ()));
        radius = cast.value("radius"); times = cast.count("times"); pause = cast.ticks("pause"); since = now; until = now + cast.ticks("duration");
        move(at);
    }
    void move(Location to) { at = to; middle.move(new V(to.getX(), to.getY(), to.getZ())); }
    Location at() { return at; }
    boolean closed(long now) { return now - since > DRAWN; }
    int left(long now) { return (int) Math.max(0, until - now); }
    boolean holds(LivingEntity body) {
        Location to = body.getLocation();
        return Math.hypot(to.getX() - at.getX(), to.getZ() - at.getZ()) <= radius && Math.abs(to.getY() - at.getY()) <= 3;
    }
    /** Those who changed sides since the last look, in either direction. Whoever stands inside when the line closes counts as well. */
    List<LivingEntity> crossed(List<LivingEntity> near) {
        List<LivingEntity> found = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (LivingEntity body : near) {
            seen.add(body.getUniqueId());
            if (holds(body) ? inside.add(body.getUniqueId()) : inside.remove(body.getUniqueId())) found.add(body);
        }
        inside.retainAll(seen);
        return found;
    }
    /** The place of this body among those the line has met, or -1 while it lets the body go. */
    int answer(LivingEntity body, long now) {
        UUID id = body.getUniqueId();
        if (met.getOrDefault(id, 0) >= times || ready.getOrDefault(id, 0L) > now) return -1;
        met.merge(id, 1, Integer::sum); ready.put(id, now + pause);
        return List.copyOf(met.keySet()).indexOf(id);
    }
    void end() { middle.end(); }
}
