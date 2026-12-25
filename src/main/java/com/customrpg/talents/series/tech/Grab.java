package com.customrpg.talents.series.tech;

import com.customrpg.talents.runtime.Cast;
import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

/** One claw and what hangs in it. The combat clock writes it, its effect reads it. */
final class Grab {
    /** Ticks until the claw has come down, ticks it squeezes before it lifts, and when it comes down for the second time on what it cannot hold. */
    static final int DROP = 10, SQUEEZE = 4, SECOND = 18;
    /** Shares of the power: the grip, a fall from the usual height, each crash on a head too heavy; and the most one enemy takes. */
    static final double GRIP = .15, FALL = .85, CRASH = .5, LIMIT = 1.5;
    enum Phase { DROP, HOLD, FALL, SLIP, OVER }

    final Cast cast; final LivingEntity body;
    /** Follows the crown of the victim's head. */
    final Anchor head;
    Phase phase = Phase.DROP; int age, since;
    /** Where the player wants it, how fast it drifts, and the height it was let go at. */
    Location goal; Vector drift = new Vector(); double released;
    /** Height of the gantry in the world, how wide the victim is, and how much of the time is left. */
    double roof, width = .6, left = 1;
    /** The ground below the victim, how wide the fall would strike there, and whether a machine waits there. */
    V below; double radius = 2.2; boolean prize;
    /** Where the victim struck the ground, and the machine that shocked it there. */
    V landed, spark; int crashes;

    Grab(Cast cast, LivingEntity body, Anchor head) { this.cast = cast; this.body = body; this.head = head; }
    void turn(Phase next) { phase = next; since = 0; if (next == Phase.OVER) head.end(); }
}
