package com.customrpg.talents.runtime;

import org.bukkit.entity.*;

import java.util.*;

/** Monsters that turn from their prey to somebody else for a while, and back again. */
public final class Taunts {
    /** How long a monster knows better after it fell for a creature. A player who calls it is always heard. */
    private static final int WISER = 60;
    private record Lure(Mob monster, LivingEntity bait, LivingEntity before, long until) {}
    private final Controls controls;
    private final Map<UUID, Lure> lures = new HashMap<>();
    private long now;
    Taunts(Controls controls) { this.controls = controls; }

    /** False when it does not care. Bosses turn for half the time to a player and never to a creature. */
    public boolean draw(LivingEntity monster, LivingEntity bait, int ticks) {
        if (!(monster instanceof Mob mob) || mob.isDead() || !mob.isValid() || Summons.is(mob)) return false;
        boolean player = bait instanceof Player, boss = controls.boss(mob);
        Lure old = lures.get(mob.getUniqueId());
        if (!player && (boss || old != null || Summons.is(mob.getTarget()))) return false;
        lures.put(mob.getUniqueId(), new Lure(mob, bait, old == null ? mob.getTarget() : old.before, now + (boss ? ticks / 2 : ticks)));
        mob.setTarget(bait);
        return true;
    }
    /** Whom this monster has been turned to, or null. */
    public LivingEntity bait(Entity monster) {
        Lure lure = lures.get(monster.getUniqueId());
        return lure == null || now >= lure.until || gone(lure.bait) ? null : lure.bait;
    }
    /** Every wound turns the monster back to whoever dealt it, so it has to be reminded. */
    void tick(long tick) {
        now = tick;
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
    void clear() { lures.clear(); }
}
