package com.customrpg.races.people;

import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/** Wind, bows and a very good memory. */
final class ElfSkills extends RaceRuntime {
    ElfSkills(TalentRuntimes hub) {
        super(hub, "elf");
        trait().value("enemies", 1, 6).value("seconds", 5, 60).value("bonus", 0, .3);
        active("elf_wind", this::wind).value("seconds", 1, 30).value("speed", 0, .6).value("bonus", 0, .6);
        active("elf_leaves", this::leaves).value("steps", 1, 5).value("bonus", 0, .6).value("after", 0, 3);
        active("elf_ledger", this::ledger).value("range", 8, 32).value("base", .1, 1).value("each", 0, .3).value("most", 1, 5).value("seconds", 3, 20);
    }
    @Override protected Timeline scene(String skill) { return ElfVfx.scene(skill); }

    @Override protected void onCancel(Player player) { super.onCancel(player); leaps.remove(player.getUniqueId()); blows.remove(player.getUniqueId()); }
    @Override protected void onClear() { super.onClear(); leaps.clear(); blows.clear(); }
    @Override protected void onTick(long now) { super.onTick(now); for (Leap leap : List.copyOf(leaps.values())) soar(leap); }

    // ---- the trait

    /** Who still owes something for a blow. */
    private final Marks debtors = marks(ElfVfx::debt);
    /** One blow this player took: from whom, when, and where he stood. */
    private record Blow(UUID from, long at, Location place) {}
    /** The last blows of everybody, oldest first. Fire and poison that go on count as one. */
    private final Map<UUID, Deque<Blow>> blows = new HashMap<>();
    private static final int KEPT = 24, SAME = 8;

    @Override public void hurt(Player victim, LivingEntity attacker, double damage) {
        Talent trait = trait(victim);
        if (trait == null || attacker == null || !targeting.enemy(victim, attacker)) return;
        Deque<Blow> own = blows.computeIfAbsent(victim.getUniqueId(), id -> new ArrayDeque<>());
        if (own.stream().noneMatch(blow -> blow.from.equals(attacker.getUniqueId()) && now() - blow.at < SAME)) own.addLast(new Blow(attacker.getUniqueId(), now(), victim.getLocation()));
        if (own.size() > KEPT) own.removeFirst();
        debtors.take(victim, attacker);
        List<LivingEntity> known = debtors.targets(victim);
        for (int i = 0; i <= known.size() - trait.value("enemies", 1); i++) debtors.take(victim, known.get(i));
        debtors.add(victim, attacker, 1, 1, (int) (trait.value("seconds", 1) * 20));
    }
    @Override public double factor(Player source, LivingEntity target, boolean melee) {
        double factor = super.factor(source, target, melee); Talent trait = trait(source);
        return trait == null || debtors.count(source, target) == 0 ? factor : factor * (1 + trait.value("bonus", 1));
    }

    // ---- wind

    private boolean wind(Cast cast) {
        Boon boon = lend(cast);
        boon.shots = 1 + cast.value("bonus"); speed(cast, cast.source, cast.value("speed"), cast.ticks("seconds")); boon.end = () -> hub.physique().giveBack(cast.source, cast.skill);
        show(cast, new ElfVfx.Breeze(boon.anchor, cast.ticks("seconds")));
        return true;
    }
    @Override public void shot(Player source, Projectile projectile) {
        Boon boon = boon(source, "elf_wind");
        if (boon == null || projectile.getVelocity().lengthSquared() < .01) return;
        Anchor anchor = follow(boon.cast, projectile, 0);
        show(boon.cast, projectile.getLocation(), projectile.getVelocity(), new ElfVfx.LeafTrail(anchor), VisualStage.STATUS);
        every(boon.cast, 1, 1, 44, i -> { if (i == 43 || projectile instanceof AbstractArrow arrow && arrow.isInBlock()) anchor.end(); else if (projectile.getVelocity().lengthSquared() > .01) anchor.turn(v(projectile.getVelocity())); });
    }

    // ---- leaves

    /** Nobody falls for longer than this. */
    private static final int AIR = 240;
    /** So long after a jump his feet still count as standing on the ground he left. */
    private static final int LEAVING = 4;
    private static final class Leap {
        final Boon boon; int left; long since; boolean landed;
        Leap(Boon boon, int left, long since) { this.boon = boon; this.left = left; this.since = since; }
    }
    private final Map<UUID, Leap> leaps = new HashMap<>();

    private boolean leaves(Cast cast) {
        Player elf = cast.source;
        if (controls.held(elf) || elf.isInsideVehicle()) return refuse(elf, "你現在跳不起來。");
        Boon boon = lend(cast, AIR); boon.shots = 1 + cast.value("bonus");
        Leap leap = new Leap(boon, cast.count("steps"), now()); leaps.put(elf.getUniqueId(), leap); boon.end = () -> leaps.remove(elf.getUniqueId(), leap);
        boon.anchor.value = leap.left;
        show(cast, new ElfVfx.Leaf(VfxMath.V.UP, ((Entity) elf).isOnGround()));
        elf.setVelocity(Targeting.flat(elf).multiply(.4).setY(.78));
        show(cast, new ElfVfx.Ankles(boon.anchor, AIR));
        again(cast, AIR, () -> step(leap));
        return true;
    }
    /** One more leaf under the foot. It throws him where he looks, and always a little upward. */
    private void step(Leap leap) {
        Cast cast = leap.boon.cast; Player elf = cast.source; Vector look = elf.getEyeLocation().getDirection().normalize();
        leap.since = now(); leap.boon.anchor.value = --leap.left;
        elf.setVelocity(look.clone().multiply(1.05).setY(look.getY() * .75 + .42));
        show(cast, new ElfVfx.Leaf(VfxMath.Frame.facing(VfxMath.V.ZERO, v(Targeting.flat(elf)), 0).local(v(look)), false));
        if (leap.left > 0) again(cast, AIR, () -> step(leap));
    }
    private void soar(Leap leap) {
        Cast cast = leap.boon.cast; Player elf = cast.source;
        if (leap.landed || now() - leap.since < LEAVING || !((Entity) elf).isOnGround() && !elf.isInWater() && !elf.isClimbing()) return;
        leap.landed = true; close(cast); leap.boon.anchor.phase = 1;
        show(cast, new ElfVfx.Landed());
        later(cast, Math.max(1, cast.ticks("after")), () -> end(leap.boon));
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        super.mitigate(event, victim, attacker, baseline);
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && leaps.containsKey(victim.getUniqueId())) avert(event);
    }

    // ---- the ledger

    /** Places around somebody where a ghost hides nothing from him: to his left, ahead. */
    private static final double[][] ASIDE = {{1.5, 0}, {-1.5, 0}, {1.1, -1.4}, {-1.1, -1.4}, {0, -2.1}};
    /** Ghosts keep this distance from each other and from the eyes of the elf, and stand no farther away than this. */
    private static final double APART = 1.2, FARTHEST = 24;

    private boolean ledger(Cast cast) {
        if (peaceful(cast)) return false;
        Player elf = cast.source; LivingEntity debtor = targeting.aim(elf, cast.value("range"));
        if (debtor == null) return noTarget(elf);
        List<Location> stood = new ArrayList<>();
        for (Iterator<Blow> latest = blows.getOrDefault(elf.getUniqueId(), new ArrayDeque<>()).descendingIterator(); latest.hasNext() && stood.size() < cast.count("most"); ) {
            Blow blow = latest.next();
            if (blow.from.equals(debtor.getUniqueId()) && now() - blow.at <= cast.ticks("seconds")) stood.add(blow.place);
        }
        double k = Math.min(cast.power(), cast.value("base") + cast.value("each") * stood.size());
        List<VfxMath.V> ghosts = new ArrayList<>();
        for (Location place : stood.isEmpty() ? List.of(elf.getLocation()) : stood) ghosts.add(room(elf, place, ghosts));
        Anchor goal = follow(cast, debtor, 0);
        show(cast, new ElfVfx.Ghosts(v(elf.getLocation()), v(Targeting.flat(elf)), ghosts, goal, debtor.getHeight()));
        show(cast, debtor.getLocation(), elf.getLocation().toVector().subtract(debtor.getLocation().toVector()).setY(0), new ElfVfx.Tally(goal, ghosts.size(), debtor.getHeight(), debtor.getLocation().distance(elf.getLocation())));
        later(cast, ElfVfx.Ghosts.HIT, () -> hit(cast, debtor, k));
        return true;
    }
    /** Where he stood then, or beside it when somebody stands there now. */
    private static VfxMath.V room(Player elf, Location place, List<VfxMath.V> taken) {
        Location here = elf.getLocation(); VfxMath.V self = v(here), then = v(place);
        if (!place.getWorld().equals(here.getWorld()) || place.distance(here) > FARTHEST) then = self;
        if (free(then, self, taken)) return then;
        VfxMath.Frame frame = VfxMath.Frame.facing(then, v(Targeting.flat(elf)), 0);
        for (double[] aside : ASIDE) { VfxMath.V spot = frame.point(new VfxMath.V(aside[0], 0, aside[1])); if (free(spot, self, taken)) return spot; }
        return frame.point(new VfxMath.V(0, 0, -2.1 - APART * taken.size()));
    }
    private static boolean free(VfxMath.V spot, VfxMath.V self, List<VfxMath.V> taken) {
        return spot.sub(self).length() >= APART && taken.stream().allMatch(other -> other.sub(spot).length() >= APART);
    }
}
