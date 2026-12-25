package com.customrpg.vfx;

import com.customrpg.CustomRPG;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.scheduler.BukkitTask;
import java.util.*;

/** The only Bukkit adapter: one task for every effect, exact particle locations and viewer filtering. */
public final class BukkitVfxService implements Listener,VisualStage {
    private final CustomRPG plugin;
    private final VfxRuntime runtime;
    private final DisplayModels models;
    private static final NamespacedKey QUALITY=new NamespacedKey("customrpg","vfx_quality");
    private final Map<UUID,Quality> quality=new HashMap<>();
    private final Map<Paint,Object> particleData=new HashMap<>();
    private static final Map<ParticleKind,Particle> PLAIN=new EnumMap<>(ParticleKind.class),TEXTURED=new EnumMap<>(ParticleKind.class);
    static {
        PLAIN.putAll(Map.ofEntries(Map.entry(ParticleKind.SNOWFLAKE,Particle.SNOWFLAKE),Map.entry(ParticleKind.END_ROD,Particle.END_ROD),
                Map.entry(ParticleKind.CLOUD,Particle.CLOUD),Map.entry(ParticleKind.GROWTH,Particle.HAPPY_VILLAGER),Map.entry(ParticleKind.HEART,Particle.HEART),
                Map.entry(ParticleKind.FLAME,Particle.FLAME),Map.entry(ParticleKind.SMALL_FLAME,Particle.SMALL_FLAME),Map.entry(ParticleKind.SOUL_FLAME,Particle.SOUL_FIRE_FLAME),
                Map.entry(ParticleKind.COPPER_FLAME,Particle.COPPER_FIRE_FLAME),Map.entry(ParticleKind.LAVA,Particle.LAVA),Map.entry(ParticleKind.SMOKE,Particle.SMOKE),
                Map.entry(ParticleKind.LARGE_SMOKE,Particle.LARGE_SMOKE),Map.entry(ParticleKind.WHITE_SMOKE,Particle.WHITE_SMOKE),Map.entry(ParticleKind.ASH,Particle.ASH),
                Map.entry(ParticleKind.WHITE_ASH,Particle.WHITE_ASH),Map.entry(ParticleKind.SOUL,Particle.SOUL),Map.entry(ParticleKind.SCULK_SOUL,Particle.SCULK_SOUL),
                Map.entry(ParticleKind.ELECTRIC,Particle.ELECTRIC_SPARK),Map.entry(ParticleKind.WITCH,Particle.WITCH),Map.entry(ParticleKind.PORTAL,Particle.PORTAL),
                Map.entry(ParticleKind.REVERSE_PORTAL,Particle.REVERSE_PORTAL),Map.entry(ParticleKind.ENCHANT,Particle.ENCHANT),Map.entry(ParticleKind.GLOW,Particle.GLOW),
                Map.entry(ParticleKind.GLOW_INK,Particle.GLOW_SQUID_INK),Map.entry(ParticleKind.INK,Particle.SQUID_INK),Map.entry(ParticleKind.WAX_ON,Particle.WAX_ON),
                Map.entry(ParticleKind.WAX_OFF,Particle.WAX_OFF),Map.entry(ParticleKind.TOTEM,Particle.TOTEM_OF_UNDYING),Map.entry(ParticleKind.CHERRY,Particle.CHERRY_LEAVES),
                Map.entry(ParticleKind.PALE_LEAF,Particle.PALE_OAK_LEAVES),Map.entry(ParticleKind.CRIMSON_SPORE,Particle.CRIMSON_SPORE),Map.entry(ParticleKind.WARPED_SPORE,Particle.WARPED_SPORE),
                Map.entry(ParticleKind.FIREFLY,Particle.FIREFLY),Map.entry(ParticleKind.SWEEP,Particle.SWEEP_ATTACK),Map.entry(ParticleKind.POOF,Particle.POOF),
                Map.entry(ParticleKind.EXPLOSION,Particle.EXPLOSION),Map.entry(ParticleKind.GUST,Particle.GUST),Map.entry(ParticleKind.SMALL_GUST,Particle.SMALL_GUST),
                Map.entry(ParticleKind.CRIT,Particle.CRIT),Map.entry(ParticleKind.MAGIC_CRIT,Particle.ENCHANTED_HIT),Map.entry(ParticleKind.NOTE,Particle.NOTE),
                Map.entry(ParticleKind.BUBBLE,Particle.BUBBLE),Map.entry(ParticleKind.SPLASH,Particle.SPLASH),Map.entry(ParticleKind.FIREWORK,Particle.FIREWORK),
                Map.entry(ParticleKind.DAMAGE,Particle.DAMAGE_INDICATOR),Map.entry(ParticleKind.SCULK_POP,Particle.SCULK_CHARGE_POP),Map.entry(ParticleKind.DUST_PLUME,Particle.DUST_PLUME),Map.entry(ParticleKind.MIST,Particle.CAMPFIRE_COSY_SMOKE),
                Map.entry(ParticleKind.SONIC,Particle.SONIC_BOOM)));
        TEXTURED.putAll(Map.of(ParticleKind.BLOCK,Particle.BLOCK,ParticleKind.CRUMBLE,Particle.BLOCK_CRUMBLE,ParticleKind.PILLAR,Particle.DUST_PILLAR,
                ParticleKind.FALLING,Particle.FALLING_DUST,ParticleKind.ITEM,Particle.ITEM));
    }
    private BukkitTask task;
    private final com.customrpg.utils.Faults faults=new com.customrpg.utils.Faults();
    public BukkitVfxService(CustomRPG plugin){
        this.plugin=plugin;
        models=new DisplayModels(plugin);
        runtime=new VfxRuntime(new Adapter(),Limits.defaults(),()->System.nanoTime()/1_000_000);
    }
    public VfxRuntime runtime(){return runtime;}
    public void start(){if(task==null){for(var w:plugin.getServer().getWorlds())for(var e:w.getEntities())if(DisplayModels.tagged(e))e.remove();task=plugin.getServer().getScheduler().runTaskTimer(plugin,runtime::tick,1,1);}}
    public Quality quality(Player player){return quality.computeIfAbsent(player.getUniqueId(),id->stored(player));}
    /** The choice stays with the player, also after a restart. */
    public void quality(Player player,Quality selected){quality.put(player.getUniqueId(),selected);player.getPersistentDataContainer().set(QUALITY,org.bukkit.persistence.PersistentDataType.STRING,selected.name());}
    private static Quality stored(Player player){
        String name=player.getPersistentDataContainer().get(QUALITY,org.bukkit.persistence.PersistentDataType.STRING);
        for(Quality known:Quality.values())if(known.name().equals(name))return known;
        return Quality.HIGH;
    }
    private V vector(org.bukkit.util.Vector value){return new V(value.getX(),value.getY(),value.getZ());}
    /** Plays the demonstration of a talent for one viewer only, in place of the last one. Returns its length in ticks, 0 when there is nothing to see. */
    public int preview(Player player,String skill){
        var talent=plugin.getTalentManager().findTalent(skill);
        return preview(player,skill,talent==null||plugin.getTalentRuntimes()==null?null:plugin.getTalentRuntimes().preview(talent.branch(),skill,42));
    }
    /** The same for skills outside the talent trees. */
    public int preview(Player player,String skill,com.customrpg.talents.runtime.TalentRuntime.Preview sample){
        if(sample==null)return 0;
        stopPreview(player);
        var flat=com.customrpg.talents.runtime.Targeting.flat(player);
        Location at=switch(sample.stand()){case FEET->player.getLocation();case EYES->player.getEyeLocation();case AHEAD->player.getLocation().add(flat.clone().multiply(6));};
        return show(player,skill,at,sample.stand()==com.customrpg.talents.runtime.TalentRuntime.Stand.EYES?player.getEyeLocation().getDirection():flat,sample.effect(),Mode.PREVIEW,null,0,SKILL)==null?0:sample.effect().duration();
    }
    @Override public UUID show(Player owner,String skill,Location origin,org.bukkit.util.Vector direction,VfxRuntime.Effect effect,int delay,int priority){
        return show(owner,skill,origin,direction,effect,Mode.COMBAT,null,delay,priority);
    }
    @Override public void cancel(Player owner){runtime.cancel(owner.getUniqueId(),Mode.COMBAT);}
    /** The one entry for talent, mob and boss visuals: exact origin, any direction, higher priority survives a full house. */
    public UUID show(Player owner,String id,Location origin,org.bukkit.util.Vector direction,VfxRuntime.Effect effect,Mode mode,LivingEntity target,int delay,int priority){
        try{
            if(task==null||origin.getWorld()==null)return null;
            var pose=new Pose(owner.getUniqueId(),origin.getWorld().getUID(),new V(origin.getX(),origin.getY(),origin.getZ()),vector(direction),
                    Math.toRadians(owner.getLocation().getYaw()),target==null?null:target.getUniqueId());
            return runtime.play(id,pose,mode,effect,mode==Mode.PREVIEW?42:System.nanoTime(),false,delay,priority);
        }catch(RuntimeException error){report(id,error);return null;}
    }
    @Override public UUID show(UUID owner,String id,Location origin,org.bukkit.util.Vector direction,VfxRuntime.Effect effect,int delay,int priority){
        try{
            if(task==null||origin.getWorld()==null)return null;
            var facing=vector(direction);
            var pose=new Pose(owner,origin.getWorld().getUID(),new V(origin.getX(),origin.getY(),origin.getZ()),facing,Math.atan2(-facing.x(),facing.z()),null,true);
            return runtime.play(id,pose,Mode.COMBAT,effect,System.nanoTime(),false,delay,priority);
        }catch(RuntimeException error){report(id,error);return null;}
    }
    @Override public void cancel(UUID owner){runtime.cancel(owner,Mode.COMBAT);}
    /** Takes one effect away. */
    public void cancelInstance(UUID effect){runtime.cancelInstance(effect);}
    /** Whether an effect is still running. The engine drops some when the server lags or a chunk goes to sleep. */
    public boolean showing(UUID effect){return runtime.active(effect);}
    private void report(String id,RuntimeException error){faults.report(plugin.getLogger(),"特效 "+id+" 出錯，先停掉了",error);}
    public void stopPreview(Player player){runtime.cancel(player.getUniqueId(),Mode.PREVIEW);}
    public void shutdown(){if(task!=null){task.cancel();task=null;}runtime.shutdown();quality.clear();particleData.clear();}
    @EventHandler public void quit(PlayerQuitEvent event){cancelVisuals(event.getPlayer());quality.remove(event.getPlayer().getUniqueId());}
    @EventHandler public void death(PlayerDeathEvent event){cancelVisuals(event.getEntity());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void teleport(PlayerTeleportEvent event){
        // Skills that move their own caster keep their effects.
        if(plugin.getTalentRuntimes()==null||plugin.getTalentRuntimes().leaving(event))cancelVisuals(event.getPlayer());
    }
    @EventHandler public void world(PlayerChangedWorldEvent event){cancelVisuals(event.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void mode(PlayerGameModeChangeEvent event){cancelVisuals(event.getPlayer());}
    private void cancelVisuals(Player player){runtime.cancel(player.getUniqueId(),null);}
    @EventHandler public void loaded(org.bukkit.event.world.EntitiesLoadEvent event){for(var entity:event.getEntities())if(DisplayModels.tagged(entity))entity.remove();}
    private final class Adapter implements Transport {
        public boolean valid(Pose pose){
            Player owner=plugin.getServer().getPlayer(pose.owner());World world=plugin.getServer().getWorld(pose.world());
            if(pose.scene())return world!=null&&world.isChunkLoaded(((int)Math.floor(pose.origin().x()))>>4,((int)Math.floor(pose.origin().z()))>>4);
            if(owner==null||!owner.isOnline()||owner.isDead()||owner.getGameMode()==GameMode.SPECTATOR||world==null||!owner.getWorld().getUID().equals(pose.world()))return false;
            if(!world.isChunkLoaded(((int)Math.floor(pose.origin().x()))>>4,((int)Math.floor(pose.origin().z()))>>4))return false;
            if(pose.target()!=null){var target=plugin.getServer().getEntity(pose.target());if(target==null||!target.isValid()||target.isDead()||!target.getWorld().getUID().equals(pose.world()))return false;}
            return true;
        }
        public List<Viewer> viewers(Pose pose,Mode mode,double distance){
            Player owner=plugin.getServer().getPlayer(pose.owner());World world=plugin.getServer().getWorld(pose.world());
            if(world==null||owner==null&&!pose.scene())return List.of();
            Collection<Player> candidates=mode==Mode.PREVIEW?List.of(owner):world.getNearbyPlayers(new Location(world,pose.origin().x(),pose.origin().y(),pose.origin().z()),distance);
            List<Viewer> result=new ArrayList<>();
            if(mode==Mode.COMBAT&&owner!=null){Location at=owner.getEyeLocation();result.add(new Viewer(owner.getUniqueId(),pose.world(),new V(at.getX(),at.getY(),at.getZ()),quality(owner)));}
            int examined=result.size();
            for(Player player:candidates){
                if(mode==Mode.COMBAT&&player.equals(owner))continue;
                if(examined++>=64)break;
                if(player.isOnline()&&(owner==null||player.canSee(owner))){
                Location at=player.getEyeLocation();result.add(new Viewer(player.getUniqueId(),player.getWorld().getUID(),new V(at.getX(),at.getY(),at.getZ()),quality(player)));
                }
            }
            return result;
        }
        public boolean particle(UUID viewer,UUID worldId,V at,Paint paint){
            Player player=plugin.getServer().getPlayer(viewer);World world=plugin.getServer().getWorld(worldId);
            if(player==null||world==null||!player.getWorld().getUID().equals(worldId)||at.y()<world.getMinHeight()||at.y()>=world.getMaxHeight()
                    ||!world.isChunkLoaded(((int)Math.floor(at.x()))>>4,((int)Math.floor(at.z()))>>4))return false;
            var location=new Location(world,at.x(),at.y(),at.z());
            // Dust data is reused; geometry and locations are never emitted using random offsets.
            if(paint.kind()==ParticleKind.DIRECTIONAL_SPARK){
                player.spawnParticle(Particle.CRIT,location,0,paint.direction().x(),paint.direction().y(),paint.direction().z(),paint.speed());return true;
            }
            if(paint.kind()==ParticleKind.ICE_BLOCK||paint.kind()==ParticleKind.STONE_BLOCK){
                Object data=particleData.computeIfAbsent(paint,key->(key.kind()==ParticleKind.STONE_BLOCK?Material.STONE:Material.PACKED_ICE).createBlockData());
                player.spawnParticle(Particle.BLOCK,location,1,0,0,0,0,data);return true;
            }
            Particle plain=PLAIN.get(paint.kind());
            if(plain!=null){
                if(paint.speed()>0)player.spawnParticle(plain,location,0,paint.direction().x(),paint.direction().y(),paint.direction().z(),paint.speed());
                else player.spawnParticle(plain,location,1,0,0,0,0);
                return true;
            }
            Particle textured=TEXTURED.get(paint.kind());
            if(textured!=null){
                player.spawnParticle(textured,location,1,0,0,0,0,paint.kind()==ParticleKind.ITEM?models.itemStack(paint.material()):models.blockData(paint.material()));return true;
            }
            switch(paint.kind()){
                case LEAF,FLASH,SPELL->{player.spawnParticle(paint.kind()==ParticleKind.LEAF?Particle.TINTED_LEAVES:paint.kind()==ParticleKind.FLASH?Particle.FLASH:Particle.ENTITY_EFFECT,
                        location,1,0,0,0,0,Color.fromRGB(paint.color()));return true;}
                case DRAGON->{player.spawnParticle(Particle.DRAGON_BREATH,location,1,0,0,0,0,1f);return true;}
                case TRAIL->{
                    var end=location.clone().add(paint.direction().x(),paint.direction().y(),paint.direction().z());
                    player.spawnParticle(Particle.TRAIL,location,1,0,0,0,0,new Particle.Trail(end,Color.fromRGB(paint.color()),(int)Math.max(1,Math.round(paint.speed()*100))));return true;}
                default->{}
            }
            if(particleData.size()>256)particleData.clear();
            Object data=particleData.computeIfAbsent(paint,key->key.kind()==ParticleKind.DUST
                    ?new Particle.DustOptions(Color.fromRGB(key.color()),key.size())
                    :new Particle.DustTransition(Color.fromRGB(key.color()),Color.fromRGB(key.endColor()),key.size()));
            player.spawnParticle(paint.kind()==ParticleKind.DUST?Particle.DUST:Particle.DUST_COLOR_TRANSITION,location,1,0,0,0,0,data);
            return true;
        }
        public boolean sound(UUID viewer,UUID world,V at,String sound,float volume,float pitch){
            Player player=plugin.getServer().getPlayer(viewer);
            if(player==null||!player.getWorld().getUID().equals(world))return false;
            player.playSound(new Location(player.getWorld(),at.x(),at.y(),at.z()),sound,volume,pitch);return true;
        }
        public void failed(String id,RuntimeException error){report(id,error);}
        public Model model(Pose pose,Mode mode,V anchor,Look look,V at,V scale,VfxMath.Quat rotation){
            Player owner=plugin.getServer().getPlayer(pose.owner());World world=plugin.getServer().getWorld(pose.world());
            return owner==null&&!pose.scene()||world==null?null:models.spawn(owner,world,mode,anchor,look,at,scale,rotation);
        }
        public void shake(UUID viewer,UUID world,float yaw){
            Player player=plugin.getServer().getPlayer(viewer);
            if(player!=null&&player.getWorld().getUID().equals(world)&&!player.isDead())player.sendHurtAnimation(yaw);
        }
    }
}
