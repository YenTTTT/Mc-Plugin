package com.customrpg.talents.series.earth;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath.Frame;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

/** What every skill of the branch stands on: pressure, which makes it bigger, and the stones it leaves, moves and breaks. */
abstract class EarthGround extends SeriesRuntime {
    /** What one skill can spend, and how many standing stones it can break. */
    static final double SURGE = 30;
    static final int BREAKS = 2, STONES = 4, STONE_TICKS = 200;
    private static final double THROW = 9, SHARD = .12;
    /** An effect may not run forever; the next stone after this time begins a new one. A field nobody has drawn for so long is gone. */
    private static final int RENEW = 5000, LOST = 20;

    /** Everything one player has standing is one effect, or five stones alone would take half of the stage. */
    private static final class Yard {
        final EarthVfx.Field field; final Anchor at; final long since; int frames; long drawn;
        Yard(EarthVfx.Field field, Anchor at, long now) { this.field = field; this.at = at; since = drawn = now; }
    }

    final Gauge pressure = store(100, 200, 6);
    final Placed<EarthVfx.Stone> stones = placed();
    private final Map<UUID, Yard> yards = new HashMap<>();

    EarthGround(TalentRuntimes hub) { super(hub, TalentBranch.EARTH); }

    /** Fills the store of a player. */
    abstract void load(Player player, double points);
    /** Spends pressure on a bigger version of a skill. 0 is the plain one, 1 the biggest. */
    final double surge(Cast cast) { return pressure.take(cast.source, SURGE) / SURGE; }
    static double power(Cast cast, double surge) { return cast.power() * (.85 + .35 * surge); }

    // ---- standing stones

    final Placed.Item<EarthVfx.Stone> raise(Cast cast, Location at, Vector facing, EarthVfx.Kind kind) { return raise(cast, at, facing, kind, false); }
    /** A dropped stone is there at once; the others come up out of the ground. */
    final Placed.Item<EarthVfx.Stone> raise(Cast cast, Location at, Vector facing, EarthVfx.Kind kind, boolean dropped) {
        int most = STONES + (knows(cast.source, "earth_monolith") ? 1 : 0);
        // Two stones in one spot would look like one and hide each other.
        stones.near(cast.source, at, .9).forEach(stones::remove);
        var item = stones.add(cast, at, new EarthVfx.Stone(kind, Frame.facing(v(at), v(facing), 0), dropped), most, standsFor(cast.source));
        yard(cast.source).add(item.anchor, item.data);
        return item;
    }
    final int standsFor(Player player) { return STONE_TICKS + (int) (passive(player, "earth_monolith", "linger", 0) * 20); }
    /** A stone bursts and throws pieces at up to three enemies near it. */
    final void shatter(Cast cast, Placed.Item<EarthVfx.Stone> item, double k) {
        if (item.gone()) return;
        List<LivingEntity> near = targeting.around(cast.source, item.at, THROW, 5).stream().limit(3).toList();
        item.data.burst(near.stream().map(t -> item.data.frame.local(v(Targeting.chest(t)))).toList());
        stones.remove(item);
        later(cast, EarthVfx.Standing.FLIGHT, () -> hitAll(cast, near, k));
    }
    /** Breaks stones around a place until this cast has broken its share. */
    final void shatter(Cast cast, Location at, double radius, Set<Object> broken) {
        for (var item : stones.near(cast.source, at, radius)) {
            if (broken.size() >= BREAKS) return;
            if (item.cast != cast && broken.add(item)) shatter(cast, item, cast.power() * SHARD);
        }
    }
    /** Called when a stone is torn out. What comes back is told about the stone it has become where it lands. */
    abstract Consumer<Placed.Item<EarthVfx.Stone>> torn(Placed.Item<EarthVfx.Stone> item);

    private EarthVfx.Field yard(Player player) {
        Yard old = yards.get(player.getUniqueId());
        if (old != null && !old.at.ended() && now() - old.since < RENEW && now() - old.drawn < LOST) return old.field;
        if (old != null) old.at.end();
        Cast cast = proc(player, null);
        Anchor at = follow(cast, player, 0);
        EarthVfx.Field field = new EarthVfx.Field(at, old == null ? null : old.field);
        yards.put(player.getUniqueId(), new Yard(field, at, now()));
        show(cast, player.getLocation(), new Vector(0, 0, 1), field, com.customrpg.vfx.VisualStage.SKILL);
        return field;
    }
    @Override protected void onTick(long now) {
        for (Yard yard : yards.values()) if (yard.field.frames != yard.frames) { yard.frames = yard.field.frames; yard.drawn = now; }
        yards.values().removeIf(yard -> { if (!yard.field.empty()) return false; yard.at.end(); return true; });
    }
    @Override protected void onCancel(Player player) { Yard yard = yards.remove(player.getUniqueId()); if (yard != null) yard.at.end(); }
    @Override protected void onClear() { yards.values().forEach(yard -> yard.at.end()); yards.clear(); }

    /** A free spot to the left or right of somebody, or their own. */
    final Location beside(Player player, Vector way) {
        for (int side = 1; side >= -1; side -= 2) {
            Vector off = left(way).multiply(side);
            if (targeting.reach(player.getLocation().add(0, .8, 0), off, 2) < 1.95) continue;
            Location floor = targeting.ground(player.getLocation().add(off.multiply(1.6)).add(way.clone().multiply(.6)));
            if (floor != null) return floor;
        }
        return targeting.ground(player.getLocation());
    }
    static Vector left(Vector way) { return new Vector(way.getZ(), 0, -way.getX()); }
}
