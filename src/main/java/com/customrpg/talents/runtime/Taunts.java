package com.customrpg.talents.runtime;

import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** Monsters that turn from their prey to somebody else for a while, or run from it, and back again. */
public final class Taunts {
    /** How long a monster knows better after it fell for a creature. A player who calls it is always heard. */
    private static final int WISER = 60;
    /** How far ahead a frightened monster looks for a way out, and how fast it runs. */
    private static final double AWAY = 7, PANIC = 1.4;
    private record Lure(Mob monster, LivingEntity bait, LivingEntity before, long until) {}
    private record Fright(Mob monster, Location from, LivingEntity before, long until) {}
    private final Controls controls;
    private final Map<UUID, Lure> lures = new HashMap<>();
    private final Map<UUID, Fright> frights = new HashMap<>();
    private long now;
    Taunts(Controls controls) { this.controls = controls; }

    /** False when it does not care. Bosses turn for half the time to a player and never to a creature. */
    public boolean draw(LivingEntity monster, LivingEntity bait, int ticks) {
        if (!(monster instanceof Mob mob) || mob.isDead() || !mob.isValid() || Summons.is(mob)) return false;
        boolean player = bait instanceof Player, boss = controls.boss(mob);
        Lure old = lures.get(mob.getUniqueId());
        if (!player && (boss || old != null || Summons.is(mob.getTarget()) || scared(mob))) return false;
        frights.remove(mob.getUniqueId());
        lures.put(mob.getUniqueId(), new Lure(mob, bait, old == null ? mob.getTarget() : old.before, now + (boss ? ticks / 2 : ticks)));
        mob.setTarget(bait);
        return true;
    }
    /** Whom this monster has been turned to, or null. */
    public LivingEntity bait(Entity monster) {
        Lure lure = lures.get(monster.getUniqueId());
        return lure == null || now >= lure.until || gone(lure.bait) ? null : lure.bait;
    }
    /** The monster forgets its prey and runs from this place. Bosses fear nothing. */
    public boolean scare(LivingEntity monster, Location from, int ticks) {
        if (!(monster instanceof Mob mob) || mob.isDead() || !mob.isValid() || Summons.is(mob) || controls.boss(mob)) return false;
        Fright old = frights.get(mob.getUniqueId());
        Lure lure = lures.remove(mob.getUniqueId());
        frights.put(mob.getUniqueId(), new Fright(mob, from.clone(), old != null ? old.before : lure != null ? lure.before : mob.getTarget(), now + ticks));
        mob.setTarget(null); flee(frights.get(mob.getUniqueId()));
        return true;
    }
    /** Too busy running to look for prey or to use its abilities. */
    public boolean scared(Entity monster) { Fright fright = frights.get(monster.getUniqueId()); return fright != null && now < fright.until; }
    private static void flee(Fright fright) {
        Location at = fright.monster.getLocation();
        Vector away = at.toVector().subtract(fright.from.toVector()).setY(0);
        if (away.lengthSquared() < 1e-4) away = at.getDirection().setY(0).multiply(-1);
        if (away.lengthSquared() < 1e-4) away = new Vector(1, 0, 0);
        fright.monster.getPathfinder().moveTo(at.add(away.normalize().multiply(AWAY)), PANIC);
    }
    /** Every wound turns the monster back to whoever dealt it, so it has to be reminded. */
    void tick(long tick) {
        now = tick;
        for (Fright fright : List.copyOf(frights.values())) {
            Mob monster = fright.monster;
            if (gone(monster)) { frights.remove(monster.getUniqueId()); continue; }
            if (now < fright.until) { if (monster.getTarget() != null) monster.setTarget(null); if (now % 5 == 0) flee(fright); continue; }
            frights.remove(monster.getUniqueId());
            monster.getPathfinder().stopPathfinding();
            if (fright.before != null && !gone(fright.before) && fright.before.getWorld().equals(monster.getWorld())) monster.setTarget(fright.before);
        }
        for (Lure lure : List.copyOf(lures.values())) {
            Mob monster = lure.monster;
            if (gone(monster) || now > lure.until + (lure.bait instanceof Player ? 0 : WISER)) { lures.remove(monster.getUniqueId()); continue; }
            boolean bitten = lure.bait.equals(monster.getTarget());
            if (now < lure.until && !gone(lure.bait) && lure.bait.getWorld().equals(monster.getWorld())) { if (!bitten) monster.setTarget(lure.bait); }
            else if (bitten) {
                monster.setTarget(null);
                if (lure.before != null && !gone(lure.before) && lure.before.getWorld().equals(monster.getWorld())) monster.setTarget(lure.before);
            }
        }
    }
    private static boolean gone(LivingEntity one) { return one.isDead() || !one.isValid(); }
    void clear() { lures.clear(); frights.clear(); }
}
