package com.customrpg.items.weapon.effect;

import com.customrpg.talents.runtime.*;
import org.bukkit.Location;
import org.bukkit.entity.*;

import java.util.*;
import java.util.function.Predicate;

/** Help that weapon skills lend for a while: less damage taken, harder hits, and walls that enemy projectiles do not pass. */
public final class Wards {
    private record Ward(double less, long until) {}
    private record Rally(double power, long until) {}
    private record Screen(Cast cast, Location center, double radius, Predicate<Location> covers, long until) {}
    private final TalentRuntimes hub;
    private final Map<UUID, Ward> wards = new HashMap<>();
    private final Map<UUID, Rally> rallies = new HashMap<>();
    private final List<Screen> screens = new ArrayList<>();
    Wards(TalentRuntimes hub) { this.hub = hub; }

    /** This player takes a share less. The stronger of two wards counts; the same one is renewed. */
    public void ward(Player player, double less, int ticks) {
        Ward old = wards.get(player.getUniqueId());
        if (old == null || old.until <= hub.now() || old.less <= less) wards.put(player.getUniqueId(), new Ward(less, hub.now() + ticks));
    }
    public double less(Player player) {
        Ward ward = wards.get(player.getUniqueId());
        return ward == null || ward.until <= hub.now() ? 0 : ward.less;
    }
    /** Every ordinary hit of this player deals this much more, in seconds of reference DPS. */
    public void rally(Player player, double power, int ticks) { rallies.put(player.getUniqueId(), new Rally(power, hub.now() + ticks)); }
    double rally(Player player) {
        Rally rally = rallies.get(player.getUniqueId());
        return rally == null || rally.until <= hub.now() ? 0 : rally.power;
    }
    /** Arrows and spells of enemies vanish at every place the test accepts, up to a distance from the center. */
    public void screen(Cast cast, Location center, double radius, int ticks, Predicate<Location> covers) {
        screens.add(new Screen(cast, center.clone(), radius, covers, hub.now() + ticks));
    }

    void tick() {
        long now = hub.now();
        wards.values().removeIf(ward -> ward.until <= now);
        rallies.values().removeIf(rally -> rally.until <= now);
        screens.removeIf(screen -> screen.until <= now || screen.cast.stopped() || !hub.usable(screen.cast.source));
        for (Screen screen : screens) {
            Predicate<Location> inside = at -> at.getWorld().equals(screen.center.getWorld()) && at.distanceSquared(screen.center) <= screen.radius * screen.radius && screen.covers.test(at);
            if (hub.plugin().getMonsterCombat() != null) hub.plugin().getMonsterCombat().stopMissiles(inside);
            for (Entity entity : screen.center.getWorld().getNearbyEntities(screen.center, screen.radius, screen.radius, screen.radius))
                if (entity instanceof Projectile shot && SeriesRuntime.catchable(shot) && shot.getShooter() instanceof LivingEntity shooter && hub.targeting().enemy(screen.cast.source, shooter) && inside.test(shot.getLocation())) shot.remove();
        }
    }
    void cancel(Player player) {
        wards.remove(player.getUniqueId()); rallies.remove(player.getUniqueId());
        screens.removeIf(screen -> screen.cast.source.equals(player));
    }
    void clear() { wards.clear(); rallies.clear(); screens.clear(); }
}
