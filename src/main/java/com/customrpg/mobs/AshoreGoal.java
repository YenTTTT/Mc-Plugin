package com.customrpg.mobs;

import com.destroystokyo.paper.entity.ai.*;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Drowned;
import org.bukkit.entity.LivingEntity;

import java.util.EnumSet;

/** By day, vanilla drowned leave everybody alone who keeps their feet dry. Ours come ashore. */
final class AshoreGoal implements Goal<Drowned> {
    private static final GoalKey<Drowned> KEY = GoalKey.of(Drowned.class, new NamespacedKey("customrpg", "ashore"));
    private static final int REPATH = 10, SWING = 20;
    private final Drowned mob;
    private int tick, nextSwing;
    AshoreGoal(Drowned mob) { this.mob = mob; }

    @Override public boolean shouldActivate() { return mob.getTarget() != null && !mob.getTarget().isDead(); }
    @Override public void stop() { mob.getPathfinder().stopPathfinding(); }
    @Override public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.getWorld().equals(mob.getWorld())) return;
        mob.lookAt(target);
        if (tick++ % REPATH == 0) mob.getPathfinder().moveTo(target);
        double reach = (mob.getWidth() + target.getWidth()) / 2 + 1;
        if (tick >= nextSwing && mob.getLocation().distanceSquared(target.getLocation()) <= reach * reach && mob.hasLineOfSight(target)) {
            nextSwing = tick + SWING;
            mob.swingMainHand();
            mob.attack(target);
        }
    }
    @Override public GoalKey<Drowned> getKey() { return KEY; }
    @Override public EnumSet<GoalType> getTypes() { return EnumSet.of(GoalType.MOVE, GoalType.LOOK); }
}
