package com.customrpg.talents.series.dark;

import com.customrpg.vfx.Anchor;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.entity.*;

import java.util.*;

/**
 * The shadows one player has sewn together, in the order it happened. The series changes it, its picture only
 * reads it. A seam may outlive its owner: then the shadow stands alone and keeps the thread tight.
 */
final class Web {
    /** Ticks pain needs along the thread, a loose seam needs to vanish, and a torn shadow needs to stand up. */
    static final int PULSE = 4, FADE = 9, RISE = 10;

    static final class Knot {
        /** Null in demonstrations. */
        final LivingEntity target;
        final long seed;
        /** Keeps the models of one knot apart from all others. */
        final int place;
        /** The ground below it, where its feet are, and its size. */
        V at, feet; double height = 1.8, width = .6;
        long until; int ticks;
        /** The owner is dead, or the shadow was cut off it: only the shadow is on the thread. */
        boolean alone, cut;
        /** Ticks since it was sewn, since its last wound, and since it came loose (below zero while it holds). */
        int since, wounded = 1000, loose = -1;
        /** Its shadow is busy elsewhere until this tick, and how far it has left its place, 0 to 1. */
        long lent; double away;
        /** Something holds it to the ground until this tick: it does not stand up even if it is the only one. */
        long low;
        /** Where its shadow falls, and the way to whoever sewed it: standing shadows look there. */
        V side = new V(1, 0, 0), front = new V(0, 0, -1);
        Knot(LivingEntity target, long seed, int place, V at) { this.target = target; this.seed = seed; this.place = place; this.at = at; feet = at; }
        /** Shadows fall half toward the player who sews, so they can be seen in front of their owners. */
        void face(V player) {
            if (player.length() > .1) front = player.unit();
            side = VfxMath.rotate(front, V.UP, (seed & 1) == 0 ? 1.1 : -1.1);
        }
        boolean holds() { return loose < 0; }
        double left(long now) { return Math.clamp((until - now) / (double) Math.max(1, ticks), 0, 1); }
    }
    /** Pain on its way along the thread. From a knot to itself it comes out of the torn shadow, from null out of the owner. */
    record Pulse(Knot from, Knot to, long born) {}
    /** What one cast did to sewn enemies so far and what the thread has already passed on, in seconds of reference DPS. */
    private static final class Ledger { final Map<Knot, Double> taken = new LinkedHashMap<>(), given = new HashMap<>(); boolean open; long touched; }
    interface Passing { void pass(Knot from, Knot to, double k); }

    final Player owner;
    /** Follows the owner; the picture hangs on it. Null while there is no room for a picture. */
    Anchor anchor; long shown, retry, now;
    /** Sewn order, oldest first. Loose ones stay in their place for a moment so that the thread can be seen to go. */
    final List<Knot> knots = new ArrayList<>();
    final List<Pulse> pulses = new ArrayList<>();
    private final Map<Object, Ledger> ledgers = new LinkedHashMap<>();
    /** How far the own shadow of a single sewn enemy stands up, 0 to 1. */
    double torn;
    /** Drawn with few models, because something else needs them: always in demonstrations. At night {@link Night} draws it. */
    boolean plain, night;
    Web(Player owner) { this.owner = owner; }

    /** Everything the thread runs through: sewn enemies and the shadows of fallen ones. */
    List<Knot> held() { return knots.stream().filter(Knot::holds).toList(); }
    List<Knot> living() { return knots.stream().filter(k -> k.holds() && !k.alone).toList(); }
    List<Knot> alone() { return knots.stream().filter(k -> k.holds() && k.alone).toList(); }
    Knot of(Entity target) { for (Knot knot : knots) if (knot.target == target && knot.holds() && !knot.alone) return knot; return null; }
    /** The only sewn enemy when nothing else is on the thread; its own shadow takes the other end. */
    Knot single() { List<Knot> held = held(); return held.size() == 1 && !held.getFirst().alone && held.getFirst().low <= now ? held.getFirst() : null; }

    Knot add(LivingEntity target, long seed, V at) {
        Set<Integer> taken = new HashSet<>();
        for (Knot knot : knots) taken.add(knot.place);
        int place = 0;
        while (taken.contains(place)) place++;
        Knot made = new Knot(target, seed, place, at);
        knots.add(made);
        return made;
    }
    void loosen(Knot knot) { if (knot.holds()) knot.loose = 0; }
    void pulse(Knot from, Knot to) { if (pulses.size() < 24) pulses.add(new Pulse(from, to, now)); }

    /** A sewn enemy took damage from a cast. */
    void wound(Object cast, Knot knot, double k) {
        Ledger ledger = ledgers.computeIfAbsent(cast, key -> new Ledger());
        ledger.taken.merge(knot, k, Double::sum); ledger.open = true; ledger.touched = now;
        knot.wounded = 0;
    }
    /**
     * Settles what the thread owes. Everybody gets a share of what the worst wounded other one took from the same
     * cast, so more enemies mean more victims but never more damage for each of them.
     */
    void settle(double share, Passing passing) {
        List<Knot> living = living();
        for (Ledger ledger : ledgers.values()) {
            if (!ledger.open) continue;
            ledger.open = false;
            for (Knot to : living) {
                Knot from = living.size() == 1 && ledger.taken.containsKey(to) ? to : null;
                for (Knot other : ledger.taken.keySet()) if (other != to && (from == null || from == to || ledger.taken.get(other) > ledger.taken.get(from))) from = other;
                if (from == null) continue;
                double due = ledger.taken.get(from) * share - ledger.given.getOrDefault(to, 0.0);
                if (due < 1e-6) continue;
                ledger.given.merge(to, due, Double::sum);
                passing.pass(from, to, due);
            }
        }
        ledgers.values().removeIf(ledger -> now - ledger.touched > 200);
    }

    /** Moves everything that only the picture needs. Returns false once nothing is left to show. */
    boolean age(long tick) {
        now = tick;
        for (Knot knot : knots) { knot.since++; knot.wounded++; if (!knot.holds()) knot.loose++; knot.away = Math.clamp(knot.away + (knot.lent > now ? .25 : -.14), 0, 1); }
        knots.removeIf(knot -> knot.loose > FADE);
        pulses.removeIf(pulse -> now - pulse.born > PULSE + 3);
        torn = Math.clamp(torn + (single() != null ? 1.0 / RISE : -1.0 / 6), 0, 1);
        return !knots.isEmpty();
    }
    /** A web without creatures, for demonstrations. */
    static Web sample() {
        Web web = new Web(null);
        web.anchor = new Anchor(V.ZERO); web.plain = true;
        return web;
    }
    Knot join(V spot) {
        Knot knot = add(null, 42 + knots.size() * 7L, spot);
        knot.ticks = 160; knot.until = now + 160; knot.face(new V(0, 0, -1));
        return knot;
    }
}
