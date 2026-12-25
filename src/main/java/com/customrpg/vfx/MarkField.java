package com.customrpg.vfx;

import com.customrpg.vfx.VfxMath.V;

import java.util.*;

/**
 * Draws the same small sign on many moving targets with a single effect: embers, curses, charges, hunting marks.
 * The combat side owns the spots and moves them; a removed spot simply disappears.
 */
public final class MarkField implements VfxRuntime.Effect {
    public static final class Spot {
        /** Feet of the target in world space, and its size. */
        public V at;
        public double height = 1.8, width = .6;
        public int count;
        /** 1 when fresh, 0 when about to expire. */
        public double left = 1;
        /** Ticks since the count last grew; use it for a short flash. */
        public int since;
        public final long seed;
        public Spot(V at, long seed) { this.at = at; this.seed = seed; }
    }
    /** Draws one spot. The canvas stands at the target's feet; every spot has its own model slots from 0 to 999. */
    public interface Painter { void draw(VfxRuntime.Canvas canvas, Spot spot, int age); }

    /** A place stays with its spot, so a vanishing mark never swaps models with another one. */
    private static final int PLACES = 60;
    private final Anchor anchor;
    private final Collection<Spot> spots;
    private final Painter painter;
    private final Map<Spot, Integer> places = new IdentityHashMap<>();
    private final BitSet taken = new BitSet(PLACES);
    public MarkField(Anchor anchor, Collection<Spot> live, Painter painter) { this.anchor = anchor; this.spots = live; this.painter = painter; }

    @Override public int duration() { return VfxRuntime.MAX_DURATION; }
    @Override public double extent() { return 32; }
    @Override public int modelBudget() { return 64; }
    @Override public V offset() { return anchor.offset(); }
    @Override public V direction() { return V.FORWARD; }
    @Override public boolean done(int age) { return anchor.ended(); }
    @Override public void frame(int age, VfxRuntime.Canvas canvas) {
        places.entrySet().removeIf(entry -> { if (spots.contains(entry.getKey())) return false; taken.clear(entry.getValue()); return true; });
        for (Spot spot : spots) {
            Integer place = places.get(spot);
            if (place == null) {
                int free = taken.nextClearBit(0);
                if (free >= PLACES) continue;
                taken.set(free); places.put(spot, place = free);
            }
            painter.draw(canvas.child(place, canvas.local(spot.at), null), spot, age);
        }
    }
    /** A standing sample for demonstrations: marks of rising count side by side. */
    public static VfxRuntime.Effect sample(Painter painter, int... counts) {
        List<Spot> spots = new ArrayList<>();
        for (int i = 0; i < counts.length; i++) {
            Spot spot = new Spot(new V((i - (counts.length - 1) / 2.0) * 2, 0, 0), 42 + i);
            spot.count = counts[i]; spots.add(spot);
        }
        return new VfxRuntime.Effect() {
            public int duration() { return 80; }
            public int modelBudget() { return 64; }
            public void frame(int age, VfxRuntime.Canvas canvas) {
                for (int i = 0; i < spots.size(); i++) {
                    Spot spot = spots.get(i);
                    spot.since = age; spot.left = 1 - age / 80.0;
                    painter.draw(canvas.child(i, spot.at, null), spot, age);
                }
            }
        };
    }
}
