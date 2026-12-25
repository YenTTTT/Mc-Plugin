package com.customrpg.talents.series.assassin;

import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.entity.*;

import java.util.*;

/** A man of straw in its owner's clothes: first at their back, waiting for a blow, then left standing for the monsters. */
final class Straw {
    /** How far behind its owner it stands. */
    static final double BEHIND = 1.3;
    final Cast cast; final Anchor anchor; final long until;
    /** Somebody struck; the change of places follows on the next tick. */
    boolean struck;
    private final List<Mob> fooled = new ArrayList<>();
    private Location stand;

    Straw(Cast cast, Anchor anchor, long until) { this.cast = cast; this.anchor = anchor; this.until = until; }
    boolean ready(long now) { return stand == null && anchor.phase == StrawVfx.CARRIED && now <= until; }
    boolean fools(Entity monster) { return fooled.stream().anyMatch(mob -> mob.equals(monster)); }

    /** Nobody struck: it stays where it is, and whoever hunted its owner takes it for them. */
    void plant(Location at, List<Mob> hunters) {
        stand = at; anchor.phase = StrawVfx.PLANTED; anchor.move(VisualStage.v(at));
        fooled.addAll(hunters); fooled.forEach(mob -> mob.setTarget(null));
    }
    /** Every tick while it stands. */
    void tick(int age) {
        anchor.value *= .86;
        fooled.removeIf(mob -> mob.isDead() || !mob.isValid() || mob.getTarget() != null);
        if (age % 10 == 0) AssassinSeries.lead(fooled, stand);
        if (age % 20 == 10) for (Mob mob : fooled) if (mob.getLocation().getWorld().equals(stand.getWorld()) && mob.getLocation().distance(stand) < 2.4 + mob.getWidth() / 2) { mob.swingMainHand(); anchor.value = 1; }
    }
    /** Whoever still believes in it remembers whom it was after. */
    void end() {
        Player owner = cast.source;
        for (Mob mob : fooled) if (!mob.isDead() && mob.isValid() && mob.getTarget() == null && !owner.isDead() && owner.isOnline() && mob.getWorld().equals(owner.getWorld()) && mob.getLocation().distance(owner.getLocation()) < 24) mob.setTarget(owner);
        fooled.clear(); anchor.end();
    }
}
