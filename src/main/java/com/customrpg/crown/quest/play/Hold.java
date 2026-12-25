package com.customrpg.crown.quest.play;

import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxRuntime.Canvas;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;

/** Work that gets done while somebody stays beside it. More hands are faster, and left alone it slowly comes undone. */
public final class Hold {
    private static final double HAND = .35, UNDO = .25, HEIGHT = 2.5;
    private static final int HANDS = 4;
    private final Location at;
    private final double radius;
    private final int ticks;
    private double done;
    private List<Player> busy = List.of();
    /** @param ticks how long somebody alone needs */
    public Hold(Location at, double radius, int ticks) { this.at = at.clone(); this.radius = radius; this.ticks = ticks; }

    public Location at() { return at.clone(); }
    /** 0 to 1. */
    public double part() { return Math.min(1, done / ticks); }
    public boolean over() { return done >= ticks; }
    /** From the beginning. */
    public void reset() { done = 0; }
    /** Those who were at it the last time. */
    public List<Player> busy() { return busy; }
    /** Call it every other tick. @return true once, when the work is done */
    public boolean tick(Collection<Player> people) {
        if (over()) return false;
        busy = people.stream().filter(player -> {
            Location here = player.getLocation();
            return Math.hypot(here.getX() - at.getX(), here.getZ() - at.getZ()) <= radius && Math.abs(here.getY() - at.getY()) <= HEIGHT;
        }).toList();
        done = busy.isEmpty() ? Math.max(0, done - 2 * UNDO) : done + 2 * (1 + HAND * (Math.min(HANDS, busy.size()) - 1));
        return over();
    }
    /** 16 slots. The ring in which one has to stand. @param where in the picture */
    public void draw(Canvas canvas, int slot, V where, int age) { if (!over()) PlayVfx.dial(canvas, slot, where, radius, part(), age); }
}
