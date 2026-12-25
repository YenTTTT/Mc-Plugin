package com.customrpg.firearms;

import com.customrpg.CustomRPG;
import com.customrpg.utils.VisualActors;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import java.util.*;

/** One shared ticker owns short-lived native guardian beams. This class never deals damage. */
public class FirearmVisuals {
    private record Beam(UUID owner,UUID world,Guardian guardian,ArmorStand endpoint,int expires) {}
    private final CustomRPG plugin;
    private final List<Beam> beams=new ArrayList<>();
    private BukkitTask ticker;
    private int tick;
    public FirearmVisuals(CustomRPG plugin) { this.plugin=plugin; }
    public void start() {
        if(ticker!=null) throw new IllegalStateException("Firearm visuals already started");
        for(World world:plugin.getServer().getWorlds()) for(Entity entity:world.getEntities()) if(VisualActors.is(entity)) entity.remove();
        ticker=plugin.getServer().getScheduler().runTaskTimer(plugin,this::tick,1L,1L);
    }
    public void show(Player owner,Location start,Location end) {
        World world=start.getWorld();
        if(world==null||world!=end.getWorld()) return;
        Vector delta=end.toVector().subtract(start.toVector());
        int samples=Math.max(1,(int)Math.ceil(delta.length()/0.6));
        Location center=start.clone().add(delta.clone().multiply(0.5));
        for(Player viewer:world.getNearbyPlayers(center,64)) {
            viewer.spawnParticle(Particle.SPIT,start,6,0.08,0.08,0.08,0.01);
            for(int i=1;i<=samples;i++) viewer.spawnParticle(Particle.SPIT,start.clone().add(delta.clone().multiply(i/(double)samples)),1,0,0,0,0);
        }
        world.playSound(start,"entity.firework_rocket.blast",0.45f,1.8f);
        if(beams.size()>=32||!loaded(world,start)||!loaded(world,end)) return;
        List<Entity> created=new ArrayList<>();
        try {
            ArmorStand endpoint=world.spawn(end,ArmorStand.class,actor->{
                created.add(actor); prepare(actor); actor.setVisible(false); actor.setMarker(true); actor.setBasePlate(false);
            });
            if(endpoint==null||!endpoint.isValid()) throw new IllegalStateException("Beam endpoint spawn cancelled");
            Guardian guardian=world.spawn(start,Guardian.class,actor->{
                created.add(actor); prepare(actor); actor.setAI(false); actor.setInvisible(true); actor.setRemoveWhenFarAway(false);
            });
            if(guardian==null||!guardian.isValid()) throw new IllegalStateException("Beam guardian spawn cancelled");
            if(!guardian.teleport(start.clone().subtract(0,guardian.getEyeHeight(),0))) throw new IllegalStateException("Beam placement cancelled");
            guardian.setTarget(endpoint);
            if(!guardian.setLaser(true)) throw new IllegalStateException("Native guardian laser unavailable");
            beams.add(new Beam(owner.getUniqueId(),world.getUID(),guardian,endpoint,tick+6));
        } catch(RuntimeException error) {
            created.forEach(Entity::remove);
            // The SPIT trail is already visible; optional entity cancellation never cancels a shot.
        }
    }
    private static void prepare(LivingEntity actor) {
        VisualActors.mark(actor); actor.setPersistent(false); actor.setGravity(false); actor.setInvulnerable(true);
        actor.setSilent(true); actor.setCollidable(false); actor.setCanPickupItems(false);
    }
    private static boolean loaded(World world,Location at) { return world.isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4); }
    void tick() {
        tick++;
        for(var iterator=beams.iterator();iterator.hasNext();) {
            Beam beam=iterator.next(); Player owner=plugin.getServer().getPlayer(beam.owner);
            if(tick>=beam.expires||owner==null||!owner.isOnline()||!owner.getWorld().getUID().equals(beam.world)
                    ||!beam.guardian.isValid()||!beam.endpoint.isValid()) {
                remove(beam); iterator.remove();
            }
        }
    }
    private void remove(Beam beam) { beam.guardian.setLaser(false); beam.guardian.remove(); beam.endpoint.remove(); }
    public void clear(UUID owner) {
        for(var iterator=beams.iterator();iterator.hasNext();) {
            Beam beam=iterator.next(); if(beam.owner.equals(owner)) { remove(beam); iterator.remove(); }
        }
    }
    public void shutdown() {
        if(ticker!=null) { ticker.cancel(); ticker=null; }
        for(Beam beam:beams) remove(beam); beams.clear();
    }
}
