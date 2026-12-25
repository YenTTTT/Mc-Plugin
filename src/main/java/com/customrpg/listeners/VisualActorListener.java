package com.customrpg.listeners;

import com.customrpg.utils.VisualActors;
import org.bukkit.entity.Entity;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.world.EntitiesLoadEvent;

/** Bodies that are only there to be looked at: nobody hurts them, they fight nobody and leave nothing behind. */
public final class VisualActorListener implements Listener {
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent event) {
        if (VisualActors.is(event.getEntity()) || event instanceof EntityDamageByEntityEvent attack && VisualActors.is(attack.getDamager())) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (VisualActors.is(event.getEntity()) && event.getTarget() != null && !VisualActors.is(event.getTarget())) event.setCancelled(true);
    }
    @EventHandler public void onDeath(EntityDeathEvent event) { if (VisualActors.is(event.getEntity())) { event.getDrops().clear(); event.setDroppedExp(0); } }
    @EventHandler public void onLoad(EntitiesLoadEvent event) { event.getEntities().stream().filter(VisualActors::is).forEach(Entity::remove); }
}
