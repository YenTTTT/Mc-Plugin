package com.customrpg.talents.series.assassin;

import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** Coated blades: ordinary hits and the cuts of doubles leave doses that eat, and a backstab into a full enemy bursts them. */
final class Venom {
    static final int MOST = 5, EATS = 80, PULSE = 20;
    /** One enemy takes a dose at most this often, and after a burst its veins need this long before they can burst again. */
    static final int GATE = 8, DRY = 40;
    /** What one dose is worth if it eats to the end, as a share of the power. */
    static final double DOSE = .06;

    private record Pair(UUID source, UUID target) {}
    private static final class Coat { final Cast cast; final long until; final Anchor blades; Coat(Cast cast, long until, Anchor blades) { this.cast = cast; this.until = until; this.blades = blades; } }
    private static final class Wound {
        final LivingEntity target; Cast cast; int doses; long next, until, gate, dry;
        Wound(LivingEntity target) { this.target = target; }
        int pulses() { return doses == 0 || next > until ? 0 : (int) ((until - next) / PULSE) + 1; }
    }
    private final AssassinSeries series; private final Targeting targeting; private final Marks veins;
    private final Map<UUID, Coat> coats = new HashMap<>();
    private final Map<Pair, Wound> wounds = new LinkedHashMap<>();
    Venom(AssassinSeries series, Targeting targeting, Marks veins) { this.series = series; this.targeting = targeting; this.veins = veins; }

    /** The anchor belongs to the effect on the caster's blades. */
    void coat(Cast cast, Anchor blades) {
        Coat old = coats.put(cast.source.getUniqueId(), new Coat(cast, series.now() + cast.ticks("duration"), blades));
        if (old != null) old.blades.end();
    }
    /** Ticks for which the blades of this player still drip. */
    int left(Player source) { Coat coat = coats.get(source.getUniqueId()); return coat == null ? 0 : (int) Math.max(0, coat.until - series.now()); }
    int doses(Player source, LivingEntity target) { Wound wound = wounds.get(new Pair(source.getUniqueId(), target.getUniqueId())); return wound == null ? 0 : wound.doses; }

    /** A blade that carries poison went in. */
    void dose(Player source, LivingEntity target) {
        if (left(source) == 0) return;
        Wound wound = wound(source, target);
        if (wound.gate > series.now()) return;
        wound.gate = series.now() + GATE;
        add(coats.get(source.getUniqueId()).cast, wound, 1);
    }
    private Wound wound(Player source, LivingEntity target) { return wounds.computeIfAbsent(new Pair(source.getUniqueId(), target.getUniqueId()), pair -> new Wound(target)); }
    private void add(Cast cast, Wound wound, int doses) {
        long now = series.now();
        if (!targeting.enemy(cast.source, wound.target)) return;
        if (wound.doses == 0) wound.next = now + PULSE;
        wound.cast = cast; wound.doses = Math.min(MOST, wound.doses + doses); wound.until = now + EATS;
        veins.add(cast.source, wound.target, doses, MOST, EATS);
    }
    /** A stab in the back. Everything that was still to come is paid at once, and while the blades drip some of it flies on. */
    void open(Player source, LivingEntity target) {
        Wound wound = wounds.get(new Pair(source.getUniqueId(), target.getUniqueId()));
        long now = series.now();
        if (wound == null || wound.doses < MOST || wound.dry > now) return;
        Cast cast = wound.cast;
        double k = wound.pulses() * pulse(wound);
        wound.doses = 0; wound.dry = now + DRY;
        veins.take(source, target);
        Location at = target.getLocation();
        List<LivingEntity> near = new ArrayList<>();
        if (left(source) > 0) for (LivingEntity other : targeting.around(source, at, cast.value("spread"), 3)) if (!other.equals(target) && near.size() < VenomVfx.Burst.DROPS) near.add(other);
        series.play(cast, at, new Vector(0, 0, 1), new VenomVfx.Burst(target.getHeight(), target.getWidth(), near.stream().map(other -> VisualStage.v(Targeting.chest(other)).sub(VisualStage.v(at))).toList()));
        series.eat(cast, target, k);
        series.after(cast, VenomVfx.Burst.FLIGHT, () -> { for (LivingEntity other : near) add(cast, wound(source, other), cast.count("doses")); });
    }
    private static double pulse(Wound wound) { return wound.doses * wound.cast.power() * DOSE * PULSE / EATS; }

    void tick(long now) {
        for (var iterator = coats.values().iterator(); iterator.hasNext(); ) { Coat coat = iterator.next(); if (coat.until <= now || !series.lives(coat.cast)) { coat.blades.end(); iterator.remove(); } }
        for (var entry : List.copyOf(wounds.entrySet())) {
            Wound wound = entry.getValue();
            if (wound.target.isDead() || !wound.target.isValid() || wound.doses > 0 && !series.lives(wound.cast) || wound.doses == 0 && wound.dry <= now && wound.gate <= now) { wounds.remove(entry.getKey()); continue; }
            if (wound.doses == 0 || wound.next > now) continue;
            wound.next += PULSE;
            double k = pulse(wound);
            if (wound.next > wound.until) wound.doses = 0;
            series.eat(wound.cast, wound.target, k);
        }
    }
    void cancel(UUID source) {
        Coat coat = coats.remove(source);
        if (coat != null) coat.blades.end();
        wounds.keySet().removeIf(pair -> pair.source.equals(source));
    }
    void forget(LivingEntity target) { wounds.keySet().removeIf(pair -> pair.target.equals(target.getUniqueId())); }
    void clear() { coats.values().forEach(coat -> coat.blades.end()); coats.clear(); wounds.clear(); }
}
