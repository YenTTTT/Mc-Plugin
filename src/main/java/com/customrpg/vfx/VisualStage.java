package com.customrpg.vfx;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.UUID;

/** Where combat code sends its choreography. Showing something never changes the outcome of a fight. */
public interface VisualStage {
    /** Priorities decide what gives way when a player has too much on screen. */
    int AMBIENT = 0, STATUS = 1, SKILL = 2, ULTIMATE = 3;

    /** Starts an effect at a world position, with local +z along the direction. Null when there is no room for it. */
    UUID show(Player owner, String skill, Location origin, Vector direction, VfxRuntime.Effect effect, int delay, int priority);
    /** Removes every combat effect of one player. */
    void cancel(Player owner);
    /** The same for a monster, a boss arena or a place. It ends with its duration or with {@link #cancel(UUID)}, not with a death. */
    default UUID show(UUID owner, String id, Location origin, Vector direction, VfxRuntime.Effect effect, int delay, int priority) { return null; }
    default void cancel(UUID owner) {}
    static VfxMath.V v(Location at) { return new VfxMath.V(at.getX(), at.getY(), at.getZ()); }
    static VfxMath.V v(Vector vector) { return new VfxMath.V(vector.getX(), vector.getY(), vector.getZ()); }
}
