package com.customrpg.talents.series.tech;

import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath.V;

import java.util.*;

/** One machine. The combat clock writes it, its effect reads it. */
final class Rig {
    enum Kind {
        TURRET(17, 1.2), MINE(10, .2), SHIELD(10, .62), DRONE(8, -.05), WALKER(Walker.SHUT, .95),
        /** Not a machine, only an end of a cable: a peg in the ground or whatever the hook has caught. */
        PEG(0, 0);
        /** Ticks until it stands and works, and the height where cables are plugged in. */
        final int ready; final double plug;
        Kind(int ready, double plug) { this.ready = ready; this.plug = plug; }
    }
    final Kind kind;
    /** Where it comes flying from. */
    final V thrown;
    /** Radius of a dome or blast. */
    final double radius;
    Anchor anchor;
    int age;
    /** Progress to the next action, from 0 to 1, and how many there were. */
    double charge; int fired;
    /** What the last action struck, and what the machine looks at. */
    List<V> struck = List.of(); V look;
    /** A mine: how near the nearest enemy is, from 0 to 1. */
    double near;
    /** Machines in the same grid, this one included. */
    int grid = 1;
    long hotUntil; boolean hot, critical, armed, blown;
    /** Parts fly back to this place when it is taken apart. */
    V refund;
    /** The drone: the enemy it has locked. */
    V locked; double lockedHeight = 1.9;
    /** What the machine around a player adds; null for all others. */
    final Walker walker;

    Rig(Kind kind, V thrown, double radius, Anchor anchor) { this(kind, thrown, radius, anchor, null); }
    Rig(Walker walker, Anchor anchor) { this(Kind.WALKER, V.ZERO, 0, anchor, walker); }
    static Rig peg(Anchor anchor) { return new Rig(Kind.PEG, V.ZERO, 0, anchor); }
    private Rig(Kind kind, V thrown, double radius, Anchor anchor, Walker walker) { this.kind = kind; this.thrown = thrown; this.radius = radius; this.anchor = anchor; this.walker = walker; }
    /** The walker is plugged in at its back, so that no cable runs through the view of its pilot. */
    V plug() { return anchor.at().add(new V(0, kind.plug, 0)).sub(kind == Kind.WALKER ? anchor.direction().mul(.45) : V.ZERO); }
    boolean ready() { return age >= kind.ready; }
    void fire(List<V> at) { fired++; struck = at; }

    /** A cable between two machines. The slot keeps its identity on screen. */
    static final class Wire {
        final Rig a, b; final int slot;
        /** Left behind by the hook: belongs to no grid and lasts until then. 0 for a cable between machines. */
        long until;
        int age, cut = -1;
        /** The enemy that touched it last. */
        V spark; int sparkedAt = -99;
        Wire(Rig a, Rig b, int slot) { this.a = a; this.b = b; this.slot = slot; }
        boolean joins(Rig x, Rig y) { return a == x && b == y || a == y && b == x; }
        boolean live() { return cut < 0; }
    }
    /** All cables of one player. The anchor stays in their middle. */
    static final class Wires {
        static final int MOST = 7, GROW = 6, FADE = 6;
        /** The slot of the one cable a hook may leave behind. */
        static final int LOOSE = MOST;
        final List<Wire> list = new ArrayList<>(); Anchor anchor;
        Wire join(Rig a, Rig b) {
            for (int slot = 0; slot < MOST; slot++) {
                int wanted = slot;
                if (list.stream().anyMatch(w -> w.slot == wanted)) continue;
                Wire made = new Wire(a, b, slot);
                list.add(made);
                return made;
            }
            return null;
        }
        /** Stretches at once between two things that are no neighbours in the grid. The one before is cut. */
        Wire stretch(Rig a, Rig b, long until) {
            list.removeIf(wire -> wire.slot == LOOSE);
            Wire made = new Wire(a, b, LOOSE);
            made.until = until; made.age = GROW;
            list.add(made);
            return made;
        }
        void tick() {
            for (Wire wire : list) { wire.age++; if (wire.live() && (wire.a.anchor.ended() || wire.b.anchor.ended())) wire.cut = wire.age; }
            list.removeIf(w -> w.cut >= 0 && w.age - w.cut > FADE);
            if (anchor == null || list.isEmpty()) return;
            V sum = V.ZERO;
            for (Wire wire : list) sum = sum.add(wire.a.plug()).add(wire.b.plug());
            anchor.move(sum.mul(.5 / list.size()));
        }
    }
}
