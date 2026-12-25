package com.customrpg.talents.series.necromancer;

import com.customrpg.talents.runtime.Summons;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

/** The dead of the demonstrations: real zombies and skeletons that follow a script. In a fight the servants themselves are there. */
final class Troupe implements Effect {
    static final class Dead {
        String costume; V at, way = V.FORWARD; final V home;
        double size = 1, pitch; int swings; boolean aims, there;
        /** The sign over its head: none, small, or the larger one of those from graves. */
        double flame;
        private Dead(String costume, V home, double flame) { this.costume = costume; this.home = at = home; this.flame = flame; }
        Dead facing(V way) { this.way = way.unit(); return this; }
        /** Out of the ground, t ticks after it began; the last ticks before the end it sinks in again. */
        void climb(int t, int end) {
            there = t >= 0 && t < end;
            double hidden = Math.max(1 - Summons.heave(t / (double) NecromancerVfx.Rise.OUT), com.customrpg.vfx.VfxShapes.in(com.customrpg.vfx.VfxShapes.span(t, end - 9, end)));
            at = home.sub(new V(0, NecromancerVfx.Rise.DEPTH * hidden, 0));
        }
    }
    private final int ticks; private final List<Dead> dead = new ArrayList<>();
    Troupe(int ticks) { this.ticks = ticks; }
    Dead add(String costume, V home, double flame) { Dead one = new Dead(costume, home, flame); dead.add(one); return one; }
    @Override public int duration() { return ticks; }
    @Override public double extent() { return 30; }
    @Override public void frame(int age, Canvas c) {
        for (int i = 0; i < dead.size(); i++) {
            Dead one = dead.get(i);
            if (!one.there) continue;
            double down = Math.toRadians(one.pitch);
            c.model(i, Look.actor(one.costume, one.aims, one.swings), one.at, one.size, Quat.look(new V(one.way.x() * Math.cos(down), -Math.sin(down), one.way.z() * Math.cos(down))));
            if (one.flame > 0 && one.at.y() > one.home.y() - .05) Bones.sign(c, 30 + i, one.at, one.size, one.flame, age + i * 7);
        }
    }
}
